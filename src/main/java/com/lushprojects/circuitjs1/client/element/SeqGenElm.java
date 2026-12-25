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

import com.google.gwt.user.client.ui.TextArea;
import com.lushprojects.circuitjs1.client.Checkbox;
import com.lushprojects.circuitjs1.client.StringTokenizer;
import com.lushprojects.circuitjs1.client.dialog.EditInfo;

import java.util.NoSuchElementException;

// contributed by Edward Calver

public class SeqGenElm extends ChipElm {
    final int FLAG_NEW_VERSION = 2;
    final int FLAG_PLAY_ONCE = 4;
    final int FLAG_HAS_RESET = 8;

    int bitPosition = 0;
    int bitCount = 0;
    int data[];
    boolean clockstate = false;
    /** Loaded with a position: a clock that is high at the load is no edge ([SP_ECH_02_03]). */
    private boolean waitsAfterLoad;

    public SeqGenElm(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy);
        bitCount = 8;
        data = new int[]{0};
        flags |= FLAG_NEW_VERSION;
        flags |= FLAG_HAS_RESET;
        setupPins();
        allocNodes();
    }

    public SeqGenElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f, StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f, st);
        try {
            if ((flags & FLAG_NEW_VERSION) == 0) {
                // This is an old sequence generator. Upgrade it to the new, flexible version.
                flags |= FLAG_NEW_VERSION;

                //The old sequence generator read bytes backwards, from right to left, and this needs to be corrected.
                byte oldData = (byte) Integer.parseInt(st.nextToken());
                byte newData = 0;
                for (int i = 0; i < Integer.SIZE; i++)
                    newData |= oldData & ((~(Integer.MAX_VALUE - 1) >> i) != 0 ? (1 << i) : 0);

                bitCount = 8;
                data = new int[]{newData};
            } else {
                // Load normally
                bitCount = Integer.parseInt(st.nextToken());
                data = new int[(bitCount / Integer.SIZE) + (bitCount % Integer.SIZE != 0 ? 1 : 0)]; //Allocate enough bytes to fit the requested number of bits
                for (int i = 0; i < data.length; i++)
                    data[i] = Integer.parseInt(st.nextToken());
                double[] saved = readSavedState(st, 2);
                if (saved != null) {
                    bitPosition = Math.max(0, Math.min(bitCount, (int) saved[0]));
                    pins[1].value = saved[1] != 0;
                    waitsAfterLoad = bitPosition > 0;
                }
            }
        } catch (NoSuchElementException e) {
            // Corrupted element: Data is incomplete
        }

        // Ensure bitCount does not exceed the amount of data we have. (This can happen if there was an error)
        if (bitCount > data.length * Integer.SIZE)
            bitCount = data.length * Integer.SIZE;
    }

    String getChipName() {
        return "sequence generator";
    }

    void setupPins() {
        sizeX = 2;
        sizeY = 2;
        pins = new Pin[getPostCount()];

        pins[0] = new Pin(0, SIDE_W, "");
        pins[0].clock = true;
        pins[1] = new Pin(1, SIDE_E, "Q");
        pins[1].output = true;
        if (hasReset())
            pins[2] = new Pin(1, SIDE_W, "R");
    }

    double getVoltageDiff() {
        return getNodeVoltage(1);
    }

    public int getPostCount() {
        return hasReset() ? 3 : 2;
    }

    public int getVoltageSourceCount() {
        return 1;
    }

    boolean hasPlayOnce() {
        return (flags & FLAG_PLAY_ONCE) != 0;
    }

    boolean hasReset() {
        return (flags & FLAG_HAS_RESET) != 0;
    }

    public void reset() {
        super.reset();
        bitPosition = 0;
        clockstate = false;
        waitsAfterLoad = false;
    }

    void nextBit() {
        if (data.length > 0 && bitCount > 0) {
            if (bitPosition >= bitCount) {
                if (hasPlayOnce()) {
                    pins[1].value = false;
                    return; //Stopped
                }
                bitPosition = 0;
            }
            pins[1].value = (data[bitPosition / Integer.SIZE] & (1 << (bitPosition % Integer.SIZE))) != 0;
            bitPosition++;
        } else {
            pins[1].value = false;
        }
    }

    @Override
    void primeEdgeInputs() {
        clockstate = pins[0].value;
    }

    void execute() {
        if (waitsAfterLoad && skipExecuteAfterLoad(0)) {
            return;
        }
        if (hasReset() && pins[2].value) {
            // Suspended state (RESET raised)
            bitPosition = 0;
            clockstate = pins[0].value;
            nextBit();
        } else {
            // Normal operation
            if (pins[0].value != clockstate) {
                // Edge transition
                clockstate = pins[0].value;
                if (clockstate) // Rising-edge event
                    nextBit();
            }
        }
    }

    int getDumpType() {
        return 188;
    }

    public String dump() {
        Object[] values = new Object[data.length+1];
        values[0] = bitCount;
        for (int i = 0; i < data.length; i++) {
            values[i+1] = data[i];
        }
        String line = dumpValues(super.dump(), values);
        // position 0: no bit has been put out yet
        return bitPosition == 0 ? line : dumpValues(line, bitPosition, pins[1].value ? 1 : 0);
    }

    public EditInfo getChipEditInfo(int n) {
        if (n == 0) {
            EditInfo ei = new EditInfo("", 0, -1, -1);
            ei.checkbox = new Checkbox("Play Once", hasPlayOnce());
            return ei;
        }
        if (n == 1) {
            EditInfo ei = new EditInfo("Sequence", 0, -1, -1);
            ei.textArea = new TextArea();
            ei.textArea.setVisibleLines(5);
            StringBuilder sb = new StringBuilder(bitCount);
            for (int i = 0; i < bitCount; i++)
                sb.append((data[i / Integer.SIZE] & (1 << (i % Integer.SIZE))) != 0 ? '1' : '0');
            ei.textArea.setText(sb.toString());
            return ei;
        }
        return null;
    }

    public void setChipEditValue(int n, EditInfo ei) {
        if (n == 0) {
            flags = ei.changeFlag(flags, FLAG_PLAY_ONCE);
            return;
        }
        if (n == 1) {
            String s = ei.textArea.getText();

            // First count the number of bits so we can initialize the data array
            bitCount = 0;
            for (int i = 0; i < s.length(); i++) {
                char c = s.charAt(i);
                if (c == '0' || c == '1')
                    bitCount++;
            }
            data = new int[(bitCount / Integer.SIZE) + (bitCount % Integer.SIZE != 0 ? 1 : 0)];

            // Fill the data array
            bitCount = 0;
            for (int i = 0; i < s.length(); i++) {
                char c = s.charAt(i);
                if (c == '0' || c == '1') {
                    if (c == '1')
                        data[bitCount / Integer.SIZE] |= (1 << (bitCount % Integer.SIZE));
                    bitCount++;
                }
            }

            return;
        }
    }

    @Override
    public String getJsonTypeName() {
        return "SequenceGenerator";
    }

    @Override
    public java.util.Map<String, Object> getJsonProperties() {
        java.util.Map<String, Object> props = super.getJsonProperties();
        props.put("bit_count", bitCount);
        props.put("play_once", hasPlayOnce());
        props.put("has_reset", hasReset());
        StringBuilder sb = new StringBuilder(bitCount);
        for (int i = 0; i < bitCount; i++)
            sb.append((data[i / Integer.SIZE] & (1 << (i % Integer.SIZE))) != 0 ? '1' : '0');
        props.put("sequence", sb.toString());
        return props;
    }

    // [SP_AGA_01_05] exported but not applied: derived from the sequence string
    @Override
    public java.util.Set<String> getJsonReadOnlyProperties() {
        java.util.Set<String> keys = super.getJsonReadOnlyProperties();
        keys.add("bit_count");
        return keys;
    }

    @Override
    public void applyJsonProperties(java.util.Map<String, Object> properties) {
        super.applyJsonProperties(properties);
        boolean playOnce = getJsonBoolean(properties, "play_once", hasPlayOnce());
        flags = playOnce ? (flags | FLAG_PLAY_ONCE) : (flags & ~FLAG_PLAY_ONCE);
        boolean reset = getJsonBoolean(properties, "has_reset", hasReset());
        flags = reset ? (flags | FLAG_HAS_RESET) : (flags & ~FLAG_HAS_RESET);
        // JSON always stores the new (bit-count + packed data) layout
        flags |= FLAG_NEW_VERSION;

        // bit_count is derived from the sequence string, which is authoritative
        String seq = getJsonString(properties, "sequence", null);
        if (seq != null) {
            int count = 0;
            for (int i = 0; i < seq.length(); i++) {
                char c = seq.charAt(i);
                if (c == '0' || c == '1')
                    count++;
            }
            data = new int[(count / Integer.SIZE) + (count % Integer.SIZE != 0 ? 1 : 0)];
            bitCount = 0;
            for (int i = 0; i < seq.length(); i++) {
                char c = seq.charAt(i);
                if (c == '0' || c == '1') {
                    if (c == '1')
                        data[bitCount / Integer.SIZE] |= (1 << (bitCount % Integer.SIZE));
                    bitCount++;
                }
            }
        }
        bitPosition = 0;

        // reset pin presence changes the post count
        setupPins();
        allocNodes();
    }

    @Override
    public java.util.Map<String, Object> getJsonState() {
        java.util.Map<String, Object> state = super.getJsonState();
        state.put("bitPosition", bitPosition);
        state.put("clockstate", clockstate);
        return state;
    }

    @Override
    public void applyJsonState(java.util.Map<String, Object> state) {
        super.applyJsonState(state);
        // nextBit() wraps positions past the end; keep a hand-edited value inside 0..bitCount
        bitPosition = Math.max(0, Math.min(bitCount, getJsonInt(state, "bitPosition", bitPosition)));
        clockstate = getJsonBoolean(state, "clockstate", clockstate);
        waitsAfterLoad = bitPosition > 0;
    }
}
