package com.lushprojects.circuitjs1.client.element;

import com.lushprojects.circuitjs1.client.CircuitDocument;
import com.lushprojects.circuitjs1.client.CircuitModels;

import com.google.gwt.user.client.Window;
import com.google.gwt.user.client.ui.Button;
import com.lushprojects.circuitjs1.client.Choice;
import com.lushprojects.circuitjs1.client.CustomCompositeModel;
import com.lushprojects.circuitjs1.client.CustomLogicModel;
import com.lushprojects.circuitjs1.client.ExtListEntry;
import com.lushprojects.circuitjs1.client.Graphics;
import com.lushprojects.circuitjs1.client.Rectangle;
import com.lushprojects.circuitjs1.client.StringTokenizer;
import com.lushprojects.circuitjs1.client.dialog.EditInfo;
import com.lushprojects.circuitjs1.client.io.ModelSpecCodec;
import com.lushprojects.circuitjs1.client.io.ModelTransfer;
import com.lushprojects.circuitjs1.client.util.Locale;

import java.util.Vector;

// instances of subcircuits

public class CustomCompositeElm extends CompositeElm {
    String modelName;
    CustomCompositeChipElm chip;
    int postCount;
    int inputCount, outputCount;
    CustomCompositeModel model;
    public static String lastModelName = "default";
    /** [SP_AGA_03_03] Model name of the last JSON load that named no catalogue entry, else null. */
    private String unresolvedModelName;
    static final int FLAG_SMALL = 2;

    public CustomCompositeElm(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy);

        // use last model as default when creating new element in UI.
        // use default otherwise, to avoid infinite recursion when creating nested
        // subcircuits.
        // the last used model may be another circuit's own
        modelName = (xx == 0 && yy == 0) || CustomCompositeModel.findEntry(lastModelName) == null ? "default" : lastModelName;

        flags |= FLAG_ESCAPE;
        // Note: displaySettings() may not be available during factory registration
        // Small grid flag will be set when element is placed on canvas if needed
        updateModels();
    }

    public CustomCompositeElm(CircuitDocument circuitDocument, int xx, int yy, String name) {
        super(circuitDocument, xx, yy);
        modelName = name;
        flags |= FLAG_ESCAPE;
        // Note: displaySettings() may not be available during factory registration
        updateModels();
    }

    public CustomCompositeElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f,
            StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f);
        modelName = CircuitModels.loadedName(ModelSpecCodec.SUBCIRCUIT, CustomLogicModel.unescape(st.nextToken()));
        updateModels(st);
    }

    public String dump() {
        // insert model name before the elements
        String s = super.dumpWithMask(0);
        s += " " + CustomLogicModel.escape(modelName);
        s += dumpElements();
        return s;
    }

    public String dumpModel() {
        String modelStr = "";

        // dump models of all children
        for (int i = 0; i < compElmList.size(); i++) {
            CircuitElm ce = compElmList.get(i);
            String m = ce.dumpModel();
            if (m != null && !m.isEmpty()) {
                if (!modelStr.isEmpty())
                    modelStr += "\n";
                modelStr += m;
            }
        }
        if (model.isDumped())
            return modelStr;

        // dump our model
        if (!modelStr.isEmpty())
            modelStr += "\n";
        modelStr += model.dump();

        return modelStr;
    }

    /** [SP_AGA_03_13] The subcircuit draws through its chip: the chip's layout is its layout. */
    @Override
    public void layoutTexts(TextLayout out, boolean highlighted) {
        if (chip != null)
            chip.layoutTexts(out, highlighted);
    }

    /** [SP_AGA_03_13] Covered exactly when the chip it draws through is covered. */
    @Override
    public boolean textLayoutCovered() {
        return chip == null || chip.textLayoutCovered();
    }

    public void draw(Graphics g) {
        int i;
        for (i = 0; i != postCount; i++) {
            chip.setNodeVoltageDirect(i, getPostVoltage(i));
            chip.pins[i].current = getCurrentIntoNode(i);
        }
        chip.setSelected(needsHighlight());
        chip.draw(g);
        Rectangle r = chip.geom().getBoundingBox();
        geom().getBoundingBox().setBounds(r.x, r.y, r.width, r.height);
    }

    public void setPoints() {
        chip = new CustomCompositeChipElm(circuitDocument, getX(), getY());
        chip.setEndpoints(getX(), getY(), getX2(), getY2());
        chip.flags = (flags & (ChipElm.FLAG_FLIP_X | ChipElm.FLAG_FLIP_Y | ChipElm.FLAG_FLIP_XY));
        if (getX2() - getX() > model.sizeX * 16 && this == circuitEditor().dragElm)
            flags &= ~FLAG_SMALL;
        chip.setSize((flags & FLAG_SMALL) != 0 ? 1 : 2);
        chip.setLabel((model.flags & CustomCompositeModel.FLAG_SHOW_LABEL) != 0 ? model.name : null);

        chip.sizeX = model.sizeX;
        chip.sizeY = model.sizeY;
        chip.allocPins(postCount);
        int i;
        for (i = 0; i != postCount; i++) {
            ExtListEntry pin = model.extList.get(i);
            chip.setPin(i, pin.pos, pin.side, pin.name);
        }

        chip.setPoints();
        for (i = 0; i != getPostCount(); i++)
            setPost(i, chip.getPost(i));
    }

    public void updateModels() {
        updateModels(null);
    }

    public void flipX(int center2, int count) {
        flags ^= ChipElm.FLAG_FLIP_X;
        if (count != 1) {
            int xs = (chip.flippedSizeX + 1) * chip.cspc2;
            int newX = center2 - getX() - xs;
            int newX2 = center2 - getX2();
            geom().setEndpoints(newX, getY(), newX2, getY2());
        }
        setPoints();
    }

    public void flipY(int center2, int count) {
        flags ^= ChipElm.FLAG_FLIP_Y;
        if (count != 1) {
            int xs = (chip.flippedSizeY - 1) * chip.cspc2;
            int newY = center2 - getY() - xs;
            int newY2 = center2 - getY2();
            geom().setEndpoints(getX(), newY, getX2(), newY2);
        }
        setPoints();
    }

    boolean isFlippedX() {
        return (flags & ChipElm.FLAG_FLIP_X) != 0;
    }

    boolean isFlippedY() {
        return (flags & ChipElm.FLAG_FLIP_Y) != 0;
    }

    public void flipXY(int xmy, int count) {
        flags ^= ChipElm.FLAG_FLIP_XY;

        // FLAG_FLIP_XY is applied first. So need to swap X and Y
        if (isFlippedX() != isFlippedY())
            flags ^= ChipElm.FLAG_FLIP_X | ChipElm.FLAG_FLIP_Y;

        if (count != 1) {
            geom().translate(chip.cspc2, 0);
            super.flipXY(xmy, count);
            geom().translate(-chip.cspc2, 0);
        } else {
            super.flipXY(xmy, count);
        }
        setPoints();
    }

    public void updateModels(StringTokenizer st) {
        CustomCompositeModel named = CustomCompositeModel.getModelWithName(modelName);
        if (named == null)
            return;
        // [SP_SHM_02_07] the session's subcircuit keeps its inner models in a circuit that has others of their names
        model = ModelTransfer.forBoundCircuit(named);
        applyModel(st);
    }

    /**
     * [SP_AGA_01_13] "Inner references": builds the elements of {@code m}, a model that no
     * catalogue holds yet, exactly as an instance of it builds them (validation trial; the element
     * is discarded). Nested subcircuit and other models are looked up in the session catalogues.
     *
     * @throws RuntimeException when the model's node list or element dumps do not load
     */
    public static void trialLoad(CircuitDocument circuitDocument, CustomCompositeModel m) {
        new CustomCompositeElm(circuitDocument, m);
    }

    private CustomCompositeElm(CircuitDocument circuitDocument, CustomCompositeModel m) {
        super(circuitDocument, 0, 0);
        modelName = m.name;
        flags |= FLAG_ESCAPE;
        model = m;
        applyModel(null);
    }

    /** [SP_IOF_02_08] An instance of the same model with the settings of its definition. */
    public CustomCompositeElm createAsDefined() {
        return new CustomCompositeElm(circuitDocument, model);
    }

    /** Builds the elements and posts of {@link #model} (from {@code st}, or its own element dumps). */
    private void applyModel(StringTokenizer st) {
        postCount = model.extList.size();
        int externalNodes[] = new int[postCount];
        int i;
        for (i = 0; i != postCount; i++)
            externalNodes[i] = model.extList.get(i).node;
        if (st == null)
            st = new StringTokenizer(model.elmDump, " ");
        loadComposite(st, model.nodeList, externalNodes);
        allocNodes();
        setPoints();
    }

    public int getPostCount() {
        return postCount;
    }

    Vector<CustomCompositeModel> models;

    public EditInfo getEditInfo(int n) {
        // the subcircuits of built-in chips (~...) cannot be changed; "default" only stands for a choice
        if (model.isInternal())
            n += 2;

        if (n == 0) {
            EditInfo ei = new EditInfo(EditInfo.makeLink("subcircuits.html", "Model Name"), 0, -1, -1);
            models = CustomCompositeModel.getModelList();
            ei.choice = new Choice();
            int i;
            for (i = 0; i != models.size(); i++) {
                CustomCompositeModel ccm = models.get(i);
                ei.choice.add(ccm.name);
                if (ccm == model)
                    ei.choice.select(i);
            }
            return ei;
        }
        if (n == 1) {
            EditInfo ei = new EditInfo("", 0, -1, -1);
            ei.button = new Button(Locale.LS("Edit Pin Layout"));
            return ei;
        }
        if (n == 2 && model.canLoadModelCircuit()) {
            EditInfo ei = new EditInfo("", 0, -1, -1);
            ei.button = new Button(Locale.LS("Load Model Circuit"));
            return ei;
        }
        return null;
    }

    public void setEditValue(int n, EditInfo ei) {
        if (model.isInternal())
            n += 2;
        if (n == 0) {
            model = models.get(ei.choice.getSelectedIndex());
            lastModelName = modelName = model.name;
            updateModels();
            setPoints();
            return;
        }
        if (n == 1) {
            if (model.name.equals("default")) {
                Window.alert(Locale.LS("Can't edit this model."));
                return;
            }
            circuitDocument.getDialogManager().showEditCompositeModelDialog(model);
            return;
        }
        if (n == 2) {
            cirSim().getActiveDocument().circuitLoader.readCircuit(model.modelCircuit);
            circuitDocument.getDialogManager().closeDialog();
        }
    }

    int getDumpType() {
        return 410;
    }

    public void getInfo(String[] arr) {
        super.getInfo(arr);
        if (model.isInternal())
            arr[0] = model.name.substring(1);
        else
            arr[0] = "subcircuit (" + model.name + ")";
        int i;
        for (i = 0; i != postCount; i++) {
            if (i + 1 >= arr.length)
                break;
            arr[i + 1] = model.extList.get(i).name + " = " + getVoltageText(getNodeVoltage(i));
        }
    }

    @Override
    public String getJsonTypeName() {
        return "Subcircuit";
    }

    @Override
    public java.util.Map<String, Object> getJsonProperties() {
        java.util.Map<String, Object> props = super.getJsonProperties();
        props.put("model_name", modelName);
        props.put("input_count", inputCount);
        props.put("output_count", outputCount);
        return props;
    }

    // [SP_AGA_01_05] exported but not applied: pin counts come from the subcircuit model
    @Override
    public java.util.Set<String> getJsonReadOnlyProperties() {
        java.util.Set<String> keys = super.getJsonReadOnlyProperties();
        keys.add("input_count");
        keys.add("output_count");
        return keys;
    }

    @Override
    public void applyJsonProperties(java.util.Map<String, Object> properties) {
        super.applyJsonProperties(properties);
        // input_count/output_count are informational only (never assigned; derived from the model)
        String name = CircuitModels.loadedName(ModelSpecCodec.SUBCIRCUIT, getJsonString(properties, "model_name", modelName));
        unresolvedModelName = null;
        if (name.equals(modelName))
            return;
        if (CustomCompositeModel.getModelWithName(name) == null) {
            // [SP_AGA_03_03] reported by an import with a report (value_adjusted on openFile)
            unresolvedModelName = name;
            // JSON does not carry subcircuit models; keep the current model rather than
            // leaving model == null (which would break setPoints/getInfo)
            if (circuitDocument != null && cirSim() != null)
                cirSim().log("JSON import: subcircuit model '" + name + "' not found, using '" + modelName + "'");
            return;
        }
        // same rebuild as the text constructor, using the model's default element dump
        modelName = name;
        updateModels();
    }

    // [SP_AGA_03_03] "Model names": `model_name` names a subcircuit model of the session
    @Override
    public String getJsonModelCatalogue(String key) {
        return "model_name".equals(key) ? "subcircuit" : super.getJsonModelCatalogue(key);
    }

    @Override
    public String getUnresolvedModelName() {
        return unresolvedModelName;
    }
}
