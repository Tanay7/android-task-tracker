package io.github.tanay7.tasks.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.text.TextUtils;
import android.text.format.Formatter;
import android.util.LruCache;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Attachments;
import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.system.AttachmentProvider;

/** The photos, drawings and files of a task or a note: small pictures of them, and all that can be done with them. */
final class AttachmentBox {

    interface Owner {
        /** Saves a new attachment at once; false while its task or note isn't saved itself. */
        boolean keep(Model.Attachment a);
    }

    private static final int REQ_CAMERA = 42, REQ_PHOTOS = 43, REQ_FILES = 44, REQ_DRAWING = 45;
    /** Copies files in, one at a time; small pictures are made on their own thread. */
    private static final ExecutorService IMPORT = Executors.newSingleThreadExecutor(), THUMBS = Executors.newSingleThreadExecutor();
    private static final LruCache<String, Bitmap> THUMB_CACHE = new LruCache<String, Bitmap>(16 * 1024 * 1024) {
        @Override
        protected int sizeOf(String key, Bitmap b) {
            return b.getAllocationByteCount();
        }
    };

    private final BaseActivity c;
    private final LinearLayout box;
    private final List<Model.Attachment> list;
    private final Owner owner;
    /** The photo the camera app is taking (its file name in the cache). */
    String capture;
    private int importing;
    private boolean discarded;

    /** {@code list} is the owner's: what is added or removed here is in it. */
    AttachmentBox(BaseActivity c, LinearLayout box, List<Model.Attachment> list, Owner owner) {
        this.c = c;
        this.box = box;
        this.list = list;
        this.owner = owner;
    }

    /** A file is still being copied in. */
    boolean busy() {
        return importing > 0;
    }

    /** Deletes the files picked for something new that isn't kept. */
    void discard() {
        discarded = true;
        for (Model.Attachment a : list) if (a.id == 0) //noinspection ResultOfMethodCallIgnored
            Attachments.file(c, a.file).delete();
    }

    void fill() {
        box.removeAllViews();
        if (list.isEmpty() && importing == 0) {
            TextView hint = Kit.text(c, c.getString(R.string.attachments_empty), 13, R.color.text3);
            hint.setPadding(Ui.dp(c, 4), 0, Ui.dp(c, 4), Ui.dp(c, 10));
            box.addView(hint);
        }
        FlowLayout grid = Kit.flow(c);
        int size = Ui.dp(c, 96);
        for (Model.Attachment a : list) grid.addView(tile(a, size));
        for (int i = 0; i < importing; i++) {
            FrameLayout busy = tileFrame(c, size);
            TextView adding = Kit.text(c, c.getString(R.string.attaching), 13, R.color.text2);
            adding.setTextAlignment(View.TEXT_ALIGNMENT_GRAVITY);
            adding.setGravity(Gravity.CENTER);
            busy.addView(adding, new FrameLayout.LayoutParams(Kit.MATCH, Kit.MATCH));
            grid.addView(busy);
        }
        FrameLayout add = tileFrame(c, size);
        LinearLayout inner = Kit.column(c);
        inner.setGravity(Gravity.CENTER);
        inner.addView(Kit.vector(c, R.drawable.ic_attach, c.getColor(R.color.primary), 26));
        TextView label = Kit.bold(c, c.getString(R.string.add_attachment), 13, R.color.primary);
        label.setGravity(Gravity.CENTER);
        label.setPadding(0, Ui.dp(c, 6), 0, 0);
        inner.addView(label);
        add.addView(inner, new FrameLayout.LayoutParams(Kit.MATCH, Kit.MATCH));
        add.setContentDescription(c.getString(R.string.add_attachment));
        add.setOnClickListener(v -> chooseSource());
        grid.addView(add);
        box.addView(grid, Kit.lp(Kit.MATCH, Kit.WRAP));
    }

    /** A rounded, tappable square. */
    static FrameLayout tileFrame(Context c, int size) {
        FrameLayout f = new FrameLayout(c);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(c.getColor(R.color.surface2));
        bg.setCornerRadius(Ui.dp(c, 12));
        f.setBackground(bg);
        GradientDrawable mask = new GradientDrawable();
        mask.setColor(Color.WHITE);
        mask.setCornerRadius(Ui.dp(c, 12));
        f.setForeground(new RippleDrawable(ColorStateList.valueOf(c.getColor(R.color.ripple)), null, mask));
        f.setClipToOutline(true);
        f.setLayoutParams(new android.view.ViewGroup.LayoutParams(size, size));
        return f;
    }

    private View tile(final Model.Attachment a, int size) {
        FrameLayout f = tileFrame(c, size);
        f.setContentDescription(a.name);
        if (a.isImage()) {
            ImageView iv = new ImageView(c);
            iv.setScaleType(ImageView.ScaleType.CENTER);
            iv.setImageResource(R.drawable.ic_image);
            iv.setImageTintList(ColorStateList.valueOf(c.getColor(R.color.text3)));
            iv.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            f.addView(iv, new FrameLayout.LayoutParams(Kit.MATCH, Kit.MATCH));
            loadThumb(iv, a, size);
            f.setOnClickListener(v -> view(a));
        } else {
            LinearLayout col = Kit.column(c);
            col.setGravity(Gravity.CENTER_HORIZONTAL);
            col.setPadding(Ui.dp(c, 8), Ui.dp(c, 12), Ui.dp(c, 8), Ui.dp(c, 8));
            col.addView(Kit.vector(c, R.drawable.ic_file, c.getColor(R.color.info), 28));
            TextView name = Kit.text(c, a.name, 12, R.color.text);
            name.setGravity(Gravity.CENTER);
            name.setMaxLines(2);
            name.setEllipsize(TextUtils.TruncateAt.MIDDLE);
            name.setPadding(0, Ui.dp(c, 6), 0, 0);
            col.addView(name);
            TextView sz = Kit.text(c, Formatter.formatShortFileSize(c, a.size), 11, R.color.text3);
            sz.setGravity(Gravity.CENTER);
            col.addView(sz);
            f.addView(col, new FrameLayout.LayoutParams(Kit.MATCH, Kit.MATCH));
            f.setOnClickListener(v -> open(a, false));
        }
        f.setOnLongClickListener(v -> {
            menu(a);
            return true;
        });
        return f;
    }

    void draw() {
        c.startActivityForResult(new Intent(c, DrawActivity.class), REQ_DRAWING);
    }

    /** Shows a small picture of the photo once it is made. */
    static void loadThumb(final ImageView iv, final Model.Attachment a, final int px) {
        final String key = a.file + "@" + px;
        Bitmap cached = THUMB_CACHE.get(key);
        if (cached != null) {
            showThumb(iv, cached);
            return;
        }
        iv.setTag(key);
        final Context app = iv.getContext().getApplicationContext();
        final Handler ui = new Handler(Looper.getMainLooper());
        THUMBS.execute(() -> {
            Bitmap b = Attachments.thumbnail(app, a, px);
            if (b == null) return;
            THUMB_CACHE.put(key, b);
            ui.post(() -> {
                if (key.equals(iv.getTag())) showThumb(iv, b);
            });
        });
    }

    private static void showThumb(ImageView iv, Bitmap b) {
        iv.setImageTintList(null);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setImageBitmap(b);
    }

    private void chooseSource() {
        String[] items = {c.getString(R.string.take_photo), c.getString(R.string.choose_photos), c.getString(R.string.choose_files),
                c.getString(R.string.draw)};
        BaseActivity.show(new AlertDialog.Builder(c).setTitle(R.string.attach_what).setItems(items, (d, which) -> {
            if (which == 0) takePhoto();
            else if (which == 1) {
                c.startActivityForResult(new Intent(MediaStore.ACTION_PICK_IMAGES).putExtra(MediaStore.EXTRA_PICK_IMAGES_MAX, 20), REQ_PHOTOS);
            } else if (which == 3) {
                draw();
            } else {
                c.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                        .setType("*/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true), REQ_FILES);
            }
        }).setNegativeButton(android.R.string.cancel, null));
    }

    private void takePhoto() {
        File f = AttachmentProvider.newCapture(c);
        capture = f.getName();
        Uri out = AttachmentProvider.captureUri(f);
        Intent i = new Intent(MediaStore.ACTION_IMAGE_CAPTURE).putExtra(MediaStore.EXTRA_OUTPUT, out)
                .addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
        i.setClipData(ClipData.newRawUri("", out));
        c.startActivityForResult(i, REQ_CAMERA);
    }

    /** The activity passes on what comes back; false when it wasn't meant for this. */
    boolean onResult(int requestCode, int resultCode, Intent data) {
        if (requestCode < REQ_CAMERA || requestCode > REQ_DRAWING) return false;
        boolean ok = resultCode == Activity.RESULT_OK;
        if (requestCode == REQ_CAMERA) {
            File photo = AttachmentProvider.capture(c, capture);
            capture = null;
            if (photo == null) return true;
            if (ok && photo.length() > 0) attach(Collections.singletonList(null), photo, stamped("Photo "));
            else //noinspection ResultOfMethodCallIgnored
                photo.delete();
        } else if (requestCode == REQ_DRAWING) {
            File drawing = ok && data != null ? DrawActivity.result(c, data) : null;
            if (drawing != null) attach(Collections.singletonList(null), drawing, stamped("Drawing "));
        } else if (ok && data != null) {
            List<Uri> uris = new ArrayList<>();
            ClipData clip = data.getClipData();
            if (clip != null) for (int i = 0; i < clip.getItemCount(); i++) {
                if (clip.getItemAt(i).getUri() != null) uris.add(clip.getItemAt(i).getUri());
            }
            if (uris.isEmpty() && data.getData() != null) uris.add(data.getData());
            if (!uris.isEmpty()) attach(uris, null, null);
        }
        return true;
    }

    private static String stamped(String what) {
        return what + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH.mm.ss")) + ".jpg";
    }

    /** Copies picked files (or the photo just taken) into the app on a background thread. */
    private void attach(List<Uri> uris, File photo, String photoName) {
        importing += uris.size();
        fill();
        final Context app = c.getApplicationContext();
        final Handler ui = new Handler(Looper.getMainLooper());
        IMPORT.execute(() -> {
            for (Uri uri : uris) {
                String name = uri != null ? Attachments.displayName(app, uri) : photoName;
                Model.Attachment a = null;
                String problem = null;
                try {
                    a = uri != null ? Attachments.importUri(app, uri) : Attachments.importFile(app, photo, photoName, "image/jpeg");
                } catch (Attachments.TooLarge e) {
                    problem = app.getString(R.string.attachment_too_large, name != null ? name : "?",
                            Formatter.formatShortFileSize(app, Attachments.MAX_FILE));
                } catch (IOException | RuntimeException e) {
                    problem = app.getString(R.string.attachment_failed, name != null ? name : "?");
                }
                final Model.Attachment done = a;
                final String why = problem;
                ui.post(() -> attached(done, why));
            }
            if (photo != null) //noinspection ResultOfMethodCallIgnored
                photo.delete();
        });
    }

    private void attached(Model.Attachment a, String problem) {
        importing = Math.max(0, importing - 1);
        if (problem != null) Ui.toast(c.getApplicationContext(), problem);
        if (a != null) {
            boolean open = !c.isDestroyed() && !discarded;
            if (!owner.keep(a) && !open) {
                //noinspection ResultOfMethodCallIgnored
                Attachments.file(c, a.file).delete();
                return;
            }
            if (open) list.add(a);
        }
        if (!c.isDestroyed()) fill();
    }

    /** Shows a photo on its own, with what can be done with it. */
    private void view(final Model.Attachment a) {
        final Dialog d = new Dialog(c, android.R.style.Theme_DeviceDefault_NoActionBar);
        FrameLayout root = new FrameLayout(c);
        root.setBackgroundColor(Color.BLACK);
        ImageView iv = new ImageView(c);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iv.setContentDescription(a.name);
        root.addView(iv, new FrameLayout.LayoutParams(Kit.MATCH, Kit.MATCH));
        int side = Math.min(c.getResources().getDisplayMetrics().widthPixels, c.getResources().getDisplayMetrics().heightPixels);
        final Handler ui = new Handler(Looper.getMainLooper());
        final Context app = c.getApplicationContext();
        THUMBS.execute(() -> {
            Bitmap b = Attachments.thumbnail(app, a, side);
            ui.post(() -> {
                if (b != null) {
                    iv.setImageBitmap(b);
                } else if (d.isShowing()) {
                    // a picture Android can't show (or a missing file): another app may
                    d.dismiss();
                    if (Attachments.file(app, a.file) != null && Attachments.file(app, a.file).isFile()) open(a, false);
                    else Ui.toast(app, app.getString(R.string.attachment_missing));
                }
            });
        });

        LinearLayout top = Kit.row(c);
        top.setBackgroundColor(0x66000000);
        top.setPadding(Ui.dp(c, 4), Ui.dp(c, 4), Ui.dp(c, 16), Ui.dp(c, 4));
        ImageButton close = Kit.iconButton(c, R.drawable.ic_close, R.string.attachment_close, v -> d.dismiss());
        close.setImageTintList(ColorStateList.valueOf(Color.WHITE));
        top.addView(close);
        TextView name = Kit.white(c, a.name, 15, true, 1f);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        top.addView(name, Kit.weight(1));
        root.addView(top, new FrameLayout.LayoutParams(Kit.MATCH, Kit.WRAP, Gravity.TOP));

        LinearLayout bar = Kit.row(c);
        bar.setBackgroundColor(0x66000000);
        bar.setGravity(Gravity.CENTER);
        bar.setPadding(Ui.dp(c, 8), Ui.dp(c, 8), Ui.dp(c, 8), Ui.dp(c, 8));
        bar.addView(viewerButton(R.drawable.ic_forward, R.string.attachment_open, () -> open(a, true)), Kit.weight(1));
        bar.addView(viewerButton(R.drawable.ic_share, R.string.attachment_share, () -> share(a)), Kit.weight(1));
        bar.addView(viewerButton(R.drawable.ic_delete, R.string.attachment_remove, () -> remove(a, d)), Kit.weight(1));
        root.addView(bar, new FrameLayout.LayoutParams(Kit.MATCH, Kit.WRAP, Gravity.BOTTOM));

        root.setOnApplyWindowInsetsListener((v, in) -> {
            android.graphics.Insets bars = in.getInsets(android.view.WindowInsets.Type.systemBars()
                    | android.view.WindowInsets.Type.displayCutout());
            top.setPadding(Ui.dp(c, 4) + bars.left, Ui.dp(c, 4) + bars.top, Ui.dp(c, 16) + bars.right, Ui.dp(c, 4));
            bar.setPadding(Ui.dp(c, 8) + bars.left, Ui.dp(c, 8), Ui.dp(c, 8) + bars.right, Ui.dp(c, 8) + bars.bottom);
            return in;
        });
        d.setContentView(root);
        if (d.getWindow() != null) {
            d.getWindow().setLayout(Kit.MATCH, Kit.MATCH);
            d.getWindow().setDecorFitsSystemWindows(false);
        }
        d.show();
        Typo.apply(root);
    }

    private View viewerButton(int icon, int label, Runnable action) {
        LinearLayout b = Kit.column(c);
        b.setGravity(Gravity.CENTER);
        b.setMinimumHeight(Ui.dp(c, 56));
        b.setBackgroundResource(R.drawable.bg_drawer_item);
        b.addView(Kit.vector(c, icon, Color.WHITE, 22));
        TextView t = Kit.white(c, c.getString(label), 12, false, 0.9f);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        t.setPadding(0, Ui.dp(c, 4), 0, 0);
        b.addView(t);
        b.setContentDescription(c.getString(label));
        b.setOnClickListener(v -> action.run());
        return b;
    }

    private void menu(final Model.Attachment a) {
        String[] items = {c.getString(R.string.attachment_open), c.getString(R.string.attachment_share), c.getString(R.string.attachment_remove)};
        BaseActivity.show(new AlertDialog.Builder(c).setTitle(a.name).setItems(items, (d, which) -> {
            if (which == 0) open(a, true);
            else if (which == 1) share(a);
            else remove(a, null);
        }));
    }

    /** Opens an attachment in another app (always asking which with {@code choose}). */
    private void open(Model.Attachment a, boolean choose) {
        Uri uri = AttachmentProvider.uri(a);
        Intent view = new Intent(Intent.ACTION_VIEW).setDataAndType(uri, a.mime.isEmpty() ? "*/*" : a.mime)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        view.setClipData(ClipData.newRawUri(a.name, uri));
        c.startActivity(choose ? Intent.createChooser(view, a.name) : view);
    }

    private void share(Model.Attachment a) {
        share(c, a);
    }

    static void share(BaseActivity c, Model.Attachment a) {
        Uri uri = AttachmentProvider.uri(a);
        Intent send = new Intent(Intent.ACTION_SEND).setType(a.mime.isEmpty() ? "application/octet-stream" : a.mime)
                .putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        send.setClipData(ClipData.newRawUri(a.name, uri));
        c.startActivity(Intent.createChooser(send, c.getString(R.string.share)));
    }

    private void remove(final Model.Attachment a, final Dialog viewer) {
        Ui.confirm(c, c.getString(R.string.remove_attachment_q, a.name), c.getString(R.string.remove_attachment_msg),
                c.getString(R.string.attachment_remove), () -> {
                    if (a.id > 0) c.repo.deleteAttachment(a);
                    else Attachments.file(c, a.file).delete();
                    list.remove(a);
                    if (viewer != null) viewer.dismiss();
                    fill();
                });
    }

    /** Waits until files being attached and small pictures being made are done (for tests). */
    static void waitForFiles() throws Exception {
        IMPORT.submit(() -> { }).get();
        THUMBS.submit(() -> { }).get();
    }
}
