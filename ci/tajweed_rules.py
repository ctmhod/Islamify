"""The tajweed rule table shared by ci/build-tajweed.py and ci/validate-tajweed.py.

RULES is the order the rules are written in the asset, so it is also the order the
app's Tajweed.kt keeps its colours in. ALLOWED says which characters a span of each
rule may sit on: a qalqalah span covers one of ق ط ب ج د, a ghunnah span covers a
noon or a meem, and so on. A span that fails is either dropped by the builder or
reported by the validator.
"""

RULES = [
    "madd_6", "madd_muttasil", "madd_munfasil", "madd_246", "madd_2",
    "ghunnah", "ikhfa", "ikhfa_shafawi", "idghaam_ghunnah", "idghaam_shafawi",
    "qalqalah",
    "iqlab", "hamzat_wasl", "lam_shamsiyyah", "silent",
    "idghaam_no_ghunnah", "idghaam_mutajanisayn", "idghaam_mutaqaribayn",
    "tafkhim_ra",
]

MADD = set("اوىيٰـ") | {
    "\u0653", "\u0654", "\u0655", "\u06E4", "\u06E7", "\u06E8", "\u06E5", "\u06E6", "\u0670",
}
# a noon or tanween rule is drawn on the mark that carries the noon sound, and a
# merging rule can reach into the next word, so those spans may cross a space
NOON = set("نمًٌٍۢـ ") | {"\u06E2", "\u0654"}

ALLOWED = {
    "madd_6": MADD,
    "madd_muttasil": MADD,
    "madd_munfasil": MADD,
    "madd_246": MADD,
    "madd_2": MADD,
    "ghunnah": NOON,
    "ikhfa": NOON,
    "ikhfa_shafawi": set("مـ ") | {"\u06E2"},
    "idghaam_ghunnah": NOON,
    "idghaam_shafawi": set("مـ ") | {"\u06E2"},
    "qalqalah": set("قطبجد"),
    "iqlab": NOON,
    "hamzat_wasl": set("ٱا"),
    "lam_shamsiyyah": set("ل"),
    "silent": set("المونياأإٱءئؤةىـ") | {"\u06E1"},
    "idghaam_no_ghunnah": set("نرلًٌٍ ") | {"\u06E2"},
    "idghaam_mutajanisayn": set("ثذظدتطبت"),
    "idghaam_mutaqaribayn": set("لقنبر"),
    "tafkhim_ra": set("ر"),
}
