// The handle: what a scenario may ask of a running application, whatever the shell
// (SP_DSH_02_11, "One suite, two shells" — the heading "Driving"). Each shell's launcher builds one
// with `makeHandle`: the NW.js launcher of tests/mcp/e2e.mjs over the debugging protocol and the
// runtime's calls, the core's launcher (launch.mjs) over WebDriver, the shell's operations and the
// scripted answers. A scenario that asks the handle, and nothing else, does not know which shell runs.
//
// Data
//   shell      'nwjs' | 'core'
//   name, dir  the name of the start and its run directory
//   home       the scratch home of the start
//   pid        the process the page's instance record names (the window's own under NW.js, the program's under the core)
//   runtime    what runs the page: {shell, ...versions}
// Calls (all asynchronous)
//   ev(script, timeoutMs)          the value of a script of the first window's page (of its last expression
//                                  statement); a promise is awaited; `timeoutMs` is the time it may take
//   A(op, args)                    a call of the Agent API; the parsed result
//   status()                       the status of the window's endpoint (agent.status of the seam)
//   pressKey(key, {ctrl, shift, alt})   a key the user presses in the first window ('a', 'Enter', 'Escape')
//   click(x, y)                    a press of the left button at a point of the first window's page
//   openWindow()                   what the user's "New Window" does
//   pages()                        the application's windows (help windows are not among them); each entry is
//                                  accepted by closeWindow
//   closeWindow(target, force)     closes a window: `target` is an entry of pages(), an instance record, or
//                                  null for the first window; `force` closes without the page's prompt
//   chooseFile(kind, path, ask)    gives `path` to a file dialog of `kind` ('open' | 'save'); `ask` is the page's
//                                  action that asks for the dialog (under NW.js it is run only when no file
//                                  input of the kind waits already; under the core always)
//   watchFileDialog(kind)          starts watching for a dialog of the kind
//   fileDialogAsked(kind)          whether a dialog of the kind was asked since the watch began
//   answerDialogs(lines)           the core only: lines for the scripted answers (the native close question)
//   clipboardText(text)            NW.js only: the clipboard's text; with an argument, sets it first
//   recordAgentCalls()             starts recording the calls of the page's Agent API that the window's endpoint makes
//                                  (under NW.js around the entry the in-page server calls, under the core at the
//                                  seam: the core's `agent-call` events and the page's `agent.answer`)
//   agentCalls()                   the calls recorded since the last asking, in order: [{op, args, res}]
//   quit()                         ends the application the user's way (storage written); true when it ended by itself
//   kill()                         ends it at once
//   waitExit(ms)                   true once the application's processes are gone
// A launch may name a prepared home (`home`), an earlier handle to start again on its profile
// (`again`), and that it does not wait for the endpoint (`waitServer: false`).

import fs from 'node:fs';
import path from 'node:path';

export const HANDLE_DATA = ['shell', 'name', 'dir', 'home', 'pid', 'runtime'];
export const HANDLE_CALLS = ['ev', 'A', 'status', 'pressKey', 'click', 'openWindow', 'pages', 'closeWindow', 'chooseFile', 'watchFileDialog',
  'fileDialogAsked', 'answerDialogs', 'clipboardText', 'recordAgentCalls', 'agentCalls', 'quit', 'kill', 'waitExit'];
/** The calls one shell alone has; under the other the handle's call throws, naming the shell. */
export const ONE_SHELL_CALLS = { answerDialogs: 'core', clipboardText: 'nwjs' };

/**
 * Builds a handle from a launcher's members: every datum and call of the contract must be there
 * (a call of the other shell alone is filled with one that throws); `extra` holds what only the
 * launcher's own layer uses and is reached as `handle.own`.
 */
export function makeHandle(members, extra = {}) {
  const h = { own: extra };
  for (const k of HANDLE_DATA) {
    if (!(k in members)) throw new Error(`handle: the launcher gave no ${k}`);
    h[k] = members[k];
  }
  for (const k of HANDLE_CALLS) {
    if (typeof members[k] === 'function') { h[k] = members[k]; continue; }
    const only = ONE_SHELL_CALLS[k];
    if (only && only !== members.shell) { h[k] = async () => { throw new Error(`handle: ${k} is a call of the shell ${only} only (this is ${members.shell})`); }; continue; }
    throw new Error(`handle: the launcher gave no ${k}`);
  }
  const unknown = Object.keys(members).filter((k) => !HANDLE_DATA.includes(k) && !HANDLE_CALLS.includes(k));
  if (unknown.length) throw new Error(`handle: not in the contract: ${unknown.join(', ')} (put a launcher's own member into "extra")`);
  return h;
}

/** The page expression of an Agent API call; `callAsync` serves every contract (SP_AGA_02). */
export function agentExpr(op, args) {
  return `new Promise(function (resolve) { CircuitJS1Agent.callAsync(${JSON.stringify(op)}, ${JSON.stringify(JSON.stringify(args || {}))}, resolve); })`;
}

/** The names of the file dialogs in the record of scripted answers (SP_DSH_02_11). */
export const FILE_DIALOGS = { open: 'chooseOpen', save: 'chooseSave' };

/** An English text of the page with its translations in the locale files of a built page (`siteDir`). */
export function localeTexts(siteDir, key) {
  const out = new Set([key]);
  const dir = path.join(siteDir, 'circuitjs1');
  for (const f of fs.readdirSync(dir).filter((n) => /^locale_.*\.txt$/.test(n))) {
    for (const line of fs.readFileSync(path.join(dir, f), 'utf8').split('\n')) {
      const m = /^"(.*)"="(.*)"\s*$/.exec(line);
      if (m && m[1] === key) out.add(m[2].replace(/<[^>]*>/g, '').replace(/&nbsp;/g, ' ').trim());
    }
  }
  return [...out];
}
