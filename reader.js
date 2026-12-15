// قارئ المصحف — نمط «المدني الكلاسيكي».
// يفتح وحده على الورد الحالي: في رمضان على نصيب آخر صلاة دخل وقتها (يتقدّم مع كل صلاة)،
// وخارج رمضان على صفحتَي اليوم. التقدّم يُسجَّل في الختمة/الورد ويظهر في الويدجت.

const Reader = (() => {
  const PRAYERS = ["الفجر", "الظهر", "العصر", "المغرب", "العشاء"];
  let page = 1;          // الصفحة المعروضة
  let portion = null;    // { from, to, label, kind, slot }
  let loading = null;

  // نص المصحف كبير (1.4 م.ب): لا يُحمَّل إلا عند فتح القارئ أول مرة
  function ensureData() {
    if (typeof QURAN_PAGES !== "undefined") return Promise.resolve();
    if (loading) return loading;
    loading = new Promise((ok, fail) => {
      const s = document.createElement("script");
      s.src = "quran-data.js";
      s.onload = ok;
      s.onerror = () => { loading = null; fail(); };
      document.head.appendChild(s);
    });
    return loading;
  }

  /** آخر صلاة دخل وقتها. يوم الأوراد يبدأ مع الفجر، فما قبل الفجر يتبع العشاء من اليوم السابق. */
  function currentSlot(now = new Date()) {
    const wd = timeInfo(now).wirdDay;
    const p = S.settings.prayer;
    const h = p && p.lat != null
      ? PrayerTimes.forDate(wd, p.lat, p.lng, p.method, p.adj)
      : { fajr: 4, dhuhr: 12, asr: 15, maghrib: 18.5, isha: 20 };
    let slot = 0;
    ["fajr", "dhuhr", "asr", "maghrib", "isha"].forEach((k, i) => { if (now >= PrayerTimes.toDate(wd, h[k])) slot = i; });
    return slot;
  }

  /** نصيب القراءة الآن */
  function currentPortion() {
    const r = Ramadan.info();
    if (r.active) {
      const pl = Ramadan.plan(r.year, r.day);
      const l = Ramadan.log(r.year, r.day);
      const slot = currentSlot();
      const size = Math.max(1, Math.min(pl.perPrayer, pl.total - pl.read || pl.perPrayer));
      const from = pl.nextPage;
      return {
        kind: "ramadan", slot, from, to: Math.min(TOTAL_PAGES, from + size - 1),
        label: pl.finished ? "ختمت القرآن — تقبّل الله"
          : !l.prayers[slot] ? `ورد صلاة ${PRAYERS[slot]}`
          // أتممت ورد هذه الصلاة: ما بعده قراءة مسبقة لورد الصلاة التالية، أو زيادة
          : (() => {
              const i = l.prayers.findIndex((x) => !x);
              if (i < 0) return "قراءة إضافية";
              return i < slot ? `تعويض ورد صلاة ${PRAYERS[i]}` : `ورد صلاة ${PRAYERS[i]} (مسبقًا)`;
            })(),
      };
    }
    const done = S.prog.quran?.done;
    const from = nextPage(1);
    return { kind: "daily", from, to: nextPage(2), label: done ? "أتممت ورد اليوم ✓" : "ورد اليوم" };
  }

  async function open(at) {
    showSheet("#reader");
    $("#rd-page").innerHTML = `<p class="rd-loading">جارٍ تحميل المصحف…</p>`;
    try { await ensureData(); } catch (e) { $("#rd-page").innerHTML = `<p class="rd-loading">تعذّر تحميل المصحف</p>`; return; }
    portion = currentPortion();
    // نستأنف من حيث توقفت داخل النصيب نفسه، وإلا نبدأ من أوله
    const pos = S.readerPos;
    page = at || (pos && pos.from === portion.from && pos.page >= portion.from && pos.page <= portion.to ? pos.page : portion.from);
    render();
  }

  const markSvg = '<svg viewBox="0 0 40 40" aria-hidden="true"><g fill="none" stroke="currentColor" stroke-width="2"><path d="M20 2l5 7 8-2-2 8 7 5-7 5 2 8-8-2-5 7-5-7-8 2 2-8-7-5 7-5-2-8 8 2z" fill="#f3e3b3"/><circle cx="20" cy="20" r="9.5"/></g></svg>';
  const corner = (pos) => `<svg class="rd-cr ${pos}" viewBox="0 0 34 34" aria-hidden="true"><path d="M2 2h14c0 8-6 14-14 14z" fill="#c9a24c"/><circle cx="8" cy="8" r="3" fill="#1b4d3a"/></svg>`;

  function pageHTML(p) {
    const verses = QURAN_PAGES[p - 1];
    let html = "", run = [];
    const flush = () => { if (run.length) { html += `<div class="rd-txt">${run.join(" ")}</div>`; run = []; } };
    for (const [s, v, t] of verses) {
      if (v === 1) {
        flush();
        html += `<div class="rd-hdr">سورة ${QURAN_SURAHS[s - 1]}</div>`;
        if (s !== 1 && s !== 9) html += `<div class="rd-bsm">بِسۡمِ ٱللَّهِ ٱلرَّحۡمَٰنِ ٱلرَّحِيمِ</div>`;
      }
      run.push(`${t}<span class="rd-am d${String(v).length}">${markSvg}<span>${v}</span></span>`);
    }
    flush();
    return html;
  }

  function render() {
    const verses = QURAN_PAGES[page - 1];
    const surahs = [...new Set(verses.map((x) => x[0]))].map((s) => QURAN_SURAHS[s - 1]).join(" · ");
    $("#rd-surah").textContent = surahs;
    $("#rd-juz").textContent = `الجزء ${QURAN_JUZ[page - 1]}`;
    $("#rd-portion").textContent = portion.label;
    $("#rd-page").innerHTML = corner("tr") + corner("tl") + corner("br") + corner("bl") + pageHTML(page) + `<div class="rd-num">${page}</div>`;
    $("#rd-scroll").scrollTop = 0;

    const inPortion = page >= portion.from && page <= portion.to;
    const total = portion.to - portion.from + 1;
    $("#rd-where").textContent = inPortion
      ? `الصفحة ${page - portion.from + 1} من ${total} · ص ${page}`
      : `ص ${page} · خارج ورد الآن`;
    const last = page === portion.to;
    $("#rd-next").textContent = last && inPortion && !portionDone() ? "أتممت الورد ✓" : "التالية ←";
    $("#rd-next").classList.toggle("finish", last && inPortion && !portionDone());
    $("#rd-prev").disabled = page <= 1;
    S.readerPos = { page, from: portion.from };
    save();
  }

  function portionDone() {
    if (portion.kind === "daily") return !!S.prog.quran?.done;
    const r = Ramadan.info();
    return Ramadan.plan(r.year, r.day).finished;
  }

  function finish() {
    if (portion.kind === "daily") {
      if (!S.prog.quran?.done) toggleQuranDone();
    } else {
      const r = Ramadan.info();
      const l = Ramadan.log(r.year, r.day);
      const pages = portion.to - portion.from + 1;
      // نعلّم الصلاة الحالية، وإن كانت معلّمة فأول صلاة لم تُعلَّم، وإلا نضيفها صفحات إضافية
      let i = l.prayers[portion.slot] ? l.prayers.findIndex((x) => !x) : portion.slot;
      if (i >= 0) l.prayers[i] = pages; else l.extra = (l.extra || 0) + pages;
      Ramadan.applyWirds();
      save();
      if (NATIVE && NATIVE.scheduleAlarms) try { NATIVE.scheduleAlarms(); } catch (e) {}
    }
    vibrate([30, 60, 30]);
    toast("تقبّل الله — سُجّل وردك");
    portion = currentPortion();
    // الورد اليومي: نبقى في الصفحة نفسها. رمضان: ننتقل إلى أول النصيب التالي
    if (page < portion.from || page > portion.to) page = portion.from;
    render();
  }

  function go(d) {
    const np = page + d;
    if (np < 1 || np > TOTAL_PAGES) return;
    page = np;
    render();
  }

  function next() {
    const inPortion = page >= portion.from && page <= portion.to;
    if (inPortion && page === portion.to && !portionDone()) return finish();
    go(1);
  }

  // ———— الانتقال إلى صفحة أو سورة ————
  function openJump() {
    const m = $("#rd-jump");
    $("#rd-jump-surah").innerHTML = QURAN_SURAHS.map((nm, i) => `<option value="${i + 1}">${i + 1}. ${nm}</option>`).join("");
    $("#rd-jump-page").value = page;
    m.hidden = false;
  }
  function surahStart(s) {
    for (let p = 0; p < QURAN_PAGES.length; p++) if (QURAN_PAGES[p].some(([ss, v]) => ss === s && v === 1)) return p + 1;
    return 1;
  }

  function bind() {
    $("#rd-next").onclick = next;
    $("#rd-prev").onclick = () => go(-1);
    $("#rd-goto").onclick = openJump;
    $("#rd-here").onclick = () => { portion = currentPortion(); page = portion.from; render(); };
    $("#rd-jump-cancel").onclick = () => ($("#rd-jump").hidden = true);
    $("#rd-jump-go").onclick = () => {
      const v = Math.round(Number($("#rd-jump-page").value));
      if (v >= 1 && v <= TOTAL_PAGES) { page = v; render(); }
      $("#rd-jump").hidden = true;
    };
    $("#rd-jump-surah").onchange = (e) => { page = surahStart(Number(e.target.value)); render(); $("#rd-jump").hidden = true; };
    // السحب: إلى اليمين = الصفحة التالية (كتقليب المصحف)، وإلى اليسار = السابقة
    let x0 = null, y0 = null;
    const sc = $("#rd-scroll");
    sc.addEventListener("touchstart", (e) => { x0 = e.touches[0].clientX; y0 = e.touches[0].clientY; }, { passive: true });
    sc.addEventListener("touchend", (e) => {
      if (x0 == null) return;
      const dx = e.changedTouches[0].clientX - x0, dy = e.changedTouches[0].clientY - y0;
      x0 = null;
      if (Math.abs(dx) > 70 && Math.abs(dx) > Math.abs(dy) * 1.5) dx > 0 ? next() : go(-1);
    }, { passive: true });
  }

  return { open, bind, currentPortion, currentSlot, ensureData };
})();
