// one netlist, two consumers: [definition key, nets in pin order, params, native type, native props]
const S = (f, amp, off, wave) => ({ wave, amp, f, off });
const vs = (n, p, prm, wave) => ['VS', [n, p], prm, ['VoltageSourceDC', 'VoltageSourceAC', 'VoltageSourceSquare'][prm.wave], prm.wave === 0 ? { max_voltage: prm.amp } : { max_voltage: prm.amp, frequency: prm.f, dc_offset: prm.off }];
const r = (a, b, v) => ['R', [a, b], { r: v }, 'Resistor', { resistance: v }];
const c = (a, b, v) => ['C', [a, b], { c: v }, 'Capacitor', { capacitance: v }];
export const circuits = {
  rectifier: { span: 0.1, probes: ['out'], net: [vs('gnd', 'in', S(50, 10, 0, 1)), ['D', ['in', 'out'], {}, 'Diode', {}], r('out', 'gnd', 1000), c('out', 'gnd', 1e-5)] },
  amplifier: { span: 0.05, probes: ['col', 'base'], net: [vs('gnd', 'vcc', S(0, 12, 0, 0)), r('vcc', 'base', 47000), r('base', 'gnd', 10000), r('vcc', 'col', 4700), r('em', 'gnd', 1000), vs('gnd', 'in', S(1000, 0.1, 0, 1)), c('in', 'base', 1e-6), ['Q', ['base', 'col', 'em'], {}, 'TransistorNPN', {}]] },
  nmos: { span: 0.02, probes: ['d'], net: [vs('gnd', 'vdd', S(0, 5, 0, 0)), r('vdd', 'd', 1000), vs('gnd', 'g', S(200, 2.5, 2.5, 1)), ['M', ['g', 'gnd', 'd'], {}, 'NMOS', {}]] },
  astable555: { span: 0.05, probes: ['out', 'cap'], net: [vs('gnd', 'vcc', S(0, 5, 0, 0)), r('vcc', 'dis', 1000), r('dis', 'cap', 10000), c('cap', 'gnd', 1e-7), r('out', 'gnd', 1000), ['T555', ['dis', 'cap', 'cap', 'vcc', 'ctl', 'out', 'vcc', 'gnd'], {}, 'Timer555', {}]] },
  divider: { span: 0.02, probes: ['q'], net: [vs('gnd', 'ck', S(1000, 2.5, 2.5, 2)), ['DFF', ['nq', 'q', 'nq', 'ck'], {}, 'DFlipFlop', {}], r('q', 'gnd', 1000)] },
  opamp: { span: 0.02, probes: ['out'], net: [vs('gnd', 'in', S(200, 2, 0, 1)), r('in', 'm', 1000), r('m', 'out', 10000), ['OA', ['m', 'gnd', 'out'], {}, 'OpAmp', {}]] },
  transformer: { span: 0.1, probes: ['s'], net: [vs('gnd', 'in', S(60, 10, 0, 1)), ['X', ['in', 's', 'gnd', 'gnd'], { ratio: 2 }, 'Transformer', { ratio: 2 }], r('s', 'gnd', 100)] },
  triode: { span: 0.02, probes: ['p'], net: [vs('gnd', 'b', S(0, 250, 0, 0)), r('b', 'p', 100000), vs('gnd', 'g', S(500, 1, -1.5, 1)), ['TR', ['p', 'g', 'gnd'], {}, 'Triode', {}]] },
  lamp: { span: 1, probes: ['a'], net: [vs('gnd', 'in', S(0, 120, 0, 0)), r('in', 'a', 20), ['LAMP', ['a', 'gnd'], {}, 'Lamp', {}]] },
};
