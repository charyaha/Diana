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
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.limelight.R;
import com.limelight.utils.CacheHelper;

import java.io.File;

/** Another game is running: resume it, close it for the chosen one, or neither. */
public final class RunningDialog {
    private final Activity activity;
    private final float unit;

    private RunningDialog(Activity activity) {
        this.activity = activity;
        android.util.DisplayMetrics metrics = activity.getResources().getDisplayMetrics();
        unit = Math.min(metrics.widthPixels / 1920f, metrics.heightPixels / 1080f);
    }

    public static Dialog show(Activity activity, String pcUuid, String running, int runningId,
                              String next, int nextId, Runnable resume, Runnable start) {
        return new RunningDialog(activity).build(pcUuid, running, runningId, next, nextId, resume, start);
    }

    private Dialog build(String pcUuid, String running, int runningId, String next, int nextId,
                         Runnable resume, Runnable start) {
        Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout panel = new LinearLayout(activity);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setGravity(Gravity.CENTER_HORIZONTAL);
        panel.setPadding(px(60), px(50), px(60), px(50));
        panel.setBackground(box(0xFF17141F, 44));

        LinearLayout covers = new LinearLayout(activity);
        covers.setGravity(Gravity.CENTER);
        LinearLayout current = new LinearLayout(activity);
        current.setOrientation(LinearLayout.VERTICAL);
        current.setGravity(Gravity.CENTER_HORIZONTAL);
        current.addView(cover(pcUuid, runningId, 220, 330, 1f));
        TextView badge = text(activity.getString(R.string.row_running), 24, 0xFF06210F, true);
        badge.setAllCaps(true);
        badge.setBackground(box(0xFF4ADE80, 30));
        badge.setPadding(px(24), px(8), px(24), px(8));
        current.addView(badge, sized(-2, -2, -24));
        covers.addView(current);
        covers.addView(text("\u2192", 70, 0xFFFF8A4C, true), new LinearLayout.LayoutParams(px(160), -2));
        covers.addView(cover(pcUuid, nextId, 220, 330, 0.55f));
        panel.addView(covers, sized(-1, -2, 0));

        TextView title = text(activity.getString(R.string.running_title, running), 50, Color.WHITE, true);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        panel.addView(title, sized(-1, -2, 14));
        TextView body = text(activity.getString(R.string.running_body, next), 28, 0xFFC9C2D6, false);
        body.setMaxLines(3);
        panel.addView(body, sized(-1, -2, 8));

        LinearLayout row = new LinearLayout(activity);
        row.setGravity(Gravity.CENTER);
        TextView cancel = button(activity.getString(android.R.string.cancel), dialog, null);
        TextView again = button(activity.getString(R.string.running_resume), dialog, resume);
        TextView close = button(activity.getString(R.string.running_start), dialog, start);
        row.addView(cancel, weighted(2, 0));
        row.addView(again, weighted(4, 26));
        row.addView(close, weighted(3, 26));
        panel.addView(row, sized(-1, px(96), 44));

        panel.addView(Keys.bar(activity, Keys.SELECT, Keys.BACK), sized(-2, -2, 24));

        dialog.setContentView(panel);
        Window window = dialog.getWindow();
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        window.setDimAmount(0.85f);
        // The safe choice has the selection: a hasty press closes nothing
        again.setFocusableInTouchMode(true);
        dialog.show();
        window.setLayout(px(1320), WindowManager.LayoutParams.WRAP_CONTENT);
        again.requestFocus();
        return dialog;
    }

    private View cover(String pcUuid, int appId, int width, int height, float alpha) {
        FrameLayout frame = new FrameLayout(activity);
        frame.setBackground(box(0xFF2C2838, 22));
        frame.setClipToOutline(true);
        frame.setAlpha(alpha);
        File file = CacheHelper.openPath(false, activity.getCacheDir(), "boxart", pcUuid, appId + ".png");
        Bitmap art = file.exists() ? BitmapFactory.decodeFile(file.getAbsolutePath()) : null;
        if (art != null) {
            ImageView image = new ImageView(activity);
            image.setImageBitmap(art);
            image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            frame.addView(image, -1, -1);
        }
        frame.setLayoutParams(new LinearLayout.LayoutParams(px(width), px(height)));
        return frame;
    }

    private TextView button(String label, Dialog dialog, Runnable action) {
        TextView view = text(label, 30, Color.WHITE, true);
        StateListDrawable look = new StateListDrawable();
        look.addState(new int[]{android.R.attr.state_focused}, box(Color.WHITE, 48));
        look.addState(new int[]{android.R.attr.state_pressed}, box(Color.WHITE, 48));
        look.addState(new int[0], box(0xFF2C2838, 48));
        view.setBackground(look);
        view.setTextColor(new android.content.res.ColorStateList(
                new int[][]{{android.R.attr.state_focused}, {android.R.attr.state_pressed}, {}},
                new int[]{0xFF0B0A10, 0xFF0B0A10, Color.WHITE}));
        view.setFocusable(true);
        view.setMaxLines(2);
        view.setPadding(px(16), 0, px(16), 0);
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            view.setDefaultFocusHighlightEnabled(false);
        }
        view.setOnClickListener(v -> {
            // Without an action this is Cancel, the same as going back
            if (action == null) {
                dialog.cancel();
            } else {
                dialog.dismiss();
                action.run();
            }
        });
        return view;
    }

    private TextView text(String value, int size, int colour, boolean bold) {
        TextView view = new TextView(activity);
        view.setText(value);
        view.setTextSize(TypedValue.COMPLEX_UNIT_PX, size * unit);
        view.setTextColor(colour);
        view.setGravity(Gravity.CENTER);
        if (bold) {
            view.setTypeface(Typeface.DEFAULT_BOLD);
        }
        return view;
    }

    private GradientDrawable box(int colour, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(colour);
        shape.setCornerRadius(px(radius));
        return shape;
    }

    private LinearLayout.LayoutParams sized(int width, int height, int top) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(width, height);
        params.topMargin = px(top);
        return params;
    }

    private LinearLayout.LayoutParams weighted(float weight, int left) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -1, weight);
        params.leftMargin = px(left);
        return params;
    }

    private int px(int value) {
        return Math.round(value * unit);
    }
}
