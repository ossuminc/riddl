/*
 * Copyright 2019-2026 Ossum Inc.
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package com.ossuminc.riddl.language

/** The stable identity of a diagnostic RULE.
  *
  * A consumer that wants to filter, suppress, count or fix diagnostics needs to name them. With
  * prose only that means regex-matching message text, which breaks silently the first time a
  * message is reworded -- and messages get reworded. These codes are API: **once published, a code
  * means the same thing forever.** Rewording the human message is always safe; changing or reusing
  * a code is not.
  *
  * ==Why an enum and not a list of constants==
  *
  * This generalizes [[Messages.DeprecationCode]], which was the same idea for deprecations alone --
  * and whose failure mode is the reason for the enum. Its codes were `val`s, with a separate
  * hand-maintained `all: Seq[String]` for consumers wanting an exhaustive report. Twice a code was
  * DEFINED but never added to that list, so "exhaustive" migration reports silently omitted an
  * entire deprecation family for months. `RuleId.values` is exhaustive by construction; there is no
  * second list to forget.
  *
  * ==The non-reuse guarantee is CODE, not documentation==
  *
  * Three mechanisms, all enforced by `RuleIdTest`:
  *   1. `values` is generated, so every rule is enumerable and codes are checked unique.
  *   1. [[RuleId.retired]] names codes that were once emitted and must never be attached to a
  *      different rule. An active code appearing there is a failure.
  *   1. A committed snapshot (`language/src/test/resources/rule-ids.txt`) lists every code ever
  *      seen. Deleting a case without retiring its code fails the test, so a code cannot leave
  *      silently and be reused later.
  *
  * ==The code's shape==
  *
  * `<subject>-<what-is-wrong>`, kebab-case. The subject is the kind of thing the rule is ABOUT, not
  * the pass that happens to report it, so a reader can guess the prefix without reading this file
  * and a consumer can select a whole family with a prefix match.
  *
  * @param code
  *   The stable, published identifier. Kebab-case, subject-prefixed.
  * @param mechanicalFix
  *   How to rewrite the span when this rule's fix is a pure SPAN REPLACEMENT -- the message's `loc`
  *   covers exactly the offending source and swapping in the result resolves it, touching nothing
  *   else. `None` when the fix needs a judgement call or a rewrite somewhere other than the span.
  * @param deprecates
  *   True when the rule reports a deprecated construct. Kept ON THE RULE so the set of deprecations
  *   is derived rather than listed; see the note on `DeprecationCode.all` above.
  */
/** How a rule's fix produces its replacement text.
  *
  * A sum type rather than a second field beside `Option[String]`: two fields describing one fix can
  * disagree, and this repo keeps recording that shape as a defect.
  *
  * The distinction is real, not bookkeeping. A CONSTANT fix is expressible in the published
  * `Map[String, String]` that `RiddlLib.deprecationEdits` and `DeprecationCode.mechanicalReplacement`
  * hand to consumers; a COMPUTED one is not, because it needs the matched text. Keeping them
  * separate is what lets that map stay honest about what it can carry instead of silently omitting
  * or mis-stating the computed ones.
  */
enum Fix:

  /** The span is replaced by this exact text, whatever it matched. */
  case Constant(text: String)

  /** The span is replaced by `f(matched)` -- the fix depends on what it matched.
    *
    * `quoted-constant-literal` is the reason this exists: `constant N: Integer = "5"` becomes `5`,
    * and the replacement is the matched text minus its quotes. That is a pure span replacement --
    * it just is not a constant one, and it was excluded from `--fix` purely for want of a way to
    * say so.
    */
  case Computed(f: String => String)

  /** The replacement for a given matched span. */
  def apply(matched: String): String = this match
    case Constant(text) => text
    case Computed(f)    => f(matched)

  /** The constant text, when there is one. What the published `Map[String, String]` can carry. */
  def constantText: Option[String] = this match
    case Constant(text) => Some(text)
    case _: Computed    => None
end Fix

enum RuleId(
  val code: String,
  val mechanicalFix: Option[Fix] = None,
  val deprecates: Boolean = false
):

  // ---- ref: reference resolution and path identifiers -------------------------------------
  // `ref-wrong-kind` is emitted from BOTH resolution paths -- ReferenceMap.definitionOf and
  // ResolutionPass.wrongType -- because it is ONE rule reported in two places. That the two paths
  // disagreed about whether to check at all (see CLAUDE.md on resolvePath's missing ClassTag) is
  // exactly why they should answer to a single id.
  case WrongKind extends RuleId("ref-wrong-kind")
  case Ambiguous extends RuleId("ref-ambiguous")
  case AmbiguousSegment extends RuleId("ref-ambiguous-segment")
  case InvalidSymTabAnchor extends RuleId("ref-invalid-symtab-anchor")
  case InvalidParentAnchor extends RuleId("ref-invalid-parent-anchor")
  case EmptyPathInternal extends RuleId("ref-empty-path-internal")
  case EmptyPath extends RuleId("ref-empty-path")
  case WrongKeyword extends RuleId("ref-wrong-keyword")
  case PathUnresolved extends RuleId("ref-path-unresolved")

  // ---- name: identifiers and uniqueness ---------------------------------------------------
  case NameTooShort extends RuleId("name-too-short")
  case DuplicateContentNames extends RuleId("name-duplicate-content")
  case NotInSymbolTable extends RuleId("name-not-in-symbol-table")
  case OverloadedDefinitions extends RuleId("name-overloaded-definitions")
  case EmptyNonImplicitName extends RuleId("name-empty-non-implicit")

  // ---- field ------------------------------------------------------------------------------
  case FieldOverloadedTypes extends RuleId("field-overloaded-types")
  case FieldDuplicateName extends RuleId("field-duplicate-name")

  // ---- type -------------------------------------------------------------------------------
  case TypeAlternatesNotAggregates extends RuleId("type-alternates-not-aggregates")
  case TypeIncompatibleKeyword extends RuleId("type-incompatible-keyword")
  case TypeNeedsAggregate extends RuleId("type-needs-aggregate")
  case TypeNeedsGraphElements extends RuleId("type-needs-graph-elements")
  case TypeNeedsTable extends RuleId("type-needs-table")
  case TypeOverloaded extends RuleId("type-overloaded")
  case ReplicaHasCardinality extends RuleId("type-replica-has-cardinality")
  case ReplicaNotReplicable extends RuleId("type-replica-not-replicable")

  // ---- msg: the four message kinds and what they declare ----------------------------------
  case MessageAlternatesNotAggregates extends RuleId("msg-alternates-not-aggregates")
  case MessageNeedsAggregate extends RuleId("msg-needs-aggregate")
  case MessageRefEmpty extends RuleId("msg-ref-empty")
  case MessageRefWrongKind extends RuleId("msg-ref-wrong-message-kind")
  case MessageRefNotAMessage extends RuleId("msg-ref-not-a-message")
  case YieldsOnlyCommandQuery extends RuleId("msg-yields-only-command-or-query")
  case FlowUnresolvedTellTarget extends RuleId("msg-flow-unresolved-tell-target")
  case FlowUnresolvedMessageType extends RuleId("msg-flow-unresolved-message-type")
  case FlowUnresolvedSendPortlet extends RuleId("msg-flow-unresolved-send-portlet")
  case FlowUnresolvedAdaptorContext extends RuleId("msg-flow-unresolved-adaptor-context")

  // ---- epic: epics, use cases, users, interactions -----------------------------------------
  case PrivateNestedFunction extends RuleId("func-private-nested")

  // ---- stream: portlets, connectors and the shape of a pipeline -----------------------------
  case ConnectorTouchesExternal extends RuleId("stream-connector-touches-external")
  case ConsiderAdaptor extends RuleId("stream-consider-adaptor")
  case ProcessorUnconnected extends RuleId("stream-processor-unconnected")
  // A port the processor's own handlers NEED and it does not DECLARE (Missing; the entity spelling
  // is `entity-no-inlet`/`entity-no-outlet` -- see the note there).
  case StreamProcessorNoInlet extends RuleId("stream-processor-no-inlet")
  case StreamProcessorNoOutlet extends RuleId("stream-processor-no-outlet")
  case SourceReachesNoSink extends RuleId("stream-source-reaches-no-sink")
  case SinkReachedByNoSource extends RuleId("stream-sink-reached-by-no-source")
  case GraphCycle extends RuleId("stream-graph-cycle")
  case ConnectorBypassesAdaptor extends RuleId("stream-connector-bypasses-adaptor")
  case BoundaryOutlet extends RuleId("stream-boundary-outlet")
  case BoundaryInlet extends RuleId("stream-boundary-inlet")
  case CrossesDomains extends RuleId("stream-crosses-domains")
  case DomainScopeUnnecessary extends RuleId("stream-domain-scope-unnecessary")
  case BoundaryNotPersistent extends RuleId("stream-boundary-not-persistent")
  case CrossesContexts extends RuleId("stream-crosses-contexts")
  case PersistenceNotNeeded extends RuleId("stream-persistence-not-needed")
  case OutletCardinality extends RuleId("stream-outlet-cardinality")
  case InletCardinality extends RuleId("stream-inlet-cardinality")
  case AllPortletsAsync extends RuleId("stream-all-portlets-async")
  case PortletUnconnected extends RuleId("stream-portlet-unconnected")
  case StepNotHandledInState extends RuleId("epic-step-not-handled-in-state")
  case StepGuardedInState extends RuleId("epic-step-guarded-in-state")
  case StepUnwitnessed extends RuleId("epic-step-unwitnessed")

  // ---- use: usage analysis ------------------------------------------------------------------
  case VagueDuration extends RuleId("value-vague-duration")

  // ---- module: modules, includes, imports --------------------------------------------------
  case IncludeExtension extends RuleId("module-include-extension")
  case IncludeContributesNothing extends RuleId("module-include-empty")

  // ---- doc: metadata -- descriptions, authors, terms, figma --------------------------------
  case AuthorUndefined extends RuleId("doc-author-undefined")
  case MultipleBriefs extends RuleId("doc-multiple-briefs")
  case MultipleUlids extends RuleId("doc-multiple-ulids")
  case FigmaRefNotAllowed extends RuleId("doc-figma-ref-not-allowed")
  case FigmaNodeMissing extends RuleId("doc-figma-node-missing")
  case FigmaFileUnreadable extends RuleId("doc-figma-file-unreadable")
  case FigmaFrameDrift extends RuleId("doc-figma-frame-drift")

  // ---- opt: options -------------------------------------------------------------------------
  case OptionDeprecated extends RuleId("opt-deprecated", deprecates = true)
  case UnusedDefinition extends RuleId("use-unused-definition")
  case OnlyUsedInPath extends RuleId("use-only-in-path-identifiers")

  // ---- deprecations ------------------------------------------------------------------------
  // These codes PREDATE this enum and arrive from `Messages.DeprecationCode`. Their spellings are
  // already published, so they are reproduced EXACTLY -- including `prompt-statement`, whose rule
  // was renamed to DoStatement in 2026-08-25 while its code deliberately was not. Renaming a rule
  // is a source change; renaming its code is an API break.
  case StateIsRecord extends RuleId("state-is-record", deprecates = true)
  case DoStatement extends RuleId("prompt-statement", mechanicalFix = Some(Fix.Constant("do")), deprecates = true)
  case SendToInlet extends RuleId("send-to-inlet", deprecates = true)
  case BareStringCondition extends RuleId("bare-string-condition", deprecates = true)
  case AnonymousNebula extends RuleId("anonymous-nebula", deprecates = true)
  case ShapeKeyword extends RuleId("shape-keyword", deprecates = true)
  // The generic streaming processor is spelled `streamlet` from 2.0 on -- matching the AST node
  // it has always produced, and its siblings (entity, repository, projector, adaptor), each of
  // which names a thing rather than the abstraction. A pure span replacement, so `--fix` handles
  // it; `processor` keeps parsing through 2.x and may be removed in 3.0.
  case ProcessorKeyword
      extends RuleId("stream-processor-keyword", mechanicalFix = Some(Fix.Constant("streamlet")), deprecates = true)
  case AbstractType extends RuleId("abstract-type", mechanicalFix = Some(Fix.Constant("Anything")), deprecates = true)
  // The value that brings an instance into being is spelled `create` (Reid, 2026-11-16): creation
  // is instantiation, and INITIALIZATION is the `on init` clause it then runs. A pure span
  // replacement, so `--fix` handles it; `initiate` keeps parsing through 2.x and may be removed in 3.0.
  case InitiateKeyword
      extends RuleId("value-initiate-keyword", mechanicalFix = Some(Fix.Constant("create")), deprecates = true)
  case SingleAlternation extends RuleId("single-alternation", deprecates = true)
  // An `ask` names its query's field values as a constructor does (riddl-models, 2026-11-18). The
  // bare form was the only spelling through 2.7.0, so for a query WITH fields it is deprecated, not
  // an Error, until 3.0 (Reid). No mechanical fix: the values have to be chosen.
  case AskBareQuery extends RuleId("value-ask-bare-query", deprecates = true)
  case EntityOptionToIntention extends RuleId("entity-option-to-intention", deprecates = true)
  case TypeFirstAggregate extends RuleId("type-first-aggregate", deprecates = true)
  case ConnectorOptionToIntention extends RuleId("connector-option-to-intention", deprecates = true)
  // The fix is the matched text minus its surrounding quotes -- `"5"` becomes `5`. A pure span
  // replacement that simply is not a CONSTANT one, which is the only reason it was excluded from
  // `--fix` until [1.16].
  case QuotedConstantLiteral
      extends RuleId(
        "quoted-constant-literal",
        mechanicalFix = Some(Fix.Computed(m => m.stripPrefix("\"").stripSuffix("\""))),
        deprecates = true
      )

  // ---- handler: handlers and their on-clauses ----------------------------------------------
  case HandlerNoExecutableStatements extends RuleId("handler-no-executable-statements")
  case HandlerOnlyDoStatements extends RuleId("handler-only-do-statements")
  case EmptyOnOther extends RuleId("handler-empty-on-other")
  case CommandNoResponse extends RuleId("handler-command-no-response")
  case QueryNoReply extends RuleId("handler-query-no-reply")
  case BindingShadowsField extends RuleId("handler-binding-shadows-field")
  case OnOtherNoEnvelope extends RuleId("handler-on-other-no-envelope")
  case OnOtherUnbound extends RuleId("handler-on-other-unbound")
  case OnOtherEnvelopeConflict extends RuleId("handler-on-other-envelope-conflict")
  case OnOtherFieldNotCommon extends RuleId("handler-on-other-field-not-common")

  // ---- stmt: statements and their operands -------------------------------------------------
  case ForwardWrongClause extends RuleId("stmt-forward-wrong-clause")
  case OutletNotOwned extends RuleId("stmt-outlet-not-owned")
  case ForwardWrongMessage extends RuleId("stmt-forward-wrong-message")
  case SelfNotAMessage extends RuleId("stmt-self-not-a-message")
  case OperandWrongType extends RuleId("stmt-operand-wrong-type")
  case OperandNotAMessage extends RuleId("stmt-operand-not-a-message")
  case MorphOperandUnresolved extends RuleId("stmt-morph-operand-unresolved")
  case MorphOperandType extends RuleId("stmt-morph-operand-type")
  case OperandIsTypeNotValue extends RuleId("stmt-operand-is-type-not-value")
  case EffectNotAllowed extends RuleId("stmt-effect-not-allowed")
  case InitiateIdUnused extends RuleId("stmt-initiate-id-unused")

  // ---- state: entity state, and who may read or write it -----------------------------------
  case SetNotAllowed extends RuleId("state-set-not-allowed")
  // `append`/`remove` (2026-09-14): the target must be a COLLECTION field; a keyed `remove` must
  // name a field of the element record. Scope and type mismatches reuse the `set` rules.
  case CollectionFieldNotCollection extends RuleId("stmt-collection-field-not-collection")
  case CollectionKeyNotAField extends RuleId("stmt-collection-key-not-a-field")
  case StateReadNotAllowed extends RuleId("state-read-not-allowed")
  case StateReadForeign extends RuleId("state-read-foreign")
  case MultipleInitialHandlers extends RuleId("state-multiple-initial-handlers")
  case StateEmptyAggregate extends RuleId("state-empty-aggregate")

  // ---- invariant ----------------------------------------------------------------------------
  case InvariantNeverApplied extends RuleId("invariant-requires-never-applied")
  case InvariantRequiresArgument extends RuleId("invariant-requires-argument")
  case InvariantUnexpectedArgument extends RuleId("invariant-unexpected-argument")
  case InvariantShadows extends RuleId("invariant-shadows")
  case InvariantRequiresStateMisplaced extends RuleId("invariant-requires-state-misplaced")
  case InvariantRequiresStateRedundant extends RuleId("invariant-requires-state-redundant")
  case InvariantNoStateToRead extends RuleId("invariant-no-state-to-read")

  // ---- context ------------------------------------------------------------------------------
  case QueriesWithoutResults extends RuleId("context-queries-without-results")
  case ResultsWithoutQueries extends RuleId("context-results-without-queries")

  // ---- more msg -----------------------------------------------------------------------------
  case TellNotDeliverable extends RuleId("msg-tell-not-deliverable")
  case TellTargetUnreachable extends RuleId("msg-tell-target-unreachable")
  case TellCrossesUnrelatedDomains extends RuleId("msg-tell-crosses-unrelated-domains")
  // Reid, 2026-10-16: a `tell` whose target is reachable from MORE THAN ONE of the sender's own
  // outlets names no single channel, so which outlet it travels on is unstated.
  case TellRouteAmbiguous extends RuleId("msg-tell-route-ambiguous")
  // Reid, 2026-10-21: a connector path joins sender and target, but none CARRIES the told type --
  // no inlet on the way admits it, or nothing on the way passes it on. Undeliverable as modelled.
  case TellNoRouteForType extends RuleId("msg-tell-no-route-for-type")
  // riddl-models, 2026-11-17: an `on X` clause nothing can deliver X to -- the receiving end of
  // the question `msg-tell-no-route-for-type` asks from the sending end.
  case ClauseUndeliverable extends RuleId("msg-clause-undeliverable")
  case CommandNoFields extends RuleId("msg-command-no-fields")
  case EventNeverEmitted extends RuleId("msg-event-never-emitted")
  case YieldUndeclared extends RuleId("msg-yield-undeclared")
  case YieldMismatch extends RuleId("msg-yield-mismatch")
  case AnswersUndeclared extends RuleId("msg-answers-undeclared")
  case WrongResponseKind extends RuleId("msg-wrong-response-kind")

  // ---- more stream --------------------------------------------------------------------------
  case InletNotReceived extends RuleId("stream-inlet-not-received")
  // riddl-models, 2026-11-17: an outlet with a connector that its owner never transmits on.
  case OutletNeverSent extends RuleId("stream-outlet-never-sent")
  case PortletTypeMismatch extends RuleId("stream-portlet-type-mismatch")
  case ConflictingIntentions extends RuleId("stream-conflicting-intentions")
  case ConnectorTypeMismatch extends RuleId("stream-connector-type-mismatch")
  case OutletUnresolved extends RuleId("stream-outlet-unresolved")
  case InletUnresolved extends RuleId("stream-inlet-unresolved")

  // ---- more doc -----------------------------------------------------------------------------
  case TermInconsistent extends RuleId("doc-term-inconsistent")
  case MultipleVersions extends RuleId("doc-multiple-versions")
  case MultipleCopyrights extends RuleId("doc-multiple-copyrights")

  // ---- more name ----------------------------------------------------------------------------
  case ShouldBeLowercase extends RuleId("name-should-be-lowercase")
  case ShadowsDefinition extends RuleId("name-shadows-definition")

  // ---- more value ---------------------------------------------------------------------------
  case NotWholeNumber extends RuleId("value-not-whole-number")
  case NotNatural extends RuleId("value-not-natural")
  case NotWhole extends RuleId("value-not-whole")

  // ---- repo: repositories and their schemas -------------------------------------------------
  case SchemaShouldNotHaveLinks extends RuleId("repo-schema-should-not-have-links")
  case FlatSchemaManyNodes extends RuleId("repo-flat-schema-many-nodes")
  case TimeSeriesNoIndices extends RuleId("repo-time-series-no-indices")
  case HierarchicalNoLinks extends RuleId("repo-hierarchical-no-links")
  case StarNoLinks extends RuleId("repo-star-no-links")
  case GraphNoLinks extends RuleId("repo-graph-no-links")
  case RelationalNoLinks extends RuleId("repo-relational-no-links")
  case LinkTypeMismatch extends RuleId("repo-link-type-mismatch")
  case VectorManyNodes extends RuleId("repo-vector-many-nodes")
  // B3 (2026-09-21): schema keys and history.
  case SchemaKeyNotStoredField extends RuleId("repo-schema-key-not-stored-field")
  case SchemaHistoryUnknownData extends RuleId("repo-schema-history-unknown-data")
  // B2 (2026-09-22): the repository storage statements.
  case TableNotInSchema extends RuleId("repo-table-not-in-schema")
  case StoreValueNotTableRecord extends RuleId("stmt-store-value-not-table-record")
  case UpsertNeedsKey extends RuleId("stmt-upsert-needs-key")
  case UpdateFieldNotInRow extends RuleId("stmt-update-field-not-in-row")
  case QueryOutsideRepository extends RuleId("value-query-outside-repository")
  // B5 (2026-09-23): collection predicates, the filter, count and membership.
  case NotACollection extends RuleId("value-not-a-collection")
  case MembershipTypeMismatch extends RuleId("value-membership-type-mismatch")
  case RepositoryNoHandler extends RuleId("repo-no-handler")
  case RepositoryNoCommandsOrQueries extends RuleId("repo-no-commands-or-queries")
  case RepositoryInletCarriesEvent extends RuleId("repo-inlet-carries-event")

  // ---- entity --------------------------------------------------------------------------------
  case MultipleInitialStates extends RuleId("entity-multiple-initial-states")
  case EntityMultipleInitialHandlers extends RuleId("entity-multiple-initial-handlers")
  // NOT EMITTED since 2.8.0 (BACKLOG [2.21]): it was attached to "an FSM's handlers contain no
  // morph or become", which is `entity-fsm-no-transitions` now; "too few states" is
  // `entity-fsm-too-few-states`. Kept as a case (public API); moves to `retired` at 3.0 ([5.10]).
  case FsmSingleState extends RuleId("entity-fsm-single-state")
  // NOT EMITTED since 2.8.0. Both asked for an `on init` in EVERY state, but only the initial state's
  // ever ran, so they demanded dead code. Kept as cases (a published code means the same thing
  // forever, and the enum is public API); the per-entity rules below replace them.
  case StateNoInit extends RuleId("entity-state-no-init")
  case StateInitSetsNothing extends RuleId("entity-state-init-sets-nothing")
  // 2.8.0 (Reid, 2026-11-17): `on init` is CREATION, once per entity, and it morphs into the state
  // the entity starts in. There is no initial state. All three keep the old meaning until 3.0.
  case InitialStateMarker extends RuleId("entity-initial-state-marker", deprecates = true)
  case InitInState extends RuleId("entity-init-in-state", deprecates = true)
  case InitNoMorph extends RuleId("entity-init-no-morph", deprecates = true)
  // 2.8.0: `on entry`, a state's entry action. It belongs in the handler live when the state is
  // entered (the state's initial handler), may not morph (no chained entries), and a morph into
  // the state a clause of that state already holds changes nothing, so no entry runs.
  case EntryMisplaced extends RuleId("entity-entry-misplaced")
  case EntryMorphs extends RuleId("entity-entry-morphs")
  case MorphToCurrentState extends RuleId("stmt-morph-to-current-state")
  case EntityNoHandlers extends RuleId("entity-no-handlers")
  case EntityNoQueryClause extends RuleId("entity-no-query-clause")
  // ONE rule, TWO spellings, deliberately ([1.25], 2026-09-11). "Handles messages but declares no
  // inlet" / "transmits but declares no outlet" applies to EVERY processor kind since implied
  // adaptor ports were abolished, and is emitted by one check (`checkProcessorPorts`). An Entity
  // keeps these two codes because they shipped first and a published code means the same thing
  // forever (synapify keyed on them until 2026-09-14; the policy reason stands on its own). Every
  // other kind reports `stream-processor-no-inlet` / `stream-processor-no-outlet` below. Do not
  // "unify" by retiring these -- that is the API break the compat policy forbids.
  case EntityNoInlet extends RuleId("entity-no-inlet")
  case EntityNoOutlet extends RuleId("entity-no-outlet")
  case EntityNoIdType extends RuleId("entity-no-id-type")
  // Four counts over what an entity does with the journal it asked for (riddl-generator's
  // proposal, Reid's rulings 2026-09-12). The first three are ADVISORY -- a structural fact that
  // questions a design choice the modeller is entitled to make; the fourth is Completeness,
  // because a replay stated only in prose has no defined semantics.
  case EntityEventSourcedUnreadHistory extends RuleId("entity-event-sourced-unread-history")
  case EntityCrudWithTransitionsConsumed extends RuleId("entity-crud-with-transitions-consumed")
  case EntityEventSourcedSnapshotEvents extends RuleId("entity-event-sourced-snapshot-events")
  case EntityEventSourcedProseFolds extends RuleId("entity-event-sourced-prose-folds")
  case IdDefinedInside extends RuleId("entity-id-defined-inside")
  case IdDefinedOutside extends RuleId("entity-id-defined-outside")
  case EntityNoCommandTypes extends RuleId("entity-no-command-types")
  case EntityNoEventTypes extends RuleId("entity-no-event-types")
  case CommandNotHandled extends RuleId("entity-command-not-handled")
  case EntityConflictingIntentions extends RuleId("entity-conflicting-intentions")
  case SnapshotsNotEventSourced extends RuleId("entity-snapshots-not-event-sourced")
  case EventSourcedCommandNoYields extends RuleId("entity-event-sourced-command-no-yields")
  case EventSourcedEventNoClause extends RuleId("entity-event-sourced-event-no-clause")
  case EventSourcedMutationScope extends RuleId("entity-event-sourced-mutation-scope")
  case EventSourcedFoldNondeterministic extends RuleId("entity-event-sourced-fold-nondeterministic")

  // ---- proj: projectors and correlations -----------------------------------------------------
  case CorrelationFieldSetTwice extends RuleId("proj-correlation-field-set-twice")
  case CorrelationNeverCompletes extends RuleId("proj-correlation-never-completes")
  case CorrelationWrongClause extends RuleId("proj-correlation-wrong-clause")
  case CorrelationRepoNoHandler extends RuleId("proj-repository-no-handler")
  case FoldEffect extends RuleId("proj-fold-effect")
  case ProjectionTypeNotInRepository extends RuleId("proj-type-not-in-repository")
  case ProjectorNoRepository extends RuleId("proj-no-repository")
  case ProjectorHandlesNoEvents extends RuleId("proj-handles-no-events")
  case ProjectorNoPersistence extends RuleId("proj-no-persistence")
  case ProjectorRepositoryUnused extends RuleId("proj-repository-unused")

  // ---- more handler / stmt / module / func ---------------------------------------------------
  case ClauseShadowed extends RuleId("handler-clause-shadowed")
  case QuiescenceWindowNotDuration extends RuleId("handler-quiescence-window-not-duration")
  case QuiescenceDuplicate extends RuleId("handler-quiescence-duplicate")
  case DuplicateSpecialClause extends RuleId("handler-duplicate-special-clause")
  case QuiescenceInCorrelation extends RuleId("handler-quiescence-in-correlation")
  case EntityNoCommandsOrQueries extends RuleId("handler-entity-no-commands-or-queries")
  case RepositoryHandlesEvents extends RuleId("handler-repository-handles-events")
  case ImportNotAllowedHere extends RuleId("module-import-not-allowed-here")
  case NoInstanceAddress extends RuleId("msg-no-instance-address")
  case ReadBeforeCreation extends RuleId("state-read-before-creation")
  case MorphSingleState extends RuleId("stmt-morph-single-state")
  case BecomeSingleHandler extends RuleId("stmt-become-single-handler")
  case OverriddenSet extends RuleId("stmt-overridden-set")
  case InlineAggregation extends RuleId("func-inline-aggregation", deprecates = true)

  // ---- adaptor -------------------------------------------------------------------------------
  case AdaptorTargetsOwnContext extends RuleId("adaptor-targets-own-context")
  // Reid, 2026-09-03: an adaptor translates between CONTEXTS and may address only a context.
  // Distinct from `adaptor-targets-own-context`, which is about WHICH context an adaptor declares
  // itself `to`; this is about what its statements may address.
  case AdaptorTargetsContextOnly extends RuleId("adaptor-targets-context-only")
  case AdaptorTargetNoAdmittingInlet extends RuleId("adaptor-target-no-admitting-inlet")
  case AdaptorNoHandler extends RuleId("adaptor-no-handler")
  case AdaptorEmptyHandlers extends RuleId("adaptor-empty-handlers")
  case AdaptorNoOnOther extends RuleId("adaptor-no-on-other")
  case AdaptorDirectionAdvisory extends RuleId("adaptor-direction-advisory")
  case AdaptorInboundWrongMessage extends RuleId("adaptor-inbound-wrong-message")
  case AdaptorOutboundWrongMessage extends RuleId("adaptor-outbound-wrong-message")
  case AdaptorMessageNotInContext extends RuleId("adaptor-message-not-in-context")
  case AdaptorNotInContext extends RuleId("adaptor-not-in-context")
  case AdaptorDuplicate extends RuleId("adaptor-duplicate")

  // ---- saga ------------------------------------------------------------------------------------
  case SagaStepReferencesForeign extends RuleId("saga-step-references-foreign")
  case SagaNoTimeout extends RuleId("saga-no-timeout")
  case SagaStepNoTell extends RuleId("saga-step-no-tell")
  case SagaStepMayNotAsk extends RuleId("saga-step-may-not-ask")

  // ---- more stream -----------------------------------------------------------------------------
  case AscribedShapeMismatch extends RuleId("stream-ascribed-shape-mismatch")
  case PortsWithoutShape extends RuleId("stream-ports-without-shape")
  case StreamletNoHandler extends RuleId("stream-streamlet-no-handler")
  case StreamletSendsNothing extends RuleId("stream-streamlet-sends-nothing")
  case SourceNoInit extends RuleId("stream-source-no-init")
  case NoErrorSink extends RuleId("stream-no-error-sink")
  case DuplicateErrorSink extends RuleId("stream-duplicate-error-sink")

  // ---- more context / app ----------------------------------------------------------------------
  case ServiceShape extends RuleId("context-service-shape")
  case GatewayShape extends RuleId("context-gateway-shape")
  case EntitiesWithoutRepository extends RuleId("context-entities-without-repository")
  case GroupsNeedApplicationContext extends RuleId("app-groups-need-application-context")
  case SelectionVerbType extends RuleId("app-selection-verb-type")

  // ---- more epic -------------------------------------------------------------------------------
  case EpicMissingUserStory extends RuleId("epic-missing-user-story")
  case UserMissingRole extends RuleId("epic-user-missing-role")
  case SequentialEmpty extends RuleId("epic-sequential-empty")
  case ParallelEmpty extends RuleId("epic-parallel-empty")
  case OptionalEmpty extends RuleId("epic-optional-empty")
  case EmptyRelationship extends RuleId("epic-empty-relationship")
  case NoInteractions extends RuleId("epic-no-interactions")
  case InteractionOutsideBoundary extends RuleId("epic-interaction-outside-boundary")
  case InteractionNoTerms extends RuleId("epic-interaction-no-terms")

  // ---- more repo / handler / state -------------------------------------------------------------
  case QueriedWithoutIndex extends RuleId("repo-queried-without-index")
  case RepositoryDomainScope extends RuleId("repo-domain-scope-misplaced")
  case RepositoryHandlesForeign extends RuleId("repo-handles-foreign-contexts")
  case StreamletForeignMessage extends RuleId("handler-streamlet-foreign-message")
  case SetStateNotCurrent extends RuleId("state-set-not-current")

  // ---- more stmt -------------------------------------------------------------------------------
  case SetAfterMorph extends RuleId("stmt-set-after-morph")
  case MorphAfterMorph extends RuleId("stmt-morph-after-morph")
  case Unreachable extends RuleId("stmt-unreachable")
  case RefusalAfterEffect extends RuleId("stmt-refusal-after-effect")
  case ForeachMappingBindsTwo extends RuleId("stmt-foreach-mapping-binds-two")
  case ForeachSecondName extends RuleId("stmt-foreach-second-name")
  case ForeachLocalNotCollection extends RuleId("stmt-foreach-local-not-collection")
  case ForeachLocalUntyped extends RuleId("stmt-foreach-local-untyped")
  case ForeachNotALocal extends RuleId("stmt-foreach-not-a-local")
  case ForeachFieldNotCollection extends RuleId("stmt-foreach-field-not-collection")

  // ---- more value / msg ------------------------------------------------------------------------
  case AtNeedsCollection extends RuleId("value-at-needs-collection")
  case AtWrongArity extends RuleId("value-at-wrong-arity")
  case IndexNumberMismatch extends RuleId("value-index-number-mismatch")
  case IndexStringMismatch extends RuleId("value-index-string-mismatch")
  case AskNotHandled extends RuleId("msg-ask-not-handled")

  // ---- final ValidationPass batch: statements, values, calls and constructors -----------------
  case AskNoReplies extends RuleId("msg-ask-no-replies")
  case AskNotAQuery extends RuleId("msg-ask-not-a-query")
  case AskTargetUnreachable extends RuleId("msg-ask-target-unreachable")
  case AskReplyUnreachable extends RuleId("msg-ask-reply-unreachable")
  // synapify, 2026-11-21: a `send`/`tell` of a command that `yields` (or a query that `replies`)
  // whose answer no route carries back to the sender (CM §20.4: the return is the wired path).
  case AnswerUnreachable extends RuleId("msg-answer-unreachable")
  case AddressAmbiguous extends RuleId("msg-address-ambiguous")
  case TargetCrossesBoundary extends RuleId("msg-target-crosses-boundary")
  case CodeNotPortable extends RuleId("stmt-code-not-portable")
  // `reference [to] [entity] P` becomes `Id(entity P)` -- the node the parser already builds, with
  // the keyword `entity` recorded even where the author omitted it. The span is the whole type
  // expression, so this is a pure span replacement; COMPUTED because it keeps the matched path.
  case ReferenceToIsId
      extends RuleId(
        "type-reference-to-is-id",
        mechanicalFix = Some(Fix.Computed { m =>
          val words = m.trim.split("\\s+").toList.drop(1) // `reference`
          val path = words.dropWhile(w => w == "to" || w == "entity").mkString(" ")
          s"Id(entity $path)"
        }),
        deprecates = true
      )
  case NoAddressField extends RuleId("msg-no-address-field")
  case ClauseNoParameters extends RuleId("handler-clause-no-parameters")
  case ClauseWrongArity extends RuleId("handler-clause-wrong-arity")
  case NotInstantiable extends RuleId("stmt-not-instantiable")
  case TerminateNeedsId extends RuleId("stmt-terminate-needs-id")
  case IdEntityMismatch extends RuleId("stmt-id-entity-mismatch")
  case TellValueNeedsId extends RuleId("stmt-tell-value-needs-id")
  case TellCrossesDomain extends RuleId("stmt-tell-crosses-domain")
  case TellCrossesContext extends RuleId("stmt-tell-crosses-context")
  case MatchNotExhaustive extends RuleId("stmt-match-not-exhaustive")
  case PutTypeMismatch extends RuleId("stmt-put-type-mismatch")
  case ReturnTypeMismatch extends RuleId("stmt-return-type-mismatch")
  case YieldAfterForward extends RuleId("stmt-yield-after-forward")
  case ReplyAfterForward extends RuleId("stmt-reply-after-forward")
  case ForwardNotLast extends RuleId("stmt-forward-not-last")
  // Reid, 2026-10-16 (riddl-generator's "incognito duplicate"): one clause puts the same value
  // onto the same outlet twice. Non-blocking: the generator delivers both, as the model says.
  case DuplicateSendSameOutlet extends RuleId("stmt-duplicate-send-same-outlet")
  // riddl-models, 2026-11-21 (CM §20.4): a `yield`/`reply` already publishes on every own outlet
  // admitting its type, so a `send` of the same value to one of those outlets beside it is redundant.
  case SendDuplicatesYield extends RuleId("stmt-send-duplicates-yield")
  // Reid, 2026-11-23 (riddl-models' creation sites): a `create` whose entity's `on init` publishes
  // the answer DELEGATES it, so a `yield` of that answer beside it publishes a second copy.
  case YieldDuplicatesCreation extends RuleId("stmt-yield-duplicates-creation")
  case SendAtNotInstant extends RuleId("stmt-send-at-not-instant")
  // Reid, 2026-11-19 (riddl-models' usage-metering): recurrence. A recurring `send` registers a
  // timer each time it runs, so it is legal only where it runs once per instance, in `on init`.
  case SendEveryNotInInit extends RuleId("stmt-send-every-not-in-init")
  case SendEveryNotDuration extends RuleId("stmt-send-every-not-duration")
  case EveryPeriodNotDuration extends RuleId("handler-every-not-duration")
  // B6/B8 (riddl-generator's 2026-09-17 list; landed 2026-09-21): two lints on prose holes.
  case YieldArgumentPrompt extends RuleId("stmt-yield-argument-prompt")
  case DoValidatesARange extends RuleId("stmt-do-validates-a-range")
  case StateRecordOutOfScope extends RuleId("state-record-out-of-scope")
  case UnknownTypeCase extends RuleId("type-unknown-type-case")
  case PatternNotAMember extends RuleId("type-pattern-not-a-member")
  case SystemNotStandalone extends RuleId("value-system-not-standalone")
  case SystemUnknownMember extends RuleId("value-system-unknown-member")
  case EmptyNeedsZeroCardinality extends RuleId("value-empty-needs-zero-cardinality")
  case ValueRefUnresolved extends RuleId("value-ref-unresolved")
  case ValueRefNotAValue extends RuleId("value-ref-not-a-value")
  case SelfMisplaced extends RuleId("value-self-misplaced")
  case SelfUnknownField extends RuleId("value-self-unknown-field")
  case OperandNotBoolean extends RuleId("value-operand-not-boolean")
  case WhenNotBoolean extends RuleId("value-when-not-boolean")
  case ComparandUnresolved extends RuleId("value-comparand-unresolved")
  case LiteralComparisonStyle extends RuleId("value-literal-comparison-style")
  case IncomparableKinds extends RuleId("value-incomparable-kinds")
  case OrderingNeedsNumeric extends RuleId("value-ordering-needs-numeric")
  case PatternIncomparable extends RuleId("value-pattern-incomparable")
  case PatternOrderingNumeric extends RuleId("value-pattern-ordering-numeric")
  case EmptyNotAllowed extends RuleId("value-empty-not-allowed")
  // BACKLOG [1.26] (Reid, 2026-10-04..06): every value is typed, by a type NAME. A value's
  // ascription is a name, a bare `empty` needs a position that types it, and an ascription must
  // restate the position's declared type syntactically.
  case AscriptionNotAName extends RuleId("value-ascription-not-a-name")
  case EmptyUntyped extends RuleId("value-empty-untyped")
  case EmptyAscriptionContradicts extends RuleId("value-empty-ascription-contradicts")
  case ValueTypeMismatch extends RuleId("value-type-mismatch")
  /** [1.29](b), Reid 2026-11-18: a string LITERAL given to a Date/DateTime/TimeStamp must be
    * ISO-8601 for that type. A String-typed REFERENCE stays accepted. */
  case TimeLiteralNotIso8601 extends RuleId("value-time-literal-not-iso8601")
  /** [1.29](a), Reid 2026-11-18: an optional value for a required field is an ADVISORY asking for
    * a guard -- emptiness is a run-time fact, and the generator proceeds and chooses. */
  case OptionalForRequired extends RuleId("value-optional-for-required")
  /** Reid, 2026-11-25: a single element given where a collection is required (`f: T+` filled by a
    * bare `T`). Write `appending x to xs`; `empty`, `prompt(…)` and a collection value are not it. */
  case ElementForCollection extends RuleId("value-element-for-collection")
  // Reid, 2026-11-23 (synapify's DineIn run): an optional operand of ordering or arithmetic.
  case OptionalOperand extends RuleId("value-optional-operand")
  /** BACKLOG [1.27], Reid 2026-11-19: `minutes of <d>` needs a Duration. */
  case DurationUnitsNotDuration extends RuleId("value-duration-units-not-duration")
  /** BACKLOG [1.27]: `sum of` adds numbers, Durations or Currency -- nothing else. */
  case SumNotSummable extends RuleId("value-sum-not-summable")
  /** BACKLOG [1.27]: `x otherwise y` where `x` can never be empty -- a dead default (Style). */
  case OtherwiseNeverEmpty extends RuleId("value-otherwise-never-empty")
  /** BACKLOG [1.27]: the `otherwise` value does not fit the type of the value it stands in for. */
  case OtherwiseMismatch extends RuleId("value-otherwise-mismatch")
  /** BACKLOG [1.27]: the two branches of a conditional value have no common type. */
  case ConditionalBranchMismatch extends RuleId("value-conditional-branch-mismatch")
  // B4 (2026-09-21): arithmetic. Which categories may be combined by which operator is the table
  // in `ValidationPass.checkArithmetic`; anything off the table is this Error, never a coercion.
  case ArithmeticOperandMismatch extends RuleId("value-arithmetic-operand-mismatch")

  // ---- constant: constants and their value expressions -------------------------------------
  // B4: a constant may be an expression, but only of literals and other constants.
  case ConstantOperandNotConstant extends RuleId("constant-operand-not-constant")
  case ConstantExpressionTypeMismatch extends RuleId("constant-expression-type-mismatch")
  case PromptAscriptionContradicts extends RuleId("value-prompt-ascription-contradicts")
  case ArgumentTypeMismatch extends RuleId("value-argument-type-mismatch")
  case ArgumentDuplicated extends RuleId("value-argument-duplicated")
  case PositionalAfterNamed extends RuleId("value-positional-after-named")
  case NotAField extends RuleId("value-not-a-field")
  case EmptyNotAllowedForField extends RuleId("value-empty-not-allowed-for-field")
  case ConstructorTooManyArgs extends RuleId("value-constructor-too-many-args")
  case ConstructorMissingFields extends RuleId("value-constructor-missing-fields")
  case UntypedPromptSeam extends RuleId("value-untyped-prompt-seam")
  case CallNoReturns extends RuleId("func-call-no-returns")
  case CallPositionalAfterNamed extends RuleId("func-call-positional-after-named")
  case CallNotAnInput extends RuleId("func-call-not-an-input")
  case CallTooManyArgs extends RuleId("func-call-too-many-args")
  case CallTooManyPositional extends RuleId("func-call-too-many-positional")

  // ---- bast: reading a binary AST file --------------------------------------------------------
  // A BAST error names where the reader DERAILED, never what derailed it -- the same constant
  // surfaced as "Invalid string table index" in one model and "Invalid invariant condition kind"
  // in another. So these ids identify the DECODE SITE, which is the only honest thing they know.
  case BastUnknownNodeTag extends RuleId("bast-unknown-node-tag")
  case BastUnknownShapeTag extends RuleId("bast-unknown-shape-tag")
  case BastInvalidShapePresence extends RuleId("bast-invalid-shape-presence")
  case BastUnknownTypeRefSubtype extends RuleId("bast-unknown-type-ref-subtype")
  case BastUnknownTypeStringSubtype extends RuleId("bast-unknown-type-string-subtype")
  case BastUnknownUniqueIdSubtype extends RuleId("bast-unknown-unique-id-subtype")
  case BastUnknownTypeTag extends RuleId("bast-unknown-type-tag")
  case BastUnknownReferenceTag extends RuleId("bast-unknown-reference-tag")
  case BastUnknownMessageRefTag extends RuleId("bast-unknown-message-ref-tag")
  case BastUnexpectedAlternationMember extends RuleId("bast-unexpected-alternation-member")

  // ---- emitted through `check(...)` ------------------------------------------------------------
  // This family was MISSED when ids were first threaded: `check` builds a Message directly instead
  // of going through `Accumulator.add*`, so 68 diagnostics carried a null rule. The lesson is about
  // the CENSUS, not the code -- enumerating one chokepoint proved nothing about the other, and only
  // running `validate --json` and seeing a null exposed it.
  case StmtIdentifierTooShort extends RuleId("stmt-identifier-too-short")
  case CodeBodyEmpty extends RuleId("stmt-code-body-empty")
  case ForeachElementEmpty extends RuleId("stmt-foreach-element-empty")
  case TypeShouldBeCapitalized extends RuleId("type-should-be-capitalized")
  case TypeRedefinesBuiltin extends RuleId("type-redefines-builtin")
  case TypeRedundantCaseVariant extends RuleId("type-redundant-case-variant")
  case StateNameCollidesWithRecord extends RuleId("state-name-collides-with-record")
  case FunctionNoStatements extends RuleId("func-no-statements")
  case IncludeNoContent extends RuleId("module-include-no-content")
  case IncludeNoSource extends RuleId("module-include-no-source")
  case ImportNoPath extends RuleId("module-import-no-path")
  case ImportExtension extends RuleId("module-import-extension")
  case CorrelationSetsNoFields extends RuleId("proj-correlation-sets-no-fields")
  case CorrelationNameCollision extends RuleId("proj-correlation-name-collision")
  case CorrelationMustYieldCommand extends RuleId("proj-correlation-must-yield-command")
  case ProjectorNoRecordType extends RuleId("proj-no-record-type")
  case ProjectorNotOneHandler extends RuleId("proj-not-exactly-one-handler")
  case SourceHasInlets extends RuleId("stream-source-has-inlets")
  case SourceNoOutlets extends RuleId("stream-source-no-outlets")
  case SinkNoInlets extends RuleId("stream-sink-no-inlets")
  case SinkHasOutlets extends RuleId("stream-sink-has-outlets")
  case FlowNoInlets extends RuleId("stream-flow-no-inlets")
  case FlowNoOutlets extends RuleId("stream-flow-no-outlets")
  case MergeTooFewInlets extends RuleId("stream-merge-too-few-inlets")
  case MergeNoOutlets extends RuleId("stream-merge-no-outlets")
  case SplitNoInlets extends RuleId("stream-split-no-inlets")
  case SplitTooFewOutlets extends RuleId("stream-split-too-few-outlets")
  case RouterTooFewInlets extends RuleId("stream-router-too-few-inlets")
  case RouterTooFewOutlets extends RuleId("stream-router-too-few-outlets")
  case ErrorSinkType extends RuleId("stream-error-sink-type")
  case DomainSinglyNested extends RuleId("domain-singly-nested")
  case DomainNoAuthor extends RuleId("doc-domain-no-author")
  case SagaTooFewSteps extends RuleId("saga-too-few-steps")
  case SagaStepNamesNotDistinct extends RuleId("saga-step-names-not-distinct")
  case SagaStepNeedsRevert extends RuleId("saga-step-needs-revert")
  case ByNamesWrongField extends RuleId("msg-by-names-wrong-field")
  case IdentifierEmpty extends RuleId("name-identifier-empty")
  case ContainerShouldHaveContent extends RuleId("def-container-should-have-content")
  case MetadataEmpty extends RuleId("doc-metadata-empty")
  case NoDescription extends RuleId("doc-no-description")
  case BriefTooShort extends RuleId("doc-brief-too-short")
  case DescriptionDeclaredEmpty extends RuleId("doc-description-declared-but-empty")
  case DescriptionEmpty extends RuleId("doc-description-empty")
  case DescriptionInvalid extends RuleId("doc-description-invalid")
  case TermDefinitionTooShort extends RuleId("doc-term-definition-too-short")
  case OptionNameTooShort extends RuleId("opt-name-too-short")
  case NonPositiveDuration extends RuleId("value-non-positive-duration")
  case OptionWrongArity extends RuleId("opt-wrong-arity")
  case OptionMisplaced extends RuleId("opt-misplaced")
  case OptionUnrecognized extends RuleId("opt-unrecognized")
  case EnumeratorCapitalization extends RuleId("type-enumerator-capitalization")
  case RangeMinTooSmall extends RuleId("type-min-too-small")
  case RangeMaxTooLarge extends RuleId("type-max-too-large")
  case FieldShouldBeLowercase extends RuleId("field-should-be-lowercase")
  case MessageFieldShouldBeLowercase extends RuleId("field-message-should-be-lowercase")
  case NegativeMinCardinality extends RuleId("type-negative-min-cardinality")
  case NegativeMaxCardinality extends RuleId("type-negative-max-cardinality")
  case MinExceedsMax extends RuleId("type-min-exceeds-max")
  // Reid, 2026-11-23, when `T{n,m}` gained a source spelling: `T{,0}` can hold nothing.
  case RangeMaxZero extends RuleId("type-range-max-zero")
  case IdNamesNonProcessor extends RuleId("type-id-names-non-processor")
  case WholePartPositive extends RuleId("type-whole-part-positive")
  case FractionPartPositive extends RuleId("type-fraction-part-positive")
  // Supplied BY THE CALLER of `checkNonEmptyValue`/`checkNonEmpty`, whose own rule this is. The
  // fallback for a caller that has no more specific rule to name.
  case EmptyContent extends RuleId("def-empty-content")
  case EntityNoStates extends RuleId("entity-no-states")
  case FigmaUnavailable extends RuleId("doc-figma-unavailable")
  case VerbModalityMismatch extends RuleId("app-verb-modality-mismatch")
  case MenuHasNoChoice extends RuleId("app-menu-has-no-choice")
  case GroupUnreachable extends RuleId("app-group-unreachable")
  case CrossContextReference extends RuleId("ref-crosses-context-boundary")
  case ClauseNoStatements extends RuleId("handler-clause-no-statements")
  case OutputShowsWrongKind extends RuleId("app-output-shows-wrong-kind")
  case InputSendsWrongKind extends RuleId("app-input-sends-wrong-kind")
  // 2026-11-13: diagnostics that built a `Message(...)` (or called a `Messages.*` factory)
  // directly, bypassing the `add*` helpers whose `ruleId` is required, so they had NO id.
  // Found when synapify could not name "has only empty handlers". Texts and kinds unchanged;
  // `DiagnosticCallSitesHaveRuleIdsTest` stops the bypass recurring. (The field-name site reuses
  // `field-should-be-lowercase`: same rule, another site.)
  case EntityEmptyHandlers extends RuleId("entity-empty-handlers")
  case EntityFsmTooFewStates extends RuleId("entity-fsm-too-few-states")
  // Since 2.8.0 (BACKLOG [2.20]) a COMPLETENESS warning, emitted only when other states have
  // handlers; an entity with none anywhere is `entity-no-handlers`, once.
  case EntityStateNoHandlers extends RuleId("entity-state-no-handlers")
  // NOT EMITTED since 2.8.0 (BACKLOG [2.20]): it double-reported `entity-no-handlers`. Kept as a
  // case (public API); moves to `retired` at 3.0 ([5.10]).
  case EntityNoHandlersOrStates extends RuleId("entity-no-handlers-or-states")
  case MethodShouldBeLowercase extends RuleId("field-method-should-be-lowercase")
  case MethodArgShouldBeLowercase extends RuleId("field-method-arg-should-be-lowercase")
  case PatternInvalidRegex extends RuleId("type-pattern-invalid-regex")
  case SagaStepUncompensated extends RuleId("saga-step-uncompensated")
  case SagaStepTooManyFailPoints extends RuleId("saga-step-too-many-fail-points")
  // BACKLOG [2.21]: a finite-state-machine entity whose handlers (entity or state) never transition.
  case EntityFsmNoTransitions extends RuleId("entity-fsm-no-transitions")
  // BACKLOG [1.32] (Reid, 2026-11-20): calendar and cron schedules.
  case ScheduleDayOutOfRange extends RuleId("value-schedule-day-out-of-range")
  case ScheduleDateNeverExists extends RuleId("value-schedule-date-never-exists")
  case ScheduleIntervalNotPositive extends RuleId("value-schedule-interval-not-positive")
  case ScheduleDuplicateWeekday extends RuleId("value-schedule-duplicate-weekday")
  case ScheduleTimeOutOfRange extends RuleId("value-schedule-time-out-of-range")
  case ScheduleDaySkipsMonths extends RuleId("value-schedule-day-skips-months")
  case CronMalformed extends RuleId("value-cron-malformed")
  case TimeZoneMalformed extends RuleId("value-time-zone-malformed")
end RuleId

object RuleId:

  /** Codes that were emitted by some released version and have since been withdrawn.
    *
    * A code here must never be attached to a different rule: a consumer suppressing it, or a
    * migration script keying on it, would silently change meaning. Retiring is FREE; reusing is
    * not, so when in doubt retire.
    *
    * Empty today because no rule has yet been withdrawn.
    */
  /** Rules whose messages must NOT block code generation, whatever their kind.
    *
    * **An exception list, deliberately, rather than a severity change.** `KindOfMessage.isGenerable`
    * reasons per KIND -- a StyleWarning does not change the model's meaning, a MissingWarning names
    * something that cannot be generated, and so on -- and that ladder stays honest. A rule lands
    * here when the author has ruled that a generator can proceed anyway, because the generator has
    * a sanctioned default for what the model left unsaid.
    *
    * `saga-no-timeout` is the first (Reid, 2026-09-08): *"there should be a default for the
    * `--default-timeout` option (say, 1 hour?) ... `saga-no-timeout` shouldn't block code
    * production, which makes it an exception to the usual `isGenerable` logic."* Demoting it to a
    * StyleWarning was the simpler fix and was declined -- it would assert the absent bound does not
    * change the model's meaning, when the bound decides when compensation fires, and every
    * riddl-models `.conf` sets `show-style-warnings = false`, so the whole corpus would have
    * stopped seeing it.
    *
    * **The bar for adding one is a DEFAULT the generator can defend**, not merely a wish to
    * proceed. Without one the generator is inventing behaviour the model never stated, which is
    * what `isGenerable` exists to prevent.
    */
  val nonBlocking: Set[RuleId] = Set(
    SagaNoTimeout,
    // Reid, 2026-10-16: the default is the model as written -- both copies are delivered.
    DuplicateSendSameOutlet
  )

  val retired: Set[String] = Set(
    // Published in 2.0.0-rc.25 on `checkAssignable`'s wrong-entity arm, which now answers to
    // `stmt-id-entity-mismatch` -- the name that says what it means. Retired rather than reused:
    // a consumer suppressing it, or keying a migration on it, must not have it silently come back
    // attached to a different rule.
    "stmt-id-type-mismatch",
    // AR9's "an implied outlet carries one type" Error (2026-09-07 to 2026-09-11). Implied adaptor
    // ports were abolished ([1.25]); an adaptor now DECLARES its outlet, typed with an alternation
    // when it emits several types, and there is no implied port left to be ambiguous about.
    "adaptor-implied-outlet-ambiguous"
  )

  /** The closed set of subject prefixes -- the kind of thing a rule is ABOUT.
    *
    * Closed on purpose. A prefix a reader can guess is worth more than one that is precisely
    * accurate, so a new rule joins an existing bucket unless it genuinely belongs to none; adding a
    * subject is a deliberate act, reviewed like any other API change. `RuleIdTest` fails on a code
    * whose prefix is not here, which is what stops the vocabulary drifting one rule at a time.
    */
  val subjects: Set[String] = Set(
    "adaptor", "app", "bast", "constant", "context",
    // `def` is the generic bucket: a rule that applies to ANY definition rather than to one kind
    // of thing -- "this container should have content", "this is empty". Deliberately last resort;
    // a rule that can name its subject should.
    "def", "doc", "domain", "entity", "epic", "field", "func",
    "handler",
    "invariant", "module", "msg", "name", "opt", "proj", "ref", "repo", "saga", "state", "stmt",
    "stream", "type", "use", "value"
  )

  /** Codes that PREDATE the subject-prefix scheme and are exempt from it.
    *
    * These twelve shipped as deprecation codes before rule ids were generalized, and a published
    * code means the same thing forever -- so `shape-keyword` and `abstract-type` keep spellings
    * that no longer say what they are ABOUT. Renaming them to fit the scheme would be an API break
    * for exactly zero benefit to the reader of an existing migration script.
    *
    * **Nothing may be added here.** It is a closed record of history, not an escape hatch: a new
    * rule that cannot find a subject needs a subject added, not an exemption.
    */
  val grandfathered: Set[String] = Set(
    "state-is-record", "prompt-statement", "send-to-inlet", "bare-string-condition",
    "anonymous-nebula", "shape-keyword", "abstract-type", "single-alternation",
    "entity-option-to-intention", "type-first-aggregate", "connector-option-to-intention",
    "quoted-constant-literal"
  )

  /** Lookup by published code, for a consumer parsing `--fix-rule <id>` or a suppression list. */
  lazy val byCode: Map[String, RuleId] = values.map(r => r.code -> r).toMap

  def parse(code: String): Option[RuleId] = byCode.get(code)

  /** Every deprecation rule, DERIVED. The predecessor to this enum kept a hand-maintained list
    * beside the definitions, and twice a code was defined but never added to it -- so an
    * "exhaustive" migration report silently omitted a whole family for months. Nothing to forget
    * here.
    */
  lazy val deprecations: Seq[RuleId] = values.filter(_.deprecates).toSeq

  /** Every rule whose fix is a pure span replacement, as code -> replacement text. */
  /** Rules whose fix is a CONSTANT replacement, as code -> text.
    *
    * A computed fix cannot appear here -- its replacement depends on the matched text, which a
    * `Map[String, String]` has no way to express. Omitting it is the honest answer: a consumer
    * reading this map gets replacements it can apply blindly, and `validate --fix` (which has the
    * matched span) applies the computed ones itself.
    */
  lazy val mechanicalReplacements: Map[String, String] =
    values.flatMap(r => r.mechanicalFix.flatMap(_.constantText).map(r.code -> _)).toMap

  /** Every rule with any mechanical fix, constant or computed. What `validate --fix` acts on. */
  lazy val fixable: Map[String, Fix] =
    values.flatMap(r => r.mechanicalFix.map(r.code -> _)).toMap

  /** The subject prefix -- the part before the first `-`. Lets a consumer select a whole family. */
  extension (r: RuleId) def subject: String = r.code.takeWhile(_ != '-')
end RuleId
