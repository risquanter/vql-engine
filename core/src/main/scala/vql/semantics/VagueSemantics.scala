package vql.semantics

import lexer.VariableText
import logic.{FOL, Formula}
import vql.error.{QueryError, TypeCheckError}
import vql.logic.ParsedQuery
import vql.result.EvaluationOutput
import vql.sampling.{HDRConfig, SamplingParams}
import vql.typed.{
  BoundQuery,
  FolModel,
  QueryBinder,
  TypeCatalog,
  TypedSemantics,
  Value,
}

/**
 * Vague quantifier semantics evaluation — thin facade over the typed pipeline.
 *
 * A string-parsed [[ParsedQuery]] is bound against a [[TypeCatalog]] and evaluated against a
 * [[FolModel]] through the many-sorted typed backend:
 *
 *   1. `bindTyped` — type-check variable sorts against the catalog, producing a [[BoundQuery]].
 *   2. `evaluateTyped` — run the bound query against the model's dispatchers and domains via
 *      [[vql.typed.TypedSemantics]].
 *
 * `SamplingParams` controls whether scope evaluation is exact or sampled; range extraction is
 * always exact. The public API returns `Either[QueryError, A]`.
 *
 * `satisfyingSet` is a separate entry point: it evaluates a bare formula with one free variable to
 * its exact satisfying set over that variable's sort, with no quantifier and no sampling (ADR-017
 * §6).
 *
 * Paper reference: Section 3, Definition 2 See also: [[vql.typed.TypedSemantics]] for the canonical
 * typed evaluation path (ADR-001)
 */
object VagueSemantics:

  /**
   * Bind a parsed query into the typed IL (type-checks variable sorts against the catalog).
   *
   * Canonical bind entrypoint; runtime evaluation follows in `evaluateTyped`.
   */
  def bindTyped(
    query: ParsedQuery,
    catalog: TypeCatalog,
  ): Either[QueryError, BoundQuery] =
    QueryBinder
      .bind(query, catalog)
      .left
      .map { errors =>
        val unknowns = errors.collect { case TypeCheckError.UnknownConstantOrLiteral(name) => name }
        val others   = errors.filterNot {
          case _: TypeCheckError.UnknownConstantOrLiteral => true; case _ => false
        }
        (others, unknowns) match
          case (Nil, first :: _) => QueryError.UnknownConstantOrLiteralError(first)
          case _                 => QueryError.BindError(details = errors)
      }

  /**
   * Evaluate a parsed query through the typed pipeline using a pre-validated [[FolModel]].
   *
   * Model validation (dispatcher coverage + domain registration) is guaranteed by [[FolModel]]
   * construction — this overload skips per-query re-validation. Canonical flow: ParsedQuery →
   * bindTyped → TypedSemantics.evaluate
   */
  def evaluateTyped(
    query: ParsedQuery,
    folModel: FolModel,
    answerTuple: Map[VariableText, Value] = Map.empty,
    samplingParams: SamplingParams = SamplingParams.exact,
    hdrConfig: HDRConfig = HDRConfig.default,
  ): Either[QueryError, EvaluationOutput[Value]] =
    for
      bound  <- bindTyped(query, folModel.catalog)
      output <- TypedSemantics.evaluate(
        query = bound,
        model = folModel.model,
        answerTuple = answerTuple,
        samplingParams = samplingParams,
        hdrConfig = hdrConfig,
      )
    yield output

  /**
   * Evaluate a bare formula with one free variable to its exact satisfying set over that variable's
   * sort (ADR-017 §6).
   *
   * The formula is bound from an empty environment; its free variables must be exactly `variable`,
   * whose inferred sort must be a domain type. Enumeration over that domain is exhaustive and
   * deterministic — there are no sampling parameters. Input is a pre-parsed [[logic.Formula]];
   * callers with query text parse it via `FOLParser.parse` and map the foundation parse error at
   * their own boundary.
   */
  def satisfyingSet(
    formula: Formula[FOL],
    variable: VariableText,
    folModel: FolModel,
  ): Either[QueryError, Set[Value]] =
    for
      bound <- QueryBinder
        .bindSatisfyingFormula(formula, variable, folModel.catalog)
        .left
        .map(errors => QueryError.BindError(details = errors))
      (boundFormula, boundVar) = bound
      result <- TypedSemantics.satisfyingSet(boundFormula, boundVar, folModel.model)
    yield result

end VagueSemantics
