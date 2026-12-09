# File inventory — PLAN-printer-round-trip.md

The approval hook reads this file to decide whether a gated edit is
permitted. A gated edit is allowed only when the edited file appears on a
bullet line below, written as a full repo-relative path. Text that is not a
bullet line authorizes nothing.

Only the user writes this file, through `.claude/bin/approve-inventory`.

- core/src/main/scala/util/StringUtil.scala
- core/src/main/scala/lexer/Lexer.scala
- core/src/main/scala/lexer/TokenKind.scala
- core/src/main/scala/logic/Term.scala
- core/src/main/scala/logic/FOLUtil.scala
- core/src/main/scala/parser/TermParser.scala
- core/src/main/scala/parser/FOLParser.scala
- core/src/main/scala/printer/FOLPrinter.scala
- core/src/main/scala/semantics/FOLSemantics.scala
- core/src/main/scala/vql/parser/VagueQueryParser.scala
- core/src/main/scala/vql/logic/ParsedQuery.scala
- core/src/main/scala/vql/error/TypeCheckError.scala
- core/src/main/scala/vql/typed/TypeCatalog.scala
- core/src/main/scala/vql/typed/LiteralParser.scala
- core/src/main/scala/vql/typed/QueryBinder.scala
- core/src/main/scala/vql/fragment/FragmentCheck.scala
- core/src/main/scala/examples/FOLDemo.scala
- core/src/test/scala/lexer/LexerSpec.scala
- core/src/test/scala/logic/TermSpec.scala
- core/src/test/scala/parser/TermParserSpec.scala
- core/src/test/scala/parser/FOLAtomParserSpec.scala
- core/src/test/scala/parser/FOLParserSpec.scala
- core/src/test/scala/printer/FOLPrinterSpec.scala
- core/src/test/scala/semantics/FOLSemanticsSpec.scala
- core/src/test/scala/vql/fragment/FragmentCheckSpec.scala
- core/src/test/scala/vql/logic/ParsedQuerySpec.scala
- core/src/test/scala/vql/parser/VagueQueryParserSpec.scala
- core/src/test/scala/vql/semantics/VagueSemanticsTypedSpec.scala
- core/src/test/scala/vql/typed/LiteralParserSpec.scala
- core/src/test/scala/vql/typed/MapDispatcherSpec.scala
- core/src/test/scala/vql/typed/QueryBinderSpec.scala
- core/src/test/scala/vql/typed/TypeCatalogSpec.scala
- core/src/main/scala/vql/quantifier/Quantifier.scala
- core/src/main/scala/lexer/TokenText.scala
- core/src/main/scala/vql/typed/TypedSemantics.scala
- core/src/main/scala/vql/error/TypeCatalogError.scala
- core/src/main/scala/vql/typed/BoundQuery.scala
- core/src/main/scala/parser/Combinators.scala
- core/src/main/scala/parser/SyntaxFailure.scala
- core/src/main/scala/parser/FormulaParser.scala
- core/src/main/scala/parser/FOLAtomParser.scala
- core/src/main/scala/printer/PrinterUtil.scala
- core/src/main/scala/vql/quantifier/VagueQuantifier.scala
- core/src/main/scala/vql/sampling/SampleSizeCalculator.scala
- core/src/main/scala/vql/typed/RuntimeModel.scala
- core/src/main/scala/parser/ParseError.scala
- core/src/main/scala/vql/error/ParseRefusal.scala
- .github/workflows/ci-build.yml
- .github/workflows/pr-build.yml
- .github/workflows/scala-steward.yml
- core/src/main/scala/lexer/LexFailure.scala
- core/src/main/scala/vql/sampling/SamplingParams.scala
- core/src/main/scala/vql/sampling/ProportionEstimator.scala
- core/src/main/scala/vql/sampling/NormalApprox.scala
- core/src/main/scala/vql/result/VagueQueryResult.scala
- core/src/main/scala/vql/semantics/VagueSemantics.scala
- core/src/main/scala/examples/VagueDemo.scala
- core/src/main/scala/vql/sampling/Sampler.scala
- core/src/main/scala/vql/sampling/HDRSampler.scala
- core/src/main/scala/vql/result/EvaluationOutput.scala
- core/src/main/scala/parser/NestingBound.scala
- core/src/main/scala/vql/error/QueryError.scala
