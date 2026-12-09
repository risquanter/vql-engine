package vql.semantics

import lexer.{Lexer, LiteralText, SymbolText, VariableText}
import logic.{FOL, Formula, Term}
import munit.FunSuite
import vql.error.{LiteralKind, MismatchSite, ParseRefusal, QueryError, SymbolKind, TypeCheckError}
import vql.error.QueryError.EvaluationFailure
import parser.{FOLParser, NestingBound, SourcePosition}
import parser.NestingFailure.{ParenthesesTooDeep, TooManyOperators}
import vql.logic.ParsedQuery
import vql.parser.VagueQueryParser
import vql.quantifier.Quantifier
import vql.sampling.{EvaluationMode, HDRConfig, SamplingParams}
import vql.typed.{
  extract,
  BoundAtom,
  BoundFormula,
  BoundQuery,
  BoundTerm,
  BoundVar,
  FolModel,
  FunctionSig,
  LiteralParser,
  LiteralValidator,
  MapDispatcher,
  OrderedDomain,
  PredicateSig,
  QueryBinder,
  RuntimeDispatcher,
  RuntimeModel,
  SymbolName,
  TypeCatalog,
  TypedSemantics,
  TypeId,
  Value,
}
import vql.typed.TypeDecl.{DomainType, ValueType}

class VagueSemanticsTypedSpec extends FunSuite:

  private val asset = TypeId("Asset")

  private val catalog = TypeCatalog.unsafe(
    types = Set(DomainType(asset)),
    constants = Map.empty,
    functions = Map.empty,
    predicates = Map(
      SymbolName("leaf")    -> PredicateSig(List(asset)),
      SymbolName("coastal") -> PredicateSig(List(asset)),
    ),
    literalValidators = Map.empty,
  )

  private val vA = Value(asset, "A")
  private val vB = Value(asset, "B")

  private val assetDomain = OrderedDomain.of(List("A", "B"))

  private val query = ParsedQuery(
    quantifier = Quantifier.mkAbout(1, 2, 0.01),
    variable = VariableText.of("x"),
    range = Formula.Atom(FOL("leaf", List(Term.mkVar("x")))),
    scope = Formula.Atom(FOL("coastal", List(Term.mkVar("x")))),
    answerVars = Nil,
  )

  test("evaluateTyped returns expected proportion for simple unary predicates"):
    val dispatcher = new RuntimeDispatcher:
      override def evalFunction(name: SymbolName, args: List[Value]): Either[String, Any] =
        Left(s"No function implementation for '${name.value}'")

      override def evalPredicate(name: SymbolName, args: List[Value]): Either[String, Boolean] =
        name.value match
          case "leaf"    => Right(args.nonEmpty)
          case "coastal" => Right(args.headOption.exists(_.raw == "A"))
          case other     => Left(s"No predicate implementation for '$other'")

      override def functionSymbols: Set[SymbolName]  = Set.empty
      override def predicateSymbols: Set[SymbolName] =
        Set(SymbolName("leaf"), SymbolName("coastal"))

    val model = RuntimeModel(
      domains = Map(asset -> assetDomain),
      dispatcher = dispatcher,
    )

    val fm = FolModel(catalog, model).fold(e => fail(s"FolModel construction failed: $e"), identity)
    val result = VagueSemantics.evaluateTyped(
      query = query,
      folModel = fm,
      answerTuple = Map.empty, mode = EvaluationMode.Exact, hdrConfig = HDRConfig.default,
    )

    assert(result.isRight)
    val output = result.toOption.get
    assertEquals(output.rangeElements.size, 2)
    assertEquals(output.satisfyingElements.size, 1)
    assertEquals(output.result.proportion, 0.5)

  test(
    "evaluateTyped returns ModelValidationError when runtime model is missing declared predicate"
  ):
    val dispatcher = new RuntimeDispatcher:
      override def evalFunction(name: SymbolName, args: List[Value]): Either[String, Any] =
        Left(s"No function implementation for '${name.value}'")

      override def evalPredicate(name: SymbolName, args: List[Value]): Either[String, Boolean] =
        name.value match
          case "leaf" => Right(args.nonEmpty)
          case other  => Left(s"No predicate implementation for '$other'")

      override def functionSymbols: Set[SymbolName]  = Set.empty
      override def predicateSymbols: Set[SymbolName] = Set(SymbolName("leaf"))

    val invalidModel = RuntimeModel(
      domains = Map(asset -> assetDomain),
      dispatcher = dispatcher,
    )

    val result = FolModel(catalog, invalidModel)

    result match
      case Left(e: QueryError.ModelValidationError) =>
        assert(e.errors.nonEmpty)
        assert(e.errors.exists(_.contains("coastal")))
      case Left(other) => fail(s"Expected ModelValidationError, got $other")
      case Right(_)    => fail("Expected Left for invalid runtime model")

  test("Value.extract[A] projects satisfyingElements to consumer domain type"):
    // Represents the register use case: after evaluation, project Value witness
    // set back to a consumer domain type. Here String is the JVM carrier for
    // the Asset sort — in register this would be LeafId backed by String.

    val dispatcher = new RuntimeDispatcher:
      override def evalFunction(name: SymbolName, args: List[Value]): Either[String, Any]      =
        Left(s"No function implementation for '${name.value}'")
      override def evalPredicate(name: SymbolName, args: List[Value]): Either[String, Boolean] =
        name.value match
          case "leaf"    => Right(args.nonEmpty)
          case "coastal" => Right(args.headOption.exists(_.raw == "A"))
          case other     => Left(s"No predicate implementation for '$other'")
      override def functionSymbols: Set[SymbolName] = Set.empty
      override def predicateSymbols: Set[SymbolName]                                           =
        Set(SymbolName("leaf"), SymbolName("coastal"))

    val model = RuntimeModel(
      domains = Map(asset -> assetDomain),
      dispatcher = dispatcher,
    )

    val fm = FolModel(catalog, model).fold(e => fail(s"FolModel construction failed: $e"), identity)
    val output = VagueSemantics
      .evaluateTyped(
        query = query,
        folModel = fm,
        answerTuple = Map.empty, mode = EvaluationMode.Exact, hdrConfig = HDRConfig.default,
      )
      .toOption
      .get

    // Project Value witness set to consumer String via Extract[String] — no asInstanceOf at call
    // site
    val satisfying: Vector[String] = output.satisfyingElements.flatMap(_.extract[String].toOption)
    assertEquals(satisfying, Vector("A"))

    // A Value whose raw carrier is not a String returns Left, not an exception
    val wrongCarrierValue = Value(TypeId("Loss"), 42L)
    assert(wrongCarrierValue.extract[String].isLeft)
  // ==================== BindError tests ====================

  test("bindTyped returns BindError (not ValidationError) on type-check failure"):
    val badQuery = ParsedQuery(
      quantifier = Quantifier.mkAbout(1, 2, 0.01),
      variable = VariableText.of("x"),
      range = Formula.Atom(FOL("nonexistent_predicate", List(Term.mkVar("x")))),
      scope = Formula.Atom(FOL("leaf", List(Term.mkVar("x")))),
      answerVars = Nil,
    )
    val result   = VagueSemantics.bindTyped(badQuery, catalog)
    result match
      case Left(e: QueryError.BindError) =>
        assert(e.messages.nonEmpty)
        assert(e.messages.exists(_.contains("nonexistent_predicate")))
      case Left(other)                   => fail(s"Expected BindError, got $other")
      case Right(_)                      => fail("Expected Left for unknown predicate")

  test("evaluateTyped returns BindError (not ValidationError) for malformed query"):
    val badQuery   = ParsedQuery(
      quantifier = Quantifier.mkAbout(1, 2, 0.01),
      variable = VariableText.of("x"),
      range = Formula.Atom(FOL("nonexistent_predicate", List(Term.mkVar("x")))),
      scope = Formula.Atom(FOL("leaf", List(Term.mkVar("x")))),
      answerVars = Nil,
    )
    val dispatcher = new RuntimeDispatcher:
      override def evalFunction(name: SymbolName, args: List[Value]): Either[String, Any]      =
        Left("no function")
      override def evalPredicate(name: SymbolName, args: List[Value]): Either[String, Boolean] =
        name.value match
          case "leaf"    => Right(true)
          case "coastal" => Right(false)
          case other     => Left(s"no predicate: $other")
      override def functionSymbols: Set[SymbolName] = Set.empty
      override def predicateSymbols: Set[SymbolName]                                           =
        Set(SymbolName("leaf"), SymbolName("coastal"))
    val model      = RuntimeModel(domains = Map(asset -> assetDomain), dispatcher = dispatcher)
    val fm = FolModel(catalog, model).fold(e => fail(s"FolModel construction failed: $e"), identity)
    val result = VagueSemantics.evaluateTyped(badQuery, fm, answerTuple = Map.empty, mode = EvaluationMode.Exact, hdrConfig = HDRConfig.default)
    result match
      case Left(_: QueryError.BindError) => assert(true)
      case Left(other)                   => fail(s"Expected BindError, got $other")
      case Right(_)                      => fail("Expected Left")

  // ==================== Structured bind-error detail (sort fidelity) ====================

  private val lossSort = TypeId("Loss")
  private val probSort = TypeId("Probability")

  // Asset is a domain type to quantify over. Loss takes a whole-number numeral and
  // Probability a numeral between 0 and 1, so a numeral outside either is unparseable.
  private val sortCatalog = TypeCatalog.unsafe(
    types = Set(DomainType(asset), ValueType(lossSort), ValueType(probSort)),
    constants = Map.empty,
    functions = Map.empty,
    predicates = Map(
      SymbolName("leaf")   -> PredicateSig(List(asset)),
      SymbolName("big")    -> PredicateSig(List(asset, lossSort)),
      SymbolName("likely") -> PredicateSig(List(asset, probSort)),
    ),
    literalValidators = Map(
      lossSort -> LiteralParser.asValidator[Long],
      probSort -> LiteralValidator(LiteralKind.Numeral, s => s.toDoubleOption.filter(d => d >= 0.0 && d <= 1.0)),
    ),
  )

  private val sortModel =
    val dispatcher = new RuntimeDispatcher:
      override def evalFunction(name: SymbolName, args: List[Value]): Either[String, Any] = Left(
        "no functions"
      )
      override def evalPredicate(name: SymbolName, args: List[Value]): Either[String, Boolean] =
        Right(true)
      override def functionSymbols: Set[SymbolName]  = Set.empty
      override def predicateSymbols: Set[SymbolName] =
        Set(SymbolName("leaf"), SymbolName("big"), SymbolName("likely"))
    FolModel(
      sortCatalog,
      RuntimeModel(domains = Map(asset -> assetDomain), dispatcher = dispatcher),
    )
      .fold(e => fail(s"FolModel construction failed: $e"), identity)

  end sortModel

  private def sortQuery(scope: Formula[FOL]): ParsedQuery =
    ParsedQuery(
      quantifier = Quantifier.mkAbout(1, 2, 0.01),
      variable = VariableText.of("x"),
      range = Formula.Atom(FOL("leaf", List(Term.mkVar("x")))),
      scope = scope,
      answerVars = Nil,
    )

  private def bindErrorFor(scope: Formula[FOL]): QueryError.BindError =
    VagueSemantics.evaluateTyped(
      sortQuery(scope),
      sortModel,
      answerTuple = Map.empty, mode = EvaluationMode.Exact, hdrConfig = HDRConfig.default,
    ) match
      case Left(e: QueryError.BindError) => e
      case other                         => fail(s"expected BindError, got $other")

  test(
    "AC-1/AC-7: a sole unparseable constant surfaces its sort name through evaluateTyped, with one message source"
  ):
    val e = bindErrorFor(Formula.Atom(FOL("big", List(Term.mkVar("x"), Term.mkNumeral("0.5")))))
    e.details match
      case List(d: TypeCheckError.UnparseableConstant) =>
        assertEquals(d.sort, TypeId("Loss"))
        assertEquals(d.sourceText, LiteralText("0.5"))
        // the error's message is the very string the message list carries
        assertEquals(e.messages, List(d.message))
      case other => fail(s"expected one UnparseableConstant detail, got $other")

  test("AC-3: a homogeneous non-node unparseable carries both its sort and its message"):
    val e = bindErrorFor(Formula.Atom(FOL("likely", List(Term.mkVar("x"), Term.mkNumeral("2.0")))))
    e.details match
      case List(d: TypeCheckError.UnparseableConstant) =>
        assertEquals(d.sort, TypeId("Probability"))
        assert(d.message.contains("2.0"), s"message was '${d.message}'")
      case other => fail(s"expected one UnparseableConstant detail, got $other")

  test("BindError.details holds the binder's TypeCheckError values unchanged"):
    val query = sortQuery(Formula.And(bigConst("0.5"), leafArity2))
    QueryBinder.bind(query, sortCatalog) match
      case Left(errors) => assertEquals(bindErrorFor(Formula.And(bigConst("0.5"), leafArity2)).details, errors)
      case Right(_)     => fail("expected the binder to refuse the query")

  test("AC-5: messages match the plain rendered strings a text-only consumer reads"):
    val e = bindErrorFor(Formula.Atom(FOL("big", List(Term.mkVar("x"), Term.mkNumeral("0.5")))))
    assertEquals(e.messages, List("cannot parse '0.5' as Loss"))

  test("AC-6: a bind error's message is derived from its fields"):
    val d: TypeCheckError = TypeCheckError.UnparseableConstant(TypeId("Loss"), LiteralText("n"))
    assertEquals(d.message, "cannot parse 'n' as Loss")

  // ==================== Binder error accumulation (ADR-020) ====================

  // Scope fragments over the sortCatalog fixture (range is leaf(x), so x: Asset).
  private def bigConst(c: String): Formula[FOL] =
    Formula.Atom(FOL("big", List(Term.mkVar("x"), Term.mkNumeral(c))))

  private val leafArity2: Formula[FOL] =
    Formula.Atom(FOL("leaf", List(Term.mkVar("x"), Term.mkVar("x"))))

  private def bindErrorForQuery(q: ParsedQuery, fm: FolModel): QueryError.BindError =
    VagueSemantics.evaluateTyped(q, fm, answerTuple = Map.empty, mode = EvaluationMode.Exact, hdrConfig = HDRConfig.default) match
      case Left(e: QueryError.BindError) => e
      case other                         => fail(s"expected BindError, got $other")

  test("AC-A: two independent errors across a conjunction are reported together, in source order"):
    // big(x, 0.5) — 0.5 is not a whole-number Loss; leaf(x, x) — arity 1 called with 2.
    val e = bindErrorFor(Formula.And(bigConst("0.5"), leafArity2))
    assertEquals(e.details.length, 2)
    e.details match
      case List(d: TypeCheckError.UnparseableConstant, a: TypeCheckError.ArityMismatch) =>
        assertEquals(d.sort, TypeId("Loss"))
        assertEquals(d.sourceText, LiteralText("0.5"))
        assertEquals(a.symbol, SymbolText.of("leaf"))
        assertEquals(a.kind, SymbolKind.Predicate)
        assertEquals(a.expected, 1)
        assertEquals(a.actual, 2)
        assert(a.message.contains("leaf"), s"second detail was '${a.message}'")
      case other => fail(s"expected [UnparseableConstant, ArityMismatch], got $other")

  test("AC-B: a consumer's forall over details runs over the whole list (AC-2 as a pipeline test)"):
    // register classifies UNKNOWN_REFERENCE iff EVERY detail is a recoverable
    // unparseable constant; that predicate now runs over a real multi-element list.
    def allUnparseableLoss(e: QueryError.BindError): Boolean =
      e.details.forall {
        case d: TypeCheckError.UnparseableConstant => d.sort == TypeId("Loss")
        case _                                     => false
      }
    // Mixed list: one unparseable + one arity error → predicate false (BIND_FAILED).
    assert(!allUnparseableLoss(bindErrorFor(Formula.And(bigConst("0.5"), leafArity2))))
    // Homogeneous list: two unparseable Loss constants → predicate true, over length 2.
    val homo = bindErrorFor(Formula.And(bigConst("0.5"), bigConst("0.25")))
    assertEquals(homo.details.length, 2)
    assert(allUnparseableLoss(homo))

  test("AC-C: accumulated errors preserve source order and hold no duplicate for one mistake"):
    val e = bindErrorFor(Formula.And(bigConst("0.5"), bigConst("0.25")))
    assertEquals(e.messages, List("cannot parse '0.5' as Loss", "cannot parse '0.25' as Loss"))
    assertEquals(e.details, e.details.distinct)

  test("AC-D: sequential points still short-circuit — a failed range hides a scope error"):
    // range = big(x, 0.5) fails; scope = leaf(x, x) also fails; only the range
    // error is reported, because scope binds against the range's output environment.
    val q = ParsedQuery(
      quantifier = Quantifier.mkAbout(1, 2, 0.01),
      variable = VariableText.of("x"),
      range = bigConst("0.5"),
      scope = leafArity2,
      answerVars = Nil,
    )
    val e = bindErrorForQuery(q, sortModel)
    assertEquals(e.details.length, 1)
    e.details.head match
      case d: TypeCheckError.UnparseableConstant => assertEquals(d.sourceText, LiteralText("0.5"))
      case other => fail(s"expected the range's UnparseableConstant, got $other")

  test("AC-E: mergeEnvs reports every conflicting variable, not just the first"):
    // Two variables each inferred at Loss on the left and Probability on the right
    // of a conjunction; both conflicts surface at the merge.
    val lossP           = SymbolName("lossp")
    val probP           = SymbolName("probp")
    val conflictCatalog = TypeCatalog.unsafe(
      types = Set(DomainType(asset), ValueType(lossSort), ValueType(probSort)),
      predicates = Map(
        SymbolName("leaf") -> PredicateSig(List(asset)),
        lossP              -> PredicateSig(List(lossSort)),
        probP              -> PredicateSig(List(probSort)),
      ),
      constants = Map.empty,
      functions = Map.empty,
      literalValidators = Map.empty,
    )
    val conflictModel   =
      val dispatcher = new RuntimeDispatcher:
        override def evalFunction(name: SymbolName, args: List[Value]): Either[String, Any]      =
          Left("no functions")
        override def evalPredicate(name: SymbolName, args: List[Value]): Either[String, Boolean] =
          Right(true)
        override def functionSymbols: Set[SymbolName]  = Set.empty
        override def predicateSymbols: Set[SymbolName] = Set(SymbolName("leaf"), lossP, probP)
      FolModel(
        conflictCatalog,
        RuntimeModel(domains = Map(asset -> assetDomain), dispatcher = dispatcher),
      )
        .fold(e => fail(s"FolModel construction failed: $e"), identity)

    def lossAtom(v: String) = Formula.Atom(FOL("lossp", List(Term.mkVar(v))))
    def probAtom(v: String) = Formula.Atom(FOL("probp", List(Term.mkVar(v))))
    val scope               = Formula.And(
      Formula.And(lossAtom("u"), lossAtom("v")),
      Formula.And(probAtom("u"), probAtom("v")),
    )
    val q                   = ParsedQuery(
      quantifier = Quantifier.mkAbout(1, 2, 0.01),
      variable = VariableText.of("x"),
      range = Formula.Atom(FOL("leaf", List(Term.mkVar("x")))),
      scope = scope,
      answerVars = Nil,
    )
    val e                   = bindErrorForQuery(q, conflictModel)
    assertEquals(e.details.length, 2)
    assert(e.messages.forall(_.contains("conflicting")), s"got ${e.messages}")
    assert(e.messages.exists(_.contains("'u'")), s"got ${e.messages}")
    assert(e.messages.exists(_.contains("'v'")), s"got ${e.messages}")
    // Each detail is a structured ConflictingTypes carrying both sorts.
    e.details.foreach {
      case c: TypeCheckError.ConflictingTypes =>
        assertEquals(Set(c.left, c.right), Set(TypeId("Loss"), TypeId("Probability")))
      case other => fail(s"expected ConflictingTypes details, got $other")
    }

  // ==================== ModelValidationError (missing domain) tests ====================

  private val loss = TypeId("Loss")

  private val catalogWithLoss = TypeCatalog.unsafe(
    types = Set(
      DomainType(asset),
      DomainType(loss),
    ), // both are domain types — Loss can be quantified over
    constants = Map.empty,
    functions = Map.empty,
    literalValidators = Map.empty,
    predicates = Map(
      SymbolName("leaf")    -> PredicateSig(List(asset)),
      SymbolName("coastal") -> PredicateSig(List(asset)),
      SymbolName("hasloss") -> PredicateSig(List(loss)),
    ),
  )

  private val losslessDispatcher = new RuntimeDispatcher:
    override def evalFunction(name: SymbolName, args: List[Value]): Either[String, Any]      =
      Left("no function")
    override def evalPredicate(name: SymbolName, args: List[Value]): Either[String, Boolean] =
      name.value match
        case "leaf"    => Right(true)
        case "coastal" => Right(true)
        case "hasloss" => Right(true)
        case other     => Left(s"no predicate: $other")
    override def functionSymbols: Set[SymbolName] = Set.empty
    override def predicateSymbols: Set[SymbolName]                                           =
      Set(SymbolName("leaf"), SymbolName("coastal"), SymbolName("hasloss"))

  test("ModelValidationError raised when enumerable type has no registered domain (root variable)"):
    val queryOverLoss = ParsedQuery(
      quantifier = Quantifier.mkAbout(1, 2, 0.01),
      variable = VariableText.of("l"),
      range = Formula.Atom(FOL("hasloss", List(Term.mkVar("l")))),
      scope = Formula.True,
      answerVars = Nil,
    )
    // Loss is enumerable in catalogWithLoss; model omits Loss domain → FolModel construction fails
    val model  = RuntimeModel(domains = Map(asset -> assetDomain), dispatcher = losslessDispatcher)
    val result = FolModel(catalogWithLoss, model)
    result match
      case Left(e: QueryError.ModelValidationError) =>
        assert(e.errors.exists(_.contains("Loss")))
      case Left(other) => fail(s"Expected ModelValidationError, got $other")
      case Right(_)    => fail("Expected Left")

  test("ModelValidationError raised when enumerable type has no registered domain (nested Forall)"):
    val queryWithInnerForall = ParsedQuery(
      quantifier = Quantifier.mkAbout(1, 2, 0.01),
      variable = VariableText.of("x"),
      range = Formula.Atom(FOL("leaf", List(Term.mkVar("x")))),
      scope = Formula.mkForall("l", Formula.Atom(FOL("hasloss", List(Term.mkVar("l"))))),
      answerVars = Nil,
    )
    val model  = RuntimeModel(domains = Map(asset -> assetDomain), dispatcher = losslessDispatcher)
    val result = FolModel(catalogWithLoss, model)
    result match
      case Left(e: QueryError.ModelValidationError) =>
        assert(e.errors.exists(_.contains("Loss")))
      case Left(other) => fail(s"Expected ModelValidationError, got $other")
      case Right(_)    => fail("Expected Left")

  test("ModelValidationError raised when enumerable type has no registered domain (nested Exists)"):
    val queryWithInnerExists = ParsedQuery(
      quantifier = Quantifier.mkAbout(1, 2, 0.01),
      variable = VariableText.of("x"),
      range = Formula.Atom(FOL("leaf", List(Term.mkVar("x")))),
      scope = Formula.mkExists("l", Formula.Atom(FOL("hasloss", List(Term.mkVar("l"))))),
      answerVars = Nil,
    )
    val model  = RuntimeModel(domains = Map(asset -> assetDomain), dispatcher = losslessDispatcher)
    val result = FolModel(catalogWithLoss, model)
    result match
      case Left(e: QueryError.ModelValidationError) =>
        assert(e.errors.exists(_.contains("Loss")))
      case Left(other) => fail(s"Expected ModelValidationError, got $other")
      case Right(_)    => fail("Expected Left")

  // ==================== DomainNotFoundError defensive fallback ====================
  // Reachable only by bypassing the normal pipeline (direct TypedSemantics.evaluate
  // with a manually constructed BoundQuery). In a correctly wired system this path
  // should never be taken.

  test("DomainNotFoundError defensive fallback via direct TypedSemantics.evaluate"):
    // A catalog where Loss is NOT enumerable (asset only) — validateAgainst only
    // checks Asset domain coverage, so it passes.
    val catalogAssetOnly = TypeCatalog.unsafe(
      types = Set(
        DomainType(asset),
        ValueType(loss),
      ), // Loss is a value type — validateAgainst will not check Loss domain
      constants = Map.empty,
      functions = Map.empty,
      literalValidators = Map.empty,
      predicates = Map(
        SymbolName("hasloss") -> PredicateSig(List(loss))
      ),
    )
    // Manually construct a BoundQuery over Loss, bypassing QueryBinder.bind
    val boundQuery       = BoundQuery(
      quantifier = Quantifier.mkAbout(1, 2, 0.01),
      variable = BoundVar(VariableText.of("l"), loss),
      range = BoundFormula.Atom(
        BoundAtom(SymbolName("hasloss"), List(BoundTerm.VarRef(BoundVar(VariableText.of("l"), loss))))
      ),
      scope = BoundFormula.True,
      answerVars = Nil,
    )
    val model  = RuntimeModel(domains = Map(asset -> assetDomain), dispatcher = losslessDispatcher)
    // validateAgainst passes (only checks enumerable types); TypedSemantics.evaluate hits the
    // fallback
    val result = TypedSemantics.evaluate(boundQuery, model, answerTuple = Map.empty, mode = EvaluationMode.Exact, hdrConfig = HDRConfig.default)
    result match
      case Left(e: QueryError.DomainNotFoundError) =>
        assertEquals(e.typeName, TypeId("Loss"))
        assert(e.availableTypes.contains(TypeId("Asset")))
      case Left(other) => fail(s"Expected DomainNotFoundError, got $other")
      case Right(_)    => fail("Expected Left")

  test("DomainNotFoundError lists the available types sorted by name"):
    val e = QueryError.DomainNotFoundError(loss, Set(TypeId("Zone"), asset))
    assertEquals(e.context.get("available"), Some("Asset, Zone"))
    assertEquals(e.formatted, "No domain found for type 'Loss'. Available types with domains: Asset, Zone")

  // ==================== And/Or/Imp short-circuit ====================
  // Verifies that the right branch of connectives is never dispatched when
  // the left branch already determines the truth value.

  private def sentinelDispatcher(
    sentinel: SymbolName,
    onSentinelCalled: () => Unit,
  ): RuntimeDispatcher =
    new RuntimeDispatcher:
      override def evalPredicate(name: SymbolName, args: List[Value]): Either[String, Boolean] =
        name.value match
          case "leaf"                   => Right(true)
          case s if s == sentinel.value =>
            onSentinelCalled()
            Left(s"SHOULD NOT BE DISPATCHED: $s")
          case other                    => Left(s"unknown predicate: $other")
      override def evalFunction(name: SymbolName, args: List[Value]): Either[String, Any]      =
        Left("no functions")
      override def functionSymbols: Set[SymbolName]  = Set.empty
      override def predicateSymbols: Set[SymbolName] = Set(SymbolName("leaf"), sentinel)

  test("And short-circuits: right branch not dispatched when left is False"):
    val sentinel   = SymbolName("and-sentinel")
    var dispatched = false
    val x          = BoundVar(VariableText.of("x"), asset)
    val scope      = BoundFormula.And(
      BoundFormula.False,
      BoundFormula.Atom(BoundAtom(sentinel, List(BoundTerm.VarRef(x)))),
    )
    val boundQuery = BoundQuery(
      quantifier = Quantifier.mkAbout(1, 2, 0.01),
      variable = x,
      range = BoundFormula.Atom(BoundAtom(SymbolName("leaf"), List(BoundTerm.VarRef(x)))),
      scope = scope,
      answerVars = Nil,
    )
    val model      = RuntimeModel(
      domains = Map(asset -> assetDomain),
      dispatcher = sentinelDispatcher(sentinel, () => dispatched = true),
    )
    val result = TypedSemantics.evaluate(boundQuery, model, answerTuple = Map.empty, mode = EvaluationMode.Exact, hdrConfig = HDRConfig.default)
    assert(result.isRight, s"Expected Right, got $result")
    assert(!dispatched, "And right branch was dispatched despite left being False")
    assertEquals(result.toOption.get.satisfyingElements.size, 0)

  test("Or short-circuits: right branch not dispatched when left is True"):
    val sentinel   = SymbolName("or-sentinel")
    var dispatched = false
    val x          = BoundVar(VariableText.of("x"), asset)
    val scope      = BoundFormula.Or(
      BoundFormula.True,
      BoundFormula.Atom(BoundAtom(sentinel, List(BoundTerm.VarRef(x)))),
    )
    val boundQuery = BoundQuery(
      quantifier = Quantifier.mkAbout(1, 2, 0.01),
      variable = x,
      range = BoundFormula.Atom(BoundAtom(SymbolName("leaf"), List(BoundTerm.VarRef(x)))),
      scope = scope,
      answerVars = Nil,
    )
    val model      = RuntimeModel(
      domains = Map(asset -> assetDomain),
      dispatcher = sentinelDispatcher(sentinel, () => dispatched = true),
    )
    val result = TypedSemantics.evaluate(boundQuery, model, answerTuple = Map.empty, mode = EvaluationMode.Exact, hdrConfig = HDRConfig.default)
    assert(result.isRight, s"Expected Right, got $result")
    assert(!dispatched, "Or right branch was dispatched despite left being True")
    assertEquals(result.toOption.get.satisfyingElements.size, 2) // Or(True, _) always satisfied

  test("Imp short-circuits: consequent not dispatched when antecedent is False"):
    val sentinel   = SymbolName("imp-sentinel")
    var dispatched = false
    val x          = BoundVar(VariableText.of("x"), asset)
    val scope      = BoundFormula.Imp(
      BoundFormula.False,
      BoundFormula.Atom(BoundAtom(sentinel, List(BoundTerm.VarRef(x)))),
    )
    val boundQuery = BoundQuery(
      quantifier = Quantifier.mkAbout(1, 2, 0.01),
      variable = x,
      range = BoundFormula.Atom(BoundAtom(SymbolName("leaf"), List(BoundTerm.VarRef(x)))),
      scope = scope,
      answerVars = Nil,
    )
    val model      = RuntimeModel(
      domains = Map(asset -> assetDomain),
      dispatcher = sentinelDispatcher(sentinel, () => dispatched = true),
    )
    val result = TypedSemantics.evaluate(boundQuery, model, answerTuple = Map.empty, mode = EvaluationMode.Exact, hdrConfig = HDRConfig.default)
    assert(result.isRight, s"Expected Right, got $result")
    assert(!dispatched, "Imp consequent was dispatched despite antecedent being False")
    assertEquals(result.toOption.get.satisfyingElements.size, 2) // Imp(False, _) vacuously true

  // ==================== Typed refusals through parse, bind and evaluate ====================

  private val siteCatalog = TypeCatalog.unsafe(
    types = Set(DomainType(asset), ValueType(lossSort)),
    constants = Map(LiteralText("acme") -> asset),
    functions = Map(SymbolName("p95") -> FunctionSig(List(asset), lossSort)),
    predicates = Map(
      SymbolName("leaf") -> PredicateSig(List(asset)),
      SymbolName("big")  -> PredicateSig(List(asset, lossSort)),
    ),
    literalValidators = Map.empty,
  )

  private val siteModel =
    val dispatcher = new RuntimeDispatcher:
      override def evalFunction(name: SymbolName, args: List[Value]): Either[String, Any] = Right(1.0)
      override def evalPredicate(name: SymbolName, args: List[Value]): Either[String, Boolean] =
        Right(true)
      override def functionSymbols: Set[SymbolName]  = Set(SymbolName("p95"))
      override def predicateSymbols: Set[SymbolName] = Set(SymbolName("leaf"), SymbolName("big"))
    FolModel(siteCatalog, RuntimeModel(domains = Map(asset -> assetDomain), dispatcher = dispatcher))
      .fold(e => fail(s"FolModel construction failed: $e"), identity)

  end siteModel

  private def refusalFor(text: String, answerTuple: Map[VariableText, Value]): QueryError =
    VagueQueryParser.parse(text) match
      case Left(e)      => fail(s"expected the text to parse, got ${e.formatted}")
      case Right(query) =>
        VagueSemantics.evaluateTyped(query, siteModel, answerTuple, EvaluationMode.Exact, HDRConfig.default) match
          case Left(e)  => e
          case Right(_) => fail("expected evaluateTyped to refuse the query")

  test("a query with an answer variable evaluates with a tuple keyed by that variable's name"):
    val evaluated = VagueQueryParser
      .parse("Q[~]^{1/2} x (big(x, y), leaf(x))(y)")
      .flatMap(
        VagueSemantics.evaluateTyped(
          _,
          siteModel,
          Map(VariableText.of("y") -> Value(lossSort, 1.0)),
          EvaluationMode.Exact,
          HDRConfig.default,
        )
      )
    assertEquals(evaluated.map(_.satisfyingElements.size), Right(2))

  test("an unbound variable is refused with the bound names, listed in alphabetical order"):
    val x          = BoundVar(VariableText.of("x"), asset)
    val w          = BoundVar(VariableText.of("w"), asset)
    val boundQuery = BoundQuery(
      quantifier = Quantifier.mkAbout(1, 2, 0.01),
      variable = x,
      range = BoundFormula.True,
      scope = BoundFormula.Atom(BoundAtom(SymbolName("leaf"), List(BoundTerm.VarRef(w)))),
      answerVars = Nil,
    )
    val refusal    = TypedSemantics.evaluate(
      boundQuery,
      siteModel.model,
      Map(VariableText.of("z") -> vA),
      EvaluationMode.Exact,
      HDRConfig.default,
    )
    val expected   = QueryError.UnboundVariableError(VariableText.of("w"), Set(VariableText.of("z"), VariableText.of("x")))
    assertEquals(refusal, Left(expected))
    assertEquals(expected.context("bound_variables"), "x, z")

  test("a type mismatch from query text reports its site: a variable, a constant, a function's return"):
    val cases = List(
      "Q[~]^{1/2} x (leaf(x), big(x, x))"         ->
        TypeCheckError.TypeMismatch(lossSort, asset, MismatchSite.Variable(VariableText.of("x"))),
      "Q[~]^{1/2} x (leaf(x), big(x, \"acme\"))" ->
        TypeCheckError.TypeMismatch(lossSort, asset, MismatchSite.Constant(LiteralText("acme"))),
      "Q[~]^{1/2} x (leaf(x), leaf(p95(x)))"      ->
        TypeCheckError.TypeMismatch(asset, lossSort, MismatchSite.FunctionReturn(SymbolText.of("p95"))),
    )
    cases.foreach((text, expected) => assertEquals(refusalFor(text, Map.empty), QueryError.BindError(List(expected))))
    assertEquals(
      refusalFor("Q[~]^{1/2} x (leaf(x), big(x, x))", Map.empty).message,
      "Query type-checking failed: type mismatch in variable 'x': expected Loss, actual Asset",
    )

  test("the two answer-tuple problems arrive as ValidationError with their typed problem"):
    val text = "Q[~]^{1/2} x (big(x, y), leaf(x))(y)"
    val missing = refusalFor(text, Map.empty)
    assertEquals(
      missing,
      QueryError.ValidationError(
        QueryError.ValidationProblem.MissingAnswerValue(VariableText.of("y")),
        SourcePosition.Unknown,
      ),
    )
    assertEquals(missing.formatted, "Validation error in 'answer_tuple': Missing answer tuple value for 'y'")
    val wrongSort = refusalFor(text, Map(VariableText.of("y") -> vA))
    assertEquals(
      wrongSort,
      QueryError.ValidationError(
        QueryError.ValidationProblem.AnswerSortMismatch(VariableText.of("y"), lossSort, asset),
        SourcePosition.Unknown,
      ),
    )
    assertEquals(
      wrongSort.formatted,
      "Validation error in 'answer_tuple': Type mismatch for answer variable 'y': expected Loss, actual Asset",
    )

  test("each EvaluationFailure carries its phase and message"):
    import QueryError.EvaluationFailure.*
    val cases = List(
      PredicateRefused(SymbolName("leaf"), "no leaf")                   -> ("predicate:leaf", "no leaf"),
      FunctionRefused(SymbolName("p95"), "no p95")                      -> ("function:p95", "no p95"),
      VariableSortMismatch(VariableText.of("x"), asset, lossSort)        ->
        ("typed_term", "Variable 'x' has type Loss, expected Asset"),
    )
    cases.foreach { case (failure, (phase, message)) =>
      assertEquals((failure.phase, failure.message), (phase, message))
      assertEquals(
        QueryError.EvaluationError(failure).formatted,
        s"Evaluation error in $phase: $message",
      )
    }


  // ==================== A function returning a domain sort, end to end ====================

  private val assetIdSort = TypeId("AssetId")

  private val lookupModel =
    val lookupCatalog = TypeCatalog.unsafe(
      types = Set(DomainType(asset), ValueType(assetIdSort)),
      constants = Map.empty,
      functions = Map(SymbolName("asset_with_id") -> FunctionSig(List(assetIdSort), asset)),
      predicates = Map(
        SymbolName("same")     -> PredicateSig(List(asset, asset)),
        SymbolName("critical") -> PredicateSig(List(asset)),
      ),
      literalValidators = Map(assetIdSort -> LiteralValidator(LiteralKind.Text, s => Some(s))),
    )
    val dispatcher    = new RuntimeDispatcher:
      override def evalFunction(name: SymbolName, args: List[Value]): Either[String, Any] =
        (name.value, args) match
          case ("asset_with_id", List(id)) => Right(id.raw)
          case (other, _)                  => Left(s"No function implementation for '$other'")
      override def evalPredicate(name: SymbolName, args: List[Value]): Either[String, Boolean] =
        (name.value, args) match
          case ("same", List(a, b))  => Right(a.raw == b.raw)
          case ("critical", List(_)) => Right(true)
          case (other, _)            => Left(s"No predicate implementation for '$other'")
      override def functionSymbols: Set[SymbolName]  = Set(SymbolName("asset_with_id"))
      override def predicateSymbols: Set[SymbolName] = Set(SymbolName("same"), SymbolName("critical"))
    val domain        = OrderedDomain.of(List("a1", "a2", "a3"))
    FolModel(lookupCatalog, RuntimeModel(domains = Map(asset -> domain), dispatcher = dispatcher))
      .fold(e => fail(s"FolModel construction failed: $e"), identity)

  end lookupModel

  test("e2e: a domain-returning function selects the node its literal names"):
    val query  = VagueQueryParser
      .parse("""Q[>=]^{1/1} x (same(x, asset_with_id("a2")), critical(x))""")
      .fold(e => fail(s"expected the text to parse, got ${e.formatted}"), identity)
    val output = VagueSemantics
      .evaluateTyped(query, lookupModel, answerTuple = Map.empty, mode = EvaluationMode.Exact, hdrConfig = HDRConfig.default)
      .fold(e => fail(s"evaluateTyped failed: ${e.formatted}"), identity)
    assertEquals(output.rangeElements, Vector(Value(asset, "a2")))

    def satisfying(text: String): Either[QueryError, Vector[Value]] =
      val formula = FOLParser.parse(text).fold(e => fail(s"parse failed for [$text]: $e"), identity)
      VagueSemantics.satisfyingSet(formula, VariableText.of("x"),lookupModel)

    assertEquals(satisfying("""same(x, asset_with_id("a2"))"""), Right(Vector(Value(asset, "a2"))))
    assertEquals(satisfying("""same(x, asset_with_id("zz"))"""), Right(Vector.empty[Value]))

  private val nestingModel =
    val nestingCatalog = TypeCatalog.unsafe(
      types = Set(DomainType(asset)),
      constants = Map.empty,
      functions = Map(SymbolName("f") -> FunctionSig(List(asset), asset)),
      predicates = Map(SymbolName("p") -> PredicateSig(List(asset))),
      literalValidators = Map.empty,
    )
    val dispatcher     = new RuntimeDispatcher:
      override def evalFunction(name: SymbolName, args: List[Value]): Either[String, Any] =
        (name.value, args) match
          case ("f", List(a)) => Right(a.raw)
          case (other, _)     => Left(s"No function implementation for '$other'")
      override def evalPredicate(name: SymbolName, args: List[Value]): Either[String, Boolean] =
        (name.value, args) match
          case ("p", List(_)) => Right(true)
          case (other, _)     => Left(s"No predicate implementation for '$other'")
      override def functionSymbols: Set[SymbolName]  = Set(SymbolName("f"))
      override def predicateSymbols: Set[SymbolName] = Set(SymbolName("p"))
    val domain         = OrderedDomain.of(List("a1", "a2"))
    FolModel(nestingCatalog, RuntimeModel(domains = Map(asset -> domain), dispatcher = dispatcher))
      .fold(e => fail(s"FolModel construction failed: $e"), identity)

  end nestingModel

  /**
   * A scope that, inside `Q[>=]^{1/2} x (p(x), …)`, reaches both nesting limits: the header's three
   * operators and the negations make 256, and the query's `(`, `p(` and the `f(`s make 64.
   */
  private def nestedScope(negations: Int, applications: Int): String =
    "~ " * negations + "p(" + "f(" * applications + "x" + ")" * applications + ")"

  private def nestedQuery(negations: Int, applications: Int): String =
    s"Q[>=]^{1/2} x (p(x), ${nestedScope(negations, applications)})"

  test("e2e: a query at both nesting limits parses, binds and evaluates") {
    val text  = nestedQuery(253, 62)
    assertEquals(NestingBound.check(Lexer.lexString(text)), Right(()))
    val query = VagueQueryParser
      .parse(text)
      .fold(e => fail(s"expected the text to parse, got ${e.formatted}"), identity)
    assert(VagueSemantics.evaluateTyped(query, nestingModel, answerTuple = Map.empty, mode = EvaluationMode.Exact, hdrConfig = HDRConfig.default).isRight)

    val scope = FOLParser.parse(nestedScope(253, 62)).fold(e => fail(s"parse failed: $e"), identity)
    assert(VagueSemantics.satisfyingSet(scope, VariableText.of("x"),nestingModel).isRight)
  }

  test("e2e: one more negation or one more application is refused before parsing") {
    def refusal(text: String) = VagueQueryParser.parse(text).left.map {
      case QueryError.ParseError(refusal, position) => (refusal, position)
      case other                                    => fail(s"expected a ParseError, got $other")
    }
    assertEquals(
      refusal(nestedQuery(254, 62)),
      Left((ParseRefusal.Nesting(TooManyOperators(256)), SourcePosition.Unknown)),
    )
    assertEquals(
      refusal(nestedQuery(253, 63)),
      Left((ParseRefusal.Nesting(ParenthesesTooDeep(64)), SourcePosition.Unknown)),
    )
  }

  // ==================== Order-independent evaluation through the pipeline ====================

  private val qRefusal = "q is unknown for a2"

  /** `r(a1)` is true and `r(a2)` false; `q(a1)` is true and `q(a2)` refused. */
  private val partialModel =
    val partialCatalog = TypeCatalog.unsafe(
      types = Set(DomainType(asset)),
      predicates = Map(SymbolName("r") -> PredicateSig(List(asset)), SymbolName("q") -> PredicateSig(List(asset))),
      constants = Map.empty,
      functions = Map.empty,
      literalValidators = Map.empty,
    )
    val dispatcher     = MapDispatcher(functions = Map.empty, predicates =
      Map(
        SymbolName("r") -> (args => args.head.extract[String].map(_ == "a1")),
        SymbolName("q") -> (args =>
          args.head.extract[String].flatMap {
            case "a1" => Right(true)
            case _    => Left(qRefusal)
          }
        ),
      )
    )
    FolModel(partialCatalog, RuntimeModel(domains = Map(asset -> OrderedDomain.of(List("a1", "a2"))), dispatcher = dispatcher))
      .fold(e => fail(s"FolModel construction failed: $e"), identity)

  end partialModel

  /** The keys of the elements satisfying `scope` over the whole domain, or the evaluation's failure. */
  private def partialSatisfying(scope: String): Either[QueryError, Vector[String]] =
    for
      query  <- VagueQueryParser.parse(s"Q[>=]^{1/2} x (r(x) \\/ ~r(x), $scope)")
      output <- VagueSemantics.evaluateTyped(query, partialModel, answerTuple = Map.empty, mode = EvaluationMode.Exact, hdrConfig = HDRConfig.default)
    yield output.satisfyingElements.flatMap(_.extract[String].toOption)

  test("e2e: a refusal that cannot change the scope's result is not reported, in either operand order") {
    assertEquals(partialSatisfying("q(x) /\\ r(x)"), Right(Vector("a1")))
    assertEquals(partialSatisfying("r(x) /\\ q(x)"), Right(Vector("a1")))
    assertEquals(
      partialSatisfying("r(x) \\/ q(x)"),
      Left(QueryError.EvaluationError(EvaluationFailure.PredicateRefused(SymbolName("q"), qRefusal))),
    )
    val formula = FOLParser.parse("q(x) /\\ r(x)").fold(e => fail(s"parse failed: ${e.message}"), identity)
    assertEquals(
      VagueSemantics.satisfyingSet(formula, VariableText.of("x"),partialModel).map(_.flatMap(_.extract[String].toOption)),
      Right(Vector("a1")),
    )
  }

  // Handle has no equals or hashCode override, so its hashCode comes from object identity.
  private final class Handle(val key: String)

  test("e2e: a sampled query over identity-hashed carriers selects the same elements in any input order") {
    given Ordering[Handle] = Ordering.by(_.key)

    val handleCatalog = TypeCatalog.unsafe(
      types = Set(DomainType(asset)),
      predicates = Map(SymbolName("p") -> PredicateSig(List(asset))),
      constants = Map.empty,
      functions = Map.empty,
      literalValidators = Map.empty,
    )
    val dispatcher    = MapDispatcher(predicates = Map(SymbolName("p") -> (_ => Right(true))), functions = Map.empty)
    def handles: List[Handle] = List.tabulate(200)(i => Handle(f"h$i%03d"))
    def sampledKeys(input: List[Handle]): Vector[String] =
      val folModel = FolModel(handleCatalog, RuntimeModel(domains = Map(asset -> OrderedDomain.of(input)), dispatcher = dispatcher))
        .fold(e => fail(s"FolModel construction failed: $e"), identity)
      val query    = VagueQueryParser.parse("Q[>=]^{1/2} x (p(x), p(x))").fold(e => fail(s"parse failed: ${e.formatted}"), identity)
      VagueSemantics
        .evaluateTyped(query, folModel, answerTuple = Map.empty, mode = EvaluationMode.Sampled(SamplingParams.default), hdrConfig = HDRConfig.default)
        .fold(e => fail(s"evaluateTyped failed: ${e.formatted}"), identity)
        .satisfyingElements
        .map(_.raw)
        .collect { case h: Handle => h.key }

    val forward = sampledKeys(handles)
    assert(forward.size < 200, s"expected a sample, got all ${forward.size} elements")
    assertEquals(sampledKeys(handles.reverse), forward)
  }

  // ==================== Literal kinds, parse to evaluation (ADR-026) ====================

  private val nameSort = TypeId("Name")

  /** `Loss` takes numerals and `Name` takes quoted text; every predicate holds. */
  private val kindModel =
    val kindCatalog = TypeCatalog.unsafe(
      types = Set(DomainType(asset), ValueType(lossSort), ValueType(nameSort)),
      constants = Map.empty,
      functions = Map.empty,
      predicates = Map(
        SymbolName("leaf")    -> PredicateSig(List(asset)),
        SymbolName("gt_loss") -> PredicateSig(List(asset, lossSort)),
        SymbolName("named")   -> PredicateSig(List(asset, nameSort)),
      ),
      literalValidators = Map(
        lossSort -> LiteralParser.asValidator[Long],
        nameSort -> LiteralValidator(LiteralKind.Text, s => Option.when(s == "a1")(s)),
      ),
    )
    val dispatcher  = MapDispatcher(
      predicates = Map(
        SymbolName("leaf")    -> (_ => Right(true)),
        SymbolName("gt_loss") -> (_ => Right(true)),
        SymbolName("named")   -> (_ => Right(true)),
      ),
      functions = Map.empty,
    )
    FolModel(kindCatalog, RuntimeModel(domains = Map(asset -> assetDomain), dispatcher = dispatcher))
      .fold(e => fail(s"FolModel construction failed: $e"), identity)

  end kindModel

  private def evaluateText(scope: String): Either[QueryError, Double] =
    VagueQueryParser
      .parse(s"Q[>=]^{1/2} x (leaf(x), $scope)")
      .flatMap(VagueSemantics.evaluateTyped(_, kindModel, answerTuple = Map.empty, mode = EvaluationMode.Exact, hdrConfig = HDRConfig.default))
      .map(_.result.proportion)

  test("a numeral at a numeral sort and quoted text at a text sort evaluate"):
    assertEquals(evaluateText("gt_loss(x, 5)"), Right(1.0))
    assertEquals(evaluateText("named(x, \"a1\")"), Right(1.0))

  test("quoted text at a numeral sort and a numeral at a text sort are refused at bind"):
    def details(scope: String): List[TypeCheckError] = evaluateText(scope) match
      case Left(e: QueryError.BindError) => e.details
      case other                         => fail(s"expected BindError, got $other")
    assertEquals(details("gt_loss(x, \"5\")"), List(TypeCheckError.LiteralKindMismatch(lossSort, LiteralKind.Numeral, LiteralText("5"))))
    assertEquals(details("named(x, 1)"), List(TypeCheckError.LiteralKindMismatch(nameSort, LiteralKind.Text, LiteralText("1"))))

  // ==================== Evaluation mode, verdict and result order, parse to evaluation ====================

  /** `inRange` holds for every element but `e0`; `matching` holds for the names in `matches`. */
  private def modeModel(names: List[String], matches: Set[String]): FolModel =
    val modeCatalog = TypeCatalog.unsafe(
      types = Set(DomainType(asset)),
      predicates = Map(
        SymbolName("inRange")  -> PredicateSig(List(asset)),
        SymbolName("matching") -> PredicateSig(List(asset)),
      ),
      constants = Map.empty,
      functions = Map.empty,
      literalValidators = Map.empty,
    )
    val dispatcher  = MapDispatcher(
      predicates = Map(
        SymbolName("inRange")  -> (args => args.head.extract[String].map(_ != "e0")),
        SymbolName("matching") -> (args => args.head.extract[String].map(matches.contains)),
      ),
      functions = Map.empty,
    )
    FolModel(modeCatalog, RuntimeModel(domains = Map(asset -> OrderedDomain.of(names)), dispatcher = dispatcher))
      .fold(e => fail(s"FolModel construction failed: $e"), identity)

  private def evaluateIn(text: String, model: FolModel, mode: EvaluationMode) =
    VagueQueryParser
      .parse(text)
      .flatMap(VagueSemantics.evaluateTyped(_, model, Map.empty, mode, HDRConfig.default))
      .fold(e => fail(s"evaluation failed: ${e.formatted}"), identity)

  test("e2e: an exact query evaluates every range element, and a sampled query fewer") {
    val names   = (1 to 200).map(i => f"e$i%03d").toList
    val model   = modeModel(names, names.take(100).toSet)
    val text    = "Q[~]^{1/2} x (inRange(x), matching(x))"
    val exact   = evaluateIn(text, model, EvaluationMode.Exact).result
    val sampled = evaluateIn(text, model, EvaluationMode.Sampled(SamplingParams.default)).result

    assertEquals(exact.domainSize, 200)
    assertEquals(exact.sampleSize, 200)
    assertEquals(exact.proportion, 0.5)
    assertEquals(exact.confidenceInterval, (0.5, 0.5))
    assertEquals(exact.estimate.mode, EvaluationMode.Exact)
    assertEquals(sampled.domainSize, 200)
    assert(sampled.sampleSize < 200, s"expected a sample, got ${sampled.sampleSize}")
    assertEquals(sampled.estimate.mode, EvaluationMode.Sampled(SamplingParams.default))
  }

  test("e2e: at most 1/3 with tolerance 0 is satisfied by a share of exactly 1/3") {
    val model  = modeModel(List("e1", "e2", "e3", "e4", "e5", "e6"), Set("e2", "e5"))
    val result = evaluateIn("Q[<=]^{1/3}[0.0] x (inRange(x), matching(x))", model, EvaluationMode.Exact).result

    assertEquals(result.satisfyingCount, 2)
    assertEquals(result.domainSize, 6)
    assert(result.satisfied, "2 of 6 is at most 1/3")
    assert(result.isSignificant)
    assertEquals(result.quantifier, Quantifier.mkAtMost(1, 3, 0.0))
  }

  test("e2e: at least 4/5 with tolerance 0.1 is satisfied by a share of exactly 7/10") {
    val names  = (1 to 10).map(i => s"e$i").toList
    val model  = modeModel(names, names.take(7).toSet)
    val result = evaluateIn("Q[>=]^{4/5}[0.1] x (inRange(x), matching(x))", model, EvaluationMode.Exact).result

    assertEquals(result.satisfyingCount, 7)
    assertEquals(result.domainSize, 10)
    assert(result.satisfied, "7 of 10 is at least 4/5 - 1/10")
    assert(result.isSignificant)
  }

  test("e2e: an empty range satisfies no quantifier, and its result is not significant") {
    val model  = modeModel(List("e0"), Set.empty)
    val result = evaluateIn("Q[<=]^{3/10}[0.0] x (inRange(x), matching(x))", model, EvaluationMode.Exact).result

    assertEquals(result.domainSize, 0)
    assert(!result.satisfied, "Definition 2 requires a range that holds an element")
    assert(!result.isSignificant)
    assertEquals(result.confidenceInterval, (0.0, 1.0))
  }

  test("e2e: a result lists its elements in the domain's order, whatever order they were declared in") {
    val model   = modeModel(List("e7", "e2", "e5", "e0", "e3", "e6", "e1", "e4"), Set("e6", "e1", "e4", "e0"))
    val output  = evaluateIn("Q[~]^{1/2} x (inRange(x), matching(x))", model, EvaluationMode.Exact)
    val formula = FOLParser.parse("matching(x)").fold(e => fail(s"parse failed: ${e.message}"), identity)

    def values(names: String*): Vector[Value] = names.toVector.map(Value(asset, _))

    assertEquals(output.rangeElements, values("e1", "e2", "e3", "e4", "e5", "e6", "e7"))
    assertEquals(output.satisfyingElements, values("e1", "e4", "e6"))
    assertEquals(
      VagueSemantics.satisfyingSet(formula, VariableText.of("x"), model),
      Right(values("e0", "e1", "e4", "e6")),
    )
  }

end VagueSemanticsTypedSpec
