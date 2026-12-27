package com.lushprojects.circuitjs1.client.agent;

import com.google.gwt.core.client.GWT;
import com.google.gwt.json.client.JSONArray;
import com.google.gwt.json.client.JSONNull;
import com.google.gwt.json.client.JSONNumber;
import com.google.gwt.json.client.JSONObject;
import com.google.gwt.json.client.JSONString;
import com.google.gwt.json.client.JSONValue;
import com.google.gwt.user.client.Timer;
import com.lushprojects.circuitjs1.client.CirSim;
import com.lushprojects.circuitjs1.client.CircuitDocument;
import com.lushprojects.circuitjs1.client.CircuitSimulator;
import com.lushprojects.circuitjs1.client.DocumentScope;
import com.lushprojects.circuitjs1.client.element.CircuitElm;
import com.lushprojects.circuitjs1.client.run.SimulationRun;
import com.lushprojects.circuitjs1.client.util.EchoText;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * [SP_AGA_02_10] {@code run}: advances the simulated time of one document under agent control,
 * with probes ([SP_AGA_04_02] run state). The stepping itself — busy, slices, end conditions,
 * cancel, exceptions — is the shared engine {@link SimulationRun} ([SP_APC_02_08]); this class is
 * its client and holds what only the agent contract has:
 * <ol>
 * <li><b>Validation</b> (synchronous): arguments, probe targets ({@link Readings#resolveAll}) and
 *     the stop state. A rejection completes at once with {@code ok = false}; a document in a stop
 *     state without {@code reset} completes at once with {@code solver_stop} and no step.</li>
 * <li><b>First sample.</b> The run's start state is sampled only when the circuit is solved
 *     ({@link CircuitSimulator#isSolved}); after an import, an edit or a reset the first sample
 *     follows the first timestep, so {@code samples} is {@code steps + 1} or {@code steps}.</li>
 * <li><b>Settle mode.</b> The span is {@code maxSpan} ({@code settle_timeout} when reached) and the
 *     settle detector is the engine's client condition ({@code settled}).</li>
 * <li><b>Completion.</b> The result is built when the run ends and delivered exactly once on a
 *     zero-delay task of its own (a cancel arrives inside a user action). An exception inside a
 *     slice adds an {@code internal_error} issue.</li>
 * </ol>
 * <p>
 * The arguments are a {@link Request}; {@link #prepare} makes a run of it for a document. A request
 * with {@code sweep} is a run for each value on a hidden copy of the document
 * ({@link SweepController}).
 * <p>
 * Issues: the solver events present when the run started plus those raised during it, each code
 * once ([SP_AGA_03_06]); the stop issue for {@code solver_stop}; a warning with the reason's code
 * for {@code budget_exhausted}, {@code settle_timeout} and {@code cancelled}; for
 * {@code stop_trigger} a warning naming the element.
 */
final class RunController implements SimulationRun.Client {

    static final int MAX_PROBES = 16;
    static final int DEFAULT_MAX_POINTS = 200;
    static final int MIN_MAX_POINTS = 10;
    /** Upper bound of {@code maxPoints} per probe and of its sum over the probes. */
    static final int MAX_TOTAL_POINTS = 2000;
    static final int DEFAULT_BUDGET_MS = 10000;
    static final int MIN_BUDGET_MS = 100;
    static final int MAX_BUDGET_MS = 120000;
    static final double DEFAULT_TOLERANCE = 1e-4;
    static final double DEFAULT_MAX_SPAN = 1;
    /** Default settle window in maximum time steps. */
    static final int DEFAULT_WINDOW_STEPS = 50;

    static final int MAX_SAMPLE_TIMES = 100;

    /** [SP_SIM_02_07] What finds an operating point without waiting for it. */
    private static final String DC_HINT = " For the DC operating point set dcOnReset (simControl configure) and run with reset:"
            + " the circuit then starts there.";

    private static final String[] MODES = { "span", "settle" };

    /** The validated arguments of {@code run} that do not depend on a circuit. */
    static final class Request {
        boolean settleMode;
        double span;
        double tolerance = DEFAULT_TOLERANCE;
        /** NaN: {@link #DEFAULT_WINDOW_STEPS} maximum time steps. */
        double window = Double.NaN;
        double maxSpan = DEFAULT_MAX_SPAN;
        int budgetMs;
        JSONArray probes;
        double recordFrom = Double.NaN;
        int maxPoints;
        boolean reset;
        /** [SP_AGA_02_10] sampleAt: increasing simulated times (s), or null. */
        double[] sampleAt;
        /** [SP_AGA_02_10] cycles: the name of the reference probe, or null, and its level. */
        String cycleProbe;
        double cycleLevel;
        JSONValue cycleLevelArg;
        /** The {@code sweep} argument as given, or null. */
        JSONObject sweep;

        int probeCount() {
            return probes == null ? 0 : probes.size();
        }
    }

    /** Why a run ended ([SP_AGA_02_10] {@code reason}). */
    enum Reason {
        SPAN_REACHED("span_reached"),
        SETTLED("settled"),
        SETTLE_TIMEOUT("settle_timeout"),
        SOLVER_STOP("solver_stop"),
        STOP_TRIGGER("stop_trigger"),
        BUDGET_EXHAUSTED("budget_exhausted"),
        CANCELLED("cancelled");

        final String wire;

        Reason(String wire) {
            this.wire = wire;
        }
    }

    static void register(AgentApi api) {
        api.registerAsync("run", AgentApi.DocPolicy.OPTIONAL, AgentApi.BusyPolicy.REJECTED, RunController::start);
    }

    // ---------------------------------------------------------------- configuration

    private final CirSim sim;
    private final CircuitDocument doc;
    private final AgentApi.Completion done;
    private final boolean settleMode;
    private final double tolerance;
    private final double window;
    private final double maxSpan;
    private final int budgetMs;
    private final SimulationRun run;
    /** Absolute simulated time from which probes record; NaN: from the run start. */
    private final double recordFrom;
    private final boolean reset;
    private final List<ProbeRecorder> recorders;
    private final double[] sampleAt;
    /** Records whole cycles only, or null. */
    private final CycleWindow cycles;
    /** The probes are given without their series: a run of a sweep, or {@code maxPoints: 0}. */
    private final boolean summaryOnly;
    /** Simulator nodes of the document's nets (the settle condition reads every net voltage). */
    private final int[] netNodes;

    // ---------------------------------------------------------------- state

    private Reason reason;
    private SettleDetector settle;
    /** The probe values at each time of {@link #sampleAt} reached so far, in probe order. */
    private final List<double[]> samples = new ArrayList<>();
    private double recordStart;
    /** Solver events present at the start and raised during the run, in order. */
    private final List<CircuitSimulator.SolverEvent> events = new ArrayList<>();
    private Issue internalError;

    private RunController(CirSim sim, CircuitDocument doc, Request q, int budgetMs, AgentApi.Completion done,
            List<ProbeRecorder> recorders, int[] netNodes) {
        this.sim = sim;
        this.doc = doc;
        this.done = done;
        this.settleMode = q.settleMode;
        this.tolerance = q.tolerance;
        this.window = Double.isNaN(q.window) ? DEFAULT_WINDOW_STEPS * doc.simulator.maxTimeStep : q.window;
        this.maxSpan = q.maxSpan;
        this.budgetMs = budgetMs;
        this.recordFrom = q.recordFrom;
        this.reset = q.reset;
        this.sampleAt = q.sampleAt;
        this.summaryOnly = q.sweep != null || q.maxPoints == 0;
        this.recorders = recorders;
        this.cycles = q.cycleProbe == null ? null : new CycleWindow(recorders, indexOf(recorders, q.cycleProbe), q.cycleLevel);
        this.netNodes = netNodes;
        boolean wires = false;
        for (ProbeRecorder r : recorders) {
            // element current/power probes read wire currents, which a frame may compute late
            wires |= r.target.kind == Readings.ProbeTarget.Kind.ELEMENT && !"voltage".equals(r.target.quantity);
        }
        // the document is repainted after every slice when it is the visible tab
        this.run = new SimulationRun(sim, doc, this, settleMode ? maxSpan : q.span, budgetMs, 0, wires);
    }

    private static int indexOf(List<ProbeRecorder> recorders, String name) {
        for (int i = 0; i < recorders.size(); i++) {
            if (recorders.get(i).target.name.equals(name)) {
                return i;
            }
        }
        return -1;
    }

    // ---------------------------------------------------------------- validation and start

    /** The {@code run} contract: validates, then starts the sliced run or completes at once. */
    static void start(final AgentApi.Call call, final AgentApi.Completion done) {
        Request q = parse(call.args);
        if (q == null) {
            done.complete(call.args.failure());
            return;
        }
        final CircuitDocument doc = call.doc;
        if (doc.simulator.elmList.isEmpty()) {
            done.complete(OperationResult.failure(Issue.of(IssueCode.INVALID_VALUE,
                    "Argument 'doc': document " + DocumentHandles.of(doc) + " has no elements to simulate.",
                    "Import or add a circuit first.")));
            return;
        }
        List<Issue> issues = new ArrayList<>();
        RunController controller = prepare(call.sim, doc, q, q.budgetMs, issues, done);
        if (controller == null) {
            done.complete(OperationResult.failure(issues));
            return;
        }
        if (q.sweep != null) {
            // the probes are valid for this circuit; the runs are made on a copy of it
            SweepController.start(call, q, done);
            return;
        }
        controller.begin();
    }

    /** @return the arguments, or null when one is invalid (recorded in {@code a}) */
    private static Request parse(AgentArgs a) {
        Request q = new Request();
        q.settleMode = "settle".equals(a.optEnum("mode", MODES, "span"));
        if (!q.settleMode) {
            if (!a.has("span")) {
                a.invalid("span", "is required in span mode", "Pass span as seconds or a unit string, e.g. \"20 ms\".");
            } else {
                q.span = positive(a, "span", a.raw("span"), "s");
            }
        }
        JSONValue settleArg = a.raw("settle");
        if (settleArg != null) {
            JSONObject so = settleArg.isObject();
            if (so == null) {
                a.invalid("settle", "must be an object {tolerance?, window?, maxSpan?}", "Pass settle: {tolerance: 1e-4, maxSpan: 1}.");
            } else {
                if (present(so, "tolerance")) {
                    q.tolerance = positive(a, "settle.tolerance", so.get("tolerance"), "V");
                }
                if (present(so, "window")) {
                    q.window = positive(a, "settle.window", so.get("window"), "s");
                }
                if (present(so, "maxSpan")) {
                    q.maxSpan = positive(a, "settle.maxSpan", so.get("maxSpan"), "s");
                }
            }
        }
        q.budgetMs = a.optInt("budgetMs", MIN_BUDGET_MS, MAX_BUDGET_MS, DEFAULT_BUDGET_MS);
        q.probes = a.optArray("probes", 0, MAX_PROBES);
        if (a.has("recordFrom")) {
            Double rf = PropertyValues.parseNumber(a.raw("recordFrom"), "s");
            if (rf == null) {
                a.invalid("recordFrom", "must be a time in seconds", "Pass an absolute simulated time, e.g. 0.002 or \"2 ms\".");
            } else {
                q.recordFrom = rf;
            }
        }
        q.maxPoints = a.optInt("maxPoints", 0, MAX_TOTAL_POINTS, DEFAULT_MAX_POINTS);
        if (q.maxPoints > 0 && q.maxPoints < MIN_MAX_POINTS) {
            a.invalid("maxPoints", "is out of range", "Use a value from " + MIN_MAX_POINTS + " to " + MAX_TOTAL_POINTS
                    + ", or 0 for the stats without a series.");
        }
        q.reset = a.optBool("reset", false);
        if (a.has("sweep")) {
            q.sweep = a.raw("sweep").isObject();
            if (q.sweep == null) {
                a.invalid("sweep", "must be an object {element, property, values}",
                        "Pass e.g. {element: \"R1\", property: \"resistance\", values: [\"1k\", \"10k\"]}.");
            } else {
                if (a.has("reset") && !q.reset) {
                    a.invalid("reset", "cannot be false with sweep", "Omit reset: every value starts from the initial conditions.");
                }
                if (a.has("maxPoints")) {
                    a.invalid("maxPoints", "is not used with sweep", "Omit maxPoints: a sweep gives stats and sampleAt values, no series.");
                }
                q.reset = true;
            }
        }
        q.sampleAt = sampleTimes(a, q);
        cycles(a, q);
        int probeCount = q.probeCount();
        if (!a.failed() && probeCount * q.maxPoints > MAX_TOTAL_POINTS && q.sweep == null) {
            a.invalid("maxPoints", "gives " + probeCount + " x " + q.maxPoints + " = " + (probeCount * q.maxPoints)
                    + " points, above " + MAX_TOTAL_POINTS, "Keep maxPoints x probes at most " + MAX_TOTAL_POINTS + ".");
        }
        return a.failed() ? null : q;
    }

    private static void cycles(AgentArgs a, Request q) {
        if (!a.has("cycles")) {
            return;
        }
        JSONObject o = a.raw("cycles").isObject();
        JSONValue probe = o == null ? null : o.get("probe");
        if (probe == null || probe.isString() == null) {
            a.invalid("cycles", "must be an object {probe, level?}", "Pass e.g. {probe: \"out\", level: 0}: the name of a probe of this run.");
            return;
        }
        if (q.settleMode) {
            a.invalid("cycles", "is not used with mode settle", "Use mode span: a circuit with cycles does not settle.");
            return;
        }
        q.cycleProbe = probe.isString().stringValue();
        if (present(o, "level")) {
            q.cycleLevelArg = o.get("level");
        }
    }

    private static double[] sampleTimes(AgentArgs a, Request q) {
        JSONArray list = a.optArray("sampleAt", 1, MAX_SAMPLE_TIMES);
        if (list == null) {
            return null;
        }
        if (q.probeCount() == 0) {
            a.invalid("sampleAt", "needs probes", "Pass the probes whose values you want at these times.");
            return null;
        }
        double[] times = new double[list.size()];
        for (int i = 0; i < times.length; i++) {
            Double t = PropertyValues.parseNumber(list.get(i), "s");
            if (t == null || t < 0 || i > 0 && t <= times[i - 1]) {
                a.invalid("sampleAt[" + i + "]", t == null ? "must be a time in seconds" : "must be a time later than the one before it",
                        "Pass increasing absolute simulated times, e.g. [0.001, \"2 ms\"].");
                return null;
            }
            times[i] = t;
        }
        return times;
    }

    /**
     * Resolves the probes of {@code q} in {@code doc} and makes the run, which {@link #begin}
     * starts.
     *
     * @param budgetMs wall time this run may take
     * @return null when a probe has no target (problems in {@code issues})
     */
    static RunController prepare(CirSim sim, CircuitDocument doc, Request q, int budgetMs, List<Issue> issues,
            AgentApi.Completion done) {
        final List<ProbeRecorder> recorders = new ArrayList<>();
        final List<Integer> nodes = new ArrayList<>();
        DocumentScope.run(sim, doc, () -> {
            // the probes need only the nets; a reset run resets and stamps in its first slice,
            // so stamping here too would LU-factor a linear circuit twice (O(m³) each)
            if (q.reset) {
                doc.ensureNodesAnalysed();
            } else {
                // [SP_SLV_02_09] a pending solver-mode change re-stamps here, before the run owns
                // the document (a reset run adopts it just before it starts, in begin)
                doc.ensureAnalysed();
            }
            if (!q.reset && q.sampleAt != null && q.sampleAt[0] < doc.simulator.t - doc.simulator.maxTimeStep * 1e-6) {
                issues.add(Issue.of(IssueCode.INVALID_VALUE, "Argument 'sampleAt': the time " + q.sampleAt[0]
                        + " s is before the start of the run at " + doc.simulator.t + " s.",
                        "Pass later times, or reset: true to run from 0."));
            }
            Connectivity.Nets nets = Connectivity.nets(doc);
            if (q.probeCount() > 0) {
                List<Readings.ProbeTarget> targets = Readings.resolveAll(q.probes, "probes", nets, CircuitView.byId(doc), issues);
                if (targets != null) {
                    for (Readings.ProbeTarget t : targets) {
                        recorders.add(new ProbeRecorder(t, q.maxPoints));
                    }
                }
            }
            if (q.cycleProbe != null && issues.isEmpty()) {
                resolveCycles(q, recorders, issues);
            }
            if (nets.analysed) {
                for (Connectivity.Net n : nets.list) {
                    if (n.node > 0) {
                        nodes.add(n.node);
                    }
                }
            }
        });
        if (!issues.isEmpty()) {
            return null;
        }
        int[] netNodes = new int[nodes.size()];
        for (int i = 0; i < netNodes.length; i++) {
            netNodes[i] = nodes.get(i);
        }
        return new RunController(sim, doc, q, budgetMs, done, recorders, netNodes);
    }

    /** Finds the reference probe of {@code cycles} and reads the level in its unit. */
    private static void resolveCycles(Request q, List<ProbeRecorder> recorders, List<Issue> issues) {
        int reference = indexOf(recorders, q.cycleProbe);
        if (reference < 0) {
            List<String> names = new ArrayList<>();
            for (ProbeRecorder r : recorders) {
                names.add(EchoText.clip(r.target.name));
            }
            issues.add(Issue.of(IssueCode.INVALID_VALUE, "Argument 'cycles.probe': no probe of this run has the name '"
                    + EchoText.clip(q.cycleProbe) + "'.", names.isEmpty() ? "Pass probes too." : "Use one of: " + String.join(", ", names) + "."));
            return;
        }
        if (q.cycleLevelArg == null) {
            return;
        }
        String unit = recorders.get(reference).target.unit();
        Double level = PropertyValues.parseNumber(q.cycleLevelArg, unit);
        if (level == null) {
            issues.add(Issue.of(IssueCode.INVALID_VALUE, "Argument 'cycles.level' must be a number or a unit string in " + unit + ".",
                    "Pass the value the probe rises through once in a cycle."));
        } else {
            q.cycleLevel = level;
        }
    }

    /** Starts the run, or completes at once when the document is stopped and is not reset. */
    void begin() {
        collectEvents();
        if (!reset && SolverEvents.stopIssue(doc) != null) {
            // [SP_AGA_02_10] a stopped document is not stepped without reset
            reason = Reason.SOLVER_STOP;
            done.complete(safeResult());
            return;
        }
        if (reset) {
            // [SP_SLV_02_09] a pending solver-mode change applies to the reset stamp
            doc.consumeSolverRestamp(false);
        }
        run.start();
    }

    private static boolean present(JSONObject o, String key) {
        JSONValue v = o.get(key);
        return v != null && v.isNull() == null;
    }

    /** @return a positive number or unit string ({@code unit}); records invalid_value otherwise */
    private static double positive(AgentArgs a, String name, JSONValue v, String unit) {
        Double d = PropertyValues.parseNumber(v, unit);
        if (d == null || d <= 0) {
            a.invalid(name, d == null ? "is not a number or unit string" : "must be greater than 0",
                    "Pass a positive value, e.g. " + ("V".equals(unit) ? "1e-4 or \"0.1 mV\"." : "0.005 or \"5 ms\"."));
            return 1;
        }
        return d;
    }

    // ---------------------------------------------------------------- run engine callbacks

    @Override
    public void onFirstSlice() {
        if (reset) {
            // the user's Reset: time 0, element state, scope histories, stop state
            sim.resetAction();
        }
    }

    @Override
    public void onStarted(double tStart) {
        recordStart = Double.isNaN(recordFrom) ? tStart : recordFrom;
        if (settleMode) {
            settle = new SettleDetector(netNodes.length, window, tolerance);
        }
        // [SP_AGA_02_10] First sample: the state the run starts from, only when it is solved
        // (after an import, an edit or a reset the node voltages are not; the first timestep
        // gives the first sample)
        if (doc.simulator.isSolved()) {
            sample(tStart);
        }
    }

    /** [SP_AGA_02_10] After every timestep, forced ones included, the probes record. */
    @Override
    public boolean onStep(double t, boolean forced) {
        sample(t);
        return settle != null && settle.settled();
    }

    @Override
    public void onSliceEnd() {
        collectEvents();
    }

    private void sample(double t) {
        if (t >= recordStart) {
            if (cycles != null) {
                double[] values = new double[recorders.size()];
                for (int i = 0; i < values.length; i++) {
                    values[i] = recorders.get(i).target.value(doc);
                }
                cycles.sample(t, values);
            } else {
                for (ProbeRecorder r : recorders) {
                    r.record(t, r.target.value(doc));
                }
            }
        }
        sampleTable(t);
        if (settle != null) {
            settle.begin(t);
            for (int i = 0; i < netNodes.length; i++) {
                settle.add(i, Readings.netVoltage(doc, netNodes[i]));
            }
        }
    }

    /** [SP_AGA_02_10] sampleAt: each time gets the values of the first sample at or after it. */
    private void sampleTable(double t) {
        if (sampleAt == null) {
            return;
        }
        // simulated time is a sum of steps: a step that lands on the time may read a hair less
        double slack = doc.simulator.maxTimeStep * 1e-6;
        while (samples.size() < sampleAt.length && t + slack >= sampleAt[samples.size()]) {
            double[] row = new double[recorders.size()];
            for (int i = 0; i < row.length; i++) {
                row[i] = recorders.get(i).target.value(doc);
            }
            samples.add(row);
        }
    }

    /** @return {@code {t: number[], values: {probe name: number[]}}}; the times the run reached */
    private JSONObject samplesJson() {
        JSONArray times = new JSONArray();
        for (int i = 0; i < samples.size(); i++) {
            times.set(i, ProbeRecorder.num(sampleAt[i], ProbeRecorder.TIME_DIGITS));
        }
        JSONObject values = new JSONObject();
        for (int p = 0; p < recorders.size(); p++) {
            JSONArray column = new JSONArray();
            for (int i = 0; i < samples.size(); i++) {
                double v = samples.get(i)[p];
                column.set(i, Double.isNaN(v) || Double.isInfinite(v) ? JSONNull.getInstance()
                        : ProbeRecorder.num(v, ProbeRecorder.VALUE_DIGITS));
            }
            values.put(recorders.get(p).target.name, column);
        }
        JSONObject o = new JSONObject();
        o.put("t", times);
        o.put("values", values);
        return o;
    }

    // ---------------------------------------------------------------- completion

    @Override
    public void onEnd(SimulationRun.End end, Throwable failure) {
        reason = reasonOf(end);
        if (failure != null) {
            internalError = Issue.of(IssueCode.INTERNAL_ERROR, "Internal error during the run: " + failure.getMessage(),
                    "Report the error; reset the simulation (simControl reset) and run again.");
        }
        // Delivered on a task of its own: a cancel comes from inside a user action (an edit, a
        // tab close), which must not run the caller's callback code in its midst.
        final OperationResult r = safeResult();
        new Timer() {
            @Override
            public void run() {
                done.complete(r);
            }
        }.schedule(0);
    }

    private Reason reasonOf(SimulationRun.End end) {
        switch (end) {
            case SPAN_REACHED:
                return settleMode ? Reason.SETTLE_TIMEOUT : Reason.SPAN_REACHED;
            case CLIENT:
                return Reason.SETTLED;
            case STOP_TRIGGER:
                return Reason.STOP_TRIGGER;
            case BUDGET_EXHAUSTED:
                return Reason.BUDGET_EXHAUSTED;
            case CANCELLED:
                return Reason.CANCELLED;
            default:
                return Reason.SOLVER_STOP;
        }
    }

    /**
     * @return the run's result; when building it throws, {@code internal_error} (the exception
     *         is passed to the global handler, [SP_AGA_03_10])
     */
    private OperationResult safeResult() {
        try {
            return result();
        } catch (Throwable t) {
            GWT.reportUncaughtException(t);
            return internalFailure(t);
        }
    }

    private static OperationResult internalFailure(Throwable t) {
        return OperationResult.failure(Issue.of(IssueCode.INTERNAL_ERROR,
                "Internal error while completing the run: " + (t == null ? "unknown" : t.getMessage()),
                "Report the error; the run can be retried."));
    }

    private void collectEvents() {
        for (CircuitSimulator.SolverEvent e : doc.simulator.getSolverEvents()) {
            if (!events.contains(e)) {
                events.add(e);
            }
        }
    }

    private OperationResult result() {
        JSONObject data = new JSONObject();
        data.put("reason", new JSONString(reason.wire));
        double tNow = doc.simulator.t;
        data.put("tStart", new JSONNumber(run.hasStarted() ? run.getStartTime() : tNow));
        data.put("tEnd", new JSONNumber(tNow));
        data.put("steps", new JSONNumber(run.getSteps()));
        data.put("wallMs", new JSONNumber(Math.round(run.getWallMs())));
        if (cycles != null) {
            cycles.finish();
            data.put("cycles", cycles.toJson());
        }
        JSONArray probes = new JSONArray();
        for (ProbeRecorder r : recorders) {
            probes.set(probes.size(), summaryOnly ? r.toSummaryJson() : r.toJson());
        }
        data.put("probes", probes);
        if (sampleAt != null) {
            data.put("samples", samplesJson());
        }
        OperationResult result = OperationResult.success(data);
        Set<IssueCode> seen = new LinkedHashSet<>();
        if (reason == Reason.SOLVER_STOP) {
            Issue stop = SolverEvents.stopIssue(doc);
            if (stop != null && seen.add(stop.getCode())) {
                result.addIssue(stop);
            }
        }
        for (CircuitSimulator.SolverEvent e : events) {
            if (seen.add(SolverEvents.codeOf(e.key, e.stop))) {
                result.addIssue(SolverEvents.toIssue(e));
            }
        }
        if (internalError != null) {
            result.addIssue(internalError);
        }
        switch (reason) {
            case BUDGET_EXHAUSTED:
                result.addIssue(Issue.of(IssueCode.BUDGET_EXHAUSTED, "The run used its wall-clock budget of " + budgetMs
                        + " ms before its end.", "Raise budgetMs (at most " + MAX_BUDGET_MS + ") or shorten the span." + (settleMode ? DC_HINT : "")));
                break;
            case SETTLE_TIMEOUT:
                result.addIssue(Issue.of(IssueCode.SETTLE_TIMEOUT, "The circuit did not settle within maxSpan ("
                        + maxSpan + " s).", "Check for oscillation, or raise settle.tolerance or settle.maxSpan." + DC_HINT));
                break;
            case STOP_TRIGGER:
                String id = run.getStopTrigger().getElementId();
                result.addIssue(Issue.of(IssueCode.STOP_TRIGGER, "Stop trigger " + id + " stopped the simulation at t = "
                        + CircuitElm.getTimeText(tNow) + ".", "Change or remove the stop trigger to run past its condition; reset to run again from the start.")
                        .elements(id));
                break;
            case CANCELLED:
                result.addIssue(Issue.of(IssueCode.CANCELLED, "The run was cancelled by a user action on the document or its close.",
                        "Run again when the document is idle; the probe data covers the part before the cancel."));
                break;
            default:
                break;
        }
        if (run.getSteps() > 0) {
            addUndersampled(result);
        }
        if (cycles != null && cycles.problem() != null) {
            result.addIssue(cycles.problem());
        }
        for (ProbeRecorder r : recorders) {
            if (r.nonFiniteCount() > 0) {
                result.addIssue(Issue.of(IssueCode.SOLVER_WARNING, "Probe '" + EchoText.clip(r.target.name) + "' read " + r.nonFiniteCount()
                        + " non-finite values; they are left out of its stats and series.", "Check getDiagnostics for solver problems."));
            }
        }
        return result;
    }

    /** Fewer steps than these in a period do not draw a wave: the editor's limit for a frequency. */
    private static final int MIN_STEPS_PER_PERIOD = 8;

    /** [SP_AGA_02_10] {@code undersampled}: the sources whose period has too few time steps. */
    private void addUndersampled(OperationResult result) {
        double step = doc.simulator.maxTimeStep;
        double highest = 0;
        List<String> ids = new ArrayList<>();
        for (CircuitElm elm : doc.simulator.elmList) {
            double frequency = elm.getHighestFrequency();
            if (frequency * step * MIN_STEPS_PER_PERIOD > 1 + 1e-9) {
                ids.add(elm.getElementId());
                highest = Math.max(highest, frequency);
            }
        }
        if (ids.isEmpty()) {
            return;
        }
        int shown = Math.min(ids.size(), 6);
        result.addIssue(Issue.of(IssueCode.UNDERSAMPLED, "The time step of " + CircuitElm.getTimeText(step)
                + " is too long for the frequency of " + String.join(", ", ids.subList(0, shown)) + (shown < ids.size() ? ", ..." : "")
                + ": " + ProbeRecorder.round(1 / (highest * step), 2) + " steps in a period of "
                + CircuitElm.getTimeText(1 / highest) + ".",
                "Set maxTimeStep to " + ProbeRecorder.round(1 / (highest * 50), 1) + " s or less (simControl configure) and run again.")
                .elements(ids.toArray(new String[0])));
    }

    // ---------------------------------------------------------------- settle detection

    /**
     * [SP_AGA_02_10] {@code settled(window, tol)}: at least {@code window} seconds of simulated time
     * since the run started and, over the last {@code window} seconds, every net voltage's
     * {@code max − min < tol}. The window is tracked in chunks of {@code window / 8} holding each
     * net's min and max; the check runs when a chunk closes and covers the newest closed chunks
     * that span at least {@code window} (so up to one chunk more than the window: never looser).
     */
    static final class SettleDetector {
        private static final int CHUNKS = 8;
        private final int nets;
        private final double window;
        private final double tolerance;
        private final double chunkWidth;
        /** Closed chunks, oldest first: start, end, min[], max[]. */
        private final List<double[]> closedMin = new ArrayList<>();
        private final List<double[]> closedMax = new ArrayList<>();
        private final List<Double> closedLen = new ArrayList<>();
        private double[] curMin;
        private double[] curMax;
        private double curStart = Double.NaN;
        private boolean settledNow;

        SettleDetector(int nets, double window, double tolerance) {
            this.nets = nets;
            this.window = window;
            this.tolerance = tolerance;
            this.chunkWidth = window / CHUNKS;
        }

        /** Starts the sample at time {@code t}; closes the current chunk when it is full. */
        void begin(double t) {
            if (Double.isNaN(curStart)) {
                open(t);
                return;
            }
            if (t - curStart >= chunkWidth) {
                closedMin.add(curMin);
                closedMax.add(curMax);
                closedLen.add(t - curStart);
                open(t);
                settledNow = check();
            }
        }

        void add(int net, double v) {
            if (v < curMin[net]) {
                curMin[net] = v;
            }
            if (v > curMax[net]) {
                curMax[net] = v;
            }
        }

        boolean settled() {
            return settledNow;
        }

        private void open(double t) {
            curStart = t;
            curMin = new double[nets];
            curMax = new double[nets];
            for (int i = 0; i < nets; i++) {
                curMin[i] = Double.POSITIVE_INFINITY;
                curMax[i] = Double.NEGATIVE_INFINITY;
            }
        }

        private boolean check() {
            // the newest closed chunks covering the window; older ones are dropped
            double covered = 0;
            int first = closedLen.size();
            while (first > 0 && covered < window) {
                first--;
                covered += closedLen.get(first);
            }
            for (int i = 0; i < first; i++) {
                closedMin.remove(0);
                closedMax.remove(0);
                closedLen.remove(0);
            }
            if (covered < window) {
                return false;
            }
            for (int n = 0; n < nets; n++) {
                double mn = Double.POSITIVE_INFINITY;
                double mx = Double.NEGATIVE_INFINITY;
                for (int c = 0; c < closedMin.size(); c++) {
                    mn = Math.min(mn, closedMin.get(c)[n]);
                    mx = Math.max(mx, closedMax.get(c)[n]);
                }
                if (!(mx - mn < tolerance)) {
                    return false;
                }
            }
            return true;
        }
    }
}
