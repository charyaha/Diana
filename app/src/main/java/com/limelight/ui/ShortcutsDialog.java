package com.limelight.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Handler;
import android.os.Looper;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.widget.TextView;

import com.limelight.R;
import com.limelight.utils.Journal;
import com.limelight.utils.Shortcuts;

import java.util.Set;
import java.util.TreeSet;

/** Choosing the buttons of each action, for the gamepad in hand. */
public final class ShortcutsDialog {
    private static final int[] NAMES = {R.string.shortcut_leave, R.string.shortcut_menu,
            R.string.shortcut_disconnect, R.string.shortcut_quit};
    /** The capture gives up after this long without a button. */
    private static final long PATIENCE = 7000;

    public static void show(Activity activity) {
        show(activity, Shortcuts.padType(InputDevice.getDevice(
                com.limelight.binding.input.BuiltinGamepad.lead)), 0);
    }

    private static void show(Activity activity, String type, int selected) {
        String[] lines = new String[Shortcuts.ACTIONS.length];
        for (int i = 0; i < lines.length; i++) {
            Set<Integer> keys = Shortcuts.get(activity, type, Shortcuts.ACTIONS[i]);
            String chosen = !keys.isEmpty() ? Shortcuts.names(activity, keys)
                    : i == 0 ? activity.getString(R.string.shortcut_usual) : "\u2014";
            lines[i] = activity.getString(NAMES[i]) + "\n" + chosen;
        }
        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle(activity.getString(R.string.shortcut_title, padName(activity, type)))
                .setItems(lines, (d, which) -> capture(activity, type, which))
                .setPositiveButton(android.R.string.ok, null)
                .setNeutralButton(R.string.shortcut_reset, (d, w) -> {
                    for (String action : Shortcuts.ACTIONS) {
                        Shortcuts.set(activity, type, action, new TreeSet<>());
                    }
                })
                .show();
        dialog.getListView().setSelection(selected);
        Keys.on(dialog);
    }

    private static String padName(Activity activity, String type) {
        switch (type) {
            case Shortcuts.CONSOLE:
                return activity.getString(R.string.shortcut_console);
            case Shortcuts.XBOX:
                return "Xbox";
            case Shortcuts.PLAYSTATION:
                return "PlayStation";
            case Shortcuts.SWITCH:
                return "Switch";
            default:
                return activity.getString(R.string.shortcut_other);
        }
    }

    /** Waits for the buttons: they are saved once all are let go. */
    private static void capture(Activity activity, String type, int which) {
        Set<Integer> held = new TreeSet<>();
        Set<Integer> pressed = new TreeSet<>();
        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle(NAMES[which])
                .setMessage(R.string.shortcut_press)
                .create();
        Handler handler = new Handler(Looper.getMainLooper());
        Runnable giveUp = dialog::cancel;
        String[] from = {type};
        dialog.setOnKeyListener((d, code, event) -> {
            // The volume keeps its own job
            if (code == KeyEvent.KEYCODE_VOLUME_UP || code == KeyEvent.KEYCODE_VOLUME_DOWN) {
                return false;
            }
            if (event.getAction() == KeyEvent.ACTION_DOWN) {
                if (event.getRepeatCount() == 0) {
                    if (pressed.isEmpty() && Shortcuts.padType(event.getDevice()) != null) {
                        from[0] = Shortcuts.padType(event.getDevice());
                    }
                    held.add(code);
                    pressed.add(code);
                    Journal.add("Raccourci : touche " + KeyEvent.keyCodeToString(code));
                    TextView message = dialog.findViewById(android.R.id.message);
                    if (message != null) {
                        message.setText(Shortcuts.names(activity, pressed));
                    }
                    handler.removeCallbacks(giveUp);
                    handler.postDelayed(giveUp, PATIENCE);
                }
            } else if (held.remove(code) && held.isEmpty()) {
                // A release whose press was seen here: the A that opened this window is not one
                Shortcuts.set(activity, from[0], Shortcuts.ACTIONS[which], pressed);
                dialog.dismiss();
                show(activity, from[0], which);
            }
            return true;
        });
        dialog.setOnDismissListener(d -> handler.removeCallbacks(giveUp));
        dialog.setOnCancelListener(d -> show(activity, type, which));
        dialog.show();
        handler.postDelayed(giveUp, PATIENCE);
    }

    private ShortcutsDialog() {}
}
