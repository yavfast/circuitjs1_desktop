package com.lushprojects.circuitjs1.client.io;

import com.lushprojects.circuitjs1.client.util.EchoText;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * [SP_AGA_03_04] "Import reporting": collects every item a text or JSON import skipped, failed
 * or adjusted, with a stable code, a severity and its location — the line number (text) or the
 * element key / index (JSON). The caller passes one report to the importer
 * ({@link CircuitImporter#importCircuit(String, com.lushprojects.circuitjs1.client.CircuitDocument, int, ImportReport)});
 * user loads pass none, so every importer treats a null report as "do not collect" and keeps
 * logging to the console as before.
 * <p>
 * A text import also records here how to undo its changes to the session model catalogues
 * (diode, transistor, custom logic, composite models): one restorer per entry it creates or
 * replaces. A caller that rejects the import runs {@link #restoreModels()}, so no other document
 * sees a model change.
 * <p>
 * Lives in {@code io/} (L2): the agent package (L3) consumes it, importers never import the agent.
 */
public final class ImportReport {

    /** Codes of the SP_AGA_03_04 table (plus the schema failure), as written on the wire. */
    public static final String ELEMENT_SKIPPED = "import_element_skipped";
    public static final String SCHEMA_INVALID = "import_schema_invalid";
    public static final String SCOPE_LIMIT = "scope_limit";
    public static final String WIRE_SKIPPED = "import_wire_skipped";
    public static final String SETTING_INVALID = "import_setting_invalid";
    public static final String GEOMETRY_ADJUSTED = "import_geometry_adjusted";
    public static final String IDS_REGENERATED = "ids_regenerated";
    /** [SP_AGA_03_03] "Model names": an element names a model the session and the content lack. */
    public static final String INVALID_VALUE = "invalid_value";
    /** The same on a lenient load (the element simulates with a fallback model). */
    public static final String VALUE_ADJUSTED = "value_adjusted";
    /**
     * [SP_AGA_03_11] "Create-only names": a model line of agent content names a session model
     * that has a different definition.
     */
    public static final String NAME_TAKEN = "name_taken";

    public enum Severity {
        ERROR, WARNING, INFO
    }

    /** One reported item. */
    public static final class Item {
        public final String code;
        public final Severity severity;
        public final String message;
        /** 1-based line number of a text import, or 0 when not applicable. */
        public final int line;
        /** JSON element key (or {@code #<index>} of a scope/adjustable entry), or null. */
        public final String key;
        /** How to fix the item when the code's general hint does not fit, or null. */
        public final String hint;

        Item(String code, Severity severity, String message, int line, String key) {
            this(code, severity, message, line, key, null);
        }

        Item(String code, Severity severity, String message, int line, String key, String hint) {
            this.code = code;
            this.severity = severity;
            this.message = message;
            this.line = line;
            this.key = key;
            this.hint = hint;
        }
    }

    private final List<Item> items = new ArrayList<>();
    private final List<Runnable> modelRestorers = new ArrayList<>();
    private boolean strictModels;
    private boolean createOnlyModels;
    private boolean userLoad;

    /**
     * [SP_AGA_03_03] "Model names": an element naming a model that neither the session catalogue
     * nor the loaded content defines is an error (agent content) instead of a warning (a user
     * file opened by the agent, which loads as the user's load does).
     *
     * @return this report
     */
    public ImportReport strictModels() {
        strictModels = true;
        return this;
    }

    /**
     * [SP_AGA_03_11] "Create-only names" (agent {@code importCircuit} only): a model line whose name
     * exists in its catalogue is a no-op when its line is identical to the entry's, and an error
     * item {@link #NAME_TAKEN} otherwise; it never overwrites the entry. User loads and
     * {@code openFile} keep the editor's overwrite (with restorers).
     *
     * @return this report
     */
    public ImportReport createOnlyModels() {
        createOnlyModels = true;
        return this;
    }

    /**
     * Marks the report of a load the user started: messages the editor shows in a dialog (logic
     * rules that do not parse) are shown as without a report.
     *
     * @return this report
     */
    public ImportReport userLoad() {
        userLoad = true;
        return this;
    }

    /** @return true for the report of a load the user started ({@link #userLoad()}) */
    public boolean isUserLoad() {
        return userLoad;
    }

    /** @return true when the document does not hold everything the content describes */
    public boolean isIncomplete() {
        for (Item item : items) {
            if (isLoss(item)) {
                return true;
            }
        }
        return false;
    }

    /** @return true when the item leaves something out: an element, a wire, a scope, a setting, a model name */
    public static boolean isLoss(Item item) {
        return !GEOMETRY_ADJUSTED.equals(item.code) && !IDS_REGENERATED.equals(item.code);
    }

    /** @return true when model lines must not change existing entries ({@link #createOnlyModels()}) */
    public boolean isCreateOnlyModels() {
        return createOnlyModels;
    }

    /**
     * Reports an element whose model name resolved to no catalogue entry: {@link #INVALID_VALUE}
     * (error) on a strict report, else {@link #VALUE_ADJUSTED} (warning).
     *
     * @param where "line 12" or "element D1" (start of the message)
     * @param missingSubcircuit the element keeps its place without pins, else it has a fallback model
     * @param line  1-based text line, or 0
     * @param key   JSON element key, or null
     */
    public void addUnresolvedModel(String where, String modelName, boolean missingSubcircuit, int line, String key) {
        String message = where + ": model '" + EchoText.clip(modelName) + "' is neither in the session model catalogue nor defined by the content";
        if (strictModels) {
            items.add(new Item(INVALID_VALUE, Severity.ERROR, message, line, key));
        } else {
            items.add(new Item(VALUE_ADJUSTED, Severity.WARNING, message
                    + (missingSubcircuit ? "; it is kept without pins until the subcircuit is defined" : "; it simulates with a fallback model"),
                    line, key));
        }
    }

    /**
     * [SP_ELB_02_06] "A definition that cannot be built": an element that keeps its place without
     * pins; the severity is that of an unresolved model name.
     */
    public void addBrokenSubcircuit(String where, String name, int line, String key) {
        items.add(new Item(strictModels ? INVALID_VALUE : VALUE_ADJUSTED, strictModels ? Severity.ERROR : Severity.WARNING,
                where + ": the definition of subcircuit '" + EchoText.clip(name) + "' cannot be built"
                        + (strictModels ? "" : "; the element is kept without pins"),
                line, key, "Check the elements, nodes and pins of the definition; a subcircuit cannot contain itself."));
    }

    /**
     * [SP_AGA_03_11] "No dialogs": a model line whose content the model cannot use as written (a
     * logic rule line that does not parse) — {@link #INVALID_VALUE} (error) on a create-only
     * report (agent content), else {@link #VALUE_ADJUSTED} (warning: the model loads as the
     * editor loads it). Never an alert.
     *
     * @param message what is wrong, starting with "line N"
     * @param hint    how to fix it
     * @param line    1-based text line
     */
    public void addModelLineProblem(String message, String hint, int line) {
        if (createOnlyModels) {
            items.add(new Item(INVALID_VALUE, Severity.ERROR, message, line, null, hint));
        } else {
            items.add(new Item(VALUE_ADJUSTED, Severity.WARNING, message, line, null, hint));
        }
    }

    /**
     * [SP_AGA_03_12] An entry of a JSON {@code models} section that is not loaded as written
     * (invalid, or a logic model whose rules do not parse): {@link #INVALID_VALUE} (error) on a
     * create-only report (agent content), else {@link #VALUE_ADJUSTED} (warning: the entry is
     * skipped or loads as the editor loads it). Never an alert.
     *
     * @param message what is wrong, starting with the entry ("models[2]: …")
     * @param hint    how to fix it
     */
    public void addModelEntryProblem(String message, String hint) {
        if (createOnlyModels) {
            items.add(new Item(INVALID_VALUE, Severity.ERROR, message, 0, null, hint));
        } else {
            items.add(new Item(VALUE_ADJUSTED, Severity.WARNING, message, 0, null, hint));
        }
    }

    /** Adds an item reported at a text line (1-based). */
    public void addAtLine(String code, Severity severity, String message, int line) {
        items.add(new Item(code, severity, message, line, null));
    }

    /** Adds an item reported for a JSON element key (null when the item has no key). */
    public void addForKey(String code, Severity severity, String message, String key) {
        addForKey(code, severity, message, key, null);
    }

    /** The same with a hint of its own, where the general one of the code does not fit. */
    public void addForKey(String code, Severity severity, String message, String key, String hint) {
        items.add(new Item(code, severity, message, 0, key, hint));
    }

    /** [SP_SCP_02_12] A scope that is left out: the part or the pin it plots is not there. */
    public void addScopeOfMissingPart(String key) {
        items.add(new Item(VALUE_ADJUSTED, Severity.WARNING, "a scope is left out: its subcircuit does not have the part or the pin", 0, key,
                "Give part and pin of a scope as an export of this circuit has them."));
    }

    /** @return every item in report order (read-only) */
    public List<Item> getItems() {
        return Collections.unmodifiableList(items);
    }

    /** @return true when any item is an error (the caller rejects the import) */
    public boolean hasErrors() {
        for (Item i : items) {
            if (i.severity == Severity.ERROR) {
                return true;
            }
        }
        return false;
    }

    /**
     * Records how to put one model catalogue entry back as it was before this import changed it.
     * Called by the text importer before it undumps a model line.
     */
    public void addModelRestorer(Runnable restorer) {
        if (restorer != null) {
            modelRestorers.add(restorer);
        }
    }

    /** Restores every recorded model catalogue entry, newest change first. */
    public void restoreModels() {
        for (int i = modelRestorers.size() - 1; i >= 0; i--) {
            modelRestorers.get(i).run();
        }
        modelRestorers.clear();
    }
}
