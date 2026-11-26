package parser

import logic.Term
import logic.Term.*
import munit.FunSuite
import parser.TermParser.*

class TermParserSpec extends FunSuite:

  test("parse variable") {
    val result = parseFromString("x")
    assertEquals(result, mkVar("x"))
  }

  test("parse constant (numeric)") {
    val result = parseFromString("42")
    assertEquals(result, mkNumeral("42"))
  }

  test("parse constant (nil)") {
    // nil is Harrison's nullary application Fn("nil", [])
    val result = parseFromString("nil")
    assertEquals(result, mkFn("nil", List()))
  }

  test("parse constant (decimal, pre-merged token)") {
    // Lexer.lexWithDecimals merges ["0", ".", "05"] → ["0.05"]. TermParser
    // receives the merged token and builds Term.Numeral("0.05"), not Var("0.05").
    import lexer.Token.*
    val (result, rest) = parse(List(Word("0.05")))
    assertEquals(result, mkNumeral("0.05"))
    assertEquals(rest, Nil)
  }

  test("parse function with no args") {
    val result = parseFromString("f()")
    assertEquals(result, mkFn("f", List()))
  }

  test("parse function with one arg") {
    val result = parseFromString("f(x)")
    assertEquals(result, mkFn("f", List(mkVar("x"))))
  }

  test("parse function with multiple args") {
    val result = parseFromString("f(x, y, z)")
    assertEquals(result, mkFn("f", List(mkVar("x"), mkVar("y"), mkVar("z"))))
  }

  test("parse parenthesized term") {
    val result = parseFromString("(x)")
    assertEquals(result, mkVar("x"))
  }

  test("parse unary minus") {
    val result = parseFromString("- x")
    assertEquals(result, mkFn("-", List(mkVar("x"))))
  }

  test("parse unary minus with constant") {
    val result = parseFromString("- 5")
    assertEquals(result, mkFn("-", List(mkNumeral("5"))))
  }

  test("parse addition (infix)") {
    val result = parseFromString("x + y")
    assertEquals(result, mkFn("+", List(mkVar("x"), mkVar("y"))))
  }

  test("parse subtraction (infix)") {
    val result = parseFromString("x - y")
    assertEquals(result, mkFn("-", List(mkVar("x"), mkVar("y"))))
  }

  test("parse multiplication (infix)") {
    val result = parseFromString("x * y")
    assertEquals(result, mkFn("*", List(mkVar("x"), mkVar("y"))))
  }

  test("parse division (infix)") {
    val result = parseFromString("x / y")
    assertEquals(result, mkFn("/", List(mkVar("x"), mkVar("y"))))
  }

  test("parse exponentiation (infix)") {
    val result = parseFromString("x ^ y")
    assertEquals(result, mkFn("^", List(mkVar("x"), mkVar("y"))))
  }

  test("parse cons (infix)") {
    val result = parseFromString("x :: y")
    assertEquals(result, mkFn("::", List(mkVar("x"), mkVar("y"))))
  }

  test("parse addition right-associative (x + y + z)") {
    // + is right-associative: x + y + z = x + (y + z)
    val result = parseFromString("x + y + z")
    assertEquals(result, mkFn("+", List(mkVar("x"), mkFn("+", List(mkVar("y"), mkVar("z"))))))
  }

  test("parse subtraction left-associative (x - y - z)") {
    // - is left-associative: x - y - z = (x - y) - z
    val result = parseFromString("x - y - z")
    assertEquals(result, mkFn("-", List(mkFn("-", List(mkVar("x"), mkVar("y"))), mkVar("z"))))
  }

  test("parse multiplication right-associative (x * y * z)") {
    // * is right-associative: x * y * z = x * (y * z)
    val result = parseFromString("x * y * z")
    assertEquals(result, mkFn("*", List(mkVar("x"), mkFn("*", List(mkVar("y"), mkVar("z"))))))
  }

  test("parse division left-associative (x / y / z)") {
    // / is left-associative: x / y / z = (x / y) / z
    val result = parseFromString("x / y / z")
    assertEquals(result, mkFn("/", List(mkFn("/", List(mkVar("x"), mkVar("y"))), mkVar("z"))))
  }

  test("parse exponentiation left-associative (x ^ y ^ z)") {
    // ^ is left-associative in OCaml: x ^ y ^ z = (x ^ y) ^ z
    val result = parseFromString("x ^ y ^ z")
    assertEquals(result, mkFn("^", List(mkFn("^", List(mkVar("x"), mkVar("y"))), mkVar("z"))))
  }

  test("parse cons right-associative (x :: y :: z)") {
    // :: is right-associative: x :: y :: z = x :: (y :: z)
    val result = parseFromString("x :: y :: z")
    assertEquals(result, mkFn("::", List(mkVar("x"), mkFn("::", List(mkVar("y"), mkVar("z"))))))
  }

  test("parse precedence: ^ binds tighter than /") {
    // x / y ^ z should parse as: x / (y ^ z)
    val result = parseFromString("x / y ^ z")
    assertEquals(result, mkFn("/", List(mkVar("x"), mkFn("^", List(mkVar("y"), mkVar("z"))))))
  }

  test("parse precedence: / binds tighter than *") {
    // x * y / z should parse as: x * (y / z)
    val result = parseFromString("x * y / z")
    assertEquals(result, mkFn("*", List(mkVar("x"), mkFn("/", List(mkVar("y"), mkVar("z"))))))
  }

  test("parse precedence: * binds tighter than -") {
    // x - y * z should parse as: x - (y * z)
    val result = parseFromString("x - y * z")
    assertEquals(result, mkFn("-", List(mkVar("x"), mkFn("*", List(mkVar("y"), mkVar("z"))))))
  }

  test("parse precedence: - binds tighter than +") {
    // x + y - z should parse as: x + (y - z)
    val result = parseFromString("x + y - z")
    assertEquals(result, mkFn("+", List(mkVar("x"), mkFn("-", List(mkVar("y"), mkVar("z"))))))
  }

  test("parse precedence: + binds tighter than ::") {
    // x :: y + z should parse as: x :: (y + z)
    val result = parseFromString("x :: y + z")
    assertEquals(result, mkFn("::", List(mkVar("x"), mkFn("+", List(mkVar("y"), mkVar("z"))))))
  }

  test("parse parentheses override precedence") {
    // (x + y) * z - parentheses force + to be evaluated first
    val result = parseFromString("( x + y ) * z")
    assertEquals(result, mkFn("*", List(mkFn("+", List(mkVar("x"), mkVar("y"))), mkVar("z"))))
  }

  test("parse nested function calls") {
    val result = parseFromString("f(g(x), h(y))")
    assertEquals(
      result,
      mkFn(
        "f",
        List(
          mkFn("g", List(mkVar("x"))),
          mkFn("h", List(mkVar("y"))),
        ),
      ),
    )
  }

  test("parse complex nested expression") {
    // f(x + y, g(z))
    val result = parseFromString("f( x + y , g(z) )")
    assertEquals(
      result,
      mkFn(
        "f",
        List(
          mkFn("+", List(mkVar("x"), mkVar("y"))),
          mkFn("g", List(mkVar("z"))),
        ),
      ),
    )
  }

  test("parse OCaml example: sqrt(1 - cos(power(x + y, 2)))") {
    // Simplified version without sqrt
    val result = parseFromString("1 - cos( power( x + y , 2 ) )")
    assertEquals(
      result,
      mkFn(
        "-",
        List(
          mkNumeral("1"),
          mkFn(
            "cos",
            List(
              mkFn(
                "power",
                List(
                  mkFn("+", List(mkVar("x"), mkVar("y"))),
                  mkNumeral("2"),
                ),
              )
            ),
          ),
        ),
      ),
    )
  }

  test("parse arithmetic: 2 * x + 3") {
    // parseRightInfix("+") parses its operands with the * level, which reads
    // "2 * x" and stops at "+", so the result is (2 * x) + 3.
    val result = parseFromString("2 * x + 3")
    assertEquals(
      result,
      mkFn(
        "+",
        List(
          mkFn("*", List(mkNumeral("2"), mkVar("x"))),
          mkNumeral("3"),
        ),
      ),
    )
  }

  test("parse list construction: 1 :: 2 :: nil") {
    val result = parseFromString("1 :: 2 :: nil")
    // :: is right-associative: 1 :: (2 :: nil)
    assertEquals(
      result,
      mkFn(
        "::",
        List(
          mkNumeral("1"),
          mkFn(
            "::",
            List(
              mkNumeral("2"),
              mkFn("nil", List()),
            ),
          ),
        ),
      ),
    )
  }

  test("fail on empty input") {
    intercept[Exception] {
      parseFromString("")
    }
  }

  test("fail on unparsed input") {
    intercept[Exception] {
      parseFromString("x + y )")
    }
  }

  test("fail on missing closing paren in function") {
    intercept[Exception] {
      parseFromString("f( x")
    }
  }

  test("fail on missing comma in function args") {
    intercept[Exception] {
      parseFromString("f(x y)")
    }
  }

  test("parse multiple unary minus") {
    val result = parseFromString("- - x")
    assertEquals(result, mkFn("-", List(mkFn("-", List(mkVar("x"))))))
  }

  test("parse mixed operators with all precedence levels") {
    // x :: y + z - w * u / v ^ 2
    // Precedence (low to high): :: < + < - < * < / < ^
    // So: x :: (y + (z - (w * (u / (v ^ 2)))))
    val result = parseFromString("x :: y + z - w * u / v ^ 2")
    assertEquals(
      result,
      mkFn(
        "::",
        List(
          mkVar("x"),
          mkFn(
            "+",
            List(
              mkVar("y"),
              mkFn(
                "-",
                List(
                  mkVar("z"),
                  mkFn(
                    "*",
                    List(
                      mkVar("w"),
                      mkFn(
                        "/",
                        List(
                          mkVar("u"),
                          mkFn("^", List(mkVar("v"), mkNumeral("2"))),
                        ),
                      ),
                    ),
                  ),
                ),
              ),
            ),
          ),
        ),
      ),
    )
  }

  // -----------------------------------------------------------------------
  // Token.StringLit → Term.Const, plus regression coverage for adjacent paths.
  // -----------------------------------------------------------------------

  test("T1: StringLit token → Term.Const carrying inner content (multi-word)") {
    import lexer.Token.*
    val (result, rest) = parse(List(StringLit("IT Risk")))
    assertEquals(result, mkConst("IT Risk"))
    assertEquals(rest, Nil)
  }

  test("T2: StringLit '42' → Term.Const('42'), text distinct from the numeral 42") {
    import lexer.Token.*
    // Quoted "42" takes the StringLit arm and is text (ADR-026).
    val (result, rest) = parse(List(StringLit("42")))
    assertEquals(result, mkConst("42"))
    assertNotEquals(result, mkNumeral("42"))
    assertEquals(rest, Nil)
  }

  test("T3: bare alphanumeric Word → Term.Var (unchanged behaviour)") {
    val result = parseFromString("Cyber")
    assertEquals(result, mkVar("Cyber"))
  }

  test("T4: bare numeric Word → Term.Numeral") {
    val result = parseFromString("42")
    assertEquals(result, mkNumeral("42"))
  }

  test("a quoted nil is text, and a bound numeric name is a variable") {
    assertEquals(parseFromString("\"nil\""), mkConst("nil"))
    val formula = FOLParser.parse("forall 42. p(42)").fold(e => fail(e.message), identity)
    formula match
      case logic.Formula.Forall("42", logic.Formula.Atom(logic.FOL("p", List(term)))) => assertEquals(term, mkVar("42"))
      case other                                                                       => fail(s"unexpected $other")
  }

  test("FOLParser reads a bare decimal as one numeral") {
    val formula = FOLParser.parse("p(0.05)").fold(e => fail(e.message), identity)
    assertEquals(formula, logic.Formula.Atom(logic.FOL("p", List(mkNumeral("0.05")))))
  }

  test("F2 end-to-end via lex+parse: \"IT Risk\" round-trips to Term.Const") {
    val result = parseFromString("\"IT Risk\"")
    assertEquals(result, mkConst("IT Risk"))
  }

  test("F2: StringLit inside a function call — f(\"IT Risk\")") {
    val result = parseFromString("f(\"IT Risk\")")
    assertEquals(result, mkFn("f", List(mkConst("IT Risk"))))
  }

  test("F2: mixed bare + quoted args — f(x, \"IT Risk\")") {
    val result = parseFromString("f(x, \"IT Risk\")")
    assertEquals(result, mkFn("f", List(mkVar("x"), mkConst("IT Risk"))))
  }

  // -----------------------------------------------------------------------
  // Regression: parseAtomicTerm Nil arm must raise ParseFailure, not a
  // MatchError. Without this,
  // formula-level callers cannot backtrack from `term-expected` failures to
  // sibling alternatives such as the bracketed-formula branch reached by
  // inputs like `~(~p)`. See FOLAtomParserSpec "regression: ~(~p) ...".
  // -----------------------------------------------------------------------
  test(
    "regression: parseAtomicTerm on empty input raises ParseFailure (catchable for backtracking)"
  ) {
    val e = intercept[parser.Combinators.ParseFailure] {
      parse(Nil)
    }
    assertEquals(e.failure, SyntaxFailure.TermExpected(lexer.Found.EndOfInput))
  }

end TermParserSpec
