package com.wirdi.app;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.hardware.GeomagneticField;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.List;
import java.util.Locale;

/** يعرض تطبيق الويب المضمّن ويشارك حالته مع الويدجت. */
public class MainActivity extends Activity {
    private WebView web;
    private String pendingWird;
    private boolean loaded;

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        web = new WebView(this);
        web.setBackgroundColor(0xFF06140F);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(true);
        s.setTextZoom(100);
        web.setOverScrollMode(WebView.OVER_SCROLL_NEVER);
        web.addJavascriptInterface(new Bridge(), "WirdiNative");
        web.setWebChromeClient(new WebChromeClient());
        web.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                loaded = true;
                openPending();
            }
        });
        setContentView(web);
        pendingWird = getIntent().getStringExtra(WirdiWidget.EXTRA_WIRD);
        web.loadUrl("file:///android_asset/www/index.html");
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        String w = intent.getStringExtra(WirdiWidget.EXTRA_WIRD);
        if (w != null) {
            pendingWird = w;
            if (loaded) openPending();
        }
    }

    private void openPending() {
        if (pendingWird == null || !pendingWird.matches("[a-z_]+")) return;
        // ننتظر قليلًا حتى يعيد التطبيق قراءة الحالة عند العودة للواجهة
        final String id = pendingWird;
        pendingWird = null;
        web.postDelayed(() -> web.evaluateJavascript("openWird('" + id + "')", null), 150);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (compassOn) registerCompass();
    }

    @Override
    protected void onPause() {
        super.onPause();
        unregisterCompass();
        WirdiWidget.updateAll(this);
        PrayerAlarms.schedule(this);
    }

    // ———— بوصلة القبلة ————
    // مستشعر الدوران (يدمج المغناطيس والتسارع والجيروسكوب) أدق وأثبت من المغناطيس وحده،
    // ثم نصحّح بالانحراف المغناطيسي من نموذج الأرض داخل أندرويد (لا يحتاج إنترنت) لنحصل على الشمال الجغرافي.
    private boolean compassOn;
    private float declination;
    private long lastCompassSent;
    private int magAccuracy = -1;
    private final float[] rot = new float[9], rot2 = new float[9], orient = new float[3];

    private final SensorEventListener compass = new SensorEventListener() {
        @Override
        public void onSensorChanged(SensorEvent e) {
            if (e.sensor.getType() == Sensor.TYPE_MAGNETIC_FIELD) { magAccuracy = e.accuracy; return; }
            SensorManager.getRotationMatrixFromVector(rot, e.values);
            SensorManager.getOrientation(rot, orient);
            // الهاتف قائم: نأخذ الاتجاه الذي تنظر إليه الكاميرا الخلفية
            if (Math.abs(Math.toDegrees(orient[1])) > 60) {
                SensorManager.remapCoordinateSystem(rot, SensorManager.AXIS_X, SensorManager.AXIS_Z, rot2);
                SensorManager.getOrientation(rot2, orient);
            }
            double heading = (Math.toDegrees(orient[0]) + declination + 720) % 360;
            // values[4]: تقدير دقة الاتجاه بالراديان (إن وفّره الهاتف)
            double accDeg = e.sensor.getType() == Sensor.TYPE_ROTATION_VECTOR && e.values.length > 4 && e.values[4] > 0
                    ? Math.toDegrees(e.values[4]) : -1;
            long now = SystemClock.uptimeMillis();
            if (now - lastCompassSent < 60) return;
            lastCompassSent = now;
            int lvl = magAccuracy >= 0 ? magAccuracy : e.accuracy;
            web.evaluateJavascript("onCompass(" + heading + "," + accDeg + "," + lvl + ")", null);
        }

        @Override
        public void onAccuracyChanged(Sensor s, int accuracy) {
            if (s.getType() == Sensor.TYPE_MAGNETIC_FIELD) magAccuracy = accuracy;
        }
    };

    private void registerCompass() {
        SensorManager sm = (SensorManager) getSystemService(SENSOR_SERVICE);
        if (sm == null) return;
        Sensor rv = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
        if (rv == null) rv = sm.getDefaultSensor(Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR);
        if (rv != null) sm.registerListener(compass, rv, SensorManager.SENSOR_DELAY_GAME);
        Sensor mag = sm.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD);
        if (mag != null) sm.registerListener(compass, mag, SensorManager.SENSOR_DELAY_NORMAL);
    }

    private void unregisterCompass() {
        SensorManager sm = (SensorManager) getSystemService(SENSOR_SERVICE);
        if (sm != null) sm.unregisterListener(compass);
    }

    // ———— تحديد الموقع لأوقات الصلاة ————
    private static final int REQ_LOCATION = 7;
    private LocationListener listener;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private void startLocate() {
        if (Build.VERSION.SDK_INT >= 23
                && checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.ACCESS_COARSE_LOCATION}, REQ_LOCATION);
            return;
        }
        fetchLocation();
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        super.onRequestPermissionsResult(code, perms, results);
        if (code != REQ_LOCATION) return;
        if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) fetchLocation();
        else locationError("لم يُسمح بالوصول إلى الموقع");
    }

    @SuppressLint("MissingPermission")
    private void fetchLocation() {
        LocationManager lm = (LocationManager) getSystemService(LOCATION_SERVICE);
        if (lm == null) { locationError("خدمة الموقع غير متاحة"); return; }
        Location best = null;
        for (String p : lm.getProviders(true)) {
            try {
                Location l = lm.getLastKnownLocation(p);
                if (l != null && (best == null || l.getTime() > best.getTime())) best = l;
            } catch (Exception ignored) {
            }
        }
        if (best != null && System.currentTimeMillis() - best.getTime() < 6 * 3600 * 1000L) {
            deliver(best);
            return;
        }
        String provider = lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) ? LocationManager.NETWORK_PROVIDER
                : lm.isProviderEnabled(LocationManager.GPS_PROVIDER) ? LocationManager.GPS_PROVIDER : null;
        if (provider == null) {
            if (best != null) deliver(best);
            else locationError("فعّل خدمة الموقع (GPS) ثم أعد المحاولة");
            return;
        }
        final Location fallback = best;
        listener = new LocationListener() {
            @Override public void onLocationChanged(Location l) { stopLocate(lm); deliver(l); }
            @Override public void onStatusChanged(String p, int s, Bundle b) {}
            @Override public void onProviderEnabled(String p) {}
            @Override public void onProviderDisabled(String p) {}
        };
        lm.requestLocationUpdates(provider, 0, 0, listener, Looper.getMainLooper());
        handler.postDelayed(() -> {
            if (listener == null) return;
            stopLocate(lm);
            if (fallback != null) deliver(fallback);
            else locationError("تعذّر تحديد الموقع، جرّب الإدخال اليدوي");
        }, 25000);
    }

    private void stopLocate(LocationManager lm) {
        if (listener != null) lm.removeUpdates(listener);
        listener = null;
    }

    private void deliver(Location l) {
        final double lat = l.getLatitude(), lng = l.getLongitude();
        new Thread(() -> {
            String city = "";
            try {
                List<Address> a = new Geocoder(this, new Locale("ar")).getFromLocation(lat, lng, 1);
                if (a != null && !a.isEmpty()) {
                    Address ad = a.get(0);
                    city = ad.getLocality() != null ? ad.getLocality()
                            : ad.getSubAdminArea() != null ? ad.getSubAdminArea()
                            : ad.getAdminArea() != null ? ad.getAdminArea() : "";
                }
            } catch (Exception ignored) {
            }
            final String js = "onNativeLocation(" + lat + "," + lng + "," + JSONObject.quote(city) + ")";
            runOnUiThread(() -> web.evaluateJavascript(js, null));
        }).start();
    }

    private void locationError(String msg) {
        web.evaluateJavascript("onNativeLocationError(" + JSONObject.quote(msg) + ")", null);
    }

    @Override
    public void onBackPressed() {
        if (web.canGoBack()) web.goBack();
        else super.onBackPressed();
    }

    private class Bridge {
        @JavascriptInterface
        public String getState() {
            return WirdiStore.rawState(MainActivity.this);
        }

        @JavascriptInterface
        public void saveState(String json) {
            WirdiStore.saveRawState(MainActivity.this, json);
        }

        @JavascriptInterface
        public void setMeta(String json) {
            WirdiStore.saveMeta(MainActivity.this, json);
            runOnUiThread(() -> WirdiWidget.updateAll(MainActivity.this));
        }

        @JavascriptInterface
        public void vibrate(String patternJson) {
            try {
                JSONArray a = new JSONArray(patternJson);
                Vibrator vib = (Vibrator) getSystemService(VIBRATOR_SERVICE);
                if (vib == null || !vib.hasVibrator()) return;
                if (a.length() == 1) {
                    long ms = a.getLong(0);
                    if (Build.VERSION.SDK_INT >= 26) vib.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE));
                    else vib.vibrate(ms);
                } else {
                    long[] p = new long[a.length() + 1];
                    for (int i = 0; i < a.length(); i++) p[i + 1] = a.getLong(i);
                    if (Build.VERSION.SDK_INT >= 26) vib.vibrate(VibrationEffect.createWaveform(p, -1));
                    else vib.vibrate(p, -1);
                }
            } catch (Exception ignored) {
            }
        }

        /** صورة الويدجت بالشكل المطلوب (data URL) */
        @JavascriptInterface
        public String widgetPreview(String theme, String ornament, double scale) {
            java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
            WirdiWidget.preview(MainActivity.this, theme, ornament, (float) Math.max(.5, Math.min(3, scale)))
                    .compress(android.graphics.Bitmap.CompressFormat.PNG, 100, o);
            return "data:image/png;base64," + android.util.Base64.encodeToString(o.toByteArray(), android.util.Base64.NO_WRAP);
        }

        @JavascriptInterface
        public void scheduleAlarms() {
            PrayerAlarms.schedule(MainActivity.this);
            runOnUiThread(() -> WirdiWidget.updateAll(MainActivity.this));
        }

        @JavascriptInterface
        public void requestNotifications() {
            if (Build.VERSION.SDK_INT >= 33
                    && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED) {
                runOnUiThread(() -> requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 8));
            }
        }

        @JavascriptInterface
        public void requestLocation() {
            runOnUiThread(MainActivity.this::startLocate);
        }

        @JavascriptInterface
        public void startCompass(double lat, double lng) {
            declination = new GeomagneticField((float) lat, (float) lng, 0f, System.currentTimeMillis()).getDeclination();
            runOnUiThread(() -> {
                compassOn = true;
                magAccuracy = -1;
                registerCompass();
            });
        }

        @JavascriptInterface
        public void stopCompass() {
            runOnUiThread(() -> {
                compassOn = false;
                unregisterCompass();
            });
        }

        @JavascriptInterface
        public void keepScreenOn(boolean on) {
            runOnUiThread(() -> {
                if (on) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            });
        }
    }
}
