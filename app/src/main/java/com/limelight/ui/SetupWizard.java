package com.limelight.ui;

import android.app.AlertDialog;
import android.app.Dialog;
import android.database.DataSetObserver;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.os.Bundle;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.RelativeSizeSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.limelight.PcView;
import com.limelight.R;
import com.limelight.binding.PlatformBinding;
import com.limelight.computers.ComputerDatabaseManager;
import com.limelight.computers.ComputerManagerService;
import com.limelight.nvstream.http.ComputerDetails;
import com.limelight.nvstream.http.NvHTTP;
import com.limelight.nvstream.http.PairingManager;
import com.limelight.utils.Journal;
import com.limelight.utils.ServerHelper;
import com.limelight.utils.StreamMode;
import com.limelight.utils.Vpn;
import com.limelight.utils.VpnMenu;

import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;

/**
 * Adds a PC from end to end: the PC, pairing, the VPN to use away from home, the picture.
 * A full-screen window over the list of PCs, which keeps looking for them underneath.
 */
public final class SetupWizard extends Dialog {
    private static final int WELCOME = 0, COMPUTER = 1, PAIRING = 2, ACCESS = 3, WIREGUARD = 4,
            TAILSCALE = 5, PICTURE = 6, DONE = 7, KEYS = 8;

    private final PcView activity;
    private final float unit;
    private final boolean welcome;

    private TextView title;
    private TextView subtitle;
    private LinearLayout steps;
    private LinearLayout content;
    private LinearLayout buttons;

    private int step;
    private String uuid;
    private String shownList = "";

    // One pairing at a time: it cannot be cancelled, only waited for
    private String pairing;
    private String pin;
    private String pairError;
    private String paired;

    private String testResult;
    private boolean testing;
    private boolean adding;

    private final DataSetObserver observer = new DataSetObserver() {
        @Override
        public void onChanged() {
            // The list of PCs is polled all the time: only a real change draws it again
            if (step == COMPUTER && !listSignature().equals(shownList)) {
                render();
            }
        }
    };

    public SetupWizard(PcView activity, boolean welcome) {
        super(activity, android.R.style.Theme_DeviceDefault_NoActionBar_Fullscreen);
        this.activity = activity;
        this.welcome = welcome;
        android.util.DisplayMetrics metrics = activity.getResources().getDisplayMetrics();
        unit = Math.min(metrics.widthPixels / 1600f, metrics.heightPixels / 900f);
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);

        FrameLayout root = new FrameLayout(getContext());
        root.setBackgroundResource(R.drawable.pc_background);
        root.addView(new DianaSky(getContext(), null), new FrameLayout.LayoutParams(-1, -1));
        View shade = new View(getContext());
        shade.setBackgroundColor(0x990B0A10);
        root.addView(shade, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout page = column();
        page.setPadding(px(92), px(38), px(92), px(54));
        root.addView(page, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout header = row();
        header.setGravity(Gravity.CENTER_VERTICAL);
        ImageView logo = new ImageView(getContext());
        logo.setImageResource(R.drawable.diana_logo);
        header.addView(logo, new LinearLayout.LayoutParams(px(82), px(82)));
        LinearLayout names = column();
        names.addView(label("Diana", 40, Color.WHITE, true));
        TextView tag = label("PC GAME STREAMING", 17, 0xFFB9B0C9, false);
        tag.setLetterSpacing(0.16f);
        names.addView(tag);
        LinearLayout.LayoutParams beside = new LinearLayout.LayoutParams(-2, -2);
        beside.leftMargin = px(20);
        header.addView(names, beside);
        header.addView(new View(getContext()), new LinearLayout.LayoutParams(0, 1, 1));
        steps = row();
        header.addView(steps);
        page.addView(header);

        title = label("", 56, Color.WHITE, true);
        page.addView(title, below(46));
        subtitle = label("", 25, 0xFFE2DCEE, false);
        page.addView(subtitle, below(8));

        ScrollView scroll = new ScrollView(getContext());
        content = column();
        content.setPadding(px(8), px(8), px(8), px(8));
        scroll.addView(content);
        LinearLayout.LayoutParams middle = new LinearLayout.LayoutParams(-1, 0, 1);
        middle.topMargin = px(30);
        page.addView(scroll, middle);

        buttons = row();
        buttons.setPadding(px(8), px(8), px(8), 0);
        page.addView(buttons);

        setContentView(root);
        Window window = getWindow();
        if (window != null) {
            window.setLayout(-1, -1);
        }
        activity.computers().registerDataSetObserver(observer);
        setOnDismissListener(d -> {
            activity.computers().unregisterDataSetObserver(observer);
            activity.setupClosed();
        });
        go(welcome ? WELCOME : COMPUTER);
    }

    @Override
    public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        Window window = getWindow();
        if (focused && window != null) {
            window.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        }
    }

    @Override
    public void onBackPressed() {
        switch (step) {
            case COMPUTER:
                if (welcome) {
                    go(KEYS);
                } else {
                    dismiss();
                }
                break;
            case KEYS:
                go(WELCOME);
                break;
            case PAIRING:
            case ACCESS:
                go(COMPUTER);
                break;
            case WIREGUARD:
            case TAILSCALE:
                go(ACCESS);
                break;
            case PICTURE:
                go(ACCESS);
                break;
            default:
                dismiss();
        }
    }

    /** After a file was picked. */
    public void refresh() {
        render();
    }

    private void go(int next) {
        // Leaving a pairing still waiting: the search for PCs starts again
        if (next != PAIRING && pairing != null) {
            activity.resumePolling();
        }
        step = next;
        testResult = null;
        render();
    }

    private void render() {
        View focused = content.findFocus();
        Object keep = focused == null ? buttons.findFocus() == null ? null : buttons.findFocus().getTag()
                : focused.getTag();
        content.removeAllViews();
        buttons.removeAllViews();
        subtitle.setText("");
        stepper();

        View first = null;
        switch (step) {
            case WELCOME:
                first = showWelcome();
                break;
            case KEYS:
                first = showKeys();
                break;
            case COMPUTER:
                first = showComputers();
                break;
            case PAIRING:
                first = showPairing();
                break;
            case ACCESS:
                first = showAccess();
                break;
            case WIREGUARD:
                first = showWireGuard();
                break;
            case TAILSCALE:
                first = showTailscale();
                break;
            case PICTURE:
                first = showPicture();
                break;
            default:
                first = showDone();
        }
        View same = keep == null ? null : content.findViewWithTag(keep);
        if (same == null && keep != null) {
            same = buttons.findViewWithTag(keep);
        }
        View target = same != null ? same : first;
        if (target != null) {
            target.post(target::requestFocus);
        }
    }

    private void stepper() {
        steps.removeAllViews();
        if (step == WELCOME || step == KEYS) {
            return;
        }
        int[] names = {R.string.setup_step_computer, R.string.setup_step_pairing, R.string.setup_step_access,
                R.string.tab_image, R.string.setup_step_done};
        int current = step == COMPUTER ? 0 : step == PAIRING ? 1 : step <= TAILSCALE ? 2 : step == PICTURE ? 3 : 4;
        for (int i = 0; i < names.length; i++) {
            TextView name = label(text(names[i]), 18, i == current ? Color.WHITE
                    : i < current ? 0xFF86EFAC : 0xFF77718A, i == current);
            name.setPadding(px(16), px(7), px(16), px(7));
            if (i == current) {
                name.setBackground(shape(0x24FFFFFF, 22));
            }
            steps.addView(name);
        }
    }

    private View showWelcome() {
        head(text(R.string.setup_welcome_title), text(R.string.setup_welcome_text));
        LinearLayout cards = row();
        int[][] texts = {{R.string.setup_card_pc, R.string.setup_card_pc_text},
                {R.string.setup_card_local, R.string.setup_card_local_text},
                {R.string.setup_step_access, R.string.setup_card_away_text}};
        for (int i = 0; i < texts.length; i++) {
            LinearLayout card = panel();
            TextView number = label(String.valueOf(i + 1), 26, 0xFF0B0A10, true);
            number.setGravity(Gravity.CENTER);
            number.setBackground(shape(0xFFFF8A4C, 28));
            card.addView(number, new LinearLayout.LayoutParams(px(54), px(54)));
            card.addView(label(text(texts[i][0]), 31, Color.WHITE, true), below(20));
            card.addView(label(text(texts[i][1]), 21, 0xFFCFC8DD, false), below(14));
            cards.addView(card, side(i, -1));
        }
        content.addView(cards);
        View add = button(text(R.string.setup_add), "add", () -> go(KEYS));
        button(text(R.string.setup_later), "later", this::dismiss);
        return add;
    }

    private View showKeys() {
        head(text(R.string.setup_keys_title), text(R.string.setup_keys_text));
        String chosen = android.preference.PreferenceManager.getDefaultSharedPreferences(activity)
                .getString(Keys.PREF, "xbox");
        LinearLayout cards = row();
        String[] styles = {"xbox", "ps", "switch"};
        String[] names = activity.getResources().getStringArray(R.array.keys_style_names);
        View first = null;
        for (int i = 0; i < styles.length; i++) {
            String style = styles[i];
            LinearLayout card = panel();
            card.addView(label(names[i], 31, Color.WHITE, true));
            card.addView(Keys.preview(activity, style, Keys.SELECT, Keys.BACK), below(24));
            card.setFocusable(true);
            card.setClickable(true);
            card.setTag(style);
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                card.setDefaultFocusHighlightEnabled(false);
            }
            android.graphics.drawable.StateListDrawable look = new android.graphics.drawable.StateListDrawable();
            look.addState(new int[]{android.R.attr.state_focused}, shape(0x40FF8A4C, 26));
            look.addState(new int[]{android.R.attr.state_pressed}, shape(0x40FF8A4C, 26));
            look.addState(new int[0], shape(0x17FFFFFF, 26));
            card.setBackground(look);
            card.setOnClickListener(v -> {
                android.preference.PreferenceManager.getDefaultSharedPreferences(activity).edit()
                        .putString(Keys.PREF, style).apply();
                go(COMPUTER);
            });
            cards.addView(card, side(i, -1));
            if (first == null || style.equals(chosen)) {
                first = card;
            }
        }
        content.addView(cards);
        return first;
    }

    private List<ComputerDetails> list() {
        List<ComputerDetails> all = new ArrayList<>();
        for (int i = 0; i < activity.computers().getCount(); i++) {
            all.add(((PcView.ComputerObject) activity.computers().getItem(i)).details);
        }
        return all;
    }

    private static boolean isPaired(ComputerDetails computer) {
        return computer.serverCert != null && computer.pairState != PairingManager.PairState.NOT_PAIRED;
    }

    private String describe(ComputerDetails computer) {
        ComputerDetails.AddressTuple address = computer.activeAddress != null ? computer.activeAddress
                : computer.localAddress != null ? computer.localAddress : computer.manualAddress;
        String state = text(computer.state == ComputerDetails.State.ONLINE ? R.string.pc_online
                : computer.state == ComputerDetails.State.OFFLINE ? R.string.pc_off : R.string.pc_searching);
        return (address == null ? "" : address.address + "  ·  ") + state
                + (isPaired(computer) ? "  ·  " + text(R.string.setup_already) : "");
    }

    private String listSignature() {
        StringBuilder signature = new StringBuilder();
        for (ComputerDetails computer : list()) {
            signature.append(computer.uuid).append(computer.name).append(describe(computer)).append(';');
        }
        return signature.toString();
    }

    private View showComputers() {
        head(text(R.string.setup_computer_title), text(R.string.setup_computer_text));
        shownList = listSignature();
        LinearLayout both = row();
        LinearLayout choices = column();
        View first = null;
        boolean unpaired = false;
        for (ComputerDetails computer : list()) {
            View choice = choice(computer.name, describe(computer), computer.uuid, () -> chose(computer.uuid));
            choices.addView(choice, below(14));
            // The ones still to add come first under the cursor
            if (first == null || (!unpaired && !isPaired(computer))) {
                first = choice;
                unpaired = !isPaired(computer);
            }
        }
        choices.addView(label(text(adding ? R.string.setup_adding : R.string.pc_searching), 21, 0xFFB9B0C9, false), below(18));
        both.addView(choices, new LinearLayout.LayoutParams(px(820), -2));
        LinearLayout help = column();
        help.addView(label(text(R.string.setup_missing_title), 28, Color.WHITE, true));
        help.addView(label(text(R.string.setup_missing_text), 21, 0xFFCFC8DD, false), below(16));
        LinearLayout.LayoutParams right = new LinearLayout.LayoutParams(0, -2, 1);
        right.leftMargin = px(60);
        both.addView(help, right);
        content.addView(both);

        View type = button(text(R.string.setup_type_address), "address", this::askAddress);
        button(text(R.string.setup_back), "back", this::onBackPressed);
        return first != null ? first : type;
    }

    private ComputerDetails find(String id) {
        for (ComputerDetails computer : list()) {
            if (computer.uuid.equals(id)) {
                return computer;
            }
        }
        ComputerManagerService.ComputerManagerBinder binder = activity.binder();
        return binder == null || id == null ? null : binder.getComputer(id);
    }

    private void chose(String id) {
        ComputerDetails computer = find(id);
        if (computer == null) {
            return;
        }
        uuid = id;
        pairError = null;
        if (isPaired(computer) || id.equals(paired)) {
            go(ACCESS);
        } else if (computer.state != ComputerDetails.State.ONLINE || computer.activeAddress == null) {
            message(text(R.string.setup_off));
        } else {
            go(PAIRING);
        }
    }

    private static ComputerDetails.AddressTuple address(String typed) {
        if (typed.isEmpty() || typed.contains(" ") || typed.contains("/")) {
            return null;
        }
        android.net.Uri uri = android.net.Uri.parse("art://" + typed);
        if (uri.getHost() == null || uri.getHost().isEmpty()) {
            uri = android.net.Uri.parse("art://[" + typed + "]");
        }
        String host = uri.getHost();
        int port = uri.getPort();
        return host == null || host.isEmpty() ? null
                : new ComputerDetails.AddressTuple(host, port == -1 ? NvHTTP.DEFAULT_HTTP_PORT : port);
    }

    private void ask(String heading, String hint, java.util.function.Consumer<ComputerDetails.AddressTuple> answer) {
        EditText input = new EditText(activity);
        input.setSingleLine();
        input.setHint(hint);
        com.limelight.ui.Keys.on(new AlertDialog.Builder(activity)
                .setTitle(heading)
                .setView(input)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    ComputerDetails.AddressTuple typed = address(input.getText().toString().trim());
                    if (typed != null) {
                        answer.accept(typed);
                    } else {
                        message(text(R.string.setup_bad_address));
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show());
    }

    private void askAddress() {
        if (adding) {
            return;
        }
        ask(text(R.string.setup_type_address), "192.168.1.20", address -> {
            ComputerManagerService.ComputerManagerBinder binder = activity.binder();
            if (binder == null) {
                return;
            }
            adding = true;
            render();
            new Thread(() -> {
                ComputerDetails computer = new ComputerDetails();
                computer.manualAddress = address;
                boolean found;
                try {
                    found = binder.addComputerBlocking(computer);
                } catch (InterruptedException | IllegalArgumentException e) {
                    found = false;
                }
                boolean added = found;
                activity.runOnUiThread(() -> {
                    adding = false;
                    if (!isShowing()) {
                        return;
                    }
                    if (!added) {
                        message(text(R.string.setup_not_found));
                    }
                    if (step == COMPUTER) {
                        render();
                    }
                });
            }).start();
        });
    }

    private void startPairing() {
        ComputerDetails computer = find(uuid);
        ComputerManagerService.ComputerManagerBinder binder = activity.binder();
        if (computer == null || binder == null || computer.activeAddress == null || pairing != null) {
            return;
        }
        String id = uuid;
        pairing = id;
        pairError = null;
        pin = PairingManager.generatePinString();
        String code = pin;
        new Thread(() -> {
            String error = null;
            try {
                activity.pausePolling();
                NvHTTP http = new NvHTTP(ServerHelper.getCurrentAddressFromComputer(computer), computer.httpsPort,
                        binder.getUniqueId(), computer.serverCert, PlatformBinding.getCryptoProvider(activity));
                if (http.getPairState() != PairingManager.PairState.PAIRED) {
                    PairingManager manager = http.getPairingManager();
                    PairingManager.PairState state = manager.pair(http.getServerInfo(true), code, null);
                    if (state == PairingManager.PairState.PAIRED) {
                        binder.getComputer(id).serverCert = manager.getPairedCert();
                        binder.invalidateStateForComputer(id);
                    } else if (state == PairingManager.PairState.PIN_WRONG) {
                        error = text(R.string.pair_incorrect_pin);
                    } else if (state == PairingManager.PairState.ALREADY_IN_PROGRESS) {
                        error = text(R.string.pair_already_in_progress);
                    } else {
                        error = text(computer.runningGameId != 0 ? R.string.pair_pc_ingame : R.string.pair_fail);
                    }
                }
            } catch (Exception e) {
                error = text(R.string.pair_fail);
                Journal.add("Assistant : appairage impossible, " + e);
            }
            String failed = error;
            activity.runOnUiThread(() -> {
                pairing = null;
                activity.resumePolling();
                if (failed == null) {
                    paired = id;
                }
                if (isShowing() && step == PAIRING && id.equals(uuid)) {
                    if (failed == null) {
                        go(ACCESS);
                    } else {
                        pairError = failed;
                        render();
                    }
                }
            });
        }).start();
    }

    private View showPairing() {
        ComputerDetails computer = find(uuid);
        head(text(R.string.setup_step_pairing), text(R.string.setup_pairing_text));
        if (pairing == null && pairError == null) {
            startPairing();
        }
        boolean other = pairing != null && !pairing.equals(uuid);
        LinearLayout both = row();
        LinearLayout left = column();
        if (!other && pin != null && pairError == null) {
            LinearLayout digits = row();
            for (char digit : pin.toCharArray()) {
                TextView box = label(String.valueOf(digit), 84, Color.WHITE, true);
                box.setGravity(Gravity.CENTER);
                box.setBackground(shape(0x24FFFFFF, 22));
                LinearLayout.LayoutParams place = new LinearLayout.LayoutParams(px(118), px(150));
                place.rightMargin = px(20);
                digits.addView(box, place);
            }
            left.addView(digits);
            left.addView(label(text(R.string.setup_waiting), 21, 0xFFB9B0C9, false), below(24));
        } else {
            left.addView(label(other ? text(R.string.pair_already_in_progress) : pairError, 25, 0xFFFFB4A0, false));
        }
        both.addView(left, new LinearLayout.LayoutParams(px(640), -2));

        String address = computer == null || computer.activeAddress == null ? "localhost" : computer.activeAddress.address;
        LinearLayout how = column();
        how.addView(numbered(1, text(R.string.setup_pair_1), "https://localhost:47990   ·   https://" + address + ":47990"));
        how.addView(numbered(2, text(R.string.setup_pair_2), text(R.string.setup_pair_2_text)), below(22));
        how.addView(numbered(3, text(R.string.setup_pair_3), text(R.string.setup_pair_3_text)), below(22));
        both.addView(how, new LinearLayout.LayoutParams(0, -2, 1));
        content.addView(both);

        View retry = null;
        if (pairError != null) {
            retry = button(text(R.string.setup_new_code), "retry", () -> {
                pairError = null;
                render();
            });
        }
        View back = button(text(R.string.setup_back), "back", this::onBackPressed);
        return retry != null ? retry : back;
    }

    private View showAccess() {
        head(text(R.string.setup_step_access), text(R.string.setup_access_text));
        String current = StreamMode.vpnNameFor(activity, uuid);
        LinearLayout cards = row();
        View none = card(text(R.string.vpn_none), text(R.string.setup_none_text), "none", () -> {
            StreamMode.setVpnNameFor(activity, uuid, "");
            go(PICTURE);
        });
        View wireGuard = card("WireGuard", text(R.string.setup_wireguard_text), "wireguard", () -> go(WIREGUARD));
        View tailscale = card("Tailscale", text(R.string.setup_tailscale_text), "tailscale", () -> go(TAILSCALE));
        cards.addView(none, side(0, px(300)));
        cards.addView(wireGuard, side(1, px(300)));
        cards.addView(tailscale, side(2, px(300)));
        content.addView(cards);
        button(text(R.string.setup_back), "back", this::onBackPressed);
        return Vpn.TAILSCALE.equals(current) ? tailscale : current == null ? none : wireGuard;
    }

    private View showWireGuard() {
        head(text(R.string.setup_import_title), text(R.string.setup_import_text));
        String current = StreamMode.vpnNameFor(activity, uuid);
        if (Vpn.TAILSCALE.equals(current)) {
            current = null;
        }
        LinearLayout both = row();
        LinearLayout how = column();
        how.addView(numbered(1, text(R.string.setup_wg_1), text(R.string.setup_wg_1_text)));
        how.addView(numbered(2, text(R.string.setup_wg_2), text(R.string.setup_wg_2_text)), below(22));
        how.addView(numbered(3, text(R.string.setup_wg_3), text(R.string.setup_wg_3_text)), below(22));
        both.addView(how, new LinearLayout.LayoutParams(px(760), -2));

        LinearLayout files = column();
        View chosen = null;
        for (String name : Vpn.names(activity)) {
            if (Vpn.TAILSCALE.equals(name)) {
                continue;
            }
            View choice = choice(name, name.equals(current) ? "● " + text(R.string.setup_chosen) : "", "file:" + name, () -> {
                StreamMode.setVpnNameFor(activity, uuid, name);
                go(PICTURE);
            });
            files.addView(choice, below(12));
            if (name.equals(current)) {
                chosen = choice;
            }
        }
        both.addView(files, new LinearLayout.LayoutParams(0, -2, 1));
        content.addView(both);

        View next = null;
        if (current != null) {
            next = button(text(R.string.setup_continue), "next", () -> go(PICTURE));
        }
        View file = button(text(R.string.vpn_import), "import", () -> VpnMenu.pickFile(activity, uuid));
        button(text(R.string.setup_back), "back", this::onBackPressed);
        return next != null ? next : chosen != null ? chosen : file;
    }

    private String tailscaleAddress() {
        ComputerDetails computer = find(uuid);
        ComputerDetails.AddressTuple manual = computer == null ? null : computer.manualAddress;
        // Tailscale hands out 100.x addresses, or names the PC by its own name
        return manual != null && (manual.address.startsWith("100.") || !manual.address.matches("[0-9.:]+"))
                ? manual.address : null;
    }

    private View showTailscale() {
        head(text(R.string.setup_tailscale_title), text(R.string.setup_tailscale_where));
        boolean installed = Vpn.tailscaleInstalled(activity);
        String address = tailscaleAddress();

        LinearLayout both = row();
        LinearLayout left = column();
        View field = choice(address == null ? "100.…" : address, text(R.string.setup_type_address), "field",
                this::askTailscaleAddress);
        left.addView(field, new LinearLayout.LayoutParams(px(700), -2));
        left.addView(label("● " + text(installed ? R.string.setup_installed : R.string.tailscale_missing), 22,
                installed ? 0xFF86EFAC : 0xFFFFB4A0, false), below(24));
        left.addView(label(text(R.string.setup_tailscale_auto), 22, 0xFFCFC8DD, false), below(18));
        if (testing || testResult != null) {
            left.addView(label(testing ? text(R.string.setup_testing) : testResult, 23, Color.WHITE, true), below(18));
        }
        both.addView(left, new LinearLayout.LayoutParams(px(800), -2));
        LinearLayout before = panel();
        before.addView(label(text(R.string.setup_before_title), 28, Color.WHITE, true));
        before.addView(label(text(R.string.setup_before_text), 21, 0xFFCFC8DD, false), below(16));
        both.addView(before, new LinearLayout.LayoutParams(0, -2, 1));
        content.addView(both);

        View next = button(text(R.string.setup_continue), "next", () -> {
            if (tailscaleAddress() == null) {
                message(text(R.string.setup_need_address));
                return;
            }
            try {
                Vpn.addTailscale(activity);
            } catch (java.io.IOException e) {
                message(e.getMessage());
                return;
            }
            StreamMode.setTailscaleAddress(activity, uuid, tailscaleAddress());
            StreamMode.setVpnNameFor(activity, uuid, Vpn.TAILSCALE);
            go(PICTURE);
        });
        button(text(R.string.setup_test), "test", this::testTailscale);
        button(text(R.string.setup_back), "back", this::onBackPressed);
        return address == null ? field : next;
    }

    private void askTailscaleAddress() {
        ask(text(R.string.setup_tailscale_title), "100.64.0.1", address -> {
            ComputerManagerService.ComputerManagerBinder binder = activity.binder();
            ComputerDetails computer = binder == null ? null : binder.getComputer(uuid);
            if (computer == null) {
                return;
            }
            // Kept without trying it: at home, Tailscale is off and the address does not answer
            computer.manualAddress = address;
            ComputerDatabaseManager database = new ComputerDatabaseManager(activity);
            database.updateComputer(computer);
            database.close();
            testResult = null;
            render();
        });
    }

    private void testTailscale() {
        String address = tailscaleAddress();
        ComputerDetails computer = find(uuid);
        if (address == null || computer == null) {
            message(text(R.string.setup_need_address));
            return;
        }
        if (testing) {
            return;
        }
        testing = true;
        render();
        int port = computer.manualAddress.port;
        new Thread(() -> {
            boolean started = false;
            String result;
            try {
                // Android runs one VPN at a time: ours leaves the place
                if (Vpn.isUp(activity) && !Vpn.TAILSCALE.equals(Vpn.upName(activity))) {
                    Vpn.down(activity);
                    Thread.sleep(1000);
                }
                if (!Vpn.anyActive(activity)) {
                    Vpn.up(activity, Vpn.TAILSCALE);
                    started = true;
                }
                try (Socket socket = new Socket()) {
                    socket.connect(new InetSocketAddress(address, port), 6000);
                    result = text(R.string.setup_test_ok);
                }
            } catch (Exception e) {
                result = text(Vpn.tailscaleInstalled(activity)
                        ? R.string.setup_test_failed : R.string.tailscale_missing);
                Journal.add("Assistant : test Tailscale, " + e);
            }
            if (started) {
                try {
                    Vpn.down(activity);
                } catch (Exception e) {
                    Journal.add("Assistant : Tailscale non coupé, " + e);
                }
            }
            String shown = result;
            activity.runOnUiThread(() -> {
                testing = false;
                testResult = shown;
                if (isShowing() && step == TAILSCALE) {
                    render();
                }
            });
        }).start();
    }

    private View showPicture() {
        head(text(R.string.setup_picture_title), text(R.string.setup_picture_text));
        LinearLayout both = row();
        View first = null;
        for (int side = 0; side < 2; side++) {
            boolean home = side == 0;
            LinearLayout panel = panel();
            panel.addView(label(text(home ? R.string.setup_card_local : R.string.setup_step_access), 30, Color.WHITE, true));
            int[] names = {R.string.row_resolution, R.string.row_fps, R.string.row_rate};
            for (int field = 0; field < names.length; field++) {
                int which = field;
                String tag = (home ? "home" : "away") + field;
                View line = line(text(names[field]) + "  :  "
                        + StreamMode.imageValue(activity, uuid, home, field) + "   ›", tag, () -> {
                    StreamMode.stepImage(activity, uuid, home, which, 1);
                    render();
                });
                panel.addView(line, below(12));
                if (first == null) {
                    first = line;
                }
            }
            both.addView(panel, side(side, -1));
        }
        content.addView(both);
        content.addView(label(text(R.string.setup_change_hint), 20, 0xFFB9B0C9, false), below(20));
        content.addView(label(text(R.string.setup_auto_rate), 20, 0xFFB9B0C9, false), below(6));
        button(text(R.string.setup_finish), "finish", () -> {
            activity.setupDone(uuid);
            go(DONE);
        });
        button(text(R.string.setup_back), "back", this::onBackPressed);
        return first;
    }

    private View showDone() {
        ComputerDetails computer = find(uuid);
        String name = computer == null ? "" : computer.name;
        head(text(R.string.setup_done_title), activity.getString(R.string.setup_done_text, name));
        String vpn = StreamMode.vpnNameFor(activity, uuid);
        String access = vpn == null ? text(R.string.vpn_none) : Vpn.TAILSCALE.equals(vpn) ? vpn : "WireGuard · " + vpn;
        LinearLayout panel = panel();
        String[][] lines = {{text(R.string.setup_step_computer), name},
                {text(R.string.setup_step_access), access},
                {text(R.string.setup_card_local), picture(true)},
                {text(R.string.setup_picture_away), picture(false)}};
        for (String[] line : lines) {
            LinearLayout both = row();
            both.addView(label(line[0], 22, 0xFFB9B0C9, false), new LinearLayout.LayoutParams(px(300), -2));
            both.addView(label(line[1], 23, Color.WHITE, true));
            panel.addView(both, below(14));
        }
        content.addView(panel, new LinearLayout.LayoutParams(px(900), -2));
        String id = uuid;
        View games = button(text(R.string.pc_games), "games", () -> {
            dismiss();
            activity.openSetupGames(id);
        });
        button(text(R.string.setup_another), "another", () -> {
            uuid = null;
            pin = null;
            go(COMPUTER);
        });
        button(text(R.string.setup_close), "close", this::dismiss);
        return games;
    }

    private String picture(boolean home) {
        return StreamMode.imageValue(activity, uuid, home, 0) + " · " + StreamMode.imageValue(activity, uuid, home, 1)
                + " FPS · " + StreamMode.imageValue(activity, uuid, home, 2);
    }

    private void head(String heading, String text) {
        title.setText(heading);
        subtitle.setText(text);
    }

    private String text(int id) {
        return activity.getString(id);
    }

    private void message(String text) {
        Toast.makeText(activity, text, Toast.LENGTH_LONG).show();
    }

    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(getContext());
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private LinearLayout row() {
        return new LinearLayout(getContext());
    }

    private LinearLayout panel() {
        LinearLayout panel = column();
        panel.setBackground(shape(0x17FFFFFF, 26));
        panel.setPadding(px(32), px(28), px(32), px(28));
        return panel;
    }

    private TextView label(String text, int size, int colour, boolean bold) {
        TextView label = new TextView(getContext());
        label.setText(text);
        label.setTextSize(TypedValue.COMPLEX_UNIT_PX, size * unit);
        label.setTextColor(colour);
        if (bold) {
            label.setTypeface(Typeface.DEFAULT_BOLD);
        }
        return label;
    }

    private LinearLayout numbered(int number, String heading, String detail) {
        LinearLayout line = row();
        TextView dot = label(String.valueOf(number), 22, 0xFF0B0A10, true);
        dot.setGravity(Gravity.CENTER);
        dot.setBackground(shape(0xFFFF8A4C, 22));
        line.addView(dot, new LinearLayout.LayoutParams(px(44), px(44)));
        LinearLayout words = column();
        words.addView(label(heading, 25, Color.WHITE, true));
        words.addView(label(detail, 20, 0xFFB9B0C9, false), below(6));
        LinearLayout.LayoutParams beside = new LinearLayout.LayoutParams(0, -2, 1);
        beside.leftMargin = px(22);
        line.addView(words, beside);
        return line;
    }

    /** White where the cursor is, like the rest of the application. */
    private TextView pressable(CharSequence text, int size, int radius, int colour, String tag, Runnable action) {
        TextView view = label("", size, Color.WHITE, true);
        view.setText(text);
        view.setTextColor(activity.getColorStateList(R.color.focus_content));
        StateListDrawable background = new StateListDrawable();
        background.addState(new int[]{android.R.attr.state_focused}, shape(Color.WHITE, radius));
        background.addState(new int[]{android.R.attr.state_pressed}, shape(0x59FFFFFF, radius));
        background.addState(new int[]{}, shape(colour, radius));
        view.setBackground(background);
        view.setFocusable(true);
        view.setClickable(true);
        view.setTag(tag);
        view.setOnClickListener(v -> action.run());
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            view.setDefaultFocusHighlightEnabled(false);
        }
        return view;
    }

    private View button(String text, String tag, Runnable action) {
        TextView button = pressable(text, 28, 43, 0x24FFFFFF, tag, action);
        button.setGravity(Gravity.CENTER);
        button.setPadding(px(48), 0, px(48), 0);
        LinearLayout.LayoutParams place = new LinearLayout.LayoutParams(-2, px(86));
        place.rightMargin = px(24);
        buttons.addView(button, place);
        return button;
    }

    private static CharSequence twoLines(String first, String second, float share) {
        if (second.isEmpty()) {
            return first;
        }
        SpannableString text = new SpannableString(first + "\n" + second);
        text.setSpan(new RelativeSizeSpan(share), first.length(), text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return text;
    }

    private View choice(String name, String detail, String tag, Runnable action) {
        TextView choice = pressable(twoLines(name, detail, 0.66f), 31, 26, 0x17FFFFFF, tag, action);
        choice.setPadding(px(36), px(18), px(36), px(18));
        return choice;
    }

    private View card(String name, String detail, String tag, Runnable action) {
        TextView card = pressable(twoLines(name, "\n" + detail, 0.64f), 36, 26, 0x17FFFFFF, tag, action);
        card.setPadding(px(36), px(32), px(36), px(32));
        return card;
    }

    private View line(String text, String tag, Runnable action) {
        TextView line = pressable(text, 22, 16, 0x12FFFFFF, tag, action);
        line.setPadding(px(22), px(14), px(22), px(14));
        return line;
    }

    private LinearLayout.LayoutParams side(int index, int height) {
        LinearLayout.LayoutParams place = new LinearLayout.LayoutParams(0, height < 0 ? -1 : height, 1);
        place.leftMargin = index == 0 ? 0 : px(30);
        return place;
    }

    private LinearLayout.LayoutParams below(int space) {
        LinearLayout.LayoutParams place = new LinearLayout.LayoutParams(-1, -2);
        place.topMargin = px(space);
        return place;
    }

    private GradientDrawable shape(int colour, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(colour);
        shape.setCornerRadius(px(radius));
        return shape;
    }

    private int px(int value) {
        return Math.round(value * unit);
    }
}
