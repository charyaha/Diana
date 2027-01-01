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
import android.widget.RelativeLayout;
import android.animation.ObjectAnimator;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.TransitionDrawable;
import android.view.animation.DecelerateInterpolator;
import android.widget.TextView;

import com.limelight.AppView;
import com.limelight.R;
import com.limelight.grid.AppGridAdapter;
import com.limelight.utils.CacheHelper;
import com.limelight.utils.LaunchScreen;

import java.io.File;
import java.util.HashMap;
import java.util.Map;

/** The games on a single row, the chosen one larger, its name underneath. */
public final class GameRow extends LinearLayout {
    public interface Listener {
        void launch(AppView.AppObject app, View card);
    }

    // Every card keeps the same place: the chosen one only grows, which costs no layout
    private static final int WIDTH = 220, HEIGHT = 330, GAP = 28;
    private static final float GROWN = 1.32f;
    private static final int ROOM = Math.round(WIDTH * (GROWN - 1) / 2);

    private final Activity activity;
    private final AppGridAdapter adapter;
    private final Listener listener;
    private final java.util.function.Consumer<AppView.AppObject> options;
    private final String pcUuid;
    private final ImageView backdrop;
    private final float unit;

    private final HorizontalScrollView scroll;
    private final LinearLayout row;
    private final TextView title;
    private final TextView pc;
    private final CharSequence pcName;
    private final Map<Integer, Card> cards = new HashMap<>();
    private Card chosen;
    // The controller's selection has left the row, for the buttons at the top
    private boolean away;
    private final android.view.ViewTreeObserver.OnGlobalFocusChangeListener leaving = (from, to) -> {
        // Nothing focused, as under a finger: leave the row as it is
        if (to != null) {
            setAway(!(to instanceof Card));
        }
    };
    private int seenRunning;
    private ObjectAnimator sliding;
    private Drawable painted = new ColorDrawable(Color.TRANSPARENT);
    private Runnable painting;
    // The last soft backgrounds, so that going back and forth is immediate
    private final android.util.LruCache<Integer, Bitmap> soft = new android.util.LruCache<>(30);
    private final java.util.concurrent.ExecutorService painter =
            java.util.concurrent.Executors.newSingleThreadExecutor();

    /** One game; knows its place, for the options menu. */
    private static final class Card extends FrameLayout {
        int position;
        AppView.AppObject app;
        ImageView image;
        RelativeLayout mask;
        ImageView overlay;
        TextView name;
        TextView badge;

        Card(Context context) {
            super(context);
        }

        @Override
        protected ContextMenu.ContextMenuInfo getContextMenuInfo() {
            return new AdapterView.AdapterContextMenuInfo(this, position, app.app.getAppId());
        }
    }

    public GameRow(Activity activity, AppGridAdapter adapter, String pcUuid, String pcName,
                   ImageView backdrop, Listener listener,
                   java.util.function.Consumer<AppView.AppObject> options) {
        super(activity);
        this.activity = activity;
        this.adapter = adapter;
        this.listener = listener;
        this.options = options;
        this.pcUuid = pcUuid;
        this.backdrop = backdrop;

        android.util.DisplayMetrics metrics = getResources().getDisplayMetrics();
        unit = Math.min(metrics.widthPixels / 1600f,
                (metrics.heightPixels - 46 * metrics.density) / 800f);

        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER_VERTICAL);

        setClipChildren(false);
        scroll = new HorizontalScrollView(activity) {
            // The row slides on its own: the system's jump to the focused card would fight it
            @Override
            protected int computeScrollDeltaToGetChildRectOnScreen(android.graphics.Rect rect) {
                return 0;
            }

            @Override
            public boolean onInterceptTouchEvent(android.view.MotionEvent event) {
                if (sliding != null) {
                    sliding.cancel();
                }
                return super.onInterceptTouchEvent(event);
            }
        };
        scroll.setClipChildren(false);
        // An empty row must not take the controller's selection: only its cards are chosen
        scroll.setFocusable(false);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.setClipToPadding(false);
        row = new LinearLayout(activity);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(px(90 + ROOM), 0, Math.max(0, metrics.widthPixels - px(90 + WIDTH + ROOM)), 0);
        row.setClipToPadding(false);
        row.setClipChildren(false);
        scroll.addView(row);
        // Which PC these games are on, above them
        pc = text(30, Color.WHITE, true);
        pc.setSingleLine(true);
        pc.setEllipsize(TextUtils.TruncateAt.END);
        android.text.SpannableString name = new android.text.SpannableString("\u25CF  " + pcName);
        name.setSpan(new android.text.style.ForegroundColorSpan(0xFF4ADE80), 0, 1, 0);
        pc.setText(name);
        addView(pc, margins(0));
        this.pcName = name;
        addView(scroll, new LayoutParams(-1, px(470)));

        title = text(48, Color.WHITE, true);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        addView(title, margins(18));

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

    private void fill() {
        int keep = chosen != null ? chosen.app.app.getAppId() : -1;
        boolean hadFocus = chosen != null && chosen.hasFocus();
        // The order on screen, to stay in place when the chosen one leaves the row
        java.util.List<Integer> before = new java.util.ArrayList<>();
        for (int i = 0; i < row.getChildCount(); i++) {
            before.add(((Card) row.getChildAt(i)).app.app.getAppId());
        }
        row.removeAllViews();
        Card first = null, running = null, same = null;
        for (int i = 0; i < adapter.getCount(); i++) {
            AppView.AppObject app = (AppView.AppObject) adapter.getItem(i);
            Card card = cards.get(app.app.getAppId());
            if (card == null || card.app != app) {
                card = card(app);
                cards.put(app.app.getAppId(), card);
            }
            card.position = i;
            adapter.populateView(card, card.image, card.mask, null, card.name, card.overlay, app);
            // A badge says it better than the dimmed cover with its play sign
            card.overlay.setVisibility(GONE);
            card.mask.setBackgroundColor(0);
            card.badge.setVisibility(app.isRunning ? VISIBLE : GONE);
            LayoutParams size = new LayoutParams(px(WIDTH), px(HEIGHT));
            size.rightMargin = px(GAP);
            row.addView(card, size);
            if (first == null) {
                first = card;
            }
            if (app.isRunning) {
                running = card;
            }
            if (app.app.getAppId() == keep) {
                same = card;
            }
        }
        if (same == null && before.contains(keep)) {
            same = neighbour(before, before.indexOf(keep));
        }
        // A game that has just started takes the choice, else it stays where the player left it
        int runningId = running != null ? running.app.app.getAppId() : 0;
        Card next = running != null && runningId != seenRunning ? running
                : same != null ? same : first;
        seenRunning = runningId;
        chosen = null;
        if (next == null) {
            title.setText("");
            return;
        }
        choose(next, false);
        if (hadFocus || !isInTouchMode()) {
            final Card target = next;
            target.post(target::requestFocus);
        }
    }

    /** The nearest game still there: the one just before, else the one just after. */
    private Card neighbour(java.util.List<Integer> before, int gone) {
        for (int step = 1; step < before.size(); step++) {
            for (int at : new int[]{gone - step, gone + step}) {
                if (at < 0 || at >= before.size()) {
                    continue;
                }
                for (int i = 0; i < row.getChildCount(); i++) {
                    Card card = (Card) row.getChildAt(i);
                    if (card.app.app.getAppId() == before.get(at)) {
                        return card;
                    }
                }
            }
        }
        return null;
    }

    private Card card(AppView.AppObject app) {
        Card card = new Card(activity);
        card.app = app;
        card.setFocusable(true);
        card.setClickable(true);
        card.setLongClickable(true);
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            card.setDefaultFocusHighlightEnabled(false);
        }

        FrameLayout art = new FrameLayout(activity);
        art.setBackground(rounded(0xFF241F30, 22));
        art.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), px(22));
            }
        });
        art.setClipToOutline(true);
        card.addView(art, new FrameLayout.LayoutParams(-1, -1));

        card.image = new ImageView(activity);
        card.image.setId(R.id.grid_image);
        card.image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        art.addView(card.image, new FrameLayout.LayoutParams(-1, -1));
        card.mask = new RelativeLayout(activity);
        art.addView(card.mask, new FrameLayout.LayoutParams(-1, -1));
        card.overlay = new ImageView(activity);
        card.name = text(28, Color.WHITE, true);
        card.name.setGravity(Gravity.CENTER);
        card.name.setPadding(px(16), px(16), px(16), px(16));
        art.addView(card.name, new FrameLayout.LayoutParams(-1, -1));

        card.badge = text(22, 0xFF06210F, true);
        card.badge.setText(R.string.row_running);
        card.badge.setBackground(rounded(0xFF4ADE80, 30));
        card.badge.setPadding(px(22), px(8), px(22), px(8));
        FrameLayout.LayoutParams corner = new FrameLayout.LayoutParams(-2, -2);
        corner.setMargins(px(20), px(20), 0, 0);
        card.addView(card.badge, corner);


        card.setOnClickListener(v -> {
            choose(card, true);
            listener.launch(card.app, card);
        });
        card.setOnFocusChangeListener((v, focused) -> {
            if (focused) {
                choose(card, true);
            }
        });
        card.setOnKeyListener((v, code, event) -> {
            if (code != KeyEvent.KEYCODE_BUTTON_X && code != KeyEvent.KEYCODE_BUTTON_Y) {
                return false;
            }
            if (event.getAction() == KeyEvent.ACTION_UP) {
                options.accept(card.app);
            }
            return true;
        });
        card.setOnLongClickListener(v -> {
            options.accept(card.app);
            return true;
        });
        return card;
    }

    private void setAway(boolean value) {
        if (away != value) {
            away = value;
            title.setAlpha(value ? 0f : 1f);
            if (chosen != null) {
                arrange(true);
            }
        }
    }

    // "Running" turns into "Closing" as soon as a quit is asked, before the PC says it is done
    private final Runnable badges = new Runnable() {
        @Override
        public void run() {
            boolean closing = adapter.closing();
            for (int i = 0; i < row.getChildCount(); i++) {
                Card card = (Card) row.getChildAt(i);
                if (card.badge.getVisibility() == VISIBLE && closing != Boolean.TRUE.equals(card.badge.getTag())) {
                    card.badge.setTag(closing);
                    card.badge.setText(closing ? R.string.row_closing : R.string.row_running);
                    card.badge.setBackground(rounded(closing ? 0xFFFF8A4C : 0xFF4ADE80, 30));
                }
            }
            postDelayed(this, 300);
        }
    };

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        locate();
        post(badges);
        getViewTreeObserver().addOnGlobalFocusChangeListener(leaving);
    }

    /** "Local" or "Remote" beside the PC's name, asked again each time the screen comes back. */
    private void locate() {
        com.limelight.nvstream.http.ComputerDetails computer = adapter.computer();
        android.content.Context context = activity.getApplicationContext();
        new Thread(() -> {
            boolean home = com.limelight.utils.AutoConnect.isHome(context, computer);
            activity.runOnUiThread(() -> pc.setText(new android.text.SpannableStringBuilder(pcName)
                    .append("  \u00B7  ")
                    .append(context.getString(home ? R.string.games_local : R.string.games_remote))));
        }).start();
    }

    @Override
    public void onWindowFocusChanged(boolean hasWindowFocus) {
        super.onWindowFocusChanged(hasWindowFocus);
        if (hasWindowFocus) {
            locate();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        getViewTreeObserver().removeOnGlobalFocusChangeListener(leaving);
        removeCallbacks(badges);
        super.onDetachedFromWindow();
    }

    /** Grows the chosen card and moves the others aside. */
    private void arrange(boolean animate) {
        int at = away ? -1 : row.indexOfChild(chosen);
        for (int i = 0; i < row.getChildCount(); i++) {
            Card card = (Card) row.getChildAt(i);
            float scale = i == at ? GROWN : 1f;
            float aside = at < 0 ? 0 : i < at ? -px(ROOM) : i > at ? px(ROOM) : 0;
            card.animate().cancel();
            if (animate) {
                card.animate().scaleX(scale).scaleY(scale).translationX(aside)
                        .setDuration(120).setInterpolator(new DecelerateInterpolator());
            } else {
                card.setScaleX(scale);
                card.setScaleY(scale);
                card.setTranslationX(aside);
            }
        }
    }

    private void choose(Card card, boolean animate) {
        if (chosen != card) {
            chosen = card;
            arrange(animate);
            title.setText(card.app.app.getAppName());
            paint(card.app.app.getAppId());
        }
        int left = row.indexOfChild(card) * (px(WIDTH) + px(GAP));
        if (sliding != null) {
            sliding.cancel();
        }
        if (animate) {
            sliding = ObjectAnimator.ofInt(scroll, "scrollX", scroll.getScrollX(), left);
            sliding.setDuration(150);
            sliding.setInterpolator(new DecelerateInterpolator());
            sliding.start();
        } else {
            scroll.post(() -> scroll.scrollTo(left, 0));
        }
    }

    /** The background takes the colours of the chosen game, fading from the previous one. */
    private void paint(int appId) {
        if (painting != null) {
            removeCallbacks(painting);
        }
        // Not for every card flown over
        painting = () -> {
            Bitmap ready = soft.get(appId);
            if (ready != null) {
                fadeTo(ready);
                return;
            }
            painter.execute(() -> {
                File file = CacheHelper.openPath(false, activity.getCacheDir(), "boxart", pcUuid, appId + ".png");
                Bitmap art = null;
                if (file.exists()) {
                    BitmapFactory.Options small = new BitmapFactory.Options();
                    small.inSampleSize = 4;
                    art = BitmapFactory.decodeFile(file.getAbsolutePath(), small);
                }
                Bitmap result = art == null ? null : LaunchScreen.blur(art);
                activity.runOnUiThread(() -> {
                    if (result != null) {
                        soft.put(appId, result);
                    }
                    if (chosen != null && chosen.app.app.getAppId() == appId) {
                        fadeTo(result);
                    }
                });
            });
        };
        postDelayed(painting, 90);
    }

    private void fadeTo(Bitmap bitmap) {
        Drawable next = bitmap == null ? new ColorDrawable(Color.TRANSPARENT)
                : new BitmapDrawable(getResources(), bitmap);
        TransitionDrawable fade = new TransitionDrawable(new Drawable[]{painted, next});
        // The new picture comes over the old one: fading both let the wallpaper behind show through
        fade.setCrossFadeEnabled(bitmap == null);
        backdrop.setImageDrawable(fade);
        fade.startTransition(300);
        painted = next;
    }

    private TextView text(int size, int colour, boolean bold) {
        TextView view = new TextView(activity);
        view.setTextSize(TypedValue.COMPLEX_UNIT_PX, size * unit);
        view.setTextColor(colour);
        if (bold) {
            view.setTypeface(Typeface.DEFAULT_BOLD);
        }
        return view;
    }

    private LayoutParams margins(int top) {
        LayoutParams params = new LayoutParams(-2, -2);
        params.setMargins(px(92), px(top), px(92), 0);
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
}
