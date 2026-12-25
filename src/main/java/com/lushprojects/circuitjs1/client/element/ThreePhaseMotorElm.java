package com.lushprojects.circuitjs1.client.element;

import com.lushprojects.circuitjs1.client.CircuitDocument;

import com.google.gwt.canvas.dom.client.Context2d;
import com.google.gwt.i18n.client.NumberFormat;
import com.lushprojects.circuitjs1.client.CircuitMath;
import com.lushprojects.circuitjs1.client.Color;
import com.lushprojects.circuitjs1.client.Graphics;
import com.lushprojects.circuitjs1.client.Point;
import com.lushprojects.circuitjs1.client.StringTokenizer;
import com.lushprojects.circuitjs1.client.dialog.EditInfo;
import com.lushprojects.circuitjs1.client.util.Locale;

// based on https://ctms.engin.umich.edu/CTMS/index.php?example=MotorPosition&section=SystemModeling

public class ThreePhaseMotorElm extends CircuitElm {

    double Rs, Rr, Ls, Lr, Lm;
    double b;
    public double angle;
    public double speed;

    double coilCurrent;
    double inertiaCurrent;
    double curcounts[];
    double J;
    Point posts[], leads[];

    public ThreePhaseMotorElm(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy);
        Rs = .435;
        Rr = .816;
        Ls = .0294;
        Lr = .0297;
        Lm = .0287;
        J = 1;
        angle = PI / 2;
        speed = filteredSpeed = 0;
        b = 0.05;
        voltSources = new int[2];
        curcounts = new double[3];
        coilCurrents = new double[coilCount];
    }

    public ThreePhaseMotorElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f,
            StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f);
        angle = PI / 2;
        filteredSpeed = speed = 0;
        Rs = parseDouble(st.nextToken());
        Rr = parseDouble(st.nextToken());
        Ls = parseDouble(st.nextToken());
        Lr = parseDouble(st.nextToken());
        Lm = parseDouble(st.nextToken());
        b = parseDouble(st.nextToken());
        try {
            J = parseDouble(st.nextToken());
        } catch (Exception e) {
            J = 1;
        }
        voltSources = new int[2];
        curcounts = new double[3];
        coilCurrents = new double[coilCount];
        double[] saved = readSavedState(st, 2 + coilCount);
        if (saved != null) {
            angle = saved[0];
            filteredSpeed = speed = saved[1];
            for (int i = 0; i != coilCount; i++)
                coilCurrents[i] = saved[2 + i];
        }
    }

    int getDumpType() {
        return 427;
    }

    public String dump() {
        // dump: inductance; resistance, K, Kb, J, b, gearRatio, tau
        String line = dumpValues(super.dump(), Rs, Rr, Ls, Lr, Lm, b, J);
        boolean started = angle != PI / 2 || speed != 0;
        for (double c : coilCurrents)
            started |= c != 0;
        if (!started)
            return line;
        line = dumpValues(line, angle, speed);
        for (double c : coilCurrents)
            line = dumpValues(line, c);
        return line;
    }

    public double getAngle() {
        return (angle);
    }

    Point motorCenter;

    public void setPoints() {
        super.setPoints();
        if (posts == null)
            posts = newPointArray(6);
        if (leads == null)
            leads = newPointArray(6);
        int i;
        int dx0 = getDx();
        int dy0 = getDy();
        int q = (Math.abs(dy0) > Math.abs(dx0)) ? -1 : 1;
        for (i = 0; i != 3; i++) {
            interpPoint(geom().getPoint1(), geom().getPoint2(), posts[i * 2], 0, -q * 32 * (i - 1));
            interpPoint(geom().getPoint1(), geom().getPoint2(), leads[i * 2], .45, -q * 32 * (i - 1));
            interpPoint(geom().getPoint1(), geom().getPoint2(), posts[i * 2 + 1], 1, q * 32 * (i - 1));
            interpPoint(geom().getPoint1(), geom().getPoint2(), leads[i * 2 + 1], .55, q * 32 * (i - 1));
        }
        if (motorCenter == null)
            motorCenter = new Point();
        interpPoint(geom().getPoint1(), geom().getPoint2(), motorCenter, .5);
        allocNodes();
    }

    public int getPostCount() {
        return 6;
    }

    public Point getPost(int n) {
        return posts[n];
    }

    public int getInternalNodeCount() {
        return 7;
    }

    public int getVoltageSourceCount() {
        return 2;
    }

    public void reset() {
        super.reset();
        filteredSpeed = speed = 0;
        coilCurSourceValues = new double[coilCount];
        coilCurrents = new double[coilCount];
        coilMemory.restart();
    }

    final int n001_ind = 6;
    final int n002_ind = 7;
    final int n003_ind = 8;
    final int n004_ind = 9;
    final int n005_ind = 10;
    final int n006_ind = 11;
    final int n007_ind = 12;

    final double Zp = 2;

    final int coilCount = 5;

    // based on
    // https://forum.kicad.info/t/ac-motors-simulation-1-phase-3-phase/14188/3

    public void stamp() {
        int i;

        int n001 = getNode(n001_ind);
        int n002 = getNode(n002_ind);
        int n003 = getNode(n003_ind);
        int n004 = getNode(n004_ind);
        int n005 = getNode(n005_ind);
        int n006 = getNode(n006_ind);
        int n007 = getNode(n007_ind);

        simulator().stampResistor(getNode(0), n001, Rs);
        simulator().stampResistor(getNode(2), n003, Rs);
        simulator().stampResistor(getNode(4), n005, Rs);
        simulator().stampResistor(n004, 0, 1.5 * Rr);
        simulator().stampResistor(n007, 0, 1.5 * Rr);

        double Lr2 = Lr * 1.5;
        double coilInductances[] = { Ls, Ls, Ls, Lr2, Lr2 };
        double couplingCoefs[][] = new double[coilCount][coilCount];
        xformMatrix = new double[coilCount][coilCount];

        // see CustomTransformerElm.java

        // fill diagonal
        for (i = 0; i != coilCount; i++)
            xformMatrix[i][i] = coilInductances[i];

        double k0 = Lm / Math.sqrt(Ls * Lr2);
        couplingCoefs[0][3] = couplingCoefs[3][0] = k0;
        couplingCoefs[1][3] = couplingCoefs[3][1] = -k0 / 2;
        couplingCoefs[1][4] = couplingCoefs[4][1] = k0 * Math.sqrt(3) / 2;
        couplingCoefs[2][3] = couplingCoefs[3][2] = -k0 / 2;
        couplingCoefs[2][4] = couplingCoefs[4][2] = -k0 * Math.sqrt(3) / 2;

        int j;
        // fill off-diagonal
        for (i = 0; i != coilCount; i++)
            for (j = 0; j != i; j++)
                xformMatrix[i][j] = xformMatrix[j][i] = couplingCoefs[i][j]
                        * Math.sqrt(coilInductances[i] * coilInductances[j]);

        CircuitMath.invertMatrix(xformMatrix, coilCount);

        double ts = simulator().timeStep;
        if (isDcAnalysis()) {
            // [SP_SIM_02_07] at rest the coils are short circuits without coupling
            for (i = 0; i != coilCount; i++)
                for (j = 0; j != coilCount; j++)
                    xformMatrix[i][j] = i == j ? 1 / Inductor.DC_RESISTANCE : 0;
            ts = 1;
        }
        for (i = 0; i != coilCount; i++)
            for (j = 0; j != coilCount; j++) {
                // multiply in dt/2 (or dt for backward euler)
                xformMatrix[i][j] *= ts;
                int ni1 = coilNodes[i * 2];
                int nj1 = coilNodes[j * 2];
                int ni2 = coilNodes[i * 2 + 1];
                int nj2 = coilNodes[j * 2 + 1];
                if (i == j)
                    simulator().stampConductance(getNode(ni1), getNode(ni2), xformMatrix[i][i]);
                else
                    simulator().stampVCCurrentSource(getNode(ni1), getNode(ni2), getNode(nj1), getNode(nj2),
                            xformMatrix[i][j]);
            }
        for (i = 0; i != 10; i++)
            simulator().stampRightSide(getNode(coilNodes[i]));

        simulator().stampVoltageSource(n002, 0, voltSources[0]);
        simulator().stampVoltageSource(n006, 0, voltSources[1]);

        // the coil currents stay: the matrix is stamped again when the circuit or the time step changes
        if (coilCurSourceValues == null)
            coilCurSourceValues = new double[coilCount];

        int nodeCount = getPostCount() + getInternalNodeCount();
        nodeCurrents = new double[nodeCount];
    }

    int coilNodes[] = { n001_ind, 1, n003_ind, 3, n005_ind, 5, n002_ind, n004_ind, n006_ind, n007_ind };
    double coilCurrents[];
    double coilCurSourceValues[];
    double xformMatrix[][];
    double nodeCurrents[];
    int voltSources[];

    public void setVoltageSource(int n, int v) {
        voltSources[n] = v;
    }

    double vs1value, vs2value;

    private final CoilMemory coilMemory = new CoilMemory();
    private double startSpeed, startAngle;

    @Override
    public void stepFailed() {
        coilMemory.stepFailed(coilCurrents);
        speed = startSpeed;
        angle = startAngle;
    }

    public void startIteration() {
        coilMemory.startStep(coilCurrents);
        startSpeed = speed;
        startAngle = angle;
        int i;
        for (i = 0; i != coilCount; i++) {
            double val = isDcAnalysis() ? 0 : coilCurrents[i];
            coilCurSourceValues[i] = val;
        }
        if (isDcAnalysis()) {
            vs1value = vs2value = 0;
            return;
        }

        double torque = Zp * Math.sqrt(3) / 2 * Lm * ((coilCurrents[1] - coilCurrents[2]) * coilCurrents[3]
                - Math.sqrt(3) * coilCurrents[0] * coilCurrents[4]);
        speed += simulator().timeStep * (torque - b * speed) / J;
        angle = angle + speed * simulator().timeStep;

        vs1value = -Zp * speed
                * (Lm * Math.sqrt(3) / 2 * (coilCurrents[1] - coilCurrents[2]) + 1.5 * Lr * coilCurrents[4]);
        vs2value = Zp * speed * (3 / 2. * Lm * coilCurrents[0] + 1.5 * Lr * coilCurrents[3]);
    }

    public void doStep() {
        int i;
        for (i = 0; i != coilCount; i++) {
            int n1 = coilNodes[i * 2];
            int n2 = coilNodes[i * 2 + 1];
            simulator().stampCurrentSource(getNode(n1), getNode(n2), coilCurSourceValues[i]);
        }
        int n002 = getNode(n002_ind);
        int n006 = getNode(n006_ind);
        simulator().updateVoltageSource(n002, 0, voltSources[0], -vs1value);
        simulator().updateVoltageSource(n006, 0, voltSources[1], -vs2value);
    }

    void calculateCurrent() {
        int i;
        // int nodeCount = getPostCount() + getInternalNodeCount();
        if (nodeCurrents == null || !coilMemory.hasStepped())
            return;
        for (i = 0; i != nodeCurrents.length; i++)
            nodeCurrents[i] = 0;
        for (i = 0; i != coilCount; i++) {
            double val = coilCurSourceValues[i];
            if (xformMatrix != null) {
                int j;
                for (j = 0; j != coilCount; j++) {
                    int n1 = coilNodes[j * 2];
                    int n2 = coilNodes[j * 2 + 1];
                    double voltdiff = getNodeVoltage(n1) - getNodeVoltage(n2);
                    val += voltdiff * xformMatrix[i][j];
                }
            }
            coilCurrents[i] = val;
            int ni = coilNodes[i];
            nodeCurrents[ni] += val;
            nodeCurrents[ni + 1] -= val;
        }
    }

    public boolean hasGroundConnection(int n1) {
        return false;
    }

    public boolean getConnection(int n1, int n2) {
        return true;
    }

    int cr = 37;
    double filteredSpeed;

    /** [SP_AGA_03_13] Not covered yet (PL_AGA Phase 16b): this class still draws text outside layoutTexts. */
    @Override
    public boolean textLayoutCovered() {
        return false;
    }

    public void draw(Graphics g) {

        setBbox(geom().getPoint1(), geom().getPoint2(), cr);

        int i;
        for (i = 0; i != 6; i++) {
            setVoltageColor(g, getNodeVoltage(i));
            drawThickLine(g, posts[i], leads[i]);
        }
        for (i = 0; i != 3; i++) {
            curcounts[i] = updateDotCount(coilCurrents[i], curcounts[i]);
            drawDots(g, posts[i * 2], leads[i * 2], curcounts[i]);
            drawDots(g, leads[i * 2 + 1], posts[i * 2 + 1], curcounts[i]);
        }

        // getCurrent();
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
        double dn = getDn();
        double q = .28 * 1.7 * 36 / dn * 37 / 27;
        final int gearRatio = 1;
        interpPointFix(geom().getPoint1(), geom().getPoint2(), ps1, .5 + q * Math.cos(angleAux * gearRatio),
                q * Math.sin(angleAux * gearRatio));
        interpPointFix(geom().getPoint1(), geom().getPoint2(), ps2, .5 - q * Math.cos(angleAux * gearRatio),
                -q * Math.sin(angleAux * gearRatio));

        drawThickerLine(g, ps1, ps2);
        interpPointFix(geom().getPoint1(), geom().getPoint2(), ps1, .5 + q * Math.cos(angleAux * gearRatio + PI / 3),
                q * Math.sin(angleAux * gearRatio + PI / 3));
        interpPointFix(geom().getPoint1(), geom().getPoint2(), ps2, .5 - q * Math.cos(angleAux * gearRatio + PI / 3),
                -q * Math.sin(angleAux * gearRatio + PI / 3));

        drawThickerLine(g, ps1, ps2);

        interpPointFix(geom().getPoint1(), geom().getPoint2(), ps1,
                .5 + q * Math.cos(angleAux * gearRatio + 2 * PI / 3), q * Math.sin(angleAux * gearRatio + 2 * PI / 3));
        interpPointFix(geom().getPoint1(), geom().getPoint2(), ps2,
                .5 - q * Math.cos(angleAux * gearRatio + 2 * PI / 3), -q * Math.sin(angleAux * gearRatio + 2 * PI / 3));

        drawThickerLine(g, ps1, ps2);

        drawPosts(g);

        g.setColor(needsHighlight() ? selectColor() : foregroundColor());
        g.save();
        g.setFont(unitsFont()); // [SP_AGA_03_13] explicit font
        int dx0 = getDx();
        int dy0 = getDy();
        if (Math.abs(dy0) > Math.abs(dx0)) {
            for (i = 0; i != 3; i++) {
                int d1 = 5;
                g.drawString("UVW".substring(i, i + 1) + "1", posts[i * 2].x + d1, posts[i * 2].y + 8);
                g.drawString("UVW".substring(i, i + 1) + "2", posts[i * 2 + 1].x + d1, posts[i * 2 + 1].y - 2);
            }
        } else {
            g.setTextAlign(Context2d.TextAlign.CENTER);
            for (i = 0; i != 3; i++) {
                int d1 = 11;
                int d2 = 7;
                g.drawString("UVW".substring(i, i + 1) + "1", posts[i * 2].x + d1, posts[i * 2].y - d2);
                g.drawString("UVW".substring(i, i + 1) + "2", posts[i * 2 + 1].x - d1, posts[i * 2 + 1].y - d2);
            }
        }
        g.restore();
        filteredSpeed = filteredSpeed * .98 + speed * .02;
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
        arr[0] = "3-Phase Motor";
        getBasicInfo(arr);
        arr[3] = Locale.LS("speed") + " = "
                + getUnitTextRPM(60 * Math.abs(filteredSpeed) / (2 * Math.PI), Locale.LS("RPM"));
    }

    private static String getUnitTextRPM(double v, String u) {
        String sp = " ";
        NumberFormat nf = NumberFormat.getFormat("####.##");
        double va = Math.abs(v);
        if (va < 1e-14)
            // this used to return null, but then wires would display "null" with 0V
            return "0" + sp + u;
        if (va < 1e-9)
            return nf.format(v * 1e12) + sp + "p" + u;
        if (va < 1e-6)
            return nf.format(v * 1e9) + sp + "n" + u;
        if (va < 1e-3)
            return nf.format(v * 1e6) + sp + Locale.muString + u;
        if (va < 1)
            return nf.format(v * 1e3) + sp + "m" + u;
        if (va < 1e3)
            return nf.format(v) + sp + u;
        if (va < 1e6)
            return nf.format(v * 1e-3) + sp + "k" + u;
        if (va < 1e9)
            return nf.format(v * 1e-6) + sp + "M" + u;
        if (va < 1e12)
            return nf.format(v * 1e-9) + sp + "G" + u;
        return NumberFormat.getFormat("#.##E000").format(v) + sp + u;
    }

    public double getCurrentIntoNode(int n) {
        if (n % 2 == 1)
            return coilCurrents[n / 2];
        return -coilCurrents[n / 2];
    }

    public EditInfo getEditInfo(int n) {

        if (n == 0)
            return new EditInfo("Stator Inductance (H)", Ls, 0, 0);
        if (n == 1)
            return new EditInfo("Rotor Inductance (H)", Lr, 0, 0);
        if (n == 2)
            return new EditInfo("Coupling Coefficient", Lm / Math.sqrt(Ls * Lr), 0, 0).setDimensionless();
        if (n == 3)
            return new EditInfo("Stator Resistance (ohms)", Rs, 0, 0);
        if (n == 4)
            return new EditInfo("Rotor Resistance (ohms)", Rr, 0, 0);
        if (n == 5)
            return new EditInfo("Friction coefficient (Nms/rad)", b, 0, 0);
        if (n == 6)
            return new EditInfo("Moment of inertia (Kg.m^2)", J, 0, 0);
        return null;
    }

    public void setEditValue(int n, EditInfo ei) {

        if (ei.value > 0 && n == 0)
            Ls = ei.value;
        if (ei.value > 0 && n == 1)
            Lr = ei.value;
        if (ei.value > 0 && ei.value < 1 && n == 2)
            Lm = ei.value * Math.sqrt(Ls * Lr);
        if (ei.value > 0 && n == 3)
            Rs = ei.value;
        if (ei.value > 0 && n == 4)
            Rr = ei.value;
        if (n == 5)
            b = ei.value;
        if (ei.value > 0 && n == 6)
            J = ei.value;
    }

    public boolean canFlipX() {
        return false;
    }

    public boolean canFlipY() {
        return false;
    }

    @Override
    public String getJsonTypeName() {
        return "ThreePhaseMotor";
    }

    @Override
    public java.util.Map<String, Object> getJsonProperties() {
        java.util.Map<String, Object> props = super.getJsonProperties();
        props.put("stator_inductance", getJsonUnitText(Ls, "H"));
        props.put("rotor_inductance", getJsonUnitText(Lr, "H"));
        props.put("stator_resistance", getJsonUnitText(Rs, "Ohm"));
        props.put("rotor_resistance", getJsonUnitText(Rr, "Ohm"));
        props.put("coupling_inductance", getJsonUnitText(Lm, "H"));
        props.put("friction_coefficient", b);
        props.put("moment_of_inertia", J);
        return props;
    }

    @Override
    public void applyJsonProperties(java.util.Map<String, Object> properties) {
        super.applyJsonProperties(properties);
        // Same validation as setEditValue: only positive values are accepted.
        double v = getJsonDouble(properties, "stator_inductance", Ls);
        if (v > 0)
            Ls = v;
        v = getJsonDouble(properties, "rotor_inductance", Lr);
        if (v > 0)
            Lr = v;
        v = getJsonDouble(properties, "stator_resistance", Rs);
        if (v > 0)
            Rs = v;
        v = getJsonDouble(properties, "rotor_resistance", Rr);
        if (v > 0)
            Rr = v;
        // Exported as absolute Lm; setEditValue requires coupling k = Lm/sqrt(Ls*Lr) in (0, 1).
        v = getJsonDouble(properties, "coupling_inductance", Lm);
        if (v > 0 && v < Math.sqrt(Ls * Lr))
            Lm = v;
        b = getJsonDouble(properties, "friction_coefficient", b);
        v = getJsonDouble(properties, "moment_of_inertia", J);
        if (v > 0)
            J = v;
    }

    @Override
    public String[] getJsonPinNames() {
        return new String[] { "U1", "U2", "V1", "V2", "W1", "W2" };
    }

    @Override
    public java.util.Map<String, Object> getJsonState() {
        java.util.Map<String, Object> state = super.getJsonState();
        state.put("angle", angle);
        state.put("speed", speed);
        state.put("filteredSpeed", filteredSpeed);
        // Save coil currents
        for (int i = 0; i < coilCount; i++)
            state.put("coilCurrent" + i, coilCurrents[i]);
        return state;
    }

    @Override
    public void applyJsonState(java.util.Map<String, Object> state) {
        super.applyJsonState(state);
        if (state.containsKey("angle"))
            angle = ((Number) state.get("angle")).doubleValue();
        if (state.containsKey("speed"))
            speed = ((Number) state.get("speed")).doubleValue();
        if (state.containsKey("filteredSpeed"))
            filteredSpeed = ((Number) state.get("filteredSpeed")).doubleValue();
        // Restore coil currents
        for (int i = 0; i < coilCount; i++) {
            if (state.containsKey("coilCurrent" + i))
                coilCurrents[i] = ((Number) state.get("coilCurrent" + i)).doubleValue();
        }
    }
}
