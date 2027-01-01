package com.lushprojects.circuitjs1.client;

import jsinterop.annotations.JsMethod;
import com.google.gwt.json.client.JSONArray;
import com.google.gwt.json.client.JSONBoolean;
import com.google.gwt.json.client.JSONNull;
import com.google.gwt.json.client.JSONNumber;
import com.google.gwt.json.client.JSONObject;
import com.google.gwt.json.client.JSONString;
import com.google.gwt.user.client.Timer;
import com.lushprojects.circuitjs1.client.element.CircuitElm;
import com.lushprojects.circuitjs1.client.solver.SolverInfo;
import com.lushprojects.circuitjs1.client.solver.SolverMode;
import com.lushprojects.circuitjs1.client.util.EchoText;
import com.lushprojects.circuitjs1.client.io.ModelSpecCodec;
import com.lushprojects.circuitjs1.client.io.ModelTransfer;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class CircuitDocument {

    // Reference to parent CirSim (needed for export/import operations)
    final BaseCirSim cirSim;

    public final CircuitInfo circuitInfo;
    public final CircuitSimulator simulator;
    public final ScopeManager scopeManager;
    public final UndoManager undoManager;
    public final AdjustableManager adjustableManager;
    public final CircuitEditor circuitEditor;
    public final SubcircuitView subcircuitView;
    public final CircuitLoader circuitLoader;
    public final SimulationLoop simulationLoop;
    public final LogBuffer logBuffer;

    private boolean isRunning = false; // Start stopped, user must explicitly start simulation
    private boolean isActive = false;
    private String errorMessage = null;
    private CircuitElm stopElm = null;

    /**
     * Session-unique number of this document, assigned at creation and never reused
     * (the agent handle is {@code d<number>}, SP_AGA_01_02).
     */
    private final int documentNumber;

    /** Tab title used while the document has no file name (null: "Untitled"). */
    private String displayTitle;

    /**
     * [SP_AGA_04_02] The agent operation that owns this document (a run) while it is in progress,
     * else null. While set the document is <em>busy</em>: contracts that are not served while
     * busy are rejected (SP_AGA_02 class table) and the free-running loop does not step it.
     */
    private BusyOwner busyOwner;

    /**
     * [SP_AGA_04_02] The owner of a busy document: an agent run or the user's "Run for". A user action on the document (edit, undo/redo,
     * run/stop/reset, content replacement) and closing it call {@link #cancel()} before they take
     * effect.
     */
    public interface BusyOwner {
        /**
         * Requests the end of the operation with reason {@code cancelled}. Called between slices
         * (every user event is), the operation ends at once, so the user action that follows sees
         * an idle document; called from inside a slice, it ends at that slice's boundary.
         */
        void cancel();
    }

    /** [SP_ETR_02_05] The look its transistors and MOSFETs share. */
    public final SymbolFlags symbolFlags = new SymbolFlags();

    /** [SP_SHM_01_05] The models this circuit holds as its own. */
    private final CircuitModels models = new CircuitModels();

    /** @return the models this circuit holds as its own; names are looked up here first */
    public CircuitModels getModels() {
        return models;
    }

    /**
     * [SP_SHM_02_08] To be called before the session's model {@code name} is replaced: every other
     * open circuit that uses it keeps the present one as its own.
     */
    public void keepModelInOtherCircuits(String kind, String name) {
        for (CircuitDocument doc : cirSim.documentManager.getDocuments()) {
            if (doc != this) {
                ModelTransfer.keep(doc.models, doc.simulator.elmList, kind, name);
            }
        }
    }

    /**
     * [SP_SHM_02_09] Before the session's model {@code name} goes: every other open circuit that
     * uses it gets a copy as its own.
     *
     * @return those circuits; their elements must look their models up afterwards
     */
    java.util.List<CircuitDocument> copyModelToOtherCircuits(String kind, String name) {
        java.util.List<CircuitDocument> copied = new java.util.ArrayList<>();
        for (CircuitDocument doc : cirSim.documentManager.getDocuments()) {
            if (doc != this && ModelTransfer.keepCopy(doc.models, doc.simulator.elmList, kind, name)) {
                copied.add(doc);
            }
        }
        return copied;
    }

    /**
     * [SP_SHM_02_08] To be called before the visible model {@code name} gets the name
     * {@code newName}: another open circuit that uses it, but knows a model of its own as
     * {@code newName}, keeps a copy under the old name.
     *
     * @return those circuits; their elements must look their models up after the renaming
     */
    java.util.List<CircuitDocument> keepNameInOtherCircuits(String kind, String name, String newName) {
        java.util.List<CircuitDocument> apart = new java.util.ArrayList<>();
        if (models.entry(kind, name) != null) {
            return apart; // this circuit's own model: nobody else sees it
        }
        for (CircuitDocument doc : cirSim.documentManager.getDocuments()) {
            if (doc != this && doc.models.entry(kind, newName) != null
                    && ModelTransfer.keepCopy(doc.models, doc.simulator.elmList, kind, name)) {
                apart.add(doc);
            }
        }
        return apart;
    }

    /**
     * [SP_SHM_02_08] The visible model {@code name} got the name {@code newName}: subcircuits
     * whose inner elements use it say the new name, in every open circuit that sees this model.
     */
    void renameModelInSubcircuits(String kind, String name, String newName) {
        CatalogueModel own = models.entry(kind, name);
        if (own != null) {
            ModelTransfer.renameInner(models.entries(ModelSpecCodec.SUBCIRCUIT).values(), kind, name, newName);
            return;
        }
        ModelTransfer.renameInner(CustomCompositeModel.sharedEntries(), kind, name, newName);
        for (CircuitDocument doc : cirSim.documentManager.getDocuments()) {
            if (doc.models.entry(kind, name) == null) {
                ModelTransfer.renameInner(doc.models.entries(ModelSpecCodec.SUBCIRCUIT).values(), kind, name, newName);
            }
        }
    }

    /** [SP_AGA_03_02] Element ID counters of this document (one content lifetime, SP_AGA_04_03). */
    private final ElementIdRegistry elementIdRegistry = new ElementIdRegistry();

    /**
     * [SP_AGA_04_01] "Agent origin": true while an Agent API mutation of this document runs.
     * Undo pushes requested by editor paths reused inside the mutation are suppressed
     * ({@code UndoManager.pushUndo}); they do not count as user edits.
     */
    private boolean agentOrigin;

    /**
     * [SP_AGA_01_12] Open marks: PostRefs ({@code <ElementId>.<PinName>}) the agent declared
     * intentionally unconnected. In memory only, captured in every undo entry, never written to
     * circuit files; cleared when the content is replaced.
     */
    private final Set<String> openMarks = new LinkedHashSet<>();

    /**
     * Issues of the most recent agent import into this document, as Issue JSON objects
     * ([SP_AGA_01_11] {@code lastImport}); null before the first one.
     */
    private JSONArray lastImportIssues;

    /** @return true while an agent mutation of this document runs (see {@link #setAgentOrigin}) */
    public boolean isAgentOrigin() {
        return agentOrigin;
    }

    /** Marks or unmarks the running Agent API mutation of this document ([SP_AGA_04_01]). */
    public void setAgentOrigin(boolean agentOrigin) {
        this.agentOrigin = agentOrigin;
    }

    /** @return the open marks in insertion order */
    public String[] getOpenMarks() {
        return openMarks.toArray(new String[0]);
    }

    /** Replaces the open-mark set (undo/redo and snapshot restore). */
    public void setOpenMarks(String[] marks) {
        openMarks.clear();
        if (marks != null) {
            for (String m : marks) {
                openMarks.add(m);
            }
        }
    }

    /** @return true when {@code postRef} carries an open mark */
    public boolean hasOpenMark(String postRef) {
        return openMarks.contains(postRef);
    }

    /** Adds ({@code open}) or removes an open mark. */
    public void setOpenMark(String postRef, boolean open) {
        if (open) {
            openMarks.add(postRef);
        } else {
            openMarks.remove(postRef);
        }
    }

    /** Clears the open-mark set (content replacement, SP_AGA_01_12). */
    public void clearOpenMarks() {
        openMarks.clear();
    }

    /** @return the issues of the last agent import as Issue JSON objects, or null */
    public JSONArray getLastImportIssues() {
        return lastImportIssues;
    }

    public void setLastImportIssues(JSONArray issues) {
        lastImportIssues = issues;
    }

    /**
     * @return a copy of the element ID counters, for a snapshot that must leave the document
     *         unchanged when restored ([SP_AGA_03_04]); see {@link #restoreIdCounters}
     */
    public Map<String, Integer> captureIdCounters() {
        return elementIdRegistry.copyCounters();
    }

    /** Puts back counters taken by {@link #captureIdCounters}. */
    public void restoreIdCounters(Map<String, Integer> counters) {
        elementIdRegistry.setCounters(counters);
    }

    /**
     * Generates the next ID for {@code prefix} ([SP_AGA_03_02] "Generated IDs"): counter + 1,
     * skipping IDs present in the document. Used for elements that enter the document without an
     * ID outside an import (editor placement, scope undock) and as the lazy fallback of
     * {@link CircuitElm#getElementId()}.
     */
    public String nextElementId(String prefix) {
        return elementIdRegistry.next(prefix, presentElementIds());
    }

    /** Raises the counter of {@code id}'s prefix to its number (no-op for IDs without a counter). */
    public void raiseIdCounter(String id) {
        elementIdRegistry.raise(id);
    }

    /**
     * The number of the present content lifetime: another one after the circuit was replaced (a
     * load, a clear), the former one again after the undo of that ([SP_UND_02_05]).
     */
    int contentLifetime;
    private int lastContentLifetime;

    /** Starts a new content lifetime ([SP_AGA_04_03]): all ID counters reset. */
    public void resetElementIds() {
        contentLifetime = ++lastContentLifetime;
        elementIdRegistry.reset();
        drawFailures.clear();
    }

    /**
     * True between {@link #beginElementIdRestore} and {@link #endElementIdRestore}: the running
     * import is an undo/redo restore, which keeps the content lifetime (counters are not reset).
     */
    public boolean isRestoringElementIds() {
        return elementIdRegistry.hasPendingRestore();
    }

    /**
     * Announces that the next import restores an undo/redo snapshot whose elements carry
     * {@code ids} in element order ([SP_AGA_03_02] "Undo/redo restore").
     */
    void beginElementIdRestore(String[] ids) {
        idRestoreWarning = null;
        elementIdRegistry.setPendingRestore(ids != null ? ids : new String[0]);
    }

    /** The ids_regenerated message of the last undo/redo restore, or null (see {@link #takeIdRestoreWarning}). */
    private String idRestoreWarning;

    /**
     * @return the {@code ids_regenerated} message of the undo/redo restore that just ran (the
     *         restored element count differed from the snapshot's ID count), or null; cleared
     */
    String takeIdRestoreWarning() {
        String w = idRestoreWarning;
        idRestoreWarning = null;
        return w;
    }

    /** Ends an undo/redo restore (drops the restore IDs if no import consumed them). */
    void endElementIdRestore() {
        elementIdRegistry.takePendingRestore();
    }

    /**
     * Gives every element of the document a valid, unique ID after an import, paste or restore
     * ([SP_AGA_03_02]). Called once per import by {@code ImportLifecycle.finalizeCircuitLoading}.
     * <ol>
     * <li>Undo/redo restore: element i receives the snapshot's ID i; when the counts differ all IDs
     *     are regenerated in order.</li>
     * <li>Every present ID that is valid and not repeated raises its counter — all of them before
     *     any ID is generated. An invalid or repeated ID is dropped.</li>
     * <li>Elements without an ID (text lines, pasted elements, auto-wires, dropped IDs) receive
     *     generated IDs in element order.</li>
     * </ol>
     *
     * @return one {@code ids_regenerated} message per replaced or regenerated ID set (empty when
     *         nothing was replaced); the caller logs them
     */
    public List<String> settleElementIds() {
        List<String> warnings = new ArrayList<>();
        List<CircuitElm> elements = simulator.elmList;
        String[] restore = elementIdRegistry.takePendingRestore();
        if (restore != null) {
            if (restore.length == elements.size()) {
                for (int i = 0; i < restore.length; i++) {
                    elements.get(i).setElementId(restore[i]);
                }
            } else {
                idRestoreWarning = "undo/redo restored " + elements.size() + " elements but the snapshot holds "
                        + restore.length + " IDs; element IDs regenerated in order";
                warnings.add(idRestoreWarning);
                for (CircuitElm elm : elements) {
                    elm.setElementId(null);
                }
            }
        }
        Set<String> present = new HashSet<>();
        List<CircuitElm> replaced = new ArrayList<>();
        List<String> replacedIds = new ArrayList<>();
        for (CircuitElm elm : elements) {
            if (!elm.hasElementId()) {
                continue;
            }
            String id = elm.getElementId();
            if (ElementIdRegistry.isValidId(id) && present.add(id)) {
                elementIdRegistry.raise(id);
            } else {
                replaced.add(elm);
                replacedIds.add(id);
                elm.setElementId(null);
            }
        }
        for (CircuitElm elm : elements) {
            if (!elm.hasElementId()) {
                String id = elementIdRegistry.next(elm.getIdPrefix(), present);
                elm.setElementId(id);
                present.add(id);
            }
        }
        for (int i = 0; i < replaced.size(); i++) {
            String old = replacedIds.get(i);
            warnings.add("element key '" + EchoText.clip(old) + "' is " + (ElementIdRegistry.isValidId(old) ? "repeated" : "not a valid ID")
                    + "; replaced by " + replaced.get(i).getElementId());
        }
        return warnings;
    }

    /** IDs currently assigned to the document's elements (elements without an ID are skipped). */
    private Set<String> presentElementIds() {
        Set<String> ids = new HashSet<>();
        for (CircuitElm elm : simulator.elmList) {
            if (elm.hasElementId()) {
                ids.add(elm.getElementId());
            }
        }
        return ids;
    }

    /**
     * IDs of the elements that the text dump writes, in dump order: the {@code elementIds} of an
     * undo entry ([SP_AGA_01_10]). Element i of the restored snapshot is the i-th of them.
     */
    public String[] getDumpedElementIds() {
        List<String> ids = new ArrayList<>();
        for (CircuitElm elm : simulator.elmList) {
            if (elm.hasDumpLine()) {
                ids.add(elm.getElementId());
            }
        }
        return ids.toArray(new String[0]);
    }

    public interface SimulationStateListener {
        void onSimulationStateChanged(boolean isRunning, String errorMessage);
    }

    public interface SimulationUpdateListener {
        void onSimulationUpdate();
    }

    private final List<SimulationStateListener> stateListeners = new ArrayList<>();
    private final List<SimulationUpdateListener> updateListeners = new ArrayList<>();

    CircuitDocument(BaseCirSim cirSim) {
        this(cirSim, cirSim.allocateDocumentNumber());
    }

    /**
     * Scratch document ([SP_AGA_01_05] "Defaults"): default options, document number 0 (no
     * handle is consumed), never added to {@code DocumentManager}, never bound and never shown.
     * The agent catalogue uses it as the owner of the elements it measures.
     */
    static CircuitDocument createScratch(BaseCirSim cirSim) {
        CircuitDocument doc = new CircuitDocument(cirSim, 0);
        // The blank-circuit simulation defaults (time step set by the constructor)
        doc.circuitEditor.gridSize = 16;
        doc.circuitEditor.gridMask = -16;
        doc.circuitEditor.gridRound = 7;
        return doc;
    }

    private CircuitDocument(BaseCirSim cirSim, int documentNumber) {
        this.cirSim = cirSim;
        this.documentNumber = documentNumber;
        circuitInfo = new CircuitInfo(cirSim, this);
        simulator = new CircuitSimulator(cirSim, this);
        scopeManager = new ScopeManager(cirSim, this);
        undoManager = new UndoManager(cirSim, this);
        adjustableManager = new AdjustableManager(cirSim, this);
        circuitEditor = new CircuitEditor(cirSim, this);
        subcircuitView = new SubcircuitView(cirSim, this);
        circuitLoader = new CircuitLoader(cirSim, this);
        simulationLoop = new SimulationLoop();
        logBuffer = new LogBuffer();
        // The blank-circuit time-step defaults (ImportLifecycle.resetCircuitState). Without them a
        // document created in the background dumped a zero time step, which a reload (undo/redo)
        // turned into the time-step bar's smallest position (1e-12).
        simulator.maxTimeStep = simulator.timeStep = 5e-6;
        simulator.minTimeStep = 50e-12;
        initDefaultUIState();
        updateSimulationLoop();
    }

    public void setActive(boolean active) {
        if (isActive == active) return;
        isActive = active;
        updateSimulationLoop();
    }

    public void addStateListener(SimulationStateListener listener) {
        stateListeners.add(listener);
    }

    public void removeStateListener(SimulationStateListener listener) {
        stateListeners.remove(listener);
    }

    public void addUpdateListener(SimulationUpdateListener listener) {
        updateListeners.add(listener);
    }

    public void removeUpdateListener(SimulationUpdateListener listener) {
        updateListeners.remove(listener);
    }

    public boolean isRunning() {
        return isRunning;
    }

    /** @return the session-unique number of this document (assigned at creation, never reused) */
    public int getDocumentNumber() {
        return documentNumber;
    }

    /** @return the tab title used while the document has no file name, or null */
    public String getDisplayTitle() {
        return displayTitle;
    }

    /**
     * Sets the tab title used while the document has no file name. The caller refreshes the tab
     * through {@code DocumentManager.notifyTitleChanged}.
     */
    public void setDisplayTitle(String title) {
        displayTitle = title;
    }

    // [SP_SLV_01_01] document override of the solver mode: never persisted (not in circuit files,
    // session save, closed-tab dump, undo/redo or checkpoints)
    private SolverMode solverOverride;
    // [SP_SLV_02_09] the effective mode changed: re-stamp (stamp only) at the next frame, run start
    // or stamping reading
    private boolean solverRestampPending;
    // the mode the current system was stamped with; kept for the stamps of an agent run
    private SolverMode stampMode;

    /** [SP_SLV_01_01] The document override, null when none. */
    public SolverMode getSolverOverride() {
        return solverOverride;
    }

    /** [SP_SLV_01_01] The override when set, else the session default. */
    public SolverMode effectiveSolverMode() {
        return solverOverride != null ? solverOverride : cirSim.getSolverModeDefault();
    }

    /**
     * [SP_SLV_02_09] Sets (or with null clears) the document override. A change of the effective
     * mode requests a re-stamp; the call itself does not stamp.
     */
    public void setSolverOverride(SolverMode mode) {
        SolverMode before = effectiveSolverMode();
        solverOverride = mode;
        if (effectiveSolverMode() != before) {
            requestSolverRestamp();
        }
    }

    /** [SP_SLV_02_09] The effective mode changed: the system re-stamps at the next consumption. */
    void requestSolverRestamp() {
        solverRestampPending = true;
    }

    /**
     * [SP_SLV_02_09] The mode a stamp of this document uses. Outside an agent run it is the
     * effective mode, and the stamp satisfies a pending re-stamp; during a run the system keeps
     * the mode it had when the run started.
     */
    SolverMode solverModeForStamp() {
        if (busyOwner == null || stampMode == null) {
            stampMode = effectiveSolverMode();
            if (busyOwner == null) {
                solverRestampPending = false;
            }
        }
        return stampMode;
    }

    /**
     * [SP_SLV_02_09] Consumes a pending re-stamp (not while an agent run owns the document): the
     * effective mode becomes the one for the next stamp, and with {@code stampNow} a stamped
     * system whose mode changed is stamped again at once (stamp only: no validation, no time-step
     * reset, no analysis hook). Nothing to stamp when a full stamp is pending anyway, the
     * document is stopped or has no system.
     */
    public void consumeSolverRestamp(boolean stampNow) {
        if (!solverRestampPending || busyOwner != null) {
            return;
        }
        solverRestampPending = false;
        SolverMode mode = effectiveSolverMode();
        if (mode == stampMode) {
            return;
        }
        stampMode = mode;
        if (!stampNow || simulator.needsStamp || simulator.stopMessage != null || simulator.elmList.isEmpty()
                || !simulator.hasSolverSystem()) {
            return;
        }
        simulator.restampForSolver();
    }

    /** [SP_SLV_01_10] The observable solver state of this document. */
    public SolverInfo solverInfo() {
        SolverInfo info = new SolverInfo();
        info.mode = cirSim.getSolverModeDefault();
        info.override = solverOverride;
        info.effectiveMode = effectiveSolverMode();
        simulator.fillSolverInfo(info);
        return info;
    }

    /** @return true while a run, agent or user, owns this document (see {@link #setAgentBusy}) */
    public boolean isAgentBusy() {
        return busyOwner != null;
    }

    /** @return the run that owns this document, or null when it is idle */
    public BusyOwner getBusyOwner() {
        return busyOwner;
    }

    /**
     * Marks the document as owned by a run ({@code owner}: an agent run or the user's "Run for"),
     * or idle again (null). Set and cleared by the run engine ({@code run/SimulationRun}) only.
     */
    public void setAgentBusy(BusyOwner owner) {
        busyOwner = owner;
    }

    /**
     * [SP_AGA_04_02] Cancel request of a user action or a close: when a run (agent or user) owns this
     * document, it ends as {@code cancelled} before the caller's action proceeds. Does nothing
     * when the document is idle.
     */
    public void cancelAgentRun() {
        BusyOwner owner = busyOwner;
        if (owner != null) {
            owner.cancel();
        }
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public CircuitElm getStopElm() {
        return stopElm;
    }

    public void setSimRunning(boolean running) {
        // If there's an active error message, do not allow starting the
        // simulation, but still allow stopping it so the user can recover.
        if (errorMessage != null && running)
            return; // Cannot start if there is an error
        if (isRunning == running)
            return;

        isRunning = running;
        simulator.simRunning = running;

        updateSimulationLoop();

        notifyStateChanged();
    }

    /** The stop-trigger element that fired last and was not yet taken by an agent run, or null. */
    private CircuitElm firedStopTrigger;

    /**
     * Called by a stop-trigger element whose condition held for its delay: clears the running flag
     * (the free-running behaviour) and remembers the element, so an agent run of this document ends
     * after the current timestep ([SP_AGA_02_10] stop trigger, SP_AGA_DEC_05).
     */
    public void stopTriggerFired(CircuitElm elm) {
        firedStopTrigger = elm;
        setSimRunning(false);
    }

    /**
     * @return the stop-trigger element that fired since the last call, or null; the record is
     *         cleared (an agent run takes it at its start, to drop a free-running trigger, and after
     *         every timestep)
     */
    @JsMethod // kept on the object for the live tests [SP_PLT_02_07]
    public CircuitElm takeFiredStopTrigger() {
        CircuitElm elm = firedStopTrigger;
        firedStopTrigger = null;
        return elm;
    }

    private void updateSimulationLoop() {
        if (isRunning && isActive) {
            simulationLoop.start();
        } else {
            simulationLoop.stop();
        }
    }

    public void stop(String message, CircuitElm elm) {
        errorMessage = message;
        stopElm = elm;
        if (isRunning) {
            setSimRunning(false);
        } else {
            // a run stops a paused document ("Run for"): the tab and the toolbar learn of the error too
            notifyStateChanged();
        }
    }

    /** Elements (by ID) and parts of the frame that threw while they were drawn ([SP_EDI_02_04]). */
    private final Set<String> drawFailures = new HashSet<>();

    /** @return true the first time {@code what} fails since the content of the document was replaced */
    boolean noteDrawFailure(String what) {
        return drawFailures.add(what);
    }

    public void clearError() {
        errorMessage = null;
        stopElm = null;
        notifyStateChanged();
    }

    private void notifyStateChanged() {
        for (SimulationStateListener listener : stateListeners) {
            if (listener != null) {
                listener.onSimulationStateChanged(isRunning, errorMessage);
            }
        }
    }

    public class SimulationLoop {
        private final Timer timer = new Timer() {
            @Override
            public void run() {
                update();
            }
        };

        public void start() {
            timer.scheduleRepeating(16); // ~60 FPS
        }

        public void stop() {
            timer.cancel();
            afterFrame.clear();
        }

        /** One-shot actions run after the next frame ({@link #runAfterNextFrame}). */
        private final List<Runnable> afterFrame = new ArrayList<>();

        /** @return true while the loop timer is scheduled (the document is running and active) */
        public boolean isScheduled() {
            return isRunning && isActive;
        }

        /**
         * Runs {@code action} once, right after this loop's next frame (PL_AGA_DEC_01 condition 4:
         * a background run's next slice waits for one free-run frame of the visible tab). The
         * action is dropped when the loop stops before its next frame; callers keep a fallback.
         */
        public void runAfterNextFrame(Runnable action) {
            afterFrame.add(action);
        }

        private void update() {
            try {
                step();
            } finally {
                if (!afterFrame.isEmpty()) {
                    List<Runnable> actions = new ArrayList<>(afterFrame);
                    afterFrame.clear();
                    for (Runnable a : actions) {
                        a.run();
                    }
                }
            }
        }

        private void step() {
            if (busyOwner != null) {
                // [SP_AGA_04_02] the run (agent or user) owns stepping; it repaints the document per slice.
                // The running flag is unchanged and takes effect again after the run.
                return;
            }
            if (isRunning) {
                try {
                    // Logic copied/adapted from CircuitRenderer.updateCircuit

                    // 1. Analyze if needed
                    if (circuitInfo.analyzeFlag) {
                        simulator.analyzeCircuit();
                        circuitInfo.analyzeFlag = false;
                    }

                    // 2. Stamp if needed
                    if (simulator.needsStamp) {
                        try {
                            boolean stamped = simulator.preStampAndStampCircuit();
                            if (!stamped) {
                                // Stamp did not complete; keep loop running and try again next tick.
                                notifyUpdateListeners();
                                return;
                            }
                        } catch (Exception e) {
                            noteAnalysisFailed();
                            logBuffer.log("Exception in stampCircuit(): " + e.getMessage());
                            CircuitDocument.this.stop("Exception in stampCircuit(): " + e.getMessage(), null);
                        }
                    } else {
                        // [SP_SLV_02_09] a solver-mode change re-stamps before the frame's first timestep
                        try {
                            consumeSolverRestamp(true);
                        } catch (Exception e) {
                            noteAnalysisFailed();
                            logBuffer.log("Exception in stampCircuit(): " + e.getMessage());
                            CircuitDocument.this.stop("Exception in stampCircuit(): " + e.getMessage(), null);
                        }
                    }

                    // 3. Run Circuit
                    simulator.runCircuit(false); // wasAnalyzed?

                } catch (Exception e) {
                    logBuffer.log("Exception in simulation: " + e.getMessage());
                    CircuitDocument.this.stop("Exception in simulation: " + e.getMessage(), null);
                }
            }

            notifyUpdateListeners();
        }
    }

    private void notifyUpdateListeners() {
        for (SimulationUpdateListener listener : updateListeners) {
            listener.onSimulationUpdate();
        }
    }

    public static class LogBuffer {
        /** Per-document log cap; the oldest messages are dropped first. */
        static final int MAX_LOG_BUFFER_ENTRIES = 100;

        private final List<String> logs = new ArrayList<>();

        public void log(String message) {
            logs.add(message);
            if (logs.size() > MAX_LOG_BUFFER_ENTRIES) {
                logs.remove(0);
            }
        }

        public List<String> getLogs() {
            return new ArrayList<>(logs);
        }

        public void clear() {
            logs.clear();
        }
    }

    void initDefaultUIState() {
        dots = true;
        volts = true;
        power = false;
        showValues = true;
        smallGrid = false;
        speedValue = 117;
        currentValue = 50;
        powerValue = 50;
    }

    CircuitInfo getCircuitInfo() {
        return circuitInfo;
    }

    CircuitSimulator getSimulator() {
        return simulator;
    }

    ScopeManager getScopeManager() {
        return scopeManager;
    }

    UndoManager getUndoManager() {
        return undoManager;
    }

    AdjustableManager getAdjustableManager() {
        return adjustableManager;
    }

    CircuitEditor getCircuitEditor() {
        return circuitEditor;
    }

    CircuitLoader getCircuitLoader() {
        return circuitLoader;
    }

    /**
     * Get the CircuitRenderer (owned by CirSim but accessed through document).
     */
    public CircuitRenderer getRenderer() {
        return cirSim.renderer;
    }

    /**
     * Get display settings (rendering options like show dots, voltage colors, etc.).
     */
    public DisplaySettings getDisplaySettings() {
        return cirSim.displaySettings;
    }

    /**
     * Get DialogManager for showing dialogs.
     */
    @JsMethod // kept on the object for the live tests [SP_PLT_02_07]
    public DialogManager getDialogManager() {
        return cirSim.dialogManager;
    }

    /**
     * Get CirSim for export/import operations.
     */
    public CirSim getCirSim() {
        return (CirSim) cirSim;
    }

    // UI State
    // Defaults match a freshly reset circuit (ImportLifecycle.resetCircuitState)
    boolean dots, volts = true, power, showValues = true, smallGrid;
    int speedValue = 117, currentValue = 50, powerValue = 50;
    double voltageRange = 5; // ColorSettings holds one session-wide value; each document keeps its own
    double[] transform = new double[6]; // Store view transform (zoom/pan)
    // Renderer hint (the "h" line). The renderer holds one session-wide hint; each document keeps
    // its own, so a tab switch or a background operation never shows another document's hint.
    int hintType = -1, hintItem1, hintItem2;

    /**
     * Stores the session widgets' current values (options, bars, voltage range, view transform,
     * hint) as this document's UI state. Call it while this document is bound.
     */
    void saveUIState(MenuManager menuManager, CirSim cirSim) {
        dots = menuManager.dotsCheckItem.getState();
        volts = menuManager.voltsCheckItem.getState();
        power = menuManager.powerCheckItem.getState();
        showValues = menuManager.showValuesCheckItem.getState();
        smallGrid = menuManager.smallGridCheckItem.getState();

        speedValue = cirSim.speedBar.getValue();
        currentValue = cirSim.currentBar.getValue();
        powerValue = cirSim.powerBar.getValue();
        voltageRange = ColorSettings.get().getVoltageRange();

        // Save view transform
        System.arraycopy(cirSim.renderer.transform, 0, transform, 0, 6);

        hintType = cirSim.renderer.getHintType();
        hintItem1 = cirSim.renderer.getHintItem1();
        hintItem2 = cirSim.renderer.getHintItem2();
    }

    /**
     * Diagnostic for the live harness (not an API contract): this document's own UI state as
     * [SP_AGA_03_08] R2 compares it — options, bars, voltage range, view transform, hint, file name
     * and path. For the bound document they are the session widgets' values (its saved state is
     * refreshed from them first), for any other document its saved UI state.
     */
    public JSONObject getUIStateJson() {
        CirSim sim = getCirSim();
        if (sim.getActiveDocument() == this) {
            saveUIState(sim.menuManager, sim);
        }
        JSONObject o = new JSONObject();
        o.put("dots", JSONBoolean.getInstance(dots));
        o.put("volts", JSONBoolean.getInstance(volts));
        o.put("power", JSONBoolean.getInstance(power));
        o.put("showValues", JSONBoolean.getInstance(showValues));
        o.put("smallGrid", JSONBoolean.getInstance(smallGrid));
        o.put("speed", new JSONNumber(speedValue));
        o.put("current", new JSONNumber(currentValue));
        o.put("powerBar", new JSONNumber(powerValue));
        o.put("voltageRange", new JSONNumber(voltageRange));
        JSONArray t = new JSONArray();
        for (int i = 0; i < 6; i++) {
            t.set(i, new JSONNumber(transform[i]));
        }
        o.put("transform", t);
        o.put("hint", new JSONString(hintType + " " + hintItem1 + " " + hintItem2));
        o.put("fileName", circuitInfo.fileName == null ? JSONNull.getInstance() : new JSONString(circuitInfo.fileName));
        o.put("filePath", circuitInfo.filePath == null ? JSONNull.getInstance() : new JSONString(circuitInfo.filePath));
        return o;
    }

    /**
     * Puts this document's saved simulation/display options back into the session widgets
     * that the exporters read (menu checkboxes, speed/current/power bars, voltage range).
     * Used on tab activation and when dumping an inactive document.
     */
    void applyOptionWidgets(MenuManager menuManager, CirSim cirSim) {
        applyDisplayWidgets(menuManager, cirSim);
        menuManager.smallGridCheckItem.setState(smallGrid);
        ColorSettings.get().setVoltageRange(voltageRange);
    }

    /**
     * The part of {@link #applyOptionWidgets} an undo leaves alone ([SP_UND_02_08]): the display items
     * of the Options menu and the bars. Not the small grid, which places the pins of some elements,
     * nor the voltage range, which is changed in a dialog, a step.
     */
    void applyDisplayWidgets(MenuManager menuManager, CirSim cirSim) {
        menuManager.dotsCheckItem.setState(dots);
        menuManager.voltsCheckItem.setState(volts);
        menuManager.powerCheckItem.setState(power);
        menuManager.showValuesCheckItem.setState(showValues);

        cirSim.speedBar.setValue(speedValue);
        cirSim.currentBar.setValue(currentValue);
        cirSim.powerBar.setValue(powerValue);
    }

    void restoreUIState(MenuManager menuManager, CirSim cirSim) {
        applyOptionWidgets(menuManager, cirSim);

        // Show this document's time step on the bar without running the bar's command, which
        // would re-quantise the step to the bar's table ([SP_AGA_06_01] item 18, audit BL-D01)
        cirSim.controlsDialog.syncTimeStepBar();

        // The circuit area depends on this document's scope count. Recompute it on every activation:
        // centring does so only for a document without a saved transform, and setupScopes only
        // when this document's own scope count changed, so a scope-less tab left it full height.
        cirSim.renderer.setCircuitArea();
        applyViewState(cirSim, true);

        // The editor grid follows this document's option in both directions (16 -> 8 and 8 -> 16);
        // calling it only for the small grid left an 8 px grid after the option was cleared.
        circuitEditor.setGrid();
        cirSim.setPowerBarEnable();

        // Restore sliders
        adjustableManager.updateSliders();
    }

    /**
     * Puts this document's saved view transform and hint into the session renderer.
     *
     * @param centreIfUnset when no transform was saved yet, centre the circuit (tab activation and
     *                      a first background bind); false copies the saved transform as is
     */
    void applyViewState(CirSim cirSim, boolean centreIfUnset) {
        if (transform[0] != 0 || !centreIfUnset) {
            System.arraycopy(transform, 0, cirSim.renderer.transform, 0, 6);
        } else {
            // Reset to default if no saved transform
            cirSim.renderer.centreCircuit();
        }
        cirSim.renderer.setHintType(hintType);
        cirSim.renderer.setHintItem1(hintItem1);
        cirSim.renderer.setHintItem2(hintItem2);
    }

    /**
     * Analyses this document's circuit now, also while it free-runs ([SP_AGA_02_04]: an agent
     * mutation returns the state of the analysed circuit). Call it while the document is bound.
     */
    public void analyzeNow() {
        simulator.analyzeCircuit();
        circuitInfo.analyzeFlag = false;
    }

    /**
     * [SP_AGA_02_06] Makes this document's analysis current, also while it is stopped: runs a
     * pending analysis and the pending node allocation and stamp, exactly as the next
     * free-running frame would ({@link SimulationLoop}), so node indices, the isolated groups and
     * the solver event list describe the present circuit. Does nothing when both are current, or
     * when the stamp is pending only because a stop interrupted it (its node data is current).
     * Call it while the document is bound ({@code DocumentScope}): console lines and the analysis
     * hook go to the bound document.
     *
     * @return false when the current analysis threw (the document is then stopped with the
     *         exception message, as the free-running loop does); the failure is remembered until
     *         the next analysis starts, so the node data is never taken as current meanwhile
     */
    public boolean ensureAnalysed() {
        if (circuitInfo.analyzeFlag) {
            analyzeNow();
        }
        if (isAnalysisFailed()) {
            return false;
        }
        try {
            if (!simulator.needsStamp || simulator.stopMessage != null || simulator.elmList.isEmpty()) {
                // [SP_SLV_02_09] a stamping reading re-stamps after a solver-mode change
                consumeSolverRestamp(true);
                return true;
            }
            simulator.preStampAndStampCircuit();
            return true;
        } catch (Exception e) {
            // same handling as SimulationLoop.update
            failedAnalysis = simulator.getAnalysisCount();
            logBuffer.log("Exception in stampCircuit(): " + e.getMessage());
            stop("Exception in stampCircuit(): " + e.getMessage(), null);
            return false;
        }
    }

    /**
     * [SP_AGA_02_06] Makes this document's node analysis current, also while it is stopped: as
     * {@link #ensureAnalysed()}, but without the stamp — runs a pending analysis and the pending
     * node allocation and element validation (so node indices, the isolated groups and the
     * analysis events describe the present circuit) and leaves the matrix stamp to the next
     * {@link #ensureAnalysed()} or free-running frame, which then does not allocate again. For
     * the connectivity, the element records and agent mutations: the stamp builds a dense
     * matrix and factors it, which grows with the cube of the node count (PL_AGA backlog
     * "importCircuit scales"). Readings, diagnostics and runs use {@link #ensureAnalysed()} (a run
     * with reset resolves its probes on the node analysis and stamps once, after the reset).
     *
     * @return false when the current analysis threw (as {@link #ensureAnalysed()})
     */
    public boolean ensureNodesAnalysed() {
        if (circuitInfo.analyzeFlag) {
            analyzeNow();
        }
        if (isAnalysisFailed()) {
            return false;
        }
        if (!simulator.needsStamp || simulator.stopMessage != null || simulator.elmList.isEmpty()) {
            return true;
        }
        try {
            simulator.analyseNodes();
            return true;
        } catch (Exception e) {
            // same handling as ensureAnalysed (the allocation is the first part of its stamp)
            failedAnalysis = simulator.getAnalysisCount();
            logBuffer.log("Exception in stampCircuit(): " + e.getMessage());
            stop("Exception in stampCircuit(): " + e.getMessage(), null);
            return false;
        }
    }

    /**
     * Runs the stamp that {@link #ensureNodesAnalysed()} left for later, if it is still pending
     * (as {@link #ensureAnalysed()}); does nothing otherwise — a document no agent call analysed
     * keeps its state. For the contracts that show the stamp's results without stepping (the
     * stop state and stamped values of a render, the stop check of {@code simControl run}), so
     * they report what they reported when the node analysis stamped at once.
     *
     * @return as {@link #ensureAnalysed()}; true when nothing was pending
     */
    public boolean stampIfDeferred() {
        if (circuitInfo.analyzeFlag || !simulator.isStampDeferred()) {
            return !isAnalysisFailed();
        }
        return ensureAnalysed();
    }

    /** {@code CircuitSimulator.getAnalysisCount()} of the analysis whose stamp threw, or -1. */
    private int failedAnalysis = -1;

    /**
     * Remembers that the stamp of the current analysis threw outside {@link #ensureAnalysed()}
     * (a free-running frame, a scripted step): since mutations leave the stamp to those, the
     * failure must reach {@link #isAnalysisFailed()} from there too.
     */
    void noteAnalysisFailed() {
        failedAnalysis = simulator.getAnalysisCount();
    }

    /** @return true when {@link #ensureAnalysed()} or {@link #ensureNodesAnalysed()} failed for the current analysis */
    public boolean isAnalysisFailed() {
        return failedAnalysis == simulator.getAnalysisCount();
    }

    public void dispose() {
        simulationLoop.stop();
        // [SP_AGA_04_01] the open agent transaction is discarded with the document
        undoManager.discardTransaction();
    }
}
