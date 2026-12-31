# Figure cut-outs (Figures view)

The Figures view draws each unit and Leader as figures cut from its own block sticker picture (`fig_<block art name>.png`, kept in the private art-gmt repo at `cc-samurai-battles/sources/figures/` and copied into `art/` by `tools/get-scenarios.sh`).

They were made on 31 Dec 2026 with these tools: `cutout.py` and `rect.py` from Ancients (`rect.py` with its palette threshold lowered to 120, since Samurai Battles' frames are darker), then `deframe.py` (frame bars, the Bodyguard's symbol and stray bits removed) and, for Leaders, `keepmain.py` (only the largest figure kept). Run each with `python3 -I <tool> <in> <out>`. Check every cut-out by eye afterwards.
