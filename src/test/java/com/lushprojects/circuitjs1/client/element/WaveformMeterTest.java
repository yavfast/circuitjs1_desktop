package com.lushprojects.circuitjs1.client.element;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.function.DoubleUnaryOperator;

import org.junit.jupiter.api.Test;

/** [SP_EIO_02_01] Period, extremes and means of a waveform sampled at the ends of the time steps. */
class WaveformMeterTest {
    private static final double DT = 1e-6;

    private final WaveformMeter m = new WaveformMeter(1e-9);

    private void run(DoubleUnaryOperator f, double from, double to) {
        for (long i = Math.round(from / DT); i <= Math.round(to / DT); i++)
            m.step(f.applyAsDouble(i * DT), i * DT);
    }

    private static double sine(double frequency, double t) {
        return Math.sin(2 * Math.PI * frequency * t);
    }

    @Test
    void sine() {
        run(t -> 2 + 3 * sine(1000, t), 0, 10e-3);
        assertEquals(1e-3, m.period, 1e-8);
        assertEquals(1000, m.frequency, .01);
        assertEquals(5, m.max, 1e-3);
        assertEquals(-1, m.min, 1e-3);
        assertEquals(2, m.average, .01);
        assertEquals(Math.sqrt(4 + 4.5), m.rms, .01);
        assertEquals(.5, m.dutyCycle, 1e-3);
    }

    @Test
    void localPeaksStartNoPeriod() {
        run(t -> sine(500, t) + .3 * sine(2500, t), 0, 20e-3);
        assertEquals(2e-3, m.period, 1e-8);
        assertEquals(Math.sqrt((1 + .09) / 2), m.rms, 1e-3);
        assertEquals(0, m.average, 1e-2);
    }

    @Test
    void squareWaveWithRinging() {
        run(t -> {
            double phase = t / 1e-3 - Math.floor(t / 1e-3);
            double since = (phase < .25 ? phase : phase - .25) * 1e-3;
            return (phase < .25 ? 5 : 0) + .8 * Math.exp(-since / 20e-6) * sine(100e3, since);
        }, 0, 10e-3);
        assertEquals(1e-3, m.period, 2e-6);
        assertEquals(.25, m.dutyCycle, .005);
        assertEquals(.25e-3, m.pulseWidth, 5e-6);
    }

    @Test
    void rareShortPulses() {
        run(t -> t % 20e-3 < .1e-3 ? 5 : 0, 0, 200e-3);
        assertEquals(20e-3, m.period, 2e-6);
        assertEquals(.1e-3, m.pulseWidth, 2e-6);
    }

    @Test
    void constantWithRoundingNoise() {
        run(t -> 3.3 + 4e-15 * sine(1000, t), 0, 10e-3);
        assertEquals(0, m.period);
        assertEquals(0, m.frequency);
        assertEquals(3.3, m.rms, 1e-9);
        assertEquals(3.3, m.average, 1e-9);
        assertEquals(3.3, m.min, 1e-9);
    }

    @Test
    void newConstantLevel() {
        run(t -> 5, 0, 10e-3);
        run(t -> 3, 10e-3 + DT, 10.1e-3);
        assertEquals(3, m.rms, 1e-9);
        assertEquals(3, m.max, 1e-9);
    }

    @Test
    void levelsAfterALongConstant() {
        run(t -> 5, 0, .1);
        run(t -> 3, .1 + DT, .11);
        run(t -> 4, .11 + DT, .1101);
        assertEquals(4, m.min, 1e-9);
        assertEquals(4, m.rms, 1e-9);
        run(t -> 0, .1101 + DT, .1102);
        assertEquals(0, m.max, 1e-9);
    }

    @Test
    void rippleOnASlowSignal() {
        for (double[] c : new double[][] { { 50, 20000, .1 }, { 50, 20000, .2 }, { 50, 20000, .4 }, { 50, 10000, .3 },
                { 50, 100000, .5 }, { 1, 20000, .5 }, { 1000, 50000, .4 }, { 1000, 100000, .4 } }) {
            m.reset();
            run(t -> 5 * sine(c[0], t) + c[2] * sine(c[1], t), 0, 5 / c[0]);
            String signal = c[0] + " Hz with " + c[2] + " V at " + c[1];
            assertEquals(c[0], m.frequency, c[0] * .02, signal);
            assertEquals(5 / Math.sqrt(2), m.rms, .1, signal);
            assertEquals(5 + c[2], m.max, .1, signal);
        }
    }

    @Test
    void rippleOnASquareWave() {
        run(t -> (t * 50 % 1 < .5 ? 5 : 0) + .1 * sine(20000, t), 0, .1);
        assertEquals(50, m.frequency, .5);
        assertEquals(5 / Math.sqrt(2), m.rms, .05);
        assertEquals(.5, m.dutyCycle, .01);
    }

    @Test
    void aSlowBumpDoesNotHideTheRipple() {
        for (double tau : new double[] { 2e-3, 10e-3, 50e-3 }) {
            m.reset();
            run(t -> 5 + .025 * sine(20000, t), 0, .02);
            for (int i = 0; i < 60; i++) {
                double from = .02 + i * tau / 10;
                run(t -> 5 + .025 * sine(20000, t) + .3 * (t - .02) / tau * Math.exp(1 - (t - .02) / tau), from + DT,
                        from + tau / 10);
                assertEquals(20000, m.frequency, 400, "tau " + tau + " at " + from);
            }
        }
    }

    @Test
    void rippleOnANewLevel() {
        // a supply starts, rests, and drops a little under load: its ripple stays the signal
        DoubleUnaryOperator ripple = t -> .05 * sine(20000, t);
        run(t -> 5 * (1 - Math.exp(-t / 1e-3)) + ripple.applyAsDouble(t), 0, 40e-3);
        assertEquals(20000, m.frequency, 100);
        run(t -> 4.5 + ripple.applyAsDouble(t), 40e-3 + DT, 42e-3);
        assertEquals(20000, m.frequency, 100);
        assertEquals(4.5, m.average, .01);
    }

    @Test
    void signalThatStops() {
        run(t -> t < 5e-3 ? sine(1000, t) : 0, 0, 12e-3);
        assertEquals(0, m.period);
        assertEquals(0, m.rms);
    }

    @Test
    void smallerAmplitude() {
        run(t -> (t < 5e-3 ? 1 : .05) * sine(1000, t), 0, 20e-3);
        assertEquals(1e-3, m.period, 1e-7);
        assertEquals(.05, m.max, 1e-3);
    }

    @Test
    void meansAreWeightedByTheStep() {
        // the upper half of a square wave is computed with steps ten times shorter
        double t = 0;
        for (int period = 0; period < 10; period++) {
            for (int i = 0; i < 500; i++)
                m.step(4, t += 1e-6);
            for (int i = 0; i < 50; i++)
                m.step(0, t += 1e-5);
        }
        assertEquals(1e-3, m.period, 1e-5);
        assertEquals(2, m.average, .05);
        assertEquals(Math.sqrt(8), m.rms, .05);
    }

    @Test
    void timeThatGoesBackStartsAnew() {
        run(t -> sine(1000, t), 0, 5e-3);
        run(t -> 1, 0, 10e-6);
        assertEquals(0, m.period);
        assertEquals(1, m.rms, 1e-9);
    }
}
