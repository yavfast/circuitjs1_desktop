package com.lushprojects.circuitjs1.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.function.DoubleUnaryOperator;

import org.junit.jupiter.api.Test;

/** SP_SCP_02_04: the readings of one trace of a scope. */
class ScopeReadingsTest {
    private static final int WIDTH = 300, STEPS = 64;

    /** The readings of a signal given over the time in columns, with a column of 1 ms. */
    private static ScopeReadings read(int first, DoubleUnaryOperator signal) {
        ScopePlot.Columns c = new ScopePlot.Columns(WIDTH);
        c.first = first;
        for (int i = first; i < WIDTH; i++) {
            c.min[i] = Double.POSITIVE_INFINITY;
            c.max[i] = Double.NEGATIVE_INFINITY;
            for (int s = 0; s <= STEPS; s++) {
                double v = signal.applyAsDouble(i + (double) s / STEPS);
                c.min[i] = Math.min(c.min[i], v);
                c.max[i] = Math.max(c.max[i], v);
                c.last[i] = v;
                if (s > 0) {
                    c.mean[i] += v / STEPS;
                    c.square[i] += v * v / STEPS;
                }
            }
        }
        return new ScopeReadings(c, 1e-3);
    }

    private static DoubleUnaryOperator sine(double amplitude, double offset, double period) {
        return t -> offset + amplitude * Math.sin(2 * Math.PI * t / period);
    }

    private static DoubleUnaryOperator pulse(double period, double duty) {
        return t -> t / period - Math.floor(t / period) < duty ? 5 : 0;
    }

    private static DoubleUnaryOperator shifted(double degrees, double period) {
        return t -> 2 + 3 * Math.sin(2 * Math.PI * t / period + Math.toRadians(degrees));
    }

    @Test
    void phaseOfTwoTraces() {
        for (double period : new double[] {9.7, 40, 78.125, 140}) {
            for (double degrees : new double[] {-179, -90, -45, 0, 30, 120, 180}) {
                double phase = ScopeReadings.phase(read(0, shifted(degrees, period)), read(0, sine(5, 0, period)));
                assertEquals(degrees, Math.abs(degrees - phase) > 300 ? phase + 360 : phase, .2, degrees + " " + period);
            }
        }
        // the period may be known of one trace only; a square wave has the phase of its first harmonic
        assertEquals(90, ScopeReadings.phase(read(0, pulse(60, .5)), read(0, t -> -Math.cos(2 * Math.PI * t / 60) + Math.sin(t))), 1);
        // two frequencies, no signal, no frequency at all, a trace that began later
        ScopeReadings r = read(0, sine(5, 0, 40));
        assertTrue(Double.isNaN(ScopeReadings.phase(r, read(0, sine(5, 0, 20)))));
        assertTrue(Double.isNaN(ScopeReadings.phase(r, read(0, t -> 3))));
        assertTrue(Double.isNaN(ScopeReadings.phase(read(0, t -> 3), read(0, t -> t))));
        assertTrue(Double.isNaN(ScopeReadings.phase(r, read(150, sine(5, 0, 40)))));
        assertTrue(Double.isNaN(ScopeReadings.phase(r, read(WIDTH, sine(5, 0, 40)))));
    }

    @Test
    void sineAroundZeroAndWithOffset() {
        for (double offset : new double[] {0, 10, -3}) {
            for (double period : new double[] {5.3, 7, 40, 78.125, 130}) {
                ScopeReadings r = read(0, sine(5, offset, period));
                String name = offset + " " + period;
                assertTrue(r.hasPeriods, name);
                assertEquals(1000 / period, r.frequency, 5 / period, name);
                assertEquals(Math.sqrt(offset * offset + 12.5), r.rms, .05, name);
                assertEquals(offset, r.average, .05, name);
                assertEquals(.5, r.dutyCycle, .02, name);
                assertEquals(offset + 5, r.max, .02, name);
                assertEquals(offset - 5, r.min, .02, name);
            }
        }
    }

    @Test
    void pulses() {
        for (double duty : new double[] {.05, .3, .5, .95}) {
            ScopeReadings r = read(0, pulse(78.125, duty));
            assertEquals(12.8, r.frequency, .1, "duty " + duty);
            assertEquals(duty, r.dutyCycle, .01, "duty " + duty);
            assertEquals(5 * duty, r.average, .05, "duty " + duty);
            assertEquals(5 * Math.sqrt(duty), r.rms, .05, "duty " + duty);
        }
    }

    @Test
    void pulseNarrowerThanAColumn() {
        ScopeReadings r = read(0, pulse(30.3, .01));
        assertEquals(33, r.frequency, .7);
        assertEquals(.01, r.dutyCycle, .003);
        assertEquals(.05, r.average, .015);
    }

    /** Pulses and gaps of any width against the columns, some across two of them. */
    @Test
    void pulsesOfAnyWidthAndPhase() {
        for (double width : new double[] {.2, .5, .9, 1, 1.1, 1.2, 1.5, 1.7, 1.9, 2.1, 3}) {
            for (double period = 12; period < 60; period *= 1.13) {
                for (double phase = 0; phase < 1; phase += .19) {
                    DoubleUnaryOperator pulse = pulse(period, width / period);
                    double shift = phase * period;
                    String name = "width " + width + " period " + period + " phase " + phase;
                    ScopeReadings r = read(0, t -> pulse.applyAsDouble(t + shift));
                    assertEquals(period, 1000 / r.frequency, .02 * period, name);
                    r = read(0, t -> 5 - pulse.applyAsDouble(t + shift));
                    assertEquals(period, 1000 / r.frequency, .02 * period, "gap " + name);
                    assertEquals(1 - width / period, r.dutyCycle, .03, "gap " + name);
                }
            }
        }
    }

    @Test
    void columnsWithoutSamplesAreNotRead() {
        ScopeReadings r = read(120, sine(1, 5, 40));
        assertEquals(4, r.min, .01);
        assertEquals(25, r.frequency, .1);
        assertEquals(5, r.average, .02);
        r = read(WIDTH, sine(1, 5, 40));
        assertFalse(r.hasData);
        assertFalse(r.hasPeriods);
    }

    @Test
    void noPeriods() {
        ScopeReadings r = read(0, t -> 5);
        assertTrue(r.hasData);
        assertEquals(5, r.max);
        assertFalse(r.hasPeriods);
        assertFalse(read(0, t -> 5 + 1e-9 * Math.sin(t / 3)).hasPeriods); // rounding of the solver
        assertFalse(read(0, sine(5, 0, 400)).hasPeriods);
        assertFalse(read(0, t -> t < 100 ? 0 : 5).hasPeriods);
    }

    @Test
    void signalTooFastForTheColumnsHasNoFalseFrequency() {
        for (double period : new double[] {.11, .4, .97, 1.03, 1.05, 1.33, 1.5}) {
            assertEquals(0, read(0, sine(5, 0, period)).frequency, "sine " + period);
            assertEquals(0, read(0, pulse(period, .5)).frequency, "square " + period);
            assertEquals(0, read(0, pulse(period, .1)).frequency, "pulse " + period);
        }
    }

    @Test
    void unequalPeriodsHaveNoFrequency() {
        assertEquals(0, read(0, t -> 5 * Math.sin(t * t / 300)).frequency);
    }

    @Test
    void transientSpoilsNoReading() {
        // small: the first periods are bent, the others count
        assertEquals(25, read(0, t -> Math.sin(2 * Math.PI * t / 40) + 2 * Math.exp(-t / 50)).frequency, .4);
        // large: the newer half is measured, the extremes are those of all columns
        ScopeReadings r = read(0, t -> Math.sin(2 * Math.PI * t / 40) + 8 * Math.exp(-t / 20));
        assertEquals(25, r.frequency, .2);
        assertEquals(.707, r.rms, .01);
        assertTrue(r.max > 7);
        // a spike on a crest
        r = read(0, t -> Math.sin(2 * Math.PI * t / 40) + (t >= 130 && t < 131 ? 1.5 : 0));
        assertEquals(25, r.frequency, .2);
        assertEquals(.45, r.dutyCycle, .15);
    }

    /** 10 Hz whose high time is filled by a signal too fast for the columns, and a square that rings. */
    @Test
    void burstsAndRinging() {
        for (double phase = 0; phase < 100; phase += 7) {
            double shift = phase;
            for (double carrier : new double[] {.3, .77, 1.6}) {
                for (double duty : new double[] {.05, .15, .3}) {
                    ScopeReadings r = read(0, t -> (t + shift) % 100 < 100 * duty ? 5 * Math.sin(2 * Math.PI * t / carrier) : 0);
                    assertTrue(r.frequency == 0 || Math.abs(r.frequency - 10) < .5, r.frequency + " carrier " + carrier + " duty " + duty);
                }
            }
            assertEquals(25, read(0, t -> {
                double x = (t + shift) % 40;
                double ring = 2.2 * Math.exp(-(x % 20) / 3) * Math.cos(2 * Math.PI * (x % 20) / 1.3);
                return x < 20 ? 5 + ring : -ring;
            }).frequency, .6);
        }
    }

    @Test
    void amplitudeModulation() {
        for (double depth : new double[] {.5, .8, .9}) {
            assertEquals(50, read(0, t -> (1 + depth * Math.sin(2 * Math.PI * t / 250)) * Math.sin(2 * Math.PI * t / 20)).frequency,
                    1, "depth " + depth);
        }
    }

    @Test
    void rippleAddsNoPeriods() {
        ScopeReadings r = read(0, t -> 5 * Math.sin(2 * Math.PI * t / 78) + .3 * Math.sin(2 * Math.PI * t / 1.7));
        assertEquals(1000 / 78., r.frequency, .15);
        assertEquals(3.54, r.rms, .05);
    }
}
