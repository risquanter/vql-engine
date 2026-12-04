package vql.typed

import vql.error.LiteralKind

/**
 * Injection-boundary typeclass: parse a query-string literal into the consumer's chosen JVM carrier
 * `A`, and declare the kind of literal it reads.
 *
 * The library provides instances for primitive carriers; consumers provide instances for their own
 * carriers and register them in `TypeCatalog.literalValidators` (ADR-015 §1).
 *
 * [[LiteralParser.asValidator]] is the one place the parser's `Either[String, A]` widens to the
 * `String => Option[Any]` of the catalog's `LiteralValidator` (ADR-015).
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
   * The consumer's carrier `A` widens to the catalog's `Any` here and nowhere else. A dispatcher
   * reads it back with `Extract[A]`, so no call site casts (ADR-015).
   */
  def asValidator[A](using p: LiteralParser[A]): LiteralValidator =
    LiteralValidator(p.kind, s => p.parse(s).toOption)

end LiteralParser
