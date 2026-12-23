package com.lushprojects.circuitjs1.client.run;

import com.lushprojects.circuitjs1.client.CirSim;
import com.lushprojects.circuitjs1.client.CircuitDocument;

/**
 * [SP_APC_02_07] The user's "Run for": a {@link SimulationRun} without a wall-clock limit that
 * leaves the document paused, however it ends.
 */
public final class UserRun implements SimulationRun.Client {

    /** Repaints cost simulation speed; ten a second show the progress well enough. */
    private static final int REPAINT_INTERVAL_MS = 100;

    /** Why a user run did not start; the text is a {@code Locale} key. */
    public enum Refusal {
        EMPTY("The circuit is empty."),
        STOPPED("The simulation has stopped with an error. Reset it first.");

        public final String message;

        Refusal(String message) {
            this.message = message;
        }
    }

    private final Runnable onEnd;

    private UserRun(Runnable onEnd) {
        this.onEnd = onEnd;
    }

    /**
     * Starts a user run of the visible document; a run that owns it is cancelled first, as
     * Run/Stop does ([SP_AGA_04_02]).
     *
     * @param span  simulated time to cover (s), greater than 0
     * @param onEnd called once when the run ended
     * @return null when the run started, else why not
     */
    public static Refusal start(CirSim sim, double span, Runnable onEnd) {
        CircuitDocument doc = sim.getActiveDocument();
        doc.cancelAgentRun();
        if (doc.simulator.elmList.isEmpty()) {
            return Refusal.EMPTY;
        }
        if (doc.simulator.getStopMessage() != null || doc.getErrorMessage() != null) {
            return Refusal.STOPPED;
        }
        // the run ends paused
        sim.setSimRunning(false);
        new SimulationRun(sim, doc, new UserRun(onEnd), span, SimulationRun.NO_BUDGET, REPAINT_INTERVAL_MS, false)
                .start();
        return null;
    }

    /** @return the user run that owns {@code doc}, or null (idle, or owned by an agent run) */
    public static SimulationRun of(CircuitDocument doc) {
        if (doc != null && doc.getBusyOwner() instanceof SimulationRun) {
            SimulationRun run = (SimulationRun) doc.getBusyOwner();
            return run.getClient() instanceof UserRun ? run : null;
        }
        return null;
    }

    @Override
    public void onEnd(SimulationRun.End end, Throwable failure) {
        // the reason of a solver stop or an exception is on the canvas and on the tab (CircuitDocument.stop)
        onEnd.run();
    }
}
