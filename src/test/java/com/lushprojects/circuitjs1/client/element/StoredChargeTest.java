package com.lushprojects.circuitjs1.client.element;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** [SP_ETR_02_06] The charge of a junction and the current that changes it. */
class StoredChargeTest {

    @Test
    void chargeIsTheIntegralOfTheCapacitance() {
        for (double grading : new double[] { 0, .33, .5, .9 }) {
            for (double[] range : new double[][] { { -5, 0 }, { 0, .3 }, { .3, .9 } }) {
                int n = 20000;
                double h = (range[1] - range[0]) / n, sum = 0;
                for (int i = 0; i < n; i++)
                    sum += h * StoredCharge.depletionCapacitance(range[0] + (i + .5) * h, 2, .75, grading);
                assertEquals(sum, StoredCharge.depletionCharge(range[1], 2, .75, grading)
                        - StoredCharge.depletionCharge(range[0], 2, .75, grading), 1e-5);
            }
        }
        assertEquals(0, StoredCharge.depletionCharge(0, 2, .75, .33), 0);
        assertEquals(2, StoredCharge.depletionCapacitance(0, 2, .75, .33), 0);
        assertEquals(0, StoredCharge.depletionCharge(.6, 0, .75, .33), 0);
    }

    /** A linear capacitor of 1 uF behind 1 kohm at 5 V, and the same one after a jump of its voltage. */
    @Test
    void capacitorBehindAResistor() {
        double c = 1e-6, r = 1000, step = 1e-5, v = 0;
        StoredCharge q = new StoredCharge(StoredCharge.JUNCTION);
        q.start(0);
        for (int i = 0; i < 100; i++) {
            q.linearize(c * v, c, 0, v, 0, step);
            v = (5 / r - q.source) / (1 / r + q.conductance);
            assertEquals((5 - v) / r, q.finishStep(v, 0), 1e-12);
        }
        assertEquals(5 * (1 - Math.exp(-1)), v, .02);
    }

    /** A current that nothing holds falls to zero in a few steps, it does not change its sign for ever. */
    @Test
    void ringingFades() {
        double c = 1e-9, step = 1e-8;
        StoredCharge q = new StoredCharge(StoredCharge.JUNCTION);
        q.start(0);
        double current = 0;
        for (int i = 0; i < 60; i++) {
            double v = i == 0 ? 0 : 1;
            q.linearize(c * v, c, 0, v, 0, step);
            current = q.finishStep(v, 0);
        }
        assertTrue(Math.abs(current) < 1e-5, "current " + current);
    }
}
