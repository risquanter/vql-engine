# Implementation Plan: No Parameter Has a Default Value

**Status:** APPROVED (user, 2026-12-09). Requested by the user on 2026-12-04.
Elevated to implementation grade on 2026-12-09, against the code as tagged
`v0.24.0`. No decision is open (§4).
**Plan code:** `NDP`, the initials of the filename slug
`no-default-parameters`. Decisions are `NDP-D-<n>`.
**Version this was read at:** 0.24.0, commit `5ae4df1`, the tag `v0.24.0`.
**Target version:** 0.25.0. Under early-semver a breaking change before 1.0.0
bumps the minor version, and every signature in §3 changes. If another plan
ships 0.25.0 first, this plan ships in the next minor version.

---

## 0. Executive summary

**The rule.** A parameter of a function and a field of a case class have no
default value. A caller writes every argument.

**Why.** A default lets a caller make a choice without writing it. The call
`TypeCatalog.unsafe(types = …, predicates = …)` chose to declare no constant,
no function and no literal validator, and none of the three choices is
visible at the call. When a default changes, every such call changes its
behaviour and no line of the caller's code changes. With no default, the
choice is written where it is made, and a changed signature stops the
caller's build.

**What this plan does.** It removes every default in the engine's main code
and in its test helpers, in one pass. The engine's own callers, its tests and
its examples then pass each argument. It writes the rule into the global
instructions, the project's review criteria and `CLAUDE.md`, so that a new
default is a review finding.

**What a consumer sees.** Every call that left an argument out stops
compiling, and the compiler names each one. No result changes.
`CHANGELOG.md` states what to pass (§8).

**What the plan does not do.** It changes no behaviour. It removes one test,
whose subject was a removed default, and changes no other assertion (§7.1). It
adds no type and no member.

---

## 1. What exists today

A default is written `name: Type = value` in a parameter list. A caller may
leave that argument out, and the function then receives `value`.

The engine's main code holds 39 defaulted parameters and fields in 12 files.
The test tree holds 4 in three helper functions. The search that finds them is
the second command of §7.2.

| File | Defaults |
|---|---|
| `printer/FOLPrinter.scala` | `printTerm`'s and `printFormula`'s `prec = 0` |
| `printer/PrinterUtil.scala` | `printBinaryInfix`'s `rightAssoc = true` |
| `semantics/FOLSemantics.scala` | `integerModel`'s `range = -10 to 10` |
| `vql/quantifier/Quantifier.scala` | `tol = DefaultTolerance` in `mkAbout`, `mkAtLeast`, `mkAtMost` |
| `vql/logic/ParsedQuery.scala` | the field `answerVars = Nil`, and `y = Nil` in the `mk` that takes a `FOL` |
| `vql/typed/BoundQuery.scala` | the field `answerVars = Nil` |
| `vql/typed/MapDispatcher.scala` | the field `functions = Map.empty` |
| `vql/typed/TypeCatalog.scala` | `constants`, `functions`, `predicates`, `literalValidators` `= Map.empty`, in `apply` and in `unsafe` |
| `vql/sampling/SamplingParams.scala` | `epsilon = 0.1`, `alpha = 0.05`, and `HDRConfig`'s four seeds `= 0L` |
| `vql/sampling/ProportionEstimator.scala` | `params` and `config` of `estimateWithSampling`, `adaptiveEstimate` and `batchEstimate`, `adaptiveEstimate`'s `maxIterations = DefaultMaxIterations`, `significantDifference`'s `alpha = Alpha95` |
| `vql/sampling/Sampler.scala` | `Sampler.apply`'s `config`, `autoSample`'s `params` and `config` |
| `vql/sampling/HDRSampler.scala` | `HDRSampler.apply`'s `config`, `forEntityVar`'s `seed3` and `seed4` |

The test helpers are `SatisfyingSetSpec.satisfyingSet` (`v`),
`VagueSemanticsTypedSpec.refusalFor` (`answerTuple`) and the query helper of
`QueryBinderSpec` (`answerVars` and `cat`).

The ordinary values a caller then writes are already named, or are literals of
one meaning:

| Value | What a caller writes |
|---|---|
| The sampling settings of 10% margin and 95% confidence | `SamplingParams.default` |
| The seed configuration of four zeros | `HDRConfig.default` |
| The tolerance a quantifier carries when its text states none | `Quantifier.DefaultTolerance` |
| An empty map and an empty list | `Map.empty`, `Nil` |
| The outermost precedence of the printer, 0 | `FOLPrinter.print(fm)` or `FOLPrinter.print(tm)`, which pass it |
| The significance level of `significantDifference` | the level the caller wants. `Alpha95` is private, and no caller in main code calls the function |
| The iteration count of `adaptiveEstimate` | the count the caller wants. `DefaultMaxIterations` is private, and the one caller is a test |

---

## 2. The rule, stated once

1. No parameter and no case class field has a default value.
2. Where a value is the ordinary one for several callers, it is a named
   constant in the companion of the type that owns it. The caller passes the
   constant.
3. Where a function has an ordinary form that fixes an argument, that form is
   a second function with its own name, as `FOLPrinter.print` is for
   `printFormula(fm, 0)`. It is added only where a caller in main code needs
   it.

The rule covers main code and test code. A test helper is code a reader must
follow in the same way.

---

## 3. Exact signatures

Each block is the signature after this plan. Every primitive below is
unchanged from the existing signature: an `Int` is a precedence or a count, a
`Double` a share, a margin or a level, a `Long` a seed, a `Boolean` a flag,
and a `String` in `printBinaryInfix` an operator symbol the printer writes.

### 3.1 `core/src/main/scala/printer/FOLPrinter.scala`

```scala
def printTerm(tm: Term, prec: Int): String
def printFormula(fm: Formula[FOL], prec: Int): String
```

Harrison's OCaml takes the precedence as a parameter, `let rec print_term
prec fm`, and has no form without it. The calls inside the file that leave
`prec` out pass `0`: `printAtom`'s three calls of `printTerm`. A caller outside
the file that wants the outermost precedence calls the existing `print(fm)`
or `print(tm)`.

### 3.2 `core/src/main/scala/printer/PrinterUtil.scala`

```scala
def printBinaryInfix(
  opPrec: Int,
  op: String,
  leftPrinter: Int => String,
  rightPrinter: Int => String,
  contextPrec: Int,
  rightAssoc: Boolean,
): String
```

Its two callers in `FOLPrinter.scala` pass `rightAssoc`.

### 3.3 `core/src/main/scala/semantics/FOLSemantics.scala`

```scala
def integerModel(range: Range): Model[Int]
```

The default range `-10 to 10` had one meaning, a small model for examples. Its
one caller, `FOLSemanticsSpec`, already passes `-5 to 5`.

### 3.4 `core/src/main/scala/vql/sampling/SamplingParams.scala`

```scala
case class SamplingParams(epsilon: Double, alpha: Double)

object SamplingParams:
  /** 10% margin of error, 95% confidence. */
  val default: SamplingParams = SamplingParams(epsilon = 0.1, alpha = 0.05)
  val conservative: SamplingParams = SamplingParams(epsilon = 0.05, alpha = 0.01)
  val fast: SamplingParams = SamplingParams(epsilon = 0.15, alpha = 0.10)

case class HDRConfig(entityId: Long, varId: Long, seed3: Long, seed4: Long)

object HDRConfig:
  /** All four seeds zero. */
  val default: HDRConfig = HDRConfig(entityId = 0L, varId = 0L, seed3 = 0L, seed4 = 0L)
```

The numbers 0.1 and 0.05 are the defaults the fields hold today, and
`docs/VagueQuantifiers.md` states ε = 0.1 for `SamplingParams.default`.
`conservative` and `fast` keep the values they hold. `HDRConfig.forTesting` is
removed: it is `new HDRConfig()`, the same value as `default`, and its callers
pass `default`.

### 3.5 `core/src/main/scala/vql/sampling/HDRSampler.scala` and `Sampler.scala`

```scala
object HDRSampler:
  def apply[A](config: HDRConfig): HDRSampler[A]
  def forEntityVar[A](entityId: Long, varId: Long, seed3: Long, seed4: Long): HDRSampler[A]

object Sampler:
  def autoSample[A](
    population: IndexedSeq[A],
    params: SamplingParams,
    config: HDRConfig,
  ): (Vector[A], Int)
```

`Sampler.apply` is removed. Its body is `HDRSampler(config)`, so it has no rule
of its own, and its callers call `HDRSampler(config)`.

### 3.6 `core/src/main/scala/vql/sampling/ProportionEstimator.scala`

```scala
def estimateWithSampling[A](
  population: IndexedSeq[A],
  predicate: A => Boolean,
  params: SamplingParams,
  config: HDRConfig,
  sampler: Option[Sampler[A]],
): ProportionEstimate

def adaptiveEstimate[A](
  population: IndexedSeq[A],
  predicate: A => Boolean,
  params: SamplingParams,
  config: HDRConfig,
  maxIterations: Int,
): ProportionEstimate

def significantDifference(
  estimate1: ProportionEstimate,
  estimate2: ProportionEstimate,
  alpha: Double,
): Boolean

def batchEstimate[A](
  population: IndexedSeq[A],
  predicates: Map[String, A => Boolean],
  params: SamplingParams,
  config: HDRConfig,
): Map[String, ProportionEstimate]
```

The private constants `Alpha95` and `DefaultMaxIterations` are read only by
the two defaults, so they are removed with them. The `String` keys of
`batchEstimate` are the caller's own labels for its predicates, so no opaque
type of the engine applies.

### 3.7 `core/src/main/scala/vql/quantifier/Quantifier.scala`

```scala
def mkAbout(k: Int, n: Int, tol: Double): Quantifier
def mkAtLeast(k: Int, n: Int, tol: Double): Quantifier
def mkAtMost(k: Int, n: Int, tol: Double): Quantifier
```

A caller that wants the tolerance of a query stating none passes
`Quantifier.DefaultTolerance`, as `VagueQueryParser` does.

### 3.8 `core/src/main/scala/vql/typed/BoundQuery.scala` and `vql/logic/ParsedQuery.scala`

```scala
case class BoundQuery(
  quantifier: Quantifier,
  variable: BoundVar,
  range: BoundFormula,
  scope: BoundFormula,
  answerVars: List[BoundVar])

case class ParsedQuery(
  quantifier: Quantifier,
  variable: VariableText,
  range: Formula[FOL],
  scope: Formula[FOL],
  answerVars: List[VariableText])

object ParsedQuery:
  def mk(q: Quantifier, x: VariableText, r: FOL, phi: Formula[FOL], y: List[VariableText]): ParsedQuery
```

A query with no answer variable passes `Nil`. The `mk` that takes a
`Formula[FOL]` has no default today and is unchanged.

### 3.9 `core/src/main/scala/vql/typed/MapDispatcher.scala`

```scala
case class MapDispatcher(
  predicates: Map[SymbolName, List[Value] => Either[String, Boolean]],
  functions: Map[SymbolName, List[Value] => Either[String, Any]])
```

### 3.10 `core/src/main/scala/vql/typed/TypeCatalog.scala`

```scala
def apply(
  types: Set[TypeDecl],
  constants: Map[LiteralText, TypeId],
  functions: Map[SymbolName, FunctionSig],
  predicates: Map[SymbolName, PredicateSig],
  literalValidators: Map[TypeId, LiteralValidator],
): Either[List[TypeCatalogError], TypeCatalog]

def unsafe(
  types: Set[TypeDecl],
  constants: Map[LiteralText, TypeId],
  functions: Map[SymbolName, FunctionSig],
  predicates: Map[SymbolName, PredicateSig],
  literalValidators: Map[TypeId, LiteralValidator],
): TypeCatalog
```

A catalog with no constant, no function or no literal validator passes
`Map.empty` for it.

### 3.11 Test helpers

```scala
// core/src/test/scala/vql/semantics/SatisfyingSetSpec.scala
private def satisfyingSet(f: Formula[FOL], v: VariableText): Vector[Value]
// core/src/test/scala/vql/semantics/VagueSemanticsTypedSpec.scala
private def refusalFor(text: String, answerTuple: Map[VariableText, Value]): QueryError
```

The query helper of `QueryBinderSpec` loses the defaults of `answerVars` and
`cat`. Every call of the three passes the argument it left out.

### 3.12 Callers in main code

- `QueryBinder.bind` already names all five fields of `BoundQuery`.
- `ParsedQuery.scala`'s example queries call `Quantifier.mkAtLeast(3, 4)` and
  `Quantifier.mkAbout(1, 2)`, which pass `Quantifier.DefaultTolerance`.
- `examples/VagueDemo.scala` calls `TypeCatalog.unsafe` with `types` and
  `predicates`, and passes `Map.empty` for the other three.
- `examples/FOLDemo.scala` calls `FOLPrinter.printFormula(x)` 18 times, and
  each becomes `FOLPrinter.print(x)`.

### 3.13 Family search

This plan adds no type, case, field or method, so no member needs an outcome.
It removes four members, and the search by job found the reason for each:

- **No action (remove): `HDRConfig.forTesting`.** It holds `new HDRConfig()`,
  the value `HDRConfig.default` holds, so two names state one value.
- **No action (remove): `Sampler.apply`.** Its body is `HDRSampler(config)`,
  so it forwards and has no rule of its own.
- **No action (remove): `ProportionEstimator.Alpha95` and
  `DefaultMaxIterations`.** Both are private, and the defaults this plan
  removes are their only readers.

### 3.14 Algebraic structure

Removing a default changes which arguments a caller writes. It changes no
body, so each operation keeps the structure it has:

- **No action (holds, inverse pair and tree fold): `printTerm`,
  `printFormula`, `printBinaryInfix`.** The printer is one half of the pair
  with `FOLParser.parse`, written as one case per constructor. The round-trip
  tests of `FOLPrinterSpec` pin the law, and they run unchanged.
- **No action (holds, aggregation): `estimateWithSampling`, `batchEstimate`.**
  Each builds its `ProportionEstimate` from two counts through
  `estimateFromCount`. An empty sample gives 0 and 0.
- **No action (holds, sequencing): `adaptiveEstimate`.** Each refinement round
  reads the margin of the estimate before it and stops at the first that meets
  ε. The first always does, so the chain has one step.
- **No action (none): `significantDifference`, `integerModel`, `mkAbout`,
  `mkAtLeast`, `mkAtMost`, `HDRSampler.apply`, `forEntityVar`, `autoSample`,
  `ParsedQuery.mk`, `TypeCatalog.apply` and `unsafe`.** Each computes one value
  from its arguments, or checks an invariant and builds a value.
- **No action (none): the case classes `SamplingParams`, `HDRConfig`,
  `BoundQuery`, `ParsedQuery`, `MapDispatcher`.** Their constructors hold
  values. `copy` is unaffected, because its defaults are the instance's own
  field values and not the constructor's defaults.

---

## 4. Open decisions

There are none.

Four points are settled by derivation and are reversible:

- **No lint tool enforces the rule.** A build plugin could refuse a default
  mechanically. Adding a plugin is a dependency decision, and this plan needs
  none to be correct. The rule is kept by the review criterion of §6.2 and
  the search of §7.2.
- **`HDRConfig.forTesting` and `Sampler.apply` are removed** (§3.13).
- **No new named constant is added.** Every value a caller writes is named or
  is a literal of one meaning (§1).
- **The register's part is stated in `CHANGELOG.md`**, and no item is written
  into register's task list (§8).

---

## 5. ADR alignment

Layer 1 of `vql-adr-constraints` names the activities "Every edit to a source
file", "Editing a file in the OCaml-ported foundation", "Changing sampling or
estimation", "Changing the typed pipeline" and "Changing the public API".
Every record in `docs/` was searched for a signature that states a default on
2026-12-09. Four hold one: ADR-003, ADR-004, ADR-012 and ADR-017.

| Record | Relevant | Verdict | Basis |
|---|---|---|---|
| ADR-001 | yes | compliant | `TypeCatalog.apply` stays the validated factory and `evaluateTyped` the entry. The record states neither with a default. |
| ADR-002 | no | — | No parser signature has a default, and no boundary changes. |
| ADR-003 | yes | amended | Its sketches of `HDRConfig` (§1) and `SamplingParams` (§3) state defaults, and its `SamplingParams.default` is built as `SamplingParams()`. No rule of the record changes. |
| ADR-004 | yes | amended | Its sample of an operations object shows `printFormula(formula: Formula[FOL], prec: Int = 0)`. No rule changes. |
| ADR-006 | no | — | No sum type changes its encoding. |
| ADR-007 | yes | compliant | `FOLPrinter` is a port. The OCaml `print_term prec fm` takes the precedence as a parameter, so the default was a Scala addition and its removal breaks no characteristic. `PrinterUtil.scala` and `integerModel` have no OCaml origin. |
| ADR-012 | yes | amended | Its sample shows `mkAtLeast(k: Int, n: Int, tol: Double = 0.1)`. The `require` rule it illustrates is unchanged. |
| ADR-014 | no | — | No sort partition and no quantifiability check changes. |
| ADR-015 | no | — | No value boundary changes. |
| ADR-017 | yes | amended | Its sketch of `BoundQuery` shows `answerVars: List[BoundVar] = Nil`. No rule changes. |
| ADR-018 | no | — | `FragmentCheck` has no defaulted parameter. |
| ADR-020 | no | — | The binder's accumulation is unchanged. |
| ADR-022 | no | — | No refusal type has a defaulted field. |
| ADR-023 | no | — | No error type and no identifier changes. |
| ADR-024 | no | — | No recursion and no bound changes. |
| ADR-025 | yes | compliant | A caller of the sampler now writes the seed configuration. The order evaluation reads is unchanged. |
| ADR-026 | no | — | No literal kind changes. |
| ADR-016 | — | Proposed | Not validated against. |
| ADR-019, ADR-021 | — | Superseded by ADR-023 | Not in force. |

**What this plan writes into the corpus.** The four records above are brought
to the signatures of §3, in phase 1. No record is added, so no layer of
`vql-adr-constraints` gains a row.

**Layer 4.** The row "ADR-001, ADR-015 → register ADR-028 §1–§2, §4" applies.
ADR-028 §2 shows a `TypeCatalog` being built, and after this plan its sample
must pass every argument. That register record is register's to amend, and
`CHANGELOG.md` names it (§8).

---

## 6. Where the rule is written

### 6.1 The global instructions

The rule binds every project, so its home is `~/.claude/CLAUDE.md`. The user
ruled on 2026-12-04 that writing it there is part of this plan. Approval of
this plan approves the wording below, and phase 1 writes it.

The text is inserted in the section "Code style — applies to all code I
write, and enforced in reviews", after its last bullet, which begins "This
binds new code, modified code, and existing code in a file being edited,
through the `boyscout` skill, and is a review criterion beside the
`if`/`else` rule."

```markdown
- **A parameter and a case class field have no default value.** A default
  lets a caller make a choice without writing it, so the choice is visible
  nowhere, and a changed default changes every such call silently. The caller
  writes every argument. A value that is the ordinary one for several callers
  is a named constant in the companion of the type that owns it, and the
  caller passes the constant.
- This binds a signature that is new or being changed, and is a review
  criterion. An existing default is removed by a plan, because removing it
  changes a public signature. The one exception is `Option[T] = None`, which
  the `boyscout` skill's obligation 5 already removes in any file being
  edited.
```

The last sentence keeps the two rules from conflicting. Obligation 5 of the
`boyscout` skill removes a defaulted `Option` in the same edit, and that
stays as it is.

### 6.2 `.claude/skills/vql-code-quality-review/SKILL.md`

The bullet "**`Option[T] = None` as a default parameter.** The `Option` stays
and the default goes. **MUST-FIX.**" becomes:

> **A default value on a parameter or a case class field.** The default goes,
> and the caller passes the value. An ordinary value shared by several callers
> is a named constant in the companion of the type that owns it. **MUST-FIX.**

### 6.3 `CLAUDE.md`

"Correct by construction" gains one bullet: "No parameter and no case class
field has a default value. A caller writes every argument."

---

## 7. Verification

### 7.1 Tests

No test is added. The change is to signatures, and the compiler checks every
call. One test goes: `HDRSamplerSpec`'s "forEntityVar defaults seed3/seed4 to
0" pinned a default this plan removes. `MapDispatcherSpec`'s "functionSymbols
is empty when functions map omitted (default)" passes `functions = Map.empty`
and is titled "functionSymbols is empty for an empty functions map". Its
assertion is unchanged. No other assertion changes. Each spec that calls a member of §3 passes the
arguments it left out. The specs are `FOLPrinterSpec`, `FOLSemanticsSpec`,
`ParsedQuerySpec`, `QuantifierSpec`, `FisherYatesHDRSpec`, `HDRSamplerSpec`,
`SamplingSpec`, `VagueQueryResultSpec`, `VagueQueryParserSpec`,
`MapDispatcherSpec`, `TypeCatalogSpec`, `KleeneEvaluationSpec`,
`CompoundRangeSpec`, `CompoundRangeE2ESpec`, `SatisfyingSetSpec`,
`OrderedDomainSpec`, `QueryBinderSpec`, `VagueSemanticsTypedSpec` and
`NestingBoundStackSpec`. The compiler names any other.

The existing end-to-end specs through parse, bind and evaluate,
`VagueSemanticsTypedSpec` and `CompoundRangeE2ESpec`, cover the changed
entries. No public entry is added, so no new end-to-end test is owed.

### 7.2 Commands

```bash
sbt test
# expected: both platforms pass

grep -rnE "^\s+[A-Za-z0-9]+: ([^=]|=>)+ = [^=>][^=]*[,)]:?\s*$|def [A-Za-z0-9]+(\[[^]]*\])?\([^)]*: ([^=)]|=>)+ = [^=>]" core/src core/.jvm/src --include=*.scala | grep -vE "^[^:]+:[0-9]+:\s*(val |var |\*|//)"
# expected: no output
```

The second command is the search that produced §1. Run against `v0.24.0` it
prints the 43 lines of §1, and after this plan it prints none. `core/.js/src`
does not exist, so the command does not name it.

---

## 8. Consumer-document impact

- `README.md`: the sample's `TypeCatalog.unsafe` call passes
  `constants = Map.empty`, `functions = Map.empty` and
  `literalValidators = Map.empty`. Its `evaluateTyped` call already passes
  every argument.
- `docs/VagueQuantifiers.md`: none. It builds no catalog, no quantifier and no
  sampling settings, and it names `SamplingParams.default`, which stays.
- `docs/Architecture.md`: the foundation box of its pipeline diagram writes
  `FOLPrinter.printFormula(formula)`, which no longer compiles without a
  precedence. It becomes `FOLPrinter.print(formula)`.
- Scaladoc that states a default, rewritten in the same pass: the
  `@param epsilon` and `@param alpha` of `SamplingParams` ("Default: 0.1",
  "Default: 0.05"), the scaladoc of `HDRConfig.default` ("Default: all
  zeros"), and any `@param` of `PrinterUtil.printBinaryInfix` that states one.
- `CHANGELOG.md`, a new section for the release, with "Changed (breaking)":
  no parameter or case class field of the library has a default, and
  `HDRConfig.forTesting` and `Sampler.apply` are removed. Its "Upgrading"
  part states what a caller writes: `Map.empty` and `Nil` for an empty
  collection, `Quantifier.DefaultTolerance` for the tolerance of a query
  stating none, `SamplingParams.default` and `HDRConfig.default` for the
  former sampling defaults, `HDRSampler(config)` for `Sampler(config)`, and
  `FOLPrinter.print` for a printer call without a precedence.

**What register must do,** stated in that `CHANGELOG.md` section and nowhere
else: every call of the engine that left an argument out passes it, and the
compiler names each one. The calls in register's main code already pass every
argument: `TypeCatalog.unsafe` in `FolSymbols.scala:263` and
`RiskTreeKnowledgeBase.scala:389`, and `MapDispatcher` in
`RiskTreeKnowledgeBase.scala:208`. Register's ADR-028 §2 shows a catalog being
built, and its sample passes every argument.

---

## Sync with `docs/PLAN-set-valued-argument-term.md`

That plan decides whether one argument of a query may name several elements of
a sort. Its `SVAT-D-3` option C changes the parameter type of `FunctionSig` and
`PredicateSig`, and §3 of this plan changes the signatures of `TypeCatalog.apply`
and `MapDispatcher` that take them. Whichever plan lands second quotes the
other's signatures as they then stand. Every signature that plan adds follows
§2's rule and has no default.

## Sync with `docs/PLAN-predicate-satisfying-set.md`

That plan's §5.1 adds a third field to `MapDispatcher`,
`satisfyingSets: Map[…] = Map.empty`. Under §2's rule the field has no default.
If this plan lands first, that plan's signature drops `= Map.empty` and its
callers pass the map. If that plan lands first, §3.9 gains the field without a
default.

## Sync with `docs/PLAN-open-review-items.md`

That plan's `ORI-D-2` either removes `adaptiveEstimate` with its constants, or
rebuilds it. If it removes it before this plan lands, §3.6 loses
`adaptiveEstimate` and `DefaultMaxIterations`. If it rebuilds it, the rebuilt
signature follows §2's rule.

---

## 9. File inventory

The gated files are listed in `docs/archive/plans/DONE_PLAN-no-default-parameters-INVENTORY.md`,
which the user approved on 2026-12-09.

The specs of §7.1 are under `core/src/test/`, which the gate admits because
this inventory lists files under `core/src/main/`.

Outside the gated region: `README.md`, `CHANGELOG.md`, `CLAUDE.md`,
`docs/ADR-003.md`, `docs/ADR-004.md`, `docs/ADR-012.md`, `docs/ADR-017.md`,
`.claude/skills/vql-code-quality-review/SKILL.md`, and `~/.claude/CLAUDE.md`,
the user's global instructions.

---

## 10. Phases

1. **The rule and the corpus.** §6.1, §6.2, §6.3 and the four records of §5.
2. **The foundation.** §3.1 to §3.3 with their callers and specs.
3. **The vague layer.** §3.4 to §3.12 with their callers and specs.
4. **The documents** of §8, then the commands of §7.2.

The plan ships whole in one release.
