package io.github.tanay7.tasks.system;

import android.app.PendingIntent;
import android.content.Intent;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

import io.github.tanay7.tasks.ui.AddItemActivity;

/** The Quick Settings tile "Write a thought": a small field over whatever is on the screen. */
public class ThoughtTile extends TileService {

    @Override
    public void onStartListening() {
        Tile t = getQsTile();
        if (t == null) return;
        // a button, not a switch
        t.setState(Tile.STATE_INACTIVE);
        t.updateTile();
    }

    @Override
    public void onClick() {
        Intent i = new Intent(this, AddItemActivity.class).putExtra(AddItemActivity.EXTRA_THOUGHT, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivityAndCollapse(PendingIntent.getActivity(this, 2101, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
    }
}
