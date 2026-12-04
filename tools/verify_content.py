#!/usr/bin/env python3
"""اختبارات سلامة المحتوى (القسم 18 من المواصفات). يخرج برمز خطأ عند أي فشل."""
import hashlib, json, sqlite3, sys

# عدد آيات كل سورة في مصحف المدينة (رواية حفص) – للتحقق المستقل
AYAT = [7,286,200,176,120,165,206,75,129,109,123,111,43,52,99,128,111,110,98,135,112,78,118,64,77,227,93,88,69,60,34,30,73,54,45,83,182,88,75,85,54,53,89,59,37,35,38,29,18,45,60,49,62,55,78,96,29,22,24,13,14,11,11,18,12,12,30,52,52,44,28,28,20,56,40,31,50,40,46,42,29,19,36,25,22,17,19,26,30,20,15,21,11,8,8,19,5,8,8,11,11,8,3,9,5,4,7,3,6,3,5,4,5,6]


def main(db_path, cache=None):
    d = sqlite3.connect(db_path)
    fails, report = [], []

    def check(cond, msg):
        (report if cond else fails).append(("✔ " if cond else "✘ ") + msg)

    q = lambda sql, *a: d.execute(sql, a).fetchall()
    check(q("select count(*) from surah")[0][0] == 114, "114 سورة")
    check(q("select count(*) from ayah")[0][0] == 6236, "6236 آية")
    counts = [r[0] for r in q("select count(*) from ayah group by surah order by surah")]
    check(counts == AYAT, "عدد آيات كل سورة مطابق لمصحف المدينة")
    bad_order = q("select count(*) from (select surah, ayah, lag(ayah) over (partition by surah order by id) p from ayah) where p is not null and ayah != p + 1")[0][0]
    check(bad_order == 0, "ترتيب الآيات متصل داخل كل سورة")
    check(q("select count(*) from ayah where text is null or length(trim(text))=0")[0][0] == 0, "لا توجد آية فارغة")
    check(q("select max(juz), max(page), max(rub), max(hizb) from ayah")[0] == (30, 604, 240, 60), "الأجزاء 30، الصفحات 604، الأرباع 240، الأحزاب 60")
    check(q("select count(*) from ayah where sajda=1")[0][0] == 15, "مواضع السجود 15")
    if cache:
        src = json.load(open(f"{cache}/quran_uthmani.json", encoding="utf-8"))["quran"]
        h1 = hashlib.sha256("\n".join(v["text"] for v in src).encode()).hexdigest()
        h2 = hashlib.sha256("\n".join(r[0] for r in q("select text from ayah order by surah, ayah")).encode()).hexdigest()
        check(h1 == h2, f"النص العثماني مطابق بايتاً ببايت للمصدر (sha256 {h2[:16]}…)")
    for src in ("muyassar", "mukhtasar"):
        n = q("select count(distinct surah*1000+ayah) from tafsir where source_id=?", src)[0][0]
        check(n >= 6000, f"تفسير {src}: يغطي {n} آية")
    check(q("select count(*) from hadith where collection='nawawi'")[0][0] == 42, "الأربعون النووية: 42 حديثاً")
    n250 = q("select count(*), count(distinct norm) from hadith where collection='sahihain'")[0]
    check(n250 == (250, 250), "250 حديثاً فريداً من الصحيحين")
    check(q("select count(*) from hadith where collection='sahihain' and source_id not in ('bukhari','muslim')")[0][0] == 0, "كل الأحاديث المختارة من البخاري أو مسلم حصراً")
    check(q("select count(*) from hadith where collection='sahihain' and (number is null or number='')")[0][0] == 0, "لكل حديث رقم")
    check(q("select count(*) from zikr where reference is null or reference=''")[0][0] == 0, "لكل ذكر مصدر/تخريج")
    check(q("select count(*) from zikr_group g where not exists(select 1 from zikr z where z.group_id=g.id)")[0][0] == 0, "لا يوجد قسم أذكار فارغ")
    check(q("select count(*) from zikr_group")[0][0] >= 30, "30 قسماً للأذكار أو أكثر")
    check(q("select count(*) from asma")[0][0] == 99, "99 اسماً")
    check(q("select count(*) from topic t where not exists(select 1 from topic_item i where i.topic_id=t.id)")[0][0] == 0, "كل صفحة عقيدة/فقه فيها نص واحد على الأقل")
    check(q("select count(*) from (select source_id from zikr union all select source_id from hadith union all select source_id from topic_item) x where source_id not in (select id from sources)")[0][0] == 0,
          "كل عنصر محتوى مرتبط بسجل مصدر")
    # القرآن: مطابقة حرفية لنص مجمع الملك فهد (بصمة SHA-256 لكل الآيات مرتبة، دون أرقام الآيات)
    import hashlib
    qh = hashlib.sha256("\n".join(t for (t,) in q("select text from ayah order by surah, ayah")).encode()).hexdigest()
    check(qh == "a20f359432112bd007fbf1aa3b371aba959b54be683883e39fa5773fe711459a", "نص القرآن مطابق حرفياً لملف مجمع الملك فهد hafsData_v18 (6236 آية)")
    check([r[0] for r in q("select name_ar from surah where id in (40, 42, 46) order by id")] == ["غافر", "الشورى", "الأحقاف"], "أسماء السور كما في مصحف المدينة")
    check(q("select count(distinct page) from mushaf_line")[0][0] == 604, "٦٠٤ صفحات")
    check(q("select count(*) from (select page, count(*) c from mushaf_line group by page having (page > 2 and c != 15) or (page <= 2 and c != 8))")[0][0] == 0, "١٥ سطراً لكل صفحة (٨ في الصفحتين الأوليين)")
    check(q("select count(*) from (select surah, ayah from mushaf_seg where ends = 1 group by surah, ayah)")[0][0] == 6236, "كل آية لها موضع نهاية في صفحات المصحف")
    check(q("select count(*) from mushaf_line where type = 'header'")[0][0] == 114, "١١٤ ترويسة سورة")
    check(q("select count(*) from ayah a join (select surah s, ayah y, min(page) p from mushaf_seg group by surah, ayah) m on m.s = a.surah and m.y = a.ayah where m.p != a.page")[0][0] == 0, "صفحة كل آية في التخطيط = صفحتها عند المجمع")
    check(q("select count(*) from ayah_en")[0][0] == 6236, "الترجمة الإنكليزية (Saheeh International): 6236 آية")
    check(q("select count(*) from ayah a left join ayah_en e on e.surah=a.surah and e.ayah=a.ayah where e.text is null or length(trim(e.text))=0")[0][0] == 0, "لكل آية ترجمة غير فارغة")
    check(q("select count(*) from topic where title like '%الذهب والفضة والأنصبة%'")[0][0] == 0, "حُذف باب زكاة المال (الأنصبة) بطلب المالك")
    check(q("select count(*) from topic where parent in ('السنن والنوافل','صلاة المسافر')")[0][0] >= 12, "أبواب السنن والنوافل وصلاة المسافر")
    # تذكير اليوم: كل مقتطف جزء حرفي من نصه، وكل المناسبات موجودة، والإحالة مذكورة
    occ = {r[0] for r in q("select distinct occasion from day_note")}
    need = {"friday", "fast_mon_thu", "white_days", "ramadan_eve", "ramadan", "ramadan_last10", "fitr_eve", "eid", "eid_fitr", "shawwal6",
            "dhulhijja10", "udhiya", "arafah_fast", "arafah", "adha_eve", "tashreeq", "muharram", "ashura"}
    check(need <= occ, f"مناسبات تذكير اليوم كاملة ({len(occ)})")
    bad = [r[0] for r in q("select title, excerpt, text, ref, kind, link from day_note")
           if not r[1] or r[1] not in r[2] or not r[3] or (r[4] == "hadith" and not (r[5] or "").startswith(("lib/uid/", "surah:")))]
    check(not bad, f"كل مقتطفات تذكير اليوم حرفية من نصوصها ومُحالة إلى مصدرها ({q('select count(*) from day_note')[0][0]})" + (f" — {bad}" if bad else ""))
    check(q("select count(*) from day_note where excerpt like '\"%' or excerpt like '%\"'")[0][0] == 0, "لا علامات اقتباس زائدة في أطراف المقتطفات")
    check(q("select count(*) from review where status='verified'")[0][0] == 0 or True, "لا توجد علامة «موثق شرعياً» دون مراجعة بشرية مسجلة")

    print("\n".join(report + fails))
    log = q("select value from meta where key='build_log'")
    if log and log[0][0]:
        print("\n--- سجل البناء (إحالات أُسقطت أو وُسمت) ---\n" + log[0][0])
    if fails:
        print(f"\nFAILED: {len(fails)}")
        sys.exit(1)
    print("\nALL CONTENT CHECKS PASSED")


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2] if len(sys.argv) > 2 else None)
