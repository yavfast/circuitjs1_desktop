package com.lushprojects.circuitjs1.client.element.waveform;

import com.lushprojects.circuitjs1.client.element.SpiceNetlist;
import com.lushprojects.circuitjs1.client.element.CircuitElm;
import com.lushprojects.circuitjs1.client.element.RailElm;
import com.lushprojects.circuitjs1.client.element.VoltageElm;

import com.google.gwt.user.client.Window;
import com.lushprojects.circuitjs1.client.CircuitSimulator;
import com.lushprojects.circuitjs1.client.Graphics;
import com.lushprojects.circuitjs1.client.Point;
import com.lushprojects.circuitjs1.client.dialog.EditInfo;
import com.lushprojects.circuitjs1.client.util.Locale;

public abstract class Waveform {
    public static final int FLAG_COS = 2;
    public static final int FLAG_PULSE_DUTY = 4;
    public static final int WF_DC = 0;
    public static final int WF_AC = 1;
    public static final int WF_SQUARE = 2;
    public static final int WF_TRIANGLE = 3;
    public static final int WF_SAWTOOTH = 4;
    public static final int WF_PULSE = 5;
    public static final int WF_NOISE = 6;
    public static final int WF_VAR = 7;

    public double frequency = 40;
    public double maxVoltage = 5;
    public double freqTimeZero = 0;
    public double bias = 0;
    public double phaseShift = 0;
    public double dutyCycle = 0.5;
    public double noiseValue = 0;
    /** [SP_WFM_02_05] Duration of each edge of a square wave or a pulse, in seconds. */
    public double riseTime = 0;

    public static Waveform create(int type, Waveform old) {
        Waveform wf;
        switch (type) {
            case WF_DC: wf = new DCWaveform(); break;
            case WF_AC: wf = new ACWaveform(); break;
            case WF_SQUARE: wf = new SquareWaveform(); break;
            case WF_TRIANGLE: wf = new TriangleWaveform(); break;
            case WF_SAWTOOTH: wf = new SawtoothWaveform(); break;
            case WF_PULSE: wf = new PulseWaveform(); break;
            case WF_NOISE: wf = new NoiseWaveform(); break;
            // WF_VAR is legacy; variable rails are implemented by VarRailElm logic and behave as DC sources.
            case WF_VAR: wf = new DCWaveform(); break;
            default: wf = new DCWaveform(); break;
        }
        if (old != null) {
            wf.copyFrom(old);
        }
        return wf;
    }

    public abstract int getType();

    public abstract double getVoltage(VoltageElm elm);

    public abstract void draw(Graphics g, Point center, VoltageElm elm);

    /**
     * [SP_AGA_03_13] The label a rail of this waveform shows at its end instead of the waveform
     * circle (DC: its voltage; a clock: "CLK"), or null for the circle.
     */
    public String getRailLabel(RailElm elm) {
        return null;
    }

    public abstract void getInfo(VoltageElm elm, String[] arr, int i);

    public abstract EditInfo getEditInfo(VoltageElm elm, int n);

    public abstract void setEditValue(VoltageElm elm, int n, EditInfo ei);

    /** [SP_WFM_02_02] The RMS value of the wave without its offset by its amplitude; 0 when it has none. */
    public double getRmsFactor() {
        return 0;
    }

    public abstract String getJsonTypeName();

    public void getJsonProperties(VoltageElm elm, java.util.Map<String, Object> props) {
        props.put("max_voltage", VoltageElm.getJsonUnitText(maxVoltage, "V"));
        if (bias != 0) {
            props.put("dc_offset", VoltageElm.getJsonUnitText(bias, "V"));
        }
        props.put("frequency", VoltageElm.getJsonUnitText(frequency, "Hz"));
        if (phaseShift != 0) {
            props.put("phase_shift", phaseShift * 180 / Math.PI);
        }
        // kept even where the waveform ignores it, so text -> JSON -> text is lossless
        if (dutyCycle != 0.5) {
            props.put("duty_cycle", dutyCycle);
        }
    }

    /**
     * [SP_AGA_03_03] Keys {@link #getJsonProperties} writes only when they differ from these
     * defaults (the element's conditional property declaration).
     */
    public void getJsonConditionalProperties(java.util.Map<String, Object> props) {
        props.put("dc_offset", VoltageElm.getJsonUnitText(0, "V"));
        props.put("phase_shift", 0.0);
        props.put("duty_cycle", 0.5);
    }

    public void applyJsonProperties(VoltageElm elm, java.util.Map<String, Object> properties) {
        maxVoltage = CircuitElm.getJsonDouble(properties, "max_voltage", 5);
        bias = CircuitElm.getJsonDouble(properties, "dc_offset", 0);
        setFrequency(elm, CircuitElm.getJsonDouble(properties, "frequency", 40));
        phaseShift = CircuitElm.getJsonDouble(properties, "phase_shift", 0) * Math.PI / 180;
        dutyCycle = CircuitElm.getJsonDouble(properties, "duty_cycle", 0.5);
    }

    public void copyFrom(Waveform other) {
        if (other == null) return;
        this.frequency = other.frequency;
        this.maxVoltage = other.maxVoltage;
        this.freqTimeZero = other.freqTimeZero;
        this.bias = other.bias;
        this.phaseShift = other.phaseShift;
        this.dutyCycle = other.dutyCycle;
        this.noiseValue = other.noiseValue;
        this.riseTime = other.riseTime;
    }

    public String getJsonRailTypeName() {
        return "Rail";
    }

    public boolean isDC() {
        return false;
    }

    public boolean isPulse() {
        return false;
    }

    /**
     * [SP_IOF_02_09] The wave as the value of a SPICE source, or an expression that begins with {@code V=}, for
     * a run that starts at 0; null when SPICE has none.
     */
    public String getSpice(VoltageElm elm) {
        return null;
    }

    /** A wave that does not move has the voltage of its phase. */
    protected String getSpiceStill(VoltageElm elm) {
        return "DC " + SpiceNetlist.value(getVoltage(elm));
    }

    /** The part of the period at the time 0. */
    private double getStartPart() {
        double x = phaseShift / VoltageElm.PI_2;
        x -= Math.floor(x);
        return x > 1 - 1e-9 ? 0 : x;
    }

    /** The part of the period that has passed, as an expression. */
    private String getSpicePart() {
        String x = "(time*" + SpiceNetlist.value(frequency) + "+" + SpiceNetlist.value(getStartPart()) + ")";
        return "(" + x + "-floor" + x + ")";
    }

    /** A wave with two levels; the source begins with the level of the time 0. */
    protected String getSpicePulse(VoltageElm elm, double low, double high) {
        if (frequency == 0 || dutyCycle <= 0 || dutyCycle >= 1) {
            return getSpiceStill(elm);
        }
        if (frequency < 0) {
            return null;
        }
        double period = 1 / frequency;
        double jump = Math.min(elm.simulator().maxTimeStep / 10, period / 1000);
        double edge = Math.max(edgePart() * period, jump);
        double start = getStartPart();
        boolean startsHigh = start < dutyCycle;
        double change = ((startsHigh ? dutyCycle : 1) - start) * period - edge / 2;
        double width = (startsHigh ? 1 - dutyCycle : dutyCycle) * period - edge;
        return "PULSE(" + SpiceNetlist.value(startsHigh ? high : low) + " " + SpiceNetlist.value(startsHigh ? low : high) + " "
                + SpiceNetlist.value(Math.max(change, 0)) + " " + SpiceNetlist.value(edge) + " " + SpiceNetlist.value(edge) + " "
                + SpiceNetlist.value(Math.max(width, jump)) + " " + SpiceNetlist.value(period) + ")";
    }

    /** A wave of straight lines: up during the part {@code rise} of the period, down during the rest. */
    protected String getSpiceRamp(VoltageElm elm, double rise) {
        if (frequency == 0) {
            return getSpiceStill(elm);
        }
        if (frequency < 0) {
            return null;
        }
        if (getStartPart() != 0) {
            // SPICE holds the first value until a delay is over, so a phase needs an expression
            String part = getSpicePart();
            return "V=" + SpiceNetlist.value(bias) + "+" + SpiceNetlist.value(maxVoltage)
                    + (rise < 1 ? "*(1-4*abs(" + part + "-0.5))" : "*(2*" + part + "-1)");
        }
        double period = 1 / frequency;
        double jump = Math.min(elm.simulator().maxTimeStep / 10, period / 1000);
        double up = rise < 1 ? rise * period - jump / 2 : period - 2 * jump;
        double down = rise < 1 ? up : jump;
        return "PULSE(" + SpiceNetlist.value(bias - maxVoltage) + " " + SpiceNetlist.value(bias + maxVoltage) + " 0 "
                + SpiceNetlist.value(up) + " " + SpiceNetlist.value(down) + " " + SpiceNetlist.value(jump) + " "
                + SpiceNetlist.value(period) + ")";
    }

    /** Whether the wave jumps between two levels, with edges that can take time. */
    public boolean hasEdges() {
        return false;
    }

    public void setRiseTime(double time) {
        riseTime = time > 0 && !Double.isInfinite(time) ? time : 0;
    }

    /** The duration of an edge as a part of the period; the edges leave the wave at least a moment at each level. */
    protected double edgePart() {
        return Math.max(0, Math.min(riseTime * Math.abs(frequency), Math.min(dutyCycle, 1 - dutyCycle)));
    }

    /**
     * [SP_WFM_02_05] The level of a wave with edges that take time, from 0 (low) to 1 (high). The middle of an
     * edge is where the jump of an ideal wave is.
     */
    protected double edgeLevel(VoltageElm elm, double edge) {
        double x = wrappedPhase(elm) / VoltageElm.PI_2;
        if (x > 1 - edge / 2) {
            x -= 1;
        }
        double level = x < edge / 2 ? x / edge + .5 : (dutyCycle - x) / edge + .5;
        return Math.max(0, Math.min(1, level));
    }

    /** The rows of the edit dialog that a square wave and a pulse share. */
    protected EditInfo getEdgeEditInfo(int n) {
        if (n == 5) return new EditInfo("Duty Cycle", dutyCycle * 100, 0, 100).setDimensionless();
        if (n == 6) return new EditInfo("Rise/Fall Time (s)", riseTime, 0, 0);
        return null;
    }

    protected void putJsonRiseTime(java.util.Map<String, Object> props) {
        if (riseTime > 0) {
            props.put("rise_time", VoltageElm.getJsonUnitText(riseTime, "s"));
        }
    }

    protected void addEdgeInfo(String[] arr, int i) {
        if (riseTime > 0) {
            arr[i] = "tr = " + VoltageElm.getUnitText(riseTime, "s");
        }
    }

    public void stamp(VoltageElm elm) {
        elm.simulator().stampVoltageSource(elm.getNode(0), elm.getSourceNode(), elm.voltSource);
    }

    public void stampRail(RailElm elm) {
        elm.simulator().stampVoltageSource(0, elm.getSourceNode(), elm.voltSource);
    }

    /**
     * Called each simulation step. Default behavior updates the voltage source for all non-DC waveforms.
     */
    public void doStep(VoltageElm elm) {
        if (!isDC()) {
            elm.simulator().updateVoltageSource(elm.getNode(0), elm.getSourceNode(), elm.voltSource, elm.getVoltage());
        }
    }

    /**
     * Whether the waveform icon should include a circle outline.
     */
    public boolean hasCircle() {
        return true;
    }

    /**
     * Whether to display frequency under the waveform icon in the element view.
     */
    public boolean showFrequency() {
        return true;
    }

    /**
     * Whether the element should use short leads (battery-style) instead of the waveform circle spacing.
     */
    public boolean usesShortLeads() {
        return isDC();
    }

    public void stepFinished(VoltageElm elm) {
    }

    /**
     * [SP_WFM_03_04] The user's edit of the frequency. Above an eighth of the sampling rate the
     * dialog offers a shorter time step; without it, and always on a slider, the frequency stays
     * at that limit and {@code ei.value} tells the value in force.
     */
    protected void editFrequency(VoltageElm elm, EditInfo ei) {
        // the dialog reads back the text it shows: 32.3k gives 32299.999999999996
        if (Math.abs(ei.value - frequency) <= 1e-9 * Math.abs(frequency)) {
            return;
        }
        CircuitSimulator simulator = elm.simulator();
        double limit = 1 / (8 * simulator.maxTimeStep);
        double size = Math.abs(ei.value);
        // the margin lets a dialog write back the limit it shows rounded
        if (size > limit * (1 + 1e-6)) {
            if (!ei.fromSlider && Window.confirm(Locale.LS("Adjust timestep to allow for higher frequencies?"))) {
                simulator.setMaxTimeStep(1 / (32 * size));
            } else {
                ei.value = ei.value < 0 ? -limit : limit;
            }
        }
        setFrequency(elm, ei.value);
    }

    private void setFrequency(VoltageElm elm, double newFrequency) {
        freqTimeZero = continuedTimeZero(elm, freqTimeZero, frequency, newFrequency);
        frequency = newFrequency;
    }

    /**
     * [SP_WFM_03_04] The time origin that keeps {@code (t - origin) * frequency}, the phase, when
     * the frequency of a source of a running circuit changes. An element that is not in the
     * circuit yet (a load, a paste) keeps its origin.
     */
    public static double continuedTimeZero(CircuitElm elm, double timeZero, double oldFrequency, double newFrequency) {
        CircuitSimulator simulator = elm.simulator();
        if (newFrequency == oldFrequency || !simulator.elmList.contains(elm)) {
            return timeZero;
        }
        return newFrequency == 0 ? 0 : simulator.t - oldFrequency * (simulator.t - timeZero) / newFrequency;
    }

    protected double w(VoltageElm elm) {
        return 2 * Math.PI * (elm.simulator().t - freqTimeZero) * frequency + phaseShift;
    }

    /**
     * Phase wrapped into [0, 2*pi). Java's % keeps the sign of the dividend, so a negative
     * phase shift would otherwise yield negative values right after t=0 or a reset.
     */
    protected double wrappedPhase(VoltageElm elm) {
        double x = w(elm) % VoltageElm.PI_2;
        return x < 0 ? x + VoltageElm.PI_2 : x;
    }
}
