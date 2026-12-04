# Vague Quantifiers: Theory and Paper Mapping

Reference document mapping the mathematical framework from
Fermüller et al. (2016) to the vql-engine implementation.

For architecture and code organization, see [Architecture.md](Architecture.md).  
For evaluation pipeline details, see [ADR-001](ADR-001.md).

---

## Theoretical Background

### Definition 1: Vague Quantifier (Paper §2.1)

A vague quantifier `Q[op]^{k/n}` consists of:

- **Operator** `op ∈ {~, ≥, ≤}`:
  - `~` (about): Proportion ≈ k/n
  - `≥` (at least): Proportion ≥ k/n
  - `≤` (at most): Proportion ≤ k/n
- **Threshold** `k/n`: Target proportion (e.g., 3/4 = 75%)
- **Tolerance** `ε`: Allowed deviation (default 0.1 = 10%)

### Definition 2: Vague Query (Paper §2.2)

A vague query has the form:

```
Q[op]^{k/n} x (R(x, y'), φ(x, y))(y)
```

Where:
- `Q[op]^{k/n}`: Vague quantifier
- `x`: Quantified variable (bound)
- `R(x, y')`: **Range formula** — defines domain D_R (a full FOL formula)
- `φ(x, y)`: **Scope formula** — condition to check
- `(y)`: **Answer variables** (optional)

### Semantics (Paper §2.3)

Given a knowledge base KB and answer tuple c:

1. **Extract range**: D_R = {d | KB ⊨ R(d, c)}
2. **Select sample**: S ⊆ D_R (or S = D_R for exact evaluation)
3. **Calculate proportion**: Prop_D(S, φ) = |{s ∈ S | KB ⊨ φ(s, c)}| / |S|
4. **Check quantifier**:
   - About: |Prop_D - k/n| ≤ ε
   - AtLeast: Prop_D ≥ k/n - ε
   - AtMost: Prop_D ≤ k/n + ε

### Query Types

- **Boolean query**: No answer variables → returns satisfied/unsatisfied
  - `Q[≥]^{3/4} x (country(x), large(x))`
- **Unary query**: One answer variable → returns satisfying tuples
  - `Q[~]^{1/2} x (capital(x, y), large(x))(y)`

---

## Query Syntax

### Structure

```
Q[operator]^{k/n}[tolerance] variable (range, scope)(answer_vars)
```

| Component | Form | Example |
|---|---|---|
| Quantifier | `Q[op]^{k/n}[tol]` | `Q[>=]^{3/4}`, `Q[~]^{1/2}[0.05]` |
| Variable | identifier | `x` |
| Range | FOL formula | `country(x)`, `server(x) /\ ~patched(x)` |
| Scope | FOL formula | `large(x)`, `exists r . (has_risk(x, r) /\ critical(r))` |
| Answer vars | `(y)` or `(y1, y2)` | Optional |
| Literal | a number bare, text in quotes; each literal sort takes one kind (ADR-026) | `42`, `0.05`, `"IT Risk"` |

### Operators

| Category | Symbols | Availability |
|---|---|---|
| Quantifier | `~`, `~#`, `>=`, `≥`, `<=`, `≤` | Always |
| Logical | `/\` (and), `\/` (or), `~` (not), `==>` (implies), `<=>` (iff) | Always |
| Quantifiers | `forall x . P(x)`, `exists x . P(x)` | Always |
| Comparison | `=`, `<`, `<=`, `>`, `>=` | Requires dispatcher support |
| Arithmetic | `+`, `-`, `*`, `^` (in terms) | Requires dispatcher support |

**Availability note:** The parser accepts all operators. At evaluation, every
predicate and function is resolved by the consumer-supplied
`RuntimeDispatcher` (ADR-001). Comparison predicates, arithmetic operations,
numeric literal resolution, and domain-specific functions are provided by the
dispatcher's `evalPredicate` / `evalFunction`; an operator the dispatcher does
not implement returns a `Left` at evaluation. There is no separate
model-augmentation step.

### Examples

```
Q[>=]^{3/4} x (asset(x), critical(x))

Q[~]^{1/2}[0.05] x (country(x), large(x))

Q[~]^{1/2} x (capital(x, y), large(x))(y)

Q[>=]^{3/4} x (asset(x), exists r . (has_risk(x, r) /\ critical_risk(r)))

Q[<=]^{1/3} x (critical_asset(x),
                exists r . (has_risk(x, r) /\ ~(exists m . has_mitigation(r, m))))
```

---

## Range Formulas and Closed-World Negation

The range `R(x, y')` is a full FOL formula, so the population `D_R` the
quantifier ranges over can be a compound set, not just one predicate's
extension:

```
Q[<=]^{1/3} x (server(x) /\ ~patched(x), exploitable(x))
```

Here `D_R` is the intersection "servers that are not patched". The connectives
read as set algebra over the quantified variable's sort `S`:

- `p(x) /\ q(x)` → intersection of the two extensions
- `p(x) \/ q(x)` → union
- `~p(x)` → complement of `p`'s extension **within `domain(S)`**
- `exists a . r(x, a)` → the `x` for which some `a` satisfies `r(x, a)`

`~p(x)` is a **closed-world** reading: the complement is taken over the
registered element set of the sort, not an open universe. This is sound only
because range extraction enumerates the full active domain exactly and is never
sampled — sampling applies only to scope evaluation (see [ADR-017](ADR-017.md)
and [ADR-003](ADR-003.md)). The proportion's denominator is `|D_R|`, the size of
the compound population.

---

## Satisfying Sets

A separate entry point evaluates a bare formula with one free variable to its
exact satisfying set over that variable's sort — no quantifier, no answer
variables, no sampling:

```scala
// φ is a pre-parsed Formula[FOL] with exactly one free variable `v`
VagueSemantics.satisfyingSet(phi, VariableText.of("x"), folModel)
  // Either[QueryError, Vector[Value]]
  //   = { d ∈ domain(sort(x)) | evalFormula(phi, { x → d }) == true }
```

The `Vector` holds each element once, in the order of the variable's domain.
`.toSet` is the set written above.

The formula's free variables must be exactly `{x}`, and `x`'s inferred sort must
be a domain type. Input is a parsed `Formula[FOL]`; callers with query text
parse it via `FOLParser.parse` and map the foundation parse error at their own
boundary. See [ADR-017](ADR-017.md) §6.

---

## Paper-to-Code Mapping

### Types

| Paper Notation | Code | Package |
|---|---|---|
| Q[~]^{k/n} | `Quantifier.About(k, n, ε)` | `vql.quantifier` |
| Q[≥]^{k/n} | `Quantifier.AtLeast(k, n, ε)` | `vql.quantifier` |
| Q[≤]^{k/n} | `Quantifier.AtMost(k, n, ε)` | `vql.quantifier` |
| R(x, y') | `range: Formula[FOL]` (in `ParsedQuery`) | `vql.logic` |
| φ(x, y) | `scope: Formula[FOL]` (in `ParsedQuery`) | `vql.logic` |
| (y) | `answerVars: List[VariableText]` | `vql.logic` |
| D_R | `TypedSemantics.collectRangeElements()` result | `vql.typed` |
| Prop_D(S, φ) | `ProportionEstimator.estimateFromCount()` | `vql.sampling` |

### Algorithm Mapping

| Paper Step | Code Location | Method |
|---|---|---|
| Parse query | `vql.parser.VagueQueryParser` | `parse(s): Either[QueryError, ParsedQuery]` |
| Build model | `vql.typed.FolModel` | `apply(catalog, runtimeModel): Either[QueryError, FolModel]` |
| Type-check query | `vql.typed.QueryBinder` | `bind(query, catalog): Either[…, BoundQuery]` |
| Extract D_R | `vql.typed.TypedSemantics` | `collectRangeElements(query, model, env)` |
| Evaluate scope | `vql.typed.TypedSemantics` | `holds(scope, env, model)` |
| Sample S ⊆ D_R | `vql.sampling.HDRSampler` | `sample(population: IndexedSeq[A], n): Vector[A]`, in the population's order |
| Calculate Prop_D | `vql.sampling.ProportionEstimator` | `estimateFromCount(successes, n, N, mode)` |
| Check quantifier | `vql.result.VagueQueryResult` | `fromEstimate(quantifier, estimate, N)`, through `Quantifier.accepts` |
| Full pipeline | `vql.semantics.VagueSemantics` | `evaluateTyped(q, folModel, …)` |

---

## Evaluation Modes

Both modes use the same code path. An `EvaluationMode` sets n, the number of
range elements the scope is evaluated on:

| Mode | Value | Behavior |
|---|---|---|
| Exact | `EvaluationMode.Exact` | n = N whatever the size of the range. The interval is `(p, p)` |
| Sampled | `EvaluationMode.Sampled(SamplingParams.default)` (ε = 0.1) | n = ⌈n₀ × N / (n₀ + N − 1)⌉ with n₀ = z² / (4ε²), HDR Fisher-Yates, Wilson interval at n(N − 1)/(N − n) |

The paper's formula (2) gives n₀, for a sample drawn with repeats. The engine
draws without repeats, so the sample size and the interval both carry the
correction for a finite range.

See [ADR-003](ADR-003.md) for sampling design and [ADR-001](ADR-001.md) for query binding and evaluation pipeline.

---

## Example Walkthrough

**Query**: `Q[>=]^{3/4} x (asset(x), exists r . (has_risk(x, r) /\ critical_risk(r)))`  
**English**: "Do at least 75% of assets have a critical risk?"

**Knowledge Base**:
```
asset: [server1, server2, workstation1, laptop1]
has_risk(server1, sql_injection), has_risk(server2, ransomware)
has_risk(workstation1, weak_password), has_risk(laptop1, outdated_library)
critical_risk: [sql_injection, ransomware]
```

**Evaluation**:

1. **Range**: D_R = {server1, server2, workstation1, laptop1} (4 elements)
2. **Scope check per element**:
   - server1 → ∃r. has_risk(server1, r) ∧ critical_risk(r) → sql_injection → **TRUE**
   - server2 → ransomware → **TRUE**
   - workstation1 → weak_password (not critical) → **FALSE**
   - laptop1 → outdated_library (not critical) → **FALSE**
3. **Proportion**: 2/4 = 0.5
4. **Quantifier**: AtLeast(3/4) with ε=0.1 → check 0.5 ≥ 0.65 → **FALSE**

Result: `VagueQueryResult(satisfied=false, proportion=0.5, domainSize=4, sampleSize=4, satisfyingCount=2)`

---

## Variable Scoping Rules

Validation is stated over the **free** variables of the range formula
(`FOLUtil.fvFOL`), so inner range quantifiers bind their own variables:

- Quantified variable `x` must occur free in the range formula
- Every other free range variable must be an answer variable (`y' ⊆ y`)
- `forall`/`exists` in the range or scope formula bind their own variables

```
✓ Q[~]^{1/2} x (country(x), large(x))         — x free in range
✗ Q[~]^{1/2} x (country(y), large(x))         — x not free in range
✓ Q[~]^{1/2} x (capital(x, y), large(x))(y)   — y free in range, an answer var
✗ Q[~]^{1/2} x (capital(x, y), large(x))(z)   — y free in range, not an answer var
```

---

## References

1. Fermüller, C. G., Hofer, M., and Ortiz, M. (2016). "Querying with Vague Quantifiers Using Probabilistic Semantics". TU Vienna.
2. Harrison, J. (2009). *Handbook of Practical Logic and Automated Reasoning*. Cambridge University Press.
