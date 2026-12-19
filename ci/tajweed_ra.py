"""Tafkhim al-ra (the orange of the printed tajweed mushaf), worked out from the
letters of our own Quran text.

The rule set, for the riwayah of Hafs, as it is taught:

1. A ra with a fatha, a fathatan, a damma or a dammatan is heavy.
2. A ra with a kasra or a kasratan is light.
3. A ra with a shadda takes the vowel that follows the shadda.
4. A sakin ra looks back for the nearest letter that carries a vowel, stepping
   over sakin letters and long vowels:
   - after a fatha or a damma it is heavy;
   - after a kasra it is light, unless the same word then carries one of the
     seven elevated letters (خ ص ض غ ط ق ظ), which makes it heavy;
   - after a hamzat wasl it is heavy, because the wasl is opened with a fatha.
"""

FATHA, DAMMA, KASRA = '\u064E', '\u064F', '\u0650'
FATHATAN, DAMMATAN, KASRATAN = '\u064B', '\u064C', '\u064D'
SHADDA, SUKUN = '\u0651', '\u0652'
WASL = '\u0671'
ISTILA = set('خصضغطقظ')
MARKS = ({chr(c) for c in range(0x064B, 0x0660)}
         | {chr(c) for c in range(0x06D6, 0x06EE)}
         | {'\u0670'})
RA = '\u0631'

HEAVY_VOWELS = (FATHA, FATHATAN, DAMMA, DAMMATAN)
LIGHT_VOWELS = (KASRA, KASRATAN)


def _is_mark(ch):
    return ch in MARKS


def _haraka(s, i):
    """The vowel right after the letter at i, or None."""
    j = i + 1
    while j < len(s) and _is_mark(s[j]):
        if s[j] in (FATHA, DAMMA, KASRA, FATHATAN, DAMMATAN, KASRATAN, SUKUN, SHADDA):
            return s[j]
        j += 1
    return None


def _prev_letter(s, i):
    j = i - 1
    while j >= 0 and _is_mark(s[j]):
        j -= 1
    return j if j >= 0 else None


def _istila_after(s, i, word_end):
    """Is there an elevated letter later in the same word?"""
    j = i + 1
    while j < word_end:
        if not _is_mark(s[j]) and s[j] in ISTILA:
            return True
        j += 1
    return False


def heavy_ras(ayah):
    """The offsets of the heavy ras in one ayah."""
    words = []
    start = 0
    for idx, ch in enumerate(ayah):
        if ch == ' ':
            words.append((start, idx))
            start = idx + 1
    words.append((start, len(ayah)))

    out = []
    for ws, we in words:
        for i in range(ws, we):
            if ayah[i] != RA:
                continue
            h = _haraka(ayah, i)
            heavy = False
            if h in HEAVY_VOWELS:
                heavy = True
            elif h in LIGHT_VOWELS:
                heavy = False
            elif h == SHADDA:
                j = i + 1
                seen = False
                while j < we and _is_mark(ayah[j]):
                    if ayah[j] == SHADDA:
                        seen = True
                    elif seen and ayah[j] in HEAVY_VOWELS:
                        heavy = True
                        break
                    elif seen and ayah[j] in LIGHT_VOWELS:
                        break
                    j += 1
            else:
                # sakin: step back to the nearest letter that carries a vowel
                j = _prev_letter(ayah, i)
                while j is not None and j >= ws:
                    if ayah[j] == WASL:
                        heavy = True
                        break
                    ph = _haraka(ayah, j)
                    if ph in HEAVY_VOWELS:
                        heavy = True
                        break
                    if ph in LIGHT_VOWELS:
                        heavy = _istila_after(ayah, i, we)
                        break
                    if ph in (SUKUN, None):
                        j = _prev_letter(ayah, j)
                        continue
                    break
            if heavy:
                out.append(i)
    return out
