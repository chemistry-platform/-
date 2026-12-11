"""
Aggregator module for curated English-Arabic idioms, proverbs, and phrasal verbs.
Exports:
  - CURATED_IDIOMS_1500: dict[phrase_lower -> dict(def, ar, defAr, ex, exAr, cat)] (>= 1,500 entries)
  - CURATED_PHRASAL_VERBS_800: dict[phrase_lower -> dict(def, ar, defAr, ex, exAr, cat="PHRASAL_VERB")] (>= 800 entries)
  - TOP_100_PHRASAL_VERBS: dict[base_verb_lower -> list[(phrase, def, ar, defAr, ex, exAr)]] (100+ verbs, >= 8 each)
  - CURATED_ALL_IDIOMS_AND_PHRASALS: merged dict of CURATED_IDIOMS_1500 + CURATED_PHRASAL_VERBS_800
  - get_all_curated_idioms_and_phrasals() -> dict
"""

from collections import defaultdict

from curated_idioms_part1 import CURATED_IDIOMS_PART1
from curated_idioms_part2 import CURATED_IDIOMS_PART2
from curated_idioms_part3 import CURATED_IDIOMS_PART3
from curated_idioms_part4 import CURATED_IDIOMS_PART4
from curated_idioms_part5 import CURATED_IDIOMS_PART5
from curated_idioms_part6 import CURATED_IDIOMS_PART6
from curated_idioms_part7 import CURATED_IDIOMS_PART7
from curated_idioms_part8 import CURATED_IDIOMS_PART8
from curated_idioms_part9 import CURATED_IDIOMS_PART9
from curated_idioms_part10 import CURATED_IDIOMS_PART10
from curated_idioms_part11 import CURATED_IDIOMS_PART11
from curated_idioms_part12 import CURATED_IDIOMS_PART12
from curated_idioms_part13 import CURATED_IDIOMS_PART13
from curated_idioms_part14 import CURATED_IDIOMS_PART14
from curated_idioms_part15 import CURATED_IDIOMS_PART15
from curated_phrasals_part1 import CURATED_PHRASALS_PART1
from curated_phrasals_part2 import CURATED_PHRASALS_PART2

_ALL_IDIOM_PARTS = (
    CURATED_IDIOMS_PART1
    + CURATED_IDIOMS_PART2
    + CURATED_IDIOMS_PART3
    + CURATED_IDIOMS_PART4
    + CURATED_IDIOMS_PART5
    + CURATED_IDIOMS_PART6
    + CURATED_IDIOMS_PART7
    + CURATED_IDIOMS_PART8
    + CURATED_IDIOMS_PART9
    + CURATED_IDIOMS_PART10
    + CURATED_IDIOMS_PART11
    + CURATED_IDIOMS_PART12
    + CURATED_IDIOMS_PART13
    + CURATED_IDIOMS_PART14
    + CURATED_IDIOMS_PART15
)

_ALL_PHRASAL_PARTS = CURATED_PHRASALS_PART1 + CURATED_PHRASALS_PART2

CURATED_IDIOMS_1500 = {}
for _row in _ALL_IDIOM_PARTS:
    _phr, _def, _ar, _def_ar, _ex, _ex_ar = _row
    _key = " ".join((_phr or "").strip().lower().split())
    if not _key or _key in CURATED_IDIOMS_1500:
        continue
    CURATED_IDIOMS_1500[_key] = {
        "phrase": _phr.strip(),
        "def": _def.strip(),
        "ar": _ar.strip(),
        "defAr": _def_ar.strip(),
        "ex": _ex.strip(),
        "exAr": _ex_ar.strip(),
        "cat": "IDIOM",
    }

CURATED_PHRASAL_VERBS_800 = {}
_BY_BASE_VERB = defaultdict(list)
for _row in _ALL_PHRASAL_PARTS:
    _phr, _def, _ar, _def_ar, _ex, _ex_ar = _row
    _key = " ".join((_phr or "").strip().lower().split())
    if not _key or _key in CURATED_PHRASAL_VERBS_800:
        continue
    _item = {
        "phrase": _phr.strip(),
        "def": _def.strip(),
        "ar": _ar.strip(),
        "defAr": _def_ar.strip(),
        "ex": _ex.strip(),
        "exAr": _ex_ar.strip(),
        "cat": "PHRASAL_VERB",
    }
    CURATED_PHRASAL_VERBS_800[_key] = _item
    _base = _key.split()[0]
    _BY_BASE_VERB[_base].append((
        _item["phrase"],
        _item["def"],
        _item["ar"],
        _item["defAr"],
        _item["ex"],
        _item["exAr"],
    ))

TOP_100_PHRASAL_VERBS = dict(_BY_BASE_VERB)

CURATED_ALL_IDIOMS_AND_PHRASALS = dict(CURATED_IDIOMS_1500)
CURATED_ALL_IDIOMS_AND_PHRASALS.update(CURATED_PHRASAL_VERBS_800)


def get_all_curated_idioms_and_phrasals() -> dict:
    return CURATED_ALL_IDIOMS_AND_PHRASALS
