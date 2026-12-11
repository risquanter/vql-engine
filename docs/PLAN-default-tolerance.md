# Plan stub: The Tolerance a Quantifier Carries When Its Text States None

**Status:** STUB, 2026-12-04. It records the current understanding and the open
decisions. It does not pass the plan gate: it holds no final signature, no
decision is ruled, and it has no inventory. It authorizes nothing.
**Version this was read at:** 0.24.0.
**Plan code:** `DT`, the initials of the filename slug `default-tolerance`.
Decisions are `DT-D-<n>`.
**Origin:** in the repository `register`,
`docs/dev/plans/PLAN-QTOL-QUANTIFIER-TOLERANCE.md`.
**Consumer plan:** that same document. It states what register needs and which
of its own decisions wait on this plan.

---

## 1. What this plan is for

A query written `Q[>=]^{1/2} x (…)` states no tolerance, and is satisfied by a
proportion of 0.4. A consumer that evaluates every member of the range has no
sampling error to allow for, and may want "at least half" to mean 0.5. Today
it cannot ask for that, because the parsed query does not record whether the
text stated a tolerance. This plan decides whether the engine lets a consumer
choose, and how.

## 2. The current understanding

### 2.1 The rule and the default

`core/src/main/scala/vql/quantifier/Quantifier.scala` gives the three rules:

```scala
/** Approximately k/n (Q[~#]) - "about k/n"            Satisfied when: |prop - k/n| ≤ ε   */
/** At least about k/n (Q[≥]) - "at least about k/n"   Satisfied when: prop ≥ k/n - ε     */
/** At most about k/n (Q[≤]) - "at most about k/n"     Satisfied when: prop ≤ k/n + ε     */
```

and the default, which `docs/VagueQuantifiers.md` states as "default 0.1 = 10%":

```scala
/** The tolerance `ε` a quantifier carries when its text states none. */
val DefaultTolerance: Double = 0.1
def mkAbout(k: Int, n: Int, tol: Double): Quantifier
def mkAtLeast(k: Int, n: Int, tol: Double): Quantifier
def mkAtMost(k: Int, n: Int, tol: Double): Quantifier
```

The three smart constructors take the tolerance with no default. A caller whose
quantifier states no tolerance passes `Quantifier.DefaultTolerance`.

The constant was named by `docs/archive/plans/DONE_PLAN-printer-round-trip.md` §4.17, approved
on 2026-11-26, which says: "Its value is the default `docs/VagueQuantifiers.md`
states. The three smart constructors, the five named quantifiers and
`VagueQueryParser`'s quantifier without a tolerance read it." That plan named
the value. It did not examine whether one default should serve all three
operators.

`VagueQueryParser` applies it to all three operators when the bracket is
absent:

```scala
// Optional tolerance [ε]
val (tolerance, afterTol) = afterBrace match
  …
    (Quantifier.DefaultTolerance, afterBrace)
```

### 2.2 The information that is lost

`Q[>=]^{1/2}` and `Q[>=]^{1/2}[0.1]` parse to the same value,
`AtLeast(1, 2, 0.1)`. After parsing, nothing says which one the author wrote.

A consumer can build a quantifier with another tolerance through the public
`mkAtLeast`. It cannot know when to do so, because it cannot tell an absent
bracket from a stated 0.1.

### 2.3 The two jobs of the tolerance

The paper's tolerance allows for a proportion estimated from a sample. The
same number is also the width of a vague word: "about half" needs one under
any evaluation. `SamplingParams` holds a separate precision for the sample
itself, `epsilon`, whose default is also 0.1. Under `EvaluationMode.Exact`
every member is evaluated, so only the second job is left.

Whether evaluation is exact is known when `evaluateTyped` is called. It is not
known when the text is parsed. So a default that depends on exact evaluation
cannot be applied by the parser as it stands.

### 2.4 One default

The first draft of this stub described a second family of quantifier classes,
`vql.quantifier.VagueQuantifier`, whose `AtLeast` and `AtMost` defaulted to a
tolerance of 0. Version 0.24.0 removed that family. `Quantifier` is the only
quantifier type, and `DefaultTolerance` is the only default.

## 3. What the investigation has to establish

1. What a printed query would write for the tolerance. No printer for a whole
   query exists today. `docs/archive/plans/DONE_PLAN-printer-round-trip.md` §3.7 states its law
   for formulas, and covers "the printed formula part of a vague query" only.
   `ParsedQuery.toString` is the case class's own, and register writes it into
   a trace attribute. If a query printer is added, an absent tolerance and a
   stated one have to read back as they were written, which options A, B and D
   cannot give and option C can.
2. Which tests and examples in this repository change under each option of
   `DT-D-1`.

## 4. Open decisions

None is ruled.

### DT-D-1 — who chooses the tolerance of a query that states none — OPEN

- **A) The engine, as today.** 0.1 for all three operators. A consumer that
  wants another meaning asks its authors to write `[0]`.
- **B) The caller of the parser.** `VagueQueryParser.parse` takes the default
  as an argument, per operator or as one number. The parsed value is as today,
  and 2.2's loss stays.
- **C) The parsed query records what was written.** The tolerance of a parsed
  quantifier is stated or absent, and the absent case is resolved when the
  query is evaluated, where the sampling mode is known. This changes
  `Quantifier`'s cases, so every consumer recompiles.
- **D) The engine's default becomes 0 for `>=` and `<=`.** `~` keeps 0.1.
  Every consumer's unbracketed `>=` and `<=` queries change meaning.

The first draft's `DT-D-2` asked whether the second family of 2.4 should agree
with the first. Version 0.24.0 removed that family, so the question is closed,
and the label is not reused.

## 5. What register must do

Recorded in register's own plan, `docs/dev/plans/PLAN-QTOL-QUANTIFIER-TOLERANCE.md`.
Under A it changes nothing in code. Under B it passes its default to the
parser. Under C it states how an absent tolerance is resolved for exact
evaluation. Under D it re-reads every documented example.

## 6. ADR alignment, file inventory, verification plan, consumer-document impact

Not yet written. The records known to bear on it: ADR-006 (the quantifier
types) and ADR-012. The consumer
documents it may make stale: the "Tolerance" line and the syntax table of
`docs/VagueQuantifiers.md`, and the quantifier sentence of `README.md`.

## 7. Sync with `docs/PLAN-set-valued-argument-term.md`

That plan decides whether one argument of a query may name several elements of
a sort. Its `SVAT-D-2` options A and B write such an argument in braces, as in
`{a, b}`. The braces of the quantifier header `^{k/n}` are the only braces the
parser reads today, and this plan may change the header around them. Whichever
plan changes the grammar second shows that a brace in the header and a brace
in a term cannot be confused, and that the nesting count of ADR-024 covers
both.
