package parser

import lexer.{Found, Lexer, Token, TokenKind}
import logic.Term
import logic.Term.*
import munit.FunSuite
import parser.Combinators.ParseFailure
import parser.TermParser.*
import util.StringUtil.explode

class TermParserSpec extends FunSuite:

  /** The tokens of `s`, lexed as both parser boundaries lex. */
  private def tokens(s: String): List[Token] = Lexer.lexWithDecimals(explode(s))

  private val closingParen: TokenKind = TokenKind.of(Token.RParen)

  /** The term `s` parses to, with no token left over. */
  private def term(s: String): Term =
    val (result, rest) = parse(tokens(s))
    assertEquals(rest, Nil)
    result

  test("parse variable") {
    val result = term("x")
    assertEquals(result, mkVar("x"))
  }

  test("parse constant (numeric)") {
    val result = term("42")
    assertEquals(result, mkNumeral("42"))
  }

  test("parse constant (nil)") {
    // nil is Harrison's nullary application Fn("nil", [])
    val result = term("nil")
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
    val result = term("f()")
    assertEquals(result, mkFn("f", List()))
  }

  test("parse function with one arg") {
    val result = term("f(x)")
    assertEquals(result, mkFn("f", List(mkVar("x"))))
  }

  test("parse function with multiple args") {
    val result = term("f(x, y, z)")
    assertEquals(result, mkFn("f", List(mkVar("x"), mkVar("y"), mkVar("z"))))
  }

  test("parse parenthesized term") {
    val result = term("(x)")
    assertEquals(result, mkVar("x"))
  }

  test("parse unary minus") {
    val result = term("- x")
    assertEquals(result, mkFn("-", List(mkVar("x"))))
  }

  test("parse unary minus with constant") {
    val result = term("- 5")
    assertEquals(result, mkFn("-", List(mkNumeral("5"))))
  }

  test("parse addition (infix)") {
    val result = term("x + y")
    assertEquals(result, mkFn("+", List(mkVar("x"), mkVar("y"))))
  }

  test("parse subtraction (infix)") {
    val result = term("x - y")
    assertEquals(result, mkFn("-", List(mkVar("x"), mkVar("y"))))
  }

  test("parse multiplication (infix)") {
    val result = term("x * y")
    assertEquals(result, mkFn("*", List(mkVar("x"), mkVar("y"))))
  }

  test("parse division (infix)") {
    val result = term("x / y")
    assertEquals(result, mkFn("/", List(mkVar("x"), mkVar("y"))))
  }

  test("parse exponentiation (infix)") {
    val result = term("x ^ y")
    assertEquals(result, mkFn("^", List(mkVar("x"), mkVar("y"))))
  }

  test("parse cons (infix)") {
    val result = term("x :: y")
    assertEquals(result, mkFn("::", List(mkVar("x"), mkVar("y"))))
  }

  test("parse addition right-associative (x + y + z)") {
    // + is right-associative: x + y + z = x + (y + z)
    val result = term("x + y + z")
    assertEquals(result, mkFn("+", List(mkVar("x"), mkFn("+", List(mkVar("y"), mkVar("z"))))))
  }

  test("parse subtraction left-associative (x - y - z)") {
    // - is left-associative: x - y - z = (x - y) - z
    val result = term("x - y - z")
    assertEquals(result, mkFn("-", List(mkFn("-", List(mkVar("x"), mkVar("y"))), mkVar("z"))))
  }

  test("parse multiplication right-associative (x * y * z)") {
    // * is right-associative: x * y * z = x * (y * z)
    val result = term("x * y * z")
    assertEquals(result, mkFn("*", List(mkVar("x"), mkFn("*", List(mkVar("y"), mkVar("z"))))))
  }

  test("parse division left-associative (x / y / z)") {
    // / is left-associative: x / y / z = (x / y) / z
    val result = term("x / y / z")
    assertEquals(result, mkFn("/", List(mkFn("/", List(mkVar("x"), mkVar("y"))), mkVar("z"))))
  }

  test("parse exponentiation left-associative (x ^ y ^ z)") {
    // ^ is left-associative in OCaml: x ^ y ^ z = (x ^ y) ^ z
    val result = term("x ^ y ^ z")
    assertEquals(result, mkFn("^", List(mkFn("^", List(mkVar("x"), mkVar("y"))), mkVar("z"))))
  }

  test("parse cons right-associative (x :: y :: z)") {
    // :: is right-associative: x :: y :: z = x :: (y :: z)
    val result = term("x :: y :: z")
    assertEquals(result, mkFn("::", List(mkVar("x"), mkFn("::", List(mkVar("y"), mkVar("z"))))))
  }

  test("parse precedence: ^ binds tighter than /") {
    // x / y ^ z should parse as: x / (y ^ z)
    val result = term("x / y ^ z")
    assertEquals(result, mkFn("/", List(mkVar("x"), mkFn("^", List(mkVar("y"), mkVar("z"))))))
  }

  test("parse precedence: / binds tighter than *") {
    // x * y / z should parse as: x * (y / z)
    val result = term("x * y / z")
    assertEquals(result, mkFn("*", List(mkVar("x"), mkFn("/", List(mkVar("y"), mkVar("z"))))))
  }

  test("parse precedence: * binds tighter than -") {
    // x - y * z should parse as: x - (y * z)
    val result = term("x - y * z")
    assertEquals(result, mkFn("-", List(mkVar("x"), mkFn("*", List(mkVar("y"), mkVar("z"))))))
  }

  test("parse precedence: - binds tighter than +") {
    // x + y - z should parse as: x + (y - z)
    val result = term("x + y - z")
    assertEquals(result, mkFn("+", List(mkVar("x"), mkFn("-", List(mkVar("y"), mkVar("z"))))))
  }

  test("parse precedence: + binds tighter than ::") {
    // x :: y + z should parse as: x :: (y + z)
    val result = term("x :: y + z")
    assertEquals(result, mkFn("::", List(mkVar("x"), mkFn("+", List(mkVar("y"), mkVar("z"))))))
  }

  test("parse parentheses override precedence") {
    // (x + y) * z - parentheses force + to be evaluated first
    val result = term("( x + y ) * z")
    assertEquals(result, mkFn("*", List(mkFn("+", List(mkVar("x"), mkVar("y"))), mkVar("z"))))
  }

  test("parse nested function calls") {
    val result = term("f(g(x), h(y))")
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
    val result = term("f( x + y , g(z) )")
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
    val result = term("1 - cos( power( x + y , 2 ) )")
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
    val result = term("2 * x + 3")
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
    val result = term("1 :: 2 :: nil")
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
    val e = intercept[ParseFailure](parse(tokens("")))
    assertEquals(e.failure, SyntaxFailure.TermExpected(Found.EndOfInput))
  }

  test("an empty word, which no query text produces, is refused as a variable name") {
    intercept[IllegalArgumentException](parse(List(Token.Word(""))))
  }

  test("a token after a complete term is left unparsed") {
    val (result, rest) = parse(tokens("x + y )"))
    assertEquals(result, mkFn("+", List(mkVar("x"), mkVar("y"))))
    assertEquals(rest, List(Token.RParen))
  }

  test("fail on missing closing paren in function") {
    val e = intercept[ParseFailure](parse(tokens("f( x")))
    assertEquals(e.failure, SyntaxFailure.ClosingBracketExpected(closingParen, Found.EndOfInput))
  }

  test("fail on missing comma in function args") {
    val e = intercept[ParseFailure](parse(tokens("f(x y)")))
    assertEquals(
      e.failure,
      SyntaxFailure.ClosingBracketExpected(closingParen, Found.of(tokens("y)"))),
    )
  }

  test("parse multiple unary minus") {
    val result = term("- - x")
    assertEquals(result, mkFn("-", List(mkFn("-", List(mkVar("x"))))))
  }

  test("parse mixed operators with all precedence levels") {
    // x :: y + z - w * u / v ^ 2
    // Precedence (low to high): :: < + < - < * < / < ^
    // So: x :: (y + (z - (w * (u / (v ^ 2)))))
    val result = term("x :: y + z - w * u / v ^ 2")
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
    val result = term("Cyber")
    assertEquals(result, mkVar("Cyber"))
  }

  test("T4: bare numeric Word → Term.Numeral") {
    val result = term("42")
    assertEquals(result, mkNumeral("42"))
  }

  test("a quoted nil is text, and a bound numeric name is a variable") {
    assertEquals(term("\"nil\""), mkConst("nil"))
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
    val result = term("\"IT Risk\"")
    assertEquals(result, mkConst("IT Risk"))
  }

  test("F2: StringLit inside a function call — f(\"IT Risk\")") {
    val result = term("f(\"IT Risk\")")
    assertEquals(result, mkFn("f", List(mkConst("IT Risk"))))
  }

  test("F2: mixed bare + quoted args — f(x, \"IT Risk\")") {
    val result = term("f(x, \"IT Risk\")")
    assertEquals(result, mkFn("f", List(mkVar("x"), mkConst("IT Risk"))))
  }

  // parseAtomicTerm's Nil arm throws ParseFailure, so a formula-level caller
  // can backtrack from "term expected" to a sibling alternative, such as the
  // bracketed-formula branch that `~(~p)` reaches. FOLAtomParserSpec's
  // "regression: ~(~p) ..." covers that caller.
  test(
    "regression: parseAtomicTerm on empty input raises ParseFailure (catchable for backtracking)"
  ) {
    val e = intercept[ParseFailure] {
      parse(Nil)
    }
    assertEquals(e.failure, SyntaxFailure.TermExpected(Found.EndOfInput))
  }

end TermParserSpec
