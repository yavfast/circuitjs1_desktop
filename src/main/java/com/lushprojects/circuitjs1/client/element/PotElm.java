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

import com.google.gwt.event.dom.client.MouseWheelEvent;
import com.google.gwt.event.dom.client.MouseWheelHandler;
import com.lushprojects.circuitjs1.client.Checkbox;
import com.lushprojects.circuitjs1.client.Font;
import com.lushprojects.circuitjs1.client.Graphics;
import com.lushprojects.circuitjs1.client.Point;
import com.lushprojects.circuitjs1.client.StringTokenizer;
import com.lushprojects.circuitjs1.client.dialog.EditInfo;
import com.lushprojects.circuitjs1.client.util.Locale;

public class PotElm extends CircuitElm implements HasBuiltInSlider, MouseWheelHandler {
    final int FLAG_SHOW_VALUES = 1;
    final int FLAG_FLIP = 2;
    final int FLAG_FLIP_OFFSET = 4;

    // Edit item driven by the Sliders dialog (see HasBuiltInSlider).
    static final int EDIT_POSITION = 3;
    // Wiper limits keep both halves non-zero (a 0-ohm resistor makes the matrix singular).
    static final double MIN_POSITION = .005;
    static final double MAX_POSITION = .995;

    double position, maxResistance, resistance1, resistance2;
    double current1, current2, current3;
    double curcount1, curcount2, curcount3;
    String sliderText;

    public PotElm(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy);
        setup();
        maxResistance = 1000;
        position = .5;
        sliderText = "Resistance";
        flags = FLAG_SHOW_VALUES;
    }

    public PotElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f,
            StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f);
        maxResistance = parseDouble(st.nextToken());
        position = parseDouble(st.nextToken());
        sliderText = st.nextToken();
        while (st.hasMoreTokens())
            sliderText += ' ' + st.nextToken();
        sliderText = sliderText.replaceAll("%2[bB]", "+");
        position = clampPosition(position);
    }

    void setup() {
    }

    public int getPostCount() {
        return 3;
    }

    int getDumpType() {
        return 174;
    }

    public Point getPost(int n) {
        return (n == 0) ? geom().getPoint1() : (n == 1) ? geom().getPoint2() : post3;
    }

    public String dump() {
        return dumpValues(super.dump(), maxResistance, position, sliderText.replaceAll("\\+", "%2B"));
    }

    static double clampPosition(double p) {
        if (Double.isNaN(p))
            return .5;
        return Math.max(MIN_POSITION, Math.min(MAX_POSITION, p));
    }

    public int getBuiltInSliderItem() {
        return EDIT_POSITION;
    }

    public String getBuiltInSliderText() {
        return sliderText;
    }

    Point post3, corner2, arrowPoint, midpoint, arrow1, arrow2;
    Point ps3, ps4;
    int bodyLen;

    @Override
    boolean hasGridPins() {
        return true;
    }

    public void setPoints() {
        super.setPoints();
        int offset = 0;
        int myLen = 0;
        int gridSize = pinGrid();
        int dx = getDx();
        int dy = getDy();
        int newX2 = getX2();
        int newY2 = getY2();
        if (abs(dx) > abs(dy) != hasFlag(FLAG_FLIP)) {
            myLen = 2 * gridSize * Integer.signum(dx) * ((((int) Math.abs(dx)) + 2 * gridSize - 1) / (2 * gridSize));
            newX2 = geom().getPoint1().x + myLen;
            offset = (dx < 0) ? dy : -dy;
            newY2 = geom().getPoint1().y;
        } else {
            myLen = 2 * gridSize * Integer.signum(dy) * ((((int) Math.abs(dy)) + 2 * gridSize - 1) / (2 * gridSize));
            if (dy != 0) {
                newY2 = geom().getPoint1().y + myLen;
                offset = (dy > 0) ? dx : -dx;
                newX2 = geom().getPoint1().x;
            }
        }
        if (offset == 0)
            offset = (hasFlag(FLAG_FLIP_OFFSET)) ? -gridSize : gridSize;
        // the stored end keeps the side and the distance of the wiper
        geom().setDrawnEnd(newX2, newY2);
        double dn = getDn();
        int bodyLen = 32;
        calcLeads(bodyLen);
        int soff = (int) ((position - .5) * bodyLen);
        // int offset2 = offset - sign(offset)*4;
        if (post3 == null) {
            post3 = new Point();
        }
        if (corner2 == null) {
            corner2 = new Point();
        }
        if (arrowPoint == null) {
            arrowPoint = new Point();
        }
        if (midpoint == null) {
            midpoint = new Point();
        }
        if (arrow1 == null) {
            arrow1 = new Point();
        }
        if (arrow2 == null) {
            arrow2 = new Point();
        }
        interpPoint(geom().getPoint1(), geom().getPoint2(), post3, .5, offset);
        interpPoint(geom().getPoint1(), geom().getPoint2(), corner2, soff / dn + .5, offset);
        interpPoint(geom().getPoint1(), geom().getPoint2(), arrowPoint, soff / dn + .5, 8 * sign(offset));
        interpPoint(geom().getPoint1(), geom().getPoint2(), midpoint, soff / dn + .5);
        double clen = abs(offset) - 8;
        interpPoint2(corner2, arrowPoint, arrow1, arrow2, (clen - 8) / clen, 8);
        if (ps3 == null) {
            ps3 = new Point();
        }
        if (ps4 == null) {
            ps4 = new Point();
        }
    }

    public void draw(Graphics g) {
        int segments = 16;
        int i;
        int ox = 0;
        int hs = displaySettings().euroResistors() ? 6 : 8;
        double v1 = getNodeVoltage(0);
        double v2 = getNodeVoltage(1);
        double v3 = getNodeVoltage(2);
        setBbox(geom().getPoint1(), geom().getPoint2(), hs);
        adjustBbox(post3, post3);
        draw2Leads(g);
        setPowerColor(g, true);
        double segf = 1. / segments;
        int divide = (int) (segments * position);
        if (!displaySettings().euroResistors()) {
            // draw zigzag
            for (i = 0; i != segments; i++) {
                int nx = 0;
                switch (i & 3) {
                    case 0:
                        nx = 1;
                        break;
                    case 2:
                        nx = -1;
                        break;
                    default:
                        nx = 0;
                        break;
                }
                double v = v1 + (v3 - v1) * i / divide;
                if (i >= divide)
                    v = v3 + (v2 - v3) * (i - divide) / (segments - divide);
                setVoltageColor(g, v);
                interpPoint(geom().getLead1(), geom().getLead2(), ps1, i * segf, hs * ox);
                interpPoint(geom().getLead1(), geom().getLead2(), ps2, (i + 1) * segf, hs * nx);
                drawThickLine(g, ps1, ps2);
                ox = nx;
            }
        } else {
            // draw rectangle
            setVoltageColor(g, v1);
            interpPoint2(geom().getLead1(), geom().getLead2(), ps1, ps2, 0, hs);
            drawThickLine(g, ps1, ps2);
            for (i = 0; i != segments; i++) {
                double v = v1 + (v3 - v1) * i / divide;
                if (i >= divide)
                    v = v3 + (v2 - v3) * (i - divide) / (segments - divide);
                setVoltageColor(g, v);
                interpPoint2(geom().getLead1(), geom().getLead2(), ps1, ps2, i * segf, hs);
                interpPoint2(geom().getLead1(), geom().getLead2(), ps3, ps4, (i + 1) * segf, hs);
                drawThickLine(g, ps1, ps3);
                drawThickLine(g, ps2, ps4);
            }
            interpPoint2(geom().getLead1(), geom().getLead2(), ps1, ps2, 1, hs);
            drawThickLine(g, ps1, ps2);
        }
        setVoltageColor(g, v3);
        drawThickLine(g, post3, corner2);
        drawThickLine(g, corner2, arrowPoint);
        drawThickLine(g, arrow1, arrowPoint);
        drawThickLine(g, arrow2, arrowPoint);
        curcount1 = updateDotCount(current1, curcount1);
        curcount2 = updateDotCount(current2, curcount2);
        curcount3 = updateDotCount(current3, curcount3);
        if (circuitEditor().dragElm != this) {
            drawDots(g, geom().getPoint1(), midpoint, curcount1);
            drawDots(g, geom().getPoint2(), midpoint, curcount2);
            drawDots(g, post3, corner2, curcount3);
            drawDots(g, corner2, midpoint, addCurCount(curcount3, distance(post3, corner2)));
        }
        drawPosts(g);

        paintTexts(g).paint(0);
    }

    /**
     * [SP_AGA_03_13] With values shown and the element's show-values flag: the two resistances
     * (as last stamped) on either side of the wiper arrow, in the units font and foreground colour.
     */
    @Override
    public void layoutTexts(TextLayout out, boolean highlighted) {
        if (displaySettings().showValues() && resistance1 > 0 && (flags & FLAG_SHOW_VALUES) != 0) {
            Point lead1 = geom().getLead1();
            Point lead2 = geom().getLead2();
            // check for vertical pot with 3rd terminal on left
            boolean reverseY = (post3.x < lead1.x && lead1.x == lead2.x);
            // check for horizontal pot with 3rd terminal on top
            boolean reverseX = (post3.y < lead1.y && lead1.x != lead2.x);
            // check if we need to swap texts (if leads are reversed, e.g. drawn right to
            // left)
            boolean rev = (lead1.x == lead2.x && lead1.y < lead2.y)
                    || (lead1.y == lead2.y && lead1.x > lead2.x);

            // draw units
            String s1 = getShortUnitText(rev ? resistance2 : resistance1, shownOhm());
            String s2 = getShortUnitText(rev ? resistance1 : resistance2, shownOhm());
            Font f = valueFont();
            int ya = f.getSize() / 2;
            int w = (int) out.measureWidth(s1, f);

            // vertical?
            if (lead1.x == lead2.x)
                out.add(new TextPlacement(s1, f, !reverseY ? arrowPoint.x + 2 : arrowPoint.x - 2 - w,
                        Math.max(arrow1.y, arrow2.y) + 5 + ya).color(foregroundColor()));
            else
                out.add(new TextPlacement(s1, f, Math.min(arrow1.x, arrow2.x) - 2 - w,
                        !reverseX ? arrowPoint.y + 4 + ya : arrowPoint.y - 4).color(foregroundColor()));

            w = (int) out.measureWidth(s2, f);
            if (lead1.x == lead2.x)
                out.add(new TextPlacement(s2, f, !reverseY ? arrowPoint.x + 2 : arrowPoint.x - 2 - w,
                        Math.min(arrow1.y, arrow2.y) - 3).color(foregroundColor()));
            else
                out.add(new TextPlacement(s2, f, Math.max(arrow1.x, arrow2.x) + 2,
                        !reverseX ? arrowPoint.y + 4 + ya : arrowPoint.y - 4).color(foregroundColor()));
        }
    }

    public void reset() {
        curcount1 = curcount2 = curcount3 = 0;
        super.reset();
    }

    void calculateCurrent() {
        if (resistance1 == 0)
            return; // avoid NaN
        current1 = (getNodeVoltage(0) - getNodeVoltage(2)) / resistance1;
        current2 = (getNodeVoltage(1) - getNodeVoltage(2)) / resistance2;
        current3 = -current1 - current2;
    }

    @Override
    public double getCurrentIntoNode(int n) {
        if (n == 0)
            return -current1;
        if (n == 1)
            return -current2;
        return -current3;
    }

    public void stamp() {
        resistance1 = maxResistance * position;
        resistance2 = maxResistance * (1 - position);
        simulator().stampResistor(getNode(0), getNode(2), resistance1);
        simulator().stampResistor(getNode(2), getNode(1), resistance2);
    }

    @Override
    public void applyStampedValues() {
        // what stamp() sets
        resistance1 = maxResistance * position;
        resistance2 = maxResistance * (1 - position);
    }

    public void getInfo(String arr[]) {
        arr[0] = "potentiometer";
        arr[1] = "Vd = " + getVoltageDText(getVoltageDiff());
        arr[2] = "R1 = " + getUnitText(resistance1, Locale.ohmString);
        arr[3] = "R2 = " + getUnitText(resistance2, Locale.ohmString);
        arr[4] = "I1 = " + getCurrentDText(current1);
        arr[5] = "I2 = " + getCurrentDText(current2);
    }

    public EditInfo getEditInfo(int n) {
        // ohmString doesn't work here on linux
        if (n == 0)
            return new EditInfo("Resistance (ohms)", maxResistance, 0, 0);
        if (n == 1) {
            EditInfo ei = new EditInfo("Slider Text", 0, -1, -1);
            ei.text = sliderText;
            return ei;
        }
        if (n == 2) {
            EditInfo ei = new EditInfo("", 0, -1, -1);
            ei.checkbox = new Checkbox("Show Values", (flags & FLAG_SHOW_VALUES) != 0);
            return ei;
        }
        if (n == EDIT_POSITION)
            return new EditInfo("Position", position, MIN_POSITION, MAX_POSITION).setDimensionless();
        return null;
    }

    public void setEditValue(int n, EditInfo ei) {
        if (n == 0)
            maxResistance = ei.value;
        if (n == 1) {
            String text = ei.textf.getText();
            if (!text.equals(sliderText)) {
                sliderText = text;
                if (circuitDocument != null)
                    circuitDocument.adjustableManager.ensureBuiltInSlider(this, true);
            }
        }
        if (n == 2)
            flags = ei.changeFlag(flags, FLAG_SHOW_VALUES);
        if (n == EDIT_POSITION) {
            position = clampPosition(ei.value);
            setPoints();
        }
    }

    public void onMouseWheel(MouseWheelEvent e) {
        if (circuitDocument != null)
            circuitDocument.adjustableManager.onBuiltInSliderWheel(this, e);
    }

    public void flipX(int c2, int count) {
        // this is only needed / only has an effect if point1 and point2 are on same
        // grid line
        flags ^= FLAG_FLIP_OFFSET;
        super.flipX(c2, count);
    }

    public void flipY(int c2, int count) {
        flags ^= FLAG_FLIP_OFFSET;
        super.flipY(c2, count);
    }

    public void flipXY(int xmy, int count) {
        int dx = getDx();
        int dy = getDy();
        if (abs(dx) == abs(dy))
            flags ^= FLAG_FLIP;
        flags ^= FLAG_FLIP_OFFSET;
        super.flipXY(xmy, count);
    }

    @Override
    public String getJsonTypeName() {
        return "Potentiometer";
    }

    @Override
    public java.util.Map<String, Object> getJsonProperties() {
        java.util.Map<String, Object> props = super.getJsonProperties();
        props.put("max_resistance", getJsonUnitText(maxResistance, "Ohm"));
        props.put("position", position);
        props.put("slider_text", sliderText);
        return props;
    }

    @Override
    public String[] getJsonPinNames() {
        return new String[] { "a", "b", "wiper" };
    }

    @Override
    public void applyJsonPinPositions(java.util.Map<String, java.util.Map<String, Integer>> pins) {
        super.applyJsonPinPositions(pins);
        Point wiper = misplacedThirdPin(pins);
        if (wiper == null) {
            return;
        }
        // The body stays on the line a-b: FLAG_FLIP selects the shorter span of the end.
        boolean row = getY2() == getY();
        int ex = row ? getX2() : wiper.x;
        int ey = row ? wiper.y : getY2();
        int oldFlags = flags;
        boolean wide = abs(ex - getX()) > abs(ey - getY());
        flags = (wide != row) ? (flags | FLAG_FLIP) : (flags & ~FLAG_FLIP);
        if (!takeEndKeepingSecondPost(ex, ey)) {
            flags = oldFlags;
        }
    }

    @Override
    public void applyJsonProperties(java.util.Map<String, Object> props) {
        super.applyJsonProperties(props);

        // Parse max resistance
        maxResistance = com.lushprojects.circuitjs1.client.io.json.UnitParser.parse(
                getJsonString(props, "max_resistance", "1 kOhm"));

        // Parse position (0.0 to 1.0, wiper limits applied)
        position = clampPosition(getJsonDouble(props, "position", 0.5));

        // Parse slider text (the Sliders dialog is rebuilt by the importer)
        sliderText = getJsonString(props, "slider_text", "Resistance");
    }

    @Override
    boolean writeSpice(SpiceSheet sheet) {
        sheet.resistor(sheet.net(0), sheet.net(2), maxResistance * position);
        sheet.resistor(sheet.net(2), sheet.net(1), maxResistance * (1 - position));
        return true;
    }
}
