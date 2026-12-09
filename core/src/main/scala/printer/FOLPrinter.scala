package printer

import lexer.SymbolText
import logic.{FOL, Formula, Term}
import printer.PrinterUtil.*
import util.StringUtil.{numeric, symbolic}

/**
 * Pretty printer for FOL formulas and terms
 *
 * Ports `print_term`, `print_fargs`, `print_infix_term` and `print_atom` from fol.ml, and
 * `print_formula` and `strip_quant` from formulas.ml. Each function below names the one it
 * implements.
 *
 * Where this printer departs from the OCaml:
 *   - It returns a `String`. The OCaml writes to the `Format` boxes (`open_box`, `print_break`),
 *     which lay a formula out over several lines. This printer writes one line.
 *   - A function with no arguments prints `f()`, where `print_fargs` prints `f`.
 *   - A numeral prints bare and a constant between quotes (ADR-026). The OCaml has neither case.
 *   - `~` is followed by a space before an operand that begins with a symbolic character.
 *   - A quantifier whose last variable is named by digits brackets a body that begins with a digit.
 *   - The precedence numbers of terms are 1 to 7, where the OCaml uses 14 to 24 in the same order.
 *
 * The second to fifth make the round trip hold: `FOLParser.parse(print(f)) == Right(f)` for every
 * `f` that `FOLParser.parse` returns.
 */
object FOLPrinter:

  // ==================== Term Printing ====================

  /**
   * Print a term as a string
   *
   * OCaml implementation (fol.ml):
   *   let rec print_term prec fm =
   *     match fm with
   *       Var x -> print_string x
   *     | Fn("^",[tm1;tm2]) -> print_infix_term true prec 24 "^" tm1 tm2
   *     | Fn("/",[tm1;tm2]) -> print_infix_term true prec 22 " /" tm1 tm2
   *     | Fn("*",[tm1;tm2]) -> print_infix_term false prec 20 " *" tm1 tm2
   *     | Fn("-",[tm1;tm2]) -> print_infix_term true prec 18 " -" tm1 tm2
   *     | Fn("+",[tm1;tm2]) -> print_infix_term false prec 16 " +" tm1 tm2
   *     | Fn("::",[tm1;tm2]) -> print_infix_term false prec 14 "::" tm1 tm2
   *     | Fn(f,args) -> print_fargs f args
   *
   *   and print_fargs f args =
   *     print_string f;
   *     if args = [] then () else
   *      (print_string "(";
   *       open_box 0;
   *       print_term 0 (hd args); print_break 0 0;
   *       do_list (fun t -> print_string ","; print_break 0 0; print_term 0 t)
   *               (tl args);
   *       close_box();
   *       print_string ")")
   *
   * The six infix arms are one guarded arm here, and [[infixPrec]] and [[leftAssocOps]] hold the
   * precedence and the `isleft` flag each OCaml arm passes.
   *
   * Scala departures: a nullary application prints its brackets, because `TermParser` reads a bare
   * word as a variable or a constant; a numeral prints bare and a constant between quotes, since
   * the literal alphabet holds no `"`. The OCaml has no case for either.
   *
   * Examples:
   *   Var("x") => "x"
   *   Numeral("42") => "42"
   *   Const("IT Risk") => "\"IT Risk\""
   *   Fn("f", []) => "f()"
   *   Fn("f", [Var("x")]) => "f(x)"
   *   Fn("f", [Var("x"), Var("y")]) => "f(x, y)"
   *   Fn("+", [Var("x"), Fn("*", [Var("y"), Var("z")])]) => "x + y * z"
   *
   * @param tm The term to print
   * @param prec Current precedence level (for parenthesization)
   * @return String representation
   */
  def printTerm(tm: Term, prec: Int): String =
    tm match
      case Term.Var(x)      => x
      case Term.Numeral(n)  => n
      case Term.Const(c)    => s"\"$c\""
      case Term.Fn(f, Nil)  => s"$f()"
      case Term.Fn(f, List(left, right)) if isInfixOp(f) =>
        printInfixTerm(f, left, right, prec)
      case Term.Fn(f, args) =>
        // Function application: f(arg1, arg2, ...)
        s"$f(${args.map(printTerm(_, 0)).mkString(", ")})"

  /** Infix operators for terms: the operators `TermParser` names a function application by. */
  private val termInfixOps: Set[String] = SymbolText.functionOperators.map(_.text)

  /** Check if a function name is an infix operator */
  private def isInfixOp(f: String): Boolean =
    PrinterUtil.isInfixOp(f, termInfixOps)

  /**
   * The parser's six levels, lowest first, and application above them. The order is the one of
   * `print_term`'s precedences in fol.ml: `::` 14, `+` 16, `-` 18, `*` 20, `/` 22, `^` 24.
   *
   * Matches `TermParser.parseTerm`:
   *   1. :: (right assoc)
   *   2. + (right assoc)
   *   3. - (left assoc)
   *   4. * (right assoc)
   *   5. / (left assoc)
   *   6. ^ (left assoc)
   *   7. Function application (highest)
   */
  private def infixPrec(op: String): Int =
    op match
      case "::" => 1
      case "+"  => 2
      case "-"  => 3
      case "*"  => 4
      case "/"  => 5
      case "^"  => 6
      case _    => 7

  /**
   * The operators `TermParser` builds with `parseLeftInfix`: the ones `print_term` in fol.ml passes
   * to `print_infix_term` with `isleft` true.
   */
  private val leftAssocOps: Set[String] = Set("-", "/", "^")

  /**
   * Print an infix term with proper precedence and parentheses
   *
   * OCaml implementation (fol.ml):
   *   and print_infix_term isleft oldprec newprec sym p q =
   *     if oldprec > newprec then (print_string "("; open_box 0) else ();
   *     print_term (if isleft then newprec else newprec+1) p;
   *     print_string sym;
   *     print_break (if String.sub sym 0 1 = " " then 1 else 0) 0;
   *     print_term (if isleft then newprec+1 else newprec) q;
   *     if oldprec > newprec then (close_box(); print_string ")") else ();;
   *
   * `PrinterUtil.printBinaryInfix` holds the body, with `rightAssoc` for `not isleft`. It puts one
   * space on each side of every operator, where the OCaml puts none around `^` and `::`.
   */
  private def printInfixTerm(
    op: String,
    left: Term,
    right: Term,
    prec: Int,
  ): String =
    val opPrec     = infixPrec(op)
    val rightAssoc = !leftAssocOps.contains(op)
    printBinaryInfix(
      opPrec,
      op,
      leftPrec => printTerm(left, leftPrec),
      rightPrec => printTerm(right, rightPrec),
      prec,
      rightAssoc,
    )

  end printInfixTerm

  // ==================== FOL Atom Printing ====================

  /**
   * Print a FOL atom (predicate or infix relation)
   *
   * OCaml implementation (fol.ml):
   *   let print_atom prec (R(p,args)) =
   *     if mem p ["="; "<"; "<="; ">"; ">="] & length args = 2
   *     then print_infix_term false 12 12 (" "^p) (el 0 args) (el 1 args)
   *     else print_fargs p args;;
   *
   * Examples: FOL("P", [Var("x")]) => "P(x)" FOL("=", [Var("x"), Var("y")]) => "x = y" FOL("<",
   * [Var("x"), Fn("+", [Var("y"), Numeral(1)])]) => "x < y + 1"
   */
  def printAtom(atom: FOL): String =
    val FOL(pred, args) = atom
    args match
      case List(left, right) if isInfixRel(pred) => s"${printTerm(left, 0)} $pred ${printTerm(right, 0)}"
      case Nil                                   => pred
      case _                                     => s"$pred(${args.map(printTerm(_, 0)).mkString(", ")})"

  /** Infix relations for formulas: the relations `FOLAtomParser.parseInfixAtom` names an atom by. */
  private val formulaInfixRels: Set[String] = SymbolText.predicateOperators.map(_.text)

  /** Check if a predicate is an infix relation */
  private def isInfixRel(pred: String): Boolean =
    PrinterUtil.isInfixOp(pred, formulaInfixRels)

  // ==================== Formula Printing ====================

  /**
   * Print a FOL formula with proper precedence
   *
   * OCaml implementation (formulas.ml):
   *   let rec print_formula pr fm =
   *     match fm with
   *       False -> print_string "false"
   *     | True -> print_string "true"
   *     | Atom(pargs) -> pfn pr pargs
   *     | Not(p) -> bracket (pr > 10) 1 (print_prefix 10) "~" p
   *     | And(p,q) -> bracket (pr > 8) 0 (print_infix 8 "/\\") p q
   *     | Or(p,q) ->  bracket (pr > 6) 0 (print_infix  6 "\\/") p q
   *     | Imp(p,q) ->  bracket (pr > 4) 0 (print_infix 4 "==>") p q
   *     | Iff(p,q) ->  bracket (pr > 2) 0 (print_infix 2 "<=>") p q
   *     | Forall(x,p) -> bracket (pr > 0) 2 print_qnt "forall" (strip_quant fm)
   *     | Exists(x,p) -> bracket (pr > 0) 2 print_qnt "exists" (strip_quant fm)
   *
   * The OCaml is generic in the atom printer `pfn`. This port fixes it to [[printAtom]].
   * `PrinterUtil.parenthesize` is `bracket`'s test.
   *
   * Precedence levels (higher = binds tighter):
   * 0. Quantifiers (lowest)
   * 2. <=> (iff)
   * 4. ==> (imp)
   * 6. \/ (or)
   * 8. /\ (and)
   * 10. ~ (not)
   * 11. Atoms (highest)
   *
   * @param fm Formula to print
   * @param prec Current precedence level
   * @return String representation
   */
  def printFormula(fm: Formula[FOL], prec: Int): String =
    fm match
      case Formula.False        => "false"
      case Formula.True         => "true"
      case Formula.Atom(atom)   => printAtom(atom)
      case Formula.Not(p)       =>
        printPrefix(10, "~", p, prec)
      case Formula.And(p, q)    =>
        printInfix(8, "/\\", p, q, prec)
      case Formula.Or(p, q)     =>
        printInfix(6, "\\/", p, q, prec)
      case Formula.Imp(p, q)    =>
        printInfix(4, "==>", p, q, prec)
      case Formula.Iff(p, q)    =>
        printInfix(2, "<=>", p, q, prec)
      case Formula.Forall(x, p) =>
        printQuantifier("forall", x, p, prec)
      case Formula.Exists(x, p) =>
        printQuantifier("exists", x, p, prec)

  /**
   * `op`, then the operand, with one space between them when the operand's text begins with a
   * symbolic character, which the lexer would otherwise read as part of `op`.
   *
   * OCaml implementation (formulas.ml):
   *   and print_prefix newpr sym p =
   *    print_string sym; print_formula (newpr+1) p
   *
   * Scala departures: the space, which the OCaml never prints, and the operand's precedence, which
   * is `opPrec` where the OCaml passes `newpr+1`, so `~ ~p` prints without brackets.
   *
   * {{{
   * printPrefix(10, "~", Formula.Not(p), 0)   // ~ ~p
   * printPrefix(10, "~", p, 0)                // ~p
   * }}}
   */
  private def printPrefix(
    opPrec: Int,
    op: String,
    p: Formula[FOL],
    prec: Int,
  ): String =
    val operand   = printFormula(p, opPrec)
    val separator = if operand.headOption.exists(symbolic) then " " else ""
    parenthesize(opPrec, prec, s"$op$separator$operand")

  /**
   * Print an infix binary operator
   *
   * OCaml implementation (formulas.ml):
   *   and print_infix newpr sym p q =
   *     print_formula (newpr+1) p;
   *     print_string(" "^sym); print_space();
   *     print_formula newpr q in
   *
   * For RIGHT-associative operators (==>, <=>, \/, /\), we need to:
   *   - Print left side with HIGHER precedence (to force parens if needed)
   *   - Print right side with SAME precedence (allows right-associativity)
   *
   * This ensures: (P ==> Q) ==> R prints with parens But: P ==> (Q ==> R) prints without inner
   * parens as: P ==> Q ==> R
   */
  private def printInfix(
    opPrec: Int,
    op: String,
    left: Formula[FOL],
    right: Formula[FOL],
    prec: Int,
  ): String =
    // All formula operators are right-associative
    printBinaryInfix(
      opPrec,
      op,
      leftPrec => printFormula(left, leftPrec),
      rightPrec => printFormula(right, rightPrec),
      prec,
      rightAssoc = true,
    )

  /**
   * Print a quantified formula
   *
   * OCaml implementation (formulas.ml):
   *   and print_qnt qname (bvs,bod) =
   *     print_string qname;
   *     do_list (fun v -> print_string " "; print_string v) bvs;
   *     print_string "."; print_space(); open_box 0;
   *     print_formula 0 bod;
   *     close_box()
   *
   * Examples: Forall("x", Atom(P(x))) => "forall x. P(x)" Exists("y", x < y) => "exists y. x < y"
   *
   * Multiple quantifiers of same type are grouped: Forall("x", Forall("y", ...)) => "forall x y.
   * ..."
   */
  private def printQuantifier(
    quant: String,
    x: String,
    body: Formula[FOL],
    prec: Int,
  ): String =
    // Collect consecutive quantifiers of same type
    val (vars, innerBody) = collectQuantifiers(quant, x, body)
    val bodyText          = printFormula(innerBody, 0)
    // The lexer joins `digits`, `.`, `digits` into one numeral, so a body that begins with a digit
    // after a variable named by digits is bracketed, which the parser reads back as the same body.
    val separatedBody     =
      if vars.last.forall(numeric) && bodyText.headOption.exists(numeric) then s"($bodyText)" else bodyText
    parenthesize(0, prec, s"$quant ${vars.mkString(" ")}. $separatedBody")

  /**
   * Collect consecutive quantifiers of the same type
   *
   * OCaml implementation (formulas.ml):
   *   let rec strip_quant fm =
   *     match fm with
   *       Forall(x,(Forall(y,p) as yp)) | Exists(x,(Exists(y,p) as yp)) ->
   *           let xs,q = strip_quant yp in x::xs,q
   *     |  Forall(x,p) | Exists(x,p) -> [x],p
   *     | _ -> [],fm;;
   *
   * This port takes the quantifier's name and its first variable as arguments, where the OCaml
   * matches on the whole formula.
   *
   * Converts: forall x. forall y. forall z. P(x,y,z) Into: (List("x", "y", "z"), P(x,y,z))
   */
  private def collectQuantifiers(
    quant: String,
    firstVar: String,
    body: Formula[FOL],
  ): (List[String], Formula[FOL]) =
    (quant, body) match
      case ("forall", Formula.Forall(x, p)) =>
        val (vars, innerBody) = collectQuantifiers(quant, x, p)
        (firstVar :: vars, innerBody)
      case ("exists", Formula.Exists(x, p)) =>
        val (vars, innerBody) = collectQuantifiers(quant, x, p)
        (firstVar :: vars, innerBody)
      case _                                =>
        (List(firstVar), body)

  // ==================== Convenience Methods ====================

  /** A formula as text, at the outermost precedence. */
  def print(fm: Formula[FOL]): String = printFormula(fm, 0)

  /** A term as text, at the outermost precedence. */
  def print(tm: Term): String = printTerm(tm, 0)

end FOLPrinter
