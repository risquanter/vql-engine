# Plan stub: A Query With Answer Variables Returns Its Answer Set

**Status:** STUB, 2026-12-04. It records the current understanding and the open
decisions. It does not pass the plan gate: it holds no final signature, seven
decisions are open, and it has no inventory. It authorizes nothing.
`docs/STRATEGY-answer-set-queries.md` introduces the subject and the terms
with worked examples.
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

- `docs/archive/plans/DONE_PLAN-printer-round-trip.md` removed the defaults of `evaluateTyped`,
  made the two element lists of `EvaluationOutput` a `Vector` in the domain's
  order, and set the limit of four answer variables.
- `docs/archive/plans/DONE_PLAN-typed-variable-names.md` changed the tuple's key type from
  `String` to `VariableText`. Its tests pin today's behaviour: a query with
  one answer variable evaluates with
  `answerTuple = Map(VariableText.of("y") -> value)`, and "The same query with
  an empty tuple returns `MissingAnswerValue(VariableText.of("y"))`."
- `docs/archive/plans/DONE_PLAN-no-default-parameters.md`, implemented in
  0.25.0, removed the `Nil` default of `answerVars` in `ParsedQuery` and
  `BoundQuery`. It added no evaluation.
- `docs/PLAN-predicate-satisfying-set.md` evaluates a formula over a set of
  candidates of the quantified variable. It names no answer variable. It is
  not implemented: `core/src/main/scala` holds no `satisfyingCarriers`.
- `docs/archive/plans/DONE_PLAN-order-independent-evaluation.md` fixes the order a domain is
  walked in, which is the order the candidates of §3 take.

## 3. What would have to be built

A sketch. Every signature is written out when the plan is elevated.

1. **An entry point that returns the answer set.** It takes a query with
   answer variables and a model, and returns the tuples for which the query is
   satisfied. Its shape is `ASE-D-1`.
2. **The candidates.** Each answer variable is bound to a sort by
   `QueryBinder`. The query is refused unless each answer variable occurs in an
   atom of the range that is not negated (`ASE-D-6`). The candidates of a
   variable are the elements of its sort's domain for which such an atom
   holds, in the domain's order. For n answer variables the candidates are
   tuples of the product of the n candidate lists.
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

So the general case is defined and computable. What is open is its cost and
its bounds.

### 3.2 Where candidates may be taken from

The examples use seven elements of one sort `Node`. `P1` holds the leaves `a`,
`b`, `c`. `P2` holds the leaves `d`, `e`. `high_loss` is true for `a`, `b`,
`d`. The extension of a predicate is the set of argument tuples it is true for.

**An atom in the range that is not negated gives the candidates.**

```
Q[>=]^{2/3} x (leaf_descendant_of(x, y), high_loss(x))(y)
```

The extension of `leaf_descendant_of` names `P1` and `P2` as `y`. A leaf has an
empty range. Definition 2 requires a non-empty range ("Let S ⊆ ADom(D) with
S ≠ ∅"), so a leaf is never an answer and leaving it out loses nothing. The
answer set is `{P1}`.

**An atom in the scope gives candidates only when a proportion of zero fails
the quantifier.**

```
Q[<=]^{1/3} x (leaf(x), leaf_descendant_of(x, y))(y)
```

The range is the five leaves for every `y`. A leaf holds 0 of 5, and zero is at
most one third. The answer set is the five leaves, which the extension of the
scope atom never names as `y`. With `Q[>=]^{1/2}` in its place a leaf fails,
and leaving the leaves out loses nothing.

**A negated atom gives no candidates.**

```
Q[>=]^{1/2} x (leaf(x) /\ ~leaf_descendant_of(x, y), high_loss(x))(y)
```

For `y = a` the range is all five leaves and 3 of 5 pass. Every leaf is an
answer, and no fact of `leaf_descendant_of` names a leaf as `y`.

`ASE-D-6` makes the first case hold for every answer variable of an answer-set
query. The second case is then an optional saving and not a need.

### 3.3 The listing call

`docs/PLAN-predicate-satisfying-set.md` adds
`RuntimeDispatcher.satisfyingCarriers(name, before, after)`, which returns
every value for one open place of a predicate. With it the candidates of `y`
in

```
Q[>=]^{2/3} x (leaf_descendant_of(x, y) /\ portfolio(y), high_loss(x))(y)
```

are one call, `satisfyingCarriers(portfolio, Nil, Nil)`, which returns `P1`
and `P2`. The range for `y = P1` is one more call,
`satisfyingCarriers(leaf_descendant_of, Nil, List(P1))`.

This plan is correct without that call: the candidates are then found by one
`evalPredicate` per element of the domain. Its cost depends on the call.

### 3.4 What is not worked out

- the exact form of `ASE-D-6`'s rule for "or", and how candidates are obtained
  when the only range atom of an answer variable also holds the quantified
  variable (`ASE-D-7`);
- a limit on the number of candidate tuples (`ASE-D-8`);
- under sampled evaluation, how many of the returned tuples are answers by
  chance when many tuples are tested, each at the same confidence (`ASE-D-9`).

### 3.5 Task: compare the design with how SQL databases evaluate `GROUP BY`

**Why.** A unary answer-set query is a grouped count. SQL databases have
evaluated grouped counts for decades, and this plan is designing the same
evaluation from the start: where candidates come from, a listing call, a limit
on candidates. The task is to take from their methods what applies, and to
record what does not and why, before the plan is elevated. It was derived from
the review recorded in the repository `register`,
`docs/scratch/FREE-TEXT-QUERY-TRANSLATOR.md` §2.2, which names this as the
place where a language of its own costs most.

**The correspondence.** With the data of §3.2, the query

```
Q[>=]^{2/3} x (leaf_descendant_of(x, y), high_loss(x))(y)
```

is, over a relation `leaf_descendant_of(x, y)` and a flag `high_loss(x)`, the
SQL

```sql
SELECT y
FROM   leaf_descendant_of r
GROUP  BY y
HAVING 30 * COUNT(*) FILTER (WHERE high_loss(r.x)) >= 17 * COUNT(*);
```

The query carries the default tolerance of 1/10, so it accepts a share of at
least 2/3 − 1/10 = 17/30.

`GROUP BY` produces no group without rows, which matches Definition 2's
non-empty range ("S ≠ ∅") and the first rule of §3.2. The second rule of §3.2,
where a proportion of zero passes, corresponds to an outer join from a table of
all candidates. `ASE-D-6` refuses that shape, so it needs no counterpart.

**A worked run of hash aggregation**, the method that keeps one counter pair
per group in a table and reads the input once:

```
pairs read:  (a,P1) (b,P1) (c,P1) (d,P2) (e,P2)
counters:    P1: range 3, scope 2      P2: range 2, scope 1
verdict:     P1: acceptsCount(2, 3) satisfied    P2: acceptsCount(1, 2) not satisfied
answer set:  {P1}
```

One pass over five pairs and five scope tests. The per-candidate method of §3.1
evaluates the query once per candidate. Reading the pairs as a relation needs a
listing of pairs, which is option C of `ASE-D-7`.

**Methods to examine**, each against this plan's evaluation:

1. **Hash aggregation**, as above: counters per group in one pass.
2. **Sort aggregation**, and **streaming aggregation** over input already
   ordered by the group key. A domain is walked in its declared order
   (ADR-025), so the candidates may already arrive in an order that makes
   streaming apply.
3. **Pushing a selection below the grouping.** The kind atom `ASE-D-6`
   requires, such as `portfolio(y)`, filters candidates before any range is
   built, as a database applies a `WHERE` before `GROUP BY`.
4. **Unnesting a correlated subquery.** Evaluating the query once per
   candidate is a subquery evaluated once per outer row. Databases rewrite that
   into one join followed by one grouping. Whether the same rewrite applies to
   a range and a scope is the central question of this task.
5. **Choosing the access path.** A database decides per atom between a lookup
   through an index and a full scan. `satisfyingCarriers` returning `None`, and
   the fallback to one `evalPredicate` per element, is the same choice made at
   run time.
6. **`LIMIT` and early stopping**, as they bear on `ASE-D-8`.

**Where the methods may not apply**, to be stated for each:

- The engine holds no relation. Facts come from the consumer's dispatcher, one
  atom at a time, or one open place at a time once
  `docs/PLAN-predicate-satisfying-set.md` lands. Hash aggregation over pairs
  needs a call that lists pairs.
- A dispatcher refusal is an unknown truth value under three-valued logic
  (ADR-025). SQL's `NULL` in a grouped count follows other rules, so a refused
  atom inside a group needs its own treatment, which bears on `ASE-D-3`.
- Sampled evaluation has no general counterpart in `GROUP BY`. `TABLESAMPLE`
  samples rows before grouping, not elements within each group (`ASE-D-4`,
  `ASE-D-9`).
- A scope may hold a quantifier or a function of the consumer's, such as a
  figure computed on demand, which a database would see as a user-defined
  function it cannot look inside.

**Output.** A section in this plan stating, per method: applies, applies with a
stated change, or does not apply, with the reason. Where a method applies, the
section states which of `ASE-D-1`, `ASE-D-3`, `ASE-D-4`, `ASE-D-7` and
`ASE-D-8` it changes, and what the cost table of the strategy document's §4.2
becomes. The sources read are database documentation and literature on query
evaluation. None is in this repository, and each is cited where it is used.

## 4. Open decisions

`ASE-D-6` is ruled. The other seven are open.

### ASE-D-1 — the entry point and its arity — OPEN

The paper defines the answer set at every arity (§2.1). This decision is which
arities this plan builds. Whichever is chosen, the plan states the other as in
scope or out of scope, and never as not possible.

- **A) One answer variable.** A new method beside `evaluateTyped`, for a unary
  query, returning the satisfying values of that variable. It is what
  register's plan asks for. Arity 2 and above are then out of scope of this
  plan by choice: the method of §3.1 covers them, and the three open points of
  §3.4 are left for the plan that builds them. A query of arity 2 or more
  keeps today's test for one tuple through `evaluateTyped`.
- **B) Any number.** The method returns tuples. The candidates are the product
  of the variables' domains, so the cost multiplies per variable. A query holds
  at most four answer variables (§2.2), so the product spans at most four
  domains. The three open points of §3.4 are then settled in this plan.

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

### ASE-D-6 — an answer variable occurs in the range — RULED

The entry point that returns an answer set refuses a query when an answer
variable occurs in no atom of the range that is not negated. The refusal names
the variable. `evaluateTyped`, the test for one tuple, is not changed.

A query whose answer variable occurs in the scope alone is accepted by the
paper's Definition 1, and its candidates are the whole domain of the
variable's sort. With one sort for all nodes, "which portfolios" then returns
leaves (§3.2, second example). Under this ruling the formula states the kind
of each answer variable, as in `portfolio(y)`, and the candidates follow from
the facts and not from the size of the domain.

The refusal is a typed refusal in `vql.error`. Its case is written out when
the plan is elevated.

### ASE-D-7 — the exact rule, and candidates from a shared atom — OPEN

Two questions that `ASE-D-6` leaves.

How "or" counts. In `leaf(y) \/ portfolio(y)` each side names `y`. In
`leaf(x) \/ portfolio(y)` one side does not, and for that side every element
is a candidate.

- **A) An "or" counts when every side holds such an atom.**
- **B) An "or" never counts,** and the variable needs an atom outside it.

How candidates are obtained when the only range atom of `y` also holds `x`, as
in `leaf_descendant_of(x, y)`. `satisfyingCarriers` answers one open place,
and this atom has two.

- **A) Go through the domain of `y` and keep the elements whose range is not
  empty.** No new call. The cost follows the domain.
- **B) Refuse,** and require an atom in which `y` is the only open place.
- **C) A second dispatcher call that lists pairs.** A change to
  `docs/PLAN-predicate-satisfying-set.md`'s surface.

### ASE-D-8 — a limit on the number of candidates — OPEN

A caller's text decides how many tuples are evaluated. Under `ASE-D-6` the
candidates of one variable are at most its sort's domain, and for n variables
the tuples are at most the product.

- **A) A limit the caller passes,** and a refusal when the candidates exceed
  it.
- **B) A constant of the library,** as `ParsedQuery.MaxAnswerVariables` is.
- **C) No limit.**

### ASE-D-9 — answers by chance under sampling — OPEN

It arises only if `ASE-D-4` is ruled A. A sampled test of one tuple gives the
wrong verdict with a small probability. With 1 000 candidates at a probability
of 5% each, up to about 50 verdicts are expected to be wrong.

- **A) State it in the documents and return the answers as they are.**
- **B) Tighten each test,** so that the probability of any wrong verdict among
  all candidates stays at the confidence the caller asked for. Dividing the
  allowed error by the number of candidates achieves that, and raises the
  sample size of every test.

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

## 7. Sync with `docs/PLAN-set-valued-argument-term.md`

That plan decides whether one argument of a query may name several elements of
a sort, as in `p95(x, {a, b})`. This plan returns several values out of a
query, and that plan puts several values into one. Both plans have to be
brought into line before either is elevated, on two points:

- **The order of several values.** `ASE-D-2` fixes what each answer carries,
  and `SVAT-D-6` fixes the value a set argument evaluates to. Both follow one
  rule for order, the declared order of the domain (ADR-025), or each states
  why it differs.
- **A sort with no domain.** §3 item 3 refuses an answer variable whose sort
  is a value type. If `SVAT-D-3` adds a sort whose values are sets and
  `SVAT-D-7` rules it never quantified, the same refusal covers that sort.
