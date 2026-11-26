package vql.typed

import lexer.{LiteralText, SymbolText, VariableText}
import logic.{FOL, Formula, Term}
import vql.error.{LiteralKind, MismatchSite, SymbolKind, TypeCheckError}
import vql.logic.ParsedQuery

object QueryBinder:

  private type Env = Map[String, TypeId]

  def bind(query: ParsedQuery, catalog: TypeCatalog): Either[List[TypeCheckError], BoundQuery] =
    for
      rangeResult <- bindFormula(query.range, Map.empty, catalog)
      (boundRange, envAfterRange) = rangeResult
      quantifiedVarSort <- envAfterRange
        .get(query.variable)
        .toRight(List(TypeCheckError.UnconstrainedVar(VariableText.of(query.variable))))
      _                 <- Either.cond(
                             catalog.domainTypes.contains(quantifiedVarSort),
                             (),
                             List(TypeCheckError.TypeNotQuantifiable(quantifiedVarSort)),
                           )
      scopeResult       <- bindFormula(query.scope, envAfterRange, catalog)
      (boundScope, envAfterScope) = scopeResult
      boundAnswers <- bindAnswerVars(query.answerVars, envAfterScope)
    yield BoundQuery(
      quantifier = query.quantifier,
      variable = BoundVar(query.variable, quantifiedVarSort),
      range = boundRange,
      scope = boundScope,
      answerVars = boundAnswers,
    )

  /**
   * Bind a bare formula for the satisfying-set entry point (ADR-017 §6).
   *
   * The formula is bound from an empty environment; the result is valid only when its free
   * variables are exactly `variable`, and that variable's inferred sort is a domain type. Failure
   * modes, in order: the variable is absent from the formula ([[TypeCheckError.UnconstrainedVar]]);
   * some other free variable appears ([[TypeCheckError.UnexpectedFreeVar]]); the inferred sort is a
   * value type ([[TypeCheckError.TypeNotQuantifiable]]). Throws `IllegalArgumentException` when
   * `variable` is a name no query text can produce.
   */
  def bindSatisfyingFormula(
    formula: Formula[FOL],
    variable: String,
    catalog: TypeCatalog,
  ): Either[List[TypeCheckError], (BoundFormula, BoundVar)] =
    require(VariableText.admits(variable), "A variable name must be a word or a decimal")
    for
      result <- bindFormula(formula, Map.empty, catalog)
      (bound, env) = result
      sort <- env.get(variable).toRight(List(TypeCheckError.UnconstrainedVar(VariableText.of(variable))))
      _    <- (env.keySet - variable).toList match
        case Nil    => Right(())
        case extras => Left(extras.map(extra => TypeCheckError.UnexpectedFreeVar(VariableText.of(extra))))
      _    <- Either.cond(catalog.domainTypes.contains(sort), (), List(TypeCheckError.TypeNotQuantifiable(sort)))
    yield (bound, BoundVar(variable, sort))

  private def bindAnswerVars(names: List[String], env: Env): Either[List[TypeCheckError], List[
    BoundVar
  ]] =
    names.foldLeft[Either[List[TypeCheckError], List[BoundVar]]](Right(Nil)) { (acc, name) =>
      for
        xs <- acc
        s  <- env.get(name).toRight(List(TypeCheckError.UnboundAnswerVar(VariableText.of(name))))
      yield xs :+ BoundVar(name, s)
    }

  private def bindFormula(formula: Formula[FOL], env: Env, catalog: TypeCatalog): Either[List[
    TypeCheckError
  ], (BoundFormula, Env)] =
    formula match
      case Formula.True         => Right((BoundFormula.True, env))
      case Formula.False        => Right((BoundFormula.False, env))
      case Formula.Atom(a)      =>
        bindAtom(a, env, catalog).map((atom, newEnv) => (BoundFormula.Atom(atom), newEnv))
      case Formula.Not(p)       =>
        bindFormula(p, env, catalog).map((bp, e) => (BoundFormula.Not(bp), e))
      case Formula.And(p, q)    => bindBinary(p, q, env, catalog, BoundFormula.And.apply)
      case Formula.Or(p, q)     => bindBinary(p, q, env, catalog, BoundFormula.Or.apply)
      case Formula.Imp(p, q)    => bindBinary(p, q, env, catalog, BoundFormula.Imp.apply)
      case Formula.Iff(p, q)    => bindBinary(p, q, env, catalog, BoundFormula.Iff.apply)
      case Formula.Forall(x, p) => bindQuantified(x, p, env, catalog, BoundFormula.Forall.apply)
      case Formula.Exists(x, p) => bindQuantified(x, p, env, catalog, BoundFormula.Exists.apply)

  /**
   * Accumulating product over the error channel (ADR-020): evaluates BOTH sides and, on any
   * failure, concatenates their errors left-to-right. Use only where the two computations take the
   * same input independently; a `for` comprehension is correct wherever one's input depends on the
   * other's output (the environment threads), because running the second against a failed first's
   * incomplete environment manufactures cascade errors. `eb` is strict — a by-name argument would
   * re-introduce short-circuiting.
   */
  private def both[A, B](
    ea: Either[List[TypeCheckError], A],
    eb: Either[List[TypeCheckError], B],
  ): Either[List[TypeCheckError], (A, B)] =
    (ea, eb) match
      case (Right(a), Right(b)) => Right((a, b))
      case (Left(e1), Left(e2)) => Left(e1 ++ e2)
      case (Left(e1), Right(_)) => Left(e1)
      case (Right(_), Left(e2)) => Left(e2)

  private def bindBinary(
    p: Formula[FOL],
    q: Formula[FOL],
    env: Env,
    catalog: TypeCatalog,
    mk: (BoundFormula, BoundFormula) => BoundFormula,
  ): Either[List[TypeCheckError], (BoundFormula, Env)] =
    // Both sides bind against the same `env`, so they are independent inputs and
    // accumulate (ADR-020). `mergeEnvs` runs only when both succeed.
    both(bindFormula(p, env, catalog), bindFormula(q, env, catalog)).flatMap {
      case ((boundP, leftEnv), (boundQ, rightEnv)) =>
        mergeEnvs(leftEnv, rightEnv).map(mergedEnv => (mk(boundP, boundQ), mergedEnv))
    }

  private def bindQuantified(
    name: String,
    body: Formula[FOL],
    env: Env,
    catalog: TypeCatalog,
    mk: (BoundVar, BoundFormula) => BoundFormula,
  ): Either[List[TypeCheckError], (BoundFormula, Env)] =
    val scopedEnv = env - name
    bindFormula(body, scopedEnv, catalog).flatMap {
      case (boundBody, envAfterBody) =>
        envAfterBody.get(name) match
          case None                                              => Left(List(TypeCheckError.UnconstrainedVar(VariableText.of(name))))
          case Some(sort) if !catalog.domainTypes.contains(sort) => Left(List(TypeCheckError.TypeNotQuantifiable(sort)))
          case Some(sort)                                        =>
            val escaped     = envAfterBody - name
            val outerMerged = env ++ escaped
            Right((mk(BoundVar(name, sort), boundBody), outerMerged))
    }

  end bindQuantified

  private def bindAtom(atom: FOL, env: Env, catalog: TypeCatalog): Either[List[
    TypeCheckError
  ], (BoundAtom, Env)] =
    val symbol = SymbolName(atom.predicate)
    catalog.predicates.get(symbol) match
      case None                                                => Left(List(TypeCheckError.UnknownPredicate(SymbolText.of(atom.predicate))))
      case Some(sig) if sig.params.length != atom.terms.length =>
        Left(
          List(
            TypeCheckError.ArityMismatch(
              SymbolText.of(atom.predicate),
              SymbolKind.Predicate,
              sig.params.length,
              atom.terms.length,
            )
          )
        )
      case Some(sig)                                           =>
        bindTermsExpected(atom.terms, sig.params, env, catalog).map {
          case (args, newEnv) =>
            (BoundAtom(symbol, args), newEnv)
        }

  end bindAtom

  private def bindTermsExpected(
    terms: List[Term],
    expected: List[TypeId],
    env: Env,
    catalog: TypeCatalog,
  ): Either[List[TypeCheckError], (List[BoundTerm], Env)] =
    val zipped = terms.zip(expected)
    zipped.foldLeft[Either[List[TypeCheckError], (List[BoundTerm], Env)]](Right((Nil, env))) {
      case (acc, (term, sort)) =>
        for
          state <- acc
          bound <- bindTermExpected(term, sort, state._2, catalog)
        yield (state._1 :+ bound._1, bound._2)
    }

  private def bindTermExpected(
    term: Term,
    expected: TypeId,
    env: Env,
    catalog: TypeCatalog,
  ): Either[List[TypeCheckError], (BoundTerm, Env)] =
    term match
      case Term.Var(name) =>
        env.get(name) match
          case None                               =>
            val newEnv = env + (name -> expected)
            Right((BoundTerm.VarRef(BoundVar(name, expected)), newEnv))
          case Some(actual) if actual == expected =>
            Right((BoundTerm.VarRef(BoundVar(name, actual)), env))
          case Some(actual)                       =>
            Left(List(TypeCheckError.TypeMismatch(expected, actual, MismatchSite.Variable(VariableText.of(name)))))

      case Term.Const(name) =>
        catalog.constants.get(name) match
          case Some(actual) if actual == expected =>
            // Named constant: resolved by the model at eval time.
            Right((BoundTerm.ConstRef(name, expected), env))
          case Some(actual)                       =>
            Left(List(TypeCheckError.TypeMismatch(expected, actual, MismatchSite.Constant(LiteralText(name)))))
          case None                               =>
            bindLiteral(name, LiteralKind.Text, expected, env, catalog)

      case Term.Numeral(text) =>
        // A number names no constant, so it goes straight to the sort's validator.
        bindLiteral(text, LiteralKind.Numeral, expected, env, catalog)

      case Term.Fn(name, args) =>
        val symbol = SymbolName(name)
        catalog.functions.get(symbol) match
          case None                                          => Left(List(TypeCheckError.UnknownFunction(SymbolText.of(name))))
          case Some(sig) if sig.params.length != args.length =>
            Left(
              List(
                TypeCheckError
                  .ArityMismatch(SymbolText.of(name), SymbolKind.Function, sig.params.length, args.length)
              )
            )
          case Some(sig)                                     =>
            for
              boundArgs <- bindTermsExpected(args, sig.params, env, catalog)
              _         <- Either.cond(
                             sig.returns == expected,
                             (),
                             List(
                               TypeCheckError
                                 .TypeMismatch(expected, sig.returns, MismatchSite.FunctionReturn(SymbolText.of(name)))
                             ),
                           )
            yield (BoundTerm.FnApp(symbol, boundArgs._1, sig.returns), boundArgs._2)
        end match

  /**
   * A literal of kind `written` at a position of sort `expected`, through that sort's validator. A
   * validator of the other kind is not called (ADR-026).
   *
   * {{{
   * // Loss takes numerals
   * bindLiteral("5000000", LiteralKind.Text, loss, env, catalog)
   * // Left(List(LiteralKindMismatch(loss, LiteralKind.Numeral, LiteralText("5000000"))))
   * }}}
   */
  private def bindLiteral(
    text: String,
    written: LiteralKind,
    expected: TypeId,
    env: Env,
    catalog: TypeCatalog,
  ): Either[List[TypeCheckError], (BoundTerm, Env)] =
    catalog.literalValidators.get(expected) match
      case None                                              =>
        Left(List(TypeCheckError.UnknownConstantOrLiteral(LiteralText(text))))
      case Some(validator) if validator.kind != written      =>
        Left(List(TypeCheckError.LiteralKindMismatch(expected, validator.kind, LiteralText(text))))
      case Some(validator)                                   =>
        validator
          .parse(text)
          .map(raw => (BoundTerm.LiteralRef(text, expected, raw), env))
          .toRight(List(TypeCheckError.UnparseableConstant(LiteralText(text), expected, LiteralText(text))))

  /**
   * Both sides already type-checked; a key is judged against the same `(left, right)` pair, so
   * every conflicting variable accumulates (ADR-020). Keys are sorted for a deterministic error
   * order across platforms.
   */
  private def mergeEnvs(left: Env, right: Env): Either[List[TypeCheckError], Env] =
    val keys      = (left.keySet union right.keySet).toList.sorted
    val conflicts = keys.collect {
      case k if left.get(k).exists(a => right.get(k).exists(_ != a)) =>
        TypeCheckError.ConflictingTypes(VariableText.of(k), left(k), right(k))
    }
    conflicts match
      case Nil => Right(keys.map(k => k -> left.getOrElse(k, right(k))).toMap)
      case cs  => Left(cs)

end QueryBinder
