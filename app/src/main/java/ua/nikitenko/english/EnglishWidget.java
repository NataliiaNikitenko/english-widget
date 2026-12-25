package ua.nikitenko.english;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.View;
import android.widget.RemoteViews;

/**
 * Home-screen widget. Taps on the picture: the upper part shows the translation or the next word,
 * the bottom row has 3 buttons. Redraws every hour (for the new day) and fetches new words twice a day.
 */
public class EnglishWidget extends AppWidgetProvider {

    static final String ACTION_TAP = "ua.nikitenko.english.TAP";
    static final String ACTION_TICK = "ua.nikitenko.english.TICK";
    static final String EXTRA_ZONE = "zone";
    static final int TOP = 0, Z1 = 1, Z2 = 2, Z3 = 3, Z4 = 4;

    @Override
    public void onReceive(Context ctx, Intent intent) {
        super.onReceive(ctx, intent);
        String a = intent.getAction();
        if (ACTION_TAP.equals(a)) {
            tap(ctx, intent.getIntExtra(EXTRA_ZONE, TOP));
            redrawAll(ctx);
        } else if (ACTION_TICK.equals(a)) {
            work(ctx);
        }
    }

    @Override
    public void onUpdate(Context ctx, AppWidgetManager mgr, int[] ids) {
        scheduleTicks(ctx);
        work(ctx);
    }

    @Override
    public void onAppWidgetOptionsChanged(Context ctx, AppWidgetManager mgr, int id, Bundle opts) {
        redraw(ctx, mgr, id);
    }

    @Override
    public void onEnabled(Context ctx) { scheduleTicks(ctx); }

    @Override
    public void onDisabled(Context ctx) {
        AlarmManager am = ctx.getSystemService(AlarmManager.class);
        if (am != null) am.cancel(tickIntent(ctx));
    }

    /** What a tap does, by the state of the widget. The trainer button opens a link and does not come here. */
    static void tap(Context ctx, int zone) {
        State s = State.load(ctx);
        Data d = Data.get(ctx);
        if (!s.test) {
            if (!s.open) {
                if (zone == TOP || zone == Z1) {
                    s.open = true;
                    s.seen.add(s.cur);
                    if (s.doneToday()) s.doneDays.add(String.valueOf(s.day));
                } else if (zone == Z2 && !d.tests.isEmpty()) {
                    s.test = true;
                }
            } else {
                // translation shown: "Знаю" or "Ще ні" marks the word, a tap on the card goes on with no mark
                String w = s.cur < s.words.size() ? s.words.get(s.cur) : null;
                if (zone == Z1 && w != null) { s.marks.put(s.cur, true); s.hard.remove(w); }
                if (zone == Z2 && w != null) { s.marks.put(s.cur, false); s.hard.remove(w); s.hard.add(w); }
                if (zone == TOP || zone == Z1 || zone == Z2) {
                    s.cur = (s.cur + 1) % 5;
                    s.open = false;
                }
            }
        } else {
            if (s.answer < 0) {
                Data.Test t = d.tests.get(s.testIndex(d.tests.size()));
                int n = State.options(t, s.day + s.testShift).length;
                int pick = zone - Z1;   // A, B, C, D
                if (pick >= 0 && pick < n) { s.answer = pick; s.testDone = true; }
            } else {
                if (zone == Z1) { s.testShift++; s.answer = -1; }
                else if (zone == Z2) { s.test = false; s.answer = -1; s.testShift++; }
            }
        }
        s.save(ctx);
    }

    /**
     * The bottom row, by state:
     * words: Переклад | Тест | Слухати | Тренажер;  translation shown: Знаю | Ще ні | Слухати | Тренажер;
     * test: A | B | C | D;  test answered: Ще тест | Слова | Слухати | Тренажер.
     * The sound icon next to the English word opens it in Cambridge Dictionary.
     * "Слухати" opens the listening part of the app, "Тренажер" opens the trainer.
     */
    static int trainerZone(State s) {
        if (s.test && s.answer < 0) return -1;
        return Z4;
    }

    private void work(Context ctx) {
        final PendingResult pr = goAsync();
        final Context app = ctx.getApplicationContext();
        new Thread(() -> {
            try {
                redrawAll(app);
                if (Data.needsFetch(app) && Data.refresh(app)) redrawAll(app);
            } catch (Throwable ignored) {
            } finally {
                pr.finish();
            }
        }).start();
    }

    public static void redrawAll(Context ctx) {
        AppWidgetManager mgr = AppWidgetManager.getInstance(ctx);
        int[] ids = mgr.getAppWidgetIds(new ComponentName(ctx, EnglishWidget.class));
        for (int id : ids) redraw(ctx, mgr, id);
    }

    static void redraw(Context ctx, AppWidgetManager mgr, int id) {
        float d = ctx.getResources().getDisplayMetrics().density;
        Bundle o = mgr.getAppWidgetOptions(id);
        int wDp = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0);
        int hDp = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0);
        if (wDp <= 0) wDp = 340;
        if (hDp <= 0) hDp = 220;
        int w = Math.round(wDp * d);
        int h = Math.round(hDp * d);
        float max = 1400f;   // keep the picture within the size limit for widget images
        float scale = 1f;
        if (w > max) { scale = max / w; h = Math.round(h * scale); w = (int) max; }

        State s = State.load(ctx);
        Renderer.Picture pic = Renderer.picture(ctx, w, h, d * scale);
        RemoteViews rv = new RemoteViews(ctx.getPackageName(), R.layout.widget);
        rv.setImageViewBitmap(R.id.img, pic.bmp);
        rv.setContentDescription(R.id.img, Renderer.describe(ctx));
        rv.setOnClickPendingIntent(R.id.zoneTop, tapIntent(ctx, TOP));
        int tz = trainerZone(s);
        int[] views = {R.id.zone1, R.id.zone2, R.id.zone3, R.id.zone4};
        for (int z = Z1; z <= Z4; z++) {
            boolean asking = s.test && s.answer < 0;
            PendingIntent pi = z == Z3 && !asking ? listenIntent(ctx) : z == tz ? trainerIntent(ctx) : tapIntent(ctx, z);
            rv.setOnClickPendingIntent(views[z - 1], pi);
        }
        Data.Word word = s.word(Data.get(ctx), s.cur);
        if (pic.sound != null && word != null) {
            // a 48dp tap zone over the icon, kept above the bottom row and inside the widget
            int size = Math.round(48 * d), wide = Math.round(w / scale), high = Math.round(h / scale);
            int left = Math.max(0, Math.min(Math.round(pic.sound[0] / scale) - size / 2, wide - size));
            int top = Math.max(0, Math.min(Math.round(pic.sound[1] / scale) - size / 2, high - Math.round(60 * d) - size));
            rv.setViewVisibility(R.id.soundBox, View.VISIBLE);
            rv.setViewPadding(R.id.soundBox, left, top, 0, 0);
            rv.setContentDescription(R.id.sound, "Вимова слова " + word.w + " у Cambridge Dictionary");
            rv.setOnClickPendingIntent(R.id.sound, dictionaryIntent(ctx, word.w));
        } else {
            rv.setViewVisibility(R.id.soundBox, View.GONE);
        }
        mgr.updateAppWidget(id, rv);
    }

    /** The search of Cambridge Dictionary goes straight to the word's page, or shows close matches. */
    static PendingIntent dictionaryIntent(Context ctx, String word) {
        Uri u = Uri.parse("https://dictionary.cambridge.org/search/english/direct/").buildUpon()
                .appendQueryParameter("q", lookup(word)).build();
        Intent i = new Intent(Intent.ACTION_VIEW, u).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return PendingIntent.getActivity(ctx, 22, i,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    /** The form to look up: "endeavour (endeavor)" → "endeavour", "mull (over)" → "mull over", "a herd of" → "herd". */
    static String lookup(String w) {
        String q = w.replaceAll("\\((up|over)\\)", "$1").replaceAll("\\(.*?\\)", " ").trim().replaceAll("\\s+", " ");
        q = q.replaceFirst("^(a|an|the) ", "");
        return q.matches("\\S+ of") ? q.substring(0, q.length() - 3) : q;
    }

    static PendingIntent tapIntent(Context ctx, int zone) {
        Intent i = new Intent(ctx, EnglishWidget.class).setAction(ACTION_TAP).putExtra(EXTRA_ZONE, zone);
        return PendingIntent.getBroadcast(ctx, 10 + zone, i,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    static PendingIntent trainerIntent(Context ctx) {
        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(Data.get(ctx).trainer)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return PendingIntent.getActivity(ctx, 20, i,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    static PendingIntent listenIntent(Context ctx) {
        Intent i = new Intent(ctx, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return PendingIntent.getActivity(ctx, 21, i,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    static PendingIntent tickIntent(Context ctx) {
        Intent i = new Intent(ctx, EnglishWidget.class).setAction(ACTION_TICK);
        return PendingIntent.getBroadcast(ctx, 2, i,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    public static void scheduleTicks(Context ctx) {
        AlarmManager am = ctx.getSystemService(AlarmManager.class);
        if (am == null) return;
        am.setInexactRepeating(AlarmManager.ELAPSED_REALTIME,
                SystemClock.elapsedRealtime() + AlarmManager.INTERVAL_HOUR,
                AlarmManager.INTERVAL_HOUR, tickIntent(ctx));
    }
}
