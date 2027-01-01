package com.limelight.ui;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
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
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.limelight.R;
import com.limelight.utils.CacheHelper;

import java.io.File;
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
    private int start;

    /** A list of a PC's settings, opening on the line just changed. */
    public static Dialog showSettings(Activity activity, String name, String under, int start,
                                      List<Option> options) {
        GameDialog dialog = new GameDialog(activity);
        dialog.under = under;
        dialog.start = start;
        return dialog.build(null, name, 0, null, 0, options);
    }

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

        LinearLayout panel = new LinearLayout(activity);
        panel.setGravity(Gravity.CENTER_VERTICAL);
        panel.setPadding(px(44), px(36), px(44), px(28));
        panel.setBackground(box(0xFF17141F, 44));

        boolean game = pcUuid != null;
        FrameLayout cover = new FrameLayout(activity);
        cover.setBackground(box(0xFF2C2838, 22));
        cover.setClipToOutline(true);
        File file = game ? CacheHelper.openPath(false, activity.getCacheDir(), "boxart", pcUuid, appId + ".png") : null;
        Bitmap art = file != null && file.exists() ? BitmapFactory.decodeFile(file.getAbsolutePath()) : null;
        if (art != null) {
            ImageView image = new ImageView(activity);
            image.setImageBitmap(art);
            image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            cover.addView(image, -1, -1);
        }
        if (game) {
            panel.addView(cover, new LinearLayout.LayoutParams(px(270), px(405)));
        }

        LinearLayout side = new LinearLayout(activity);
        side.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams beside = new LinearLayout.LayoutParams(0, -2, 1);
        beside.leftMargin = game ? px(48) : 0;
        panel.addView(side, beside);

        TextView title = text(name, 46, Color.WHITE);
        title.setMaxLines(2);
        title.setEllipsize(TextUtils.TruncateAt.END);
        side.addView(title, at(-1, -2, 0));
        if (under != null) {
            TextView line = text(under, 26, 0xFFA9A1B8);
            line.setTypeface(Typeface.DEFAULT);
            side.addView(line, at(-1, -2, 4));
        }
        if (badgeText != null) {
            TextView badge = text(badgeText, 24, 0xFF06210F);
            badge.setAllCaps(true);
            badge.setBackground(box(badgeColour, 30));
            badge.setPadding(px(24), px(8), px(24), px(8));
            side.addView(badge, at(-2, -2, 10));
        }
        TextView first = null;
        for (int i = 0; i < options.size(); i++) {
            TextView button = button(options.get(i), dialog);
            side.addView(button, at(-1, -2, i == 0 ? 24 : 12));
            if (i == 0 || i == start) {
                first = button;
            }
        }
        side.addView(Keys.bar(activity, Keys.SELECT, Keys.BACK), at(-2, -2, 22));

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
        window.setLayout(px(game ? 1120 : 780), WindowManager.LayoutParams.WRAP_CONTENT);
        if (first != null) {
            first.requestFocus();
        }
        return dialog;
    }

    private TextView button(Option option, Dialog dialog) {
        TextView view = text(option.label, 30, Color.WHITE);
        if (option.detail != null) {
            android.text.SpannableString both = new android.text.SpannableString(option.label + "\n" + option.detail);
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
        view.setTag(TAG);
        view.setGravity(Gravity.CENTER_VERTICAL);
        StateListDrawable look = new StateListDrawable();
        look.addState(new int[]{android.R.attr.state_focused}, box(Color.WHITE, 44));
        look.addState(new int[]{android.R.attr.state_pressed}, box(Color.WHITE, 44));
        look.addState(new int[0], box(0xFF2C2838, 44));
        view.setBackground(look);
        view.setTextColor(new android.content.res.ColorStateList(
                new int[][]{{android.R.attr.state_focused}, {android.R.attr.state_pressed}, {}},
                new int[]{0xFF0B0A10, 0xFF0B0A10, Color.WHITE}));
        view.setFocusable(true);
        view.setMinHeight(px(76));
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
