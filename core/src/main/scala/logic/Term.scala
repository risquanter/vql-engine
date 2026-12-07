package logic

import lexer.{LiteralText, SymbolText, TokenText, VariableText}
import util.StringUtil

/**
 * Terms in first-order logic
 *
 * Corresponds to OCaml: type term = Var of string | Fn of string * term list
 *
 * `Const` and `Numeral` refine Harrison's `Fn(c, [])`: a constant written between quotes, and a
 * number written without them (ADR-026, recorded under ADR-007's review criterion).
 *
 * The case constructors are closed to this package. Outside it a term is built by [[Term.mkVar]],
 * [[Term.mkFn]], [[Term.mkConst]] or [[Term.mkNumeral]], each of which refuses a name no query text
 * can produce, and is read by pattern matching on the cases as usual.
 */
enum Term:
  /** Variable: x, y, foo, etc. */
  case Var private[logic] (name: String)

  /**
   * Function application: f(t1, ..., tn)
   */
  case Fn private[logic] (name: String, args: List[Term])

  /** Text written between quotes: the content, without the quotes. */
  case Const private[logic] (name: String)

  /** A number written without quotes: digits, or digits `.` digits. */
  case Numeral private[logic] (text: String)

object Term:

  /**
   * A variable. Throws `IllegalArgumentException` for a name no query text can produce. It has no
   * OCaml origin: `fol.ml` applies the constructor `Var` directly.
   */
  def mkVar(name: String): Term =
    require(VariableText.admits(name), "A variable name must be a word or a decimal")
    Var(name)

  /**
   * A function application. Throws `IllegalArgumentException` for a name no query text can produce.
   * It has no OCaml origin: `fol.ml` applies the constructor `Fn` directly.
   */
  def mkFn(name: String, args: List[Term]): Term =
    require(SymbolText.admitsFunction(name), "A function name must be a word, a decimal or a term operator")
    Fn(name, args)

  /**
   * A constant. Throws `IllegalArgumentException` for text outside the literal alphabet, or longer
   * than the `TokenText.MaxLength` characters a quoted literal holds. It has no OCaml origin.
   */
  def mkConst(name: String): Term =
    require(
      LiteralText.admits(name) && name.length <= TokenText.MaxLength,
      s"A constant must stay within the literal alphabet and ${TokenText.MaxLength} characters",
    )
    Const(name)

  /**
   * A numeral. Throws `IllegalArgumentException` unless `StringUtil.isNumeral(text)` and the text is
   * within the length of a word or a decimal. It has no OCaml origin.
   */
  def mkNumeral(text: String): Term =
    require(
      StringUtil.isNumeral(text) && VariableText.admits(text),
      "A numeral is digits, or digits.digits, within the length of a word or a decimal",
    )
    Numeral(text)

  /**
   * Example from fol.ml: sqrt(1 - cos(power(x + y, 2)))
   *
   * The numbers 1 and 2 are [[Term.Numeral]]s, where `fol.ml` writes `Fn("1", [])`.
   */
  def example: Term =
    Fn(
      "sqrt",
      List(
        Fn(
          "-",
          List(
            Numeral("1"),
            Fn(
              "cos",
              List(
                Fn(
                  "power",
                  List(
                    Fn("+", List(Var("x"), Var("y"))),
                    Numeral("2"),
                  ),
                )
              ),
            ),
          ),
        )
      ),
    )

end Term
