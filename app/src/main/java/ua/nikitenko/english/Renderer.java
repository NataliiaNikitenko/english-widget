package ua.nikitenko.english;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.text.Layout;
import android.text.SpannableStringBuilder;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.text.style.StyleSpan;

/**
 * Draws the widget picture in the look of the power-outage widget:
 * title and status pill, the streak, a bar of the 5 words of the day, the card, 4 buttons at the foot.
 */
public class Renderer {

    static final int BG = Color.parseColor("#1E2128");
    static final int TEXT = Color.WHITE;
    static final int TEXT2 = Color.parseColor("#B8BEC9");
    static final int YELLOW = Color.parseColor("#FFC83D");
    static final int GREY = Color.parseColor("#4A5060");
    static final int MARK = Color.parseColor("#FF4D4D");
    static final int PILL_RED = Color.parseColor("#B3261E");
    static final int PILL_AMBER = Color.parseColor("#B26A00");
    static final int PILL_GREEN = Color.parseColor("#2E7D32");
    static final int OK = Color.parseColor("#7CD992");
    static final int BAD = Color.parseColor("#FF8A80");
    static final int LINE = Color.parseColor("#6A7080");
    static final int NOT_YET = Color.parseColor("#E0703C");
    static final int TRAINER = Color.parseColor("#3D7BFF");

    /** The picture, and where its sound icon is, so that EnglishWidget can put the tap zone there. */
    static class Picture {
        Bitmap bmp;
        float[] sound;   // the middle {x, y} in picture pixels, or null when no English word is on screen
    }

    public static Bitmap render(Context ctx, int w, int h, float d) { return picture(ctx, w, h, d).bmp; }

    static Picture picture(Context ctx, int w, int h, float d) {
        Picture out = new Picture();
        Data data = Data.get(ctx);
        State s = State.load(ctx);

        Bitmap bmp = Bitmap.createBitmap(Math.max(w, 1), Math.max(h, 1), Bitmap.Config.ARGB_8888);
        out.bmp = bmp;
        Canvas c = new Canvas(bmp);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(BG);
        c.drawRoundRect(new RectF(0, 0, w, h), 18 * d, 18 * d, p);

        float pad = 12 * d, x0 = pad, x1 = w - pad, y = pad;
        if (data.words.isEmpty()) {
            TextPaint t = paint(15 * d, TEXT, true);
            c.drawText("Слова ще завантажуються…", x0, y + 18 * d, t);
            return out;
        }

        // --- line 1: title + status pill ---
        int seen = s.seen.size();
        String pill = seen >= 5 ? "Виконано ✓" : seen > 0 ? "У процесі · " + seen + "/5" : "Не почато";
        int pillColor = seen >= 5 ? PILL_GREEN : seen > 0 ? PILL_AMBER : PILL_RED;
        float lineH = 22 * d;
        TextPaint pillText = paint(13 * d, Color.WHITE, true);
        float pw = pillText.measureText(pill) + 16 * d;
        RectF pr = new RectF(x1 - pw, y, x1, y + lineH);
        p.setColor(pillColor);
        c.drawRoundRect(pr, lineH / 2, lineH / 2, p);
        c.drawText(pill, pr.left + 8 * d, y + lineH * 0.78f - 1 * d, pillText);
        String title = s.test ? "English · тест на часи" : "English · слово " + (s.cur + 1) + " з 5";
        drawFit(c, title, x0, y + lineH * 0.78f, pr.left - x0 - 8 * d, paint(16 * d, TEXT, true));
        y += lineH + 6 * d;

        // --- line 2: streak ---
        int st = s.streak();
        String streak = st > 0 ? "Серія: " + st + " " + days(st) + " поспіль" : "Серія: почни сьогодні";
        if (s.testDone) streak += " · тест ✓";
        if (!s.hard.isEmpty()) streak += " · повторити: " + s.hard.size();
        if (Data.newText(ctx) != null) streak = "📖 Новий текст тижня · " + streak;
        drawFit(c, streak, x0, y + 14 * d, x1 - x0, paint(14 * d, TEXT, false));
        y += 22 * d;

        // --- the bar of the day: 5 words ---
        float barH = 20 * d, gap = 3 * d, segW = (x1 - x0 - 4 * gap) / 5f;
        for (int i = 0; i < 5; i++) {
            float sx = x0 + i * (segW + gap);
            Boolean mk = s.marks.get(i);
            p.setColor(mk != null && !mk ? NOT_YET : s.seen.contains(i) ? YELLOW : GREY);
            c.drawRoundRect(new RectF(sx, y, sx + segW, y + barH), 6 * d, 6 * d, p);
        }
        if (!s.test) {
            float mx = x0 + s.cur * (segW + gap) + 8 * d;
            Paint outline = new Paint(Paint.ANTI_ALIAS_FLAG);
            outline.setColor(Color.WHITE);
            outline.setStrokeWidth(5 * d);
            outline.setStrokeCap(Paint.Cap.ROUND);
            c.drawLine(mx, y - 3 * d, mx, y + barH + 3 * d, outline);
            Paint m = new Paint(Paint.ANTI_ALIAS_FLAG);
            m.setColor(MARK);
            m.setStrokeWidth(3 * d);
            m.setStrokeCap(Paint.Cap.ROUND);
            c.drawLine(mx, y - 3 * d, mx, y + barH + 3 * d, m);
        }
        y += barH + 2 * d;
        for (int i = 0; i < 5; i++) {
            boolean now = !s.test && i == s.cur;
            TextPaint lp = paint(11 * d, now ? TEXT : TEXT2, now);
            String n = String.valueOf(i + 1);
            float sx = x0 + i * (segW + gap) + segW / 2 - lp.measureText(n) / 2;
            c.drawText(n, sx, y + 12 * d, lp);
        }
        y += 20 * d;

        // --- the card, in the room above the buttons ---
        float btnH = 44 * d, btnTop = h - pad - btnH;
        float bottom = btnTop - 8 * d;
        float wide = x1 - x0;
        if (!s.test) {
            Data.Word word = s.word(data, s.cur);
            if (word == null) word = data.words.get(0);
            if (s.hard.contains(word.w)) y = block(c, "Повторення", paint(12 * d, NOT_YET, true), wide, x0, y, bottom, 1, 0);
            boolean ua = s.uaFirst(s.cur);
            if (s.open) {
                y = wordLine(c, word.w, wide, x0, y, bottom, d, out);
                y = block(c, word.ua, paint(16 * d, YELLOW, false), wide, x0, y + 2 * d, bottom, 2, 0);
                y = block(c, word.ex, paint(13 * d, TEXT, false), wide, x0, y + 6 * d, bottom, 3, 0);
                block(c, word.exua, paint(13 * d, TEXT2, false), wide, x0, y + 2 * d, bottom, 3, 0);
            } else if (ua) {
                y = block(c, word.ua, paint(22 * d, TEXT, true), wide, x0, y, bottom, 2, 0);
                block(c, "Як це англійською? Згадай, потім натисни «Переклад»", paint(14 * d, TEXT2, false), wide, x0, y + 4 * d, bottom, 2, 0);
            } else {
                y = wordLine(c, word.w, wide, x0, y, bottom, d, out);
                block(c, "Згадай переклад, потім натисни «Переклад»", paint(14 * d, TEXT2, false), wide, x0, y + 2 * d, bottom, 2, 0);
            }
        } else {
            Data.Test t = data.tests.get(s.testIndex(data.tests.size()));
            String[] opts = State.options(t, s.day + s.testShift);
            int right = java.util.Arrays.asList(opts).indexOf(t.ok);
            y = block(c, t.t + " · обери переклад", paint(12 * d, TEXT2, false), wide, x0, y, bottom, 1, 0);
            y = block(c, t.ua, paint(15 * d, TEXT, true), wide, x0, y + 2 * d, bottom, 2, 0);
            String letters = "ABCD";
            for (int i = 0; i < opts.length; i++) {
                int col = TEXT;
                if (s.answer >= 0) col = i == right ? OK : i == s.answer ? BAD : TEXT2;
                y = block(c, letters.charAt(i) + ") " + opts[i], paint(13 * d, col, false), wide, x0, y + (i == 0 ? 6 : 3) * d, bottom, 2, 0);
            }
            if (s.answer >= 0) {
                String verdict = (s.answer == right ? "Правильно! " : "Не зовсім. ") + t.tip;
                block(c, verdict, paint(12 * d, s.answer == right ? OK : BAD, false), wide, x0, y + 6 * d, bottom, 3, 0);
            }
        }

        // --- 4 buttons, in the places of the tap zones ---
        String[] labels;
        int filled;
        if (!s.test) { labels = s.open ? new String[]{"Знаю ✓", "Ще ні", "Слухати", "Тренажер ▶"} : new String[]{"Переклад", "Тест", "Слухати", "Тренажер ▶"}; filled = 0; }
        else if (s.answer < 0) { labels = new String[]{"A", "B", "C", "D"}; filled = -1; }
        else { labels = new String[]{"Ще тест", "Слова", "Слухати", "Тренажер ▶"}; filled = 0; }
        float bg = 6 * d, bw = (wide - 3 * bg) / 4f;
        for (int i = 0; i < 4; i++) {
            RectF r = new RectF(x0 + i * (bw + bg), btnTop, x0 + i * (bw + bg) + bw, btnTop + btnH);
            boolean trainer = labels[i].startsWith("Тренажер");
            boolean fill = i == filled || filled == -1 || trainer;
            if (fill) {
                p.setStyle(Paint.Style.FILL);
                p.setColor(trainer ? TRAINER : i == filled ? YELLOW : Color.parseColor("#3A3F4C"));
                c.drawRoundRect(r, btnH / 2, btnH / 2, p);
            } else {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(1.5f * d);
                p.setColor(LINE);
                c.drawRoundRect(r, btnH / 2, btnH / 2, p);
            }
            p.setStyle(Paint.Style.FILL);
            TextPaint bt = paint(14 * d, i == filled && !trainer ? BG : TEXT, true);
            String label = labels[i];
            float tw = bt.measureText(label);
            if (tw > bw - 10 * d) { bt.setTextSize(bt.getTextSize() * (bw - 10 * d) / tw); tw = bt.measureText(label); }
            c.drawText(label, r.centerX() - tw / 2, r.centerY() + bt.getTextSize() * 0.35f, bt);
        }
        return out;
    }

    /** The English word with a round sound icon right after it. */
    static float wordLine(Canvas c, String w, float wide, float x0, float y, float bottom, float d, Picture out) {
        float r = 16 * d, gap = 10 * d, room = wide - 2 * r - gap;
        TextPaint tp = paint(26 * d, TEXT, true);
        float y2 = block(c, w, tp, room, x0, y, bottom, 2, 0);
        if (y2 <= y) return y2;   // no room for the word, so no icon
        StaticLayout l = layout(w, tp, room, 2);   // block() left tp at the size it drew with
        float tw = 0;
        for (int i = 0; i < l.getLineCount(); i++) tw = Math.max(tw, l.getLineWidth(i));
        float cx = x0 + Math.min(tw, room) + gap + r, cy = (y + y2) / 2;
        soundIcon(c, cx, cy, r, d);
        out.sound = new float[]{cx, cy};
        return y2;
    }

    static void soundIcon(Canvas c, float cx, float cy, float r, float d) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(Color.parseColor("#3A3F4C"));
        c.drawCircle(cx, cy, r, p);
        p.setColor(TEXT);
        Path s = new Path();   // the speaker
        s.moveTo(cx - 8 * d, cy - 3 * d);
        s.lineTo(cx - 5 * d, cy - 3 * d);
        s.lineTo(cx - 0.5f * d, cy - 7 * d);
        s.lineTo(cx - 0.5f * d, cy + 7 * d);
        s.lineTo(cx - 5 * d, cy + 3 * d);
        s.lineTo(cx - 8 * d, cy + 3 * d);
        s.close();
        c.drawPath(s, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.8f * d);
        p.setStrokeCap(Paint.Cap.ROUND);
        for (float a : new float[]{4 * d, 8 * d}) {   // the waves
            c.drawArc(new RectF(cx - a, cy - a, cx + a, cy + a), -45, 90, false, p);
        }
    }

    /** Text for screen readers (TalkBack). */
    public static String describe(Context ctx) {
        Data data = Data.get(ctx);
        State s = State.load(ctx);
        if (data.words.isEmpty()) return "Слова ще завантажуються.";
        StringBuilder sb = new StringBuilder("English щодня. ");
        int seen = s.seen.size();
        sb.append(seen >= 5 ? "Сьогодні виконано. " : seen > 0 ? "Сьогодні у процесі, " + seen + " з 5. " : "Сьогодні ще не почато. ");
        int st = s.streak();
        if (st > 0) sb.append("Серія ").append(st).append(" ").append(days(st)).append(". ");
        if (!s.test) {
            Data.Word w = s.word(data, s.cur);
            if (w != null && s.uaFirst(s.cur) && !s.open) sb.append("Слово ").append(s.cur + 1).append(" з 5 українською: ").append(w.ua).append(". ");
            else if (w != null) sb.append("Слово ").append(s.cur + 1).append(" з 5: ").append(w.w).append(". ");
            if (w != null && s.open) sb.append("Переклад: ").append(w.ua).append(". ");
            sb.append("Кнопки: ").append(s.open ? "Знаю, Ще ні" : "Переклад, Тест").append(", Слухати, Тренажер.");
        } else {
            sb.append("Тест на часи. Кнопки внизу: ").append(s.answer < 0 ? "A, B, C, D." : "Ще тест, Слова, Слухати, Тренажер.");
        }
        return sb.toString();
    }

    static String days(int n) {
        int a = n % 10, b = n % 100;
        if (a == 1 && b != 11) return "день";
        if (a >= 2 && a <= 4 && (b < 12 || b > 14)) return "дні";
        return "днів";
    }

    static TextPaint paint(float size, int color, boolean bold) {
        TextPaint t = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        t.setTextSize(size);
        t.setColor(color);
        if (bold) t.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        return t;
    }

    /** Text with **bold** parts, wrapped to maxLines. Drawn only if it fits above `bottom`. Returns the new y. */
    static float block(Canvas c, String raw, TextPaint tp, float width, float x, float y, float bottom, int maxLines, int unused) {
        if (raw == null || raw.isEmpty() || y >= bottom) return y;
        SpannableStringBuilder sb = new SpannableStringBuilder();
        boolean bold = false;
        String[] parts = raw.replace("__", "").split("\\*\\*", -1);
        for (int i = 0; i < parts.length; i++) {
            int start = sb.length();
            sb.append(parts[i]);
            if (bold && sb.length() > start) sb.setSpan(new StyleSpan(Typeface.BOLD), start, sb.length(), 0);
            if (i < parts.length - 1) bold = !bold;
        }
        // shrink a little before cutting
        float size = tp.getTextSize();
        StaticLayout l = layout(sb, tp, width, maxLines);
        while ((l.getHeight() > bottom - y || l.getEllipsisCount(l.getLineCount() - 1) > 0) && tp.getTextSize() > size * 0.8f) {
            tp.setTextSize(tp.getTextSize() - 0.5f);
            l = layout(sb, tp, width, maxLines);
        }
        while (l.getLineCount() > 1 && l.getHeight() > bottom - y) {
            l = layout(sb, tp, width, l.getLineCount() - 1);
        }
        if (l.getHeight() > bottom - y) return y;
        c.save();
        c.translate(x, y);
        l.draw(c);
        c.restore();
        return y + l.getHeight();
    }

    static StaticLayout layout(CharSequence s, TextPaint tp, float width, int maxLines) {
        return StaticLayout.Builder.obtain(s, 0, s.length(), tp, Math.max(1, (int) width))
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setMaxLines(Math.max(1, maxLines))
                .setEllipsize(TextUtils.TruncateAt.END)
                .setIncludePad(false)
                .build();
    }

    static void drawFit(Canvas c, String s, float x, float baseline, float maxW, Paint p) {
        if (maxW <= 0) return;
        float size = p.getTextSize(), min = size * 0.78f;
        while (p.measureText(s) > maxW && p.getTextSize() > min) p.setTextSize(p.getTextSize() - 0.5f);
        if (p.measureText(s) > maxW) {
            while (s.length() > 1 && p.measureText(s + "…") > maxW) s = s.substring(0, s.length() - 1);
            s = s + "…";
        }
        c.drawText(s, x, baseline, p);
        p.setTextSize(size);
    }
}
