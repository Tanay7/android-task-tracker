package io.github.tanay7.tasks.ui;

import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Fields;
import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.data.Repo;

/** Fields of one's own on tasks: a cost, a phone number, a link, a number or text. */
final class FieldViews {

    private FieldViews() {}

    static final int[] KINDS = {R.string.field_text, R.string.field_number, R.string.field_money, R.string.field_phone, R.string.field_link};
    static final int[] ICONS = {R.drawable.ic_font, R.drawable.ic_table, R.drawable.ic_money, R.drawable.ic_phone, R.drawable.ic_link};

    static int icon(Model.Field f) {
        return ICONS[Math.max(0, Math.min(f.kind, ICONS.length - 1))];
    }

    static String show(Context c, Model.Field f, String value) {
        if (f.kind != Model.Field.MONEY) return value;
        double n = Fields.number(value);
        return Double.isNaN(n) ? value : Ui.money(c, n);
    }

    /** The value of a field; numbers get the number keyboard. */
    static void value(Context c, Model.Field f, String current, Pickers.TextCallback cb) {
        AlertDialog d = Pickers.text(c, f.name, current, 0, false, cb);
        EditText e = field(d.getWindow().getDecorView());
        if (e == null) return;
        switch (f.kind) {
            case Model.Field.NUMBER:
            case Model.Field.MONEY:
                e.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL | InputType.TYPE_NUMBER_FLAG_SIGNED);
                break;
            case Model.Field.PHONE: e.setInputType(InputType.TYPE_CLASS_PHONE); break;
            case Model.Field.LINK: e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI); break;
            default: break;
        }
        e.setSelection(e.length());
    }

    private static EditText field(android.view.View v) {
        if (v instanceof EditText) return (EditText) v;
        if (v instanceof android.view.ViewGroup) {
            for (int i = 0; i < ((android.view.ViewGroup) v).getChildCount(); i++) {
                EditText e = field(((android.view.ViewGroup) v).getChildAt(i));
                if (e != null) return e;
            }
        }
        return null;
    }

    /** Calls the number (the phone app opens with it) or opens the link. */
    static void use(Context c, Model.Field f, String value) {
        Uri u = f.kind == Model.Field.PHONE ? Uri.fromParts("tel", value, null)
                : Uri.parse(value.matches("(?i)[a-z][a-z0-9+.-]*:.*") ? value : "https://" + value);
        String scheme = u.getScheme() == null ? "" : u.getScheme().toLowerCase(java.util.Locale.ROOT);
        // only what leads out of the app
        if (scheme.equals("file") || scheme.equals("content") || scheme.equals("javascript") || scheme.equals("intent")) {
            Ui.toast(c, c.getString(R.string.no_app_for_it));
            return;
        }
        try {
            c.startActivity(new Intent(f.kind == Model.Field.PHONE ? Intent.ACTION_DIAL : Intent.ACTION_VIEW, u));
        } catch (ActivityNotFoundException e) {
            Ui.toast(c, c.getString(R.string.no_app_for_it));
        }
    }

    static void edit(Context c, Repo repo, Model.Field existing, Runnable done) {
        Model.Field f = new Model.Field();
        if (existing != null) {
            f.id = existing.id;
            f.name = existing.name;
            f.kind = existing.kind;
        }
        LinearLayout box = Kit.column(c);
        box.setPadding(Ui.dp(c, 20), Ui.dp(c, 8), Ui.dp(c, 20), 0);
        EditText name = Kit.field(c);
        name.setHint(R.string.field_hint);
        name.setSingleLine(true);
        name.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        name.setText(f.name);
        box.addView(name);
        box.addView(Kit.label(c, c.getString(R.string.field_kind)));
        FlowLayout kinds = Kit.flow(c);
        Runnable[] fill = new Runnable[1];
        fill[0] = () -> {
            kinds.removeAllViews();
            for (int i = 0; i < KINDS.length; i++) {
                final int k = i;
                kinds.addView(Kit.chip(c, c.getString(KINDS[i]), f.kind == i, v -> {
                    f.kind = k;
                    fill[0].run();
                }));
            }
        };
        fill[0].run();
        box.addView(kinds);
        BaseActivity.show(new AlertDialog.Builder(c).setTitle(existing == null ? R.string.new_field : R.string.edit_field).setView(box)
                .setPositiveButton(R.string.save, (d, w) -> {
                    f.name = name.getText().toString().trim();
                    if (f.name.isEmpty()) return;
                    repo.saveField(f);
                    if (done != null) done.run();
                })
                .setNegativeButton(android.R.string.cancel, null));
        if (existing == null) name.requestFocus();
    }
}
