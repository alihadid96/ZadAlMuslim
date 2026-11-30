#!/usr/bin/env python3
"""فحص حزمة الكتب (books.db): اكتمال الأقسام، وربط شرح «القول المفيد» بكل أبواب كتاب التوحيد، وعدم وجود نصوص فارغة غير متوقعة."""
import sqlite3, sys, re

db = sqlite3.connect(sys.argv[1])
ok = True


def check(cond, msg):
    global ok
    print(("OK   " if cond else "FAIL ") + msg)
    ok &= bool(cond)


books = {r[0]: r for r in db.execute("SELECT id,title,sections FROM book")}
check(set(books) == {"tawhid", "msira", "fusul", "zad"}, f"الكتب الأربعة موجودة: {sorted(books)}")
expect_min = {"tawhid": 67, "msira": 190, "fusul": 95, "zad": 1200}
for b, n in expect_min.items():
    cnt, chars = db.execute("SELECT count(*), sum(length(text)) FROM section WHERE book_id=?", (b,)).fetchone()
    check(cnt >= n and cnt == books[b][2], f"{b}: {cnt} قسماً ({chars:,} حرفاً)")
    empty = db.execute("SELECT count(*) FROM section WHERE book_id=? AND length(text)=0", (b,)).fetchone()[0]
    check(empty <= cnt * 0.08, f"{b}: عناوين جامعة بلا نص {empty} (مسموح ≤ ٨٪)")
    bad = db.execute("SELECT count(*) FROM section WHERE book_id=? AND (text LIKE '%PageV%' OR text LIKE '%#META%' OR text LIKE '%~~%')", (b,)).fetchone()[0]
    check(bad == 0, f"{b}: لا بقايا ترميز OpenITI")
abwab = db.execute("SELECT count(*) FROM section WHERE book_id='tawhid' AND title LIKE 'باب%'").fetchone()[0]
with_sharh = db.execute("SELECT count(*) FROM section WHERE book_id='tawhid' AND title LIKE 'باب%' AND length(sharh)>1500").fetchone()[0]
check(abwab == 66, f"كتاب التوحيد: {abwab} باباً")
check(with_sharh == abwab, f"القول المفيد: شرح مربوط بـ {with_sharh}/{abwab} باب")
# كل شرح يبدأ بعنوان الباب نفسه (تحقق من صحة الربط): أول كلمتين مميزتين من عنوان الباب تظهران في أول ٤٠٠ حرف من شرحه
def norm(s):
    s = re.sub(r"[ً-ٰٟـ]", "", s)
    s = re.sub("[إأآ]", "ا", s).replace("ى", "ي").replace("ة", "ه")
    return " ".join(re.sub(r"[^ء-ي ]+", " ", s).split())
STOP = {"باب", "ما", "جاء", "في", "من", "قول", "الله", "تعالي", "ان", "علي", "الي", "او", "لا"}
mism = []
for idx, t, sh in db.execute("SELECT idx,title,sharh FROM section WHERE book_id='tawhid' AND title LIKE 'باب%'"):
    kw = [w for w in norm(t).split() if w not in STOP and len(w) > 2][:2]
    head = norm((sh or "")[:400])
    if kw and not any(w in head for w in kw):
        mism.append((idx, t[:40]))
check(not mism, f"تطابق عنوان الباب مع بداية شرحه (غير متطابق: {mism})")
print("\nALL BOOK CHECKS PASSED" if ok else "\nBOOK CHECKS FAILED")
sys.exit(0 if ok else 1)
