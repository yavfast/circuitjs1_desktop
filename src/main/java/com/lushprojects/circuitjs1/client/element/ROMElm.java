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
import com.lushprojects.circuitjs1.client.StringTokenizer;

/** [SP_ECH_01_07] A memory whose contents only the dialog and the file change. */
public class ROMElm extends SRAMElm {

    public ROMElm(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy);
    }

    public ROMElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f, StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f, st);
    }

    @Override
    String getChipName() {
        return "ROM";
    }

    @Override
    void setupPins() {
        sizeX = 2;
        sizeY = max(addressBits, dataBits) + 1;
        pins = new Pin[getPostCount()];
        pins[0] = new Pin(0, SIDE_W, "OE");
        pins[0].lineOver = true;
        addressNodes = 1;
        dataNodes = 1 + addressBits;
        internalNodes = 1 + addressBits + dataBits;
        makeBitPins(addressBits, sizeY - addressBits, SIDE_W, addressNodes, "A", false, true);
        makeBitPins(dataBits, sizeY - dataBits, SIDE_E, dataNodes, "D", true, true);
        for (int i = 0; i != dataBits; i++)
            pins[dataNodes + i].state = false;
        allocNodes();
    }

    @Override
    public int getPostCount() {
        return 1 + addressBits + dataBits;
    }

    @Override
    boolean isOutputEnabled() {
        return getNodeVoltage(0) < getThreshold();
    }

    @Override
    boolean isWriteEnabled() {
        return false;
    }

    @Override
    int getDumpType() {
        return 443;
    }

    @Override
    public String getJsonTypeName() {
        return "ROM";
    }
}
