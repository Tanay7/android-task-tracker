package io.github.tanay7.tasks.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Prefs;
import io.github.tanay7.tasks.data.Repo;

/** Base for every screen: background theme + accent, font and text size, edge-to-edge insets, back handling. */
abstract class BaseActivity extends Activity {

    protected Repo repo;
    protected Prefs prefs;
    private String appearance;

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(Appearance.wrap(base));
    }

    @Override
    protected void onCreate(Bundle state) {
        prefs = new Prefs(this);
        setTheme(Appearance.themeStyle(this, prefs.theme()));
        getTheme().applyStyle(Appearance.accentStyle(prefs.accent()), true);
        Appearance.capture(this, prefs.theme());
        Typo.load(this, prefs.font());
        getLayoutInflater().setFactory2(Typo.factory());
        super.onCreate(state);
        Ui.edgeToEdge(this);
        // before the first frame, so Recent apps never gets a picture of it
        if (prefs.secureScreen()) getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE);
        repo = Repo.get(this);
        appearance = prefs.signature();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!prefs.signature().equals(appearance)) recreate();
        if (prefs.secureScreen()) getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE);
        else getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE);
        if (!isLockScreen() && io.github.tanay7.tasks.system.Lock.needsUnlock(prefs)) {
            startActivity(new android.content.Intent(this, LockActivity.class)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NO_ANIMATION));
        }
    }

    /** The PIN pad itself, which never asks for itself. */
    protected boolean isLockScreen() {
        return false;
    }

    /**
     * Opening another app for a result (the file picker) isn't leaving the app: no backup on
     * leaving for that. A phone without an app for it gets a message instead of a crash.
     */
    @Override
    public void startActivityForResult(android.content.Intent intent, int requestCode, Bundle options) {
        boolean other = intent.getComponent() == null || !getPackageName().equals(intent.getComponent().getPackageName());
        if (other) io.github.tanay7.tasks.system.AutoBackup.awayOnPurpose = true;
        try {
            super.startActivityForResult(intent, requestCode, options);
        } catch (android.content.ActivityNotFoundException e) {
            if (other) io.github.tanay7.tasks.system.AutoBackup.awayOnPurpose = false;
            String action = intent.getAction();
            Ui.toast(this, getString(android.provider.MediaStore.ACTION_IMAGE_CAPTURE.equals(action) ? R.string.no_camera_app
                    : android.content.Intent.ACTION_VIEW.equals(action) ? R.string.no_app_to_open : R.string.no_file_app));
        }
    }

    /** Shows a dialog in the app font. */
    static AlertDialog show(AlertDialog.Builder builder) {
        AlertDialog d = builder.show();
        if (d.getWindow() != null) {
            final View decor = d.getWindow().getDecorView();
            Typo.apply(decor);
            decor.post(() -> Typo.apply(decor));
        }
        return d;
    }

    // ---------------------------------------------------------------- back (predictive back on Android 16+)

    private OnBackInvokedCallback backCallback;

    /** While {@code on}, Back runs {@code action} instead of leaving the screen. */
    protected void interceptBack(boolean on, Runnable action) {
        OnBackInvokedDispatcher d = getOnBackInvokedDispatcher();
        if (backCallback != null) {
            d.unregisterOnBackInvokedCallback(backCallback);
            backCallback = null;
        }
        if (on) {
            backCallback = action::run;
            d.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, backCallback);
        }
    }

    // ---------------------------------------------------------------- standard screen

    protected LinearLayout appbar;
    protected TextView titleView;
    protected LinearLayout actions;
    protected LinearLayout content;
    protected ScrollView scroll;
    protected FrameLayout frame;

    /**
     * App bar (back, title, actions) over a scrolling column kept to a readable width on big
     * screens. Returns the column to fill.
     */
    protected LinearLayout screen(CharSequence title) {
        return screen(title, true);
    }

    /** The same without scrolling and at full width: for one big thing that fills the screen. */
    protected LinearLayout fullScreen(CharSequence title) {
        return screen(title, false);
    }

    private LinearLayout screen(CharSequence title, boolean scrolls) {
        LinearLayout root = Kit.column(this);
        root.setBackgroundColor(getColor(R.color.bg));
        appbar = Kit.row(this);
        appbar.setBackgroundColor(getColor(R.color.bg));
        appbar.setPadding(Ui.dp(this, 4), 0, Ui.dp(this, 4), 0);
        appbar.setMinimumHeight(Ui.dp(this, 60));
        ImageButton back = Kit.iconButton(this, R.drawable.ic_back, R.string.back, v -> navigateBack());
        back.setImageTintList(android.content.res.ColorStateList.valueOf(getColor(R.color.text)));
        appbar.addView(back);
        titleView = Kit.single(Kit.bold(this, title, 21, R.color.text));
        titleView.setAccessibilityHeading(true);
        LinearLayout.LayoutParams tl = Kit.weight(1);
        tl.setMarginStart(Ui.dp(this, 8));
        appbar.addView(titleView, tl);
        actions = Kit.row(this);
        appbar.addView(actions);
        root.addView(appbar, Kit.lp(Kit.MATCH, Kit.WRAP));

        frame = new FrameLayout(this);
        root.addView(frame, new LinearLayout.LayoutParams(Kit.MATCH, 0, 1));
        if (!scrolls) {
            content = Kit.column(this);
            frame.addView(content, new FrameLayout.LayoutParams(Kit.MATCH, Kit.MATCH));
            setContentView(root);
            Ui.applyInsets(root, appbar, content);
            return content;
        }
        scroll = new ScrollView(this);
        scroll.setClipToPadding(false);
        scroll.setFillViewport(true);
        content = Kit.column(this);
        int p = Ui.dp(this, 16);
        content.setPadding(p, Ui.dp(this, 4), p, Ui.dp(this, 24));
        Ui.limitWidth(content, 760);
        scroll.addView(content, new FrameLayout.LayoutParams(Kit.MATCH, Kit.WRAP));
        frame.addView(scroll, new FrameLayout.LayoutParams(Kit.MATCH, Kit.MATCH));
        setContentView(root);
        Ui.applyInsets(root, appbar, content);
        return content;
    }

    /** What the app bar's back arrow does: the same as the system Back. */
    protected void navigateBack() {
        if (backCallback != null) backCallback.onBackInvoked();
        else finish();
    }

    /** A button that opens the guide at the topic about this screen. */
    protected void help(String topic) {
        action(R.drawable.ic_help, R.string.how_to_use, () -> startActivity(GuideActivity.open(this, topic)));
    }

    protected ImageButton action(int icon, int description, Runnable onClick) {
        ImageButton b = Kit.iconButton(this, icon, description, v -> onClick.run());
        b.setImageTintList(android.content.res.ColorStateList.valueOf(getColor(R.color.text)));
        actions.addView(b);
        return b;
    }

    /** Asks to show notifications, when something needs them and they are off; also tells about exact alarms once. */
    protected void needNotifications() {
        if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 90);
            return;
        }
        android.app.AlarmManager am = getSystemService(android.app.AlarmManager.class);
        if (am != null && !am.canScheduleExactAlarms() && !prefs.raw().getBoolean("told_exact", false)) {
            prefs.raw().edit().putBoolean("told_exact", true).apply();
            Ui.toast(this, getString(R.string.exact_alarm_hint));
        }
    }

    /** A short message at the bottom with an optional action (Undo). */
    protected void snack(CharSequence text, CharSequence actionText, Runnable action) {
        Snack.show(frame, text, actionText, action);
    }

    static FrameLayout.LayoutParams bottom(FrameLayout.LayoutParams lp) {
        lp.gravity = Gravity.BOTTOM;
        return lp;
    }
}
