/*
 * Copyright 2019-2026 Ossum Inc.
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package com.ossuminc.riddl.language.parsing

import com.ossuminc.riddl.utils.AbstractTestingBasis

class KeywordsTest extends AbstractTestingBasis {

  "Keyword" should {
    "produce all keywords" in {
      // 163 at 2.0: `self` joined -- the running processor instance (`self`/`self.<field>`). It
      // is NOT a definitionKeyword (a `self` field/identifier stays legal), only a value-position
      // keyword tried before `valueRef`.
      //
      // 162 before that: A70 added `correlation` plus the three particles of its mandatory `times
      // out after` clause. Only `correlation` is a definitionKeyword -- `times`, `out` and `after`
      // are ordinary English that a model may still use as identifiers, and they are listed here
      // only so the tokenizer colours them.
      //
      // 158 before that: `replies` joined when a query's declared result stopped sharing the
      // command's `yields` keyword, and `ask` joined with the statement that correlates a query
      // with its reply. Before those, 156 rather than 152 because `get`, `put`, `refuses` and
      // `require_` were declared as Keyword constants but omitted from allKeywords, so anything
      // driven by that list silently under-counted.
      // 164 as of 2026-08-19: `forward` joined for the delegation statement. It IS registered in
      // allKeywords, unlike the group/output/input ALIASES, because it leads a statement and must
      // not be usable as a bare identifier there.
      // 167 as of 2026-08-31: `initiate`, `system` and `terminate` were declared as Keyword
      // constants and omitted from allKeywords -- the SAME under-count as `get`/`put`/`refuses`/
      // `require_` above, recurring because this list is hand-maintained. riddl-vscode found two
      // of the three while deriving its editor vocabulary from it.
      // `KeywordTableDriftTest` now guards this direction and the tokenizer's separate copy, so
      // the next omission reddens by NAME instead of arriving as a count nobody can attribute.
      // 168 as of 2026-09-07: `quiescence`, for the `on quiescence <window>` clause. Registered in
      // allKeywords for tokenization but NOT in definitionKeywords, so it remains a legal identifier.
      // 169 as of 2026-09-21: `log`, for B7's `log <value>` statement. Registered for tokenization
      // and the statement lead; NOT a definitionKeyword (a field named `log` stays legal).
      // 171 as of 2026-09-21: `key` and `history`, for B3's schema `key on field …` and
      // `… with history`. Neither is a definitionKeyword.
      // 175 as of 2026-09-22: `store`, `upsert`, `update` and `delete`, for B2's repository
      // storage statements. None is a definitionKeyword; the corpus's two fields named `update`
      // stay legal, since only a statement-start position tries the keyword.
      // 177 as of 2026-09-23: `count` and `none`, for B5's `count of` and `none of`. Neither is
      // a definitionKeyword, and both are reached only behind a `NoCut` keyword pair, so the 24
      // corpus fields named `count` and `none`'s role as `empty`'s synonym are unaffected.
      // (`contains` was already a keyword; membership reuses it.)
      // 183 as of 2026-11-20: `cron`, `entry`, `every` and `starting`, the 2.8.0 recurrence and
      // state-entry words (ossum.tech's task). Listed for tokenization like `sum` and
      // `otherwise`; none is a definitionKeyword, so all four stay legal identifiers.
      // 187 as of 2026-12-16: `appending`, `removing`, `each` and `yielding`, the collection
      // value-form words (synapify's task), listed for tokenization like `every`. None is a
      // definitionKeyword; all four stay legal identifiers.
      Keyword.allKeywords.size must be(187)
    }
  }

  "Punctuation" should {
    "produce all punctuation marks" in {
      Punctuation.allPunctuation.size must be(18)
    }
  }

  "Readability" should {
    "produce all readability words" in {
      ReadabilityWords.allReadability.size must be(15)
    }
  }
}
