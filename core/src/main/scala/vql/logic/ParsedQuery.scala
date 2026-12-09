package vql.logic

import lexer.VariableText
import logic.{FOL, FOLUtil, Formula, Term}
import parser.SourcePosition
import vql.error.{QueryError, QueryException}
import vql.error.QueryError.ValidationProblem
import vql.quantifier.Quantifier

/**
 * Vague quantifier query from paper Definition 1 (Section 5.2)
 *
 * Syntax: Q x (R(x,y'), φ(x,y))
 *
 * OCaml-style: case class for product type (like FOL) OCaml reference: fol.ml has "type fol = R of
 * string * term list"
 *
 * Paper reference: Definition 1 (Section 5.2) "A vague query is of the form Q x (R(x,y'), φ(x,y))
 * where:
 *   - Q is a vague quantifier Q[op]^{k/n}
 *   - x is the quantified variable
 *   - R(x,y') is the range formula
 *   - φ(x,y) is the scope predicate (FOL formula)
 *   - y are answer variables (y' ⊆ y)"
 *
 * The range is a full FOL formula (ADR-017): its satisfying set over the quantified variable's sort
 * is the population the quantifier ranges over. A single-atom range is `Formula.Atom(R(x, y'))`.
 *
 * @param quantifier
 *   Type of vague quantifier (Q[op]^{k/n})
 * @param variable
 *   Quantified variable (x)
 * @param range
 *   Range formula R(x,y') as a FOL formula
 * @param scope
 *   Scope predicate φ(x,y) as FOL formula
 * @param answerVars
 *   Free variables y (answer variables)
 */
case class ParsedQuery(
  quantifier: Quantifier,
  variable: VariableText,
  range: Formula[FOL],
  scope: Formula[FOL],
  answerVars: List[VariableText]):

  /**
   * Free variables of the range formula R(x,y').
   *
   * Inner range quantifiers bind their own variables, so those are excluded (ADR-017 §4):
   * validation is stated over the free variables via `FOLUtil.fvFOL`.
   */
  def rangeVars: Set[VariableText] =
    FOLUtil.fvFOL(range).map(VariableText.of).toSet

  /**
   * All variables occurring in the scope formula φ(x,y), free and bound.
   *
   * Uses `FOLUtil.varFOL`, which includes variables bound by inner `forall`/`exists` — this reports
   * every variable appearing in the scope regardless of binding.
   */
  def scopeVars: Set[VariableText] =
    FOLUtil.varFOL(scope).map(VariableText.of).toSet

  /**
   * Check if query is Boolean (no answer variables)
   *
   * Paper reference: Example 3 distinguishes Boolean vs unary queries
   */
  def isBoolean: Boolean = answerVars.isEmpty

  /** Check if query is unary (single answer variable) */
  def isUnary: Boolean = answerVars.length == 1

end ParsedQuery

object ParsedQuery:

  /**
   * Smart constructor with validation (ADR-017 §4).
   *
   * OCaml reference: formulas.ml has mk_* constructors OCaml pattern: let mk_and p q = And(p,q)
   *
   * Validation, in this order:
   *   1. `y` holds at most [[MaxAnswerVariables]] names;
   *   2. the quantified variable `x` must occur free in `r`;
   *   3. every other free variable of `r` must be an answer variable (`y' ⊆ y`);
   *   4. every free variable of `phi` other than `x` must be an answer variable.
   *
   * @param q
   *   Quantifier Q[op]^{k/n}
   * @param x
   *   Quantified variable
   * @param r
   *   Range formula R(x,y')
   * @param phi
   *   Scope predicate φ(x,y)
   * @param y
   *   Answer variables
   * @return
   *   Validated ParsedQuery
   * @throws QueryException
   *   if validation fails
   */
  def mk(
    q: Quantifier,
    x: VariableText,
    r: Formula[FOL],
    phi: Formula[FOL],
    y: List[VariableText],
  ): ParsedQuery =
    if y.lengthCompare(MaxAnswerVariables) > 0 then
      throw QueryException(
        QueryError.ValidationError(ValidationProblem.TooManyAnswerVariables(MaxAnswerVariables), SourcePosition.Unknown)
      )

    val query = ParsedQuery(q, x, r, phi, y)

    val rangeVariables = query.rangeVars

    // Validation: x must occur free in the range formula
    if !rangeVariables.contains(x) then
      val (kept, omitted) = ValidationProblem.keepNames(rangeVariables)
      throw QueryException(
        QueryError.ValidationError(
          ValidationProblem.QuantifiedVariableNotInRange(x, kept, omitted),
          SourcePosition.Unknown,
        )
      )

    // Paper constraint: y' ⊆ y (free range vars minus x ⊆ answer vars)
    if !(rangeVariables - x).subsetOf(y.toSet) then
      val (kept, omitted) = ValidationProblem.keepNames(rangeVariables - x)
      throw QueryException(
        QueryError.ValidationError(
          ValidationProblem.RangeVariablesNotAnswered(kept, omitted, y),
          SourcePosition.Unknown,
        )
      )

    // Paper constraint: the scope φ(x,y) has no free variable beyond x and y
    val strayScopeVariables = FOLUtil.fvFOL(phi).map(VariableText.of).toSet - x -- y
    if strayScopeVariables.nonEmpty then
      val (kept, omitted) = ValidationProblem.keepNames(strayScopeVariables)
      throw QueryException(
        QueryError.ValidationError(
          ValidationProblem.ScopeVariablesNotAnswered(kept, omitted, y),
          SourcePosition.Unknown,
        )
      )

    query

  end mk

  /** The most answer variables a query holds. Chosen by the library's owner: a realistic query has none to three. */
  val MaxAnswerVariables: Int = 4

  /**
   * Single-atom source-compatibility overload: wraps a bare range atom in `Formula.Atom` before
   * validation (ADR-017 §5).
   */
  def mk(
    q: Quantifier,
    x: VariableText,
    r: FOL,
    phi: Formula[FOL],
    y: List[VariableText],
  ): ParsedQuery =
    mk(q, x, Formula.Atom(r), phi, y)

  /**
   * Example: q₁ from paper (Boolean query)
   *
   * Q[≥]^{3/4} x (country(x), ∃y (hasGDP_agr(x,y) ∧ y≤20))
   *
   * Paper reference: Example 3, query q₁ "Do at least about three quarters of countries have
   * agricultural GDP ≤ 20%?"
   */
  def example1: ParsedQuery =
    import Formula.*, Term.*
    ParsedQuery(
      quantifier = Quantifier.mkAtLeast(3, 4, Quantifier.DefaultTolerance),
      variable = VariableText.of("x"),
      range = Atom(FOL("country", List(mkVar("x")))),
      scope = mkExists(
        "y",
        And(
          Atom(FOL("hasGDP_agr", List(mkVar("x"), mkVar("y")))),
          Atom(FOL("<=", List(mkVar("y"), mkNumeral("20")))),
        ),
      ),
      answerVars = Nil, // Boolean query
    )

  end example1

  /**
   * Example: q₃ skeleton from paper (Unary query with answer variable)
   *
   * Q[~#]^{1/2} x (capital(x), ...)(y)
   *
   * Paper reference: Example 3, query q₃ "About half of capitals satisfy some property, grouped by
   * country y"
   */
  def example3Skeleton: ParsedQuery =
    import Formula.*, Term.*
    ParsedQuery(
      quantifier = Quantifier.mkAbout(1, 2, Quantifier.DefaultTolerance),
      variable = VariableText.of("x"),
      range = Atom(FOL("capital", List(mkVar("x")))),
      scope = True, // Placeholder - would be complex formula
      answerVars = List(VariableText.of("y")),
    )

  /** Simple example: about half of countries are large */
  def simpleExample: ParsedQuery =
    import Formula.*, Term.*
    ParsedQuery(
      quantifier = Quantifier.aboutHalf,
      variable = VariableText.of("x"),
      range = Atom(FOL("country", List(mkVar("x")))),
      scope = Atom(FOL("large", List(mkVar("x")))),
      answerVars = Nil,
    )

end ParsedQuery
