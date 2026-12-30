// [SP_DSH_02_08] The start script of an application window. The engine runs it before any
// script of the page. The core puts the data of the step in place of the slot at the end:
//   {mark, probe}                                  every application window: the first line only
//   {mark, probe, room, listMax, entryMax, items}  the window that moves the old profile;
//                                                  items = [[key, value], ...], shortest value first
// tests/shell/start-step.test.mjs runs this file against a stand-in of the page's storage.
(function (step) {
  'use strict';
  if (!step) return;
  var store;
  try {
    store = window.localStorage;
    store.removeItem(step.probe); // left by a run that ended inside the step
  } catch (e) {
    return;
  }
  if (!step.items) return;

  // the bound of SP_DSH_01_08: a longer list is cut and its last entry tells how many were left out.
  // An entry is cut between characters, never inside one: half a character is no text the core reads.
  function bounded(list) {
    var out = [];
    for (var i = 0; i < list.length; i++) out.push(Array.from(String(list[i])).slice(0, step.entryMax).join(''));
    if (out.length <= step.listMax) return out;
    var kept = out.slice(0, step.listMax - 1);
    kept.push('… and ' + (out.length - kept.length) + ' more');
    return kept;
  }

  var written, leftOut, mark;
  try {
    mark = store.getItem(step.mark);
  } catch (e) {
    return;
  }
  if (mark !== null) {
    // a run ended between the mark and the report: nothing is written, the mark is reported
    var held = null;
    try {
      held = JSON.parse(mark);
    } catch (e) {
      held = null;
    }
    written = held && typeof held.written === 'number' && held.written >= 0 && held.written <= 9007199254740991 ? Math.floor(held.written) : 0;
    leftOut = [];
    if (held && Array.isArray(held.leftOut)) {
      for (var h = 0; h < held.leftOut.length; h++) {
        if (typeof held.leftOut[h] === 'string') leftOut.push(held.leftOut[h]);
      }
    }
    leftOut = bounded(leftOut);
  } else {
    // This window already made the move or found it made, and the mark is gone since: the page's data was
    // cleared, and what the user stores now is not written over. The note lives as long as
    // the window, apart from the storage the mark is in.
    try {
      if (window.sessionStorage.getItem(step.mark) !== null) return;
    } catch (e) {
      // no note can be read: the mark alone decides
    }
    var stored = [];
    leftOut = [];
    for (var i = 0; i < step.items.length; i++) {
      var key = step.items[i][0];
      try {
        store.setItem(key, step.items[i][1]); // until the mark exists the old value wins
        stored.push(key);
      } catch (e) {
        leftOut.push(key); // the storage has no room for it
      }
    }
    var room = new Array(step.room + 1).join('x');
    var roomIsFree = function () {
      try {
        store.setItem(step.probe, room);
        return true;
      } catch (e) {
        return false;
      }
    };
    // the page starts with room for its own writes, and the mark has its place
    while (!roomIsFree() && stored.length > 0) {
      var last = stored.pop();
      try {
        store.removeItem(last);
      } catch (e) {
        // an item that cannot be removed stays; it is reported as left out all the same
      }
      leftOut.push(last);
    }
    try {
      store.removeItem(step.probe);
    } catch (e) {
      // the first line of the next window removes it
    }
    written = stored.length;
    leftOut = bounded(leftOut);
    try {
      store.setItem(step.mark, JSON.stringify({ at: new Date().toISOString(), written: written, leftOut: leftOut }));
    } catch (e) {
      return; // no mark, no report: the next start tries again
    }
  }
  // the note of this window: it moved, or found the move made
  try {
    window.sessionStorage.setItem(step.mark, '1');
  } catch (e) {
    // without the note a reload relies on the mark alone
  }
  var internals = window.__TAURI_INTERNALS__;
  if (internals && typeof internals.invoke === 'function') {
    // accepted once per run; a refusal changes nothing here
    try {
      internals.invoke('shell', { op: 'profile.moveDone', args: { written: written, leftOut: leftOut } }).then(
        function () {},
        function () {}
      );
    } catch (e) {
      // the next start reports from the mark
    }
  }
})(/*STEP*/null);
