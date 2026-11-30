package vql.typed

import lexer.{LiteralText, VariableText}
import vql.quantifier.Quantifier

/** A variable with its sort. */
case class BoundVar(name: VariableText, sort: TypeId)

enum BoundTerm:

  case VarRef(v: BoundVar)

  /**
   * A reference to a named constant declared in [[TypeCatalog.constants]].
   *
   * The constant's value is resolved at evaluation time by the runtime model, which receives the
   * name as a `String` carrier. No other payload is carried in the IR.
   *
   * @param name
   *   The constant's name, the text written between quotes in the query.
   * @param sort
   *   The declared sort of the constant.
   */
  case ConstRef(name: LiteralText, sort: TypeId)

  /**
   * A resolved inline literal from the query text.
   *
   * @param sourceText
   *   The literal as the query wrote it: a numeral's text, or a quoted literal's content.
   * @param sort
   *   The sort the literal was validated against.
   * @param value
   *   The parsed literal carrier produced by the sort's validator, held as `Any` (the consumer's
   *   chosen carrier, e.g. `Long`, `Double`); it flows into `Value.raw` at evaluation time.
   *   Dispatcher lambdas recover the typed view via `Extract[A]` (ADR-015 §2 / ADR-016).
   */
  case LiteralRef(sourceText: LiteralText, sort: TypeId, value: Any)

  case FnApp(name: SymbolName, args: List[BoundTerm], sort: TypeId)

end BoundTerm

case class BoundAtom(name: SymbolName, args: List[BoundTerm])

enum BoundFormula:
  case True
  case False
  case Atom(value: BoundAtom)
  case Not(p: BoundFormula)
  case And(p: BoundFormula, q: BoundFormula)
  case Or(p: BoundFormula, q: BoundFormula)
  case Imp(p: BoundFormula, q: BoundFormula)
  case Iff(p: BoundFormula, q: BoundFormula)
  case Forall(v: BoundVar, body: BoundFormula)
  case Exists(v: BoundVar, body: BoundFormula)

/**
 * The typed intermediate language for one vague query (ADR-001 §3).
 *
 * `range` is a sort-checked range formula: it selects the population the quantifier ranges over. A
 * single-atom range is a `BoundFormula.Atom`; the range semantics — compound population,
 * closed-world negation over the active domain — are specified in ADR-017.
 */
case class BoundQuery(
  quantifier: Quantifier,
  variable: BoundVar,
  range: BoundFormula,
  scope: BoundFormula,
  answerVars: List[BoundVar] = Nil)
