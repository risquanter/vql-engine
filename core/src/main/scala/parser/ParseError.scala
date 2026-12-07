package parser

import lexer.{LexFailure, TokenKind}

/**
 * Parse failure at a [[FOLParser]] string-input boundary.
 *
 * The OCaml-ported foundation parser signals failure internally by throwing (ADR-007 C2/C12). The
 * public string entries in [[FOLParser]] catch the parsers' own throws once, at the boundary, and
 * return one of these variants instead. Tokens that cross a limit of [[NestingBound]] are refused
 * as `Nesting` before parsing. Each variant carries the typed value its message is built from.
 *
 * Foundation-local: no `vql.*` import, so the FOL core stays independently usable (ADR-004). A
 * consumer needing a richer error (e.g. `QueryError`) maps this at its own boundary, matching on
 * the variant to choose its own error or status.
 */
enum ParseError:
  /** Malformed input: no formula could be built from a prefix of the tokens. */
  case Syntax(failure: SyntaxFailure, position: SourcePosition)

  /**
   * A formula parsed, but tokens remained. `first` is held apart, so at least one remains. `rest`
   * holds at most [[ParseError.TrailingKept]] of the tokens after it, and `omitted` counts those cut,
   * so the refusal's size does not grow with the input.
   */
  case Trailing(first: TokenKind, rest: List[TokenKind], omitted: Int, position: SourcePosition)

  /** Lexing failed before parsing. */
  case Lex(failure: LexFailure, position: SourcePosition)

  /** The tokens crossed a nesting limit before parsing (ADR-024). The position is always `Unknown`. */
  case Nesting(failure: NestingFailure, position: SourcePosition)

  /** Stored per case, so an abstract member the case parameters implement (ADR-006 §3). */
  def position: SourcePosition

  /** A human-readable message, uniform across variants (for logging). */
  def message: String = this match
    case Syntax(failure, _)       => failure.message
    case Trailing(first, rest, omitted, _) =>
      s"Unparsed input: ${ParseError.trailingLabels(first, rest, omitted)}"
    case Lex(failure, _)          => failure.message
    case Nesting(failure, _)      => failure.message

end ParseError

object ParseError:

  /**
   * The leftover tokens a trailing refusal keeps after the first. Chosen by this library: enough to
   * show where parsing stopped, and a fixed size whatever the input's length.
   */
  val TrailingKept: Int = 7

  /**
   * `rest` cut to [[TrailingKept]], with the count of the tokens cut.
   * {{{
   * keepTrailing(List.fill(9)(TokenKind.UnknownOperator)) == (List.fill(7)(TokenKind.UnknownOperator), 2)
   * }}}
   */
  def keepTrailing(rest: List[TokenKind]): (List[TokenKind], Int) =
    keepFirst(rest, TrailingKept)

  /**
   * The first `kept` of `items`, with the count of the items cut.
   * {{{
   * keepFirst(List(1, 2, 3), 2) == (List(1, 2), 1)
   * }}}
   */
  def keepFirst[A](items: List[A], kept: Int): (List[A], Int) =
    val (first, cut) = items.splitAt(kept)
    (first, cut.size)

  /** The labels of `first` and `rest` joined by spaces, then ` and <omitted> more` when tokens were cut. */
  def trailingLabels(first: TokenKind, rest: List[TokenKind], omitted: Int): String =
    andMore((first :: rest).map(_.label).mkString(" "), omitted)

  /** `shown`, then ` and <omitted> more` when `omitted` is above zero. */
  def andMore(shown: String, omitted: Int): String =
    if omitted > 0 then s"$shown and $omitted more" else shown

end ParseError
