package com.lushprojects.circuitjs1.client.agent;

import com.google.gwt.core.client.Duration;
import com.google.gwt.core.client.GWT;
import com.google.gwt.json.client.JSONArray;
import com.google.gwt.json.client.JSONNumber;
import com.google.gwt.json.client.JSONObject;
import com.google.gwt.json.client.JSONString;
import com.google.gwt.json.client.JSONValue;
import com.lushprojects.circuitjs1.client.CirSim;
import com.lushprojects.circuitjs1.client.CircuitDocument;
import com.lushprojects.circuitjs1.client.DocumentManager;
import com.lushprojects.circuitjs1.client.DocumentScope;
import com.lushprojects.circuitjs1.client.element.CircuitElm;
import com.lushprojects.circuitjs1.client.run.Slices;
import com.lushprojects.circuitjs1.client.util.EchoText;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * [SP_AGA_02_10] {@code run} with {@code sweep}: one run from the initial conditions for each value
 * of one property.
 * <p>
 * Each run is made on a hidden copy of its own ({@code DocumentManager.openWorkingCopy}), so nothing
 * passes from one value to the next, and the document itself keeps its circuit, time, history and
 * modified flag, is not busy, and can be edited meanwhile: every copy is of the circuit as it was at
 * the call. The runs share one wall-clock budget. The values are checked before the first run; a
 * value the element refuses or changes only when it gets it is reported with its run.
 */
final class SweepController {

    static final int MAX_VALUES = 20;

    private final CirSim sim;
    private final CircuitDocument source;
    private final DocumentManager.CopySource state;
    /** The copy of the running value, else null. */
    private CircuitDocument copy;
    private final RunController.Request request;
    private final String elementId;
    private final String property;
    private final String unit;
    /** The values in the element's own property format. */
    private final List<Object> values;
    /** The element's properties before the first value. */
    private final Map<String, Object> original;
    private final AgentApi.Completion done;
    private final double start = Duration.currentTimeMillis();

    private int next;
    private boolean finished;
    /** The run of the last value was cancelled: the document was closed. */
    private boolean cancelled;
    private double steps;
    private final JSONArray runs = new JSONArray();
    private final List<Issue> issues = new ArrayList<>();
    private final Set<IssueCode> seen = new HashSet<>();

    private SweepController(AgentApi.Call call, RunController.Request request, CircuitElm elm, String property, String unit,
            List<Object> values, AgentApi.Completion done) {
        this.sim = call.sim;
        this.source = call.doc;
        this.state = sim.documentManager.copySource(source);
        this.request = request;
        this.elementId = elm.getElementId();
        this.property = property;
        this.unit = unit;
        this.values = values;
        this.done = done;
        this.original = PropertyValues.current(elm);
    }

    /** Checks {@code q.sweep} against the document of the call and starts, or completes at once. */
    static void start(AgentApi.Call call, RunController.Request q, AgentApi.Completion done) {
        List<Issue> issues = new ArrayList<>();
        List<Object> values = new ArrayList<>();
        SweepController[] sweep = new SweepController[1];
        DocumentScope.run(call.sim, call.doc, () -> sweep[0] = check(call, q, values, issues, done));
        if (sweep[0] == null) {
            done.complete(OperationResult.failure(issues));
            return;
        }
        Slices.afterVisibleFrame(call.sim, call.doc, sweep[0]::nextValue);
    }

    /** @return the sweep, or null with an issue */
    private static SweepController check(AgentApi.Call call, RunController.Request q, List<Object> values,
            List<Issue> issues, AgentApi.Completion done) {
        String id = text(q.sweep, "element", issues);
        String key = text(q.sweep, "property", issues);
        JSONValue v = q.sweep.get("values");
        JSONArray list = v == null ? null : v.isArray();
        if (list == null || list.size() < 1 || list.size() > MAX_VALUES) {
            issues.add(Issue.of(IssueCode.INVALID_VALUE, "Argument 'sweep.values' must be a list of 1 to " + MAX_VALUES + " values.",
                    "Pass the values of the property, e.g. [\"1k\", \"10k\"]."));
        }
        if (!issues.isEmpty()) {
            return null;
        }
        int cells = q.sampleAt == null ? 0 : q.sampleAt.length * q.probeCount() * list.size();
        if (cells > RunController.MAX_TOTAL_POINTS) {
            issues.add(Issue.of(IssueCode.INVALID_VALUE, "Argument 'sampleAt' gives " + cells + " values over the sweep, above "
                    + RunController.MAX_TOTAL_POINTS + ".", "Pass fewer times, probes or sweep values."));
            return null;
        }
        CircuitElm elm = CircuitView.byId(call.doc).get(id);
        if (elm == null) {
            issues.add(CircuitView.unknownElement(id, "sweep.element"));
            return null;
        }
        for (CircuitElm e : call.doc.simulator.elmList) {
            if (!e.hasDumpLine() && (e == elm || e.getPostCount() > 0)) {
                issues.add(Issue.of(IssueCode.INVALID_VALUE, "Element " + e.getElementId() + " (" + e.getJsonTypeName()
                        + ") cannot be copied, so the circuit cannot be swept.",
                        "Set each value with applyEdits and run with reset: true.").elements(e.getElementId()));
                return null;
            }
        }
        Catalogue.TypeInfo type = call.sim.getAgentCatalogue().find(elm.getJsonTypeName());
        Map<String, Catalogue.PropertyInfo> extra = EditOps.extraKeys(elm, type);
        for (int i = 0; i < list.size(); i++) {
            JSONObject one = new JSONObject();
            one.put(key, list.get(i));
            Map<String, Object> parsed = new LinkedHashMap<>();
            AgentCircuitConverter.readProperties(one, "sweep.values[" + i + "]", type, extra, false, parsed, issues, id);
            if (!issues.isEmpty()) {
                return null;
            }
            values.add(parsed.get(key));
        }
        Catalogue.PropertyInfo info = type == null ? null : type.property(key);
        info = info != null ? info : extra.get(key);
        return new SweepController(call, q, elm, key, info == null ? null : info.unit, values, done);
    }

    private static String text(JSONObject o, String key, List<Issue> issues) {
        JSONValue v = o.get(key);
        if (v == null || v.isString() == null) {
            issues.add(Issue.of(IssueCode.INVALID_VALUE, "Argument 'sweep." + key + "' must be a string.",
                    "Pass sweep: {element: \"R1\", property: \"resistance\", values: [\"1k\", \"10k\"]}."));
            return null;
        }
        return v.isString().stringValue();
    }

    // ---------------------------------------------------------------- the runs

    private void nextValue() {
        if (next < values.size() && !cancelled && sim.documentManager.isOpen(source)) {
            Slices.begin("sweep", source); // else it only completes
        }
        try {
            if (next >= values.size() && !cancelled) {
                finish("sweep_done", null);
                return;
            }
            if (cancelled || !sim.documentManager.isOpen(source)) {
                finish("cancelled", Issue.of(IssueCode.CANCELLED, "The document was closed during the sweep.",
                        "The runs made before are in the result."));
                return;
            }
            double left = request.budgetMs - (Duration.currentTimeMillis() - start);
            if (left < 1) {
                outOfBudget();
                return;
            }
            Object value = values.get(next);
            copy = sim.documentManager.openWorkingCopy(state);
            List<Issue> found = new ArrayList<>();
            Object[] effective = new Object[1];
            DocumentScope.run(sim, copy, () -> effective[0] = apply(value, found));
            RunController run = found.isEmpty()
                    ? RunController.prepare(sim, copy, request, (int) left, found, r -> ended(effective[0], r)) : null;
            if (run == null) {
                // the circuit with this value has no such probe, or the element cannot be built with it
                entry(effective[0], null, found);
                return;
            }
            if (!PropertyValues.same(value, effective[0], unit)) {
                note(EditOps.adjusted(elementId, property, effective[0],
                        "the requested " + EchoText.clip(PropertyValues.display(value))));
            }
            run.begin();
        } catch (Throwable t) {
            fail(t);
        } finally {
            Slices.end("sweep", source);
        }
    }

    /** Gives the element of the copy {@code value}, as {@code set} does. */
    private Object apply(Object value, List<Issue> found) {
        CircuitElm elm = CircuitView.byId(copy).get(elementId);
        LinkedHashMap<String, Object> all = new LinkedHashMap<>(original);
        all.put(property, value);
        elm.applyJsonProperties(all);
        elm.refreshAfterPropertyChange();
        String broken = elm.getBrokenSubcircuit();
        if (broken != null) {
            found.add(Issue.of(IssueCode.INVALID_VALUE, "Element " + elementId + ": the definition of subcircuit '"
                    + EchoText.clip(broken) + "' cannot be built.", "Choose another model.").elements(elementId));
        }
        sim.needAnalyze();
        copy.ensureNodesAnalysed();
        return PropertyValues.current(elm).get(property);
    }

    private void ended(Object value, OperationResult r) {
        try {
            entry(value, r.getData(), r.getIssues());
        } catch (Throwable t) {
            fail(t);
        }
    }

    /** Adds the result of one value and goes on with the next. */
    private void entry(Object value, JSONObject data, List<Issue> found) {
        closeCopy();
        JSONObject o = new JSONObject();
        o.put("value", Catalogue.jsonValue(value));
        boolean budget = false;
        if (data != null) {
            for (String key : new String[] { "reason", "tEnd", "steps", "cycles", "probes", "samples" }) {
                if (data.get(key) != null) {
                    o.put(key, data.get(key));
                }
            }
            steps += data.get("steps").isNumber().doubleValue();
            String reason = data.get("reason").isString().stringValue();
            budget = RunController.Reason.BUDGET_EXHAUSTED.wire.equals(reason);
            cancelled = RunController.Reason.CANCELLED.wire.equals(reason);
        }
        JSONArray codes = new JSONArray();
        for (Issue issue : found) {
            codes.set(codes.size(), new JSONString(issue.getCode().code()));
            if (issue.getCode() != IssueCode.BUDGET_EXHAUSTED && issue.getCode() != IssueCode.CANCELLED) {
                note(issue);
            }
        }
        if (codes.size() > 0) {
            o.put("issues", codes);
        }
        runs.set(runs.size(), o);
        next++;
        if (budget) {
            outOfBudget();
        } else {
            Slices.afterVisibleFrame(sim, source, this::nextValue);
        }
    }

    /** An issue of a run: the first one of each code goes to the issues of the call. */
    private void note(Issue issue) {
        if (seen.add(issue.getCode())) {
            issues.add(issue);
        }
    }

    private void closeCopy() {
        if (copy != null) {
            sim.documentManager.closeWorkingCopy(copy);
            copy = null;
        }
    }

    private void outOfBudget() {
        finish(RunController.Reason.BUDGET_EXHAUSTED.wire, Issue.of(IssueCode.BUDGET_EXHAUSTED,
                "The sweep used its wall-clock budget of " + request.budgetMs + " ms: " + runs.size() + " of " + values.size()
                        + " values were run, the last one maybe not to its end.",
                "Raise budgetMs (at most " + RunController.MAX_BUDGET_MS + "), shorten the span or pass fewer values."));
    }

    private void finish(String reason, Issue last) {
        finished = true;
        closeCopy();
        JSONObject data = new JSONObject();
        data.put("reason", new JSONString(reason));
        JSONObject what = new JSONObject();
        what.put("element", new JSONString(elementId));
        what.put("property", new JSONString(property));
        data.put("sweep", what);
        data.put("steps", new JSONNumber(steps));
        data.put("wallMs", new JSONNumber(Math.round(Duration.currentTimeMillis() - start)));
        data.put("runs", runs);
        OperationResult r = OperationResult.success(data);
        for (Issue issue : issues) {
            r.addIssue(issue);
        }
        if (last != null) {
            r.addIssue(last);
        }
        done.complete(r);
    }

    private void fail(Throwable t) {
        closeCopy();
        GWT.reportUncaughtException(t);
        if (finished) {
            return; // thrown by the receiver of the result
        }
        finished = true;
        done.complete(OperationResult.failure(Issue.of(IssueCode.INTERNAL_ERROR,
                "Internal error during the sweep: " + t.getMessage(), "Report the error; the document itself was not changed.")));
    }
}
