# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
"""The battle films' opening music and ending sound for Samurai Battles, played on real recorded instruments, all CC0 1.0
(no rights reserved, so a film can go on YouTube):
  - VCSL (Versilian Community Sample Library, github.com/sgossner/VCSL): dan tranh (the Vietnamese zither of the koto's
    family) for the koto, the large bass drum for the o-daiko, the frame drum for the shime-daiko, claves for the
    hyoshigi, gongs for the temple gong (the tenor recorder stands in for the shakuhachi without --jp);
  - Japanese recordings (--jp; private art-gmt branch music-sources-ccsb, folder cc-samurai-battles/music-sources, list
    in its SOURCES.txt): the shakuhachi's A4 (Wikimedia Commons, CC0) retuned for every note, a Buddhist rin bowl bell and
    a deep temple gong (both Wikimedia Commons, public domain). "Shika no Tone" is not used (its US status is unsure),
    nor any tune from "Iwashimizu";
  - VSCO-2 CE (github.com/sgossner/VSCO-2-CE): the French horn, bent at the end of each call, for the horagai (conch).
Tunes: "Sakura Sakura" (an anonymous Edo-period folk melody, printed in 1888 in the koto primer of the Tokyo Music
School: public domain), and new pieces in the manner of the battle drums (jin-daiko) and conch calls by which the
armies of the Sengoku period were signalled, and of the koto's danmono.

  python3 -I tools/make_film_music.py <VCSL folder> <VSCO-2-CE folder> <out> [piece ...]
      writes <out>/film_intro_<piece>.wav for every piece (or those named) and <out>/film_end.wav

Method as CCN UE's tools/make_film_music.py (core docs/period-sounds.md). Mono, 16-bit, 44.1 kHz; an intro lasts as long
as the film's opening titles (18 s) and fades over the last INTRO_FADE seconds.
"""
import os, re, sys, wave, subprocess, glob
import numpy as np

SR = 44100
INTRO_S, INTRO_FADE = 18.0, 3.0
rng = np.random.default_rng(1575)
VCSL = VSCO = None
USED = set()
_cache, _levels = {}, {}


def load(path):
    if path in _cache: return _cache[path]
    USED.add(path)
    raw = subprocess.run(['ffmpeg', '-v', 'error', '-i', path, '-ac', '1', '-ar', str(SR), '-f', 'f32le', '-'], capture_output=True, check=True).stdout
    x = np.frombuffer(raw, dtype='<f4').astype(np.float64); _cache[path] = x; return x


def level(x):
    n = int(0.5 * SR)
    if len(x) <= n: return float(np.sqrt(np.mean(x ** 2))) + 1e-9
    e = np.convolve(x ** 2, np.ones(2048) / 2048, 'valid'); i = int(np.argmax(e))
    a = max(0, min(len(x) - n, i - n // 4)); return float(np.sqrt(np.mean(x[a:a + n] ** 2))) + 1e-9


def evened(path, loud):
    x = load(path)
    if path not in _levels: _levels[path] = level(x)
    return x * (0.1 * (0.35 + 0.65 * loud)) / _levels[path]


NOTE = {'C': 0, 'D': 2, 'E': 4, 'F': 5, 'G': 7, 'A': 9, 'B': 11}
def midi_of(name):
    m = re.match(r'([A-Ga-g])([#b]?)(-?\d)$', name)
    k = NOTE[m.group(1).upper()] + (1 if m.group(2) == '#' else -1 if m.group(2) == 'b' else 0)
    return k + 12 * (int(m.group(3)) + 1)
def hz(m): return 440.0 * 2 ** ((m - 69) / 12)
def note(name): return hz(midi_of(name))


def f0(x, fmin=35, fmax=2200):
    a = int(0.15 * SR); seg = x[a:a + int(0.5 * SR)]
    if len(seg) < 4096: seg = x[:8192]
    seg = seg - seg.mean(); n = len(seg)
    N = 1 << (2 * n - 1).bit_length(); F = np.fft.rfft(seg, N); ac = np.fft.irfft(F * np.conj(F))[:n]
    lo, hi = int(SR / fmax), min(n - 1, int(SR / fmin))
    return SR / (lo + int(np.argmax(ac[lo:hi])))


class Instrument:
    """Samples by pitch and loudness; the names' octave is checked against the samples' own pitch."""
    def __init__(self, folder, pattern, layers=None):
        files = sorted(glob.glob(os.path.join(folder, '*.wav')))
        if not files: raise SystemExit('no samples in ' + folder)
        self.s = []
        for p in files:
            b = os.path.basename(p); m = re.search(pattern, b)
            if not m: continue
            v = 1
            if layers:
                for k, name in enumerate(layers):
                    if re.search(name, b): v = k + 1
            else:
                vm = re.search(r'_v(\d+)', b); v = int(vm.group(1)) if vm else 1
            self.s.append((midi_of(m.group(1)), v, p))
        shifts = [round(np.log2(f0(load(p)) / hz(mi))) for mi, v, p in self.s[::max(1, len(self.s) // 6)]]
        self.oct = int(np.median(shifts)) if shifts else 0
        self.layers = sorted({v for _, v, _ in self.s}); self.n = 0

    def play(self, freq, d=None, vel=0.7, rel=0.12, att=0.0, bend=0.0):
        want = 69 + 12 * np.log2(freq / 440.0)
        layer = self.layers[min(len(self.layers) - 1, int(vel * len(self.layers)))]
        cands = [c for c in self.s if c[1] == layer] or self.s
        best = min(cands, key=lambda c: abs(c[0] + 12 * self.oct - want)); self.n += 1
        x = evened(best[2], (self.layers.index(best[1]) + 1) / len(self.layers))
        ratio = freq / hz(best[0] + 12 * self.oct)
        n = len(x) if d is None else min(len(x), int((d + rel) / ratio * SR) + 1)
        if bend:   # a fall in pitch over the note's last third (the conch's breath running out), in semitones
            r = np.full(n, ratio); k = int(n * 2 / 3); r[k:] *= 2 ** (np.linspace(0, bend, n - k) / 12)
            idx = np.cumsum(r) - r[0]; idx = idx[idx < len(x) - 1]
        else:
            idx = np.arange(0, len(x) - 1, ratio)
        x = np.interp(idx, np.arange(len(x)), x)
        if d is not None:
            n = int((d + rel) * SR)
            if len(x) > n: x = x[:n].copy(); r = int(rel * SR); x[-r:] *= np.linspace(1, 0, r) ** 2
        if att > 0: a = min(len(x), int(att * SR)); x = x.copy(); x[:a] *= np.linspace(0, 1, a)
        return x


class Single:
    """One recorded note (the shakuhachi's A4), retuned by resampling to the note wanted; its breath kept."""
    def __init__(self, path, fmin=200, fmax=1500):
        self.p = path; self.f = f0(load(path), fmin, fmax)

    def play(self, freq, d=None, vel=0.7, rel=0.3, att=0.1):
        x = evened(self.p, vel); ratio = freq / self.f
        x = np.interp(np.arange(0, len(x) - 1, ratio), np.arange(len(x)), x)
        if d is not None:
            n = int((d + rel) * SR)
            if len(x) > n: x = x[:n].copy(); r = int(rel * SR); x[-r:] *= np.linspace(1, 0, r) ** 2
        if att > 0: a = min(len(x), int(att * SR)); x = x.copy(); x[:a] *= np.linspace(0, 1, a)
        return x


def struck(path, g=1.0, thresh=0.25):
    """A single struck sound cut from a longer recording: from just before its strike, faded out at the end."""
    x = load(path); e = np.sqrt(np.convolve(x ** 2, np.ones(441) / 441, 'same'))
    i = max(0, int(np.argmax(e > thresh * e.max())) - int(0.01 * SR)); x = x[i:].copy()
    r = int(0.5 * SR); x[-r:] *= np.linspace(1, 0, r)
    if path not in _levels: _levels[path] = level(x)
    return x * 0.1 / _levels[path] * g


class Hits:
    def __init__(self, files, g=1.0):
        files = sorted(files)
        if not files: raise SystemExit('no samples')
        self.by = {}
        for p in files:
            b = os.path.basename(p).lower(); k = 5
            for name, v in (('_pp', 1), ('_mp', 3), ('_mf', 5), ('_fff', 9), ('_ff', 8), ('_f', 7), ('_v1', 2), ('_v2', 5), ('_v3', 8)):
                if name + '_' in b or name + '.' in b or name + '1' in b or name + '2' in b: k = v; break
            self.by.setdefault(k, []).append(p)
        self.keys = sorted(self.by); self.n = 0; self.g = g

    def hit(self, vel=0.7):
        k = self.keys[min(len(self.keys) - 1, int(vel * len(self.keys)))]
        ps = self.by[k]; self.n += 1
        return evened(ps[self.n % len(ps)], (self.keys.index(k) + 1) / len(self.keys)) * self.g


JP = None   # the Japanese recordings (art-gmt cc-samurai-battles/music-sources), if given
RIN = BELL = None


def setup():
    global KOTO, KOTO_GLISS, FLUTE, CONCH, ODAIKO, ODAIKO_ROLL, SHIME, HYO, GONG, RIN, BELL
    z = os.path.join(VCSL, 'Chordophones/Zithers/Dan Tranh')
    KOTO = Instrument(os.path.join(z, 'Normal'), r'^([A-Ga-g][#b]?\d)_', layers=['_mf_', '_f_', '_ff_'])
    KOTO_GLISS = sorted(glob.glob(os.path.join(z, 'Gliss/Gliss_Dwn_Med_*.wav')))
    sh = JP and os.path.join(JP, 'Shakuhachi-flute-440Hz.ogg')
    FLUTE = Single(sh) if sh and os.path.exists(sh) else Instrument(os.path.join(VCSL, 'Aerophones/Edge-blown Aerophones/Baroque Tenor Recorder/Sustain'), r'_Sus_([A-G][#b]?\d)_')
    if JP and os.path.exists(os.path.join(JP, 'Singing bowl.wav')): RIN = struck(os.path.join(JP, 'Singing bowl.wav'), 0.8)
    if JP and os.path.exists(os.path.join(JP, 'Gong or bell vibrant.ogg')): BELL = struck(os.path.join(JP, 'Gong or bell vibrant.ogg'), 1.2)
    CONCH = Instrument(os.path.join(VSCO, 'Brass/F Horn/sus'), r'_sus_([A-G][#b]?\d)_')
    m = os.path.join(VCSL, 'Membranophones/Struck Membranophones')
    ODAIKO = Hits(glob.glob(os.path.join(m, 'Bass Drum 2/bassdrum_hit_*.wav')), 1.9)
    ODAIKO_ROLL = Hits(glob.glob(os.path.join(m, 'Bass Drum 2/bassdrum_roll_f*.wav')), 1.2)
    SHIME = Hits(glob.glob(os.path.join(m, 'Frame Drum/*Hit*.wav')) or glob.glob(os.path.join(m, 'Frame Drum/*.wav')), 1.1)
    HYO = Hits(glob.glob(os.path.join(VCSL, 'Idiophones/Struck Idiophones/Claves/*.wav')), 0.8)
    GONG = Hits(glob.glob(os.path.join(VCSL, 'Idiophones/Struck Idiophones/Gong 1/gong_[fmp]*.wav')), 1.0)


def put(mix, x, at, g=1.0):
    i = int(at * SR)
    if i >= len(mix): return
    if i < 0: x = x[-i:]; i = 0
    j = min(len(mix), i + len(x)); mix[i:j] += x[:j - i] * g


def pluck(m, nm, at, vel=0.7, g=1.0, d=None):
    put(m, KOTO.play(note(nm), d, vel), at + abs(rng.normal(0, 0.004)), g)


def koto_line(m, seq, at, beat, vel=0.7, g=1.0, octave=False):
    """seq: (note, beats); '-' a rest; 'a+b' plucked together; a note held a beat or more rings on."""
    for nm, b in seq:
        if nm != '-':
            for k, one in enumerate(nm.split('+')):
                pluck(m, one, at + 0.018 * k, vel, g)
                if octave: pluck(m, one[:-1] + str(int(one[-1]) - 1), at + 0.01, vel * 0.7, g * 0.5)
        at += b * beat
    return at


def flute(m, nm, at, d, vel=0.6, g=1.0):
    x = FLUTE.play(note(nm), d, vel, rel=0.35, att=0.12)
    t = np.arange(len(x)) / SR; x = x * (1 + 0.06 * np.sin(2 * np.pi * 5.0 * t) * np.clip(t / 0.8 - 0.3, 0, 1))   # a late, slow vibrato
    put(m, x, at, g)


def conch(m, nm, at, d, vel=0.8, g=1.0):
    put(m, CONCH.play(note(nm), d, vel, rel=0.25, att=0.06, bend=-1.6), at, g)


def don(m, at, vel=0.8, g=1.0): put(m, ODAIKO.hit(vel), at + rng.normal(0, 0.004), g)
def ka(m, at, vel=0.6, g=1.0): put(m, SHIME.hit(vel), at + rng.normal(0, 0.003), g)
def clap(m, at, vel=0.7, g=1.0): put(m, HYO.hit(vel), at, g)
def gong(m, at, vel=0.7, g=1.0): put(m, GONG.hit(vel), at, g)
def rin(m, at, g=1.0):
    if RIN is not None: put(m, RIN, at, g)
    else: gong(m, at, 0.45, g * 0.7)
def bell(m, at, g=1.0):
    if BELL is not None: put(m, BELL, at, g)
    else: gong(m, at, 0.8, g * 0.9)


def roll(m, at, d, vel=0.7, g=1.0):
    x = ODAIKO_ROLL.hit(vel).copy(); n = int(d * SR)
    if len(x) < n: x = np.concatenate([x, x[::-1]])[:n]
    x = x[:n] * np.linspace(0.4, 1.0, n) ** 1.3; r = min(n, int(0.08 * SR)); x[-r:] *= np.linspace(1, 0, r)
    put(m, x, at, g)


def reverb(x, secs=2.2, mix=0.25):
    n = int(secs * SR); t = np.arange(n) / SR
    ir = rng.standard_normal(n) * np.exp(-6.9 * t / secs)
    F = np.fft.rfft(ir); f = np.fft.rfftfreq(n, 1 / SR); F *= 1 / (1 + (f / 4500) ** 2); ir = np.fft.irfft(F, n)
    ir[:int(0.015 * SR)] = 0; ir /= np.sqrt(np.sum(ir ** 2))
    N = 1 << (len(x) + n - 1).bit_length()
    wet = np.fft.irfft(np.fft.rfft(x, N) * np.fft.rfft(ir, N), N)[:len(x)]
    return x * (1 - mix) + wet * mix * 0.9


def finish(m, fade=INTRO_FADE, rv=(2.2, 0.25)):
    m = reverb(m, *rv); n = int(fade * SR); m[-n:] *= np.linspace(1, 0, n) ** 1.5
    return m / (np.max(np.abs(m)) + 1e-9) * 0.89


def blank(d=INTRO_S): return np.zeros(int(d * SR))


# ---------------------------------------------------------------- the pieces (miyako-bushi on E: E F A B C)
SAKURA = [('A4', 1), ('A4', 1), ('B4', 2), ('A4', 1), ('A4', 1), ('B4', 2),
          ('A4', 1), ('B4', 1), ('C5', 1), ('B4', 1), ('A4', 1), ('B4', .5), ('A4', .5), ('F4', 2),
          ('E4', 1), ('C4', 1), ('E4', 1), ('F4', 1), ('E4', 1), ('E4', .5), ('C4', .5), ('B3', 2),
          ('E4', 1), ('F4', 1), ('B4', .5), ('A4', .5), ('F4', 1), ('E4', 4)]


def sakura(D=INTRO_S):
    """Sakura Sakura on the koto, the low strings under it, a temple gong to begin and the shime-daiko softly."""
    m = blank(D); beat = 0.5; t0 = 0.9
    rin(m, 0.0, 0.9)
    koto_line(m, SAKURA, t0, beat, 0.75, 1.0)
    for k, nm in enumerate(['E3', 'A3', 'E3', 'B2', 'E3', 'E3', 'A2']):   # the koto's low drone, one a bar
        pluck(m, nm, t0 + 4 * beat * k, 0.55, 0.55)
    for b in range(0, 28, 4): ka(m, t0 + b * beat, 0.35, 0.35)
    don(m, t0 + 24 * beat, 0.5, 0.6); rin(m, t0 + 24 * beat, 0.6)
    return finish(m)


def jindaiko(D=INTRO_S):
    """The camp's battle drums: the hyoshigi's call, the conch sounding the advance twice, then the o-daiko's beat with
    the shime-daiko driving between, quickening to a roll and the final strokes."""
    m = blank(D)
    for k, at in enumerate([0.0, 0.5, 0.85, 1.1, 1.28, 1.42, 1.53]): clap(m, at, 0.5 + 0.05 * k, 0.8)
    conch(m, 'D3', 1.9, 2.0, 0.85, 1.0); conch(m, 'D3', 4.3, 1.2, 0.8, 0.9); conch(m, 'G3', 5.6, 2.2, 0.9, 1.0)
    t = 2.0; beat = 0.42
    for b in range(28):
        at = t + b * beat
        if b % 4 in (0, 3) or b >= 20: don(m, at, 0.6 + 0.4 * b / 28, 1.0)
        ka(m, at + beat / 2, 0.45 + 0.3 * b / 28, 0.6)
        if b >= 16: ka(m, at + beat / 4, 0.4, 0.4); ka(m, at + 3 * beat / 4, 0.4, 0.4)
    roll(m, t + 28 * beat, 1.6, 0.8, 1.0)
    don(m, t + 28 * beat + 1.6, 1.0, 1.3); don(m, t + 28 * beat + 2.1, 1.0, 1.3)
    return finish(m, rv=(1.8, 0.2))


def danmono(D=INTRO_S):
    """A slow koto prelude in the manner of the danmono (new), the shakuhachi's long notes over it, a gong at the close."""
    m = blank(D); beat = 0.6
    line = [('E4', 1), ('F4', .5), ('A4', 1.5), ('B4', 1), ('C5', 1), ('B4', .5), ('A4', .5), ('F4', 2),
            ('A4', 1), ('B4', 1), ('E5', 1.5), ('C5', .5), ('B4', 1), ('A4', 1), ('F4', 1), ('E4', 3)]
    sweep = KOTO_GLISS[0] if KOTO_GLISS else None
    if sweep: put(m, evened(sweep, 0.6), 0.0, 0.8)
    koto_line(m, line, 1.2, beat, 0.7, 1.0)
    for k, nm in enumerate(['E3', 'A2', 'E3', 'B2', 'E3']): pluck(m, nm, 1.2 + 4 * beat * k, 0.5, 0.5)
    flute(m, 'B4', 2.4, 2.6, 0.55, 0.7); flute(m, 'A4', 5.4, 1.6, 0.55, 0.7); flute(m, 'C5', 7.2, 1.4, 0.55, 0.65); flute(m, 'B4', 8.8, 3.0, 0.55, 0.7)
    bell(m, 1.2 + 16 * beat, 0.6)
    return finish(m, rv=(2.6, 0.3))


def ending(D=5.0):
    """The battle's end: an o-daiko roll swelling, two great strokes, the conch's long falling call, the gong."""
    m = blank(D)
    roll(m, 0, 1.2, 0.8)
    don(m, 1.2, 1.0, 1.3); don(m, 1.55, 1.0, 1.3)
    conch(m, 'A2', 1.6, 2.6, 0.9, 1.0); bell(m, 1.55, 0.9)
    return finish(m, fade=1.0, rv=(2.6, 0.3))


PIECES = [('sakura', sakura), ('jindaiko', jindaiko), ('danmono', danmono)]


def write(path, x):
    v = (np.clip(x, -1, 1) * 32767).astype('<i2')
    with wave.open(path, 'wb') as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR); w.writeframes(v.tobytes())


if __name__ == '__main__':
    keep = '--keep' in sys.argv; args = [a for a in sys.argv[1:] if a != '--keep']
    if len(args) < 3: raise SystemExit(__doc__)
    if '--jp' in args: i = args.index('--jp'); JP = args[i + 1]; del args[i:i + 2]
    VCSL, VSCO, out, only = args[0], args[1], args[2], args[3:]
    os.makedirs(out, exist_ok=True); setup()
    for name, fn in PIECES + [('end', ending)]:
        if only and name not in only: continue
        p = os.path.join(out, ('film_intro_' if name != 'end' else 'film_') + name + '.wav')
        write(p, fn()); print('wrote', p)
    if keep:
        for p in sorted(USED): print('USED', p)
