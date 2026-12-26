
package com.lushprojects.circuitjs1.client.element;

import com.lushprojects.circuitjs1.client.CircuitDocument;

import com.google.gwt.canvas.dom.client.CanvasGradient;
import com.google.gwt.event.dom.client.MouseWheelEvent;
import com.google.gwt.event.dom.client.MouseWheelHandler;
import com.lushprojects.circuitjs1.client.CustomLogicModel;
import com.lushprojects.circuitjs1.client.Graphics;
import com.lushprojects.circuitjs1.client.Point;
import com.lushprojects.circuitjs1.client.StringTokenizer;
import com.lushprojects.circuitjs1.client.dialog.EditInfo;
import com.lushprojects.circuitjs1.client.util.Locale;

/*Bill Collis - June 2015

datasheet for Vishay thermistor ntcle100
thermistor model
view-source:http://www.giangrandi.ch/electronics/ntc/ntc.shtml
http://www.giangrandi.ch/electronics/ntc/ntcparam.html
no heating effects
ID = 350
add id to CirSim.constructElement and part to CirSim.createCe and to CirSimcomposeMainMenu
 */
public class ThermistorNTCElm extends CircuitElm implements HasBuiltInSlider, MouseWheelHandler {
    // Edit item driven by the Sliders dialog (see HasBuiltInSlider).
    static final int EDIT_POSITION = 5;

    double position; // of the slider 0 to 1
    double resistance; // based upon slider position
    double minTempr, maxTempr; // Celsius - note min is -40, max is +150 degC
    double temperature; // calculated from slider value (0 - 1) ratios of minTempr - maxTempr
    double r25, r50; // the values that a user can input from a datsheet r 225 degc and r at 50degC
    double rneg40; // maximum resistance - will be at -40 degC
    double b25100; // constant based upon 2 values of R for 2 temperatures
    double t0 = 273.15;
    double t25 = t0 + 25;

    String sliderText;

    // constructor - when initially created
    public ThermistorNTCElm(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy);
        // setup();
        minTempr = -40;// celsius
        maxTempr = 150;
        r25 = 10000; // default 10k thermistor e.g. NTCLE100E3010 Vishay
        r50 = 3605;
        position = .34; // 25 degC for -40 to 150 degC
        // thermistor calcs
        rneg40 = calcResistance(minTempr); // for 10k ntc about 400k
        b25100 = calcB25100(); //
        temperature = temprFromSliderPos();
        resistance = calcResistance(temperature);
        sliderText = "Temperature";
    }

    // constructor - when read in from file
    public ThermistorNTCElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f,
            StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f);
        r25 = parseDouble(st.nextToken());
        r50 = parseDouble(st.nextToken());
        minTempr = parseDouble(st.nextToken());
        maxTempr = parseDouble(st.nextToken());
        position = parseDouble(st.nextToken());
        // thermistor calcs
        rneg40 = calcResistance(minTempr); // for 10k ntc about 400k
        b25100 = calcB25100(); //
        temperature = temprFromSliderPos();
        resistance = calcResistance(temperature);
        sliderText = CustomLogicModel.unescape(st.nextToken());
    }

    // void setup() {
    // }

    public int getPostCount() {
        return 2;
    }

    int getDumpType() {
        return 350;
    } // NTC thermistor

    // data for file saving - make sure it matches order of items in file input
    // constructor
    public String dump() {
        return dumpValues(super.dump(), r25, r50, minTempr, maxTempr, position, CustomLogicModel.escape(sliderText));
    }

    static double clampPosition(double p) {
        if (Double.isNaN(p))
            return 0;
        return Math.max(0, Math.min(1, p));
    }

    public int getBuiltInSliderItem() {
        return EDIT_POSITION;
    }

    public String getBuiltInSliderText() {
        return sliderText;
    }

    Point ps3, ps4;

    // called straight after constructor when txt file is loaded
    public void setPoints() {
        super.setPoints();
        calcLeads(32);
        temperature = temprFromSliderPos();
        resistance = calcResistance(temperature);
        ps3 = new Point();
        ps4 = new Point();
    }

    /** [SP_AGA_03_13] the temperature and resistance at the slider position, when values are shown */
    @Override
    public void layoutTexts(TextLayout out, boolean highlighted) {
        if (displaySettings().showValues()) {
            double tempr = temprFromSliderPos();
            String s = getShortUnitText(calcResistance(tempr), "");
            String t = Character.toString((char) 176);
            layoutValue(out, tempr + t + "C=" + s + "\u03A9", 6, 0, false);
        }
    }

    public void draw(Graphics g) { // used Resistor draw
        // int segments = 16;
        int i;
        // int ox = 0;
        int hs = 6; // is this a width
        double v1 = getNodeVoltage(0);
        double v2 = getNodeVoltage(1);
        setBbox(geom().getPoint1(), geom().getPoint2(), hs); // the two points that are there when the device is being
                                                             // created
        draw2Leads(g); // from point1 to lead1 and lead1 to point2 (lead1&2 are on the body)
        setPowerColor(g, true);
        double len = distance(geom().getLead1(), geom().getLead2());
        g.save();
        g.setLineWidth(3.0);
        g.transform(((double) (geom().getLead2().x - geom().getLead1().x)) / len,
                ((double) (geom().getLead2().y - geom().getLead1().y)) / len,
                -((double) (geom().getLead2().y - geom().getLead1().y)) / len,
                ((double) (geom().getLead2().x - geom().getLead1().x)) / len, geom().getLead1().x, geom().getLead1().y);
        CanvasGradient grad = g.createLinearGradient(0, 0, len, 0);
        grad.addColorStop(0, getVoltageColor(g, v1).getHexValue());
        grad.addColorStop(1.0, getVoltageColor(g, v2).getHexValue());
        g.setStrokeStyle(grad);
        if (!displaySettings().euroResistors()) {
            g.beginPath();
            g.moveTo(0, 0);
            for (i = 0; i < 4; i++) {
                g.lineTo((1 + 4 * i) * len / 16, hs);
                g.lineTo((3 + 4 * i) * len / 16, -hs);
            }
            g.lineTo(len, 0);
            g.stroke();

        } else {
            g.strokeRect(0, -hs, len, 2.0 * hs); // draw the box for the euro resistor
        }

        g.beginPath(); // thermistor symbol lines 0 is in the middle of the left handside of the
                       // resistor box
        g.moveTo(0 - hs, hs * 2);
        g.lineTo(hs, hs * 2);
        g.lineTo(len, -hs * 2);
        g.stroke();

        g.restore();
        if (displaySettings().showValues()) {
            temperature = temprFromSliderPos();
            resistance = calcResistance(temperature);
        }
        paintTexts(g).paint(0);
        doDots(g);
        drawPosts(g);
    }

    void calculateCurrent() {
        current = (getNodeVoltage(0) - getNodeVoltage(1)) / resistance;
    }

    public void stamp() {
        temperature = temprFromSliderPos(); // e.g. 190 - 40 for range -40 to +150
        resistance = calcResistance(temperature);
        simulator().stampResistor(getNode(0), getNode(1), resistance); // show temperature as well??
    }

    public void getInfo(String arr[]) {
        arr[0] = "thermistor";
        arr[1] = "I = " + getCurrentDText(current); // getBasicInfo(arr);
        arr[2] = "Vd = " + getVoltageDText(getVoltageDiff());
        arr[3] = "R = " + getUnitText(resistance, Locale.ohmString);
        arr[4] = "P = " + getUnitText(getPower(), "W");
        arr[5] = "T = " + getUnitText(temperature, "\u00b0C");
    }

    public EditInfo getEditInfo(int n) {
        // ohmString doesn't work here on linux
        if (n == 0)
            return new EditInfo("R at 25\u00b0C", r25, r50 + 100, 100000); // limits: r25 must be > r50
        if (n == 1)
            return new EditInfo("R at 50\u00b0C", r50, 100, r25 - 100);
        if (n == 2)
            return new EditInfo("Slider min temp (\u00b0C)", minTempr, -40, maxTempr); // limits: maxTempr must be >
                                                                                       // minTempr
        if (n == 3)
            return new EditInfo("Slider max temp (\u00b0C)", maxTempr, minTempr, 150);
        if (n == 4) {
            EditInfo ei = new EditInfo("Slider Text", 0, -1, -1);
            ei.text = sliderText;
            return ei;
        }
        if (n == EDIT_POSITION)
            return new EditInfo("Position", position, 0, 1).setDimensionless();
        return null;
    }

    // component edited
    public void setEditValue(int n, EditInfo ei) {
        if (n == 0)
            r25 = ei.value;
        if (n == 1)
            r50 = ei.value;
        if (n == 2)
            minTempr = ei.value;
        if (n == 3)
            maxTempr = ei.value;
        if (n == 4) {
            String text = ei.textf.getText();
            if (!text.equals(sliderText)) {
                sliderText = text;
                if (circuitDocument != null)
                    circuitDocument.adjustableManager.ensureBuiltInSlider(this, true);
            }
        }
        if (n == EDIT_POSITION)
            position = clampPosition(ei.value);
        rneg40 = calcResistance(minTempr);
        b25100 = calcB25100(); //
        temperature = temprFromSliderPos();
        resistance = calcResistance(temperature);
    }

    public void onMouseWheel(MouseWheelEvent e) {
        if (circuitDocument != null)
            circuitDocument.adjustableManager.onBuiltInSliderWheel(this, e);
    }

    double calcResistance(double tempr) // knowing the temperature
    {
        double arg = b25100 * ((1 / (tempr + t0)) - (1 / t25));
        arg = Math.max(-700, Math.min(700, arg));
        double r = r25 * Math.exp(arg);
        if (!Double.isFinite(r))
            r = Double.MAX_VALUE;
        return Math.round(r);
    }

    double temprFromSliderPos() // knowing slider position etc
    {
        return Math.round(position * (maxTempr - minTempr) + minTempr);
    }

    // determine constant B25100 - when knowing two R values at two temperatures
    double calcB25100() // given R25=10000 and R50=3605 B25100 will be 3932
    {
        double kelvin1 = t0 + 25;
        double kelvin2 = t0 + 50;
        return (Math.log(r25) - Math.log(r50)) / ((1 / kelvin1) - (1 / kelvin2));

    }

    @Override
    public String getJsonTypeName() {
        return "ThermistorNTC";
    }

    @Override
    public java.util.Map<String, Object> getJsonProperties() {
        java.util.Map<String, Object> props = super.getJsonProperties();
        props.put("r25", getJsonUnitText(r25, "Ohm"));
        props.put("r50", getJsonUnitText(r50, "Ohm"));
        props.put("min_temperature", minTempr);
        props.put("max_temperature", maxTempr);
        props.put("slider_text", sliderText);
        props.put("position", position);
        return props;
    }

    @Override
    public void applyJsonProperties(java.util.Map<String, Object> properties) {
        super.applyJsonProperties(properties);
        r25 = getJsonDouble(properties, "r25", r25);
        r50 = getJsonDouble(properties, "r50", r50);
        minTempr = getJsonDouble(properties, "min_temperature", minTempr);
        maxTempr = getJsonDouble(properties, "max_temperature", maxTempr);
        sliderText = getJsonString(properties, "slider_text", sliderText);
        if (properties != null && properties.containsKey("position")) {
            position = clampPosition(getJsonDouble(properties, "position", position));
        }
        // Same derived-value recomputation as the text ctor / setEditValue.
        rneg40 = calcResistance(minTempr);
        b25100 = calcB25100();
        temperature = temprFromSliderPos();
        resistance = calcResistance(temperature);
    }

    @Override
    boolean writeSpice(SpiceSheet sheet) {
        sheet.resistor(sheet.net(0), sheet.net(1), resistance);
        return true;
    }
}
