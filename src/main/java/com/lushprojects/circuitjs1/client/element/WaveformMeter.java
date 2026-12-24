package com.lushprojects.circuitjs1.client.element;

/**
 * [SP_EIO_02_01] Measures a waveform one time step at a time; used by the voltmeter, the test point and the ammeter.
 *
 * <p>A period runs from one rising crossing of the midpoint to the next. A crossing counts when it clears the
 * midpoint by a part of the range, so ringing and further local peaks start no period. Extremes, RMS and average are
 * those of the last whole period. Without a period (a constant, or a signal that stopped) they describe the recent
 * samples, and period, pulse width, duty cycle and frequency are 0.
 *
 * <p>Two finders look for the period: one takes the midpoint and range of the period before, and follows a signal
 * whose level or amplitude changes; it may find ripple on a slower signal. The other takes the range of a long time,
 * which ripple does not cross; it counts when it finds a longer period twice in a row, so a single step of the load
 * does not hide the ripple of a supply.
 *
 * <p>All times are simulated ones, and the means are weighted by the length of the steps, which differs when the
 * simulator shortens them.
 */
class WaveformMeter {
    /** The part of the range a crossing must clear. */
    private static final double HYSTERESIS = .1;
    private static final double MIN_TIMEOUT = 16;
    /** A range below this part of the value is the rounding of the solver, no signal. */
    private static final double RELATIVE_FLOOR = 1e-7;

    private final double floor;

    // results
    double max, min, rms, average;
    double period, pulseWidth, dutyCycle, frequency;

    private boolean started;
    private double lastV, lastT;
    private final PeriodFinder fast = new PeriodFinder(), slow = new PeriodFinder();
    /** Steps without a crossing after which the fast finder takes its range anew. */
    private double timeout;
    /** The slow finder found two periods of about the same length in a row. */
    private boolean slowIsRegular;
    /** The range of the slow finder: this window and the one before, each twice as long. */
    private final Window longWindow = new Window();
    private double longLength, longMax, longMin;
    /** The samples for the readings without a period: a few of a constant, more while the signal changes. */
    private final Window recent = new Window();
    private double recentLength;

    /** @param floor the smallest peak-to-peak value taken for a signal */
    WaveformMeter(double floor) {
        this.floor = floor;
        reset();
    }

    void reset() {
        max = min = rms = average = 0;
        period = pulseWidth = dutyCycle = frequency = 0;
        started = false;
    }

    /** Takes the value {@code v} the signal has at the end {@code t} of a time step. */
    void step(double v, double t) {
        if (!started || t < lastT)
            start(v, t);
        double dt = t - lastT;
        stepFast(v, t);
        stepSlow(v, t, dt);
        lastV = v;
        lastT = t;
        fast.window.add(v, dt);
        slow.window.add(v, dt);
        if (recent.samples >= recentLength) {
            recentLength = isFlat(recent.max, recent.min) ? MIN_TIMEOUT : recentLength * 2;
            recent.start();
        }
        recent.add(v, dt);

        if (slowCounts())
            publish(slow.last, slow);
        else if (fast.period > 0)
            publish(fast.last, fast);
        else
            publish(recent, fast);
    }

    private void start(double v, double t) {
        started = true;
        lastV = v;
        lastT = t;
        fast.start(v, v, v);
        slow.start(v, v, v);
        slowIsRegular = false;
        timeout = longLength = recentLength = MIN_TIMEOUT;
        longMax = longMin = v;
        longWindow.start();
        recent.start();
    }

    private void stepFast(double v, double t) {
        if (fast.step(v, t)) {
            fast.max = fast.last.max;
            fast.min = fast.last.min;
            // a few periods without a crossing: the signal has changed
            timeout = Math.max(MIN_TIMEOUT, 3 * fast.last.samples);
        }
        if (fast.sinceCrossing <= timeout)
            return;
        // the signal is constant, slower than was waited for, or its range has changed: the range of the samples
        // since the last crossing counts from now on, and the next wait is longer in case the signal is slow
        if (fast.period > 0) {
            timeout = Math.max(MIN_TIMEOUT, timeout / 3);
            recentLength = MIN_TIMEOUT;
            recent.start();
        } else {
            timeout *= 2;
        }
        fast.start(v, Math.max(fast.window.max, v), Math.min(fast.window.min, v));
    }

    private void stepSlow(double v, double t, double dt) {
        double before = slow.period;
        if (slow.step(v, t)) {
            slowIsRegular = Math.abs(slow.period - before) <= .25 * before;
            if (slowCounts()) {
                // found: its own range is enough from now on, so a smaller signal is followed soon
                longLength = 4 * slow.last.samples;
                longWindow.start();
                longMax = slow.last.max;
                longMin = slow.last.min;
            }
        }
        if (slow.period > 0 && slow.sinceCrossing > 3 * slow.last.samples)
            slowIsRegular = false;
        longWindow.add(v, dt);
        slow.max = Math.max(longMax, longWindow.max);
        slow.min = Math.min(longMin, longWindow.min);
        if (longWindow.samples >= longLength) {
            longMax = longWindow.max;
            longMin = longWindow.min;
            longLength *= 2;
            longWindow.start();
        }
    }

    private boolean slowCounts() {
        return slowIsRegular && slow.period > 1.5 * fast.period;
    }

    private boolean isFlat(double max, double min) {
        return max - min <= Math.max(floor, RELATIVE_FLOOR * Math.max(Math.abs(max), Math.abs(min)));
    }

    private void publish(Window w, PeriodFinder finder) {
        max = w.max;
        min = w.min;
        average = w.time > 0 ? w.sum / w.time : max;
        rms = w.time > 0 ? Math.sqrt(w.squares / w.time) : Math.abs(max);
        period = finder.period;
        pulseWidth = finder.pulseWidth;
        frequency = period > 0 ? 1 / period : 0;
        dutyCycle = period > 0 ? pulseWidth / period : 0;
    }

    /** Extremes and sums of a run of samples. */
    private static class Window {
        double max, min, sum, squares, time, samples;

        void start() {
            max = Double.NEGATIVE_INFINITY;
            min = Double.POSITIVE_INFINITY;
            sum = squares = time = samples = 0;
        }

        void add(double v, double dt) {
            max = Math.max(max, v);
            min = Math.min(min, v);
            sum += v * dt;
            squares += v * v * dt;
            time += dt;
            samples++;
        }
    }

    /** Finds periods against a range the meter gives it. */
    private class PeriodFinder {
        /** The range: halfway in it lies the midpoint. Samples outside widen it. */
        double max, min;
        /** The last whole period, 0 without one, and its samples. */
        double period, pulseWidth;
        Window last = new Window();
        /** The samples since the last rising crossing, or since the start. */
        Window window = new Window();
        double sinceCrossing;
        /** Past the upper threshold, and not below the lower one since. */
        private boolean high;
        private boolean aboveMid;
        private double midUpTime, midDownTime;
        /** Start of the present period, negative outside of one, and its falling crossing. */
        private double periodStart, fallTime;

        void start(double v, double rangeMax, double rangeMin) {
            max = rangeMax;
            min = rangeMin;
            high = aboveMid = v > (max + min) / 2;
            period = pulseWidth = sinceCrossing = 0;
            periodStart = fallTime = -1;
            window.start();
        }

        /** True when the sample ends a period; it is not in the windows yet. */
        boolean step(double v, double t) {
            boolean wasFlat = isFlat(max, min);
            max = Math.max(max, v);
            min = Math.min(min, v);
            sinceCrossing++;
            if (isFlat(max, min))
                return false;
            double mid = (max + min) / 2, band = (max - min) * HYSTERESIS;
            // a constant signal was on the other side of the midpoint its first change makes
            if (wasFlat)
                high = aboveMid = v < mid;
            if (v > mid != aboveMid) {
                double crossing = v == lastV ? t : lastT + (t - lastT) * (mid - lastV) / (v - lastV);
                crossing = Math.min(Math.max(crossing, lastT), t);
                aboveMid = !aboveMid;
                if (aboveMid)
                    midUpTime = crossing;
                else
                    midDownTime = crossing;
            }
            if (high && v < mid - band) {
                high = false;
                sinceCrossing = 0;
                fallTime = midDownTime;
            } else if (!high && v > mid + band) {
                high = true;
                sinceCrossing = 0;
                return risingCrossing(midUpTime);
            }
            return false;
        }

        private boolean risingCrossing(double t) {
            boolean whole = periodStart >= 0 && t > periodStart && window.time > 0;
            if (whole) {
                period = t - periodStart;
                pulseWidth = fallTime > periodStart ? fallTime - periodStart : 0;
                Window done = window;
                window = last;
                last = done;
            }
            periodStart = t;
            window.start();
            return whole;
        }
    }
}
