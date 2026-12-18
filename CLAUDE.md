# CLAUDE.md

This file provides guidance to Claude Code when working in this repository. It is
loaded at the start of every session here, and it is what makes the rules below
bind: a rule kept only in a document nothing loads binds no session.

## Read before acting

- `docs/WORKING-INSTRUCTIONS.md` — the phase protocol, the code standards for the
  ported core, the ADR lifecycle, integration verification and the report formats.
  **Read it in full at the start of a session and before marking a phase
  complete.** It is binding; this file holds the gates, and that file holds the
  procedure.
- The global skill `plan-protocol` — **before writing, adopting or amending a
  plan, before writing a signature echo, before asking for a file to be added to
  an inventory, and before closing a plan.** It holds the procedures the gates
  below name: the plan gate's seven items, adopting a plan, the signature echo,
  the fixes that need no plan document, forced extension against real deviation,
  and amending an inventory. The vql-engine column of its table holds what is
  specific here.
- `vql-adr-constraints` (`.claude/skills/vql-adr-constraints/SKILL.md`) — **before
  planning, implementing or reviewing any change, and before judging whether a
  plan is ready.** It routes to the decision records in `docs/` that bear on the
  kind of work in hand. The records are then read in full; the skill holds none of
  their content.
- The global skill `algebraic-structure`, with `vql-algebraic-structure`
  (`.claude/skills/vql-algebraic-structure/SKILL.md`) — **before writing the
  signatures of a plan, before writing a signature echo, and before editing an
  operation under `core/`.** The project skill holds this library's instance of
  each structure.
- The global skill `family-search`, with the "Family search" section of
  `vql-algebraic-structure` — **before writing the signatures of a plan, before
  writing a signature echo, and before adding a type or a member.** The section
  holds this library's families.

The global instructions (`~/.claude/CLAUDE.md`) and the global skills bind here as
in every repository. Three of them are named because a step below depends on them:
`plan-writing-style` before writing or reviewing a plan, `doc-writing-style` before
writing a consumer-facing document such as `README.md`, and `boyscout` before
editing source. A review runs through `/code-review-routine`,
`/code-review-complex` or `/security-review-deep`, which apply
`vql-code-quality-review`'s criteria under `review-protocol`'s process rules.
The user starts every review. A report of completed code changes names
`/code-review-routine` as due, as the global `landing-work` skill states.

## HARD GATES — always in force

These bind at the moment of the tool action. They override any harness or system
autonomy default ("operate autonomously", "proceed without asking"). If a default
conflicts with a gate, name the conflict and stop (G7).

A hook enforces one part of G3: an edit to the gated region needs an approved plan
whose file inventory lists the file ("Mechanical enforcement" below). Every other
gate binds by instruction alone, so its check is made by you, before the edit.

- **G1 Echo before code.** No edit that introduces or changes a signature, type or
  behaviour until its signature echo was presented in a previous turn and answered
  with an accepted signal ("proceed", "approved", "continue", "implement option X").
  An approved plan that passes the plan gate satisfies this for every signature it
  contains verbatim. A deviation from the plan's signatures stops work.
- **G2 Decision triggers.** The nine triggers listed below → present the decision
  and wait.
- **G3 Plan coverage comes from a plan that passes the plan gate** of
  `plan-protocol`. A chat go-signal authorizes at most writing that document. A
  stub, a prompt file or a scratch note confers nothing. Elevate it into a plan
  that passes the gate, present it, and get approval on the document itself.
- **G4 ADR review before code.** The planning-phase review — the per-ADR verdict over
  every record in force — is presented, and the halt honoured, before the first
  source edit of a task.
- **G5 Green is the only done.** `sbt test` runs both platforms, and both are green.
  No "pre-existing failure" excuse.
- **G6 Halt after presenting** any plan, echo, review or option list. No further tool
  calls until an accepted signal.
- **G7 Escalation is the only exit** from a rule conflict, or from a rule that would
  produce a demonstrably worse outcome. Silent deviation and silent compliance are
  both violations.
- **G8 A plan ships whole.** A plan is done only when every item in its scope has
  landed green. Two things are not deferral: work blocked on something that does not
  exist yet, which becomes its own plan, and a discovery that is off-theme and not a
  direct next step, which is surfaced as a decision on how to route it.

Non-waivers, refuted in advance: "the user said proceed" reaches only what the plan
contains. "Only additive", "matches convention", "no viable alternative", "tests are
green" and "the halt would be noise" waive nothing. "The plan wording is loose" waives
nothing: behavioural wording in an approved plan is specification, and a divergence
between plan and code is resolved by which side a ruling authorized.

### Decision triggers

Stop and present the decision before:

1. Changing a public signature, a published name, or behaviour a library consumer
   would notice
2. Writing `asInstanceOf` or any other unsafe cast outside the boundaries ADR-015
   sanctions, or any other escape hatch
3. Adding a library dependency
4. Changing a case class field, or adding or removing a parameter
5. Changing how existing code behaves, as opposed to adding code beside it
6. Choosing a solution that carries a trade-off, limitation or caveat
7. Writing a recursive type that needs special handling for serialization
8. Removing, weakening or reframing a test assertion
9. Following a rule that appears to produce a worse outcome, or that conflicts with
   another rule or a harness default

The litmus test is the consumer: if the change affects anything register or another
user of the published library would notice, ask first. Whether a stop is a real
decision is settled by the global instructions' "What counts as a decision" and the
global `decision-guide` skill's test for a real decision.

## Mechanical enforcement

A PreToolUse hook, `.claude/hooks/protocol-gate.sh`, gates edits to the **gated
region**: `core/`, `project/`, `build.sbt` and `.github/`. Those files build,
test and release the published artifact. Documents, decision records, plans and
skills are outside it.

The user-owned token, `.claude/protocol/approved`, names the approved plans. Each
plan's inventory, `docs/PLAN-<slug>-INVENTORY.md`, lists the files. An edit is
allowed only if the file is on a bullet line of the inventory of a plan the token
names. An edit under `core/src/test/`, `core/.jvm/src/test/` or
`core/.js/src/test/` is also allowed when that inventory lists any
`core/src/main/` file. A file the inventory does not name is denied even
mid-plan: stop, and follow `plan-protocol`, "When the inventory does not name a
file".

The hook also refuses, in Bash, any command naming the protocol machinery, any
third-party package download or install, and any write into the gated region or
into an inventory.

Never write the protocol machinery — `.claude/protocol/` other than `pending`,
`.claude/hooks/`, `.claude/bin/`, `.claude/settings.json` — or any
`*-INVENTORY.md`. Reading them is fine.

**Closing a plan.** When every item has landed green, present this block with the
plan's name filled in, as `plan-protocol`, "Closing a plan", states. The user runs
it.

```bash
P=PLAN-<slug>; sed -i "\#^docs/$P.md\$#d" .claude/protocol/approved && git mv docs/$P.md docs/archive/plans/DONE_$P.md && git mv docs/$P-INVENTORY.md docs/archive/plans/DONE_$P-INVENTORY.md && echo "--- token now approves ---" && cat .claude/protocol/approved && echo "--- files still naming the old path ---" && grep -rln "docs/$P" docs README.md CLAUDE.md .claude/skills
```

The last command lists the documents that still name the plan at its old path.
They are repointed at `docs/archive/plans/DONE_$P.md` in the same pass.

## Where the knowledge lives

| Document | Owns |
|---|---|
| `CLAUDE.md` (this file) | The gates, the mechanical enforcement, the commands, versioning |
| `~/.claude/skills/plan-protocol/SKILL.md` (global) | The plan gate, the signature echo, amending an inventory, closing a plan |
| `.claude/hooks/protocol-gate.sh`, `.claude/bin/approve-inventory` | The gate on edits and the user's approval script; user-owned |
| `docs/PLAN-*-INVENTORY.md` | Each approved plan's file inventory; written only by the user |
| `docs/WORKING-INSTRUCTIONS.md` | The phase protocol, code standards, ADR lifecycle, report formats |
| `.claude/skills/vql-adr-constraints/SKILL.md` | Which decision records bear on a change, and where records meet |
| `~/.claude/skills/algebraic-structure/SKILL.md` (global) | The algebraic structures, their laws, the structure check and its four outcomes; run for a plan, an echo and a review |
| `~/.claude/skills/family-search/SKILL.md` (global) | The family search and its four outcomes; run for a plan, an echo and a review |
| `.claude/skills/vql-algebraic-structure/SKILL.md` | This library's instance of each structure, its families for the family search, and its meanings of "validation" |
| `.claude/skills/vql-code-quality-review/SKILL.md` | The criteria the review tiers apply, including the library's security checklist |
| `.claude/skills/vql-supply-chain/SKILL.md` | Dependency pins, the adoption cooldown, the trust policy, what is verified |
| `docs/reviews/` | The coverage entries the review tiers write, one file per branch |
| `docs/ADR-*.md` | Which design constraints bind |
| `docs/Architecture.md` | The package map, the layers and the evaluation pipeline |
| `docs/VagueQuantifiers.md` | The paper's theory mapped to the implementation |
| `docs/PLAN-*.md` | What is being built. A `DONE_` prefix marks a finished plan |
| `docs/TODOS.md`, `docs/TECHNICAL-DEBT.md` | Recorded work items and acknowledged limitations |
| `docs/RELEASE.md` | How a version is built, signed and published |

## What this is

vql-engine is a Scala 3 first-order logic engine with vague quantifiers, published to
Maven Central as `com.risquanter::vql-engine` and cross-built for the JVM and
Scala.js. The foundation is a port of Harrison's OCaml code, preserved under ADR-007.
The vague layer under `vql/` implements the probabilistic semantics of Fermüller,
Hofer and Ortiz (2016) through a many-sorted typed pipeline (ADR-001).

Its consumer is register, a sibling checkout at `/home/danago/projects/register/`,
which pins a published version. A change to the public surface is a change to
register's dependency, so the plan names what register must do, and that is written
into `CHANGELOG.md`. Nothing is written into register's task list.

`CHANGELOG.md` describes one release. Its title names the version it upgrades from
and the version it upgrades to, and each release replaces its content. It is kept
current with every change that lands for the release. A consumer upgrading across
several releases reads the earlier versions of the file from git, and the file says
so.

First-party dependency: `hdr-rng`, read from `/home/danago/projects/hdr-rng/core/`,
never from a jar.

## Commands

```bash
sbt test                                   # both platforms, the whole suite
sbt folEngineJVM/test                      # JVM only
sbt folEngineJS/test                       # Scala.js only
sbt "folEngineJVM/testOnly *QueryBinderSpec"   # one suite
sbt publishLocal                           # local artifact for a consumer to try
```

`sbt test` on the root project aggregates both platforms and is the command G5
requires. Continuous integration runs `sbt -batch +test` (`.github/workflows/pr-build.yml`).
Report results as pass or fail only.

## Versioning and release

`build.sbt` `ThisBuild / version` is the version, under early-semver
(`versionScheme := Some("early-semver")`). While the version is below 1.0.0:

| Change | Bump |
|---|---|
| A public signature removed or changed, a case removed, behaviour a consumer relies on changed | MINOR `0.Y.0` |
| Any other change to shipped code | PATCH `0.y.Z` |
| Docs, tests or tooling only | none |

The user runs every version change, commit and release. With each landed step's
proposed commits, present the version change as its own line above the commit block,
for example `sed -i 's/^ThisBuild \/ version      := .*/ThisBuild \/ version      := "0.18.0"/' build.sbt`.
A release follows `docs/RELEASE.md`, whose authorization step needs the user's
hardware key, so the agent never starts one.

Commit messages follow the repository's recent `git log` style and carry no AI
attribution.

## Correct by construction

- **`require` for what a value is, `Either` for what depends on state** (ADR-012).
  The ported core throws internally, and the two `Either` boundaries are
  `FOLParser.parse` and `VagueQueryParser.parse`.
- **The typed pipeline is the only evaluation path** (ADR-001). A `ParsedQuery` is
  bound once into a `BoundQuery`, and the catalog and model are valid by construction.
- **No cast at a value boundary** (ADR-015). A dispatcher reads `args(i).extract[A]`.
- **Sort identity is an opaque type**, `TypeId` or `SymbolName`, never a bare string
  key (ADR-001). Both are declared in `vql.id`, below `vql.error` and `vql.typed` (ADR-023).
- **The foundation never imports `vql.*`, and `vql.error` never imports `vql.typed`**
  (ADR-004, ADR-023).
- **A pure-data sum is an `enum`; a hierarchy with per-variant behaviour is a
  `sealed trait`** (ADR-006).
- **No parameter and no case class field has a default value.** A caller writes
  every argument.
