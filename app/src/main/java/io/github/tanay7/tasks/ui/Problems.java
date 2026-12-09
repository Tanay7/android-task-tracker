package io.github.tanay7.tasks.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.text.format.DateUtils;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.system.ProblemReports;

/** Offers the newest problem report after the app closed unexpectedly, and lists them all (Settings → About). */
final class Problems {

    private Problems() {}

    /** After a crash: says so once, with the report to share. */
    static void offer(Activity a) {
        ProblemReports.Report r = ProblemReports.unseen(a);
        if (r == null) return;
        ProblemReports.markSeen(a, r);
        BaseActivity.show(new AlertDialog.Builder(a).setTitle(R.string.problem_title)
                .setMessage(a.getString(R.string.problem_msg, r.title))
                .setPositiveButton(R.string.problem_view, (d, w) -> show(a, r))
                .setNegativeButton(R.string.attachment_close, null));
    }

    static void list(Activity a) {
        List<ProblemReports.Report> all = ProblemReports.list(a);
        if (all.isEmpty()) {
            Ui.toast(a, a.getString(R.string.problem_none));
            return;
        }
        String[] items = new String[all.size()];
        for (int i = 0; i < items.length; i++) {
            items[i] = all.get(i).title + "\n" + DateUtils.formatDateTime(a, all.get(i).time,
                    DateUtils.FORMAT_SHOW_DATE | DateUtils.FORMAT_SHOW_TIME | DateUtils.FORMAT_ABBREV_ALL);
        }
        BaseActivity.show(new AlertDialog.Builder(a).setTitle(R.string.problem_reports)
                .setItems(items, (d, w) -> show(a, all.get(w)))
                .setNeutralButton(R.string.problem_delete_all, (d, w) -> {
                    ProblemReports.deleteAll(a);
                    a.recreate();
                })
                .setNegativeButton(R.string.attachment_close, null));
    }

    static void show(Activity a, ProblemReports.Report r) {
        String text = r.text();
        TextView body = Kit.text(a, text, 12, R.color.text);
        body.setTypeface(android.graphics.Typeface.MONOSPACE);
        body.setTextIsSelectable(true);
        int p = Ui.dp(a, 20);
        body.setPadding(p, Ui.dp(a, 8), p, 0);
        ScrollView scroll = new ScrollView(a);
        scroll.addView(body);
        BaseActivity.show(new AlertDialog.Builder(a).setTitle(R.string.problem_report).setView(scroll)
                .setPositiveButton(R.string.share, (d, w) -> a.startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND)
                        .setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, r.title).putExtra(Intent.EXTRA_TEXT, text),
                        a.getString(R.string.share))))
                .setNeutralButton(R.string.problem_copy, (d, w) -> {
                    ClipboardManager cm = a.getSystemService(ClipboardManager.class);
                    if (cm != null) cm.setPrimaryClip(ClipData.newPlainText(r.title, text));
                })
                .setNegativeButton(R.string.attachment_close, null));
    }
}
