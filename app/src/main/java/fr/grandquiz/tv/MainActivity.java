package fr.grandquiz.tv;

import android.app.Activity;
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

    static String localIP() {
        try {
            String fallback = null;
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback()) continue;
                for (InetAddress a : Collections.list(ni.getInetAddresses())) {
                    if (!(a instanceof Inet4Address) || a.isLoopbackAddress()) continue;
                    String n = ni.getName().toLowerCase(Locale.ROOT);
                    if (n.startsWith("wlan") || n.startsWith("eth")) return a.getHostAddress();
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
        new Thread(() -> { if (store.syncShared() && server != null) server.game.run(server.game::sync); }).start();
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
