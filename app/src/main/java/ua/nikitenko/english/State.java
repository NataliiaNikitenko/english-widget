package ua.nikitenko.english;

import android.content.Context;
import android.content.SharedPreferences;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** What the person did today, the days that were done, and the words to repeat. Kept on the phone. */
public class State {

    public long day;            // today, as days since 1970
    public List<String> words = new ArrayList<>();   // today's 5 words, fixed for the day
    public Set<Integer> seen = new HashSet<>();   // which of today's words had their translation shown
    public Map<Integer, Boolean> marks = new HashMap<>();   // today's answers: true = knew it, false = not yet
    public int cur;             // the word on screen, 0..4
    public boolean open;        // translation of the current word is shown
    public boolean test;        // the tense test is on screen
    public int answer = -1;     // -1 not answered, 0 = option A, 1 = option B
    public int testShift;       // how many extra tests were asked today
    public boolean testDone;    // a test was answered today
    public Set<String> doneDays = new HashSet<>();
    public LinkedHashSet<String> hard = new LinkedHashSet<>();   // words marked "not yet", oldest first

    static final int HARD_PER_DAY = 2;   // how many words to repeat go into each day's 5

    static SharedPreferences prefs(Context ctx) { return ctx.getSharedPreferences("state", Context.MODE_PRIVATE); }

    public static long today() { return LocalDate.now().toEpochDay(); }

    public static State load(Context ctx) {
        SharedPreferences p = prefs(ctx);
        State s = new State();
        s.day = p.getLong("day", -1);
        s.doneDays = new HashSet<>(p.getStringSet("doneDays", new HashSet<>()));
        for (String x : p.getString("hard", "").split("\n")) if (!x.isEmpty()) s.hard.add(x);
        long t = today();
        if (s.day == t) {
            for (String x : p.getString("words", "").split("\n")) if (!x.isEmpty()) s.words.add(x);
            for (String x : p.getString("seen", "").split(",")) if (!x.isEmpty()) s.seen.add(Integer.parseInt(x));
            for (String x : p.getString("marks", "").split(",")) {
                if (x.length() > 2) s.marks.put(Integer.parseInt(x.substring(0, x.length() - 2)), x.endsWith(":1"));
            }
            s.cur = p.getInt("cur", 0);
            s.open = p.getBoolean("open", false);
            s.test = p.getBoolean("test", false);
            s.answer = p.getInt("answer", -1);
            s.testShift = p.getInt("testShift", 0);
            s.testDone = p.getBoolean("testDone", false);
        } else {
            s.day = t;   // a new day starts clean; done days and words to repeat stay
        }
        Data d = Data.get(ctx);
        if (s.words.size() < 5 && !d.words.isEmpty()) s.pick(d);
        return s;
    }

    /** Today's 5: up to 2 words to repeat (oldest first), then the next words of the list, 5 a day in turn. */
    void pick(Data d) {
        words.clear();
        Set<String> all = new HashSet<>();
        for (Data.Word w : d.words) all.add(w.w);
        for (String h : hard) {
            if (words.size() >= HARD_PER_DAY) break;
            if (all.contains(h)) words.add(h);
        }
        int n = d.words.size();
        for (int k = 0; words.size() < 5 && k < n; k++) {
            String w = d.words.get((int) (((day * 5 + k) % n + n) % n)).w;
            if (!words.contains(w)) words.add(w);
        }
        seen.clear(); marks.clear(); cur = 0; open = false;
    }

    public void save(Context ctx) {
        StringBuilder sb = new StringBuilder();
        for (int i : seen) { if (sb.length() > 0) sb.append(','); sb.append(i); }
        StringBuilder mk = new StringBuilder();
        for (Map.Entry<Integer, Boolean> e : marks.entrySet()) {
            if (mk.length() > 0) mk.append(',');
            mk.append(e.getKey()).append(e.getValue() ? ":1" : ":0");
        }
        Set<String> keep = new HashSet<>();   // keep about a year of done days
        for (String d : doneDays) { try { if (day - Long.parseLong(d) < 400) keep.add(d); } catch (Exception ignored) { } }
        prefs(ctx).edit()
                .putLong("day", day).putString("words", String.join("\n", words))
                .putString("seen", sb.toString()).putString("marks", mk.toString()).putInt("cur", cur)
                .putBoolean("open", open).putBoolean("test", test).putInt("answer", answer)
                .putInt("testShift", testShift).putBoolean("testDone", testDone)
                .putStringSet("doneDays", keep).putString("hard", String.join("\n", hard)).apply();
    }

    public boolean doneToday() { return seen.size() >= 5; }

    public boolean isDone(long d) { return doneDays.contains(String.valueOf(d)); }

    /** Days in a row. Today counts once it is done; an open today does not break the run. */
    public int streak() {
        int n = 0;
        long d = isDone(day) ? day : day - 1;
        while (isDone(d) && n < 3660) { n++; d--; }
        return n;
    }

    /** The word on screen, from today's list, or null if the list has no such word any more. */
    public Data.Word word(Data d, int k) {
        if (k < 0 || k >= words.size()) return null;
        String w = words.get(k);
        for (Data.Word x : d.words) if (x.w.equals(w)) return x;
        return null;
    }

    /** Every other word starts in Ukrainian: then the task is to recall the English word. */
    public boolean uaFirst(int k) { return ((k + day) & 1) == 1; }

    /** The 4 answers of the test on screen, in a fixed shuffled order, and which one is right. */
    public static String[] options(Data.Test t, long seed) {
        java.util.List<String> o = new java.util.ArrayList<>();
        o.add(t.ok);
        for (String n : t.no) if (o.size() < 4) o.add(n);
        java.util.Collections.shuffle(o, new java.util.Random(seed * 7919L + 13));
        return o.toArray(new String[0]);
    }

    public int testIndex(int total) {
        if (total == 0) return 0;
        return (int) (((day + testShift) % total + total) % total);
    }
}
