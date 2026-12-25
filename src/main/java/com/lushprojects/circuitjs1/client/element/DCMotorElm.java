package com.lushprojects.circuitjs1.client.element;

import com.lushprojects.circuitjs1.client.CircuitDocument;

import com.lushprojects.circuitjs1.client.CircuitSimulator;
import com.lushprojects.circuitjs1.client.Color;
import com.lushprojects.circuitjs1.client.Graphics;
import com.lushprojects.circuitjs1.client.Point;
import com.lushprojects.circuitjs1.client.StringTokenizer;
import com.lushprojects.circuitjs1.client.dialog.EditInfo;
import com.lushprojects.circuitjs1.client.util.Locale;

// based on https://ctms.engin.umich.edu/CTMS/index.php?example=MotorPosition&section=SystemModeling

public class DCMotorElm extends CircuitElm {

    Inductor ind, indInertia;
    // Electrical parameters
    double resistance, inductance;
    // Electro-mechanical parameters
    double K, Kb, J, b, gearRatio, tau; // tau reserved for static friction parameterization
    public double angle;
    public double speed;

    double coilCurrent;
    double inertiaCurrent;
    int[] voltSources = new int[2];

    public DCMotorElm(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy);
        ind = new Inductor(simulator());
        indInertia = new Inductor(simulator());
        inductance = .5;
        resistance = 1;
        angle = PI / 2;
        speed = 0;
        K = 0.15;
        b = 0.05;
        J = 0.02;
        Kb = 0.15;
        gearRatio = 1;
        tau = 0;
        ind.setup(inductance, 0, Inductor.FLAG_BACK_EULER);
        indInertia.setup(J, 0, Inductor.FLAG_BACK_EULER);

    }

    public DCMotorElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f,
            StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f);
        angle = PI / 2;
        speed = 0;
        // read:
        // inductance; resistance, K, Kb, J, b, gearRatio, tau
        inductance = parseDouble(st.nextToken());
        resistance = parseDouble(st.nextToken());
        K = parseDouble(st.nextToken());
        Kb = parseDouble(st.nextToken());
        J = parseDouble(st.nextToken());
        b = parseDouble(st.nextToken());
        gearRatio = parseDouble(st.nextToken());
        tau = parseDouble(st.nextToken());

        ind = new Inductor(simulator());
        indInertia = new Inductor(simulator());
        ind.setup(inductance, 0, Inductor.FLAG_BACK_EULER);
        indInertia.setup(J, 0, Inductor.FLAG_BACK_EULER);
        double[] saved = readSavedState(st, 3);
        if (saved != null) {
            angle = saved[0];
            setCurrents(saved[1], saved[2]);
        }
    }

    /** The speed is the current of the inductor that stands for the inertia. */
    private void setCurrents(double coil, double inertia) {
        coilCurrent = coil;
        speed = inertiaCurrent = inertia;
        ind.resetTo(coil);
        indInertia.resetTo(inertia);
    }

    int getDumpType() {
        return 415;
    }

    public String dump() {
        // dump: inductance; resistance, K, Kb, J, b, gearRatio, tau
        String line = dumpValues(super.dump(), inductance, resistance, K, Kb, J, b, gearRatio, tau);
        boolean started = angle != PI / 2 || coilCurrent != 0 || inertiaCurrent != 0;
        return started ? dumpValues(line, angle, coilCurrent, inertiaCurrent) : line;
    }

    public double getAngle() {
        return (angle);
    }

    Point motorCenter;

    public void setPoints() {
        super.setPoints();
        calcLeads(36);
        if (motorCenter == null)
            motorCenter = new Point();
        interpPoint(geom().getPoint1(), geom().getPoint2(), motorCenter, .5);
        allocNodes();
    }

    public int getPostCount() {
        return 2;
    }

    public int getInternalNodeCount() {
        return 4;
    }

    public int getVoltageSourceCount() {
        return 2;
    }

    public void setVoltageSource(int n, int v) {
        voltSources[n] = v;
    }

    public void reset() {
        super.reset();
        setCurrents(0, 0);
    }

    public void stamp() {
        // stamp a bunch of internal parts to help us simulate the motor. It would be
        // better to simulate this mini-circuit in code to reduce
        // the size of the matrix.

        if (isDcAnalysis()) {
            stampAtRest();
            return;
        }

        // getNode(0), getNode(1) are the external nodes
        // Electrical part:
        // inductor from motor getNode(0) to internal node 2
        ind.stamp(getNode(0), getNode(2));
        CircuitSimulator simulator = simulator();
        // resistor from internal node 2 to internal node 3 // motor post 2
        simulator.stampResistor(getNode(2), getNode(3), resistance);
        // Back emf voltage source from internal node 3 to external node 1
        simulator.stampVoltageSource(getNode(3), getNode(1), voltSources[0]); //

        // Mechanical part:
        // inertia inductor from internal node 4 to internal node 5
        indInertia.stamp(getNode(4), getNode(5));
        // resistor from internal node 5 to ground
        simulator().stampResistor(getNode(5), 0, b);
        // Voltage Source from internal node 4 to ground
        // System.out.println("doing stamp voltage");
        simulator().stampVoltageSource(getNode(4), 0, voltSources[1]);
        // System.out.println("doing stamp voltage "+voltSource);
    }

    /**
     * [SP_SIM_02_07] The speed at rest is proportional to the current, so the back emf is that of a resistor. Fed back
     * from step to step, as while time passes, the two do not settle without the inertia.
     */
    private void stampAtRest() {
        CircuitSimulator simulator = simulator();
        ind.stamp(getNode(0), getNode(2));
        simulator.stampResistor(getNode(2), getNode(3), resistance + K * Kb / getFriction());
        simulator.stampVoltageSource(getNode(3), getNode(1), voltSources[0], 0);
        simulator.stampVoltageSource(getNode(4), 0, voltSources[1], 0);
        simulator.stampResistor(getNode(4), getNode(5), 1);
        simulator.stampResistor(getNode(5), 0, 1);
    }

    /** The friction the speed at rest is found with: without any it is the one without a current, if there is a back emf. */
    private double getFriction() {
        return Math.max(b, 1e-9);
    }

    private double startAngle;

    @Override
    public void stepFailed() {
        coilCurrent = ind.stepFailed();
        speed = inertiaCurrent = indInertia.stepFailed();
        angle = startAngle;
    }

    public void startIteration() {
        startAngle = angle;
        ind.startIteration(getNodeVoltage(0) - getNodeVoltage(2));
        if (isDcAnalysis())
            return;
        indInertia.startIteration(getNodeVoltage(4) - getNodeVoltage(5));
        // update angle:
        angle = angle + speed * simulator().timeStep;
    }

    /*
     * boolean hasGroundConnection(int n1) {
     * if (n1==4|n1==5) return true;
     * else return false;
     * }
     * boolean getConnection(int n1, int n2) {
     * if((n1==0&n2==2)|(n1==2&n2==3)|(n1==1&n2==3)|(n1==4&n2==5))
     * return true;
     * else
     * return false;
     * }
     */

    public void doStep() {
        ind.doStep(getNodeVoltage(0) - getNodeVoltage(2));
        if (isDcAnalysis())
            return;
        CircuitSimulator simulator = simulator();
        simulator.updateVoltageSource(getNode(4), 0, voltSources[1],
                coilCurrent * K);
        simulator.updateVoltageSource(getNode(3), getNode(1), voltSources[0],
                inertiaCurrent * Kb);
        indInertia.doStep(getNodeVoltage(4) - getNodeVoltage(5));
    }

    void calculateCurrent() {
        coilCurrent = ind.calculateCurrent(getNodeVoltage(0) - getNodeVoltage(2));
        if (isDcAnalysis())
            indInertia.resetTo(b > 0 || K * Kb > 0 ? -coilCurrent * K / getFriction() : 0); // against the torque, as in doStep()
        inertiaCurrent = indInertia.calculateCurrent(getNodeVoltage(4) - getNodeVoltage(5));
        // current = (getNodeVoltage(2)-getNodeVoltage(3))/resistance;
        speed = inertiaCurrent;
    }
    // public double getCurrent() { current =
    // (getNodeVoltage(2)-getNodeVoltage(3))/resistance; return current; }

    public void setCurrent(int vn, double c) {
        if (vn == voltSources[0])
            current = c;
    }

    public void draw(Graphics g) {

        int cr = 18;
        setBbox(geom().getPoint1(), geom().getPoint2(), cr);
        draw2Leads(g);
        // getCurrent();
        doDots(g);
        setPowerColor(g, true);
        Color cc = new Color((int) (165), (int) (165), (int) (165));
        g.setColor(cc);
        g.fillOval(motorCenter.x - (cr), motorCenter.y - (cr), (cr) * 2, (cr) * 2);
        cc = new Color((int) (10), (int) (10), (int) (10));

        g.setColor(cc);
        double angleAux = Math.round(angle * 300.0) / 300.0;
        g.fillOval(motorCenter.x - (int) (cr / 2.2), motorCenter.y - (int) (cr / 2.2), (int) (2 * cr / 2.2),
                (int) (2 * cr / 2.2));

        g.setColor(cc);
        Point l1 = geom().getLead1();
        Point l2 = geom().getLead2();
        interpPointFix(l1, l2, ps1, 0.5 + .28 * Math.cos(angleAux * gearRatio), .28 * Math.sin(angleAux * gearRatio));
        interpPointFix(l1, l2, ps2, 0.5 - .28 * Math.cos(angleAux * gearRatio), -.28 * Math.sin(angleAux * gearRatio));

        drawThickerLine(g, ps1, ps2);
        interpPointFix(l1, l2, ps1, 0.5 + .28 * Math.cos(angleAux * gearRatio + PI / 3),
                .28 * Math.sin(angleAux * gearRatio + PI / 3));
        interpPointFix(l1, l2, ps2, 0.5 - .28 * Math.cos(angleAux * gearRatio + PI / 3),
                -.28 * Math.sin(angleAux * gearRatio + PI / 3));

        drawThickerLine(g, ps1, ps2);

        interpPointFix(l1, l2, ps1, 0.5 + .28 * Math.cos(angleAux * gearRatio + 2 * PI / 3),
                .28 * Math.sin(angleAux * gearRatio + 2 * PI / 3));
        interpPointFix(l1, l2, ps2, 0.5 - .28 * Math.cos(angleAux * gearRatio + 2 * PI / 3),
                -.28 * Math.sin(angleAux * gearRatio + 2 * PI / 3));

        drawThickerLine(g, ps1, ps2);

        drawPosts(g);
    }

    static void drawThickerLine(Graphics g, Point pa, Point pb) {
        g.setLineWidth(6.0);
        g.drawLine(pa.x, pa.y, pb.x, pb.y);
        g.setLineWidth(1.0);
    }

    void interpPointFix(Point a, Point b, Point c, double f, double g) {
        int gx = b.y - a.y;
        int gy = a.x - b.x;
        c.x = (int) Math.round(a.x * (1 - f) + b.x * f + g * gx);
        c.y = (int) Math.round(a.y * (1 - f) + b.y * f + g * gy);
    }

    public void getInfo(String arr[]) {
        arr[0] = "DC Motor";
        getBasicInfo(arr);
        arr[3] = Locale.LS("speed") + " = " + getUnitText(60 * Math.abs(speed) / (2 * Math.PI), Locale.LS("RPM"));
        arr[4] = "L = " + getUnitText(inductance, "H");
        arr[5] = "R = " + getUnitText(resistance, Locale.ohmString);
        arr[6] = "P = " + getUnitText(getPower(), "W");
    }

    public EditInfo getEditInfo(int n) {

        if (n == 0)
            return new EditInfo("Armature inductance (H)", inductance, 0, 0);
        if (n == 1)
            return new EditInfo("Armature Resistance (ohms)", resistance, 0, 0);
        if (n == 2)
            return new EditInfo("Torque constant (Nm/A)", K, 0, 0);
        if (n == 3)
            return new EditInfo("Back emf constant (Vs/rad)", Kb, 0, 0);
        if (n == 4)
            return new EditInfo("Moment of inertia (Kg.m^2)", J, 0, 0);
        if (n == 5)
            return new EditInfo("Friction coefficient (Nms/rad)", b, 0, 0);
        if (n == 6)
            return new EditInfo("Gear Ratio", gearRatio, 0, 0);
        return null;
    }

    public void setEditValue(int n, EditInfo ei) {

        if (ei.value > 0 & n == 0) {
            inductance = ei.value;
            ind.setup(inductance, coilCurrent, Inductor.FLAG_BACK_EULER);
        }
        if (ei.value > 0 & n == 1)
            resistance = ei.value;
        if (ei.value > 0 & n == 2)
            K = ei.value;
        if (ei.value > 0 & n == 3)
            Kb = ei.value;
        if (ei.value > 0 & n == 4) {
            J = ei.value;
            indInertia.setup(J, inertiaCurrent, Inductor.FLAG_BACK_EULER);
        }
        if (ei.value > 0 & n == 5)
            b = ei.value;
        if (ei.value > 0 & n == 6)
            gearRatio = ei.value;
    }

    @Override
    public void setCircuitDocument(com.lushprojects.circuitjs1.client.CircuitDocument circuitDocument) {
        super.setCircuitDocument(circuitDocument);
        ind.setSimulator(circuitDocument.simulator);
        indInertia.setSimulator(circuitDocument.simulator);
    }

    @Override
    public String getJsonTypeName() {
        return "DCMotor";
    }

    @Override
    public java.util.Map<String, Object> getJsonProperties() {
        java.util.Map<String, Object> props = super.getJsonProperties();
        props.put("inductance", getJsonUnitText(inductance, "H"));
        props.put("resistance", getJsonUnitText(resistance, "Ohm"));
        props.put("torque_constant", K);
        props.put("back_emf_constant", Kb);
        props.put("moment_of_inertia", J);
        props.put("friction_coefficient", b);
        props.put("gear_ratio", gearRatio);
        return props;
    }

    @Override
    public void applyJsonProperties(java.util.Map<String, Object> properties) {
        super.applyJsonProperties(properties);
        // Same validation as setEditValue: only positive values are accepted.
        double v = getJsonDouble(properties, "inductance", inductance);
        if (v > 0)
            inductance = v;
        v = getJsonDouble(properties, "resistance", resistance);
        if (v > 0)
            resistance = v;
        v = getJsonDouble(properties, "torque_constant", K);
        if (v > 0)
            K = v;
        v = getJsonDouble(properties, "back_emf_constant", Kb);
        if (v > 0)
            Kb = v;
        v = getJsonDouble(properties, "moment_of_inertia", J);
        if (v > 0)
            J = v;
        v = getJsonDouble(properties, "friction_coefficient", b);
        if (v >= 0) // the text format accepts a frictionless motor (b = 0)
            b = v;
        v = getJsonDouble(properties, "gear_ratio", gearRatio);
        if (v > 0)
            gearRatio = v;
        // an edit of a property keeps the currents
        ind.setup(inductance, coilCurrent, Inductor.FLAG_BACK_EULER);
        indInertia.setup(J, inertiaCurrent, Inductor.FLAG_BACK_EULER);
    }

    @Override
    public String[] getJsonPinNames() {
        return new String[] { "a", "b" };
    }

    @Override
    public java.util.Map<String, Object> getJsonState() {
        java.util.Map<String, Object> state = super.getJsonState();
        state.put("angle", angle);
        state.put("speed", speed);
        state.put("coilCurrent", coilCurrent);
        state.put("inertiaCurrent", inertiaCurrent);
        return state;
    }

    @Override
    public void applyJsonState(java.util.Map<String, Object> state) {
        super.applyJsonState(state);
        if (state.containsKey("angle"))
            angle = ((Number) state.get("angle")).doubleValue();
        setCurrents(getJsonDouble(state, "coilCurrent", coilCurrent),
                getJsonDouble(state, "inertiaCurrent", getJsonDouble(state, "speed", inertiaCurrent)));
    }
}
