# Implementation Plan: Open Review Items

**Status:** DRAFT, design level, 2026-12-09. `ORI-D-2` is ruled A
(2026-12-11). `ORI-D-1` is open (§5). No
code is authorized until the user rules them and approves this document.
**Plan code:** `ORI`, the initials of the filename slug `open-review-items`.
Decisions are `ORI-D-<n>`.
**Version this was read at:** 0.25.0, which is not released.
**Target version:** the next minor version after the last released one.
§3 removes or changes a public method, and §4 changes text a consumer reads,
so the minor version bumps under early-semver. If 0.25.0 is still unreleased
when this plan lands, it ships in 0.25.0. Otherwise it ships as 0.26.0. §2
touches workflows only and needs no version change of its own.
**Origin:** `docs/TODOS.md` T-018, T-019 and T-020. The reviews of 0.24.0
recorded all three.

---

## 1. What this plan does

It closes three items the reviews of 0.24.0 left open. Each has its own
section, and they share nothing but the release they ship in.

| Item | What is wrong | What this plan does |
|---|---|---|
| T-018 | Two workflows install packages on the runner, and the supply-chain policy has no rule for them | the install steps go, because the runner image already carries every tool they install. The policy gains a rule for the runner |
| T-019 | `adaptiveEstimate` was recorded as reporting an interval whose coverage falls short | the shortfall cannot happen, because its refinement loop never runs (§3.1). The function is removed, under `ORI-D-2` A |
| T-020 | a `Double` in a printed text reads differently on the JVM and on Scala.js | one function writes a `Double` for a text, and every such site calls it |

## 2. T-018 — packages on the runner

### 2.1 What the workflows install, and what the image already holds

Two steps install distribution packages before the job that uses them:

```yaml
# .github/workflows/ci-build.yml, line 30, in the job that holds the signing key
run: sudo apt-get update -y && sudo apt-get install -y jq gpg zip
# .github/workflows/release.yml, line 101
run: sudo apt-get update -y && sudo apt-get install -y jq unzip
```

`ci-build.yml` never calls `jq`. It calls `gpg` to sign, `zip` to bundle and
`unzip -l` to list the bundle. `release.yml` calls `jq` to read the run's JSON
and `unzip` to open the bundle.

GitHub publishes the contents of each hosted image in the repository
`actions/runner-images`. Both Ubuntu images that a workflow can name carry all
four tools. The versions below were read on 2026-12-09 from the image versions
named:

| Package | `ubuntu-24.04`, image 20261129.29.1 | `ubuntu-26.04`, image 20261129.15.1 |
|---|---|---|
| `gnupg2`, which provides `gpg` | 2.4.4-2ubuntu17.6 | 2.4.8-4ubuntu3.1 |
| `jq` | 1.7.1-3ubuntu0.24.04.2 | 1.8.1-4ubuntu2 |
| `unzip` | 6.0-28ubuntu4.1 | 6.0-29ubuntu1 |
| `zip` | 3.0-13ubuntu0.2 | 3.0-15ubuntu3 |

`ubuntu-latest` names `ubuntu-26.04` today. The label moves to each new
release.

### 2.2 The change

The user ruled that a package installed on the runner is pinned by hash where
that is possible, and by exact version where it is not (T-018). T-018 also
records the case this plan meets: "If the runner image already carries `jq`,
`gpg`, `zip` and `unzip`, the install steps can go, and nothing is left to pin."

- Both install steps are removed.
- In their place, each job checks that its tools are present, and fails with a
  named tool when one is missing:

```yaml
- name: Check runner tools
  run: |
    set -euo pipefail
    for tool in gpg zip unzip; do   # release.yml: jq unzip
      command -v "$tool" >/dev/null || { echo "❌ $tool is not on the runner image"; exit 1; }
    done
```

- `.claude/skills/vql-supply-chain/SKILL.md` holds the rule, as its rule 5,
  written in by the user's ruling of 2026-12-11. A workflow installs
  or upgrades no package on the runner as an automated update: no step takes
  whatever version the package archive holds on the day of the run. A tool a
  workflow needs comes from the hosted image, whose contents GitHub publishes
  for each image version, and the job checks for it by name. When a package
  must be installed, or moved to a newer version, the workflow names that
  version explicitly. The version meets the rules every dependency meets: the
  14-day wait and the trust policy. It is pinned by hash where a hash can be
  checked, and by exact version where it cannot (the user's ruling on T-018).

The image's own package versions are not pinned by any of this. A hosted
runner cannot be held to one image version. `ORI-D-1` asks whether the Ubuntu
release can be pinned.

The sibling repositories `hdr-rng` and `metalog-distribution` run the same two
install steps in their workflows. They are outside this plan, and the finding is
written into each repository's task list once.

## 3. T-019 — `adaptiveEstimate`

### 3.1 The refinement loop never runs

`ProportionEstimator.adaptiveEstimate` (`vql/sampling/ProportionEstimator.scala`,
line 285) draws a first sample with `estimateWithSampling`. It then grows the
sample by half while the interval's half-width is above ε:

```scala
val initialSize     = SampleSizeCalculator.calculateSampleSize(population.size, params)
val initialEstimate = estimateWithSampling(population, predicate, params, config, Some(sampler))

def refine(sampleSize: Int, est: ProportionEstimate, iter: Int): ProportionEstimate =
  if est.meetsErrorBound(params.epsilon) || sampleSize >= population.size || iter >= maxIterations
  then est
  else …
```

T-019 records that a sample whose share lies far from 1/2 stops earlier, so the
returned interval covers the true share less often than 1 − α. That premise does
not hold, because the first estimate always meets ε. The derivation:

1. `calculateSampleSize` (`SampleSizeCalculator.scala`, line 41) takes
   `n₀ = z²/(4ε²)`, the size of a sample with repeats whose share 1/2 has
   half-width ε. It returns `n = ⌈N·n₀/(n₀ + N − 1)⌉`, at most `N`.
2. The interval of a draw of `n` from `N` without repeats is the Wilson interval
   computed at `m = n(N − 1)/(N − n)` (`confidenceInterval`, line 89). Put `n`
   without the ceiling into this formula, and `m = n₀` exactly. The ceiling only
   makes `n`, and so `m`, larger. So `m ≥ n₀`.
3. The Wilson half-width is `z·√(p̂(1 − p̂)/m + z²/(4m²)) / (1 + z²/m)`. It is
   largest at `p̂ = 1/2`, where it equals `z / (2√(m + z²))`.
4. That is less than `z / (2√m)`, which is at most `z / (2√n₀) = ε`.
5. A sample that is the whole population has the interval `(p̂, p̂)`, of
   half-width 0.

So `meetsErrorBound(params.epsilon)` holds for the first estimate, whatever
its share, and `refine` returns it at once. `adaptiveEstimate` returns the same
estimate as `estimateWithSampling` with the same arguments. Its interval has
the coverage of a sample whose size was fixed in advance.

The derivation is mine. Two tests in `SamplingSpec` pin it. The first checks
step 4 for every ε and α in a grid of admitted values and every population size
from 1 to 10 000. The second checks that `adaptiveEstimate` and
`estimateWithSampling` return the same estimate.

### 3.2 What is left to decide

No code in `core/src/main` calls `adaptiveEstimate`, and neither does register.
Two tests in `SamplingSpec` call it. "adaptive estimate refines if needed"
asserts only that the sample size is above 0. The second is the equality test
of §3.1. `ORI-D-2` is ruled A: the function and both tests are removed.

## 4. T-020 — one way to write a `Double` in a text

### 4.1 The sites

The JVM writes a whole `Double` as `0.0`, and Scala.js writes it as `0`. The
JVM writes `1.0E-7`, and Scala.js writes `1e-7`. Each site below interpolates a
`Double` with its `toString`:

- `Quantifier.prettyPrint`, three cases: `s"Q[~#]^{$k/$n}[tol=$tol]"` and the
  same for `≥` and `≤` (`vql/quantifier/Quantifier.scala`, lines 210–212).
  `VagueQueryResult.summary` prints the quantifier through it.
- `ParseRefusal.ToleranceOutOfRange`: `s"Tolerance $tolerance must lie in [0, 1]"`
  (`vql/error/ParseRefusal.scala`, line 57). A consumer may show this refusal.
- The `require` messages that name a `Double`: the three tolerance checks and
  the two checks of `Quantifier.scala` lines 126–127,
  `SampleSizeCalculator.scala` lines 77 and 95, `SamplingParams.scala` lines 23
  and 26, `NormalApprox.scala` line 90, and `ProportionEstimate`'s interval
  check at `ProportionEstimator.scala` line 54.

### 4.2 The rule, and where it already holds

`ProportionEstimate.toString` already writes a decimal alike on both builds:

```scala
// vql/sampling/ProportionEstimator.scala, lines 116–118
// Decimal arithmetic, so a level of 99.9% prints as 99.9 and one of 95% as 95.
val level = ((BigDecimal(1) - BigDecimal.decimal(params.alpha)) *
  BigDecimal.decimal(ProportionEstimate.PercentScale)).bigDecimal.stripTrailingZeros.toPlainString
```

`BigDecimal.decimal(d)` reads the shortest decimal that gives `d` back. The JVM
on Java 21 and JavaScript both produce that shortest form. They differ only in
how they lay it out, and `toPlainString` writes one layout with no exponent.
`stripTrailingZeros` removes a trailing `.0`. The result is the same text on
both builds:

```scala
PlainDecimal.write(BigDecimal.decimal(0.0))    // "0"
PlainDecimal.write(BigDecimal.decimal(0.05))   // "0.05"
PlainDecimal.write(BigDecimal.decimal(1.0e-7)) // "0.0000001"
```

Each of these is a numeral the query grammar reads (`StringUtil.isNumeral`). So
a tolerance printed by `prettyPrint` is text the parser accepts in the
tolerance slot.

### 4.3 The signature — `util/PlainDecimal.scala` (new)

```scala
package util

/**
 * A decimal written with no exponent and no trailing zeros, so the text is the same on the JVM
 * and on Scala.js. It has no OCaml origin.
 */
object PlainDecimal:
  def write(x: BigDecimal): String
```

It sits in the foundation package `util`, because three layers call it:
`vql.quantifier`, `vql.error` and `vql.sampling`. The foundation imports
nothing from `vql.*` (ADR-004). The file is not in ADR-007's scope table.

Each site of §4.1 writes `${PlainDecimal.write(BigDecimal.decimal(x))}` in place
of `$x`. `ProportionEstimate.toString` calls it in place of its own
`.bigDecimal.stripTrailingZeros.toPlainString`.

Texts that change on the JVM: `prettyPrint` of a tolerance of 0 reads `tol=0`,
where it read `tol=0.0`. The summary changes with it. A tolerance written with
an exponent reads as a plain decimal. Scala.js keeps `0`, and changes `1e-7` to
`0.0000001`.

## 5. Decisions for the user

`ORI-D-2` is ruled A. `ORI-D-1` is open. Each recommendation is mine.

### ORI-D-1 — whether the workflows name an Ubuntu release

**Goal.** Every workflow runs on `ubuntu-latest`. After §2 the tools come from
the image, and their versions move when the label moves to a new Ubuntu
release. That happened when `ubuntu-latest` went from 24.04 to 26.04, and `jq`
moved from 1.7.1 to 1.8.1.

**Option A — keep `ubuntu-latest`.** The label follows GitHub's newest release.
- Example: when 28.04 becomes `ubuntu-latest`, the next release run uses its
  `gpg` and `jq` with no change in the repository. A changed tool behaviour
  shows up first in that run.
- Cost: none in maintenance. A new release reaches the signing job without a
  commit.

**Option B — name `ubuntu-26.04` in all four workflows.** The Ubuntu release
changes only by a commit.
- Example: when 26.04 is retired, GitHub's notice and failing runs force a
  commit that names the next release. That commit is reviewed, and the tool
  versions it brings are read in the image's published list first.
- Cost: Dependabot does not update runner labels. The label is kept by hand,
  and a retired label stops every workflow until it is changed.

**My recommendation: B.** The ruling on T-018 pins what can be pinned. The
release is the one thing here that can be, and the signing job then meets a new
release only through a commit. The image version within a release still moves
weekly under both options.

### ORI-D-2 — `adaptiveEstimate`: remove it, or make it adaptive

**Ruled A** by the user, 2026-12-11.

**Goal.** §3.1 shows that the function returns `estimateWithSampling`'s result
and never refines. It is public, and nothing calls it.

**Option A — remove it.** `adaptiveEstimate`, its private constant
`RefinementGrowth`, and the two tests that call it go.
- Example: a consumer calling `adaptiveEstimate(population, p, params, config,
  maxIterations)` gets a compile error and calls
  `estimateWithSampling(population, p, params, config, None)`, which returns
  the same estimate.
- Cost: a public method is removed, so a consumer that calls it must change.
  None is known.

**Option B — make it adaptive in a sound way.** A pilot sample estimates the
share. The final sample size is computed from that estimate, so a share far
from 1/2 reads fewer elements. Only the final sample's interval is reported,
at a level that leaves room for the pilot.
- What gains: fewer element reads, and so fewer dispatcher calls, for a share
  far from 1/2. On a population of 10 000 with ε 0.05 and α 0.05,
  `estimateWithSampling` reads 370 elements for any share. A share near 0.1
  needs about 139 with repeats, by the same formula with `p(1 − p)` in place of
  1/4.
- Cost: a new design in a module that ADR-003 governs. The pilot and the level
  split need their own derivation and coverage test, for a function with no
  caller.

**My recommendation: A.** No caller exists in the engine or in register. The
typed pipeline computes one sample size before it reads an element, and B's
saving would reach a consumer only through a new entry. Under A, the
implemented plan `docs/archive/plans/DONE_PLAN-order-independent-evaluation.md`
no longer names `adaptiveEstimate` among the sampling entries it converted.

## 6. Family search

- **Action (generalise, resolved above):** `PlainDecimal.write` is the rule of
  `ProportionEstimate.toString`, applied at the sites of §4.1. That site calls
  it in place of writing the rule out.
- **No action (keep):** the `Check runner tools` step. No step in either
  workflow checks for a tool.
- **No action, members removed under `ORI-D-2`:** `adaptiveEstimate` and
  `RefinementGrowth`. Their job is
  `estimateWithSampling`'s, as §3.1 shows.

## 7. Algebraic structure

- **No action (none):** `PlainDecimal.write` is a function. Its law is pinned by
  a test on both builds: `BigDecimal(write(x)) == x` for every decimal written,
  and the text holds no exponent and no trailing zero.
- **The structure behind `ORI-D-2`.** `adaptiveEstimate` is written as
  sequencing: each look reads the estimate before it and decides whether to go
  on. A look that can stop the loop on the data is what makes a fixed-level
  interval fall short. §3.1 shows that the first look always stops it, so the
  sequencing has one step. Option B is the sound form of a data-dependent
  size: two stages, with the level split between them.

## 8. ADR alignment

| Record | Verdict | Basis |
|---|---|---|
| ADR-001 | not relevant | binding and evaluation are unchanged |
| ADR-002 | not relevant | parsing is unchanged |
| ADR-003 | relevant, compliant | `estimateWithSampling` and its interval are unchanged. `ORI-D-2` removes a function that adds nothing to them |
| ADR-004 | relevant, compliant | `util.PlainDecimal` is in the foundation and imports nothing from `vql.*` |
| ADR-006 | not relevant | no new sum type |
| ADR-007 | relevant, compliant | `util/PlainDecimal.scala` is a new file outside the scope table. `util/StringUtil.scala` is not edited |
| ADR-012 | relevant, compliant | the `require` messages keep their checks and change only how a number is written |
| ADR-014 | not relevant | — |
| ADR-015 | not relevant | — |
| ADR-016 | Proposed, not validated | — |
| ADR-017 | not relevant | — |
| ADR-018 | not relevant | — |
| ADR-020 | not relevant | — |
| ADR-022 | relevant, compliant | `ToleranceOutOfRange` keeps its case and field. Its sentence writes the number by one rule |
| ADR-023 | not relevant | — |
| ADR-024 | not relevant | — |
| ADR-025 | relevant, compliant | the declared order of a sample is unchanged |
| ADR-026 | relevant, compliant | a tolerance printed by `prettyPrint` is a numeral as ADR-026 defines one |

No record is added or amended, so the routing skill is unchanged. No Layer 4
row applies: register calls neither `prettyPrint`, `summary` nor
`adaptiveEstimate`. Register may show `ToleranceOutOfRange`'s sentence, and the
sentence changes only for a tolerance written with an exponent or as a whole
number.

## 9. Verification

Tests to add or change:
- `core/src/test/scala/util/PlainDecimalSpec.scala` (new): the three examples of
  §4.2, a value with an exponent on either build, and the law of §7 over a list
  of values. It runs on both platforms.
- `core/src/test/scala/vql/quantifier/QuantifierSpec.scala`: `prettyPrint` of a
  tolerance of 0 reads `tol=0` on both platforms.
- `core/src/test/scala/vql/result/VagueQueryResultSpec.scala`: the summary of a
  quantifier with tolerance 0. That is the case on which the review met the
  difference.
- `core/src/test/scala/vql/parser/VagueQueryParserSpec.scala`:
  `ToleranceOutOfRange`'s sentence for a tolerance of 2 reads `Tolerance 2 must
  lie in [0, 1]` on both platforms.
- `core/src/test/scala/vql/sampling/SamplingSpec.scala`: the
  two tests that call `adaptiveEstimate` go. The test of §3.1 on
  `calculateSampleSize` stays, so the reason for the removal stays checked.

The workflows have no test in this repository. Their first check is the next
push to `main` (`ci-build.yml`) and the next release (`release.yml`). Each must
pass its `Check runner tools` step.

```bash
sbt test    # both platforms, the whole suite: every test passes
```

## 10. Consumer-document impact

- `CHANGELOG.md` describes the release this plan lands in, and states what a
  consumer calls in place of `adaptiveEstimate`:
  `estimateWithSampling(population, predicate, params, config, None)`.
- `README.md`, `docs/Architecture.md` and `docs/VagueQuantifiers.md` name
  neither `adaptiveEstimate`, `prettyPrint` nor the workflows' tools.
- Scaladoc: the comment on `RefinementGrowth` goes with it. The scaladoc of `ProportionEstimator` names no
  estimator and stays. The example in `VagueQueryResult.summary`'s scaladoc
  stays true.
- `docs/RELEASE.md` names no installed package.
- `docs/TODOS.md`: T-018, T-019 and T-020 are marked closed (superseded) by this
  plan.

## Sync with `docs/PLAN-set-valued-argument-term.md`

That plan decides whether one argument of a query may name several elements of
a sort, and its §3 item 6 prints such an argument back to text. Each element is
written as a single argument is today. A decimal element is therefore written
through the one function §4 introduces, and that plan cites the function by
the name §4 gives it. No other part of this plan meets that one.

## File inventory

- `docs/PLAN-open-review-items.md`
- `.github/workflows/ci-build.yml`
- `.github/workflows/release.yml`
- `.github/workflows/pr-build.yml` (`ORI-D-1` B)
- `.github/workflows/scala-steward.yml` (`ORI-D-1` B)
- `.claude/skills/vql-supply-chain/SKILL.md`
- `core/src/main/scala/util/PlainDecimal.scala` (new)
- `core/src/main/scala/vql/quantifier/Quantifier.scala`
- `core/src/main/scala/vql/error/ParseRefusal.scala`
- `core/src/main/scala/vql/sampling/ProportionEstimator.scala`
- `core/src/main/scala/vql/sampling/SampleSizeCalculator.scala`
- `core/src/main/scala/vql/sampling/SamplingParams.scala`
- `core/src/main/scala/vql/sampling/NormalApprox.scala`
- `core/src/test/scala/util/PlainDecimalSpec.scala` (new)
- `core/src/test/scala/vql/quantifier/QuantifierSpec.scala`
- `core/src/test/scala/vql/result/VagueQueryResultSpec.scala`
- `core/src/test/scala/vql/parser/VagueQueryParserSpec.scala`
- `core/src/test/scala/vql/sampling/SamplingSpec.scala`
- `docs/TODOS.md`
- `CHANGELOG.md`
