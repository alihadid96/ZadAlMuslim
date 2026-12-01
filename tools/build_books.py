#!/usr/bin/env python3
"""
منهل المسلم (سابقاً زاد المسلم) — بناء حزمة الكتب (books.db): كتاب التوحيد مع شرحه «القول المفيد»، وكتب السيرة.

القاعدة: لا يُكتب أي نص شرعي هنا. النصوص تُنقل حرفياً من مشروع OpenITI (نسخ المكتبة الشاملة)
ويقتصر عمل السكربت على: إزالة علامات الترميز (أرقام الصفحات، علامات ms، رموز الأسطر)،
وتقسيم الكتاب على عناوينه الأصلية، وربط كل باب من كتاب التوحيد بموضع شرحه في القول المفيد.

usage: python3 tools/build_books.py --src /path/to/openiti --out app/src/main/assets/books.db
  --src يحوي المستودعات OpenITI/0775AH و 1225AH و 1425AH (نسخ جزئي يكفي).
"""
import argparse, os, re, sqlite3, sys

BOOKS_VERSION = 2

F_TAWHID = "1225AH/data/1206IbnCabdWahhab/1206IbnCabdWahhab.Tawhid/1206IbnCabdWahhab.Tawhid.Shamela0011318-ara1"
F_QAWL = "1425AH/data/1421MuhammadCuthaymin/1421MuhammadCuthaymin.MajmucFatawa/1421MuhammadCuthaymin.MajmucFatawa.Shamela0012293-ara1"
F_MSIRA = "1225AH/data/1206IbnCabdWahhab/1206IbnCabdWahhab.MukhtasarSira/1206IbnCabdWahhab.MukhtasarSira.Shamela0031465-ara1"
F_FUSUL = "0775AH/data/0774IbnKathir/0774IbnKathir.FusulMinSira/0774IbnKathir.FusulMinSira.Shamela0009241-ara1"
F_ZAD = "0775AH/data/0751IbnQayyimJawziyya/0751IbnQayyimJawziyya.ZadMacad/0751IbnQayyimJawziyya.ZadMacad.Shamela0021713-ara1"

OPENITI = "https://github.com/OpenITI"

BOOKS = [
    # id, category, title, author, file, edition, shamela id
    ("tawhid", "aqeedah", "كتاب التوحيد الذي هو حق الله على العبيد", "شيخ الإسلام محمد بن عبد الوهاب (ت ١٢٠٦هـ)", F_TAWHID,
     "مؤلفات الشيخ محمد بن عبد الوهاب، الجزء الأول – تحقيق عبد العزيز بن عبد الرحمن السعيد وغيره – جامعة الإمام محمد بن سعود الإسلامية", "11318"),
    ("msira", "seerah", "مختصر سيرة الرسول ﷺ", "شيخ الإسلام محمد بن عبد الوهاب (ت ١٢٠٦هـ)", F_MSIRA,
     "وزارة الشؤون الإسلامية والأوقاف والدعوة والإرشاد – السعودية، ط١ ١٤١٨هـ", "31465"),
    ("fusul", "seerah", "الفصول في سيرة الرسول ﷺ", "الحافظ إسماعيل بن عمر بن كثير (ت ٧٧٤هـ)", F_FUSUL,
     "تحقيق محمد العيد الخطراوي ومحيي الدين مستو – مؤسسة علوم القرآن، ط٣ ١٤٠٣هـ", "9241"),
    ("zad", "seerah", "زاد المعاد في هدي خير العباد", "الإمام ابن قيم الجوزية (ت ٧٥١هـ)", F_ZAD,
     "مؤسسة الرسالة، بيروت – مكتبة المنار الإسلامية، الكويت، ط٢٧ ١٤١٥هـ (٥ مجلدات)", "21713"),
]
QAWL = ("القول المفيد على كتاب التوحيد", "الشيخ محمد بن صالح العثيمين (ت ١٤٢١هـ)",
        "مجموع فتاوى ورسائل العثيمين، المجلدان ٩ و١٠ – دار الوطن ودار الثريا، الطبعة الأخيرة ١٤١٣هـ", "12293")

AR = str.maketrans("0123456789", "٠١٢٣٤٥٦٧٨٩")
PAGE = re.compile(r"PageV(\d+)P(\d+)")
MS = re.compile(r"\s*ms\d+\s*")
TAGS = re.compile(r"</?span[^>]*>")
# أرقام الحواشي التحريرية الملحقة بالآيات والجمل (الحواشي نفسها غير موجودة في النسخة الرقمية)
FN = re.compile(r"(?<=[}\]»\"”)])\s*\d{1,2}(?:\s+\d{1,2})*\.?(?=[\s.،؛:]|$)|(?<=[.:؛،])\s+\d{1,2}\.(?=\s|$)|^\d{1,2}\.?$")
FN_PAREN = re.compile(r"\s?\(\d{1,2}\)")  # إحالات حواشٍ بصيغة (1) في مختصر السيرة

LOG = []


def log(m):
    LOG.append(m)
    print(m, file=sys.stderr)


def norm(s):
    s = re.sub(r"[ً-ٰٟـ]", "", s)
    s = re.sub("[إأآٱ]", "ا", s).replace("ى", "ي").replace("ة", "ه").replace("ؤ", "و").replace("ئ", "ي")
    return " ".join(re.sub(r"[^ء-ي0-9 ]+", " ", s).split())


def body_lines(path):
    lines = open(path, encoding="utf-8").read().split("\n")
    i = next(k for k, l in enumerate(lines) if l.startswith("#META#Header#End#"))
    return lines[i + 1:]


def parse(lines):
    """يحوّل نص OpenITI mARkdown إلى أقسام: [(title, [paragraphs], first_page)]."""
    # علامة PageVxxPyyy في OpenITI تأتي في نهاية الصفحة، فبداية القسم في الصفحة التالية لآخر علامة قبله.
    sections, cur, paras, page, first_page = [], None, [], None, None
    pending = True

    def flush():
        if cur is not None or paras:
            sections.append((cur, [p for p in paras if p], first_page))

    for raw in lines:
        m = PAGE.search(raw)
        if m:
            page = (int(m.group(1)), int(m.group(2)))
            if pending and first_page is None:
                first_page = page
            pending = False
        line = TAGS.sub("", PAGE.sub("", raw))
        line = MS.sub(" ", line)
        if line.startswith("### |"):
            flush()
            cur = line.lstrip("#| ").strip().strip("[]").strip()
            paras, first_page = [], ((page[0], page[1] + 1) if page and page[1] > 0 else None)
            pending = first_page is None
            continue
        if line.startswith("# "):
            paras.append(line[2:].strip())
        elif line.startswith("~~"):
            t = line[2:].strip()
            if paras:
                paras[-1] = (paras[-1] + " " + t).strip()
            else:
                paras.append(t)
        elif line.strip() and not line.startswith("#"):
            paras.append(line.strip())
    flush()
    return sections


def clean(p, paren=False):
    p = FN.sub("", p)
    if paren:
        p = FN_PAREN.sub("", p)
    p = re.sub(r"\s+", " ", p).strip()
    return p


def page_label(pg, vols):
    if not pg:
        return None
    v, n = pg
    if n <= 0:
        return None
    return ((f"ج{v} " if vols > 1 and v else "") + f"ص{n}").translate(AR)


def build(args):
    src = args.src
    if os.path.exists(args.out):
        os.remove(args.out)
    db = sqlite3.connect(args.out)
    db.executescript("""
CREATE TABLE meta(key TEXT PRIMARY KEY, value TEXT);
CREATE TABLE book(id TEXT PRIMARY KEY, category TEXT, title TEXT, author TEXT, edition TEXT, source_url TEXT,
  sharh_title TEXT, sharh_author TEXT, sharh_edition TEXT, sharh_url TEXT, sections INTEGER, sort INTEGER);
CREATE TABLE section(id INTEGER PRIMARY KEY, book_id TEXT, idx INTEGER, title TEXT, text TEXT, page TEXT,
  sharh TEXT, sharh_page TEXT);
CREATE INDEX section_b ON section(book_id, idx);
""")
    db.execute("INSERT INTO meta VALUES('books_version',?)", (str(BOOKS_VERSION),))

    for sort, (bid, cat, title, author, rel, edition, sh) in enumerate(BOOKS, 1):
        path = os.path.join(src, rel)
        vols = 5 if bid == "zad" else 1
        secs = parse(body_lines(path))
        out = []
        for t, paras, pg in secs:
            paras = [clean(p, bid == "msira") for p in paras]
            paras = [p for p in paras if p]
            if not paras and not t:
                continue
            if t is None:
                if not paras:
                    continue
                t = "تمهيد"
            if bid == "tawhid" and t.startswith("بلب "):
                log(f"[tawhid] تصحيح خطأ مطبعي في العنوان: «{t[:20]}…» ← «باب»")
                t = "باب" + t[3:]
            out.append((t, "\n".join(paras), page_label(pg, vols)))
        # دمج العناوين الفارغة (مثل عناوين الأجزاء) مع ما بعدها لتبقى ظاهرة في الفهرس
        merged = []
        for t, text, pg in out:
            merged.append([t, text, pg])
        sharh = {}
        if bid == "tawhid":
            sharh = align_qawl(src, merged)
        url = f"{OPENITI}/{rel.split('/')[0]}/blob/master/{'/'.join(rel.split('/')[1:])}"
        qa = QAWL if bid == "tawhid" else (None, None, None, None)
        db.execute("INSERT INTO book VALUES(?,?,?,?,?,?,?,?,?,?,?,?)",
                   (bid, cat, title, author, edition + f" – عن المكتبة الشاملة (رقم {sh}) عبر مشروع OpenITI", url,
                    qa[0], qa[1], (qa[2] + f" – عن المكتبة الشاملة (رقم {qa[3]}) عبر مشروع OpenITI") if qa[0] else None,
                    f"{OPENITI}/1425AH/blob/master/{'/'.join(F_QAWL.split('/')[1:])}" if qa[0] else None,
                    len(merged), sort))
        for i, (t, text, pg) in enumerate(merged, 1):
            s, sp = sharh.get(i - 1, (None, None))
            db.execute("INSERT INTO section(book_id,idx,title,text,page,sharh,sharh_page) VALUES(?,?,?,?,?,?,?)", (bid, i, t, text, pg, s, sp))
        chars = sum(len(x[1]) for x in merged)
        log(f"[{bid}] {len(merged)} sections, {chars:,} chars" + (f", sharh on {len(sharh)} abwab" if sharh else ""))

    db.execute("INSERT INTO meta VALUES('build_log',?)", ("\n".join(LOG),))
    db.commit()
    db.execute("VACUUM")
    db.close()


def align_qawl(src, tawhid):
    """يربط كل باب من متن كتاب التوحيد بموضع شرحه في القول المفيد (المجلدان ٩ و١٠ من مجموع الفتاوى)."""
    lines = body_lines(os.path.join(src, F_QAWL))
    # يبدأ الشرح بعد نهاية المجلد الثامن مباشرة («بسم الله … قال الشيخ محمد بن عبد الوهاب»)
    a = next(k for k, l in enumerate(lines) if "PageV08P692" in l)
    b = next(k for k, l in enumerate(lines) if "PageV11P" in l)
    e = max(k for k in range(a, b) if lines[k].startswith("### | رسالة الأصول"))
    body = lines[a + 1:e]
    # مرشحات بداية الأبواب: العناوين، والأسطر التي تبدأ بـ «باب». يُضم إلى كل مرشح السطران التاليان
    # لأن نص الآية في تراجم «باب قول الله تعالى:» يأتي في السطر الذي يليه.
    STOP = {"باب", "ما", "جاء", "في", "من", "قول", "الله", "تعالي", "قوله", "ان", "علي", "الي", "او", "لا", "عن"}
    cands = []
    for k, l in enumerate(body):
        t = TAGS.sub("", l).lstrip("#|~ ").strip()
        head = l.startswith("### |")
        if not (head or t.startswith("باب") or t.startswith("[باب")):
            continue
        if head and re.fullmatch(r"[\d\- .]*", t):
            continue
        ctx = " ".join(TAGS.sub("", x).lstrip("#|~ ") for x in body[k:k + 3] if not x.startswith("# PageV"))
        words = norm(ctx).split()[:30]
        cands.append((k, set(w for w in words if w not in STOP), norm(t).startswith("باب")))

    def key(title):
        w = re.sub(r"^باب \d+ ", "باب ", norm(title)).split()
        k = [x for x in w if x not in STOP and len(x) > 2][:7]
        return k or [x for x in w if x not in STOP][:3]

    babs = [i for i, (t, _, _) in enumerate(tawhid) if norm(t).startswith("باب")]
    keys = [key(tawhid[i][0]) for i in babs]

    def score(ki, c):
        k = keys[ki]
        if not k:
            return 0.5 if c[2] else -1
        hit = sum(1 for w in k if w in c[1])
        r = max(hit / min(len(k), 5), sum(1 for w in k[:3] if w in c[1]) / min(len(k), 3))
        if r < 0.6:
            return -1
        return r + (0.3 if c[2] else 0)

    # محاذاة تسلسلية (برمجة ديناميكية): كل باب يقابل مرشحاً واحداً بعد سابقه أو يبقى بلا مقابل
    n, m = len(babs), len(cands)
    NEG = -1e9
    f = [[0.0] * (m + 1) for _ in range(n + 1)]
    bt = [[0] * (m + 1) for _ in range(n + 1)]
    for i in range(1, n + 1):
        for j in range(0, m + 1):
            best, how = f[i - 1][j], 0          # الباب i بلا مقابل
            if j > 0 and f[i][j - 1] > best:
                best, how = f[i][j - 1], 1      # تخطي المرشح j
            if j > 0:
                sc = score(i - 1, cands[j - 1])
                if sc > 0 and f[i - 1][j - 1] + sc > best:
                    best, how = f[i - 1][j - 1] + sc, 2
            f[i][j], bt[i][j] = best, how
    match = [None] * n
    i, j = n, m
    while i > 0:
        h = bt[i][j]
        if h == 2:
            match[i - 1] = cands[j - 1][0]; i -= 1; j -= 1
        elif h == 1:
            j -= 1
        else:
            i -= 1
    out = {}
    starts = [None] * len(tawhid)
    for bi, k in zip(babs, match):
        starts[bi] = k
        if k is None:
            log(f"[qawl] لم يُعثر على شرح الباب: {tawhid[bi][0][:70]}")
    # المقدمة وباب «كتاب التوحيد» الأول: من بداية الشرح حتى أول باب
    idx = [(i, s) for i, s in enumerate(starts) if s is not None]
    first_bab = idx[0][1] if idx else len(body)
    intro_i = next((i for i, (t, _, _) in enumerate(tawhid) if norm(t).startswith("كتاب التوحيد")), None)
    segs = []
    if intro_i is not None:
        segs.append((intro_i, 0, first_bab))
    for j, (i, s) in enumerate(idx):
        end = idx[j + 1][1] if j + 1 < len(idx) else len(body)
        segs.append((i, s, end))
    for i, s, en in segs:
        secs = parse(body[s:en])
        paras, page = [], None
        for t, ps, pg in secs:
            page = page or pg
            if t and not re.fullmatch(r"[\d\- .]*", t):
                paras.append("【" + t + "】")
            elif t:
                paras.append(t.strip())
            paras.extend(clean(p) for p in ps)
        text = "\n".join(p for p in paras if p)
        out[i] = (text, page_label(page, 2))
    return out


if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("--src", default="/tmp/src")
    ap.add_argument("--out", required=True)
    build(ap.parse_args())
