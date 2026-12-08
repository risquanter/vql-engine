package vql.error

import lexer.{LiteralText, VariableText}
import parser.{ParseError as FoundationParseError, SourcePosition}
import vql.id.{SymbolName, TypeId}

/**
 * Structured error types for vague quantifier evaluation.
 *
 * Encoded as a `sealed trait` with `case class` variants (not an `enum`) because each variant
 * overrides `formatted` and/or `context` with distinct body logic. An `enum` would require a
 * central match dispatch for those methods, which is less maintainable when the override bodies
 * differ structurally. Uniform variants ([[TypeCheckError]], [[RuntimeModelError]]) use `enum` per
 * ADR-006.
 *
 * This error hierarchy provides:
 *   - Type-safe error handling without exceptions
 *   - Composable error messages
 *   - Effect-system agnostic (works with Either, Try, ZIO, cats-effect)
 *   - No external dependencies (pure Scala 3)
 *
 * Usage with Either:
 * {{{
 * def parse(input: String): Either[QueryError, ParsedQuery] = ???
 * }}}
 *
 * Usage with ZIO (user's choice):
 * {{{
 * import zio.*
 * def parse(input: String): IO[QueryError, ParsedQuery] = ???
 * }}}
 *
 * Usage with cats-effect (user's choice):
 * {{{
 * import cats.effect.IO
 * def parse(input: String): IO[ParsedQuery] = ???  // Can handle QueryError
 * }}}
 */
sealed trait QueryError:
  /** Human-readable error message */
  def message: String

  /** Optional context information */
  def context: Map[String, String] = Map.empty

  /** This error as an exception. */
  def toThrowable: Throwable = QueryException(this)

  /** Pretty-print error with context */
  def formatted: String =
    val ctx = if context.isEmpty then ""
    else context.map { case (k, v) => s"  $k: $v" }.mkString("\n", "\n", "")
    s"$message$ctx"

end QueryError

object QueryError:

  // ==================== Parsing Errors ====================

  /** `VagueQueryParser.parse` refused the query's text. */
  case class ParseError(refusal: ParseRefusal, position: SourcePosition) extends QueryError:
    def message: String = refusal.message

    override def formatted: String = position match
      case SourcePosition.At(offset) => s"Parse error at position $offset: $message"
      case SourcePosition.Unknown    => s"Parse error: $message"

  // ==================== Validation Errors ====================

  /**
   * Why a well-formed query is refused: it breaks a rule `ParsedQuery.mk` enforces on the range,
   * the scope or the answer variables (ADR-017 §4), or its answer tuple lacks a value or holds one
   * of another sort.
   */
  enum ValidationProblem:
    /**
     * `rangeVariables` holds at most [[ValidationProblem.NamesKept]] of the range's free variables,
     * in name order, and `omitted` counts those cut.
     */
    case QuantifiedVariableNotInRange(variable: VariableText, rangeVariables: List[VariableText], omitted: Int)

    /**
     * `rangeVariables` holds at most [[ValidationProblem.NamesKept]] of the range's free variables
     * other than the quantified one, in name order, and `omitted` counts those cut.
     */
    case RangeVariablesNotAnswered(rangeVariables: List[VariableText], omitted: Int, answerVariables: List[VariableText])

    /**
     * `scopeVariables` holds at most [[ValidationProblem.NamesKept]] of the scope's free variables
     * that are neither the quantified variable nor an answer variable, in name order, and `omitted`
     * counts those cut.
     */
    case ScopeVariablesNotAnswered(scopeVariables: List[VariableText], omitted: Int, answerVariables: List[VariableText])

    /** More than `limit` answer variables. */
    case TooManyAnswerVariables(limit: Int)
    case MissingAnswerValue(variable: VariableText)
    case AnswerSortMismatch(variable: VariableText, expected: TypeId, actual: TypeId)

    /** The part of the query or its input the problem lies in. */
    def field: String = this match
      case QuantifiedVariableNotInRange(_, _, _) => "quantified_variable"
      case RangeVariablesNotAnswered(_, _, _)    => "answer_variables"
      case ScopeVariablesNotAnswered(_, _, _)    => "answer_variables"
      case TooManyAnswerVariables(_)             => "answer_variables"
      case MissingAnswerValue(_)                 => "answer_tuple"
      case AnswerSortMismatch(_, _, _)           => "answer_tuple"

    def message: String = this match
      case QuantifiedVariableNotInRange(variable, _, _)                        =>
        s"Quantified variable '${variable.value}' must occur free in the range formula"
      case RangeVariablesNotAnswered(rangeVariables, omitted, answerVariables) =>
        val shown = FoundationParseError.andMore(rangeVariables.map(_.value).mkString(","), omitted)
        s"Range variables $shown must be subset of answer variables ${answerVariables.map(_.value).mkString(",")}"
      case ScopeVariablesNotAnswered(scopeVariables, omitted, answerVariables) =>
        val shown = FoundationParseError.andMore(scopeVariables.map(_.value).mkString(","), omitted)
        s"Scope variables $shown must be the quantified variable or answer variables ${answerVariables.map(_.value).mkString(",")}"
      case TooManyAnswerVariables(limit)                                       =>
        s"A query holds at most $limit answer variables"
      case MissingAnswerValue(variable)                                        =>
        s"Missing answer tuple value for '${variable.value}'"
      case AnswerSortMismatch(variable, expected, actual)                      =>
        s"Type mismatch for answer variable '${variable.value}': expected ${expected.value}, actual ${actual.value}"

  end ValidationProblem

  object ValidationProblem:

    /** The names a validation refusal lists. Chosen by this library: as many as a trailing-tokens refusal shows tokens. */
    val NamesKept: Int = 8

    /**
     * `names` in name order, cut to [[NamesKept]], with the count of the names cut.
     * {{{
     * keepNames(Set("c", "a", "b").map(VariableText.of)) == (List("a", "b", "c").map(VariableText.of), 0)
     * }}}
     */
    def keepNames(names: Set[VariableText]): (List[VariableText], Int) =
      FoundationParseError.keepFirst(names.toList.sortBy(_.value), NamesKept)

  end ValidationProblem

  /** Validation error (well-formed but invalid query, or an answer tuple that does not fit it) */
  case class ValidationError(problem: ValidationProblem, position: SourcePosition) extends QueryError:
    def message: String = problem.message

    override def formatted: String = s"Validation error in '${problem.field}': $message"

  // ==================== Evaluation Errors ====================

  /** Why evaluation of a bound query stopped. */
  enum EvaluationFailure:
    /**
     * The dispatcher refused a predicate. `dispatcherMessage` is the dispatcher's text, unchanged.
     * It is written for a log, has no bounded length, and can hold consumer data. A consumer that
     * shows refusals to its users writes its own sentence.
     */
    case PredicateRefused(name: SymbolName, dispatcherMessage: String)

    /**
     * The dispatcher refused a function. `dispatcherMessage` is the dispatcher's text, unchanged.
     * It is written for a log, has no bounded length, and can hold consumer data. A consumer that
     * shows refusals to its users writes its own sentence.
     */
    case FunctionRefused(name: SymbolName, dispatcherMessage: String)
    case VariableSortMismatch(variable: VariableText, expected: TypeId, actual: TypeId)

    /** The step of evaluation that stopped. */
    def phase: String = this match
      case PredicateRefused(name, _)     => s"predicate:${name.value}"
      case FunctionRefused(name, _)      => s"function:${name.value}"
      case VariableSortMismatch(_, _, _) => "typed_term"

    def message: String = this match
      case PredicateRefused(_, dispatcherMessage)           => dispatcherMessage
      case FunctionRefused(_, dispatcherMessage)            => dispatcherMessage
      case VariableSortMismatch(variable, expected, actual) =>
        s"Variable '${variable.value}' has type ${actual.value}, expected ${expected.value}"

  end EvaluationFailure

  /** Error during query evaluation */
  case class EvaluationError(failure: EvaluationFailure) extends QueryError:
    def message: String = failure.message

    override def formatted: String = s"Evaluation error in ${failure.phase}: $message"

  // ==================== FOL Semantics Errors ====================

  /**
   * Defensive fallback raised when evaluation reaches a type with no registered domain, despite
   * passing binding. In a correctly wired system this should not be reachable:
   * [[vql.typed.RuntimeModel.validateAgainst]] enforces domain coverage before queries are served.
   * See also: [[vql.typed.TypedSemantics]]
   */
  case class DomainNotFoundError(
    typeName: TypeId,
    availableTypes: Set[TypeId])
    extends QueryError:
    def message = s"No domain found for type '${typeName.value}'"

    /** The names in `availableTypes`, sorted so the text does not follow the set's order. */
    private def availableText: String = availableTypes.toList.map(_.value).sorted.mkString(", ")

    override val context = Map(
      "type"      -> typeName.value,
      "available" -> availableText,
    )

    override def formatted: String =
      s"No domain found for type '${typeName.value}'. " +
        s"Available types with domains: $availableText"

  /**
   * Raised during the typed bind phase when a constant or literal token is not found in the
   * TypeCatalog: the name is neither a registered constant nor does a literal validator exist for
   * the expected sort. A user query error.
   *
   * Distinguished from [[BindError]] (which covers arity/type mismatches) so callers can surface
   * targeted "did you mean …" guidance.
   */
  case class UnknownConstantOrLiteralError(name: LiteralText) extends QueryError:
    def message          = s"Unknown constant or literal: '${name.value}'"
    override val context = Map("constant" -> name.value)

  /**
   * Raised when a query fails the typed bind phase (type-check errors). A user query error.
   *
   * Carries the binder's [[TypeCheckError]] values unchanged, every one the binder accumulated.
   * `messages` derives the human-readable string list from them, so the two never drift.
   */
  case class BindError(
    details: List[TypeCheckError])
    extends QueryError:
    def messages: List[String] = details.map(_.message)
    def message                = s"Query type-checking failed: ${messages.mkString("; ")}"
    override val context       = Map("errors" -> messages.mkString("; "))

  /**
   * Raised when `RuntimeModel.validateAgainst` fails (dispatcher or domain coverage gaps).
   * Indicates a wiring error, not a query error. Carries every [[RuntimeModelError]] found;
   * `errors` derives their sentences.
   */
  case class ModelValidationError(
    details: List[RuntimeModelError])
    extends QueryError:
    def errors: List[String] = details.map(_.message)
    def message          = s"Runtime model validation failed: ${errors.mkString("; ")}"
    override val context = Map("errors" -> errors.mkString("; "))

  /**
   * Unbound variable in valuation. `boundVariables` holds the names bound at that point: the
   * query's variables and the keys of the caller's answer tuple.
   */
  case class UnboundVariableError(
    variableName: VariableText,
    boundVariables: Set[VariableText])
    extends QueryError:
    def message = s"Unbound variable: '${variableName.value}'"

    override val context = Map(
      "variable"        -> variableName.value,
      "bound_variables" -> boundVariables.map(_.value).toList.sorted.mkString(", "),
    )

end QueryError

/** A `QueryError` as an exception, for code that throws behind an `Either` boundary (ADR-002). */
case class QueryException(error: QueryError) extends Exception(error.formatted):
  def getError: QueryError = error
