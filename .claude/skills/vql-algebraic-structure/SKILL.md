---
name: vql-algebraic-structure
description: "vql-engine's instances for the two global design checks: one existing operation for each structure of the algebraic-structure check, how this library states a structure without a typeclass library, its families for the family search, the two questions asked of every new field before a signature is written, and what the word validation means in its decision records. Read together with the global skills algebraic-structure and family-search, before writing the signatures of a plan, before a signature echo, before adding a type or a member, and when a review states a structure or a family-search outcome."
---

# Algebraic structure and family search — vql-engine's instances

The structure check, the structures, their laws and the four outcomes are in
the global skill `algebraic-structure` (`~/.claude/skills/algebraic-structure/SKILL.md`).
The family search and its four outcomes are in the global skill
`family-search` (`~/.claude/skills/family-search/SKILL.md`). This document
holds what is particular to vql-engine. It states no rule of its own.

## How a structure is stated here

This library uses no typeclass library. A structure is followed in the form of
the code, and its law is pinned by a test of the operation.

## One instance of each

As the code stood when this was written. Read the function before leaning on
the line.

- **Aggregation:** `ProportionEstimate` stores its counts and computes its
  share. Counts of disjoint samples add. Shares do not.
- **Validation:** `QueryBinder.both` binds the two sides of a connective
  against one environment and reports the errors of both (ADR-020). It is the
  accumulating combinator a recast to validation names.
- **Transformation:** `ParsedQuery.rangeVars` maps each free name of the range
  to a `VariableText`.
- **Sequencing:** `TypedSemantics.holds` reads a truth value and then decides
  from it whether to fail. The binder's environment-threaded points are
  sequencing by ruling: accumulation there reports errors the first one caused
  (ADR-020).
- **Traversal:** `TypedSemantics.elementsWhere` runs `holds` for each element
  in the domain's order and stops at the first refusal.
- **Inverse pair:** `FOLPrinter.print` and `FOLParser.parse`. The printer
  writes text the parser reads back as the same formula (ADR-026), and the
  round-trip tests of `FOLPrinterSpec` pin the law.
- **Totality:** `VariableText` holds only a name the query text can produce,
  so a function that takes one needs no guard on the name. A `require` on an
  argument marks an input type that is wider than the function (ADR-012 §1).
- **Tree fold:** `FOLUtil.fv` gives the free variables of a formula with one
  case for each constructor of `Formula`, and `fvFOL` calls it.
- **Homomorphism:** `TypedSemantics.evalFormula`. The truth of `And(p, q)` is
  `conjoin` of the truths of `p` and `q`. The same holds for `Or` with
  `disjoin` and for `Not` with `negate`.
- **Monoid of transforms:** none here.
- **Absorbing element:** `Truth.Known(false)` under `conjoin` and
  `Truth.Known(true)` under `disjoin`. It is what permits `evalFormula` to
  stop at the first deciding operand.
- **Kleisli composition:** not settled. `QueryBinder.bind` returns
  `Either[List[TypeCheckError], BoundQuery]` and `TypedSemantics.evaluate`
  returns `Either[QueryError, EvaluationOutput[Value]]`, so the two steps do
  not share one refusal type. Read `VagueSemantics.evaluateTyped` before
  stating this line.
- **Representable against meaningful:** `Truth` as `Known(value)` or
  `Unknown(refusal)`, in place of a `Boolean` beside an optional refusal.
- **Value with its account:** `EvaluationOutput`, which holds the result
  together with the range elements and the satisfying elements it was read
  from.
- **Equality and canonical form:** the list-as-set helpers of `FOLUtil` keep
  insertion order, so two equal sets can be unequal lists. A caller sorts
  before comparing.

## Before the signature

Two questions are asked of every new field, parameter and case before its
signature is written. `vql-code-quality-review`, Pass 0a, asks the same two at
review.

- **Is it a sort or a symbol?** Then it is a `TypeId` or a `SymbolName` from
  `vql.id`, never a `String` (ADR-001, ADR-023).
- **Does it hold a part of the caller's query text?** Then it is a bounded
  text type: `WordText`, `DecimalText`, `LiteralText`, `VariableText` or
  `SymbolText` from `lexer/TokenText.scala`, or a `TokenKind`, which carries
  no text (ADR-022 §2). A `String` holding caller text has no bound.

## The word "validation" in this repository

- **Input validation** is the refusal of a caller's text at one of the two
  `Either` boundaries (ADR-012, ADR-022).
- **Valid by construction** is an invariant held by a `require` in a
  constructor or by a validated factory (ADR-001 §1, ADR-012 §1). It is the
  "none" case of the check.
- **The names** `ValidationProblem`, `ValidationError` and
  `validateAnswerTuple` say what the code is for. `ParsedQuery.mk` throws at
  its first broken rule, and `validateAnswerTuple` chains its checks with
  `flatMap`, so both are written as sequencing.

## Family search

The search, its four outcomes and the form of an outcome line are in the
global skill `family-search`. This section holds vql-engine's families for it.

The answers come from the repository, never from this table. A table goes stale
as the code moves, and the code does not. The table names where each family
lived when it was written, and the command that finds its members now. Run
from the repository root.

| Family | File | One member | Naming pattern | Search |
|---|---|---|---|---|
| Identifier | `core/src/main/scala/vql/id/Identifiers.scala` | `opaque type TypeId = String` | the concept's name; `apply` with a `require`; an alias and a forwarding `apply` in `vql/typed/TypeDefs.scala` (ADR-023 §1) | `grep -rn "opaque type" core/src/main/scala/vql/id` |
| Bounded text | `core/src/main/scala/lexer/TokenText.scala` | `opaque type WordText = String` | `<Kind>Text`; a `require` on the alphabet, or an `enum` with `of` for a name built from them (`VariableText`) | `grep -n "opaque type\|^enum" core/src/main/scala/lexer/TokenText.scala` |
| Failure, refusal or error | `vql/error/`, `parser/` and `lexer/LexFailure.scala` | `enum NestingFailure:` with `case TooManyOperators(limit: Int)` | `<Subject>Failure`, `<Subject>Refusal`, `<Subject>Error` or `<Subject>Problem`; one case per sentence; a derived `message` (ADR-022 §1, ADR-006 §3) | `grep -rn "enum .*\(Error\|Failure\|Refusal\|Problem\)" core/src/main/scala` |
| Check result | `core/src/main/scala/vql/fragment/Fragment.scala` | `enum FragmentViolation:` | `<Check>Violation`, beside its check | `grep -rn "enum .*Violation" core/src/main/scala` |
| Typed IL | `core/src/main/scala/vql/typed/BoundQuery.scala` | `enum BoundFormula:` | `Bound<Node>` | `grep -n "^enum\|^case class" core/src/main/scala/vql/typed/BoundQuery.scala` |
| Value-boundary typeclass | `core/src/main/scala/vql/typed/Extract.scala`, `LiteralParser.scala` | `trait Extract[A]:` | a `trait` over `A`, with library `given`s in its companion (ADR-015) | `grep -rn "^trait [A-Z].*\[A\]" core/src/main/scala` |
| Model and catalog | `core/src/main/scala/vql/typed/RuntimeModel.scala`, `TypeCatalog.scala` | `final case class OrderedDomain private (carriers: Vector[Any])` | valid by construction: a private constructor and a factory (ADR-001 §1) | `grep -rn "case class" core/src/main/scala/vql/typed` |
| Operations | one object per subject, in its package | `object FragmentCheck` | `<Subject>Semantics`, `<Subject>Check`, `<Subject>Binder`, `<Subject>Parser` (ADR-004 §1) | `grep -rn "^object [A-Z]" core/src/main/scala/vql` |
| Recursion over a formula tree | one function per job, in the object of its subject | `FOLUtil.fv` | named for what it computes | `grep -rn "case Iff\|Iff(" core/src/main/scala` |

**A set that names the same cases is the same set.** A new `enum` whose cases
name the same limits, sentences or values as an existing one is that `enum`,
not a new family. A new function whose rule is an existing function's rule
applied to another type generalises the existing function.

**Worked example.** A refusal is wanted for an argument list that is too long.
The search for the failure family:

```bash
grep -rn "enum .*\(Error\|Failure\|Refusal\|Problem\)" core/src/main/scala
```

returns, among others, `core/src/main/scala/parser/NestingBound.scala` line 8,
`enum NestingFailure:`, whose cases include `ParenthesesTooDeep(limit: Int)`
and `TooManyOperators(limit: Int)`. The answers follow from it:
- **The family** is the foundation's failure enums.
- **The file** is `NestingBound.scala`.
- **The pattern** is a case per limit, holding the limit, with its sentence in
  `message`.

The refusal is therefore `case TooManyCommas(limit: Int)` in
`NestingFailure`, not a new enum. It is named for what the pass counts. Every
consumer that already matches `NestingFailure` meets it as one more case.
