# Review records — branch `main`

```
COVERAGE  tier=routine  scope=the open changes on main (File scope source 2):
          the working tree against HEAD (CHANGELOG.md, build.sbt) and the
          commits 7a80cd1, 8f07978, b98283a that main carries beyond origin/main
read-in-full:
  .claude/skills/vql-code-quality-review/SKILL.md
  .claude/skills/vql-supply-chain/SKILL.md
  CHANGELOG.md
  CLAUDE.md
  build.sbt
  core/src/main/scala/vql/error/TypeCatalogError.scala
  core/src/main/scala/vql/typed/TypeCatalog.scala
  core/src/test/scala/vql/typed/TypeCatalogSpec.scala
  docs/ADR-006.md
  docs/ADR-023.md
  docs/Architecture.md
  docs/archive/plans/DONE_PLAN-catalog-errors-in-vql-error.md
  docs/PLAN-node-returning-functions.md
  docs/PLAN-predicate-satisfying-set.md
  docs/TODOS.md
  docs/reviews/README.md
  also read: docs/WORKING-INSTRUCTIONS.md, docs/ADR-002.md, docs/ADR-004.md,
    docs/ADR-012.md, docs/ADR-020.md, docs/ADR-022.md
discharged:
  1 plan conformance — 1 finding reported (build.sbt absent from the CEIVE
    file inventory) — core/src/main/scala/vql/error/TypeCatalogError.scala:1-33
    matches PLAN-catalog-errors-in-vql-error.md §5.1 verbatim;
    core/src/main/scala/vql/typed/TypeCatalog.scala:4, :62-64, :84-86 match §5.2;
    TypeCatalogSpec.scala:5 and the three tests at :203-238 match §6 Phase 1 and §7;
    ADR-023.md:50-51 and :163, ADR-006.md:181, Architecture.md:31-32,
    CHANGELOG.md:6-19, vql-code-quality-review SKILL.md:86 and
    PLAN-node-returning-functions.md:83 and :248 match §6 Phase 2 steps 1-6
  2 family search — PASS —
    `grep -rn "enum .*\(Error\|Failure\|Refusal\|Problem\)" core/src/main/scala`
      quoted core/src/main/scala/vql/error/RuntimeModelError.scala:9 `enum RuntimeModelError:`;
      TypeCatalogError joins the vql.error failure family, pattern <Subject>Error
      with a derived message
    `grep -rn "enum .*Site" core/src/main/scala`
      quoted core/src/main/scala/vql/error/TypeCheckError.scala:7 `enum MismatchSite:`;
      DeclarationSite joins the <Thing>Site family with a derived label,
      declared in the file of the error that holds it
    `grep -rn "def message\|def label" core/src/main/scala/vql/error`
      quoted RuntimeModelError.scala:23 `def message: String = this match`;
      TypeCatalogError.message follows it
    no duplicate: no other enum in vql.error names catalog declaration slots
  3 mechanical bug scan — PASS — TypeCatalog.scala:62-64 (Nil / errors arms),
    :84-86 (message join), TypeCatalogError.scala:12-17, :28-31 (every case matched)
  4 convention conformance — PASS — `grep -rn "import vql.typed" core/src/main/scala/vql/error`
    prints nothing (ADR-004 §2, ADR-023 §4); TypeCatalogError.scala:3 named top-level
    import (ADR-006 §4-§5); both enums pure data (ADR-006 §1, §3); scaladoc at
    TypeCatalogError.scala:5, :19, :21, :24, :27 states current behaviour
  5 test presence — PASS after a pinning test was added at TypeCatalogSpec.scala:240-258
    for the "; " separator; no assertion weakened (git diff origin/main of the spec
    adds lines only, besides the import); sbt test passes on the JVM and on Node
  6 drive-by changes — PASS — 8f07978 and b98283a are separate themed commits of
    documents only; the working tree holds the version line and the changelog order
  7 boyscout pass — 1 finding reported, pre-existing (docs/Architecture.md:171, :174)
  8 terminology freshness (name level) — discharged: no glossary
  PSS plan, plan gate only — 1 finding reported (gate items 1 and 3)
escalated:
  core/src/main/scala/vql/typed/TypeCatalog.scala:84-86 — the text of the
    IllegalArgumentException TypeCatalog.unsafe throws changes from toString
    output joined by ", " to message sentences joined by "; " (changed error-path
    semantics) → complex
  core/src/main/scala/vql/error/TypeCatalogError.scala — two public types change
    package with no alias; the plan's §10 claim that register names neither is
    unverified at this tier (wire contracts: public API shape) → complex
  build.sbt:4 — a dependency manifest changes; the hunk is the version line only
    (a dependency manifest or a pinned version) → security
  core/src/main/scala/vql/error/TypeCatalogError.scala:13 —
    DeclarationSite.Constant(name: String) text now reaches the exception
    message through message; whether a consumer's constant keys can hold
    caller text is unverified (security 7, refusal messages that quote a
    caller's text) → security
```

```
COVERAGE  tier=complex  scope=the routine tier's two complex escalations on main
          (File scope source 2: the commits 7a80cd1, 0cf7708, 58b81ba, 5652015,
          8f07978, b98283a beyond origin/main): TypeCatalog.scala:84-86 and the
          move of TypeCatalogError and DeclarationSite to vql.error
read-in-full:
  core/src/main/scala/vql/typed/TypeCatalog.scala
  core/src/main/scala/vql/error/TypeCatalogError.scala
  core/src/main/scala/vql/error/QueryError.scala
  core/src/main/scala/vql/error/TypeCheckError.scala
  core/src/main/scala/vql/error/RuntimeModelError.scala
  core/src/main/scala/vql/error/ParseRefusal.scala
  core/src/main/scala/vql/typed/TypeDefs.scala
  core/src/main/scala/vql/typed/RuntimeModel.scala
  core/src/main/scala/vql/typed/FolModel.scala
  core/src/main/scala/vql/semantics/VagueSemantics.scala
  core/src/test/scala/vql/typed/TypeCatalogSpec.scala
  docs/archive/plans/DONE_PLAN-catalog-errors-in-vql-error.md
  docs/ADR-001.md, docs/ADR-004.md, docs/ADR-006.md, docs/ADR-012.md, docs/ADR-023.md
  CLAUDE.md, CHANGELOG.md (0.22.0)
  register: modules/common/src/main/scala/com/risquanter/register/common/FolSymbols.scala:200-262
  register: modules/server/src/main/scala/com/risquanter/register/foladapter/RiskTreeKnowledgeBase.scala:340-420
  register: modules/server/src/main/scala/com/risquanter/register/services/QueryServiceLive.scala:60-120
  register: modules/server/src/main/scala/com/risquanter/register/services/cache/MitigationScopeResolver.scala:60-100
  register: modules/server/src/main/scala/com/risquanter/register/http/DefectCatchAllInterceptor.scala
  examples/ does not exist; core/src/main/scala/examples/VagueDemo.scala calls unsafe only
discharged:
  1 adversarial line scan — PASS — TypeCatalogError.scala:12-17 and :28-31 match
    every case, so message cannot throw; TypeCatalog.scala:62-64 keeps apply's
    Right/Left split; :84-86 changes the exception text only
  2 removed-behaviour audit — PASS — every field the old toString printed
    (type, site kind, symbol, parameter kind, index) is in the new sentence via
    DeclarationSite.label, TypeCatalogError.scala:12-17; error order unchanged,
    collectErrors TypeCatalog.scala:90-141 is untouched
  3 cross-module tracing — PASS —
    exception text: no reader. register calls unsafe at FolSymbols.scala:248
      (object val, fixed signatures) and RiskTreeKnowledgeBase.scala:387 (inside
      schemaFor, reached from QueryServiceLive.scala:88 and
      MitigationScopeResolver.scala:83). A throw there becomes a ZIO defect,
      DefectCatchAllInterceptor.scala:115-125 logs the cause and answers
      WireError.InternalFault(trace) with no text. No register test, record or
      plan reads "Invalid TypeCatalog".
    package move: `grep -rn "TypeCatalogError\|DeclarationSite"` over register
      modules/ prints nothing; register's vql.typed imports are named, no wildcard.
      Docs mention only removed or point-in-time content (docs/dev/TODO.md:2845-2847,
      docs/dev/plans/PLAN-RISKTRANSFORM.md:4937-4938). Plan §10 holds.
    facade: VagueSemantics.scala builds no catalog and surfaces no TypeCatalogError
    validation boundary for the security tier: TypeCatalog.apply ->
      collectErrors at TypeCatalog.scala:62, reached from unsafe at :81; register's
      constant keys come from ValuationBasis symbols at FolSymbols.scala:222 and its
      validator keys are fixed sorts at RiskTreeKnowledgeBase.scala:378-385
  4 state and interleaving — discharged: the library holds no shared mutable state
  5 invariant reconstruction — PASS — valid-by-construction catalog
    (TypeCatalog.scala:19 private constructor); vql.error imports no vql.typed
    (TypeCatalogError.scala:3); one declaration per type; deterministic error order
  6 design altitude — PASS; if/else check PASS — the ifs at TypeCatalog.scala:101,
    :107, :113, :122, :131 are single membership predicates
  7 terminology freshness (meaning level) — discharged: no glossary
  8 inline verification — 1 finding kept, CONFIRMED (docs/ADR-004.md:67-69)
  sbt test — pass, JVM and Node
escalated:
  none
```

```
COVERAGE  tier=routine  scope=the open changes on main (File scope source 2):
          git diff origin/main...HEAD, the commits 808c3fd, 6cbb973, ba1ae06 and
          fbcf1f8; the working tree was clean at the start
read-in-full:
  .claude/skills/vql-adr-constraints/SKILL.md
  CHANGELOG.md
  README.md
  build.sbt
  core/.jvm/src/test/scala/parser/NestingBoundStackSpec.scala
  core/src/main/scala/vql/fragment/Fragment.scala
  core/src/main/scala/vql/fragment/FragmentCheck.scala
  core/src/test/scala/vql/fragment/FragmentCheckSpec.scala
  docs/ADR-004.md
  docs/ADR-018.md
  docs/Architecture.md
  docs/archive/plans/DONE_PLAN-catalog-errors-in-vql-error.md
  docs/PLAN-targeting-formula-inspection-INVENTORY.md
  docs/PLAN-targeting-formula-inspection.md
  also read: CLAUDE.md, docs/WORKING-INSTRUCTIONS.md,
    .claude/skills/vql-code-quality-review/SKILL.md, docs/ADR-001.md,
    docs/ADR-006.md, docs/ADR-007.md, docs/ADR-012.md, docs/ADR-014.md,
    docs/ADR-022.md, docs/ADR-023.md, docs/ADR-024.md,
    docs/archive/plans/DONE_PLAN-catalog-errors-in-vql-error-INVENTORY.md,
    .claude/hooks/protocol-gate.sh, .claude/protocol/approved,
    core/src/main/scala/parser/NestingBound.scala,
    core/src/test/scala/parser/NestingBoundSpec.scala,
    core/src/main/scala/lexer/TokenText.scala (LiteralText, SymbolText),
    core/src/main/scala/parser/TermParser.scala:35-115,
    core/src/main/scala/parser/ParseError.scala:19-38,
    register: docs/dev/decision-records/ADR-029-input-injection-defence.md:89,
    register: TargetingPredicate.scala:146 (the one Targeting construction)
discharged:
  1 plan conformance — PASS — Fragment.scala:19, :41-42 match plan §5.1;
    FragmentCheck.scala:21-24, :37-42, :52-53, :60-124 match §5.2 verbatim;
    FragmentCheckSpec.scala and NestingBoundStackSpec.scala:66-71 match §6
    Phase 1 steps 3 and 4 (no assertion changed); every changed file is a
    bullet of PLAN-targeting-formula-inspection-INVENTORY.md except
    .claude/skills/vql-adr-constraints/SKILL.md, which the plan's File
    inventory section names as outside the gated region; the test at
    FragmentCheckSpec.scala:406 is authorized by plan §4's ADR-024 row
    ("and on Node"); §7 commands print nothing
  2 family search — PASS —
    `grep -rn "enum .*Violation" core/src/main/scala` → Fragment.scala:34
      `enum FragmentViolation:`; PredicateNotAllowed(predicate: SymbolText)
      follows FunctionApplicationNotAllowed(function: SymbolText); nearest other
      case TypeCheckError.UnknownPredicate(name: SymbolText) denotes an
      undeclared name, a different concept
    forbiddenPredicates: Set[SymbolName] follows admittedFunctions:
      Set[SymbolName] in Fragment.scala:19
    `grep -rn "^object [A-Z]" core/src/main/scala/vql` → FragmentCheck.scala:18
      `object FragmentCheck`; violations and literalArguments sit beside
      `def check`
    `grep -rn "toLowerCase" core/src/main/scala` → only FragmentCheck.scala:89;
      no existing lower-casing helper
    `grep -rn "def overatoms|def atomUnion|def predicates|def functions"
      core/src/main/scala` → nothing; no existing atom walk duplicates atomTerms
  3 mechanical bug scan — PASS — check's match on List is exhaustive
    (FragmentCheck.scala:22-24); literalsIn covers Var, Const, Fn (:120-124);
    LiteralText(literal) at :122 cannot throw on parsed input: Lexer.scala:95
    refuses a quoted character outside literalChars and TermParser.scala:39,
    :109 builds every other Const from digits, "nil" or a decimal;
    SymbolText.of at :84 accepts the infix relation names (TokenText.scala)
  4 convention conformance — 1 comment defect fixed (FragmentCheck.scala:32);
    if/else check PASS — FragmentCheck.scala:42 is one comparison
  5 test presence — PASS after two tests added (FragmentCheckSpec.scala:317,
    :337); sbt test pass, JVM and Node
  6 drive-by changes — PASS — 808c3fd edits docs/ADR-004.md:69 and
    docs/archive/plans/DONE_PLAN-catalog-errors-in-vql-error.md, both under that plan, whose
    inventory lists docs/ADR-004.md
  7 boyscout pass — 3 findings reported (README.md:70, README.md:10,
    docs/ADR-018.md:248); 1 stale comment fixed (FragmentCheck.scala:15-16)
  8 terminology freshness (name level) — discharged: no glossary
escalated:
  core/src/main/scala/vql/fragment/Fragment.scala:19, :42 — a public case gains a
    parameter and a public enum gains a case, which register matches
    (wire contracts: public API shapes) → complex
  core/src/main/scala/vql/fragment/FragmentCheck.scala:81-89, :122 — a walk over a
    parser's output whose results carry caller text as SymbolText and
    LiteralText (security trigger: the fields of a refusal that reports on a
    caller's text) → security
```

```
COVERAGE  tier=complex  scope=the routine tier's escalation to complex:
          core/src/main/scala/vql/fragment/Fragment.scala:19, :42 (File scope
          source 2, the open changes ba1ae06 and aca8d96, now pushed)
read-in-full:
  core/src/main/scala/vql/fragment/Fragment.scala
  core/src/main/scala/vql/fragment/FragmentCheck.scala
  core/src/test/scala/vql/fragment/FragmentCheckSpec.scala
  core/.jvm/src/test/scala/parser/NestingBoundStackSpec.scala
  core/src/main/scala/parser/FOLAtomParser.scala
  core/src/main/scala/parser/TermParser.scala:1-140
  core/src/main/scala/lexer/TokenText.scala
  core/src/main/scala/vql/id/Identifiers.scala
  docs/PLAN-targeting-formula-inspection.md
  docs/ADR-018.md
  docs/ADR-024.md:40-75
  CHANGELOG.md:1-40
  register: modules/common/src/main/scala/com/risquanter/register/domain/data/TargetingPredicate.scala
  register: modules/common/src/test/scala/com/risquanter/register/domain/data/TargetingPredicateSpec.scala
  register: build.sbt:1-20, :40, :105
discharged:
  1 adversarial line scan — PASS — FragmentCheck.scala:83, :89: predicate
    names reach lowerCase only from FOLAtomParser.scala:40 (relOps) and
    :66-82 (Token.Word), and StringUtil.scala:74-75 makes every Word ASCII,
    so Character.toLowerCase gives the same result on the JVM and Scala.js
    for every parsed name; SymbolText.of at :84 admits all five relOps
  2 removed-behaviour audit — PASS — the old early return at a quantifier and
    at a refused Fn is replaced by a prepend (FragmentCheck.scala:78-79, :105),
    so the head of violations equals the old checkTargeting result whenever
    forbiddenPredicates is empty; pinned by FragmentCheckSpec "check returns
    the first element of violations" (hand-built and parsed lists)
  3 cross-module tracing — PASS, 1 finding reported — engine callers of
    FragmentCheck: NestingBoundStackSpec.scala only; register callers:
    TargetingPredicate.scala:146 (one Targeting construction) and :149-153
    (one match over FragmentViolation); both fail to compile on 0.23.0, the
    match through register build.sbt:12 "-Wconf:msg=match may not be
    exhaustive:error"; no caller relies on check stopping early
  4 state and interleaving — discharged: the library holds no shared mutable
    state
  5 invariant reconstruction — PASS — check == violations.headOption.toLeft(())
    by construction at FragmentCheck.scala:21-24; recursion depth of
    termViolations through refused applications measured at 256 left-nested
    and 256 right-nested `-` and 64 parentheses on a 1 MiB JVM thread
    (NestingBoundStackSpec.scala, new test) and on Node (FragmentCheckSpec.scala,
    new test)
  6 design altitude and if/else — PASS — FragmentCheck.scala:42 is one
    comparison
  7 terminology freshness (meaning level) — discharged: no glossary
  8 inline verification — 1 finding kept (NOTE), the stack-depth candidate
    refuted by the new tests
  suite: sbt test pass, JVM and Node
escalated:
  none
```

```
COVERAGE  tier=security  scope=the routine tier's escalation to security:
          core/src/main/scala/vql/fragment/FragmentCheck.scala:81-89, :122
          (File scope source 2, the open changes ba1ae06 and aca8d96, now
          pushed, with the complex tier's test commit d3d158c)
read-in-full:
  core/src/main/scala/vql/fragment/FragmentCheck.scala
  core/src/main/scala/vql/fragment/Fragment.scala
  core/src/main/scala/lexer/TokenText.scala
  core/src/main/scala/lexer/Lexer.scala
  core/src/main/scala/parser/FOLAtomParser.scala
  core/src/main/scala/parser/TermParser.scala
  core/src/main/scala/parser/FOLParser.scala
  core/src/main/scala/parser/NestingBound.scala
  core/src/main/scala/util/StringUtil.scala
  core/src/main/scala/logic/Term.scala
  core/src/main/scala/logic/FOL.scala
  core/src/main/scala/vql/id/Identifiers.scala
  docs/ADR-022.md
  docs/PLAN-targeting-formula-inspection.md
  also read: docs/ADR-018.md:56-95, :180-194; docs/ADR-024.md:9-21, :68-73;
    docs/ADR-025.md:11-18; docs/TODOS.md:594-630 (T-015);
    .claude/skills/vql-code-quality-review/SKILL.md;
    .claude/skills/vql-supply-chain/SKILL.md;
    .claude/skills/vql-adr-constraints/SKILL.md;
    git show ba1ae06 aca8d96 d3d158c (stat), build.sbt diff;
    register: modules/common/src/main/scala/com/risquanter/register/domain/data/TargetingPredicate.scala;
    register: docs/dev/decision-records/ADR-035-error-leakage-prevention.md:164-243;
    register: docs/dev/decision-records/ADR-029-input-injection-defence.md:83-119
discharged:
  1 project checklist (criteria §6) — PASS — point 1: LiteralText(literal) at
    FragmentCheck.scala:122 cannot throw, because Term.Const's constructor is
    private[logic] (Term.scala:24) and the one public builder requires
    LiteralText.admits (Term.scala:39-41); SymbolText.of at :84 and :105 is
    total over FOL.apply's admitsPredicate (FOL.scala:23-25) and
    Term.mkFn's admitsFunction (Term.scala:34-36) by TokenText.scala:112-119;
    point 3: no new text field beyond SymbolText and LiteralText; point 4:
    literalArguments feeds no parser and no model, register filters it
    through NodeId.fromString (register TargetingPredicate.scala:120);
    point 5: List.flatMap and List.++ are iterative, each element is copied
    once per ancestor that holds it on a left side, so the cost is at most
    tree depth times list length, and tree depth is bounded by
    NestingBound.scala:29-32 at FOLParser.scala:55; point 6: forbidden.exists
    at :83 and admitted.contains at :102 return a Boolean, so no result
    depends on Set iteration order
  2 input boundaries and injection — PASS — no string is built and parsed;
    the parser boundary is FOLParser.parse, unchanged (FOLParser.scala:49-66)
  3 authentication, authorization, tenancy — discharged: the library
    authenticates and authorizes nobody
  4 web API surface — discharged: the library has no HTTP surface
  5 single-page application — discharged: no page output
  6 distributed and async computation — discharged: no effects and no
    concurrency
  7 secrets, errors, logging — PASS — FragmentViolation has no message
    (Fragment.scala:34-48); register maps every case to a refusal with no
    text (register TargetingPredicate.scala:149-153); SymbolText and
    LiteralText are within register ADR-035 §5's table rows "a word" and
    "a quoted literal", so ADR-035 §5 holds after adoption
  8 containers and pipeline — discharged: no workflow, Dockerfile or script
    in the change
  9 supply chain — PASS — build.sbt changes only the version line (ba1ae06);
    no dependency, plugin or action changed
  10 inline verification — no finding kept; previously accepted: T-015
    (argument lists), which the new walks do not extend because their
    per-argument step is List.flatMap
  suite: not re-run; the review changed no code
escalated:
  none
```

```
COVERAGE  tier=routine  scope=the two plans the user named, PLAN-printer-round-trip
          (PRT) and PLAN-typed-variable-names (TVN) (File scope source 1): every
          file in git diff 9ef0c1e HEAD (commits 0e51ebf, c653c8c, e172d6a) and
          the working-tree edit of docs/archive/plans/DONE_PLAN-typed-variable-names.md
read-in-full:
  docs/archive/plans/DONE_PLAN-printer-round-trip.md, docs/archive/plans/DONE_PLAN-printer-round-trip-INVENTORY.md
  docs/archive/plans/DONE_PLAN-typed-variable-names.md, docs/archive/plans/DONE_PLAN-typed-variable-names-INVENTORY.md
  docs/ADR-007.md
  core/src/main/scala/util/StringUtil.scala
  core/src/main/scala/lexer/{Lexer,TokenKind,TokenText}.scala
  core/src/main/scala/logic/{Term,FOLUtil}.scala
  core/src/main/scala/parser/{Combinators,TermParser,FOLAtomParser,FOLParser,
    FormulaParser,SyntaxFailure}.scala
  core/src/main/scala/printer/{FOLPrinter,PrinterUtil}.scala
  core/src/main/scala/semantics/FOLSemantics.scala (body of holds, the validity
    functions and the numeric fallback read; the remaining model helpers by scan)
  core/src/main/scala/vql/error/{QueryError,TypeCheckError,TypeCatalogError}.scala
  core/src/main/scala/vql/fragment/FragmentCheck.scala
  core/src/main/scala/vql/logic/ParsedQuery.scala
  core/src/main/scala/vql/parser/VagueQueryParser.scala
  core/src/main/scala/vql/quantifier/Quantifier.scala
  core/src/main/scala/vql/semantics/VagueSemantics.scala
  core/src/main/scala/vql/typed/{BoundQuery,LiteralParser,QueryBinder,
    TypeCatalog,TypedSemantics}.scala
  core/src/main/scala/examples/{FOLDemo,VagueDemo}.scala
  reviewed by diff and by the tests the plans name: the other 33 files of the
    list (ADRs 001, 002, 014, 015, 016, 017, 018, 024, 026, Architecture.md,
    VagueQuantifiers.md, CHANGELOG.md, the two other plans, the skill, build.sbt,
    and the 18 spec files)
discharged:
  1 plan conformance — 4 findings reported — SimpleExpr.scala deleted with no
    inventory bullet (PLAN-printer-round-trip-INVENTORY.md); FOLPrinterSpec.scala
    :462-467 sits at 253 operators and 63 parentheses, not at ADR-024's limits
    (NestingBound.scala:47-62 counting); TVN §3.4 misses the Set-order texts at
    QueryBinder.scala:53 and QueryError.scala:152,157; ADR-007.md:45 still states
    sof: A => A against Combinators.scala:57-61. Four PRT passages swept
    (§3.1, §4.2, §4.15, §9). TVN §7.2 counts hold: QueryBinder.scala:83,84,187
    and none in TypedSemantics.scala
  2 family search — 1 finding reported — commands: grep -rn "enum
    .*(Error|Failure|Refusal|Problem)" core/src/main/scala; grep -n "opaque
    type\|^enum" core/src/main/scala/lexer/TokenText.scala; grep -rn "enum
    .*Kind" core/src/main/scala; grep -rn "case class" core/src/main/scala/vql/typed;
    grep -rn "0\.1\b" core/src/main/scala; grep -rn "isNumeric\|forall(numeric)\|
    _.isDigit" core/src/main/scala. Outcomes: StringUtil.isNumeral generalise
    (isNumeric || isDecimalLiteral, StringUtil.scala:96-98; VagueQueryParser's
    private isNumeric removed for it); Lexer.lexWithDecimals keep;
    Term.Numeral, Term.mkNumeral keep; TermParser.constantOf, NilName keep;
    FOLPrinter.leftAssocOps keep; termInfixOps, formulaInfixRels, relOps replace
    taken (SymbolText.functionOperators/predicateOperators); LiteralKind keep
    (TokenKind carries text, SymbolKind names symbols); LiteralKindMismatch keep
    (UnparseableConstant means the validator ran); LiteralValidator keep;
    LiteralParser.kind keep; QueryBinder.bindLiteral keep;
    Quantifier.DefaultTolerance keep, with four holders of the same default left
    at VagueQuantifier.scala:67,146-148 (finding)
  3 mechanical bug scan — PASS on the hunks; whole-file results under 7
  4 convention conformance — 1 finding reported (ADR-007 C11 notes missing in
    ported files); if/else: PrinterUtil.scala:83-84 made one match (boyscout);
    every other if in scope is a single comparison or predicate
  5 test presence — 1 finding reported (the nesting-limit test, under 1); PRT
    §7.1 and TVN §7.1 tests otherwise present: LexerSpec.scala:303-312,
    TermParserSpec.scala:347-381, LiteralParserSpec.scala:38,58,
    QueryBinderSpec.scala:344-378,518-544, FragmentCheckSpec.scala:28-40,
    FOLPrinterSpec.scala:30-49,398-460, VagueSemanticsTypedSpec.scala:657-676,
    954-963, ParsedQuerySpec.scala:399-437, VagueQueryParserSpec.scala:37-41;
    sbt test pass, JVM and Node
  6 drive-by changes — 1 finding reported (FOLAtomParser.scala:25 relOps,
    VagueQueryParser.scala:224 parseInteger, edits to two implemented plans and
    ADR-016, none named in either plan)
  7 boyscout pass — 3 findings reported, all pre-existing:
    FOLSemantics.scala:318-328 satisfiable discards the result of holds;
    FOLSemantics.scala:489-494 an Option built by hand; Combinators.scala:157,160
    isEmpty/headOption and :180 tokensLabel have no caller in core/src/main
  8 terminology freshness (name level) — discharged: no glossary
escalated:
  public signatures across logic.Term, vql.typed, vql.error, vql.semantics,
    parser.Combinators (wire contracts) → complex
  QueryBinder.scala:197-263, TermParser.scala:54-57 — a quoted number and a
    numeral name now refused, nil now a function, forall 1. 2 now one word
    (changed error-path semantics) → complex
  Term equality now separates 42 and "42"; VariableText is the key of Env in
    QueryBinder.scala:10 and TypedSemantics.scala:20, so a Map of five or more
    keys iterates in a new order (identity and equality machinery) → complex
  FOLParser.scala:31 and VagueQueryParser.scala:55 lex through lexWithDecimals;
    TokenText.scala:28 LiteralText now also holds a numeral, read by
    LiteralRef.sourceText and LiteralKindMismatch.sourceText (a lexer, a parser
    or a binder that receives a caller's text; register ADR-035 §5) → security
  FOLAtomParser.scala:25, VagueQueryParser.scala:224 (code the plan does not
    specify) → complex
```

```
COVERAGE  tier=complex  scope=the routine tier's four complex escalations, plus
          the files of commit 8d318e2, which holds the post-routine fixes (File
          scope source 1, named by the user; the working tree holds no diff)
read-in-full:
  docs/archive/plans/DONE_PLAN-printer-round-trip.md, docs/archive/plans/DONE_PLAN-typed-variable-names.md, both
    inventories, docs/reviews/REVIEW-main.md (the routine entry)
  docs/ADR-{001,002,003,004,006,007,012,014,015,017,018,020,022,023,024,025,026}.md
  docs/TODOS.md, docs/TECHNICAL-DEBT.md, CHANGELOG.md (0.24.0 section)
  core/src/main/scala/util/StringUtil.scala
  core/src/main/scala/lexer/{Lexer,Token,TokenKind,TokenText}.scala
  core/src/main/scala/logic/{Term,FOL,Formula,FOLUtil}.scala
  core/src/main/scala/parser/{Combinators,TermParser,FOLAtomParser,FOLParser,
    FormulaParser,NestingBound}.scala
  core/src/main/scala/printer/{FOLPrinter,PrinterUtil}.scala
  core/src/main/scala/semantics/FOLSemantics.scala
  core/src/main/scala/vql/error/{QueryError,TypeCheckError,TypeCatalogError,
    ParseRefusal,RuntimeModelError}.scala
  core/src/main/scala/vql/id/Identifiers.scala
  core/src/main/scala/vql/fragment/{Fragment,FragmentCheck}.scala
  core/src/main/scala/vql/logic/ParsedQuery.scala
  core/src/main/scala/vql/parser/VagueQueryParser.scala
  core/src/main/scala/vql/quantifier/{Quantifier,VagueQuantifier}.scala
  core/src/main/scala/vql/sampling/SampleSizeCalculator.scala
  core/src/main/scala/vql/semantics/VagueSemantics.scala
  core/src/main/scala/vql/typed/{BoundQuery,Extract,FolModel,LiteralParser,
    MapDispatcher,QueryBinder,RuntimeModel,TypeCatalog,TypeDefs,
    TypedFunctionImpl,TypedSemantics}.scala
  core/src/main/scala/examples/{FOLDemo,VagueDemo}.scala
  core/src/test/scala/printer/FOLPrinterSpec.scala; the fix commit's hunks of
    TypeCatalogSpec, SatisfyingSetSpec, VagueSemanticsTypedSpec,
    FragmentCheckSpec; the removed assertions of every spec in
    git diff 9ef0c1e HEAD
  register: docs/dev/TODO.md §72 and §73; the call sites of every changed
    symbol under modules/ (QueryRequest.scala:36-60,
    MitigationScopeResolver.scala:100-140, RiskTreeKnowledgeBase.scala:360-395,
    QueryServiceLive.scala:110-135,175-190, BindProblem.scala:60-175,
    QueryProblem.scala:308-320,550-600, TargetingPredicate.scala:60-150,
    RiskTreeKnowledgeBaseSpec.scala:640-650,857-866)
  temp/ocaml-logic-examples/OCaml/{fol,formulas,intro}.ml at is_const_name,
    print_term, parse_ginfix, parse_list, lex
discharged:
  1 adversarial line scan — 1 finding reported — FOLPrinter.scala:316-325
    printQuantifier writes `<digits>. <digits…>`, which Lexer.scala:197 joins
    into one word on re-parse; every other hunk holds for every token the
    lexer emits (Lexer.scala:126-160 fixes the alphabet)
  2 removed-behaviour audit — PASS — the three `require`s on a variable's
    name → VariableText.of, TokenText.scala:60-62, reached from
    VagueQueryParser.scala:182,201,203, QueryBinder.scala:84,85,188 and the
    consumer; VagueQueryParser.mergeDecimalTokens → Lexer.scala:193, reached
    from FOLParser.scala:31 and VagueQueryParser.scala:55;
    VagueQueryParser.isNumeric → StringUtil.scala:97; TermParser's
    mkConst arm → constantOf, TermParser.scala:53; the validator call
    `v(name)` → LiteralValidator.parse at QueryBinder.scala:262, behind the
    kind check at :258; the two parseFromString copies → FOLParser.scala:62
    and TermParser.scala:171; infixPrec's merged levels → FOLPrinter.scala
    :108-122 against TermParser.scala:148-153 and fol.ml print_term 14..24;
    FOLSemantics.satisfiable/valid/isLogicallyValid/entails, Combinators
    .isEmpty/headOption/tokensLabel, SampleSizeCalculator.power — no
    invariant lost, no caller in core/src/main or register/modules
  3 cross-module tracing — 1 finding reported (register TODO §72 omits the
    RiskTreeKnowledgeBaseSpec sites that call a validator as a function) —
    the literal-kind check is reached on every literal path at
    QueryBinder.scala:258, from :207 (Term.Const after a constants miss) and
    :211 (Term.Numeral), both from bindTermExpected:180 ← bindTermsExpected
    :165 ← bindAtom:158 and the Fn arm :226; bindAtom ← bindFormula:77 ←
    bind:14,24 and bindSatisfyingFormula:51; a tree name becomes a
    VariableText only at QueryBinder.scala:84,85,188, ParsedQuery.scala
    :54,63 and VagueQueryParser.scala:182,201,203; register's TODO §73 names
    every site the typed name reaches; register's TODO §72 names every site
    the literal changes reach except the one reported
  4 state and interleaving — discharged: the library holds no shared mutable
    state; FOLSemantics.integerModel's local mutable map is frozen at :403
    before it escapes
  5 invariant reconstruction — 1 finding reported (the round-trip law) —
    key stability: VariableText.of is the one constructor in use and is
    total on every tree name, because Term.scala:40 and Formula.scala:38,43
    require VariableText.admits, and WordText (TokenText.scala:11) refuses
    `.`, so no name has two representations; ordering: every text that
    lists names sorts them (QueryBinder.scala:54,272; QueryError.scala
    :91,151,212; TypeCatalog.scala:112,117,132,142,151) and no other Env
    iteration reaches output; term equality: Numeral and Const are distinct
    cases dispatched at QueryBinder.scala:198,209, FOLPrinter.scala:79-80,
    FragmentCheck.scala:101,123-126, FOLUtil.scala:79-80,196-197,
    FOLSemantics.scala:214-220; reproducibility (ADR-025): no new dependence
    on a Set's order, one pre-existing at RuntimeModel.scala:62-74 (NOTE);
    round trip: FOLPrinterSpec.scala:421-467 pins the law and the two
    nesting limits, and the counterexample is at FOLPrinter.scala:324 with
    Lexer.scala:197
  6 design altitude — 2 findings reported, both pre-existing (an Either
    built by hand at TypedSemantics.scala:315-321 and RuntimeModel.scala:75;
    UnparseableConstant.name always equal to sourceText,
    QueryBinder.scala:264 the only construction); the five sort sites sit at
    the right depth, since each set is a public field whose order register
    ignores and a sorted collection would change the wire shape; the
    printer's two text-level repairs match the lexer's two joining rules,
    symbolic runs (FOLPrinter.scala:264) and decimal triples (finding 1);
    alphanumeric runs are kept apart by the printer's spaces and
    punctuation; every other if/else in scope is a comparison or a predicate
  7 terminology freshness (meaning level) — discharged: no glossary
  8 inline verification — finding 1 CONFIRMED by execution in the sbt
    console (nine sources, output quoted in the report); `0.1 * 100 == 10.0`
    checked for VagueQuantifier.scala:165; suite: sbt -batch test pass, JVM
    and Node, at HEAD 8d318e2; no code changed by this review
escalated:
  none beyond the security escalation the routine tier already recorded
```

```
COVERAGE  tier=security  scope=the 0.24.0 release content, the eight commits
          8780384..11b827a that main carries beyond origin/main (File scope
          source 2), widened to the full surface by the release gate: every
          file under core/src/main/scala, build.sbt, project/plugins.sbt,
          project/build.properties and .github/**. The working tree held one
          uncommitted edit, docs/RELEASE.md (reported). The routine tier's
          escalation (lexWithDecimals at both boundaries, LiteralText holding a
          numeral) is inside this scope.
read-in-full:
  docs/archive/plans/DONE_PLAN-printer-round-trip.md, docs/archive/plans/DONE_PLAN-typed-variable-names.md, both
    inventories, docs/reviews/REVIEW-main.md (every earlier entry)
  docs/ADR-{002,007,012,014,015,022,023,024,025,026}.md, docs/TODOS.md,
    docs/TECHNICAL-DEBT.md, docs/RELEASE.md, CHANGELOG.md (0.24.0)
  .claude/skills/{vql-code-quality-review,vql-supply-chain,vql-adr-constraints}/SKILL.md
  core/src/main/scala/**: all 57 files (Main, examples/*, lexer/*, logic/*,
    parser/*, printer/*, semantics/*, util/*, vql/error/*, vql/fragment/*,
    vql/id/*, vql/logic/*, vql/parser/*, vql/quantifier/*, vql/result/*,
    vql/sampling/*, vql/semantics/*, vql/typed/*)
  core/src/test/scala/printer/FOLPrinterSpec.scala:393-474
  build.sbt, project/plugins.sbt, project/build.properties, project/metals.sbt
    (untracked, gitignored), .github/workflows/{ci-build,pr-build,release,
    scala-steward}.yml, .github/.scala-steward.conf, .github/allowed_signers,
    .github/dependabot.yml
  register: docs/dev/decision-records/ADR-035-error-leakage-prevention.md,
    ADR-029-input-injection-defence.md; modules/common/.../http/errors/
    BindProblem.scala:13-41,62-87,148-151,231-232; docs/dev/TODO.md:3087-3172
discharged:
  1 project checklist (criteria §6) — PASS, 1 pre-existing NOTE reported under
    point 6 — point 1: Lexer.scala:126-160 and :193-203 iterative,
    NestingBound.check at FOLParser.scala:68 and VagueQueryParser.scala:56,
    every VariableText.of on a tree name total by Term.scala:40 and
    Formula.scala:38,43, LiteralText(…) in QueryBinder.scala:199,211 total by
    Term.scala:56 and Lexer.scala:95, the law at both limits pinned at
    FOLPrinterSpec.scala:467-472; point 2: FOLParser.scala:76-79,
    VagueQueryParser.scala:64-72 catch LexerError, ParseFailure, SyntaxError
    and QueryException only; point 3: the changed fields are
    TypeCheckError.scala:52 (sort, sourceText: LiteralText), :63
    LiteralKindMismatch(sort, expected, sourceText: LiteralText),
    ParseRefusal.scala:25 IntegerOutOfRange(digits: WordText), all bounded
    types; a stray or control character reaches a refusal only as
    TokenKind.StrayCharacter (TokenKind.scala:84-85), confirmed by execution
    (ESC1-4 in the report); point 4: no core/src/main code re-parses text it
    built (grep for FOLParser.parse / VagueQueryParser.parse outside the two
    boundaries and examples/ prints nothing); point 5: isDecimalLiteral
    (StringUtil.scala:94) anchored, 200 000 digits in 4 ms; mergeDecimalTokens
    linear; point 6: sorts at QueryBinder.scala:54,272, QueryError.scala:91,
    151,212, TypeCatalog.scala:112,117,132,142,151, RuntimeModel.scala:67-81;
    the fold over a Set at TypedSemantics.scala:167 is the pre-existing NOTE;
    further checks: no println, cast, reflection or exec in library main
    (grep), Extract.scala:56 describe reads getClass.getSimpleName (observation)
  2 input boundaries and injection — PASS — the two boundaries FOLParser.scala
    :30-31,62-79 and VagueQueryParser.scala:53-72 both lex through
    Lexer.lexWithDecimals (Lexer.scala:178-203); the literal path
    QueryBinder.scala:198-211 → bindLiteral :248-264 routes every literal
    through literalValidators by kind and never by text substitution; the
    printer's quoting FOLPrinter.scala:81 relies on literalChars
    (Lexer.scala:73-74) holding no `"`, enforced at Term.scala:56 with the
    Const constructor private[logic] (Term.scala:28); the round-trip law
    checked by execution on 21 sources beyond the spec's table, all SAME;
    numeral size: toLongOption → None, toDoubleOption → Infinity (observation);
    no new parser boundary
  3 authentication, authorization, tenancy — discharged: the library
    authenticates and authorizes nobody
  4 web API surface — discharged: the library has no HTTP surface
  5 single-page application — discharged: no page output
  6 distributed and async computation — discharged: no effects and no
    concurrency
  7 secrets, errors, logging — PASS, 1 pre-existing NOTE reported — every
    message in vql/error/* and parser/* derives from bounded fields; no path,
    class name or stack trace in a refusal; ParseError.Trailing
    (ParseError.scala:22,36) and ParseRefusal.TrailingTokens
    (ParseRefusal.scala:36,61-62) carry every leftover token, so `.message`
    grows with the caller's text (4 015 characters for a 2 000-word tail,
    confirmed by execution); register renders its own sentence and keeps eight
    tokens (register ADR-035 §5), so register is not exposed
  8 containers and pipeline — PASS — no workflow changed in the release;
    pr-build.yml references no secret; ci-build.yml imports the GPG key into
    an ephemeral GNUPGHOME and shreds the plaintext (:50-84); release.yml
    verifies the TOTP with hmac.compare_digest (:78), the tag against
    .github/allowed_signers at the run's commit (:137-170), and every artifact's
    Sigstore identity against ci-build.yml@refs/heads/main (:220-223); the
    bearer token stays in a header (:244-247)
  9 supply chain — PASS, 1 pre-existing NOTE reported — build.sbt changes the
    version line only (0.23.0 → 0.24.0); no library, plugin, sbt or action pin
    changed, so the 14-day cooldown has nothing to check; every pin exact,
    every action a full SHA with a tag comment; project/metals.sbt is
    gitignored; crazy-max/ghaction-import-gpg (scala-steward.yml:42) is an
    individual publisher's action with no approval comment at the pin site
    (policy rule 4); the policy is silent on apt packages installed on the
    runner (ci-build.yml:30, release.yml:101)
  10 inline verification — 21 round-trip sources, the refusal-content probes
    and the numeral-size probes run in the sbt console (initialCommands); the
    TrailingTokens NOTE CONFIRMED by execution; the Set-order NOTE CONFIRMED by
    reading HDRSampler.scala:63-68 and TypedSemantics.scala:161-172; previously
    accepted: T-015 (argument lists), untouched by the release; suite:
    sbt -batch test pass, JVM and Node, at HEAD 11b827a; no code changed by
    this review
escalated:
  none
```

```
COVERAGE  tier=routine  scope=the recent changes the user named (File scope
          source 1): commits af7f02b and d6a1418 and the uncommitted edits to
          docs/Architecture.md and docs/TODOS.md, all of `git diff 54a17df`.
          The oracle is the five echoes the user approved inside
          PLAN-printer-round-trip. The ParseError.scala signatures of echo 1
          landed in 54a17df and were checked as the file now stands.
read-in-full:
  docs/archive/plans/DONE_PLAN-printer-round-trip.md, docs/archive/plans/DONE_PLAN-printer-round-trip-INVENTORY.md,
    CLAUDE.md, docs/WORKING-INSTRUCTIONS.md, docs/reviews/REVIEW-main.md:551-650
  .claude/skills/{vql-code-quality-review,vql-adr-constraints,vql-supply-chain}/SKILL.md
  docs/ADR-{002,004,006,007,012,015,017,022,023,025}.md
  .github/workflows/{ci-build,pr-build,scala-steward}.yml, CHANGELOG.md:1-130
  core/src/main/scala/parser/{ParseError,FOLParser}.scala,
    core/src/main/scala/vql/error/ParseRefusal.scala,
    core/src/main/scala/vql/parser/VagueQueryParser.scala,
    core/src/main/scala/vql/typed/{LiteralParser,TypedSemantics}.scala
  core/src/test/scala/parser/{FOLAtomParserSpec,FOLParserSpec}.scala,
    core/src/test/scala/vql/parser/VagueQueryParserSpec.scala,
    core/src/test/scala/vql/typed/{KleeneEvaluationSpec,LiteralParserSpec}.scala
  docs/Architecture.md, docs/TODOS.md:255-334 and 590-731
  register: docs/dev/TODO.md:3070-3146,
    docs/dev/decision-records/ADR-035-error-leakage-prevention.md:170-209
discharged:
  1 plan conformance — PASS — echo 1: ParseError.scala:26,53,61-63,66-68,
    ParseRefusal.scala:41, call sites FOLParser.scala:76-77 and
    VagueQueryParser.scala:64-65; docs ADR-022.md:35,45-48, ADR-002.md:62-64,
    ADR-017.md:195-197, CHANGELOG.md:64-69, register docs/dev/TODO.md:3093-3096;
    echo 2: TypedSemantics.scala:147,161-169; echo 3: LiteralParser.scala:36,43,
    CHANGELOG.md:70-72; echo 4: ci-build.yml:27, pr-build.yml:34, tag v1.5.8
    peels to c7d2d62 (git ls-remote); echo 5: scala-steward.yml:34-62 equals the
    echo, checkout and ghaction-import-gpg removed, outputs keyid/name/email
    read at :76-79; every gated file is on the inventory, and
    KleeneEvaluationSpec.scala is admitted by the test-tree rule
  2 family search — PASS — Trailing.omitted and TrailingTokens.omitted: keep,
    no count type (`grep -rn "opaque type" core/src/main/scala` gives five
    text and identifier types); TrailingKept: keep, NestingBound.scala:29,32
    bound depth and VagueQueryParser.scala:80 is the quantifier header's
    length; keepTrailing: keep, the only other cut, VagueQueryParser.scala:162,
    keeps no count; trailingLabels: keep, the only other label join is inline
    at ParseRefusal.scala:48 (`grep -rn "splitAt\|\.take(\|mkString(\" \")"
    core/src/main/scala`); `grep -rn "enum .*\(Error\|Failure\|Refusal\|Problem\)"
    core/src/main/scala` places the members in ParseError's companion
  3 mechanical bug scan — PASS — keepTrailing splitAt and size, the
    `omitted > 0` suffix, `rangeElements.filter(sample.contains)` over a
    distinct range, `filter(_.isFinite)`; the shell step's pipelines run under
    `set -euo pipefail`
  4 convention conformance — PASS — no new if/else on a value's cases; the
    raw Int carries its reason in echo 1; ADR pointers trail their rule
  5 test presence — PASS — FOLParserSpec.scala:150-155,
    VagueQueryParserSpec.scala:596-607, KleeneEvaluationSpec.scala:105-117,
    LiteralParserSpec.scala:39-40; the reframed trailing-tokens test was
    authorised; sbt -batch test pass, JVM and Node
  6 drive-by changes — 1 finding reported — docs/Architecture.md:114-124 and
    docs/TODOS.md:697-702 belong to T-017
  7 boyscout pass — 2 findings reported (TypedSemantics.scala:67-86, 113-124,
    165-176 three folds of one job; ADR-015.md:33 sketch), 2 edits made
    (FOLParserSpec.scala redundant import; LiteralParser.scala two scaladoc
    passages to comment style)
  8 terminology freshness (name level) — discharged: no glossary
escalated:
  core/src/main/scala/parser/ParseError.scala:26,
    core/src/main/scala/vql/error/ParseRefusal.scala:41 — public refusal case
    gains a field and keeps fewer tokens (wire contract; changed error-path
    semantics) → complex; the refusal's fields report on a caller's text →
    security
  core/src/main/scala/vql/typed/LiteralParser.scala:43 — a numeral that gave
    Right(Infinity) gives Left (changed error-path semantics) → complex
  core/src/main/scala/vql/typed/TypedSemantics.scala:147 — which scope refusal
    is reported changes (changed error-path semantics) → complex
  .github/workflows/scala-steward.yml:34-62 — a shell step imports a GPG
    private key and presets its passphrase (crypto and credential handling;
    CI workflow) → security
```

```
COVERAGE  tier=complex  scope=File scope source 1, named by the user: the
          three complex items of the routine entry above (commits af7f02b and
          d6a1418, signatures in 54a17df), and the three files of commit
          b3a75ba, core/src/main/scala/vql/error/QueryError.scala,
          core/src/main/scala/vql/typed/Extract.scala and
          docs/archive/plans/DONE_PLAN-typed-variable-names-INVENTORY.md, which were uncommitted
          when the review started
read-in-full:
  CLAUDE.md, docs/WORKING-INSTRUCTIONS.md,
    .claude/skills/{vql-code-quality-review,vql-adr-constraints,vql-supply-chain}/SKILL.md
  docs/ADR-{002,003,004,006,007,012,015,017,022,023,024,025,026}.md,
    CHANGELOG.md:1-135, docs/archive/plans/DONE_PLAN-typed-variable-names-INVENTORY.md
  core/src/main/scala/parser/{ParseError,FOLParser,NestingBound,TermParser}.scala,
    core/src/main/scala/lexer/{Lexer,TokenKind,TokenText}.scala,
    core/src/main/scala/util/StringUtil.scala
  core/src/main/scala/vql/error/{ParseRefusal,QueryError,TypeCheckError}.scala,
    core/src/main/scala/vql/parser/VagueQueryParser.scala,
    core/src/main/scala/vql/result/EvaluationOutput.scala,
    core/src/main/scala/vql/semantics/VagueSemantics.scala
  core/src/main/scala/vql/typed/{Extract,LiteralParser,QueryBinder,RuntimeModel,TypeCatalog,TypedSemantics}.scala
  core/src/main/scala/vql/sampling/{HDRSampler,ProportionEstimator,SampleSizeCalculator,Sampler}.scala,
    SamplingParams.scala:1-80
  core/src/test/scala/vql/typed/{KleeneEvaluationSpec,LiteralParserSpec}.scala,
    core/src/test/scala/parser/FOLParserSpec.scala:1-160
read-in-part:
  docs/TODOS.md:255-334 and 540-730, docs/Architecture.md:100-128,
    docs/PLAN-predicate-satisfying-set.md:150-180, 280-310 and 505-575,
    docs/archive/plans/DONE_PLAN-printer-round-trip.md and docs/TECHNICAL-DEBT.md (headings and
    the passages a search for the changed symbols returns),
    docs/reviews/REVIEW-main.md:600-725
  register: modules/common/.../http/errors/QueryProblem.scala:245-275, 322-340
    and 462-480, modules/server/.../foladapter/QueryResponseBuilder.scala:25-45,
    docs/dev/TODO.md:3060-3150,
    docs/dev/decision-records/ADR-035-error-leakage-prevention.md:170-209
discharged:
  1 adversarial line scan — 2 findings reported — a trailing refusal holds a
    token's whole text, so its size follows the input (TokenText.scala:10-12,
    ParseError.scala:22-24, ADR-022.md:45, CHANGELOG.md:64); SamplingParams.exact
    samples above 1 287 914 range elements (SamplingParams.scala:76-79, reached
    from TypedSemantics.scala:144). Both confirmed by execution on both platforms
  2 removed-behaviour audit — PASS — the tokens past the eighth are replaced by
    `omitted` (ParseError.scala:61-63); the Set's removal of duplicates in
    collectSatisfyingSample is held by OrderedDomain.of's `distinct`
    (RuntimeModel.scala:40); Right(Infinity) has no reader
  3 cross-module tracing — 1 finding reported — the two cases are built at
    FOLParser.scala:76-77 and VagueQueryParser.scala:64-65 only, both through
    ParseError.keepTrailing; a numeral reaches LiteralParser[Double].parse from
    QueryBinder.scala:209-211 and 260-264 only as text TermParser.scala:38-39
    admits, digits or digits.digits; the sample reaches
    collectSatisfyingSample from TypedSemantics.scala:147 only.
    docs/PLAN-predicate-satisfying-set.md:161-168, 296 and 560 describe the
    fold as it was before af7f02b
  4 state and interleaving — discharged: the library holds no shared mutable
    state
  5 invariant reconstruction — PASS for the three changes — range extraction
    stays exhaustive (TypedSemantics.scala:113-124); the evaluated elements are
    exactly the sample, because the range is distinct and the sample holds its
    own elements (TypedSemantics.scala:146-147); the first refusal in domain
    order is reported at range, scope and every quantifier
    (TypedSemantics.scala:119, 171, 276-285). The invariant "exact evaluates
    every element" fails, reported under item 1
  6 design altitude and if/else — 2 findings reported — Extract[Double]
    accepts an Int carrier on Scala.js and refuses it on the JVM
    (Extract.scala:40-47); the engine returns ordered results as Set
    (EvaluationOutput.scala, Sampler.scala:27, TypedSemantics.scala:71). No
    if/else in scope branches on a value's cases
  7 terminology freshness (meaning level) — discharged: no glossary
  8 inline verification — 5 findings kept, each CONFIRMED by a test run and
    removed afterwards, or by reading; dropped: a carrier whose equality is
    not reflexive, excluded because the sample holds the range's own instances;
    the cost of `rangeElements.filter(sample.contains)`, linear in a range
    already walked once. Suite: sbt -batch test pass, JVM and Node, with three
    pinning tests added (KleeneEvaluationSpec, LiteralParserSpec, FOLParserSpec)
  b3a75ba — the scaladoc hunks follow T-017's ruling (docs/TODOS.md:697-701);
    the `describe` rewrite is the code-style rule on a null test and changes
    no behaviour; QueryError.scala and Extract.scala are both on
    docs/archive/plans/DONE_PLAN-typed-variable-names-INVENTORY.md (lines 15 and 26), which
    .claude/protocol/approved names
controls located for the security tier:
  the cut of a trailing refusal — ParseError.keepTrailing, ParseError.scala:61-63,
    reached from FOLParser.scala:76 and VagueQueryParser.scala:64, the only
    two construction sites
  the literal injection boundary — QueryBinder.bindLiteral,
    QueryBinder.scala:248-264, reached from QueryBinder.scala:207 and 211
escalated:
  core/src/main/scala/lexer/TokenText.scala:10-12 and
    core/src/main/scala/parser/ParseError.scala:22-24 — a refusal holds a
    token's text at any length (the fields of a refusal that reports on a
    caller's text) → security
  core/src/main/scala/vql/typed/Extract.scala:60-63 — `describe` prints a
    literal's parsed value, so `dispatcherMessage` can hold the caller's own
    text as well as consumer data (the fields of a refusal that reports on a
    caller's text) → security
```

```
COVERAGE  tier=routine  scope=File scope source 1, named by the user: commit
          6a3ac39 against its parent b857d06 (`git diff b857d06 6a3ac39`, 52
          files). The oracle is §11 of docs/archive/plans/DONE_PLAN-printer-round-trip.md. The
          approval token .claude/protocol/approved was not read: the hook
          refused the command that named it.
read-in-full:
  docs/archive/plans/DONE_PLAN-printer-round-trip.md, docs/archive/plans/DONE_PLAN-printer-round-trip-INVENTORY.md,
    CLAUDE.md, docs/WORKING-INSTRUCTIONS.md, docs/reviews/REVIEW-main.md:640-821
  .claude/skills/{vql-code-quality-review,vql-adr-constraints,vql-supply-chain}/SKILL.md
  the diff of every changed document: CHANGELOG.md, README.md,
    docs/{Architecture,TECHNICAL-DEBT,TODOS,VagueQuantifiers}.md,
    docs/ADR-{003,004,006,007,012,015,017,022,025}.md
  core/src/main/scala/lexer/{LexFailure,Lexer,TokenText}.scala
  core/src/main/scala/vql/result/{EvaluationOutput,VagueQueryResult}.scala
  core/src/main/scala/vql/sampling/{HDRSampler,NormalApprox,ProportionEstimator,
    SampleSizeCalculator,Sampler,SamplingParams}.scala
  core/src/main/scala/vql/semantics/VagueSemantics.scala,
    core/src/main/scala/vql/typed/{Extract,TypedSemantics}.scala,
    core/src/main/scala/vql/quantifier/Quantifier.scala,
    core/src/main/scala/examples/VagueDemo.scala
  the deleted VagueQuantifierSpec.scala at b857d06
  core/.jvm/src/test/scala/parser/NestingBoundStackSpec.scala and the 17
    changed specs under core/src/test/scala
read-in-part:
  docs/ADR-001.md:105-170, docs/ADR-012.md:125-140,
    docs/PLAN-predicate-satisfying-set.md:840-856,
    register docs/dev/TODO.md (lines 3149-3177 by search)
discharged:
  1 plan conformance — 1 finding reported — every signature of §11.2-§11.5
    matches verbatim: SamplingParams.scala:55-60, SampleSizeCalculator.scala:18,
    89-94, ProportionEstimator.scala:20-26, 109, 230-235,
    TypedSemantics.scala:36-42, 78-82, VagueSemantics.scala:72-78, 103-107,
    VagueQueryResult.scala:26-34, 85-89, NormalApprox.scala:80,
    TokenText.scala:6-12, LexFailure.scala:10, Extract.scala:40-51,
    EvaluationOutput.scala:20-23, Sampler.scala:27, 63, 80-84,
    HDRSampler.scala:31, 62, 99, 107-112; every gated main file is on
    PLAN-printer-round-trip-INVENTORY.md except Extract.scala, which
    PLAN-typed-variable-names-INVENTORY.md:26 lists as §11.9 states. Finding:
    ProportionEstimator.scala:240 skips the Exact require of :245-248 at
    sampleSize 0
  2 family search — PASS — EvaluationMode: keep, no enum names exact or sampled
    (`grep -rn "^enum \|^  enum " core/src/main/scala`); sampleSize and the
    four-argument confidenceInterval: keep, beside the existing
    calculateSampleSize and three-argument interval; twoTailedCritical:
    generalise taken, zScore and significantDifference both call it
    (`grep -rn "inverseCDF\|twoTailedCritical\|zScore" core/src/main/scala`);
    TokenText.MaxLength/MaxDecimalLength: keep, NestingBound.scala:29,32 bound
    depth and ParseError.scala:53 a token count (`grep -rn "val Max" …`);
    TokenTooLong: keep in LexFailure, NestingFailure not joined as the plan
    states (`grep -rn "enum .*\(Error\|Failure\|Refusal\|Problem\)" …`);
    WordText.admits, DecimalText.admits: keep, beside LiteralText.admits;
    ProportionEstimate.mode, PercentScale, VagueQueryResult.percent: keep
  3 mechanical bug scan — PASS — Lexer.scala:100-101 (the 65th character
    refused, remaining counted from the opening quote), :157-158;
    HDRSampler.scala:81; SampleSizeCalculator.scala:51-53, 102-106
  4 convention conformance — PASS — no new if/else on a value's cases; the
    branches of SampleSizeCalculator.sampleSize, estimateFromCount and
    ProportionEstimate.toString match on EvaluationMode
  5 test presence — 1 finding reported — every test §11.7 names is present
    (SamplingSpec.scala:113-153, 268-288, 503-547; VagueSemanticsTypedSpec.scala
    e2e at the file's end; LexerSpec.scala:285-302; TokenKindSpec.scala:39-51;
    FOLParserSpec.scala:188-193; VagueQueryParserSpec.scala:625-634;
    ExtractSpec.scala:40-44; QuantifierSpec.scala:207-209); the three LexerSpec
    changes, the VagueQuantifierSpec translation and the summary assertion
    match the approved changes. Finding: VagueQueryResultSpec.scala:339 asserts
    no significance. sbt -batch clean test pass, JVM and Node
  6 drive-by changes — PASS — every hunk traces to §11.2-§11.5 or §11.8
  7 boyscout pass — 3 findings reported (ADR-001 and ADR-012 sketches;
    PLAN-predicate-satisfying-set.md:846; HDRSamplerSpec.scala:149-156
    unchecked type test, pre-existing), edits made: comments in six specs
    brought to the comment style; three superseded passages and the §11.9 file
    list swept in the plan
  8 terminology freshness (name level) — discharged: no glossary
escalated:
  core/src/main/scala/vql/sampling/SampleSizeCalculator.scala:89-106 — the
    finite population correction computed at m = n(N−1)/(N−n), and an interval
    of zero width for a sample of one element of a larger range, which the plan
    does not specify (numeric correctness; code the plan does not specify) →
    complex
  core/src/main/scala/vql/sampling/SampleSizeCalculator.scala:41-53 — the
    exact sample-size formula (numeric correctness) → complex
  core/src/main/scala/vql/semantics/VagueSemantics.scala:72-78,
    core/src/main/scala/vql/result/{EvaluationOutput,VagueQueryResult}.scala,
    core/src/main/scala/vql/sampling/ProportionEstimator.scala:20-26 — public
    signatures and result types change (wire contract) → complex
  core/src/main/scala/lexer/{Lexer,TokenText}.scala — text that lexed is
    refused, and the text types throw for longer text (changed error-path
    semantics) → complex; a lexer and the fields of a refusal that reports on
    a caller's text → security
  core/src/main/scala/vql/result/VagueQueryResult.scala:50 — isExact reads the
    counts while estimate.mode states the mode, and a sampled range of n = N
    prints "exact" (design judgment) → complex
```

```
COVERAGE  tier=security  scope=File scope source 1, named by the user: the
          security tier on the code of §11 of docs/archive/plans/DONE_PLAN-printer-round-trip.md,
          taken as the range b857d06..35d6cf1 (`git diff b857d06 35d6cf1`, 55
          files, commits 6a3ac39, 6c7594e and 35d6cf1). The invoking session
          chose the range: source 3, the last commit alone, leaves out the
          lexer change that triggers this tier. The complex tier has not run
          on this change, so no control-flow location was consumed.
read-in-full:
  CLAUDE.md, docs/WORKING-INSTRUCTIONS.md,
    .claude/skills/{vql-code-quality-review,vql-supply-chain,vql-adr-constraints}/SKILL.md
  docs/archive/plans/DONE_PLAN-printer-round-trip.md:1048-1779 (§11),
    docs/ADR-{003,012,015,017,022,024,025}.md, docs/ADR-007.md:1-175,
    docs/reviews/REVIEW-main.md:551-916
  core/src/main/scala/lexer/{LexFailure,Lexer,TokenKind,TokenText,Token}.scala
  core/src/main/scala/parser/{Combinators,FOLAtomParser,FOLParser,FormulaParser,
    NestingBound,ParseError,SourcePosition,SyntaxFailure,TermParser}.scala
  core/src/main/scala/logic/{FOL,Formula,Term}.scala,
    core/src/main/scala/util/StringUtil.scala
  core/src/main/scala/vql/parser/VagueQueryParser.scala,
    core/src/main/scala/vql/error/{ParseRefusal,QueryError}.scala,
    core/src/main/scala/vql/typed/{Extract,LiteralParser,TypedSemantics}.scala
  core/src/main/scala/vql/sampling/{HDRSampler,NormalApprox,ProportionEstimator,
    SampleSizeCalculator,Sampler,SamplingParams}.scala
  core/src/main/scala/vql/result/{EvaluationOutput,VagueQueryResult}.scala,
    core/src/main/scala/vql/semantics/VagueSemantics.scala,
    core/src/main/scala/vql/quantifier/Quantifier.scala
  hdr-rng: core/src/main/scala/com/risquanter/hdr/HDR.scala:43-96
  register: docs/dev/decision-records/ADR-035-error-leakage-prevention.md:164-245,
    ADR-029-input-injection-defence.md:83-112
read-in-part:
  core/src/main/scala/vql/logic/ParsedQuery.scala:40-147,
    core/src/main/scala/vql/typed/QueryBinder.scala:180-216,
    core/src/main/scala/vql/fragment/FragmentCheck.scala:110-128,
    core/src/main/scala/logic/FOLUtil.scala (variant and subst, by search)
  the diff of core/src/test/scala/{lexer,parser,vql/parser}, of
    core/.jvm/src/test and of examples/VagueDemo.scala; the other changed
    specs and documents by `git diff --stat` and by search for the changed
    symbols
  docs/TODOS.md:594-640 and 765-793, docs/ADR-026.md:76-86
discharged:
  0 corpus — criteria §6, the supply-chain policy, the records above and the
    open items T-015 to T-020 applied; docs/TECHNICAL-DEBT.md holds closed
    entries only
  1 project checklist (criteria §6) — 2 findings reported — point 1: the
    length test at Lexer.scala:100-101 (literal, the 65th character) and
    :157-158 (word and numeral, after lexwhile returned the run), the decimal
    join at :208-209 of two words within the limit; every tree name the
    parsers build is within its text type (TermParser.scala:104-130,
    FormulaParser.scala:76-80, FOLAtomParser.scala:39,71-85 against
    Term.scala:40,48,56, Formula.scala:38,43, FOL.scala:24) and every
    TokenKind.of at a boundary reads a lexer token (TokenKind.scala:78-80),
    so no text type throws behind FOLParser.scala:67-81 or
    VagueQueryParser.scala:55-74; no new recursion (lexStringLit and lex stay
    @tailrec). Finding: Term.scala:64 admits a numeral QueryBinder.scala:211
    and FragmentCheck.scala:124 throw on. point 2: both boundaries catch
    LexerError, ParseFailure, SyntaxError and QueryException only. point 3:
    LexFailure.scala:10,16 holds an Int; a symbolic run of 100 000 characters
    reaches a refusal as TokenKind.UnknownOperator. point 4: no text built and
    parsed again. point 5: SampleSizeCalculator.scala:53 keeps n within
    [1, N], TypedSemantics.scala:162-164 from the range's size. Finding:
    VagueQueryParser.scala:203,205 with QueryError.scala:73,76 (pre-existing).
    point 6: HDRSampler.scala:70-81 selects positions from HDR trials and
    sorts them; HDR.generate returns (k + 0.5)/2^32, so j < N; results are
    Vectors in domain order (TypedSemantics.scala:104-109, 164-178)
  2 input boundaries and injection — PASS — the two boundaries
    FOLParser.scala:63-81 and VagueQueryParser.scala:54-74 lex through
    Lexer.lexWithDecimals; no string is built and handed to a parser; no new
    parser boundary
  3 authentication, authorization, tenancy — discharged: the library
    authenticates and authorizes nobody
  4 web API surface — discharged: the library has no HTTP surface
  5 single-page application — discharged: no page output
  6 distributed and async computation — discharged: no effects and no
    concurrency
  7 secrets, errors, logging — 1 finding reported, a coverage dispute with
    item 7 of the security entry above ("every message in vql/error/* and
    parser/* derives from bounded fields") — each field is a bounded type, and
    ValidationProblem.RangeVariablesNotAnswered and
    QuantifiedVariableNotInRange hold a number of them that follows the
    input (QueryError.scala:73,76, built at ParsedQuery.scala:115-130); no
    println or log call in library main code of the diff
  8 containers and pipeline — discharged: the range changes no file under
    .github/
  9 supply chain — discharged: the range changes neither build.sbt nor
    project/
  10 inline verification — 4 findings kept, 1 CONFIRMED and 3 PLAUSIBLE, the
    behaviour of each reproduced by execution in the sbt console
    (initialCommands) at HEAD 35d6cf1 on the JVM: the length
    limits at 64, 65, 129 and 10^6 characters; a refusal of 268 946 characters
    and 7.5 s for 40 000 answer variables; mkNumeral of 200 digits and
    LiteralText's throw on it; calculateSampleSize = 1 for ε = 1e-160 and the
    throw of zScore for α = 1e-17. Dropped: FOLUtil.variant building a name
    past 64 characters, which no pipeline code calls; Extract[Double] reading
    a Long above 2^53 inexactly, which predates the change and reaches a
    predicate only through a consumer's own dispatcher. Previously accepted:
    T-015, T-017, T-019, T-020. No file under core/ was written, so the suite
    was not run
escalated:
  none
```

```
COVERAGE  tier=routine  scope=File scope source 1, named by the user: the change
          handed over as open changes, which `git diff HEAD` shows empty and
          commit d9a3480 (HEAD, 22 files, `git show d9a3480`) holds, and commit
          5fad74f (`git show 5fad74f`, 1 file). The oracle is §12 of
          docs/archive/plans/DONE_PLAN-printer-round-trip.md. The approval token
          .claude/protocol/approved was not read: the hook refused the command
          that named it.
read-in-full:
  docs/archive/plans/DONE_PLAN-printer-round-trip.md, docs/archive/plans/DONE_PLAN-printer-round-trip-INVENTORY.md,
    CLAUDE.md, docs/WORKING-INSTRUCTIONS.md, docs/reviews/REVIEW-main.md:820-1018
  .claude/skills/{vql-code-quality-review,vql-adr-constraints,vql-supply-chain}/SKILL.md
  docs/ADR-{002,003,004,006,007,012,017,022,023,024,026}.md
  core/src/main/scala/logic/Term.scala, core/src/main/scala/lexer/TokenText.scala
  core/src/main/scala/parser/{NestingBound,ParseError}.scala
  core/src/main/scala/vql/error/QueryError.scala,
    core/src/main/scala/vql/logic/ParsedQuery.scala,
    core/src/main/scala/vql/parser/VagueQueryParser.scala
  core/src/main/scala/vql/sampling/{SampleSizeCalculator,SamplingParams}.scala
  core/.jvm/src/test/scala/parser/NestingBoundStackSpec.scala
  core/src/test/scala/{logic/TermSpec,parser/FOLParserSpec,parser/NestingBoundSpec,
    vql/logic/ParsedQuerySpec,vql/parser/VagueQueryParserSpec,vql/sampling/SamplingSpec}.scala
read-in-part:
  CHANGELOG.md:1-191 (0.24.0), docs/TODOS.md:543-640 (T-014, T-015), register
    docs/dev/TODO.md:3191-3206 (by search). ADR-001, 014, 015, 018, 020 and 025
    were not re-read; their verdict is §12.3's "not relevant"
discharged:
  1 plan conformance — 2 findings reported — every §12 signature matches
    verbatim: NestingBound.scala:8-21, 44, 57-91; QueryError.scala:77-86,
    91-127; ParsedQuery.scala:111-114, 145; ParseError.scala:61-80; every gated
    file of both commits is on PLAN-printer-round-trip-INVENTORY.md:13, 19, 20,
    53, 55, 61, 70, 71. Findings: CHANGELOG.md lacks the "Added" entries §12.6
    names; no plan passage records the five fixes outside §12
    (Term.scala:55-71, SamplingParams.scala:24-28,
    SampleSizeCalculator.scala:51-52, VagueQueryParser.scala:201-214), whose
    sources are ADR-007.md:63 and REVIEW-main.md:972-973, 979, 1008-1010
  2 family search — PASS — TooManyCommas keep, joins NestingFailure
    (NestingBound.scala:16); MaxCommas keep, beside MaxOperators;
    TooManyAnswerVariables keep, ValidationProblem refuses a parsed query and
    NestingFailure counts tokens; MaxAnswerVariables keep; NamesKept keep,
    TrailingKept (ParseError.scala:53) counts tokens after the first;
    keepFirst generalise taken (ParseError.scala:62); andMore generalise taken
    (:76); keepNames reuse taken (QueryError.scala:125); the omitted fields
    keep, named as Trailing's (ParseError.scala:26). Commands, under
    core/src/main/scala: `grep -rn "enum .*\(Error\|Failure\|Refusal\|Problem\)"`,
    `grep -rn "TooMany"`, `grep -rn "val Max\|Kept"`,
    `grep -rn "splitAt\|\.take(\|\.drop("`, `grep -rn ' more"'`,
    `grep -rn "omitted"`, `grep -rn "sortBy(_.value)\|\.sorted"`
  3 mechanical bug scan — PASS — NestingBound.scala:69-73, 88;
    ParsedQuery.scala:111; QueryError.scala:102, 125; Term.scala:57, 68;
    VagueQueryParser.scala:204-214 (both exits reverse, so written order holds)
  4 convention conformance — PASS — no new if/else on a value's cases; new
    members typed; QueryError.scala:4 renames the foundation's ParseError beside
    QueryError.ParseError
  5 test presence — PASS after one test added — every test §12.5 names:
    NestingBoundSpec.scala:42-53, 65; FOLParserSpec.scala:344-358;
    VagueQueryParserSpec.scala:690-713; NestingBoundStackSpec.scala:96-103;
    ParsedQuerySpec.scala:153-222; the five fixes: TermSpec.scala:107-113,
    SamplingSpec.scala:66-69, 122-124. Added: VagueQueryParserSpec "the commas
    between answer variables count toward the comma limit". sbt -batch test
    pass, JVM and Node
  6 drive-by changes — PASS — QueryError.scala:46, 255 are comment edits under
    the boyscout rule; the five fixes are reported under item 1
  7 boyscout pass — 0 findings reported; edit made: QueryError.scala:203, 212
    no longer state a consumer's HTTP mapping
  8 terminology freshness (name level) — discharged: no glossary
escalated:
  core/src/main/scala/vql/sampling/SampleSizeCalculator.scala:51-52 — the
    sample-size formula rearranged so an infinite n₀ gives N (numeric
    correctness; code no plan passage specifies) → complex
  core/src/main/scala/vql/sampling/SamplingParams.scala:24-28 — the alpha
    bound, and whether every alpha it admits has a finite critical value
    (numeric correctness; code no plan passage specifies) → complex
  core/src/main/scala/logic/Term.scala:55-71 — mkConst and mkNumeral throw for
    text they accepted (changed error-path semantics) → complex
  core/src/main/scala/parser/NestingBound.scala:16,
    core/src/main/scala/vql/error/QueryError.scala:77-86,
    core/src/main/scala/vql/logic/ParsedQuery.scala:111-114 — public enum cases
    added and reshaped, and a refusal checked before the range rules (wire
    contract) → complex; a pre-parse check on a caller's text and the fields of
    refusals that report on it → security
```

```
COVERAGE  tier=complex  scope=File scope source 1, named by the user: the
          complex items of the two routine entries above. List A is the four
          items escalated for d9a3480 and 5fad74f. List B is the five items
          escalated for 6a3ac39, on which this tier had not run. The working
          tree's uncommitted edits were read as part of the state. The
          approval token .claude/protocol/approved was not read.
read-in-full:
  CLAUDE.md, docs/WORKING-INSTRUCTIONS.md,
    .claude/skills/{vql-code-quality-review,vql-adr-constraints,vql-supply-chain}/SKILL.md
  docs/ADR-{003,007,012,017,022,023,024,025,026}.md,
    docs/archive/plans/DONE_PLAN-printer-round-trip.md:1040-2127 (§11, §12),
    docs/archive/plans/DONE_PLAN-printer-round-trip-INVENTORY.md, docs/reviews/REVIEW-main.md:700-1101
  core/src/main/scala/vql/sampling/{HDRSampler,NormalApprox,ProportionEstimator,
    SampleSizeCalculator,Sampler,SamplingParams}.scala
  core/src/main/scala/vql/result/{EvaluationOutput,VagueQueryResult}.scala,
    core/src/main/scala/vql/quantifier/Quantifier.scala,
    core/src/main/scala/vql/semantics/VagueSemantics.scala,
    core/src/main/scala/vql/typed/{Extract,QueryBinder,RuntimeModel,TypedSemantics}.scala
  core/src/main/scala/lexer/{LexFailure,Lexer,Token,TokenKind,TokenText}.scala,
    core/src/main/scala/util/StringUtil.scala, core/src/main/scala/logic/Term.scala
  core/src/main/scala/parser/{Combinators,FOLParser,NestingBound,ParseError,TermParser}.scala
  core/src/main/scala/vql/error/{ParseRefusal,QueryError,RuntimeModelError,
    TypeCatalogError,TypeCheckError}.scala,
    core/src/main/scala/vql/logic/ParsedQuery.scala,
    core/src/main/scala/vql/parser/VagueQueryParser.scala,
    core/src/main/scala/vql/fragment/FragmentCheck.scala,
    core/src/main/scala/examples/VagueDemo.scala
  the diffs of d9a3480 and 5fad74f under core/src/main, the diff of 6a3ac39
    for vql/sampling, vql/result, vql/semantics, vql/typed and lexer, and
    VagueQuantifier.scala at b857d06
  the paper, section 4 and Definition 2 (formula (2), "random sample (with
    replacement) of size |S| ≥ f(ε, α)")
  hdr-rng: core/src/main/scala/com/risquanter/hdr/HDR.scala:35-90
read-in-part:
  docs/TODOS.md:594-640 and 739-799 (T-015, T-019, T-020), CHANGELOG.md and
    core/src/test/scala/vql/sampling/SamplingSpec.scala by search,
    core/src/test/scala/vql/semantics/VagueSemanticsTypedSpec.scala:1-110
  register: modules/server/.../foladapter/QueryResponseBuilder.scala,
    QueryServiceLive.scala and QueryProblem.scala by search for the changed
    types, docs/dev/TODO.md entry 72 by search
discharged:
  1 adversarial line scan — 5 findings reported — a sample of one element of
    a larger range has the interval (p, p) (SampleSizeCalculator.scala:80,
    103, reached from TypedSemantics.scala:162-172 when z ≤ 2ε); a share on
    the edge of the acceptance range is refused (Quantifier.scala:127-142,
    162-168, reached from VagueQueryResult.scala:91 and :43); an alpha at or
    below 2^-53 throws inverseCDF's message (NormalApprox.scala:80-82, reached
    from ProportionEstimator.scala:349); a whole percentage prints one low and
    a 99.9% level prints as 100% (VagueQueryResult.scala:71,
    ProportionEstimator.scala:94-96); the answer list reads `(a,)`, `()` and
    `(a, a)` (VagueQueryParser.scala:206-211)
  2 removed-behaviour audit — PASS — the special case N = 1 is held by the
    formula at SampleSizeCalculator.scala:52; `SamplingParams.exact` by
    EvaluationMode.Exact at :20 and the require at ProportionEstimator.scala:
    241-245; the Set's removal of duplicates by OrderedDomain.of
    (RuntimeModel.scala:40) and the sorted positions (HDRSampler.scala:81);
    the sorted names of a validation refusal by keepNames (QueryError.scala:
    124-125); the written order of answer variables by the two reverses
    (VagueQueryParser.scala:209, 211); VagueQuantifier's range checks by
    Quantifier.mk* and checkedQuantifier (VagueQueryParser.scala:171-181)
  3 cross-module tracing — 1 finding reported — the limit of four answer
    variables is reached from VagueQueryParser.scala:117 only, and
    `ParsedQuery(...)` at ParsedQuery.scala:40 builds a query past it;
    register reads satisfied, proportion and the two Vectors' sizes
    (QueryResponseBuilder.scala) and neither isExact nor an interval; its
    task list entry 72 names every changed case
  4 state and interleaving — discharged: the library holds no shared mutable
    state
  5 invariant reconstruction — 2 findings reported — n lies in [1, N]
    (SampleSizeCalculator.scala:54); Exact gives n = N (:20,
    HDRSampler.scala:66, ProportionEstimator.scala:241-245); the margin of the
    size the formula asks for is at most ε at every count of successes (12 609
    cases executed); the estimate lies in its interval
    (ProportionEstimator.scala:35-39); range extraction stays exhaustive
    (TypedSemantics.scala:142); a refusal `mk` throws holds at most 8 range
    names and 4 answer names (ParsedQuery.scala:111 precedes :121 and :131).
    Findings: "Exact gives a one-value interval and a significant result"
    fails for an empty range (TypedSemantics.scala:361-371) and on an edge
    share; a numeral or a variable name may hold a decimal part longer than
    64 characters (TokenText.scala:41-42, Term.scala:68)
  6 design altitude and if/else — 1 finding reported — the alpha bound sits in
    SamplingParams.scala:25-28 and not in NormalApprox.twoTailedCritical,
    which a second caller reaches. No if/else in scope branches on a value's
    cases
  7 terminology freshness (meaning level) — discharged: no glossary
  8 inline verification — every finding CONFIRMED by execution on the JVM and
    on Node, in specs compiled from a scratch directory and not kept; dropped:
    a difference between the platforms in a sample size or an interval (the
    two outputs differ only where a Double is printed, which is T-020); the
    corrected interval's coverage (mean 0.951 to 0.956 over every true share
    for six range sizes, by enumeration of the hypergeometric distribution);
    isExact against estimate.mode, which state two facts. Suite: sbt -batch
    test pass, JVM and Node
the nine areas:
  A1 sample-size formula, rearranged — PASS — SampleSizeCalculator.scala:49-54;
    equal to the exact rational ceiling in 850 executed cases; N for ε² = 0
    and 1 for z = 0
  A2 alpha bound — admits every alpha above 2^-53, each with a finite critical
    value (8.2095 at the smallest) — SamplingParams.scala:25-28; finding under
    item 6
  A3 mkConst and mkNumeral — PASS against ADR-007 C8 — Term.scala:55-71,
    reached from TermParser.scala:56, 109 with lexer text only; finding under
    item 5 on the decimal's parts
  A4 enum cases and the order of refusals — PASS — NestingBound.scala:57-91,
    QueryError.scala:77-86, ParsedQuery.scala:111-138; each reshaped case
    changes arity, so a consumer's match stops compiling
  B5 finite population correction — the method PASS, the sample of one a
    finding — SampleSizeCalculator.scala:90-107
  B6 exact sample-size formula — PASS — SampleSizeCalculator.scala:41-56,
    derived from p(1−p)/n × (N−n)/(N−1) = p(1−p)/n₀
  B7 public signatures and result types — PASS — VagueSemantics.scala:72-88,
    EvaluationOutput.scala:20-23, VagueQueryResult.scala:26-34, 85-99,
    ProportionEstimator.scala:20-39
  B8 the 64-character limit — PASS — Lexer.scala:100-101, 157-158,
    TokenText.scala:9-12; offsets executed at 64, 65 and an unterminated 65
  B9 isExact against estimate.mode — PASS as two facts — VagueQueryResult.scala:
    50, 60; finding under item 5 for the empty range
controls located for the security tier:
  the nesting check — NestingBound.check, NestingBound.scala:57-74, reached
    from FOLParser.scala:69 and VagueQueryParser.scala:59. The two parseTokens
    entries (FOLParser.scala:40, VagueQueryParser.scala:92) run no check
  the token length — Lexer.scala:100-101 and 157-158, reached through
    Lexer.lexWithDecimals from FOLParser.scala:31 and VagueQueryParser.scala:58.
    A lexer passed to FOLParser.parseWithLexer is outside it
  the answer-variable limit and the cut of names — ParsedQuery.scala:111-114,
    QueryError.scala:124-125, reached from VagueQueryParser.scala:117. The
    case-class constructor at ParsedQuery.scala:40 is outside both
  the text bounds of a tree — Term.scala:39-71, reached from
    TermParser.scala:56, 104-130
escalated:
  core/src/main/scala/vql/error/QueryError.scala:218-223 — BindError.details
    holds one error per failing atom, so its size follows the text up to the
    nesting limits (the fields of a refusal that reports on a caller's text)
    → security
  core/src/main/scala/vql/error/QueryError.scala:241-250 —
    UnboundVariableError.boundVariables holds every key of the caller's answer
    tuple (the fields of a refusal that reports on a caller's text) → security
  core/src/main/scala/parser/NestingBound.scala:16,
    core/src/main/scala/vql/error/QueryError.scala:77-86,
    core/src/main/scala/vql/logic/ParsedQuery.scala:111-114 — carried over
    from the routine entry above, unjudged here: a pre-parse check on a
    caller's text and the fields of refusals that report on it → security
```

```
COVERAGE  tier=routine  scope=File scope source 1, named by the user: the work of
          PLAN-printer-round-trip that no entry above records, resolved by the
          invoking session to `git diff d9a3480 HEAD` (commit 082f5c0, 17 files,
          and commit 1805207, 12 files) and the open edit of docs/ADR-012.md.
          The resolution holds: no entry above names 082f5c0 or 1805207, and the
          last two entries end at d9a3480 and 5fad74f. The ADR-012 edit was
          committed as 9598fda during the review, with the same diff. The oracle
          is §4.6, §11 and §12 of docs/archive/plans/DONE_PLAN-printer-round-trip.md. The approval
          token .claude/protocol/approved was not read.
read-in-full:
  docs/archive/plans/DONE_PLAN-printer-round-trip.md, docs/archive/plans/DONE_PLAN-printer-round-trip-INVENTORY.md,
    CLAUDE.md, docs/WORKING-INSTRUCTIONS.md
  .claude/skills/{vql-code-quality-review,vql-adr-constraints,vql-supply-chain}/SKILL.md
  docs/ADR-{001,002,003,004,006,007,012,017,020,022,023,024,025,026}.md
  core/src/main/scala/lexer/TokenText.scala, core/src/main/scala/parser/TermParser.scala
  core/src/main/scala/vql/error/QueryError.scala,
    core/src/main/scala/vql/parser/VagueQueryParser.scala,
    core/src/main/scala/vql/quantifier/Quantifier.scala,
    core/src/main/scala/vql/result/VagueQueryResult.scala,
    core/src/main/scala/vql/typed/TypedSemantics.scala
  core/src/main/scala/vql/sampling/{NormalApprox,ProportionEstimator,
    SampleSizeCalculator,SamplingParams}.scala
  core/src/test/scala/{lexer/TokenKindSpec,logic/TermSpec,parser/TermParserSpec,
    vql/parser/VagueQueryParserSpec,vql/quantifier/QuantifierSpec,
    vql/result/VagueQueryResultSpec,vql/sampling/SamplingSpec,
    vql/semantics/VagueSemanticsTypedSpec}.scala
read-in-part:
  docs/reviews/REVIEW-main.md:1015-1246, CHANGELOG.md:1-240 (0.24.0),
    docs/Architecture.md:130-147 and docs/VagueQuantifiers.md:225-270 with both
    searched, core/src/main/scala/util/StringUtil.scala:75-100. ADR-014, 015
    and 018 were not read: Layer 1 names none of them for this work
discharged:
  1 plan conformance — 1 finding reported — every signature and behaviour
    1805207 adds matches §11.2 and §4.6 verbatim: Quantifier.scala:160,
    VagueQueryResult.scala:47-53, 109-110, TypedSemantics.scala:156,
    TermParser.scala:40-41; 082f5c0's two approved changes match §11.2 and
    §11.3: SampleSizeCalculator.scala:80, 102, TokenText.scala:44-46; every
    gated file is on PLAN-printer-round-trip-INVENTORY.md:15, 19, 42, 43, 44,
    53, 61, 62, 63, 64, 71. Finding: no plan passage records
    NormalApprox.scala:83-92 (hasCriticalValue; §11.2 at line 1361 and §11.6
    at line 1610 still state "alpha in (0, 1)"), SampleSizeCalculator.scala:
    125-128, VagueQueryResult.scala:87-88 or VagueQueryParser.scala:203-225
  2 family search — PASS — acceptsCount keep, accepts (Quantifier.scala:125)
    judges a share; hasCriticalValue generalise taken, the bound
    SamplingParams.scala:25 held, called there and at NormalApprox.scala:89;
    parseVariable's refusal parameter generalise taken
    (VagueQueryParser.scala:187, called at :96, :217, :224); isConstName reuse
    taken (StringUtil.isNumeral, TermParser.scala:41); emptyResult replaced by
    fromEstimate (TypedSemantics.scala:156); PercentScale reuse taken
    (VagueQueryResult.scala:88); Hundredths, WholeInterval,
    DefaultMaxIterations and RefinementGrowth keep, one use each. Commands,
    under core/src/main/scala: `grep -rn "successes\b.*total\|def
    accepts\|acceptsCount\|BigDecimal" .`, `grep -rn "alpha /
    2\|hasCriticalValue\|twoTailedCritical" .`, `grep -rn "PercentScale\|\*
    100\|100\.0\|Hundredths\|percent" .`, `grep -rn "(0.0,
    1.0)\|WholeInterval" vql`, `grep -rn "1\.5\|maxIterations" vql`, `grep -rn
    "isIdentifier\|def parseVariable\|VariableText.of(" vql/parser`, `grep -rn
    "forall(numeric)\|isNumeral\|isNumeric(" .`
  3 mechanical bug scan — PASS — Quantifier.scala:168-176 (each comparison is
    Definition 2 multiplied by n × total); VagueQueryResult.scala:51, 88, 109;
    VagueQueryParser.scala:214-225 (both exits reverse, so written order
    holds); TokenText.scala:45-46; SampleSizeCalculator.scala:127-128;
    NormalApprox.scala:84; ProportionEstimator.scala:95-96
  4 convention conformance — PASS — named top-level imports at
    Quantifier.scala:3 and SampleSizeCalculator.scala:3; no if/else in scope
    meets an item of vql-code-quality-review's if/else checklist; edits made:
    QueryError.scala:71-75 states the rules it cited as ADR-017 §4,
    VagueQueryResult.scala:9-11 states what `satisfied` now holds
  5 test presence — PASS — QuantifierSpec.scala:216-246,
    VagueQueryResultSpec.scala:78-101, 162-169, SamplingSpec.scala:157-190,
    594-595, TokenKindSpec.scala:46-47, TermSpec.scala:114,
    TermParserSpec.scala:278-280, VagueQueryParserSpec.scala:581-585,
    VagueSemanticsTypedSpec.scala:1038-1057; no assertion removed. sbt -batch
    compile pass, JVM and Node, after the two comment edits; the suite was not
    run, because the review changed no executable code
  6 drive-by changes — PASS — ProportionEstimator.scala:111, 136, 139,
    SampleSizeCalculator.scala:3 and TermParser.scala:3-6 are boyscout edits;
    docs/ADR-003.md:97-99, 153, 166 names the function NormalApprox holds;
    QueryError.scala:207, 216 is the edit the routine entry above made
  7 boyscout pass — 1 finding reported — three consumer documents state the
    interval (p, p) for every exact result: CHANGELOG.md:112,
    docs/Architecture.md:136-137, docs/VagueQuantifiers.md:233; §11.2 of the
    plan states (0, 1) for an empty range
  8 terminology freshness (name level) — discharged: no glossary
escalated:
  core/src/main/scala/vql/quantifier/Quantifier.scala:170-171 — the tolerance
    is read as the decimal Double.toString prints, on the JVM and on Scala.js
    (numeric correctness) → complex
  core/src/main/scala/vql/result/VagueQueryResult.scala:47-53 — `satisfied` is
    decided on exact counts while a sampled result's significance reads
    Quantifier.acceptanceRange in Double (numeric correctness) → complex
  core/src/main/scala/vql/sampling/SampleSizeCalculator.scala:125-128,
    core/src/main/scala/vql/result/VagueQueryResult.scala:87-88,
    core/src/main/scala/vql/sampling/ProportionEstimator.scala:95-96 — interval
    end points set to 0 and 1, rounding to a hundredth of a percent, the level
    in decimal arithmetic (numeric correctness; code no plan passage
    specifies) → complex
  core/src/main/scala/vql/sampling/NormalApprox.scala:83-92 — a new public
    function, and twoTailedCritical refuses an alpha it passed to inverseCDF
    (changed error-path semantics; code no plan passage specifies) → complex
  core/src/main/scala/vql/parser/VagueQueryParser.scala:203-225 — a text the
    parser accepted is refused (changed error-path semantics; code no plan
    passage specifies) → complex; a parser that receives a caller's text →
    security
  core/src/main/scala/lexer/TokenText.scala:44-46,
    core/src/main/scala/parser/TermParser.scala:40-41 — a text type a refusal
    carries is narrowed, and the parser's constant test reads caller text (a
    lexer, a parser or a binder that receives a caller's text, or the fields of
    a refusal that reports on it) → security
```

```
COVERAGE  tier=complex  scope=File scope source 1, named by the user: the five
          complex items the routine entry above escalated for commits 082f5c0
          and 1805207 (`git diff d9a3480 1805207`), read at commit 1c5bb9b. The
          oracle is §4.6, §11 and §12 of docs/archive/plans/DONE_PLAN-printer-round-trip.md. The
          routine tier's conformance and convention checks were not repeated.
          The approval token .claude/protocol/approved was not read.
          docs/PLAN-default-tolerance.md changed in the working tree during the
          review. This tier did not write it and did not review it.
read-in-full:
  docs/archive/plans/DONE_PLAN-printer-round-trip.md, docs/archive/plans/DONE_PLAN-printer-round-trip-INVENTORY.md,
    CLAUDE.md, docs/WORKING-INSTRUCTIONS.md
  .claude/skills/{vql-code-quality-review,vql-adr-constraints,vql-supply-chain}/SKILL.md
  docs/ADR-{003,012,017,022,024,025}.md
  core/src/main/scala/vql/quantifier/Quantifier.scala,
    core/src/main/scala/vql/result/VagueQueryResult.scala,
    core/src/main/scala/vql/parser/VagueQueryParser.scala,
    core/src/main/scala/vql/typed/TypedSemantics.scala
  core/src/main/scala/vql/sampling/{NormalApprox,ProportionEstimator,
    SampleSizeCalculator,SamplingParams}.scala
read-in-part:
  docs/TODOS.md:735-799 (T-019, T-020) with every item's status line,
    docs/reviews/REVIEW-main.md:1249-1358, CHANGELOG.md:100-125 and 205-218,
    core/src/main/scala/vql/error/ParseRefusal.scala:31-66,
    core/src/main/scala/lexer/TokenKind.scala:94-105,
    core/src/test/scala/vql/quantifier/QuantifierSpec.scala:1-30 and 205-262,
    core/src/test/scala/vql/sampling/SamplingSpec.scala:1-30, 150-195, 500-535
    and 585-600, core/src/test/scala/vql/result/VagueQueryResultSpec.scala:
    70-170. The other outstanding plans were searched for acceptanceRange,
    isSignificant, significantDifference, BigDecimal, percent, acceptsCount
    and ProportionEstimate( and hold no passage on the findings. register's
    modules/ were searched for callers of the changed symbols. ADR-001, 002,
    004, 006, 007, 014, 015, 018, 020, 023 and 026 were not read: no item of
    the five is a typed-pipeline, layering or encoding change
discharged:
  1 adversarial line scan — 1 finding reported — Quantifier.scala:168-176 (the
    two Long products are each at most 2^62 and the BigDecimal product is
    unrounded; the JVM and Scala.js print one Double with different text and
    the same decimal value, except below 1e-320, where the allowance is under
    1 and no whole-number excess but 0 meets it); VagueQueryResult.scala:47-53,
    87-88, 109-110; SampleSizeCalculator.scala:120-128 (centre and half-width
    are equal at p = 0 and sum to 1 at p = 1, because the critical value is
    not negative); ProportionEstimator.scala:95-96; NormalApprox.scala:83-92
    with inverseCDF at :27-77 (an admitted alpha gives 1 − alpha/2 in
    [0.5, 1 − 2^-53], so the logarithm's argument is at least 2^-53; the
    largest Double below 1 gives the critical value 0); VagueQueryParser.scala:
    187-227. Finding: VagueQueryResult.scala:109-111 judges the counts of a
    ProportionEstimate whose proportion ProportionEstimator.scala:27-39 does
    not tie to them
  2 removed-behaviour audit — PASS — the isIdentifier guard is at
    VagueQueryParser.scala:189, reached from :217 and :224; the empty list is
    :222; the written order is the prepend at :218 and :225 with the reverse
    at :220; the refusal of `(,y)`, `(y, 1)` and `(y,` is the throw at :191
    with the same Found as before; emptyResult's eight fields equal
    fromEstimate(quantifier, ProportionEstimate.empty(mode), 0) at
    TypedSemantics.scala:156 with VagueQueryResult.scala:108-118 and
    ProportionEstimator.scala:114-122; the sample-of-one arms removed at
    SampleSizeCalculator.scala:80 and :102 were approved in §11.2; the bound
    SamplingParams held inline is NormalApprox.scala:84, the same expression
  3 cross-module tracing — PASS — acceptsCount: one caller,
    VagueQueryResult.scala:110, behind `estimate.sampleSize > 0` at :109, with
    successes within the sample by ProportionEstimator.scala:30-33.
    fromEstimate: TypedSemantics.scala:156 and :173. acceptanceRange: one
    caller, VagueQueryResult.scala:48. hasCriticalValue: SamplingParams.scala:
    25 and NormalApprox.scala:89. twoTailedCritical: SamplingParams.scala:35
    and ProportionEstimator.scala:361. zScore: SampleSizeCalculator.scala:47
    and :113. parseVariable: VagueQueryParser.scala:96, :217, :224. register
    calls none of accepts, acceptsCount, acceptanceRange, isSignificant,
    summary, hasCriticalValue, twoTailedCritical or significantDifference.
    Controls on the parser path, for the security tier: the Either boundary
    and its four catch arms, VagueQueryParser.scala:56-76, the only caller of
    parseTokens (:62) in main code; NestingBound.check before parsing, :59,
    with the comma limit at NestingBound.scala:72; the identifier guard of
    every variable name, :189 with isIdentifier at :262-263, reached from :96,
    :217 and :224; the refusal built from the token's kind alone,
    Found.of at lexer/TokenKind.scala:103-105, thrown at :191; the
    answer-variable limit, ParsedQuery.scala:111-113, reached from
    VagueQueryParser.scala:117
  4 state and interleaving — discharged: the library holds no shared mutable
    state
  5 invariant reconstruction — 1 finding reported — a verdict is Definition 2
    on the counts (Quantifier.scala:173-176); an empty range is not satisfied
    and not significant (VagueQueryResult.scala:109, :51-53); an interval end
    point is in [0, 1] (SampleSizeCalculator.scala:127-128); the names of an
    answer list are in written order (VagueQueryParser.scala:220). Not held:
    proportion == successes / sampleSize, the finding of pass 1. Pre-existing:
    ProportionEstimator.scala:350-361 tests alpha only on the path that
    reaches twoTailedCritical
  6 design altitude — PASS — the percentage rule serves the share and both
    interval end points through one function, VagueQueryResult.scala:68-69, so
    an exact result prints its share and its end points alike; the if/else at
    VagueQueryResult.scala:51-53, SampleSizeCalculator.scala:127-128 and
    VagueQueryParser.scala:177-181 are comparisons
  7 terminology freshness (meaning level) — discharged: no glossary
  8 inline verification — 2 findings kept, both constructible from the code as
    read. Tests added: QuantifierSpec.scala:241-266, SamplingSpec.scala:
    192-211. `sbt -batch test` pass, JVM and Node
escalated:
  none
```

```
COVERAGE  tier=security  scope=File scope source 2, the open changes: the
          working tree against HEAD (CHANGELOG.md, VagueQueryResult.scala,
          ProportionEstimator.scala, VagueQueryResultSpec.scala,
          SamplingSpec.scala, docs/VagueQuantifiers.md,
          docs/archive/plans/DONE_PLAN-printer-round-trip.md, and the two stubs
          docs/PLAN-answer-set-enumeration.md and docs/PLAN-default-tolerance.md,
          judged as documents only), the one commit main carries beyond
          origin/main (41f0a67), and the five items the routine entry at
          :1249-1358 and the complex entry at :1361-1459 escalated to this tier,
          all already on main (082f5c0, 1805207 and earlier). No routine or
          complex entry covers the working-tree diff itself. The approval token
          .claude/protocol/approved was read with the Read tool.
read-in-full:
  CLAUDE.md, docs/WORKING-INSTRUCTIONS.md,
    .claude/skills/{vql-code-quality-review,vql-supply-chain,vql-adr-constraints}/SKILL.md
  docs/ADR-{002,003,012,020,022,023,024}.md, docs/TODOS.md, docs/TECHNICAL-DEBT.md,
    docs/archive/plans/DONE_PLAN-printer-round-trip.md, docs/PLAN-answer-set-enumeration.md,
    docs/PLAN-default-tolerance.md, docs/VagueQuantifiers.md, CHANGELOG.md:1-260,
    docs/reviews/REVIEW-main.md (every earlier entry)
  core/src/main/scala/vql/result/{VagueQueryResult,EvaluationOutput}.scala
  core/src/main/scala/vql/sampling/{ProportionEstimator,NormalApprox,SamplingParams,
    SampleSizeCalculator}.scala
  core/src/main/scala/vql/quantifier/Quantifier.scala,
    core/src/main/scala/vql/typed/{TypedSemantics,QueryBinder}.scala,
    core/src/main/scala/vql/semantics/VagueSemantics.scala,
    core/src/main/scala/vql/logic/ParsedQuery.scala,
    core/src/main/scala/vql/parser/VagueQueryParser.scala
  core/src/main/scala/vql/error/{QueryError,TypeCheckError,ParseRefusal}.scala
  core/src/main/scala/lexer/{TokenText,TokenKind,Lexer,LexFailure}.scala,
    core/src/main/scala/parser/{TermParser,NestingBound,ParseError}.scala,
    core/src/main/scala/util/StringUtil.scala, core/src/main/scala/logic/Term.scala
  core/src/test/scala/vql/result/VagueQueryResultSpec.scala,
    core/src/test/scala/vql/sampling/SamplingSpec.scala,
    core/src/test/scala/vql/quantifier/QuantifierSpec.scala,
    core/src/test/scala/vql/semantics/VagueSemanticsTypedSpec.scala:1-110, 660-704
  register: docs/dev/decision-records/ADR-035-error-leakage-prevention.md:160-245,
    ADR-029-input-injection-defence.md:26-125;
    modules/common/.../http/errors/QueryProblem.scala:540-604,
    modules/common/.../http/requests/QueryRequest.scala:38-51 (by search),
    modules/server/.../foladapter/QueryResponseBuilder.scala,
    modules/server/src/test/.../foladapter/QueryResponseBuilderSpec.scala:1-80;
    git log of docs/dev/TODO.md (7a60bf22 drops the pin-bump items)
discharged:
  0 corpus — criteria §6 and its OWASP mapping, the supply-chain policy, the
    records above and the open items T-016, T-018, T-019, T-020 applied
  1 project checklist (criteria §6) — PASS on the open changes, 1 finding
    reported pre-existing (SHOULD-FIX) and 1 NOTE pre-existing — point 1: the
    three requires of ProportionEstimate (ProportionEstimator.scala:26-37) hold
    for every pipeline construction, because the Wilson interval contains the
    share it is computed at (centre − share = (z²/n)(1/2 − p)/(1 + z²/n), whose
    square is at most the half-width's) and the clamps at
    SampleSizeCalculator.scala:127-128 only move an end point toward the share;
    `empty` is 0 in (0, 1) (:122-128); acceptsCount's two requires are met by
    `sampleSize > 0` at VagueQueryResult.scala:113 and the require at
    ProportionEstimator.scala:28-31; significantDifference's require on alpha
    (:343) reads a consumer argument, never caller text, and has no main caller
    in core or register. point 2: the boundary's four catch arms are unchanged,
    VagueQueryParser.scala:68-76. point 3: no refusal field changes in the open
    diff; the escalated fields hold VariableText, WordText, DecimalText,
    LiteralText or an Int (QueryError.scala:76-92, 222-227, 245-254;
    NestingBound.scala:8-21). point 4: no text built and parsed. point 5: the
    computed `proportion` and `marginOfError` are one division each
    (ProportionEstimator.scala:40, 43). point 6: no Set order reaches a result.
    The finding: a scope variable that is neither the quantified variable nor
    an answer variable is bound at QueryBinder.scala:187-192 and refused only at
    TypedSemantics.scala:326-331, so a caller's mistake surfaces as a defect in
    the consumer (A04, the refusal/defect distinction); confirmed by execution
    through VagueQueryParser.parse → bindTyped → evaluateTyped (scratch spec,
    left in the tree because the hook refuses a Bash delete). The NOTE:
    ADR-022.md:45 "A refusal's size does not grow with the input" is not
    literally true of BindError.details (one error per failing atom and per
    conflicting variable, QueryBinder.scala:95-117, 271-279) nor of
    UnboundVariableError.boundVariables; both are bounded by ADR-024's limits,
    at most 258 details of bounded fields
  2 input boundaries and injection — PASS — the answer list:
    parseVariableList VagueQueryParser.scala:211-227 is tail-recursive, reads a
    name after every comma through parseVariable :187-191 with isIdentifier
    :262-263 and VariableText.of, and refuses with Found.of(tokens)
    (TokenKind.scala:103-105), one token's kind; the text types:
    DecimalText.admits TokenText.scala:44-46 tests the length before the
    anchored regex StringUtil.scala:93-94 and splits on a literal char, and
    every lexer decimal passes it (Lexer.scala:157-158, 204-214);
    TermParser.isConstName :40-41 reads StringUtil.isNumeral, linear on at most
    129 characters; NestingBound.check :57-74 is tail-recursive and its
    refusals hold a limit; ParsedQuery.mk :111-114 tests the count before the
    range rules, so answerVariables holds at most 4 names and rangeVariables at
    most 8 (:122, :132 via keepNames QueryError.scala:128-129). No string is
    built and parsed; no new parser boundary. Layer 4: no text type widened
    and no field added, so register ADR-035 §5 and ADR-029 §3 hold
  3 authentication, authorization, tenancy — discharged: the library
    authenticates and authorizes nobody
  4 web API surface — discharged: the library has no HTTP surface
  5 single-page application — discharged: no page output
  6 distributed and async computation — discharged: no effects and no
    concurrency
  7 secrets, errors, logging — PASS — ProportionEstimate.toString
    (ProportionEstimator.scala:94-102) and VagueQueryResult.summary (:68-74)
    print counts, a level, a percentage and the quantifier's three numbers;
    the require messages print numbers; no log call. Register reads
    output.satisfied and output.proportion only (QueryResponseBuilder.scala:
    58-67), and maps UnboundVariableError to a reason naming the variable
    alone (QueryProblem.scala:595-596)
  8 containers and pipeline — discharged: no file under .github/ in the diff
    or in 41f0a67
  9 supply chain — discharged: build.sbt and project/ unchanged
  10 inline verification — 1 finding and 1 NOTE kept, both CONFIRMED (the
    finding by execution on the JVM, the NOTE by reading); dropped: `copy`
    rewriting `satisfied` (Scala 3.8.4 gives `copy` the constructor's access;
    pinned by the assertion added at VagueQueryResultSpec.scala:193-198);
    the interval require failing on a pipeline estimate (refuted above);
    `fromEstimate` tying nothing between domainSize and sampleSize (design
    judgment, handed to complex). Previously accepted: T-019
    (adaptiveEstimate, in a file in scope, unchanged), T-020 (a Double's text
    in summary and prettyPrint), T-017 (Extract.describe), T-018 (runner
    packages, not reached). Suite: `sbt -batch test` pass, JVM and Node, with
    the one assertion added and the scratch spec present
escalated:
  core/src/main/scala/vql/sampling/ProportionEstimator.scala:21-43, 338-365 and
    core/src/main/scala/vql/result/VagueQueryResult.scala:21-40, 107-118 — the
    working-tree diff has had no routine or complex pass: a public case class
    loses two fields and another gains a private constructor (wire contract),
    significantDifference throws for an alpha with no critical value where it
    returned false for an empty estimate (changed error-path semantics), and
    fromEstimate(quantifier, estimate, domainSize) ties nothing between
    domainSize and estimate.sampleSize while isExact reads their equality
    (design judgment) → routine, complex
```

```
COVERAGE  tier=routine  scope=File scope source 2, the open changes: the
          working tree against HEAD (CHANGELOG.md, QueryError.scala,
          ParsedQuery.scala, VagueQueryResult.scala, ProportionEstimator.scala,
          ParsedQuerySpec.scala, VagueQueryParserSpec.scala,
          VagueQueryResultSpec.scala, SamplingSpec.scala, docs/ADR-017.md,
          docs/ADR-022.md, docs/archive/plans/DONE_PLAN-printer-round-trip.md,
          docs/VagueQuantifiers.md; REVIEW-main.md read, not reviewed), and the
          two commits main carries beyond origin/main: 41f0a67 (tests) and
          216ef40 (two plan stubs, judged as documents only). The oracle is
          §11.2 and §12.9 of docs/archive/plans/DONE_PLAN-printer-round-trip.md. The approval token
          .claude/protocol/approved and the inventory were read with the Read
          tool. The security entry above was consumed under the three rules.
read-in-full:
  CLAUDE.md, docs/WORKING-INSTRUCTIONS.md, docs/archive/plans/DONE_PLAN-printer-round-trip.md,
    docs/archive/plans/DONE_PLAN-printer-round-trip-INVENTORY.md, .claude/protocol/approved
  .claude/skills/{vql-code-quality-review,vql-adr-constraints,vql-supply-chain}/SKILL.md
  core/src/main/scala/vql/error/QueryError.scala,
    core/src/main/scala/vql/logic/ParsedQuery.scala,
    core/src/main/scala/vql/result/VagueQueryResult.scala,
    core/src/main/scala/vql/sampling/ProportionEstimator.scala
  core/src/test/scala/vql/logic/ParsedQuerySpec.scala,
    core/src/test/scala/vql/parser/VagueQueryParserSpec.scala,
    core/src/test/scala/vql/result/VagueQueryResultSpec.scala,
    core/src/test/scala/vql/sampling/SamplingSpec.scala,
    core/src/test/scala/vql/quantifier/QuantifierSpec.scala
  CHANGELOG.md:1-240, docs/reviews/REVIEW-main.md:1361-1588
read-in-part:
  docs/ADR-017.md:83-112, 245-259; docs/ADR-022.md:40-60; docs/ADR-003.md:95-150;
    docs/PLAN-answer-set-enumeration.md:1-18, 181-337 with the diff of 216ef40;
    docs/PLAN-default-tolerance.md:1-60 with the diff of 216ef40;
    core/src/main/scala/vql/typed/TypedSemantics.scala:25-134, 310-339;
    core/src/main/scala/vql/sampling/{NormalApprox,SamplingParams}.scala (alpha
    readers); register modules/server/src/test/.../QueryResponseBuilderSpec.scala:40-80
discharged:
  1 plan conformance — PASS — ProportionEstimator.scala:21-43, 117-119 and
    VagueQueryResult.scala:21-40, 107-118 match §11.2 verbatim; QueryError.scala:89-94,
    105, 116-118 and ParsedQuery.scala:84-88, 141-150 match §12.9 verbatim, the rule
    after the two range rules; ProportionEstimator.scala:343 calls
    NormalApprox.twoTailedCritical on entry where the echo wrote
    require(hasCriticalValue(alpha), …): NormalApprox.scala:87-92 requires the same
    predicate with an IllegalArgumentException, so the refused alphas and the
    exception are the same, and the critical value is computed once; every gated
    file is a bullet of the inventory the token names
  2 family search — PASS — ScopeVariablesNotAnswered keep (RangeVariablesNotAnswered
    lists every free range variable and words another rule); ProportionEstimate.share
    keep (the one count share in core/src/main; Quantifier.scala:100-142 divides k by
    n); ProportionEstimate.proportion and marginOfError keep (they replace the removed
    fields); VagueQueryResult.proportion, confidenceInterval, sampleSize and
    satisfyingCount keep (§11.2 keeps every reader unchanged). Commands:
    grep -rn "enum .*\(Error\|Failure\|Refusal\|Problem\)" core/src/main/scala;
    grep -rn "toDouble /\|/ sampleSize" core/src/main/scala/vql
  3 mechanical bug scan — PASS — ParsedQuery.scala:142 removes x and every answer
    variable from the scope's free variables; ProportionEstimator.scala:33-43 the
    require reads a def, so no initialisation order applies
  4 convention conformance — PASS after one comment brought to current state,
    QueryError.scala:71-75
  5 test presence — PASS — ParsedQuerySpec.scala:215-235, VagueQueryParserSpec.scala:
    720-732, VagueQueryResultSpec.scala:191-207, SamplingSpec.scala:178-195, 573-583;
    no assertion weakened; `sbt -batch clean test` pass, JVM and Node, no warning
  6 drive-by changes — PASS — the register-TODO passages of the plan point at
    CHANGELOG.md on the user's ruling; docs/VagueQuantifiers.md:268 drops a
    constructor-shaped example the private constructor made wrong
  7 boyscout pass — 4 findings reported — docs/ADR-022.md:52-56 against
    TypedSemantics.scala:115 and :330 (a coverage dispute with security item 1);
    docs/ADR-017.md:83 and :256; docs/PLAN-answer-set-enumeration.md:263-273;
    CHANGELOG.md:195-196. Two plan passages swept: §11.8's register bullet for
    QueryResponseBuilderSpec and its changelog list
  8 terminology freshness (name level) — discharged: no glossary
escalated:
  core/src/main/scala/vql/logic/ParsedQuery.scala:141-150 — a query whose scope names
    a variable the answer tuple alone supplied evaluated, and is now refused at
    parse time; an unmet scope variable failed at evaluation with
    UnboundVariableError and is now a ValidationError (changed error-path
    semantics) → complex
  core/src/main/scala/vql/sampling/ProportionEstimator.scala:21-43, 338-365 and
    core/src/main/scala/vql/result/VagueQueryResult.scala:21-60, 107-118 — the
    security entry's three triggers stand: two public shapes change, an alpha with
    no critical value now throws for an empty estimate, and isExact (:60) reads
    sampleSize == domainSize while estimate.mode states the mode, with nothing in
    fromEstimate tying the two (wire contract, changed error-path semantics,
    design judgment) → complex
```

```
COVERAGE  tier=complex  scope=File scope source 1, named by the user: the four
          items the routine entry above and the security entry at :1462
          escalated, now commits b382677 and fc8e280 on main (`git show`
          of each), read at fc8e280. The oracle is §11.2 and §12.9 of
          docs/archive/plans/DONE_PLAN-printer-round-trip.md. The routine tier's conformance and
          convention checks were not repeated. The approval token
          .claude/protocol/approved was read with the Read tool. The three
          incoming entries (:1361, :1462, :1591) were consumed under the three
          rules; B9 of the entry at :1219 (isExact against estimate.mode) is
          not re-run.
read-in-full:
  CLAUDE.md, docs/WORKING-INSTRUCTIONS.md, docs/archive/plans/DONE_PLAN-printer-round-trip-INVENTORY.md,
    .claude/protocol/approved
  .claude/skills/{vql-code-quality-review,vql-adr-constraints,vql-supply-chain}/SKILL.md
  docs/archive/plans/DONE_PLAN-printer-round-trip.md:1082-1434 (§11.2), 1661-1725 (§11.6),
    1808-1906 (§11.8-§11.10), 2121-2393 (§12.3-§12.9)
  docs/ADR-{001,002,003,004,006,012,017,020,022,023,024,025}.md,
    docs/TECHNICAL-DEBT.md, docs/TODOS.md:739-799 (T-019, T-020)
  core/src/main/scala/vql/logic/ParsedQuery.scala,
    core/src/main/scala/vql/error/QueryError.scala,
    core/src/main/scala/vql/sampling/{ProportionEstimator,NormalApprox,
    SamplingParams,SampleSizeCalculator,Sampler,HDRSampler}.scala,
    core/src/main/scala/vql/result/{VagueQueryResult,EvaluationOutput}.scala,
    core/src/main/scala/vql/parser/VagueQueryParser.scala,
    core/src/main/scala/vql/typed/{QueryBinder,TypedSemantics}.scala,
    core/src/main/scala/vql/semantics/VagueSemantics.scala,
    core/src/main/scala/vql/quantifier/Quantifier.scala,
    core/src/main/scala/logic/FOLUtil.scala
  core/src/test/scala/vql/result/VagueQueryResultSpec.scala
read-in-part:
  CHANGELOG.md:1-245; core/src/main/scala/lexer/TokenText.scala:70-109;
    core/src/main/scala/logic/Term.scala:20-41;
    core/src/test/scala/vql/logic/ParsedQuerySpec.scala:1-80 and the diff's
    215-235; core/src/test/scala/vql/parser/VagueQueryParserSpec.scala, the
    diff's 720-732; core/src/test/scala/vql/sampling/SamplingSpec.scala, the
    diff's hunks; core/src/test/scala/vql/semantics/VagueSemanticsTypedSpec.scala:
    640-740; core/src/test/scala/vql/typed/CompoundRangeSpec.scala:105-134;
    docs/reviews/REVIEW-main.md:905-916, 1160-1224, 1361-1672.
    register: modules/server/.../foladapter/QueryResponseBuilder.scala,
    modules/server/src/test/.../foladapter/QueryResponseBuilderSpec.scala:1-80,
    modules/common/.../http/errors/QueryProblem.scala:300-330, 555-604;
    modules/ searched for ProportionEstimate, VagueQueryResult,
    significantDifference, marginOfError, ScopeVariablesNotAnswered,
    RangeVariablesNotAnswered, UnboundVariableError, ValidationProblem,
    fromEstimate, isExact, satisfyingCount, confidenceInterval, EvaluationMode,
    answerTuple, evaluateTyped; build.sbt pins vql-engine 0.23.0
discharged:
  1 adversarial line scan — PASS — ParsedQuery.scala:142-150 (the set
    difference `- x -- y` is left-associative; VariableText.of on a tree name
    is total for every name Term.mkVar admits, Term.scala:39-41, and rangeVars
    at :53-54 makes the same call; the rule runs after :112, :122 and :132, so
    a query that also breaks a range rule keeps that refusal);
    QueryError.scala:94, 105, 116-118 (the message's empty answer list prints
    as the plan's §12.9 states); ProportionEstimator.scala:33-43, 117-119 (the
    require reads a def over the two constructor Ints; share is one division
    and 0 for no elements, so empty's share 0 lies in (0, 1)); :343 (the
    critical value is computed once, before the two zero tests at :351 and
    :359, with twoTailedCritical's own require and message, NormalApprox.
    scala:87-92); VagueQueryResult.scala:21-40, 112-118 (apply and copy take
    the private constructor's access, pinned at VagueQueryResultSpec.scala:
    192-198; the four defs read the estimate)
  2 removed-behaviour audit — PASS — the stored share is re-established as
    share(successes, sampleSize) at ProportionEstimator.scala:40, 118-119, and
    the removed require(proportion in [0, 1]) by the counts' require at :28-31,
    which bounds every share the division can give; the stored margin as
    (upper − lower)/2 at :43, the expression both builders computed; the four
    result fields as defs at VagueQueryResult.scala:28-40, each returning what
    fromEstimate copied before (estimate.proportion, confidenceInterval,
    sampleSize, successes); significantDifference's `false` for an empty
    estimate at an alpha with no critical value is removed by the ruling at
    PLAN-printer-round-trip.md:1426-1428 and pinned at SamplingSpec.scala:
    191-194; the evaluation-time refusal of a stray scope variable
    (TypedSemantics.scala:326-331) is superseded at ParsedQuery.scala:141-150
    for every query from mk or parse, and stays reachable for a
    ParsedQuery(...) or a BoundQuery built by hand (VagueSemanticsTypedSpec.
    scala:675-693)
  3 cross-module tracing — 1 finding reported — ProportionEstimate(...) is
    built at ProportionEstimator.scala:123, 175, 267 and in SamplingSpec;
    VagueQueryResult is built at :112 only, reached from TypedSemantics.scala:
    156 and :173, VagueQueryResultSpec.scala:23 and :201, CompoundRangeSpec.
    scala:123; ScopeVariablesNotAnswered is built at ParsedQuery.scala:147 and
    matched at QueryError.scala:105 and :116 only; register reads satisfied,
    proportion and the two Vectors' sizes (QueryResponseBuilder.scala:60-64),
    passes answerTuple = Map.empty (QueryServiceLive.scala:127) and refuses
    every answer variable before the engine (QueryProblem.scala:304-307), so
    no register query used a tuple key as a parameter; register's
    QueryResponseBuilderSpec.scala:46-71 builds both changed shapes by their
    0.23.0 constructors, and its ParseProblem.fromValidation (QueryProblem.
    scala:308-322) matches ValidationProblem exhaustively, so both stop
    compiling at 0.24.0, as plan §11.8:1861-1866 and CHANGELOG.md:81-88,
    127-136 record; significantDifference has no caller in core main or
    register. Controls on the parser path for the security tier: unchanged
    from the entry at :1429-1437, plus the scope rule at ParsedQuery.scala:
    141-150, reached from VagueQueryParser.scala:117 behind the boundary at
    :56-76. Finding: fromEstimate(quantifier, estimate, domainSize) at
    VagueQueryResult.scala:107-118 ties domainSize to estimate.sampleSize by
    no require; both pipeline callers pass rangeElements.size, which
    estimateFromCount also receives (TypedSemantics.scala:170, 173)
  4 state and interleaving — discharged: the library holds no shared mutable
    state
  5 invariant reconstruction — the finding of item 3 — held: 0 ≤ successes ≤
    sampleSize (ProportionEstimator.scala:28-31); the share lies in the
    interval ± 1e-4 for every builder (:33-37; Exact gives (p, p) at :264 and
    SampleSizeCalculator.scala:102; Sampled gives the Wilson interval at
    m ≥ n, which contains p); satisfied is Definition 2 on the counts with
    sampleSize > 0 guarding acceptsCount's require (VagueQueryResult.scala:
    113-114, Quantifier.scala:161); isSignificant's point-interval test holds
    for every exact estimate because the accessor at :40 and the builder at
    :262 compute share from the same two Ints; fvFOL(scope) \ {x} ⊆ y for
    every ParsedQuery mk returns (ParsedQuery.scala:142-152), so the binder's
    environment after the scope holds no name outside x, y and the range's
    names, and the evaluation environment (TypedSemantics.scala:44, 107)
    holds every VarRef the scope meets. Not held: sampleSize ≤ domainSize on
    a VagueQueryResult, and sampleSize == domainSize under Exact
  6 design altitude — PASS — parse time for the scope rule is the ruling
    PRT-D-9 (PLAN-printer-round-trip.md:2267); the rule reuses keepNames and
    the shape of RangeVariablesNotAnswered; the if at ParsedQuery.scala:143,
    ProportionEstimator.scala:119, :351 and :359 are predicates, and no
    if/else in scope branches on a value's cases. "exact" names a request in
    EvaluationMode.Exact and an outcome in isExact; B9 at :1219 recorded them
    as two facts, and that stands
  7 terminology freshness (meaning level) — discharged: no glossary
  8 inline verification — 1 finding kept, PLAUSIBLE: constructible now by a
    direct call to fromEstimate, not reachable through evaluate; dropped: a
    VariableText.of throw from the new line (every tree name passed
    Term.mkVar's admits test; a Term.Var built by its private[logic]
    constructor is the pre-existing exposure of rangeVars); a changed
    refusal for a query that breaks both a range rule and the scope rule (the
    range rules run first); a register query that used a tuple key as a
    parameter (register passes Map.empty); copy rewriting satisfied (pinned).
    No test added. Boyscout: VagueQueryParser.scala:53 "breaks a range rule"
    brought to "breaks a range or scope rule"; `sbt -batch compile` pass, JVM
    and Node
escalated:
  none
```

```
COVERAGE  tier=routine  scope=File scope source 2, the open changes: the four
          commits on main that origin/main lacks (069664e, f3417d6, f336681,
          1e137e4; `git diff origin/main...HEAD --name-status`) and the two
          staged renames that close PLAN-no-default-parameters
read-in-full:
  docs/archive/plans/DONE_PLAN-no-default-parameters.md
  docs/archive/plans/DONE_PLAN-no-default-parameters-INVENTORY.md
  docs/PLAN-set-valued-argument-term.md
  docs/PLAN-open-review-items.md
  core/src/main/scala/vql/sampling/SamplingParams.scala
  every hunk of the 20 main and build files and 18 spec files of the diff,
    with the enclosing function; the docs hunks of CHANGELOG.md, README.md,
    CLAUDE.md, ADR-003, ADR-004, ADR-012, ADR-017, Architecture.md,
    TODOS.md, the four plans' sync sections, the two edited PROMPT files and
    vql-code-quality-review/SKILL.md
discharged:
  1 plan conformance — 1 finding reported (the plan close left five documents
    naming docs/PLAN-no-default-parameters.md). Every signature of plan §3.1
    to §3.11 matches the code verbatim (FOLPrinter.scala:77, 222;
    PrinterUtil.scala:73-80; FOLSemantics.scala:323; SamplingParams.scala:20,
    121-134; HDRSampler.scala:99, 103-109; Sampler.scala:68-72;
    ProportionEstimator.scala:203-209, 285-291, 329-333, 372-377;
    Quantifier.scala:64, 70, 76; BoundQuery.scala:65-70;
    ParsedQuery.scala:40-45, 163-170; MapDispatcher.scala:59-61;
    TypeCatalog.scala:67-73, 86-92). The plan's search (§7.2) prints nothing.
    build.sbt is outside the inventory; its one line is the version bump
    CLAUDE.md "Versioning and release" gives the user. Architecture.md and the
    two test changes carry rulings; the plan's §0, §7.1, §8 and §9 were swept
    to them
  2 family search — PASS. Added: SatisfyingSetSpec `private val x:
    VariableText` (No action, keep: names the literal the seven calls repeat;
    no member of the spec held it). Removed, as plan §3.13 states:
    HDRConfig.forTesting, Sampler.apply, ProportionEstimator.Alpha95 and
    DefaultMaxIterations; `grep -rn "forTesting\|Sampler\.apply\|Alpha95\|
    DefaultMaxIterations" core` finds none in code
  3 mechanical bug scan — PASS. Each written argument equals the removed
    default: printTerm(_, 0) at FOLPrinter.scala:176, 178; mkAtLeast/mkAbout
    with DefaultTolerance (ParsedQuery.scala:183, 209); SamplingParams.default
    for SamplingParams() (HDRSamplerSpec); HDRConfig.default.copy(f = v) for
    HDRConfig(f = v) in every spec; epsilon = 0.1 beside each alpha-only
    SamplingParams; seed4 = 0L in HDRSamplerSpec's forEntityVar; both
    printBinaryInfix callers already passed rightAssoc (FOLPrinter.scala:154,
    298)
  4 convention conformance — 1 finding reported (whitespace after `=` on 14
    spec lines); the if/else sites of the changed non-ported files
    (HDRSampler.scala:65-67, ProportionEstimator.scala:137, 211, 252, 293, 302,
    342, 350, 379, TypeCatalog.scala:113-143, ParsedQuery.scala:112-143,
    PrinterUtil.scala:36) are comparisons or predicates; comments in the
    changed files state current behaviour (MapDispatcher.scala:57 "(planned)"
    removed, FolModel exists)
  5 test presence — PASS. `sbt -batch test`: pass, JVM and Node. One test
    removed (HDRSamplerSpec, ruled); one retitled, assertion unchanged
    (MapDispatcherSpec.scala:59-61), which the same ruling's reason covers
  6 drive-by changes — 1 finding reported: commit f336681 holds
    PLAN-open-review-items.md (new) and six corrections to CHANGELOG.md's
    0.24.0 section, beside T-021
  7 boyscout pass — 2 findings reported: outstanding plans that NDP's landing
    made stale (PLAN-predicate-satisfying-set.md:400-406,
    PLAN-default-tolerance.md:39-45, PLAN-open-review-items.md:7-11, 100,
    253-257, 277-280, 289-290, 369). Previously accepted:
    ProportionEstimator.scala:270-272 scaladoc of adaptiveEstimate (T-019,
    superseded by PLAN-open-review-items.md §3)
  8 terminology freshness (name level) — discharged: no glossary
  9 structure check — PASS on the code; plan §3.14's lines match for the
    printer (round trip FOLPrinterSpec, pass), significantDifference,
    integerModel, the smart constructors, the factories and the case classes
    (none). adaptiveEstimate escalated: plan §3.14 says holds, aggregation;
    PLAN-open-review-items.md §7 says sequencing
  rule consistency — 1 finding reported: the ruling that register gets no
    task-list item against CLAUDE.md "What this is",
    vql-adr-constraints Layer 4 and vql-code-quality-review §4
escalated:
  core/src/main/scala/vql/sampling/ProportionEstimator.scala:285-311 — which
    structure adaptiveEstimate's job needs; two plans state two (design
    judgment) → complex
```

```
COVERAGE  tier=complex  scope=File scope source 1, named by the user: the routine
          tier's escalation (ProportionEstimator.scala:285-311, which structure
          adaptiveEstimate's job needs) and the entry trigger "numeric or
          statistical correctness" over the four commits 069664e, f3417d6,
          f336681, 1e137e4 (git diff origin/main...HEAD -- core)
read-in-full:
  core/src/main/scala/vql/sampling/{ProportionEstimator,SamplingParams,
    SampleSizeCalculator,HDRSampler,Sampler,NormalApprox}.scala
  core/src/main/scala/vql/typed/TypedSemantics.scala:140-200 (evaluateOverRange,
    the one main caller of the sampling package)
  core/src/test/scala/vql/sampling/{SamplingSpec,HDRSamplerSpec}.scala; the
    hunks of FisherYatesHDRSpec and NormalApproxSpec with their tests
  docs/ADR-003.md, docs/ADR-012.md, docs/ADR-017.md, docs/ADR-025.md
  docs/PLAN-open-review-items.md; docs/archive/plans/DONE_PLAN-no-default-parameters.md
    §0, §3, §4, §7; docs/TODOS.md T-019; CHANGELOG.md:1-90; CLAUDE.md;
    docs/WORKING-INSTRUCTIONS.md; .claude/protocol/approved
  git show 1e137e4 and git diff origin/main...HEAD for the sampling sources, the
    typed sources and every test that writes a sampling value
  hdr-rng: /home/danago/projects/hdr-rng/core/src/main/scala/com/risquanter/hdr/HDR.scala
  register: grep over modules/ for every changed sampling symbol
discharged:
  1 adversarial line scan — PASS — SamplingParams.scala:41-44 and :129-134 build
    the former defaults (0.1, 0.05; four zero seeds) through the case-class
    apply, whose require ran under the old default too; HDRSampler.scala:76
    j < populationSize because HDR.scala:81 gives trial in [0.5/2^32, 1 - 0.5/2^32]
  2 removed-behaviour audit — PASS — Alpha95 (0.05) → SamplingSpec.scala:592,
    597, 671 pass 0.05; DefaultMaxIterations (5) → the one caller
    SamplingSpec.scala:548 passes 3, as before; Sampler.apply → HDRSampler.apply,
    no caller left; HDRConfig.forTesting → HDRConfig.default, no caller left;
    the removed test "forEntityVar defaults seed3/seed4 to 0" pinned a removed
    default, and FisherYatesHDRSpec.scala:495 still pins forEntityVar against
    HDRConfig; every SamplingParams(alpha = …) gained epsilon = 0.1 and every
    HDRConfig(f = v) became HDRConfig.default.copy(f = v) (the diff's 160
    changed lines, read one by one)
  3 cross-module tracing — PASS — main: TypedSemantics.scala:162-172 calls
    SampleSizeCalculator.sampleSize, HDRSampler.apply(config) and
    estimateFromCount, none of whose signatures changed; register: four sites
    read HDRConfig.default (QueryServiceLive.scala:128 and three specs), kept;
    register builds no SamplingParams and calls no estimator; the statistics
    are unchanged by construction: SampleSizeCalculator.scala and
    NormalApprox.scala are not in the diff, and the four sampling files in it
    change signatures, scaladoc and two private constants only
  4 state and interleaving — discharged: the library holds no shared mutable
    state
  5 invariant reconstruction — PASS — reproducibility: HDRSampler holds no
    state and HDR.generate is pure, so one config and one population give one
    sample; selection without repeats and in population order:
    HDRSampler.scala:71-81; counts and interval consistent:
    ProportionEstimator.scala:31-55 requires; the former defaults and the
    named constants are the same values (SamplingSpec.scala:21-45)
  6 design altitude — structure outcome for the escalated item: No action
    (holds, sequencing). adaptiveEstimate reads each estimate's margin before
    deciding whether to draw again (ProportionEstimator.scala:301-305), so the
    job needs a data-dependent stop and the refine loop is written as one.
    The law was tested with the input that breaks it, an estimate whose margin
    exceeds ε: none exists, because calculateSampleSize returns n with
    m = n(N-1)/(N-n) ≥ n₀ = z²/(4ε²) and the Wilson half-width at m is at most
    z/(2√(m+z²)) < ε, so the chain is one step and lines 306-310 are
    unreachable. The aggregation the archived plan §3.14 names is the callee's
    (estimate → estimateFromCount, the instance in vql-algebraic-structure).
    1 finding reported (DONE_PLAN-no-default-parameters.md §3.14 line).
    if/else: every if in the six sampling files is a comparison or a predicate
  7 terminology freshness (meaning level) — discharged: no glossary
  8 inline verification — the unreachable loop CONFIRMED by execution: two
    tests added to SamplingSpec.scala after "adaptive estimate refines if
    needed" (the margin at share 1/2 of calculateSampleSize's size is at most ε
    for ε in {0.01, 0.1, 0.5, 0.99}, α in {0.001, 0.05, 0.5}, N in 1..10000;
    adaptiveEstimate equals estimateWithSampling for four params, six sizes
    and shares 1/3 and 0); previously accepted: T-019, superseded by
    PLAN-open-review-items.md §3 and ORI-D-2
  suite: sbt -batch test pass, JVM and Node; one comment and two tests changed
    in SamplingSpec.scala, no production code
escalated:
  none
```
