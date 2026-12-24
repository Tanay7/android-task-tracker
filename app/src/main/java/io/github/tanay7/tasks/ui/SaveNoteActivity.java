package io.github.tanay7.tasks.ui;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Repo;

/**
 * "Save to Notes" in other apps' Share and in the menu of selected text: saves it without opening
 * the app. It shows nothing that is in the app, so the app lock has nothing to hide.
 */
public class SaveNoteActivity extends Activity {

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Intent i = getIntent();
        CharSequence text = null, subject = null;
        if (Intent.ACTION_PROCESS_TEXT.equals(i.getAction())) {
            text = i.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT);
        } else if (Intent.ACTION_SEND.equals(i.getAction())) {
            text = i.getCharSequenceExtra(Intent.EXTRA_TEXT);
            subject = i.getCharSequenceExtra(Intent.EXTRA_SUBJECT);
            if (subject == null) subject = i.getCharSequenceExtra(Intent.EXTRA_TITLE);
        }
        long id = Repo.get(this).notes().keep(subject == null ? "" : subject.toString(), text == null ? "" : text.toString());
        Ui.toast(getApplicationContext(), getString(id == 0 ? R.string.nothing_to_save : R.string.saved_to_notes));
        finish();
    }
}
