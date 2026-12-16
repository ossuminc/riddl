/*
 * Copyright 2019-2026 Ossum Inc.
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package com.ossuminc.riddl.language.parsing

import com.ossuminc.riddl.language.AST.*
import com.ossuminc.riddl.language.{Contents, *}
import com.ossuminc.riddl.language.At
import fastparse.*
import fastparse.MultiLineWhitespace.*

/** StatementParser
  *
  * Parse the declarative statements per riddlsim specification: send, tell, morph, become, when,
  * match, error, let, set, prompt, code
  */
private[parsing] trait StatementParser {
  // `& TypeParser`: A20's `promptValue` reuses `typeExpression` for the `as <type>` ascription
  // rather than duplicating the type-expression grammar. This mirrors TypeParser's own self-type
  // (`this: CommonParser & StatementParser`), which already depends back on StatementParser (for
  // `numericLiteral`/`booleanLiteral`/`promptValue` reuse in `constant`) — mutual self-type
  // requirements are legal in Scala (unlike inheritance, they carry no linearization order), and
  // both are always mixed together at the concrete-parser leaves (HandlerParser,
  // VitalDefinitionParser).
  this: ReferenceParser & CommonParser & TypeParser =>

  // `do "…"` is the canonical AI-action statement (A54). It builds a DoStatement.
  private def doStatement[u: P]: P[DoStatement] = {
    P(Index ~ Keywords.do_ ~ literalStringBlock ~/ Index)./ map { case (start, str, end) =>
      DoStatement(at(start, end), str)
    }
  }

  // `prompt "…"` is the DEPRECATED synonym for `do "…"`; it still builds a DoStatement but emits a
  // deprecation at the keyword (pattern mirrors replyStatement's `reply` -> `yield`). Note: the
  // parenthesized `prompt("…")` value form is handled by `promptValue`, not here.
  private def promptStatement[u: P]: P[DoStatement] = {
    P(Index ~ Keywords.prompt ~ literalStringBlock ~/ Index)./ map { case (start, str, end) =>
      val kwLoc = at(start, start + Keyword.prompt.length)
      deprecation(
        kwLoc,
        "The `prompt` statement is deprecated; use `do` instead",
        code = Option(RuleId.DoStatement),
        autoFixable = true
      )
      DoStatement(at(start, end), str)
    }
  }

  private def errorStatement[u: P]: P[ErrorStatement] = {
    P(
      Index ~ Keywords.error ~ literalString ~/ Index
    )./.map { case (start, str, end) => ErrorStatement(at(start, end), str) }
  }

  // A28: `require` accepts a pseudo-code LiteralString, an `invariant <pathId>` reference, or a
  // structured BooleanExpression. `booleanExprOnly` is tried LAST: `require invariant X` is caught by
  // the `invariant`-keyword arm first, and a bare-ref pseudo-condition (never valid in `require`) is
  // rejected by the filter (so `require count == 0` becomes a BooleanExpression while the legacy
  // forms are unchanged).
  private def requireStatement[u: P]: P[RequireStatement] = {
    P(
      Index ~ Keywords.require ~/ (
        literalString |
          (Keywords.invariant ~ pathIdentifier).map { case pid => pid } |
          booleanExprOnly
      ) ~ (Keywords.`with` ~ value).? ~/ Index
    )./.map {
      case (start, str: LiteralString, arg, end) => RequireStatement(at(start, end), str, arg)
      case (start, pid: PathIdentifier, arg, end) =>
        RequireStatement(at(start, end), InvariantRef(at(start, end), pid), arg)
      case (start, be: BooleanExpression, arg, end) => RequireStatement(at(start, end), be, arg)
    }
  }

  // A28: an invariant's condition is either an opaque pseudo-code LiteralString or a structured
  // BooleanExpression (or absent via `undefined`/`???`). Lives here (rather than in CommonParser)
  // so it can reach `booleanExprOnly`; every caller (ProcessorParser/EntityParser/NebulaParser/
  // ExtensibleTopLevelParser) mixes in StatementParser transitively. ORDER: `literalString` MUST
  // precede `booleanExprOnly` — `literalString` cuts after the opening quote, so a quoted string fed
  // to `booleanExprOnly` first would fail the filter behind that cut (no backtrack). A quoted string
  // and an unquoted expression never share a first token, so trying `literalString` first is safe:
  // `invariant X is "…"` stays a LiteralString, `invariant X is a > b` becomes a BooleanExpression.
  /** The optional `requires` clause: a STATE ref or a TYPE ref, never an inline aggregation.
    *
    * `requires state S` narrows an entity-level invariant to one state and stays IMPLICIT.
    * `requires <type>` makes it explicit-only, since nothing in ambient scope can supply the value.
    * `stateRef` is tried first because `state` is a keyword `typeRef` would not claim.
    */
  private def invariantRequires[u: P]: P[StateRef | TypeRef] =
    P(Keywords.requires ~/ (stateRef | typeRef)).asInstanceOf[P[StateRef | TypeRef]]

  /** The block condition: pure statements then the boolean that IS the predicate.
    *
    * Reuses `StatementsSet.FunctionStatements` rather than defining a new set — A26 already makes
    * that set pure (send/tell/set banned in `base`; morph/become/yield/reply rejected with a
    * message), which is exactly the purity an invariant needs.
    */
  private def invariantBlock[u: P]: P[InvariantBlock] = {
    P(
      Index ~ open ~ statement(StatementsSet.FunctionStatements).rep(0) ~ booleanExprOnly ~ close ~
        Index
    ).map { case (start, stmts, predicate, end) =>
      InvariantBlock(at(start, end), stmts.toContents, predicate)
    }
  }

  def invariant[u: P]: P[Invariant] = {
    type Cond = Option[LiteralString | BooleanExpression | InvariantBlock]
    P(
      Index ~ Keywords.invariant ~ identifier ~/ invariantRequires.? ~ is ~ (
        undefined(Option.empty[LiteralString | BooleanExpression | InvariantBlock]) |
          // ORDER: the block form leads because it is the only arm starting with `{`, and
          // `booleanExprOnly` would otherwise try (and fail behind a cut) on the brace.
          invariantBlock.map(b => Some(b): Cond) |
          literalString.map(ls => Some(ls): Cond) |
          booleanExprOnly.map(be => Some(be): Cond)
      ) ~ withMetaData ~/ Index
    ).map { case (off1, id, requires, condition, metas, off2) =>
      Invariant(at(off1, off2), id, condition, requires, metas.toContents)
    }
  }

  /** A56: a bare path naming a binding introduced by the enclosing on-clause — `on p: command Ping
    * is { tell p to entity F }`.
    *
    * Tried only AFTER [[messageRef]], which is keyword-led (`command`/`event`/`query`/`result`) and
    * carries no cut at the keyword, so this alternative can never shadow `tell command Foo` — the
    * same backtracking bargain [[HandlerParser.maybeName]] relies on.
    *
    * The `!to` guard matters because `anyIdentifier` does NOT exclude keywords: without it, a
    * missing operand (`tell to entity F`) would consume `to` AS the operand and then report the
    * failure a token late, against the definition rather than the omission.
    */
  private def boundMessageValue[u: P]: P[ValueRef] = {
    P(Index ~ !to ~ pathIdentifier ~~ Index).map { case (start, pid, end) =>
      ValueRef(at(start, end), pid)
    }
  }

  // A54: a message operand — a bare message ref `E` or a constructor `E(args)`. The ref is parsed
  // ONCE, then an OPTIONAL parenthesized arg list decides ref-vs-constructor. (Trying `constructor`
  // first would commit the ref parse via its internal cut and prevent the bare-ref fallback.)
  private def messageValue[u: P]: P[MessageRef | Constructor] = {
    P(
      Index ~ messageRef ~
        (Punctuation.roundOpen ~/ constructorArg.rep(0, Punctuation.comma) ~
          Punctuation.roundClose).? ~ Index
    ).map {
      case (_, ref, None, _)             => ref: MessageRef | Constructor
      case (start, ref, Some(args), end) => Constructor(at(start, end), ref, args.toSeq)
    }
  }

  /** A56: the operand accepted by `tell`, `send`, `yield` and `reply` — [[messageValue]] widened
    * with a bound name.
    *
    * `yield`/`reply` were held back from A56 on the reasoning that `yield p` "would interact with
    * yield conformance (A19), which compares the yielded operand against the clause's DECLARED
    * `yields`". **Task 2 of the message-value design overturns that.** The comparison is by
    * RESOLVED TYPE, and a `ValueRef` supplies one exactly as a `MessageRef` does — so conformance
    * is not an obstacle to widening, it is a check that has to keep working across it, which
    * `YieldReplyMorphValueOperandTest` pins from both directions.
    *
    * The ordering matters: `messageValue` is keyword-led, so it must be tried FIRST; a bare path is
    * only reached when no message kind keyword is present.
    */
  private def deliverableMessageValue[u: P]: P[MessageRef | Constructor | ValueRef] = {
    P(messageValue | boundMessageValue)
  }

  // A54: a record operand for `morph … with` — a bare record ref `R` or a constructor `R(args)`.
  // Task 2 widens it with a bare path naming a value already in hand, the record-side counterpart
  // of `deliverableMessageValue`. Same ordering rule: `recordRef` is keyword-led and goes first.
  private def recordValue[u: P]: P[RecordRef | Constructor | ValueRef] = {
    P(
      Index ~ recordRef ~
        (Punctuation.roundOpen ~/ constructorArg.rep(0, Punctuation.comma) ~
          Punctuation.roundClose).? ~ Index
    ).map {
      case (_, ref, None, _)             => ref: RecordRef | Constructor | ValueRef
      case (start, ref, Some(args), end) => Constructor(at(start, end), ref, args.toSeq)
    } | boundMessageValue
  }

  private def yieldStatement[u: P]: P[YieldStatement] = {
    P(
      Index ~ Keywords.`yield` ~/ deliverableMessageValue ~/ Index
    )./.map { case (start, msg, end) => YieldStatement(at(start, end), msg) }
  }

  // `reply` was a DEPRECATED synonym for `yield` until 2.0, parsing to the same YieldStatement.
  // It is now un-deprecated and builds its own node: `reply` answers a QUERY with its declared
  // result, where `yield` emits an EVENT from a command. Two pairings, two spellings -- see
  // AST.ReplyStatement. The pairing itself (`reply result` / `yield event`) is enforced in
  // ValidationPass, which can name both the keyword and the message kind; a parse failure here
  // could only point at the keyword.
  private def replyStatement[u: P]: P[ReplyStatement] = {
    P(
      Index ~ Keywords.reply ~/ deliverableMessageValue ~/ Index
    )./.map { case (start, msg, end) => ReplyStatement(at(start, end), msg) }
  }

  private def theSetStatement[u: P]: P[SetStatement] = {
    P(
      Index ~ Keywords.set ~/ (fieldRef | stateRef) ~ to ~/ value ~/ Index
    )./.map {
      case (start, ref: FieldRef, v, end) => SetStatement(at(start, end), ref, v)
      case (start, ref: StateRef, v, end) => SetStatement(at(start, end), ref, v)
    }
  }

  /** The two collection statements (Reid, 2026-09-14; CM §20). `remove` has two forms and `from`
    * is tried FIRST: a `value` can never begin with a reserved word, so no lookahead is needed to
    * tell `remove from field F where k == v` from `remove v from field F`.
    */
  private def appendStatement[u: P]: P[AppendStatement] = {
    P(
      Index ~ Keywords.append ~/ value ~ to ~/ fieldRef ~/ Index
    )./.map { case (start, v, ref, end) => AppendStatement(at(start, end), v, ref) }
  }

  /** B7: `log <value>`. The cut sits after the keyword: nothing else begins with `log`, and the
    * operand is any value.
    */
  private def logStatement[u: P]: P[LogStatement] = {
    P(Index ~ Keywords.log ~/ value ~ Index).map { case (start, v, end) =>
      LogStatement(at(start, end), v)
    }
  }

  /** B2 (2026-09-22): the four repository storage statements and the `query` value.
    *
    * A table is named by ONE path: the last segment is the data entry, the prefix is the schema
    * (`ReservationSchema.reservations`), and a bare name means the enclosing repository's single
    * schema (`reservations`) -- the corpus shape, one schema per repository.
    */
  private[parsing] def tableRef[u: P]: P[TableRef] = {
    P(Index ~ pathIdentifier ~ Index).map { case (start, pid, end) =>
      val loc = at(start, end)
      TableRef(loc, PathIdentifier(loc, pid.value.dropRight(1)), Identifier(loc, pid.value.last))
    }
  }

  private def storeStatement[u: P]: P[StoreStatement] =
    P(Index ~ Keywords.store ~/ value ~ in ~/ tableRef ~/ Index)./.map {
      case (start, v, tr, end) => StoreStatement(at(start, end), v, tr)
    }

  private def upsertStatement[u: P]: P[UpsertStatement] =
    P(Index ~ Keywords.upsert ~/ value ~ in ~/ tableRef ~/ Index)./.map {
      case (start, v, tr, end) => UpsertStatement(at(start, end), v, tr)
    }

  /** `update <table> set f = v, … where <cond>`. The assigned names are BARE row fields -- the
    * row scope, threaded like a `foreach` element -- not FieldRefs.
    */
  private def updateStatement[u: P]: P[UpdateStatement] =
    P(
      Index ~ Keywords.update ~/ tableRef ~ Keywords.set ~/
        (identifier ~ Punctuation.equalsSign ~/ value).rep(1, Punctuation.comma) ~
        Keywords.where ~/ booleanExprValue ~/ Index
    )./.map { case (start, tr, assignments, cond, end) =>
      UpdateStatement(at(start, end), tr, assignments.toSeq, cond)
    }

  private def deleteStatement[u: P]: P[DeleteStatement] =
    P(Index ~ Keywords.delete ~/ from ~/ tableRef ~ Keywords.where ~/ booleanExprValue ~/ Index)./
      .map { case (start, tr, cond, end) => DeleteStatement(at(start, end), tr, cond) }

  private def removeStatement[u: P]: P[RemoveStatement] = {
    P(
      Index ~ Keywords.remove ~/ (
        (from ~/ fieldRef ~ Keywords.where ~/ identifier ~ "==" ~/ value).map {
          case (ref, key, v) => (ref, v, Some(key))
        } |
          (value ~ from ~/ fieldRef).map { case (v, ref) => (ref, v, None) }
      ) ~/ Index
    )./.map { case (start, (ref, v, key), end) => RemoveStatement(at(start, end), ref, v, key) }
  }

  // `send` canonically targets an OUTLET: a processor emits on its own outlet and a Connector
  // routes the message to a downstream inlet. Sending directly to an INLET bypasses that model
  // (that is `tell`'s job), so the inlet form is DEPRECATED (soft, removed in 3.0). Both forms
  // still parse; the inlet branch emits a deprecation at the ref (mirrors reply -> yield, prompt).
  private def sendStatement[u: P]: P[SendStatement] = {
    P(
      // `at <value>` (2026-09-07) schedules delivery for an instant. `at` is a Readability token, so
      // it is optional and non-cutting; `value` follows, and a bare path there is a ValueRef.
      // `every <period> [starting [at] <instant>]` (2026-11-19) makes it RECURRING; the two are
      // alternatives, so `at` and `every` together is a parse error.
      Index ~ Keywords.send ~/ deliverableMessageValue ~/ to ~ (outletRef | inletRef) ~
        (sendAt | sendEvery).? ~/ Index
    )./.map { case (start, msg, portlet, schedule, end) =>
      portlet match
        case ref: InletRef =>
          deprecation(
            ref.loc,
            "send to an inlet is deprecated and will be removed in 3.0; send to your outlet and " +
              "connect it with a connector, or use `tell` to deliver directly to a processor",
            code = Option(RuleId.SendToInlet),
            autoFixable = false
          )
        case _ => ()
      SendStatement(at(start, end), msg, portlet, schedule.flatMap(_.left.toOption), schedule.flatMap(_.toOption))
    }
  }

  private def sendAt[u: P]: P[Either[Value, Recurrence]] =
    P(at ~ value).map(Left(_))

  private def sendEvery[u: P]: P[Either[Value, Recurrence]] =
    P(Index ~ Keywords.every ~/ everyOperand ~ (Keywords.starting ~/ at.? ~ value).? ~~ Index).map {
      case (start, period, starting, end) => Right(Recurrence(at(start, end), period, starting))
    }

  // ---- BACKLOG [1.32]: calendar schedules -------------------------------------------------------

  /** The operand of `every`, in `on every` and `send … every`: a calendar schedule, the cron
    * escape hatch, or -- exactly as before [1.32] -- any value (a Duration). The two schedule forms
    * are tried FIRST and under `NoCut`, so words that are not a WHOLE schedule fall back to
    * `value`: `every month` with a constant named `month` is still that constant, because a month
    * cadence needs its `on …` anchor. Words that ARE a whole schedule win: `every day` is daily.
    * None of the schedule words is reserved.
    */
  private[parsing] def everyOperand[u: P]: P[Value] =
    P(NoCut(calendarSchedule).map(cs => cs: Value) | NoCut(cronSchedule).map(cs => cs: Value) | value)

  private def schedWord[u: P](w: String): P[Unit] = Keywords.keywordNoCut(w)

  private def schedWords[u: P](words: Seq[String]): P[String] =
    P(StringIn(
      "monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday",
      "january", "february", "march", "april", "may", "june", "july", "august", "september",
      "october", "november", "december", "first", "second", "third", "fourth", "last"
    ).! ~~ &(Keywords.isNotKeywordChar)).filter(words.contains)

  private def weekdayWord[u: P]: P[String] = schedWords(CalendarSchedule.weekdays)
  private def monthWord[u: P]: P[String] = schedWords(CalendarSchedule.months)
  private def ordinalWord[u: P]: P[String] = schedWords(CalendarSchedule.ordinals)
  private def scheduleDigits[u: P]: P[String] = P(CharsWhileIn("0-9").! ~~ &(Keywords.isNotKeywordChar))

  /** `HH:MM` or `HH:MM:SS`; ranges are validation's question. */
  private def timeOfDay[u: P]: P[String] = P(
    (CharIn("0-2") ~~ CharIn("0-9") ~~ ":" ~~ CharIn("0-5") ~~ CharIn("0-9") ~~
      (":" ~~ CharIn("0-5") ~~ CharIn("0-9")).?).! ~~ &(Keywords.isNotKeywordChar)
  )

  private def monthAnchor[u: P]: P[CalendarSchedule.MonthAnchor] = P(
    schedWord("on") ~ (
      (schedWord("day") ~ scheduleDigits).map(CalendarSchedule.DayOfMonth(_)) |
        (schedWord("last") ~ schedWord("day")).map(_ => CalendarSchedule.LastDayOfMonth) |
        (schedWord("the") ~ ordinalWord ~ weekdayWord).map(CalendarSchedule.NthWeekdayOfMonth(_, _))
    )
  )

  private def yearAnchor[u: P]: P[CalendarSchedule.YearAnchor] = P(
    schedWord("on") ~ (
      (schedWord("the") ~ ordinalWord ~ weekdayWord ~ schedWord("of") ~ monthWord)
        .map(CalendarSchedule.NthWeekdayOf(_, _, _)) |
        (monthWord ~ scheduleDigits).map(CalendarSchedule.OnDate(_, _))
    )
  )

  private def cadence[u: P]: P[CalendarSchedule.Cadence] = P(
    (scheduleDigits.? ~ (StringIn("months", "month").! ~~ &(Keywords.isNotKeywordChar)) ~ monthAnchor)
      .map(CalendarSchedule.Monthly(_, _, _)) |
      (scheduleDigits.? ~ (StringIn("years", "year").! ~~ &(Keywords.isNotKeywordChar)) ~ yearAnchor)
        .map(CalendarSchedule.Yearly(_, _, _)) |
      schedWord("weekday").map(_ => CalendarSchedule.Weekdays) |
      schedWord("day").map(_ => CalendarSchedule.Daily) |
      (weekdayWord ~ ((schedWord(",") | schedWord("and")) ~ weekdayWord).rep).map { case (h, t) =>
        CalendarSchedule.OnWeekdays(h +: t)
      }
  )

  private def scheduleZone[u: P]: P[LiteralString] = P(schedWord("in") ~ literalString)

  /** `month on day 1 at 09:00 in "America/Toronto"` and its siblings; see [[everyOperand]]. */
  private def calendarSchedule[u: P]: P[CalendarSchedule] = P(
    Index ~ cadence ~ (schedWord("at") ~ timeOfDay).? ~ scheduleZone.? ~~ Index
  ).map { case (start, c, time, zone, end) => CalendarSchedule(at(start, end), c, time, zone) }

  /** `cron "0 9 1 * *" [in "<zone>"]`, the escape hatch. */
  private def cronSchedule[u: P]: P[CronSchedule] = P(
    Index ~ schedWord("cron") ~ literalString ~ scheduleZone.? ~~ Index
  ).map { case (start, expr, zone, end) => CronSchedule(at(start, end), expr, zone) }

  /** `forward <operand> to <portlet|processor>` -- pass the handled message on and discharge the
    * response obligation.
    *
    * BOTH transmission shapes, and they are told apart by the KEYWORD that leads the reference:
    * `outlet`/`inlet` give a portlet, an entity/context/projector/... keyword gives a processor.
    * No ambiguity to resolve, so no cut is needed between them.
    *
    * Everything else about `forward` is a VALIDATION question, not a parse one -- which clauses may
    * contain it, whether the operand's type matches the handled message, and what may follow it.
    * Those need the resolved message type, and a parse-time `error()` would preempt the whole pass
    * chain (CLAUDE.md: put a check in the parser only when validation cannot make it).
    */
  private def forwardStatement[u: P]: P[ForwardStatement] = {
    // Each branch is ASCRIBED to the union. Written as a bare `(a | b) | c` the alternation
    // collapses to the least upper bound -- `Reference[Outlet | Inlet | Processor[?]]` -- which is
    // not the union the AST field declares, and the mismatch is a compile error rather than a
    // silent widening.
    type Target = PortletRef[Portlet] | ProcessorRef[Processor[?]]
    P(
      Index ~ Keywords.forward ~/ deliverableMessageValue ~/ to ~
        ((outletRef | inletRef).map(p => p: Target) | processorRef.map(p => p: Target)) ~/ Index
    )./.map { case (start, msg, target, end) => ForwardStatement(at(start, end), msg, target) }
  }

  private def tellStatement[u: P]: P[TellStatement] = {
    // Told apart by the KEYWORD leading the reference, exactly as `forwardStatement` does: every
    // `processorRef` alternative is keyword-led, so a bare path can only be a value. `processorRef`
    // must be tried FIRST -- `value` would otherwise swallow `entity Order` as a path.
    type Target = ProcessorRef[Processor[?]] | Value
    P(
      Index ~ Keywords.tell ~/ deliverableMessageValue ~/ to ~
        (processorRef.map(p => p: Target) | value.map(v => v: Target)) ~
        (by ~/ identifier).? ~/ Index
    )./.map { (start, msg, target, byId, end) => TellStatement(at(start, end), msg, target, byId) }
  }

  /** The processor context a statement occurs in — drives which extra statements are added (Entity
    * adds morph/become/reply; Context/Repository add reply).
    */
  enum ProcessorKind:
    case Any, Adaptor, Context, Entity, Function, Projector, Repository, Saga, Stream
  end ProcessorKind

  /** A per-clause restriction that composes with the processor context by *subtracting* statements.
    * Threads through nested blocks (when/match) via the same [[StatementsSet]].
    */
  enum ClauseRestriction:
    case Unrestricted
    case EventClause // events must always be accepted -> no require/error
    case ActivationClause // activate/passivate must be side-effect-free -> no send/tell/reply/morph/become
  end ClauseRestriction

  /** What statements are legal in a clause body: the processor context combined with an optional
    * per-clause restriction. Convenience vals on the companion preserve the old `StatementsSet.X`
    * call sites (now `Unrestricted`); `.forEvent`/`.forActivation` layer a restriction on.
    */
  case class StatementsSet(
    processor: ProcessorKind,
    clause: ClauseRestriction = ClauseRestriction.Unrestricted
  ):
    def forEvent: StatementsSet = copy(clause = ClauseRestriction.EventClause)
    def forActivation: StatementsSet = copy(clause = ClauseRestriction.ActivationClause)
  end StatementsSet

  object StatementsSet:
    val AllStatements: StatementsSet = StatementsSet(ProcessorKind.Any)
    val AdaptorStatements: StatementsSet = StatementsSet(ProcessorKind.Adaptor)
    val ContextStatements: StatementsSet = StatementsSet(ProcessorKind.Context)
    val EntityStatements: StatementsSet = StatementsSet(ProcessorKind.Entity)
    val FunctionStatements: StatementsSet = StatementsSet(ProcessorKind.Function)
    val ProjectorStatements: StatementsSet = StatementsSet(ProcessorKind.Projector)
    val RepositoryStatements: StatementsSet = StatementsSet(ProcessorKind.Repository)
    val SagaStatements: StatementsSet = StatementsSet(ProcessorKind.Saga)
    val StreamStatements: StatementsSet = StatementsSet(ProcessorKind.Stream)
  end StatementsSet

  private def morphStatement[u: P]: P[MorphStatement] = {
    P(
      Index ~ Keywords.morph ~/ entityRef ~/ to ~ stateRef ~/ `with` ~ recordValue ~/ Index
    )./.map { case (start, eRef, sRef, mRef, end) =>
      MorphStatement(at(start, end), eRef, sRef, mRef)
    }
  }

  private def becomeStatement[u: P]: P[BecomeStatement] = {
    P(
      Index ~ Keywords.become ~/ entityRef ~ to ~ handlerRef ~/ Index
    )./.map { case (start, eRef, hRef, end) => BecomeStatement(at(start, end), eRef, hRef) }
  }

  // A28/A17: `when` accepts a structured BooleanExpression, a bare boolean value reference (a single
  // name OR a dotted path -> ValueRef, A17), a pseudo-code LiteralString, or the legacy bare
  // `let`-binding Identifier. ORDER matters:
  //   - `booleanExprOnly` is tried first: for `when a > b` / `when x and y` / `when true` /
  //     `when not flag` / `when !flag` it yields a real BooleanExpression; for a BARE atom
  //     (`when flag`, `when order.isPaid`) the filter rejects the bare-atom result and the parse
  //     backtracks (no cut before an operator) to `valueRef`, which builds a first-class ValueRef
  //     (A17) covering both a single name and a dotted path.
  //   - `not`/`!` are NOT special-cased here (2026-08-14 ruling: the two spellings are synonymous
  //     everywhere): `booleanExprOnly` routes both through `not_expression`
  //     (see `notExpr`/`notOperator` below), producing one `NotExpression` node either way. There is
  //     deliberately no separate `"!" identifier` alternative -- that was the source of the old
  //     two-AST divergence (a `negated: Boolean` flag vs. a real `NotExpression` node) and leaving it
  //     beside the general rule would have kept the special case alive instead of retiring it.
  //   - `literalString` then handles the opaque pseudo-code form (`when "user is authenticated"`);
  //     `valueRef` above never consumes a quote, so the order is safe.
  //   - the bare `identifier` arm is the legacy fallback (now effectively unreached, since a bare
  //     name is routed to `valueRef`); kept for AST/API back-compat.
  private def whenCondition[u: P]
    : P[LiteralString | Identifier | ValueRef | BooleanExpression | PromptValue] = {
    P(
      booleanExprOnly.map(be =>
        be: LiteralString | Identifier | ValueRef | BooleanExpression | PromptValue
      ) |
        promptValue.map(pv =>
          pv: LiteralString | Identifier | ValueRef | BooleanExpression | PromptValue
        ) |
        valueRef.map(vr =>
          vr: LiteralString | Identifier | ValueRef | BooleanExpression | PromptValue
        ) |
        deprecatedStringCondition
          .map(ls => ls: LiteralString | Identifier | ValueRef | BooleanExpression | PromptValue) |
        identifier.map(id =>
          id: LiteralString | Identifier | ValueRef | BooleanExpression | PromptValue
        )
    )
  }

  /** A bare string condition — `when "the order has drink items"`.
    *
    * A54 settled that a bare `"x"` is a LITERAL while `prompt("x")` marks a value an AI decides. A
    * natural-language condition is plainly the latter, so spelling it as a bare string contradicts
    * the convention the rest of the language follows. `prompt(...)` is now accepted here and this
    * form is deprecated; it still parses, so no model breaks today.
    */
  private def deprecatedStringCondition[u: P]: P[LiteralString] = {
    P(Index ~ literalString)./.map { case (start, ls) =>
      deprecation(
        at(start, start),
        "A bare string `when` condition is deprecated; use `when prompt(\"...\")` for a condition " +
          "an AI evaluates, or a boolean expression for one the model decides",
        code = Option(RuleId.BareStringCondition),
        autoFixable = false
      )
      ls
    }
  }

  private def whenStatement[u: P](set: StatementsSet): P[WhenStatement] = {
    P(
      Index ~ Keywords.when ~/ whenCondition ~ Keywords.`then` ~/
        pseudoCodeBlock(set) ~/
        (Keywords.else_ ~/ pseudoCodeBlock(set)).? ~/
        Keywords.end_ ~/ Index
    )./.map { case (start, cond, thenStmts, elseStmtsOpt, end) =>
      val elseStmts = elseStmtsOpt.getOrElse(Seq.empty[Statements])
      // The `!`-as-flag encoding is retired (2026-08-14 ruling) in favor of a real `NotExpression`
      // inside `cond` when the author wrote `not`/`!`. `WhenStatement.negated` itself is deleted
      // (2026-08-15, not/! synonymy task 2), so there is no flag left to set here.
      WhenStatement(at(start, end), cond, thenStmts.toContents, elseStmts.toContents)
    }
  }

  // A29: the subject of a `match` — a `get from input/state` read (keyword-led, tried first), a
  // legacy pseudo-code string, or a bare value reference (`order.status`). NOT a constant (matching
  // a constant subject is pointless). fastparse `|` unifies to RiddlValue, so each branch is widened.
  private def matchSubject[u: P]: P[MatchSubject] = {
    P(
      getValue.map(gv => gv: MatchSubject) |
        literalString.map(ls => ls: MatchSubject) |
        valueRef.map(vr => vr: MatchSubject)
    )
  }

  // A29: a case pattern. ORDER: the comparison arm (an explicit operator + comparand) is tried first
  // so `case == Approved`/`case > MaxCount` become a ComparisonPattern; a quoted string is the legacy
  // LiteralPattern; a bare path is a TypePattern (type-case). The explicit operator on the comparison
  // arm is what disambiguates it from a bare type-case (`case Approved` is a TYPE-case).
  private def matchPattern[u: P]: P[MatchPattern] = {
    P(
      (Index ~ comparisonOperator ~/ comparand ~ Index).map { case (s, op, c, e) =>
        ComparisonPattern(at(s, e), op, c): MatchPattern
      } |
        literalString.map(ls => LiteralPattern(ls.loc, ls): MatchPattern) |
        typeRef.map(tr => TypePattern(tr.loc, tr): MatchPattern)
    )
  }

  // A29: the optional `when` guard of a case. Mirrors A17's `when` condition: a structured
  // BooleanExpression, or a bare boolean-typed value reference (`when active`, `when order.isPaid`).
  // ORDER: `booleanExprOnly` first so `a > b`/`x and y` become a real BooleanExpression; a BARE atom
  // (`active`) fails that filter and backtracks (no cut before an operator) to `valueRef`.
  private def matchGuard[u: P]: P[BooleanExpression | ValueRef] = {
    P(
      booleanExprOnly.map(be => be: BooleanExpression | ValueRef) |
        valueRef.map(vr => vr: BooleanExpression | ValueRef)
    )
  }

  // A29: `case <pattern> [when <guard>] { <statements> }`.
  private def matchCase[u: P](set: StatementsSet): P[MatchCase] = {
    P(
      Index ~ Keywords.case_ ~/ matchPattern ~ (Keywords.when ~/ matchGuard).? ~
        open ~/ setOfStatements(set) ~ close ~/ Index
    )./.map { case (start, pattern, guard, statements, end) =>
      MatchCase(at(start, end), pattern, guard, statements.toContents)
    }
  }

  private def matchStatement[u: P](set: StatementsSet): P[MatchStatement] = {
    P(
      Index ~ Keywords.`match` ~/ matchSubject ~ open ~/
        matchCase(set).rep(1) ~
        (Keywords.default ~ open ~/ setOfStatements(set) ~ close).? ~/
        close ~/ Index
    )./.map { case (start, subject, cases, maybeDefault, end) =>
      val default = maybeDefault.getOrElse(Seq.empty[Statements])
      MatchStatement(at(start, end), subject, cases.toSeq, default.toContents)
    }
  }

  // A25: `foreach <element> in <collection> { <statements> }`. The `field` keyword disambiguates
  // the collection at parse time: `field X.Y` parses as a FieldRef (a collection-typed field);
  // a bare name parses as an Identifier (a `let`-bound local). Body statements are threaded with
  // the same `StatementsSet` so per-context restrictions apply inside the loop (mirror whenStatement).
  private def foreachCollection[u: P]: P[FieldRef | Identifier] = {
    // fastparse `|` unifies to the least upper bound (RiddlValue), so widen each branch to the
    // target union explicitly to keep the collection typed as `FieldRef | Identifier`.
    P(
      fieldRef.map(fr => fr: FieldRef | Identifier) |
        identifier.map(id => id: FieldRef | Identifier)
    )
  }

  private def foreachStatement[u: P](set: StatementsSet): P[ForeachStatement] = {
    // `foreach k, v in m` destructures a mapping into key and value. The comma cannot collide:
    // RIDDL separates statements by whitespace, never by punctuation, so nothing else could be
    // starting here. ARITY IS NOT CHECKED HERE -- a parser `error()` preempts the whole pass chain,
    // so the "one name for a mapping" / "two for anything else" diagnostics live in ValidationPass,
    // which is also the only place that knows the collection's type.
    P(
      Index ~ Keywords.foreach ~/ identifier ~ (Punctuation.comma ~ identifier).? ~ in ~
        foreachCollection ~ open ~/ setOfStatements(set) ~ close ~/ Index
    )./.map { case (start, element, valueElement, collection, statements, end) =>
      ForeachStatement(at(start, end), element, valueElement, collection, statements.toContents)
    }
  }

  private def letStatement[u: P]: P[LetStatement] = {
    P(
      Index ~ Keywords.let ~/ identifier ~ (Punctuation.colon ~ typeRef).? ~
        Punctuation.equalsSign ~/ value ~/ Index
    )./.map { case (start, id, optTypeRef, expr, end) =>
      LetStatement(at(start, end), id, optTypeRef, expr)
    }
  }

  // A54: `prompt("…")` — an AI-computed value. The parens distinguish it from the deprecated `prompt`
  // STATEMENT (`prompt "…"`, no parens). Tried before the bare-path `valueRef` in `value`.
  // `private[parsing]`, not `private`: TypeParser's `constant` rule reuses this directly rather than
  // duplicating it, so a `constant` value can be a prompt hole too.
  //
  // A20: the optional `as <type>` ascription declares the type of the AI-computed value, e.g.
  // `prompt("compute the discount") as Currency(USD)` (`Currency` is a predefined type requiring a
  // `country` argument -- bare `as Currency` does not parse). `Keywords.keyword("as")`, not
  // `Readability.readable("as")` -- this `as` is a real keyword introducing a type, not an
  // omittable readability word. No parse ambiguity: every `as` elsewhere in the grammar follows an
  // identifier, a keyword, or an import string, never a value expression (surveyed sites:
  // `selective_bast_import`, `on_other_clause`, `as_shape`, `byAs`), and here it follows the
  // closing `)` of the prompt's parenthesized literal string, which is the same shape.
  /** `empty` / `none`, optionally ascribed: `empty T*`.
    *
    * `none` is a SYNONYM producing the identical node -- no flag records which was written, the
    * same choice `not`/`!` made, because a spelling flag lets two ASTs meaning the same thing
    * compare unequal. Prettify converges to `empty`.
    *
    * `Keywords.keyword` supplies the word boundary, so a field named `emptyThing` is untouched. It
    * also CUTS, which is correct here: in value position these two words are the literal, and that
    * shadowing was measured as free -- neither appears as an identifier anywhere in either corpus.
    */
  private[parsing] def emptyValue[u: P]: P[EmptyValue] = {
    P(
      Index ~ (Keywords.keyword("empty") | Keywords.keyword("none")) ~/
        (!ascriptionStop ~ typeExpression).? ~~ Index
    )./.map { case (start, typeEx, end) => EmptyValue.ascribed(at(start, end), typeEx) }
  }

  /** What may NOT begin `empty`'s optional ascription (BACKLOG [1.26], Reid's Q7).
    *
    * The ascription is optional and an aliased type is a bare path, while RIDDL statements and
    * clauses are whitespace-separated -- so ANY word that can follow a value was read as a type:
    * `update T set f = empty where …` read `where`, `put empty to output O` read `to`, `store empty
    * in S.rows` read `in`. Guarding a LIST of follow-words is how that happened: each new construct
    * that put a word after a value had to remember to extend it, and none did. So the guard is by
    * CATEGORY, not by list: a statement start, a readability word (`to`, `in`, `at`, `as`, `of`,
    * `with`, …, which are not in `Keyword.allKeywords`), or any reserved keyword EXCEPT one that can
    * begin a type expression. That exception keeps `empty record Foo` and the retired expression
    * forms (`empty many String`) parsing, so the latter reach validation's error rather than a
    * parse failure that would hide every other diagnostic. The cost: a type named like one of these
    * words cannot follow `empty` unquoted -- measured as no such type name in either corpus.
    */
  private def ascriptionStop[u: P]: P[Unit] = {
    P(
      // `yielding` (the collection map's, which may follow a filter ending in `empty`) is in
      // `anyKeyword` since 2026-12-16, so it needs no arm of its own.
      statementStart | anyReadability | (!typeExpressionStart ~ Keywords.anyKeyword)
    )
  }

  /** The reserved words a type expression may begin with -- the aggregate use cases and the
    * keyword-led type forms (`ebnf-grammar.ebnf` `type_expression`). Kept in step with
    * `type_expression_start` there.
    */
  private def typeExpressionStart[u: P]: P[Unit] = {
    P(
      StringIn(
        "type", "command", "query", "event", "result", "record", "graph", "table", "many",
        "optional", "any", "one", "sequence", "mapping", "replica", "range", "reference"
      ) ~~ &(Keywords.isNotKeywordChar)
    )
  }

  /** The statement-leading words, one of [[ascriptionStop]]'s three categories. Listed because
    * `code`, `read` and `write` are absent from `Keywords.anyKeyword`.
    */
  private def statementStart[u: P]: P[Unit] = {
    P(
      StringIn(
        "set", "tell", "send", "forward", "yield", "reply", "morph", "become", "do", "prompt",
        "let", "call", "foreach", "when", "match", "error", "require", "put", "return", "terminate",
        "code", "focus", "stop", "read", "write", "ask", "create", "initiate", "if", "else", "append", "remove",
        "log", "store", "upsert", "update", "delete"
      ) ~~ &(Keywords.isNotKeywordChar)
    )
  }

  private[parsing] def promptValue[u: P]: P[PromptValue] = {
    P(
      Index ~ Keywords.prompt ~ Punctuation.roundOpen ~/ literalStringBlock ~
        Punctuation.roundClose ~ (Keywords.keyword("as") ~/ typeExpression).? ~/ Index
    )./.map { case (start, str, typeEx, end) => PromptValue.ascribed(at(start, end), str, typeEx) }
  }

  /** A numeric literal — `[+-]? digits [ . digits ] [ (e|E) [+-] digits ]`.
    *
    * Captured as raw text, not converted: the AST stores what the author wrote. No digit separators
    * and no radix prefixes — declined deliberately (Reid, 2026-08-14); both are pure additions
    * later if wanted.
    *
    * There is no lexical ambiguity with identifiers or paths: an identifier must begin with a
    * letter (`simpleIdentifier`), so nothing beginning with a digit or a sign can be one.
    *
    * **Every digit run uses `CharsWhileIn`, never `CharIn(...).rep(1)`.** Under
    * `MultiLineWhitespace`, `.rep` skips whitespace BETWEEN repetitions regardless of `~~` at the
    * rule's own boundaries — confirmed empirically against fastparse 3.1.1, 2026-08-15. With
    * `CharIn("0-9").rep(1)` this parsed `1 2` as ONE literal of text `"1 2"` (`isInteger` then
    * reporting `true`, and `asLong` throwing `NumberFormatException` instead of the author getting
    * an "expected `,` or `)`" parse error). `CharsWhileIn` is a run primitive with no such gap.
    */
  // `private[parsing]`, not `private`: TypeParser's `constant` rule reuses this directly rather than
  // duplicating it, so a `constant` value can be a bare numeric literal too.
  private[parsing] def numericLiteral[u: P]: P[NumericLiteral] = {
    P(
      Index ~~ (CharIn("+\\-").? ~~ CharsWhileIn("0-9") ~~
        ("." ~~ CharsWhileIn("0-9")).? ~~
        (CharIn("eE") ~~ CharIn("+\\-").? ~~ CharsWhileIn("0-9")).?).! ~~ Index
    ).map { case (start, text, end) => NumericLiteral(at(start, end), text) }
  }

  // A54/A28: a value expression. Keyword-led forms (`prompt(…)`, constructor, `get from`) are tried
  // first; everything else flows through the expression ladder (`booleanExpr`), which returns
  // the bare atom unchanged when no comparison/logical/arithmetic operator is present — so a plain
  // `let x = y` still yields exactly a `ValueRef`, not a wrapper. fastparse `|` unifies to the least
  // upper bound (RiddlValue), so each branch is widened to `Value` explicitly (mirror foreachCollection).
  /** B2: `query [one] <table> [where <cond>]` -- a VALUE.
    *
    * **The `NoCut` is load-bearing**, for the reason `refOrLookup` records about `at`:
    * `Keywords.query` CUTS, and `query Q(args)` is a constructor. Without it, a constructor in
    * value position would commit here and fail at the `(`; with it, the negative lookahead on
    * `(` backtracks cleanly and `constructor` gets its turn.
    */
  private def queryValue[u: P]: P[QueryValue] = {
    P(
      Index ~ NoCut(Keywords.query ~ Keywords.one.!.?) ~ tableRef ~ !Punctuation.roundOpen ~
        NoCut(Keywords.where ~ booleanExprValue).? ~ Index
    ).map { case (start, one, tr, cond, end) =>
      QueryValue(at(start, end), tr, one.nonEmpty, cond)
    }
  }

  /** B5 (2026-09-23): `all of <coll> as <e> where <pred>` and its `any`/`none` siblings.
    *
    * **The whole keyword prefix is `NoCut`**: `none` is also the `empty` synonym and `count` is
    * a field name in 24 corpus records, so committing on the first keyword would turn a bare
    * `none`/`count` reference into a parse error. Same idiom as `queryValue`.
    */
  private def collectionPredicate[u: P]: P[CollectionPredicate] = {
    P(
      Index ~ NoCut(
        (Keywords.all.map(_ => CollectionQuantifier.All) |
          Keywords.any.map(_ => CollectionQuantifier.Any) |
          Keywords.none.map(_ => CollectionQuantifier.None_)) ~ of
      ) ~/ additive ~ as ~/ identifier ~ Keywords.where ~/ booleanExpr ~ Index
    ).map { case (start, q, coll, element, pred, end) =>
      CollectionPredicate(at(start, end), q, coll, element, pred)
    }
  }

  /** B5: `count of <coll>` -- `NoCut` for the same reason (24 corpus fields are named `count`).
    *
    * **The operand is an ATOM, not an `additive`**: with `additive` the form swallowed the rest
    * of an arithmetic expression, so `count of xs + 1` meant `count of (xs + 1)` -- found by a
    * typing probe, not by reading. `count of` binds tighter than arithmetic; a filter or any
    * other infix operand is parenthesized, which `format` and the emitter also emit.
    */
  private def countValue[u: P]: P[CountValue] = {
    P(Index ~ NoCut(Keywords.count ~ of) ~/ arithAtom ~ Index).map { case (start, coll, end) =>
      CountValue(at(start, end), coll)
    }
  }

  /** BACKLOG [1.27]: `minutes of <d>` -- a Duration in whole units. `NoCut` over the whole
    * `<unit> of` prefix: the unit words are NOT reserved (18 corpus fields are named `hours` or
    * `days`), so a bare `hours` must backtrack to the path atom. The operand is an atom, as for
    * `count of`, so the form binds tighter than arithmetic.
    */
  private def durationUnitsValue[u: P]: P[DurationUnitsValue] = {
    P(
      Index ~ NoCut(
        StringIn(
          "nanoseconds", "microseconds", "milliseconds", "seconds", "minutes", "hours", "days",
          "weeks"
        ).! ~~ &(Keywords.isNotKeywordChar) ~ of
      ) ~/ arithAtom ~ Index
    ).map { case (start, unit, d, end) => DurationUnitsValue(at(start, end), unit, d) }
  }

  /** BACKLOG [1.27]: `sum of <coll> [as <e> by <expr>]`. `sum` is NOT reserved, so the
    * `sum of` prefix is `NoCut`, as `count of`'s is. The collection is an atom; the projection is
    * a PRODUCT (`multiplicative`), so `sum of xs as l by l.qty * l.price + 1` adds 1 to the sum,
    * and a projection that adds is written in parentheses.
    */
  private def sumValue[u: P]: P[SumValue] = {
    P(
      Index ~ NoCut(Keywords.keyword("sum") ~ of) ~/ arithAtom ~
        (as ~/ identifier ~ by ~/ multiplicative).? ~ Index
    ).map { case (start, coll, proj, end) =>
      SumValue(at(start, end), coll, proj.map(_._1), proj.map(_._2))
    }
  }

  /** BACKLOG [1.27]: `one of <coll> as <e> where <pred>` -- the matching element, or empty.
    * `one` is already reserved (it leads the `one of { … }` type form), so the prefix commits;
    * `NoCut` is kept anyway so a filtering caller can still backtrack, as for `count of`.
    */
  private def oneOfValue[u: P]: P[OneOfValue] = {
    P(
      Index ~ NoCut(Keywords.one ~ of) ~/ arithAtom ~ as ~/ identifier ~ Keywords.where ~/
        booleanExpr ~ Index
    ).map { case (start, coll, element, pred, end) => OneOfValue(at(start, end), coll, element, pred) }
  }

  /** The collection map (2026-11-21): `each of <coll> as <e> [where <pred>] yielding <value>`.
    * `each` is NOT reserved, so the `each of` prefix is `NoCut`, as `sum of`'s is. The collection
    * is an atom, as for `one of`; the predicate is a boolean expression, which stops at
    * `yielding` (and `yielding` stops `empty`'s ascription, see [[ascriptionStop]]); the
    * projection is a full value, so the form is open on its right.
    */
  private def collectionMap[u: P]: P[CollectionMap] = {
    P(
      Index ~ NoCut(Keywords.keyword("each") ~ of) ~/ arithAtom ~ as ~/ identifier ~
        (Keywords.where ~/ booleanExpr).? ~ Keywords.keyword("yielding") ~/ value ~ Index
    ).map { case (start, coll, element, filter, projection, end) =>
      CollectionMap(at(start, end), coll, element, filter, projection)
    }
  }

  /** The collection value forms (Reid, 2026-11-25): `appending <x> to <xs>`. `appending` is NOT
    * reserved, so the keyword is `NoCut` AND the first cut waits until `to`: a field named
    * `appending` followed by anything that is not an element (`}`, the next statement) must still
    * backtrack to the bare-path atom. The words and their order mirror the `append` statement; the
    * element is an additive expression, which stops at `to`, and the collection an atom.
    */
  private def appendingValue[u: P]: P[AppendingValue] = {
    P(
      Index ~ NoCut(Keywords.keyword("appending")) ~ additive ~ to ~/ arithAtom ~ Index
    ).map { case (start, element, coll, end) => AppendingValue(at(start, end), element, coll) }
  }

  /** `removing from <xs> where <k> == <v>` and `removing <x> from <xs>` (2026-11-25). The keyed
    * form is tried FIRST, as in the `remove` statement: `from` is reserved, so it can never begin
    * an element. `removing` is NOT reserved, so neither branch cuts before a word that only this
    * form can have put there -- `where` for the keyed form, `from` for the other -- and a field
    * named `removing` still backtracks to the bare-path atom.
    */
  private def removingValue[u: P]: P[RemovingValue] = {
    P(
      Index ~ (
        (NoCut(Keywords.keyword("removing") ~ from) ~ arithAtom ~ Keywords.where ~/ identifier ~
          "==" ~/ additive).map { case (coll, key, v) => (coll, v, Some(key)) } |
          (NoCut(Keywords.keyword("removing")) ~ additive ~ from ~/ arithAtom).map {
            case (v, coll) => (coll, v, None)
          }
      ) ~ Index
    ).map { case (start, (coll, v, key), end) => RemovingValue(at(start, end), coll, v, key) }
  }

  /** BACKLOG [1.27]: `when <cond> then <a> else <b> end` as a VALUE. The condition is the
    * statement's forms minus the deprecated bare string; the branches are full values, so a
    * multi-way choice nests in the `else`. Closed by `end`, it is an atom of the ladder.
    * `when` is reserved, but the prefix is `NoCut` so a filtering caller can still backtrack.
    */
  private def conditionalValue[u: P]: P[ConditionalValue] = {
    P(
      Index ~ NoCut(Keywords.when) ~/
        (booleanExprOnly.map(be => be: Value) | promptValue.map(pv => pv: Value) |
          valueRef.map(vr => vr: Value)) ~
        Keywords.`then` ~/ value ~ Keywords.else_ ~/ value ~ Keywords.end_ ~ Index
    ).map { case (start, cond, a, b, end) => ConditionalValue(at(start, end), cond, a, b) }
  }

  /** The expression ladder, for the positions that want a condition: `update`/`delete`'s
    * `where` and `query`'s. Any value may stand there; validation requires it to be boolean.
    */
  private def booleanExprValue[u: P]: P[Value] = booleanExpr

  /** BACKLOG [1.27]: `x otherwise y` is the LOOSEST value level, a left fold over the operands
    * below it, so `a + b otherwise c` is `(a + b) otherwise c`. `otherwise` is in the keyword
    * table, which is what stops `empty`'s optional ascription from reading it as a type name.
    */
  def value[u: P]: P[Value] = {
    P(
      Index ~ valueOperand ~ (Keywords.keyword(Keyword.otherwise) ~/ valueOperand).rep ~ Index
    ).map { case (start, first, rest, end) =>
      rest.foldLeft(first)((l, r) => OtherwiseValue(at(start, end), l, r): Value)
    }
  }

  private def valueOperand[u: P]: P[Value] = {
    P(
      promptValue.map(pv => pv: Value) |
        callValue.map(c => c: Value) | // A24: `call function F(args)` (keyword-led)
        askValue.map(a => a: Value) | // `ask query Q of <processor>` (keyword-led)
        createValue.map(i => i: Value) | // `create <processor>[(args)]`, or deprecated `initiate`
        // B2: BEFORE `constructor`, whose `queryRef` would cut on the `query` keyword.
        queryValue.map(qv => qv: Value) |
        constructor.map(c => c: Value) |
        getValue.map(gv => gv: Value) |
        // B5: BEFORE `emptyValue`, because `none` is also `empty`'s synonym and `emptyValue`
        // CUTS on it -- `none of xs as e where p` would be read as an empty literal with a
        // dangling ascription. The predicate's own keyword prefix is `NoCut`, so a bare `none`
        // backtracks here and `emptyValue` still takes it.
        collectionPredicate.map(cp => cp: Value) |
        // BEFORE `booleanExpr`: its atom accepts a bare path, which would swallow `empty` as a
        // ValueRef and leave any ascription dangling.
        emptyValue.map(ev => ev: Value) |
        // B4 (2026-09-21): the expression ladder is the LAST alternative and owns every literal.
        // `literalString` used to lead this alternation and `numericLiteral` used to trail it;
        // both are now atoms of the ladder (`arithAtom`), because `"a" + b` and `5 * n` need
        // them as OPERANDS, and a literal with no operator after it comes back from the ladder
        // unchanged -- the same node the old branches produced.
        booleanExpr
    )
  }

  // A28: the boolean-expression sub-language — a layered left-fold, loosest to tightest:
  //   or < and < not < comparison < additive < multiplicative < atom.
  // The two arithmetic levels are B4 (2026-09-21).
  // CONTEXT-SENSITIVE OPERATORS: `and`/`or`/`not`/`true`/`false` are matched ONLY here (each with a
  // keyword word-boundary via `Keywords.keyword`, so `andrew`/`notify`/`truthy` stay identifiers).
  // They are NOT added to any global reserved-word filter, so they remain legal identifiers elsewhere.
  // Every level returns the bare `Value` atom when no operator is present, so plain values are
  // never wrapped.

  // `or` level (loosest). Left-associative fold of `and`-expressions.
  private def booleanExpr[u: P]: P[Value] = {
    P(Index ~ andExpr ~ (Keywords.keyword("or") ~/ andExpr).rep ~ Index).map {
      case (start, first, rest, end) =>
        rest.foldLeft(first)((l, r) => LogicalExpression(at(start, end), LogicalOperator.Or, l, r))
    }
  }

  // A28: a boolean expression that MUST contain a real operator/literal (i.e. produce an actual
  // `BooleanExpression` node, not a bare atom). `booleanExpr` returns the bare `Value` atom when no
  // operator is present; filtering to `BooleanExpression` makes that bare-atom case FAIL so the
  // enclosing alternation backtracks to the legacy arm. This is the disambiguation that keeps
  // `when someBoolField` an `Identifier` and `require invariant X` an `InvariantRef`, while
  // `when a > b`, `when x and y`, `require count == 0` become structured BooleanExpressions.
  private def booleanExprOnly[u: P]: P[BooleanExpression] = {
    P(booleanExpr).filter(_.isInstanceOf[BooleanExpression]).map(_.asInstanceOf[BooleanExpression])
  }

  // `and` level. Left-associative fold of `not`-expressions.
  private def andExpr[u: P]: P[Value] = {
    P(Index ~ notExpr ~ (Keywords.keyword("and") ~/ notExpr).rep ~ Index).map {
      case (start, first, rest, end) =>
        rest.foldLeft(first)((l, r) => LogicalExpression(at(start, end), LogicalOperator.And, l, r))
    }
  }

  // `not` and `!` are synonymous everywhere, as the inverse of a boolean expression (Reid,
  // 2026-08-14; overrides the 2026-08-13 ruling that confined `!` to `when !<bare-identifier>`).
  // `!` must NOT match the `!` of the `!=` comparison operator: fastparse's `!` prefix combinator is
  // negative lookahead, so `~~ !"="` (no-whitespace sequencing, then "not followed by =") is the
  // guard. Regex lookahead is unavailable on Scala Native, so that route is not an option here.
  // `not` keeps its `Keywords.keyword` word boundary so `notify` stays an ordinary identifier.
  // This guard is defence-in-depth, not the reason `a != b` parses correctly: `notExpr` is only
  // ever ENTERED where an operand begins (e.g. at `a` in `a != b`), never at the `!` inside `!=`,
  // so `notOperator` is never even attempted against it -- `comparison` consumes the whole
  // expression regardless of this lookahead. The guard's only reach is malformed input that puts
  // `!` where an operand is expected (`when != b`), which is a parse error either way.
  private def notOperator[u: P]: P[Unit] = P(Keywords.keyword("not") | ("!" ~~ !"="))

  // `not` level (prefix). Recurses so `not not a` / `!!a` work; falls through to `comparison`.
  private def notExpr[u: P]: P[Value] = {
    P(
      (Index ~ notOperator ~/ notExpr ~ Index).map { case (start, inner, end) =>
        NotExpression(at(start, end), inner): Value
      } | comparison
    )
  }

  // comparison level (non-associative). B4 (2026-09-21): a comparison's operands are ADDITIVE
  // expressions -- full Values -- so `a + b > c` and `"x" == name` parse; what may be compared is
  // validation's question (`checkComparison`). The cut sits AFTER the operator, so an operand
  // parsed with no operator following is returned unchanged as the bare atom (never wrapped),
  // which is what keeps `true`, `(a and b)`, a bare ref and a bare literal valid standalone.
  private def comparison[u: P]: P[Value] = {
    P(Index ~ postfix ~ (comparisonOperator ~/ postfix).? ~ Index).map {
      case (_, left, None, _)                => left
      case (start, left, Some((op, right)), end) =>
        ComparisonExpression(at(start, end), op, left, right): Value
    }
  }

  /** B5 (2026-09-23): the two INFIX collection forms, between comparison and additive --
    * `<coll> as <e> where <pred>` (the filter) and `<coll> contains <value>` (membership).
    *
    * Both are `NoCut` on their keyword: `as` leads an ascription in several other positions and
    * `contains` must not commit before it is certain, or an expression that merely ENDS where an
    * enclosing rule wants `as` becomes a parse error rather than a backtrack. **`contains` is
    * collection-first deliberately** -- `x in xs` would have eaten the `in` of B2's
    * `store <value> in <table>` (Reid, 2026-09-23).
    */
  private def postfix[u: P]: P[Value] = {
    P(
      Index ~ additive ~ (
        NoCut(as ~ identifier ~ Keywords.where) ~/ booleanExpr |
          NoCut(Keywords.contains) ~/ additive.map(v => (v: Value))
      ).? ~ Index
    ).map {
      case (_, left, None, _) => left
      case (start, left, Some(rest), end) =>
        rest match
          case (element: Identifier, pred: Value) =>
            CollectionFilter(at(start, end), left, element, pred): Value
          case other: Value => MembershipValue(at(start, end), left, other): Value
    }
  }

  // B4: the two arithmetic levels, each a left fold. NO cut after an arithmetic operator: `value`
  // is an alternation and `booleanExprOnly` a filter, and both need to backtrack cleanly out of
  // the ladder when the text turns out not to be an expression at all. The operators are single
  // characters, so a failed attempt costs nothing. `/` must not eat the start of a `//` comment.
  //
  // TRAP, documented rather than fixed: an identifier may contain `-`, so `a-3` is ONE identifier
  // and never reaches this level. Binary minus wants whitespace on its left: `a - 3` (and `a -3`
  // also works, since this operator consumes the `-` before the literal can claim it as a sign).
  private def additiveOp[u: P]: P[ArithmeticOperator] =
    P(StringIn("+", "-").!).map {
      case "+" => ArithmeticOperator.Add
      case _   => ArithmeticOperator.Subtract
    }

  private def multiplicativeOp[u: P]: P[ArithmeticOperator] =
    P(("*" | ("/" ~~ !"/")).!).map {
      case "*" => ArithmeticOperator.Multiply
      case _   => ArithmeticOperator.Divide
    }

  private def additive[u: P]: P[Value] = {
    P(Index ~ multiplicative ~ (additiveOp ~ multiplicative).rep ~ Index).map {
      case (start, first, rest, end) =>
        rest.foldLeft(first) { case (l, (op, r)) =>
          ArithmeticExpression(at(start, end), op, l, r): Value
        }
    }
  }

  private[parsing] def multiplicative[u: P]: P[Value] = {
    P(Index ~ arithAtom ~ (multiplicativeOp ~ arithAtom).rep ~ Index).map {
      case (start, first, rest, end) =>
        rest.foldLeft(first) { case (l, (op, r)) =>
          ArithmeticExpression(at(start, end), op, l, r): Value
        }
    }
  }

  /** B4: the atoms of the arithmetic levels. A duration literal before a bare numeric literal
    * (the latter has no cut, so `30` with no unit word after it backtracks); a literal string;
    * `constant X`; then everything `booleanAtom` admits (parenthesized expressions, `true`/`false`,
    * `get`, `invariant`, `self`, `system`, refs and lookups). `(a + b) * c` gets its grouping from
    * `booleanAtom`'s parenthesized arm, which returns whatever the ladder built.
    */
  private def arithAtom[u: P]: P[Value] = {
    P(
      // B5: keyword-led collection forms, before the literals and the bare-path atom
      collectionPredicate.map(cp => cp: Value) |
        countValue.map(cv => cv: Value) |
        durationUnitsValue.map(du => du: Value) | // BACKLOG [1.27]
        sumValue.map(sv => sv: Value) |
        oneOfValue.map(ov => ov: Value) |
        collectionMap.map(cm => cm: Value) | // 2026-11-21
        appendingValue.map(av => av: Value) | // 2026-11-25
        removingValue.map(rv => rv: Value) |
        conditionalValue.map(cv => cv: Value) |
        durationLiteral.map(dl => dl: Value) |
        calendarPeriodLiteral.map(cp => cp: Value) | // BACKLOG [1.32]
        // `NoCut` is load-bearing: `literalString` cuts after its opening quote, and
        // `booleanExprOnly` FILTERS the ladder's result -- so `when "prose"` would parse the
        // string here, fail the filter behind the cut, and never reach the deprecated-string arm.
        NoCut(literalString).map(ls => ls: Value) |
        constantRef.map(cr => cr: Value) |
        numericLiteral.map(nl => nl: Value) |
        // BACKLOG [1.26]: `x == empty` -- the operand opposite supplies the type (Reid, Q8). Before
        // `booleanAtom`, whose bare-path arm would read `empty` as an unresolvable ValueRef; after
        // `collectionPredicate`, because `none of …` is the quantifier. `NoCut` for the reason
        // `literalString` has one: `emptyValue` cuts, and a filtering caller must still backtrack.
        NoCut(emptyValue).map(ev => ev: Value) |
        booleanAtom
    )
  }

  /** B4: `30 days`, `1 hour` -- a numeric literal followed by a unit word, with a keyword-style
    * word boundary so `5 daysOfWeek` is not a duration. Public within the package so
    * `TypeParser.constant` reaches it.
    */
  private[parsing] def durationLiteral[u: P]: P[DurationLiteral] = {
    P(
      Index ~ numericLiteral ~ (StringIn(
        "nanoseconds", "nanosecond", "microseconds", "microsecond", "milliseconds", "millisecond",
        "seconds", "second", "minutes", "minute", "hours", "hour", "days", "day", "weeks", "week"
      ).! ~~ &(Keywords.isNotKeywordChar)) ~ Index
    ).map { case (start, amount, unit, end) => DurationLiteral(at(start, end), amount, unit) }
  }

  /** BACKLOG [1.32]: `1 month`, `2 years` -- a calendar period, shaped like [[durationLiteral]]
    * and tried after it. A number is REQUIRED, so a bare `month` or `year` is still a reference.
    */
  private def calendarPeriodLiteral[u: P]: P[CalendarPeriodLiteral] = {
    P(
      Index ~ numericLiteral ~ (StringIn("months", "month", "years", "year").! ~~
        &(Keywords.isNotKeywordChar)) ~ Index
    ).map { case (start, amount, unit, end) => CalendarPeriodLiteral(at(start, end), amount, unit) }
  }

  /** B4: the additive ladder, exposed for `TypeParser.constantValue`. */
  private[parsing] def arithmeticExpression[u: P]: P[Value] = additive

  // A28, widened 2026-08-14: a comparison operand — a TYPED reference, OR a bare numeric literal.
  // `get from …` and `constant <path>` are keyword-led (tried first); `numericLiteral` goes next so
  // `count > 5` parses the digits as a literal rather than falling through to `valueRef`, which
  // would try (and fail) to resolve "5" as a path; a bare path is a `ValueRef` (which may itself
  // resolve to a `Constant` at validation, so `count > MaxCount` still works) and stays LAST — it is
  // the permissive fallback. Originally this rule banned literals outright ("magic-constant
  // comparisons cannot be constructed at all"); Reid reversed that 2026-08-14 (see the doc on
  // `AST.Comparand`) because the corpus held exactly ONE named constant across 189 models, so the
  // ban had no uptake to protect. The intent survives as a StyleWarning in validation, not a parse
  // error. `!booleanLiteral` still rejects `true`/`false` as operands (they are boolean ATOMS, not
  // comparands) so `count > true` remains a parse error, while a field named `trueValue`
  // (word-boundary) is still a legal ref.
  private def comparand[u: P]: P[Comparand] = {
    P(
      getValue.map(gv => gv: Comparand) |
        constantRef.map(cr => cr: Comparand) |
        numericLiteral.map(nl => nl: Comparand) |
        // `when partial.startedAt < system.now` is an acceptance criterion of the design, so this
        // union accepts it too -- and it must precede refOrLookup for the keyword reason above.
        systemValue.map(sv => sv: Comparand) |
        refOrLookup.map(v => v.asInstanceOf[Comparand])
    )
  }

  private def lookupIndex[u: P]: P[Value] = {
    P(
      literalString.map(ls => ls: Value) |
        numericLiteral.map(nl => nl: Value) |
        getValue.map(gv => gv: Value) |
        (!booleanLiteral ~ valueRef).map(vr => vr: Value)
    )
  }

  /** A reference, OPTIONALLY extended with `at <index>[, <index>…]`.
    *
    * **`NoCut` is load-bearing and is the whole reason this works.** `Keywords.keyword` ends in
    * `./` — a CUT (`Keywords.scala:39`). Without `NoCut`, matching the word `at` commits the
    * parser, so when `comparison`'s first alternative then fails to find a comparison operator it
    * cannot fall back to `booleanAtom`, and the failure escapes all the way to the statement
    * alternation. The symptom is a bare `let n = inv at "sku"` reporting *"Expected one of ("!=" |
    * "," | "<" | … | "yield")"* at the end of a perfectly good subscript, while
    * `when inv at "sku" > 0` — where that alternative SUCCEEDS and never backtracks — works fine.
    *
    * One rule rather than two alternatives for the same reason a cut hurts here: the lookup is
    * reachable from both `comparand` and `booleanAtom`, and any arrangement that makes the parser
    * CHOOSE between "ref" and "ref at index" has to backtrack across that keyword.
    */
  private[parsing] def refOrLookup[u: P]: P[Value] = {
    P(
      Index ~ (!booleanLiteral ~ valueRef) ~
        NoCut(Keywords.keyword("at") ~ lookupIndex.rep(min = 1, Punctuation.comma)).? ~ Index
    ).map {
      case (_, vr, None, _)            => vr: Value
      case (start, vr, Some(idx), end) => LookupValue(at(start, end), vr, idx): Value
    }
  }

  // Relational operators. `StringIn` is longest-match, so `<=`/`>=` win over `<`/`>` and `!=`/`==`
  // are matched as whole tokens.
  private def comparisonOperator[u: P]: P[ComparisonOperator] = {
    P(StringIn("==", "!=", "<=", ">=", "<", ">").!).map {
      case "==" => ComparisonOperator.EQ
      case "!=" => ComparisonOperator.NE
      case "<=" => ComparisonOperator.LE
      case ">=" => ComparisonOperator.GE
      case "<"  => ComparisonOperator.LT
      case _    => ComparisonOperator.GT
    }
  }

  // A28: a boolean literal (`true`/`false`), matched with a keyword word-boundary so `truthy` is not
  // read as `true` + `thy`.
  // `private[parsing]`, not `private`: TypeParser's `constant` rule reuses this directly rather than
  // duplicating it, so a `constant` value can be a bare boolean literal too.
  private[parsing] def booleanLiteral[u: P]: P[BooleanLiteral] = {
    P(
      Index ~ (Keywords.keyword("true").map(_ => true) | Keywords
        .keyword("false")
        .map(_ => false)) ~ Index
    ).map { case (start, b, end) => BooleanLiteral(at(start, end), b) }
  }

  // A28: an atom of the boolean-expression sub-language: a boolean literal (`true`/`false`), a
  // parenthesized boolean expression (for grouping / precedence override), or a bare boolean-typed
  // reference (`get from …` or a bare path). Comparison operands are NOT parsed here — they are
  // `comparand` (refs plus a bare `NumericLiteral`, since Reid reversed A28's ref-only rule
  // 2026-08-14); a boolean atom is the operand of `and`/`or`/`not` or a standalone boolean.
  // `booleanLiteral` precedes `valueRef` so `true`/`false` are literals here; `valueRef` stays last
  // (permissive bare path). Non-boolean value atoms (literal strings, constructors, prompt values)
  // are handled by `value` directly, before the boolean sub-language, so they never reach here.
  /** `invariant X` / `invariant X with <expr>` as a boolean atom.
    *
    * MUST precede `valueRef` below: `valueRef` would happily take `invariant` as an ordinary
    * identifier, which is exactly the mis-parse this fixes — the author got "expected a comparison
    * operator" pointing at the END of the keyword.
    */
  private def invariantCondition[u: P]: P[InvariantCondition] = {
    P(
      Index ~ Keywords.invariant ~/ pathIdentifier ~ (Keywords.`with` ~ value).? ~ Index
    ).map { case (start, pid, arg, end) =>
      val loc = at(start, end)
      InvariantCondition(loc, InvariantRef(loc, pid), arg)
    }
  }

  private def booleanAtom[u: P]: P[Value] = {
    P(
      booleanLiteral.map(bl => bl: Value) |
        // BACKLOG [1.27]: a FULL value in parentheses, so `(a otherwise b) + 1` can be written;
        // `otherwise` sits above `booleanExpr`, which is all the parentheses used to admit.
        (Punctuation.roundOpen ~ value ~ Punctuation.roundClose) |
        getValue.map(gv => gv: Value) |
        invariantCondition.map(ic => ic: Value) |
        selfValue.map(sv => sv: Value) | // before valueRef: `self` is a keyword, not a path
        systemValue.map(sv => sv: Value) | // same reason as `self`
        refOrLookup
    )
  }

  // A54: `(command|event|query|result|record <path>)(<args>)`. Positional args (a bare `value`) or
  // named args (`id = value`); ordering (positional before named) is enforced at validation time.
  private def constructorArg[u: P]: P[ConstructorArg] = {
    P(
      Index ~ (
        (identifier ~ Punctuation.equalsSign ~/ value).map { case (id, v) =>
          (Some(id): Option[Identifier], v)
        } |
          value.map(v => (None: Option[Identifier], v))
      ) ~ Index
    ).map { case (start, (name, v), end) => ConstructorArg(at(start, end), name, v) }
  }

  private def constructor[u: P]: P[Constructor] = {
    P(
      Index ~ (messageRef.map(mr => mr: MessageRef | RecordRef) |
        recordRef.map(rr => rr: MessageRef | RecordRef)) ~
        Punctuation.roundOpen ~/ constructorArg.rep(0, Punctuation.comma) ~
        Punctuation.roundClose ~/ Index
    )./.map { case (start, ref, args, end) =>
      Constructor(at(start, end), ref, args.toSeq)
    }
  }

  // A24: `call function <path>(<args>)` — call a pure function to get its result value. `functionRef`
  // consumes the leading `function` keyword; args reuse `constructorArg` (positional then named).
  // "Functions only" is enforced by the `functionRef` target; empty `()` is allowed (no-input function).
  private def callValue[u: P]: P[Call] = {
    P(
      Index ~ Keywords.call ~/ functionRef ~
        Punctuation.roundOpen ~/ constructorArg.rep(0, Punctuation.comma) ~
        Punctuation.roundClose ~/ Index
    )./.map { case (start, fnRef, args, end) =>
      Call(at(start, end), fnRef, args.toSeq)
    }
  }

  /** `ask query Foo of entity Bar` -- a request whose answer is a value.
    *
    * The operand is a `queryRef` SPECIFICALLY, not a general messageRef, so "ask takes a query" is
    * structural: asking a command cannot be built, only mis-parsed, and the resulting message names
    * the shape the author actually wrote. Validation still reports an unresolved query and a query
    * that declares no `replies`, since neither is decidable here.
    */
  private def askValue[u: P]: P[Ask] = {
    // The query's field values are written as a constructor's (riddl-models, 2026-11-18), with the
    // parentheses omitted for the bare form, as `create` omits them. Arity and field checks live in
    // ValidationPass, which reuses the Constructor rules; a parser error() would preempt them.
    P(
      Index ~ Keywords.ask ~/ queryRef ~
        (Punctuation.roundOpen ~/ constructorArg.rep(0, Punctuation.comma) ~
          Punctuation.roundClose).? ~ of ~/ processorRef ~/ Index
    )./.map { case (start, qRef, args, pRef, end) =>
      Ask(at(start, end), qRef, pRef, args.map(_.toSeq).getOrElse(Seq.empty))
    }
  }

  /** `initiate <processor>[(args)]` -- bring an instance into being and yield its identity.
    *
    * Parens are OPTIONAL and present exactly when there are arguments (Reid, 2026-08-13: one
    * keyword, not two). ARITY IS NOT CHECKED HERE -- a parser error() preempts the whole pass
    * chain, so the argument diagnostics live in ValidationPass, which is also the only place that
    * has resolved `on init`.
    */
  private def createValue[u: P]: P[Create] = {
    // `create` is canonical (Reid, 2026-11-16); `initiate` is its deprecated spelling, CONSUMED
    // into the same node. The alternation is FACTORED -- one `.!` capture across both keywords --
    // because `Keywords.keyword` ends in a cut (the `streamlet`/`processor` lesson).
    P(
      Index ~ (Keywords.create | Keywords.initiate).! ~/ processorRef ~
        (Punctuation.roundOpen ~/ constructorArg.rep(0, Punctuation.comma) ~
          Punctuation.roundClose).? ~/ Index
    )./.map { case (start, kw, pRef, args, end) =>
      if kw.trim == Keyword.initiate then
        deprecation(
          at(start, start + Keyword.initiate.length),
          s"The `initiate` keyword is deprecated; use `create ${pRef.format}` instead",
          code = Option(RuleId.InitiateKeyword),
          autoFixable = true
        )
      end if
      Create(at(start, end), pRef, args.map(_.toSeq).getOrElse(Seq.empty))
    }
  }

  // A45/A45b: `get from (input <ref> | state <ref>)`. The ref parsers already consume their leading
  // keyword (`input`/aliases, `state`).
  private def getValue[u: P]: P[GetValue] = {
    P(
      Index ~ Keywords.get ~/ from ~/ (inputRef.map(ir => ir: InputRef | StateRef) |
        stateRef.map(sr => sr: InputRef | StateRef)) ~/ Index
    )./.map { case (start, source, end) => GetValue(at(start, end), source) }
  }

  // `self` -- the running processor instance. `self.id` is parsed as ONE value rather than as a
  // path walk, because the anchor is a keyword and not a name in scope; the FIELD then types
  // through the synthesized aggregation, which is what lets `let me = self; me.id` work.
  // MUST precede `valueRef` in `booleanAtom`: `self` is not a `definitionKeywords` entry, so
  // `valueRef`'s permissive bare-path parser would otherwise happily consume it as an ordinary
  // identifier.
  private def selfValue[u: P]: P[SelfValue] = {
    P(
      Index ~ Keywords.self ~ (Punctuation.dot ~ identifier).? ~ Index
    )./.map { case (start, field, end) => SelfValue(at(start, end), field) }
  }

  // `system` -- values supplied by the running system. The exact parallel of `selfValue`, and it
  // carries the SAME ordering constraint: `system` is not a `definitionKeywords` entry, so it must
  // precede `valueRef` or the permissive bare-path parser consumes it as an ordinary identifier.
  private def systemValue[u: P]: P[SystemValue] = {
    // NO CUT, unlike `selfValue`, and the difference is load-bearing: `systemValue` is also an arm
    // of `comparand`, and `comparison` tries `comparand ~ operator` -- so a cut here commits to the
    // comparison and turns `set x to system.now` into "Expected one of (!= | < | <= | == | > | >=)"
    // at the end of the statement. `self` never faced this because SelfValue is not a Comparand.
    // Error quality is unaffected: `system.bogus` still parses and `checkSystemMember` reports it.
    P(
      Index ~ Keywords.system ~ (Punctuation.dot ~ identifier).? ~ Index
    ).map { case (start, field, end) => SystemValue(at(start, end), field) }
  }

  // A54: a bare path identifier naming a value in scope. Resolved to a let-local, message field,
  // state field, or (in a return) a function input at validation time.
  protected def valueRef[u: P]: P[ValueRef] = {
    P(Index ~ pathIdentifier ~ Index).map { case (start, pid, end) =>
      ValueRef(at(start, end), pid)
    }
  }

  // A45: `put <value> to output <ref>`. Scope-gated to Context (application) handlers by putStatements.
  private def putStatement[u: P]: P[PutStatement] = {
    P(
      Index ~ Keywords.put ~/ value ~ to ~/ outputRef ~/ Index
    )./.map { case (start, v, out, end) => PutStatement(at(start, end), v, out) }
  }

  // A57: `return <value>`. Scope-gated to Function bodies by returnStatements.
  private def returnStatement[u: P]: P[ReturnStatement] = {
    P(
      Index ~ Keywords.`return` ~/ value ~/ Index
    )./.map { case (start, v, end) => ReturnStatement(at(start, end), v) }
  }

  /** `terminate <target> [with (args)]` -- end the instance denoted by `target`.
    *
    * `target` is a VALUE (Reid, 2026-08-15), not a `processorRef`: it must be typed `Id(entity E)`
    * and the entity terminated is derived from that type. See [[AST.TerminateStatement]] for why,
    * and for why a singleton's `Id` -- which is legal, and exists so messages can be SENT to it --
    * is nonetheless not a legal `terminate` target.
    *
    * Arguments sit behind a `with` separator rather than bare parentheses, because
    * `terminate order.id("x")` reads as a call on `id`. `with ()` parses: an empty list is accepted
    * rather than made an error, since the grammar is not the place to encode arity.
    *
    * NEITHER the target's TYPE nor the argument ARITY is checked here -- a parser error() preempts
    * the whole pass chain, so both diagnostics live in ValidationPass, which is also the only place
    * that has the target's resolved type and the target entity's `on term`.
    */
  private def terminateStatement[u: P]: P[TerminateStatement] = {
    P(
      Index ~ Keywords.terminate ~/ value ~
        (Keywords.`with` ~/ Punctuation.roundOpen ~/ constructorArg.rep(0, Punctuation.comma) ~
          Punctuation.roundClose).? ~ Index
    )./.map { case (start, target, args, end) =>
      TerminateStatement(at(start, end), target, args.map(_.toSeq).getOrElse(Seq.empty))
    }
  }

  private def backTickEllipsis[u: P]: P[Unit] = { P("```") }

  private def codeStatement[u: P]: P[CodeStatement] = {
    P(
      Index ~ backTickEllipsis ~ Index ~ StringIn("scala", "java", "python", "mojo").! ~ Index ~
        until3('`', '`', '`') ~ Index
    ).map { case (at1, at2, lang, at3, contents, at4) =>
      CodeStatement(at(at1, at4), LiteralString(at(at2, at3), lang), contents)
    }
  }

  // Per-clause subtractions compose with the processor context (added in `statement`). These MUST
  // be `def`s (not vals) — a fastparse `P[T]` is a parsing run, not a reusable parser, so a val
  // would execute at its definition position and corrupt the alternation. A banned statement is
  // rejected by matching its keyword and cutting, so the error is reported at the offending keyword
  // with a clear message rather than as a downstream "expected }".
  private def messagingStatements[u: P](set: StatementsSet): P[Statements] =
    if set.clause == ClauseRestriction.ActivationClause then
      // Ban ALL outbound/identity messaging uniformly so each gives the same clear message
      // (send/tell live here; reply/morph/become are otherwise added by `statement` for entities).
      (P(
        Keywords.send | Keywords.tell | Keywords.`yield` | Keywords.reply | Keywords.morph |
          Keywords.become
      ) ~/ Fail.opaque(
        "'send'/'tell'/'yield'/'reply'/'morph'/'become' are not allowed in an " +
          "'on activate'/'on passivate' clause; activation and passivation must be side-effect-free"
      )).asInstanceOf[P[Statements]]
    else if set.processor == ProcessorKind.Function then
      // A26: a Function is pure — no outbound messaging. (reply/morph/become are already not offered
      // to a function by `statement`; set is banned in `setStatements`.)
      (P(Keywords.send | Keywords.tell | Keywords.forward) ~/ Fail.opaque(
        "'send'/'tell'/'forward' are not allowed in a function body; a function is pure — messaging " +
          "happens in the calling on-clause based on the function's result"
      )).asInstanceOf[P[Statements]]
    else (sendStatement | tellStatement | forwardStatement).asInstanceOf[P[Statements]]

  // A26: a Function is pure — it may not write entity state, so `set` is rejected in a function body.
  // `append`/`remove` are state writes of the same kind and ride the same ban (2026-09-14).
  private def setStatements[u: P](set: StatementsSet): P[Statements] =
    if set.processor == ProcessorKind.Function then
      (P(Keywords.set | Keywords.append | Keywords.remove) ~/ Fail.opaque(
        "'set'/'append'/'remove' are not allowed in a function body; a function is pure — the " +
          "on-clause effects state based on the function's returned result"
      )).asInstanceOf[P[Statements]]
    else (theSetStatement | appendStatement | removeStatement).asInstanceOf[P[Statements]]

  private def guardStatements[u: P](set: StatementsSet): P[Statements] =
    if set.clause == ClauseRestriction.EventClause then
      (P(Keywords.error | Keywords.require) ~/ Fail.opaque(
        "'require'/'error' are not allowed in an 'on event' clause; events must always be accepted"
      )).asInstanceOf[P[Statements]]
    else (errorStatement | requireStatement).asInstanceOf[P[Statements]]

  // A45: `put ... to output ...` is allowed only in a Context (application) handler; banned
  // elsewhere at the keyword with a clear message (inverse of A26's function bans).
  /** B2: the four storage statements are REPOSITORY-only, banned elsewhere at the keyword with a
    * message that says why -- `put`'s pattern (A45) and `return`'s (A57).
    */
  private def storageStatements[u: P](set: StatementsSet): P[Statements] =
    if set.processor == ProcessorKind.Repository then
      (storeStatement | upsertStatement | updateStatement | deleteStatement)
        .asInstanceOf[P[Statements]]
    else
      (P(Keywords.store | Keywords.upsert | Keywords.update | Keywords.delete) ~/ Fail.opaque(
        "'store'/'upsert'/'update'/'delete' are only allowed in a repository handler; they " +
          "operate on the repository's schema, which only a repository has"
      )).asInstanceOf[P[Statements]]

  private def putStatements[u: P](set: StatementsSet): P[Statements] =
    if set.processor == ProcessorKind.Context then putStatement.asInstanceOf[P[Statements]]
    else
      (P(Keywords.put) ~/ Fail.opaque(
        "'put' is only allowed in an application (context) handler; it publishes a value to a UI " +
          "output which only exists in an application context"
      )).asInstanceOf[P[Statements]]

  // A57: `return ...` is allowed only in a Function body; banned elsewhere at the keyword.
  private def returnStatements[u: P](set: StatementsSet): P[Statements] =
    if set.processor == ProcessorKind.Function then returnStatement.asInstanceOf[P[Statements]]
    else
      (P(Keywords.`return`) ~/ Fail.opaque(
        "'return' is only allowed in a function body; it returns the function's result value"
      )).asInstanceOf[P[Statements]]

  private def anyDefStatements[u: P](set: StatementsSet): P[Statements] = {
    P(
      // GROUP 1: Control flow statements
      whenStatement(set) | matchStatement(set) | foreachStatement(set) |
        // GROUP 2: Common message operations (suppressed under ActivationClause)
        messagingStatements(set) |
        // GROUP 3: Variable operations (set is banned in a pure Function body — see setStatements)
        setStatements(set) | letStatement |
        // GROUP 3b: Boundary value operations, scope-gated (A45 put -> Context; A57 return -> Function)
        putStatements(set) | returnStatements(set) | terminateStatement |
        // GROUP 3c: B2's repository storage statements, scope-gated like `put` and `return`
        storageStatements(set) |
        // GROUP 4: General statements (`do` is canonical; `prompt` is a deprecated synonym); B7's
        // `log` is deterministic, allowed everywhere, and sits here beside them.
        doStatement | promptStatement | logStatement | codeStatement |
        // GROUP 5: Error handling and preconditions (suppressed under EventClause)
        guardStatements(set) | comment
    ).asInstanceOf[P[Statements]]
  }

  def statement[u: P](set: StatementsSet): P[Statements] = {
    val base = anyDefStatements(set)
    // Under an ActivationClause the outbound/identity statements (reply/morph/become) are
    // suppressed too (send/tell are already suppressed in anyDefStatements) — activation and
    // passivation must be side-effect-free. Otherwise add the processor's extras as before.
    if set.clause == ClauseRestriction.ActivationClause then base
    else
      set.processor match {
        case ProcessorKind.Entity =>
          base | morphStatement | becomeStatement | yieldStatement | replyStatement
        // A26: a Function is pure. send/tell/set are banned inside `base`; morph/become/yield/reply
        // are caught here (appended after `base`, so valid statements match first) with a clear
        // message.
        case ProcessorKind.Function =>
          base | (P(
            Keywords.morph | Keywords.become | Keywords.`yield` | Keywords.reply
          ) ~/ Fail.opaque(
            "'morph'/'become'/'yield'/'reply' are not allowed in a function body; a function is " +
              "pure and may not change entity state or yield"
          )).asInstanceOf[P[Statements]]
        case ProcessorKind.Context    => base | yieldStatement | replyStatement
        case ProcessorKind.Repository => base | yieldStatement | replyStatement
        case _                        => base
      }
  }

  private def setOfStatements[u: P](set: StatementsSet): P[Seq[Statements]] = {
    P(statement(set).rep(0))./
  }

  def pseudoCodeBlock[u: P](set: StatementsSet): P[Seq[Statements]] = {
    P(
      undefined(Seq.empty[Statements]) |
        // Allow { ??? }, { // comment ??? }, { ??? // comment }, { // c1 ??? // c2 }
        (open ~ comment.rep(0) ~ undefined(Seq.empty[Statements]) ~ comment.rep(0) ~ close).map {
          case (before, _, after) => before ++ after
        } |
        (statement(set) | comment)./.rep(1) |
        (open ~ (statement(set) | comment)./.rep(1) ~ close)
    )
  }
}
