#!/usr/bin/env python3
"""
منهل المسلم (سابقاً زاد المسلم) — بناء قاعدة المحتوى الشرعي المحلية (zad.db) وحزمة ابن كثير (ibnkathir.db).

القاعدة الذهبية: لا يُكتب أي نص شرعي يدوياً هنا. كل نص يُجلب حرفياً من مصدر منشور
ومُسجَّل في جدول sources. السكربت يختار ويُفهرس فقط، ويتحقق آلياً من كل إحالة
(رقم آية/حديث) بمطابقة كلمة مفتاحية داخل النص، ويُسقط أي إحالة لا تتطابق ويسجلها.

usage: python3 tools/build_content.py --cache .cache --out app/src/main/assets/zad.db [--ibnkathir out/ibnkathir.db]
"""
import argparse, hashlib, json, os, re, sqlite3, sys, unicodedata, urllib.request, concurrent.futures as cf

RAW = "https://raw.githubusercontent.com"
CONTENT_VERSION = 9

SRC = {
    "quran_uthmani": f"{RAW}/fawazahmed0/quran-api/1/editions/ara-quranuthmanihaf.json",
    "quran_simple": f"{RAW}/fawazahmed0/quran-api/1/editions/ara-quransimple.json",
    "quran_info": f"{RAW}/fawazahmed0/quran-api/1/info.json",
    "nawawi": f"{RAW}/fawazahmed0/hadith-api/1/editions/ara-nawawi.json",
    "bukhari": f"{RAW}/fawazahmed0/hadith-api/1/editions/ara-bukhari.min.json",
    "muslim": f"{RAW}/fawazahmed0/hadith-api/1/editions/ara-muslim.min.json",
    "hisn": f"{RAW}/asellam/HisnElMuslim/master/hisn.json",
    "asma": f"{RAW}/anno143/99-Names-of-Allah-Asma-ul-Husna-JSON-Dataset/main/99_Names_Of_Allah.json",
}
TAFSIR = {  # key: (spa5k slug, source id)
    "muyassar": "ar-tafsir-muyassar",
    "mukhtasar": "ar-tafsir-al-mukhtasar",
    "ibnkathir": "ar-tafsir-ibn-kathir",
}

SOURCES = [
    ("quran", "القرآن الكريم – رواية حفص عن عاصم، الرسم العثماني (مصحف المدينة النبوية)",
     "مجمع الملك فهد لطباعة المصحف الشريف – بيانات «حفص العثماني» الإصدار 18 وخطه الرسمي",
     "KFGQPC Uthmanic Hafs v18 (hafsData_v18.json) عبر thetruetruth/quran-data-kfgqpc", "https://qurancomplex.gov.sa",
     "النص والأسماء وأرقام الصفحات منقولة حرفياً من ملف المجمع (يُتحقق من بصمته SHA-256 عند البناء)، ويُعرض بخط المجمع نفسه. "
     "تحقق مستقل: حروف كل الآيات مطابقة لنص Tanzil العثماني، عدا العنكبوت ٨ «جَٰهَدَاكَ» حيث يُعتمد رسم المجمع. "
     "تخطيط الأسطر (١٥ سطراً لكل صفحة) من بيانات مصحف المدينة QPC V2."),
    ("quran_simple", "نص قرآني إملائي (للبحث فقط)", "Tanzil – Quran Simple",
     "fawazahmed0/quran-api (edition: ara-quransimple)", SRC["quran_simple"],
     "يستخدم فقط لفهرسة البحث، ولا يُعرض للمستخدم بديلاً عن الرسم العثماني."),
    ("quran_meta", "بيانات المصحف (الأجزاء، الأرباع، الصفحات، السجدات)", "ترقيم مصحف المدينة",
     "fawazahmed0/quran-api info.json", SRC["quran_info"], "Unlicense"),
    ("muyassar", "التفسير الميسر", "نخبة من العلماء – مجمع الملك فهد لطباعة المصحف الشريف",
     "spa5k/tafsir_api ← QUL/Tarteel (tafsir id 38)", f"{RAW}/spa5k/tafsir_api/main/tafsir/ar-tafsir-muyassar/",
     "يُعرض كما هو دون تعديل. ملاحظة: في الإصدار الرقمي المصدر قد تظهر مقدمة السورة ملحقة بأول آية."),
    ("mukhtasar", "المختصر في تفسير القرآن الكريم", "مركز تفسير للدراسات القرآنية",
     "spa5k/tafsir_api ← QUL/Tarteel (tafsir id 251)", f"{RAW}/spa5k/tafsir_api/main/tafsir/ar-tafsir-al-mukhtasar/",
     "يتضمن مقاصد السور وفوائد الآيات كما في الأصل."),
    ("ibnkathir", "تفسير القرآن العظيم (ابن كثير)", "الحافظ ابن كثير",
     "spa5k/tafsir_api ← QUL/Tarteel (tafsir id 22)", f"{RAW}/spa5k/tafsir_api/main/tafsir/ar-tafsir-ibn-kathir/",
     "حزمة اختيارية منفصلة تُنزَّل مرة واحدة لكبر حجمها."),
    ("bukhari", "صحيح البخاري", "الإمام محمد بن إسماعيل البخاري",
     "fawazahmed0/hadith-api (ara-bukhari)", SRC["bukhari"],
     "الترقيم: ترقيم محمد فؤاد عبد الباقي / فتح الباري المعتمد في الموسوعات الحديثية. Unlicense."),
    ("muslim", "صحيح مسلم", "الإمام مسلم بن الحجاج",
     "fawazahmed0/hadith-api (ara-muslim)", SRC["muslim"],
     "الترقيم: ترقيم محمد فؤاد عبد الباقي (الرقم الصحيح هو الجزء قبل الفاصلة، والجزء بعدها لتعدد الروايات). Unlicense."),
    ("nawawi", "الأربعون النووية (42 حديثاً)", "الإمام يحيى بن شرف النووي",
     "fawazahmed0/hadith-api (ara-nawawi)", SRC["nawawi"], "النص مع تخريج النووي كما في الأصل. Unlicense."),
    ("hisn", "حصن المسلم من أذكار الكتاب والسنة", "د. سعيد بن علي بن وهف القحطاني",
     "asellam/HisnElMuslim (MIT)", SRC["hisn"],
     "النص وعدد التكرار والتخريج (ومنه الفضل ودرجة الحديث) منقولة كما وردت في الكتاب."),
    ("nawawi_wird", "ورد الإمام النووي", "دائرة الإفتاء العام – المملكة الأردنية الهاشمية",
     "كتيّب «ورد الإمام النووي» (PDF) من موقع دائرة الإفتاء العام", "https://aliftaa.jo/Photos/f5a4c131-21fb-4d8c-bccc-653e1ec66670.pdf",
     "النص منقول حرفياً من الكتيّب (tools/data/nawawi_wird.txt) دون أرقام الحواشي، وعدد التكرار كما فيه."),
    ("asma", "قائمة أسماء الله الحسنى ومواضعها في القرآن", "قائمة الأسماء المشهورة (رواية الترمذي)",
     "anno143/99-Names-of-Allah-Asma-ul-Husna-JSON-Dataset", SRC["asma"],
     "تنبيه: عدّ الأسماء التسعة والتسعين بأعيانها في رواية الترمذي مختلف في ثبوته عند المحدثين. "
     "المواضع القرآنية تحققها الأداة آلياً من نص المصحف، والشرح المعروض هو التفسير الميسر للآية."),
    ("en_sahih", "ترجمة معاني القرآن الكريم إلى الإنكليزية – Saheeh International", "Umm Muhammad (Saheeh International)",
     "Tanzil.net (en.sahih) عبر fawazahmed0/quran-api", "https://tanzil.net/trans/en.sahih",
     "تُعرض تحت الآية في الواجهة الإنكليزية أو عند تفعيلها. شروط Tanzil: الاستخدام غير التجاري مع ذكر المصدر ودون تعديل النص."),
    ("sunan", "السنن الأربع (أبو داود، الترمذي، النسائي، ابن ماجه) مع أحكام المحققين", "من المكتبة الحديثية في التطبيق",
     "انظر مصادر المكتبة الحديثية (sunnah.com وغيره)", "https://sunnah.com",
     "يُذكر حكم الحديث منسوباً إلى المحقق كما في المصدر، ولا يُنشأ أي حكم آلياً."),
    ("ibnbaz", "مجموع فتاوى ومقالات متنوعة", "الشيخ عبد العزيز بن عبد الله بن باز (ت ١٤٢٠هـ)",
     "المكتبة الشاملة (رقم 21537) عبر مشروع OpenITI", "https://github.com/OpenITI/1425AH",
     "تُنقل الفقرات حرفياً مع الإحالة إلى المجلد والصفحة."),
    ("uthaymeen", "مجموع فتاوى ورسائل الشيخ محمد بن صالح العثيمين", "الشيخ محمد بن صالح العثيمين (ت ١٤٢١هـ)",
     "المكتبة الشاملة (رقم 12293) عبر مشروع OpenITI", "https://github.com/OpenITI/1425AH",
     "تُنقل الفقرات حرفياً مع الإحالة إلى المجلد والصفحة. المجلدان ٩ و١٠ منه هما «القول المفيد على كتاب التوحيد»."),
    ("books_tawhid", "كتاب التوحيد مع شرحه «القول المفيد»", "محمد بن عبد الوهاب؛ والشرح لمحمد بن صالح العثيمين",
     "المكتبة الشاملة (11318، 12293) عبر OpenITI", "https://github.com/OpenITI/1225AH",
     "المتن من «مؤلفات الشيخ محمد بن عبد الوهاب» (جامعة الإمام). يُربط كل باب بموضع شرحه آلياً بمطابقة عنوان الباب."),
    ("books_seerah", "كتب السيرة: مختصر سيرة الرسول ﷺ، الفصول في السيرة، زاد المعاد", "محمد بن عبد الوهاب؛ ابن كثير؛ ابن قيم الجوزية",
     "المكتبة الشاملة (31465، 9241، 21713) عبر OpenITI", "https://github.com/OpenITI",
     "نصوص كاملة مقسمة على عناوين الكتب الأصلية."),
    ("adhan", "تسجيلات الأذان", "مؤذنو الحرم المكي والحرم المدني والمسجد الأقصى، والشيوخ: عبد الباسط عبد الصمد، ومشاري العفاسي، ومحمد صديق المنشاوي، ومحمود خليل الحصري، وناصر القطامي، وأذان الفجر من الحرم المكي",
     "Kiwifu/adhan-mp3 (مجموعة مفتوحة للتطبيقات الإسلامية)", "https://github.com/Kiwifu/adhan-mp3",
     "تُستخدم عند اختيار «الأذان بالصوت» في الإعدادات فقط."),
]

# ---------------------------------------------------------------- normalization
_DIAC = re.compile("[ؐ-ًؚ-ٰٟۖ-ۭ࣓-ࣿـ‌-‏]")
_MAP = str.maketrans({"آ": "ا", "أ": "ا", "إ": "ا", "ٱ": "ا", "ٲ": "ا", "ٳ": "ا",
                      "ى": "ي", "ة": "ه", "ؤ": "و", "ئ": "ي", "ی": "ي", "ک": "ك"})
_NONL = re.compile("[^ء-ي0-9a-zA-Z]+")


def ar(n) -> str:
    """أرقام عربية مشرقية للعرض."""
    return str(n).translate(str.maketrans("0123456789", "٠١٢٣٤٥٦٧٨٩"))


def norm(s: str) -> str:
    """مطابِقة تماماً لـ ArabicNormalizer.kt"""
    s = _DIAC.sub("", s or "").translate(_MAP)
    s = _NONL.sub(" ", s)
    return " ".join(s.split())


# ---------------------------------------------------------------- fetching
def fetch(url, path):
    if os.path.exists(path) and os.path.getsize(path) > 0:
        return path
    os.makedirs(os.path.dirname(path), exist_ok=True)
    for attempt in range(4):
        try:
            with urllib.request.urlopen(url, timeout=120) as r, open(path + ".part", "wb") as f:
                f.write(r.read())
            os.replace(path + ".part", path)
            return path
        except Exception as e:  # noqa
            err = e
    raise RuntimeError(f"download failed {url}: {err}")


def load(cache, key):
    return json.load(open(fetch(SRC[key], os.path.join(cache, key + ".json")), encoding="utf-8"))


def load_tafsir(cache, key):
    slug = TAFSIR[key]
    paths = {}
    with cf.ThreadPoolExecutor(12) as ex:
        futs = {ex.submit(fetch, f"{RAW}/spa5k/tafsir_api/main/tafsir/{slug}/{s}.json",
                          os.path.join(cache, "tafsir", key, f"{s}.json")): s for s in range(1, 115)}
        for f in cf.as_completed(futs):
            paths[futs[f]] = f.result()
    out = []
    for s in range(1, 115):
        for row in json.load(open(paths[s], encoding="utf-8")):
            out.append((int(row["surah"]), int(row["ayah"]), row["text"].strip()))
    return out


# ---------------------------------------------------------------- helpers
LOG = []


def log(msg):
    LOG.append(msg)
    print(msg)


SURAH_AR = None  # filled later


KFGQPC_SHA256 = "5d8bb91726e482839d0057633cb1973031e4d706fa9604eea5e08892f20ba140"  # hafsData_v18.json الرسمي
# الآيات التي يختلف فيها رسم مجمع الملك فهد عن رسم Tanzil في الحروف (الإحالة المعتمدة: مجمع الملك فهد)
KNOWN_RASM_DIFF = {(29, 8)}  # «جَٰهَدَاكَ» بالألف في مصحف المدينة
# بداية الجزء الرابع في مصحف المدينة عند «۞ كُلُّ ٱلطَّعَامِ» (آل عمران ٩٣) كما في علامة الربع في نص المجمع
JUZ_STARTS = [(1, 1), (2, 142), (2, 253), (3, 93), (4, 24), (4, 148), (5, 82), (6, 111), (7, 88), (8, 41), (9, 93), (11, 6), (12, 53),
              (15, 1), (17, 1), (18, 75), (21, 1), (23, 1), (25, 21), (27, 56), (29, 46), (33, 31), (36, 28), (39, 32), (41, 47), (46, 1),
              (51, 31), (58, 1), (67, 1), (78, 1)]


def kfgqpc_load(cache):
    """النص الرسمي لمجمع الملك فهد لطباعة المصحف الشريف (Uthmanic Hafs v18) مع التحقق من بصمة الملف."""
    raw = open(os.path.join(cache, "kfgqpc", "hafsData_v18.json"), "rb").read()
    if hashlib.sha256(raw).hexdigest() != KFGQPC_SHA256:
        raise SystemExit("KFGQPC data file hash mismatch – refusing to build")
    return json.loads(raw.decode("utf-8"))


def ayah_mark(n):
    """علامة نهاية الآية برقمها كما يرسمها خط المجمع (حرف واحد لكل رقم، U+FC00 + رقم الآية − ١، كما في ملف HTML الرسمي)."""
    return "\xa0" + chr(0xFC00 + n - 1)


def kfgqpc_text(t):
    return re.sub(r"\xa0[\u0660-\u0669]+$", "", t)


def surah_name(n):
    """اسم السورة كما في مصحف المدينة، بلا تشكيل (مع إبقاء الهمزة والمد)."""
    d = unicodedata.normalize("NFD", n)
    d = "".join(c for c in d if not ("\u064B" <= c <= "\u0652" or c == "\u0670"))
    return unicodedata.normalize("NFC", d)


def letters(t):
    d = unicodedata.normalize("NFD", t).replace("\u06CC", "\u064A").replace("\u06A9", "\u0643")
    return "".join(c for c in d if unicodedata.category(c) == "Lo" and c != "\u0621")


class Quran:
    def __init__(self, kf, simple, info):
        self.uth = {(v["sora"], v["aya_no"]): kfgqpc_text(v["aya_text"]) for v in kf}
        bas = norm("بِسْمِ اللَّهِ الرَّحْمَٰنِ الرَّحِيمِ")
        self.simple = {}
        for v in simple["quran"]:
            t = v["text"]
            n = norm(t)
            if v["verse"] == 1 and v["chapter"] not in (1, 9) and n.startswith(bas + " "):
                n = n[len(bas) + 1:]
            self.simple[(v["chapter"], v["verse"])] = n
        self.info = info

    def verify(self, s, a1, a2, kw):
        txt = " ".join(self.simple.get((s, a), "") for a in range(a1, a2 + 1))
        return bool(txt) and norm(kw) in txt

    def text(self, s, a1, a2):
        # رقم الآية بصيغة المجمع: مسافة غير منكسرة ثم الرقم، ويرسمه خط المصحف داخل زخرفة الآية
        return " ".join(self.uth[(s, a)] + ayah_mark(a) for a in range(a1, a2 + 1))


class Collection:
    def __init__(self, key, data):
        self.key = key
        self.h = [x for x in data["hadiths"] if x.get("text", "").strip()]
        self.sections = data["metadata"]["sections"]
        self.norms = [norm(x["text"]) for x in self.h]
        self.joined = "\n".join(self.norms)
        self.offsets = []
        o = 0
        for n in self.norms:
            self.offsets.append(o)
            o += len(n) + 1

    def number(self, x):
        an = str(x.get("arabicnumber", x["hadithnumber"]))
        return an.split(".")[0]

    def find(self, kw):
        k = norm(kw)
        for i, n in enumerate(self.norms):
            if k in n:
                return self.h[i]
        return None

    def find_best(self, kw):
        """أقصر رواية تحتوي العبارة (غالباً أوضح رواية مستقلة للحديث)."""
        k = norm(kw)
        best = None
        for i, n in enumerate(self.norms):
            if n.startswith("حدثناه") or n.startswith("وحدثناه") or any(v in n for v in VARIANT):
                continue
            if k in n and (best is None or len(n) < len(self.norms[best])):
                best = i
        return self.h[best] if best is not None else None

    def contains_matn(self, key):
        import bisect
        p = self.joined.find(key)
        if p < 0:
            return None
        return self.h[bisect.bisect_right(self.offsets, p) - 1]


MARKERS = {"عن", "سمعت", "سمع", "ان", "انه", "انها", "حدثني", "اخبرني", "حدثنا", "اخبرنا", "حدثه", "اخبره"}
BAD_NARR = {"ابيه", "ابيها", "رجلا", "رجل", "محمد", "صلاه", "امه", "جده", "عمه", "عبد الله", "اهله", "ناسا", "الناس", "اصحابه", "بعض اصحاب"}
NAME_STOP = {"قال", "قالت", "قالا", "يقول", "تقول", "ان", "انه", "انها", "رضي", "عن", "يحدث", "يرفعه", "سمع", "سمعت", "يخبر"}


def narrator(text):
    """الراوي الأعلى (الصحابي غالباً): آخر اسم في الإسناد قبل أول ذكر للنبي ﷺ. استخراج آلي يُعرض موسوماً بذلك."""
    toks = text.split()
    nt = [norm(t) for t in toks]
    P = None
    for i, t in enumerate(nt):
        if t.endswith("النبي") or (t.endswith("رسول") and i + 1 < len(nt) and nt[i + 1] == "الله"):
            P = i
            break
    if P is None:
        return None
    for m in range(P - 1, max(-1, P - 14), -1):
        if nt[m] not in MARKERS:
            continue
        seg = []
        k = m + 1
        while k < P and len(seg) < 5:
            if nt[k] in NAME_STOP or nt[k] == "":
                break
            seg.append(toks[k])
            if re.search(r"[،,]$", toks[k]):
                break
            k += 1
        if not seg or k >= P and not re.search(r"[،,]$", seg[-1]):
            continue
        name = re.sub(r"[،,:؛\"\u200f\-ـ]", "", " ".join(seg)).strip()
        if not name or norm(name) in ("رسول الله", "النبي"):
            continue
        if norm(name) in BAD_NARR:
            return None
        w = _DIAC.sub("", name).split()
        if norm(w[0]) in ("ابي", "ابا"):
            w[0] = "أبو"
        if norm(w[0]) == "ام" or norm(w[0]) == "امي":
            w[0] = "أم"
        return " ".join(w)
    return None


VARIANT = [norm(w) for w in ("مثل حديث", "بهذا الإسناد", "بهذا الاسناد", "نحوه", "بمثله", "بمعنى حديث", "نحو حديث", "بمثل حديث", "وساق الحديث")]


COMPANIONS = """أبو هريرة|عائشة|ابن عمر|عبد الله بن عمر|أنس|أنس بن مالك|عمر|عمر بن الخطاب|جابر|جابر بن عبد الله|ابن عباس|عبد الله بن عباس|أبو سعيد|أبو سعيد الخدري|عبد الله بن عمرو|عبد الله بن عمرو بن العاص|ابن عمرو|عبد الله بن مسعود|ابن مسعود|أبو موسى|أبو موسى الأشعري|عثمان|عثمان بن عفان|علي|علي بن أبي طالب|حكيم بن حزام|البراء|البراء بن عازب|أم سلمة|عمران بن حصين|أبو أيوب|أبو أيوب الأنصاري|معاوية|عقبة بن عامر|عبد الله بن أبي أوفى|ابن أبي أوفى|سهل بن سعد|زيد بن ثابت|النعمان بن بشير|المغيرة بن شعبة|أسامة بن زيد|أبو مسعود|أبو حميد الساعدي|أبو ذر|معاذ بن جبل|معاذ|أبو بكرة|أبو قتادة|حذيفة|جابر بن سمرة|عبادة بن الصامت|أبو الدرداء|ميمونة|حفصة|أم عطية|أسماء|أسماء بنت أبي بكر|سعد بن أبي وقاص|أبو طلحة|أبو بكر|عبد الله بن الزبير|عدي بن حاتم|أبو مالك الأشعري|صهيب|النواس بن سمعان|أبو أمامة|أبي بن كعب|زيد بن خالد الجهني|عبد الله بن زيد|رافع بن خديج|أبو جحيفة|عبد الرحمن بن سمرة|كعب بن مالك|سمرة بن جندب|جرير بن عبد الله|ثوبان|عمرو بن العاص|أبو شريح|عياض بن حمار|أبو برزة|أبو طلحة الأنصاري|ابن الزبير|عبد الله بن سلام|أبو هريرة الدوسي"""
COMP = {norm(x): x for x in COMPANIONS.split("|")}


def companion(text):
    nm = narrator(text)
    if not nm:
        return None
    n = norm(nm)
    if n not in COMP and n.endswith("ا") and n[:-1] in COMP:
        n = n[:-1]
    return COMP.get(n)


def is_saying(text):
    """حديث قولي: يسبق أولَ علامة تنصيص ذكرُ النبي ﷺ ثم «قال/يقول»."""
    q = text.find('"')
    if q < 0:
        return False
    before = norm(text[max(0, q - 90):q]).split()
    tail = " ".join(before[-9:])
    return ("رسول الله" in tail or "النبي" in tail) and before and before[-1] in ("قال", "يقول", "فقال", "وسلم")


def matn_display(text):
    i = text.find('"')
    return text[i:].strip() if i >= 0 else None


def matn(text):
    m = re.search(r'"(.+)', text, re.S)
    body = m.group(1) if m else text
    return norm(body)


# ---------------------------------------------------------------- schema
SCHEMA = """
CREATE TABLE meta(key TEXT PRIMARY KEY, value TEXT);
CREATE TABLE sources(id TEXT PRIMARY KEY, title TEXT, author TEXT, origin TEXT, url TEXT, notes TEXT);
CREATE TABLE surah(id INTEGER PRIMARY KEY, name_ar TEXT, name_en TEXT, revelation TEXT, ayah_count INTEGER, first_page INTEGER, first_juz INTEGER);
CREATE TABLE ayah(id INTEGER PRIMARY KEY, surah INTEGER, ayah INTEGER, text TEXT, norm TEXT, juz INTEGER, hizb INTEGER, rub INTEGER, page INTEGER, sajda INTEGER);
CREATE INDEX ayah_sa ON ayah(surah, ayah);
CREATE INDEX ayah_page ON ayah(page);
CREATE TABLE tafsir(surah INTEGER, ayah INTEGER, source_id TEXT, text TEXT, norm TEXT);
CREATE INDEX tafsir_sa ON tafsir(source_id, surah, ayah);
CREATE TABLE zikr_group(id INTEGER PRIMARY KEY, title TEXT, icon TEXT, note TEXT, sort INTEGER);
CREATE TABLE zikr(id INTEGER PRIMARY KEY, group_id INTEGER, subtitle TEXT, text TEXT, norm TEXT, count INTEGER, reference TEXT, source_id TEXT, kind TEXT, sort INTEGER);
CREATE INDEX zikr_g ON zikr(group_id, sort);
CREATE TABLE hadith(id INTEGER PRIMARY KEY, collection TEXT, number TEXT, text TEXT, matn TEXT, norm TEXT, narrator TEXT, topic TEXT, book_name TEXT, also_in TEXT, grade TEXT, sharh TEXT, source_id TEXT, sort INTEGER);
CREATE INDEX hadith_c ON hadith(collection, sort);
CREATE TABLE asma(id INTEGER PRIMARY KEY, name TEXT, translit TEXT, refs_json TEXT, unverified TEXT, source_id TEXT);
CREATE TABLE topic(id INTEGER PRIMARY KEY, section TEXT, parent TEXT, title TEXT, note TEXT, sort INTEGER);
CREATE TABLE topic_item(id INTEGER PRIMARY KEY, topic_id INTEGER, kind TEXT, ref TEXT, text TEXT, norm TEXT, source_id TEXT, sort INTEGER);
CREATE INDEX topic_item_t ON topic_item(topic_id, sort);
CREATE TABLE day_note(id INTEGER PRIMARY KEY, occasion TEXT, sort INTEGER, title TEXT, kind TEXT, ref TEXT, excerpt TEXT, text TEXT, link TEXT, source_id TEXT);
CREATE INDEX day_note_o ON day_note(occasion, sort);
CREATE TABLE review(item_table TEXT, item_id INTEGER, status TEXT, reviewer TEXT, date TEXT, notes TEXT);
"""

# ---------------------------------------------------------------- azkar grouping (by Hisn chapter names)
ZIKR_GROUPS = [
    ("أذكار الصباح", "sun", ["اذكار الصباح"]),
    ("أذكار المساء", "moon", ["اذكار المساء"]),
    ("أذكار النوم", "bed", ["اذكار النوم", "الدعاء اذا تقلب ليلا", "ما يفعل من راي الرؤيا"]),
    ("أذكار الاستيقاظ من النوم", "wake", ["اذكار الاستيقاظ"]),
    ("أذكار دخول المنزل والخروج منه", "home", ["الخروج من المنزل", "دخول المنزل"]),
    ("أذكار المسجد والأذان", "mosque", ["الذهاب الي المسجد", "دخول المسجد", "الخروج من المسجد", "اذكار الاذان"]),
    ("أذكار الوضوء", "water", ["الذكر قبل الوضوء", "بعد الفراغ من الوضوء"]),
    ("الأذكار بعد السلام من الصلاة", "pray", ["الاذكار بعد السلام"]),
    ("أذكار الصلاة", "pray", ["الاستفتاح", "دعاء الركوع", "الرفع من الركوع", "دعاء السجود", "الجلسه بين", "سجود التلاوه",
                            "التشهد", "بعد التشهد", "قنوت الوتر", "عقب السلام من الوتر"]),
    ("أذكار الطعام والشراب", "food", ["الضيف لصاحب الطعام", "لمن سقاه", "افطر عند اهل بيت", "باكوره الثمر", "الصائم اذا حضر", "افطار الصائم", "الصائم اذا سابه"]),
    ("الدعاء قبل الطعام وبعده", "food", ["الدعاء قبل الطعام", "الفراغ من الطعام"]),
    ("أذكار السفر", "travel", ["دعاء السفر", "دخول القريه", "المسافر للمقيم", "المقيم للمسافر", "سير السفر", "المسافر اذا اسحر", "نزل منزلا", "الرجوع من السفر"]),
    ("دعاء الركوب", "car", ["دعاء الركوب", "تعس المركوب"]),
    ("دعاء دخول السوق", "market", ["دخول السوق"]),
    ("أذكار الكرب والهم والحزن", "heart", ["الهم والحزن", "دعاء الكرب", "اتاه امر يسره او يكرهه", "حينما يقع ما لا يرضاه"]),
    ("أذكار الخوف والفزع", "shield", ["الفزع في النوم", "ما يقال عند الفزع", "لقاء العدو", "خاف ظلم السلطان", "من خاف قوما", "طرد الشيطان", "مرده الشياطين", "الوسوسه", "شك في الايمان", "الدعاء علي العدو"]),
    ("أذكار المرض والشفاء", "health", ["احس وجعا", "المريض الذي يئس", "يصيب شيئا بعينه", "ما يعوذ به الاولاد"]),
    ("دعاء زيارة المريض", "health", ["للمريض في عيادته", "فضل عياده المريض"]),
    ("أذكار الرعد والمطر والرياح", "rain", ["دعاء الريح", "دعاء الرعد", "الاستسقاء", "نزل المطر", "بعد نزول المطر", "الاستصحاء", "رؤيه الهلال"]),
    ("دعاء الاستخارة", "compass", ["الاستخاره"]),
    ("دعاء تيسير الأمور", "key", ["استصعب عليه امر"]),
    ("الاستغفار والتوبة", "repent", ["الاستغفار والتوبه", "من اذنب ذنبا"]),
    ("أدعية الرزق والدين", "rizq", ["قضاء الدين"]),
    ("أدعية الوالدين والأهل والأولاد", "family", ["تهنئه المولود", "الدعاء للمتزوج", "المتزوج وشراء", "قبل اتيان الزوجه"]),
    ("الأدعية القرآنية", "quran", []),
    ("الأدعية النبوية الجامعة", "star", []),
    ("أذكار الحج والعمرة", "kaaba", ["يلبي المحرم", "الركن الاسود", "الركن اليماني", "الصفا والمروه", "يوم عرفه", "المشعر الحرام", "رمي الجمار", "الذبح او النحر"]),
    ("يوم الجمعة والصلاة على النبي ﷺ", "friday", ["فضل الصلاه علي النبي"]),
    ("أذكار دخول الخلاء والخروج منه", "door", ["دخول الخلاء", "الخروج من الخلاء"]),
    ("أذكار المصيبة والتعزية والجنائز", "patience", ["اصيب بمصيبه", "تلقين المحتضر", "اغماض الميت", "للميت في الصلاه", "للفرط", "التعزيه", "ادخال الميت القبر", "بعد دفن", "زياره القبور"]),
    ("التسبيح والتحميد والتهليل", "tasbeeh", ["فضل التسبيح", "كيف كان النبي"]),
    ("أذكار وآداب متفرقة", "misc", None),  # catch-all for remaining Hisn chapters
]

# Quranic supplications: (surah, from, to, keyword-for-verification)
QURAN_DUAS = [
    (1, 6, 7, "اهدنا الصراط"), (2, 127, 128, "ربنا تقبل منا"), (2, 201, 201, "ربنا اتنا في الدنيا حسنه"),
    (2, 250, 250, "ربنا افرغ علينا صبرا"), (2, 285, 286, "ربنا لا تؤاخذنا"), (3, 8, 9, "ربنا لا تزغ قلوبنا"),
    (3, 16, 16, "ربنا اننا امنا"), (3, 38, 38, "رب هب لي من لدنك ذريه"), (3, 53, 53, "ربنا امنا بما انزلت"),
    (3, 147, 147, "ربنا اغفر لنا ذنوبنا واسرافنا"), (3, 191, 194, "ربنا ما خلقت هذا باطلا"), (5, 83, 83, "ربنا امنا فاكتبنا"),
    (7, 23, 23, "ربنا ظلمنا انفسنا"), (7, 47, 47, "ربنا لا تجعلنا مع القوم الظالمين"), (7, 126, 126, "ربنا افرغ علينا صبرا"),
    (7, 151, 151, "رب اغفر لي ولاخي"), (10, 85, 86, "ربنا لا تجعلنا فتنه"), (11, 47, 47, "رب اني اعوذ بك"),
    (14, 40, 41, "رب اجعلني مقيم الصلاه"), (17, 80, 80, "رب ادخلني مدخل صدق"), (18, 10, 10, "ربنا اتنا من لدنك رحمه"),
    (20, 25, 28, "رب اشرح لي صدري"), (20, 114, 114, "رب زدني علما"), (21, 83, 83, "اني مسني الضر"),
    (21, 87, 87, "لا اله الا انت سبحانك اني كنت من الظالمين"), (21, 89, 89, "رب لا تذرني فردا"),
    (23, 29, 29, "رب انزلني منزلا مباركا"), (23, 97, 98, "رب اعوذ بك من همزات الشياطين"), (23, 109, 109, "ربنا امنا فاغفر لنا"),
    (23, 118, 118, "رب اغفر وارحم"), (25, 65, 66, "ربنا اصرف عنا عذاب جهنم"), (25, 74, 74, "ربنا هب لنا من ازواجنا"),
    (26, 83, 85, "رب هب لي حكما"), (27, 19, 19, "رب اوزعني ان اشكر"), (28, 16, 16, "رب اني ظلمت نفسي فاغفر لي"),
    (28, 24, 24, "رب اني لما انزلت الي من خير فقير"), (29, 30, 30, "رب انصرني"), (37, 100, 100, "رب هب لي من الصالحين"),
    (40, 7, 9, "ربنا وسعت كل شيء رحمه"), (46, 15, 15, "رب اوزعني ان اشكر"), (59, 10, 10, "ربنا اغفر لنا ولاخواننا"),
    (60, 4, 5, "ربنا عليك توكلنا"), (66, 8, 8, "ربنا اتمم لنا نورنا"), (71, 28, 28, "رب اغفر لي ولوالدي"),
]
PARENT_DUAS = [(17, 24, 24, "رب ارحمهما"), (14, 41, 41, "ربنا اغفر لي ولوالدي"), (71, 28, 28, "رب اغفر لي ولوالدي"),
               (27, 19, 19, "وعلي والدي"), (46, 15, 15, "وعلي والدي"), (25, 74, 74, "ربنا هب لنا من ازواجنا")]
RIZQ_DUAS = [(5, 114, 114, "وارزقنا وانت خير الرازقين"), (28, 24, 24, "رب اني لما انزلت الي من خير فقير"),
             (2, 201, 201, "ربنا اتنا في الدنيا حسنه")]

# ---------------------------------------------------------------- 250 Sahihain selection
# topic -> (quota, [(collection, [book ids]) ...], optional keyword list that must appear)
HADITH_TOPICS = [
    ("الإيمان والعقيدة", 13, [("bukhari", [2, 97]), ("muslim", [1])], None),
    ("الإخلاص والنية", 12, [("bukhari", None), ("muslim", None)], ["بالنيات", "بالنيه", "النيه", "نوي", "وجه الله", "الرياء", "يرائي", "راءي", "سمع سمع الله", "ابتغاء وجه", "تبتغي بها وجه", "لا ينظر الي صوركم"]),
    ("الصلاة", 13, [("bukhari", [8, 9, 10, 19]), ("muslim", [4, 5])], None),
    ("الطهارة", 13, [("bukhari", [4, 5, 7]), ("muslim", [2])], None),
    ("الصيام", 13, [("bukhari", [30, 31, 32]), ("muslim", [13])], None),
    ("الزكاة والصدقة", 13, [("bukhari", [24]), ("muslim", [12])], None),
    ("الحج والعمرة", 13, [("bukhari", [25, 26]), ("muslim", [15])], None),
    ("الأخلاق والآداب", 13, [("bukhari", [78, 79]), ("muslim", [38, 39])], None),
    ("بر الوالدين وصلة الرحم", 12, [("bukhari", [78]), ("muslim", [45])], ["الوالدين", "والديه", "امك", "ابيك", "الرحم", "رحمه", "اباه", "امه"]),
    ("حقوق المسلمين", 12, [("bukhari", None), ("muslim", None)], ["حق المسلم", "المسلم اخو المسلم", "المسلم من سلم", "لا يؤمن احدكم حتي يحب لاخيه", "انصر اخاك", "لا تحاسدوا", "كالبنيان", "توادهم", "ان يهجر اخاه", "ستر مسلما", "عودوا المريض", "اطعموا الجائع"]),
    ("المعاملات", 13, [("bukhari", [34, 43, 46]), ("muslim", [21, 22])], None),
    ("الرحمة والتسامح", 12, [("bukhari", None), ("muslim", None)], ["الراحمون", "ارحموا", "يرحم الله من", "لا يرحم", "من لا يرحم", "الرفق", "رفيق", "سمحا", "تجاوزوا", "يسروا", "رحمته", "الرحماء", "رحم الله رجلا"]),
    ("الصبر والابتلاء", 12, [("bukhari", None), ("muslim", None)], ["صبر", "يصبر", "الصبر", "الصابر", "فليصبر", "مصيبه", "تصيبه", "يصيب المسلم", "البلاء", "نصب ولا وصب", "الصدمه الاولي", "عجبا لامر المؤمن"]),
    ("التوبة والاستغفار", 12, [("bukhari", None), ("muslim", None)], ["توب", "يتوب", "اتوب", "تاب", "التوبه", "استغفر", "يستغفر", "استغفروا", "اغفر لي", "فاغفر", "يغفر", "سيد الاستغفار", "افرح بتوبه"]),
    ("الجنة والنار", 12, [("bukhari", [81, 59]), ("muslim", [53, 52])], ["الجنه", "النار"]),
    ("اليوم الآخر", 12, [("bukhari", [81, 92]), ("muslim", [52, 54])], ["القيامه", "الساعه", "الحساب", "يحشر"]),
    ("الدعاء والذكر", 13, [("bukhari", [80]), ("muslim", [48])], None),
    ("طلب العلم", 12, [("bukhari", [3]), ("muslim", [47])], None),
    ("حسن الخلق", 12, [("bukhari", None), ("muslim", None)], ["حسن الخلق", "احسنكم اخلاقا", "خلقا", "الحياء", "الصدق", "يصدق", "البر"]),
    ("الأسرة والحياة الاجتماعية", 13, [("bukhari", [67, 69, 78]), ("muslim", [16, 45])], ["امراه", "زوج", "اهله", "النساء", "اليتيم", "الجار", "جاره", "ولده"]),
]
BOOK_AR = {
    ("bukhari", 2): "كتاب الإيمان", ("bukhari", 3): "كتاب العلم", ("bukhari", 4): "كتاب الوضوء", ("bukhari", 5): "كتاب الغسل",
    ("bukhari", 7): "كتاب التيمم", ("bukhari", 8): "كتاب الصلاة", ("bukhari", 9): "كتاب مواقيت الصلاة", ("bukhari", 10): "كتاب الأذان",
    ("bukhari", 11): "كتاب الجمعة", ("bukhari", 19): "كتاب التهجد", ("bukhari", 23): "كتاب الجنائز", ("bukhari", 24): "كتاب الزكاة",
    ("bukhari", 25): "كتاب الحج", ("bukhari", 26): "كتاب العمرة", ("bukhari", 30): "كتاب الصوم", ("bukhari", 31): "كتاب صلاة التراويح",
    ("bukhari", 32): "كتاب فضل ليلة القدر", ("bukhari", 34): "كتاب البيوع", ("bukhari", 43): "كتاب في الاستقراض", ("bukhari", 46): "كتاب المظالم",
    ("bukhari", 59): "كتاب بدء الخلق", ("bukhari", 67): "كتاب النكاح", ("bukhari", 69): "كتاب النفقات", ("bukhari", 75): "كتاب المرضى",
    ("bukhari", 78): "كتاب الأدب", ("bukhari", 79): "كتاب الاستئذان", ("bukhari", 80): "كتاب الدعوات", ("bukhari", 81): "كتاب الرقاق",
    ("bukhari", 92): "كتاب الفتن", ("bukhari", 97): "كتاب التوحيد",
    ("muslim", 1): "كتاب الإيمان", ("muslim", 2): "كتاب الطهارة", ("muslim", 4): "كتاب الصلاة", ("muslim", 5): "كتاب المساجد ومواضع الصلاة",
    ("muslim", 11): "كتاب الجنائز", ("muslim", 12): "كتاب الزكاة", ("muslim", 13): "كتاب الصيام", ("muslim", 15): "كتاب الحج",
    ("muslim", 16): "كتاب النكاح", ("muslim", 21): "كتاب البيوع", ("muslim", 22): "كتاب المساقاة", ("muslim", 38): "كتاب الآداب",
    ("muslim", 39): "كتاب السلام", ("muslim", 45): "كتاب البر والصلة والآداب", ("muslim", 47): "كتاب العلم",
    ("muslim", 48): "كتاب الذكر والدعاء والتوبة والاستغفار", ("muslim", 50): "كتاب التوبة", ("muslim", 52): "كتاب صفة القيامة والجنة والنار",
    ("muslim", 53): "كتاب الجنة وصفة نعيمها وأهلها", ("muslim", 54): "كتاب الفتن وأشراط الساعة", ("muslim", 55): "كتاب الزهد والرقائق",
}
SOFT = {"الإيمان والعقيدة": ["ايمان", "يؤمن", "الاسلام", "لا اله الا الله"], "الصلاة": ["صلا"], "الطهارة": ["وضوء", "توضا", "غسل", "طهور", "تيمم"],
        "الصيام": ["صوم", "صيام", "رمضان", "صائم"], "الزكاة والصدقة": ["صدق", "زكا", "انفق"], "الحج والعمرة": ["حج", "عمره", "محرم", "احرام", "طواف", "عرفه"],
        "المعاملات": ["بيع", "باع", "اشتر", "دين", "ربا", "تبايع"], "الدعاء والذكر": ["اللهم", "دعا", "ذكر", "سبحان"], "طلب العلم": ["علم", "فقه", "القران"],
        "الأخلاق والآداب": ["سلام", "يسلم", "استئذان", "الحياء", "الجار", "الكلم", "يقل خيرا"]}
COLL_AR = {"bukhari": "صحيح البخاري", "muslim": "صحيح مسلم"}


PHRASE_LOG = []


def select_curated(colls):
    sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
    from hadith_selection import SELECTION
    chosen, used_ids, sigs = [], set(), []
    for topic, quota, phrases in SELECTION:
        got = 0
        for ph in phrases:
            if got >= quota:
                break
            order = ["muslim", "bukhari"] if ph.startswith("m:") else ["bukhari", "muslim"]
            ph = ph[2:] if ph.startswith("m:") else ph
            hit = None
            for ck in order:
                x = colls[ck].find_best(ph)
                if x is not None:
                    hit = (ck, x)
                    break
            if hit is None:
                log(f"[hadith] not found: {topic} / {ph}")
                continue
            ck, x = hit
            if (ck, x["hadithnumber"]) in used_ids:
                continue
            sig = set(matn(x["text"]).split()[:10])
            if any(len(sig & k) >= 7 for k in sigs):
                log(f"[hadith] duplicate skipped: {ph}")
                continue
            used_ids.add((ck, x["hadithnumber"]))
            sigs.append(sig)
            oth = "muslim" if ck == "bukhari" else "bukhari"
            dup = colls[oth].find_best(ph)
            also = f"{COLL_AR[oth]} ({colls[oth].number(dup)})" if dup is not None else None
            nar = companion(x["text"])
            chosen.append((topic, ck, x["reference"]["book"], x, norm(x["text"]), nar, also))
            PHRASE_LOG.append((topic, ph, ck, colls[ck].number(x)))
            got += 1
        if got < quota:
            log(f"[hadith] curated topic {topic}: {got}/{quota}")
    return chosen


def select_hadith(colls):
    import collections
    other = {"bukhari": "muslim", "muslim": "bukhari"}
    freq = collections.Counter()
    for c in colls.values():
        for x in c.h:
            nm = narrator(x["text"])
            if nm:
                freq[norm(nm)] += 1
    cands_all = {}
    for ck, c in colls.items():
        lst = []
        for x, n in zip(c.h, c.norms):
            nar = companion(x["text"])
            if not nar:
                continue
            if not is_saying(x["text"]) or any(v in n for v in VARIANT):
                continue  # نفضّل الأحاديث القولية المصرّح فيها بقول النبي ﷺ
            m = matn(x["text"])
            if not (50 <= len(m) <= 380) or len(n) > 1100:
                continue
            dup = None
            if len(m) >= 70:
                w1, w2 = m[len(m) // 5: len(m) // 5 + 30], m[len(m) * 3 // 5: len(m) * 3 // 5 + 30]
                d1 = colls[other[ck]].contains_matn(w1)
                if d1 is not None and w2 in norm(d1["text"]):
                    dup = d1
            lst.append((0 if dup is not None else 1, len(m), ck, x["reference"]["book"], x, n, m, nar, dup))
        lst.sort(key=lambda t: (t[0], t[1] > 260, t[4]["hadithnumber"]))
        cands_all[ck] = lst
    chosen, keys = [], []
    for topic, quota, sources, kws in HADITH_TOPICS:
        kwn = [norm(k) for k in kws] if kws else None
        soft = [norm(k) for k in SOFT.get(topic, [])]
        pools = [sorted([c for c in cands_all[ck] if (books is None or c[3] in books) and (kwn is None or any((" " + k) in (" " + c[6]) for k in kwn))],
                        key=lambda c: (0 if (not soft or any((" " + k) in (" " + c[6]) for k in soft)) else 1,) + (c[0], c[1] > 260, c[4]["hadithnumber"]))
                 for ck, books in sources]
        picked, idx = [], [0] * len(pools)
        while len(picked) < quota and any(idx[i] < len(pools[i]) for i in range(len(pools))):
            for i, pool in enumerate(pools):
                while idx[i] < len(pool):
                    _, _, ck, book, x, n, m, nar, dup = pool[idx[i]]
                    idx[i] += 1
                    sig = set(m.split()[:10])
                    if any(len(sig & k) >= 6 for k in keys):
                        continue
                    keys.append(sig)
                    also = None
                    if dup is not None:
                        also = f"{COLL_AR[other[ck]]} ({colls[other[ck]].number(dup)})"
                        keys.append(set(matn(dup["text"]).split()[:10]))
                    picked.append((topic, ck, book, x, n, nar, also))
                    break
                if len(picked) >= quota:
                    break
        if len(picked) < quota:
            log(f"[hadith] topic {topic}: only {len(picked)}/{quota}")
        chosen.extend(picked)
    return chosen


# ---------------------------------------------------------------- texts-only topic pages
# item kinds: ("q", s, a1, a2, kw) Quran verses ; ("b"/"m", kw) first hadith in Bukhari/Muslim containing kw ;
# ("z", hisn chapter substring) Hisn al-Muslim entries ; ("n", nawawi number)
AQEEDAH = [
    ("أركان الإيمان", [("q", 2, 285, 285, "امن الرسول بما انزل اليه"), ("q", 4, 136, 136, "امنوا بالله ورسوله"),
                      ("m", "ان تؤمن بالله وملائكته وكتبه ورسله واليوم الاخر"), ("n", 2)]),
    ("الإيمان بالله ومعنى التوحيد", [("q", 112, 1, 4, "قل هو الله احد"), ("q", 2, 255, 255, "الله لا اله الا هو الحي القيوم"),
                                   ("q", 21, 25, 25, "انه لا اله الا انا فاعبدون")]),
    ("توحيد الربوبية", [("q", 1, 2, 2, "الحمد لله رب العالمين"), ("q", 10, 31, 31, "قل من يرزقكم"), ("q", 39, 62, 62, "الله خالق كل شيء")]),
    ("توحيد الألوهية", [("q", 1, 5, 5, "اياك نعبد واياك نستعين"), ("q", 16, 36, 36, "ان اعبدوا الله واجتنبوا الطاغوت"),
                        ("b", "حق الله على العباد")]),
    ("أسماء الله الحسنى وصفاته", [("q", 7, 180, 180, "ولله الاسماء الحسني"), ("q", 42, 11, 11, "ليس كمثله شيء"),
                                 ("q", 59, 22, 24, "هو الله الذي لا اله الا هو"), ("b", "ان لله تسعه وتسعين اسما")]),
    ("معنى الشهادتين", [("q", 3, 18, 18, "شهد الله انه لا اله الا هو"), ("q", 47, 19, 19, "فاعلم انه لا اله الا الله"),
                        ("q", 48, 29, 29, "محمد رسول الله"), ("b", "بني الاسلام علي خمس")]),
    ("معنى العبادة", [("q", 51, 56, 56, "وما خلقت الجن والانس الا ليعبدون"), ("q", 6, 162, 163, "قل ان صلاتي ونسكي")]),
    ("الإخلاص", [("q", 98, 5, 5, "مخلصين له الدين"), ("b", "انما الاعمال بالنيات"), ("m", "انا اغني الشركاء عن الشرك")]),
    ("الشرك وأنواعه", [("q", 4, 48, 48, "ان الله لا يغفر ان يشرك به"), ("q", 31, 13, 13, "ان الشرك لظلم عظيم"),
                       ("b", "اجتنبوا السبع الموبقات")]),
    ("النفاق", [("q", 4, 145, 145, "ان المنافقين في الدرك الاسفل"), ("b", "ايه المنافق ثلاث")]),
    ("الكفر والتحذير من التكفير", [("q", 16, 106, 106, "الا من اكره وقلبه مطمئن بالايمان"),
                                   ("b", "اذا قال الرجل لاخيه يا كافر")]),
    ("الإيمان بالملائكة", [("q", 66, 6, 6, "لا يعصون الله ما امرهم"), ("m", "خلقت الملائكه من نور")]),
    ("الإيمان بالكتب والرسل", [("q", 3, 3, 4, "نزل عليك الكتاب بالحق"), ("q", 33, 40, 40, "وخاتم النبيين"), ("q", 2, 136, 136, "قولوا امنا بالله")]),
    ("الإيمان بالقدر", [("q", 54, 49, 49, "انا كل شيء خلقناه بقدر"), ("m", "كتب الله مقادير الخلائق")]),
    ("علامات الساعة", [("q", 47, 18, 18, "فقد جاء اشراطها"), ("b", "من اشراط الساعه ان يرفع العلم")]),
    ("البعث والحساب", [("q", 64, 7, 7, "زعم الذين كفروا ان لن يبعثوا"), ("q", 99, 7, 8, "مثقال ذره"), ("b", "من نوقش الحساب عذب")]),
    ("الجنة والنار", [("q", 3, 133, 133, "وسارعوا الي مغفره من ربكم"), ("b", "حجبت النار بالشهوات"),
                      ("b", "اعددت لعبادي الصالحين ما لا عين رات")]),
    ("التوبة والمغفرة", [("q", 39, 53, 53, "لا تقنطوا من رحمه الله"), ("q", 66, 8, 8, "توبه نصوحا"), ("m", "ان الله عز وجل يبسط يده بالليل")]),
]
FIQH = [
    ("الطهارة", "أنواع المياه", [("q", 25, 48, 48, "ماء طهورا"), ("q", 8, 11, 11, "وينزل عليكم من السماء ماء ليطهركم")]),
    ("الطهارة", "النجاسات والتطهر منها", [("b", "لا يبولن احدكم في الماء الدائم"), ("b", "اذا شرب الكلب في اناء احدكم فليغسله سبعا")]),
    ("الطهارة", "فرائض الوضوء وصفته", [("q", 5, 6, 6, "اذا قمتم الي الصلاه فاغسلوا وجوهكم"), ("b", "فافرغ علي كفيه ثلاث مرار"),
                                     ("b", "لا تقبل صلاه من احدث حتي يتوضا")]),
    ("الطهارة", "نواقض الوضوء", [("b", "لا ينصرف حتي يسمع صوتا او يجد ريحا"), ("q", 4, 43, 43, "او جاء احد منكم من الغائط")]),
    ("الطهارة", "الغسل وأسبابه وصفته", [("q", 5, 6, 6, "وان كنتم جنبا فاطهروا"), ("b", "كان اذا اغتسل من الجنابه بدا فغسل يديه")]),
    ("الطهارة", "التيمم", [("q", 4, 43, 43, "فتيمموا صعيدا طيبا"), ("b", "انما كان يكفيك")]),
    ("الطهارة", "المسح على الخفين", [("b", "دعهما فاني ادخلتهما طاهرتين")]),
    ("الطهارة", "الحيض والنفاس", [("q", 2, 222, 222, "ويسالونك عن المحيض"), ("b", "اليس اذا حاضت لم تصل ولم تصم")]),
    ("الصلاة", "فرض الصلاة ومواقيتها", [("q", 4, 103, 103, "كتابا موقوتا"), ("q", 2, 238, 238, "حافظوا علي الصلوات"), ("q", 17, 78, 78, "اقم الصلاه لدلوك الشمس")]),
    ("الصلاة", "صفة الصلاة", [("b", "صلوا كما رايتموني اصلي"), ("b", "ارجع فصل فانك لم تصل"), ("z", "دعاء الاستفتاح"), ("z", "دعاء الركوع"), ("z", "دعاء السجود"), ("z", "التشهد")]),
    ("الصلاة", "صلاة الجماعة والإمامة", [("b", "صلاه الجماعه تفضل صلاه الفذ"), ("m", "يؤم القوم اقرؤهم لكتاب الله")]),
    ("الصلاة", "المسبوق", [("b", "فما ادركتم فصلوا وما فاتكم فاتموا")]),
    ("الصلاة", "قضاء الصلوات الفائتة", [("R", "uthaymeen", "سئل فضيله الشيخ - حفظه الله - عن من ترك الصلاه عمدا ثم تاب هل يقضي ما ترك", "وبهذا نرجو ان الله تعالي يعفو عنه ويغفر له ما ترك من صلاه، والله الموفق"),
                                        ("R", "ibnbaz", "س: الاخ: م. ب - من دمشق في سوريا يقول في سؤاله", "نسال الله ان يحفط علي المسلمين دينهم، وان يهدي ضالهم الي الحق، انه سميع مجيب")]),
    ("الصلاة", "سجود السهو", [("R", "uthaymeen", "فان كثيرا من الناس يجهلون كثيرا من احكام سجود السهو في الصلاه", "وصلي الله وسلم علي نبينا محمد، وعلي اله، وصحبه اجمعين"),
                              ("m", "اذا شك احدكم في صلاته")]),
    ("الصلاة", "صلاة الجمعة", [("q", 62, 9, 10, "اذا نودي للصلاه من يوم الجمعه"), ("b", "من اغتسل يوم الجمعه غسل الجنابه")]),
    ("الصلاة", "صلاة العيدين", [("b", "يخرج يوم الفطر والاضحي الي المصلي")]),
    ("الصلاة", "صلاة المريض", [("b", "صل قائما فان لم تستطع فقاعدا"), ("q", 2, 286, 286, "لا يكلف الله نفسا الا وسعها")]),
    # ---- السنن والنوافل: نصوص من الكتب الستة؛ ما كان من السنن الأربع يُعرض بحكم المحققين
    ("السنن والنوافل", "السنن الرواتب: فضلها وعددها", [("L", "muslim", "ثنتي عشره ركعه تطوعا غير فريضه"), ("L", "tirmidhi", "اربعا قبل الظهر وركعتين بعدها وركعتين بعد المغرب"),
                                                       ("L", "bukhari", "حفظت من النبي صلي الله عليه وسلم عشر ركعات")]),
    ("السنن والنوافل", "سنة الفجر", [("L", "bukhari", "اشد منه تعاهدا علي ركعتي الفجر"), ("L", "muslim", "ركعتا الفجر خير من الدنيا وما فيها"),
                                    ("L", "bukhari", "يخفف الركعتين اللتين قبل صلاه الصبح"), ("L", "muslim", "قرا في ركعتي الفجر قل يا ايها الكافرون")]),
    ("السنن والنوافل", "سنة الظهر", [("L", "bukhari", "كان لا يدع اربعا قبل الظهر"), ("L", "tirmidhi", "من حافظ علي اربع ركعات قبل الظهر واربع بعدها"),
                                    ("L", "bukhari", "حفظت من النبي صلي الله عليه وسلم عشر ركعات")]),
    ("السنن والنوافل", "السنة قبل العصر", [("L", "abudawud", "رحم الله امرا صلي قبل العصر اربعا"), ("L", "bukhari", "بين كل اذانين صلاه")]),
    ("السنن والنوافل", "سنة المغرب", [("L", "bukhari", "صلوا قبل صلاه المغرب"), ("L", "bukhari", "حفظت من النبي صلي الله عليه وسلم عشر ركعات")]),
    ("السنن والنوافل", "سنة العشاء والوتر", [("L", "bukhari", "حفظت من النبي صلي الله عليه وسلم عشر ركعات"), ("b", "اجعلوا اخر صلاتكم بالليل وترا"), ("z", "قنوت الوتر")]),
    ("السنن والنوافل", "صلاة الضحى", [("L", "bukhari", "اوصاني خليلي بثلاث"), ("L", "muslim", "يصبح علي كل سلامي من احدكم صدقه"),
                                     ("L", "muslim", "صلاه الاوابين حين ترمض الفصال"), ("L", "muslim", "يصلي الضحي اربعا ويزيد ما شاء الله")]),
    ("السنن والنوافل", "قيام الليل والتهجد", [("q", 17, 79, 79, "ومن الليل فتهجد به نافله لك"), ("q", 73, 1, 4, "قم الليل الا قليلا"),
                                             ("L", "muslim", "افضل الصلاه بعد الفريضه صلاه الليل"), ("L", "bukhari", "صلاه الليل مثني مثني"),
                                             ("L", "bukhari", "ينزل ربنا تبارك وتعالي كل ليله الي السماء الدنيا"),
                                             ("L", "bukhari", "يزيد في رمضان ولا في غيره علي احدي عشره ركعه")]),
    ("السنن والنوافل", "صلاة الاستخارة", [("L", "bukhari", "يعلمنا الاستخاره في الامور كلها"), ("z", "الاستخاره")]),
    # ---- صلاة المسافر
    ("صلاة المسافر", "قصر الصلاة في السفر", [("R", "uthaymeen_arkan", "صلاه المسافر ركعتان من حين ان يخرج من بلده الي ان يرجع اليه", "لان الله يحب ان تؤتي رخصه، والحمد لله رب العالمين"),
                                             ("q", 4, 101, 101, "فليس عليكم جناح ان تقصروا من الصلاه"),
                                             ("L", "bukhari", "فرضت ركعتين فاقرت صلاه السفر"), ("L", "muslim", "صدقه تصدق الله بها عليكم فاقبلوا صدقته"),
                                             ("L", "bukhari", "فكان لا يزيد في السفر علي ركعتين"),
                                             ("F", "ibnbaz", "كان النبي صلي الله عليه وسلم اذا سافر يصلي الظهر ركعتين", "فكان يتركها في السفر عليه الصلاه والسلام")]),
    ("صلاة المسافر", "الجمع بين الصلاتين", [("L", "bukhari", "اذا ارتحل قبل ان تزيغ الشمس اخر الظهر الي وقت العصر"),
                                            ("L", "bukhari", "يجمع بين المغرب والعشاء اذا جد به السير"),
                                            ("b", "يجمع بين صلاه الظهر والعصر اذا كان علي ظهر سير")]),
    ("صلاة المسافر", "مسافة القصر ومدة الإقامة", [("L", "muslim", "اذا خرج مسيره ثلاثه اميال او ثلاثه فراسخ"),
                                                  ("L", "bukhari", "اقام النبي صلي الله عليه وسلم تسعه عشر يقصر"),
                                                  ("L", "bukhari", "خرجنا مع النبي صلي الله عليه وسلم من المدينه الي مكه فكان يصلي ركعتين ركعتين"),
                                                  ("F", "ibnbaz", "السفر هو ما اعتبر سفرا عرفا ومقداره علي سبيل التقريب", "ولو زادت اقامته علي اربعه ايام"),
                                                  ("F", "uthaymeen", "من العلماء من يري ان مسافه القصر بالمساحه", "لانه الاصل")]),
    ("الصيام", "فرض صيام رمضان", [("q", 2, 183, 185, "كتب عليكم الصيام"), ("b", "من صام رمضان ايمانا واحتسابا")]),
    ("الصيام", "ما يبطل الصيام وما لا يبطله", [("q", 2, 187, 187, "وكلوا واشربوا حتي يتبين لكم"), ("b", "اذا نسي فاكل وشرب فليتم صومه")]),
    ("الصيام", "الأعذار المبيحة للفطر والقضاء والفدية", [("q", 2, 184, 184, "فمن كان منكم مريضا او علي سفر"), ("b", "فما استطيع ان اقضي الا في شعبان")]),
    ("الصيام", "صيام التطوع: عرفة وعاشوراء", [("m", "صيام يوم عرفه احتسب علي الله")]),
    ("الصيام", "الاعتكاف", [("b", "كان يعتكف العشر الاواخر من رمضان")]),
    ("الزكاة", "وجوب الزكاة ومصارفها", [("q", 9, 60, 60, "انما الصدقات للفقراء والمساكين"), ("q", 9, 103, 103, "خذ من اموالهم صدقه"),
                                       ("b", "ان الله افترض عليهم صدقه")]),
    ("الزكاة", "زكاة الفطر", [("b", "فرض رسول الله صلي الله عليه وسلم زكاه الفطر صاعا من تمر"), ("L", "bukhari", "يعطون قبل الفطر بيوم او يومين")]),
    ("الحج والعمرة", "فرض الحج وفضله", [("q", 3, 97, 97, "ولله علي الناس حج البيت"), ("b", "من حج لله فلم يرفث"), ("b", "العمره الي العمره كفاره")]),
    ("الحج والعمرة", "المناسك ومحظورات الإحرام", [("q", 2, 196, 197, "واتموا الحج والعمره لله"), ("b", "لا يلبس القمص ولا العمائم"),
                                                  ("m", "لتاخذوا مناسككم"), ("z", "يلبي المحرم")]),
    ("المعاملات والآداب", "البيع والشراء والربا", [("q", 2, 275, 275, "واحل الله البيع وحرم الربا"), ("q", 2, 278, 279, "وذروا ما بقي من الربا"),
                                                  ("b", "البيعان بالخيار ما لم يتفرقا"), ("m", "لعن رسول الله صلي الله عليه وسلم اكل الربا")]),
    ("المعاملات والآداب", "الديون", [("q", 2, 282, 282, "اذا تداينتم بدين الي اجل مسمي فاكتبوه"), ("b", "مطل الغني ظلم"), ("b", "من اخذ اموال الناس يريد اداءها")]),
    ("المعاملات والآداب", "الأمانة", [("q", 4, 58, 58, "ان الله يامركم ان تؤدوا الامانات الي اهلها"), ("b", "ايه المنافق ثلاث")]),
    ("المعاملات والآداب", "حقوق الجار", [("b", "ما زال جبريل يوصيني بالجار")]),
    ("المعاملات والآداب", "بر الوالدين وصلة الرحم", [("q", 17, 23, 24, "وبالوالدين احسانا"), ("b", "من احق بحسن صحابتي"), ("b", "من سره ان يبسط له في رزقه")]),
    ("المعاملات والآداب", "حقوق الزوجين", [("q", 4, 19, 19, "وعاشروهن بالمعروف"), ("q", 30, 21, 21, "لتسكنوا اليها وجعل بينكم موده ورحمه"), ("b", "استوصوا بالنساء")]),
    ("المعاملات والآداب", "آداب المسلم اليومية", [("b", "يا غلام سم الله وكل بيمينك"), ("b", "حق المسلم علي المسلم خمس")]),
    ("المعاملات والآداب", "الحلال والحرام", [("b", "الحلال بين والحرام بين")]),
]
NEW_MUSLIM = [
    ("كيف أدخل الإسلام؟ ومعنى الشهادتين", [("q", 3, 19, 19, "ان الدين عند الله الاسلام"), ("q", 47, 19, 19, "فاعلم انه لا اله الا الله"), ("b", "بني الاسلام علي خمس")]),
    ("أركان الإسلام", [("b", "بني الاسلام علي خمس"), ("n", 3)]),
    ("أركان الإيمان", [("m", "ان تؤمن بالله وملائكته وكتبه ورسله واليوم الاخر"), ("n", 2)]),
    ("كيف أتوضأ؟", [("q", 5, 6, 6, "اذا قمتم الي الصلاه فاغسلوا وجوهكم"), ("b", "فافرغ علي كفيه ثلاث مرار"), ("z", "بعد الفراغ من الوضوء")]),
    ("كيف أصلي؟", [("b", "صلوا كما رايتموني اصلي"), ("b", "ارجع فصل فانك لم تصل")]),
    ("ماذا أقول في صلاتي؟", [("z", "دعاء الاستفتاح"), ("z", "دعاء الركوع"), ("z", "الرفع من الركوع"), ("z", "دعاء السجود"), ("z", "الجلسه بين"), ("z", "التشهد"), ("z", "بعد التشهد")]),
    ("كيف أقرأ القرآن؟", [("q", 73, 4, 4, "ورتل القران ترتيلا"), ("q", 16, 98, 98, "فاذا قرات القران فاستعذ بالله"), ("b", "خيركم من تعلم القران وعلمه"), ("m", "الماهر بالقران مع السفره")]),
    ("أهم الأذكار اليومية", [("z", "اذكار الصباح"), ("z", "اذكار المساء"), ("z", "الاذكار بعد السلام")]),
    ("من الأخطاء الواردة في النصوص", [("b", "ارجع فصل فانك لم تصل"), ("b", "ويل للاعقاب من النار")]),
]
TEXTS_ONLY_NOTE = ("تعرض هذه الصفحة النصوص الأصلية من القرآن الكريم والكتب الستة وحصن المسلم، "
                   "وفي بعض الأبواب فتاوى منقولة حرفياً عن أهل العلم بإحالتها.")



# ---------------------------------------------------------------- المكتبة الحديثية والفتاوى (لصفحات السنن وصلاة المسافر)
LIB_AR = {"bukhari": "صحيح البخاري", "muslim": "صحيح مسلم", "abudawud": "سنن أبي داود", "tirmidhi": "جامع الترمذي",
          "nasai": "سنن النسائي", "ibnmajah": "سنن ابن ماجه"}


class Library:
    def __init__(self, path):
        self.db = sqlite3.connect(path)
        self.rows = {}

    def find(self, coll, kw):
        if coll not in self.rows:
            self.rows[coll] = [(i, n, t, norm(t)) for i, n, t in self.db.execute(
                "SELECT id, number, text FROM hadith WHERE collection=? AND text IS NOT NULL ORDER BY seq", (coll,))]
        k = norm(kw)
        for i, n, t, nt in self.rows[coll]:
            if k in nt:
                return i, n, t
        return None

    def grades(self, hid):
        return self.db.execute("SELECT grader_ar, grade_ar FROM grade WHERE hadith_id=? ORDER BY rowid", (hid,)).fetchall()


FATWA_FILES = {
    "ibnbaz": ("1420IbnBaz.MajmucFatawa.Shamela0021537-ara1", "ابن باز، مجموع فتاوى ومقالات متنوعة"),
    "uthaymeen": ("1421MuhammadCuthaymin.MajmucFatawa.Shamela0012293-ara1", "العثيمين، مجموع فتاوى ورسائل"),
    "uthaymeen_arkan": ("1421MuhammadCuthaymin.FatawaArkanIslam.Shamela0009924-ara1", "العثيمين، فتاوى أركان الإسلام"),
}

# تصحيحات طباعية ظاهرة في النسخة الرقمية فقط (لا يُمسّ المعنى)، ويُذكر في المرجع أنها صُحّحت
TYPO_FIXES = {
    "uthaymeen": [("وأسبابه ثلاثه:", "وأسبابه ثلاثة:")],
    "ibnbaz": [("أن يحفط على المسلمين", "أن يحفظ على المسلمين")],
}


def passage(cache, key, start, end):
    """نص متصل طويل (رسالة أو جواب كامل) من ملف OpenITI بفقراته، من العبارة الأولى حتى نهاية العبارة الأخيرة.
    يُحذف ما ليس من النص: علامات الصفحات وأرقام الحواشي وفواصل «...» و«* * *»، وتُوصل الفقرة التي قطعها تغيّر الصفحة."""
    fn, label = FATWA_FILES[key]
    if key not in _FILE_CACHE:
        _FILE_CACHE[key] = open(os.path.join(cache, "openiti", fn), encoding="utf-8").read().split("\n")
    lines = _FILE_CACHE[key]
    ns, ne = norm(start), norm(end)
    i = next((k for k, l in enumerate(lines) if ns[:40] in norm(l)), None)
    if i is None:
        return None
    paras, cur, j, pages = [], "", i, []
    while j < len(lines) and j < i + 2000:
        l = lines[j]
        for m in re.finditer(r"PageV(\d+)P(\d+)", l):
            pages.append((int(m.group(1)), int(m.group(2))))
        t = re.sub(r"PageV\d+P\d+|ms\d+", " ", l)
        if t.startswith("### "):
            t = "# " + t[4:].lstrip("| ").strip()
        if t.startswith("# "):
            body = t[2:].strip()
            if body in ("", "...", "…", "* * *"):
                j += 1; continue
            # فقرة قطعها تغيّر الصفحة: السابقة لا تنتهي بعلامة ترقيم، فتُوصل بها
            if cur and not re.search(r"[.:؛!؟)»\]]\s*$", cur):
                cur += " " + body
            else:
                if cur: paras.append(cur)
                cur = body
        elif t.startswith("~~"):
            cur += " " + t[2:].strip()
        if ne in norm(cur):
            break
        j += 1
    else:
        return None
    if cur: paras.append(cur)
    out = []
    for x in paras:
        x = re.sub(r"\s*\(\d+\)\s*", " ", x)          # أرقام الحواشي
        x = re.sub(r"\s*(\.\.\.|…)\s*$", "", x)          # فاصل «...» في آخر الفقرة
        x = re.sub(r"\s+([.،,؛:»)])", r"\1", x)
        x = re.sub(r"\s+", " ", x).strip()
        out.append(x)
    text = "\n".join(out)
    a = norm_index(text, ns)
    if a: text = text[a:]
    b = norm_index(text, ne, end=True)
    if b: text = text[:b]
    fixed = False
    for w, rr in TYPO_FIXES.get(key, []):
        if w in text:
            text = text.replace(w, rr); fixed = True
    if not pages:
        # النص كله داخل صفحة واحدة: صفحته هي أول علامة بعده
        for l in lines[j:j + 400]:
            m = re.search(r"PageV(\d+)P(\d+)", l)
            if m:
                pages.append((int(m.group(1)), int(m.group(2)))); break
    first = pages[0] if pages else (0, 0)
    # علامة الصفحة في OpenITI تأتي في آخر الصفحة: أول علامة بعد بداية النص هي صفحة بدايته (كما في fatwa)
    v, pg = first
    ref = f"{label}، ج{ar(v)} ص{ar(pg)}" if v else label
    if fixed:
        ref += " (مع تصحيح خطأ طباعي ظاهر في النسخة الرقمية)"
    return text.strip(), ref
_FILE_CACHE = {}


def fatwa(cache, key, start, end):
    """فقرة حرفية من ملف OpenITI بين عبارتين، مع المجلد والصفحة (علامة الصفحة في OpenITI تأتي آخر الصفحة)."""
    fn, label = FATWA_FILES[key]
    if key not in _FILE_CACHE:
        _FILE_CACHE[key] = open(os.path.join(cache, "openiti", fn), encoding="utf-8").read().split("\n")
    lines = _FILE_CACHE[key]
    ns, ne = norm(start), norm(end)
    for i, l in enumerate(lines):
        if ns[:40] in norm(l):
            break
    else:
        return None
    # قد تمتد العبارة على سطرين: نجمع من السطر الذي فيه بدايتها
    out, j = [], i
    while j < len(lines) and j < i + 80:
        out.append(lines[j]); j += 1
        if ne in norm(" ".join(out[-2:])):
            break
    else:
        return None
    pages = []
    for l in lines[i:]:
        m = re.search(r"PageV(\d+)P(\d+)", l)
        if m:
            pages.append((int(m.group(1)), int(m.group(2))))
            if len(pages) == 1:
                break
    text = " ".join(re.sub(r"PageV\d+P\d+|ms\d+|</?span[^>]*>", " ", x).lstrip("#~ ") for x in out)
    text = re.sub(r"\s+", " ", text).strip()
    k = text.find(start[:12]) if start[:12] in text else 0
    # قص النص من بداية العبارة الأولى إلى نهاية العبارة الأخيرة
    nt = text
    a = norm_index(nt, ns)
    b = norm_index(nt, ne, end=True)
    if a is not None:
        nt = nt[a:]
        b = norm_index(nt, ne, end=True)
    if b is not None:
        nt = nt[:b]
    nt = nt.strip()
    if not nt.endswith((".", "؛", "!", "؟")):
        nt += "."
    v, pg = pages[0] if pages else (0, 0)
    return nt, f"{label}، ج{ar(v)} ص{ar(pg)}"


# ---------------------------------------------------------------- تذكير اليوم (الجمعة، الأعياد، رمضان، الأيام الفاضلة)
# كل نص يُستخرج حرفياً من الكتب الستة في المكتبة الحديثية أو من مجموع فتاوى ابن باز / ابن عثيمين،
# و«المقتطف» (excerpt) جزء متصل من النص نفسه بين عبارتين، يُتحقق منه في verify_content.py.
# ("L", الكتاب، عبارة للبحث، بداية المقتطف، نهايته) | ("F", المفتي، بداية، نهاية)
DAY_NOTES = [
    ("friday", "سورة الكهف", ("F", "uthaymeen", "قراءة سورة الكهف يوم الجمعة سنة ورد فيها فضل", "وغفر له ما بين الجمعتين"), "surah:18"),
    ("friday", "الإكثار من الصلاة على النبي ﷺ", ("L", "abudawud", "فاكثروا علي من الصلاه فيه", "ان من افضل ايامكم يوم الجمعه", "فان صلاتكم معروضه علي"), None),
    ("friday", "ساعة الاستجابة", ("L", "abudawud", "فالتمسوها اخر ساعه بعد العصر", "لا يوجد مسلم يسال الله", "اخر ساعه بعد العصر"), None),
    ("friday", "الغسل للجمعة", ("L", "bukhari", "اذا جاء احدكم الجمعه فليغتسل", "اذا جاء احدكم", "فليغتسل"), None),
    ("fast_mon_thu", "صيام الاثنين والخميس", ("L", "tirmidhi", "تعرض الاعمال يوم الاثنين والخميس", "تعرض الاعمال", "وانا صائم"), None),
    ("white_days", "صيام الأيام البيض", ("L", "tirmidhi", "ثلاث عشره واربع عشره وخمس عشره", "اذا صمت من الشهر ثلاثه ايام", "وخمس عشره"), None),
    ("ramadan_eve", "فضل صيام رمضان", ("L", "bukhari", "من صام رمضان ايمانا واحتسابا", "من صام رمضان", "ما تقدم من ذنبه"), None),
    ("ramadan", "الدعاء عند الإفطار", ("L", "abudawud", "ذهب الظما وابتلت العروق", "ذهب الظما", "ان شاء الله"), None),
    ("ramadan", "تعجيل الفطر", ("L", "bukhari", "لا يزال الناس بخير ما عجلوا الفطر", "لا يزال الناس", "عجلوا الفطر"), None),
    ("ramadan", "السحور", ("L", "bukhari", "تسحروا فان في السحور بركه", "تسحروا", "بركه"), None),
    ("ramadan_last10", "العشر الأواخر", ("L", "bukhari", "اذا دخل العشر شد مئزره", "اذا دخل العشر", "وايقظ اهله"), None),
    ("ramadan_last10", "ليلة القدر", ("L", "bukhari", "تحروا ليله القدر في الوتر من العشر الاواخر", "تحروا ليله القدر", "من رمضان"), None),
    ("ramadan_last10", "دعاء ليلة القدر", ("L", "ibnmajah", "عفو تحب العفو", "اللهم انك عفو", "فاعف عني"), None),
    ("fitr_eve", "زكاة الفطر قبل الصلاة", ("L", "bukhari", "وامر بها ان تؤدي قبل خروج الناس الي الصلاه", "وامر بها ان تؤدي", "الي الصلاه"), None),
    ("fitr_eve", "التمر قبل الخروج", ("L", "bukhari", "لا يغدو يوم الفطر حتي ياكل تمرات", "كان رسول الله صلي الله عليه وسلم لا يغدو", "ياكل تمرات"), None),
    ("fitr_eve", "مخالفة الطريق", ("L", "bukhari", "اذا كان يوم عيد خالف الطريق", "كان النبي صلي الله عليه وسلم اذا كان يوم عيد", "خالف الطريق"), None),
    ("eid", "التهنئة بالعيد", ("F", "ibnbaz", "لا حرج ان يقول المسلم لاخيه في يوم العيد", "لادله كثيره وردت في ذلك"), None),
    ("eid_fitr", "التهنئة بالعيد", ("F", "uthaymeen", "التهنئه بالعيد قد وقعت من بعض الصحابه", "ببلوغ العيد واستكمال الصوم والقيام"), None),
    ("shawwal6", "صيام ست من شوال", ("L", "muslim", "ثم اتبعه ستا من شوال", "من صام رمضان ثم اتبعه", "كصيام الدهر"), None),
    ("dhulhijja10", "العشر الأوائل من ذي الحجة", ("L", "abudawud", "العمل الصالح فيها احب الي الله", "ما من ايام العمل الصالح", "من هذه الايام"), None),
    ("udhiya", "لمن أراد أن يضحي", ("L", "muslim", "فلا يمس من شعره وبشره شيئا", "اذا دخلت العشر", "وبشره شيئا"), None),
    ("arafah_fast", "صيام يوم عرفة", ("L", "muslim", "صيام يوم عرفه احتسب علي الله", "صيام يوم عرفه", "والسنه التي بعده"), None),
    ("arafah", "الدعاء يوم عرفة", ("L", "tirmidhi", "خير الدعاء دعاء يوم عرفه", "خير الدعاء", "علي كل شيء قدير"), None),
    ("adha_eve", "لا يأكل قبل صلاة الأضحى", ("L", "tirmidhi", "ولا يطعم يوم الاضحي حتي يصلي", "كان النبي صلي الله عليه وسلم لا يخرج يوم الفطر", "حتي يصلي"), None),
    ("adha_eve", "مخالفة الطريق", ("L", "bukhari", "اذا كان يوم عيد خالف الطريق", "كان النبي صلي الله عليه وسلم اذا كان يوم عيد", "خالف الطريق"), None),
    ("tashreeq", "أيام التشريق", ("L", "muslim", "ايام التشريق ايام اكل وشرب", "ايام التشريق", "اكل وشرب"), None),
    ("muharram", "صيام شهر الله المحرم", ("L", "muslim", "افضل الصيام بعد رمضان شهر الله المحرم", "افضل الصيام بعد رمضان", "شهر الله المحرم"), None),
    ("ashura", "صيام يوم عاشوراء", ("L", "muslim", "صيام يوم عرفه احتسب علي الله", "وصيام يوم عاشوراء", "السنه التي قبله"), None),
    ("ashura", "صيام التاسع", ("L", "muslim", "لئن بقيت الي قابل لاصومن التاسع", "لئن بقيت الي قابل", "لاصومن التاسع"), None),
]


def library_ref(lib, ck, hid, num):
    ref = f"{LIB_AR[ck]}، رقم {ar(num)}"
    if ck not in ("bukhari", "muslim"):
        gs = lib.grades(hid)
        ref += (" — " + "؛ ".join(f"{g}: {r}" for r, g in gs[:3])) if gs else " — لم تُحدَّد درجته في المصدر"
    return ref


def build_day_notes(db, cache, lib):
    srt = {}
    for occ, title, src, link in DAY_NOTES:
        if src[0] == "L":
            _, ck, kw, a, b = src
            hit = lib.find(ck, kw)
            if not hit:
                raise SystemExit(f"[day_note] {occ}/{title}: {ck} '{kw}' not found")
            hid, num, text = hit
            text = text.replace("\u200f", "").strip()
            i = norm_index(text, norm(a))
            if i is None:
                raise SystemExit(f"[day_note] {occ}/{title}: start '{a}' not in {ck} {num}")
            j = norm_index(text[i:], norm(b), end=True)
            if j is None:
                raise SystemExit(f"[day_note] {occ}/{title}: end '{b}' not in {ck} {num}")
            # بلا علامات الاقتباس واتجاه النص التي في أطراف المتن (الواجهة تضع «» حوله)
            excerpt = text[i:i + j].strip().strip('"\u200f\u201c\u201d ').strip()
            uid = db_lib_uid(lib, hid)
            row = (title, "hadith", library_ref(lib, ck, hid, num), excerpt, text, link or f"lib/uid/{uid}", ck)
        else:
            _, key, a, b = src
            r = fatwa(cache, key, a, b)
            if not r:
                raise SystemExit(f"[day_note] {occ}/{title}: fatwa {key} '{a[:30]}' not found")
            row = (title, "fatwa", r[1], r[0], r[0], link, key)
        srt[occ] = srt.get(occ, 0) + 1
        db.execute("INSERT INTO day_note(occasion,sort,title,kind,ref,excerpt,text,link,source_id) VALUES(?,?,?,?,?,?,?,?,?)",
                   (occ, srt[occ]) + row)
    log(f"[day_note] {len(DAY_NOTES)} notes, {len(srt)} occasions, all quoted verbatim")


def db_lib_uid(lib, hid):
    return lib.db.execute("SELECT uid FROM hadith WHERE id=?", (hid,)).fetchone()[0]


def norm_index(text, nkw, end=False):
    """موضع عبارة مُطبَّعة داخل نص غير مُطبَّع (بمطابقة الكلمات)."""
    words = list(re.finditer(r"\S+", text))
    target = nkw.split()
    nw = [norm(w.group(0)) for w in words]
    for i in range(len(nw)):
        j, k = i, 0
        while j < len(nw) and k < len(target):
            if not nw[j]:
                j += 1; continue
            if nw[j] != target[k]:
                break
            j += 1; k += 1
        if k == len(target):
            return words[j - 1].end() if end else words[i].start()
    return None


def kf_tokens(t):
    tk = [x for x in t.replace("\xa0", " ").split(" ") if x]
    out = []
    for x in tk:
        if out and out[-1] == "۞":
            out[-1] += "\xa0" + x
        else:
            out.append(x)
    return out


def build_mushaf(db, cache, Q):
    """يوزّع كلمات كل آية (من نص المجمع) على أسطر صفحات المصحف بحسب مواضع الكلمات في تخطيط QPC V2."""
    import collections
    db.executescript("""
CREATE TABLE mushaf_line(page INTEGER, line INTEGER, type TEXT, surah INTEGER, PRIMARY KEY(page, line));
CREATE TABLE mushaf_seg(page INTEGER, line INTEGER, seq INTEGER, surah INTEGER, ayah INTEGER, text TEXT, ends INTEGER);
CREATE INDEX mushaf_seg_p ON mushaf_seg(page);
""")
    where = collections.defaultdict(list)
    lines = []
    for p in range(1, 605):
        P = json.load(open(os.path.join(cache, "mushaf_qpc2", f"page-{p:03d}.json"), encoding="utf-8"))
        for ln in P["lines"]:
            t = ln["type"]
            lines.append((p, ln["line"], {"surah-header": "header", "basmala": "basmala", "text": "text"}[t], int(ln["surah"]) if t == "surah-header" else None))
            for w in ln.get("words", []):
                s_, a_, wi = map(int, w["location"].split(":"))
                if re.fullmatch(r"[٠-٩]+", w["word"].strip()):
                    continue  # رقم الآية منفصلاً في سطر تالٍ
                where[(s_, a_)].append((p, ln["line"]))
    db.executemany("INSERT INTO mushaf_line VALUES(?,?,?,?)", lines)
    segs = collections.defaultdict(list)
    approx = []
    for k in sorted(Q.uth):
        toks = kf_tokens(Q.uth[k])
        pos = where[k]
        if len(toks) != len(pos):
            approx.append(k)
            pos = [pos[min(len(pos) - 1, i * len(pos) // len(toks))] for i in range(len(toks))]
        for tok, pl in zip(toks, pos):
            lst = segs[pl]
            if lst and lst[-1][0] == k:
                lst[-1][1].append(tok)
            else:
                lst.append([k, [tok], 0])
        last = segs[pos[-1]][-1]
        last[1][-1] = last[1][-1] + ayah_mark(k[1])
        last[2] = 1
    out = []
    for (p, l), lst in segs.items():
        for seq, (k, toks, ends) in enumerate(lst):
            out.append((p, l, seq, k[0], k[1], " ".join(toks), ends))
    db.executemany("INSERT INTO mushaf_seg VALUES(?,?,?,?,?,?,?)", out)
    if len(approx) > 10:
        raise SystemExit(f"too many word-boundary differences: {approx}")
    log(f"[mushaf] 604 pages, {len(lines)} lines, {len(out)} segments; word boundaries differ in {len(approx)} verses {approx} (distributed within the verse)")


def build(args):
    cache = args.cache
    kf, simple, info = kfgqpc_load(cache), load(cache, "quran_simple"), load(cache, "quran_info")
    Q = Quran(kf, simple, info)
    colls = {"bukhari": Collection("bukhari", load(cache, "bukhari")), "muslim": Collection("muslim", load(cache, "muslim"))}
    nawawi, hisn, asma = load(cache, "nawawi"), load(cache, "hisn"), load(cache, "asma")
    taf = {k: load_tafsir(cache, k) for k in ("muyassar", "mukhtasar")}
    lib = Library(args.library)

    if os.path.exists(args.out):
        os.remove(args.out)
    db = sqlite3.connect(args.out)
    db.executescript(SCHEMA)
    db.execute("INSERT INTO meta VALUES('content_version',?)", (str(CONTENT_VERSION),))
    db.executemany("INSERT INTO sources VALUES(?,?,?,?,?,?)", SOURCES)

    # ---- Quran: النص والأسماء والصفحات من مجمع الملك فهد؛ الأرباع من علامات «۞» في نصه
    assert len(Q.uth) == 6236
    # تحقق مستقل: هيكل الحروف مطابق لنص Tanzil العثماني في كل الآيات (عدا ما يُعرف اختلاف رسمه)
    tz = {(v["chapter"], v["verse"]): v["text"] for v in json.load(open(os.path.join(cache, "tanzil_uthmani.json"), encoding="utf-8"))["quran"]}
    rasm_diff = {k for k in Q.uth if letters(Q.uth[k]) != letters(tz[k])}
    if rasm_diff != KNOWN_RASM_DIFF:
        raise SystemExit(f"Quran letters differ from Tanzil in unexpected verses: {sorted(rasm_diff ^ KNOWN_RASM_DIFF)[:10]}")
    log(f"[quran] KFGQPC Hafs v18: 6236 verses; letters identical to Tanzil Uthmani except documented {sorted(KNOWN_RASM_DIFF)}")
    sajda = {(ch["chapter"], v["verse"]) for ch in info["chapters"] for v in ch["verses"] if v["sajda"]}
    marks = {k for k in Q.uth if Q.uth[k].startswith("۞")}
    starts = {(r["start"]["chapter"], r["start"]["verse"]) for r in info["maqras"]["references"]}
    rub_starts = sorted(marks | {k for k in starts if k[1] == 1})
    if len(rub_starts) != 240:
        raise SystemExit(f"rub count {len(rub_starts)}")
    order = sorted(Q.uth)
    rub_of, rub = {}, 0
    for k in order:
        if rub < 240 and k == rub_starts[rub]:
            rub += 1
        rub_of[k] = rub
    juz_of = {k: (rub_of[k] - 1) // 8 + 1 for k in order}
    got_juz = [next(k for k in order if juz_of[k] == j) for j in range(1, 31)]
    if got_juz != JUZ_STARTS:
        raise SystemExit(f"juz starts mismatch: {[(a, b) for a, b in zip(got_juz, JUZ_STARTS) if a != b]}")
    rows, srows = [], []
    by = {(v["sora"], v["aya_no"]): v for v in kf}
    for sn in range(1, 115):
        vs = [by[k] for k in order if k[0] == sn]
        nm = surah_name(vs[0]["sora_name_ar"])
        if sn == 42 and nm.endswith("ي"):
            nm = nm[:-1] + "ى"  # «الشورى»: الألف المقصورة مكتوبة في ملف المجمع بحرف الياء لأجل خطه
        srows.append((sn, nm, info["chapters"][sn - 1]["name"],
                      "مكية" if info["chapters"][sn - 1]["revelation"] == "Mecca" else "مدنية", len(vs), vs[0]["page"], juz_of[(sn, 1)]))
        for v in vs:
            k = (sn, v["aya_no"])
            rows.append((sn * 1000 + v["aya_no"], sn, v["aya_no"], Q.uth[k], Q.simple[k], juz_of[k], (rub_of[k] - 1) // 4 + 1, rub_of[k], v["page"], 1 if k in sajda else 0))
    log(f"[quran] names 39-47: {', '.join(r_[1] for r_ in srows[38:47])}")
    db.executemany("INSERT INTO surah VALUES(?,?,?,?,?,?,?)", srows)
    db.executemany("INSERT INTO ayah VALUES(?,?,?,?,?,?,?,?,?,?)", rows)

    # ---- صفحات المصحف: ٦٠٤ صفحات × ١٥ سطراً على تخطيط مصحف المدينة (QPC V2) وبنص مجمع الملك فهد
    build_mushaf(db, cache, Q)

    # ---- English translation (Saheeh International, Tanzil en.sahih)
    db.execute("CREATE TABLE ayah_en(surah INTEGER, ayah INTEGER, text TEXT, PRIMARY KEY(surah, ayah))")
    en = {}
    for line in open(os.path.join(cache, "en.sahih"), encoding="utf-8"):
        p3 = line.rstrip("\n").split("|", 2)
        if len(p3) == 3 and p3[0].isdigit() and p3[1].isdigit():
            en[(int(p3[0]), int(p3[1]))] = p3[2].strip()
    missing = [k for k in Q.uth if k not in en]
    if missing or len(en) != len(Q.uth):
        raise SystemExit(f"English translation mismatch: {len(en)} vs {len(Q.uth)}; missing {missing[:5]}")
    db.executemany("INSERT INTO ayah_en VALUES(?,?,?)", [(s_, a_, t) for (s_, a_), t in sorted(en.items())])
    log(f"[en] Saheeh International: {len(en)} verses")

    # ---- tafsir
    for k, lst in taf.items():
        db.executemany("INSERT INTO tafsir VALUES(?,?,?,?,?)", [(s, a, k, t, norm(t)) for s, a, t in lst])

    # ---- azkar
    hisn_items = []  # (chapter, chapter_norm, item)
    for ch, v in hisn.items():
        for it in v["Adhkar"]:
            hisn_items.append((ch.strip(), norm(ch), it))
    used = set()
    zid = 0
    for gi, (title, icon, keys) in enumerate(ZIKR_GROUPS, 1):
        note = None
        db.execute("INSERT INTO zikr_group VALUES(?,?,?,?,?)", (gi, title, icon, None, gi))
        sort = 0
        entries = []
        if keys is None:
            entries = [(ch, it) for (ch, chn, it) in hisn_items if ch not in used]
        else:
            for k in keys:
                kn = norm(k)
                for ch, chn, it in hisn_items:
                    if kn in chn:
                        entries.append((ch, it))
        seen = set()
        for ch, it in entries:
            sig = (ch, it["Text"][:60])
            if sig in seen:
                continue
            seen.add(sig)
            used.add(ch)
            zid += 1
            sort += 1
            db.execute("INSERT INTO zikr VALUES(?,?,?,?,?,?,?,?,?,?)",
                       (zid, gi, ch, it["Text"].replace("\r\n", "\n").strip(), norm(it["Text"]), int(it.get("Count") or 1),
                        (it.get("Reference") or "").strip(), "hisn", "hisn", sort))
        extra = []
        if title == "الأدعية القرآنية":
            extra = QURAN_DUAS
        elif title.startswith("أدعية الوالدين"):
            extra = PARENT_DUAS
        elif title.startswith("أدعية الرزق"):
            extra = RIZQ_DUAS
        for s, a1, a2, kw in extra:
            if not Q.verify(s, a1, a2, kw):
                log(f"[zikr] Quran ref failed {s}:{a1}-{a2} '{kw}' — dropped")
                continue
            zid += 1
            sort += 1
            ref = f"سورة {srows[s-1][1]}، الآية {ar(a1)}" + (f"–{ar(a2)}" if a2 != a1 else "")
            db.execute("INSERT INTO zikr VALUES(?,?,?,?,?,?,?,?,?,?)",
                       (zid, gi, "من القرآن الكريم", Q.text(s, a1, a2), " ".join(Q.simple[(s, a)] for a in range(a1, a2 + 1)), 1, ref, "quran", "quran", sort))
        if title == "الأدعية النبوية الجامعة":
            B = colls["bukhari"]
            cnt = 0
            for x, n in zip(B.h, B.norms):
                if x["reference"]["book"] != 80 or "اللهم" not in n or "النبي" not in n:
                    continue
                if len(matn(x["text"])) > 320 or not narrator(x["text"]):
                    continue
                zid += 1
                sort += 1
                cnt += 1
                db.execute("INSERT INTO zikr VALUES(?,?,?,?,?,?,?,?,?,?)",
                           (zid, gi, "من كتاب الدعوات", x["text"].strip(), n, 1, f"صحيح البخاري، كتاب الدعوات، رقم {ar(B.number(x))}", "bukhari", "hadith", sort))
                if cnt >= 18:
                    break
        if title.startswith("يوم الجمعة"):
            x = colls["bukhari"].find("فيه ساعه لا يوافقها عبد مسلم")
            if x:
                zid += 1
                sort += 1
                db.execute("INSERT INTO zikr VALUES(?,?,?,?,?,?,?,?,?,?)",
                           (zid, gi, "ساعة الإجابة يوم الجمعة", x["text"].strip(), norm(x["text"]), 1,
                            f"صحيح البخاري، رقم {ar(colls['bukhari'].number(x))}", "bukhari", "hadith", sort))
            note = "لا يوجد في حصن المسلم باب مستقل لأذكار الجمعة؛ عُرض ما ثبت من فضل الصلاة على النبي ﷺ وساعة الإجابة."
        if title == "دعاء تيسير الأمور":
            note = "لم يُدرج ما يُعرف بـ«صلاة الحاجة» لعدم ورودها في المصادر المعتمدة هنا."
        if note:
            db.execute("UPDATE zikr_group SET note=? WHERE id=?", (note, gi))
        if sort == 0:
            log(f"[zikr] group '{title}' is empty")

    # ---- ورد الإمام النووي (قسم مستقل في آخر قائمة الأذكار)
    gi = len(ZIKR_GROUPS) + 1
    db.execute("INSERT INTO zikr_group VALUES(?,?,?,?,?)", (gi, "ورد الإمام النووي", ZIKR_GROUPS[0][1], None, gi))
    wird = open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "data", "nawawi_wird.txt"), encoding="utf-8").read()
    blocks = [b.strip() for b in re.split(r"\n\s*\n", "\n".join(l for l in wird.splitlines() if not l.startswith("#")).strip()) if b.strip()]
    qsimple_all = {k: norm(v) for k, v in Q.simple.items()}
    for sort, b in enumerate(blocks, 1):
        count = 1
        lines_b = b.splitlines()
        if lines_b[0].startswith("@count"):
            count = int(lines_b[0].split()[1]); b = "\n".join(lines_b[1:]).strip()
        # الآيات داخل الورد: كل مقطع بين ﴿﴾ يجب أن يطابق نص المصحف (بعد التطبيع)
        for frag in re.findall(r"﴿([^﴾]+)﴾", b):
            for piece in frag.split("★"):
                pn = norm(piece.strip())
                if not any(pn in v for v in qsimple_all.values()):
                    raise SystemExit(f"[nawawi_wird] Quran fragment not found in mushaf: {piece.strip()[:50]}")
        zid += 1
        db.execute("INSERT INTO zikr VALUES(?,?,?,?,?,?,?,?,?,?)",
                   (zid, gi, "ورد الإمام النووي", b, norm(b), count, "ورد الإمام النووي – دائرة الإفتاء العام (الأردن)", "nawawi_wird", "wird", sort))
    log(f"[zikr] ورد الإمام النووي: {len(blocks)} فقرة، والآيات فيه مطابقة لنص المصحف")

    # ---- Nawawi
    for x in nawawi["hadiths"]:
        db.execute("INSERT INTO hadith(collection,number,text,matn,norm,narrator,topic,book_name,also_in,grade,sharh,source_id,sort) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?)",
                   ("nawawi", str(x["hadithnumber"]), x["text"].strip(), None, norm(x["text"]), narrator(x["text"]), None,
                    "الأربعون النووية", None, None, None, "nawawi", x["hadithnumber"]))
    # ---- 250 Sahihain
    chosen = select_curated(colls)
    if len(chosen) < 250:
        log(f'[hadith] curated list gave {len(chosen)}; filling from automatic selection is disabled — fix the list')
    for i, (topic, ck, book, x, n, nar, also) in enumerate(chosen, 1):
        c = colls[ck]
        db.execute("INSERT INTO hadith(collection,number,text,matn,norm,narrator,topic,book_name,also_in,grade,sharh,source_id,sort) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?)",
                   ("sahihain", c.number(x), x["text"].strip(), matn_display(x["text"]), n, nar, topic,
                    f"{COLL_AR[ck]} – {BOOK_AR.get((ck, book), 'الكتاب رقم ' + str(book))}", also, "صحيح", None, ck, i))

    # ---- Asma al-Husna (verify each Quran reference against the mushaf text)
    def noalif(t):
        return t.replace("ا", "").replace(" ", "")
    for x in asma["data"]:
        name = x["name"].strip()
        words = [w[2:] if w.startswith("ال") else w for w in norm(name).split()]
        refs, inexact = [], []
        for s_, a_ in re.findall(r"\((\d+):(\d+)\)", x.get("found") or ""):
            s_, a_ = int(s_), int(a_)
            if (s_, a_) not in Q.simple:
                continue
            v = noalif(Q.simple[(s_, a_)])
            exact = all(noalif(w)[:-1] in v if len(noalif(w)) > 3 else noalif(w) in v for w in words if w not in ("ذو", "و"))
            refs.append([s_, a_, 1 if exact else 0])
            if not exact:
                inexact.append(f"{s_}:{a_}")
        db.execute("INSERT INTO asma VALUES(?,?,?,?,?,?)", (x["number"], name, x.get("transliteration"), json.dumps(refs), ",".join(inexact) or None, "asma"))
        if inexact:
            log(f"[asma] {x['number']} {name}: name not literally in {inexact} (shown as related verse)")

    # ---- texts-only topic pages
    tid = 0

    def add_topic(section, parent, title, items):
        nonlocal tid
        tid += 1
        db.execute("INSERT INTO topic VALUES(?,?,?,?,?,?)", (tid, section, parent, title, TEXTS_ONLY_NOTE, tid))
        srt = 0
        for it in items:
            kind = it[0]
            rows = []
            if kind == "q":
                _, s, a1, a2, kw = it
                if not Q.verify(s, a1, a2, kw):
                    log(f"[topic] {title}: Quran {s}:{a1}-{a2} failed '{kw}'")
                    continue
                rows.append(("quran", f"سورة {srows[s-1][1]}، الآية {ar(a1)}" + (f"–{ar(a2)}" if a2 != a1 else ""), Q.text(s, a1, a2), "quran"))
            elif kind in ("b", "m"):
                ck = "bukhari" if kind == "b" else "muslim"
                x = colls[ck].find(it[1])
                if not x:
                    log(f"[topic] {title}: {ck} '{it[1]}' not found")
                    continue
                rows.append(("hadith", f"{COLL_AR[ck]}، رقم {ar(colls[ck].number(x))}", x["text"].strip(), ck))
            elif kind == "L":
                _, ck, kw = it
                hit = lib.find(ck, kw)
                if not hit:
                    log(f"[topic] {title}: {ck} '{kw}' not found in library")
                    continue
                hid, num, text = hit
                ref = f"{LIB_AR[ck]}، رقم {ar(num)}"
                if ck not in ("bukhari", "muslim"):
                    gs = lib.grades(hid)
                    if gs:
                        ref += " — " + "؛ ".join(f"{g}: {r}" for r, g in [(a, b) for a, b in gs][:3])
                    else:
                        ref += " — لم تُحدَّد درجته في المصدر"
                rows.append(("hadith", ref, text.replace("\u200f", "").strip(), ck if ck in ("bukhari", "muslim") else "sunan"))
            elif kind == "R":
                _, key, a, b = it
                r = passage(cache, key, a, b)
                if not r:
                    log(f"[topic] {title}: passage {key} '{a[:30]}' not found")
                    continue
                rows.append(("fatwa", r[1], r[0], "uthaymeen" if key.startswith("uthaymeen") else key))
            elif kind == "F":
                _, key, a, b = it
                r = fatwa(cache, key, a, b)
                if not r:
                    log(f"[topic] {title}: fatwa {key} '{a[:30]}' not found")
                    continue
                rows.append(("fatwa", r[1], r[0], key))
            elif kind == "n":
                x = nawawi["hadiths"][it[1] - 1]
                rows.append(("hadith", f"الأربعون النووية، الحديث {ar(it[1])}", x["text"].strip(), "nawawi"))
            elif kind == "z":
                kn = norm(it[1])
                for ch, chn, z in hisn_items:
                    if kn in chn:
                        rows.append(("zikr", f"حصن المسلم – {ch}" + (f" — {z['Reference'].strip()}" if z.get("Reference") else ""), z["Text"].strip(), "hisn"))
                if not rows:
                    log(f"[topic] {title}: hisn '{it[1]}' not found")
            for kind2, ref, text, src in rows:
                srt += 1
                db.execute("INSERT INTO topic_item(topic_id,kind,ref,text,norm,source_id,sort) VALUES(?,?,?,?,?,?,?)", (tid, kind2, ref, text, norm(text), src, srt))

    for title, items in AQEEDAH:
        add_topic("aqeedah", None, title, items)
    for parent, title, items in FIQH:
        add_topic("fiqh", parent, title, items)
    for title, items in NEW_MUSLIM:
        add_topic("newmuslim", None, title, items)

    with open(os.path.join(os.path.dirname(args.out), "..", "..", "..", "..", "tools", "hadith_selection_report.tsv") if False else os.devnull, "w") as _f:
        pass
    build_day_notes(db, cache, lib)
    db.execute("INSERT INTO meta VALUES('build_log',?)", ("\n".join(LOG),))
    db.commit()
    db.execute("VACUUM")
    db.close()

    if args.ibnkathir:
        ik = load_tafsir(cache, "ibnkathir")
        if os.path.exists(args.ibnkathir):
            os.remove(args.ibnkathir)
        d2 = sqlite3.connect(args.ibnkathir)
        # المقطع الذي يفسّر عدة آيات يتكرر في المصدر لكل آية؛ نخزّنه مرة واحدة ونربط كل آية به (النص نفسه حرفياً)
        d2.executescript("CREATE TABLE meta(key TEXT PRIMARY KEY, value TEXT); CREATE TABLE passage(id INTEGER PRIMARY KEY, text TEXT);"
                         " CREATE TABLE tafsir(surah INTEGER, ayah INTEGER, source_id TEXT, pid INTEGER); CREATE INDEX t ON tafsir(surah, ayah);")
        d2.execute("INSERT INTO meta VALUES('pack','ibnkathir')")
        d2.execute("INSERT INTO meta VALUES('schema','2')")
        pid = {}
        for s_, a_, t_ in ik:
            if t_ not in pid:
                pid[t_] = len(pid) + 1
                d2.execute("INSERT INTO passage VALUES(?,?)", (pid[t_], t_))
            d2.execute("INSERT INTO tafsir VALUES(?,?,?,?)", (s_, a_, "ibnkathir", pid[t_]))
        log(f"[ibnkathir] {len(ik)} آية → {len(pid)} مقطعاً فريداً")
        d2.commit()
        d2.execute("VACUUM")
        d2.close()
    print("done:", args.out)


if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("--cache", default=".cache")
    ap.add_argument("--out", required=True)
    ap.add_argument("--ibnkathir")
    ap.add_argument("--library", default="out/hadith_library.db")
    build(ap.parse_args())
