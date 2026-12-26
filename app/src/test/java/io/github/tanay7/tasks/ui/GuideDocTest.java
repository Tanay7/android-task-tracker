package io.github.tanay7.tasks.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

/**
 * docs/guide.md is "How to use" for reading outside the app. It is made from the same text, here:
 * {@code UPDATE_DOCS=1 scripts/test.sh GuideDocTest} writes it. Without that, this fails when it is out of date.
 */
@RunWith(RobolectricTestRunner.class)
public class GuideDocTest {

    private final StringBuilder out = new StringBuilder();
    /** What the lines being written start with: "> " in an example. */
    private String quote = "";

    @Test
    public void theGuideOnGitHubSaysTheSame() throws IOException {
        List<Guide.Topic> topics = Guide.topics(RuntimeEnvironment.getApplication());
        String now = page(topics);
        File f = file("docs/guide.md");
        if (System.getenv("UPDATE_DOCS") != null) Files.write(f.toPath(), now.getBytes(StandardCharsets.UTF_8));
        assertTrue("no docs/guide.md: run UPDATE_DOCS=1 scripts/test.sh GuideDocTest", f.isFile());
        assertEquals("docs/guide.md is out of date: run UPDATE_DOCS=1 scripts/test.sh GuideDocTest", now, text(f));
        assertTrue("README.md has another number of topics than " + topics.size(),
                text(file("README.md")).contains("a guide with " + topics.size() + " topics"));
    }

    /** From the project's folder, where scripts/test.sh runs, or from app/, where Gradle does. */
    private static File file(String name) {
        return new File(new File("app/src").isDirectory() ? "." : "..", name);
    }

    private static String text(File f) throws IOException {
        return new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
    }

    private String page(List<Guide.Topic> topics) {
        out.append("<!-- Made from app/src/main/res/raw/guide.txt. Change it there, then run: UPDATE_DOCS=1 scripts/test.sh GuideDocTest -->\n\n")
                .append("# How to use Task Tracker\n\n")
                .append("The guide from the app (**Settings → How to use**), to read here. In the app you can also search it, try the examples\n")
                .append("with one tap, and open what a topic is about.\n\n");
        String area = "";
        for (Guide.Topic t : topics) {
            if (!t.area.equals(area)) out.append(area.isEmpty() ? "" : "\n").append("**").append(t.area).append("**\n\n");
            area = t.area;
            out.append("- ").append(link(t)).append('\n');
        }
        area = "";
        for (Guide.Topic t : topics) {
            if (!t.area.equals(area)) out.append("\n---\n\n## ").append(t.area).append('\n');
            area = t.area;
            out.append("\n<a id=\"").append(t.id).append("\"></a>\n\n### ").append(t.title).append("\n\n").append(t.summary).append('\n');
            char before = 0;
            for (Guide.Block b : t.blocks) {
                write(b, before);
                before = b.kind;
            }
            quote = "";
            StringBuilder next = new StringBuilder();
            for (String id : t.next) for (Guide.Topic n : topics) if (n.id.equals(id)) next.append(next.length() == 0 ? "" : " · ").append(link(n));
            out.append("\n*Read next:* ").append(next).append('\n');
        }
        return out.toString();
    }

    private static String link(Guide.Topic t) {
        return "[" + t.title + "](#" + t.id + ")";
    }

    private void write(Guide.Block b, char before) {
        boolean first = b.kind != before;
        boolean wasQuote = !quote.isEmpty();
        quote = b.inside || b.kind == Guide.EXAMPLE || b.kind == Guide.TIP ? "> " : "";
        first |= wasQuote != !quote.isEmpty();
        // lines of one list or table stay together; everything else has an empty line before it
        boolean together = !first && (b.kind == Guide.STEP && b.number > 1 || b.kind == Guide.POINT || b.kind == Guide.WORD
                || b.kind == Guide.ADD || b.kind == Guide.FIND);
        if (!together) out.append(b.inside ? ">\n" : "\n");
        switch (b.kind) {
            case Guide.HEADING:
                line("#### " + Guide.plain(b.text));
                break;
            case Guide.STEP:
                line(b.number + ". " + marked(b.text));
                break;
            case Guide.POINT:
                line("- " + marked(b.text));
                break;
            case Guide.TIP:
                line("💡 " + marked(b.text));
                break;
            case Guide.EXAMPLE:
                line("**Example: " + Guide.plain(b.text) + "**");
                break;
            case Guide.ADD:
            case Guide.FIND:
                if (!together) head(b.kind == Guide.ADD ? "Type in quick add" : "Type in the search", b.kind == Guide.ADD ? "What you get" : "What it finds");
                line("| `" + b.text.replace("|", "\\|") + "` | " + cell(b.more) + " |");
                break;
            case Guide.WORD:
                if (!together) head(" ", " ");
                line("| **" + Guide.plain(b.text).replace("|", "\\|") + "** | " + cell(b.more) + " |");
                break;
            default:
                line(marked(b.text));
        }
    }

    private void head(String a, String b) {
        line("| " + a + " | " + b + " |");
        line("|---|---|");
    }

    private void line(String s) {
        out.append(quote).append(s).append('\n');
    }

    private static String cell(String s) {
        return marked(s).replace("|", "\\|");
    }

    /** The marks of the guide as Markdown: names from the app and *these words* are bold, `this` is what is typed. */
    private static String marked(String s) {
        StringBuilder b = new StringBuilder();
        boolean stars = false, code = false;
        for (char ch : s.toCharArray()) {
            if (ch == '`') code = !code;
            if (ch == '*' && !code) {
                stars = !stars;
                b.append("**");
            } else if (ch == '\u0002' || ch == '\u0003') {
                // a name inside bold words is bold already
                if (!stars) b.append("**");
            } else if ((ch == '<' || ch == '_' || ch == '[') && !code) b.append('\\').append(ch);
            else b.append(ch);
        }
        String t = b.toString();
        // not a list
        return t.matches("[-+] .*") ? "\\" + t : t;
    }
}
