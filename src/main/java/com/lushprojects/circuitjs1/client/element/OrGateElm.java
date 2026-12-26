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

public class OrGateElm extends GateElm {
    public OrGateElm(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy);
    }

    public OrGateElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f,
            StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f, st);
    }

    String getGateName() {
        return "OR gate";
    }

    @Override
    boolean isAndFunction() {
        return false;
    }

    boolean calcFunction() {
        int i;
        boolean f = false;
        for (i = 0; i != inputCount; i++)
            f |= getInput(i);
        return f;
    }

    int getDumpType() {
        return 152;
    }

    public int getShortcut() {
        return '3';
    }

    @Override
    public String getJsonTypeName() {
        return isInverting() ? "NORGate" : "ORGate";
    }

    @Override
    String getSpiceFunction(String[] inputs) {
        StringBuilder s = new StringBuilder();
        for (String x : inputs) {
            s.append(s.length() == 0 ? "" : "*").append("(1-").append(x).append(')');
        }
        return "(1-" + s + ")";
    }
}
