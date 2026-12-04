# Plan stub: A Query With Answer Variables Returns Its Answer Set

**Status:** STUB, 2026-12-04. It records the current understanding and the open
decisions. It does not pass the plan gate: it holds no final signature, no
decision is ruled, and it has no inventory. It authorizes nothing.
**Version this was read at:** 0.24.0.
**Plan code:** `ASE`, the initials of the filename slug
`answer-set-enumeration`. Decisions are `ASE-D-<n>`.
**Origin:** in the repository `register`,
`docs/dev/plans/PLAN-QAV-QUERY-ANSWER-VARIABLES.md`, whose decision `QAV-D-1`
asks whether the engine or the consumer goes through the candidate values.
**Consumer plan:** that same document. It states what register needs and how
it would call the entry point this plan adds.

---

## 1. What this plan is for

A query may end in a list of answer variables, as in
`Q[~]^{1/2} x (capital(x, y), large(x))(y)`. The question it asks is: for which
values of `y` is the quantified sentence satisfied? The set of those values is
the query's **answer set**.

The engine does not compute an answer set. It evaluates the query for one
value of `y` that the caller supplies. This plan adds the evaluation that
returns the set.

## 2. The current understanding

### 2.1 What the documents promise

`docs/VagueQuantifiers.md`, under "Query Types":

> - **Unary query**: One answer variable → returns satisfying tuples
>   - `Q[~]^{1/2} x (capital(x, y), large(x))(y)`

`README.md`:

> Queries with answer variables return answer sets; queries without are Boolean.

The same document states the semantics for one tuple: "Given a knowledge base
KB and answer tuple c". So the paper's definition takes the tuple as given, and
the answer set is every tuple for which that definition is satisfied.

### 2.2 What the code does

The parser reads the list. `ParsedQuery` keeps it as
`answerVars: List[VariableText]`, and `ParsedQuery.mk` checks that every free
variable of the range other than the quantified one is an answer variable.

Evaluation takes the tuple as an argument. From
`core/src/main/scala/vql/semantics/VagueSemantics.scala`:

```scala
def evaluateTyped(
  query: ParsedQuery,
  folModel: FolModel,
  answerTuple: Map[VariableText, Value] = Map.empty,
  samplingParams: SamplingParams = SamplingParams.exact,
  hdrConfig: HDRConfig = HDRConfig.default,
): Either[QueryError, EvaluationOutput[Value]]
```

`TypedSemantics.validateAnswerTuple` refuses with
`ValidationProblem.MissingAnswerValue` when the tuple lacks a value for an
answer variable, and refuses a value of the wrong sort.

The result holds values of the quantified variable only. From
`core/src/main/scala/vql/result/EvaluationOutput.scala`:

```scala
case class EvaluationOutput[D](
  result: VagueQueryResult,
  rangeElements: Set[D],
  satisfyingElements: Set[D])
```

No field holds answer tuples, and no entry point goes through candidate values
of an answer variable. `VagueSemantics.satisfyingSet` does go through a sort's
domain, for a bare formula with one free variable and no quantifier.

So the two documents of 2.1 describe behaviour the code does not have.

### 2.3 The default tuple

`answerTuple` defaults to `Map.empty` in `evaluateTyped` and in
`TypedSemantics.evaluate`. A caller that omits the argument for a query with
answer variables is refused at run time with `MissingAnswerValue`. Nothing at
the call site shows that a tuple was left out. Register passes
`answerTuple = Map.empty` explicitly, and refuses a query that names an answer
variable before it reaches the engine.

No plan in this repository covers the default or the answer set. Every
unarchived plan and prompt file under `docs/` was read in full on 2026-12-04,
and `docs/TODOS.md` was searched. The archived plans in `docs/archive/plans/`
were checked by file name only.

- `docs/PLAN-typed-variable-names.md` changed the tuple's key type from
  `String` to `VariableText` and left the default in place. Its tests pin
  today's behaviour: a query with one answer variable evaluates with
  `answerTuple = Map(VariableText.of("y") -> value)`, and "The same query with
  an empty tuple returns `MissingAnswerValue(VariableText.of("y"))`."
- `docs/PLAN-predicate-satisfying-set.md` evaluates a formula over a set of
  candidates of the quantified variable. It names no answer variable. It is
  not implemented: `core/src/main/scala` holds no `satisfyingCarriers`.
- `docs/PLAN-order-independent-evaluation.md` fixes the order a domain is
  walked in, which is the order the candidates of §3 take.

## 3. What would have to be built

A sketch. Every signature is written out when the plan is elevated.

1. **An entry point that returns the answer set.** It takes a query with
   answer variables and a model, and returns the tuples for which the query is
   satisfied. Its shape is `ASE-D-1`.
2. **The candidates.** Each answer variable is bound to a sort by
   `QueryBinder`. The candidates are that sort's domain in the model, in the
   domain's order.
3. **What is returned for each tuple.** At least the tuple. Whether also the
   proportion and the satisfying elements for that tuple is `ASE-D-2`.
4. **Refusals.** Evaluation for one tuple can be refused by a dispatcher. What
   one refused tuple does to the whole answer is `ASE-D-3`.
5. **The documents.** `README.md` and `docs/VagueQuantifiers.md` are brought
   in line with what the code then does.

The cost is the size of the candidate set times one evaluation of the query.
`docs/PLAN-predicate-satisfying-set.md` lowers the cost of one evaluation's
range extraction. Whether an answer set can be computed without evaluating per
tuple is not examined here.

## 4. Open decisions

None is ruled.

### ASE-D-1 — the entry point and its arity — OPEN

- **A) One answer variable.** A new method beside `evaluateTyped`, for a unary
  query, returning the satisfying values of that variable. It matches the
  "unary query" of `docs/VagueQuantifiers.md` and what register asks for.
- **B) Any number.** The method returns tuples. The candidates are the product
  of the variables' domains, so the cost multiplies per variable.

### ASE-D-2 — what each answer carries — OPEN

- **A) The tuple only.**
- **B) The tuple with its `EvaluationOutput`,** so a consumer can show the
  proportion that satisfied the quantifier for each answer.

### ASE-D-3 — a refusal at one tuple — OPEN

- **A) The whole call is refused,** as `satisfyingSet` refuses when the formula
  is unknown at an element.
- **B) The tuple is left out and reported beside the answers.**

### ASE-D-4 — sampling — OPEN

- **A) The method takes `SamplingParams`,** and each tuple's evaluation samples
  as `evaluateTyped` does.
- **B) The method is exact only,** like `satisfyingSet`.

### ASE-D-5 — the `Map.empty` default of `answerTuple` — OPEN

- **A) Keep it.** A Boolean query is the common call and needs no tuple.
- **B) Remove it.** Every caller states the tuple, and an omitted one is
  visible at the call site. This changes a public signature, so every consumer
  recompiles.

## 5. What register must do

Recorded in register's own plan, `docs/dev/plans/PLAN-QAV-QUERY-ANSWER-VARIABLES.md`:
it bumps its pin to the release carrying this plan, calls the new entry point
for a query with an answer variable, and stops refusing such a query.

## 6. ADR alignment, file inventory, verification plan, consumer-document impact

Not yet written. The records known to bear on it: ADR-001 (the typed pipeline
is the only evaluation path), ADR-017 (the range formula and the satisfying
set), ADR-012 (`Either` at the boundary), ADR-025 (a domain is walked in its
declared order, and a dispatcher refusal is an unknown truth value, which
bears on `ASE-D-3`) and ADR-024 (a new recursive walk is measured against the
stack limits). The consumer documents it makes
stale are the two passages quoted in 2.1.
