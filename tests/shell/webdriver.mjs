// A minimal client of the W3C WebDriver protocol: the part the shell layer uses (SP_DSH_02_11).
// It talks to the engine's own driver (WebKitWebDriver); the session it opens is the page of the
// first window of the program the driver starts.

const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

/** W3C codes of the keys a scenario names; any other key is its own character. */
const KEY_CODES = { Control: '\uE009', Shift: '\uE008', Alt: '\uE00A', Enter: '\uE007', Escape: '\uE00C', Tab: '\uE004', Delete: '\uE017', Backspace: '\uE003' };
const codeOf = (key) => KEY_CODES[key] || key;

/** Waits until the driver at `base` answers its status request. */
export async function driverUp(base, tries = 100) {
  for (let i = 0; ; i++) {
    try { await fetch(base + '/status', { signal: AbortSignal.timeout(2000) }); return; } catch (e) { if (i >= tries) throw new Error('the WebDriver server did not start at ' + base); }
    await sleep(100);
  }
}

async function request(base, method, p, body, timeoutMs) {
  const r = await fetch(base + p, { method, signal: AbortSignal.timeout(timeoutMs), headers: { 'content-type': 'application/json' }, body: body === undefined ? undefined : JSON.stringify(body) });
  const j = await r.json();
  if (j.value && j.value.error) { const e = new Error(j.value.error + ': ' + j.value.message); e.wd = j.value.error; throw e; }
  return j.value;
}

/**
 * Opens a session. `capabilities` is the `alwaysMatch` object. The session's calls throw an Error
 * whose `wd` holds the protocol's error code.
 */
export async function openSession(base, capabilities, { scriptTimeoutMs = 60000 } = {}) {
  const v = await request(base, 'POST', '/session', { capabilities: { alwaysMatch: capabilities } }, scriptTimeoutMs + 10000);
  return attachSession(base, v.sessionId, { scriptTimeoutMs });
}

/**
 * The calls of a session that is open already, by its id: the driver serves a session to any client
 * that names it, so the process that started the program and a test beside it can share one. Two
 * clients of one session are not to send scripts with different time limits at once.
 */
export async function attachSession(base, sessionId, { scriptTimeoutMs = 60000 } = {}) {
  const rq = (method, p, body, timeoutMs = scriptTimeoutMs + 10000) => request(base, method, p, body, timeoutMs);
  const S = '/session/' + sessionId;
  await rq('POST', S + '/timeouts', { script: scriptTimeoutMs });
  // the driver ends a script after the session's script timeout: a call that names a time sets it first
  let scriptTimeout = scriptTimeoutMs;
  const setScriptTimeout = async (ms) => { if (ms !== scriptTimeout) { await rq('POST', S + '/timeouts', { script: ms }); scriptTimeout = ms; } };
  /** True for the protocol's "no alert is open"; any other failure (a dead session, a timeout) is thrown on. */
  const noAlert = (e) => { if (e.wd === 'no such alert') return true; throw e; };
  const keyActions = (key, mods) => {
    const held = [['ctrl', 'Control'], ['shift', 'Shift'], ['alt', 'Alt']].filter(([flag]) => mods && mods[flag]).map(([, name]) => codeOf(name));
    const k = codeOf(key);
    return [...held.map((value) => ({ type: 'keyDown', value })), { type: 'keyDown', value: k }, { type: 'keyUp', value: k }, ...held.slice().reverse().map((value) => ({ type: 'keyUp', value }))];
  };
  return {
    id: sessionId,
    base,
    /**
     * The value of a script of the page — of its last expression statement, as the debugging protocol
     * of the other shell gives it, so `a(); b()` and `(function () { ... })()` both work. A promise is
     * awaited, a rejection or an exception is thrown here (with the `code` of a ShellError when it has
     * one), `undefined` comes as null. `timeoutMs` is the time the script may take (default: the
     * session's); calls with different times are not to run at once.
     */
    async ev(expr, timeoutMs) {
      const script = 'var cb = arguments[arguments.length - 1];'
        + ' var fail = function (e) { cb({ e: String(e && e.message !== undefined ? e.message : e), code: e && e.code }); };'
        + ' try { Promise.resolve((0, eval)(arguments[0])).then(function (v) { cb({ v: v === undefined ? null : v }); }, fail); } catch (e) { fail(e); }';
      const ms = timeoutMs || scriptTimeoutMs;
      await setScriptTimeout(ms);
      const r = await rq('POST', S + '/execute/async', { script, args: [String(expr)] }, ms + 10000);
      if (r && 'e' in r) { const e = new Error(r.e); if (r.code) e.code = r.code; throw e; }
      return r ? r.v : null;
    },
    /** The text of the page's open alert or question, or null when none is open. */
    async alertText() { try { return await rq('GET', S + '/alert/text'); } catch (e) { noAlert(e); return null; } },
    /** Answers the open alert; false when none is open. */
    async acceptAlert() { try { await rq('POST', S + '/alert/accept', {}); return true; } catch (e) { noAlert(e); return false; } },
    async dismissAlert() { try { await rq('POST', S + '/alert/dismiss', {}); return true; } catch (e) { noAlert(e); return false; } },
    /** A click of the driver on the element a CSS selector finds: a user's press, with the engine's own handling. */
    async clickElement(css) {
      const el = await rq('POST', S + '/element', { using: 'css selector', value: css });
      await rq('POST', S + '/element/' + Object.values(el)[0] + '/click', {});
    },
    /** One key, with the modifiers held: `mods` = {ctrl, shift, alt}. */
    pressKey(key, mods) { return rq('POST', S + '/actions', { actions: [{ type: 'key', id: 'keys', actions: keyActions(key, mods) }] }); },
    /** A press of the left button at a point of the page's viewport. */
    click(x, y) {
      return rq('POST', S + '/actions', { actions: [{ type: 'pointer', id: 'mouse', parameters: { pointerType: 'mouse' },
        actions: [{ type: 'pointerMove', duration: 0, x: Math.round(x), y: Math.round(y) }, { type: 'pointerDown', button: 0 }, { type: 'pointerUp', button: 0 }] }] });
    },
  };
}
