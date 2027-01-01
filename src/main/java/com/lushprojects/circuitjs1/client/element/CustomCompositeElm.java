package com.lushprojects.circuitjs1.client.element;

import jsinterop.annotations.JsMethod;
import com.lushprojects.circuitjs1.client.CircuitDocument;
import com.lushprojects.circuitjs1.client.CircuitElmCreator;
import com.lushprojects.circuitjs1.client.CircuitModels;
import com.lushprojects.circuitjs1.client.CirSim;

import com.google.gwt.user.client.Window;
import com.google.gwt.user.client.ui.Button;
import com.lushprojects.circuitjs1.client.Choice;
import com.lushprojects.circuitjs1.client.CustomCompositeModel;
import com.lushprojects.circuitjs1.client.CustomLogicModel;
import com.lushprojects.circuitjs1.client.ExtListEntry;
import com.lushprojects.circuitjs1.client.Graphics;
import com.lushprojects.circuitjs1.client.Rectangle;
import com.lushprojects.circuitjs1.client.StringTokenizer;
import com.lushprojects.circuitjs1.client.SymbolFlags;
import com.lushprojects.circuitjs1.client.dialog.EditInfo;
import com.lushprojects.circuitjs1.client.io.ModelDependencies;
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
    // [SP_ELB_02_06] the definition of that name when it cannot be built; model is null then
    private CustomCompositeModel brokenModel;
    public static String lastModelName = "default";
    // [SP_ELB_02_06] the settings of the parts as the text line had them; read while the definition is
    // missing or has other parts (settingsLeftOut), and by reloadParts()
    private String savedParts = "";
    // the settings the definition had when the parts were built
    private String definedParts;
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
        s += model != null ? dumpElements() : savedParts;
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
        if (brokenModel != null) {
            // the oldest lines separate the fields of a part with '_'
            String settings = (flags & FLAG_ESCAPE) != 0 ? savedParts : savedParts.replace("_", "\\s");
            return ModelDependencies.linesToDump(modelName, brokenModel.nodeList, settings);
        }
        if (model == null || model.isDumped())
            return modelStr;

        // the models that only the definition names: the parts of this instance may have others
        String lines = ModelDependencies.linesToDump(modelName);
        if (!modelStr.isEmpty() && !lines.isEmpty())
            modelStr += "\n";
        modelStr += lines;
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

    @Override
    public Rectangle getCase() {
        return chip == null ? null : chip.getCase();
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
        if (model == null) {
            chip.setSize((flags & FLAG_SMALL) != 0 ? 1 : 2);
            chip.setLabel(modelName + "?");
            chip.sizeX = chip.sizeY = 2;
            chip.allocPins(0);
            chip.setPoints();
            Rectangle r = chip.geom().getBoundingBox();
            geom().getBoundingBox().setBounds(r.x, r.y, r.width, r.height);
            return;
        }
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
        updateModels(null, null);
    }

    /** While a text is loaded: the definition came after the line and may differ from the one known before. */
    public void reloadParts() {
        model = null;
        updateModels();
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
        updateModels(st, null);
    }

    /**
     * @param st    the settings of the parts from a text line, or null
     * @param given without {@code st}: the settings that the definition around this subcircuit has for its parts, or null
     */
    private void updateModels(StringTokenizer st, String given) {
        CustomCompositeModel named = CustomCompositeModel.getModelWithName(modelName);
        if (named == null) {
            brokenModel = null;
            if (model == null)
                keepPlace(st);
            return;
        }
        int savedFlags = flags;
        try {
            build(named, st, given);
            brokenModel = null;
        } catch (RuntimeException e) {
            if (!isOwnFault(e, named))
                throw e;
            // RULE_ERR_003: "A definition that cannot be built" - the element and the definition stay in the circuit
            CirSim.console("Subcircuit '" + modelName + "' could not be built (" + e + ")");
            model = null;
            brokenModel = CustomCompositeModel.getModelWithName(modelName); // the circuit may have got its own copy
            settingsLeftOut = false;
            flags = savedFlags;
            keepPlace(null);
        }
    }

    /**
     * @return true when {@code e} tells of the definition of this element, not of one around it that contains
     *         itself; a trial build passes everything on
     */
    private static boolean isOwnFault(RuntimeException e, CustomCompositeModel named) {
        String broken = e instanceof BrokenDefinition ? ((BrokenDefinition) e).name : named.name;
        return !trial && broken.equals(named.name) && !building.contains(broken);
    }

    /** Builds the parts by the definition {@code named}, with the parameters of {@link #updateModels(StringTokenizer, String)}. */
    private void build(CustomCompositeModel named, StringTokenizer st, String given) {
        if (st != null)
            savedParts = readParts(st);
        boolean wasMissing = getMissingSubcircuit() != null;
        boolean otherParts = false;
        if (wasMissing && model != null && st == null) {
            // the definition of a part may be there now; the settings are those of the same parts only
            otherParts = !hasPartsOf(named.nodeList);
            savedParts = otherParts ? "" : dumpElements();
        }
        // [SP_SHM_02_07] the session's subcircuit keeps its inner models in a circuit that has others of their names
        model = ModelTransfer.forBoundCircuit(named);
        if (st != null)
            applySettings(savedParts);
        else if (wasMissing) // the settings may be those of another definition of that name
            applySettings(savedParts);
        else
            applyChangedModel(given);
        settingsLeftOut |= otherParts;
    }

    /**
     * [SP_ELB_02_06] "A changed definition": the parts are there, the models may be other ones now.
     */
    private void applyChangedModel(String given) {
        if (!hasPartsOf(model.nodeList)) {
            // the settings of a line that fitted no definition so far may be those of this one
            String settings = given != null ? given : settingsLeftOut ? savedParts : "";
            if (!settingsLeftOut)
                savedParts = dumpElements();
            applySettings(settings);
            return;
        }
        if (given != null || model.elmDump.equals(definedParts)) {
            rebindParts(given != null ? given : model.elmDump);
            definedParts = model.elmDump;
            setPoints();
            return;
        }
        CustomCompositeModel before = CustomCompositeModel.createDetached(model.nodeList, definedParts, model.extList);
        before.name = model.name;
        if (!settingsLeftOut)
            savedParts = dumpElements();
        java.util.List<Object> own;
        try {
            own = getJsonParts(new CustomCompositeElm(circuitDocument, before));
        } catch (RuntimeException e) {
            // a subcircuit that the old definition uses has changed too: which settings are its own is not known
            applyModel(null);
            settingsLeftOut = true;
            return;
        }
        applyModel(null);
        if (own != null) {
            applyJsonParts(own);
            setPoints(); // the posts are new
        }
    }

    /**
     * The parts stay, with their settings and state, and look their models up again.
     *
     * @param settings what the parts have by definition, one entry per part
     */
    private void rebindParts(String settings) {
        StringTokenizer entries = new StringTokenizer(settings, " ");
        for (CircuitElm ce : compElmList) {
            String entry = entries.hasMoreTokens() ? CustomLogicModel.unescape(entries.nextToken()) : "";
            if (ce instanceof CustomCompositeElm)
                ((CustomCompositeElm) ce).updateModels(null, ((CustomCompositeElm) ce).givenParts(entry));
            else
                ce.updateModels();
        }
        reconnectParts(externalNodes());
    }

    /** @return the settings of the parts in {@code entry} (flags, name, one field per part), or null without them */
    private String givenParts(String entry) {
        CustomCompositeModel named = CustomCompositeModel.getModelWithName(modelName);
        StringTokenizer st = new StringTokenizer(entry, " ");
        if (named == null || st.countTokens() < 2)
            return null;
        st.nextToken();
        st.nextToken();
        String parts = readParts(st);
        return new StringTokenizer(parts, " ").countTokens() == new StringTokenizer(named.nodeList, "\r").countTokens()
                ? parts : null;
    }

    /** @return true when the next field of a text line belongs to a part, not to the description */
    private static boolean hasParts(StringTokenizer st) {
        String next = st.peekToken();
        return next != null && !next.startsWith("#");
    }

    /**
     * [SP_ELB_02_06] "Missing definition": the element stays in the circuit without parts and pins.
     *
     * @param st the settings of its parts, or null to leave those it has
     */
    private void keepPlace(StringTokenizer st) {
        if (st != null)
            savedParts = readParts(st);
        fitPins(0);
        setPoints();
    }

    private static String readParts(StringTokenizer st) {
        StringBuilder parts = new StringBuilder();
        while (hasParts(st))
            parts.append(' ').append(st.nextToken());
        return parts.toString();
    }

    // the settings the element was given are not of the parts its definition has
    private boolean settingsLeftOut;

    /**
     * [SP_ELB_02_06] "Settings that do not fit": the name of the subcircuit whose saved settings
     * this element, or a part of it, was built without, or null.
     */
    public String getLeftOutSettings() {
        if (settingsLeftOut)
            return modelName;
        for (CircuitElm ce : compElmList) {
            String name = ce instanceof CustomCompositeElm ? ((CustomCompositeElm) ce).getLeftOutSettings() : null;
            if (name != null)
                return name;
        }
        return null;
    }

    /** Builds the parts with these settings, or as the definition has them when they are of other parts. */
    private void applySettings(String parts) {
        settingsLeftOut = false;
        int savedFlags = flags;
        if (!parts.isEmpty()) {
            if (new StringTokenizer(parts, " ").countTokens() == new StringTokenizer(model.nodeList, "\r").countTokens()) {
                try {
                    applyModel(new StringTokenizer(parts, " "));
                    return;
                } catch (RuntimeException e) {
                    // inside a definition that is being built only the outermost instance tries again
                    if (e instanceof BrokenDefinition && !building.isEmpty())
                        throw e;
                    CirSim.console("Subcircuit '" + modelName + "': " + e);
                }
            }
            settingsLeftOut = true;
            flags = savedFlags;
            CirSim.console("The settings of subcircuit '" + modelName + "' are of other parts and were left out");
        }
        applyModel(null);
    }

    /** The definition does not build with its own settings either: nothing to fall back to. */
    private static class BrokenDefinition extends IllegalArgumentException {
        /** The subcircuit whose definition it is; it may be one inside the subcircuit that was asked for. */
        final String name;

        BrokenDefinition(String name, RuntimeException cause) {
            super(cause.getMessage() != null ? cause.getMessage() : cause.toString());
            this.name = name;
        }
    }

    /** Takes the subcircuit of that name as its definition has it; without one it keeps its place under the name. */
    @JsMethod // kept on the object for the live tests [SP_PLT_02_07]
    private void chooseModel(String name) {
        modelName = name;
        savedParts = "";
        model = null;
        updateModels();
    }

    /** @return true when nothing defines the subcircuit of that name */
    private boolean isUndefined() {
        return model == null && brokenModel == null;
    }

    @Override
    void fitPins(int count) {
        if (model != null)
            return;
        postCount = count;
        loadEmpty(count);
        allocNodes();
    }

    @Override
    public void stamp() {
        super.stamp();
        // an inner node of the definition around it may have nothing else on it: tied like an open pin
        for (int i = 0; model == null && i < postCount; i++)
            stampOpenPin(getNode(i));
    }

    @Override
    public String getMissingSubcircuit() {
        return model == null ? modelName : super.getMissingSubcircuit();
    }

    @Override
    public String getBrokenSubcircuit() {
        return brokenModel != null ? modelName : super.getBrokenSubcircuit();
    }

    /**
     * [SP_AGA_01_13] "Inner references": builds the elements of {@code m}, a model that no
     * catalogue holds yet, exactly as an instance of it builds them (validation trial; the element
     * is discarded). Nested subcircuit and other models are looked up in the session catalogues.
     *
     * @throws RuntimeException when the model's node list or element dumps do not load
     */
    public static void trialLoad(CircuitDocument circuitDocument, CustomCompositeModel m) {
        boolean before = trial;
        trial = true;
        try {
            new CustomCompositeElm(circuitDocument, m);
        } finally {
            trial = before;
        }
    }

    /** A trial build runs: a definition that cannot be built is an error, also that of a part. */
    private static boolean trial;

    /**
     * [SP_ELB_02_06] "A definition that cannot be built": builds an instance of {@code m} for trial, while a load runs.
     *
     * @return the name of the subcircuit whose definition fails ({@code m} or one it uses), or null
     */
    public static String findBrokenDefinition(CircuitDocument circuitDocument, CustomCompositeModel m) {
        // elements register or change models
        CircuitModels.Snapshot models = circuitDocument.getModels().snapshot();
        try {
            if (ModelDependencies.containsItself(m, m.name))
                return m.name;
            trialLoad(circuitDocument, m);
            return null;
        } catch (RuntimeException e) {
            CirSim.console("Subcircuit '" + m.name + "' cannot be built (" + e + ")");
            return e instanceof BrokenDefinition ? ((BrokenDefinition) e).name : m.name;
        } finally {
            models.restore();
        }
    }

    private CustomCompositeElm(CircuitDocument circuitDocument, CustomCompositeModel m) {
        super(circuitDocument, 0, 0);
        modelName = m.name;
        flags |= FLAG_ESCAPE;
        model = m;
        applyModel(null);
    }

    /**
     * [SP_IOF_02_08] An instance of the same model with the settings of its definition, or null when
     * only the settings of this one can be built.
     */
    public CustomCompositeElm createAsDefined() {
        if (model == null)
            return new CustomCompositeElm(circuitDocument, 0, 0, modelName);
        try {
            return new CustomCompositeElm(circuitDocument, model);
        } catch (RuntimeException e) {
            CirSim.console("The settings of subcircuit '" + modelName + "' are not in the JSON text (" + e + ")");
            return null;
        }
    }

    /** Builds the elements and posts of {@link #model} (from {@code st}, or its own element dumps). */
    private void applyModel(StringTokenizer st) {
        if (!building.add(model.name))
            throw new BrokenDefinition(model.name, new IllegalArgumentException("subcircuit contains itself"));
        try {
            if (st != null) {
                buildParts(st);
                return;
            }
            flags |= FLAG_ESCAPE; // definitions are written with escape()
            buildParts(new StringTokenizer(model.elmDump, " "));
        } catch (BrokenDefinition e) {
            throw e;
        } catch (RuntimeException e) {
            throw st != null ? e : new BrokenDefinition(model.name, e);
        } finally {
            building.remove(model.name);
        }
    }

    /** The subcircuits that are being built. */
    private static final java.util.HashSet<String> building = new java.util.HashSet<>();

    private void buildParts(StringTokenizer st) {
        loadComposite(st, model.nodeList, externalNodes());
        definedParts = model.elmDump;
        allocNodes();
        setPoints();
    }

    /** Takes the pins of the definition. */
    private int[] externalNodes() {
        postCount = model.extList.size();
        int[] externalNodes = new int[postCount];
        for (int i = 0; i != postCount; i++)
            externalNodes[i] = model.extList.get(i).node;
        return externalNodes;
    }

    public int getPostCount() {
        return postCount;
    }

    // ------------------------------------------------------------------ [SP_ELB_02_08] the sheet

    /** @return true when the definition says where the parts are: they can be shown at work */
    @JsMethod // kept on the object for the live tests [SP_PLT_02_07]
    public boolean canLookInside() {
        return model != null && model.layout != null && compElmList.size() > 0;
    }

    /**
     * Puts the parts where the sheet has them.
     *
     * @return the parts, with the wires, grounds, labels, texts and shapes of the sheet between them;
     *         null when the definition has no sheet
     */
    public java.util.List<CircuitElm> placeParts() {
        if (!canLookInside())
            return null;
        java.util.List<CircuitElm> sheet = new java.util.ArrayList<>();
        SymbolFlags look = symbolFlags().copy();
        LastUsedValues chosen = LastUsedValues.resetToInitial();
        try {
            int next = 0;
            for (String line : CompositeLayout.lines(model.layout)) {
                String[] f = CompositeLayout.fields(line);
                CircuitElm ce;
                if (!CompositeLayout.isPart(f)) {
                    ce = createOther(line, f);
                } else {
                    ce = compElmList.get(next++);
                    ce.takeSymbolFlags(ce.flags);
                    ce.takePlace(parseInt(f[0]), parseInt(f[1]), parseInt(f[2]), parseInt(f[3]));
                }
                sheet.add(ce);
            }
        } finally {
            chosen.restore();
            symbolFlags().set(look);
        }
        return sheet;
    }

    private CircuitElm createOther(String line, String[] f) {
        StringTokenizer st = new StringTokenizer(line, " ");
        for (int i = 0; i < 6; i++)
            st.nextToken(); // the type, the ends and the flags
        int type = f[0].length() == 1 ? f[0].charAt(0) : parseInt(f[0]);
        CircuitElm ce = CircuitElmCreator.createCe(circuitDocument, type, parseInt(f[1]), parseInt(f[2]), parseInt(f[3]),
                parseInt(f[4]), parseInt(f[5]), st);
        ce.setPoints();
        return ce;
    }

    /** @return true when there is a circuit to load: the kept one, or the sheet with the parts of the definition */
    private boolean hasCircuit() {
        return model.canLoadModelCircuit() || model.layout != null;
    }

    private String getCircuit() {
        if (model.canLoadModelCircuit())
            return model.modelCircuit;
        StringBuilder text = new StringBuilder(ModelTransfer.visibleInnerLines(model));
        StringTokenizer settings = new StringTokenizer(model.elmDump, " ");
        int next = 0;
        for (String line : CompositeLayout.lines(model.layout)) {
            if (CompositeLayout.isPart(CompositeLayout.fields(line))) {
                CircuitElm part = compElmList.get(next++);
                line = part.getDumpCode() + " " + line + " "
                        + partSettings(part.getDumpType(), CustomLogicModel.unescape(settings.nextToken()));
            }
            text.append(line).append('\n');
        }
        return text.toString();
    }

    Vector<CustomCompositeModel> models;

    public EditInfo getEditInfo(int n) {
        // the subcircuits of built-in chips (~...) cannot be changed; "default" only stands for a choice
        if (model != null && model.isInternal())
            n += 2;

        if (n == 0) {
            EditInfo ei = new EditInfo(EditInfo.makeLink("subcircuits.html", "Model Name"), 0, -1, -1);
            models = CustomCompositeModel.getModelList();
            ei.choice = new Choice();
            if (isUndefined())
                ei.choice.add(modelName + " (" + Locale.LS("missing") + ")");
            int i;
            for (i = 0; i != models.size(); i++) {
                CustomCompositeModel ccm = models.get(i);
                ei.choice.add(ccm.name);
                if (ccm == model || ccm == brokenModel)
                    ei.choice.select(i);
            }
            return ei;
        }
        if (model == null)
            return null;
        if (n == 1) {
            EditInfo ei = new EditInfo("", 0, -1, -1);
            ei.button = new Button(Locale.LS("Edit Pin Layout"));
            return ei;
        }
        if (n == 2 && canLookInside()) {
            EditInfo ei = new EditInfo("", 0, -1, -1);
            ei.button = new Button(Locale.LS("Look Inside"));
            return ei;
        }
        if (n == (canLookInside() ? 3 : 2) && hasCircuit()) {
            EditInfo ei = new EditInfo("", 0, -1, -1);
            ei.button = new Button(Locale.LS("Load Model Circuit"));
            return ei;
        }
        if (n == getLogicVoltageRow() && !Double.isNaN(getLogicVoltage())) {
            EditInfo ei = new EditInfo("High Logic Voltage (0 = different ones)", getLogicVoltage(), 0, 0);
            ei.noSliders = true; // the number of the row depends on those before it
            return ei;
        }
        return null;
    }

    /** [SP_ELB_02_09] The last row; the ones with the numbers of an internal model start at 2. */
    private int getLogicVoltageRow() {
        return 2 + (canLookInside() ? 1 : 0) + (hasCircuit() ? 1 : 0);
    }

    public void setEditValue(int n, EditInfo ei) {
        if (model != null && model.isInternal())
            n += 2;
        if (n == 0) {
            // a missing definition is the first choice
            int index = ei.choice.getSelectedIndex() - (isUndefined() ? 1 : 0);
            if (index < 0 || models.get(index) == brokenModel)
                return;
            lastModelName = models.get(index).name;
            chooseModel(lastModelName);
            ei.newDialog = true; // another definition has other rows and another logic voltage
            return;
        }
        if (model == null)
            return;
        if (ei.button == null) {
            if (n == getLogicVoltageRow() && ei.value > 0 && ei.value != getLogicVoltage())
                setLogicVoltage(ei.value);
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
        if (n == 2 && canLookInside()) {
            circuitDocument.getDialogManager().closeDialog();
            circuitDocument.subcircuitView.open(this);
            return;
        }
        if (n == 2 || n == 3) {
            cirSim().getActiveDocument().circuitLoader.readCircuit(getCircuit());
            circuitDocument.getDialogManager().closeDialog();
        }
    }

    int getDumpType() {
        return 410;
    }

    public void getInfo(String[] arr) {
        super.getInfo(arr);
        if (model == null) {
            arr[0] = "subcircuit (" + modelName + ")";
            arr[1] = Locale.LS(isUndefined() ? "The definition of a subcircuit is missing"
                    : "The definition of a subcircuit cannot be built");
            return;
        }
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
    String getSpiceName() {
        return modelName;
    }

    /** @return the labels of the pins, in the order of the posts; null while the definition is not known */
    public String[] getPinLabels() {
        return model == null ? null : model.getPinLabels();
    }

    /** @return the name a person knows the subcircuit by */
    public String getTitle() {
        return modelName.startsWith("~") ? modelName.substring(1) : modelName;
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
        if (name.equals(modelName))
            return;
        // same rebuild as the text constructor, using the model's default element dump
        chooseModel(name);
    }

    // [SP_AGA_03_03] "Model names": `model_name` names a subcircuit model of the session
    @Override
    public String getJsonModelCatalogue(String key) {
        return "model_name".equals(key) ? "subcircuit" : super.getJsonModelCatalogue(key);
    }

    @Override
    public String getUnresolvedModelName() {
        return model == null ? modelName : null;
    }

    @Override
    public boolean retryUnresolvedModel() {
        if (getMissingSubcircuit() != null)
            updateModels();
        return getMissingSubcircuit() == null;
    }
}
