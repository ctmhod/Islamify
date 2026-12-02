#!/usr/bin/env python3
"""Adhkar data gate: section counts and card integrity for assets/adhkar.json.
Sleep is 16 cards since the mu'awwidhat (Ikhlas/Falaq/Nas) were split into three
cards (sl0, sl0b, sl0c), each count 3, and the combined As-Sajdah + Al-Mulk card
became two full-surah cards (sl11 surah 32, sl11b surah 67), count 1 each."""
import json, sys

d = json.load(open('app/src/main/assets/adhkar.json', encoding='utf-8'))
want = {'morning': 24, 'evening': 24, 'after_prayer': 8, 'sleep': 16, 'wake_up': 4}
bad = []
for sec, n in want.items():
    got = len(d.get(sec, []))
    if got != n:
        bad.append(f'{sec}: {got} cards, want {n}')
for sec in want:
    ids = [c['id'] for c in d[sec]]
    if len(set(ids)) != len(ids):
        bad.append(f'{sec}: duplicate ids')
    for c in d[sec]:
        if not isinstance(c.get('count'), int) or c['count'] < 1:
            bad.append(f"{sec}/{c.get('id')}: bad count")
        if not c.get('surah') and not c.get('ar'):
            bad.append(f"{sec}/{c.get('id')}: missing text")
sl = {c['id']: c for c in d['sleep']}
for i in ('sl0', 'sl0b', 'sl0c'):
    if i not in sl or sl[i]['count'] != 3:
        bad.append(f'sleep/{i}: missing or count != 3')
for i, s in (('sl11', 32), ('sl11b', 67)):
    c = sl.get(i)
    if c is None or c.get('surah') != s or c['count'] != 1:
        bad.append(f'sleep/{i}: missing or surah != {s}')
if d['morning'][13]['id'] != 'm24':
    bad.append("morning: m24 (ilm/rizq card) must be card 14 after the reorder")
if bad:
    print('; '.join(bad))
    sys.exit(1)
print('adhkar.json ok: 24/24/8/16/4, muawwidhat x3, sajdah+mulk surah cards')
