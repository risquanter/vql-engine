# Implementation Plan: Refusal Positions

**Status:** DRAFT, design level, 2026-12-09. It replaces the analysis stub of
2026-11-11. Five decisions are open (§3), and no code is authorized until the
user rules them and approves this document.
**Plan code:** `RP`, the initials of the filename slug `refusal-positions`.
Decisions are `RP-D-<n>`.
**Version this was read at:** 0.24.0, which is not released.
**Target version:** the next minor version after the last released one. A
pre-1.0 change that alters a public signature or a sentence a consumer reads
bumps the minor version under early-semver. If 0.24.0 is still unreleased when
this plan lands, it ships in 0.24.0. Otherwise it ships as 0.25.0.
**Origin:** register, the downstream consumer, in the repository `register`:
`docs/dev/plans/PLAN-UES-UNIFIED-ERROR-SHAPE.md`, decision `UES-D-20`. Register
does not wait on this plan. Its `QueryPosition.fromSource` already maps every
`SourcePosition` the engine reports.
**Companion plan:** [DONE_PLAN-typed-refusals.md](archive/plans/DONE_PLAN-typed-refusals.md),
which introduced the position field this plan fills.

---

## 1. What this plan does

A position is the offset in the query text that a refusal points at, counted
in UTF-16 code units from zero (`parser.SourcePosition.At`). Today only a lexer
refusal reports one. Every other refusal reports `SourcePosition.Unknown`.

This plan makes every refusal that the parser raises at a token report the
offset of that token. A refusal with no single place in the text keeps
`Unknown`, and the plan states why for each kind.

The user accepted this split on 2026-12-09, after a run of five queries against
0.24.0. Those queries and their present output are the first tests of §8.

| Query | Refusal today | With this plan |
|---|---|---|
| `Q[>=]^{3/4} x (monitored(x), critical(x)))` | `Parse error: Unexpected tokens after query: )` | position 41, the extra `)` |
| `Q[>=]^{3/4} x (monitored(x) critical(x))` | `Parse error: Expected ',' before scope formula, got 'critical'` | position 28, `critical` |
| `Q[>=]^{3/4} x (monitored(x, critical(x))` | `Parse error: Expected ',' before scope formula, got end of input` | position 40, the end of the input |
| `Q[>=]^{3/4} x (owns(x, y), critical(x))` | `Validation error in 'answer_variables': Range variables y must be subset of answer variables ` | unchanged, no position |
| `Q[>=]^{3/4} x (monitored(x), "a;b")` | `Parse error at position 31: Lexer error: …` | unchanged |

The third row shows the limit of the approach. The mistake is the missing `)`
at offset 26, and the parser notices only at the end of the input. A position
says where the parser stopped, which is where the user starts looking.

## 2. Which refusal gets which position

| Refusal | Position | Basis |
|---|---|---|
| `LexFailure`, at both boundaries | the refused character, as today | unchanged |
| `ParseRefusal.TrailingTokens`, `ParseError.Trailing` | the first leftover token | the boundary holds the leftover tokens |
| `ParseRefusal.QuantifierExpected` | the first token, or the end of the input when there is none | the site holds the tokens |
| `ParseRefusal.UnknownQuantifierOperator` | the operator token inside `Q[…]` | the site holds it |
| `ParseRefusal.IntegerExpected`, `IntegerOutOfRange` | the token where the integer was expected | the site holds it |
| `ParseRefusal.FractionOutOfRange` | the numerator token | the fraction starts there |
| `ParseRefusal.ToleranceOutOfRange` | the tolerance token | the site holds it |
| `ParseRefusal.VariableExpected`, `AnswerVariableExpected`, `SymbolExpected` | the token found, or the end of the input | the site holds the tokens |
| `ParseRefusal.Formula`, `ParseError.Syntax` | the token the ported parser stopped at, under `RP-D-1` | the throw site holds the tokens |
| `ParseRefusal.Nesting`, `ParseError.Nesting` | `Unknown` | ADR-024: "No single token is at fault" |
| `ValidationProblem`, all six cases | `Unknown` | the four rules of `ParsedQuery.mk` concern the query as a whole, and the two answer-tuple checks concern the caller's `Map` |
| `TypeCheckError` in `BindError` | none, the type has no position field | a parsed tree holds names and no locations, and a location field breaks ADR-007 C8. The refusal names the symbol |
| `EvaluationFailure` | none, the type has no position field | the dispatcher and the answer tuple are not query text |

**The end of the input is the input's length.** A refusal that found
`Found.EndOfInput` reports `At(s.length)`. A lexer refusal for an unterminated
literal already does so, with `remaining` 0.

**The reported failure is the last one thrown.** The ported parsers backtrack
by catching `ParseFailure`. The failure that reaches a boundary comes from the
last branch tried, which is usually the deepest. `RP-D-5` asks whether that is
enough.

## 3. Decisions for the user

None is ruled. Each states its options and a recommendation, which is mine.

### RP-D-1 — whether the ported parsers' throws carry where they stopped

**Goal.** `ParseRefusal.Formula` and `ParseError.Syntax` come from throws deep
inside the ported parsers: `FormulaParser`, `FOLAtomParser`, `TermParser` and
`Combinators.parseBracketed`. At each of the nine throw sites the parser holds
the remaining tokens, because each site already builds `Found.of(inp)` or
`Found.of(rest)` from them. The boundary can only position the refusal if the
throw carries those tokens.

ADR-007 binds these files at its strict level: "the error handling as it stands
(C2, C12 …) change only for a very good reason and with approval."

**Option A — each throw carries its remaining tokens.** `ParseFailure` and
`SyntaxError` gain a field `rest: List[Token]`. Every `throw` passes the list it
already reads, and every `try/catch` stays as written, so C2 holds. C12 changes
in what a throw holds, and ADR-007's review criterion records it.
- Example: `FOLParser.parse("forall x")` returns
  `Syntax(QuantifierBodyExpected(EndOfInput), At(8))`. Today it returns
  `Unknown`.
- Cost: a public constructor of two exception classes changes. No code outside
  the parsers builds them, except one test (`FormulaParserSpec.scala` line 33).

**Option B — formula refusals stay at `Unknown`.** The ported files are not
edited. Only the vague parser's own refusals and the trailing tokens gain
positions.
- Example: in `Q[>=]^{3/4} x (monitored(x) /\, critical(x))`, the formula
  parser refuses at `,`, and the user sees `Parse error: …` with no position.
  So do callers of `FOLParser.parse` through `FragmentCheck`, such as register's
  targeting formulas.
- Cost: inside a range or a scope, the most common place for a mistake reports
  no position.

**My recommendation: A.** The ported style exists to keep the combinator shape
(the user's ruling recorded in ADR-007's review criterion, "Typed throws"). A
field on the exception keeps throw as the mechanism and changes no signature of
a parser function. B leaves positions off the refusals users meet most.

### RP-D-2 — `FOLParser.parseWithLexer` with a caller's own lexer

**Goal.** `parseWithLexer(s, lexer: List[Char] => List[Token])` takes a lexer
that returns no offsets, so the boundary cannot position a token refusal for it.
`FOLParser.parse` passes `Lexer.lexWithDecimals`. No code in vql-engine or
register calls `parseWithLexer` except `FOLParser.parse` and four tests in
`FOLParserSpec.scala`.

**Option A — the signature stays, and its token refusals report `Unknown`.**
`parse` goes through the offsets lexer of §4. `parseWithLexer` passes positions
that are always `Unknown`, because ADR-022 §4 reports `At` only where the
offset is measured.
- Example: `parseWithLexer("P(x) extra", Lexer.lex)` returns
  `Trailing(…, Unknown)`, while `parse("P(x) extra")` returns `Trailing(…, At(5))`.

**Option B — the parameter takes an offsets lexer,
`List[Char] => List[(Token, Int)]`.** Every entry reports positions.
- Example: the call above becomes `parseWithLexer("P(x) extra",
  Lexer.lexWithOffsets)`, with `At(5)`.
- Cost: a breaking change to a published signature, for an entry nothing
  outside the library calls.

**My recommendation: A.** It changes no signature, and a caller who wants
positions calls `parse`.

### RP-D-3 — `VagueQueryParser.parseTokens`, which nothing calls

**Goal.** The vague parser's own refusals are thrown inside `parseTokens`, a
public method that takes tokens and throws `QueryException`. To position them,
the throw must carry the remaining tokens, and only `parse`, which holds the
offsets, can turn them into an offset. No code in vql-engine, its tests or
register calls `parseTokens` directly. It is the vague counterpart of
`FOLParser.parseTokens`, an entry for a caller who lexes the text itself.

**Option A — keep it, and keep its contract.** A private method does the work
and throws a private `Refused(refusal, rest)`. `parseTokens` calls it and turns
`Refused` into `QueryException` with `Unknown`, as today. `parse` calls it and
positions the refusal.
- What gains: a caller with its own token list keeps the entry the foundation
  also offers.
- Example: `parseTokens(Lexer.lexWithDecimals(explode("Q[>=]^{3/4} x")))`
  throws `QueryException(ParseError(SymbolExpected(LParen, …), Unknown))`, as
  today.

**Option B — remove it.** The parser's methods become private, and `parse` is
the only entry.
- Example: the call above no longer compiles.
- Cost: a breaking change for a method no consumer uses, and the vague parser
  stops mirroring `FOLParser.parseTokens`.

**Option C — it throws a public exception that carries the remaining tokens.**
A caller of `parseTokens` gets what `parse` uses, and computes positions with
`SourcePosition.ofRemainingTokens` of §4.
- Example: the call above throws `Refused(SymbolExpected(LParen, …), Nil)`.
- Cost: a new public type and a changed contract, for a method with no caller.

**My recommendation: A.** It changes no published contract, and it keeps the
entry for a use the foundation already supports.

### RP-D-4 — the sentence that lists no answer variables

**Goal.** The 2026-12-09 run printed `Range variables y must be subset of answer
variables ` with nothing after the last word, because the query lists no answer
variables. `ScopeVariablesNotAnswered.message` joins the same list the same way
(`vql/error/QueryError.scala`, `ValidationProblem.message`). The refusal is
correct, and only its sentence is incomplete. The defect is not about positions,
so where to fix it is a routing choice.

**Option A — fix it in this plan.** One helper in `ValidationProblem` writes the
answer list, and writes `none` for an empty one. Both messages call it.
- Example: `Range variables y must be subset of answer variables none`.
- Cost: a sentence a consumer may show changes. This plan already changes the
  `formatted` text of most parse refusals, so the release carries both changes.

**Option B — its own small change**, presented as a before and after outside
this plan.

**Option C — leave it.**

**My recommendation: A.** The fix is two call sites and one helper. It falls in
the same release that already changes refusal text, so register adapts to
refusal sentences once.

### RP-D-5 — the last failure thrown, or the furthest point reached

**Goal.** §2 reports the failure that reaches the boundary, which is the last
branch's. A parser can also report the furthest token any branch reached, which
is often closer to the mistake. The furthest point is the largest of the
offsets the branches reached. Keeping it means each failed branch has to pass
its offset on to the next.

**Option A — the last failure thrown.** Nothing in the combinators changes.
- Example: query 3 of §1 reports 40. In that query, no earlier branch got
  further.

**Option B — the furthest point.** A parser function either threads the largest
offset through its result, which changes C1's `(A, List[Token])` shape, or
writes it to shared state, which breaks C6's "No parser classes, no state, no
mutable fields".
- Example: the same query still reports 40. The two options differ only where a
  failed branch got further than the branch that was kept.

**My recommendation: A**, on two grounds. B breaks a strict characteristic of
ADR-007. In the five queries of the 2026-12-09 run, no failed branch got
further than the kept one. Whether any test in the suite would report a
different token under B is unverified. The check that settles it is to record,
for every refusing test input, the furthest token any branch reached, and
compare it with the position A reports.

## 4. Signatures

Option A of each decision is written out. Under another option, the signatures
it names change as its text states.

### 4.1 The lexer reports where each token starts — `lexer/Lexer.scala`

```scala
/** `lex`, with each token beside the offset of its first character in the input. */
def lexWithOffsets(inp: List[Char]): List[(Token, Int)]

/** Unchanged signature. The body is `lexWithOffsets(inp).map(_._1)`. */
def lex(inp: List[Char]): List[Token]

/** `lexWithDecimals`, with offsets. A joined decimal takes the offset of its first digit. */
def lexWithDecimalsAndOffsets(inp: List[Char]): List[(Token, Int)]

/** Unchanged signature. The body is `lexWithDecimalsAndOffsets(inp).map(_._1)`. */
def lexWithDecimals(inp: List[Char]): List[Token]

/** Changed from `List[Token] => List[Token]`. */
private def mergeDecimalTokens(tokens: List[(Token, Int)]): List[(Token, Int)]
```

The loop of `lex` moves into `lexWithOffsets`. A token's offset is the whole
input's length minus `afterSpace.length`, the characters left when the token
starts. The loop already computes `afterSpace.length`: it is the `remaining`
of a token that is too long. The OCaml source of `lex` moves with the
loop to `lexWithOffsets`, and `lex`'s comment names it (C11).

- **The `Int`:** an offset counted as `SourcePosition.At` counts it, which also
  holds a plain `Int`. No opaque type for an offset exists, and none is added,
  because the value never leaves the boundary except inside `At`.
- **The tuple:** the ported code pairs a value with its context as a tuple, as
  `ParseResult[A]` does. The pair is read in one place, the boundary.

### 4.2 Turning a count into a position — `parser/SourcePosition.scala`

```scala
object SourcePosition:
  /** The position of the character `remaining` characters before the end of the input. */
  def ofRemainingChars(inputLength: Int, remaining: Int): SourcePosition

  /**
   * The position of the token `remaining` tokens before the end of the token list, whose start
   * offsets are `offsets`. `remaining` 0 is the end of the input, at `inputLength`.
   * Requires `0 <= remaining <= offsets.size` (ADR-012 §1).
   */
  def ofRemainingTokens(offsets: IndexedSeq[Int], inputLength: Int, remaining: Int): SourcePosition
```

```scala
ofRemainingTokens(Vector(0, 2, 3), 5, 1)  // At(3)
ofRemainingTokens(Vector(0, 2, 3), 5, 0)  // At(5)
```

### 4.3 The ported parsers' throws — `parser/Combinators.scala` (`RP-D-1` A)

```scala
/** `rest` holds the tokens from the one the failure points at to the end of the input. */
class ParseFailure(val failure: SyntaxFailure, val rest: List[Token]) extends Exception(failure.message)
class SyntaxError(val failure: SyntaxFailure, val rest: List[Token]) extends Exception(failure.message)
```

The nine throw sites pass the list they already read:
- `Combinators.parseBracketed`: `rest`;
- `FOLAtomParser.parseInfixAtom`: `rest`, the tokens after the term;
- `FOLAtomParser.parseAtom`, both arms: `inp`;
- `FormulaParser.parseAtomicFormula`: `Nil`;
- `FormulaParser.parseQuant`, both arms: `inp`;
- `TermParser.parseAtomicTerm`, both arms: `inp`.

Each site holds the list reference and computes no length. A backtracking throw
therefore costs no more than today. `LexerError` keeps `remaining: Int`, because
it is thrown once and ends the lexing.

### 4.4 The vague parser's own refusals — `vql/parser/VagueQueryParser.scala` (`RP-D-3` A)

```scala
/** A refusal and the tokens from the one it points at to the end. Caught in this object only. */
private final class Refused(val refusal: ParseRefusal, val rest: List[Token]) extends Exception(refusal.message)

/** Unchanged signature and contract: a refusal is a `QueryException` with `SourcePosition.Unknown`. */
def parseTokens(tokens: List[Token]): (ParsedQuery, List[Token])
```

Each site of §2 throws `Refused` with the list whose head is the token it names:
- `parseQuantifier`: `tokens` for `QuantifierExpected`, `tokens.drop(2)` for
  `UnknownQuantifierOperator`, the numerator's list for `FractionOutOfRange`,
  and the tolerance token's list for `ToleranceOutOfRange`;
- `parseInteger`, `parseVariable` and `expect`: their `tokens`.

`ParsedQuery.mk` keeps throwing `QueryException(ValidationError(…, Unknown))`.

### 4.5 The two boundaries

`VagueQueryParser.parse` and `FOLParser.parse` lex with
`lexWithDecimalsAndOffsets`, split the pairs into the token list and an offset
`Vector`, and position each refusal:

```scala
case e: LexerError   => … SourcePosition.ofRemainingChars(s.length, e.remaining)
case e: ParseFailure => … SourcePosition.ofRemainingTokens(offsets, s.length, e.rest.length)
// a trailing refusal: ofRemainingTokens(offsets, s.length, remaining.length)
// a Refused (vague only): ofRemainingTokens(offsets, s.length, e.rest.length)
```

`NestingBound.check` and its `Unknown` are unchanged. `FOLParser.parseWithLexer`
keeps its signature and reports `Unknown` for every refusal except a lexer
refusal (`RP-D-2` A). `FOLParser.parse` and `parseWithLexer` share one private
body, which takes a function from the remaining tokens to a position.

### 4.6 The answer list in a sentence — `vql/error/QueryError.scala` (`RP-D-4` A)

```scala
object ValidationProblem:
  /** The answer variables joined by commas, or `none` when there are none. */
  private def answerList(answerVariables: List[VariableText]): String
```

`RangeVariablesNotAnswered.message` and `ScopeVariablesNotAnswered.message` call
it in place of `answerVariables.map(_.value).mkString(",")`.

## 5. Family search

Each member §4 adds, under the global skill `family-search`.

- **No action (generalise, resolved above):** `lexWithOffsets` does `lex`'s job
  with offsets. Writing it beside `lex` would hold two copies of one loop.
  §4.1 therefore moves the loop into `lexWithOffsets`, and `lex` maps the
  offsets away. The same holds for `lexWithDecimalsAndOffsets` and
  `lexWithDecimals`, with `mergeDecimalTokens` over pairs.
- **Action (replace):** `SourcePosition.ofRemainingChars` replaces the two
  inline `SourcePosition.At(s.length - e.remaining)` in
  `FOLParser.parseWithLexer` and `VagueQueryParser.parse`.
- **No action (keep):** `SourcePosition.ofRemainingTokens`. No member maps a
  token count to an offset.
- **No action (keep):** the `rest` field of `ParseFailure` and `SyntaxError`.
  The nearest member is `LexerError.remaining`, an `Int`. A count would cost a
  list walk at every backtracking throw, and a list reference costs nothing.
- **No action (keep):** `VagueQueryParser.Refused`. The nearest member is
  `QueryException(error)`, which holds a finished `QueryError` whose position
  is already decided. `Refused` holds what the boundary needs to decide it.
- **No action (keep):** `ValidationProblem.answerList`. No member writes a list
  of names with a word for the empty list. `ParseError.andMore` appends a count
  of cut items, and `answerList` calls nothing of it.
- **No action, a member not written:** `Found` gains no offset. `Found` is a
  value inside public refusals, and the offset belongs once per refusal, in the
  `SourcePosition` field each refusal already has.
- **Duplicate between existing sites:** the two messages of `RP-D-4` join the
  answer list the same way. `RP-D-4` A replaces both with `answerList`.

## 6. Algebraic structure

Each operation §4 adds or changes, under the global skill
`algebraic-structure` and `vql-algebraic-structure`.

- **No action (none):** `lexWithOffsets` is a function from text to tokens. Its
  law is pinned by a test: for every token `t` at offset `o`,
  `lex(inp.drop(o)).head == t`. A joined decimal is pinned through
  `lexWithDecimals`.
- **No action (holds, transformation):** `lex` is `map(_._1)` over
  `lexWithOffsets`, so it adds, drops and decides nothing. Tested with the
  inputs of `LexerSpec`, whose results stay as they are.
- **No action (none):** `ofRemainingChars` and `ofRemainingTokens` are lookups.
  The `require` on `remaining` in `ofRemainingTokens` guards a defect, under
  ADR-012 §1. An input type narrow enough to drop it would have to tie the count
  to the list, and no caller holds such a type.
- **No action (holds, sequencing):** each boundary reports the first refusal
  thrown and stops, as today. Tested with a query holding two mistakes, where
  only the first is reported, with its position.
- **The structure behind `RP-D-5`.** Reporting the furthest point is an
  aggregation: the largest offset over the branches, under `max`, a monoid
  whose neutral element is no offset. The parsers are written as sequencing
  with backtracking, which keeps the last failure. Recasting them means
  threading that value through every parser, which ADR-007 C1 and C6 forbid.
  That trade-off is why it is a decision and not an action.

## 7. ADR alignment

Every record in force, under the planning-phase review.

| Record | Verdict | Basis |
|---|---|---|
| ADR-001 | not relevant | binding and evaluation are unchanged |
| ADR-002 | relevant, compliant, amended | the two `Either` boundaries stay. §4's "no position tracking beyond the list itself" gains that the lexer also returns offsets, which only a boundary reads |
| ADR-003 | not relevant | no sampling |
| ADR-004 | relevant, compliant | `SourcePosition` and the offset lexer stay in the foundation. `vql.parser` imports them, as it imports `SourcePosition` today |
| ADR-006 | relevant, compliant | no new `enum`. `Refused` is a private exception class |
| ADR-007 | relevant, **deviation under `RP-D-1` A** | C12, strict level: the throws carry `rest`. C10 and C11, mapping level: `lex`'s loop moves to `lexWithOffsets` with its OCaml source. C1–C9 and C13 hold. The review criterion gains a recorded entry for both |
| ADR-012 | relevant, compliant | `ofRemainingTokens`'s `require` is a construction invariant. No new `Either` boundary |
| ADR-014 | not relevant | no quantifiability change |
| ADR-015 | not relevant | no value boundary |
| ADR-016 | Proposed, not validated | — |
| ADR-017 | relevant, compliant | `ParsedQuery.mk`'s rules keep `Unknown` |
| ADR-018 | not relevant | `FragmentCheck` reads trees. Callers that parse with `FOLParser.parse` receive positions with no change on their side |
| ADR-020 | not relevant | binder accumulation is unchanged |
| ADR-022 | relevant, amended | §4 "A lexer refusal is `At`. Every other site reports `Unknown`" becomes the table of §2. The Implementation table names the offset lexer and `SourcePosition`'s two functions. The rejected alternative "The trailing-tokens offset as an estimate" stays rejected: this plan measures |
| ADR-023 | not relevant | no error moves between packages |
| ADR-024 | relevant, compliant, amended | nesting refusals keep `Unknown`. The cross-ADR line "No single token is at fault, and tokens carry no offset" loses its second clause, which becomes false |
| ADR-025 | not relevant | evaluation is unchanged |
| ADR-026 | relevant, compliant | the decimal join keeps its rule, and a joined decimal takes its first digit's offset |

**Routing skill.** `.claude/skills/vql-adr-constraints/SKILL.md`, Layer 3 row
"ADR-024 × ADR-022", says "and tokens carry no offset". The clause is removed.
No record is added, so Layers 1, 2 and 4 are unchanged.

**Layer 4.** No row names `SourcePosition`. Register's `QueryPosition` states
that "This service computes no position itself", which stays true. A register
test that asserts `Unknown` for a parse refusal, or the text
`Parse error: …`, changes when register adopts the release. The release's
`CHANGELOG.md` states it. Nothing is written into register's task list.

## 8. Verification

Tests to add or change:
- `core/src/test/scala/lexer/LexerSpec.scala`: the offset law of §6 over the
  existing inputs, leading and inner whitespace, a quoted literal, and a joined
  decimal.
- `core/src/test/scala/parser/SourcePositionSpec.scala` (new): the two
  examples of §4.2, and `remaining` 0 and `offsets.size`.
- `core/src/test/scala/vql/parser/VagueQueryParserSpec.scala`: the three
  positions of §1, 41, 28 and 40. One test per row of §2's `ParseRefusal`
  cases. The helper `assertRefused`, which asserts `Unknown` for every refusal,
  takes the expected position (decision trigger 8: the assertion changes from
  `Unknown` to the measured offset for each case it covers).
- `core/src/test/scala/parser/FOLParserSpec.scala` and
  `FOLAtomParserSpec.scala`: `Trailing` and `Syntax` assertions take their
  offsets. `parseWithLexer` keeps `Unknown` (`RP-D-2` A).
- `core/src/test/scala/parser/FormulaParserSpec.scala` line 33 builds
  `ParseFailure` with `rest` (`RP-D-1` A).
- `core/src/test/scala/vql/semantics/VagueSemanticsTypedSpec.scala`: the
  end-to-end test. Its helper `refusalFor` runs a text through
  `VagueQueryParser.parse`, `VagueSemantics.bindTyped` and `evaluateTyped`.
  Query 2 of §1 returns `ParseError(SymbolExpected(Comma, …), At(28))`, and a
  query that parses, binds and evaluates is unchanged. Nesting refusals keep
  `Unknown`.
- `core/src/test/scala/vql/logic/ParsedQuerySpec.scala`: the empty-list sentence
  under `RP-D-4` A.

```bash
sbt test    # both platforms, the whole suite: every test passes
```

## 9. Consumer-document impact

- `docs/Architecture.md` line 163, "`Syntax`, `Trailing`, `Lex` and `Nesting`
  each carry a typed value and a `SourcePosition`", stays true.
- `README.md` and `docs/VagueQuantifiers.md` say nothing about positions.
- Scaladoc made stale, rewritten in the same pass: `FOLParser.parseWithLexer`
  ("`Left(ParseError.Lex)` on a lexer error, with the offset of the refused
  character"), `VagueQueryParser.parse`, `SourcePosition`, `Lexer.lex` and
  `Lexer.lexWithDecimals`, and `Combinators.ParseFailure` and `SyntaxError`.
- `CHANGELOG.md` gains the release's entry.

## Sync with `docs/PLAN-set-valued-argument-term.md`

That plan decides whether one argument of a query may name several elements of
a sort, as in `{a, b}`. If it is built, it adds refusals: a brace left open,
and under its `SVAT-D-5` an empty set or an element written twice. Each one
raised at a token reports that token's offset, under §2's rule. If this plan
lands first, that plan adds a row to §2's table for each refusal. If that plan
lands first, this plan's table gains those rows.

## File inventory

- `docs/PLAN-refusal-positions.md`
- `core/src/main/scala/lexer/Lexer.scala`
- `core/src/main/scala/parser/SourcePosition.scala`
- `core/src/main/scala/parser/FOLParser.scala`
- `core/src/main/scala/parser/Combinators.scala` (`RP-D-1` A)
- `core/src/main/scala/parser/FormulaParser.scala` (`RP-D-1` A)
- `core/src/main/scala/parser/FOLAtomParser.scala` (`RP-D-1` A)
- `core/src/main/scala/parser/TermParser.scala` (`RP-D-1` A)
- `core/src/main/scala/vql/parser/VagueQueryParser.scala`
- `core/src/main/scala/vql/error/QueryError.scala` (`RP-D-4` A)
- `core/src/test/scala/lexer/LexerSpec.scala`
- `core/src/test/scala/parser/SourcePositionSpec.scala` (new)
- `core/src/test/scala/parser/FOLParserSpec.scala`
- `core/src/test/scala/parser/FOLAtomParserSpec.scala`
- `core/src/test/scala/parser/FormulaParserSpec.scala` (`RP-D-1` A)
- `core/src/test/scala/vql/parser/VagueQueryParserSpec.scala`
- `core/src/test/scala/vql/semantics/VagueSemanticsTypedSpec.scala`
- `core/src/test/scala/vql/logic/ParsedQuerySpec.scala` (`RP-D-4` A)
- `docs/ADR-002.md`
- `docs/ADR-007.md`
- `docs/ADR-022.md`
- `docs/ADR-024.md`
- `.claude/skills/vql-adr-constraints/SKILL.md`
- `CHANGELOG.md`
