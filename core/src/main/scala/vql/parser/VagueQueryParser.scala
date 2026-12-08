package vql.parser

import lexer.{Found, GrammarSymbol, Lexer, LexerError, Token, TokenKind, VariableText, WordText}
import parser.{FOLAtomParser, FormulaParser, NestingBound, ParseError, SourcePosition}
import parser.Combinators.{ParseFailure, SyntaxError, tokenLabel}
import util.StringUtil
import vql.error.{ParseContext, ParseRefusal, QueryError, QueryException, QuantifierPart}
import vql.logic.ParsedQuery
import vql.quantifier.Quantifier

import scala.annotation.tailrec

/**
 * Parser for vague queries (paper Section 5.2)
 *
 * Syntax: Q[op]^{k/n} x (R(x,y'), φ(x,y))(y₁, ..., yₘ)
 *
 * The range `R(x,y')` is a full FOL formula (ADR-017), so it may be a single atom or a compound of
 * `/\`, `\/`, `~`, and inner quantifiers.
 *
 * Examples: Q[>=]^{3/4} x (country(x), exists y (hasGDP_agr(x,y) /\ y<=20)) Q[~]^{1/2} x
 * (capital(x, y), large(x))(y) Q[<=]^{1/3} x (server(x) /\ ~patched(x), exploitable(x))
 *
 * The text is lexed with `Lexer.lexWithDecimals`, so `0.05` is one numeral, as under `FOLParser`.
 *
 * OCaml-style: parsers are `List[Token] => (A, List[Token])` (ADR-007 C13). Exceptions signal parse
 * failure — mirrors OCaml's `try … with Failure _ ->` backtracking pattern. The single Either
 * boundary lives at the public `parse` entry point.
 *
 * OCaml reference: parsing pattern from fol.ml / formulas.ml Paper reference: Definition 1 (Section
 * 5.2)
 */
object VagueQueryParser:

  // ── Public API ──────────────────────────────────────────────────────

  /**
   * Parse a vague query string.
   *
   * The body follows intro.ml's `make_parser`, with [[parseTokens]] as `pfn`:
   *   let make_parser pfn s =
   *     let expr,rest = pfn (lex(explode s)) in
   *     if rest = [] then expr else failwith "Unparsed input";;
   *
   * Three things differ from the OCaml. The lexer joins decimals. [[NestingBound.check]] runs on
   * the tokens before `pfn`. Leftover tokens are `ParseRefusal.TrailingTokens` in a `Left` where
   * the OCaml writes `failwith "Unparsed input"`, holding the first of them, at most
   * `ParseError.TrailingKept` more and the count of the rest. Every failure the lexer or a parser
   * throws is returned as a `Left`.
   *
   * `Left(QueryError.ParseError)` when the text is no query, or when its tokens cross a limit of
   * [[NestingBound]] before any parsing. `Left(QueryError.ValidationError)` when a parsed query
   * breaks a range or scope rule. An exception that is neither the parsers' own failure
   * nor a `QueryException` propagates.
   */
  def parse(s: String): Either[QueryError, ParsedQuery] =
    try
      val tokens = Lexer.lexWithDecimals(StringUtil.explode(s))
      NestingBound.check(tokens) match
        case Left(failure) => Left(refused(ParseRefusal.Nesting(failure)))
        case Right(())     =>
          val (query, remaining) = parseTokens(tokens)
          remaining match
            case Nil           => Right(query)
            case first :: more =>
              val (kept, omitted) = ParseError.keepTrailing(more.map(TokenKind.of))
              Left(refused(ParseRefusal.TrailingTokens(TokenKind.of(first), kept, omitted)))
    catch
      case e: QueryException =>
        Left(e.error)
      case e: LexerError     =>
        Left(QueryError.ParseError(ParseRefusal.Lexical(e.failure), SourcePosition.At(s.length - e.remaining)))
      case e: ParseFailure   =>
        Left(refused(ParseRefusal.Formula(e.failure)))
      case e: SyntaxError    =>
        Left(refused(ParseRefusal.Formula(e.failure)))

  private def refused(refusal: ParseRefusal): QueryError.ParseError =
    QueryError.ParseError(refusal, SourcePosition.Unknown)

  /** The tokens of `Q [ op ] ^ {` and the numerator. */
  private val quantifierPrefixLength: Int = 7

  // ── Combinators ─────────────────────────────────────────────────────
  // Each is List[Token] => (A, List[Token]) — the ParseResult pattern.
  // Throws QueryException on error.

  /**
   * Parse vague query from tokens — combinator style. Runs no nesting bound. A caller holding tokens
   * runs [[NestingBound.check]] first.
   */
  def parseTokens(tokens: List[Token]): (ParsedQuery, List[Token]) =
    // 1. Q[op]^{k/n}
    val (quantifier, t1) = parseQuantifier(tokens)
    // 2. x
    val (variable, t2)   = parseVariable(t1, ParseRefusal.VariableExpected.apply)
    // 3. (
    val t3               = expect(GrammarSymbol.LParen, t2, ParseContext.RangeFormula)
    // 4. R(x,y') range formula — delegate to the formula parser (OCaml style).
    //    `,` is not an infix operator, so parsing stops at the range/scope comma.
    val (range, t4)      = FormulaParser.parse(
      FOLAtomParser.parseInfixAtom,
      FOLAtomParser.parseAtom,
    )(t3)
    // 5. ,
    val t5               = expect(GrammarSymbol.Comma, t4, ParseContext.ScopeFormula)
    // 6. φ(x,y) — delegate to formula parser (OCaml style)
    val (scope, t6)      = FormulaParser.parse(
      FOLAtomParser.parseInfixAtom,
      FOLAtomParser.parseAtom,
    )(t5)
    // 7. )
    val t7               = expect(GrammarSymbol.RParen, t6, ParseContext.AnswerVariables)
    // 8. Optional answer variables (y₁, …, yₘ)
    val (answerVars, t8) = parseAnswerVars(t7)
    // 9. Construct & validate
    val query            = ParsedQuery.mk(quantifier, variable, range, scope, answerVars)
    (query, t8)

  end parseTokens

  /**
   * Parse quantifier: Q[op]^{k/n}
   *
   * Syntax: Q[~]^{k/n} — About Q[>=]^{k/n} — AtLeast Q[<=]^{k/n} — AtMost
   *
   * Optional tolerance: Q[~]^{k/n}[ε]
   *
   * The bracketed operator may arrive as a single [[Token.OpSym]] (e.g. `>=`, `<=`, `~`) or as a
   * [[Token.Word]] when an operator happens to be alphanumeric. Both shapes are accepted via
   * [[opLabel]].
   */
  private def parseQuantifier(tokens: List[Token]): (Quantifier, List[Token]) =
    tokens match
      case Token.Word("Q") :: Token.LBracket :: opTok :: Token.RBracket ::
        Token.OpSym("^") :: Token.LBrace :: rest =>
        val op          = opLabel(opTok)
        val (k, afterK) = parseInteger(rest, QuantifierPart.Numerator)
        val afterSlash  = expect(GrammarSymbol.Divide, afterK, ParseContext.Denominator)
        val (n, afterN) = parseInteger(afterSlash, QuantifierPart.Denominator)
        val afterBrace  = expect(GrammarSymbol.RBrace, afterN, ParseContext.ToleranceOrEnd)

        // Optional tolerance [ε]
        val (tolerance, afterTol) = afterBrace match
          case Token.LBracket :: Token.Word(tolStr) :: Token.RBracket :: rest2
            if StringUtil.isNumeral(tolStr) =>
            (tolStr.toDouble, rest2)
          case _ =>
            (Quantifier.DefaultTolerance, afterBrace)

        val build: (Int, Int, Double) => Quantifier = op match
          case "~" | "~#" => Quantifier.mkAbout
          case ">=" | "≥" => Quantifier.mkAtLeast
          case "<=" | "≤" => Quantifier.mkAtMost
          case _          =>
            throw QueryException(refused(ParseRefusal.UnknownQuantifierOperator(TokenKind.of(opTok))))

        val quantifier = checkedQuantifier(k, n, tolerance, build)

        (quantifier, afterTol)

      case _ =>
        throw QueryException(
          refused(ParseRefusal.QuantifierExpected(tokens.take(quantifierPrefixLength).map(TokenKind.of)))
        )

  /**
   * Builds the quantifier once its threshold `k/n` is a proportion and its tolerance lies in
   * `[0, 1]`, and throws the typed refusal otherwise. `build` checks the same bounds again.
   */
  private def checkedQuantifier(
    k: Int,
    n: Int,
    tolerance: Double,
    build: (Int, Int, Double) => Quantifier,
  ): Quantifier =
    if n <= 0 || k < 0 || k > n then
      throw QueryException(refused(ParseRefusal.FractionOutOfRange(k, n)))
    else if tolerance < 0 || tolerance > 1 then
      throw QueryException(refused(ParseRefusal.ToleranceOutOfRange(tolerance)))
    else build(k, n, tolerance)

  /**
   * Parse variable name: single identifier token. Any other token, or none, throws the refusal
   * `refusal` builds from what was found.
   */
  private def parseVariable(tokens: List[Token], refusal: Found => ParseRefusal): (VariableText, List[Token]) =
    tokens match
      case Token.Word(v) :: rest if isIdentifier(v) => (VariableText.of(v), rest)
      case _                                        =>
        throw QueryException(refused(refusal(Found.of(tokens))))

  /** Parse optional answer variables: (y₁, …, yₘ) */
  private def parseAnswerVars(tokens: List[Token]): (List[VariableText], List[Token]) =
    tokens match
      case Token.LParen :: rest =>
        val (vars, afterVars) = parseVariableList(rest)
        val afterClose        = expect(GrammarSymbol.RParen, afterVars, ParseContext.EndOfAnswerVariables)
        (vars, afterClose)
      case _                    =>
        (Nil, tokens) // No answer variables (Boolean query)

  /**
   * Parse comma-separated list of variables. The names are returned in the order they were written.
   * A `)` first is the empty list, and a comma is followed by a name.
   * {{{
   * y, z)  // (List(y, z), List(RParen))
   * y,)    // AnswerVariableExpected: a name is expected after the comma
   * }}}
   */
  private def parseVariableList(tokens: List[Token]): (List[VariableText], List[Token]) =
    // `reversed` holds the names read so far, last one first, so adding a name copies nothing.
    @tailrec
    def afterName(tokens: List[Token], reversed: List[VariableText]): (List[VariableText], List[Token]) =
      tokens match
        case Token.Comma :: rest =>
          val (name, after) = parseVariable(rest, ParseRefusal.AnswerVariableExpected.apply)
          afterName(after, name :: reversed)
        case _                   =>
          (reversed.reverse, tokens)
    tokens match
      case Token.RParen :: _ => (Nil, tokens)
      case _                 =>
        val (name, after) = parseVariable(tokens, ParseRefusal.AnswerVariableExpected.apply)
        afterName(after, name :: Nil)

  end parseVariableList

  // ── Helpers (OCaml-style) ───────────────────────────────────────────

  /** Expect a specific token — OCaml pattern from fol.ml. */
  private def expect(expected: GrammarSymbol, tokens: List[Token], before: ParseContext): List[Token] =
    tokens match
      case head :: rest if TokenKind.of(head) == TokenKind.Symbol(expected) => rest
      case _                                                                =>
        throw QueryException(refused(ParseRefusal.SymbolExpected(expected, before, Found.of(tokens))))

  /** Parse integer token (a `Word` whose payload is all digits). */
  private def parseInteger(tokens: List[Token], part: QuantifierPart): (Int, List[Token]) =
    tokens match
      case Token.Word(num) :: rest if StringUtil.isNumeric(num) =>
        try (num.toInt, rest)
        catch
          case _: NumberFormatException =>
            throw QueryException(refused(ParseRefusal.IntegerOutOfRange(part, WordText(num))))
      case _                                                                =>
        throw QueryException(refused(ParseRefusal.IntegerExpected(part, Found.of(tokens))))

  /**
   * Render the operator slot inside `Q[…]` as a string for downstream matching.
   *
   * The bracketed operator lexes as a [[Token.OpSym]] (`>=`, `<=`, `~`, `~#`), as a single
   * non-Western glyph wrapped as [[Token.OpSym]] (e.g. `≥`, `≤`), or as a [[Token.Word]] when it is
   * alphanumeric.
   */
  private def opLabel(t: Token): String = t match
    case Token.Word(s)  => s
    case Token.OpSym(s) => s
    case other          => tokenLabel(other)

  /** Check if string is a valid identifier (alphanumeric, starts with letter). */
  private def isIdentifier(s: String): Boolean =
    s.nonEmpty && s.head.isLetter && s.forall(c => c.isLetterOrDigit || c == '_')

end VagueQueryParser
