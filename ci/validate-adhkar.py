#!/usr/bin/env python3
"""Adhkar data gate: section counts and card integrity for assets/adhkar.json (morning, evening, sleep, wake-up)."""
import json, sys

d = json.load(open('app/src/main/assets/adhkar.json', encoding='utf-8'))
want = {'morning': 24, 'evening': 24, 'sleep': 16, 'wake_up': 4}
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
if d['morning'][13]['id'] != 'm24':
    bad.append("morning: m24 (ilm/rizq card) must be card 14 after the reorder")
if bad:
    print('; '.join(bad))
    sys.exit(1)
print('adhkar.json ok: 24/24/16/4')
