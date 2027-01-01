package com.lushprojects.circuitjs1.client;

import jsinterop.annotations.JsMethod;
import com.lushprojects.circuitjs1.client.element.CircuitElm;
import com.lushprojects.circuitjs1.client.util.Locale;

// plot of single value on a scope
public class ScopePlot {
    private final BaseCirSim cirSim;
    private final CircuitDocument circuitDocument;
    double[] minValues;
    double[] maxValues;
    double[] sampleValues;
    /** Average of the value and of its square over the time of each column. */
    double[] meanValues, squareValues;
    /** Integrals over the present column so far. */
    private double sum, squareSum, sumTime;
    private double lastStepTime;
    /** Columns with samples, the present one included; the others were never written. */
    private int filled;
    int scopePointCount;
    int ptr; // ptr is pointer to the current sample
    /** Number of the present column since the last reset; {@link #ptr} is its place in the ring. */
    int head;
    /** The time step the columns were made with. */
    private double stepTime;
    int value; // Value - the property being shown - e.g. VAL_CURRENT
    // scopePlotSpeed is in sim timestep units per pixel
    public int scopePlotSpeed, units;
    double lastUpdateTime;
    double lastValue;
    public String color;
    CircuitElm elm;
    /** Where the element is, when it is a part of a subcircuit ([SP_SCP_02_12]), else null. */
    private PartPath path;

    @JsMethod // kept on the object for the live tests [SP_PLT_02_07]
    public CircuitElm getElm() {
        return elm;
    }

    public PartPath getPath() {
        return path;
    }

    /** @return the element of the circuit the plot belongs to: the plotted one, or the one it is a part of */
    public CircuitElm getCircuitElm() {
        return path == null ? elm : path.getElement();
    }

    void setElm(CircuitElm e) {
        elm = e;
        path = e == null || circuitDocument == null || circuitDocument.simulator == null ? null
                : PartPath.of(e, circuitDocument.simulator.elmList);
    }

    /** Takes the part that is at the place now. @return false when the plotted element is not there any more */
    boolean findElm() {
        if (circuitDocument.simulator.locateElm(getCircuitElm()) < 0) {
            return false;
        }
        if (path == null) {
            return true;
        }
        CircuitElm part = path.find();
        if (part == null || part.getClass() != elm.getClass()) {
            return false;
        }
        elm = part;
        return true;
    }

    /** @return true when the element is out of the circuit only until the end of a drag */
    boolean isWaiting() {
        return circuitDocument.circuitEditor.isTakenOut(getCircuitElm());
    }

    /** @return the pin whose voltage is plotted, or -1 */
    private int getPin() {
        return value >= Scope.VAL_PIN ? value - Scope.VAL_PIN : -1;
    }

    /** @return false for the voltage of a pin the element does not have */
    public static boolean hasValue(CircuitElm elm, int value) {
        return value < Scope.VAL_PIN || value - Scope.VAL_PIN < elm.getPostCount();
    }

    private double getElmValue() {
        int pin = getPin();
        return pin < 0 ? elm.getScopeValue(value) : pin < elm.getPostCount() ? elm.getPostVoltage(pin) : 0;
    }

    /** @return what is plotted, in the language of the user, or null */
    @JsMethod // kept on the object for the live tests [SP_PLT_02_07]
    String getText() {
        String text = Locale.LS(elm.getScopeText(getPin() < 0 ? value : Scope.VAL_VOLTAGE));
        if (getPin() >= 0) {
            text += ", " + Locale.LS("pin") + " " + (getPin() + 1);
        }
        return path == null ? text : path.getTitle() + ": " + text;
    }

    @JsMethod // kept on the object for the live tests [SP_PLT_02_07]
    public int getValue() {
        return value;
    }
    
    // Has a manual scale in "/div" format been put in by the user (as opposed to being
    // inferred from a "MaxValue" format or from an automatically calculated scale)?
    // Manual scales should be kept to sane values anyway, but this shows if this is a user
    // intention we should respect, or if we should try and populate reasonable values from
    // the data we have
    boolean manScaleSet = false;
    public double manScale = 1.0; // Units per division
    public int manVPosition = 0; // 0 is center of screen. +V_POSITION_STEPS/2 is top of screen
    double gridMult;
    double plotOffset;
    boolean acCoupled = false;
    double acAlpha = 0.9999; // Filter coefficient for AC coupling
    /** The DC level the AC coupling filter removes. */
    private double acDc = 0;
    /** The ring is not full since its start: one level, found anew as it fills, is removed from all its columns. */
    private boolean acStarting = true;

    final static int FLAG_AC = 1;

    ScopePlot(BaseCirSim cirSim, CircuitDocument circuitDocument, CircuitElm e, int u) {
        this.cirSim = cirSim;
        this.circuitDocument = circuitDocument;
        setElm(e);
        units = u;
    }

    ScopePlot(BaseCirSim cirSim, CircuitDocument circuitDocument, CircuitElm e, int u, int v, double manS) {
        this.cirSim = cirSim;
        this.circuitDocument = circuitDocument;
        setElm(e);
        units = u;
        value = v;
        manScale = manS;
        // ohms can only be positive, so move the v position to the bottom.
        // power can be negative for caps and inductors, but still move to the bottom (for backward compatibility)
        if (units == Scope.UNITS_OHMS || units == Scope.UNITS_W)
            manVPosition = -Scope.V_POSITION_STEPS / 2;
    }

    public static ScopePlot create(BaseCirSim cirSim, CircuitDocument circuitDocument, CircuitElm e, int units, int value, double manScale) {
        return new ScopePlot(cirSim, circuitDocument, e, units, value, manScale);
    }

    public void applyManualScale(double scalePerDivision, int vPosition) {
        manScaleSet = true;
        manScale = scalePerDivision;
        manVPosition = vPosition;
    }

    /** @return the number of the first of the newest {@code w} complete columns */
    int startIndex(int w) {
        return head - w;
    }

    void reset(int spc, int sp, boolean full) {
        int oldSpc = scopePointCount;
        scopePointCount = spc;
        if (scopePlotSpeed != sp)
            oldSpc = 0; // throw away old data
        scopePlotSpeed = sp;
        // Adjust the time constant of the AC coupled filter in proportion to the number of samples
        // we are seeing on the scope (if my maths is right). The constant is empirically determined
        acAlpha = 1.0 - 1.0 / (1.15 * scopePlotSpeed * scopePointCount);
        // columns of another time step have another length
        boolean keep = minValues != null && !full && stepTime == circuitDocument.simulator.maxTimeStep;
        if (!keep) {
            lastUpdateTime = circuitDocument.simulator.t;
            oldSpc = 0;
        }
        minValues = resized(minValues, oldSpc);
        maxValues = resized(maxValues, oldSpc);
        sampleValues = resized(sampleValues, oldSpc);
        meanValues = resized(meanValues, oldSpc);
        squareValues = resized(squareValues, oldSpc);
        filled = Math.min(filled, Math.min(oldSpc, scopePointCount));
        if (filled == 0) {
            // no old data: the filter starts anew too, without the level of another run
            sum = squareSum = sumTime = 0;
            lastStepTime = circuitDocument.simulator.t;
            acStarting = true;
        }
        ptr = head = 0;
    }

    /** A new ring with the newest of the {@code oldSpc} old values, the present one at index 0. */
    private double[] resized(double[] old, int oldSpc) {
        double[] values = new double[scopePointCount];
        for (int i = 0; i != scopePointCount && i != oldSpc; i++) {
            values[(-i) & (scopePointCount - 1)] = old[(ptr - i) & (oldSpc - 1)];
        }
        return values;
    }

    /** What a scope shows of a plot: one entry per pixel column. */
    static class Columns {
        final double[] min, max, mean, square;
        /** The last sample of each column. */
        final double[] last;
        /** The columns before this one were never written. */
        int first;
        /** The simulated time the first column begins at, and the length of a column. */
        double startTime, step;

        Columns(int width) {
            min = new double[width];
            max = new double[width];
            mean = new double[width];
            square = new double[width];
            last = new double[width];
        }
    }

    /** A copy of {@code width} columns from the one with the number {@code start} on. */
    Columns getColumns(int start, int width) {
        Columns c = new Columns(width);
        int mask = scopePointCount - 1;
        for (int i = 0; i < width; i++) {
            int ip = (start + i) & mask;
            c.min[i] = minValues[ip];
            c.max[i] = maxValues[ip];
            c.mean[i] = meanValues[ip];
            c.square[i] = squareValues[ip];
            c.last[i] = sampleValues[ip];
        }
        c.first = firstFilled(start, width);
        c.step = stepTime * scopePlotSpeed;
        c.startTime = lastUpdateTime - (head - start) * c.step;
        return c;
    }

    /**
     * The first of {@code width} columns from the one with the number {@code start} on that holds samples, {@code width}
     * without one. Columns the ring has overwritten since hold none.
     */
    int firstFilled(int start, int width) {
        int first = 0;
        while (first < width && head - start - first >= filled) {
            first++;
        }
        return first;
    }

    void timeStep() {
        if (elm == null)
            return;
        double step = circuitDocument.simulator.maxTimeStep;
        if (filled == 0) {
            stepTime = step;
        } else if (stepTime != step) {
            // the time step has changed since the last draw: start anew before this one
            reset(scopePointCount, scopePlotSpeed, true);
            lastUpdateTime -= step;
            stepTime = step;
        }
        double v = getElmValue();
        lastValue = v;
        // AC coupling filter. 1st order IIR high pass: the output is x[i] - dc[i], where
        // dc[i] = dc[i-1] + (1 - alpha) (x[i] - dc[i-1]).
        // We calculate for all iterations (even DC coupled) to prime the data in case they switch to AC later
        if (!acStarting)
            acDc += (v - acDc) * (1 - acAlpha);
        else if (filled == 0)
            acDc = v;
        if (isAcCoupled())
            v -= acDc;
        double t = circuitDocument.simulator.t;
        double dt = t > lastStepTime ? t - lastStepTime : circuitDocument.simulator.maxTimeStep;
        lastStepTime = t;
        sum += v * dt;
        squareSum += v * v * dt;
        sumTime += dt;
        meanValues[ptr] = sum / sumTime;
        squareValues[ptr] = squareSum / sumTime;
        sampleValues[ptr] = v;
        if (filled == 0) {
            filled = 1;
            minValues[ptr] = maxValues[ptr] = v;
        }
        if (v < minValues[ptr])
            minValues[ptr] = v;
        if (v > maxValues[ptr])
            maxValues[ptr] = v;
        if (t - lastUpdateTime >= circuitDocument.simulator.maxTimeStep * scopePlotSpeed) {
            head++;
            ptr = head & (scopePointCount - 1);
            filled = Math.min(filled + 1, scopePointCount);
            minValues[ptr] = maxValues[ptr] = meanValues[ptr] = v;
            squareValues[ptr] = v * v;
            sampleValues[ptr] = v;
            sum = squareSum = sumTime = 0;
            lastUpdateTime += circuitDocument.simulator.maxTimeStep * scopePlotSpeed;
            if (acStarting) {
                boolean full = filled == scopePointCount;
                if (full || isAcCoupled() && filled % Math.max(1, filled / 64) == 0)
                    findStartLevel();
                acStarting = !full;
            }
        }
    }

    /**
     * Takes the level of all complete columns for {@link #acDc}. Weights that fall to 0 at both ends keep a part of a
     * period at the end from shifting it, so there is no transient after the first periods.
     */
    private void findStartLevel() {
        int n = filled - 1;
        double total = 0, weights = 0;
        for (int i = 0; i < n; i++) {
            double w = Math.sin(Math.PI * (i + .5) / n);
            total += w * w * meanValues[(ptr - n + i) & (scopePointCount - 1)];
            weights += w * w;
        }
        if (n < 1)
            return;
        double level = total / weights;
        if (isAcCoupled()) {
            shift(level);
            level += acDc;
        }
        acDc = level;
    }

    /** Lowers all columns by {@code d}. */
    private void shift(double d) {
        for (int i = 0; i < filled; i++) {
            int ip = (ptr - i) & (scopePointCount - 1);
            minValues[ip] -= d;
            maxValues[ip] -= d;
            sampleValues[ip] -= d;
            squareValues[ip] += d * (d - 2 * meanValues[ip]);
            meanValues[ip] -= d;
        }
        squareSum += d * (d * sumTime - 2 * sum);
        sum -= d * sumTime;
    }

    String getUnitText(double v) {
        switch (units) {
            case Scope.UNITS_V:
                return CircuitElm.getVoltageText(v);
            case Scope.UNITS_A:
                return CircuitElm.getCurrentText(v);
            case Scope.UNITS_OHMS:
                return CircuitElm.getUnitText(v, Locale.ohmString);
            case Scope.UNITS_W:
                return CircuitElm.getUnitText(v, "W");
        }
        return null;
    }

    static final String[] colors = {
            "#FF0000", "#FF8000", "#FF00FF", "#7F00FF",
            "#0000FF", "#0080FF", "#FFFF00", "#00FFFF",
    };

    void assignColor(int count) {
        if (count > 0) {
            color = colors[(count - 1) % 8];
            return;
        }
        switch (units) {
            case Scope.UNITS_V:
                color = ColorSettings.get().getPositiveColor().getHexValue();
                break;
            case Scope.UNITS_A:
                color = (cirSim.menuManager.printableCheckItem.getState()) ? "#A0A000" : "#FFFF00";
                break;
            default:
                color = (cirSim.menuManager.printableCheckItem.getState()) ? "#000000" : "#FFFFFF";
                break;
        }
    }

    public void setAcCoupled(boolean b) {
        b = b && canAcCouple();
        if (b == acCoupled)
            return;
        if (acStarting && filled > 0) {
            // all columns have the same level, so they can follow
            if (b)
                findStartLevel();
            shift(b ? acDc : -acDc);
        }
        acCoupled = b;
    }

    public boolean canAcCouple() {
        return units == Scope.UNITS_V; // AC coupling is permitted if the plot is displaying volts
    }

    public boolean isAcCoupled() {
        return acCoupled;
    }

    int getPlotFlags() {
        return (acCoupled ? FLAG_AC : 0);
    }
}
