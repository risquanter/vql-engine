package vql.sampling

import scala.math.{ceil, max, min, sqrt}

import util.PlainDecimal

/**
 * Sample sizes and confidence intervals for a proportion measured on `n` of a population's `N`
 * elements, drawn without repeats.
 *
 * The variance of such a proportion is `p(1−p)/n × (N−n)/(N−1)`. The sample size and the interval
 * both follow from it.
 */
object SampleSizeCalculator:

  /**
   * The number of the `populationSize` elements the scope is evaluated on: all of them under
   * `Exact`, and `calculateSampleSize(populationSize, params)` under `Sampled(params)`.
   */
  def sampleSize(populationSize: Int, mode: EvaluationMode): Int =
    mode match
      case EvaluationMode.Exact           => populationSize
      case EvaluationMode.Sampled(params) => calculateSampleSize(populationSize, params)

  /**
   * The sample size whose margin of error is `params.epsilon` at the confidence level of
   * `params.alpha`, for the worst case p = 0.5.
   *
   * An unlimited population needs `n₀ = z² / (4ε²)` elements, from `ε = z × √(p(1−p)/n)`. Setting
   * the variance without repeats equal to `p(1−p)/n₀` and solving for n gives
   * `n = n₀ × N / (n₀ + N − 1)`.
   * {{{
   * calculateSampleSize(100, SamplingParams(0.1, 0.05))  // n₀ = 96.04, n = ceil(49.24…) = 50
   * }}}
   *
   * @param populationSize
   *   Size of the finite population (N)
   * @param params
   *   Sampling parameters (ε, α)
   * @return
   *   Required sample size (n), rounded up and kept within [1, N]
   */
  def calculateSampleSize(
    populationSize: Int,
    params: SamplingParams,
  ): Int =
    require(populationSize > 0, s"Population size must be positive, got $populationSize")

    val z       = params.zScore
    val epsilon = params.epsilon
    val n0      = (z * z) / (4.0 * epsilon * epsilon)
    val size    = populationSize.toDouble
    // n₀ × N / (n₀ + N − 1) with both sides divided by n₀, so an infinite n₀ gives N.
    val n       = size / (1.0 + (size - 1.0) / n0)

    max(1, min(ceil(n).toInt, populationSize))

  end calculateSampleSize

  /**
   * The Wilson interval of a sample of `sampleSize` elements whose population size is not known.
   * The Wilson interval stays inside [0, 1] and holds for a small sample and an extreme
   * proportion, where the normal approximation does not.
   *
   * @param proportion
   *   Observed proportion (p̂) in [0, 1]
   * @param sampleSize
   *   Number of samples (n)
   * @param params
   *   Sampling parameters (α for z-score)
   * @return
   *   (lower bound, upper bound) of confidence interval
   */
  def confidenceInterval(
    proportion: Double,
    sampleSize: Int,
    params: SamplingParams,
  ): (Double, Double) =
    require(
      proportion >= 0 && proportion <= 1,
      s"Proportion must be in [0,1], got ${PlainDecimal.write(BigDecimal.decimal(proportion))}",
    )
    require(sampleSize > 0, s"Sample size must be positive, got $sampleSize")

    wilsonScoreInterval(proportion, sampleSize.toDouble, params)

  /**
   * The Wilson interval of a sample of `sampleSize` elements drawn without repeats from
   * `populationSize` elements. A sample that is the whole population gives `(proportion, proportion)`.
   *
   * A proportion measured on n of N elements without repeats has the variance of one measured on
   * `m = n(N−1)/(N−n)` elements with repeats, so the interval is computed at `m`.
   */
  def confidenceInterval(
    proportion: Double,
    sampleSize: Int,
    populationSize: Int,
    params: SamplingParams,
  ): (Double, Double) =
    require(
      proportion >= 0 && proportion <= 1,
      s"Proportion must be in [0,1], got ${PlainDecimal.write(BigDecimal.decimal(proportion))}",
    )
    require(sampleSize > 0, s"Sample size must be positive, got $sampleSize")
    require(
      sampleSize <= populationSize,
      s"Sample size $sampleSize exceeds population size $populationSize",
    )

    if sampleSize == populationSize then (proportion, proportion)
    else
      val n = sampleSize.toDouble
      val N = populationSize.toDouble
      wilsonScoreInterval(proportion, n * (N - 1.0) / (N - n), params)

  private def wilsonScoreInterval(
    proportion: Double,
    n: Double,
    params: SamplingParams,
  ): (Double, Double) =
    val z = params.zScore
    val p = proportion

    // Wilson score interval (more robust than normal approximation)
    // Center: (p̂ + z²/2n) / (1 + z²/n)
    // Width: z * √(p̂(1-p̂)/n + z²/4n²) / (1 + z²/n)

    val z2          = z * z
    val denominator = 1.0 + z2 / n
    val center      = (p + z2 / (2.0 * n)) / denominator
    val width       = z * sqrt(p * (1.0 - p) / n + z2 / (4.0 * n * n)) / denominator

    // At p = 0 the lower bound is 0 and at p = 1 the upper bound is 1 in exact arithmetic. The
    // Double sum can miss either by one rounding step.
    val lower = if p == 0.0 then 0.0 else max(0.0, center - width)
    val upper = if p == 1.0 then 1.0 else min(1.0, center + width)

    (lower, upper)

  end wilsonScoreInterval

  /**
   * Calculate margin of error for given sample size and proportion.
   *
   * Returns the half-width of the confidence interval.
   *
   * @param proportion
   *   Observed proportion
   * @param sampleSize
   *   Number of samples
   * @param params
   *   Sampling parameters
   * @return
   *   Margin of error (half-width of CI)
   */
  def marginOfError(
    proportion: Double,
    sampleSize: Int,
    params: SamplingParams,
  ): Double =
    val (lower, upper) = confidenceInterval(proportion, sampleSize, params)
    (upper - lower) / 2.0

  /**
   * Check if sample size is sufficient for desired error bound.
   *
   * @param sampleSize
   *   Actual sample size
   * @param proportion
   *   Observed proportion
   * @param params
   *   Sampling parameters (ε threshold)
   * @return
   *   true if margin of error ≤ ε
   */
  def isSufficient(
    sampleSize: Int,
    proportion: Double,
    params: SamplingParams,
  ): Boolean =
    marginOfError(proportion, sampleSize, params) <= params.epsilon

end SampleSizeCalculator
