package com.lushprojects.circuitjs1.client.element;

import com.lushprojects.circuitjs1.client.Choice;

/** [SP_EIO_02_01] The readings the voltmeter and the test point offer, by mode. */
class VoltageReadings {
    static final int VOLTAGE = 0;
    private static final int RMS = 1, MAX = 2, MIN = 3, P2P = 4, BINARY = 5, FREQUENCY = 6, PERIOD = 7,
            PULSE_WIDTH = 8, DUTY_CYCLE = 9, AVERAGE = 10;

    // The number of a mode is saved in the text format: new ones go to the end.
    private static final String[] JSON_MODES = { "voltage", "rms", "max", "min", "p2p", "binary", "frequency",
            "period", "pulse_width", "duty_cycle", "average" };
    private static final String[] NAMES = { "Voltage", "RMS Voltage", "Max Voltage", "Min Voltage", "P2P Voltage",
            "Binary Value", "Frequency", "Period", "Pulse Width", "Duty Cycle", "Average Voltage" };
    private static final String[] UNITS = { "V", "V(rms)", "Vpk", "Vmin", "Vp2p", "", "Hz", "s", "s", "", "V(avg)" };
    private static final String[] INFO = { "V", "V(rms)", "Vmax", "Vmin", "Vp2p", "Binary", "Freq", "Period",
            "Pulse width", "Duty cycle", "V(avg)" };

    private final WaveformMeter wave = new WaveformMeter(1e-9);

    void reset() {
        wave.reset();
    }

    void step(double v, double t) {
        wave.step(v, t);
    }

    /** @param voltage the present voltage of the element */
    double value(int mode, double voltage) {
        switch (mode) {
            case RMS:
                return wave.rms;
            case MAX:
                return wave.max;
            case MIN:
                return wave.min;
            case P2P:
                return wave.max - wave.min;
            case BINARY:
                return voltage < 2.5 ? 0 : 1;
            case FREQUENCY:
                return wave.frequency;
            case PERIOD:
                return wave.period;
            case PULSE_WIDTH:
                return wave.pulseWidth;
            case DUTY_CYCLE:
                return wave.dutyCycle;
            case AVERAGE:
                return wave.average;
            default:
                return voltage;
        }
    }

    /** The reading beside the element; the scale is that of a voltage. */
    String text(int mode, double voltage, int scale) {
        return format(mode, voltage, UNITS[mode], scale);
    }

    /** The reading as a line of the info box. */
    String infoLine(int mode, double voltage) {
        String unit = mode >= BINARY && mode <= DUTY_CYCLE ? UNITS[mode] : "V";
        return INFO[mode] + " = " + format(mode, voltage, unit, CircuitElm.SCALE_AUTO);
    }

    private String format(int mode, double voltage, String unit, int scale) {
        double v = value(mode, voltage);
        if (mode == BINARY)
            return v + "";
        if (mode == DUTY_CYCLE)
            return CircuitElm.showFormat(v);
        if (mode >= FREQUENCY && mode <= PULSE_WIDTH)
            return CircuitElm.getUnitText(v, unit);
        return CircuitElm.getUnitTextWithScale(v, unit, scale);
    }

    static Choice createChoice(int mode) {
        Choice choice = new Choice();
        for (String name : NAMES)
            choice.add(name);
        choice.select(mode);
        return choice;
    }

    /** The mode of a saved number; an unknown one reads the voltage. */
    static int savedMode(int mode) {
        return mode >= 0 && mode < NAMES.length ? mode : VOLTAGE;
    }

    static String jsonMode(int mode) {
        return JSON_MODES[mode];
    }

    static int jsonModeIndex(String name, int def) {
        for (int i = 0; i != JSON_MODES.length; i++)
            if (JSON_MODES[i].equals(name))
                return i;
        return def;
    }
}
