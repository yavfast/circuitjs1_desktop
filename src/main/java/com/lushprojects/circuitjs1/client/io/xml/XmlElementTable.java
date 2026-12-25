/*
    Copyright (C) Paul Falstad and Iain Sharp

    This file is part of CircuitJS1.

    CircuitJS1 is free software: you can redistribute it and/or modify
    it under the terms of the GNU General Public License as published by
    the Free Software Foundation, either version 2 of the License, or
    (at your option) any later version.

    CircuitJS1 is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
    GNU General Public License for more details.

    You should have received a copy of the GNU General Public License
    along with CircuitJS1.  If not, see <http://www.gnu.org/licenses/>.
*/

package com.lushprojects.circuitjs1.client.io.xml;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Which element of this program an XML tag of Falstad 4.0+ is, and how its attributes become the
 * fields of the element's text line ([SP_IOF_01_08]).
 *
 * <p>The field list of a row holds, separated by spaces and in the order the element's text
 * constructor reads them:
 * <ul>
 * <li>{@code name=default}: a number or word, taken as it is;
 * <li>{@code $name=default}: a text, escaped (an empty default stands for an empty text);
 * <li>{@code %name=default}: a text read to the end of the line, unescaped, {@code +} as {@code %2B};
 * <li>{@code *name=default}: numbers separated by spaces, each a field;
 * <li>{@code #literal}: a field the XML does not have;
 * <li>{@code @bits=n}: the bit count of a chip ({@code @bits2=n}: only when flag 2 is set);
 * <li>{@code @hv}: the high voltage of a chip, only when it is not 5 V;
 * <li>{@code @state=first,count}: the voltages of chip pins that hold state; {@code b} stands
 * for the bit count.
 * </ul>
 * Tags whose line needs more than that have an empty list and a case in {@link XmlTextTranslator}.
 */
final class XmlElementTable {

    /** One tag. */
    static final class Row {
        final String tag;
        /** Class name of the element, as the node list of a subcircuit names it. */
        final String className;
        /** First field of the text line. */
        final String dumpType;
        final String[] fields;
        /** Flag bits the text line needs, and flag bits that mean something else here. */
        int setFlags;
        int clearFlags;
        /** Flag bits that change the pins or the logic: the element cannot be loaded with them. */
        final Map<Integer, String> skipFlags = new HashMap<>();
        /** Flag bits whose option this program does not have. */
        final Map<Integer, String> warnFlags = new HashMap<>();
        /** Attributes this program has no field for: name → {neutral value, option}. */
        final Map<String, String[]> skipAttributes = new HashMap<>();
        final Map<String, String[]> warnAttributes = new HashMap<>();

        Row(String tag, String className, String dumpType, String fields) {
            this.tag = tag;
            this.className = className;
            this.dumpType = dumpType;
            this.fields = fields.isEmpty() ? new String[0] : fields.split(" ");
        }

        Row set(int bits) {
            setFlags |= bits;
            return this;
        }

        Row clear(int bits) {
            clearFlags |= bits;
            return this;
        }

        Row skipFlag(int bits, String option) {
            skipFlags.put(bits, option);
            return this;
        }

        Row warnFlag(int bits, String option) {
            warnFlags.put(bits, option);
            return this;
        }

        Row skip(String attribute, String neutral, String option) {
            skipAttributes.put(attribute, new String[] { neutral, option });
            return this;
        }

        /** The attribute is read after all; see {@code special} in the translator. */
        Row read(String attribute) {
            warnAttributes.remove(attribute);
            return this;
        }

        Row warn(String attribute, String neutral, String option) {
            warnAttributes.put(attribute, new String[] { neutral, option });
            return this;
        }
    }

    /** An option of a potentiometer: it is kept as a shared slider, except in a paste. */
    static final String LINKED_POTS = "link to other potentiometers";

    private static final Map<String, Row> ROWS = new HashMap<>();
    /** What elements this program does not have are called. */
    private static final Map<String, String> UNKNOWN = new HashMap<>();
    /** Attributes that only change looks, repeat what other attributes say, or are upstream's own state. */
    private static final List<String> SILENT = new ArrayList<>();

    private XmlElementTable() {
    }

    /** @return the row of a tag, or null when this program has no such element */
    static Row row(String tag) {
        return ROWS.get(tag);
    }

    /** @return the name of an element this program does not have */
    static String unknownName(String tag) {
        String name = UNKNOWN.get(tag);
        return name == null ? "element <" + tag + ">" : name;
    }

    static boolean isSilent(String attribute) {
        return SILENT.contains(attribute);
    }

    private static Row add(String tag, String className, String dumpType, String fields) {
        Row row = new Row(tag, className, dumpType, fields);
        ROWS.put(tag, row);
        return row;
    }

    private static Row chip(String tag, String className, int dumpType, String fields) {
        return add(tag, className, String.valueOf(dumpType), fields);
    }

    private static Row gate(String tag, int dumpType) {
        return add(tag, tag + "GateElm", String.valueOf(dumpType), "in=2 o=0 hi=5").warn("pd", "0", "propagation delay");
    }

    private static Row source(String tag, String className, String dumpType, String more) {
        // the phase is in its own field: the old "cosine" flag would replace it
        return add(tag, className, dumpType, "wf=0 fr=40 maxv=5 bias=0 phaseShift=0 dutyCycle=.5" + more).clear(2).set(4)
                .warn("ir", "0", "internal resistance").warn("riseTime", "0", "rise time")
                .warn("noiseSlope", "0", "noise spectrum");
    }

    static {
        for (String name : "x f nn rn ix bi mm key lb cr op ar co th ls si dm vd vD vG vS em sx".split(" ")) {
            SILENT.add(name);
        }

        add("w", "WireElm", "w", "");
        add("r", "ResistorElm", "r", "r=1000");
        add("c", "CapacitorElm", "c", "c=1e-5 vd=0 iv=0.001 sr=0").set(4);
        add("pc", "PolarCapacitorElm", "209", "c=1e-5 vd=0 iv=0.001 sr=0 mv=1").set(4);
        add("l", "InductorElm", "l", "l=1 i=0 ic=0").warn("isat", "0", "saturation").warn("sr", "0", "series resistance");
        add("g", "GroundElm", "g", "sy=0");
        add("ln", "LabeledNodeElm", "207", "$te=label").set(4);
        add("x", "TextElm", "x", "si=24 $te=").set(4);
        add("b", "BoxElm", "b", "");
        add("Line", "LineElm", "423", "");
        add("O", "OutputElm", "O", "sc=0");
        add("p", "ProbeElm", "p", "me=0 sc=0 re=0 $lb=");
        add("Ammeter", "AmmeterElm", "370", "me=0 sc=0 $lb=");
        add("TestPoint", "TestPointElm", "368", "");
        add("Wattmeter", "WattmeterElm", "420", "w=32 meter=0");
        add("WattmeterTrue", "PowerMeterElm", "437", "w=32 meter=0");
        add("OhmMeter", "OhmMeterElm", "216", "cu=0.01");
        add("Scope", "ScopeElm", "403", "");
        add("StopTrigger", "StopTriggerElm", "408", "tv=1 tp=0 dl=0 rd=0 ct=1");
        add("DataRecorder", "DataRecorderElm", "210", "dc=10000");
        add("aout", "AudioOutputElm", "211", "du=1 sa=8000 la=1");

        source("v", "VoltageElm", "v", "").read("ir").read("riseTime");
        source("R", "RailElm", "R", "").read("ir").read("riseTime");
        source("A", "AntennaElm", "A", "");
        source("VarRail", "VarRailElm", "172", " %st=Voltage");
        source("ExtVoltage", "ExtVoltageElm", "418", " $nm=ext");
        source("ain", "AudioInputElm", "411", " ma=5 st=0 fi=0");
        source("DataInput", "DataInputElm", "424", " sl=0.001 sf=1 fn=0");
        add("i", "CurrentElm", "i", "cu=0.01");
        add("Battery", "BatteryElm", "438", "bt=1 cap=2 isoc=1 #1 r0=.01 r1=.02 c1=2000").clear(3);
        add("sw", "SweepElm", "170", "mi=20 ma=4000 mv=5 sw=0.1");
        add("AM", "AMElm", "200", "cf=1000 sf=40 mv=5");
        add("FM", "FMElm", "201", "cf=800 sf=40 mv=5 dv=200");

        add("s", "SwitchElm", "s", "");
        add("S", "Switch2Elm", "S", "");
        add("L", "LogicInputElm", "L", "");
        add("dpdt", "DPDTSwitchElm", "429", "");
        add("CrossSwitch", "CrossSwitchElm", "430", "");
        add("MBBSwitch", "MBBSwitchElm", "416", "");
        add("as", "AnalogSwitchElm", "159", "ron=20 roff=1e10 th=2.5");
        add("as2", "AnalogSwitch2Elm", "160", "ron=20 roff=1e10 th=2.5");
        add("M", "LogicOutputElm", "M", "th=2.5");
        add("rl", "RelayElm", "178", "");
        add("RelayCoil", "RelayCoilElm", "425",
                "$lb=X in=0.2 ci=0 oc=0.02 cr=20 ofc=0.015 swt=0.005 tp=0 st=0 sp=0");
        add("RelayContact", "RelayContactElm", "426", "$lb=X ron=0.05 roff=1e6 ip=0");
        chip("TimeDelayRelay", "TimeDelayRelayElm", 414, "@hv ond=1 ofd=0 onr=20 ofr=1e10");
        add("Fuse", "FuseElm", "404", "re=0.0613 i2=6.73 he=0 bl=false");
        add("MotorProtectionSwitch", "MotorProtectionSwitchElm", "428", "re=0.0613 i2=6.73 bl=false $la=");

        add("d", "DiodeElm", "d", "$mo=default").set(2);
        add("z", "ZenerElm", "z", "$mo=default-zener").set(2);
        add("LED", "LEDElm", "162", "$mo=default-led cr=1 cg=0 cb=0 mbc=0.01").set(2);
        add("Varactor", "VaractorElm", "176", "$mo=default ca=0 ba=4e-12").set(2);
        add("TunnelDiode", "TunnelDiodeElm", "175", "");
        add("t", "TransistorElm", "t", "");
        add("f", "MosfetElm", "f", "");
        add("j", "JfetElm", "j", "");
        add("dar", "DarlingtonElm", "400", "");
        add("SCR", "SCRElm", "177", "#0 #0 tr=0.01 ho=0.0082 gr=50 cj=0 sx=0 vd=NaN").set(4);
        add("Triac", "TriacElm", "206", "ti=0.01 hi=0.0082 cr=50 st=false cj=0 sx=0 vd=NaN").set(4);
        add("Diac", "DiacElm", "203", "ron=500 roff=1e8 bd=30 hc=0.01");
        add("Triode", "TriodeElm", "173", "mu=93 kg=680");
        add("Unijunction", "UnijunctionElm", "417", "");
        add("SparkGap", "SparkGapElm", "187", "on=1000 of=1e9 br=1000 ho=0.001");
        add("Optocoupler", "OptocouplerElm", "407", "").warn("ctr", "1", "current transfer ratio")
                .warn("dmo", "default", "LED model");

        add("a", "OpAmpElm", "a", "ma=15 mi=-15 #1000000 #0 vd=0 ga=100000").set(8);
        add("OpAmpReal", "OpAmpRealElm", "409", "slr=0.6 vd=0 cl=0.0231 mt=0");
        add("OTA", "OTAElm", "402", "");
        add("Comparator", "ComparatorElm", "401", "");
        chip("CC2", "CC2Elm", 179, "@hv ga=1");
        chip("CC2Neg", "CC2Elm", 179, "@hv ga=-1");
        chip("VCVS", "VCVSElm", 212, "@hv ic=2 $ex=a-b");
        chip("VCCS", "VCCSElm", 213, "@hv ic=2 $ex=.1*(a-b)");
        chip("CCVS", "CCVSElm", 214, "@hv ic=2 $ex=2*a");
        chip("CCCS", "CCCSElm", 215, "@hv ic=2 $ex=2*a");
        add("cv", "ControlledVoltageElm", "431", "$ex=v(in)");
        add("ci", "ControlledCurrentElm", "432", "$ex=.001*v(in)");

        add("T", "TransformerElm", "T", "in=4 ra=1 c0=0 c1=0 co=0.999").warn("isat", "0", "saturation");
        add("tt", "TappedTransformerElm", "169", "in=4 ra=1 c0=0 c1=0 c2=0 co=0.99");
        add("CustomTransformer", "CustomTransformerElm", "406", "");
        add("tl", "TransLineElm", "171", "de=5e-9 im=75 wi=32 #0");
        add("m", "MemristorElm", "m", "ron=100 rof=16000 do=0 to=1e-8 mo=1e-14");
        add("cr", "CrystalElm", "412", "");
        add("pt", "PotElm", "174", "ma=1000 po=0.5 %sl=Resistance").warn("li", "0", LINKED_POTS);
        add("LDR", "LDRElm", "374", "ps=0.5 $st=Light");
        add("ThermistorNTC", "ThermistorNTCElm", "350", "r25=10000 r50=3605 mnt=-40 mxt=150 ps=0.34 $st=Temperature");
        add("Lamp", "LampElm", "181", "te=300 np=100 nv=120 wa=0.4 co=0.4");
        add("DCMotor", "DCMotorElm", "415", "in=0.5 rs=1 k=0.15 kb=0.15 j=0.02 b=0.05 gr=1 ta=0");
        add("ThreePhaseMotor", "ThreePhaseMotorElm", "427", "rs=0.435 rr=0.816 ls=0.0294 lr=0.0297 lm=0.0287 b=0.05 j=0.1");

        gate("And", 150);
        gate("Nand", 151);
        gate("Or", 152);
        gate("Nor", 153);
        gate("Xor", 154);
        add("I", "InverterElm", "I", "sl=0.5 hi=5");
        add("Schmitt", "SchmittElm", "182", "slr=0.5 lt=1.66 ut=3.33 lon=5 loff=0");
        add("InvertingSchmitt", "InvertingSchmittElm", "183", "slr=0.5 lt=1.66 ut=3.33 lon=5 loff=0");
        add("ts", "TriStateElm", "180", "ron=0.1 roff=1e10 rog=1e8 hi=5").skip("bw", "1", "bus");
        add("DelayBuffer", "DelayBufferElm", "422", "dl=1e-8 th=2.5 hv=5");

        chip("DFlipFlop", "DFlipFlopElm", 155, "@hv @state=1,1");
        chip("JKFlipFlop", "JKFlipFlopElm", 156, "@hv @state=3,1");
        chip("TFlipFlop", "TFlipFlopElm", 193, "@hv @state=1,1");
        chip("Latch", "LatchElm", 168, "@bits=2 @hv @state=b,b").set(2)
                .skipFlag(8, "reset input").skipFlag(16, "set input").skipFlag(32 | 64, "output enable input");
        chip("ctr", "CounterElm", 164, "@bits=4 @hv @state=2,b in=false mo=0");
        chip("ctr2", "Counter2Elm", 421, "@bits=4 @hv @state=0,b mo=0");
        chip("RingCounter", "RingCounterElm", 163, "@bits=10 @hv @state=2,b");
        chip("PisoShift", "PisoShiftElm", 186, "@bits=8 @hv *dt=0")
                .skipFlag(8, "parallel outputs").skipFlag(16, "inverted output").skipFlag(32, "clear input")
                .skipFlag(64, "clock inhibit input").warnFlag(4, "synchronous load");
        chip("SipoShift", "SipoShiftElm", 189, "@bits=8 @hv *dt=0");
        chip("SeqGen", "SeqGenElm", 188, "@hv bc=8 *dt=0").set(2);
        chip("ADC", "ADCElm", 167, "@bits=4 @hv");
        chip("DAC", "DACElm", 166, "@bits=4 @hv");
        chip("HalfAdder", "HalfAdderElm", 195, "@hv");
        chip("FullAdder", "FullAdderElm", 196, "@bits2=4 @hv");
        chip("mux", "MultiplexerElm", 184, "@hv se=2").skipFlag(8, "bus").skip("im", "0", "bus");
        chip("dmux", "DeMultiplexerElm", 185, "@hv se=2").skipFlag(8, "bus").skipFlag(16, "inverted outputs")
                .skipFlag(32, "enable inputs").skip("om", "0", "bus");
        chip("ssd", "SevenSegElm", 157, "@hv ba=7 ex=0 di=0");
        chip("SevenSegDecoder", "SevenSegDecoderElm", 197, "@hv").skip("sgt", "0", "14 or 16 segments")
                .warnFlag(8, "'148 font");
        chip("dd", "DecimalDisplayElm", 419, "@hv bc=4").warn("dm", "0", "display other than decimal");
        chip("LEDArray", "LEDArrayElm", 405, "@hv sx=8 sy=8");
        chip("SRAM", "SRAMElm", 413, "@hv ab=4 db=4").skipFlag(8, "separate data pins")
                .skipFlag(16, "inverted output").skipFlag(32, "chip select input")
                .warnFlag(2, "reload of the contents on reset");
        chip("Timer", "TimerElm", 165, "@hv @state=5,1");
        chip("Monostable", "MonostableElm", 194, "@hv rt=false dl=0.01").warnFlag(2, "inverted trigger input");
        chip("VCO", "VCOElm", 158, "@hv");
        chip("PhaseComp", "PhaseCompElm", 161, "@hv");
        chip("cl", "CustomLogicElm", 208, "@hv $mo=default");
        add("cc", "CustomCompositeElm", "410", "").warn("hv", "0", "logic voltage");

        UNKNOWN.put("Xnor", "XNOR gate");
        UNKNOWN.put("bs", "bus splitter");
        UNKNOWN.put("bli", "bus logic input");
        UNKNOWN.put("BusTransceiver", "bus transceiver");
        UNKNOWN.put("ROM", "ROM");
        UNKNOWN.put("ins", "instruction display");
        UNKNOWN.put("AnalogMux", "analog multiplexer");
        UNKNOWN.put("gmux", "ganged multiplexer");
        UNKNOWN.put("alatch", "addressable latch");
        UNKNOWN.put("ushift", "universal shift register");
        UNKNOWN.put("dcmp", "digital comparator");
        UNKNOWN.put("ctr193", "74193 counter");
        UNKNOWN.put("ctr177", "74177 counter");
        UNKNOWN.put("nor", "Norton amplifier");
        UNKNOWN.put("Gyrator", "gyrator");
        UNKNOWN.put("IGBT", "IGBT");
        UNKNOWN.put("Link", "link");
    }
}
