# File inventory — PLAN-typed-variable-names.md

The approval hook reads this file to decide whether a gated edit is
permitted. A gated edit is allowed only when the edited file appears on a
bullet line below, written as a full repo-relative path. Text that is not a
bullet line authorizes nothing.

Only the user writes this file, through `.claude/bin/approve-inventory`.

- core/src/main/scala/vql/logic/ParsedQuery.scala
- core/src/main/scala/vql/parser/VagueQueryParser.scala
- core/src/main/scala/vql/typed/BoundQuery.scala
- core/src/main/scala/vql/typed/QueryBinder.scala
- core/src/main/scala/vql/typed/TypedSemantics.scala
- core/src/main/scala/vql/error/QueryError.scala
- core/src/main/scala/vql/semantics/VagueSemantics.scala
- core/src/main/scala/examples/VagueDemo.scala
- core/src/test/scala/vql/logic/ParsedQuerySpec.scala
- core/src/test/scala/vql/parser/VagueQueryParserSpec.scala
- core/src/test/scala/vql/semantics/SatisfyingSetSpec.scala
- core/src/test/scala/vql/semantics/VagueSemanticsTypedSpec.scala
- core/src/test/scala/vql/typed/CompoundRangeSpec.scala
- core/src/test/scala/vql/typed/KleeneEvaluationSpec.scala
- core/src/test/scala/vql/typed/MapDispatcherSpec.scala
- core/src/test/scala/vql/typed/QueryBinderSpec.scala
- core/src/main/scala/vql/typed/Extract.scala
