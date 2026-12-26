package com.lushprojects.circuitjs1.client.agent;

import com.lushprojects.circuitjs1.client.element.SpiceNetlist;
import com.lushprojects.circuitjs1.client.ActionManager;
import com.google.gwt.json.client.JSONArray;
import com.google.gwt.json.client.JSONBoolean;
import com.google.gwt.json.client.JSONNumber;
import com.google.gwt.json.client.JSONObject;
import com.google.gwt.json.client.JSONString;
import com.lushprojects.circuitjs1.client.CircuitDocument;
import com.lushprojects.circuitjs1.client.DocumentScope;
import com.lushprojects.circuitjs1.client.ElementIdRegistry;
import com.lushprojects.circuitjs1.client.Point;
import com.lushprojects.circuitjs1.client.Scope;
import com.lushprojects.circuitjs1.client.ScopeManager;
import com.lushprojects.circuitjs1.client.ScopePlot;
import com.lushprojects.circuitjs1.client.element.CircuitElm;
import com.lushprojects.circuitjs1.client.element.CompositeElm;
import com.lushprojects.circuitjs1.client.element.CustomCompositeElm;
import com.lushprojects.circuitjs1.client.io.CircuitFormat;
import com.lushprojects.circuitjs1.client.io.CircuitFormatRegistry;
import com.lushprojects.circuitjs1.client.io.ModelDependencies;
import com.lushprojects.circuitjs1.client.io.json.JsonCircuitExporter;
import com.lushprojects.circuitjs1.client.util.EchoText;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * [SP_AGA_02_05] getCircuit — the circuit in agent form (ElementRecords of [SP_AGA_01_04]) — and
 * the non-file {@code exportCircuit} of [SP_AGA_02_14]. Both read the target document inside
 * {@code DocumentScope}: the simulation settings and the export's options come from the
 * document's own UI state (SP_AGA_03_08 R2), and the visible tab is not disturbed (R1).
 * <p>
 * PostRecord {@code net} names come from the document's own analysed nodes, named by the
 * {@link Connectivity} rules; a post is without {@code net} only when the document could not be
 * analysed.
 */
final class CircuitView {

    static final int DEFAULT_LIMIT = 200;
    static final int MAX_LIMIT = 500;

    private CircuitView() {
    }

    static void register(AgentApi api) {
        api.register("getCircuit", AgentApi.DocPolicy.OPTIONAL, AgentApi.BusyPolicy.SERVED, CircuitView::getCircuit);
        api.register("exportCircuit", AgentApi.DocPolicy.OPTIONAL, AgentApi.BusyPolicy.SERVED, CircuitView::exportCircuit);
    }

    /**
     * {@code getCircuit(detail?, ids?, offset?, limit?)} → {@code {elements, total, nextOffset?,
     * simulation, scopes, models?, modelsTruncated?}} ({@code models} on the {@code offset = 0} page).
     */
    static OperationResult getCircuit(AgentApi.Call call) {
        String detail = call.args.optEnum("detail", new String[] { "concise", "full" }, "concise");
        JSONArray ids = call.args.optArray("ids", 0, AgentCircuitConverter.MAX_ELEMENTS);
        int offset = call.args.optInt("offset", 0, Integer.MAX_VALUE, 0);
        int limit = call.args.optInt("limit", 1, MAX_LIMIT, DEFAULT_LIMIT);
        if (call.args.failed()) {
            return call.args.failure();
        }
        CircuitDocument doc = call.doc;
        Map<String, CircuitElm> byId = byId(doc);
        List<CircuitElm> selected = new ArrayList<>();
        if (ids != null) {
            List<Issue> unknown = new ArrayList<>();
            for (int i = 0; i < ids.size(); i++) {
                JSONString s = ids.get(i).isString();
                CircuitElm elm = s == null ? null : byId.get(s.stringValue());
                if (elm == null) {
                    unknown.add(unknownElement(s == null ? String.valueOf(ids.get(i)) : s.stringValue(), "ids[" + i + "]"));
                } else if (!selected.contains(elm)) {
                    selected.add(elm);
                }
            }
            if (!unknown.isEmpty()) {
                return OperationResult.failure(unknown);
            }
        } else {
            selected.addAll(doc.simulator.elmList);
        }
        sortById(selected);
        final boolean full = "full".equals(detail);
        final Catalogue cat = call.sim.getAgentCatalogue();
        final List<CircuitElm> page = selected.subList(Math.min(offset, selected.size()),
                Math.min(selected.size(), Math.min(offset, selected.size()) + limit));
        final int total = selected.size();
        final int end = Math.min(offset, total) + page.size();
        return DocumentScope.call(call.sim, doc, () -> {
            // PostRecord.net comes from the document's own analysed nodes
            // no net names from stale node indices when the analysis failed
            Connectivity.Nets nets = doc.ensureNodesAnalysed() ? Connectivity.nets(doc) : null;
            JSONArray list = new JSONArray();
            for (int i = 0; i < page.size(); i++) {
                JSONObject record = record(page.get(i), doc, cat, full, nets);
                if (full && ids != null && page.get(i) instanceof CompositeElm) {
                    putParts(record, (CompositeElm) page.get(i));
                }
                list.set(i, record);
            }
            JSONObject data = new JSONObject();
            data.put("elements", list);
            data.put("total", new JSONNumber(total));
            if (end < total) {
                data.put("nextOffset", new JSONNumber(end));
            }
            data.put("simulation", new JsonCircuitExporter(null).exportSimulation(doc));
            data.put("scopes", scopes(doc));
            if (offset == 0) {
                // [SP_AGA_02_05] the document's models, on the first page only
                ModelOps.DocumentModels models = ModelOps.documentModels(doc);
                data.put("models", models.models);
                if (models.truncated > 0) {
                    data.put("modelsTruncated", new JSONNumber(models.truncated));
                }
            }
            return OperationResult.success(data);
        });
    }

    /** {@code exportCircuit(format = "json")} → {@code {content}}; JSON element keys and SPICE names are the element IDs. */
    static OperationResult exportCircuit(AgentApi.Call call) {
        String format = call.args.optEnum("format", new String[] { "text", "json", "spice" }, "json");
        if (call.args.failed()) {
            return call.args.failure();
        }
        if ("spice".equals(format)) {
            return DocumentScope.call(call.sim, call.doc, () -> exportSpice(call.doc));
        }
        final CircuitFormat f = CircuitFormatRegistry.getById(format);
        return DocumentScope.call(call.sim, call.doc, () -> {
            JSONObject data = new JSONObject();
            data.put("content", new JSONString(f.createExporter().export(call.doc)));
            return OperationResult.success(data);
        });
    }

    /** [SP_IOF_02_09] {@code {content, leftOut, simplified}}; the lists are there when they are not empty. */
    private static OperationResult exportSpice(CircuitDocument doc) {
        SpiceNetlist netlist = ActionManager.getSpiceNetlist(doc);
        JSONObject data = new JSONObject();
        data.put("content", new JSONString(netlist.getText()));
        putNames(data, "leftOut", netlist.getLeftOut());
        putNames(data, "simplified", netlist.getNotes());
        return OperationResult.success(data);
    }

    private static void putNames(JSONObject data, String key, List<String> names) {
        if (names.isEmpty()) {
            return;
        }
        JSONArray array = new JSONArray();
        for (String name : names) {
            array.set(array.size(), new JSONString(name));
        }
        data.put(key, array);
    }

    // ---------------------------------------------------------------- records

    /**
     * [SP_AGA_01_04] The ElementRecord of {@code elm}. {@code concise} omits properties equal to
     * the type defaults and flags equal to the type default flags. {@code nets} names the posts'
     * nets (null: no {@code net} fields).
     */
    static JSONObject record(CircuitElm elm, CircuitDocument doc, Catalogue cat, boolean full, Connectivity.Nets nets) {
        String id = elm.getElementId();
        String typeName = elm.getJsonTypeName();
        Catalogue.TypeInfo type = cat.find(typeName);
        JSONObject r = new JSONObject();
        r.put("id", new JSONString(id));
        r.put("type", new JSONString(type != null ? type.type : typeName));
        r.put("start", CellGeometry.cellPoint(elm.getX(), elm.getY()));
        r.put("end", CellGeometry.cellPoint(elm.getX2(), elm.getY2()));

        String[] pins = PinNames.of(elm);
        JSONArray posts = new JSONArray();
        for (int i = 0; i < pins.length; i++) {
            Point p = elm.getPost(i);
            JSONObject post = new JSONObject();
            post.put("pin", new JSONString(pins[i]));
            post.put("index", new JSONNumber(i));
            if (p != null) {
                post.put("at", CellGeometry.cellPoint(p.x, p.y));
            }
            String net = nets == null ? null : nets.nameOf(elm.getNode(i));
            if (net != null) {
                post.put("net", new JSONString(net));
            }
            post.put("open", JSONBoolean.getInstance(doc.hasOpenMark(id + "." + pins[i])));
            posts.set(i, post);
        }
        r.put("posts", posts);

        JSONObject props = new JSONObject();
        for (Map.Entry<String, Object> e : PropertyValues.current(elm).entrySet()) {
            Catalogue.PropertyInfo info = type == null ? null : type.property(e.getKey());
            Catalogue.PropertyInfo shape = info != null ? info : Catalogue.describeValue(e.getKey(), e.getValue());
            if (shape == null) {
                continue; // structured value (list, map): not an agent property
            }
            if (!full && info != null && PropertyValues.same(e.getValue(), info.def, info.unit)) {
                continue;
            }
            props.put(e.getKey(), Catalogue.jsonValue(e.getValue()));
        }
        r.put("properties", props);
        int flags = elm.getJsonFlags();
        if (full || type == null || flags != type.defaultFlags) {
            r.put("flags", new JSONNumber(flags));
        }
        String desc = elm.getDescription();
        if (desc != null && !desc.isEmpty()) {
            r.put("description", new JSONString(desc));
        }
        return r;
    }

    /** [SP_AGA_02_05] At most this many parts of a subcircuit are listed. */
    private static final int MAX_PARTS = 100;

    /**
     * [SP_AGA_02_05] {@code parts}: what is inside a subcircuit, each with the numbers a probe or a
     * scope names it by, the parts of an inner subcircuit after it; {@code partsTruncated} counts the rest.
     */
    private static void putParts(JSONObject record, CompositeElm elm) {
        JSONArray parts = new JSONArray();
        int count = addParts(parts, elm, new ArrayList<>(), 0);
        record.put("parts", parts);
        if (count > parts.size()) {
            record.put("partsTruncated", new JSONNumber(count - parts.size()));
        }
    }

    private static int addParts(JSONArray out, CompositeElm around, List<Integer> path, int count) {
        List<CircuitElm> inside = around.getParts();
        for (int i = 0; i < inside.size(); i++) {
            CircuitElm part = inside.get(i);
            path.add(i);
            if (out.size() < MAX_PARTS) {
                out.set(out.size(), partRecord(part, path));
            }
            count++;
            if (part instanceof CustomCompositeElm) {
                count = addParts(out, (CompositeElm) part, path, count);
            }
            path.remove(path.size() - 1);
        }
        return count;
    }

    private static JSONObject partRecord(CircuitElm part, List<Integer> path) {
        JSONObject o = new JSONObject();
        JSONArray numbers = new JSONArray();
        for (int number : path) {
            numbers.set(numbers.size(), new JSONNumber(number));
        }
        o.put("part", numbers);
        o.put("type", new JSONString(part.getJsonTypeName()));
        JSONArray pins = new JSONArray();
        for (String pin : PinNames.of(part)) {
            pins.set(pins.size(), new JSONString(pin));
        }
        o.put("pins", pins);
        JSONObject props = new JSONObject();
        for (Map.Entry<String, Object> e : PropertyValues.current(part).entrySet()) {
            if (Catalogue.describeValue(e.getKey(), e.getValue()) != null) {
                props.put(e.getKey(), Catalogue.jsonValue(e.getValue()));
            }
        }
        o.put("properties", props);
        return o;
    }

    /** {@code {element, part?, quantity? | pin?}} of every docked scope view, in slot order. */
    static JSONArray scopes(CircuitDocument doc) {
        ScopeManager sm = doc.scopeManager;
        JSONArray list = new JSONArray();
        for (int i = 0; i < sm.getScopeCount(); i++) {
            Scope s = sm.getScope(i);
            if (s == null || s.plots == null || s.plots.isEmpty() || s.plots.get(0).getElm() == null) {
                continue;
            }
            ScopePlot plot = s.plots.get(0);
            JSONObject o = new JSONObject();
            o.put("element", new JSONString(plot.getCircuitElm().getElementId()));
            if (plot.getPath() != null) { // [SP_SCP_02_12]
                JSONArray part = new JSONArray();
                for (int number : plot.getPath().getNumbers()) {
                    part.set(part.size(), new JSONNumber(number));
                }
                o.put("part", part);
            }
            String q = AgentCircuitConverter.scopeQuantity(plot.getValue());
            if (q != null) {
                o.put("quantity", new JSONString(q));
            } else if (plot.getValue() >= Scope.VAL_PIN) {
                o.put("pin", new JSONNumber(plot.getValue() - Scope.VAL_PIN));
            }
            list.set(list.size(), o);
        }
        return list;
    }

    // ---------------------------------------------------------------- helpers

    /** @return the document's elements by ID */
    static Map<String, CircuitElm> byId(CircuitDocument doc) {
        Map<String, CircuitElm> map = new HashMap<>();
        for (CircuitElm elm : doc.simulator.elmList) {
            map.put(elm.getElementId(), elm);
        }
        return map;
    }

    static Issue unknownElement(String id, String where) {
        return Issue.of(IssueCode.UNKNOWN_ELEMENT, "Argument '" + where + "' names no element of the document: '" + EchoText.clip(id) + "'.",
                "getCircuit lists the element IDs.").elements(ElementIdRegistry.isValidId(id) ? id : "#?");
    }

    /** [SP_AGA_02_05] Ordering of records by element ID ({@link ElementIdRegistry#compareIds}). */
    static void sortById(List<CircuitElm> elms) {
        ModelDependencies.sortById(elms);
    }
}
