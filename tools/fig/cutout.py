# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
"""Figure cut-outs for the CCA UE "figures" view.

Input: a CCA block sticker (a 3D block: coloured frame and sides, a sky-and-sand
picture, a weight symbol in the picture's top-right corner).
Output: the figures alone on a transparent background, upscaled 4x with
Real-ESRGAN (anime model) so they stay crisp when drawn larger than a block.

The block art the module draws for blocks is never changed: fig_<art>.png is a
new, separate file.

python3 -I tools/fig/cutout.py <art dir> <out dir> [names...]
"""
import sys, os
import numpy as np
from PIL import Image, ImageFilter
from scipy import ndimage as ndi

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import esrgan

BAND = 14   # pixels at 4x
SYM_RIM = 10   # the symbol's rim at 4x


def _hsv(a):
    r, g, b = a[..., 0] / 255., a[..., 1] / 255., a[..., 2] / 255.
    mx = np.maximum(np.maximum(r, g), b); mn = np.minimum(np.minimum(r, g), b)
    return mx, (mx - mn) / np.maximum(mx, 1e-6)


def bg_like(a):
    """Sky (light blue to pale) or sand (pale yellow) colours."""
    r, g, b = [a[..., i].astype(int) for i in range(3)]
    v, s = _hsv(a)
    sky = (b >= r - 5) & (b > 140) & (g > 120)
    sand = (r > 180) & (g > 150) & (r >= g - 20) & (g >= b) & (r - b > 15) & (r - b < 200)
    pale = (v > 0.85) & (s < 0.25) & (b > 170)
    return sky | sand | pale


def picture_rect(a):
    m = bg_like(a)
    h, w = m.shape
    rows = np.where(m.mean(1) > 0.35)[0]; cols = np.where(m.mean(0) > 0.35)[0]
    y0, y1 = rows.min(), rows.max(); x0, x1 = cols.min(), cols.max()
    # the picture is the largest run; trim to where both directions agree
    return x0, y0, x1, y1


def cutout(path):
    im = Image.open(path).convert('RGBA')
    src = np.array(im)
    alpha_src = src[..., 3]
    up = esrgan.up4(src[..., :3])
    A = np.array(Image.fromarray(alpha_src).resize((up.shape[1], up.shape[0]), Image.BILINEAR))
    a = up.astype(int)
    h, w = a.shape[:2]
    from rect import picture_rect_small
    sx0, sy0, sx1, sy1 = picture_rect_small(src)
    x0, y0, x1, y1 = sx0 * 4, sy0 * 4, sx1 * 4 + 3, sy1 * 4 + 3
    inside = np.zeros((h, w), bool); inside[y0:y1 + 1, x0:x1 + 1] = True

    # 1. background inside the picture. The sky and sand change with height but are even across a
    #    row, so model the background colour of each row from the picture's left and right margins.
    #    Background = pixels close to their row's colour, connected to the picture edge (or a
    #    sizeable pocket between legs and under arms). Pale figures differ enough to survive.
    from skimage.filters import sobel, gaussian
    sm = gaussian(up / 255., sigma=1.0, channel_axis=-1)
    grad = sum(sobel(sm[..., i]) for i in range(3))
    likes = bg_like(up)
    pw, ph = x1 - x0, y1 - y0
    m = int(pw * 0.12)
    rowbg = np.full((h, 3), np.nan)
    for y in range(y0, y1 + 1):
        seg = np.concatenate([up[y, x0 + 2:x0 + m], up[y, x1 - m:x1 - 1]])
        ok = np.concatenate([likes[y, x0 + 2:x0 + m] & (grad[y, x0 + 2:x0 + m] < 0.05),
                             likes[y, x1 - m:x1 - 1] & (grad[y, x1 - m:x1 - 1] < 0.05)])
        if ok.sum() >= 4:
            rowbg[y] = np.median(seg[ok], 0)
    ys_ok = np.where(~np.isnan(rowbg[:, 0]))[0]
    for c in range(3):
        rowbg[y0:y1 + 1, c] = np.interp(np.arange(y0, y1 + 1), ys_ok, rowbg[ys_ok, c])
    rowbg[y0:y1 + 1] = ndi.median_filter(rowbg[y0:y1 + 1], size=(9, 1))
    d = np.sqrt(((a - np.nan_to_num(rowbg)[:, None, :]) ** 2).sum(-1))
    # dark outlines and strong edges are barriers: the background may not leak through them
    near_bg = inside & (grad < 0.09) & ((d < 28) | ((d < 44) & likes & (grad < 0.04)))
    lab, n = ndi.label(near_bg)
    idx = np.arange(1, n + 1)
    size = ndi.sum(np.ones_like(lab), lab, idx)
    edge = np.zeros((h, w), bool)
    edge[y0:y0 + 6, x0:x1 + 1] = True; edge[y1 - 5:y1 + 1, x0:x1 + 1] = True
    edge[y0:y1 + 1, x0:x0 + 6] = True; edge[y0:y1 + 1, x1 - 5:x1 + 1] = True
    touch = ndi.maximum(edge, lab, idx) > 0
    tight = ndi.mean(d < 22, lab, idx)
    tight2 = ndi.mean(d < 14, lab, idx)
    lk = ndi.mean(likes, lab, idx)
    isbg = (touch & (size > 30)) | ((size > 250) & (tight > 0.85) & (tight2 > 0.5)) | \
           ((size > 200) & (tight > 0.75) & (tight2 > 0.3) & (lk > 0.95))
    bg = np.isin(lab, idx[isbg])
    # second pass for enclosed pockets (between arm and shield, between legs): compare with the colour
    # of the nearest background pixel already found, which follows the sky/sand change locally
    if bg.any():
        _, (iy, ix) = ndi.distance_transform_edt(~bg, return_indices=True)
        local = a[iy, ix]
        dl = np.sqrt(((a - local) ** 2).sum(-1))
        pk = inside & ~bg & (dl < 24) & (grad < 0.09) & likes
        pl, pn = ndi.label(pk)
        if pn:
            pidx = np.arange(1, pn + 1)
            psz = ndi.sum(np.ones_like(pl), pl, pidx)
            ptight = ndi.mean(dl < 14, pl, pidx)
            bg |= np.isin(pl, pidx[(psz > 150) & (ptight > 0.6)])
    # the stickers' own drop shadows on the sand (we draw our own): sand-hued, darker than the sand,
    # in the lower part of the picture, reached from the background without crossing an outline
    r_, g_, b_ = a[..., 0], a[..., 1], a[..., 2]
    sandish = (r_ >= g_ - 6) & (g_ >= b_ - 6) & (r_ - b_ > 30) & (r_ > 140) & (r_ - b_ < 210)
    low_part = np.zeros((h, w), bool); low_part[y0 + int(ph * 0.55):y1 + 1, x0:x1 + 1] = True
    sh = low_part & sandish & (grad < 0.09) & ~bg
    for _ in range(40):
        grow = ndi.binary_dilation(bg) & sh & ~bg
        if not grow.any(): break
        bg |= grow
    # eat the soft fringe between background and outline
    for _ in range(3):
        ring = ndi.binary_dilation(bg) & ~bg & inside & (d < 36)
        bg |= ring

    # 2. the weight symbol in the top-right corner: components of non-background pixels lying
    #    wholly inside the corner box
    fg = inside & ~bg
    box = np.zeros((h, w), bool)
    box[y0:y0 + int(ph * 0.34), x0 + int(pw * 0.66):x1 + 1] = True
    fl, fn = ndi.label(fg)
    for i in range(1, fn + 1):
        c = fl == i
        if c.sum() and (c & box).sum() / c.sum() > 0.97:
            fg &= ~c
    # symbol merged with a spear or head: remove saturated symbol colours within the box
    r, g, b = a[..., 0], a[..., 1], a[..., 2]
    symcol = ((r > 150) & (g < 90) & (b < 90)) | ((r > 110) & (g < 60) & (b < 75) & (r - g > 60)) | ((g > 90) & (r < 140) & (b < 90) & (g - r > 25)) | \
             ((b > 150) & (r < 120) & (b - r > 70)) | \
             ((g > 70) & (b < 80) & (np.abs(r - g) < 40) & (r < 170) & (g - b > 30))
    sym = ndi.binary_dilation(symcol & box, iterations=6) & box
    sl, sn = ndi.label(symcol & box & ~bg)   # not the sky: a blue sky reads as symbol blue
    if sn:
        # the symbol is the sizeable symbol-coloured patch nearest the corner (right and up); not simply the largest,
        # which on a heavy chariot is the crew's red tunic (Mark, 12 Nov 2026: heavy chariot crews had lost their heads and shoulders)
        best, bscore = None, None
        for k in range(1, sn + 1):
            ys, xs = np.where(sl == k)
            if os.environ.get('CUT_DEBUG') and len(ys) > 60: print('  cand', k, len(ys), xs.min(), xs.max(), ys.min(), ys.max(), round(bg[ys, xs].mean(), 2))
            if len(ys) <= 300: continue
            # the symbol is a compact disc, triangle or square on its own, not the sky (a blue sky reads as symbol
            # blue) nor a long figure part
            bw, bh = xs.max() - xs.min() + 1, ys.max() - ys.min() + 1
            if bg[ys, xs].mean() > 0.5 or not (0.6 < bw / bh < 1.6) or len(ys) / (bw * bh) < 0.35: continue
            score = (xs.mean() - x0) / pw - (ys.mean() - y0) / ph   # right and up
            if bscore is None or score > bscore: best, bscore = (ys, xs), score
            if os.environ.get('CUT_DEBUG'): print('  patch', k, len(ys), xs.min(), xs.max(), ys.min(), ys.max(), round(score, 3), 'box', x0 + int(pw * 0.66), y0, x1, y0 + int(ph * 0.34))
        if best is not None:
            # only the symbol itself goes, with its rim (white or dark ring), never a box round it: a box took the
            # heads and shoulders of figures standing under the corner (Mark, 29 Nov 2026)
            ys, xs = best
            patch = np.zeros((h, w), bool); patch[ys, xs] = True
            patch = ndi.binary_fill_holes(ndi.binary_closing(patch, iterations=3))
            rim = ndi.binary_dilation(patch, iterations=SYM_RIM)
            fg &= ~rim
            # bits left stranded by the rim (the rim's own pale or dark ring pixels) go too
            sl2, sn2 = ndi.label(fg & box)
            for k2 in range(1, sn2 + 1):
                c2 = sl2 == k2
                if c2.sum() < 400 and not (ndi.binary_dilation(c2, iterations=2) & fg & ~box).any(): fg &= ~c2

    # 3. the picture's own border line: rows and columns along the picture edge that are mostly
    #    "figure" are the line. Remove them, except where a figure crosses (figure above and below).
    ph, pw = y1 - y0 + 1, x1 - x0 + 1
    line = np.zeros((h, w), bool)
    for y in list(range(y0, y0 + BAND)) + list(range(y1 - BAND + 1, y1 + 1)):
        edge_d = min(y - y0, y1 - y)
        if fg[y, x0:x1 + 1].mean() > (0.20 if edge_d < 7 else 0.45): line[y, x0:x1 + 1] = True
    for x in list(range(x0, x0 + BAND)) + list(range(x1 - BAND + 1, x1 + 1)):
        edge_d = min(x - x0, x1 - x)
        if fg[y0:y1 + 1, x].mean() > (0.20 if edge_d < 7 else 0.45): line[y0:y1 + 1, x] = True
    crossing = ndi.binary_dilation(fg & ~line, structure=np.ones((9, 1), bool)) & \
               ndi.binary_dilation(fg & ~line, structure=np.ones((1, 9), bool))
    fg = fg & ~(line & ~(crossing & ndi.binary_dilation(fg & ~line & ~ndi.binary_dilation(line, iterations=1), iterations=4)))
    fl, fn = ndi.label(fg)
    if fn:
        sizes = ndi.sum(np.ones_like(fl), fl, range(1, fn + 1))
        fg = np.isin(fl, 1 + np.where(sizes > 150)[0])

    # 4. figures spilling over the frame (elephants, chariots): sizeable non-frame-coloured areas
    #    outside the picture that touch the figures, plus their dark outline.
    out = ~inside & (A > 128)
    fr = a[out]
    if len(fr):
        fcol = np.median(fr, 0)
        chroma = lambda c: c / np.maximum(c.sum(-1, keepdims=True), 1)
        dc = np.abs(chroma(a.astype(float)) - chroma(fcol[None, None, :].astype(float))).sum(-1)
        notframe = out & (dc > 0.12) & (a.sum(-1) > 150)
        notframe = ndi.binary_opening(notframe, iterations=3)   # frame edge lines are thin: drop them
        nl, nn = ndi.label(notframe)
        if nn:
            sizes = ndi.sum(np.ones_like(nl), nl, range(1, nn + 1))
            touching = ndi.maximum(ndi.binary_dilation(fg, iterations=3), nl, range(1, nn + 1)) > 0
            spill = np.isin(nl, 1 + np.where((sizes > 400) & touching)[0])
            dark = out & (a.sum(-1) <= 150) & ndi.binary_dilation(spill, iterations=5)
            fg |= spill | dark
    # drop specks
    fl, fn = ndi.label(fg)
    if fn:
        sizes = ndi.sum(np.ones_like(fl), fl, range(1, fn + 1))
        fg = np.isin(fl, 1 + np.where(sizes > 150)[0])
    fg = ndi.binary_fill_holes(fg) & ~(bg & ndi.binary_erosion(bg, iterations=2)) if False else fg
    # trim the pale anti-aliased fringe left by the background
    fringe = fg & ~ndi.binary_erosion(fg, iterations=2) & likes
    fg &= ~fringe
    alpha = Image.fromarray((fg * 255).astype(np.uint8)).filter(ImageFilter.GaussianBlur(1.0))
    alpha = np.minimum(np.array(alpha), A)
    rgba = np.dstack([up, alpha]).astype(np.uint8)
    ys, xs = np.where(alpha > 20)
    if not len(ys):
        return None
    return Image.fromarray(rgba).crop((xs.min(), ys.min(), xs.max() + 1, ys.max() + 1))


def main():
    src, dst = sys.argv[1], sys.argv[2]
    names = sys.argv[3:]
    os.makedirs(dst, exist_ok=True)
    for n in names:
        o = cutout(os.path.join(src, n + '.png'))
        if o is None:
            print('empty', n); continue
        # stored at 2x the sticker size: crisp at the board's largest zoom, modest module size
        o = o.resize((max(1, o.width // 2), max(1, o.height // 2)), Image.LANCZOS)
        o.save(os.path.join(dst, 'fig_' + n + '.png'), optimize=True)
        print(n, o.size)


if __name__ == '__main__':
    main()
