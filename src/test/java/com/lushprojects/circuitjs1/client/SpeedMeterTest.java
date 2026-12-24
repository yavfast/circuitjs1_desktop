package com.lushprojects.circuitjs1.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** [SP_EDI_02_04] The measured speed beside the simulated time. */
class SpeedMeterTest {

    private final SpeedMeter meter = new SpeedMeter();
    private double now = 5000, t;

    /** Runs frames for {@code span} ms at the given speed. */
    private void run(double span, double speed, double frame, double stepRate) {
        for (double end = now + span; now < end; ) {
            now += frame;
            t += frame * speed / 1000;
            meter.update(true, now, t, stepRate, 5e-6);
        }
    }

    @Test
    void simulatedTimePerRealTime() {
        run(1100, .612, 16, 1);
        assertEquals(.612, meter.getSpeed(), 1e-9);
        run(3000, 2, 300, 1);
        assertEquals(2, meter.getSpeed(), 1e-9);
    }

    @Test
    void nothingBeforeTheFirstInterval() {
        run(190, 1, 16, 1);
        assertEquals(0, meter.getSpeed());
    }

    @Test
    void aPauseIsNotCounted() {
        run(1100, 1, 16, 1);
        meter.update(false, now, t, 1, 5e-6);
        assertEquals(0, meter.getSpeed());
        now += 60000;
        run(1100, 1, 16, 1);
        assertEquals(1, meter.getSpeed(), 1e-9);
    }

    @Test
    void startsOverWhenTimeGoesBack() {
        run(1500, 1, 16, 1);
        t = 0;
        meter.update(true, now + 16, 0, 1, 5e-6);
        assertEquals(0, meter.getSpeed());
        now += 16;
        run(1100, .5, 16, 1);
        assertEquals(.5, meter.getSpeed(), 1e-9);
    }

    @Test
    void followsAChangeOfTheSettings() {
        run(3000, 1, 16, 1);
        run(450, 3, 16, 2);
        assertEquals(3, meter.getSpeed(), 1e-9);
        for (int i = 0; i < 100; i++) {
            run(16, 1 + i / 100., 16, 3 + i); // the bar is being dragged
        }
        assertTrue(meter.getSpeed() > 1.7);
    }
}
