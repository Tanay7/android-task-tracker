package io.github.tanay7.tasks.ui;

import android.content.Context;
import android.graphics.Typeface;
import android.os.Build;
import android.util.AttributeSet;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AutoCompleteTextView;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CheckedTextView;
import android.widget.EditText;
import android.widget.RadioButton;
import android.widget.Switch;
import android.widget.TextView;

import java.util.HashMap;
import java.util.Map;

import io.github.tanay7.tasks.R;

/** The app font: bundled fonts (Calibri-compatible Carlito, Inter, Poppins, Lato) or system families. */
final class Typo {

    static final String[] KEYS = {"system", "carlito", "inter", "poppins", "lato", "light", "condensed",
            "serif", "mono", "casual", "cursive"};
    static final int[] NAMES = {R.string.font_system, R.string.font_calibri, R.string.font_inter,
            R.string.font_poppins, R.string.font_lato, R.string.font_light, R.string.font_condensed,
            R.string.font_serif, R.string.font_mono, R.string.font_casual, R.string.font_cursive};

    private static final Map<String, Typeface[]> CACHE = new HashMap<>();
    private static Typeface regular = Typeface.DEFAULT;
    private static Typeface medium = Typeface.create("sans-serif-medium", Typeface.NORMAL);

    private Typo() {}

    static Typeface regular() { return regular; }
    static Typeface medium() { return medium; }

    static void load(Context c, String key) {
        Typeface[] pair = faces(c, key);
        regular = pair[0];
        medium = pair[1];
    }

    /** {regular, medium} for a font key. */
    static Typeface[] faces(Context c, String key) {
        Typeface[] cached = CACHE.get(key);
        if (cached != null) return cached;
        Typeface[] pair;
        try {
            switch (key) {
                case "carlito": pair = assets(c, "carlito_regular.ttf", "carlito_bold.ttf"); break;
                case "inter": pair = assets(c, "inter_regular.ttf", "inter_semibold.ttf"); break;
                case "poppins": pair = assets(c, "poppins_regular.ttf", "poppins_semibold.ttf"); break;
                case "lato": pair = assets(c, "lato_regular.ttf", "lato_bold.ttf"); break;
                case "light": pair = family("sans-serif-light", "sans-serif", Typeface.NORMAL); break;
                case "condensed": pair = family("sans-serif-condensed", "sans-serif-condensed", Typeface.BOLD); break;
                case "serif": pair = family("serif", "serif", Typeface.BOLD); break;
                case "mono": pair = family("monospace", "monospace", Typeface.BOLD); break;
                case "casual": pair = family("casual", "casual", Typeface.BOLD); break;
                case "cursive": pair = family("cursive", "cursive", Typeface.BOLD); break;
                default: pair = family("sans-serif", "sans-serif-medium", Typeface.NORMAL); break;
            }
        } catch (RuntimeException e) {
            pair = family("sans-serif", "sans-serif-medium", Typeface.NORMAL);
        }
        CACHE.put(key, pair);
        return pair;
    }

    private static Typeface[] assets(Context c, String regularFile, String mediumFile) {
        return new Typeface[]{Typeface.createFromAsset(c.getAssets(), "fonts/" + regularFile),
                Typeface.createFromAsset(c.getAssets(), "fonts/" + mediumFile)};
    }

    private static Typeface[] family(String regularFamily, String mediumFamily, int mediumStyle) {
        return new Typeface[]{Typeface.create(regularFamily, Typeface.NORMAL),
                Typeface.create(mediumFamily, mediumStyle)};
    }

    static boolean isMedium(TextView t) {
        Typeface tf = t.getTypeface();
        if (tf == null) return false;
        if (tf.isBold()) return true;
        if (Build.VERSION.SDK_INT >= 28) return tf.getWeight() >= 500;
        return tf.equals(Typeface.create("sans-serif-medium", Typeface.NORMAL));
    }

    static void style(TextView t) {
        Typeface tf = isMedium(t) ? medium : regular;
        if (t.getTypeface() != tf) t.setTypeface(tf);
    }

    /** Applies the app font to every text view below {@code v}. */
    static void apply(View v) {
        if (v instanceof TextView) style((TextView) v);
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) apply(g.getChildAt(i));
        }
    }

    /** Inflater hook so XML layouts and dialogs use the app font too. */
    static LayoutInflater.Factory2 factory() {
        return new LayoutInflater.Factory2() {
            @Override
            public View onCreateView(View parent, String name, Context context, AttributeSet attrs) {
                TextView t;
                switch (name) {
                    case "TextView": t = new TextView(context, attrs); break;
                    case "EditText": t = new EditText(context, attrs); break;
                    case "Button": t = new Button(context, attrs); break;
                    case "CheckBox": t = new CheckBox(context, attrs); break;
                    case "RadioButton": t = new RadioButton(context, attrs); break;
                    case "Switch": t = new Switch(context, attrs); break;
                    case "CheckedTextView": t = new CheckedTextView(context, attrs); break;
                    case "AutoCompleteTextView": t = new AutoCompleteTextView(context, attrs); break;
                    default: return null;
                }
                style(t);
                return t;
            }

            @Override
            public View onCreateView(String name, Context context, AttributeSet attrs) {
                return onCreateView(null, name, context, attrs);
            }
        };
    }
}
