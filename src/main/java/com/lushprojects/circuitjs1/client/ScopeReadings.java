package com.lushprojects.circuitjs1.client;

import java.util.Arrays;

/**
 * The readings of one trace of a scope, taken from the columns it shows: extremes, and over whole
 * periods RMS, average, duty cycle and frequency.
 * <p>
 * A period starts where the middle of a column rises through the middle of the range. The next one
 * counts only after the signal has gone below a band around it, so noise adds no periods.
 * Contract: SP_SCP_02_04.
 */
class ScopeReadings {
    /** Half of the band, as a part of the range. */
    private static final double HYSTERESIS = .1;
    /** A range below this part of the value is the rounding of the solver, no signal. */
    private static final double RELATIVE_FLOOR = 1e-7;
    /** The shortest period in columns; a faster signal can look like a slower one. */
    private static final double MIN_PERIOD = 4;
    /** After a transient a signal below this part of it is not looked for. */
    private static final double MIN_REMAINDER = .05;
    /** Rising edges closer than this, in columns, are one: ringing, noise, a burst of a fast signal. */
    private static final double MIN_EDGE_GAP = 2.5;
    /** A first harmonic below this part of the range has no phase. */
    private static final double MIN_HARMONIC = .01;
    /** With more columns than this part holding most of the range the signal is too fast to be measured. */
    private static final double MAX_FULL_COLUMNS = .55;

    /** False before the first column is complete: there is nothing to read. */
    final boolean hasData;
    double max, min;
    /** Whole periods were found: {@link #rms}, {@link #average} and {@link #dutyCycle} count. */
    boolean hasPeriods;
    double rms, average;
    /** Part of the period above the middle of the range, 0 to 1. */
    double dutyCycle;
    /** 0 when there is none or the periods differ. */
    double frequency;

    private final ScopePlot.Columns c;
    private final int end;
    /** The columns between which the whole periods lie, and the length of one. */
    private double from, to, period;
    /** The range of the columns the periods are looked for in, and the middle a period crosses. */
    private double top, bottom, mid;
    /** The last period found is far behind the newest column. */
    private boolean ended;

    /** @param columnTime the simulated time of one column */
    ScopeReadings(ScopePlot.Columns columns, double columnTime) {
        c = columns;
        end = c.max.length;
        hasData = c.first < end;
        if (!hasData) {
            return;
        }
        findPeriods(c.first, 1, columnTime);
        max = top;
        min = bottom;
        if (!hasPeriods || ended) {
            // a large transient before a small signal hides its periods: look at the newer half alone
            findPeriods((c.first + end) / 2, 2, columnTime);
        }
    }

    private double middle(int i) {
        return (c.max[i] + c.min[i]) / 2;
    }

    /** The column holds most of the range: an edge or a whole pulse. */
    private boolean isFull(int i) {
        return c.max[i] - c.min[i] > (top - bottom) / 2;
    }

    private boolean isTooFast(int from) {
        int full = 0;
        for (int i = from; i < end; i++) {
            if (isFull(i)) {
                full++;
            }
        }
        return full > MAX_FULL_COLUMNS * (end - from);
    }

    /** Looks for at least {@code least} periods in the columns from {@code from} on. */
    private void findPeriods(int from, int least, double columnTime) {
        top = Double.NEGATIVE_INFINITY;
        bottom = Double.POSITIVE_INFINITY;
        double midMax = top, midMin = bottom;
        for (int i = from; i < end; i++) {
            top = Math.max(top, c.max[i]);
            bottom = Math.min(bottom, c.min[i]);
            midMax = Math.max(midMax, middle(i));
            midMin = Math.min(midMin, middle(i));
        }
        boolean flat = !(top - bottom > RELATIVE_FLOOR * Math.max(Math.abs(top), Math.abs(bottom)));
        if (flat || from > c.first && top - bottom < (max - min) * MIN_REMAINDER || isTooFast(from)) {
            return;
        }
        mid = (midMax + midMin) / 2;
        double band = (midMax - midMin) * HYSTERESIS;
        double[] edges = new double[end - from];
        int count = 0;
        double up = 0, previous = Double.NEGATIVE_INFINITY;
        boolean low = false;
        for (int i = from; i < end; i++) {
            double v = middle(i), edge = -1;
            if (isFull(i)) {
                // it was low and high within the column: what counts is how it began and how it ended
                boolean endsLow = c.last[i] < mid;
                if (low != endsLow) {
                    if (low) {
                        edge = i + 1 - highPart(i);
                    }
                } else {
                    // a whole pulse inside, its place is not known: in the middle; or a whole gap
                    edge = i + .5 + (low ? -highPart(i) : 1 - highPart(i)) / 2;
                }
                low = endsLow;
            } else {
                if (i > from && middle(i - 1) < mid && v >= mid) {
                    double before = middle(i - 1);
                    up = i - .5 + (mid - before) / (v - before);
                }
                if (v < mid - band) {
                    low = true;
                } else if (low && v > mid + band) {
                    low = false;
                    edge = up;
                }
            }
            if (edge >= 0) {
                if (edge - previous >= MIN_EDGE_GAP) {
                    edges[count++] = edge;
                }
                previous = edge;
            }
        }
        int periods = count - 1;
        if (periods < least || edges[periods] - edges[0] < MIN_PERIOD * periods) {
            return;
        }
        hasPeriods = true;
        double gap = end - edges[periods];
        ended = gap > (end - from) / 3.0 && gap > 3 * (edges[periods] - edges[0]) / periods;
        this.from = edges[0];
        to = edges[periods];
        period = commonPeriod(edges, periods);
        frequency = period > 0 ? 1 / (period * columnTime) : 0;
        integrate(edges[0], edges[periods]);
    }

    /**
     * The mean of the periods close to the median one, or 0 when over a quarter of them is not: a transient or the
     * valley of a modulated signal spoils a few, the others still tell the frequency.
     */
    private static double commonPeriod(double[] edges, int periods) {
        double[] sorted = new double[periods];
        for (int i = 0; i < periods; i++) {
            sorted[i] = edges[i + 1] - edges[i];
        }
        Arrays.sort(sorted);
        double median = sorted[periods / 2];
        double sum = 0;
        int alike = 0;
        for (double period : sorted) {
            if (Math.abs(period - median) <= Math.max(1.5, .1 * median)) {
                sum += period;
                alike++;
            }
        }
        return 4 * alike >= 3 * periods && sum >= MIN_PERIOD * alike ? sum / alike : 0;
    }

    /**
     * The phase of the first harmonic of one trace minus that of another, in degrees, over -180 up to 180; NaN when
     * they have no common period or one of them has no such harmonic.
     */
    static double phase(ScopeReadings of, ScopeReadings against) {
        ScopeReadings base = of.frequency > 0 ? of : against;
        ScopeReadings other = base == of ? against : of;
        if (!(base.frequency > 0) || !other.hasData
                || other.frequency > 0 && Math.abs(other.period - base.period) > Math.max(1.5, .1 * base.period)) {
            return Double.NaN;
        }
        double angle = of.harmonicAngle(base) - against.harmonicAngle(base);
        return angle > 180 ? angle - 360 : angle <= -180 ? angle + 360 : angle;
    }

    /** The angle of the first harmonic over the whole periods of {@code base}, in degrees, or NaN. */
    private double harmonicAngle(ScopeReadings base) {
        if (c.first > (int) base.from) {
            return Double.NaN;
        }
        double turn = 2 * Math.PI * Math.round((base.to - base.from) / base.period) / (base.to - base.from);
        double cos = 0, sin = 0;
        for (int i = (int) base.from; i < end && i < base.to; i++) {
            double begin = Math.max(i, base.from), part = Math.min(i + 1, base.to) - begin;
            double angle = turn * (begin + part / 2 - base.from);
            cos += part * c.mean[i] * Math.cos(angle);
            sin += part * c.mean[i] * Math.sin(angle);
        }
        double amplitude = 2 * Math.hypot(cos, sin) / (base.to - base.from);
        boolean flat = !(max - min > RELATIVE_FLOOR * Math.max(Math.abs(max), Math.abs(min)));
        return flat || amplitude < MIN_HARMONIC * (max - min) ? Double.NaN : Math.toDegrees(Math.atan2(cos, sin));
    }

    /** The part of the column's time the signal is above {@link #mid}. */
    private double highPart(int i) {
        if (c.min[i] >= mid) {
            return 1;
        }
        if (c.max[i] <= mid) {
            return 0;
        }
        return (isFull(i) ? c.mean[i] - c.min[i] : c.max[i] - mid) / (c.max[i] - c.min[i]);
    }

    private void integrate(double from, double to) {
        double sum = 0, squares = 0, high = 0;
        for (int i = Math.max(c.first, (int) from); i < end && i < to; i++) {
            double part = Math.min(i + 1, to) - Math.max(i, from);
            sum += part * c.mean[i];
            squares += part * c.square[i];
            high += part * highPart(i);
        }
        average = sum / (to - from);
        rms = Math.sqrt(squares / (to - from));
        dutyCycle = high / (to - from);
    }
}
