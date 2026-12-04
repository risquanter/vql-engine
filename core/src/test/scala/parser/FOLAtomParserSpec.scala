package parser

import lexer.{Found, Token, TokenKind}
import logic.{FOL, Formula}
import logic.Formula.*
import logic.Term.*
import munit.FunSuite

class FOLAtomParserSpec extends FunSuite:

  /** The formula `s` parses to through `FOLParser.parse`. */
  private def formula(s: String): Formula[FOL] =
    FOLParser.parse(s).fold(e => fail(e.message), identity)

  // ========== Atom Parsing Tests ==========

  test("parse nullary predicate") {
    val result = formula("P")
    assertEquals(result, Atom(FOL("P", List())))
  }

  test("parse predicate with no args (with parens)") {
    val result = formula("P()")
    assertEquals(result, Atom(FOL("P", List())))
  }

  test("parse predicate with one arg") {
    val result = formula("P(x)")
    assertEquals(result, Atom(FOL("P", List(mkVar("x")))))
  }

  test("parse predicate with multiple args") {
    val result = formula("P(x, y, z)")
    assertEquals(result, Atom(FOL("P", List(mkVar("x"), mkVar("y"), mkVar("z")))))
  }

  test("parse equality (infix)") {
    val result = formula("x = y")
    assertEquals(result, Atom(FOL("=", List(mkVar("x"), mkVar("y")))))
  }

  test("parse less than (infix)") {
    val result = formula("x < y")
    assertEquals(result, Atom(FOL("<", List(mkVar("x"), mkVar("y")))))
  }

  test("parse less than or equal (infix)") {
    val result = formula("x <= y")
    assertEquals(result, Atom(FOL("<=", List(mkVar("x"), mkVar("y")))))
  }

  test("parse greater than (infix)") {
    val result = formula("x > y")
    assertEquals(result, Atom(FOL(">", List(mkVar("x"), mkVar("y")))))
  }

  test("parse greater than or equal (infix)") {
    val result = formula("x >= y")
    assertEquals(result, Atom(FOL(">=", List(mkVar("x"), mkVar("y")))))
  }

  test("parse infix with complex terms: (x + y) < z") {
    val result = formula("x + y < z")
    assertEquals(
      result,
      Atom(
        FOL(
          "<",
          List(
            mkFn("+", List(mkVar("x"), mkVar("y"))),
            mkVar("z"),
          ),
        )
      ),
    )
  }

  test("parse predicate with complex term args") {
    val result = formula("P(f(x), g(y, z))")
    assertEquals(
      result,
      Atom(
        FOL(
          "P",
          List(
            mkFn("f", List(mkVar("x"))),
            mkFn("g", List(mkVar("y"), mkVar("z"))),
          ),
        )
      ),
    )
  }

  // ========== Formula Parsing Tests ==========

  test("parse negation of predicate") {
    val result = formula("~ P(x)")
    assertEquals(result, Not(Atom(FOL("P", List(mkVar("x"))))))
  }

  test("parse conjunction of predicates") {
    val result = formula("P(x) /\\ Q(y)")
    assertEquals(
      result,
      And(
        Atom(FOL("P", List(mkVar("x")))),
        Atom(FOL("Q", List(mkVar("y")))),
      ),
    )
  }

  test("parse disjunction of predicates") {
    val result = formula("P(x) \\/ Q(y)")
    assertEquals(
      result,
      Or(
        Atom(FOL("P", List(mkVar("x")))),
        Atom(FOL("Q", List(mkVar("y")))),
      ),
    )
  }

  test("parse implication with predicates") {
    val result = formula("P(x) ==> Q(x)")
    assertEquals(
      result,
      Imp(
        Atom(FOL("P", List(mkVar("x")))),
        Atom(FOL("Q", List(mkVar("x")))),
      ),
    )
  }

  test("parse universal quantification") {
    val result = formula("forall x . P(x)")
    assertEquals(result, mkForall("x", Atom(FOL("P", List(mkVar("x"))))))
  }

  test("parse existential quantification") {
    val result = formula("exists x . P(x)")
    assertEquals(result, mkExists("x", Atom(FOL("P", List(mkVar("x"))))))
  }

  test("parse forall with infix relation") {
    val result = formula("forall x . x < 2")
    assertEquals(
      result,
      mkForall("x", Atom(FOL("<", List(mkVar("x"), mkNumeral("2"))))),
    )
  }

  test("parse nested quantifiers with relation") {
    val result = formula("forall x . exists y . x < y")
    assertEquals(
      result,
      mkForall("x", mkExists("y", Atom(FOL("<", List(mkVar("x"), mkVar("y")))))),
    )
  }

  test("parse multiple quantified variables") {
    val result = formula("forall x y . exists z . x < z /\\ y < z")
    assertEquals(
      result,
      mkForall(
        "x",
        mkForall(
          "y",
          mkExists(
            "z",
            And(
              Atom(FOL("<", List(mkVar("x"), mkVar("z")))),
              Atom(FOL("<", List(mkVar("y"), mkVar("z")))),
            ),
          ),
        ),
      ),
    )
  }

  test("parse complex FOL formula with all operators") {
    // forall x. P(x) ==> exists y. Q(x, y) /\ R(y)
    val result = formula("forall x . P(x) ==> exists y . Q(x, y) /\\ R(y)")
    assertEquals(
      result,
      mkForall(
        "x",
        Imp(
          Atom(FOL("P", List(mkVar("x")))),
          mkExists(
            "y",
            And(
              Atom(FOL("Q", List(mkVar("x"), mkVar("y")))),
              Atom(FOL("R", List(mkVar("y")))),
            ),
          ),
        ),
      ),
    )
  }

  test("parse arithmetic in FOL: 2 * x + 1 = y") {
    val result = formula("2 * x + 1 = y")
    assertEquals(
      result,
      Atom(
        FOL(
          "=",
          List(
            mkFn(
              "+",
              List(
                mkFn("*", List(mkNumeral("2"), mkVar("x"))),
                mkNumeral("1"),
              ),
            ),
            mkVar("y"),
          ),
        )
      ),
    )
  }

  test("parse parenthesized infix relation") {
    val result = formula("( x < y )")
    assertEquals(result, Atom(FOL("<", List(mkVar("x"), mkVar("y")))))
  }

  test("parse precedence: conjunction binds tighter than implication") {
    // P(x) /\ Q(x) ==> R(x) should parse as: (P(x) /\ Q(x)) ==> R(x)
    val result = formula("P(x) /\\ Q(x) ==> R(x)")
    assertEquals(
      result,
      Imp(
        And(
          Atom(FOL("P", List(mkVar("x")))),
          Atom(FOL("Q", List(mkVar("x")))),
        ),
        Atom(FOL("R", List(mkVar("x")))),
      ),
    )
  }

  test("parse true and false constants") {
    val result = formula("true /\\ false")
    assertEquals(result, And(True, False))
  }

  test("parse mixed true/false with predicates") {
    val result = formula("P(x) \\/ false")
    assertEquals(result, Or(Atom(FOL("P", List(mkVar("x")))), False))
  }

  test("parse negation of quantified formula") {
    val result = formula("~ forall x . P(x)")
    assertEquals(result, Not(mkForall("x", Atom(FOL("P", List(mkVar("x")))))))
  }

  test("parse double negation") {
    val result = formula("~ ~ P(x)")
    assertEquals(result, Not(Not(Atom(FOL("P", List(mkVar("x")))))))
  }

  // `~(~p)` has no space and a parenthesised inner negation. The term-atom
  // branch throws ParseFailure on it, and the parser backtracks to the
  // bracketed-formula branch. TermParserSpec's "regression: parseAtomicTerm
  // on empty input raises ParseFailure ..." covers the throw.
  test("regression: ~(~p) parses as Not(Not(p)) via combinator backtracking") {
    val result = formula("~(~p)")
    assertEquals(result, Not(Not(Atom(FOL("p", List())))))
  }

  test("parse relation with function terms") {
    val result = formula("f(x) = g(y)")
    assertEquals(
      result,
      Atom(
        FOL(
          "=",
          List(
            mkFn("f", List(mkVar("x"))),
            mkFn("g", List(mkVar("y"))),
          ),
        )
      ),
    )
  }

  test("parse OCaml example: x + y < z") {
    val result = formula("x + y < z")
    assertEquals(
      result,
      Atom(
        FOL(
          "<",
          List(
            mkFn("+", List(mkVar("x"), mkVar("y"))),
            mkVar("z"),
          ),
        )
      ),
    )
  }

  test("parse bi-implication with predicates") {
    val result = formula("P(x) <=> Q(x)")
    assertEquals(
      result,
      Iff(
        Atom(FOL("P", List(mkVar("x")))),
        Atom(FOL("Q", List(mkVar("x")))),
      ),
    )
  }

  test("parse complex nested quantifiers") {
    // exists x. forall y. exists z. P(x, y) ==> Q(y, z)
    val result = formula("exists x . forall y . exists z . P(x, y) ==> Q(y, z)")
    assertEquals(
      result,
      mkExists(
        "x",
        mkForall(
          "y",
          mkExists(
            "z",
            Imp(
              Atom(FOL("P", List(mkVar("x"), mkVar("y")))),
              Atom(FOL("Q", List(mkVar("y"), mkVar("z")))),
            ),
          ),
        ),
      ),
    )
  }

  test("parse relation with arithmetic: (2 * x + 3) < (y - 1)") {
    val result = formula("( 2 * x + 3 ) < ( y - 1 )")
    assertEquals(
      result,
      Atom(
        FOL(
          "<",
          List(
            mkFn(
              "+",
              List(
                mkFn("*", List(mkNumeral("2"), mkVar("x"))),
                mkNumeral("3"),
              ),
            ),
            mkFn("-", List(mkVar("y"), mkNumeral("1"))),
          ),
        )
      ),
    )
  }

  test("fail on empty input") {
    assertEquals(
      FOLParser.parse(""),
      Left(ParseError.Syntax(SyntaxFailure.FormulaExpected, SourcePosition.Unknown)),
    )
  }

  test("fail on incomplete quantifier") {
    assertEquals(
      FOLParser.parse("forall x"),
      Left(ParseError.Syntax(SyntaxFailure.QuantifierBodyExpected(Found.EndOfInput), SourcePosition.Unknown)),
    )
  }

  test("fail on unparsed input") {
    assertEquals(
      FOLParser.parse("P(x) )"),
      Left(ParseError.Trailing(TokenKind.of(Token.RParen), Nil, 0, SourcePosition.Unknown)),
    )
  }

end FOLAtomParserSpec
