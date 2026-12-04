package lexer

/** Why `Lexer.lex` refused its input. */
enum LexFailure:
  case UnterminatedLiteral
  case NewlineInLiteral
  case RefusedLiteralCharacter

  /** A word or a quoted literal holds more than `limit` characters. */
  case TokenTooLong(limit: Int)

  def message: String = this match
    case UnterminatedLiteral     => "Unterminated string literal: missing closing '\"'"
    case NewlineInLiteral        => "Unterminated string literal: newline before closing '\"'"
    case RefusedLiteralCharacter => "String literal holds a character outside its alphabet"
    case TokenTooLong(limit)     => s"A word or a quoted literal holds more than $limit characters"
