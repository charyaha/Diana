package com.limelight.ui;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.preference.PreferenceManager;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import com.limelight.R;

/**
 * The discreet reminder of what the buttons do. Only the drawings change with the chosen style:
 * the buttons are told apart by their place on the gamepad, not by what is printed on them.
 */
public final class Keys extends View {
    public static final String PREF = "key_glyphs";
    /** Bottom button, left button, right button, the two shoulders. */
    private static final int BOTTOM = 0, LEFT = 1, RIGHT = 2, SHOULDERS = 3;
    /** The four of the combination that leaves a game, drawn without words. */
    private static final int L = 4, R1 = 5, SELECT_BUTTON = 6, START = 7;
    private static final String TAG = "keys";

    public static final int[] SELECT = {BOTTOM, R.string.keys_select};
    public static final int[] PLAY = {BOTTOM, R.string.keys_play};
    public static final int[] OPTIONS = {LEFT, R.string.keys_options};
    public static final int[] BACK = {RIGHT, R.string.keys_back};
    public static final int[] CANCEL = {RIGHT, R.string.keys_cancel};
    public static final int[] TABS = {SHOULDERS, R.string.keys_tabs};
    public static final int[][] LEAVE = {{L, 0}, {R1, 0}, {SELECT_BUTTON, 0}, {START, 0}};

    private final int[][] items;
    private String forced;
    private final float unit;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private Keys(Context context, int[][] items) {
        super(context);
        this.items = items;
        android.util.DisplayMetrics metrics = context.getResources().getDisplayMetrics();
        unit = Math.min(metrics.widthPixels / 1920f, metrics.heightPixels / 1080f);
        setTag(TAG);
    }

    public static Keys bar(Context context, int[]... items) {
        return new Keys(context, items);
    }

    /** The drawings of one style whatever the setting says, to choose between them. */
    public static Keys preview(Context context, String style, int[]... items) {
        Keys keys = new Keys(context, items);
        keys.forced = style;
        return keys;
    }

    /** At the bottom left of a screen; the content makes room for it when asked to. */
    public static void corner(Activity activity, boolean makeRoom, int[]... items) {
        add(activity.findViewById(android.R.id.content), makeRoom, items);
    }

    /** Starts the hints of a screen under the left edge of what is above them. */
    public static void indent(Activity activity, int pixels) {
        View keys = activity.findViewById(android.R.id.content).findViewWithTag(TAG);
        if (keys != null) {
            ViewGroup.MarginLayoutParams place = (ViewGroup.MarginLayoutParams) keys.getLayoutParams();
            place.leftMargin = pixels;
            keys.setLayoutParams(place);
        }
    }

    /** At the bottom left of a window already shown. */
    public static <T extends Dialog> T on(T dialog) {
        if (dialog != null && dialog.getWindow() != null) {
            // A full screen window has its own empty bottom: making room would leave a bare strip
            boolean full = dialog.getWindow().getAttributes().height == ViewGroup.LayoutParams.MATCH_PARENT;
            add(dialog.getWindow().getDecorView().findViewById(android.R.id.content), !full,
                    new int[][]{SELECT, BACK});
        }
        return dialog;
    }

    private static void add(View content, boolean makeRoom, int[][] items) {
        if (!(content instanceof FrameLayout) || content.findViewWithTag(TAG) != null) {
            return;
        }
        FrameLayout frame = (FrameLayout) content;
        Keys keys = new Keys(frame.getContext(), items);
        if (makeRoom && frame.getChildCount() > 0) {
            View under = frame.getChildAt(0);
            ViewGroup.MarginLayoutParams params = (ViewGroup.MarginLayoutParams) under.getLayoutParams();
            params.bottomMargin += keys.high() + keys.px(40);
            under.setLayoutParams(params);
        }
        FrameLayout.LayoutParams place = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.LEFT);
        place.leftMargin = keys.px(48);
        place.bottomMargin = keys.px(28);
        frame.addView(keys, place);
    }

    private int px(float value) {
        return Math.round(value * unit);
    }

    private int high() {
        return px(48);
    }

    private String style() {
        return forced != null ? forced : current(getContext());
    }

    /** The gamepad last pressed: its maker's drawings, and what identifies it. */
    private static String held, heldPad;

    /** Remembers the gamepad in the hands; true when the drawings may change with it. */
    public static boolean holding(android.view.InputDevice pad) {
        if (pad == null) {
            boolean had = held != null;
            held = heldPad = null;
            return had;
        }
        if (!com.limelight.binding.input.BuiltinGamepad.isGamepad(pad)) {
            return false;
        }
        String style = pad.getVendorId() == 0x054c ? "ps" : pad.getVendorId() == 0x057e ? "switch" : "xbox";
        String id = id(pad);
        boolean changed = !style.equals(held) || !id.equals(heldPad);
        held = style;
        heldPad = id;
        return changed;
    }

    /** What a choice is remembered under: the console's own buttons count as one gamepad. */
    private static String id(android.view.InputDevice pad) {
        return com.limelight.utils.Shortcuts.CONSOLE.equals(com.limelight.utils.Shortcuts.padType(pad))
                ? com.limelight.utils.Shortcuts.CONSOLE : String.valueOf(pad.getDescriptor());
    }

    private static String key(String descriptor) {
        return PREF + "_pad_" + descriptor;
    }

    /** The drawings chosen for this gamepad, "auto" when none. */
    public static String chosenFor(Context context, android.view.InputDevice pad) {
        return PreferenceManager.getDefaultSharedPreferences(context)
                .getString(key(id(pad)), "auto");
    }

    public static void chooseFor(Context context, android.view.InputDevice pad, String style) {
        PreferenceManager.getDefaultSharedPreferences(context).edit()
                .putString(key(id(pad)), style).apply();
    }

    /** The screen follows the gamepad that moves. */
    public static void follow(Activity activity, android.view.KeyEvent event) {
        if (event.getAction() == android.view.KeyEvent.ACTION_DOWN && event.getDevice() != null
                && holding(event.getDevice())) {
            redraw(activity);
        }
    }

    /** Draws the hints of a screen again, after a choice. */
    public static void redraw(Activity activity) {
        redrawAll(activity.getWindow().getDecorView());
    }

    private static void redrawAll(View view) {
        if (view instanceof Keys) {
            ((Keys) view).redraw();
        } else if (view instanceof ViewGroup) {
            for (int i = 0; i < ((ViewGroup) view).getChildCount(); i++) {
                redrawAll(((ViewGroup) view).getChildAt(i));
            }
        }
    }

    /** The gamepad's own choice first, then the general one, else the gamepad in the hands. */
    public static String current(Context context) {
        if (heldPad != null) {
            String own = PreferenceManager.getDefaultSharedPreferences(context).getString(key(heldPad), "auto");
            if (!"auto".equals(own)) {
                return own;
            }
        }
        // No button pressed yet: what was chosen for a gamepad that is there
        if (heldPad == null) {
            for (android.view.InputDevice pad : com.limelight.binding.input.BuiltinGamepad.connected()) {
                String own = chosenFor(context, pad);
                if (!"auto".equals(own)) {
                    return own;
                }
            }
        }
        String chosen = PreferenceManager.getDefaultSharedPreferences(context).getString(PREF, "auto");
        if (!"auto".equals(chosen)) {
            return chosen;
        }
        if (held != null) {
            return held;
        }
        // A PlayStation or Nintendo pad connected wins over the built-in controls
        for (android.view.InputDevice pad : com.limelight.binding.input.BuiltinGamepad.connected()) {
            if (pad.getVendorId() == 0x054c) {
                return "ps";
            }
            if (pad.getVendorId() == 0x057e) {
                return "switch";
            }
        }
        return "xbox";
    }

    /** Once: the style picked by the former setup question gives way to the automatic one. */
    public static void followGamepad(Context context) {
        android.content.SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        if (!prefs.getBoolean("key_glyphs_follow", false)) {
            prefs.edit().remove(PREF).putBoolean("key_glyphs_follow", true).apply();
        }
    }

    private final android.hardware.input.InputManager.InputDeviceListener pads =
            new android.hardware.input.InputManager.InputDeviceListener() {
                @Override public void onInputDeviceAdded(int id) { redraw(); }
                @Override public void onInputDeviceRemoved(int id) { redraw(); }
                @Override public void onInputDeviceChanged(int id) { redraw(); }
            };

    private void redraw() {
        requestLayout();
        invalidate();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        ((android.hardware.input.InputManager) getContext().getSystemService(Context.INPUT_SERVICE))
                .registerInputDeviceListener(pads, null);
        redraw();
    }

    @Override
    protected void onDetachedFromWindow() {
        ((android.hardware.input.InputManager) getContext().getSystemService(Context.INPUT_SERVICE))
                .unregisterInputDeviceListener(pads);
        super.onDetachedFromWindow();
    }

    /** What is printed in a button, null for the PlayStation shapes. */
    static String letter(String style, int key) {
        boolean nintendo = "switch".equals(style);
        boolean sony = "ps".equals(style);
        if (key == SHOULDERS) {
            return nintendo ? "L/R" : sony ? "L1/R1" : "LB/RB";
        } else if (key == L) {
            return nintendo ? "L" : sony ? "L1" : "LB";
        } else if (key == R1) {
            return nintendo ? "R" : sony ? "R1" : "RB";
        } else if (key == SELECT_BUTTON) {
            return nintendo ? "\u2212" : sony ? "Create" : "Select";
        } else if (key == START) {
            return nintendo ? "+" : sony ? "Options" : "Start";
        }
        if ("ps".equals(style)) {
            return null;
        }
        return ("switch".equals(style) ? new String[]{"B", "Y", "A"} : new String[]{"A", "X", "B"})[key];
    }

    private float glyphWidth(int key) {
        if (key < SHOULDERS) {
            return 40 * unit;
        }
        paint.setTextSize(20 * unit);
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        return Math.max(40 * unit, paint.measureText(letter(style(), key)) + 24 * unit);
    }

    private float words(int id) {
        paint.setTextSize(24 * unit);
        paint.setTypeface(Typeface.DEFAULT);
        return paint.measureText(getContext().getString(id));
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        float width = 0;
        for (int[] item : items) {
            width += glyphWidth(item[0]) + (item[1] == 0 ? 30 * unit
                    : 14 * unit + words(item[1]) + 54 * unit);
        }
        setMeasuredDimension(resolveSize((int) Math.ceil(width), widthSpec), high());
    }

    @Override
    protected void onDraw(Canvas canvas) {
        String style = style();
        float x = 0;
        float middle = getHeight() / 2f;
        for (int[] item : items) {
            float wide = glyphWidth(item[0]);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0x33FFFFFF);
            canvas.drawRoundRect(x, middle - 20 * unit, x + wide, middle + 20 * unit,
                    20 * unit, 20 * unit, paint);
            paint.setColor(0xFFE8E4EF);
            String letter = letter(style, item[0]);
            float centre = x + wide / 2;
            if (letter != null) {
                paint.setTextSize((item[0] >= SHOULDERS ? 20 : 24) * unit);
                paint.setTypeface(Typeface.DEFAULT_BOLD);
                paint.setTextAlign(Paint.Align.CENTER);
                canvas.drawText(letter, centre, middle - (paint.ascent() + paint.descent()) / 2, paint);
                paint.setTextAlign(Paint.Align.LEFT);
            } else {
                float half = 8 * unit;
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(3 * unit);
                if (item[0] == BOTTOM) {
                    canvas.drawLine(centre - half, middle - half, centre + half, middle + half, paint);
                    canvas.drawLine(centre - half, middle + half, centre + half, middle - half, paint);
                } else if (item[0] == LEFT) {
                    canvas.drawRect(centre - half, middle - half, centre + half, middle + half, paint);
                } else {
                    canvas.drawCircle(centre, middle, 9 * unit, paint);
                }
                paint.setStyle(Paint.Style.FILL);
            }
            if (item[1] == 0) {
                if (item != items[items.length - 1]) {
                    paint.setTextSize(24 * unit);
                    paint.setColor(0xFFA9A1B8);
                    canvas.drawText("+", x + wide + 8 * unit,
                            middle - (paint.ascent() + paint.descent()) / 2, paint);
                }
                x += wide + 30 * unit;
                continue;
            }
            x += wide + 14 * unit;
            paint.setColor(0xFFA9A1B8);
            float text = words(item[1]);
            canvas.drawText(getContext().getString(item[1]), x,
                    middle - (paint.ascent() + paint.descent()) / 2, paint);
            x += text + 54 * unit;
        }
    }
}
