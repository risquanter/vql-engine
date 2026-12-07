package lexer

import util.StringUtil

/** The lengths the text types hold. Both numbers are chosen by this library. */
object TokenText:

  /** The most characters a word or a quoted literal's content holds. */
  val MaxLength: Int = 64

  /** The most characters a joined decimal holds: two words and the dot between them. */
  val MaxDecimalLength: Int = 2 * MaxLength + 1

/**
 * The text of a word token: one or more `StringUtil.alphanumeric` characters, at most
 * `TokenText.MaxLength` of them.
 */
opaque type WordText = String

object WordText:

  /** Whether `value` is text a `WordText` holds. */
  private[lexer] def admits(value: String): Boolean =
    value.nonEmpty && value.length <= TokenText.MaxLength && value.forall(StringUtil.alphanumeric)

  def apply(value: String): WordText =
    require(admits(value), s"WordText must be an alphanumeric run of 1 to ${TokenText.MaxLength} characters")
    value

  extension (text: WordText) def value: String = text

/**
 * The text of a merged decimal token: digits, `.`, digits, where each run of digits is a word of
 * at most `TokenText.MaxLength` characters.
 */
opaque type DecimalText = String

object DecimalText:

  /**
   * Whether `value` is text a `DecimalText` holds. The total length is tested first, so no longer
   * text reaches the pattern match.
   */
  private[lexer] def admits(value: String): Boolean =
    value.length <= TokenText.MaxDecimalLength && StringUtil.isDecimalLiteral(value) &&
      value.split('.').forall(WordText.admits)

  def apply(value: String): DecimalText =
    require(
      admits(value),
      s"DecimalText must be digits.digits with at most ${TokenText.MaxLength} digits on each side",
    )
    value

  extension (text: DecimalText) def value: String = text

/**
 * The text of a literal: a quoted literal's content, or a numeral. Zero or more characters of the
 * literal alphabet, at most `TokenText.MaxDecimalLength` of them, which is the longest numeral.
 */
opaque type LiteralText = String

object LiteralText:

  /** Whether `value` stays within the literal alphabet and within `TokenText.MaxDecimalLength`. */
  def admits(value: String): Boolean =
    value.length <= TokenText.MaxDecimalLength && value.forall(Lexer.literalChars)

  def apply(value: String): LiteralText =
    require(
      admits(value),
      s"LiteralText must stay within the literal alphabet and ${TokenText.MaxDecimalLength} characters",
    )
    value

  extension (text: LiteralText) def value: String = text

/** The name of a variable: the text of a `Token.Word`. */
enum VariableText:
  case Word(text: WordText)
  case Decimal(text: DecimalText)

  def value: String = this match
    case Word(text)    => text.value
    case Decimal(text) => text.value

object VariableText:

  /** Whether `name` is text a `Token.Word` can hold: a decimal or a word, each within its length. */
  def admits(name: String): Boolean =
    DecimalText.admits(name) || WordText.admits(name)

  /** Throws `IllegalArgumentException` unless `admits(name)`. */
  def of(name: String): VariableText =
    if StringUtil.isDecimalLiteral(name) then Decimal(DecimalText(name))
    else Word(WordText(name))

/**
 * The name of a predicate or function: the text of a `Token.Word`, or an operator.
 *
 * {{{
 * SymbolText.of("<")      // Operator(GrammarSymbol.Less)
 * SymbolText.of("large")  // Word(WordText("large"))
 * }}}
 */
enum SymbolText:
  case Word(text: WordText)
  case Decimal(text: DecimalText)
  case Operator(symbol: GrammarSymbol)

  def value: String = this match
    case Word(text)       => text.value
    case Decimal(text)    => text.value
    case Operator(symbol) => symbol.text

object SymbolText:

  /** The relations `FOLAtomParser.parseInfixAtom` names an atom by. */
  val predicateOperators: Set[GrammarSymbol] = Set(
    GrammarSymbol.Equal,
    GrammarSymbol.Less,
    GrammarSymbol.LessEqual,
    GrammarSymbol.Greater,
    GrammarSymbol.GreaterEqual,
  )

  /** The operators `TermParser` names a function application by. */
  val functionOperators: Set[GrammarSymbol] = Set(
    GrammarSymbol.Cons,
    GrammarSymbol.Plus,
    GrammarSymbol.Minus,
    GrammarSymbol.Times,
    GrammarSymbol.Divide,
    GrammarSymbol.Power,
  )

  /** Whether `name` is a word, a decimal, or one of `=`, `<`, `<=`, `>`, `>=`. */
  def admitsPredicate(name: String): Boolean =
    VariableText.admits(name) || GrammarSymbol.fromText(name).exists(predicateOperators)

  /** Whether `name` is a word, a decimal, or one of `+`, `-`, `*`, `/`, `^`, `::`. */
  def admitsFunction(name: String): Boolean =
    VariableText.admits(name) || GrammarSymbol.fromText(name).exists(functionOperators)

  /**
   * Reads a predicate or function name. Throws `IllegalArgumentException` unless
   * `admitsPredicate(name)` or `admitsFunction(name)`.
   */
  def of(name: String): SymbolText =
    GrammarSymbol.fromText(name) match
      case Some(symbol) if predicateOperators(symbol) || functionOperators(symbol) =>
        Operator(symbol)
      case _                                                                     =>
        VariableText.of(name) match
          case VariableText.Word(text)    => Word(text)
          case VariableText.Decimal(text) => Decimal(text)
