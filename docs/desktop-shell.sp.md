# Desktop Shell — Specification  {#SP_DSH}

> **Code:** SP_DSH
> **Status:** draft
> **Created:** 2026-12-29
> **Updated:** 2026-12-29
>
> **Concept:** [C_DSH](./desktop-shell.concept.md)
> **Depends on:** [SP_PLT](./platform-bridge.sp.md) (build variants, links and files from outside), [SP_MCP](./mcp-server.sp.md) (endpoint, tools, registry), [SP_MCB](./mcp-bridge.sp.md) (registry reader), [SP_AGA](./agent-api.sp.md) (the calls the relay carries), [SP_FBR](./browser-file-bridge.sp.md) (Save, Open), [SP_LOG](./session-logging.sp.md) (log file), [SP_USR](./user-preferences.sp.md) (stored preferences)
> **Used by:** —
> **Plan:** [desktop-shell.plan.md](./desktop-shell.plan.md)
>
> This specification defines the desktop shell with a native core: the shell seam of the page and its operations, the core events, windows and starts, the agent endpoint of a window and the agent relay, the one-time move of the old profile, the engine check, packaging and the test layers. Read it to implement the core or the page side of the seam, to add a shell operation, or to run the acceptance that removes NW.js. It names no programming language and no library; the plan does.

## Contents

- [01. Data Structures](#SP_DSH_01) — provider, errors, file results, application info, core events, endpoint status, agent call, core state, constants
- [02. Contracts](#SP_DSH_02) — the seam, file, log, window and link operations, start arguments, the agent endpoint and relay, the profile move, the engine check, packaging, test layers
- [03. Validation Rules](#SP_DSH_03) — who may call, path and name rules, endpoint preferences, links, the old store
- [04. State Transitions](#SP_DSH_04) — program, window, endpoint and profile move lifecycles
- [05. Verification Criteria](#SP_DSH_05) — functional, invariant, integration (the acceptance list) and edge-case checks
- [06. Reversibility](#SP_DSH_06) — rollback before and after the removal of NW.js
- [07. Design Decisions](#SP_DSH_DEC) — the old profile read, endpoint start, file path bound, engine floor, the way moved data enters the page, the pace of a hidden window, answers of native dialogs in a test, the language of the core's own texts

## 01. Data Structures  {#SP_DSH_01}

> Implements: [C_DSH_02](./desktop-shell.concept.md#C_DSH_02)

### 01_01. Shell provider  {#SP_DSH_01_01}

The shell seam has one interface and three providers. The page picks one at its start and keeps it until it is unloaded.

| Provider | Chosen when | Behaviour |
|----------|-------------|-----------|
| `core` | the page was opened by the native core in one of its windows | every operation of [§02](#SP_DSH_02) is carried to the core |
| `nwjs` | the page runs in the NW.js runtime | the operations are served in the page by the runtime, with the results of this specification; it exists until the acceptance ([§06](#SP_DSH_06)) |
| `none` | any other case (a plain browser, a page taken from the network) | every operation is refused with `unavailable` |

Invariants:
- The page code above the seam never asks which provider answers. It may read two things: whether a shell is available ([§02_01](#SP_DSH_02_01)), to show or hide what needs one, and `AppInfo.provider`, for text shown to the user.
- A page has exactly one provider.

### 01_02. ShellError  {#SP_DSH_01_02}

The refusal of an operation.

| Field | Type | Required | Description |
|-------|------|----------|-------------|
| code | enum | yes | one of the codes below |
| message | string | yes | a reason for the log and for a message to the user. For `io_error` it starts with the name of the system's error — `EACCES`, `EEXIST`, `ENOENT`, `ENOSPC`, `EROFS` and the like, or `E<number>` for a number the provider has no name for — then `: ` and the system's own text; callers and tests match the name only |

| Code | Meaning |
|------|---------|
| `unavailable` | the provider does not have the operation |
| `not_allowed` | the caller or an argument is outside the rules of [§03](#SP_DSH_03) |
| `invalid` | the arguments are malformed: a missing field, a wrong type, a path that is not absolute |
| `not_found` | the path does not exist, or a link on the way has no target |
| `not_regular` | the path is not a regular file |
| `too_large` | the file or the text is over the limit of the operation |
| `changed` | the write target resolves differently from the one the caller checked |
| `busy` | the window already shows a native dialog |
| `io_error` | any other failure of the system |

### 01_03. File results  {#SP_DSH_01_03}

| Structure | Field | Type | Description |
|-----------|-------|------|-------------|
| FileInfo | path | string | the requested path, normalised |
| | realPath | string | the path with symbolic links resolved |
| | size | int | size in bytes |
| FileContent | path, realPath, size | as FileInfo | |
| | text | string | the content, decoded as UTF-8 without a leading byte-order mark; an invalid sequence decodes to U+FFFD |
| WriteResult | path, realPath | string | as FileInfo, of the written file |
| | size | int | bytes written |
| PathChoice | path | string or null | the absolute path the user chose; null when the dialog was cancelled |

### 01_04. AppInfo  {#SP_DSH_01_04}

Answer of `app.hello`.

| Field | Type | Description |
|-------|------|-------------|
| provider | `core` \| `nwjs` | the provider that answers |
| name | string | the application name shown in titles |
| version | string | the application version; its one source is the manifest of the web variant ([SP_PLT_02_06](./platform-bridge.sp.md#SP_PLT_02_06)) |
| windowLabel | string | the name of this window, unique within the run of the program |
| engine | {name: string, version: string, softwareRenderer: string or null} | the engine that draws the page; `softwareRenderer` is the name of the system's renderer when it draws in software ([§02_09](#SP_DSH_02_09)), and null when it does not, when the core could not find out, and under `nwjs` |
| logDirectory | string | the directory log files are written to, with a trailing separator |
| profileMove | {state, written: int, leftOut: string[], skipped: string[], reason: string or null, oldFolder: string or null, announce: bool} | the outcome of [§02_08](#SP_DSH_02_08), the same for every window of a run except `announce`; `state` as in [§04_04](#SP_DSH_04_04), `leftOut` and `skipped` as bounded in [§01_08](#SP_DSH_01_08); `oldFolder` is the folder of the old profile the core read or tried to read (`<config home>/CircuitSimulator`), for the messages of §02_08, and null when none was found. `announce` is true in every answer to one application window — the first that says `app.hello` after the record of the move changed in this run — until the page of that window loads again, and false in every other answer: a page says `app.hello` more than once in a load, and each of its callers reads the same. Under `nwjs`: `none-found`, 0, [], [], null, null, false |

### 01_05. Core event  {#SP_DSH_01_05}

A message of the core to the page of one window. Events reach a page only after its `app.hello`. An event of a type the page has no handler for yet is kept by the seam, under every provider, and handed in order to the first handler the page registers for that type — a page may say `app.hello` before its listeners exist. The seam keeps at most 100 events of one type; one more drops the oldest.

| Type | Payload | Sent when |
|------|---------|-----------|
| `open` | `requests`: OpenRequest[] | a start gave links or files to this window ([§02_06](#SP_DSH_02_06)) |
| `close-request` | — | the user asked the system to close the window ([§02_04](#SP_DSH_02_04)) |
| `agent-call` | AgentCall | a tool of the window's endpoint needs the Agent API ([§02_07](#SP_DSH_02_07)) |

OpenRequest: `{kind: "link", value: string}` — a link or a local web address of [SP_PLT_02_08](./platform-bridge.sp.md#SP_PLT_02_08); `{kind: "file", path: string}` — an absolute path (the core turns a `file://` address into one); `{kind: "too-long"}` — a link over `LINK_MAX`.

### 01_06. EndpointStatus  {#SP_DSH_01_06}

| Field | Type | Description |
|-------|------|-------------|
| state | `disabled` \| `starting` \| `listening` \| `failed` \| `stopped` | the wire names of [SP_MCP_04_01](./mcp-server.sp.md#SP_MCP_04_01) |
| reason | string or null | for `disabled` and `failed`, the texts of [SP_MCP_02_05](./mcp-server.sp.md#SP_MCP_02_05) |
| instanceId | string or null | the `instanceId` of the window's instance record |
| host | string | the listening address asked for |
| port | int or null | the bound port |
| urls | string[] | the `urls` of the instance record; empty unless `listening` |
| toolCalls | int | tool calls handled by this endpoint since it started |
| removedRecords | int | the files of dead processes this endpoint deleted at its start: their instance records — a record only when its content matches its name — and their unfinished record files (`<pid>-<startedAtMs>.json.tmp`); 0 unless `listening`. Under `nwjs` the provider gives the length of the in-page server's list |
| registryError | string or null | why this window's instance record was not written, when the endpoint listens without one |

### 01_07. AgentCall and AgentAnswer  {#SP_DSH_01_07}

| Structure | Field | Type | Description |
|-----------|-------|------|-------------|
| AgentCall | callId | string | unique within the run of the program |
| | method | string | the name of an Agent API contract ([SP_AGA](./agent-api.sp.md)) |
| | args | JSON object | its arguments |
| AgentAnswer | callId | string | of the call it answers |
| | result | JSON object | the OperationResult ([SP_AGA_01_08](./agent-api.sp.md#SP_AGA_01_08)); absent when `error` is given |
| | error | string | the message of an exception the call ended with; absent when `result` is given |

Invariant: exactly one of `result` and `error` is present.

### 01_08. Core state  {#SP_DSH_01_08}

One JSON file `shell-state.json` in the state directory of the core: a directory of the user's data home named by the application identifier. The identifier is one constant of the core, and the directory is never the old profile's directory.

| Field | Type | Default | Description |
|-------|------|---------|-------------|
| schema | int | 1 | the version of this file |
| profileMove.state | `pending` \| `done` \| `none-found` \| `failed` \| `abandoned` | `pending` | [§04_04](#SP_DSH_04_04) |
| profileMove.tries | int | 0 | failed tries so far |
| profileMove.at | string or null | null | ISO-8601 UTC time of the last change |
| profileMove.reason | string or null | null | the reason of the last failure |
| profileMove.written | int | 0 | items written into the new store |
| profileMove.leftOut | string[] | [] | the keys the new store had no room for ([§02_08](#SP_DSH_02_08)); bounded as `skipped` is |
| profileMove.skipped | string[] | [] | the keys that did not decode in the read: at most 100 entries of at most 200 characters each; a longer list is cut, and its last entry tells how many were left out |

The file is written whole through a staging file and a rename, with user-only permissions. An absent or unparsable file counts as the defaults; an unparsable one — a file that holds no JSON, or no record of the move with a state of [§04_04](#SP_DSH_04_04) — is kept beside as `shell-state.json.damaged`, where a later one replaces it, and the next write makes the state file anew.

### 01_09. Constants  {#SP_DSH_01_09}

| Name | Value | Used in |
|------|-------|---------|
| `FILE_READ_MAX` | 10 485 760 bytes | `files.read`: the upper bound of `maxBytes` |
| `LOG_TEXT_MAX` | 1 048 576 characters | `log.append`, `log.write`: one call |
| `LINK_MAX` | 30 000 characters | [§02_06](#SP_DSH_02_06): the length the senders of links are already promised ([SP_PLT_02_09](./platform-bridge.sp.md#SP_PLT_02_09)) |
| `CLOSE_REPLY_LIMIT` | 3 s | [§02_04](#SP_DSH_02_04) |
| `AGENT_CALL_LIMIT` | 180 s | [§02_07](#SP_DSH_02_07): the limit of [SP_MCP_02_01](./mcp-server.sp.md#SP_MCP_02_01) |
| `ENGINE_FLOOR` | WebKitGTK 2.54 on Linux | [§02_09](#SP_DSH_02_09) |
| `OLD_STORE` | `<config home>/CircuitSimulator/Default/Local Storage/leveldb` | [§02_08](#SP_DSH_02_08); the config home is `$XDG_CONFIG_HOME`, else `~/.config` |
| `OLD_ORIGIN` | `chrome-extension://pgijdldanopkibmbacmkoonnhnemghoi` | [§02_08](#SP_DSH_02_08): the address the NW.js application loads its page from |
| `MOVE_STORE_MAX` | 64 MiB (67 108 864 bytes) | [§02_08](#SP_DSH_02_08): the size of the old store's directory — the plain files directly in it |
| `NEW_STORE_SIZE` | about 5 MiB for all items together (WebKitGTK 2.54.5, measured) | [§02_08](#SP_DSH_02_08): the engine's own bound of the page's storage, not a setting of the core. An item of ASCII text cost one byte per character and one of Cyrillic text two (measured: 5.24 million characters of the first or 2.62 million of the second filled the store); characters between the two and items that mix them were not measured |
| `MOVE_TRIES` | 3 | [§02_08](#SP_DSH_02_08) |
| `MOVE_MARK` | the key `shell.profileMoved` of the page's storage; its value holds the time, `written` and `leftOut`, the list bounded as in [§01_08](#SP_DSH_01_08) | [§02_08](#SP_DSH_02_08) |
| `MOVE_ROOM` | 262 144 ASCII characters (256 KiB) | [§02_08](#SP_DSH_02_08): the room the window start step leaves free in the new store, for the page's own writes and for `MOVE_MARK` |
| `MOVE_PROBE` | the key `shell.profileMoveProbe` of the page's storage | [§02_08](#SP_DSH_02_08): holds the probe of `MOVE_ROOM` while the step checks the room. The start script of every application window removes it first, so a run that ended inside the step leaves it only until the next window opens |

## 02. Contracts  {#SP_DSH_02}

### 02_01. The shell seam  {#SP_DSH_02_01}

> Implements: [C_DSH_03_01](./desktop-shell.concept.md#C_DSH_03_01)

- **Form.** An operation has a name, one argument object and one answer: a result object, or a ShellError. The caller continues when the answer arrives; no operation returns its result inside the call ([C_DSH_DEC_05](./desktop-shell.concept.md#C_DSH_DEC_05)).
- **Plain data.** Arguments and results are JSON values. No operation hands the page an object of the core or of the runtime.
- **Closed list.** The operations are those of §02_02–§02_08. An unknown name is refused with `unavailable`.
- **One place in the page.** The seam with its three providers is the only code of the page that reaches the core or the NW.js runtime (RULE_ARCH_008, RULE_STRUCT_008). Help pages use it for their external links.
- **Which page loads it.** The application's page loads the seam marked as the application's (`data-application`): only such a page takes start arguments. A static page shown in a frame of an application window — About, help, licences — uses the seam of that window; a static page in a window of its own loads the seam unmarked. Their common code is `war/js/shell-page.js`: an external link of the page goes to `links.openExternal`, and in a plain browser it opens in a new tab.
- **Failures are answers.** A refusal is an ordinary answer for the caller to handle. A defect of the seam itself — an answer that is neither a result nor a ShellError — goes to the application's uncaught-exception handler (RULE_ERR_004) and is logged (RULE_ERR_005).
- **Availability.** Whether a shell is available — the provider is `core` or `nwjs` — is a value of the seam that the page reads at once, without an operation.
- **First operation.** `app.hello` is the first operation of the page of an application window: it takes no arguments, returns AppInfo and marks the page ready for core events; called again by the same load, it returns AppInfo and changes nothing. Under the provider `none` it is refused like every operation. The window start step of [§02_08](#SP_DSH_02_08) is not part of the page and reports before it. What a help window may call is the rule of [§03_01](#SP_DSH_03_01).
- **Native texts.** The texts the core shows itself — the engine message, the close question, the titles of its dialogs — are English; the texts of the page keep their locale files.

### 02_02. File operations  {#SP_DSH_02_02}

> Implements: [C_DSH_03_01](./desktop-shell.concept.md#C_DSH_03_01). They carry the behaviour of the present file adapter of the page, which [SP_FBR_02_05](./browser-file-bridge.sp.md#SP_FBR_02_05) and [SP_AGA_03_09](./agent-api.sp.md#SP_AGA_03_09) build on.

| Operation | Input | Output | Errors |
|-----------|-------|--------|--------|
| `files.stat` | path: string | FileInfo | `invalid`, `not_found`, `not_regular`, `io_error` |
| `files.read` | path: string; maxBytes: int, 1..`FILE_READ_MAX` | FileContent | those of `files.stat`; `too_large` when the file is larger than `maxBytes` |
| `files.write` | path: string; text: string; expectedRealPath: string or null | WriteResult | `invalid`, `not_regular`, `changed`, `io_error` |
| `files.chooseOpen` | — | PathChoice | `busy`; `unavailable` under `nwjs` |
| `files.chooseSave` | suggestedName: string | PathChoice | `busy` |

> **Criticality:** critical — for `files.write`, as [SP_FBR_02_05](./browser-file-bridge.sp.md#SP_FBR_02_05).

    FUNCTION files.write(path, text, expectedRealPath):
        target ← path with symbolic links resolved when it exists, else path
        IF target exists and is not a regular file: RETURN not_regular
        IF (the real path of an existing target, or null when none exists) ≠ expectedRealPath: RETURN changed
        create a staging file in the directory of target, exclusively, with the permission bits of the existing target (user-only when none exists)
        write text as UTF-8, flush it to the disk, close it
        rename the staging file over target                     # the target is replaced whole or not at all
        ON any failure: remove the staging file this call created, nothing else; RETURN io_error
        RETURN WriteResult

- A write never creates a parent directory; a symbolic link keeps pointing at the replaced file.
- The staging name is `.<name of the target>.<a part that differs per call>.tmp`, made by the provider that writes. A file of that name that already exists is not this call's: the write is refused with `io_error` naming `EEXIST`, and that file is left in place.
- The dialogs are the native ones of the system, attached to the calling window. `files.chooseSave` asks before an existing file is replaced, as the native dialog does. In a test they take scripted answers ([§02_11](#SP_DSH_02_11)).
- **Open File of the page.** Under a provider that has `files.chooseOpen` the page's Open File asks it for a path and reads the file with `files.read`, with the size limit and the messages of a file given to a start ([SP_PLT_02_08](./platform-bridge.sp.md#SP_PLT_02_08)); the document is linked to the file as [SP_FBR_02_02](./browser-file-bridge.sp.md#SP_FBR_02_02) says. The provider `nwjs` answers `unavailable`, and the page's file input serves as before: that engine puts the path on the chosen file, the engine of the provider `core` does not. With no shell the file input serves and the document has no path.
- **One dialog per window.** A file dialog asked while the window shows a native dialog — the other file dialog, or the question of the close flow — is refused with `busy`. The question of the close flow is shown also over a file dialog.
- `size` of a result counts bytes. `suggestedName` is used as one file name: its last component, without control characters, at most 255 characters.
- **A link to a missing file.** `files.write` to a path that is a symbolic link whose target does not exist is refused with `io_error` naming `ENOENT`; nothing is created at the link's target.
- **A path that is not Unicode text.** A path travels through the seam as text. A file whose real path is not Unicode — reachable only through a link — is answered by `files.stat` and `files.read` with replacement characters in `realPath`; `files.write` to it is refused with `changed`, because that text cannot tell it from another such file. A path of that kind chosen in a native dialog is refused with `io_error` naming `EILSEQ`: no file is opened or written under another name.
- **Permission bits that cannot be set.** On a file system that keeps no permission bits — it refuses the set as not supported or not permitted, or gives every file the same bits — `files.write` goes on and the replaced file has the bits that place gives; any other failure of the set refuses the write with `io_error`, the staging file removed. A refusal of `files.chooseOpen` other than `busy` and `unavailable` is told to the user by Open File.
- `files.read` looks at the file it opened, not at the path a second time: a path that came to name something else than a regular file is refused with `not_regular`.
- Which paths and which content are allowed is the caller's rule — the user's Save, the agent's file actions — with the bound of [§03_02](#SP_DSH_03_02).
- Whether a path is absolute and what its last component is are pure functions of the page; they are not operations.
- **File contracts of the Agent API.** A file operation answers later, so the contracts `openFile` and `saveFile` of [SP_AGA](./agent-api.sp.md) complete asynchronously under every provider, as `run` and `render` do. Their arguments, results and issue codes do not change; a synchronous call of one is refused as a synchronous call of `run` is. The "Timing" rule of [SP_AGA_02](./agent-api.sp.md#SP_AGA_02) names them from the change that makes the seam.
- **A Save that waits.** While a Save of a document waits for its answers, another Save of that document is not started. When the document was closed meanwhile, the write that was asked still completes and its answer is dropped. A change made to the document while its Save waits is not in the file, so the document stays modified after the answer. The wait covers the file operations of the Save, not the dialog that asks for a path, and binds the user's Save: a `saveFile` of an agent neither sets nor obeys it. When the document was linked to another file while its own was compared, the Save ends and writes nothing. A path chosen in Save As while a Save of the document still waits is not written, and the user is told. [SP_FBR_02_05](./browser-file-bridge.sp.md#SP_FBR_02_05) holds these rules.
- **A new file under `nwjs`.** The provider `nwjs` creates a new file with the default permission bits of the process, as the application did before the seam; the user-only rule of the pseudo-code binds the provider `core`.

### 02_03. Log operations  {#SP_DSH_02_03}

> Implements: [C_DSH_03_01](./desktop-shell.concept.md#C_DSH_03_01), for [SP_LOG](./session-logging.sp.md).

| Operation | Input | Output | Errors |
|-----------|-------|--------|--------|
| `log.append` | fileName: string; text: string | {} | `invalid`, `too_large`, `io_error` |
| `log.write` | fileName: string; text: string | {path: string} | `invalid`, `too_large`, `io_error` |

- The log directory is `<system temporary directory>/circuit/logs/`; when it cannot be created, `logs/` in the state directory of the core. The core creates it at its start, for the user only, and reports it in `AppInfo.logDirectory`; when `circuit` or `logs` exists there and belongs to another user it is not used, and the fallback serves. Under `nwjs` the directory and its fallback stay those of [SP_LOG](./session-logging.sp.md).
- `log.append` adds the text to the end of the file, creating it; `log.write` replaces the file whole. A text is measured in characters as the page counts them.
- The core's own log file and its renamed copy ([below](#SP_DSH_02_03)) are not names a page may write: `invalid`.
- A log file is never written through a symbolic link at its place: `log.append` and `log.write` are refused with `io_error` then, as the core's own log is not opened through one (on Linux and macOS; Windows has its builds in the backlog).
- A failed `log.append` never raises a message to the user and is not logged through the log file. A failed `log.write` is told to the user by the page: Save Logs is the user's own action.
- No operation lists or reads log files: no caller needs one.

- **The core's own log.** Under the provider `core` the core writes its own lines — a start and the lengths of its arguments, a refused navigation or window, a missing switch of the engine — to the file `shell-core.log` in the log directory and to the error output. A file over 1 MiB is renamed to `shell-core.log.1` at a start. No line of the page's log comes from this file ([§02_07](#SP_DSH_02_07)).

### 02_04. Window operations  {#SP_DSH_02_04}

> Implements: [C_DSH_03_02](./desktop-shell.concept.md#C_DSH_03_02)

| Operation | Input | Output | Errors |
|-----------|-------|--------|--------|
| `app.hello` | — | AppInfo | — |
| `window.open` | — | {windowLabel: string} | `io_error` |
| `window.setTitle` | title: string | {} | `invalid` |
| `window.closeReply` | decision: `asking` \| `keep` \| `close` | {} | `invalid`; `not_allowed` when no close request is pending |
| `window.close` | — | {} | — |

- **New window.** `window.open` opens another window of the running program. Its page is loaded from the same built-in files, at the address the page already uses for a new window; it gets no start arguments. The page starts as the application's page does on its profile: with the documents the profile last stored ([SP_DOC_02_04](./document-model.sp.md#SP_DOC_02_04)) — under one program those of the window that stored last. Under `nwjs` the new window is a process of its own, as before, and its label is not known to the caller: `windowLabel` is an empty string.
- **Smallest size.** Every window has the smallest size of the present application manifest. It is a property the core sets, not an operation.
- **Size and place.** The first application window of a run opens with the size it had when the program last ended, and at its place where the display system lets a program choose one; with nothing remembered, at the default size. The core keeps this in a file of its own, outside the old profile. Other windows open at the default size.
- **Closing asked by the user.**

      ON the system asks to close window W:
          IF W's page is not ready: close W; RETURN
          IF the native question is shown for W: RETURN             # the question already asks
          keep W open; send the core event close-request; start CLOSE_REPLY_LIMIT      # also when a request is pending: the event is sent again, the limit starts anew
      ON window.closeReply(asking): stop the limit              # the page shows its unsaved-changes prompt, once; the request stays pending until keep or close
      ON window.closeReply(keep): stop the limit; the request ends, W stays
      ON window.closeReply(close) or window.close(): close W
      ON the limit passes with no reply: ask natively "The window does not answer. Close it?"
          Close → close W; a reply that arrives later is ignored
          Wait  → W stays; a reply that arrived while the question was shown is applied now: keep ends the request, close closes W, asking leaves the request pending without a limit; with no reply the request ends

- **The page's prompt** is a dialog of the page with Cancel (`keep`) and Discard (`close`). A `close-request` that arrives while it is shown is answered `asking` again and opens no second prompt. When the core refuses a reply of the page because no request is pending any more, the page does not show its prompt, and a Discard of a prompt already shown closes the window through `window.close`. Under `core` the browser's own leave-page message is not relied on. Under `nwjs` the event `close-request` is not sent: closing a window keeps its present behaviour until the acceptance.
- **Closing asked by the page.** `window.close` closes the calling window at once; the page calls it after its own checks (File → Exit).
- **Closing a window** stops its endpoint ([§04_03](#SP_DSH_04_03)) and ends its pending agent calls. When the last application window closes, the help windows that remain are closed and the program ends.
- **Navigation.** A window shows only the built-in files of the page. A navigation of the window to any other origin is cancelled.
- **The title.** The page keeps writing its title to `document.title` under every provider, as today; `window.setTitle` gives the same text to the frame of the window, which under `core` shows what the core sets. Under `nwjs` the frame shows `document.title` by itself, and the operation only checks its input. The page cuts a title over the bound of [§03_02](#SP_DSH_03_02) before it asks.
- **A new window asked by a link.** A link of the page that asks for a new window — the help links of the edit dialogs — opens a help window of the program when it leads to a built-in file other than the application's page, and is refused otherwise; an external address reaches the system browser only through `links.openExternal`. A help window is a window of the core that shows such a file: it is served the few operations of [§03_01](#SP_DSH_03_01), it has no endpoint and gets no core events, and start arguments never target it ([§02_06](#SP_DSH_02_06)). An application window is one the core created for the application's own page. The kind of a window is fixed when the core creates it: a help window that is navigated to the application's page stays a help window.
- **The title of a help window** is the title of its page; a page without one leaves the program's name.
- **The page's own alerts and questions.** `alert` and `confirm` of a page are the engine's: shown inside the window, and `confirm` answers before the script goes on, as in a browser. No code of the shell replaces them: a replacement answers later, and the page's code takes the answer at once ([PL_DSH_DEC_03](./desktop-shell.plan.md#PL_DSH_DEC_03)).

### 02_05. Link operations  {#SP_DSH_02_05}

> Implements: [C_DSH_03_01](./desktop-shell.concept.md#C_DSH_03_01), for [SP_PLT_02_09](./platform-bridge.sp.md#SP_PLT_02_09).

| Operation | Input | Output | Errors |
|-----------|-------|--------|--------|
| `links.openExternal` | url: string | {} | `invalid`; `not_allowed` for a scheme other than `http`, `https`, `mailto`; `io_error` |
| `links.handlerState` | — | {supported: bool, on: bool} | — |
| `links.setHandler` | on: bool | {on: bool} | `unavailable` when not supported; `io_error` with the system reason |

- `links.openExternal` opens the address in the user's default program for it. Under the provider `core` the system's own tool for that (`xdg-open` on Linux) is started with the address as its one argument — no command line is composed — and is not waited for; when it cannot be started the answer is `io_error`, and an end with a failure goes to the core's log.
- The handler operations keep the contract of [SP_PLT_02_09](./platform-bridge.sp.md#SP_PLT_02_09): the same handler file, the same registration, `supported` on Linux only, `on` when the file exists and names this copy of the program. Under the provider `core` the entry starts the program directly with the link as its argument; the length check moves into the core ([§02_06](#SP_DSH_02_06)). Its icon is named, not given as a path: the packages install it under the program's name. The registration command is ended when it runs longer than 15 seconds; its own words are part of the reason.
- `links.setHandler(true)` that fails removes the file it wrote. The entry has one fixed name, shared by every copy of the program of one user: `links.setHandler(true)` replaces an entry another copy wrote, a failed one leaves none, and `links.setHandler(false)` removes the entry whoever wrote it — as under `nwjs`.

### 02_06. Start arguments and a second start  {#SP_DSH_02_06}

> Implements: [C_DSH_03_02](./desktop-shell.concept.md#C_DSH_03_02). Under the provider `core` it replaces "Where the arguments come from" of [SP_PLT_02_08](./platform-bridge.sp.md#SP_PLT_02_08); the forms of links and files, their limits and their messages stay as defined there.

One program runs per user session. A second start passes its arguments to the running program and ends with exit code 0. The running program is found through the session bus of the desktop, under a name made from the program's identifier — not through the home directory: a start on another session bus is a first start, and with no session bus every start is one. A desktop session has a session bus; where there is none — a bare display, a remote shell — two programs may run on one profile, and nothing guards it: each handles its own arguments in a window of its own and writes its own instance records, no start fails, the state file is replaced whole by the program that wrote last, a profile move still pending may run in both and writes the same values, and the page store is shared without coordination — what one program saves the other may overwrite.

    FUNCTION onArguments(arguments, isSecondStart):            # arguments: a list, as the system gave them
        requests ← []
        FOR a IN arguments that are not switches ("-…"):
            IF a is a link or a local web address (SP_PLT_02_08):
                requests.add({kind: "too-long"} IF length(a) > LINK_MAX ELSE {kind: "link", value: a})
            ELSE IF a is an absolute path or a file:// address: requests.add({kind: "file", path})
            ELSE: ignore a                                       # a relative path, a folder name, anything else
        IF no application window exists yet: keep requests for the first one; RETURN      # a second start while the first is still starting
        target ← the focused application window, else the one focused last, else the first one
        IF isSecondStart: show and focus target
        IF requests is empty: RETURN
        IF target's page is ready: send the core event open{requests}
        ELSE: keep requests for target; send them right after its app.hello

- The page handles each OpenRequest as `openAll` of [SP_PLT_02_08](./platform-bridge.sp.md#SP_PLT_02_08) handles an argument today, with one message per failure.
- Requests kept for a window that closes before its page is ready go to the next target by the same rule; with no window left they are dropped.
- A second start brings the target forward also when it carries no argument; under NW.js the window comes forward only when something was opened or refused.
- A second start is never lost: it reaches the core, not a page. The agreement among windows of [SP_PLT_02_08](./platform-bridge.sp.md#SP_PLT_02_08) is not used under the provider `core`.
- Under `nwjs` the provider does the same reading of the arguments in the page: those of the first start at the first load of the first window, those of a second start in the window the agreement of [SP_PLT_02_08](./platform-bridge.sp.md#SP_PLT_02_08) picks. It leaves out a path that names a folder — NW.js started with its application folder gives one — and brings the window forward when it sends requests.

### 02_07. The agent endpoint of a window and the agent relay  {#SP_DSH_02_07}

> Implements: [C_DSH_03_03](./desktop-shell.concept.md#C_DSH_03_03)

| Operation | Input | Output | Errors |
|-----------|-------|--------|--------|
| `agent.attach` | enabled: bool; host: string; port: int; portRange: int; title: string | EndpointStatus | `invalid` for a value outside [§03_03](#SP_DSH_03_03); `not_allowed` when the window's endpoint is `starting` or `listening` |
| `agent.status` | — | EndpointStatus | — |
| `agent.answer` | AgentAnswer | {} | `invalid` |

**What stays.** The core server serves, at the endpoint of every application window, the behaviour of [SP_MCP](./mcp-server.sp.md) unchanged: endpoint behaviour (§02_01), the tool catalogue (§02_02), resources (§02_03), the Origin rule, argument validation, error mapping and sizing (§03), the instance record (§01_02) and its lifecycle (§04_02), tool descriptors and results (§01_03, §01_04). Tool names, arguments, results and resources are equal for an agent whichever provider serves them.

**What this section replaces under the provider `core`:** start-up and shutdown ([SP_MCP_02_05](./mcp-server.sp.md#SP_MCP_02_05)), the runtime settings ([SP_MCP_02_06](./mcp-server.sp.md#SP_MCP_02_06)) and the triggers of the server lifecycle ([SP_MCP_04_01](./mcp-server.sp.md#SP_MCP_04_01)).

    FUNCTION agent.attach(prefs):                              # the page calls it once per load, right after the Agent API is exported
        validate prefs (§03_03)                                # the page has validated them by SP_MCP_01_01; the core checks again
        IF NOT prefs.enabled: status ← disabled("disabled in preferences"); RETURN status
        status ← starting
        FOR port IN prefs.port .. prefs.port + prefs.portRange − 1:
            IF listen(prefs.host, port) succeeds: BREAK
            IF the error is not "address in use" or "permission denied": BREAK
        IF not listening: status ← failed(reason as SP_MCP_02_05); RETURN status
        delete the instance records and the unfinished record files of dead processes   # their count → status.removedRecords
        write this window's record (SP_MCP_01_02) atomically, user-only    # a failure → status.registryError; the endpoint listens all the same
        status ← listening; RETURN status

- **Instance record.** `pid` is the process of the core, shared by every window's record. `instanceId` is `<pid>-<startedAtMs>`; the core gives each endpoint a `startedAtMs` larger than any it gave before, so the names differ. `appVersion` is `AppInfo.version`; `title` is the argument of `agent.attach`.
- **Server preferences** stay in the page's preference store ([SP_MCP_01_01](./mcp-server.sp.md#SP_MCP_01_01)) and reach the core with `agent.attach` ([DEC_02](#SP_DSH_DEC_02)). The info dialog of [SP_MCP_02_04](./mcp-server.sp.md#SP_MCP_02_04) reads `agent.status`.
- **Log lines of the endpoint.** The page writes them from the EndpointStatus, as it does today from the status of the in-page server (`agent/AgentJsBridge.java`), with the same texts and levels under every provider (RULE_ERR_005). When the state becomes `listening`: `MCP server listening on <urls, comma-separated> (instance <instanceId>)`; then `MCP server: removed <removedRecords> stale instance record(s)` when the count is above 0; then the warning `MCP server: instance record not written: <registryError>` when it is set. When it becomes `failed`: the warning `MCP server failed: <reason>`. When it becomes `disabled`: `MCP server disabled: <reason>`. The core keeps a log of its own; no line of the page's log comes from it. The page learns of nothing between its calls: the info dialog asks `agent.status` when it opens and once a second while it shows, and the count of tool calls it shows is the one of the last answer.
- **Details of the endpoint under `core`.** For the host `localhost` the core listens on 127.0.0.1, the address the record's URL names. `agent.status` before any `agent.attach` of the load answers `stopped`, with nothing of the endpoint the page before it had except the count of tool calls. An `agent.attach` that arrives for a window that has closed is refused `not_allowed`, and opens nothing. A listener whose owner in the core went away without stopping it stops by itself, and its record is deleted. A request with more than one `Origin` header is foreign. A start that is abandoned — its window closed or its page reloaded before the listener stood — closes what it opened and leaves no record. The text part of a tool result is the result written as the page's script writes it: the keys in the order the Agent API gave, a number in the script's form (`0.000001`, an exponent only from 1e21 up and below 1e-6).
- **Nothing else is served.** The core server answers the MCP path of each endpoint and nothing else ([C_DSH_03_10](./desktop-shell.concept.md#C_DSH_03_10)). It never serves the files of the page.

**The relay.**

    FUNCTION callAgent(window W, method, args):                 # the core, inside a tool or a resource read
        IF W's page is not ready: RETURN failure("the window is loading")
        call ← {callId: next id, method, args}; send the core event agent-call to W
        WAIT for agent.answer with this callId, at most AGENT_CALL_LIMIT
            result given → RETURN it
            error given  → RETURN failure(error)
            limit passed → forget the call; RETURN failure("the window did not answer within 180 s")
            W closed or its page unloaded → RETURN failure("the window was closed")      # for the log: the endpoint stops in the same step and answers the request itself (§04_03)

    ON the core event agent-call (the page):
        run the Agent API contract call.method with call.args through its asynchronous entry
        result → agent.answer({callId, result})
        exception → agent.answer({callId, error: its message}); pass the exception to the uncaught-exception handler (RULE_ERR_004)

- A failure of `callAgent` becomes the tool result `isError` with the issue `internal_error` and the failure text ([SP_MCP_03_03](./mcp-server.sp.md#SP_MCP_03_03)). The failure of a closed or reloaded window is the exception: only the core's log gets it, because the endpoint has answered the request itself ([§04_03](#SP_DSH_04_03)).
- An `agent.answer` whose `callId` is unknown or already answered is dropped; the core logs it.
- An unexpected failure inside a tool of the core is logged by the core through the log directory; it does not stop the endpoint.
- Several calls may be pending for one window; each is answered by its own `callId`.
- **File actions of agents.** For the tools that name a file, the core checks the path against [SP_AGA_03_09](./agent-api.sp.md#SP_AGA_03_09) before the relay; the page checks content, as today, and does its file work through the file operations of [§02_02](#SP_DSH_02_02). A path outside the rule is answered by the core itself, with the result the page gives for it — the same issue code, message and hint — and no call reaches the page. Two things differ from the page's own answer, and neither is part of what an agent is promised: the result carries no `transaction` field when the call named a document to open into, and the path is judged before every other argument, the document and the state of the window are looked at: a call that names a path outside the rule together with an unknown or busy document, a format the page would refuse, or a window that is still loading is refused for its path. A save that names no path is checked by the page, which alone knows the file of the document.
- **A hidden window.** While a window is minimised, covered or on another workspace, its page answers agent calls and a running simulation advances: an agent run of a given simulated time takes at most 1.5 times as long as with the window visible. The core switches off, for every window it creates, the engine's slowing of timers in a hidden page ([DEC_06](#SP_DSH_DEC_06)); when the engine does not offer the switch, the core logs one line and the window opens all the same.

### 02_08. The move of the old profile  {#SP_DSH_02_08}

> Implements: [C_DSH_03_05](./desktop-shell.concept.md#C_DSH_03_05), in the way [DEC_01](#SP_DSH_DEC_01) proposes for [C_DSH_DEC_08](./desktop-shell.concept.md#C_DSH_DEC_08).

| Operation | Input | Output | Errors |
|-----------|-------|--------|--------|
| `profile.moveDone` | written: int; leftOut: string[] | {} | `invalid` for malformed arguments — a list over the bound of [§01_08](#SP_DSH_01_08) is cut by the core as that section says, not refused; `not_allowed` when no move is handed to this window, or when one was already reported in this run |

    FUNCTION readOldProfile():                                  # the core, at its start, before the first window
        IF state.profileMove.state IN {done, none-found, abandoned}: RETURN nothing
        IF OLD_STORE is absent: state ← none-found; RETURN nothing
        IF the size of OLD_STORE > MOVE_STORE_MAX: RETURN fail("the old store is too large")
        copy OLD_STORE into a scratch directory inside the state directory of the core, user-only      # the old store itself is never opened
        items ← {}; skipped ← []
        FOR each entry of the copy whose key is "_" + OLD_ORIGIN + NUL + <stored string>:
            key, value ← decode(the stored string), decode(the entry's value)
            IF either does not decode: skipped.add(the key, or its position); CONTINUE
            items[key] ← value
        remove the scratch directory
        ON any failure of the copy or of the read: remove the scratch directory; RETURN fail(reason)
        RETURN {items, skipped}

    FUNCTION decode(bytes):                                     # a stored string
        empty → ""; first byte 0 → the rest as UTF-16LE; first byte 1 → the rest as Latin-1; else → does not decode

    FUNCTION fail(reason):
        state.profileMove.tries += 1; state.reason ← reason
        state ← abandoned IF tries ≥ MOVE_TRIES ELSE failed; RETURN nothing

    START SCRIPT OF EVERY APPLICATION WINDOW (before any script of the page):
        remove MOVE_PROBE from the page's storage                   # left by a run that ended inside the step

    WINDOW START STEP (the first application window of a run that has items, at each load of its page; after the line above):
        IF the page's storage holds MOVE_MARK:
            written, leftOut ← what the mark holds                  # a run ended between the mark and the report
        ELSE IF this window holds the note of a move:               # the mark was cleared in this run
            END, with no write and no report
        ELSE:
            written ← 0; leftOut ← []
            FOR (key, value) IN items, the shortest value first:    # what does not fit is the largest (C_DSH DEC_10)
                store value under key, replacing what is there      # until the mark exists the old value wins
                stored → written += 1;  refused by the storage → leftOut.add(key)
            WHILE a probe of MOVE_ROOM under MOVE_PROBE is refused AND written > 0:
                remove the item written last; written −= 1; leftOut.add(its key)
            remove MOVE_PROBE
            store MOVE_MARK ← {the present time, written, leftOut}  # refused → the step ends here, without a report
        keep the note of a move for the life of this window         # outside the storage the mark is in
        profile.moveDone(written, leftOut)                          # accepted once per run

    ON profile.moveDone: state ← done with written, leftOut, the skipped keys of the read, at

- The move happens before the page reads a preference, so the first window of the new shell starts with the user's settings, models and open circuits.
- Until `MOVE_MARK` exists the old value replaces a value of the same key: all the new store can hold then is what a run without the move wrote by itself. Once the mark exists the step writes nothing and reports what the mark holds, so data stored after the move is never touched, and the lists of a move reach the core also when a run ended before its report or the state file was lost.
- A start in which the window start step did not report leaves the state `pending` or `failed`; the next start reads the old store again.
- **The size of the new store.** The engine bounds the page's storage (`NEW_STORE_SIZE`) in bytes, and text outside ASCII costs more of them; the old store is taken to cost the same for every character (the form of Chromium's store — an assumption, not measured here). An old profile with much text outside Latin can therefore be larger than the new store holds. The step writes the shortest values first ([C_DSH DEC_10](./desktop-shell.concept.md#C_DSH_DEC_10)), so settings and small items enter and the items left out are the largest. It then makes sure `MOVE_ROOM` is free and takes back the items written last while it is not: the page starts with room for its own writes, and `MOVE_MARK` has its place. An item taken back is removed whole: when a run without the move had stored that key, that value is gone with it. The step takes back only what it wrote, so `MOVE_ROOM` is free after it unless the items of a run without the move fill the store by themselves. Each key left out is named in `leftOut`; the item itself remains in the old profile, which the move never changes.
- When the storage refuses `MOVE_MARK` itself — nothing of the move is left to take back, and what a run without the move stored fills the store — the step ends without a report, and the next start tries again, as after any start in which the step did not report. These tries have no bound and no message: the case needs a store filled to its last bytes by a run without the move.
- The core keeps the list of keys that did not decode from the read until the report, and writes it into the state with the report.
- A scratch directory left by a run that ended in the middle of a read is removed at the next start of the core, before anything else of the move.
- **What the user is told.** `AppInfo.profileMove` carries the outcome. The page shows one message when `announce` is true and the state is `failed` (naming the reason, and that the move is tried at the next start and then replaces what this run stores under the same names), `abandoned` (naming the reason and the folder of the old profile), or `done` with a non-empty `leftOut` or `skipped` (naming the keys of each list apart: those the new store had no room for, with the folder of the old profile where they remain, and those that could not be read; the dialog names the first ten keys of a list and the number of the rest, the warning line of the page's log and the state file of the core hold each list as bounded in [§01_08](#SP_DSH_01_08)). `announce` makes it one message per run, in one window, and only in the run that changed the state. Nothing is shown for `done` with both lists empty and for `none-found`.
- The session storage of the old page is not moved: it does not outlive a run.
- **Details of the read.** The copy holds the plain files directly in `OLD_STORE`; a link is not followed. It lies in `old-store-copy` inside the state directory. The copy is read apart from the start of the program: a reader that stops on a damaged store fails the try, not the program. A system that names no config home has no old profile (`none-found`). An entry that does not decode is named by its key when the key decodes, else by its place among the page's entries (`entry <n>`).
- **Details of the step.** The core orders the items — by the length of the value in UTF-16 units, equal lengths by key — and the script writes them in that order; `MOVE_MARK` and `MOVE_PROBE` in an old store are no items. The items travel inside the start script of the window, which the engine keeps for the reloads of that window; the core keeps no copy once the script is made. A mark that holds no outcome still stops the writing and is reported as nothing written. The window that made the move, or found it made and reported it, keeps a note of it for its own life, apart from the storage the mark is in (its session storage, under the name of the mark): when the mark is gone at a reload — the page's data was cleared in this run — that window writes nothing and reports nothing, so what the user stores after a clearing is not written over.
- **The message** is a dialog of the page and a warning line of its log; when the notice of drawing without a GPU ([§02_09](#SP_DSH_02_09)) is due at the same start, it follows once the message is closed. The reason of a failed try is the core's own English text ([DEC_08](#SP_DSH_DEC_08)); the rest is in the page's language.

### 02_09. The engine check and drawing without a GPU  {#SP_DSH_02_09}

> Implements: [C_DSH_03_06](./desktop-shell.concept.md#C_DSH_03_06), [C_DSH_03_09](./desktop-shell.concept.md#C_DSH_03_09)

- **Older engine.** At its start, before any window, the core reads the version of the engine. A version below `ENGINE_FLOOR` → a native message names the version found, the version needed and the system package to update; no window opens; the program ends with a non-zero exit code.
- **Missing engine.** A system package declares the engine as its dependency, with the floor where the packaging tool can write a version: the deb names it, the rpm requires the engine's library and the core's own check holds the floor ([§02_10](#SP_DSH_02_10)). The plain archive holds a start script that checks for the engine before it starts the program; when the engine is absent it writes the same message to the error output and shows it with the desktop's message tool when one exists, then ends with a non-zero exit code. An engine older than the oldest one the program's own libraries can load (WebKitGTK 2.42 for the functions of [§02_07](#SP_DSH_02_07) "A hidden window") is refused by the system's loader before the engine check runs: the dependency of the package is what keeps such a system from installing the program, and a user of the plain archive, whose start script checks only that the engine is present, gets the loader's own error.
- **The start script of the archive.** It finds its own folder, also when started through a link, and the program in `bin/` beside it. It asks the loader's own tool which libraries the program lacks (`ldd`), and without that tool the system's list of libraries — unless the session names library folders of its own (`LD_LIBRARY_PATH`), which that list does not know; when nothing can tell, the engine counts as present and the loader has the word. `CIRCUITJS1_SKIP_ENGINE_CHECK`, set to anything, starts the program without the check, and the message names it. Another missing library is the loader's to report. In a session with a display it shows the message with the first of these tools the system has — `zenity`, `kdialog`, `xmessage`, `notify-send` — and waits until the user closes it. Its exit code for a missing engine, and for a folder without the program, is 2 — the code of the core's own refusal; otherwise the program replaces the script and takes its arguments unchanged.
- **Where the floor is written.** The floor and the names of the engine's packages stand in the core's check, in the dependency of the deb and in the start script; a test of the core holds the three together.
- **Drawing without a GPU.** The core finds out once per run, when it creates the first window, whether the system draws in software: it asks the system for the name of its renderer, and a name of a software renderer is given to every page in `AppInfo.engine.softwareRenderer` ([DEC_09](#SP_DSH_DEC_09)). The page logs a warning with that name at every start, and shows one message per profile ("Drawing is not accelerated on this system; the simulator will work, but slowly") as a dialog of its own, remembered by the preference `shellSoftwareDrawNoticeShown`. When the core cannot find out, the value is null and nothing is said.

### 02_10. Build variants and packaging  {#SP_DSH_02_10}

> Implements: [C_DSH_03_06](./desktop-shell.concept.md#C_DSH_03_06). It adds one variant to [SP_PLT_02_07](./platform-bridge.sp.md#SP_PLT_02_07) and leaves the other two as they are until the acceptance.

| Variant | Input | Output |
|---------|-------|--------|
| Web | the sources of the page | `target/site/`, as today; needs no toolchain of the core |
| Linux x64 desktop, NW.js | `target/site/` | as [SP_PLT_02_06](./platform-bridge.sp.md#SP_PLT_02_06), until the acceptance |
| Linux x64 desktop, core | `target/site/` and the sources of the core | two system packages (deb, rpm) and one plain archive |

- **The page inside the program.** The build puts the files of `target/site/` into the program. A window takes them from there; the packages hold no folder of page files and no engine. A build that follows a change of `target/site/` alone puts the changed page into the program.
- **What is tested is what is shipped.** The core variant packages the existing `target/site/` without compiling the page again; when the folder is absent it builds the web variant first, as the NW.js variant does.
- **The build checks the page.** After a build of the program, debug or release, the build command looks in the program for the name of the page's compiled script; a program without it is built once more, and a second miss ends the command with an error.
- **Package content.** The program, a menu entry that works from any folder (as [SP_PLT_02_06](./platform-bridge.sp.md#SP_PLT_02_06)), the icon; the archive also holds the start script of [§02_09](#SP_DSH_02_09).
- **The three files.** `out/linux-x64-core/` holds `circuitjs1-desktop_<version>_amd64.deb`, `circuitjs1-desktop-<version>-1.x86_64.rpm` and `circuitjs1-desktop-<version>-linux-x64.tar.gz`. A run of the command replaces the three together, once all of them are made; a run that fails at any step leaves those of the run before.
- **System packages.** They install the program as `/usr/bin/circuitjs1-desktop`, the icon under the program's name in the sizes 32, 64, 128 and 256, and a menu entry that starts the program by its name. The deb declares the engine with its floor (`libwebkit2gtk-4.1-0 (>= 2.54)`); the rpm, as the packaging tool writes it, names a dependency without a version, so it requires the engine's library and the core's own check at the start holds the floor. The packaging tool makes the package name from the product name (`circuit-js1-desktop-mod`) and adds a helper library of its own for media files of the page.
- **The archive.** One folder `circuitjs1-desktop-<version>-linux-x64/`: the start script under the program's name, the program in `bin/`, the menu entry — it finds the start script beside itself and names the icon as the packages do — and the icon's file. It installs nothing: a menu entry cannot point at a file beside itself, so the entry, like the handler entry of [§02_05](#SP_DSH_02_05), shows the icon only on a system where the icon is installed under the program's name.
- **Versions.** The version of the shell is named in one place, the dependency manifest of the core. The application version is read from the manifest of the web variant; the core's manifest does not repeat it by hand.
- **Network.** The program makes no network request at its start or while it works, beyond what the user asks for. The build needs the network only to fetch declared dependencies.
- **Errors.** A failed step ends the build command with a non-zero exit code; a later step does not start.

### 02_11. Test layers  {#SP_DSH_02_11}

> Implements: [C_DSH_03_07](./desktop-shell.concept.md#C_DSH_03_07)

| Layer | Runs against | Driven through | Holds |
|-------|--------------|----------------|-------|
| Page | the web variant in headless Chromium | the debugging protocol, as today | the live tests and the unit tests, unchanged |
| Shell | the packaged core variant on a virtual display, with a scratch home directory | the engine's standard automation interface, and MCP | file, window, start, link and profile-move scenarios; the MCP end-to-end suite of [SP_MCP_05](./mcp-server.sp.md#SP_MCP_05), as split below |
| Engine | the same packaged application | the same | the page loads with no script error; a circuit is drawn; a simulation advances |

- A test of the shell layer never touches the user's own profile, registry or handler file: its home and data directories are scratch ones.
- **One suite, two shells.** The MCP end-to-end suite — the bridge scenarios of [SP_MCB_05](./mcp-bridge.sp.md#SP_MCB_05) included — keeps one set of scenarios; which shell it starts is a parameter of the run. The expected results of what an agent sees — requests, answers, tool results, resources, the fields of an instance record — and of what the page shows and logs are one set for both shells. Everything that differs by shell stands in one table of the suite, under the three headings below; outside that table no scenario asks which shell runs.
- **Driving** — a scenario asks the handle of the run, each shell does it in its own way, and the expectation does not change:
  - starting the application — on a fresh home or a prepared one, waiting for its endpoint or not — and ending it, waiting for its exit, starting it again on the same profile; the process number and the runtime of the program;
  - opening and closing a window, keys and the pointer, reading the page;
  - reading the page after an action that began file work: under `nwjs` the file work ends inside the action; under `core` it is asynchronous, and the handle gives the value of a script once the file operations the page began have ended — in the request that ran the script, since a page busy with a simulation answers a second request late. Other shell operations — a line for the log, a title — are not waited for. The wait has a limit of 5 s; a script after which an operation is still pending then is recorded, and a run that ends with such a record has failed — except in a scenario that leaves a native file dialog open on purpose. Only an operation already begun when the script's value is known is waited for: one the page begins later, after the answer of a dialog, is the scenario's own to wait for;
  - recording the calls of the Agent API that the endpoint makes: under `nwjs` a wrapper of the entry the page exports; under `core` a second handler of the `agent-call` event and a wrapper of `agent.answer`, joined by the call's id, since the page's own handler may answer before the recorder sees the call;
  - giving a path to a file dialog: under `nwjs` the path is set on the page's file input through the debugging protocol; under `core` a scripted answer is added and the page's action that asks for the dialog is run;
  - seeing that a file dialog was asked: under `nwjs` the page's file input is present; under `core` the record of scripted answers has a new line;
  - a Save dialog left unanswered: under `nwjs` it waits and takes its path later; under `core` no dialog waits — with no line left it is answered `cancel` at once, and the path goes to a second request of the same dialog. What a scenario checks in between — the document still modified, its path and its file unchanged — is the same;
  - a second live instance for the bridge scenarios: under `nwjs` a second start of the application on a profile of its own, which is another process; under `core` a second window of the running program, because that is what a user's second start gives ([§02_06](#SP_DSH_02_06)); the application wrapper is not started a second time while an instance lives. Under `core` the wrapper is the launcher of the shell layer run as a program: it starts the core as a test start does, stays for as long as the program runs, and writes down the address and the id of its automation session, which the suite joins. The two instances are told apart by a document made in the older one once the newer one runs: a second window opens with the documents its profile last stored ([§02_04](#SP_DSH_02_04));
  - ending one instance while the other stays: under `nwjs` the process of its record is ended; under `core` its window is closed without the page's prompt, and the suite waits until its record is gone. A window is named by its instance record; under `core` the launcher finds the window of a record that is not the first window's only while it has opened one window, since a record names no window.
- **Expectations that differ:**
  - the process rule of instance records — under `nwjs` every window is a process, so two windows give two `pid` values; under `core` they give one ([§02_07](#SP_DSH_02_07));
  - who answers a path outside the file rule of agents — the page under `nwjs`, the core under `core`, with the same result ([§02_07](#SP_DSH_02_07)). Under `core` no call of the Agent API is recorded for such a tool call, and the suite compares the core's answer with the page's own answer to the same call.
- **Expectations of one shell only:**
  - the system clipboard after Copy in the info dialog is read under `nwjs`; under `core` it is seen by hand (A5 of [§05_03](#SP_DSH_05_03));
  - the refusal of a staging name that exists ([§02_02](#SP_DSH_02_02)) is provoked through the page under `nwjs`, where the page makes the name; under `core` the core makes it, and the rule is a test of the core ([§05_01](#SP_DSH_05_01));
  - the hidden-window row, run by hand under both shells, has the bound of [SP_MCP_05](./mcp-server.sp.md#SP_MCP_05) under `nwjs`; under `core` it is A8 with the bound of [§02_07](#SP_DSH_02_07).
- **A known defect of the NW.js server, outside the comparison.** A request still pending when its window closes or reloads is answered "Server is shutting down" under `core`, as [SP_MCP_02_01](./mcp-server.sp.md#SP_MCP_02_01) says ([§04_03](#SP_DSH_04_03)). Under `nwjs` the in-page server ends its connections before that answer leaves, and a client sees a broken connection: the server falls short of its own specification there, and it leaves with NW.js. No scenario of the suite holds such a request; the case is not an expectation of the table and not part of what A3 compares.
- **The three lists.** `tools/list`, `resources/list` and `resources/templates/list` are compared, under every shell, with the catalogue files the core is built with; both servers therefore give the same lists.
- **Made equal, not listed.** Two results the NW.js runtime shaped are pinned so that both shells give them: the log lines of an endpoint are written by the page from its status, with the same texts ([§02_07](#SP_DSH_02_07)); the message of a failed file operation starts with the name of the system's error ([§01_02](#SP_DSH_01_02)).
- **An expectation found later** to rest on the NW.js runtime — a text, a number or a means of observation that only that runtime gives — is changed to the part both shells give, for both shells in one change; when there is no common part, it joins the table, and the list of this section is changed in the same change, so the table and the list name the same things. It is never met by an unnamed difference.
- **Scripted answers of native dialogs.** When the program is started with the environment variable `CIRCUITJS_SHELL_TEST_ANSWERS` naming a file, `files.chooseOpen`, `files.chooseSave` and the native question of the close flow show nothing: each takes the first line of that file not taken yet as its answer — a path or `cancel` for a file dialog, `close` or `wait` for the question — and with no line left answers `cancel` and `wait`. The variable is read once, at the start, and the core logs one line that it is set; the file is read at each dialog, so a test adds lines while the program runs. For each dialog answered this way the core appends one line to the record of scripted answers, the file `<answers file>.asked`: the dialog — `chooseOpen`, `chooseSave` or `closeQuestion` — and the answer it got; a test reads there that a dialog was asked. A scripted path is returned as given, without the replace question of `files.chooseSave`. The shell layer uses it; the dialogs themselves are seen by hand ([§05_03](#SP_DSH_05_03)).
- **A test start is kept apart from the user's own copy.** The shell and engine layers start the program on a session bus, a home and a display of their own. The single-program check of [§02_06](#SP_DSH_02_06) goes through the session bus: on the bus of the desktop a test start would hand its arguments to a copy the user runs, and end. Each test start has its own bus, so two starts of one run are two programs, as two starts of the NW.js application are; only a scenario of the second start joins the bus of the first. The suite's NW.js start is kept apart the same way where it can be: a home, a runtime directory and a display of its own, and no session bus at all.
- **What the automation interface reaches.** The engine gives its automation session one page — that of the first window of a run. The page of a further application window or of a help window is not driven through it: a scenario reaches such a window through its endpoint or sees it as a frame of the display. An `alert` of the first window's page is read and answered through the interface.
- **The engine version in a test.** A debug build of the core takes the engine version from the environment variable `CIRCUITJS_SHELL_TEST_ENGINE` when it is set, so that the refusal of [§02_09](#SP_DSH_02_09) can be run on a machine whose engine is new enough; a release build does not read the variable.
- Printing, sound, the clipboard, external links and the native dialogs themselves are checked by hand in the acceptance ([§05_03](#SP_DSH_05_03)): automation cannot see their effect.

## 03. Validation Rules  {#SP_DSH_03}

### 03_01. Who may call  {#SP_DSH_03_01}

- The core serves shell operations to the pages of the windows it opened, loaded from its built-in files, and to no one else. A page from any other origin has the provider `none`.
- The page loads no document of another origin into a frame: the Linux engine does not let the core tell a frame's request from the window's.
- An operation acts for the window that called it: `window.close`, `window.setTitle`, `agent.*` and the dialogs never take a window as an argument.
- **Help windows.** A help window ([§02_04](#SP_DSH_02_04)) is served `app.hello`, `links.openExternal`, `window.setTitle` and `window.close`; every other operation is refused with `not_allowed`. Its `app.hello` returns AppInfo and nothing more: the window gets no core events, and it need not call `app.hello` before its other operations.

### 03_02. Paths and names  {#SP_DSH_03_02}

- **File operations.** `path` is absolute; otherwise `invalid`. A file operation takes any absolute path, as the page can reach any path today; which paths the page asks for is bound by its callers — the user's own choice in a dialog or on the command line, and for agents [SP_AGA_03_09](./agent-api.sp.md#SP_AGA_03_09), which the core also enforces before the relay ([DEC_03](#SP_DSH_DEC_03)).
- **Log file names.** `fileName` is 1 to 120 characters of letters, digits, `.`, `_` and `-`, does not start with `.`, and holds no path separator; otherwise `invalid`. A log operation writes inside the log directory only.
- **Sizes.** `files.read` refuses a file over `maxBytes`; a log text over `LOG_TEXT_MAX` is refused with `too_large`.
- **Titles.** `title` of `window.setTitle` and of `agent.attach` is a string of at most 300 characters; longer is `invalid`.

### 03_03. Endpoint preferences  {#SP_DSH_03_03}

The arguments of `agent.attach` satisfy the constraints of [SP_MCP_01_01](./mcp-server.sp.md#SP_MCP_01_01): `port` 1024..65535, `portRange` 1..100, `port + portRange − 1 ≤ 65535`, `host` one of `localhost`, an IPv4 dotted quad, an IPv6 literal without brackets or zone. A value outside them is `invalid`, and no listener is opened. The Origin rule of [SP_MCP_03_01](./mcp-server.sp.md#SP_MCP_03_01) holds for every listener, whatever the address.

### 03_04. Links and start arguments  {#SP_DSH_03_04}

- The forms of a link, a local web address and a file argument are those of [SP_PLT_02_08](./platform-bridge.sp.md#SP_PLT_02_08). The core classifies; the page reads the circuit and applies the size limits.
- A link over `LINK_MAX` never reaches the page as text.
- `links.openExternal` takes `http`, `https` and `mailto` addresses of at most 2000 characters, without control characters; a text with no scheme or over the length is `invalid`, another scheme `not_allowed`.

### 03_05. The old store  {#SP_DSH_03_05}

- The old profile is read through a copy and is never opened, locked, changed or removed.
- Only entries of `OLD_ORIGIN` are read; entries of other origins and the store's own bookkeeping entries are ignored.
- An entry that does not decode is skipped and named; it does not fail the move.
- The core state file is the only memory of the move in the core; `MOVE_MARK` is the only one in the page — beside the note of the window that moved, which lives no longer than that window.

## 04. State Transitions  {#SP_DSH_04}

### 04_01. Program  {#SP_DSH_04_01}

    [starting] --engine below the floor--> [refused] (message, non-zero exit)
    [starting] --another program of this user runs--> [handed over] (arguments passed, exit 0)
    [starting] --else--> [running] --last application window closed--> [ended]

| From | To | Condition | Side effects |
|------|----|-----------|-------------|
| starting | running | the engine check passed and no other program runs | the log directory is made; the old profile is read ([§02_08](#SP_DSH_02_08)); the first window opens; the start arguments are kept for it |
| running | ended | the last application window closed | the help windows that remain are closed; every endpoint stopped, every own instance record deleted |
| running | (killed) | a crash | the records stay and are deleted by readers as dead ([SP_MCP_04_02](./mcp-server.sp.md#SP_MCP_04_02)) |

### 04_02. Window  {#SP_DSH_04_02}

    [opening] --app.hello--> [ready] --close-request--> [close asked] --keep / Wait with no reply or with keep held--> [ready]
    [close asked] --close / Close / Wait with close held--> [closed]
    [close asked] --Wait with asking held--> [close asked]
    [close asked] --the system asks again, no native question shown--> [close asked]
    [ready] --window.close--> [closed]
    [ready], [close asked] --the page starts loading again--> [opening]

| From | To | Condition | Side effects |
|------|----|-----------|-------------|
| opening | ready | `app.hello` | kept OpenRequests are sent as one `open` event |
| ready, close asked | opening | a reload of the page | the endpoint is stopped and answers its pending requests ([§04_03](#SP_DSH_04_03)); a pending close request ends |
| ready, close asked | closed | [§02_04](#SP_DSH_02_04) | the endpoint is stopped and answers its pending requests ([§04_03](#SP_DSH_04_03)); kept requests go to the next target |
| ready | close asked | the system asks to close the window | the event `close-request` is sent; the limit starts ([§02_04](#SP_DSH_02_04)) |
| close asked | ready | the reply `keep`; Wait of the native question with no reply held or with `keep` held | the request ends |
| close asked | close asked | the system asks again while no native question is shown | the event `close-request` is sent again; the limit starts anew |
| close asked | close asked | Wait of the native question with the reply `asking` held | the request stays pending, without a limit |
| opening | closed | the system asks to close | closed without asking the page |

A help window ([§02_04](#SP_DSH_02_04)) has none of these states: it is never `ready` — its `app.hello` only returns AppInfo ([§03_01](#SP_DSH_03_01)) — and it closes without a question.

### 04_03. Endpoint of a window  {#SP_DSH_04_03}

    [none] --agent.attach--> [starting] --a port bound--> [listening] --window closed or page reloaded--> [stopped]
    [starting] --range exhausted or listen error--> [failed]
    [none] --agent.attach with enabled = false--> [disabled]

| From | To | Condition | Side effects |
|------|----|-----------|-------------|
| starting | listening | a port of the range bound | the instance record is written, or `registryError` is set; the page writes the log lines from the answer ([§02_07](#SP_DSH_02_07)) |
| starting | failed | no port, or a listen error | the reason is kept for `agent.status`; the window works |
| listening | stopped | the window closes or its page is unloaded | the listener is closed; every request still pending, a tool call that waits in the relay included, gets the "Server is shutting down" answer of [SP_MCP_02_01](./mcp-server.sp.md#SP_MCP_02_01) before its connection is closed; the record is deleted. Under `nwjs` the in-page server ends the connections first (`mcp/server/src/index.js`, `stop`), and a client sees a broken connection ([§02_11](#SP_DSH_02_11)) |
| stopped, failed, disabled | starting | `agent.attach` — by a newly loaded page, or again by the same load | as from `none` |

### 04_04. Profile move  {#SP_DSH_04_04}

    [pending] --no old store--> [none-found]
    [pending] --read ok, start step reported--> [done]
    [pending] --read failed--> [failed] --read failed, tries = MOVE_TRIES--> [abandoned]
    [failed] --read ok, start step reported--> [done]
    [failed] --no old store--> [none-found]

| State | The next start |
|-------|----------------|
| `pending`, `failed` | reads the old store |
| `done`, `none-found`, `abandoned` | does not look at the old profile |

## 05. Verification Criteria  {#SP_DSH_05}

### 05_01. Functional Expectations  {#SP_DSH_05_01}

| Contract | Scenario | Input | Expected outcome | Test |
|----------|----------|-------|------------------|------|
| seam | plain browser | `app.hello` in the web variant | `unavailable`; the page runs as a web variant, no shell item is shown | — |
| `files.read` | existing circuit | an absolute path, `maxBytes` 2 000 000 | FileContent with the text, the real path and the size | — |
| `files.read` | missing, directory, too large | — | `not_found`, `not_regular`, `too_large` | keep |
| `files.write` | new file, existing file | `expectedRealPath` null / the real path | the file holds the text; an existing file keeps its permission bits | keep |
| `files.write` | changed target | the target was replaced by a link after the check | `changed`; nothing is written; no staging file stays | keep |
| `files.write` | the staging name exists | a file of the staging name stands in the directory | `io_error` naming `EEXIST`; that file and the target are as they were | keep |
| `files.write` | a directory that refuses | a target in a read-only directory | `io_error` whose message starts with `EACCES`; no staging file stays | keep |
| `files.chooseSave` | cancel | the user cancels | PathChoice with null; the document is unchanged | — |
| `files.chooseOpen` | Open File of the page | the dialog gives the path of a circuit file; then an edit and Save | a new document linked to the file; Save replaces that file and asks for no name | — |
| a file dialog | a second one | a file dialog is asked while the window shows one | `busy`; the first dialog goes on | — |
| `log.append` | bad name | `../x.log` | `invalid`; no file outside the log directory | keep |
| `window.open` | — | File → New Window | a second window with its own documents; the first keeps its state | — |
| `window.close` | — | File → Exit | the window closes at once | — |
| a static page | About in its frame | the page is shown; one of its external links is pressed | it shows the version and the engine of AppInfo; the address goes to `links.openExternal`, the frame stays on the page | — |
| new window by a link | built-in and foreign | a help link of an edit dialog; a link that asks for a new window at an external address, and one at the application's own page | a help window opens; both requests are refused | — |
| help window | what it may call | `links.openExternal` and `files.read` from a help page | the browser opens; `not_allowed` | — |
| close request | unsaved changes | the user closes a window with a modified document | the page's prompt; Cancel keeps the window, Discard closes it | — |
| close request | page does not answer | a page that never replies | after `CLOSE_REPLY_LIMIT` the native question; Close closes the window | — |
| close request | a late reply | the page replies `asking` while the native question is shown; the user chooses Wait | the page's prompt is shown and its Discard closes the window | — |
| `links.openExternal` | allowed and refused | `https://…`; `file:///etc/passwd` | the system browser opens; `not_allowed` | keep |
| `links.setHandler` | on, off, failure | the menu item is checked; unchecked; the registration command fails | the handler file exists and names this program; the file is gone; the file is removed again and the reason is shown | — |
| `window.setTitle` | a document is activated | a title of 40 characters | the window frame shows it | — |
| `onArguments` | classification | a link, a too-long link, an absolute path, a relative path, a switch | `link`, `too-long`, `file`, ignored, ignored | keep |
| `agent.attach` | default preferences | enabled, `127.0.0.1`, 7311, 20 | `listening`; a record `<pid>-<ms>.json`; `initialize` answers at the URL; the page's log holds the line that names the URLs | — |
| `agent.status` | the info dialog | Options → MCP Server... in a window whose endpoint listens | the state, the instance ID, the URLs and the count of tool calls of this window | — |
| `agent.attach` | disabled; bad host | `enabled: false`; `host: "example.com"` | `disabled`; `invalid` and no listener | keep |
| relay | a tool call | `circuit_get` at a window's endpoint | the result equals the one of the NW.js server for the same circuit | — |
| relay | a foreign answer | `agent.answer` with an unknown `callId` | dropped and logged; pending calls are not disturbed | keep |
| relay | the page throws | an Agent API call that raises | `isError`, issue `internal_error` with the message | — |
| start step | retry after a failed run | a new store that holds keys a run without the move wrote; then a second report in the same run | the old values replace them and `MOVE_MARK` is set; `not_allowed` | — |
| start step | the old profile does not fit | items that together pass `NEW_STORE_SIZE`, on a prepared scratch home | the shortest are written, `MOVE_ROOM` is free, `MOVE_MARK` is set; the keys left out are in `leftOut` and in the message | keep |
| start step | a run ended between the mark and the report | a store that holds `MOVE_MARK` with its lists while the state is `pending` | the step writes nothing and reports the `written` and `leftOut` of the mark | — |
| start step | the mark is cleared in the run of the move | the page's storage emptied, a value stored, the page loaded again in the same window | nothing is written and nothing reported; another start, with no note, moves | — |
| `readOldProfile` | three stores | a log-only store; a large log; a store with a table file, a rewritten and a removed key | every key and value equal to what the old page saw | keep |
| engine check | older engine | a reported version below the floor | the message; no window; non-zero exit | keep |
| a hidden window | the engine knows the window is hidden | the window of the program unmapped on the virtual display of the shell layer; after one run that is not counted, three agent runs of about a second with the window visible and three with it unmapped | the median of the hidden runs is at most 1.5 times the median of the visible ones ([§02_07](#SP_DSH_02_07)) | keep |
| a hidden window | the engine does not offer the switch | the lookup of the switch given a list of features without its name (a test of the core) | one log line; the window is created all the same | — |

### 05_02. Invariant Checks  {#SP_DSH_05_02}

| Invariant | Verification method | Test |
|-----------|---------------------|------|
| The old profile is unchanged by any start of the new shell | a digest of the old profile's directory before and after a first start with a move | keep |
| The move runs once | a second start after `done` does not open the old store (it may be removed between the starts) | — |
| A refused operation changes nothing | `files.write` refused with `changed` or `not_regular` leaves the target and its directory as they were | keep |
| One endpoint per application window, one record per endpoint | two windows → two records with one `pid` and different names; closing one deletes its record only | — |
| The core server serves MCP only | a request for a page file at an endpoint's address answers 404 | — |
| Only pages of the core's windows get operations | the page taken from another origin gets `unavailable` | — |
| The web variant needs no core | the page tests pass with no toolchain of the core installed | — |
| A window keeps working when its endpoint failed | with every port of the range taken, the window opens and simulates; `agent.status` is `failed` | — |

### 05_03. Integration Scenarios  {#SP_DSH_05_03}

The acceptance list of [C_DSH_03_08](./desktop-shell.concept.md#C_DSH_03_08), run on the packaged core variant on Linux x64. Its results are recorded in the plan.

| # | Scenario | Steps | Expected result | Test |
|---|----------|-------|-----------------|------|
| A1 | Speed | the probe of [C_DSH_DEC_04](./desktop-shell.concept.md#C_DSH_DEC_04): three runs in the packaged application and three in the bare engine, on the same day, real display with a GPU and window size | per circuit, the median frames and the median solver steps per second of the packaged application are not below the bare engine's by more than 10 %. A circuit below the bound fails A1: it is reported with its measurements, and the developer decides on it with the list | — |
| A2 | Files | Open, Save, Save As — once by hand with the native dialogs, and through the shell layer with scripted answers; change the file outside, then Save; write a log | the file content is right; the question before overwriting a changed file; a log file in the log directory | — |
| A3 | MCP | the MCP end-to-end suite against the core variant | the expected results of [§02_11](#SP_DSH_02_11): the suite passes, its bridge scenarios included; what an agent sees and what the page shows and logs equal the run against NW.js; what differs by shell is the list of that section as it stands at acceptance — the suite's table names the same things — and nothing else | keep |
| A4 | Windows and starts | New Window; a second start with a link, with a file, with a too-long link; close with unsaved changes; a help link of an edit dialog; resize the window, end and start the program | a second window; the circuit opens in the target window; one message for the too-long link; the prompt; a help window; the size is back | — |
| A5 | By hand | an external link from the help page; print a circuit; copy and paste between two windows; Copy in the MCP info dialog; a circuit with a speaker | the browser opens; the print dialog prints; the paste holds the elements; the clipboard holds the command line; sound is heard | — |
| A6 | Old profile | a first start beside a profile written by the packaged NW.js application; then start the NW.js application | settings, models and open circuits are there; the NW.js application opens its unchanged profile | — |
| A7 | Offline and size | a start with the network off; the sizes of the three outputs | the application works; the sizes are recorded | — |
| A8 | Hidden window | an agent run with the window visible, minimised, covered, on another workspace | the ratio of [§02_07](#SP_DSH_02_07) holds; calls are answered | — |

### 05_04. Edge Cases and Boundaries  {#SP_DSH_05_04}

| Case | Input | Expected behavior | Test |
|------|-------|-------------------|------|
| Two starts at once, no program running | two files opened together in a file manager | both open: one start becomes the program, the other hands over and its request is kept until the page is ready | — |
| The link limit of the new shell | links of 30 000, 60 000 and 120 000 characters given to a second start | each arrives or is refused whole; the largest size that arrives is recorded, and `LINK_MAX` changes only by a change of [§01_09](#SP_DSH_01_09). Measured 2026-12-29 (shell 2.13.1, WebKitGTK 2.54.5): all three arrive whole in the core of the running program; for those over `LINK_MAX` the core gives the page a `too-long` request in their place ([§03_04](#SP_DSH_03_04)), and the page shows its message; `LINK_MAX` stays | — |
| The base port is taken | another program holds 7311 | the endpoint listens on 7312 | — |
| A reload of the page | the page of a window is reloaded while a tool call is pending | the call is answered "Server is shutting down"; after the load the endpoint listens again | — |
| The old store is in use | the NW.js application runs during the first start of the new shell | the copy is read or the try fails and is repeated at the next start; the NW.js application is not disturbed | — |
| The new store refuses an item | an item larger than the new store accepts, or items that together pass `NEW_STORE_SIZE` | the shorter items are written and `MOVE_ROOM` is left free; `MOVE_MARK` is set; each key left out is named in `leftOut` and in the message, and stays in the old profile | — |
| No session bus | two starts in a session that has no session bus | each start is a program with a window of its own and its own instance records; no start fails; the profile is shared without a guard ([§02_06](#SP_DSH_02_06)) | — |
| The state file is damaged | `shell-state.json` holds no JSON | it is kept under another name; the defaults apply; a move that was `done` is protected by `MOVE_MARK` | keep |
| The log directory cannot be made | the temporary directory is read-only | the fallback directory is used; the application starts | — |
| A fractional display scale | a display scale of 1.25 | the page is drawn at a whole scale; A1 is measured at that size | — |

## 06. Reversibility  {#SP_DSH_06}

### 06_01. Rollback Strategy  {#SP_DSH_06_01}

| Aspect | Rollback approach |
|--------|-------------------|
| Data/state changes | The old profile is never written, so the NW.js application keeps its data. The new store and the state directory of the core belong to the new shell only and can be deleted; deleting both makes the next start move the old profile again |
| Artifacts | Before the acceptance: the sources of the core, the `core` provider, the third build variant and the shell and engine test layers are removed; the `nwjs` provider and both older variants stay as they are. After the removal of NW.js the way back is the project history |
| Dependent modules | SP_MCP, SP_PLT, SP_FBR, SP_LOG keep their present contracts while the `nwjs` provider exists; at the removal their runtime sections are rewritten to refer to this specification ([C_DSH_03_08](./desktop-shell.concept.md#C_DSH_03_08)) |
| External contracts | The endpoint, the tool catalogue, the registry and the link scheme do not change in form, so agent hosts, the bridge and saved links need no change in either direction |

Data written by the user under the new shell after the move does not flow back into the old profile: a user who returns to the NW.js application finds the state of the day of the move ([C_DSH_DEC_02](./desktop-shell.concept.md#C_DSH_DEC_02)).

## 07. Design Decisions  {#SP_DSH_DEC}

### DEC_01 — How does the new shell read the old profile?  {#SP_DSH_DEC_01}

> **Status:** resolved
> **Date:** 2026-12-29
> **Decision owner:** developer
> **Level:** concept

**Question:** [C_DSH_DEC_08](./desktop-shell.concept.md#C_DSH_DEC_08): does the core read the old store directly, or does the NW.js application export it?

**Options considered:**
| Option | Consequence |
|--------|-------------|
| A — the core reads a copy of the old store | Every user keeps their data at the first start; the core holds a reader of the store's format |
| B — the NW.js application writes its data to a plain file | A simple format; only users who ran one last NW.js version keep their data |

**Decision:** A — «Ядро читає копію». The decision is recorded once, as [C_DSH_DEC_08](./desktop-shell.concept.md#C_DSH_DEC_08); this entry keeps the evidence of the trial that record asked for.
**Rationale:** The trial the concept asked for returned every key unchanged. A real profile of NW.js 0.123.0 (engine 160.0.8195.45) was copied and read two ways — by a reader written for the trial and by a library that reads the store's format — and compared with what the page of the NW.js application itself reported for the same copy:

| State of the store | Keys | Characters | Result |
|--------------------|------|------------|--------|
| the developer's profile as found: a log file only | 2 | 558 | equal |
| the copy after the page wrote 26 more keys (Latin, Cyrillic, characters outside the basic plane, an empty value, a removed key): a 3.3 MB log | 28 | 3 100 681 | equal |
| the copy after a further 1.5 MB, one key rewritten, one removed: a table file of 2.7 MB and a log | 37 | 4 450 699 | equal |

The read of the largest store took 0.03 s; the digest of the source directory was the same before and after.
**Rejected because:** B — it leaves out every user who does not start a last NW.js release first, and it adds code to the application that is being removed.

**Resolution trigger:** the design sign-off. With B, [§02_08](#SP_DSH_02_08) is replaced by an export of the NW.js application and a read of its file.

**Not covered by the trial:** a profile written by the packaged NW.js application (A6 checks that it has the same origin), a store read while the NW.js application runs, a profile of an older NW.js version.

### DEC_02 — Where do the server preferences live, and when does an endpoint start?  {#SP_DSH_DEC_02}

> **Status:** resolved (agent)
> **Date:** 2026-12-29
> **Decision owner:** agent (SpecAuthor)
> **Level:** specification

**Question:** The server moves into the core, and its four preferences are stored in the page's preference store, which the core cannot read.

**Options considered:**
| Option | Consequence |
|--------|-------------|
| A — the page passes the preferences with `agent.attach`, and the endpoint starts then | The preference store and its dialog stay as they are; the preferences move with the rest of the user data; an endpoint exists only when its page can answer |
| B — the core keeps the preferences in its own file and starts endpoints itself | An endpoint may listen before its page is loaded; a second preference store, a second move rule, a reworked dialog |

**Decision:** A.
**Rationale:** An endpoint is of no use before the Agent API of its page exists, and the present server starts at the same moment.
**Rejected because:** B — two stores for one kind of data, with no gain an agent sees.

### DEC_03 — Which paths may a file operation take?  {#SP_DSH_DEC_03}

> **Status:** resolved
> **Date:** 2026-12-29
> **Decision owner:** developer
> **Level:** concept

**Question:** [C_DSH_03_01](./desktop-shell.concept.md#C_DSH_03_01) said, before this decision, "a file operation takes circuit and log files only, as the agent file actions already do". The user's Open and Save take any file name today.

**Options considered:**
| Option | Consequence |
|--------|-------------|
| A — file operations take any absolute path; the agent's bound stays and is enforced by the core too | The user's Open and Save work as today, with any extension; a defect of the page could ask the core for any file the user can read, as under NW.js today |
| B — every file operation takes `.txt` and `.json` paths only | A narrower core; a circuit saved under another extension, or without one, can no longer be opened or saved |

**Decision:** A — «Будь-який шлях».
**Rationale:** B takes a function away from the user to guard against a defect nobody has found; A changes nothing for the user and tightens the agent's bound, which the core now checks itself.
**Rejected because:** B — a regression of Open and Save.
**Resolution trigger:** the design sign-off. With A the sentence of C_DSH §3.1 is reworded; with B §03_02 and the rows of §05_01 change.

### DEC_04 — Which is the oldest engine?  {#SP_DSH_DEC_04}

> **Status:** resolved
> **Date:** 2026-12-29
> **Decision owner:** developer
> **Level:** concept

**Question:** [C_DSH_03_06](./desktop-shell.concept.md#C_DSH_03_06) asks the specification to name the oldest engine version the application is accepted with.

**Options considered:**
| Option | Consequence |
|--------|-------------|
| A — the release line that was measured and will be accepted: WebKitGTK 2.54 | Every start runs on an engine the acceptance covered; a user of an older distribution gets the message until the floor is lowered by a run of the engine layer on that version |
| B — the oldest version the shell itself supports | More users start; the page was never run on those engines |

**Decision:** A — «WebKitGTK 2.54».
**Rationale:** The concept refuses to open a window on an engine nobody checked. The floor is one constant; lowering it is a run of the engine layer and A1 on the older engine, then a change of [§01_09](#SP_DSH_01_09).
**Rejected because:** B — it promises what was not measured.
**Resolution trigger:** the design sign-off. With B, `ENGINE_FLOOR` of [§01_09](#SP_DSH_01_09) becomes the shell's own floor and the message of [§02_09](#SP_DSH_02_09) names that version.

### DEC_05 — How does the moved data enter the page's storage?  {#SP_DSH_DEC_05}

> **Status:** resolved (agent)
> **Date:** 2026-12-29
> **Decision owner:** agent (SpecAuthor)
> **Level:** specification

**Question:** The page reads its preferences while it starts, before it can wait for an answer of the core.

**Options considered:**
| Option | Consequence |
|--------|-------------|
| A — the core hands the items to a start step that runs in the window before any script of the page | The page starts once, with the data in place; the page code is not changed for the move |
| B — the page asks for the items with a shell operation, writes them and reloads itself | One more operation and a visible second load at the first start |

**Decision:** A.
**Rationale:** No reload and no change of the start order of the page.
**Rejected because:** B — a reload the user sees, and a start of the page with empty settings in between.

### DEC_06 — What keeps the page of a hidden window at pace?  {#SP_DSH_DEC_06}

> **Status:** resolved (agent)
> **Date:** 2026-12-29
> **Decision owner:** agent (Implementer)
> **Level:** plan

**Question:** NW.js is started with switches that stop the engine from slowing a hidden page ([SP_MCP_02_06](./mcp-server.sp.md#SP_MCP_02_06)). Whether the Linux engine slows such a page, and what stops it, was not exercised by the prototype.

**Options considered:**
| Option | Consequence |
|--------|-------------|
| A — the engine keeps pace by itself, or by a setting of the engine or the shell | Nothing more to build |
| B — the core keeps the page awake while an agent call is pending | More code in the core and in the seam |
| C — neither works | The requirement of [§02_07](#SP_DSH_02_07) cannot be met; the question returns to the developer with the measured pace |

**Decision:** A, by a setting of the engine: for every window it creates the core switches off the engine feature `HiddenPageDOMTimerThrottling`.
**Rationale:** Measured on the prototype in [PL_DSH Phase 1](./desktop-shell.plan.md#PL_DSH_P1), WebKitGTK 2.54.5. A page the engine knows to be hidden gets about 3 timer calls a second in place of 50, and an agent run that took 0.4–1.0 s took 10.9 s. With the feature off the hidden page got 50 timer calls a second and the same run took 0.26–0.49 s. On the developer's desktop (KDE Plasma on Wayland) the engine did not learn that a minimised, covered or moved window was hidden, and the pace held without the setting; the setting is what makes the result hold where the engine does learn it. The engine's library lets an application switch its features since version 2.42, which is below `ENGINE_FLOOR`; version 2.54.5 lists this one.
**Rejected because:** B — more code in the core and in the page for what one setting gives; C — not needed.
**Left for the acceptance:** A8 on the developer's desktop, by hand ([§05_03](#SP_DSH_05_03)); other engines (Windows, macOS) are measured when those builds are made.

### DEC_07 — How is a native dialog answered in a test?  {#SP_DSH_DEC_07}

> **Status:** resolved (agent)
> **Date:** 2026-12-29
> **Decision owner:** agent (SpecAuthor)
> **Level:** specification

**Question:** The Save and Open scenarios of the end-to-end suite answer the page's file chooser through the debugging protocol. Under the provider `core` the dialogs are native and the engine's automation interface does not reach them.

**Options considered:**
| Option | Consequence |
|--------|-------------|
| A — the program takes the answers from a file named by an environment variable at its start | The critical Save flow keeps an automated check on the packaged program; the shipped program holds a path that shows no dialog, open to whoever sets the variable of the user's own session |
| B — the test drives the native dialog through the display | Nothing in the program; the test depends on the toolkit, the desktop and the dialog's layout |
| C — dialogs are checked by hand only | Nothing to build; the Save flow loses its automated check under the new shell |

**Decision:** A.
**Rationale:** Save is the one `critical` contract of the seam, and its scenarios are the ones that found defects before. The variable gives nothing to a party that could not already write the user's files.
**Rejected because:** B — a test that breaks with the desktop, not with the program. C — the acceptance would rest on a manual run for the contract that needs a repeatable one most.

### DEC_08 — In which language does the core show its own texts?  {#SP_DSH_DEC_08}

> **Status:** resolved (agent)
> **Date:** 2026-12-29
> **Decision owner:** agent (SpecAuthor)
> **Level:** specification

**Question:** The page has locale files; the core shows three kinds of text itself — the engine message, the close question and the titles of its dialogs ([§02_01](#SP_DSH_02_01)). The engine message appears before any page, so the page's locale is not known then.

**Options considered:**
| Option | Consequence |
|--------|-------------|
| A — English | Three short texts in one language; the buttons of the native dialogs follow the system's language by themselves; a user of another locale reads an English sentence in two rare situations |
| B — the page's locale, handed to the core and kept in its state file | Texts in the user's language after the first run; a second set of translations kept in the core, and the engine message still English at a first start |

**Decision:** A.
**Rationale:** The texts appear when the engine is too old or a page does not answer — rare, and never in the normal flow. B adds a second place for translations before anything shows the need.
**Rejected because:** B — cost with no observed need; it returns through the backlog item "native texts localised" of the plan when a user asks.

### DEC_09 — Who finds out that drawing is not accelerated?  {#SP_DSH_DEC_09}

> **Status:** resolved (agent)
> **Date:** 2026-12-29
> **Decision owner:** agent (Implementer)
> **Level:** specification

**Question:** [§02_09](#SP_DSH_02_09) had the page check whether the engine draws in software. In the window of the core the page cannot: WebKitGTK tells a page the same renderer name on every system ("Apple GPU", "WebKit WebGL"), with and without a GPU — seen in Phase 4 of the plan on a virtual display that draws with `llvmpipe`.

**Options considered:**
| Option | Consequence |
|--------|-------------|
| A — the core asks the system for the renderer's name through a drawing context of the window's toolkit, once per run, and gives a software renderer's name in AppInfo | The page keeps the warning, the message and the preference; one small piece of system code in the core, per operating system |
| B — the page asks through WebGL | Works in Chromium only; in the core's window the notice would never appear |
| C — no notice | The user of a machine without a GPU meets a slow simulator with no word of the cause |

**Decision:** A.
**Rationale:** On the virtual display the core read `llvmpipe (LLVM 23.1.5, 256 bits)` and the page showed the message once per profile and logged the warning at every start. A name that is not of a software renderer, or no answer, gives null and no notice, so a wrong guess never tells a user that a working GPU is absent.
**Rejected because:** B — the engine hides the name from a page; C — [C_DSH_03_09](./desktop-shell.concept.md#C_DSH_03_09) asks that the user is told.


## Changelog

| Date | Change |
|------|--------|
| 2026-12-29 | Initial version |
| 2026-12-29 | Design review, round 1: the MCP suite split by shell and scripted answers of native dialogs (§02_11); help windows, the page's close prompt and the remembered window size (§02_04); in a retried move the old value wins (§02_08); DEC_01 and DEC_04 moved to the developer as `proposed` |
| 2026-12-29 | Design review, round 2: the split of the MCP suite by shell is complete — driving, one differing expectation, three of one shell only, and three results made equal (§02_11); `EndpointStatus.log`, the form of an `io_error` message, the staging name, one answer for requests pending at a close (§01_02, §01_06, §02_02, §02_07, §04_03); what a help window may call (§03_01); a late reply in the close flow (§02_04); DEC_08 |
| 2026-12-29 | Design review, round 3: giving a path to a file dialog, seeing that one was asked and a Save dialog left unanswered are driving forms, with the record of scripted answers; a request pending at a close is a named difference, not an equal result; the list changes with the suite's table (§02_11); the page writes the endpoint's log lines from the status, with `removedRecords` and `registryError` in place of `log` (§01_06, §02_07); the single-program check goes through the session bus, and a test start has a bus of its own (§02_06, §02_11); the window states hold the outcomes of Wait (§04_02); the kind of a window is fixed at its creation (§02_04) |
| 2026-12-29 | Design review, round 4: `removedRecords` counts the unfinished record files too (§01_06); what holds with no session bus (§02_06, §05_04); the request pending at a close is a known defect of the NW.js server, outside the comparison (§02_11); the title, the kind of an application window, the `starting → listening` row |
| 2026-12-29 | Design sign-off: DEC_01, DEC_03 and DEC_04 resolved by the developer, each as A |
| 2026-12-29 | PL_DSH Phase 1: DEC_06 resolved — the core switches off the engine's timer slowing of a hidden page (§02_07); the bound of the new store measured and named, the start step writes the shortest values first (§01_09, §02_08, §05_04) |
| 2026-12-29 | Review of Phase 1: the window start step keeps `MOVE_ROOM` free and gives `MOVE_MARK` its place (§02_08, new constants `MOVE_ROOM`, `MOVE_PROBE`); the keys the new store had no room for are reported apart, as `leftOut`, and `MOVE_MARK` holds the outcome of the move (§01_08, `profile.moveDone`); `AppInfo.profileMove.oldFolder`; the order of the move is C_DSH DEC_10; the bound of the store is stated as measured (ASCII, Cyrillic); the hidden-window row compares medians; new rows in §05_01 |
| 2026-12-29 | PL_DSH Phase 2: §02_02 «A Save that waits» gains two rules found in the code — a change made while a Save waits keeps the document modified; the wait covers the file operations and binds the user's Save only |
| 2026-12-29 | Review of Phase 2: §02_02 — a Save ends when its document was linked to another file meanwhile, a Save As that meets a waiting Save tells the user, a new file under `nwjs` keeps the process default; §02_03 — only a failed `log.append` is silent |
| 2026-12-29 | PL_DSH Phase 3: §02_01 which page loads the seam, and the static pages' common code; §02_04 `window.open` and `window.setTitle` under `nwjs`; §02_06 the provider `nwjs` reads the arguments in the page; §05_01 rows `window.close` and a static page. |
| 2026-12-29 | Review of Phase 3: §01_05 — an event of a type the page does not listen to yet is kept by the seam for the first handler of that type, under every provider |
| 2026-12-29 | PL_DSH Phase 4: DEC_09 — the core, not the page, finds out that drawing is not accelerated (§01_04 `engine.softwareRenderer`, §02_09); the seam keeps at most 100 events of a type (§01_05); the core's own log file (§02_03); a help window's title, and the page's `alert` and `confirm` stay the engine's (§02_04); a build after a change of the page (§02_10); what the automation interface reaches and the engine version of a debug build (§02_11); the link limit measured (§05_04) |
| 2026-12-29 | Review of Phase 4: §02_09 "Missing engine" names what refuses an engine too old to load; §05_04 the link limit — the core, not the page, takes a link over `LINK_MAX` out |
| 2026-12-29 | Review of Phase 4, round 2: §02_09 "Missing engine" says what a user of the plain archive gets from an engine too old to load — the loader's own error; the start script checks presence only | Claude |
| 2026-12-29 | PL_DSH Phase 6: §02_02 Open File of the page asks `files.chooseOpen` (the provider `nwjs` answers `unavailable` and its file input serves), one dialog per window, sizes in bytes; §02_03 the core's own log is not a name of a page; §02_05 how the provider `core` opens an address and writes the handler entry; §03_04 an address without control characters; §05_01 two rows | Claude |
| 2026-12-29 | Review of PL_DSH Phase 6: §02_02 a link to a missing file, a path that is not Unicode text (`changed` for a write, `EILSEQ` for a chosen path), permission bits that cannot be set, `files.read` looks at the opened file, `suggestedName` of at most 255 characters; §02_03 a log file is never written through a link; §02_05 the handler entry has one name shared by every copy | Claude |
| 2026-12-30 | PL_DSH Phase 7: §02_07 the info dialog asks `agent.status` while it shows; details of the endpoint under `core` (`localhost`, the status before an attach, an abandoned start, the text of a result); §02_11 a window named by its record, the NW.js test start without a session bus |
| 2026-12-30 | Review of PL_DSH Phase 7: §02_07 details of the endpoint under `core` — the status after a reload, an attach for a closed window, a listener without its owner, several `Origin` headers |
| 2026-12-30 | PL_DSH Phase 8: §02_07 a path outside the file rule of agents is answered by the core with the page's result; §02_04 what a new window opens with; §02_11 reading the page after file work, recording Agent API calls, the launcher as the application wrapper, the second differing expectation, the three lists |
| 2026-12-30 | Review of PL_DSH Phase 8: §02_07 the path of a file action is judged before every other argument, the document and the state of the window; §02_11 the limit of the handle's wait and what it does not wait for |
| 2026-12-30 | PL_DSH Phase 9: §01_04 `announce` is given to one application window until its page loads again; §01_08 the name of a set-aside state file and what counts as unparsable; §01_09 `MOVE_STORE_MAX` in bytes; §02_08 details of the read, of the step and of the message |
| 2026-12-30 | Review of PL_DSH Phase 9: §02_08 the window that made the move keeps a note for its own life and does not write again when the mark is gone |
| 2026-12-30 | Review of PL_DSH Phase 9, round 2: §02_08 the note of the window in the algorithm of the step, set also by a window that reported from the mark; the dialog names ten keys of a list; §03_05; §05_01 row "the mark is cleared in the run of the move" |
| 2026-12-30 | PL_DSH Phase 10: §02_09 the start script of the archive and where the floor is written; §02_10 the three files, what the system packages and the archive hold, the rpm's dependency without a version, the build's check of the page |
| 2026-12-30 | Review of PL_DSH Phase 10: §02_09 the floor is in the deb only, the start script's two ways around a false refusal, the first message tool found; §02_10 the files are replaced together, the icon of the archive's entry |
