package fr.grandquiz.tv;

import android.content.Context;
import android.content.res.AssetManager;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/** Questions, réglages, médias et lecture audio des questions (voix Android). */
public class Store {
    final Context ctx;
    final File dir, media, packsFile, cfgFile;
    JSONArray packs = new JSONArray();
    JSONObject config = new JSONObject();
    TextToSpeech tts; boolean ttsReady = false;
    final LinkedList<JSONObject> ttsQueue = new LinkedList<>();
    boolean ttsBusy = false;
    Runnable onChange;
    static final Random RND = new Random();

    Store(Context c) {
        ctx = c;
        dir = c.getFilesDir();
        media = new File(dir, "media");
        packsFile = new File(dir, "packs.json");
        cfgFile = new File(dir, "config.json");
        media.mkdirs();
        try {
            boolean first = !packsFile.exists();
            if (first) installDefaults();
            packs = new JSONArray(readFile(packsFile));
            boolean hasShared = false; for (int i = 0; i < packs.length(); i++) if (packs.optJSONObject(i).optBoolean("shared")) hasShared = true;
            boolean hasModes = false; for (int i = 0; i < packs.length(); i++) if (!packs.optJSONObject(i).optString("mode", "").isEmpty()) hasModes = true;
            if (!hasShared || !hasModes) loadBundledShared();
        } catch (Exception e) { packs = new JSONArray(); }
        try { config = cfgFile.exists() ? new JSONObject(readFile(cfgFile)) : new JSONObject(); } catch (Exception e) { config = new JSONObject(); }
        if (!config.has("password")) { try { config.put("password", "quiz"); } catch (Exception ignored) { } saveConfig(); }
        initTTS();
    }

    // ---------- fichiers ----------
    static byte[] readAll(InputStream in) throws Exception {
        ByteArrayOutputStream bo = new ByteArrayOutputStream(); byte[] b = new byte[65536]; int n;
        while ((n = in.read(b)) > 0) bo.write(b, 0, n); in.close(); return bo.toByteArray();
    }
    static String readFile(File f) throws Exception { return new String(readAll(new java.io.FileInputStream(f)), StandardCharsets.UTF_8); }
    static void writeFile(File f, byte[] data) throws Exception {
        File tmp = new File(f.getPath() + ".tmp");
        try (FileOutputStream o = new FileOutputStream(tmp)) { o.write(data); }
        if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f); }
    }
    static final String RAW = "https://raw.githubusercontent.com/" + BuildConfig.REPO + "/main/questions/";
    /** Packs partagés : fichiers CSV du dossier questions/ du dépôt GitHub (remplacés à chaque synchronisation). */
    JSONArray sharedFrom(String indexJson, java.util.function.Function<String, String> loader) throws Exception {
        JSONArray idx = new JSONArray(indexJson), out = new JSONArray();
        for (int i = 0; i < idx.length(); i++) {
            JSONObject e = idx.optJSONObject(i); String file = e.optString("file");
            String csv; try { csv = loader.apply(file); } catch (Exception ex) { continue; }
            if (csv == null) continue;
            JSONArray qs = new JSONArray();
            String mode = e.optString("mode", "");
            for (JSONObject q : parseCSV(csv, mode)) { q.put("id", "gh" + md5(q.optString("text"))); qs.put(q); }
            out.put(new JSONObject().put("id", "gh-" + file.replace(".csv", "")).put("name", e.optString("name", file)).put("shared", true).put("special", e.optBoolean("special")).put("mode", mode).put("questions", qs));
        }
        return out;
    }
    synchronized void mergeShared(JSONArray shared) throws Exception {
        JSONArray np = new JSONArray();
        for (int i = 0; i < packs.length(); i++) if (!packs.optJSONObject(i).optBoolean("shared")) np.put(packs.optJSONObject(i));
        for (int i = 0; i < shared.length(); i++) np.put(shared.optJSONObject(i));
        packs = np; savePacks(false);
    }
    void loadBundledShared() {
        try {
            AssetManager am = ctx.getAssets();
            mergeShared(sharedFrom(new String(readAll(am.open("questions/packs.json")), StandardCharsets.UTF_8), f -> {
                try { return new String(readAll(am.open("questions/" + f)), StandardCharsets.UTF_8); } catch (Exception e) { return null; }
            }));
        } catch (Exception ignored) { }
    }
    /** Télécharge les questions partagées depuis GitHub. Renvoie true si elles ont été mises à jour. */
    boolean syncShared() {
        try {
            JSONArray sh = sharedFrom(Updater.get(RAW + "packs.json"), f -> { try { return Updater.get(RAW + f); } catch (Exception e) { return null; } });
            if (sh.length() == 0) return false;
            mergeShared(sh); return true;
        } catch (Exception e) { return false; }
    }
    void installDefaults() throws Exception {
        AssetManager am = ctx.getAssets();
        writeFile(packsFile, readAll(am.open("data/packs.json")));
        String[] list = am.list("data/media");
        if (list != null) for (String n : list) writeFile(new File(media, n), readAll(am.open("data/media/" + n)));
    }
    synchronized void savePacks(boolean withTTS) {
        try { writeFile(packsFile, packs.toString(1).getBytes(StandardCharsets.UTF_8)); } catch (Exception ignored) { }
        if (withTTS) queueAllTTS();
    }
    void saveConfig() { try { writeFile(cfgFile, config.toString(1).getBytes(StandardCharsets.UTF_8)); } catch (Exception ignored) { } }
    String password() { return config.optString("password", "quiz"); }

    static String uid() { return Long.toHexString(Double.doubleToLongBits(RND.nextDouble())).substring(0, 10); }

    static JSONObject normQ(JSONObject q) {
        JSONObject o = new JSONObject();
        try {
            o.put("id", q.optString("id", "").isEmpty() ? uid() : q.optString("id"));
            o.put("text", q.optString("text", "").trim());
            JSONArray a = q.optJSONArray("answers"); JSONArray na = new JSONArray();
            for (int i = 0; i < 4; i++) na.put(a != null && i < a.length() ? a.optString(i, "").trim() : "");
            o.put("answers", na);
            o.put("correct", Math.min(3, Math.max(0, q.optInt("correct", 0))));
            o.put("difficulty", Math.min(3, Math.max(1, q.optInt("difficulty", 1))));
            o.put("time", Math.min(60, Math.max(5, q.optInt("time", 15))));
            o.put("theme", q.optString("theme", "").trim());
            for (String k : new String[]{"image", "audio", "tts", "ttsHash"}) o.put(k, q.optString(k, ""));
            if (q.optJSONArray("correctSet") != null) o.put("correctSet", q.optJSONArray("correctSet"));
        } catch (Exception ignored) { }
        return o;
    }

    // ---------- CSV ----------
    static String csvEsc(String v) { return v.matches("(?s).*[\";\n].*") ? "\"" + v.replace("\"", "\"\"") + "\"" : v; }
    static String toCSV(JSONObject pack) {
        StringBuilder sb = new StringBuilder("﻿question;reponse_A;reponse_B;reponse_C;reponse_D;bonne (A-D);difficulte (1-3);temps (s);theme\r\n");
        JSONArray qs = pack.optJSONArray("questions");
        for (int i = 0; qs != null && i < qs.length(); i++) {
            JSONObject q = qs.optJSONObject(i); JSONArray a = q.optJSONArray("answers");
            List<String> r = new ArrayList<>(); r.add(q.optString("text"));
            for (int k = 0; k < 4; k++) r.add(a.optString(k));
            r.add(String.valueOf("ABCD".charAt(q.optInt("correct")))); r.add("" + q.optInt("difficulty")); r.add("" + q.optInt("time")); r.add(q.optString("theme"));
            for (int k = 0; k < r.size(); k++) { if (k > 0) sb.append(';'); sb.append(csvEsc(r.get(k))); }
            sb.append("\r\n");
        }
        return sb.toString();
    }
    static List<JSONObject> parseCSV(String txt) { return parseCSV(txt, ""); }
    /** mode : "" (QCM), "multi" (bonne = plusieurs lettres, ex. AC), "ordre" (réponses dans le bon ordre),
     *  "ecrit" (réponse puis variantes), "proche" (nombre puis unité), "bombe" (QCM rapide). */
    static List<JSONObject> parseCSV(String txt, String mode) {
        if (txt.startsWith("﻿")) txt = txt.substring(1);
        String first = txt.split("\n", 2)[0];
        char sep = first.replaceAll("[^;]", "").length() >= first.replaceAll("[^,]", "").length() ? ';' : ',';
        List<List<String>> rows = new ArrayList<>(); List<String> row = new ArrayList<>(); StringBuilder f = new StringBuilder(); boolean q = false;
        for (int i = 0; i < txt.length(); i++) {
            char c = txt.charAt(i);
            if (q) { if (c == '"') { if (i + 1 < txt.length() && txt.charAt(i + 1) == '"') { f.append('"'); i++; } else q = false; } else f.append(c); }
            else if (c == '"') q = true;
            else if (c == sep) { row.add(f.toString()); f.setLength(0); }
            else if (c == '\n') { row.add(f.toString().replaceAll("\r$", "")); rows.add(row); row = new ArrayList<>(); f.setLength(0); }
            else f.append(c);
        }
        if (f.length() > 0 || !row.isEmpty()) { row.add(f.toString().replaceAll("\r$", "")); rows.add(row); }
        List<JSONObject> out = new ArrayList<>();
        for (int i = 1; i < rows.size(); i++) {
            List<String> r = rows.get(i);
            if (r.size() < 6 || r.get(0).trim().isEmpty()) continue;
            try {
                JSONObject o = new JSONObject(); o.put("text", r.get(0));
                JSONArray a = new JSONArray(); for (int k = 1; k <= 4; k++) a.put(r.get(k)); o.put("answers", a);
                String l = r.get(5).trim().toUpperCase(Locale.ROOT); int c = "ABCD".indexOf(l);
                if (c < 0) { try { c = Integer.parseInt(l) - 1; } catch (Exception e) { c = 0; } }
                o.put("correct", Math.max(0, c));
                if (mode.equals("multi")) { JSONArray cs = new JSONArray(); for (char ch : l.toCharArray()) { int k = "ABCD".indexOf(ch); if (k >= 0) cs.put(k); } o.put("correctSet", cs); if (cs.length() > 0) o.put("correct", cs.optString(0).isEmpty() ? 0 : Integer.parseInt(cs.optString(0))); }
                o.put("difficulty", r.size() > 6 ? parseInt(r.get(6), 1) : 1);
                o.put("time", r.size() > 7 ? parseInt(r.get(7), 15) : 15);
                o.put("theme", r.size() > 8 ? r.get(8) : "");
                out.add(normQ(o));
            } catch (Exception ignored) { }
        }
        return out;
    }
    static int parseInt(String s, int d) { try { return Integer.parseInt(s.trim()); } catch (Exception e) { return d; } }

    // ---------- lecture audio des questions (synthèse vocale Android) ----------
    void initTTS() {
        tts = new TextToSpeech(ctx, status -> {
            if (status != TextToSpeech.SUCCESS) return;
            tts.setLanguage(Locale.FRANCE);
            applyVoice();
            tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                @Override public void onStart(String id) { }
                @Override public void onDone(String id) { ttsFinished(id, true); }
                @Override public void onError(String id) { ttsFinished(id, false); }
            });
            ttsReady = true;
            queueAllTTS();
        });
    }
    List<String> frenchVoices() {
        List<String> l = new ArrayList<>();
        try { for (Voice v : tts.getVoices()) if (v.getLocale().getLanguage().equals("fr") && !v.isNetworkConnectionRequired()) l.add(v.getName()); } catch (Exception ignored) { }
        java.util.Collections.sort(l); return l;
    }
    void applyVoiceTo(TextToSpeech t) {
        String name = config.optString("voice", "");
        try { for (Voice v : t.getVoices()) if (v.getName().equals(name)) { t.setVoice(v); return; } } catch (Exception ignored) { }
    }
    void applyVoice() {
        String name = config.optString("voice", "");
        try { for (Voice v : tts.getVoices()) if (v.getName().equals(name)) { tts.setVoice(v); return; } } catch (Exception ignored) { }
        tts.setLanguage(Locale.FRANCE);
    }
    static String ttsText(JSONObject q) {
        JSONArray a = q.optJSONArray("answers"); StringBuilder sb = new StringBuilder(q.optString("text"));
        for (int i = 0; i < 4; i++) sb.append(i == 3 ? " Ou " : " ").append("ABCD".charAt(i)).append(" : ").append(a.optString(i)).append(i == 3 ? " ?" : ".");
        return sb.toString();
    }
    static String md5(String s) {
        try { byte[] d = MessageDigest.getInstance("MD5").digest(s.getBytes(StandardCharsets.UTF_8)); StringBuilder sb = new StringBuilder(); for (byte b : d) sb.append(String.format("%02x", b)); return sb.substring(0, 10); }
        catch (Exception e) { return "0"; }
    }
    synchronized void queueAllTTS() {
        if (true) return; // lecture en direct par la TV (voir page TV) : pas de fichiers à générer
        if (!ttsReady) return;
        for (int i = 0; i < packs.length(); i++) {
            JSONArray qs = packs.optJSONObject(i).optJSONArray("questions");
            for (int k = 0; qs != null && k < qs.length(); k++) {
                JSONObject q = qs.optJSONObject(k);
                String tf = q.optString("tts", "");
                // une lecture déjà fournie (voix Pierre) est gardée tant que le texte ne change pas
                String h = md5(ttsText(q) + config.optString("voice", ""));
                boolean preset = q.optString("ttsHash", "").startsWith("pre:") && q.optString("ttsHash").equals("pre:" + md5(ttsText(q)));
                if (!tf.isEmpty() && new File(media, tf).exists() && (preset || h.equals(q.optString("ttsHash")))) continue;
                boolean already = false; for (JSONObject x : ttsQueue) if (x == q) already = true;
                if (!already) ttsQueue.add(q);
            }
        }
        runTTS();
    }
    JSONObject ttsCurrent; String ttsCurrentHash;
    synchronized void runTTS() {
        if (ttsBusy || ttsQueue.isEmpty() || !ttsReady) return;
        ttsBusy = true;
        JSONObject q = ttsQueue.poll(); ttsCurrent = q;
        ttsCurrentHash = md5(ttsText(q) + config.optString("voice", ""));
        File out = new File(media, "tts_" + q.optString("id") + ".wav");
        int r = tts.synthesizeToFile(ttsText(q), new Bundle(), out, "q_" + q.optString("id"));
        if (r != TextToSpeech.SUCCESS) { ttsBusy = false; ttsQueue.clear(); }
    }
    synchronized void ttsFinished(String id, boolean ok) {
        if (ttsCurrent != null && ok) {
            try { ttsCurrent.put("tts", "tts_" + ttsCurrent.optString("id") + ".wav"); ttsCurrent.put("ttsHash", ttsCurrentHash); } catch (Exception ignored) { }
            savePacks(false);
        }
        ttsBusy = false; ttsCurrent = null;
        if (ttsQueue.isEmpty() && onChange != null) onChange.run();
        runTTS();
    }
    synchronized int ttsPending() { return ttsQueue.size() + (ttsBusy ? 1 : 0); }
}
