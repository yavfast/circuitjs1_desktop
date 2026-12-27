# Task: An import tells which settings it does not know

> **Task ID:** `task_20261227_143000_import-settings`
> **Created:** 2026-12-27 14:20
> **Last updated:** 2026-12-27 14:55
> **Status:** `done`
> **Contributors:** `main`
> **Autonomy:** `checkpoints`

## Current Work Item

| Field | Value |
|-------|-------|
| **Document** | [agent-api.sp.md](../../docs/agent-api.sp.md) §02_03, §03_03, §03_04; [io-framework.sp.md](../../docs/io-framework.sp.md) §02_04 |
| **Pipeline phase** | `review` |
| **Traceable ID** | SP_AGA, SP_IOF |

## Intent

- **Goal (why):** an agent that gives the time step a wrong name must not get a result at 5 us that looks right
- **Target state:** «Ок. Виправ це зараз» — to the finding that `circuit_import` ignores a wrong name of the time step in silence
- **Expected result:** the import names what it does not know and lists the valid keys

## Subtasks

### Subtask: Unknown and wrong settings
> Author: `main` — Created: 14:20 — Last updated: 14:55 — Status: `done`

**Cause:** `JsonCircuitImporter.parseSimulation` reads the known keys one by one; nothing looked at the rest.

**Decisions:**
- **Error or warning.** An AgentCircuit with an unknown key is refused (`unknown_property`), as with the properties of an element. A JSON text may be a file of the user: it loads, with `import_setting_invalid`. A value of the wrong kind or unit is that warning in both.
- **Beside `elements`.** The same mistake one level up is refused too; what `getCircuit` adds (`total`, `nextOffset`, `modelsTruncated`) stays accepted.
- **Unit.** `"20 foo"` was read as 20 fs. The check is in the import (`UnitValues`), `UnitParser` is unchanged: elements read their files with it.
- **Save.** A user's file with such a setting counts as read in part, so Save asks for a name.

**Progress:**
- [x] Code, specifications, agent texts, the examples of EXPORT_CJS.md, which showed keys that were never read
- [x] Live scenarios agent_friction (6 new checks), agent_edit, json_models, agent_echo, agent_files, agent_defects, agent_catalogue; MCP unit tests; consistency of the agent texts; the app on a virtual screen
- [x] Review by a clean subagent: no must, 5 should, 4 nit; all applied
- [x] Commit sign-off — the developer answered «ok»
- [x] Commit

**Known:** `json_roundtrip` fails, as recorded on 2026-12-25 in task_20261225_093000_example-updates; it was not compared with a build without this change.
