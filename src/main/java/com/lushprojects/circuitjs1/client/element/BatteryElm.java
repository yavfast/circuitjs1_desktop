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

import com.google.gwt.user.client.ui.TextArea;
import com.lushprojects.circuitjs1.client.Choice;
import com.lushprojects.circuitjs1.client.CircuitDocument;
import com.lushprojects.circuitjs1.client.CircuitSimulator;
import com.lushprojects.circuitjs1.client.Graphics;
import com.lushprojects.circuitjs1.client.Point;
import com.lushprojects.circuitjs1.client.StringTokenizer;
import com.lushprojects.circuitjs1.client.dialog.EditInfo;
import com.lushprojects.circuitjs1.client.util.Locale;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * [SP_ESRC_02_10] A battery that discharges: a source whose voltage follows the charge left, in series with R0 and
 * with R1 beside C1, which gives the slow part of the voltage drop.
 */
public class BatteryElm extends CircuitElm {
    private static final int CUSTOM = -1, LITHIUM = 1;
    private static final String CUSTOM_KEY = "custom";
    /** The number of a chemistry in the text format is its place here. */
    private static final Chemistry[] CHEMISTRIES = {
            new Chemistry("alkaline", "Alkaline 1.5V", "0=0.8 10=0.95 20=1.05 40=1.18 60=1.28 80=1.38 90=1.43 100=1.55",
                    2.5, .15, .25, 1500),
            new Chemistry("li_ion", "Lithium-Ion", "0=3 5=3.3 10=3.45 20=3.55 30=3.62 40=3.68 50=3.73 60=3.79 70=3.87 80=3.97 90=4.08 95=4.15 100=4.2",
                    3, .025, .02, 2000),
            new Chemistry("nimh", "NiMH 1.2V", "0=1 10=1.15 20=1.2 50=1.25 80=1.3 90=1.33 100=1.4", 2, .03, .04, 1800),
            new Chemistry("nicd", "NiCd 1.2V", "0=1 10=1.15 20=1.2 50=1.22 80=1.25 90=1.28 100=1.35", 1, .02, .025, 1200),
            new Chemistry("lead_acid", "Lead-Acid", "0=1.75 10=1.9 20=1.95 50=2.05 80=2.1 90=2.12 100=2.15",
                    10, .008, .012, 5000),
    };
    /** The voltage of an empty battery falls to zero while this part of its capacity is drawn on top. */
    private static final double RESERVE = .1;
    private static final double MIN_RESISTANCE = 1e-6;
    private static final int MAX_CELLS = 1000;
    private static final double CHARGE_ERROR = 1e-9;
    private static final int PLATE = 16, SMALL_PLATE = 10;

    /** What is typical for one cell of a kind. */
    private static final class Chemistry {
        final String key, name, table;
        final double capacity, r0, r1, c1;

        Chemistry(String key, String name, String table, double capacity, double r0, double r1, double c1) {
            this.key = key;
            this.name = name;
            this.table = table;
            this.capacity = capacity;
            this.r0 = r0;
            this.r1 = r1;
            this.c1 = c1;
        }
    }

    private int chemistry = LITHIUM;
    /** In ampere hours. */
    private double capacity;
    private int cells = 1;
    /** Of one cell: resistance that acts at once, and the one that acts with the time constant r1 * c1. */
    private double r0, r1, c1;
    /** Parts of the capacity: after a reset, and now; the latter goes down to -RESERVE. */
    private double initialCharge = 1, charge = 1;
    /** Percents of the charge, rising, and the voltage of a cell at each. */
    private double[] tableCharge, tableVoltage;
    /** The same by parts of the capacity from -RESERVE to 1, with the fall to zero of an empty battery. */
    private double[] curveCharge, curveVoltage;

    /** The voltage of the battery's C1, against the source while it discharges. */
    private double slowDrop;
    /** What the last stamp made of R1 and C1: their conductance, and the part of it that is C1. */
    private double slowConductance, capacitorConductance;
    /** The charge moves so far in a step that the voltage has to be that of its end. */
    private boolean fast;
    /** While {@link #fast}: the piece of the curve taken for the end of this step, one more on both sides of them. */
    private int piece;
    private boolean firstIteration;
    /** How often the piece was changed in this step: a table that rises and falls may have no end of it. */
    private int pieceChanges;

    public BatteryElm(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy);
        setChemistry(LITHIUM);
    }

    public BatteryElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f, StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f);
        int kind = (int) next(st, LITHIUM);
        setChemistry(kind);
        setCapacity(next(st, capacity));
        setInitialCharge(next(st, 1));
        setCells(next(st, 1));
        setResistances(next(st, r0), next(st, r1));
        setSlowCapacitance(next(st, c1));
        setCharge(next(st, initialCharge));
        setSlowDrop(next(st, 0));
        if (kind == CUSTOM && st.hasMoreTokens()) {
            StringBuilder table = new StringBuilder();
            while (st.hasMoreTokens())
                table.append(st.nextToken()).append(' ');
            readTable(table.toString(), false);
        }
    }

    private static double next(StringTokenizer st, double defaultValue) {
        return st.hasMoreTokens() ? parseDouble(st.nextToken(), defaultValue) : defaultValue;
    }

    @Override
    public String getIdPrefix() {
        return "BT";
    }

    public int getDumpType() {
        return 438;
    }

    public String dump() {
        String line = dumpValues(super.dump(), chemistry, capacity, initialCharge, cells, r0, r1, c1, charge, slowDrop);
        return chemistry == CUSTOM ? line + " " + tableText(" ") : line;
    }

    /** Takes over what is typical for the chemistry; an own table starts from the voltages in force. */
    private void setChemistry(int kind) {
        if (kind == CUSTOM && tableCharge != null) {
            chemistry = CUSTOM;
            return;
        }
        Chemistry c = CHEMISTRIES[kind >= 0 && kind < CHEMISTRIES.length ? kind : LITHIUM];
        readTable(c.table, false);
        capacity = c.capacity;
        r0 = c.r0;
        r1 = c.r1;
        c1 = c.c1;
        chemistry = kind == CUSTOM ? CUSTOM : indexOf(c.key);
    }

    private static int indexOf(String key) {
        for (int i = 0; i != CHEMISTRIES.length; i++) {
            if (CHEMISTRIES[i].key.equals(key))
                return i;
        }
        return key.equals(CUSTOM_KEY) ? CUSTOM : LITHIUM;
    }

    // a value that makes no sense leaves the old one; the dialog then shows that one
    private void setCapacity(double value) {
        if (isPositive(value))
            capacity = value;
    }

    private void setCells(double value) {
        if (value >= .5 && value <= MAX_CELLS)
            cells = (int) Math.round(value);
    }

    private void setResistances(double fast, double slow) {
        r0 = isPositive(fast) ? max(fast, MIN_RESISTANCE) : MIN_RESISTANCE;
        r1 = isPositive(slow) ? slow : 0;
    }

    private void setSlowCapacitance(double value) {
        c1 = isPositive(value) ? value : 0;
    }

    /** A battery that has not been used yet takes the new charge at once, another one after a reset. */
    private void setInitialCharge(double value) {
        if (Double.isNaN(value))
            return;
        boolean unused = charge == initialCharge;
        initialCharge = max(0, min(1, value));
        if (unused)
            charge = initialCharge;
    }

    private void setCharge(double value) {
        if (!Double.isNaN(value))
            charge = max(-RESERVE, min(1, value));
    }

    private void setSlowDrop(double value) {
        slowDrop = Double.isNaN(value) || Double.isInfinite(value) ? 0 : value;
    }

    private static double max(double a, double b) {
        return Math.max(a, b);
    }

    private static double min(double a, double b) {
        return Math.min(a, b);
    }

    private static boolean isPositive(double value) {
        return value > 0 && !Double.isInfinite(value);
    }

    /**
     * Reads "percent=volts" pairs, a line or a space between them; of two for one percent the later counts.
     *
     * @param strict whether a pair that is none leaves the table as it was; else it is left out
     * @return null, or the first pair that is none
     */
    private String readTable(String text, boolean strict) {
        String[] pairs = text.trim().replaceAll("\\s*=\\s*", "=").split("[\\s;]+");
        double[] charges = new double[pairs.length], voltages = new double[pairs.length];
        int count = 0;
        String unreadable = null;
        for (String pair : pairs) {
            double[] point = readPoint(pair);
            if (point == null) {
                if (unreadable == null)
                    unreadable = pair;
                continue;
            }
            int i = count;
            while (i > 0 && charges[i - 1] >= point[0])
                i--;
            if (i == count || charges[i] != point[0]) {
                for (int k = count++; k > i; k--) {
                    charges[k] = charges[k - 1];
                    voltages[k] = voltages[k - 1];
                }
            }
            charges[i] = point[0];
            voltages[i] = point[1];
        }
        if (count > 0 && !(strict && unreadable != null)) {
            tableCharge = new double[count];
            tableVoltage = new double[count];
            for (int i = 0; i != count; i++) {
                tableCharge[i] = charges[i];
                tableVoltage[i] = voltages[i];
            }
            buildCurve();
        }
        return unreadable;
    }

    /** @return charge and voltage, or null; a charge outside 0 to 100 % is allowed, the line to it counts */
    private static double[] readPoint(String pair) {
        String[] parts = pair.split("=");
        if (parts.length != 2)
            return null;
        double percent = parseDouble(parts[0].replace(',', '.'), Double.NaN);
        double volts = parseDouble(parts[1].replaceAll(",$", "").replace(',', '.'), Double.NaN);
        return Double.isNaN(percent) || Double.isInfinite(percent) || !(volts >= 0) || Double.isInfinite(volts)
                ? null : new double[] { percent, volts };
    }

    private String tableText(String separator) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i != tableCharge.length; i++) {
            if (i > 0)
                text.append(separator);
            text.append(tableCharge[i]).append('=').append(tableVoltage[i]);
        }
        return text.toString();
    }

    /** The voltage of a cell by the charge: the table, and the fall to zero of an empty one. */
    private void buildCurve() {
        int n = tableCharge.length;
        double[] charges = new double[n + 3], voltages = new double[n + 3];
        charges[0] = -RESERVE;
        voltages[1] = tableVoltageAt(0);
        int count = 2;
        for (int i = 0; i != n; i++) {
            if (tableCharge[i] > 0 && tableCharge[i] < 100) {
                charges[count] = tableCharge[i] / 100;
                voltages[count++] = tableVoltage[i];
            }
        }
        charges[count] = 1;
        voltages[count++] = tableVoltageAt(100);
        curveCharge = new double[count];
        curveVoltage = new double[count];
        for (int i = 0; i != count; i++) {
            curveCharge[i] = charges[i];
            curveVoltage[i] = voltages[i];
        }
    }

    private double tableVoltageAt(double percent) {
        int n = tableCharge.length;
        if (percent <= tableCharge[0])
            return tableVoltage[0];
        for (int i = 1; i != n; i++) {
            if (percent < tableCharge[i])
                return tableVoltage[i - 1] + (tableVoltage[i] - tableVoltage[i - 1])
                        * (percent - tableCharge[i - 1]) / (tableCharge[i] - tableCharge[i - 1]);
        }
        return tableVoltage[n - 1];
    }

    /** The piece of the curve a charge lies on, from 0 to the number of its points less 2. */
    private int pieceAt(double value) {
        int i = 0;
        while (i < curveCharge.length - 2 && value >= curveCharge[i + 1])
            i++;
        return i;
    }

    /** Volts of a cell per whole charge; none beyond the ends of the curve. */
    private double getSlope(int piece) {
        return piece < 0 || piece > curveCharge.length - 2 ? 0
                : (curveVoltage[piece + 1] - curveVoltage[piece]) / (curveCharge[piece + 1] - curveCharge[piece]);
    }

    /** The voltage of the battery without load, at rest. */
    private double getOpenVoltage() {
        int i = pieceAt(charge);
        return cells * (curveVoltage[i] + getSlope(i) * (charge - curveCharge[i]));
    }

    @Override
    public void reset() {
        super.reset();
        charge = initialCharge;
        slowDrop = 0;
    }

    /** The source drives an inner node; the resistances lie between it and the positive terminal. */
    @Override
    public int getInternalNodeCount() {
        return 1;
    }

    public int getVoltageSourceCount() {
        return 1;
    }

    /** The part of the capacity an ampere draws in a step. */
    private double getDraw(double timeStep) {
        return isDcAnalysis() ? 0 : timeStep / (3600 * capacity);
    }

    /**
     * Usually the charge hardly moves in a step, and the voltage of its start will do: the element is linear. With a
     * small capacity and a long step it would run to and fro, so the voltage is then that of the end of the step.
     */
    @Override
    public boolean nonLinear() {
        return isFast();
    }

    private boolean isFast() {
        double steepest = 0;
        for (int i = 0; i != curveCharge.length - 1; i++)
            steepest = max(steepest, Math.abs(getSlope(i)));
        return steepest * simulator().maxTimeStep / (3600 * capacity) > .01 * r0;
    }

    @Override
    public void startIteration() {
        piece = pieceAt(charge);
        firstIteration = true;
        pieceChanges = 0;
    }

    public void stamp() {
        CircuitSimulator simulator = simulator();
        // C1 as a resistance and a source (backward Euler); a battery at rest or at its operating point has it charged
        capacitorConductance = isDcAnalysis() ? 0 : c1 / cells / simulator.timeStep;
        double resistance = cells * r0;
        if (r1 > 0) {
            slowConductance = 1 / (cells * r1) + capacitorConductance;
            resistance += 1 / slowConductance;
        } else {
            slowConductance = 0;
        }
        simulator.stampVoltageSource(getNode(0), getNode(2), voltSource);
        simulator.stampResistor(getNode(2), getNode(1), resistance);
        fast = isFast();
        if (fast)
            simulator.stampNonLinear(getSourceRow());
    }

    private int getSourceRow() {
        return simulator().nodeList.size() + voltSource;
    }

    public void doStep() {
        double v = fast ? stampEndOfStep() : getOpenVoltage();
        if (slowConductance > 0)
            v -= slowDrop * capacitorConductance / slowConductance;
        simulator().updateVoltageSource(getNode(0), getNode(2), voltSource, v);
    }

    /**
     * On one piece of the curve the voltage at the end of the step is a straight line of the current. The step is
     * found when that end lies on the piece it was worked out with; else the next piece on the way is tried.
     *
     * @return the voltage without a current; its part by the current goes into the row of the source
     */
    private double stampEndOfStep() {
        double draw = getDraw(simulator().timeStep);
        int last = curveCharge.length - 1;
        if (!firstIteration && pieceChanges < 2 * curveCharge.length) {
            double end = charge - current * draw;
            int was = piece;
            if (piece < last && end > curveCharge[piece + 1] + CHARGE_ERROR)
                piece++;
            else if (piece >= 0 && end < curveCharge[piece] - CHARGE_ERROR)
                piece--;
            if (piece != was) {
                pieceChanges++;
                simulator().converged = false;
            }
        }
        firstIteration = false;
        double slope = getSlope(piece);
        int from = Math.max(piece, 0);
        simulator().stampMatrix(getSourceRow(), getSourceRow(), cells * slope * draw);
        return cells * (curveVoltage[from] + slope * (charge - curveCharge[from]));
    }

    @Override
    public void stepFinished() {
        slowDrop = slowConductance > 0 ? (current + slowDrop * capacitorConductance) / slowConductance : 0;
        if (!isDcAnalysis())
            setCharge(charge - current * getDraw(simulator().timeStep));
    }

    public void setPoints() {
        super.setPoints();
        calcLeads(18);
    }

    /** [SP_AGA_03_13] the voltage without load and the charge beside the plates, when values are shown */
    @Override
    public void layoutTexts(TextLayout out, boolean highlighted) {
        if (displaySettings().showValues() && (getDx() == 0 || getDy() == 0))
            layoutValue(out, getShortUnitText(getOpenVoltage(), "V") + " " + getChargeText(), PLATE, 0, false);
    }

    private String getChargeText() {
        return Math.round(max(0, charge) * 100) + "%";
    }

    public void draw(Graphics g) {
        ElmGeometry geom = geom();
        Point lead1 = geom.getLead1();
        Point lead2 = geom.getLead2();
        setBbox(geom.getPoint1(), geom.getPoint2(), PLATE);
        draw2Leads(g);
        for (int i = 0; i != 4; i++) {
            if (i == 0 || i == 3)
                setVoltageColor(g, getNodeVoltage(i == 0 ? 0 : 1));
            else
                g.setColor(needsHighlight() ? selectColor() : neutralColor());
            setPowerColor(g, false);
            interpPoint2(lead1, lead2, ps1, ps2, i / 3., i % 2 == 0 ? SMALL_PLATE : PLATE);
            drawThickLine(g, ps1, ps2);
        }
        paintTexts(g).paint(0);
        doDots(g);
        drawPosts(g);
    }

    double getVoltageDiff() {
        return getNodeVoltage(1) - getNodeVoltage(0);
    }

    public double getPower() {
        return -getVoltageDiff() * current;
    }

    public void getInfo(String[] arr) {
        arr[0] = Locale.LS("battery") + " (" + Locale.LS(chemistry == CUSTOM ? "Custom" : CHEMISTRIES[chemistry].name) + ")";
        arr[1] = "I = " + getCurrentText(getCurrent());
        arr[2] = "Vd = " + getVoltageText(getVoltageDiff());
        arr[3] = "Voc = " + getVoltageText(getOpenVoltage());
        arr[4] = "Q = " + getUnitText(max(0, charge) * capacity, "Ah") + " (" + getChargeText() + ")";
        arr[5] = "P = " + getUnitText(getPower(), "W");
    }

    public EditInfo getEditInfo(int n) {
        switch (n) {
            case 0:
                EditInfo ei = new EditInfo("Battery Type", 0, -1, -1);
                ei.choice = new Choice();
                for (Chemistry c : CHEMISTRIES)
                    ei.choice.add(c.name);
                ei.choice.add("Custom");
                ei.choice.select(chemistry == CUSTOM ? CHEMISTRIES.length : chemistry);
                return ei;
            case 1:
                return new EditInfo("Capacity (Ah)", capacity, 0, 0);
            case 2:
                return new EditInfo("Initial State of Charge (%)", initialCharge * 100, 0, 100).setDimensionless();
            case 3:
                return new EditInfo("Cells in Series", cells, 1, 10).setDimensionless();
            case 4:
                return new EditInfo("R0 of a Cell, Ohmic Resistance (ohms)", r0, 0, 0);
            case 5:
                return new EditInfo("R1 of a Cell, Polarization Resistance (ohms)", r1, 0, 0);
            case 6:
                return new EditInfo("C1 of a Cell, Polarization Capacitance (F)", c1, 0, 0);
            case 7:
                if (chemistry != CUSTOM)
                    return null;
                EditInfo table = new EditInfo("Charge (%) = Voltage of a Cell (V)", 0);
                table.textArea = new TextArea();
                table.textArea.setVisibleLines(6);
                table.textArea.setText(tableText("\n"));
                return table;
            default:
                return null;
        }
    }

    public void setEditValue(int n, EditInfo ei) {
        switch (n) {
            case 0:
                int kind = ei.choice.getSelectedIndex();
                if (kind == CHEMISTRIES.length)
                    kind = CUSTOM;
                if (kind != chemistry) {
                    setChemistry(kind);
                    ei.newDialog = true;
                }
                break;
            case 1:
                setCapacity(ei.value);
                break;
            case 2:
                setInitialCharge(ei.value / 100);
                break;
            case 3:
                setCells(ei.value);
                break;
            case 4:
                setResistances(ei.value, r1);
                break;
            case 5:
                setResistances(r0, ei.value);
                break;
            case 6:
                setSlowCapacitance(ei.value);
                break;
            case 7:
                ei.unreadable = readTable(ei.textArea.getText(), true);
                break;
        }
    }

    @Override
    public String getJsonTypeName() {
        return "Battery";
    }

    @Override
    public String[] getJsonPinNames() {
        return new String[] { "minus", "plus" };
    }

    @Override
    public Map<String, Object> getJsonProperties() {
        Map<String, Object> props = super.getJsonProperties();
        props.put("chemistry", chemistry == CUSTOM ? CUSTOM_KEY : CHEMISTRIES[chemistry].key);
        props.put("capacity", getJsonUnitText(capacity, "Ah"));
        props.put("initial_charge", initialCharge);
        props.put("cells", cells);
        props.put("ohmic_resistance", getJsonUnitText(r0, "Ohm"));
        props.put("polarization_resistance", getJsonUnitText(r1, "Ohm"));
        props.put("polarization_capacitance", getJsonUnitText(c1, "F"));
        if (chemistry == CUSTOM)
            props.put("voltage_table", tableText(" "));
        return props;
    }

    // [SP_AGA_03_03] written only for the chemistry "custom"
    @Override
    public Map<String, Object> getJsonConditionalProperties() {
        Map<String, Object> props = super.getJsonConditionalProperties();
        props.put("voltage_table", CHEMISTRIES[LITHIUM].table);
        return props;
    }

    /** What is not named is what is typical for the chemistry. */
    @Override
    public void applyJsonProperties(Map<String, Object> properties) {
        super.applyJsonProperties(properties);
        int kind = indexOf(getJsonString(properties, "chemistry", CHEMISTRIES[LITHIUM].key));
        setChemistry(kind);
        setCapacity(getJsonDouble(properties, "capacity", capacity));
        setInitialCharge(getJsonDouble(properties, "initial_charge", 1));
        setCells(getJsonDouble(properties, "cells", 1));
        setResistances(getJsonDouble(properties, "ohmic_resistance", r0),
                getJsonDouble(properties, "polarization_resistance", r1));
        setSlowCapacitance(getJsonDouble(properties, "polarization_capacitance", c1));
        if (kind == CUSTOM)
            readTable(getJsonString(properties, "voltage_table", CHEMISTRIES[LITHIUM].table), false);
    }

    @Override
    public Map<String, Object> getJsonState() {
        Map<String, Object> state = super.getJsonState();
        if (state == null)
            state = new LinkedHashMap<>();
        state.put("charge", charge);
        state.put("polarization_voltage", slowDrop);
        return state;
    }

    @Override
    public void applyJsonState(Map<String, Object> state) {
        super.applyJsonState(state);
        if (state != null) {
            setCharge(getJsonDouble(state, "charge", initialCharge));
            setSlowDrop(getJsonDouble(state, "polarization_voltage", 0));
        }
    }

    @Override
    boolean writeSpice(SpiceSheet sheet) {
        sheet.noteSimplified("its voltage stays the same");
        String inner = sheet.innerNet();
        sheet.line(sheet.name("V"), inner, sheet.net(0), "DC", SpiceSheet.value(getOpenVoltage()));
        String slow = r1 > 0 ? sheet.innerNet() : inner;
        sheet.resistor(slow, sheet.net(1), cells * r0);
        if (r1 > 0) {
            sheet.resistor(inner, slow, cells * r1);
            if (c1 > 0) {
                sheet.line(sheet.name("C"), inner, slow, SpiceSheet.value(c1 / cells));
            }
        }
        return true;
    }
}
