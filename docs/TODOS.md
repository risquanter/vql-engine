# TODOs

## T-000 — Scala-package rename `fol.*` → `vql.*`

**Status:** DONE — all nine `fol.*` packages renamed to `vql.*` (core main +
test), live docs swept, `build.sbt`/README/Architecture/CHANGELOG at `0.13.1`;
full suite green both platforms; shipped to Central as **0.13.1**. Remaining
downstream (separate repo): register's lockstep `import fol.*` → `import vql.*`
rewrite on the pin bump. Sequenced after the fragment-membership API (0.12.x),
[T-011](#t-011--fragment-membership-api-register-facing-targeting-0120).

**Scope:** rename every `fol.*` package across `core/src/**` — the complete set,
not a subset:
  `fol.error` → `vql.error`,
  `fol.logic` → `vql.logic`,
  `fol.parser` → `vql.parser`,
  `fol.quantifier` → `vql.quantifier`,
  `fol.result` → `vql.result`,
  `fol.sampling` → `vql.sampling`,
  `fol.semantics` → `vql.semantics`,
  `fol.typed` → `vql.typed`,
  and `fol.fragment` → `vql.fragment` once T-011 lands.
- Update all `import` statements within VQL.
- Downstream: register's entire `import fol.*` surface across the foladapter
  module rewrites in lockstep (RiskTreeKnowledgeBase, QueryServiceLive,
  QueryRequest, AppError, the foladapter specs). register consumes this only as
  a Central binary, so it adopts the rename as a published-release pin bump.

**Why its own release:** the rename touches register's whole import surface. Kept
apart from the fragment-membership API (T-011) so register absorbs one bounded
breaking change per pin bump — a pure mechanical import rewrite here, with no new
API to integrate in the same diff.

**Why not a major version:** pre-1.0 early-semver; the public API is deliberately
not stabilised yet.

**Plan:** `docs/DONE_PLAN-package-rename-fol-to-vql.md` (drafted; preconditions §9
before execution).

**Reference:** `docs/DONE_PLAN-symmetric-value-boundaries.md` §1 (Out of
scope) and §8 Phase 6 (Step 6.1).

---

## ~~T-001 — Tagged type constructors for domain vs value type in the programmatic `TypeCatalog` API~~ ✅ Implemented in `0.7.0-SNAPSHOT`

**Status:** DONE. `DomainType(id)` / `ValueType(id)` ADT implemented in `fol/typed/TypeDefs.scala`.
`TypeCatalog.unsafe(types = Set(DomainType(asset), ValueType(loss)), ...)` — no `domainTypes` parameter.
`catalog.domainTypes` is a derived method. See ADR-014 §1.
---

## T-002 — Named constants: design review and correctness gap

**Status:** ✅ RESOLVED by ADR-015 §4 + Phase 3 of `DONE_PLAN-symmetric-value-boundaries.md` (2026-05-02). `BoundTerm.ConstRef.raw` is now `Any` and inline literals carry the parsed primitive (or consumer-chosen wrapper) produced by the registered `literalValidator`, not `TextLiteral` of the source text. A validator returning `None` produces the new `TypeCheckError.UnparseableConstant(name, sort, sourceText)`. Named constants registered via `catalog.constants` (option (a)/(c) of the original design space) are still treated as a separate path; the design space below is preserved for the historical record.

**Original status (2026-04-03):** DEFERRED.

The `catalog.constants: Map[String, TypeId]` feature is an OCaml-heritage artifact. A named constant bound through `QueryBinder` currently falls into the `catalog.constants.get(name)` branch in `bindTermExpected` and produces `ConstRef(name, expected, TextLiteral(name))` — the raw value is a `TextLiteral` of the source text, which is semantically incorrect for typed consumers expecting a `Long` or `Double` value at evaluation time.

**Why this is deferred and not fixed now:**
- No paper requirement: Fermüller et al. do not define named constants as a query language feature.
- No end-to-end tests cover named constants; only catalog-level schema validation tests exist.
- The correct design is non-trivial and intersects with T-003.

**Design space for a future decision (do not prescribe a solution prematurely):**
- (a) Remove named constants entirely as out-of-scope — `catalog.constants` is deleted; any `Term.Const(c)` that is not an inline literal is a bind error.
- (b) Route named constants through the same `LiteralValue`/validator mechanism as inline literals — the consumer registers a validator that recognises the constant name and returns the appropriate `LiteralValue`.
- (c) A separate named-constant registry where consumers supply the full `Value(sort, raw)` directly, bypassing the validator mechanism.

**Context:** ADR-015 §1 (injection boundary), `vql/typed/QueryBinder.scala` `bindTermExpected` `Term.Const` branch, conversation history 2026-04-03.

---

## T-003 — Typed literal pipeline and function return-type normalizer

**Status:** RESOLVED by ADR-015. An inline literal is a `BoundTerm.LiteralRef`
whose `value` is the carrier its sort's `literalValidator` produced (ADR-015 §4),
and a function result is the carrier its lambda returned. A dispatcher reads
both with `args(i).extract[A]`, which widens numbers (ADR-015 §2), so no
normalizer is needed. `LiteralValue` and its cases no longer exist, and
`TypedFunctionImpl.of` is identity-shaped. The text below records the problem
as it was stated.

A `TypedFunctionImpl.of` combinator pattern was sketched where the consumer lambda returns a native `A` and a `wrap: A => LiteralValue` normalizer converts it, so the framework constructs `Value(resultSort, literalValue)`. This eliminates the two-tier raw world for value-type function results: currently a function lambda can return any `raw` (e.g. a plain `Double` 0.07), while inline literals produce `LiteralValue` variants (`FloatLiteral(0.05)`). Downstream dispatcher lambdas that receive arguments from both sources must handle both raw shapes.

**Why this is deferred and not fixed now:**
- Requires `FolModel` API to be stable first (planned next).
- Requires a design decision on whether the normalizer is part of `MapDispatcher` (registration-time wrapping) or a separate wrapper combinator.
- The `LiteralValue` foundation is now in place (ADR-015, T-002 unresolved), so this can proceed once T-002 and `FolModel` are settled.

**Context:** ADR-015 §1 and Code Smells §4, `MapDispatcherSpec` `rawToDouble` helper (shows the two raw shapes), conversation history 2026-04-03.
---

## T-004 — Domain-returning functions and entity identity representation

**Status:** RESOLVED by `PLAN-node-returning-functions.md` (0.19.0). The tension
below was that a function's result was a closed `LiteralValue`, so a domain
entity had no carrier. ADR-015 replaced that with `Value(sort, raw: Any)` and the
consumer's `Extract[A]`, so the carrier of a domain sort is the consumer's, as it
is for every value in a model's domains. The guard
`TypeCatalogError.FunctionReturnIsDomainType` is removed, and ADR-014 §1 states
that a function may return a domain sort. The use case is register's
`node_id(…)` and `node_named(…)` (register, `docs/dev/plans/PLAN-RISKTRANSFORM.md`
§7.6.12 decision 15). The text below is the record as it stood when deferred.

The function return normalisation plan (T-003 / `PLAN-function-return-normalisation.md`)
scopes `evalFunction` return type to `Either[String, LiteralValue]`. This implicitly
constrains all functions to return `ValueType` sorts — a function declared with a
`DomainType` return (e.g. `ownerOf: Asset → Company`) cannot be expressed as a
`LiteralValue` without re-introducing `Any` or adopting an explicit entity identity
type.

**The core tension:** a `LiteralValue` variant for entity references (`EntityRef(key)`)
would need a key type. Options examined:

- `EntityRef(key: String)` — defeats the purpose; `String` is too permissive and
  reintroduces the untyped-raw smell at a different level
- `EntityRef(key: Int)` — avoids string ambiguity but raises questions about whether
  integer keys are sufficient (security, composites, natural keys from external systems)
- `EntityRef(key: Any)` — directly re-introduces `Any`; rejected

**Why deferred:** no current use case requires a domain-returning function. The
`ownerOf: Asset → Company` pattern does not appear in any planned query model.
The right answer depends on whether integer keys suffice for all anticipated domains,
which requires a concrete use case to evaluate.

**Prerequisite for T-003 implementation:** T-003 must add a catalog-validation guard
(`TypeCatalogError.FunctionReturnIsDomainType`) that rejects domain-returning function
declarations at construction time, making the current scope limitation explicit and
surfacing it as an error rather than silent misbehaviour. This guard is removed when
T-004 is resolved.

**Context:** `PLAN-function-return-normalisation.md` §Q2, `vql/typed/TypeCatalog.scala`
`collectErrors`, conversation history 2026-04-04.

---

## T-005 — `Carrier[A]` GADT for `LiteralRef.value` (deferred from PLAN Phase 5c)

**Status:** Deferred (recorded 2026-05-02 at DONE_PLAN-symmetric-value-boundaries.md
Phase 5b HARD STOP). Re-evaluate when a second literal-walking consumer appears.

**Trigger to re-open:** introduction of any consumer that walks `LiteralRef`
nodes directly without going through `Extract[A]` — e.g. a serializer, a code
generator, a debugger/printer that needs static exhaustivity over carriers.

**Scope:** Replace `BoundTerm.LiteralRef(sourceText, sort, value: Any)` with
`LiteralRef[A](sourceText, sort, carrier: Carrier[A], value: A)`. Add
`sealed trait Carrier[A]` with library givens for `Long`, `Double`, `String`
and a user-extensible registration path. Optionally consolidate
`LiteralParser[A]` / `Extract[A]` / `Carrier[A]` into a single `LiteralType[A]`
super-typeclass.

**Authoritative design:** [ADR-016](ADR-016-carrier-witness-on-symmetric-value-typeclasses.md).

**Implementation sketch:** see `DONE_PLAN-symmetric-value-boundaries.md` §7.3.

---

## T-006 — Retire the untyped evaluation backend

**Status:** ✅ DONE (Phase 0 of
`docs/DONE_PLAN-range-formula-and-satisfying-set.md`, 2026-08-10). The untyped
backend and its demos/tests were deleted per that plan's §4.1 inventory;
ADR-005/008/009/010 are Deprecated. The typed many-sorted backend
(`VagueSemantics.evaluateTyped` → `fol.typed`) is the only evaluation path.
The evaluation context below is preserved for the record.

**Context:** The untyped evaluation backend — `fol.semantics.VagueSemantics.holds`/`evaluate`,
`fol.semantics.RangeExtractor` (`buildPattern` / `DomainExtraction`), and the
`fol.datastore.KnowledgeSource` / `DomainCodec` machinery — has **no production consumer**.
The register project, the only downstream user, evaluates exclusively via the typed
many-sorted backend (`VagueSemantics.evaluateTyped` → `fol.typed.TypedSemantics`,
`QueryBinder` → `BoundQuery`). The untyped path is live only in this engine's own demos
(`examples/VagueSemanticsDemo`, `fol/examples/CyberSecurityExamples`) and its tests. "Used
only by tests and demos" is a dead-code smell.

**Scope to evaluate:**
- (a) Retire the untyped backend and migrate the demos to the typed path; or
- (b) keep it as a documented reference implementation of the pre-typed semantics.
- Range expressiveness (`∧`/`¬`/`∃` in the range) that register may need lands in the
  **typed** path (`TypedSemantics.collectRangeElements`), not in `buildPattern` — so the
  untyped path is not the place that extension would live either.

**Reference:** register `docs/scratch/MITIGATION-PRE-PLANNING.md` §P-4, §P-5.

---

## T-007 — Fresh typed-path demo

**Status:** DONE — `examples.VagueDemo` (`@main`) added in 0.14.0. Runs a plain
query, a compound-range query with closed-world negation, and a `satisfyingSet`
call against the finished API (`TypeCatalog` → `RuntimeModel` → `FolModel` →
`evaluateTyped`). `README.md` links it as the runnable walkthrough.

**Context:** Phase 0 (T-006) deleted the untyped demos
(`examples/VagueSemanticsDemo`, `fol/examples/*`) with no port. The library
currently has no runnable demo of the typed pipeline; `README.md` points at
`VagueSemanticsTypedSpec` as the worked example. A small runnable demo
(`TypeCatalog` → `RuntimeModel` → `FolModel` → `evaluateTyped`, plus a
compound-range and a `satisfyingSet` example) should be added once the range
and satisfying-set features land, so the demo exercises the complete API.

**Why deferred:** Writing it now would demo an API that Phases 3–5 change.
Deferring to post-Phase-5 lets the demo cover formula ranges and
`satisfyingSet` in one pass.

---

## T-008 — Prune dead `QueryError` variants

**Status:** DONE (engine side, 0.14.0) — the 10 variants below were removed from
`vql.error.QueryError`; the 8 live variants remain. No main or test raisers
existed. **Register gate still open:** register's `AppError.scala` `case` arms
and `FolQueryFailureFromQueryErrorSpec.scala` for these 10 must be pruned in the
register pin bump to 0.14.0 (arms catalogued in
`docs/scratch/register-breaking-changes-2026-08-10.md` §5). Do not publish
0.14.0 to Central ahead of that register upgrade.

**Goal:** `vql.error.QueryError` declares 19 variants; **10 are raised by no
main-source code** — dead public surface, much of it generic scaffolding that
predates the current typed pipeline. Remove them so the type honestly reflects
what the engine returns.

**Variants to remove** (zero main raisers as of 2026-08-10):
`LexicalError, QueryStructureError, QuantifierError, ScopeEvaluationError,
UninterpretedSymbolError, TypeMismatchError, ResourceError, ConnectionError,
TimeoutError, ConfigError`.

**Before removing — verify (the earlier-work method):**
1. Re-confirm zero main raisers:
   `grep -rn "QueryError\.<Variant>(" core/src/main` (skip the `case class` def).
   A variant with a surviving raiser stays.
2. Check test-only raisers in this repo and delete/adjust those tests.
3. **Register is the gate.** Register's `AppError.scala` defensively maps **all
   10** variants (`case e: QE.<Variant> => …`), and
   `FolQueryFailureFromQueryErrorSpec.scala` constructs several. Pruning is a
   coordinated breaking change: the corresponding register `case` arms + test
   cases must be removed in the same register upgrade. Exact register
   lines/arms are catalogued in
   `docs/scratch/register-breaking-changes-2026-08-10.md` §5.

**Caveats / not in scope:**
- Breaking change to a published type → changelog note + minor version bump
  (early-semver pre-1.0). Do it in its own release, ideally bundled with the
  register upgrade that already adapts to the 0.11.0 error changes.
- The related smell for `BindError` is **resolved**: it carries
  `List[TypeCheckError]` with a derived `messages: List[String]`, per
  [ADR-023](ADR-023.md). `TypeCheckError` is declared in `vql.error`, and its
  sorts are `TypeId` values from `vql.id`, so the error layer still imports
  nothing from `vql.typed`. `ModelValidationError` carries
  `List[RuntimeModelError]` with a derived `errors: List[String]`.
- Cross-layer / cross-phase error-hierarchy consolidation is a non-goal: it
  would break ADR-004 (foundation must not import vague; this is why
  `parser.ParseError` is foundation-local) and the `vql.error → vql.typed`
  boundary.

**Context:** analysis of 2026-08-10 (after PLAN-range Phase 1). See also
`docs/scratch/register-breaking-changes-2026-08-10.md`.

---

## T-009 — Evaluator short-circuit and dispatcher-error masking under non-total models (investigation)

**Status:** RESOLVED by `PLAN-order-independent-evaluation` (ADR-025). A
dispatcher refusal is an unknown truth value under Kleene's strong
three-valued logic, so a formula fails only when the refusal could change its
result. Surfaced by the Phase 3 complex review (2026-08-10,
`DONE_PLAN-range-formula-and-satisfying-set.md`).

**Observation:** `TypedSemantics.evalFormula` short-circuits `And`/`Or`/`Imp`
and the `∀`/`∃` folds. When a dispatcher raises `Left(EvaluationError)` for some
atom or binding, whether that error surfaces depends on whether short-circuiting
reaches it:
- In `And(p, q)` the error on `q(d)` is masked when `p(d)` is false — driven by a
  model value, so deterministic per `(model, element)`: the same model always
  yields the same result. Not a cross-client discrepancy.
- In an inner quantifier `∃a . r(x, a)`, whether an erroring binding of `a`
  surfaces depends on the iteration order of `a`'s domain (`domain.toList`, i.e.
  `Set` order) — a non-semantic detail. Deterministic and cross-platform stable
  for content-`hashCode` carriers (`String`/`Long`/`Double`, all register uses);
  an identity-`hashCode` carrier would make it order-unstable (shared root cause
  with [T-010]).

**Why it is not a bug today:** every range/scope predicate register uses is
total (error-free) over the active domain, and its carriers are content-hashed.
The set-algebra reading of a range formula is exact precisely on total models.

**To investigate:** whether to add an "error-strict" evaluation mode that
surfaces any dispatcher error regardless of short-circuit (making a non-total
model a hard failure rather than a data- or order-dependent one), or to keep the
current short-circuit contract and document range/scope-predicate totality as a
precondition. ADR-017 §7 records the current behavior; this task decides whether
to change it.

**Context:** Phase 3 complex review findings 3 and 4;
`vql/typed/TypedSemantics.scala` `evalFormula`. See also T-010.

---

## T-010 — HDR sample subset determinism depends on `Set` iteration order (investigation, low priority)

**Status:** RESOLVED by `PLAN-order-independent-evaluation` (ADR-025). Each
domain holds its elements in an order the consumer declares through
`OrderedDomain.of`, and the sampler selects by position in that order.

**Observation:** `HDRSampler.sample` builds `population.toArray` and runs a
partial Fisher-Yates shuffle with the deterministic HDR PRNG. The PRNG is
reproducible, but the array is materialised in `Set` iteration order, so the
*selected subset* is reproducible only when the element `hashCode` is
content-based. With a `Value.raw` carrier using identity `hashCode`, two runs on
identical inputs can select different subsets — contradicting `HDRSampler`'s
scaladoc ("reproducible … across all platforms") and ADR-003's cross-platform
reproducibility guarantee.

**Why low priority:** the only sampled path is scope estimation under non-exact
`SamplingParams`, which no current consumer uses; and the carriers in use
(`String`/`Long`/`Double`) are content-hashed, so the guarantee holds for them.
It bites only a future consumer that both samples and uses an identity-`hashCode`
carrier.

**To investigate / fix:** impose a stable total order on the population before
`toArray` (e.g. sort by a stable key derived from `Value`), or document and
enforce a hard precondition that sampled carriers have content-based `hashCode`.
Shared root cause with T-009.

**Context:** Phase 3 complex review finding 5; `vql/sampling/HDRSampler.scala`
`sample`/`toArray`; ADR-003 (reproducibility claim). See also T-009.

---

## T-011 — Fragment-membership API (register-facing, targeting 0.12.0)

**Status:** DONE — shipped in 0.12.0 (2026-08-12). `vql.fragment`
(`Fragment`, `FragmentViolation`, `FragmentCheck`) is in main with unit and
parse-through tests; both fragments (`Targeting`, `Screening(k)`) ship.
[ADR-018](ADR-018.md) records the design (Accepted 2026-08-12);
[DONE_PLAN-fragment-membership-api.md](archive/plans/DONE_PLAN-fragment-membership-api.md) is the plan.
Bundles as the additive (non-breaking) Central release **0.12.0**, ahead of the
T-000 package rename (0.13.1).
The contract and rulings below are retained as the specification of the shipped
code.

**Why it exists:** register's write-path validation
(`PLAN-RISKTRANSFORM.md` §8.4-3, ruled 2026-08-10) needs to reject, at its HTTP
boundary, any formula outside a declared fragment before that formula reaches
typed bind. The check belongs on the engine's parse tree, not in register.

**Contract (from register §8.4-3):**
- A structural membership test over a parsed `Formula[FOL]` — the inert parse
  tree `FOLParser.parse` returns as `Either[parser.ParseError, Formula[FOL]]`.
  Runs on the parse tree only, before any typed bind. Does not reshape or fork
  the parser.
- One implementation, two fragment specs:
  - **targeting**: no quantifier nodes, no function-application terms;
  - **screening**: quantifier depth ≤ k.
- **Structural / sort-agnostic** — embeds no sort logic. register enforces its
  sort rule (P-1) separately at bind time. Pre-M3 the targeting fragment simply
  admits no quantifiers; at M3 the bind-time sort rule takes over and this
  machinery is unchanged.
- The return value carries **which fragment rule was violated**, not a bare
  boolean, so register can emit a specific 400.

**Why here, not a restricted parser entry point:** the Harrison-port parser core
is preserved verbatim (ADR-007, characteristics C1–C13); a restricted parser
would fork that protected core for no gain. A membership test on the parse tree
accepts exactly the same string set, and rejecting before typed bind keeps the
"reject at the language boundary" property intact.

**Proposed home + name** (engine's call; register left name and fragment-spec
shape open): `fol.fragment.FragmentCheck` — a new sibling package of `fol.typed`.
It walks a foundation `Formula[FOL]` and needs no `TypeCatalog`, so it stays
independent of the typed machinery it sits beside. Alternative considered:
place it directly in `fol.typed`.

**Proposed shape:**
```scala
package fol.fragment

enum Fragment:
  case Targeting                            // no quantifiers, no function-application terms
  case Screening(maxQuantifierDepth: Int)   // quantifier depth ≤ k

enum FragmentViolation:
  case QuantifierNotAllowed                          // targeting: a Forall/Exists node is present
  case FunctionApplicationNotAllowed(function: String) // targeting: a Term.Fn is present
  case QuantifierDepthExceeded(limit: Int, found: Int) // screening: depth > k

object FragmentCheck:
  /** Right(()) iff `formula` lies in `fragment`; Left carries the first
    * violated rule. */
  def check(formula: Formula[FOL], fragment: Fragment): Either[FragmentViolation, Unit]
```

**Feasibility of "which rule was violated": confirmed.** The parse tree carries
every structural fact the two specs need:
- quantifier nodes = `Formula.Forall` / `Formula.Exists`;
- function-application terms = `Term.Fn` (distinct from `Term.Var` and
  `Term.Const`; inline literals parse to `Term.Const`, so the targeting fragment
  admits variables and literals and rejects only `Fn`);
- quantifier depth = nesting depth of `Forall` / `Exists`.

`FragmentViolation` names the specific rule, which register maps to a specific
400. The `Either` return with a typed error mirrors `TypeCheckError` (the
house style).

**Return granularity — RULED (user, 2026-08-11):** first violation. `check`
returns `Either[FragmentViolation, Unit]`, `Left` carrying the first violated
rule. Membership is yes/no-with-reason; a single reason is enough for register's
400. A future `Either[List[FragmentViolation], Unit]` (all offending nodes) is a
strictly additive widening if register later wants it — not carried now.

**Fragment scope for 0.12.0 — RULED (user, 2026-08-12):** ship both fragments
(`Targeting` and `Screening(k)`) in 0.12.0, not targeting-only.

**Depth-counting convention — RULED (user, 2026-08-12):** maximum nesting depth
(quantifier rank), 0-indexed. `Screening(k)` admits a formula when the largest
number of quantifier nodes (`Forall` / `Exists`) on any single root-to-leaf path
is ≤ `k`; side-by-side quantifiers do not add up, only nesting does. So
`Screening(0)` admits no quantifiers (identical to targeting's quantifier rule),
`Screening(1)` admits one level of nesting, and `∃` inside `∃` needs
`Screening(2)`. This is the cost-relevant quantity (each nesting level multiplies
domain enumeration) and matches the standard meaning of the API word "depth". A
total-quantifier-count budget, if register ever needs one, is a separate named
fragment added additively — not this one.

**Fixed parse-tree facts register absorbs (not choices):**
- **`Term.Const` vs `Term.Fn`.** `FOLParser.parse` emits inline literals
  (`42`, `"IT Risk"`, const-named bare identifiers) as `Term.Const`, and
  everything applicative — `f(args)`, nullary `f()`, unary minus `-x`, and the
  arithmetic operators `+ - * / ^ ::` — as `Term.Fn`. "No function-application
  terms" therefore means "no `Term.Fn` node anywhere in the formula's terms":
  the targeting fragment admits variables and literals and rejects every `Fn`,
  including arithmetic operators. This is the engine's fixed representation;
  register consumes it, it is not a knob register sets.
- **Bare formula, not `ParsedQuery`.** The check is over a `Formula[FOL]` from
  `FOLParser.parse` — register's write-path formula validation — not the
  vague-query (`VagueQueryParser` → `ParsedQuery`) path. Consistent with §8.4-3.

**Implemented under [DONE_PLAN-fragment-membership-api.md](archive/plans/DONE_PLAN-fragment-membership-api.md)
and [ADR-018](ADR-018.md).** The code in `vql.fragment` follows the shape above:
first-violation `Either[FragmentViolation, Unit]`, pre-order left-to-right
traversal, `Term.Const`/`Term.Var` admitted and every `Term.Fn` rejected by
`Targeting`, and 0-indexed quantifier-rank depth for `Screening(k)`. Shipped in
0.12.0 (ADR-018 accepted 2026-08-12).

---

## T-012 — First-class literal type tags in the grammar (node-name vs id, generalisable)

**Status:** RESOLVED. Register's actual need is already met by domain-returning
functions. The concrete driver (register's
need to force a query author to state whether a quoted literal names a tree node
or is a node id) is met instead by **register-side domain-returning functions over
dedicated literal sorts**, entirely within the existing position-decides-sort
binding — no grammar change. Register declares `node_id: (NodeIdLiteral) -> Node`
and `node_named: (NodeNameLiteral) -> Node` (register,
`docs/dev/plans/PLAN-RISKTRANSFORM.md` §7.6.12 decision 15). Each function's
argument sort carries a single-purpose validator, so the function name states the
literal's kind and nothing guesses. Engine 0.19.0 admits such functions
(T-004). This item
records the more general alternative — author-declared literal kinds in the
grammar — for when tagged literals are wanted across many sorts rather than being
handled per-predicate as register does for nodes alone.

**Problem it addresses:** today a quoted literal carries no type tag. Its sort is
decided entirely by the parameter position it occupies — `bindTermExpected` runs
the single `literalValidator` registered for the expected sort. So two literals
that should mean different things — a node id versus a node name — are
indistinguishable to the language whenever they can occupy the same position; the
only disambiguation available within a single position is inside one validator
that guesses. Register sidesteps this by not letting the two kinds share a
position — it narrowed the structural `Node` sort's validator to name-only and
routed ids through a separate `has_id` predicate / `NodeIdLiteral` sort — but that
is a per-predicate workaround, not a general facility: there is still nowhere in
the grammar for the author to declare the intended kind of a literal.

**What this item is:** add a literal-kind tag to the language itself — e.g.
`name"IT Risk"` versus `id"01BX…"` (prefixed string literals), or an equivalent
sigil — so the author states the kind at the literal and the type-checker
enforces it. Unlike the T-004 function approach, this generalises: any sort could
carry explicitly-tagged literal forms, not just nodes.

**Blast radius (why it is a language change, not a consumer change):**
- **Lexer / `Token`** — a new lexeme for the tag (a prefix on `StringLit`, or a
  new token).
- **`Term` AST** — `Term.Const(name)` gains a kind, or a new tagged-literal
  variant. This is a core node the parser, binder, printer, semantics, and
  fragment check all pattern-match on.
- **Parser** — emit the kind.
- **`QueryBinder.bindTermExpected`** — select the resolver by (expected sort,
  kind) rather than expected sort alone.
- **`TypeCatalog` public API** — `literalValidators` keyed by sort *and* kind;
  ripples to `apply` / `unsafe` / `collectErrors` and every consumer (register).
- **`TypeCheckError`** — a new case for a kind with no validator / a kind
  mismatch.
- **`FOLPrinter`** — round-trip the tag.
- Wide test surface across all the above.
- **Release:** a breaking Central release (early-semver minor, pre-1.0),
  coordinated with register's pin bump.

**Why deferred, not done now:** the immediate node/id disambiguation is already
solved register-side with no grammar change — the `node_id` / `node_named`
functions over dedicated `NodeIdLiteral` / `NodeNameLiteral` sorts, each sort's
validator single-purpose. First-class tagged literals are worth their
cross-cutting cost only if tagged literals are wanted broadly across sorts, which
no current use case needs. Re-open when a second sort needs author-declared
literal kinds and the per-function approach stops scaling.

**Context:** register node-name-vs-id explicit-typing analysis (2026-08-24);
`vql/typed/QueryBinder.scala` `bindTermExpected`, `logic/Term.scala`,
`vql/typed/TypeCatalog.scala`. Alternative taken: register-side domain-returning
functions (`node_id` / `node_named`, T-004) over dedicated literal sorts,
disambiguating by the function's argument sort at bind time — not a grammar
change (this item).

## T-013 — Layer 4 rows that name register's refusal records

**Status:** RESOLVED. Both rows in `.claude/skills/vql-adr-constraints/SKILL.md`
name what register holds now.

register now consumes 0.18.0's typed refusals. Two rows of Layer 4 in
`.claude/skills/vql-adr-constraints/SKILL.md` describe register as it was
before that:

- **The ADR-023 §2 row** says register's refusal table names `UnknownReferences`
  and decides it by reading `TypeCheckError.UnparseableConstant.sort` against its
  own sort names. register's ADR-028 appendix §5 table now has three cases:
  `Unparseable`, `Unbound` and `AnswerVariablesNotSupported`. The dependency is
  the same field, read another way. `BindProblem.namesAbsentNode` reads
  `UnparseableConstant`'s sort through `QuerySort.fromSymbol`, and the code is
  `UNKNOWN_REFERENCE` when every bind problem names a node the tree does not
  hold. Every other `Unbound` is `BIND_FAILED`.
- **The ADR-022 §2, §3 row** names "the section … which step 5.7 of register's
  `PLAN-UES-UNIFIED-ERROR-SHAPE.md` adds". That section exists now as register's
  ADR-035 §5, "What of the Caller's Query Text a Refusal May Carry". Its
  reconciliation with register's ADR-029 is written under a heading in each
  record.

**Scope:** rewrite both rows to name what register holds now. No engine code
changes.

## T-014 — A token and parenthesis bound checked before the formula parser

**Status:** RESOLVED by `PLAN-parse-depth-bound` (ADR-024).

Three recursions take stack frames in proportion to the input, and none is
bounded:

- `Lexer.lex` builds `tok :: lex(rest)`, one frame per token, and `lexwhile`
  takes one frame per character of a run. A chain of 3 000 `p(x)` atoms joined
  by `\/` overflows inside the lexer, before parsing starts.
- On every `(`, `parseAtomicFormula` first tries the infix-atom parser. That
  parses the whole bracket as a term through the six operator levels of
  `parseTerm`, about 20 frames per parenthesis, and repeats at each level.
- Every consumer of the parsed tree recurses once per level, and a chain of
  `n` connectives parses into a tree `n` levels deep. On a 1 MiB stack
  `FragmentCheck.check` overflows on a chain of 1 280 atoms in an interpreted
  JVM, and `toString` overflows on 3 000.

The overflow point moves with the JIT state and the JDK. On a 1 MiB stack,
register's console overflowed at 260 parentheses around one atom and at a
200-atom chain. A warm JVM in this repository parsed 446 parentheses and 1 406
atoms. Scala.js is unmeasured.

`StackOverflowError` is a `VirtualMachineError`, so it is not caught as a parse
refusal. Inside a ZIO effect under the default runtime it is fatal, and the
process exits with status 255. `VagueQueryParser` calls the same
`FormulaParser.parse`, so a screening query reaches it too.

**Scope:** `Lexer.lex` and `lexwhile` become iterative, so lexing uses constant
stack. Before parsing, `FOLParser.parseWithLexer` and `VagueQueryParser.parse`
make one pass over the token list. The pass counts the operator tokens and
quantified variables, and tracks the parenthesis depth, `Token.LParen` up and
`Token.RParen` down. At the first token past either limit, `parse` returns a
typed `ParseError` that names the limit crossed, with an unknown position, and
the parser does not run. That count bounds every recursion that does not go
through parentheses, and the depth of the finished tree. The parenthesis depth bounds the term-parser path.
No combinator changes. The iterative lexer departs from ADR-007 C10, "`lexwhile`
accumulates via recursive prepend", and ADR-007 is amended to record it. The
two limits are named constants, set below the worst case measured on both
platforms in an interpreted run, across the parser, the binder,
`FragmentCheck`, the evaluator and the printer. A realistic register predicate
of 85 nodes is about 850 tokens and two parentheses deep.

**Context:** register PLAN-RISKTRANSFORM §7.6.12 decision 20, the length bound
of a stored targeting predicate, ruled at 4 096 characters. Register's figures
were measured in its `commonJVM/console` against 0.18.0 on JDK 21.
`core/src/main/scala/parser/` and `core/src/main/scala/lexer/` are unchanged
from `v0.18.0` to `v0.19.0`.

---

## T-015 — An argument list is outside the nesting bound and overflows a native-image stack

**Status:** RESOLVED in 0.24.0. `NestingBound.check` counts every
`Token.Comma` and refuses a text with more than `NestingBound.MaxCommas`,
which is 42, as `NestingFailure.TooManyCommas(42)` (ADR-024 §3, §4). An
argument list then holds at most 43 arguments. The user chose 42 as the comma
count of the largest realistic list, named in "Scope" below. `parseList` is
unchanged. What follows is the item as it stood.

`NestingBound.check` counted parentheses, operator tokens and quantified
variables. It did not count `Token.Comma`. `parseList` in
`parser/Combinators.scala` composes one closure per argument and then calls
through all of them, so its stack depth is the argument count.

`PLAN-parse-depth-bound` §4.2 left the list unbounded on this ground: "A list
that long holds 12 000 tokens, which register's 4 096-character bound already
excludes." Its §4.3 measured 4 324 arguments on a 1 MiB interpreted JVM thread.

Measured on 2026-11-16 against register's server image at 0.22.0, a GraalVM
native image built `--static --libc=musl` with no stack size set, with engine
0.20.0: a targeting predicate `p(x,x,…)` of 1 536 arguments parses, and one of
1 792 arguments, which is 3 586 characters, throws `StackOverflowError` at
`parser.Combinators$.parseList` (`Combinators.scala` line 106). The process
exits. The same image parses 256 negations and a 257-atom chain, which are the
limits of ADR-024.

So register's length bound does not exclude the overflow on that platform.

**Ruled for register (user, 2026-11-16):** register bounds a targeting source
and a query text at 2 048 characters, and keeps that bound after this item
lands. The engine bounds the arguments as well, so that each bound alone stops
the overflow. The engine's limit is the most a 2 048-character text can hold:
`p(x,x,…)` with 1 023 arguments, which is 1 022 commas. That is under the 1 536
arguments measured to parse on the native image.

**Scope:** the pre-parse pass counts `Token.Comma` and refuses a text past the
limit, as it refuses one past the parenthesis and operator limits. The other
remedy stays open to this repository's plan as an addition: `parseList`
accumulating its list without composing closures, which ADR-007's verbatim port
of the combinators has to allow. Register's largest predicate under its bound
picks 42 nodes by identifier, which is 42 commas and 41 operators.

**Context:** register PLAN-RISKTRANSFORM, the security review of milestone M4,
finding 1.

---

## T-016 — A knowledge base can answer a predicate's whole satisfying set

**Status:** CLOSED (superseded) by `docs/PLAN-predicate-satisfying-set.md`,
which is proposed and not implemented.

`TypedSemantics.satisfyingSet` walks the free variable's domain and evaluates
the formula once per element, calling the dispatcher's `evalPredicate` once per
atom per element. Its cost is the domain size times the atom count.

Measured on 2026-11-16 for register's mitigation targeting. On the JVM, engine
0.21.0 evaluates 257 true atoms joined by `/\` over 10 000 elements in about
80 ms. Register's native server image, engine 0.20.0, resolves at about 210 ns
per atom per element. At register's bounds, 1 000 predicates of about 186 atoms
over 10 000 nodes, one resolution extrapolates to about 6.5 minutes.

Many predicates a knowledge base serves are answered from an index as a whole
set: every value standing in the relation to a fixed argument. Register's
`descendant_of(x, P)` is the subtree under `P`. A formula over such atoms is
then set algebra: `/\` is intersection, `\/` is union, `~` is the complement
in the domain.

**Scope:**

- `RuntimeDispatcher` gains an optional question. Given a predicate name, the
  fixed arguments and one open position, it answers the set of values of the
  open position that satisfy it, or declines. Declining is the default, so a
  dispatcher that does not answer keeps today's behaviour.
- `satisfyingSet` evaluates a subformula as set algebra when every atom in it
  is answered as a set. It falls back to per-element evaluation for the rest,
  under the same Kleene semantics: a dispatcher refusal is an unknown truth
  value, so a set answer must be exact or the dispatcher declines.
- The law a dispatcher must keep, stated in the engine's documentation and
  testable by every consumer: the set it answers equals the domain filtered by
  its own `evalPredicate`.

The question names only engine types (`SymbolName`, `Value`), so any knowledge
base may answer it.

**Plan:** `docs/PLAN-predicate-satisfying-set.md`.

**Context:** register PLAN-TARGETING-SET-EVALUATION, which consumes the release
carrying this item.

---

## T-017 — A dispatcher refusal from `Extract` quotes the carrier's class and value

**Status:** RESOLVED. The text stays and is documented as log-only.

When a sort is wired to the wrong carrier, `Extract` refuses with a sentence
built by `describe` in `vql/typed/Extract.scala`:

```scala
private def describe(a: Any): String =
  if a == null then "null" else s"${a.getClass.getSimpleName}($a)"
```

The sentence holds the carrier's JVM class name and its `toString`. A consumer
that forwards the dispatcher's refusal text then shows an internal class name
and whatever the carrier's `toString` prints. Register does not forward
backend text (register ADR-035 §3), so register is not exposed.

Ruled: the text stays, because the class name and the printed value are what
a developer needs to find the wrong wiring. The engine documents that the text
is for the consumer's log only. `docs/Architecture.md`, "Symbol resolution",
states it, and so does the scaladoc of `Extract` and of
`EvaluationFailure.PredicateRefused` and `FunctionRefused`.

**Context:** the security review of 0.24.0, observation on `Extract.describe`.

---

## T-018 — The supply-chain policy says nothing on packages installed on the runner

**Status:** CLOSED (superseded) by `docs/PLAN-open-review-items.md`, §2, which
is a draft and not implemented.

Two workflows install distribution packages on the GitHub runner:
`ci-build.yml` runs `apt-get install -y jq gpg zip`, and `release.yml` runs
`apt-get install -y jq unzip`. `vql-supply-chain` governs sbt libraries, sbt
plugins and GitHub Actions. It has no rule for these packages: no pin, no
cooldown, no trust statement. `ci-build.yml` holds the signing key while those
packages are installed.

Ruled: a package installed on the runner is pinned by hash where that is
technically possible, and by exact version where it is not.

What remains to settle is the mechanism. Both workflows run on
`ubuntu-latest`, a label that moves from one Ubuntu release to the next, so a
package version can only be pinned once the runner is pinned to one release.
`apt-get install` has no hash argument. A hash pin means downloading each
`.deb` at an exact version, checking its SHA-256 against a value held in the
workflow, and installing the checked file. If the runner image already carries
`jq`, `gpg`, `zip` and `unzip`, the install steps can go, and nothing is left
to pin.

**Context:** the security review of 0.24.0, the supply-chain pass.

---

## T-019 — `adaptiveEstimate` reports a fixed-size interval after choosing its own size

**Status:** CLOSED (superseded) by `docs/PLAN-open-review-items.md`, §3, which
is a draft and not implemented. Its §3.1 derives that the first sample always
meets ε, so the refinement loop never runs and the shortfall recorded below
does not occur.

`ProportionEstimator.adaptiveEstimate` in
`core/src/main/scala/vql/sampling/ProportionEstimator.scala` draws a sample,
computes its interval, and stops when the interval's half-width is at most ε.
Otherwise it grows the sample by half and looks again, up to `maxIterations`
times. It returns the last interval, computed as if that sample size had been
fixed before any element was read.

A Wilson interval at level α covers the true share with probability 1 − α when
the sample size does not depend on the data. Here it does: the half-width is
`z × sqrt(p̂(1 − p̂)/n)` to first order, so a sample whose share happens to lie
far from 1/2 stops earlier. The returned interval then covers the true share
less often than 1 − α. The size of the shortfall is not measured.

No code in `core/src/main` calls the function. The typed pipeline computes one
sample size before it reads an element. One test in `SamplingSpec` calls it.
Register does not call it.

**What a plan has to decide:**

- **Keep it and correct the level.** Each look uses the level
  `α / (maxIterations + 1)`, so the looks together stay within α. The intervals
  get wider and the function keeps its signature.
- **Keep it and fix the size first.** A first sample estimates the share, the
  final size is computed from that estimate, and only the final sample's
  interval is reported. This is two-stage sampling, and it changes which
  elements are read.
- **Remove it.** No caller exists, and the pipeline's sample size already
  meets ε for every share, because it is computed for the share 1/2.

**Context:** the complex review of 0.24.0, the pass over the sampled path.

---

## T-020 — A `Double` in a printed text reads differently on the JVM and on Scala.js

**Status:** CLOSED (superseded) by `docs/PLAN-open-review-items.md`, §4, which
is a draft and not implemented.

`Quantifier.prettyPrint` in `core/src/main/scala/vql/quantifier/Quantifier.scala`
writes the tolerance with `Double`'s `toString`:
`s"Q[≥]^{$k/$n}[tol=$tol]"`. On the JVM a tolerance of 0 prints as `0.0`. On
Scala.js a whole-valued `Double` prints without a fraction, so it prints as
`0`. `VagueQueryResult.summary` prints the quantifier through `prettyPrint`
and differs in the same way. The two builds also differ for a very small
value: the JVM prints `1.0E-7` and Scala.js `1e-7`.

The same holds wherever the engine interpolates a `Double` into a message,
such as the tolerance of `ParseRefusal.ToleranceOutOfRange`.

Register calls neither `prettyPrint` nor `summary`.

**What a plan has to decide:** whether a printed `Double` must read alike on
both builds, and by which rule. One function that writes a `Double` for a
text, used at every such site, would be the place for that rule.

**Context:** the review fixes of 0.24.0. The `summary` test met the
difference on a quantifier with tolerance 0.

---

## T-021 — A consumer's `ConstRef` pattern written against a `String` name

**Status:** OPEN. A suggested follow-up for the consumer. No engine change is
proposed.

Since 0.24.0, `BoundTerm.ConstRef.name` is a `lexer.LiteralText`, which
`core/src/main/scala/lexer/TokenText.scala` declares as
`opaque type LiteralText = String`. Register's `MitigationSelectionScan`, in
register's
`modules/server/src/main/scala/com/risquanter/register/services/QueryServiceLive.scala`,
matches the field against a `String`:

```scala
case BoundTerm.ConstRef(ValuationBasis.Inherent.symbol, _) => Set(MitigationSelection.Inherent)
case BoundTerm.ConstRef(ValuationBasis.Residual.symbol, _) => Set(MitigationSelection.Residual)
```

`ValuationBasis.symbol` is a `String`. A stable-identifier pattern compares
with `==`, and at run time a `LiteralText` is a `String`, so the match probably
compiles and still matches. That is not verified. If it compiles and fails to
match, the scan returns no selection for `"inherent"` and `"residual"`, and
evaluation is refused for want of a precomputed result, with no compile error.

**Suggested follow-up for the consumer:** when register bumps its pin to
0.24.0, check that the two arms compile and match: a test that scans a bound
`p95(x, "inherent")` and expects `MitigationSelection.Inherent`. Writing the
comparison as a guard on `name.value` removes the question.

**Context:** the review of the 0.24.0 changelog against register's call sites.

---

## T-022 — Two formula trees declare the same ten cases

**Status:** OPEN. A question to answer before any change. No change is
proposed.

`core/src/main/scala/logic/Formula.scala` declares `enum Formula[+A]` with the
cases `False`, `True`, `Atom`, `Not`, `And`, `Or`, `Imp`, `Iff`, `Forall` and
`Exists`. `core/src/main/scala/vql/typed/BoundQuery.scala` declares
`enum BoundFormula` with the same ten cases. They differ in two places:

- `Formula.Atom` holds a value of the type parameter `A`, and
  `BoundFormula.Atom` holds a `BoundAtom`.
- `Formula.Forall` and `Formula.Exists` hold the variable as a `String`, with
  constructors that are `private[logic]`. `BoundFormula.Forall` and
  `BoundFormula.Exists` hold a `BoundVar`, which carries the variable's sort.

Every job over a formula is therefore written once for each tree it serves.
`grep -rln "case Iff\|Iff(" core/src/main/scala` names the files that hold such
a recursion: `logic/FOLUtil.scala`, `printer/FOLPrinter.scala`,
`semantics/FOLSemantics.scala`, `vql/fragment/FragmentCheck.scala`,
`vql/typed/QueryBinder.scala` and `vql/typed/TypedSemantics.scala`.

**What to check:**

1. Why both trees exist. Read ADR-001 §3, which defines the typed intermediate
   language, and ADR-004, which forbids the foundation packages from importing
   `vql.*`. State which sentence of which record requires a second tree, or
   that none does.
2. Whether the second tree is something left to clean up after the refactorings
   that introduced the typed intermediate language. `Formula[BoundAtom]` would
   reuse the foundation tree for the connectives. The quantifier cases are the
   obstacle, because the foundation tree holds a variable as a `String` and
   the bound tree needs its sort.
3. Whether a third parameter on the variable position, or a fold shared by the
   two trees, removes the duplicated recursions without merging the types.

**Where the answer goes:** this entry. A merge of the two trees needs a ruling
and a plan of its own.

**Context:** the session of 2026-12-17 that compared the two trees while
extending the global design checks.

---

## T-023 — `Interpretation.combine` claims a monoid identity that cannot be built

**Status:** OPEN. A check, then a comment fix or a code fix.

`core/src/main/scala/semantics/FOLSemantics.scala` carries this comment on
`Interpretation.combine`:

```scala
   * Combine two interpretations: union domains, merge maps (right-biased).
   *
   * Monoid laws hold by construction: identity — combine with empty maps/set associativity — Map.++
   * and Set.++ are associative
```

A monoid is an associative operation with a neutral element. The neutral
element of this `combine` would be an interpretation with an empty domain and
empty maps. `Domain` in the same file refuses it:

```scala
  require(elements.nonEmpty, "Domain must be non-empty")
```

So no identity value can be built. The operation is associative and has no
neutral element. That is a semigroup, and a fold over an empty collection of
interpretations has no answer.

**What to check:**

1. Whether any caller folds a collection of interpretations that can be empty.
   `grep -rn "\.combine(" core/src` lists the callers.
2. The fourth argument. The maps are merged with the right operand winning,
   and the fallback is consulted with the left operand first. State whether
   that difference is intended, and pin it with a test or remove it.
3. The associativity claim for the fallback, with three interpretations whose
   fallbacks answer the same name differently.

**The straightforward fix, if check 1 finds no empty fold:** the comment says
what holds, which is associativity, and names the non-empty domain as the
reason there is no identity.

**Context:** the session of 2026-12-17, structure check of the global skill
`algebraic-structure`, row "Aggregation", input "the empty input".

---

## T-024 — `QueryBinder.bind` returns a list of errors and is written with `for`

**Status:** OPEN. A structure check to run. No change is proposed until it has
been run.

`core/src/main/scala/vql/typed/QueryBinder.scala`:

```scala
  def bind(query: ParsedQuery, catalog: TypeCatalog): Either[List[TypeCheckError], BoundQuery] =
    for
      rangeResult <- bindFormula(query.range, Map.empty, catalog)
      (boundRange, envAfterRange) = rangeResult
      quantifiedVarSort <- envAfterRange
        .get(query.variable)
        .toRight(List(TypeCheckError.UnconstrainedVar(query.variable)))
      _                 <- Either.cond(
                             catalog.domainTypes.contains(quantifiedVarSort),
                             (),
                             List(TypeCheckError.TypeNotQuantifiable(quantifiedVarSort)),
                           )
      scopeResult       <- bindFormula(query.scope, envAfterRange, catalog)
```

The result type holds a list of errors, which commits the function to
reporting every error. A `for` over `Either` stops at the first `Left`. The
structure check asks which of the two the job needs at each step.

`.claude/skills/vql-algebraic-structure/SKILL.md` records two facts that bear
on the answer. `QueryBinder.both` accumulates the errors of the two sides of a
connective (ADR-020). The steps that thread the environment are "sequencing by
ruling: accumulation there reports errors the first one caused (ADR-020)". The
scope is bound against `envAfterRange`, so it reads the result of the range
step.

**What to check:**

1. Read `bind` and `bindFormula` to their last line, and ADR-020 in full.
2. For each `<-` in `bind`, state whether the step reads the result of the
   step before. A step that does is sequencing and stays. A step that does not
   is a validation written as sequencing, and the outcome is a recast.
3. The step that refuses a sort that is not quantifiable reads only
   `quantifiedVarSort`. The scope step does not read its result. State whether
   a query with a sort that is not quantifiable and an error in its scope
   should report both.
4. Whether a test pins the number of errors reported for a query with one
   error in its range and one in its scope.

**Context:** the session of 2026-12-17, structure check of the global skill
`algebraic-structure`, row "Validation", input "a second failing check".
