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
import com.lushprojects.circuitjs1.client.CircuitModels;

import com.google.gwt.user.client.Window;
import com.google.gwt.user.client.ui.Button;
import com.lushprojects.circuitjs1.client.Choice;
import com.lushprojects.circuitjs1.client.CustomLogicModel;
import com.lushprojects.circuitjs1.client.Diode;
import com.lushprojects.circuitjs1.client.DiodeModel;
import com.lushprojects.circuitjs1.client.Graphics;
import com.lushprojects.circuitjs1.client.Point;
import com.lushprojects.circuitjs1.client.Polygon;
import com.lushprojects.circuitjs1.client.StringTokenizer;
import com.lushprojects.circuitjs1.client.dialog.EditInfo;
import com.lushprojects.circuitjs1.client.io.ModelSpecCodec;
import com.lushprojects.circuitjs1.client.util.Locale;

import java.util.Vector;

public class DiodeElm extends CircuitElm {
    Diode diode;
    static final int FLAG_FWDROP = 1;
    static final int FLAG_MODEL = 2;
    String modelName;
    DiodeModel model;
    static String lastModelName = "default";
    /** Model name of the last setup that named no catalogue entry, else null. */
    private String unresolvedModelName;
    /** Model name before a JSON load set an unresolved one (what dropUnresolvedModel returns to). */
    private String fallbackModelName;
    boolean hasResistance;
    int diodeEndNode;

    public DiodeElm(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy);
        // the last used model may be another circuit's own
        modelName = DiodeModel.hasModel(lastModelName) ? lastModelName : "default";
        diode = new Diode(simulator());
        setup();
    }

    public DiodeElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f,
                    StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f);
        final double defaultdrop = .805904783;
        diode = new Diode(simulator());
        double fwdrop = defaultdrop;
        double zvoltage = 0;
        if ((f & FLAG_MODEL) != 0) {
            modelName = CircuitModels.loadedName(ModelSpecCodec.DIODE, CustomLogicModel.unescape(st.nextToken()));
        } else {
            if ((f & FLAG_FWDROP) > 0) {
                try {
                    fwdrop = parseDouble(st.nextToken());
                } catch (Exception e) {
                }
            }
            model = DiodeModel.getModelWithParameters(fwdrop, zvoltage);
            modelName = model.name;
//	    CirSim.console("model name wparams = " + modelName);
        }
        setup();
    }

    @Override
    public String getIdPrefix() {
        return "D";
    }

    public boolean nonLinear() {
        return true;
    }

    void setup() {
//	CirSim.console("setting up for model " + modelName + " " + model);
        // [SP_AGA_03_03] remembered before the fallback below replaces or registers the name
        unresolvedModelName = DiodeModel.hasModel(modelName) ? null : modelName;
        model = DiodeModel.getModelWithNameOrCopy(modelName, model);
        modelName = model.name;   // in case we couldn't find that model
        diode.setup(model);
        hasResistance = (model.seriesResistance > 0);
        diodeEndNode = (hasResistance) ? 2 : 1;
        allocNodes();
    }

    public int getInternalNodeCount() {
        return hasResistance ? 1 : 0;
    }

    public void updateModels() {
        setup();
    }

    int getDumpType() {
        return 'd';
    }

    @Override
    protected int getDumpFlags() {
        // the dump always carries the model name
        return super.getDumpFlags() | FLAG_MODEL;
    }

    public String dump() {
        flags = getDumpFlags();
/*	if (modelName == null) {
	    sim.console("model name is null??");
	    modelName = "default";
	}*/
        return dumpValues(super.dump(), CustomLogicModel.escape(modelName));
    }

    public String dumpModel() {
        if (model.builtIn || model.isDumped())
            return null;
        return model.dump();
    }

    final int hs = 8;
    Polygon poly;
    Point cathode[];

    public void setPoints() {
        super.setPoints();
        calcLeads(16);
        ElmGeometry geom = geom();
        Point lead1 = geom.getLead1();
        Point lead2 = geom.getLead2();
        cathode = newPointArray(2);
        Point pa[] = newPointArray(2);
        interpPoint2(lead1, lead2, pa[0], pa[1], 0, hs);
        interpPoint2(lead1, lead2, cathode[0], cathode[1], 1, hs);
        poly = createPolygon(pa[0], pa[1], lead2);
    }

    public void draw(Graphics g) {
        drawDiode(g);
        doDots(g);
        drawPosts(g);
    }

    public void reset() {
        diode.reset();
        setNodeVoltageDirect(0, 0);
        setNodeVoltageDirect(1, 0);
        curcount = 0;
        if (hasResistance)
            setNodeVoltageDirect(2, 0);
    }

    void drawDiode(Graphics g) {
        ElmGeometry geom = geom();
        setBbox(geom.getPoint1(), geom.getPoint2(), hs);

        double v1 = getNodeVoltage(0);
        double v2 = getNodeVoltage(1);

        draw2Leads(g);

        // draw arrow thingy
        setVoltageColor(g, v1);
        setPowerColor(g, true);
        g.fillPolygon(poly);

        // draw thing arrow is pointing to
        setVoltageColor(g, v2);
        setPowerColor(g, true);
        drawThickLine(g, cathode[0], cathode[1]);
    }

    public void stamp() {
        if (hasResistance) {
            // create diode from node 0 to internal node
            diode.stamp(getNode(0), getNode(2));
            // create resistor from internal node to node 1
            simulator().stampResistor(getNode(1), getNode(2), model.seriesResistance);
        } else
            // don't need any internal nodes if no series resistance
            diode.stamp(getNode(0), getNode(1));
    }

    public void doStep() {
        diode.doStep(getNodeVoltage(0) - getNodeVoltage(diodeEndNode));
    }

    void calculateCurrent() {
        current = diode.calculateCurrent(getNodeVoltage(0) - getNodeVoltage(diodeEndNode));
    }

    public void getInfo(String arr[]) {
        if (model.oldStyle)
            arr[0] = "diode";
        else
            arr[0] = Locale.LS("diode") + " (" + modelName + ")";
        arr[1] = "I = " + getCurrentText(getCurrent());
        arr[2] = "Vd = " + getVoltageText(getVoltageDiff());
        arr[3] = "P = " + getUnitText(getPower(), "W");
        if (model.oldStyle)
            arr[4] = "Vf = " + getVoltageText(model.fwdrop);
    }

    Vector<DiodeModel> models;

    public EditInfo getEditInfo(int n) {
        if (n == 0) {
            EditInfo ei = new EditInfo("Model", 0, -1, -1);
            models = DiodeModel.getModelList(this instanceof ZenerElm);
            ei.choice = new Choice();
            int i;
            for (i = 0; i != models.size(); i++) {
                DiodeModel dm = models.get(i);
                ei.choice.add(dm.getDescription());
                if (dm == model)
                    ei.choice.select(i);
            }
            return ei;
        }
        if (n == 1) {
            EditInfo ei = new EditInfo("", 0, -1, -1);
            ei.button = new Button(Locale.LS("Create New Simple Model"));
            return ei;
        }
        if (n == 2) {
            EditInfo ei = new EditInfo("", 0, -1, -1);
            ei.button = new Button(Locale.LS("Create New Advanced Model"));
            return ei;
        }
        if (n == 3) {
            if (model.readOnly)
                return null;
            EditInfo ei = new EditInfo("", 0, -1, -1);
            ei.button = new Button(Locale.LS("Edit Model"));
            return ei;
        }
        return null;
    }

    public void newModelCreated(DiodeModel dm) {
        model = dm;
        modelName = model.name;
        setup();
    }

    public void setEditValue(int n, EditInfo ei) {
        if (n == 0) {
            model = models.get(ei.choice.getSelectedIndex());
            modelName = model.name;
            setup();
            ei.newDialog = true;
            return;
        }
        if (n == 1 || n == 2) {
            DiodeModel newModel = new DiodeModel(model);
            newModel.setSimple(n == 1);
            if (newModel.isSimple())
                newModel.setForwardVoltage();
            circuitDocument.getDialogManager().showEditDiodeModelDialog(newModel, this);
            return;
        }
        if (n == 3) {
            if (model.readOnly) {
                // probably never reached
                Window.alert(Locale.LS("This model cannot be modified.  Change the model name to allow customization."));
                return;
            }
            if (model.isSimple())
                model.setForwardVoltage();
            circuitDocument.getDialogManager().showEditDiodeModelDialog(model, null);
            return;
        }
    }

    public int getShortcut() {
        return 'd';
    }

    void setLastModelName(String n) {
        lastModelName = n;
    }

    public void stepFinished() {
        // stop for huge currents that make simulator act weird
        if (!Double.isFinite(current) || Math.abs(current) > 1e12) {
            simulator().converged = false;
            if (!Double.isFinite(current))
                current = 0;
            else
                current = (current < 0) ? -1e12 : 1e12;
        }
    }

    @Override
    public void setCircuitDocument(com.lushprojects.circuitjs1.client.CircuitDocument circuitDocument) {
        super.setCircuitDocument(circuitDocument);
        diode.setSimulator(circuitDocument.simulator);
    }

    @Override
    public String[] getJsonPinNames() {
        return new String[] {"anode", "cathode"};
    }

    @Override
    public java.util.Map<String, Object> getJsonProperties() {
        java.util.Map<String, Object> props = super.getJsonProperties();
        if (!"default".equals(modelName)) {
            props.put("model", modelName);
        }
        return props;
    }

    // [SP_AGA_03_03] "Model names": `model` names a diode model of the session catalogue
    @Override
    public String getJsonModelCatalogue(String key) {
        return "model".equals(key) ? "diode" : super.getJsonModelCatalogue(key);
    }

    @Override
    public String getUnresolvedModelName() {
        return unresolvedModelName;
    }

    @Override
    public boolean retryUnresolvedModel() {
        if (unresolvedModelName == null || !DiodeModel.hasModel(unresolvedModelName)) {
            return unresolvedModelName == null;
        }
        modelName = unresolvedModelName;
        setup();
        return true;
    }

    @Override
    public void dropUnresolvedModel() {
        if (unresolvedModelName == null || fallbackModelName == null) {
            return;
        }
        DiodeModel.removeFallback(unresolvedModelName, model);
        modelName = fallbackModelName;
        model = null;
        setup();
    }

    // [SP_AGA_03_03] keys getJsonProperties() writes only when they differ from these defaults
    @Override
    public java.util.Map<String, Object> getJsonConditionalProperties() {
        java.util.Map<String, Object> props = super.getJsonConditionalProperties();
        props.put("model", "default");
        return props;
    }

    @Override
    public void applyJsonProperties(java.util.Map<String, Object> properties) {
        super.applyJsonProperties(properties);
        String model = getJsonString(properties, "model", "default");
        if (model != null && !model.isEmpty()) {
            String before = modelName;
            modelName = CircuitModels.loadedName(ModelSpecCodec.DIODE, model);
            setup();
            fallbackModelName = unresolvedModelName != null ? before : null;
        }
    }

    @Override
    public java.util.Map<String, Object> getJsonState() {
        java.util.Map<String, Object> state = super.getJsonState();
        if (state == null) {
            state = new java.util.LinkedHashMap<>();
        }
        // Export diode current
        if (Double.isFinite(current)) {
            state.put("current", current);
        }
        return state;
    }

    @Override
    public void applyJsonState(java.util.Map<String, Object> state) {
        super.applyJsonState(state);
        if (state != null) {
            current = getJsonDouble(state, "current", 0);
        }
    }

    @Override
    boolean writeSpice(SpiceSheet sheet) {
        sheet.diode(sheet.net(0), sheet.net(1), getSpiceModel(model, null));
        return true;
    }

    /** The values of a diode model in SPICE; {@code more} is null or further values. */
    static SpiceSheet.DiodeElmModel getSpiceModel(DiodeModel model, String more) {
        StringBuilder s = new StringBuilder("IS=").append(SpiceSheet.value(model.saturationCurrent));
        s.append(" N=").append(SpiceSheet.value(model.emissionCoefficient));
        if (model.seriesResistance > 0) {
            s.append(" RS=").append(SpiceSheet.value(model.seriesResistance));
        }
        if (model.breakdownVoltage > 0) {
            // as Diode.setup(): 5 mA at the breakdown voltage
            s.append(" BV=").append(SpiceSheet.value(model.breakdownVoltage)).append(" IBV=5m NBV=1");
        }
        if (more != null) {
            s.append(' ').append(more);
        }
        return new SpiceSheet.DiodeElmModel(model.name, s.toString());
    }
}
