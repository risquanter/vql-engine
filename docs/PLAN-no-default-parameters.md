# Implementation Plan: No Parameter Has a Default Value

**Status:** PROPOSED, 2026-12-04. Requested by the user on 2026-12-04.
**Plan code:** `NDP`, the initials of the filename slug
`no-default-parameters`. Decisions are `NDP-D-<n>`.
**Base:** the code as it stands after §11 of
`docs/archive/plans/DONE_PLAN-printer-round-trip.md` has landed. That section changes several of
the signatures below, and this plan quotes them in that later form.
**Target version:** 0.24.0, which is not released. Under early-semver a
breaking change before 1.0.0 bumps the minor version, and 0.24.0 is already
that bump. A consumer then meets every signature change of this release in
one pin bump.

---

## 0. Executive summary

**The rule.** A parameter of a function and a field of a case class have no
default value. A caller writes every argument.

**Why.** A default lets a caller make a choice without writing it. The call
`evaluateTyped(query, model)` chose exact evaluation and the seed of the
sample, and neither choice is visible at the call. When the default changes,
every such call changes its behaviour and no line of the caller's code
changes. With no default, the choice is written where it is made, and a
changed signature stops the caller's build.

**What this plan does.** It removes every default in the engine's main code
and in its test helpers, in one pass. The engine's own callers, its tests and
its examples then pass each argument. It writes the rule into the project's
review criteria, so that a new default is a review finding.

**What a consumer sees.** Every call that left an argument out stops
compiling, and the compiler names each one. No result changes. §8 lists what
register must do.

**What the plan does not do.** It changes no behaviour and no assertion. It
adds no type.

---

## 1. What exists today

A default is written `name: Type = value` in a parameter list. A caller may
leave that argument out, and the function then receives `value`.

The engine's main code holds 51 defaulted parameters and fields in 15 files.
§11 of `docs/archive/plans/DONE_PLAN-printer-round-trip.md` already removes the three of
`TypedSemantics.evaluate`, the three of `VagueSemantics.evaluateTyped`, the
one of `ProportionEstimate.empty` and the one of
`ProportionEstimator.estimateFromCount`, and it deletes
`VagueQuantifier.scala` with its four. This plan removes the rest. The test
tree holds three helper functions with defaults.

The ordinary values are already named in most cases:

| Value | Its name today |
|---|---|
| The sampling settings of 10% margin and 95% confidence | `SamplingParams.default` |
| The seed configuration of four zeros | `HDRConfig.default` |
| The tolerance a quantifier carries when its text states none | `Quantifier.DefaultTolerance` |
| The significance level 0.05 | `ProportionEstimator.Alpha95` |
| An empty map and an empty list | `Map.empty`, `Nil` |
| The outermost precedence of the printer, 0 | `FOLPrinter.print(fm)` and `FOLPrinter.print(tm)` pass it |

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

Each block is the signature after this plan. No type is added, so no family
search applies. Every primitive below is unchanged from the existing
signature: an `Int` is a precedence or a count, a `Double` a share, a margin
or a level, a `Long` a seed, a `Boolean` a flag, and a `String` in
`printBinaryInfix` an operator symbol the printer writes.

### 3.1 `core/src/main/scala/printer/FOLPrinter.scala`

```scala
def printTerm(tm: Term, prec: Int): String
def printFormula(fm: Formula[FOL], prec: Int): String
```

Harrison's OCaml takes the precedence as a parameter, `let rec print_term
prec fm`, and has no form without it. The calls inside the file that leave
`prec` out pass `0`. A caller outside the file that wants the outermost
precedence calls the existing `print(fm)` or `print(tm)`.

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

### 3.3 `core/src/main/scala/semantics/FOLSemantics.scala`

```scala
def integerModel(range: Range): Model[Int]
```

The default range `-10 to 10` had one meaning, a small model for examples. A
caller writes the range it wants.

### 3.4 `core/src/main/scala/vql/sampling/SamplingParams.scala`

```scala
case class SamplingParams(epsilon: Double, alpha: Double)

object SamplingParams:
  /** 10% margin of error, 95% confidence. */
  val default: SamplingParams = SamplingParams(epsilon = 0.1, alpha = 0.05)

case class HDRConfig(entityId: Long, varId: Long, seed3: Long, seed4: Long)

object HDRConfig:
  /** All four seeds zero. */
  val default: HDRConfig = HDRConfig(entityId = 0L, varId = 0L, seed3 = 0L, seed4 = 0L)
```

The numbers 0.1 and 0.05 are the defaults the fields hold today, and
`docs/VagueQuantifiers.md` states them. `HDRConfig.forTesting` is removed. It
is a second name for `HDRConfig.default`, and its callers pass `default`.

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

`Sampler.apply` is removed. It forwards to `HDRSampler.apply` and has no rule
of its own, so its callers call `HDRSampler(config)`.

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

`adaptiveEstimate`'s default of 5 iterations had no stated origin, and its
one caller is a test, which passes the number. The `String` keys of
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

A query with no answer variable passes `Nil`.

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

`SatisfyingSetSpec.satisfyingSet`, `VagueSemanticsTypedSpec.refusalFor` and
the query helper of `QueryBinderSpec` lose their defaults, and their calls
pass the argument.

### 3.12 Callers in main code

`core/src/main/scala/vql/typed/QueryBinder.scala` builds a `BoundQuery`, the
three example queries of `ParsedQuery.scala` build a `ParsedQuery` and a
`Quantifier`, and `examples/VagueDemo.scala` and `examples/FOLDemo.scala` call the catalog, the
printer and the integer model. Each passes every argument.

---

## 4. Open decisions

There are none.

Three points are settled by derivation and are reversible:

- **No lint tool enforces the rule.** A build plugin could refuse a default
  mechanically. Adding a plugin is a dependency decision, and this plan needs
  none to be correct. The rule is kept by the review criterion of §6.2 and
  the check of §7.2.
- **`HDRConfig.forTesting` and `Sampler.apply` are removed.** Each is a second
  name for an existing value or function, in a file this plan edits.
- **No new named constant is added.** Every ordinary value already has a name
  (§1), except the integer model's range and `adaptiveEstimate`'s iteration
  count, which have one caller each.

---

## 5. ADR alignment

Layer 1 of `vql-adr-constraints` names the activities "Every edit to a source
file", "Editing a file in the OCaml-ported foundation", "Changing sampling or
estimation", "Changing the typed pipeline" and "Changing the public API".
Every record in `docs/` was searched for a signature that states a default.
Four hold one: ADR-003, ADR-004, ADR-012 and ADR-017.

| Record | Relevant | Verdict | Basis |
|---|---|---|---|
| ADR-001 | yes | compliant | `TypeCatalog.apply` stays the validated factory and `evaluateTyped` the entry. The record states neither with a default. |
| ADR-002 | no | — | No parser signature has a default, and no boundary changes. |
| ADR-003 | yes | amended | Its sketches of `HDRConfig`, `SamplingParams` and `estimateWithSampling` state defaults, one of them `sampler: Option[Sampler[A]] = None`, which the code no longer holds. No rule of the record changes. |
| ADR-004 | yes | amended | Its sample of an operations object shows `printFormula(formula, prec: Int = 0)`. No rule changes. |
| ADR-006 | no | — | No sum type changes its encoding. |
| ADR-007 | yes | compliant | `FOLPrinter` is a port. The OCaml `print_term prec fm` takes the precedence as a parameter, so the default was a Scala addition and its removal breaks no characteristic. `PrinterUtil.scala` and the model types of `FOLSemantics.scala` have no OCaml origin. |
| ADR-012 | yes | amended | Its sample shows `mkAtLeast(k, n, tol: Double = 0.1)`. The `require` rule it illustrates is unchanged. |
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

**What this plan writes into the corpus.** The four sketches above are
brought to the signatures of §3. No record is added, so no layer of
`vql-adr-constraints` gains a row.

**Layer 4.** The row "ADR-001, ADR-015 → register ADR-028 §1–§2, §4" applies.
ADR-028 §2 shows a `TypeCatalog` being built, and its sample must pass every
argument.

---

## 6. Where the rule is written

### 6.1 The global instructions

The rule binds every project, so its home is `~/.claude/CLAUDE.md`. The user
ruled on 2026-12-04 that writing it there is part of this plan. Approval of
this plan approves the wording below, and phase 1 writes it.

The text is inserted in the section "Code style — applies to all code I
write, and enforced in reviews", as its last bullets, after the bullet that
begins "This binds new code, modified code, and existing code in a file being
edited, through the `boyscout` skill, and is a review criterion beside the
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

Pass 0a's bullet "`Option[T] = None` as a default parameter" becomes:

> **A default value on a parameter or a case class field.** The default goes,
> and the caller passes the value. An ordinary value shared by several callers
> is a named constant in the companion of the type that owns it. **MUST-FIX.**

### 6.3 `CLAUDE.md`

"Correct by construction" gains one line: "No parameter and no case class
field has a default value; a caller writes every argument."

---

## 7. Verification

### 7.1 Tests

No test is added and no assertion changes. The change is to signatures, and
the compiler checks every call. Each spec that calls a function of §3 passes
the arguments it left out. The specs are `FOLPrinterSpec`, `FOLSemanticsSpec`,
`ParsedQuerySpec`, `QuantifierSpec`, `FisherYatesHDRSpec`, `HDRSamplerSpec`,
`SamplingSpec`, `VagueQueryParserSpec`, `MapDispatcherSpec`,
`TypeCatalogSpec`, `KleeneEvaluationSpec`, `CompoundRangeSpec`,
`CompoundRangeE2ESpec`, `SatisfyingSetSpec`, `OrderedDomainSpec`,
`QueryBinderSpec`, `VagueSemanticsTypedSpec` and `NestingBoundStackSpec`.

The existing end-to-end specs through parse, bind and evaluate cover the
changed entries. No public entry is added.

### 7.2 Commands

```bash
sbt test    # expected: both platforms pass
grep -rnE "^\s+[A-Za-z0-9]+: [^=]+ = [^=>]+[,)]?\s*$|def [A-Za-z0-9]+(\[[^]]*\])?\(.*: [A-Za-z\[\], .]+ = " core/src core/.jvm/src core/.js/src --include=*.scala | grep -v "val \|var \| <- \|//\|\*"
# expected: only lines that define a one-line function, none with a default
```

The second command is the search that produced §3. It also prints one-line
function definitions, which hold `=` for another reason, so its output is
read and not counted.

---

## 8. Consumer-document impact

- `README.md`: each example passes every argument of `TypeCatalog`,
  `MapDispatcher` and `evaluateTyped`.
- `docs/VagueQuantifiers.md`: the samples that build a catalog, a query or
  sampling settings.
- `docs/Architecture.md`: none. It states no signature with a default.
- Scaladoc: every `@param` that states a default, in `SamplingParams`,
  `HDRConfig` and `PrinterUtil.printBinaryInfix`.
- `CHANGELOG.md`, under 0.24.0, "Changed (breaking)": no parameter of the
  library has a default; `HDRConfig.forTesting` and `Sampler.apply` are
  removed.

**What register must do.** This is written once into register's
`docs/dev/TODO.md`, beside its entries for 0.24.0:

- every call of the engine that left an argument out passes it, and the
  compiler names each one. The calls known today pass every argument:
  `TypeCatalog.unsafe` in `RiskTreeKnowledgeBase.scala` and `FolSymbols.scala`,
  and `MapDispatcher` in `RiskTreeKnowledgeBase.scala`;
- ADR-028 §2's sample of a catalog passes every argument.

---

## Sync with `docs/PLAN-set-valued-argument-term.md`

That plan decides whether one argument of a query may name several elements of
a sort. Its `SVAT-D-3` option C changes the parameter type of `FunctionSig` and
`PredicateSig`, and §3 of this plan changes the signatures of `TypeCatalog.apply`
and `MapDispatcher` that take them. Whichever plan lands second quotes the
other's signatures as they then stand. Every signature that plan adds follows
§2's rule and has no default.

---

## 9. File inventory

- `core/src/main/scala/printer/FOLPrinter.scala`
- `core/src/main/scala/printer/PrinterUtil.scala`
- `core/src/main/scala/semantics/FOLSemantics.scala`
- `core/src/main/scala/vql/sampling/SamplingParams.scala`
- `core/src/main/scala/vql/sampling/HDRSampler.scala`
- `core/src/main/scala/vql/sampling/Sampler.scala`
- `core/src/main/scala/vql/sampling/ProportionEstimator.scala`
- `core/src/main/scala/vql/quantifier/Quantifier.scala`
- `core/src/main/scala/vql/typed/BoundQuery.scala`
- `core/src/main/scala/vql/typed/QueryBinder.scala`
- `core/src/main/scala/vql/typed/MapDispatcher.scala`
- `core/src/main/scala/vql/typed/TypeCatalog.scala`
- `core/src/main/scala/vql/logic/ParsedQuery.scala`
- `core/src/main/scala/examples/VagueDemo.scala`
- `core/src/main/scala/examples/FOLDemo.scala`

Outside the gated region: `README.md`, `CHANGELOG.md`, `CLAUDE.md`,
`docs/VagueQuantifiers.md`, `docs/ADR-003.md`, `docs/ADR-004.md`,
`docs/ADR-012.md`, `docs/ADR-017.md`,
`.claude/skills/vql-code-quality-review/SKILL.md`, `docs/dev/TODO.md` in the
repository `register`, and `~/.claude/CLAUDE.md`, the user's global
instructions.

---

## 10. Phases

1. **The rule and the corpus.** §6.1, §6.2, §6.3 and the four sketches of §5.
2. **The foundation.** §3.1 to §3.3 with their callers and specs.
3. **The vague layer.** §3.4 to §3.12 with their callers and specs.
4. **The documents** of §8, then the commands of §7.2.

The plan ships whole in 0.24.0.
