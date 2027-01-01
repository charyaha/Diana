package com.limelight.utils;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.limelight.R;
import com.limelight.binding.input.BuiltinGamepad;

/** The gamepads window: which ones play, and with which player number. */
public final class PadMenu {
    /** How many gamepads will play. */
    public static int playing(Context context) {
        BuiltinGamepad.load(context);
        int count = 0;
        for (InputDevice pad : BuiltinGamepad.shown()) {
            if (!BuiltinGamepad.shouldIgnore(pad, BuiltinGamepad.AUTO)) {
                count++;
            }
        }
        return count;
    }

    public static void show(Activity activity, Runnable onChange) {
        BuiltinGamepad.load(activity);
        Context themed = new android.view.ContextThemeWrapper(activity,
                android.R.style.Theme_DeviceDefault_Dialog_Alert);
        LinearLayout column = new LinearLayout(themed);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(dp(themed, 16), dp(themed, 16), dp(themed, 16), dp(themed, 4));

        TextView title = text(themed, activity.getString(R.string.tab_pads), 20, 0xFFFFFFFF);
        title.setPadding(dp(themed, 4), 0, 0, dp(themed, 8));
        column.addView(title);

        LinearLayout rows = new LinearLayout(themed);
        rows.setOrientation(LinearLayout.VERTICAL);
        column.addView(rows);
        fill(activity, themed, rows, onChange);

        if (ConsolePad.available()) {
            android.widget.Button settings = new android.widget.Button(themed);
            settings.setText(R.string.row_settings);
            settings.setOnClickListener(v -> settings(activity, themed));
            LinearLayout.LayoutParams below = new LinearLayout.LayoutParams(
                    dp(themed, 440), LinearLayout.LayoutParams.WRAP_CONTENT);
            below.topMargin = dp(themed, 10);
            column.addView(settings, below);
        }

        TextView help = text(themed, activity.getString(R.string.pads_help), 12, 0xFF8A8A8A);
        help.setPadding(dp(themed, 4), dp(themed, 10), 0, 0);
        column.addView(help);

        // The list follows the pads that come and go while the window is open
        android.hardware.input.InputManager input =
                (android.hardware.input.InputManager) activity.getSystemService(Context.INPUT_SERVICE);
        android.hardware.input.InputManager.InputDeviceListener listener =
                new android.hardware.input.InputManager.InputDeviceListener() {
                    private void refill() {
                        fill(activity, themed, rows, onChange);
                        onChange.run();
                    }
                    @Override public void onInputDeviceAdded(int deviceId) { refill(); }
                    @Override public void onInputDeviceRemoved(int deviceId) { refill(); }
                    @Override public void onInputDeviceChanged(int deviceId) {}
                };
        input.registerInputDeviceListener(listener, null);

        ScrollView scroll = new ScrollView(themed);
        scroll.addView(column);
        AlertDialog dialog = com.limelight.ui.Keys.on(new AlertDialog.Builder(themed)
                .setView(scroll)
                .setPositiveButton(android.R.string.ok, null)
                .setNeutralButton(R.string.where_auto, null)
                .setOnDismissListener(d -> {
                    input.unregisterInputDeviceListener(listener);
                    onChange.run();
                })
                .show());
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(R.drawable.dialog_bg);
        }
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(0xFFFFFFFF);
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setTextColor(0xFFBBBBBB);
        // Stays open, to see the result
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
            BuiltinGamepad.reset(activity);
            fill(activity, themed, rows, onChange);
        });
    }

    /** The window inside the window: what happens on its own. */
    private static void settings(Activity activity, Context themed) {
        LinearLayout column = new LinearLayout(themed);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(dp(themed, 20), dp(themed, 16), dp(themed, 20), dp(themed, 4));
        column.addView(text(themed, activity.getString(R.string.pads_settings_title), 20, 0xFFFFFFFF));

        android.widget.CheckBox cut = new android.widget.CheckBox(themed);
        cut.setText(R.string.pads_cut_tv);
        cut.setChecked(ConsolePad.enabled(activity));
        cut.setOnCheckedChangeListener((view, checked) -> {
            ConsolePad.setEnabled(activity, checked);
            if (!checked) {
                ConsolePad.restore(activity);
            }
            PadService.update(activity);
        });
        LinearLayout.LayoutParams wide = new LinearLayout.LayoutParams(
                dp(themed, 440), LinearLayout.LayoutParams.WRAP_CONTENT);
        wide.topMargin = dp(themed, 12);
        column.addView(cut, wide);

        android.widget.CheckBox also = new android.widget.CheckBox(themed);
        also.setText(R.string.pads_cut_pad);
        also.setChecked(ConsolePad.onPad(activity));
        also.setOnCheckedChangeListener((view, checked) -> {
            ConsolePad.setOnPad(activity, checked);
            if (!ConsolePad.wanted(activity)) {
                ConsolePad.restore(activity);
            }
            PadService.update(activity);
        });
        column.addView(also, new LinearLayout.LayoutParams(
                dp(themed, 440), LinearLayout.LayoutParams.WRAP_CONTENT));


        TextView question = text(themed, activity.getString(R.string.pads_sleep_question), 15, 0xFFFFFFFF);
        question.setPadding(dp(themed, 4), dp(themed, 14), 0, dp(themed, 6));
        column.addView(question);

        android.widget.RadioGroup choices = new android.widget.RadioGroup(themed);
        choices.setOrientation(LinearLayout.HORIZONTAL);
        int[] minutes = {0, 10, 20, 30, 40, 60};
        String[] names = {activity.getString(R.string.pads_never), "10 min", "20 min", "30 min", "40 min", "1 h"};
        for (int i = 0; i < minutes.length; i++) {
            android.widget.RadioButton choice = new android.widget.RadioButton(themed);
            choice.setText(names[i]);
            choice.setId(android.view.View.generateViewId());
            int value = minutes[i];
            choices.addView(choice);
            choice.setChecked(ConsolePad.sleepMinutes(activity) == value);
            choice.setOnClickListener(v -> {
                ConsolePad.setSleepMinutes(activity, value);
                PadService.update(activity);
            });
        }
        column.addView(choices);

        ScrollView scroll = new ScrollView(themed);
        scroll.addView(column);
        AlertDialog dialog = com.limelight.ui.Keys.on(new AlertDialog.Builder(themed)
                .setView(scroll)
                .setPositiveButton(android.R.string.ok, null)
                .show());
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(R.drawable.dialog_bg);
        }
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(0xFFFFFFFF);
    }

    private static void fill(Activity activity, Context themed, LinearLayout rows, Runnable onChange) {
        rows.removeAllViews();
        if (BuiltinGamepad.shown().isEmpty()) {
            rows.addView(text(themed, activity.getString(R.string.pads_none), 15, 0xFFBBBBBB));
        }
        for (InputDevice pad : BuiltinGamepad.shown()) {
            LinearLayout line = new LinearLayout(themed);
            line.setGravity(Gravity.CENTER_VERTICAL);
            line.setFocusable(true);
            line.setClickable(true);
            line.setBackgroundResource(R.drawable.mode_row);
            line.setPadding(dp(themed, 14), dp(themed, 10), dp(themed, 8), dp(themed, 10));

            ImageView icon = new ImageView(themed);
            icon.setImageResource(R.drawable.ic_gamepad);
            line.addView(icon, new LinearLayout.LayoutParams(dp(themed, 28), dp(themed, 28)));

            LinearLayout names = new LinearLayout(themed);
            names.setOrientation(LinearLayout.VERTICAL);
            names.setPadding(dp(themed, 12), 0, dp(themed, 16), 0);
            names.addView(text(themed, BuiltinGamepad.label(pad), 16, 0xFFFFFFFF));
            TextView state = text(themed, "", 12, 0xFF8A8A8A);
            names.addView(state);
            line.addView(names, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));

            TextView left = text(themed, "◀", 16, 0xFFFFFFFF);
            TextView number = text(themed, "", 15, 0xFFFFFFFF);
            TextView right = text(themed, "▶", 16, 0xFFFFFFFF);
            left.setPadding(dp(themed, 12), dp(themed, 8), dp(themed, 8), dp(themed, 8));
            right.setPadding(dp(themed, 8), dp(themed, 8), dp(themed, 12), dp(themed, 8));
            number.setGravity(Gravity.CENTER);
            number.setMinWidth(dp(themed, 96));
            line.addView(left);
            line.addView(number);
            line.addView(right);

            Runnable refresh = () -> {
                boolean used = !BuiltinGamepad.shouldIgnore(pad, BuiltinGamepad.AUTO);
                state.setText(used ? R.string.pads_on : R.string.pads_off);
                state.setTextColor(used ? 0xFF6FD08C : 0xFF8A8A8A);
                icon.setAlpha(used ? 1f : 0.3f);
                int player = BuiltinGamepad.player(activity, pad);
                number.setText(!used ? "—" : player == 0 ? activity.getString(R.string.pads_player_auto)
                        : activity.getString(R.string.pads_player, player));
                // No player number to choose for a pad that does not play
                for (TextView part : new TextView[]{left, number, right}) {
                    part.setEnabled(used);
                    part.setAlpha(used ? 1f : 0.25f);
                }
            };
            java.util.function.IntConsumer step = by -> {
                if (BuiltinGamepad.shouldIgnore(pad, BuiltinGamepad.AUTO)) {
                    return;
                }
                BuiltinGamepad.setPlayer(activity, pad, (BuiltinGamepad.player(activity, pad) + by + 5) % 5);
                // Another row may have lost this number
                int index = rows.indexOfChild(line);
                fill(activity, themed, rows, onChange);
                rows.getChildAt(index).requestFocus();
                onChange.run();
            };
            left.setOnClickListener(v -> step.accept(-1));
            right.setOnClickListener(v -> step.accept(1));
            line.setOnClickListener(v -> {
                boolean use = BuiltinGamepad.shouldIgnore(pad, BuiltinGamepad.AUTO);
                BuiltinGamepad.choose(activity, pad, use);
                if (!use) {
                    // Its number is free again
                    BuiltinGamepad.setPlayer(activity, pad, 0);
                }
                refresh.run();
                // Unticking or ticking one pad can change the console's row
                int index = rows.indexOfChild(line);
                fill(activity, themed, rows, onChange);
                rows.getChildAt(index).requestFocus();
                onChange.run();
            });
            line.setOnKeyListener((v, code, event) -> {
                if (code != KeyEvent.KEYCODE_DPAD_LEFT && code != KeyEvent.KEYCODE_DPAD_RIGHT) {
                    return false;
                }
                if (event.getAction() == KeyEvent.ACTION_DOWN) {
                    step.accept(code == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 1);
                }
                return true;
            });
            refresh.run();
            LinearLayout.LayoutParams spacing = new LinearLayout.LayoutParams(
                    dp(themed, 440), LinearLayout.LayoutParams.WRAP_CONTENT);
            spacing.topMargin = dp(themed, 6);
            rows.addView(line, spacing);
        }
    }

    private static TextView text(Context context, String value, int size, int color) {
        TextView view = new TextView(context);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        return view;
    }

    private static int dp(Context context, int value) {
        return (int) (value * context.getResources().getDisplayMetrics().density);
    }

    private PadMenu() {}
}
