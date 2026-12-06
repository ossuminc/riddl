# RIDDL Message → Suggestion Reference

This document maps every diagnostic message the **validation** and
**resolution** passes can generate to the remediation **suggestion**
(a.k.a. tip) attached to it. Placeholders such as `${name}` mirror the
interpolated values used in the actual code.

## How suggestions work

- Every `Messages.Message` carries an optional `suggestion: String` field.
- A suggestion is **retained and rendered** (as a `Suggestion:` line appended
  by `Message.format`) **only when `CommonOptions.provideTips` is enabled**
  (`riddlc --provide-tips …` or `riddlc advise …`). Otherwise the
  `Messages.Accumulator` strips it, so default output is unchanged.
- This replaces the former `AIHelperPass`. Any pass can attach a suggestion at
  the point it creates a message.

Rows are grouped by source file. The message column abbreviates very long
texts; the suggestion column is verbatim. (This file is a reference/AI-training
artifact, so table rows exceed the usual 80-column limit.)

---

## Resolution — `passes/.../resolve/ResolutionPass.scala`

| Generated message (with placeholders) | Suggestion (with placeholders) |
|---|---|
| `Invalid result from findAnchorInSymTab(${topName}, …)` (Severe) | This is an internal RIDDL resolver error; please report it with the model that triggered it. |
| `Invalid result from findAnchorInParents(${topName}, …)` (Severe) | This is an internal RIDDL resolver error; please report it with the model that triggered it. |
| `PathId is empty; this should already be checked in resolveAPathId` (Severe) | This is an internal RIDDL resolver error; please report it with the model that triggered it. |
| `Path '${pathId}' resolved to ${foundDef}, in ${container}, but ${article(referTo)} was expected` | `'${pathId}' points at the wrong kind of definition. Point it at ${article(referTo)} instead, or rename the reference to match the intended ${referTo}.` |
| `Path '${pathId}' was not resolved … and it should refer to ${article(referTo)}` | `Define ${article(referTo)} named by '${pathId}', or correct the path so it names an existing ${referTo} reachable from this scope (try a fully-qualified path like 'Domain.Context.Name').` |
| `All alternates of \`${typeEx}\` must be ${kind} aggregates` | `Declare every alternative as ${article(kind)} aggregate, e.g. 'type X = ${kind} { ??? }'.` |
| `Type expression \`${typeEx}\` needs to be an aggregate for \`${kind}\`` | `Declare the referenced type as ${article(kind)} aggregate, e.g. 'type X = ${kind} { ??? }'.` |
| `Type expression \`${typEx}\` is not compatible with keyword \`${useCase}\`` | `Declare the type with the matching aggregate use case so it is compatible with \`${useCase}\`, e.g. 'type X = ${useCase} { ??? }'.` |
| `Type expression \`${typeEx}\` needs all elements to be a graph type for keyword \`graph\`` | Make every alternative a graph type, e.g. 'type X = graph of NodeType'. |
| `Type expression \`${typEx}\` needs to be a table for keyword \`table\`` | Declare the referenced type as a table, e.g. 'type X = table of RowType'. |
| `Path reference '${pid}' is ambiguous. Definitions are: …` | `Disambiguate '${pid}' with a more specific, fully-qualified path (e.g. 'Domain.Context.Entity.Name') so it matches exactly one definition.` |
| `'${path}' is not a field of the envelope '${envelope}', and not every message that can reach this 'on other' carries '${field}': ${members} lack it / carry it as a different type` (Error, `handler-on-other-field-not-common`) | `Handle the differing messages in their own 'on <kind> <Message>' clause so they never reach 'on other', add '${field}' to them with the same type, or read only fields common to all of ${members}.` |

## Resolution — `ReferenceMap.scala` / `UsageResolution.scala` / `SymbolsPass.scala`

| Generated message (with placeholders) | Suggestion (with placeholders) |
|---|---|
| `Path Id '${pid}' found ${x} but a ${className} was expected` | `Point '${pid}' at a ${className}, or rename the reference to match the intended ${className}.` |
| `${defn} is unused` (Usage) | `Reference ${defn} from a handler, message flow, or another definition, or remove it if it is no longer needed.` |
| `${ty} is only referenced in path identifiers; …` (Completeness) | `Declare a field or state of type ${ty} so it can actually carry data, e.g. 'field someName: ${ty.id}'.` |
| `Non implicit value with empty name should not happen` (Severe) | This is an internal RIDDL symbol-table error; please report it with the model that triggered it. |

---

## `passes/.../validate/BasicValidation.scala`

| Generated message (with placeholders) | Suggestion (with placeholders) |
|---|---|
| `An empty path cannot be resolved to ${article(T)}` | `Provide a non-empty path that names ${article(T)}, e.g. 'EnclosingScope.${T}Name'.` |
| `${ref} is empty` | `Name a message type here, e.g. '${kind} DoSomething'.` |
| `'${ref} should be one of these message types: ${kinds} but is ${article(mk)} type instead` | `Reference a type declared as one of: ${kinds}; or redeclare the target type with one of those aggregate use cases.` |
| `'${ref} should reference one of these types: ${kinds} but is a ${te} type instead` | `Point the reference at a type declared as one of: ${kinds} (e.g. 'type X = ${kind} { ??? }').` |
| `${ref} was expected to be one of these types; ${kinds}, but is ${article(kind)} instead` | `Reference a message type (${kinds}) rather than ${article(kind)}.` |
| `${defn} is overloaded with N distinct field types` (Warning) | Give the same-named fields a single consistent type, or rename them so each name maps to one type. |
| `${defn} is overloaded with N kinds` (Warning) | Rename one of the definitions so the same name does not refer to different kinds of definition. |
| `${defn} is overloaded with N distinct ${name} definitions` | `Rename or merge the duplicate ${name} definitions so each name is unique within its scope.` |
| `Identifiers must not be empty` | `Give this ${kind} a name of at least ${min} characters.` |
| `${kind} identifier '${id}' is too short. The minimum length is ${min}` (Style) | `Rename '${id}' to a more descriptive identifier of at least ${min} characters.` |
| `${name} in ${thing} should/must not be empty` (value) | `Provide a value for '${name}' in ${thing}, or remove the empty declaration.` |
| `${name} in ${thing} should/must not be empty` (list) | `Add at least one ${name} to ${thing}, or remove the empty declaration.` |
| `Path Identifier ${pid} … Cross-context references violate … bounded contexts …` (Warning) | `Add an Adaptor in ${containerContext} to translate messages from ${definitionContext}, or connect the contexts with a Streamlet (Source/Sink/Flow) instead of referencing across the context boundary directly.` |

---

## `passes/.../validate/DefinitionValidation.scala`

| Generated message (with placeholders) | Suggestion (with placeholders) |
|---|---|
| `${definition} has duplicate content names` | `Rename or remove the duplicate definitions so each name is unique within ${definition}.` |
| `${authorRef} is not defined` | Define the referenced author (e.g. 'author Name is { name is "…" email is "…" }'), or correct the author reference to name an existing author. |
| `'${id}' evaded inclusion in symbol table!` (Severe) | This is an internal RIDDL error; please report it with the model that triggered it. |
| `${container} in ${parent} should have content` (Missing) | `Add at least one definition inside ${container} (or '???' as a placeholder), or remove it if it is not needed.` |
| `Metadata in ${identity} should not be empty` (Missing) | `Add metadata to ${identity}, such as 'briefly "…"', 'described as { … }', or 'by author …'.` |
| `In ${identity}, brief description … is too long. Max is 80 chars` (Warning) | Shorten the 'briefly' text to 80 characters or fewer; move any detail into a 'described as { … }' block. |
| `For ${identity}, description … is declared but empty` (Missing) | `Add description text to the 'described as' block for ${identity}, or remove the empty block.` |
| `For ${identity}, description … has an invalid URL: ${url}` | Use a valid absolute URL for the description link, e.g. 'https://example.com/docs'. |
| `${term}'s definition is too short. It must be at least 10 characters` (Warning) | `Expand the definition of ${term} to at least 10 characters so the glossary term is meaningful.` |
| `Option ${name}'s name is too short. It must be at least 3 characters` (Style) | Use an option name of at least 3 characters. |
| `${identity} should have a description` (Missing) | `Add documentation to ${identity}, e.g. 'briefly "A short summary"' or 'described as { | … | }'.` |
| `Option '${name}' in ${identity} is deprecated since ${ver}. Use '${replacement}' instead` (Style) | `Replace option '${name}' with '${replacement}'.` |
| `Option '${name}' in ${identity} expects ${expected} argument(s) but has ${argCount}` (Warning) | `Provide ${expected} argument(s) to option '${name}'.` |
| `Option '${name}' is not typically used on ${parentKind} definitions (expected: ${validParents})` (Style) | `Move option '${name}' to one of: ${validParents}, or remove it here.` |
| `Option '${name}' in ${identity} is not a recognized RIDDL option` (Style) | `Check the spelling of '${name}' against the recognized RIDDL options, or remove it if unintended.` |

---

## `passes/.../validate/TypeValidation.scala`

| Generated message (with placeholders) | Suggestion (with placeholders) |
|---|---|
| `<regex PatternSyntaxException message>` | Correct the regular-expression syntax in this pattern (RIDDL uses Java regex syntax). |
| `Enumerator '${id}' must start with upper case` (Style) | `Start the enumerator name with an upper-case letter, e.g. '${id.capitalize}'.` |
| `Minimum value might be too small to store in a Long` (Warning) | Keep the minimum within the range of a 64-bit Long, or model the value with a different numeric type. |
| `Maximum value might be too large to store in a Long` (Warning) | Keep the maximum within the range of a 64-bit Long, or model the value with a different numeric type. |
| `Field names in aggregates should start with a lower case letter` (Style) | `Start the field name with a lower-case letter, e.g. '${lower(id)}'.` |
| `Field names in ${useCase} should start with a lower case letter` (Style) | `Start the field name with a lower-case letter, e.g. '${lower(id)}'.` |
| `Replica type expressions may not have cardinality` | Remove the cardinality from the replica's element type; a replica wraps a single replicable type. |
| `Type expression in Replica is not a replicable type` | Use a replicable element type for the replica: a mapping, sequence, set, or integer type. |
| `Minimum cardinality must be non-negative` | Use a minimum cardinality of 0 or greater. |
| `Maximum cardinality must be non-negative` | Use a maximum cardinality of 1 or greater, or leave it open (T{n,}). |
| `Minimum cardinality must not exceed maximum cardinality` | Make the minimum cardinality at most the maximum (e.g. {1,5}, or {3,3} for exactly three). |
| `A cardinality range with a maximum of 0 is a collection that can hold nothing` (Error, `type-range-max-zero`, 2026-11-23) | Give the range a maximum of at least 1, or remove the field. |
| `The whole number part must be positive` | Specify a whole-number part of at least 1 for the Decimal, e.g. 'Decimal(10,2)'. |
| `The fractional part must be positive` | Specify a fractional part of at least 1 for the Decimal, e.g. 'Decimal(10,2)'. |

---

## `passes/.../validate/StreamingValidation.scala`

| Generated message (with placeholders) | Suggestion (with placeholders) |
|---|---|
| `${streamlet} has no connections to any connector` (Completeness) | `Connect ${streamlet} to another streamlet with a connector, e.g. 'connector c is { from outlet ThisOutlet to inlet ThatInlet }'.` |
| `${source} is a source but has no downstream path to any sink` (Completeness) | Add connectors routing this source's outlet through to a sink so the data it produces is consumed. |
| `${sink} is a sink but has no upstream path from any source` (Completeness) | Add connectors routing a source's output into this sink so it receives data. |
| `The persistence option on ${connector} is not needed …` (Warning) | `Remove the 'persistent' option from ${connector}; both ends are in the same context.` |
| `The persistence option on ${connector} should be specified …` (Warning) | `Add the 'persistent' option to ${connector} since it spans a context boundary.` |
| `${connector} crosses a context boundary but arrives at an inlet of ${owner}, which is inside ${ctx}; a context is the SINK for everything entering it` (Error) | `Declare an inlet on ${ctx} itself and connect to that; let its handlers dispatch or translate inward. Or arrive at an adaptor declared toward ${far} ('from' or, for the reply to its own ask, 'to') -- the adaptor IS ${ctx}'s boundary toward ${far}, in both directions.` |
| `${connector} crosses a context boundary but leaves from an outlet of ${owner}, which is inside ${ctx}; a context is the SOURCE for everything leaving it` (Error) | `Declare an outlet on ${ctx} itself and connect it from there; route the inner definition's outlet to it within ${ctx}. Or, if this crossing is ${ctx}'s integration with ${far}, leave from an adaptor declared toward ${far} ('to' or 'from') -- the adaptor IS the boundary for that pair, in both directions.` |
| `${portlet} is not connected` (Completeness) | `Connect ${portlet} with a connector, or remove it if it is unused.` |

---

## `passes/.../validate/ValidationPass.scala`

| Generated message (with placeholders) | Suggestion (with placeholders) |
|---|---|
| `${handler} in ${parent} has no executable statements` (Completeness) | Add executable statements (tell, send, set, morph, become, reply) to the handler's on-clauses. |
| `${handler} … contains only prompt statements; …` (Completeness) | Add executable statements (tell, send, set, morph) alongside the 'prompt' statements so the handler does real work. |
| `${cmd} is a command with no fields; commands should carry data` (Missing) | `Add fields to ${cmd}, e.g. 'command X is { someField: Type }'.` |
| `${evt} is defined but no handler produces it` (Completeness) | `Send or tell ${evt} from a command handler so the event is produced, or remove the unused event.` |
| `${context} defines queries but no result types` (Completeness) | `Add a result type to ${context}, e.g. 'type XResult = result { ??? }'.` |
| `${context} defines results but no query types` (Completeness) | `Add a query type to ${context}, e.g. 'type XQuery = query { ??? }'.` |
| `${inv} is defined but not referenced by any 'require invariant' statement` (Usage) | `Reference ${inv} from a handler with 'require invariant ${inv.id}', or remove it if unused.` |
| `Empty 'on other' clause will silently discard unhandled messages` (Completeness) | Add statements to the 'on other' clause (e.g. log or error), or remove it if discarding is intentional. |
| `Inline aggregation on 'requires'/'returns' of ${definition} is deprecated` (Deprecation) | Define a named type (e.g. 'record Args is { ... }') and reference it instead. |
| `${onClause} should have statements` (Missing) | `Add one or more statements to ${onClause} (use '???' as a placeholder if needed).` |
| `Command processing in ${entity} should result in sending an event` (Completeness) | Send or tell an event from this command handler, e.g. 'send event SomethingHappened to outlet …'. |
| `Query processing in ${entity} should result in a reply or sending a result` (Completeness) | Reply with a result or send a result type from this query handler, e.g. 'reply result QueryResult'. |
| `Identifier '${id}' is too short` (let, Missing) | Use an identifier of at least 3 characters in the 'let' statement. |
| `Code statement body cannot be empty` (Missing) | Provide a non-empty code body, or remove the empty code statement. |
| `Field names should begin with a lower case letter` (Style) | `Start the field name with a lower-case letter, e.g. '${lower(id)}'.` |
| `Method names should begin with a lower case letter` (Style) | `Start the method name with a lower-case letter, e.g. '${lower(id)}'.` |
| `Method argument names should begin with a lower case letter` (Style) | `Start the argument name with a lower-case letter, e.g. '${lower(name)}'.` |
| `Type mismatch in ${connector}: …` | Make the inlet and outlet use the same type, or insert a Flow streamlet to transform between them. |
| `Unresolved PathId, ${pathId}, in ${outlet}` | `Define the type '${pathId}', or correct the outlet's type reference.` |
| `Unresolved PathId, ${pathId}, in ${inlet}` | `Define the type '${pathId}', or correct the inlet's type reference.` |
| `${type} should start with a capital letter` (Style) | `Capitalize the type name, e.g. '${typeName.capitalize}'.` |
| `${type} redefines built-in type '${typeName}'` | `Rename the type to something other than the built-in '${typeName}'.` |
| `${type} is a redundant case-variant of built-in type '${predef}'` (Style) | `Rename the type so it is not a case-variant of built-in '${predef}', or use the built-in '${predef}' directly.` |
| `${state} references an empty aggregate but must have at least one field` | `Add at least one field to the aggregate type used by ${state}, e.g. 'field someName: Type'.` |
| `${state} and ${typ} must not have the same name …` | `Rename either the state or the type so they do not share the name '${id}'.` |
| `${function} in ${parent} should have statements` (Missing) | `Add statements to the body of ${function} (use '???' as a placeholder if needed).` |
| `${handler} in ${entity} handles no commands or queries; …` (Warning) | `Add 'on command …' or 'on query …' clauses to ${handler}.` |
| `${handler} in ${repo} handles events; …` (Warning) | Move event handling to a projector; have the repository handle commands (writes) and queries (reads) instead. |
| `${handler} in ${proj} handles commands or queries; …` (Warning) | Have the projector handle events ('on event …') to build its read model instead of commands or queries. |
| `Include has no included content` | Ensure the included file exists and contains valid RIDDL content for this scope. |
| `Include has no source provided` | Provide a file path to include, e.g. 'include "entities.riddl"'. |
| `BAST load has no path specified` | Provide a .bast file path to import, e.g. 'import "model.bast"'. |
| `BAST load path '${path}' should end with .bast` (Warning) | Give the imported file a '.bast' extension. |
| `${schema} is ${kind} and should not define links` (Warning) | `Remove the links from this ${kind} schema, or change the schema kind to one that supports links.` |
| `${schema} is flat but defines N data nodes; …` (Warning) | Reduce the flat schema to a single data node, or change its kind to one that models multiple tables (e.g. relational). |
| `${schema} is a time-series schema but has no indices; …` (Warning) | Add an index on the time dimension of the time-series schema. |
| `${schema} is hierarchical … but has no links; …` (Warning) | Add links between data nodes to define the parent/child tree structure of the hierarchical schema. |
| `${schema} is a star schema … but has no links; …` (Warning) | Add links from the fact table to the dimension tables in the star schema. |
| `${schema} is graphical but has no links (edges)` (Warning) | Add links to define the edges connecting the nodes of the graphical schema. |
| `${schema} is relational … but has no links; …` (Warning) | Add links between data nodes to define foreign-key relationships in the relational schema. |
| `Link in ${schema} connects fields with incompatible types: …` | Make the two linked fields share the same type so the relationship is type-consistent. |
| `${schema} is a vector schema but defines N data nodes; …` (Warning) | Keep the vector schema to a single data node. |
| `${entity} must define at least one state` (Missing) | `Add a state to ${entity}, e.g. 'state ${id}State of ${id}Data is { ??? }'.` |
| `${entity} has only empty handlers` (Missing) | Add on-clauses to the entity's handlers, e.g. 'on command DoThing { ??? }'. |
| `${entity} is declared as an fsm, but doesn't have at least two states` | Define at least two states for the finite-state-machine entity (a state machine needs states to transition between). |
| `${entity} is declared as a finite-state-machine but its handlers contain no morph or become statements` (Completeness; `entity-fsm-no-transitions`, reads state handlers too) | Add 'morph' or 'become' statements so the FSM transitions between its states. |
| `${state} in ${entity} has no handlers.` (Completeness; only when other states have handlers) | `Add a handler to ${state} (or to ${entity}) to process messages in this state.` |
| `${state} in ${entity} has no 'on init' clause …` (Completeness) | `Add an 'on init' clause to a handler of ${state} to initialize its fields.` |
| `${state} … has an 'on init' clause but no 'set' statement …` (Completeness) | Add 'set' statements in the 'on init' clause to initialize the state's fields. |
| `${entity} has no handlers to process messages` (Completeness) | Add a handler (on the entity or its state) to process incoming messages. |
| `${entity} has no 'on query' clause; …` (Completeness) | Add an 'on query' clause so the entity's state can be read. |
| `${entity} is declared event-sourced but has one state, no transitions, and none of its ${n} events is handled anywhere else -- the journal has no reader but the entity` (Advisory) | `If only the latest row matters, this is a CRUD entity: drop \`event-sourced\`. If history matters, model what reads it -- a projector or saga handling its events.` |
| `${entity} is not event-sourced but has ${s} states, ${m} transitions, and ${k} of its ${n} events are handled by other processors -- its history is being consumed from a store that keeps only the latest row` (Advisory) | `If consumers need the history, declare the entity \`event-sourced\`; if the latest row is all they need, this is fine as written.` |
| `every one of ${entity}'s ${n} events carries its whole state and every fold copies it back; replay reproduces the last row, so the journal buys durability of the log and nothing else` (Advisory) | `If that is the intent, fine -- the log is still durable. If the history is meant to carry meaning, record what CHANGED in each event rather than the whole state.` |
| `${entity} is event-sourced, but how ${k} of its ${n} handled events change its state is stated only in prose -- their replay has no defined semantics` (Completeness) | `State each fold: in every \`on event\` clause, \`set\` the state fields the event changes from the event's fields, or compute them, instead of \`prompt(…)\`/\`do\`.` |
| `'${kw}' targets ${field}, whose type '${type}' is not a collection; only a field with a '*', '+' or '{n,m}' cardinality can be appended to or removed from` | `Give ${field} a collection type (e.g. 'Item*'), or use 'set' to replace a single value.` |
| `'remove ... where ${key} == ...' names a field the elements of ${field} do not have[; its element type '${type}' is not a record]` | `Name one of the element record's fields as the key.` / `A keyed 'remove' needs a record element type with a field to match on; for a scalar collection use 'remove <value> from field F'.` |
| `${processor} is incomplete: it handles ${types} but declares no inlet to receive them on` (Missing; every processor kind — `entity-no-inlet` for an Entity, `stream-processor-no-inlet` otherwise) | `Declare an inlet on ${processor} typed with the message it handles, or with an alternation of them. A processor receives only through its OWN inlet -- a port on its context or on a sibling does not deliver to it.` |
| `${processor} is incomplete: it transmits ${types} but declares no outlet to transmit them on` (Missing; `entity-no-outlet` / `stream-processor-no-outlet`) | `Declare an outlet on ${processor} typed with the message it transmits, or with an alternation of them. Publishing goes out the processor's OWN outlet; its context's outlet is reached only by connecting the processor's outlet onward within the context.` |
| `${entity} does not define an Id type for its identity` (Completeness) | `Define an Id type for ${entity} in its context, e.g. 'type Id = Id(${id})'.` |
| `${idType} is defined inside ${entity}; move it to the containing context …` (Completeness) | `Move ${idType} from ${entity} up to the containing context so other entities can reference it.` |
| `${idType} for ${entity} is defined outside the containing context; …` (Completeness) | `Move ${idType} into ${entity}'s context, and use adaptors for any inter-context references to it.` |
| `${type} declares 'yields ${msg}' but ${clause} never yields it` (Error, A19) | `Add a 'yield ${msg}' statement to this handler. A clause that refuses the message (with 'error' or 'require') is exempt.` |
| `yielded '${msg}' does not match declared 'yields ${declared}' of ${type}` (Error, A19) | `Yield the declared response: 'yield ${declared}'.` |
| `${entity} declares ${kw1} and ${kw2}, but ${group} intentions are mutually exclusive` (Error) | `Keep exactly one ${group} keyword before 'entity'.` — plus `'event-sourced' already implies 'persistent'.` when those two collide. |
| `${entity} is event-sourced but ${command} declares no 'yields' clause, so there is no event to record` (Error, R1) | `Declare the event it produces, e.g. 'command ${command} yields event SomethingHappened is { ??? }'.` |
| `${entity} is event-sourced and ${command} yields '${event}', but no 'on event' clause applies it on replay` (Error, R2) | `Add 'on ${event} { ??? }' to a handler of ${entity} so the event can be replayed.` |
| `${entity} is event-sourced, so '${kw}' may only appear while handling one of its own events; ${clause} handles ${why}` (Error, R3/R4) | For an `on event` clause: `Yield one of ${entity}'s own events here and '${kw}' in that event's clause.` Otherwise: `Move the '${kw}' into the 'on event' clause for the event this yields, so replay reproduces it.` |
| `${entity} is event-sourced, so 'system.${member}' may not be read in ${clause}: the clause runs again on every replay and would set a different state each time` (or `…compute a different value…` where the read does not reach state) (Error, R5) | `Read 'system.${member}' in the command handler, carry it as a field of '${event}', and read that field here.` |
| `${projector} lacks a required ${record} definition.` | `Add a record type to ${projector}, e.g. 'type ${id}Record = record { ??? }'.` |
| `${projector} must have exactly one Handler but has N` | Define exactly one handler for the projector. |
| `${projector} does not reference any repository to persist its projection` (Completeness) | `Reference a repository from ${projector}, e.g. 'updates repository SomeRepository'.` |
| `${projector} handler does not handle any events; …` (Warning) | Add 'on event …' clauses to the projector's handler to build its read model. |
| `${projector} does not persist its projection; …` (Completeness) | Add 'tell' statements in the projector's handler to write its read model to a repository. |
| `${projector} declares ${repoRef} but does not send it any messages` (Usage) | `Send messages to ${repoRef} with 'tell', or remove the unused repository reference.` |
| `${repository} should have at least one handler` (Missing) | `Add a handler to ${repository} to process commands (writes) and queries (reads).` |
| `${repository} handlers do not handle any commands or queries; …` (Warning) | Add 'on command …' (for mutations) and 'on query …' (for reads) clauses to the repository's handler. |
| `${adaptor} may not specify a target context that is the same as the containing ${c}` | `Point the adaptor at a different context than its containing ${c}.` |
| `${adaptor} should have at least one handler` (Missing) | `Add a handler to ${adaptor} to translate messages between the contexts.` |
| `${adaptor} has only empty handlers` (Missing) | Add on-clauses to the adaptor's handlers to translate messages between contexts. |
| `${adaptor} is ${direction} ${targetContext} but its handlers do not reference any message types …` (Warning) | `Reference message types from ${targetContext} in the adaptor's on-clauses.` |
| `Inbound ${adaptor} handles ${kind} '${pathId}' …, but inbound adaptors should handle events and results …` | Inbound adaptors should handle the target's output (events and results). Move command/query handling to an outbound adaptor. |
| `Outbound ${adaptor} handles ${kind} '${pathId}' …, but outbound adaptors should handle commands and queries …` | Outbound adaptors should handle the target's input (commands and queries). Move event/result handling to an inbound adaptor. |
| `Adaptor not contained within Context` | Define the adaptor inside a context. |
| `${streamlet} is a source but has N inlets; sources must have none` | Remove the inlets from the source; sources only produce data. |
| `${streamlet} is a source but has no outlets; …` | Add at least one outlet to the source so it can emit data. |
| `${streamlet} is a sink but has no inlets; …` | Add at least one inlet to the sink so it can receive data. |
| `${streamlet} is a sink but has N outlets; …` | Remove the outlets from the sink; sinks only consume data. |
| `${streamlet} is a flow but has no inlets; …` | Add at least one inlet to the flow. |
| `${streamlet} is a flow but has no outlets; …` | Add at least one outlet to the flow. |
| `${streamlet} is a merge but has N inlets; merges must have at least two` | Give the merge at least two inlets. |
| `${streamlet} is a merge but has no outlets; …` | Add at least one outlet to the merge. |
| `${streamlet} is a split but has no inlets; …` | Add at least one inlet to the split. |
| `${streamlet} is a split but has N outlets; splits must have at least two` | Give the split at least two outlets. |
| `${streamlet} is a router but has N inlets; routers must have at least two` | Give the router at least two inlets. |
| `${streamlet} is a router but has N outlets; routers must have at least two` | Give the router at least two outlets. |
| `${streamlet} should have a handler` (Missing) | `Add a handler to ${streamlet} to process streamed messages.` |
| `${streamlet} handlers do not send any messages to its outlets` (Completeness) | Add 'send' statements to the handler so the streamlet emits to its outlets. |
| `${streamlet} is a source but has no 'on init' or 'on other' clause …` (Completeness) | Add an 'on init' or 'on other' clause so the source generates data. |
| `Singly nested domains do not add value` (Style) | Merge the single nested domain into its parent, or add sibling domains to justify the nesting. |
| `Sagas must define at least 2 steps` | Define at least two saga steps so the saga coordinates a multi-step transaction. |
| `Saga step names must all be distinct` | Give each saga step a unique name. |
| `A saga step with do statements must also have revert statements, and vice versa` | Provide both 'do' and 'revert' statements for the saga step so its action can be compensated on failure. |
| `${step} do-step targets ${uncompensated} but the undo-step does not …` (Style) | `Add compensating revert statements targeting ${uncompensated} in the saga step's undo block.` |
| `${step} do-statements contain no 'tell command' to effect state changes` (Completeness) | Add a 'tell command' statement to the saga step's do-statements to effect a state change. |
| `${handler} in ${streamlet} handles messages but does not say what it does with them` (Completeness) | Say what the sink does with each message it handles: 'tell' it to an entity, 'log' it, 'put' it to an output, or give a code block. Prose alone leaves the behaviour unstated. |
| `${epic} is missing a user story` (Missing) | `Add a user story to ${epic}, e.g. 'by user SomeUser I want to … so that …'.` |
| `${user} is missing its role kind ('is a')` (Missing) | `Specify the user's role, e.g. '${id} is a "customer"'.` |
| `Sequential interactions should not be empty` (Missing) | Add interactions to the sequential block, or remove the empty block. |
| `Parallel interaction should not be empty` (Missing) | Add interactions to the parallel block, or remove the empty block. |
| `Optional interaction should not be empty` (Missing) | Add interactions to the optional block, or remove the empty block. |
| `Interactions must have a non-empty relationship` (Missing) | Describe the relationship for the interaction, e.g. '… "places" order'. |
| `${uc} doesn't define any interactions` (Missing) | `Add interactions to ${uc} describing the steps between users and the system.` |
| `${output} showing ${typRef} … is invalid because … can only send Events and Results` | Show an Event or Result here; vital definitions can only emit events and results. |
| `${input} sending ${putIn} … is invalid because … can only receive Commands and Queries` | Send a Command or Query here; vital definitions can only receive commands and queries. |
| `${c} has entities but no repository to persist them; entities are stateful and should be persisted` (Completeness) | `Add a repository to ${c}, e.g. 'repository ${c.id}Repository is { ??? }'.` |
| `${repository} answers queries but its schema declares no index, so every query reads the whole collection` (Completeness) | `Add 'index on field <Record>.<field>' to the schema of ${repository} for the fields its queries filter on. A generator emits the access method from the field's type and the target dialect; the model states only that the field is queried.` |
| `Cannot apply '${op}' to a '${leftType}' value and a '${rightType}' value` (Error, `value-arithmetic-operand-mismatch`, B4) | Arithmetic combines numbers with numbers, a String with a String under '+', a timestamp with a Duration under '+'/'-', two timestamps under '-', two Durations under '+'/'-', and a Duration with a number under '*'/'/'. Anything else -- including power, roots and math-library functions -- is 'prompt("…")'. |
| `Ordering operator '${op}' requires a numeric, timestamp or duration operand but got a ${other} value` (Error, `value-ordering-needs-numeric`; widened by B4) | Order only numeric, timestamp or duration operands; use '=='/'!=' for equality of other values. |
| `Constant '${c}' cannot be computed from '${path}', which is not a constant` / `Constant '${c}' cannot hold a ${kind}` (Error, `constant-operand-not-constant`, B4) | A constant's expression may use only literals, duration literals and other constants; move the computation to the handler that has the value. |
| `Constant '${c}' is declared '${declared}' but its expression is '${actual}'` (Error, `constant-expression-type-mismatch`, B4) | `Declare the constant as '${actual}', or change the expression.` |
| `${what} needs a collection but '${value}' is a '${type}'` (Error, `value-not-a-collection`, B5) | Name a field or value whose type is a collection -- 'T*', 'T+', 'set of T', 'sequence of T', a mapping or a table. |
| `'${table}' does not name a table of a schema in scope…` (Error, `repo-table-not-in-schema`, B2) | Name a data entry the schema declares with 'of <name> as record <R>', qualified by the schema when the repository has more than one. |
| `'${keyword}' into '${table}' needs a '${record}' but this is a '${actual}'` (Error, `stmt-store-value-not-table-record`, B2) | `Construct the record the schema stores: 'record ${record}(…)'.` |
| `'upsert' into '${table}' needs a key…` (Error, `stmt-upsert-needs-key`, B2) | `Add 'key on field ${record}.<idField>' to the schema, or use 'store' if every write is a new row.` |
| `'${field}' is not a field of '${record}', the record '${table}' stores` (Error, `stmt-update-field-not-in-row`, B2) | `Set one of: <the record's fields>.` |
| `'query' reads a repository's own storage and is only legal inside a repository` (Error, `value-query-outside-repository`, B2) | Ask the repository for what you need ('ask query … of repository …'), or move the read into the repository's handler. |
| `Argument ${which} of this yield is a prompt; a yielded event's field is usually a value the handler already has` (Advisory, `stmt-yield-argument-prompt`, B6; silent in an external context) | State it -- a message or state field, 'system.now', or an expression -- or omit the field from the event and let the fold compute it. |
| `'${text}' validates '${field}' in prose; a range or enumeration TYPE on the field would make the constructor validate it` (Style, `stmt-do-validates-a-range`, B8) | Declare the field's type as a range ('Integer(1,20)'), an enumeration ('any of { … }') or a pattern, and drop the prose -- a typed field is validated in the constructor for free. |
| `'empty' is not a value of ${subject}: '${type}' requires at least one value` (Error, `value-empty-not-allowed` / `value-empty-not-allowed-for-field`; every typed position since [1.26]) | `Only an optional ('T?'), a collection ('T*') or a range starting at zero ('T{0,n}') has an empty value. Supply a real value for ${subject}, or give it a type that can be empty.` |
| `'${what} ${expr}' ascribes a type EXPRESSION; a value is typed by a type NAME` (Error, `value-ascription-not-a-name`, [1.26]) | `Name the type -- 'type MaybeX is ${expr}' -- and write '${what} MaybeX'. Where the position already supplies the type, write no ascription at all.` |
| `'empty' in ${where} has no type: nothing here supplies one, and it names none` (Error, `value-empty-untyped`, [1.26]; since 2026-12-05 also the source of `appending`/`removing`, where `${where}` is `the collection of 'appending'` or `'removing'`) | `Name the type it is empty OF -- 'empty MaybeX', with 'type MaybeX is X?' or 'X*' -- or give the position a type.` |
| `'empty ${name}' contradicts ${subject}, which is declared '${declared}'; an ascription restates the position's type and never overrides it` (Error, `value-empty-ascription-contradicts`, [1.26]) | `Write a bare 'empty' here -- ${subject} already supplies its type.` |
| `'${kind}' puts '${value}' onto ${outlet} a second time in ${clause} (first by '${firstKind}' at ${loc}); it is delivered twice: the copies get different message ids, so no deduplication downstream will recognise them as one message` (Warning, non-blocking, `stmt-duplicate-send-same-outlet`, 2026-10-16) | `Remove one of the two statements. If both are intended, keep them knowing the receiver will see two messages.` |
| `${sender} sends ${message}, which is answered with ${answer}, but the answer cannot reach ${sender}: ${why}, so it is lost`, where `${why}` is `${sender} declares no inlet admitting it` or `no connector route carries it from ${receivers} back to ${sender}` (Completeness, `msg-answer-unreachable`, 2026-11-21) | `Give ${sender} an inlet admitting ${answer} and connect it from an outlet of ${receivers} that carries it. A '${keyword}' is published on its processor's outlets; there is no unwired return channel (CM §20.4).` |
| `this 'send' is redundant: the '${keyword}' at ${loc} already publishes the same value on ${outlet}, because a '${keyword}' is published on every outlet of its processor that admits its type; the receiver gets it twice` (StyleWarning, `stmt-send-duplicates-yield`, 2026-11-21; `${keyword}` is `yield` or `reply`) | `Remove the 'send'. The '${keyword}' alone delivers the message on ${outlet} (CM §20.4).` |
| `this 'yield' publishes ${answer} a second time: the clause creates ${entity}, whose 'on init' already publishes it as the answer; the copies get different message ids, so a receiver sees two answers` (StyleWarning, `stmt-yield-duplicates-creation`, 2026-11-23) | `Remove the 'yield'. The 'create' of ${entity} delivers the answer from its own outlets (CM §20.7).` |
| `'tell' to ${target} names no single channel: it is reachable from ${n} of ${sender}'s outlets (${outlets}), so which one it travels on is unstated` (Warning, `msg-tell-route-ambiguous`, 2026-10-16) | `Write 'send ... to outlet <O>' naming the outlet the message should take, or wire ${target} from only one of ${sender}'s outlets.` |
| `'tell' of ${type} to ${target} cannot be delivered: none of ${target}'s inlets admits it, so no route carries it there` (Error, `msg-tell-no-route-for-type`, 2026-10-21) | `Declare an inlet on ${target} whose type admits ${type}, or tell ${target} a message one of its inlets admits.` |
| `'tell' of ${type} to ${target} cannot be delivered: connectors join ${sender} to it, but every path passes through a processor that does not admit ${type} or does not pass it on, so no route carries it there` (Error, `msg-tell-no-route-for-type`, 2026-10-21) | `Wire one of ${sender}'s outlets to an inlet of ${target} that admits ${type}, or have each processor on the path handle and re-send it.` |
| `${clause} of ${proc} handles ${type}, but nothing can deliver one: ${why}, and no 'tell', 'ask' or 'forward' sends it to ${proc}`, where `${why}` is `no inlet of ${proc} admits it` or `no processor connected to ${inlets} transmits it on the outlet that feeds it` (Completeness, `msg-clause-undeliverable`, 2026-11-17) | `Have the processor upstream 'send' ${type} on the outlet connected to ${proc}, connect an outlet that carries it, or remove the clause if it is no longer needed.` |
| `${outlet} of ${proc} is connected, but ${proc} never transmits on it, so nothing ever travels its connectors` (Completeness, `stream-outlet-never-sent`, 2026-11-17) | `Add the 'send ... to outlet ${name}' that ${proc} should make, or remove the outlet and its connectors.` |
| `This 'ask' names ${query} but not its ${n} field value(s), so nothing says what is asked; the bare form is deprecated for a query with fields and will be removed in 3.0` (Deprecation, `value-ask-bare-query`, 2026-11-18) | `Supply the query's fields as a constructor does: 'ask ${queryRef}(${field} = …, …) of ${processorRef}'.` |
| `'${type}' is expected, but ${number} is a number` (Error, `value-type-mismatch`, [1.28], 2026-11-18) | `Supply a value of type '${type}', or declare the field as a numeric type.` |
| `"${text}" is not an ISO-8601 ${kind}; a ${kind} literal is written ${form}` (Error, `value-time-literal-not-iso8601`, [1.29], 2026-11-18) | `Write the ${kind} in ISO-8601 form, e.g. "2026-11-18", or use a value such as 'system.now'.` |
| `'${type}' is expected, but "${text}" is a string` (Error, `value-type-mismatch`, 2026-11-24; a `let`, `set`, `append` or `remove` whose type is a record, number or Boolean) | `Supply a value of type '${type}'; if the text describes how the value is made, write it as 'prompt("${text}")'.` |
| `'${keyword}' is not allowed in ${projector}, which owns no state to write outside a correlation` (Error, `state-set-not-allowed`, 2026-11-24) | `A projector owns no state outside its correlations: its read model lives in the repository it updates. 'tell' that repository the command that changes it, or move the '${keyword}' into a correlation's fold if it builds a partial.` |
| `${what} is required, but '${value}' may be empty` (Advisory, `value-optional-for-required`, [1.29], 2026-11-18) | `Say what happens when it is empty: supply a default with '${value} otherwise <default>', or guard it with 'when ${value} != empty then ... end' or 'require ${value} != empty'. Without either, the generator must choose.` ([1.27], 2026-11-19, names `otherwise`; 2026-11-20, names `require`, and a stated guard now SILENCES it) |
| `${what} is a collection '${expected}', but '${value}' is a single element` (Error, `value-element-for-collection`, 2026-11-30; a constructor, call, `create` or `terminate` argument, `put`, `return`, or a `set` of an inline-typed field. It replaces the optional-for-required Advisory for the same value, and a constructor argument whose field is typed by a collection NAME gets `value-argument-type-mismatch` instead, 2026-12-05) | `Write 'appending ${value} to <collection>' (or 'appending ${value} to empty <CollectionType>' when there is none yet), or supply a value whose type is a collection.` (2026-12-05, names the typed `empty`) |
| `${keyword} needs a collection but '${value}' is a mapping '${type}', which cannot be ${verb}; a mapping is read with 'at'` (Error, `value-not-a-collection`, 2026-11-30; `appending`/`removing`) | Name a field or value whose type is 'T*', 'T+' or 'T{n,m}'. |
| `${keyword} needs a 'T*', 'T+' or 'T{n,m}' collection but '${value}' is a '${type}', which cannot be ${verb}; only 'T*', 'T+' and 'T{n,m}' can be edited by 'appending' and 'removing'` (Error, `value-not-a-collection`, 2026-12-05; a set, sequence, graph, table or replica source) | Name a field or value whose type is 'T*', 'T+' or 'T{n,m}', or declare the collection with one of those cardinalities. |
| `'${op}' needs a value, but '${operand}' may be empty, and the model gives this expression no value when it is` (Advisory, `value-optional-operand`, 2026-11-23) | `Say what happens when it is empty: supply a default with '${operand} otherwise <default>', or guard it with 'when ${operand} != empty then ... end', '${operand} != empty and ...' or 'require ${operand} != empty'. Without either, the generator must refuse.` |
| `'<unit> of' takes a Duration, but '${value}' is a '${type}' value` (Error, `value-duration-units-not-duration`, [1.27], 2026-11-19) | `Give '<unit> of' a Duration -- a Duration field, a duration literal such as '30 minutes', or the difference of two timestamps.` |
| `'sum of' adds numbers, Durations or Currency, but ${what} is a '${type}'` (Error, `value-sum-not-summable`, [1.27], 2026-11-19) | `Sum a numeric field of each element with 'sum of xs as e by e.amount'. An optional value is not a number until it has a default -- write 'e.amount otherwise 0'.` |
| `'${value}' is a '${type}', which is never empty, so 'otherwise ${fallback}' is never used` (StyleWarning, `value-otherwise-never-empty`, [1.27], 2026-11-19) | `Drop 'otherwise ${fallback}', or give '${value}' a type that may be empty.` |
| `The 'otherwise' value for '${value}' ...` (Error, `value-otherwise-mismatch`, [1.27], 2026-11-19; the text is `checkAssignable`'s) | `checkAssignable`'s suggestion. A LITERAL fallback is judged by the literal rules instead, under their ids. |
| `The branches of this conditional value have no common type: '${a}' is a '${ta}' and '${b}' is a '${tb}'` (Error, `value-conditional-branch-mismatch`, [1.27], 2026-11-19) | `Give both branches the same type. Numbers of different kinds are fine (they join, as in arithmetic); anything else must match exactly.` |
| `${entity} has states but no 'on init' that morphs into one, so it starts in ${state} because that state is declared first` (or `is marked 'initial'`) `; choosing a starting state by declaration is deprecated and will be removed in 3.0` (Deprecation, `entity-init-no-morph`, 2.8.0) | `Give ${entity} an entity-level 'on init' that 'morph's into the state it starts in, chosen from the creation arguments.` |
| `'on init' in ${state} of ${entity} is deprecated and will be removed in 3.0: 'on init' is the entity's creation clause and belongs to the entity, not to a state` (plus `; here it never runs, since only the initial state's did` for a non-initial state) (Deprecation, `entity-init-in-state`, 2.8.0) | `Move it to an entity-level handler of ${entity}, and 'morph' into the state the entity starts in. A per-state action belongs in an 'on entry' clause, which runs when a morph enters that state.` |
| `'initial state ${S}' is deprecated and will be removed in 3.0: an entity no longer has an initial state` (Deprecation, parse time, `entity-initial-state-marker`, 2.8.0) | (in the message) `Its 'on init' should 'morph' into the state it starts in, chosen from the creation arguments.` |
| `'on entry' in an entity-level handler of ${entity} never runs: there is no state for it to enter` (Error, `entity-entry-misplaced`, 2.8.0) | `Put it in a handler of the state whose entry it describes. A step every transition shares belongs in each morphing clause, or in a function they call.` |
| `'on entry' in a non-initial handler of ${state} never runs: entering the state makes its initial handler live, and only a later 'become' reaches this one` (Error, `entity-entry-misplaced`, 2.8.0) | `Move it to the initial handler of ${state}, ${handler}.` |
| `'on entry' of ${state} may not 'morph': an entry that moves on at once would chain into the next state's entry` (Error, `entity-entry-morphs`, 2.8.0) | `Morph from the clause that handles the message causing the transition, and let this state's entry action stay an action.` |
| `${clause} of ${state} morphs into ${state}, the state it is already in; that changes no state, so no 'on entry' runs` (Warning, `stmt-morph-to-current-state`, 2.8.0) | `To replace ${state}'s record, 'set' it; to move the entity, morph into a different state.` |

The last row (context-with-entities-but-no-repository) is an **always-on**
completeness check (gated only by `showCompletenessWarnings`): a context that
has entities but no repository at all is incomplete because entities are
stateful and need durable storage. A placeholder `repository X is { ??? }`
counts as addressed.

---

## Advisory completeness checks (emitted only when `provideTips` is on)

These three checks were standalone proactive tips of the former
`AIHelperPass`. Because message types are often defined at *context* scope
(not inside the entity), they would false-positive on idiomatic models, so they
are advisory and fire only under `--provide-tips` / `riddlc advise`.

| Generated message (with placeholders) | Suggestion (with placeholders) |
|---|---|
| `${entity} defines no command types; …` (Completeness) | `Add a command type, e.g. 'type ${id}Command = command { ??? }'.` |
| `${entity} defines no event types; …` (Completeness) | `Add an event type, e.g. 'type ${id}Event = event { ??? }'.` |
| `Command ${cmd} in ${entity} is not handled by any on-clause` (Completeness) | `Add an on-clause for it, e.g. 'on command ${cmd.id} { ??? }'.` |
