package parser

import lexer.Lexer
import munit.FunSuite
import parser.NestingFailure.{ParenthesesTooDeep, TooManyCommas, TooManyOperators}

class NestingBoundSpec extends FunSuite:

  private def checked(s: String): Either[NestingFailure, Unit] =
    NestingBound.check(Lexer.lexString(s))

  private def nested(depth: Int): String = "(" * depth + "p(x)" + ")" * depth

  private def chain(atoms: Int): String = List.fill(atoms)("p").mkString(" \\/ ")

  private def quantified(variables: Int): String =
    "forall " + (1 to variables).map(i => s"x$i").mkString(" ") + " . p(x1)"

  test("parentheses at the depth limit pass, and one more is refused") {
    // p(x) holds one parenthesis of its own
    assertEquals(checked(nested(NestingBound.MaxParenthesisDepth - 1)), Right(()))
    assertEquals(checked(nested(NestingBound.MaxParenthesisDepth)), Left(ParenthesesTooDeep(64)))
  }

  test("operators at the limit pass, and one more is refused") {
    assertEquals(checked(chain(NestingBound.MaxOperators + 1)), Right(()))
    assertEquals(checked(chain(NestingBound.MaxOperators + 2)), Left(TooManyOperators(256)))
  }

  test("each quantified variable counts as an operator") {
    assertEquals(checked(quantified(NestingBound.MaxOperators)), Right(()))
    assertEquals(checked(quantified(NestingBound.MaxOperators + 1)), Left(TooManyOperators(256)))
  }

  test("the words after a quantifier's dot are not counted") {
    // x and /\ count 2; p, y, q and z count nothing
    val base = "forall x . p(y) /\\ q(z)"
    assertEquals(checked(base + " /\\ r" * (NestingBound.MaxOperators - 2)), Right(()))
    assertEquals(checked(base + " /\\ r" * (NestingBound.MaxOperators - 1)), Left(TooManyOperators(256)))
  }

  test("commas at the limit pass, and one more is refused") {
    def atom(arguments: Int): String = "p(" + List.fill(arguments)("x").mkString(",") + ")"
    assertEquals(checked(atom(NestingBound.MaxCommas + 1)), Right(()))
    assertEquals(checked(atom(NestingBound.MaxCommas + 2)), Left(TooManyCommas(42)))
  }

  test("a comma outside parentheses counts as one inside does") {
    // 2 commas in each of 21 atoms make 42; the comma after them is the 43rd
    val atoms = List.fill(21)("p(x,y,z)").mkString(" /\\ ")
    assertEquals(checked(atoms), Right(()))
    assertEquals(checked(atoms + ", q(x)"), Left(TooManyCommas(42)))
  }

  test("an unmatched closing parenthesis is left to the parser") {
    assertEquals(checked("p(x))"), Right(()))
  }

  test("each failure's message names its limit") {
    assertEquals(ParenthesesTooDeep(64).message, "Parentheses nest deeper than 64")
    assertEquals(
      TooManyOperators(256).message,
      "The formula holds more than 256 operators and quantified variables",
    )
    assertEquals(TooManyCommas(42).message, "The text holds more than 42 commas")
  }

end NestingBoundSpec
