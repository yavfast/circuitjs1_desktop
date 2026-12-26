package com.lushprojects.circuitjs1.client;

import com.lushprojects.circuitjs1.client.element.SpiceNetlist;
import com.lushprojects.circuitjs1.client.dialog.EditInfo;
import com.lushprojects.circuitjs1.client.dialog.Editable;
import com.lushprojects.circuitjs1.client.io.ModelSpecCodec;
import com.lushprojects.circuitjs1.client.util.Locale;

import java.util.Collections;
import java.util.Vector;

public class TransistorModel implements Editable, Comparable<TransistorModel>, SimulationContextAware, CatalogueModel {

    static ModelCatalogue<TransistorModel> modelMap;

    int flags;
    public String name, description;
    public double satCur, invRollOffF, BEleakCur, leakBEemissionCoeff, invRollOffR, BCleakCur, leakBCemissionCoeff;
    public double emissionCoeffF, emissionCoeffR, invEarlyVoltF, invEarlyVoltR, betaR;

    static final double DEFAULT_POTENTIAL = 0.75, DEFAULT_GRADING = 0.33;
    /**
     * [SP_SHM_01_02] Stored charge: depletion capacitances at 0 V (CJE, CJC), their potentials and
     * grading coefficients, transit times (TF, TR). At 0 the transistor switches at once.
     */
    public double junctionCapBE, junctionCapBC, transitTimeF, transitTimeR;
    public double junctionPotBE = DEFAULT_POTENTIAL, junctionPotBC = DEFAULT_POTENTIAL;
    public double junctionGradBE = DEFAULT_GRADING, junctionGradBC = DEFAULT_GRADING;

    /** Number of the export that wrote this model last ([SP_SHM_01_05] "Exported already"). */
    private int exportedIn;
    public boolean readOnly;
    public boolean builtIn;
    boolean internal;
    private CircuitDocument circuitDocument;
    /**
     * [SP_AGA_03_04] "Model catalogues": captures catalogue entry {@code name} as it is now and
     * returns the action that puts it back ({@link ModelCatalogue#restorer}). The importers
     * record one restorer before they read a model line; a caller that rejects the import runs them.
     */
    public static Runnable entryRestorer(final String name) {
        createModelMap();
        return modelMap.restorer(name);
    }

    TransistorModel(String d, double sc) {
        description = d;
        satCur = sc;
        emissionCoeffF = emissionCoeffR = 1;
        leakBEemissionCoeff = 1.5;
        leakBCemissionCoeff = 2;
        betaR = 1;
        updateModel();
    }

    static TransistorModel getModelWithName(String name) {
        createModelMap();
        TransistorModel lm = modelMap.get(name);
        if (lm != null)
            return lm;
        lm = new TransistorModel();
        lm.name = name;
        modelMap.create(name, lm);
        return lm;
    }

    /**
     * [SP_AGA_03_03] "Model names": true when the session catalogue holds an entry with this
     * name (built-in, internal, or loaded from a model line); never creates one.
     */
    public static boolean hasModel(String name) {
        createModelMap();
        return name != null && modelMap.has(name);
    }

    /**
     * [SP_AGA_03_03] Removes the entry {@code name} when it is {@code fallback}, a non-built-in
     * copy an element's fallback registered for a name the catalogue lacked.
     */
    public static void removeFallback(String name, TransistorModel fallback) {
        createModelMap();
        if (fallback != null && !fallback.builtIn) {
            modelMap.remove(name, fallback);
        }
    }

    public static TransistorModel getModelWithNameOrCopy(String name, TransistorModel oldmodel) {
        createModelMap();
        TransistorModel lm = modelMap.get(name);
        if (lm != null)
            return lm;
        if (oldmodel == null) {
            CirSim.console("model not found: " + name);
            return getDefaultModel();
        }
        lm = new TransistorModel(oldmodel);
        lm.name = name;
        modelMap.create(name, lm);
        return lm;
    }

    static void createModelMap() {
        if (modelMap != null)
            return;
        modelMap = new ModelCatalogue<>(ModelSpecCodec.TRANSISTOR);
        addDefaultModel("default", new TransistorModel("default", 1e-13));
        addDefaultModel("spice-default", new TransistorModel("spice-default", 1e-16));

        // for LM324v2 OpAmpRealElm
        loadInternalModel("xlm324v2-qpi 0 1.01e-16 333.3333333333333 0 1.5 0 0 2 1 1 0.0034482758620689655 0 1");
        loadInternalModel("xlm324v2-qpi 0 1.01e-16 333.3333333333333 0 1.5 0 0 2 1 1 0.0034482758620689655 0 1");
        loadInternalModel("xlm324v2-qpa 0 1.01e-16 333.3333333333333 0 1.5 0 0 2 1 1 0.004081632653061225 0 1");
        loadInternalModel("xlm324v2-qnq 0 1e-16 200 0 1.5 0 0 2 1 1 0 0 1");
        loadInternalModel("xlm324v2-qpq 0 1e-16 333.3333333333333 0 1.5 0 0 2 1 1 0 0 1");

        // for TL431
        loadInternalModel("~tl431ed-qn_ed 0 1e-16 0 0 1.5 0 0 2 1 1 0.0125 0.02 1");
        loadInternalModel("~tl431ed-qn_ed-A1.2 0 1.2e-16 0 0 1.5 0 0 2 1 1 0.0125 0.02 1");
        loadInternalModel("~tl431ed-qn_ed-A2.2 0 2.2000000000000002e-16 0 0 1.5 0 0 2 1 1 0.0125 0.02 1");
        loadInternalModel("~tl431ed-qn_ed-A0.5 0 5e-17 0 0 1.5 0 0 2 1 1 0.0125 0.02 1");
        loadInternalModel("~tl431ed-qp_ed 0 1e-16 0 0 1.5 0 0 2 1 1 0.014285714285714285 0.025 1");
        loadInternalModel("~tl431ed-qn_ed-A5 0 5e-16 0 0 1.5 0 0 2 1 1 0.0125 0.02 1");

        // for LM317
        loadInternalModel("~lm317-qpl-A0.1 0 1e-17 0 0 1.5 0 0 2 1 1 0.02 0 1");
        loadInternalModel("~lm317-qnl-A0.2 0 2e-17 0 0 1.5 0 0 2 1 1 0.01 0 1");
        loadInternalModel("~lm317-qpl-A0.2 0 2e-17 0 0 1.5 0 0 2 1 1 0.02 0 1");
        loadInternalModel("~lm317-qnl-A2 0 2e-16 0 0 1.5 0 0 2 1 1 0.01 0 1");
        loadInternalModel("~lm317-qpl-A2 0 2e-16 0 0 1.5 0 0 2 1 1 0.02 0 1");
        loadInternalModel("~lm317-qnl-A5 0 5e-16 0 0 1.5 0 0 2 1 1 0.01 0 1");
        loadInternalModel("~lm317-qnl-A50 0 5e-15 0 0 1.5 0 0 2 1 1 0.01 0 1");

    }

    static void addDefaultModel(String name, TransistorModel dm) {
        modelMap.putSession(name, dm);
        dm.readOnly = dm.builtIn = true;
        dm.name = name;
    }

    static TransistorModel getDefaultModel() {
        return getModelWithName("default");
    }

    public static void clearDumpedFlags() {
        if (modelMap != null)
            modelMap.beginExport();
    }

    public static Vector<TransistorModel> getModelList() {
        createModelMap();
        Vector<TransistorModel> vector = new Vector<TransistorModel>();
        for (TransistorModel tm : modelMap.visible()) {
            if (tm.internal)
                continue;
            if (!vector.contains(tm))
                vector.add(tm);
        }
        Collections.sort(vector);
        return vector;
    }

    public int compareTo(TransistorModel dm) {
        return name.compareTo(dm.name);
    }

    public String getDescription() {
        if (description == null || description.equals(name))
            return name;
        return name + " (" + Locale.LS(description) + ")";
    }

    public TransistorModel() {
        updateModel();
    }

    public TransistorModel(TransistorModel copy) {
        flags = copy.flags;
        satCur = copy.satCur;
        invRollOffF = copy.invRollOffF;
        BEleakCur = copy.BEleakCur;
        leakBEemissionCoeff = copy.leakBEemissionCoeff;
        invRollOffR = copy.invRollOffR;
        BCleakCur = copy.BCleakCur;
        leakBCemissionCoeff = copy.leakBCemissionCoeff;
        emissionCoeffF = copy.emissionCoeffF;
        emissionCoeffR = copy.emissionCoeffR;
        invEarlyVoltF = copy.invEarlyVoltF;
        invEarlyVoltR = copy.invEarlyVoltR;
        betaR = copy.betaR;
        junctionCapBE = copy.junctionCapBE;
        junctionPotBE = copy.junctionPotBE;
        junctionGradBE = copy.junctionGradBE;
        junctionCapBC = copy.junctionCapBC;
        junctionPotBC = copy.junctionPotBC;
        junctionGradBC = copy.junctionGradBC;
        transitTimeF = copy.transitTimeF;
        transitTimeR = copy.transitTimeR;
        updateModel();
    }

    /** @return true when a transistor of this model needs time to switch */
    public boolean storesCharge() {
        return junctionCapBE > 0 || junctionCapBC > 0 || transitTimeF > 0 || transitTimeR > 0;
    }

    /** @return true when a value of the stored charge is not the default one */
    public boolean hasChargeValues() {
        return storesCharge() || junctionPotBE != DEFAULT_POTENTIAL || junctionGradBE != DEFAULT_GRADING
                || junctionPotBC != DEFAULT_POTENTIAL || junctionGradBC != DEFAULT_GRADING;
    }

    /** @return true for a capacitance or a transit time that can be computed with */
    public static boolean isChargeAmount(double v) {
        return v >= 0 && !Double.isInfinite(v);
    }

    /** @return true for a junction potential that can be computed with */
    public static boolean isPotential(double v) {
        return v > 0 && !Double.isInfinite(v);
    }

    /** @return true for a grading coefficient that can be computed with */
    public static boolean isGrading(double v) {
        return v >= 0 && v < 1;
    }

    static void loadInternalModel(String s) {
        StringTokenizer st = new StringTokenizer(s);
        String name = CustomLogicModel.unescape(st.nextToken());
        TransistorModel tm = undumpDetached(name, st);
        tm.builtIn = tm.internal = true;
        modelMap.putSession(name, tm);
    }

    public static TransistorModel undumpModel(StringTokenizer st) {
        String name = CustomLogicModel.unescape(st.nextToken());
        createModelMap();
        return modelMap.load(name, undumpDetached(name, st), true);
    }

    @Override
    public void undump(StringTokenizer st) {
        flags = Integer.parseInt(st.nextToken());

        satCur = Double.parseDouble(st.nextToken());
        invRollOffF = Double.parseDouble(st.nextToken());
        BEleakCur = Double.parseDouble(st.nextToken());
        leakBEemissionCoeff = Double.parseDouble(st.nextToken());
        invRollOffR = Double.parseDouble(st.nextToken());
        BCleakCur = Double.parseDouble(st.nextToken());
        leakBCemissionCoeff = Double.parseDouble(st.nextToken());
        emissionCoeffF = Double.parseDouble(st.nextToken());
        emissionCoeffR = Double.parseDouble(st.nextToken());
        invEarlyVoltF = Double.parseDouble(st.nextToken());
        invEarlyVoltR = Double.parseDouble(st.nextToken());
        betaR = Double.parseDouble(st.nextToken());
        undumpCharge(st);

        updateModel();
    }

    /** The stored charge stands at the end of a line, and only when it has a value of its own. */
    private void undumpCharge(StringTokenizer st) {
        double[] v = { 0, DEFAULT_POTENTIAL, DEFAULT_GRADING, 0, DEFAULT_POTENTIAL, DEFAULT_GRADING, 0, 0 };
        for (int i = 0; i < v.length && st.hasMoreTokens(); i++) {
            double read;
            try {
                read = Double.parseDouble(st.nextToken());
            } catch (NumberFormatException e) {
                break;
            }
            if (i == 1 || i == 4 ? isPotential(read) : i == 2 || i == 5 ? isGrading(read) : isChargeAmount(read))
                v[i] = read;
        }
        junctionCapBE = v[0];
        junctionPotBE = v[1];
        junctionGradBE = v[2];
        junctionCapBC = v[3];
        junctionPotBC = v[4];
        junctionGradBC = v[5];
        transitTimeF = v[6];
        transitTimeR = v[7];
    }

    public EditInfo getEditInfo(int n) {
        if (n == 0) {
            EditInfo ei = new EditInfo("Model Name", 0);
            ei.text = name == null ? "" : name;
            return ei;
        }
        if (n == 1) return new EditInfo("Transport Saturation Current (IS)", satCur);
        if (n == 2) return new EditInfo("Reverse Beta (BR)", betaR);
        if (n == 3) return new EditInfo("Forward Early Voltage (VAF)", 1 / invEarlyVoltF).allowInfinite();
        if (n == 4) return new EditInfo("Reverse Early Voltage (VAR)", 1 / invEarlyVoltR).allowInfinite();
        if (n == 5)
            return new EditInfo("Corner For Forward Beta High Current Roll-Off (IKF)", 1 / invRollOffF).allowInfinite();
        if (n == 6)
            return new EditInfo("Corner For Reverse Beta High Current Roll-Off (IKR)", 1 / invRollOffR).allowInfinite();
        if (n == 7)
            return new EditInfo("Forward Current Emission Coefficient (NF)", emissionCoeffF);
        if (n == 8)
            return new EditInfo("Reverse Current Emission Coefficient (NR)", emissionCoeffR);
        if (n == 9) return new EditInfo("B-E Leakage Saturation Current (ISE)", BEleakCur);
        if (n == 10)
            return new EditInfo("B-E Leakage Emission Coefficient (NE)", leakBEemissionCoeff);
        if (n == 11) return new EditInfo("B-C Leakage Saturation Current (ISC)", BCleakCur);
        if (n == 12)
            return new EditInfo("B-C Leakage Emission Coefficient (NC)", leakBCemissionCoeff);
        if (n == 13) return new EditInfo("B-E Capacitance at 0 V (CJE)", junctionCapBE);
        if (n == 14) return new EditInfo("B-E Junction Potential (VJE)", junctionPotBE);
        if (n == 15) return new EditInfo("B-E Grading Coefficient (MJE)", junctionGradBE).setDimensionless();
        if (n == 16) return new EditInfo("B-C Capacitance at 0 V (CJC)", junctionCapBC);
        if (n == 17) return new EditInfo("B-C Junction Potential (VJC)", junctionPotBC);
        if (n == 18) return new EditInfo("B-C Grading Coefficient (MJC)", junctionGradBC).setDimensionless();
        if (n == 19) return new EditInfo("Forward Transit Time (TF)", transitTimeF);
        if (n == 20) return new EditInfo("Reverse Transit Time (TR)", transitTimeR);
        return null;
    }

    public void setEditValue(int n, EditInfo ei) {
        if (n == 0) {
            createModelMap();
            name = ModelNaming.claim(modelMap, ei.textf.getText(), this, circuitDocument);
        }
        if (n == 1) satCur = ei.value;
        if (n == 2) betaR = ei.value;
        if (n == 3) invEarlyVoltF = 1 / ei.value;
        if (n == 4) invEarlyVoltR = 1 / ei.value;
        if (n == 5) invRollOffF = 1 / ei.value;
        if (n == 6) invRollOffR = 1 / ei.value;
        if (n == 7) emissionCoeffF = ei.value;
        if (n == 8) emissionCoeffR = ei.value;
        if (n == 9) BEleakCur = ei.value;
        if (n == 10) leakBEemissionCoeff = ei.value;
        if (n == 11) BCleakCur = ei.value;
        if (n == 12) leakBCemissionCoeff = ei.value;
        if (n == 13 && isChargeAmount(ei.value)) junctionCapBE = ei.value;
        if (n == 14 && isPotential(ei.value)) junctionPotBE = ei.value;
        if (n == 15 && isGrading(ei.value)) junctionGradBE = ei.value;
        if (n == 16 && isChargeAmount(ei.value)) junctionCapBC = ei.value;
        if (n == 17 && isPotential(ei.value)) junctionPotBC = ei.value;
        if (n == 18 && isGrading(ei.value)) junctionGradBC = ei.value;
        if (n == 19 && isChargeAmount(ei.value)) transitTimeF = ei.value;
        if (n == 20 && isChargeAmount(ei.value)) transitTimeR = ei.value;
        updateModel();
        createModelMap();
        StoredModels.changed(modelMap, this);
        if (circuitDocument != null) {
            circuitDocument.simulator.updateModels();
        }
    }

    @Override
    public void setSimulationContext(CircuitDocument circuitDocument) {
        this.circuitDocument = circuitDocument;
    }

    void updateModel() {
    }

    public String dump() {
        createModelMap();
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

    /** Gives an unnamed model the first free generated name, as {@link DiodeModel#pickName} does. */
    public void pickName() {
        createModelMap();
        name = modelMap.freeName("transistormodel");
    }

    // ------------------------------------------------------------------ [SP_AGA_01_13] agent models

    /** @return true for an entry the editor hides (parts of built-in chips) */
    public boolean isInternal() {
        return internal;
    }

    /** @return the model flags */
    public int getFlags() {
        return flags;
    }

    /** @return the catalogue entry of that name (built-in, internal or user), or null; never creates one */
    public static TransistorModel findEntry(String name) {
        createModelMap();
        return name == null ? null : modelMap.get(name);
    }

    /** @return every catalogue entry, internal ones included (unordered) */
    public static java.util.List<TransistorModel> entries() {
        createModelMap();
        return modelMap.visible();
    }

    /** @return a copy of {@code base} under {@code name} that is not in the catalogue */
    public static TransistorModel createDetached(String name, TransistorModel base) {
        TransistorModel tm = base == null ? new TransistorModel() : new TransistorModel(base);
        tm.name = name;
        return tm;
    }

    /**
     * Parses the fields of a model line after its name (as {@link #undump} does) into a model
     * that is not in the catalogue.
     *
     * @throws RuntimeException when a field is missing or does not parse
     */
    public static TransistorModel undumpDetached(String name, StringTokenizer st) {
        TransistorModel tm = new TransistorModel();
        tm.name = name;
        tm.undump(st);
        return tm;
    }

    /** Registers a detached model as a new user entry under its name (create-only callers check the name). */
    public static void defineEntry(TransistorModel tm) {
        createModelMap();
        tm.readOnly = tm.builtIn = tm.internal = false;
        modelMap.putSession(tm.name, tm);
    }

    /**
     * [SP_AGA_03_11] "Identical": the model line {@link #dump()} writes, without marking the
     * entry dumped.
     */
    @Override
    public String modelLine() {
        return "32 " + CustomLogicModel.escape(name) + " " + flags + " " +
                satCur + " " + invRollOffF + " " + BEleakCur + " " + leakBEemissionCoeff + " " + invRollOffR + " " +
                BCleakCur + " " + leakBCemissionCoeff + " " + emissionCoeffF + " " + emissionCoeffR + " " + invEarlyVoltF + " " + invEarlyVoltR + " " + betaR
                + (hasChargeValues() ? " " + junctionCapBE + " " + junctionPotBE + " " + junctionGradBE + " " + junctionCapBC + " "
                        + junctionPotBC + " " + junctionGradBC + " " + transitTimeF + " " + transitTimeR : "");
    }

    /** [SP_IOF_02_09] The values of a SPICE model card for a transistor with this current gain. */
    public String getSpiceValues(double beta) {
        StringBuilder s = new StringBuilder();
        addSpice(s, "IS", satCur);
        addSpice(s, "BF", beta);
        addSpice(s, "BR", betaR);
        addSpice(s, "NF", emissionCoeffF);
        addSpice(s, "NR", emissionCoeffR);
        addSpice(s, "VAF", 1 / invEarlyVoltF);
        addSpice(s, "VAR", 1 / invEarlyVoltR);
        addSpice(s, "IKF", 1 / invRollOffF);
        addSpice(s, "IKR", 1 / invRollOffR);
        if (BEleakCur > 0) {
            addSpice(s, "ISE", BEleakCur);
            addSpice(s, "NE", leakBEemissionCoeff);
        }
        if (BCleakCur > 0) {
            addSpice(s, "ISC", BCleakCur);
            addSpice(s, "NC", leakBCemissionCoeff);
        }
        if (junctionCapBE > 0) {
            addSpice(s, "CJE", junctionCapBE);
            addSpice(s, "VJE", junctionPotBE);
            addSpice(s, "MJE", junctionGradBE);
        }
        if (junctionCapBC > 0) {
            addSpice(s, "CJC", junctionCapBC);
            addSpice(s, "VJC", junctionPotBC);
            addSpice(s, "MJC", junctionGradBC);
        }
        if (transitTimeF > 0) {
            addSpice(s, "TF", transitTimeF);
        }
        if (transitTimeR > 0) {
            addSpice(s, "TR", transitTimeR);
        }
        return s.toString();
    }

    /** An infinite value is left to the default of SPICE, which is infinite too. */
    private static void addSpice(StringBuilder s, String name, double value) {
        if (Double.isInfinite(value)) {
            return;
        }
        if (s.length() > 0) {
            s.append(' ');
        }
        s.append(name).append('=').append(SpiceNetlist.value(value));
    }
}
