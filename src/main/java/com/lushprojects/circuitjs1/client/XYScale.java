package com.lushprojects.circuitjs1.client;

/**
 * The automatic scale of an X/Y scope: the value at the edge of the picture, for X and for Y.
 * <p>
 * It doubles at once when a point is outside. It gets smaller when the points of some windows (the
 * time the scope would show as a trace) need less than half of it, so a transient does not leave
 * the figure tiny. An axis that had to grow again after that waits twice as long the next time: a
 * figure slower than the window soon keeps its scale. Contract: SP_SCP_02_07.
 */
class XYScale {
    static final double DEFAULT_X = 5, DEFAULT_Y = .1;
    /** An axis gets smaller when its points need less than this part of the scale. */
    private static final double SMALL = .45;
    private static final int FIRST_PATIENCE = 2, MAX_PATIENCE = 256;
    /** Points up to this part of the largest one are zero, the rest of a decay or rounding: no scale for them. */
    private static final double FLOOR = 1e-6;

    private final Axis x = new Axis(DEFAULT_X), y = new Axis(DEFAULT_Y);
    private double windowStart = -1;

    double getX() {
        return x.scale;
    }

    double getY() {
        return y.scale;
    }

    /** New scales for a scope that starts; values that are no scale are left out. */
    void set(double newX, double newY) {
        x.set(newX);
        y.set(newY);
        restart();
    }

    /** Forgets the points seen, not the scales. */
    void restart() {
        windowStart = -1;
        x.restart();
        y.restart();
    }

    /**
     * Takes a point into account.
     *
     * @param t      the simulated time
     * @param window the length of a window
     * @return true when a scale has changed
     */
    boolean add(double t, double window, double xValue, double yValue) {
        if (windowStart < 0 || t < windowStart) {
            restart();
            windowStart = t;
        }
        boolean changed = false;
        if (t - windowStart >= window) {
            windowStart = t;
            changed = x.endWindow() | y.endWindow();
        }
        return x.add(xValue) | y.add(yValue) | changed;
    }

    private static final class Axis {
        double scale;
        /** The largest value of this window, of the small windows before it, and of all. */
        private double peak, smallPeak, topPeak;
        private int smallWindows, patience = FIRST_PATIENCE;
        private boolean shrunk;

        Axis(double scale) {
            this.scale = scale;
        }

        void set(double s) {
            if (s > 0 && s < Double.MAX_VALUE) {
                scale = s;
            }
        }

        void restart() {
            peak = smallPeak = topPeak = 0;
            smallWindows = 0;
            patience = FIRST_PATIENCE;
            shrunk = false;
        }

        boolean add(double value) {
            double v = Math.abs(value);
            if (!(v < Double.MAX_VALUE)) {
                return false; // not a number, or infinite: no scale shows it
            }
            peak = Math.max(peak, v);
            if (v <= scale) {
                return false;
            }
            while (v > scale) {
                scale *= 2;
            }
            if (shrunk) {
                patience = Math.min(2 * patience, MAX_PATIENCE);
                shrunk = false;
            }
            return true;
        }

        boolean endWindow() {
            topPeak = Math.max(topPeak, peak);
            boolean small = peak < SMALL * scale;
            smallPeak = small ? Math.max(smallPeak, peak) : 0;
            smallWindows = small ? smallWindows + 1 : 0;
            peak = 0;
            if (smallWindows < patience) {
                return false;
            }
            double needed = smallPeak;
            smallWindows = 0;
            smallPeak = 0;
            if (needed <= FLOOR * topPeak) {
                return false; // zero, or as good as that
            }
            while (needed < SMALL * scale) {
                scale /= 2;
            }
            shrunk = true;
            return true;
        }
    }
}
