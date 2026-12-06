# RIDDL Language Constructs — detailed reference

Per-construct detail split out of `CLAUDE.md` on 2026-09-10, when that file
exceeded the 150k character limit at which it stops being loaded in full.

**What lives here vs. what stayed in `CLAUDE.md`.** This file holds the
*reference* half of each construct: its syntax, AST shape, field declarations,
BAST tags and `FORMAT_REVISION` numbers, JSON keys, and the reasoning behind its
design. `CLAUDE.md` keeps the *trap* half — the rule you could get wrong, the
"do not restore this", the anti-pattern — as a compact bullet under **AST /
Language Internals**, each pointing here.

**Read this when you touch one of these constructs.** The split was made on the
principle that reference material is consulted during a named task (you know you
are editing `terminate`), while a trap must fire unprompted and therefore cannot
be moved out of the always-loaded file. If you find yourself needing a fact from
here that you had no reason to look for, that fact belongs back in `CLAUDE.md`.

Everything here is as authoritative as it was in `CLAUDE.md`; nothing was
softened in the move. The Computational Model
(`../../../RIDDL-Computational-Model.md`) remains the authority for any lowering
decision.

---

## Standard module, envelopes and error sinks

- **The predefined `Riddl` standard module** (`language/.../
  PredefinedModule.scala`) is readable RIDDL in a string constant, parsed ONCE
  and cached. It holds `type Drain is Anything` plus the terminators
  `BottomlessPit` (sink, inlet `hole`) and `ForeverEmpty` (source, outlet
  `void`), directly in the module (no domain/context — `ModuleContents` is
  `NebulaContents`).
  **NEVER inject it into a user's `Root.contents`.** The ONLY seam is
  `SymbolsPass.postProcess`, seeding `predefinedSymTab`/`predefinedParentage` —
  separate maps on `SymbolsOutput` that lookups fall back to. Separateness is
  load-bearing: several public APIs (`AnalysisResult.domains/streamlets/…`,
  `UseCaseWitnessPass`, `foreachOverloadedSymbol`) ENUMERATE
  `parentage`/`symTab`, and seeding the shared maps leaks the standard library
  into "all X in the model". A colliding user definition wins structurally (its
  table is consulted first) — no ambiguity, no message.
  **`Envelope`** (rc.10+) carries a message's metadata, selected by `option
  message_envelope("Riddl.Envelope")`. Fields are the **CloudEvents v1.0 context
  attributes** with ONE forced deviation: CloudEvents `id` is spelled
  **`messageId`**, because RIDDL requires identifiers of >= 3 chars and the
  standard module must validate clean. Deliberately **no `data` field**: in RIDDL
  the payload IS the message, already modelled and typed, so Envelope is the
  metadata AROUND a message, not a wrapper containing one. The option is
  **scope-inherited** (`Seq.empty` validParents — resolved by walking UP the
  parent chain), so declaring it on a context covers every entity in it. Opt-in
  by design: RIDDL specifies meaning, not representation, so how the attributes
  ride (CloudEvents JSON, Kafka headers, gRPC metadata, or nothing in-process)
  stays the generator's choice.
  **`GeneratorError`** (`origin`, `kind`, `detail`, `occurredAt`) is the shape
  every generator sends to the inlet marked `option error-sink` — an exhausted
  saga undo, a dead-lettered adaptor message, a projector's poison event. **The
  name states the SOURCE** (it was `HardError` until 2026-08-01, when
  `Operations` was also withdrawn): the standard library owes a generator the
  SHAPE of a notification and a way to NAME its destination, nothing more, so
  there is deliberately **no predefined receiver**. An error-sink inlet must
  accept it — directly or via an alternation including it — else it is an Error,
  because a generator has nothing it can send there. **A missing error-sink is a
  `Missing` warning, NOT a CompletenessWarning**: `isIgnorable` is `severity <
  CompletenessWarning`, so Completeness asserts STRUCTURAL incompleteness
  (unfed inlets, unreachable sinks) while "has not said where hard errors go" is
  the "has no author" family. Emitting it as Completeness turned **thirteen
  unrelated suites red**.
  Both records are legitimately **unused inside the module** — the design, not a
  defect — so `PredefinedTerminatorsTest` asserts exactly which are unused, by
  name; widen that list when adding another, never loosen it.
  All exemptions (A31 cardinality, unattached/isolated/reachability, handler
  completeness) test REFERENCE IDENTITY via `PredefinedModule.isPredefined`,
  never a name. A port typed `Anything` is connector-compatible with every type.
  `language/input/predefined/riddl-standard-module.riddl` is a verbatim copy so
  the CI grammar validators cover it; `PredefinedModuleSourceTest` fails on
  drift.

## Handler clauses — binding, residual messages, quiescence

- **On-clause message binding (A55)** — `on foo: command Foo { … }` optionally
  binds a local name to the handled message. The `:` is ordinary TYPE ASCRIPTION
  (same rule as `let x: T = …`), so the parser reuses `HandlerParser.maybeName`.
  `binding: Option[Identifier]` sits on `OnMessageLikeClause` and BOTH concrete
  nodes, immediately after `from` and **without a default** —
  `@JSExportTopLevel` requires defaulted params TRAILING and `contents`/`metadata`
  are defaulted. `id`/`format` stay derived from `msg`. Bare `foo` denotes the
  whole message; `foo.field` is an ordinary path walk. See "Validation Specifics"
  for how it resolves.

- **`on other as x [: <envelope>]` (A57)** — binds the residual message's
  ENVELOPE, not a message: the clause names none. `OnOtherClause` gains
  `binding: Option[Identifier]` and `envelopeType: Option[TypeRef]`, both before
  `contents` and WITHOUT defaults (`@JSExportTopLevel` needs defaulted params
  trailing — same rule as A55). `x`'s type is the ascription when written, else
  whatever `option message_envelope` names in scope
  (`ResolutionPass.envelopePathFor`).
  **The ascription RESTATES the option, never overrides it.** Three Errors in
  `checkOnOtherBinding`: binding with no envelope in scope, ascription with no
  envelope in scope, ascription contradicting the option. A per-clause override
  would mean reading one clause tells you nothing about its siblings — exactly
  what scope inheritance prevents.
  **The type is BARE after the colon** — no keyword. `message` would be untrue
  and `type` is correct only because it is vacuous; the colon already says a type
  follows.
  **`x.<f>` resolves the ENVELOPE's field first, then a field COMMON to every
  message that can reach the clause (B1, Reid 2026-09-18: *"Keep A57; m resolves
  envelope fields first, then union-common message fields"*).** The residual set
  is the processor's dataflow-inlet types (alternations expanded) minus what
  sibling `on <message>` clauses take — `on other` is `case _`. Common means every
  member carries `f` with the same type (aliases compared by identity, else by
  `format`); the resolved definition is the first member's field. PARTIAL
  coverage is `handler-on-other-field-not-common`, emitted directly from
  `ResolutionPass.resolveUnionCommonField` (not via `notResolved`, which `quiet`
  suppresses) and the ref is still resolved so `value-ref-unresolved` does not
  pile on. Zero coverage / no inlets: today's `value-ref-unresolved`.
  **`kind of m` is `m.type`** — the envelope's CloudEvents `type` attribute; no
  syntax was added. **The `process` arm for `OnOtherClause` resolves the envelope
  path under the CLAUSE** — it was `()` until B1, so `x.source` had never actually
  resolved and no test had asked.
  **`OnOtherClause` must NOT join `OnMessageLikeClause`** — that is what keeps it
  out of `UseCaseWitnessPass`'s index; a clause matching every type would witness
  every step.
  **Rendering lives in `Declaration.ascription`, NOT the clause's `format`.** The
  prettifier reads the former via `openDef`; `format` alone makes prettify
  silently DROP the binding on every round trip. Shipped as a bug for exactly one
  commit; `OnOtherEnvelopeRoundTripTest` pins it.

- **`on quiescence <window>` — the clause that fires when NOTHING arrived**
  (2026-09-07, Reid's rulings on riddl-models' temporal-semantics task).
  `OnQuiescenceClause(loc, window: LiteralString | ValueRef, contents, metadata)
  extends OnClause`. ONE clause kind, instance-scoped: the clock restarts on
  every handled message, and inside a `State`'s handler it is armed only while
  that state is active. Legal on ANY handler-bearing processor; an Error inside a
  Correlation (`handler-quiescence-in-correlation`), which bounds itself with
  `times out after`; at most one per handler
  (`handler-quiescence-duplicate`).
  **The window is a literal duration string OR a bare path to a Duration-typed
  value** — constant, state field, message field. The literal goes through the
  SAME `checkPreciseDuration` the correlation timeout uses (vague and
  non-positive are Errors). A `let` cannot be named from a clause header because
  lets are clause-local statements; a stated limit, not a gap.
  **Look the value window up with `oqc +: parents`.** ResolutionPass prepends the
  node being processed before resolving, so the header reference is recorded
  under the CLAUSE, and a lookup keyed on the handler alone misses it silently —
  the same `c +: parentsAsSeq` the correlation's timeout block needs. Found by a
  failing test, not by reading.
  **It is an EFFECT block**: `yield`/`tell`/`send`/`terminate`/`morph`/`initiate`
  are legal, unlike `on activate`/`on passivate`. Event-sourcing's R3/R4 are
  UNCHANGED, so in an event-sourced entity the clause changes state only through
  a yielded event — which is also what keeps replay from re-firing the timer: the
  timed-out fact is in the journal. Rehydration re-arms from the last handled
  message's timestamp; the mechanism (durable timer, scheduler, poll) is the
  generator's.
  `Keyword.quiescence` is in `anyKeyword`/`allKeywords` but NOT
  `definitionKeywords`, so `quiescence` stays a legal identifier.
  **`Declaration.ascription` renders the window** — the `on other as x` lesson:
  rendering only in `format` makes prettify DROP it. BAST: `NODE_ON_CLAUSE`
  discriminator byte **7**, window as a tagged value before the contents count,
  reader's fabricating fallback replaced by a throw, **`FORMAT_REVISION` 24**.
  JSON: `OnClauseDto.kind = "quiescence"` + `window` (in `knownKeys`).
  `Finder.fieldChildren` yields the window.

## Projector correlations (A70)

- **Correlations in projectors (A70)** — `correlation <id> by <k>[, <k>…] yields
  command <C> is { <handler> } times out after "<duration>" { <statements> }
  [with { … }]`. A keyed accumulation of several events into one command the
  Repository handles. **Semantics live in `../RIDDL-Computational-Model.md` §6.2
  and §6.5–§6.8 and are NOT restated in the code** — that document is the
  authority for any lowering decision.
  **`yields` names a COMMAND** (Reid, 2026-08-12; it was `yields record <T>` for
  one day). A projector's only output is a change to a repository, and a
  repository is changed by handling a command. The record form could never work:
  a handler clause takes a `messageRef`, which is the four real messages only
  (A9b), so **no `on` clause could name what the correlation produced** — which
  is why the first design had to INFER acceptance from a command that *held* the
  record. Naming the command deletes the inference. Enforced in two places on
  purpose: the wrong KEYWORD dies in the grammar (`commandRef` in
  `ProjectorParser`), while `yields command Foo` naming a non-command is an Error
  from `ValidationPass` — the only place with the resolved referent, and a
  parse-time `error()` there would preempt the whole pass chain.
  **The timeout clause is MANDATORY and is grammar, not metadata.** Designed as
  an optional `else` plus `option timeout(…)`, it left one question unanswerable
  — what an unbounded correlation means — and needed three warnings to paper over
  it. Reid made it mandatory, deleting all three states instead of diagnosing
  them: §4.2 calls options *advisory*, and a bound that MUST fire a block is not.
  Consequences: **no timeout inheritance from the Projector** (`RecognizedOptions`
  is untouched by this feature), the duration is a `LiteralString` still
  duration-VALIDATED via `DefinitionValidation.checkPreciseDuration` (so `times
  out after "banana"` is an Error), and an empty block is a parse error — `do
  "nothing"` is the discard idiom.
  **Keys are stored AS WRITTEN and never canonicalized**: `Definition.equals` is
  structural and §6.5 makes identity the full tuple, so sorting them would
  silently equate two different declarations. The exact OPPOSITE of
  `EntityIntention.canonical`, which sorts so write order cannot make two
  identical entities compare unequal. Prettify, BAST and JSON all preserve order,
  each with a test.
  **The effect ban binds FOLDS only.** Fold purity is what makes re-runs safe
  (§6.5); the timeout block exists to have an effect (§6.7). `CorrelationTest`
  pins both sides — without the "legal in the timeout block" case, a ban wrongly
  applied to the whole correlation would still look green.
  Two pre-existing projector checks (needs its own record type; exactly one
  handler) assumed folds live in one top-level handler and are SKIPPED when
  correlations are present.
  **The repository-accepts-it rule is a COMPLETENESS warning, not an Error**
  (Reid, overriding A70 as written): a repository lacking the `on command` clause
  is under-specified, not self-contradictory. `???` is exempt. The test is plain
  identity on the resolved `Type` (`eq`, not by name — two contexts may each
  declare a `RecordFulfillment`).
  **The unemitted-event warning does NOT use `MessageFlowPass`** — depending on
  it would reorder the standard passes. `checkCorrelationEventSources` sweeps the
  root once in `postProcess`, GATED on a correlation existing. An `Outlet` typed
  with the event counts as emitting it, so a `???` source declaring the port is
  not reported; adaptor translations deliberately do not count.

## Processor instance identity — `Id(P)`, `self`, `initiate`, `terminate`

- **Processor instance identity (2.0)** — `Id(P)`, `self`, `initiate`,
  `terminate`, and structural `tell` addressing. Five constructs, one gap:
  **RIDDL could describe processors but not INSTANCES of them.**
  - **`Id(P)` names any Processor**, not just an Entity (Adaptor, Context,
    Entity, Projector, Repository, Streamlet). `Id(entity Order)` is CANONICAL,
    bare `Id(Order)` the shorthand — `UniqueId.kindKeyword` stores the keyword
    *as written* (a `String`, not an enum, so prettify is byte-exact without a
    mapping table), and `TypeValidation` makes it **tell the truth**: a keyword
    contradicting the resolved referent's kind is an Error, because a wrong
    keyword is worse than no keyword — a reader believes it. A bare `Order` could
    be a context, a message or an entity, which is why the keyword was kept.
  - **`Id(P)` is RUNTIME identity, NOT the definition ULID** (CM:2523, which is
    model-time identity of a *definition*): two `Order` instances share one ULID
    and never an `Id(Order)`. `isAssignmentCompatible` is deliberately UNCHANGED
    (still `String_`/`Pattern`-compatible) — the value is opaque and
    system-generated, so a BUSINESS key belongs in `on init`'s parameters and
    lives in state.
  - **`self`'s type is a synthesized `Aggregation`, and that is load-bearing.**
    Because it is an ordinary record, `let me = self` then `me.id` resolves
    through the SAME `ValueRef` path walk every other value uses — so no
    resolution rule anywhere has to know `self` exists; a bespoke node would have
    needed special-casing at each site. Consequence: the type is not
    user-nameable (`self.id` is `Id(Order)` in an Order handler), so `let me: T =
    self` has no `T` to write and `self` is not assignable into a message field —
    pass `self.id`. `SelfValue.fieldNames` is a CLOSED set (`id`, `version`);
    adding one is a language change, and the admission test is **runtime-only** —
    anything a generator can know statically it should inline, which is why
    `version` is in and `isClustered` is not.
    `enclosingProcessorOf` terminates at `Function` AND `Saga` — a Saga sits
    inside a Context routinely, so without the second terminator `self` in a saga
    step silently typed as the enclosing Context's identity.
  - **`initiate` supplies the invocation `on init` always lacked** — it does NOT
    add a second way for an instance to exist. Construction still completes only
    when `on init` finishes; CM:999's "activate on first message" is rehydration,
    not creation. Without it no `Id(P)` could come into being and the whole
    addressing story would be inert.
    **`initiate` is a VALUE (it yields the new `Id(P)`); `terminate` is a
    STATEMENT (termination produces nothing).** That asymmetry is why their bans
    live in validation, not the parser: `value` carries no `StatementsSet` to
    gate on, so parser-gating one and validating the other would split one rule
    across two layers. `on init`/`on term` gained parameter lists; arity and
    argument types are checked in `ValidationPass` (`checkInitiate`/`checkTerminate`),
    never the parser (a
    parse-time `error()` preempts the pass chain). Both fold an Entity's STATE
    handlers in when looking for the clause, as `validateAsk` does — `on init`
    commonly lives inside a `State`.
    **An `initiate` whose id is never referenced draws a plain Warning — NOT an
    Error, and NOT gated behind `showCompletenessWarnings`.** Recorded so it is
    not re-litigated: a self-terminating worker legitimately has an unused id and
    an Error would make that pattern unwritable; an unstated fate is
    under-specification (warns) rather than self-contradiction (errors); and it
    is ungated because it is locally decidable from the clause body alone. **The
    work is the escape-route analysis, not the message**: an id escapes by being
    `set` into state, passed as a `tell` argument, passed to `terminate`, yielded
    in an event, or `put` to a repository, and the sweep must be conservative
    enough that no legal model is rejected. `UnusedInitiateIdTest` pins all five
    plus the nested-`when` case.
    **`terminate <target> [with (args)]` names an INSTANCE; `target` is a VALUE
    typed `Id(entity E)`** (Reid, 2026-08-15). `TerminateStatement.target: Value`
    REPLACED `processor: ProcessorRef` — the old form said which KIND of thing
    ended, never which one, so `terminate` was the one rc.14 construct riddlg
    could not lower at all (it emitted an `AI FILL` marker rather than guess,
    correctly: `terminate` DESTROYS). The entity is DERIVED from the target's
    type, so ref and id can never contradict and no truth-check is needed —
    contrast `UniqueId.kindKeyword`, which needs exactly one. Arguments sit
    behind **`with (…)`**, not bare parens: `terminate order.id("x")` reads as a
    call on `id`, and `with` is the established idiom (`morph … with`, `require …
    with`). Empty list ⇒ no `with` clause; `terminate t with ()` prettifies away.
    **`on term`'s parameters are pure PAYLOAD.** A leading `Id(...)` parameter
    was an addressing convention detectable only BY POSITION — riddlg asked
    whether address and payload were distinguishable in the AST and the honest
    answer was no. Separate fields now; `self` is live for the whole clause body,
    so a clause needing the instance it is ending reads `self.id`. The asymmetry
    with `initiate` is the design: `initiate` names a TYPE and yields an id;
    `terminate` consumes an id and yields nothing.
    **Both are ENTITY-ONLY, and that is an EXPLICIT check, never a consequence of
    the type system.** `Id(P)` KEEPS its widening to all six processor kinds,
    because **a singleton's `Id` is how you SEND IT MESSAGES** (Reid,
    2026-08-15) — it denotes the singular DEPLOYMENT, and addressing it means
    "select the right shard/partition and forward". So `Id(context C)` is a good
    value that simply is not a legal thing to end, and only
    `reportNotInstantiable` says so. **Do not "simplify" this by narrowing
    `Id`.** Two Errors in `checkTerminate`: target's type is not a `UniqueId`;
    target is an `Id` of a non-Entity. It stays SILENT when the type is
    undeterminable (a bare `let n = 5`, an unascribed `prompt(…)`) — reporting
    there is reasoning from absence, the conservative rule A20 also follows. Note
    `valueTypeExpr` does NOT surface a `let`'s declared PREDEFINED type (`let n:
    Integer = 5` yields `None`), which is why the "not an Id" test uses bare
    `self`.
    **`resolveIdTarget` needs TWO lookups and the second is not optional.** The
    refMap holds only paths that were WRITTEN, but `valueTypeExpr` SYNTHESIZES a
    `UniqueId` for `initiate` and `self.id` carrying a fully-qualified `pathOf(p)`
    with no refMap entry — so a refMap-only lookup made every `terminate` whose
    target came from `initiate` or `self` resolve to `None` and skip its checks in
    silence. Falls back to `symbols.lookup`. Found by instrumenting, not reading.
  - **Addressing is STRUCTURAL: the address is the message's field typed
    `Id(target)`**, found without annotation; `by <field>` only DISAMBIGUATES
    when more than one qualifies. Candidates match by **resolved identity** (`eq`
    through the refMap), never by the path's last segment — two entities named
    `Order` in different contexts must not collide, and the name-matching version
    turned a legal model into a false ambiguity Error. The field's `UniqueId`
    must be looked up with its OWNING `Type` as the refMap key's parent (`Pass`
    pushes a `Type` for its own children), which is why `fieldsWithOwner` carries
    the owner along.
    Zero candidates is a **CompletenessWarning and only for an Entity target**:
    an entity is the only multiply-instantiated processor, and the corpus holds
    7,556 `tell`s against **7** `Id(...)`-typed fields, so an Error would have
    condemned essentially every model that exists. Ambiguity IS an Error — a
    contradiction, not an omission.
    **The candidate test follows ALIAS CHAINS but never NESTING** (Reid,
    2026-08-14). A field typed `OrderId` where `type OrderId is Id(Order)` IS an
    address — riddl-models' documented house style, and until `ccd278c00`
    `isAddressFieldFor` matched `UniqueId` alone, recognising only the rare inline
    spelling (72 of 86 findings in reactive-bbq were false; it aborted their
    `checkAll`). But `result R is { thing: ThingBase }`, where the NESTED record
    carries the id, stays flagged: descending into an aggregate's fields is an
    unbounded search with no principled stopping point, so **the id must be a
    field of the record actually named.** Renaming is followed; containment is
    not.
    **Both alias walks carry a visited list, and the reason is a real crash:**
    `type A is B` / `type B is A` sent `fieldsWithOwner` into infinite recursion
    in rc.14 (`StackOverflowError` against the released binary), surfacing as
    `[severe] Exception Thrown` with no line number. Use reference identity
    (`eq`), NOT a `Set`/`contains` guard — `Definition` overrides `equals`
    structurally, so a set would fuse two distinct identical alias declarations
    and truncate a legitimate chain.
    **Fixing the alias case cost the corpus 49 Errors it had been hiding**, in 16
    of 189 models — the fourth reminder that a green corpus is evidence about the
    corpus. All 49 were corpus defects: genuine two-id ambiguity needing `by`,
    actor fields legitimately of the same entity also needing `by`, and
    **wrong-entity aliases** (`type TaskId is Id(NurseShift)`) that no `tell` had
    ever exposed.
  - **`initiate`/`terminate` are effects** — banned in a function body (pure,
    A26), in `on activate`/`on passivate`, and in a correlation fold (A70/§6.5).
    The fold ban lives in exactly ONE place (`validateCorrelation`), not
    duplicated into `checkInstanceEffectScope`, so a fold offender is never
    double-reported. Every ban is wired into `checkStatementScopes`, **not**
    `validateStatement` — the latter never sees statements held in a FIELD
    (`when`/`match`/`foreach`), the trap two tasks of this plan fell into.
  - **BAST**: value tags 8 = `Initiate`, 9 = `SelfValue`; statement sub-kind 20 =
    `terminate`, at `FORMAT_REVISION` **15**. Sub-kind 20's PAYLOAD then changed
    at revision **18** — it now begins with a `writeValue` where it began with a
    `writeProcessorRef`. Not interchangeable, so an older reader MISALIGNS rather
    than failing cleanly; that is the whole reason the revision gate exists.
  - **JSON**: `TerminateStmtDto`'s `processor`/`processorKind` pair became a
    single `target` at the same time. `JsonModel`'s readers reject no unknown
    keys (BACKLOG § 1), so a producer still emitting the old pair has them
    SILENTLY DROPPED and gets a null `target` — recorded on the DTO, because a
    stale example in a machine-facing document is a data-loss bug.

## Typed holes (A20)

- **Typed holes (A20)** — `prompt("...") as <type>` ascribes a type to an
  AI-computed value: the type is known and checkable at compile time, the
  computation is prose an AI fills in at generation time. The seam between
  RIDDL's deterministic tier and its AI tier. `PromptValue` gains `typeEx:
  Option[TypeExpression] = None` — one node, not two, because the forms differ by
  an `Option` and not by wire shape; the default is legal ONLY because it is
  trailing. Unascribed `prompt(...)` is unchanged. Legal in every position an
  ordinary `Value` can occupy — `let`, `constant`, a constructor argument, `set`,
  and a `when` condition (which must resolve to `Boolean`).
  **The ascription's type reference RESOLVES, like any other TypeExpression.**
  `ResolutionPass.resolveValue`'s `PromptValue` arm used to say "no references"
  and do nothing, so `prompt("x") as Nonexistent` validated clean while naming a
  type that need not exist. It now calls the same `resolveTypeExpression` every
  other position uses, which recurses `Cardinality` wrappers for free and records
  the resolved Type in `usedBy`, so a Type named ONLY by an ascription is not
  wrongly flagged unused.
  **The ascription RESTATES the position's already-known type; it never OVERRIDES
  it.** `let x: Real = prompt("...") as String` is an Error (contradiction), not
  a coercion — checked by the same `checkValueType` a `set` already used.
  Agreement is silent, since writing the type out lets the hole read standalone.
  **The comparison is deliberately SYNTACTIC, not resolved-type**, mirroring
  A57: `constant G: Real = prompt("...") as Score` (`type Score is Real`) is
  still an Error, because RIDDL treats a declared alias as a distinct name, not a
  transparent synonym — a resolved comparison would swallow exactly the
  contradiction this rule exists to catch. `typeAscriptionName` RECURSES through
  the four `Cardinality` wrappers (discarding them rather than folding them into
  the name) and compares only the LAST path segment on both sides — both fixed
  2026-08-15 after review found false positives on `as OrderId?` and on a
  qualified restatement (`Common.OrderId`), and a false negative where two
  differently-aliased `Optional`s compared equal by `kind` alone. Last-segment
  comparison is a KNOWN, accepted limitation shared with `checkOnOtherBinding`:
  two differently-scoped types sharing a simple name compare equal here.
  **A `constant` with a `prompt` value needs no ascription at all** — its own
  type declaration supplies it, so `constant G: Real = prompt("...")` is the
  idiomatic form and `as Real` is legal but redundant. Where nothing else states
  a type (a bare `let x = prompt(...)`, a bare constructor argument) the
  ascription is the ONLY source — doing real work, but still describing what is
  already true about the hole, never coercing it.
  **The untyped-seam warning is deliberately CONSERVATIVE** (Reid, 2026-08-15):
  it fires only on an unascribed `let x = prompt("…")` with no declared type, and
  **nowhere else**. `when` is wired to `Boolean`; constructor arguments, `set`,
  `put`, `return` and `require … with` stay SILENT (BACKLOG § 1 as a decision to
  revisit, not a ruling). The evidence was a count: all 288 `prompt(` uses in
  riddl-models already carry a type (273 written unprompted; the other 15 are
  `when` conditions), so the warning's whole value is for future code and its
  whole risk is firing on correct code. **"We did not wire this position" is not
  the same fact as "the language cannot type this position", and only the second
  deserves a diagnostic.**
  **`Currency` cannot appear bare in an example** — a predefined type requiring a
  `country` argument (`Currency(USD)`), so `prompt("...") as Currency` does not
  compile, and it does NOT resolve to `Real` underneath; it is its own distinct
  `PredefinedType`. Several early A20 examples used it and are wrong.
  **BAST/JSON**: rides `FORMAT_REVISION` 18 (the bump numeric literals already
  spent), not a new bump.
  **When written, the ascription is a type NAME** (Reid, 2026-10-04, BACKLOG
  [1.26]); it stays optional. `PromptValue.typeRef: Option[TypeRef]` (trailing)
  carries the name; `typeEx` is `@deprecated` but still populated, mirroring a
  name and solely recording a retired EXPRESSION ascription (`as T*`), which is
  `value-ascription-not-a-name`. Read `ascribedType`, never `typeEx`: `passes`
  and `riddlLib` compile under `-Werror`, so a `typeEx` read FAILS the build.

## Entities, processors and stream shapes

- **Entity intentions (rc.10)** — six keywords written BEFORE `entity`, in three
  INDEPENDENT groups, mutually exclusive within a group: role (`aggregate`),
  consistency (`consistent` | `available`), persistence (`event-sourced` |
  `persistent` | `transient`). `Entity.intentions: Seq[EntityIntention]`; enum +
  companion at `AST.scala:4144`.
  **They are grammar, not options, on purpose.** They were `with { option
  event-sourced }` until 2.0, but CM §4.2 calls options advisory ("honored if
  possible"), and a hard Error keyed off advisory metadata is a category error —
  see `checkEventSourcing`. The old `option` spellings still parse, deprecated.
  `persistent` replaces the uninformative `value`.
  Two from one group is an **Error, not a parse failure**, so the message can
  name both. `event-sourced` sits in persistence because it IMPLIES persistent.
  Any order parses; the parser stores them via `EntityIntention.canonical`
  because **`Definition.equals` compares this field** — write order must never
  make two identical entities compare unequal. Prettify emits `canonicalOrder`.
  **Five event-sourcing rules are Errors** (`checkEventSourcing` in `ValidationPass`), because
  replay must reproduce the same state changes: R1 every handled command declares
  `yields`; R2 every yielded event has an `on event` clause; R3/R4 no
  `set`/`morph` outside handling one of the entity's OWN events; R5 no `system.now`/`system.random`
  read in a fold of an own event (it would differ on every replay). R1/R2 read the
  `yields` DECLARATION on the command's type, never `yield` statements in a body.
  Two migration traps: `yields` exists ONLY on the kind-first form (`command X
  yields event Y is {…}`), so type-first commands must be reshaped. (Before
  2.8.0 R3 forbade `set` in `on init` and the idiom was `on init is { yield event
  Created }` plus an `on event Created` fold. 2.8.0 made `on init` the creation
  clause and the first journal entry, so R3/R4 admit it and R5 covers it.)

- **Creation and `on entry` (2.8.0, Reid 2026-11-17).** `on init` is the
  entity's ONE creation clause, in an entity-level handler; it `morph`s into the
  state the entity starts in, chosen from its parameters. There is no initial
  state: the parser still defaults one (`EntityParser.defaultEntityInitials`) only
  when no `on init` morphs, for consumers reading `State.isInitial`, and prettify
  omits a redundant `initial`. Deprecations, kept until 3.0:
  `entity-initial-state-marker`, `entity-init-in-state`, `entity-init-no-morph`.
  `on entry is { … }` (`OnEntryClause`, BAST on-clause discriminator 8,
  `FORMAT_REVISION` 32, JSON `"entry"`) is legal only in an entity's handlers
  (a parse error elsewhere) and only in a state's INITIAL handler (else
  `entity-entry-misplaced`). It runs when a live `morph` enters the state: not at
  creation, not for `morph S -> S` (`stmt-morph-to-current-state`, Warning), not
  on replay, recovery or rehydration (`on activate` covers those). No `morph`
  inside it (`entity-entry-morphs`). `on entry` is a two-word keyword; bare
  `entry` is NOT reserved (the corpus uses it as a name).

- **Unified processor model** — every `Processor`
  (Context/Entity/Projector/Repository/Adaptor + the generic keyword) is
  port-bearing: `Inlet`/`Outlet` are in `OccursInProcessor`, and
  `WithInlets`/`WithOutlets` are mixed into the `Processor` base. Each carries
  `ascribedShape: Option[StreamletShape]` (None ⇒ derived from arity via
  `arityShape`/`effectiveShape`). Surface: `[<intention>] context <id> [as
  <shape>] is {…}`, `streamlet <id> [as <shape>] is {…}`. Old streamlet shape
  keywords are deprecated aliases; `StreamletShape.fromKeyword` canonicalizes
  synonyms (cascade→Flow, fanin→Merge, broadcast/fanout→Split). `Context` has
  `intention: Option[Intention]` (Application/External/Gateway/Service).
  Shape/intention participate in `Definition.equals`, so keep their `loc` at
  `At.empty` on every surface (parser/BAST/JSON).

- **`streamlet` is the generic keyword; `processor` is its deprecated original**
  (2026-08-31, [5.1]). Every other kind of processor names a THING — `entity`,
  `repository`, `projector`, `adaptor`, `context` — so `processor` named the
  ABSTRACTION and did not match the AST node it has always built. Both spellings
  run through ONE parser, build the identical `Streamlet`, emit
  `stream-processor-keyword` for the old one, and prettify to `streamlet`.
  **The alternation is FACTORED — one `.!` capture across both keywords, not two
  branches.** `Keywords.keyword` ends in a cut, so whichever branch matched first
  would win outright and make the other unreachable. Same hazard `bastImport` and
  `ulidAttachment` document.
  **`AST.Streamlet.format` and `RiddlFileEmitter.openDef` are the same decision
  written twice** and had to move together. Canary BOTH when changing either.
  **The AST hierarchy is untouched**: `Streamlet` is the concrete case class,
  `Processor` the port-bearing supertype. Renaming the keyword renames neither,
  and the two have been confused here before at real cost.
  **The shape-keyword deprecation's message moved with it** — it now says
  `streamlet X as flow`. Pointing an author from one deprecated keyword at
  another is worse than saying nothing.
  Corpus: **242 declarations in riddl-models, 28 in riddl-examples**, all
  mechanically fixable (`validate --fix --fix-rule stream-processor-keyword`). A
  LOOSE grep scores 455; the 213 extras are prose inside string literals — 195 of
  them `error "Unexpected message for processor X"` — and must not be edited.
  Second time in two days a keyword-that-is-also-an-English-word inflated a
  corpus count; **grep the declaration SHAPE (`^\s*processor <Id>`), never the
  bare word.**

## Cardinality ranges — `T{n,m}` (2026-11-23)

`T{n,m}` is a collection of `n` to `m` elements: an `AST.SpecificRange` beside `T?`, `T*` and
`T+`, legal wherever they are (type definitions, fields, ascriptions). Either bound may be left
open: `T{n,}` has no maximum (`max = Long.MaxValue`, the sentinel `range(,)` uses) and `T{,m}` a
minimum of 0. `T{,}` means `T*` and `T{1,}` means `T+`; both are accepted without comment.

- **The node existed for years with NO source spelling** -- AST, validation, prettify, BAST and
  JSON all carried it, the docs described `T{0,n}`, and no parser rule built one, so its `format`
  emitted text that did not parse. Reid ruled the syntax in rather than the docs out.
- **Validation** (`TypeValidation`): `min <= max` (`type-min-exceeds-max`; an exact count
  `T{3,3}` is legal, it was refused while unreachable) and a maximum of 0 is an Error
  (`type-range-max-zero`).
- **Canonical form writes a bound only when it is not open**: `T{0,5}` prettifies to `T{,5}`.
  One helper, `SpecificRange.boundsText`, feeds `format`, the prompt ascription and
  `RiddlFileEmitter`.
- **Parser**: `rangeCardinality` in `TypeParser`, an alternative of `cardinality`'s suffix with
  NO cut inside, so a `{` that is not a range backtracks. EBNF `range_cardinality`.
- **BAST**: its own tag, `TYPE_CARDINALITY_RANGE` (112), `FORMAT_REVISION` 39 -- see the BAST
  hazard in CLAUDE.md. **JSON**: `cardinality: "range"`, `min`, and `max` OMITTED when open.
- Typing was already there and is now reachable: `admitsEmpty` reads `min == 0`, a `{,m}` value
  filling a `T+` is the optional-for-required Advisory, and the collection map keeps `{n,m}`
  unfiltered and gives `{,m}` filtered.

## Values and literals

- **Numeric literals** — `NumericLiteral(loc, text)` in the `Value` and
  `Comparand` unions, accepting `[+-]? digits [. digits] [(e|E) [+-] digits]`. No
  digit separators, no radix prefixes.
  **The text is stored AS WRITTEN and that is the whole design.** `1.50`, `007`,
  `+3` and `2E+8` are not recoverable from a parsed `Long`/`BigDecimal`, so a
  parsed payload would make prettify diverge from source on first use. Same
  reasoning as `UniqueId.kindKeyword` and correlation keys. It also keeps
  `BigDecimal` off the Native and JS paths, and needs one BAST tag (value **10**,
  comparand **3**) rather than two. **JSON stores it as a `ujson.Str`, never a
  `ujson.Num`** — `ujson.Num` is a Double and would silently turn `1.50` into
  `1.5`. A JSON-identity fixed-point test cannot catch that, because a
  consistently-mangled value is still a perfect fixed point; assert the text.
  **`count > 5` now parses, REVERSING A28's deliberate narrowing.** `Comparand`
  was ref-only on purpose, "so magic-constant comparisons cannot be constructed
  at all" — reversed 2026-08-14 on the evidence that the whole 189-model corpus
  contained exactly ONE constant, so the rule had no uptake to protect (plausibly
  because naming a number meant quoting it). The intent survives as a
  StyleWarning whose population started at zero. `count > true` WAS still a
  parse error until B4 (below); it parses now and validation refuses it.
  **`Integer` is signed (any whole number), `Whole` is `>= 0` (counting),
  `Natural` is `>= 1` (ordinal, excludes zero)** — Reid, 2026-08-14. Until then
  the three had NO definition anywhere: no scaladoc, no language reference, no CM
  entry, so the check had nothing to enforce. Documented at
  `AST.scala:2518-2530`; **a check cannot enforce a rule the language never
  states.**
  **Literals are held STRICTER than references, deliberately.**
  `NumericType.isAssignmentCompatible` (`:1912`) lets ANY numeric accept any
  other and STAYS that way — `let x: Nat = someRealField` is unchanged. Only a
  literal, whose value the compiler can see, is range-checked
  (`checkNumericLiteralConformance`, and only on a `Constant`; a `ValueRef` is
  untouched). `NumericLiteralConformanceTest` pins the loose side so a later
  "tidy-up" reddens instead of silently changing behaviour far beyond literals.
  The fractional-value check is reported BEFORE the range checks — a range
  message for `1.5` would be true but useless next to "has a fractional part".
  **`Bool extends IntegerTypeExpression extends NumericType`**, so any check
  matching `IntegerTypeExpression` also catches Boolean-typed values — put an
  explicit `Bool` arm first, or a Boolean constant is told it "requires a whole
  number".
  **Never call `asLong` in a match guard.** It is `text.toLong` and the parser
  accepts unbounded digit runs, so a 20-digit literal throws
  `NumberFormatException` *inside the guard* and surfaces as `[severe] Exception
  Thrown` with no line number. Use `asBigDecimal` or test the text.

- **`Constant` holds eight kinds since B4, and prettify emits `:`**. `ConstantValue =
  LiteralString | NumericLiteral | BooleanLiteral | PromptValue |
  ArithmeticExpression | DurationLiteral | ConstantRef | ValueRef` — a narrowing of
  `Value`, defined the way `Comparand` is. Deliberately NOT the full union, which
  would admit `Call`, `Ask` and `Initiate` in a constant. The `PromptValue` arm
  is a **typed hole**: the constant declares the type and the computation is
  prose, so it needs no `as T` (A20 above). **A `ValueRef` operand must RESOLVE
  to a constant** — the parser cannot know what a bare path names, so
  `checkConstantExpression` refuses a field or `let`
  (`constant-operand-not-constant`) and holds the expression's type to the
  declaration (`constant-expression-type-mismatch`). `TypeParser.constantValue`
  is `promptValue | arithmeticExpression` narrowed by `isConstantShaped`, which is
  what refuses a comparison, `a and b`, a lookup or `self` at PARSE time.
  ResolutionPass resolves `c.value` (it resolved only the type before B4, which
  is why a constant's prompt ascription never resolved).

- **[1.27] — optional chaining and five value forms (landed 2026-11-19, all six steps).**
  Spellings and semantics are in the CM (§40.1); what follows is what the code does and why.
  **Optional chaining** is gated on `ResolutionPass.chainOptionals`, set ONLY inside
  `resolveValueRef`, so `candidatesFromTypeExpression` descends `?` for a VALUE path and still
  refuses it for every other path (`CardinalityPathDescentTest` pins the refusal). The resolved
  definition (a required `Integer` field) cannot say the path went through `?`, so the fact
  travels beside it: `ReferenceMap.markOptionalChain`/`isOptionalChain`, read by
  `valueRefTypeExpr`. `typeExprOfPath` (let and foreach-element heads) chains the same way.
  Both wrap via `optionalIfChained`, which leaves a type that already admits empty alone.
  A `type MaybeMoney is Money?` NAME has no contents, so `candidatesFromPathIdentifier` sends a
  Type whose `typEx` is `Optional` to `candidatesFromTypeExpression` while chaining.
  **New nodes** `DurationUnitsValue(unit, duration)`, `SumValue(collection, element?, by?)`,
  `OneOfValue(collection, element, predicate)`, `OtherwiseValue(value, fallback)`,
  `ConditionalValue(condition, thenValue, elseValue)`: BAST value tags 22-26 under ONE bump,
  `FORMAT_REVISION` 34 (none shipped between steps), JSON
  `durationUnits`/`sum`/`oneOf`/`otherwise`/`conditional` (`duration` and `by` joined
  `knownKeys`). **`JsonUnknownKeyVocabularyTest` derives the key list from the DTO's FIELD
  NAMES**, so a hand-written DTO's fields must BE its JSON keys: `ConditionalValueDto` has
  backticked `` `then` ``/`` `else` `` fields for that reason. `language/input/import/NotImplemented.bast`
  must be regenerated with `riddlc bastify` on every revision bump, or a language test reds.
  **Words:** `sum` and `otherwise` joined the keyword tables (`allKeywords` 179), as `count`
  is, for the tokenizer and because `ascriptionStop` consults `anyKeyword`: without it
  `empty otherwise 0` read `otherwise` as the ascribed TYPE. Identifiers are unaffected (fields
  named `count` already prove it). The unit words are in NO table; `<unit> of` is matched by a
  `NoCut` prefix, so `hours = hours of d` works.
  **Precedence is where the work was.** `otherwise` is a new top `value` level over the old
  alternation (now `valueOperand`), left-associative and loosest. That exposed that
  `booleanAtom`'s parentheses admitted only `booleanExpr`, so `(a otherwise b) + 1` could not
  be written: they take a full `value` now. `sum … by` takes `multiplicative`, so it is open on
  its right to `*`/`/` (`SumValue.isOpenRight`); `one of`'s predicate is a full boolean
  expression and `otherwise` is loosest, so both are open to EVERY operator
  (`CollectionValues.alwaysParenthesized`), which the comparison, logical, `not` and arithmetic
  `format`s consult through `CollectionValues.operand`, and the emitter through `emitOperand`.
  Keep those in step by hand; `ValueFormsRoundTripTest` compares TREES (locations erased by
  its `sig`), which is what catches a missing parenthesis.
  **B5's `CollectionPredicate` has the same open right edge and NO parentheses** — not fixed:
  `(all of xs as e where p) and q`, carried by BAST or JSON, prettifies to text that re-parses
  with `q` inside the predicate (BACKLOG [1.31]).
  Typing: units `Integer` (`Integer?` of a `Duration?`); sum via `summableResult` (Natural to
  Whole, a range by its lower bound, numerics/Duration/Currency as written, else
  `value-sum-not-summable`); one-of the element type made optional; otherwise
  `otherwiseResultType` (strips one `?`, keeps it when the fallback may be empty, keeps a
  collection). A non-collection operand reuses `value-not-a-collection` through
  `validateOverCollection`, not a per-form id.
  **Conditional value**: an atom (closed by `when`/`end`, never parenthesized); the condition
  is `booleanExprOnly | promptValue | valueRef`, i.e. the statement's forms minus the
  deprecated bare string; the type is `joinBranchTypes` (numerics via `combineArithmetic(Add)`,
  else assignable both ways, `value-conditional-branch-mismatch`), a bare `empty` branch giving
  the other branch's type made optional; A12 counts the MAX of the branches.
  **Type operands with `operandTypeExpr`, not `valueTypeExpr`**: the latter has no arm for a
  bare numeric literal, so `then 1 else 0` was untyped and `maybeN otherwise "x"` passed in
  silence. Branches, the `otherwise` fallback and `sum … by` use `operandTypeExpr`, and a
  LITERAL fallback goes through `checkLiteralConformance`/`checkNumericLiteralConformance`
  like every other typed position (numeric assignability is deliberately loose, so
  `checkAssignable` alone passes `1.5` for an `Integer`).

- **B5 — collection predicates, filter, count and membership (landed 2026-09-23).**
  `CollectionPredicate(quantifier, collection, element, predicate)` and `MembershipValue`
  extend **`BooleanExpression`**, not bare `RiddlValue` — a `when`/`require`/invariant condition
  filters the ladder's result to that trait (`booleanExprOnly`), so a plain value is rejected at
  PARSE (which is also why `when <filter> then` does not parse, deliberately).
  `CollectionFilter` and `CountValue` are plain values. Keywords `count` and `none` added
  (`allKeywords` 177); `contains` already existed.
  **Three parser facts, each found by a failing test:** the quantifier must be tried in `value`
  BEFORE `emptyValue`, because `none` is `empty`'s synonym and `emptyValue` CUTS on it; every
  keyword-led form is `NoCut` on its keyword pair (24 corpus fields are named `count`); and
  `count of` takes an **atom**, not an `additive` — with `additive` it swallowed the rest of an
  arithmetic expression (`count of xs + 1` meant `count of (xs + 1)`).
  **`format` parenthesizes an INFIX operand** (`AST.CollectionValues.needsParens`, copied by
  `RiddlFileEmitter.emitCollectionOperand`): without it `count of (xs as i where p) > 0`
  re-parsed as `count of xs as i where (p > 0)` — the same TEXT, a different tree, and a
  round-trip test that compares only text passes while the trees diverge. The suite compares
  trees.
  Typing: `validateOverCollection` requires `isCollectionType`, binds the element into
  `elements` for the predicate only, and requires the predicate boolean; a count is `Whole`; a
  filter is its collection's type; membership type-checks against `collectionElementType`.
  BAST value tags 18-21, `FORMAT_REVISION` 30. **`map` is out by ruling** — a lambda is general
  computation; see the CM.

- **B2 — repository storage statements and the `query` value (landed 2026-09-22).**
  `StoreStatement`/`UpsertStatement`/`UpdateStatement`/`DeleteStatement` (repository-only, gated
  in the PARSER like `put`/`return` with `Fail.opaque`), and `QueryValue(table, one, where)` as
  the eighteenth `Value`. `TableRef(loc, schema: PathIdentifier, table: Identifier)` is a
  RiddlValue, not a `Reference[?]` — a data entry is an `Identifier` key in `Schema.data`, not a
  Definition, so there is nothing for the refMap to hold. Keywords `store`, `upsert`, `update`,
  `delete` (`allKeywords` 175, none a definition keyword).
  **The schema is found STRUCTURALLY** (`schemaOf`: the enclosing `Repository`'s own schemas,
  matched by the path's last segment; bare = its single schema) — a refMap lookup finds nothing,
  because ResolutionPass records no Schema. A repository statement addresses its own storage,
  so this is the rule, not a shortcut.
  **The row scope** is `foreach`'s mechanism: `rowScope(table)` builds `Map[name,
  TypeExpression]` from the stored record's fields and is passed through `elements`, so
  `valueRefTypeExpr` consults it before lets and the refMap and a row field SHADOWS a same-named
  message field. A bad row name in a comparison reports `value-comparand-unresolved` (the
  comparand route), not `value-ref-unresolved`.
  **`checkUpdateAssignment` uses `operandTypeExpr`, not `valueTypeExpr`** — the latter has no arm
  for a bare numeric literal by design (B4), so `set size = 5` would have gone unchecked.
  **Parser hazard**: `queryValue` sits BEFORE `constructor` in `value` and is
  `NoCut(Keywords.query ~ Keywords.one.!.?) ~ tableRef ~ !Punctuation.roundOpen` — the `NoCut`
  neutralises the keyword cut and the lookahead hands `query Q(args)` back to `constructor`.
  **BAST trap, cost one red run**: a `TableRef` writes ONE path (schema ++ table), because
  `writePathIdentifierInline` emits count=0 for an EMPTY path and the reader takes 0 as
  "interned, read an index" — an empty component list is indistinguishable from an interned one
  on that wire. Sub-kinds 25-28, value tag 17, `FORMAT_REVISION` 29.

- **B3 — schema `key on field F` and `of X as R with history` (landed 2026-09-21).**
  `Schema` gained `keys: Seq[FieldRef]` and `history: Seq[Identifier]` as TRAILING defaulted
  fields AFTER `metadata`, so every positional construction (`RepositoryTest`, the BAST
  reader, `JsonAstBuilder`) kept compiling; `history` is a name list beside `data` because
  `data` is an unordered map with a bare `TypeRef` value. Keywords `key` and `history`
  (`allKeywords` 171), not definition keywords. The schema rule stays strictly ordered:
  `data+ link* key* index*`. **The data line's `NoCut(with ~ history)` is load-bearing**:
  `Keywords.with` cuts, and the schema's own `with { … }` follows the last data line, so
  without it `with {` fails inside the option instead of backtracking to `withMetaData`.
  Validation: a key must name a field of a STORED record (`repo-schema-key-not-stored-field`,
  membership by `eq` through `aggregateFieldsOf`); a keyed schema satisfies
  `repo-queried-without-index`; keys ARE resolved in ResolutionPass (population zero) while
  `links`/`indices` stay unresolved as that arm's comment rules. BAST: two sequences after the
  indices, `FORMAT_REVISION` 28. JSON: `keys`, `history` on `SchemaDto`. Prettify: `with
  history` on the data line, `key on` lines between links and indices.

- **B7 — the `log` statement (landed 2026-09-21).** `LogStatement(loc, value: Value)`,
  keyword `log` (registered in `allKeywords` and `statementStart`; NOT a definition keyword,
  so a field named `log` stays legal). `log <value>` for any value. Deterministic, not state
  (not an A23 effect; legal in an event-sourced `on init`), not a message (settles nothing,
  needs no outlet), legal everywhere including a Function body; counts as EXECUTABLE in
  `classifyHandlers`. BAST sub-kind 24, `FORMAT_REVISION` 27; JSON `"kind": "log"`; find kind
  `log-statement`; prettify `log ` + `emitValue`. Sites: the compiler enumerates the three
  exhaustive `Statement` matches (`ResolutionPass.resolveStatement`,
  `ValidationPass.validateStatement`, `classifyHandlers`); the catch-alls that needed a hand
  (`statementValues`, `valueReferencedDefs`, `checkStatementScopes`, `Finder.fieldChildren`,
  the emitter) are the same list `append` needed. No `audit` synonym, deliberately.

- **B4 — arithmetic, duration literals, comparison operands as values (Reid,
  2026-09-18 ruling; landed 2026-09-21).** Nodes: `ArithmeticExpression(loc, op,
  left: Value, right: Value)` with `enum ArithmeticOperator` (`+ - * /`, nothing
  else — power, roots and math functions stay `prompt`), `DurationLiteral(loc,
  amount: NumericLiteral, unit: String)` (`30 days`, `1.50 hours`; unit words are
  the singular/plural English names, `DurationLiteral.units`), and `ConstantRef`
  promoted into `Value`. **`ComparisonExpression.left/right` are `Value` now**
  (binary-compatible: both unions erase to `RiddlValue`); `Comparand` types ONLY
  `ComparisonPattern`, and its family (`resolveComparand`, `serializeComparand`,
  `buildComparand`, `writeComparand`/`readComparand`, `validateComparand`,
  `comparandCategory`) serves match patterns, plus — deliberately — the
  comparand-SHAPED operands of an expression through `validateComparisonOperand`/
  `operandCategory`, so the constant-naming message and the literal style warning
  survived unchanged.
  **Parser ladder** (`StatementParser`): `or < and < not < comparison < additive
  < multiplicative < atom`; `comparison = additive ~ (op ~/ additive).?`;
  arithmetic operators are NON-cutting (an alternation and `booleanExprOnly`'s
  filter must backtrack out of the ladder); `arithAtom = durationLiteral |
  NoCut(literalString) | constantRef | numericLiteral | booleanAtom`. **The
  `NoCut` is load-bearing**: `literalString` cuts after its opening quote, and
  `when "prose"` reaches the ladder first, fails the `booleanExprOnly` filter and
  must fall back to the deprecated-string arm. `value` lost its leading
  `literalString` and trailing `numericLiteral` branches — both are atoms now and
  come back bare when no operator follows. `/` is `"/" ~~ !"/"` so a comment is
  never eaten. **Trap:** identifiers may contain `-`, so `a-3` is ONE name; write
  `a - 3`.
  **Typing** (`ValidationPass`): every expression has a REAL `TypeExpression` —
  `valueTypeExpr` answers `Bool` for any `BooleanExpression` (it answered None
  before, so `let b = a > 3` was untyped), `Duration` for a duration literal, the
  constant's type for `ConstantRef`, and `arithmeticResultType` for arithmetic.
  `operandTypeExpr` adds the one arm `valueTypeExpr` deliberately lacks: a bare
  numeric literal typed as the smallest type its text admits (`5` Natural, `0`
  Whole, `-3` Integer, `1.5` Real). `combineArithmetic` is the table: numeric ∘
  numeric joins on `Natural < Whole < Integer < Real < Number` (Range by its
  bounds; Decimal∘Decimal Decimal else Number; Current∘Current Current else
  Number; `-` on Natural/Whole/Range → Integer; `/` on Natural → Whole; **Integer
  / Integer is Integer, truncating**); `String + String`; timestamp ± Duration;
  Duration + timestamp; timestamp − timestamp → Duration; Duration ± Duration;
  Duration ×/÷ number. Off the table → `value-arithmetic-operand-mismatch`, whose
  message names both operand types (the typing test reads the lattice off it).
  `typeExprCategory` gained `"timestamp"` and `"duration"`, and ordering accepts
  them — `t < system.now` was silently unchecked before. `valueCategory` now
  classifies `operandTypeExpr`'s answer (a superset of `valueType`'s).
  **Prettify**: `emitArithmeticOperand` is `ArithmeticExpression.format`'s private
  `paren` rule written a second time (lower precedence, or same precedence on the
  RIGHT of `-`/`/`, or a logical/comparison operand) — keep them in step by hand.
  `emitValue` routes a comparison's operands through itself now.
  **BAST revision 26**: value tags 14 (arithmetic: op byte, two values), 15
  (duration: amount location + text, unit), 16 (`ConstantRef`: inline path); the
  comparison sub-tag 1's operands are written with `writeValue` (were
  `writeComparand`), which is why the bump is needed even for a file with no new
  node. **JSON**: `"value": "arithmetic"` / `"duration"` (`amount` is a string);
  `buildValue`'s `ConstantRefDto` arm now builds a `ConstantRef` — it DEGRADED to
  a `ValueRef` before ("only valid as a comparand") and formatted the same.
  **Scope answers** (Reid, 2026-09-21): `system.now` is the only spelling of the
  current instant (no bare `now`); the `on quiescence` window and `times out
  after` keep their string duration (BACKLOG item for widening them).
  **There was never any parser work for the separator.** `CommonParser.is` (`:38`)
  is `StringIn("is","are",":","=").?` and has always accepted the colon, and
  omission. All spellings are legal, none warns, and prettify emits `: `.
  **The quoted numeric/boolean form is CONSUMED by the parser**, not merely
  deprecated — that is what makes its `autoFixable = true` honest and the round
  trip converge, exactly as `ConnectorOptionToIntention` does. A deprecation
  claiming `autoFixable` while prettify re-emits the old spelling is a lie a
  migration tool will act on.

- **`empty` — the minimum-cardinality inhabitant of a type (rc.23+).**
  `EmptyValue(loc, typeEx, typeRef)` — `typeRef: Option[TypeRef]` since 2.4.0,
  with `typeEx` deprecated and mirrored (see "Every value is typed" below).
  **`none` is a SYNONYM
  producing the identical node** — no flag records the spelling, the same choice
  `not`/`!` made, and prettify converges `none` to `empty`.
  **The rule is minimum cardinality ZERO**: legal for `T?`, `T*`, `T{0,n}`; an
  Error for `T+`, `T{1,n}` and a bare `T`. That one rule is why ONE literal
  covers both the absent optional and the empty collection — same inhabitant,
  different upper bounds — and it makes `admitsEmpty` total over the four
  `Cardinality` wrappers instead of special-casing two.
  **Every value is typed, by a type NAME** (Reid, 2026-10-04..06, BACKLOG
  [1.26]; CM §0.3 ruling 6). A bare `empty` takes the type of its POSITION, and
  since 2.4.0 EVERY position that supplies one checks it through ONE helper,
  `checkEmptyFits`, against the type AS DECLARED (so an inline `note:
  String(1,20)?` is checkable — the old "resolves only NAMED types" limit is
  gone): `set`, `append`/`remove`, `let` (named or predefined), constructor,
  call, `initiate` and `terminate` arguments (all through
  `checkArgumentTypes`), `put`, `return`, `require … with`, `store`/`upsert`,
  `update … set`, and a comparison operand (the opposite operand's type). An
  unresolvable position type is UNKNOWN and silent. **A `constant` is not a
  position** — its value is narrowed at parse time and `empty` is not admitted.
  Where nothing supplies a type, `empty T` is required (`value-empty-untyped`),
  and `T` is a NAME: `empty String?` is `value-ascription-not-a-name`. An
  ascription must be SYNTACTICALLY the position's declared type
  (`value-empty-ascription-contradicts`), so an inline-typed field takes only a
  bare `empty`. `admitsEmpty` reads THROUGH names (`aliasFreeTypeExpr`); so does
  the projection's `acceptsEmpty`/`cardinality` (`ProjectionPass.aliasFree`).
  **Two traps, both worth re-reading before adding a `Value` arm:**
  1. **The four throw-terminated walks are INVISIBLE to `-Werror`**
     (`countValueFailPoints`, `stateReadsIn`, `initiatesIn`, `asksIn`) — the
     terminal `throw` that enforces totality is itself what makes the match
     exhaustive, exactly as Total Dispatch warns. `-Werror` found three sites;
     the fourth threw at RUN time and aborted `checkStatementScopes` before the
     new checks could run. **Grep for `has no arm for` and add an arm to each.**
  2. **An optional trailing TypeExpression SWALLOWS THE NEXT STATEMENT.** An
     aliased type is a bare path and RIDDL statements are whitespace-separated
     with no terminator, so `set x to empty` followed by `set y to …` parsed the
     second statement as the first's ascription. **The original guard was a
     LIST of statement-leading words, and it was not complete**: `where`,
     `to` and `in` follow values too, so `update T set f = empty where …`,
     `put empty to …` and `store empty in …` all failed (riddl-generator,
     2026-10-03). Since 2.4.0 the guard is by CATEGORY (`ascriptionStop`): a
     statement start, a readability word (`anyReadability` — `to`/`in`/`at`/
     `as`/`of`/`with` are NOT in `Keyword.allKeywords`), or any reserved word
     except one that can begin a type expression (`typeExpressionStart`), so
     the retired expression forms still parse for validation to report. The
     EBNF carries the same rule (`ascription_stop`, `reserved_word`,
     `readability_word`, `type_expression_start`), and
     `EbnfReservedWordsTest` compares its lists with the Scala ones.
  BAST tag **12** at `FORMAT_REVISION` **21**; JSON `{"value":"empty"}` with an
  optional `type`. **`typeRef` is NOT on either wire**: it is fully determined
  by a name ascription, so the BAST and JSON readers rebuild it through
  `EmptyValue.ascribed` / `PromptValue.ascribed` — the parser's own
  constructors — and the writers emit `ascribedType`. No revision bump, and
  pre-2.4.0 files load to the AST the parser builds. `empty` is also an
  arithmetic atom (`x == empty`), after `collectionPredicate` and before the
  bare-path atom, wrapped in `NoCut`.

- **`not` and `!` are SYNONYMOUS everywhere, as the inverse of a boolean
  expression** (ruled 2026-08-14, shipped 2026-08-15). `!` is legal in every
  position `not` is, and both build the IDENTICAL `NotExpression` node — there is
  no spelling flag anywhere, so two ASTs meaning the same thing can never compare
  unequal. `not` is prefix and recurses (`not not a` / `!!a`), and both work
  wherever a boolean expression does: `when`, `require`, `let`, parenthesised,
  and applied before a comparison. (This OVERRODE a 2026-08-13 ruling that `!`
  was a legacy spelling accepted ONLY as `when !<bare-identifier>` and "will not
  be extended" — that reasoning is retired, not merely superseded; do not restore
  it.)
  **The grammar rule is `("not" | "!") not_expression`**, replacing the old
  `when_condition`-only special case entirely (EBNF `not_expression`); the parser
  guards the `!=` case with `"!" ~~ !"="` (fastparse negative lookahead, no regex
  — unavailable on Scala Native).
  **Prettify converges `!` to `not`** — the same precedent as `A | B`
  prettifying to `one of { A or B }` — pinned by `BangNotRoundTripTest`; a `!=`
  comparison is untouched, being a comparison operator rather than a negation.
  BAST and JSON both carry the change at `FORMAT_REVISION` 18
  (`WhenStatement.negated` deleted entirely — there was never a second node kind
  to reconcile). Corpus fixture `language/input/bang-not-synonymy.riddl` exercises
  every position plus the `!=` guard, and moved the TatSu baseline from 108/131
  to 109/132. Corpus A/B showed **zero movement**: riddl-models + riddl-examples
  have no `!` uses, 597 `not` uses, and no `!=` uses either.

## Calendar schedules and calendar periods ([1.32], 2026-11-20)

Reid's rulings: two spellings (prose canonical, `cron "…"` escape hatch), zone optional with
**UTC** default, a day a month lacks is **skipped** (with an Advisory pointing at `on last day`),
and calendar arithmetic in the same pass. CM §18.1, §20.7, §40.1 record the semantics.

**Syntax.** The operand of `every`, in `on every` and in `send … every`, is
`every_operand = calendar_schedule | cron_schedule | value` (EBNF):

```
on every month on day 1 at 09:00 in "America/Toronto" is { … }
on every month on last day | on the third wednesday | on the last friday
on every 3 months on day 1                      // interval
on every year on march 31 at 17:00 | on the first monday of september
on every day | weekday | monday, wednesday and friday | saturday and sunday
on every cron "*/5 * * * *" in "UTC"
let next = r.from + 1 month                     // calendar period
```

`at HH:MM[:SS]` defaults to midnight; `the` is REQUIRED in the ordinal forms (the plan's sketch
omitted it in the yearly form). Ordinals are `first`..`fourth` and `last`.

**Precedence — the part to remember.** A WHOLE schedule wins over a same-named value: `every
day` is daily even beside a constant named `day`. Words that are not a whole schedule fall back to
`value` exactly as before, so `every month` with a constant `month` is that constant (a month
cadence needs its `on …` anchor), and `cron` alone likewise. In arithmetic a NUMBER is required,
so a bare `month`/`year` is still a reference. None of the words is reserved. Tests pin all three.

**AST** (`AST.scala`, all three in the `Value` union, which is now 30 members):
`CalendarSchedule(loc, cadence, at: Option[String], zone: Option[LiteralString])` with
`CalendarSchedule.Cadence` = `Daily | Weekdays | OnWeekdays(days) | Monthly(interval, unit,
MonthAnchor) | Yearly(interval, unit, YearAnchor)`; `MonthAnchor` = `DayOfMonth | LastDayOfMonth |
NthWeekdayOfMonth`; `YearAnchor` = `OnDate(month, day) | NthWeekdayOf(ordinal, weekday, month)`. Words and numbers
are stored AS WRITTEN (strings). `CronSchedule(loc, expression: LiteralString, zone)`.
`CalendarPeriodLiteral(loc, amount: NumericLiteral, unit)`, shaped like `DurationLiteral`.
`Recurrence.period` and `OnEveryClause.period` stayed `Value`, so no field changed and MiMa needed
no shim.

**BAST.** Value tags 27 (calendar schedule: cadence byte + payload, optional time, optional zone),
28 (cron), 29 (calendar period, shaped like tag 15). `FORMAT_REVISION` 36 added 27/28, 37 added 29.
Each bump made the committed `language/input/import/NotImplemented.bast` unreadable; it was
regenerated (only the revision byte changed). **The value writer has no catch-all and `language`
compiles `--no-warnings`**, so a missing arm is a runtime `MatchError`, never a compile error.

**JSON** (`JSON_COVERAGE.md`): `{"value":"calendar","cadence":…}` flat, with
`weekdays`/`interval`/`unit`/`anchor`/`day`/`ordinal`/`weekday`/`month`/`at`/`zone` as needed;
`{"value":"cron","expression":…,"zone"?:…}`; `{"value":"calendarPeriod","amount":…,"unit":…}`.
JSON landed with the parser (step 1), not with BAST: riddlLib's fixture sweep carries every
`**/input/**` fixture through JSON, so the new fixture was red without it.

**Validation** (`checkRecurrencePeriod` accepts both schedules). Errors:
`value-schedule-day-out-of-range`, `value-schedule-date-never-exists` (`february 30`, `april 31`),
`value-schedule-interval-not-positive`, `value-schedule-duplicate-weekday`,
`value-schedule-time-out-of-range` (the lexer admits hours 24–29, so this is validation's),
`value-cron-malformed` (five fields; `*`, numbers, ranges, steps, lists, `L`, `n#k`, range-checked;
not a full cron parser), `value-time-zone-malformed`. Advisory: `value-schedule-day-skips-months`
(`on day 29..31`, `february 29`); its suggestion only shows with `provideTips`. **The zone is
checked against a BUNDLED table of IANA ids** (`IanaZoneIds`, ~600 names, no rules), plus `Z` and
`±HH:MM`; case-sensitive like `ZoneId.of`, with the right spelling suggested on a case-only miss.
Not a tzdb lookup: `scala-java-time` ships no tz data on JS/Native, so a lookup would make the
platforms disagree. It was a SHAPE check until 2026-11-20, which let `"Mars/Olympus"` and
`"America/Chicgo"` through (riddl-models). `IanaZoneIdsDriftTest` (JVM) fails when the JDK knows a
zone the table lacks -- regenerate from `ZoneId.getAvailableZoneIds`, never by hand.

**Calendar arithmetic** (`combineArithmetic`): `Date|DateTime|ZonedDateTime|TimeStamp ± period`
and `period + date` keep the date's type; everything else is `value-arithmetic-operand-mismatch`.
The literal has NO type of its own (`valueTypeExpr` gives none), so it can never fill a Duration;
`every 1 month` draws the recurrence's not-a-Duration error once. Month-end clamps (CM §40.1).
Constants were not widened. Tests: `CalendarScheduleRoundTripTest`,
`CalendarScheduleJsonRoundTripTest`, `CalendarScheduleValidationTest`,
`CalendarPeriodArithmeticTest`; fixture `language/input/calendar-schedules.riddl`.

## The collection map — `each of … yielding` (2026-11-21)

`each of <coll> as <e> [where <pred>] yielding <value>`: the collection of `<value>` per
element, for the elements the filter admits. Reid REVERSED B5's 2026-09-22 "no `map`" ruling
and chose the GENERAL form, so the projection is any value (a record constructor is the
motivating case: reactive-bbq builds kitchen tickets from an order's food lines). The CM (§40,
B5 section) carries the lowering and the old ruling as history.

- **AST** `CollectionMap(loc, collection, element, filter: Option[Value], projection)`, the 31st
  `Value`. **BAST value tag 30, `FORMAT_REVISION` 38**: collection, inline element identifier,
  a filter-presence byte (as `SumValue`'s), projection. **JSON** `"value": "map"`, with
  `filter` written only when present.
- **Words:** neither `each` nor `yielding` is reserved or in the keyword tables. `each` is
  matched by a `NoCut` `each of` prefix (as `sum of`), so a field named `each` still works (the
  fixture has one). `yielding` is added to `ascriptionStop` DIRECTLY, by name, rather than by
  joining `anyKeyword`. Otherwise `where x == empty yielding v` reads `yielding` as `empty`'s
  ascribed type, the trap `otherwise` hit in [1.27].
- **Precedence:** the collection is an atom (as `one of`); the filter is `booleanExpr`, which
  stops before `otherwise`, so an `otherwise` filter is parenthesized
  (`CollectionMap.filterNeedsParens`); the projection is a FULL `value`, so the form is open on
  its right to EVERY operator (`CollectionValues.alwaysParenthesized`) **and to `otherwise` on
  both sides**. `OtherwiseValue.format` and the emitter's copy parenthesize a map left or right
  operand. Without that, `(a otherwise map) otherwise d` prettifies to text whose last
  `otherwise` the projection absorbs. That is the same text with a different tree, and
  `CollectionMapRoundTripTest` compares trees.
- **Typing** (`collectionMapResultType`): `U` is `operandTypeExpr` of the projection under
  `mapScope` (the element bound to the collection's element type, or `Anything` when that is
  untypable). Unfiltered, `T+` gives `U+`, `T{n,m}` gives `U{n,m}`, and anything else gives `U*`.
  Filtered, the minimum is 0. Into a `T+` that is the EXISTING `value-optional-for-required`
  Advisory: no new rule. `valueType` (the named-Type view) answers `None`.
- **Validation:** `validateOverCollection` (with `cm.filter` as the predicate, so
  `value-not-a-collection` and the boolean-operand check come for free), then the projection
  under `mapScope`. No map-specific rule; effects in the projection are judged by the six walks,
  which recurse into all three parts.

## Collection value forms — `appending` / `removing` (2026-11-30)

`appending x to xs` · `removing x from xs` · `removing from xs where k == v`: `xs` with `x`
added, `xs` without EVERY element equal to `x`, `xs` without every element whose field `k`
equals `v`. VALUES, not statements: `xs` is unchanged and the result is a new collection of the
same element type. Reid ruled them in 2026-11-25 (riddl-models' supply-chain fold, which had to
build a `Receipt+` as "the receipts so far plus this one"); spec
`docs/superpowers/specs/2026-11-25-collection-value-forms-design.md`, CM §40.

- **Spelling.** The words mirror the `append`/`remove` STATEMENTS and the participle marks a
  value. Method calls (`xs.append(x)`, the requester's spelling) were declined: a value path
  followed by `.name(…)` collides with record methods. Reading a mapping stays `m at k`, which
  already existed; there is no `lookup`/`get` form.
- **Words.** Neither `appending` nor `removing` is reserved. The parser defers its first cut
  past the leading word (to `to` for appending, `where` for keyed removing, `from` for by-value
  removing), so a field named `appending` or `removing` still backtracks to a reference. The
  keyed `removing` is tried first, as in the statement: `from` is reserved and cannot begin an
  element. EBNF `appending_value` / `removing_value`.
- **Precedence.** Each form is open on its right, so as the operand of ANY operator, and on
  either side of an `otherwise`, it is parenthesized (`CollectionValues.alwaysParenthesized`).
  `format` and `RiddlFileEmitter` carry that rule twice; `CollectionValueFormsRoundTripTest`
  compares TREES, not text.
- **AST.** `AppendingValue(loc, element, collection)` and `RemovingValue(loc, collection, value,
  key: Option[Identifier])`, in `Value` and `NonDefinitionValues`, with explicit arms in
  `Finder.fieldChildren`, `ResolutionPass`, `UseCaseWitnessPass`, the six `ValidationPass` walks
  and `emitValue`.
- **BAST.** Value tag **31** (`AppendingValue`: loc, element, collection) and **32**
  (`RemovingValue`: loc, collection, value, key-presence byte, inline key identifier);
  **`FORMAT_REVISION` 40**. `language/input/import/NotImplemented.bast` was regenerated (one
  byte, the revision).
- **JSON.** `{"value":"appending","element":…,"collection":…}` and
  `{"value":"removing","collection":…,"element":…,"key"?:…}`. The removing operand is keyed
  `element` because `value` is the tag key; `key` is written only for the keyed form. Two
  `JSON_COVERAGE.md` rows.
- **Typing** (`appendedResultType`/`removedResultType`, read through names). The source must be
  `T*`, `T+` or `T{n,m}` (`isEditableCollection`, narrowed 2026-12-05 after the final review
  found sets, sequences, graphs, tables and replicas admitted): `T?` is not a collection
  (`value-not-a-collection`, via `validateOverCollection`, reported once); a Mapping is refused
  with a message pointing to `m at k`; every other collection kind is refused, same id, saying
  only `T*`/`T+`/`T{n,m}` can be edited. The two result-type functions THROW on anything else.
  A bare `empty` source is `value-empty-untyped` — the source position supplies no type, and
  typing it from the element would be inference from usage — so "no elements yet" is
  `empty T` with `T` a collection type name. The element must be assignable to `T`; a keyed
  removing must name a field of the element record (`stmt-collection-key-not-a-field`, the
  statement's message shape) and its value must fit that field. Element and key-value LITERALS
  go through the literal judges like every other typed position (`checkEditedValueFits`), an
  `empty` element or key value through `checkEmptyFits` (`value-empty-not-allowed`), and an
  optional APPENDED element draws the optional-for-required Advisory. Result cardinality: **appending** `T*`/`T+` →
  `T+`, `T{n,m}` → `T{max(n,1), m+1}` (an open maximum stays open) — which is what lets a
  `Receipt*` partial fill a `Receipt+` field; **removing**, both forms, `T*`/`T+` → `T*`,
  `T{n,m}` → `T{0,m}`. A source that is not an editable collection gives NO type, so the
  source's report is not repeated at the position the form fills.
- **`value-element-for-collection` (Error).** A bare element where a collection is expected (a
  `Receipt` into a `Receipt+`) used to validate clean, because `checkAssignable` compares
  `underlyingTypeExpr`, which strips cardinality. `checkElementForCollection` (beside
  `checkOptionalIntoRequired`) runs at constructor/call/`create`/`terminate` arguments, `put`,
  `return`'s type-expression fallback and a `set` of an INLINE-typed field. A named-alias
  `set`/`let`/`return` is already refused by identity, so it is not called there. Silent for
  `empty`, `prompt(…)`, a value already a collection, a Mapping, and an element of the wrong
  type (left to `value-type-mismatch`). The suggestion names `appending x to <collection>` and
  `appending x to empty <CollectionType>`. One mistake, one message (2026-12-05): when it fires,
  the optional-for-required Advisory is not added; and a constructor/call/`create`/`terminate`
  argument whose field is typed by a collection NAME is refused by the identity check
  (`value-argument-type-mismatch`) alone, the precedence `set` and `return` already had.
- **Declined.** `let c: type Receipt+` — a `let`'s type is already a type NAME (CM §0.3 rule 6,
  [1.26]); write `type Receipts is Receipt+`. `append`/`remove` statements on a `let` local — a
  `let` is a binding, not a variable, and the value forms make mutation unnecessary.
- Fixture `language/input/collection-value-forms.riddl` (TatSu `✓`); suites
  `CollectionValueFormsRoundTripTest`, `CollectionValueFormsTest`, `CollectionValueFormsJsonTest`.

## Collection statements — `append` / `remove` (2026-09-14)

**Syntax.** `append <value> to field F` · `remove <value> from field F` ·
`remove from field F where <key> == <value>`. `append`, `remove` and `where` were already
reserved keywords, so taking them cost no model anything. The parser tries `from` first after
`remove` — a `value` can never begin with a reserved word — so the two forms need no lookahead.
`statement_start` (one category of the guard on `empty`'s optional trailing type) lists both.

**Why.** Rule 3 (`entity-event-sourced-prose-folds`) drained riddl-models from 111 prose folds
to 14; every one of the 14 was an append, a remove or arithmetic. Arithmetic then stayed a
`prompt` (2026-08-23 ruling) and `set field F to prompt(…)` is *derived* for rule 3; the other
two got syntax — and a week later arithmetic did too (B4, 2026-09-21), the prompt form staying
derived as the legacy spelling. Reid chose the keyed `remove` because the corpus's `ItemRemoved` folds carry an id while
the collection holds records.

**AST.** `sealed trait CollectionStatement extends Statement { field: FieldRef; value: Value }`
with `AppendStatement(loc, value, field)` and `RemoveStatement(loc, field, value, key:
Option[Identifier] = None)` — `key` trailing and defaulted for `@JSExportTopLevel`. The trait is
what lets every "is it an effect / executable / a mutation" match take ONE arm
(`isEffectStatement`, `mutationKeyword`, `classifyHandlers`, `StatsPass`, `ProjectionPass`, …);
only the parser, emitter, BAST, JSON and `checkCollectionTarget` tell the two apart.

**Semantics (CM §20).** `append` adds at the END; `remove <v>` removes EVERY equal element; the
keyed form every element whose field `key` equals the value. Local state transformations exactly
like `set`: A23 effects, A26-banned in a function (`setStatements` — the keyword-level ban,
never `keywordAlt ~/ Fail | base`), R3/R4-bound in an event-sourced entity, legal only where
`set` is (`checkWriteScope`, which `checkSetScope` now delegates to). Removing the last element
of a `+` collection is a runtime refusal, not statically decidable.

**Validation.** `checkCollectionTarget`: the field's type must be a collection as the existing
`collectionElementType` (the `at`-lookup helper, which follows aliases) defines one — `Optional`
is NOT one — else `stmt-collection-field-not-collection`; a keyed remove's key must be a field of
the element record, else `stmt-collection-key-not-a-field`. The value is typed in
`checkStatementScopes` against the element type (or the key field's type) through the same
`checkValueType` a `set` uses, so a mismatch draws `value-type-mismatch` and a predefined element
type is unchecked, as for `set`. Fold shape: *derived*.

**Surfaces.** Prettify: two `emitStatement` arms routing the value through `emitValue` (A20).
BAST: sub-kinds **22** (append: value, fieldRef) and **23** (remove: fieldRef, value, has-key
byte, inline identifier) — two tags, one per wire shape; **`FORMAT_REVISION` 25**; the committed
`language/input/import/NotImplemented.bast` had to be regenerated (`riddlc bastify`). JSON:
`{"kind":"append","value":…,"field":…}` / `{"kind":"remove","field":…,"value":…,"key"?:…}`,
`key` in `knownKeys`, two `JSON_COVERAGE.md` rows. `Finder.fieldChildren` yields the value.
Fixture `language/input/collection-statements.riddl` (TatSu `✓`).

**Trap.** Three BAST suites pinned `FORMAT_REVISION` EXACTLY (`mustBe 24`) with names that
already lagged ("should be 23"); every bump reddened them for nothing. Floored to `>= 23`, the
form the other BAST suites use: a suite proves ITS feature's bump happened, not the current
number.

## Messaging statements

- **`tell` addresses an INSTANCE as well as a named processor (rc.21+).**
  `TellStatement.target` is `ProcessorRef | Value`: keyword-led means a static
  processor, a bare path or `self.id` means a value typed `Id(...)` naming WHICH
  INSTANCE. Told apart by the leading keyword, exactly as `forward` is; `Value`
  excludes `ProcessorRef`, so the union is disjoint.
  **The instance is NEVER resolved and nothing needs it** (Reid, 2026-08-22:
  *"You CANNOT know the specific instance at validation time, but fortunately you
  don't need to."*). Every question asked of a tell target is answered by the
  processor KIND the `Id` names. `TellTarget.processorOf` is the one place that
  answers it: `self` by a LEXICAL parent walk with no lookup, a reference by the
  one refMap lookup the static case already makes.
  **This is why an earlier "it needs a new resolution-output map" analysis was
  WRONG** — it assumed resolving a value target required `ValidationPass`'s
  general value-typing machinery. Reuse of a general helper is not the same fact
  as a capability being unavailable; check which one you have.
  **`checkTellAddressing` is SKIPPED for a value target, and that is the
  feature.** It exists to recover the address structurally from a message field
  typed `Id(target)` when the tell does not say which instance; a value target
  says it outright, so demanding the field would ask for something the statement
  made unnecessary.
  **NOT entity-only** (unlike `terminate`): only an entity can be *ended*, but
  any processor can be *addressed*. **`send` takes no value TARGET** — it takes a
  PORTLET, so `Id(entity E)` cannot apply there.
  **Diagnostics must use the bare PATH, not `ProcessorRef.format`**, which
  prepends the keyword and silently rewrites every existing message from `target
  'E'` to `target 'entity E'`.
  BAST gains a target-shape discriminator at **`FORMAT_REVISION` 20**; JSON adds
  `targetValue` beside the `to`/`processor` pair (register new keys in
  `knownKeys` or the vocabulary guard reddens).

- **`send <msg> to <portlet> at <instant>` — a delivery scheduled for a time**
  (2026-09-07). `SendStatement.at: Option[Value] = None`, TRAILING and defaulted
  (`@JSExportTopLevel`). `at` states an INSTANT, never a mechanism — timer,
  scheduler, delay queue or poll stays the generator's, exactly as CM §3.8 says.
  **`send` ONLY**: `tell`'s target may itself be a value, so `tell m to x at t`
  already parses as a lookup. **The instant must type as TimeStamp, DateTime or
  ZonedDateTime**, through aliases (`stmt-send-at-not-instant`); a `Date` has no
  time of day and a `Duration` is a span. Undeterminable is silent.
  **A past instant is delivered immediately. There is NO cancellation
  construct** — the idiom is schedule to YOURSELF and decide at fire time, so a
  receiver of a scheduled message must tolerate it being stale. **That idiom's
  loop connector is legal**: it drew `stream-graph-cycle` for a few hours on
  2026-09-07, until Reid re-ruled that rule to forbid only an `on X` clause whose
  X can travel back to it — `on command Book` cannot be re-entered by the event
  it schedules.
  **Deliberately UNCHANGED, do not "fix" any of them**: A23's effect set (a
  scheduled send is still a transmission), the discharge rules (**a `send` has
  not settled `yields` since rc.19, scheduled or not** — the plan for this
  feature claimed the opposite and the test caught it), A6 reachability (the
  channel must exist now; only the delivery is later), outlet ownership, portlet
  typing.
  Parser: the Readability `at` — optional, non-cutting — then `value`; a bare
  path reaches `value` through `booleanExpr`'s atom, and `system.now` through
  `systemValue`. `Finder.fieldChildren` AND `statementValues` yield the instant,
  so the four value walks see into it; pinned by a correlation-fold test whose
  only visible offender is an `initiate` hidden in the instant (a function body
  will not do: `send` does not parse there). Emitter routes it through
  `emitValue`, so `prompt("…") as TimeStamp` round-trips. BAST:
  `writeOption(at)(writeValue)` appended to sub-kind 5, riding revision 24. JSON:
  optional `"at"` key (in `knownKeys`); a plain send serializes byte-identically
  to before.
  **`aliasFreeTypeExpr` follows ALIASES only, never cardinality** — `TimeStamp?`
  is not an instant and `Duration?` is not a window — and carries the `eq` visited
  list; `isDurationTypeExpr` had shipped for a day without one (`type A is B` /
  `type B is A` is a real crash this repo has had).
  Fixture trap: `ZonedDateTime` takes a bare zone in parens —
  `ZonedDateTime(UTC)`; the quoted form and the bare `ZonedDateTime` both fail to
  parse.

- **`forward` — delegation, and the ONLY statement that discharges by passing
  on** (rc.19+). `forward <operand> to <portlet|processor>` says the declared
  `yields`/`replies` is produced by whatever handles the message downstream.
  Legal ONLY in a clause handling a command that declares `yields` or a query
  that declares `replies` — **you cannot delegate an event or a result**
  (author's ruling): those record what happened and owe no answer. The operand's
  TYPE must match the handled message; its VALUES need not, so a handler may
  adjust a field and still be forwarding the same message. NOT terminal: a
  `yield`/`reply` after it is an Error (the response was delegated), a
  `send`/`tell` after it a style warning. Both transmission shapes, told apart by
  the keyword leading the reference. BAST sub-kind 21 with ONE discriminator byte
  before the ref; **`FORMAT_REVISION` 19**.

- **`option snapshots` (Entity, event-sourced only) — and reconstructability is a
  CM MUST-PRESERVE.** The option says WHETHER journal-derived snapshots are
  taken, never how; no policy enum and no interval, because whether snapshotting
  pays turns on update rate, read/write mix and physical layout, none of which is
  in the model. **Its ABSENCE is the default and is meaningful: take NO
  snapshots, replay the whole log** — right more often than it looks, since many
  entities see under a hundred events in their lifespan. An Error on a
  non-event-sourced entity. The CM gained a must-preserve with it: **state as of
  any past point must be reconstructible**, so a current-state row kept as an
  optimization is fine but one that is the ONLY reconstruction mechanism is not.

