package lexer

import Lexer.*
import Token.*
import munit.FunSuite
import util.StringUtil.*

class LexerSpec extends FunSuite:

  // ── lexwhile ────────────────────────────────────────────────────────

  test("lexwhile consumes characters while predicate holds") {
    val (tok, rest) = lexwhile(numeric, explode("123abc"))
    assertEquals(tok, "123")
    assertEquals(rest, explode("abc"))
  }

  test("lexwhile returns empty string when predicate fails immediately") {
    val (tok, rest) = lexwhile(numeric, explode("abc"))
    assertEquals(tok, "")
    assertEquals(rest, explode("abc"))
  }

  test("lexwhile consumes all characters when all match") {
    val (tok, rest) = lexwhile(numeric, explode("123"))
    assertEquals(tok, "123")
    assertEquals(rest, Nil)
  }

  test("lexwhile with alphanumeric predicate") {
    val (tok, rest) = lexwhile(alphanumeric, explode("foo_bar'123 + x"))
    assertEquals(tok, "foo_bar'123")
    assertEquals(rest, explode(" + x"))
  }

  test("lexwhile with symbolic predicate") {
    val (tok, rest) = lexwhile(symbolic, explode("<==> x"))
    assertEquals(tok, "<==>")
    assertEquals(rest, explode(" x"))
  }

  // ── lex, expressed in the Token ADT ─────────────────────────────────

  test("lex: simple arithmetic expression") {
    assertEquals(lex(explode("x + 1")), List(Word("x"), OpSym("+"), Word("1")))
  }

  test("lex: complex expression from OCaml example") {
    assertEquals(
      lex(explode("2*((var_1 + x') + 11)")),
      List(
        Word("2"),
        OpSym("*"),
        LParen,
        LParen,
        Word("var_1"),
        OpSym("+"),
        Word("x'"),
        RParen,
        OpSym("+"),
        Word("11"),
        RParen,
      ),
    )
  }

  test("lex: skips leading whitespace") {
    assertEquals(lex(explode("  x + 1")), List(Word("x"), OpSym("+"), Word("1")))
  }

  test("lex: handles multiple spaces") {
    assertEquals(lex(explode("x   +    1")), List(Word("x"), OpSym("+"), Word("1")))
  }

  test("lex: handles tabs and newlines") {
    assertEquals(lex(explode("x\t+\n1")), List(Word("x"), OpSym("+"), Word("1")))
  }

  test("lex: empty string") {
    assertEquals(lex(explode("")), Nil)
  }

  test("lex: only whitespace") {
    assertEquals(lex(explode("   \t\n  ")), Nil)
  }

  test("lex: single character") {
    assertEquals(lex(explode("x")), List(Word("x")))
  }

  test("lex: symbolic operators") {
    assertEquals(
      lex(explode("+ - * / < > = <==>")),
      List(
        OpSym("+"),
        OpSym("-"),
        OpSym("*"),
        OpSym("/"),
        OpSym("<"),
        OpSym(">"),
        OpSym("="),
        OpSym("<==>"),
      ),
    )
  }

  test("lex: mixed alphanumeric and symbolic") {
    assertEquals(
      lex(explode("foo + bar * baz")),
      List(Word("foo"), OpSym("+"), Word("bar"), OpSym("*"), Word("baz")),
    )
  }

  test("lex: parentheses are dedicated punctuation tokens") {
    assertEquals(
      lex(explode("(x + y)")),
      List(LParen, Word("x"), OpSym("+"), Word("y"), RParen),
    )
  }

  test("lex: brackets and punctuation") {
    assertEquals(
      lex(explode("f(x, y)")),
      List(Word("f"), LParen, Word("x"), Comma, Word("y"), RParen),
    )
  }

  test("lex: FOL formula from OCaml example") {
    assertEquals(
      lex(explode("forall x. P(x)")),
      List(Word("forall"), Word("x"), Dot, Word("P"), LParen, Word("x"), RParen),
    )
  }

  test("lex: complex FOL formula") {
    assertEquals(
      lex(explode("forall x y. exists z. x < z /\\ y < z")),
      List(
        Word("forall"),
        Word("x"),
        Word("y"),
        Dot,
        Word("exists"),
        Word("z"),
        Dot,
        Word("x"),
        OpSym("<"),
        Word("z"),
        OpSym("/\\"),
        Word("y"),
        OpSym("<"),
        Word("z"),
      ),
    )
  }

  test("lex: logical operators") {
    assertEquals(
      lex(explode("p /\\ q \\/ ~r ==> s <=> t")),
      List(
        Word("p"),
        OpSym("/\\"),
        Word("q"),
        OpSym("\\/"),
        OpSym("~"),
        Word("r"),
        OpSym("==>"),
        Word("s"),
        OpSym("<=>"),
        Word("t"),
      ),
    )
  }

  test("lex: identifiers with apostrophes") {
    assertEquals(lex(explode("x' y'' z'''")), List(Word("x'"), Word("y''"), Word("z'''")))
  }

  test("lex: identifiers with underscores") {
    assertEquals(lex(explode("var_1 foo_bar_baz")), List(Word("var_1"), Word("foo_bar_baz")))
  }

  test("lexString convenience function") {
    assertEquals(lexString("x + 1"), List(Word("x"), OpSym("+"), Word("1")))
  }

  test("lex: OCaml conditional example") {
    assertEquals(
      lex(explode("if (*p1-- == *p2++) then f() else g()")),
      List(
        Word("if"),
        LParen,
        OpSym("*"),
        Word("p1"),
        OpSym("--"),
        OpSym("=="),
        OpSym("*"),
        Word("p2"),
        OpSym("++"),
        RParen,
        Word("then"),
        Word("f"),
        LParen,
        RParen,
        Word("else"),
        Word("g"),
        LParen,
        RParen,
      ),
    )
  }

  test("lex: braces are dedicated punctuation tokens") {
    assertEquals(
      lex(explode("Q[op]^{1/2}")),
      List(
        Word("Q"),
        LBracket,
        Word("op"),
        RBracket,
        OpSym("^"),
        LBrace,
        Word("1"),
        OpSym("/"),
        Word("2"),
        RBrace,
      ),
    )
  }

  // ── punctuation and quoted literals ─────────────────────────────────

  test("L1 — quoted string literal yields a single StringLit with quotes stripped") {
    assertEquals(lex(explode("\"IT Risk\"")), List(StringLit("IT Risk")))
  }

  test("L2 — empty quoted literal yields StringLit(\"\")") {
    assertEquals(lex(explode("\"\"")), List(StringLit("")))
  }

  test("L3 — unterminated string literal raises LexerError at the end of the input") {
    val e = intercept[LexerError](lex(explode("\"abc")))
    assertEquals(e.failure, LexFailure.UnterminatedLiteral)
    assertEquals(e.remaining, 0)
  }

  test("L4 — newline inside string literal raises LexerError at the newline") {
    val e = intercept[LexerError](lex(explode("\"a\nb\"")))
    assertEquals(e.failure, LexFailure.NewlineInLiteral)
    assertEquals(e.remaining, 3)
  }

  test("L5 — each punctuation char emits its dedicated Token case") {
    assertEquals(
      lex(explode("()[]{},.")),
      List(LParen, RParen, LBracket, RBracket, LBrace, RBrace, Comma, Dot),
    )
  }

  test("L6 — quoted literal embedded in a larger query lexes as one token") {
    assertEquals(
      lex(explode("leaf_descendant_of(x, \"IT Risk\")")),
      List(Word("leaf_descendant_of"), LParen, Word("x"), Comma, StringLit("IT Risk"), RParen),
    )
  }

  test("L6b — quoted literal keeps every character of the literal alphabet verbatim") {
    val alphabet = "abcdefghijklmnopqrstuvwxyz" + "ABCDEFGHIJKLMNOPQRSTUVWXYZ" + "0123456789" + " /_.+-"
    val (first, second) = alphabet.splitAt(34)
    assertEquals(
      lex(explode("\"" + first + "\" \"" + second + "\"")),
      List(StringLit(first), StringLit(second)),
    )
  }

  for refused <- List('<', '>', '&', '\'', ',', '(', '\r', '\t') do
    test(f"L7 — quoted literal refuses U+${refused.toInt}%04X at its position") {
      val e = intercept[LexerError](lex(explode("\"a" + refused + "b\"")))
      assertEquals(e.failure, LexFailure.RefusedLiteralCharacter)
      assertEquals(e.remaining, 3)
    }

  // ── a token's length ────────────────────────────────────────────────

  test("L8 — a word of 64 characters lexes, and one of 65 is refused at its first character") {
    assertEquals(lex(explode("p " + "a" * 64)), List(Word("p"), Word("a" * 64)))
    val e = intercept[LexerError](lex(explode("p " + "a" * 65 + " q")))
    assertEquals(e.failure, LexFailure.TokenTooLong(64))
    assertEquals(e.remaining, 67)
  }

  test("L9 — a quoted literal of 64 characters lexes, and one of 65 is refused at its opening quote") {
    assertEquals(lex(explode("\"" + "a" * 64 + "\"")), List(StringLit("a" * 64)))
    val e = intercept[LexerError](lex(explode("p \"" + "a" * 65 + "\" q")))
    assertEquals(e.failure, LexFailure.TokenTooLong(64))
    assertEquals(e.remaining, 69)
  }

  test("L10 — two 64-digit words around a dot join into one decimal word") {
    val digits = "1" * 64
    assertEquals(lexWithDecimals(explode(s"$digits.$digits")), List(Word(s"$digits.$digits")))
  }

  // ── stack use is constant in the input's length ─────────────────────

  private val longInput: Int = 100000

  test("a 100 000-character word is refused without a stack overflow") {
    val e = intercept[LexerError](lex(explode("a" * longInput)))
    assertEquals(e.failure, LexFailure.TokenTooLong(64))
    assertEquals(e.remaining, longInput)
  }

  test("100 000 spaces before a word lex to one token") {
    assertEquals(lex(explode(" " * longInput + "p")), List(Word("p")))
  }

  test("a 100 000-character quoted literal is refused at its opening quote") {
    val e = intercept[LexerError](lex(explode("\"" + "a" * longInput + "\"")))
    assertEquals(e.failure, LexFailure.TokenTooLong(64))
    assertEquals(e.remaining, longInput + 2)
  }

  test("20 000 repetitions of p \\/ lex to 40 000 tokens") {
    val tokens = lex(explode("p \\/ " * 20000))
    assertEquals(tokens.length, 40000)
    assertEquals(tokens.take(2), List(Word("p"), OpSym("\\/")))
  }

  // ── lexWithDecimals ─────────────────────────────────────────────────

  test("lexWithDecimals joins digits, a dot and digits into one word") {
    assertEquals(lexWithDecimals(explode("p(0.05)")), List(Word("p"), LParen, Word("0.05"), RParen))
  }

  test("lexWithDecimals leaves a dot beside a non-digit word as three tokens") {
    assertEquals(lexWithDecimals(explode("x.y")), List(Word("x"), Dot, Word("y")))
    assertEquals(lexWithDecimals(explode("1.x")), List(Word("1"), Dot, Word("x")))
  }

  test("lex alone keeps a decimal as three tokens") {
    assertEquals(lex(explode("0.05")), List(Word("0"), Dot, Word("05")))
  }

end LexerSpec
