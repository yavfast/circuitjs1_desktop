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

/** The output is high when the number of high inputs is even: with two inputs, when they are equal. */
public class XnorGateElm extends XorGateElm {
    public XnorGateElm(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy);
    }

    public XnorGateElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f,
                       StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f, st);
    }

    @Override
    boolean isInverting() {
        return true;
    }

    @Override
    String getGateName() {
        return "XNOR gate";
    }

    @Override
    int getDumpType() {
        return 439;
    }

    @Override
    public int getShortcut() {
        return '$';
    }

    @Override
    public String getJsonTypeName() {
        return "XNORGate";
    }
}
