package vql.typed

import vql.error.LiteralKind

/**
 * Injection-boundary typeclass: parse a query-string literal into the consumer's chosen JVM carrier
 * `A`, and declare the kind of literal it reads.
 *
 * The library provides instances for primitive carriers; consumers provide instances for their own
 * carriers and register them in `TypeCatalog.literalValidators` (ADR-015 §1).
 *
 * The library-internal adapter that widens `LiteralParser[A].parse: String => Either[String, A]` to
 * the `String => Option[Any]` of the catalog's `LiteralValidator` is the **only** sanctioned cast site
 * on the injection side (ADR-015 § Code Smells).
 */
trait LiteralParser[A]:
  /** The kind of literal this parser reads (ADR-026). */
  def kind: LiteralKind
  def parse(s: String): Either[String, A]

object LiteralParser:

  /**
   * Parse a `Long` literal, written as a numeral. Rejects decimal text — no implicit float→long
   * conversion at the boundary.
   */
  given LiteralParser[Long] with

    def kind: LiteralKind = LiteralKind.Numeral

    def parse(s: String): Either[String, Long] =
      s.toLongOption.toRight(s"LiteralParser[Long]: cannot parse '$s' as Long")

  /**
   * Parse a `Double` literal, written as a numeral. Accepts integer text (widens to `Double`).
   * Refuses a numeral beyond the range of `Double`, which would otherwise read as an infinity.
   */
  given LiteralParser[Double] with

    def kind: LiteralKind = LiteralKind.Numeral

    def parse(s: String): Either[String, Double] =
      s.toDoubleOption.filter(_.isFinite).toRight(s"LiteralParser[Double]: cannot parse '$s' as a finite Double")

  /**
   * A `String` parser is intentionally not provided as a library given. Consumers opt in per-sort
   * by writing a domain-specific `LiteralParser[String]` (or wrapper carrier) so that the carrier
   * shape for a `String`-backed sort is an explicit consumer choice.
   */

  /**
   * Lift a `LiteralParser[A]` into the `LiteralValidator` that `TypeCatalog.literalValidators`
   * holds, keeping the parser's kind.
   *
   * This is the **only** sanctioned location for the widening from the consumer's carrier `A` to
   * the catalog's `Any` (ADR-015 § Code Smells "❌ String => Option[Any] + asInstanceOf at the
   * dispatcher" — here the widening is safe because the parser's result type is `A` and the catalog
   * re-tightens via `Extract[A]` at the extraction boundary).
   */
  def asValidator[A](using p: LiteralParser[A]): LiteralValidator =
    LiteralValidator(p.kind, s => p.parse(s).toOption)

end LiteralParser
