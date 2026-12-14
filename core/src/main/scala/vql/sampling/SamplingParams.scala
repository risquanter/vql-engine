package vql.sampling

import util.PlainDecimal

/**
 * Statistical precision parameters for proportion estimation.
 *
 * Controls sample-size calculation and confidence intervals. Separated from PRNG configuration (see
 * [[HDRConfig]]) following the single-responsibility principle.
 *
 * Based on Fermüller, Hofer, and Ortiz (2017). "Querying with Vague Quantifiers Using Probabilistic
 * Semantics"
 *
 * @param epsilon
 *   Maximum error tolerance (ε) for proportion estimates. Smaller values require larger sample
 *   sizes. [[SamplingParams.default]] holds 0.1.
 *
 * @param alpha
 *   Significance level (α) for confidence intervals. Probability that true proportion falls outside
 *   confidence interval. [[SamplingParams.default]] holds 0.05, for 95% confidence.
 */
case class SamplingParams(
  epsilon: Double,
  alpha: Double):
  require(
    epsilon > 0 && epsilon < 1,
    s"Epsilon must be in (0,1), got ${PlainDecimal.write(BigDecimal.decimal(epsilon))}",
  )
  require(
    NormalApprox.hasCriticalValue(alpha),
    s"Alpha must be in (0,1) and large enough for a critical value, got ${PlainDecimal.write(BigDecimal.decimal(alpha))}",
  )

  /**
   * The two-tailed critical value of `alpha`, [[NormalApprox.twoTailedCritical]]:
   *   - α = 0.05 → z ≈ 1.960 (95% confidence)
   *   - α = 0.01 → z ≈ 2.576 (99% confidence)
   *   - α = 0.10 → z ≈ 1.645 (90% confidence)
   */
  def zScore: Double = NormalApprox.twoTailedCritical(alpha)

end SamplingParams

object SamplingParams:
  /** 10% error, 95% confidence. */
  val default: SamplingParams = SamplingParams(
    epsilon = 0.1,
    alpha = 0.05,
  )

  /** Conservative: 5% error, 99% confidence. */
  val conservative: SamplingParams = SamplingParams(
    epsilon = 0.05,
    alpha = 0.01,
  )

  /** Fast: 15% error, 90% confidence. */
  val fast: SamplingParams = SamplingParams(
    epsilon = 0.15,
    alpha = 0.10,
  )

end SamplingParams

/** How many of a range's elements the scope is evaluated on. */
enum EvaluationMode:
  /**
   * Every element. For a range that holds an element, the proportion is the true one and its
   * interval is that one value.
   */
  case Exact

  /** A sample whose size `params` sets. */
  case Sampled(params: SamplingParams)

/**
 * HDR PRNG configuration — the 4-layer seed hierarchy from ADR-003.
 *
 * Maps directly to the HDR generate call:
 * {{{
 * HDR.generate(counter, entityId, varId, seed3, seed4)
 * }}}
 *
 * Different use cases drive different random streams by varying entity/variable IDs:
 *
 * '''Register simulation (ADR-003):'''
 * {{{
 * // Layer 2: entity isolation — each risk node gets its own stream
 * entityId = leaf.id.hashCode.toLong
 *
 * // Layer 3: variable isolation — occurrence vs loss are uncorrelated
 * occurrenceVarId = riskHash + 1000L
 * lossVarId       = riskHash + 2000L
 *
 * // Layer 4: global seeds from SimulationConfig
 * seed3 = config.defaultSeed3
 * seed4 = config.defaultSeed4
 * }}}
 *
 * '''Vague quantifier evaluation:'''
 * {{{
 * // Layer 2: entity isolation — each tree/workspace gets its own stream
 * entityId = treeId.hashCode.toLong
 *
 * // Layer 3: variable isolation — each query gets its own stream
 * varId = queryHash
 *
 * // Layer 4: global seeds from SimulationConfig
 * seed3 = config.defaultSeed3
 * seed4 = config.defaultSeed4
 * }}}
 *
 * @param entityId
 *   Entity identifier — isolates random streams per entity. In register: hash of risk node ID. In
 *   query evaluation: hash of tree/workspace ID.
 * @param varId
 *   Variable identifier — isolates streams per use case. In register: occurrence (+1000) vs loss
 *   (+2000). In query evaluation: hash of the query.
 * @param seed3
 *   Global seed 3 — from application config (REGISTER_SEED3). Changing this changes ALL random
 *   streams.
 * @param seed4
 *   Global seed 4 — from application config (REGISTER_SEED4). Second global axis for additional
 *   variation.
 */
case class HDRConfig(
  entityId: Long,
  varId: Long,
  seed3: Long,
  seed4: Long)

object HDRConfig:
  /** All four seeds zero, for a caller that needs no entity or variable isolation. */
  val default: HDRConfig = HDRConfig(
    entityId = 0L,
    varId = 0L,
    seed3 = 0L,
    seed4 = 0L,
  )
