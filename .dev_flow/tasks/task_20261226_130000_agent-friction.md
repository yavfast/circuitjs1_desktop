# Easier tools for AI agents

**Task ID:** task_20261226_130000_agent-friction
**Status:** `done`
**Started:** 2026-12-26 11:00
**Last updated:** 2026-12-26 11:15
**Autonomy:** full — «Продовжуй далі в автономному режимі. Роби все, що вважаєш за потрібне у цьому проєкті.»; this task: «Паралельно можеш вдосконалювати інструменти для ші-агентів»
**Source:** TD_20261226_130000_agent-friction
**Contracts:** [SP_AGA_01_05](../../docs/agent-api.sp.md#SP_AGA_01_05), [SP_AGA_01_09](../../docs/agent-api.sp.md#SP_AGA_01_09), [SP_AGA_02_01](../../docs/agent-api.sp.md#SP_AGA_02_01), [SP_AGA_02_07](../../docs/agent-api.sp.md#SP_AGA_02_07), [SP_AGA_02_09](../../docs/agent-api.sp.md#SP_AGA_02_09), [SP_AGA_02_10](../../docs/agent-api.sp.md#SP_AGA_02_10), [SP_MCP_01_04](../../docs/mcp-server.sp.md#SP_MCP_01_04)

## Problem

A helper did seven jobs with the MCP tools alone. It read zeros from a circuit that had not run, could not find the DC operating point, guessed which pin of a flip-flop is the clock, tuned a property that the simulation ignores and compared values one call pair at a time.

## Decisions

- A sweep runs on a hidden copy of the document (`DocumentManager.openWorkingCopy`), not in the document with the value put back afterwards: nothing to restore, no busy tab, a save or an edit meanwhile sees the user's own values.
- Every value of a sweep gets a fresh copy, made from one state taken at the call: a reset does not clear everything (the contents of an SRAM).
- `read` before a timestep keeps its values and warns: the values of an unsolved circuit are still wanted for `t` and for sources, and a rejection would break callers.
- Pin names stay as they are (`pin4`): circuits and marks name them. What the symbol shows goes to `pinNotes`.
- `OpAmp.gbw` stays a property (files have it) and says that it is not simulated.
- Hints get the tool names in the MCP server, in one table; the page API keeps its own names.

## Progress

- [x] Spec, code, MCP schemas and texts, skill (toolsVersion 1.4)
- [x] Live scenario `agent_friction`; server unit tests
- [x] Neighbours: agent_catalogue, agent_edit, agent_run, agent_docs, agent_connect, agent_history, agent_bg, agent_models, agent_models_sub, agent_echo, agent_files, agent_defects, agent_freerun, user_run, operating_point, mcp_browser, mcp_dialog; MCP end to end (tools, files); the skill against the running program
- [x] Review by a clean subagent: two rounds; four must-fix in the sweep (own models, state between values, no answer when the setup throws, closing the document) fixed; commit

## Current Work Item

**Next:** none

## Activity

- 2026-12-26 12:00 `main` — code, scenario and documents done
- 2026-12-26 11:15 `main` — review findings fixed, committed
