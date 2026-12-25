package com.lushprojects.circuitjs1.client.element;

import com.lushprojects.circuitjs1.client.CircuitDocument;
import com.lushprojects.circuitjs1.client.CircuitModels;

import com.google.gwt.user.client.ui.Button;
import com.lushprojects.circuitjs1.client.CircuitSimulator;
import com.lushprojects.circuitjs1.client.CustomLogicModel;
import com.lushprojects.circuitjs1.client.StringTokenizer;
import com.lushprojects.circuitjs1.client.dialog.EditInfo;
import com.lushprojects.circuitjs1.client.io.ModelSpecCodec;
import com.lushprojects.circuitjs1.client.util.Locale;

public class CustomLogicElm extends ChipElm {
    String modelName;
    int postCount;
    int inputCount, outputCount;
    CustomLogicModel model;
    boolean lastValues[];
    boolean patternValues[];
    boolean highImpedance[];
    static String lastModelName = "default";
    /** [SP_AGA_03_03] Model name that named no catalogue entry when the element was loaded, else null. */
    private String unresolvedModelName;

    public CustomLogicElm(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy);
        // the last used model may be another circuit's own
        modelName = CustomLogicModel.findEntry(lastModelName) != null ? lastModelName : "default";
        setupPins();
    }

    public CustomLogicElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f,
                          StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f, st);
        modelName = CircuitModels.loadedName(ModelSpecCodec.LOGIC, CustomLogicModel.unescape(st.nextToken()));
        // [SP_AGA_03_03] decided before the fallback below creates an entry for the name
        unresolvedModelName = CustomLogicModel.isUnresolved(modelName) ? modelName : null;
        updateModels();
        int i;
        for (i = 0; i != getPostCount(); i++) {
            if (pins[i].output) {
                setNodeVoltageDirect(i, parseDouble(st.nextToken()));
                pins[i].value = getNodeVoltage(i) > getThreshold();
            }
        }
        if (hasTriState())
            readImpedance(st.peekToken());
        if (inputCount > 0 && (!hasTriState() || impedanceKnown))
            outputsLoaded();
    }

    /** Which outputs are off is known: from a file, or from a run. */
    private boolean impedanceKnown;
    /** It came from a file, so the chip may wait with its saved outputs ({@link #keepsState}). */
    private boolean impedanceLoaded;

    /** @return one digit per output, 1 = off */
    private String writeImpedance() {
        StringBuilder sb = new StringBuilder();
        for (int i = inputCount; i != postCount; i++)
            sb.append(highImpedance[i] ? '1' : '0');
        return sb.toString();
    }

    /** Takes what {@link #writeImpedance} wrote; anything else is left out. */
    private void readImpedance(String digits) {
        if (digits == null || digits.length() != outputCount || !digits.matches("[01]+"))
            return;
        for (int i = 0; i != outputCount; i++)
            highImpedance[inputCount + i] = digits.charAt(i) == '1';
        impedanceKnown = impedanceLoaded = true;
    }

    @Override
    public void reset() {
        super.reset();
        lastValues = new boolean[postCount];
        patternValues = new boolean[26];
        impedanceKnown = impedanceLoaded = false;
    }

    @Override
    public java.util.Map<String, Object> getJsonState() {
        java.util.Map<String, Object> state = super.getJsonState();
        if (hasTriState() && impedanceKnown)
            state.put("off_outputs", writeImpedance());
        return state;
    }

    @Override
    public void applyJsonState(java.util.Map<String, Object> state) {
        super.applyJsonState(state);
        if (hasTriState())
            readImpedance(getJsonString(state, "off_outputs", null));
    }

    public String dump() {
        Object[] values = new Object[getPostCount() + 1];
        values[0] = CustomLogicModel.escape(modelName);

        // the code to do this in ChipElm doesn't work here because we don't know
        // how many pins to read until we read the model name!  So we have to
        // duplicate it here.
        int i;
        for (i = 0; i != getPostCount(); i++) {
            if (pins[i].output)
                values[i+1] = getNodeVoltage(i);
        }
        String line = dumpValues(super.dump(), values);
        return hasTriState() && impedanceKnown ? dumpValues(line, writeImpedance()) : line;
    }

    public String dumpModel() {
        if (model.isDumped())
            return "";
        return model.dump();
    }

    public void updateModels() {
        // the same model with the same pins: the outputs, and the inputs an edge is told by, stay
        boolean same = pins != null && model != null && modelName.equals(model.getCatalogueName());
        Pin[] oldPins = pins;
        boolean[] oldValues = lastValues, oldImpedance = highImpedance;
        int inputs = inputCount, outputs = outputCount;
        model = CustomLogicModel.getModelWithNameOrCopy(modelName, model);
        setupPins();
        if (same && inputs == inputCount && outputs == outputCount) {
            for (int i = 0; i != postCount; i++)
                pins[i].value = oldPins[i].value;
            lastValues = oldValues;
            highImpedance = oldImpedance;
        } else {
            impedanceKnown = impedanceLoaded = false;
        }
        allocNodes();
        setPoints();
    }

    @Override
    void setupPins() {
        if (modelName == null) {
            postCount = bits;
            allocNodes();
            return;
        }

        model = CustomLogicModel.getModelWithName(modelName);
        inputCount = model.inputs.length;
        outputCount = model.outputs.length;
        sizeY = inputCount > outputCount ? inputCount : outputCount;
        if (sizeY == 0)
            sizeY = 1;
        sizeX = 2;
        postCount = inputCount + outputCount;
        pins = new Pin[postCount];
        int i;
        for (i = 0; i != inputCount; i++) {
            pins[i] = new Pin(i, SIDE_W, model.inputs[i]);
            pins[i].fixName();
        }
        for (i = 0; i != outputCount; i++) {
            pins[i + inputCount] = new Pin(i, SIDE_E, model.outputs[i]);
            pins[i + inputCount].output = true;
            pins[i + inputCount].fixName();
        }
        lastValues = new boolean[postCount];
        patternValues = new boolean[26];
        highImpedance = new boolean[postCount];
    }

    public int getPostCount() {
        return postCount;
    }

    @Override
    public boolean isIdealOutput(int n) {
        return pins[n].output && !hasTriState();
    }

    @Override
    public int getVoltageSourceCount() {
        return outputCount;
    }

    // keep track of whether we have any tri-state outputs.  if not, then we can simplify things quite a bit, making the simulation faster
    boolean hasTriState() {
        return model == null ? false : model.triState;
    }

    public boolean nonLinear() {
        return hasTriState();
    }

    public int getInternalNodeCount() {
        // for tri-state outputs, we need an internal node to connect a voltage source to, and then connect a resistor from there to the output.
        // we do this for all outputs if any of them are tri-state
        return (hasTriState()) ? outputCount : 0;
    }

    public void stamp() {
        CircuitSimulator simulator = simulator();
        int add = (hasTriState()) ? outputCount : 0;
        for (int i = 0; i != getPostCount(); i++) {
            Pin p = pins[i];
            if (p.output) {
                simulator.stampVoltageSource(0, getNode(i + add), p.voltSource);
                if (hasTriState()) {
                    simulator.stampNonLinear(getNode(i + add));
                    simulator.stampNonLinear(getNode(i));
                }
            }
        }
    }

    public void doStep() {
        CircuitSimulator simulator = simulator();
        int i;
        int add = (hasTriState()) ? outputCount : 0;
        for (i = 0; i != getPostCount(); i++) {
            Pin p = pins[i];
            if (p.output) {
                // connect output voltage source (to internal node if tri-state, otherwise connect directly to output)
                simulator.updateVoltageSource(0, getNode(i + add), p.voltSource, p.value ? highVoltage : 0);

                // add resistor for tri-state if necessary
                if (hasTriState())
                    simulator.stampResistor(getNode(i + add), getNode(i), highImpedance[i] ? 1e8 : 1e-3);
            }
        }
    }

    /**
     * Whether a rule looks at a transition or at an output, so that the outputs are more than a function
     * of the inputs. Not when it is unknown which tri-state outputs were off (older files): an output
     * wrongly on while the chip waits would short its bus.
     */
    private boolean keepsState() {
        if (hasTriState() && !impedanceLoaded) {
            return false;
        }
        for (String left : model.rulesLeft) {
            if (left.indexOf('+') >= 0 || left.indexOf('-') >= 0 || left.length() > inputCount) {
                return true;
            }
        }
        return false;
    }

    @Override
    void primeEdgeInputs() {
        if (!keepsState()) {
            return; // it has been running, its last values are true
        }
        for (int i = 0; i != postCount; i++) {
            lastValues[i] = pins[i].value;
        }
    }

    void execute() {
        // the others run at once, so that what they drive can settle
        if (inputCount > 0 && skipExecuteAfterLoad(0) && keepsState()) {
            return;
        }
        impedanceKnown = true;
        int i;
        for (i = 0; i != model.rulesLeft.size(); i++) {
            // check for a match
            String rl = model.rulesLeft.get(i);
            int j;
            for (j = 0; j != rl.length(); j++) {
                char x = rl.charAt(j);
                if (x == '0' || x == '1') {
                    if (pins[j].value == (x == '1'))
                        continue;
                    break;
                }

                // don't care
                if (x == '?')
                    continue;

                // up transition
                if (x == '+') {
                    if (pins[j].value && !lastValues[j])
                        continue;
                    break;
                }

                // down transition
                if (x == '-') {
                    if (!pins[j].value && lastValues[j])
                        continue;
                    break;
                }

                // save pattern values
                if (x >= 'a' && x <= 'z') {
                    patternValues[x - 'a'] = pins[j].value;
                    continue;
                }

                // compare pattern values
                if (x >= 'A' && x <= 'z') {
                    if (patternValues[x - 'A'] != pins[j].value)
                        break;
                    continue;
                }
            }
            if (j != rl.length())
                continue;

            // success
            String rr = model.rulesRight.get(i);
            for (j = 0; j != rr.length(); j++) {
                char x = rr.charAt(j);
                highImpedance[j + inputCount] = false;
                if (x >= 'a' && x <= 'z')
                    pins[j + inputCount].value = patternValues[x - 'a'];
                else if (x == '_')
                    highImpedance[j + inputCount] = true;
                else
                    pins[j + inputCount].value = (x == '1');
            }
            break;
        }

        // save values for transition checking
        int j;
        for (j = 0; j != postCount; j++)
            lastValues[j] = pins[j].value;
    }

    public EditInfo getChipEditInfo(int n) {
        if (n == 0) {
            EditInfo ei = new EditInfo("Model Name", 0, -1, -1);
            ei.text = modelName;
            ei.disallowSliders();
            return ei;
        }
        if (n == 1) {
            EditInfo ei = new EditInfo("", 0, -1, -1);
            ei.button = new Button(Locale.LS("Edit Model"));
            return ei;
        }
        return null;
    }

    public void setChipEditValue(int n, EditInfo ei) {
        if (n == 0) {
            String newModelName = ei.textf.getText();
            if (modelName.equals(newModelName))
                return;
            modelName = lastModelName = ei.textf.getText();
            model = CustomLogicModel.getModelWithNameOrCopy(modelName, model);
            setupPins();
            allocNodes();
            setPoints();
            return;
        }
        if (n == 1) {
            circuitDocument.getDialogManager().showEditElementDialog(model);
            return;
        }
    }

    int getDumpType() {
        return 208;
    }

    public void getInfo(String arr[]) {
        super.getInfo(arr);
        arr[0] = model.infoText;
    }

    @Override
    public String getJsonTypeName() {
        return "CustomLogic";
    }

    @Override
    public java.util.Map<String, Object> getJsonProperties() {
        java.util.Map<String, Object> props = super.getJsonProperties();
        props.put("model_name", modelName);
        props.put("input_count", inputCount);
        props.put("output_count", outputCount);
        return props;
    }

    // [SP_AGA_01_05] exported but not applied: pin counts come from the logic model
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
        // input_count / output_count are derived from the bound model
        String name = getJsonString(properties, "model_name", null);
        if (name != null && !name.isEmpty()) {
            name = CircuitModels.loadedName(ModelSpecCodec.LOGIC, name);
            modelName = name;
            // [SP_AGA_03_03] a JSON load copies the previous model under an unknown name
            unresolvedModelName = CustomLogicModel.isUnresolved(name) ? name : null;
            // same model binding + pin setup as the text constructor
            updateModels();
        }
    }

    // [SP_AGA_03_03] "Model names": `model_name` names a custom logic model of the session
    @Override
    public String getJsonModelCatalogue(String key) {
        return "model_name".equals(key) ? "logic" : super.getJsonModelCatalogue(key);
    }

    @Override
    public String getUnresolvedModelName() {
        return unresolvedModelName;
    }

    @Override
    public boolean retryUnresolvedModel() {
        if (unresolvedModelName == null) {
            return true;
        }
        if (CustomLogicModel.isUnresolved(unresolvedModelName)) {
            return false;
        }
        // a model line later in the content defined it: take its pins
        unresolvedModelName = null;
        updateModels();
        return true;
    }
}
