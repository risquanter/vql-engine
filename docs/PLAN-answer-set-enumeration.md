# Plan stub: A Query With Answer Variables Returns Its Answer Set

**Status:** STUB, 2026-12-04. It records the current understanding and the open
decisions. It does not pass the plan gate: it holds no final signature, no
decision is ruled, and it has no inventory. It authorizes nothing.
**Version this was read at:** 0.24.0, as the code stood on 2026-12-06.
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

### 2.1 What the paper defines

The paper is Fermüller, Hofer and Ortiz, "Querying with Vague Quantifiers Using
Probabilistic Semantics".

Its Definition 1 gives a query any number of answer variables: "The answer
variables of q are y, and its arity is the number of variables in y." A query
of arity 0 is Boolean, and a query of arity 1 is unary.

Its section 5.1 says what the answer to a query of arity n is: it "defines an
n-ary relation over ADom(D), which contains precisely the tuples for which the
corresponding formula is satisfied". `ADom(D)` is the active domain, the set of
values that occur in the data.

Its Definition 2 states the test for one tuple: "A tuple c = c1, ..., cn of
values from U ∪ Z of the same arity as y is called a sampled answer". So the
definition takes the tuple as given, and the answer set is every tuple that
passes.

The paper's examples of vague queries are Boolean or unary. Its definitions
set no limit on the arity. The paper gives no method for going through the
candidate tuples.

`docs/VagueQuantifiers.md`, under "Query Types", and `README.md` state the
same: the three kinds of query by arity, and that the engine tests one tuple
per call and returns no answer set.

### 2.2 What the code does

The parser reads the list. `ParsedQuery` keeps it as
`answerVars: List[VariableText]`. `ParsedQuery.mk` refuses a list of more than
four names, the value of `ParsedQuery.MaxAnswerVariables`. It also checks that
every free variable of the range other than the quantified one is an answer
variable.

Evaluation takes the tuple as an argument. From
`core/src/main/scala/vql/semantics/VagueSemantics.scala`:

```scala
def evaluateTyped(
  query: ParsedQuery,
  folModel: FolModel,
  answerTuple: Map[VariableText, Value],
  mode: EvaluationMode,
  hdrConfig: HDRConfig,
): Either[QueryError, EvaluationOutput[Value]]
```

`mode` is `EvaluationMode.Exact` or `EvaluationMode.Sampled(params)`.

`TypedSemantics.validateAnswerTuple` refuses with
`ValidationProblem.MissingAnswerValue` when the tuple lacks a value for an
answer variable, and with `ValidationProblem.AnswerSortMismatch` when a value
has the wrong sort.

The result holds values of the quantified variable only. From
`core/src/main/scala/vql/result/EvaluationOutput.scala`:

```scala
case class EvaluationOutput[D](
  result: VagueQueryResult,
  rangeElements: Vector[D],
  satisfyingElements: Vector[D])
```

Each `Vector` holds each element once, in the order of the domain it comes
from.

No field holds answer tuples, and no entry point goes through candidate values
of an answer variable. `VagueSemantics.satisfyingSet` does go through a sort's
domain, in the domain's order, for a bare formula with one free variable and
no quantifier. It returns a `Vector[Value]`.

So the code implements Definition 2's test for one tuple, at every arity up to
four. For a Boolean query that test is the whole answer. For a query of arity 1
or more, the answer set of 2.1 is not computed.

### 2.3 The tuple has no default

`answerTuple` has no default in `evaluateTyped` or in
`TypedSemantics.evaluate`. A caller writes `Map.empty` for a query with no
answer variable. A caller that passes a tuple lacking a value for an answer
variable is refused at run time with `MissingAnswerValue`. Register passes
`answerTuple = Map.empty`, and refuses a query that names an answer variable
before it reaches the engine.

No plan in this repository covers the answer set. Every unarchived plan and
prompt file under `docs/` was read in full on 2026-12-04, and `docs/TODOS.md`
was searched. The archived plans in `docs/archive/plans/` were checked by file
name only.

- `docs/PLAN-printer-round-trip.md` removed the defaults of `evaluateTyped`,
  made the two element lists of `EvaluationOutput` a `Vector` in the domain's
  order, and set the limit of four answer variables.
- `docs/PLAN-typed-variable-names.md` changed the tuple's key type from
  `String` to `VariableText`. Its tests pin today's behaviour: a query with
  one answer variable evaluates with
  `answerTuple = Map(VariableText.of("y") -> value)`, and "The same query with
  an empty tuple returns `MissingAnswerValue(VariableText.of("y"))`."
- `docs/PLAN-no-default-parameters.md`, which is proposed and not approved,
  removes the `Nil` default of `answerVars` in `ParsedQuery` and `BoundQuery`.
  It adds no evaluation.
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
   domain's order. For n answer variables the candidates are the tuples of the
   product of the n domains.
3. **An answer variable whose sort has no domain.** `QueryBinder.bindAnswerVars`
   gives an answer variable the sort its use implies, and does not require a
   domain type. A value type has no domain to go through (ADR-014: value types
   "are never iterated"). The entry point refuses such a variable with
   `TypeCheckError.TypeNotQuantifiable`, as `satisfyingSet` does for its
   variable (ADR-017 §6). This holds at every arity.
4. **What is returned for each tuple.** At least the tuple. Whether also the
   proportion and the satisfying elements for that tuple is `ASE-D-2`.
5. **Refusals.** Evaluation for one tuple can be refused by a dispatcher. What
   one refused tuple does to the whole answer is `ASE-D-3`.
6. **The documents.** `README.md` and `docs/VagueQuantifiers.md` are brought
   in line with what the code then does.

### 3.1 What is known about the general case, and what is not

A method for every arity is known: evaluate the query once per candidate tuple
and keep the tuples that are satisfied. It is correct by Definition 2, which
is a test per tuple.

Its cost is the number of candidate tuples times one evaluation of the query.
For one answer variable that number is one domain's size. For n variables it is
the product of n domain sizes, and four domains of 1 000 elements each give
10^12 tuples. `docs/PLAN-predicate-satisfying-set.md` lowers the cost of one
evaluation's range extraction and leaves the number of tuples as it is.

Three things are not worked out:

- whether an answer set can be computed without one evaluation per tuple, for
  example by taking the candidates of a variable in the range from the range's
  own extension;
- a bound on the number of candidate tuples, which a product of domains needs
  before a caller's text may ask for it;
- under sampled evaluation, how many of the returned tuples are answers by
  chance when many tuples are tested, each at the same confidence.

So the general case is defined and computable. What is open is its cost and
its bounds.

## 4. Open decisions

None is ruled.

### ASE-D-1 — the entry point and its arity — OPEN

The paper defines the answer set at every arity (§2.1). This decision is which
arities this plan builds. Whichever is chosen, the plan states the other as in
scope or out of scope, and never as not possible.

- **A) One answer variable.** A new method beside `evaluateTyped`, for a unary
  query, returning the satisfying values of that variable. It is what
  register's plan asks for. Arity 2 and above are then out of scope of this
  plan by choice: the method of §3.1 covers them, and the three open points of
  §3.1 are left for the plan that builds them. A query of arity 2 or more
  keeps today's test for one tuple through `evaluateTyped`.
- **B) Any number.** The method returns tuples. The candidates are the product
  of the variables' domains, so the cost multiplies per variable. A query holds
  at most four answer variables (§2.2), so the product spans at most four
  domains. The three open points of §3.1 are then settled in this plan.

### ASE-D-2 — what each answer carries — OPEN

- **A) The tuple only.**
- **B) The tuple with its `EvaluationOutput`,** so a consumer can show the
  proportion that satisfied the quantifier for each answer.

### ASE-D-3 — a refusal at one tuple — OPEN

- **A) The whole call is refused,** as `satisfyingSet` refuses when the formula
  is unknown at an element.
- **B) The tuple is left out and reported beside the answers.**

### ASE-D-4 — sampling — OPEN

- **A) The method takes an `EvaluationMode`,** and each tuple's evaluation is
  exact or sampled as `evaluateTyped`'s is.
- **B) The method is exact only,** like `satisfyingSet`.

The first draft's `ASE-D-5` asked whether `answerTuple` keeps a `Map.empty`
default. The argument has no default in 0.24.0 (§2.3), so the question is
closed, and the label is not reused.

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
stack limits). The consumer documents it makes stale are the passages of `README.md` and of `docs/VagueQuantifiers.md`, "What
the Engine Evaluates", that say no entry point returns the answer set.
