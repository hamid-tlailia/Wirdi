#!/usr/bin/env python3
"""يبني quran-data.js: نص المصحف (حفص، مجمع الملك فهد) مقسّمًا على صفحات مصحف المدينة (604).

المصدر: https://github.com/fawazahmed0/quran-api (Unlicense)
  - editions/ara-quranuthmanihaf.json  نص الآيات
  - info.json                          رقم الصفحة والجزء لكل آية، وأسماء السور

إصلاح في المصدر: في 2415 موضعًا فُصلت الألف أو الياء عن التنوين المفتوح بمسافة
(مثل «مِهَٰدࣰ ا»). نعيد وصلها فقط حين تنتهي الكلمة السابقة بتنوين مفتوح (U+08F0–08F2)،
فلا تتأثر الحروف المقطّعة مثل «ق» و«ن».

الاستعمال:
    python3 tools/build_quran.py            # يحمّل المصدر ويكتب quran-data.js
    python3 tools/build_quran.py DIR        # يستعمل نسخة محمّلة في DIR
"""
import json
import os
import re
import sys
import unicodedata
import urllib.request

BASE = "https://cdn.jsdelivr.net/gh/fawazahmed0/quran-api@1/"
OPEN_TANWEEN = re.compile("[ࣰࣱࣲ][ّٰ]*$")
# أسماء السور بالإملاء المعتاد
SURAH_NAMES = (
    "الفاتحة البقرة آل_عمران النساء المائدة الأنعام الأعراف الأنفال التوبة يونس هود يوسف الرعد إبراهيم الحجر النحل الإسراء الكهف مريم طه الأنبياء الحج المؤمنون النور الفرقان الشعراء النمل القصص العنكبوت الروم لقمان السجدة الأحزاب سبأ فاطر يس الصافات ص الزمر غافر فصلت الشورى الزخرف الدخان الجاثية الأحقاف محمد الفتح الحجرات ق الذاريات الطور النجم القمر الرحمن الواقعة الحديد المجادلة الحشر الممتحنة الصف الجمعة المنافقون التغابن الطلاق التحريم الملك القلم الحاقة المعارج نوح الجن المزمل المدثر القيامة الإنسان المرسلات النبأ النازعات عبس التكوير الانفطار المطففين الانشقاق البروج الطارق الأعلى الغاشية الفجر البلد الشمس الليل الضحى الشرح التين العلق القدر البينة الزلزلة العاديات القارعة التكاثر العصر الهمزة الفيل قريش الماعون الكوثر الكافرون النصر المسد الإخلاص الفلق الناس"
).split(" ")


def load(name, src_dir):
    if src_dir:
        with open(os.path.join(src_dir, os.path.basename(name)), encoding="utf-8") as f:
            return json.load(f)
    with urllib.request.urlopen(BASE + name, timeout=120) as r:
        return json.loads(r.read().decode("utf-8"))


def fix_tanween(text):
    out, joined = [], 0
    for tok in text.split(" "):
        base = "".join(c for c in tok if unicodedata.category(c) != "Mn")
        if out and base in ("ا", "ى") and OPEN_TANWEEN.search(out[-1]):
            out[-1] += tok
            joined += 1
        else:
            out.append(tok)
    return " ".join(out), joined


def main():
    src_dir = sys.argv[1] if len(sys.argv) > 1 else None
    info = load("info.json", src_dir)
    text = {(v["chapter"], v["verse"]): v["text"] for v in load("editions/ara-quranuthmanihaf.json", src_dir)["quran"]}

    pages = [[] for _ in range(604)]
    juz = [0] * 604
    names = [n.replace("_", " ") for n in SURAH_NAMES]
    assert len(names) == 114
    total_joined = 0
    for ch in info["chapters"]:
        for v in ch["verses"]:
            t, n = fix_tanween(text[(ch["chapter"], v["verse"])])
            total_joined += n
            p = v["page"] - 1
            pages[p].append([ch["chapter"], v["verse"], t])
            if not juz[p]:
                juz[p] = v["juz"]

    left = sum(
        1 for pg in pages for _, _, t in pg for w in t.split(" ")
        if "".join(c for c in w if unicodedata.category(c) != "Mn") in ("ا", "ى")
    )
    assert total_joined == 2415 and left == 0, (total_joined, left)
    assert sum(len(p) for p in pages) == 6236
    assert pages[1][0][:2] == [2, 1] and pages[581][0][:2] == [78, 1] and pages[603][0][:2] == [112, 1]

    out = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "quran-data.js")
    with open(out, "w", encoding="utf-8") as f:
        f.write("// مُولَّد بـ tools/build_quran.py — لا تعدّله يدويًا.\n")
        f.write("// نص المصحف برواية حفص (مجمع الملك فهد) مقسّمًا على صفحات مصحف المدينة.\n")
        f.write("const QURAN_SURAHS = " + json.dumps(names, ensure_ascii=False) + ";\n")
        f.write("const QURAN_JUZ = " + json.dumps(juz) + ";\n")
        f.write("const QURAN_PAGES = " + json.dumps(pages, ensure_ascii=False, separators=(",", ":")) + ";\n")
    print(f"pages=604 verses=6236 joined={total_joined} -> {os.path.relpath(out)}")


if __name__ == "__main__":
    main()
