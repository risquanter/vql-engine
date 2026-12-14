package util

/**
 * A decimal written with no exponent and no trailing zeros, so the text is the same on the JVM
 * and on Scala.js. It has no OCaml origin.
 * {{{
 * PlainDecimal.write(BigDecimal.decimal(0.0))    // "0"
 * PlainDecimal.write(BigDecimal.decimal(1.0e-7)) // "0.0000001"
 * }}}
 */
object PlainDecimal:

  /** The decimal `x` with no exponent and no trailing zeros. */
  def write(x: BigDecimal): String =
    x.bigDecimal.stripTrailingZeros.toPlainString
