/*
 * Copyright 2019-2026 Ossum Inc.
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package com.ossuminc.riddl.passes

import com.ossuminc.riddl.language.AST.*
import com.ossuminc.riddl.language.{At, Finder}
import com.ossuminc.riddl.language.bast.BASTReader
import com.ossuminc.riddl.language.parsing.{RiddlParserInput, TopLevelParser}
import com.ossuminc.riddl.passes.prettify.{PrettifyOutput, PrettifyPass}
import com.ossuminc.riddl.utils.pc
import org.scalatest.matchers.must.Matchers
import org.scalatest.wordspec.AnyWordSpec

import java.nio.file.{Files, Path}

/** The collection value forms (Reid, 2026-11-25): `appending x to xs`, `removing x from xs` and
  * `removing from xs where k == v`, on the parse and prettify surfaces. Compares TREES, not
  * text: a `format` that drops a needed parenthesis re-parses to the same text and a different
  * program.
  */
class CollectionValueFormsRoundTripTest extends AnyWordSpec with Matchers {

  private def wrap(statements: String): String =
    s"""domain D is {
       |  context C is {
       |    record R is { sku: String, qty: Integer } with { briefly "r" }
       |    record Data is { rs: C.R*, removing: C.R* } with { briefly "d" }
       |    command G is { r: C.R, sku: String } with { briefly "g" }
       |    entity E is {
       |      state S of record C.Data
       |      handler H is {
       |        on g: command C.G is {
       |          $statements
       |        }
       |      } with { briefly "h" }
       |    } with { briefly "e" }
       |  } with { briefly "c" }
       |} with { briefly "d" }
       |""".stripMargin

  private def parse(text: String, origin: String): Root =
    TopLevelParser.parseInput(RiddlParserInput(text, origin)) match
      case Right(root) => root
      case Left(msgs)  => fail(s"parse of $origin failed:\n${msgs.format}\n$text")

  private def prettify(root: Root): String =
    Pass
      .runThesePasses(
        PassInput(root),
        Pass.standardPasses :+ { (in: PassInput, out: PassesOutput) =>
          PrettifyPass(in, out, PrettifyPass.Options(flatten = true, inputDir = ""))
        }
      )
      .outputs
      .outputOf[PrettifyOutput](PrettifyPass.name)
      .getOrElse(fail("no prettify output"))
      .state
      .filesAsString

  /** A node's structure with every location erased. */
  private def sig(x: Any): String = x match
    case _: At           => ""
    case s: String       => s"\"$s\""
    case it: Iterable[?] => it.map(sig).mkString("[", ",", "]")
    case o: Option[?]    => o.map(sig).map(s => s"Some($s)").getOrElse("None")
    case p: Product =>
      p.productPrefix + p.productIterator.map(sig).filter(_.nonEmpty).mkString("(", ",", ")")
    case other => other.toString

  /** Every statement's tree, in order, with locations erased. */
  private def trees(root: Container[?]): Seq[String] =
    Finder(root.contents).recursiveFindByType[Statement].map(sig)

  private def lets(root: Container[?]): Seq[LetStatement] =
    Finder(root.contents).recursiveFindByType[LetStatement]

  private def ref(path: String*): ValueRef = ValueRef(At.empty, PathIdentifier(At.empty, path))

  "the collection value forms" should {

    "parses appending as an AppendingValue" in {
      val root = parse(wrap("let c = appending g.r to E.S.rs"), "appending")
      lets(root).head.expression match
        case AppendingValue(_, element: ValueRef, collection: ValueRef) =>
          element.path.value mustBe Seq("g", "r")
          collection.path.value mustBe Seq("E", "S", "rs")
        case other => fail(s"expected an AppendingValue, got $other")
    }

    "parses both removing forms" in {
      val root = parse(
        wrap("let k = removing from E.S.rs where sku == g.sku\n let v = removing g.r from E.S.rs"),
        "removing"
      )
      val Seq(keyed, byValue) = lets(root).map(_.expression): @unchecked
      keyed match
        case rv: RemovingValue =>
          rv.key.map(_.value) mustBe Some("sku")
          sig(rv.collection) mustBe sig(ref("E", "S", "rs"))
          sig(rv.value) mustBe sig(ref("g", "sku"))
        case other => fail(s"expected a RemovingValue, got $other")
      byValue match
        case rv: RemovingValue =>
          rv.key mustBe None
          sig(rv.collection) mustBe sig(ref("E", "S", "rs"))
          sig(rv.value) mustBe sig(ref("g", "r"))
        case other => fail(s"expected a RemovingValue, got $other")
    }

    "a field named removing is still a reference" in {
      val root = parse(wrap("set field E.S.removing to removing"), "field-named-removing")
      val sets = Finder(root.contents).recursiveFindByType[SetStatement]
      sets must have size 1
      sets.head.value match
        case vr: ValueRef => vr.path.value mustBe Seq("removing")
        case other        => fail(s"expected a ValueRef, got $other")
    }

    "round-trips the fixture tree-identically" in {
      val path = Path.of("language/input/collection-value-forms.riddl")
      val text = Files.readString(path)
      val original = parse(text, "collection-value-forms.riddl")
      // Exercises all three forms, so a fixture that lost one would not be vacuously green.
      val values = Finder(original.contents).recursiveFindByType[AppendingValue] ++
        Finder(original.contents).recursiveFindByType[RemovingValue]
      values.count(_.isInstanceOf[AppendingValue]) must be > 0
      values.collect { case rv: RemovingValue => rv.key.isDefined }.toSet mustBe scala.collection.immutable.Set(true, false)
      val text1 = prettify(original)
      val again = parse(text1, "regen")
      trees(again) mustBe trees(original)
      prettify(again) mustBe text1
    }

    "validates the fixture with no errors" in {
      // The fixture is swept by suites that VALIDATE every fixture, so it must be a valid model,
      // not only a parseable one.
      val text = Files.readString(Path.of("language/input/collection-value-forms.riddl"))
      val result = Pass.runStandardPasses(parse(text, "collection-value-forms.riddl"))
      result.messages.justErrors mustBe empty
    }

    "parenthesizes as an operand" in {
      val x = ref("x")
      val xs = ref("xs")
      val ys = ref("ys")
      CountValue(At.empty, AppendingValue(At.empty, x, xs)).format mustBe
        "count of (appending x to xs)"
      val keyed = RemovingValue(At.empty, xs, ref("v"), Some(Identifier(At.empty, "k")))
      OtherwiseValue(At.empty, keyed, ys).format mustBe
        "(removing from xs where k == v) otherwise ys"
    }

    "BAST round-trips all three forms" in {
      val text = Files.readString(Path.of("language/input/collection-value-forms.riddl"))
      val original = parse(text, "collection-value-forms.riddl")
      val written = Pass
        .runThesePasses(PassInput(original), Seq(BASTWriterPass.creator()))
        .outputOf[BASTOutput](BASTWriterPass.name)
        .getOrElse(fail("no BAST output"))
      BASTReader.read(written.bytes) match
        case Right(back) =>
          // A count that went DOWN is the writeContents trap; trees prove nothing was misread.
          Finder(back.contents).recursiveFindByType[AppendingValue] must have size
            Finder(original.contents).recursiveFindByType[AppendingValue].size
          Finder(back.contents).recursiveFindByType[RemovingValue].map(_.key.map(_.value)).toSet mustBe
            scala.collection.immutable.Set(Some("sku"), None)
          trees(back) mustBe trees(original)
          // A Module read back is re-rooted so the prettify oracle can run on it.
          val rerooted = Root(At.empty, back.contents.asInstanceOf[com.ossuminc.riddl.language.Contents[RootContents]])
          prettify(rerooted).mustBe(prettify(original))
        case Left(errors) => fail(s"BAST read failed: ${errors.format}")
      end match
    }
  }
}
