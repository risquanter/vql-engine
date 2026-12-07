package parser

import lexer.Token

import scala.annotation.tailrec

/** Why `NestingBound.check` refused a token list before parsing. */
enum NestingFailure:
  /** Parentheses nest deeper than `limit`. */
  case ParenthesesTooDeep(limit: Int)

  /** More than `limit` operator tokens and quantified variables. Each can add one level to the parsed tree. */
  case TooManyOperators(limit: Int)

  /** More than `limit` commas. An argument list holds one argument more than its commas. */
  case TooManyCommas(limit: Int)

  def message: String = this match
    case ParenthesesTooDeep(limit) => s"Parentheses nest deeper than $limit"
    case TooManyOperators(limit)   => s"The formula holds more than $limit operators and quantified variables"
    case TooManyCommas(limit)      => s"The text holds more than $limit commas"

/**
 * A bound on the stack a parse and every walk of its tree can use, checked on the tokens before the
 * parser runs (ADR-024).
 *
 * The tree's depth is at most the operator tokens, plus the quantified variables, plus the
 * parenthesis depth, plus 3. The list parser uses one frame per argument, and a list holds one
 * argument more than its commas. So the three limits bound every recursion over the tokens and the
 * tree.
 */
object NestingBound:

  /** Half the smallest parenthesis depth measured to overflow a 1 MiB interpreted JVM thread, rounded down to a power of two. */
  val MaxParenthesisDepth: Int = 64

  /** Keeps a tree within the limits under half the smallest tree depth measured to overflow evaluation on Node. */
  val MaxOperators: Int = 256

  /**
   * The largest comma count of a realistic text, chosen by the library's owner. The smallest
   * argument list measured to overflow a GraalVM native image holds 1 792 arguments.
   */
  val MaxCommas: Int = 42

  /**
   * `Left` at the first token past a limit, `Right` otherwise. Unbalanced parentheses are left to
   * the parser to refuse.
   *
   * {{{
   * check(lex("((p))"))                                   // Right(())
   * check(lex("(" * 65 + "p" + ")" * 65))                 // Left(ParenthesesTooDeep(64))
   * check(lex(List.fill(258)("p").mkString(" \\/ ")))     // Left(TooManyOperators(256))
   * check(lex("p(" + List.fill(44)("x").mkString(",") + ")")) // Left(TooManyCommas(42))
   * }}}
   */
  def check(tokens: List[Token]): Either[NestingFailure, Unit] =
    @tailrec
    def loop(
      rest: List[Token],
      depth: Int,
      operators: Int,
      commas: Int,
      inVariableList: Boolean,
    ): Either[NestingFailure, Unit] =
      rest match
        case Nil           => Right(())
        case token :: more =>
          val (d, ops, cs, inList) = step(token, depth, operators, commas, inVariableList)
          if d > MaxParenthesisDepth then Left(NestingFailure.ParenthesesTooDeep(MaxParenthesisDepth))
          else if ops > MaxOperators then Left(NestingFailure.TooManyOperators(MaxOperators))
          else if cs > MaxCommas then Left(NestingFailure.TooManyCommas(MaxCommas))
          else loop(more, d, ops, cs, inList)
    loop(tokens, 0, 0, 0, false)

  /** The counts after one token. A quantifier's variable list runs from `forall` or `exists` to the next non-word token. */
  private def step(
    token: Token,
    depth: Int,
    operators: Int,
    commas: Int,
    inVariableList: Boolean,
  ): (Int, Int, Int, Boolean) =
    (token, inVariableList) match
      case (Token.LParen, _)                    => (depth + 1, operators, commas, false)
      case (Token.RParen, _)                    => (depth - 1, operators, commas, false)
      case (Token.OpSym(_), _)                  => (depth, operators + 1, commas, false)
      case (Token.Comma, _)                     => (depth, operators, commas + 1, false)
      case (Token.Word("forall" | "exists"), _) => (depth, operators, commas, true)
      case (Token.Word(_), true)                => (depth, operators + 1, commas, true)
      case _                                    => (depth, operators, commas, false)

end NestingBound
