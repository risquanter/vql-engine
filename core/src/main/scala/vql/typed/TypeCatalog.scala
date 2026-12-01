package vql.typed

import TypeDecl.*
import lexer.LiteralText
import vql.error.{DeclarationSite, LiteralKind, SymbolKind, TypeCatalogError}

case class FunctionSig(params: List[TypeId], returns: TypeId)

case class PredicateSig(params: List[TypeId])

/**
 * The validator of a literal sort: the kind of literal the sort takes, and the parser of its text.
 * The binder calls `parse` only for a literal of `kind` (ADR-026).
 * {{{
 * LiteralParser.asValidator[Long]                          // LiteralValidator(Numeral, …)
 * LiteralValidator(LiteralKind.Text, s => names.get(s))    // a sort of quoted names
 * }}}
 */
final case class LiteralValidator(kind: LiteralKind, parse: String => Option[Any])

/**
 * A validated type catalog.
 *
 * Construction always runs validation. Use [[TypeCatalog.apply]] for production code (returns
 * Either). Use [[TypeCatalog.unsafe]] in tests where the catalog is known-correct.
 *
 * A TypeCatalog value is guaranteed internally consistent: all type references in signatures
 * resolve to declared types, and no symbol name appears as both a function and a predicate.
 */
case class TypeCatalog private (
  types: Set[TypeDecl],
  constants: Map[LiteralText, TypeId],
  functions: Map[SymbolName, FunctionSig],
  predicates: Map[SymbolName, PredicateSig],
  literalValidators: Map[TypeId, LiteralValidator]):
  /** All declared type IDs, regardless of role. */
  def typeIds: Set[TypeId] = types.map(_.typeId)

  /**
   * Types that are first-class entities requiring a registered domain in [[RuntimeModel]]. Derived
   * from the [[DomainType]] tags in [[types]]. Validated by [[RuntimeModel.validateAgainst]] to
   * enforce domain coverage. See ADR-014.
   */
  def domainTypes: Set[TypeId] = types.collect { case DomainType(typeId) => typeId }

  /**
   * Functions whose declared return sort is a domain type. A consumer whose targeting fragment
   * admits exactly these applications passes this set to `Fragment.Targeting` and writes no list of
   * names.
   */
  def domainReturningFunctions: Set[SymbolName] =
    functions.collect { case (sym, sig) if domainTypes.contains(sig.returns) => sym }.toSet

end TypeCatalog

object TypeCatalog:

  /**
   * Validate and construct. Returns Left if any type reference is undeclared or any symbol name
   * collides between functions and predicates. The errors come by kind of declaration, each kind
   * sorted by name, and the name collisions last.
   *
   * @param types
   *   The type declarations. Use [[DomainType]] for types that can be quantified over and
   *   [[ValueType]] for scalar / computed types. See ADR-014.
   */
  def apply(
    types: Set[TypeDecl],
    constants: Map[LiteralText, TypeId] = Map.empty,
    functions: Map[SymbolName, FunctionSig] = Map.empty,
    predicates: Map[SymbolName, PredicateSig] = Map.empty,
    literalValidators: Map[TypeId, LiteralValidator] = Map.empty,
  ): Either[List[TypeCatalogError], TypeCatalog] =
    collectErrors(types, constants, functions, predicates, literalValidators) match
      case Nil    => Right(new TypeCatalog(types, constants, functions, predicates, literalValidators))
      case errors => Left(errors)

  /**
   * Construct without returning Either. Throws [[IllegalArgumentException]] if validation fails,
   * and the exception's text holds each error's sentence. Use only in tests or application startup
   * where a catalog inconsistency is a programming error, not a user error.
   *
   * @param types
   *   See [[apply]] for semantics.
   */
  def unsafe(
    types: Set[TypeDecl],
    constants: Map[LiteralText, TypeId] = Map.empty,
    functions: Map[SymbolName, FunctionSig] = Map.empty,
    predicates: Map[SymbolName, PredicateSig] = Map.empty,
    literalValidators: Map[TypeId, LiteralValidator] = Map.empty,
  ): TypeCatalog =
    apply(types, constants, functions, predicates, literalValidators)
      .fold(
        errors =>
          throw IllegalArgumentException(
            s"Invalid TypeCatalog: ${errors.map(_.message).mkString("; ")}"
          ),
        identity,
      )

  private def collectErrors(
    types: Set[TypeDecl],
    constants: Map[LiteralText, TypeId],
    functions: Map[SymbolName, FunctionSig],
    predicates: Map[SymbolName, PredicateSig],
    literalValidators: Map[TypeId, LiteralValidator],
  ): List[TypeCatalogError] =
    val typeIds      = types.map(_.typeId)
    val unknownTypes = List.newBuilder[TypeCatalogError]

    constants.toList.sortBy(_._1.value).foreach { (key, s) =>
      if !typeIds.contains(s) then
        unknownTypes += TypeCatalogError.UnknownType(s, DeclarationSite.Constant(key))
    }

    functions.toList.sortBy(_._1.value).foreach { (sym, sig) =>
      sig.params.zipWithIndex.foreach { (s, i) =>
        if !typeIds.contains(s) then
          unknownTypes += TypeCatalogError.UnknownType(
            s,
            DeclarationSite.Parameter(sym, SymbolKind.Function, i),
          )
      }
      if !typeIds.contains(sig.returns) then
        unknownTypes += TypeCatalogError.UnknownType(
          sig.returns,
          DeclarationSite.FunctionReturn(sym),
        )
    }

    predicates.toList.sortBy(_._1.value).foreach { (sym, sig) =>
      sig.params.zipWithIndex.foreach { (s, i) =>
        if !typeIds.contains(s) then
          unknownTypes += TypeCatalogError.UnknownType(
            s,
            DeclarationSite.Parameter(sym, SymbolKind.Predicate, i),
          )
      }
    }

    literalValidators.keys.toList.sortBy(_.value).foreach { s =>
      if !typeIds.contains(s) then
        unknownTypes += TypeCatalogError.UnknownType(s, DeclarationSite.LiteralValidator)
    }

    val collisions =
      functions.keySet
        .intersect(predicates.keySet)
        .toList
        .sortBy(_.value)
        .map(TypeCatalogError.NameCollision(_))

    unknownTypes.result() ++ collisions

  end collectErrors

end TypeCatalog
