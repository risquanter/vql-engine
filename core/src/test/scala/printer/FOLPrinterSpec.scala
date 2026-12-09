package printer

import logic.{FOL, Formula, Term}
import munit.FunSuite
import parser.FOLParser
import printer.FOLPrinter.*

/**
 * Test suite for FOL Pretty Printer
 *
 * Tests:
 *   - Term printing (variables, constants, functions, infix operators)
 *   - Atom printing (predicates, infix relations)
 *   - Formula printing (connectives, quantifiers, precedence)
 *   - Round-trip parsing (parse then print should produce equivalent formula)
 */
class FOLPrinterSpec extends FunSuite:

  /** Unwrap a parse expected to succeed. */
  private def parseOk(s: String): Formula[FOL] =
    FOLParser.parse(s).fold(e => fail(s"parse failed: ${e.message}"), identity)

  // ==================== Term Printing Tests ====================

  test("print variable") {
    val tm = Term.mkVar("x")
    assertEquals(printTerm(tm, 0), "x")
  }

  test("print constant") {
    val tm = Term.mkConst("42")
    assertEquals(printTerm(tm, 0), "\"42\"")
  }

  test("print numeral") {
    assertEquals(printTerm(Term.mkNumeral("42"), 0), "42")
    assertEquals(printTerm(Term.mkNumeral("0.05"), 0), "0.05")
  }

  test("print constants between quotes, the empty one included") {
    assertEquals(printTerm(Term.mkConst("IT Risk"), 0), "\"IT Risk\"")
    assertEquals(printTerm(Term.mkConst("0.05"), 0), "\"0.05\"")
    assertEquals(printTerm(Term.mkConst(""), 0), "\"\"")
  }

  test("print nullary function") {
    val tm = Term.mkFn("c", Nil)
    assertEquals(printTerm(tm, 0), "c()")
  }

  test("print unary function") {
    val tm = Term.mkFn("f", List(Term.mkVar("x")))
    assertEquals(printTerm(tm, 0), "f(x)")
  }

  test("print binary function") {
    val tm = Term.mkFn("f", List(Term.mkVar("x"), Term.mkVar("y")))
    assertEquals(printTerm(tm, 0), "f(x, y)")
  }

  test("print nested function") {
    val tm = Term.mkFn("f", List(Term.mkFn("g", List(Term.mkVar("x")))))
    assertEquals(printTerm(tm, 0), "f(g(x))")
  }

  test("print infix plus") {
    val tm = Term.mkFn("+", List(Term.mkVar("x"), Term.mkVar("y")))
    assertEquals(printTerm(tm, 0), "x + y")
  }

  test("print infix multiply") {
    val tm = Term.mkFn("*", List(Term.mkVar("x"), Term.mkVar("y")))
    assertEquals(printTerm(tm, 0), "x * y")
  }

  test("print nested infix operators") {
    val tm = Term.mkFn(
      "+",
      List(
        Term.mkVar("x"),
        Term.mkFn("*", List(Term.mkVar("y"), Term.mkVar("z"))),
      ),
    )
    assertEquals(printTerm(tm, 0), "x + y * z")
  }

  test("print cons operator") {
    val tm = Term.mkFn("::", List(Term.mkVar("x"), Term.mkVar("xs")))
    assertEquals(printTerm(tm, 0), "x :: xs")
  }

  // ==================== Atom Printing Tests ====================

  test("print nullary predicate") {
    val atom = FOL("P", Nil)
    assertEquals(printAtom(atom), "P")
  }

  test("print unary predicate") {
    val atom = FOL("P", List(Term.mkVar("x")))
    assertEquals(printAtom(atom), "P(x)")
  }

  test("print binary predicate") {
    val atom = FOL("P", List(Term.mkVar("x"), Term.mkVar("y")))
    assertEquals(printAtom(atom), "P(x, y)")
  }

  test("print equality") {
    val atom = FOL("=", List(Term.mkVar("x"), Term.mkVar("y")))
    assertEquals(printAtom(atom), "x = y")
  }

  test("print less than") {
    val atom = FOL("<", List(Term.mkVar("x"), Term.mkVar("y")))
    assertEquals(printAtom(atom), "x < y")
  }

  test("print less than or equal") {
    val atom = FOL("<=", List(Term.mkVar("x"), Term.mkVar("y")))
    assertEquals(printAtom(atom), "x <= y")
  }

  test("print greater than") {
    val atom = FOL(">", List(Term.mkVar("x"), Term.mkVar("y")))
    assertEquals(printAtom(atom), "x > y")
  }

  test("print complex infix relation") {
    val atom = FOL(
      "<",
      List(
        Term.mkVar("x"),
        Term.mkFn("+", List(Term.mkVar("y"), Term.mkNumeral("1"))),
      ),
    )
    assertEquals(printAtom(atom), "x < y + 1")
  }

  // ==================== Formula Printing Tests ====================

  test("print false") {
    assertEquals(printFormula(Formula.False, 0), "false")
  }

  test("print true") {
    assertEquals(printFormula(Formula.True, 0), "true")
  }

  test("print atomic formula") {
    val fm = Formula.Atom(FOL("P", List(Term.mkVar("x"))))
    assertEquals(printFormula(fm, 0), "P(x)")
  }

  test("print negation") {
    val fm = Formula.Not(Formula.Atom(FOL("P", List(Term.mkVar("x")))))
    assertEquals(printFormula(fm, 0), "~P(x)")
  }

  test("print conjunction") {
    val fm = Formula.And(
      Formula.Atom(FOL("P", List(Term.mkVar("x")))),
      Formula.Atom(FOL("Q", List(Term.mkVar("y")))),
    )
    assertEquals(printFormula(fm, 0), "P(x) /\\ Q(y)")
  }

  test("print disjunction") {
    val fm = Formula.Or(
      Formula.Atom(FOL("P", List(Term.mkVar("x")))),
      Formula.Atom(FOL("Q", List(Term.mkVar("y")))),
    )
    assertEquals(printFormula(fm, 0), "P(x) \\/ Q(y)")
  }

  test("print implication") {
    val fm = Formula.Imp(
      Formula.Atom(FOL("P", List(Term.mkVar("x")))),
      Formula.Atom(FOL("Q", List(Term.mkVar("x")))),
    )
    assertEquals(printFormula(fm, 0), "P(x) ==> Q(x)")
  }

  test("print iff") {
    val fm = Formula.Iff(
      Formula.Atom(FOL("P", List(Term.mkVar("x")))),
      Formula.Atom(FOL("Q", List(Term.mkVar("x")))),
    )
    assertEquals(printFormula(fm, 0), "P(x) <=> Q(x)")
  }

  test("print forall") {
    val fm = Formula.mkForall("x", Formula.Atom(FOL("P", List(Term.mkVar("x")))))
    assertEquals(printFormula(fm, 0), "forall x. P(x)")
  }

  test("print exists") {
    val fm = Formula.mkExists("x", Formula.Atom(FOL("P", List(Term.mkVar("x")))))
    assertEquals(printFormula(fm, 0), "exists x. P(x)")
  }

  test("print nested quantifiers") {
    val fm = Formula.mkForall(
      "x",
      Formula.mkForall("y", Formula.Atom(FOL("P", List(Term.mkVar("x"), Term.mkVar("y"))))),
    )
    assertEquals(printFormula(fm, 0), "forall x y. P(x, y)")
  }

  test("print mixed quantifiers") {
    val fm = Formula.mkForall(
      "x",
      Formula.mkExists("y", Formula.Atom(FOL("<", List(Term.mkVar("x"), Term.mkVar("y"))))),
    )
    assertEquals(printFormula(fm, 0), "forall x. exists y. x < y")
  }

  // ==================== Precedence Tests ====================

  test("print precedence: and over or") {
    val fm = Formula.Or(
      Formula.And(
        Formula.Atom(FOL("P", Nil)),
        Formula.Atom(FOL("Q", Nil)),
      ),
      Formula.Atom(FOL("R", Nil)),
    )
    assertEquals(printFormula(fm, 0), "P /\\ Q \\/ R")
  }

  test("print precedence: or over imp") {
    val fm = Formula.Imp(
      Formula.Or(
        Formula.Atom(FOL("P", Nil)),
        Formula.Atom(FOL("Q", Nil)),
      ),
      Formula.Atom(FOL("R", Nil)),
    )
    assertEquals(printFormula(fm, 0), "P \\/ Q ==> R")
  }

  test("print precedence: imp over iff") {
    val fm = Formula.Iff(
      Formula.Imp(
        Formula.Atom(FOL("P", Nil)),
        Formula.Atom(FOL("Q", Nil)),
      ),
      Formula.Imp(
        Formula.Atom(FOL("Q", Nil)),
        Formula.Atom(FOL("P", Nil)),
      ),
    )
    assertEquals(printFormula(fm, 0), "P ==> Q <=> Q ==> P")
  }

  test("print precedence: not binds tightest") {
    val fm = Formula.And(
      Formula.Not(Formula.Atom(FOL("P", Nil))),
      Formula.Atom(FOL("Q", Nil)),
    )
    assertEquals(printFormula(fm, 0), "~P /\\ Q")
  }

  // ==================== Round-trip Tests ====================

  test("round-trip: simple atom") {
    val input    = "P(x)"
    val parsed   = parseOk(input)
    val printed  = printFormula(parsed, 0)
    val reparsed = parseOk(printed)
    assertEquals(parsed, reparsed)
  }

  test("round-trip: conjunction") {
    val input    = "P(x) /\\ Q(y)"
    val parsed   = parseOk(input)
    val printed  = printFormula(parsed, 0)
    val reparsed = parseOk(printed)
    assertEquals(parsed, reparsed)
  }

  test("round-trip: implication") {
    val input    = "P(x) ==> Q(x)"
    val parsed   = parseOk(input)
    val printed  = printFormula(parsed, 0)
    val reparsed = parseOk(printed)
    assertEquals(parsed, reparsed)
  }

  test("round-trip: quantifiers") {
    val input    = "forall x. exists y. x < y"
    val parsed   = parseOk(input)
    val printed  = printFormula(parsed, 0)
    val reparsed = parseOk(printed)
    assertEquals(parsed, reparsed)
  }

  test("round-trip: complex formula") {
    val input    = "forall x. P(x) ==> exists y. Q(x, y) /\\ R(y)"
    val parsed   = parseOk(input)
    val printed  = printFormula(parsed, 0)
    val reparsed = parseOk(printed)
    assertEquals(parsed, reparsed)
  }

  test("round-trip: nested implications") {
    val input    = "(P ==> Q) ==> R"
    val parsed   = parseOk(input)
    val printed  = printFormula(parsed, 0)
    val reparsed = parseOk(printed)
    assertEquals(parsed, reparsed)
  }

  test("round-trip: equality with functions") {
    val input    = "f(x) = g(y, z)"
    val parsed   = parseOk(input)
    val printed  = printFormula(parsed, 0)
    val reparsed = parseOk(printed)
    assertEquals(parsed, reparsed)
  }

  test("round-trip: negation") {
    val input    = "~(P(x) /\\ Q(x))"
    val parsed   = parseOk(input)
    val printed  = printFormula(parsed, 0)
    val reparsed = parseOk(printed)
    assertEquals(parsed, reparsed)
  }

  // ==================== Edge Cases ====================

  test("print deeply nested formula") {
    val fm      = Formula.mkForall(
      "x",
      Formula.mkExists(
        "y",
        Formula.Imp(
          Formula.And(
            Formula.Atom(FOL("P", List(Term.mkVar("x")))),
            Formula.Atom(FOL("Q", List(Term.mkVar("y")))),
          ),
          Formula.Or(
            Formula.Atom(FOL("R", List(Term.mkVar("x")))),
            Formula.Not(Formula.Atom(FOL("S", List(Term.mkVar("y"))))),
          ),
        ),
      ),
    )
    val printed = printFormula(fm, 0)
    assert(printed.contains("forall"))
    assert(printed.contains("exists"))
    assert(printed.contains("==>"))
  }

  test("print multiple consecutive foralls") {
    val fm = Formula.mkForall(
      "x",
      Formula.mkForall(
        "y",
        Formula.mkForall(
          "z",
          Formula.Atom(FOL("P", List(Term.mkVar("x"), Term.mkVar("y"), Term.mkVar("z")))),
        ),
      ),
    )
    assertEquals(printFormula(fm, 0), "forall x y z. P(x, y, z)")
  }

  test("print multiple consecutive exists") {
    val fm = Formula.mkExists(
      "x",
      Formula.mkExists(
        "y",
        Formula.mkExists(
          "z",
          Formula.Atom(FOL("P", List(Term.mkVar("x"), Term.mkVar("y"), Term.mkVar("z")))),
        ),
      ),
    )
    assertEquals(printFormula(fm, 0), "exists x y z. P(x, y, z)")
  }

  test("convenience method: print formula") {
    val fm = Formula.Atom(FOL("P", List(Term.mkVar("x"))))
    assertEquals(print(fm), "P(x)")
  }

  test("convenience method: print term") {
    val tm = Term.mkFn("f", List(Term.mkVar("x")))
    assertEquals(print(tm), "f(x)")
  }

  // ==================== The parser's precedence and the negation spacing ====================

  /** The text the printer writes for `source`, parsed. */
  private def reprinted(source: String): String = printFormula(parseOk(source), 0)

  test("subtraction and division print with exactly the brackets the parser needs") {
    val cases = List(
      "x - (y + z) = w" -> "x - (y + z) = w",
      "x - (y - z) = w" -> "x - (y - z) = w",
      "x / (y * z) = w" -> "x / (y * z) = w",
      "x / (y / z) = w" -> "x / (y / z) = w",
      "(x - y) - z = w" -> "x - y - z = w",
      "x ^ y ^ z = w"   -> "x ^ y ^ z = w",
    )
    cases.foreach((source, printed) => assertEquals(reprinted(source), printed))
  }

  test("a negation is spaced from an operand that begins with a symbol, and only then") {
    assertEquals(reprinted("~(~p)"), "~ ~p")
    assertEquals(reprinted("~(-(x) = y)"), "~ -(x) = y")
    assertEquals(reprinted("~P(x)"), "~P(x)")
  }

  // ==================== The law: parse(print(f)) == f (ADR-026) ====================

  /** A ULID: 26 Crockford base-32 characters, chosen here. */
  private val ulid = "01HQ8ZK3ABCDEFGHJKMNPQRSTV"

  private val lawSources: List[String] = List(
    "p(\"IT Risk\")",
    s"eq(x, node_id(\"$ulid\"))",
    "p(\"\")",
    "p(\"0.05\")",
    "p(0.05)",
    "p(\"42\")",
    "p(42)",
    "p(nil)",
    "p(\"nil\")",
    "forall 42. p(42)",
    "forall nil. p(nil)",
    "forall 1. (2 = y)",
    "forall 1. (0.5 = x)",
    "exists 1. (1 = 1)",
    "forall x 1. (2 = y)",
    "forall 1 2. (3 = x)",
    "c() = d",
    "x - (y + z) = w",
    "x - y - z = w",
    "x - (y - z) = w",
    "x / (y / z) = w",
    "x ^ y ^ z = w",
    "x :: y :: z = w",
    "1 :: 2 :: nil = w",
    "-(x) + y = z",
    "x - -(y) = z",
    "~(p(x) /\\ q(x))",
    "~(~p)",
    "~ ~p",
    "~(-(x) = y)",
    "~P(x)",
    "(p ==> q) ==> r",
    "p ==> q ==> r",
    "forall x y. exists z. p(x, y, z)",
    "(forall x. p(x)) /\\ q",
    s"leaf(x) /\\ descendant_of(x, node_id(\"$ulid\"))",
  )

  test("every source parses back to itself after printing") {
    lawSources.foreach { source =>
      val parsed = parseOk(source)
      assertEquals(FOLParser.parse(printFormula(parsed, 0)), Right(parsed), s"source: $source")
    }
  }

  test("a formula at both nesting limits prints and parses back") {
    // 256 negations are 256 operators, and `p(` with 63 `f(`s nests 64 parentheses: both of ADR-024's limits
    val source = "~ " * 256 + "p(" + "f(" * 63 + "x" + ")" * 63 + ")"
    val parsed = parseOk(source)
    assertEquals(FOLParser.parse(printFormula(parsed, 0)), Right(parsed))
  }

end FOLPrinterSpec
