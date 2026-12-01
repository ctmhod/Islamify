#!/usr/bin/env python3
"""Regenerate the bundled Quran text + surah metadata from the Tanzil Project.

Sources (official, tanzil.net):
  - Text:     https://tanzil.net/pub/download/index.php (quranType=uthmani,
              marks+sajdah+rub+alef+tatweel, outType=txt-2 -> "s|a|text" lines)
  - Metadata: https://tanzil.net/res/text/metadata/quran-data.xml (CC-BY)

License: Tanzil Quran Text, Copyright (C) 2007-2021 Tanzil Project,
Creative Commons Attribution 3.0. Verbatim redistribution with credit and a
tanzil.net link. The download's own copyright block is kept verbatim at the
end of quran.txt, and the app credits Tanzil in Settings.

Output:
  app/src/main/assets/quran.txt   s|a|text lines + '#' copyright block
  app/src/main/assets/surahs.json [n, ar, en, enTr, "makkah|madinah", ayas, bismillahPre]

The bismillah prefix that Tanzil prepends to ayah 1 of 112 surahs is stripped
(the app renders its own bismillah line when bismillahPre is true); surah 1
keeps the bismillah as ayah 1 and surah 9 has none. The strip also removes
the separating space so all 112 first ayahs start flush.
"""
import json
import re
import sys
import urllib.request
import xml.etree.ElementTree as ET

TEXT_URL = ("https://tanzil.net/pub/download/index.php?quranType=uthmani"
            "&marks=true&sajdah=true&rub=true&alef=true&tatweel=true&outType=txt-2")
META_URL = "https://tanzil.net/res/text/metadata/quran-data.xml"
TXT = "app/src/main/assets/quran.txt"
JSON_OUT = "app/src/main/assets/surahs.json"


def fetch(url):
    with urllib.request.urlopen(url, timeout=60) as r:
        return r.read().decode("utf-8")


def main():
    raw = fetch(TEXT_URL)
    lines = raw.splitlines()
    body = [l for l in lines if l and not l.startswith("#")]
    notice = [l for l in lines if l.startswith("#")]
    if len(notice) < 5 or not any("Tanzil" in l for l in notice):
        sys.exit("FAIL: Tanzil copyright block not found in download")

    bis = body[0].split("|", 2)
    assert bis[0] == "1" and bis[1] == "1", "first line must be 1|1 (bismillah)"
    bis_words = bis[2].split(" ")
    assert len(bis_words) == 4, "bismillah must have 4 words"

    out_lines = []
    stripped = set()
    for l in body:
        s, a, t = l.split("|", 2)
        if a == "1" and s != "1":
            w = t.split(" ", 4)
            if len(w) == 5 and w[1:4] == bis_words[1:4] and w[0].startswith("ب") and w[0].endswith("سْمِ"):
                t = w[4]  # strip prefix and its separating space
                stripped.add(int(s))
        out_lines.append(f"{s}|{a}|{t}")
    if len(out_lines) != 6236:
        sys.exit(f"FAIL: {len(out_lines)} ayah lines, want 6236")
    if len(stripped) != 112 or 9 in stripped:
        sys.exit(f"FAIL: bismillah prefix stripped on {len(stripped)} surahs, want 112 (not 9)")

    meta = ET.fromstring(fetch(META_URL))
    surahs = []
    for e in meta.iter("sura"):
        n = int(e.get("index"))
        ayas = int(e.get("ayas"))
        typ = {"Meccan": "makkah", "Medinan": "madinah"}[e.get("type")]
        bismillah_pre = n in stripped  # surah 1: inline ayah 1; surah 9: none
        surahs.append([n, e.get("name"), e.get("tname"), e.get("ename"), typ, ayas, bismillah_pre])
    if len(surahs) != 114:
        sys.exit(f"FAIL: {len(surahs)} surahs, want 114")
    if [s[6] for s in surahs] != [s[0] not in (1, 9) for s in surahs]:
        sys.exit("FAIL: bismillah_pre does not match the all-except-1-and-9 rule")

    # per-surah ayah counts in the text must match the metadata
    counts = {}
    for l in out_lines:
        s = int(l.split("|", 1)[0])
        counts[s] = counts.get(s, 0) + 1
    for s in surahs:
        if counts.get(s[0]) != s[5]:
            sys.exit(f"FAIL: surah {s[0]} has {counts.get(s[0])} lines, metadata says {s[5]}")

    txt = "\n".join(out_lines) + "\n\n" + "\n".join(notice) + "\n"
    if txt.count("۩") != 15 or txt.count("۞") != 199:
        sys.exit("FAIL: sajdah/rub sign counts changed")
    with open(TXT, "w", encoding="utf-8") as f:
        f.write(txt)
    with open(JSON_OUT, "w", encoding="utf-8") as f:
        json.dump(surahs, f, ensure_ascii=False, separators=(",", ":"))
        f.write("\n")
    print(f"OK: {len(out_lines)} ayahs, {len(surahs)} surahs, "
          f"bismillah stripped on {len(stripped)} surah heads, notice kept ({len(notice)} lines)")


if __name__ == "__main__":
    main()
