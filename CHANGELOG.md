# Changelog: 0.24.0 to 0.25.0

This file describes one release: what changed from the version before it, and
what a consumer does to upgrade. Each release replaces its content. A consumer
upgrading from an earlier version reads the file as it stood at each release
in between, from git: `git show v0.24.0:CHANGELOG.md` prints it at 0.24.0, and
`git log -p -- CHANGELOG.md` shows every version. Up to 0.24.0 the file held
every release in one document.

This project follows early-semver (pre-1.0): breaking changes bump the minor
version.

## Upgrading from 0.24.0

- **A call that left an argument out passes it.** The compiler names each
  call. What to write for the former defaults:
  - `Map.empty` for an empty `constants`, `functions`, `predicates` or
    `literalValidators` of `TypeCatalog.apply` and `TypeCatalog.unsafe`, and
    for an empty `functions` of `MapDispatcher`;
  - `Nil` for the `answerVars` of a query with no answer variable, in
    `ParsedQuery`, `ParsedQuery.mk` and `BoundQuery`;
  - `Quantifier.DefaultTolerance` for the tolerance of a quantifier whose text
    states none, in `mkAbout`, `mkAtLeast` and `mkAtMost`;
  - `SamplingParams.default` for the former sampling settings of 10% margin and
    95% confidence, and `HDRConfig.default` for four zero seeds;
    `HDRConfig.default.copy(seed3 = 42)` sets one seed;
  - `HDRSampler(config)` where `Sampler(config)` was called;
  - `FOLPrinter.print(fm)` or `FOLPrinter.print(tm)` for a printer call
    without a precedence.
- The register's calls of `TypeCatalog.unsafe` in `FolSymbols.scala` and
  `RiskTreeKnowledgeBase.scala`, and of `MapDispatcher` in
  `RiskTreeKnowledgeBase.scala`, already pass every argument. Its ADR-028 §2
  shows a catalog built with every argument.

## Changed (breaking)

- **No parameter and no case class field of the library has a default
  value.** The defaults removed: `prec` of `FOLPrinter.printTerm` and
  `printFormula`; `rightAssoc` of `PrinterUtil.printBinaryInfix`; `range` of
  `FOLSemantics.integerModel`; `tol` of `Quantifier.mkAbout`, `mkAtLeast` and
  `mkAtMost`; `answerVars` of `ParsedQuery` and `BoundQuery`, and `y` of the
  `ParsedQuery.mk` that takes a `FOL`; `functions` of `MapDispatcher`; the four
  maps of `TypeCatalog.apply` and `unsafe`; both fields of `SamplingParams`
  and the four of `HDRConfig`; `params` and `config` of
  `ProportionEstimator.estimateWithSampling` and `batchEstimate`, and `alpha`
  of `significantDifference`; `config` of `HDRSampler.apply`, and `seed3` and
  `seed4` of `HDRSampler.forEntityVar`; `params` and `config` of
  `Sampler.autoSample`. No result changes.

## Changed

- **A `Double` in a printed text reads the same on the JVM and on Scala.js.**
  It is written with no exponent and no trailing zeros, through the new
  `util.PlainDecimal.write`. This covers `Quantifier.prettyPrint`, and with it
  `VagueQueryResult.summary`, the sentence of `ParseRefusal.ToleranceOutOfRange`,
  and the `require` messages that name a `Double`. On the JVM a tolerance of 0
  now prints `tol=0`, where it printed `tol=0.0`, and the refusal of a
  tolerance of 2 reads `Tolerance 2 must lie in [0, 1]`. On both platforms a
  value once written with an exponent, such as `1.0E-7` or `1e-7`, reads
  `0.0000001`. A consumer that matches these texts exactly checks its
  expected strings.

## Removed (breaking)

- `HDRConfig.forTesting`. It held the value `HDRConfig.default` holds.
- `Sampler.apply`. It called `HDRSampler.apply` and did nothing else.
- `ProportionEstimator.adaptiveEstimate`. Its first sample always met the
  margin ε, so it never refined and returned the estimate of
  `estimateWithSampling`. A caller writes
  `estimateWithSampling(population, predicate, params, config, None)`, which
  returns the same estimate.
