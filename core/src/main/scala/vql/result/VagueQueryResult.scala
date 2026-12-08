package vql.result

import vql.quantifier.Quantifier
import vql.sampling.ProportionEstimate

/**
 * The result of evaluating a vague query, exact or sampled.
 *
 * @param satisfied
 *   Whether the quantifier accepts `satisfyingCount` of `sampleSize` (paper Definition 2); false
 *   when no element was examined
 * @param proportion
 *   Observed or estimated proportion in [0, 1]
 * @param confidenceInterval
 *   Wilson score interval of a sampled evaluation; `(proportion, proportion)` for an exact one
 *   over a range that holds an element, and `(0, 1)` for an empty range
 * @param quantifier
 *   The query's quantifier, as parsed
 * @param domainSize
 *   Number of elements in the query's range
 * @param sampleSize
 *   Number of elements actually examined (= domainSize for exact)
 * @param satisfyingCount
 *   Number of elements satisfying the predicate
 * @param estimate
 *   Full ProportionEstimate with margin of error and evaluation mode
 */
case class VagueQueryResult(
  satisfied: Boolean,
  proportion: Double,
  confidenceInterval: (Double, Double),
  quantifier: Quantifier,
  domainSize: Int,
  sampleSize: Int,
  satisfyingCount: Int,
  estimate: ProportionEstimate):

  /**
   * Whether the verdict holds for every proportion in the confidence interval: the whole interval
   * lies inside the quantifier's acceptance range when satisfied, and outside it when not.
   *
   * An interval that is the one value `proportion` holds no other proportion, so its result is
   * significant. That is every exact evaluation over a range that holds an element. An empty range
   * is not satisfied and has the interval `(0, 1)`, which is outside no acceptance range, so its
   * result is not significant.
   */
  def isSignificant: Boolean =
    val (qLower, qUpper) = Quantifier.acceptanceRange(quantifier)
    val (lower, upper)   = confidenceInterval

    if lower == proportion && upper == proportion then true
    else if satisfied then lower >= qLower && upper <= qUpper
    else upper < qLower || lower > qUpper

  /** Whether every element of the range was examined. */
  def isExact: Boolean = sampleSize == domainSize

  /**
   * The result as one line, with the quantifier in the paper's notation.
   * {{{
   * ✓ Q[≥]^{7/10}[tol=0.1]: 75% [75%-75%] (exact)
   * }}}
   */
  def summary: String =
    val significanceNote = if isSignificant then "" else " (not statistically significant)"
    val modeNote         = if isExact then "exact" else s"sampled $sampleSize of $domainSize"
    s"${if satisfied then "✓" else "✗"} ${Quantifier.prettyPrint(quantifier)}: " +
      s"${VagueQueryResult.percent(proportion)}% " +
      s"[${VagueQueryResult.percent(confidenceInterval._1)}%-${VagueQueryResult.percent(confidenceInterval._2)}%] " +
      s"($modeNote)$significanceNote"

end VagueQueryResult

object VagueQueryResult:

  /** The hundredths in one whole: the precision `percent` rounds to before it cuts. */
  private val Hundredths: Long = 100L

  /**
   * A share as a whole percentage. The share is rounded to a hundredth of a percent, which removes
   * binary rounding, and then cut to the whole percent below.
   * {{{
   * percent(0.29)    // 29, where 0.29 * 100 is 28.999999999999996
   * percent(0.7549)  // 75
   * }}}
   */
  private def percent(share: Double): Int =
    (math.round(share * ProportionEstimate.PercentScale * Hundredths) / Hundredths).toInt

  /**
   * The result of judging `estimate` with `quantifier`: `satisfied` is
   * `Quantifier.acceptsCount(quantifier, estimate.successes, estimate.sampleSize)`, the paper's
   * Definition 2 on the counts and on the threshold the query states. An estimate of no elements
   * is not satisfied, because Definition 2 requires a range that holds an element.
   *
   * @param quantifier
   *   The query's quantifier
   * @param estimate
   *   Proportion estimate (carries successes, interval and mode)
   * @param domainSize
   *   Number of elements in the query's range (may differ from the estimate's sample size)
   */
  def fromEstimate(
    quantifier: Quantifier,
    estimate: ProportionEstimate,
    domainSize: Int,
  ): VagueQueryResult =
    VagueQueryResult(
      satisfied = estimate.sampleSize > 0 &&
        Quantifier.acceptsCount(quantifier, estimate.successes, estimate.sampleSize),
      proportion = estimate.proportion,
      confidenceInterval = estimate.confidenceInterval,
      quantifier = quantifier,
      domainSize = domainSize,
      sampleSize = estimate.sampleSize,
      satisfyingCount = estimate.successes,
      estimate = estimate,
    )

end VagueQueryResult
