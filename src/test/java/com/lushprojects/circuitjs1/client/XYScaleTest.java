package com.lushprojects.circuitjs1.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.function.DoubleUnaryOperator;

import org.junit.jupiter.api.Test;

/** SP_SCP_02_07: the automatic scale of an X/Y scope. */
class XYScaleTest {
    private static final int STEPS = 100; // per window of 1 s

    /** Runs the signals for the windows from..to and counts the changes. */
    private static int run(XYScale s, int from, int to, DoubleUnaryOperator x, DoubleUnaryOperator y) {
        int changes = 0;
        for (int i = from * STEPS; i < to * STEPS; i++) {
            double t = (double) i / STEPS;
            changes += s.add(t, 1, x.applyAsDouble(t), y.applyAsDouble(t)) ? 1 : 0;
        }
        return changes;
    }

    @Test
    void growsAtOnce() {
        XYScale s = new XYScale();
        assertTrue(s.add(0, 1, -17, .1));
        assertEquals(20, s.getX());
        assertEquals(.1, s.getY());
    }

    @Test
    void shrinksAfterATransient() {
        XYScale s = new XYScale();
        run(s, 0, 1, t -> 1000, t -> 50 * Math.sin(20 * t));
        int changes = run(s, 1, 6, t -> 3 * Math.cos(20 * t), t -> 50 * Math.sin(20 * t));
        assertEquals(1, changes);
        assertEquals(5, s.getX());
        assertTrue(s.getY() > 50 && s.getY() < 112);
    }

    @Test
    void keepsAScaleThatFits() {
        XYScale s = new XYScale();
        s.set(5, 5);
        assertEquals(0, run(s, 0, 50, t -> 2.5 * Math.sin(20 * t), t -> 5 * Math.sin(20 * t)));
    }

    @Test
    void aSlowFigureSoonKeepsItsScale() {
        XYScale s = new XYScale();
        DoubleUnaryOperator slow = t -> t % 40 < 1 ? 4 : .1;
        run(s, 0, 400, slow, slow);
        assertEquals(0, run(s, 400, 1000, slow, slow));
        assertEquals(5, s.getX());
    }

    @Test
    void aDecayEndsAtAFloor() {
        XYScale s = new XYScale();
        run(s, 0, 200, t -> 4 * Math.exp(-t), t -> 0);
        assertTrue(s.getX() > 4e-6 && s.getX() < 2e-5, "" + s.getX());
        assertEquals(XYScale.DEFAULT_Y, s.getY());
    }

    @Test
    void zeroAfterASignalKeepsTheScale() {
        XYScale s = new XYScale();
        DoubleUnaryOperator pulse = t -> t % 40 < 1 ? 4 : 0, rounding = t -> t % 40 < 1 ? .08 : 1e-12;
        assertEquals(0, run(s, 0, 200, pulse, rounding));
        assertEquals(5, s.getX());
        assertEquals(.1, s.getY());
    }

    @Test
    void valuesThatAreNoNumbersChangeNothing() {
        XYScale s = new XYScale();
        assertEquals(0, run(s, 0, 5, t -> Double.NaN, t -> Double.POSITIVE_INFINITY));
        s.set(Double.NaN, 0);
        assertEquals(XYScale.DEFAULT_X, s.getX());
        assertEquals(XYScale.DEFAULT_Y, s.getY());
    }

    @Test
    void startsAnewWhenTheTimeGoesBack() {
        XYScale s = new XYScale();
        run(s, 0, 2, t -> 1, t -> .1);
        assertEquals(0, run(s, 0, 1, t -> 1, t -> .1));
        assertEquals(5, s.getX());
    }
}
