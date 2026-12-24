package io.github.tanay7.tasks.ui;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.github.tanay7.tasks.R;

/** Links in notes, opened in the browser or their own app (this app itself never goes online). */
final class Links {

    private static final Pattern LINK = Pattern.compile("https?://[^\\s<>\"]+", Pattern.CASE_INSENSITIVE);
    private static final int MAX = 5;

    private Links() {}

    /** The first few different links in a text. */
    static List<String> in(String text) {
        Set<String> out = new LinkedHashSet<>();
        Matcher m = LINK.matcher(text);
        while (out.size() < MAX && m.find()) out.add(m.group().replaceFirst("[.,;:!?)\\]]+$", ""));
        return new ArrayList<>(out);
    }

    static String host(String link) {
        String h = Uri.parse(link).getHost();
        return h == null ? link : h.replaceFirst("^www\\.", "");
    }

    static void open(BaseActivity a, String link) {
        try {
            a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(link)));
        } catch (ActivityNotFoundException e) {
            Ui.toast(a, a.getString(R.string.no_app_to_open));
        }
    }
}
