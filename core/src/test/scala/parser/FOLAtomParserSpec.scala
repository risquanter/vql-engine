package parser

import logic.{FOL, Formula, Term}
import logic.Formula.*
import logic.Term.*
import munit.FunSuite
import parser.FOLAtomParser.*

class FOLAtomParserSpec extends FunSuite:

  // ========== Atom Parsing Tests ==========

  test("parse nullary predicate") {
    val result = parseFromString("P")
    assertEquals(result, Atom(FOL("P", List())))
  }

  test("parse predicate with no args (with parens)") {
    val result = parseFromString("P()")
    assertEquals(result, Atom(FOL("P", List())))
  }

  test("parse predicate with one arg") {
    val result = parseFromString("P(x)")
    assertEquals(result, Atom(FOL("P", List(mkVar("x")))))
  }

  test("parse predicate with multiple args") {
    val result = parseFromString("P(x, y, z)")
    assertEquals(result, Atom(FOL("P", List(mkVar("x"), mkVar("y"), mkVar("z")))))
  }

  test("parse equality (infix)") {
    val result = parseFromString("x = y")
    assertEquals(result, Atom(FOL("=", List(mkVar("x"), mkVar("y")))))
  }

  test("parse less than (infix)") {
    val result = parseFromString("x < y")
    assertEquals(result, Atom(FOL("<", List(mkVar("x"), mkVar("y")))))
  }

  test("parse less than or equal (infix)") {
    val result = parseFromString("x <= y")
    assertEquals(result, Atom(FOL("<=", List(mkVar("x"), mkVar("y")))))
  }

  test("parse greater than (infix)") {
    val result = parseFromString("x > y")
    assertEquals(result, Atom(FOL(">", List(mkVar("x"), mkVar("y")))))
  }

  test("parse greater than or equal (infix)") {
    val result = parseFromString("x >= y")
    assertEquals(result, Atom(FOL(">=", List(mkVar("x"), mkVar("y")))))
  }

  test("parse infix with complex terms: (x + y) < z") {
    val result = parseFromString("x + y < z")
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
    val result = parseFromString("P(f(x), g(y, z))")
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
    val result = parseFromString("~ P(x)")
    assertEquals(result, Not(Atom(FOL("P", List(mkVar("x"))))))
  }

  test("parse conjunction of predicates") {
    val result = parseFromString("P(x) /\\ Q(y)")
    assertEquals(
      result,
      And(
        Atom(FOL("P", List(mkVar("x")))),
        Atom(FOL("Q", List(mkVar("y")))),
      ),
    )
  }

  test("parse disjunction of predicates") {
    val result = parseFromString("P(x) \\/ Q(y)")
    assertEquals(
      result,
      Or(
        Atom(FOL("P", List(mkVar("x")))),
        Atom(FOL("Q", List(mkVar("y")))),
      ),
    )
  }

  test("parse implication with predicates") {
    val result = parseFromString("P(x) ==> Q(x)")
    assertEquals(
      result,
      Imp(
        Atom(FOL("P", List(mkVar("x")))),
        Atom(FOL("Q", List(mkVar("x")))),
      ),
    )
  }

  test("parse universal quantification") {
    val result = parseFromString("forall x . P(x)")
    assertEquals(result, mkForall("x", Atom(FOL("P", List(mkVar("x"))))))
  }

  test("parse existential quantification") {
    val result = parseFromString("exists x . P(x)")
    assertEquals(result, mkExists("x", Atom(FOL("P", List(mkVar("x"))))))
  }

  test("parse forall with infix relation") {
    val result = parseFromString("forall x . x < 2")
    assertEquals(
      result,
      mkForall("x", Atom(FOL("<", List(mkVar("x"), mkNumeral("2"))))),
    )
  }

  test("parse nested quantifiers with relation") {
    val result = parseFromString("forall x . exists y . x < y")
    assertEquals(
      result,
      mkForall("x", mkExists("y", Atom(FOL("<", List(mkVar("x"), mkVar("y")))))),
    )
  }

  test("parse multiple quantified variables") {
    val result = parseFromString("forall x y . exists z . x < z /\\ y < z")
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
    val result = parseFromString("forall x . P(x) ==> exists y . Q(x, y) /\\ R(y)")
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
    val result = parseFromString("2 * x + 1 = y")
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
    val result = parseFromString("( x < y )")
    assertEquals(result, Atom(FOL("<", List(mkVar("x"), mkVar("y")))))
  }

  test("parse precedence: conjunction binds tighter than implication") {
    // P(x) /\ Q(x) ==> R(x) should parse as: (P(x) /\ Q(x)) ==> R(x)
    val result = parseFromString("P(x) /\\ Q(x) ==> R(x)")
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
    val result = parseFromString("true /\\ false")
    assertEquals(result, And(True, False))
  }

  test("parse mixed true/false with predicates") {
    val result = parseFromString("P(x) \\/ false")
    assertEquals(result, Or(Atom(FOL("P", List(mkVar("x")))), False))
  }

  test("parse negation of quantified formula") {
    val result = parseFromString("~ forall x . P(x)")
    assertEquals(result, Not(mkForall("x", Atom(FOL("P", List(mkVar("x")))))))
  }

  test("parse double negation") {
    val result = parseFromString("~ ~ P(x)")
    assertEquals(result, Not(Not(Atom(FOL("P", List(mkVar("x")))))))
  }

  // Regression: `~(~p)` (no space, parenthesised inner negation). Before the
  // F1 token-shape rewrite, parseAtomicTerm's Nil arm produced an implicit
  // MatchError that the combinator layer could not catch as a ParseFailure;
  // the parser failed to backtrack from the term-atom branch to the
  // bracketed-formula branch and rejected this input. See TermParserSpec
  // "regression: parseAtomicTerm on empty input raises ParseFailure ...".
  test("regression: ~(~p) parses as Not(Not(p)) via combinator backtracking") {
    val result = parseFromString("~(~p)")
    assertEquals(result, Not(Not(Atom(FOL("p", List())))))
  }

  test("parse relation with function terms") {
    val result = parseFromString("f(x) = g(y)")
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
    val result = parseFromString("x + y < z")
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
    val result = parseFromString("P(x) <=> Q(x)")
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
    val result = parseFromString("exists x . forall y . exists z . P(x, y) ==> Q(y, z)")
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
    val result = parseFromString("( 2 * x + 3 ) < ( y - 1 )")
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
    intercept[Exception] {
      parseFromString("")
    }
  }

  test("fail on incomplete quantifier") {
    intercept[Exception] {
      parseFromString("forall x")
    }
  }

  test("fail on unparsed input") {
    intercept[Exception] {
      parseFromString("P(x) )")
    }
  }

end FOLAtomParserSpec
