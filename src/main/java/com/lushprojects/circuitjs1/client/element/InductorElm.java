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
import com.lushprojects.circuitjs1.client.StringTokenizer;
import com.lushprojects.circuitjs1.client.dialog.EditInfo;

public class InductorElm extends CircuitElm {
    Inductor ind;
    public double inductance;
    double initialCurrent;
    /** [SP_EMG_02_05] the current that halves the inductance, 0 for a coil without saturation */
    private double saturationCurrent;
    private double seriesResistance;
    private final CoilMemory coilMemory = new CoilMemory();

    public InductorElm(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy);
        ind = new Inductor(simulator());
        inductance = 1;
        ind.setup(inductance, current, flags);
    }

    public InductorElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f,
            StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f);
        ind = new Inductor(simulator());
        inductance = parseDouble(st.nextToken());
        current = parseDouble(st.nextToken());
        if (hasMoreValues(st)) {
            initialCurrent = parseDouble(st.nextToken());
        }
        coilMemory.read(st, 1);
        if (hasMoreValues(st))
            saturationCurrent = SaturableCore.readLimit(parseDouble(st.nextToken(), 0));
        if (hasMoreValues(st))
            setSeriesResistance(parseDouble(st.nextToken(), 0));
        setupCoil();
    }

    private void setupCoil() {
        ind.setSaturationCurrent(saturationCurrent);
        ind.setup(inductance, current, flags);
    }

    @Override
    public String getIdPrefix() {
        return "L";
    }

    int getDumpType() {
        return 'l';
    }

    public String dump() {
        String line = dumpValues(super.dump(), inductance, current, initialCurrent);
        double[] last = lastVoltages();
        // the voltage of the coil holds its place before the two values that older files do not have
        if (saturationCurrent > 0 || seriesResistance > 0)
            return dumpValues(line, ind.isTrapezoidal() && CoilMemory.areKnown(last) ? last[0] : 0, saturationCurrent,
                    seriesResistance);
        return ind.isTrapezoidal() && CoilMemory.areKnown(last) ? line + CoilMemory.dump(last) : line;
    }

    private double[] lastVoltages() {
        return coilMemory.orElse(new double[] { getCoilVoltage() });
    }

    /** The end of the coil: the second pin, or the inner node before the series resistance. */
    private int coilEnd() {
        return seriesResistance > 0 ? 2 : 1;
    }

    private double getCoilVoltage() {
        return getNodeVoltage(0) - getNodeVoltage(coilEnd());
    }

    @Override
    public int getInternalNodeCount() {
        return seriesResistance > 0 ? 1 : 0;
    }

    /** The coil keeps its voltage: the next step starts from it. */
    private void setSeriesResistance(double r) {
        double coilVoltage = getCoilVoltage();
        seriesResistance = r > 0 ? r : 0;
        allocNodes();
        if (seriesResistance > 0)
            setNodeVoltageDirect(2, getNodeVoltage(0) - coilVoltage);
    }

    public void setPoints() {
        super.setPoints();
        calcLeads(32);
    }

    /** [SP_AGA_03_13] the inductance beside the coil, when values are shown */
    @Override
    public void layoutTexts(TextLayout out, boolean highlighted) {
        if (displaySettings().showValues())
            layoutValue(out, getShortUnitText(inductance, "H"), 8, 0, false);
    }

    public void draw(Graphics g) {
        double v1 = getNodeVoltage(0);
        double v2 = getNodeVoltage(1);
        int hs = 8;
        setBbox(geom().getPoint1(), geom().getPoint2(), hs);
        draw2Leads(g);
        setPowerColor(g, false);
        drawCoil(g, 8, geom().getLead1(), geom().getLead2(), v1, v2);
        paintTexts(g).paint(0);
        doDots(g);
        drawPosts(g);
    }

    public void reset() {
        setNodeVoltageDirect(0, 0);
        setNodeVoltageDirect(1, 0);
        if (seriesResistance > 0)
            setNodeVoltageDirect(2, 0);
        curcount = 0;
        current = initialCurrent;
        ind.resetTo(initialCurrent);
        coilMemory.restart();
    }

    public void stamp() {
        ind.stamp(getNode(0), getNode(coilEnd()));
        if (seriesResistance > 0)
            simulator().stampResistor(getNode(2), getNode(1), seriesResistance);
    }

    public void startIteration() {
        ind.startIteration(lastVoltages()[0]);
    }

    @Override
    public void stepFinished() {
        coilMemory.stepFinished();
    }

    @Override
    public void stepFailed() {
        current = ind.stepFailed();
    }

    public boolean nonLinear() {
        return ind.nonLinear();
    }

    void calculateCurrent() {
        current = ind.calculateCurrent(getCoilVoltage());
    }

    public void doStep() {
        ind.doStep(getCoilVoltage());
    }

    public void getInfo(String[] arr) {
        arr[0] = "inductor";
        getBasicInfo(arr);
        arr[3] = "L = " + getUnitText(inductance, "H");
        arr[4] = "P = " + getUnitText(getPower(), "W");
        int i = 5;
        if (seriesResistance > 0)
            arr[i++] = "Rs = " + getUnitText(seriesResistance, "Ohm");
        if (saturationCurrent > 0) {
            arr[i++] = "Isat = " + getCurrentText(saturationCurrent);
            arr[i++] = "L(I) = " + getUnitText(ind.getPresentInductance(), "H");
        }
    }

    public EditInfo getEditInfo(int n) {
        if (n == 0)
            return new EditInfo("Inductance (H)", inductance, 1e-2, 10, "H");
        if (n == 1) {
            EditInfo ei = new EditInfo("", 0, -1, -1);
            ei.checkbox = new Checkbox("Trapezoidal Approximation",
                    ind.isTrapezoidal());
            return ei;
        }
        if (n == 2)
            return new EditInfo("Initial Current (on Reset) (A)", initialCurrent, -1, -1, "A");
        if (n == 3)
            return new EditInfo("Saturation Current (A) (0 = none)", saturationCurrent, 0, 0, "A");
        if (n == 4)
            return new EditInfo("Series Resistance", seriesResistance, 0, 0, "Ω");
        return null;
    }

    public void setEditValue(int n, EditInfo ei) {
        if (n == 0 && ei.value > 0)
            inductance = ei.value;
        if (n == 1) {
            if (ei.checkbox.getState())
                flags &= ~Inductor.FLAG_BACK_EULER;
            else
                flags |= Inductor.FLAG_BACK_EULER;
        }
        if (n == 2)
            initialCurrent = ei.value;
        if (n == 3 && ei.value >= 0)
            saturationCurrent = ei.value;
        if (n == 4 && ei.value >= 0)
            setSeriesResistance(ei.value);
        setupCoil();
    }

    public int getShortcut() {
        return 'L';
    }

    public double getInductance() {
        return inductance;
    }

    void setInductance(double l) {
        inductance = l;
        setupCoil();
    }

    @Override
    public void setCircuitDocument(com.lushprojects.circuitjs1.client.CircuitDocument circuitDocument) {
        super.setCircuitDocument(circuitDocument);
        ind.setSimulator(circuitDocument.simulator);
    }

    @Override
    public java.util.Map<String, Object> getJsonProperties() {
        java.util.Map<String, Object> props = super.getJsonProperties();
        props.put("inductance", getJsonUnitText(inductance, "H"));
        if (initialCurrent != 0) {
            props.put("initial_current", getJsonUnitText(initialCurrent, "A"));
        }
        if (saturationCurrent > 0) {
            props.put("saturation_current", getJsonUnitText(saturationCurrent, "A"));
        }
        if (seriesResistance > 0) {
            props.put("series_resistance", getJsonUnitText(seriesResistance, "Ohm"));
        }
        if (!ind.isTrapezoidal()) {
            props.put("back_euler", true);
        }
        return props;
    }

    // [SP_AGA_03_03] keys getJsonProperties() writes only when they differ from these defaults
    @Override
    public java.util.Map<String, Object> getJsonConditionalProperties() {
        java.util.Map<String, Object> props = super.getJsonConditionalProperties();
        props.put("initial_current", getJsonUnitText(0, "A"));
        props.put("saturation_current", getJsonUnitText(0, "A"));
        props.put("series_resistance", getJsonUnitText(0, "Ohm"));
        props.put("back_euler", false);
        return props;
    }

    @Override
    public void applyJsonProperties(java.util.Map<String, Object> properties) {
        super.applyJsonProperties(properties);
        inductance = getJsonDouble(properties, "inductance", 1e-3);
        initialCurrent = getJsonDouble(properties, "initial_current", 0);
        saturationCurrent = SaturableCore.readLimit(getJsonDouble(properties, "saturation_current", 0));
        setSeriesResistance(getJsonDouble(properties, "series_resistance", 0));
        applyJsonFlagProperty(properties, "back_euler", Inductor.FLAG_BACK_EULER);
        setupCoil();
    }

    @Override
    public java.util.Map<String, Object> getJsonState() {
        java.util.Map<String, Object> state = super.getJsonState();
        if (state == null) {
            state = new java.util.LinkedHashMap<>();
        }
        // Export the current through inductor (flux state)
        if (Double.isFinite(current)) {
            state.put("current", current);
        }
        if (ind.isTrapezoidal())
            CoilMemory.addJsonState(state, lastVoltages());
        return state;
    }

    @Override
    public void applyJsonState(java.util.Map<String, Object> state) {
        super.applyJsonState(state);
        if (state != null) {
            current = getJsonDouble(state, "current", initialCurrent);
            ind.resetTo(current);
            // the pins of the state have the voltage, also in a file without the list
            coilMemory.applyJsonState(state, new double[] {
                    getNodeVoltage(0) - getNodeVoltage(1) - current * seriesResistance });
        }
    }

    @Override
    boolean writeSpice(SpiceSheet sheet) {
        if (saturationCurrent > 0) {
            sheet.noteSimplified("its core does not saturate");
        }
        String end = sheet.behindResistor(sheet.net(1), seriesResistance);
        sheet.line(sheet.name("L"), sheet.net(0), end, SpiceSheet.value(inductance), "IC=" + SpiceSheet.value(initialCurrent));
        return true;
    }
}
