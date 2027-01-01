package com.limelight.utils;

import android.animation.ObjectAnimator;
import android.app.Activity;
import android.app.Dialog;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.graphics.drawable.ClipDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import com.limelight.R;

import java.io.File;
import java.util.List;

/** What is shown while a game starts: its box art, the progress and the gamepads. */
public final class LaunchScreen {
    /** Read again while the screen is up: pads may come and go. */
    public interface Pads {
        /** One entry per pad: player number, then name. */
        List<String[]> list();
    }

    // Connection steps reported while a stream starts, the game launch included
    private static final int STEPS = 12;
    // Share of the bar used before the stream itself: network, VPN, speed test
    private static final float PREPARED = 0.3f;
    private static final int ACCENT = 0xFFFF8A4C;
    private static final int BAR_MAX = 1000;

    private final Activity activity;
    private final String gameName;
    private final Pads pads;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final float unit;

    private Dialog dialog;
    private ProgressBar bar;
    private ObjectAnimator animation;
    private TextView status;
    private LinearLayout players;
    private LinearLayout facts;
    private TextView heading;
    private final java.util.Map<String, TextView> values = new java.util.HashMap<>();
    private final float from;
    private final Runnable cancelled;
    private String shownPads = "";
    private int step;

    /**
     * @param preparing before the game screen (network, speed test), or the game screen itself
     * @param cancelled what B does
     */
    public LaunchScreen(Activity activity, String pcUuid, int appId, String gameName, String pcName,
                        boolean preparing, Pads pads, Runnable cancelled) {
        this.from = preparing ? 0 : PREPARED;
        this.cancelled = cancelled;
        this.activity = activity;
        this.gameName = gameName;
        this.pads = pads;
        android.util.DisplayMetrics metrics = activity.getResources().getDisplayMetrics();
        int wide = Math.max(metrics.widthPixels, metrics.heightPixels);
        int high = Math.min(metrics.widthPixels, metrics.heightPixels);
        unit = Math.min(wide / 1600f, high / 900f);
        build(cover(pcUuid, appId), pcName);
        refresh();
    }

    private Bitmap cover(String pcUuid, int appId) {
        if (pcUuid == null) {
            return null;
        }
        File file = CacheHelper.openPath(false, activity.getCacheDir(), "boxart", pcUuid, appId + ".png");
        Bitmap bitmap = file.exists() ? BitmapFactory.decodeFile(file.getAbsolutePath()) : null;
        Journal.add("Lancement : jaquette " + (bitmap == null ? "absente" : bitmap.getWidth() + "x" + bitmap.getHeight()));
        return bitmap;
    }

    private void build(Bitmap art, String pcName) {
        dialog = new Dialog(activity, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        FrameLayout root = new FrameLayout(activity);
        root.setBackgroundColor(0xFF121017);

        if (art != null) {
            ImageView back = new ImageView(activity);
            back.setScaleType(ImageView.ScaleType.CENTER_CROP);
            back.setImageBitmap(blur(art));
            root.addView(back, new FrameLayout.LayoutParams(-1, -1));
            View shade = new View(activity);
            shade.setBackgroundColor(0x9E000000);
            root.addView(shade, new FrameLayout.LayoutParams(-1, -1));
        }

        LinearLayout row = new LinearLayout(activity);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(px(140), 0, px(100), 0);
        root.addView(row, new FrameLayout.LayoutParams(-1, -1));

        FrameLayout card = new FrameLayout(activity);
        card.setBackground(rounded(0xFF241F30, 24));
        card.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), px(24));
            }
        });
        card.setClipToOutline(true);
        card.setElevation(px(24));
        if (art != null) {
            ImageView front = new ImageView(activity);
            front.setScaleType(ImageView.ScaleType.CENTER_CROP);
            front.setImageBitmap(art);
            card.addView(front, new FrameLayout.LayoutParams(-1, -1));
        } else {
            TextView name = text(gameName, 44, Color.WHITE, true);
            name.setGravity(Gravity.CENTER);
            name.setPadding(px(24), px(24), px(24), px(24));
            card.addView(name, new FrameLayout.LayoutParams(-1, -1));
        }
        row.addView(card, new LinearLayout.LayoutParams(px(433), px(650)));

        LinearLayout column = new LinearLayout(activity);
        column.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams right = new LinearLayout.LayoutParams(0, -2, 1);
        right.leftMargin = px(54);
        row.addView(column, right);

        TextView title = text(gameName, 64, Color.WHITE, true);
        title.setMaxLines(2);
        title.setEllipsize(TextUtils.TruncateAt.END);
        column.addView(title);
        if (pcName != null) {
            column.addView(text(pcName, 27, 0xFFC9C2D6, false), below(4));
        }
        facts = new LinearLayout(activity);
        facts.setOrientation(LinearLayout.VERTICAL);
        column.addView(facts, below(16));

        bar = new ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal);
        LayerDrawable layers = new LayerDrawable(new android.graphics.drawable.Drawable[]{
                rounded(0x2EFFFFFF, 7),
                new ClipDrawable(rounded(ACCENT, 7), Gravity.START, ClipDrawable.HORIZONTAL)});
        layers.setId(0, android.R.id.background);
        layers.setId(1, android.R.id.progress);
        bar.setProgressDrawable(layers);
        bar.setMax(BAR_MAX);
        LinearLayout.LayoutParams barPlace = new LinearLayout.LayoutParams(-1, px(12));
        barPlace.topMargin = px(28);
        bar.setProgress((int) (from * BAR_MAX));
        column.addView(bar, barPlace);

        status = text(activity.getString(R.string.launch_connecting), 26, Color.WHITE, false);
        column.addView(status, below(12));

        heading = text(activity.getString(R.string.launch_players), 24, 0xFFC9C2D6, true);
        column.addView(heading, below(22));

        players = new LinearLayout(activity);
        players.setOrientation(LinearLayout.VERTICAL);
        column.addView(players, below(10));


        FrameLayout.LayoutParams corner = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.START);
        corner.setMargins(px(48), 0, 0, px(24));
        root.addView(com.limelight.ui.Keys.bar(activity, com.limelight.ui.Keys.CANCEL), corner);
        // Nobody guesses the combination: it is shown while the game loads
        LinearLayout leave = new LinearLayout(activity);
        leave.setGravity(Gravity.CENTER_VERTICAL);
        leave.addView(text(activity.getString(R.string.keys_leave), 24, 0xFFC9C2D6, false));
        LinearLayout.LayoutParams gap = new LinearLayout.LayoutParams(-2, -2);
        gap.leftMargin = px(16);
        java.util.Set<Integer> own = Shortcuts.get(activity, Shortcuts.padType(android.view.InputDevice.getDevice(
                com.limelight.binding.input.BuiltinGamepad.lead)), Shortcuts.LEAVE);
        if (own.isEmpty()) {
            leave.addView(com.limelight.ui.Keys.bar(activity, com.limelight.ui.Keys.LEAVE), gap);
        } else {
            ((TextView) leave.getChildAt(0)).setText(activity.getString(R.string.keys_leave_own,
                    Shortcuts.names(activity, own)));
        }
        FrameLayout.LayoutParams other = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.END);
        other.setMargins(0, 0, px(48), px(24));
        root.addView(leave, other);
        dialog.setContentView(root, new ViewGroup.LayoutParams(-1, -1));
        dialog.setCancelable(true);
        dialog.setCanceledOnTouchOutside(false);
        dialog.setOnCancelListener(d -> {
            handler.removeCallbacksAndMessages(null);
            cancelled.run();
        });

        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.BLACK));
            window.setLayout(-1, -1);
            window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
            window.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        }
        if (!activity.isFinishing()) {
            dialog.show();
            moveTo(from == 0 ? PREPARED * 0.9f : from + (1 - from) / STEPS,
                    from == 0 ? 9000 : 2000);
        }
    }

    /** A connection step begins. */
    public void stage(final String stage) {
        activity.runOnUiThread(() -> {
            int text;
            if (stage.equals(gameName)) {
                text = R.string.launch_starting;
            } else if (stage.contains("video")) {
                text = R.string.launch_video;
            } else if (stage.contains("audio")) {
                text = R.string.launch_sound;
            } else if (stage.contains("input")) {
                text = R.string.launch_pads;
            } else {
                text = R.string.launch_connecting;
            }
            status.setText(text);
            step = Math.min(step + 1, STEPS - 1);
            // Creeps towards the next step, so that a long one does not look stuck
            moveTo(from + (1 - from) * (step + 0.9f) / STEPS, stage.equals(gameName) ? 15000 : 1500);
        });
    }

    /** Adds a line about the stream, or updates it. */
    public void fact(final String label, final String value) {
        activity.runOnUiThread(() -> {
            TextView shown = values.get(label);
            if (shown == null) {
                LinearLayout line = new LinearLayout(activity);
                line.addView(text(label, 25, 0xFF9D95AD, false),
                        new LinearLayout.LayoutParams(px(160), -2));
                shown = text(value, 25, Color.WHITE, true);
                line.addView(shown);
                values.put(label, shown);
                facts.addView(line, below(4));
            }
            shown.setText(value);
        });
    }

    /** Network, picture and bitrate of the stream; a bitrate of 0 is the profile's own. */
    public void describe(int autoKbps, int measuredKbps) {
        com.limelight.preferences.PreferenceConfiguration config =
                com.limelight.preferences.PreferenceConfiguration.readPreferences(activity);
        fact(activity.getString(R.string.launch_network), StreamMode.sideName(activity));
        fact(activity.getString(R.string.launch_quality),
                config.height + "p  ·  " + Math.round(config.fps) + " FPS");
        String rate;
        if (autoKbps > 0) {
            rate = activity.getString(R.string.launch_rate_auto, autoKbps / 1000f, measuredKbps / 1000f);
        } else {
            android.net.ConnectivityManager network = (android.net.ConnectivityManager)
                    activity.getSystemService(android.content.Context.CONNECTIVITY_SERVICE);
            int kbps = network.isActiveNetworkMetered() ? config.meteredBitrate : config.bitrate;
            rate = activity.getString(R.string.launch_rate, kbps / 1000f);
        }
        fact(activity.getString(R.string.launch_rate_label), rate);
    }

    public void testing() {
        fact(activity.getString(R.string.launch_rate_label), activity.getString(R.string.launch_rate_testing));
        setMessage(activity.getString(R.string.speed_test_running));
    }

    public void setMessage(final String message) {
        activity.runOnUiThread(() -> status.setText(message));
    }

    public void dismiss() {
        activity.runOnUiThread(() -> {
            handler.removeCallbacksAndMessages(null);
            if (animation != null) {
                animation.cancel();
            }
            if (dialog.isShowing()) {
                try {
                    dialog.dismiss();
                } catch (IllegalArgumentException ignored) {
                    // The activity's window is already gone
                }
            }
        });
    }

    private void moveTo(float share, long duration) {
        if (animation != null) {
            animation.cancel();
        }
        animation = ObjectAnimator.ofInt(bar, "progress", bar.getProgress(), (int) (share * BAR_MAX));
        animation.setInterpolator(new DecelerateInterpolator());
        animation.setDuration(duration);
        animation.start();
    }

    private void refresh() {
        List<String[]> list = pads.list();
        StringBuilder now = new StringBuilder();
        for (String[] pad : list) {
            now.append(pad[0]).append(pad[1]).append(';');
        }
        if (!now.toString().equals(shownPads)) {
            shownPads = now.toString();
            players.removeAllViews();
            heading.setVisibility(list.isEmpty() ? View.GONE : View.VISIBLE);
            for (String[] pad : list) {
                LinearLayout chip = new LinearLayout(activity);
                chip.setGravity(Gravity.CENTER_VERTICAL);
                chip.setBackground(rounded(0x1FFFFFFF, 20));
                chip.setPadding(px(20), 0, px(20), 0);
                TextView number = text(pad[0], 26, 0xFF1A0D2A, true);
                number.setGravity(Gravity.CENTER);
                number.setBackground(rounded(ACCENT, 24));
                chip.addView(number, new LinearLayout.LayoutParams(px(44), px(44)));
                TextView name = text(pad[1], 26, Color.WHITE, true);
                name.setSingleLine(true);
                name.setEllipsize(TextUtils.TruncateAt.END);
                name.setPadding(px(20), 0, 0, 0);
                chip.addView(name);
                LinearLayout.LayoutParams place = new LinearLayout.LayoutParams(px(520), px(62));
                place.bottomMargin = px(10);
                players.addView(chip, place);
            }
        }
        handler.postDelayed(this::refresh, 700);
    }

    private TextView text(String value, int size, int colour, boolean bold) {
        TextView view = new TextView(activity);
        view.setText(value);
        view.setTextSize(TypedValue.COMPLEX_UNIT_PX, size * unit);
        view.setTextColor(colour);
        if (bold) {
            view.setTypeface(Typeface.DEFAULT_BOLD);
        }
        return view;
    }

    private LinearLayout.LayoutParams below(int margin) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2, -2);
        params.topMargin = px(margin);
        return params;
    }

    private GradientDrawable rounded(int colour, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(colour);
        shape.setCornerRadius(px(radius));
        return shape;
    }

    private int px(int value) {
        return Math.round(value * unit);
    }

    /** A very small copy, smoothed: stretched over the screen it makes a soft background. */
    public static Bitmap blur(Bitmap art) {
        int width = 80;
        int height = Math.max(1, width * art.getHeight() / art.getWidth());
        Bitmap small = Bitmap.createScaledBitmap(art, width, height, true)
                .copy(Bitmap.Config.ARGB_8888, true);
        int[] from = new int[width * height];
        int[] to = new int[width * height];
        small.getPixels(from, 0, width, 0, 0, width, height);
        for (int pass = 0; pass < 3; pass++) {
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    int red = 0, green = 0, blue = 0, count = 0;
                    for (int dy = -3; dy <= 3; dy++) {
                        for (int dx = -3; dx <= 3; dx++) {
                            int px = Math.min(width - 1, Math.max(0, x + dx));
                            int py = Math.min(height - 1, Math.max(0, y + dy));
                            int colour = from[py * width + px];
                            red += Color.red(colour);
                            green += Color.green(colour);
                            blue += Color.blue(colour);
                            count++;
                        }
                    }
                    to[y * width + x] = Color.rgb(red / count, green / count, blue / count);
                }
            }
            int[] swap = from;
            from = to;
            to = swap;
        }
        small.setPixels(from, 0, width, 0, 0, width, height);
        return Bitmap.createScaledBitmap(small, width * 4, height * 4, true);
    }
}
