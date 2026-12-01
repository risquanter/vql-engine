# Implementation Plan: Printer Round Trip

**Status:** Written 2026-11-26, rewritten the same day on the user's ruling for
literal kinds. `PRT-D-1` is ruled (§5). No decision is open. Presented for
approval.
**Version this was read at:** 0.23.0.
**Target version:** 0.24.0. `Term` gains a case, `TypeCatalog.literalValidators`
changes type, `TypeCheckError` gains a case, and a number written between
quotes no longer binds at a numeric sort. Each of these is a change a consumer
notices.
**Plan code:** `PRT`, the initials of the filename slug `printer-round-trip`.
Decisions are `PRT-D-<n>`.
**Origin:** two rulings of 2026-11-26. In the repository `register`,
`docs/dev/plans/PLAN-MITIGATION-DESIGN-VIEW.md` rules `MDV-D-2`: "my preference
yould be to be printing output that can be parsed back directly." Its §12
waits on this release. The user then stated: "I find it weird to say 42 and
"42" are both numbers and appart from Harrisins code non of the languange I
know would treat it like therefore also weird tto the user. no preference on
how we achive this though". The user accepted the design of §3 with "OK,
proceed accordin gto the recommendation".
**Superseded within this plan:** the first draft's `PRT-D-1` asked whether the
printer quotes every constant or only those that would not read back bare.
Neither option met the second ruling, because the parser read `42` and `"42"`
as the same constant. §3 replaces both options.
**Records this plan creates and amends:** creates ADR-026; amends ADR-001,
ADR-002, ADR-007, ADR-015, ADR-018 and ADR-024 (§6.2), under `PRT-D-1`.

---

## 0. Executive summary

**What goes wrong today.** Two faults share one cause: the engine does not
keep how a literal was written.

1. **`42` and `"42"` are the same value.** `TermParser` builds
   `Term.Const("42")` from both. `QueryBinder` hands that text to the sort's
   literal validator whichever way it was written. So a loss position accepts
   `"5000000"`, and a name position accepts a bare `42`.
2. **The printer's output does not always parse back.** `FOLPrinter.print`
   turns a formula back into text. Its scaladoc says "Produces parseable output
   (round-trip property)", and `README.md` says "pretty printing with
   round-trip fidelity". Four forms break that:
   1. A quoted constant loses its quotes. `p("IT Risk")` prints as
      `p(IT Risk)`, which does not parse.
   2. A function applied to no arguments loses its brackets. `c()` prints as
      `c`, which parses as the variable `c`.
   3. Subtraction and division print with the precedence of addition and
      multiplication. `x - (y + z)` prints as `x - y + z`, which parses as
      `(x - y) + z`.
   4. A negation prints against an operand that begins with a symbol.
      `~(~p)` prints as `~~p`, which lexes as the unknown operator `~~`.

**What changes.** The engine classifies a literal once, where it reads the
text, and carries that classification to every later stage:

- The lexer joins `0`, `.` and `05` into one word at both parser boundaries,
  so a decimal reads without quotes under `FOLParser` as it does under
  `VagueQueryParser`.
- `Term` gains `Numeral`, a number written without quotes. `Term.Const` holds
  only text written between quotes. A bare `nil` becomes `Fn("nil", [])`, as
  in Harrison's `fol.ml`.
- Each entry in `TypeCatalog.literalValidators` declares the kind of literal
  its sort takes. The binder refuses a literal of the other kind with
  `TypeCheckError.LiteralKindMismatch`.
- The printer prints a numeral bare, text between quotes, and fixes faults 2.2
  to 2.4. Parsing the printed text of a parsed formula gives the same formula.
  That is the law of §3.7, and a law test pins it.

**Why the engine records no reason for the current behaviour.** The parser
and the printer are ported from Harrison's `fol.ml` (ADR-007). Harrison's
`term` type is `Var of string | Fn of string * term list`. A constant is
`Fn(c, [])`, there is no quoted text, and the original has no quotes to keep.
`Term.Const` was added for numerals. Commit `4348a47` (2026-05-01) then routed
a quoted literal into the same `Term.Const` ("Add Token.StringLit and
TermParser arm emitting Term.Const") and left the printer unchanged. Faults
2.2 and 2.3 are in the printer's own precedence table, which claims "Matches
the precedence from TermParser" and does not. Fault 2.4 is inherited.
Harrison's `print_prefix` prints the operator and then the operand, and his
lexer groups symbol characters in the same way.

---

## 1. What exists today

**The lexer.** `core/src/main/scala/lexer/Lexer.scala` reads a run of
`StringUtil.alphanumeric` characters as one `Token.Word`, and a run of
`StringUtil.symbolic` characters as one `Token.OpSym`. `.` is punctuation, so
`0.05` lexes as `Word("0")`, `Dot`, `Word("05")`. Only `VagueQueryParser.parse`
joins them:

```scala
val tokens = mergeDecimalTokens(Lexer.lex(StringUtil.explode(s)))
```

`FOLParser.parse` calls `parseWithLexer(s, Lexer.lex)` and does not join them,
so under `FOLParser` a bare decimal does not parse.

**The parser's terms.** `core/src/main/scala/parser/TermParser.scala`:

```scala
private def isConstName(s: String): Boolean =
  s.forall(numeric) || s == "nil" || StringUtil.isDecimalLiteral(s)
...
case Token.StringLit(content) :: rest =>
  (Term.mkConst(content), rest)

case Token.Word(f) :: Token.LParen :: Token.RParen :: rest =>
  (Term.mkFn(f, List()), rest)

case Token.Word(a) :: rest =>
  if isConstName(a) && !vs.contains(a) then (Term.mkConst(a), rest)
  else (Term.mkVar(a), rest)
```

The six infix levels, lowest first:

```scala
parseRightInfix(Token.OpSym("::"), …)(      // 1, right
  parseRightInfix(Token.OpSym("+"), …)(     // 2, right
    parseLeftInfix(Token.OpSym("-"), …)(    // 3, left
      parseRightInfix(Token.OpSym("*"), …)( // 4, right
        parseLeftInfix(Token.OpSym("/"), …)(// 5, left
          parseLeftInfix(Token.OpSym("^"), …)( // 6, left
            parseAtomicTerm(vs))))))
```

**The binder.** `core/src/main/scala/vql/typed/QueryBinder.scala`:

```scala
case Term.Const(name) =>
  catalog.constants.get(name) match
    case Some(actual) if actual == expected =>
      Right((BoundTerm.ConstRef(name, expected), env))
    case Some(actual)                       =>
      Left(List(TypeCheckError.TypeMismatch(expected, actual, MismatchSite.Constant(LiteralText(name)))))
    case None                               =>
      catalog.literalValidators.get(expected) match
        case Some(v) =>
          v(name) match
            case Some(raw) => Right((BoundTerm.LiteralRef(name, expected, raw), env))
            case None      => Left(List(TypeCheckError.UnparseableConstant(LiteralText(name), expected, LiteralText(name))))
        case None    =>
          Left(List(TypeCheckError.UnknownConstantOrLiteral(LiteralText(name))))
```

A named constant resolves through `catalog.constants`. Register writes its two
named constants between quotes, `"inherent"` and `"residual"`, because a bare
word parses as a variable.

**The catalog.** `core/src/main/scala/vql/typed/TypeCatalog.scala` holds
`literalValidators: Map[TypeId, String => Option[Any]]`.
`core/src/main/scala/vql/typed/LiteralParser.scala` builds an entry with
`asValidator[A](using p: LiteralParser[A]): String => Option[Any]`.

**The printer's terms.** `core/src/main/scala/printer/FOLPrinter.scala`:

```scala
case Term.Var(x)      => x
case Term.Const(c)    => c.toString
case Term.Fn(f, Nil)  => f
```

```scala
private def infixPrec(op: String): Int =
  op match
    case "::"      => 1
    case "+" | "-" => 2
    case "*" | "/" => 3
    case "^"       => 4
    case _         => 5

// in printInfixTerm:
val rightAssoc = op != "^"
```

**The formula printer.** Formula operators are right-associative in both the
parser and the printer. A quantifier extends to the right and is
parenthesized below precedence 0. `printPrefix` is the one fault:

```scala
val result = s"$op${printFormula(p, opPrec)}"
```

`StringUtil.symbolic` holds `~` and `-`, and `FormulaParser` reads negation
only from `Token.OpSym("~")`. So an operand whose text begins with `~` or `-`
joins the operator into an unknown token. `printInfix` and `printQuantifier`
put a space on each side of their operator and have no such fault.

**The literal alphabet.** ADR-022 §3: "`Lexer.literalChars` is
`[A-Za-z0-9 /_.+-]`." The alphabet holds neither `"` nor `\`, so every text
constant can be written between quotes as it is, with no escaping.

**Who matches on `Term`'s cases.** In `core/src/main`: `logic/FOLUtil.scala`
(`fvt`, `tsubst`), `printer/FOLPrinter.scala`, `semantics/FOLSemantics.scala`,
`vql/fragment/FragmentCheck.scala` and `vql/typed/QueryBinder.scala`. Register
matches on none of them (`grep -rn "Term.Const"` over register's `modules/`
is empty). Register reads the tree only through
`FragmentCheck.literalArguments`.

**Who uses `nil`.** In this repository, only `TermParserSpec` and `TermSpec`,
for Harrison's list `1 :: 2 :: nil`. Register does not use it.

**Who writes a number between quotes.** No test in this repository and no
main code in register (a search for `\"` followed by digits in each is empty).
Register's saved queries and targeting predicates are data this repository
cannot read.

---

## 2. The rule, stated once

A number is written without quotes, and text is written between quotes. `42`
is the number 42. `"42"` is the text "42". A literal sort takes one of the two
kinds. A literal of the other kind does not bind there.

Run on register's catalog, where `Loss` takes numerals and `NodeNameLiteral`
takes text:

| Query fragment | Today | After this plan |
|---|---|---|
| loss position, `5000000` | binds | binds |
| loss position, `"5000000"` | binds | `LiteralKindMismatch(Loss, Numeral, "5000000")` |
| `node_named("42")` | binds to the node named 42 | binds to the node named 42 |
| `node_named(42)` | binds to the node named 42 | `LiteralKindMismatch(NodeNameLiteral, Text, "42")` |
| `"inherent"` at a mitigation position | `ConstRef` | `ConstRef` |

---

## 3. Design

### 3.1 The lexer joins decimals at both boundaries

`Lexer.lexWithDecimals` runs `Lexer.lex` and then joins each `digits`, `.`,
`digits` triple into one `Token.Word`. `FOLParser.parse` and
`VagueQueryParser.parse` both lex through it. `mergeDecimalTokens` moves from
`VagueQueryParser` into `Lexer` and joins the same triples. `Lexer.lex` itself
is unchanged.
No production entry lexes with it alone (§4.18).

One input changes meaning under `FOLParser`. A quantified variable named with
digits, followed by a body that begins with digits, such as `forall 1. 2 = y`,
now lexes `1.2` as one word, as it already does under `VagueQueryParser`.
The printer never writes that text for a formula the parser returned (§3.6).

### 3.2 The tree keeps how a literal was written

`Term` gains `Numeral(text)`, a number written without quotes. `Term.Const`
keeps its field and holds only text written between quotes. In `TermParser`,
a bare word is a constant name exactly as `is_const_name` says, and
`constantOf` decides its case:

- digits, or digits `.` digits, give `Term.Numeral`;
- `nil` gives `Fn("nil", [])`, which is Harrison's own representation of a
  constant.

Inside `forall 42. …` the parser reads `42` as the variable, as it does today.

`nil` changes for a consumer that used it. Today it binds as a constant or a
literal. After this plan it is a nullary application of the function `nil`,
which binds only if the catalog declares that function. No consumer this plan
knows uses it.

### 3.3 Each literal sort declares its kind

`TypeCatalog.literalValidators` maps a sort to a `LiteralValidator`, which
holds the sort's `LiteralKind` beside its parsing function. `LiteralParser[A]`
gains `kind`. The library's `LiteralParser[Long]` and `LiteralParser[Double]`
declare `Numeral`, so `asValidator` gives its entry the right kind with no
change at its call sites.

### 3.4 The binder refuses a literal of the other kind

- A `Term.Const` first looks up `catalog.constants`, as today. A named
  constant is text.
- A `Term.Numeral` never looks up `catalog.constants`, because a number names
  no constant.
- Either then reaches the expected sort's validator through `bindLiteral`.
  No validator gives `UnknownConstantOrLiteral`, as today. A validator of the
  other kind gives `LiteralKindMismatch`, and its function is not called. A
  validator of the same kind that returns `None` gives `UnparseableConstant`,
  as today.

### 3.5 The printer prints from the tree

- `Term.Numeral(n)` prints `n`. `Term.Const(c)` prints `c` between quotes.
- `Term.Fn(f, Nil)` prints `f()`. That is the only text `TermParser` reads as
  `Fn(f, Nil)` for a name other than `nil`, and `nil()` also reads back as
  `Fn("nil", Nil)`.
- `infixPrec` and the associativity of `printInfixTerm` take the parser's six
  levels:

| Operator | Level | Associativity |
|---|---|---|
| `::` | 1 | right |
| `+` | 2 | right |
| `-` | 3 | left |
| `*` | 4 | right |
| `/` | 5 | left |
| `^` | 6 | left |
| application | 7 | — |

Run on a failing case: `Fn("-", List(x, Fn("+", List(y, z))))`. `-` is level
3 and left-associative, so its right operand prints at level 4. `+` is level
2, below 4, so it is parenthesized: `x - (y + z)`. That parses back to the
same term.

A numeral needs no bound-variable check. Inside `forall 42. …` no numeral
`42` can occur, because the parser reads `42` there as the variable and `"42"`
as text.

### 3.6 A negation is separated from an operand that begins with a symbol

`printPrefix` puts one space between `~` and its operand when the operand's
text begins with a `StringUtil.symbolic` character. Every other negation
prints as it does today: `~P(x)` stays `~P(x)`. Printing `~ ` before every
operand would change every negation a consumer sees, so the space is added
only where the text would not parse back. That choice is reversible in one
line.

Run on the failing case: `Not(Not(Atom(p)))`. The inner negation prints `~p`,
whose first character `~` is symbolic, so the outer one prints `~ ~p`. That
lexes as `~`, `~`, `p` and parses back to the same formula.

The decimal join of §3.1 needs the same treatment at a quantifier.
`printQuantifier` brackets the body when the last variable is named by digits
and the body's text begins with a digit. Every other quantifier prints as it
does today. Run on the failing case: `forall 1. (0.5 = x)` printed without the
bracket is `forall 1. 0.5 = x`, which lexes `1. 0` as the numeral `1.0` and
parses back as a different formula. With the bracket it prints
`forall 1. (0.5 = x)` and parses back to the same formula.

### 3.7 The law

For every formula `f` that `FOLParser.parse` returns:

```
FOLParser.parse(FOLPrinter.print(f)) == Right(f)
```

Both parser boundaries now lex through `Lexer.lexWithDecimals`, so the
printed formula part of a vague query reads back under `VagueQueryParser` as
well. The law says nothing about a hand-built term outside the parser's
image, such as a free `Term.mkVar("42")`, which no source text produces.

---

## 4. Exact signatures

**Why the foundation's signatures hold `String`.** An operator name, a
constant, a numeral and a bound variable are the `String` fields of `Term`
and `Formula`. ADR-007 C8 keeps the existing fields as they are, and
`Numeral` follows them. `TypeId` and `SymbolName` live in `vql.id`, which the
foundation may not import (ADR-004 §2). No foundation type names an operator
or a variable, so none replaces the `String`.

### 4.1 `core/src/main/scala/util/StringUtil.scala`

```scala
/** Digits, or digits `.` digits: the text of a numeral. */
def isNumeral(s: String): Boolean =
  (s.nonEmpty && s.forall(numeric)) || isDecimalLiteral(s)
```

Family: the string predicates of `StringUtil`, beside
`def isDecimalLiteral(s: String): Boolean`. Generalise: `isNumeral` is the
numeric part of `TermParser.isConstName`, which keeps its own body under
ADR-007 C11.

### 4.2 `core/src/main/scala/lexer/Lexer.scala`

```scala
/**
 * [[lex]], then each `digits`, `.`, `digits` triple joined into one `Token.Word`. The body is
 * iterative, so the stack use is constant in the number of tokens (ADR-024).
 *
 * {{{
 * lexWithDecimals(explode("p(0.05)"))  // List(Word("p"), LParen, Word("0.05"), RParen)
 * }}}
 */
def lexWithDecimals(inp: List[Char]): List[Token]

private def mergeDecimalTokens(tokens: List[Token]): List[Token]
```

`mergeDecimalTokens` moves from `VagueQueryParser`, where it is `private`. Its
digit test reads `StringUtil.isNumeric`, and its scaladoc states that it has no
OCaml origin (ADR-007 C11). Family: `Lexer`'s entries, `lex` and
`lexString`. Keep: no entry joins decimals today.

### 4.3 `core/src/main/scala/lexer/TokenKind.scala`

`TokenKind.Decimal`'s scaladoc becomes "`digits.digits`, the token
`Lexer.lexWithDecimals` builds." No signature changes.

### 4.4 `core/src/main/scala/logic/Term.scala`

```scala
enum Term:
  case Var private[logic] (name: String)
  case Fn private[logic] (name: String, args: List[Term])

  /** Text written between quotes: the content, without the quotes. */
  case Const private[logic] (name: String)

  /** A number written without quotes: digits, or digits `.` digits. */
  case Numeral private[logic] (text: String)

object Term:
  /** A numeral. Throws `IllegalArgumentException` unless `StringUtil.isNumeral(text)`. */
  def mkNumeral(text: String): Term
```

Family: `Term`, in `logic/Term.scala`, whose member
`case Const private[logic] (name: String)` is the nearest. Keep: `Const`
holds text and no longer a number, so no existing case denotes a numeral.
`mkNumeral` joins `mkVar`, `mkFn` and `mkConst`. `Term.example` builds
`Numeral("1")` and `Numeral("2")`, and its scaladoc says so.

### 4.5 `core/src/main/scala/logic/FOLUtil.scala`

`fvt` and `tsubst` gain `case Term.Numeral(_) => List()` and
`case Term.Numeral(_) => tm`, beside the `Term.Const` arms. No signature
changes.

### 4.6 `core/src/main/scala/parser/TermParser.scala`

```scala
/** The term of a bare constant name: `Fn("nil", [])`, as `fol.ml` builds it, or a numeral. */
private def constantOf(name: String): Term

/** Harrison's list terminator, a constant name in `is_const_name`. */
private val NilName: String = "nil"

// in parseAtomicTerm:
case Token.Word(a) :: rest =>
  if isConstName(a) && !vs.contains(a) then (constantOf(a), rest)
  else (Term.mkVar(a), rest)
```

`isConstName` and every OCaml block stay verbatim (ADR-007 C11). The
"Scala extensions" paragraph of `parseAtomicTerm` gains the numeral sentence.

### 4.7 `core/src/main/scala/parser/FOLParser.scala`

```scala
def parse(s: String): Either[ParseError, Formula[FOL]] =
  parseWithLexer(s, Lexer.lexWithDecimals)
```

### 4.8 `core/src/main/scala/vql/parser/VagueQueryParser.scala`

`parse` lexes with `Lexer.lexWithDecimals(StringUtil.explode(s))`. The
private `mergeDecimalTokens` is removed. No signature changes.

### 4.9 `core/src/main/scala/printer/FOLPrinter.scala`

No public signature changes. `printTerm(tm: Term, prec: Int = 0)`,
`printAtom(atom: FOL)`, `printFormula(fm: Formula[FOL], prec: Int = 0)`,
`print(fm: Formula[FOL])` and `print(tm: Term)` keep their parameters.

```scala
case Term.Var(x)     => x
case Term.Numeral(n) => n
case Term.Const(c)   => s"\"$c\""
case Term.Fn(f, Nil) => s"$f()"
```

```scala
/** The parser's six levels, lowest first, and application above them. */
private def infixPrec(op: String): Int =
  op match
    case "::" => 1
    case "+"  => 2
    case "-"  => 3
    case "*"  => 4
    case "/"  => 5
    case "^"  => 6
    case _    => 7

/** The operators `TermParser` builds with `parseLeftInfix`. */
private val leftAssocOps: Set[String] = Set("-", "/", "^")

// in printInfixTerm:
val rightAssoc = !leftAssocOps.contains(op)
```

Family: `leftAssocOps` joins `termInfixOps` as a private set. Keep: no
existing member names the left-associative operators.

```scala
import util.StringUtil.symbolic

/**
 * `op`, then the operand, with one space between them when the operand's text begins with a
 * symbolic character, which the lexer would otherwise read as part of `op`.
 *
 * {{{
 * printPrefix(10, "~", Formula.Not(p), 0)   // ~ ~p
 * printPrefix(10, "~", p, 0)                // ~p
 * }}}
 */
private def printPrefix(opPrec: Int, op: String, p: Formula[FOL], prec: Int): String
```

`printPrefix` keeps its parameters and changes its body. Family:
`StringUtil.symbolic` is the lexer's own character class, reused, so the
printer and the lexer cannot disagree about which characters join.

### 4.10 `core/src/main/scala/semantics/FOLSemantics.scala`

`evalTerm` gains `case Term.Numeral(n) => interp.getFunction(n)(List())`,
beside the `Term.Const` arm. A numeral is a 0-ary function, as every constant
is in `fol.ml`.

### 4.11 `core/src/main/scala/vql/fragment/FragmentCheck.scala`

`Term.Numeral` is admitted beside `Term.Var` and `Term.Const`.
`literalsIn` reports a single `Term.Numeral` argument as it reports a
`Term.Const` one, so `literalArguments` returns what it returns today. No
signature changes.

### 4.12 `core/src/main/scala/vql/error/TypeCheckError.scala`

```scala
/** How a literal is written: a number without quotes, or text between quotes. */
enum LiteralKind:
  case Numeral
  case Text

  def label: String = this match
    case Numeral => "a number written without quotes"
    case Text    => "text written between quotes"

enum TypeCheckError:
  // … existing cases unchanged

  /**
   * A literal reached a sort whose validator takes the other kind of literal. The validator was
   * not called.
   */
  case LiteralKindMismatch(sort: TypeId, expected: LiteralKind, sourceText: LiteralText)

  // in message:
  case LiteralKindMismatch(sort, expected, sourceText) =>
    s"${sort.value} takes ${expected.label}: '${sourceText.value}'"
```

Family for `LiteralKind`: the helper enums of `vql/error/TypeCheckError.scala`,
whose member `enum SymbolKind: case Predicate; case Function` has the same
shape. Keep: `TokenKind` classifies a token and carries its text, and no
existing set names how a literal is written. Family for `LiteralKindMismatch`:
`TypeCheckError`, nearest `UnparseableConstant(sort: TypeId, sourceText:
LiteralText)`. Keep: that case means the validator ran and refused the text,
and this one means it never ran. `vql.error` imports
nothing new (ADR-023 §4).

### 4.13 `core/src/main/scala/vql/typed/TypeCatalog.scala`

```scala
/** The validator of a literal sort: the kind of literal the sort takes, and the parser of its text. */
final case class LiteralValidator(kind: LiteralKind, parse: String => Option[Any])

case class TypeCatalog private (
  types: Set[TypeDecl],
  constants: Map[LiteralText, TypeId],
  functions: Map[SymbolName, FunctionSig],
  predicates: Map[SymbolName, PredicateSig],
  literalValidators: Map[TypeId, LiteralValidator])

def apply(
  types: Set[TypeDecl],
  constants: Map[LiteralText, TypeId] = Map.empty,
  functions: Map[SymbolName, FunctionSig] = Map.empty,
  predicates: Map[SymbolName, PredicateSig] = Map.empty,
  literalValidators: Map[TypeId, LiteralValidator] = Map.empty,
): Either[List[TypeCatalogError], TypeCatalog]

def unsafe(
  types: Set[TypeDecl],
  constants: Map[LiteralText, TypeId] = Map.empty,
  functions: Map[SymbolName, FunctionSig] = Map.empty,
  predicates: Map[SymbolName, PredicateSig] = Map.empty,
  literalValidators: Map[TypeId, LiteralValidator] = Map.empty,
): TypeCatalog
```

`collectErrors` takes the same map type. Family: the catalog's signature
records in `vql/typed/TypeCatalog.scala`, whose member
`case class FunctionSig(params: List[TypeId], returns: TypeId)` is the
nearest. Keep: no existing type holds a validator with its kind. The
`Option[Any]` is ADR-015's erased carrier, which `Extract[A]` re-tightens.
`constants` is keyed by `LiteralText`, the existing type for the content of a
quoted literal, because a named constant is written between quotes. The
change was ruled during Phase 2 and is stated with its other holders in §4.17.

### 4.14 `core/src/main/scala/vql/typed/LiteralParser.scala`

```scala
trait LiteralParser[A]:
  /** The kind of literal this parser reads. */
  def kind: LiteralKind
  def parse(s: String): Either[String, A]

// given LiteralParser[Long] and given LiteralParser[Double]:
def kind: LiteralKind = LiteralKind.Numeral

def asValidator[A](using p: LiteralParser[A]): LiteralValidator =
  LiteralValidator(p.kind, s => p.parse(s).toOption)
```

A consumer's own `LiteralParser` instance meets `kind` as a compile error.

### 4.15 `core/src/main/scala/vql/typed/QueryBinder.scala`

```scala
/**
 * A literal of kind `written` at a position of sort `expected`, through that sort's validator.
 *
 * {{{
 * // Loss takes numerals
 * bindLiteral(LiteralText("5000000"), LiteralKind.Text, loss, env, catalog)
 * // Left(List(LiteralKindMismatch(loss, LiteralKind.Numeral, LiteralText("5000000"))))
 * }}}
 */
private def bindLiteral(
  text: LiteralText,
  written: LiteralKind,
  expected: TypeId,
  env: Env,
  catalog: TypeCatalog,
): Either[List[TypeCheckError], (BoundTerm, Env)]

// in bindTermExpected:
case Term.Const(name) =>
  val text = LiteralText(name)
  catalog.constants.get(text) match
    case Some(actual) if actual == expected => Right((BoundTerm.ConstRef(text, expected), env))
    case Some(actual)                       => Left(List(TypeCheckError.TypeMismatch(expected, actual, MismatchSite.Constant(text))))
    case None                               => bindLiteral(text, LiteralKind.Text, expected, env, catalog)

case Term.Numeral(text) =>
  bindLiteral(LiteralText(text), LiteralKind.Numeral, expected, env, catalog)
```

`text` is a `LiteralText` because `LiteralRef.sourceText` holds one (§4.17).

`bindLiteral` is a sequential point. It binds one term and threads `env`
unchanged, so ADR-020's accumulation sites are unchanged. `BoundTerm` is
unchanged: a numeral binds to `LiteralRef(text, sort, value)` as it does
today.

### 4.16 `core/src/main/scala/vql/logic/ParsedQuery.scala` and `core/src/main/scala/examples/FOLDemo.scala`

`ParsedQuery.example1` builds `mkNumeral("20")`. `FOLDemo` builds its numbers
with `mkNumeral` and keeps `mkConst` for its names. No signature changes.

### 4.17 Phase 2 boyscout additions

Three boyscout findings of Phase 2 were approved for this plan on 2026-11-26.
Typing the quantified variable's name was ruled into a plan of its own.

**The default tolerance**, in `core/src/main/scala/vql/quantifier/Quantifier.scala`.
Its value is the default `docs/VagueQuantifiers.md` states. The three smart
constructors, the five named quantifiers and `VagueQueryParser`'s quantifier
without a tolerance read it.

```scala
object Quantifier:
  val DefaultTolerance: Double = 0.1
  def mkAbout(k: Int, n: Int, tol: Double = DefaultTolerance): Quantifier
  def mkAtLeast(k: Int, n: Int, tol: Double = DefaultTolerance): Quantifier
  def mkAtMost(k: Int, n: Int, tol: Double = DefaultTolerance): Quantifier
```

**The printer's operators**, in `core/src/main/scala/lexer/TokenText.scala`
and `core/src/main/scala/printer/FOLPrinter.scala`. The printer reads the sets
the parsers name applications by, so the two cannot drift.

```scala
object SymbolText:
  val predicateOperators: Set[GrammarSymbol]
  val functionOperators: Set[GrammarSymbol]

// FOLPrinter
private val termInfixOps: Set[String]     = SymbolText.functionOperators.map(_.text)
private val formulaInfixRels: Set[String] = SymbolText.predicateOperators.map(_.text)
```

`FOLAtomParser`'s `relOps` reads `SymbolText.predicateOperators` too, so the
atom parser and the printer name the same relations. `VagueQueryParser`'s
`parseInteger` tests its digits with `StringUtil.isNumeric`, the test the
lexer's numerals pass, in place of `_.isDigit`. The two differ only on
Unicode digits, which the lexer never puts in a `Word`.

**A named constant's name is a `LiteralText`** in every holder. The runtime
model still receives it as a `String` carrier.

```scala
// vql/typed/TypeCatalog.scala: the field, apply, unsafe and collectErrors
constants: Map[LiteralText, TypeId]
// vql/error/TypeCatalogError.scala
case Constant(name: LiteralText)
// vql/typed/BoundQuery.scala
case ConstRef(name: LiteralText, sort: TypeId)
case LiteralRef(sourceText: LiteralText, sort: TypeId, value: Any)
// vql/typed/TypedSemantics.scala
case BoundTerm.ConstRef(name, sort) => Right(Value(sort, name.value))
```

### 4.18 The ported core after the ADR-007 review

The review of ADR-007 against Harrison's source changed two signatures in the
ported core. Both were ruled on 2026-11-27.

**`parseGinfix` has the type of `formulas.ml`'s `parse_ginfix`**, in
`core/src/main/scala/parser/Combinators.scala`. `A` is one operand and `B` the
result, so `parseList` builds its list as the OCaml does.

```scala
def parseGinfix[A, B](
  opsym: Token,
  opupdate: (A => B, A) => (A => B),
  sof: A => B,
  subparser: List[Token] => ParseResult[A],
)(inp: List[Token]): ParseResult[B]
```

**The copies of `intro.ml`'s `make_parser` are removed.** `make_parser` lexes
a string, runs a parser and refuses leftover tokens. `FOLParser.parseWithLexer`
and `VagueQueryParser.parse` do that work in production, and their scaladoc
quotes the OCaml and states the differences. The removed members threw a plain
`Exception`, which ADR-007 C2 and C12 do not allow.

```scala
// core/src/main/scala/parser/TermParser.scala: removed
def parseFromString(s: String): Term
// core/src/main/scala/parser/FOLAtomParser.scala: removed
def parseFromString(s: String): Formula[FOL]
// core/src/main/scala/parser/SimpleExpr.scala: the file is deleted
enum Expr
object SimpleExprParser
```

`FOLAtomParserSpec` parses through `FOLParser.parse`. `TermParserSpec` lexes
with `Lexer.lexWithDecimals` and calls `TermParser.parse`. Their failure tests
assert the exact failure where they asserted `Exception`. `SimpleExprSpec` is
deleted with its file. `CombinatorsSpec` and `TermParserSpec` test the
associativity, precedence and bracket cases it held against the production
parsers.

---

## 5. Open decisions

### PRT-D-1 — Whether ADR-007's C8 gives way to the numeral case

**Ruled 2026-11-26: option A.** The user's words: "Option A". ADR-007 records
the departure, and ADR-026 records the design.

**Goal.** ADR-007 C8 says of `Term`, `FOL` and `Formula`: "The cases, their
fields and their field types map one to one to the OCaml definitions". The
design of §3.2, which the user accepted, adds `Term.Numeral`. ADR-007's review
criterion says: "A change that breaks a characteristic requires explicit
justification and approval." This has to be settled before any code, because
the rest of the plan rests on the case.

**Background.** C8 is already departed from once. `Term.Const` has no OCaml
counterpart, and Harrison writes every constant as `Fn(c, [])`. The record
keeps each earlier departure as a paragraph under "Review Criterion", headed
"recorded per this criterion", with the user's ruling and the reason.

**One scenario for both options.** A consumer parses `p(42) /\ q("42")`.

**Option A: record the deviation in ADR-007.** ADR-007 gains a paragraph,
"Literal kinds (recorded per this criterion)". It says that `Term.Const`
holds quoted text and `Term.Numeral` a bare number, that both refine
Harrison's `Fn(c, [])`, and that `nil` returns to `Fn("nil", [])`. ADR-026
records the decision (§6.2).
- The consumer gets `p(Numeral("42")) /\ q(Const("42"))`. The binder can tell
  the two apart, and the printer prints `p(42) /\ q("42")`.
- *Pro:* the user's ruling holds. The record states the departure where a
  reviewer of a ported file looks for it.
- *Con:* `Term` moves one case further from `fol.ml`.

**Option B: keep C8 and withdraw the design.** `Term` keeps its three cases.
- The consumer gets `p(Const("42")) /\ q(Const("42"))`. The binder cannot tell
  the two apart, so `"42"` stays a number at a loss position.
- *Pro:* C8 is unchanged.
- *Con:* it reverses the ruling of 2026-11-26. The only design that met the
  ruling without a case was refusing `"42"` in the parser, which the user did
  not take.

**Where they differ:** whether `q("42")` is text or a number.

**My recommendation: option A.** The ruling is the later and more specific
word, and the record has a place for exactly this. The `nil` change moves
`Term` one step closer to `fol.ml`.

---

## 6. ADR alignment

### 6.1 Verdicts

Activities (`vql-adr-constraints` Layer 1): editing files in the ported
foundation; designing a type and an error type; changing the typed pipeline;
adding a failure; changing the public API. Every record in force was read in
full.

| Record | Relevant | Verdict | Basis |
|---|---|---|---|
| ADR-001 | yes | compliant | `bind` stays the single compilation step and `BoundTerm` is unchanged. The implementation row naming `literalValidators: Map[TypeId, String => Option[Any]]` is amended (§6.2). |
| ADR-002 | yes | compliant | Both `Either` boundaries keep their single `try/catch`. The §2 sketch showing `mergeDecimalTokens(Lexer.lex(…))` is amended. |
| ADR-003 | no | — | No sampling. |
| ADR-004 | yes | compliant | `Term.Numeral` and `isNumeral` sit in the foundation. `LiteralKind` sits in `vql.error`, which `vql.typed` imports. The printer imports `util.StringUtil.symbolic`, and `logic` imports `util`, both foundation. |
| ADR-006 | yes | compliant | `LiteralKind` is a pure-data `enum` with a derived `label`. `LiteralValidator` is a case class of data. Added imports are named and top-level outside the ported files. |
| ADR-007 | yes | deviation, approved under `PRT-D-1` option A and recorded in ADR-007 (§6.2) | C8: `Term` gains a case. C1–C7, C9–C13 hold: no combinator changes shape, `lex` is unchanged, `lexWithDecimals` is a new entry beside it, and every OCaml block stays verbatim. |
| ADR-012 | yes | compliant | `mkNumeral` refuses impossible text with a `require`. The bind result stays `Either`. |
| ADR-014 | yes | compliant | `TypeNotQuantifiable` is untouched. |
| ADR-015 | yes | compliant after amendment | The validator still turns text into the carrier and the binder still routes a literal through it. §1's `literalValidators` signature, `asValidator` and §4's sketch are amended (§6.2). |
| ADR-016 | no | Proposed, not validated | `LiteralRef`'s payload is unchanged. |
| ADR-017 | no | — | Ranges and `satisfyingSet` bind through the same term binder, unchanged otherwise. |
| ADR-018 | yes | compliant after amendment | `Targeting` admits `Term.Numeral` as it admits `Term.Const`. §3's sentence "`FOLParser.parse` emits inline literals as `Term.Const`" is amended. |
| ADR-020 | yes | compliant | `bindLiteral` is a sequential point and adds no accumulation site. |
| ADR-022 | yes | compliant | No refusal is added to the parser. The alphabet is unchanged, and the printer's quoting relies on it holding no `"`. `LiteralKindMismatch` carries `sourceText` as a `LiteralText`. |
| ADR-023 | yes | compliant | `LiteralKindMismatch` and `LiteralKind` are declared once in `vql.error`, with the sort a `TypeId`. |
| ADR-024 | yes | compliant after amendment | `mergeDecimalTokens` stays iterative in its new place, and `NestingBound` counts the same tokens. §1's location "`VagueQueryParser.mergeDecimalTokens`" and the implementation table are amended. The printer's recursion depth is unchanged. |
| ADR-025 | no | — | No evaluation order changes. |

**Layer 3.** "ADR-007 C11 × the comment-style rule": the OCaml blocks in
`TermParser`, `Term`, `FOLPrinter` and `Lexer` stay verbatim. "ADR-002 ×
ADR-007 × ADR-012": the two boundaries keep their catches. "ADR-015 ×
ADR-016": `LiteralRef.value: Any` is not reported. ADR-026 adds two rows:
"ADR-026 × ADR-007", for the C8 departure, and "ADR-026 × ADR-015", for the
kind beside the validator.

**Layer 4.** Four rows apply, and each names a register record that becomes
wrong:

- ADR-015 §1, §4 → register ADR-029 §3, row "FOL `VagueQueryParser.parse`".
  Node references still resolve through per-sort validators and are never
  interpolated, so the defence holds. Its sentence on resolution gains the
  kind check.
- ADR-023 §2 → register ADR-028 appendix §5, "Error Responses". `node_named(42)`
  today gives `UnparseableConstant` with a node-name sort, which register
  reports as `UNKNOWN_REFERENCE`. After this plan it gives
  `LiteralKindMismatch`, which register reports as `BIND_FAILED` unless its
  classification reads the new case.
- ADR-001, ADR-015 → register ADR-028 §1–§2, §4. §2's sample writes
  `literalValidators = Map(nodeSort -> ((s: String) => …))`, which no longer
  compiles. The appendix's "Literal Resolution" gains the kind rule.
- ADR-018 §3 → register ADR-029 §3, row `TargetingPredicate.create`. The
  targeting fragment admits a numeral as it admits a quoted literal, so
  register's statement holds and needs no change.

### 6.2 What the plan writes into the corpus

All of it is in scope for this plan (`vql-adr-constraints`, "Amending the
corpus"), as `PRT-D-1` rules.

- **New `docs/ADR-026.md`, "Literal Kinds",** written to ADR-00X's template.
  Decision: a number is written bare and text between quotes; the lexer joins
  decimals at both boundaries; `Term.Numeral` and `Term.Const`; each literal
  sort declares its `LiteralKind`; the binder refuses a mismatch; the printer
  prints from the kind and its output parses back. Cross-ADR: ADR-007,
  ADR-015, ADR-018, ADR-022, ADR-024.
- **ADR-007:** the paragraph of `PRT-D-1` under "Review Criterion"; C8's
  sentence on the constructors gains `Term.Numeral` and `Term.mkNumeral`.
- **ADR-015:** §1's signature and `asValidator`; §4's sketch with
  `bindLiteral`; the implementation rows for `TypeCatalog.scala`,
  `LiteralParser.scala` and `QueryBinder.scala`; a cross-ADR line to ADR-026.
- **ADR-001:** the implementation row for `TypeCatalog.scala`.
- **ADR-002:** the §2 sketch's first line.
- **ADR-018:** §3's sentence on what `FOLParser.parse` emits; the code smell
  "Rejecting inline literals" admits `Term.Numeral`.
- **ADR-024:** §1 and the implementation row name `Lexer.mergeDecimalTokens`.
- **`.claude/skills/vql-adr-constraints/SKILL.md`:** a Layer 2 row for
  ADR-026; ADR-026 in Layer 1 under "Editing a file in the OCaml-ported
  foundation", "Designing or changing a type", "Changing the typed pipeline"
  and "Changing the public API"; the two Layer 3 rows above; Layer 4's
  ADR-015 and ADR-023 rows gain ADR-026. The coverage check then prints
  nothing.
- **`docs/Architecture.md`:** a row for ADR-026 in the record table.

---

## 7. Verification

### 7.1 Tests

Every test below is under `core/src/test`, so it runs on the JVM and on Node.

**Reframed assertions (CLAUDE.md trigger 8), each justified by §3.2:**

- `TermParserSpec`, `FOLAtomParserSpec`, `FOLParserSpec`,
  `VagueQueryParserSpec`, `ParsedQuerySpec`, `FragmentCheckSpec`,
  `FOLSemanticsSpec`, `QueryBinderSpec`, `MapDispatcherSpec` and
  `VagueSemanticsTypedSpec`: an expected `Term.Const` built from a bare number
  becomes `Term.Numeral`. The input text is unchanged.
- `TermParserSpec` "parse constant (nil)" and "parse list construction":
  `nil` is expected as `Fn("nil", Nil)`.
- `TermSpec` "mkConst builds the Const for digits, a decimal, nil and literal
  content": it stays, since `mkConst` still accepts that text. The
  `Term.example` test expects `Numeral("1")`.
- `FOLPrinterSpec` "print nullary function": `Term.mkFn("c", Nil)` prints
  `c()`. "print constant": `Term.mkConst("42")` prints `"42"`, and a new
  `Term.mkNumeral("42")` case prints `42`.
- `TypeCatalogSpec`, `LiteralParserSpec`, `QueryBinderSpec`,
  `MapDispatcherSpec` and `VagueSemanticsTypedSpec`: each `literalValidators`
  entry written as a function becomes a `LiteralValidator` with the kind its
  test means.

**New:**

- `LexerSpec`: `lexWithDecimals` joins `0.05` into one word, leaves `x.y` and
  `1.x` as three tokens, and `lex` alone still gives three tokens for `0.05`.
- `TermParserSpec`: `42` gives `Numeral("42")`; `"42"` gives `Const("42")`;
  `0.05` through `FOLParser.parse` gives `Numeral("0.05")`; `"nil"` gives
  `Const("nil")`; `forall 42. p(42)` gives `Var("42")` in the body.
- `LiteralParserSpec`: `LiteralParser[Long]` and `LiteralParser[Double]` have
  kind `Numeral`, and `asValidator` keeps the kind.
- `QueryBinderSpec`: a numeral at a numeral sort binds to `LiteralRef`; text
  at a numeral sort gives `LiteralKindMismatch` and the validator is not
  called; a numeral at a text sort gives `LiteralKindMismatch`; a numeral
  whose text equals a declared constant's name does not bind to `ConstRef`;
  `"inherent"`-style quoted constants still bind to `ConstRef`.
- `FragmentCheckSpec`: `Targeting(Set.empty, Set.empty)` admits `p(42)`;
  `literalArguments` reports `node_id(42)`'s `42` as it does today.
- `FOLPrinterSpec`: `x - (y + z)`, `x - (y - z)`, `x / (y * z)`, `x / (y / z)`,
  `(x - y) - z` and `x ^ y ^ z` each print with exactly the brackets the
  parser needs; `~(~p)` prints `~ ~p`; `~P(x)` stays `~P(x)`.
- **The law of §3.7, in `FOLPrinterSpec`.** For each source below,
  `parse(print(parse(s)))` equals `parse(s)`:
  `p("IT Risk")`, `eq(x, node_id("01HQ8ZK3ABCDEFGHJKMNPQRSTV"))`, `p("")`,
  `p("0.05")`, `p(0.05)`, `p("42")`, `p(42)`, `p(nil)`, `p("nil")`,
  `forall 42. p(42)`, `forall nil. p(nil)`, `c() = d`,
  `x - (y + z) = w`, `x - y - z = w`, `x - (y - z) = w`, `x / (y / z) = w`,
  `x ^ y ^ z = w`, `x :: y :: z = w`, `1 :: 2 :: nil = w`, `-(x) + y = z`,
  `x - -(y) = z`, `~(p(x) /\ q(x))`, `~(~p)`, `~ ~p`, `~(-(x) = y)`, `~P(x)`,
  `(p ==> q) ==> r`, `p ==> q ==> r`, `forall x y. exists z. p(x, y, z)`,
  `(forall x. p(x)) /\ q`,
  `leaf(x) /\ descendant_of(x, node_id("01HQ8ZK3ABCDEFGHJKMNPQRSTV"))`.
  The table covers each term production of `TermParser`, each formula
  operator, each kind of literal, and each operand text that begins with a
  symbolic character. A source it adds that fails is a defect found while
  working this plan, fixed inside it (CLAUDE.md, "A defect found while working
  an approved plan").
- **`FOLPrinterSpec`, "a formula at both nesting limits prints and parses
  back".** The source is the standalone formula `FragmentCheckSpec` uses:
  `"~ " * 256 + "p(" + "f(" * 63 + "x" + ")" * 63 + ")"`, at 256 operators and
  64 parentheses, ADR-024's two limits. `NestingBoundStackSpec`'s `scope` is
  three operators and one parenthesis short, because a query header wraps it.
  The test asserts the law on the formula, on the JVM and on Node. A printer
  that prints the negations as one run of `~` fails it.
- **End to end, in `VagueSemanticsTypedSpec`,** through parse, bind and
  evaluate, as `docs/WORKING-INSTRUCTIONS.md` requires for the new public
  `LiteralValidator`: a catalog with a numeral sort `Loss` and a text sort
  `Name`. `gt_loss(x, 5)` evaluates. `gt_loss(x, "5")` returns
  `BindError(List(LiteralKindMismatch(Loss, Numeral, "5")))`.
  `named(x, "a1")` evaluates, and `named(x, 1)` returns
  `BindError(List(LiteralKindMismatch(Name, Text, "1")))`.

The ULID (Universally Unique Lexicographically Sortable Identifier, the
identifier register gives a node) in the table is a 26-character Crockford
base-32 string chosen here. `NestingBoundStackSpec` is unchanged and must stay
green.

### 7.2 Commands

```bash
sbt "folEngineJVM/testOnly *NestingBoundStackSpec"   # expected: passes
sbt test                                             # expected: both platforms pass
```

---

## 8. Consumer-document impact

- `README.md`, "pretty printing with round-trip fidelity": becomes true. No
  change.
- `docs/VagueQuantifiers.md`, the syntax table under "Components": a row
  "Literal | a number bare, text in quotes | `42`, `0.05`, `"IT Risk"`".
- Scaladoc: `FOLPrinter`'s class comment states the law of §3.7;
  `printTerm`'s example `Fn("f", []) => "f"` becomes `"f()"` and gains
  `Numeral` and `Const` lines; `infixPrec`'s level list becomes the table of
  §3.5; `printPrefix` gains §4.9's scaladoc. `TermParser`'s class comment lists
  `42` as a numeral and `"IT Risk"` as a constant. `TokenKind.Decimal`,
  `LiteralParser`, `TypeCatalog` and `QueryBinder` per §4.
- `CHANGELOG.md`, under 0.24.0: the breaking changes (`Term.Numeral`,
  `LiteralValidator`, `LiteralParser.kind`, `LiteralKindMismatch`, a quoted
  number at a numeral sort, `nil`) and the printer fixes.
- `docs/Architecture.md`: the record-table row of §6.2. No other passage is
  stale.

**What register must do.** On approval this is written once into register's
`docs/dev/TODO.md`:

- adopt 0.24.0 in `PLAN-MITIGATION-DESIGN-VIEW.md` §12;
- write each of the six entries of `RiskTreeKnowledgeBase.literalValidators`
  as a `LiteralValidator`: `Loss` and `Probability` take `Numeral`, the four
  reference sorts take `Text`;
- add `TypeCheckError.LiteralKindMismatch` to `BindProblem`'s match, and decide
  its refusal code for a numeral at a reference sort;
- check saved queries and targeting predicates for a number written between
  quotes, which no longer binds;
- amend ADR-028 §2 and its appendix ("Literal Resolution", §5) and ADR-029 §3
  as §6.1's Layer 4 rows state.

---

## 9. File inventory

The gated files are listed in `docs/PLAN-printer-round-trip-INVENTORY.md`,
which the user owns.

Outside the gated region, listed so the scope is complete: `CHANGELOG.md`,
`docs/VagueQuantifiers.md`, `docs/Architecture.md`, `docs/ADR-026.md` (new),
`docs/ADR-001.md`, `docs/ADR-002.md`, `docs/ADR-007.md`, `docs/ADR-015.md`,
`docs/ADR-018.md`, `docs/ADR-024.md`,
`.claude/skills/vql-adr-constraints/SKILL.md`. Three other documents
quote `ConstRef`, `LiteralRef`, `DeclarationSite.Constant` or
`constants` and now write the `LiteralText` of §4.17:
`docs/ADR-016-carrier-witness-on-symmetric-value-typeclasses.md`,
`docs/PLAN-catalog-errors-in-vql-error.md` and
`docs/PLAN-node-returning-functions.md`. `PrinterUtil.scala` keeps every
signature: `printBinaryInfix` already takes the associativity as a parameter.

---

## 10. Phases

1. **Phase 1, the corpus.** The records of §6.2 are written, and the coverage
   check of `vql-adr-constraints` prints nothing.
2. **Phase 2, the code.** §4 in dependency order: `StringUtil` and `Lexer`,
   `Term` and its walks, `TermParser` and both boundaries, the printer, then
   `vql.error`, the catalog, `LiteralParser` and the binder. Then the tests of
   §7.1, the scaladoc and changelog of §8, and the commands of §7.2. Then the
   register entry of §8.
3. **Release.** The user runs the version change and `docs/RELEASE.md`. The
   version change is
   `sed -i 's/^ThisBuild \/ version      := .*/ThisBuild \/ version      := "0.24.0"/' build.sbt`.

Register adopts the release in `PLAN-MITIGATION-DESIGN-VIEW.md` §12, in the
repository `register`.
