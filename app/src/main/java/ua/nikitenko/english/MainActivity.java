package ua.nikitenko.english;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Simple screen: preview of the widget, open the trainer, update the words, how to add the widget. */
public class MainActivity extends Activity {

    private ImageView preview;
    private LinearLayout listenBox;
    private LinearLayout textBox;
    private int textIdx = 0;
    private android.speech.tts.TextToSpeech tts;
    private boolean ttsReady;
    private TextView status;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        float d = getResources().getDisplayMetrics().density;
        int pad = Math.round(20 * d);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(pad, pad * 2, pad, pad);

        col.addView(text("English щодня", 22, true));

        textBox = new LinearLayout(this);
        textBox.setOrientation(LinearLayout.VERTICAL);
        col.addView(textBox, lp(d, 12));
        tts = new android.speech.tts.TextToSpeech(this, status -> {
            if (status == android.speech.tts.TextToSpeech.SUCCESS) {
                tts.setLanguage(java.util.Locale.UK);
                tts.setSpeechRate(0.9f);
                ttsReady = true;
            }
        });
        renderText();

        listenBox = new LinearLayout(this);
        listenBox.setOrientation(LinearLayout.VERTICAL);
        col.addView(listenBox, lp(d, 12));
        renderListening();

        preview = new ImageView(this);
        preview.setAdjustViewBounds(true);
        col.addView(preview, lp(d, 16));

        status = text("", 14, false);
        col.addView(status, lp(d, 8));

        Button trainer = new Button(this);
        trainer.setText("Відкрити тренажер");
        trainer.setOnClickListener(v -> startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(Data.get(this).trainer))));
        col.addView(trainer, lp(d, 8));

        Button update = new Button(this);
        update.setText("Оновити слова зараз");
        update.setOnClickListener(v -> refresh());
        col.addView(update, lp(d, 8));

        col.addView(text(
                "Як додати віджет:\n" +
                "1. Затисніть палець на порожньому місці головного екрана.\n" +
                "2. Оберіть «Віджети».\n" +
                "3. Знайдіть «English щодня» і перетягніть віджет на екран.\n" +
                "4. Розмір можна змінити, затиснувши віджет.\n\n" +
                "Як працює віджет:\n" +
                "• Щодня 5 слів. Частина з'являється англійською (згадайте переклад), частина українською (згадайте англійське слово). Натисніть «Переклад», а потім чесно відмітьте: «Знаю ✓» або «Ще ні».\n" +
                "• Слова «Ще ні» повертаються в наступні дні (до 2 на день), доки ви не натиснете «Знаю». Їхній список — нижче на цьому екрані.\n" +
                "• Коли ви переглянули всі 5 слів, день зараховано: статус стає зеленим, і серія днів зростає.\n" +
                "• «Тест» — речення українською і 4 варіанти перекладу: кнопки A, B, C, D. Після відповіді віджет покаже, який правильний, і коротко пояснить.\n" +
                "• Щонеділі в цьому застосунку з'являється новий «Текст тижня» з ваших слів, а на віджеті — позначка 📖. Торкніться абзацу, щоб побачити переклад; «Прослухати» читає текст вголос (працює і без інтернету, якщо в телефоні є англійський голос).\n" +
                "• Іконка звуку біля англійського слова відкриває його в Cambridge Dictionary: там можна прослухати вимову.\n" +
                "• «Слухати» відкриває цей екран: 3 історії для слухання на вибір. «Прибрати» — і на її місце стає наступна.\n" +
                "• «Тренажер» відкриває повний тренажер: текст дня, прийменники, слухання й говоріння.\n\n" +
                "Нові слова з вашого словника приходять самі: віджет двічі на день перевіряє оновлення.",
                15, false), lp(d, 20));

        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(Color.WHITE);
        sv.addView(col);
        setContentView(sv);

        EnglishWidget.scheduleTicks(this);
        showPreview();
        refresh();
    }

    private void refresh() {
        status.setText("Перевіряю нові слова…");
        new Thread(() -> {
            boolean ok = Data.refresh(getApplicationContext());
            EnglishWidget.redrawAll(getApplicationContext());
            runOnUiThread(() -> {
                showPreview();
                renderText();
                renderListening();
                Data data = Data.get(this);
                status.setText((ok ? "Слова оновлено. " : "Не вдалося перевірити оновлення, працюю з тими словами, що є. ")
                        + "У словнику: " + data.words.size() + " слів, тестів на часи: " + data.tests.size()
                        + (data.version.isEmpty() ? "" : " (версія " + data.version + ").")
                        + hardList());
            });
        }).start();
    }

    @Override
    protected void onDestroy() {
        if (tts != null) tts.shutdown();
        super.onDestroy();
    }

    // ---- Weekly text: paragraphs with translation on tap, read aloud, archive ----

    private CharSequence bold(String raw) {
        android.text.SpannableStringBuilder sb = new android.text.SpannableStringBuilder();
        String[] parts = raw.replace("__", "").split("\\*\\*", -1);
        for (int i = 0; i < parts.length; i++) {
            int start = sb.length();
            sb.append(parts[i]);
            if (i % 2 == 1) sb.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD), start, sb.length(), 0);
        }
        return sb;
    }

    private void renderText() {
        float d = getResources().getDisplayMetrics().density;
        textBox.removeAllViews();
        Data data = Data.get(this);
        if (data.texts.isEmpty()) return;
        if (textIdx >= data.texts.size()) textIdx = 0;
        Data.Text t = data.texts.get(textIdx);
        boolean read = Data.isRead(this, t.id);

        textBox.addView(text(textIdx == 0 ? "Текст тижня" : "Архів текстів", 18, true));
        TextView title = text(t.title + (t.genre.isEmpty() ? "" : " · " + t.genre), 17, true);
        title.setTextColor(Color.parseColor("#1F3F99"));
        textBox.addView(title, lp(d, 4));
        String meta = (t.week > 0 ? "Тиждень " + t.week + " · " : "") + (t.date.isEmpty() ? "" : t.date + " · ")
                + (read ? "прочитано ✓" : "ще не прочитано");
        textBox.addView(text(meta, 13, false));
        if (!t.grammar.isEmpty()) textBox.addView(text("Граматика: " + t.grammar, 13, false));
        textBox.addView(text("Торкніться абзацу, щоб побачити переклад.", 13, false), lp(d, 6));

        for (int i = 0; i < t.en.size(); i++) {
            LinearLayout para = new LinearLayout(this);
            para.setOrientation(LinearLayout.VERTICAL);
            int pd = Math.round(10 * d);
            para.setPadding(pd, pd, pd, pd);
            para.setBackgroundColor(Color.parseColor("#F1F3F7"));
            TextView en = new TextView(this);
            en.setText(bold(t.en.get(i)));
            en.setTextSize(17);
            en.setTextColor(Color.parseColor("#1E2128"));
            en.setLineSpacing(0, 1.15f);
            TextView ua = new TextView(this);
            ua.setText(bold(i < t.ua.size() ? t.ua.get(i) : ""));
            ua.setTextSize(15);
            ua.setTextColor(Color.parseColor("#55606E"));
            ua.setVisibility(android.view.View.GONE);
            ua.setPadding(0, Math.round(6 * d), 0, 0);
            para.addView(en);
            para.addView(ua);
            para.setOnClickListener(v -> ua.setVisibility(ua.getVisibility() == android.view.View.GONE ? android.view.View.VISIBLE : android.view.View.GONE));
            textBox.addView(para, lp(d, 6));
        }

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        Button listen = new Button(this);
        listen.setText("▶ Прослухати");
        listen.setAllCaps(false);
        listen.setOnClickListener(v -> {
            if (!ttsReady) { status.setText("Голос телефона ще не готовий. Спробуйте за кілька секунд."); return; }
            if (tts.isSpeaking()) { tts.stop(); return; }
            for (int i = 0; i < t.en.size(); i++) {
                String plain = t.en.get(i).replace("**", "").replace("__", "");
                tts.speak(plain, i == 0 ? android.speech.tts.TextToSpeech.QUEUE_FLUSH : android.speech.tts.TextToSpeech.QUEUE_ADD, null, "p" + i);
            }
        });
        Button done = new Button(this);
        done.setText(read ? "Прочитано ✓" : "Прочитала ✓");
        done.setAllCaps(false);
        done.setEnabled(!read);
        done.setOnClickListener(v -> { Data.markRead(this, t.id); EnglishWidget.redrawAll(getApplicationContext()); renderText(); });
        row.addView(listen, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        row.addView(done, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        textBox.addView(row, lp(d, 8));

        LinearLayout nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        Button newer = new Button(this);
        newer.setText("← Новіший");
        newer.setAllCaps(false);
        newer.setEnabled(textIdx > 0);
        newer.setOnClickListener(v -> { if (tts != null) tts.stop(); textIdx--; renderText(); });
        Button older = new Button(this);
        older.setText("Старіший →");
        older.setAllCaps(false);
        older.setEnabled(textIdx < data.texts.size() - 1);
        older.setOnClickListener(v -> { if (tts != null) tts.stop(); textIdx++; renderText(); });
        nav.addView(newer, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        nav.addView(older, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        textBox.addView(nav, lp(d, 2));
        textBox.addView(text("Текст " + (textIdx + 1) + " з " + data.texts.size(), 13, false));
    }

    // ---- Listening: 3 stories at a time; "Прибрати" puts the next one from the list in its place ----

    private android.content.SharedPreferences lprefs() { return getSharedPreferences("listen", MODE_PRIVATE); }

    private void renderListening() {
        float d = getResources().getDisplayMetrics().density;
        listenBox.removeAllViews();
        Data data = Data.get(this);
        android.content.SharedPreferences lp = lprefs();
        java.util.Set<String> gone = new java.util.HashSet<>(lp.getStringSet("gone", new java.util.HashSet<>()));
        String filter = lp.getString("filter", "");

        listenBox.addView(text("Слухання" + (data.listeningSource.isEmpty() ? "" : " · " + data.listeningSource), 18, true));

        LinearLayout chips = new LinearLayout(this);
        chips.setOrientation(LinearLayout.HORIZONTAL);
        String[][] opts = {{"", "Усі"}, {"B1–B2", "B1–B2"}, {"B2–C1", "B2–C1"}};
        for (String[] o : opts) {
            Button b = new Button(this);
            b.setText((o[0].equals(filter) ? "✓ " : "") + o[1]);
            b.setAllCaps(false);
            b.setOnClickListener(v -> { lprefs().edit().putString("filter", o[0]).apply(); renderListening(); });
            chips.addView(b, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        }
        listenBox.addView(chips, lp(d, 4));

        int shown = 0, left = 0;
        for (Data.Listen l : data.listening) {
            if (gone.contains(l.t) || (!filter.isEmpty() && !filter.equals(l.lvl))) continue;
            left++;
            if (shown >= 3) continue;
            shown++;
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            int p = Math.round(12 * d);
            card.setPadding(p, p, p, p);
            card.setBackgroundColor(Color.parseColor("#F1F3F7"));
            card.addView(text(l.t, 16, true));
            card.addView(text("Рівень " + l.lvl, 14, false));
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            Button play = new Button(this);
            play.setText("Слухати");
            play.setAllCaps(false);
            play.setOnClickListener(v -> startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(l.url))));
            Button done = new Button(this);
            done.setText("Прибрати");
            done.setAllCaps(false);
            done.setOnClickListener(v -> {
                java.util.Set<String> g = new java.util.HashSet<>(lprefs().getStringSet("gone", new java.util.HashSet<>()));
                g.add(l.t);
                lprefs().edit().putStringSet("gone", g).apply();
                renderListening();
            });
            row.addView(play, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            row.addView(done, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            card.addView(row, lp(d, 6));
            listenBox.addView(card, lp(d, 8));
        }
        String foot = shown == 0
                ? "Історії цього рівня закінчилися. Попросіть Claude «онови слухання» — і нові з'являться самі."
                : "Ще в черзі: " + (left - shown) + ". Прибрано: " + gone.size() + ".";
        listenBox.addView(text(foot, 13, false), lp(d, 6));
        if (!gone.isEmpty()) {
            Button reset = new Button(this);
            reset.setText("Повернути прибрані");
            reset.setAllCaps(false);
            reset.setOnClickListener(v -> { lprefs().edit().remove("gone").apply(); renderListening(); });
            listenBox.addView(reset, lp(d, 4));
        }
    }

    /** Words marked "Ще ні", for Quizlet. */
    private String hardList() {
        State s = State.load(this);
        Data data = Data.get(this);
        if (s.hard.isEmpty()) return "\n\nСлів для повторення немає.";
        StringBuilder sb = new StringBuilder("\n\nСлова для повторення (" + s.hard.size() + "):");
        for (String h : s.hard) {
            String ua = "";
            for (Data.Word w : data.words) if (w.w.equals(h)) { ua = w.ua; break; }
            sb.append("\n• ").append(h).append(ua.isEmpty() ? "" : " — " + ua);
        }
        return sb.toString();
    }

    private void showPreview() {
        float d = getResources().getDisplayMetrics().density;
        int w = getResources().getDisplayMetrics().widthPixels - Math.round(40 * d);
        Bitmap bmp = Renderer.render(this, w, Math.round(w * 0.72f), d);
        preview.setImageBitmap(bmp);
        preview.setContentDescription(Renderer.describe(this));
    }

    private TextView text(String s, int sp, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(Color.parseColor("#1E2128"));
        t.setGravity(Gravity.START);
        if (bold) t.setTypeface(t.getTypeface(), android.graphics.Typeface.BOLD);
        return t;
    }

    private static LinearLayout.LayoutParams lp(float d, int topDp) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = Math.round(topDp * d);
        return p;
    }
}
