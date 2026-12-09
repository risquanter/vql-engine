# File inventory — PLAN-no-default-parameters.md

The approval hook reads this file to decide whether a gated edit is
permitted. A gated edit is allowed only when the edited file appears on a
bullet line below, written as a full repo-relative path. Text that is not a
bullet line authorizes nothing.

Only the user writes this file, through `.claude/bin/approve-inventory`.

- core/src/main/scala/printer/FOLPrinter.scala
- core/src/main/scala/printer/PrinterUtil.scala
- core/src/main/scala/semantics/FOLSemantics.scala
- core/src/main/scala/vql/sampling/SamplingParams.scala
- core/src/main/scala/vql/sampling/HDRSampler.scala
- core/src/main/scala/vql/sampling/Sampler.scala
- core/src/main/scala/vql/sampling/ProportionEstimator.scala
- core/src/main/scala/vql/quantifier/Quantifier.scala
- core/src/main/scala/vql/typed/BoundQuery.scala
- core/src/main/scala/vql/typed/QueryBinder.scala
- core/src/main/scala/vql/typed/MapDispatcher.scala
- core/src/main/scala/vql/typed/TypeCatalog.scala
- core/src/main/scala/vql/logic/ParsedQuery.scala
- core/src/main/scala/examples/VagueDemo.scala
- core/src/main/scala/examples/FOLDemo.scala
