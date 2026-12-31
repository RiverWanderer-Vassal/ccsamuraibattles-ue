# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
"""Find the picture inside a CCA block sticker (front face minus its coloured frame)."""
import numpy as np


def picture_rect_small(rgba):
    a = rgba[..., :3].astype(float); al = rgba[..., 3] if rgba.shape[-1] == 4 else np.full(a.shape[:2], 255)
    h, w = al.shape
    ys, xs = np.where(al > 128)
    top, bot, left, right = ys.min(), ys.max(), xs.min(), xs.max()
    # frame palette: colours in the outer ring of the block
    ring = np.zeros((h, w), bool)
    ring[top:top + 3, :] = ring[bot - 2:bot + 1, :] = True
    ring[:, left:left + 3] = ring[:, right - 2:right + 1] = True
    ring &= al > 128
    pal = a[ring]
    lum = pal.sum(1)
    pal = pal[lum > 120] if (lum > 120).any() else pal                      # outline pixels are not the frame colour
    # reduce to a few representative colours
    pal = np.unique((pal // 12) * 12 + 6, axis=0)

    def framey(px):
        d = np.sqrt(((px[:, None, :] - pal[None, :, :]) ** 2).sum(-1)).min(1)
        return (d < 26) | (px.sum(1) < 200)

    mid = slice(top + int((bot - top) * 0.4), top + int((bot - top) * 0.9))
    fr = np.array([framey(a[mid, x]).mean() for x in range(w)])
    x0 = left
    while x0 < left + (right - left) * 0.3 and fr[x0] > 0.5: x0 += 1
    x1 = right
    while x1 > right - (right - left) * 0.3 and fr[x1] > 0.5: x1 -= 1
    t = x0 - left                                 # front frame thickness
    depth = max(0, (right - x1) - t)              # 3D side depth
    y0 = top + depth + t
    y1 = bot - t
    return int(x0), int(y0), int(x1), int(y1)
