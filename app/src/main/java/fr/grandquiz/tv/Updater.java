package fr.grandquiz.tv;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/** Vérifie la dernière version publiée sur GitHub (onglet Releases) et propose de l'installer. */
public class Updater {
    static final String API = "https://api.github.com/repos/" + BuildConfig.REPO + "/releases/latest";

    static HttpURLConnection open(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(10000); c.setReadTimeout(30000); c.setInstanceFollowRedirects(true);
        c.setRequestProperty("User-Agent", "GrandQuizTV"); c.setRequestProperty("Accept", "application/vnd.github+json");
        return c;
    }
    static String get(String url) throws Exception {
        HttpURLConnection c = open(url);
        if (c.getResponseCode() != 200) throw new Exception("HTTP " + c.getResponseCode());
        return new String(Store.readAll(c.getInputStream()), "UTF-8");
    }

    static void check(Activity a, boolean silent) {
        new Thread(() -> {
            try {
                JSONObject rel = new JSONObject(get(API));
                int remote = Integer.parseInt(rel.optString("tag_name", "build-0").replaceAll("\\D", ""));
                if (remote <= BuildConfig.VERSION_CODE) { if (!silent) toast(a, "Le jeu est à jour (version " + BuildConfig.VERSION_NAME + ")"); return; }
                String apk = null; JSONArray as = rel.optJSONArray("assets");
                for (int i = 0; as != null && i < as.length(); i++) { JSONObject x = as.optJSONObject(i); if (x.optString("name").endsWith(".apk")) apk = x.optString("browser_download_url"); }
                if (apk == null) return;
                final String url = apk;
                a.runOnUiThread(() -> new AlertDialog.Builder(a)
                        .setTitle("Nouvelle version disponible")
                        .setMessage("La version 1." + remote + " du Grand Quiz est disponible (tu as la " + BuildConfig.VERSION_NAME + ").\nL'installer maintenant ?")
                        .setPositiveButton("Installer", (d, w) -> download(a, url))
                        .setNegativeButton("Plus tard", null).show());
            } catch (Exception e) { if (!silent) toast(a, "Vérification impossible : " + e.getMessage()); }
        }).start();
    }

    static void download(Activity a, String url) {
        if (Build.VERSION.SDK_INT >= 26 && !a.getPackageManager().canRequestPackageInstalls()) {
            toast(a, "Autorise l'installation pour Le Grand Quiz, puis reviens et relance la mise à jour.");
            a.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + a.getPackageName())));
            return;
        }
        toast(a, "Téléchargement de la mise à jour…");
        new Thread(() -> {
            try {
                File dir = new File(a.getCacheDir(), "update"); dir.mkdirs();
                File f = new File(dir, "LeGrandQuiz-TV.apk");
                HttpURLConnection c = open(url); c.setRequestProperty("Accept", "application/octet-stream");
                try (InputStream in = c.getInputStream(); FileOutputStream o = new FileOutputStream(f)) {
                    byte[] b = new byte[65536]; int n; while ((n = in.read(b)) > 0) o.write(b, 0, n);
                }
                Intent i = new Intent(Intent.ACTION_VIEW);
                i.setDataAndType(Uri.parse("content://" + a.getPackageName() + ".apk/LeGrandQuiz-TV.apk"), "application/vnd.android.package-archive");
                i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
                a.runOnUiThread(() -> a.startActivity(i));
            } catch (Exception e) { toast(a, "Échec du téléchargement : " + e.getMessage()); }
        }).start();
    }
    static void toast(Activity a, String t) { a.runOnUiThread(() -> Toast.makeText(a, t, Toast.LENGTH_LONG).show()); }
}
