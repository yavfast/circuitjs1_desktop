package com.lushprojects.circuitjs1.client.agent;

import com.lushprojects.circuitjs1.client.CirSim;
import com.lushprojects.circuitjs1.client.CircuitDocument;
import com.lushprojects.circuitjs1.client.SymbolFlags;
import com.lushprojects.circuitjs1.client.UndoManager;

import java.util.Map;

/**
 * [SP_AGA_03_04] The pre-call state of an agent mutation: what {@code ok = false} must leave
 * unchanged.
 * <ul>
 * <li>{@link #entry}: an undo entry of the document — circuit text (with options, scopes,
 *     adjustables and hint), element IDs, open marks, view transform and element endpoints (a
 *     text reload rewrites some endpoints, which the undo load puts back). Restoring it is an
 *     undo load. It is also the entry the agent transaction pushes as its pre-mutation state
 *     ({@link AgentTransaction}), so a snapshot never needs a second capture.</li>
 * <li>The ID counters (an import resets them; a restore must not leave them lower than before),
 *     the modified flag and the look of transistors and MOSFETs (a text load of one rewrites
 *     it, [SP_ETR_02_05]).</li>
 * </ul>
 * The session model catalogue entries a text import changes are restored by the import's
 * {@code ImportReport} before the snapshot ({@link Mutation}).
 * <p>
 * Capture and restore run while the document is bound ({@code DocumentScope}), so the options
 * line and the view transform are the document's own.
 */
final class DocumentSnapshot {

    /** The undo entry of the pre-call state. */
    final UndoManager.UndoItem entry;
    private final Map<String, Integer> idCounters;
    private final boolean modified;
    private final SymbolFlags symbolFlags;

    private DocumentSnapshot(CircuitDocument doc) {
        entry = doc.undoManager.captureState();
        idCounters = doc.captureIdCounters();
        modified = doc.circuitInfo.isModified();
        symbolFlags = doc.symbolFlags.copy();
    }

    /** Captures the state of {@code doc}, which must be bound. */
    static DocumentSnapshot capture(CircuitDocument doc) {
        return new DocumentSnapshot(doc);
    }

    /** Puts {@code doc} (bound) back into the captured state; the undo/redo stacks are untouched. */
    void restore(CirSim sim, CircuitDocument doc) {
        doc.symbolFlags.set(symbolFlags);
        doc.undoManager.restoreState(entry);
        doc.symbolFlags.set(symbolFlags);
        doc.restoreIdCounters(idCounters);
        sim.setUnsavedChanges(modified);
    }
}
