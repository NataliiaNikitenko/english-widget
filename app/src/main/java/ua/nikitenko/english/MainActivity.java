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
                "• Щодня 5 слів. Згадайте переклад, натисніть «Переклад», а потім чесно відмітьте: «Знаю ✓» або «Ще ні».\n" +
                "• Слова «Ще ні» повертаються в наступні дні (до 2 на день), доки ви не натиснете «Знаю». Їхній список — нижче на цьому екрані.\n" +
                "• Коли ви переглянули всі 5 слів, день зараховано: статус стає зеленим, і серія днів зростає.\n" +
                "• «Тест» — речення українською і 2 варіанти перекладу. Після відповіді віджет покаже, який правильний, і коротко пояснить.\n" +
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
                Data data = Data.get(this);
                status.setText((ok ? "Слова оновлено. " : "Не вдалося перевірити оновлення, працюю з тими словами, що є. ")
                        + "У словнику: " + data.words.size() + " слів, тестів на часи: " + data.tests.size()
                        + (data.version.isEmpty() ? "" : " (версія " + data.version + ").")
                        + hardList());
            });
        }).start();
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
