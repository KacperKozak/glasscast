#!/usr/bin/env python3
"""Build the keyboard word lists in app/src/main/assets/dict from FrequencyWords.

Source: https://github.com/hermitdave/FrequencyWords (content/2018/{pl,en}/*_50k.txt),
derived from OpenSubtitles, licensed CC BY-SA 4.0.

Usage: tools/dict/build_dicts.py <dir with pl_50k.txt and en_50k.txt>
"""
import re, sys, unicodedata, pathlib

SRC = pathlib.Path(sys.argv[1])
OUT = pathlib.Path(__file__).resolve().parents[2] / "app/src/main/assets/dict"
KEEP = 40000
WORD = {"pl": re.compile(r"^[a-ząćęłńóśźż]+$"), "en": re.compile(r"^[a-z]+('[a-z]+)?$")}

def fold(w):
    w = w.replace("ł", "l")
    return "".join(c for c in unicodedata.normalize("NFD", w) if unicodedata.category(c) != "Mn")

for lang in ("pl", "en"):
    rows = []
    for line in (SRC / f"{lang}_50k.txt").read_text(encoding="utf-8").splitlines():
        word, freq = line.rsplit(" ", 1)
        if WORD[lang].match(word):
            rows.append((word, int(freq)))
    if lang == "pl":
        # Subtitles often lack diacritics ("zeby", "sie"). Drop a bare form when an accented
        # sibling is 5x more frequent, so the engine treats it as a missing-diacritic typo.
        best = {}
        for w, f in rows:
            k = fold(w)
            if w != k and f > best.get(k, 0):
                best[k] = f
        rows = [(w, f) for w, f in rows if not (w == fold(w) and best.get(w, 0) >= 5 * f)]
    rows = rows[:KEEP]
    (OUT / f"{lang}.tsv").write_text("".join(f"{w}\t{f}\n" for w, f in rows), encoding="utf-8")
    print(lang, len(rows))
