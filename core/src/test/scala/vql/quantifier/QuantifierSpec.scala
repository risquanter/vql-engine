package vql.quantifier

import munit.FunSuite

class QuantifierSpec extends FunSuite:
  import Quantifier.*

  // ==================== Constructor Tests ====================

  test("mkAbout creates valid quantifier") {
    val q = mkAbout(3, 4, DefaultTolerance)
    assertEquals(targetProportion(q), 0.75)
    assertEquals(tolerance(q), 0.1)
  }

  test("mkAtLeast creates valid quantifier") {
    val q = mkAtLeast(2, 3, 0.15)
    assertEquals(targetProportion(q), 2.0 / 3.0, 0.001)
    assertEquals(tolerance(q), 0.15)
  }

  test("mkAtMost creates valid quantifier") {
    val q = mkAtMost(1, 4, DefaultTolerance)
    assertEquals(targetProportion(q), 0.25)
  }

  // ==================== Validation Tests ====================

  test("reject negative denominator") {
    intercept[IllegalArgumentException] {
      mkAbout(1, -1, DefaultTolerance)
    }
  }

  test("reject zero denominator") {
    intercept[IllegalArgumentException] {
      mkAbout(1, 0, DefaultTolerance)
    }
  }

  test("reject k > n") {
    intercept[IllegalArgumentException] {
      mkAbout(5, 4, DefaultTolerance)
    }
  }

  test("reject negative k") {
    intercept[IllegalArgumentException] {
      mkAbout(-1, 4, DefaultTolerance)
    }
  }

  test("reject tolerance > 1") {
    intercept[IllegalArgumentException] {
      mkAbout(1, 2, 1.5)
    }
  }

  test("reject negative tolerance") {
    intercept[IllegalArgumentException] {
      mkAbout(1, 2, -0.1)
    }
  }

  test("accept k = n") {
    val q = mkAbout(4, 4, DefaultTolerance)
    assertEquals(targetProportion(q), 1.0)
  }

  test("accept k = 0") {
    val q = mkAbout(0, 4, DefaultTolerance)
    assertEquals(targetProportion(q), 0.0)
  }

  // ==================== Acceptance Tests: About ====================

  test("About: accept exactly target proportion") {
    val q = mkAbout(1, 2, 0.1) // "about half"
    assert(accepts(q, 0.5, 0.05))
  }

  test("About: accept within epsilon below target") {
    val q = mkAbout(1, 2, 0.1)
    assert(accepts(q, 0.45, 0.05)) // 0.5 - 0.05 = 0.45
  }

  test("About: accept within epsilon above target") {
    val q = mkAbout(1, 2, 0.1)
    assert(accepts(q, 0.54, 0.05)) // |0.5 - 0.54| = 0.04 < 0.05
  }

  test("About: reject too far below target") {
    val q = mkAbout(1, 2, 0.1)
    assert(!accepts(q, 0.3, 0.05)) // |0.5 - 0.3| = 0.2 > 0.05
  }

  test("About: reject too far above target") {
    val q = mkAbout(1, 2, 0.1)
    assert(!accepts(q, 0.7, 0.05)) // |0.5 - 0.7| = 0.2 > 0.05
  }

  test("About: boundary case at exactly epsilon") {
    val q = mkAbout(3, 4, 0.1) // target = 0.75
    assert(accepts(q, 0.65, 0.1)) // 0.75 - 0.1 = 0.65 (boundary)
    assert(accepts(q, 0.85, 0.1)) // 0.75 + 0.1 = 0.85 (boundary)
  }

  // ==================== Acceptance Tests: AtLeast ====================

  test("AtLeast: accept exactly threshold") {
    val q = mkAtLeast(3, 4, 0.1) // "at least about 3/4"
    assert(accepts(q, 0.75, 0.05))
  }

  test("AtLeast: accept above threshold") {
    val q = mkAtLeast(3, 4, 0.1)
    assert(accepts(q, 0.8, 0.05))
    assert(accepts(q, 0.9, 0.05))
    assert(accepts(q, 1.0, 0.05))
  }

  test("AtLeast: accept within epsilon below threshold") {
    val q = mkAtLeast(3, 4, 0.1) // threshold = 0.75
    assert(accepts(q, 0.7, 0.05)) // 0.75 - 0.05 = 0.7 (acceptable)
  }

  test("AtLeast: reject too far below threshold") {
    val q = mkAtLeast(3, 4, 0.1)
    assert(!accepts(q, 0.6, 0.05)) // 0.6 < 0.75 - 0.05
  }

  test("AtLeast: boundary case") {
    val q = mkAtLeast(2, 3, 0.1) // threshold = 0.6667
    assert(accepts(q, 0.5667, 0.1)) // exactly at threshold - ε
  }

  // ==================== Acceptance Tests: AtMost ====================

  test("AtMost: accept exactly threshold") {
    val q = mkAtMost(1, 4, 0.1) // "at most about 1/4"
    assert(accepts(q, 0.25, 0.05))
  }

  test("AtMost: accept below threshold") {
    val q = mkAtMost(1, 4, 0.1)
    assert(accepts(q, 0.2, 0.05))
    assert(accepts(q, 0.1, 0.05))
    assert(accepts(q, 0.0, 0.05))
  }

  test("AtMost: accept within epsilon above threshold") {
    val q = mkAtMost(1, 4, 0.1) // threshold = 0.25
    assert(accepts(q, 0.3, 0.05)) // 0.25 + 0.05 = 0.3 (acceptable)
  }

  test("AtMost: reject too far above threshold") {
    val q = mkAtMost(1, 4, 0.1)
    assert(!accepts(q, 0.4, 0.05)) // 0.4 > 0.25 + 0.05
  }

  test("AtMost: boundary case") {
    val q = mkAtMost(1, 3, 0.1) // threshold = 0.3333
    assert(accepts(q, 0.4333, 0.1)) // exactly at threshold + ε
  }

  // ==================== Acceptance at the quantifier's own tolerance ====================

  test("about 1/2 with tolerance 0.1 accepts the shares within its range") {
    val q                              = mkAbout(1, 2, 0.1) // [0.4, 0.6]
    def judged(share: Double): Boolean = accepts(q, share, tolerance(q))

    assert(judged(0.5), "exact target should satisfy")
    assert(judged(0.4), "lower bound should satisfy")
    assert(judged(0.6), "upper bound should satisfy")
    assert(judged(0.45), "within range should satisfy")
    assert(judged(0.55), "within range should satisfy")

    assert(!judged(0.39), "below range should not satisfy")
    assert(!judged(0.61), "above range should not satisfy")
    assert(!judged(0.0), "far below should not satisfy")
    assert(!judged(1.0), "far above should not satisfy")
  }

  test("at least 7/10 with tolerance 0 accepts the shares at and above its threshold") {
    val q                              = mkAtLeast(7, 10, 0.0)
    def judged(share: Double): Boolean = accepts(q, share, tolerance(q))

    assert(judged(0.7), "exact threshold should satisfy")
    assert(judged(0.8), "above threshold should satisfy")
    assert(judged(1.0), "maximum should satisfy")

    assert(!judged(0.69), "below threshold should not satisfy")
    assert(!judged(0.5), "below threshold should not satisfy")
    assert(!judged(0.0), "minimum should not satisfy")
  }

  test("at most 3/10 with tolerance 0 accepts the shares at and below its threshold") {
    val q                              = mkAtMost(3, 10, 0.0)
    def judged(share: Double): Boolean = accepts(q, share, tolerance(q))

    assert(judged(0.3), "exact threshold should satisfy")
    assert(judged(0.2), "below threshold should satisfy")
    assert(judged(0.0), "minimum should satisfy")

    assert(!judged(0.31), "above threshold should not satisfy")
    assert(!judged(0.5), "above threshold should not satisfy")
    assert(!judged(1.0), "maximum should not satisfy")
  }

  test("at most 1/3 with tolerance 0 accepts the share 2/6") {
    assert(accepts(mkAtMost(1, 3, 0.0), 2.0 / 6.0, 0.0))
  }

  // ==================== Acceptance on counts ====================

  test("acceptsCount agrees with Definition 2 in whole-number arithmetic for every count up to 30") {
    // Each tolerance beside the fraction it denotes.
    val tolerances: List[(Double, Long, Long)] = List((0.0, 0L, 1L), (0.05, 1L, 20L), (0.1, 1L, 10L), (0.2, 1L, 5L))
    for
      n                   <- 1 to 10
      k                   <- 0 to n
      (tol, num, den)     <- tolerances
      total               <- 1 to 30
      successes           <- 0 to total
    do
      // successes/total - k/n and the tolerance, both multiplied by n * total * den.
      val excess    = (successes.toLong * n - k.toLong * total) * den
      val allowance = num * n * total
      val clue      = s"$successes of $total against $k/$n with tolerance $tol"
      assertEquals(acceptsCount(mkAbout(k, n, tol), successes, total), math.abs(excess) <= allowance, clue)
      assertEquals(acceptsCount(mkAtLeast(k, n, tol), successes, total), -excess <= allowance, clue)
      assertEquals(acceptsCount(mkAtMost(k, n, tol), successes, total), excess <= allowance, clue)
  }

  test("acceptsCount accepts 7 of 10 for at least 4/5 with tolerance 0.1, which the Double share misses") {
    val q = mkAtLeast(4, 5, 0.1)
    assert(acceptsCount(q, 7, 10))
    assert(!accepts(q, 0.7, tolerance(q)))
  }

  test("acceptsCount reads a tolerance whose Double prints with an exponent") {
    // The tolerance prints as 1.0E-7 on the JVM and as 1e-7 on Scala.js. Against 1/2 over
    // 20 000 000 elements the allowance is 1e-7 * 2 * 20 000 000 = 4.
    val q = mkAtLeast(1, 2, 1e-7)
    assert(acceptsCount(q, 9999998, 20000000))
    assert(!acceptsCount(q, 9999997, 20000000))
  }

  test("acceptsCount is exact at the largest counts and at the smallest tolerance") {
    val max = Int.MaxValue
    assert(acceptsCount(mkAbout(max, max, 0.0), max, max))
    assert(!acceptsCount(mkAtLeast(max, max, 0.0), max - 1, max))
    assert(!acceptsCount(mkAbout(0, max, 0.0), max, max))
    assert(!acceptsCount(mkAtLeast(max, max, 0.0), 0, max))
    assert(acceptsCount(mkAtMost(0, max, 1.0), max, max))

    // (max - 2) / (max - 1) is below (max - 1) / max by 1 / (max * (max - 1)), which two Double
    // shares do not show.
    assert(!acceptsCount(mkAtLeast(max - 1, max, 0.0), max - 2, max - 1))

    // The smallest tolerance prints as 4.9E-324 on the JVM and as 5e-324 on Scala.js. Its allowance
    // is below 1, so it admits no count short of the threshold.
    val smallest = mkAtLeast(1, 2, Double.MinPositiveValue)
    assert(acceptsCount(smallest, 1, 2))
    assert(!acceptsCount(smallest, (max - 1) / 2, max))
  }

  test("acceptsCount requires a positive total and successes within it") {
    val q = mkAbout(1, 2, 0.1)
    intercept[IllegalArgumentException](acceptsCount(q, 0, 0))
    intercept[IllegalArgumentException](acceptsCount(q, -1, 10))
    intercept[IllegalArgumentException](acceptsCount(q, 11, 10))
  }

  test("an acceptance range is clamped to [0, 1]") {
    val (nearZeroLower, nearZeroUpper) = acceptanceRange(mkAbout(1, 20, 0.1)) // [0, 0.15]
    assertEquals(nearZeroLower, 0.0)
    assert(
      math.abs(nearZeroUpper - 0.15) < 0.0001,
      s"upper bound $nearZeroUpper should be approximately 0.15",
    )

    val (nearOneLower, nearOneUpper) = acceptanceRange(mkAbout(19, 20, 0.1)) // [0.85, 1.0]
    assert(
      math.abs(nearOneLower - 0.85) < 0.0001,
      s"lower bound $nearOneLower should be approximately 0.85",
    )
    assertEquals(nearOneUpper, 1.0)
  }

  // ==================== Common Quantifiers Tests ====================

  test("almostAll has target 1.0") {
    assertEquals(targetProportion(almostAll), 1.0)
    assert(accepts(almostAll, 0.96, 0.05)) // Accept close to 1.0: |1.0 - 0.96| = 0.04 < 0.05
    assert(!accepts(almostAll, 0.8, 0.05)) // Reject far from 1.0
  }

  test("aboutHalf has target 0.5") {
    assertEquals(targetProportion(aboutHalf), 0.5)
    assert(accepts(aboutHalf, 0.5, 0.05))
    assert(accepts(aboutHalf, 0.48, 0.05))
  }

  test("aboutThreeQuarters has target 0.75 with AtLeast") {
    assertEquals(targetProportion(aboutThreeQuarters), 0.75)
    assert(accepts(aboutThreeQuarters, 0.75, 0.05))
    assert(accepts(aboutThreeQuarters, 0.8, 0.05))  // Above is OK
    assert(!accepts(aboutThreeQuarters, 0.6, 0.05)) // Too far below
  }

  test("aboutOneThird has target ~0.333") {
    val target = targetProportion(aboutOneThird)
    assertEquals(target, 1.0 / 3.0, 0.001)
    assert(accepts(aboutOneThird, 0.33, 0.05))
  }

  test("aboutTwoThirds has target ~0.667 with AtLeast") {
    val target = targetProportion(aboutTwoThirds)
    assertEquals(target, 2.0 / 3.0, 0.001)
    assert(accepts(aboutTwoThirds, 0.7, 0.05))
  }

  // ==================== Edge Cases ====================

  test("accepts validates proportion bounds") {
    val q = mkAbout(1, 2, DefaultTolerance)
    intercept[IllegalArgumentException] {
      accepts(q, 1.5, 0.1)
    }
  }

  test("accepts validates epsilon bounds") {
    val q = mkAbout(1, 2, DefaultTolerance)
    intercept[IllegalArgumentException] {
      accepts(q, 0.5, -0.1)
    }
  }

  test("targetProportion works for all types") {
    assertEquals(targetProportion(mkAbout(1, 2, 0.1)), 0.5)
    assertEquals(targetProportion(mkAtLeast(3, 4, 0.1)), 0.75)
    assertEquals(targetProportion(mkAtMost(1, 3, 0.1)), 1.0 / 3.0, 0.001)
  }

  // ==================== Pretty Print Tests ====================

  test("prettyPrint About") {
    val q = mkAbout(1, 2, 0.15)
    assertEquals(prettyPrint(q), "Q[~#]^{1/2}[tol=0.15]")
  }

  test("prettyPrint AtLeast") {
    val q = mkAtLeast(3, 4, DefaultTolerance)
    assertEquals(prettyPrint(q), "Q[≥]^{3/4}[tol=0.1]")
  }

  test("prettyPrint AtMost") {
    val q = mkAtMost(2, 5, 0.2)
    assertEquals(prettyPrint(q), "Q[≤]^{2/5}[tol=0.2]")
  }

  test("prettyPrint writes a tolerance of 0 as 0 on both platforms") {
    assertEquals(prettyPrint(mkAbout(1, 2, 0.0)), "Q[~#]^{1/2}[tol=0]")
  }

  test("prettyPrint writes a small tolerance with no exponent") {
    assertEquals(prettyPrint(mkAtLeast(1, 2, 1.0e-7)), "Q[≥]^{1/2}[tol=0.0000001]")
  }

  // ==================== Paper Examples Tests ====================

  test("paper example: Q[≥]^{3/4} with ε=0.1") {
    // From paper Example 3, query q₁
    val q = mkAtLeast(3, 4, DefaultTolerance)

    // If 80% of countries satisfy, should accept
    assert(accepts(q, 0.8, 0.1))

    // If 74% satisfy (just within tolerance), should accept
    assert(accepts(q, 0.74, 0.1)) // 0.75 - 0.1 = 0.65, so 0.74 OK

    // If only 60% satisfy, should reject
    assert(!accepts(q, 0.6, 0.1))
  }

  test("paper example: Q[~#]^{1/2}") {
    // "About half"
    val q = mkAbout(1, 2, DefaultTolerance)

    // Exactly half
    assert(accepts(q, 0.5, 0.1))

    // Close to half (within ε)
    assert(accepts(q, 0.45, 0.1))
    assert(accepts(q, 0.55, 0.1))

    // Too far from half
    assert(!accepts(q, 0.3, 0.1))
    assert(!accepts(q, 0.7, 0.1))
  }

end QuantifierSpec
