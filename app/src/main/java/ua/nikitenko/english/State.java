package ua.nikitenko.english;

import android.content.Context;
import android.content.SharedPreferences;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;

/** What the person did today, and the days that were done. Kept on the phone. */
public class State {

    public long day;            // today, as days since 1970
    public Set<Integer> seen = new HashSet<>();   // which of today's 5 words had their translation shown
    public int cur;             // the word on screen, 0..4
    public boolean open;        // translation of the current word is shown
    public boolean test;        // the tense test is on screen
    public int answer = -1;     // -1 not answered, 0 = option A, 1 = option B
    public int testShift;       // how many extra tests were asked today
    public boolean testDone;    // a test was answered today
    public Set<String> doneDays = new HashSet<>();

    static SharedPreferences prefs(Context ctx) { return ctx.getSharedPreferences("state", Context.MODE_PRIVATE); }

    public static long today() { return LocalDate.now().toEpochDay(); }

    public static State load(Context ctx) {
        SharedPreferences p = prefs(ctx);
        State s = new State();
        s.day = p.getLong("day", -1);
        s.doneDays = new HashSet<>(p.getStringSet("doneDays", new HashSet<>()));
        long t = today();
        if (s.day != t) { s.day = t; return s; }   // a new day starts clean; done days stay
        for (String x : p.getString("seen", "").split(",")) if (!x.isEmpty()) s.seen.add(Integer.parseInt(x));
        s.cur = p.getInt("cur", 0);
        s.open = p.getBoolean("open", false);
        s.test = p.getBoolean("test", false);
        s.answer = p.getInt("answer", -1);
        s.testShift = p.getInt("testShift", 0);
        s.testDone = p.getBoolean("testDone", false);
        return s;
    }

    public void save(Context ctx) {
        StringBuilder sb = new StringBuilder();
        for (int i : seen) { if (sb.length() > 0) sb.append(','); sb.append(i); }
        // keep about a year of done days
        Set<String> keep = new HashSet<>();
        for (String d : doneDays) { try { if (day - Long.parseLong(d) < 400) keep.add(d); } catch (Exception ignored) { } }
        prefs(ctx).edit()
                .putLong("day", day).putString("seen", sb.toString()).putInt("cur", cur)
                .putBoolean("open", open).putBoolean("test", test).putInt("answer", answer)
                .putInt("testShift", testShift).putBoolean("testDone", testDone)
                .putStringSet("doneDays", keep).apply();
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

    /** The 5 words of today: the whole list goes round, 5 a day. */
    public int wordIndex(int k, int total) {
        if (total == 0) return 0;
        return (int) (((day * 5 + k) % total + total) % total);
    }

    public int testIndex(int total) {
        if (total == 0) return 0;
        return (int) (((day + testShift) % total + total) % total);
    }
}
