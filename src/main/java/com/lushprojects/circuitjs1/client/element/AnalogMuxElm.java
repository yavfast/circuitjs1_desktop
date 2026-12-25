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
import com.lushprojects.circuitjs1.client.CircuitSimulator;
import com.lushprojects.circuitjs1.client.StringTokenizer;
import com.lushprojects.circuitjs1.client.dialog.EditInfo;

/**
 * [SP_EOA_02_08] An analog multiplexer, such as a 4051: the select pins connect one of the inputs with the output
 * through the on resistance. The connection works in both directions, so it is a demultiplexer as well.
 */
public class AnalogMuxElm extends ChipElm {
    private static final int FLAG_PULLDOWN = 2;
    private static final int MAX_SELECT_BITS = 6;

    private int selectBitCount = 2;
    private int inputCount;
    private int outputPin;
    private double r_on = 20;
    private double r_off = 1e10;
    private double threshold = 2.5;
    /** The connected input. */
    private int selected;

    public AnalogMuxElm(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy);
        flags |= FLAG_PULLDOWN;
        setupPins();
    }

    public AnalogMuxElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f, StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f, st);
        try {
            setSelectBits(Integer.parseInt(st.nextToken()));
            r_on = positive(parseDouble(st.nextToken()), r_on);
            r_off = positive(parseDouble(st.nextToken()), r_off);
            threshold = parseDouble(st.nextToken(), threshold);
        } catch (Exception e) {
        }
        setupPins();
    }

    private static double positive(double v, double old) {
        return v > 0 && Double.isFinite(v) ? v : old;
    }

    private void setSelectBits(int count) {
        if (count >= 1 && count <= MAX_SELECT_BITS)
            selectBitCount = count;
    }

    @Override
    boolean isDigitalChip() {
        return false;
    }

    @Override
    double getThreshold() {
        return threshold;
    }

    @Override
    String getChipName() {
        return "Analog Multiplexer";
    }

    @Override
    int getDumpType() {
        return 440;
    }

    @Override
    public String dump() {
        return dumpValues(super.dump(), selectBitCount, r_on, r_off, threshold);
    }

    @Override
    void setupPins() {
        // the constructor of ChipElm runs this before the fields are set
        int bits = Math.max(selectBitCount, 1);
        inputCount = 1 << bits;
        outputPin = inputCount + bits;
        selected = Math.min(selected, inputCount - 1);
        sizeX = bits + 1;
        sizeY = inputCount + 1;
        pins = new Pin[outputPin + 1];
        for (int i = 0; i != inputCount; i++)
            pins[i] = new Pin(i, SIDE_W, "I" + i);
        for (int i = 0; i != bits; i++)
            pins[inputCount + i] = new Pin(i + 1, SIDE_S, "S" + i);
        pins[outputPin] = new Pin(0, SIDE_E, "Z");
        allocNodes();
    }

    @Override
    public int getPostCount() {
        return outputPin + 1;
    }

    @Override
    public int getVoltageSourceCount() {
        return 0;
    }

    private boolean isSelectPin(int n) {
        return n >= inputCount && n < outputPin;
    }

    private boolean needsPulldown() {
        return hasFlag(FLAG_PULLDOWN);
    }

    /** The matrix changes with the selected input. */
    @Override
    public boolean nonLinear() {
        return true;
    }

    @Override
    public void stamp() {
        CircuitSimulator simulator = simulator();
        for (int i = 0; i != getPostCount(); i++) {
            if (isSelectPin(i))
                continue;
            simulator.stampNonLinear(getNode(i));
            if (needsPulldown())
                simulator.stampResistor(getNode(i), 0, r_off);
        }
    }

    @Override
    public void doStep() {
        if (justLoaded)
            iterateAfterLoad();
        selected = 0;
        for (int i = 0; i != selectBitCount; i++)
            if (getNodeVoltage(inputCount + i) > threshold)
                selected |= 1 << i;
        CircuitSimulator simulator = simulator();
        for (int i = 0; i != inputCount; i++)
            if (i == selected)
                simulator.stampResistor(getNode(i), getNode(outputPin), r_on);
            else if (!needsPulldown())
                simulator.stampResistor(getNode(i), getNode(outputPin), r_off);
    }

    @Override
    void calculateCurrent() {
        double out = needsPulldown() ? -getNodeVoltage(outputPin) / r_off : 0;
        for (int i = 0; i != inputCount; i++) {
            double c = 0;
            if (i == selected || !needsPulldown())
                c = (getNodeVoltage(i) - getNodeVoltage(outputPin)) / (i == selected ? r_on : r_off);
            out += c;
            pins[i].current = -c - (needsPulldown() ? getNodeVoltage(i) / r_off : 0);
        }
        pins[outputPin].current = out;
    }

    @Override
    public void reset() {
        super.reset();
        selected = 0;
    }

    @Override
    public boolean getConnection(int n1, int n2) {
        return !isSelectPin(n1) && !isSelectPin(n2);
    }

    @Override
    public boolean hasGroundConnection(int n1) {
        return needsPulldown() && !isSelectPin(n1);
    }

    @Override
    public void getInfo(String arr[]) {
        arr[0] = "analog multiplexer";
        arr[1] = "selected = I" + selected;
        arr[2] = "Vin = " + getVoltageText(getNodeVoltage(selected));
        arr[3] = "Vout = " + getVoltageText(getNodeVoltage(outputPin));
        arr[4] = "I = " + getCurrentText(-pins[selected].current);
    }

    @Override
    public EditInfo getChipEditInfo(int n) {
        if (n == 0)
            return new EditInfo("# of Select Bits", selectBitCount, 1, MAX_SELECT_BITS).setDimensionless();
        if (n == 1)
            return new EditInfo("On Resistance (ohms)", r_on, 0, 0);
        if (n == 2)
            return new EditInfo("Off Resistance (ohms)", r_off, 0, 0);
        if (n == 3)
            return new EditInfo("Threshold Voltage", threshold, 0, 0);
        if (n == 4)
            return EditInfo.createCheckbox("Pulldown Resistor", needsPulldown());
        return null;
    }

    @Override
    public void setChipEditValue(int n, EditInfo ei) {
        if (n == 0) {
            setSelectBits((int) ei.value);
            setupPins();
            setPoints();
        }
        if (n == 1)
            r_on = positive(ei.value, r_on);
        if (n == 2)
            r_off = positive(ei.value, r_off);
        if (n == 3)
            threshold = ei.value;
        if (n == 4)
            flags = ei.changeFlag(flags, FLAG_PULLDOWN);
    }

    @Override
    public String getJsonTypeName() {
        return "AnalogMultiplexer";
    }

    @Override
    public java.util.Map<String, Object> getJsonProperties() {
        java.util.Map<String, Object> props = super.getJsonProperties();
        props.put("select_bits", selectBitCount);
        props.put("on_resistance", getJsonUnitText(r_on, "Ohm"));
        props.put("off_resistance", getJsonUnitText(r_off, "Ohm"));
        props.put("threshold", getJsonUnitText(threshold, "V"));
        props.put("pulldown", needsPulldown());
        return props;
    }

    @Override
    public void applyJsonProperties(java.util.Map<String, Object> properties) {
        super.applyJsonProperties(properties);
        setSelectBits(getJsonInt(properties, "select_bits", 2));
        r_on = positive(getJsonDouble(properties, "on_resistance", 20), r_on);
        r_off = positive(getJsonDouble(properties, "off_resistance", 1e10), r_off);
        threshold = getJsonDouble(properties, "threshold", 2.5);
        if (getJsonBoolean(properties, "pulldown", true))
            flags |= FLAG_PULLDOWN;
        else
            flags &= ~FLAG_PULLDOWN;
        setupPins();
    }
}
