#!/usr/bin/env python3
"""Erzeugt app/src/main/assets/www/data/motto.json: kurze Rufe aus Ezan und Kamet sowie Koranverse zum Gebet.

Die Verse werden unveraendert aus den QuranEnc-Dateien unter data/quran/ uebernommen (ganze Verse, ohne Fussnoten).
Aufruf:  python3 tools/make_motto.py
"""
import json
import os
import re

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "app", "src", "main", "assets", "www", "data")
LANGS = ("tr", "de", "en", "fr", "bs", "ru")

CALLS = [
    # p = nur fuer dieses Gebet (0 = Fajr)
    {"k": "call", "p": 0, "tl": "Es-salâtü hayrun mine’n-nevm", "ar": "الصَّلَاةُ خَيْرٌ مِنَ النَّوْمِ",
     "t": {"tr": "Namaz uykudan hayırlıdır", "de": "Das Gebet ist besser als der Schlaf", "en": "Prayer is better than sleep",
           "fr": "La prière est meilleure que le sommeil", "bs": "Namaz je bolji od spavanja", "ru": "Намаз лучше сна"}},
    {"k": "call", "tl": "Hayye ale’s-salâh", "ar": "حَيَّ عَلَى الصَّلَاةِ",
     "t": {"tr": "Haydi namaza", "de": "Kommt zum Gebet", "en": "Come to prayer", "fr": "Venez à la prière", "bs": "Dođite na namaz", "ru": "Спешите на намаз"}},
    {"k": "call", "tl": "Hayye ale’l-felâh", "ar": "حَيَّ عَلَى الْفَلَاحِ",
     "t": {"tr": "Haydi kurtuluşa", "de": "Kommt zum Heil", "en": "Come to success", "fr": "Venez à la félicité", "bs": "Dođite na spas", "ru": "Спешите к спасению"}},
    {"k": "call", "tl": "Kad kâmeti’s-salâh", "ar": "قَدْ قَامَتِ الصَّلَاةُ",
     "t": {"tr": "Namaz başlamıştır", "de": "Das Gebet hat begonnen", "en": "The prayer has begun", "fr": "La prière est établie", "bs": "Namaz je nastupio", "ru": "Намаз начался"}},
]
# (Sure, Vers, nur freitags zum Mittagsgebet)
VERSES = [(2, 238, False), (2, 153, False), (20, 14, False), (13, 28, False), (108, 2, False), (11, 114, False), (73, 8, False), (14, 40, False), (62, 9, True)]


def main():
    verses = []
    for s, a, fri in VERSES:
        d = json.load(open(os.path.join(ROOT, "quran", "%d.json" % s), encoding="utf-8"))
        item = {"k": "ayah", "s": s, "a": a, "ar": d["ar"][a - 1], "t": {}}
        if fri:
            item["fri"] = True
        for lang in LANGS:
            text = d[lang][a - 1]
            assert not re.search(r"\[\d+\]", text) and str(a) not in (d.get("fn") or {}).get(lang, {}), (s, a, lang)
            item["t"][lang] = text
        verses.append(item)
    # Rufe und Verse abwechselnd, der Fajr-Ruf zuerst
    general = [c for c in CALLS if "p" not in c]
    plain = [v for v in verses if not v.get("fri")]
    mixed = []
    while general or plain:
        if general:
            mixed.append(general.pop(0))
        for _ in range(2):
            if plain:
                mixed.append(plain.pop(0))
    items = [CALLS[0]] + mixed + [v for v in verses if v.get("fri")]
    out = {"note": "Rufe aus Ezan und Kamet; Koranverse unveraendert von QuranEnc.com", "ref": {"tr": "Kur’an", "de": "Koran", "en": "Qur’an", "fr": "Coran", "bs": "Kur’an", "ru": "Коран"}, "items": items}
    json.dump(out, open(os.path.join(ROOT, "motto.json"), "w", encoding="utf-8"), ensure_ascii=False, separators=(",", ":"))
    print(len(items), "Eintraege")
    for it in items:
        print(" ", it["k"], it.get("tl") or "%d:%d" % (it["s"], it["a"]), "|", it["t"]["de"][:70], "|", it["t"]["fr"][:50])


if __name__ == "__main__":
    main()
