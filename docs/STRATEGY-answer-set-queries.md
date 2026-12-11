# Strategy: Queries That Return an Answer Set

**State:** 2026-12-07, vql-engine 0.24.0 (unreleased).
**Purpose:** one place that explains what an answer set is, what the engine does
today, which direction is ruled, and in which order the plans follow. It is
written for a reader who meets the subject here for the first time.
**It authorizes nothing.** The plans named in section 5 hold the work.

---

## 1. The terms, each with an example

### 1.1 The data used in every example

A tree of risk nodes holds two portfolios and five leaves.

- Portfolio `P1` holds the leaves `a`, `b`, `c`.
- Portfolio `P2` holds the leaves `d`, `e`.
- The leaves `a`, `b` and `d` have a high loss.

`high_loss(x)` is a stand-in used in this document only. In register the same
test is written `gt_loss(p95(x, "inherent"), 5000000)`.

### 1.2 Predicates, atoms and facts

A **predicate** is a named test that is true or false for given arguments.

| Predicate | Meaning | True example | False example |
|---|---|---|---|
| `leaf(x)` | `x` is a leaf | `leaf(a)` | `leaf(P1)` |
| `portfolio(x)` | `x` is a portfolio | `portfolio(P1)` | `portfolio(a)` |
| `high_loss(x)` | `x` has a high loss | `high_loss(a)` | `high_loss(c)` |
| `leaf_descendant_of(x, y)` | leaf `x` lies under node `y` | `leaf_descendant_of(a, P1)` | `leaf_descendant_of(a, P2)` |

An **atom** is one predicate applied to arguments, such as `high_loss(x)`. A
formula joins atoms with "and" (`/\`), "or" (`\/`) and "not" (`~`).

A **fact** is an atom without variables that is true in the data.
`leaf_descendant_of(a, P1)` is a fact.

The **extension** of a predicate is the set of all argument tuples for which it
is true. The extension of `portfolio` is `P1`, `P2`. The extension of
`leaf_descendant_of` is five pairs: `(a, P1)`, `(b, P1)`, `(c, P1)`, `(d, P2)`,
`(e, P2)`.

### 1.3 Sorts, domains and the catalog

A **sort** is the type of a value. A **domain** is the set of all values of one
sort. The **catalog** declares the sorts, and for every predicate the sort of
each of its places.

Register's catalog has one sort for all nodes, `Node`. Its domain here is the
seven nodes. Leaves and portfolios are told apart by the predicates `leaf` and
`portfolio`, and not by two sorts. `leaf_descendant_of` takes `(Node, Node)`.

A variable takes the sort of the place it stands in. In
`leaf_descendant_of(x, y)` both `x` and `y` have the sort `Node`.

### 1.4 A query: range, scope, quantifier

Take the question "Do at least two thirds of P1's leaves have a high loss?"

```
Q[>=]^{2/3} x (leaf_descendant_of(x, P1), high_loss(x))
```

- `x` is the **quantified variable**. It stands for the things being counted.
- `leaf_descendant_of(x, P1)` is the **range**. It selects which `x` are
  counted. Here it selects `a`, `b`, `c`.
- `high_loss(x)` is the **scope**. It is tested on each selected `x`. It is true
  for `a` and `b`, and false for `c`.
- `Q[>=]^{2/3}` is the **quantifier**. It demands that at least two thirds of
  the selected `x` pass the scope.

Two of three pass. The query is satisfied. A query with a yes or no answer is a
**Boolean query**.

A vague quantifier counts elements. It divides the number of range elements
that pass the scope by the number of range elements. It does not add up
amounts, so "which leaf carries two thirds of its portfolio's loss" is not a
query of this form.

### 1.5 Answer variables, tuples, candidates, the answer set

Replace the fixed `P1` by a variable `y` and list `y` at the end:

```
Q[>=]^{2/3} x (leaf_descendant_of(x, y), high_loss(x))(y)
```

The question becomes "Which nodes have a high loss in at least two thirds of
their leaves?"

- `y` is an **answer variable**: a variable left open, for whose values the
  query asks.
- A **tuple** holds one value per answer variable. Here a tuple is one node.
- A **candidate** is a tuple that has not been tested yet.
- The **answer set** holds the tuples for which the query is satisfied. Here it
  is `{P1}`: `P1` has 2 of 3, `P2` has 1 of 2.

The paper (Fermüller, Hofer, Ortiz) defines the test for one tuple in its
Definition 2. The definition requires a non-empty range: "Let S ⊆ ADom(D) with
S ≠ ∅". So a tuple whose range is empty is never an answer.

### 1.6 The model and the dispatcher

The **model** is the data a query runs against. The engine reaches it through a
**dispatcher**, which is code the consumer writes. Today the dispatcher answers
one question at a time:

```
evalPredicate(leaf_descendant_of, [a, P1])  →  true
```

It has no call that returns an extension.

### 1.7 Prolog's terms

- A **clause** is a list of atoms, each possibly negated, joined by "or".
- A **Horn clause** is a clause with at most one atom that is not negated. It
  reads as a **rule**: "this atom holds if those atoms hold".
- A **goal** is an atom with open variables that Prolog is asked to make true.
- **Unification** matches a goal against a fact by finding values for the
  variables. The values found are a **substitution**.
- **Backtracking** is Prolog's search through rules: it tries one rule, and
  when that fails it returns and tries the next.

A rule and a goal, in Prolog's own notation:

```
leaf_descendant_of(X, Y) :- leaf(X), descendant_of(X, Y).    a rule
?- leaf_descendant_of(X, p1).                                a goal
```

The rule is part of the stored knowledge. It says when the predicate is true.
The goal is a question. It asks for which `X` the predicate is true. An atom
with an answer variable, such as `leaf_descendant_of(x, y)` in a query, is a
goal and never a rule.

---

## 2. Where we are now

### 2.1 The engine tests one tuple per call

`VagueSemantics.evaluateTyped` takes a value for each answer variable and says
whether the query is satisfied for that one tuple. For `y = P1` the query of
1.5 returns satisfied. For `y = a` the range is empty, and the engine returns
"not satisfied". From `core/src/main/scala/vql/typed/TypedSemantics.scala`:

```scala
/** The result of a query whose range holds no element: not satisfied, over a domain of size 0. */
```

No entry point returns the answer set. A query may hold at most four answer
variables (`ParsedQuery.MaxAnswerVariables`). The paper sets no such limit.

### 2.2 Register refuses a query with answer variables

Register passes an empty tuple and refuses a query that names an answer
variable before it reaches the engine. So no user can ask a "which" question
today.

### 2.3 The method we know costs one test per candidate

To compute the answer set of the query in 1.5 with today's calls:

1. Every one of the seven nodes is a candidate for `y`.
2. For each candidate the range is found by asking the dispatcher
   `leaf_descendant_of(x, y)` for each of the seven `x`.

That is 49 questions. Five candidates are leaves, their range is empty, and 35
of the 49 questions are wasted. With four answer variables over 1 000 nodes the
candidates number 10^12.

---

## 3. The questions of the discussion, answered

### 3.1 Can Harrison's code be used?

John Harrison's book is the source of the engine's foundation. Its OCaml code
is checked out under `temp/ocaml-logic-examples/OCaml`.

One idea from it applies, and no code. `prolog.ml` shows that Prolog does not
try values for the open variables of a goal. It matches the goal against the
stored facts, and each match gives values. Applied to the query of 1.5:
matching `leaf_descendant_of(x, y)` against the facts gives the five pairs, and
only `P1` and `P2` occur as `y`.

The code itself does not fit. It needs the data as a list of clauses, and ours
sits behind the dispatcher. It stops at the first answer, and we need all. The
rest of the book proves formulas in all models or decides arithmetic, and our
question is about one finite model.

### 3.2 Is a Prolog search with backtracking needed?

No. Backtracking searches through rules. The engine holds no rules. Whatever
rule defines `leaf_descendant_of` is the consumer's own code behind the
dispatcher. The engine only asks questions. With facts only, matching a goal is
a lookup: "list the values that make this atom true".

That lookup is the listing call of section 4.2.

### 3.3 May candidates be taken from any atom that mentions `y`?

No. The place of the atom decides it. Three rules, each with an example.

**Rule 1. An atom in the range that is not negated gives the candidates.**

"Which nodes have a high loss in at least two thirds of their leaves?"

```
Q[>=]^{2/3} x (leaf_descendant_of(x, y), high_loss(x))(y)
```

The facts name `P1` and `P2` as `y`. The answer set is `{P1}`. A leaf was never
a candidate. Its range is empty, so the paper excludes it and nothing is lost.

**Rule 2. An atom in the scope gives candidates only when a zero proportion
fails the quantifier.**

"Which nodes hold at least half of all leaves?"

```
Q[>=]^{1/2} x (leaf(x), leaf_descendant_of(x, y))(y)
```

The range is the five leaves for every `y`. `P1` holds 3 of 5 and passes. `P2`
holds 2 of 5 and fails. A leaf holds 0 of 5. Zero fails "at least half", so
dropping the leaves loses nothing. The answer set is `{P1}`.

"Which nodes hold at most a third of all leaves?"

```
Q[<=]^{1/3} x (leaf(x), leaf_descendant_of(x, y))(y)
```

`P1` and `P2` both fail. A leaf holds 0 of 5, and zero passes "at most a
third". The answer set is the five leaves. Taking candidates from the facts
would return the empty set, which is wrong.

**Rule 3. A negated atom gives no candidates.**

"Which nodes have a high loss in at least half of the leaves outside them?"

```
Q[>=]^{1/2} x (leaf(x) /\ ~leaf_descendant_of(x, y), high_loss(x))(y)
```

For `y = a` the range is all five leaves, and 3 of 5 pass. Every leaf is an
answer, and so are `P1` (1 of 2) and `P2` (2 of 3). The facts name only `P1`
and `P2`, so five answers would be missed.

### 3.4 Why are leaves returned for "at most a third of all leaves"?

The formula says "nodes", and a leaf is a node. Nothing in

```
Q[<=]^{1/3} x (leaf(x), leaf_descendant_of(x, y))(y)
```

says "portfolio". `y` has the sort `Node`, so all seven nodes are candidates.
The result is correct for the formula. It is wrong for a user who meant
portfolios.

### 3.5 Would typing `leaf_descendant_of` fix it?

Yes for this predicate, at a price that is too high. If the catalog declared it
as `(Leaf, Portfolio)`, `y` would have the sort `Portfolio` and only `P1` and
`P2` would be candidates.

The engine's sorts are flat. No sort contains another. `child_of(x, y)`,
`descendant_of(x, y)` and `p95(x, m)` must accept a leaf or a portfolio in one
place, which one flat sort `Node` allows and two flat sorts do not. So register
keeps one sort, and the formula says "portfolio" through the atom
`portfolio(y)`:

```
Q[<=]^{1/3} x (leaf(x) /\ portfolio(y), leaf_descendant_of(x, y))(y)
```

For `y = a` the atom `portfolio(a)` is false, the range is empty, and `a` is
not an answer. `P1` (3 of 5) and `P2` (2 of 5) fail. The answer set is empty,
which is what the user meant.

### 3.6 Are more sorts needed?

No. Every variable already has a sort, and every place of every predicate has
one. What was missing in 3.4 is a statement in the formula, and not a sort.

---

## 4. The direction

### 4.1 Ruled: an answer-set query names the kind of each answer variable

This is decision `ASE-D-6` of `docs/PLAN-answer-set-enumeration.md`, ruled on
2026-12-07.

The entry point that returns an answer set refuses a query when an answer
variable occurs in no atom of the range that is not negated. The refusal names
the variable. The test for one tuple, `evaluateTyped`, is not changed.

Example. A user asks "Which portfolios hold at most a third of all leaves?" and
the formula arrives without the kind:

```
Q[<=]^{1/3} x (leaf(x), leaf_descendant_of(x, y))(y)
```

`y` occurs in the scope only. The query is refused, and the refusal names `y`.
The repaired formula of 3.5 adds `portfolio(y)` to the range and returns the
empty set.

A query about all nodes says so: `leaf(y) \/ portfolio(y)`. How "or" counts
under the rule is open (`ASE-D-7`).

### 4.2 Candidates come from a listing call

`docs/PLAN-predicate-satisfying-set.md` adds one call to the dispatcher:

```scala
def satisfyingCarriers(name: SymbolName, before: List[Value], after: List[Value]): Option[Set[Any]]
```

It returns every value for one open place of a predicate. `before` and `after`
hold the fixed arguments on either side of the open place. A dispatcher that
cannot answer returns `None`, and the engine falls back to asking one question
per element.

The query of 1.5 with the kind atom, step by step:

```
Q[>=]^{2/3} x (leaf_descendant_of(x, y) /\ portfolio(y), high_loss(x))(y)
```

1. **Candidates for `y`.** `portfolio(y)` is a range atom, not negated, and `y`
   is its only open place. `satisfyingCarriers(portfolio, Nil, Nil)` returns
   `P1`, `P2`.
2. **The range for `y = P1`.** Now `y` is fixed, so `leaf_descendant_of(x, P1)`
   has one open place. `satisfyingCarriers(leaf_descendant_of, Nil, List(P1))`
   returns `a`, `b`, `c`.
3. **The scope for `y = P1`.** `high_loss` is true for `a` and `b`. Two of
   three meets the quantifier. `P1` is an answer.
4. **The same for `y = P2`.** The range is `d`, `e`. One of two fails.

The answer set is `{P1}`.

This is the Prolog idea of 3.1 in the engine's own terms. The cost at each
stage, counted in dispatcher calls for candidates and ranges:

| Method | Calls |
|---|---|
| Today's calls, every node a candidate | 49 |
| Kind atom, one question per element | 7 for the candidates, 14 for two ranges |
| Kind atom and the listing call | 1 for the candidates, 2 for two ranges |

The kind atom removes candidates. The listing call removes the questions per
element. The two are separate, and the first is correct without the second.

### 4.3 Why this fits a model that translates sentences into formulas

The mid-term goal is a small language model that turns a user's sentence into a
formula, and a formula or a plan step back into a sentence. That is a separate
plan. This direction only keeps the ground ready for it.

The formula carries the whole meaning of the question. Each part of the
sentence maps to one part of the formula, in both directions:

| Sentence | Formula |
|---|---|
| "which portfolios" | `portfolio(y)` in the range |
| "of their leaves" | `leaf_descendant_of(x, y)` in the range |
| "have a high loss" | `high_loss(x)` in the scope |
| "at least two thirds" | `Q[>=]^{2/3}` |

A formula that leaves out the kind is refused with a typed refusal that names
the variable. A model can repair a refusal. It cannot repair a wrong answer
that carries no signal.

No rule is hidden in the engine. The engine does not drop a node because it has
nothing under it. If it did, the formula would no longer say what is returned,
and no translation of the formula back into a sentence could be correct.

---

## 5. The plans and their order

### 5.1 What each plan holds

| Plan | State | What it adds here |
|---|---|---|
| `docs/archive/plans/DONE_PLAN-printer-round-trip.md` | done | The limit of four answer variables, and `evaluateTyped` without defaults |
| `docs/archive/plans/DONE_PLAN-no-default-parameters.md` | done, 0.25.0 | Removed the `Nil` default of `answerVars`, so a query always states its answer variables |
| `docs/PLAN-predicate-satisfying-set.md` | proposed | The listing call of 4.2 |
| `docs/PLAN-answer-set-enumeration.md` | stub | The entry point that returns an answer set, and the rule of 4.1 |
| register, `docs/dev/plans/PLAN-QAV-QUERY-ANSWER-VARIABLES.md` | open decisions | Register stops refusing a query with answer variables and calls the new entry point |
| The translating model | not written | Uses the mapping of 4.3 and the typed refusals |

### 5.2 The order, and the reason for each step

The order is a recommendation of this document's author, and not a ruling.

1. **Finish the printer round-trip plan.** Its work is uncommitted and its
   reviews are outstanding. Every later plan edits the same files.
2. **The no-default-parameters plan.** It is small and independent. After it, a
   query cannot omit its answer-variable list by accident.
3. **The predicate-satisfying-set plan.** The answer-set plan is correct
   without it, as the middle row of the table in 4.2 shows. Its cost depends on
   it, so the cost can only be measured once it exists.
4. **The answer-set plan.** Elevated from its stub once its open decisions are
   ruled.
5. **Register's plan.** It needs a published engine version that holds step 4.
6. **The translating model.** It needs "which" queries to work end to end.

### 5.3 What is still open in the answer-set plan

Seven decisions, all in `docs/PLAN-answer-set-enumeration.md`:

- `ASE-D-1`: for how many answer variables the entry point is built;
- `ASE-D-2`: whether an answer carries its proportion and its elements;
- `ASE-D-3`: what one refused tuple does to the whole answer;
- `ASE-D-4`: whether sampling is offered;
- `ASE-D-7`: the exact form of the rule of 4.1 for "or", and how candidates are
  obtained when the answer variable's only range atom also holds `x`;
- `ASE-D-8`: a limit on the number of candidates;
- `ASE-D-9`: answers that pass by chance when many candidates are tested under
  sampling.
