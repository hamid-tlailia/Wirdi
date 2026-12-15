// برنامج رمضان — يظهر وحده مع دخول رمضان (التقويم الهجري أم القرى) ويختفي بعد العيد.
// ختمة بخطة تتكيّف، سجل التراويح والتهجّد والصيام والصدقة، العشر الأواخر،
// عدّ الإفطار والإمساك، أوراد رمضانية، ولوحة الشهر.

const IMSAK_MIN = 10; // الإمساك قبل الفجر بعشر دقائق
const BASE_WIRDS = WIRDS.slice();

const RAMADAN_WIRDS = {
  khatma: {
    id: "khatma", type: "khatma", title: "ختمة رمضان", short: "الختمة", icon: "book", period: "day",
    subtitle: "ورد اليوم موزّع على الصلوات",
    steps: [{ title: "صفحات اليوم", text: "", count: 1 }],
  },
  iftar: {
    id: "iftar", title: "دعاء الإفطار", short: "الإفطار", icon: "moon", period: "evening", subtitle: "عند الفطر",
    steps: [{
      title: "دعاء الإفطار",
      text: "ذَهَبَ الظَّمَأُ، وَابْتَلَّتِ الْعُرُوقُ، وَثَبَتَ الْأَجْرُ إِنْ شَاءَ اللَّهُ",
      count: 1,
      benefit: "كان النبي ﷺ إذا أفطر قال ذلك، و«للصائم عند فطره دعوة ما تُرد».",
      source: "رواه أبو داود · ابن ماجه",
    }],
  },
  qadr: {
    id: "qadr", title: "دعاء ليلة القدر", short: "ليلة القدر", icon: "star", period: "day", subtitle: "العشر الأواخر",
    steps: [{
      title: "اللهم إنك عفو",
      text: "اللَّهُمَّ إِنَّكَ عَفُوٌّ تُحِبُّ الْعَفْوَ فَاعْفُ عَنِّي",
      count: 100,
      benefit: "قالت عائشة: يا رسول الله، أرأيت إن علمتُ أيّ ليلة ليلة القدر ما أقول فيها؟ قال: «قولي: اللهم إنك عفو تحب العفو فاعف عني».",
      source: "رواه الترمذي وابن ماجه",
    }],
  },
};

const TAHAJJUD_DUAS = [
  {
    title: "دعاء الاستفتاح في قيام الليل",
    text: "اللَّهُمَّ لَكَ الْحَمْدُ، أَنْتَ قَيِّمُ السَّمَاوَاتِ وَالْأَرْضِ وَمَنْ فِيهِنَّ، وَلَكَ الْحَمْدُ، أَنْتَ نُورُ السَّمَاوَاتِ وَالْأَرْضِ وَمَنْ فِيهِنَّ، وَلَكَ الْحَمْدُ، أَنْتَ الْحَقُّ، وَوَعْدُكَ الْحَقُّ، وَلِقَاؤُكَ حَقٌّ، وَقَوْلُكَ حَقٌّ، وَالْجَنَّةُ حَقٌّ، وَالنَّارُ حَقٌّ، وَالنَّبِيُّونَ حَقٌّ، وَمُحَمَّدٌ ﷺ حَقٌّ، وَالسَّاعَةُ حَقٌّ، اللَّهُمَّ لَكَ أَسْلَمْتُ، وَبِكَ آمَنْتُ، وَعَلَيْكَ تَوَكَّلْتُ، وَإِلَيْكَ أَنَبْتُ، وَبِكَ خَاصَمْتُ، وَإِلَيْكَ حَاكَمْتُ، فَاغْفِرْ لِي مَا قَدَّمْتُ وَمَا أَخَّرْتُ، وَمَا أَسْرَرْتُ وَمَا أَعْلَنْتُ، أَنْتَ الْمُقَدِّمُ وَأَنْتَ الْمُؤَخِّرُ، لَا إِلَهَ إِلَّا أَنْتَ",
    source: "متفق عليه — كان النبي ﷺ يقوله إذا قام من الليل يتهجّد",
  },
  {
    title: "إذا استيقظ من الليل",
    text: "لَا إِلَهَ إِلَّا اللَّهُ وَحْدَهُ لَا شَرِيكَ لَهُ، لَهُ الْمُلْكُ وَلَهُ الْحَمْدُ، وَهُوَ عَلَى كُلِّ شَيْءٍ قَدِيرٌ، الْحَمْدُ لِلَّهِ، وَسُبْحَانَ اللَّهِ، وَلَا إِلَهَ إِلَّا اللَّهُ، وَاللَّهُ أَكْبَرُ، وَلَا حَوْلَ وَلَا قُوَّةَ إِلَّا بِاللَّهِ — ثم: اللَّهُمَّ اغْفِرْ لِي",
    source: "رواه البخاري — «من قالها ثم دعا استُجيب له، فإن توضأ وصلى قُبلت صلاته»",
  },
  {
    title: "دعاء القنوت في الوتر",
    text: "اللَّهُمَّ اهْدِنِي فِيمَنْ هَدَيْتَ، وَعَافِنِي فِيمَنْ عَافَيْتَ، وَتَوَلَّنِي فِيمَنْ تَوَلَّيْتَ، وَبَارِكْ لِي فِيمَا أَعْطَيْتَ، وَقِنِي شَرَّ مَا قَضَيْتَ، فَإِنَّكَ تَقْضِي وَلَا يُقْضَى عَلَيْكَ، وَإِنَّهُ لَا يَذِلُّ مَنْ وَالَيْتَ، تَبَارَكْتَ رَبَّنَا وَتَعَالَيْتَ",
    source: "رواه أبو داود والترمذي — علّمه النبي ﷺ للحسن بن علي",
  },
  {
    title: "بعد الوتر",
    text: "سُبْحَانَ الْمَلِكِ الْقُدُّوسِ (ثلاثًا، يمدّ صوته بالثالثة)",
    source: "رواه النسائي",
  },
];

const Ramadan = (() => {
  const hijriFmt = new Intl.DateTimeFormat("en-u-ca-islamic-umalqura-nu-latn", { year: "numeric", month: "numeric", day: "numeric" });
  function hijri(date) {
    const parts = hijriFmt.formatToParts(date);
    const g = (t) => Number(parts.find((p) => p.type === t)?.value);
    return { y: g("year") || g("relatedYear"), m: g("month"), d: g("day") };
  }

  function cfg() {
    S.settings.ramadan = { khatmas: 1, suhoorMin: 30, tahajjudMode: "all", oddAlert: true, preview: false, previewDay: 1, ...(S.settings.ramadan || {}) };
    return S.settings.ramadan;
  }

  /** حالة رمضان الآن */
  function info(now = new Date()) {
    const c = cfg();
    const ti = timeInfo(now);
    const wd = ti.wirdDay;
    const h = hijri(wd);
    let active = h.m === 9, day = h.d, year = String(h.y);
    if (c.preview) { active = true; day = Math.max(1, Math.min(30, c.previewDay)); year = "preview"; }
    const r = { active, day, year, hijri: h, shabanLeft: h.m === 8 ? Math.max(1, 30 - h.d) : null };
    if (!active) return r;
    // طول الشهر: 29 أو 30 يومًا حسب التقويم، لتكتمل الختمة في آخر يوم فعلًا
    if (!c.preview) {
      const len = day === 30 || hijri(addDays(wd, 30 - day)).m === 9 ? 30 : 29;
      if (data(year).len !== len) data(year).len = len;
    }
    r.len = data(year).len || 30;

    const t = dayTimes(wd);
    const tNext = dayTimes(addDays(wd, 1));
    const imsakNext = new Date(tNext.fajr.getTime() - IMSAK_MIN * 60000);
    const afterMaghrib = now >= t.maghrib;
    r.night = day + (afterMaghrib ? 1 : 0);          // ليلة 22 = الليلة التي قبل يوم 22
    r.eidEve = afterMaghrib && !c.preview && hijri(addDays(wd, 1)).m !== 9;
    r.lastTen = r.night >= 21 && !r.eidEve;
    r.oddNight = r.lastTen && r.night % 2 === 1;
    r.lastThird = ti.lastThird;
    r.iftar = t.maghrib;
    r.imsak = imsakNext;
    if (!afterMaghrib) r.phase = { key: "iftar", name: "الإفطار", at: t.maghrib };
    else if (r.eidEve) r.phase = { key: "eid", name: "عيد مبارك" };
    else if (now < imsakNext) r.phase = { key: "imsak", name: "الإمساك", at: imsakNext };
    else r.phase = { key: "fajr", name: "أمسِك — الفجر", at: tNext.fajr };
    return r;
  }

  // ———— البيانات ————
  function data(year) {
    S.ramadan ||= {};
    return (S.ramadan[year] ||= { days: {} });
  }
  function log(year, d) {
    return (data(year).days[d] ||= { fast: false, taraweeh: 0, tahajjud: false, sadaqa: false, prayers: [0, 0, 0, 0, 0], extra: 0 });
  }
  const pagesOf = (l) => (l ? l.prayers.reduce((a, b) => a + b, 0) + (l.extra || 0) : 0);
  function totalRead(year, upTo = 31) {
    const days = data(year).days;
    let s = 0;
    for (const k in days) if (Number(k) < upTo) s += pagesOf(days[k]);
    return s;
  }

  /** خطة الختمة: ورد اليوم يُحسب من الباقي على الأيام الباقية، فإن فاتك يوم توزّع الباقي تلقائيًا */
  function plan(year, day) {
    const total = cfg().khatmas * TOTAL_PAGES;
    const before = totalRead(year, day);
    const remaining = Math.max(0, total - before);
    const daysLeft = Math.max(1, (data(year).len || 30) - day + 1);
    const target = Math.ceil(remaining / daysLeft);
    const perPrayer = Math.ceil(target / 5);
    const today = pagesOf(data(year).days[day]);
    const read = before + today;
    return {
      total, read, today, target, perPrayer,
      nextPage: (read % TOTAL_PAGES) + 1,
      khatmaNo: Math.min(cfg().khatmas, Math.floor(read / TOTAL_PAGES) + 1),
      finished: read >= total,
    };
  }

  // ———— أوراد رمضان داخل قائمة الأوراد ————
  let lastSig = "";
  function applyWirds() {
    const r = info();
    let list = BASE_WIRDS;
    if (r.active) {
      const p = plan(r.year, r.day);
      const k = { ...RAMADAN_WIRDS.khatma, steps: [{ ...RAMADAN_WIRDS.khatma.steps[0], count: Math.max(1, p.target) }] };
      list = BASE_WIRDS.filter((w) => w.id !== "quran").concat(k, RAMADAN_WIRDS.iftar, r.lastTen ? [RAMADAN_WIRDS.qadr] : []);
      // تقدّم الختمة اليوم ينعكس على نسبة اليوم والويدجت
      const pr = (S.prog.khatma ||= { s: 0, c: 0, done: false });
      pr.c = Math.min(p.today, k.steps[0].count);
      pr.done = p.target === 0 ? p.finished : p.today >= p.target;
    }
    WIRDS.length = 0;
    WIRDS.push(...list);
    const sig = WIRDS.map((w) => w.id + ":" + (w.steps?.[0]?.count || 0)).join(",");
    if (sig !== lastSig) { lastSig = sig; pushMeta(); }
  }

  // ———— بطاقة الشاشة الرئيسية ————
  function renderCard() {
    const card = $("#ramadan-card");
    const r = info();
    if (!r.active && r.shabanLeft == null) { card.hidden = true; return; }
    card.hidden = false;
    if (!r.active) {
      card.innerHTML = `<span class="r-moon">${icon("moon")}</span><span class="r-txt"><div class="r-k">شعبان</div>
        <div class="r-t">رمضان بعد نحو ${n(r.shabanLeft)} يومًا</div><div class="r-s">جهّز خطة ختمتك الآن</div></span>`;
      return;
    }
    const p = plan(r.year, r.day);
    const ph = r.phase;
    const when = ph.at ? `${ph.name} ${hm(ph.at)} · ${inText(ph.at - Date.now())}` : ph.name;
    card.innerHTML = `<span class="r-moon">${icon("moon")}</span>
      <span class="r-txt"><div class="r-k">رمضان · اليوم ${n(r.day)}${r.oddNight ? " · ليلة وترية ✨" : ""}</div>
      <div class="r-t">${when}</div>
      <div class="r-bar"><i style="width:${Math.min(100, (p.read / p.total) * 100)}%"></i></div>
      <div class="r-s">الختمة: ${n(p.read)} من ${n(p.total)} صفحة · اليوم ${n(p.today)}/${n(p.target)}</div></span>
      <span class="chev">${icon("chev")}</span>`;
  }

  // ———— شاشة رمضان ————
  function open() {
    showSheet("#ramadan");
    render();
  }

  function render() {
    const r = info();
    const body = $("#r-body");
    if (!r.active) {
      body.innerHTML = `<div class="r-empty">${icon("moon")}<p>${r.shabanLeft != null ? `رمضان بعد نحو ${n(r.shabanLeft)} يومًا` : "يظهر برنامج رمضان تلقائيًا مع دخول الشهر"}</p>
        <p class="hint">اختر خطتك من الآن:</p>${khatmaSeg()}<p class="hint">ويمكنك تجربته الآن من الإعدادات ← «معاينة وضع رمضان».</p></div>`;
      return;
    }
    const c = cfg(), p = plan(r.year, r.day), l = log(r.year, r.day);
    const ph = r.phase;
    const prayers = ["الفجر", "الظهر", "العصر", "المغرب", "العشاء"];

    body.innerHTML = `
      <section class="r-hero">
        <div class="r-day">رمضان · اليوم ${n(r.day)}</div>
        <div class="r-ph">${ph.name}${ph.at ? ` <b>${hm(ph.at)}</b>` : ""}</div>
        ${ph.at ? `<div class="r-left">${inText(ph.at - Date.now())}</div>` : ""}
        <div class="r-times"><span>الإمساك ${hm(r.imsak)}</span><span>الإفطار ${hm(r.iftar)}</span></div>
      </section>

      <section class="r-sec">
        <h3>${icon("book")} ختمة رمضان</h3>
        ${khatmaSeg()}
        <div class="r-prog"><i style="width:${Math.min(100, (p.read / p.total) * 100)}%"></i></div>
        <p class="r-line">قرأت <b>${n(p.read)}</b> من ${n(p.total)} صفحة${c.khatmas > 1 ? ` · الختمة ${n(p.khatmaNo)}` : ""}</p>
        ${p.finished ? `<p class="r-win">ختمت القرآن — تقبّل الله منك ✨</p>` : `
        <p class="r-line">ورد اليوم <b>${n(p.target)}</b> صفحة — <b>${n(p.perPrayer)}</b> بعد كل صلاة · ابدأ من صفحة <b>${n(p.nextPage)}</b></p>
        <div class="r-chips">${prayers.map((nm, i) => `<button class="r-chip ${l.prayers[i] ? "on" : ""}" data-pr="${i}">${nm}<small>${n(l.prayers[i] || p.perPrayer)} ص</small></button>`).join("")}</div>
        <div class="r-extra"><span>صفحات إضافية</span><div class="mini-step"><button data-x="1">+</button><span>${n(l.extra || 0)}</span><button data-x="-1">−</button></div></div>`}
        <button class="btn gold wide r-read" id="r-read">${icon("book")} اقرأ ورد صلاة ${["الفجر", "الظهر", "العصر", "المغرب", "العشاء"][Reader.currentSlot()]} الآن</button>
        <p class="hint">إن فاتك يوم، يُوزَّع الباقي تلقائيًا على الأيام المتبقية.</p>
      </section>

      <section class="r-sec">
        <h3>${icon("checkCircle")} سجل اليوم والليلة</h3>
        ${toggle("fast", "صمتُ اليوم", l.fast)}
        <div class="r-row"><span>التراويح</span><div class="mini-step"><button data-t="2">+</button><span>${l.taraweeh ? n(l.taraweeh) + " ركعات" : "—"}</span><button data-t="-2">−</button></div></div>
        ${toggle("tahajjud", "قمتُ الليل (تهجّد)", l.tahajjud)}
        ${toggle("sadaqa", "تصدّقتُ اليوم", l.sadaqa)}
      </section>

      <section class="r-sec ${r.lastTen ? "r-ten" : ""}">
        <h3>${icon("star")} العشر الأواخر وليلة القدر</h3>
        ${r.lastTen
          ? `<p class="r-line"><b>الليلة ${n(r.night)}</b>${r.oddNight ? " — ليلة وترية، تحرَّ فيها ليلة القدر ✨" : " — من العشر الأواخر"}</p>
             ${r.lastThird ? `<p class="r-line">الثلث الأخير من الليل يبدأ <b>${hm(r.lastThird)}</b></p>` : ""}
             <button class="btn gold wide" id="r-qadr">دعاء ليلة القدر (100 مرة)</button>`
          : `<p class="r-line">تبقّى <b>${n(Math.max(0, 21 - r.night))}</b> ${21 - r.night === 1 ? "ليلة" : "ليالٍ"} على العشر الأواخر</p>
             <p class="hint">«تحرّوا ليلة القدر في الوتر من العشر الأواخر من رمضان» — متفق عليه</p>`}
      </section>

      <section class="r-sec">
        <h3>${icon("moon")} أدعية التهجّد</h3>
        ${TAHAJJUD_DUAS.map((d) => `<details class="r-dua"><summary>${d.title}</summary><p class="r-dua-t">${d.text}</p><p class="source">${d.source}</p></details>`).join("")}
      </section>

      <section class="r-sec">
        <h3>${icon("sparkle")} لوحة رمضان</h3>
        <div class="r-board">${board(r)}</div>
        <div class="r-legend"><span><i class="l3"></i>صيام + قيام + ورد</span><span><i class="l1"></i>جزء</span><span>✦ ليلة وترية</span></div>
      </section>

      <section class="r-sec">
        <h3>${icon("settings")} التنبيهات</h3>
        <div class="r-row"><span>تنبيه السحور قبل الإمساك</span><div class="mini-step"><button data-s="5">+</button><span>${c.suhoorMin ? n(c.suhoorMin) + " د" : "متوقف"}</span><button data-s="-5">−</button></div></div>
        <div class="r-row r-col"><span>تنبيه التهجّد (أول الثلث الأخير)</span>
          <div class="seg" id="r-tmode">${[["all", "كل الليالي"], ["ten", "العشر الأواخر"], ["off", "إيقاف"]].map(([v, t]) => `<button data-tm="${v}" aria-pressed="${c.tahajjudMode === v}">${t}</button>`).join("")}</div></div>
        ${toggle("oddAlert", "تنبيه الليالي الوترية (عند المغرب)", c.oddAlert, "cfg")}
      </section>`;
  }

  const toggle = (k, label, on, scope = "log") =>
    `<label class="r-row"><span>${label}</span><input type="checkbox" class="switch" data-${scope}="${k}" ${on ? "checked" : ""}></label>`;
  const khatmaSeg = () =>
    `<div class="seg r-seg">${[1, 2].map((k) => `<button data-k="${k}" aria-pressed="${cfg().khatmas === k}">${k === 1 ? "ختمة واحدة" : "ختمتان"}</button>`).join("")}</div>`;

  function board(r) {
    let html = "";
    for (let d = 1; d <= r.len; d++) {
      const l = data(r.year).days[d];
      const pl = plan(r.year, d);
      const score = l ? (l.fast ? 1 : 0) + (l.taraweeh || l.tahajjud ? 1 : 0) + (pl.target > 0 && pagesOf(l) >= pl.target ? 1 : 0) : 0;
      const odd = d >= 21 && d % 2 === 1;
      html += `<div class="r-cell s${score} ${d === r.day ? "today" : ""} ${d > r.day ? "future" : ""}">${n(d)}${odd ? "<em>✦</em>" : ""}</div>`;
    }
    return html;
  }

  function changed() {
    applyWirds();
    save();
    if (NATIVE && NATIVE.scheduleAlarms) try { NATIVE.scheduleAlarms(); } catch (e) {}
    render();
  }

  function bind() {
    $("#r-body").addEventListener("click", (e) => {
      const r = info();
      const b = e.target.closest("button");
      if (!b) return;
      const c = cfg();
      if (b.dataset.k) { c.khatmas = Number(b.dataset.k); return changed(); }
      if (b.dataset.tm) { c.tahajjudMode = b.dataset.tm; return changed(); }
      if (b.id === "r-qadr") { applyWirds(); return openWird("qadr"); }
      if (b.id === "r-read") return Reader.open();
      if (!r.active) return;
      const l = log(r.year, r.day), p = plan(r.year, r.day);
      if (b.dataset.pr != null) {
        const i = Number(b.dataset.pr);
        l.prayers[i] = l.prayers[i] ? 0 : p.perPrayer;
        if (l.prayers[i]) vibrate(15);
      } else if (b.dataset.x) l.extra = Math.max(0, (l.extra || 0) + Number(b.dataset.x));
      else if (b.dataset.t) l.taraweeh = Math.max(0, Math.min(40, (l.taraweeh || 0) + Number(b.dataset.t)));
      else if (b.dataset.s) c.suhoorMin = Math.max(0, Math.min(120, (c.suhoorMin || 0) + Number(b.dataset.s)));
      else return;
      changed();
    });
    $("#r-body").addEventListener("change", (e) => {
      const inp = e.target;
      const r = info();
      if (inp.dataset.cfg) { cfg()[inp.dataset.cfg] = inp.checked; return changed(); }
      if (inp.dataset.log && r.active) { log(r.year, r.day)[inp.dataset.log] = inp.checked; changed(); }
    });
  }

  return { info, plan, log, applyWirds, renderCard, open, render, bind, cfg, hijri };
})();
