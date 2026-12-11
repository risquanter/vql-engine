package vql.sampling

import munit.FunSuite

/**
 * Test suite for Sampling Infrastructure
 *
 * Based on Fermüller, Hofer, and Ortiz (2017). "Querying with Vague Quantifiers Using Probabilistic
 * Semantics"
 *
 * Tests:
 *   - Sampling parameters and validation
 *   - Sample size calculation with FPC
 *   - HDR sampling via Fisher-Yates
 *   - Proportion estimation with confidence intervals
 */
class SamplingSpec extends FunSuite:

  // ==================== SamplingParams Tests ====================

  test("default sampling params") {
    val params = SamplingParams.default
    assertEquals(params.epsilon, 0.1)
    assertEquals(params.alpha, 0.05)
  }

  test("conservative sampling params") {
    val params = SamplingParams.conservative
    assertEquals(params.epsilon, 0.05)
    assertEquals(params.alpha, 0.01)
  }

  test("fast sampling params") {
    val params = SamplingParams.fast
    assertEquals(params.epsilon, 0.15)
    assertEquals(params.alpha, 0.10)
  }

  test("HDRConfig defaults") {
    val config = HDRConfig.default
    assertEquals(config.entityId, 0L)
    assertEquals(config.varId, 0L)
    assertEquals(config.seed3, 0L)
    assertEquals(config.seed4, 0L)
  }

  test("params reject invalid epsilon") {
    intercept[IllegalArgumentException] {
      SamplingParams(epsilon = 0.0, alpha = 0.05)
    }
    intercept[IllegalArgumentException] {
      SamplingParams(epsilon = 1.0, alpha = 0.05)
    }
    intercept[IllegalArgumentException] {
      SamplingParams(epsilon = -0.1, alpha = 0.05)
    }
  }

  test("params reject invalid alpha") {
    intercept[IllegalArgumentException] {
      SamplingParams(epsilon = 0.1, alpha = 0.0)
    }
    intercept[IllegalArgumentException] {
      SamplingParams(epsilon = 0.1, alpha = 1.0)
    }
    // 1 − α/2 rounds to 1 here, so no critical value exists.
    intercept[IllegalArgumentException] {
      SamplingParams(epsilon = 0.1, alpha = 1e-17)
    }
  }

  test("z-score for common confidence levels") {
    val params95 = SamplingParams(epsilon = 0.1, alpha = 0.05)
    assert(
      math.abs(params95.zScore - 1.96) < 0.001,
      s"95% z-score ${params95.zScore} should be close to 1.96",
    )

    val params99 = SamplingParams(epsilon = 0.1, alpha = 0.01)
    assert(
      math.abs(params99.zScore - 2.576) < 0.001,
      s"99% z-score ${params99.zScore} should be close to 2.576",
    )

    val params90 = SamplingParams(epsilon = 0.1, alpha = 0.10)
    assert(
      math.abs(params90.zScore - 1.645) < 0.001,
      s"90% z-score ${params90.zScore} should be close to 1.645",
    )
  }

  // ==================== SampleSizeCalculator Tests ====================

  test("calculate sample size for large population") {
    val params = SamplingParams(epsilon = 0.1, alpha = 0.05)
    val size   = SampleSizeCalculator.calculateSampleSize(10000, params)

    // For large N, should approximate n₀ = z²/(4ε²) = 1.96²/(4*0.1²) ≈ 96
    assert(size >= 90 && size <= 100, s"Expected ~96, got $size")
  }

  test("calculate sample size for small population") {
    val params = SamplingParams(epsilon = 0.1, alpha = 0.05)
    val size   = SampleSizeCalculator.calculateSampleSize(50, params)

    // With FPC, should be less than n₀
    assert(size < 96, s"Expected < 96 with FPC, got $size")
    assert(size <= 50, s"Sample size should not exceed population")
  }

  test("sample size of 1 for population of 1") {
    val params = SamplingParams.default
    val size   = SampleSizeCalculator.calculateSampleSize(1, params)
    assertEquals(size, 1)
  }

  test("sample size follows the exact formula for a draw without repeats") {
    // n₀ = 1.96² / (4 × 0.1²) = 96.04, and 96.04 × 100 / (96.04 + 99) = 49.24…
    assertEquals(SampleSizeCalculator.calculateSampleSize(100, SamplingParams(epsilon = 0.1, alpha = 0.05)), 50)
  }

  test("an epsilon whose square underflows asks for the whole population") {
    assertEquals(SampleSizeCalculator.calculateSampleSize(1000, SamplingParams(epsilon = 1e-200, alpha = 0.05)), 1000)
  }

  test("exact evaluation covers the whole population at any size") {
    for populationSize <- List(2, 1287915, 2000000, Int.MaxValue) do
      assertEquals(SampleSizeCalculator.sampleSize(populationSize, EvaluationMode.Exact), populationSize)
  }

  test("sampled evaluation takes its size from the sampling parameters") {
    val params = SamplingParams.default
    assertEquals(
      SampleSizeCalculator.sampleSize(1000, EvaluationMode.Sampled(params)),
      SampleSizeCalculator.calculateSampleSize(1000, params),
    )
  }

  test("the interval of a sample that is the whole population is its proportion") {
    assertEquals(
      SampleSizeCalculator.confidenceInterval(proportion = 0.3, sampleSize = 100, populationSize = 100, SamplingParams.default),
      (0.3, 0.3),
    )
  }

  test("the interval of a sample drawn without repeats lies inside the uncorrected one") {
    val params                 = SamplingParams.default
    val (lower, upper)         = SampleSizeCalculator.confidenceInterval(0.5, 50, params)
    val (correctedL, correctedU) = SampleSizeCalculator.confidenceInterval(0.5, 50, 100, params)
    val (largeL, largeU)       = SampleSizeCalculator.confidenceInterval(0.5, 50, 1000000, params)

    assert(lower < correctedL && correctedU < upper, s"($correctedL, $correctedU) not inside ($lower, $upper)")
    assert(correctedL < 0.5 && 0.5 < correctedU)
    assert(math.abs(largeL - lower) < 0.0001 && math.abs(largeU - upper) < 0.0001)
  }

  /** The sample and population sizes the interval's properties are checked on, each a part of its population. */
  private val intervalCases: List[(Int, Int)] = List((1, 2), (7, 10), (50, 100), (81, 500), (96, 10000))

  test("the interval of every count contains its share, and lies inside the interval of draws with repeats") {
    val params = SamplingParams.default
    for
      (n, populationSize) <- intervalCases
      count               <- 0 to n
    do
      val share              = count.toDouble / n
      val (lower, upper)     = SampleSizeCalculator.confidenceInterval(share, n, populationSize, params)
      val (repeatL, repeatU) = SampleSizeCalculator.confidenceInterval(share, n, params)

      assert(lower <= share && share <= upper, s"$count of $n out of $populationSize: $share not in ($lower, $upper)")
      assert(
        repeatL <= lower && upper <= repeatU,
        s"$count of $n out of $populationSize: ($lower, $upper) not inside ($repeatL, $repeatU)",
      )
  }

  test("the interval narrows as the sample grows towards its population") {
    val params = SamplingParams.default
    val widths = (10 to 90 by 10).map { n =>
      val (lower, upper) = SampleSizeCalculator.confidenceInterval(0.5, n, 100, params)
      upper - lower
    }

    assert(widths.zip(widths.tail).forall((wider, narrower) => narrower < wider), widths.toString)
  }

  test("the interval of a count mirrors the interval of the rest of the sample") {
    val mode     = EvaluationMode.Sampled(SamplingParams.default)
    // The two sides differ by the rounding of Double arithmetic alone, far below this.
    val rounding = 1e-12
    for
      (n, populationSize) <- intervalCases
      count               <- 0 to n
    do
      val counted = ProportionEstimator.estimateFromCount(count, n, populationSize, mode)
      val rest    = ProportionEstimator.estimateFromCount(n - count, n, populationSize, mode)

      assertEqualsDouble(counted.lower, 1.0 - rest.upper, rounding)
      assertEqualsDouble(counted.upper, 1.0 - rest.lower, rounding)
  }

  test("a sample of one from a larger population has a Wilson interval, not its proportion") {
    val params = SamplingParams(epsilon = 0.99, alpha = 0.05)

    // Wilson at n = 1, p = 0, z = 1.96: the upper bound is z² / (1 + z²) = 0.793.
    val (lower, upper)       = SampleSizeCalculator.confidenceInterval(0.0, 1, 10, params)
    val (unknownL, unknownU) = SampleSizeCalculator.confidenceInterval(0.0, 1, params)

    assertEquals(lower, 0.0)
    assert(math.abs(upper - 0.793) < 0.001, s"upper bound $upper")
    assertEquals((unknownL, unknownU), (lower, upper))
    assertEquals(SampleSizeCalculator.confidenceInterval(1.0, 1, 1, params), (1.0, 1.0))
  }

  test("the interval of a share of 0 starts at 0, and of a share of 1 ends at 1") {
    val params = SamplingParams.default
    for n <- List(1, 7, 50, 999) do
      assertEquals(SampleSizeCalculator.confidenceInterval(0.0, n, params)._1, 0.0)
      assertEquals(SampleSizeCalculator.confidenceInterval(1.0, n, params)._2, 1.0)
      assertEquals(SampleSizeCalculator.confidenceInterval(1.0, n, 1000, params)._2, 1.0)
  }

  test("an alpha with no critical value is refused by both of its readers") {
    val mode     = EvaluationMode.Sampled(SamplingParams.default)
    val half     = ProportionEstimator.estimateFromCount(50, 100, 1000, mode)
    val oneThird = ProportionEstimator.estimateFromCount(37, 100, 1000, mode)

    assert(NormalApprox.hasCriticalValue(0.05))
    assert(!NormalApprox.hasCriticalValue(1e-17))
    intercept[IllegalArgumentException](SamplingParams(0.1, 1e-17))
    val refused = intercept[IllegalArgumentException] {
      ProportionEstimator.significantDifference(half, oneThird, 1e-17)
    }
    assert(refused.getMessage.contains("alpha"), refused.getMessage)

    val empty = ProportionEstimate.empty(mode)
    intercept[IllegalArgumentException](ProportionEstimator.significantDifference(empty, half, 1e-17))
    val none = ProportionEstimator.estimateFromCount(0, 10, 10, EvaluationMode.Exact)
    intercept[IllegalArgumentException](ProportionEstimator.significantDifference(none, none, 1e-17))
  }

  test("every alpha at an end of the admitted range gives a finite critical value, sample size and interval") {
    // 2^-53 is the largest alpha whose half leaves 1 − alpha/2 at 1, and the next Double is admitted.
    assert(!NormalApprox.hasCriticalValue(1.1102230246251565e-16))

    // The last alpha is the largest Double below 1. Its 1 − alpha/2 rounds to 0.5, so its critical
    // value is 0.
    for alpha <- List(1.1102230246251568e-16, 2.220446049250313e-16, 1e-10, 0.05, 0.5, 0.9999999999999999) do
      assert(NormalApprox.hasCriticalValue(alpha), s"alpha $alpha")

      val z = NormalApprox.twoTailedCritical(alpha)
      assert(z >= 0.0 && z < 10.0, s"alpha $alpha gives the critical value $z")

      val params = SamplingParams(0.1, alpha)
      for population <- List(1, 1000) do
        val n = SampleSizeCalculator.calculateSampleSize(population, params)
        assert(n >= 1 && n <= population, s"alpha $alpha gives the sample size $n of $population")

      val (lower, upper) = SampleSizeCalculator.confidenceInterval(0.5, 50, 1000, params)
      assert(0.0 <= lower && lower <= 0.5 && 0.5 <= upper && upper <= 1.0, s"alpha $alpha gives ($lower, $upper)")
  }

  test("a sample larger than its population is refused") {
    intercept[IllegalArgumentException] {
      SampleSizeCalculator.confidenceInterval(0.5, 101, 100, SamplingParams.default)
    }
  }

  test("sample size increases with smaller epsilon") {
    val params1 = SamplingParams(epsilon = 0.1, alpha = 0.05)
    val params2 = SamplingParams(epsilon = 0.05, alpha = 0.05)

    val size1 = SampleSizeCalculator.calculateSampleSize(1000, params1)
    val size2 = SampleSizeCalculator.calculateSampleSize(1000, params2)

    assert(size2 > size1, "Smaller epsilon should require larger sample")
  }

  test("sample size increases with smaller alpha") {
    val params1 = SamplingParams(epsilon = 0.1, alpha = 0.10)
    val params2 = SamplingParams(epsilon = 0.1, alpha = 0.01)

    val size1 = SampleSizeCalculator.calculateSampleSize(1000, params1)
    val size2 = SampleSizeCalculator.calculateSampleSize(1000, params2)

    assert(size2 > size1, "Smaller alpha should require larger sample")
  }

  test("confidence interval for proportion") {
    val params         = SamplingParams(epsilon = 0.1, alpha = 0.05)
    val (lower, upper) = SampleSizeCalculator.confidenceInterval(
      proportion = 0.5,
      sampleSize = 100,
      params = params,
    )

    // For n=100, p=0.5, 95% CI should be approximately [0.40, 0.60]
    assert(lower >= 0.38 && lower <= 0.42, s"Lower bound $lower out of range")
    assert(upper >= 0.58 && upper <= 0.62, s"Upper bound $upper out of range")
    assert(lower < 0.5 && 0.5 < upper, "CI should contain proportion")
  }

  test("confidence interval bounds are in [0,1]") {
    val params         = SamplingParams.default
    val (lower, upper) = SampleSizeCalculator.confidenceInterval(
      proportion = 0.95,
      sampleSize = 20,
      params = params,
    )

    assert(lower >= 0.0 && lower <= 1.0, s"Lower bound $lower out of range")
    assert(upper >= 0.0 && upper <= 1.0, s"Upper bound $upper out of range")
  }

  test("margin of error") {
    val params = SamplingParams(epsilon = 0.1, alpha = 0.05)
    val moe    = SampleSizeCalculator.marginOfError(
      proportion = 0.5,
      sampleSize = 100,
      params = params,
    )

    // For designed sample size, MOE should be close to epsilon
    assert(moe >= 0.08 && moe <= 0.12, s"MOE $moe not close to epsilon")
  }

  // ==================== Sampler Tests ====================

  test("HDR sampler with reproducible seed") {
    val config  = HDRConfig.default.copy(seed3 = 42)
    val sampler = HDRSampler[Int](config)

    val population = (1 to 100).toVector
    val sample1    = sampler.sample(population, 10)

    // Reset and sample again
    val sampler2 = sampler.reset()
    val sample2  = sampler2.sample(population, 10)

    assertEquals(sample1, sample2, "Same config should produce same sample")
  }

  test("sampling without replacement") {
    val config  = HDRConfig.default.copy(seed3 = 42)
    val sampler = HDRSampler[Int](config)

    val population = (1 to 100).toVector
    val sample     = sampler.sample(population, 10)

    assertEquals(sample.distinct.size, 10, "Should sample exactly 10 elements")
    assert(sample.toSet.subsetOf(population.toSet), "Sample should be subset of population")
  }

  test("sampling more than population returns entire population") {
    val config  = HDRConfig.default.copy(seed3 = 42)
    val sampler = HDRSampler[Int](config)

    val population = (1 to 10).toVector
    val sample     = sampler.sample(population, 100)

    assertEquals(sample, population, "Should return entire population")
  }

  test("sampling empty population") {
    val config  = HDRConfig.default.copy(seed3 = 42)
    val sampler = HDRSampler[String](config)

    val sample = sampler.sample(Vector.empty, 10)
    assert(sample.isEmpty, "Sample of empty population should be empty")
  }

  test("sampling zero elements") {
    val config  = HDRConfig.default.copy(seed3 = 42)
    val sampler = HDRSampler[Int](config)

    val population = (1 to 100).toVector
    val sample     = sampler.sample(population, 0)

    assert(sample.isEmpty, "Sample of size 0 should be empty")
  }

  test("a sample is in the population's order") {
    val population = (1 to 100).toVector.reverse
    val sample     = HDRSampler[Int](HDRConfig.default.copy(seed3 = 42)).sample(population, 30)

    assertEquals(sample, population.filter(sample.toSet))
  }

  test("a sample holds the elements the partial Fisher-Yates shuffle of the elements selects") {
    val population = (1 to 100).toVector
    val n          = 30
    val config     = HDRConfig(entityId = 7, varId = 13, seed3 = 42, seed4 = 5)
    val hdr        = com.risquanter.hdr.HDR(config.entityId, config.varId, config.seed3, config.seed4)
    val elements   = population.toArray
    for i <- 0 until n do
      val j    = i + (hdr.trial(i.toLong) * (population.size - i)).toInt
      val temp = elements(i)
      elements(i) = elements(j)
      elements(j) = temp

    assertEquals(HDRSampler[Int](config).sample(population, n).toSet, elements.take(n).toSet)
  }

  test("sample with predicate") {
    val config  = HDRConfig.default.copy(seed3 = 42)
    val sampler = HDRSampler[Int](config)

    val population          = (1 to 100).toVector
    val (sample, successes) = sampler.sampleWithPredicate(
      population,
      20,
      x => x % 2 == 0, // Even numbers
    )

    assertEquals(sample.size, 20)
    assert(successes <= 20, "Successes should not exceed sample size")
    assert(successes >= 0, "Successes should be non-negative")
  }

  test("auto sample calculates size automatically") {
    val params     = SamplingParams.default
    val population = (1 to 1000).toVector

    val (sample, sampleSize) = Sampler.autoSample(population, params, HDRConfig.default)

    assert(sample.size == sampleSize, "Actual sample size should match reported size")
    assert(sampleSize > 0 && sampleSize <= 1000, "Sample size should be in valid range")
  }

  // ==================== ProportionEstimator Tests ====================

  test("estimate proportion from sample") {
    val params    = SamplingParams.default
    val sample    = (1 to 100).toVector
    val predicate = (x: Int) => x <= 50 // 50% of elements

    val estimate = ProportionEstimator.estimate(sample, predicate, populationSize = 1000, params)

    assertEquals(estimate.proportion, 0.5, 0.01)
    assertEquals(estimate.sampleSize, 100)
    assert(estimate.lower < 0.5 && 0.5 < estimate.upper, "CI should contain true proportion")
  }

  test("estimate proportion with sampling") {
    val params     = SamplingParams.default
    val population = (1 to 1000).toVector
    val predicate  = (x: Int) => x <= 500 // 50% of elements

    val estimate = ProportionEstimator.estimateWithSampling(
      population,
      predicate,
      params,
      HDRConfig.default,
      sampler = None,
    )

    // Should be close to 0.5
    assert(
      estimate.proportion >= 0.4 && estimate.proportion <= 0.6,
      s"Estimate ${estimate.proportion} not close to 0.5",
    )
    assert(estimate.sampleSize < 1000, "Should use sampling, not full enumeration")
  }

  test("exact estimate uses full population") {
    val params     = SamplingParams.default
    val population = (1 to 100).toVector
    val predicate  = (x: Int) => x <= 30 // 30% of elements

    val estimate = ProportionEstimator.estimate(
      population,
      predicate,
      population.size,
      params,
    )

    assertEquals(estimate.proportion, 0.3, 0.001)
    assertEquals(estimate.sampleSize, 100)
  }

  test("estimate empty population") {
    val params   = SamplingParams.default
    val estimate = ProportionEstimator.estimateWithSampling(
      Vector.empty[Int],
      x => true,
      params,
      HDRConfig.default,
      sampler = None,
    )

    assertEquals(estimate.sampleSize, 0)
    assertEquals(estimate.proportion, 0.0)
  }

  test("proportion estimate meets error bound") {
    val params     = SamplingParams(epsilon = 0.1, alpha = 0.05)
    val population = (1 to 1000).toVector
    val predicate  = (x: Int) => x <= 500

    val estimate = ProportionEstimator.estimateWithSampling(
      population,
      predicate,
      params,
      HDRConfig.default,
      sampler = None,
    )

    // The sample size is computed for this margin, so the margin is at most epsilon.
    assert(
      estimate.marginOfError <= params.epsilon * 1.5,
      s"MOE ${estimate.marginOfError} exceeds epsilon tolerance",
    )
  }

  test("proportion estimate contains target") {
    val params    = SamplingParams.default
    val sample    = (1 to 100).toVector
    val predicate = (x: Int) => x <= 50

    val estimate = ProportionEstimator.estimate(sample, predicate, populationSize = 1000, params)

    assert(estimate.contains(0.5), "CI should contain true proportion 0.5")
    assert(!estimate.contains(0.9), "CI should not contain 0.9")
  }

  test("proportion estimate overlaps range") {
    val params    = SamplingParams.default
    val sample    = (1 to 100).toVector
    val predicate = (x: Int) => x <= 50

    val estimate = ProportionEstimator.estimate(sample, predicate, populationSize = 1000, params)

    assert(estimate.overlaps(0.4, 0.6), "CI should overlap [0.4, 0.6]")
    assert(!estimate.overlaps(0.8, 1.0), "CI should not overlap [0.8, 1.0]")
  }

  test("adaptive estimate refines if needed") {
    val params     = SamplingParams(epsilon = 0.05, alpha = 0.05)
    val population = (1 to 1000).toVector
    val predicate  = (x: Int) => x <= 500

    val estimate = ProportionEstimator.adaptiveEstimate(
      population,
      predicate,
      params,
      HDRConfig.default,
      maxIterations = 3,
    )

    // Adaptive should eventually meet error bound or exhaust iterations
    assert(estimate.sampleSize > 0, "Should have sampled some elements")
  }

  test("the sample size of every admitted ε and α gives an interval whose margin meets ε at share 1/2") {
    // n₀ = z²/(4ε²) has the margin ε at share 1/2 with repeats. The size returned has the variance
    // of at least n₀ draws with repeats, and the Wilson half-width is largest at share 1/2, so the
    // first sample of every estimator meets ε whatever its share.
    for
      epsilon        <- List(0.01, 0.1, 0.5, 0.99)
      alpha          <- List(0.001, 0.05, 0.5)
      populationSize <- 1 to 10000
    do
      val params         = SamplingParams(epsilon, alpha)
      val n              = SampleSizeCalculator.calculateSampleSize(populationSize, params)
      val (lower, upper) = SampleSizeCalculator.confidenceInterval(0.5, n, populationSize, params)
      assert(
        (upper - lower) / 2.0 <= epsilon,
        s"ε=$epsilon α=$alpha N=$populationSize n=$n: margin ${(upper - lower) / 2.0}",
      )
  }

  test("adaptiveEstimate returns the estimate of estimateWithSampling, because the first sample meets ε") {
    val config = HDRConfig.default.copy(seed3 = 42)
    for
      params         <- List(SamplingParams.default, SamplingParams.conservative, SamplingParams.fast, SamplingParams(0.01, 0.05))
      populationSize <- List(1, 2, 10, 100, 1000, 10000)
      predicate      <- List[Int => Boolean](_ <= populationSize / 3, _ => false)
    do
      val population = (1 to populationSize).toVector
      val adaptive   = ProportionEstimator.adaptiveEstimate(population, predicate, params, config, maxIterations = 5)
      val fixed      = ProportionEstimator.estimateWithSampling(population, predicate, params, config, sampler = None)
      assertEquals(adaptive, fixed, s"ε=${params.epsilon} α=${params.alpha} N=$populationSize")
  }

  test("batch estimate uses single sample") {
    val params     = SamplingParams.default
    val population = (1 to 1000).toVector

    val predicates = Map(
      "even"             -> ((x: Int) => x % 2 == 0),
      "divisible_by_3"   -> ((x: Int) => x % 3 == 0),
      "greater_than_500" -> ((x: Int) => x > 500),
    )

    val estimates = ProportionEstimator.batchEstimate(
      population,
      predicates,
      params,
      HDRConfig.default,
    )

    assertEquals(estimates.size, 3)
    assert(estimates.contains("even"))
    assert(estimates.contains("divisible_by_3"))
    assert(estimates.contains("greater_than_500"))

    // All estimates should use same sample size
    val sampleSizes = estimates.values.map(_.sampleSize).toSet
    assertEquals(sampleSizes.size, 1, "All estimates should use same sample")
  }

  test("significant difference detection") {
    val params = SamplingParams.default

    val mode   = EvaluationMode.Sampled(params)

    val estimate1 = ProportionEstimator.estimateFromCount(successes = 30, sampleSize = 100, populationSize = 1000, mode)
    val estimate2 = ProportionEstimator.estimateFromCount(successes = 70, sampleSize = 100, populationSize = 1000, mode)
    val estimate3 = ProportionEstimator.estimateFromCount(successes = 35, sampleSize = 100, populationSize = 1000, mode)

    assert(
      ProportionEstimator.significantDifference(estimate1, estimate2, 0.05),
      "Large difference should be significant",
    )

    assert(
      !ProportionEstimator.significantDifference(estimate1, estimate3, 0.05),
      "Small difference should not be significant",
    )
  }

  test("the two-tailed critical value of a significance level") {
    assertEqualsDouble(NormalApprox.twoTailedCritical(0.05), 1.960, 0.001)
    assertEqualsDouble(NormalApprox.twoTailedCritical(0.10), 1.645, 0.001)
    intercept[IllegalArgumentException](NormalApprox.twoTailedCritical(0.0))
    intercept[IllegalArgumentException](NormalApprox.twoTailedCritical(1.0))
  }

  test("an estimate's share and margin come from its counts and interval, so a contradicting interval is refused") {
    val exact = ProportionEstimate(10, 1, 10, (0.1, 0.1), EvaluationMode.Exact)
    assertEquals(exact.proportion, 0.1)
    assertEquals(exact.marginOfError, 0.0)

    val empty = ProportionEstimate.empty(EvaluationMode.Exact)
    assertEquals(empty.proportion, 0.0)
    assertEquals(empty.marginOfError, 0.5)
    assertEquals(empty.populationSize, 0)

    intercept[IllegalArgumentException](ProportionEstimate(10, 1, 10, (0.9, 0.9), EvaluationMode.Exact))
  }

  test("an estimate holds the size of its population, and refuses a sample that does not fit it") {
    val sampled = EvaluationMode.Sampled(SamplingParams.default)

    // A sample larger than its population, under either mode.
    intercept[IllegalArgumentException](ProportionEstimate(4, 2, 2, (0.5, 0.5), EvaluationMode.Exact))
    intercept[IllegalArgumentException](ProportionEstimate(4, 2, 2, (0.2, 0.8), sampled))
    // An exact evaluation that leaves elements out.
    intercept[IllegalArgumentException](ProportionEstimate(2, 1, 4, (0.5, 0.5), EvaluationMode.Exact))

    // No element evaluated out of five keeps the five and has the whole interval.
    val none = ProportionEstimator.estimateFromCount(0, 0, 5, sampled)
    assertEquals(none.populationSize, 5)
    assertEquals(none.confidenceInterval, (0.0, 1.0))
  }

  test("every sampling entry gives the interval of a sample drawn without repeats") {
    val params     = SamplingParams(epsilon = 0.1, alpha = 0.05)
    val population = (1 to 100).toVector
    val predicate  = (x: Int) => x <= 50

    val estimate = ProportionEstimator.estimateWithSampling(population, predicate, params, HDRConfig.default, sampler = None)

    assertEquals(estimate.sampleSize, 50)
    assertEquals(estimate.populationSize, 100)
    assertEquals(
      estimate,
      ProportionEstimator.estimateFromCount(estimate.successes, 50, 100, EvaluationMode.Sampled(params)),
    )
    // The sample size was computed for this margin, so the interval meets it.
    assert(estimate.meetsErrorBound(params.epsilon), s"margin ${estimate.marginOfError}")

    // 25 of 50 out of 100: narrower than the interval of 50 draws with repeats.
    val (lower, upper) = ProportionEstimator.estimateFromCount(25, 50, 100, EvaluationMode.Sampled(params)).confidenceInterval
    assertEqualsDouble(lower, 0.4034, 0.0001)
    assertEqualsDouble(upper, 0.5966, 0.0001)

    // A sample that is the whole population leaves no uncertainty.
    val whole = ProportionEstimator.estimate(population, predicate, population.size, params)
    assertEquals(whole.confidenceInterval, (0.5, 0.5))
  }

  test("a difference is judged at the critical value of the level asked for") {
    val mode = EvaluationMode.Sampled(SamplingParams.default)

    // Pooled share 0.435, standard error 0.0701, z = 0.13 / 0.0701 = 1.85: between 1.645 and 1.960.
    val half      = ProportionEstimator.estimateFromCount(50, 100, 1000, mode)
    val oneThird  = ProportionEstimator.estimateFromCount(37, 100, 1000, mode)

    assert(ProportionEstimator.significantDifference(half, oneThird, 0.10))
    assert(!ProportionEstimator.significantDifference(half, oneThird, 0.05))
  }

  test("an estimate from a count is exact under Exact and corrected under Sampled") {
    val params  = SamplingParams.default
    val exact   = ProportionEstimator.estimateFromCount(30, 100, 100, EvaluationMode.Exact)
    val sampled = ProportionEstimator.estimateFromCount(15, 50, 100, EvaluationMode.Sampled(params))

    assertEquals(exact.confidenceInterval, (0.3, 0.3))
    assertEquals(exact.marginOfError, 0.0)
    assertEquals(exact.mode, EvaluationMode.Exact)
    assertEquals(sampled.confidenceInterval, SampleSizeCalculator.confidenceInterval(0.3, 50, 100, params))
    assertEquals(sampled.mode, EvaluationMode.Sampled(params))
    intercept[IllegalArgumentException] {
      ProportionEstimator.estimateFromCount(15, 50, 100, EvaluationMode.Exact)
    }
    intercept[IllegalArgumentException] {
      ProportionEstimator.estimateFromCount(0, 0, 5, EvaluationMode.Exact)
    }
    intercept[IllegalArgumentException] {
      ProportionEstimator.estimateFromCount(15, 101, 100, EvaluationMode.Sampled(params))
    }
  }

  test("an estimate prints the confidence level of its mode, and none when exact") {
    val exact   = ProportionEstimator.estimateFromCount(30, 100, 100, EvaluationMode.Exact)
    val at99    = ProportionEstimator.estimateFromCount(15, 50, 100, EvaluationMode.Sampled(SamplingParams.conservative))
    val at95    = ProportionEstimator.estimateFromCount(15, 50, 100, EvaluationMode.Sampled(SamplingParams.default))

    assertEquals(exact.toString, "0.300 (exact, n=100)")
    assert(at99.toString.contains("(99% CI:"), at99.toString)
    assert(at95.toString.contains("(95% CI:"), at95.toString)

    val at999 = ProportionEstimator.estimateFromCount(15, 50, 100, EvaluationMode.Sampled(SamplingParams(0.1, 0.001)))
    assert(at999.toString.contains("(99.9% CI:"), at999.toString)
  }

  // ==================== Integration Tests ====================

  /** Natural logs of 0!, 1!, …, n!. */
  private def logFactorials(n: Int): Vector[Double] =
    (1 to n).scanLeft(0.0)((acc, k) => acc + math.log(k.toDouble)).toVector

  /**
   * P(X = x) for x in 0..n, where X counts the satisfying elements among `n` drawn without
   * replacement from `population` elements, `satisfying` of which satisfy: the hypergeometric
   * distribution, which an unbiased sampler produces.
   */
  private def hypergeometric(population: Int, satisfying: Int, n: Int): Vector[Double] =
    val lf                                = logFactorials(population)
    def logChoose(a: Int, b: Int): Double = lf(a) - lf(b) - lf(a - b)
    (0 to n).toVector.map { x =>
      if x > satisfying || n - x > population - satisfying then 0.0
      else
        math.exp(
          logChoose(satisfying, x) + logChoose(population - satisfying, n - x) - logChoose(population, n)
        )
    }

  /**
   * Consecutive outcomes grouped so that each group's expected count is at least `minimum`, the
   * condition under which the chi-squared approximation holds. A remainder below `minimum` joins
   * the last group.
   */
  private def bins(expected: Vector[Double], minimum: Double): Vector[Vector[Int]] =
    val (closed, open) =
      expected.indices.foldLeft((Vector.empty[Vector[Int]], Vector.empty[Int])) {
        case ((done, current), x) =>
          val grown = current :+ x
          if grown.map(expected).sum >= minimum then (done :+ grown, Vector.empty)
          else (done, grown)
      }
    if open.isEmpty then closed else closed.init :+ (closed.last ++ open)

  /**
   * The chi-squared quantile at `1 - alpha` for `df` degrees of freedom, by the Wilson–Hilferty
   * approximation: (X/df)^(1/3) is close to normal with mean 1 - 2/(9df) and variance 2/(9df).
   */
  private def chiSquaredCritical(df: Int, alpha: Double): Double =
    val z = NormalApprox.inverseCDF(1.0 - alpha)
    val v = 2.0 / (9.0 * df)
    df * math.pow(1.0 - v + z * math.sqrt(v), 3)

  test("end-to-end sampling: the satisfying count follows the hypergeometric distribution") {
    val populationSize  = 500
    val satisfying      = 250
    val seeds           = 1000
    val alpha           = 0.001 // the probability that an unbiased sampler fails this test
    val minimumExpected = 5.0
    val params          = SamplingParams.default
    val population      = (1 to populationSize).toVector
    val predicate       = (x: Int) => x <= satisfying
    val n               = SampleSizeCalculator.calculateSampleSize(population.size, params)

    val observed = (0 until seeds)
      .map(seed => HDRSampler[Int](HDRConfig.default.copy(entityId = seed.toLong, seed3 = 123)).sample(population, n).count(predicate))
      .groupMapReduce(identity)(_ => 1)(_ + _)
    val expected = hypergeometric(populationSize, satisfying, n).map(_ * seeds)
    val groups   = bins(expected, minimumExpected)
    val chiSq    = groups.map { group =>
      val e = group.map(expected).sum
      val o = group.map(observed.getOrElse(_, 0)).sum.toDouble
      (o - e) * (o - e) / e
    }.sum
    val critical = chiSquaredCritical(groups.size - 1, alpha)

    assert(
      chiSq < critical,
      s"Chi-squared = $chiSq exceeds the critical value $critical (df=${groups.size - 1}, α=$alpha)",
    )
  }

  test("end-to-end sampling: a fixed seed over a fixed population gives a fixed estimate") {
    val params     = SamplingParams.default
    val population = (1 to 500).toVector
    val predicate  = (x: Int) => x <= 250
    val sampleSize = SampleSizeCalculator.calculateSampleSize(population.size, params)
    val sample     = HDRSampler[Int](HDRConfig.default.copy(seed3 = 123)).sample(population, sampleSize)
    val estimate   = ProportionEstimator.estimate(sample, predicate, population.size, params)

    assertEquals(estimate.sampleSize, 81)
    assertEquals(estimate.successes, 32)
    // The seed fixes the two counts, and the counts fix the estimate.
    assertEquals(
      estimate,
      ProportionEstimator.estimateFromCount(32, 81, population.size, EvaluationMode.Sampled(params)),
    )
  }

  test("end-to-end sampling: the interval contains the true share at about its confidence level") {
    val populationSize = 500
    val satisfying     = 250
    val seeds          = 1000
    val params         = SamplingParams.default
    val mode           = EvaluationMode.Sampled(params)
    val population     = (1 to populationSize).toVector
    val predicate      = (x: Int) => x <= satisfying
    val trueShare      = satisfying.toDouble / populationSize
    val n              = SampleSizeCalculator.calculateSampleSize(populationSize, params)

    // The coverage: the probability of each satisfying count, summed over the counts whose interval
    // contains the true share.
    val coverage = hypergeometric(populationSize, satisfying, n).zipWithIndex.collect {
      case (probability, count)
          if ProportionEstimator.estimateFromCount(count, n, populationSize, mode).contains(trueShare) =>
        probability
    }.sum
    // A count takes whole values, so the coverage steps around 1 − alpha and does not meet it. The
    // distance allowed is chosen here.
    val stepAllowance = 0.02
    assert(
      math.abs(coverage - (1.0 - params.alpha)) <= stepAllowance,
      s"coverage $coverage is not within $stepAllowance of ${1.0 - params.alpha}",
    )

    val covered  = (0 until seeds).count { seed =>
      val sample = HDRSampler[Int](HDRConfig.default.copy(entityId = seed.toLong, seed3 = 123)).sample(population, n)
      ProportionEstimator.estimate(sample, predicate, populationSize, params).contains(trueShare)
    }
    val observed = covered.toDouble / seeds
    // Four standard errors of a rate measured on `seeds` samples. An unbiased sampler falls outside
    // them with a probability below 0.0001.
    val tolerance = 4.0 * math.sqrt(coverage * (1.0 - coverage) / seeds)
    assert(
      math.abs(observed - coverage) <= tolerance,
      s"observed rate $observed is not within $tolerance of the coverage $coverage",
    )
  }

end SamplingSpec
