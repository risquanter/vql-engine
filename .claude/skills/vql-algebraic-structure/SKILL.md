---
name: vql-algebraic-structure
description: "vql-engine's instances for the global algebraic-structure check: one existing operation for each structure, how this library states a structure without a typeclass library, and what the word validation means in its decision records. Read together with the global algebraic-structure skill, before writing the signatures of a plan, before a signature echo, and when a review states a structure outcome."
---

# Algebraic structure — vql-engine's instances

The check, the structures, their laws and the four outcomes are in the
global skill `algebraic-structure` (`~/.claude/skills/algebraic-structure/SKILL.md`).
This document holds what is particular to vql-engine. It states no rule of its
own.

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
