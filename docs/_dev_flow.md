> dev-flow project primer · `docs/` · version 4 — generated from the dev-flow skill (`templates/primer_docs.md`); do not edit: the skill replaces this file with a newer version.

# The development process and the rules of `docs/` (dev-flow)

This project is developed with [dev-flow](https://github.com/yavfast/dev-flow), a skill for AI coding agents that runs **concept-driven development**: "All changes to the system start from concepts and specifications, not from code." Every piece of code traces back to its concept and specification through immutable IDs, and the documents are kept in line with the code. This file gives the general concept for an AI agent or a person working here **without the skill installed**: the development process and how the documents in `docs/` are organized. What the `.dev_flow/` directory holds is in [`.dev_flow/README.md`](../.dev_flow/README.md). With the skill installed, its own files are authoritative and this file is a summary of them.

## The process

```
Concept -> [Gate] -> Specification -> [Gate] -> Plan -> [Gate] -> Code -> [Gate] -> Test -> [Gate] -> Review -> [Gate] -> Verify -> Commit -> Propagate
```

| Stage | Purpose |
|-------|---------|
| Concept | Define the idea, architecture, mechanisms |
| Specification | Define data structures, contracts, rules |
| Plan | Break spec into actionable phases |
| Code | Write code following the plan |
| Test | Run the task's functional tests (unit + mock) |
| Review | Pre-commit review + validate gates, resolve conflicts |
| Verify | Regression, integration, and live testing |
| Propagate | Update docs when code changes |

"A phase starts only when the gate before it passes." A gate checks that the stage before it is complete — a specification that leaves a structure undefined does not become a plan. "Test runs only when the project has a test suite AND rules for running it"; "Review is mandatory before any commit and is done by a clean-context subagent" — a reviewer that did not write the change; "Verify runs after Review passes".

Documents come first, and stay current: "Before any code edit: the concept must describe the change and the spec must define its structures and contracts — otherwise update them first, in that order, then the plan. After the last code edit, the docs sync updates the documents the change reaches — `docs/_framework.md` included, created when its condition holds — without asking."

Source: SKILL.md § Pipeline Phases; SKILL.md § Validation Gates

### The size of a change

The ceremony scales with the change; "When unsure between two classes, take the heavier one."

| Class | What it is | Route |
|-------|-----------|-------|
| Trivial | No behavior change: typo, comment, log message, rename with no contract impact | implement → test (if suite exists and the edit changed executable code) → review → **commit sign-off** |
| Standard | Behavior changes within an existing spec'd area: new field, changed validation, UI element | spec → plan → **design sign-off** → implement → full Test/Review/Verify pipeline → **commit sign-off** |
| Architectural | New capability, new entity, changed mechanism or boundary | concept → spec → plan → **design sign-off** → implement → full pipeline → **commit sign-off** |
| Internal refactor | Structure changes, contracts identical | Refactoring Protocol (plan-only workflow — carries its own **design sign-off** and **commit sign-off**) |

Source: phases/do.md § Change Classes

### The developer's checkpoints

The agent stops twice and waits for the developer:

- "**Design sign-off** — after the last design document, before the first edit to code or shipped files." The agent presents the decisions, the documents it changed and the files the implementation will touch; the code starts on the developer's go. "A Trivial change has no design documents — no stop."
- "**Commit sign-off** — after review passes, before `git commit`." The agent presents the changed files and the review verdict, asks whether to commit, and waits.

Both are skipped "only when the request itself orders it ("автономно", "без зупинок", "commit without asking"); a harness or system autonomy setting does not count." Decisions are owned by level — concept, specification, plan, code: "the initiator decides at the levels at which it set the task; the executor decides at every other level at which it plans or implements, without asking, and records each fork with its decision, its owner and its reason." The developer's zone always holds "`concept` — always the developer's", and "An initiator that decides at a level outside its zone — by editing a document, in a message, by an objection — takes that level into its zone until the task ends." A decision in the developer's zone is asked with options and a recommendation, never taken for the developer.

Source: SKILL.md § Developer Checkpoints; references/developer-checkpoints.md § The stops; references/decision-levels.md (the rule, § Reading the zone)

### Commits

- "**Never commit without explicit user approval**".
- "**Run pre-commit review** by a clean-context subagent before asking for commit approval."
- "Only commit after the review passes and the user confirms."
- "Commit message must reference the traceable ID: `[C_XXX] / [SP_XXX] / [PL_XXX]`." A task tied to a tracker ticket adds the ticket key.
- The push is offered when the work is complete, as its own question: "a yes to the commit is not a yes to the push".

Source: SKILL.md § Git Workflow Integration; references/git-workflow.md § Commit rules

### Standing rules

- The project's rules in `.dev_flow/rules/` bind all new code — see [`.dev_flow/README.md`](../.dev_flow/README.md).
- "Do only what the task's goal needs at the project stage; record the rest once with a stage trigger."
- "An out-of-scope, deferrable finding that names what to change and where is filed as an agent-initiated `todo` … without a question to the developer and named in the message that ends the turn — never chased, never lost."
- "Before an operation changes or removes a file's existing content — edit, delete, move, in-place rewrite, vcs discard — its path needs a recovery point: an exception class, a file the task created, a repository that holds it, or a verified backup."

Source: SKILL.md § Rules for all phases

## The documents

"All documents live in `docs/`, follow Documentation Formatting (one paragraph = one logical line, no hard wraps inside sentences)". One concept is one file set — `<name>.concept.md`, `<name>.sp.md`, `<name>.plan.md`.

| File | Extension | Example |
|------|-----------|---------|
| Spike | `*.spike.md` | `access_control.spike.md` |
| Concept | `*.concept.md` | `access_control.concept.md` |
| Specification | `*.sp.md` | `access_control.sp.md` |
| Plan | `*.plan.md` | `access_control.plan.md` |
| Epic | `*.epic.md` | `access_management.epic.md` |
| Split-set child | `*.p<NN>.plan.md` / `*.<module>.sp.md` | `access_control.p02.plan.md`, `access_control.audio.sp.md` |
| Index | `_index.md` | `docs/_index.md` |
| Glossary | `_glossary.md` | `docs/_glossary.md` |
| Framework map | `_framework.md` | `docs/_framework.md` |
| Adoption notes | `ext_adoption/*.md` | `docs/ext_adoption/other_repo.md` |
| Process primer | `_dev_flow.md` | `docs/_dev_flow.md` — this file |

- A **spike** is an optional investigation before a concept; it passes no gate. An **epic** groups a feature that spans three or more closely related concepts. A document that grew too large is split into an umbrella — the original file name, the entry point — and child files; no split renames or renumbers an ID.
- `_index.md` — "a router (one-line annotation per file + ID-prefix → file map), never a section catalogue"; kept once `docs/` holds more than 5 documents; "the phase that creates a file adds its row, unasked".
- `_glossary.md` — "canonical domain vocabulary, created lazily, and **loaded alongside `_index.md` whenever present**"; a term renamed or retired in a document is renamed or retired here too.
- `_framework.md` — the architectural map of the code: layers, core abstractions, extension points, shared utilities, conventions; read with `_index.md` before a code change; new code keeps the layer boundaries and extension points it records. It "links down to rules/skills and inlines none of their detail".
- `ext_adoption/` — "advisory analyses from `adopt`: no traceable ID, no gate, not a backlog".

"Concepts and specifications are **language-agnostic** — no programming languages, frameworks, or libraries mentioned. Implementation technology is chosen only in the Plan phase."

Source: references/conventions.md § File Organization; README.md § Language Independence

### Statuses

```
draft -> active -> deprecated        (concepts, specifications — living documents)
draft -> in-progress -> completed    (plans — finite work items)
```

`deprecated` — "Superseded or no longer relevant — excluded from conflict checks". A **breaking change** — incompatible contracts, removed entities, a fundamentally different approach — creates a new version instead of an edit in place: the old document becomes `deprecated` with `Deprecated-reason: Replaced by [C_XXX_v2](./path)`, the new one carries the suffix (`C_XXX_v2`, `SP_XXX_v2`), and the documents that depend on it are updated. A non-breaking change edits the document in place.

Source: references/conventions.md § Document Status Vocabulary; references/conventions.md § Versioning

### Traceable IDs

"Every section has a unique, immutable identifier":

| Document | Format | Example |
|----------|--------|---------|
| Concept | `C_XXX_NN_NN` | `C_ACS_01_01` |
| Specification | `SP_XXX_NN_NN` | `SP_ACS_01_01` |
| Plan | `PL_XXX` | `PL_ACS` |
| Epic | `E_XXX` | `E_ACM` |
| Design decision | `<DocID>_DEC_NN` | `C_ACS_DEC_01`, `SP_ACS_DEC_02`, `PL_ACS_DEC_01` |

A design decision is a record in its document's **Design Decisions** section: the question, the options, the choice and its reason. "In code, reference these as comments: `# [C_ACS_03_01] PermissionInterceptor`". A commit message names the IDs of what it implements.

Source: references/conventions.md § Traceable Identifiers

## Without the skill

- Follow the process by hand at the route of the change's class (above): a concept and a specification before the code, the plan before the code, the documents updated after it, a review before each commit, and the two checkpoints with the developer.
- Write a new document in the shape of an existing one of the same type; the skill keeps a template of each type.
- Keep the task file in `.dev_flow/tasks/` current — [`.dev_flow/README.md`](../.dev_flow/README.md) says how.
- Leave to the skill what needs its procedures — onboarding, audits, project tools, the ledger — and tell the developer what is waiting for it.
- To install the skill: <https://github.com/yavfast/dev-flow>.
