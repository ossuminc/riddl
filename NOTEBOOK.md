# Engineering Notebook: RIDDL

Records open work, blockers, and design nuances that future AI
sessions need to know. Release history lives in git tags and
GitHub release notes — don't reproduce it here.

## HANDOFF

Orientation for a session with no memory of this work. **Open work is in `BACKLOG.md`**;
durable facts are in `CLAUDE.md` plus its two companions, `docs/claude/language-constructs.md`
and `docs/claude/build-and-api.md` (split 2026-09-11; reference moved, traps stayed; equally
authoritative). Ask `git` for branch, tree and unpushed span — never trust a written answer.

### Build state — verified 2026-12-14

- **2.9.0 is the latest release** (2026-12-08, tag `2.9.0`; notes on GitHub): the
  `appending`/`removing` value forms, `value-element-for-collection`, projector writes only in a
  correlation, **FORMAT_REVISION 40**. GitHub Packages, npm and the native/Homebrew artifacts
  all published (release workflows green).
- **MiMa baseline is 2.9.0.** Since then `CommonOptions` gained `commandTimeout`, shimmed and
  filtered (see the 2026-12-14 entry); `utils/mimaReportBinaryIssues` is clean.
- **`../bin/riddlc` and ivy are `2.8.6-12-832a4388`** (2026-12-05), i.e. pre-2.9.0 tag but the
  same code. The local binary links `openssl@4`; that is fine here.
- **riddl 2.9.0 upgrade tasks are filed** (`upgrade-riddl-2.9.0.md`) in the seven consumers
  `bump-consumers/consumers.md` lists. riddlsim and riddl-mcp-server are no longer consumers
  (they moved into synapify and riddl-generator).
- **The corpus round-trips 190/190** with nothing pending.
- **Toolchain**: sbt 2.0.12, sbt-ossuminc 3.2.0, Scala 3.9.0.

### In flight

Nothing. **Owed at 3.0: BACKLOG [5.10]**, which also lists the recurrence shims and filters
and the two not-emitted entity RuleIds. BACKLOG [5.9] stays DEFERRED by Reid.
[1.23]/[1.24] are blocked on riddl-models. [1.34] is new, from the 2.8.0 census.

**riddl-examples is RETIRED** (Reid, 2026-11-19); the GitHub repo was archived 2026-11-20.

### Traps a fresh session would hit

- **`riddlc from <conf> validate --json` REJECTS `--json`** ("Unknown option"), and a
  census that discards stderr reads that as ZERO findings. Validate the `.riddl` directly.
  Bit 2026-10-30; caught only because a zero-of-everything was calibrated.

- **A tell's ROUTE is type-aware, A6 is not** — see CLAUDE.md. Type-blind reachability
  manufactured 1,821 false "ambiguous" tells; do not reuse `connectorAdjacency()` to answer
  "which outlet does this tell travel on". Use `messageCarriage`.
- **A zero from a new census is a claim to investigate, not a result.** The type-aware zeros
  were real only because `TableOrder`'s inlets admit commands alone — which is what found the
  new rule.
- **Missing warnings are DROPPED when `showMissingWarnings` is off, and `pc.options` is global
  test state.** Pin `pc.withOptions(CommonOptions.default)` in any suite asserting one.
- **Certify cold**: `sbt -batch shutdown`, then `-Dsbt.global.localcache=/tmp/...`, confirm
  the cache GREW, count one `Suites: completed` per command.
- **A backtick in ANY model-authored shell string is command substitution** (parent CLAUDE.md).

### Certainty

Verified 2026-11-20 for 2.8.0, on the tag:
- `clean; tJVM; tJS; tNative; publish` produced 19 suite summaries, all green.
- MiMa was clean on all six modules against 2.7.0.
- The riddl-models census (191 entry points, `validate --json` on each `.riddl`) showed
  0 errors.

Earlier the same day, `d4e70141b` was certified from an EMPTY sbt cache (0 -> 420M). TatSu
showed 0 unexpected failures (136/165, with 24 include fragments skipped and 5 expected
failures). **The census sees only `error` and `info` severities**; advisories show as
`info`, and Completeness warnings are invisible to it.

### task/

Empty. synapify's token task is in `task/done/` with Results.
`probe-2026-09-06-adaptor/` is scratch, not a task.

**Run `/ossuminc-skills:check-tasks` in the new session** — triage is the driver's call.

## 2026-12-16 — value-form words tokenize as keywords; a `find` gap

- **synapify's task**: `appending`, `removing`, `each`, `yielding` were
  `Identifier` in `parseToTokens`. The tokenizer is LEXICAL (a word is a
  Keyword iff it is in `anyKeyword`), so Reid chose the `every`/`entry`
  precedent over a grammar-aware tokenizer: the four joined the vals,
  `allKeywords`, `anyKeyword` and EBNF `reserved_word`, and stay legal
  names. A field named `removing` therefore tokenizes as Keyword — the
  accepted cost. `yielding`'s own arm in `ascriptionStop` became redundant.
- **The task's `count`/`all` claim was false**: both were already keywords.
  Its two example lines used neither, so the table was not measured.
- **A failing corpus test that was not mine**: the first full run stopped at
  `FindTypeVocabularyTest` — 2.9.0 never added `appending-value` and
  `removing-value` to `FindPredicates.knownKinds`, and riddl-models only
  started using `appending` after its 2.9.0 upgrade. The `;` chain then
  aborted, so only 5 of 19 summaries existed: count them before calling a
  run green. **A new `Value` kind also owes `knownKinds` an entry.**
- `c57cb2b47` (knownKinds), `3df8274c7` (tokens); 19/19 suites green.

## 2026-12-14 — two CI reds after 2.9.0: coverage, and a 10-second riddlc

Both surfaced on the 2.9.0 pushes (runs 48132405592/48140490958 coverage, 48132405730 Native).

- **Coverage: `checkStatementScopes` reached 3109 tree nodes**, past scoverage's 3000-node
  instrumentation limit. scoverage WARNS and skips the method, and `passes`' `-Werror` turns the
  warning into a failed build, so only the coverage job noticed. Refactored (Reid: "smaller
  logical pieces knit together", same behaviour) into a driver plus one `check*Scope` helper per
  statement family and `updateNarrowingAfter`. The order of operations per statement is
  unchanged; passes/commands JVM suites green before anything else was touched.
- **Native: reactive-bbq's validation aborted at "Future timed out after [10 seconds]".** Not a
  suite setting: `ValidateCommand` itself awaited with a hard-coded `10.seconds` (Parse, Advise,
  Flatten too; Dump 30, Find 60), so any user validating a large model on a slow machine hit it.
  The include wait was ruled out first: `ParsingContext` waits 300s, and `--max-include-wait` is
  parsed but read by NOTHING (a dead option, left alone). Reid chose a configurable timeout over
  removing the limit, and a GLOBAL one: `CommonOptions.commandTimeout: Option[FiniteDuration]`,
  `--timeout=<seconds>` / HOCON `timeout`; unset keeps each command's own limit.
  `RiddlModelsRoundTripTest` passes `--timeout=120` — reactive-bbq is NOT exempted (Reid: its
  passing is critical).
- **Global options take an ATTACHED value** (`--timeout=120`, not `--timeout 120`):
  `parseCommonOptions` splits off the global options with `takeWhile(_.startsWith("-"))`, so a
  separate value token ends them and scopt says "Missing value". A negative test written in the
  spaced form passed for that reason, not the one it named — fixed.
- **MiMa**: the new trailing field needed the SendStatement treatment — a 24-argument `copy` and
  companion `apply`, plus a `build.sbt` filter for the constructor `@JSExportTopLevel` forbids
  overloading. Calibrated by breaking the filter: exactly one problem, the constructor. Removal
  owed at 3.0 is in BACKLOG [5.10].
- **Result**: `667c7ee4b` + `0d0ca8c27`, pushed. Coverage 49348822893
  and Scala Build 49348822734 both GREEN, all 11 build jobs including
  Native-commands (reactive-bbq).
- **A wrong turn of mine**: proposing placement, I told Reid a
  CommonOptions field would break MiMa but a per-command Options field
  would not. Both are public case classes and both need the shims;
  corrected before he chose. Check the compat cost of EVERY option
  before ranking them on it.
- **Consumers**: seven `upgrade-riddl-2.9.0.md` tasks written. They
  supersede older open upgrade tasks in idea-plugin, vscode, ossum.ai
  and ossum.tech; riddl-models must regenerate `.bast` for
  FORMAT_REVISION 40. `bump-consumers/consumers.md` dropped riddlsim,
  riddl-mcp-server and the retired riddl-examples (ossuminc `b90e96c`,
  pushed by Reid).

## 2026-11-30 — `appending` / `removing`; a bare element is no collection

From riddl-models
(`task/done/2026-11-25-collection-values-and-collection-typed-let.md`):
supply-chain's `SupplyOrder` fold must build a `Receipt+` as "the receipts
so far plus this one", and nothing in RIDDL built a collection. Reid ruled
2026-11-25 (spec
`docs/superpowers/specs/2026-11-25-collection-value-forms-design.md`):

- **Two value forms**, worded like the statements: `appending x to xs`,
  `removing x from xs`, `removing from xs where k == v`. Not reserved;
  parenthesized as any operand. BAST tags 31/32, **`FORMAT_REVISION` 40**;
  JSON `"value": "appending"` / `"removing"`. Details in
  `docs/claude/language-constructs.md`.
- **Result cardinality**: appending gives `T+` (`T{max(n,1), m+1}`);
  removing gives `T*` (`T{0,m}`). That is what lets a `Receipt*` partial
  fill a `Receipt+` field.
- **`value-element-for-collection`, a new Error**: a `Receipt` into a
  `Receipt+` had validated clean, because `checkAssignable` strips
  cardinality. `empty` and `prompt(…)` are exempt.
- **Declined**: `let c: type T+` (a `let` takes a type NAME, CM §0.3
  rule 6) and `append`/`remove` on a `let` local. `m at k` already reads a
  mapping.

Corpus census (191 entry points, before and after): all clean, and no rule
moved. `value-element-for-collection` has ZERO corpus sites; supply-chain
writes `receipts = prompt(…)`, which is exempt. Hand-offs filed in
riddl-models and ossum.tech.

**A gap fixed in a follow-up commit (`c09749c0e`)**: the element and
key-value checks first went only through `checkAssignable`, whose numeric
assignability is loose by design, so `appending 1.5 to` an `Integer*`
validated. They now use the literal judges every other typed position uses.

**Final review (2026-12-05, `faf0ce9b2`)** found four more, all fixed:
- a bare `empty` source (`appending x to empty`) was untyped and silent.
  It is `value-empty-untyped` now; write `empty <T* name>`. The same hole
  in the OLDER collection forms predates this work: BACKLOG [1.39].
- an `empty` element or key went unjudged;
- a named-collection argument drew two Errors for one mistake;
- sources were wider than the spec: a set, sequence, graph, table or
  replica was accepted, so a fixed 3x3 table took an append and kept its
  type. Narrowed to `T*`/`T+`/`T{n,m}` (`value-not-a-collection`).
  Widening is open to Reid, and would need set/sequence semantics in the
  CM first.

Then: `pendingModels` emptied (`832a43887`, 190/0/0), and riddlc restaged
together with publishLocal at `2.8.6-12-832a4388`. The four riddl-models
projector-set models validate at 0/0 on it; that task is in `task/done/`.

## 2026-11-24 — nested state reads, prose values, and a projector's `set`

Two tasks: riddl-models (state-record-out-of-scope missed nested paths) and synapify
(reactive-bbq's SalesReport projector `set`s fields and `let`s a record from a string).

Reid ruled:
- **Nested reads:** fix them. `readsThroughRecord`/`fieldAlong` now find the record where the
  path STARTS (`ActiveCartData.summary.itemCount`, `Cart.ActiveState.summary…`), not at the last
  field. The creation-read rule ("holds nothing yet") had the same flaw and shares the helper.
- **A string literal for a record/number/Boolean** in `let`/`set`/`append`/`remove` is
  `value-type-mismatch` (`refuseStringFor`), suggesting `prompt("…")`. NOT in the shared
  `checkStringLiteralConformance`: call/create arguments already refuse it by assignability, so
  putting it there double-reported. A `set` of an INLINE-typed field had no named type and
  reached no literal check at all; it does now, which also brought the ISO-8601 rule there.
- **`set` in a Projector is legal only inside a `correlation`** (CM §1310: a projector's state
  is its checkpoint and its correlations' partials, nothing else). Retires the 2026-08-12
  "owns the read-model record" reading.

Corpus (191 entry points vs 2.8.6, nothing else moved): 13 `state-set-not-allowed`, 13
`value-type-mismatch`, 1 ISO-8601, in 4 models, all prose-for-value or projector writes. Those
4 are now in `RiddlModelsRoundTripTest.pendingModels` (Reid, option A), and riddl-models has
`task/2026-11-24-projector-sets-and-prose-values.md` listing every site. Five riddl fixtures had
the same mistake and were fixed (`dokn.riddl` included; TatSu still ✓).

## 2026-11-23 (evening) — an optional operand of ordering or arithmetic; [1.34]

From synapify's DineIn run: at reactive-bbq `InventoryItem.riddl:555` a `<=` compares against a
`Decimal?` that `on init` sets to `empty`. riddlc said nothing, and the CM gave no meaning.

Reid ruled:
- **riddlc:** a new **Advisory**, `value-optional-operand`.
- **CM:** equality with an optional is defined (absent equals only `empty`). Ordering and
  arithmetic on an absent operand have NO value in the model, so a generator must refuse rather
  than invent one.
- **`and`/`or` SHORT-CIRCUIT**, and that is now a must-preserve. So inside a condition, the right
  operand is validated under the left's narrowing: `x != empty and x <= t` is guarded.

Reid then chose to fix **[1.34] in the same change**, and that changed the outcome:
- **First census:** 4 sites, of which 2 were real (reactive-bbq :555 and :567). The other 2
  (shopping-cart Cart:892, supply-chain SupplyOrder:424) were [1.34]'s gap: a guard on `line`
  does not narrow `line.unitCost`.
- **The fix:** `typeExprOfPath` does not chain through the `?` of a proven prefix.
- **A sound extension:** a proven path proves its prefixes, so a guard on `line.quantity`
  proves `line`. riddl-models had rewritten Cart:892's guard that way.
- **After:** exactly the 2 real sites, and no other rule moved.

[1.34] stays open for STATE-anchored paths (see BACKLOG): `refMap.isOptionalChain` is a single
Boolean.

**Two vacuous tests caught by canaries:**
- An optional-for-required case written with `set field` passed with or without the fix,
  because `set field` does not run that check. It is now a constructor argument, as at the real
  site.
- The nested-expression skip in `checkOptionalOperand` changes nothing today, because
  arithmetic does not propagate `?`. It is kept as a guard and commented as such.

## 2026-11-23 (later) — `T{n,m}` gets a spelling, and a BAST tag of its own

ossum.tech asked whether its four `T{0,n}` lines were right. Reid ruled to add the syntax, with
`min <= max` and both bounds omittable:
- `T{n,}` has no maximum, stored as `Long.MaxValue`.
- `T{,m}` has a minimum of 0.

Prettify writes a bound only when it is not open, so `T{0,5}` comes back as `T{,5}`. Details are
in `docs/claude/language-constructs.md` § Cardinality ranges.

Lessons:
- **Giving a node a spelling made a latent BAST corruption live.** `SpecificRange` shared
  `TYPE_RANGE` with `RangeType`, and the reader GUESSED which by peeking for `TYPE_NUMBER` or
  `TYPE_STRING`. So `Integer{1,3}` (`TYPE_INTEGER`) and `Seat{2,8}` (`TYPE_REF`) decoded as a
  `RangeType`. The canary, the old reader and writer restored, gave `Invalid string table index`.
  This is the second instance of CLAUDE.md's one-tag-per-wire-shape hazard. It now has its own
  tag, 112, at `FORMAT_REVISION` 39.
- **An exact count was an Error only because nobody could write one.** The validator required
  `min < max`; now it is `<=`, and its suggestion no longer shows the wrong spelling `{1..5}`.
- **JSON cannot carry `Long.MaxValue`.** A ujson `Num` is a Double, so the writer omits `max` for
  an open bound. The reader's default for an absent `max` was `1L`, arbitrary and never
  exercised; now an absent `max` is open.
- The typing (`admitsEmpty`, optional-for-required, the collection map's `{n,m}` arm) was
  already there. It was simply unreachable from source until now; `RangeCardinalityTest` pins it.

## 2026-11-23 — a `create` delegates a creation command's answer

From a riddl-models task: 11 sites handle a creation command by `create`ing entity E and also
yielding X. E's `on init` already `send`s X, and that is the copy that reaches the sender. No
spelling of this shape was legal. Without the `yield` it drew `msg-yield-undeclared`. With the
`yield` it drew `msg-answer-unreachable`, because only processors that HANDLE the command
counted as answerers. Reid ruled (A): **`create` delegates the answer, as `forward` does.**

What changed:
- `delegatedAnswerers` (in `ValidationPass`) finds the entities a clause creates whose `on init`
  publishes the answer on every path. Both rules now use it.
- A new Style rule, `stmt-yield-duplicates-creation`, reports a `yield` of the same answer
  beside such a `create`.
- CM §18.7 now names four ways to settle a declared response, adding delegation by creation,
  with a replay must-preserve. §20.7's discharge list and §20.4 were updated to match.

Lessons:
- **`dischargesOnEveryPathSeq` answered `false` for a `let` WITHOUT asking `settles`.** So
  `let s = create …`, the corpus's shape, could never settle. Every other predicate returns
  `false` for a `let`, so asking is free. The three red tests found it, not reading the code.
- **The census was 44 findings, not 11.** riddl-models counted the sites `msg-answer-unreachable`
  flagged. The other 33 have the same double publication, and there the context's copy ALSO has
  a route back, so the sender receives both and nothing complained. All 11
  `msg-answer-unreachable` findings are gone, and no other rule moved (191 models).
- **Canaries.** Removing each of the three arms (the yields settle, the answerer extension, the
  duplicate rule) reddened 3, 3 and 1 cases of `CreationAnswerDelegationTest`.

**Follow-up, the same day: 43 sites then drew `stmt-initiate-id-unused`.** The `let` binding
the `create` had been read only by the deleted `yield`. riddl-models asked for one of two
fixes: (A) a `create` statement, or (B) an exemption. **Reid declined both.**
- Not (A): an instance whose id nobody holds can never be sent a message.
- Not (B): an exemption only silences a valid warning.

The model must USE the id: *"send it a message, otherwise why create it?"* No riddl change was
made. My earlier claim that a site "validates with neither finding" once its `yield` is
deleted was false, because the test never asserted on that rule. It is corrected in the task
file.

**Re-ruled within the hour: (B), with a condition.** The premise "nothing ever receives the
id" was false: `on init` puts `self.id` in the creation event, which reaches the senders. So a
delegating `create`'s unbound id is exempt, but only when EVERY sender has an explicit clause
for the event. `on other` does not count.
- **When some sender lacks the clause,** the warning names those senders rather than leaving
  the author to find them (Reid's requirement). When nothing sends the command, it says so.
- **The decision is DEFERRED to `postProcess`.** "Every sender" needs the whole model, and the
  clause walk runs before it is known.
- **A sender includes an application context whose group input ACQUIRES the command.** The
  first cut counted only `send`/`tell`, and so reported "nothing sends" for most of the corpus.
  That is true of the statements and false of the model, since users issue creation commands.
  Found by classifying the corpus findings, not by the tests.
- **Corpus** (riddl-models' `riddl-2.8.4` tree, with the 44 `yield`s deleted): 43 → 39. Every
  one of the 39 is an application context that lacks an `on event` clause for the creation
  event.

Same day, two smaller things:
- 2.8.3 shipped.
- `commands` now runs its suites serially. Its Coverage run went red on a one-string commit
  because CommandTest printed into ValidateJsonTest's stdout capture.

## 2026-11-21 (evening) — the collection map, `each of … yielding`

riddl-models' task (from Synapify's DineIn run): three reactive-bbq intakes build an entity from
the lines of a message, filtered and RESHAPED, and only the collection had no spelling. The
filter half already existed (B5's `xs as e where p`); the task's table had missed it. Reid
reversed B5's 2026-09-22 "no `map`" ruling and chose the GENERAL map:
`each of <coll> as <e> [where <p>] yielding <value>`. It is the 31st `Value`, BAST value tag 30,
`FORMAT_REVISION` 38, JSON `"map"`. The details are in `docs/claude/language-constructs.md`, and
the lowering plus the old ruling (as history) are in CM §40.
- **Typing:** unfiltered keeps the source's cardinality (`T+` to `U+`); filtered, the minimum
  drops to 0. A filtered map into a `T+` is therefore the EXISTING optional-for-required
  Advisory, so no new rule was needed. The task asked for this question to be decided, and this
  is the decision.
- **A parenthesizing hazard the plan missed:** the projection is a full `value`, so it
  absorbs a following `otherwise`. `OtherwiseValue.format` (and the emitter's copy)
  parenthesize a map on EITHER side, or `(a otherwise map) otherwise d` prettifies to text
  with a different tree. It was found while writing the round-trip cases, before running them.
- **`T{n,m}` HAS NO SOURCE SPELLING.** `SpecificRange` exists in the AST, BAST and docs, but no
  parser rule builds one and the EBNF has no production. A test fixture using `C.Line{1,3}`
  failed to parse. The map's range typing arm is reachable only from BAST/JSON. The docs and
  CLAUDE.md talk about `T{0,n}` as if it could be written; that has not been reconciled.
- The task's three "related" items each need a ruling: [1.35] element update of a state
  collection, [1.36] `String` filling an `Id(T)`, and [1.37] `query one` with no usable
  not-found test.
- The session that planned this crashed (low power) after the plan was approved and before any
  code was written. Tasks 1-3 of that batch were already committed.

## 2026-11-21 (later) — a yield travels the wiring; prettify keeps a query's parentheses

Three riddl-models/synapify tasks, one theme: CM §20.4 said only that `yield` delivers "to the
envelope's sender", so two readers concluded it reaches the sender by some channel of its own.
- **CM §20.4 and the A22 paragraph now say what riddlc already did** (`deliveries`): a `yield` is
  folded by the yielder AND published on every outlet of it admitting the type, and reaches the
  sender only along the connectors back. Same for `reply`. No unwired return channel.
- **`stmt-send-duplicates-yield`** (Style): a `send` of the same value (same operand TEXT, as
  `stmt-duplicate-send-same-outlet` matches) to an outlet the sibling `yield`/`reply` already
  publishes on. Corpus: 134 in 9 models, 98 in reactive-bbq — exactly the textual pairs counted
  by hand within three lines of a yield.
- **`msg-answer-unreachable`** (Completeness): a `send`/`tell` of a command that `yields` (or a
  query that `replies`) whose answer no route CARRIES back to an admitting inlet of the sender.
  TYPE-AWARE via the lifted `carriesTo`, deliberately unlike the type-blind ask reply leg: the
  reported `ReservationEventSplit` has inlets and paths, just none carrying `OrderCreated`. The
  answerer may be nested in the receiver (a context routes the command in, its entity yields).
  Corpus: 137 in 23 models, 54 in reactive-bbq; nearly all are routers, intakes and adaptors that
  `send` a yields-command onward and have no inlet for the answer. Under the ruling those are
  true positives; a pure pass-through wants `forward`, which hands the obligation on.
- **prettify dropped parentheses a keyword-led operand needs.** `query`, `prompt`, `call`, `ask`,
  `create` and a constructor are `value_operand`s, not ladder atoms, so as an operator's operand
  they parse only inside `( … )`. `CollectionValues.alwaysParenthesized` now names them, and
  `emitCollectionOperand` consults it — that copy had never matched `needsParens`, the AST-side
  rule it claims to mirror. No canonical form moves: such an operand could not parse bare before.
- Census method: validate each entry point's `.riddl` DIRECTLY (the `.conf`s hide style
  warnings), and BSD `sed` has no `\s` — the first census found zero models for that reason.

## 2026-11-21 — 2.8.2 shipped

- Tagged `2.8.2` on `685c9e980`. MiMa was clean on 6 modules; the full gate gave 19 suite
  summaries with 0 failures, and everything was published. The MiMa baseline moved to 2.8.2.
- Consumers: new task files in riddl-models (High: re-apply the 15 zero guards) and
  synapify (Low). Addenda went to ossum.tech's pending 2.8.1 task and to the 2.6.0 tasks in
  riddl-idea-plugin, riddl-vscode and ossum.ai. riddl-generator got a note on its
  calendar-schedules task that zones are now guaranteed valid.

## 2026-11-20 (later still) — a schedule's zone must be a real zone

- **riddl-models' task said the `in "<zone>"` was never checked; it was, by SHAPE.** So
  `"Mars/Olympus"` and `"America/Chicgo"` passed, and a generator would have read them as UTC.
- **Option 1 of three (Reid): bundle the ~600 zone NAMES** (`IanaZoneIds`, ~9KB, from
  `ZoneId.getAvailableZoneIds`, tzdb 2025b), the same on JVM/JS/Native. Pulling in
  `scala-java-time-tzdb` was rejected for its weight in the JS bundle.
- Case-sensitive, like `ZoneId.of`; a case-only miss names the right spelling.
- **`IanaZoneIdsDriftTest` (JVM only)** fails when the JDK knows a zone the table lacks.
  Regenerate from the JDK; never edit the table by hand.
- The CM no longer says an unknown zone is "the generator's to reject".

## 2026-11-20 (late) — 2.8.1 shipped; zero is not a magic number

- **2.8.1** shipped, with the two synapify fixes and the ossum.tech `find`/keyword fixes.
  - MiMa was clean and the full gate was green (19 summaries).
  - The MiMa baseline moved to 2.8.1.
  - New task files went to synapify, ossum.tech and riddl-models, and addenda to the pending
    2.6.0 tasks in riddl-idea-plugin, riddl-vscode and ossum.ai.
  - riddl-generator was skipped, since nothing in 2.8.1 affects generation.
- **`value-literal-comparison-style` exempts zero** (riddl-models, Reid's ruling Z1). The
  exemption is by value, so `0.0` is exempt too. This is for 2.8.2.
- **A census of a clean corpus cannot confirm a change that REMOVES findings.** riddl-models
  had reverted the 15 guards to prose while waiting, so the census was identical, and correctly
  so. The fix was confirmed instead by running the old and new binaries on a small model.

## 2026-11-20 (night, later) — two 2.8.0 gaps from synapify

- **`entity-event-sourced-unread-history` had become unreachable.** Its `morphs == 0` condition
  counted the creation `morph`, and since 2.8.0 `on init` must contain one. So the rule could
  fire only alongside a deprecation. Rules 1 and 1' now skip `morph`s in `on init`. When a
  language change gives an old statement a new obligatory use, any rule that COUNTS that
  statement has to be re-read.
- **`on every <period>` was silent on `5` and on an unresolved name.** There were two holes:
  - The `on every` period was never validated as a value, while `send … every`'s is.
  - `checkRecurrencePeriod` typed the period with `valueTypeExpr`, which has no arm for a bare
    number. It now uses `operandTypeExpr`, the documented remedy.

Census: 191 models, identical counts in every model. Full suites: 19 summaries, all green.

## 2026-11-20 (night) — the 2.8.0 words reach `find` and the keyword table

ossum.tech found two gaps while documenting 2.8.0.

- `-type on-every` and `-type on-entry` were refused. `kindOf` already produced both kinds;
  they were missing from `knownKinds`. This is the third time that list has fallen behind a
  release ([1.27], [1.32] and now this). The corpus-driven `FindTypeVocabularyTest` cannot
  catch a construct the corpus has not adopted yet, so it now also has an inline case.
- `cron`, `entry`, `every` and `starting` joined `allKeywords`, plus the tokenizer table, the
  EBNF `reserved_word` rule and the count (183). Like `sum` and `otherwise`, all four remain
  legal identifiers. The one behavioural effect is that `empty`'s ascription stops at them;
  there are 0 such uses in the corpus or the fixtures.

Verified: TatSu passes every fixture, and the full tJVM/tJS/tNative run is green (19 suite
summaries).

## 2026-11-20 (evening) — a stated empty guard silences `value-optional-for-required`

riddl-models' task (`task/done/2026-11-19-empty-guard-does-not-narrow.md`): the [1.29](a)
advisory recommended `when x != empty then` and then fired inside it, on 14 correctly guarded
corpus positions. Narrowing is now tracked by `checkStatementScopes` in a dynamically scoped
`narrowedNonEmpty` that `checkOptionalIntoRequired` consults. It covers the then/else of
`!=`/`==` empty tests, `and`, the `else` of `or`, and `not`. Per Reid it also covers everything
after `require x != empty` and after an early-exit `when x == empty then error`. A `set`/
`append`/`remove` of the path, or a shadowing `let`/`foreach` name, forgets it. A `morph`
forgets only paths NOT headed by an immutable local (let, foreach element, clause binding or
parameter). The census caught a first, blunter version that forgot everything, at
subscription-management:636. Census on 191 models: 15 sites to 1, and the one left
is [1.34] (a path THROUGH a guarded `x`). Also fixed: `find -type` rejected the three
[1.32] value kinds, which FindTypeVocabularyTest caught only once the corpus used them.
Matching is by spelling, on purpose: `a.maybe` and `b.maybe` resolve to one Field but are two
values. A field, not a parameter, because the check is 59 `validateValue` sites deep.
`EmptyGuardNarrowingTest` has 19 cases. Also closed: riddl-models' calendar-schedules and call-argument tasks
(already met), and [1.33] (Bool into Integer is INTENDED; `0`/`1` now fill a Boolean).

## 2026-11-20 (later) — [1.32]: calendar schedules, cron, and `date + 1 month`

Reid's rulings: both spellings (prose canonical, `cron "…"` escape hatch); zone optional,
**UTC** default; a day a month lacks is **skipped**, with an Advisory recommending `on last
day`; calendar arithmetic in the same pass. Planned in plan mode
(`~/.claude/plans/fluffy-wiggling-lovelace.md`), built in four commits: parse + prettify + JSON
(`5fbd547eb`), BAST tags 27/28 at revision 36 (`290e9d5c6`), validation with seven Errors and
the Advisory (`737c3458d`), `CalendarPeriodLiteral` with clamping, tag 29 at revision 37
(`d4e70141b`). CM `3fa9fca`; reference in `docs/claude/language-constructs.md`.

What it taught:

- **JSON belongs with the PARSER, not with BAST.** riddlLib's fixture sweep carries every
  `**/input/**` fixture through JSON, so a new fixture is red until JSON can carry it.
- **Each revision bump makes the committed `NotImplemented.bast` unreadable**; it was
  regenerated twice, and `cmp` showed only the revision byte change each time.
- **Time zones are checked by SHAPE, not tzdb**: `scala-java-time` has no tz data on JS/Native,
  and a JVM-only lookup would have the platforms disagree about one model.
- **Precedence, decided by structure**: a whole schedule beats a same-named value (`every day`),
  a fragment falls back (`every month` with no anchor); arithmetic needs a number before
  `month`. Pinned by tests in both directions.
- `the` became required in ordinal forms (`on the third wednesday`); the plan's yearly sketch
  had omitted it. The lexer admits hours 24-29, so the time range is a validation Error.
- The CM sections for recurrence and opacity written on 2026-11-19 had never been committed in
  the top-level repo; committed as written (`64a2fde`) before the [1.32] record.

Census: zero movement from [1.32] across 191 models.

## 2026-11-20 — 2.7.0 binary compatibility restored; [1.31] closed

**MiMa against 2.7.0 was RED at HEAD, and nothing had run it since 2.7.0.** Recurrence added
trailing fields to `AST.SendStatement`, `JsonModel.SendStmtDto` and `JsonModel.OnClauseDto`,
which removes the old `<init>`/`apply`/`copy` shapes -- a binary break within 2.x. Shimmed the
`Ask`/`AskValueDto` way. **One shape cannot be shimmed**: a four-field secondary constructor on
`SendStatement` is refused by Scala.js ("Cannot disambiguate overloads for exported method"),
because `@JSExportTopLevel` exports every constructor and the primary's `every` is defaulted --
and `private[language]` does NOT exempt it. So `build.sbt` filters exactly
`SendStatement.this`; only a raw `new SendStatement(4 args)` is uncovered. The private
`ValidationPass.MessageCarriage` is filtered too (Scala-private, bytecode-public). All of it is
on [5.10]'s 3.0 removal list. **Lesson: the next trailing field on an exported AST class meets
the same wall; the apply/copy shim plus a ctor filter is the recipe.**

**[1.31] closed.** `CollectionPredicate` and `CollectionFilter` joined
`CollectionValues.alwaysParenthesized`, so `(all of xs as l where p) and q` no longer prettifies
into `all of … where p and q` (the predicate swallowing `q`). The emitter's `emitOperand` reads
the same predicate, so one edit covered both copies. Pinned by six new cases in
`ValueFormsRoundTripTest`, red before the change (control and prettify), green after. Prettify
now writes `not (any of …)` with parentheses, as it already did for `one of`.

**[1.30] closed.** `checkArgumentTypes` now runs the constructor's value checks -- numeric and
literal conformance, `checkAssignable`, optional-into-required -- for EVERY argument, so calls,
`create` and `terminate` get exactly what constructors get; the constructor's private copy is
deleted rather than left to drift. `declaredIn` (the type, function or processor) is threaded so
an `Id(...)` in a parameter resolves where it was declared. **Census, 191 models: exactly one new
finding** -- reactive-bbq passes a QUOTED path (`"event.orderPayment.paymentAmount"`) to a
`Decimal(10,2)` input. True positive; task filed in riddl-models, and `RiddlModelsRoundTripTest`
is red on it until they fix it. Writing the tests found [1.33]: `true` fills an `Integer`
(`Bool extends IntegerTypeExpression`), for constructors too. **Closed the same day as
INTENDED** (Reid: `true` == 1, `false` == 0, as originally designed); no code change. The
converse followed: the integer literals `0` and `1` now fill a `Boolean` (any other number,
`1.0` included, is still refused), pinned in `ValueLiteralAndCardinalityTest`; CM §"every value
is typed" records the mapping as a must-preserve. Purely a relaxation, so the corpus can only
lose errors.

**[2.20] and [2.21] closed (Reid's rulings, 2026-11-20).** An entity with no handlers anywhere
is now reported ONCE, as Completeness 4f (`entity-no-handlers`); the Error
`entity-no-handlers-or-states` is no longer emitted. `entity-state-no-handlers` survives only
where 4f is silent -- some states have handlers and this one, with no entity-level handler, has
none -- and is Completeness now. That partial case was my reading of the ruling, not part of it;
Reid's ruling covered the double report only. The FSM no-transitions check carries the new
`entity-fsm-no-transitions` and reads the STATES' handlers (canary: reverting that line reddens
`EntityHandlerReportingTest`). **"Retire the code" could not mean `RuleId.retired` yet**:
`RuleIdTest` forbids a live case there, and deleting the case is a MiMa break, so both old cases
stay "NOT EMITTED" (the `StateNoInit` precedent) and their retirement is on [5.10]'s 3.0 list.
Consumers keying on the codes need telling: synapify, riddl-vscode.

## 2026-11-19 (overnight, later) — opacity is one rule for both sides

riddl-models (task `2026-11-19-handlerless-app-sends-but-cannot-receive`) measured that a
handler-less `application context` was trusted to SEND (`isOpaqueProcessor`: no clauses ⇒
opaque) but held literally to RECEIVE (`checkInletsAreReceived` exempts Context and Projector
via `lacksNoHandlerRule`). Reid's question settled it: with no clause, where would the `send`
be written? Four rulings, all accepted: a handler-less Context/Projector is LITERAL on both
sides; an `external context` is opaque on both (its inlets were still reported -- a second
asymmetry the task did not see); handler-less entities/streamlets/repositories/adaptors stay
opaque because their own "should have a handler" rule speaks once; a group input means a USER
issues the command, a process uses `on every` / `send … every`. CM §8.1 and §31.1.

**The diagnosis was narrower than the report.** The asymmetry was never "applications"; it was
the two kinds that have no "should have a handler" rule, for which "opaque" had come to mean
"nothing reports anything".

**Two false zeros in my own census script before it measured anything**, both macOS-isms: BSD
`sed -E` has no `\s` (every entry-point path came out empty, so all 191 models were skipped
and the totals printed blank), and BSD `sed` has no `\x1b` (ANSI would have survived, so
`^[error]` could never match). `perl -pe 's/\e\[[0-9;]*m//g'` and `[[:space:]]` fix both;
the counters were then calibrated on a known positive. Script kept at the session scratchpad,
not committed.

**Corpus: no movement at all** -- 191 models, `stream-outlet-never-sent` 3 → 3,
`stream-inlet-not-received` 0 → 0, `msg-clause-undeliverable` 41 → 41, errors 0 → 0, no per-model
difference. Trusted only after a positive control: the old binary reports 0 and the new one 1 on
a handler-less app with a fed-by-nothing outlet. riddl-models had already given code-generator a
group, so nothing in the corpus has the shape.

## 2026-11-19 (overnight) — recurrence: three ways to say "every period"

riddl-models (task `2026-11-19-recurring-scheduled-send-is-a-cycle`, usage-metering)
had no legal spelling for a periodic timer: an `on X` clause that closes this period
and schedules the next X was `stream-graph-cycle`, and the rule never read the `at`.
Reid ruled three things.

1. **A scheduled re-emission to an ADVANCING instant is a recurrence** (`e47af048d`).
   "Advancing" is textual: `at <instant> + <duration>`. **The ruling's hidden hazard
   was a PAST instant**: §20.7 delivers one immediately, so a blanket "scheduled sends
   are exempt" would have admitted `at closeMonth.periodEnd`, which re-fires forever
   with the same value. The task did not see this; it is why the exemption is narrow.
   The hop leaves `loopEdges` but stays in `edges`, because a tell's route may run
   through it — `messageCarriage` serves both rules, and dropping the hop outright
   would have changed tell routing in silence.
2. **A recurring send**, `send … every <period> [starting [at] <instant>]`, legal only
   in `on init` (anywhere else timers stack). `starting [at]` was Reid's spelling.
3. **A timer clause**, `on every <period>`, the simple form: no message, no ports.

Calendar schedules ("every third Wednesday") were ruled IN but deferred: BACKLOG [1.32].

**What building it taught:**

- **Adding a `RiddlValue` that is not a traversal node reddens `-Werror`** in three
  `RiddlValue` matches (Resolution, Symbols, Validation `process`), because they are
  exhaustive over the sealed hierarchy. The fix is membership of `NonDefinitionValues`,
  the union those matches already cover — not three new arms.
- **Every `OnEveryClause` carries the id `every`** (it is what prettify prints after
  `on`), so two in one handler drew `handler-duplicate-content-names`. A clause is never
  addressed by name, so `checkUniqueContent` excludes them; making the id unique would
  have broken the rendering instead.
- **`NotImplemented.bast` had been regenerated from the repo root at revision 34**
  (115 bytes, the root-relative path interned) — the very trap this notebook records
  twice. Regenerated from its own directory it is 93 bytes again.
- **A positional pattern is the compiler's list of sites**: a trailing field on
  `SendStatement` made every `SendStatement(_, …)` extractor fail to compile, eleven
  of them, which is how the field reached resolution, prettify, diagrams, JSON and
  validation without a grep.

Verified: TatSu 135/164 with ✓ on the new fixture `language/input/recurrence.riddl`;
riddl-models EBNF 191/191; JVM language 82 suites, passes 322, commands 28 (corpus
191/191 identical), riddlLib 35, riddlc 3; canaries for both new rules (the loop
exemption and `on init` placement) go red when disabled. Cold tJVM/tJS/tNative +
`riddlcNative/nativeLink`: 19 summaries, cache 0 -> 246M. **The FIRST cold run linked
nothing on JS**: a new SHARED suite called `Riddl.parse`, which reaches `java.nio.file`; a
JVM-only run cannot see that. Shared suites parse with `TopLevelParser.parseInput`.

## 2026-11-19 (late night) — a record with a method crashed validate; [severe] now located

riddl-models' task (`task/done/2026-11-19-record-with-method-as-value-crashes.md`): a value
whose type is a record declaring a METHOD, passed as a constructor argument, threw
`ClassCastException: Method cannot be cast to Field` (`db09b7b86`). The cause was
`AggregateTypeExpression.isAssignmentCompatible`: in a `for`,
`myField: Field = named.asInstanceOf[Field] if named.isInstanceOf[Field]` evaluates the cast
BEFORE the guard after it. **A guard in a `for` protects the generators before it, never a
value definition before it.** The guard was wrong in intent too (it would have made such a
record incompatible with itself), so members now compare pairwise by kind. The earlier
"unreproducible" ClassCastException in the JSON corpus run was this: riddl-models was adding
exactly that look-up to language-coverage at the time. The trace had been in the output all
along -- an earlier grep cut it at the first line and I dismissed the one cast it named.

Second criterion (`d6320be9f`): the last-resort reporter always used `At.empty`. Now each
`traverse` wraps its node in `Pass.locating`, so the INNERMOST node names itself in a
`PassFailure`; `runOnePass` names the phase for pre/postProcess and result. A try per frame,
not a "last visited" variable, because `DepthFirstPass` processes a parent after its children.
A test-only trap: two different record NAMES are refused nominally (`ArgumentTypeMismatch`)
before structure is compared, so "a structurally identical twin validates" was the wrong test.

## 2026-11-19 (night) — [1.27] step 6, the conditional value; [1.27] closed

`when c then a else b end` as a value (`1af9d704b`), an atom closed by `end`. What it taught:
**`valueTypeExpr` has no arm for a bare numeric literal, and CLAUDE.md says so** -- yet steps
3 and 5 used it anyway, so `then 1 else 0` was untyped and `maybeN otherwise "x"` validated
clean. Found only because the conditional's "not fill a String" case came back green when it
should have been red. Every [1.27] operand now types through `operandTypeExpr`, and a literal
default is judged by the literal checks. **A negative test that unexpectedly passes is the
cheapest bug report there is.** Second: `JsonUnknownKeyVocabularyTest` derives JSON keys from
DTO field names, so `ConditionalValueDto` carries backticked `then`/`else` fields.

## 2026-11-19 (evening) — riddl-examples retired; shopify-cart bisected

Reid retired riddl-examples: 9 entry points against riddl-models' 191, unmigrated since
2026-09-11, depended on by nothing outside riddl. The FooBar models moved here as fixtures.
Two of the deleted suites had stopped measuring anything: `RunCommandsOnExamplesTest` ran
`from ReactiveBBQ.conf` with no target command, which `from` does not accept, and its base's
`onFailure` never failed; `RunRiddlcOnLocalTest` read a hard-coded `/Users/reid` path.

**The shopify-cart failure bisects to `8baddef3c`** (0 errors at its parent, 2 at it), the
commit that first RESOLVED a schema link's two ends. Its link was
`field Cart.items.id to field Product.id`: an ENTITY head, then a COLLECTION field, then the
element's field. Links name stored record fields (riddl-models' 17 all do:
`field StoredOrder.orderId to field StoredReturn.orderId`), so it had never been valid; it was
merely never checked. **Same family as the GBNF-era lesson: a check that never ran is not
evidence the input was right.** Nothing to fix in riddl.

## 2026-11-19 (later) — [1.27] steps 1-5: chaining and four value forms

Built in the plan's order, each red first through every surface. What it taught:

- **A new top precedence level exposes every place that hard-coded the old top.** Making
  `otherwise` the loosest `value` level showed that `booleanAtom`'s parentheses admitted only
  `booleanExpr`, so `(a otherwise b) + 1` could not be written at all. Found by the TREE
  round trip, not by reading.
- **A form whose right edge is a full expression must be parenthesized as an operand**, or a
  BAST/JSON tree prettifies to text that re-parses differently. One predicate,
  `CollectionValues.alwaysParenthesized`, now feeds four `format`s and the emitter. B5's
  `CollectionPredicate` has the same edge and never got the rule; recorded, not fixed.
- **"Not reserved" and "in the keyword tables" are different things.** `count` was already
  both a keyword and a legal field name; `otherwise` had to join the tables because
  `empty`'s ascription stop is defined by them (`empty otherwise 0` read `otherwise` as a type).
- **The guards earned their keep**: `JsonUnknownKeyVocabularyTest` caught the new `duration`
  key, and the committed `NotImplemented.bast` needs `riddlc bastify` on every revision bump.
- **A live corpus is not a stable instrument.** With 567 uncommitted riddl-models files in
  flight, two corpus suites went red once (an arity error, and a `ClassCastException`, Method
  to Field, in the JSON round trip of `language-coverage.riddl`) and green on rerun with the
  same build. The crash did not reproduce; if it recurs, it is real and worth a trace (the
  severe message carries the stack).
- Rule ids: the plan named `value-sum-not-collection`/`value-one-of-not-collection`; both
  forms reuse `value-not-a-collection`, since an id names a rule.

## 2026-11-19 — a path through a `let` was never walked

riddl-models found `valuation.totalAssetsX.amount` (a `let` bound to an `ask`) validating
clean. `valueRefResolves` accepted a `let`-headed path as soon as the HEAD matched; the
`foreach`-element arm one line above already walked the tail (A25), so this was the sibling
that fix missed -- "fix the shape, not the instance" again. Now the tail walks the `let`'s type
(`letTypeExpr`, extracted so the walk and `valueRefTypeExpr` share one answer); a `let` whose
own type is undeterminable (prose, unresolved) is not blamed. `LetBoundPathResolutionTest`, 7
cases, red first. Corpus census: 0 errors over 191 entry points, so no misspelled paths were
hiding. Found while probing: a path through a `T?` is refused everywhere (even a correct
`E.S.opt.amount`); Reid ruled optional chaining in, as part of [1.27]'s plan.

## 2026-11-18 (late) — literals held to their type; optional into required

riddl-models, replacing `prompt(...)` yield arguments with real values, read
three validator silences as rules. Reid ruled; BACKLOG [1.28]/[1.29] done:

- **A written number reached no check at a constructor argument, `put`,
  `return` or `require … with`**, because `valueTypeExpr` has no arm for a
  `NumericLiteral`. `checkNumericLiteralConformance` is now the one judge of a
  written number: it resolves the position through aliases and cardinality
  (an aliased or `T?` target used to slip past every arm), refuses a Boolean
  by name (`Bool` extends `IntegerTypeExpression`, so numeric assignability
  would have accepted `5`), and refuses any unambiguously non-numeric target
  through `checkAssignable`. Alternations, enumerations and unresolved aliases
  stay silent rather than guessed at.
- **A time string must be ISO-8601** (`checkStringLiteralConformance`; Date,
  DateTime, TimeStamp only, per the ruling; no-lookahead regexes for Native).
  `String_` stays in the time types' compatible lists for references.
- **`T?` into `T` is an ADVISORY** (`value-optional-for-required`), kept out
  of `checkAssignable` because its membership caller asks a different
  question. Reid first said "warning"; CM §0.3 ruling 5 makes every warning
  but Style block generation, which contradicted "the generator can do
  whatever is correct", so I asked and he chose Advisory. **When a ruling's
  word is a message kind, check it against ruling 5 before building.**
- Two fixtures had been relying on the silence: `language/input/dokn.riddl`
  gave `"now"` to a TimeStamp (now `system.now`), and
  `LogStatementValidationTest` gave `0` to a `Natural`.
- Not done, filed as [1.30]: `call`/`create`/`terminate` arguments check only
  ALIASED parameter types, so a predefined-typed parameter takes anything.
- CM §0.3 ruling 6 extended in place (no lines moved); ossum.tech task filed.

## 2026-11-18 (night) — `Currency` and the zoned types did not survive prettify

riddl-models: `on init(a: Currency(USD))` prettified to `on init(a: Currency)`,
which does not parse. Lifecycle parameters (and function arguments) render
through `TypeExpression.format`; `Currency` had no override and fell back to
its bare kind. Record fields survived only because `RiddlFileEmitter` had its
own Currency arm -- the dispatch-written-twice trap again. The arm is gone; the
one `format` now serves both.

Probing every parameterized type found a worse sibling the report missed:
`ZonedDate.format` was a COPY of `ZonedDateTime.format`. Every `ZonedDate`,
record fields included, prettified into a `ZonedDateTime`; an absent zone came
back as an invented `"UTC"`; and the zone was quoted, which the grammar's bare
`zone` token rejects. So any model with a zoned type broke under `sbt r`. Both
now print their own keyword, the zone bare, and `()` when no zone was given.
`ASTTest` had pinned the wrong `ZonedDateTime("UTC")`.

BAST and JSON were never affected: both store these structurally. The new
`ParameterizedTypeRoundTripTest` compares a SHAPE that never calls `format`
(since `format` was the defect), over record fields and on-init parameters,
through prettify and BAST. Red before the fix on prettify and format; BAST
green throughout, which is what showed the AST kept the code.

## 2026-11-18 (evening) — a yield-argument prompt is fine in an external context

riddl-models (reactive-bbq), Reid's ruling: `stmt-yield-argument-prompt` now
abstains inside an `external context` (either spelling, via
`isExternalContext`). An external context's handler stands in for a system the
model does not own, so a value only that system decides (the amount a card
processor actually held) is exactly what a `prompt` describes. The advisory's
premise, "a value the handler already has", holds only for the system's own
processors. The rule is yield-only, so the task's "and matching `send`s" had
nothing to exempt. Three cases in `YieldPromptAndRangeLintTest`: keyword, option,
and the same yield in an ordinary context, which still fires. The two external
cases were red before the fix and assert no Error, so they are not vacuous.
No CM change: this decides when an advisory fires, not what a generator must
preserve.

## 2026-11-18 (later) — `ask query Q(args) of P`

riddl-models task (`task/done/2026-11-18-ask-cannot-say-what-it-asks.md`). An
`ask` named its query but could not construct it. `Ask` now carries
`args: Seq[ConstructorArg]`, as `create` does. Validation passes a synthesized
`Constructor(query, args)` to `validateConstructor`, so there is still ONE copy
of the argument rules. A bare ask of a query WITH fields is the Deprecation
`value-ask-bare-query` until 3.0 (Reid ruled it). It was the only spelling
through 2.7.0, so the compat policy rules out the Error a bare `send` gets.
BAST `FORMAT_REVISION` 33. JSON writes `args` only when non-empty, so a bare
ask serializes as before.

**MiMa: a new case-class field CAN stay binary compatible.** There was no
precedent in this repo. Three shims are needed, each a 2.7.0 signature:
`def this(old fields)`, a companion `apply(old fields)` overload, and a
`copy(old fields)` overload. With all three, `language` and `riddlLib` were
clean. Calibrated: deleting the `copy` shim made MiMa report exactly
`DirectMissingMethodProblem` on `Ask.copy`. Leave the new field WITHOUT a
default, or the old-arity `apply` becomes ambiguous. The shims are on BACKLOG
[5.10]'s 3.0 removal list.

**Trap, again: an unparseable fixture makes a negative assertion vacuous.** My
`foreach` case was written `do … end`, but `foreach` takes braces and
`in field T.f`. It "passed" because a parse error contains no error about
`code`. The test now asserts the WHOLE model is error-free AND that the
element really is the argument. This is the second time today (see the router
fixture below). The habit to keep: run every hand-written model through
riddlc before trusting a test that asserts an absence.

Verified: JVM utils 19, language 81/803, passes 309/2105, testkit,
commands 30/363, riddlLib 33/185; JS 8/42/44/1/17; Native
16/76/306/1/30/32. riddlc fails only on the known ShopifyCart case, and that
failure ends the `;` chain, so JS and Native were run separately. TatSu is
130/153, with only the new fixture added (✓). The `.bast` fixture changed in
the revision byte only. reactive-bbq: its 5 asks each draw one
`value-ask-bare-query`, with 0 errors. The CM paragraph was extended IN PLACE,
so no CM line moved. ossum.tech has a task for the language reference.

## 2026-11-18 — `msg-clause-undeliverable` missed a relay hop and a correlation

riddl-models task (`task/done/2026-11-18-undeliverable-misses-tell-relays-
and-correlation-yields.md`). Two more gaps in the delivery index, after the
two found at landing:

- **A `tell` relayed by a streamlet.** The index already recorded what a
  sender's tells RIDE (`riding`, used by `stream-outlet-never-sent`), but the
  undeliverable check discarded it. So a router relaying its context's tell to
  the entity was "undeliverable", and deleting it drew
  `msg-tell-no-route-for-type`: two rules each condemning the other's remedy.
  The check now counts an outlet a sender's tell rides as carrying it, CM
  line 1465's reading of a route.
- **A projector correlation's `yields command`** is now a load on the
  projector's admitting outlets, like a `yield`.

**Trap: a fixture that does not parse makes a positive case pass.** The first
router fixture had one outlet (a `router` needs two). Parsing failed, no
validation ran, and the "no undeliverable" assertion passed vacuously while its
negative control failed. Run a fixture through riddlc before trusting a test
built on it. Canary-checked: both new positives fail with the fix stashed.
Verified: passes JVM 308/2093, JS 44/376, Native 305/2081; reactive-bbq 6 → 3
findings of the three rules, the remaining three being other cases; both
acceptance negatives reproduce on a scratch copy.

## 2026-11-17 (late night) — `on init` is creation; no initial state; `on entry`

riddl-models asked one narrow thing (task `on-init-is-the-creation-event`, in
`task/done/`): let an event-sourced entity's `on init` morph. Reid widened it
into a language change, for 2.8.0. Commits: `909b5fc2b` (creation),
`c833fe6f9` (`on entry`); CM top-level `37cd607`.

**`on init` is CREATION**: one per entity, entity-level, and it MORPHS into
the starting state chosen from its parameters. There is no initial state.
Declaration order "is far removed from runtime concerns" (Reid). The old
forms are three Deprecations that keep their meaning until 3.0. The parser
still defaults `State.isInitial` for an entity whose `on init` does NOT morph,
because riddlg, synapify's simulator and EntityLifecyclePass read that field.
Prettify omits a redundant `initial`; otherwise every round trip would write
the deprecated marker back.

**`on entry`**: a state's entry action, run only by a LIVE morph that changes
the state. Reid's five rulings are in CM §4.5. **I got ruling 1 wrong in the
first CM draft**: I wrote that the creation morph runs the starting state's
entry. It does not, and I caught this only by rereading the diff before
committing. The code was never affected, since validation does not execute
clauses. The rulings that matter for code: placement (the state's initial
handler only), no `morph` inside, and `morph S -> S` is a Warning. That last
one is open: Reid said "a no-op or an error".

**Trap hit again: a FORMAT_REVISION bump reddens `language`** through the
committed `language/input/import/NotImplemented.bast`. Regenerate it with a
riddlc built from the tree (`riddlc/stage`, not `../bin`), running `bastify`
from the fixture's own directory. The diff must be the revision byte only
(`cmp -l`).

Filed: riddl-models (migrate the corpus: 220 `initial state` lines, 639
`on init`s), riddl-generator (lowering, plus the CM index moved +17 lines),
ossum.tech (eleven pages teach the old model).

Verification (warm cache, module by module, `testOnly *`): JVM language 81/803,
passes 308/2089, testkit, riddlLib 32/181; JS language 42/473, passes 44/376,
testkit, riddlLib 16/152; Native language 76/785, passes 305/2077, testkit,
riddlLib 31/180. commands and riddlc on JVM and Native fail only on the known
reactive-bbq `Draft` and shopify-cart cases. They have no JS row. TatSu 129/152,
with `entity-creation.riddl` ✓. Not yet certified from a cold cache.

## 2026-11-17 (night) — undeliverable clauses; two rule ids that never fired

Two task files, both done (`task/done/`), commits `8baddef3c` and
`0ae940caa`.

**riddl-models: a clause nothing can deliver to was silent.** Two new
Completeness rules, both read from ONE delivery index (`deliveries` in
`ValidationPass`): `msg-clause-undeliverable` (an `on X` clause no inlet or
direct delivery can bring X to) and `stream-outlet-never-sent` (a connected
outlet its owner never transmits on). Both abstain wherever the sender is
opaque or a type is undetermined -- they report an ABSENCE, so a guess is a
false positive. **Measuring on reactive-bbq found two false classes in my own
index before commit**: an application context's `input ... acquires` leaves on
its outlets with no `send` written, and an entity FOLDS what it yields. Both
were indexing gaps, not rule questions. What remains (90 + 17 in reactive-bbq)
was sampled by hand and is true. A third collision came from the test suite: a
processor with NO inlet already draws the missing-inlet warning, so this rule
skips it ([1.25]'s abstention).

**ossum.tech: `repo-link-type-mismatch` and `value-membership-type-mismatch`
were never emitted.** The link check could never fire because the resolver
deliberately left `Schema.links` unresolved. Resolving them exposed a latent
second bug: the check compared type expressions with `!=`, and that includes
`At`, so every link between two `String` fields would have become an Error.
**A check that has never fired has never been tested -- its comparison
included.** The membership check ran all along under the generic id.

**Consequence to watch:** link fields now resolve, so a link naming a field
that does not exist is `ref-path-unresolved`. riddl-examples' ShopifyCart has
one, which turns `RunRiddlcOnLocalTest` "validate shopify-cart" red (JVM and
Native) until riddl-examples fixes it. `Schema.indices` are still unresolved.

Verification: cold cache (`/tmp/sbt-t4`, 47M). All JVM, JS and Native suites
are green except two: `RiddlModelsRoundTripTest` reactive-bbq (the known
`Draft` errors) and shopify-cart (above).

## 2026-11-17 (evening) — three ossum.tech reports: run-on prettify, a domain's impossible fix, unchecked processor keywords

All three came from ossum.tech documenting 2.7.0, and all three were confirmed on the released
binary before any change.

**Prettify** (`7572f83fc`). Four one-line leaves (`user`, `constant`, `inlet`, `connector`) ended
in `emitMetaData`, which ends the line only when a `with` block exists, so with no metadata the
next definition — or the container's `}` — landed on the same line. Five other leaves had been
fixed one at a time over the months; the shape now has one helper, `emitLeafMetaData`, and the
test checks by shape (no run of 3+ blanks between tokens on any line), not by a list of leaves.
A function's `???` is a content item that contributes nothing, so `requires … returns … ???` lost
it; prettify writes it back whenever the body holds only clauses. Lossless: the AST was identical.

**`option external` on a Domain** (`bdb7ae3ed`) named the context intention prefix, which a domain
cannot take. It now names the prefix on each of the domain's contexts. Added beside
`DeprecatedOptions.registry` (`replacementByParent`/`forParent`), not as a field of the public
`Deprecation` case class, so MiMa stays clean.

**Processor-reference keywords** (`244bb0706`). Callers resolve a `processor_ref` as a generic
Processor, so the keyword was compared with nothing — `to repository F` naming a streamlet was
clean. `checkRef` now applies `ref-wrong-keyword` to every `ProcessorRef` (exhaustive, no wildcard)
and to a `GroupRef`. **Ruled here, for the epic position**: `flow X` in an interaction endpoint is
a GroupRef first, and may name a group OR a streamlet; anything else is the error. Two defects
surfaced by the new check, both of the "silent" family:
- `checkTellAddressing` re-ran `checkRef` on a tell target, so every diagnostic on a tell target
  had been reported TWICE. It now resolves without reporting. Visible only because the new check
  was the first whose test counted exactly one.
- A `SendMessageInteraction`'s endpoints were checked under `parents.head`, where interaction refs
  are never keyed (the `ArbitraryInteraction` arm's comment already said so), so a qualified path
  never resolved and every check on those endpoints did nothing. Keyed under the UseCase now.

Corpus census over 191 entry points: no new findings. Cold-cache run: every suite green except
`RiddlModelsRoundTripTest` on reactive-bbq, the two `value-ref-not-a-value` lines riddl-models has
not yet fixed (its task is still pending there).

Still open from the same check-tasks pass: riddl-models'
`2026-11-17-a-clause-no-connector-can-feed-is-silent.md`, not started.

## 2026-11-17 (later) — saga steps see `requires`; a value reference must name a value

Two synapify tasks, both about where a value reference lands.

**Saga steps** could not read the saga's `requires`. `valueScopeField` had arms for state,
message and Function input, and none for a Saga. The fix is one arm (`00e23112f`), and the CM
§9.4 now says so. The corpus has 7 sagas, only one with `requires`, so it gains little today.

**`s = Draft` bound to an entity STATE** and validated clean. The resolver's last resort is an
ordinary any-definition lookup, and the argument type check has no type to compare for a State.
That makes it silent on two counts. **The rule was derived from a census, not guessed.**
Temporary instrumentation classified all 20,076 value references in riddl-models:
- Field: 19,924
- lexical names: 78
- Enumerator: 47
- Type: 26, every one a clause binding (`on m: event …`, `on other as m`)
- State: 2, the two synapify reported

So `value-ref-not-a-value` admits Field, Enumerator, Constant (by definition) and Type only as a
clause binding. The corpus impact was predicted as exactly 2, and measured as exactly 2. Until
riddl-models fixes them (task filed), `RiddlModelsRoundTripTest` is red on reactive-bbq. That
test validates the live sibling checkout.

**The census exposed a bigger hole it could not close, filed as [5.12].** The same fallback can
bind a bare name to a FIELD of an unrelated message (`account = sourceAcct` →
`Elsewhere.sourceAcct`). The target is a Field, so the new rule is blind to it. The instance
synapify noticed was a State, and the State is not the extent of the problem.

## 2026-11-17 — a deprecation lasts until the next major, not forever

Reid's ruling, which ossum.tech's 2.7.0 docs audit brought to light: deprecated spellings
*"only last until the next major release"*. For API: *"API and binary compatibility must not
change until the next major release but then anything is fair game."* This REPLACES the
2026-08-31 "FOREVER from 3.0" rule. `CLAUDE.md` rule 3 is rewritten, eleven comments across
code, the grammar and tests are corrected, and BACKLOG [5.10] becomes the 3.0 removal list.
Rule-id CODES are a separate policy and still mean the same thing forever.

**The 2.7.0 release I wrote a day earlier had the old rule baked in.** The notes say
`initiate` "still parses and always will". That was faithful to `CLAUDE.md` at the time, and
it shows why the rule had to change before anything else built on it: ossum.tech was about
to "correct" seven accurate doc sentences that said "slated for removal in 3.0".

**Two rules emitted as deprecations lacked `deprecates = true`** (`type-reference-to-is-id`,
`opt-deprecated`), so `RuleId.deprecations` silently omitted them. That is the exact failure
the flag was introduced to prevent, reached by a new road: the flag is derived, but declaring
it was still manual. `DiagnosticCallSitesHaveRuleIdsTest` now scans every deprecation
call site and requires the flag. `type-reference-to-is-id` also claimed `autoFixable` while
having no fix; it now has a computed one (`Id(entity P)`).

## 2026-11-16 (evening) — `initiate` is `create`; `find` can select values

riddl-generator's task, on Reid's ruling: the value that brings an instance into being is
`create`. CREATION is instantiation; INITIALIZATION is the `on init` clause it then runs.
`initiate` parses as a deprecation (through 2.x — *"forever"* was written here first, and
was wrong; see 2026-11-17) (`value-initiate-keyword`, `--fix`-able), consumed
into the same node. `stmt-initiate-id-unused` keeps its code: published codes never change.

**3.0 CHANGE OWED — BACKLOG [5.10] (Reid asked for this note).** The JVM class is still
`AST.Initiate`; `type Create = Initiate` and `val Create: Initiate.type = Initiate` are what
the code writes. At 3.0, rename the class itself to `Create` and REMOVE the `val Create`
alias, and do the same for `JsonModel.InitiateValueDto`/`CreateValueDto`. The reason it waits:
the plan renamed the class and kept `Initiate` as deprecated aliases, which was source-
compatible, and MiMa against 2.6.0 refused it. `AST$Initiate` disappears from the binary, so
a consumer compiled against 2.6.0 dies at run time. **Aliases protect SOURCE, never BINARY**,
and the `Abstract`→`Anything` precedent the plan copied only got away with it because it
landed in 2.0.0, a major release, before MiMa had a baseline.

**`find` could not select a value of ANY kind**, which the plan had assumed it could.
`Pass.traverse` visits definitions and statements, never a value held in a field, so
`-type initiate` had matched nothing since the value existed, and `knownKinds` already listed
value kinds (`query-value`, `arithmetic-expression`) that no query could ever have matched.
Reid chose to fix it now. `Finder.fieldChildren` moved to the companion so the projection
and `Finder` share ONE table of field-held children, and `Finder.nestedValues` walks it,
stopping at nested statements (the traversal projects those). Every composite value is now a
node; plain literals and `ValueRef` (which has its own `value-reference` record) are not.
`-type initiate` maps to `create` (`FindPredicates.renamedKinds`).

Verified: every new test canaried red, MiMa green on five modules, TatSu 128/151, tJVM/tJS/
tNative from an empty cache, riddl-models census identical to 2.6.0. Three OLD tests had
pinned the word `initiate` in output (a prettify string, a diagnostic, the JSON
discriminator) and were updated. The CM carries the rename and synapify's companion ruling:
creation runs `on init`, never `on activate`.

## 2026-11-16 (later) — [5.2]: a streamlet can be referenced by what it is

BACKLOG [5.2] and synapify's 2026-11-15 task, done together. `streamletRef` took only
`source | sink | merge | split | void`, so a `flow` or `router` streamlet, or any streamlet
named by its declaration keyword, had no reference spelling. Added `flow`, `router`,
`streamlet`, plus `processor` as a deprecated, CONSUMED synonym that reuses the
declaration's `stream-processor-keyword` rule (Reid chose "Both"). No CM change: the CM
says nothing about reference spellings, and no pass reads `StreamletRef.keyword`.

**`flow` is also a group alias, and one position takes both.** The epic step `send M from
<ref>` is `processorRef | … | groupRef`. Adding `flow` to the streamlet set would have
turned today's `from flow G` (a GroupRef) into a StreamletRef: the same input, a different
AST. A `flowGroupRef` arm tried first keeps it a group (Reid: "group wins"); a flow
streamlet there is written `streamlet S`. Canary: drop that arm and the pin test reports
`StreamletRef(...flow...)`. Zero corpus uses of any colliding form.

**The JSON reader was a second copy of the keyword set**, `JsonAstBuilder.processorRef`'s
`"source" | "sink" | …` discriminator. My own tests went green without it; the fixture
sweep (`Root2JsonFixturesTest`, 121/122) caught it on the new fixture, which is the
reflectivity rule doing its job. Grep found no third copy.

Corpus census (riddl-models, 191 entry points, script calibrated on a known-bad model):
old 2.6.0 and new builds identical, 0 errors each. TatSu 127/150 with the new fixture `✓`;
reverting `streamlet_ref` fails exactly that fixture.

## 2026-11-16 — a contained group had never survived BAST

synapify (task 2026-11-14, now in `task/done/`) reported that positions after a UI `group`
come back shifted from BAST: `readGroupOrContainedGroupNode` peeked through an identifier
with `readLocation` inside a seek-and-restore, and `seek` restores the byte cursor, not
the delta base `lastLocation`. True. But the first test, which also held a `contains X as
group Y`, did not fail on positions. It failed on DECODING: Group and ContainedGroup
shared `NODE_GROUP` with different payloads, and the peek always chose Group, reading the
contained group's identifier tag (65) as an alias string index. That branch was dead, so
a contained group never round-tripped. It failed with "Invalid string table index" in
small models and could read back silently as a wrong Group once the table held 66+
strings. Fixed the CLAUDE.md way, one tag per wire shape: `NODE_CONTAINED_GROUP` (111),
`FORMAT_REVISION` 31, the peek deleted. The other five peek sites read only a tag byte.

**The canary earned its keep twice.** The first version of the test compared definition
offsets only, and it stayed GREEN with the shift reinjected. Logging showed why: in a model
without trailing metadata, the shift lands on the group's IDENTIFIER and the definitions
read back right. Synapify keys on the identifier's position, which is why they saw it.
Comparing `id.loc` too turns the canary red on all three groups. I did NOT reproduce
synapify's claim that the shift spread into the group's contents (`output Note`), even with
metadata added; the fix removes the mechanism either way, but the spread is unexplained.
Also unexplained, from their report: a renderer-side round trip that wrote 602 bytes, not
529, and showed no shift.

**`bastify` records the input path as given**, so regenerating `NotImplemented.bast` from
the repo root grew it 93 → 115 bytes (`language/input/import/NotImplemented.riddl`).
Run it from the fixture's own directory; the diff is then the one revision byte.

## 2026-11-13 — ten diagnostics had no rule id, behind a guard that could not see them

synapify asked for an id on "has only empty handlers" (task from 2026-11-11, now in
`task/done/`). Only the ENTITY message lacked one; the adaptor's has carried
`adaptor-empty-handlers` since rule ids landed. The real finding was the cause: `ruleId` is
required only on the `Accumulator.add*` helpers, so a site that builds `Message(...)` or calls a
`Messages.*` factory and passes it to `messages.add` compiles with none. Ten validation
diagnostics did, and now carry ids:

- entity: `entity-empty-handlers` (the asked one), `entity-fsm-too-few-states`,
  `entity-state-no-handlers`, `entity-no-handlers-or-states`
- naming: field names REUSE `field-should-be-lowercase` (same rule, another site);
  `field-method-should-be-lowercase`, `field-method-arg-should-be-lowercase`
- `type-pattern-invalid-regex`, `saga-step-uncompensated`, `saga-step-too-many-fail-points`

Texts and kinds are unchanged. Two sites stay id-less on purpose: `Pass.scala`'s
exception-as-Severe, and ResolutionPass's `--debug` trace.

**`EveryDiagnosticHasARuleIdTest` already existed**, and its header argued a call-site census
was the wrong tool. It asserts over the OUTPUT of one messy fixture, which catches any
construction form but only for the checks that fixture trips, and none of these ten. The new
`DiagnosticCallSitesHaveRuleIdsTest` scans every `passes` source; each test covers the other's
blind spot. Canary-checked on JVM and Native by removing an id.

**Trap hit:** the first version used a regex LOOKBEHIND, which Scala Native's engine lacks. As a
`val` it threw at class initialisation, so `passesNative` reported "Error during tests" with
2002 passing and zero failed, and the `;` chain stopped there. Check the preceding character
in code instead.

Noticed, NOT changed (the task said same text, same kind): an entity with no handlers and no
states draws BOTH the Error `entity-no-handlers-or-states` and the Completeness
`entity-no-handlers`; and `entity-fsm-single-state` is attached to the "no morph or become"
message, which its name does not describe.

Verified: tJVM, tJS, tNative all green (JVM/JS in one run, Native re-run after the fix:
7 rows, 0 failed).

## 2026-11-08 — 2.6.0 released

The tag is on `955374707`, and every gate ran from a throwaway cache
(`/tmp/sbt-verify-260`, 279M):

- MiMa: six clean reports against 2.5.0, baseline confirmed
  `Set(com.ossuminc:riddl-passes:2.5.0)`.
- Tests: 19 suite summaries, 8113 succeeded, 0 failed, 2 canceled (the network test).
- Publish: 80 published lines.

Release Artifacts run 42439959961 was green. It was the first live test of the openssl pin,
and it held: the runner's libcrypto symlink was moved to `openssl@3`, and the guard printed
`OK: links openssl@3 only`. The tap formula followed to 2.6.0 with `@3`.

**The MiMa gate's first real use raised the question of what a CLEAN report proves.**
MiMa prints nothing on success, and the first run came back clean with 75–87% of its
tasks cached, so silence was ambiguous. Re-running from an empty cache, with
`show mimaPreviousArtifacts` alongside, settled both halves: what it compared against, and
that it actually ran. Do that again whenever a gate's success is silent.

## 2026-11-07 — R5: a fold may not read the clock; repository writes are per entity

Two riddl-generator tasks, both closed.

- **CM §5.6/§5.7.** A repository is single writer PER ENTITY, not totally ordered. A write
  names its entity by its message's first `Id(E)` field. `option available` is the CAP
  choice: during a partition, keep operating and give up consistency.
- **R5, `entity-event-sourced-fold-nondeterministic`.** `system.now`/`system.random` in an
  own-event fold is an Error.

**The corpus changed the design question.** riddlg reported one site, a `morph` setting
`createdAt = system.now`. The census found three, and two were `tell` arguments, where the
first draft's message ("would produce a different state") was simply false. That was a
design checkpoint, not a wording fix. Reid chose to ban every read rather than narrow the
rule to state-reaching ones, and the message now states whichever consequence actually
applies. **A diagnostic's stated REASON has to be true at every site it fires on**, and
only the corpus shows the sites nobody imagined.

**A red corpus stops the `;` chain, and the order of the aliases decides what it hides.**
`; tJVM; tJS; tNative` stopped at `commands` and ran neither JS nor Native. The second run
put JVM last and still lost the rest of `tNative` to `commandsNative`'s copy of the same
corpus test. Certifying through a known-red corpus means running the remaining rows by hand
and counting to 19 summaries.

`/ship` now gates on MiMa (step 8a) and moves `V.previous` after each release (13a). Reid:
MiMa runs in `/ship` only.

## 2026-10-31 — toolchain and dependency upgrade

sbt 2.0.6 to 2.0.12, sbt-ossuminc 3.1.0 to 3.2.0, then 13 library bumps, all checked to
need scala3-library 3.9.0 or older (Scala stays 3.9 until the next LTS, Reid). Two cold
three-platform runs, before and after the library bumps, gave identical counts: 19
summaries, 8095 passed, 0 failed. Three things worth keeping:

- **The gate never touches sttp.** Its only test, `LoadBytesNetworkTest`, cancels unless
  `RIDDL_NETWORK_TESTS` is set. It accounts for both "canceled" counts in every full run.
  Set it when sttp or `NativePlatformContext` changes.
- **The notices were already stale before this change.** `scala-xml` was listed but shipped
  nowhere. Diffing the shipped artifact sets before and after the bumps found it, along with
  `scala-collection-compat`, which sconfig 1.12 dropped. Diff what ships; don't read the
  notices.
- **MiMa was configured but compared against 1.0.0, and nothing runs it.** The baseline is
  now 2.5.0, calibrated by a canary rename that it caught. Six modules are clean. Wiring
  `mimaReportBinaryIssues` into a gate is a separate decision.

## 2026-10-30 — 2.5.0 released

Shipped after riddl-models cleared `msg-tell-no-route-for-type` (2,026 Errors to 0). Gate:
`; clean; tJVM; tJS; tNative; publish`, 19 suite summaries, 0 failures, `commands` 357 on
JVM and Native including the corpus round-trip. MINOR because a new Error can fail a model
that validated on 2.4.0. `publish-and-stage.sh` failed once at `utilsNative` compile and
passed on an immediate rerun with no source change; `utilsNative/compile` alone was clean in
between. Not diagnosed. If it recurs, keep the full log.

## 2026-10-21 — the "incognito duplicate" was a tell with no route

riddl-generator reported one order producing four kitchen tickets in reactive-bbq, and
diagnosed it as the same event put onto one outlet twice: a `send` plus a `tell` whose A6
outlet it was. Reid ruled cases 1-3 a non-blocking warning, an ambiguous route a separate
diagnostic, and case 4 deferred ([5.9]).

**The first build measured wrong, and the measurement is what showed it.** Deriving a tell's
outlet over `connectorAdjacency`, which carries no types, made 1,821 corpus tells
"ambiguous". reactive-bbq's split drew the ambiguity warning instead of the duplicate the
task asked for. In generated models nearly every split outlet reaches nearly every entity
through context routing. Reid approved type-aware routes: a message arrives only at an inlet
admitting it and continues only through an `on X` clause that transmits X. That is exactly
`checkMessageLoops`' semantics, so its graph was extracted (`messageCarriage`) rather than
copied.

**Type-aware, both counts went to ZERO, and the zero was the finding.** `TableOrder`'s inlets
admit only commands; the split tells it events. No route exists. The generator's fourth copy
was an event delivered over a path that cannot carry it. Reid: *"If there's no route to the
destination for a tell, isn't that a model error?"* Ruled an Error and a separate rule,
`msg-tell-no-route-for-type`, because its remedy is an admitting inlet, not a connector.
Corpus: 2,026 Errors in 186 of 191 models, and no other rule errors. A temporary diagnostic
first split the 3,778 no-route tells into 1,752 self-tells (exempt as under A6) and 2,026 real
ones, before a rule was written.

**Lessons.**
- **A rule that names a route must agree with the rule that names the channel.** A6 asks "is
  there any connector path"; the outlet derivation asks "which path carries this". Using A6's
  graph for the second question produced plausible, false diagnoses, and a consumer had
  already lowered code from the same mistake.
- **When a fix drives a count to zero, ask what the zero means before celebrating it.** Here
  it meant the reported defect was a different defect.

Commands' `RiddlModelsRoundTripTest` is red (186 models) until riddl-models migrates; Reid
chose to commit anyway. Tasks filed in riddl-models and riddl-generator.

## 2026-10-07 (evening) — 2.4.0 released

The release came from `/ship 2.4.0` at `93c16cec2`
(https://github.com/ossuminc/riddl/releases/tag/2.4.0).
- `clean; tJVM; tJS; tNative; publish`: 19/19 module summaries, 8050 tests passed, 0 failed.
- `publishLocal` done, including the npm tgz.
- The native `riddlc` 2.4.0 is built at `target/out/native0.5/scala-3.9.0/riddlc/riddlc`.
- The triage task moved to `task/done/`.
- ossum.tech's language-reference task is waiting on a staged 2.4.0 binary.

## 2026-10-07 (later) — [1.26] Phases 2–5: every value is typed, by a type NAME

**Reid confirmed the six judgement calls made while he was away (2026-10-07):** ship everything
as ONE 2.4.0 rather than a 2.3.2 patch first (2.3.2 would have carried the unreleased
`ValidateResult.advisories` addition); `x == empty` as new syntax; a `constant` is not an
`empty` position; a bare predefined type (`Real`) is a type NAME and a parameterized one is not;
`typeRef` derived on read rather than stored on the BAST/JSON wire; `log empty` and `empty ==
empty` are untyped Errors.

**What landed.**
- **Phase 2.** A bare `empty` is checked at every position that supplies a type, through one
  helper (`checkEmptyFits`) that works on the type AS DECLARED. Inline fields are checkable now.
  `empty` is an arithmetic atom, so `x == empty` compares.
- **Phase 3.** `EmptyValue` and `PromptValue` carry `typeRef` (a name), and `typeEx` is
  deprecated but mirrored. `typeRef` is derived on read, so it travels on neither the BAST nor
  the JSON wire: no FORMAT_REVISION bump, and old files load to the parser's AST.
- **Phase 4.** Three Errors: not-a-name, untyped, and a syntactic contradiction.
- **Phase 5.** CM §0.3 gained ruling 6.

Corpus census, run with `validate --json` on all 191 entry points and calibrated on a
known-positive first: **0 errors on 2.3.1, 0 on the candidate.** The ~1000 bare `empty` uses
are all in typed positions. Riddl-models needs no migration, and the rulings were chosen so
that it would not.

**What it taught.**
- **The `where` bug was a LIST believed complete.** The ascription guard named the
  statement-leading words and its comment called that "COMPLETE rather than heuristic". `where`,
  `to` and `in` follow values too, and they are not even reserved: they're readability words,
  absent from `Keyword.allKeywords`. Three positions failed the same way, found by writing the
  per-position tests. A guard against "what may follow" has to be a category, because a list is
  complete only for the constructs that existed when it was written. `EbnfReservedWordsTest` now
  compares the EBNF's hand-kept lists with the Scala ones.
- **"Formats as one word" is not "is a name".** The first cut at a bare-predefined-name test used
  `p.format.matches("[A-Z][A-Za-z]*")`, and `Currency(USD)` formats as `Currency`, which turned
  ten round-trip tests red. The right question is whether the bare word rebuilds the same node
  (`PredefTypes.typeExpressionFor(p.format) == p`). A test written against the representation
  passed on the data I imagined. The one written against the meaning passed on the data there
  is.
- **A dispatch written twice, again.** `ProjectionPass` held a second `admitsEmpty`, and it had
  the alias defect Phase 1 removed from the first. `dump --json` told riddl-models that an
  alias-typed optional field could not be `empty`. Found by grepping `typeEx` reads for Phase 3,
  not by looking for it.
- **A pre-existing reflectivity hole surfaced.** `emitTypeExpression` drops an alias's keyword
  (BACKLOG [1.10]), so `empty record R` prettified to `empty R` and re-parsed with keyword
  `type`. The name ascription is now emitted as the `TypeRef` it is. [1.10] itself is untouched.
- **`@JSExportTopLevel("PromptValue")` was attached to `EmptyValue`.** It sat above EmptyValue's
  scaladoc, so PromptValue had no JS export at all. This is the reattachment trap CLAUDE.md
  already describes, and it was found by reading the node, not by any build.
- **Deprecating a field under `-Werror`.** `passes` and `riddlLib` compile tests with `-Werror`,
  so 61 test reads of `typeEx` failed the build until they moved to `ascribedType`. That pressure
  is what makes the deprecation real. `language` compiles with `--no-warnings`, so the AST's own
  accessors can read the field freely.

## 2026-10-07 — [1.26] Phase 1: the rule's own spelling could not validate

riddl-generator's task asked riddl to restore "every value is typed, by a type
NAME" (BACKLOG [1.26]). Reid settled eight design questions first. Phase 1 is
the piece riddlg is blocked on. It was planned to ship alone as 2.3.2; Reid later folded it
into 2.4.0, since 2.3.2 would also have carried an unreleased API addition. On 2.3.1, `empty
MaybeNote` (with `type MaybeNote is String?`) was refused, because `admitsEmpty`
matched the alias node itself and an alias has no cardinality of its own. The
same defect gave every alias-typed constructor field a false
`EmptyNotAllowedForField` for a bare `empty`. The corpus never hit it only
because its optional fields are typed inline. The fix is one line:
`admitsEmpty` now matches `aliasFreeTypeExpr(te)`, which already follows
aliases (never cardinality) and already carries the `eq` visited list.

**What it taught:** a helper that answers a TYPE question has to say whether it
looks through names. `admitsEmpty` was written against the four cardinality
wrappers and was "total" over them, which made it look finished, but its domain
was every TypeExpression, and aliases are the commonest one. This is the
"enumerate the domain of the FUNCTION, not of the nearest-looking type" trap
again. Six new `EmptyValueTest` cases; four were red before the fix, and they
went red for the predicted reason. Cold-cache certification: 19/19 module
summaries green (JVM 7, JS 5, Native 7), throwaway cache 233M.

## 2026-09-28 — a severity band and a predicate stop agreeing when you add a kind

riddl-models: `Messages.justWarnings` returned advisories, whose own `isWarning` is false. It
filtered `kind < Error && kind > Info`; `Advisory` has severity 1, tied with `StyleWarning`
deliberately, so it sat inside the band while reporting that it is not a warning. Their
"zero errors and zero warnings" test had been red since the kind landed.

**The interesting part is what was NOT broken.** The report's "why it matters" implied the kind's
no-block guarantee was at risk. It was not: `--fail-on` decides through
`ValidateCommand.severityRank`, which asks `isWarning`, and the summary line counts advisories
apart — riddlc's CLI was printing *"0 errors, 0 warnings, 1 advisory"* for the exact model whose
library-side test was failing. Verifying that before touching anything is what turned a
"guarantee failed" report into its real shape: **one accessor disagreeing with the rest of the
codebase.** The general form is worth keeping — a severity BAND and an `isWarning` PREDICATE agree
only while every warning-range severity belongs to a warning kind, and `Advisory` was designed to
violate exactly that. Audit `kind <`/`kind >` filters whenever a kind is added.

**Why it survived a suite that tests this accessor four times over**: `MessagesTest`'s `mix` list
contained no advisory, so nothing there could see the mishandling — the same vacuous shape as a
fixture in a skipped file. A `mixWithAdvisory` sits beside it now, and the canary was to restore
the band and watch exactly one new case redden.

Closed as `task/done/2026-09-25-justwarnings-includes-advisories-whose-iswarning-is-false.md`,
with the report's own "the guarantee is at risk" framing corrected in its Results rather than left
to mislead the next reader.

**A filter after `Files.walk` is not a prune**, which is the second thing that session taught.
`FindTypeVocabularyTest` walked `../riddl-models` and dropped `/target/` paths afterwards — but
the walk STATS everything it descends past, so it traversed a sibling repo's whole build output,
and a concurrent sbt run there deleted a cache file mid-walk: `NoSuchFileException` thrown from
INSIDE the walk, where no downstream filter can reach. Now a recursion over `Files.list` that
skips a `target` directory instead of descending it (`Files.walkFileTree` would also work, but
its Scala Native support is not something to assume). The test's own `models.size must be >= 190`
floor is what proves the prune kept the corpus rather than quietly shrinking it — the reason to
put a floor on a corpus suite in the first place. Left out of CLAUDE.md deliberately: the trap is
documented at the site, and CLAUDE.md is already past its size budget.

**Two APIs needed a bucket, not just a filter.** An advisory is in none of
`RiddlLib.ValidateResult`'s errors/warnings/info (`info` is severity 0), so it reached consumers
only via `all`; the JS facade had the same hole. Both gained `advisories`, and so did
`index.d.ts` — a JS bucket nothing declares is invisible to the consumer it exists for. No CM
change: this moves no conformance bar, it makes an accessor agree with one the CM already states.

## 2026-09-25 — the third boundary that is not an entity

riddl-models' last open report: reactive-bbq's `TicketDisplaySink` — a kitchen display, made a
real sink on Reid's own ruling that a monitor must not send — drew
`handler-streamlet-foreign-message`, *"handles messages but does not dispatch to any entity via
'tell'"*. There is no entity to tell; telling the ticket back to the entity that yielded it is
the round trip riddl-generator had just had removed.

**The rule's own comments recorded it being narrowed twice, and both narrowings had the same
shape: exempt a KIND.** First the routing shapes (`split`/`merge`/`flow`), then Repository and
Projector at rc.16 (25 false positives in riddl-examples, 3 here), each on the reasoning that
the processor is a boundary into something other than entities and the event it received came
FROM an entity. A screen is that argument a third time.

**The lesson is about the shape of the rule, not the count of exemptions.** "A sink dispatches
into entities" was never a fact about sinks — it is a fact about one USE of them, the intake
sink. So every new boundary (storage, a projection, a display) arrives as a false positive in a
model that is already correct, and the fix each time is to name one more kind. Reid approved
narrowing the QUESTION instead: has the sink SAID what it does with what it receives? Work says
yes — a `tell`, a `log`, a `put`, a write, a refusal, a code block; prose says no, which is the
reading `do` gets everywhere else in the language. `isExecutableStatement` was extracted out of
`classifyHandlers` so there is ONE enumeration of "real work" rather than two that can drift.

**Shipped as 2.3.1 and verified against the corpus**: the single finding went 1 -> 0 across 191
entry points with 0 errors, and the instrument was calibrated first on the same shape with the
`log` removed (which must, and does, still report). `task/done/2026-09-23-a-display-sink-has-no-
entity-to-tell.md` carries the numbers.

**What nearly went wrong: the message moved with the rule.** `CompletenessTest` asserts this
warning's ABSENCE in four negatives by filtering on a message SUBSTRING. Had the constant kept
the old words, every one of those four would have become vacuously true — the same false-green
family as an abstract spec or a `TestData` lambda on a plain base, arriving through a diagnostic
reword rather than a test edit. Changed together, and `TerminalSinkDoesWorkTest` was canaried by
reverting the condition: exactly the two new positives redden, the prose negative control and
the tell case stay green.

## 2026-09-23 (later) — two reports from riddl-models, and the dispatch I did not know I had

**`dump --json` threw a MatchError on five statements for two days.** `ProjectionPass.
addStatementFacts` is total BY HAND with no wildcard, `commands` compiles with `--no-warnings`,
and the JSON writer I DID update (`JsonifierPass`) is a second copy — so B7's `log` and B2's four
storage statements projected as an exception while `riddlc validate` was clean and their own JSON
round-trip test passed. Every tool in riddl-models reads `dump --json`; the scripts doing the B2
migration were the ones blocked.

The lesson is not "add five arms". It is that **a hand-total match in a `--no-warnings` module
has no compiler behind it**, and that my JSON test proved nothing about the other writer. The
guard is now `DumpProjectionFixturesTest`, sweeping all 148 `**/input/**` fixtures through the
projection (105 parse, 2945 records): the reflectivity rule already forces a fixture per
construct, so the next missing arm reddens here. Canary-checked — it names the two fixtures.

One claim in their report was false and worth correcting: `dump` exits **8**, not 0. Their
`riddlc … | wc -c` took `wc`'s status. A `[severe]` plus an empty document read as success
because of the pipe, not because of the exit code — `set -o pipefail` is the fix on their side.

**Origination is about what a processor RECEIVES.** Their second report: a pure sink below an
application always drew `stream-sink-reached-by-no-source`, because `originates` required no
inbound edge and an `application … as merge` consumes results. Reid's ruling sharpened their
proposal: *a yield/reply sender originates that reply, so the application receiving it is the
receiver, not the originator* — hence **an outlet AND no inlet admitting a command or query**,
which subsumes the old graph-head case vacuously.

**It moved in both directions**, and I nearly shipped a test that could only see one: a
processor receiving a command with nothing feeding it is no longer an origin, so a sink below it
now reports. Corpus: reactive-bbq 2 completeness warnings → 1 (their finding gone), zero new
findings across 191 entry points — calibrated on a known positive first, because a rule that only
loosens is indistinguishable from a rule that stopped running.

## 2026-09-23 — B5: collection predicates, and the line where the language stops

`all of xs as e where p`, its `any`/`none` siblings, the filter `xs as e where p`, `count of xs`
and `xs contains x`. riddlg's kitchen guard — the prompt its AI got wrong twice — is now
`when all of TicketData.items as item where item.ready then`. **`map` is out by Reid's ruling**:
it takes a per-element expression, i.e. a lambda, and a lambda is general computation. The four
forms ASK QUESTIONS about a collection; they do not build one. That is the same line B4 drew at
power and roots, and the CM states it as a boundary rather than an omission.

**`x in xs` became `xs contains x`**, and the reason is worth keeping: `in` on the expression
ladder would have consumed the `in` of B2's `store <value> in <table>`, which landed the day
before — for a non-constructor value the ladder reaches the postfix first and the statement then
fails at its own `in` behind a cut. I found it while wiring the parser, stopped, and asked; Reid
chose `contains`. **A feature landing can narrow the next feature's spelling**, and the cheapest
time to discover that is before the syntax is public.

Four things the tests found that reading did not:
- A form legal in a CONDITION must extend `BooleanExpression` — `when` filters the ladder to
  that trait, so a plain value is a PARSE error there. (It is also why `when <filter> then` does
  not parse, which is the right answer.)
- The quantifier must be tried before `emptyValue`: `none` is `empty`'s synonym and that rule CUTS.
- `count of` taking an `additive` made `count of xs + 1` mean `count of (xs + 1)`. Found by a
  typing probe whose message named the wrong operand type; its operand is an atom now.
- **A round trip comparing TEXT passed while the TREES diverged**: `count of (filter) > 0`
  formatted without its parentheses and re-parsed as `count of xs as i where (p > 0)` — same
  text, different program. `format` parenthesizes an infix operand now and the suite compares
  trees. The sharpest instance yet of "prettify is the oracle": the oracle has to be the TREE.

riddl-generator's eight features are all decided and built: B1, B2, B3, B4, B5, B6, B7, B8.

## 2026-09-22 — B2: the repository says what it DOES with its storage

`store`, `upsert`, `update`, `delete` (repository-only statements) and `query [one] T [where …]`
(a VALUE, so it composes with `let`/`reply`/`foreach` and, later, B5). Reid ruled B2 in with
`upsert` added; B3's `key on` landed the day before and is what gives `upsert` its row identity
— an upsert without a key is now an Error rather than an invented surrogate.

Three things worth keeping:

- **A repository statement addresses ITS OWN repository's storage**, so the schema is found
  structurally among the enclosing repository's schemas, not through the refMap — which holds
  no Schema at all, because ResolutionPass records nothing for a Leaf whose references live in
  fields. The first draft went through `refMap.definitionOf[Schema]` and resolved nothing.
- **The row scope is `foreach`'s mechanism, reused whole**: the stored record's fields threaded
  through `elements`, so `where reservationId == e.reservationId` reads row-then-message and a
  row field shadows a same-named message field by the same rule an element does.
- **An EMPTY `PathIdentifier` cannot go through `writePathIdentifierInline`**: it writes
  count=0, which the reader takes as "interned, read an index", and the stream derails one node
  later. A bare table (empty schema path) hit it immediately; the fix is to write the table as
  ONE path and split on read. The error named a node six statements away, as BAST errors do.

Also found by a probe rather than by reading: `update`/`delete` never called `checkTable` in the
first draft (only `store`/`upsert` did, via the value check), and `checkUpdateAssignment` used
`valueTypeExpr`, which deliberately has no arm for a bare numeric literal — `set size = 5` was
silently unchecked until it used B4's `operandTypeExpr`.

## 2026-09-21 (night) — B3: schema keys and history

`key on field F` (a UNIQUE natural key; several keys are several constraints, no composite) and
`of X as R with history` (an append-only history the generator maintains). Reid ruled both
halves in; B2's `upsert` will identify its row by the key, so this went first. The corpus has
334 `index on <…Id>` lines that are `key on` candidates and eight event-log repositories that
are `with history` candidates; nothing moved (191/191 at 0/0).

Design notes worth keeping: the new Schema fields went AFTER `metadata` so the three positional
constructors kept compiling — a small rule, but it is why this took an hour and not an
afternoon. And `with history` on the data line collides with the schema's own `with { }` on
exactly the last data line; `NoCut` around the optional keyword pair is the third instance of
the same idiom this month, so CLAUDE.md now states the rule rather than the instance: an
optional keyword that shares a prefix with what may FOLLOW needs `NoCut`, or the keyword cut
turns "not present" into "parse error".

## 2026-09-21 (evening) — B7: `log`, the twenty-second statement

`log <value>` — record a value for humans. One keyword, one operand, no `audit` synonym (two
spellings of one statement is the `do`/`prompt` situation the language is still deprecating its
way out of). Deterministic, not state, not a message, legal everywhere including a function
body, executable for `classifyHandlers` so `on other is { log m }` is not a prompt-only handler.
BAST revision 27. The corpus is unmoved (191/191 at 0/0); riddlg's "34 `do` under `on other`"
have since become deliberate `do "… change nothing here"` discards, and the 23 `do "log …"` /
`do "record …"` statements corpus-wide are the migration candidates.

Building a statement after building a value kind is instructive: the compiler names the three
exhaustive `Statement` matches, and the catch-alls are exactly the ones `append` needed a week
ago — the list is now in CLAUDE.md. The one thing nothing named was `KeywordsTest`'s
hand-maintained count (169).

## 2026-09-21 (later) — B6 and B8: two lints, one afternoon

`stmt-yield-argument-prompt` (Advisory, per argument): a `prompt(...)` as a yield argument —
267 in the corpus, and riddlg measured it as the hole the AI fills worst. `stmt-do-validates-
a-range` (Style): `do "validate X is between 1 and 20"` is a range type in English; population
exactly one (`Reservation.riddl`, `partySize`). The other 37 "greater than zero" prompts in the
corpus are `when prompt(...)` VALUES, which B4 made expressible as comparisons and which the
lint deliberately does not touch — the verb is required, so a `do` that mentions "between" in
passing is not matched either.

Small lesson: a canary cannot be `()` under `-Werror` ("a pure expression does nothing in
statement position" is a warning, and warnings are errors in `passes`); delete the call
instead. And `validateStatement` DOES reach a `do` nested in a `when` body (asserted), which
narrows CLAUDE.md's "never sees statements held in a FIELD" to the effect bans that need the
threaded `let` scope.

## 2026-09-21 — B4: arithmetic, bounded, and every expression gets a real type

Reid reversed the 2026-08-23 "RIDDL does no arithmetic" ruling on the 18th, strictly within
riddlg's ask, and the plan review on the 21st sharpened the one thing the plan had wrong: I had
written that a boolean expression's type "is None" and proposed typing arithmetic by category
string. *Boolean expressions are `Boolean`; a numeric expression is the SMALLEST constrained
numeric type its operands admit.* That became `combineArithmetic`'s lattice join (`Natural <
Whole < Integer < Real < Number`, Decimal/Current/Range on the side) with two forced widenings
(`-` on Natural gives Integer; `/` on Natural gives Whole) and one representation rule the CM
now states: Integer / Integer is Integer, truncating. Memory file
`feedback_expressions_get_real_types` records the correction.

**What landed.** `ArithmeticExpression` and `DurationLiteral` as Value kinds, `ConstantRef`
promoted into `Value`, and `ComparisonExpression`'s operands widened from `Comparand` to
`Value` — so `a + b > c`, `"x" == name` and `count > true` all PARSE and validation decides
(A28 s3's parse-time rejection is reversed; three tests moved from "parse error" to
"validation Error"). The ladder is `or < and < not < comparison < additive < multiplicative <
atom`. Constants may be expressions of literals, durations and other constants. BAST revision
26; JSON `arithmetic`/`duration` kinds, and `buildValue`'s `ConstantRefDto` arm stopped
degrading to a `ValueRef`. `typeExprCategory` learned `timestamp` and `duration`, so `t <
system.now` is a CHECKED comparison for the first time — and the corpus census (191/191 entry
points, 0 errors 0 warnings on both 2.2.0 and HEAD, calibrated on the summary line) shows the
new category moved nothing.

**Two traps.** `literalString` cuts after its opening quote; as an atom of the ladder it broke
`when "prose"` in seven suites at once (the ladder took the string, `booleanExprOnly`'s filter
refused it, the cut forbade the backtrack to the deprecated-string arm). `NoCut(literalString)`
— the same load-bearing wrapper `refOrLookup` already carries for `at`. And identifiers may
contain `-`, so `a-3` is one name; documented, asserted, not "fixed". The survey that preceded
the plan counted 96 dispatch sites over `Value`, 12 compile-enforced — CLAUDE.md's "EIGHT
sites" was an undercount by an order of magnitude, and the catch-alls (`Finder.fieldChildren`
was also blind to `LookupValue.indices`, `EmptyValue.typeEx` and `Constant.value`) are where
the next arm will go missing.

**Not done, by ruling**: no bare `now` (`system.now` is the spelling, 87 corpus uses); the
`on quiescence` / `times out after` windows keep their string durations ([2.19]).

## 2026-09-18 (later) — B1: `m.<field>` falls through from the envelope to the union

riddlg asked for `on other as m` to bind the residual MESSAGE so an event-log flow could write
`m.kitchenTicketId` and `kind of m`; A57 already binds `m` to the ENVELOPE. Reid: *"Keep A57;
m resolves envelope fields first, then union-common message fields."* Two consequences fell
out of that without any syntax: `kind of m` is `m.type` (the CloudEvents attribute the
envelope already carries), and `m.f` for a non-envelope `f` resolves to the field every
message that can reach the clause carries — the inlet's admitted types minus what sibling
clauses take, because `on other` is `case _`. Partial coverage is
`handler-on-other-field-not-common`, emitted from the resolver directly and the ref still
resolved, so `value-ref-unresolved` does not pile a misleading second message on.

**What building it found: A57's resolver route had never worked.** `process`'s arm for
`OnOtherClause` was `()`, so the envelope path was never recorded under the clause and
`resolveValueRef` looked it up there and found nothing — `env.source` had never resolved,
and `OnOtherEnvelopeBindingTest` had never asked (every positive was `do "log it"`). The
CLAUDE.md line "resolving to that Type makes both `x` and `x.source` work" was a description
of the intent, not of a test. Same shape as the yields comment earlier today: a claim with no
assertion behind it survives until someone builds on it. The first new test (`m.type`)
reddened for that reason before the union route was even reached.

Fixture trap, for the record: an event named `C` inside `context C` is ambiguous to a bare
`event C` in an alternation; the resolver said so correctly and I renamed the context.

`OnOtherUnionFieldTest`, six cases, canary-checked (stubbing the lookup reddens three). No
grammar, BAST or JSON change. Corpus unmoved by construction — nothing writes the shape yet;
riddl-models' eight flows need one `option message_envelope("Riddl.Envelope")` line each.

## 2026-09-18 — post-2.2.0: a stale comment, and eight proposals filed rather than built

Three riddl-generator drops. One was a re-drop confirming what 2.2.0 already shipped (closed).
One found the yields-conformance comment still claiming "emitting ANY message settles a path"
— the pre-rc.19 allowance — while the code counts only yield/reply, error/require and forward.
**The code is the ruling; the comment outlived it.** Rewritten with the two legal shapes
(`require` first; or `send` THEN `error` in the `else`, since `error` is terminal and a
transmission is not an A23 effect) and pinned by `YieldSettledBySendTest` so the two cannot
drift apart in either direction. Lesson: a comment that argues for a rule is a second copy of
the rule, and a rule change must update both.

The third is riddlg's list of eight language features from its fill measurements (553 holes,
4h37m). Reid approved riddlg's PLAN to file them, which is not approval of the features, so
they went into BACKLOG § 2 as [2.11]–[2.18] with numbers and lowerings — smallest first. Two
flags for the rulings: B4 (arithmetic) conflicts with the 2026-08-23 "WILL NEVER EXIST" ruling,
reaffirmed on the 14th by the derived-fold reading; B1's binding already exists (A57), only
`kind of m` and union-common field access are new.

## 2026-09-14 — `append` / `remove`: rule 3 asked the language a question it could not answer

riddl-models drained the prose-fold rule from 111 to 14 in two days, and the 14 that were left
could not move: appends, removes and arithmetic, which RIDDL had no spelling for. Arithmetic is
a prompt by ruling (2026-08-23), so rule 3 was counting the language's own sanctioned form as a
hole — a contradiction between two rulings, not a modelling defect. Reid ruled both ways at once:
a `set` of a stated FIELD from a `prompt(…)` is *derived* (it names what it changes; only the
operation is prose), AND the language gets `append`/`remove` — `remove` in a by-value AND a
keyed form, because the corpus's `ItemRemoved` folds carry an id while the collection holds
records.

**A new statement kind touches the whole reflective surface, and the gates found each site I
had not.** The plan listed them; the ones the tests caught anyway: the committed
`NotImplemented.bast` fixture (revision 24, refused by the 25 reader — regenerate with
`bastify`); `knownKeys` for the JSON `key`; two `JSON_COVERAGE.md` rows; and three BAST suites
that pinned `FORMAT_REVISION` EXACTLY (`mustBe 24`) under names that already lagged ("should
be 23") — floored to `>=`, the form the other suites use, because a suite proves ITS feature's
bump happened, not the current number. `-Werror` caught the two total statement dispatches
(`validateStatement`, `classifyHandlers`), as CLAUDE.md says it does only where a match is
sealed and unguarded.

**Two fixture lessons, both the language's rules and not the parser's**: a nested constructor
needs its `record` keyword; and an event-sourced entity's events must be declared INSIDE it
(R4), so a fixture that declares them in the context draws `mutation-scope` on every fold.

**Design notes.** One sealed `CollectionStatement` trait over two case classes: every
"is it an effect / executable / a mutation / a state write" match takes one arm, and only the
parser, emitter, BAST, JSON and the typing check tell them apart. `checkSetScope` became
`checkWriteScope(keyword, …)` rather than a second copy. The existing `collectionElementType`
(the `at`-lookup helper, which already follows aliases) defines "collection" — an `Optional` is
not one. `append`, `remove`, `where` were already reserved, so no model could break.

Also this session, from synapify: they no longer key on `entity-no-inlet`/`-outlet`; the codes
stay for the compat-policy reason alone, and the three places that cited synapify say so now.

## 2026-09-12 — `Advisory`: a kind for "you may well be right", and four counts about journals

riddl-generator asked, at Reid's prompting, for rules that COUNT what an entity does with the
journal `event-sourced` asks for, and for a kind to carry the three that question a design
choice rather than report a defect. Reid ruled the kind in: severity 1 with Style, its own
`show-advisories` switch on CLI and config, not a warning. My position had been "use
`RuleId.nonBlocking`, no new kind" because synapify's gate blocks on unknown kinds; Reid:
*"Synapify has lots of catch up to do and it can deal with a new severity as well."* Filed the
consumer drops rather than the objection.

**Adding a kind touches five matches and two option surfaces**, all found by the compiler or by
the memory file that warned about it: `logMessage`, `logMessagesByGroup`, the accumulator gate,
`Logging.count`, `Logging.highlight`; `CommonOptions` (trailing, defaulted — it is positionally
constructed by the HOCON reader), the CLI, the summary line (advisories are not warnings, so
they get their own count). `Accumulator.empty` is a shared mutable singleton — my second test
case found the first case's message in it.

**Rule 3 is per fold, not `forall`, and the corpus decided it.** riddlg specified "every fold is
prose" and counted 6 on reactive-bbq. Under the literal spec the count is ZERO: every one of
those six has a real creation fold (`set state S to record …(…)` from the event) beside its
prose ones — `Shift` is 5 of 6. The Completeness fact is per fold (each prose fold is a hole
riddlg emits), so the rule counts and reports K of N: 12 of 13 reactive-bbq entities, 21
corpus-wide. Rule 1 = 0 of 13 exactly as predicted — the "no external reader" clause is what
keeps it from misfiring on the six single-state entities whose events a projector reads.
Rule 1′ = 18 (CRUD entities with 3–6 states whose events others consume: `Order`, `Cart`,
`Ticket`, `Wallet`, `LifePolicy` …) — rulings for Reid, not edits. Rule 2 = 0.

Smaller: `AST.Set` shadows `scala.Set` in `ValidationPass` (CLAUDE.md warned); a fold that
builds the state from a constructor is *derived*, not snapshot — the snapshot test is
field-to-same-name-field only, deliberately narrow.

## 2026-09-12 — two small ones from riddl-models, both my own recent work

**`URL("https")` prettified to `URL"https"`.** `RiddlFileEmitter`'s `URI` arm was a second
copy of `AST.URI.format` that had drifted — the `WhenStatement.format` family, again: the
tested copy tells you nothing about the other. Dangerous for riddl-models because `sbt r`
prettifies before every commit. One line; `UrlSchemeRoundTripTest`.

**A handler-less error-sink context could not be made clean.** The no-handler arm I added on
the 11th reported it; add a handler and the missing-inlet rule fired instead (error sinks are
not dataflow) plus `handler-only-do-statements`. Reid ruled the handler-less shape EXEMPT — the
sink is a generator affordance and the model says nothing about hard errors beyond "they are
recorded" — mirroring the arity exclusion. The alternative, counting the sink for arity, was
considered and not chosen. Corpus: 5 → 2, both remaining true.

## 2026-09-11 (night) — `on other` is `case _`, and a correction to my own morning

riddl-models' second task of the day asked for a rule when a context's inlet admits a type that
only `on other { error }` handles. I offered Reid two readings and he rejected both: `on other`
is `case _` — it fires for exactly the types no `on <message>` clause handles — and **whatever
its body it RECEIVES**: *"Of course it is received! How else could the `error` statement get
generated?"* Erroring is a refusal of those messages, which is business logic. And the sender
never asks how the far end handles what it sends.

**That corrected [1.25].** I had shipped `receivesAnything` with "an `on other` whose body is
only `error` is a refusal and needs no inlet" — lifted from the deleted `adaptorAccepts`, which
carried the same misreading — and written the sentence into the CM's STUB paragraph. Both
withdrawn; the 5 corpus adaptors it exempted now draw the missing-inlet warning, correctly.
**Lesson: I inherited a predicate's semantics along with its code.** `adaptorAccepts`' "error-only
is refusal" was a typing heuristic for a wire (AR9), and I reused it as a statement about
reception without re-deriving it from the question the new check asks.

The other shape in the task was real and needed no ruling: `checkInletsAreReceived` skipped
every handler-less processor as "already reported by 'should have a handler'", but Context and
Projector have no such rule, so an inlet nothing could ever dequeue drew nothing. Now reported,
for those two kinds only (`lacksNoHandlerRule`), with its own wording. Canaried.

## 2026-09-11 (evening) — the adaptor is the boundary for its pair in BOTH directions

riddl-models hit the next vise within hours of the `2.1.1-45` stage: an asking `to context X`
adaptor, once it declares its ports, is told by `msg-ask-reply-unreachable` to wire X back into
it and by `stream-boundary-inlet` that nothing from X may enter at it. Same shape as the
unrelated-domains one — two rules each refusing the other's remedy — and it held 298 asking
adaptors port-less. Reid's ruling: *the asking adaptor owns both legs*, and connectors are
unidirectional, so the reply gets its own path.

**One predicate.** `isBoundaryAdaptor` lost its direction test; the referent-identity test stays,
so a third-context adaptor or a contained entity still errors. AR2/AR6 needed nothing — they bind
the context's OWN portlets — and a test pins that rather than the reading. Their water-utility
step-2 edit, applied to a scratch copy: 1 error on `2.1.1-45`, 0 on this build.

**Three things the tests found that reading did not:**
- An adaptor MUST declare `on other` (`adaptor-no-on-other`, an Error). So
  `stream-inlet-not-received` can never fire inside an adaptor — and my "no `on other` to
  unmask it" fixture was itself illegal.
- An outbound adaptor may not declare `on result` (`adaptor-outbound-wrong-message`, an
  Error). That is fine: the ask's answer arrives as the ask's VALUE. But it means the reply
  inlet is consumed by nothing a clause names, so `unreceivedMembers` now counts every asked
  query's `replies` type as received; pinned on a CONTEXT asker, where the rule can be seen.
- An adaptor cannot `reply` (statement restriction). My "mirror" case — an inbound adaptor
  answering a query — was an extrapolation the language does not admit; a received query is
  forwarded inward and the CONTEXT replies on its own outlet, which the boundary rule always
  allowed. Dropped, and the CM says so.

The CM's §8.1 "Symmetry" paragraph still said *"every adaptor is a `flow`, derived from its
declared direction"* — [1.25] missed it; fixed with this.

## 2026-09-11 (later) — [1.25] landed: nothing is implied, a missing port is a STUB

riddl-models answered the feasibility measurement within hours (`task/2026-09-11-implied-ports-
the-correspondence-holds-for-80-percent.md`): our grep had looked only on the adaptor's own side,
the covering alternation is usually the FAR entity's `<Entity>Event`, 845 of 1056 port-less
adaptors can name an existing type, and they will declare every port themselves — inlets by
script, ~350 outlets by hand. That killed materialisation (the compiler authors nothing) and
left the abolition. Design negotiated with Reid in one sitting, five points:

1. Ports are declared or absent — for ANY processor. `Adaptor.arityShape`, `ImpliedEnd`,
   `resolveConnectorEnd`'s adaptor arm, AR9's implied typing and its ambiguity Error are gone.
2. A side the handlers NEED and the definition lacks is INCOMPLETE — a **Missing** warning,
   `???`'s kind. Reid: *"missing is missing, that's incomplete"*; not a Deprecation, because an
   omission is not a spelling. Named from the handlers: *"handles X, Y but declares no inlet"*.
3. **A rule abstains on the side it cannot read** — inlet rules wait for the inlet, outlet rules
   for the outlet, both-rules for both. Reid sharpened this from my "everything abstains".
4. A connector endpoint naming an adaptor is `ref-wrong-kind` again. Reid asked *"are you sure
   there are 23 … that isn't syntactically legal and never was"* — re-measured: **26**, the
   session that reported 23 never recorded how, and riddl-models' own campaign was writing new
   ones (`reactive-bbq/corporate/domain.riddl:34`, `from outlet MenuManagement.ToPrintingService`
   — the ADAPTOR). Their reply says *"our connectors name a qualified portlet path throughout"*;
   26 do not, and riddlc had been telling them it was fine.
5. Adaptors are not special: no shape carve-out, `as merge` legal, ascription rule untouched.

**Two scope rulings by AskUserQuestion**: the check is on EVERY processor kind (it absorbed the
entity-only 4h/4i block), and sender-side abstention is symmetric (a port-less entity that tells
draws one Missing warning, not that plus `msg-tell-target-unreachable`). **One departure from
Reid's pick, flagged in the plan and approved**: he chose "retire `entity-no-inlet`/`-outlet`";
I kept them emitted for entities because a published code means the same thing forever (and,
at the time, synapify's `EmitterConformanceTest.scala:160,166` keyed on them — a reason that
ended 2026-09-14 when their harness dropped the pins; the policy reason stands alone). One
rule, two spellings, documented at the enum.

**The Missing/Completeness question, asked by Reid and settled by not merging.** The only
load-bearing difference is RANK: `isIgnorable`/`isActionable` (`Messages.scala:46-47`) split
exactly between Missing (2) and Completeness (4). Merging would be a rename-and-keep-both under
the compat policy — two names for one kind, not one kind. What went in instead is the admission
test, in `Messages.scala`: *Missing = the author OWES something unwritten; Completeness = the
written things do not CONNECT.* The rank oddity (a `???` body below an unused type) is [5.8].

**Corpus A/B — 191 entry points, riddl-models @ `6d9e7ce8`, JVM stage `2.1.1-40`.** BEFORE:
**0 diagnostics** (they closed their inbound campaign at zero the same morning; calibrated on a
28-warning probe). AFTER, 1290 across 186 models, every one attributable:

| rule | count | what it is |
|---|---:|---|
| `stream-processor-no-inlet` | 759 | 734 Adaptor (the migration population), **21 Source**, 3 Projector, 1 external Context |
| `stream-ascribed-shape-mismatch` | 388 | ALL `Adaptor … as flow` deriving **sink**: inbound adaptors that only consume (`do`), written `as flow` when the outlet was implied |
| `stream-processor-no-outlet` | 112 | **102 external Contexts that `yield`**, 6 Adaptor, 4 Repository |
| `ref-wrong-kind` | 26 | the endpoints naming an adaptor (list in the task Results) |
| 5 graph findings | 5 | in the same 4 models as the 26; their connectors no longer resolve |

Three of those rows were put to Reid, and none is a bug in the check. **The 388**: Reid
ruled the migration is to DELETE the `as flow`, never to write `as sink` (*"forcing an
incomplete adaptor into the 'as sink' lie"*); with no ascription the style nudge names `sink`
as the truth about what is written and flips to `flow` when the tell and outlet are authored
— and the nudge now abstains while a needed port is missing, so it never prescribes the lie.
**The 21 Sources** (`streamlet X as source` with `on event …` clauses that `send` — they
RECEIVE with no inlet, which nothing ever checked) and **the 102 external contexts** that
yield with no outlet are MODEL defects, ruled 2026-09-11: fixed in riddl-models, not exempted
here. All four populations are acceptance criteria on their task drop.

**Things that bit.** (a) Missing warnings are DROPPED by the accumulator when
`showMissingWarnings` is off, and `pc.options` is global state other suites mutate: three suites
went red in the full run and green alone until every Missing assertion pinned
`pc.withOptions(CommonOptions.default)`. (b) The corpus census captured only the header line,
so "by kind" was a list of file:line — the kind is on the NEXT line. (c) `transmittedTypes`
named tells/forwards/sends and not yields, so 102 messages said "transmits messages" — caught
by the census, not by a test; pinned now. (d) A bare `outlet Out` in a fixture resolved to the
ADAPTOR's `Out` two processors away — CLAUDE.md's single-segment ambiguity trap, again.

Both new suites canaried: predicates disabled → 14 positives red, 13 negatives/returns green;
endpoint arm restored → the 2 wrong-kind cases red. `ImpliedPortTypeTest` deleted (it pinned
the mechanism); its one surviving behaviour, AR5 resolving a `let`-bound tell, moved to
`PortAbstentionTest`.

## 2026-09-11 — a ruling survived, its mechanism did not

Reid ruled: abolish implied adaptor ports. The plan was materialise-and-deprecate — put the
implied ports into the AST after resolution so `proc.inlets` is the single answer every rule
already reaches for, deprecate the port-less spelling, let prettify write the declarations out.
It would have turned riddl-models' ~2570-declaration migration into a formatting run.

**Then the measurement killed the mechanism.** `Inlet.type_` is a `TypeRef` — a reference to a
NAMED type — so a generated port can only point at a type that already exists. Of 411 port-less
adaptors, 355 have real clauses; only **165** handle exactly one type, **190** handle two to
five, and exactly **1** has a derivable outlet. All 355 contain `do` and `error`; one contains
`tell`. They are unimplemented stubs written in prose. **The information required to generate
the declarations is not in the models** — AR9's derivation was built to CHECK a type, and
generation needs a type to NAME.

So the ruling stands and the implementation is paused, with the numbers sent back to
riddl-models: their claim that this is *"a large mechanical migration … not a research problem"*
is the premise the ruling rests on, and it is false. **Not a corpus-cost objection — cost is
never a gate here — a feasibility one.** [1.25].

**Three of my own errors on the way there, all the same family: I reported before I measured.**
I wrote "the 31 `as source` adaptors stop erroring" (they don't — one that handles messages gets
a materialised inlet and still contradicts). I reported "zero refuse-everything adaptors are
wired" from a probe that found zero adaptor names among 1,379 endpoints *including* adaptors
that certainly are wired — the endpoint syntax is `outlet <Context>.<Adaptor>.<Portlet>`, so the
adaptor is the PENULTIMATE segment and my probe read the last. And I raised an alarm that 47% of
adaptors had no derivable port type, having conflated "refuses everything" (551) with
"port-less" (411); the overlap is 5. **Only the calibration caught the second one** — the habit
this repo already mandates for exactly this shape, and the reason the third got caught before it
reached Reid.

**Also, from reading one corpus body: a handler may declare at most one of each SPECIAL
on-clause.** Reid spotted two `on other` clauses in one handler — two catch-alls with no rule for
which runs — validating clean. Only `on quiescence` had the rule; `on other`, `on init`,
`on term`, `on activate`, `on passivate` were unchecked. `handler-clause-shadowed` could never
have caught it, and the quiescence check's own comment already said why: it collects
`OnMessageLikeClause` only, because a special clause names no message to key on. **The gap was
recorded next to the fix for one kind and left open for five** — the same shape as `error` being
made terminal while `terminate` was not. Quiescence keeps its own id and message: same rule,
different reason (a second idle clock, not a second residual-message policy).

## 2026-09-10 — silence taught a false rule, and the corpus paid for it in a day

riddl-models found `ask` validated for the far end's BEHAVIOUR and not at all for a CHANNEL: in
an adaptor touched by no connector, `tell` drew two Errors and `ask` drew nothing. **The damage
was not the missed mistake, it was the rule the silence taught.** They read "0 errors", concluded
*"wiring is simply irrelevant to it"*, wrote it down, and were about to apply it to 363 sites.
**"It validates" is the evidence modellers use** — a validator silent where the language has a
rule is not neutral, it is actively wrong.

Reid ruled both legs. The reply leg is the one I framed badly: I quoted his own earlier *"setting
up a reply actor … is the generator's concern"* back at him as evidence the reply path might be
the generator's too. His answer draws the line that makes it obvious — **the MECHANISM is the
generator's, the PATH is the model's.** A reply actor, a future, a correlation id are lowering
choices; whether an answer can physically get back is not one. **When a ruling says a mechanism
is free, that is not a statement about whether the thing it carries must exist.**

**The implementation was small because the question was already answered elsewhere.**
`checkAskReachability` is `checkTellReachability` asked twice over the same
`connectorAdjacency` graph, same exemptions, ~40 lines. I deliberately did NOT add the
"admitting portlet" check the task also asked for: `checkInletsAreReceived` and
`checkTellDeliverability` already ask it, and a third would report one fault twice. Recorded as
`[~]` in the task's criteria with an invitation to send a probe, rather than silently dropped.

**Timing decided the value, and it nearly slipped.** When I triaged this the corpus had ZERO
`ask query` sites and I argued the checks should land before the 363 were authored. By the time
I finished — one day — riddl-models had authored **75 across 42 models**, and the census found
**59 errors in 26 models** where a day earlier it would have found none. **Re-measure a corpus
claim at the END of the work, not just at triage**: mine went from "zero, greenfield" to "59
findings" while I was building the thing that measures it.

**They had built their own guard, and it disagrees with ours.** `sbt ac` in riddl-models exists
because riddlc had no check — and yet the question leg failed 40 times against 19 for the reply
leg. If their guard covered the outbound leg, those two facts do not sit together. I put that in
the task drop as a question rather than assuming the 40 are simply unmigrated: **a rule that
disagrees with a careful modeller's own guard deserves a second look from our side too.**

## 2026-09-09 — I asked which way to relax a rule that wanted tightening

riddl-generator reported that `saga-no-timeout` blocks code generation and asked for it not to.
Reid ruled that; the same task asked, without assuming, about `saga-step-no-tell`, which sits in
an identical position. I framed that as "should it also stop blocking?" and offered two options,
both of which relaxed it. Reid's answer went the other way:

> that's illegal … why are you wondering about how it generates code when it wouldn't? … if that
> situation does not raise an error in riddlc, it should. Every saga step must tell something ELSE
> to do something or there is, by definition, no action, which makes the step moot and pointless.

**The framing error is the lesson, not the outcome.** I reasoned from SYMMETRY — same fixture,
same severity, same consumer — and never asked the prior question of whether the rule was
correctly severe in the first place. The generation question I was weighing does not even arise:
riddlg's first gate is a model with nothing above a StyleWarning, so an illegal model never
reaches the generator. **When two rules look like twins, check that BOTH are right before asking
which way to make them agree.**

What actually separates them, and is now written in both: an absent timeout has a defensible
default (one hour, which riddlg records as an invention); an absent ACTION has none, and an
`AI FILL` hole marks code as MISSING rather than substituting a value. That is the bar written
into `RuleId.nonBlocking`.

**The simplest fix for the first half was wrong, and its own test said so.** riddlg proposed
demoting `saga-no-timeout` to a StyleWarning. That would have asserted the message "does not
change the MEANING of the model" — while the rule exists because the absent bound decides when
compensation fires — and, concretely, **every riddl-models `.conf` sets
`show-style-warnings = false`, so the whole corpus would have stopped seeing it**, against the
task's own acceptance criterion. I found that by making the change and watching the test go red:
its helper sets exactly that flag. So the exception went in `RuleId.nonBlocking` with
`Message.isGenerable` consulting it, and the per-kind ladder stayed honest. **"Most simply" in a
task file is the sender's proposal, not the ruling.**

**Seven fixtures moved and none of them justified weakening the rule.** All were sagas used as
scaffolding for tests about something else (initiate/terminate legality, a module round trip, an
invariant value walk, a JSON round trip). Repairing them means giving the step a real `tell`.
Two traps, one general and one specific:

- **`terminate` is TERMINAL, so an appended tell is unreachable** — the tell has to LEAD the
  block. The first repair failed for exactly this and the error named the right cause.
- **A `$stepOne` I wrote inside a `//` comment in an INTERPOLATED Scala fixture interpolated**,
  injecting multi-line statements into the comment and producing a parse error whose message
  ("expected sagaContent") pointed nowhere near it. **Prose inside an s-interpolated fixture
  string is code.**

Corpus cost of the Error: **zero**, all 6 riddl-models sagas already tell — measured with an
instrument calibrated on a known-positive first, since the first corpus model I tried for
calibration was fully clean and therefore calibrated nothing.

## 2026-09-09 — [3.8] had mostly evaporated before anyone worked it

Reid closed it: inside one context a connector may run from an adaptor's outlet to a contained
entity's inlet, because *"the adaptor is part of the context (its boundary) and therefore enjoys
the same privilege as other processors in that context."* No code changed — behaviour already
matched.

**Two thirds of the item had been answered by a change that landed three days AFTER it was
filed.** [3.8] was raised 2026-09-03 asking whether an adaptor's connectors must be
context-to-context; A103 landed 2026-09-06 and made the cross-context half an Error on its own,
leaving only the intra-context case — which ran head-on into the standing 2026-08-18 ruling that
intra-context wiring needs no ceremony. I found that by RUNNING the cross-context shape against
the staged binary (two Errors, one per end) rather than reasoning from the item's text. **A
backlog item filed before a large change is a snapshot; re-measure it against the branch before
working it**, exactly as `check-tasks` says to do for an incoming task file. The same discipline,
one repo inward.

**The item cited a green test as evidence, and that evidence was empty.** It pointed at
`SharedAdaptorTest`'s "allow wrapper adaptations", which carries the exact shape — but its
assertions are `domain.isEmpty must be(false)` and that the adaptor's id is `PaymentAdapter`. It
never asserts the absence of a boundary error, so a rule that started rejecting the shape would
have left it green and the "it PASSES today" note would have gone on reading as protection.
**Citing a passing test is not citing an assertion** — read what it asserts before treating it as
a pin. The privilege now has a real one, with the cross-context shape as its negative control.

**Where the ruling had to land is worth noting**: the CM's A103 paragraph said the adaptor is
"boundary surface, not content" of its context, which invites exactly the wrong inference here.
It now says explicitly that this is a claim about what CROSSES the boundary and nothing more —
being the boundary does not make an adaptor a stranger to its own context.

## 2026-09-08 (later) — [5.7]: two rules disagreeing about the same node

Reid ruled the tail rule follows the loop rule: a handler-less processor is a TAIL whatever its
shape, where it had been a tail only with no outlets. One line of code; the value was in finding
the principle that makes the two rules one rule.

**The reconciliation the backlog item guessed at was wrong, and the right one is simpler.** [5.7]
framed it as *"consistent only if a completeness question may extend benefit of the doubt that an
Error may not"* — a rule about SEVERITY. It is not: **an opaque processor lets NO rule assert what
it does with a message.** The loop rule may not claim the message comes back; the tail rule may not
claim it goes on. Severity never entered it, and the arity the processor happens to bear is
evidence for neither. Once stated that way there is nothing left to reconcile.

**Both of the item's factual predictions were wrong**, and I checked instead of repeating them.
It said `sink-reach.check`'s fixture would move — it does not, because that fixture declares no
Source, so Check 2 never runs on it; its golden is byte-identical. It said corpus population was
unmeasured — it is **zero**, across all 189 entry points. **A backlog item's predictions are the
author's notes at filing time, not findings**; the closing entry should say which survived contact.

**Calibrating the zero mattered and I nearly skipped it.** I had just been burned by an
uncalibrated zero in the same session, so I built a known-positive (a source into a ports-only
flow), ran it through BOTH the plain `validate` path and a corpus-style `.conf`, and confirmed the
rule id appears in each. Only then was "0 across 189 models" evidence rather than a null result
from a grep that could never have matched.

**The staged binary was the "before" instrument.** It predates this change, so counting the rule's
corpus population with `../bin/riddlc` measured the OLD behaviour without stashing or rebuilding
anything — the A/B was free. Worth remembering: after a restage the staged binary stops being
available for that, so take the before-count while it still is.

## 2026-09-08 — two rules were prescribing each other's refusal

riddl-generator reported an adaptor in `Shop` telling a processor in `Corp` — top-level
siblings — with no legal spelling. Reid ruled it a modelling error whose DIAGNOSTIC was the
defect: *"the error shouldn't say 'add a connector', it should say put both domains into a
common parent domain and add a connector between them."* Landed as
`msg-tell-crosses-unrelated-domains`.

**The report described a two-sided vise; it was three-sided, and the third side is what made
it riddlc's bug rather than a bad model.** Declare the far inlet and A6 demanded a connector;
add the connector and `stream-crosses-domains` refused it; **drop the inlet and AR5 refused
that**. Only with the third arm is it true that NO edit works — with two arms it still reads
as "pick the other spelling". I found it by testing the third arm rather than accepting the
report's framing, and it also handed over the mechanism: AR5 forced the far inlet to exist,
which removed A6's `target.inlets.isEmpty` exemption. **When a report says "both arms fail",
ask what the third arm is before believing the shape of the problem.**

**The two rules had been prescribing each other's refusal, and only reading BOTH revealed
it.** `stream-crosses-domains`' suggestion said *"model the communication with an adaptor and
messaging rather than a direct stream connector"* — exactly the shape A6 rejected. Fixing A6
alone would have left the contradiction intact facing the other way, with an author sent
round the same loop by a different sentence. **A contradiction between two rules has two
sites; a fix that touches one is half a fix.**

**The negative control that mattered was the REMEDY, not the absence of the error.** Asserting
that the new message appears proves the rule fires; it says nothing about whether the advice
leads anywhere — and "advice leading nowhere" was the entire complaint. So the test applies
the remedy (both domains under a parent, plus the connector) and asserts **0 errors**, and I
ran the same thing through the binary. Had I only pinned the message, I could have shipped a
better-worded dead end and called it fixed.

**Scoped to a re-diagnosis on purpose.** The new rule fires only where the old one already
did, so error surface is unchanged by construction — no model that passed now fails, and the
corpus is provably unmoved (355 / 190/190, the pre-change baseline) rather than measured-and-
hoped. The residual is stated rather than hidden: a target with no inlet still reports the
inlet first.

**I filed a language question that CLAUDE.md had already answered twice, and Reid retired it
the same day.** His remark — *"a `tell` is only relevant within a context (same process
boundary)... but it could be a `send`"* — read to me as a possible language change, so I filed
it as [5.8] rather than acting on it. Right instinct, wrong diagnosis. His clarification: **a
`tell` is semantically IDENTICAL to a `send`; the remark was about ability to LOWER, not
ability to MODEL.** [5.8] is deleted, its number retired.
Both halves of that were already written down, in this repo, in words: CLAUDE.md's 2026-08-18
entry says *"`tell` is no exception: it is the same operation as `send` unless a generator can
lower it more efficiently while keeping RIDDL's semantics"*, and the 2026-09-07 loop-rule entry
directly above records the same correction — *"semantically identical to `send` at the model
level, only riddlg's lowering may make them direct"*. **I had read that entry the same session.**
The trap already named in this HANDOFF is *check CLAUDE.md before justifying a design decision*;
the sharper form is that it applies to filing a question too. **A remark that seems to open a
language question is first a prompt to look up what the language already says** — an unnecessary
backlog item is not free, it presents settled semantics to the next session as unsettled.

**Vocabulary, on Reid's correction mid-task:** never "channel" for a **Connector**. Use the
RIDDL definition name for structural elements in every user-facing string. Fixed in the new
messages and in the surviving unreachable suggestion, which had said *"so the told message has
a channel"* since it was written.

**A red test found while certifying was NOT mine, and I proved that before saying so.**
`FindTypeVocabularyTest` had been failing on `main` since yesterday's `on quiescence` landed —
the kind was never added to `FindPredicates.knownKinds`, so `find -type on-quiescence` rejected
a correct query. Confirmed by stashing my work and re-running, then fixed in its own commit.
**`git stash` is the cheap way to turn "probably pre-existing" into a fact.**

## 2026-09-07 (night) — the loop rule was too general, not the idiom wrong

BACKLOG [5.6] lived for a few hours. Reid's reading: `stream-graph-cycle` had been stated as "no
per-type ring of connectors", but the thing to prevent is an INFINITE MESSAGE LOOP — an `on X`
clause that transmits X, whose message can travel the network back to an `on X` clause that
transmits it again. The unity of type across outlet, inlet AND on-clause is the test; a ring whose
emitting clause is `on quiescence` or `on command Book` cannot be re-entered by what it sends, so
the schedule-to-yourself connector was never a loop. No exemption needed — a correct rule already
excludes it. Landed as `checkMessageLoops`, replacing `checkStreamCycles`.

**Three rulings I had asked for went the other way, and each is recorded in the code.** I proposed
that a handler-less pass-through processor continues the walk (it does not: it does not validate
and passes nothing through — `isStreamTail`'s benefit of the doubt is a completeness posture, and a
loop is an Error); that `tell`/`forward` are direct edges (they are not: semantically identical to
`send` at the model level, only riddlg's lowering may make them direct); and I had not accounted
for union-typed portlets at all, which Reid added — Y-typed ports carry X, an `on Y` clause
handles X, an `on Z` clause emitting X loops nothing.

**Two red runs were the fixtures, not the check, and both are traps worth naming.** A bare
`outlet o` is AMBIGUOUS the moment two processors declare an `o`: single-segment paths search the
whole symbol table, the resolver records nothing, and the walk simply has no edge — the check
"passed" every positive case by finding nothing. The old connector-only rule never noticed because
it read connector paths, which are qualified. Found by instrumenting the resolver's `send` arm,
not by reading: three rounds of reasoning about refMap keys were all wrong. And an on-clause names a
message KIND — `on type Y` does not parse; an alternation of events is handled as `on event Y`.

**Canary and cost.** Disabling the check reddens exactly the seven positive cases. Corpus: the
old rule found nothing at 190/190 and the new one is strictly narrower, so zero movement is
expected — measured after restage, below.

## 2026-09-07 (evening) — temporal semantics: `on quiescence` and `send … at`

riddl-models measured that RIDDL could name a deadline but not act on one: 13 reminder
commands wired to nothing, 5 carrying a countdown field only a timer-holding sender could
compute, 18 of 18 time-caused events raised by a command nothing could send. Reid ruled both
requested features in (`68118db0f` the clause, `e0bf248b3` the scheduled send; CM §18.1, §4.5,
§20.7). Arithmetic stays rejected. The rulings are in CLAUDE.md; what the build taught:

**The plan's "deliberately unchanged" list contained a claim that was false, and only the test
caught it.** I wrote that a scheduled `send` of the yielded event "still discharges `yields`".
It does not — nothing a `send` does has settled a declared response since rc.19, and CLAUDE.md
says so in bold. The `SendAtTest` case asserting discharge went red for the right reason, and the
fix was to the TEST and to the comment I had already put in `ValidationPass` restating the wrong
rule. **An "unchanged" list is a list of claims about the current language; check each against
the rule, not against memory of it.** A wrong sentence in a code comment beside a correct check
would have taught the next reader the retired rule.

**The header value resolves under the CLAUSE.** `on quiescence Grace` with a non-Duration
constant was not rejected because `valueTypeExpr(vr, parents, …)` looked the ValueRef up under
the handler, while ResolutionPass had recorded it under the clause it was processing. Same fix
as the correlation's timeout block (`c +: parentsAsSeq`), same discovery route — a negative test
that stayed green.

**Search for the existing helper before writing the sibling.** `isDurationTypeExpr` shipped in
the morning following aliases with no cycle guard; `underlyingTypeExpr` sat 7,500 lines below
with exactly the `eq` visited list CLAUDE.md prescribes. Both alias walks now share
`aliasFreeTypeExpr` (aliases only, never cardinality — `TimeStamp?` is not an instant).

**Three fixture facts that cost a run each:** `let when = …` does not parse, because `when` is a
keyword; `send` does not parse in a function body, so a test that hides an `initiate` inside the
instant to prove the value walks see it has to live in a correlation fold instead; and
`ZonedDateTime` is spelled `ZonedDateTime(UTC)` — a quoted zone and a bare `ZonedDateTime` both
fail to parse.

**The committed `NotImplemented.bast` must be regenerated FROM ITS OWN DIRECTORY.** Run from the
repo root, `bastify` produced 115 bytes with 48 differences (the origin path is interned); from
`language/input/import/`, 93 bytes with exactly one byte changed — the revision. The stage
launcher (`target/out/jvm/scala-3.9.0/riddlc/universal/stage/bin/riddlc`) is the tool; `set
riddlc/Compile/run/baseDirectory` fails with "URI is not absolute".

**The restaged binary found what the suites could not: the ruled idiom trips a ruled Error.**
"Schedule to yourself" needs a connector from your outlet to your own inlet; `stream-graph-cycle`
reports a self-loop as a cycle of one. Neither rule is wrong on its own, no test covered the
pair, and the corpus has no population to show it — it surfaced only because I validated the
fixture I had just written with the binary I had just staged. Filed as BACKLOG [5.6] for Reid;
the fixture schedules to a downstream sink meanwhile. Third instance of the HANDOFF trap above
in one week: **a new rule's tests measure the rule, never its interaction with rules already
present.**

**Corpus movement: zero, as an additive feature should have.** 190/190 round trip, 191/191
JSON identity, TatSu 119/142 (+1 for `send-at.riddl`). That is the expected shape — a construct
no model uses cannot move the corpus — and it is evidence about the corpus, not about the rules.

## 2026-09-07 (later) — the direction advisory rewarded the unmigrated shape

riddl-models: `adaptor-direction-advisory` fires on every A103 outbound adaptor — own event
handled, far command produced through a `let` and a `send` — and stays quiet on the unmigrated
`on command Far.X { do "..." }` placeholders. Four findings, heading for ~674. Verified on the
current binary against the corpus (6 findings in 6 models, all the migrated shape) and against a
one-file reproduction. The advisory read only the `on`-clauses' handled types; it now counts a
reference to the target context anywhere in the adaptor — handled types, transmitted operands via
`clauseOperandType`, `let` ascriptions, declared portlet types.

**The reproduction did not reproduce, and that was the second bug.** My first probe used a
qualified referent, `to context D.NotificationService`, and the advisory stayed silent; the same
model with a bare `to context NotificationService` warned. The advisory resolved the referent with
`resolvePath(referent, adaptor's parents)`, but `ResolutionPass` records an adaptor's `referent`
under the ADAPTOR — the trap `hasAdaptorFor` already documents — so a qualified referent never
resolved and the advisory (and the direction-kind Errors sharing its block) silently skipped.
**When a check does not fire on a case you built to trip it, the first suspect is that the check
did not run.**

**A test that is green because the check never ran is vacuous, and I wrote three of them.** The
qualified-referent "should not fire" cases passed before the fix for exactly that reason. The
bare-referent variant is the one that was red, and it stays in the suite so the positives mean
something.

**Fixing the lookup woke a dormant rule.** `adaptor-inbound-wrong-message` (an inbound adaptor
handles the far context's events and results, not its commands) had been skipped for every
qualified referent too. It ran on one A103 fixture of mine whose inbound adaptor handled the far
context's COMMAND, and on nothing in the corpus (190/190). The fixture was wrong, not the rule; it
now handles the far context's event. Same lesson as AR5: resolving something you previously
missed exposes rules that were only ever half-running.

## 2026-09-07 — AR9: an implied port has a type, and AR5 was fighting AR6

riddl-generator, lowering A103, found that a connector between two implied adaptor ports was
never type-checked: `validateConnector` compared two DECLARED portlet types and I had
deliberately skipped the implied case in the permissive half. Landed as `fab94f996`.

**Verifying the task exposed a contradiction in what I shipped the day before.** I probed the
exact shape AR6 demands — outbound adaptor telling `to context Ful` over a connector into Ful's
inbound adaptor — with the tell written as a constructor, and AR5 rejected it: "no inlet on
Context 'Ful' admits Command 'Receive'". AR5 looked only at the far context's OWN inlets; AR6
had just made the far ADAPTOR the required landing point. Two rules, one legal shape, no
spelling satisfying both. It was invisible in the corpus for one reason: every adaptor tell
there is `let ship: type T = prompt(...)` then `tell ship to context C`, and AR5 never resolved
a `let`. The operand resolution AR9 needed would have reddened every correct pair at once.
**Resolving an operand you previously ignored can expose a rule you already shipped.**

**`on other { error "..." }` is a refusal, not acceptance.** First implementation used
`receivesMessageType` for "does the far adaptor accept this type", and two AR9 tests stayed
green with the implementation absent — because every fixture's adaptor ends with `on other {
error "unexpected" }`, which that helper counts as handling everything. Right for a delivery
question ("does something receive it"), wrong for a type question. `adaptorAccepts` is the
stricter sibling: a specific clause admitting the type, or an `on other` that does something
other than `error`. The corpus writes the refusal idiom in every adaptor; without the
distinction AR9 would have proven nothing corpus-wide.

**The SOURCE decides what a wire carries.** riddlg had worked this out to reach 0 `NOT
DELIVERED`: preferring the receiver's handled type typed an outlet as `OrderSubmitted` for an
adaptor that demonstrably sends `ReceiveTicket`. Adopted as written, including "several
distinct told types is an ambiguity, never the first taken" — `adaptor-implied-outlet-
ambiguous`, reported once by `validateAdaptor`.

**The task's own corpus prediction was already stale.** It named three or four mirrored adaptor
pairs in reactive-bbq; riddl-models' A103 migration had since deleted the outbound halves and
wired context-owned outlets straight into the inbound adaptors, which carry what those adaptors
handle. What remains is ONE true positive: `MenuReleaseEvent Distribution`
(`reactive-bbq.riddl:53`) carries the three MenuRelease events from a declared alternation
outlet into `FrontOfHouse.FromMenuManagementItems`, which handles the MenuItem events. Two
adaptor families, one wire crossed. Corpus 189/190; filed for riddl-models.

Numbers: `passes` 1747 (+12, 7 red before), Native 1735, JS 317; `language` 757; `riddlLib`
157; corpus 189/190.

## 2026-09-06 — A103: the adaptor IS the boundary, both halves in one day

riddl-generator filed two task files: the PERMISSIVE half (AR1/AR3/AR4/AR5, permissions only)
and the ADAMANT half (AR2/AR6/AR8 and the ascription Error), sequenced so the corpus could
migrate between them. Reid ruled: do both now; riddl-models and riddl-generator catch up from
the restaged binary. Landed as `a819670d7` then `1a434ced5`. Durable statement in `CLAUDE.md`
§ Validation Specifics; CM §§7.2, 7.7, 8.1 were patched by riddl-generator's session first.

**One abstraction, seven sites.** Seven checks each called `resolvePath[Outlet]`/`[Inlet]` on a
connector end. Making an adaptor a legal endpoint through all seven independently would have
been the "one derivation written seven times" defect this notebook keeps recording. So
`ConnectorEnd` (`DeclaredEnd` | `ImpliedEnd`) with `connectorFrom`/`connectorTo`, and every site
asks it. The one place I had to think per-site was what an implied port MEANS to each check:
no type (skip agreement; carry nothing on the cycle graph), one port (cardinality one), not
declared (never "unconnected"). Writing those four answers down was the design; the code
followed.

**The unattached-port check had a latent pairing bug the new shape exposed.** It collected
(outlet, inlet) PAIRS, so a connector whose one end failed to resolve dropped its OTHER end from
the in-use set and reported a perfectly connected port as unconnected. Harmless while both ends
always resolved or neither did; with implied ends, a false warning on exactly the shape being
introduced. Each side is collected independently now.

**The CM example did not parse.** riddl-generator's patch spelled the endpoint `to adaptor
ToBillingSystem`, but the same task recorded Reid's choice of NO grammar change, so the
accepted spelling is `to inlet Billing.ToBillingSystem` with the path resolving to the adaptor.
Corrected the CM rather than adding syntax the ruling declined. A spec author writing the
example they WISH parsed is a shape to watch for.

**A permissive half that stays green needs the count of what it will later break.** All 31
`as source` adaptors in the corpus declare exactly one outlet; with implied ports they derive
`flow`, so the EXISTING ascription check would have reddened all 31 on the permissive commit.
The count came from `grep -A6` on the declarations, before any code. The fix was a
declared-only reading accepted for adaptors only, removed again by the adamant commit two hours
later — short-lived scaffolding that let the two commits be bisected separately.

**AR8 found eleven of our own fixtures doing the thing.** Entities and repositories publishing
on their context's outlet, or on a sibling `source`'s, because that was the shortest way to
get a `send` into a test. Same edit riddl-models will make ~200 times: give the sender its own
outlet. And a bare outlet name that collides with another processor's outlet of the same name
resolves ambiguously — `CompletenessTest`'s `out` versus the source's `out` cost one extra
round; name the new port distinctly.

**Corpus at `bb17dd6ec` after both halves: 9 of 190 red, all on these rules.** 206
`stmt-outlet-not-owned`, 32 `as source`, 14 + 11 bypasses, 1 far end without an admitting
inlet. Not a rule to soften; filed in both task files' Results.

## 2026-09-04 (later) — a chain ends where its message is consumed; and no cycles

riddl-models' task: A6 turned every terminal sink in the corpus into a flow (a log that records
to its repository must own the outlet it writes on), so `stream-source-reaches-no-sink` fired 42
times on definitions nobody touched, and no wiring could clear it. Reid ruled; landed the same
day. Durable statement in `CLAUDE.md` § Validation Specifics and CM §8.1; this is what it taught.

**The rule was the same defect as 2026-08-14, at the other end of the same walk.** That day
`75a791682` stopped asking for a Source SHAPE at a chain's head because reactive-bbq entered its
graph through an application context fed by users. The tail side kept asking for a Sink SHAPE
for three more weeks, and it took A6 to make the asymmetry bite. When a rule is fixed at one end
of a symmetric structure, look at the other end the same day.

**"Same type" was the design decision, and Reid made it, not me.** I proposed "any send/tell/
forward disqualifies" as the strict, safer reading. Reid chose: a processor that receives an
event and sends a `Persist` COMMAND has consumed the event. The consequence is that a transform
(E in, F out) ends E's chain and starts F's, and F's fate is then guarded by the unconnected-
outlet check alone. Weaker than the strict reading, deliberately, and recorded so nobody
"tightens" it back.

**The sender's diagnosis of MY code was wrong, and verifying it first saved the wrong fix.** The
task file's second cause — "the walk stops dead at a context inlet" — read plausibly and would
have led to teaching the BFS to traverse contexts. The graph is per processor; it already does.
A ten-line probe settled it before any design. Same lesson as A6's "not implemented" report on
2026-09-02: a sender describes what they observed, in the mechanism they imagine.

**The cycle check had to be per TYPE or it condemned every request/response pair.** The first
sketch was a processor-level DFS. FrontOfHouse sends Kitchen a command; Kitchen sends FrontOfHouse
an event: a loop of processors, no loop of messages. Grouping edges by what the outlet carries
(alternation members expanded) makes the rule say what Reid meant — a message must not be able
to return to a processor it passed through — and it fires on **zero** corpus models.

**Four of our own fixtures were self-loops**, an outlet wired to its own inlet as a lazy way to
get a connector into a test: `dokn.riddl` and three in `StreamValidatorTest`. The suite surfaced
three; a sweep found the fourth. **BSD `grep -E` silently ignores backreferences** — my first
sweep "found nothing" for exactly that reason and I nearly reported it clean. Use perl.

**A `???` body needs no exemption from the tail rule**, which I had planned to add: `???`
replaces the whole body, so no inlet is declared and no connector can reach it.

**And `cd` in a Bash call persists into the next one.** A TatSu run left the shell in the Python
directory; the next `sbt -batch` booted a brand-new sbt project THERE (`project/build.properties`,
`target/`, its own server) and reported four modules "exit 1" that never ran. Absolute paths.

Numbers: corpus round trip 157 -> 190 of 190; `passes` 1703 (+9, canaried), `language` 757,
`riddlLib` 157, TatSu 118/141.

## 2026-09-04 — a full clean-cache regression, and a guard that had scanned nothing since sbt 2

Reid asked for the complete suite from a clean state overnight. Procedure and numbers are in
HANDOFF § Certainty. Two things worth keeping.

**`ESMSafetyTest` had been CANCELED on every run since the sbt 2 upgrade, locally and in CI.**
It globbed `riddlLib/js/target/scala-*/riddl-lib-opt/main.js`, the sbt 1 per-module layout;
sbt 2 writes `target/out/sjs1/scala-<ver>/riddl-lib/riddl-lib-opt/main.js`. The suite's
`assume(bundle.isDefined)` turned "bundle not found" into a cancel rather than a failure —
correct when the bundle has genuinely not been built, and indistinguishable from "looking in
the wrong place". So the one test that keeps `import 'x'` patterns out of the shipped npm
bundle (the ESM-shim rewrite hazard in CLAUDE.md § JS) had not read a bundle in weeks, while
`Tests: succeeded 156, failed 0, canceled 1` read as green. **A `canceled 1` in a summary
line is a question, not a footnote** — same family as `Suites: completed N` being short.
Fixed to glob the sbt 2 tree, taking the NEWEST `main.js` because stale `scala-3.9.0-RC4`
and `-RC6` directories still sit beside `scala-3.9.0` and a directory-listing order would
have picked one of them silently. Re-run: it scanned the 11.7 MB bundle and passed.
**And wired into CI**: the JVM row never builds a bundle, so even the fixed test would
cancel there; the JS row already runs `riddlLibJS/fullLinkJS` for release artifacts, and now
runs the scan right after it, against the exact bundle that ships.

**The 33-model corpus red is precisely the filed set.** Classified every diagnostic across
the 33 failures rather than trusting the count: 511 unreachable + 27 adaptor-target, zero
other messages, identical failure sets on JVM and Native. That is the whole of the red;
nothing in riddl needs fixing for it, and the migration is riddl-models' (their task file
is still open). Not softened, per the standing rule.

Also seen and filed rather than fixed: `scripts/pack-npm-modules.sh` has the same stale
path and cannot have worked since the upgrade — BACKLOG [5.5]. The scripted test's
`[error] … 'Missing' was not found` lines are its OWN broken-model fixture asserted with
`->`; the test passed.

## 2026-09-03 (later) — I inverted a rule CLAUDE.md states in terms

riddlg reported that A6 accepted a delivery from a sender with NO OUTLET AT ALL, over a
connector starting at the sender's CONTEXT. They were right, and the cause was mine:
`9d3c69aba` counted ancestor contexts as reachability origins, and I defended it in the
commit message with *"the context is the port at the boundary"*.

**`CLAUDE.md:1397` says the opposite, in terms**: *"An entity cannot publish on its
context's outlet … the FIRST step is the entity's own outlet and no context-level port
substitutes for it."* Same paragraph I had read while writing the A6 work — I took the
"intra-context needs no ceremony" half and inverted the half above it.

**The lesson is not "read CLAUDE.md".** It is that I wrote a JUSTIFICATION for the origins
decision, which is exactly the moment to check whether the thing being justified is already
ruled on. A design note that reads persuasively is the strongest signal that it is
load-bearing and therefore worth verifying — I was confident enough to explain it, and the
explanation was a paraphrase of a rule that says the reverse.

**Two days, three rules, and each broke the one before.** A6 became an Error (2026-09-02),
which created a contradiction with `stream-crosses-domains` (fixed 2026-09-03), and A6's own
origins decision was wrong from the start (fixed the same day). Every one of them shipped
green with canaries and corpus measurement. **What none of that measures is interaction
with rules already present**, and this is now the second instance in two days.

**A test caught a design error in the adaptor rule that no amount of reading would have.**
My first version forbade an adaptor sending to its OWN outlet — which is how an adaptor
emits at all. `SharedAdaptorTest`'s wrapper fixture went red and was right to: the rule
forbade the very shape it exists to require. An in-repo fixture failing is evidence about
the rule, not just about the fixture.

**Corpus: 33 of 190 models, 538 findings, and the shape matters more than the number.** 412
of the 511 reachability findings have a PROJECTOR as sender — one repeated pattern, not 412
independent defects, and the migration task says so. Reporting "511 errors" without that
breakdown would have made a day's mechanical work look like a crisis.

**riddl-models pre-empted us**: they migrated all 35 reactive-bbq adaptor tells to
`to context` at `b4b07053` before the rule landed, which made the report's own "29 of 35"
stale by the time I acted on it. Checked rather than repeated — the check-tasks discipline
earning itself twice in one day.

## 2026-09-03 — the contradiction my own rule created

A6 becoming an Error left reactive-bbq's `Corporate -> Restaurant` tell with **no legal
spelling**: omit the connector and A6 errors, add it and `stream-crosses-domains` errors.
riddl-models found it, fixed 12 of the 13 sites, and filed the thirteenth back.

**This is the trap CLAUDE.md names — "two checks forming a demand no legal spelling
satisfies" — and I shipped one the day before without noticing.** Worth sitting with: the
A6 work was careful about its own blast radius (corpus census, canaries, an exemption
adopted on evidence) and none of that care asks *what other rule does this now collide
with*. A correctness rule can be right in isolation and still make a legal model
unwritable, and nothing in the test suite or the corpus sweep detects that — the corpus
showed 13 errors, not 13 errors of which one is unfixable.

**Reproduce both halves before believing a reported contradiction.** I rebuilt the
sibling-domain probe from scratch rather than reuse theirs, and confirmed prettify emits
zero files on a validation error. Their report was accurate in every particular, which is
worth knowing precisely because I checked rather than assumed.

**Ruled for siblings, implemented as common ancestor.** The rationale is relatedness, not
depth: nothing separates `Corporate.Finance -> Restaurant.FrontOfHouse` from `Corporate ->
Restaurant`. `domainOf` returned the NEAREST enclosing domain, which cannot express that
distinction at all; `domainChain` walks the ancestry and intersects **by identity**, since
`Definition.equals` is structural and `contains` would fake a shared ancestor between two
distinct same-named domains.

**The message had to move with the rule.** It said "crosses a domain boundary", which is
now false — crossing is what is permitted. A diagnostic whose text outlives its rule is
worse than one that never existed, because it teaches the wrong model.

**A test that pinned the old behaviour was INVERTED, not deleted.** `StreamValidatorTest`'s
cross-domain case used siblings under a common parent — exactly the permitted shape. Kept
pointing the other way, as the `reply` un-deprecation was, so the record shows the rule
once ran differently. Rejection coverage moved to a suite that can express top-level
domains, which `parseAndValidateDomain` cannot — a constraint that is itself why the old
fixture used siblings.

**Verified the fix by BUILDING the fix on a copy**, not by reasoning that it would work:
4006 definitions / 1 error became 4009 / 0 errors, 0 warnings. That also caught something I
had warned about and got wrong in the reassuring direction — I said the new connector would
draw a persistence nudge; it does not, because I wrote it `persistent`. The recipe handed
back to riddl-models says so explicitly, since they would otherwise hit it.

## 2026-09-02 — a check that answered a weaker question, and an exemption adopted on evidence

Two riddlg tasks. The CM one was documentation; the A6 one is the interesting record.

### The check was not missing, and the reported hypothesis was wrong

riddlg reported six unreachable `tell`s validating clean, and guessed the warning was
unimplemented or blind to the `to context` form. Both plausible, both wrong:
`msg-tell-target-unreachable` existed, ran, was in the binary they used, and fired
correctly on that exact form in isolation — I calibrated on a positive case before
trusting the zero, which is what stopped me chasing their hypothesis.

**It asked whether ANY connector reached the target.** Every target that anything feeds
satisfies that. **Reachability is a question about a PAIR and `collectedTells` stored one
half of it** — so the check could not have answered it, whatever its predicate said. Their
own connector analysis contained the answer (*"none joins any of the six pairs"*); it just
drew the wrong conclusion about the cause. **When a report names a cause, check the cause
separately from the symptom** — the symptom reproduced exactly and the cause was elsewhere.

### The exemption is the durable methodological point

Making it an Error cost **37 in-repo fixture failures**, and my first instinct was to warn
Reid that the blast radius exceeded the six reported sites. Then the corpus census came
back: **1 model of 190**. My framing had been wrong, and I said so and continued rather
than leaving a bad number standing.

Wiring the two shared fixture files cleared 9. That still left 22 minimal fixtures needing
bespoke channels — at which point exempting *a target that declares no inlet* became worth
testing, on the precedent `checkInletsAreReceived` already set (its no-handlers exclusion,
where "fixture churn went from 7 to zero" was recorded as EVIDENCE the existing diagnostics
covered those cases).

**The adoption criterion was the corpus, not the churn**, and this is the part to keep: the
exemption kept **all 13** reactive-bbq sites while taking fixtures from 22 to 3. Had the
corpus gone quiet it would have been wrong at any fixture cost, and that sentence is now in
the code so the next reader can check the reasoning rather than the outcome.

### A pinning test that would have proved nothing

The test pinning that exemption FAILED first, usefully. Its first draft used a `???` body —
which the standing `???` ruling exempts from the *companion* check too, so both were silent
and "silent" demonstrated nothing. A real body makes the companion diagnostic reachable.
**An exemption test must show the other check firing, or it is indistinguishable from the
rule not running at all.** The code comment now states the limit instead of overclaiming
"already diagnosed".

### Smaller things worth keeping

- I wrote an intra-context exemption and removed it: it contradicted the 2026-08-18 ruling
  that a `tell`'s connector should exist. Checking a ruling before shipping a plausible
  simplification is cheaper than the alternative.
- Three attempts at literal-block replacement failed on non-unique anchors before I switched
  to a positional patcher. **Repeated failure of the same technique is the signal to change
  tools, not to retry more carefully.**
- Four node counters moved by exactly +3 and a token count by exactly +34, attributed
  (3 comments + 5 + 5 + 21) rather than bumped to whatever the run printed. Two independent
  traversals agreeing on a delta is evidence about the tree; a count edited to match output
  records nothing.

## 2026-09-01 — a workaround that expired when someone else acted

riddl-models dropped a task saying their `release/2` had merged and been deleted, so we
could remove `scala.yml`'s `RIDDL_MODELS_BRANCH: release/2`. Priority "Low — CI is green
either way."

**By the time we read it, CI was not green either way — it was broken.** Deleting the
branch is what broke it: `git clone --branch release/2` now fails outright, and the step
has no `continue-on-error`. The last green run predated their deletion by hours.

**The durable shape: a workaround whose expiry condition is ANOTHER REPO'S ACTION turns
into a failure at the moment they act, and we are not the ones who trigger it.** That is
precisely the case that has to be tracked on our side — and it was not. The 2026-08-27
task file we sent *told them* it was "filed in riddl's backlog as scheduled work". It
never was. It lived in two workflow comments saying *"REMOVE this line when riddl-models
merges to `main`"* — a note to whoever happens to open that file. **A promise made to
another repo is not tracking.** Filed and closed as [3.7] so the lesson has a home.

**There were three pins, not the one the task named.** The env var (`:34`), its use in the
clone (`:107`), and an INDEPENDENT `ref: release/2` in the `ebnf-grammar-validation` job's
`actions/checkout` (`:330`) — a different mechanism, added later, for the same reason.
Doing what the task literally asked would have left CI red and looked like the fix had
failed. `grep -rn "release/2" .github/` is what settles it, not the name in the request.

Verified rather than asserted: a fresh default-branch clone plus the EBNF validator gives
**191/191**, which is exactly what that job runs. Corpus floors (189/190) hold at 191.

**Their numbers needed two corrections**, both small: they predicted 240
`stream-processor-keyword` deprecations (it is **242**, matching what we measured before
shipping [5.1] and the 242 `streamlet` declarations now in their corpus), and named `main`
as `022705ea` (now `866b59b9`, two doc-only commits later).

**Genuinely still open, and ours:** no published tag carries `streamlet` — `2.0.0` predates
[5.1] by 9 commits — so anyone validating that corpus with a *released* riddlc sees 242
deprecations. Our own CI is unaffected (it builds riddlc from the branch under test). They
asked for a nudge when such a tag exists; that is a release decision, not backlog work.

## 2026-08-31 (later) — [5.1]: `processor` becomes `streamlet`

The first item filed under the never-delete rule, and a good demonstration of it: two
spellings, one parser, one AST node, and the old one keeps working indefinitely.

**What made it more than a keyword swap:**

- **The alternation had to be FACTORED.** `Keywords.keyword` ends in a cut, so
  `Keywords.streamlet | Keywords.processor` as two separate parser branches would let
  whichever matched first win outright and make the other unreachable — the hazard
  `bastImport` and `ulidAttachment` already document. One `.!` capture across both, then
  branch on the captured text.
- **The shape-keyword deprecation had to move too.** It said *use `processor X as flow`*
  — pointing an author from one deprecated keyword at another. Nine `.check` goldens
  carried that string.
- **The dual dispatch bit again, and was caught by design this time.**
  `AST.Streamlet.format` and `RiddlFileEmitter.openDef` are the same decision written
  twice; the round-trip suite canaries BOTH, and reverting either reddens it. That is the
  same pattern that, twenty-four hours earlier, had a golden test pinning
  `EntityReferenceTypeExpression.format`'s WRONG copy.
- **`RuleIdTest` rejected my first code, correctly.** `processor-keyword` has no known
  subject; `processor` is not in the closed vocabulary. `stream` already was, so
  `stream-processor-keyword` needed no new subject. The guard did exactly what it exists
  for: a rule that fits no subject needs a subject added, never an exemption. The old
  spelling was never published, so it left the append-only ledger rather than being
  retired.

**A corpus count inflated by prose — the second time in two days.** A loose grep scores
455 uses in riddl-models, but only 242 are declarations — the rest sit inside string
literals, 195 of them the one shape `error "Unexpected message for processor X"`. Real declarations: **242 in riddl-models, 28 in riddl-examples, 14 here.**
Yesterday the same mistake ran the other way, reporting 13 uses of `reference to` that
were all prose. **Grep the declaration SHAPE, never the bare word** — a keyword that is
also an ordinary English word will always be quoted somewhere in a corpus.

Migration task files dropped in both corpora. Nothing breaks: it is a deprecation, and
the rule carries a constant fix, so `validate --fix --fix-rule stream-processor-keyword`
does the whole thing.

## 2026-08-31 — five post-2.0.0 tasks, and a rule that now binds all of them

`/ossuminc-skills:check-tasks` triaged five requests from riddlg and synapify. Four were
small; the fifth reshaped how entity instances are referenced. Before any of them, Reid
set the constraint they all had to satisfy: **from 3.0 onward a deprecated name is never
deleted** — rename freely, deprecate freely, but the old spelling keeps working forever.
*(SUPERSEDED 2026-11-17: Reid ruled a deprecation lasts only until the next major, for
spellings and API alike. Kept here as history.)* That became `CLAUDE.md` § Backward Compatibility rule 3, and `[5.1]` (deprecate
`processor` in favour of `streamlet`) is the first item filed under it.

**Every one of the five was BIGGER than the report said it was.** That is the reusable
observation: a reporter names the instance that bit them, and the instance is a sample.

- `find -shape` rejected nothing — but neither did `-intention`, `-cardinality` or
  `-option`. Four selectors, one missing validation helper. The intention spelling was
  also wrong in a second place, so `normalizeIntention` had to be applied to the
  validator AND the predicate, not one of them.
- Four keywords were reported missing from the tokenizer tables. **Seventeen were.** The
  wanted fix — `StringIn(Keyword.allKeywords*)` — does not compile, because `StringIn` is
  a fastparse macro requiring literal constants. A behavioural drift guard
  (`KeywordTableDriftTest`) is the available substitute for a derived table.
- `noANSIMessages` was reported ignored. It was **honoured, in the wrong scope window**:
  the option was set outside the block that rendered. A parameter that "does not work"
  and a parameter read at the wrong moment look identical from outside.
- The invariant applier looked itself up under the wrong refMap key. `Pass` pushes the
  ON-CLAUSE as parent of its statements, so a handler-keyed lookup missed. Fixed with an
  ordered fallback rather than by guessing which parent is canonical.

### The fifth: one concept, five spellings, two AST nodes that disagreed

`Id(X)`, `Id(entity X)`, `reference X`, `reference to X`, `reference to entity X` all mean
*a pointer to an instance of entity X*, and they produced TWO nodes that had made
OPPOSITE decisions about the same question — `UniqueId` kept the disambiguating keyword,
`EntityReferenceTypeExpression` discarded it.

The cost was not aesthetic. Every addressing question riddlc asks is keyed on `UniqueId`,
so a field typed `reference to entity E` was **not usable as a `tell` address** despite
denoting exactly that. Canarying the fix reproduced riddlg's complaint verbatim on a field
literally typed that way.

Parsing `reference` INTO `UniqueId` fixes all six sites at once, where a common supertype
would have meant widening six matches and hoping none was missed. **`Id` is not
deprecated and neither is `UniqueId`** — Reid had to correct me on that wording: `Id` is
the permanent canonical SYNTAX, `UniqueId` the permanent AST node, and only the
`reference` spelling is deprecated. **Deprecating a syntax and deprecating an AST node are
different acts** and it is worth keeping the sentence unambiguous about which one is meant.

**Two collateral defects, both of a shape this repo keeps meeting:**

1. `DiagramsPass.getTypeReferences` had an arm for `EntityReferenceTypeExpression` and
   **none for `UniqueId`**. Switching the node would have dropped those usage edges with
   no error — a thinner graph and nothing to notice. It also turns edges ON for ~315
   pre-existing bare `Id(X)` fields that had never produced one; ruled a deliberate
   widening.
2. `EntityReferenceTypeExpression.format` returned `entity X`, which does not re-parse as
   a reference type — **and a golden test pinned it.** The emitter keeps its own correct
   copy and prettify routes through that, so the wrong one was never exercised. Third
   instance here of a dispatch written twice where only the correct copy runs. A golden
   test proves a string is STABLE, never that it is RIGHT.

**I also had to correct my own count.** I reported 13 corpus uses of `reference to`; there
are **zero** — all 13 grep hits are prose (`briefly "Opaque reference to a Document"`).
Grepping a syntax keyword that is also an ordinary English word needs the shape around it,
not the word.

**A withdrawn request worth recording.** Reid asked for the keyword to be a non-optional
enum rather than a string. Two tensions surfaced: it reverses a documented decision (the
keyword is stored AS WRITTEN so prettify is byte-exact), and under the day-old
never-delete rule a signature change is exactly what is now forbidden. Withdrawn on those
grounds. **Flagging the tension was the whole value — the request was reasonable and the
reasons it fails were not visible from where it was made.**

## 2026-08-27 (later) — four backlog items, and two that were already done

**The most useful thing this round produced was a correction to the backlog, not code.**
Asked what `[2.8]` was about and why "the UI model" blocked it, I checked instead of
explaining — and `[2.7]` and `[2.8]` were both **already built**. `PutStatement` exists
(A45), `GetValue` takes `InputRef | StateRef`, `Call` exists, `Statement.canFail` exists
with its own suite, and the A12 single-failure-point check is live in `ValidationPass` and
is MORE complete than the filed design (it counts embedded `Call`/`GetValue` in value
expressions, recurses through nested bodies, and skips the count when a step contains an
`ask`).

**I filed both the day before, graduating them VERBATIM out of NOTEBOOK's "Deferred —
blocked on prerequisites (do NOT start yet)" section during the prune.** That is this
repo's own documented failure — *a plan cannot notice the work happening* — and the cheap
test it prescribes would have caught it: take the entry's most specific factual claim and
check THAT first. "Revive the `put`/`get` keywords" was falsifiable by one grep.
**The rule that generalizes: a DEFERRED item is exactly the kind that goes stale
invisibly, because nobody re-reads a section headed do-not-start.** Verify before
graduating one, not after.

**`[1.22]`'s entry was wrong about its own subject, and the ruling is the interesting
part.** It read as one bar drawn in the wrong place — `isActionable` at CompletenessWarning
letting Missing and Usage through. Reid: these are TWO questions that must keep
disagreeing. `isActionable` asks *is this worth attention*; generability asks *can a
generator emit correct code*. Missing and Usage are precisely where they part, and the
reasoning is per-kind rather than a severity convenience: **unused definitions are cruft a
generator would emit as dead code, and what is MISSING cannot be generated at all.** So
`isActionable` is untouched — consumers key off it — and `isGenerable` was added beside it.

**That ruling then decided an unrelated severity, which is worth noticing.** A27's
portability warning (`[1.21]`, required since the item was written and never built) is a
**StyleWarning**, because under the new bar anything higher would make every use of the
`code` hatch non-generable — the hatch would block the generation it exists to serve. Same
unsatisfiable-demand trap as the discard-sink exemption and the adaptor advisory, reached
from a completely different direction. `CodePortabilityTest` pins it with a
*stays generable* case, which is exactly what a well-meaning severity bump would break.

**Coverage is presence, not sufficiency, and the report has to say which.** The scaladoc
work took AST.scala 81% -> 100% and Pass.scala 76% -> 100%; 98 of 370 declarations (26%)
still carry a single-line doc. Reporting "100%" without that second number would be true
and misleading. Note also that `language/doc` is the gate an invalid `[[link]]` trips — a
comment-only change compiling is not evidence the docs build.

## 2026-08-27 — a boundary rule that already half-existed (`msg-target-crosses-boundary`)

riddl-models filed it as *"missing validation — an encapsulation violation currently passes
silently"*. The claim was right and the diagnosis was wrong, and the difference is the entry.

**A check already existed and was already being called on the tell target.**
`BasicValidation.checkCrossContextReference` is a NESTED match — `contextOf(definition)` on the
outside, `contextOf(container)` on the inside — and its inner `case None`, meaning *the sender is
outside every context*, was `()`. That is precisely the reported case: a domain-scope saga. Move
the same saga into a sibling context and it warns today. **The bug was an unwritten arm, not an
unwritten check**, which made the fix smaller and told us where it went. "No check exists" is a
conclusion from OUTPUT; the code said something more specific.

**Reading the code also found three partly-overlapping diagnostics already firing on a
cross-context tell** — the reference warning, `stmt-tell-crosses-context` (about the message
type's domain, not the target), and `msg-tell-target-unreachable` (connectors). The new Error
therefore had to REPLACE the reference warning on a transmission target rather than run beside
it, or one defect reports twice. **Adding a check to a crowded area is mostly a question about
what is already there.**

**Reid's ruling widened it and narrowed an exemption.** `forward` is in — it takes the same
target shapes, and leaving it out would make the one statement that DELEGATES the one statement
free to ignore the boundary (the `error`/`terminate` lesson: when a rule is about a property, ask
what else has it). And **no adaptor exemption**, matching the connector rule: *"Adaptors are
intended to cross contexts, but not descend into their internals."* Note the older
`checkCrossContextReference` DOES exempt adaptors and correctly keeps doing so — translating
between contexts is an adaptor's job; reaching inside one is not. Two rules, two exemptions, and
they disagree on purpose.

**Asked to fix the `None` arm, I first built something unreachable, and said so.** Once the
targets routed to the new Error, that arm's only remaining callers were `become` — which does not
parse in a saga step, so it is never outside a context — and a message TYPE, which is a context's
published surface and must stay silent. Reid chose to UNIFY instead: one predicate,
`reachesPastContextBoundary`, consulted by both the Error and the Warning. That is strictly better
than either shipping dead code or documenting the silence, because it makes the arm reachable AND
deletes the second copy of a dispatch — the defect this repo keeps paying for.

**Presenting a decision badly is its own failure.** My first attempt named "the None arm" without
saying what the function was, where it lived, what the other arms did, or what each choice would
cost. Reid sent it back. **A choice is not a question until the reader can reach the same
conclusion you did** — that means the file, the shape, and the consequence of each option.

**Seven of our own fixture sites were true positives**, including an adaptor in
`everything_full.riddl` sending to `outlet APlant.Source.OutCommands` — where `context APlant`
declared NO portlets of its own, so there was nothing legal to address. It now has an inlet and a
relay handler. Fixing fixtures rather than exempting them is the standing rule, and this one had
to be modelled, not edited.

**Two goldens moved and BOTH deltas were reconciled rather than accepted.** The token count went
420 -> 419 — a DROP, after edits that only added text, which is the shape that deserves chasing. A
path tokenizes PER SEGMENT, so `APlant.Source.OutCommands` (5 tokens) -> `APlant.Commands` (3) is
-2 per site, -4 total, while the second site's explanatory comment grew from three `//` lines to
six and each is its own Comment token, +3. Net -1, exactly. Separately, `values` moved +11 in
PassTest AND +11 in VisitingPassTest — two independently-written traversals agreeing on the same
delta, which is evidence about the tree rather than about either counter.

**Corrected, again: corpus impact is not an argument.** Reid: *"Yet again, corpus impact does NOT
MATTER! Stop bringing it up."* Measure it when implementing — it belongs in the commit and in the
task drop — but it is a consequence to report, never a reason to soften, delay or stage a rule
that is correct. Saved as a feedback memory rather than merely noted here.

## 2026-08-26 — rc.26, Scala RC6, and two documents reconciled — DONE

**`2.0.0-rc.26` shipped green**, the second RC to use the stage-first order. Nothing
below is about the release mechanics, which the `/rc` skill now carries; these are the
three things that generalize.

**A red CI run on the commit you are about to tag may be about the CORPUS, not the code.**
rc.26's JVM and Native legs failed on one case — reactive-bbq — while nine other jobs were
green. The cause was rc.25-11's new `put`/`return` type-checking exposing two genuine
corpus type errors, which riddl-models then fixed at 15:11 UTC, thirteen minutes AFTER CI
started at 14:58. **The corpus is a live sibling checkout and is not in any cache key**, so
a long run is not a snapshot of it. The decisive check is one command —
`git -C ../riddl-models log` for commits timestamped inside the run window — and the
confirmation is RUNNING the model (`riddlc from reactive-bbq.conf validate` → 0 errors),
never re-reading the log.

**A prediction is only evidence if the instrument is checked, and the tell is arithmetic.**
The rc.26 delta script scored `RuleIdLogRenderingTest` as a new file worth +3 on every row.
It was a RENAME, from `language/src/test/scala-jvm-native/` into `.../scala/` — **zero new
cases, but the tree changed, so JS gains 3 and JVM and Native gain nothing.**
`git diff --name-only` collapses a rename onto the new path, so `git show <tag>:<new path>`
finds nothing and the file reads as brand new. Use `--name-status` and look for `R###`.
The giveaway was that **JS landed on its number EXACTLY while JVM missed by a constant** —
a real skipping bug does not spare a row. A second instrument error the same day (a leg
parser whose non-greedy stop matched a `=== Throughput Benchmark ===` fixture line) failed
the same way and was caught the same way.

**Reconciling a document against the branch finds errors that predate the last
reconciliation.** Part A of the To-Do List needed 17 corrections and **four were already
wrong when the previous pass ran** — nothing in that window touched them, so a
commits-since-last-date diff structurally cannot see them. The sharpest: A27 asserts the
validator "warns about portability on every use" of `code`, and that warning **has never
existed** (now `[1.21]`). Two more had drifted in the direction nobody watches — recording
work as *outstanding* that had since been DECIDED (A42's scaffolding dropped, A46's
compound-output warning declined). **A declined half is a disposal, not a debt.**

**The Computational Model's failure mode is worse than the To-Do List's, and for a
structural reason.** The To-Do List records DECISIONS, so a stale entry is a wrong fact;
the CM records what a generator MUST DO, so a stale entry is a wrong BUILD. Five places
still said `reply` was deprecated in favour of `yield` — reversed for 2.0, where `yield`
answers a command and `reply` answers a query as distinct nodes. A generator author
following the CM would have emitted one keyword where the language has two.

**Scala 3.9.0-RC4 → RC6 was clean** — 0 errors, 0 compiler warnings, and test totals
byte-identical on all three platforms. The cost is not the compiler, it is that the full
version is a PATH SEGMENT: 32 sites across 8 files, 11 of them in `.github/`. `[0.6]`
carries the list for the 3.9.0-final bump.

## Landed on release/2, 2026-08-18 → 2026-08-25 — what each change taught

Graduated out of § HANDOFF on 2026-08-25, verbatim. This is the reasoning behind the
recent changes on the branch; none of it is orientation, and none of it was recorded
anywhere else — it was pruned from HANDOFF rather than deleted precisely because it
was the only copy.


**PRETTIFY NOW EMITS ONE SPACE AFTER `is` (2026-08-25), so the whole corpus needs
re-prettifying and `.bast` regeneration.** riddl-models knows and is not blocked. This
is the change with the widest byte-level reach on the branch — every model in the corpus
had drifted (188 of 188).

**Whitespace is load-bearing in this project.** riddl-models diffs 190 checked-in `.bast`
files against source BYTE FOR BYTE, and that can only be exact while the corpus is
precisely what prettify emits. Reid: *"Byte non-identical, especially with mere white
space changes, is a source of frustration at best and a source of errors at worst."*

**Two causes, two sites, and they are NOT one bug** — `emitMessageType` added a leading
space its callers had already supplied (hitting all seven aggregate-use-case keywords but
NOT plain `type`), and `add(Seq[LiteralString])` padded its single-string branch (hitting
`term` only, with a trailing space too).

**The durable lesson is about the TEST, not the spacing: idempotence cannot catch a
formatting defect.** `prettify(prettify(x)) == prettify(x)` held the whole time, because
whatever the emitter does is canonical BY CONSTRUCTION — the property is a tautology with
respect to its own output. Only an assertion against a FIXED expectation can contradict
the emitter. Same shape as rc.24-3's stream defect, where nothing asserted which stream a
command wrote to. **When a component defines its own correctness, self-consistency proves
nothing.**

**A test that passes alone and fails in company is worse than no test.** Two suites here
called `System.setOut`, which is process-global, while sbt runs suites in PARALLEL — so
one captured the other's output and failed with a message that read like a code break.
Both now go through `StdStreamCapture`'s JVM-wide lock. **Any suite redirecting a standard
stream must use it**, or the race is back for everyone.


**Constructor arguments are TYPE-CHECKED as of 2026-08-25**, and until then they were
not checked for type AT ALL — only arity, duplication, ordering, name validity and
`empty` cardinality. riddl-generator found it by generating Java that would not compile.
**A generator finding a model defect a validator did not is the wrong division of
labour**, and it is the second time that has happened this week.

**It was never a missing policy.** `isAssignmentCompatible` already answered "no" for
`Id(E)` → `UUID`; nothing at that position had ever asked it. Worth checking for the same
shape elsewhere: `put`, `return` and `require … with` still ask nothing.

**Two `Id`s must name the SAME processor, compared by RESOLVED IDENTITY.** The base rule
is same-CLASS, so every `UniqueId` matched every other. Ruled in regardless of corpus
frequency — the corpus had ZERO instances — because *"wrong is wrong … the point is to
make the language and its expression bulletproof so reliable code can be generated from
it."* `Id(Order)` and `Id(C.Order)` are one entity; two entities both named `Order` in
different contexts are not. Text matching gets BOTH backwards, and the message must name
them fully qualified or it reads "an id of Entity 'Order' is not an id of Entity 'Order'".

**`isAssignmentCompatible` IS DIRECTIONAL and the direction is easy to invert** — it reads
"is `other` assignable to `this`". `UniqueId` accepting `String_` since 2026-08-15 meant
only that a String may fill an `Id` field; nothing said an id could be rendered INTO a
String field, and that asymmetry was invisible until something type-checked the position.
Reid ruled the reverse in (ids and UUIDs have canonical string forms, needed for logging
and display); NOT for `Pattern`, whose whole purpose is to constrain the shape. My own
test asserted the wrong direction first — that is how the asymmetry surfaced.

**A stale background log read as a finished run.** The wait loop matched the PREVIOUS
run's `### DONE` before the new run truncated the file, and reported totals from it —
which showed `passes` unchanged at 1581 after adding two tests, and a failure that had
already been fixed. **The tell was the delta not reconciling**, exactly as the RC skill
prescribes: predict the movement first, and treat a mismatch as an instrument fault
rather than a result. Wait on a completion marker AND a leg count, not the marker alone.


**`../bin/riddlc` IS `2.0.0-rc.24-5-cb05e374`, ahead of rc.24, and riddl-models is
ALREADY RUNNING IT (2026-08-24).** No RC was cut for it, deliberately. Beyond rc.24 it
carries: product-on-stdout, morph-after-morph, and now **prefix truthfulness**.

**A reference's prefix must name what the target was DECLARED as.** Keyed off the
DECLARATION, never off what the reference carries — an alternation declared
`type XEvent is one of { … }` IS a type, so `is type XEvent` stays legal, and keying
off the carried kind would have reddened all 230 such references in reactive-bbq and
been wrong about every one. **A BARE reference is held to the same standard** (Reid's
ruling): `TypeRef.keyword` defaults to `"type"`, so the AST cannot tell an omitted
prefix from a written one, and the prefix exists to remove exactly that ambiguity.
**Corpus cost: 1,032 sites in 188 of 188 models** — no model is clean.
**The rule fires in BOTH directions**, which the requesting task did not anticipate:
riddl's own `dokn.riddl` had `is event CompanyEvent` where `CompanyEvent` is a declared
*alternation*, so that site LOST a keyword rather than gaining one.

**SCOPE IS PARTIAL AND TRACKED AS `[1.10]`.** Only `TypeRef` is covered — portlets,
invariant `requires`, function `requires`/`returns`. A field's type and a type alias
are `AliasedTypeExpression`, a different node, and are NOT checked. Deliberate: 283
portlet vs **542** aliased field references in reactive-bbq alone. A test named *"NOT
yet cover a field's type"* pins the boundary; if scope widens that test fails, which is
the intended direction.

**It also exposed a REFLECTIVITY defect worth remembering the shape of:** the JSON
surface dropped a `TypeRef`'s keyword on schema fields, so a round trip rewrote
`as record X` to `as type X`. BAST was already correct. It was invisible for as long as
`type` was the only keyword anyone wrote — **a fidelity bug can hide behind a field
that only ever holds its default value.**

**`riddlc find -replace` did 13 of the 24 in-repo migration sites**, at Reid's
suggestion, and found sites in an INCLUDED file that a grep on the entry file would
have missed. The script reads `source` + `type.carries` from the projection and returns
the source unchanged when `carries` is absent (an alternation), so those are left alone.


**`../bin/riddlc` IS AHEAD OF rc.24 — it is `2.0.0-rc.24-3-40c0574f`, staged with
`publishLocal`, and that is deliberate (2026-08-24).** Reid's call: *"don't build an RC,
just stage riddlc to ../bin and publishLocal — I want to avoid this round-trip between
riddl-models and riddlc before cutting another RC."* Two fixes ride on it that rc.24 does
NOT have.

**1. A command's PRODUCT goes to stdout; diagnostics stay on stderr** (Reid's rule).
rc.24 moved the logger to stderr — right for `validate` — and thereby emptied the stdout
of `version`, `info`, `about`, `help` and `stats`, which emit through that same logger.
sbt-riddl reads `riddlc version` from stdout, got an empty string, and **every build gate
pinning rc.24 died**. Those five now use `pc.stdoutln`, unprefixed.
**Nothing at this end failed when it broke**: no test asserted which STREAM a command
used, so the contract lived only in a consumer's expectations. `ProductGoesToStdoutTest`
is that gate now, canary-tested by reverting `VersionCommand`.
**`PlatformContext.stdout` writes to STDERR despite its name** — one caller, a debug
diagnostic, so the behaviour is right and only the name lies. Left unrenamed (published
API) and documented, because it is this same trap in miniature.

**2. `morph` after `morph` on one path is an Error.** One new arm on the existing
`set`-after-`morph` walk, with its OWN reason — borrowing the `set` message would tell an
author their morph "writes a record that is no longer current", which is not what is
wrong with it. **The rule is SEQUENCE ON ONE PATH, never morph count per clause**: two
morphs on different `when` branches stay legal, pinned by a test, because a count-based
rule would break every conditional transition in the corpus. Corpus cost measured across
all 190 models: **ONE site** (`admission-discharge`), a true positive, filed there.


**`riddlc find` IS COMPLETE — all three phases (2026-08-24).** `dump --json` is the
projection, `find` queries it, and `-exec`/`-replace`/`-delete` edit through it. The
reason it exists: riddl-models drives its migrations from ~10 regex-over-text Python
scripts, which produced NINE defects in one session, three of them the dangerous shape
where the run succeeds and reports a confident number computed over nothing.

**The editing gate is the part to understand before changing it.** Nothing is written
until every script has run, no two spans overlap, and the rewritten model has been
re-parsed AND re-validated; a model that stops parsing OR merely gains errors is fully
restored. Overlaps are REFUSED rather than ordered — a nested pair is an overlap, so
which rewrite survived would depend on application order — and that is what makes
back-to-front application within a file correct.

**Three defects surfaced only because a test ran from somewhere other than the model's
directory, or searched a file grep had quietly given up on:**
- `fileOf` resolved a node's `origin` — the SHORT name error messages use — as a path,
  so editing worked from the model's own directory and failed everywhere else.
- The argument split ate the expression's `(`, `)` and `;`, so parentheses had never
  worked at all. Phase 2 shipped with grouping broken because no end-to-end test used it.
- A literal NUL byte in `FindCommand.scala` (phase 2's `-print0`) made the file BINARY to
  grep, which then returned nothing for every search against it — silently, exit 0. The
  same false-absence family as the recursive-grep trap in `../CLAUDE.md`.

**`-replace` scripts get the span's SOURCE TEXT**, as a `source` key on the JSON record.
Without it the identity transform is not expressible: a script that cannot see what it is
replacing must reconstruct it from the structured record, so leaving a node alone would
already be a rewrite. `find -type entity -replace 'jq -r .source' \;` being
byte-identical is the gate on span accuracy, and is a test.


**`terminate` IS NOW TERMINAL IN ITS BLOCK (2026-08-20), and it is NOT in rc.20.** The
task arrived from riddl-models at 14:51, during the rc.20 run. `checkErrorTerminal` is
now `checkBlockTerminal` and matches `terminate` as well as `error`. **The lesson is the
asymmetry, not the fix**: rc.19 made `error` terminal and reordered 268 corpus statements
for exactly this reason, and walked straight past a `set state` after a `terminate` in
reactive-bbq — for a full release, until riddl-models spotted it BY EYE. When a rule is
about unreachability, ask what ELSE ends a block.
**The message states each terminator's OWN reason** (`error` refuses, `terminate`
destroys the instance) rather than matching the two together, which was the suggested
fix and would have told authors their `terminate` "refuses" and offered `require` as the
conditional alternative. `on term` needs no exemption — different statement list.
Canary-tested, corpus impact zero (measured two ways), CM §4.5 updated.
**CONFIRMED BY THE REPORTER and CLOSED** — riddl-models re-verified it against the
staged `2.0.0-rc.20-2-c1212d73`: one error per unreachable statement (two statements
⇒ two errors), `on term` exempt, their corpus clean. Task in `task/done/`.

**THE BACKLOG HAS ONE OPEN ITEM.** `[0.2]` upgrade riddl-vscode — and it is blocked
BY DESIGN, not overlooked: it consumes `@ossuminc/riddl-lib` from npm, which carries
only published releases, so it cannot take a staged build and chasing it between RCs
would mean cutting an RC for its benefit. Everything else in `BACKLOG.md` is struck
(32 items). **That is not a licence to invent work** — per `CLAUDE.md`, 2.0 ships when
the Computational Model is met, not when the backlog empties, and there is no
"defer to 2.1" pile.

**`2.0.0-rc.24` IS CUT, PUBLISHED AND FULLY VERIFIED (2026-08-24), AND IS STAGED AT
`../bin/riddlc`.** All five channels checked against the registries: **20/20** Maven at
exactly `2.0.0-rc.24`, npm `rc` dist-tag (with `latest` still 1.31.0), Homebrew touching
only `riddlc-rc.rb` (`riddlc.rb` still 1.31.0), **`notify-blog: skipped`**, both native
binaries built. Cold cache (116K -> 269M), floors raised to **2903 / 917 / 2864**, delta
+65/+14/+65 reconciled to the case against a prediction written first.

**The staged `../bin/riddlc` IS rc.24 and is deliberate** — riddl-models needs the
every-field constructor rule and the no-`set`-after-`morph` rule to migrate against, and
verified enforcing them (dokn: exit 7, 5 morph errors) before being announced.

**Deliberate failures are now ONE — riddl-examples' `dokn`, 5 morph errors.** `commands` is
**297/297 green**, re-measured on a fresh cache after riddl-models migrated its 2,309
partial constructors and 115 set-after-morph sites the same afternoon (`e645e9d9`,
`4a566707`) **using rc.24's own `dump --json` projection**. It was 190 for about ninety
minutes. Do not trust a count here without re-measuring: the corpus is a live sibling
checkout, so this number goes stale in hours. **Confirm any red by its MESSAGE**, not its
count.

**A corpus suite went red mid-certification because the CORPUS MOVED**, and this is worth
recognising on sight: `Root2JsonCorpusTest` failed on reactive-bbq, and re-running it
alone read 190/190 clean. riddl-models had committed twice *during* the run, one commit
converting that very model. Nothing in riddl changed. Check
`git -C ../riddl-models log` for commits timestamped inside your run before believing a
corpus regression, and re-check on a FRESH cache — the corpus is not in the cache key, so
a warm store replays a stale FAILURE as readily as a stale pass.

**rc.23 adds `empty`** — the minimum-cardinality inhabitant of a type, with `none` as a
SYNONYM producing the identical node. Legal exactly where the minimum cardinality is zero;
the ascribed `empty T*` is the form that works where the position supplies no type.
**BAST `FORMAT_REVISION` 21** — the next BAST change must bump to 22.

**Two `empty` limitations, both PRE-EXISTING and both worth knowing before they read as
new bugs:** a bare `empty` is not checked against a field typed INLINE (the expected-type
machinery resolves only NAMED types), and `let e: T* = empty` does not parse because
`let`'s ascription is a type REFERENCE. `let e = empty T*` works.

**rc.22 EXISTS BECAUSE rc.21 SHIPPED A DEFECT — do not use rc.21 for corpus work.**
ossum.tech found that rc.21's two delivery checks were blind to ALTERNATIONS in both
directions: an inlet typed `one of { A or B }` was not satisfied by clauses for A and B,
and a clause naming the union did not receive a `tell` of A. Since `type XEvent is one of
{…}` on an inlet is the corpus idiom, it demanded what no legal spelling could satisfy
except `on other` — the SAME unsatisfiable-demand trap the discard-sink exemption exists
to avoid, reintroduced one commit later in a different guise. **346 false positives**:
tell-side 6379 -> **6172**, inlet-side 906 -> **767**.
**Ruled**: a union inlet needs a clause for EVERY member, and the message NAMES the ones
missing. The any-member alternative measured 455 and was declined, because a rule whose
cheapest escape is `on other` pushes models toward less specificity.
**Correction to the report**: `on event <alternation>` is NOT an Error — it parses,
validates and satisfies the check.

**rc.21 carries four changes, three of them reported by riddlg.** `tell` may address an
INSTANCE (a value typed `Id(...)`, incl. `self.id` and alias-reached fields); two new
CompletenessWarnings for a message delivered where nothing can receive it; `terminate`
ends its block; and `resolvePath`'s unchecked cast is fixed. **BAST `FORMAT_REVISION`
20** — the next BAST change must bump to 21.

**THE CORPUS DRAWS 6,939 COMPLETENESS WARNINGS, AND THEY ARE TRUE POSITIVES.**
6,172 tell-side + 767 inlet-side across 190 models, **0 errors** (rc.22 numbers; rc.21's
6,379 + 906 were inflated by the alternation defect). That is 84% of all
corpus tells — checked by hand before being reported, because a number that size usually
means a broken check. It does not: the corpus systematically tells an event to an entity
and handles it somewhere else. Migration filed at
`riddl-models/task/2026-08-22-handle-the-messages-you-are-told.md`. Reid: *"Correct is
correct."* **Do not soften the checks to make this number go down.**

**THE CORPUS GATE IS GREEN AND THERE ARE ZERO DELIBERATE FAILURES.** Both corpora have
migrated through rc.19's `forward` statement, narrowed discharge rule and
`error`-is-terminal rule; riddl-models validates at 0 errors / 0 warnings and
riddl-examples at 9/9. **A red case is a real signal — there is no expected-failure
list to reach for.** This reverses the red state recorded here on 2026-08-18, and it is
the same shape every time: a rule with corpus cost ships in an RC, the corpora migrate
against it, the gate returns to green. Withholding the RC is what would prevent the fix.

**Certified from a genuinely COLD cache** (`-Dsbt.global.localcache=/tmp/sbt-verify-rc20`,
140K → 264M), 19 module-legs each in its own sbt invocation, zero failures and zero
`No tests to run`: **JVM 2801, JS 872, Native 2762** (floors raised to match). The
+10/+9/+10 delta reconciles exactly — 9 shared cases in `passes/src/test/scala`
(`ErrorTerminalTest` 5, `UndeclaredResponseTest` 4) plus 1 in
`commands/src/test/scala-jvm-native` (`RiddlModelsRoundTripTest`'s whole-corpus fullness
case) that JS correctly does not see, `commands` having no JS row.

**Completeness 4h/4i were WRONG and are corrected (2026-08-18, post-rc.16).** Reid's
ruling: **a processor receives only through its OWN inlet and publishes only through
its OWN outlet** — `tell` included, since it is the same operation as `send`. Both
checks had asked about the CONTEXT (4h never asked about the entity at all); both are
now per-entity, and 4i's context-level form is gone. **A cross-context connector
reaching past the boundary is now an ERROR** — binding a peer to a contained entity's
command/query set is the coupling a bounded context exists to prevent. Recorded in
`CLAUDE.md` and CM § 8.1.

**Neither fix is in any tag — rc.16 predates all of it.** The boundary Error costs the
corpus **491 violations across 184 of 198 models**, ruled acceptable in advance and
filed as **[3.6]**. Both questions it raised are now RULED and needed no code:
**[1.6]** an Adaptor gets **no exemption** — being the translator does not make it the
boundary; **[1.7]** a `tell` target needs **both** a declared inlet **and** a connector,
because `tell` implies a channel that must be modelled. Neither should be "fixed" later
by someone finding the strictness surprising.

**riddlg's index task is CLOSED** (`task/done/2026-08-18-declare-an-index-without-a-repository.md`).
Ruled: `Schema.indices` owns it, no field option. Built a CompletenessWarning for a
queried repository with no index (26 corpus sites, predicted 26). **The measurement
worth keeping**: naming the queried FIELD is not derivable — 406/406 repository
query bodies are prose, and query-type fields map to a stored field 6% of the time.

**riddl-models is CLEAN and riddl-examples is the only thing keeping the gate red.**
Verified with `2.0.0-rc.16-20-c075f1af`: riddl-models 190 entry points at 0 errors /
0 completeness / 0 usage (12 warnings + 2 style left, both now removable by them);
riddl-examples still at 49 errors / 48 completeness. Task drops in both repos.
**rc.17 cannot certify clean until riddl-examples is migrated** — its 44 boundary
errors are what fail the 192 tests in `commands`/`riddlLib`/`riddlc`.

**Two riddlc defects riddl-models found are FIXED** (`c075f1af0`): the `persistent`
contradiction (fire on CROSSING, not touching) and the unsatisfiable "consider an
adaptor" advisory. **The trap worth remembering: a check whose demand no legal
spelling could satisfy** — Error without the keyword, Warning with it.

**Build state, verified 2026-08-18:**

- **`2.0.0-rc.16` is cut, published and FULLY VERIFIED** — 11/11 Maven
  coordinates, npm `rc` dist-tag with `latest` still 1.31.0, homebrew touched only
  `riddlc-rc.rb`, `notify-blog: skipped`, both native binaries built.
- **`~/Code/ossuminc/bin/riddlc` is the clean tagged `2.0.0-rc.20`** (native binary),
  staged 2026-08-20 from the tag with `reload` first. **Verified, not assumed**: it
  reports `2.0.0-rc.20` exactly, validates a riddl-models model silently clean, and a
  negative control (an unresolvable type) still produces findings — silence alone is
  not evidence a binary is working. It is `nativeLink` output, a single Mach-O binary,
  NOT `riddlc/stage`'s JVM universal. Reid's purpose for it: teaching Synapify the 2.0
  language, GBNF's removal included.
  Previous binaries kept beside it as `riddlc.rc15/16/17.bak`.
  **This supersedes the earlier "leave it at rc.15 until 2.0.0 final" ruling** — Reid
  asked for a staged build explicitly.
- **BAST `FORMAT_REVISION` 19 has SHIPPED. The next BAST change MUST bump to 20.**
  Every "rides 19 because it has not shipped" argument in the code is history.

**EVERY SUITE ON EVERY PLATFORM IS GREEN. There are no known-red suites.**

- JVM **2801**, JS **872**, Native **2762** (cold-cache tri-platform certification,
  2026-08-20). riddl-models validation-parity **190/190**; riddl-examples 9/9.
- JVM/Native gap **−39**, unchanged. `commands`, `riddlLib`, `riddlc` at parity.
- **The corpus suites now assert they covered the WHOLE corpus.** Their assertions
  were all RELATIVE, so three models satisfied them as well as 190 and a truncated
  corpus passed silently; both now carry an absolute floor and fail when the corpus
  is present but partial. CI additionally discards `v2/ac` after cache restore,
  because the corpora are cloned by a workflow step and are in no cache key — so a
  verdict computed before a rule landed could replay as valid. A replayed result and
  a truncated corpus look identical from outside: a fast, green suite.

**Corpus suites now read SIBLING CHECKOUTS** (`../riddl-models`,
`../riddl-examples`) and SKIP when absent — they no longer download. CI clones them
with `git clone` (not actions/checkout, which cannot write outside the workspace).
**The failure mode of that design is SILENCE**: a failed clone leaves the suites
skipping and the log green, so check for "skipping rather than failing" before
believing a corpus run passed.

**`loadBytes` on Native: content is INTACT; REDIRECTS are what it cannot do.** sttp's
Scala Native curl backend exposes only `Content-Length` among response headers, so
`Location` is invisible and a 302 cannot be followed — by hand or via
`FollowRedirectsBackend`. Use a direct URL on Native, or fetch on the JVM.
**An earlier note here claimed the backend truncated binary content at the first NUL.
That was a theory, it was wrong, and it survived three sessions because it fitted the
symptom** — the "short body" was the 302's own empty body. It was settled by making the
error print its own evidence (`Headers present: [Content-Length]`) rather than guessing
a fourth time.

## Incoming Tasks

**At session start**, check the `task/` directory for pending work
requests from other projects. Each `.md` file describes a task
(e.g., a dependency upgrade). Treat unresolved tasks as to-do
items unless already completed (verifiable from this notebook,
CLAUDE.md, or git log). After completing a task, append results
to the task file and note the disposition below.


## Current Status

**Last Updated**: 2026-08-26

`release/2` is the 2.0 branch and carries everything below; `main` is still at
**1.31.0** and is where 2.0.0 final will be tagged from. Do not read a number
here without re-checking it — this section has been stale before.

- **Latest RC: `2.0.0-rc.26`**, published and verified on all five channels.
  Floors **3068 / 1005 / 3026**. BAST `FORMAT_REVISION` **23**.
- **Scala 3.9.0 final** adopted 2026-08-27, after RC1 -> RC4 -> RC6; rc.26 itself was
  built on RC4. `[0.6]` carries the 32-site list for the 3.9.0-final bump.
- **Open work is `BACKLOG.md`**, not this file. 2.0 ships when the Computational
  Model is met, not when the backlog empties (CLAUDE.md § Definition of Done),
  and there is no "defer to 2.1" pile.

**This notebook was pruned on 2026-08-26** — roughly 60 dated entries covering
2026-07-24 → 2026-08-20 were removed after their durable half was graduated into
`CLAUDE.md`. Nothing was summarised or rewritten; entries were kept whole or
removed whole, and everything removed is in `git log` for this file. The three
sections that carried open work rather than narrative were filed as BACKLOG
`[2.7]`–`[2.10]` instead of being deleted.

## Blocked

(none)

## Scheduled

| Date     | Task |
|----------|------|
| At 2.0.0 final | **Drop `RIDDL_MODELS_BRANCH: release/2` from `scala.yml`** once the riddl-models 2.0 corpus merges to its `main`. The override exists because `RiddlModelsRoundTripTest` falls back to downloading a branch zip when there is no local checkout, and riddl-models `main` still holds 1.x models — so CI failed on the 2.0 grammar while local runs (reading the developer's `release/2` checkout) passed 189/189. The default in the test is `main`, so deleting the line is the whole fix. |

The CodeQL v3 → v4 upgrade that sat here is DONE — `upload-sarif@v4` went in
with the Node 20 action sweep, well ahead of its December 2026 deadline.

## Design Nuances (for future work)

### BAST Format Decisions

Any change that bumps `FORMAT_REVISION` will need to honor or
revisit these:

| Decision | Rationale |
|----------|-----------|
| Custom binary format (not Proto/FlatBuffers) | Memory-mappable; ~10x faster than reparsing source |
| String + Path interning tables | Deduplication; path table sits after string table so no header change was needed when it was added |
| Delta-encoded locations w/ zigzag | ~70% space savings; zigzag handles negative deltas |
| Line/col dropped from BAST | Computed from offset; saves ~4 bytes/node |
| Compact tag numbering (1-67) | Eliminates gaps; easier maintenance |
| Metadata flag in tag high bit | Tags fit in 7 bits; saves 1 byte for empty metadata |
| Dedicated message-ref tags | Eliminates polymorphism, saves 1 byte/ref |
| Inline PathIdentifier / inline TypeRef in known positions | Position is unambiguous in refs / inlet/outlet/state/input — saves 1 byte each |
| Source-file change markers (not per-location path index) | Sources change rarely vs locations |
| Single integer `VERSION = 1` | Stays at 1 until the schema is finalized for external users; granular changes use `FORMAT_REVISION` |
| HTTP compression > library compression | HTTP layer already handles transport |

**Disjoint tag sets**: `readNode()` handles `NODE_*` tags only;
`readTypeExpression()` handles `TYPE_*` tags only. Crossing them
causes byte misalignment that surfaces as "Invalid string table
index" deserialization errors.
