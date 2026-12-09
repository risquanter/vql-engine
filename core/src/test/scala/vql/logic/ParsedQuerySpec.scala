package vql.logic

import lexer.VariableText
import logic.{FOL, Formula, Term}
import parser.SourcePosition
import munit.FunSuite
import vql.error.{QueryError, QueryException}
import vql.error.QueryError.ValidationProblem
import vql.quantifier.Quantifier

class ParsedQuerySpec extends FunSuite:

  import Formula.*
  import ParsedQuery.*
  import Quantifier.*
  import Term.*

  // ==================== Constructor Tests ====================

  test("create simple Boolean query") {
    val q = ParsedQuery(
      quantifier = mkAbout(1, 2, DefaultTolerance),
      variable = VariableText.of("x"),
      range = Atom(FOL("country", List(mkVar("x")))),
      scope = Atom(FOL("large", List(mkVar("x")))),
      answerVars = Nil,
    )
    assert(q.isBoolean)
    assert(!q.isUnary)
    assertEquals(q.variable, VariableText.of("x"))
  }

  test("create unary query with answer variable") {
    val q = ParsedQuery(
      quantifier = mkAbout(1, 2, DefaultTolerance),
      variable = VariableText.of("x"),
      range = Atom(FOL("city", List(mkVar("x"), mkVar("y")))),
      scope = Atom(FOL("large", List(mkVar("x")))),
      answerVars = List(VariableText.of("y")),
    )
    assert(!q.isBoolean)
    assert(q.isUnary)
    assertEquals(q.answerVars, List(VariableText.of("y")))
  }

  test("create query with complex scope formula") {
    val q = ParsedQuery(
      quantifier = mkAtLeast(3, 4, DefaultTolerance),
      variable = VariableText.of("x"),
      range = Atom(FOL("country", List(mkVar("x")))),
      scope = mkExists(
        "y",
        And(
          Atom(FOL("hasGDP", List(mkVar("x"), mkVar("y")))),
          Atom(FOL("<", List(mkVar("y"), mkConst("20")))),
        ),
      ),
      answerVars = Nil,
    )
    assertEquals(q.quantifier, mkAtLeast(3, 4, DefaultTolerance))
  }

  // ==================== Variable Extraction Tests ====================

  test("extract range variables from unary relation") {
    val q = ParsedQuery(
      quantifier = aboutHalf,
      variable = VariableText.of("x"),
      range = Atom(FOL("country", List(mkVar("x")))),
      scope = True,
      answerVars = Nil,
    )
    assertEquals(q.rangeVars, Set(VariableText.of("x")))
  }

  test("extract range variables from binary relation") {
    val q = ParsedQuery(
      quantifier = aboutHalf,
      variable = VariableText.of("x"),
      range = Atom(FOL("city_of", List(mkVar("x"), mkVar("y")))),
      scope = True,
      answerVars = List(VariableText.of("y")),
    )
    assertEquals(q.rangeVars, Set(VariableText.of("x"), VariableText.of("y")))
  }

  test("extract range variables with function terms") {
    val q = ParsedQuery(
      quantifier = aboutHalf,
      variable = VariableText.of("x"),
      range = Atom(
        FOL(
          "relation",
          List(
            mkFn("f", List(mkVar("x"))),
            mkVar("y"),
          ),
        )
      ),
      scope = True,
      answerVars = List(VariableText.of("y")),
    )
    assertEquals(q.rangeVars, Set(VariableText.of("x"), VariableText.of("y")))
  }

  test("extract scope variables from simple atom") {
    val q = ParsedQuery(
      quantifier = aboutHalf,
      variable = VariableText.of("x"),
      range = Atom(FOL("country", List(mkVar("x")))),
      scope = Atom(FOL("large", List(mkVar("x")))),
      answerVars = Nil,
    )
    assert(q.scopeVars.contains(VariableText.of("x")))
  }

  test("extract scope variables from complex formula") {
    val q = example1 // Uses ∃y (hasGDP_agr(x,y) ∧ y≤20)
    assert(q.scopeVars.contains(VariableText.of("x")))
    assert(q.scopeVars.contains(VariableText.of("y")))
  }

  test("extract scope variables from nested quantifiers") {
    val q = ParsedQuery(
      quantifier = aboutHalf,
      variable = VariableText.of("x"),
      range = Atom(FOL("country", List(mkVar("x")))),
      scope = mkForall("y", mkExists("z", Atom(FOL("P", List(mkVar("x"), mkVar("y"), mkVar("z")))))),
      answerVars = Nil,
    )
    assertEquals(q.scopeVars, Set(VariableText.of("x"), VariableText.of("y"), VariableText.of("z")))
  }

  test("handle constants in scope") {
    val q = ParsedQuery(
      quantifier = aboutHalf,
      variable = VariableText.of("x"),
      range = Atom(FOL("country", List(mkVar("x")))),
      scope = Atom(FOL("capital", List(mkConst("Paris")))),
      answerVars = Nil,
    )
    // Constants don't contribute to variables
    assert(!q.scopeVars.contains(VariableText.of("Paris")))
  }

  // ==================== Validation Tests ====================

  test("mk validates quantified variable in range") {
    val error = intercept[QueryException] {
      mk(
        mkAbout(1, 2, DefaultTolerance),
        VariableText.of("x"),
        FOL("country", List(mkVar("y"))), // x not in range!
        True,
        Nil,
      )
    }
    assert(error.getMessage.contains("must occur free in the range"))
    assertEquals(
      error.error,
      QueryError.ValidationError(
        ValidationProblem.QuantifiedVariableNotInRange(VariableText.of("x"), List(VariableText.of("y")), 0),
        SourcePosition.Unknown,
      ),
    )
  }

  test("mk validates range variables subset of answer vars") {
    val error = intercept[QueryException] {
      mk(
        mkAbout(1, 2, DefaultTolerance),
        VariableText.of("x"),
        FOL("city_of", List(mkVar("x"), mkVar("y"))), // y in range
        True,
        Nil,                                      // but y not in answer vars!
      )
    }
    assert(error.getMessage.contains("must be subset of answer variables"))
    assertEquals(
      error.error,
      QueryError.ValidationError(
        ValidationProblem.RangeVariablesNotAnswered(List(VariableText.of("y")), 0, Nil),
        SourcePosition.Unknown,
      ),
    )
  }

  /** `p(v)` for each name, joined by `\/`. */
  private def disjunctionOver(names: List[String]): Formula[FOL] =
    names.map(name => Atom(FOL("p", List(mkVar(name))))).reduce(Or(_, _))

  private def problemOf(body: => ParsedQuery): (ValidationProblem, String) =
    intercept[QueryException](body).error match
      case QueryError.ValidationError(problem, SourcePosition.Unknown) => (problem, problem.message)
      case other                                                       => fail(s"expected a ValidationError, got $other")

  test("an unanswered-range refusal lists eight names in name order and counts the rest") {
    // written in reverse, so the kept names show the sort
    val names           = List("i", "h", "g", "f", "e", "d", "c", "b", "a")
    val (problem, text) = problemOf(mk(mkAbout(1, 2, DefaultTolerance), VariableText.of("x"), disjunctionOver("x" :: names), True, Nil))
    assertEquals(
      problem,
      ValidationProblem.RangeVariablesNotAnswered(List("a", "b", "c", "d", "e", "f", "g", "h").map(VariableText.of), 1, Nil),
    )
    assertEquals(text, "Range variables a,b,c,d,e,f,g,h and 1 more must be subset of answer variables ")
  }

  test("a quantified-variable refusal lists eight range names and counts the rest") {
    val names        = List("j", "i", "h", "g", "f", "e", "d", "c", "b", "a")
    val (problem, _) = problemOf(mk(mkAbout(1, 2, DefaultTolerance), VariableText.of("x"), disjunctionOver(names), True, Nil))
    assertEquals(
      problem,
      ValidationProblem.QuantifiedVariableNotInRange(
        VariableText.of("x"),
        List("a", "b", "c", "d", "e", "f", "g", "h").map(VariableText.of),
        2,
      ),
    )
  }

  test("a free scope variable must be the quantified variable or an answer variable") {
    val leaf             = Atom(FOL("leaf", List(mkVar("x"))))
    val hasLoss          = Atom(FOL("has_loss", List(mkVar("z"))))
    val (problem, text)  = problemOf(mk(mkAbout(1, 2, DefaultTolerance), VariableText.of("x"), leaf, hasLoss, Nil))
    assertEquals(problem, ValidationProblem.ScopeVariablesNotAnswered(List(VariableText.of("z")), 0, Nil))
    assertEquals(text, "Scope variables z must be the quantified variable or answer variables ")

    assertEquals(mk(mkAbout(1, 2, DefaultTolerance), VariableText.of("x"), leaf, hasLoss, List(VariableText.of("z"))).scope, hasLoss)
    assertEquals(mk(mkAbout(1, 2, DefaultTolerance), VariableText.of("x"), leaf, mkExists("z", hasLoss), Nil).scope, mkExists("z", hasLoss))
  }

  test("an unanswered-scope refusal lists eight names in name order and counts the rest") {
    val names           = List("i", "h", "g", "f", "e", "d", "c", "b", "a")
    val leaf            = Atom(FOL("leaf", List(mkVar("x"))))
    val (problem, text) = problemOf(mk(mkAbout(1, 2, DefaultTolerance), VariableText.of("x"), leaf, disjunctionOver("x" :: names), Nil))
    assertEquals(
      problem,
      ValidationProblem.ScopeVariablesNotAnswered(List("a", "b", "c", "d", "e", "f", "g", "h").map(VariableText.of), 1, Nil),
    )
    assert(text.startsWith("Scope variables a,b,c,d,e,f,g,h and 1 more must"), text)
  }

  test("mk accepts four answer variables and refuses a fifth") {
    def answers(count: Int): List[VariableText] = List("a", "b", "c", "d", "e").take(count).map(VariableText.of)
    def query(count: Int): ParsedQuery          =
      mk(mkAbout(1, 2, DefaultTolerance), VariableText.of("x"), Atom(FOL("country", List(mkVar("x")))), True, answers(count))
    assertEquals(query(ParsedQuery.MaxAnswerVariables).answerVars, answers(4))
    assertEquals(problemOf(query(5))._1, ValidationProblem.TooManyAnswerVariables(4))
    assertEquals(ValidationProblem.TooManyAnswerVariables(4).message, "A query holds at most 4 answer variables")
  }

  test("mk accepts valid binary range with answer var") {
    val q = mk(
      mkAbout(1, 2, DefaultTolerance),
      VariableText.of("x"),
      FOL("city_of", List(mkVar("x"), mkVar("y"))),
      Atom(FOL("large", List(mkVar("x")))),
      List(VariableText.of("y")),
    )
    assertEquals(q.rangeVars, Set(VariableText.of("x"), VariableText.of("y")))
  }

  test("mk accepts unary range with no answer vars") {
    val q = mk(
      mkAbout(1, 2, DefaultTolerance),
      VariableText.of("x"),
      FOL("country", List(mkVar("x"))),
      Atom(FOL("large", List(mkVar("x")))),
      Nil,
    )
    assert(q.isBoolean)
  }

  // ==================== Paper Examples Tests ====================

  test("example1: Boolean query structure") {
    val q1 = example1

    // Verify structure matches paper
    assertEquals(q1.variable, VariableText.of("x"))
    q1.range match
      case Atom(fol) => assertEquals(fol.predicate, "country")
      case other     => fail(s"Expected atom range, got $other")
    assert(q1.isBoolean)

    // Verify quantifier
    assertEquals(Quantifier.targetProportion(q1.quantifier), 0.75)

    // Verify scope is ∃y (...)
    q1.scope match
      case Exists(y, And(_, _)) =>
        assertEquals(y, "y")
      case _                    =>
        fail("Expected ∃y (... ∧ ...)")
  }

  test("example1: variable extraction") {
    val q1 = example1
    assertEquals(q1.rangeVars, Set(VariableText.of("x")))
    assert(q1.scopeVars.contains(VariableText.of("x")))
    assert(q1.scopeVars.contains(VariableText.of("y")))
  }

  test("example3Skeleton: unary query structure") {
    val q3 = example3Skeleton

    assertEquals(q3.variable, VariableText.of("x"))
    assert(q3.isUnary)
    assertEquals(q3.answerVars, List(VariableText.of("y")))

    // Verify quantifier is "about half"
    assertEquals(Quantifier.targetProportion(q3.quantifier), 0.5)
  }

  test("simpleExample: basic structure") {
    val q = simpleExample

    assert(q.isBoolean)
    assertEquals(q.variable, VariableText.of("x"))
    assertEquals(Quantifier.targetProportion(q.quantifier), 0.5)

    // Verify scope is simple atom
    q.scope match
      case Atom(fol) =>
        assertEquals(fol.predicate, "large")
      case _         =>
        fail("Expected Atom(...)")
  }

  // ==================== Query Properties Tests ====================

  test("isBoolean returns true when no answer vars") {
    val q = ParsedQuery(
      quantifier = aboutHalf,
      variable = VariableText.of("x"),
      range = Atom(FOL("country", List(mkVar("x")))),
      scope = True,
      answerVars = Nil,
    )
    assert(q.isBoolean)
  }

  test("isBoolean returns false when answer vars present") {
    val q = ParsedQuery(
      quantifier = aboutHalf,
      variable = VariableText.of("x"),
      range = Atom(FOL("city", List(mkVar("x"), mkVar("y")))),
      scope = True,
      answerVars = List(VariableText.of("y")),
    )
    assert(!q.isBoolean)
  }

  test("isUnary returns true for single answer var") {
    val q = ParsedQuery(
      quantifier = aboutHalf,
      variable = VariableText.of("x"),
      range = Atom(FOL("city", List(mkVar("x"), mkVar("y")))),
      scope = True,
      answerVars = List(VariableText.of("y")),
    )
    assert(q.isUnary)
  }

  test("isUnary returns false for multiple answer vars") {
    val q = ParsedQuery(
      quantifier = aboutHalf,
      variable = VariableText.of("x"),
      range = Atom(FOL("relation", List(mkVar("x"), mkVar("y"), mkVar("z")))),
      scope = True,
      answerVars = List(VariableText.of("y"), VariableText.of("z")),
    )
    assert(!q.isUnary)
  }

  test("isUnary returns false for no answer vars") {
    val q = simpleExample
    assert(!q.isUnary)
  }

  // ==================== Complex Query Tests ====================

  test("query with nested logical operators") {
    val q = ParsedQuery(
      quantifier = mkAtLeast(2, 3, DefaultTolerance),
      variable = VariableText.of("x"),
      range = Atom(FOL("country", List(mkVar("x")))),
      scope = And(
        Atom(FOL("large", List(mkVar("x")))),
        Or(
          Atom(FOL("wealthy", List(mkVar("x")))),
          Atom(FOL("educated", List(mkVar("x")))),
        ),
      ),
      answerVars = Nil,
    )

    assert(q.scopeVars.contains(VariableText.of("x")))
    assertEquals(q.rangeVars, Set(VariableText.of("x")))
  }

  test("query with implication in scope") {
    val q = ParsedQuery(
      quantifier = almostAll,
      variable = VariableText.of("x"),
      range = Atom(FOL("country", List(mkVar("x")))),
      scope = Imp(
        Atom(FOL("large", List(mkVar("x")))),
        Atom(FOL("diverse", List(mkVar("x")))),
      ),
      answerVars = Nil,
    )

    assert(q.isBoolean)
    assertEquals(Quantifier.targetProportion(q.quantifier), 1.0)
  }

  test("query with multiple quantifiers in scope") {
    val q = ParsedQuery(
      quantifier = aboutTwoThirds,
      variable = VariableText.of("x"),
      range = Atom(FOL("country", List(mkVar("x")))),
      scope = mkExists("y", mkForall("z", Atom(FOL("relation", List(mkVar("x"), mkVar("y"), mkVar("z")))))),
      answerVars = Nil,
    )

    val vars = q.scopeVars
    assert(vars.contains(VariableText.of("x")))
    assert(vars.contains(VariableText.of("y")))
    assert(vars.contains(VariableText.of("z")))
  }

  // ==================== Edge Cases ====================

  test("query with False scope") {
    val q = ParsedQuery(
      quantifier = aboutHalf,
      variable = VariableText.of("x"),
      range = Atom(FOL("country", List(mkVar("x")))),
      scope = False,
      answerVars = Nil,
    )
    assertEquals(q.scopeVars, Set.empty)
  }

  test("query with True scope") {
    val q = ParsedQuery(
      quantifier = aboutHalf,
      variable = VariableText.of("x"),
      range = Atom(FOL("country", List(mkVar("x")))),
      scope = True,
      answerVars = Nil,
    )
    assertEquals(q.scopeVars, Set.empty)
  }

  test("query with empty range (constant-only terms)") {
    val q = ParsedQuery(
      quantifier = aboutHalf,
      variable = VariableText.of("x"),
      range = Atom(FOL("relation", List(mkVar("x"), mkConst("USA")))),
      scope = True,
      answerVars = Nil,
    )
    assertEquals(q.rangeVars, Set(VariableText.of("x")))
  }

  // ==================== Names in a query ====================

  test("tree case constructors do not compile outside the package logic"):
    assert(compileErrors("""_root_.logic.Term.Var("x")""").nonEmpty)
    assert(compileErrors("""new _root_.logic.FOL("p", Nil)""").nonEmpty)
    assert(compileErrors("""_root_.logic.Term.mkVar("x") match { case v: _root_.logic.Term.Var => v.copy(name = "y") }""").nonEmpty)
    assert(compileErrors("""_root_.logic.Formula.Forall("x", _root_.logic.Formula.True)""").nonEmpty)
    assert(compileErrors("""_root_.logic.Formula.mkForall("x", _root_.logic.Formula.True)""").isEmpty)

  test("a query's variable names are not strings"):
    assert(
      compileErrors(
        """_root_.vql.logic.ParsedQuery(_root_.vql.quantifier.Quantifier.aboutHalf, "x", _root_.logic.Formula.True, _root_.logic.Formula.True, Nil)"""
      ).nonEmpty
    )
    assert(
      compileErrors(
        """_root_.vql.logic.ParsedQuery(_root_.vql.quantifier.Quantifier.aboutHalf, _root_.lexer.VariableText.of("x"), _root_.logic.Formula.True, _root_.logic.Formula.True, List("y"))"""
      ).nonEmpty
    )
    assert(
      compileErrors(
        """_root_.vql.logic.ParsedQuery(_root_.vql.quantifier.Quantifier.aboutHalf, _root_.lexer.VariableText.of("x"), _root_.logic.Formula.True, _root_.logic.Formula.True, Nil)"""
      ).isEmpty
    )

  test("rangeVars holds free variables and scopeVars holds bound ones too"):
    val q = ParsedQuery(
      quantifier = aboutHalf,
      variable = VariableText.of("x"),
      range = mkExists("z", Atom(FOL("near", List(mkVar("x"), mkVar("z"))))),
      scope = mkExists("y", Atom(FOL("owns", List(mkVar("x"), mkVar("y"))))),
      answerVars = Nil,
    )
    assertEquals(q.rangeVars, Set(VariableText.of("x")))
    assertEquals(q.scopeVars, Set(VariableText.of("x"), VariableText.of("y")))

  test("the refusal for unanswered range variables lists them in alphabetical order"):
    val error = intercept[QueryException] {
      mk(
        mkAbout(1, 2, DefaultTolerance),
        VariableText.of("x"),
        FOL("rel", List("x", "e", "d", "c", "b", "a").map(mkVar)),
        True,
        Nil,
      )
    }
    assertEquals(error.error.message, "Range variables a,b,c,d,e must be subset of answer variables ")

end ParsedQuerySpec
