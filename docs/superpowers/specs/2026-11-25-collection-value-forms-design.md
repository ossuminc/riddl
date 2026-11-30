# Collection value forms: `appending` and `removing`

**Source:** riddl-models task `2026-11-25-collection-values-and-collection-typed-let.md`.
**Rulings:** Reid, 2026-11-25.

## Why

The supply-chain `SupplyOrder` fold has to morph to `FullyReceivedState`, whose `receipts` is
`Receipt+`, built as "the receipts so far plus this one". Nothing in RIDDL builds a collection
with an element added or removed. The existing collection forms (`contains`, `all/any/none of`,
`count of`, `sum of`, `one of`, `each of … yielding`, `at`) only read one.

## Decided (Reid)

1. **The value forms are keyword forms**, mirroring the statements word for word:

   | form | value |
   |---|---|
   | `appending x to xs` | `xs` with `x` added |
   | `removing x from xs` | `xs` without the elements equal to `x` |
   | `removing from xs where k == v` | `xs` without the elements whose field `k` equals `v` |

   - Each form is a VALUE. `xs` is unchanged, and the result is a new collection of the same
     element type.
   - The participle marks the form as a value and not a statement.
   - A collection's structure stays unspecified, as now.
2. **Reading from a mapping stays `m at k`**, which already exists (`ref_or_lookup`). No
   `lookup`/`get` form, and no `xs where k == v` form.
3. **A bare element where a collection is expected is an Error** (for example a `Receipt`
   into a `Receipt+` field). The fix is `appending x to <collection>`, or a collection-typed
   value.
4. **Declined:**
   - `let c: type Receipt+`. A `let`'s type is already a type NAME (`type_ref`), per CM §0.3
     rule 6 / [1.26]; the remedy is `type Receipts is Receipt+`. `let` is unchanged.
   - `append`/`remove` statements on a `let` local. A `let` is a binding, not a variable,
     and the value forms make mutation unnecessary.

## Approaches considered (for the spelling)

| | form | outcome |
|---|---|---|
| **A** | `appending x to xs` (participles) | **Chosen.** Mirrors the statements, and reads as a value. |
| **B** | `xs including x` / `xs excluding x` (collection-first infix) | Rejected: "including" implies set semantics the CM leaves unspecified. |
| **C** | `append x to xs` (the statement words) | Rejected: the same words would mean a mutation at a statement's start and a value after `to`. |

Method calls (`xs.append(x)`) were the requester's first spelling. Reid chose keyword forms,
because a value path followed by `.name(…)` collides with record methods.

## Semantics (my calls, for review)

**Typing.**
- **The collection.** `xs` must have a collection type, read through names: `T*`, `T+` or
  `T{n,m}`. A `T?` is NOT a collection.
- **The element.** `x` must be assignable to `T`.
- **The keyed form.** `k` must name a field of `T`, which must be a record, and `v` must be
  assignable to that field's type. This matches the `remove … where` statement.

**Result cardinality.**
- **`appending`.** The minimum is `max(n, 1)` and the maximum is `m + 1`; an open maximum stays
  open. So `T*` and `T+` give `T+`. This is what lets a `Receipt*` partial fill a `Receipt+`
  field.
- **`removing`, both forms.** The minimum is 0 and the maximum is unchanged.

**Syntax.**
- **Not reserved.** `appending` and `removing` are recognised only where a value begins, as
  `each` is.
- **Parenthesized as an operand.** Each form is open on its right, so it is parenthesized as
  the operand of an operator (`CollectionValues.alwaysParenthesized`), as `each of … yielding`
  is.

**The bare-element Error.**
- **Where it applies.** It covers the same positions as the element type check: `set`,
  constructor and `morph … with` arguments, typed `let`, `yield`/`reply`/`tell` payload fields
  and returns.
- **Not reported.** `empty`, `prompt(…)`, and a value whose type is already a collection.
- **What it is called.** It is a new rule id, `value-element-for-collection`, with the suggestion
  `appending x to <collection>`.

**CM.**
- **Where it goes.** §40 gains the two forms.
- **Must preserve.**
  - The source collection is unchanged.
  - `removing` removes EVERY matching element, as the statement does.
- **The bare-element ruling.** It goes into §0.3 rule 6.

## Reflective surfaces (all required)

- **Parse and grammar.** Parser plus EBNF, with a TatSu fixture that shows `✓`.
- **AST.** New `Value` arm(s), and every catch-all that `Value` reaches:
  - `Finder.fieldChildren`;
  - the five walks that end in a throw (`has no arm for`);
  - `valueTypeExpr` and `operandTypeExpr`;
  - `NonDefinitionValues`;
  - `emitValue`.
- **Round trips.** Prettify round trip; BAST tag plus a `FORMAT_REVISION` bump; JSON writer
  and builder plus `JSON_COVERAGE.md`.

## Verification

- **Tests:** each canary-checked:
  - parse, type and round-trip for all three forms;
  - the result cardinality fills a `T+` field;
  - the bare-element Error, positive and negative.
- **Corpus census:** 191 entry points, before and after. The bare-element Error is expected to
  move. Report its count to Reid before committing.
- **Suites:** `; tJVM; tJS; tNative`, with 19 `Suites: completed`.
- **Handoff:** a task for ossum.tech to document the forms in the language reference.

## Left to the builder

- One AST node or two.
- The exact BAST layout.
- Fixture names.
