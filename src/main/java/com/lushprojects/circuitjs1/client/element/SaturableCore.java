package com.lushprojects.circuitjs1.client.element;

/**
 * [SP_EMG_02_05] A core whose inductance falls with its current: L(i) = air + (L - air) / (1 + (i / isat)^2), half
 * of L at the saturation current. The state of a coil is the flux of this curve,
 * F(i) = air * i + (L - air) * isat * atan(i / isat), so a step of any length changes the flux by exactly
 * the volt-seconds it had, and no run gains energy from the core. What is left without the core (air) keeps
 * the flux growing with the current, so there is one current for each flux; in a transformer the leakage
 * inductance does this.
 */
final class SaturableCore {
    /** The part of its inductance that a coil keeps when its core is full. */
    static final double AIR_PART = 1e-3;
    /** How far a current may be from its line through the last iteration, as a part of the current. */
    static final double TOLERANCE = 1e-6;
    private static final int MAX_STEPS = 60;

    private final double coreInductance, airInductance, saturationCurrent;

    SaturableCore(double inductance, double saturationCurrent, double airPart) {
        airInductance = inductance * airPart;
        coreInductance = inductance - airInductance;
        this.saturationCurrent = saturationCurrent;
    }

    /** @return the saturation current of a file: 0 stands for none, and so does a value no core can have */
    static double readLimit(double value) {
        return value > 0 && value <= Double.MAX_VALUE ? value : 0;
    }

    /** @return the flux linked with a coil that carries the current */
    double flux(double i) {
        return airInductance * i + coreInductance * saturationCurrent * Math.atan(i / saturationCurrent);
    }

    /** @return the inductance for a small change of the current */
    double inductance(double i) {
        double x = i / saturationCurrent;
        return airInductance + coreInductance / (1 + x * x);
    }

    /** @return the current with the flux */
    double current(double flux) {
        return solve(0, 1, flux);
    }

    /**
     * @return the current with {@code linear * i + factor * flux(i) = target}. The left side bends down, so Newton's
     *         method climbs from a current that is too small straight to the only solution.
     */
    double solve(double linear, double factor, double target) {
        double wanted = Math.abs(target);
        double i = wanted / (linear + factor * (airInductance + coreInductance));
        for (int n = 0; n != MAX_STEPS; n++) {
            double step = (wanted - linear * i - factor * flux(i)) / (linear + factor * inductance(i));
            i += step;
            if (!(step > 1e-14 * i))
                break;
        }
        return target < 0 ? -i : i;
    }
}
