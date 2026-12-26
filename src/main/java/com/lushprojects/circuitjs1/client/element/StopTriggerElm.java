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

import com.lushprojects.circuitjs1.client.Choice;
import com.lushprojects.circuitjs1.client.Font;
import com.lushprojects.circuitjs1.client.Graphics;

import com.lushprojects.circuitjs1.client.StringTokenizer;
import com.lushprojects.circuitjs1.client.dialog.EditInfo;
import com.lushprojects.circuitjs1.client.util.Locale;

/** Stops the simulation when its voltage crosses a level, contract SP_EIO_02_04. */
public class StopTriggerElm extends CircuitElm {
    double triggerVoltage;
    boolean triggered, stopped;
    double delay, triggerTime;
    int type;
    /** How long the voltage must stay beyond the level to count, and how many such times stop the simulation. */
    double requiredDuration;
    int requiredCount = 1;
    /** The voltage was on the near side since the watch began or since it was counted last: the next crossing counts. */
    private boolean armed;
    /** The voltage is beyond the level since {@link #crossingTime}, and not counted yet. */
    private boolean crossed;
    private double crossingTime;
    private int crossings;

    public StopTriggerElm(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy);
        triggerVoltage = 1;
    }

    public StopTriggerElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f,
            StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f);
        triggerVoltage = Double.parseDouble(st.nextToken());
        type = Integer.parseInt(st.nextToken());
        delay = Double.parseDouble(st.nextToken());
        if (st.hasMoreTokens())
            requiredDuration = Math.max(0, Double.parseDouble(st.nextToken()));
        if (st.hasMoreTokens())
            requiredCount = Math.max(1, (int) Double.parseDouble(st.nextToken()));
    }

    public String dump() {
        String s = dumpValues(super.dump(), triggerVoltage, type, delay);
        // older versions ignore these
        return requiredDuration == 0 && requiredCount == 1 ? s : dumpValues(s, requiredDuration, requiredCount);
    }

    public void reset() {
        super.reset();
        stopped = false;
        restartWatch();
    }

    /** Forgets what was seen: a voltage that is beyond the level now has to leave it first. */
    private void restartWatch() {
        triggered = armed = crossed = false;
        crossings = 0;
    }

    private boolean isBeyondLevel() {
        double v = getNodeVoltage(0);
        return type == 0 ? v >= triggerVoltage : v <= triggerVoltage;
    }

    int getDumpType() {
        return 408;
    }

    public int getPostCount() {
        return 1;
    }

    public void setPoints() {
        super.setPoints();
        // geom() initializes leads
        double dn = getDn();
        interpPoint(geom().getPoint1(), geom().getPoint2(), geom().getLead1(), leadFraction(8, dn));
    }

    /**
     * [SP_AGA_03_13] the "trigger" label beyond the stem, bold while highlighted or fired. Fonts
     * from simulated state are laid out unfired: only the painting passes the fired state.
     */
    @Override
    public void layoutTexts(TextLayout out, boolean highlighted) {
        layoutTrigger(out, highlighted, false);
    }

    private void layoutTrigger(TextLayout out, boolean highlighted, boolean fired) {
        layoutLabel(out, Locale.LS("trigger"), geom().getPoint1(), geom().getLead1(),
                new Font("SansSerif", highlighted || fired ? Font.BOLD : 0, 14), 0);
    }

    public void draw(Graphics g) {
        g.save();
        boolean selected = needsHighlight() || stopped;
        g.setColor(selected ? selectColor() : foregroundColor());
        setBbox(geom().getPoint1(), geom().getLead1(), 0);
        PaintingTextLayout t = newPaintingLayout(g);
        layoutTrigger(t, isLayoutHighlighted(), stopped);
        t.paint(0);
        setVoltageColor(g, getNodeVoltage(0));
        if (selected)
            g.setColor(selectColor());
        drawThickLine(g, geom().getPoint1(), geom().getLead1());
        drawPosts(g);
        g.restore();
    }

    public void stepFinished() {
        stopped = false;
        if (isDcAnalysis())
            return;
        double t = simulator().t;
        if (!isBeyondLevel()) {
            armed = true;
            crossed = false;
        } else if (armed) {
            if (!crossed) {
                crossed = true;
                crossingTime = t;
            }
            if (t - crossingTime >= requiredDuration) {
                armed = crossed = false;
                crossings++;
                if (!triggered && crossings >= requiredCount) {
                    triggered = true;
                    triggerTime = t;
                }
            }
        }
        if (triggered && t >= triggerTime + delay) {
            triggered = false;
            crossings = 0;
            stopped = true;
            // clears the running flag; an agent run of the document ends with stop_trigger
            circuitDocument.stopTriggerFired(this);
        }
    }

    double getVoltageDiff() {
        return getNodeVoltage(0);
    }

    public void getInfo(String arr[]) {
        arr[0] = "stop trigger";
        arr[1] = "V = " + getVoltageText(getNodeVoltage(0));
        arr[2] = "Vtrigger = " + getVoltageText(triggerVoltage);
        arr[3] = (triggered) ? ("stopping in " + getUnitText(triggerTime + delay - simulator().t, "s"))
                : (stopped) ? "stopped" : armed || !isBeyondLevel() ? "waiting" : "waiting for the next crossing";
        if (!triggered && !stopped && requiredCount > 1)
            arr[3] += " (" + crossings + "/" + requiredCount + ")";
    }

    public EditInfo getEditInfo(int n) {
        if (n == 0) {
            EditInfo ei = new EditInfo("Voltage", triggerVoltage);
            return ei;
        }
        if (n == 1) {
            EditInfo ei = new EditInfo("Trigger Type", type, -1, -1);
            ei.choice = new Choice();
            ei.choice.add(">=");
            ei.choice.add("<=");
            ei.choice.select(type);
            return ei;
        }
        if (n == 2) {
            EditInfo ei = new EditInfo("Delay (s)", delay);
            return ei;
        }
        if (n == 3)
            return new EditInfo("Required Duration (s)", requiredDuration);
        if (n == 4)
            return new EditInfo("Required Count", requiredCount, -1, -1).setDimensionless();
        return null;
    }

    public void setEditValue(int n, EditInfo ei) {
        if (n == 0)
            setCondition(ei.value, type, requiredDuration, requiredCount);
        if (n == 1)
            setCondition(triggerVoltage, ei.choice.getSelectedIndex(), requiredDuration, requiredCount);
        if (n == 2)
            delay = ei.value;
        if (n == 3)
            setCondition(triggerVoltage, type, ei.value, requiredCount);
        if (n == 4)
            setCondition(triggerVoltage, type, requiredDuration, (int) ei.value);
    }

    /** A new condition starts a new watch: moving the level across a steady voltage is no crossing. */
    private void setCondition(double voltage, int newType, double duration, int count) {
        if (duration < 0)
            duration = requiredDuration;
        if (count < 1)
            count = requiredCount;
        if (voltage == triggerVoltage && newType == type && duration == requiredDuration && count == requiredCount)
            return;
        triggerVoltage = voltage;
        type = newType;
        requiredDuration = duration;
        requiredCount = count;
        restartWatch();
    }

    @Override
    public String getJsonTypeName() {
        return "StopTrigger";
    }

    @Override
    public java.util.Map<String, Object> getJsonProperties() {
        java.util.Map<String, Object> props = super.getJsonProperties();
        props.put("trigger_voltage", getJsonUnitText(triggerVoltage, "V"));
        props.put("trigger_type", type == 0 ? ">=" : "<=");
        props.put("delay", getJsonUnitText(delay, "s"));
        props.put("required_duration", getJsonUnitText(requiredDuration, "s"));
        props.put("required_count", requiredCount);
        return props;
    }

    @Override
    public void applyJsonProperties(java.util.Map<String, Object> properties) {
        super.applyJsonProperties(properties);
        String t = getJsonString(properties, "trigger_type", null);
        setCondition(getJsonDouble(properties, "trigger_voltage", triggerVoltage),
                ">=".equals(t) ? 0 : "<=".equals(t) ? 1 : type,
                getJsonDouble(properties, "required_duration", requiredDuration),
                getJsonInt(properties, "required_count", requiredCount));
        delay = getJsonDouble(properties, "delay", delay);
    }

    @Override
    public String[] getJsonPinNames() {
        return new String[] { "in" };
    }

    @Override
    boolean writeSpice(SpiceSheet sheet) {
        return true;
    }
}
