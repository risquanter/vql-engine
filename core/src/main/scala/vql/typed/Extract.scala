package vql.typed

/**
 * Extraction-boundary typeclass: lift a `Value` into the consumer's chosen JVM carrier `A`.
 *
 * The library provides instances for primitive carriers (with exact numeric widening to `Double`);
 * consumers provide instances for their own carriers as `given` declarations (ADR-015 §2).
 *
 * The runtime carrier check inside an `Extract[A]` instance is the **only** sanctioned cast site on
 * the extraction side (ADR-015 § Code Smells "❌ Bare `asInstanceOf` at dispatcher call sites").
 *
 * Sort correctness is guaranteed by ADR-001 at bind time, so for a well-formed query the `Either`
 * left case indicates a consumer mapping error or a library bug, not a user query error.
 *
 * A `Left` holds a sentence for the developer's log. The library's instances name the sort, the
 * carrier they expected, and the class and `toString` of the value they found, so the text can
 * hold consumer data. Evaluation carries it unchanged as `dispatcherMessage` of
 * `EvaluationFailure.PredicateRefused` or `FunctionRefused`.
 */
trait Extract[A]:
  def apply(v: Value): Either[String, A]

object Extract:

  /** Extract a `Long` carrier exactly. */
  given Extract[Long] with

    def apply(v: Value): Either[String, Long] =
      v.raw match
        case n: Long => Right(n)
        case other   =>
          Left(
            s"Extract[Long]: expected Long carrier for sort '${v.sort.value}', got ${describe(other)}"
          )

  /**
   * Extract a `Double` carrier; widens a `Long`, `Int`, `Short`, `Byte` or `Float` carrier. A
   * `Float` keeps its own value, so the `Float` nearest to 0.1 reads as 0.100000001490116.
   */
  given Extract[Double] with

    def apply(v: Value): Either[String, Double] =
      v.raw match
        case d: Double => Right(d)
        case n: Long   => Right(n.toDouble)
        case n: Int    => Right(n.toDouble)
        case n: Short  => Right(n.toDouble)
        case n: Byte   => Right(n.toDouble)
        case f: Float  => Right(f.toDouble)
        case other     =>
          Left(s"Extract[Double]: expected a numeric carrier for sort '${v.sort.value}', got ${describe(other)}")

  /** Extract a `String` carrier exactly. No widening. */
  given Extract[String] with

    def apply(v: Value): Either[String, String] =
      v.raw match
        case s: String => Right(s)
        case other     =>
          Left(
            s"Extract[String]: expected String carrier for sort '${v.sort.value}', got ${describe(other)}"
          )

  /**
   * The class name and `toString` of a value found in place of the expected carrier. The class
   * name of a number differs between the JVM and Scala.js.
   */
  private def describe(a: Any): String = a match
    case null  => "null"
    case other => s"${other.getClass.getSimpleName}($other)"

end Extract

extension (v: Value)
  /**
   * Lift this `Value` into consumer carrier `A` via the given `Extract[A]`. Missing instance is a
   * compile error.
   */
  def extract[A](using e: Extract[A]): Either[String, A] = e(v)
