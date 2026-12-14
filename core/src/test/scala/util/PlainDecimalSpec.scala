package util

import munit.FunSuite

/** A decimal written by `PlainDecimal.write` reads the same on the JVM and on Scala.js. */
class PlainDecimalSpec extends FunSuite:

  private def written(d: Double): String = PlainDecimal.write(BigDecimal.decimal(d))

  test("a whole number is written with no fraction") {
    assertEquals(written(0.0), "0")
    assertEquals(written(2.0), "2")
    assertEquals(written(100.0), "100")
  }

  test("a fraction is written with no trailing zeros") {
    assertEquals(written(0.05), "0.05")
    assertEquals(written(0.1), "0.1")
    assertEquals(written(99.9), "99.9")
  }

  test("a value either build writes with an exponent is written with none") {
    assertEquals(written(1.0e-7), "0.0000001")
    assertEquals(written(1.5e21), "1500000000000000000000")
  }

  test("the text reads back as the decimal written, with no exponent and no trailing zero") {
    val values = List(0.0, 1.0, 0.5, 0.15, 0.1, 0.2, 1.0 / 3.0, 1.0e-7, 2.5e-12, 1.5e21, 123.456)
    values.foreach { d =>
      val x    = BigDecimal.decimal(d)
      val text = PlainDecimal.write(x)
      assertEquals(BigDecimal(text), x, text)
      assert(!text.exists(c => c == 'e' || c == 'E'), text)
      assert(!(text.contains('.') && text.endsWith("0")), text)
    }
  }
