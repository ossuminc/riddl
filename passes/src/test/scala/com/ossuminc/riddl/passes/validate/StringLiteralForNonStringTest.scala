/*
 * Copyright 2019-2026 Ossum Inc.
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package com.ossuminc.riddl.passes.validate

import com.ossuminc.riddl.language.Messages.Messages
import com.ossuminc.riddl.language.RuleId
import com.ossuminc.riddl.language.parsing.RiddlParserInput
import com.ossuminc.riddl.utils.{CommonOptions, pc}
import org.scalatest.TestData

/** A string LITERAL where the position's type is a record, a number or a Boolean is a
  * `value-type-mismatch` (synapify, 2026-11-24).
  *
  * reactive-bbq's projectors wrote `let entry: type SalesReportEntry = "new SalesReportEntry from
  * event"` and riddlc said nothing: a string literal was judged only against the ISO-8601 time
  * types. No record admits a string, and prose standing in for a value is spelled `prompt("…")`.
  *
  * The refusal mirrors `refuseNumberFor`: it fires only for shapes that UNAMBIGUOUSLY do not take a
  * string. Types with a plausible string literal form (dates, `UUID`, `URI`, patterns,
  * enumerations, alternations) stay with the rules that already govern them.
  */
class StringLiteralForNonStringTest extends AbstractValidatingTest {

  private def messagesFor(src: String, td: TestData): Messages =
    var captured: Messages = List.empty
    pc.withOptions(CommonOptions(showStyleWarnings = false, showWarnings = false, provideTips = true)) { _ =>
      parseAndValidateDomain(RiddlParserInput(src, td), shouldFailOnErrors = false) {
        case (_, _, msgs) => captured = msgs; succeed
      }
    }
    captured

  private def mismatches(msgs: Messages): Messages =
    msgs.filter(m => m.isError && m.ruleId.contains(RuleId.ValueTypeMismatch))

  private def model(stmt: String): String =
    s"""domain D is {
       |  context C is {
       |    record Entry is { total: Number  name: String  ok: Boolean }
       |    command Go is { g: String }
       |    entity E is {
       |      record Data is { total: Number  name: String  day: Date }
       |      state S of record E.Data is {
       |        handler H is {
       |          on command C.Go is {
       |            $stmt
       |          }
       |        }
       |      }
       |    }
       |  }
       |}
       |""".stripMargin

  "a string literal" should {

    "be refused as the value of a record-typed 'let'" in { (td: TestData) =>
      val msgs = messagesFor(model("""let entry: type C.Entry = "new Entry from event""""), td)
      withClue(msgs.map(_.format).mkString("\n")) {
        val hit = mismatches(msgs)
        hit must have size 1
        hit.head.message must include("string")
        hit.head.suggestion must include("prompt(")
      }
    }

    "be refused where a number is expected" in { (td: TestData) =>
      val msgs = messagesFor(model("""set field E.Data.total to "12""""), td)
      withClue(msgs.map(_.format).mkString("\n")) { mismatches(msgs) must have size 1 }
    }

    "be accepted where a String is expected" in { (td: TestData) =>
      val msgs = messagesFor(model("""set field E.Data.name to "Ada""""), td)
      withClue(msgs.map(_.format).mkString("\n")) { mismatches(msgs) mustBe empty }
    }

    "be accepted as a record-typed value when it is a prompt" in { (td: TestData) =>
      val msgs = messagesFor(model("""let entry: type C.Entry = prompt("new Entry from event")"""), td)
      withClue(msgs.map(_.format).mkString("\n")) { mismatches(msgs) mustBe empty }
    }

    "leave a Date to its own ISO-8601 rule" in { (td: TestData) =>
      val msgs = messagesFor(model("""set field E.Data.day to "2026-11-24""""), td)
      withClue(msgs.map(_.format).mkString("\n")) { msgs.filter(_.isError) mustBe empty }
    }
  }
}
