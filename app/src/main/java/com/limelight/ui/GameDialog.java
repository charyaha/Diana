package com.limelight.ui;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.limelight.R;

import java.util.List;

/** What can be done with one game, opened with the options button. */
public final class GameDialog {
    public static class Option {
        final String label;
        final Runnable action;

        final String detail;

        public Option(String label, Runnable action) {
            this(label, null, action);
        }

        public Option(String label, String detail, Runnable action) {
            this.label = label;
            this.detail = detail;
            this.action = action;
        }
    }

    /** Marks the buttons of the list. */
    public static final String TAG = "game-option";

    private final Activity activity;
    private final float unit;

    private GameDialog(Activity activity) {
        this.activity = activity;
        android.util.DisplayMetrics metrics = activity.getResources().getDisplayMetrics();
        unit = Math.min(metrics.widthPixels / 1920f, metrics.heightPixels / 1080f);
    }

    public static Dialog show(Activity activity, String pcUuid, String name, int appId,
                              boolean running, List<Option> options) {
        return new GameDialog(activity).build(pcUuid, name, appId,
                running ? activity.getString(R.string.row_running) : null, 0xFF4ADE80, options);
    }

    /** The same window for a PC: no cover, its state under the name. */
    public static Dialog showPc(Activity activity, String name, String state, int colour, List<Option> options) {
        return new GameDialog(activity).build(null, name, 0, state, colour, options);
    }

    private String under;

    /** The choices while a game runs, the first one going back to it. */
    public static Dialog showLeave(Activity activity, String pcUuid, String name, int appId,
                                   String subtitle, List<Option> options) {
        GameDialog dialog = new GameDialog(activity);
        dialog.under = subtitle;
        return dialog.build(pcUuid, name, appId, null, 0, options);
    }

    private Dialog build(String pcUuid, String name, int appId, String badgeText, int badgeColour,
                         List<Option> options) {
        Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        // A page of its own: the name, then one line for each thing to do
        LinearLayout panel = new LinearLayout(activity);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(px(44), px(30), px(44), px(24));
        panel.setBackground(box(0xFF17141F, 44));

        LinearLayout head = new LinearLayout(activity);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = text(name, 46, Color.WHITE);
        title.setMaxLines(2);
        title.setEllipsize(TextUtils.TruncateAt.END);
        head.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        if (badgeText != null) {
            TextView badge = text("\u25CF  " + badgeText, 26, badgeColour);
            head.addView(badge);
        }
        panel.addView(head, at(-1, -2, 0));
        if (under != null) {
            TextView line = text(under, 26, 0xFFA9A1B8);
            line.setTypeface(Typeface.DEFAULT);
            panel.addView(line, at(-1, -2, 4));
        }

        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(box(0x12FFFFFF, 30));
        card.setPadding(px(10), px(8), px(10), px(8));
        panel.addView(card, at(-1, -2, 20));
        TextView first = null;
        for (Option option : options) {
            TextView button = button(option, dialog);
            card.addView(button, at(-1, -2, first == null ? 0 : 4));
            if (first == null) {
                first = button;
            }
        }
        panel.addView(Keys.bar(activity, Keys.SELECT, Keys.BACK), at(-2, -2, 18));

        ScrollView scroll = new ScrollView(activity);
        scroll.addView(panel);
        dialog.setContentView(scroll);
        Window window = dialog.getWindow();
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        window.setDimAmount(0.85f);
        if (first != null) {
            first.setFocusableInTouchMode(true);
        }
        dialog.show();
        window.setLayout(px(1300), WindowManager.LayoutParams.WRAP_CONTENT);
        if (first != null) {
            first.requestFocus();
        }
        return dialog;
    }

    /** The drawing, the explanation and the colour that go with an entry, found by its name. */
    private static final int[][] LOOKS = {
            {R.string.game_play, R.drawable.dock_play, R.string.list_play, 0},
            {R.string.game_resume, R.drawable.dock_play, R.string.list_resume, 0},
            {R.string.game_close, R.drawable.dock_power, R.string.list_close, 1},
            {R.string.move_to_games, R.drawable.dock_move, R.string.list_move, 0},
            {R.string.move_to_others, R.drawable.dock_move, R.string.list_move, 0},
            {R.string.applist_menu_export_launcher, R.drawable.dock_export, R.string.list_export, 0},
            {R.string.applist_menu_hide_app, R.drawable.dock_hide, 0, 0},
            {R.string.applist_menu_details, R.drawable.dock_info, 0, 0},
            {R.string.title_details, R.drawable.dock_info, 0, 0},
            {R.string.pcview_menu_details, R.drawable.dock_info, 0, 0},
            {R.string.favorite_add, R.drawable.dock_star, R.string.list_favorite, 0},
            {R.string.favorite_remove, R.drawable.dock_star, 0, 0},
            {R.string.pc_rename, R.drawable.dock_pen, 0, 0},
            {R.string.title_pc_vpn, R.drawable.dock_vpn, R.string.list_vpn, 0},
            {R.string.pcview_menu_delete_pc, R.drawable.dock_trash, 0, 1},
            {R.string.pc_turn_on, R.drawable.dock_power, R.string.list_on, 0},
            {R.string.pcview_menu_pair_pc, R.drawable.dock_pc, 0, 0},
            {R.string.pcview_menu_pair_pc_otp, R.drawable.dock_pc, 0, 0}};

    private TextView button(Option option, Dialog dialog) {
        int icon = R.drawable.dock_more;
        String detail = option.detail;
        boolean red = false;
        for (int[] look : LOOKS) {
            // "★ " in front of a name does not change what it is
            if (option.label.endsWith(activity.getString(look[0]).replace("\u2605 ", ""))) {
                icon = look[1];
                red = look[3] == 1;
                if (detail == null && look[2] != 0) {
                    detail = activity.getString(look[2]);
                }
                break;
            }
        }
        TextView view = text(option.label, 30, Color.WHITE);
        if (detail != null) {
            android.text.SpannableString both = new android.text.SpannableString(option.label + "\n" + detail);
            int from = option.label.length();
            both.setSpan(new android.text.style.RelativeSizeSpan(0.74f), from, both.length(), 0);
            both.setSpan(new android.text.style.StyleSpan(Typeface.NORMAL) {
                @Override
                public void updateDrawState(android.text.TextPaint paint) {
                    // Lighter than the label, and still readable on the white of the chosen one
                    paint.setTypeface(Typeface.DEFAULT);
                    paint.setAlpha(170);
                }

                @Override
                public void updateMeasureState(android.text.TextPaint paint) {
                    paint.setTypeface(Typeface.DEFAULT);
                }
            }, from, both.length(), 0);
            view.setText(both);
        }
        android.graphics.drawable.Drawable drawing = activity.getDrawable(icon).mutate();
        drawing.setBounds(0, 0, px(44), px(44));
        view.setCompoundDrawables(drawing, null, null, null);
        view.setCompoundDrawablePadding(px(34));
        int rest = red ? 0xFFFFB4A8 : Color.WHITE;
        drawing.setTintList(new android.content.res.ColorStateList(
                new int[][]{{android.R.attr.state_focused}, {android.R.attr.state_pressed}, {}},
                new int[]{0xFF0B0A10, 0xFF0B0A10, rest}));
        view.setTag(TAG);
        view.setGravity(Gravity.CENTER_VERTICAL);
        StateListDrawable look = new StateListDrawable();
        look.addState(new int[]{android.R.attr.state_focused}, box(Color.WHITE, 24));
        look.addState(new int[]{android.R.attr.state_pressed}, box(Color.WHITE, 24));
        look.addState(new int[0], box(0, 24));
        view.setBackground(look);
        view.setTextColor(new android.content.res.ColorStateList(
                new int[][]{{android.R.attr.state_focused}, {android.R.attr.state_pressed}, {}},
                new int[]{0xFF0B0A10, 0xFF0B0A10, rest}));
        view.setFocusable(true);
        view.setMinHeight(px(92));
        view.setPadding(px(40), px(8), px(40), px(8));
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            view.setDefaultFocusHighlightEnabled(false);
        }
        view.setOnClickListener(v -> {
            dialog.dismiss();
            option.action.run();
        });
        return view;
    }

    private TextView text(String value, int size, int colour) {
        TextView view = new TextView(activity);
        view.setText(value);
        view.setTextSize(TypedValue.COMPLEX_UNIT_PX, size * unit);
        view.setTextColor(colour);
        view.setTypeface(Typeface.DEFAULT_BOLD);
        return view;
    }

    private GradientDrawable box(int colour, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(colour);
        shape.setCornerRadius(px(radius));
        return shape;
    }

    private LinearLayout.LayoutParams at(int width, int height, int top) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(width, height);
        params.topMargin = px(top);
        return params;
    }

    private int px(int value) {
        return Math.round(value * unit);
    }
}
