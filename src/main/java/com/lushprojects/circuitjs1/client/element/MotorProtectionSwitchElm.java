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
import com.google.gwt.canvas.dom.client.Context2d.LineCap;
import com.lushprojects.circuitjs1.client.CircuitSimulator;
import com.lushprojects.circuitjs1.client.Color;
import com.lushprojects.circuitjs1.client.CustomLogicModel;
import com.lushprojects.circuitjs1.client.Font;
import com.lushprojects.circuitjs1.client.Graphics;
import com.lushprojects.circuitjs1.client.Point;
import com.lushprojects.circuitjs1.client.StringTokenizer;
import com.lushprojects.circuitjs1.client.dialog.EditInfo;
import com.lushprojects.circuitjs1.client.util.Locale;

import java.util.ArrayList;

public class MotorProtectionSwitchElm extends CircuitElm {
    double resistance;
    double heats[];
    double i2t;
    Point posts[], leads[];
    double currents[], curcounts[];
    boolean blown;
    String label;
    final double blownResistance = 1e9;

    public MotorProtectionSwitchElm(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy);
        // from
        // https://m.littelfuse.com/~/media/electronics/datasheets/fuses/littelfuse_fuse_218_datasheet.pdf.pdf
        i2t = 6.73;
        resistance = .0613;
        heats = new double[3];
        currents = new double[3];
        curcounts = new double[3];
        label = "";
    }

    public MotorProtectionSwitchElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f,
            StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f);
        resistance = parseDouble(st.nextToken());
        i2t = parseDouble(st.nextToken());
        blown = parseBool(st.nextToken());
        label = "";
        try {
            label = CustomLogicModel.unescape(st.nextToken());
        } catch (Exception e) {
        }
        heats = readSavedState(st, 3);
        if (heats == null)
            heats = new double[3];
        currents = new double[3];
        curcounts = new double[3];
    }

    public String dump() {
        // "true"/"false" as in the original format (Boolean.parseBoolean readers); parseBool also takes 1/0
        String line = dumpValues(super.dump(), resistance, i2t, String.valueOf(blown), CustomLogicModel.escape(label));
        boolean warm = heats[0] != 0 || heats[1] != 0 || heats[2] != 0;
        return warm ? dumpValues(line, heats[0], heats[1], heats[2]) : line;
    }

    int getDumpType() {
        return 428;
    }

    public void reset() {
        super.reset();
        heats = new double[3];
        currents = new double[3];
        blown = false;
        setSwitchPositions();
    }

    public void setPoints() {
        super.setPoints();
        posts = new Point[6];
        leads = new Point[6];
        int i;
        for (i = 0; i != 3; i++) {
            posts[i * 2] = new Point(getX() + i * 48, getY());
            posts[i * 2 + 1] = new Point(getX() + i * 48, getY() + 192);
            leads[i * 2] = new Point(getX() + i * 48, getY() + 80);
            leads[i * 2 + 1] = new Point(getX() + i * 48, getY() + 176);
        }
    }

    public int getPostCount() {
        return 6;
    }

    public Point getPost(int n) {
        return posts[n];
    }

    Color getTempColor(Graphics g, int num) {
        Color c = getVoltageColor(g, getNodeVoltage(num * 2));
        double temp = heats[num] / i2t;
        if (temp < .3333) {
            double val = temp * 3;
            int x = (int) (255 * val);
            if (x < 0)
                x = 0;
            return new Color(x + (255 - x) * c.getRed() / 255, (255 - x) * c.getGreen() / 255,
                    (255 - x) * c.getBlue() / 255);
        }
        if (temp < .6667) {
            int x = (int) ((temp - .3333) * 3 * 255);
            if (x < 0)
                x = 0;
            return new Color(255, x, 0);
        }
        if (temp < 1) {
            int x = (int) ((temp - .6666) * 3 * 255);
            if (x < 0)
                x = 0;
            return new Color(255, 255, x);
        }
        return Color.white;
    }

    /** [SP_AGA_03_13] Not covered yet (PL_AGA Phase 16b): this class still draws text outside layoutTexts. */
    @Override
    public boolean textLayoutCovered() {
        return false;
    }

    public void draw(Graphics g) {
        int i;
        int hs = 6;
        setBbox(posts[0], posts[5], hs);
        adjustBbox(getX() - 84, getY() + 36, getX() + 2 * 48 + 24, getY() + 176); // the lever and the frames of the trips
        g.save();
        g.translate(getX(), getY());
        int spx = 48;
        g.setLineDash(4, 4);
        int squareX = -spx - 12;
        int squareY = 48 - 12;

        // dotted lines
        g.setColor(Color.lightGray);
        g.drawLine(squareX + 24 + 4, squareY + 12, 48 * 2 - (blown ? 8 : 0), squareY + 12);
        g.drawLine(squareX + 12, squareY + 24 + 4, squareX + 12, 80 + 48 + 48 / 2);
        g.drawLine(squareX + 12, 80 + 48 + 48 / 2, -spx / 2, 80 + 48 + 48 / 2);
        g.drawLine(squareX + 12, 80 + 48 / 2, -spx / 2, 80 + 48 / 2);
        g.setLineDash(0, 0);

        for (i = 0; i != 3; i++) {
            // terminal at top
            setVoltageColor(g, getNodeVoltage(i * 2));
            drawThickLine(g, i * spx, 0, i * spx, 32);
            if (blown)
                drawThickLine(g, i * spx - 4, 32, i * spx + 4, 32);
            int sw = blown ? 16 : 0;
            drawThickLine(g, i * spx - sw, 32, i * spx, 64);
            g.setLineCap(LineCap.BUTT);
            drawThickLine(g, i * spx, 64, i * spx, 80);
            g.drawLine(i * spx - 4, 16 - 4, i * spx + 4, 16 + 4);
            g.drawLine(i * spx + 4, 16 - 4, i * spx - 4, 16 + 4);
            setVoltageColor(g, getNodeVoltage(i * 2 + 1));
            drawThickLine(g, i * spx, 176, i * spx, 192);
            g.setLineCap(LineCap.ROUND);
            g.setColor(getTempColor(g, i));
            g.drawLine(i * spx, 80, i * spx, 96);
            int q = 12;
            g.drawLine(i * spx - q, 96, i * spx, 96);
            g.drawLine(i * spx - q, 96, i * spx - q, 112);
            g.drawLine(i * spx - q, 112, i * spx, 112);
            g.drawLine(i * spx, 112, i * spx, 128);
            g.setColor(Color.lightGray);
            g.setFont(new Font("serif", Font.ITALIC, 30));
            g.setTextBaseline(Context2d.TextBaseline.MIDDLE);
            g.setTextAlign(Context2d.TextAlign.CENTER);
            g.drawString("I >", i * spx, 80 + 48 + 48 / 2);
        }
        g.setColor(Color.lightGray);
        for (i = 0; i != 3; i++)
            g.drawLine(-spx / 2, 80 + 48 * i, 2 * spx + spx / 2, 80 + 48 * i);
        for (i = 0; i != 4; i++)
            g.drawLine(i * spx - spx / 2, 80, i * spx - spx / 2, 80 + 48 * 2);

        for (i = 0; i != 3; i++)
            g.drawLine(squareX + 12 * i, squareY, squareX + 12 * i, squareY + 24);
        for (i = 0; i != 3; i++)
            g.drawLine(squareX, squareY + 12 * i, squareX + 24, squareY + 12 * i);
        g.drawLine(squareX - spx / 2, squareY + 12, squareX, squareY + 12);
        g.drawLine(squareX - spx / 2, squareY, squareX - spx / 2, squareY + 24);
        g.setFont(new Font("sans-serif", Font.NORMAL, 12));
        g.setColor(Color.white);
        g.drawString(label, 120, squareY + 12);
        g.restore();
        if (!blown) {
            for (i = 0; i != 3; i++) {
                curcounts[i] = updateDotCount(currents[i], curcounts[i]);
                drawDots(g, posts[i * 2], leads[i * 2], curcounts[i]);
                drawDots(g, posts[i * 2 + 1], leads[i * 2 + 1], -curcounts[i]);
            }
        }

        setSwitchPositions();
        drawPosts(g);
    }

    void calculateCurrent() {
        int i;
        for (i = 0; i != 3; i++)
            currents[i] = (getNodeVoltage(i * 2) - getNodeVoltage(i * 2 + 1)) / (blown ? blownResistance : resistance);
    }

    public void stamp() {
        CircuitSimulator simulator = simulator();
        for (int i = 0; i != 6; i++)
            simulator.stampNonLinear(getNode(i));
        // a reset puts a contact later in the list back where the circuit was opened with it
        setSwitchPositions();
    }

    public boolean nonLinear() {
        return true;
    }

    public boolean getConnection(int n1, int n2) {
        return n1 / 2 == n2 / 2;
    }

    // those of the last finished step
    private final double[] startHeats = new double[3], startCurrents = new double[3];
    private boolean startBlown;

    @Override
    public void stepFailed() {
        System.arraycopy(startHeats, 0, heats, 0, 3);
        System.arraycopy(startCurrents, 0, currents, 0, 3);
        if (blown != startBlown) {
            blown = startBlown;
            setSwitchPositions();
        }
    }

    public void startIteration() {
        CircuitSimulator simulator = simulator();
        boolean wasBlown = blown;
        System.arraycopy(heats, 0, startHeats, 0, 3);
        System.arraycopy(currents, 0, startCurrents, 0, 3);
        startBlown = blown;
        if (isDcAnalysis())
            return;
        for (int j = 0; j != 3; j++) {
            double i = currents[j];

            // accumulate heat
            double heat = heats[j];
            heat += i * i * simulator.timeStep;

            // dissipate heat. we assume the fuse can dissipate its entire i2t in 3 seconds
            heat -= simulator.timeStep * i2t / 3;

            if (heat < 0)
                heat = 0;
            if (heat > i2t)
                blown = true;
            heats[j] = heat;
        }

        if (blown != wasBlown)
            setSwitchPositions();
    }

    // the elements beside it: those of its subcircuit when it stands in one
    private ArrayList<CircuitElm> elmList;

    @Override
    public void setParentList(ArrayList<CircuitElm> list) {
        elmList = list;
    }

    void setSwitchPositions() {
        if (elmList == null) // not analysed yet: stamp() sets them
            return;
        int switchPosition = (blown) ? 0 : 1;
        for (CircuitElm ce : elmList) {
            if (ce instanceof RelayContactElm) {
                RelayContactElm s2 = (RelayContactElm) ce;
                if (s2.label.equals(label))
                    s2.setPosition(switchPosition, RelayCoilElm.TYPE_NORMAL);
            }
        }
    }

    public void doStep() {
        CircuitSimulator simulator = simulator();
        for (int i = 0; i != 3; i++)
            simulator.stampResistor(getNode(i * 2), getNode(i * 2 + 1), blown ? blownResistance : resistance);
    }

    public void getInfo(String arr[]) {
        arr[0] = "motor protection switch";
        getBasicInfo(arr);
        arr[3] = "R = " + getUnitText(resistance, Locale.ohmString);
        arr[4] = "I2t = " + i2t;
    }

    public EditInfo getEditInfo(int n) {
        if (n == 0)
            return new EditInfo("I2t", i2t, 0, 0);
        if (n == 1)
            return new EditInfo("On Resistance", resistance, 0, 0);
        if (n == 2)
            return new EditInfo("Label (for linking)", label);
        return null;
    }

    public void setEditValue(int n, EditInfo ei) {
        if (n == 0 && ei.value > 0)
            i2t = ei.value;
        if (n == 1 && ei.value > 0)
            resistance = ei.value;
        if (n == 2)
            label = ei.textf.getText();
    }

    public double getCurrentIntoNode(int n) {
        if ((n % 2) == 1)
            return currents[n / 2];
        return -currents[n / 2];
    }

    public boolean canFlipX() {
        return false;
    }

    public boolean canFlipY() {
        return false;
    }

    @Override
    public String getJsonTypeName() {
        return "MotorProtectionSwitch";
    }

    @Override
    public java.util.Map<String, Object> getJsonProperties() {
        java.util.Map<String, Object> props = super.getJsonProperties();
        props.put("resistance", getJsonUnitText(resistance, "Ohm"));
        props.put("i2t", i2t);
        props.put("blown", blown);
        props.put("label", label);
        return props;
    }

    @Override
    public void applyJsonProperties(java.util.Map<String, Object> properties) {
        super.applyJsonProperties(properties);
        // Same validation as setEditValue: only positive values are accepted.
        double v = getJsonDouble(properties, "resistance", resistance);
        if (v > 0)
            resistance = v;
        v = getJsonDouble(properties, "i2t", i2t);
        if (v > 0)
            i2t = v;
        blown = getJsonBoolean(properties, "blown", blown);
        label = getJsonString(properties, "label", label);
    }

    @Override
    public String[] getJsonPinNames() {
        return new String[] { "L1+", "L1-", "L2+", "L2-", "L3+", "L3-" };
    }

    @Override
    public java.util.Map<String, Object> getJsonState() {
        java.util.Map<String, Object> state = super.getJsonState();
        state.put("heat0", heats[0]);
        state.put("heat1", heats[1]);
        state.put("heat2", heats[2]);
        state.put("blown", blown);
        return state;
    }

    @Override
    public void applyJsonState(java.util.Map<String, Object> state) {
        super.applyJsonState(state);
        if (state.containsKey("heat0"))
            heats[0] = ((Number) state.get("heat0")).doubleValue();
        if (state.containsKey("heat1"))
            heats[1] = ((Number) state.get("heat1")).doubleValue();
        if (state.containsKey("heat2"))
            heats[2] = ((Number) state.get("heat2")).doubleValue();
        if (state.containsKey("blown"))
            blown = (Boolean) state.get("blown");
        setSwitchPositions();
    }
}
