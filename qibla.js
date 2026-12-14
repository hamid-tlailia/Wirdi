// اتجاه القبلة — كله محسوب على الجهاز دون إنترنت:
// 1) الاتجاه من الموقع إلى الكعبة بالدائرة العظمى (دقيق رياضيًا).
// 2) البوصلة: من مستشعر الدوران في أندرويد، مصحّحة بالانحراف المغناطيسي (نموذج أرضي داخل الهاتف).
// 3) بديل لا يعتمد على البوصلة: موقع الشمس الآن، وكم درجة تستدير منها إلى القبلة.

const KAABA = { lat: 21.422487, lng: 39.826206 };

const QiblaMath = (() => {
  const rad = (d) => (d * Math.PI) / 180;
  const deg = (r) => (r * 180) / Math.PI;
  const norm = (a) => ((a % 360) + 360) % 360;

  /** اتجاه القبلة بالدرجات من الشمال الجغرافي باتجاه عقارب الساعة */
  function bearing(lat, lng) {
    const φ1 = rad(lat), φ2 = rad(KAABA.lat), Δλ = rad(KAABA.lng - lng);
    return norm(deg(Math.atan2(Math.sin(Δλ), Math.cos(φ1) * Math.tan(φ2) - Math.sin(φ1) * Math.cos(Δλ))));
  }

  /** المسافة إلى الكعبة بالكيلومتر */
  function distance(lat, lng) {
    const φ1 = rad(lat), φ2 = rad(KAABA.lat), dφ = φ2 - φ1, dλ = rad(KAABA.lng - lng);
    const a = Math.sin(dφ / 2) ** 2 + Math.cos(φ1) * Math.cos(φ2) * Math.sin(dλ / 2) ** 2;
    return 6371 * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
  }

  /** موقع الشمس الآن: { az: الاتجاه من الشمال, alt: الارتفاع فوق الأفق } */
  function sun(lat, lng, date = new Date()) {
    const n = date.getTime() / 86400000 + 2440587.5 - 2451545.0;
    const g = rad(norm(357.528 + 0.9856003 * n));
    const L = norm(280.46 + 0.9856474 * n);
    const λ = rad(L + 1.915 * Math.sin(g) + 0.02 * Math.sin(2 * g));
    const ε = rad(23.439 - 0.0000004 * n);
    const ra = Math.atan2(Math.cos(ε) * Math.sin(λ), Math.cos(λ));
    const δ = Math.asin(Math.sin(ε) * Math.sin(λ));
    const gmst = norm((18.697374558 + 24.06570982441908 * n) * 15);
    const H = rad(gmst + lng) - ra;
    const φ = rad(lat);
    const alt = Math.asin(Math.sin(φ) * Math.sin(δ) + Math.cos(φ) * Math.cos(δ) * Math.cos(H));
    const az = Math.atan2(Math.sin(H), Math.cos(H) * Math.sin(φ) - Math.tan(δ) * Math.cos(φ));
    return { az: norm(deg(az) + 180), alt: deg(alt) };
  }

  /** الفرق الأقصر بين زاويتين (-180..180)، موجب = باتجاه عقارب الساعة (يمين) */
  const diff = (from, to) => ((to - from + 540) % 360) - 180;

  return { bearing, distance, sun, diff, norm };
})();

/* ———— شاشة القبلة ———— */
const Qibla = (() => {
  let heading = null;          // اتجاه الهاتف من الشمال الجغرافي (منعَّم)
  let accuracy = null;         // دقة البوصلة بالدرجات (إن توفّرت)
  let level = null;            // مستوى المعايرة 0..3
  let target = 0, aligned = false, running = false, webHandler = null;

  function loc() {
    const p = S.settings.prayer;
    return p && p.lat != null ? p : null;
  }

  // تنعيم دائري: يمنع القفز بين 359° و0°
  function smooth(prev, next, k = 0.25) {
    if (prev == null) return next;
    return QiblaMath.norm(prev + QiblaMath.diff(prev, next) * k);
  }

  // يُستدعى من أندرويد ~15 مرة في الثانية: الاتجاه الحقيقي، وتقدير الدقة بالدرجات (-1 إن لم يتوفّر)، ومستوى المعايرة
  window.onCompass = (h, accDeg, lvl) => {
    heading = smooth(heading, h);
    accuracy = accDeg >= 0 ? accDeg : null;
    level = lvl;
    draw();
  };

  function startWebCompass() {
    const handler = (e) => {
      let h = null;
      if (typeof e.webkitCompassHeading === "number") h = e.webkitCompassHeading; // iPhone
      else if (e.absolute && e.alpha != null) h = 360 - e.alpha;
      if (h == null) return;
      heading = smooth(heading, QiblaMath.norm(h));
      draw();
    };
    const evt = "ondeviceorientationabsolute" in window ? "deviceorientationabsolute" : "deviceorientation";
    const go = () => { window.addEventListener(evt, handler); webHandler = [evt, handler]; };
    if (typeof DeviceOrientationEvent !== "undefined" && DeviceOrientationEvent.requestPermission) {
      DeviceOrientationEvent.requestPermission().then((r) => r === "granted" && go()).catch(() => {});
    } else go();
  }

  function start() {
    const p = loc();
    heading = null; accuracy = null; level = null; aligned = false; running = true;
    if (p) target = QiblaMath.bearing(p.lat, p.lng);
    if (NATIVE && NATIVE.startCompass) {
      try { NATIVE.startCompass(p ? p.lat : 0, p ? p.lng : 0); } catch (e) {}
    } else startWebCompass();
    draw();
  }

  function stop() {
    running = false;
    if (NATIVE && NATIVE.stopCompass) try { NATIVE.stopCompass(); } catch (e) {}
    if (webHandler) { window.removeEventListener(...webHandler); webHandler = null; }
  }

  function draw() {
    if (!running) return;
    const p = loc();
    $("#q-noloc").hidden = !!p;
    $("#q-main").hidden = !p;
    if (!p) return;

    const has = heading != null;
    // نُدير القرص بعكس اتجاه الهاتف، فيبقى «الشمال» على القرص مشيرًا للشمال الحقيقي
    $("#q-dial").style.transform = `rotate(${has ? -heading : 0}deg)`;
    $("#q-kaaba-arm").setAttribute("transform", `rotate(${target} 150 150)`);

    const s = QiblaMath.sun(p.lat, p.lng);
    const sunUp = s.alt > 2;
    $("#q-sun").style.display = sunUp ? "" : "none";
    if (sunUp) $("#q-sun").setAttribute("transform", `rotate(${s.az} 150 150)`);

    const off = has ? QiblaMath.diff(heading, target) : null;
    const nowAligned = has && Math.abs(off) <= 3;
    if (nowAligned && !aligned) vibrate([40, 60, 40]);
    aligned = nowAligned;
    $("#qibla").classList.toggle("aligned", nowAligned);

    $("#q-deg").textContent = `${Math.round(target)}°`;
    $("#q-dist").textContent = `${Math.round(QiblaMath.distance(p.lat, p.lng)).toLocaleString("en-US")} كم إلى مكة`;
    $("#q-hint").textContent = !has
      ? "لا تتوفّر بوصلة الآن — استعمل طريقة الشمس بالأسفل"
      : nowAligned
        ? "أنت مستقبل القبلة ✓"
        : `استدر ${Math.abs(Math.round(off))}° إلى ${off > 0 ? "اليمين" : "اليسار"}`;

    // الدقة والمعايرة
    let acc = "";
    if (has) {
      const low = level != null && level < 2;
      if (accuracy != null) acc = `دقة البوصلة ±${Math.round(accuracy)}°`;
      else if (level != null) acc = ["دقة البوصلة: غير موثوقة", "دقة البوصلة: منخفضة", "دقة البوصلة: متوسطة", "دقة البوصلة: عالية"][level];
      $("#q-calib").hidden = !(low || (accuracy != null && accuracy > 15));
    } else $("#q-calib").hidden = true;
    $("#q-acc").textContent = acc;

    // طريقة الشمس (لا تتأثر بالمعادن ولا بالمغناطيس)
    if (sunUp) {
      const d = QiblaMath.diff(s.az, target);
      $("#q-sun-text").textContent = Math.abs(d) <= 2
        ? "القبلة في اتجاه الشمس الآن تمامًا."
        : `قف ووجهك إلى الشمس، ثم استدر ${Math.abs(Math.round(d))}° إلى ${d > 0 ? "اليمين" : "اليسار"} — تكون مستقبل القبلة.`;
    } else {
      $("#q-sun-text").textContent = "الشمس تحت الأفق الآن؛ تعمل هذه الطريقة نهارًا فقط.";
    }
  }

  return { start, stop, draw };
})();
