#!/usr/bin/env python3
"""
منهل المسلم (سابقاً زاد المسلم) — بناء المكتبة الحديثية (الكتب الستة كاملة) في قاعدة SQLite مستقلة: hadith_library.db
وحزمة الشروح الاختيارية: hadith_sharh.db

لا يُكتب أي نص حديثي يدوياً. كل النصوص والأحكام منقولة من مصادر منشورة ومسجّلة في جدول sources،
والربط بين الروايات (التخريج الآلي والروايات المتعددة) محسوب آلياً ومُعلَّم بذلك.

usage:
  python3 tools/build_hadith_library.py --cache .cache/hadith --out out/hadith_library.db [--sharh out/hadith_sharh.db]
"""
import argparse, collections, csv, hashlib, json, os, re, sqlite3, sys, urllib.request
from concurrent.futures import ThreadPoolExecutor

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from build_content import norm, COMPANIONS  # noqa: E402

LIBRARY_VERSION = 2
RAW = "https://raw.githubusercontent.com"
COLLS = [
    # id, Arabic name, author, edition/numbering, AhmedBaset file, AbdullahNaseer file, Open-Hadith folder
    ("bukhari", "صحيح البخاري", "الإمام محمد بن إسماعيل البخاري (ت ٢٥٦هـ)",
     "ترقيم محمد فؤاد عبد الباقي / فتح الباري (٧٥٦٣)", "bukhari", "sahih-bukhari", "Sahih_Al-Bukhari/sahih_al-bukhari"),
    ("muslim", "صحيح مسلم", "الإمام مسلم بن الحجاج النيسابوري (ت ٢٦١هـ)",
     "ترقيم محمد فؤاد عبد الباقي (٣٠٣٣ حديثاً أصلياً مع الروايات المتفرعة) + المقدمة", "muslim", "sahih-muslim", "Sahih_Muslim/sahih_muslim"),
    ("abudawud", "سنن أبي داود", "الإمام سليمان بن الأشعث السجستاني (ت ٢٧٥هـ)",
     "ترقيم محمد محيي الدين عبد الحميد (٥٢٧٤)", "abudawud", "abu-dawood", "Sunan_Abu-Dawud/sunan_abu-dawud"),
    ("tirmidhi", "جامع الترمذي", "الإمام محمد بن عيسى الترمذي (ت ٢٧٩هـ)",
     "ترقيم أحمد محمد شاكر ومن أكمله (٣٩٥٦)", "tirmidhi", "al-tirmidhi", "Sunan_Al-Tirmidhi/sunan_al-tirmidhi"),
    ("nasai", "سنن النسائي (المجتبى)", "الإمام أحمد بن شعيب النسائي (ت ٣٠٣هـ)",
     "ترقيم عبد الفتاح أبو غدة (٥٧٥٨ في هذا المصدر)", "nasai", "sunan-nasai", "Sunan_Al-Nasai/sunan_al-nasai"),
    ("ibnmajah", "سنن ابن ماجه", "الإمام محمد بن يزيد ابن ماجه القزويني (ت ٢٧٣هـ)",
     "ترقيم محمد فؤاد عبد الباقي (٤٣٤١)", "ibnmajah", "ibn-e-majah", "Sunan_Ibn-Maja/sunan_ibn-maja"),
]
# أعداد مرجعية لآخر رقم في كل طبعة (للمقارنة في التقرير)
REFERENCE_MAX = {"bukhari": 7563, "muslim": 3033, "abudawud": 5274, "tirmidhi": 3956, "nasai": 5758, "ibnmajah": 4341}

SHARH = {
    "bukhari": ("فتح الباري شرح صحيح البخاري", "الحافظ ابن حجر العسقلاني (ت ٨٥٢هـ)"),
    "muslim": ("المنهاج شرح صحيح مسلم بن الحجاج", "الإمام يحيى بن شرف النووي (ت ٦٧٦هـ)"),
    "abudawud": ("عون المعبود شرح سنن أبي داود", "محمد شمس الحق العظيم آبادي (ت ١٣٢٩هـ)"),
    "tirmidhi": ("تحفة الأحوذي بشرح جامع الترمذي", "محمد عبد الرحمن المباركفوري (ت ١٣٥٣هـ)"),
    "nasai": ("حاشية السندي على سنن النسائي", "محمد بن عبد الهادي السندي (ت ١١٣٨هـ)"),
    "ibnmajah": ("حاشية السندي على سنن ابن ماجه", "محمد بن عبد الهادي السندي (ت ١١٣٨هـ)"),
}

GRADERS = {
    "Al-Albani": "محمد ناصر الدين الألباني",
    "Shuaib Al Arnaut": "شعيب الأرنؤوط",
    "Muhammad Muhyi Al-Din Abdul Hamid": "محمد محيي الدين عبد الحميد",
    "Ahmad Muhammad Shakir": "أحمد محمد شاكر",
    "Bashar Awad Maarouf": "بشار عواد معروف",
    "Abu Ghuddah": "عبد الفتاح أبو غدة",
    "Muhammad Fouad Abd al-Baqi": "محمد فؤاد عبد الباقي",
    "Zubair Ali Zai": "زبير علي زئي",
}

SOURCES = [
    ("hadith_text", "نصوص الكتب الستة وأرقامها وأحكام المحققين",
     "مأخوذة من sunnah.com عبر مستودع fawazahmed0/hadith-api (Unlicense)", f"{RAW}/fawazahmed0/hadith-api/1/editions/",
     "النص العربي الكامل بالإسناد كما في المصدر، دون حذف أو دمج. الأحكام كما ينقلها المصدر منسوبة إلى أصحابها."),
    ("hadith_books_ar", "أسماء الكتب (الأقسام) بالعربية", "AhmedBaset/hadith-json", f"{RAW}/AhmedBaset/hadith-json/main/db/by_book/the_9_books/",
     "تُطابَق مع أرقام الكتب في المصدر الأساسي."),
    ("bukhari_abwab", "أبواب صحيح البخاري", "نسخة رقمية من الطبعة السلطانية (hatemben/hadithdb)", f"{RAW}/hatemben/hadithdb/master/bukhari_sultania_copy.json",
     "عناوين الأبواب مربوطة برقم الحديث. الحديث الذي لم يرد رقمه في هذا المصدر يُلحق بالباب السابق له."),
    ("text_fill", "سد النصوص الفارغة في المصدر الأساسي", "AbdullahNaseer01/hadith-books-data", f"{RAW}/AbdullahNaseer01/hadith-books-data/main/src/",
     "لا يُستخدم إلا لنص فارغ في المصدر الأساسي، وبشرط تطابق الحديثين المجاورين في المصدرين. كل نص مسدود موسوم بذلك."),
    ("sharh", "الشروح الحديثية", "Open-Hadith-Data (mhashim6) – عمود «التفصيل»",
     f"{RAW}/mhashim6/Open-Hadith-Data/master/",
     "نُسب كل شرح إلى مؤلفه بمطابقة نصه (مثل مطلع فتح الباري في أول حديث). يُربط الشرح بالحديث آلياً بمطابقة نص الحديث، ويُعرض كما هو."),
]

SRC_FAWAZ = f"{RAW}/fawazahmed0/hadith-api/1/editions/ara-{{}}.min.json"
SRC_AB = f"{RAW}/AhmedBaset/hadith-json/main/db/by_book/the_9_books/{{}}.json"
SRC_AN = f"{RAW}/AbdullahNaseer01/hadith-books-data/main/src/{{}}.json"
SRC_HB = f"{RAW}/hatemben/hadithdb/master/bukhari_sultania_copy.json"
SRC_OH = f"{RAW}/mhashim6/Open-Hadith-Data/master/{{}}_ahadith_mushakkala_mufassala.utf8.csv"


def fetch(url, path):
    if os.path.exists(path) and os.path.getsize(path) > 0:
        return path
    os.makedirs(os.path.dirname(path), exist_ok=True)
    last = None
    for _ in range(4):
        try:
            with urllib.request.urlopen(url, timeout=300) as r, open(path + ".part", "wb") as f:
                while True:
                    b = r.read(1 << 20)
                    if not b:
                        break
                    f.write(b)
            os.replace(path + ".part", path)
            return path
        except Exception as e:  # noqa
            last = e
    raise RuntimeError(f"download failed: {url}: {last}")


LOG = []


def log(m):
    LOG.append(m)
    print(m, flush=True)


def ar(n):
    return str(n).translate(str.maketrans("0123456789", "٠١٢٣٤٥٦٧٨٩"))


# ------------------------------------------------------------------ grades
GRADE_WORDS = [
    (r"\bSahih\s*-\s*Agreed Upon\b", "صحيح – متفق عليه"), (r"\bSahih\s*-\s*Bukhari And Muslim\b", "صحيح – رواه البخاري ومسلم"),
    (r"\bAgreed Upon\b", "متفق عليه"), (r"\bVery Daif\b", "ضعيف جداً"), (r"\bIsnaad\b", "الإسناد"), (r"\bSanad\b", "السند"),
    (r"\bLighairihi\b", "لغيره"), (r"\bMauquf\b|\bMuquf\b", "موقوف"), (r"\bMaqtu\b", "مقطوع"), (r"\bMursal\b", "مرسل"),
    (r"\bShadh\b", "شاذ"), (r"\bMunkar\b", "منكر"), (r"\bMawdu\b", "موضوع"), (r"\bBatil\b", "باطل"), (r"\bMutawatir\b", "متواتر"),
    (r"\bMatn\b", "المتن"), (r"\bMalool\b", "معلول"), (r"\bHadith\b", ""), (r"\bSahih\b", "صحيح"), (r"\bHasan\b", "حسن"), (r"\bDaif\b", "ضعيف"),
    (r"\bAfter\b", "بعد"), (r"\bMukhtasar\b", "مختصراً"),
]


def grade_ar(g):
    s = g.strip()
    if s in ("", "-"):
        return None
    # «Sahih Bukhari (1023) Sahih Muslim (894)» = تخريج إلى الصحيحين
    s = re.sub(r"Sahih Bukhari\s*\(([^)]*)\)", lambda m: f"أخرجه البخاري ({m[1]})", s)
    s = re.sub(r"Sahih Muslim\s*\(([^)]*)\)", lambda m: f"أخرجه مسلم ({m[1]})", s)
    s = re.sub(r"\bSahih Bukhari\b", "على شرط البخاري", s)
    s = re.sub(r"\bSahih Muslim\b", "على شرط مسلم", s)
    for pat, rep in GRADE_WORDS:
        s = re.sub(pat, rep, s)
    s = re.sub(r"\s+", " ", s).strip(" -")
    return s


def grade_cat(g):
    s = g.lower()
    if not s.strip() or s.strip() == "-":
        return None
    if "mawdu" in s or "batil" in s:
        return "mawdu"
    if "very daif" in s:
        return "daif_jiddan"
    if "daif" in s or "munkar" in s or "shadh" in s or "malool" in s:
        return "daif"
    if "sahih" in s or "agreed upon" in s:
        return "sahih"
    if "hasan" in s:
        return "hasan"
    return "other"


def takhrij_from_grade(g):
    out = []
    for m in re.finditer(r"Sahih (Bukhari|Muslim)\s*\(([^)]*)\)", g):
        for n in re.findall(r"\d+", m[2]):
            out.append(("bukhari" if m[1] == "Bukhari" else "muslim", n))
    return out


# ------------------------------------------------------------------ narrator (الصحابي) — آلي
COMP = {norm(x): x for x in COMPANIONS.split("|")}
MORE_COMP = ("سلمان الفارسي|أبو بكرة نفيع|عمار بن ياسر|عبد الله بن عمرو|المقدام بن معدي كرب|أبو سعيد الخدري|بريدة|بريدة بن الحصيب|"
             "وائل بن حجر|عقبة بن عمرو|فضالة بن عبيد|معاذ بن أنس|أبو رافع|سعيد بن زيد|طلحة بن عبيد الله|الزبير بن العوام|"
             "عبد الرحمن بن عوف|أبو عبيدة بن الجراح|خباب بن الأرت|أم هانئ|أم حبيبة|زينب بنت جحش|صفية|جويرية|سودة|أم سليم|"
             "أنس بن مالك رضي|أبو واقد الليثي|أبو أسيد|كعب بن عجرة|حكيم بن حزام|المسور بن مخرمة|عبد الله بن جعفر|الحسن بن علي|"
             "الحسين بن علي|ابن أبي أوفى|أبو برزة الأسلمي|العرباض بن سارية|جبير بن مطعم|رفاعة بن رافع|أبو مالك|عوف بن مالك|"
             "شداد بن أوس|أبو ثعلبة الخشني|أبو قتادة الأنصاري|عبد الله بن عمر بن الخطاب|عمرو بن عوف|مالك بن الحويرث|زيد بن أرقم|"
             "سهل بن حنيف|قيس بن سعد|الأسود بن سريع|أبو اليسر|أبو الدرداء رضي|أبو طلحة|ثابت بن الضحاك|أبو هريرة رضي|أسماء بنت عميس|"
             "الربيع بنت معوذ|الشفاء|أم الفضل|عائشة أم المؤمنين|أم سلمة زوج النبي|حذيفة بن اليمان|أبو أمامة الباهلي|أبو ذر الغفاري")
for x in MORE_COMP.split("|"):
    COMP.setdefault(norm(x), x)
MARKERS = {"عن", "سمعت", "سمع", "ان", "انه", "انها", "حدثني", "اخبرني", "حدثنا", "اخبرنا", "حدثه", "اخبره"}
NAME_STOP = {"قال", "قالت", "قالا", "يقول", "تقول", "ان", "انه", "انها", "رضي", "عن", "يحدث", "يرفعه", "سمع", "سمعت", "يخبر"}


def companion(text):
    toks = text.split()
    nt = [norm(t) for t in toks]
    P = None
    for i, t in enumerate(nt):
        if t.endswith("النبي") or (t.endswith("رسول") and i + 1 < len(nt) and nt[i + 1] == "الله"):
            P = i
            break
    if P is None:
        return None
    for m in range(P - 1, max(-1, P - 16), -1):
        if nt[m] not in MARKERS:
            continue
        seg, k = [], m + 1
        while k < P and len(seg) < 6:
            if nt[k] in NAME_STOP or nt[k] == "":
                break
            seg.append(nt[k])
            if re.search(r"[،,]$", toks[k]):
                break
            k += 1
        for L in range(len(seg), 0, -1):
            n = " ".join(seg[:L])
            if n in COMP:
                return COMP[n]
            if n.endswith("ا") and n[:-1] in COMP:
                return COMP[n[:-1]]
            if n.startswith("ابا ") or n.startswith("ابي "):
                n2 = "ابو " + n[4:]
                if n2 in COMP:
                    return COMP[n2]
    return None


# ------------------------------------------------------------------ matn shingles (للتخريج الآلي والروايات)
def matn_norm(text):
    q = text.find('"')
    if q >= 0:
        body = text[q:]
    else:
        n = norm(text)
        for key in ("صلي الله عليه وسلم", "رسول الله", "النبي"):
            i = n.find(key)
            if i >= 0:
                return n[i + len(key):]
        return n[len(n) // 3:]
    return norm(body)


def shingles(n, k=4):
    w = n.split()
    if len(w) < k:
        return set()
    return {hashlib.blake2b(" ".join(w[i:i + k]).encode(), digest_size=6).digest() for i in range(len(w) - k + 1)}


# ------------------------------------------------------------------ schema
SCHEMA = """
CREATE TABLE meta(key TEXT PRIMARY KEY, value TEXT);
CREATE TABLE sources(id TEXT PRIMARY KEY, title TEXT, origin TEXT, url TEXT, notes TEXT);
CREATE TABLE collection(id TEXT PRIMARY KEY, name_ar TEXT, author TEXT, numbering TEXT, records INTEGER, max_number INTEGER,
  reference_max INTEGER, books INTEGER, chapters INTEGER, empty_texts INTEGER, filled_texts INTEGER, sharh_title TEXT, sharh_author TEXT,
  is_core INTEGER DEFAULT 1, sort INTEGER);
CREATE TABLE book(id INTEGER PRIMARY KEY, collection TEXT, num INTEGER, title_ar TEXT, title_en TEXT, first_number TEXT, last_number TEXT, records INTEGER);
CREATE INDEX book_c ON book(collection, num);
CREATE TABLE chapter(id INTEGER PRIMARY KEY, collection TEXT, book_id INTEGER, title_ar TEXT, records INTEGER, sort INTEGER);
CREATE INDEX chapter_b ON chapter(book_id, sort);
CREATE TABLE hadith(id INTEGER PRIMARY KEY, uid TEXT UNIQUE, collection TEXT, number TEXT, num_int INTEGER, seq INTEGER,
  book_id INTEGER, chapter_id INTEGER, in_book INTEGER, text TEXT, narrator TEXT, narrator_norm TEXT,
  albani TEXT, grade_summary TEXT, text_source TEXT, has_sharh INTEGER DEFAULT 0);
CREATE INDEX hadith_cn ON hadith(collection, num_int);
CREATE INDEX hadith_cs ON hadith(collection, seq);
CREATE INDEX hadith_b ON hadith(book_id, seq);
CREATE INDEX hadith_ch ON hadith(chapter_id, seq);
CREATE INDEX hadith_n ON hadith(narrator_norm);
CREATE INDEX hadith_g ON hadith(grade_summary);
CREATE TABLE grade(hadith_id INTEGER, grader TEXT, grader_ar TEXT, grade_raw TEXT, grade_ar TEXT, category TEXT);
CREATE INDEX grade_h ON grade(hadith_id);
CREATE INDEX grade_c ON grade(category, hadith_id);
CREATE TABLE xref(hadith_id INTEGER, other_id INTEGER, score REAL, kind TEXT);
CREATE INDEX xref_h ON xref(hadith_id, score DESC);
CREATE VIRTUAL TABLE hadith_fts USING fts4(norm, content="");
CREATE VIRTUAL TABLE title_fts USING fts4(norm, kind, ref, content="");
"""


def load_json(path, sig=False):
    return json.load(open(path, encoding="utf-8-sig" if sig else "utf-8"))


def build(args):
    C = args.cache
    with ThreadPoolExecutor(8) as ex:
        jobs = []
        for cid, *_r in COLLS:
            ab, an, oh = _r[3], _r[4], _r[5]
            jobs.append(ex.submit(fetch, SRC_FAWAZ.format(cid), f"{C}/fawaz/{cid}.json"))
            jobs.append(ex.submit(fetch, SRC_AB.format(ab), f"{C}/ab/{ab}.json"))
            jobs.append(ex.submit(fetch, SRC_AN.format(an), f"{C}/an/{an}.json"))
            if args.sharh:
                jobs.append(ex.submit(fetch, SRC_OH.format(oh), f"{C}/oh/{cid}.csv"))
        jobs.append(ex.submit(fetch, SRC_HB, f"{C}/hb/bukhari.json"))
        for j in jobs:
            j.result()

    if os.path.exists(args.out):
        os.remove(args.out)
    db = sqlite3.connect(args.out)
    db.executescript(SCHEMA)
    db.execute("INSERT INTO meta VALUES('library_version',?)", (str(LIBRARY_VERSION),))
    db.executemany("INSERT INTO sources VALUES(?,?,?,?,?)", SOURCES)

    # أبواب البخاري
    hb = load_json(f"{C}/hb/bukhari.json")
    bab_of = {}
    for x in hb:
        n = int(x["hadith_number"])
        cats = x.get("categories") or []
        if n not in bab_of and cats and cats[-1].startswith("باب"):
            bab_of[n] = cats[-1].strip()

    hid = 0
    all_docs = []  # (id, collection, shingles)
    rows_by_coll = {}
    for sort, (cid, name, author, numbering, abf, anf, ohf) in enumerate(COLLS, 1):
        fz = load_json(f"{C}/fawaz/{cid}.json")
        H = fz["hadiths"]
        secs = fz["metadata"]["sections"]
        ab = load_json(f"{C}/ab/{abf}.json")
        ab_titles = {int(c["id"]): (c.get("arabic") or "").strip() for c in ab["chapters"]}
        an_raw = load_json(f"{C}/an/{anf}.json")
        an = an_raw[list(an_raw)[0]]["data"]
        an_by = {}
        for r in an:
            an_by.setdefault(str(r["hadithNumber"]).strip(), r)

        # ---- إسناد الروايات التي لا تحمل رقم كتاب في المصدر إلى كتابها بحسب نطاق أرقامه
        sd = fz["metadata"]["section_details"]
        ranges = [(int(k), float(v["arabicnumber_first"]), float(v["arabicnumber_last"])) for k, v in sd.items()
                  if k != "0" and v.get("arabicnumber_last")]
        fixed_book = 0
        for x in H:
            if int(x["reference"]["book"]) == 0 and "arabicnumber" in x:
                n = float(x["arabicnumber"])
                k = next((k for k, lo, hi in ranges if lo <= n <= hi), None)
                if k is not None:
                    x["reference"]["book"] = k
                    fixed_book += 1
        if fixed_book:
            log(f"[{cid}] records assigned to their book by number range: {fixed_book}")

        # ---- books
        book_id = {}
        used_books = sorted({int(x["reference"]["book"]) for x in H})
        for b in used_books:
            recs = [x for x in H if int(x["reference"]["book"]) == b]
            t_ar = ("روايات لم يُحدَّد كتابها في المصدر" if b == 0 and cid not in ("muslim", "ibnmajah") else ab_titles.get(b) or ("المقدمة" if b == 0 else f"الكتاب {ar(b)}"))
            cur = db.execute("INSERT INTO book(collection,num,title_ar,title_en,first_number,last_number,records) VALUES(?,?,?,?,?,?,?)",
                             (cid, b, t_ar, secs.get(str(b), ""), str(recs[0].get("arabicnumber", recs[0]["hadithnumber"])),
                              str(recs[-1].get("arabicnumber", recs[-1]["hadithnumber"])), len(recs)))
            book_id[b] = cur.lastrowid

        # ---- texts (+fill empties with neighbour check)
        def num_of(x):
            return str(x.get("arabicnumber", x["hadithnumber"]))

        def aligned(x):
            r = an_by.get(num_of(x)) if cid != "muslim" else an_by.get(str(x["hadithnumber"]))
            return bool(r) and x["text"].strip() and norm(x["text"])[:35] == norm(r["hadithArabic"] or "")[:35]

        empties = filled = 0
        # مطابقة ترتيبية: موضع كل نص (غير فارغ) من المصدر الأساسي داخل مصدر ثانوي
        secondaries = [("AbdullahNaseer01", [(r.get("hadithArabic") or "").strip() for r in an]),
                       ("AhmedBaset", [(r.get("arabic") or "").strip() for r in ab["hadiths"]])]
        sec_pos = []
        for _, lst in secondaries:
            pos = {}
            for j, t in enumerate(lst):
                k = norm(t)[:60]
                if k:
                    pos[k] = None if k in pos else j  # المفاتيح المكررة غير صالحة للمطابقة
            sec_pos.append(pos)

        def fill_for(i):
            p = i - 1
            while p >= 0 and not (H[p].get("text") or "").strip():
                p -= 1
            q = i + 1
            while q < len(H) and not (H[q].get("text") or "").strip():
                q += 1
            if p < 0 or q >= len(H) or q - p > 150:
                return None
            kp, kq = norm(H[p]["text"])[:60], norm(H[q]["text"])[:60]
            for (_, lst), pos in zip(secondaries, sec_pos):
                ip, iq = pos.get(kp), pos.get(kq)
                if ip is None or iq is None or iq - ip != q - p:
                    continue
                t = lst[ip + (i - p)]
                if t:
                    return t
            return None

        # أرقام مفقودة في المصدر (صحيح مسلم): تُستنتج من ترتيب الروايات المجاورة وتُوسَم بذلك
        inferred = {}
        intro_last = int(fz["metadata"]["section_details"].get("0", {}).get("hadithnumber_last", 0) or 0) if cid == "muslim" else 0
        if cid == "muslim":
            i = 0
            while i < len(H):
                x = H[i]
                if "arabicnumber" in x or x["hadithnumber"] <= intro_last:
                    i += 1
                    continue
                j = i
                while j < len(H) and "arabicnumber" not in H[j] and H[j]["hadithnumber"] > intro_last:
                    j += 1
                a = int(float(H[i - 1]["arabicnumber"])) if i > 0 and "arabicnumber" in H[i - 1] else None
                b = int(float(H[j]["arabicnumber"])) if j < len(H) and "arabicnumber" in H[j] else None
                for k in range(i, j):
                    if a is not None and b is not None and b == a + 2:
                        inferred[k] = (a + 1, k - i + 1 if j - i > 1 else 0)
                    elif a is not None and b is not None and b - a - 1 == j - i:
                        inferred[k] = (a + 1 + (k - i), 0)
                    elif a is not None:
                        inferred[k] = (a, 90 + (k - i))
                    H[k]["reference"]["book"] = int(H[i - 1]["reference"]["book"]) if i > 0 else 0
                i = j
            log(f"[muslim] numbers inferred from neighbouring order: {len(inferred)}")

        chapter_ids = {}
        last_bab = None
        seq = 0
        coll_rows = []
        for i, x in enumerate(H):
            text = (x.get("text") or "").strip()
            src = "primary"
            if not text:
                t2 = fill_for(i)
                if not t2:
                    key = str(x["hadithnumber"]) if cid == "muslim" else num_of(x)
                    r = an_by.get(key)
                    if r and (r.get("hadithArabic") or "").strip() and ((i > 0 and aligned(H[i - 1])) and (i + 1 < len(H) and aligned(H[i + 1]))):
                        t2 = r["hadithArabic"].strip()
                if t2:
                    text, src = t2, "filled"
                    filled += 1
                else:
                    empties += 1
            num = num_of(x)
            if cid == "muslim" and i in inferred:
                nint, sub = inferred[i]
                disp = f"{nint}" + (f" ({sub})" if sub else "") + " – رقم مستنتج"
            elif cid == "muslim" and "arabicnumber" not in x:
                disp = f"المقدمة {x['hadithnumber']}"
                nint = 0
            else:
                f = float(num)
                nint = int(f)
                sub = round((f - nint) * 100) if cid == "muslim" else round((f - nint) * 10)
                disp = f"{nint}" + (f" ({sub})" if sub else "")
            b = int(x["reference"]["book"])
            if b == 0 and not text and i > 0 and int(H[i - 1]["reference"]["book"]) != 0:
                b = int(H[i - 1]["reference"]["book"])
                x["reference"]["book"] = b
            ch = None
            if cid == "bukhari" and nint:
                bab = bab_of.get(nint) or last_bab
                last_bab = bab
                if bab:
                    k = (b, bab)
                    if k not in chapter_ids:
                        cur = db.execute("INSERT INTO chapter(collection,book_id,title_ar,records,sort) VALUES(?,?,?,?,?)", (cid, book_id[b], bab, 0, len(chapter_ids) + 1))
                        chapter_ids[k] = cur.lastrowid
                    ch = chapter_ids[k]
            seq += 1
            hid += 1
            grades = x.get("grades") or []
            alb = next((g["grade"] for g in grades if g["name"] == "Al-Albani"), None)
            if cid in ("bukhari", "muslim"):
                summary = "sahihain"
            elif alb and grade_cat(alb):
                summary = grade_cat(alb)
            else:
                cats = [grade_cat(g["grade"]) for g in grades if grade_cat(g["grade"])]
                summary = collections.Counter(cats).most_common(1)[0][0] if cats else "unknown"
            nar = companion(text) if text else None
            db.execute("INSERT INTO hadith(id,uid,collection,number,num_int,seq,book_id,chapter_id,in_book,text,narrator,narrator_norm,albani,grade_summary,text_source) "
                       "VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                       (hid, f"{cid}:{x['hadithnumber']}", cid, disp, nint, seq, book_id[b], ch, x["reference"].get("hadith"),
                        text or None, nar, norm(nar) if nar else None, alb, summary, src if text else "missing"))
            for g in grades:
                if not (g.get("grade") or "").strip():
                    continue
                db.execute("INSERT INTO grade VALUES(?,?,?,?,?,?)", (hid, g["name"], GRADERS.get(g["name"], g["name"]), g["grade"].strip(),
                                                                     grade_ar(g["grade"]), grade_cat(g["grade"]) or "none"))
            if text:
                db.execute("INSERT INTO hadith_fts(docid,norm) VALUES(?,?)", (hid, norm(text)))
                sh = shingles(matn_norm(text))
                if sh:
                    all_docs.append((hid, cid, sh))
            coll_rows.append((hid, x, text))
        # فجوات طويلة لم تُسد بالمطابقة الترتيبية: تُضاف نصوص المصدر الثانوي بلا ترقيم موثق (موسومة)
        missing_idx = [i for i, (h_, x_, t_) in enumerate(coll_rows) if not t_]
        runs, cur_run = [], []
        for i in missing_idx:
            if cur_run and i != cur_run[-1] + 1:
                runs.append(cur_run); cur_run = []
            cur_run.append(i)
        if cur_run:
            runs.append(cur_run)
        sup = 0
        for run in runs:
            if len(run) < 5:
                continue
            p, q = run[0] - 1, run[-1] + 1
            if p < 0 or q >= len(H):
                continue
            kp, kq = norm(H[p]["text"])[:60], norm(H[q]["text"])[:60]
            for (sname, lst), pos in zip(secondaries, sec_pos):
                ip, iq = pos.get(kp), pos.get(kq)
                if ip is None or iq is None or not (0 < iq - ip - 1 <= len(run) + 5):
                    continue
                bk = int(H[p]["reference"]["book"])
                for k, j in enumerate(range(ip + 1, iq), 1):
                    t = lst[j]
                    if not t:
                        continue
                    hid += 1
                    seq += 1
                    db.execute("INSERT INTO hadith(id,uid,collection,number,num_int,seq,book_id,chapter_id,in_book,text,narrator,narrator_norm,albani,grade_summary,text_source) "
                               "VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                               (hid, f"{cid}:sup:{sname}:{j}", cid, f"ملحق {k} (بعد {num_of(H[p])})", 0, seq, book_id[bk], None, None, t,
                                companion(t), norm(companion(t)) if companion(t) else None, None, "unknown", "secondary_unnumbered"))
                    db.execute("INSERT INTO hadith_fts(docid,norm) VALUES(?,?)", (hid, norm(t)))
                    sh = shingles(matn_norm(t))
                    if sh:
                        all_docs.append((hid, cid, sh))
                    sup += 1
                log(f"[{cid}] gap after #{num_of(H[p])} ({len(run)} missing): added {iq - ip - 1} unnumbered texts from {sname}")
                break
        rows_by_coll[cid] = coll_rows
        for k, chid in chapter_ids.items():
            db.execute("UPDATE chapter SET records=(SELECT count(*) FROM hadith WHERE chapter_id=?) WHERE id=?", (chid, chid))
        nmax = max(int(float(num_of(x))) for x in H if cid != "muslim" or "arabicnumber" in x)
        db.execute("INSERT INTO collection(id,name_ar,author,numbering,records,max_number,reference_max,books,chapters,empty_texts,filled_texts,sharh_title,sharh_author,sort) "
                   "VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                   (cid, name, author, numbering, len(H), nmax, REFERENCE_MAX[cid], len(used_books), len(chapter_ids), empties, filled,
                    SHARH[cid][0], SHARH[cid][1], sort))
        log(f"[{cid}] records={len(H)} max#={nmax} (ref {REFERENCE_MAX[cid]}) books={len(used_books)} abwab={len(chapter_ids)} empty={empties} filled={filled}")

    # ---- تحديث أعداد الكتب وحذف الكتب الفارغة
    db.execute("UPDATE book SET records=(SELECT count(*) FROM hadith h WHERE h.book_id=book.id)")
    db.execute("DELETE FROM book WHERE records=0")
    for (cid,) in db.execute("SELECT id FROM collection").fetchall():
        db.execute("UPDATE collection SET books=(SELECT count(*) FROM book WHERE collection=?) WHERE id=?", (cid, cid))

    # ---- عناوين الكتب والأبواب للبحث بالموضوع
    for (bid, cid, t) in db.execute("SELECT id, collection, title_ar FROM book").fetchall():
        db.execute("INSERT INTO title_fts(docid,norm,kind,ref) VALUES(?,?,?,?)", (bid, norm(t), "book", cid))
    for (chid, cid, t) in db.execute("SELECT id, collection, title_ar FROM chapter").fetchall():
        db.execute("INSERT INTO title_fts(docid,norm,kind,ref) VALUES(?,?,?,?)", (1_000_000 + chid, norm(t), "chapter", cid))

    # ---- التخريج الآلي والروايات المتعددة (تشابه المتن)
    log(f"[xref] documents with matn shingles: {len(all_docs)}")
    df = collections.Counter()
    for _, _, sh in all_docs:
        df.update(sh)
    index = collections.defaultdict(list)
    for di, (_, _, sh) in enumerate(all_docs):
        for s in sh:
            if df[s] <= 40:
                index[s].append(di)
    pairs = collections.Counter()
    for posting in index.values():
        if len(posting) < 2:
            continue
        for a_i in range(len(posting)):
            for b_i in range(a_i + 1, len(posting)):
                pairs[(posting[a_i], posting[b_i])] += 1
    links = collections.defaultdict(list)
    for (a, b), c in pairs.items():
        if c < 3:
            continue
        A, B = all_docs[a][2], all_docs[b][2]
        inter = len(A & B)
        cont = inter / min(len(A), len(B))
        if cont < 0.5:
            continue
        ida, ca, idb, cb = all_docs[a][0], all_docs[a][1], all_docs[b][0], all_docs[b][1]
        kind = "same" if ca == cb else "cross"
        links[ida].append((cont, idb, kind))
        links[idb].append((cont, ida, kind))
    nlinks = 0
    for h, lst in links.items():
        lst.sort(reverse=True)
        for cont, o, kind in lst[:25]:
            db.execute("INSERT INTO xref VALUES(?,?,?,?)", (h, o, round(cont, 3), kind))
            nlinks += 1
    log(f"[xref] linked hadiths={len(links)} links={nlinks}")

    # ---- تخريج زبير علي زئي الصريح إلى الصحيحين (منسوب إليه)
    exp = 0
    num_index = {c: {r[0]: r[1] for r in db.execute("SELECT num_int, min(id) FROM hadith WHERE collection=? GROUP BY num_int", (c,))} for c in ("bukhari", "muslim")}
    for (h, raw) in db.execute("SELECT hadith_id, grade_raw FROM grade WHERE grader='Zubair Ali Zai'").fetchall():
        for coll, n in takhrij_from_grade(raw):
            o = num_index[coll].get(int(n))
            if o and not db.execute("SELECT 1 FROM xref WHERE hadith_id=? AND other_id=?", (h, o)).fetchone():
                db.execute("INSERT INTO xref VALUES(?,?,?,?)", (h, o, 1.0, "zubair"))
                db.execute("INSERT INTO xref VALUES(?,?,?,?)", (o, h, 1.0, "zubair"))
                exp += 1
    log(f"[xref] explicit takhrij links from Zubair Ali Zai grades: {exp}")

    # ---- الشروح (حزمة منفصلة)
    if args.sharh:
        csv.field_size_limit(10 ** 9)
        if os.path.exists(args.sharh):
            os.remove(args.sharh)
        sd = sqlite3.connect(args.sharh)
        sd.executescript("CREATE TABLE meta(key TEXT PRIMARY KEY, value TEXT); CREATE TABLE sharh(hadith_id INTEGER PRIMARY KEY, collection TEXT, title TEXT, text TEXT);")
        sd.execute("INSERT INTO meta VALUES('pack','hadith_sharh')")
        sd.execute("INSERT INTO meta VALUES('library_version',?)", (str(LIBRARY_VERSION),))
        for cid, *_ in COLLS:
            rows = list(csv.reader(open(f"{C}/oh/{cid}.csv", encoding="utf-8")))
            recs = rows_by_coll[cid]
            # فهرس سريع: أول ٦٠ حرفاً من النص المطبع + شنغلز لمطابقة أدق
            pre = collections.defaultdict(list)
            sh_recs = []
            for (h, x, t) in recs:
                if t:
                    n = norm(t)
                    pre[n[:50]].append((h, n))
                    sh_recs.append((h, shingles(n, 3)))
            inv = collections.defaultdict(list)
            dfc = collections.Counter()
            for h, sh in sh_recs:
                dfc.update(sh)
            for i2, (h, sh) in enumerate(sh_recs):
                for s in sh:
                    if dfc[s] <= 15:
                        inv[s].append(i2)
            matched = 0
            title = SHARH[cid][0]
            for r in rows:
                if len(r) < 3 or not r[2].strip():
                    continue
                sharh = re.sub(r"[‏‎]", "", r[2]).strip()
                n = norm(re.sub(r"[‏‎]", "", r[1]))
                hit = None
                cands = pre.get(n[:50])
                if cands and len(cands) == 1:
                    hit = cands[0][0]
                else:
                    sh = shingles(n, 3)
                    cnt = collections.Counter()
                    for s in sh:
                        for i2 in inv.get(s, ()):
                            cnt[i2] += 1
                    best = cnt.most_common(1)
                    if best:
                        i2, c = best[0]
                        hs, shb = sh_recs[i2]
                        if sh and len(sh & shb) / max(1, min(len(sh), len(shb))) >= 0.7:
                            hit = hs
                if hit and not sd.execute("SELECT 1 FROM sharh WHERE hadith_id=?", (hit,)).fetchone():
                    sd.execute("INSERT INTO sharh VALUES(?,?,?,?)", (hit, cid, title, sharh))
                    db.execute("UPDATE hadith SET has_sharh=1 WHERE id=?", (hit,))
                    matched += 1
            log(f"[sharh] {cid}: rows with commentary={sum(1 for r in rows if len(r) > 2 and r[2].strip())} matched={matched}")
        sd.commit()
        sd.execute("VACUUM")
        sd.close()

    db.execute("INSERT INTO meta VALUES('build_log',?)", ("\n".join(LOG),))
    db.commit()
    db.execute("INSERT INTO hadith_fts(hadith_fts) VALUES('optimize')")
    db.execute("INSERT INTO title_fts(title_fts) VALUES('optimize')")
    db.commit()
    db.execute("VACUUM")
    db.close()
    print("done", args.out)


if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("--cache", default=".cache/hadith")
    ap.add_argument("--out", required=True)
    ap.add_argument("--sharh")
    build(ap.parse_args())
