package com.limelight.ui;

import android.app.Activity;
import android.content.Context;
import android.database.DataSetObserver;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.ContextMenu;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.AdapterView;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.limelight.PcView;
import com.limelight.R;
import com.limelight.grid.PcGridAdapter;
import com.limelight.nvstream.http.ComputerDetails;
import com.limelight.nvstream.http.NvApp;
import com.limelight.nvstream.http.NvHTTP;
import com.limelight.nvstream.http.PairingManager;
import com.limelight.utils.AutoConnect;
import com.limelight.utils.CacheHelper;
import com.limelight.utils.StreamMode;

import java.io.File;
import java.io.StringReader;
import java.util.HashMap;
import java.util.Map;

/** The chosen PC in large over the running game's colours, the other PCs underneath. */
public final class PcScreen extends FrameLayout {
    public interface Actions {
        /** Opens the games, pairs or connects, as the PC needs. */
        void open(PcView.ComputerObject computer, View from);

        void resume(PcView.ComputerObject computer);

        void wake(PcView.ComputerObject computer);
    }

    private final Activity activity;
    private final PcGridAdapter adapter;
    private final Actions actions;
    private final float unit;

    private final TextView status;
    private final TextView name;
    private final TextView game;
    private final Choice main;
    private final Choice games;
    private final Choice more;
    private final FrameLayout cover;
    private final ImageView art;
    private final LinearLayout bar;
    private final TextView add;
    private final Map<String, Chip> chips = new HashMap<>();
    // Asking whether a PC is on this network opens a connection: never on the UI thread
    private final Map<String, Boolean> home = new HashMap<>();
    private final Map<String, Long> asked = new HashMap<>();

    private String chosen;
    private String shownArt = "";
    private boolean focused;

    /** The space left of the screen's content, in pixels. */
    public static int margin(Context context) {
        android.util.DisplayMetrics metrics = context.getResources().getDisplayMetrics();
        return Math.round(92 * Math.min(metrics.widthPixels / 1600f, metrics.heightPixels / 900f));
    }

    /** A button that knows which PC it acts on, for the options menu. */
    /** The PC a button or a card stands for, -1 for anything else. */
    public static int positionOf(android.view.View view) {
        return view instanceof Choice ? ((Choice) view).position : -1;
    }

    private static class Choice extends TextView {
        int position;

        Choice(Context context) {
            super(context);
        }

        @Override
        protected ContextMenu.ContextMenuInfo getContextMenuInfo() {
            return new AdapterView.AdapterContextMenuInfo(this, position, position);
        }
    }

    private static final class Chip extends Choice {
        Chip(Context context) {
            super(context);
        }
    }

    public PcScreen(Activity activity, PcGridAdapter adapter, Actions actions) {
        super(activity);
        this.activity = activity;
        this.adapter = adapter;
        this.actions = actions;

        android.util.DisplayMetrics metrics = getResources().getDisplayMetrics();
        unit = Math.min(metrics.widthPixels / 1600f, metrics.heightPixels / 900f);

        LinearLayout hero = new LinearLayout(activity);
        hero.setOrientation(LinearLayout.VERTICAL);
        LayoutParams place = new LayoutParams(px(1000), -2);
        place.setMargins(px(92), px(140), 0, 0);
        addView(hero, place);

        status = text(new TextView(activity), 27, 0xFF86EFAC, false);
        status.setGravity(android.view.Gravity.LEFT); // Hébreu : reste aligné avec le bouton
        hero.addView(status);
        name = text(new TextView(activity), 96, Color.WHITE, true);
        name.setGravity(android.view.Gravity.LEFT); // Hébreu : reste aligné avec le bouton
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        hero.addView(name);
        game = text(new TextView(activity), 29, 0xFFE2DCEE, false);
        game.setGravity(android.view.Gravity.LEFT); // Hébreu : reste aligné avec le bouton
        hero.addView(game);

        LinearLayout buttons = new LinearLayout(activity);
        main = button(true);
        games = button(false);
        more = button(false);
        more.setText("⋯");
        more.setPadding(0, 0, 0, 0);
        buttons.addView(main, buttonPlace(-2));
        buttons.addView(games, buttonPlace(-2));
        buttons.addView(more, buttonPlace(px(92)));
        LinearLayout.LayoutParams below = new LinearLayout.LayoutParams(-2, -2);
        below.topMargin = px(48);
        hero.addView(buttons, below);

        cover = new FrameLayout(activity);
        cover.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), px(26));
            }
        });
        cover.setBackground(shape(0xFF241F30, 26, 0));
        cover.setClipToOutline(true);
        cover.setElevation(px(30));
        cover.setVisibility(GONE);
        art = new ImageView(activity);
        art.setScaleType(ImageView.ScaleType.CENTER_CROP);
        cover.addView(art, new LayoutParams(-1, -1));
        LayoutParams side = new LayoutParams(px(340), px(510), Gravity.END | Gravity.TOP);
        side.setMargins(0, px(155), px(120), 0);
        addView(cover, side);

        LinearLayout tray = new LinearLayout(activity);
        tray.setGravity(Gravity.CENTER_VERTICAL);
        tray.setBackground(shape(0x24FFFFFF, 36, 0x33FFFFFF));
        tray.setPadding(px(18), 0, px(36), 0);
        HorizontalScrollView scroll = new HorizontalScrollView(activity);
        scroll.setHorizontalScrollBarEnabled(false);
        bar = new LinearLayout(activity);
        scroll.addView(bar);
        tray.addView(scroll, new LinearLayout.LayoutParams(0, -2, 1));
        add = addCard();
        add.setId(View.generateViewId());
        tray.addView(add, new LinearLayout.LayoutParams(-2, px(100)));
        tray.setPadding(px(18), 0, px(18), 0);
        LayoutParams bottom = new LayoutParams(-1, px(130), Gravity.BOTTOM);
        // Room underneath for the key hints, which must not touch the row
        bottom.setMargins(px(92), 0, px(92), px(90));
        addView(tray, bottom);

        more.setOnClickListener(v -> activity.openContextMenu(v));
        games.setOnClickListener(v -> {
            PcView.ComputerObject computer = current();
            if (computer != null) {
                actions.open(computer, v);
            }
        });

        adapter.registerDataSetObserver(new DataSetObserver() {
            @Override
            public void onChanged() {
                fill();
            }

            @Override
            public void onInvalidated() {
                fill();
            }
        });
        fill();
    }

    /** The PCs of this screen: the paired ones. A PC merely found on the network waits in "+ PC". */
    private java.util.List<PcView.ComputerObject> shown() {
        java.util.List<PcView.ComputerObject> list = new java.util.ArrayList<>();
        for (int i = 0; i < adapter.getCount(); i++) {
            PcView.ComputerObject computer = (PcView.ComputerObject) adapter.getItem(i);
            if (computer.details.serverCert != null || computer.details.pairState == PairingManager.PairState.PAIRED) {
                list.add(computer);
            }
        }
        return list;
    }

    private PcView.ComputerObject current() {
        for (PcView.ComputerObject computer : shown()) {
            if (computer.details.uuid.equals(chosen)) {
                return computer;
            }
        }
        return null;
    }

    private String favorite() {
        return androidx.preference.PreferenceManager.getDefaultSharedPreferences(activity)
                .getString(StreamMode.KEY_FAVORITE_PC, null);
    }

    private void fill() {
        java.util.List<PcView.ComputerObject> list = shown();
        int count = list.size();
        View none = activity.findViewById(R.id.no_pc_found_layout);
        if (none != null) {
            none.setVisibility(count == 0 ? VISIBLE : INVISIBLE);
        }
        setVisibility(count == 0 ? INVISIBLE : VISIBLE);
        // The top button is only for the first PC, when there is no row to hold the card
        View first = activity.findViewById(R.id.manuallyAddPc);
        if (first != null) {
            first.setVisibility(count == 0 ? VISIBLE : GONE);
        }
        if (count == 0) {
            return;
        }
        String favorite = favorite();
        if (current() == null) {
            chosen = list.get(0).details.uuid;
            for (int i = 0; i < count; i++) {
                if (list.get(i).details.uuid.equals(favorite)) {
                    chosen = favorite;
                }
            }
        }

        // The chips are only rebuilt when the list changes, so that the focus stays put
        boolean same = bar.getChildCount() == count;
        for (int i = 0; same && i < count; i++) {
            same = list.get(i).details.uuid.equals(bar.getChildAt(i).getTag());
        }
        if (!same) {
            bar.removeAllViews();
            for (int i = 0; i < count; i++) {
                String uuid = list.get(i).details.uuid;
                Chip chip = chips.get(uuid);
                if (chip == null) {
                    chip = chip(uuid);
                    chips.put(uuid, chip);
                }
                LinearLayout.LayoutParams place = new LinearLayout.LayoutParams(-2, px(100));
                place.rightMargin = px(20);
                bar.addView(chip, place);
            }
        }
        for (int i = 0; i < count; i++) {
            PcView.ComputerObject computer = list.get(i);
            Chip chip = (Chip) bar.getChildAt(i);
            chip.position = i;
            // A long row scrolls under the card: the D-pad is told where to go from its end
            if (chip.getId() == View.NO_ID) {
                chip.setId(View.generateViewId());
            }
            chip.setNextFocusRightId(i == count - 1 ? add.getId() : View.NO_ID);
            if (i == count - 1) {
                add.setNextFocusLeftId(chip.getId());
            }
            chip.setText((computer.details.uuid.equals(favorite) ? "★ " : "") + computer.details.name
                    + "\n" + activity.getString(state(computer.details)));
            chip.setActivated(computer.details.uuid.equals(chosen));
        }
        show();
    }

    private static int state(ComputerDetails details) {
        if (details.state == ComputerDetails.State.ONLINE) {
            return details.pairState == PairingManager.PairState.PAIRED ? R.string.pc_online : R.string.pc_unpaired;
        }
        return details.state == ComputerDetails.State.OFFLINE ? R.string.pc_off : R.string.pc_searching;
    }

    private void show() {
        PcView.ComputerObject computer = current();
        if (computer == null) {
            return;
        }
        ComputerDetails details = computer.details;
        boolean online = details.state == ComputerDetails.State.ONLINE;
        boolean paired = details.pairState == PairingManager.PairState.PAIRED;

        StringBuilder line = new StringBuilder("●  ").append(activity.getString(state(details)));
        if (online && paired) {
            Boolean here = home.get(details.uuid);
            if (here != null) {
                line.append("  ·  ").append(activity.getString(here ? R.string.side_home : R.string.side_away));
            }
            locate(details);
        }
        if (details.uuid.equals(favorite())) {
            line.append("  ·  ★ ").append(activity.getString(R.string.pc_favorite));
        }
        status.setText(line.toString().toUpperCase(java.util.Locale.getDefault()));
        status.setTextColor(online ? 0xFF86EFAC : 0xFFC9C2D6);
        name.setText(details.name);

        NvApp running = online && paired && details.runningGameId != 0 ? running(activity, details) : null;
        int label = com.limelight.nvstream.http.NvHTTP.closing(details.serverCert)
                ? R.string.pc_closing : R.string.pc_running;
        game.setText(running == null ? "" : activity.getString(label, running.getAppName()));
        showArt(details.uuid, running == null ? 0 : running.getAppId());

        int position = adapterPosition(details.uuid);
        main.position = games.position = more.position = position;
        // Set once: hiding it even for an instant would throw the gamepad's choice to the other button
        boolean second = running != null || !online && details.serverCert != null;
        games.setVisibility(second ? View.VISIBLE : View.GONE);
        if (running != null) {
            main.setText(R.string.pc_resume);
            main.setOnClickListener(v -> actions.resume(computer));
            games.setText(R.string.pc_games);
        } else if (online) {
            main.setText(paired ? R.string.pc_games : R.string.pc_pair);
            main.setOnClickListener(v -> actions.open(computer, v));
        } else {
            main.setText(R.string.pc_wake);
            main.setOnClickListener(v -> actions.wake(computer));
            if (details.serverCert != null) {
                games.setText(R.string.pc_games);
            }
        }
        if (!focused && !isInTouchMode()) {
            focused = true;
            main.post(main::requestFocus);
        }
    }

    private void locate(ComputerDetails details) {
        long now = android.os.SystemClock.elapsedRealtime();
        Long last = asked.get(details.uuid);
        if (last != null && now - last < 15000) {
            return;
        }
        asked.put(details.uuid, now);
        Context context = activity.getApplicationContext();
        new Thread(() -> {
            boolean here = AutoConnect.isHome(context, details);
            post(() -> {
                if (!Boolean.valueOf(here).equals(home.put(details.uuid, here))) {
                    show();
                }
            });
        }).start();
    }

    private int adapterPosition(String uuid) {
        for (int i = 0; i < adapter.getCount(); i++) {
            if (((PcView.ComputerObject) adapter.getItem(i)).details.uuid.equals(uuid)) {
                return i;
            }
        }
        return 0;
    }

    /** The game running on the PC, with its real name from the last list read. */
    public static NvApp running(Context context, ComputerDetails details) {
        try {
            String raw = CacheHelper.readInputStreamToString(
                    CacheHelper.openCacheFileForInput(context.getCacheDir(), "applist", details.uuid));
            for (NvApp app : NvHTTP.getAppListByReader(new StringReader(raw))) {
                if (app.getAppId() == details.runningGameId) {
                    return app;
                }
            }
        } catch (java.io.IOException | org.xmlpull.v1.XmlPullParserException ignored) {
            // No list yet
        }
        return new NvApp(context.getString(R.string.pc_unknown_game), null, details.runningGameId, false);
    }

    private void showArt(String uuid, int appId) {
        String key = uuid + ":" + appId;
        if (key.equals(shownArt)) {
            return;
        }
        Bitmap bitmap = null;
        if (appId != 0) {
            File file = CacheHelper.openPath(false, activity.getCacheDir(), "boxart", uuid, appId + ".png");
            if (file.exists()) {
                bitmap = BitmapFactory.decodeFile(file.getAbsolutePath());
            }
        }
        // Kept to read again if the cover was not there yet
        shownArt = appId != 0 && bitmap == null ? "" : key;
        art.setImageBitmap(bitmap);
        cover.setVisibility(bitmap == null ? GONE : VISIBLE);
    }

    private Choice button(boolean strong) {
        Choice button = new Choice(activity);
        text(button, 31, Color.WHITE, true);
        button.setTextColor(activity.getColorStateList(R.color.focus_content));
        button.setGravity(Gravity.CENTER);
        button.setPadding(px(52), 0, px(52), 0);
        StateListDrawable background = new StateListDrawable();
        background.addState(new int[]{android.R.attr.state_focused},
                shape(Color.WHITE, 46, 0));
        background.addState(new int[]{}, shape(strong ? 0x4DFFFFFF : 0x24FFFFFF, 46, 0));
        button.setBackground(background);
        prepare(button);
        return button;
    }

    private Chip chip(String uuid) {
        Chip chip = new Chip(activity);
        chip.setTag(uuid);
        text(chip, 24, Color.WHITE, true);
        chip.setTextColor(activity.getColorStateList(R.color.focus_content));
        chip.setGravity(Gravity.CENTER_VERTICAL);
        chip.setPadding(px(28), 0, px(36), 0);
        chip.setMinWidth(px(360));
        android.graphics.drawable.Drawable icon = activity.getDrawable(R.drawable.ic_computer).mutate();
        icon.setBounds(0, 0, px(56), px(56));
        chip.setCompoundDrawables(icon, null, null, null);
        chip.setCompoundDrawablePadding(px(20));
        chip.setCompoundDrawableTintList(activity.getColorStateList(R.color.focus_content));
        StateListDrawable background = new StateListDrawable();
        background.addState(new int[]{android.R.attr.state_focused}, shape(Color.WHITE, 26, 0));
        background.addState(new int[]{android.R.attr.state_activated}, shape(0x2EFFFFFF, 26, 0));
        background.addState(new int[]{}, shape(Color.TRANSPARENT, 26, 0));
        chip.setBackground(background);
        prepare(chip);
        chip.setOnClickListener(v -> {
            choose(uuid);
            PcView.ComputerObject computer = current();
            if (computer != null) {
                actions.open(computer, v);
            }
        });
        chip.setOnFocusChangeListener((v, has) -> {
            if (has) {
                choose(uuid);
            }
        });
        return chip;
    }

    /** Adds a PC by its address, at the end of the row of the PCs. */
    private TextView addCard() {
        TextView card = new TextView(activity);
        text(card, 24, Color.WHITE, true);
        card.setTextColor(activity.getColorStateList(R.color.focus_content));
        card.setText(R.string.pc_add);
        card.setGravity(Gravity.CENTER);
        card.setPadding(px(36), 0, px(36), 0);
        StateListDrawable background = new StateListDrawable();
        background.addState(new int[]{android.R.attr.state_focused}, shape(Color.WHITE, 26, 0));
        background.addState(new int[]{}, shape(0x1FFFFFFF, 26, 0));
        card.setBackground(background);
        card.setFocusable(true);
        card.setTag("add_pc");
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            card.setDefaultFocusHighlightEnabled(false);
        }
        card.setOnClickListener(v -> {
            View add = activity.findViewById(R.id.manuallyAddPc);
            if (add != null) {
                add.performClick();
            }
        });
        return card;
    }

    private void choose(String uuid) {
        if (!uuid.equals(chosen)) {
            chosen = uuid;
            fill();
        }
    }

    /** Focus, and the options menu on long press or X. */
    private void prepare(Choice choice) {
        choice.setFocusable(true);
        choice.setClickable(true);
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            choice.setDefaultFocusHighlightEnabled(false);
        }
        choice.setOnLongClickListener(v -> {
            activity.openContextMenu(v);
            return true;
        });
        choice.setOnKeyListener((v, code, event) -> {
            if (code != KeyEvent.KEYCODE_BUTTON_X && code != KeyEvent.KEYCODE_BUTTON_Y) {
                return false;
            }
            if (event.getAction() == KeyEvent.ACTION_UP) {
                activity.openContextMenu(v);
            }
            return true;
        });
    }

    private LinearLayout.LayoutParams buttonPlace(int width) {
        LinearLayout.LayoutParams place = new LinearLayout.LayoutParams(width, px(92));
        place.rightMargin = px(24);
        return place;
    }

    private TextView text(TextView view, int size, int colour, boolean bold) {
        view.setTextSize(TypedValue.COMPLEX_UNIT_PX, size * unit);
        view.setTextColor(colour);
        if (bold) {
            view.setTypeface(Typeface.DEFAULT_BOLD);
        }
        return view;
    }

    private GradientDrawable shape(int colour, int radius, int line) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(colour);
        shape.setCornerRadius(px(radius));
        if (line != 0) {
            shape.setStroke(px(4), line);
        }
        return shape;
    }

    private int px(int value) {
        return Math.round(value * unit);
    }
}
