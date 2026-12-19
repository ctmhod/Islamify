#!/usr/bin/env python3
"""Build the tajweed asset the Quran reader colours from.

Source: quran-tajweed by cpfair (https://github.com/cpfair/quran-tajweed),
CC BY 4.0. The annotations are code-point offsets into the Tanzil Uthmani text
(quran-uthmani.txt, the copy the project pins), which is the same text family
the app ships in assets/quran.txt (see ci/fetch_quran_tanzil.py).

The app's copy carries the extra Tanzil marks (pause marks, sajdah, rub, tatweel,
alef forms) and drops the bismillah prefix from the first ayah of 112 surahs, so
the offsets do not line up as they are. This script maps every annotation onto
the app's own text by aligning the two strings per ayah and keeps only the runs
that map character for character; anything that does not map is dropped and that
ayah keeps whatever did map (an ayah with nothing left is drawn plain).

Output: app/src/main/assets/tajweed.txt
    surah|ayah|rule:start-end,rule:start-end,...
where start/end are code-point offsets into the ayah text in assets/quran.txt.

Usage:  python3 ci/build-tajweed.py [path to tajweed.hafs.uthmani-pause-sajdah.json]
"""
import difflib
import json
import os
import sys
import urllib.request

SRC = "https://raw.githubusercontent.com/cpfair/quran-tajweed/master/output/tajweed.hafs.uthmani-pause-sajdah.json"
REF = "https://github.com/cpfair/quran-tajweed/files/7281388/quran-uthmani.txt"
QURAN = "app/src/main/assets/quran.txt"
OUT = "app/src/main/assets/tajweed.txt"
BISM = "بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ"

# Rule order in the asset. Keep in sync with Tajweed.kt.
sys.path.insert(0, "ci")
from tajweed_rules import RULES, ALLOWED  # noqa: E402
from tajweed_ra import heavy_ras  # noqa: E402


def fetch(url):
    with urllib.request.urlopen(url, timeout=120) as r:
        return r.read().decode("utf-8")


def load_quran():
    out = {}
    with open(QURAN, encoding="utf-8") as f:
        for line in f:
            if line.startswith("#"):
                continue
            p = line.rstrip("\n").split("|")
            if len(p) >= 3:
                out[(int(p[0]), int(p[1]))] = p[2]
    return out


def load_ref(path):
    out = {}
    with open(path, encoding="utf-8") as f:
        for line in f:
            line = line.strip()
            if not line or line.startswith("#"):
                continue
            p = line.split("|")
            if len(p) >= 3:
                out[(int(p[0]), int(p[1]))] = p[2]
    return out


def norm(s):
    # the tatweel the app adds is never part of an annotation; dropping it from both
    # sides keeps the alignment simple and the mapping exact
    return s.replace("\u0640", "")


def map_runs(ref, app):
    """Return an original-ref index -> original-app index map for the characters
    that align exactly. The comparison runs on the tatweel-free forms, so both
    sides keep the position of every character in the strings as shipped."""
    ref_pos = [i for i, ch in enumerate(ref) if ch != "\u0640"]
    app_pos = [i for i, ch in enumerate(app) if ch != "\u0640"]
    rn = "".join(ref[i] for i in ref_pos)
    an = "".join(app[i] for i in app_pos)
    sm = difflib.SequenceMatcher(None, rn, an, autojunk=False)
    m = {}
    for tag, i1, i2, j1, j2 in sm.get_opcodes():
        if tag == "equal":
            for d in range(i2 - i1):
                m[ref_pos[i1 + d]] = app_pos[j1 + d]
    return m


def main():
    src = sys.argv[1] if len(sys.argv) > 1 else None
    if src and os.path.exists(src):
        with open(src, encoding="utf-8") as f:
            taj = json.load(f)
    else:
        print("downloading the annotations ...", file=sys.stderr)
        taj = json.loads(fetch(SRC))
    ref_path = "/tmp/quran-uthmani.txt"
    if os.path.exists(ref_path):
        with open(ref_path, encoding="utf-8") as f:
            ref_text = f.read()
        open("/tmp/_ref.txt", "w", encoding="utf-8").write(ref_text)
        ref = load_ref("/tmp/_ref.txt")
    else:
        print("downloading the reference text ...", file=sys.stderr)
        open("/tmp/_ref.txt", "w", encoding="utf-8").write(fetch(REF))
        ref = load_ref("/tmp/_ref.txt")
    app = load_quran()

    idx = {r: i for i, r in enumerate(RULES)}
    total = kept = ayahs = 0
    by_ayah = {}
    for e in taj:
        k = (e["surah"], e["ayah"])
        spans = e.get("annotations") or []
        total += len(spans)
        if not spans:
            continue
        a = app[k]
        r = ref[k]
        # the app drops the bismillah prefix; align against the rest
        if r.startswith(BISM + " ") and not a.startswith(BISM):
            r = r[len(BISM) + 1:]
        m = map_runs(r, a)
        out = []
        for sp in spans:
            s, en = sp["start"], sp["end"]
            ri = idx.get(sp["rule"])
            if ri is None:
                continue
            # keep the maximal contiguous runs that survived the alignment
            run = []
            for x in range(s, en + 1):
                if x < en and x in m and (not run or m[x] == run[-1] + 1):
                    run.append(m[x])
                else:
                    if run:
                        out.append((run[0], run[-1] + 1, ri))
                        kept += 1
                    run = []
                    if x < en and x in m:
                        run = [m[x]]
        # keep only the runs that sit on a letter the rule can apply to; a run that
        # continues the same rule right after one the alignment could not place stays
        good = []
        last = {}
        for st, en, ri in sorted(out):
            rule = RULES[ri]
            piece = a[st:en]
            ok = any(ch in ALLOWED[rule] for ch in piece)
            if not ok and rule in last and 0 <= st - last[rule] <= 3:
                ok = True
            last[rule] = en
            if ok:
                good.append((st, en, ri))
        if good:
            by_ayah[k] = good

    # the printed mushaf's orange: tafkhim al-ra, from the rules over our own text
    # (the quran.ws annotations could not be used: their offsets are pinned to a
    # text edition that is not published, and they land on a ra only ~68% of the time)
    ra_idx = idx["tafkhim_ra"]
    ra_total = 0
    for k, a in app.items():
        ras = heavy_ras(a)
        if not ras:
            continue
        ra_total += len(ras)
        by_ayah.setdefault(k, []).extend((i, i + 1, ra_idx) for i in ras)

    lines = []
    for k, runs in by_ayah.items():
        ayahs += 1
        runs.sort()
        lines.append("%d|%d|%s" % (k[0], k[1], ",".join("%d:%d-%d" % (ri, s, en) for s, en, ri in runs)))

    lines.sort(key=lambda l: tuple(int(x) for x in l.split("|")[:2]))
    with open(OUT, "w", encoding="utf-8") as f:
        f.write("\n".join(lines) + "\n")
    print("annotations %d -> kept %d (%.2f%%), heavy ras %d, ayahs coloured %d, asset %.1f KB"
          % (total, kept, 100.0 * kept / total, ra_total, ayahs, os.path.getsize(OUT) / 1024.0))


if __name__ == "__main__":
    main()
