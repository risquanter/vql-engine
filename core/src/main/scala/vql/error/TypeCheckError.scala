package vql.error

import lexer.{LiteralText, SymbolText, VariableText}
import vql.id.TypeId

/** The term whose sort did not match. */
enum MismatchSite:
  case Variable(name: VariableText)
  case Constant(name: LiteralText)
  case FunctionReturn(name: SymbolText)

  def label: String = this match
    case Variable(name)       => s"variable '${name.value}'"
    case Constant(name)       => s"constant '${name.value}'"
    case FunctionReturn(name) => s"function '${name.value}' return"

/** What kind of catalog symbol a bind error names. */
enum SymbolKind:
  case Predicate
  case Function

/** How a literal is written: a number without quotes, or text between quotes (ADR-026). */
enum LiteralKind:
  case Numeral
  case Text

  def label: String = this match
    case Numeral => "a number written without quotes"
    case Text    => "text written between quotes"

/** Why `QueryBinder` refused a query or a satisfying-set formula. */
enum TypeCheckError:
  case UnknownPredicate(name: SymbolText)
  case UnknownFunction(name: SymbolText)
  case ArityMismatch(symbol: SymbolText, kind: SymbolKind, expected: Int, actual: Int)
  case UnknownConstantOrLiteral(name: LiteralText)
  case TypeMismatch(expected: TypeId, actual: TypeId, site: MismatchSite)
  case UnboundAnswerVar(name: VariableText)
  case UnconstrainedVar(name: VariableText)
  case ConflictingTypes(name: VariableText, left: TypeId, right: TypeId)

  /**
   * A literal reached a sort whose validator takes its kind, and the validator returned `None` for
   * its text. Distinct from [[UnknownConstantOrLiteral]], where the sort has no validator, and from
   * [[LiteralKindMismatch]], where the validator was not called (ADR-015 §4).
   * {{{
   * // Loss takes numerals and reads whole numbers only
   * UnparseableConstant(TypeId("Loss"), LiteralText("0.05")).message
   * // cannot parse '0.05' as Loss
   * }}}
   */
  case UnparseableConstant(sort: TypeId, sourceText: LiteralText)

  /**
   * A literal reached a sort whose validator takes the other kind of literal. The validator was not
   * called (ADR-026).
   * {{{
   * // Loss takes numerals; the query writes "5000000"
   * LiteralKindMismatch(TypeId("Loss"), LiteralKind.Numeral, LiteralText("5000000")).message
   * // Loss takes a number written without quotes: '5000000'
   * }}}
   */
  case LiteralKindMismatch(sort: TypeId, expected: LiteralKind, sourceText: LiteralText)

  /**
   * The quantified variable resolves to a sort that is not one of the catalog's domain types. The
   * sort is structurally valid; it is a value type (scalar attribute) that cannot be iterated over.
   * See ADR-014 §2.
   */
  case TypeNotQuantifiable(sort: TypeId)

  /**
   * A satisfying-set formula bound a free variable other than the single variable the set is
   * evaluated over. The formula's free variables must be exactly that variable (ADR-017 §6).
   */
  case UnexpectedFreeVar(name: VariableText)

  /** The one human-readable sentence for this error. */
  def message: String = this match
    case UnknownPredicate(name)                     => s"unknown predicate: ${name.value}"
    case UnknownFunction(name)                      => s"unknown function: ${name.value}"
    case ArityMismatch(symbol, _, expected, actual) =>
      s"arity mismatch for '${symbol.value}': expected $expected, actual $actual"
    case UnknownConstantOrLiteral(name)             => s"unknown constant or literal: ${name.value}"
    case TypeMismatch(expected, actual, site)       =>
      s"type mismatch in ${site.label}: expected ${expected.value}, actual ${actual.value}"
    case UnboundAnswerVar(name)                     => s"unbound answer variable: ${name.value}"
    case UnconstrainedVar(name)                     => s"unconstrained quantifier variable: ${name.value}"
    case ConflictingTypes(name, left, right)        =>
      s"conflicting inferred types for '${name.value}': ${left.value} vs ${right.value}"
    case UnparseableConstant(sort, sourceText)      =>
      s"cannot parse '${sourceText.value}' as ${sort.value}"
    case LiteralKindMismatch(sort, expected, sourceText) =>
      s"${sort.value} takes ${expected.label}: '${sourceText.value}'"
    case TypeNotQuantifiable(sort)                  =>
      s"type '${sort.value}' is not a domain type and cannot be quantified over"
    case UnexpectedFreeVar(name)                    =>
      s"unexpected free variable '${name.value}': a satisfying-set formula may only mention its one variable"

end TypeCheckError
