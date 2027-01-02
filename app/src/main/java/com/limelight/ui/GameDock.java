package com.limelight.ui;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.os.BatteryManager;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.limelight.Game;
import com.limelight.GameMenu;
import com.limelight.R;
import com.limelight.binding.input.GameInputDevice;
import com.limelight.binding.input.KeyboardTranslator;
import com.limelight.utils.Journal;
import com.limelight.utils.PadMenu;
import com.limelight.utils.Shortcuts;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The menu over a running game: a bar at the bottom, and "more" beside it. The selection is moved
 * here rather than by Android, so that the stick glides at a steady pace and nothing is rebuilt.
 */
public final class GameDock extends Dialog {
    private static final int PANEL = 0xF217161C, TILE = 0x14FFFFFF, RED = 0xFFE11D48;
    private static final int FIRST_REPEAT = 280, REPEAT = 90;
    private static final int MIN_KBPS = 2000, MAX_KBPS = 150000;

    private enum Page { MAIN, PLUS, BITRATE, VOLUME, KEYS, COMMANDS }

    private final Activity activity;
    private final Game game;
    private final GameInputDevice device;
    private final float unit;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final List<View> items = new ArrayList<>();

    private FrameLayout root;
    private TextView chip, network, bar, amount;
    private View track;
    private Page page = Page.MAIN, parent = Page.MAIN;
    private int columns, selected;
    /** The direction held by a stick or a hat, 0 when at rest. */
    private int heldX, heldY;
    private int pressed;
    private int value, original, sent;

    private final Runnable repeat = new Runnable() {
        @Override
        public void run() {
            if (heldX != 0 || heldY != 0) {
                move(heldX, heldY);
                handler.postDelayed(this, REPEAT);
            }
        }
    };

    private final Runnable refresh = new Runnable() {
        @Override
        public void run() {
            status();
            handler.postDelayed(this, 1000);
        }
    };

    private final Runnable apply = this::applyBitrate;

    /**
     * Drawn in the game's own screen: a separate window washed the picture out on the Odin. The
     * window is only kept for a game shown on another display.
     */
    private final boolean embedded;
    private boolean up;

    @Override
    public void show() {
        if (!embedded) {
            super.show();
        } else if (!up) {
            up = true;
            activity.addContentView(root, new ViewGroup.LayoutParams(-1, -1));
            game.menuShown(true);
            onStart();
        }
    }

    @Override
    public void dismiss() {
        if (!embedded) {
            super.dismiss();
        } else if (up) {
            up = false;
            onStop();
            ViewGroup parent = (ViewGroup) root.getParent();
            if (parent != null) {
                parent.removeView(root);
            }
            game.menuShown(false);
        }
    }

    @Override
    public boolean isShowing() {
        return embedded ? up : super.isShowing();
    }

    /** Open, and part of the game's screen: the game hands it the buttons. */
    public boolean inGame() {
        return embedded && up;
    }

    /** Everything the menu draws. */
    public View screen() {
        return root;
    }

    public static Dialog show(Activity activity, Game game, GameInputDevice device) {
        GameDock dock = new GameDock(activity, game, device);
        dock.show();
        return dock;
    }

    private GameDock(Activity activity, Game game, GameInputDevice device) {
        super(activity, android.R.style.Theme_Translucent_NoTitleBar_Fullscreen);
        this.activity = activity;
        this.game = game;
        this.device = device;
        android.util.DisplayMetrics metrics = activity.getResources().getDisplayMetrics();
        // A hundredth of the width of a 16:9 screen
        unit = Math.min(metrics.widthPixels, metrics.heightPixels * 16f / 9f) / 100f;

        root = new FrameLayout(activity);
        root.setBackgroundColor(0x550B0A10);
        root.setOnClickListener(v -> dismiss());
        embedded = !(activity instanceof com.limelight.utils.ExternalDisplayControlActivity);
        if (!embedded) {
            ownWindow();
        }
        page(Page.MAIN, 4);
    }

    private void ownWindow() {
        setContentView(root, new ViewGroup.LayoutParams(-1, -1));
        Window window = getWindow();
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.setLayout(-1, -1);
        window.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
    }

    @Override
    protected void onStart() {
        super.onStart();
        handler.postDelayed(refresh, 1000);
    }

    @Override
    protected void onStop() {
        handler.removeCallbacks(refresh);
        handler.removeCallbacks(repeat);
        if (page == Page.BITRATE) {
            applyBitrate();
        }
        super.onStop();
    }

    // ---------------------------------------------------------------- pages

    private void page(Page next, int focus) {
        page = next;
        root.removeAllViews();
        items.clear();
        chip = null;
        network = null;
        bar = null;
        amount = null;
        track = null;
        switch (next) {
            case MAIN:
                main();
                break;
            case PLUS:
                plus();
                break;
            case BITRATE:
            case VOLUME:
                slider();
                break;
            case KEYS:
                keys();
                break;
            default:
                commands();
        }
        status();
        selected = -1;
        select(Math.max(0, Math.min(focus, items.size() - 1)));
    }

    private void main() {
        columns = 9;
        LinearLayout dock = row(PANEL, 26);
        dock.setPadding(px(1), px(1), px(1), px(1));
        dock.addView(cell(R.drawable.dock_keyboard, R.string.dock_keyboard, null, KeyEvent.KEYCODE_BUTTON_Y,
                this::keyboard), share(1));
        dock.addView(cell(R.drawable.dock_camera, R.string.dock_capture, null, 0,
                () -> after(game::takePicture)), share(1));
        dock.addView(cell(R.drawable.dock_stats, R.string.dock_stats, onOff(game.statsShown()),
                KeyEvent.KEYCODE_BUTTON_R1, this::stats), share(1));
        dock.addView(cell(R.drawable.dock_sound, R.string.dock_sound, volumeText(), 0,
                () -> slide(Page.VOLUME)), share(1));
        View resume = cell(R.drawable.dock_play, R.string.dock_resume, null, 0, this::dismiss);
        paint(resume, RED);
        dock.addView(resume, share(1.5f));
        dock.addView(cell(R.drawable.dock_image, R.string.dock_image, mbit(game.bitrate()), 0,
                () -> slide(Page.BITRATE)), share(1));
        dock.addView(cell(R.drawable.dock_more, R.string.dock_more, null, 0,
                () -> page(Page.PLUS, 0)), share(1));
        dock.addView(cell(R.drawable.dock_leave, R.string.dock_leave, text(R.string.dock_leave_detail), 0,
                this::leave), share(1));
        View close = cell(R.drawable.dock_power, R.string.dock_close, null, 0, this::closeGame);
        paint(close, 0xFF5A2320);
        dock.addView(close, share(1));

        FrameLayout.LayoutParams bottom = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        bottom.setMargins(px(2), 0, px(2), px(6));
        root.addView(dock, bottom);
        chip();
        hint(Keys.SELECT, Keys.BACK);
    }

    private void plus() {
        columns = 4;
        LinearLayout panel = panel(60);
        header(panel, R.string.dock_more);
        LinearLayout first = line(panel);
        first.addView(cell(R.drawable.dock_mouse, R.string.dock_mouse, onOff(game.isMouse(device)), 0, () -> {
            boolean on = game.toggleMouse(device);
            detail(items.get(selected), onOff(on));
        }), share(1));
        first.addView(cell(R.drawable.dock_image, R.string.dock_image, mbit(game.bitrate()), 0,
                () -> slide(Page.BITRATE)), share(1));
        first.addView(cell(R.drawable.dock_sound, R.string.dock_audio, volumeText(), 0,
                () -> slide(Page.VOLUME)), share(1));
        first.addView(cell(R.drawable.dock_touch, R.string.dock_touch, null, 0, () -> {
            dismiss();
            game.selectMouseMode(activity);
        }), share(1));
        LinearLayout second = line(panel);
        second.addView(cell(R.drawable.dock_keyboard, R.string.dock_keys, null, 0,
                () -> page(Page.KEYS, 0)), share(1));
        second.addView(cell(R.drawable.dock_command, R.string.dock_commands, null, 0,
                () -> page(Page.COMMANDS, 0)), share(1));
        second.addView(cell(R.drawable.dock_pad, R.string.dock_pads, null, 0,
                () -> PadMenu.show(activity, null, () -> {
                    game.padsChanged();
                    // The buttons drawn may have been chosen there
                    page(page, selected);
                })), share(1));
        second.addView(cell(R.drawable.dock_more, R.string.dock_other, null, 0,
                () -> after(() -> game.showGameMenu(device))), share(1));
        hint(Keys.SELECT, Keys.BACK);
    }

    private void keys() {
        List<GameMenu.MenuOption> keys = new ArrayList<>(new GameMenu(game).specialKeys());
        keys.add(new GameMenu.MenuOption(text(R.string.dock_tasks), () -> game.sendKeys(new short[]{
                KeyboardTranslator.VK_LCONTROL, KeyboardTranslator.VK_LSHIFT, KeyboardTranslator.VK_ESCAPE})));
        int[][] icons = {
                {R.string.game_menu_send_keys_esc, R.drawable.dock_escape},
                {R.string.game_menu_send_keys_f11, R.drawable.dock_fullscreen},
                {R.string.game_menu_send_keys_alt_f4, R.drawable.dock_closewin},
                {R.string.game_menu_send_keys_alt_enter, R.drawable.dock_fullscreen},
                {R.string.game_menu_send_keys_ctrl_v, R.drawable.dock_paste},
                {R.string.game_menu_send_keys_win, R.drawable.dock_windows},
                {R.string.game_menu_send_keys_win_d, R.drawable.dock_pc},
                {R.string.game_menu_send_keys_win_g, R.drawable.dock_pad},
                {R.string.game_menu_send_keys_ctrl_alt_tab, R.drawable.dock_switch},
                {R.string.game_menu_send_keys_shift_tab, R.drawable.dock_overlay},
                {R.string.game_menu_send_keys_win_shift_left, R.drawable.dock_screen},
                {R.string.game_menu_send_keys_ctrl_alt_shift_f1, R.drawable.dock_screen},
                {R.string.game_menu_send_keys_ctrl_alt_shift_f12, R.drawable.dock_screen},
                {R.string.game_menu_send_keys_alt_b, R.drawable.dock_hdr},
                {R.string.dock_tasks, R.drawable.dock_tasks}};
        LinearLayout list = list(R.string.dock_keys, 3);
        LinearLayout line = null;
        for (int i = 0; i < keys.size(); i++) {
            GameMenu.MenuOption key = keys.get(i);
            // The imported ones have no drawing of their own
            int icon = R.drawable.dock_keyboard;
            for (int[] known : icons) {
                if (key.label().equals(text(known[0]))) {
                    icon = known[1];
                }
            }
            if (i % columns == 0) {
                line = line(list);
            }
            line.addView(wide(icon, key.label(), () -> after(key.action())), share(1));
        }
        fill(line);
        hint(Keys.SELECT, Keys.BACK);
    }

    private void commands() {
        List<String> commands = game.getServerCmds();
        LinearLayout list = list(R.string.dock_commands, 2);
        if (commands.isEmpty()) {
            TextView none = label(text(R.string.dock_no_command), 1.5f, 0xFFD6D2E0, false);
            none.setPadding(px(1), px(2), px(1), px(2));
            list.addView(none);
        }
        LinearLayout line = null;
        for (int i = 0; i < commands.size(); i++) {
            int index = i;
            if (i % columns == 0) {
                line = line(list);
            }
            line.addView(wide(R.drawable.dock_command, commands.get(i),
                    () -> after(() -> game.sendExecServerCmd(index))), share(1));
        }
        fill(line);
        hint(Keys.SELECT, Keys.BACK);
    }

    /** A wide panel whose rows scroll when there are many. */
    private LinearLayout list(int title, int perLine) {
        columns = perLine;
        LinearLayout panel = panel(72);
        header(panel, title);
        LinearLayout list = new LinearLayout(activity);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setClipChildren(false);
        list.setPadding(px(0.8f), 0, px(0.8f), px(0.5f));
        android.widget.ScrollView scroll = new android.widget.ScrollView(activity);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(list);
        // Room for the header above and the hints below
        int rows = 5 * px(5.6f);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(-1, -2));
        panel.addView(scroll);
        scroll.getViewTreeObserver().addOnGlobalLayoutListener(() -> {
            if (scroll.getHeight() > rows) {
                scroll.getLayoutParams().height = rows;
                scroll.requestLayout();
            }
        });
        return list;
    }

    /** Keeps the last row's entries as wide as the others. */
    private void fill(LinearLayout line) {
        while (line != null && line.getChildCount() < columns) {
            line.addView(new View(activity), share(1));
        }
    }

    private View wide(int icon, String name, Runnable action) {
        LinearLayout cell = entry(action);
        cell.setOrientation(LinearLayout.HORIZONTAL);
        cell.setGravity(Gravity.CENTER_VERTICAL);
        cell.setMinimumHeight(px(5));
        cell.setPadding(px(1), px(0.6f), px(0.8f), px(0.6f));
        ImageView image = new ImageView(activity);
        image.setImageResource(icon);
        cell.addView(image, new LinearLayout.LayoutParams(px(2.2f), px(2.2f)));
        TextView title = label(name, 1.25f, Color.WHITE, true);
        title.setPadding(px(0.8f), 0, 0, 0);
        title.setMaxLines(2);
        cell.addView(title);
        paint(cell, TILE);
        return cell;
    }

    private void slide(Page which) {
        parent = page;
        if (which == Page.BITRATE) {
            value = original = sent = game.bitrate();
        } else {
            value = original = audio().getStreamVolume(AudioManager.STREAM_MUSIC);
        }
        // On "done"
        page(which, 99);
    }

    private void slider() {
        boolean bitrate = page == Page.BITRATE;
        LinearLayout dock = row(PANEL, 26);
        dock.setGravity(Gravity.CENTER_VERTICAL);
        dock.setPadding(px(2), px(1.4f), px(2), px(1.4f));

        dock.addView(sign("\u2212", () -> step(-1, 0)), size(7, 2));

        LinearLayout middle = new LinearLayout(activity);
        middle.setOrientation(LinearLayout.VERTICAL);
        LinearLayout titles = new LinearLayout(activity);
        TextView title = label(text(bitrate ? R.string.dock_bitrate : R.string.dock_volume), 1.6f, Color.WHITE, true);
        titles.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        amount = label("", 1.6f, Color.WHITE, true);
        titles.addView(amount);
        middle.addView(titles);
        FrameLayout rail = new FrameLayout(activity);
        rail.setBackground(box(0x33FFFFFF, 1));
        track = new View(activity);
        track.setBackground(box(Color.WHITE, 1));
        rail.addView(track, new FrameLayout.LayoutParams(-1, -1));
        track.setPivotX(0);
        LinearLayout.LayoutParams thin = new LinearLayout.LayoutParams(-1, px(1));
        thin.topMargin = px(1);
        middle.addView(rail, thin);
        LinearLayout.LayoutParams wide = new LinearLayout.LayoutParams(0, -2, 1);
        wide.rightMargin = px(2);
        dock.addView(middle, wide);

        dock.addView(sign("+", () -> step(1, 0)), size(7, 2));
        if (bitrate && game.autoBitrate() > 0) {
            dock.addView(cell(0, R.string.dock_auto, mbit(game.autoBitrate()), KeyEvent.KEYCODE_BUTTON_Y,
                    this::auto), size(12, 1));
        }
        dock.addView(cell(0, R.string.dock_cancel, null, 0, () -> finishSlider(true)), size(10, 1));
        View done = cell(0, R.string.dock_done, null, 0, () -> finishSlider(false));
        dock.addView(done, size(13, 0));

        FrameLayout.LayoutParams bottom = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        bottom.setMargins(px(2), 0, px(2), px(6));
        root.addView(dock, bottom);
        chip();
        hint(Keys.BACK);
        showValue();
    }

    private void step(int direction, int repeats) {
        if (page == Page.BITRATE) {
            int by = repeats > 8 ? 5000 : 1000;
            value = Math.max(MIN_KBPS, Math.min(MAX_KBPS, value + direction * by));
            // Sent once the value settles, never at each notch
            handler.removeCallbacks(apply);
            handler.postDelayed(apply, 500);
        } else {
            AudioManager audio = audio();
            value = Math.max(0, Math.min(audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC), value + direction));
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, value, 0);
        }
        showValue();
    }

    private void auto() {
        value = game.autoBitrate();
        showValue();
        applyBitrate();
    }

    private void showValue() {
        boolean bitrate = page == Page.BITRATE;
        int max = bitrate ? MAX_KBPS : Math.max(1, audio().getStreamMaxVolume(AudioManager.STREAM_MUSIC));
        amount.setText(bitrate ? mbit(value) : volumeText());
        track.setScaleX(value / (float) max);
    }

    private void applyBitrate() {
        handler.removeCallbacks(apply);
        if (value == sent) {
            return;
        }
        int asked = value;
        sent = asked;
        game.changeBitrate(asked, applied -> {
            if (!applied) {
                sent = original;
                value = game.bitrate();
                if (page == Page.BITRATE) {
                    showValue();
                }
                Toast.makeText(activity, R.string.dock_refused, Toast.LENGTH_LONG).show();
            }
        });
    }

    private void finishSlider(boolean cancel) {
        if (cancel) {
            value = original;
            if (page == Page.VOLUME) {
                audio().setStreamVolume(AudioManager.STREAM_MUSIC, value, 0);
            }
        }
        if (page == Page.BITRATE) {
            applyBitrate();
        }
        Page from = page;
        page(parent, parent == Page.MAIN ? (from == Page.BITRATE ? 5 : 3) : (from == Page.BITRATE ? 1 : 2));
    }

    // ---------------------------------------------------------------- what the entries do

    private void keyboard() {
        after(game::toggleKeyboard);
    }

    private void stats() {
        game.toggleStats();
        if (page == Page.MAIN) {
            detail(items.get(2), onOff(game.statsShown()));
        }
    }

    private void leave() {
        dismiss();
        com.limelight.utils.Journal.add("Menu : retour au menu, le jeu reste ouvert");
        game.disconnect();
    }

    private void closeGame() {
        dismiss();
        com.limelight.utils.Journal.add("Menu : fermer le jeu demandé");
        game.closeGame();
    }

    /** Once the game has the screen again. */
    private void after(Runnable action) {
        dismiss();
        handler.postDelayed(action, 200);
    }

    // ---------------------------------------------------------------- moving and pressing

    private void select(int index) {
        if (index == selected) {
            return;
        }
        if (selected >= 0 && selected < items.size()) {
            items.get(selected).setSelected(false);
            look(items.get(selected));
        }
        selected = index;
        if (index >= 0 && index < items.size()) {
            View chosen = items.get(index);
            chosen.setSelected(true);
            look(chosen);
            chosen.post(() -> chosen.requestRectangleOnScreen(
                    new android.graphics.Rect(0, 0, chosen.getWidth(), chosen.getHeight())));
        }
    }

    private void move(int dx, int dy) {
        if (items.isEmpty()) {
            return;
        }
        if (page == Page.BITRATE || page == Page.VOLUME) {
            if (dx != 0) {
                step(dx, ++pressed);
            }
            if (dy != 0) {
                select(Math.max(2, Math.min(items.size() - 1, selected + dy)));
            }
            return;
        }
        int next = selected;
        if (dx != 0 && (selected % columns) + dx >= 0 && (selected % columns) + dx < columns) {
            next = selected + dx;
        }
        if (dy != 0) {
            next = selected + dy * columns;
        }
        if (next >= 0 && next < items.size()) {
            select(next);
        }
    }

    private void back() {
        switch (page) {
            case MAIN:
                dismiss();
                break;
            case PLUS:
                page(Page.MAIN, 6);
                break;
            case BITRATE:
            case VOLUME:
                finishSlider(false);
                break;
            case KEYS:
                page(Page.PLUS, 4);
                break;
            default:
                page(Page.PLUS, 5);
        }
    }

    /** The "back" button pressed while the menu was open, 0 when none. */
    private int backFrom;

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        int code = event.getKeyCode();
        boolean down = event.getAction() == KeyEvent.ACTION_DOWN;
        // Another gamepad took over: its own buttons are drawn
        if (down && event.getDevice() != null && Keys.holding(event.getDevice())) {
            page(page, selected);
        }
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_DPAD_RIGHT:
            case KeyEvent.KEYCODE_DPAD_UP:
            case KeyEvent.KEYCODE_DPAD_DOWN:
                if (down) {
                    if (event.getRepeatCount() == 0) {
                        pressed = 0;
                    }
                    move(code == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : code == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : 0,
                            code == KeyEvent.KEYCODE_DPAD_UP ? -1 : code == KeyEvent.KEYCODE_DPAD_DOWN ? 1 : 0);
                }
                return true;
            case KeyEvent.KEYCODE_BUTTON_A:
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
                // A page may hold nothing at all, such as the commands of a PC that has none
                if (down && event.getRepeatCount() == 0 && selected >= 0 && selected < items.size()) {
                    items.get(selected).performClick();
                }
                return true;
            case KeyEvent.KEYCODE_BUTTON_B:
            case KeyEvent.KEYCODE_BACK:
                // The release of the button that opened the menu is not a "back"
                if (down) {
                    if (event.getRepeatCount() == 0) {
                        backFrom = code;
                    }
                } else if (backFrom == code) {
                    backFrom = 0;
                    back();
                }
                return true;
            case KeyEvent.KEYCODE_BUTTON_X:
                if (down && event.getRepeatCount() == 0 && (page == Page.BITRATE || page == Page.VOLUME)) {
                    finishSlider(true);
                }
                return true;
            case KeyEvent.KEYCODE_BUTTON_Y:
                if (down && event.getRepeatCount() == 0 && page == Page.MAIN) {
                    keyboard();
                } else if (down && event.getRepeatCount() == 0 && page == Page.BITRATE && game.autoBitrate() > 0) {
                    auto();
                }
                return true;
            case KeyEvent.KEYCODE_BUTTON_R1:
                if (down && event.getRepeatCount() == 0 && page == Page.MAIN) {
                    stats();
                }
                return true;
            default:
                // Inside the game's screen this dialog never got a window: nothing to hand it to
                return embedded || super.dispatchKeyEvent(event);
        }
    }

    @Override
    public boolean dispatchGenericMotionEvent(MotionEvent event) {
        if ((event.getSource() & InputDevice.SOURCE_CLASS_JOYSTICK) == 0) {
            return embedded || super.dispatchGenericMotionEvent(event);
        }
        float x = event.getAxisValue(MotionEvent.AXIS_HAT_X), y = event.getAxisValue(MotionEvent.AXIS_HAT_Y);
        if (x == 0 && y == 0) {
            x = event.getAxisValue(MotionEvent.AXIS_X);
            y = event.getAxisValue(MotionEvent.AXIS_Y);
        }
        stick(x, y);
        // Taken here, or Android adds its own arrows on top
        return true;
    }

    /** One step at once, then a steady pace for as long as the stick stays pushed. */
    void stick(float x, float y) {
        int dx = direction(x, heldX), dy = direction(y, heldY);
        // One axis at a time: a thumb is never perfectly straight
        if (dx != 0 && dy != 0) {
            if (Math.abs(x) >= Math.abs(y)) {
                dy = 0;
            } else {
                dx = 0;
            }
        }
        if (dx == heldX && dy == heldY) {
            return;
        }
        heldX = dx;
        heldY = dy;
        handler.removeCallbacks(repeat);
        if (dx != 0 || dy != 0) {
            pressed = 0;
            move(dx, dy);
            handler.postDelayed(repeat, FIRST_REPEAT);
        }
    }

    /** Pushed past half way to start, released under a third: no trembling at the edge. */
    private static int direction(float axis, int held) {
        float needed = held != 0 && Math.signum(axis) == held ? 0.35f : 0.55f;
        return Math.abs(axis) < needed ? 0 : axis > 0 ? 1 : -1;
    }

    // ---------------------------------------------------------------- drawing

    private void status() {
        float[] stats = game.liveStats();
        int latency = game.latency();
        if (chip != null) {
            boolean good = stats[1] < 2 && latency < 80;
            BatteryManager battery = (BatteryManager) activity.getSystemService(Context.BATTERY_SERVICE);
            int level = battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
            String line = "\u25CF " + text(good ? R.string.dock_good : R.string.dock_bad)
                    + "  \u00b7  " + activity.getString(R.string.dock_fps, Math.round(stats[0]))
                    + "  \u00b7  " + latency + " ms  \u00b7  " + game.streamFormat()
                    + (level < 0 || level > 100 ? ""
                    : "  \u00b7  " + activity.getString(R.string.dock_battery, level));
            android.text.SpannableString coloured = new android.text.SpannableString(line);
            coloured.setSpan(new android.text.style.ForegroundColorSpan(good ? 0xFF86EFAC : 0xFFFDBA74), 0, 1, 0);
            chip.setText(coloured);
        }
        if (network != null) {
            network.setText(activity.getString(R.string.dock_network, latency) + "  \u00b7  " + game.resolutionText()
                    + "  \u00b7  " + activity.getString(R.string.dock_fps, Math.round(stats[0]))
                    + "  \u00b7  " + game.streamFormat());
        }
    }

    private void chip() {
        chip = label("", 1.5f, Color.WHITE, false);
        chip.setSingleLine();
        chip.setBackground(box(PANEL, 90));
        chip.setPadding(px(1.8f), px(0.8f), px(1.8f), px(0.8f));
        FrameLayout.LayoutParams above = new FrameLayout.LayoutParams(-2, -2,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        above.bottomMargin = px(19);
        root.addView(chip, above);
    }

    private void hint(int[]... keys) {
        FrameLayout.LayoutParams corner = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.LEFT);
        corner.leftMargin = px(3);
        corner.bottomMargin = px(1.6f);
        root.addView(Keys.bar(activity, keys), corner);
    }

    private LinearLayout row(int colour, int radius) {
        LinearLayout row = new LinearLayout(activity);
        row.setBackground(box(colour, radius / 10f));
        row.setClickable(true);
        row.setClipChildren(false);
        row.setClipToPadding(false);
        return row;
    }

    private LinearLayout panel(float width) {
        LinearLayout panel = row(PANEL, 26);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(px(1.6f), px(1.6f), px(1.6f), px(1.6f));
        FrameLayout.LayoutParams corner = new FrameLayout.LayoutParams(px(width), -2, Gravity.BOTTOM | Gravity.RIGHT);
        corner.setMargins(0, 0, px(3), px(3));
        root.addView(panel, corner);
        return panel;
    }

    private void header(LinearLayout panel, int title) {
        LinearLayout head = new LinearLayout(activity);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(square(R.drawable.dock_back, 0x33FFFFFF, this::back));
        LinearLayout words = new LinearLayout(activity);
        words.setOrientation(LinearLayout.VERTICAL);
        words.setPadding(px(1.6f), 0, px(1), 0);
        words.addView(label(text(title), 2.4f, Color.WHITE, true));
        network = label("", 1.3f, 0xFFD6D2E0, false);
        words.addView(network);
        head.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
        head.addView(square(R.drawable.dock_play, RED, this::dismiss));
        panel.addView(head);
    }

    /** The two buttons of the header: for the finger, the gamepad has B. */
    private View square(int icon, int colour, Runnable action) {
        ImageView view = new ImageView(activity);
        view.setImageResource(icon);
        view.setColorFilter(Color.WHITE);
        view.setBackground(box(colour, 1.6f));
        view.setPadding(px(1.4f), px(1.4f), px(1.4f), px(1.4f));
        view.setLayoutParams(new LinearLayout.LayoutParams(px(6), px(6)));
        view.setOnClickListener(v -> action.run());
        return view;
    }

    private LinearLayout line(LinearLayout panel) {
        LinearLayout line = new LinearLayout(activity);
        line.setClipChildren(false);
        LinearLayout.LayoutParams place = new LinearLayout.LayoutParams(-1, -2);
        place.topMargin = px(0.8f);
        panel.addView(line, place);
        return line;
    }

    private LinearLayout.LayoutParams share(float weight) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -1, weight);
        params.setMargins(px(0.2f), 0, px(0.2f), 0);
        return params;
    }

    private LinearLayout.LayoutParams size(float width, float right) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(px(width), px(7));
        params.rightMargin = px(right);
        return params;
    }

    private View sign(String value, Runnable action) {
        LinearLayout cell = entry(action);
        TextView sign = label(value, 3, Color.WHITE, true);
        sign.setGravity(Gravity.CENTER);
        cell.addView(sign);
        paint(cell, 0x1FFFFFFF);
        return cell;
    }

    private View cell(int icon, int name, String under, int badge, Runnable action) {
        LinearLayout cell = entry(action);
        if (badge != 0) {
            TextView key = label(Shortcuts.name(activity, badge), 0.9f, Color.WHITE, true);
            key.setBackground(box(0x33FFFFFF, 2));
            key.setPadding(px(0.6f), 0, px(0.6f), 0);
            cell.addView(key, new LinearLayout.LayoutParams(-2, -2));
        }
        if (icon != 0) {
            ImageView image = new ImageView(activity);
            image.setImageResource(icon);
            cell.addView(image, new LinearLayout.LayoutParams(px(2.6f), px(2.6f)));
        }
        TextView title = label(text(name), 1.35f, Color.WHITE, true);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, px(0.5f), 0, 0);
        cell.addView(title);
        if (under != null) {
            TextView small = label(under, 1.15f, Color.WHITE, false);
            small.setAlpha(0.65f);
            small.setGravity(Gravity.CENTER);
            small.setTag("under");
            cell.addView(small);
        }
        paint(cell, page == Page.MAIN || page == Page.BITRATE || page == Page.VOLUME ? 0 : TILE);
        return cell;
    }

    private LinearLayout entry(Runnable action) {
        LinearLayout cell = new LinearLayout(activity);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setGravity(Gravity.CENTER);
        cell.setMinimumHeight(px(8));
        cell.setPadding(px(0.2f), px(0.9f), px(0.2f), px(0.9f));
        int index = items.size();
        cell.setOnClickListener(v -> {
            select(index);
            action.run();
        });
        items.add(cell);
        return cell;
    }

    /** The colour of an entry at rest; chosen, every entry turns white. */
    private void paint(View cell, int colour) {
        cell.setTag(colour);
        look(cell);
    }

    private void look(View cell) {
        boolean chosen = cell.isSelected();
        cell.setBackground(box(chosen ? Color.WHITE : (Integer) cell.getTag(), 1.8f));
        tint((ViewGroup) cell, chosen ? 0xFF111111 : Color.WHITE);
        // A wide entry grows less, or the edges of its list cut it
        float grown = !chosen ? 1f
                : ((LinearLayout) cell).getOrientation() == LinearLayout.HORIZONTAL ? 1.02f : 1.06f;
        cell.animate().scaleX(grown).scaleY(grown).setDuration(70).start();
    }

    private static void tint(ViewGroup group, int colour) {
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child instanceof ImageView) {
                ((ImageView) child).setColorFilter(colour);
            } else if (child instanceof TextView) {
                ((TextView) child).setTextColor(colour);
            }
        }
    }

    private static void detail(View cell, String value) {
        ((TextView) cell.findViewWithTag("under")).setText(value);
    }

    private TextView label(String value, float size, int colour, boolean bold) {
        TextView view = new TextView(activity);
        view.setText(value);
        view.setTextSize(TypedValue.COMPLEX_UNIT_PX, size * unit);
        view.setTextColor(colour);
        view.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        view.setIncludeFontPadding(false);
        return view;
    }

    private GradientDrawable box(int colour, float radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(colour);
        shape.setCornerRadius(px(radius));
        return shape;
    }

    private AudioManager audio() {
        return (AudioManager) activity.getSystemService(Context.AUDIO_SERVICE);
    }

    private String volumeText() {
        AudioManager audio = audio();
        return Math.round(100f * audio.getStreamVolume(AudioManager.STREAM_MUSIC)
                / Math.max(1, audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC))) + " %";
    }

    private String mbit(int kbps) {
        String number = kbps % 1000 == 0 ? String.valueOf(kbps / 1000)
                : String.format(Locale.getDefault(), "%.1f", kbps / 1000f);
        return activity.getString(R.string.dock_mbit, number);
    }

    private String onOff(boolean on) {
        return text(on ? R.string.dock_on : R.string.dock_off);
    }

    private String text(int id) {
        return activity.getString(id);
    }

    private int px(float value) {
        return Math.round(value * unit);
    }
}
