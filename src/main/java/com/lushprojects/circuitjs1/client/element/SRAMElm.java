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

import com.google.gwt.user.client.ui.Button;
import com.google.gwt.user.client.ui.TextArea;
import com.lushprojects.circuitjs1.client.CirSim;
import com.lushprojects.circuitjs1.client.CircuitSimulator;
import com.lushprojects.circuitjs1.client.SRAMLoadFile;
import com.lushprojects.circuitjs1.client.StringTokenizer;
import com.lushprojects.circuitjs1.client.dialog.EditInfo;

import java.util.HashMap;

public class SRAMElm extends ChipElm {
    int addressNodes, dataNodes, internalNodes;
    int addressBits, dataBits;
    HashMap<Integer, Integer> map;
    public static String contentsOverride = null;

    public SRAMElm(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy);
        addressBits = dataBits = 4;
        map = new HashMap<Integer, Integer>();
        setupPins();
    }

    public SRAMElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f,
                   StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f, st);
        map = new HashMap<Integer, Integer>();
        addressBits = Integer.parseInt(st.nextToken());
        dataBits = Integer.parseInt(st.nextToken());
        setupPins();
        try {
            // load contents
            // format: addr val(addr) val(addr+1) val(addr+2) ... -1 addr val val ... -1 ... -2
            while (true) {
                int a = Integer.parseInt(st.nextToken());
                if (a < 0)
                    break;
                int v = Integer.parseInt(st.nextToken());
                map.put(a, v);
                while (true) {
                    v = Integer.parseInt(st.nextToken());
                    if (v < 0)
                        break;
                    map.put(++a, v);
                }
            }
        } catch (Exception e) {
        }
    }

    public String dump() {
        Object[] values = new Object[3 + map.size()*2];
        values[0] = addressBits;
        values[1] = dataBits;
        int j = 2;
        // dump contents
        int maxI = 1 << addressBits;
        int i;
        for (i = 0; i < maxI; i++) {
            Integer val = map.get(i);
            if (val == null)
                continue;
            values[j++] = i;
            values[j++] = val;
            while (true) {
                val = map.get(++i);
                if (val == null)
                    break;
                values[j++] = val;
            }
            values[j++] = -1;
        }
        values[j] = -2;
        return dumpValues(super.dump(), values);
    }

    public boolean nonLinear() {
        return true;
    }

    String getChipName() {
        return "Static RAM";
    }

    void setupPins() {
        sizeX = 2;
        sizeY = max(addressBits, dataBits) + 1;
        pins = new Pin[getPostCount()];
        pins[0] = new Pin(0, SIDE_W, "WE");
        pins[0].lineOver = true;
        pins[1] = new Pin(0, SIDE_E, "OE");
        pins[1].lineOver = true;
        int i;
        addressNodes = 2;
        dataNodes = 2 + addressBits;
        internalNodes = 2 + addressBits + dataBits;
        for (i = 0; i != addressBits; i++) {
            int ii = i + addressNodes;
            pins[ii] = new Pin(sizeY - addressBits + i, SIDE_W, "A" + (addressBits - i - 1));
        }
        for (i = 0; i != dataBits; i++) {
            int ii = i + dataNodes;
            pins[ii] = new Pin(sizeY - dataBits + i, SIDE_E, "D" + (dataBits - i - 1));
            pins[ii].output = true;
        }
        allocNodes();
    }

    public int getPostCount() {
        return 2 + addressBits + dataBits;
    }

    public EditInfo getChipEditInfo(int n) {
        if (n == 0)
            return new EditInfo("# of Address Bits", addressBits, 1, 1).setDimensionless();
        if (n == 1)
            return new EditInfo("# of Data Bits", dataBits, 1, 1).setDimensionless();
        if (n == 2) {
            EditInfo ei = new EditInfo("Contents", 0);
            ei.textArea = new TextArea();
            ei.textArea.setVisibleLines(5);
            // the text of the present contents, to tell one the user or a file changed; null: from a file
            ei.text = contentsOverride != null ? null : contentsToString();
            ei.textArea.setText(contentsOverride != null ? contentsOverride : ei.text);
            contentsOverride = null;
            return ei;
        }
        if (n == 3 && SRAMLoadFile.isSupported()) {
            EditInfo ei = new EditInfo("", 0, -1, -1);
            ei.loadFile = new SRAMLoadFile(cirSim(), dataBits);
            ei.button = new Button("Load Contents From File");
            ei.newDialog = true;
            return ei;
        }
        return super.getChipEditInfo(n);
    }

    /** The contents as lines "address: value value ...", at most 8 values each; unwritten cells are left out. */
    private String contentsToString() {
        StringBuilder s = new StringBuilder();
        int maxI = 1 << addressBits;
        for (int i = 0; i < maxI; i++) {
            Integer val = map.get(i);
            if (val == null)
                continue;
            s.append(i).append(": ").append(val);
            int ct = 1;
            while (true) {
                val = map.get(++i);
                if (val == null)
                    break;
                s.append(" ").append(val);
                if (++ct == 8)
                    break;
            }
            s.append("\n");
        }
        return s.toString();
    }

    /**
     * [SP_ECH_01_04] Takes the contents over from lines "address: value value ...". When a part cannot
     * be read, the contents stay as they are.
     *
     * @return the part that is no number, or null
     */
    private String readContents(String text) {
        HashMap<Integer, Integer> read = new HashMap<>();
        for (String line : text.split("\n")) {
            line = line.trim();
            if (line.isEmpty())
                continue;
            int colon = line.indexOf(':');
            String address = colon < 0 ? line : line.substring(0, colon).trim();
            int addr = colon < 0 ? -1 : parseNumber(address);
            if (addr < 0)
                return address.isEmpty() ? line : address;
            for (String value : line.substring(colon + 1).trim().split("\\s+")) {
                if (value.isEmpty())
                    continue;
                int val = parseNumber(value);
                if (val < 0)
                    return value;
                read.put(addr++, val);
            }
        }
        map = read;
        return null;
    }

    /** @return the number, or -1: a negative one would end a run of values in the text format */
    private static int parseNumber(String str) {
        try {
            if (str.startsWith("0x"))
                return Integer.parseInt(str.substring(2), 16);
            if (str.startsWith("0b"))
                return Integer.parseInt(str.substring(2), 2);
            return Integer.parseInt(str);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    public void setChipEditValue(int n, EditInfo ei) {
        if (n == 0 && ei.value >= 2 && ei.value <= 16) {
            addressBits = (int) ei.value;
            setupPins();
            setPoints();
        }
        if (n == 1 && ei.value >= 2 && ei.value <= 16) {
            dataBits = (int) ei.value;
            setupPins();
            setPoints();
        }
        if (n == 2) {
            // the circuit may have written to the memory while the dialog was open
            String text = ei.textArea.getText();
            if (text.equals(ei.text))
                return;
            ei.unreadable = readContents(text);
            if (ei.unreadable == null)
                ei.text = text;
        }
    }

    @Override
    public boolean isIdealOutput(int n) {
        return false;
    }

    public int getVoltageSourceCount() {
        return dataBits;
    }

    public int getInternalNodeCount() {
        return dataBits;
    }

    int address;

    boolean isOutputEnabled() {
        return getNodeVoltage(1) < getThreshold() && !isWriteEnabled();
    }

    boolean isWriteEnabled() {
        return getNodeVoltage(0) < getThreshold();
    }

    public void stamp() {
        CircuitSimulator simulator = simulator();
        for (int i = 0; i != dataBits; i++) {
            Pin p = pins[i + dataNodes];
            simulator.stampVoltageSource(0, getNode(internalNodes + i), p.voltSource);
            simulator.stampNonLinear(getNode(internalNodes + i));
            simulator.stampNonLinear(getNode(dataNodes + i));
        }
    }

    public void doStep() {
        int i;
        boolean outputEnabled = isOutputEnabled();
        boolean writeEnabled = isWriteEnabled();

        // get address
        address = 0;
        for (i = 0; i != addressBits; i++) {
            address |= (getNodeVoltage(addressNodes + i) > getThreshold()) ? 1 << (addressBits - 1 - i) : 0;
        }

        Integer dataObj = map.get(address);
        int data = (dataObj == null) ? 0 : dataObj;
        CircuitSimulator simulator = simulator();
        for (i = 0; i != dataBits; i++) {
            Pin p = pins[i + dataNodes];
            simulator.updateVoltageSource(0, getNode(internalNodes + i), p.voltSource, (data & (1 << (dataBits - 1 - i))) == 0 ? 0 : highVoltage);

            // a small resistor joins the internal voltage source with the data pin while the outputs
            // are enabled; otherwise a large one to ground, so that a free pin does not show the data.
            // While the memory is written the large one goes to the source: a pin that its driver lets
            // go before the end of the write keeps the cell
            if (outputEnabled || writeEnabled)
                simulator.stampResistor(getNode(internalNodes + i), getNode(dataNodes + i), outputEnabled ? 1 : 1e8);
            else
                simulator.stampResistor(getNode(dataNodes + i), 0, 1e8);
        }
    }

    public void stepFinished() {
        int i;
        int data = 0;
        if (!isWriteEnabled())
            return;

        // store data in RAM
        for (i = 0; i != dataBits; i++) {
            data |= (getNodeVoltage(dataNodes + i) > getThreshold()) ? 1 << (dataBits - 1 - i) : 0;
        }
        map.put(address, data);
    }

    int getDumpType() {
        return 413;
    }

    @Override
    public String getJsonTypeName() {
        return "SRAM";
    }

    @Override
    public java.util.Map<String, Object> getJsonProperties() {
        java.util.Map<String, Object> props = super.getJsonProperties();
        props.put("address_bits", addressBits);
        props.put("data_bits", dataBits);
        String contents = contentsToString();
        if (!contents.isEmpty())
            props.put("contents", contents);
        return props;
    }

    @Override
    public String getJsonPropertyLabel(String key) {
        if ("contents".equals(key)) {
            return "Contents: lines \"address: value value ...\"; a cell that is not listed reads 0";
        }
        return super.getJsonPropertyLabel(key);
    }

    // [SP_AGA_03_03] keys getJsonProperties() writes only when they differ from these defaults
    @Override
    public java.util.Map<String, Object> getJsonConditionalProperties() {
        java.util.Map<String, Object> props = super.getJsonConditionalProperties();
        props.put("contents", "");
        return props;
    }

    @Override
    public void applyJsonProperties(java.util.Map<String, Object> properties) {
        super.applyJsonProperties(properties);
        // same range as setChipEditValue
        int ab = getJsonInt(properties, "address_bits", addressBits);
        if (ab >= 2 && ab <= 16)
            addressBits = ab;
        int db = getJsonInt(properties, "data_bits", dataBits);
        if (db >= 2 && db <= 16)
            dataBits = db;
        Object contents = properties.get("contents");
        if (contents instanceof String) {
            String unreadable = readContents((String) contents);
            if (unreadable != null)
                CirSim.console(getJsonTypeName() + " contents: \"" + unreadable + "\" is not a number, contents not changed");
        }
        setupPins();
    }
}
