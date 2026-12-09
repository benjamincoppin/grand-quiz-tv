package fr.grandquiz.tv;

import android.content.res.AssetManager;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import fi.iki.elonen.NanoHTTPD;
import fi.iki.elonen.NanoWSD;

/** Serveur HTTP + WebSocket du jeu (port 8080). */
public class WebServer extends NanoWSD {
    final AssetManager assets; final Store store; final Game game; volatile String url;

    WebServer(int port, AssetManager am, Store s, String phoneUrl) {
        super(port);
        assets = am; store = s; url = phoneUrl;
        game = new Game(s, (client, msg) -> { try { ((Socket) client).send(msg); } catch (Exception ignored) { } }, phoneUrl);
        s.onChange = () -> game.run(game::sync);
    }

    // ---------- WebSocket ----------
    class Socket extends WebSocket {
        Socket(IHTTPSession h) { super(h); }
        @Override protected void onOpen() { }
        @Override protected void onClose(WebSocketFrame.CloseCode code, String reason, boolean remote) { game.onClose(this); }
        @Override protected void onMessage(WebSocketFrame f) { game.onMessage(this, f.getTextPayload()); }
        @Override protected void onPong(WebSocketFrame f) { }
        @Override protected void onException(IOException e) { game.onClose(this); }
        @Override public synchronized void send(String payload) throws IOException { super.send(payload); }
    }
    @Override protected WebSocket openWebSocket(IHTTPSession h) { return new Socket(h); }

    // ---------- HTTP ----------
    static final Map<String, String> MIME = new HashMap<>();
    static {
        String[][] m = {{"html", "text/html; charset=utf-8"}, {"js", "text/javascript; charset=utf-8"}, {"css", "text/css; charset=utf-8"}, {"png", "image/png"}, {"jpg", "image/jpeg"}, {"jpeg", "image/jpeg"},
                {"webp", "image/webp"}, {"gif", "image/gif"}, {"svg", "image/svg+xml"}, {"mp3", "audio/mpeg"}, {"wav", "audio/wav"}, {"ogg", "audio/ogg"}, {"m4a", "audio/mp4"}, {"json", "application/json"}, {"csv", "text/csv; charset=utf-8"}};
        for (String[] x : m) MIME.put(x[0], x[1]);
    }
    static String mime(String name) { int i = name.lastIndexOf('.'); String e = i < 0 ? "" : name.substring(i + 1).toLowerCase(Locale.ROOT); String t = MIME.get(e); return t == null ? "application/octet-stream" : t; }

    Response bytes(IHTTPSession s, byte[] data, String type) {
        String range = s.getHeaders().get("range");
        if (range != null && range.startsWith("bytes=")) {
            try {
                String[] p = range.substring(6).split("-", 2);
                long start = p[0].isEmpty() ? 0 : Long.parseLong(p[0]);
                long end = p.length > 1 && !p[1].isEmpty() ? Long.parseLong(p[1]) : data.length - 1;
                end = Math.min(end, data.length - 1);
                if (start <= end) {
                    Response r = newFixedLengthResponse(Response.Status.PARTIAL_CONTENT, type, new ByteArrayInputStream(data, (int) start, (int) (end - start + 1)), end - start + 1);
                    r.addHeader("Content-Range", "bytes " + start + "-" + end + "/" + data.length); r.addHeader("Accept-Ranges", "bytes"); return r;
                }
            } catch (Exception ignored) { }
        }
        Response r = newFixedLengthResponse(Response.Status.OK, type, new ByteArrayInputStream(data), data.length);
        r.addHeader("Accept-Ranges", "bytes"); r.addHeader("Cache-Control", "no-cache"); return r;
    }
    Response asset(IHTTPSession s, String path) {
        try { return bytes(s, Store.readAll(assets.open("www/" + path)), mime(path)); } catch (Exception e) { return notFound(); }
    }
    Response file(IHTTPSession s, File f) {
        try { return bytes(s, Store.readAll(new FileInputStream(f)), mime(f.getName())); } catch (Exception e) { return notFound(); }
    }
    static Response notFound() { return newFixedLengthResponse(Response.Status.NOT_FOUND, "text/plain", "Introuvable"); }
    static Response json(Object o, Response.Status st) { return newFixedLengthResponse(st, "application/json", o.toString()); }
    static Response json(Object o) { return json(o, Response.Status.OK); }
    static byte[] body(IHTTPSession s) throws Exception {
        String cl = s.getHeaders().get("content-length"); int len = cl == null ? 0 : Integer.parseInt(cl.trim());
        if (len > 60_000_000) throw new Exception("trop gros");
        byte[] b = new byte[len]; InputStream in = s.getInputStream(); int off = 0;
        while (off < len) { int n = in.read(b, off, len - off); if (n < 0) break; off += n; }
        return b;
    }
    static String param(IHTTPSession s, String k) { List<String> v = s.getParameters().get(k); return v == null || v.isEmpty() ? "" : v.get(0); }

    void setUrl(String u) { url = u; game.phoneUrl = u; }
    static String wifiEsc(String v) { return v == null ? "" : v.replaceAll("([\\\\;,:\"])", "\\\\$1"); }
    String qrSvg() throws Exception { return qrSvg(url); }
    String qrSvg(String text) throws Exception {
        Map<EncodeHintType, Object> h = new HashMap<>(); h.put(EncodeHintType.MARGIN, 1); h.put(EncodeHintType.CHARACTER_SET, "UTF-8");
        BitMatrix m = new QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, h);
        int w = m.getWidth(); StringBuilder sb = new StringBuilder();
        sb.append("<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 ").append(w).append(' ').append(w).append("\" shape-rendering=\"crispEdges\"><rect width=\"100%\" height=\"100%\" fill=\"#fff\"/><path fill=\"#16123a\" d=\"");
        for (int y = 0; y < w; y++) for (int x = 0; x < w; x++) if (m.get(x, y)) sb.append('M').append(x).append(' ').append(y).append("h1v1h-1z");
        return sb.append("\"/></svg>").toString();
    }

    @Override protected Response serveHttp(IHTTPSession s) {
        String p;
        try { p = URLDecoder.decode(s.getUri(), "UTF-8"); } catch (Exception e) { p = s.getUri(); }
        try {
            if (p.equals("/") || p.equals("/index.html")) return asset(s, "phone/index.html");
            if (p.equals("/tv") || p.equals("/tv/")) return asset(s, "tv/index.html");
            if (p.equals("/admin") || p.equals("/admin/")) return asset(s, "admin/index.html");
            if (p.equals("/api/qr.svg")) return newFixedLengthResponse(Response.Status.OK, "image/svg+xml", qrSvg());
            if (p.equals("/api/wifiqr.svg")) return newFixedLengthResponse(Response.Status.OK, "image/svg+xml", qrSvg("WIFI:T:WPA;S:" + wifiEsc(game.hsSsid) + ";P:" + wifiEsc(game.hsPass) + ";;"));
            if (p.equals("/api/info")) return json(new JSONObject().put("url", url).put("hotspot", game.hotspotJson()));
            if (p.contains("..")) return notFound();
            if (p.startsWith("/media/")) return file(s, new File(store.media, p.substring(7)));
            if (p.startsWith("/voix/")) {
                String name = p.substring(6).toLowerCase(Locale.ROOT).replaceAll("\\.(mp3|wav)$", "");
                for (String f : new String[]{"voix/perso/" + name + ".mp3", "voix/perso/" + name + ".wav", "voix/synthese/" + name + ".mp3"}) {
                    try { return bytes(s, Store.readAll(assets.open("www/" + f)), mime(f)); } catch (Exception ignored) { }
                }
                return notFound();
            }
            if (p.startsWith("/api/admin/")) return admin(s, p.substring(11));
            return asset(s, p.substring(1));
        } catch (Exception e) {
            return json("{\"error\":\"" + String.valueOf(e.getMessage()).replace("\"", "'") + "\"}", Response.Status.INTERNAL_ERROR);
        }
    }

    Response admin(IHTTPSession s, String a) throws Exception {
        if (!store.password().equals(s.getHeaders().get("x-pass"))) return json(new JSONObject().put("error", "Mot de passe incorrect"), Response.Status.UNAUTHORIZED);
        Method m = s.getMethod();
        switch (a) {
            case "login": {
                JSONArray voices = new JSONArray(store.frenchVoices());
                return json(new JSONObject().put("ok", true).put("tts", true).put("android", true).put("voice", store.config.optString("voice", "")).put("voices", voices));
            }
            case "packs":
                if (m == Method.GET) { synchronized (store) { return json(store.packs.toString()); } }
                if (m == Method.POST) {
                    JSONArray v = new JSONArray(new String(body(s), StandardCharsets.UTF_8)); JSONArray out = new JSONArray();
                    for (int i = 0; i < v.length(); i++) {
                        JSONObject pk = v.optJSONObject(i); JSONArray qs = pk.optJSONArray("questions"), nq = new JSONArray();
                        for (int k = 0; qs != null && k < qs.length(); k++) nq.put(Store.normQ(qs.optJSONObject(k)));
                        out.put(new JSONObject().put("id", pk.optString("id", "").isEmpty() ? Store.uid() : pk.optString("id")).put("name", pk.optString("name", "Sans nom")).put("shared", pk.optBoolean("shared")).put("special", pk.optBoolean("special")).put("questions", nq));
                    }
                    synchronized (store) { store.packs = out; }
                    store.savePacks(true); game.run(game::sync);
                    return json(new JSONObject().put("ok", true).put("packs", out));
                }
                break;
            case "upload": {
                String name = param(s, "name").toLowerCase(Locale.ROOT); String ext = ".bin";
                java.util.regex.Matcher mm = java.util.regex.Pattern.compile("\\.(png|jpe?g|webp|gif|mp3|wav|ogg|m4a)$").matcher(name);
                if (mm.find()) ext = mm.group();
                String f = Store.uid() + ext; Store.writeFile(new File(store.media, f), body(s));
                return json(new JSONObject().put("file", f));
            }
            case "export.csv": {
                String id = param(s, "pack");
                for (int i = 0; i < store.packs.length(); i++) {
                    JSONObject pk = store.packs.optJSONObject(i);
                    if (pk.optString("id").equals(id)) {
                        Response r = newFixedLengthResponse(Response.Status.OK, "text/csv; charset=utf-8", Store.toCSV(pk));
                        r.addHeader("Content-Disposition", "attachment; filename=\"" + pk.optString("name").replaceAll("[^\\w-]+", "_") + ".csv\""); return r;
                    }
                }
                return notFound();
            }
            case "import.csv": {
                List<JSONObject> qs = Store.parseCSV(new String(body(s), StandardCharsets.UTF_8));
                String id = param(s, "pack"); JSONObject pk = null;
                synchronized (store) {
                    for (int i = 0; i < store.packs.length(); i++) if (store.packs.optJSONObject(i).optString("id").equals(id)) pk = store.packs.optJSONObject(i);
                    if (pk == null) { pk = new JSONObject().put("id", Store.uid()).put("name", param(s, "name").isEmpty() ? "Import" : param(s, "name")).put("questions", new JSONArray()); store.packs.put(pk); }
                    for (JSONObject q : qs) pk.getJSONArray("questions").put(q);
                }
                store.savePacks(true); game.run(game::sync);
                return json(new JSONObject().put("ok", true).put("added", qs.size()).put("pack", pk.optString("id")));
            }
            case "config": {
                JSONObject v = new JSONObject(new String(body(s), StandardCharsets.UTF_8));
                if (v.has("password") && !v.optString("password").isEmpty()) store.config.put("password", v.optString("password"));
                if (v.has("voice")) { store.config.put("voice", v.optString("voice")); store.applyVoice(); }
                store.saveConfig(); if (v.has("voice")) store.queueAllTTS();
                return json(new JSONObject().put("ok", true));
            }
            case "ttsstatus": return json(new JSONObject().put("pending", store.ttsPending()));
            case "sync": { boolean ok = store.syncShared(); game.run(game::sync); return json(new JSONObject().put("ok", ok)); }
        }
        return json(new JSONObject().put("error", "inconnu"), Response.Status.NOT_FOUND);
    }
}
