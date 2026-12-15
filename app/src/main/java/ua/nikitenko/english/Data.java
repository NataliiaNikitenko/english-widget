package ua.nikitenko.english;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Words and tense tests. The app ships with data/data.json from the repository,
 * and once a day it downloads the newest copy from GitHub, so new words arrive without reinstalling.
 */
public class Data {

    static final String URL_DATA = "https://raw.githubusercontent.com/NataliiaNikitenko/english-widget/main/data/data.json";
    static final String DEFAULT_TRAINER = "https://claude.ai/artifact/KWS6v27hUxBeH7HjJiYQpi";
    static final long DAY_MS = 24 * 3600 * 1000L;

    public static class Word { String w, p, ua, ex, exua; }
    public static class Test { String t, ua, ok, tip; List<String> no = new ArrayList<>(); }
    public static class Listen { String t, lvl, url; }

    public final List<Word> words = new ArrayList<>();
    public final List<Test> tests = new ArrayList<>();
    public final List<Listen> listening = new ArrayList<>();
    public String listeningSource = "";
    public String version = "";
    public String trainer = DEFAULT_TRAINER;

    private static Data cached;
    private static long cachedStamp = -1;

    public static synchronized Data get(Context ctx) {
        File f = file(ctx);
        long stamp = f.exists() ? f.lastModified() : 0;
        if (cached != null && stamp == cachedStamp) return cached;
        Data d = null;
        if (f.exists()) d = parse(readFile(f));
        if (d == null || d.words.isEmpty()) d = parse(readAsset(ctx));
        if (d == null) d = new Data();
        cached = d;
        cachedStamp = stamp;
        return d;
    }

    static File file(Context ctx) { return new File(ctx.getFilesDir(), "data.json"); }

    static SharedPreferences prefs(Context ctx) { return ctx.getSharedPreferences("data", Context.MODE_PRIVATE); }

    public static boolean needsFetch(Context ctx) {
        return System.currentTimeMillis() - prefs(ctx).getLong("fetched", 0) > DAY_MS / 2;
    }

    /** Downloads the newest words. Returns true if the copy on the phone is now current. */
    public static boolean refresh(Context ctx) {
        try {
            HttpURLConnection c = (HttpURLConnection) new URL(URL_DATA + "?t=" + System.currentTimeMillis()).openConnection();
            c.setConnectTimeout(15000);
            c.setReadTimeout(15000);
            c.setRequestProperty("Cache-Control", "no-cache");
            if (c.getResponseCode() != 200) throw new Exception("HTTP " + c.getResponseCode());
            String body = read(c.getInputStream());
            Data d = parse(body);
            if (d == null || d.words.isEmpty()) throw new Exception("bad data");
            try (FileOutputStream out = new FileOutputStream(file(ctx))) {
                out.write(body.getBytes(StandardCharsets.UTF_8));
            }
            prefs(ctx).edit().putLong("fetched", System.currentTimeMillis()).remove("error").apply();
            return true;
        } catch (Throwable e) {
            prefs(ctx).edit().putLong("fetched", System.currentTimeMillis()).putString("error", String.valueOf(e.getMessage())).apply();
            return false;
        }
    }

    public static String lastError(Context ctx) { return prefs(ctx).getString("error", ""); }

    static Data parse(String s) {
        if (s == null) return null;
        try {
            JSONObject o = new JSONObject(s);
            Data d = new Data();
            d.version = o.optString("version", "");
            d.trainer = o.optString("trainer", DEFAULT_TRAINER);
            JSONArray ws = o.getJSONArray("words");
            for (int i = 0; i < ws.length(); i++) {
                JSONObject j = ws.getJSONObject(i);
                Word w = new Word();
                w.w = j.optString("w"); w.p = j.optString("p"); w.ua = j.optString("ua");
                w.ex = j.optString("ex"); w.exua = j.optString("exua");
                if (!w.w.isEmpty()) d.words.add(w);
            }
            JSONArray ts = o.optJSONArray("tests");
            if (ts != null) for (int i = 0; i < ts.length(); i++) {
                JSONObject j = ts.getJSONObject(i);
                Test t = new Test();
                t.t = j.optString("t"); t.ua = j.optString("ua"); t.ok = j.optString("ok"); t.tip = j.optString("tip");
                JSONArray no = j.optJSONArray("no");
                if (no != null) for (int k = 0; k < no.length(); k++) t.no.add(no.getString(k));
                if (!t.ok.isEmpty() && !t.no.isEmpty()) d.tests.add(t);
            }
            d.listeningSource = o.optString("listeningSource", "");
            JSONArray ls = o.optJSONArray("listening");
            if (ls != null) for (int i = 0; i < ls.length(); i++) {
                JSONObject j = ls.getJSONObject(i);
                Listen l = new Listen();
                l.t = j.optString("t"); l.lvl = j.optString("lvl"); l.url = j.optString("url");
                if (!l.t.isEmpty() && l.url.startsWith("https://")) d.listening.add(l);
            }
            return d;
        } catch (Throwable e) {
            return null;
        }
    }

    static String readAsset(Context ctx) {
        try { return read(ctx.getAssets().open("data.json")); } catch (Throwable e) { return null; }
    }

    static String readFile(File f) {
        try { return read(new java.io.FileInputStream(f)); } catch (Throwable e) { return null; }
    }

    static String read(InputStream in) throws java.io.IOException {
        try (InputStream is = in) {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = is.read(buf)) > 0) b.write(buf, 0, n);
            return b.toString("UTF-8");
        }
    }
}
