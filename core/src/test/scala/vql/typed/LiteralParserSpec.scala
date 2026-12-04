package vql.typed

import munit.FunSuite
import vql.error.LiteralKind

/**
 * Tests for [[LiteralParser]] (ADR-015 §1, ADR-026).
 *
 * Coverage:
 *   - Long parser: positive/negative integers; rejects non-numeric, rejects decimal text (no
 *     implicit float→long).
 *   - Double parser: decimals; integer literals widen to Double; rejects non-numeric, a numeral
 *     beyond the range of Double, and the texts `Infinity` and `NaN`; reads a numeral below the
 *     smallest Double as zero.
 *   - Both read numerals, and `asValidator` keeps the kind.
 */
class LiteralParserSpec extends FunSuite:

  test("LiteralParser[Long] parses positive integers"):
    assertEquals(summon[LiteralParser[Long]].parse("42"), Right(42L))

  test("LiteralParser[Long] parses negative integers"):
    assertEquals(summon[LiteralParser[Long]].parse("-7"), Right(-7L))

  test("LiteralParser[Long] rejects non-numeric input"):
    assert(summon[LiteralParser[Long]].parse("abc").isLeft)

  test("LiteralParser[Long] rejects decimal text (no implicit float→long)"):
    assert(summon[LiteralParser[Long]].parse("42.0").isLeft)

  test("LiteralParser[Double] parses decimals"):
    assertEquals(summon[LiteralParser[Double]].parse("3.14"), Right(3.14))

  test("LiteralParser[Double] accepts integer literal (widens to Double)"):
    assertEquals(summon[LiteralParser[Double]].parse("42"), Right(42.0))

  test("LiteralParser[Double] rejects non-numeric input"):
    assert(summon[LiteralParser[Double]].parse("abc").isLeft)

  test("LiteralParser[Double] rejects a numeral beyond the range of Double"):
    assert(summon[LiteralParser[Double]].parse("1" + "0" * 400).isLeft)

  test("LiteralParser[Double] rejects the texts Double parsing reads as an infinity or as no number"):
    assert(summon[LiteralParser[Double]].parse("Infinity").isLeft)
    assert(summon[LiteralParser[Double]].parse("-Infinity").isLeft)
    assert(summon[LiteralParser[Double]].parse("NaN").isLeft)

  test("LiteralParser[Double] reads a numeral below the smallest Double as zero"):
    assertEquals(summon[LiteralParser[Double]].parse("0." + "0" * 400 + "1"), Right(0.0))

  test("LiteralParser[Long] and LiteralParser[Double] read numerals"):
    assertEquals(summon[LiteralParser[Long]].kind, LiteralKind.Numeral)
    assertEquals(summon[LiteralParser[Double]].kind, LiteralKind.Numeral)

  // ----- asValidator: lift a LiteralParser[A] to TypeCatalog shape -----
  // (The only sanctioned A → Any widening on the injection side,
  // ADR-015 § Code Smells.)

  test("asValidator[Long] returns Some(parsed) for valid input"):
    val v: LiteralValidator = LiteralParser.asValidator[Long]
    assertEquals(v.parse("42"), Some(42L))

  test("asValidator[Long] returns None for non-numeric"):
    val v: LiteralValidator = LiteralParser.asValidator[Long]
    assertEquals(v.parse("abc"), None)

  test("asValidator[Double] returns Some(parsed) widening from integer text"):
    val v: LiteralValidator = LiteralParser.asValidator[Double]
    assertEquals(v.parse("42"), Some(42.0))

  test("asValidator keeps the parser's kind"):
    assertEquals(LiteralParser.asValidator[Long].kind, LiteralKind.Numeral)
    assertEquals(LiteralParser.asValidator[Double].kind, LiteralKind.Numeral)

end LiteralParserSpec
