package vql.semantics

import lexer.VariableText
import logic.{FOL, Formula}
import vql.error.{QueryError, TypeCheckError}
import vql.logic.ParsedQuery
import vql.result.EvaluationOutput
import vql.sampling.{EvaluationMode, HDRConfig}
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
 * An [[EvaluationMode]] states whether scope evaluation is exact or sampled; range extraction is
 * always exact. The public API returns `Either[QueryError, A]`.
 *
 * `satisfyingSet` is a separate entry point: it evaluates a bare formula with one free variable to
 * its exact satisfying set over that variable's sort, with no quantifier and no sampling (ADR-017).
 *
 * Paper reference: Section 3, Definition 2. [[vql.typed.TypedSemantics]] is the typed evaluation
 * path (ADR-001).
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
   * construction, so no per-query validation runs. Flow: ParsedQuery → bindTyped →
   * TypedSemantics.evaluate.
   *
   * A caller states all three settings: `answerTuple` holds a value for each answer variable and
   * is `Map.empty` for a query with none, `mode` is `EvaluationMode.Exact` or
   * `EvaluationMode.Sampled(params)`, and `hdrConfig` seeds the sample.
   */
  def evaluateTyped(
    query: ParsedQuery,
    folModel: FolModel,
    answerTuple: Map[VariableText, Value],
    mode: EvaluationMode,
    hdrConfig: HDRConfig,
  ): Either[QueryError, EvaluationOutput[Value]] =
    for
      bound  <- bindTyped(query, folModel.catalog)
      output <- TypedSemantics.evaluate(
        query = bound,
        model = folModel.model,
        answerTuple = answerTuple,
        mode = mode,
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
   *
   * The `Vector` holds each element once. Its elements are in the order of the domain they come
   * from. `.toSet` is the set of the paper's Definition 2.
   */
  def satisfyingSet(
    formula: Formula[FOL],
    variable: VariableText,
    folModel: FolModel,
  ): Either[QueryError, Vector[Value]] =
    for
      bound <- QueryBinder
        .bindSatisfyingFormula(formula, variable, folModel.catalog)
        .left
        .map(errors => QueryError.BindError(details = errors))
      (boundFormula, boundVar) = bound
      result <- TypedSemantics.satisfyingSet(boundFormula, boundVar, folModel.model)
    yield result

end VagueSemantics
