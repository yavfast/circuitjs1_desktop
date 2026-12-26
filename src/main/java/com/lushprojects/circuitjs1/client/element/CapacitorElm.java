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
import com.lushprojects.circuitjs1.client.CirSim;
import com.lushprojects.circuitjs1.client.CircuitSimulator;
import com.lushprojects.circuitjs1.client.Graphics;
import com.lushprojects.circuitjs1.client.Point;
import com.lushprojects.circuitjs1.client.StringTokenizer;
import com.lushprojects.circuitjs1.client.dialog.EditInfo;
import com.lushprojects.circuitjs1.client.util.Locale;

public class CapacitorElm extends CircuitElm {
    /** [SP_SIM_02_07] A capacitor at the DC operating point. */
    static final double DC_RESISTANCE = 1e10;


    public static final int FLAG_BACK_EULER = 2;
    public static final int FLAG_RESISTANCE = 4;

    public double capacitance;
    double compResistance;
    double voltDiff;
    double seriesResistance;
    double initialVoltage;
    int capNode2;
    Point[] plate1;
    Point[] plate2;

    // Capacitor-specific lead points (were previously inherited from CircuitElm).
    protected Point lead1;
    protected Point lead2;

    public CapacitorElm(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy);
        capacitance = 1e-5;
        initialVoltage = 1e-3;
        seriesResistance = 1e-3;
    }

    public CapacitorElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f, StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f);
        capacitance = parseDouble(st.nextToken());
        voltDiff = parseDouble(st.nextToken());
        initialVoltage = hasMoreValues(st) ? parseDouble(st.nextToken(), 1e-3) : 1e-3;
        if ((flags & FLAG_RESISTANCE) != 0) {
            seriesResistance = hasMoreValues(st) ? parseDouble(st.nextToken(), 1e-3) : 1e-3;
        }
        // a polarized capacitor has a parameter of its own before it
        if (getDumpType() == 'c')
            readLastCurrent(st);
    }

    /** [SP_ELC_02_06] The current of the last step, which trapezoidal integration needs beside the voltage. */
    void readLastCurrent(StringTokenizer st) {
        double[] saved = readSavedState(st, 1);
        if (saved != null)
            current = saved[0];
    }

    String dumpLastCurrent(String line) {
        return isTrapezoidal() && current != 0 && Double.isFinite(current) ? dumpValues(line, current) : line;
    }

    @Override
    public String getIdPrefix() {
        return "C";
    }

    boolean isTrapezoidal() {
        return (flags & FLAG_BACK_EULER) == 0;
    }

    public void reset() {
        super.reset();
        current = curcount = curSourceValue = 0;
        // put small charge on caps when reset to start oscillators
        voltDiff = initialVoltage;
    }

    public void shorted() {
        super.reset();
        voltDiff = current = curcount = curSourceValue = 0;
    }

    int getDumpType() {
        return 'c';
    }

    @Override
    protected int getDumpFlags() {
        // the dump always carries the series-resistance token
        return super.getDumpFlags() | FLAG_RESISTANCE;
    }

    public String dump() {
        return dumpLastCurrent(dumpParameters());
    }

    String dumpParameters() {
        flags = getDumpFlags();
        return dumpValues(super.dump(), capacitance, voltDiff, initialVoltage, seriesResistance);
    }

    // used for PolarCapacitorElm
    Point[] platePoints;

    public void setPoints() {
        super.setPoints();
        ElmGeometry geom = geom();
        Point point1 = geom.getPoint1();
        Point point2 = geom.getPoint2();
        double dn = getDn();
        double f = (dn / 2 - 4) / dn;
        // calc leads
        if (lead1 == null) lead1 = new Point();
        if (lead2 == null) lead2 = new Point();
        interpPoint(point1, point2, lead1, f);
        interpPoint(point1, point2, lead2, 1 - f);
        // calc plates
        plate1 = newPointArray(2);
        plate2 = newPointArray(2);
        interpPoint2(point1, point2, plate1[0], plate1[1], f, 12);
        interpPoint2(point1, point2, plate2[0], plate2[1], 1 - f, 12);
    }

    /** [SP_AGA_03_13] the capacitance beside the plates, when values are shown */
    @Override
    public void layoutTexts(TextLayout out, boolean highlighted) {
        if (displaySettings().showValues())
            layoutValue(out, getShortUnitText(capacitance, "F"), 12, 0, false);
    }

    public void draw(Graphics g) {
        ElmGeometry geom = geom();
        Point point1 = geom.getPoint1();
        Point point2 = geom.getPoint2();
        int hs = 12;
        setBbox(point1, point2, hs);

        // draw first lead and plate
        setVoltageColor(g, getNodeVoltage(0));
        drawThickLine(g, point1, lead1);
        setPowerColor(g, false);
        drawThickLine(g, plate1[0], plate1[1]);
        if (displaySettings().showPower()) {
            g.setColor(neutralColor());
        }

        // draw second lead and plate
        setVoltageColor(g, getNodeVoltage(1));
        drawThickLine(g, point2, lead2);
        setPowerColor(g, false);
        if (platePoints == null) {
            drawThickLine(g, plate2[0], plate2[1]);
        } else {
            for (int i = 0; i != platePoints.length - 1; i++)
                drawThickLine(g, platePoints[i], platePoints[i + 1]);
        }

        updateDotCount();
        if (circuitEditor().dragElm != this) {
            drawDots(g, point1, lead1, curcount);
            drawDots(g, point2, lead2, -curcount);
        }

        drawPosts(g);

        paintTexts(g).paint(0);
    }

    public void stamp() {
        CircuitSimulator simulator = simulator();
        // The capacitor model is between nodes 0 and capNode2.  For an
        // ideal capacitor, capNode2 is node 1.  If series resistance, capNode2 = 2
        // and we place a resistor between nodes 2 and 1.
        // 2 is an internal node, 0 and 1 are the capacitor terminals.
        capNode2 = (seriesResistance > 0) ? 2 : 1;
        if (seriesResistance > 0) {
            simulator.stampResistor(getNode(1), getNode(2), seriesResistance);
        }
        if (isDcAnalysis()) {
            // when finding DC operating point, the capacitor is open, with a resistance for the solution to exist
            simulator.stampResistor(getNode(0), getNode(capNode2), DC_RESISTANCE);
            curSourceValue = 0;
            return;
        }

        // capacitor companion model using trapezoidal approximation
        // (Norton equivalent) consists of a current source in
        // parallel with a resistor.  Trapezoidal is more accurate
        // than backward euler but can cause oscillatory behavior
        // if RC is small relative to the timestep.
        if (isTrapezoidal()) {
            compResistance = simulator.timeStep / (2 * capacitance);
        } else {
            compResistance = simulator.timeStep / capacitance;
        }
        simulator.stampResistor(getNode(0), getNode(capNode2), compResistance);
        simulator.stampRightSide(getNode(0));
        simulator.stampRightSide(getNode(capNode2));
    }

    public void startIteration() {
        if (isTrapezoidal()) {
            curSourceValue = -voltDiff / compResistance - current;
        } else {
            curSourceValue = -voltDiff / compResistance;
        }
    }

    public void stepFinished() {
        voltDiff = getNodeVoltage(0) - getNodeVoltage(capNode2);
        calculateCurrent();
    }

    public void setNodeVoltage(int n, double c) {
        // do not calculate current, that only gets done in stepFinished().  otherwise calculateCurrent() may get
        // called while stamping the circuit, which might discharge the cap (since we use that current to calculate
        // curSourceValue in startIteration)
        setNodeVoltageDirect(n, c);
    }

    void calculateCurrent() {
        double voltdiff = getNodeVoltage(0) - getNodeVoltage(capNode2);
        if (isDcAnalysis()) {
            current = voltdiff / DC_RESISTANCE;
            return;
        }
        // we check compResistance because this might get called
        // before stamp(), which sets compResistance, causing
        // infinite current
        if (compResistance > 0)
            current = voltdiff / compResistance + curSourceValue;
    }

    double curSourceValue;

    public void doStep() {
        if (isDcAnalysis()) {
            return;
        }
        simulator().stampCurrentSource(getNode(0), getNode(capNode2), curSourceValue);
    }

    public int getInternalNodeCount() {
        // Guard against null circuitDocument during construction
        if (circuitDocument == null) {
            return 0;  // Default to no internal nodes during construction
        }
        return (seriesResistance > 0) ? 1 : 0;
    }

    public void getInfo(String[] arr) {
        arr[0] = "capacitor";
        getBasicInfo(arr);
        arr[3] = "C = " + getUnitText(capacitance, "F");
        arr[4] = "P = " + getUnitText(getPower(), "W");
        //double v = getVoltageDiff();
        //arr[4] = "U = " + getUnitText(.5*capacitance*v*v, "J");
    }

    @Override
    public String getScopeText(int v) {
        return Locale.LS("capacitor") + ", " + getUnitText(capacitance, "F");
    }

    public EditInfo getEditInfo(int n) {
        switch (n) {
            case 0:
                return new EditInfo("Capacitance (F)", capacitance, 1e-6, 1e-3, "F");
            case 1:
                EditInfo ei = new EditInfo("", 0, -1, -1);
                ei.checkbox = new Checkbox("Trapezoidal Approximation", isTrapezoidal());
                return ei;
            case 2:
                return new EditInfo("Initial Voltage (on Reset)", initialVoltage, -1, -1, "V");
            case 3:
                return new EditInfo("Series Resistance (0 = infinite)", seriesResistance, 0, 0, "Ω");
        }
        // if you add more things here, check PolarCapacitorElm
        return null;
    }

    public void setEditValue(int n, EditInfo ei) {
        switch (n) {
            case 0:
                capacitance = (ei.value > 0) ? ei.value : 1e-12;
                break;
            case 1:
                if (ei.checkbox.getState()) {
                    flags &= ~FLAG_BACK_EULER;
                } else {
                    flags |= FLAG_BACK_EULER;
                }
                break;
            case 2:
                initialVoltage = ei.value;
                break;
            case 3:
                seriesResistance = ei.value;
                break;
        }
    }

    public int getShortcut() {
        return 'c';
    }

    public double getCapacitance() {
        return capacitance;
    }

    public double getSeriesResistance() {
        return seriesResistance;
    }

    public void setCapacitance(double c) {
        capacitance = c;
    }

    public void setSeriesResistance(double c) {
        seriesResistance = c;
    }

    public boolean isIdealCapacitor() {
        return (seriesResistance == 0);
    }

    @Override
    public java.util.Map<String, Object> getJsonProperties() {
        java.util.Map<String, Object> props = super.getJsonProperties();
        props.put("capacitance", getJsonUnitText(capacitance, "F"));
        if (initialVoltage != 1e-3) {
            props.put("initial_voltage", getJsonUnitText(initialVoltage, "V"));
        }
        if (seriesResistance > 0) {
            props.put("series_resistance", getJsonUnitText(seriesResistance, "Ohm"));
        }
        if (!isTrapezoidal()) {
            props.put("back_euler", true);
        }
        return props;
    }

    // [SP_AGA_03_03] keys getJsonProperties() writes only when they differ from these defaults
    @Override
    public java.util.Map<String, Object> getJsonConditionalProperties() {
        java.util.Map<String, Object> props = super.getJsonConditionalProperties();
        props.put("initial_voltage", getJsonUnitText(1e-3, "V"));
        props.put("series_resistance", getJsonUnitText(0, "Ohm"));
        props.put("back_euler", false);
        return props;
    }

    @Override
    public boolean setPropertyValue(String property, double value) {
        switch (property) {
            case "capacitance":
                capacitance = value;
                return true;
            case "initial_voltage":
                initialVoltage = value;
                return true;
            case "series_resistance":
                seriesResistance = value;
                if (seriesResistance > 0) {
                    flags |= FLAG_RESISTANCE;
                } else {
                    flags &= ~FLAG_RESISTANCE;
                }
                return true;
            default:
                return super.setPropertyValue(property, value);
        }
    }

    @Override
    public void applyJsonProperties(java.util.Map<String, Object> properties) {
        super.applyJsonProperties(properties);
        capacitance = getJsonDouble(properties, "capacitance", 1e-5);
        initialVoltage = getJsonDouble(properties, "initial_voltage", 1e-3);
        // Default to 0 if not specified (no series resistance)
        seriesResistance = getJsonDouble(properties, "series_resistance", 0);
        applyJsonFlagProperty(properties, "back_euler", FLAG_BACK_EULER);
        if (seriesResistance > 0) {
            flags |= FLAG_RESISTANCE;
        }
    }

    @Override
    public java.util.Map<String, Object> getJsonState() {
        java.util.Map<String, Object> state = super.getJsonState();
        if (state == null) {
            state = new java.util.LinkedHashMap<>();
        }
        // Export the voltage difference (charge state)
        if (Double.isFinite(voltDiff)) {
            state.put("voltage_diff", voltDiff);
        }
        if (isTrapezoidal() && Double.isFinite(current)) {
            state.put("current", current);
        }
        return state;
    }

    @Override
    public void applyJsonState(java.util.Map<String, Object> state) {
        super.applyJsonState(state);
        if (state != null) {
            voltDiff = getJsonDouble(state, "voltage_diff", initialVoltage);
            current = getJsonDouble(state, "current", 0);
        }
    }

    @Override
    boolean writeSpice(SpiceSheet sheet) {
        String end = sheet.behindResistor(sheet.net(1), seriesResistance);
        sheet.line(sheet.name("C"), sheet.net(0), end, SpiceSheet.value(capacitance), "IC=" + SpiceSheet.value(initialVoltage));
        return true;
    }

    @Override
    public boolean passesDirectCurrent(int a, int b) {
        return false;
    }
}
