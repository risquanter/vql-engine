# File inventory — PLAN-open-review-items.md

The approval hook reads this file to decide whether a gated edit is
permitted. A gated edit is allowed only when the edited file appears on a
bullet line below, written as a full repo-relative path. Text that is not a
bullet line authorizes nothing.

Only the user writes this file, through `.claude/bin/approve-inventory`.

- core/src/test/scala/vql/sampling/NormalApproxSpec.scala
- core/src/test/scala/vql/sampling/SamplingSpec.scala
- core/src/main/scala/vql/sampling/ProportionEstimator.scala
- .github/workflows/ci-build.yml
- .github/workflows/release.yml
- .github/workflows/pr-build.yml
- .github/workflows/scala-steward.yml
- core/src/main/scala/util/PlainDecimal.scala
- core/src/main/scala/vql/quantifier/Quantifier.scala
- core/src/main/scala/vql/error/ParseRefusal.scala
- core/src/main/scala/vql/sampling/SampleSizeCalculator.scala
- core/src/main/scala/vql/sampling/SamplingParams.scala
- core/src/main/scala/vql/sampling/NormalApprox.scala
