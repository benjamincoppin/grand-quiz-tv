package fr.grandquiz.tv;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.graphics.Color;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.Collections;
import java.util.Locale;

public class MainActivity extends Activity {
    static final int PORT = 8080;
    static WebServer server; static Store store;
    WebView web; TextToSpeech voice; long lastBack = 0;
    static volatile boolean apMode = false; static Object hsReservation;

    static String localIP() {
        try {
            String fallback = null;
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback()) continue;
                for (InetAddress a : Collections.list(ni.getInetAddresses())) {
                    if (!(a instanceof Inet4Address) || a.isLoopbackAddress()) continue;
                    String n = ni.getName().toLowerCase(Locale.ROOT);
                    boolean ap = n.startsWith("ap") || n.startsWith("swlan") || n.startsWith("softap") || n.startsWith("wlan1") || n.startsWith("wifi-ap");
                    if (apMode && (ap || a.getHostAddress().endsWith(".1"))) return a.getHostAddress();
                    if (!apMode && (n.startsWith("wlan") || n.startsWith("eth"))) return a.getHostAddress();
                    if (fallback == null) fallback = a.getHostAddress();
                }
            }
            if (fallback != null) return fallback;
        } catch (Exception ignored) { }
        return "127.0.0.1";
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON | WindowManager.LayoutParams.FLAG_FULLSCREEN);
        if (store == null) store = new Store(getApplicationContext());
        if (server == null) {
            try {
                server = new WebServer(PORT, getAssets(), store, "http://" + localIP() + ":" + PORT + "/");
                server.start(0, false); // pas de délai d'expiration : les WebSocket restent ouvertes
            } catch (Exception e) {
                Toast.makeText(this, "Impossible de démarrer le serveur : " + e.getMessage(), Toast.LENGTH_LONG).show();
            }
        }
        voice = new TextToSpeech(this, st -> { if (st == TextToSpeech.SUCCESS) { voice.setLanguage(Locale.FRANCE); store.applyVoiceTo(voice); } });
        voice.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            @Override public void onStart(String id) { }
            @Override public void onDone(String id) { js("window.__ttsDone && window.__ttsDone()"); }
            @Override public void onError(String id) { js("window.__ttsDone && window.__ttsDone()"); }
        });

        web = new WebView(this);
        web.setBackgroundColor(Color.parseColor("#05031a"));
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true); s.setDomStorageEnabled(true); s.setMediaPlaybackRequiresUserGesture(false);
        s.setUserAgentString(s.getUserAgentString() + " GrandQuizTV");
        if (android.os.Build.VERSION.SDK_INT >= 23) s.setOffscreenPreRaster(true);
        if (android.os.Build.VERSION.SDK_INT >= 26) web.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false);
        s.setCacheMode(WebSettings.LOAD_DEFAULT);
        web.setWebViewClient(new WebViewClient());
        web.setWebChromeClient(new WebChromeClient());
        web.addJavascriptInterface(new Bridge(), "AndroidTV");
        web.setFocusable(true); web.setFocusableInTouchMode(true);
        setContentView(web);
        hideBars();
        web.postDelayed(() -> web.loadUrl("http://127.0.0.1:" + PORT + "/tv"), 300);
        web.requestFocus();
        web.postDelayed(() -> Updater.check(this, true), 6000);
        web.postDelayed(() -> { if (!hasNetwork() && hsReservation == null) startHotspot(); }, 3500);
        new Thread(() -> { if (store.syncShared() && server != null) server.game.run(server.game::sync); }).start();
    }

    // ---------- Wi-Fi créé par la TV (point d'accès local, sans internet) ----------
    boolean hasNetwork() {
        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
            for (Network n : cm.getAllNetworks()) { NetworkCapabilities c = cm.getNetworkCapabilities(n);
                if (c != null && (c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || c.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))) return true; }
        } catch (Exception ignored) { }
        return false;
    }
    void hsStatus(String st, String ssid, String pass) {
        if (server == null) return;
        server.game.hsStatus = st; if (ssid != null) server.game.hsSsid = ssid; if (pass != null) server.game.hsPass = pass;
        server.setUrl("http://" + localIP() + ":" + PORT + "/");
        server.game.run(server.game::sync);
    }
    String hsPermission() { return Build.VERSION.SDK_INT >= 33 ? "android.permission.NEARBY_WIFI_DEVICES" : Manifest.permission.ACCESS_FINE_LOCATION; }
    void startHotspot() {
        if (Build.VERSION.SDK_INT < 26) { hsStatus("unsupported", null, null); return; }
        if (checkSelfPermission(hsPermission()) != PackageManager.PERMISSION_GRANTED) { hsStatus("asking", null, null); requestPermissions(new String[]{hsPermission()}, 77); return; }
        try {
            WifiManager wm = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            hsStatus("starting", null, null);
            wm.startLocalOnlyHotspot(new WifiManager.LocalOnlyHotspotCallback() {
                @Override public void onStarted(WifiManager.LocalOnlyHotspotReservation r) {
                    hsReservation = r; apMode = true; String ssid = "", pass = "";
                    try {
                        if (Build.VERSION.SDK_INT >= 30) { android.net.wifi.SoftApConfiguration c = r.getSoftApConfiguration(); ssid = c.getSsid(); pass = c.getPassphrase(); }
                        else { android.net.wifi.WifiConfiguration c = r.getWifiConfiguration(); ssid = c.SSID; pass = c.preSharedKey; }
                    } catch (Exception ignored) { }
                    if (ssid != null && ssid.startsWith("\"") && ssid.endsWith("\"")) ssid = ssid.substring(1, ssid.length() - 1);
                    final String fs = ssid == null ? "" : ssid, fp = pass == null ? "" : pass;
                    new Handler(Looper.getMainLooper()).postDelayed(() -> hsStatus("on", fs, fp), 1500);
                }
                @Override public void onStopped() { hsReservation = null; apMode = false; hsStatus("off", "", ""); }
                @Override public void onFailed(int reason) { hsReservation = null; apMode = false; hsStatus("failed", "", ""); }
            }, new Handler(Looper.getMainLooper()));
        } catch (SecurityException e) { hsStatus("location", null, null); }
        catch (Exception e) { hsStatus("failed", null, null); }
    }
    @Override public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        if (code == 77) { if (res.length > 0 && res[0] == PackageManager.PERMISSION_GRANTED) startHotspot(); else hsStatus("permission", null, null); }
    }

    void js(String code) { runOnUiThread(() -> { if (web != null) web.evaluateJavascript(code, null); }); }
    void hideBars() {
        web.setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
    }
    @Override public void onWindowFocusChanged(boolean f) { super.onWindowFocusChanged(f); if (f && web != null) hideBars(); }

    /** Fonctions appelées depuis la page TV. */
    class Bridge {
        @JavascriptInterface public void speak(String text) {
            if (voice == null) { js("window.__ttsDone && window.__ttsDone()"); return; }
            store.applyVoiceTo(voice); voice.speak(text, TextToSpeech.QUEUE_FLUSH, null, "tv");
        }
        @JavascriptInterface public void stopSpeak() { if (voice != null) voice.stop(); }
        @JavascriptInterface public void startHotspot() { runOnUiThread(MainActivity.this::startHotspot); }
        @JavascriptInterface public String url() { return "http://" + localIP() + ":" + PORT + "/"; }
    }

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        int code = e.getKeyCode();
        boolean ok = code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER || code == KeyEvent.KEYCODE_NUMPAD_ENTER || code == KeyEvent.KEYCODE_BUTTON_A;
        if (ok || code == KeyEvent.KEYCODE_BACK) {
            if (e.getAction() != KeyEvent.ACTION_DOWN || e.getRepeatCount() > 0) return true;
            if (ok) { js("window.dispatchEvent(new KeyboardEvent('keydown',{key:'Enter'}))"); return true; }
            long now = System.currentTimeMillis();
            if (now - lastBack < 2500) { finish(); return true; }
            lastBack = now; Toast.makeText(this, "Appuie encore sur Retour pour quitter le jeu", Toast.LENGTH_SHORT).show(); return true;
        }
        return super.dispatchKeyEvent(e);
    }
    @Override protected void onPause() { super.onPause(); if (web != null) { web.evaluateJavascript("window.__pauseAll && window.__pauseAll()", null); } }
    @Override protected void onResume() { super.onResume(); if (web != null) web.evaluateJavascript("window.__resumeAll && window.__resumeAll()", null); }
    @Override protected void onDestroy() {
        if (voice != null) voice.shutdown();
        if (web != null) web.destroy();
        if (isFinishing() && server != null) { server.stop(); server = null; }
        super.onDestroy();
    }
}
