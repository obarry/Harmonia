"""Generates EffectCatalog.java from Edisyn's Wavestation sources (Copyright 2017 Sean Luke, Apache License 2.0).

Usage: python3 tools/generate_effect_catalog.py <edisyn/synth/korgwavestation folder> <EffectCatalog.java>

Edisyn: https://github.com/eclab/edisyn (KorgWavestationPerformance.java, KorgWavestationAbstract.java).
"""
import re, json, sys

src = open(sys.argv[1] + '/KorgWavestationPerformance.java').read()
abst = open(sys.argv[1] + '/KorgWavestationAbstract.java').read()


def extract_parameter_widgets(source):
    """Name, range and kind of each effect parameter, read from Edisyn's buildFX() user interface code."""
    body = source[source.index('public VBox[] buildFX(final int val'):source.index('public JComponent addFX(final int fxnum')]
    out = []
    lastparams = None
    pat = re.compile(r'params\s*=\s*([\w.]+(?:\[\])?|new String\[\][^;]*);|new (LabelledDial|Chooser|CheckBox)\("([^"]*)",'
                     r'\s*this,\s*"fx" \+ val \+ "class(\d+)param(\d+)"(.*?)\)\s*(\{|;)|'
                     r'buildFXDryWetMix(Small)?\("fx" \+ val \+ "class(\d+)param(\d+)"', re.S)
    for m in pat.finditer(body):
        if m.group(1):
            lastparams = m.group(1)
            continue
        if m.group(2):
            kind, name, g, p, rest, end = m.group(2), m.group(3), int(m.group(4)), int(m.group(5)), m.group(6), m.group(7)
            e = {'g': g, 'p': p, 'kind': kind, 'name': name}
            if kind == 'LabelledDial':
                nums = re.findall(r'-?\d+', rest.split('color,')[-1])
                e['min'], e['max'] = int(nums[0]), int(nums[1])
            if kind == 'Chooser':
                e['list'] = lastparams
            if end == '{':
                e['custom'] = True
            out.append(e)
        else:
            out.append({'g': int(m.group(9)), 'p': int(m.group(10)),
                        'kind': 'DryWetSmall' if m.group(8) else 'DryWet'})
    return out


def strip_comments(t):
    t = re.sub(r'/\*.*?\*/', '', t, flags=re.S)
    return re.sub(r'//[^\n]*', '', t)


def literal(s, decl):
    i = s.index(decl)
    j = s.index('{', i)
    depth = 0
    k = j
    while True:
        c = s[k]
        depth += c == '{'
        depth -= c == '}'
        k += 1
        if depth == 0:
            break
    return strip_comments(s[j:k])


def parse(t):
    t = t.replace('{', '[').replace('}', ']')
    t = re.sub(r',\s*\]', ']', t)
    t = re.sub(r'\b([A-Z][A-Z0-9_]+)\b', r'"\1"', t)
    return json.loads(t)


GROUP = parse(literal(src, 'FX_GROUP[] = new'))
PARAMS = parse(literal(src, 'FX_PARAMETERS = new'))
INDICES = parse(literal(src, 'FX_INDICES = new'))
PCL = parse(literal(src, 'FX_PCL_LIST = new'))
PRESETS = parse(literal(src, 'FX_PRESETS = new'))
LISTS = {}
for n in ['CHORUS_LFO_RATE', 'SPLIT_POINTS', 'FREQUENCIES', 'FACTORS', 'CONTROL_SOURCES', 'VOCODER_BUSSES',
          'LFO_SHAPES']:
    s = src if n + ' = new' in src else abst
    LISTS[n] = json.loads(literal(s, n + ' = new').replace('{', '[').replace('}', ']'))

# Corrections of Edisyn's tables, found by checking them against the PCL lists (see the class comment)
INDICES[5][7] = 13    # Stereo / Ping-Pong Delay feedback: live FX_PARAM13, stored as PCL parameter 13 (not 3)
INDICES[17][7] = 7    # Chorus-Stereo Delay footswitch: stored as PCL parameter 7 (not 6)
INDICES[18][7] = 7    # Flanger-Stereo Delay footswitch: stored as PCL parameter 7 (not 6)

meta = extract_parameter_widgets(src)
assert len(GROUP) == 56 and len(PARAMS) == 31 and len(INDICES) == 31 and len(PCL) == 31, (
    len(GROUP), len(PARAMS), len(INDICES), len(PCL))
assert len(PRESETS) == 56, len(PRESETS)
for g in range(31):
    assert len(PARAMS[g]) == len(INDICES[g]), g

FORMATS = {
    (8, 1): 'LFO_RATE', (9, 3): 'LFO_RATE', (14, 2): 'LFO_RATE', (14, 3): 'LFO_RATE', (15, 6): 'LFO_RATE',
    (17, 3): 'LFO_RATE', (18, 3): 'LFO_RATE', (21, 5): 'LFO_RATE', (22, 5): 'LFO_RATE', (24, 5): 'LFO_RATE',
    (25, 3): 'LFO_RATE', (25, 4): 'LFO_RATE', (13, 4): 'LFO_RATE_OR_FIXED', (8, 4): 'LFO_SHAPE',
    (9, 6): 'SPLIT_POINT', (16, 0): 'FREQUENCY', (16, 7): 'FREQUENCY', (10, 1): 'MANUAL_AT_ZERO',
    (13, 0): 'SIGNED_DRY_WET', (27, 4): 'PERCENT',
}
LIST_FORMAT = {'FX_SOURCES': 'SOURCE', 'VOCODER_BUSSES': 'VOCODER_BUS', 'FACTORS': 'FACTOR',
               'CONTROL_SOURCES': 'CONTROL_SOURCE'}

by = {(e['g'], e['p']): e for e in meta}
groups = []
for g in range(31):
    ps = []
    for p in range(len(INDICES[g])):
        e = by.get((g, p))
        assert e is not None, (g, p)
        k = e['kind']
        if k == 'DryWet' and PARAMS[g][p].startswith('FX_11_WET_DRY'):
            ps.append(('Dry/Wet', 1, 11, 'DRY_WET_SMALL'))   # 11 steps, stored on 4 bits (Dual Mono Delay)
        elif k == 'DryWet':
            ps.append(('Dry/Wet', 0, 100, 'DRY_WET'))
        elif k == 'DryWetSmall':
            ps.append(('Dry/Wet', 1, 11, 'DRY_WET_SMALL'))
        elif k == 'CheckBox':
            ps.append((e['name'], 0, 1, 'ON_OFF'))
        elif k == 'Chooser':
            lst = LISTS.get(e['list']) if e['list'] != 'FX_SOURCES' else None
            n = 15 if e['list'] == 'FX_SOURCES' else len(lst)
            ps.append((e['name'], 0, n - 1, LIST_FORMAT[e['list']]))
        else:
            ps.append((e['name'], e['min'], e['max'], FORMATS.get((g, p), 'NUMBER')))
            if 'custom' in e:
                assert (g, p) in FORMATS, (g, p, e['name'])
    # ranges larger than what the effects block can store are reduced to it
    for p, (n, mn, mx, f) in enumerate(ps):
        es = [e for e in PCL[g] if e[3] == INDICES[g][p]]
        top = max(e[4] + abs(e[2]) for e in es)
        signed = any(e[2] < 0 for e in es)
        lo, hi = (-(1 << (top - 1)), (1 << (top - 1)) - 1) if signed else (0, (1 << top) - 1)
        if mn < lo or mx > hi:
            print('range reduced', g, p, n, (mn, mx), '->', (max(mn, lo), min(mx, hi)))
            ps[p] = (n, max(mn, lo), min(mx, hi), f)
    groups.append(ps)


def jstr(s):
    return '"' + s.replace('\\', '\\\\').replace('"', '\\"') + '"'


def ints(a):
    return '{ ' + ', '.join(str(x) for x in a) + ' }'


out = []
w = out.append
w('package com.harmonia.wavestation.model;')
w('')
w('import com.harmonia.wavestation.param.Parameter;')
w('')
w('/**')
w(' * Tables of the 55 effects of the Wavestation SR, generated from Edisyn')
w(' * ({@code KorgWavestationPerformance.java}, Copyright 2017 Sean Luke, Apache License 2.0), which')
w(" * transcribes Korg's Effects.txt document with corrections found on the device.")
w(' * <p>')
w(' * Effects sharing the same parameters form one of 31 groups ({@link #GROUP}). For each group:')
w(' * the parameters shown to the user ({@link #PARAMETERS}), the parameter numbers that change them')
w(' * in real time ({@link #LIVE}), and the PCL list ({@link #PCL}) that says where each parameter is')
w(' * stored in the 8 bytes of the effect in the performance effects block.')
w(' * <p>')
w(" * Corrections made to Edisyn's tables after checking them against the PCL lists: the feedback")
w(' * of Stereo / Ping-Pong Delay and the footswitch of Chorus- and Flanger-Stereo Delay pointed to')
w(' * PCL parameters that do not exist (they were never saved); the Dual Mono Delay dry/wet mixes')
w(' * have 11 steps; ranges larger than the stored bits are reduced to them (Enhancer hot spot,')
w(' * chorus and flanger delay times of the Dual Mono Delay combinations: to check on the device).')
w(' * Generated by tools/generate_effect_catalog.py: change the generator, not this file.')
w(' */')
w('final class EffectCatalog {')
w('')
w('    private EffectCatalog() {')
w('    }')
w('')
w('    /** Group of each effect (index: effect number, 0 = no effect). */')
w('    static final int[] GROUP = ' + ints(GROUP) + ';')
w('')
w('    /** Parameters of each group, in display order. */')
w('    static final EffectParameter[][] PARAMETERS = {')
for g, ps in enumerate(groups):
    w('            { // group %d' % g)
    for (n, mn, mx, f) in ps:
        w('                    new EffectParameter(%s, %d, %d, EffectParameter.Format.%s),' % (jstr(n), mn, mx, f))
    w('            },')
w('    };')
w('')
w('    /** Parameter that changes each parameter of a group in real time (after CURRENT_FX). */')
w('    static final Parameter[][] LIVE = {')
for g in range(31):
    w('            { ' + ', '.join('Parameter.' + x for x in PARAMS[g]) + ' },')
w('    };')
w('')
w('    /** Number, in the PCL list, of each parameter of a group (PA_NUM in the PCL entries). */')
w('    static final int[][] INDEX = {')
for g in range(31):
    w('            ' + ints(INDICES[g]) + ',')
w('    };')
w('')
w('    /**')
w('     * PCL lists: for each group, entries { byte, bit, length, parameter number, parameter bit }.')
w('     * A negative length means a sign-extended field.')
w('     */')
w('    static final int[][][] PCL = {')
for g in range(31):
    w('            { ' + ', '.join(ints(e) for e in PCL[g]) + ' },')
w('    };')
w('')
w('    /** Preset values of each effect, one per PCL entry of its group (the values the SR loads). */')
w('    static final int[][] PRESETS = {')
for t in range(56):
    w('            ' + ints(PRESETS[t]) + ',')
w('    };')
w('')
for n in ['CHORUS_LFO_RATE', 'SPLIT_POINTS', 'FREQUENCIES', 'FACTORS', 'CONTROL_SOURCES', 'VOCODER_BUSSES', 'LFO_SHAPES']:
    w('    static final String[] %s = { %s };' % (n, ', '.join(jstr(x) for x in LISTS[n])))
    w('')
w('}')
open(sys.argv[2], 'w').write('\n'.join(out) + '\n')
print('groups', [len(p) for p in groups])
print('presets consistent', all(len(PRESETS[t]) == len(PCL[GROUP[t]]) for t in range(1, 56)))
