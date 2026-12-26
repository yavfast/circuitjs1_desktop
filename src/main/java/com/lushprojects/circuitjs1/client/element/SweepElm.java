/*    
    Copyright (C) Paul Falstad and Iain Sharp
    
    This file is part of CircuitJS1.

    CircuitJS1 is free software: you can redistribute it and/or modify
    it under the terms of the GNU General Public License as published by
    the Free Software Foundation, either version 2 of the License, or
    (at your option) any later version.

    CircuitJS1 is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
    GNU General Public License for more details.

    You should have received a copy of the GNU General Public License
    along with CircuitJS1.  If not, see <http://www.gnu.org/licenses/>.
*/

package com.lushprojects.circuitjs1.client.element;

import com.lushprojects.circuitjs1.client.CircuitDocument;

import com.lushprojects.circuitjs1.client.Checkbox;
import com.lushprojects.circuitjs1.client.Graphics;
import com.lushprojects.circuitjs1.client.Point;
import com.lushprojects.circuitjs1.client.StringTokenizer;
import com.lushprojects.circuitjs1.client.dialog.EditInfo;

public class SweepElm extends CircuitElm {
    double maxV, maxF, minF, sweepTime, frequency;
    final int FLAG_LOG = 1;
    final int FLAG_BIDIR = 2;

    public SweepElm(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy);
        minF = 20;
        maxF = 4000;
        maxV = 5;
        sweepTime = .1;
        flags = FLAG_BIDIR;
        reset();
    }

    public SweepElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f, StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f);
        minF = parseDouble(st.nextToken());
        maxF = parseDouble(st.nextToken());
        maxV = parseDouble(st.nextToken());
        sweepTime = parseDouble(st.nextToken());
        reset();
        double[] saved = readSavedState(st, 3);
        if (saved != null) {
            frequency = saved[0];
            freqTime = saved[1];
            dir = saved[2] < 0 ? -1 : 1;
            continueSweep();
        }
    }

    int getDumpType() {
        return 170;
    }

    public int getPostCount() {
        return 1;
    }

    final int circleSize = 17;

    public String dump() {
        String line = dumpValues(super.dump(), minF, maxF, maxV, sweepTime);
        boolean started = freqTime != 0 || frequency != minF || dir != 1;
        return started ? dumpValues(line, frequency, freqTime, dir) : line;
    }

    @Override
    public double getHighestFrequency() {
        return Math.max(minF, maxF);
    }

    public void setPoints() {
        super.setPoints();
        Point p1 = geom().getPoint1();
        Point p2 = geom().getPoint2();
        Point lead1 = geom().getLead1();
        if (lead1 == p1) {
            lead1 = new Point();
            geom().setLead1(lead1);
        }
        double dn = getDn();
        if (dn != 0) {
            interpPoint(p1, p2, lead1, leadFraction(circleSize, dn));
        } else {
            lead1.x = p1.x;
            lead1.y = p1.y;
        }
    }

    /** [SP_AGA_03_13] the present frequency (live) beside the circle, when values are shown */
    @Override
    public void layoutTexts(TextLayout out, boolean highlighted) {
        if (displaySettings().showValues()) {
            int dx0 = getDx();
            int dy0 = getDy();
            if (dx0 == 0 || dy0 == 0)
                layoutValue(out, getShortUnitText(frequency, "Hz"), circleSize, 0, true);
        }
    }

    public void draw(Graphics g) {
        setBbox(geom().getPoint1(), geom().getPoint2(), circleSize);
        setVoltageColor(g, getNodeVoltage(0));
        drawThickLine(g, geom().getPoint1(), geom().getLead1());
        g.setColor(needsHighlight() ? selectColor() : neutralColor());
        setPowerColor(g, false);
        int xc = geom().getX2();
        int yc = geom().getY2();
        drawThickCircle(g, xc, yc, circleSize);
        int wl = 8;
        adjustBbox(xc - circleSize, yc - circleSize,
                xc + circleSize, yc + circleSize);
        int i;
        int xl = 10;

        // Keep generator icon static (no time-based animation).
        double w = 2;

        g.beginPath();
        g.setLineWidth(3.0);
        for (i = -xl; i <= xl; i++) {
            int yy = yc + (int) (.95 * Math.sin(i * PI * w / xl) * wl);
            if (i == -xl)
                g.moveTo(xc + i, yy);
            else
                g.lineTo(xc + i, yy);
        }
        g.stroke();
        g.setLineWidth(1.0);

        paintTexts(g).paint(0);

        drawPosts(g);
        curcount = updateDotCount(-current, curcount);
        if (circuitEditor().dragElm != this)
            drawDots(g, geom().getPoint1(), geom().getLead1(), curcount);
    }

    public void stamp() {
        simulator().stampVoltageSource(0, getNode(0), voltSource);
    }

    double fadd, fmul, freqTime, savedTimeStep;
    int dir = 1;

    void setParams() {
        if (frequency < minF || frequency > maxF) {
            frequency = minF;
            freqTime = 0;
            dir = 1;
        }
        setIncrements();
    }

    /**
     * Goes on from a loaded state. A sweep passes the end of its range by one increment before it
     * turns, so that much outside is a state as well; anything further away starts the sweep anew.
     */
    private void continueSweep() {
        setIncrements();
        double increment = Math.abs(fadd) + frequency * Math.max(fmul, 1 / fmul) - frequency;
        double excess = Math.max(minF - frequency, frequency - maxF);
        if (!(excess <= increment * 1.01))
            setParams();
    }

    private void setIncrements() {
        if ((flags & FLAG_LOG) == 0) {
            fadd = dir * simulator().timeStep * (maxF - minF) / sweepTime;
            fmul = 1;
        } else {
            fadd = 0;
            fmul = Math.pow(maxF / minF, dir * simulator().timeStep / sweepTime);
        }
        savedTimeStep = simulator().timeStep;
    }

    public void reset() {
        frequency = minF;
        freqTime = 0;
        dir = 1;
        setParams();
    }

    double v;

    // those of the last finished step
    private double startFrequency, startTime, startFadd, startFmul;
    private int startDir = 1;

    @Override
    public void stepFailed() {
        frequency = startFrequency;
        freqTime = startTime;
        fadd = startFadd;
        fmul = startFmul;
        dir = startDir;
    }

    public void startIteration() {
        if (isDcAnalysis()) {
            v = 0;
            return;
        }
        // has timestep been changed?
        if (simulator().timeStep != savedTimeStep)
            setIncrements();
        startFrequency = frequency;
        startTime = freqTime;
        startFadd = fadd;
        startFmul = fmul;
        startDir = dir;
        v = Math.sin(freqTime) * maxV;
        freqTime += frequency * 2 * PI * simulator().timeStep;
        frequency = frequency * fmul + fadd;
        if (frequency >= maxF && dir == 1) {
            if ((flags & FLAG_BIDIR) != 0) {
                fadd = -fadd;
                fmul = 1 / fmul;
                dir = -1;
            } else
                frequency = minF;
        }
        if (frequency <= minF && dir == -1) {
            fadd = -fadd;
            fmul = 1 / fmul;
            dir = 1;
        }
    }

    public void doStep() {
        simulator().updateVoltageSource(0, getNode(0), voltSource, v);
    }

    double getVoltageDiff() {
        return getNodeVoltage(0);
    }

    public int getVoltageSourceCount() {
        return 1;
    }

    @Override
    public boolean isIdealOutput(int n) {
        return true;
    }

    public boolean hasGroundConnection(int n1) {
        return true;
    }

    public void getInfo(String arr[]) {
        arr[0] = "sweep " + (((flags & FLAG_LOG) == 0) ? "(linear)" : "(log)");
        arr[1] = "I = " + getCurrentDText(getCurrent());
        arr[2] = "V = " + getVoltageText(getNodeVoltage(0));
        arr[3] = "f = " + getUnitText(frequency, "Hz");
        arr[4] = "range = " + getUnitText(minF, "Hz") + " .. " +
                getUnitText(maxF, "Hz");
        arr[5] = "time = " + getUnitText(sweepTime, "s");
    }

    public EditInfo getEditInfo(int n) {
        if (n == 0)
            return new EditInfo("Min Frequency (Hz)", minF, 0, 0);
        if (n == 1)
            return new EditInfo("Max Frequency (Hz)", maxF, 0, 0);
        if (n == 2)
            return new EditInfo("Sweep Time (s)", sweepTime, 0, 0);
        if (n == 3) {
            EditInfo ei = new EditInfo("", 0, -1, -1);
            ei.checkbox = new Checkbox("Logarithmic", (flags & FLAG_LOG) != 0);
            return ei;
        }
        if (n == 4)
            return new EditInfo("Max Voltage", maxV, 0, 0).setRmsFactor(Math.sqrt(.5));
        if (n == 5) {
            EditInfo ei = new EditInfo("", 0, -1, -1);
            ei.checkbox = new Checkbox("Bidirectional", (flags & FLAG_BIDIR) != 0);
            return ei;
        }
        return null;
    }

    public void setEditValue(int n, EditInfo ei) {
        double maxfreq = 1 / (8 * simulator().timeStep);
        if (n == 0) {
            minF = ei.value;
            if (minF > maxfreq)
                minF = maxfreq;
        }
        if (n == 1) {
            maxF = ei.value;
            if (maxF > maxfreq)
                maxF = maxfreq;
        }
        if (n == 2)
            sweepTime = ei.value;
        if (n == 3) {
            flags &= ~FLAG_LOG;
            if (ei.checkbox.getState())
                flags |= FLAG_LOG;
        }
        if (n == 4)
            maxV = ei.value;
        if (n == 5) {
            flags &= ~FLAG_BIDIR;
            if (ei.checkbox.getState())
                flags |= FLAG_BIDIR;
        }
        setParams();
    }

    public double getPower() {
        return -getVoltageDiff() * current;
    }

    @Override
    public String getJsonTypeName() {
        return "SweepGenerator";
    }

    @Override
    public java.util.Map<String, Object> getJsonProperties() {
        java.util.Map<String, Object> props = super.getJsonProperties();
        props.put("min_frequency", getJsonUnitText(minF, "Hz"));
        props.put("max_frequency", getJsonUnitText(maxF, "Hz"));
        props.put("max_voltage", getJsonUnitText(maxV, "V"));
        props.put("sweep_time", getJsonUnitText(sweepTime, "s"));
        props.put("logarithmic", (flags & FLAG_LOG) != 0);
        props.put("bidirectional", (flags & FLAG_BIDIR) != 0);
        return props;
    }

    @Override
    public void applyJsonProperties(java.util.Map<String, Object> properties) {
        super.applyJsonProperties(properties);
        minF = getJsonDouble(properties, "min_frequency", minF);
        maxF = getJsonDouble(properties, "max_frequency", maxF);
        maxV = getJsonDouble(properties, "max_voltage", maxV);
        sweepTime = getJsonDouble(properties, "sweep_time", sweepTime);
        // The booleans mirror FLAG_LOG / FLAG_BIDIR (also carried by _flags); keep both in sync.
        if (getJsonBoolean(properties, "logarithmic", (flags & FLAG_LOG) != 0))
            flags |= FLAG_LOG;
        else
            flags &= ~FLAG_LOG;
        if (getJsonBoolean(properties, "bidirectional", (flags & FLAG_BIDIR) != 0))
            flags |= FLAG_BIDIR;
        else
            flags &= ~FLAG_BIDIR;
        // Same as the text ctor: restart the sweep with the restored range.
        reset();
    }

    @Override
    public String[] getJsonPinNames() {
        return new String[] { "output" };
    }

    @Override
    public java.util.Map<String, Object> getJsonState() {
        java.util.Map<String, Object> state = super.getJsonState();
        state.put("frequency", frequency);
        state.put("freqTime", freqTime);
        state.put("dir", dir);
        state.put("v", v);
        return state;
    }

    @Override
    public void applyJsonState(java.util.Map<String, Object> state) {
        super.applyJsonState(state);
        if (state.containsKey("frequency"))
            frequency = ((Number) state.get("frequency")).doubleValue();
        if (state.containsKey("freqTime"))
            freqTime = ((Number) state.get("freqTime")).doubleValue();
        if (state.containsKey("dir"))
            dir = ((Number) state.get("dir")).intValue();
        if (state.containsKey("v"))
            v = ((Number) state.get("v")).doubleValue();
        continueSweep();
    }
}
