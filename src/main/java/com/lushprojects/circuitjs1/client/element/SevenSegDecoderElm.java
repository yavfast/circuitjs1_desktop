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
import com.lushprojects.circuitjs1.client.Choice;
import com.lushprojects.circuitjs1.client.StringTokenizer;
import com.lushprojects.circuitjs1.client.dialog.EditInfo;

public class SevenSegDecoderElm extends ChipElm {

    private static final boolean[][] symbols = {
            {true, true, true, true, true, true, false},//0
            {false, true, true, false, false, false, false},//1
            {true, true, false, true, true, false, true},//2
            {true, true, true, true, false, false, true},//3
            {false, true, true, false, false, true, true},//4
            {true, false, true, true, false, true, true},//5
            {true, false, true, true, true, true, true},//6
            {true, true, true, false, false, false, false},//7
            {true, true, true, true, true, true, true},//8
            {true, true, true, false, false, true, true},//9
            {true, true, true, false, true, true, true},//A
            {false, false, true, true, true, true, true},//B
            {true, false, false, true, true, true, false},//C
            {false, true, true, true, true, false, true},//D
            {true, false, false, true, true, true, true},//E
            {true, false, false, false, true, true, true},//F
    };
    /** Digits 0-F for a display of 14 segments, a character per segment from a on. */
    private static final String[] SYMBOLS_14 = {
            "11111100100010", "01100000100000", "11011000010001", "11110000010001",
            "01100100010001", "10110100010001", "10111100010001", "10000000100100",
            "11111100010001", "11110100010001", "11101100010001", "11110001010100",
            "10011100000000", "11110001000100", "10011100010001", "10001100010001"
    };
    private static final String[] SYMBOLS_16 = {
            "1111111100100010", "0011000000100000", "1110111000010001", "1111110000010001",
            "0011000100010001", "1101110100010001", "1101111100010001", "1100000000100100",
            "1111111100010001", "1111110100010001", "1111001100010001", "1111110001010100",
            "1100111100000000", "1111110001000100", "1100111100010001", "1100001100010001"
    };
    static final int FLAG_ENABLE = (1 << 1);
    static final int FLAG_BLANK_F = (1 << 2);
    private static final int[] SEGMENT_COUNTS = { 7, 14, 16 };
    static final int FLAG_14_SEGMENTS = (1 << 5);
    static final int FLAG_16_SEGMENTS = (1 << 6);

    public SevenSegDecoderElm(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy);
    }

    public SevenSegDecoderElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f,
                              StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f, st);
        readOutputs(st);
    }

    String getChipName() {
        return getSegmentCount() + "-Segment Decoder";
    }

    int getSegmentCount() {
        return hasFlag(FLAG_16_SEGMENTS) ? 16 : hasFlag(FLAG_14_SEGMENTS) ? 14 : 7;
    }

    private void setSegmentCount(int count) {
        flags &= ~(FLAG_14_SEGMENTS | FLAG_16_SEGMENTS);
        flags |= count == 16 ? FLAG_16_SEGMENTS : count == 14 ? FLAG_14_SEGMENTS : 0;
    }

    void setupPins() {
        int count = getSegmentCount();
        sizeX = 3;
        sizeY = count;
        pins = new Pin[getPostCount()];

        for (int i = 0; i != 4; i++)
            pins[count + i] = new Pin(i, SIDE_W, "I" + (3 - i));
        for (int i = 0; i != count; i++) {
            pins[i] = new Pin(i, SIDE_E, Character.toString((char) ('a' + i)));
            pins[i].output = true;
        }

        if (hasBlank()) {
            pins[count + 4] = new Pin(4, SIDE_W, "BI");
            pins[count + 4].bubble = true;
        }
        allocNodes();
    }

    boolean hasBlank() {
        return (flags & FLAG_ENABLE) != 0;
    }

    boolean blankOnF() {
        return (flags & FLAG_BLANK_F) != 0;
    }

    public int getPostCount() {
        return getSegmentCount() + (hasBlank() ? 5 : 4);
    }

    public int getVoltageSourceCount() {
        return getSegmentCount();
    }

    void execute() {
        int count = getSegmentCount();
        int input = 0;
        for (int i = 0; i != 4; i++)
            if (pins[count + i].value)
                input |= 8 >> i;
        boolean blank = hasBlank() && !pins[count + 4].value || input == 15 && blankOnF();
        for (int i = 0; i != count; i++)
            writeOutput(i, !blank && isSegmentLit(count, input, i));
    }

    private static boolean isSegmentLit(int count, int input, int segment) {
        if (count == 7)
            return symbols[input][segment];
        return (count == 14 ? SYMBOLS_14 : SYMBOLS_16)[input].charAt(segment) == '1';
    }

    public EditInfo getChipEditInfo(int n) {
        if (n == 0) {
            EditInfo ei = new EditInfo("", 0, -1, -1);
            ei.checkbox = new Checkbox("Blank Pin", hasBlank());
            return ei;
        }
        if (n == 1) {
            EditInfo ei = new EditInfo("", 0, -1, -1);
            ei.checkbox = new Checkbox("Blank on 1111", blankOnF());
            return ei;
        }
        if (n == 2) {
            EditInfo ei = new EditInfo("Segments", 0, -1, -1);
            ei.choice = new Choice();
            for (int count : SEGMENT_COUNTS)
                ei.choice.add(count + " Segment");
            ei.choice.select(getSegmentCount() == 16 ? 2 : getSegmentCount() == 14 ? 1 : 0);
            return ei;
        }
        return super.getChipEditInfo(n);
    }

    public void setChipEditValue(int n, EditInfo ei) {
        if (n == 0) {
            flags = ei.changeFlag(flags, FLAG_ENABLE);
            setupPins();
            setPoints();
            return;
        }
        if (n == 1)
            flags = ei.changeFlag(flags, FLAG_BLANK_F);
        if (n == 2) {
            setSegmentCount(SEGMENT_COUNTS[ei.choice.getSelectedIndex()]);
            setupPins();
            setPoints();
            return;
        }
        super.setChipEditValue(n, ei);
    }

    @Override
    public String dump() {
        return dumpWithOutputs(super.dump());
    }

    int getDumpType() {
        return 197;
    }

    @Override
    public String getJsonTypeName() {
        return "SevenSegmentDecoder";
    }

    @Override
    public java.util.Map<String, Object> getJsonProperties() {
        java.util.Map<String, Object> props = super.getJsonProperties();
        props.put("has_blank_pin", hasBlank());
        props.put("blank_on_1111", blankOnF());
        if (getSegmentCount() != 7)
            props.put("segments", getSegmentCount());
        return props;
    }

    // [SP_AGA_03_03] keys getJsonProperties() writes only when they differ from these defaults
    @Override
    public java.util.Map<String, Object> getJsonConditionalProperties() {
        java.util.Map<String, Object> props = super.getJsonConditionalProperties();
        props.put("segments", 7);
        return props;
    }

    @Override
    public String getJsonPropertyLabel(String key) {
        if ("segments".equals(key))
            return "Segments of the display: 7, 14 or 16";
        return super.getJsonPropertyLabel(key);
    }

    @Override
    public void applyJsonProperties(java.util.Map<String, Object> properties) {
        super.applyJsonProperties(properties);
        boolean blankPin = getJsonBoolean(properties, "has_blank_pin", hasBlank());
        flags = blankPin ? (flags | FLAG_ENABLE) : (flags & ~FLAG_ENABLE);
        boolean blankF = getJsonBoolean(properties, "blank_on_1111", blankOnF());
        flags = blankF ? (flags | FLAG_BLANK_F) : (flags & ~FLAG_BLANK_F);
        setSegmentCount(getJsonInt(properties, "segments", getSegmentCount()));
        // the BI pin and the segments change the post count
        setupPins();
    }
}
