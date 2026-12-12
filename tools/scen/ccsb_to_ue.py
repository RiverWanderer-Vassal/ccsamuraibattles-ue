# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
"""Convert the scenarios of Mark's Commands & Colors: Samurai Battles VASSAL module (v2.0a06, "V2b") into CCSB UE
scenario text files.

python3 -I ccsb_to_ue.py DEC_DIR OUT_DIR

DEC_DIR holds, per save, <code>.txt (the decoded savedGame) and <code>.jsonl (one JSON line per piece, traits outermost
first, BasicPiece last: tools/scen/V5Pieces from the CCN UE repo). Writes OUT_DIR/<code>.txt, <code>.notes.txt and
catalogue.tsv. Anything the converter cannot encode becomes a '# TODO' line for a human to finish.

Module conventions (worked out from the module's buildFile and saves):
- hex grid: pointy-topped hexes, rows 127.6 px apart; row 1 centres at y = 112; odd rows hold 12 hexes from x = 116,
  even rows 11 from x = 189.7, 147.4 px apart (the half-hexes at each end of the even rows are off the battlefield).
- Red blocks are the top army (the 'Red Side' label sits at the top), Blue the bottom; side names in RedSide/BlueSide.
- terrain tiles keep their module image and rotation (rotate trait: k x 60 degrees clockwise) as 'tile:' lines.
"""
import sys, os, re, json, math
from collections import OrderedDict

COLS, ROWS = 12, 11
Y0, DY, XO, XE, DX = 112, 127.6, 116, 189.7, 147.4

def hex_centre(c, r):
    return ((XO if r % 2 else XE) + DX * (c - 1), Y0 + DY * (r - 1))

def nearest_hex(x, y):
    best = None
    for r in range(1, ROWS + 1):
        for c in range(1, (COLS if r % 2 else COLS - 1) + 1):
            hx, hy = hex_centre(c, r)
            d = math.hypot(hx - x, hy - y)
            if best is None or d < best[0]:
                best = (d, c, r)
    return best[1], best[2], best[0]

UNITS = {
    'Samurai Spearmen Cavalry': 'SSPC', 'Samurai Bowman Cavalry': 'SBC', 'Samurai Bowmen Cavalry': 'SBC',
    'Samurai Infantry Spearmen': 'SSP', 'Samurai Infantry Bowmen': 'SB',
    'Ashigaru Infantry Spearmen': 'ASP', 'Ashigaru Infantry Bowmen': 'AB', 'Ashigaru Infantry Arquebusiers': 'AA',
    'Levies Irregular Infantry': 'LI', 'Bodyguard': 'BG',
}
LEADERS = {'Foot Leader': 'FOOT', 'Mounted Leader': 'MOUNTED', 'Army Leader': 'COMMANDER'}
TERRAIN = {'Forest': 'FOREST', 'Hill': 'HILL', 'River': 'RIVER', 'Ford': 'FORD', 'Bridge': 'BRIDGE',
           'Building': 'BUILDING', 'Castle': 'CASTLE', 'Command Tent': 'TENT', 'Fence/Pallisades': 'FENCE',
           'Field': 'FIELD', 'Ravine': 'RAVINE'}
NORMAL_BLOCKS = 4

def trait(traits, prefix):
    for t, s in traits:
        if t.startswith(prefix):
            return t, s
    return None, None

def mark(traits, name):
    for t, s in traits:
        if t == 'mark;' + name:
            return s
    return None

def props(text):
    """GlobalProperty values set in the save (Module level)."""
    out = {}
    for c in text.split('\x1b'):
        m = re.match(r'GlobalProperty\t;([^;]+);(.*);Module$', c, re.S)
        if m:
            out[m.group(1)] = m.group(2)
    return out

def notes_text(text):
    for c in text.split('\x1b'):
        if c.startswith('NOTES\t'):
            return c[6:].replace('|', '\n').rstrip('\\').strip()
    return ''

def clean(s):
    return re.sub(r'\s+', ' ', s.replace('\\', ' ')).strip()

def norm(s):
    return re.sub(r'[^a-z]', '', s.lower())

# ------------------------------------------------------------------ battle notes

BULLETS = '*-•·►▶▸>'

def items(lines):
    """Join wrapped lines: an item starts at a bullet, after a blank line, or after a line ending a sentence."""
    out, cur = [], ''
    for l in lines:
        s = l.strip()
        if not s:
            if cur: out.append(cur); cur = ''
            continue
        bullet = s[0] in BULLETS
        s = s.lstrip(BULLETS).strip()
        header = re.match(r'^(victory\b\s*[-:–—]?\s*\d*\s*(banners?)?|special rules?:?|battle notes|historical background|history details|\d+\s+(command|dragon|h&f|honou?r)[^.]*|move[sd]? first.*|.{0,55}\barmy\b[^.]*)\s*$', cur, re.I)
        if bullet or not cur or header or re.search(r'[.!?:]\s*$', cur) or re.match(r'^(victory|special rules?|battle notes|historical background|history details)\b', s, re.I) \
           or re.match(r'^\d+\s+(command|dragon|h&f|honou?r)', s, re.I) or re.match(r'^move[sd]? first', s, re.I) or re.search(r'\barmy\b', s, re.I) and len(s) < 60:
            if cur: out.append(cur)
            cur = s
        else:
            cur += ' ' + s
    if cur: out.append(cur)
    return out

def parse_notes(raw, red, blue):
    """armies: list of dicts {header, cards, dragons, honor, first}; victory: banners + items; rules: items."""
    armies, cur = [], None
    banners, victory, rules = None, [], []
    section = None
    for b in items(raw.split('\n')):
        m = re.match(r'^victory\b\s*[-:–—]?\s*(\d+)?\s*(banners?)?\s*$', b, re.I)
        if m:
            section = 'victory'; cur = None
            if m.group(1): banners = int(m.group(1))
            continue
        if re.match(r'^special rules?\b', b, re.I):
            section = 'rules'; cur = None
            rest = re.sub(r'^special rules?\s*:?\s*', '', b, flags=re.I)
            if rest and not re.match(r'^none\.?$', rest, re.I): rules.append(rest)
            continue
        if re.match(r'^(battle notes|historical background|history details)', b, re.I):
            section = 'notes' if b.lower().startswith('battle') else None; cur = None
            continue
        if re.match(r'^sou?u?rce\s*:', b, re.I): section = None; continue
        mc = re.match(r'^(\d+)\s+command cards?', b, re.I)
        md = re.match(r'^(\d+)\s+dragon cards?', b, re.I)
        mh = re.match(r'^(\d+)\s+(h\s*&\s*f|honou?r\s*(&|and)\s*fortune)', b, re.I)
        mf = re.match(r'^move[sd]? first', b, re.I)
        if (mc or md or mh or mf) and cur is not None:
            if mc: cur['cards'] = int(mc.group(1))
            if md: cur['dragons'] = int(md.group(1))
            if mh: cur['honor'] = int(mh.group(1))
            if mf: cur['first'] = True
            continue
        if section == 'victory':
            if banners is None:
                mb = re.match(r'^(\d+)\s+banners?', b, re.I)
                if mb: banners = int(mb.group(1)); continue
            victory.append(b); continue
        if section == 'rules':
            if not re.match(r'^none\.?$', b, re.I): rules.append(b)
            continue
        if re.search(r'\barmy\b', b, re.I) and len(b) < 60:
            cur = {'header': b, 'cards': None, 'dragons': None, 'honor': None, 'first': False}
            armies.append(cur)
            continue
        cur = None
    return armies, banners, victory, rules

def army_side(header, red, blue, index):
    h = norm(header)
    if 'red' in h and 'blue' not in h: return 'TOP'
    if 'blue' in h and 'red' not in h: return 'BOTTOM'
    r, bl = norm(red), norm(blue)
    if r and r in h and not (bl and bl in h): return 'TOP'
    if bl and bl in h and not (r and r in h): return 'BOTTOM'
    # partial match on the first word of each side name
    rw, bw = norm(red.split('-')[0].split(' ')[0]), norm(blue.split('-')[0].split(' ')[0])
    if rw and rw in h and not (bw and bw in h): return 'TOP'
    if bw and bw in h and not (rw and rw in h): return 'BOTTOM'
    return None

# ------------------------------------------------------------------ special rules the engine knows

KNOWN_VICTORY = [
    re.compile(r'^1 victory banner for each unit or leader eliminated\.?$', re.I),
    re.compile(r'command tent', re.I),   # the standard tent text (checked below for a different banner value)
    re.compile(r'permanent victory banners?\.?\s*when your command tent is removed', re.I),
]

def encode_rules(rules, victory, out, todo, opts):
    keep = []
    for r in rules:
        rl = r.lower()
        if re.search(r'impassable except at( the)? (river )?fords?', rl) or re.search(r'rivers? (is|are) impassable', rl):
            keep.append(r); continue   # rivers are impassable except at fords and bridges anyway
        if re.search(r'fence.*(considered|are) pall?isades?', rl):
            opts.add('PALISADES'); keep.append(r); continue
        if re.search(r'fences?.*(are|considered) fences?', rl):
            keep.append(r); continue
        if re.search(r'fords? (do|does) not have any (movement|battle|combat)', rl):
            opts.add('SHALLOW_FORDS'); keep.append(r); continue
        if re.search(r'all hill hexes are impassable', rl):
            opts.add('IMPASSABLE_HILLS'); keep.append(r); continue
        if re.search(r'remove the ninja assassin', rl):
            opts.add('NO_NINJA_ASSASSIN'); keep.append(r); continue
        if re.search(r'\b(stream|river)\b.*\bis fordable\b|\bfordable\b', rl) and 'not fordable' not in rl:
            opts.add('FORDABLE_RIVERS'); keep.append(r); continue
        keep.append(r); todo.append('special rule: ' + r)
    for v in victory:
        vl = v.lower()
        if KNOWN_VICTORY[0].match(v) or re.match(r'^1 victory banner for each unit or l?eader eliminated\.?$', v, re.I) or re.match(r'^\(?no special victory conditions\.?\)?$', v, re.I): continue
        m2 = re.match(r'^1 victory banner for each unit and (\d+) victory banners for each leader eliminated\.?$', v, re.I)
        if m2: out.append('leaderbanners: %s' % m2.group(1)); continue
        if re.match(r'^see command tent rules\.?$', v, re.I): continue
        if 'command tent' in vl or 'camp' in vl or 'permanent victory banner' in vl and 'command' in vl:
            m = re.search(r'worth\s+(\d+)', vl)
            if m and int(m.group(1)) != 3: out.append('tentbanners: %s' % m.group(1))
            continue
        if re.match(r'^(you must discard|selected at random|one of your command cards|hex is removed|3 permanent)', vl): continue
        todo.append('victory: ' + v)
    return keep

# ------------------------------------------------------------------ one scenario

FILES = {}

def title_case(n):
    small = {'of', 'the', 'and', 'against', 'near', 'at', 'in', 'on'}
    out = []
    for i, w in enumerate(n.split(' ')):
        lw = w.lower()
        if w.isupper() and len(w) > 1 and not re.match(r'^\(?[IVX]+\)?$', w): w = lw.capitalize() if not (i and lw in small) else lw
        out.append(w)
    return ' '.join(out)

def side_name(n):
    if n.upper() in ('RED', 'BLUE'): return None
    return ' '.join(w if w in ('&',) else '-'.join(x.capitalize() for x in w.split('-')) for w in n.split(' '))

def convert(dec, code):
    text = open(os.path.join(dec, code + '.txt'), encoding='utf-8').read()
    pieces = [json.loads(l) for l in open(os.path.join(dec, code + '.jsonl'), encoding='utf-8')]
    P = props(text)
    red, blue = clean(P.get('RedSide', 'Red')), clean(P.get('BlueSide', 'Blue'))
    red, blue = side_name(red) or 'Red', side_name(blue) or 'Blue'
    raw_notes = notes_text(text)
    title = raw_notes.split('\n')[0].strip()
    m = re.match(r'^(G\d+|MY\d+|MM\d+)\s+(.*)$', title)
    name_line = m.group(2) if m else title
    # name and date: "FOURTH KAWANAKAJIMA 1561 AD (Phase 3 - ...)" -> name / date
    dm = re.search(r'\b(c\s?\d{4}|\d{4})\s*(AD)?\b', name_line)
    date = ''
    name = name_line
    if dm:
        date = dm.group(1).replace('c', 'c. ').replace('  ', ' ') + (' AD' if dm.group(2) else '')
        name = (name_line[:dm.start()] + name_line[dm.end():]).strip()
        name = re.sub(r'\s+', ' ', name).strip(' -')
    fn = FILES.get(code)
    if fn:   # the module's own title: "G02 Arita Castle 1517 AD (Phase 1- Takeda Vanguard)"
        t2 = fn[len(code):].strip()
        dm = re.search(r'\b(c\s?\d{4}|\d{4})\s*(AD)?\b', t2)
        date = ''
        if dm:
            date = dm.group(1).replace('c', 'c. ').replace('  ', ' ') + (' AD' if dm.group(2) else '')
            t2 = (t2[:dm.start()] + t2[dm.end():])
        name = title_case(re.sub(r'\s+', ' ', t2).strip(' -'))
    name = re.sub(r'\(\s*', '(', re.sub(r'\s*\)', ')', name)).replace('- ', ' - ').replace('  ', ' ')
    units, leaders, terrain, tiles, labels, todo, warn = [], [], OrderedDict(), [], [], [], []
    for pc in pieces:
        t = pc['traits']; typ, st = t[-1]
        if not typ.startswith('piece;'): continue
        f = st.split(';')
        if f[0] != 'Main Map': continue
        x, y = int(f[1]), int(f[2])
        if x >= 1850: continue
        nm = typ.split(';')[-1]; img = typ.split(';')[3]
        tp = mark(t, 'Type')
        if tp not in ('unit', 'leader', 'terrain'): continue
        c, r, d = nearest_hex(x, y)
        if d > 45:
            warn.append('%s off the hex grid at %d,%d' % (nm, x, y)); continue
        side = 'TOP' if mark(t, 'side') == 'Red' else 'BOTTOM'
        if tp == 'unit':
            k = UNITS.get(nm)
            if not k: todo.append('unknown unit %s at %d,%d' % (nm, c, r)); continue
            _, fig = trait(t, 'PROP;Figures;')
            blocks = int(fig) if fig and fig.isdigit() else NORMAL_BLOCKS
            units.append((side, k, c, r, blocks, img))
        elif tp == 'leader':
            k = LEADERS.get(nm)
            _, ln = trait(t, 'label;57382,0,promptLabel')
            leaders.append((side, k, c, r, (ln or '').strip(), img))
        else:
            k = TERRAIN.get(nm)
            if not k:
                if nm == 'Red Objective': labels.append((c, r, 'objective')); todo.append('objective marker at %d,%d (see victory conditions)' % (c, r))
                else: todo.append('unknown terrain %s at %d,%d' % (nm, c, r))
                continue
            _, rot = trait(t, 'rotate;')
            k6 = int(rot) if rot and rot.lstrip('-').isdigit() else 0
            if (c, r) in terrain and terrain[(c, r)] != k:
                # two tiles in one hex: keep the more restrictive one (a river under a bridge/ford is replaced by it)
                order = ['RIVER', 'FORD', 'BRIDGE']
                if terrain[(c, r)] in order and k in order: k = max(terrain[(c, r)], k, key=order.index)
                else: warn.append('two terrains at %d,%d: %s and %s' % (c, r, terrain[(c, r)], k))
            terrain[(c, r)] = k
            tiles = [tt for tt in tiles if not (tt[0] == c and tt[1] == r and tt[4] in ('RIVER',) and k in ('FORD', 'BRIDGE'))]
            tiles.append((c, r, img, k6, k))
    # notes
    armies, banners, victory, rules = parse_notes(raw_notes, red, blue)
    armies = [a for a in armies if a['cards'] is not None or a['dragons'] is not None or a['honor'] is not None]
    sides = {}
    for i, a in enumerate(armies[:2]):
        s = army_side(a['header'], red, blue, i)
        if s and s not in sides: sides[s] = a
    if len(sides) < 2 and len(armies) >= 2:
        warn.append('battle notes: armies matched by order (first listed = top): %s / %s' % (armies[0]['header'], armies[1]['header']))
        sides = {'TOP': armies[0], 'BOTTOM': armies[1]}
    if red == 'Red' and blue == 'Blue' and len(armies) >= 2 and len(sides) == 2 and code != 'G01':
        def hn(h): return re.sub(r'\s*(samurai\s+)?army.*$', '', h, flags=re.I).strip()
        red, blue = hn(sides['TOP']['header']) or red, hn(sides['BOTTOM']['header']) or blue
    for s in ('TOP', 'BOTTOM'):
        a = sides.get(s)
        if a is None: todo.append('battle notes: no army found for %s' % s); continue
        for f in ('cards', 'dragons', 'honor'):
            if a[f] is None: todo.append('battle notes: %s %s missing' % (s, f))
    if banners is None: todo.append('battle notes: victory banners missing'); banners = 6
    opts = set()
    out_lines = []
    rules_kept = encode_rules(rules, victory, out_lines, todo, opts)
    if 'PALISADES' in opts:
        for k, v in list(terrain.items()):
            if v == 'FENCE': terrain[k] = 'PALISADE'
    elif any(v == 'FENCE' for v in terrain.values()):
        if not any(re.search(r'\bfences?\b', r, re.I) for r in rules_kept):
            warn.append('fence/palisade tiles: no rule names them; treated as fences')
    if 'FORDABLE_RIVERS' in opts:
        for k, v in list(terrain.items()):
            if v == 'RIVER': terrain[k] = 'FORD'
            elif v == 'FORD': terrain[k] = 'CLEAR'   # a ford in a fordable stream: no restrictions
    # command tents: the side whose Army Commander/Bodyguard stands on it, else the nearer baseline
    tents = {}
    for (c, r), k in terrain.items():
        if k != 'TENT': continue
        owner = None
        for u in units:
            if u[1] == 'BG' and (u[2], u[3]) == (c, r): owner = u[0]
        for l in leaders:
            if l[1] == 'COMMANDER' and (l[2], l[3]) == (c, r): owner = l[0]
        if owner is None: owner = 'TOP' if r <= ROWS // 2 else 'BOTTOM'
        if owner in tents: warn.append('two command tents for %s' % owner)
        tents[owner] = (c, r)
    # output
    first = 'TOP' if sides.get('TOP', {}).get('first') else 'BOTTOM' if sides.get('BOTTOM', {}).get('first') else None
    if first is None: todo.append('battle notes: no side moves first'); first = 'TOP'
    coll = 'GMT Base Game' if code.startswith('G') else 'Minakami Yuki (community)' if code.startswith('MY') else 'Community'
    L = ['code: ' + code, 'collection: ' + coll, 'name: ' + name]
    if date: L.append('date: ' + date)
    if not code.startswith('G'): L.append('official: no')
    L.append('board: %d %d' % (COLS, ROWS))
    for s, nm in (('TOP', red), ('BOTTOM', blue)):
        a = sides.get(s, {})
        L.append('side: %s %s cards=%d dragons=%d honor=%d%s colour=%s' % (s, nm.replace(' ', '_'), a.get('cards') or 5, a.get('dragons') or 3,
                 a.get('honor') if a.get('honor') is not None else 5, ' first' if first == s else '', 'red' if s == 'TOP' else 'blue'))
    L.append('banners: %d' % banners)
    L += out_lines
    if opts: L.append('option: ' + ' '.join(sorted(opts)))
    for s, (c, r) in tents.items(): L.append('tent: %s %d,%d' % (s, c, r))
    by = {}
    for (c, r), k in terrain.items():
        if k in ('CLEAR', 'TENT'): continue
        by.setdefault(k, []).append('%d,%d' % (c, r))
    for k, hs in by.items(): L.append('terrain: %s %s' % (k, ' '.join(hs)))
    for c, r, img, k6, k in tiles: L.append('tile: %d,%d %s %d' % (c, r, img.replace(' ', '_'), k6))
    for s, k, c, r, b, img in units: L.append('unit: %s %s %d,%d%s art=%s' % (s, k, c, r, '' if b == NORMAL_BLOCKS else ' blocks=%d' % b, img.replace(' ', '_')))
    for s, k, c, r, ln, img in leaders: L.append('leader: %s %s %d,%d%s art=%s' % (s, k, c, r, ' name=' + ln.replace(' ', '_') if ln else '', img.replace(' ', '_')))
    for r in rules_kept: L.append('rule: ' + clean(r))
    for t in todo: L.append('# TODO ' + t)
    for w in warn: L.append('# WARN ' + w)
    notes = raw_notes.split('\n', 1)[1].strip() if '\n' in raw_notes else ''
    return L, notes, dict(code=code, collection=coll, name=name, date=date, top=red, bottom=blue, banners=banners,
                          ut=sum(1 for u in units if u[0] == 'TOP'), ub=sum(1 for u in units if u[0] == 'BOTTOM'),
                          todo=len(todo), warn='; '.join(warn))

def main():
    dec, out = sys.argv[1], sys.argv[2]
    if len(sys.argv) > 3:
        for f in os.listdir(sys.argv[3]):
            if f.endswith('.vsav') and not f.startswith('._'): FILES[f.split(' ')[0]] = f[:-5]
    os.makedirs(out, exist_ok=True)
    codes = sorted(f[:-6] for f in os.listdir(dec) if f.endswith('.jsonl') and not f.startswith('._'))
    cat = ['code\tcollection\tname\tdate\ttop\tbottom\tbanners\tunits_top\tunits_bottom\ttodo\tskipped\twarnings']
    for code in codes:
        L, notes, row = convert(dec, code)
        open(os.path.join(out, code + '.txt'), 'w', encoding='utf-8').write('\n'.join(L) + '\n')
        open(os.path.join(out, code + '.notes.txt'), 'w', encoding='utf-8').write(notes + '\n')
        cat.append('\t'.join(str(row[k]) for k in ('code', 'collection', 'name', 'date', 'top', 'bottom', 'banners', 'ut', 'ub', 'todo')) + '\t\t' + row['warn'])
        print(code, row['name'], '|', row['top'], 'v', row['bottom'], '| todo', row['todo'], '|', row['warn'])
    open(os.path.join(out, 'catalogue.tsv'), 'w', encoding='utf-8').write('\n'.join(cat) + '\n')

if __name__ == '__main__':
    main()
