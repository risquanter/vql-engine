# Changelog

This project follows early-semver (pre-1.0): breaking changes bump the minor
version.

## 0.25.0

### Upgrading from 0.24.0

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

### Changed (breaking)

- **No parameter and no case class field of the library has a default
  value.** The defaults removed: `prec` of `FOLPrinter.printTerm` and
  `printFormula`; `rightAssoc` of `PrinterUtil.printBinaryInfix`; `range` of
  `FOLSemantics.integerModel`; `tol` of `Quantifier.mkAbout`, `mkAtLeast` and
  `mkAtMost`; `answerVars` of `ParsedQuery` and `BoundQuery`, and `y` of the
  `ParsedQuery.mk` that takes a `FOL`; `functions` of `MapDispatcher`; the four
  maps of `TypeCatalog.apply` and `unsafe`; both fields of `SamplingParams`
  and the four of `HDRConfig`; `params` and `config` of
  `ProportionEstimator.estimateWithSampling`, `adaptiveEstimate` and
  `batchEstimate`, `maxIterations` of `adaptiveEstimate` and `alpha` of
  `significantDifference`; `config` of `HDRSampler.apply`, and `seed3` and
  `seed4` of `HDRSampler.forEntityVar`; `params` and `config` of
  `Sampler.autoSample`. No result changes.

### Removed (breaking)

- `HDRConfig.forTesting`. It held the value `HDRConfig.default` holds.
- `Sampler.apply`. It called `HDRSampler.apply` and did nothing else.

## 0.24.0

### Upgrading from 0.23.0

- **Scala 3.10 or later compiles against this release.** The library is built
  with Scala 3.10.1, and its TASTy files have format 28.10, which a Scala 3.8
  compiler cannot read. The Scala.js artifact is built with Scala.js 1.23.0 and
  carries IR version 1.22, which a Scala.js linker of 1.22 or later reads.
- **A call that left `evaluateTyped`'s arguments out passes them:**
  `answerTuple = Map.empty, mode = EvaluationMode.Exact, hdrConfig = HDRConfig.default`.
  `EvaluationMode.Exact`, in `vql.sampling`, replaces
  `samplingParams = SamplingParams.exact`.
- **A result built by hand, as in a test, is built from counts:**
  `VagueQueryResult.fromEstimate(Quantifier.mkAtLeast(1, 2, 0.0), ProportionEstimator.estimateFromCount(successes, sampleSize, populationSize, EvaluationMode.Exact))`.
  The constructors and `copy` of both types are private. `AtLeast(0.5)` of the
  removed `VagueQuantifier` is `Quantifier.mkAtLeast(1, 2, 0.0)`.
- **A variable's name is built with `lexer.VariableText.of` and read with
  `.value`**, as in `BoundVar(VariableText.of("x"), sort)`.
- **An exhaustive match** over `Term`, `LexFailure`, `NestingFailure`,
  `ValidationProblem` or `TypeCheckError` meets a new case. A match on
  `TrailingTokens`, `ParseError.Trailing`, `QuantifiedVariableNotInRange`,
  `RangeVariablesNotAnswered` or `UnparseableConstant` changes its number of
  arguments. The compiler names each site.
- **Query text stored under 0.23.0 meets this release's rules when it is bound
  again.** Text that bound before is refused when it writes a number between
  quotes at a sort that takes numbers, or a bare number at a sort that takes
  text, holds a token longer than 64 characters, more than 42 commas or more
  than 4 answer variables, or has a free scope variable that is neither the
  quantified variable nor an answer variable.

### Changed (breaking)

- **A variable's name is a `lexer.VariableText` above the parsed tree.** These
  signatures take or hold one where they held a `String`:
  `ParsedQuery.variable`, `ParsedQuery.answerVars`, both `ParsedQuery.mk`
  functions, `ParsedQuery.rangeVars` and `scopeVars`, `BoundVar.name`,
  `QueryBinder.bindSatisfyingFormula`'s `variable`,
  `VagueSemantics.satisfyingSet`'s `variable`, the `answerTuple` keys of
  `VagueSemantics.evaluateTyped` and `TypedSemantics.evaluate`, and
  `QueryError.UnboundVariableError.boundVariables`. A caller builds a name with
  `VariableText.of("x")`. The parsed tree, `Term.Var`, `Formula.Forall` and
  `Formula.Exists`, keeps `String`.
- `ParsedQuery`, `BoundVar` and `QueryBinder.bindSatisfyingFormula` no longer
  throw `IllegalArgumentException` for a name no query text can produce.
  `VariableText.of` throws it where the caller builds the name.
- An answer-tuple key that no query text can produce now throws in
  `VariableText.of`. Before, such a key was accepted and never matched.
- `ParsedQuery.toString` and `BoundVar.toString` print a name as `Word(x)`
  where they printed `x`.
- Six refusals list their names in alphabetical order, where they followed a
  set's or a map's iteration order: `UnboundVariableError`'s `bound_variables`
  context entry, the message of `ValidationProblem.RangeVariablesNotAnswered`,
  the `UnexpectedFreeVar` errors of `QueryBinder.bindSatisfyingFormula`,
  `DomainNotFoundError`'s `available` context entry and `formatted` text, the
  errors of `TypeCatalog.apply`, and the errors of
  `RuntimeModel.validateAgainst`, the last two sorted by name within each kind.
- **A number and a quoted literal are different values.** `42` is the number
  42 and `"42"` is the text "42". `logic.Term` gains `Numeral(text)`, and
  `Term.Const` holds quoted text only. A bare `nil` is `Fn("nil", [])`. A
  consumer's exhaustive match over `Term` meets `Numeral`. See ADR-026.
- **A bare `nil` binds as an application of a function named `nil`.** It is
  refused with `TypeCheckError.UnknownFunction` unless the catalog declares
  such a function. It bound as a constant or a literal named "nil".
- **`TypeCatalog.literalValidators` is `Map[TypeId, LiteralValidator]`.**
  `LiteralValidator(kind: LiteralKind, parse: String => Option[Any])` declares
  whether its sort takes numerals or text. `LiteralParser` gains `kind`, and
  `LiteralParser.asValidator` returns a `LiteralValidator`; the library's
  `Long` and `Double` parsers read numerals.
- **A literal of the other kind no longer binds.** It is refused with the new
  `TypeCheckError.LiteralKindMismatch(sort, expected, sourceText)`, and the
  validator is not called. `"5000000"` at a numeral sort, and `42` at a text
  sort, each give it. A consumer's exhaustive match over `TypeCheckError` meets
  it.
- A numeral never resolves a named constant from `TypeCatalog.constants`.
- **A named constant's name is a `lexer.LiteralText`.** `TypeCatalog.constants`
  is `Map[LiteralText, TypeId]`, `DeclarationSite.Constant` holds a
  `LiteralText`, and so does `BoundTerm.ConstRef.name`. The runtime model still
  receives the name as a `String`.
- **`BoundTerm.LiteralRef.sourceText` is a `lexer.LiteralText`**, as the
  literal's text is in every `TypeCheckError` that carries it.
- **`Combinators.parseGinfix` takes two type parameters**, `[A, B]`: the
  operand and the result, as `formulas.ml`'s `parse_ginfix` does.
  `parseLeftInfix`, `parseRightInfix` and `parseList` are unchanged.
- **`TypeCheckError.UnparseableConstant` is `(sort, sourceText)`.** Its `name`
  field always held the same text as `sourceText` and is removed. A consumer's
  match on the case drops one argument.
- Under `FOLParser.parse`, a quantified variable named by digits followed by a
  body that begins with digits, such as `forall 1. 2 = y`, now lexes `1. 2` as
  the one numeral `1.2` and is refused. `VagueQueryParser.parse` already read it
  so.
- **A trailing-tokens refusal has a fixed size.**
  `ParseRefusal.TrailingTokens` is `(first, rest, omitted)` and
  `ParseError.Trailing` is `(first, rest, omitted, position)`. `rest` holds at
  most `ParseError.TrailingKept` tokens, which is 7, and `omitted` counts the
  tokens cut. The message ends with ` and <omitted> more` when tokens were cut.
  A consumer's match on either case gains one argument. With the token limit
  below, the refusal holds at most eight tokens of at most 129 characters each.
- **A text holds at most 42 commas.** `NestingBound.check` counts every comma
  and refuses a text past `NestingBound.MaxCommas` with the new
  `NestingFailure.TooManyCommas(limit)`, before parsing. An argument list then
  holds at most 43 arguments. In a vague query the comma between range and
  scope and the commas between answer variables count. A consumer's
  exhaustive match over `NestingFailure` meets the new case.
- **A query holds at most 4 answer variables.** `ParsedQuery.mk` refuses more
  than `ParsedQuery.MaxAnswerVariables` with the new
  `ValidationProblem.TooManyAnswerVariables(limit)`. A consumer's exhaustive
  match over `ValidationProblem` meets the new case.
- **A free scope variable is the quantified variable or an answer variable.**
  `ParsedQuery.mk` refuses a scope with any other free variable with the new
  `ValidationProblem.ScopeVariablesNotAnswered(scopeVariables, omitted,
  answerVariables)`, which lists at most 8 of the offending names.
  `Q[>=]^{1/2} x (leaf(x), has_loss(z))` was accepted and failed at
  evaluation with `UnboundVariableError`. A variable the caller passed only
  in the answer tuple is now named as an answer variable. A consumer's
  exhaustive match over `ValidationProblem` meets the new case.
- **A validation refusal lists at most 8 names.**
  `ValidationProblem.QuantifiedVariableNotInRange` is
  `(variable, rangeVariables, omitted)` and `RangeVariablesNotAnswered` is
  `(rangeVariables, omitted, answerVariables)`. `rangeVariables` is a `List`
  in name order of at most `ValidationProblem.NamesKept` names, and `omitted`
  counts the names cut. The message of `RangeVariablesNotAnswered` ends its
  list with ` and <omitted> more` when names were cut.
  `ValidationProblem.keepNames`, `ParseError.keepFirst` and
  `ParseError.andMore` are the functions that cut and word it.
- **A word or a quoted literal holds at most 64 characters.**
  `TokenText.MaxLength` is 64, and `TokenText.MaxDecimalLength` is 129 for a
  decimal joined from two words. Both parsers refuse a longer token with the
  new `LexFailure.TokenTooLong(limit)`, at the offset of the token's first
  character. `WordText`, `DecimalText`, `LiteralText`, `VariableText.of` and
  `SymbolText.of` throw `IllegalArgumentException` for a longer text.
  `Term.mkConst` refuses more than 64 characters, and `Term.mkNumeral` refuses
  more than a word's or a decimal's length. A consumer's exhaustive match over
  `LexFailure` meets the new case.
- **Exact evaluation is stated, and `SamplingParams.exact` is removed.**
  `EvaluationMode` is `Exact` or `Sampled(params)`. Under `Exact` every range
  element is evaluated whatever the size of the range. `SamplingParams.exact`
  left elements unevaluated above 1 287 914 of them.
- **`VagueSemantics.evaluateTyped` and `TypedSemantics.evaluate` take
  `answerTuple`, `mode` and `hdrConfig`, and none has a default.** A caller
  with no answer variable passes `Map.empty`. `mode` replaces
  `samplingParams`.
- **A sampled query evaluates at most one element more.** The sample size is
  `⌈n₀ × N / (n₀ + N − 1)⌉`. It was `⌈n₀ × N / (n₀ + N)⌉`.
- **The interval of a sampled result carries the finite population
  correction**, so it is narrower when the sample is a large part of the
  range. `SampleSizeCalculator.confidenceInterval` gains a form that takes the
  population size. An exact result over a range that holds an element has the
  interval `(p, p)` and the margin 0, and an empty range has `(0, 1)`.
- **`ProportionEstimate.params` is `mode: EvaluationMode`.**
  `ProportionEstimate.empty` takes the mode and has no default.
  `ProportionEstimator.estimateFromCount` is
  `(successes, sampleSize, populationSize, mode)`. `ProportionEstimate.toString`
  prints the confidence level of its mode, and none for an exact estimate.
- **`ProportionEstimate` is built only by `ProportionEstimator.estimateFromCount`
  and `ProportionEstimate.empty`.** Its constructor and `copy` are private to
  `vql.sampling`. It stores `sampleSize`, `successes`, `populationSize`,
  `confidenceInterval` and `mode`, and no share and no margin. `proportion` is
  `successes / sampleSize`, and 0 with no elements. `marginOfError` is half the
  interval's width. The interval is always the one the three counts and the
  mode give. A sample larger than its population is refused, and so is an
  exact estimate that leaves elements out.
- **`ProportionEstimator.estimate` takes the population size**, as
  `(sample, predicate, populationSize, params)`. Its interval, and the
  interval of `estimateWithSampling`, `adaptiveEstimate` and `batchEstimate`,
  is the Wilson interval of a draw without repeats. These four returned the
  interval of a draw with repeats, which is wider than the margin the sample
  size was computed for: 25 of 50 out of 100 gave `(0.366, 0.634)` and now
  gives `(0.403, 0.597)`.
- **`VagueQueryResult` is built only by `fromEstimate(quantifier, estimate)`.**
  Its constructor is private, and it stores `satisfied`, `quantifier` and
  `estimate`. `domainSize` is the estimate's `populationSize`. `proportion`,
  `confidenceInterval`, `sampleSize` and `satisfyingCount` read the estimate
  and return what they returned. A result can no longer state a verdict, a
  share or a range size its estimate contradicts.
- **`VagueQueryResult.quantifier` is a `Quantifier`**, and
  `VagueQueryResult.fromEstimate` takes one. `summary` prints it in the paper's
  notation, such as `Q[≥]^{7/10}[tol=0.0]`.
- **`VagueQueryResult.isSignificant` is true for a result whose interval is one
  point.** Every exact result over a range that holds an element has such an
  interval.
- **A result lists its elements in the domain's order.**
  `EvaluationOutput.rangeElements` and `satisfyingElements`, the result of both
  `satisfyingSet` functions, and the result of `Sampler.sample`,
  `sampleWithPredicate` and `Sampler.autoSample` are each a `Vector` where they
  were a `Set`. Each holds every element once, so `.toSet` gives the former
  value. `ProportionEstimator.estimate` takes its sample as an `IndexedSeq`.
  The scope is evaluated in that order, so a dispatcher receives its calls in
  the domain's order.
- **`Extract[Double]` accepts an `Int`, a `Short`, a `Byte` and a `Float`
  carrier** as well as a `Long` and a `Double`. On the JVM it refused them, and
  on Scala.js it accepted them.
- `HDRSampler`, `Sampler.apply`, `Sampler.autoSample`, and
  `estimateWithSampling`, `adaptiveEstimate` and `batchEstimate` of
  `ProportionEstimator` no longer require a `ClassTag`.
- **`LiteralParser[Double]` refuses a numeral beyond the range of `Double`.**
  Such a numeral read as an infinity. It now gives
  `TypeCheckError.UnparseableConstant`.

### Removed (breaking)

- `TermParser.parseFromString` and `FOLAtomParser.parseFromString`. A string is
  parsed through `FOLParser.parse`, and a token list through `TermParser.parse`
  or `FOLAtomParser.parse`.
- `parser.Expr` and `parser.SimpleExprParser`, the arithmetic-expression example
  of `intro.ml`.
- `Combinators.isEmpty`, `Combinators.headOption` and `Combinators.tokensLabel`.
  The first two repeat `List`'s own methods. A caller replaces
  `tokensLabel(ts)` with `ts.map(Combinators.tokenLabel).mkString(" ")`.
- `FOLSemantics.satisfiable`, `valid`, `isLogicallyValid` and `entails`. Each
  gave a wrong answer: `satisfiable` answered `true` for every formula with no
  free variables, and the other three answered from a caught exception on a
  formula with free variables. `FOLSemantics.holds` decides a formula in a
  model and stays.
- `SampleSizeCalculator.power`. Its formula was a simplification that
  understated the power for small samples, and nothing called it.
- `vql.quantifier.VagueQuantifier`, with `Approximately`, `AtLeast`, `AtMost`,
  the named values such as `most` and `few`, and the three percentage
  factories. A quantifier is a `Quantifier`, built with `Quantifier.mkAbout`,
  `mkAtLeast` or `mkAtMost` from the ratio `k/n`.

### Added

- The names the changes above introduce: `vql.sampling.EvaluationMode`;
  `vql.typed.LiteralValidator` and `LiteralParser.kind`; `vql.error.LiteralKind`
  and `TypeCheckError.LiteralKindMismatch`; `lexer.LexFailure.TokenTooLong`,
  `lexer.TokenText.MaxLength` and `lexer.TokenText.MaxDecimalLength`;
  `parser.ParseError.TrailingKept`, `ParseError.keepTrailing` and
  `ParseError.trailingLabels`; `vql.sampling.SampleSizeCalculator.sampleSize(populationSize, mode)`
  and `SampleSizeCalculator.confidenceInterval(proportion, sampleSize, populationSize, params)`;
  `vql.sampling.NormalApprox.twoTailedCritical`.
- `Lexer.lexWithDecimals`. `FOLParser.parse` lexes through it, so a bare
  decimal such as `0.05` parses under `FOLParser` as under `VagueQueryParser`.
- `Term.mkNumeral`, `StringUtil.isNumeral`.
- `Quantifier.DefaultTolerance`, the tolerance of a quantifier whose text
  states none.
- `SymbolText.predicateOperators` and `SymbolText.functionOperators` are
  public. `FOLPrinter` prints an infix application for exactly these.
- `NestingFailure.TooManyCommas` and `NestingBound.MaxCommas`;
  `ValidationProblem.TooManyAnswerVariables` and
  `ParsedQuery.MaxAnswerVariables`; `ValidationProblem.ScopeVariablesNotAnswered`;
  `ParseError.keepFirst` and
  `ParseError.andMore`; `ValidationProblem.NamesKept` and
  `ValidationProblem.keepNames`.
- `NormalApprox.hasCriticalValue`. `twoTailedCritical` requires it, so
  `ProportionEstimator.significantDifference` refuses an alpha with no
  critical value in the words `SamplingParams` uses. It refuses it on entry,
  so also for an empty estimate, and for two estimates whose shares are both
  0 or both 1.
- `Quantifier.acceptsCount(q, successes, total)`, the paper's Definition 2 on
  two counts in exact arithmetic. `Quantifier.accepts` stays for a caller that
  holds a share alone.

### Fixed

- `FOLPrinter.print` writes text that `FOLParser.parse` reads back as the same
  formula. A constant prints between quotes, a function with no arguments
  prints `f()`, subtraction and division print with the parser's precedence,
  and `~` is separated by a space from an operand that begins with a symbol.
  A quantifier whose last variable is named by digits brackets a body that
  begins with a digit, so `forall 1. (0.5 = x)` no longer reads back as
  `forall 1.0. 5 = x`.
- When a dispatcher refuses the scope for more than one sampled element,
  `TypedSemantics.evaluate` reports the refusal of the first element in the
  domain's order. It followed a set's iteration order.
- A verdict is judged against the threshold the query states. The threshold
  was rounded to three decimals first, so "at most 1/3" with tolerance 0 was
  not satisfied by a share of exactly 1/3.
- `ProportionEstimator.significantDifference` uses the critical value of the
  level it is given. It used the value of 0.05 for every level other than
  0.01. `NormalApprox.twoTailedCritical` computes the value.
- `SampleSizeCalculator.calculateSampleSize` returns the population size for an
  epsilon whose square underflows to 0. It returned 1.
- `SamplingParams` refuses an alpha so small that `1 − α/2` rounds to 1. Such a
  value constructed, and evaluation then threw.
- `SampleSizeCalculator.confidenceInterval` gives a sample of one its Wilson
  interval. It returned `(p, p)`, so one element read from a larger range was
  reported as certain. A sample that is the whole population still has `(p, p)`.
- The Wilson interval of a share of 1 ends at exactly 1, and of a share of 0
  starts at exactly 0.
- `VagueQueryResult.summary` prints 29 of 100 as `29%`. It printed `28%`.
  `ProportionEstimate.toString` prints a 99.9% level as `99.9% CI`. It printed
  `100% CI`.
- `DecimalText`, and with it `Term.mkNumeral`, refuses a decimal with more than
  64 digits on either side of the dot. Only the total of 129 characters was
  tested, so a numeral was accepted that no query text can produce.
- `VagueQueryParser.parse` refuses an answer list that ends in a comma, as in
  `(y,)`. It read the list as `(y)`.
- A verdict is judged on the two counts, in exact arithmetic. The share was
  compared as a `Double`, so "at least 4/5" with tolerance 0.1 was not
  satisfied by 7 of 10, and an exact result at the edge of its range could
  read as not significant. `VagueQueryResult.fromEstimate` calls
  `Quantifier.acceptsCount`.
- `VagueQueryResult.fromEstimate` returns not satisfied for an estimate of no
  elements. It returned satisfied for an "at most" quantifier and for
  "about 0". `evaluateTyped` already returned not satisfied for an empty range.

## 0.23.0

### Changed (breaking)

- **`Fragment.Targeting` takes a second parameter, `forbiddenPredicates:
  Set[SymbolName]`.** An atom whose predicate name equals a forbidden name,
  after both are lower-cased, is refused. `Targeting(admitted)` becomes
  `Targeting(admitted, Set.empty)`. See ADR-018.
- **`FragmentViolation` has a new case, `PredicateNotAllowed(predicate:
  SymbolText)`.** It holds the predicate's name as the formula wrote it. A
  consumer's exhaustive match over `FragmentViolation` meets it.

### Added

- `FragmentCheck.violations(formula, fragment)`: every violation, in pre-order,
  left-to-right traversal, one per occurrence. It walks below a quantifier and
  into a refused application's arguments.
- `FragmentCheck.literalArguments(formula, function)`: the literal argument of
  every application of `function` whose only argument is a literal, as
  `LiteralText`, left to right with repeats kept.

### Changed

- `FragmentCheck.check` returns the first element of `violations`, so it reports
  a forbidden predicate.

## 0.22.0

### Changed (breaking)

- **`TypeCatalogError` and `DeclarationSite` are declared in `vql.error`.** A
  consumer that names either one imports it from there. See ADR-023.

### Added

- `TypeCatalogError.message`.

### Changed

- `TypeCatalog.unsafe` reports each refused declaration as a sentence.

## 0.21.0

### Changed (breaking)

- **`RuntimeModel.domains` holds an `OrderedDomain` per sort.** A domain is
  built with `OrderedDomain.of(carriers)(using Ordering[A])`, which sorts the
  carriers once. An ordering that ranks two distinct carriers equal is refused
  with `IllegalArgumentException`. See ADR-025.
- **Every sampling entry takes its population as `IndexedSeq[A]`:**
  `Sampler.sample`, `sampleWithPredicate`, `Sampler.autoSample`,
  `ProportionEstimator.estimateWithSampling`, `adaptiveEstimate` and
  `batchEstimate`. The population's order fixes which elements are sampled.
- **`ProportionEstimator.estimateWithSampling`'s `sampler` has no default.** A
  caller with no sampler passes `None`.
- **A dispatcher refusal fails a formula only when it could change the
  result.** Evaluation treats a refused predicate or function as an unknown
  truth value under Kleene's strong three-valued logic. A query that failed
  on a refusal no other operand could outweigh still fails. A query whose
  result the refusal cannot change now returns that result. See ADR-025.

### Added

- `vql.typed.OrderedDomain`.

### Fixed

- A result no longer depends on operand order: `p ∧ q` and `q ∧ p` give the
  same outcome.
- A result and a sample no longer depend on a `Set`'s iteration order, so a
  carrier whose `hashCode` comes from object identity gives the same result
  on every run.

## 0.20.0

### Changed (breaking)

- **An input past a nesting limit is refused before parsing.** `FOLParser.parse`
  and `VagueQueryParser.parse` refuse a token list whose parentheses nest
  deeper than 64, or that holds more than 256 operator tokens and quantified
  variables. Within the limits, every input parses as before. See ADR-024.
- **`parser.ParseError` gains the case `Nesting(failure: NestingFailure, position: SourcePosition)`.**
  The position is always `Unknown`.
- **`vql.error.ParseRefusal` gains the case `Nesting(failure: NestingFailure)`.**

### Added

- `parser.NestingBound`: `check(tokens)` and the limits `MaxParenthesisDepth`
  and `MaxOperators`, for a caller that parses with `parseTokens`.
- `parser.NestingFailure`: `ParenthesesTooDeep(limit)` and
  `TooManyOperators(limit)`, with a derived `message`.

### Fixed

- Lexing is stack-safe. A long word, space run, quoted literal or token list
  no longer throws `StackOverflowError`.

## 0.19.0

### Changed (breaking)

- **A function may return a domain sort.** `TypeCatalog` accepts a
  `FunctionSig` whose return sort is a `DomainType`, and the case
  `TypeCatalogError.FunctionReturnIsDomainType` is removed. Binding checks the
  return sort against the position the application fills. The engine does not
  check that the result is an element of the registered domain. See ADR-014.
- **`Fragment.Targeting` takes the functions it admits.** It is
  `Targeting(admittedFunctions: Set[SymbolName])`. `Targeting(Set.empty)` is
  the rule the nullary `Targeting` stated. An admitted application's arguments
  are checked by the same rule. See ADR-018.
- **`FragmentViolation.FunctionApplicationNotAllowed.function` is a
  `SymbolText`.** See ADR-022.
- **`TypeCatalogError.UnknownType` is `UnknownType(typeId: TypeId, site: DeclarationSite)`.**
  `site.label` is the sentence `location` held, except that a literal
  validator's label no longer repeats the sort.
- **`TypeCatalogError.NameCollision` is `NameCollision(symbol: SymbolName)`.**

### Added

- `TypeCatalog.domainReturningFunctions`: the functions whose declared return
  sort is a `DomainType`.
- `vql.typed.DeclarationSite`: the place in a catalog declaration that names a
  type, with a derived `label`.

## 0.18.0

### Changed (breaking)

- **Every refusal is a typed value.** A refusal is a `Left` caused by what the
  caller typed. Each is now a case of a closed `enum` holding the values its
  sentence is built from, and `message` derives the sentence. See ADR-022.
  - `QueryError.ParseError(refusal: ParseRefusal, position: SourcePosition)`.
    `ParseError.input` and its `context` map are removed.
  - `QueryError.ValidationError(problem: ValidationProblem, position: SourcePosition)`.
    Its `context` map is removed.
  - `QueryError.EvaluationError(failure: EvaluationFailure)`. `cause` and
    `context` are removed.
  - `parser.ParseError` is `Syntax(failure, position)`,
    `Trailing(first, rest, position)` or `Lex(failure, position)`.
  - A token in a refusal is a `lexer.TokenKind`. It carries text only for a
    word, a decimal or a quoted literal, each an opaque type.
- **Each error is declared once.** `TypeCheckError` and `RuntimeModelError`
  are declared in `vql.error`, and `vql.typed` no longer holds them.
  `BindErrorDetail` is removed. `BindError.details` is a `List[TypeCheckError]`,
  and a detail's `rendered` is now `TypeCheckError.message`.
  `ModelValidationError.details` is a `List[RuntimeModelError]`. See ADR-023.
- **`TypeId` and `SymbolName` are declared in `vql.id`.** The paths
  `vql.typed.TypeId` and `vql.typed.SymbolName` still resolve. Every sort in an
  error is a `TypeId`.
- **Every name in a bind error carries a type.** `VariableText`, `SymbolText`
  or `LiteralText`. `TypeMismatch.context: String` is now
  `site: MismatchSite`, and `ArityMismatch` gains `kind: SymbolKind` after
  `symbol`. A predicate or function name can be an operator's text, such as
  `<` or `+`.
- **A tree is built through checked functions.** The case constructors of
  `Term`, `FOL`, `Formula.Forall` and `Formula.Exists` are closed. Build with
  `Term.mkVar`, `Term.mkFn`, `Term.mkConst`, `FOL(…)`, `Formula.mkForall` and
  `Formula.mkExists`. Each throws `IllegalArgumentException` for a name no query
  text can produce. Pattern matching is unchanged.
- **A quoted literal admits `[A-Za-z0-9 /_.+-]` only.** Any other character is
  a lexer refusal with its offset.
- **A quantifier outside its bounds is refused.** A fraction outside [0, 1], a
  denominator of zero and a tolerance outside [0, 1] are parse refusals. The
  `Quantifier` case constructors are closed. Build with `Quantifier.mkAbout`,
  `mkAtLeast` and `mkAtMost`.
- **The parse boundaries convert only the parsers' own failures.**
  `VagueQueryParser.parse` and `FOLParser.parseWithLexer` no longer turn an
  arbitrary exception into a parse error.
- Every sentence is unchanged, except these. A formula failure inside a vague
  query loses the prefix `Unexpected error during parsing: `. An unknown
  operator prints as `unknown operator`, and a stray character as
  `unexpected character`. `ParseError.formatted` has no `Input:` line and no
  context lines, and `ValidationError.formatted` has no context lines. The
  refused-literal-character sentence and the two quantifier sentences are new.
- A refusal for tokens left after a query reports `SourcePosition.Unknown`.
  Only a lexer refusal reports an offset.

## 0.17.0

### Changed (breaking)

- **`vql.error.BindErrorDetail` now has one case per `TypeCheckError` variant,
  and the `Other` catch-all is removed.** Where 0.15.0/0.16.0 gave only
  `UnparseableConstant` its fields as data and folded every other bind error to
  `Other(rendered)`, all 11 variants now carry their fields as primitives:
  `TypeMismatch(expectedSort, actualSort, context, rendered)`,
  `ConflictingTypes(name, leftSort, rightSort, rendered)`,
  `ArityMismatch(symbol, expected, actual, rendered)`, and the `name`-bearing
  cases `UnknownPredicate`, `UnknownFunction`, `UnknownConstantOrLiteral`,
  `UnboundAnswerVar`, `UnconstrainedVar`, `TypeNotQuantifiable`,
  `UnexpectedFreeVar`. A sort still crosses the error/typed boundary as its
  `TypeId.value` `String`, so `vql.error` still imports nothing from `vql.typed`.
  A consumer matching `BindErrorDetail.Other` no longer compiles and must match
  the specific cases or a wildcard. `rendered`, and therefore `BindError`'s
  derived `messages` / `message` / `context`, is byte-identical — the renderer
  did not change. The facade fold (`VagueSemantics.toBindErrorDetail`) is now
  exhaustive with no wildcard, so a future `TypeCheckError` variant is a compile
  error there until it is projected. See ADR-021.

## 0.16.0

### Changed (breaking)

- **`QueryError.BindError.details` may now contain more than one entry.** The
  type checker (`QueryBinder`) accumulates errors across independent subtrees
  instead of stopping at the first. A query with two independent mistakes —
  `big(x, "abc") /\ leaf(x, x)`, an unparseable `Loss` literal and an arity
  error — now returns both details in source order, where before it returned only
  the first. Accumulation is confined to the binary connectives (`/\ \/ => <=>`)
  and the variable-sort merge, where the two sides bind against the same
  environment; env-threaded points (`range → scope → answer-vars`, argument
  lists, quantifier bodies) still short-circuit, so no cascade errors are
  introduced (ADR-020). A consumer that read `details.head` and ignored the rest
  must iterate the full list; the derived `messages` / `message` already reflect
  every entry. See ADR-020.

## 0.15.0

### Changed (breaking)

- **`QueryError.BindError` now carries structured detail instead of rendered
  strings.** Its single field changes from `errors: List[String]` to
  `details: List[BindErrorDetail]`. The text contract is preserved as a derived
  `messages: List[String]` (and `message` / `context` read from it), so a
  text-only consumer changes `e.errors` to `e.messages`. Construction and
  pattern matches over the old `errors` field must be updated.

### Added

- **`vql.error.BindErrorDetail`** — a per-error, primitives-only detail for bind
  failures (ADR-019). Cases: `UnparseableConstant(name, sortName, sourceText,
  rendered)` and `Other(rendered)`. `sortName` exposes the sort the failed token
  was expected to be (the opaque `TypeId` crosses the error/typed boundary as its
  `TypeId.value` `String`), letting a consumer tell a mistyped reference from a
  genuine type error without dropping to `QueryBinder.bind` or re-rendering the
  message. The error layer still imports nothing from `vql.typed`.

## 0.14.0

### Changed (breaking)

- **Ten unraised `QueryError` variants removed** (T-008): `LexicalError`,
  `QueryStructureError`, `QuantifierError`, `ScopeEvaluationError`,
  `UninterpretedSymbolError`, `TypeMismatchError`, `ResourceError`,
  `ConnectionError`, `TimeoutError`, `ConfigError`. These were generic
  scaffolding raised by no engine code; the sealed `QueryError` surface now
  reflects only what the typed pipeline returns. The eight live variants
  (`ParseError`, `ValidationError`, `EvaluationError`, `DomainNotFoundError`,
  `UnknownConstantOrLiteralError`, `BindError`, `ModelValidationError`,
  `UnboundVariableError`) are unchanged. Downstream `match` arms over the
  removed variants must be deleted.

### Added

- **Runnable typed-path demo** (`examples.VagueDemo`, T-007): a `@main` that
  builds a `TypeCatalog` → `RuntimeModel` → `FolModel` and runs a plain query,
  a compound-range query with closed-world negation, and a `satisfyingSet`
  call against the finished API.

## 0.13.1

### Changed (breaking)

- **All `fol.*` packages renamed to `vql.*`.** Every vague-layer package —
  `fol.error`, `fol.fragment`, `fol.logic`, `fol.parser`, `fol.quantifier`,
  `fol.result`, `fol.sampling`, `fol.semantics`, `fol.typed` — now lives under
  `vql.*`. Downstream imports rewrite mechanically (`import fol.X` →
  `import vql.X`); there are no type, signature, or behaviour changes. The
  package namespace now matches the published artifact name (`vql-engine`). The
  FOL foundation packages (`logic`, `parser`, `semantics`, `printer`, `lexer`)
  and every `FOL` identifier are unchanged.

## 0.12.1

- CI pipeline patch (release signing / provenance). No library or API changes.

## 0.12.0

### Added

- **Fragment-membership API.** New package `fol.fragment`: a structural
  membership test over a parsed `Formula[FOL]` that decides whether a formula
  lies inside a declared fragment, returning the first violated rule when it does
  not. `FragmentCheck.check(formula, fragment)` returns
  `Either[FragmentViolation, Unit]`. Two fragments: `Fragment.Targeting` (no
  quantifier nodes, no function-application terms) and `Fragment.Screening(k)`
  (maximum quantifier nesting depth ≤ `k`, 0-indexed). The check walks the parse
  tree only, needs no `TypeCatalog`, and forks no parser. Additive and
  non-breaking. See ADR-018.

## 0.11.0

### Added

- **Formula ranges.** The range `R(x, y')` of a vague query is now a full FOL
  formula, not a single atom. The quantified population may be a compound set
  built from `/\`, `\/`, `~`, and inner quantifiers, e.g.
  `Q[<=]^{1/3} x (server(x) /\ ~patched(x), exploitable(x))`. Negation is a
  closed-world complement over the sort's active domain; range extraction stays
  exhaustive (never sampled). See ADR-017.
- **`VagueSemantics.satisfyingSet(formula, variable, folModel)`** — a new entry
  point that evaluates a bare formula with one free variable to its exact
  satisfying set over that variable's sort, with no quantifier and no sampling.
  Returns `Either[QueryError, Set[Value]]`.

### Changed (breaking)

- **Untyped evaluation backend removed.** `VagueSemantics.holds` /
  `VagueSemantics.evaluate`, `RangeExtractor`, and the `fol.datastore`
  package (`KnowledgeBase` / `KnowledgeSource` / `DomainCodec` and
  `RelationName`) are deleted. The typed many-sorted pipeline
  (`VagueSemantics.evaluateTyped` → `fol.typed`) is the only evaluation path.
- **Four `QueryError` variants removed** with the untyped datastore:
  `RelationNotFoundError`, `SchemaError`, `PositionOutOfBoundsError`,
  `DataStoreError`. These were raised only by the deleted backend.
- **`parser.FOLParser.{parse, defaultParser, parseWithLexer}`** now return
  `Either[parser.ParseError, Formula[FOL]]` instead of throwing.
  `parser.ParseError` is a foundation-local error type.
- **Range type widened in the IL and parse tree.** `BoundQuery.range` is now
  `BoundFormula` (was `BoundAtom`) and `ParsedQuery.range` is now
  `Formula[FOL]` (was `FOL`). A single-atom range is `Formula.Atom(fol)` /
  `BoundFormula.Atom(atom)`. Direct case-class construction of `ParsedQuery`
  with a bare `FOL` no longer compiles; `ParsedQuery.mk` keeps a
  source-compatible overload that accepts a bare atom and wraps it. Consumers
  that reach the engine through `VagueQueryParser.parse` and
  `VagueSemantics.evaluateTyped` are unaffected.
- **`fol.error.ErrorOps` removed** — an unused error-handling helper object
  (`attempt`, `fromThrowable`, `validate`, `require`, `fromOption`). It had no
  caller. The public API is `Either`-returning; lift throwables at your own
  boundary if needed.
