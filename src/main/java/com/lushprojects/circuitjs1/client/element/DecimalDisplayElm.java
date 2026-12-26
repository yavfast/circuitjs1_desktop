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

import com.google.gwt.canvas.dom.client.Context2d;
import com.lushprojects.circuitjs1.client.Font;
import com.lushprojects.circuitjs1.client.Graphics;
import com.lushprojects.circuitjs1.client.StringTokenizer;
import com.lushprojects.circuitjs1.client.dialog.EditInfo;

public class DecimalDisplayElm extends ChipElm {
    int bitCount;

    public DecimalDisplayElm(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy);
        bitCount = 4;
        setupPins();
    }

    public DecimalDisplayElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f,
            StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f, st);
        bitCount = 4;
        try {
            bitCount = Integer.parseInt(st.nextToken());
        } catch (Exception e) {
        }
        setupPins();
    }

    String getChipName() {
        return "decimal display";
    }

    /** [SP_AGA_03_13] Not covered yet (PL_AGA Phase 16b): this class still draws text outside layoutTexts. */
    @Override
    public boolean textLayoutCovered() {
        return false;
    }

    public void draw(Graphics g) {
        drawChip(g);
        int xl = getX() + cspc + flippedSizeX * cspc;
        int yl = getY() - cspc + flippedSizeY * cspc;
        if (isFlippedXY())
            yl += ((flags & FLAG_FLIP_Y) != 0) ? -cspc / 2 : cspc / 2;
        g.save();
        g.setFont(new Font("SansSerif", 0, 10 * csize));
        int labelWidth = (int) g.measureWidth("I" + (bitCount - 1)) + 3 * csize;
        g.setFont(new Font("SansSerif", 0, 15 * csize));
        g.setColor(foregroundColor());
        g.setTextBaseline(Context2d.TextBaseline.MIDDLE);
        int i;
        int value = 0;
        for (i = 0; i < bitCount; i++) {
            if (pins[i].value) {
                value |= 1 << i;
            }
        }
        String str = String.valueOf(value);
        int w = (int) g.measureWidth(str);
        int center = xl + 5 * csize;
        // the room beside the pin labels: a number too wide for it is moved to its middle and made smaller
        int left = rectPointsX[0] + 2 * csize;
        int right = rectPointsX[2] - 2 * csize;
        if (pins[0].post.x < rectPointsX[0])
            left += labelWidth;
        else if (pins[0].post.x > rectPointsX[2])
            right -= labelWidth;
        if (center - w / 2 < left || center + w / 2 > right) {
            center = (left + right) / 2;
            if (w > right - left) {
                g.setFont(new Font("SansSerif", 0, 15 * csize * (right - left) / w));
                w = (int) g.measureWidth(str);
            }
        }
        g.drawString(str, center - w / 2, yl);
        g.restore();
    }

    public String dump() {
        return dumpValues(super.dump(), bitCount);
    }

    void setupPins() {
        sizeX = 3;
        sizeY = bitCount;
        pins = new Pin[bitCount];
        int i;
        for (i = 0; i != bitCount; i++)
            pins[i] = new Pin(bitCount - 1 - i, SIDE_W, "I" + i);
        allocNodes();
    }

    public int getPostCount() {
        return bitCount;
    }

    int getDumpType() {
        return 419;
    }

    public int getVoltageSourceCount() {
        return 0;
    }

    public EditInfo getChipEditInfo(int n) {
        if (n == 0)
            return new EditInfo("# of Bits", bitCount, 1, 8).setDimensionless();
        return super.getChipEditInfo(n);
    }

    public void setChipEditValue(int n, EditInfo ei) {
        if (n == 0 && ei.value >= 1 && ei.value <= 16) {
            bitCount = (int) ei.value;
            setupPins();
            setPoints();
            return;
        }
        super.setChipEditValue(n, ei);
    }

    @Override
    public String getJsonTypeName() {
        return "DecimalDisplay";
    }

    @Override
    public java.util.Map<String, Object> getJsonProperties() {
        java.util.Map<String, Object> props = super.getJsonProperties();
        props.put("bits", bitCount);
        return props;
    }

    @Override
    public void applyJsonProperties(java.util.Map<String, Object> properties) {
        super.applyJsonProperties(properties);
        // "bits" maps to bitCount here (needsBits() is false, so ChipElm ignores it)
        int b = getJsonInt(properties, "bits", bitCount);
        if (b >= 1 && b <= 16) {
            bitCount = b;
            setupPins();
        }
    }

    @Override
    boolean writeSpice(SpiceSheet sheet) {
        return true;
    }
}
