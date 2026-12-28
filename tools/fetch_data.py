#!/usr/bin/env python3
"""Laedt die Inhalte fuer "Hadis des Tages", "Ayet des Tages" und Kandidaten fuer den Ezan-Ton.

Quellen und Bedingungen:
- HadeethEnc.com: Texte unveraendert uebernehmen, Quelle nennen.
- QuranEnc.com:  Texte unveraendert uebernehmen, Quelle und Version nennen.
- Wikimedia Commons: Lizenz je Datei wird mit abgefragt und in tools/data/commons_meta.json abgelegt.

Laeuft in GitHub Actions (siehe .github/workflows/data.yml) und schreibt die Ergebnisse ins Repository.
"""
import json
import os
import re
import subprocess
import sys
import time
import urllib.parse
import urllib.request

UA = {"User-Agent": "GebetszeitenApp/1.0 (https://github.com/memo1907fener/gebetszeiten-app)"}
LOG = []


def log(*a):
    s = " ".join(str(x) for x in a)
    print(s, flush=True)
    LOG.append(s)


def get(url, raw=False, tries=4):
    last = None
    for i in range(tries):
        try:
            req = urllib.request.Request(url, headers=UA)
            with urllib.request.urlopen(req, timeout=40) as r:
                data = r.read()
            return data if raw else json.loads(data.decode("utf-8"))
        except Exception as e:  # noqa
            last = e
            time.sleep(1.5 * (i + 1))
    log("FEHLER", url, repr(last))
    return None


# --------------------------------------------------------------------------- Hadithe
def fetch_hadith(target=366, max_candidates=2600):
    base = "https://hadeethenc.com/api/v1"
    roots = get(base + "/categories/roots/?language=en") or []
    log("HadeethEnc Kategorien:", [(c.get("id"), c.get("title"), c.get("hadeeths_count")) for c in roots])
    cands, seen = [], set()
    for c in roots:
        page = 1
        while True:
            d = get(f"{base}/hadeeths/list/?language=en&category_id={c['id']}&page={page}&per_page=50")
            if not d or not d.get("data"):
                break
            if page == 1 and not cands:
                log("Beispiel Listeneintrag:", json.dumps(d["data"][0], ensure_ascii=False)[:300], "meta:", d.get("meta"))
            for it in d["data"]:
                tr = it.get("translations") or []
                if it["id"] not in seen and "tr" in tr and "de" in tr and "en" in tr:
                    seen.add(it["id"])
                    cands.append(it["id"])
            last = int((d.get("meta") or {}).get("last_page") or page)
            if page >= last:
                break
            page += 1
            time.sleep(0.1)
    log("Kandidaten mit en/tr/de:", len(cands))
    # gleichmaessig ueber alle Kategorien streuen statt nur die ersten zu nehmen
    step = max(1, len(cands) // max_candidates)
    cands = cands[::step][:max_candidates]
    out, shown = [], False
    for hid in cands:
        if len(out) >= target:
            break
        en = get(f"{base}/hadeeths/one/?language=en&id={hid}")
        time.sleep(0.08)
        if not en:
            continue
        if not shown:
            shown = True
            log("Beispiel Einzelabruf (Felder):", sorted(en.keys()))
            log("Beispiel:", json.dumps({k: en[k] for k in ("id", "title", "hadeeth", "attribution", "grade") if k in en}, ensure_ascii=False)[:600])
        text = (en.get("hadeeth") or "").strip()
        attr = (en.get("attribution") or "").strip()
        grade = (en.get("grade") or "").strip()
        low = (attr + " " + grade).lower()
        if not text or len(text) > 430:
            continue
        glow = grade.lower()
        # nur als authentisch (sahih) eingestufte Ueberlieferungen
        if not ("authentic" in glow or "sahih" in glow or "agreed" in low):
            continue
        if "weak" in low or "fabricat" in low or "da'if" in low:
            continue
        item = {"id": str(hid), "ar": (en.get("hadeeth_ar") or "").strip(), "ar_attr": (en.get("attribution_ar") or "").strip(),
                "en": {"t": text, "a": attr, "g": grade}}
        ok = True
        for lang in ("tr", "de"):
            d = get(f"{base}/hadeeths/one/?language={lang}&id={hid}")
            time.sleep(0.08)
            t = ((d or {}).get("hadeeth") or "").strip()
            if not t or len(t) > 580:
                ok = False
                break
            item[lang] = {"t": t, "a": (d.get("attribution") or "").strip(), "g": (d.get("grade") or "").strip()}
        if ok:
            out.append(item)
    log("Hadithe ausgewaehlt:", len(out))
    return out


# --------------------------------------------------------------------------- Koranverse
VERSES = """2:152 2:153 2:186 2:201 2:216 3:8 3:92 3:134 3:139 3:173 3:185 3:200 4:86 4:110 6:17 6:54 7:23 7:56 7:199 7:204
8:2 8:46 9:51 9:119 10:57 10:62 11:6 11:114 12:87 13:11 13:28 14:7 14:40 14:41 15:9 15:49 15:99 16:18 16:90 16:97 16:125 16:128
17:24 17:36 17:53 17:70 17:80 17:82 18:10 18:46 18:110 19:96 20:14 20:25 20:114 20:132 21:35 21:83 21:87 21:107 22:77 23:1 23:2
23:115 23:118 25:63 25:74 26:80 26:88 26:89 27:62 28:24 28:77 29:45 29:69 30:21 31:14 31:17 31:18 33:21 33:41 33:56 33:70 39:10
39:53 40:60 41:30 41:34 42:30 47:7 49:10 49:12 49:13 50:16 51:56 53:39 55:13 55:60 57:4 59:18 62:9 62:10 64:11 64:16 65:3 67:2
73:8 87:14 87:15 89:27 89:28 93:5 93:11 94:5 94:6 94:7 94:8 96:1 97:1 97:3 99:7 99:8 103:2 103:3 112:1 113:1 114:1""".split()

PREFER = {"en": ["english_saheeh", "english_rwwad"], "de": ["german_bubenheim", "german_rwwad", "german_aburida"],
          "tr": ["turkish_rwwad", "turkish_shahin", "turkish_shaban"]}


def fetch_ayah():
    base = "https://quranenc.com/api/v1"
    keys, meta = {}, {}
    for lang in ("en", "de", "tr"):
        lst = get(f"{base}/translations/list/{lang}") or []
        if isinstance(lst, dict):
            lst = lst.get("translations") or lst.get("result") or []
        avail = {t.get("key"): t for t in lst if isinstance(t, dict)}
        log("QuranEnc", lang, "verfuegbar:", [(k, v.get("title"), v.get("version")) for k, v in avail.items()])
        pick = next((k for k in PREFER[lang] if k in avail), None) or (next(iter(avail)) if avail else None)
        keys[lang] = pick
        if pick:
            meta[lang] = {"key": pick, "title": avail[pick].get("title"), "version": avail[pick].get("version")}
    log("QuranEnc gewaehlt:", keys)
    out = []
    for ref in VERSES:
        s, a = ref.split(":")
        item = {"s": int(s), "a": int(a)}
        ok = True
        for lang in ("en", "de", "tr"):
            if not keys.get(lang):
                ok = False
                break
            d = get(f"{base}/translation/aya/{keys[lang]}/{s}/{a}?without_footnotes_symbols=1")
            time.sleep(0.08)
            r = (d or {}).get("result") or {}
            t = (r.get("translation") or "").strip()
            if not t or len(t) > 520:
                ok = False
                break
            item[lang] = t
            if r.get("arabic_text") and "ar" not in item:
                item["ar"] = r["arabic_text"].strip()
        if ok:
            out.append(item)
    log("Verse ausgewaehlt:", len(out), "von", len(VERSES))
    return {"meta": meta, "items": out}


# --------------------------------------------------------------------------- Ezan-Kandidaten
# Gewaehlt wurde die Aufnahme von Aaqib Azeez (Commons-Nutzer Atcovi), freigegeben unter CC0.
COMMONS = ["File:The Adhan - Muslim Call to Prayer - Aaqib Azeez.mp3"]


def fetch_audio(outdir):
    os.makedirs(outdir, exist_ok=True)
    api = "https://commons.wikimedia.org/w/api.php?action=query&format=json&prop=imageinfo&iiprop=url|size|mime|extmetadata&titles="
    d = get(api + urllib.parse.quote("|".join(COMMONS)))
    meta = []
    pages = ((d or {}).get("query") or {}).get("pages") or {}
    for i, (pid, p) in enumerate(sorted(pages.items(), key=lambda kv: kv[1].get("title", ""))):
        ii = (p.get("imageinfo") or [{}])[0]
        em = ii.get("extmetadata") or {}
        m = {"title": p.get("title"), "url": ii.get("url"), "descriptionurl": ii.get("descriptionurl"), "size": ii.get("size"), "mime": ii.get("mime")}
        for k in ("LicenseShortName", "License", "UsageTerms", "LicenseUrl", "Artist", "Credit", "AttributionRequired", "Copyrighted",
                  "ImageDescription", "DateTimeOriginal", "Restrictions", "Permission"):
            if k in em:
                m[k] = em[k].get("value")
        name = f"kandidat{i + 1}"
        m["file"] = name + ".ogg"
        meta.append(m)
        if not ii.get("url"):
            continue
        raw = get(ii["url"], raw=True)
        if not raw:
            continue
        src = os.path.join(outdir, name + ".src")
        with open(src, "wb") as f:
            f.write(raw)
        dst = os.path.join(outdir, name + ".ogg")
        r = subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", src, "-vn", "-ac", "1", "-ar", "44100", "-c:a", "libvorbis", "-q:a", "3", dst],
                           capture_output=True, text=True)
        os.remove(src)
        if r.returncode != 0:
            log("ffmpeg Fehler", name, r.stderr[-300:])
            continue
        pr = subprocess.run(["ffprobe", "-v", "error", "-show_entries", "format=duration", "-of", "default=nw=1:nk=1", dst], capture_output=True, text=True)
        m["duration_s"] = pr.stdout.strip()
        m["ogg_bytes"] = os.path.getsize(dst)
    log("Commons:", json.dumps(meta, ensure_ascii=False)[:3000])
    return meta


# --------------------------------------------------------------------------- Kurze Toene und Rufe (Wikimedia Commons)
SOUND_QUERIES = ["takbir", "tekbir", "takbeer", "adhan", "azan", "athan", "ezan", "iqama", "basmala", "bismillah", "salawat", "tasbih",
                 "Allahu akbar", "shahada", "dhikr", "tahlil", "muezzin", "call to prayer"]
SOUND_LICENSES = ("cc0", "public domain", "pd", "cc by", "cc-by")


def search_sounds(outdir, max_files=45, max_seconds=75.0):
    """Sucht frei lizenzierte kurze Aufnahmen und legt sie als Kandidaten (ogg) samt Angaben ab."""
    os.makedirs(outdir, exist_ok=True)
    seen, cands = set(), []
    for q in SOUND_QUERIES:
        url = ("https://commons.wikimedia.org/w/api.php?action=query&format=json&generator=search&gsrnamespace=6&gsrlimit=40"
               "&gsrsearch=" + urllib.parse.quote(q + " filetype:audio") + "&prop=imageinfo&iiprop=url|size|mime|extmetadata")
        d = get(url)
        pages = ((d or {}).get("query") or {}).get("pages") or {}
        log("Commons-Suche", q, len(pages))
        for p in pages.values():
            title = p.get("title") or ""
            if title in seen:
                continue
            seen.add(title)
            ii = (p.get("imageinfo") or [{}])[0]
            em = ii.get("extmetadata") or {}
            lic = (em.get("LicenseShortName") or {}).get("value", "")
            if not ii.get("url") or not str(ii.get("mime", "")).startswith(("audio/", "application/ogg")):
                continue
            if not any(lic.lower().startswith(x) for x in SOUND_LICENSES):
                continue
            if (ii.get("size") or 0) > 6 * 1024 * 1024:
                continue
            m = {"title": title, "query": q, "url": ii.get("url"), "page": ii.get("descriptionurl"), "size": ii.get("size"), "license": lic}
            for k in ("LicenseUrl", "Artist", "Credit", "AttributionRequired", "ImageDescription", "DateTimeOriginal", "UsageTerms"):
                if k in em:
                    m[k] = re.sub(r"<[^>]+>", "", str(em[k].get("value")))[:400]
            cands.append(m)
    log("Kandidaten mit freier Lizenz:", len(cands))
    kept = []
    for m in cands:
        if len(kept) >= max_files:
            break
        raw = get(m["url"], raw=True, tries=2)
        time.sleep(0.3)
        if not raw:
            continue
        name = "k%02d" % (len(kept) + 1)
        src = os.path.join(outdir, name + ".src")
        with open(src, "wb") as f:
            f.write(raw)
        pr = subprocess.run(["ffprobe", "-v", "error", "-show_entries", "format=duration", "-of", "default=nw=1:nk=1", src], capture_output=True, text=True)
        try:
            dur = float(pr.stdout.strip())
        except ValueError:
            dur = 0.0
        if dur < 1.0 or dur > max_seconds:
            os.remove(src)
            m["skipped"] = "Dauer %.1f s" % dur
            continue
        dst = os.path.join(outdir, name + ".ogg")
        r = subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", src, "-vn", "-ac", "1", "-ar", "44100", "-c:a", "libvorbis", "-q:a", "3", dst],
                           capture_output=True, text=True)
        os.remove(src)
        if r.returncode != 0:
            m["skipped"] = "ffmpeg: " + r.stderr[-120:]
            continue
        vd = subprocess.run(["ffmpeg", "-hide_banner", "-i", dst, "-af", "volumedetect", "-f", "null", "-"], capture_output=True, text=True)
        mv = re.findall(r"(mean|max)_volume: ([-0-9.]+) dB", vd.stderr)
        m.update({"file": name + ".ogg", "duration_s": round(dur, 1), "ogg_bytes": os.path.getsize(dst), "volume": dict(mv)})
        kept.append(m)
    log("Heruntergeladen:", len(kept))
    return {"kept": kept, "skipped": [m for m in cands if "skipped" in m]}


LANGS5 = ("en", "de", "tr", "fr", "bs", "ru")
KNOWN = {"tr": {"key": "turkish_rwwad", "title": "Turkish Translation - Rowwad Translation Center", "version": "1.0.4"}}
PREFER.update({"fr": ["french_montada", "french_rashid", "french_hameedullah"], "bs": ["bosnian_rwwad", "bosnian_korkut", "bosnian_mihanovich"],
               "ru": ["russian_kuliev", "russian_rwwad", "russian_aboadel"]})


def fetch_quran(data_dir):
    """Alle 114 Suren (arabischer Text und Uebersetzungen) als je eine Datei; daraus auch die Verse des Tages."""
    base = "https://quranenc.com/api/v1"
    qdir = os.path.join(data_dir, "quran")
    os.makedirs(qdir, exist_ok=True)
    keys, meta = {}, {}
    for lang in LANGS5:
        avail = {}
        for attempt in range(5):
            lst = get(f"{base}/translations/list/{lang}") or []
            if isinstance(lst, dict):
                lst = lst.get("translations") or lst.get("result") or []
            avail = {t.get("key"): t for t in lst if isinstance(t, dict)}
            if avail:
                break
            time.sleep(6)
        pick = next((k for k in PREFER[lang] if k in avail), None) or (next(iter(avail)) if avail else None)
        log("QuranEnc", lang, "->", pick, "| verfuegbar:", list(avail))
        if pick:
            keys[lang] = pick
            meta[lang] = {"key": pick, "title": avail[pick].get("title"), "version": avail[pick].get("version")}
        elif lang in KNOWN:
            # Liste nicht erreichbar: die zuletzt erfolgreich geladene Uebersetzung verwenden
            keys[lang] = KNOWN[lang]["key"]
            meta[lang] = dict(KNOWN[lang])
            log("QuranEnc", lang, "-> Rueckfall auf", keys[lang])
    counts, verses = [], {}
    for s in range(1, 115):
        out = {}
        for lang, key in keys.items():
            d = get(f"{base}/translation/sura/{key}/{s}")
            time.sleep(0.05)
            rows = (d or {}).get("result") or []
            if not rows:
                log("FEHLT Sure", s, lang)
                continue
            out[lang] = [(r.get("translation") or "").strip() for r in rows]
            # Fussnoten der Uebersetzung unveraendert mitnehmen (Schluessel: Versnummer)
            notes = {str(i + 1): (r.get("footnotes") or "").strip() for i, r in enumerate(rows) if (r.get("footnotes") or "").strip()}
            if notes:
                out.setdefault("fn", {})[lang] = notes
            if "ar" not in out:
                out["ar"] = [(r.get("arabic_text") or "").strip() for r in rows]
        n = len(out.get("ar") or [])
        counts.append(n)
        if n:
            json.dump(out, open(os.path.join(qdir, f"{s}.json"), "w", encoding="utf-8"), ensure_ascii=False, separators=(",", ":"))
        for ref in VERSES:
            rs, ra = ref.split(":")
            if int(rs) == s and int(ra) <= n:
                item = {"s": s, "a": int(ra), "ar": out["ar"][int(ra) - 1]}
                for lang in keys:
                    if lang in out and len(out[lang]) >= int(ra):
                        item[lang] = out[lang][int(ra) - 1]
                        note = (out.get("fn") or {}).get(lang, {}).get(ra)
                        if note:
                            item.setdefault("fn", {})[lang] = note
                verses[ref] = item
    log("Suren geladen:", sum(1 for c in counts if c), "Verse gesamt:", sum(counts))
    json.dump({"meta": meta, "counts": counts}, open(os.path.join(qdir, "meta.json"), "w", encoding="utf-8"), ensure_ascii=False, separators=(",", ":"))
    items = [verses[r] for r in VERSES if r in verses and all(len(verses[r].get(l, "")) <= 560 for l in keys) and all(l in verses[r] for l in ("en", "de", "tr"))]
    if items:
        json.dump({"meta": meta, "items": items, "fetched": time.strftime("%Y-%m-%d", time.gmtime())},
                  open(os.path.join(data_dir, "ayah.json"), "w", encoding="utf-8"), ensure_ascii=False, separators=(",", ":"))
    log("Verse des Tages:", len(items))


def one(hid, lang, maxlen):
    d = get(f"https://hadeethenc.com/api/v1/hadeeths/one/?language={lang}&id={hid}", tries=2)
    time.sleep(0.06)
    t = ((d or {}).get("hadeeth") or "").strip()
    if not t or len(t) > maxlen:
        return None
    return {"t": t, "a": (d.get("attribution") or "").strip(), "g": (d.get("grade") or "").strip()}, d


def add_quran_lang(data_dir, lang):
    """Ergaenzt die vorhandenen Suren-Dateien, meta.json und die Verse des Tages um eine weitere Uebersetzung."""
    base = "https://quranenc.com/api/v1"
    qdir = os.path.join(data_dir, "quran")
    avail = {}
    for attempt in range(6):
        lst = get(f"{base}/translations/list/{lang}") or []
        if isinstance(lst, dict):
            lst = lst.get("translations") or lst.get("result") or []
        avail = {t.get("key"): t for t in lst if isinstance(t, dict)}
        if avail:
            break
        time.sleep(6)
    if not avail:
        # Die nach Sprache gefilterte Liste ist manchmal leer: Gesamtliste holen und selbst filtern
        lst = get(f"{base}/translations/list") or []
        if isinstance(lst, dict):
            lst = lst.get("translations") or lst.get("result") or []
        log("QuranEnc Gesamtliste:", len(lst), "Eintraege")
        avail = {t.get("key"): t for t in lst if isinstance(t, dict)
                 and (t.get("language_iso_code") == lang or str(t.get("key") or "").startswith(PREFER[lang][0].split("_")[0] + "_"))}
    log("QuranEnc", lang, "verfuegbar:", [(k, v.get("title"), v.get("version"), v.get("language_iso_code")) for k, v in avail.items()])
    pick = next((k for k in PREFER[lang] if k in avail), None) or (next(iter(avail)) if avail else None)
    if not pick:
        # Listen nicht erreichbar: bekannte Schluessel direkt versuchen
        for k in PREFER[lang]:
            d = get(f"{base}/translation/sura/{k}/1")
            if (d or {}).get("result"):
                pick = k
                avail[k] = {"title": None, "version": None}
                log("QuranEnc", lang, "-> direkt erreichbar:", k)
                break
    if not pick:
        log("QuranEnc", lang, "-> keine Uebersetzung gefunden, Abbruch")
        return False
    log("QuranEnc", lang, "->", pick)
    loaded = {}
    for s in range(1, 115):
        rows = []
        for attempt in range(4):
            d = get(f"{base}/translation/sura/{pick}/{s}")
            rows = (d or {}).get("result") or []
            if rows:
                break
            time.sleep(4)
        time.sleep(0.05)
        path = os.path.join(qdir, f"{s}.json")
        out = json.load(open(path, encoding="utf-8"))
        if len(rows) != len(out.get("ar") or []):
            log("FEHLT oder passt nicht: Sure", s, lang, len(rows), len(out.get("ar") or []))
            return False
        loaded[s] = (out, rows)
    # erst schreiben, wenn alle 114 Suren vollstaendig da sind
    total = 0
    for s, (out, rows) in loaded.items():
        out[lang] = [(r.get("translation") or "").strip() for r in rows]
        notes = {str(i + 1): (r.get("footnotes") or "").strip() for i, r in enumerate(rows) if (r.get("footnotes") or "").strip()}
        fn = out.get("fn") or {}
        fn.pop(lang, None)
        if notes:
            fn[lang] = notes
        if fn:
            out["fn"] = fn
        total += len(rows)
        json.dump(out, open(os.path.join(qdir, f"{s}.json"), "w", encoding="utf-8"), ensure_ascii=False, separators=(",", ":"))
    info = {"key": pick, "title": avail[pick].get("title"), "version": avail[pick].get("version")}
    mpath = os.path.join(qdir, "meta.json")
    meta = json.load(open(mpath, encoding="utf-8"))
    meta["meta"][lang] = info
    json.dump(meta, open(mpath, "w", encoding="utf-8"), ensure_ascii=False, separators=(",", ":"))
    apath = os.path.join(data_dir, "ayah.json")
    ay = json.load(open(apath, encoding="utf-8"))
    n = 0
    for item in ay["items"]:
        out = loaded[item["s"]][0]
        text = out[lang][item["a"] - 1]
        if text and len(text) <= 560:
            item[lang] = text
            note = (out.get("fn") or {}).get(lang, {}).get(str(item["a"]))
            if note:
                item.setdefault("fn", {})[lang] = note
            n += 1
    ay["meta"][lang] = info
    json.dump(ay, open(apath, "w", encoding="utf-8"), ensure_ascii=False, separators=(",", ":"))
    log("Koran", lang, ": Verse", total, "| Verse des Tages mit", lang, ":", n, "von", len(ay["items"]))
    return True


def fix_quran_meta(data_dir, lang):
    """Traegt Titel und Version der Uebersetzung nach, wenn sie beim Laden nicht ermittelt werden konnten."""
    mpath = os.path.join(data_dir, "quran", "meta.json")
    meta = json.load(open(mpath, encoding="utf-8"))
    cur = meta["meta"].get(lang)
    if not cur or (cur.get("title") and cur.get("version")):
        log("Koran-Meta", lang, "unveraendert:", cur)
        return
    found = None
    for url in ("https://quranenc.com/api/v1/translations/list", "https://quranenc.com/api/v1/translations/list/" + lang,
                "https://quranenc.com/api/v1/translations/list/?language=" + lang):
        lst = get(url)
        if isinstance(lst, dict):
            log("Liste", url, "Schluessel:", list(lst)[:8])
            lst = lst.get("translations") or lst.get("result") or lst.get("data") or []
        lst = lst or []
        log("Liste", url, len(lst), "| Beispiel:", json.dumps(lst[:1], ensure_ascii=False)[:500])
        log("  Schluessel:", [t.get("key") for t in lst if isinstance(t, dict)])
        found = next((t for t in lst if isinstance(t, dict) and t.get("key") == cur["key"]), None)
        if found:
            break
    if not found:
        # Nicht in der Listen-API: Titel und Version von der Seite der Uebersetzung lesen
        want = {"ru": "Russian Translation - Rowwad Translation Center"}.get(lang)
        for url in ("https://quranenc.com/en/browse/" + cur["key"], "https://quranenc.com/en/browse/" + cur["key"] + "/1",
                    "https://old.quranenc.com/en/browse/" + cur["key"]):
            raw = get(url, raw=True, tries=2)
            if not raw:
                continue
            html = raw.decode("utf-8", "replace")
            title = re.search(r"<title>(.*?)</title>", html, re.S)
            log("Seite", url, len(html), "| title:", (title.group(1).strip()[:200] if title else None))
            for m in list(re.finditer(r"[Vv](?:ersion)?\s*:?\s*(\d+\.\d+\.\d+)", html))[:6]:
                log("  Version-Stelle:", re.sub(r"\s+", " ", html[max(0, m.start() - 160):m.end() + 40]))
            vm = re.search(r"\bV(\d+\.\d+\.\d+)\b", html)
            if want and want in html and vm:
                found = {"title": want, "version": vm.group(1)}
                break
    if not found:
        log("Koran-Meta", lang, "nicht gefunden")
        return
    info = {"key": cur["key"], "title": found.get("title"), "version": found.get("version")}
    log("Koran-Meta", lang, "->", info, "|", json.dumps(found, ensure_ascii=False)[:600])
    meta["meta"][lang] = info
    json.dump(meta, open(mpath, "w", encoding="utf-8"), ensure_ascii=False, separators=(",", ":"))
    apath = os.path.join(data_dir, "ayah.json")
    ay = json.load(open(apath, encoding="utf-8"))
    ay["meta"][lang] = info
    json.dump(ay, open(apath, "w", encoding="utf-8"), ensure_ascii=False, separators=(",", ":"))


def fetch_place_names(tdir, lang="ru"):
    """Ortsnamen in einer Sprache aus den GeoNames-Daten (CC BY 4.0): geonameid -> Namen, bevorzugter Name zuerst."""
    import io
    import zipfile
    raw = get("https://download.geonames.org/export/dump/cities1000.zip", raw=True)
    if not raw:
        return
    ids = set()
    with zipfile.ZipFile(io.BytesIO(raw)) as zf:
        with zf.open("cities1000.txt") as f:
            for line in io.TextIOWrapper(f, encoding="utf-8"):
                ids.add(line.split("\t", 1)[0])
    log("GeoNames Orte ab 1000 Einwohnern:", len(ids))
    raw = get("https://download.geonames.org/export/dump/alternateNamesV2.zip", raw=True, tries=3)
    if not raw:
        return
    log("alternateNamesV2.zip:", len(raw) // 1000000, "MB")
    names = {}
    with zipfile.ZipFile(io.BytesIO(raw)) as zf:
        with zf.open("alternateNamesV2.txt") as f:
            for line in io.TextIOWrapper(f, encoding="utf-8"):
                p = line.rstrip("\n").split("\t")
                if len(p) < 4 or p[2] != lang or p[1] not in ids:
                    continue
                flags = (p + [""] * 6)[4:8]   # bevorzugt, Kurzname, umgangssprachlich, historisch
                if flags[2] == "1" or flags[3] == "1":
                    continue
                name = p[3].strip()
                if not name or len(name) > 40 or "\t" in name or "|" in name:
                    continue
                names.setdefault(p[1], []).append((0 if flags[0] == "1" else 1, 1 if flags[1] == "1" else 0, name))
    out = os.path.join(tdir, "places_%s.tsv" % lang)
    n = 0
    with open(out, "w", encoding="utf-8") as f:
        for gid in sorted(names, key=int):
            seen, lst = set(), []
            for _, _, name in sorted(names[gid], key=lambda t: (t[0], t[1])):
                if name.lower() not in seen:
                    seen.add(name.lower())
                    lst.append(name)
            f.write(gid + "\t" + "|".join(lst[:3]) + "\n")
            n += 1
    log("Ortsnamen", lang, ":", n, "Orte ->", out, os.path.getsize(out) // 1000, "KB")


def extend_dua(data_dir, langs):
    """Ergaenzt die vorhandenen Bittgebete um weitere Sprachen, wo HadeethEnc sie anbietet."""
    path = os.path.join(data_dir, "dua.json")
    data = json.load(open(path, encoding="utf-8"))
    n = {l: 0 for l in langs}
    for item in data["items"]:
        for lang in langs:
            if lang not in item:
                r = one(item["id"], lang, 900)
                if r:
                    item[lang] = r[0]
            if lang in item:
                n[lang] += 1
    json.dump(data, open(path, "w", encoding="utf-8"), ensure_ascii=False, separators=(",", ":"))
    log("Bittgebete mit", n, "von", len(data["items"]))


def extend_hadith(data_dir, langs=("fr", "bs")):
    """Ergaenzt die vorhandene Auswahl um weitere Sprachen, wo vorhanden."""
    path = os.path.join(data_dir, "hadith.json")
    data = json.load(open(path, encoding="utf-8"))
    n = {l: 0 for l in langs}
    for item in data["items"]:
        for lang in langs:
            if lang not in item:
                r = one(item["id"], lang, 700)
                if r:
                    item[lang] = r[0]
            if lang in item:
                n[lang] += 1
    json.dump(data, open(path, "w", encoding="utf-8"), ensure_ascii=False, separators=(",", ":"))
    log("Hadithe mit", n, "von", len(data["items"]))


def fetch_dua(data_dir, target=70):
    """Bittgebete und Gedenken aus den passenden HadeethEnc-Kategorien."""
    base = "https://hadeethenc.com/api/v1"
    cats = get(base + "/categories/list/?language=en") or []
    words = ("supplicat", "dhikr", "remembrance", "du‘ā", "du'a", "invocation")
    pick = [c for c in cats if any(w in (c.get("title") or "").lower() for w in words)]
    log("Kategorien gesamt:", len(cats), "| Dua-Kategorien:", [(c.get("id"), c.get("title"), c.get("hadeeths_count")) for c in pick])
    ids, seen = [], set()
    for c in pick:
        for page in range(1, 6):
            d = get(f"{base}/hadeeths/list/?language=en&category_id={c['id']}&page={page}&per_page=50")
            if not d or not d.get("data"):
                break
            for it in d["data"]:
                tr = it.get("translations") or []
                if it["id"] not in seen and all(l in tr for l in ("en", "tr", "de")):
                    seen.add(it["id"])
                    ids.append((it["id"], c.get("title")))
            if page >= int((d.get("meta") or {}).get("last_page") or page):
                break
    log("Dua-Kandidaten:", len(ids))
    out = []
    for hid, cat in ids:
        if len(out) >= target:
            break
        r = one(hid, "en", 700)
        if not r:
            continue
        low = (r[0]["g"] + " " + r[0]["a"]).lower()
        if not ("authentic" in low or "sahih" in low or "agreed" in low) or "weak" in low:
            continue
        item = {"id": str(hid), "cat": cat, "ar": (r[1].get("hadeeth_ar") or "").strip(), "en": r[0]}
        ok = True
        for lang in ("tr", "de"):
            x = one(hid, lang, 900)
            if not x:
                ok = False
                break
            item[lang] = x[0]
        if not ok:
            continue
        for lang in ("fr", "bs", "ru"):
            x = one(hid, lang, 900)
            if x:
                item[lang] = x[0]
        out.append(item)
    log("Dua ausgewaehlt:", len(out))
    if out:
        json.dump({"source": "HadeethEnc.com", "items": out}, open(os.path.join(data_dir, "dua.json"), "w", encoding="utf-8"), ensure_ascii=False, separators=(",", ":"))


def main():
    root = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
    data_dir = os.path.join(root, "app", "src", "main", "assets", "www", "data")
    os.makedirs(data_dir, exist_ok=True)
    tdir = os.path.join(root, "tools", "data")
    os.makedirs(tdir, exist_ok=True)
    what = sys.argv[1:] or ["ru3"]
    stamp = time.strftime("%Y-%m-%d", time.gmtime())
    try:
        if "audio" in what:
            meta = fetch_audio(os.path.join(root, "build", "audio"))
            json.dump(meta, open(os.path.join(tdir, "commons_meta.json"), "w", encoding="utf-8"), ensure_ascii=False, indent=1)
        if "sounds" in what:
            res = search_sounds(os.path.join(tdir, "sounds"))
            json.dump(res, open(os.path.join(tdir, "sound_candidates.json"), "w", encoding="utf-8"), ensure_ascii=False, indent=1)
        if "ru3" in what:
            fix_quran_meta(data_dir, "ru")
        if "ru2" in what:
            fix_quran_meta(data_dir, "ru")
            fetch_place_names(tdir, "ru")
        if "ru" in what:
            add_quran_lang(data_dir, "ru")
            extend_hadith(data_dir, ("ru",))
            extend_dua(data_dir, ("ru",))
        if "quran" in what:
            fetch_quran(data_dir)
        if "dua" in what:
            fetch_dua(data_dir)
        if "hadith_ext" in what:
            extend_hadith(data_dir)
        if "hadith" in what:
            hs = fetch_hadith()
            if hs:
                json.dump({"fetched": stamp, "source": "HadeethEnc.com", "items": hs}, open(os.path.join(data_dir, "hadith.json"), "w", encoding="utf-8"),
                          ensure_ascii=False, separators=(",", ":"))
    finally:
        open(os.path.join(tdir, "fetch_log.txt"), "w", encoding="utf-8").write("\n".join(LOG) + "\n")


if __name__ == "__main__":
    main()
