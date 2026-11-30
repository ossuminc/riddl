/*
 * Copyright 2019-2026 Ossum Inc.
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package com.ossuminc.riddl

import com.ossuminc.riddl.language.AST.*
import com.ossuminc.riddl.language.Finder
import com.ossuminc.riddl.language.parsing.{RiddlParserInput, TopLevelParser}
import com.ossuminc.riddl.utils.pc
import org.scalatest.matchers.must.Matchers
import org.scalatest.wordspec.AnyWordSpec

import java.nio.file.{Files, Path}

/** The collection value forms (`appending`, `removing`) on the JSON surface: named by kind, the
  * removing operand keyed `element`, `key` only for the keyed form, and the round trip a fixed
  * point.
  */
class CollectionValueFormsJsonTest extends AnyWordSpec with Matchers {

  private val src =
    """domain D is {
      |  context C is {
      |    record R is { sku: String, qty: Integer } with { briefly "r" }
      |    record Data is { rs: C.R* } with { briefly "d" }
      |    command G is { r: C.R, sku: String } with { briefly "g" }
      |    entity E is {
      |      state S of record C.Data
      |      handler H is {
      |        on g: command C.G is {
      |          let a = appending g.r to E.S.rs
      |          let b = removing g.r from E.S.rs
      |          let c = removing from E.S.rs where sku == g.sku
      |        }
      |      } with { briefly "h" }
      |    } with { briefly "e" }
      |  } with { briefly "c" }
      |} with { briefly "d" }
      |""".stripMargin

  private def parse(text: String): Root =
    TopLevelParser.parseInput(RiddlParserInput(text, "src")) match
      case Right(root) => root
      case Left(msgs)  => fail(s"parse failed:\n${msgs.format}")

  private def shapes(root: Root): Seq[String] =
    Finder(root).recursiveFindByType[LetStatement].map(_.expression.format)

  "the collection value forms in JSON" should {

    "serialize by kind, with key only on the keyed removing" in {
      val json = RiddlLib.root2Json(parse(src)).replaceAll("\\s+", "")
      json must include("\"value\":\"appending\"")
      "\"value\":\"removing\"".r.findAllIn(json).size mustBe 2
      "\"key\":\"sku\"".r.findAllIn(json).size mustBe 1
      "\"key\":".r.findAllIn(json).size mustBe 1
    }

    "round-trip to the same values and be a fixed point" in {
      val root = parse(src)
      val json1 = RiddlLib.root2Json(root)
      RiddlLib.parseJson(json1, "json") match
        case RiddlResult.Success(back) =>
          shapes(back) mustBe shapes(root)
          RiddlLib.root2Json(back) mustBe json1
          Finder(back).recursiveFindByType[RemovingValue].map(_.key.map(_.value)) mustBe
            Seq(None, Some("sku"))
        case RiddlResult.Failure(msgs) => fail(s"JSON reparse failed:\n${msgs.format}")
    }

    "round-trip the fixture" in {
      val root = parse(Files.readString(Path.of("language/input/collection-value-forms.riddl")))
      val json1 = RiddlLib.root2Json(root)
      RiddlLib.parseJson(json1, "json") match
        case RiddlResult.Success(back) =>
          shapes(back) mustBe shapes(root)
          RiddlLib.root2Json(back) mustBe json1
        case RiddlResult.Failure(msgs) => fail(s"JSON reparse failed:\n${msgs.format}")
    }
  }
}
