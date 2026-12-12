# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
"""Add the community art from commandsandcolors.net to art/: the reskinned Dragon card deck (view option "Dragon cards:
community reskinned deck") and the Samurai Naginata and No-Dachi unit blocks.

python3 -I tools/build_community_art.py <SB-event-cards-yuki.pdf> <site images/units dir> <art dir>

Unit blocks: unit_{red,blue}_{naginata,nodachi}.png (102 x 102, as on the site), copied unchanged.

The deck ("Event cards", layout by Alessandro Crespi after Minakami Yuki's idea; commandsandcolors.net, Nov 2025) is a
PDF of 3 x 3 sheets. Each page is rendered at 300 dpi with pdftoppm and every card is cropped at full resolution
(750 x 1024) as YukiDragon_<GMT card>.png; the card back as YukiDragon_BACK.png. Nothing is re-encoded beyond PNG.
"""
import os, shutil, subprocess, sys, tempfile
from PIL import Image

pdf, units, out = sys.argv[1], sys.argv[2], sys.argv[3]
SHEETS = {1: ['AMBUSH', 'ASHIGARU_ATTACK', 'TEA_CEREMONY', 'BRAVE_LEADER', None, 'BRAVERY', 'WHITE_DRAGON', 'COWARDS', 'SPIRIT_OF_KISHIJOTEN'],
          2: ['RICE_FAMINE', 'DESPERATE_CHARGE', 'WILD_WINDS', 'PRACTICE_OF_AIKIDO', 'BRAVE_MESSENGER', 'TIMID_SUCCESS', 'FIRE_ARROWS', 'FIRE_BY_RANK', 'KATCHU_KEIBA_VICTOR'],
          3: ['SPIRIT_OF_HAYA_JI', 'HEAD_COLLECTOR', 'MOVE_AS_THE_WIND', 'RED_DRAGON', 'WHITE_FOX_SPIRIT', 'LEGENDARY_COMBAT', 'PANIC', 'INSULT', 'PERSONAL_CHALLENGE'],
          4: [None, 'PHYSICIAN', 'REVENGE', 'BLUE_DRAGON', 'NINJA_ASSASSIN', 'FOLLOWERS_OF_BISHAMON', 'STRIKE_FEAR', 'NINJA_THIEF', 'TACTICAL_WISDOM'],
          5: [None, 'SHOT_PROOF_ARMOR', 'TURNCOAT', 'WISE_ADVISOR', None, 'BACK', None, None, None]}
X0, Y0, W, H = 115, 218, 750, 1024   # the 3 x 3 grid at 300 dpi
os.makedirs(out, exist_ok=True)
with tempfile.TemporaryDirectory() as tmp:
    subprocess.run(['pdftoppm', '-r', '300', '-f', '1', '-l', '5', '-png', pdf, os.path.join(tmp, 'p')], check=True)
    for page, names in SHEETS.items():
        im = Image.open(os.path.join(tmp, 'p-%d.png' % page)).convert('RGB')
        for k, n in enumerate(names):
            if n:
                r, c = divmod(k, 3)
                im.crop((X0 + c * W, Y0 + r * H, X0 + (c + 1) * W, Y0 + (r + 1) * H)).save(os.path.join(out, 'YukiDragon_%s.png' % n))
for f in ('unit_red_naginata.png', 'unit_blue_naginata.png', 'unit_red_nodachi.png', 'unit_blue_nodachi.png'):
    shutil.copy2(os.path.join(units, f), os.path.join(out, f))
print('ok')
