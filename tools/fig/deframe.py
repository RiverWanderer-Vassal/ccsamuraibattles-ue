# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
"""Remove block-frame bars and the Bodyguard symbol left in a cut, then crop. python3 -I deframe.py in out"""
import sys, numpy as np
from PIL import Image
from scipy import ndimage as ndi
a=np.array(Image.open(sys.argv[1]).convert('RGBA')); rgb=a[...,:3].astype(int); al=a[...,3].astype(int); H,W=al.shape
r,g,b=rgb[...,0],rgb[...,1],rgb[...,2]
frame=((r>150)&(g<60)&(b<60))|((b>140)&(r<60)&(g<110))|((r<70)&(g<70)&(b<70)&False)
lab,n=ndi.label(frame&(al>20))
for k in range(1,n+1):
    c=lab==k; ys,xs=np.where(c)
    if len(ys)<40: continue
    hh=np.ptp(ys)+1; ww=np.ptp(xs)+1
    if max(hh,ww)>0.35*max(H,W) and (min(hh,ww)<0.12*max(H,W) or len(ys)/(hh*ww)<0.3): al[ndi.binary_dilation(c,iterations=3)]=0
# pieces apart from the figures: the frame's dark outline, the Bodyguard's crossed swords
lab,n=ndi.label(al>20)
if n>1:
    sz=ndi.sum(np.ones_like(lab),lab,range(1,n+1)); tot=sz.sum()
    for k in range(1,n+1):
        c=lab==k; ys,xs=np.where(c); hh=np.ptp(ys)+1; ww=np.ptp(xs)+1
        if sz[k-1]<0.06*tot and ys.mean()<0.3*H: al[ndi.binary_dilation(c,iterations=2)]=0
        elif len(ys)/(hh*ww)<0.25 and (hh>0.6*H or ww>0.6*W) and ys.min()<=4: al[ndi.binary_dilation(c,iterations=2)]=0
        elif (hh>=5*ww or ww>=5*hh) and max(hh,ww)>0.3*max(H,W): al[ndi.binary_dilation(c,iterations=2)]=0
o=np.dstack([a[...,:3],al]).astype(np.uint8); im=Image.fromarray(o)
bb=im.getchannel('A').point(lambda v:255 if v>20 else 0).getbbox(); im.crop(bb).save(sys.argv[2],optimize=True)
