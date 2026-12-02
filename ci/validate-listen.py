#!/usr/bin/env python3
"""Listen reciter gate against the live mp3quran feed: a reciter only qualifies with a
complete (114-surah) Murattal edition. Complete-only fallbacks are rejected - one of them
(Ayman Rushdi Suwayd) is the teaching mushaf المصحف المعلم, not a plain recitation. The
feed currently yields 171 qualifiers; the gate allows 160-180 so ordinary feed churn
(new reciters, renames) does not break CI. Mirrors the filter in Listen.kt ensureMap."""
import json, sys, urllib.request

j = json.load(urllib.request.urlopen('https://www.mp3quran.net/api/v3/reciters?language=ar', timeout=30))
bad = []
qual = []
for r in j['reciters']:
    mur = [m for m in (r.get('moshaf') or []) if m.get('surah_total') == 114 and 'مرتل' in (m.get('name') or '')]
    if mur:
        qual.append(r['name'])
if not (160 <= len(qual) <= 180):
    bad.append(f'{len(qual)} murattal qualifiers, want about 170 (160-180)')
if any('سويد' in n for n in qual):
    bad.append('teaching-only reciter Ayman Rushdi Suwayd qualified - murattal filter broken')
if bad:
    print('\n'.join(bad)); sys.exit(1)
print(f'ok: {len(qual)} murattal reciters, teaching-only excluded')
