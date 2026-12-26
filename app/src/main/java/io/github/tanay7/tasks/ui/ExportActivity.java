package io.github.tanay7.tasks.ui;

import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.net.Uri;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.print.PageRange;
import android.print.PrintAttributes;
import android.print.PrintDocumentAdapter;
import android.print.PrintDocumentInfo;
import android.print.PrintManager;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Csv;
import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.data.Repo;
import io.github.tanay7.tasks.data.TaskQuery;
import io.github.tanay7.tasks.system.AttachmentProvider;

/** Tasks, a note, the weekly review… as a PDF or a spreadsheet: to save, share or print, with a picture of the first page. */
public class ExportActivity extends BaseActivity {

    private static final String EXTRA_WHAT = "what", EXTRA_IDS = "ids", EXTRA_TITLE = "title", EXTRA_ID = "id", EXTRA_CSV = "csv";
    static final int SHOWN = 0, TASKS = 1, REVIEW = 2, NOTE = 3, NOTES = 4, HABITS = 5, GOALS = 6, THOUGHTS = 7;
    private static final int[] NAMES = {0, R.string.all_tasks, R.string.weekly_review, R.string.this_note, R.string.notes_and_lists, R.string.habits, R.string.goals, R.string.thoughts};
    private static final int REQ_SAVE = 1;

    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private LinearLayout list;
    private int what;
    private boolean csv, details = true, finished, busy;
    /** Counts the previews, so that a slow one can't replace a later one. */
    private int asked;
    private ImageView picture;
    private TextView about;

    /** Tasks in the order they are shown in. */
    static Intent tasks(Context c, String title, List<Model.Task> tasks) {
        long[] ids = new long[tasks.size()];
        for (int i = 0; i < ids.length; i++) ids[i] = tasks.get(i).id;
        return new Intent(c, ExportActivity.class).putExtra(EXTRA_WHAT, SHOWN).putExtra(EXTRA_IDS, ids).putExtra(EXTRA_TITLE, title);
    }

    /** @param id the note, or the first day of the week for the review */
    static Intent open(Context c, int what, long id, boolean csv) {
        return new Intent(c, ExportActivity.class).putExtra(EXTRA_WHAT, what).putExtra(EXTRA_ID, id).putExtra(EXTRA_CSV, csv);
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Intent i = getIntent();
        what = state != null ? state.getInt("what") : i.getIntExtra(EXTRA_WHAT, TASKS);
        csv = state != null ? state.getBoolean("csv") : i.getBooleanExtra(EXTRA_CSV, false);
        if (state != null) {
            details = state.getBoolean("details");
            finished = state.getBoolean("finished");
        }
        list = screen(getString(R.string.export_print));
        help("export");
        fill();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("what", what);
        out.putBoolean("csv", csv);
        out.putBoolean("details", details);
        out.putBoolean("finished", finished);
    }

    @Override
    protected void onDestroy() {
        io.shutdown();
        super.onDestroy();
    }

    private void fill() {
        // the week is a report to read, not a table
        if (what == REVIEW) csv = false;
        list.removeAllViews();
        int from = getIntent().getIntExtra(EXTRA_WHAT, TASKS);
        list.addView(Kit.label(this, getString(R.string.export_what)));
        FlowLayout chips = Kit.flow(this);
        for (int i = SHOWN; i <= THOUGHTS; i++) {
            if ((i == SHOWN || i == NOTE) && i != from) continue;
            final int k = i;
            String name = i == SHOWN ? getString(R.string.shown_n, getIntent().getLongArrayExtra(EXTRA_IDS).length) : getString(NAMES[i]);
            chips.addView(Kit.chip(this, name, what == i, v -> {
                what = k;
                fill();
            }));
        }
        list.addView(chips);

        list.addView(Kit.label(this, getString(R.string.export_as)));
        FlowLayout kinds = Kit.flow(this);
        kinds.addView(Kit.chip(this, getString(R.string.pdf), !csv, v -> as(false)));
        if (what != REVIEW) kinds.addView(Kit.chip(this, getString(R.string.spreadsheet), csv, v -> as(true)));
        list.addView(kinds);
        if (what == TASKS || what == SHOWN && !csv) {
            LinearLayout card = Kit.card(this);
            card.setPadding(Ui.dp(this, 14), Ui.dp(this, 4), Ui.dp(this, 14), Ui.dp(this, 4));
            if (what == TASKS) {
                card.addView(Kit.switchRow(this, getString(R.string.finished_too), null, finished, on -> {
                    finished = on;
                    preview();
                }));
            }
            if (!csv) {
                card.addView(Kit.switchRow(this, getString(R.string.with_details), null, details, on -> {
                    details = on;
                    preview();
                }));
            }
            LinearLayout.LayoutParams lp = Kit.lp(Kit.MATCH, Kit.WRAP);
            lp.topMargin = Ui.dp(this, 14);
            list.addView(card, lp);
        }

        LinearLayout buttons = Kit.row(this);
        buttons.setPadding(0, Ui.dp(this, 16), 0, Ui.dp(this, 12));
        buttons.addView(Kit.button(this, getString(R.string.save), 0, v -> save()), Kit.weight(1));
        buttons.addView(Kit.hspace(this, 10));
        buttons.addView(Kit.button(this, getString(R.string.share), 1, v -> share()), Kit.weight(1));
        if (!csv) {
            buttons.addView(Kit.hspace(this, 10));
            buttons.addView(Kit.button(this, getString(R.string.print), 1, v -> print()), Kit.weight(1));
        }
        list.addView(buttons);

        about = Kit.text(this, "", 13, R.color.text2);
        about.setGravity(android.view.Gravity.CENTER);
        list.addView(about, Kit.lp(Kit.MATCH, Kit.WRAP));
        picture = new ImageView(this);
        picture.setAdjustViewBounds(true);
        picture.setBackgroundResource(R.drawable.bg_card);
        int edge = Ui.dp(this, 1);
        picture.setPadding(edge, edge, edge, edge);
        picture.setContentDescription(getString(R.string.first_page));
        picture.setVisibility(View.GONE);
        LinearLayout.LayoutParams lp = Kit.lp(Kit.WRAP, Kit.WRAP);
        lp.gravity = android.view.Gravity.CENTER_HORIZONTAL;
        lp.topMargin = Ui.dp(this, 10);
        list.addView(picture, lp);
        picture.setMaxWidth(Ui.dp(this, 460));
        preview();
    }

    private void as(boolean table) {
        csv = table;
        fill();
    }

    // ---------------------------------------------------------------- what is in it

    private List<Model.Task> tasks() {
        List<Model.Task> out = new ArrayList<>();
        if (what == SHOWN) {
            for (long id : getIntent().getLongArrayExtra(EXTRA_IDS)) {
                Model.Task t = repo.task(id);
                if (t != null && t.deleted == 0) out.add(t);
            }
            return out;
        }
        for (Model.Task t : repo.tasks()) if (finished || !Model.isClosed(repo.kind(t.statusId))) out.add(t);
        out.sort(TaskQuery.comparator(TaskQuery.SORT_DUE, null, null));
        return out;
    }

    private List<Model.Note> notes() {
        if (what != NOTE) return repo.notes().all();
        Model.Note n = repo.notes().get(getIntent().getLongExtra(EXTRA_ID, 0));
        return n == null ? Collections.emptyList() : Collections.singletonList(n);
    }

    private String title() {
        String t = what == SHOWN ? getIntent().getStringExtra(EXTRA_TITLE) : null;
        if (what == NOTE && !notes().isEmpty()) return Report.name(this, notes().get(0));
        return t != null && !t.isEmpty() ? t : getString(what == SHOWN || what == TASKS ? R.string.tab_tasks : NAMES[what]);
    }

    private Report report() {
        switch (what) {
            case REVIEW: {
                long day = getIntent().getIntExtra(EXTRA_WHAT, 0) == REVIEW ? getIntent().getLongExtra(EXTRA_ID, 0) : 0;
                return Report.review(this, repo, day > 0 ? LocalDate.ofEpochDay(day) : ReviewActivity.reviewed(this));
            }
            case NOTE:
            case NOTES: return Report.notes(this, title(), notes());
            case HABITS: return Report.habits(this, repo);
            case GOALS: return Report.goals(this, repo);
            case THOUGHTS: return Report.thoughts(this, repo.notes().thoughts());
            default: return Report.tasks(this, repo, title(), tasks(), what == SHOWN, details);
        }
    }

    interface Writer { void to(OutputStream out) throws IOException; }

    /** Collects it now; the writer can run on any thread. */
    private Writer writer() {
        if (!csv) {
            Report r = report();
            int[] size = Paper.size();
            return out -> Pdf.write(r, size[0], size[1], out);
        }
        switch (what) {
            case NOTE:
            case NOTES: {
                List<Model.Note> notes = notes();
                return out -> Csv.notes(notes, out, header(R.array.csv_notes));
            }
            case HABITS: return out -> Csv.habits(repo.habits().all(), out, header(R.array.csv_habits));
            case THOUGHTS: {
                List<Model.Note> thoughts = repo.notes().thoughts();
                return out -> Csv.thoughts(thoughts, out, header(R.array.csv_thoughts));
            }
            case GOALS: return out -> Csv.goals(repo.goals().all(), out, header(R.array.csv_goals));
            default: {
                List<Model.Task> tasks = tasks();
                return out -> Csv.tasks(repo, tasks, out, header(R.array.csv_header), Ui.priorities(this));
            }
        }
    }

    private String[] header(int id) {
        return getResources().getStringArray(id);
    }

    /** "Shopping-2026-12-25.pdf": only what every file system takes. */
    String fileName() {
        String s = title().replaceAll("[^\\p{L}\\p{N}]+", "-").replaceAll("^-+|-+$", "");
        if (s.length() > 40) s = s.substring(0, 40);
        return (s.isEmpty() ? "tasks" : s) + "-" + Ui.today() + (csv ? ".csv" : ".pdf");
    }

    private String mime() {
        return csv ? "text/csv" : "application/pdf";
    }

    // ---------------------------------------------------------------- the preview

    private void preview() {
        final int mine = ++asked;
        if (csv) {
            int n = what == TASKS || what == SHOWN ? tasks().size() : what == HABITS ? repo.habits().all().size() : what == GOALS ? repo.goals().all().size()
                    : what == THOUGHTS ? repo.notes().thoughts().size() : notes().size();
            about.setText(getString(R.string.table_about, n));
            picture.setVisibility(View.GONE);
            return;
        }
        Report r = report();
        int[] size = Paper.size();
        float scale = Math.min(3, Math.max(1.5f, getResources().getDisplayMetrics().density * 0.9f));
        io.execute(() -> {
            Bitmap page = Bitmap.createBitmap((int) (size[0] * scale), (int) (size[1] * scale), Bitmap.Config.ARGB_8888);
            page.eraseColor(0xFFFFFFFF);
            int pages = r.draw(new Paper.Pages() {
                @Override
                public Canvas start(int number) {
                    if (number > 1) return null;
                    Canvas c = new Canvas(page);
                    c.scale(scale, scale);
                    return c;
                }

                @Override
                public void end(int number) {}
            }, size[0], size[1]);
            main.post(() -> {
                if (mine != asked || isDestroyed()) return;
                picture.setImageBitmap(page);
                picture.setVisibility(View.VISIBLE);
                about.setText(getResources().getQuantityString(R.plurals.n_pages, pages, pages));
            });
        });
    }

    // ---------------------------------------------------------------- saving, sharing, printing

    private void save() {
        try {
            startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(mime())
                    .putExtra(Intent.EXTRA_TITLE, fileName()), REQ_SAVE);
        } catch (ActivityNotFoundException e) {
            Ui.toast(this, getString(R.string.no_app_for_it));
        }
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != REQ_SAVE || result != RESULT_OK || data == null || data.getData() == null) return;
        work(writer(), data.getData(), null);
    }

    /** Writes it in the background, to an address or a file, then says so or shares the file. */
    private void work(Writer w, Uri to, File file) {
        if (busy) return;
        busy = true;
        io.execute(() -> {
            String error = null;
            try (OutputStream out = file != null ? new FileOutputStream(file) : getContentResolver().openOutputStream(to, "wt")) {
                if (out == null) throw new IOException(getString(R.string.cannot_open_file));
                w.to(out);
            } catch (Exception e) {
                error = e.getMessage() != null ? e.getMessage() : e.toString();
            }
            final String problem = error;
            main.post(() -> {
                busy = false;
                if (isDestroyed()) return;
                if (problem != null) Ui.toast(this, getString(R.string.export_failed, problem));
                else if (file == null) Ui.toast(this, getString(R.string.export_saved));
                else send(file);
            });
        });
    }

    private void share() {
        AttachmentProvider.cleanupExports(this, 3600_000L);
        work(writer(), null, AttachmentProvider.newExport(this, fileName()));
    }

    private void send(File f) {
        Uri uri = AttachmentProvider.exportUri(f);
        Intent send = new Intent(Intent.ACTION_SEND).setType(mime()).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        send.setClipData(ClipData.newRawUri(f.getName(), uri));
        startActivity(Intent.createChooser(send, getString(R.string.share)));
    }

    private void print() {
        PrintManager printer = getSystemService(PrintManager.class);
        if (printer == null) {
            Ui.toast(this, getString(R.string.no_app_for_it));
            return;
        }
        int[] size = Paper.size();
        printer.print(fileName(), new Printer(report(), fileName()), new PrintAttributes.Builder()
                .setMediaSize(size[0] == 612 ? PrintAttributes.MediaSize.NA_LETTER : PrintAttributes.MediaSize.ISO_A4).build());
    }

    /** Lays the report out anew for whatever paper is chosen in Android's print screen. */
    static final class Printer extends PrintDocumentAdapter {

        private final Report report;
        private final String name;
        private final ExecutorService io = Executors.newSingleThreadExecutor();
        private int width = 595, height = 842;

        Printer(Report report, String name) {
            this.report = report;
            this.name = name;
        }

        @Override
        public void onLayout(PrintAttributes old, PrintAttributes now, CancellationSignal cancel, LayoutResultCallback result, Bundle extras) {
            PrintAttributes.MediaSize m = now.getMediaSize();
            if (m != null) {
                width = m.getWidthMils() * 72 / 1000;
                height = m.getHeightMils() * 72 / 1000;
            }
            final int w = width, h = height;
            io.execute(() -> {
                if (cancel.isCanceled()) {
                    result.onLayoutCancelled();
                    return;
                }
                try {
                    int pages = report.draw(Pdf.COUNT, w, h);
                    result.onLayoutFinished(new PrintDocumentInfo.Builder(name).setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                            .setPageCount(pages).build(), !now.equals(old));
                } catch (RuntimeException e) {
                    result.onLayoutFailed(e.getMessage());
                }
            });
        }

        @Override
        public void onWrite(PageRange[] pages, ParcelFileDescriptor to, CancellationSignal cancel, WriteResultCallback result) {
            final int w = width, h = height;
            io.execute(() -> {
                if (cancel.isCanceled()) {
                    result.onWriteCancelled();
                    return;
                }
                try (OutputStream out = new FileOutputStream(to.getFileDescriptor())) {
                    Pdf.write(report, w, h, out);
                    result.onWriteFinished(new PageRange[]{PageRange.ALL_PAGES});
                } catch (IOException | RuntimeException e) {
                    result.onWriteFailed(e.getMessage());
                }
            });
        }

        @Override
        public void onFinish() {
            io.shutdown();
        }
    }
}
