package com.limelight.utils;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.limelight.R;
import com.limelight.binding.input.BuiltinGamepad;

import java.util.Set;
import java.util.TreeSet;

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

    /** The panel above the gamepads button: which pads play, their number, and their buttons. */
    public static Dialog show(Activity activity, Runnable onChange) {
        return show(activity, activity.findViewById(R.id.profilesButton), onChange);
    }

    /** The same above another button. */
    public static Dialog show(Activity activity, View anchor, Runnable onChange) {
        BuiltinGamepad.load(activity);
        return new Panel(activity, anchor, onChange).open();
    }

    private static final class Panel {
        private static final int[] ACTION_NAMES = {R.string.dock_menu_key};
        /** The capture gives up after this long without a button. */
        private static final long PATIENCE = 7000;

        private final Activity activity;
        private final Runnable onChange;
        private final View anchor;
        private final Dialog dialog;
        private final LinearLayout column;
        private final float unit;
        private final Handler handler = new Handler(Looper.getMainLooper());
        private final Set<Integer> held = new TreeSet<>();
        private final Set<Integer> pressed = new TreeSet<>();
        private final Runnable giveUp = this::stopCapture;
        /** The pad whose buttons are shown, null on the list of pads. */
        private InputDevice chosen;
        /** The action waiting for its buttons, -1 when none. */
        private int capturing = -1;
        private TextView waiting;

        Panel(Activity activity, View anchor, Runnable onChange) {
            this.anchor = anchor;
            this.activity = activity;
            this.onChange = onChange;
            android.util.DisplayMetrics metrics = activity.getResources().getDisplayMetrics();
            unit = Math.min(metrics.widthPixels / 1920f, metrics.heightPixels / 1080f);
            dialog = new Dialog(activity);
            dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
            column = new LinearLayout(activity);
            column.setOrientation(LinearLayout.VERTICAL);
            column.setPadding(px(16), px(20), px(16), px(16));
        }

        private int px(float value) {
            return Math.round(value * unit);
        }

        Dialog open() {
            ScrollView scroll = new ScrollView(activity);
            scroll.setBackground(box(0xFF1D1D20, 40));
            scroll.setClipToOutline(true);
            scroll.addView(column);
            // The rows take the focus, never the frame around them
            scroll.setFocusable(false);
            dialog.setContentView(scroll, new ViewGroup.LayoutParams(px(660), ViewGroup.LayoutParams.WRAP_CONTENT));
            dialog.setOnKeyListener((d, code, event) -> key(code, event));

            // The list follows the pads that come and go while the panel is open
            android.hardware.input.InputManager input =
                    (android.hardware.input.InputManager) activity.getSystemService(Context.INPUT_SERVICE);
            android.hardware.input.InputManager.InputDeviceListener listener =
                    new android.hardware.input.InputManager.InputDeviceListener() {
                        private void refill() {
                            if (chosen == null) {
                                pads(0);
                            }
                            onChange.run();
                        }
                        @Override public void onInputDeviceAdded(int deviceId) { refill(); }
                        @Override public void onInputDeviceRemoved(int deviceId) { refill(); }
                        @Override public void onInputDeviceChanged(int deviceId) {}
                    };
            input.registerInputDeviceListener(listener, null);
            dialog.setOnDismissListener(d -> {
                handler.removeCallbacks(giveUp);
                input.unregisterInputDeviceListener(listener);
                onChange.run();
            });

            Window window = dialog.getWindow();
            window.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0));
            window.setDimAmount(0.6f);
            // Beside the button that opened it: above one at the bottom, under one at the top
            View screen = activity.getWindow().getDecorView();
            if (anchor != null && anchor.getHeight() > 0) {
                int[] at = new int[2];
                anchor.getLocationInWindow(at);
                android.view.WindowManager.LayoutParams place = window.getAttributes();
                boolean top = at[1] < screen.getHeight() / 2;
                place.gravity = (top ? Gravity.TOP : Gravity.BOTTOM) | Gravity.RIGHT;
                // At the top it hangs from the right end of the bar, not from the button
                View edge = anchor;
                View bar = top ? activity.findViewById(R.id.topBar) : null;
                if (bar != null) {
                    edge = bar;
                }
                int[] end = new int[2];
                edge.getLocationInWindow(end);
                place.x = Math.max(0, screen.getWidth() - end[0] - edge.getWidth());
                place.y = top ? at[1] + anchor.getHeight() + px(16) : screen.getHeight() - at[1] + px(16);
                window.setAttributes(place);
            }
            pads(0);
            dialog.show();
            window.setLayout(px(660), ViewGroup.LayoutParams.WRAP_CONTENT);
            // The gamepad starts on the first pad
            if (!BuiltinGamepad.shown().isEmpty()) {
                column.post(() -> column.getChildAt(0).requestFocus());
            }
            return dialog;
        }

        private GradientDrawable box(int colour, int radius) {
            GradientDrawable shape = new GradientDrawable();
            shape.setColor(colour);
            shape.setCornerRadius(px(radius));
            return shape;
        }

        private TextView label(String value, int size, int colour, boolean bold) {
            TextView view = new TextView(activity);
            view.setText(value);
            view.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(size));
            view.setTextColor(colour);
            if (bold) {
                view.setTypeface(Typeface.DEFAULT_BOLD);
            }
            return view;
        }

        private LinearLayout line() {
            LinearLayout line = new LinearLayout(activity);
            line.setGravity(Gravity.CENTER_VERTICAL);
            line.setFocusable(true);
            line.setClickable(true);
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                line.setDefaultFocusHighlightEnabled(false);
            }
            line.setBackground(box(0, 30));
            line.setPadding(px(20), px(12), px(12), px(12));
            LinearLayout.LayoutParams place = new LinearLayout.LayoutParams(-1, -2);
            place.topMargin = px(6);
            column.addView(line, place);
            return line;
        }

        private void foot(int[]... hints) {
            com.limelight.ui.Keys bar = com.limelight.ui.Keys.bar(activity, hints);
            LinearLayout.LayoutParams place = new LinearLayout.LayoutParams(-2, -2);
            place.setMargins(px(20), px(16), 0, 0);
            column.addView(bar, place);
        }

        /** The list of pads, with the focus on the given row. */
        private void pads(int focus) {
            chosen = null;
            column.removeAllViews();
            if (BuiltinGamepad.shown().isEmpty()) {
                TextView none = label(activity.getString(R.string.pads_none), 28, 0xFFB5B5BC, false);
                none.setPadding(px(20), px(12), px(20), px(12));
                column.addView(none);
            }
            for (InputDevice pad : BuiltinGamepad.shown()) {
                row(pad, column.getChildCount());
            }

            separator();

            LinearLayout links = new LinearLayout(activity);
            links.addView(link(R.string.where_auto, () -> {
                BuiltinGamepad.reset(activity);
                pads(0);
                onChange.run();
            }), new LinearLayout.LayoutParams(-2, -2));
            links.addView(new View(activity), new LinearLayout.LayoutParams(0, 0, 1));
            if (ConsolePad.available()) {
                links.addView(link(R.string.pads_more,
                        () -> settings(activity, new android.view.ContextThemeWrapper(activity,
                                android.R.style.Theme_DeviceDefault_Dialog_Alert))),
                        new LinearLayout.LayoutParams(-2, -2));
            }
            column.addView(links);
            foot(com.limelight.ui.Keys.SELECT, com.limelight.ui.Keys.OPTIONS, com.limelight.ui.Keys.BACK);

            View target = column.getChildAt(Math.min(focus, column.getChildCount() - 1));
            if (!BuiltinGamepad.shown().isEmpty()) {
                target.requestFocus();
            }
        }

        private void separator() {
            View line = new View(activity);
            line.setBackgroundColor(0x22FFFFFF);
            LinearLayout.LayoutParams thin = new LinearLayout.LayoutParams(-1, Math.max(1, px(2)));
            thin.setMargins(px(20), px(14), px(20), px(6));
            column.addView(line, thin);
        }

        private TextView link(int text, Runnable action) {
            TextView view = label(activity.getString(text), 24, 0xFFB5B5BC, false);
            view.setPadding(px(20), px(10), px(20), px(10));
            view.setFocusable(true);
            view.setClickable(true);
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                view.setDefaultFocusHighlightEnabled(false);
            }
            view.setBackground(box(0, 24));
            view.setOnFocusChangeListener((v, focused) -> {
                v.setBackground(box(focused ? 0xFF2F2F34 : 0, 24));
                view.setTextColor(focused ? 0xFFFFFFFF : 0xFFB5B5BC);
            });
            view.setOnClickListener(v -> action.run());
            return view;
        }

        private void row(InputDevice pad, int index) {
            boolean used = !BuiltinGamepad.shouldIgnore(pad, BuiltinGamepad.AUTO);
            LinearLayout line = line();

            ImageView icon = new ImageView(activity);
            icon.setImageResource(R.drawable.ic_gamepad);
            icon.setColorFilter(0xFFFFFFFF);
            icon.setAlpha(used ? 1f : 0.3f);
            line.addView(icon, new LinearLayout.LayoutParams(px(44), px(44)));

            LinearLayout names = new LinearLayout(activity);
            names.setOrientation(LinearLayout.VERTICAL);
            names.setPadding(px(20), 0, px(12), 0);
            TextView name = label(BuiltinGamepad.label(pad), 28, used ? 0xFFFFFFFF : 0xFF8A8A8A, true);
            name.setMaxLines(2);
            names.addView(name);
            if (!used) {
                names.addView(label(activity.getString(R.string.pads_off), 21, 0xFF8A8A8A, false));
            }
            line.addView(names, new LinearLayout.LayoutParams(0, -2, 1));

            int player = BuiltinGamepad.player(activity, pad);
            TextView left = label("\u25C0", 26, 0xFFFFFFFF, false);
            TextView number = label(!used ? "\u2014" : player == 0 ? activity.getString(R.string.pads_player_auto)
                    : activity.getString(R.string.pads_short, player), 26, 0xFFFFFFFF, false);
            TextView right = label("\u25B6", 26, 0xFFFFFFFF, false);
            left.setPadding(px(12), px(14), px(12), px(14));
            right.setPadding(px(12), px(14), px(12), px(14));
            number.setGravity(Gravity.CENTER);
            number.setMinWidth(px(70));
            // No player number to choose for a pad that does not play
            for (TextView part : new TextView[]{left, number, right}) {
                part.setEnabled(used);
                part.setAlpha(used ? 1f : 0.25f);
                line.addView(part);
            }

            ImageView gear = new ImageView(activity);
            gear.setImageResource(R.drawable.ic_settings);
            gear.setColorFilter(0xFFFFFFFF);
            gear.setBackground(box(0x1FFFFFFF, 40));
            gear.setPadding(px(15), px(15), px(15), px(15));
            gear.setContentDescription(activity.getString(R.string.keys_options));
            LinearLayout.LayoutParams square = new LinearLayout.LayoutParams(px(68), px(68));
            square.leftMargin = px(16);
            line.addView(gear, square);

            java.util.function.IntConsumer step = by -> {
                if (BuiltinGamepad.shouldIgnore(pad, BuiltinGamepad.AUTO)) {
                    return;
                }
                BuiltinGamepad.setPlayer(activity, pad, (BuiltinGamepad.player(activity, pad) + by + 5) % 5);
                // Another row may have lost this number
                pads(index);
                onChange.run();
            };
            left.setOnClickListener(v -> step.accept(-1));
            right.setOnClickListener(v -> step.accept(1));
            gear.setOnClickListener(v -> buttons(pad, 0));
            line.setOnFocusChangeListener((v, focused) -> {
                v.setBackground(box(focused ? 0xFF2F2F34 : 0, 30));
                gear.setBackground(box(focused ? 0xFFFFFFFF : 0x1FFFFFFF, 40));
                gear.setColorFilter(focused ? 0xFF111111 : 0xFFFFFFFF);
            });
            // Never on or off by itself from the list: pressing a pad opens what can be done with it
            line.setOnClickListener(v -> buttons(pad, 0));
            line.setOnKeyListener((v, code, event) -> {
                if (code == KeyEvent.KEYCODE_BUTTON_X) {
                    if (event.getAction() == KeyEvent.ACTION_UP) {
                        buttons(pad, 0);
                    }
                    return true;
                }
                if (code != KeyEvent.KEYCODE_DPAD_LEFT && code != KeyEvent.KEYCODE_DPAD_RIGHT) {
                    return false;
                }
                if (event.getAction() == KeyEvent.ACTION_DOWN) {
                    step.accept(code == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 1);
                }
                return true;
            });
        }

        /** The buttons of one pad's kind, in the same panel. */
        private void buttons(InputDevice pad, int focus) {
            chosen = pad;
            String type = Shortcuts.padType(pad);
            column.removeAllViews();
            TextView title = label(BuiltinGamepad.label(pad), 32, 0xFFFFFFFF, true);
            title.setPadding(px(20), 0, px(20), px(8));
            column.addView(title);

            // Row 0: whether this pad plays
            boolean used = !BuiltinGamepad.shouldIgnore(pad, BuiltinGamepad.AUTO);
            LinearLayout on = action(activity.getString(R.string.pads_on));
            TextView state = label(activity.getString(used ? R.string.pc_yes : R.string.pc_no), 24,
                    used ? 0xFFFFFFFF : 0xFF8A8A8A, false);
            state.setGravity(Gravity.END);
            on.addView(state, new LinearLayout.LayoutParams(0, -2, 1));
            on.setOnClickListener(v -> {
                BuiltinGamepad.choose(activity, pad, !used);
                if (used) {
                    // Its number is free again
                    BuiltinGamepad.setPlayer(activity, pad, 0);
                }
                buttons(pad, 0);
                onChange.run();
            });
            separator();

            for (int i = 0; i < Shortcuts.ACTIONS.length; i++) {
                int action = i;
                Set<Integer> keys = Shortcuts.get(activity, type, Shortcuts.ACTIONS[i]);
                if (keys.isEmpty() && i == 0) {
                    keys = new TreeSet<>(java.util.Arrays.asList(KeyEvent.KEYCODE_BUTTON_L1,
                            KeyEvent.KEYCODE_BUTTON_R1, KeyEvent.KEYCODE_BUTTON_START,
                            KeyEvent.KEYCODE_BUTTON_SELECT));
                }
                String value = keys.isEmpty() ? activity.getString(R.string.shortcut_none)
                        : Shortcuts.names(activity, keys);
                LinearLayout line = action(activity.getString(ACTION_NAMES[i]));
                TextView shown = label(value, 24, keys.isEmpty() ? 0xFF8A8A8A : 0xFFFFFFFF, false);
                shown.setGravity(Gravity.END);
                line.addView(shown, new LinearLayout.LayoutParams(0, -2, 1));
                line.setOnClickListener(v -> capture(action, shown));
            }
            glyphs(pad);
            // Apart from the shortcuts: it is not one of them
            separator();
            TextView reset = link(R.string.shortcut_reset, () -> {
                for (String action : Shortcuts.ACTIONS) {
                    Shortcuts.set(activity, type, action, new TreeSet<>());
                }
                buttons(pad, 0);
            });
            LinearLayout.LayoutParams end = new LinearLayout.LayoutParams(-2, -2);
            end.gravity = Gravity.END;
            column.addView(reset, end);
            foot(com.limelight.ui.Keys.SELECT, com.limelight.ui.Keys.BACK);
            // The title comes first, and a line separates the first row from the shortcuts
            column.getChildAt(focus == 0 ? 1 : focus + 2).requestFocus();
        }

        /** The buttons drawn when this gamepad is used: its own by default, any other if wanted. */
        private void glyphs(InputDevice pad) {
            String[] styles = {"auto", "xbox", "ps", "switch"};
            String[] names = {activity.getString(R.string.keys_auto), "Xbox", "PlayStation", "Switch"};
            int now = Math.max(0, java.util.Arrays.asList(styles)
                    .indexOf(com.limelight.ui.Keys.chosenFor(activity, pad)));
            LinearLayout line = action(activity.getString(R.string.keys_style));
            line.setTag("glyphs");
            TextView value = label("\u2039 " + names[now] + " \u203A", 24, 0xFFFFFFFF, false);
            value.setGravity(Gravity.END);
            line.addView(value, new LinearLayout.LayoutParams(0, -2, 1));
            line.setOnClickListener(v -> draw(pad, styles[(now + 1) % styles.length]));
            // Left and right go through the choices both ways
            line.setOnKeyListener((v, code, event) -> {
                if (code != KeyEvent.KEYCODE_DPAD_LEFT && code != KeyEvent.KEYCODE_DPAD_RIGHT) {
                    return false;
                }
                if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                    int step = code == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : styles.length - 1;
                    draw(pad, styles[(now + step) % styles.length]);
                }
                return true;
            });
        }

        private void draw(InputDevice pad, String style) {
            com.limelight.ui.Keys.chooseFor(activity, pad, style);
            // Shown at once, whichever gamepad is being used to choose
            com.limelight.ui.Keys.holding(pad);
            buttons(pad, 0);
            column.findViewWithTag("glyphs").requestFocus();
            com.limelight.ui.Keys.redraw(activity);
            onChange.run();
        }

        private LinearLayout action(String name) {
            LinearLayout line = line();
            line.setPadding(px(20), px(18), px(20), px(18));
            TextView text = label(name, 27, 0xFFFFFFFF, true);
            text.setPadding(0, 0, px(20), 0);
            line.addView(text);
            line.setOnFocusChangeListener((v, focused) -> v.setBackground(box(focused ? 0xFF2F2F34 : 0, 30)));
            return line;
        }

        private void capture(int action, TextView shown) {
            capturing = action;
            waiting = shown;
            held.clear();
            pressed.clear();
            shown.setText(R.string.shortcut_press);
            shown.setTextColor(0xFFFFB27A);
            handler.removeCallbacks(giveUp);
            handler.postDelayed(giveUp, PATIENCE);
        }

        private void stopCapture() {
            int action = capturing;
            capturing = -1;
            handler.removeCallbacks(giveUp);
            if (action >= 0 && chosen != null) {
                buttons(chosen, action + 1);
            }
        }

        private boolean key(int code, KeyEvent event) {
            // The screen behind follows the gamepad used in this panel too
            if (capturing < 0) {
                com.limelight.ui.Keys.follow(activity, event);
            }
            if (capturing >= 0) {
                // The volume keeps its own job
                if (code == KeyEvent.KEYCODE_VOLUME_UP || code == KeyEvent.KEYCODE_VOLUME_DOWN) {
                    return false;
                }
                if (event.getAction() == KeyEvent.ACTION_DOWN) {
                    if (event.getRepeatCount() == 0) {
                        held.add(code);
                        pressed.add(code);
                        Journal.add("Raccourci : touche " + KeyEvent.keyCodeToString(code));
                        waiting.setText(Shortcuts.names(activity, pressed));
                        handler.removeCallbacks(giveUp);
                        handler.postDelayed(giveUp, PATIENCE);
                    }
                } else if (held.remove(code) && held.isEmpty()) {
                    // A release whose press was seen here: the A that started this is not one
                    Shortcuts.set(activity, Shortcuts.padType(chosen), Shortcuts.ACTIONS[capturing], pressed);
                    stopCapture();
                }
                return true;
            }
            // B goes back to the list first, and only then closes
            if (chosen != null && (code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_BUTTON_B)) {
                if (event.getAction() == KeyEvent.ACTION_UP) {
                    int index = 0;
                    java.util.List<InputDevice> all = BuiltinGamepad.shown();
                    for (int i = 0; i < all.size(); i++) {
                        if (all.get(i).getId() == chosen.getId()) {
                            index = i;
                        }
                    }
                    pads(Math.max(0, index));
                }
                return true;
            }
            return false;
        }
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
