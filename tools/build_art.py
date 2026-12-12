# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
"""Build the module's art folder from Mark's CCSB v2.0a06 VASSAL module (GMT's art, used under GMT's VASSAL permission).

python3 -I tools/build_art.py <v2 module unpacked dir> <out dir (art/)>

Every file is copied as it is (no resizing or re-encoding). art/ is git-ignored: GMT's art is never stored in git.
"""
import os, re, shutil, sys

src, out = sys.argv[1], sys.argv[2]
images, sounds = os.path.join(src, 'images'), os.path.join(src, 'sounds')
here = os.path.dirname(os.path.abspath(__file__))
scen = os.path.join(here, '..', 'engine', 'src', 'ccsbue', 'scenarios')
os.makedirs(out, exist_ok=True)

want = {'FullBoard3.png', 'box cover.JPG', 'RedBanner100.png', 'BlueBanner100.png', 'hf3d.png',
        'light.png', 'medium.png', 'heavy.png', 'DiceFlag75.png', 'DiceHonorFortune75.png', 'DiceCrossedSwords75.png',
        'ChartUnit1Base950.png', 'ChartUnit2Base950.png', 'ChartTerrainBase950.png', 'ChartDiceBase950.png',
        'CommandCardBack.png', 'Dragon_1.png', 'BlankCard.png'}
# unit and leader stickers (both armies)
want |= {'Red-AA.png', 'Red-AB.png', 'Red-ASP.png', 'Red-LI.png', 'Red-SBC.png', 'Red-SSB2.png', 'Red-SSp2.png', 'Red-SSpC.png',
         'Ashigaru Arquebusiers.png', 'Ashigaru Bowmen.png', 'Ashigaru Spearmen.png', 'Levies Irregular Infantry.png',
         'Samurai Bowmen Cavalry.png', 'Samurai Bowmen.png', 'Samurai Spearmen v5.png', 'Samurai Spearmen Cavalry.png',
         'Bodyguard.png', 'Bodyguard Blue.png', 'Red-ArmyLeader.png', 'Red-MountedLeader.png', 'FootLeader.png', 'MountedLeader.png',
         'Army Leader.png', 'Army Leader Blue.png'}
# Command cards 01-60, Dragon cards
for f in os.listdir(images):
    if re.match(r'^\d\d\.png$', f) or re.match(r'^Dragon_\d\d\.png$', f): want.add(f)
# every terrain tile the scenarios draw
for f in os.listdir(scen):
    if not f.endswith('.txt') or f.endswith('.notes.txt'): continue
    for line in open(os.path.join(scen, f), encoding='utf-8'):
        m = re.match(r'tile:\s+\S+\s+(\S+)', line)
        if m: want.add(m.group(1))
missing = []
for f in sorted(want):
    p = os.path.join(images, f)
    if not os.path.exists(p) and os.path.exists(os.path.join(images, f.replace('_', ' '))): p = os.path.join(images, f.replace('_', ' '))
    if os.path.exists(p): shutil.copy2(p, os.path.join(out, os.path.basename(p)))
    else: missing.append(f)
for f in ('Flip.wav', 'Roll_Dice.wav', 'Shuffle.wav', 'move_foot.wav'):
    shutil.copy2(os.path.join(sounds, f), os.path.join(out, f))
print('%d files in %s' % (len(os.listdir(out)), out))
if missing: print('missing:', missing)
