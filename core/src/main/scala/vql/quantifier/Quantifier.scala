package vql.quantifier

import java.math.BigDecimal as JBigDecimal

import util.PlainDecimal

/**
 * Vague quantifier types from paper Section 5.2
 *
 * Corresponds to paper's notation: Q[~#]^{k/n} - "about k/n" Q[≥]^{k/n} - "at least about k/n"
 * Q[≤]^{k/n} - "at most about k/n"
 *
 * OCaml-style ADT pattern: enum for sum type (like Term, Formula from Harrison's formulas.ml)
 *
 * OCaml reference: formulas.ml type ('a)formula = False | True | Atom of 'a | ...
 *
 * Paper reference: Definition 1 (Section 5.2) "We consider vague quantifiers of the form
 * Q[op]^{k/n} where:
 *   - op ∈ {~#, ≥, ≤} specifies the type
 *   - k/n is the target proportion
 *   - tolerance ε determines acceptance region"
 */
enum Quantifier:
  /**
   * Approximately k/n (Q[~#]) - "about k/n"
   *
   * Satisfied when: |prop - k/n| ≤ ε
   *
   * Example: Q[~#]^{1/2} means "about half"
   */
  case About private[quantifier] (k: Int, n: Int, tolerance: Double)

  /**
   * At least about k/n (Q[≥]) - "at least about k/n"
   *
   * Satisfied when: prop ≥ k/n - ε
   *
   * Example: Q[≥]^{3/4} means "at least about three quarters"
   */
  case AtLeast private[quantifier] (k: Int, n: Int, tolerance: Double)

  /**
   * At most about k/n (Q[≤]) - "at most about k/n"
   *
   * Satisfied when: prop ≤ k/n + ε
   *
   * Example: Q[≤]^{1/4} means "at most about one quarter"
   */
  case AtMost private[quantifier] (k: Int, n: Int, tolerance: Double)

end Quantifier

object Quantifier:

  /** The tolerance `ε` a quantifier carries when its text states none. */
  val DefaultTolerance: Double = 0.1

  /**
   * Smart constructors (OCaml pattern: mk_* functions)
   *
   * OCaml reference: formulas.ml let mk_and p q = And(p,q) and mk_or p q = Or(p,q)
   *
   * The case constructors are closed to this package, so every `Quantifier` outside it is built
   * here: `k/n` is a proportion with `n > 0`, and the tolerance lies in `[0, 1]`.
   */
  def mkAbout(k: Int, n: Int, tol: Double): Quantifier =
    require(n > 0, "Denominator must be positive")
    require(k >= 0 && k <= n, s"Numerator must be in [0, n]: got k=$k, n=$n")
    require(tol >= 0 && tol <= 1, s"Tolerance must be in [0, 1]: got ${PlainDecimal.write(BigDecimal.decimal(tol))}")
    About(k, n, tol)

  def mkAtLeast(k: Int, n: Int, tol: Double): Quantifier =
    require(n > 0, "Denominator must be positive")
    require(k >= 0 && k <= n, s"Numerator must be in [0, n]: got k=$k, n=$n")
    require(tol >= 0 && tol <= 1, s"Tolerance must be in [0, 1]: got ${PlainDecimal.write(BigDecimal.decimal(tol))}")
    AtLeast(k, n, tol)

  def mkAtMost(k: Int, n: Int, tol: Double): Quantifier =
    require(n > 0, "Denominator must be positive")
    require(k >= 0 && k <= n, s"Numerator must be in [0, n]: got k=$k, n=$n")
    require(tol >= 0 && tol <= 1, s"Tolerance must be in [0, 1]: got ${PlainDecimal.write(BigDecimal.decimal(tol))}")
    AtMost(k, n, tol)

  /**
   * Common quantifiers from paper
   *
   * Paper reference: Example 3 (Section 5.2) "We use the following quantifiers in our examples..."
   */
  val almostAll: Quantifier          = About(1, 1, DefaultTolerance)   // Q[~1]
  val aboutHalf: Quantifier          = About(1, 2, DefaultTolerance)   // Q[~#]^{1/2}
  val aboutThreeQuarters: Quantifier = AtLeast(3, 4, DefaultTolerance) // Q[≥]^{3/4}
  val aboutOneThird: Quantifier      = About(1, 3, DefaultTolerance)   // Q[~#]^{1/3}
  val aboutTwoThirds: Quantifier     = AtLeast(2, 3, DefaultTolerance) // Q[≥]^{2/3}

  /**
   * Target proportion (k/n) for a quantifier
   *
   * OCaml pattern: accessor function OCaml reference: fol.ml has helper functions for data
   * extraction
   */
  def targetProportion(q: Quantifier): Double = q match
    case About(k, n, _)   => k.toDouble / n.toDouble
    case AtLeast(k, n, _) => k.toDouble / n.toDouble
    case AtMost(k, n, _)  => k.toDouble / n.toDouble

  /**
   * Check if quantifier accepts a proportion (paper Definition 2)
   *
   * OCaml pattern: predicate function with pattern matching OCaml reference: fol.ml let rec holds
   * (domain,func,pred as m) v fm = match fm with ...
   *
   * Paper reference: Definition 2 (Section 5.2) "A vague query Q x (R, φ) is satisfied with
   * precision ε when:
   *   - Q[~#]^{k/n}: |Prop_D - k/n| ≤ ε
   *   - Q[≥]^{k/n}: Prop_D ≥ k/n - ε
   *   - Q[≤]^{k/n}: Prop_D ≤ k/n + ε"
   *
   * @param q
   *   Quantifier type
   * @param prop
   *   Observed proportion from sample
   * @param epsilon
   *   Precision parameter from sampling (Section 4)
   * @return
   *   true if quantifier accepts proportion
   */
  def accepts(q: Quantifier, prop: Double, epsilon: Double): Boolean =
    require(prop >= 0.0 && prop <= 1.0, s"Proportion must be in [0, 1]: got ${PlainDecimal.write(BigDecimal.decimal(prop))}")
    require(
      epsilon >= 0.0 && epsilon <= 1.0,
      s"Epsilon must be in [0, 1]: got ${PlainDecimal.write(BigDecimal.decimal(epsilon))}",
    )

    q match
      case About(k, n, _) =>
        val target = k.toDouble / n.toDouble
        // Satisfied when: |prop - target| ≤ ε
        val diff   = math.abs(prop - target)
        diff <= epsilon

      case AtLeast(k, n, _) =>
        val threshold = k.toDouble / n.toDouble
        // Satisfied when: prop ≥ threshold - ε
        prop >= threshold - epsilon

      case AtMost(k, n, _) =>
        val threshold = k.toDouble / n.toDouble
        // Satisfied when: prop ≤ threshold + ε
        prop <= threshold + epsilon
    end match

  end accepts

  /**
   * Whether `q` accepts the share `successes / total` (paper Definition 2), judged in exact
   * decimal arithmetic on the two counts and on the tolerance `q` holds. The tolerance is read as
   * the decimal its `Double` prints as, so `0.1` is one tenth.
   *
   * Requires `total > 0` and `0 <= successes <= total`.
   * {{{
   * acceptsCount(mkAtLeast(4, 5, 0.1), 7, 10)  // true: 7/10 is 4/5 - 1/10
   * accepts(mkAtLeast(4, 5, 0.1), 0.7, 0.1)    // false: 0.8 - 0.1 is 0.7000000000000001
   * }}}
   */
  def acceptsCount(q: Quantifier, successes: Int, total: Int): Boolean =
    require(total > 0, s"Total must be positive: got $total")
    require(
      successes >= 0 && successes <= total,
      s"Successes must be in [0, total]: got successes=$successes, total=$total",
    )

    // successes/total - k/n and the tolerance, both multiplied by n * total.
    def excess(k: Int, n: Int): JBigDecimal          =
      JBigDecimal.valueOf(successes.toLong * n - k.toLong * total)
    def allowance(n: Int, tol: Double): JBigDecimal =
      BigDecimal.decimal(tol).bigDecimal.multiply(JBigDecimal.valueOf(n.toLong * total))

    q match
      case About(k, n, tol)   => excess(k, n).abs.compareTo(allowance(n, tol)) <= 0
      case AtLeast(k, n, tol) => excess(k, n).negate.compareTo(allowance(n, tol)) <= 0
      case AtMost(k, n, tol)  => excess(k, n).compareTo(allowance(n, tol)) <= 0

  end acceptsCount

  /** Get tolerance parameter from quantifier */
  def tolerance(q: Quantifier): Double = q match
    case About(_, _, tol)   => tol
    case AtLeast(_, _, tol) => tol
    case AtMost(_, _, tol)  => tol

  /**
   * Acceptance range [lower, upper] for a quantifier.
   *
   * Returns the proportion interval within which `accepts` returns true, computed in `Double`.
   * Clamped to [0, 1].
   *
   *   - About(k,n,ε): [k/n - ε, k/n + ε]
   *   - AtLeast(k,n,ε): [k/n - ε, 1.0]
   *   - AtMost(k,n,ε): [0.0, k/n + ε]
   */
  def acceptanceRange(q: Quantifier): (Double, Double) =
    val target = targetProportion(q)
    val tol    = tolerance(q)
    q match
      case _: About   => (math.max(0.0, target - tol), math.min(1.0, target + tol))
      case _: AtLeast => (math.max(0.0, target - tol), 1.0)
      case _: AtMost  => (0.0, math.min(1.0, target + tol))

  /**
   * Pretty print quantifier in paper notation
   *
   * OCaml pattern: printer function OCaml reference: fol.ml has print_fol_formula
   */
  def prettyPrint(q: Quantifier): String = q match
    case About(k, n, tol)   => s"Q[~#]^{$k/$n}[tol=${PlainDecimal.write(BigDecimal.decimal(tol))}]"
    case AtLeast(k, n, tol) => s"Q[≥]^{$k/$n}[tol=${PlainDecimal.write(BigDecimal.decimal(tol))}]"
    case AtMost(k, n, tol)  => s"Q[≤]^{$k/$n}[tol=${PlainDecimal.write(BigDecimal.decimal(tol))}]"

end Quantifier
