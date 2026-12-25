package io.github.tanay7.tasks.ui;

import android.content.Context;
import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.BackgroundColorSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import io.github.tanay7.tasks.R;

/**
 * "How to use": the topics in {@code res/raw/guide.txt}. What the lines there mean is written at its top. Names of
 * buttons and pages come from the app's own strings, so they can't differ from what is on the screen.
 */
final class Guide {

    static final char HEADING = '#', STEP = '1', POINT = '-', TIP = '!', EXAMPLE = '*', ADD = '>', FIND = '?', WORD = ':', TEXT = ' ';

    /** Around the strings of the app in a text. They are shown in bold. */
    private static final char ON = '\u0002', OFF = '\u0003';

    static final class Block {
        final char kind;
        /** What it says; for {@link #ADD}, {@link #FIND} and {@link #WORD} what to type or tap. */
        final String text;
        /** For those: what that does. Else empty. */
        final String more;
        /** Of a step. */
        final int number;
        /** Belongs to the example above it. */
        final boolean inside;

        Block(char kind, String text, String more, int number, boolean inside) {
            this.kind = kind;
            this.text = text;
            this.more = more;
            this.number = number;
            this.inside = inside;
        }
    }

    static final class Topic {
        String id, icon, title, words, area, summary = "";
        /** What to open, and the text of the button. */
        final List<String[]> open = new ArrayList<>();
        final List<Block> blocks = new ArrayList<>();
        final List<String> next = new ArrayList<>();
        /** Everything it says, in lower case. */
        String all;

        /** How well it fits: 0 = not at all, 3 = the title has every word. */
        int fits(String[] find) {
            if (hasAll(low(title), find)) return 3;
            if (hasAll(low(title + " " + words + " " + summary), find)) return 2;
            return hasAll(all, find) ? 1 : 0;
        }

        /** The first line with all the words, else with the first of them that is in any line; -1 = in none. */
        int line(String[] find) {
            for (int i = 0; i < blocks.size(); i++) if (hasAll(low(blocks.get(i)), find)) return i;
            for (String w : find) {
                for (int i = 0; i < blocks.size(); i++) if (low(blocks.get(i)).contains(w)) return i;
            }
            return -1;
        }
    }

    interface Names {
        /** The string of that name; null: there is none. */
        String get(String name);
    }

    private static List<Topic> topics;
    private static String language;

    private Guide() {}

    static synchronized List<Topic> topics(Context c) {
        String now = c.getResources().getConfiguration().getLocales().toLanguageTags();
        if (topics != null && now.equals(language)) return topics;
        Context app = c.getApplicationContext();
        List<String> lines = new ArrayList<>();
        try (InputStream in = app.getResources().openRawResource(R.raw.guide);
             BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            for (String l = r.readLine(); l != null; l = r.readLine()) lines.add(l);
        } catch (IOException e) {
            return Collections.emptyList();
        }
        topics = Collections.unmodifiableList(read(lines, name -> {
            int id = app.getResources().getIdentifier(name, "string", app.getPackageName());
            return id == 0 ? null : c.getString(id);
        }));
        language = now;
        return topics;
    }

    static Topic topic(Context c, String id) {
        for (Topic t : topics(c)) if (t.id.equals(id)) return t;
        return null;
    }

    static List<Topic> read(List<String> lines, Names names) {
        List<Topic> out = new ArrayList<>();
        String area = "";
        Topic t = null;
        boolean inside = false;
        int step = 0;
        for (String raw : lines) {
            String line = raw.trim();
            if (line.startsWith("//")) continue;
            if (line.isEmpty()) {
                inside = false;
                step = 0;
                continue;
            }
            String rest = line.length() > 2 ? line.substring(2).trim() : "";
            if (line.startsWith("== ")) {
                area = plain(fill(line.substring(3), names));
                continue;
            }
            if (line.startsWith("# ")) {
                String[] p = parts(rest, 4);
                t = new Topic();
                t.id = p[0];
                t.icon = p[1];
                t.title = plain(fill(p[2], names));
                t.words = p[3];
                t.area = area;
                out.add(t);
                inside = false;
                step = 0;
                continue;
            }
            if (t == null) continue;
            if (line.startsWith("## ")) {
                inside = false;
                step = 0;
                t.blocks.add(new Block(HEADING, fill(line.substring(3), names), "", 0, false));
            } else if (line.matches("\\d+\\. .*")) {
                t.blocks.add(new Block(STEP, fill(line.substring(line.indexOf(' ') + 1), names), "", ++step, inside));
            } else if (line.startsWith("@ ")) {
                String[] p = parts(rest, 2);
                t.open.add(new String[]{p[0], plain(fill(p[1], names))});
            } else if (line.startsWith("& ")) {
                for (String id : rest.split(",")) t.next.add(id.trim());
            } else if (line.startsWith("* ")) {
                inside = true;
                step = 0;
                t.blocks.add(new Block(EXAMPLE, fill(rest, names), "", 0, false));
            } else if (line.startsWith("> ") || line.startsWith("? ") || line.startsWith(": ")) {
                String[] p = parts(rest, 2);
                // what to type is kept as it is
                String what = line.charAt(0) == WORD ? fill(p[0], names) : p[0];
                t.blocks.add(new Block(line.charAt(0), what, fill(p[1], names), 0, inside));
            } else if (line.startsWith("- ") || line.startsWith("! ")) {
                t.blocks.add(new Block(line.charAt(0), fill(rest, names), "", 0, inside && line.charAt(0) == POINT));
            } else if (t.summary.isEmpty() && t.blocks.isEmpty()) {
                t.summary = plain(fill(line, names));
            } else {
                t.blocks.add(new Block(TEXT, fill(line, names), "", 0, inside));
            }
        }
        for (Topic x : out) {
            StringBuilder all = new StringBuilder(x.title).append('\n').append(x.words).append('\n').append(x.summary);
            for (Block b : x.blocks) all.append('\n').append(plain(b.text)).append(' ').append(plain(b.more));
            x.all = low(all.toString());
        }
        return out;
    }

    /** {@code a | b | c}: always that many parts. */
    private static String[] parts(String s, int n) {
        String[] p = s.split(" \\| ", n), out = new String[n];
        for (int i = 0; i < n; i++) out[i] = i < p.length ? p[i].trim() : "";
        return out;
    }

    /** Puts in the app's strings; a name that isn't one stays as it is. */
    private static String fill(String s, Names names) {
        int from = s.indexOf('{');
        if (from < 0) return s;
        StringBuilder b = new StringBuilder();
        int at = 0;
        while (from >= 0) {
            int to = s.indexOf('}', from);
            if (to < 0) break;
            b.append(s, at, from);
            String v = names.get(s.substring(from + 1, to));
            if (v == null) b.append(s, from, to + 1);
            else b.append(ON).append(v).append(OFF);
            at = to + 1;
            from = s.indexOf('{', at);
        }
        return b.append(s, at, s.length()).toString();
    }

    /** Without the marks. */
    static String plain(String s) {
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch != ON && ch != OFF && ch != '*' && ch != '`') b.append(ch);
        }
        return b.toString();
    }

    /** For the screen: a line can end before the ! of a priority, not after it (by default it is the other way around). */
    static String whole(String s) {
        return s.replaceAll("(?<=\\s)!(?=\\S)", "\u200B!").replaceAll("!(?=\\S)", "!\u2060");
    }

    /** The marks turned into bold, and into a tint for what is typed. */
    static CharSequence styled(Context c, String text) {
        String s = whole(text);
        SpannableStringBuilder b = new SpannableStringBuilder();
        int bold = -1, code = -1;
        boolean stars = false;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch == '*' && code < 0) {
                stars = !stars;
                if (stars) bold = b.length();
                else bold = close(c, b, bold);
            } else if (ch == ON) {
                if (!stars) bold = b.length();
            } else if (ch == OFF) {
                if (!stars) bold = close(c, b, bold);
            } else if (ch == '`') {
                if (code < 0) {
                    code = b.length();
                    // a little room at both ends of the tint
                    b.append('\u2009');
                } else {
                    b.append('\u2009');
                    b.setSpan(new BackgroundColorSpan(Ui.alpha(c.getColor(R.color.primary), 0x1F)), code, b.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    b.setSpan(new ForegroundColorSpan(c.getColor(R.color.text)), code, b.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    code = -1;
                }
            } else b.append(ch);
        }
        return b;
    }

    private static int close(Context c, SpannableStringBuilder b, int from) {
        if (from >= 0) {
            b.setSpan(new StyleSpan(Typeface.BOLD), from, b.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            b.setSpan(new ForegroundColorSpan(c.getColor(R.color.text)), from, b.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return -1;
    }

    static String low(String s) {
        return s.toLowerCase(Locale.getDefault());
    }

    private static String low(Block b) {
        return low(plain(b.text) + " " + plain(b.more));
    }

    private static boolean hasAll(String text, String[] words) {
        for (String w : words) if (!text.contains(w)) return false;
        return true;
    }

    static int icon(Context c, String name) {
        return c.getResources().getIdentifier(name, "drawable", c.getPackageName());
    }
}
