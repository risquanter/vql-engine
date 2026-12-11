# File inventory — PLAN-open-review-items.md

The approval hook reads this file to decide whether a gated edit is
permitted. A gated edit is allowed only when the edited file appears on a
bullet line below, written as a full repo-relative path. Text that is not a
bullet line authorizes nothing.

Only the user writes this file, through `.claude/bin/approve-inventory`.

- core/src/test/scala/vql/sampling/NormalApproxSpec.scala
- core/src/test/scala/vql/sampling/SamplingSpec.scala
