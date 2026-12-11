# Plan stub: One Argument Names Several Elements of a Sort

**Status:** STUB, 2026-12-09. It records the current understanding and the open
decisions. It does not pass the plan gate: it holds no final signature, eight
decisions are open, and it has no inventory. It authorizes nothing.
**Version this was read at:** 0.24.0, which is not released.
**Plan code:** `SVAT`, the initials of the filename slug
`set-valued-argument-term`. Decisions are `SVAT-D-<n>`.
**Origin:** `docs/PROMPT-SET-VALUED-ARGUMENT-TERM.md`, a feasibility request
written at 0.17.0. In the repository `register`,
`docs/archive/plans/DONE-PLAN-RISKTRANSFORM.md` §7.5.1 puts the form `{a,b}`
out of its scope and routes it to that prompt. `docs/scratch/QUERY-ANSWER-KINDS.md`
§4 in the same repository lists it as a limit of register's query language.
**Consumer plan:** none yet. Register writes one if a decision here changes
what it can express.

---

## 0. Executive summary

**The question.** A query applies functions and predicates to arguments, and
each argument is one term. Every term today stands for exactly one thing: one
variable, one quoted constant, one number, or one function application. No term
names several elements of a sort at once.

**Why it matters.** Register asks for a risk's loss under mitigations. A
mitigation is a measure that reduces risk. `p95(x, m)` is the 95th-percentile
loss of node `x` with mitigation `m` applied. Register can ask about no
mitigation, all applicable mitigations, or one mitigation. It cannot ask about
"mitigations `a` and `b` together", because `p95(x, {a, b})` has no term for
`{a, b}`.

**What this plan decides.** First, whether the engine changes at all
(`SVAT-D-1`). A consumer may already express a selection of fixed size with the
functions it declares today, and §3.1 is the check that settles whether it can.
If the engine changes, the remaining decisions fix how the set is written, how
its sort is declared, what may stand inside it, and what the dispatcher
receives.

**What this plan must stay in step with.** Five open plans touch the parser,
the catalog, the dispatcher or the refusals this plan would change. §2.5 names
the point of contact with each, and each of those plans names this one.

## 1. What this plan is for

A **set argument** is one argument of a function or a predicate that stands
for a finite set of elements of one sort, written in the query text. This
repository keeps no glossary, so the term is defined here. The question is whether
the engine admits one: parsed, type-checked by the binder, evaluated, and
handed to the dispatcher as one value.

Keeping the engine as it is remains a full option. The prompt it comes from
states: "If the feasibility finding is that the grammar stays as it is and
consumers express selection with existing machinery, that is a legitimate
outcome and register absorbs the cost on its side."

## 2. The current understanding

### 2.1 What a term is

`core/src/main/scala/logic/Term.scala` declares four cases:

```scala
case Var private[logic] (name: String)
case Fn private[logic] (name: String, args: List[Term])
case Const private[logic] (name: String)
case Numeral private[logic] (text: String)
```

`Term` is in the ported foundation. ADR-007 C8 states that it "holds `Var` and
`Fn` as the OCaml does, and two cases more", which are `Const` and `Numeral`.
A fifth case is a further departure from Harrison's `type term` and needs C8
amended.

Harrison writes a constant as `Fn(c, [])`, and the port keeps `nil` in that
form. So a list-like value can be held in the existing tree as a function
application with a reserved name, with no new case.

### 2.2 How a term is parsed

`TermParser.parseAtomicTerm` in `core/src/main/scala/parser/TermParser.scala`
reads a parenthesised term, a unary minus, a quoted literal, a function
application `f(...)`, or a bare word. Any other token throws `ParseFailure`
with "term expected".

The lexer already produces `Token.LBrace` and `Token.RBrace`. Only
`VagueQueryParser` reads them today, in the quantifier header `^{k/n}`:

```scala
case Token.Word("Q") :: Token.LBracket :: opTok :: Token.RBracket ::
    Token.OpSym("^") :: Token.LBrace :: rest =>
```

So `{a, b}` in a term position is refused today with "term expected".

### 2.3 How a term is bound, and what it evaluates to

`QueryBinder.bindTermExpected` in `core/src/main/scala/vql/typed/QueryBinder.scala`
binds each term against one expected sort. A variable takes the expected sort.
A `Const` is looked up in `catalog.constants`, then in the sort's literal
validator. A `Numeral` goes to the validator. A `Fn` is looked up in
`catalog.functions`, and its argument count must equal its signature's:

```scala
case Some(sig) if sig.params.length != args.length =>
  Left(List(TypeCheckError.ArityMismatch(SymbolText.of(name), SymbolKind.Function, sig.params.length, args.length)))
```

A signature names one sort per parameter, and a symbol has one signature,
because `TypeCatalog.functions` is a `Map[SymbolName, FunctionSig]`:

```scala
case class FunctionSig(params: List[TypeId], returns: TypeId)
case class PredicateSig(params: List[TypeId])
```

A sort is a `DomainType` or a `ValueType` (`TypeDecl` in
`core/src/main/scala/vql/typed/TypeDefs.scala`). Only a `DomainType` is
quantified over, and the binder refuses `∃` over a value type with
`TypeCheckError.TypeNotQuantifiable` (ADR-014).

Evaluation turns each term into a `Value(sort: TypeId, raw: Any)`, declared in
`core/src/main/scala/vql/typed/RuntimeModel.scala`. The dispatcher reads the
payload through `Extract[A]` (ADR-015).

### 2.4 What register does today

Register's value functions take the selection in their last argument, of sort
`Mitigation`. Its `MitigationSelectionScan`, in register's
`modules/server/src/main/scala/com/risquanter/register/services/QueryServiceLive.scala`,
reads the bound query before evaluation and computes the loss for every
selection the query can reach:

```scala
case BoundTerm.ConstRef(ValuationBasis.Inherent.symbol, _) => Set(MitigationSelection.Inherent)
case BoundTerm.ConstRef(ValuationBasis.Residual.symbol, _) => Set(MitigationSelection.Residual)
case BoundTerm.VarRef(BoundVar(_, sort)) if sort == RiskTreeKnowledgeBase.MitigationSort => everyMitigation
```

A variable bound by `∃m` therefore costs one computation per mitigation. A set
argument holding variables, as in `{m1, m2}`, would cost one per pair. That
bears on `SVAT-D-4`.

### 2.5 The open plans this plan must stay in step with

Each of these plans carries a section naming this plan. The point of contact:

| Plan | Where it meets this plan |
|---|---|
| `docs/PLAN-answer-set-enumeration.md` | It returns a set of values out of a query. This plan puts a set into a query. Both need one rule for the order of several values (ADR-025), and a set sort must be refused as an answer variable's sort as a value type is (`SVAT-D-7`) |
| `docs/PLAN-default-tolerance.md` | It may change the quantifier header `^{k/n}[ε]`, which holds the only braces the parser reads today. `SVAT-D-2` options A and B add braces in a term |
| `docs/PLAN-open-review-items.md` | Its T-020 gives one function for writing a `Double` in a text. A set argument printed back to text writes each element, and a decimal element goes through that function |
| `docs/PLAN-predicate-satisfying-set.md` | Its `satisfyingCarriers(name, before, after)` hands a consumer the other arguments as `List[Value]`. A set argument arrives there as one `Value` holding several elements (`SVAT-D-6`). Its private `ElementSet.Listed` holds a subset of a domain, and a family search for this plan's value starts there |
| `docs/PLAN-refusal-positions.md` | A set argument adds refusals: an unclosed brace, and under `SVAT-D-5` an empty or repeated element. Each refusal raised at a token reports that token's offset, under that plan's rule |

Since 0.25.0, `TypeCatalog.apply` and `MapDispatcher` have no default
parameters (`docs/archive/plans/DONE_PLAN-no-default-parameters.md`). `SVAT-D-3`
option C changes the parameter type of `FunctionSig` and `PredicateSig`, quotes
those signatures as they now are, and writes no default.

## 3. What would have to be built

A sketch, for the case `SVAT-D-1` is ruled B or C. Every signature is written
out when the plan is elevated.

1. **The parser** reads the set argument in a term position (`SVAT-D-2`). The
   nesting count of ADR-024 covers it, because a brace adds a level of the
   tree.
2. **The tree** holds it, as a new `Term` case or as a function application
   with a reserved name (`SVAT-D-2`).
3. **The catalog** declares which parameters take a set, and of which element
   sort (`SVAT-D-3`).
4. **The binder** checks each element against the element sort, and refuses
   what `SVAT-D-4` and `SVAT-D-5` exclude. Each refusal is a `TypeCheckError`
   case in `vql.error` (ADR-023).
5. **Evaluation** evaluates each element and builds one `Value` (`SVAT-D-6`).
   The dispatcher reads it through an `Extract` instance for a set.
6. **The printer** writes the set argument back, so a printed query parses to
   the same tree (ADR-026).
7. **The documents.** `README.md`, `docs/VagueQuantifiers.md` and
   `docs/Architecture.md` describe the new term.

### 3.1 Task: does a fixed-size selection work today

**The premise.** Since 0.19.0 a function may return a domain sort. A consumer
could then declare `both: (Mitigation, Mitigation) → Mitigation` and write:

```
∃m1 . ∃m2 . mitigation_named(m1, "A") ∧ mitigation_named(m2, "B") ∧ p95(x, both(m1, m2)) < 500000
```

The binder binds `both(m1, m2)` through the `Fn` arm of §2.3, and evaluation
hands the dispatcher one value for the pair. If this works, option A of
`SVAT-D-1` costs the consumer one function per set size and one computation
per pair, and costs the engine nothing.

**The check.** A test in `core/src/test/scala/vql/typed/` builds a catalog with
a domain sort, a function of two arguments returning that sort, and a function
reading it, then parses, binds and evaluates the query above. It is unverified
until that test runs. No option of `SVAT-D-1` is ranked before it.

## 4. Open decisions

All eight are open. Each is ruled after §3.1 has run.

### SVAT-D-1 — whether the engine changes — OPEN

- **A) No engine change.** A consumer declares a function per set size, as in
  §3.1, or computes the selection on its own side. The engine's grammar, types
  and dispatcher stay as they are.
- **B) A set argument.** The engine parses, binds and evaluates a term that
  names several elements. §3 is built.
- **C) A symbol with any number of arguments.** A signature may end in a
  parameter that repeats, so `p95(x, a, b)` passes the selection as trailing
  arguments. `TypeCatalog`'s one argument count per symbol changes.

Decisions 2 to 8 arise only if B is ruled. Under C, decisions 4 and 5 still
arise.

### SVAT-D-2 — how the set is written and held in the tree — OPEN

- **A) Braces, held as a new `Term` case.** `{a, b}`. `TermParser` gains an
  arm. ADR-007 C8 and ADR-026 are amended for a fifth case.
- **B) Braces, held as a function application with a reserved name.** `{a, b}`
  parses to `Fn("{}", [a, b])`, in Harrison's way of writing `nil`. No query
  text can produce the name `{}` as a word, so no consumer symbol collides with
  it. `Term` keeps four cases, and `TermParser` still gains an arm.
- **C) A reserved word, with no parser change.** `set(a, b)` parses as a
  function application today. The binder treats the one symbol `set` as taking
  any number of arguments. The word is reserved, so a consumer can no longer
  declare a symbol of that name.

### SVAT-D-3 — how a parameter is declared to take a set — OPEN

- **A) A new sort kind.** `TypeDecl` gains a case for a sort whose values are
  sets of one element sort, and a signature names that sort as it names any
  other.
- **B) A derived sort.** Every domain sort has a set sort derived from it by
  the catalog, with no declaration by the consumer.
- **C) A parameter marker.** A signature's parameter says "one element of `S`"
  or "a set of `S`". No new sort exists. `FunctionSig.params` and
  `PredicateSig.params` change type.

### SVAT-D-4 — what may stand inside the set — OPEN

- **A) Only constants and literals.** The set is fixed by the text, and a
  consumer can read it before evaluation.
- **B) Also variables bound by a quantifier.** `{m1, m2}` ranges over pairs.
  A consumer that computes ahead, as register does (§2.4), computes one result
  per combination.
- **C) Also function applications.**

### SVAT-D-5 — an empty set, and an element written twice — OPEN

An empty set:

- **A) Refused at bind.**
- **B) Admitted,** and handed to the dispatcher as a set with no elements.

An element written twice, as in `{a, a}`:

- **A) Refused at bind.**
- **B) Collapsed to one.**

### SVAT-D-6 — the value the dispatcher receives — OPEN

- **A) `Value(sort, raw)` with a `Set` of the elements' payloads.**
- **B) A `Vector[Value]` in the order written.**
- **C) A `Vector[Value]` in the declared order of the element sort's domain**
  (ADR-025). The same set written in two orders gives the same value.

### SVAT-D-7 — whether a set sort is quantified over — OPEN

- **A) Never.** A set argument is written in the text only. `∃s` over a set
  sort is refused with `TypeNotQuantifiable`, as a value type is.
- **B) Over a list of sets the consumer registers,** as it registers a domain
  today. Every subset of n elements is 2^n sets, so the consumer chooses which.

### SVAT-D-8 — the record that states the rule — OPEN

- **A) A new decision record** for set arguments, placed in all four layers of
  `vql-adr-constraints`.
- **B) Amendments only,** to ADR-014 for the sort kinds, ADR-015 for the
  extraction, ADR-026 and ADR-007 C8 for the tree.

## 5. What register must do

Nothing until `SVAT-D-1` is ruled. If it is ruled A, register keeps its
`MitigationSelectionScan` and may declare a function per set size. If B or C,
the release's `CHANGELOG.md` states the pin bump and the selection form.
Nothing is written into register's task list.

## 6. ADR alignment, file inventory, verification plan, consumer-document impact

Not yet written. The records known to bear on it: ADR-007 C8 and ADR-026 for
`Term` and the printer, ADR-002 and ADR-022 for the parser and its refusals,
ADR-024 for the nesting count, ADR-001 and ADR-014 for the catalog and the
binder, ADR-015 for the extraction, ADR-020 for where the binder accumulates
errors over the elements, ADR-023 for each new error case, and ADR-025 for the
order of several values. ADR-016 is Proposed, and bears on the payload's typing
once accepted. The consumer documents a set argument would make stale: the term
grammar in `docs/VagueQuantifiers.md`, the package map in `docs/Architecture.md`,
and the syntax section of `README.md`.
