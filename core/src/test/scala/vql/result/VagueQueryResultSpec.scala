package vql.result

import munit.FunSuite
import vql.quantifier.Quantifier
import vql.sampling.{EvaluationMode, HDRConfig, ProportionEstimate, ProportionEstimator, SamplingParams}

/** A quantifier's verdict on a proportion measured over a population, exactly and by sampling. */
class VagueQueryResultSpec extends FunSuite:

  /** The result of judging `predicate`'s share of `population` with `quantifier`. */
  private def evaluateOn[A](
    quantifier: Quantifier,
    population: IndexedSeq[A],
    predicate: A => Boolean,
    mode: EvaluationMode,
    config: HDRConfig,
  ): VagueQueryResult =
    val estimate = mode match
      case EvaluationMode.Exact           =>
        ProportionEstimator.estimateFromCount(population.count(predicate), population.size, population.size, mode)
      case EvaluationMode.Sampled(params) =>
        ProportionEstimator.estimateWithSampling(population, predicate, params, config, sampler = None)
    VagueQueryResult.fromEstimate(quantifier, estimate)

  private def exactly[A](quantifier: Quantifier, population: IndexedSeq[A], predicate: A => Boolean): VagueQueryResult =
    evaluateOn(quantifier, population, predicate, EvaluationMode.Exact, HDRConfig.default)

  private val most: Quantifier = Quantifier.mkAtLeast(7, 10, 0.0)
  private val few: Quantifier  = Quantifier.mkAtMost(3, 10, 0.0)

  // Evaluation tests

  test("evaluate with sampling on population") {
    val population = (1 to 100).toVector
    val predicate  = (x: Int) => x <= 50 // Exactly 50%
    val mode       = EvaluationMode.Sampled(SamplingParams.default)
    val config     = HDRConfig.default.copy(seed3 = 42)

    val result = evaluateOn(Quantifier.mkAbout(1, 2, 0.15), population, predicate, mode, config)

    assert(result.satisfied, "should satisfy approximately 50%")
    assert(
      result.proportion >= 0.35 && result.proportion <= 0.65,
      s"proportion ${result.proportion} should be near 0.5",
    )
  }

  test("evaluate exact on population") {
    val population = (1 to 100).toVector
    val predicate  = (x: Int) => x <= 50 // Exactly 50%

    val result = exactly(Quantifier.mkAbout(1, 2, 0.01), population, predicate)

    assert(result.satisfied, "should satisfy approximately 50%")
    assertEquals(result.proportion, 0.5, "exact proportion should be 0.5")
  }

  test("evaluate at least 7/10 on a majority") {
    val population = (1 to 100).toVector
    val predicate  = (x: Int) => x <= 80 // 80% satisfy

    val result = exactly(most, population, predicate)

    assert(result.satisfied, "80% should satisfy at least 7/10")
    assertEquals(result.proportion, 0.8)
  }

  test("evaluate at most 3/10 on a minority") {
    val population = (1 to 100).toVector
    val predicate  = (x: Int) => x <= 20 // 20% satisfy

    val result = exactly(few, population, predicate)

    assert(result.satisfied, "20% should satisfy at most 3/10")
    assertEquals(result.proportion, 0.2)
  }

  test("evaluate on empty population") {
    val population = Vector.empty[Int]
    val predicate  = (x: Int) => true

    val result = exactly(Quantifier.mkAtLeast(1, 10, 0.0), population, predicate)

    assert(!result.satisfied, "empty population should not satisfy at least 1/10")
    assertEquals(result.proportion, 0.0)

    val atMost = exactly(few, population, predicate)

    assert(!atMost.satisfied, "empty population should not satisfy at most 3/10")
    assert(!atMost.isSignificant)
  }

  test("an exact result at the edge of its quantifier's range is satisfied and significant") {
    val population = (1 to 10).toVector
    val predicate  = (x: Int) => x <= 7

    val result = exactly(Quantifier.mkAtLeast(4, 5, 0.1), population, predicate)

    assert(result.satisfied, "7 of 10 is at least 4/5 - 1/10")
    assert(result.isSignificant)
  }

  test("an exact result's interval is its proportion, and a sampled result's interval contains it") {
    val population = (1 to 100).toVector
    val predicate  = (x: Int) => x <= 50
    val exact      = exactly(most, population, predicate)
    val sampled    =
      evaluateOn(most, population, predicate, EvaluationMode.Sampled(SamplingParams.default), HDRConfig.default.copy(seed3 = 42))

    assertEquals(exact.confidenceInterval, (0.5, 0.5))
    assertEquals(exact.sampleSize, 100)
    assert(exact.isExact)
    assert(sampled.sampleSize < 100, s"expected a sample, got ${sampled.sampleSize}")
    assert(sampled.confidenceInterval._1 < sampled.proportion && sampled.proportion < sampled.confidenceInterval._2)
  }

  // Statistical significance tests

  test("result significance for approximately with tight CI") {
    val population = (1 to 1000).toVector
    val predicate  = (x: Int) => x <= 500 // Exactly 50%
    val mode       = EvaluationMode.Sampled(SamplingParams(epsilon = 0.01, alpha = 0.05))
    val config     = HDRConfig.default.copy(seed3 = 42)

    val result = evaluateOn(Quantifier.mkAbout(1, 2, 0.1), population, predicate, mode, config)

    assert(result.satisfied)
    assert(result.isSignificant, s"interval ${result.confidenceInterval} should lie inside [0.4, 0.6]")
  }

  test("result significance for at-least with clear margin") {
    val population = (1 to 100).toVector
    val predicate  = (x: Int) => x <= 90 // 90% satisfy

    val result = exactly(most, population, predicate)

    assert(result.satisfied)
    assert(result.isSignificant, "90% > 70% with exact count should be significant")
  }

  test("result significance for at-most with clear margin") {
    val population = (1 to 100).toVector
    val predicate  = (x: Int) => x <= 10 // 10% satisfy

    val result = exactly(few, population, predicate)

    assert(result.satisfied)
    assert(result.isSignificant, "10% < 30% with exact count should be significant")
  }

  test("result summary formatting") {
    val population = (1 to 100).toVector
    val predicate  = (x: Int) => x <= 75

    val summary = exactly(most, population, predicate).summary

    assert(summary.contains("✓"), "satisfied result should show checkmark")
    assert(summary.contains(Quantifier.prettyPrint(most)), "should include the quantifier in the paper's notation")
    assert(summary.contains("75%"), "should include proportion")
  }

  test("the summary prints 29 of 100 as 29%") {
    val population = (1 to 100).toVector
    val predicate  = (x: Int) => x <= 29

    val summary = exactly(few, population, predicate).summary

    assert(summary.contains("29% [29%-29%]"), summary)
  }

  test("the summary writes a tolerance of 0 as 0 on both platforms") {
    val population = (1 to 100).toVector
    val predicate  = (x: Int) => x <= 75

    val summary = exactly(most, population, predicate).summary

    assert(summary.contains("Q[≥]^{7/10}[tol=0]"), summary)
  }

  // Integration tests

  test("chain multiple quantifier evaluations") {
    val population = (1 to 100).toVector

    val predicates = Map(
      "low"  -> ((x: Int) => x <= 20), // 20%
      "mid"  -> ((x: Int) => x <= 50), // 50%
      "high" -> ((x: Int) => x <= 80), // 80%
    )

    val lowResult  = exactly(few, population, predicates("low"))
    val midResult  = exactly(Quantifier.aboutHalf, population, predicates("mid"))
    val highResult = exactly(most, population, predicates("high"))

    assert(lowResult.satisfied, "20% should be at most 3/10")
    assert(midResult.satisfied, "50% should be about half")
    assert(highResult.satisfied, "80% should be at least 7/10")
  }

  test("a result is built only by fromEstimate, and reads its share, interval and counts from the estimate") {
    assert(compileErrors("VagueQueryResult(true, Quantifier.mkAtLeast(1, 2, Quantifier.DefaultTolerance), null)").nonEmpty)
    // `copy` takes the constructor's access, so a verdict cannot be rewritten after the fact either.
    assert(
      compileErrors(
        "VagueQueryResult.fromEstimate(Quantifier.mkAtLeast(1, 2, Quantifier.DefaultTolerance), ProportionEstimate.empty(EvaluationMode.Exact)).copy(satisfied = true)"
      ).nonEmpty
    )
    // The line above without its `copy` compiles, so the error is the `copy`.
    assertEquals(
      compileErrors("VagueQueryResult.fromEstimate(Quantifier.mkAtLeast(1, 2, Quantifier.DefaultTolerance), ProportionEstimate.empty(EvaluationMode.Exact))"),
      "",
    )

    // An estimate is built only inside its package, so its interval is the one its counts give.
    assert(compileErrors("ProportionEstimate(10, 1, 10, (0.9, 0.9), EvaluationMode.Exact)").nonEmpty)
    assert(
      compileErrors("ProportionEstimate.empty(EvaluationMode.Exact).copy(confidenceInterval = (0.9, 0.9))").nonEmpty
    )

    val estimate = ProportionEstimator.estimateFromCount(1, 10, 10, EvaluationMode.Exact)
    val result   = VagueQueryResult.fromEstimate(Quantifier.mkAtLeast(1, 2, Quantifier.DefaultTolerance), estimate)
    assert(!result.satisfied)
    assertEquals(result.domainSize, 10)
    assertEquals(result.proportion, 0.1)
    assertEquals(result.confidenceInterval, (0.1, 0.1))
    assertEquals(result.sampleSize, 10)
    assertEquals(result.satisfyingCount, 1)
  }

end VagueQueryResultSpec
