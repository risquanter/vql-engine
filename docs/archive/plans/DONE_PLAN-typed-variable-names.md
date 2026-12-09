# Implementation Plan: Typed Variable Names

**Status:** Approved 2026-11-30. No decision is open.
**Version this was read at:** 0.24.0. The signatures quoted in §1 are the
working tree's on 2026-11-30, which holds the last changes of
`docs/archive/plans/DONE_PLAN-printer-round-trip.md`.
**Target version:** 0.24.0, released together with
`docs/archive/plans/DONE_PLAN-printer-round-trip.md`, because 0.24.0 was not published. The
public signatures of §4 change type, and each is a change a consumer notices
(`CLAUDE.md`, "Versioning and release", MINOR).
**Plan code:** `TVN`, the initials of the filename slug `typed-variable-names`.
Decisions are `TVN-D-<n>`. This plan rules none.
**Origin:** a ruling of 2026-11-29, given while `docs/archive/plans/DONE_PLAN-printer-round-trip.md`
was being implemented. The question was where typing a variable's name is done.
The user chose "option B", a plan of its own. It ships in the same release,
0.24.0, as `docs/archive/plans/DONE_PLAN-printer-round-trip.md`. The ruling was given on this statement: "`Term.Var` keeps its
`String`, because ADR-007 preserves the ported core, so the binder converts the
name where it reads a `Term.Var`."
**Earlier position this plan replaces:** `docs/archive/plans/DONE_PLAN-typed-refusals.md`
left this change out of scope. Its section "The remaining `String` fields"
reads: "`ParsedQuery.variable`, `ParsedQuery.answerVars` and `BoundVar.name`
stay `String`. Each is checked when its value is built". Those checks are the
three `require`s §3.2 removes. The same section kept
`UnboundVariableError.boundVariables` a `Set[String]` because "The engine
places no constraint on those keys". §4.5 types the keys, so that reason no
longer holds. The two plans agree on the tree, which keeps `String`.
**Records this plan amends:** ADR-001, ADR-007, ADR-014 and ADR-017 (§6.2).
ADR is short for architecture decision record, a document in `docs/` that
states a design constraint. This plan creates no record.

---

## 0. Executive summary

**What is wrong today.** A variable's name is a `String` from the moment
`VagueQueryParser` reads it until evaluation returns. The engine already has a
type for that text, `lexer.VariableText`. It is used only where an error is
built, so each holder of a name checks the text by hand or converts it late:

- `ParsedQuery`, `BoundVar` and `QueryBinder.bindSatisfyingFormula` each carry
  their own `require(VariableText.admits(…))`.
- `QueryBinder` calls `VariableText.of(name)` at seven places where it builds
  an error, and `TypedSemantics` at four.
- `QueryError.UnboundVariableError.boundVariables` is a `Set[String]`. Its
  scaladoc says it holds "any text the caller chose", because the keys of the
  caller's answer tuple are unchecked strings.

**What changes.** The name is a `VariableText` in every holder above the
parsed tree:

- `ParsedQuery.variable` and `ParsedQuery.answerVars`;
- `BoundVar.name`;
- the binder's map from variable to sort, and the evaluator's map from
  variable to value;
- the `answerTuple` parameter of `VagueSemantics.evaluateTyped` and
  `TypedSemantics.evaluate`;
- the `variable` parameter of `VagueSemantics.satisfyingSet` and
  `QueryBinder.bindSatisfyingFormula`;
- `QueryError.UnboundVariableError.boundVariables`.

The three hand-written `require`s go, because the type now makes the check.
The eleven late conversions go, because the value is already typed where an
error is built.

**What does not change.** The parsed tree keeps `String` names:
`Term.Var.name`, `Formula.Forall.x`, `Formula.Exists.x` and the parsers'
`vs: List[String]`. ADR-007 preserves them (§2). The binder converts a name at
the three places where it reads one from the tree.

**One example.** Today a consumer writes:

```scala
VagueSemantics.satisfyingSet(phi, "x", folModel)
VagueSemantics.evaluateTyped(query, folModel, answerTuple = Map("y" -> value))
```

After this plan it writes:

```scala
VagueSemantics.satisfyingSet(phi, VariableText.of("x"), folModel)
VagueSemantics.evaluateTyped(query, folModel, answerTuple = Map(VariableText.of("y") -> value))
```

A name no query text can produce, such as `"risk-id"`, throws
`IllegalArgumentException` in `VariableText.of`, where the consumer builds it.
Today the same name throws later, inside `bindSatisfyingFormula`, and is
accepted without a check as an answer-tuple key.

---

## 1. What exists today

**The type.** `core/src/main/scala/lexer/TokenText.scala`:

```scala
/** The name of a variable: the text of a `Token.Word`. */
enum VariableText:
  case Word(text: WordText)
  case Decimal(text: DecimalText)

  def value: String = this match
    case Word(text)    => text.value
    case Decimal(text) => text.value

object VariableText:
  def admits(name: String): Boolean =
    StringUtil.isDecimalLiteral(name) || (name.nonEmpty && name.forall(StringUtil.alphanumeric))

  /** Throws `IllegalArgumentException` unless `admits(name)`. */
  def of(name: String): VariableText = …
```

It admits a digit word and a decimal as well as an identifier, because
`FOLParser` reads any word after `forall` or `exists` as a variable.
`Term.mkVar`, `Formula.mkForall` and `Formula.mkExists` each refuse a name
unless `VariableText.admits(name)`, and the case constructors are
`private[logic]`. So `VariableText.of` succeeds on every name a tree holds.

**The parsed query.** `core/src/main/scala/vql/logic/ParsedQuery.scala`:

```scala
case class ParsedQuery(
  quantifier: Quantifier,
  variable: String,
  range: Formula[FOL],
  scope: Formula[FOL],
  answerVars: List[String] = Nil):

  require(
    (variable :: answerVars).forall(VariableText.admits),
    "A query's variable names must be words or decimals",
  )

  def rangeVars: Set[String] = FOLUtil.fvFOL(range).toSet
  def scopeVars: Set[String] = FOLUtil.varFOL(scope).toSet
```

`ParsedQuery.mk` takes `x: String` and `y: List[String]`, and wraps each name
in `VariableText.of` when it builds a `ValidationProblem`.

**The typed intermediate language.** `core/src/main/scala/vql/typed/BoundQuery.scala`:

```scala
case class BoundVar(name: String, sort: TypeId):
  require(VariableText.admits(name), "A variable name must be a word or a decimal")
```

**The binder.** `core/src/main/scala/vql/typed/QueryBinder.scala`:

```scala
private type Env = Map[String, TypeId]

def bindSatisfyingFormula(
  formula: Formula[FOL],
  variable: String,
  catalog: TypeCatalog,
): Either[List[TypeCheckError], (BoundFormula, BoundVar)] =
  require(VariableText.admits(variable), "A variable name must be a word or a decimal")
  …
```

**The evaluator.** `core/src/main/scala/vql/typed/TypedSemantics.scala`:

```scala
private type Env = Map[String, Value]

def evaluate(
  query: BoundQuery,
  model: RuntimeModel,
  answerTuple: Map[String, Value] = Map.empty,
  …
```

**The facade.** `core/src/main/scala/vql/semantics/VagueSemantics.scala` takes
`answerTuple: Map[String, Value] = Map.empty` in `evaluateTyped` and
`variable: String` in `satisfyingSet`.

**The error.** `core/src/main/scala/vql/error/QueryError.scala`:

```scala
/**
 * Unbound variable in valuation. `boundVariables` holds the names bound at that point, which
 * include the keys of the caller's answer tuple, so they are any text the caller chose.
 */
case class UnboundVariableError(
  variableName: VariableText,
  boundVariables: Set[String])
```

---

## 2. Where the typed name starts and stops

A name is typed where the vague layer first holds it, and it stays typed from
there on. There are three such places.

1. **`VagueQueryParser`** reads the quantified variable and the answer
   variables from `Token.Word`s. It builds a `VariableText` in the arm that has
   matched the word.
2. **`QueryBinder`** reads a name from the tree at three arms:
   `Formula.Forall(x, p)`, `Formula.Exists(x, p)` and `Term.Var(name)`. Each
   arm converts with `VariableText.of`.
3. **A consumer** builds the keys of an answer tuple and the variable of a
   satisfying-set call with `VariableText.of`.

The parsed tree is below that line and keeps `String`. Two characteristics of
ADR-007 say so. C7 is in the strict set and reads: "Bound variables are tracked
by passing a `vs: List[String]` parameter through the call chain." C8 maps the
data types to Harrison's `type term = Var of string | Fn of string * term list`.
`ParsedQuery.rangeVars` and `ParsedQuery.scopeVars` read the tree through
`FOLUtil.fvFOL` and `FOLUtil.varFOL`, which return `List[String]`, and convert
the result.

---

## 3. Design

### 3.1 No type is added

Every changed signature takes `lexer.VariableText`, which exists. The family
search, by the command of `vql-code-quality-review`, "Family search":

```bash
grep -n "opaque type\|^enum" core/src/main/scala/lexer/TokenText.scala
```

returns `WordText`, `DecimalText`, `LiteralText`, `VariableText` and
`SymbolText`. `VariableText` is the bounded text type for "the name of a
variable". No other type denotes that concept. A narrower type for an
identifier that begins with a letter is not added: a satisfying-set variable
comes from an `FOLParser` formula, whose variables may be digit words, so the
holders need the whole of `VariableText`.

### 3.2 The three `require`s go, and none is kept as a second check

ADR-012 §1 puts an invariant "that define[s] what a value is" in the value's
own construction. `VariableText.of` holds that `require`. A `VariableText` in
hand has passed it, so a second check in `ParsedQuery`, `BoundVar` or
`bindSatisfyingFormula` could never fail.

### 3.3 The binder's error order is unchanged

`QueryBinder.mergeEnvs` sorts the variables before it reports conflicts, so
that the order is the same on both platforms (ADR-020 §4). It sorts strings
today. It will sort by `VariableText.value`, which is the same string, so the
order of `ConflictingTypes` errors does not move.

### 3.4 Refusals list their names in a fixed order

Five refusals list the names of a `Set` or a `Map` in its iteration order. A
Scala `Set` or `Map` of more than four elements is a hash collection, and its
iteration order is not the order the names were added in. That order follows
the element type's `hashCode`, so it moves when the element type changes, as a
variable's name does here from `String` to `VariableText`. Each refusal will
list the names sorted by `value`, so none depends on the collection's order
(ADR-025, Context).

- `UnboundVariableError.context("bound_variables")`. `boundVariables` becomes
  a `Set[VariableText]`.
- `ValidationProblem.RangeVariablesNotAnswered.message`. `rangeVariables` is a
  `Set[VariableText]` already. `answerVariables` is a `List` in the query's
  order and is not sorted.
- `QueryBinder.bindSatisfyingFormula`'s `UnexpectedFreeVar` errors, one per
  extra free variable.
- `DomainNotFoundError.context("available")` and `DomainNotFoundError.formatted`.
- `TypeCatalog.apply`'s errors. Within each kind of declaration the
  `UnknownType` errors come sorted by the declared name, and the
  `NameCollision` errors come last, sorted by symbol.

One example. A range with the free variables `e`, `d`, `c`, `b`, `a` and no
answer variables is refused. The sentence will read "Range variables a,b,c,d,e
must be subset of answer variables " on both platforms. Today the five names
appear in the hash set's order.

### 3.5 What a consumer sees

- The public signatures of §4 take a `VariableText`: `ParsedQuery` and its two
  `mk` functions, `rangeVars` and `scopeVars`, `BoundVar`,
  `QueryBinder.bindSatisfyingFormula`, `TypedSemantics.evaluate`,
  `UnboundVariableError`, `VagueSemantics.evaluateTyped` and
  `VagueSemantics.satisfyingSet`.
- An answer-tuple key that no query text can produce now throws in
  `VariableText.of`. Before, such a key was accepted and never matched.
- `ParsedQuery.toString` and `BoundVar.toString` print a name as `Word(x)`
  where they printed `x`.
- The five refusals of §3.4 list their names in alphabetical order.
- Nothing else in behaviour changes. Every other `Left` the binder and the
  evaluator return holds the same values, in the same order, as before.

---

## 4. Exact signatures

Every `String` that held a variable's name in these signatures becomes
`lexer.VariableText`. No raw primitive remains in a changed signature.

### 4.1 `core/src/main/scala/vql/logic/ParsedQuery.scala`

```scala
case class ParsedQuery(
  quantifier: Quantifier,
  variable: VariableText,
  range: Formula[FOL],
  scope: Formula[FOL],
  answerVars: List[VariableText] = Nil):

  def rangeVars: Set[VariableText] = FOLUtil.fvFOL(range).map(VariableText.of).toSet

  def scopeVars: Set[VariableText] = FOLUtil.varFOL(scope).map(VariableText.of).toSet

object ParsedQuery:

  def mk(
    q: Quantifier,
    x: VariableText,
    r: Formula[FOL],
    phi: Formula[FOL],
    y: List[VariableText],
  ): ParsedQuery

  def mk(
    q: Quantifier,
    x: VariableText,
    r: FOL,
    phi: Formula[FOL],
    y: List[VariableText] = Nil,
  ): ParsedQuery
```

The `require` and the `@throws IllegalArgumentException` line are removed.
`mk` builds its two `ValidationProblem`s from `x`, `y` and `query.rangeVars`
directly. `example1`, `example3Skeleton` and `simpleExample` write
`VariableText.of("x")` and `List(VariableText.of("y"))`.

### 4.2 `core/src/main/scala/vql/parser/VagueQueryParser.scala`

```scala
private def parseVariable(tokens: List[Token]): (VariableText, List[Token])

private def parseAnswerVars(tokens: List[Token]): (List[VariableText], List[Token])

private def parseVariableList(tokens: List[Token]): (List[VariableText], List[Token])
```

Each arm that matches `Token.Word(v) … if isIdentifier(v)` returns
`VariableText.of(v)`. The three results stay `(A, List[Token])` and the throws
stay as written (ADR-002 §1, §2). `parseTokens` is public and takes any tokens.
A hand-built `Token.Word` outside the lexer's alphabet throws
`IllegalArgumentException` there, as the `require` in `ParsedQuery` does today.

### 4.3 `core/src/main/scala/vql/typed/BoundQuery.scala`

```scala
/** A variable with its sort. */
case class BoundVar(name: VariableText, sort: TypeId)
```

### 4.4 `core/src/main/scala/vql/typed/QueryBinder.scala`

```scala
private type Env = Map[VariableText, TypeId]

def bindSatisfyingFormula(
  formula: Formula[FOL],
  variable: VariableText,
  catalog: TypeCatalog,
): Either[List[TypeCheckError], (BoundFormula, BoundVar)]

private def bindAnswerVars(names: List[VariableText], env: Env): Either[List[TypeCheckError], List[BoundVar]]

private def bindQuantified(
  name: VariableText,
  body: Formula[FOL],
  env: Env,
  catalog: TypeCatalog,
  mk: (BoundVar, BoundFormula) => BoundFormula,
): Either[List[TypeCheckError], (BoundFormula, Env)]
```

The three reads of the tree, which are the only `VariableText.of` calls left
in the file:

```scala
case Formula.Forall(x, p) => bindQuantified(VariableText.of(x), p, env, catalog, BoundFormula.Forall.apply)
case Formula.Exists(x, p) => bindQuantified(VariableText.of(x), p, env, catalog, BoundFormula.Exists.apply)

case Term.Var(name) =>
  val variable = VariableText.of(name)
  env.get(variable) match …
```

`mergeEnvs` sorts with `.sortBy(_.value)`. `bind`'s signature is unchanged.
The scaladoc of `bindSatisfyingFormula` loses its sentence on
`IllegalArgumentException`.

### 4.5 `core/src/main/scala/vql/typed/TypedSemantics.scala`

```scala
private type Env = Map[VariableText, Value]

def evaluate(
  query: BoundQuery,
  model: RuntimeModel,
  answerTuple: Map[VariableText, Value] = Map.empty,
  samplingParams: SamplingParams = SamplingParams.exact,
  hdrConfig: HDRConfig = HDRConfig.default,
): Either[QueryError, EvaluationOutput[Value]]

private def validateAnswerTuple(
  query: BoundQuery,
  answerTuple: Map[VariableText, Value],
): Either[QueryError, Env]
```

`satisfyingSet(formula: BoundFormula, variable: BoundVar, model: RuntimeModel)`
keeps its signature. No `VariableText.of` call remains in the file.

### 4.6 `core/src/main/scala/vql/error/QueryError.scala`

```scala
/**
 * Unbound variable in valuation. `boundVariables` holds the names bound at that point: the
 * query's variables and the keys of the caller's answer tuple.
 */
case class UnboundVariableError(
  variableName: VariableText,
  boundVariables: Set[VariableText])
  extends QueryError:
  def message = s"Unbound variable: '${variableName.value}'"

  override val context = Map(
    "variable"        -> variableName.value,
    "bound_variables" -> boundVariables.map(_.value).toList.sorted.mkString(", "),
  )
```

In `ValidationProblem.message`, one arm changes. No signature changes:

```scala
case RangeVariablesNotAnswered(rangeVariables, answerVariables) =>
  s"Range variables ${rangeVariables.map(_.value).toList.sorted.mkString(",")} must be subset of answer variables ${answerVariables.map(_.value).mkString(",")}"
```

### 4.7 `core/src/main/scala/vql/semantics/VagueSemantics.scala`

```scala
def evaluateTyped(
  query: ParsedQuery,
  folModel: FolModel,
  answerTuple: Map[VariableText, Value] = Map.empty,
  samplingParams: SamplingParams = SamplingParams.exact,
  hdrConfig: HDRConfig = HDRConfig.default,
): Either[QueryError, EvaluationOutput[Value]]

def satisfyingSet(
  formula: Formula[FOL],
  variable: VariableText,
  folModel: FolModel,
): Either[QueryError, Set[Value]]
```

The file gains `import lexer.VariableText`. `vql.semantics` is in the vague
layer and `lexer` is in the foundation, so the import runs in the direction
ADR-004 §2 allows.

### 4.8 `core/src/main/scala/examples/VagueDemo.scala`

```scala
VagueSemantics.satisfyingSet(formula, VariableText.of("x"), folModel) match
```

### 4.9 What the echo owes for these signatures

- **Structure.** Each changed operation is the one it was: the parsers are a
  sequencing of token readers, `bindFormula` a traversal with a threaded
  environment, `mergeEnvs` an aggregation, `evaluate` a traversal.
- **Reachability.** `vql.logic`, `vql.parser`, `vql.typed` and `vql.error`
  already import `lexer.VariableText`. `vql.semantics` and `examples` gain the
  import. The foundation imports nothing new.
- **Family.** §3.1.

---

## 5. Open decisions

There are none. Where the typing is done was ruled before this plan was
written (Origin). Every other choice in §3 and §4 follows from that ruling,
from ADR-007 or from ADR-012, and its basis is stated beside it.

---

## 6. ADR alignment

### 6.1 Verdicts

The activities, by Layer 1 of `vql-adr-constraints`: every edit to a source
file; changing `VagueQueryParser`; designing or changing a type; changing the
typed pipeline; changing evaluation; changing a failure; changing the public
API.

| Record | Relevant | Verdict | Basis |
|---|---|---|---|
| ADR-001 | yes | compliant, amended | `bind` stays the single compilation step and `BoundQuery` the only evaluated form. §3's sketch shows `BoundVar(name: String, …)`, which this plan makes stale. |
| ADR-002 | yes | compliant | The three private parsers still return `(A, List[Token])` and still throw. The `Either` boundary is untouched. |
| ADR-003 | no | compliant | No sampling entry, parameter or estimate changes. |
| ADR-004 | yes | compliant | `vql.semantics` imports `lexer`, vague layer to foundation. No foundation file is edited. |
| ADR-006 | yes | compliant | No sum type is added. Each new import is a named top-level import. |
| ADR-007 | yes | compliant, amended | No file in its scope tables is edited. `Term.Var`, `Formula.Forall`, `Formula.Exists` and `vs: List[String]` keep `String` (C7, C8). C7 gains the sentence of §6.2. |
| ADR-012 | yes | compliant | The name's invariant is the `require` in `VariableText.of`. The three copies of it are removed (§3.2). |
| ADR-014 | yes | compliant, amended | The three `TypeNotQuantifiable` checks are unchanged. §2's sketch writes `variable = "l"`. |
| ADR-015 | no | compliant | The literal branch and `Extract[A]` are untouched. |
| ADR-017 | yes | compliant, amended | §4's two rules are still stated over `fvFOL`. §6's failure chain keeps its order. The code smell's two calls write `"x"`. |
| ADR-018 | no | compliant | `FragmentCheck` walks the tree, which is unchanged, and `FragmentViolation` holds no variable name. |
| ADR-020 | yes | compliant | `both` and `bindBinary` are untouched. `mergeEnvs` still sorts its keys (§3.3). |
| ADR-022 | yes | compliant | §2's bounded text types now hold the name outside refusals too. No refusal is added and no text type is widened. |
| ADR-023 | yes | compliant | `vql.error` still imports only `vql.id` and the foundation. No `TypeCheckError` case is reshaped. |
| ADR-024 | yes | compliant | No grammar construct and no recursion is added. `NestingBound` is untouched. |
| ADR-025 | yes | compliant | The truth-value logic and the declared-order walks are untouched. §3.4 removes five dependences on a collection's order. |
| ADR-026 | no | compliant | No literal path changes. |

ADR-016 is Proposed and is not validated against. ADR-019 and ADR-021 are
superseded. No deviation was found.

**Layer 3.** One new row, written in §6.2. The existing rows that name a
record above were checked: ADR-002 × ADR-007 × ADR-012 (no new catch of a
foundation throw), ADR-020 × ADR-014 × ADR-017 (no new accumulation site),
ADR-004 × ADR-023 (no `vql.typed` import in `vql.error`).

**Layer 4.**

- *ADR-022 §2, §3 and register's ADR-035 §5.* In the repository `register`,
  `docs/dev/decision-records/ADR-035-error-leakage-prevention.md` says of a
  defect's reason: "It never names `UnboundVariableError`'s bound variables,
  which hold caller text of any kind." After 0.24.0 they hold `VariableText`
  values. That sentence becomes wrong, and it is register's to amend.
- *ADR-001, ADR-015 and register's ADR-028 §1–§2, §4.* The row applies by
  subject, because `evaluateTyped`'s signature changes. No passage of ADR-028
  or its appendix names `answerTuple`, `BoundVar` or a variable's type, so no
  passage becomes wrong.

### 6.2 What the plan writes into the corpus

All of it is in scope for this plan.

- **ADR-001.**
  - Context, first bullet: "variable names are bare strings" becomes "variable
    names carry no sort".
  - §3's sketch: `case class BoundVar(name: VariableText, sort: TypeId)`.
  - §3 gains: "A variable's name is a `lexer.VariableText` in `ParsedQuery`
    and in every node of `BoundQuery`. The parsed tree holds it as a `String`
    (ADR-007 C7, C8), and `QueryBinder` converts it where it reads a
    `Formula.Forall`, a `Formula.Exists` or a `Term.Var`."
  - Cross-ADR section gains a paragraph naming ADR-007 with the same content.
- **ADR-007.** C7 gains: "The names stay `String` in the tree and in `vs`. The
  typed pipeline converts a name to `lexer.VariableText` where it reads the
  tree (ADR-001 §3)."
- **ADR-014.** §2's sketch: `variable   = VariableText.of("l"),`.
- **ADR-017.** The code smell "Passing raw text to `satisfyingSet`": both calls
  write `VariableText.of("x")`.
- **`.claude/skills/vql-adr-constraints/SKILL.md`.** A Layer 3 row:
  "ADR-001 × ADR-007 | The typed intermediate language holds a variable's name
  as a `VariableText`, which reads as a reason to type `Term.Var.name` and
  `vs` as well. C7 is strict and C8 maps `Var of string`, so the tree keeps
  `String`. The binder converts at its three reads of the tree. Converting
  again where an error is built restores the late conversions. *Stated in
  ADR-001 §3 and ADR-007 C7.*" The coverage check then prints nothing.

No record is added, so Layers 1 and 2 and `docs/Architecture.md`'s record
table do not change.

---

## 7. Verification

### 7.1 Tests

**Changed call sites.** Eight specs build a `ParsedQuery`, a `BoundVar`, an
answer tuple or a satisfying-set call with string names. Each name becomes
`VariableText.of(…)` and no assertion changes: `ParsedQuerySpec`,
`VagueQueryParserSpec`, `SatisfyingSetSpec`, `VagueSemanticsTypedSpec`,
`CompoundRangeSpec`, `KleeneEvaluationSpec`, `MapDispatcherSpec` and
`QueryBinderSpec`, all under `core/src/test/scala/vql/`.

**Two tests are reframed.** This is decision trigger 8 of `CLAUDE.md`, and
approval of this plan is the ruling on it. Each test pins a `require` that §3.2
removes. The refusal itself stays pinned by `TokenKindSpec`, which asserts
`intercept[IllegalArgumentException](VariableText.of(name))` for each
inadmissible name.

- `ParsedQuerySpec`, "a query with a variable or answer variable no query text
  can produce throws". It becomes "a query's variable names are not strings":

  ```scala
  assert(compileErrors(
    """_root_.vql.logic.ParsedQuery(_root_.vql.quantifier.Quantifier.aboutHalf, "x", _root_.logic.Formula.True, _root_.logic.Formula.True, Nil)"""
  ).nonEmpty)
  ```

- `QueryBinderSpec`, "a BoundVar or satisfying-set variable no query text can
  produce throws". It becomes "a BoundVar's name and a satisfying-set variable
  are not strings":

  ```scala
  assert(compileErrors("""_root_.vql.typed.BoundVar("x", _root_.vql.typed.TypeId("Asset"))""").nonEmpty)
  assert(compileErrors("""_root_.vql.typed.QueryBinder.bindSatisfyingFormula(f, "x", catalog)""").nonEmpty)
  ```

Each reframed test also asserts that the same expression with
`_root_.lexer.VariableText.of("x")` in place of `"x"` compiles, as the
neighbouring test does for `Formula.mkForall`. Without that, a compile error
from an unrelated cause would pass the test.

**Tests added.**

- `VagueQueryParserSpec`: `Q[~]^{1/2} x (capital(x, y), large(x))(y)` parses
  to `variable == VariableText.of("x")` and
  `answerVars == List(VariableText.of("y"))`.
- `ParsedQuerySpec`: `rangeVars` and `scopeVars` return `VariableText` values,
  with a variable bound by an inner quantifier present in `scopeVars` and
  absent from `rangeVars`.
- `ParsedQuerySpec`: `ParsedQuery.mk` with a range whose free variables are
  `x`, `e`, `d`, `c`, `b` and `a`, quantified variable `x` and no answer
  variables, throws a `QueryException` whose `error.message` is
  `"Range variables a,b,c,d,e must be subset of answer variables "`.
- `QueryBinderSpec`: a bound query's `variable.name` is `VariableText.of("x")`,
  and an inner `exists y` binds `BoundVar(VariableText.of("y"), _)`.
- `VagueSemanticsTypedSpec`, end to end through parse, bind and evaluate: a
  query with one answer variable, evaluated with
  `answerTuple = Map(VariableText.of("y") -> value)`, returns its output. The
  same query with an empty tuple returns `MissingAnswerValue(VariableText.of("y"))`.
- `VagueSemanticsTypedSpec`: a hand-built `BoundQuery` whose scope reads a
  variable that nothing binds, under the bound names `z` and `x`, returns
  `UnboundVariableError` with
  `boundVariables == Set(VariableText.of("z"), VariableText.of("x"))`, and its
  `context("bound_variables")` is `"x, z"`.
- `SatisfyingSetSpec`: `satisfyingSet(phi, VariableText.of("x"), folModel)`
  returns the set it returns today.

The existing accumulation test for `mergeEnvs`, which asserts the order of
several `ConflictingTypes` errors, is unchanged and pins §3.3.

### 7.2 Commands

```bash
grep -c "VariableText.of" core/src/main/scala/vql/typed/QueryBinder.scala     # expected: 3
grep -c "VariableText.of" core/src/main/scala/vql/typed/TypedSemantics.scala  # expected: 0
for f in docs/ADR-*.md; do grep -q "\`$(basename "$f")\`" .claude/skills/vql-adr-constraints/SKILL.md || echo "MISSING $f"; done   # expected: prints nothing
sbt test                                                                      # expected: both platforms pass
```

---

## 8. Consumer-document impact

- `docs/VagueQuantifiers.md`: the `satisfyingSet` sample writes
  `VariableText.of("x")`, and the row "(y)" of the paper-to-code table reads
  `answerVars: List[VariableText]`.
- `README.md`: no passage is stale. Its sentence on `satisfyingSet` names the
  parameters and no type, and its sample passes no answer tuple.
- `docs/Architecture.md`: no passage is stale. Its diagram writes
  `BoundVar (name, sort)` with no type.
- Scaladoc: `ParsedQuery` (§4.1), `BoundVar` (§4.3),
  `QueryBinder.bindSatisfyingFormula` (§4.4) and `UnboundVariableError` (§4.6).
- `CHANGELOG.md`, the section 0.24.0, "Changed (breaking)": the public
  signatures listed in §3.5, the removed `require`s, the answer-tuple key that
  now throws, the changed `toString`, and the five refusals of §3.4.

**What register must do.** On approval this is written once into the
repository `register`, as a new entry of `docs/dev/TODO.md`:

- `build.sbt` line 40: `vqlEngineVersion` to `"0.24.0"`, the same bump as the
  entry for `docs/archive/plans/DONE_PLAN-printer-round-trip.md`.
- `modules/common/.../http/requests/QueryRequest.scala` line 48:
  `parsed.answerVars` holds `VariableText` values, and `answerVariable` takes a
  `String`.
- `modules/server/.../services/cache/MitigationScopeResolver.scala` line 117
  passes a `String` from `FOLUtil.fvFOL` to `bindSatisfyingFormula`, which
  takes a `VariableText`. Line 130 wraps `boundVar.name` in `VariableText.of`,
  which no longer compiles.
- `modules/server/.../services/QueryServiceLive.scala` line 121 writes
  `parsed.toString` into the trace attribute `query.text`. The variable prints
  as `Word(x)`.
- `QueryProblemFromQueryErrorSpec` lines 156 and 189 build
  `UnboundVariableError` with a `Set[String]`.
- ADR-035 §5's sentence quoted in §6.1, and the comment that repeats it in
  `QueryProblem.scala` beside line 561.

The reordered sentence of §3.4 asks nothing of register. Its
`QueryProblem.scala` builds its own sentence for `RangeVariablesNotAnswered`
from the typed value, and sorts the names there.

---

## 9. File inventory

The gated files are listed in `docs/PLAN-typed-variable-names-INVENTORY.md`,
which the user writes through `.claude/bin/approve-inventory`. It names eight
files under `core/src/main/scala/` and eight specs under `core/src/test/scala/vql/`.

Outside the gated region, listed so the scope is complete: `CHANGELOG.md`,
`docs/VagueQuantifiers.md`, `docs/ADR-001.md`, `docs/ADR-007.md`,
`docs/ADR-014.md`, `docs/ADR-017.md` and
`.claude/skills/vql-adr-constraints/SKILL.md`.

Not edited: every file in ADR-007's scope tables, and
`core/src/main/scala/lexer/TokenText.scala`.

---

## 10. Phases

1. **Phase 1, the corpus.** The amendments of §6.2 are written, and the
   coverage check prints nothing.
2. **Phase 2, the code.** §4 in dependency order: `QueryError`, `ParsedQuery`
   and `VagueQueryParser`, `BoundQuery`, `QueryBinder`, `TypedSemantics`,
   `VagueSemantics`, `VagueDemo`. Then the tests of §7.1, the documents of §8,
   and the commands of §7.2. Then the register entry of §8.
3. **Release.** The user runs the version change and `docs/RELEASE.md`. The
   version change is
   `sed -i 's/^ThisBuild \/ version      := .*/ThisBuild \/ version      := "0.24.0"/' build.sbt`.
   The release is the one of `docs/archive/plans/DONE_PLAN-printer-round-trip.md`.
