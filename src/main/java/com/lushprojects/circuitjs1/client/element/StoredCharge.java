package com.lushprojects.circuitjs1.client.element;

/**
 * [SP_ETR_02_06] Charge that a junction stores and the current that changes it. The charge is a
 * function of the junction voltage (and, through the base charge of a transistor, of a second
 * voltage); in every iteration it is linearized as a conductance beside a current source.
 */
final class StoredCharge {
    /** The share of the new current in a step of a junction: a little over the half, so that a ringing fades. */
    static final double JUNCTION = 0.55;
    /** Backward Euler: a jump of the voltage, usual at a gate, gives a current in its own step alone. */
    static final double GATE = 1;
    /** The depletion capacitance goes on as a straight line above this part of the potential (FC of SPICE). */
    private static final double LINEAR_FROM = 0.5;

    private final double newPart;
    /** Charge and current at the end of the last finished step. */
    private double charge, current;
    /** False until a charge is known; the first step after that knows no current yet. */
    private boolean started, hasCurrent;
    /** Factors of the running step. */
    private double perCharge, oldCurrent;
    double conductance, crossConductance, source;

    StoredCharge(double newPart) {
        this.newPart = newPart;
    }

    /** The next step starts from a charge that {@link #start} gives. */
    void forget() {
        started = false;
        current = conductance = crossConductance = source = 0;
    }

    boolean isStarted() {
        return started;
    }

    void start(double charge) {
        this.charge = charge;
        current = 0;
        started = true;
        hasCurrent = false;
    }

    /**
     * Linearizes the current at the voltages of an iteration.
     *
     * @param q      charge at these voltages
     * @param c      its slope over the junction voltage {@code v}
     * @param cCross its slope over the second voltage {@code vCross}
     */
    void linearize(double q, double c, double cCross, double v, double vCross, double timeStep) {
        double part = hasCurrent ? newPart : 1;
        perCharge = 1 / (part * timeStep);
        oldCurrent = (1 - part) / part * current;
        conductance = perCharge * c;
        crossConductance = perCharge * cCross;
        source = perCharge * (q - charge) - oldCurrent - conductance * v - crossConductance * vCross;
    }

    /** Takes the solution of the step. @return the current into the junction */
    double finishStep(double v, double vCross) {
        double now = conductance * v + crossConductance * vCross + source;
        charge += (now + oldCurrent) / perCharge;
        current = now;
        hasCurrent = true;
        return now;
    }

    /** Depletion capacitance of a junction: {@code c0 / (1 - v/potential)^grading}. */
    static double depletionCapacitance(double v, double c0, double potential, double grading) {
        if (c0 <= 0)
            return 0;
        if (v < LINEAR_FROM * potential)
            return c0 / Math.pow(1 - v / potential, grading);
        return c0 / Math.pow(1 - LINEAR_FROM, 1 + grading)
                * (1 - LINEAR_FROM * (1 + grading) + grading * v / potential);
    }

    /** Charge of that capacitance: its integral from 0 to {@code v}. */
    static double depletionCharge(double v, double c0, double potential, double grading) {
        if (c0 <= 0)
            return 0;
        double edge = LINEAR_FROM * potential;
        double below = Math.min(v, edge);
        double q = c0 * potential * (1 - Math.pow(1 - below / potential, 1 - grading)) / (1 - grading);
        if (v > edge)
            q += c0 / Math.pow(1 - LINEAR_FROM, 1 + grading) * ((1 - LINEAR_FROM * (1 + grading)) * (v - edge)
                    + grading / (2 * potential) * (v * v - edge * edge));
        return q;
    }
}
