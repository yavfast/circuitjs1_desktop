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

import com.lushprojects.circuitjs1.client.Choice;
import com.lushprojects.circuitjs1.client.Font;
import com.lushprojects.circuitjs1.client.Graphics;
import com.lushprojects.circuitjs1.client.Point;
import com.lushprojects.circuitjs1.client.StringTokenizer;
import com.lushprojects.circuitjs1.client.dialog.EditInfo;
import com.lushprojects.circuitjs1.client.element.waveform.Waveform;
import com.lushprojects.circuitjs1.client.util.Locale;

import java.util.Map;

public class VoltageElm extends CircuitElm {
    public int waveform;
    public Waveform waveformInstance;
    /** [SP_ESRC_02_08] In series with the ideal source, which then drives an inner node; 0 = ideal. */
    double internalResistance;

    static final double defaultPulseDuty = 1 / PI_2;
    /** No waveform has this row: a slider of one of its values does not become one of the resistance. */
    private static final int INTERNAL_RESISTANCE_ROW = 7;

    VoltageElm(CircuitDocument circuitDocument, int xx, int yy, int wf) {
        super(circuitDocument, xx, yy);
        waveform = wf;
        createWaveformInstance();
        reset();
    }

    public static VoltageElm createWithWaveform(CircuitDocument circuitDocument, int x, int y, int wf) {
        return new VoltageElm(circuitDocument, x, y, wf);
    }

    public VoltageElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f,
                      StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f);
        waveform = Waveform.WF_DC;
        try {
            waveform = parseInt(st.nextToken());
            createWaveformInstance();
            waveformInstance.frequency = parseDouble(st.nextToken());
            waveformInstance.maxVoltage = parseDouble(st.nextToken());
            waveformInstance.bias = parseDouble(st.nextToken());
            waveformInstance.phaseShift = parseDouble(st.nextToken());
            waveformInstance.dutyCycle = parseDouble(st.nextToken());
            if (hasSourceParams() && st.hasMoreTokens()) {
                waveformInstance.setRiseTime(parseDouble(st.nextToken()));
                setInternalResistance(parseDouble(st.nextToken()));
            }
        } catch (Exception e) {
            createWaveformInstance();
        }
        if ((flags & Waveform.FLAG_COS) != 0) {
            flags &= ~Waveform.FLAG_COS;
            waveformInstance.phaseShift = PI / 2;
        }

        // old circuit files have the wrong duty cycle for pulse waveforms (wasn't configurable in the past)
        if ((flags & Waveform.FLAG_PULSE_DUTY) == 0 && waveformInstance.isPulse()) {
            waveformInstance.dutyCycle = defaultPulseDuty;
        }

        reset();
    }

    @Override
    public String getIdPrefix() {
        return "V";
    }

    int getDumpType() {
        return 'v';
    }

    @Override
    protected int getDumpFlags() {
        // set flag so we know if duty cycle is correct for pulse waveforms
        int f = super.getDumpFlags();
        return waveformInstance.isPulse() ? f | Waveform.FLAG_PULSE_DUTY : f & ~Waveform.FLAG_PULSE_DUTY;
    }

    public String dump() {
        flags = getDumpFlags();

        String line = dumpValues(dumpTypeToken(), getX(), getY(), getX2(), getY2(), flags, waveform, waveformInstance.frequency, waveformInstance.maxVoltage, waveformInstance.bias, waveformInstance.phaseShift, waveformInstance.dutyCycle);
        // VarRailElm adds text at the end
        double riseTime = waveformInstance.hasEdges() ? waveformInstance.riseTime : 0;
        return riseTime > 0 || internalResistance > 0 ? dumpValues(line, riseTime, internalResistance) : line;
    }

    /**
     * [SP_ESRC_02_08] Whether the element has an internal resistance and a rise time. Not the classes with fields
     * of their own at the end of the text line, and not those that only look like a source.
     */
    boolean hasSourceParams() {
        return true;
    }

    private void setInternalResistance(double resistance) {
        internalResistance = resistance > 0 && !Double.isInfinite(resistance) ? resistance : 0;
        allocNodes();
    }

    @Override
    public int getInternalNodeCount() {
        return internalResistance > 0 ? 1 : 0;
    }

    /** @return true when nothing lies between the terminals and the ideal source */
    public boolean isIdealSource() {
        return internalResistance == 0;
    }

    /** The node the ideal source drives: the last terminal, or the inner node before the internal resistance. */
    public int getSourceNode() {
        return getNode(getPostCount() - (isIdealSource() ? 1 : 0));
    }

    private void stampInternalResistance() {
        if (!isIdealSource())
            simulator().stampResistor(getSourceNode(), getNode(getPostCount() - 1), internalResistance);
    }

    public void reset() {
        if (waveformInstance != null) {
            waveformInstance.freqTimeZero = 0;
        }
        curcount = 0;
        current = 0;
    }

    @Override
    public double[] getUnsavedState() {
        return new double[] { waveformInstance.freqTimeZero, waveformInstance.noiseValue };
    }

    @Override
    public void setUnsavedState(double[] values) {
        waveformInstance.freqTimeZero = values[0];
        waveformInstance.noiseValue = values[1];
    }

    /** The waveform of a class that has only one; a short line of an old file does not name it. */
    void setOnlyWaveform(int wf) {
        waveform = wf;
        createWaveformInstance();
    }

    void createWaveformInstance() {
        waveformInstance = Waveform.create(waveform, waveformInstance);
        // Normalize invalid/legacy values so waveform and instance stay in sync.
        waveform = waveformInstance.getType();
    }

    int getVoltageSource() {
        return voltSource;
    }

    public void stamp() {
        stampSource();
        stampInternalResistance();
    }

    void stampSource() {
        waveformInstance.stamp(this);
    }

    public void doStep() {
        waveformInstance.doStep(this);
    }

    public void stepFinished() {
        waveformInstance.stepFinished(this);
    }

    public double getVoltage() {
        return waveformInstance.getVoltage(this);
    }

    static final int CIRCLE_SIZE = 17;

    public void setPoints() {
        super.setPoints();
        calcLeads(waveformInstance.usesShortLeads() ? 8 : CIRCLE_SIZE * 2);
    }

    public void draw(Graphics g) {
        ElmGeometry geom = geom();
        Point point1 = geom.getPoint1();
        Point point2 = geom.getPoint2();
        Point lead1 = geom.getLead1();
        Point lead2 = geom.getLead2();
        setBbox(getX(), getY(), getX2(), getY2());
        draw2Leads(g);
        PaintingTextLayout t = paintTexts(g);
        if (waveformInstance.isDC()) {
            setVoltageColor(g, getNodeVoltage(0));
            setPowerColor(g, false);
            interpPoint2(lead1, lead2, ps1, ps2, 0, 10);
            drawThickLine(g, ps1, ps2);
            setVoltageColor(g, getNodeVoltage(1));
            setPowerColor(g, false);
            int hs = 16;
            setBbox(point1, point2, hs);
            interpPoint2(lead1, lead2, ps1, ps2, 1, hs);
            drawThickLine(g, ps1, ps2);
            t.paint(0);
        } else {
            setBbox(point1, point2, CIRCLE_SIZE);
            interpPoint(lead1, lead2, ps1, .5);
            drawWaveform(g, ps1, t, 1);
            g.setColor(foregroundColor());
            t.paint(2);
        }
        updateDotCount();
        if (circuitEditor().dragElm != this) {
            if (waveformInstance.isDC()) {
                drawDots(g, point1, point2, curcount);
            } else {
                drawDots(g, point1, lead1, curcount);
                drawDots(g, point2, lead2, -curcount);
            }
        }
        drawPosts(g);
    }

    /**
     * [SP_AGA_03_13] DC: the voltage beside the plates (group 0, when values are shown). Other
     * waveforms: the frequency beside the circle (group 1, when values are shown) and the polarity
     * mark "+" (or "*" without a positive offset) beside the circle (group 2), painted between the
     * waveform and the dots.
     */
    @Override
    public void layoutTexts(TextLayout out, boolean highlighted) {
        if (waveformInstance.isDC()) {
            if (displaySettings().showValues())
                layoutValue(out, getVoltageText(getVoltage()), 16, 0, false);
            return;
        }
        layoutWaveformValue(out, 1);
        String inds;
        if (waveformInstance.bias > 0 || (waveformInstance.bias == 0 && waveformInstance.isPulse())) {
            inds = "+";
        } else {
            inds = "*";
        }
        Font f = unitsFont();
        Point plusPoint = new Point();
        double dn = getDn();
        int dsign = getDsign();
        interpPoint(geom().getPoint1(), geom().getPoint2(), plusPoint, (dn / 2 + CIRCLE_SIZE + 4) / dn, 10 * dsign);
        plusPoint.y += 4;
        int w = (int) out.measureWidth(inds, f);
        out.add(new TextPlacement(inds, f, plusPoint.x - w / 2, plusPoint.y).group(2));
    }

    /** [SP_AGA_03_13] the frequency beside the waveform circle, when values are shown */
    void layoutWaveformValue(TextLayout out, int group) {
        if (displaySettings().showValues() && waveformInstance.showFrequency()) {
            String s = getShortUnitText(waveformInstance.frequency, "Hz");
            int _dx = getDx();
            int _dy = getDy();
            if (_dx == 0 || _dy == 0) {
                layoutValue(out, s, CIRCLE_SIZE, group, false);
            }
        }
    }

    /** Draws the waveform circle and symbol at {@code center}, then paints the text group {@code group}. */
    public void drawWaveform(Graphics g, Point center, PaintingTextLayout t, int group) {
        g.setColor(needsHighlight() ? selectColor() : neutralColor());
        setPowerColor(g, false);
        int xc = center.x;
        int yc = center.y;
        if (waveformInstance.hasCircle()) {
            drawThickCircle(g, xc, yc, CIRCLE_SIZE);
        }
        adjustBbox(xc - CIRCLE_SIZE, yc - CIRCLE_SIZE, xc + CIRCLE_SIZE, yc + CIRCLE_SIZE);
        waveformInstance.draw(g, center, this);
        t.paint(group);
    }

    public int getVoltageSourceCount() {
        return 1;
    }

    public double getPower() {
        return -getVoltageDiff() * current;
    }

    double getVoltageDiff() {
        return getNodeVoltage(1) - getNodeVoltage(0);
    }

    public void getInfo(String[] arr) {
        arr[1] = "I = " + getCurrentText(getCurrent());
        arr[2] = ((this instanceof RailElm) ? "V = " : "Vd = ") + getVoltageText(getVoltageDiff());
        waveformInstance.getInfo(this, arr, 3);
        int i = 3;
        while (i < arr.length && arr[i] != null) i++;
        if (i < arr.length)
            arr[i++] = "P = " + getUnitText(getPower(), "W");
        if (i < arr.length && !isIdealSource())
            arr[i] = "Ri = " + getUnitText(internalResistance, Locale.ohmString);
    }

    public EditInfo getEditInfo(int n) {
        if (n == 1) {
            EditInfo ei = new EditInfo("Waveform", waveform, -1, -1);
            ei.choice = new Choice();
            ei.choice.add("D/C");
            ei.choice.add("A/C");
            ei.choice.add("Square Wave");
            ei.choice.add("Triangle");
            ei.choice.add("Sawtooth");
            ei.choice.add("Pulse");
            ei.choice.add("Noise");
            ei.choice.add("Variable");
            ei.choice.select(waveform);
            return ei;
        }
        if (n == INTERNAL_RESISTANCE_ROW && hasSourceParams())
            return new EditInfo("Internal Resistance (ohms)", internalResistance, 0, 0);
        return waveformInstance.getEditInfo(this, n);
    }

    /** The internal resistance follows the rows of the waveform, however many there are. */
    @Override
    public int getRowAfter(int n) {
        return n < INTERNAL_RESISTANCE_ROW && getEditInfo(n + 1) == null ? INTERNAL_RESISTANCE_ROW : n + 1;
    }

    public void setEditValue(int n, EditInfo ei) {
        if (n == 1) {
            int oldWaveform = waveform;
            Waveform oldInstance = waveformInstance;

            waveform = ei.choice.getSelectedIndex();
            if (waveform != oldWaveform) {
                ei.newDialog = true;
            }

            createWaveformInstance();

            // Waveform-specific defaults based on trait changes.
            if (waveformInstance.isDC() && (oldInstance == null || !oldInstance.isDC())) {
                waveformInstance.bias = 0;
            }

            // change duty cycle if we're changing to or from pulse
            if (waveformInstance.isPulse() && (oldInstance == null || !oldInstance.isPulse())) {
                waveformInstance.dutyCycle = defaultPulseDuty;
            } else if (oldInstance != null && oldInstance.isPulse() && !waveformInstance.isPulse()) {
                waveformInstance.dutyCycle = .5;
            }

            setPoints();
            return;
        }
        if (n == INTERNAL_RESISTANCE_ROW && hasSourceParams())
            setInternalResistance(ei.value);
        else
            waveformInstance.setEditValue(this, n, ei);
    }

    @Override
    public String getJsonTypeName() {
        return waveformInstance.getJsonTypeName();
    }

    @Override
    public Map<String, Object> getJsonProperties() {
        Map<String, Object> props = super.getJsonProperties();
        waveformInstance.getJsonProperties(this, props);
        if (!isIdealSource())
            props.put("internal_resistance", getJsonUnitText(internalResistance, "Ohm"));
        return props;
    }

    // [SP_AGA_03_03] the waveform writes some keys only when they differ from its defaults
    @Override
    public Map<String, Object> getJsonConditionalProperties() {
        Map<String, Object> props = super.getJsonConditionalProperties();
        waveformInstance.getJsonConditionalProperties(props);
        if (hasSourceParams())
            props.put("internal_resistance", getJsonUnitText(0, "Ohm"));
        return props;
    }

    // [SP_AGA_DEC_06] the solver drives post 1 `voltage` above post 0 (V(post 1) - V(post 0) = v)
    @Override
    public String[] getJsonPinNames() {
        return new String[] { "minus", "plus" };
    }

    // [SP_AGA_DEC_06] JSON 2.0 names, with the post each one placed
    private static final java.util.Map<String, Integer> LEGACY_PIN_ALIASES =
            jsonPinAliasMap("positive", "negative");

    @Override
    public java.util.Map<String, Integer> getJsonPinAliases() {
        return LEGACY_PIN_ALIASES;
    }

    @Override
    public void applyJsonProperties(java.util.Map<String, Object> properties) {
        super.applyJsonProperties(properties);
        waveformInstance.applyJsonProperties(this, properties);
        if (hasSourceParams())
            setInternalResistance(getJsonDouble(properties, "internal_resistance", 0));
    }

    @Override
    boolean writeSpice(SpiceSheet sheet) {
        return writeSpiceSource(sheet, sheet.net(1), sheet.net(0));
    }

    boolean writeSpiceSource(SpiceSheet sheet, String plus, String minus) {
        String wave = waveformInstance.getSpice(this);
        if (wave == null) {
            return false;
        }
        sheet.source(sheet.behindResistor(plus, internalResistance), minus, wave);
        return true;
    }

    /** @return true when SPICE has the waveform */
    boolean hasSpiceWave() {
        return waveformInstance.getSpice(this) != null;
    }

    /** The frequency of a wave that repeats, else 0. */
    double getSpiceFrequency() {
        return waveformInstance.isDC() || waveformInstance.getSpice(this) == null || !waveformInstance.showFrequency() ? 0
                : Math.abs(waveformInstance.frequency);
    }

    @Override
    public double getHighestFrequency() {
        return waveformInstance.isDC() || !waveformInstance.showFrequency() ? 0 : Math.abs(waveformInstance.frequency);
    }
}
