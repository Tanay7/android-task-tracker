package io.github.tanay7.tasks.ui;

import android.content.Context;
import android.content.Intent;
import android.hardware.biometrics.BiometricManager;
import android.hardware.biometrics.BiometricPrompt;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.system.Lock;

/**
 * The PIN pad: unlocks the app (also with a fingerprint, face or the phone's own screen lock, when
 * turned on), chooses a new PIN, or checks the PIN before the lock is turned off.
 */
public class LockActivity extends BaseActivity {

    private static final String EXTRA_MODE = "mode";
    static final int MODE_UNLOCK = 0, MODE_SET = 1, MODE_CHECK = 2;
    /** The longest wait after too many wrong PINs; also caps a wait carried over a clock change. */
    static final long WAIT_MS = 30_000;
    static final int TRIES = 5;

    static Intent setPin(Context c) {
        return new Intent(c, LockActivity.class).putExtra(EXTRA_MODE, MODE_SET);
    }

    static Intent checkPin(Context c) {
        return new Intent(c, LockActivity.class).putExtra(EXTRA_MODE, MODE_CHECK);
    }

    /** A fingerprint, face or the phone's screen lock can be used. */
    static boolean biometricAvailable(Context c) {
        BiometricManager bm = c.getSystemService(BiometricManager.class);
        try {
            return bm != null && bm.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK
                    | BiometricManager.Authenticators.DEVICE_CREDENTIAL) == BiometricManager.BIOMETRIC_SUCCESS;
        } catch (SecurityException e) {
            // never without USE_BIOMETRIC; the PIN always works
            return false;
        }
    }

    private int mode;
    private String first;
    private final StringBuilder pin = new StringBuilder();
    private TextView title, message;
    private LinearLayout dots;
    private boolean asked;

    @Override
    protected boolean isLockScreen() {
        return true;
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        mode = getIntent().getIntExtra(EXTRA_MODE, MODE_UNLOCK);
        if (state != null) first = state.getString("first");
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(getColor(R.color.bg));
        LinearLayout root = Kit.column(this);
        root.setGravity(Gravity.CENTER);
        scroll.addView(root);
        root.addView(Kit.glyph(this, R.drawable.ic_lock, getColor(R.color.primary), 64));
        title = Kit.bold(this, "", 22, R.color.text);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, Ui.dp(this, 16), 0, Ui.dp(this, 4));
        root.addView(title);
        message = Kit.text(this, "", 14, R.color.text2);
        message.setGravity(Gravity.CENTER);
        message.setPadding(Ui.dp(this, 24), 0, Ui.dp(this, 24), 0);
        root.addView(message);
        dots = Kit.row(this);
        dots.setGravity(Gravity.CENTER);
        dots.setPadding(0, Ui.dp(this, 20), 0, Ui.dp(this, 16));
        root.addView(dots);
        String[][] keys = {{"1", "2", "3"}, {"4", "5", "6"}, {"7", "8", "9"}, {"⌫", "0", "✓"}};
        for (String[] r : keys) {
            LinearLayout row = Kit.row(this);
            row.setGravity(Gravity.CENTER);
            for (final String k : r) {
                TextView key = Kit.bold(this, k, 26, R.color.text);
                key.setGravity(Gravity.CENTER);
                key.setBackgroundResource(R.drawable.bg_key);
                key.setContentDescription(k.equals("⌫") ? getString(R.string.delete_digit)
                        : k.equals("✓") ? getString(R.string.confirm) : k);
                key.setOnClickListener(v -> press(k));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(this, 68), Ui.dp(this, 68));
                lp.setMargins(Ui.dp(this, 12), Ui.dp(this, 6), Ui.dp(this, 12), Ui.dp(this, 6));
                row.addView(key, lp);
            }
            root.addView(row);
        }
        if (mode == MODE_UNLOCK && prefs.biometric() && biometricAvailable(this)) {
            TextView other = Kit.button(this, getString(R.string.use_biometric), 2, v -> biometric());
            LinearLayout.LayoutParams lp = Kit.lp(Kit.WRAP, Kit.WRAP);
            lp.topMargin = Ui.dp(this, 12);
            root.addView(other, lp);
        }
        scroll.setOnApplyWindowInsetsListener((v, in) -> {
            android.graphics.Insets bars = in.getInsets(android.view.WindowInsets.Type.systemBars()
                    | android.view.WindowInsets.Type.displayCutout());
            v.setPadding(bars.left, bars.top + Ui.dp(this, 24), bars.right, bars.bottom + Ui.dp(this, 24));
            return in;
        });
        setContentView(scroll);
        if (mode != MODE_UNLOCK) interceptBack(false, null);
        else interceptBack(true, () -> moveTaskToBack(true));
        update();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putString("first", first);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (mode == MODE_UNLOCK && !asked && prefs.biometric() && biometricAvailable(this)) {
            asked = true;
            biometric();
        }
    }

    private void update() {
        title.setText(mode == MODE_SET ? (first == null ? R.string.choose_pin : R.string.repeat_pin) : R.string.enter_pin);
        if (message.getText().length() == 0) {
            message.setText(mode == MODE_SET ? R.string.pin_rules : mode == MODE_CHECK ? R.string.pin_check_hint : R.string.unlock_hint);
        }
        dots.removeAllViews();
        int n = Math.max(4, pin.length());
        for (int i = 0; i < n; i++) {
            View dot = new View(this);
            dot.setBackgroundResource(R.drawable.bg_dot);
            dot.setSelected(i < pin.length());
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(this, 14), Ui.dp(this, 14));
            lp.setMargins(Ui.dp(this, 7), 0, Ui.dp(this, 7), 0);
            dots.addView(dot, lp);
        }
        dots.setContentDescription(getResources().getQuantityString(R.plurals.n_digits, pin.length(), pin.length()));
    }

    /** Milliseconds still to wait after too many wrong PINs (never more than {@link #WAIT_MS}). */
    private long waitLeft() {
        long left = prefs.pinBlockedUntil() - System.currentTimeMillis();
        return left <= 0 ? 0 : Math.min(left, WAIT_MS);
    }

    private void press(String key) {
        long wait = waitLeft();
        if (wait > 0 && mode != MODE_SET) {
            message.setText(getString(R.string.pin_wait, wait / 1000 + 1));
            return;
        }
        if (key.equals("⌫")) {
            if (pin.length() > 0) pin.deleteCharAt(pin.length() - 1);
        } else if (key.equals("✓")) {
            submit();
            return;
        } else if (pin.length() < 8) {
            pin.append(key);
            Ui.tick(dots);
        }
        update();
    }

    private void submit() {
        if (pin.length() < 4) {
            message.setText(R.string.pin_rules);
            return;
        }
        String entered = pin.toString();
        pin.setLength(0);
        if (mode == MODE_SET) {
            if (first == null) {
                first = entered;
                message.setText("");
            } else if (first.equals(entered)) {
                Lock.setPin(prefs, entered);
                setResult(RESULT_OK);
                finish();
                return;
            } else {
                first = null;
                message.setText(R.string.pin_mismatch);
                shake();
            }
            update();
            return;
        }
        if (Lock.check(prefs, entered)) {
            prefs.setPinFailures(0, 0);
            Lock.unlock();
            setResult(RESULT_OK);
            finish();
            return;
        }
        // counted in the settings, so a new lock screen (after turning the phone) doesn't start again
        int failures = prefs.pinFailures() + 1;
        if (failures >= TRIES) {
            prefs.setPinFailures(0, System.currentTimeMillis() + WAIT_MS);
            message.setText(getString(R.string.pin_wait, WAIT_MS / 1000));
        } else {
            prefs.setPinFailures(failures, 0);
            message.setText(R.string.pin_wrong);
        }
        shake();
        update();
    }

    private void shake() {
        dots.animate().translationX(Ui.dp(this, 12)).setDuration(50).withEndAction(() ->
                dots.animate().translationX(-Ui.dp(this, 12)).setDuration(80).withEndAction(() ->
                        dots.animate().translationX(0).setDuration(50).start()).start()).start();
    }

    private void biometric() {
        try {
            BiometricPrompt prompt = new BiometricPrompt.Builder(this)
                    .setTitle(getString(R.string.unlock_title))
                    .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK
                            | BiometricManager.Authenticators.DEVICE_CREDENTIAL)
                    .build();
            prompt.authenticate(new CancellationSignal(), getMainExecutor(), new BiometricPrompt.AuthenticationCallback() {
                @Override
                public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult result) {
                    prefs.setPinFailures(0, 0);
                    Lock.unlock();
                    setResult(RESULT_OK);
                    finish();
                }

                @Override
                public void onAuthenticationError(int code, CharSequence text) {
                    // cancelled, no sensor or too many tries: the PIN still works
                    message.setText(R.string.unlock_hint);
                }
            });
        } catch (RuntimeException e) {
            message.setText(R.string.unlock_hint);
        }
    }
}
