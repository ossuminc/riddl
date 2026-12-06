/*
 * Copyright 2019-2026 Ossum Inc.
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package com.ossuminc.riddl.passes.validate

import com.ossuminc.riddl.language.{Messages, RuleId}
import com.ossuminc.riddl.language.Messages.Message
import com.ossuminc.riddl.language.parsing.RiddlParserInput
import com.ossuminc.riddl.passes.Riddl
import com.ossuminc.riddl.utils.{CommonOptions, pc}

import org.scalatest.TestData

/** Typing the collection value forms (Reid, 2026-11-25): `appending x to xs`, `removing x from
  * xs` and `removing from xs where k == v`.
  *
  * Each case yields `Done(f = <arg>)` with `f` declared `<fieldType>`, so a form's TYPE is tested
  * by what it may fill, through the existing assignability check and the optional-for-required
  * Advisory -- the harness `CollectionMapTest` uses. Every case asserts the model's WHOLE error
  * list, so a fixture that failed to parse or resolve could not pass vacuously.
  */
class CollectionValueFormsTest extends AbstractValidatingTest {

  private def messages(src: String, td: TestData, tips: Boolean = false): Seq[Message] =
    var out: Seq[Message] = Seq.empty
    pc.withOptions(CommonOptions.default.copy(provideTips = tips)) { _ =>
      out = Riddl.parseAndValidate(RiddlParserInput(src, td), shouldFailOnError = false) match
        case Right(result) => result.messages
        case Left(msgs)    => msgs
    }
    out

  private def of(msgs: Seq[Message], rule: RuleId): Seq[Message] = msgs.filter(_.ruleId.contains(rule))
  private def errors(msgs: Seq[Message]): Seq[Message] = msgs.filter(_.kind == Messages.Error)
  private def clue(msgs: Seq[Message]): String = msgs.map(_.format).mkString("\n")

  /** In scope: `g` (the `Go` command: `r`, `sku`, `ro`) and the state `E.S`, described by the
    * record `E.F`.
    */
  private def model(fieldType: String, arg: String, letLine: String = ""): String =
    s"""domain D is { context C is {
       |  record Receipt is { sku: String, qty: Integer, note: String? } with { briefly "r" }
       |  type Receipts is C.Receipt+ with { briefly "rs" }
       |  type MaybeReceipts is C.Receipt* with { briefly "mrs" }
       |  type MaybeReceipt is C.Receipt? with { briefly "mr" }
       |  type RSet is set of C.Receipt with { briefly "set" }
       |  record Line is { n: Natural } with { briefly "l" }
       |  command Go yields event Done is {
       |    r: C.Receipt, sku: String, ro: C.Receipt?, mr: C.MaybeReceipt
       |  } with { briefly "c" }
       |  event Done is { f: $fieldType } with { briefly "e" }
       |  entity E is {
       |    record F is {
       |      rs: C.Receipt*, plus: C.Receipt+, named: C.Receipts, ns: Integer*, nats: C.Line*,
       |      m: mapping from String to C.Receipt, some: C.Receipt{,3}, few: C.Receipt{2,3},
       |      st: set of C.Receipt, sq: sequence of C.Receipt, tb: table of C.Receipt of [3, 3],
       |      gr: graph of C.Receipt, rp: replica of Integer, ast: C.RSet
       |    } with { briefly "f" }
       |    state S of record E.F
       |    inlet I is command Go
       |    outlet O is event Done
       |    handler H is {
       |      on g: command Go is {
       |        $letLine
       |        yield event Done(f = $arg)
       |      }
       |      on other is { error "x" }
       |    }
       |  }
       |} }
       |""".stripMargin

  private def run(fieldType: String, arg: String, td: TestData): Seq[Message] =
    messages(model(fieldType, arg), td)

  /** No Error and no optional-for-required Advisory. */
  private def mustBeClean(fieldType: String, arg: String, td: TestData): Unit =
    val msgs = run(fieldType, arg, td)
    withClue(clue(msgs)) {
      errors(msgs) mustBe empty
      of(msgs, RuleId.OptionalForRequired) mustBe empty
    }

  /** Exactly one Error, and it is `rule`. */
  private def mustErrorOnce(fieldType: String, arg: String, rule: RuleId, td: TestData): Message =
    val msgs = run(fieldType, arg, td)
    withClue(clue(msgs)) {
      errors(msgs).size mustBe 1
      errors(msgs).head.ruleId mustBe Some(rule)
    }
    errors(msgs).head

  "the collection value forms" should {

    "appending to a T* fills a T+" in { (td: TestData) =>
      mustBeClean("C.Receipt+", "(appending g.r to E.S.rs)", td)
    }

    "removing from a T+ does not fill a T+" in { (td: TestData) =>
      val msgs = run("C.Receipt+", "(removing g.r from E.S.plus)", td)
      withClue(clue(msgs)) {
        errors(msgs) mustBe empty
        of(msgs, RuleId.OptionalForRequired).size mustBe 1
      }
      // ...while it fills a T* silently.
      mustBeClean("C.Receipt*", "(removing g.r from E.S.plus)", td)
    }

    "the keyed removing types its key" in { (td: TestData) =>
      mustErrorOnce(
        "C.Receipt*", "(removing from E.S.rs where sku == 3)", RuleId.ValueTypeMismatch, td
      )
      val m = mustErrorOnce(
        "C.Receipt*", "(removing from E.S.rs where sku == g.r)", RuleId.ValueTypeMismatch, td
      )
      m.message must include("sku")
      mustBeClean("C.Receipt*", "(removing from E.S.rs where sku == g.sku)", td)
    }

    "a literal is held to its own judge, not loose numeric assignability" in { (td: TestData) =>
      mustErrorOnce("Integer*", "(appending 1.5 to E.S.ns)", RuleId.NotWholeNumber, td)
      mustErrorOnce("Integer*", "(removing 1.5 from E.S.ns)", RuleId.NotWholeNumber, td)
      mustErrorOnce("C.Line*", "(removing from E.S.nats where n == -1)", RuleId.NotNatural, td)
      mustErrorOnce(
        "C.Receipt*", "(removing from E.S.rs where qty == 1.5)", RuleId.NotWholeNumber, td
      )
      mustBeClean("Integer+", "(appending 3 to E.S.ns)", td)
      mustBeClean("C.Line*", "(removing from E.S.nats where n == 2)", td)
    }

    "an unknown key is reported" in { (td: TestData) =>
      mustErrorOnce(
        "C.Receipt*", "(removing from E.S.rs where nope == \"x\")", RuleId.CollectionKeyNotAField, td
      )
    }

    "a wrong element type is reported" in { (td: TestData) =>
      mustErrorOnce("C.Receipt*", "(appending g.sku to E.S.rs)", RuleId.ValueTypeMismatch, td)
      mustErrorOnce("C.Receipt*", "(removing g.sku from E.S.rs)", RuleId.ValueTypeMismatch, td)
    }

    "a non-collection or optional source is reported" in { (td: TestData) =>
      mustErrorOnce("C.Receipt+", "(appending g.r to g.r)", RuleId.NotACollection, td)
      mustErrorOnce("C.Receipt+", "(appending g.r to g.ro)", RuleId.NotACollection, td)
      mustErrorOnce("C.Receipt*", "(removing g.r from g.ro)", RuleId.NotACollection, td)
    }

    "a mapping source is reported" in { (td: TestData) =>
      val m = mustErrorOnce("C.Receipt+", "(appending g.r to E.S.m)", RuleId.NotACollection, td)
      m.message must include("appended to")
      m.message must include("a mapping is read with 'at'")
      val r = mustErrorOnce(
        "C.Receipt*", "(removing from E.S.m where sku == g.sku)", RuleId.NotACollection, td
      )
      r.message must include("removed from")
    }

    "an aliased source reads through the name" in { (td: TestData) =>
      mustBeClean("C.Receipt+", "(appending g.r to E.S.named)", td)
      // Removing from a `Receipts` (a `Receipt+`) may leave it empty.
      val msgs = run("C.Receipt+", "(removing g.r from E.S.named)", td)
      withClue(clue(msgs)) {
        errors(msgs) mustBe empty
        of(msgs, RuleId.OptionalForRequired).size mustBe 1
      }
    }

    "a range source adjusts its minimum" in { (td: TestData) =>
      // `{,3}` appended is `{1,4}`, which fills a T+ without the Advisory ...
      mustBeClean("C.Receipt+", "(appending g.r to E.S.some)", td)
      // ... and `{2,3}` removed from is `{,3}`, which may be empty.
      val msgs = run("C.Receipt+", "(removing g.r from E.S.few)", td)
      withClue(clue(msgs)) {
        errors(msgs) mustBe empty
        of(msgs, RuleId.OptionalForRequired).size mustBe 1
      }
    }
  }

  "a bare element where a collection is expected" should {

    "be an Error as a T+ constructor argument" in { (td: TestData) =>
      val m = mustErrorOnce("C.Receipt+", "g.r", RuleId.ElementForCollection, td)
      m.message must include("is a single element")
      of(run("C.Receipt+", "g.r", td), RuleId.ValueTypeMismatch) mustBe empty
    }

    "be an Error via set into an inline T+ field" in { (td: TestData) =>
      val msgs = messages(model("C.Receipt*", "E.S.rs", "set field E.S.plus to g.r"), td)
      withClue(clue(msgs)) {
        of(msgs, RuleId.ElementForCollection).size mustBe 1
        errors(msgs).size mustBe 1
      }
    }

    "be an Error as a return value whose element type is predefined" in { (td: TestData) =>
      // `returns` names a Type, so the identity comparison in `validateReturn` judges a NAMED
      // element first (`Receipt` for a `Receipts` is a `stmt-return-type-mismatch`, below); the
      // type-expression fallback -- and so this rule -- runs only when the value has no named type.
      def fn(returns: String, value: String): String =
        s"""domain D is { context C is {
           |  record Receipt is { sku: String, qty: Integer } with { briefly "r" }
           |  type Receipts is C.Receipt+ with { briefly "rs" }
           |  type Names is String+ with { briefly "ns" }
           |  record In is { r: C.Receipt, n: String } with { briefly "i" }
           |  function F is {
           |    requires record C.In
           |    returns type $returns
           |    return $value
           |  } with { briefly "f" }
           |} }
           |""".stripMargin
      val msgs = messages(fn("C.Names", "n"), td)
      withClue(clue(msgs)) {
        of(msgs, RuleId.ElementForCollection).size mustBe 1
        errors(msgs).size mustBe 1
      }
      val named = messages(fn("C.Receipts", "r"), td)
      withClue(clue(named)) {
        errors(named).size mustBe 1
        errors(named).head.ruleId mustBe Some(RuleId.ReturnTypeMismatch)
      }
    }

    "not be reported for empty, a prompt, a collection or an appending" in { (td: TestData) =>
      def none(fieldType: String, arg: String): Unit =
        val msgs = run(fieldType, arg, td)
        withClue(clue(msgs)) {
          of(msgs, RuleId.ElementForCollection) mustBe empty
          errors(msgs) mustBe empty
        }
      none("C.Receipt*", "empty")
      none("C.Receipt+", "prompt(\"all receipts\")")
      none("C.Receipt*", "E.S.rs")
      none("C.Receipt+", "(appending g.r to E.S.rs)")
    }

    "leave a wrong element type to the mismatch rule" in { (td: TestData) =>
      mustErrorOnce("C.Receipt+", "g.sku", RuleId.ValueTypeMismatch, td)
      of(run("C.Receipt+", "g.sku", td), RuleId.ElementForCollection) mustBe empty
    }

    "not be reported into a mapping" in { (td: TestData) =>
      val msgs = run("mapping from String to C.Receipt", "g.r", td)
      of(msgs, RuleId.ElementForCollection) mustBe empty
    }
  }
  "the source of appending or removing (2026-12-05 review)" should {

    "refuse a bare 'empty' as untyped, in all three forms" in { (td: TestData) =>
      val a = mustErrorOnce("C.Receipt+", "(appending g.r to empty)", RuleId.EmptyUntyped, td)
      a.message must include("the collection of 'appending'")
      mustErrorOnce("C.Receipt*", "(removing g.r from empty)", RuleId.EmptyUntyped, td)
      mustErrorOnce(
        "C.Receipt*", "(removing from empty where sku == g.sku)", RuleId.EmptyUntyped, td
      )
    }

    "accept 'empty T' naming a collection type, and judge the element against it" in {
      (td: TestData) =>
        mustBeClean("C.Receipt+", "(appending g.r to empty C.MaybeReceipts)", td)
        mustBeClean("C.Receipt*", "(removing g.r from empty C.MaybeReceipts)", td)
        mustBeClean("C.Receipt*", "(removing from empty C.MaybeReceipts where sku == g.sku)", td)
        // Typed, so the wrong element is seen -- what the bare form hid.
        mustErrorOnce(
          "C.Receipt+", "(appending g.sku to empty C.MaybeReceipts)", RuleId.ValueTypeMismatch, td
        )
    }

    "refuse every collection but T*, T+ and T{n,m}" in { (td: TestData) =>
      for src <- Seq("E.S.st", "E.S.sq", "E.S.tb", "E.S.gr", "E.S.ast") do
        val m = mustErrorOnce("C.Receipt+", s"(appending g.r to $src)", RuleId.NotACollection, td)
        m.message must include("only 'T*', 'T+' and 'T{n,m}' can be edited")
        m.message must include("appended to")
      val r = mustErrorOnce(
        "C.Receipt*", "(removing from E.S.tb where sku == g.sku)", RuleId.NotACollection, td
      )
      r.message must include("removed from")
      mustErrorOnce("C.Receipt*", "(removing g.r from E.S.st)", RuleId.NotACollection, td)
      mustErrorOnce("Integer+", "(appending 3 to E.S.rp)", RuleId.NotACollection, td)
    }
  }

  "an 'empty' element or key value (2026-12-05 review)" should {

    "be judged by the minimum-cardinality-zero rule" in { (td: TestData) =>
      val a = mustErrorOnce("C.Receipt*", "(appending empty to E.S.rs)", RuleId.EmptyNotAllowed, td)
      a.message must include("the element appended to 'E.S.rs'")
      mustErrorOnce("C.Receipt*", "(removing empty from E.S.rs)", RuleId.EmptyNotAllowed, td)
      val k = mustErrorOnce(
        "C.Receipt*", "(removing from E.S.rs where qty == empty)", RuleId.EmptyNotAllowed, td
      )
      k.message must include("key field 'qty'")
    }

    "stay legal for a key field that may be empty" in { (td: TestData) =>
      mustBeClean("C.Receipt*", "(removing from E.S.rs where note == empty)", td)
    }
  }

  "an element for a NAMED collection argument (2026-12-05 review)" should {

    "be one Error, the named mismatch, not two" in { (td: TestData) =>
      val msgs = run("C.Receipts", "g.r", td)
      withClue(clue(msgs)) {
        errors(msgs).map(_.ruleId) mustBe Seq(Some(RuleId.ArgumentTypeMismatch))
        of(msgs, RuleId.OptionalForRequired) mustBe empty
      }
    }

    "be one Error and no Advisory for a named optional element" in { (td: TestData) =>
      val msgs = run("C.Receipts", "g.mr", td)
      withClue(clue(msgs)) {
        errors(msgs).map(_.ruleId) mustBe Seq(Some(RuleId.ArgumentTypeMismatch))
        of(msgs, RuleId.OptionalForRequired) mustBe empty
      }
    }

    "leave a matching named collection clean" in { (td: TestData) =>
      mustBeClean("C.Receipts", "E.S.named", td)
    }
  }

  "an optional element where a T+ is expected (2026-12-05 review)" should {

    "draw the Error alone as a constructor argument" in { (td: TestData) =>
      val msgs = run("C.Receipt+", "g.ro", td)
      withClue(clue(msgs)) {
        errors(msgs).map(_.ruleId) mustBe Seq(Some(RuleId.ElementForCollection))
        of(msgs, RuleId.OptionalForRequired) mustBe empty
      }
    }

    "draw the Error alone as a return value" in { (td: TestData) =>
      val src =
        """domain D is { context C is {
          |  type Names is String+ with { briefly "ns" }
          |  record In is { mn: String? } with { briefly "i" }
          |  function F is {
          |    requires record C.In
          |    returns type C.Names
          |    return mn
          |  } with { briefly "f" }
          |} }
          |""".stripMargin
      val msgs = messages(src, td)
      withClue(clue(msgs)) {
        errors(msgs).map(_.ruleId) mustBe Seq(Some(RuleId.ElementForCollection))
        of(msgs, RuleId.OptionalForRequired) mustBe empty
      }
    }

    "draw the Error alone as a 'put' value" in { (td: TestData) =>
      val src =
        """domain D is {
          |  application context App is {
          |    type Names is String+ with { briefly "ns" }
          |    command Refresh is { mn: String? } with { briefly "cmd" }
          |    group Main is {
          |      output Panel presents type App.Names
          |    } with { briefly "g" }
          |    handler Screen is {
          |      on c: command Refresh { put c.mn to output Panel }
          |    } with { briefly "h" }
          |  } with { briefly "c" }
          |} with { briefly "d" }
          |""".stripMargin
      val msgs = messages(src, td)
      withClue(clue(msgs)) {
        of(msgs, RuleId.ElementForCollection).size mustBe 1
        errors(msgs).map(_.ruleId) mustBe Seq(Some(RuleId.ElementForCollection))
        of(msgs, RuleId.OptionalForRequired) mustBe empty
      }
    }

    "name the typed empty spelling in its suggestion" in { (td: TestData) =>
      // Suggestions are stripped unless tips are on.
      val msgs = messages(model("C.Receipt+", "g.r"), td, tips = true)
      val m = of(msgs, RuleId.ElementForCollection).head
      m.suggestion must include("'appending g.r to empty <CollectionType>' when there is none yet")
    }
  }

  "an optional element appended (2026-12-05 review)" should {

    "draw the optional-for-required Advisory, and no Error" in { (td: TestData) =>
      val msgs = run("C.Receipt+", "(appending g.ro to E.S.rs)", td)
      withClue(clue(msgs)) {
        errors(msgs) mustBe empty
        of(msgs, RuleId.OptionalForRequired).size mustBe 1
      }
      mustBeClean("C.Receipt+", "(appending g.r to E.S.rs)", td)
    }
  }
}
