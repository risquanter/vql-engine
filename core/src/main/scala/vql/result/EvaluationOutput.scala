package vql.result

/**
 * A query's result together with the elements it was computed from.
 *
 * Each of the two `Vector`s holds each element once. Its elements are in the order of the domain
 * they come from. `.toSet` is the set of the paper's Definition 2: `D_R` for `rangeElements` and
 * the satisfying part of the sample `S` for `satisfyingElements`.
 *
 * @tparam D
 *   Domain element type
 * @param result
 *   Statistics: satisfied, proportion, CI, counts
 * @param rangeElements
 *   Every element of the query's range, each once, in the domain's order
 * @param satisfyingElements
 *   The evaluated elements the scope holds for, each once, in the domain's order. Under sampled
 *   evaluation these come from the sample alone.
 */
case class EvaluationOutput[D](
  result: VagueQueryResult,
  rangeElements: Vector[D],
  satisfyingElements: Vector[D]):
  /** Convenience: whether the quantifier was satisfied. */
  def satisfied: Boolean = result.satisfied

  /** Convenience: observed or estimated proportion. */
  def proportion: Double = result.proportion
