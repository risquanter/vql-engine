package vql.sampling

/**
 * Result of proportion estimation with confidence interval.
 *
 * @param proportion
 *   Estimated proportion (p̂) in [0, 1]
 * @param sampleSize
 *   Number of samples used (n)
 * @param successes
 *   Number of the samples that satisfied the predicate
 * @param confidenceInterval
 *   (lower, upper) bounds at the confidence level of `mode`; `(proportion, proportion)` under
 *   `Exact` for a range that holds an element
 * @param marginOfError
 *   Half-width of confidence interval (ε)
 * @param mode
 *   Whether every element was evaluated, or a sample and under which settings
 */
case class ProportionEstimate(
  proportion: Double,
  sampleSize: Int,
  successes: Int,
  confidenceInterval: (Double, Double),
  marginOfError: Double,
  mode: EvaluationMode):
  require(proportion >= 0 && proportion <= 1, s"Proportion must be in [0,1], got $proportion")
  require(sampleSize >= 0, s"Sample size must be non-negative, got $sampleSize")

  require(
    successes >= 0 && successes <= sampleSize,
    s"Successes must be in [0, sampleSize], got $successes (sampleSize=$sampleSize)",
  )

  require(
    confidenceInterval._1 - ProportionEstimate.IntervalTolerance <= proportion &&
      proportion <= confidenceInterval._2 + ProportionEstimate.IntervalTolerance,
    s"Proportion $proportion not in confidence interval $confidenceInterval",
  )

  /** Lower bound of confidence interval. */
  def lower: Double = confidenceInterval._1

  /** Upper bound of confidence interval. */
  def upper: Double = confidenceInterval._2

  /**
   * Check if estimate meets desired error tolerance.
   *
   * @param epsilon
   *   Desired error bound
   * @return
   *   true if margin of error ≤ epsilon
   */
  def meetsErrorBound(epsilon: Double): Boolean =
    marginOfError <= epsilon

  /**
   * Check if target proportion falls within confidence interval.
   *
   * @param target
   *   Target proportion to test
   * @return
   *   true if target ∈ [lower, upper]
   */
  def contains(target: Double): Boolean =
    lower <= target && target <= upper

  /**
   * Check if confidence interval overlaps with given range.
   *
   * @param min
   *   Lower bound of range
   * @param max
   *   Upper bound of range
   * @return
   *   true if intervals overlap
   */
  def overlaps(min: Double, max: Double): Boolean =
    !(upper < min || lower > max)

  /**
   * The estimate as one line. A sampled estimate names the confidence level of its settings, and
   * an exact one names no level.
   * {{{
   * 0.500 ± 0.098 (95% CI: [0.402, 0.598], n=50)
   * 0.500 (exact, n=100)
   * }}}
   */
  override def toString: String =
    mode match
      case EvaluationMode.Exact           => f"$proportion%.3f (exact, n=$sampleSize)"
      case EvaluationMode.Sampled(params) =>
        // Decimal arithmetic, so a level of 99.9% prints as 99.9 and one of 95% as 95.
        val level = ((BigDecimal(1) - BigDecimal.decimal(params.alpha)) *
          BigDecimal.decimal(ProportionEstimate.PercentScale)).bigDecimal.stripTrailingZeros.toPlainString
        f"$proportion%.3f ± $marginOfError%.3f " +
          f"($level%% CI: [$lower%.3f, $upper%.3f], n=$sampleSize)"

end ProportionEstimate

object ProportionEstimate:

  /** How far a proportion may fall outside its interval through floating-point rounding. */
  private val IntervalTolerance: Double = 0.0001

  /** The factor that writes a share as a percentage. */
  private[vql] val PercentScale: Double = 100.0

  /** The interval that holds every share. */
  private val WholeInterval: (Double, Double) = (0.0, 1.0)

  /** The estimate of no elements: the proportion 0 with the whole of [0, 1] as its interval. */
  def empty(mode: EvaluationMode): ProportionEstimate =
    ProportionEstimate(
      proportion = 0.0,
      sampleSize = 0,
      successes = 0,
      confidenceInterval = WholeInterval,
      marginOfError = (WholeInterval._2 - WholeInterval._1) / 2.0,
      mode = mode,
    )

/**
 * Estimator for proportions using statistical sampling.
 *
 * Estimates the proportion of elements satisfying a predicate with confidence intervals based on
 * sample statistics.
 */
object ProportionEstimator:

  /** The significance level `significantDifference` uses when a caller names none. */
  private val Alpha95: Double = 0.05

  /** The refinement rounds `adaptiveEstimate` runs when a caller names no number. Chosen here. */
  private val DefaultMaxIterations: Int = 5

  /** The factor `adaptiveEstimate` grows the sample by in each refinement round. Chosen here. */
  private val RefinementGrowth: Double = 1.5

  /**
   * Estimate proportion from a sample whose population size is not known.
   *
   * @param sample
   *   Sampled elements
   * @param predicate
   *   Condition to test
   * @param params
   *   Sampling parameters
   * @return
   *   Proportion estimate with confidence interval, recorded as `Sampled(params)`
   */
  def estimate[A](
    sample: IndexedSeq[A],
    predicate: A => Boolean,
    params: SamplingParams,
  ): ProportionEstimate =
    val sampleSize = sample.size

    if sampleSize == 0 then ProportionEstimate.empty(EvaluationMode.Sampled(params))
    else
      val successes  = sample.count(predicate)
      val proportion = successes.toDouble / sampleSize.toDouble

      val ci  = SampleSizeCalculator.confidenceInterval(
        proportion,
        sampleSize,
        params,
      )
      val moe = (ci._2 - ci._1) / 2.0

      ProportionEstimate(
        proportion = proportion,
        sampleSize = sampleSize,
        successes = successes,
        confidenceInterval = ci,
        marginOfError = moe,
        mode = EvaluationMode.Sampled(params),
      )
    end if

  end estimate

  /**
   * Estimate proportion with automatic sampling.
   *
   * Automatically calculates required sample size and performs sampling.
   *
   * @param population
   *   Full population, in a fixed order; the order fixes which elements are sampled (ADR-025)
   * @param predicate
   *   Condition to test
   * @param params
   *   Statistical precision parameters (ε, α)
   * @param config
   *   HDR PRNG configuration (4-layer seed hierarchy)
   * @param sampler
   *   Sampling strategy; `None` samples with an [[HDRSampler]] built from `config`
   * @return
   *   Proportion estimate with confidence interval
   */
  def estimateWithSampling[A](
    population: IndexedSeq[A],
    predicate: A => Boolean,
    params: SamplingParams = SamplingParams(),
    config: HDRConfig = HDRConfig.default,
    sampler: Option[Sampler[A]],
  ): ProportionEstimate =

    if population.isEmpty then ProportionEstimate.empty(EvaluationMode.Sampled(params))
    else
      val sampleSize = SampleSizeCalculator.calculateSampleSize(
        population.size,
        params,
      )

      // An HDR sampler, so the same population and config give the same sample.
      val actualSampler = sampler.getOrElse(HDRSampler[A](config))
      val sample        = actualSampler.sample(population, sampleSize)

      estimate(sample, predicate, params)

  /**
   * The estimate of `successes` among `sampleSize` elements evaluated out of `populationSize`.
   *
   * No element evaluated gives `ProportionEstimate.empty(mode)` under either mode. Otherwise, under
   * `Exact` the interval is `(proportion, proportion)` and the margin is 0, and under
   * `Sampled(params)` the interval is the Wilson interval of a sample drawn without repeats,
   * [[SampleSizeCalculator.confidenceInterval]] with the population size.
   *
   * Requires `sampleSize <= populationSize`, and `sampleSize == populationSize` under `Exact`.
   *
   * @param successes
   *   Number of elements that satisfied the predicate
   * @param sampleSize
   *   Number of elements evaluated (n)
   * @param populationSize
   *   Number of elements the sample was drawn from (N)
   * @param mode
   *   Whether every element was evaluated, or a sample and under which settings
   */
  def estimateFromCount(
    successes: Int,
    sampleSize: Int,
    populationSize: Int,
    mode: EvaluationMode,
  ): ProportionEstimate =
    require(
      sampleSize <= populationSize,
      s"Sample size $sampleSize exceeds population size $populationSize",
    )
    mode match
      case EvaluationMode.Exact      =>
        require(
          sampleSize == populationSize,
          s"Exact evaluation covers all $populationSize elements, got $sampleSize",
        )
      case EvaluationMode.Sampled(_) => ()
    if sampleSize == 0 then ProportionEstimate.empty(mode)
    else
      val proportion = successes.toDouble / sampleSize.toDouble
      val ci         = mode match
        case EvaluationMode.Exact           => (proportion, proportion)
        case EvaluationMode.Sampled(params) =>
          SampleSizeCalculator.confidenceInterval(proportion, sampleSize, populationSize, params)
      val moe        = (ci._2 - ci._1) / 2.0
      ProportionEstimate(
        proportion = proportion,
        sampleSize = sampleSize,
        successes = successes,
        confidenceInterval = ci,
        marginOfError = moe,
        mode = mode,
      )
    end if

  end estimateFromCount

  /**
   * Estimate proportion with adaptive sampling.
   *
   * Starts with small sample and increases if error bound not met. Stops when margin of error ≤ ε
   * or population exhausted.
   *
   * @param population
   *   Full population, in a fixed order; the order fixes which elements are sampled (ADR-025)
   * @param predicate
   *   Condition to test
   * @param params
   *   Sampling parameters
   * @param maxIterations
   *   Maximum refinement iterations
   * @return
   *   Proportion estimate with confidence interval
   */
  def adaptiveEstimate[A](
    population: IndexedSeq[A],
    predicate: A => Boolean,
    params: SamplingParams = SamplingParams(),
    config: HDRConfig = HDRConfig.default,
    maxIterations: Int = DefaultMaxIterations,
  ): ProportionEstimate =

    if population.isEmpty then ProportionEstimate.empty(EvaluationMode.Sampled(params))
    else
      val sampler         = HDRSampler[A](config)
      val initialSize     = SampleSizeCalculator.calculateSampleSize(population.size, params)
      val initialEstimate =
        estimateWithSampling(population, predicate, params, config, Some(sampler))

      @scala.annotation.tailrec
      def refine(sampleSize: Int, est: ProportionEstimate, iter: Int): ProportionEstimate =
        if est.meetsErrorBound(
            params.epsilon
          ) || sampleSize >= population.size || iter >= maxIterations
        then est
        else
          val nextSize = math.min((sampleSize * RefinementGrowth).toInt, population.size)
          val sample   = sampler.sample(population, nextSize)
          val nextEst  = ProportionEstimator.estimate(sample, predicate, params)
          refine(nextSize, nextEst, iter + 1)

      refine(initialSize, initialEstimate, 0)

  /**
   * Compare two proportion estimates for statistical significance.
   *
   * Tests if the difference between two proportions is statistically significant.
   *
   * @param estimate1
   *   First proportion estimate
   * @param estimate2
   *   Second proportion estimate
   * @param alpha
   *   Significance level (default: 0.05)
   * @return
   *   true if the two-proportion z statistic exceeds the two-tailed critical value of `alpha`
   */
  def significantDifference(
    estimate1: ProportionEstimate,
    estimate2: ProportionEstimate,
    alpha: Double = Alpha95,
  ): Boolean =
    // Two-proportion z-test
    val p1 = estimate1.proportion
    val p2 = estimate2.proportion
    val n1 = estimate1.sampleSize.toDouble
    val n2 = estimate2.sampleSize.toDouble

    if n1 == 0 || n2 == 0 then false
    else
      // Pooled proportion
      val pooled = (n1 * p1 + n2 * p2) / (n1 + n2)

      // Standard error
      val se = math.sqrt(pooled * (1.0 - pooled) * (1.0 / n1 + 1.0 / n2))

      if se == 0.0 then p1 != p2
      else
        val z = math.abs(p1 - p2) / se
        z > NormalApprox.twoTailedCritical(alpha)
    end if

  end significantDifference

  /**
   * Batch estimation for multiple predicates.
   *
   * Efficiently estimate proportions for multiple predicates using same sample.
   *
   * @param population
   *   Full population, in a fixed order; the order fixes which elements are sampled (ADR-025)
   * @param predicates
   *   Multiple conditions to test
   * @param params
   *   Sampling parameters
   * @return
   *   Map of predicate names to proportion estimates
   */
  def batchEstimate[A](
    population: IndexedSeq[A],
    predicates: Map[String, A => Boolean],
    params: SamplingParams = SamplingParams(),
    config: HDRConfig = HDRConfig.default,
  ): Map[String, ProportionEstimate] =

    if population.isEmpty then
      predicates.map {
        case (name, _) =>
          name -> ProportionEstimate.empty(EvaluationMode.Sampled(params))
      }
    else
      // Calculate sample size once
      val sampleSize = SampleSizeCalculator.calculateSampleSize(
        population.size,
        params,
      )

      // Take single sample using HDR
      val sampler = HDRSampler[A](config)
      val sample  = sampler.sample(population, sampleSize)

      // Evaluate all predicates on same sample
      predicates.map {
        case (name, predicate) =>
          name -> estimate(sample, predicate, params)
      }

end ProportionEstimator
