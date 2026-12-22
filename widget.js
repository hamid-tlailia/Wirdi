// شكل الويدجت: ألوان وزخرفة يختارهما المستخدم. المعاينات يرسمها أندرويد نفسه (WidgetArt) بأوراده الحالية.
const WidgetLook = (() => {
  const THEMES = [
    ["cream", "ورق المصحف"], ["night", "ليلي"], ["auto", "نهاري ثم ليلي"], ["black", "أسود وذهبي"],
    ["emerald", "زمرّدي"], ["wine", "عنّابي"], ["iznik", "خزف أزرق"],
  ];
  const ORNAMENTS = [
    ["none", "بلا زخرفة"], ["girih", "نجوم ثمانية"], ["hex", "نجوم سداسية"], ["floral", "توريق"],
    ["mosque", "قباب ومآذن"], ["arches", "أقواس"], ["sky", "هلال ونجوم"],
  ];
  const available = () => !!(NATIVE && NATIVE.widgetPreview);
  const look = () => ({ theme: "cream", ornament: "none", ...(S.settings.widget || {}) });
  let job = 0;

  const grid = (list, key) => list.map(([id, name]) =>
    `<button class="wl-opt" data-key="${key}" data-id="${id}"><img alt="" width="370" height="200"><span>${name}</span></button>`).join("");

  function open() {
    showSheet("#widget-look");
    $("#wl-themes").innerHTML = grid(THEMES, "theme");
    $("#wl-ornaments").innerHTML = grid(ORNAMENTS, "ornament");
    render();
  }

  function render() {
    const l = look(), mine = ++job;
    $("#wl-preview").src = NATIVE.widgetPreview(l.theme, l.ornament, Math.min(3, devicePixelRatio));
    const opts = [...$$(".wl-opt")];
    opts.forEach((b) => b.setAttribute("aria-pressed", String(l[b.dataset.key] === b.dataset.id)));
    // المصغّرات واحدة بعد أخرى حتى لا تتوقف الشاشة؛ ويُلغى الباقي إن تغيّر الاختيار أو أُغلقت الشاشة
    (function next() {
      const b = opts.shift();
      if (!b || mine !== job || openSheet !== "#widget-look") return;
      const o = { ...l, [b.dataset.key]: b.dataset.id };
      b.querySelector("img").src = NATIVE.widgetPreview(o.theme, o.ornament, 1);
      setTimeout(next);
    })();
  }

  function bind() {
    $("#widget-group").hidden = !available();
    $("#open-widget-look").onclick = open;
    $("#widget-look").addEventListener("click", (e) => {
      const b = e.target.closest(".wl-opt");
      if (!b) return;
      S.settings.widget = { ...look(), [b.dataset.key]: b.dataset.id };
      save();
      try { NATIVE.scheduleAlarms(); } catch (err) {} // يحدّث الويدجت أيضًا
      vibrate(12);
      render();
    });
  }
  return { bind };
})();
