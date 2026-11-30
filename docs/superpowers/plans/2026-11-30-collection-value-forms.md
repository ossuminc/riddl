# Collection value forms (`appending` / `removing`) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add `appending x to xs`, `removing x from xs` and `removing from xs where k == v` as
values, and make a bare element where a collection is expected an Error.

**Architecture:** There are two new `Value` arms, `AppendingValue` and `RemovingValue`, modelled on
`CollectionMap`. They are threaded through every reflective surface: parser, EBNF, format, emitter,
Finder, the walks, BAST, and JSON. Typing goes in `valueTypeExpr` and `validateValue`, using the
existing `collectionElementType` and `checkAssignable`. The bare-element rule is one helper, called
at the positions where the element type is already checked.

**Tech Stack:** Scala 3.9.0, fastparse, sbt 2 (projectMatrix), ScalaTest, TatSu (EBNF validator).

**Spec:** `docs/superpowers/specs/2026-11-25-collection-value-forms-design.md`

## Global Constraints

- **Grammar:** every parser change has a matching EBNF change, and the TatSu validator must show
  `✓` on the fixture.
- **Reflection:** parse → prettify → re-parse must preserve the TREE, not only the text.
- **BAST:** `FORMAT_REVISION` goes 39 → 40. The value tags are 31 for `AppendingValue` and 32 for
  `RemovingValue`.
- **Keywords:** `appending` and `removing` are NOT reserved. Wrap each prefix in `NoCut`, as
  `each of` is.
- **Rule ids:** each new id is added to `RuleId.scala`, to the append-only
  `language/src/test/resources/rule-ids.txt` and to `MESSAGE_SUGGESTIONS.md`.
- **Canary:** every new test is canary-checked by breaking the code it covers and watching it
  go red.
- **Shell:** commits use `git commit -F <file>`. Never put a backtick in a shell string.
- **Suites:** the full run is `sbt --server -batch "; tJVM; tJS; tNative"`, and it must show 19
  `Suites: completed` lines.
- **Scope:** `let` is NOT changed, and `append`/`remove` statements are NOT changed.

## Review Focus

1. **`removing x from xs` where `x` is a NAME that starts like a keyword.** `removing` is not
   reserved, so a field named `removing` must still parse as a reference. Task 1 tests
   `set field F to removing` (a bare ref) alongside the form.
2. **`appending` as the operand of an operator or of `otherwise`.** The tree must survive
   prettify (`count of (appending x to xs)`, `(removing … where k == v) otherwise ys`). Task 1
   round-trips both.
3. **A source typed by an ALIAS** (`type Receipts is Receipt+`). The element and the result
   cardinality must read through the name. This is tested in Task 3.
4. **A `T?` or a scalar given as the collection.** This is `value-not-a-collection`, not a crash
   or silence. Tested in Task 3.
5. **A bare element into an inline `Receipt+` field via `set`**, and also via a constructor
   argument. These two code paths differ (`checkValueType` versus `checkAssignable`). Both are
   tested in Task 4.

## Calls made in this plan (beyond the spec)

- **Two AST nodes** (the spec left this to the builder):
  - `AppendingValue(loc, element, collection)`;
  - `RemovingValue(loc, collection, value, key)`, which mirrors `RemoveStatement`. When `key` is
    `Some(k)`, `value` is the key's value.
- **Operand levels:**
  - the element and the key value are `additive` (as `count`/`contains` take);
  - the collection is `arithAtom` (as `each of` takes).

  Each form is an `arithAtom` alternative, and is always parenthesized as an operand.
- **Accepted collection types:** the collection may be anything `collectionElementType` answers
  for, which is every collection except a mapping. For `T*`/`T+`/`T{n,m}` the spec's cardinality
  arithmetic applies. A `sequence of`/`set of`/graph/table/replica keeps the source type
  unchanged, because those have no cardinality to adjust. The spec named only the three
  cardinality forms; this widening is mine, so tell Reid.

---

### Task 1: Parse, AST, format, emit and the walks

**Files:**
- Modify: `language/src/main/scala/com/ossuminc/riddl/language/AST.scala`. Changes:
  - add the two case classes after `CollectionMap` (~:4580);
  - add both to `Value` (~:3308) and to `NonDefinitionValues` (:874);
  - add both to `CollectionValues.alwaysParenthesized`;
  - in `OtherwiseValue.format`, parenthesize both on either side, as `CollectionMap` is.
- Modify: `language/src/main/scala/com/ossuminc/riddl/language/parsing/StatementParser.scala`:
  add `appendingValue` and `removingValue` beside `collectionMap` (:860), and register both in
  `arithAtom` (:1073).
- Modify: `language/src/main/scala/com/ossuminc/riddl/language/Finder.scala:264`
  (`fieldChildren`).
- Modify: `passes/src/main/scala/com/ossuminc/riddl/passes/validate/ValidationPass.scala`. Add an
  arm next to each `CollectionMap` arm at:
  - `valueReferencedDefs` :7742;
  - `countValueFailPoints` :8916;
  - `stateReadsIn` :9050;
  - `initiatesIn` :9121;
  - `systemValuesIn` :9198;
  - `asksIn` :9236.

  Also grep `has no arm for` and confirm that each walk has an arm.
- Also add arms at:
  - `passes/.../resolve/ResolutionPass.scala:645`;
  - `passes/.../analysis/UseCaseWitnessPass.scala:237`.

  Read both sites first, and do what each does for `CollectionMap`.
- Modify: `passes/src/main/scala/com/ossuminc/riddl/passes/prettify/RiddlFileEmitter.scala:438`.
  Add `emitValue` arms that hand-copy `format`, and add both to the emitter's copies of the
  operand-parenthesizing rule, wherever `CollectionMap` appears in them.
- Modify: `language/src/main/resources/riddl/grammar/ebnf-grammar.ebnf`:
  - add `appending_value` and `removing_value`;
  - add both to `arithmetic_atom` (:557);
  - add a comment in the style of `collection_map`'s.
- Create: `language/input/collection-value-forms.riddl`, a fixture that uses all three forms.
  Include them as an operand of `count of` and of `otherwise`, and as a constructor argument.
- Test: create `passes/src/test/scala-jvm-native/com/ossuminc/riddl/passes/CollectionValueFormsRoundTripTest.scala`,
  modelled on `CollectionMapRoundTripTest`.

**Interfaces:**
- Produces:
  ```scala
  case class AppendingValue(loc: At, element: Value, collection: Value) extends RiddlValue
    // kind "Appending Value"; format: s"appending ${CollectionValues.parenthesized(element)} to ${CollectionValues.parenthesized(collection)}"
  case class RemovingValue(loc: At, collection: Value, value: Value, key: Option[Identifier]) extends RiddlValue
    // kind "Removing Value"; format:
    //   key None:    s"removing ${parenthesized(value)} from ${parenthesized(collection)}"
    //   key Some(k): s"removing from ${parenthesized(collection)} where ${k.format} == ${parenthesized(value)}"
  ```
  Both carry `@JSExportTopLevel("AppendingValue")` / `("RemovingValue")`.
- EBNF:
  ```
  appending_value = "appending" additive_expression "to" arithmetic_atom ;
  removing_value  = "removing" ( "from" arithmetic_atom "where" identifier "==" additive_expression
                               | additive_expression "from" arithmetic_atom ) ;
  ```
- Parser:
  - `appendingValue`:
    `Index ~ NoCut(Keywords.keyword("appending")) ~/ additive ~ Keywords.to ~/ arithAtom ~ Index`.
    Use whatever `to` combinator the `append` statement (:220) uses.
  - `removingValue`: write the keyed branch FIRST, because `from` is reserved and cannot be an
    element. Use the `remove` statement's (:274) combinators for `from`/`where`/`==`.

- [ ] **Step 1: Write the failing round-trip test.** Name it `CollectionValueFormsRoundTripTest`.
  It has these cases:
  - `"parses appending as an AppendingValue"`: parse
    `let c = appending g.r to E.S.rs`. Assert that the let's expression is
    `AppendingValue(_, ValueRef(g.r), ValueRef(E.S.rs))`.
  - `"parses both removing forms"`: assert the keyed form parses to `key == Some(Identifier("sku"))`,
    and the by-value form to `key == None`.
  - `"a field named removing is still a reference"`:
    `set field E.S.removing to removing` parses, and its value is a `ValueRef`.
  - `"round-trips the fixture tree-identically"`: run
    `language/input/collection-value-forms.riddl` through parse →
    `PrettifyPass(flatten=true)` → re-parse, and assert the two ASTs are equal (compare trees, as
    `CollectionMapRoundTripTest` does).
  - `"parenthesizes as an operand"`: `format` of
    `CountValue(…, AppendingValue(…))` is `"count of (appending x to xs)"`, and of
    `OtherwiseValue(RemovingValue(keyed), ys)` it is `"(removing from xs where k == v) otherwise ys"`.
- [ ] **Step 2: Run the test and confirm it fails.**
  `sbt --server -batch "passes/testOnly *CollectionValueFormsRoundTripTest"` should fail to
  compile (`AppendingValue` not found).
- [ ] **Step 3: Implement the AST nodes, the parser, the EBNF, Finder, the walks, the emitter and
  the fixture,** as listed under Files.
- [ ] **Step 4: Run the test and confirm it passes.** Then run the TatSu validator from
  `language/src/test/scalajvm/python`:
  `.venv/bin/python ebnf_tatsu_validator.py`. Expected: a `✓` on `collection-value-forms.riddl`,
  and no new failures.
- [ ] **Step 5: Canary-check.** Remove `AppendingValue` from `alwaysParenthesized`, and confirm
  the operand case reddens. Restore it.
- [ ] **Step 6: Compile on all platforms.** Run `sbt --server -batch "; cJVM; cJS; cNative"`.
  Expected: success. `cJS` catches a misplaced `@JSExportTopLevel`.
- [ ] **Step 7: Commit:** "Parse appending/removing collection value forms".

### Task 2: BAST and JSON

**Files:**
- Modify: `language/src/main/scala/com/ossuminc/riddl/language/bast/BASTWriter.scala:1722`.
  Write tag 31 as loc, element, collection. Write tag 32 as loc, collection, value, then a
  key-presence byte and the key (`writeIdentifierInline`).
- Modify: `language/src/main/scala/com/ossuminc/riddl/language/bast/BASTReader.scala:2807`. Add
  the matching read arms.
- Modify: `language/src/main/scala/com/ossuminc/riddl/language/bast/package.scala:77`.
  `FORMAT_REVISION` becomes 40, with a history comment: "40 adds value tags 31 and 32 … a
  revision-39 reader throws on them".
- Modify the JSON surface, all in `riddlLib/src/main/scala/com/ossuminc/riddl/json/`:
  - `JsonModel.scala`: two DTOs (near :1095), a read arm (near :2055), and a write arm (near
    :2239);
  - `JsonifierPass.scala:1641`;
  - `JsonAstBuilder.scala:1698`.
- JSON shapes:
  - `{ "value": "appending", "element": <v>, "collection": <v> }`;
  - `{ "value": "removing", "collection": <v>, "element": <v>, "key"?: "k" }`. The operand is
    named `"element"` because `"value"` is the tag key; `"key"` appears only for the keyed form.
- Modify: `JSON_COVERAGE.md`, adding two rows beside `CollectionMap` (:189).
- Test: create `riddlLib/src/test/scala-jvm-native/com/ossuminc/riddl/CollectionValueFormsJsonTest.scala`,
  modelled on `CollectionMapJsonTest`. Add BAST cases to `CollectionValueFormsRoundTripTest`.

**Interfaces:**
- Consumes: `AppendingValue` and `RemovingValue` from Task 1.
- Produces: DTOs `AppendingValueDto(element: ValueDto, collection: ValueDto)` and
  `RemovingValueDto(collection: ValueDto, element: ValueDto, key: Option[String])`.

- [ ] **Step 1: Write the failing tests:**
  - `"BAST round-trips all three forms"`: bastify the fixture, then read it back. Assert that
    prettify of the read AST equals prettify of the parsed AST, and that the node count is
    unchanged. A count that went DOWN is the `writeContents` trap.
  - `"JSON round-trips all three forms"`: AST → JSON → AST is equal. Also assert that the keyed
    removing's JSON has `"key": "sku"`, and that the by-value form has no `"key"`.
- [ ] **Step 2: Run the tests and confirm they fail.**
  `sbt --server -batch "; passes/testOnly *CollectionValueFormsRoundTripTest; riddlLib/testOnly *CollectionValueFormsJsonTest"`
  should fail. The BAST writer throws, which is its total-dispatch fallback.
- [ ] **Step 3: Implement the writer, reader, revision, JSON DTOs and codecs, and the coverage
  rows.**
- [ ] **Step 4: Run the tests and confirm they pass.** Run the same command. Then run
  `passes/testOnly *BAST*` to confirm that the suites pinning the revision with `>=` still pass.
- [ ] **Step 5: Canary-check.** Drop the key-presence byte in the writer, and confirm the BAST case
  reddens. Restore it.
- [ ] **Step 6: Commit:** "Serialize appending/removing in BAST (revision 40) and JSON".

### Task 3: Typing the forms

**Files:**
- Modify: `passes/src/main/scala/com/ossuminc/riddl/passes/validate/ValidationPass.scala`. Changes:
  - in `valueTypeExpr` (:12520), add arms that call the new result-type helper;
  - in the named-`Type` lookup (:11595), return `None` for both, as `CollectionMap` does;
  - add a `validateValue` arm for each, beside `CollectionMap`'s at :12873.
- Test: create `passes/src/test/scala-jvm-native/com/ossuminc/riddl/passes/validate/CollectionValueFormsTest.scala`,
  modelled on `CollectionMapTest`. Its `model(fieldType, arg, letLine)` harness makes the form's
  type visible through what it may fill.

**Interfaces:**
- Consumes:
  - `collectionElementType(te): Option[TypeExpression]` (:9711);
  - `isCollectionType` (:9599);
  - `validateOverCollection` (:13988), for validating the collection and reporting
    `value-not-a-collection`;
  - `checkAssignable(expected, actual, None, parents, loc, what)` (:11090);
  - `aggregateFieldsOf`;
  - `aliasFreeTypeExpr`;
  - `operandTypeExpr` (:11600).
- Produces:
  ```scala
  private def appendedResultType(source: TypeExpression): TypeExpression
  private def removedResultType(source: TypeExpression): TypeExpression
  ```
  Each reads `source` through `aliasFreeTypeExpr` and returns the cardinality-adjusted type:
  - **appending:**
    - `ZeroOrMore(t)` and `OneOrMore(t)` give `OneOrMore(t)`;
    - `SpecificRange(t, n, m)` gives `SpecificRange(t, max(n,1), if m == Long.MaxValue then m else m + 1)`;
    - anything else is returned unchanged (`source` as given, NOT alias-free, so a name is kept).
  - **removing:**
    - `ZeroOrMore(t)` and `OneOrMore(t)` give `ZeroOrMore(t)`;
    - `SpecificRange(t, n, m)` gives `SpecificRange(t, 0, m)`;
    - anything else is unchanged.
- Validation:
  - **The collection:** check it with `validateOverCollection(coll, None, None, "'appending'"|"'removing'", …)`,
    which returns the element type. A `Mapping` source is also `value-not-a-collection` here, with
    the message "… cannot be appended to/removed from; a mapping is read with 'at'".
  - **The element (by value):** `validateValue`, then
    `checkAssignable(elemType, operandTypeExpr(x), None, parents, x.loc, "The element")`.
  - **The keyed form:**
    - if the element type is not a record, or `k` is not one of its fields, report
      `RuleId.CollectionKeyNotAField`, with the same message shape as the statement's (:2965);
    - otherwise, check `checkAssignable(field.typeEx, operandTypeExpr(v), …, "Key 'k'")`.

- [ ] **Step 1: Write the failing tests.** In each case, `Done.f` is declared as the given type,
  and the record `F` has `rs: C.Receipt*`, `plus: C.Receipt+`, `named: C.Receipts`
  (`type Receipts is C.Receipt+`) and `m: mapping from String to C.Receipt`.
  - `"appending to a T* fills a T+"`: `f: C.Receipt+`,
    `arg = (appending g.r to E.S.rs)`. Expect no Error and no `OptionalForRequired` Advisory.
  - `"removing from a T+ does not fill a T+"`: `f: C.Receipt+`,
    `arg = (removing g.r from E.S.plus)`. Expect exactly one `RuleId.OptionalForRequired`.
  - `"the keyed removing types its key"`: `removing from E.S.rs where sku == 3`. Expect one
    `RuleId.ValueTypeMismatch`, naming `sku`. The same form with `== g.sku` gives no Error.
  - `"an unknown key is reported"`: `where nope == "x"` gives one `RuleId.CollectionKeyNotAField`.
  - `"a wrong element type is reported"`: `appending g.sku to E.S.rs`. Expect one
    `RuleId.ValueTypeMismatch`.
  - `"a non-collection or optional source is reported"`: `appending g.r to g.r`, and to an
    `r?` field. Each gives one `RuleId.NotACollection`.
  - `"a mapping source is reported"`: `appending g.r to E.S.m` gives one `RuleId.NotACollection`.
  - `"an aliased source reads through the name"`: `f: C.Receipt+`,
    `arg = (appending g.r to E.S.named)`. Expect no Error.
- [ ] **Step 2: Run the tests and confirm they fail.**
  `sbt --server -batch "passes/testOnly *CollectionValueFormsTest"`. The typing cases should fail,
  because `valueTypeExpr` gives `None`, so nothing is checked.
- [ ] **Step 3: Implement the two helpers, the `valueTypeExpr` arms and the `validateValue`
  arms.**
- [ ] **Step 4: Run the tests and confirm they pass.** Run the same command.
- [ ] **Step 5: Canary-check.** Make `appendedResultType` return `source` unchanged, and confirm
  that "appending to a T* fills a T+" reddens. Restore it.
- [ ] **Step 6: Commit:** "Type appending/removing: element, key, result cardinality".

### Task 4: A bare element where a collection is expected is an Error

**Files:**
- Modify: `language/src/main/scala/com/ossuminc/riddl/language/RuleId.scala`. Add
  `case ElementForCollection extends RuleId("value-element-for-collection")` next to
  `OptionalForRequired` (:600).
- Modify: `language/src/test/resources/rule-ids.txt`, appending `value-element-for-collection`.
- Modify: `MESSAGE_SUGGESTIONS.md`, adding a row.
- Modify: `ValidationPass.scala`. Add the helper beside `checkOptionalIntoRequired` (:11164), and
  call it at these sites:
  - constructor/call/create/terminate arguments (:13546, right after `checkAssignable`);
  - `put` (:13825);
  - `return` (:13878);
  - `set` of an INLINE-typed field (in the `expected.isEmpty` block at ~:14460; resolve the
    field's `typeEx` there and use `valueTypeExpr` of the value).

  A named-alias `set`/`let` is already `value-type-mismatch` by identity in `checkValueType`, so do
  not call the helper there. That avoids a double report.
- Test: add cases to `CollectionValueFormsTest`.

**Interfaces:**
- Produces:
  ```scala
  private def checkElementForCollection(
    expected: TypeExpression, actual: TypeExpression, value: Value, loc: At, what: String
  ): Unit
  ```
  It reports an Error with `RuleId.ElementForCollection` when ALL of these hold:
  - `isCollectionType(expected)`, and `expected` is not a `Mapping`;
  - `!isCollectionType(actual)`;
  - `value` is not an `EmptyValue` or a `PromptValue`;
  - `collectionElementType(expected)` is assignable from `actual`
    (`underlyingTypeExpr(elem).isAssignmentCompatible(underlyingTypeExpr(actual))`). When it is
    not, `checkAssignable` has already reported a mismatch.
- Message: `s"$what is a collection '${expected.format}', but '${value.format}' is a single element"`.
- Suggestion: `s"Write 'appending ${value.format} to <collection>', or supply a value whose type is a collection."`

- [ ] **Step 1: Write the failing tests:**
  - `"a bare element into a T+ constructor argument is an Error"`: `f: C.Receipt+`,
    `arg = g.r`. Expect exactly one `RuleId.ElementForCollection` Error, and no
    `ValueTypeMismatch`.
  - `"a bare element via set into an inline T+ field is an Error"`, using
    `letLine = "set field E.S.plus to g.r"`. Expect one `ElementForCollection`.
  - `"put and return of a bare element"`: in a function returning `C.Receipt+`,
    `return g.r` gives one `ElementForCollection`.
  - `"not reported"`. Each of these models gives zero `ElementForCollection`:
    - `arg = empty` with `f: C.Receipt*`;
    - `arg = prompt("all receipts")`;
    - `arg = E.S.rs` with `f: C.Receipt*`;
    - `arg = (appending g.r to E.S.rs)`.
  - `"a wrong element type is a mismatch, not this rule"`: `f: C.Receipt+`, `arg = g.sku`.
    Expect one `ValueTypeMismatch` and zero `ElementForCollection`.
- [ ] **Step 2: Run the tests and confirm they fail.**
  `sbt --server -batch "passes/testOnly *CollectionValueFormsTest"`. The new cases should fail.
- [ ] **Step 3: Implement the rule id, ledger, suggestion row, helper and the four call sites.**
- [ ] **Step 4: Run the tests and confirm they pass.** Run the same command, then
  `language/testOnly *RuleId*` (the ledger test) and `passes/testOnly *DiagnosticCallSites*`.
- [ ] **Step 5: Canary-check.** Remove the constructor-argument call, and confirm the first case
  reddens. Restore it.
- [ ] **Step 6: Run the corpus census and STOP to report it to Reid before committing.**
  - Stage a riddlc from the tree: `sbt --server -batch riddlc/stage`.
  - Validate all 191 entry points before (`../bin/riddlc`) and after.
  - Strip ANSI with `sed 's/\x1b\[[0-9;]*m//g'`.
  - Count by rule id.

  Expected: `value-element-for-collection` appears, including at
  healthcare/hospitals/supply-chain if it still writes a bare receipt, and no other rule moves.
  Report the count and the sites before committing.
- [ ] **Step 7: Commit** (after Reid has seen the census): "A bare element where a collection is
  expected is an Error". If the census turns up corpus Errors, mark those models pending in
  `RiddlModelsRoundTripTest.pendingModels` with a comment naming the riddl-models task, as was done
  on 2026-11-24, and file that task.

### Task 5: Full verification, CM, documentation and the hand-offs

**Files:**
- Modify: `../RIDDL-Computational-Model.md`, in its own commit in the ossuminc repo:
  - **§40:** add the two forms with these must-preserves:
    - the source collection is unchanged;
    - `removing` removes EVERY matching element;
    - the result cardinality is as in Task 3.
  - **§0.3 rule 6:** a bare element where a collection is expected is an Error; write
    `appending x to <collection>`.
- Modify: `NOTEBOOK.md`, adding a 2026-11-30 entry.
- Modify: `docs/claude/language-constructs.md`, adding the forms, BAST tags 31/32, revision 40
  and the JSON keys.
- Task files:
  - append Results to `task/2026-11-25-collection-values-and-collection-typed-let.md`. Correct
    two of its claims: `m at k` already exists, and `let` is unchanged because its type is a name.
    Then move the file to `task/done/`.
  - create `../ossum.tech/task/2026-11-30-document-collection-value-forms.md`, asking for
    language-reference text for both forms and the new Error.
  - create `../riddl-models/task/2026-11-30-collection-value-forms-available.md`. Say the forms
    are on `main`, give the supply-order spelling
    (`receipts = appending shipmentReceived.receipt to PartiallyReceivedStateData.receipts`), and
    list the census sites.

- [ ] **Step 1: Run the full suites.** `sbt --server -batch "; tJVM; tJS; tNative"` should give 19
  `Suites: completed` and 0 failed. Delete any stale Native `.nir` only if a deleted suite is
  named.
- [ ] **Step 2: Run the TatSu validator again.** The `✓` on the fixture must still be there.
- [ ] **Step 3: Write the CM and documentation edits, and commit:**
  - riddl: "Document appending/removing value forms";
  - ossuminc: "CM: appending/removing value forms; a bare element is not a collection".
- [ ] **Step 4: Write the task Results and the hand-off task files. Move the incoming task to
  `task/done/`.**
- [ ] **Step 5: Run `git status` in riddl and in ossuminc.** Expected: clean, apart from the
  gitignored `task/` files. Do not push.
