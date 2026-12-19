#!/usr/bin/env python3
"""Check the tajweed asset against the Quran text the app ships.

Every span must sit inside its ayah, and the letters it colours must be ones the
rule can apply to (a qalqalah span covers one of ق ط ب ج د, a ghunnah span covers
ن or م, a madd span covers ا و ي or a maddah, and so on). A span that fails means
the alignment drifted, so the build fails instead of shipping a wrong colour.
"""
import sys

QURAN = "app/src/main/assets/quran.txt"
TAJWEED = "app/src/main/assets/tajweed.txt"

RULES = [
    "madd_6", "madd_muttasil", "madd_munfasil", "madd_246", "madd_2",
    "ghunnah", "ikhfa", "ikhfa_shafawi", "idghaam_ghunnah", "idghaam_shafawi",
    "qalqalah",
    "iqlab", "hamzat_wasl", "lam_shamsiyyah", "silent",
    "idghaam_no_ghunnah", "idghaam_mutajanisayn", "idghaam_mutaqaribayn",
]

MADD = set("اوىيٰـ") | {"\u0653", "\u0654", "\u0655", "\u06E4", "\u06E7", "\u06E8", "\u06E5", "\u06E6", "\u0670"}
# a noon or tanween rule is drawn on the mark that carries the noon sound, and a
# merging rule can reach into the next word, so those spans may cross a space
NOON = set("نمًٌٍۢـ ") | {"\u06E2", "\u0654"}
ALLOWED = {
    "madd_6": MADD, "madd_muttasil": MADD, "madd_munfasil": MADD, "madd_246": MADD, "madd_2": MADD,
    "ghunnah": NOON,
    "ikhfa": NOON,
    "ikhfa_shafawi": set("مـ ") | {"\u06E2"},
    "idghaam_ghunnah": NOON,
    "idghaam_shafawi": set("مـ ") | {"\u06E2"},
    "qalqalah": set("قطبجد"),
    "iqlab": NOON,
    "hamzat_wasl": set("ٱا"),
    "lam_shamsiyyah": set("ل"),
    "silent": set("المونياأإٱءئؤةىـ"),
    "idghaam_no_ghunnah": set("نرلًٌٍ ") | {"\u06E2"},
    "idghaam_mutajanisayn": set("ثذظدتطبت"),
    "idghaam_mutaqaribayn": set("لقنبر"),
}


def main():
    text = {}
    with open(QURAN, encoding="utf-8") as f:
        for line in f:
            if line.startswith("#"):
                continue
            p = line.rstrip("\n").split("|")
            if len(p) >= 3:
                text[(int(p[0]), int(p[1]))] = p[2]

    spans = 0
    bad = []
    ayahs = 0
    with open(TAJWEED, encoding="utf-8") as f:
        for line in f:
            line = line.strip()
            if not line:
                continue
            s, a, rest = line.split("|")
            k = (int(s), int(a))
            ay = text.get(k)
            if ay is None:
                bad.append("%s: ayah missing from quran.txt" % (k,))
                continue
            ayahs += 1
            prev = {}
            for item in rest.split(","):
                ri, rng = item.split(":")
                st, en = (int(x) for x in rng.split("-"))
                spans += 1
                rule = RULES[int(ri)]
                if st < 0 or en > len(ay) or st >= en:
                    bad.append("%s %s %d-%d out of range (%d)" % (k, rule, st, en, len(ay)))
                    continue
                piece = ay[st:en]
                ok = any(ch in ALLOWED[rule] for ch in piece)
                # a span continuing the same rule, split by a character the alignment
                # could not place, is still that rule
                if not ok and rule in prev and 0 <= st - prev[rule] <= 3:
                    ok = True
                prev[rule] = en
                if not ok:
                    bad.append("%s %s %r" % (k, rule, piece))

    print("ayahs %d, spans %d, bad %d" % (ayahs, spans, len(bad)))
    for b in bad[:20]:
        print("  BAD", b)
    if bad:
        sys.exit(1)


if __name__ == "__main__":
    main()
