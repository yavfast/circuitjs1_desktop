package com.lushprojects.circuitjs1.client.agent;

import com.google.gwt.json.client.JSONNumber;
import com.google.gwt.json.client.JSONObject;
import com.lushprojects.circuitjs1.client.util.EchoText;

import java.util.List;

/**
 * [SP_AGA_02_10] The {@code cycles} argument of a run: the probes record whole cycles only, so a mean is
 * not off by the part of a cycle that a window cuts. A cycle starts where the reference probe rises
 * through a level. The recorders get one sample more at each start, interpolated within the step.
 */
final class CycleWindow {

    /** How far below the level the reference has to go before a cycle can start, as a part of its span. */
    private static final double HYSTERESIS = 0.05;

    private final List<ProbeRecorder> recorders;
    private final int reference;
    private final double level;

    /** The sample before the present one. */
    private double lastT;
    private double[] last;
    private double min = Double.POSITIVE_INFINITY, max = Double.NEGATIVE_INFINITY;
    /** The lowest value of the reference since the last start of a cycle. */
    private double low = Double.POSITIVE_INFINITY;
    /** The shallowest dip below the level that a start counted so far came from. */
    private double shallowest;
    /** The dip of the last start. */
    private double lastDip;
    private int starts;
    private double firstStart, lastStart;

    CycleWindow(List<ProbeRecorder> recorders, int reference, double level) {
        this.recorders = recorders;
        this.reference = reference;
        this.level = level;
    }

    /** Takes the values of all probes at the simulated time {@code t} (times strictly increase). */
    void sample(double t, double[] values) {
        double v = values[reference];
        if (Double.isFinite(v)) {
            min = Math.min(min, v);
            max = Math.max(max, v);
        }
        boolean recorded = false;
        if (last != null && v >= level && last[reference] < level && Double.isFinite(last[reference]) && isDeep(level - low)) {
            recorded = start(t, values);
        }
        if (starts > 0 && !recorded) {
            record(t, values);
        }
        if (Double.isFinite(v)) {
            low = Math.min(low, v);
        }
        lastT = t;
        last = values;
    }

    private boolean isDeep(double dip) {
        return dip > HYSTERESIS * (max - min);
    }

    /** @return whether the sample at {@code t} is recorded with it */
    private boolean start(double t, double[] values) {
        double dip = level - low;
        low = Double.POSITIVE_INFINITY;
        if (starts > 0 && !isDeep(shallowest)) {
            // ripple from before the probe began to swing
            drop();
        }
        double part = (level - last[reference]) / (values[reference] - last[reference]);
        double at = lastT + part * (t - lastT);
        boolean onSample = at >= t;
        if (onSample) {
            at = t;
            record(t, values);
        } else if (at > lastT) {
            double[] there = new double[values.length];
            for (int i = 0; i < there.length; i++) {
                there[i] = last[i] + part * (values[i] - last[i]);
            }
            record(at, there);
        } else if (starts == 0) {
            // on the sample before, which only a recording that is under way has
            record(lastT, last);
        }
        if (starts == 0) {
            firstStart = at;
            shallowest = dip;
        } else {
            shallowest = Math.min(shallowest, dip);
            for (ProbeRecorder r : recorders) {
                r.mark();
            }
        }
        lastDip = dip;
        lastStart = at;
        starts++;
        return onSample;
    }

    private void drop() {
        starts = 0;
        for (ProbeRecorder r : recorders) {
            r.restart();
        }
    }

    private void record(double t, double[] values) {
        for (int i = 0; i < values.length; i++) {
            recorders.get(i).record(t, values[i]);
        }
    }

    int count() {
        return Math.max(0, starts - 1);
    }

    /** At the end of the run: leaves the whole cycles in the recorders. */
    void finish() {
        // a swing that went on growing after the last start leaves the cycles before it valid
        if (starts > 0 && !isDeep(lastDip)) {
            drop();
        }
        for (ProbeRecorder r : recorders) {
            r.cutToMark();
        }
    }

    JSONObject toJson() {
        JSONObject o = new JSONObject();
        o.put("count", new JSONNumber(count()));
        if (count() > 0) {
            o.put("tStart", ProbeRecorder.num(firstStart, ProbeRecorder.TIME_DIGITS));
            o.put("tEnd", ProbeRecorder.num(lastStart, ProbeRecorder.TIME_DIGITS));
            o.put("period", ProbeRecorder.num((lastStart - firstStart) / count(), ProbeRecorder.VALUE_DIGITS));
        }
        return o;
    }

    /** @return the warning of a run without a whole cycle, or null */
    Issue problem() {
        if (count() > 0) {
            return null;
        }
        Readings.ProbeTarget target = recorders.get(reference).target;
        String range = max < min ? "it has no sample"
                : "it was between " + ProbeRecorder.round(min, 4) + " and " + ProbeRecorder.round(max, 4) + " " + target.unit();
        return Issue.of(IssueCode.NO_CYCLE, "Probe '" + EchoText.clip(target.name) + "' did not rise through " + ProbeRecorder.round(level, 6)
                + " " + target.unit() + " twice, each time from more than 5 % of its span below, while recording (" + range
                + "): there is no whole cycle and the probes have no samples.",
                "Pass a cycles.level near the middle of that range, or a longer span; without cycles the probes record the whole window.");
    }
}
