# Implementation Plan: Printer Round Trip

**Status:** Written 2026-11-26, rewritten the same day on the user's ruling for
literal kinds. `PRT-D-1` is ruled (§5). §11, added 2026-12-04, holds the fixes
that the reviews of this release brought: `PRT-D-2` to `PRT-D-6` are ruled.
§12, added 2026-12-05, bounds commas, answer variables and the names a
validation refusal holds: `PRT-D-7` and `PRT-D-8` are ruled. §12.9, added
2026-12-08, refuses a free scope variable that is neither the quantified
variable nor an answer variable: `PRT-D-9` is ruled.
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
numeric part of `TermParser.isConstName`, which calls it (approved
2026-12-08, §4.6).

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

Every OCaml block stays verbatim (ADR-007 C11). The body of `isConstName` is
`StringUtil.isNumeral(s) || s == NilName` (approved 2026-12-08), so the parser
picks the numeral arm for exactly the text `Term.mkNumeral` requires. It
differs from `forall numeric (explode s) or s = "nil"` on the empty string
alone, and its scaladoc says so. A hand-built empty word is refused by
`Term.mkVar` where `Term.mkNumeral` refused it. The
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

**What register must do.** `CHANGELOG.md` under 0.24.0 records the changes
register meets:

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
`docs/archive/plans/DONE_PLAN-catalog-errors-in-vql-error.md` and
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

---

## 11. Continuation: fixes from the reviews of this release

Three reviews ran on 0.24.0 before its release: a security review, a routine
review and a complex review. Their coverage entries are in
`docs/reviews/REVIEW-main.md`. This section records what they changed. §11.1
lists what landed first. §11.2 to §11.5 specify the rest. All of it ships in
0.24.0, which is not yet released.

### 11.1 Landed

- **`PRT-D-2`, ruled 2026-12-04: a trailing-tokens refusal keeps a fixed
  number of tokens.** `ParseError.Trailing` is
  `(first, rest, omitted, position)` and `ParseRefusal.TrailingTokens` is
  `(first, rest, omitted)`. `rest` holds at most `ParseError.TrailingKept`
  tokens. The number 7 is chosen by this library and equals the limit register
  already applied.
- `LiteralParser[Double]` refuses a numeral that is not finite.
- `TypedSemantics.evaluateOverRange` passes the sample to scope evaluation in
  the range's order, so the refusal reported is the first in domain order
  (ADR-025 §3, §5).
- `TypedSemantics.elementsWhere` is the one walk behind range extraction,
  scope evaluation and `satisfyingSet`.
- `.github/workflows/scala-steward.yml` imports its signing key with a shell
  step and uses no third-party action for it.

### 11.2 `PRT-D-3`, ruled 2026-12-04: exact evaluation is a case of its own

**The symbols this section uses.** Each is the name `docs/VagueQuantifiers.md`
and ADR-003 give it.

- **N** is the number of elements in the query's range. The range is the set
  of elements the query is about, and the sample is drawn from it. The code
  calls N `populationSize`.
- **n** is the number of those N elements the scope is evaluated on. The code
  calls it `sampleSize`. It is never above N.
- **p** is the share of the n evaluated elements that satisfy the scope.
- **ε** is the margin of error a caller asks for, `SamplingParams.epsilon`.
- **z** is the critical value of the caller's confidence level,
  `SamplingParams.zScore`. It is 1.96 at 95%.
- **n₀** is the sample size the margin ε needs when the range is unlimited,
  `z² / (4ε²)`.

**The defect.** `SamplingParams.exact` is ε = 1e-6, and the sample-size
formula is `n = ceil(n₀ / (1 + n₀/N))`. The formula equals
`ceil(N − N²/(N + n₀))`, which is N only while `N² < N + n₀`. With ε = 1e-6
that holds for a range of up to 1 287 914 elements. Above it, the setting
named exact leaves elements unevaluated. The formula's value is below N for
every ε above zero, so exactness came from rounding.

**The ruling.** The user ruled option B: exactness is stated, not computed.

**Signatures.** `core/src/main/scala/vql/sampling/SamplingParams.scala`:

```scala
/** How many of a range's elements the scope is evaluated on. */
enum EvaluationMode:
  /**
   * Every element. For a range that holds an element, the proportion is the true one and its
   * interval is that one value.
   */
  case Exact

  /** A sample whose size `params` sets. */
  case Sampled(params: SamplingParams)
```

`SamplingParams.exact` is removed. Family: the sampling settings of
`SamplingParams.scala`, where `case class SamplingParams(epsilon: Double,
alpha: Double)` is the existing member. No existing type denotes the choice
between a full count and a sample. The type is pure data, so it is an `enum`
(ADR-006). Its name and its case names are the rows "Exact" and "Sampled" of
"Evaluation Modes" in `docs/VagueQuantifiers.md`.

`core/src/main/scala/vql/sampling/SampleSizeCalculator.scala`:

```scala
/**
 * The number of the `populationSize` elements the scope is evaluated on: all of them under
 * `Exact`, and `calculateSampleSize(populationSize, params)` under `Sampled(params)`.
 */
def sampleSize(populationSize: Int, mode: EvaluationMode): Int

/**
 * The Wilson interval of a sample of `sampleSize` elements drawn without repeats from
 * `populationSize` elements. A sample that is the whole population gives `(proportion, proportion)`.
 */
def confidenceInterval(
  proportion: Double,
  sampleSize: Int,
  populationSize: Int,
  params: SamplingParams,
): (Double, Double)
```

The existing `confidenceInterval(proportion, sampleSize, params)` stays, for a
sample whose population size is not known. An `Int` here is a count and a
`Double` a share or a bound. The engine has no type for either, as the
existing signatures of this object show.

`core/src/main/scala/vql/sampling/ProportionEstimator.scala`:

```scala
case class ProportionEstimate(
  sampleSize: Int,
  successes: Int,
  populationSize: Int,                     // §12.10
  confidenceInterval: (Double, Double),
  mode: EvaluationMode):

  /** The share `successes / sampleSize`, and 0 for an estimate of no elements. */
  def proportion: Double

  /** Half the width of the confidence interval. */
  def marginOfError: Double

object ProportionEstimate:
  /** The share `successes / sampleSize`, and 0 for no elements. */
  private[sampling] def share(successes: Int, sampleSize: Int): Double

  def empty(mode: EvaluationMode): ProportionEstimate

object ProportionEstimator:
  /** Requires `sampleSize <= populationSize`, and `sampleSize == populationSize` under `Exact`. */
  def estimateFromCount(
    successes: Int,
    sampleSize: Int,
    populationSize: Int,
    mode: EvaluationMode,
  ): ProportionEstimate
```

The share and the margin are computed, not stored (approved 2026-12-08). An
estimate that stored the share beside its counts could hold "1 of 10" and
90%, and the verdict, read from the counts, then contradicted the printed
share. The constructor's interval check now refuses such an estimate, because
the computed share 0.1 lies outside an interval written around 0.9. `share` is
the one place the division is written: the accessor, `estimate` and
`estimateFromCount` call it. The check that the share lies in [0, 1] goes,
because counts the class already requires to be in order cannot give another
share.

`ProportionEstimate.params` becomes `mode`, because an exact result has no
sampling settings. `estimate`, `estimateWithSampling`, `adaptiveEstimate` and
`batchEstimate` keep their `params: SamplingParams` and record
`EvaluationMode.Sampled(params)`. `estimate` takes `sample: IndexedSeq[A]`
where it took a `Set[A]`, because the sampler of §11.5 returns a `Vector`
(echoed and approved 2026-12-04). Their intervals are unchanged, with one
exception approved on 2026-12-07: a sample of one has its Wilson interval in
both forms of `confidenceInterval`, where it had `(p, p)`. A second
exception was approved on 2026-12-08: the interval of a share of 0 starts at
exactly 0, and the interval of a share of 1 ends at exactly 1. In exact
arithmetic the Wilson centre and half-width are equal at a share of 0, and
they sum to 1 at a share of 1. The `Double` sum can miss either value by one
rounding step, so `wilsonScoreInterval` returns the value itself.
`ProportionEstimate.toString` prints the confidence level its mode holds, and
no level under `Exact`. It prints "95%" for every estimate today.

`core/src/main/scala/vql/typed/TypedSemantics.scala` and
`core/src/main/scala/vql/semantics/VagueSemantics.scala`:

```scala
def evaluate(
  query: BoundQuery,
  model: RuntimeModel,
  answerTuple: Map[VariableText, Value],
  mode: EvaluationMode,
  hdrConfig: HDRConfig,
): Either[QueryError, EvaluationOutput[Value]]

def evaluateTyped(
  query: ParsedQuery,
  folModel: FolModel,
  answerTuple: Map[VariableText, Value],
  mode: EvaluationMode,
  hdrConfig: HDRConfig,
): Either[QueryError, EvaluationOutput[Value]]
```

The parameter `samplingParams: SamplingParams = SamplingParams.exact` becomes
`mode`. No parameter of either function has a default (ruled 2026-12-04).
Today `answerTuple` defaults to `Map.empty`, `samplingParams` to
`SamplingParams.exact` and `hdrConfig` to `HDRConfig.default`. A default lets
a caller choose the mode and the seed of the sample without writing either, so
the choice is visible nowhere. Every caller now writes all three: `Map.empty`
for a query with no answer variable, the mode, and `HDRConfig.default` or its
own seed. The private `evaluateOverRange` takes the mode.
`core/src/main/scala/examples/VagueDemo.scala` passes `Map.empty`,
`EvaluationMode.Exact` and `HDRConfig.default`.

**Behaviour.**

- Under `Exact` every element of the range is evaluated, so n = N whatever the
  size of the range. No formula computes it. One evaluation path remains: the
  mode sets n, and everything after it is shared.
- Under `Sampled(params)` the sample size is
  `n = ceil(n₀ × N / (n₀ + N − 1))`, kept within 1 and N (ruled 2026-12-04).
  `SampleSizeCalculator.calculateSampleSize` computes `n₀ × N / (n₀ + N)`
  today, which drops the `− 1`. The exact form follows from the variance in
  the next point: setting `p(1−p)/n × (N−n)/(N−1)` equal to `p(1−p)/n₀` and
  solving for n gives it. The sample size and the interval then rest on one
  expression. The result is at most one element larger than today's. For
  N = 100, ε = 0.1 and 95% confidence, n₀ is 96.04, today's size is 49 and
  the exact size is 50. The paper's formula (2) gives n₀ alone, for a sample
  drawn with repeats. The correction for a draw without repeats is this
  library's, under ADR-003. The signature is unchanged.
- The interval of the typed pipeline applies the finite population correction.
  The variance of a share measured on n of N elements drawn without repeats is
  `p(1−p)/n × (N−n)/(N−1)`. That is the variance of a sample of
  `m = n(N−1)/(N−n)` elements drawn with repeats, so the Wilson interval is
  computed at `m`. At n = N the variance is zero and the interval is the share
  itself. The method is chosen here. ADR-003 §4 states that the interval
  carries this correction, and the code applied none.
- A result under `Exact` over a range that holds an element has the interval
  `(p, p)` and the margin 0. An empty range has the interval `(0, 1)`. A sampled
  result's interval is narrower than before whenever n is a large part of N.
  `satisfied` is decided from the two counts, in exact arithmetic (approved
  2026-12-08, below). An empty range is not satisfied under any quantifier.

**The verdict is judged on the parsed quantifier (ruled 2026-12-04).**

Two types hold a query's quantifier. `Quantifier` is what the parser produces.
It holds the threshold as the two whole numbers the query states, `k` and `n`
of the paper's `k/n`, and `Quantifier.accepts` holds the paper's verdict rule
(Definition 2). `VagueQuantifier` holds the same threshold as one `Double`.

The defect: `TypedSemantics.evaluate` turns the parsed `Quantifier` into a
`VagueQuantifier` with `VagueQuantifier.fromQuantifier`. `VagueQuantifier.evaluate`
then calls `toQuantifier`, which writes the `Double` back as
`round(t × 1000) / 1000`, and judges against the rounded ratio.
`VagueQueryResult.isSignificant` reads the same rounded ratio. A threshold of
`1/3` is judged as `0.333`. With "at most 1/3", tolerance 0 and a share of
exactly 1/3, the verdict is "not satisfied".

The ruling: the pipeline keeps the parsed `Quantifier` from the query to the
result and judges with the rule of `object Quantifier`. Nothing is converted.
`VagueQuantifier` is removed.

`core/src/main/scala/vql/result/VagueQueryResult.scala`:

```scala
final case class VagueQueryResult private (
  satisfied: Boolean,
  quantifier: Quantifier,
  estimate: ProportionEstimate):

  def domainSize: Int                      // estimate.populationSize, §12.10
  def proportion: Double                   // estimate.proportion
  def confidenceInterval: (Double, Double) // estimate.confidenceInterval
  def sampleSize: Int                      // estimate.sampleSize
  def satisfyingCount: Int                 // estimate.successes

object VagueQueryResult:
  def fromEstimate(quantifier: Quantifier, estimate: ProportionEstimate): VagueQueryResult
```

- The result stores no copy of what its estimate holds, and `fromEstimate` is
  its only builder (approved 2026-12-08). The constructor is private, so
  `satisfied` is always the verdict on the estimate's counts. The verdict stays
  a stored field computed in the companion, because ADR-004 §1 allows a data
  type no methods beyond structural accessors. The class is `final`, so no
  subclass reaches the constructor. Every reader is unchanged:
  `result.proportion`, `result.sampleSize`, `result.satisfyingCount` and
  `result.confidenceInterval` return what they returned. A caller that built a
  result by hand calls `fromEstimate`.

- `fromEstimate` sets `satisfied` to
  `estimate.sampleSize > 0 && Quantifier.acceptsCount(quantifier, estimate.successes, estimate.sampleSize)`
  (approved 2026-12-08). It replaces
  `Quantifier.accepts(quantifier, estimate.proportion, Quantifier.tolerance(quantifier))`,
  which judged the share as a `Double`. `0.8 - 0.1` is `0.7000000000000001` in
  a `Double`, so "at least 4/5" with tolerance 0.1 refused 7 of 10.

  ```scala
  def acceptsCount(q: Quantifier, successes: Int, total: Int): Boolean
  ```

  It requires `total > 0` and `0 <= successes <= total`. It compares
  `successes × n − k × total` with `tolerance × n × total`, the first in `Long`
  and the second in `java.math.BigDecimal`, where the tolerance is the decimal
  its `Double` prints as. The two `Int` parameters are counts and the result is
  a verdict, so no opaque type applies. Family: the functions of
  `object Quantifier` in `core/src/main/scala/vql/quantifier/Quantifier.scala`,
  beside `accepts(q, prop, epsilon)`. `accepts` judges a `Double` share and no
  member judges counts. `accepts` stays for a caller that holds a share alone.
- An estimate of no elements is not satisfied, because Definition 2 requires a
  range that holds an element. `fromEstimate` accepted it for an "at most"
  quantifier and for "about 0".
- `isSignificant` is true for an interval that is the one value `proportion`.
  Otherwise it reads `Quantifier.acceptanceRange(quantifier)`.
- `summary` prints `Quantifier.prettyPrint(quantifier)` where it printed
  `quantifier.describe`. A summary line then names the quantifier in the
  paper's notation, `Q[≤]^{1/3}[tol=0.0]`.
- `summary` prints a share as a whole percentage. The share is rounded to a
  hundredth of a percent and then cut to the whole percent below (approved
  2026-12-08). The rounding removes the binary error of the multiplication:
  `0.29 * 100` is `28.999999999999996` in a `Double`, and the summary printed
  28% for 29 of 100. A share within 0.005 of a percent below a whole percent
  prints as that percent: 2 of 201 is 0.995% and prints as 1%. Two counts
  give such a share only from a total above 200, because a share that is not
  a whole percent lies at least `1/total` of a percent away from one.
- `TypedSemantics.evaluate` passes `query.quantifier` on. The private
  `evaluateOverRange` takes a `Quantifier`. For an empty range it returns
  `VagueQueryResult.fromEstimate(quantifier, ProportionEstimate.empty(mode))`,
  and `emptyResult` is removed (approved 2026-12-08).

No new type: `Quantifier` is the existing type for the concept, in
`core/src/main/scala/vql/quantifier/Quantifier.scala`.

`core/src/main/scala/vql/quantifier/VagueQuantifier.scala` is deleted. The
user runs the `git rm`, because the hook refuses a shell write in the gated
region.

- No entry point of the library accepts a `VagueQuantifier`. Its two uses in
  main code are the conversion and the result field above. Register builds one
  in one test.
- It holds named values `most`, `many`, `several`, `few` and others as fixed
  shares. The paper excludes these: "A particular challenge arises for
  modeling the often used expressions *many* and *few*, since their meaning
  does not just depend on the proportion of elements satisfying the scope
  predicate" (section 7). They go with the type.
- `VagueQuantifierSpec` is deleted with it, and its tests are sorted into
  three groups first. The typed DSL was removed the same way: its tests that
  pinned surviving behaviour were translated, and the rest went with the code.
  - **Translated to `Quantifier` and kept.** The tests on what survives: which
    shares a quantifier accepts, the estimate over a population under
    sampling and under `Exact`, the empty population, the three tests of
    `isSignificant`, and the format of `summary`. They move to
    `QuantifierSpec`, `SamplingSpec` and a spec of `VagueQueryResult`. A
    threshold written as a `Double` is written as the equal ratio, so `0.7`
    becomes `7/10`.
  - **Deleted with the code they pin.** The tests of `describe`, of the named
    values `aboutHalf`, `most` and `few`, of the three percentage factories,
    and of the `require` on a `Double` threshold.
  - **Changed expectation.** The `summary` test expects the paper's notation.
    It is presented before it is changed. It compares with
    `Quantifier.prettyPrint` of its quantifier and not with a literal, because
    a tolerance of 0 prints as `0.0` on the JVM and as `0` on Scala.js
    (approved 2026-12-05; the difference is T-020 in `docs/TODOS.md`).
- `CompoundRangeSpec` passes its `Quantifier` to `fromEstimate` unconverted.

**`significantDifference` uses the critical value of its level (ruled
2026-12-04).** `ProportionEstimator.significantDifference` holds the critical
values of the levels 0.05 and 0.01 and uses the first for every other level.
A call at level 0.10 is judged at 0.05.

`core/src/main/scala/vql/sampling/NormalApprox.scala`:

```scala
/**
 * Whether `alpha` has a two-tailed critical value: it lies in (0, 1), and `1 − alpha/2` is below
 * 1 as a `Double`. An alpha so small that `1 − alpha/2` rounds to 1 has none.
 */
def hasCriticalValue(alpha: Double): Boolean

/** The z with `P(|Z| > z) = alpha` for a standard normal Z. Requires `hasCriticalValue(alpha)`. */
def twoTailedCritical(alpha: Double): Double
```

`hasCriticalValue` was approved on 2026-12-08. An alpha below about `2.2e-16`
makes `1 − alpha/2` equal to 1 in a `Double`, and `inverseCDF(1.0)` takes the
logarithm of 0. `SamplingParams` and `twoTailedCritical` are the two readers
of alpha, and both require `hasCriticalValue(alpha)`. The `Double` parameter is
a probability and the result is a verdict, so no opaque type applies. Family:
the functions of `object NormalApprox` in
`core/src/main/scala/vql/sampling/NormalApprox.scala`, beside
`inverseCDF(p: Double): Double`. No member states this bound, which
`SamplingParams` held as its own `require`.

It is `inverseCDF(1.0 - alpha / 2.0)`, the expression `SamplingParams.zScore`
holds today. `zScore` calls it, and so does `significantDifference`, whose
signature is unchanged. `significantDifference` computes the critical value
on entry (approved 2026-12-08), so an alpha with no critical value is refused
also for an empty estimate and for two estimates with no spread. The constants `Alpha99`, `AlphaTolerance`,
`ZCritical95` and `ZCritical99` go. Family: the functions of `NormalApprox`,
where `def inverseCDF(p: Double): Double` is an existing member.

`ProportionEstimator.adaptiveEstimate` is not changed here. Its stopping rule
is T-019 in `docs/TODOS.md`.

### 11.3 `PRT-D-4`, ruled 2026-12-04: a token's text is at most 64 characters

**The defect.** A trailing-tokens refusal keeps eight tokens, and each token
keeps its whole text. `WordText` checks which characters a word holds and not
how many. A caller that sends one word of a million letters receives a refusal
of a million characters. ADR-022 §1 says "A refusal's size does not grow with
the input".

**The rulings.** The user ruled option B: the engine bounds a token's text.
The user then ruled where the check runs: in the lexer, as a `LexFailure`, so
the refusal carries the offset of the token.

**Signatures.** `core/src/main/scala/lexer/TokenText.scala`:

```scala
object TokenText:
  /** The most characters a word or a quoted literal's content holds. */
  val MaxLength: Int = 64

  /** The most characters a joined decimal holds: two words and the dot between them. */
  val MaxDecimalLength: Int = 2 * MaxLength + 1
```

`WordText.apply` adds `value.length <= TokenText.MaxLength` to its `require`.
`DecimalText.apply` and `LiteralText.apply` add
`value.length <= TokenText.MaxDecimalLength`, because a `LiteralText` also
holds a numeral. `DecimalText.admits` also requires `WordText.admits` of each
side of the dot (approved 2026-12-07), so neither side exceeds 64 digits. `LiteralText.admits` and `VariableText.admits` add the
condition of the type they test for, so `admits` and `apply` agree.
`SymbolText.admitsPredicate` and `admitsFunction` follow through
`VariableText.admits`.

The user ruled the number 64 on 2026-12-04. It is the longest name register
allows: a node name is at most 50 characters and a scenario name at most 64
(`SafeNameConstraint` and `ScenarioNameInputConstraint` in `OpaqueTypes.scala`
in the repository `register`). The number 129 follows from it: `Lexer` joins a
decimal from two words after lexing, when no offset is left to report, so the
decimal's limit is the most two words within the limit can make.

`core/src/main/scala/lexer/LexFailure.scala`:

```scala
enum LexFailure:
  case UnterminatedLiteral
  case NewlineInLiteral
  case RefusedLiteralCharacter

  /** A word or a quoted literal holds more than `limit` characters. */
  case TokenTooLong(limit: Int)
```

Its message is `s"A word or a quoted literal holds more than $limit characters"`.
Family: `LexFailure`, why `Lexer.lex` refused its input, where
`case RefusedLiteralCharacter` is an existing member. `NestingFailure` holds
limits too, and it is not joined: its cases are found by counting tokens and
carry no position, and this one is found while one token is read. The `Int`
is a count, as `limit: Int` is in `NestingFailure`.

`core/src/main/scala/lexer/Lexer.scala`, no signature changes:

- `lex`, in the branch that reads an alphanumeric run, throws
  `LexerError(LexFailure.TokenTooLong(TokenText.MaxLength), afterSpace.length)`
  when the run is longer than the limit. `remaining` counts from the word's
  first character.
- `lexStringLit` throws the same failure when the content passes the limit
  before the closing quote. `remaining` counts from the opening quote, so both
  refusals point at the start of the token.

**Behaviour.**

- `FOLParser.parse` and `VagueQueryParser.parse` refuse a text holding a longer
  word or literal with `ParseError.Lex` or `ParseRefusal.Lexical`, and
  `SourcePosition.At` the token's first character. Both boundaries already
  convert a `LexerError` so.
- `NestingBound` and `NestingFailure` are unchanged.
- A `Token.OpSym` is not bounded. A refusal carries an unknown operator as
  `TokenKind.UnknownOperator`, which holds no text.
- A lexer passed to `FOLParser.parseWithLexer` keeps the limit as it keeps the
  alphabet. A `Token.Word` it returns outside either makes `WordText` throw
  an `IllegalArgumentException`, which propagates as today.
- A caller that builds a `VariableText`, a `SymbolText` or a `LiteralText`
  from a longer string gets an `IllegalArgumentException`, as for any other
  text no query can produce (ADR-012).
- A trailing-tokens refusal then holds at most eight tokens of at most 129
  characters each.

### 11.4 `PRT-D-5`, ruled 2026-12-04: `Extract[Double]` accepts every numeric carrier that is exactly a `Double`

**The defect.** `Extract[Double]` tests `case d: Double`, then `case n: Long`.
On Scala.js every number other than a `Long` is one JavaScript number, so an
`Int` carrier passes the first test. On the JVM it passes neither and is
refused. One model evaluates on one build and is refused on the other.

**The ruling.** The user ruled option B, provided it is correct for the query
language and the vague semantics. It is. A number written in a query becomes a
`Long` or a `Double` carrier through the library's parsers, so no query text
reads differently. The share a query computes counts elements, and extraction
decides only what a dispatcher receives. Each added conversion is exact.

**The change.** `core/src/main/scala/vql/typed/Extract.scala`:

```scala
/** Extract a `Double` carrier; widens a `Long`, `Int`, `Short`, `Byte` or `Float` carrier. */
given Extract[Double] with

  def apply(v: Value): Either[String, Double] =
    v.raw match
      case d: Double => Right(d)
      case n: Long   => Right(n.toDouble)
      case n: Int    => Right(n.toDouble)
      case n: Short  => Right(n.toDouble)
      case n: Byte   => Right(n.toDouble)
      case f: Float  => Right(f.toDouble)
      case other     =>
        Left(s"Extract[Double]: expected a numeric carrier for sort '${v.sort.value}', got ${describe(other)}")
```

The signature is unchanged. A `Float` keeps its own value, so the `Float`
nearest to 0.1 reads as 0.100000001490116 and does not equal the numeral 0.1
of a query. Scala.js already behaves so. The class name `describe` prints
still differs between the builds, and the scaladoc says so.

### 11.5 `PRT-D-6`, ruled 2026-12-04: a result lists its elements in the domain's order

**The defect.** `EvaluationOutput.rangeElements`, `satisfyingElements` and the
result of `satisfyingSet` are `Set[Value]`. The engine computes each in the
domain's order and then puts it into a set, which lists more than four
elements by hash code. The order the engine computed is lost.

**The ruling.** The user ruled option B: each result is a `Vector[Value]` in
the domain's order. The domain's order is the one `OrderedDomain.of` gives a
domain when the model is built (ADR-025 §5). Each result holds every element
once, so `.toSet` gives the set of the paper's Definition 2.

**Signatures.** `core/src/main/scala/vql/result/EvaluationOutput.scala`:

```scala
case class EvaluationOutput[D](
  result: VagueQueryResult,
  rangeElements: Vector[D],
  satisfyingElements: Vector[D])
```

`core/src/main/scala/vql/typed/TypedSemantics.scala` and
`core/src/main/scala/vql/semantics/VagueSemantics.scala`:

```scala
def satisfyingSet(
  formula: BoundFormula,
  variable: BoundVar,
  model: RuntimeModel,
): Either[QueryError, Vector[Value]]

def satisfyingSet(
  formula: Formula[FOL],
  variable: VariableText,
  folModel: FolModel,
): Either[QueryError, Vector[Value]]
```

**The invariant, stated in scaladoc.** The scaladoc of
`EvaluationOutput.rangeElements`, of `EvaluationOutput.satisfyingElements`
and of both `satisfyingSet` functions states these three sentences: the
`Vector` holds each element once; its elements are in the order of the
domain they come from; `.toSet` is the set of the paper's Definition 2. The
scaladoc of `Sampler.sample` states the first two for the population. Each
holds by construction, because every such `Vector` is a filter of an
`OrderedDomain`, which holds distinct elements in sorted order.

The name `satisfyingSet` stays. ADR-017 names the entry, and its result is
still a set of distinct elements, now listed in order. The private
`collectSatisfyingSample` returns `Vector[Value]`. The three `.toSet` calls in
`TypedSemantics` go.

**The sampler returns its sample in the population's order.** This follows
from the ruling: the sample is the one collection left that the engine
computes in order and returns as a set. `TypedSemantics.evaluateOverRange`
repairs it today with `rangeElements.filter(sample.contains)`.

`core/src/main/scala/vql/sampling/Sampler.scala`:

```scala
trait Sampler[A]:
  /** `n` of the population's elements, in the population's order. All of them when `n` is at least its size. */
  def sample(population: IndexedSeq[A], n: Int): Vector[A]

  def sampleWithPredicate(population: IndexedSeq[A], n: Int, predicate: A => Boolean): (Vector[A], Int)

object Sampler:
  def apply[A](config: HDRConfig = HDRConfig.default): HDRSampler[A]
  def autoSample[A](
    population: IndexedSeq[A],
    params: SamplingParams = SamplingParams(),
    config: HDRConfig = HDRConfig.default,
  ): (Vector[A], Int)
```

`core/src/main/scala/vql/sampling/HDRSampler.scala`:

```scala
class HDRSampler[A](config: HDRConfig) extends Sampler[A]:
  def sample(population: IndexedSeq[A], n: Int): Vector[A]

object HDRSampler:
  def apply[A](config: HDRConfig = HDRConfig.default): HDRSampler[A]
  def forEntityVar[A](entityId: Long, varId: Long, seed3: Long = 0L, seed4: Long = 0L): HDRSampler[A]
```

- `HDRSampler` runs the same partial Fisher-Yates swaps on an array of
  positions, `0` until the population's size. It sorts the first `n`
  positions and returns the elements at them. The elements selected are the
  ones selected today, for the same population and the same `HDRConfig`.
- The `ClassTag[A]` requirement goes from `HDRSampler`, `Sampler.apply`,
  `Sampler.autoSample` and from `estimateWithSampling`, `adaptiveEstimate` and
  `batchEstimate` in `ProportionEstimator.scala`. It existed to build the
  array of elements. A caller never writes it, so no call changes.
- The defaults in the signatures above are the ones the code holds today.
  The ruling of §11.2 on defaults names `evaluate` and `evaluateTyped`, and
  these signatures are outside it.
- `evaluateOverRange` passes the sample on as it receives it.

An `Int` here is a count and a `Long` a seed of `HDRConfig`, as in the
existing signatures.

Nothing in §11.2 to §11.4 depends on this section.

### 11.6 ADR alignment for §11.2 to §11.5

| Record | Relevant | Verdict | Basis |
|---|---|---|---|
| ADR-001 | yes | compliant | `evaluateTyped` stays the entry of §5. One parameter is renamed, and its three defaults go. |
| ADR-002 | yes | compliant | Both boundaries keep one `try/catch`, and its `LexerError` arm converts the new failure unchanged. |
| ADR-003 | yes | amended | §3 rules that exact is "the degenerate case of 'sampled'" at ε = 1e-6. `PRT-D-3` replaces that. §4's sketch and its statement on the correction are brought to the code. §2's sketch of `sample` returns `Set[A]`, and `PRT-D-6` makes it a `Vector[A]` in the population's order. |
| ADR-004 | yes | amended | `EvaluationMode` is inert data in `vql.sampling`. The limit and its failure sit in `lexer`, which imports only `util`. No rule changes. The package diagram names `VagueQuantifier`, which is removed. |
| ADR-006 | yes | amended | `EvaluationMode` is a pure-data `enum`. `TokenTooLong` joins a pure-data `enum` with a derived `message`. The rule of §2 is unchanged. Its two code samples and one row of its implementation table show `VagueQuantifier`, which is removed. |
| ADR-007 | yes | amended | `Lexer.lex` is a port of `intro.ml`, and its alphanumeric branch gains a length test and a `throw`. The user ruled this on 2026-12-04. The review criterion records it. C2, C10 and every lexer signature hold. `TokenText.scala` and `LexFailure.scala` are not ports. |
| ADR-012 | yes | amended | The length is part of what a `WordText` is, so it is a `require`. A too-long token in query text is a `Left` from the boundary. `twoTailedCritical` requires `hasCriticalValue` of its level. The rule is unchanged. One row of its table names the `VagueQuantifier` case classes. |
| ADR-014 | no | — | No sort partition and no quantifiability check changes. |
| ADR-015 | yes | amended | §2 states the `Double` instance as "widens Long -> Double". `PRT-D-5` widens it. The carrier test stays inside the `Extract` instance. |
| ADR-017 | yes | amended | Range extraction stays exhaustive. §2 quotes ADR-003 §3's sentence, and that quotation is brought to the new wording. §6 states that `satisfyingSet` "returns a set". `PRT-D-6` makes it the set's elements in the domain's order. The user approved the amendment on 2026-12-04. |
| ADR-018 | no | — | `FragmentCheck` reads a parsed tree, whose texts are within the limit. |
| ADR-020 | no | — | The binder is not edited. |
| ADR-022 | yes | amended | §1's sentence on a refusal's size becomes true. §2 states the length of each text type. §3 states `LexFailure.TokenTooLong` and its offset. |
| ADR-023 | yes | compliant | No error type moves, and `vql.error` gains no import. |
| ADR-024 | yes | compliant | `NestingBound.check` is unchanged. The lexer stays iterative: the length test reads a run `lexwhile` has already returned. |
| ADR-025 | yes | amended | The sample is still drawn from the range in domain order and evaluated in that order. §5 rules the order of what evaluation reads. `PRT-D-6` extends it to what evaluation returns, and the record gains that statement. |
| ADR-026 | yes | compliant | A literal's kind and the printer's round trip are unchanged. Every text `FOLParser.parse` returns is within the limit. |
| ADR-016 | — | Proposed | Not validated against. |

**What this continuation writes into the corpus.**

- **ADR-003:** §3 is rewritten for `EvaluationMode`. §4 names
  `estimateFromCount` with its current signature and states the correction.
  The code sample of "Boolean Toggle for Exact vs Sampled" passes
  `EvaluationMode`. The record still rules one evaluation path.
- **ADR-003, for `PRT-D-6`:** §2's sketch of `sample` and `sampleInternal`
  returns a `Vector[A]` in the population's order.
- **ADR-004:** the package diagram's line `quantifier/ VagueQuantifier,
  Quantifier` names `Quantifier` alone.
- **ADR-006:** §2's sample and the anti-pattern sample show `QueryError`, the
  one `sealed trait` left in main code. The implementation table's row for
  `vql/quantifier/VagueQuantifier.scala` goes.
- **ADR-012:** the table row "`VagueQuantifier` case classes" goes.
- **ADR-015:** §2's sketch of `Extract[Double]`.
- **ADR-017:** §2's quotation of ADR-003. §6 and the implementation table
  state that `satisfyingSet` returns the satisfying elements as a
  `Vector[Value]` in the domain's order.
- **ADR-025:** §5 states that every collection of elements evaluation returns
  is in the domain's order. Its cross-ADR sections with ADR-003 and ADR-017
  say the same.
- **ADR-007:** the review criterion gains a paragraph recording the length
  test in `Lexer.lex`, as it records the iterative lexer.
- **ADR-022:** §1 keeps its sentence. §2 states the two length limits. §3
  states `LexFailure.TokenTooLong` with the offset of the token's first
  character. The implementation table's row for `lexer/` names
  `TokenText.MaxLength`.
- **ADR-024:** no change. Its cross-ADR sentence "No single token is at fault"
  stays true, because the length refusal is not a nesting refusal.
- **`vql-adr-constraints`:** the Layer 3 row "ADR-003 × ADR-017" quotes the
  degenerate-case sentence and is brought to the new wording.
- **Layer 4.** The row "ADR-022 §2, §3 → register ADR-035 §5" applies. The
  limit narrows what a text type holds, and `TokenTooLong` holds a number of
  this library and no caller text. Register's ADR-035 §5 lists the lexer's
  refusals, so it gains the new one. The row "ADR-001, ADR-015 → register
  ADR-028" applies to the renamed parameter of `evaluateTyped`: ADR-028 §1–§2
  names that entry. The same row applies to the result's `Vector` type.
- **`docs/PLAN-predicate-satisfying-set.md`**, a plan not yet implemented:
  its §5.1 quotes `satisfyingSet`, `evaluate`, `evaluateOverRange` and
  `collectSatisfyingSample` with the types of 0.23.0. The user ruled on
  2026-12-04 that it is brought to the types of this section.

### 11.7 Verification

Tests to add or change:

- `SamplingSpec`: `calculateSampleSize(100, SamplingParams(0.1, 0.05))` is 50,
  and `calculateSampleSize(1, …)` is 1. An existing assertion that pins a
  sample size one below the exact one is presented before it is changed.
- `SamplingSpec`: `sampleSize(N, Exact) == N` for 2, 1 287 915, 2 000 000 and
  `Int.MaxValue`. `confidenceInterval` with the population size gives `(p, p)`
  at n = N, and an interval inside the uncorrected one for 1 < n < N.
- `VagueSemanticsTypedSpec`, end to end through parse, bind and evaluate: a
  query under `EvaluationMode.Exact` returns `sampleSize == domainSize` and the
  interval `(p, p)`. A query under `Sampled` returns a sample smaller than the
  range.
- Every call of `evaluate` and `evaluateTyped` in the specs passes
  `answerTuple`, `mode` and `hdrConfig`. A call that passed
  `samplingParams = SamplingParams.exact`, or left it out, passes
  `EvaluationMode.Exact`. No assertion changes.
- `VagueQuantifierSpec` is deleted, as §11.2 states. Each assertion moved to
  `QuantifierSpec` is presented before the deletion.
- `QuantifierSpec`: `Quantifier.accepts(Quantifier.mkAtMost(1, 3, 0.0), 2.0 / 6.0, 0.0)`
  is true.
- `QuantifierSpec`: `acceptsCount` agrees with Definition 2 computed in `Long`
  for all three kinds, every `k/n` with `n` up to 10, the tolerances 0, 0.05,
  0.1 and 0.2, and every count up to 30. It accepts 7 of 10 for "at least 4/5"
  with tolerance 0.1, and refuses a total of 0 and successes outside the total.
- `VagueQueryResultSpec`: an empty population does not satisfy "at most 3/10",
  and an exact result at the edge of its range is satisfied and significant.
- `VagueQueryResultSpec`: `VagueQueryResult(…)` does not compile outside the
  class, and a result from `fromEstimate` reads its share, interval and counts
  from the estimate.
- `SamplingSpec`: an estimate's share and margin come from its counts and
  interval, the empty estimate has the share 0 and the margin 0.5, and
  "1 of 10" with the interval `(0.9, 0.9)` is refused. The hand-built estimates
  drop their `proportion` and `marginOfError` arguments. No assertion changes.
- `VagueSemanticsTypedSpec`, end to end: "at least 4/5" with tolerance 0.1
  over ten elements, seven of them matching, is satisfied and significant. A
  query whose range holds no element is not satisfied and not significant
  under "at most 3/10".
- `VagueSemanticsTypedSpec`, end to end: "at most 1/3" with tolerance 0 over
  six elements, two of them matching, is satisfied and significant, and
  `result.quantifier` equals `Quantifier.mkAtMost(1, 3, 0.0)`.
- `VagueSemanticsTypedSpec`, end to end: over a domain of eight elements
  declared out of order, `rangeElements`, `satisfyingElements` and the result
  of `satisfyingSet` each equal the expected `Vector` in the domain's order.
- `SamplingSpec`: `sample` returns its elements in the population's order,
  and returns the population itself when `n` is at least its size. For a
  pinned `HDRConfig` the elements selected equal the set selected at 0.23.0.
- Every assertion that compares a result with a `Set` compares it with the
  `Vector` in the domain's order, or with `.toSet` where the test is about
  membership alone. Each such change is presented before it is made.
- `SamplingSpec`: `twoTailedCritical(0.05)` is 1.960 and
  `twoTailedCritical(0.10)` is 1.645, each within 0.001. Two estimates whose z
  lies between 1.645 and 1.960 differ significantly at level 0.10 and not at
  0.05.
- `SamplingSpec`: an alpha with no critical value is refused by
  `SamplingParams` and by `twoTailedCritical`. The interval of a share of 0
  starts at 0, and of a share of 1 ends at 1.
- `VagueQueryResultSpec`: the summary prints 29 of 100 as 29%.
- `LexerSpec`: a word of 64 characters lexes, and one of 65 throws
  `LexerError(TokenTooLong(64), remaining)` with `remaining` counted from the
  word's first character. The same holds for a quoted literal, counted from
  its opening quote. A decimal of two 64-digit words lexes as one word.
- `FOLParserSpec` and `VagueQueryParserSpec`: the text `p(x) /\ q(` followed
  by a 65-letter word and `)` gives
  `ParseError.Lex(TokenTooLong(64), SourcePosition.At(10))` and
  `ParseRefusal.Lexical(TokenTooLong(64))` at the same position.
- `TokenTextSpec`, or the spec that holds the text types' tests: `WordText`
  throws at 65 characters, `DecimalText` and `LiteralText` at 130, and each
  `admits` is false there.
- `ExtractSpec`: an `Int`, a `Short`, a `Byte` and a `Float` carrier each
  extract as a `Double`, on both platforms.
- An existing assertion that parses a word longer than 64 characters is
  presented before it is changed.

Commands:

```bash
sbt "folEngineJVM/testOnly *NestingBoundStackSpec"   # expected: passes
sbt test                                             # expected: both platforms pass
```

### 11.8 Consumer-document impact

- `README.md`: every example call of `evaluateTyped` passes `answerTuple`,
  `mode` and `hdrConfig`.
- `docs/VagueQuantifiers.md`: the table "Evaluation Modes" names
  `EvaluationMode.Exact` and `EvaluationMode.Sampled(SamplingParams.default)`.
  The rows that name `estimateWithSampling` for the pipeline name
  `estimateFromCount`. The row "VagueQuantifier threshold" goes. The row
  "Sample S ⊆ D_R" and the sample of `satisfyingSet` state `Vector`. The row
  "Check quantifier" names `fromEstimate(quantifier, estimate, N)`.
- `docs/Architecture.md`: the sentence "`SamplingParams.exact` forces n = N",
  and the package map's line for `quantifier/`.
- `docs/TECHNICAL-DEBT.md`: the row of `require()` sites names
  `VagueQuantifier`.
- Scaladoc: `SamplingParams`, `SampleSizeCalculator`, `ProportionEstimate`,
  `TypedSemantics.evaluate`, `VagueSemantics`, `VagueQuantifier`,
  `VagueQueryResult`, `Lexer`, `LexFailure`, the three text types and
  `Extract`.
- `CHANGELOG.md`, under 0.24.0, "Changed (breaking)": `EvaluationMode` and the
  removal of `SamplingParams.exact`; a sampled query evaluates at most one
  element more, by the exact sample-size formula; `evaluate` and
  `evaluateTyped` take
  `answerTuple`, `mode` and `hdrConfig` with no default; the interval's
  correction;
  `ProportionEstimate.mode`; `ProportionEstimate` stores no share and no
  margin; `VagueQueryResult` is built only by `fromEstimate`;
  `LexFailure.TokenTooLong` and the two limits;
  `Extract[Double]`'s wider acceptance; `VagueQueryResult.quantifier` is a
  `Quantifier` and `VagueQuantifier` is removed; `rangeElements`,
  `satisfyingElements`, the result of `satisfyingSet` and of `Sampler.sample`
  are a `Vector` in the domain's order. Under "Fixed": a verdict is judged
  against the threshold the query states, and `significantDifference` uses the
  critical value of its level. The entry on a trailing-tokens refusal states
  the size bound that now holds.

**What register must do.** `CHANGELOG.md` under 0.24.0 records the changes
register meets:

- `QueryServiceLive.scala` passes `mode = EvaluationMode.Exact` where it passes
  `samplingParams = SamplingParams.exact`;
- the four calls `VagueSemantics.evaluateTyped(parsed, folModel)` in
  `QueryServiceLiveSpec.scala`, `BinderIntegrationSpec.scala` and
  `RiskTreeKnowledgeBaseSpec.scala` pass `Map.empty`, `EvaluationMode.Exact`
  and `HDRConfig.default`, because the three parameters have no default;
- `QueryProblem.scala`'s match over `LexFailure` gains `TokenTooLong`, and
  `LexProblem` gains the case it maps to, holding the limit as
  `NestingProblem`'s cases do;
- ADR-035 §5 lists the new lexer refusal;
- `QueryResponseBuilder.scala` reports `sampleSize` from the result and not
  from the range's size;
- ADR-028 §1–§2 names the `evaluateTyped` parameter;
- `MitigationScopeResolver.scala` receives a `Vector[Value]` from
  `satisfyingSet`, and adds `.toSet` where it needs a set of node identifiers;
- `QueryResponseBuilderSpec.scala` builds `rangeElements` and
  `satisfyingElements` as a `Vector`. It builds its estimate as
  `ProportionEstimate(sampleSize, successes, confidenceInterval, mode)`, and
  its result with `VagueQueryResult.fromEstimate` and a quantifier from
  `Quantifier.mkAtLeast`, where it calls both constructors and writes
  `AtLeast(0.5)`;
- the four specs that compare `satisfyingElements.flatMap(…)` with a `Set`
  add `.toSet`;
- `PLAN-TARGETING-SET-EVALUATION.md` quotes `satisfyingSet` with a `Set`
  result, and ADR-028's appendix states the result types.

### 11.9 File inventory for §11

The gated files this continuation adds are proposed through
`.claude/protocol/pending`:
`core/src/main/scala/lexer/LexFailure.scala`,
`core/src/main/scala/vql/sampling/SamplingParams.scala`,
`core/src/main/scala/vql/sampling/ProportionEstimator.scala`,
`core/src/main/scala/vql/sampling/NormalApprox.scala`,
`core/src/main/scala/vql/result/VagueQueryResult.scala`,
`core/src/main/scala/vql/result/EvaluationOutput.scala`,
`core/src/main/scala/vql/sampling/Sampler.scala`,
`core/src/main/scala/vql/sampling/HDRSampler.scala`,
`core/src/main/scala/vql/semantics/VagueSemantics.scala` and
`core/src/main/scala/examples/VagueDemo.scala`. `Lexer.scala`,
`VagueQuantifier.scala`, `SampleSizeCalculator.scala`, `TypedSemantics.scala`
and `TokenText.scala` are already listed. `Extract.scala` is on the inventory
of `docs/archive/plans/DONE_PLAN-typed-variable-names.md`.

Outside the gated region: `README.md`, `CHANGELOG.md`,
`docs/VagueQuantifiers.md`, `docs/Architecture.md`, `docs/TECHNICAL-DEBT.md`,
`docs/TODOS.md`, `docs/ADR-003.md`, `docs/ADR-004.md`, `docs/ADR-006.md`, `docs/ADR-007.md`,
`docs/ADR-012.md`, `docs/ADR-015.md`, `docs/ADR-017.md`, `docs/ADR-022.md`,
`docs/ADR-025.md`, `docs/PLAN-predicate-satisfying-set.md`,
and `.claude/skills/vql-adr-constraints/SKILL.md`.

### 11.10 Phases of §11

1. **The corpus.** The records of §11.6 are written, and the coverage check of
   `vql-adr-constraints` prints nothing.
2. **The code.** §11.3, then §11.4, then §11.2, then §11.5, each with its tests. Then the
   documents of §11.8 and the commands of §11.7.
3. **Release.** As §10 states. The version stays 0.24.0.

---

## 12. Continuation: commas, answer variables and the names a refusal holds

This section closes T-015 of `docs/TODOS.md`. T-015 records that an argument
list is outside the nesting bound: `parseList` in
`core/src/main/scala/parser/Combinators.scala` uses one stack frame per
argument, and a list of 1 792 arguments overflows the stack of register's
native image.

Three limits are added. Each is a number chosen by the user, and each refusal
holds that number and no text of the caller.

| Limit | Value | Where it is checked | Refusal |
|---|---|---|---|
| Commas in one text | 42 | `NestingBound.check`, before parsing | `NestingFailure.TooManyCommas(42)` |
| Answer variables of one query | 4 | `ParsedQuery.mk` | `ValidationProblem.TooManyAnswerVariables(4)` |
| Names one validation refusal lists | 8 | `ParsedQuery.mk` | the two existing cases, reshaped |

`parseList` is not changed. A text within the comma limit holds an argument
list of at most 43 arguments, and 1 536 arguments were measured to parse on
the native image.

Five fixes landed beside the limits. Each answers a finding of the security
review of `b857d06..35d6cf1`, whose coverage entry is in
`docs/reviews/REVIEW-main.md`.

- `Term.mkConst` refuses text longer than `TokenText.MaxLength`. §11.3's limit
  makes a longer constant a name no query text can produce, which ADR-007 C8
  has the building functions refuse.
- `Term.mkNumeral` refuses a numeral longer than a word or a decimal. The
  finding: `mkNumeral` admitted a numeral that `QueryBinder` and
  `FragmentCheck` threw on.
- `SamplingParams` refuses an alpha so small that `1 − α/2` rounds to 1. The
  finding: such a value constructed, and `zScore` then threw.
- `SampleSizeCalculator.calculateSampleSize` returns the population size for
  an epsilon whose square underflows to 0. The finding: it returned 1 for
  ε = 1e-160.
- `VagueQueryParser` reads the answer-variable list in linear time. The
  finding: 40 000 answer variables took 7.5 s.

### 12.1 `PRT-D-7`, ruled 2026-12-05: at most 42 commas and 4 answer variables

The user ruled: "ok then 4 answer variables and 42 commas". The number 42 is
the comma count of register's largest targeting predicate, which T-015 states
as "42 nodes by identifier, which is 42 commas and 41 operators". It replaces
T-015's earlier figure of 1 022.

**The comma limit.** `core/src/main/scala/parser/NestingBound.scala`:

```scala
enum NestingFailure:
  /** Parentheses nest deeper than `limit`. */
  case ParenthesesTooDeep(limit: Int)

  /** More than `limit` operator tokens and quantified variables. Each can add one level to the parsed tree. */
  case TooManyOperators(limit: Int)

  /** More than `limit` commas. An argument list holds one argument more than its commas. */
  case TooManyCommas(limit: Int)

  def message: String = this match
    case ParenthesesTooDeep(limit) => s"Parentheses nest deeper than $limit"
    case TooManyOperators(limit)   => s"The formula holds more than $limit operators and quantified variables"
    case TooManyCommas(limit)      => s"The text holds more than $limit commas"

object NestingBound:
  val MaxCommas: Int = 42

  def check(tokens: List[Token]): Either[NestingFailure, Unit]   // signature unchanged

  private def step(
    token: Token,
    depth: Int,
    operators: Int,
    commas: Int,
    inVariableList: Boolean,
  ): (Int, Int, Int, Boolean)
```

- `step` gains the arm `case (Token.Comma, _) => (depth, operators, commas + 1, false)`.
- `check` tests the three counts in this order: depth, operators, commas.
- Every `Token.Comma` counts, wherever it stands. In a vague query that
  includes the comma between range and scope and the commas between answer
  variables. So a query whose range and scope hold 42 commas between them is
  refused, and one that holds 41 is accepted when it has no second answer
  variable.
- Both `Either` boundaries already call `check`, so `FOLParser.parse` returns
  `ParseError.Nesting(TooManyCommas(42), SourcePosition.Unknown)` and
  `VagueQueryParser.parse` returns `ParseRefusal.Nesting(TooManyCommas(42))`.
  Neither boundary is edited.
- **Family.** `TooManyCommas` joins `NestingFailure`, the foundation's enum of
  nesting refusals, in the file above. An existing member is
  `case TooManyOperators(limit: Int)`. No existing case states a comma or
  argument limit. `vql-code-quality-review` sketches this case under the name
  `TooManyArguments`. The pass counts commas, and 42 commas admit 43
  arguments, so the case is named for what is counted.
- **Primitives.** Each `Int` is a limit or a count, as in the existing cases.

**The answer-variable limit.**
`core/src/main/scala/vql/error/QueryError.scala`, in `ValidationProblem`:

```scala
/** More than `limit` answer variables. */
case TooManyAnswerVariables(limit: Int)
```

with `field` "answer_variables" and the message
`s"A query holds at most $limit answer variables"`.
`core/src/main/scala/vql/logic/ParsedQuery.scala`, in the companion:

```scala
/** The most answer variables a query holds. Chosen by this library's user ruling: a realistic query has none to three. */
val MaxAnswerVariables: Int = 4
```

- `ParsedQuery.mk` tests the count first, before the two range rules, and
  throws `QueryException(ValidationError(TooManyAnswerVariables(4), SourcePosition.Unknown))`.
  `VagueQueryParser.parse` converts it to a `Left`, as it converts the range
  rules.
- **A difference from the echo of 2026-12-05.** The echo placed the case in
  `ParseRefusal` and the test in `VagueQueryParser.parseVariableList`.
  `ParsedQuery.mk` is the function the parser and every caller of `mk` go
  through, so the test there covers both. The case-class constructor is public
  and runs no test, so a caller that writes `ParsedQuery(…)` is not covered. It also makes the
  `answerVariables` field of §12.2 hold at most four names in every refusal
  `mk` throws. `VagueQueryParser.scala` is then not edited.
- **An answer list that ends in a comma is refused (approved 2026-12-08).**
  `VagueQueryParser.parseVariableList` reads a name after every comma, so
  `(y,)` gives `ParseRefusal.AnswerVariableExpected`. The parser accepted it
  and read the list as `(y)`. `parseVariable` takes the refusal it throws,
  `refusal: Found => ParseRefusal`, and the list reuses it:

  ```scala
  private def parseVariable(tokens: List[Token], refusal: Found => ParseRefusal): (VariableText, List[Token])
  ```

  `VagueQueryParser.scala` is edited for this, and it is on the plan's
  inventory.
- **Family.** `TooManyAnswerVariables` joins `ValidationProblem`, the enum of
  what `ParsedQuery.mk` and the answer tuple are refused for. An existing
  member is `case MissingAnswerValue(variable: VariableText)`. No existing
  case states this limit.

### 12.2 `PRT-D-8`, ruled 2026-12-05: a validation refusal lists at most 8 names

The user ruled "Decision 1: option B". ADR-022 §1 states: "A refusal's size
does not grow with the input." Two cases of `ValidationProblem` hold every
free variable of the range. The operator limit of 256 admits a range of 257
one-argument atoms, so one refusal can hold 257 names of 64 characters each.

`core/src/main/scala/vql/error/QueryError.scala`:

```scala
enum ValidationProblem:
  /**
   * `rangeVariables` holds at most `ValidationProblem.NamesKept` of the range's free variables, in
   * name order, and `omitted` counts those cut.
   */
  case QuantifiedVariableNotInRange(variable: VariableText, rangeVariables: List[VariableText], omitted: Int)

  /**
   * `rangeVariables` holds at most `ValidationProblem.NamesKept` of the range's free variables
   * other than the quantified one, in name order, and `omitted` counts those cut.
   */
  case RangeVariablesNotAnswered(rangeVariables: List[VariableText], omitted: Int, answerVariables: List[VariableText])

object ValidationProblem:
  /** The names a validation refusal lists. Chosen by this library: as many as a trailing-tokens refusal shows tokens. */
  val NamesKept: Int = 8

  /**
   * `names` in name order, cut to [[NamesKept]], with the count of the names cut.
   * {{{
   * keepNames(Set("c", "a", "b").map(VariableText.of)) == (List("a", "b", "c").map(VariableText.of), 0)
   * }}}
   */
  def keepNames(names: Set[VariableText]): (List[VariableText], Int)
```

- The message of `RangeVariablesNotAnswered` reads
  `Range variables a,b and 3 more must be subset of answer variables y`. With
  nothing cut it is the sentence it is today.
- The message of `QuantifiedVariableNotInRange` is unchanged.
- `ParsedQuery.mk` builds both cases through `keepNames`.

**The shared cut.** The family search found one existing function with the
same rule: `ParseError.keepTrailing` cuts a list of token kinds to a fixed
length and counts the rest, and `ParseError.trailingLabels` appends
"and n more". Both are generalised in place, in
`core/src/main/scala/parser/ParseError.scala`, and `keepNames` calls them:

```scala
/**
 * The first `kept` of `items`, with the count of the items cut.
 * {{{
 * keepFirst(List(1, 2, 3), 2) == (List(1, 2), 1)
 * }}}
 */
def keepFirst[A](items: List[A], kept: Int): (List[A], Int)

/** `shown`, then ` and <omitted> more` when `omitted` is above zero. */
def andMore(shown: String, omitted: Int): String

def keepTrailing(rest: List[TokenKind]): (List[TokenKind], Int)                       // unchanged; calls keepFirst
def trailingLabels(first: TokenKind, rest: List[TokenKind], omitted: Int): String     // unchanged; calls andMore
```

- **Family.** The two reshaped cases stay in `ValidationProblem`. `keepFirst`
  and `andMore` join `object ParseError`, beside `keepTrailing`. `vql.error`
  already imports `parser.ParseError`, in `ParseRefusal.scala`.
- **Primitives.** `shown` is a sentence fragment this library composes from
  bounded texts, so no opaque type applies. `kept` and `omitted` are counts.
- The number 8 equals the tokens a trailing-tokens refusal shows: the first
  and `TrailingKept`, which is 7, more.

### 12.3 ADR alignment for §12

| Record | Relevant | Verdict | Basis |
|---|---|---|---|
| ADR-001 | no | — | `ParsedQuery`'s fields and the binder are unchanged. |
| ADR-002 | yes | compliant | The check returns a value inside the two boundaries. `mk` throws behind `VagueQueryParser.parse`, whose `QueryException` arm converts it. No combinator returns an `Either`. |
| ADR-003 | no | — | No sampling code changes. |
| ADR-004 | yes | compliant | `NestingBound.scala` and `ParseError.scala` import nothing from `vql.*`. `vql.error` imports the foundation, as it does today. |
| ADR-006 | yes | compliant | Each new case joins a pure-data `enum` with a derived `message`. |
| ADR-007 | yes | compliant | `NestingBound.scala` and `ParseError.scala` are in the record's list of files that are not ports. `parseList` and every combinator are unchanged, so C1, C4 and C6 hold. |
| ADR-012 | yes | compliant | A text past a limit is a `Left` from a boundary. No `require` is added. |
| ADR-014 | no | — | No quantifiability check changes. |
| ADR-015 | no | — | No value boundary changes. |
| ADR-017 | yes | amended | §4 lists what `ParsedQuery.mk` enforces. It gains the answer-variable limit, stated as a rule on the query and not on the range. |
| ADR-018 | no | — | `FragmentCheck` reads a parsed tree. |
| ADR-020 | no | — | The binder is not edited. |
| ADR-022 | yes | amended | §1's paragraph on a refusal's size names the two validation cases and the number 8 beside the trailing-tokens cases. The new cases hold a limit and no caller text. |
| ADR-023 | yes | compliant | No error type moves, and `vql.error` gains no import of `vql.typed`. |
| ADR-024 | yes | amended | §3 states two counts, and the pass now keeps three. §4 lists the limits. The record gains the comma count and its limit. §5 already rules that the count is extended. |
| ADR-025 | no | — | No evaluation order changes. |
| ADR-026 | no | — | No literal kind changes. A quoted literal's alphabet holds no comma, so a literal adds none. |
| ADR-016 | — | Proposed | Not validated against. |

No verdict is a deviation.

**What this continuation writes into the corpus.**

- **ADR-024:** §3 is headed for three counts and gains the comma count: an
  argument list costs `parseList` one frame per argument, and a list holds one
  argument more than its commas. §4 gains
  `val MaxCommas: Int = 42 // smallest measured: 1 792 arguments, register's native image`
  and states that this limit is the user's figure for the largest realistic
  list, which lies under half the measurement. The implementation table's row
  for `parser/NestingBound.scala` reads "the three limits".
- **ADR-022:** §1's paragraph on size names
  `QuantifiedVariableNotInRange`, `RangeVariablesNotAnswered` and
  `ValidationProblem.NamesKept`.
- **ADR-017:** §4, under "Rule enforcement", states that `ParsedQuery.mk`
  also refuses more than `ParsedQuery.MaxAnswerVariables` answer variables.
- **`vql-code-quality-review`:** the worked example names the case
  `TooManyCommas`, and the line "Argument lists are not yet bounded" states
  the comma count as a rule a change must keep.
- **Layer 4.** The row "ADR-022 §2, §3 → register ADR-035 §5" applies:
  register's section on what a refusal carries gains the two reshaped cases
  and the two new ones. No new field holds caller text other than a
  `VariableText`.

### 12.4 Open decisions

None. `PRT-D-7`, `PRT-D-8` and `PRT-D-9` are ruled.

### 12.5 Verification

Tests to add or change:

- `NestingBoundSpec`: a token list with 42 commas is `Right(())`, and one with
  43 is `Left(TooManyCommas(42))`. A comma outside parentheses counts as one
  inside does. `TooManyCommas(42).message` is pinned.
- `FOLParserSpec`: `p(x,x,…)` with 43 arguments parses. With 44 arguments it
  gives `ParseError.Nesting(TooManyCommas(42), SourcePosition.Unknown)`.
- `VagueQueryParserSpec`: a query whose range, scope and answer list hold 43
  commas together gives `ParseRefusal.Nesting(TooManyCommas(42))` with
  `SourcePosition.Unknown`.
- `NestingBoundStackSpec`: a 43-argument atom parses on a 1 MiB thread.
- `ParsedQuerySpec`: `mk` with four answer variables returns the query. With
  five it throws `ValidationError(TooManyAnswerVariables(4), SourcePosition.Unknown)`.
- `VagueQueryParserSpec`: a query text with five answer variables gives the
  same `ValidationError` as a `Left`.
- `VagueQueryParserSpec`: an answer list that ends in a comma gives
  `ParseRefusal.AnswerVariableExpected`.
- `ParsedQuerySpec`: a range with nine free variables beside the quantified
  one, none answered, gives `RangeVariablesNotAnswered` with the first eight
  in name order, `omitted == 1` and a message that ends its list with
  "and 1 more". A range of ten atoms that omits the quantified variable gives
  `QuantifiedVariableNotInRange` with eight names and `omitted == 2`.
- The two existing assertions in `ParsedQuerySpec` that build these cases
  with a `Set` build them with the `List` in name order and `omitted` 0. They
  assert the same refusal. No other assertion changes.
- The spec that tests `keepTrailing`: `keepFirst(List(1, 2, 3), 2)` is
  `(List(1, 2), 1)`, and `andMore("a", 0)` is `"a"`.

No public entry is added, so no new end-to-end test through parse, bind and
evaluate is owed. The `VagueQueryParserSpec` cases run the text through the
public boundary.

Commands:

```bash
sbt "folEngineJVM/testOnly *NestingBoundStackSpec"   # expected: passes
sbt test                                             # expected: both platforms pass
```

### 12.6 Consumer-document impact

- `README.md`, `docs/VagueQuantifiers.md` and `docs/Architecture.md`: no
  passage states a comma count, an answer-variable count or the fields of the
  two validation cases, so none becomes stale.
- Scaladoc: `NestingFailure`, `NestingBound` and its `check`, `ParseError`'s
  companion, `ValidationProblem`, and `ParsedQuery.mk`, whose list of
  validations gains the answer-variable limit.
- `CHANGELOG.md`, under 0.24.0. "Added": `NestingFailure.TooManyCommas` and
  `NestingBound.MaxCommas`; `ValidationProblem.TooManyAnswerVariables` and
  `ParsedQuery.MaxAnswerVariables`; `ParseError.keepFirst` and `andMore`;
  `ValidationProblem.NamesKept` and `keepNames`. "Changed (breaking)": a text
  with more than 42 commas and a query with more than 4 answer variables are
  refused; `QuantifiedVariableNotInRange` and `RangeVariablesNotAnswered` hold
  a `List` of at most 8 names and an `omitted` count.
- `docs/TODOS.md`: T-015 is marked resolved, with the limit of 42 and the
  statement that `parseList` is unchanged.

**What register must do.** `CHANGELOG.md` under 0.24.0 records the changes
register meets:

- `QueryProblem.scala`'s match over `NestingFailure` gains `TooManyCommas`,
  and `NestingProblem` gains the case it maps to;
- `QueryProblem.scala`'s match over `ValidationProblem` gains
  `TooManyAnswerVariables`, and the two range cases read a `List` and an
  `omitted` count where they read a `Set`;
- `ParseProblemSpec.scala` and `QueryProblemFromQueryErrorSpec.scala` build
  the reshaped cases;
- ADR-035 §5 lists the two new refusals and the reshaped fields;
- T-015's ruling for register, the bound of 2 048 characters, is unchanged.

### 12.7 File inventory for §12

The gated files this continuation adds are proposed through
`.claude/protocol/pending`: `core/src/main/scala/parser/NestingBound.scala`
and `core/src/main/scala/vql/error/QueryError.scala`.
`core/src/main/scala/parser/ParseError.scala` and
`core/src/main/scala/vql/logic/ParsedQuery.scala` are already listed. The
specs lie under `core/src/test/` and `core/.jvm/src/test/`.

Outside the gated region: `CHANGELOG.md`, `docs/TODOS.md`, `docs/ADR-017.md`,
`docs/ADR-022.md`, `docs/ADR-024.md` and
`.claude/skills/vql-code-quality-review/SKILL.md`.

### 12.8 Phases of §12

1. **The corpus.** The records of §12.3 are written, and the coverage check of
   `vql-adr-constraints` prints nothing.
2. **The code.** §12.1, then §12.2, each with its tests. Then the documents of
   §12.6 and the commands of §12.5.
3. **Release.** As §10 states. The version stays 0.24.0.

### 12.9 `PRT-D-9`, ruled 2026-12-08: a free scope variable is the quantified variable or an answer variable

The user ruled "DECISION 1 PARSE TIME", option A of the security review of
the open changes, whose coverage entry is in `docs/reviews/REVIEW-main.md`.

**The defect.** The paper's Definition 1 writes the scope as φ(x, y): its free
variables are the quantified variable and the answer variables.
`ParsedQuery.mk` tests the range alone. `QueryBinder.bind` gives an unmet
variable the sort its position expects. So
`Q[>=]^{1/2} x (leaf(x), has_loss(z))` parses and binds, and
`TypedSemantics.evaluate` returns `UnboundVariableError(z, Set(x))`. Register's
ADR-035 §5 treats an evaluation error as a defect, so a mistyped name gives an
internal fault and a defect log line. When the answer tuple holds `z`, the
same text evaluates, so a tuple key that is not an answer variable acts as a
parameter.

**The rule.** `fvFOL(scope) \ {x} ⊆ answerVars`. `ParsedQuery.mk` tests it
after the two range rules, so a query that breaks a range rule keeps the
refusal it has today.

`core/src/main/scala/vql/error/QueryError.scala`, in `ValidationProblem`,
after `RangeVariablesNotAnswered`:

```scala
/**
 * `scopeVariables` holds at most [[ValidationProblem.NamesKept]] of the scope's free variables
 * that are neither the quantified variable nor an answer variable, in name order, and `omitted`
 * counts those cut.
 */
case ScopeVariablesNotAnswered(scopeVariables: List[VariableText], omitted: Int, answerVariables: List[VariableText])
```

- `field` is "answer_variables", as for `RangeVariablesNotAnswered`.
- `message` is
  `s"Scope variables $shown must be the quantified variable or answer variables ${answerVariables.map(_.value).mkString(",")}"`,
  where `shown` is `FoundationParseError.andMore(scopeVariables.map(_.value).mkString(","), omitted)`.
  For the example it reads
  `Scope variables z must be the quantified variable or answer variables `.
- **The list names the offending variables only.** `RangeVariablesNotAnswered`
  lists every free range variable other than `x`, answered or not. This case
  lists the variables the user must change. That choice is mine and
  reversible: listing every free scope variable other than `x` is the same
  case with a wider set.

`core/src/main/scala/vql/logic/ParsedQuery.scala`, in `mk`, after the rule
`y' ⊆ y`:

```scala
val strayScopeVariables = FOLUtil.fvFOL(phi).map(VariableText.of).toSet - x -- y
if strayScopeVariables.nonEmpty then
  val (kept, omitted) = ValidationProblem.keepNames(strayScopeVariables)
  throw QueryException(
    QueryError.ValidationError(
      ValidationProblem.ScopeVariablesNotAnswered(kept, omitted, y),
      SourcePosition.Unknown,
    )
  )
```

- `mk`'s scaladoc list of validations gains the fourth rule.
- `VagueQueryParser.parse` already converts the `QueryException` to a `Left`,
  so it is not edited.
- The case-class constructor `ParsedQuery(…)` runs no test, as for the range
  rules, so `UnboundVariableError` stays reachable through it.
- `QueryBinder.bindSatisfyingFormula` keeps its own test,
  `TypeCheckError.UnexpectedFreeVar`, which governs a satisfying-set formula
  and not a query.
- **Family.** `ScopeVariablesNotAnswered` joins `ValidationProblem`, the enum
  of what `ParsedQuery.mk` and the answer tuple are refused for. An existing
  member is
  `case RangeVariablesNotAnswered(rangeVariables: List[VariableText], omitted: Int, answerVariables: List[VariableText])`.
  No existing case states a rule on the scope. `TypeCheckError.UnexpectedFreeVar(name)`
  states a free variable of a satisfying-set formula, is a binding error and
  holds one name, so it does not denote the same concept.
- **Primitives.** The names are `VariableText`. `omitted` is a count.

**ADR alignment.**

| Record | Relevant | Verdict | Basis |
|---|---|---|---|
| ADR-001 | yes | compliant | `ParsedQuery`'s fields are unchanged. A query that reaches the binder meets the rule. |
| ADR-002 | yes | compliant | `mk` throws behind `VagueQueryParser.parse`, whose `QueryException` arm converts it. |
| ADR-006 | yes | compliant | The case joins a pure-data `enum` with a derived `message`. |
| ADR-012 | yes | compliant | A query that breaks the rule is a `Left` from the boundary. No `require` is added. |
| ADR-017 | yes | amended | §4 lists the rules `ParsedQuery.mk` enforces. It gains the scope rule. |
| ADR-022 | yes | amended | The case holds at most 8 names through `keepNames`, as the two range cases do. §1 names it, and states what bounds `BindError.details` and `UnboundVariableError.boundVariables`. |
| ADR-023 | yes | compliant | `VariableText` is in `lexer`, which `vql.error` already imports. |
| ADR-003, 004, 007, 014, 015, 018, 020, 024, 025, 026 | no | — | No sampling, layering, port, quantifiability, value, fragment, binder, bound, order or literal change. |
| ADR-016 | — | Proposed | Not validated against. |

No verdict is a deviation. **What this writes into the corpus:** ADR-017 §4
gains a third rule, "Every free scope variable other than `x` must be an
answer variable: `fvFOL(scope) \ {x} ⊆ answerVars`", and the enforcement
paragraph names `ParsedQuery.mk` for it. ADR-022 §1's list of validation
cases that hold at most `NamesKept` names gains `ScopeVariablesNotAnswered`.
**Layer 4:** register's ADR-035 §5 lists the new refusal.

**Verification.**

- `ParsedQuerySpec`: `mk` with scope `has_loss(z)`, range `leaf(x)` and no
  answer variable throws `ValidationError(ScopeVariablesNotAnswered(List(z), 0, Nil), SourcePosition.Unknown)`.
  With `z` as an answer variable, `mk` returns the query. A scope
  `exists z. has_loss(z)` is accepted, because `z` is bound. Nine stray names
  give eight in name order, `omitted == 1`, and a message ending
  "and 1 more".
- `VagueQueryParserSpec`: `Q[>=]^{1/2} x (leaf(x), has_loss(z))` gives the
  same refusal as a `Left`. This is the end-to-end case through the public
  boundary.
- A test that builds a query through `mk` or the parser whose scope names a
  variable supplied only by the answer tuple is the behaviour this rule
  refuses. Each such test is listed in the completion report, and its query
  gains the variable as an answer variable.

```bash
sbt test   # expected: both platforms pass
```

**Consumer documents.** `docs/VagueQuantifiers.md`, "Variable Scoping Rules",
gains the scope rule. `CHANGELOG.md` under 0.24.0: "Added"
`ValidationProblem.ScopeVariablesNotAnswered`. "Changed (breaking)": a query
whose scope has a free variable that is neither the quantified variable nor an
answer variable is refused by `VagueQueryParser.parse`. It was accepted and
failed at evaluation with `UnboundVariableError`. `README.md` and
`docs/Architecture.md` state no validation rule, so neither becomes stale.

**Files.** `core/src/main/scala/vql/error/QueryError.scala` and
`core/src/main/scala/vql/logic/ParsedQuery.scala` are on the inventory.
Outside the gated region: `CHANGELOG.md`, `docs/VagueQuantifiers.md`,
`docs/ADR-017.md` and `docs/ADR-022.md`.

### 12.10 The estimate holds the size of its population (ruled 2026-12-08)

The complex review of `b382677` and `fc8e280` found that
`VagueQueryResult.fromEstimate(quantifier, estimate, domainSize)` checks
nothing between `domainSize` and the estimate. The user ruled on the two
interval paths below: "in either case it is to be corrected. this makes it not
a decision but a straightforward".

**The defect.** An interval under `Sampled` is computed from the share, the
sample size n, the population size N and alpha. The estimate stores the
interval and drops N. Two things follow.

- A result can be built with a `domainSize` its estimate contradicts.
  `fromEstimate(q, ProportionEstimate(4, 2, (0.5, 0.5), Exact), 2)` builds, and
  its `summary` prints "sampled 4 of 2".
- `ProportionEstimator` computes the interval in two ways.
  `estimateFromCount`, which the typed pipeline calls, uses
  `SampleSizeCalculator.confidenceInterval(proportion, sampleSize, populationSize, params)`.
  `estimate`, which `estimateWithSampling`, `adaptiveEstimate` and
  `batchEstimate` call, uses the form without N, although each of the three
  holds `population.size` and draws without repeats. For 25 of 50 elements
  drawn from 100 at alpha 0.05, the first gives (0.4034, 0.5966) and the second
  (0.3664, 0.6336). `calculateSampleSize(100, SamplingParams(0.1, 0.05))` is
  50, chosen so that the margin is at most 0.1. The first interval's margin is
  0.0966 and the second's is 0.1336, so `estimateWithSampling` returns an
  estimate that misses the error bound its own sample size was computed for.

**The shapes.** `core/src/main/scala/vql/sampling/ProportionEstimator.scala`:

```scala
/**
 * @param populationSize
 *   Number of elements the sample was drawn from (N)
 */
final case class ProportionEstimate private[sampling] (
  sampleSize: Int,
  successes: Int,
  populationSize: Int,
  confidenceInterval: (Double, Double),
  mode: EvaluationMode)

object ProportionEstimate:
  /** The estimate over no elements: every count is 0. */
  def empty(mode: EvaluationMode): ProportionEstimate           // signature unchanged

object ProportionEstimator:
  /** The estimate of `predicate` on `sample`, drawn without repeats from `populationSize` elements. */
  def estimate[A](
    sample: IndexedSeq[A],
    predicate: A => Boolean,
    populationSize: Int,
    params: SamplingParams,
  ): ProportionEstimate

  def estimateFromCount(successes: Int, sampleSize: Int, populationSize: Int, mode: EvaluationMode): ProportionEstimate   // unchanged
```

- **The interval is built only by `estimateFromCount` (ruled 2026-12-08:
  "apply the same principle then").** With N stored, the interval follows from
  the other four fields, as the share follows from the counts. The
  constructor is `private[sampling]` and the class is `final`, so a caller
  outside the package builds an estimate with `estimateFromCount` or
  `empty`, and the interval is always the one those counts give. The interval
  stays a stored field, as `VagueQueryResult.satisfied` does, because it is
  computed by an operation of `SampleSizeCalculator` and ADR-004 §1 allows a
  data type "No methods on data types beyond structural accessors". The
  `require` that the share lies in the interval stays, for code inside the
  package.
- The constructor requires `sampleSize <= populationSize`, and
  `sampleSize == populationSize` under `Exact`, with the messages
  `estimateFromCount` has today. `estimateFromCount` drops its own two
  `require`s, which the constructor now states.
- `estimate` is
  `estimateFromCount(sample.count(predicate), sample.size, populationSize, EvaluationMode.Sampled(params))`.
  `estimateWithSampling`, `adaptiveEstimate` and `batchEstimate` pass
  `population.size`. So every interval of the package is computed by
  `estimateFromCount`.
- `estimateFromCount` with no element evaluated returns the whole interval
  `(0, 1)` and keeps `populationSize`. `empty(mode)` is that estimate for a
  population of 0.
- `SampleSizeCalculator.confidenceInterval(proportion, sampleSize, params)` and
  `marginOfError` stay. They answer for a sample whose population size is not
  known, and no estimate is built from them.

`core/src/main/scala/vql/result/VagueQueryResult.scala`:

```scala
final case class VagueQueryResult private (
  satisfied: Boolean,
  quantifier: Quantifier,
  estimate: ProportionEstimate):

  /** Number of elements in the query's range. */
  def domainSize: Int = estimate.populationSize

object VagueQueryResult:
  def fromEstimate(quantifier: Quantifier, estimate: ProportionEstimate): VagueQueryResult
```

- `TypedSemantics.evaluateOverRange` calls `fromEstimate(quantifier, estimate)`
  at both sites. `result.domainSize`, `isExact` and `summary` return what they
  returned.
- **Family.** `populationSize` joins the fields of `ProportionEstimate`, beside
  `sampleSize: Int`. No field of the class or of `VagueQueryResult` holds N
  once `domainSize` is a reader. `domainSize` joins the result's readers,
  beside `def sampleSize: Int = estimate.sampleSize`.
- **Primitives.** Each `Int` is a count, as in the existing fields.

**Behaviour a caller notices.** The interval of `estimateWithSampling`,
`adaptiveEstimate` and `batchEstimate` is the interval without repeats, which
is narrower. A sample that is the whole population gives `(p, p)`.
`adaptiveEstimate` then meets its error bound at the first sample size in most
cases; T-019 of `docs/TODOS.md` stays open. No code in `core/src/main` or in
register calls the three functions.

**ADR alignment.**

| Record | Relevant | Verdict | Basis |
|---|---|---|---|
| ADR-003 | yes | compliant | §4 states `estimateFromCount`'s signature, which is unchanged, and that the pipeline's interval carries the finite population correction. Every interval now does. |
| ADR-004 | yes | compliant | `domainSize` is a structural accessor of a data type. No import is added. |
| ADR-006 | yes | compliant | §3 has a derivable value computed. `domainSize` is read from the estimate. |
| ADR-012 | yes | compliant | The two rules are `require`s for what an estimate is (§1). |
| ADR-017 | yes | compliant | §3 has `domainSize` hold the size of the range's satisfying set. It still does. |
| ADR-001, 002, 007, 014, 015, 018, 020, 022, 023, 024, 025, 026 | no | — | No binder, boundary, port, quantifiability, value, fragment, refusal, layering, bound, order or literal change. |
| ADR-016 | — | Proposed | Not validated against. |

No verdict is a deviation, and no record is edited.

**Verification.**

- `VagueQueryResultSpec`, which is outside the package:
  `ProportionEstimate(10, 1, 10, (0.9, 0.9), EvaluationMode.Exact)` and a
  `copy` of an estimate with another interval do not compile.
- `SamplingSpec`: the hand-built estimates of the `significantDifference`
  tests are built with `estimateFromCount` from the same counts.
- `SamplingSpec`: `ProportionEstimate(4, 2, 2, (0.5, 0.5), Exact)` and
  `ProportionEstimate(4, 2, 2, (0.2, 0.8), Sampled(params))` throw.
  `estimateWithSampling` over 100 elements at `SamplingParams(0.1, 0.05)`
  returns the estimate `estimateFromCount` returns for the same counts, and
  its margin is at most 0.1. `estimate` on a sample that is the whole
  population gives `(p, p)`.
- `VagueQueryResultSpec`: `fromEstimate(q, estimate)` reads `domainSize` from
  the estimate.
- Existing calls gain the population size: the hand-built estimates of
  `SamplingSpec`, its calls of `estimate`, and the calls of `fromEstimate` in
  `VagueQueryResultSpec` and `CompoundRangeSpec`. A test that passes its whole
  population to `estimate` as the sample and asserts an interval around the
  share names a larger population. Each is listed in the completion report.
  No assertion is removed or weakened.
- The pipeline's end-to-end tests in `VagueSemanticsTypedSpec` run unchanged.

```bash
sbt test   # expected: both platforms pass
```

**Consumer documents.** `CHANGELOG.md` under 0.24.0: `ProportionEstimate`
holds `populationSize`; `fromEstimate` takes two arguments; `estimate` takes
`populationSize`; the three sampling entries return the interval without
repeats. `docs/VagueQuantifiers.md`, "Check quantifier", names
`fromEstimate(quantifier, estimate)`. `docs/Architecture.md` names
`fromEstimate` without its arguments, and `README.md` does not name it.

**Files.** `core/src/main/scala/vql/sampling/ProportionEstimator.scala`,
`core/src/main/scala/vql/result/VagueQueryResult.scala` and
`core/src/main/scala/vql/typed/TypedSemantics.scala` are on the inventory.
Outside the gated region: `CHANGELOG.md` and `docs/VagueQuantifiers.md`.
