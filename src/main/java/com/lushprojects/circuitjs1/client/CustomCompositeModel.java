package com.lushprojects.circuitjs1.client;

import com.lushprojects.circuitjs1.client.element.ChipElm;
import com.lushprojects.circuitjs1.client.element.CompositeLayout;
import com.lushprojects.circuitjs1.client.element.CompositeModelScan;
import com.lushprojects.circuitjs1.client.io.ModelSpecCodec;
import com.lushprojects.circuitjs1.client.io.ModelTransfer;

import java.util.Arrays;
import java.util.Collections;
import java.util.Vector;

// model for subcircuits
public class CustomCompositeModel implements Comparable<CustomCompositeModel>, CatalogueModel {

    static ModelCatalogue<CustomCompositeModel> modelMap;

    public int flags, sizeX, sizeY;
    public String name;
    public String nodeList;
    public Vector<ExtListEntry> extList;
    public String elmDump;
    public String modelCircuit;
    /** [SP_ELB_02_08] The sheet ({@link CompositeLayout}): where the parts are and what joins them, or null. */
    public String layout;
    /** Number of the export that wrote this model last ([SP_SHM_01_05] "Exported already"). */
    private int exportedIn;
    boolean internal; // don't show in list
    public boolean builtin;  // included by default, don't allow deletion
    static int sequenceNumber;
    /**
     * [SP_AGA_03_04] "Model catalogues": captures catalogue entry {@code name} as it is now and
     * returns the action that puts it back ({@link ModelCatalogue#restorer}). The importers
     * record one restorer before they read a model line; a caller that rejects the import runs them.
     */
    public static Runnable entryRestorer(final String name) {
        if (modelMap == null) {
            initModelMap();
        }
        return modelMap.restorer(name);
    }
    public static final int FLAG_SHOW_LABEL = 1;

    /** The visible subcircuits changed: menus that list them are rebuilt. */
    public static void modelsChanged() {
        sequenceNumber++;
    }

    /**
     * [SP_SHM_02_08] Puts this model into the session's models under {@code newName}, in place of
     * the session's and the bound circuit's own model of that name, and with it the models its
     * inner elements use in the bound circuit ([SP_SHM_02_07]).
     */
    public void share(String newName) {
        ModelTransfer.inner(this, newName, ModelTransfer.VISIBLE, ModelTransfer.SESSION);
        modelMap.removeCircuitEntry(newName);
        name = newName;
        modelMap.putSession(newName, this);
        sequenceNumber++;
    }

    /** @return true when this is the session's model of its name (not a circuit's own) */
    public boolean isShared() {
        return modelMap != null && modelMap.sessionEntry(name) == this;
    }

    /** @return the session's subcircuits, unordered */
    static java.util.List<CustomCompositeModel> sharedEntries() {
        if (modelMap == null)
            initModelMap();
        return modelMap.sessionEntries();
    }

    /** @return the session's model of that name, or null */
    public static CustomCompositeModel sharedEntry(String name) {
        if (modelMap == null)
            initModelMap();
        return modelMap.sessionEntry(name);
    }

    static void initModelMap() {
        modelMap = new ModelCatalogue<>(ModelSpecCodec.SUBCIRCUIT);

        // create default stub model
        Vector<ExtListEntry> extList = new Vector<ExtListEntry>();
        extList.add(new ExtListEntry("gnd", 1));
        CustomCompositeModel d = createModel("default", "0 0", "GroundElm 1", extList);
        d.sizeX = d.sizeY = 1;
        d.builtin = true;
        sequenceNumber = 1;

        // get models from local storage
        if (OptionsManager.hasLocalStorage()) {
            int len = OptionsManager.getStorageLength();
            Vector<CustomCompositeModel> stored = new Vector<>();
            Vector<String> innerLines = new Vector<>();
            int i;
            for (i = 0; i != len; i++) {
                String key = OptionsManager.getStorageKey(i);
                if (!key.startsWith("subcircuit:"))
                    continue;
                try {
                    CustomCompositeModel model = readStored(OptionsManager.getOptionFromStorage(key, null), innerLines);
                    if (model != null)
                        stored.add(model);
                } catch (RuntimeException e) {
                    // one damaged entry does not stop the others
                    CirSim.console("stored subcircuit '" + key + "' skipped (" + e + ")");
                }
            }
            for (CustomCompositeModel model : stored)
                modelMap.putSession(model.name, model);
            // [SP_SHM_02_07] after all of them: a stored subcircuit inside another is the stored one
            for (i = 0; i != stored.size(); i++) {
                CustomCompositeModel model = stored.get(i);
                try {
                    ModelTransfer.inner(model, null, ModelTransfer.definitions(innerLines.get(i)), ModelTransfer.SESSION);
                } catch (RuntimeException e) {
                    CirSim.console("the models inside the stored subcircuit '" + model.name + "' were not read (" + e + ")");
                }
            }
        }

        loadInternalModels();
    }

    /**
     * [SP_SHM_04_02] Reads a stored subcircuit: its model line, the lines of the models its inner
     * elements use, its model circuit.
     *
     * @param innerLines gets the text that holds the inner models' lines: the lines stored for
     *                   them, or the whole model circuit of an entry stored without them
     * @return the model, in no catalogue yet, or null when the entry is no subcircuit
     */
    private static CustomCompositeModel readStored(String data, Vector<String> innerLines) {
        int lineLen = data.indexOf('\n');
        StringTokenizer st = new StringTokenizer(lineLen == -1 ? data : data.substring(0, lineLen), " ");
        if (!".".equals(st.nextToken()))
            return null;
        String name = CustomLogicModel.unescape(st.nextToken());
        CustomCompositeModel model = undumpDetached(name, st);
        String rest = lineLen == -1 ? "" : data.substring(lineLen + 1);
        // a subcircuit that came with a file has no model circuit
        int circuit = rest.startsWith("$") ? 0 : rest.contains("\n$") ? rest.indexOf("\n$") + 1 : rest.length();
        if (lineLen != -1)
            model.modelCircuit = rest.substring(circuit);
        if (model.layout == null && model.canLoadModelCircuit())
            model.layout = CompositeLayout.fromCircuit(model.modelCircuit, model.nodeList, model.elmDump);
        innerLines.add(circuit > 0 ? rest.substring(0, circuit) : rest);
        return model;
    }

    public static CustomCompositeModel getModelWithName(String name) {
        if (modelMap == null)
            initModelMap();
        CustomCompositeModel lm = modelMap.get(name);
        return lm;
    }

    static CustomCompositeModel createModel(String name, String elmDump, String nodeList, Vector<ExtListEntry> extList) {
        CustomCompositeModel lm = new CustomCompositeModel();
        lm.name = name;
        lm.elmDump = elmDump;
        lm.nodeList = nodeList;
        lm.extList = extList;
        modelMap.putSession(name, lm);
        sequenceNumber++;
        return lm;
    }

    public static void clearDumpedFlags() {
        if (modelMap != null)
            modelMap.beginExport();
    }

    public static Vector<CustomCompositeModel> getModelList() {
        Vector<CustomCompositeModel> vector = new Vector<>();
        if (modelMap == null)
            initModelMap();
        for (CustomCompositeModel dm : modelMap.visible()) {
            if (dm.internal) {
                continue;
            }
            vector.add(dm);
        }
        Collections.sort(vector);
        return vector;
    }

    public int compareTo(CustomCompositeModel dm) {
        return name.compareTo(dm.name);
    }

    CustomCompositeModel() {
    }

    /** The names the running paste gave to the models it renamed. */
    private static final CompositeModelScan.Renamer PASTED_NAMES = new CompositeModelScan.Renamer() {
        @Override
        public String rename(String catalogue, String name) {
            String kind = ModelSpecCodec.kindOfCatalogue(catalogue);
            return kind == null ? name : CircuitModels.loadedName(kind, name);
        }

        @Override
        public String nodeList(String name) {
            CustomCompositeModel m = getModelWithName(CircuitModels.loadedName(ModelSpecCodec.SUBCIRCUIT, name));
            return m == null ? null : m.nodeList;
        }
    };

    public static CustomCompositeModel undumpModel(StringTokenizer st) {
        String name = CustomLogicModel.unescape(st.nextToken());
        if (modelMap == null)
            initModelMap();
        CustomCompositeModel loaded = undumpDetached(name, st);
        if (CircuitModels.hasRenamed()) {
            // [SP_SHM_02_06] a pasted subcircuit uses the pasted models, whatever name they got
            loaded.elmDump = CompositeModelScan.rename(loaded.nodeList, loaded.elmDump, PASTED_NAMES);
        }
        boolean linkable = !ModelTransfer.hidesInner(CircuitModels.bound(), loaded, ModelTransfer.VISIBLE);
        sequenceNumber++;
        return modelMap.load(name, loaded, linkable);
    }

    @Override
    public void undump(StringTokenizer st) {
        flags = Integer.parseInt(st.nextToken());
        sizeX = Integer.parseInt(st.nextToken());
        sizeY = Integer.parseInt(st.nextToken());
        int extCount = Integer.parseInt(st.nextToken());
        int i;
        extList = new Vector<>();
        for (i = 0; i != extCount; i++) {
            String s = CustomLogicModel.unescape(st.nextToken());
            int n = Integer.parseInt(st.nextToken());
            int p = Integer.parseInt(st.nextToken());
            int sd = Integer.parseInt(st.nextToken());
            extList.add(new ExtListEntry(s, n, p, sd));
        }
        nodeList = CustomLogicModel.unescape(st.nextToken());
        elmDump = CustomLogicModel.unescape(st.nextToken());
        // the last field came later: older files have none, and older versions do not read it
        layout = st.hasMoreTokens() ? CustomLogicModel.unescape(st.nextToken()) : null;
        if (layout != null && !CompositeLayout.fits(layout, nodeList))
            layout = null;
    }

    /** A definition from an older file has no sheet; that alone does not make it another one. */
    @Override
    public boolean isSameAs(CatalogueModel other) {
        return isSameLine(modelLine(), other.modelLine());
    }

    /** {@link #isSameAs} for two model lines of any kind. */
    public static boolean isSameLine(String a, String b) {
        // the sheet is the last field, and no field has a space
        return a.equals(b) || a.startsWith(". ") && (b.startsWith(a + " ") || a.startsWith(b + " "));
    }

    /**
     * [SP_AGA_03_11] The same subcircuit, wherever its parts are drawn: two model lines of any
     * kind that differ in the sheet at most.
     */
    public static boolean isSameButSheet(String a, String b) {
        return a.equals(b) || a.startsWith(". ") && b.startsWith(". ") && withoutSheet(a).equals(withoutSheet(b));
    }

    private static String withoutSheet(String line) {
        String[] f = line.split(" ");
        // ". name flags sizeX sizeY n", four fields for each of n pins, the node list, the settings
        int fields = 8 + 4 * Integer.parseInt(f[5]);
        return f.length <= fields ? line : String.join(" ", Arrays.asList(f).subList(0, fields));
    }

    @Override
    public void completeFrom(CatalogueModel equal) {
        if (layout == null)
            layout = ((CustomCompositeModel) equal).layout;
    }

    /** @return true when the browser storage holds this model (not another one of its name) */
    public boolean isSaved() {
        if (name == null || !isShared())
            return false;
        return OptionsManager.hasOption("subcircuit:" + name);
    }

    /**
     * Stores this model across sessions, or deletes its stored copy. Only the session's model of
     * a name is stored; for a circuit's own model of that name nothing changes.
     */
    public void setSaved(boolean sv) {
        if (!isShared())
            return;
        if (sv) {
            String cir = (modelCircuit == null) ? "" : modelCircuit;
            OptionsManager.setOptionInStorage("subcircuit:" + name, modelLine() + "\n" + ModelTransfer.innerLines(this) + cir);
        } else
            OptionsManager.removeOptionFromStorage("subcircuit:" + name);
    }

    String arrayToList(String arr[]) {
        if (arr == null)
            return "";
        if (arr.length == 0)
            return "";
        String x = arr[0];
        for (int i = 1; i < arr.length; i++) {
            x += "," + arr[i];
        }
        return x;
    }

    public boolean showLabel() {
        return (flags & FLAG_SHOW_LABEL) != 0;
    }

    public boolean isBuiltin() {
        return builtin;
    }

    public void setShowLabel(boolean sl) {
        flags = (sl) ? (flags | FLAG_SHOW_LABEL) : (flags & ~FLAG_SHOW_LABEL);
    }

    String[] listToArray(String arr) {
        return arr.split(",");
    }

    public String dump() {
        if (internal)
            return "";
        exportedIn = modelMap.exportPass();
        return modelLine();
    }

    /** @return true when the running export has written this model */
    public boolean isDumped() {
        return modelMap != null && exportedIn == modelMap.exportPass();
    }

    @Override
    public String getCatalogueName() {
        return name;
    }

    @Override
    public void setCatalogueName(String name) {
        this.name = name;
    }

    // ------------------------------------------------------------------ [SP_AGA_01_13] agent models

    /** @return true for an entry the editor hides (the parts of built-in chips) */
    public boolean isInternal() {
        return internal;
    }

    /** @return the catalogue entry of that name, or null; never creates one */
    public static CustomCompositeModel findEntry(String name) {
        if (modelMap == null)
            initModelMap();
        return name == null ? null : modelMap.get(name);
    }

    /** @return every catalogue entry, internal ones included (unordered) */
    public static java.util.List<CustomCompositeModel> entries() {
        if (modelMap == null)
            initModelMap();
        return modelMap.visible();
    }

    /**
     * The model line a {@code .} line's fields produce when loaded, without any catalogue write:
     * the fields after the name, read as {@link #undump} reads them.
     *
     * @throws RuntimeException when a field is missing or does not parse
     */
    public static String normalizedLine(String name, StringTokenizer st) {
        return undumpDetached(name, st).modelLine();
    }

    /**
     * [SP_AGA_01_13] ModelText: the fields of a {@code .} line after its name, read as
     * {@link #undump} reads them, into a model that no catalogue holds.
     *
     * @throws RuntimeException when a field is missing or does not parse
     */
    public static CustomCompositeModel undumpDetached(String name, StringTokenizer st) {
        CustomCompositeModel m = new CustomCompositeModel();
        m.name = name;
        m.undump(st);
        return m;
    }

    /**
     * [SP_AGA_01_13] A model built from a circuit ({@code CircuitSimulator.buildComposite}), named
     * and in no catalogue yet.
     */
    public static CustomCompositeModel createDetached(String nodeList, String elmDump, Vector<ExtListEntry> extList) {
        CustomCompositeModel m = new CustomCompositeModel();
        m.nodeList = nodeList;
        m.elmDump = elmDump;
        m.extList = extList;
        return m;
    }

    /**
     * Registers a detached model as a new catalogue entry under its name (create-only callers
     * check that the name is free; {@link #entryRestorer} taken before removes it again). It is
     * not saved across sessions ([SP_AGA_03_11] "Scope": no {@code subcircuit:} storage key).
     */
    public static void defineEntry(CustomCompositeModel m) {
        if (modelMap == null)
            initModelMap();
        modelMap.putSession(m.name, m);
        sequenceNumber++;
    }

    /**
     * Removes the entry {@code name} that a validation trial created (never a built-in entry;
     * the browser storage is not touched).
     */
    public static void discardEntry(String name) {
        if (modelMap == null || name == null)
            return;
        CustomCompositeModel m = modelMap.sessionEntry(name);
        if (m != null && !m.builtin) {
            modelMap.removeSession(name);
            sequenceNumber++;
        }
    }

    /** @return the labels of the pins without their markup, in the order of the posts */
    public String[] getPinLabels() {
        String[] labels = new String[extList.size()];
        for (int i = 0; i < labels.length; i++) {
            String name = extList.get(i).name;
            labels[i] = name == null ? null : ChipElm.pinText(name);
        }
        return labels;
    }

    /** Why a circuit cannot become a subcircuit model: the editor's alert and the agent's reason. */
    public static final class BuildProblem {
        /** The text the editor alerts (as before the Agent API), or null when it shows nothing. */
        public final String alert;
        /** [SP_AGA_01_13] "Errors": the reason an agent path reports instead (never alerted). */
        public final String reason;

        public BuildProblem(String alert, String reason) {
            this.alert = alert;
            this.reason = reason;
        }
    }

    /**
     * The pin layout of the editor's "Create Subcircuit" ({@code EditCompositeModelDialog}) for a
     * model just built from a circuit: pins ordered by label text (case-insensitive), the
     * north/south positions shifted past the west/east columns, and the chip size that holds them
     * and their names ([SP_ELB_02_06] "The size of a new subcircuit").
     *
     * @return null, or the problem (no external pin)
     */
    public BuildProblem layoutPins() {
        if (extList.size() == 0) {
            return new BuildProblem("Device has no external inputs/outputs!", "device has no external inputs/outputs");
        }
        Collections.sort(extList, new java.util.Comparator<ExtListEntry>() {
            public int compare(ExtListEntry a, ExtListEntry b) {
                return a.name.toLowerCase().compareTo(b.name.toLowerCase());
            }
        });
        int i;
        int postCount = extList.size();
        int sideCounts[] = new int[] { 0, 0, 0, 0 };
        for (i = 0; i != postCount; i++) {
            ExtListEntry pin = extList.get(i);
            sideCounts[pin.side] += 1;
        }

        boolean north = sideCounts[ChipElm.SIDE_N] > 0, south = sideCounts[ChipElm.SIDE_S] > 0;
        // in one row the name of the subcircuit would stand on the name of a north or south pin
        int minHeight = north && south || (north || south) && showLabel() && name != null ? 2 : 1;
        int minWidth = 2;
        int pinsNS = Math.max(sideCounts[ChipElm.SIDE_N], sideCounts[ChipElm.SIDE_S]);
        int pinsWE = Math.max(sideCounts[ChipElm.SIDE_W], sideCounts[ChipElm.SIDE_E]);
        sizeY = Math.max(minHeight, pinsWE);
        int xOffsetLeft = getColumnsForNames(ChipElm.SIDE_W, sideCounts);
        int xOffsetRight = getColumnsForNames(ChipElm.SIDE_E, sideCounts);
        for (i = 0; i != postCount; i++) {
            ExtListEntry pin = extList.get(i);
            if (pin.side == ChipElm.SIDE_N || pin.side == ChipElm.SIDE_S) {
                pin.pos += xOffsetLeft;
            }
        }

        sizeX = Math.max(minWidth, pinsNS + xOffsetLeft + xOffsetRight);
        sizeX = Math.max(sizeX, getWidthForNames(sideCounts));
        return null;
    }

    /** @return true when the name of a north or south pin stands in this row */
    private boolean isRowOfVerticalPins(int row, int[] sideCounts) {
        return sideCounts[ChipElm.SIDE_N] > 0 && row == 0 || sideCounts[ChipElm.SIDE_S] > 0 && row == sizeY - 1;
    }

    /**
     * The columns of the west or east side that the north and south pins leave free: in their rows the
     * names of that side get at least 70 % of the full size.
     */
    private int getColumnsForNames(int side, int[] sideCounts) {
        int columns = sideCounts[side] > 0 ? 1 : 0;
        for (ExtListEntry pin : extList) {
            if (pin.side != side || !isRowOfVerticalPins(pin.pos, sideCounts))
                continue;
            double text = estimateWidth(ChipElm.pinText(pin.name), ChipElm.NAME_FONT_SIZE) * .7;
            columns = Math.max(columns, (int) Math.min(MAX_WIDTH_FOR_NAMES / 2, Math.ceil((text + 8) / 32)));
        }
        return columns;
    }

    /** A box is not made wider than this for the sake of long names. */
    private static final int MAX_WIDTH_FOR_NAMES = 10;

    /**
     * The width in which the names of the west and east pins have their full size and leave the name of
     * the subcircuit free ({@link ChipElm#layoutTexts}); the rows of the north and south pins do not count.
     */
    private int getWidthForNames(int[] sideCounts) {
        double title = showLabel() && name != null ? estimateWidth(name, ChipElm.NAME_FONT_SIZE) : 0;
        int width = 1;
        for (ExtListEntry pin : extList) {
            boolean atSide = pin.side == ChipElm.SIDE_W || pin.side == ChipElm.SIDE_E;
            if (!atSide || isRowOfVerticalPins(pin.pos, sideCounts))
                continue;
            double text = estimateWidth(ChipElm.pinText(pin.name), ChipElm.NAME_FONT_SIZE);
            while (width < MAX_WIDTH_FOR_NAMES && ChipElm.getNameSpace(width, pin.pos * 2 + 1 == sizeY ? title : 0) < text)
                width++;
        }
        return width;
    }

    /**
     * Width of a text in a sans-serif font, in pixels. It is not measured: a definition of one circuit
     * is the same on every computer.
     */
    private static double estimateWidth(String text, int fontSize) {
        double width = 0;
        for (char c : text.toCharArray()) {
            if ("fijlrtI.,:;|'!()/ -".indexOf(c) >= 0)
                width += .33;
            else if ("mwMW".indexOf(c) >= 0)
                width += .89;
            else
                width += Character.toUpperCase(c) == c && Character.toLowerCase(c) != c ? .72 : .56;
        }
        return width * fontSize;
    }

    /**
     * [SP_AGA_03_11] "Identical": the model line {@link #dump()} writes (empty for an internal
     * entry), without marking the entry dumped.
     */
    @Override
    public String modelLine() {
        if (internal)
            return "";
        String str = ". " + CustomLogicModel.escape(name) + " " + flags + " " + sizeX + " " + sizeY + " " + extList.size() + " ";
        int i;
        for (i = 0; i != extList.size(); i++) {
            ExtListEntry ent = extList.get(i);
            if (i > 0)
                str += " ";
            str += CustomLogicModel.escape(ent.name) + " " + ent.node + " " + ent.pos + " " + ent.side;
        }
        str += " " + CustomLogicModel.escape(nodeList) + " " + CustomLogicModel.escape(elmDump);
        if (layout != null)
            str += " " + CustomLogicModel.escape(layout);
        return str;
    }

    public boolean canLoadModelCircuit() {
        return modelCircuit != null && !modelCircuit.isEmpty();
    }

    public void remove() {
        setSaved(false);
        modelMap.remove(name, this);
        sequenceNumber++;
    }

    static void loadInternalModels() {
        String lm317 = ". ~LM317-v2 0 2 2 3 adj 2 1 1 in 1 0 2 out 3 0 3 JfetElm\\s3\\s4\\s1\\s\\rResistorElm\\s5\\s39\\rCapacitorElm\\s39\\s6\\rCapacitorElm\\s39\\s5\\rTransistorElm\\s39\\s5\\s6\\s\\rResistorElm\\s7\\s40\\rCapacitorElm\\s40\\s8\\rCapacitorElm\\s40\\s5\\rTransistorElm\\s40\\s5\\s8\\s\\rResistorElm\\s5\\s41\\rCapacitorElm\\s41\\s9\\rCapacitorElm\\s41\\s7\\rTransistorElm\\s41\\s7\\s9\\s\\rResistorElm\\s7\\s42\\rCapacitorElm\\s42\\s3\\rCapacitorElm\\s42\\s10\\rTransistorElm\\s42\\s10\\s3\\s\\rResistorElm\\s10\\s43\\rCapacitorElm\\s43\\s11\\rCapacitorElm\\s43\\s3\\rTransistorElm\\s43\\s3\\s11\\s\\rResistorElm\\s10\\s44\\rCapacitorElm\\s44\\s13\\rCapacitorElm\\s44\\s12\\rTransistorElm\\s44\\s12\\s13\\s\\rResistorElm\\s5\\s45\\rCapacitorElm\\s45\\s14\\rCapacitorElm\\s45\\s11\\rTransistorElm\\s45\\s11\\s14\\s\\rResistorElm\\s12\\s46\\rCapacitorElm\\s46\\s11\\rCapacitorElm\\s46\\s15\\rTransistorElm\\s46\\s15\\s11\\s\\rResistorElm\\s5\\s47\\rCapacitorElm\\s47\\s17\\rCapacitorElm\\s47\\s16\\rTransistorElm\\s47\\s16\\s17\\s\\rResistorElm\\s15\\s48\\rCapacitorElm\\s48\\s18\\rCapacitorElm\\s48\\s16\\rTransistorElm\\s48\\s16\\s18\\s\\rResistorElm\\s19\\s49\\rCapacitorElm\\s49\\s16\\rCapacitorElm\\s49\\s3\\rTransistorElm\\s49\\s3\\s16\\s\\rResistorElm\\s20\\s50\\rCapacitorElm\\s50\\s19\\rCapacitorElm\\s50\\s1\\rTransistorElm\\s50\\s1\\s19\\s\\rResistorElm\\s5\\s51\\rCapacitorElm\\s51\\s21\\rCapacitorElm\\s51\\s20\\rTransistorElm\\s51\\s20\\s21\\s\\rResistorElm\\s22\\s52\\rCapacitorElm\\s52\\s20\\rCapacitorElm\\s52\\s3\\rTransistorElm\\s52\\s3\\s20\\s\\rResistorElm\\s23\\s53\\rCapacitorElm\\s53\\s16\\rCapacitorElm\\s53\\s22\\rTransistorElm\\s53\\s22\\s16\\s\\rResistorElm\\s3\\s54\\rCapacitorElm\\s54\\s24\\rCapacitorElm\\s54\\s22\\rTransistorElm\\s54\\s22\\s24\\s\\rResistorElm\\s23\\s55\\rCapacitorElm\\s55\\s16\\rCapacitorElm\\s55\\s23\\rTransistorElm\\s55\\s23\\s16\\s\\rResistorElm\\s3\\s56\\rCapacitorElm\\s56\\s25\\rCapacitorElm\\s56\\s23\\rTransistorElm\\s56\\s23\\s25\\s\\rResistorElm\\s26\\s57\\rCapacitorElm\\s57\\s16\\rCapacitorElm\\s57\\s3\\rTransistorElm\\s57\\s3\\s16\\s\\rResistorElm\\s27\\s58\\rCapacitorElm\\s58\\s3\\rCapacitorElm\\s58\\s26\\rTransistorElm\\s58\\s26\\s3\\s\\rResistorElm\\s28\\s59\\rCapacitorElm\\s59\\s1\\rCapacitorElm\\s59\\s28\\rTransistorElm\\s59\\s28\\s1\\s\\rResistorElm\\s28\\s60\\rCapacitorElm\\s60\\s1\\rCapacitorElm\\s60\\s16\\rTransistorElm\\s60\\s16\\s1\\s\\rResistorElm\\s16\\s61\\rCapacitorElm\\s61\\s29\\rCapacitorElm\\s61\\s28\\rTransistorElm\\s61\\s28\\s29\\s\\rResistorElm\\s31\\s62\\rCapacitorElm\\s62\\s32\\rCapacitorElm\\s62\\s30\\rTransistorElm\\s62\\s30\\s32\\s\\rResistorElm\\s31\\s63\\rCapacitorElm\\s63\\s33\\rCapacitorElm\\s63\\s30\\rTransistorElm\\s63\\s30\\s33\\s\\rResistorElm\\s34\\s64\\rCapacitorElm\\s64\\s35\\rCapacitorElm\\s64\\s1\\rTransistorElm\\s64\\s1\\s35\\s\\rResistorElm\\s35\\s65\\rCapacitorElm\\s65\\s36\\rCapacitorElm\\s65\\s1\\rTransistorElm\\s65\\s1\\s36\\s\\rDiodeElm\\s3\\s4\\rDiodeElm\\s37\\s1\\rDiodeElm\\s32\\s38\\rResistorElm\\s1\\s6\\rResistorElm\\s1\\s9\\rResistorElm\\s1\\s14\\rResistorElm\\s1\\s17\\rResistorElm\\s1\\s21\\rResistorElm\\s4\\s7\\rResistorElm\\s7\\s10\\rResistorElm\\s11\\s12\\rResistorElm\\s8\\s3\\rResistorElm\\s13\\s3\\rResistorElm\\s15\\s3\\rResistorElm\\s18\\s3\\rResistorElm\\s19\\s3\\rResistorElm\\s2\\s24\\rResistorElm\\s24\\s25\\rResistorElm\\s16\\s26\\rResistorElm\\s16\\s31\\rResistorElm\\s29\\s35\\rResistorElm\\s16\\s34\\rResistorElm\\s27\\s30\\rResistorElm\\s30\\s31\\rResistorElm\\s3\\s35\\rResistorElm\\s37\\s38\\rResistorElm\\s33\\s32\\rResistorElm\\s33\\s36\\rResistorElm\\s36\\s3\\rCapacitorElm\\s22\\s3\\rCapacitorElm\\s22\\s2\\rCapacitorElm\\s26\\s27\\rCapacitorElm\\s5\\s3\\rCapacitorElm\\s28\\s3\\rCapacitorElm\\s23\\s3\\r 0\\\\s-7\\\\s0.0001\\s0\\\\s200\\s2\\\\s1.5000000000000002e-13\\\\s0\\\\s0\\s2\\\\s1e-13\\\\s0\\\\s0\\s0\\\\s-1\\\\s0\\\\s0\\\\s40\\\\s~lm317-qpl-A0.1\\s0\\\\s500\\s2\\\\s4e-13\\\\s0\\\\s0\\s2\\\\s2e-13\\\\s0\\\\s0\\s0\\\\s1\\\\s0\\\\s0\\\\s80\\\\s~lm317-qnl-A0.2\\s0\\\\s200\\s2\\\\s1.5000000000000002e-13\\\\s0\\\\s0\\s2\\\\s1e-13\\\\s0\\\\s0\\s0\\\\s-1\\\\s0\\\\s0\\\\s40\\\\s~lm317-qpl-A0.1\\s0\\\\s500\\s2\\\\s4e-13\\\\s0\\\\s0\\s2\\\\s2e-13\\\\s0\\\\s0\\s0\\\\s1\\\\s0\\\\s0\\\\s80\\\\s~lm317-qnl-A0.2\\s0\\\\s100\\s2\\\\s3.0000000000000003e-13\\\\s0\\\\s0\\s2\\\\s2e-13\\\\s0\\\\s0\\s0\\\\s-1\\\\s0\\\\s0\\\\s40\\\\s~lm317-qpl-A0.2\\s0\\\\s500\\s2\\\\s4e-13\\\\s0\\\\s0\\s2\\\\s2e-13\\\\s0\\\\s0\\s0\\\\s1\\\\s0\\\\s0\\\\s80\\\\s~lm317-qnl-A0.2\\s0\\\\s100\\s2\\\\s3.0000000000000003e-13\\\\s0\\\\s0\\s2\\\\s2e-13\\\\s0\\\\s0\\s0\\\\s-1\\\\s0\\\\s0\\\\s40\\\\s~lm317-qpl-A0.2\\s0\\\\s100\\s2\\\\s3.0000000000000003e-13\\\\s0\\\\s0\\s2\\\\s2e-13\\\\s0\\\\s0\\s0\\\\s-1\\\\s0\\\\s0\\\\s40\\\\s~lm317-qpl-A0.2\\s0\\\\s100\\s2\\\\s3.0000000000000003e-13\\\\s0\\\\s0\\s2\\\\s2e-13\\\\s0\\\\s0\\s0\\\\s-1\\\\s0\\\\s0\\\\s40\\\\s~lm317-qpl-A0.2\\s0\\\\s500\\s2\\\\s4e-13\\\\s0\\\\s0\\s2\\\\s2e-13\\\\s0\\\\s0\\s0\\\\s1\\\\s0\\\\s0\\\\s80\\\\s~lm317-qnl-A0.2\\s0\\\\s100\\s2\\\\s3.0000000000000003e-13\\\\s0\\\\s0\\s2\\\\s2e-13\\\\s0\\\\s0\\s0\\\\s-1\\\\s0\\\\s0\\\\s40\\\\s~lm317-qpl-A0.2\\s0\\\\s500\\s2\\\\s4e-13\\\\s0\\\\s0\\s2\\\\s2e-13\\\\s0\\\\s0\\s0\\\\s1\\\\s0\\\\s0\\\\s80\\\\s~lm317-qnl-A0.2\\s0\\\\s100\\s2\\\\s3.0000000000000003e-13\\\\s0\\\\s0\\s2\\\\s2e-13\\\\s0\\\\s0\\s0\\\\s-1\\\\s0\\\\s0\\\\s40\\\\s~lm317-qpl-A0.2\\s0\\\\s100\\s2\\\\s3.0000000000000003e-13\\\\s0\\\\s0\\s2\\\\s2e-13\\\\s0\\\\s0\\s0\\\\s-1\\\\s0\\\\s0\\\\s40\\\\s~lm317-qpl-A0.2\\s0\\\\s100\\s2\\\\s3.0000000000000003e-13\\\\s0\\\\s0\\s2\\\\s2e-13\\\\s0\\\\s0\\s0\\\\s-1\\\\s0\\\\s0\\\\s40\\\\s~lm317-qpl-A0.2\\s0\\\\s500\\s2\\\\s4e-13\\\\s0\\\\s0\\s2\\\\s2e-13\\\\s0\\\\s0\\s0\\\\s1\\\\s0\\\\s0\\\\s80\\\\s~lm317-qnl-A0.2\\s0\\\\s100\\s2\\\\s3.0000000000000003e-13\\\\s0\\\\s0\\s2\\\\s2e-13\\\\s0\\\\s0\\s0\\\\s-1\\\\s0\\\\s0\\\\s40\\\\s~lm317-qpl-A0.2\\s0\\\\s50\\s2\\\\s4e-12\\\\s0\\\\s0\\s2\\\\s2e-12\\\\s0\\\\s0\\s0\\\\s1\\\\s0\\\\s0\\\\s80\\\\s~lm317-qnl-A2\\s0\\\\s100\\s2\\\\s3.0000000000000003e-13\\\\s0\\\\s0\\s2\\\\s2e-13\\\\s0\\\\s0\\s0\\\\s-1\\\\s0\\\\s0\\\\s40\\\\s~lm317-qpl-A0.2\\s0\\\\s500\\s2\\\\s4e-13\\\\s0\\\\s0\\s2\\\\s2e-13\\\\s0\\\\s0\\s0\\\\s1\\\\s0\\\\s0\\\\s80\\\\s~lm317-qnl-A0.2\\s0\\\\s10\\s2\\\\s3e-12\\\\s0\\\\s0\\s2\\\\s2e-12\\\\s0\\\\s0\\s0\\\\s-1\\\\s0\\\\s0\\\\s40\\\\s~lm317-qpl-A2\\s0\\\\s10\\s2\\\\s3e-12\\\\s0\\\\s0\\s2\\\\s2e-12\\\\s0\\\\s0\\s0\\\\s-1\\\\s0\\\\s0\\\\s40\\\\s~lm317-qpl-A2\\s0\\\\s50\\s2\\\\s4e-12\\\\s0\\\\s0\\s2\\\\s2e-12\\\\s0\\\\s0\\s0\\\\s1\\\\s0\\\\s0\\\\s80\\\\s~lm317-qnl-A2\\s0\\\\s500\\s2\\\\s4e-13\\\\s0\\\\s0\\s2\\\\s2e-13\\\\s0\\\\s0\\s0\\\\s1\\\\s0\\\\s0\\\\s80\\\\s~lm317-qnl-A0.2\\s0\\\\s500\\s2\\\\s4e-13\\\\s0\\\\s0\\s2\\\\s2e-13\\\\s0\\\\s0\\s0\\\\s1\\\\s0\\\\s0\\\\s80\\\\s~lm317-qnl-A0.2\\s0\\\\s20\\s2\\\\s1e-11\\\\s0\\\\s0\\s2\\\\s5e-12\\\\s0\\\\s0\\s0\\\\s1\\\\s0\\\\s0\\\\s80\\\\s~lm317-qnl-A5\\s0\\\\s2\\s2\\\\s1e-10\\\\s0\\\\s0\\s2\\\\s5e-11\\\\s0\\\\s0\\s0\\\\s1\\\\s0\\\\s0\\\\s80\\\\s~lm317-qnl-A50\\s2\\\\s~lm317-dz\\s2\\\\s~lm317-dz\\s2\\\\s~lm317-dz\\s0\\\\s310\\s0\\\\s310\\s0\\\\s190\\s0\\\\s82\\s0\\\\s5600\\s0\\\\s100000\\s0\\\\s130\\s0\\\\s12400\\s0\\\\s180\\s0\\\\s4100\\s0\\\\s5800\\s0\\\\s72\\s0\\\\s5100\\s0\\\\s12000\\s0\\\\s2400\\s0\\\\s6700\\s0\\\\s12000\\s0\\\\s130\\s0\\\\s370\\s0\\\\s13000\\s0\\\\s400\\s0\\\\s160\\s0\\\\s18000\\s0\\\\s160\\s0\\\\s3\\s0\\\\s0.1\\s2\\\\s3e-11\\\\s0\\\\s0\\s2\\\\s3e-11\\\\s0\\\\s0\\s2\\\\s5e-12\\\\s0\\\\s0\\s2\\\\s2e-12\\\\s0\\\\s0\\s2\\\\s1e-12\\\\s0\\\\s0\\s2\\\\s1e-12\\\\s0\\\\s0";
        String tl431 = ". ~TL431 0 1 3 3 A 2 0 1 C 1 0 0 ref 3 1 2 ResistorElm\\s3\\s18\\rCapacitorElm\\s18\\s4\\rCapacitorElm\\s18\\s1\\rTransistorElm\\s18\\s1\\s4\\s\\rResistorElm\\s4\\s5\\rResistorElm\\s5\\s6\\rResistorElm\\s5\\s7\\rResistorElm\\s6\\s19\\rCapacitorElm\\s19\\s2\\rCapacitorElm\\s19\\s6\\rTransistorElm\\s19\\s6\\s2\\s\\rResistorElm\\s6\\s20\\rCapacitorElm\\s20\\s8\\rCapacitorElm\\s20\\s7\\rTransistorElm\\s20\\s7\\s8\\s\\rResistorElm\\s8\\s2\\rResistorElm\\s4\\s21\\rCapacitorElm\\s21\\s10\\rCapacitorElm\\s21\\s9\\rTransistorElm\\s21\\s9\\s10\\s\\rResistorElm\\s10\\s11\\rResistorElm\\s7\\s22\\rCapacitorElm\\s22\\s2\\rCapacitorElm\\s22\\s11\\rTransistorElm\\s22\\s11\\s2\\s\\rResistorElm\\s13\\s23\\rCapacitorElm\\s23\\s2\\rCapacitorElm\\s23\\s12\\rTransistorElm\\s23\\s12\\s2\\s\\rResistorElm\\s9\\s24\\rCapacitorElm\\s24\\s14\\rCapacitorElm\\s24\\s9\\rTransistorElm\\s24\\s9\\s14\\s\\rResistorElm\\s9\\s25\\rCapacitorElm\\s25\\s15\\rCapacitorElm\\s25\\s12\\rTransistorElm\\s25\\s12\\s15\\s\\rResistorElm\\s1\\s14\\rResistorElm\\s1\\s15\\rResistorElm\\s12\\s26\\rCapacitorElm\\s26\\s16\\rCapacitorElm\\s26\\s1\\rTransistorElm\\s26\\s1\\s16\\s\\rResistorElm\\s17\\s16\\rResistorElm\\s17\\s27\\rCapacitorElm\\s27\\s2\\rCapacitorElm\\s27\\s1\\rTransistorElm\\s27\\s1\\s2\\s\\rResistorElm\\s17\\s2\\rResistorElm\\s12\\s28\\rCapacitorElm\\s28\\s3\\rCapacitorElm\\s28\\s12\\rTransistorElm\\s28\\s12\\s3\\s\\rDiodeElm\\s2\\s12\\rResistorElm\\s13\\s6\\rDiodeElm\\s2\\s1\\rCapacitorElm\\s1\\s12\\rCapacitorElm\\s7\\s11\\r 0\\\\s40\\s2\\\\s1e-12\\\\s0\\\\s0\\s2\\\\s2e-12\\\\s0\\\\s0\\s0\\\\s1\\\\s0\\\\s0\\\\s140\\\\s~tl431ed-qn_ed\\s0\\\\s3280\\s0\\\\s2400\\s0\\\\s7200\\s0\\\\s33.333333333333336\\s2\\\\s1.2e-12\\\\s0\\\\s0\\s2\\\\s2.4e-12\\\\s0\\\\s0\\s0\\\\s1\\\\s0\\\\s0\\\\s140\\\\s~tl431ed-qn_ed-A1.2\\s0\\\\s18.18181818181818\\s2\\\\s2.2000000000000003e-12\\\\s0\\\\s0\\s2\\\\s4.400000000000001e-12\\\\s0\\\\s0\\s0\\\\s1\\\\s0\\\\s0\\\\s140\\\\s~tl431ed-qn_ed-A2.2\\s0\\\\s800\\s0\\\\s40\\s2\\\\s1e-12\\\\s0\\\\s0\\s2\\\\s2e-12\\\\s0\\\\s0\\s0\\\\s1\\\\s0\\\\s0\\\\s140\\\\s~tl431ed-qn_ed\\s0\\\\s4000\\s0\\\\s40\\s2\\\\s1e-12\\\\s0\\\\s0\\s2\\\\s2e-12\\\\s0\\\\s0\\s0\\\\s1\\\\s0\\\\s0\\\\s140\\\\s~tl431ed-qn_ed\\s0\\\\s80\\s2\\\\s5e-13\\\\s0\\\\s0\\s2\\\\s1e-12\\\\s0\\\\s0\\s0\\\\s1\\\\s0\\\\s0\\\\s140\\\\s~tl431ed-qn_ed-A0.5\\s0\\\\s80\\s2\\\\s1e-12\\\\s0\\\\s0\\s2\\\\s3e-12\\\\s0\\\\s0\\s0\\\\s-1\\\\s0\\\\s0\\\\s60\\\\s~tl431ed-qp_ed\\s0\\\\s80\\s2\\\\s1e-12\\\\s0\\\\s0\\s2\\\\s3e-12\\\\s0\\\\s0\\s0\\\\s-1\\\\s0\\\\s0\\\\s60\\\\s~tl431ed-qp_ed\\s0\\\\s800\\s0\\\\s800\\s0\\\\s40\\s2\\\\s1e-12\\\\s0\\\\s0\\s2\\\\s2e-12\\\\s0\\\\s0\\s0\\\\s1\\\\s0\\\\s0\\\\s140\\\\s~tl431ed-qn_ed\\s0\\\\s150\\s0\\\\s8\\s2\\\\s5e-12\\\\s0\\\\s0\\s2\\\\s1e-11\\\\s0\\\\s0\\s0\\\\s1\\\\s0\\\\s0\\\\s140\\\\s~tl431ed-qn_ed-A5\\s0\\\\s10000\\s0\\\\s40\\s2\\\\s1e-12\\\\s0\\\\s0\\s2\\\\s2e-12\\\\s0\\\\s0\\s0\\\\s1\\\\s0\\\\s0\\\\s140\\\\s~tl431ed-qn_ed\\s2\\\\s~tl431ed-d_ed\\s0\\\\s1000\\s2\\\\s~tl431ed-d_ed\\s2\\\\s1e-11\\\\s0\\\\s0\\s2\\\\s2e-11\\\\s0\\\\s0";


        String[] models = {lm317, tl431};
        for (int i = 0; i != models.length; i++) {
            StringTokenizer st = new StringTokenizer(models[i], " ");
            st.nextToken();
            String name = CustomLogicModel.unescape(st.nextToken());
            CustomCompositeModel model = undumpDetached(name, st);
            model.internal = model.builtin = true;
            modelMap.putSession(name, model);
        }
    }
}
