# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
import sys, numpy as np
from PIL import Image
from scipy import ndimage as ndi
a=np.array(Image.open(sys.argv[1]).convert('RGBA')); al=a[...,3].astype(int)
lab,n=ndi.label(ndi.binary_dilation(al>20,iterations=2))
if n>1:
  sz=ndi.sum(np.ones_like(lab),lab,range(1,n+1)); k=1+int(np.argmax(sz)); al[lab!=k]=0
o=np.dstack([a[...,:3],al]).astype(np.uint8); im=Image.fromarray(o)
im.crop(im.getchannel('A').point(lambda v:255 if v>20 else 0).getbbox()).save(sys.argv[2],optimize=True)
