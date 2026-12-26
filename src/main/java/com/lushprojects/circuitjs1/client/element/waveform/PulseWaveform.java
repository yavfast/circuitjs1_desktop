package com.lushprojects.circuitjs1.client.element.waveform;

import com.lushprojects.circuitjs1.client.element.VoltageElm;

import com.lushprojects.circuitjs1.client.Graphics;
import com.lushprojects.circuitjs1.client.Point;
import com.lushprojects.circuitjs1.client.dialog.EditInfo;

public class PulseWaveform extends Waveform {
    @Override
    public int getType() {
        return Waveform.WF_PULSE;
    }

    @Override
    public double getVoltage(VoltageElm elm) {
        if (elm.circuitDocument.circuitInfo.dcAnalysisFlag) {
            return bias;
        }
        double edge = edgePart();
        if (edge > 0) {
            return bias + maxVoltage * edgeLevel(elm, edge);
        }
        return (wrappedPhase(elm) < (VoltageElm.PI_2 * dutyCycle)) ? maxVoltage + bias : bias;
    }

    @Override
    public void draw(Graphics g, Point center, VoltageElm elm) {
        int xc = center.x;
        int yc = center.y;
        int wl = 8;
        yc += wl / 2;
        VoltageElm.drawThickLine(g, xc - wl, yc - wl, xc - wl, yc);
        VoltageElm.drawThickLine(g, xc - wl, yc - wl, xc - wl / 2, yc - wl);
        VoltageElm.drawThickLine(g, xc - wl / 2, yc - wl, xc - wl / 2, yc);
        VoltageElm.drawThickLine(g, xc - wl / 2, yc, xc + wl, yc);
    }

    @Override
    public void getInfo(VoltageElm elm, String[] arr, int i) {
        arr[0] = "pulse gen";
        arr[i++] = "f = " + VoltageElm.getUnitText(frequency, "Hz");
        arr[i++] = "Vmax = " + VoltageElm.getVoltageText(maxVoltage);
        if (bias != 0) {
            arr[i++] = "Voff = " + VoltageElm.getVoltageText(bias);
        }
        addEdgeInfo(arr, i);
    }

    @Override
    public double getRmsFactor() {
        return Math.sqrt(Math.max(0, Math.min(1, dutyCycle)) - edgePart() / 3);
    }

    @Override
    public EditInfo getEditInfo(VoltageElm elm, int n) {
        if (n == 0) return new EditInfo("Max Voltage", maxVoltage, -20, 20, "V").setRmsFactor(getRmsFactor());
        if (n == 2) return new EditInfo("DC Offset (V)", bias, -20, 20, "V");
        if (n == 3) return new EditInfo("Frequency (Hz)", frequency, 4, 500, "Hz");
        if (n == 4) return new EditInfo("Phase Offset (degrees)", phaseShift * 180 / Math.PI, -180, 180).setDimensionless();
        return getEdgeEditInfo(n);
    }

    @Override
    public void setEditValue(VoltageElm elm, int n, EditInfo ei) {
        if (n == 0) maxVoltage = ei.value;
        if (n == 2) bias = ei.value;
        if (n == 3) editFrequency(elm, ei);
        if (n == 4) phaseShift = ei.value * Math.PI / 180;
        if (n == 5) dutyCycle = ei.value * .01;
        if (n == 6) setRiseTime(ei.value);
    }

    @Override
    public boolean isPulse() {
        return true;
    }

    @Override
    public void getJsonProperties(VoltageElm elm, java.util.Map<String, Object> props) {
        super.getJsonProperties(elm, props);
        props.put("duty_cycle", dutyCycle);
        putJsonRiseTime(props);
    }

    @Override
    public void getJsonConditionalProperties(java.util.Map<String, Object> props) {
        super.getJsonConditionalProperties(props);
        props.put("rise_time", VoltageElm.getJsonUnitText(0, "s"));
    }

    @Override
    public void applyJsonProperties(VoltageElm elm, java.util.Map<String, Object> properties) {
        super.applyJsonProperties(elm, properties);
        setRiseTime(VoltageElm.getJsonDouble(properties, "rise_time", 0));
    }

    @Override
    public boolean hasEdges() {
        return true;
    }

    @Override
    public String getJsonTypeName() {
        return "VoltageSourcePulse";
    }

    @Override
    public String getJsonRailTypeName() {
        return "PulseRail";
    }

    @Override
    public String getSpice(VoltageElm elm) {
        return getSpicePulse(elm, bias, bias + maxVoltage);
    }
}
