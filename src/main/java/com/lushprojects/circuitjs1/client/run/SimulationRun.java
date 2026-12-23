package com.lushprojects.circuitjs1.client.run;

import com.google.gwt.core.client.Duration;
import com.google.gwt.core.client.GWT;
import com.lushprojects.circuitjs1.client.CirSim;
import com.lushprojects.circuitjs1.client.CircuitDocument;
import com.lushprojects.circuitjs1.client.CircuitSimulator;
import com.lushprojects.circuitjs1.client.DocumentScope;
import com.lushprojects.circuitjs1.client.element.CircuitElm;

/**
 * [SP_APC_02_08] Run engine: advances the simulated time of one document by a span, in slices that
 * yield to the UI. Shared by the user's "Run for" ({@link UserRun}) and the agent {@code run}
 * ({@code agent/RunController}); a {@link Client} adds what differs between them.
 * <ol>
 * <li><b>Busy.</b> The document is marked busy ({@link CircuitDocument#setAgentBusy}) from
 *     {@link #start()} to the end: the free-running loop skips it, contracts not served while busy
 *     are rejected, and a user action or a close calls {@link #cancel()}.</li>
 * <li><b>Slices.</b> Each slice binds the document through {@code DocumentScope} and takes
 *     timesteps ({@link CircuitSimulator#runSteps}) until {@link Slices#SLICE_MS} minus
 *     {@link Slices#SLICE_MARGIN_MS} after the slice started, just before the scope is entered (the
 *     margin covers the bind and unbind, timer granularity and engine pauses), or an end condition
 *     holds. Between slices the run yields through the session-wide slice queue
 *     ({@link Slices#afterVisibleFrame}): at most one slice of any operation per frame of a
 *     free-running visible tab (PL_AGA_DEC_01 condition 4). The document is repainted between
 *     slices when it is the visible tab.</li>
 * <li><b>End conditions</b>, checked after every step in the spec's order: solver stop, a fired
 *     stop-trigger element, {@code tEnd} reached, the client's own condition, budget used up; a
 *     cancel request ends the run at the slice boundary.</li>
 * <li><b>Exceptions.</b> An exception inside a slice ends the run with {@link End#SOLVER_STOP},
 *     stops the document as the free-running loop does, and is passed to the global
 *     uncaught-exception handler ([SP_AGA_03_10], RULE_ERR_004).</li>
 * <li><b>Completion.</b> Busy is cleared, the free-run pacing restarts ({@code lastIterTime = 0},
 *     so a running document does not catch up the run's wall time) and {@link Client#onEnd} is
 *     called exactly once, whatever ended the run.</li>
 * </ol>
 */
public final class SimulationRun implements CircuitDocument.BusyOwner, CircuitSimulator.StepObserver {

    /** No wall-clock limit ({@code budgetMs}). */
    public static final int NO_BUDGET = 0;

    /** Why a run ended ([SP_APC_01_04]). */
    public enum End {
        SPAN_REACHED, SOLVER_STOP, STOP_TRIGGER, BUDGET_EXHAUSTED, CANCELLED,
        /** The client's own condition ({@link Client#onStep}). */
        CLIENT
    }

    /** What the starter of a run adds to it ([SP_APC_02_08] client callbacks). */
    public interface Client {
        /** First slice, with the document bound, before the circuit is analysed. */
        default void onFirstSlice() {
        }

        /** The circuit is analysed; the first timestep follows. */
        default void onStarted(double tStart) {
        }

        /**
         * A timestep advanced simulated time to {@code t}.
         *
         * @param forced true for a step forced through without convergence (the node voltages are
         *               the last stable solution); the return value is then ignored
         * @return true to end the run with {@link End#CLIENT}
         */
        default boolean onStep(double t, boolean forced) {
            return false;
        }

        /** A slice ended and the document is no longer bound. */
        default void onSliceEnd() {
        }

        /**
         * The run ended; the document is no longer busy. Called inside the user action when that
         * action cancelled the run.
         *
         * @param failure the exception that ended the run, or null
         */
        void onEnd(End end, Throwable failure);
    }

    /** Armed by the harness diagnostic {@code debugFailNextRunSlice()}; consumed once. */
    private static boolean failNextSlice;

    /** Arms a forced exception inside the next run slice (harness diagnostic, not a contract). */
    public static void armForcedFailure() {
        failNextSlice = true;
    }

    // ---------------------------------------------------------------- configuration

    private final CirSim sim;
    private final CircuitDocument doc;
    private final Client client;
    private final double span;
    private final int budgetMs;
    private final int repaintIntervalMs;
    private final boolean wireCurrentsEachStep;

    // ---------------------------------------------------------------- state

    private final double runStart;
    private double sliceDeadline;
    private double lastRepaint;
    private boolean started;
    private double tStart;
    private double tEnd;
    private int steps;
    private End end;
    private boolean inSlice;
    private boolean cancelRequested;
    private boolean finished;
    private CircuitElm stopTrigger;

    /**
     * @param span                 simulated time to cover (s), greater than 0
     * @param budgetMs             wall-clock limit from now, or {@link #NO_BUDGET}
     * @param repaintIntervalMs    shortest wall time between two repaints of the visible document;
     *                             0 repaints after every slice
     * @param wireCurrentsEachStep compute wire currents after every step
     *                             ({@link CircuitSimulator#runSteps})
     */
    public SimulationRun(CirSim sim, CircuitDocument doc, Client client, double span, int budgetMs,
            int repaintIntervalMs, boolean wireCurrentsEachStep) {
        this.sim = sim;
        this.doc = doc;
        this.client = client;
        this.span = span;
        this.budgetMs = budgetMs;
        this.repaintIntervalMs = repaintIntervalMs;
        this.wireCurrentsEachStep = wireCurrentsEachStep;
        this.runStart = Duration.currentTimeMillis();
    }

    /** Marks the document busy and queues the first slice. The document must be idle. */
    public void start() {
        doc.setAgentBusy(this);
        Slices.afterVisibleFrame(sim, doc, this::slice);
    }

    // ---------------------------------------------------------------- readings

    public Client getClient() {
        return client;
    }

    /** @return true once the first slice analysed the circuit ({@link #getStartTime} is valid) */
    public boolean hasStarted() {
        return started;
    }

    /** @return the simulated time the run started from (s) */
    public double getStartTime() {
        return tStart;
    }

    /** @return the timesteps taken, forced ones included */
    public int getSteps() {
        return steps;
    }

    /** @return the wall time since the run was created (ms) */
    public double getWallMs() {
        return Duration.currentTimeMillis() - runStart;
    }

    /** @return the simulated time to cover (s) */
    public double getSpan() {
        return span;
    }

    /** @return the simulated time covered so far (s), from 0 to {@link #getSpan} */
    public double getElapsed() {
        return started ? Math.max(0, Math.min(span, doc.simulator.t - tStart)) : 0;
    }

    /** @return the stop-trigger element that ended the run ({@link End#STOP_TRIGGER}), or null */
    public CircuitElm getStopTrigger() {
        return stopTrigger;
    }

    // ---------------------------------------------------------------- slices

    private void slice() {
        if (finished) {
            return;
        }
        if (!sim.documentManager.getDocuments().contains(doc)) {
            // closed without a cancel request reaching the run: never step a closed document
            end = End.CANCELLED;
            finish(null);
            return;
        }
        // the slice budget starts before the scope entry, so the bind cost counts ([SP_AGA_03_08] R1)
        Slices.begin("run", doc);
        sliceDeadline = Slices.deadline();
        Throwable failure = null;
        inSlice = true;
        try {
            DocumentScope.run(sim, doc, this::sliceBody);
        } catch (Throwable t) {
            failure = t;
        } finally {
            inSlice = false;
            Slices.end("run", doc);
        }
        try {
            client.onSliceEnd();
        } catch (Throwable t) {
            if (failure == null) {
                failure = t;
            }
        }
        if (failure != null) {
            end = End.SOLVER_STOP;
            try {
                // the document stops as the free-running loop stops it for an exception
                doc.stop("Exception in simulation: " + failure.getMessage(), null);
                // shown and logged as before (RULE_ERR_004)
                GWT.reportUncaughtException(failure);
            } finally {
                finish(failure);
            }
            return;
        }
        if (end == null && cancelRequested) {
            end = End.CANCELLED;
        }
        if (end != null) {
            finish(null);
            return;
        }
        if (doc == sim.getActiveDocument()) {
            double now = Duration.currentTimeMillis();
            if (now - lastRepaint >= repaintIntervalMs) {
                lastRepaint = now;
                sim.repaint();
            }
        }
        // PL_AGA_DEC_01 condition 4: the next slice runs after one frame of another free-running visible tab
        Slices.afterVisibleFrame(sim, doc, this::slice);
    }

    private void sliceBody() {
        CircuitSimulator s = doc.simulator;
        if (!started) {
            client.onFirstSlice();
            doc.ensureAnalysed();
            // a trigger that fired before the run (free-running) does not end it
            doc.takeFiredStopTrigger();
            tStart = s.t;
            tEnd = tStart + span;
            started = true;
            client.onStarted(tStart);
        }
        if (failNextSlice) {
            failNextSlice = false;
            throw new IllegalStateException("debugFailNextRunSlice: forced failure inside a run slice");
        }
        int idle = 0;
        while (end == null && !cancelRequested) {
            if (!doc.ensureAnalysed() || stopped()) {
                end = End.SOLVER_STOP;
                return;
            }
            double t0 = s.t;
            s.runSteps(this, wireCurrentsEachStep);
            if (end != null) {
                return;
            }
            if (stopped()) {
                end = End.SOLVER_STOP;
                return;
            }
            if (s.t >= tEnd) {
                // reached through a step forced past the end without convergence
                end = End.SPAN_REACHED;
                return;
            }
            if (budgetUsed()) {
                end = End.BUDGET_EXHAUSTED;
                return;
            }
            if (Duration.currentTimeMillis() >= sliceDeadline) {
                return;
            }
            // a call that took no step (a re-stamp ended it): retry, but never spin a slice away
            idle = s.t == t0 ? idle + 1 : 0;
            if (idle >= 3) {
                return;
            }
        }
    }

    /** [SP_APC_02_08] After every completed timestep: the client's work, then the end conditions. */
    @Override
    public boolean afterStep() {
        steps++;
        double t = doc.simulator.t;
        boolean clientEnd = client.onStep(t, false);
        if (cancelRequested) {
            // a cancel raised inside the slice (e.g. by a hook): no further step of this document
            return false;
        }
        if (stopped()) {
            end = End.SOLVER_STOP;
            return false;
        }
        // [SP_AGA_02_10] Stop trigger (SP_AGA_DEC_05): the element cleared the running flag
        CircuitElm trigger = doc.takeFiredStopTrigger();
        if (trigger != null) {
            stopTrigger = trigger;
            end = End.STOP_TRIGGER;
            return false;
        }
        if (t >= tEnd) {
            end = End.SPAN_REACHED;
            return false;
        }
        if (clientEnd) {
            end = End.CLIENT;
            return false;
        }
        if (budgetUsed()) {
            end = End.BUDGET_EXHAUSTED;
            return false;
        }
        return Duration.currentTimeMillis() < sliceDeadline;
    }

    /**
     * [SP_AGA_02_10] A step forced through without convergence advanced simulated time: it counts
     * as a step. The stepping loop then ends its call; the slice checks the end conditions.
     */
    @Override
    public void afterForcedStep() {
        steps++;
        client.onStep(doc.simulator.t, true);
    }

    private boolean budgetUsed() {
        return budgetMs != NO_BUDGET && Duration.currentTimeMillis() - runStart >= budgetMs;
    }

    /** @return true in a stop state (solver stop or a stepping exception); cheap, checked every step */
    private boolean stopped() {
        return doc.simulator.getStopMessage() != null || doc.getErrorMessage() != null;
    }

    // ---------------------------------------------------------------- cancel and completion

    /**
     * [SP_AGA_04_02] Cancel request: between slices the run ends now with {@link End#CANCELLED}
     * (the caller's user action or close then finds the document idle); inside a slice it ends
     * at that slice's boundary.
     */
    @Override
    public void cancel() {
        if (finished) {
            return;
        }
        cancelRequested = true;
        if (!inSlice) {
            end = End.CANCELLED;
            finish(null);
        }
    }

    /** Clears busy, repaints and calls the client's {@code onEnd}, exactly once. */
    private void finish(Throwable failure) {
        if (finished) {
            return;
        }
        // a pending slice continuation finds the run finished and does nothing
        finished = true;
        doc.setAgentBusy(null);
        // the free-run pacing restarts instead of catching up the run's wall time
        doc.simulator.lastIterTime = 0;
        try {
            if (doc == sim.getActiveDocument()) {
                sim.repaint();
            }
        } finally {
            client.onEnd(end, failure);
        }
    }
}
