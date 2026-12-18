# Implementation Plan: Category Theory in the Interpreter

**Status:** DECIDED AGAINST (ruled 2026-12-18). Neither phase was run. Nothing
in this document is implemented, and it confers no plan coverage. The text
below the next rule is the draft of 2026-12-17, kept as written.

## Why this plan was decided against

**The gains the draft expected.**

- One fold for each formula tree would hold the recursion over the ten cases
  once. Today that recursion is written out in six files: `logic/FOLUtil.scala`,
  `printer/FOLPrinter.scala`, `semantics/FOLSemantics.scala`,
  `vql/fragment/FragmentCheck.scala`, `vql/typed/QueryBinder.scala` and
  `vql/typed/TypedSemantics.scala`. A new case is added in each.
- The truth algebra, the quantifiers as folds and the absorbing element would
  give names to structures the evaluator already has. They add no behaviour.
- Semiring semantics would let one evaluation return an account of its result,
  such as which elements it rests on, in place of a truth value alone.

**The considerations that decided it.**

- Production interpreters are mostly written as a direct recursive function
  with a `match` over the tree. `TypedSemantics.evalFormula` is written that
  way. Fast interpreters compile to bytecode or to closures. Folds, algebras
  and semiring semantics are common in typed functional programming (Haskell,
  Scala) and in database and provenance research. They are not the mainstream
  of interpreter engineering. Section 5.8 of the draft already recommends
  against a recursion-scheme library, tagless final and free monads for this
  engine.
- The gain is narrow. Only the first item above removes code. The others name
  what exists.
- The evaluator is the consumer with the least to gain. `evalFormula` skips the
  right operand of `And` after a left `Known(false)`. A fold that evaluates
  both operands first would run the right operand, and where the right operand
  fails it would return a `QueryError` in place of `Known(false)`. A fold keeps
  today's result only if it hands the right operand over unevaluated, and that
  form is harder to write than the direct recursion it would replace.
- The behaviours the review was to examine are intended. The `And` rule is
  correct, because `false` is the absorbing element of conjunction. `conjoin`
  of two unknowns returning the left one is a legitimate choice.

**What stays open outside this plan.** `docs/TODOS.md` entries T-022 (the two
formula trees), T-023 (the comment on `Interpretation.combine`) and T-024
(`QueryBinder.bind`) stand on their own and do not depend on this plan.

---

**Status of the draft as written:** DRAFT (written 2026-12-17). This document
confers no plan coverage. It holds a review to run (Phase 1) and the outline of
a design that the review writes (Phase 2). No signature in it is approved.
Phase 1 edits no file under `core/`, `project/`, `build.sbt` or `.github/`.
**Version this was read at:** 0.25.0.
**Target version:** none yet. Phase 1 states it, because it depends on whether
Phase 2 changes a public type.
**Plan code:** `CTI`, the initials of the filename slug
`category-theory-interpreter`. Decisions are `CTI-D-<n>`.
**Origin:** the user's request of 2026-12-17. The engine was ported from a
handbook of logic and then engineered on that basis. Its core is now settled
and is to be preserved. The request asks whether the constructs of algebra and
category theory that modern interpreter design uses would benefit this code,
and asks for a plan in two phases: a review that decides whether the work makes
sense, and then a design of the steps, written into the same document.
**Records this plan creates and amends:** none in Phase 1. Phase 1 states which
records Phase 2 creates or amends.

---

## 0. Executive summary

**The idea under review.** An interpreter has two parts. The first is the
syntax: a tree of formulas. The second is a meaning for each tree. Algebra
states the relation between them in one sentence: the syntax tree is the
*initial algebra* of its signature, and a meaning is a *homomorphism* out of
it. The next two paragraphs define both terms.

A *signature* is the list of ways to build a formula: `True`, `False`, an atom,
`Not` of one formula, `And` of two, and so on. An *algebra* of that signature
is a result type `R` together with one function for each of those ways:
a value of `R` for `True`, a function `R => R` for `Not`, a function
`(R, R) => R` for `And`. The syntax tree is one such algebra, in which each
function builds a node. It is called *initial* because exactly one
structure-preserving function leads from it to any other algebra. That
function is the *fold*: it replaces each node by the algebra's function for
that node, from the leaves up.

A *homomorphism* is a function that gives the same result before and after an
operation. For evaluation it reads: the truth of `And(p, q)` is the
conjunction of the truth of `p` and the truth of `q`. An interpreter written
as a fold has this property by its form. An interpreter written as a
hand-made recursion has it only if every case was written correctly.

**What the code does today.** The engine has two formula trees with the same
ten cases, `logic.Formula[A]` and `vql.typed.BoundFormula`. Each job over a
formula is a recursion written by hand: free variables, printing, the fragment
check, binding, and two evaluators. No shared fold exists. §4 quotes the code.

**What the review may recommend.** Four constructs, each with a site in this
code, and a fifth that is a larger step:

1. One fold for each formula tree, and each recursion rewritten as an algebra
   passed to it.
2. Evaluation stated as a homomorphism into a truth algebra, with the Boolean
   algebra and the three-valued algebra as two instances.
3. The two quantifiers as folds of `conjoin` and `disjoin` over the domain,
   which removes the `decisive: Boolean` parameter of `quantify`.
4. The absorbing element named as the one licence for stopping early.
5. Semiring semantics: evaluation into a semiring, of which counting is the
   instance a vague quantifier already uses.

**What this document does not recommend.** A recursion-scheme library, the
tagless-final encoding, and free monads. §5.8 gives the reason for each.

**What needs a ruling.** Merging the two trees into one changes a public type.
`docs/TODOS.md` T-022 holds that question. Phase 1 answers its facts and
presents the choice. Nothing here assumes the merge.

---

## 1. Requirements

1. The settled core is preserved. Phase 1 names what "the core" is, as a list
   of public types and functions, before any construct is judged against it.
2. A construct is adopted only where it removes code that exists today or
   makes a law hold by form that today holds by care. A construct that only
   renames what the code already does is not adopted.
3. Observable behaviour does not change unless a decision rules it: the same
   results, the same refusals, the same order of evaluation where a defect or
   a refusal makes that order visible.
4. Every claim about the literature is checked against its source before
   Phase 2 leans on it. §5.7 lists them as unchecked.
5. Phase 1 writes Phase 2 into this document. Phase 2 is then brought to the
   plan gate of `CLAUDE.md` and presented for approval. No code is written
   before that approval.

---

## 2. Decisions for the user

None is open today, because none can be presented yet. Each of the three below
rests on a premise that Phase 1 checks. Phase 1 presents each one that
survives, in decision-guide format, at its end.

- **`CTI-D-1` — which constructs are implemented.** One answer for each of the
  five constructs of §0: implement, or do not. Phase 1 gives, for each, the
  code it removes and the behaviour it risks.
- **`CTI-D-2` — whether the two formula trees become one.** The facts are
  question Q4 of Phase 1 and `docs/TODOS.md` T-022.
- **`CTI-D-3` — whether semiring semantics is in this plan, in a plan of its
  own, or not pursued.** It is the only construct that adds a capability
  rather than restating existing code.

---

## 3. ADR compliance review (planning phase)

**Not run yet.** It is step 1 of Phase 1, and its result is written here.

The records it reads in full, with the reason each bears on the question:

| Record | Why it bears |
|---|---|
| `docs/ADR-001.md` | §3 defines the typed intermediate language, which is `BoundFormula` |
| `docs/ADR-004.md` | "Tagless Initial Architecture": data as algebraic data types, operations as objects, and no import of `vql.*` from the foundation packages. It decides where a fold may live. |
| `docs/ADR-015.md` | the erased carrier `Any` at `Value.raw`, which an algebra's result type meets |
| `docs/ADR-020.md` | where the binder accumulates errors and where it sequences |
| `docs/ADR-024.md` | the bound on nesting depth, which is what keeps a recursion within the stack |
| `docs/ADR-025.md` | Kleene's strong three-valued logic, which is the truth algebra of the typed evaluator |
| `docs/ADR-026.md` | the printer and the parser as an inverse pair, which a printing algebra must keep |

`vql-adr-constraints` routes to any further record. Phase 1 reads its Layer 1
activity for this work and adds what it names.

---

## 4. Current behaviour (grounding)

Read from the sources at version 0.25.0 on 2026-12-17. Paths are under
`core/src/main/scala/`.

**Two trees, ten cases each.** `logic/Formula.scala`:

```scala
enum Formula[+A]:
  case False
  case True
  case Atom(value: A)
  case Not(p: Formula[A])
  case And(p: Formula[A], q: Formula[A])
  case Or(p: Formula[A], q: Formula[A])
  case Imp(p: Formula[A], q: Formula[A])
  case Iff(p: Formula[A], q: Formula[A])
  case Forall private[logic] (x: String, p: Formula[A])
  case Exists private[logic] (x: String, p: Formula[A])
```

`vql/typed/BoundQuery.scala`:

```scala
enum BoundFormula:
  case True
  case False
  case Atom(value: BoundAtom)
  case Not(p: BoundFormula)
  case And(p: BoundFormula, q: BoundFormula)
  case Or(p: BoundFormula, q: BoundFormula)
  case Imp(p: BoundFormula, q: BoundFormula)
  case Iff(p: BoundFormula, q: BoundFormula)
  case Forall(v: BoundVar, body: BoundFormula)
  case Exists(v: BoundVar, body: BoundFormula)
```

They differ in the atom's payload and in how a quantifier holds its variable.

**The recursions.** `grep -rln "case Iff\|Iff(" core/src/main/scala` names
`logic/FOLUtil.scala`, `printer/FOLPrinter.scala`,
`semantics/FOLSemantics.scala`, `vql/fragment/FragmentCheck.scala`,
`vql/typed/QueryBinder.scala` and `vql/typed/TypedSemantics.scala`, beside the
two declarations, the parser, the token kinds and a demo. Phase 1 counts the
recursions in each file. No function named `fold`, `onatoms` or `overatoms`
was found.

**Two evaluators.** `semantics/FOLSemantics.scala` has `holds`, which returns
a `Boolean` and throws on a failure. `vql/typed/TypedSemantics.scala` has
`evalFormula`, which returns `Either[QueryError, Truth]`. `Truth` is
`Known(value)` or `Unknown(refusal)`.

**The typed evaluator's connectives.** From `TypedSemantics.scala`:

```scala
      case BoundFormula.And(p, q)       =>
        evalFormula(p, env, model).flatMap {
          case Truth.Known(false) => Right(Truth.Known(false))
          case left               => evalFormula(q, env, model).map(conjoin(left, _))
        }
```

```scala
  private def conjoin(left: Truth, right: Truth): Truth =
    (left, right) match
      case (Truth.Known(false), _) | (_, Truth.Known(false)) => Truth.Known(false)
      case (Truth.Known(true), _)                            => right
      case (unknown: Truth.Unknown, _)                       => unknown
```

Three facts follow from these lines, and Phase 1 keeps each.

- A left operand that is `Known(false)` stops the evaluation of `And`. The
  right operand is then not evaluated, so a defect it would raise is not
  raised.
- `conjoin` of two unknown values returns the left one. The operation is
  therefore commutative in the truth it reports and not in the refusal it
  carries.
- `Known(true)` is the neutral element of `conjoin`, and `Known(false)` is its
  absorbing element. `disjoin` mirrors both.

**The quantifiers.** One function serves both, selected by a flag:

```scala
      case BoundFormula.Forall(v, body) => quantify(body, v, env, model, decisive = false)
      case BoundFormula.Exists(v, body) => quantify(body, v, env, model, decisive = true)
```

Its scaladoc states the rule: "The first binding whose body is
`Known(decisive)` decides. Otherwise the result is the first `Unknown` met,
else `Known(!decisive)`." Its inner loop `walk` is tail-recursive.

That rule is a fold of `disjoin` for `Exists` and of `conjoin` for `Forall`,
started from the neutral element and stopped at the absorbing element. For
`Exists` over a domain of three elements whose bodies give `Known(false)`,
`Unknown(r)` and `Known(true)`: `disjoin` of the three is `Known(true)`, and
`walk` returns `Known(true)` at the third element. With the third body
`Known(false)` instead, both give `Unknown(r)`.

---

## 5. The constructs under review

### 5.1 One fold for each tree

A fold takes one function for each case and applies them from the leaves up.
Each hand-written recursion over a formula then becomes a set of ten small
functions passed to it. A case added to the tree becomes a compile error at
the fold and at every algebra, and nowhere else.

A candidate form, written to give Phase 1 something to test. It is not a
specification:

```scala
// candidate for Phase 1 to judge, not an approved signature
def fold[A, R](formula: Formula[A])(algebra: FormulaAlgebra[A, R]): R
```

The matter Phase 1 must settle first is laziness. A fold that computes the
result of both children before calling the function for `And` evaluates the
right operand always. §4 shows that today's evaluator does not. So an
evaluating algebra needs the right child's result by name, or the fold is not
used for evaluation. The free-variable and printing recursions have no such
constraint.

### 5.2 Evaluation as a homomorphism into a truth algebra

A truth algebra is a type with a constant for true and false and an operation
for each connective. `Boolean` with `&&` and `||` is one. `Truth` with
`conjoin`, `disjoin` and `negate` is another. An evaluator written against the
algebra's interface serves both, and the two evaluators of §4 become two
instances.

What stands in the way is that the two evaluators differ in more than the
truth type. One throws and one returns `Either`. One walks `Formula[A]` and
one walks `BoundFormula`. Phase 1 states whether a shared evaluator survives
those differences or whether naming the algebra, without sharing the walk, is
the whole gain.

### 5.3 Quantifiers as folds

§4 shows that `quantify` computes a fold of `conjoin` or `disjoin` over the
domain. Written that way, `Forall` and `Exists` each name their operation, and
the `decisive: Boolean` parameter goes. The neutral element answers the empty
domain: `Forall` over nothing is `Known(true)`, which is what
`Known(!decisive)` gives today.

The fold has to stop at the absorbing element, as `walk` does, and has to
stay within the stack, as the tail-recursive `walk` does.

### 5.4 The absorbing element as the licence to stop early

An element `z` is absorbing for an operation when `z ⊕ x = z` for every `x`.
Stopping an evaluation early is correct exactly when the value in hand is
absorbing, because no later operand can change the result. Today the early
stops are written case by case in `evalFormula` and in `walk`. Stating the
absorbing element once, beside the operation, lets one helper do the stopping
and lets one law test cover it.

The law has a limit that Phase 1 records: it speaks of the truth value. A
right operand that would raise a defect is not evaluated after a stop, so the
stop is visible in the `Either`. That is today's behaviour and it is kept.

### 5.5 Semiring semantics

A *semiring* is a type with two operations, written `+` and `×`, where `+` is
a commutative monoid, `×` is a monoid, `×` distributes over `+`, and the
neutral element of `+` is absorbing for `×`. Evaluating a formula into a
semiring maps `Or` and `Exists` to `+`, and `And` and `Forall` to `×`. The
Boolean semiring gives ordinary truth. The semiring of natural numbers counts
the ways a formula holds. A semiring of sets of facts records which facts a
result depended on, which the literature calls provenance.

A vague quantifier already counts: it reports the share of the range for which
the scope holds, and `ProportionEstimate` adds counts. So counting is in the
engine as a separate mechanism beside evaluation. Semiring semantics would
make it one instance of evaluation.

This is the largest of the five and the only one that adds a capability. Two
facts limit it and Phase 1 checks both. Negation has no place in a plain
semiring, and the engine has `Not`, `Imp` and `Iff`. The three-valued `Truth`
has to be shown to be a semiring before it is used as one, and its `conjoin`
is not commutative in the refusal it carries.

### 5.6 What each construct is worth, in one line each

| Construct | Code it would remove | Law it would make hold by form |
|---|---|---|
| One fold for each tree | the case analysis in each recursion over a formula | every case is handled once |
| Truth algebra | at most one of the two evaluators' connective cases | evaluation is a homomorphism |
| Quantifiers as folds | the `decisive` flag and its two-way reading | the empty domain gives the neutral element |
| Absorbing element | the early-stop arms written case by case | a stop never changes the truth value |
| Semiring semantics | none; it adds an instance | counting and truth agree on the same formula |

Each cell is a claim for Phase 1 to confirm or strike.

### 5.7 The trend, and the sources

Category theory has been part of interpreter and compiler design for decades,
and its use in mainstream functional code has grown. The statements below are
from memory. None was checked against its source for this document. Phase 1
checks each one it leans on, and strikes the rest.

- Goguen, Thatcher, Wagner and Wright, "Initial Algebra Semantics and
  Continuous Algebras", 1977: syntax as an initial algebra and semantics as
  the unique homomorphism out of it.
- Meijer, Fokkinga and Paterson, "Functional Programming with Bananas, Lenses,
  Envelopes and Barbed Wire", 1991: the fold and its relatives as named
  recursion schemes.
- Carette, Kiselyov and Shan, "Finally Tagless, Partially Evaluated", 2009:
  an interpreter as an algebra with no syntax tree.
- Najd and Peyton Jones, "Trees that Grow", 2017: one tree declaration serving
  several compiler phases through type-level extension points. It bears on
  `CTI-D-2`.
- Darais, Labich, Nguyễn and Van Horn, "Abstracting Definitional
  Interpreters", 2017: one interpreter reused for several semantics.
- Green, Karvounarakis and Tannen, "Provenance Semirings", 2007, and Grädel
  and Tannen's later work on semiring semantics for first-order logic.
- Harrison, "Handbook of Practical Logic and Automated Reasoning", 2009, whose
  OCaml code this engine was ported from, defines helpers named `onatoms` and
  `overatoms` that map and fold over the atoms of a formula. The port has
  neither.

### 5.8 What is not recommended

- **A recursion-scheme library.** It expresses the tree as a fixed point of a
  functor, which changes the declaration of both trees and every pattern match
  on them. A fold written by hand for each tree gives the same guarantee with
  no dependency. The project's rules on dependencies also apply.
- **The tagless-final encoding.** It removes the syntax tree. This engine
  needs the tree as data: it prints it, checks its fragment, binds it and
  hands the bound tree to a consumer. `docs/ADR-004.md` rules the initial
  encoding.
- **Free monads.** They sequence effects described as data. The evaluator's
  only effect is refusal, which `Either` carries.

### 5.9 The two trees

Three ways to end the duplication of §4 exist, and Phase 1 states the facts
for each without choosing:

- one tree with a second type parameter for the variable position, so that
  `Formula[BoundAtom, BoundVar]` is the bound tree;
- two trees and one fold shape shared by both through a small interface;
- two trees and two folds, which removes the duplication inside each tree's
  recursions and leaves the pair.

The first changes `BoundFormula`, which is public. `docs/TODOS.md` T-021
records that register, the downstream consumer, pattern-matches on the bound
tree's terms in its `MitigationSelectionScan`. So the first is a breaking
change for register, and the choice is `CTI-D-2`.

---

## 6. Implementation phases

### Phase 1 — the review that decides whether this is worth implementing

Phase 1 reads and writes documents only. It changes this file and
`docs/TODOS.md`. It runs the existing suite once to record a green baseline.

**Steps.**

1. Run the planning-phase ADR review of §3 and write its result into §3.
2. Answer the questions below, each from the code, each with the lines quoted.
3. Check each source of §5.7 that an answer leans on.
4. Write the verdict table: for each construct of §5.6, adopt or do not, with
   the reason.
5. If at least one construct is adopted, write Phase 2 below in full and bring
   this document to the plan gate. If none is, set the status line to
   "CLOSED, not implemented", with the reasons, and stop.
6. Present the result and the surviving decisions, and halt.

**Questions.**

- **Q1 — the core.** Which public types and functions are the settled core
  that requirement 1 preserves? List them with their files.
- **Q2 — the recursions.** For each function that recurses over `Formula` or
  `BoundFormula`: its file, its result type, whether it needs the result of
  both children, whether it stops early, and whether it reads the subtree
  itself and not only the children's results. A function that reads the
  subtree is not a plain fold.
- **Q3 — laziness.** Does the evaluating fold of §5.1 keep the behaviour of
  §4, in which a right operand is not evaluated after a deciding left one?
  Write the fold's form that keeps it, and the test that pins it.
- **Q4 — the two trees.** The three checks of `docs/TODOS.md` T-022: which
  record requires a second tree, whether it is left over from the refactorings
  that introduced the typed intermediate language, and what each way of §5.9
  changes for register.
- **Q5 — the two evaluators.** Who calls `FOLSemantics.holds` and who calls
  `TypedSemantics.evalFormula`? Is the first one reachable from a consumer, or
  only from tests and the demo? If it has no consumer, the truth algebra of
  §5.2 has one instance, and requirement 2 strikes it.
- **Q6 — the laws of `Truth`.** Test `conjoin` and `disjoin` for
  associativity, for the neutral element and for the absorbing element, over
  all values including two different unknowns. State which laws hold for the
  truth and which also hold for the refusal carried.
- **Q7 — the quantifier fold.** Does a fold of `conjoin` from `Known(true)`,
  stopped at `Known(false)`, return for every domain what `quantify` returns
  with `decisive = false`? Include the empty domain, a domain with two
  different unknowns, and a body that returns a `Left`.
- **Q8 — the stack.** What depth do `docs/ADR-024.md`'s limits allow, and does
  a fold stay within the stack at that depth on both platforms the build
  targets?
- **Q9 — semiring semantics.** Is `Truth` a semiring under `disjoin` and
  `conjoin`? How would `Not`, `Imp` and `Iff` be handled? Does the counting
  that `ProportionEstimate` does equal evaluation in the semiring of natural
  numbers for a query without negation?
- **Q10 — the neighbours.** `docs/TODOS.md` T-023 and T-024 concern
  `Interpretation.combine` and `QueryBinder.bind`. State whether either
  changes an answer above. Neither is fixed by this plan unless Phase 2 says
  so.
- **Q11 — the consumer.** Which of the adopted constructs changes a public
  type or a public function's signature? That answer sets the target version.

**Exit criteria.** Every question has an answer with its evidence. §3 holds a
result for every record it names. The verdict table is written. Either Phase 2
is written in full, or the status line says the plan is closed.

### Phase 2 — the design, written by Phase 1

Empty until Phase 1 writes it. It is written here, in this document, under
this heading, and it holds what the plan gate of `CLAUDE.md` requires:

1. **Exact signatures** of every type and function added or changed, as
   Scala. Each new member carries its family-search outcome in the words of
   the global skill `family-search`, with the families of
   `.claude/skills/vql-algebraic-structure/SKILL.md`. Each operation carries
   its structure outcome in the words of the global skill
   `algebraic-structure`, naming the input its law was tested with.
2. **The file inventory**, proposed through `.claude/protocol/pending` for the
   user to apply.
3. **The ADR alignment**, including any record created or amended, and its
   place in `vql-adr-constraints`.
4. **The decisions** that remain, labelled `CTI-D-<n>`, or the statement that
   none remains.
5. **The steps**, one for each adopted construct, ordered so that each lands
   green by itself: the fold for a tree first, then each recursion moved to it
   one at a time, then the quantifier fold, then the absorbing-element helper.
6. **The verification plan**, with the law tests of Q6 and Q7 as permanent
   tests and the behaviour test of Q3.
7. **The consumer impact**, as §9 and §10.

A line saying `/plan-signature-review` is due accompanies the presentation of
Phase 2, because Phase 2 adds types and operations.

---

## 7. Verification plan

**Phase 1.** One command, for the baseline:

```bash
sbt test
# expected: ends in [success]
```

The searches that ground §4, run from the repository root:

```bash
grep -rln "case Iff\|Iff(" core/src/main/scala
# expected: the six files §4 names, with Formula.scala, BoundQuery.scala,
# FormulaParser.scala, TokenKind.scala and FOLDemo.scala

grep -rn "def fold\|onatoms\|overatoms" core/src/main/scala
# expected: no line that defines a fold over Formula or BoundFormula
```

**Phase 2.** Written by Phase 1. It holds at least `sbt test` ending in
`[success]` on both platforms, the law tests of Q6 and Q7, and the test of Q3.

---

## File inventory

**Phase 1** edits two files, and neither is in the gated region:

- docs/PLAN-category-theory-interpreter.md
- docs/TODOS.md

**Phase 2**: not yet known. Phase 1 proposes it.

---

## 9. Consumer-document impact

None in Phase 1. Phase 1 states whether Phase 2 changes `CHANGELOG.md`,
`docs/Architecture.md` or a decision record.

## 10. What register must do, named once

Nothing in Phase 1. If `CTI-D-2` is ruled for one tree, register's matches on
the bound tree change with it, and Phase 2 writes that into `CHANGELOG.md` as
the place this repository's `CLAUDE.md` names for the consumer's part.
