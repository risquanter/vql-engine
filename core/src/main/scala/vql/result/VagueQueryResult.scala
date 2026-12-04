package vql.result

import vql.quantifier.Quantifier
import vql.sampling.ProportionEstimate

/**
 * The result of evaluating a vague query, exact or sampled.
 *
 * @param satisfied
 *   Whether the quantifier accepts the observed proportion
 * @param proportion
 *   Observed or estimated proportion in [0, 1]
 * @param confidenceInterval
 *   Wilson score interval of a sampled evaluation; `(proportion, proportion)` for an exact one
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
   * An exact evaluation's interval is one value, so its result is always significant.
   */
  def isSignificant: Boolean =
    val (qLower, qUpper) = Quantifier.acceptanceRange(quantifier)
    val (lower, upper)   = confidenceInterval

    if satisfied then lower >= qLower && upper <= qUpper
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

  /** A share as a whole percentage, rounded down. */
  private def percent(share: Double): Int = (share * 100).toInt

  /**
   * The result of judging `estimate` with `quantifier`: `satisfied` is
   * `Quantifier.accepts(quantifier, estimate.proportion, Quantifier.tolerance(quantifier))`, the
   * paper's Definition 2 on the threshold the query states.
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
      satisfied = Quantifier.accepts(quantifier, estimate.proportion, Quantifier.tolerance(quantifier)),
      proportion = estimate.proportion,
      confidenceInterval = estimate.confidenceInterval,
      quantifier = quantifier,
      domainSize = domainSize,
      sampleSize = estimate.sampleSize,
      satisfyingCount = estimate.successes,
      estimate = estimate,
    )

end VagueQueryResult
