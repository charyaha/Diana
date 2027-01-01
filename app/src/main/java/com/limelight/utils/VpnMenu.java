package com.limelight.utils;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.text.InputType;
import android.widget.EditText;
import android.widget.Toast;

import com.limelight.PcView;
import com.limelight.R;
import com.limelight.computers.ComputerDatabaseManager;
import com.limelight.computers.ComputerManagerService;
import com.limelight.nvstream.http.ComputerDetails;
import com.limelight.nvstream.http.NvHTTP;

import java.util.ArrayList;
import java.util.List;

/** The VPN of one PC, chosen from that PC's menu: none, a WireGuard file or Tailscale. */
public final class VpnMenu {
    public static final int FILE_REQUEST = 4303, CONSENT_REQUEST = 4304;

    // The PC waiting for the file being picked
    private static String waiting;

    public static void show(Activity activity, String uuid, String pcName) {
        List<String> files = new ArrayList<>(Vpn.names(activity));
        files.remove(Vpn.TAILSCALE);
        // Only what is really set up: Tailscale appears once this PC has its address
        List<String> set = new ArrayList<>(files);
        if (StreamMode.tailscaleAddress(activity, uuid) != null) {
            set.add(Vpn.TAILSCALE);
        }

        List<String> lines = new ArrayList<>();
        lines.add(activity.getString(R.string.vpn_none));
        lines.addAll(set);
        lines.add("+  " + activity.getString(R.string.pcvpn_add));

        String current = StreamMode.vpnNameFor(activity, uuid);
        int checked = current == null ? 0 : lines.indexOf(current);
        AlertDialog.Builder dialog = new AlertDialog.Builder(activity)
                .setTitle(activity.getString(R.string.title_pc_vpn) + " · " + pcName)
                .setSingleChoiceItems(lines.toArray(new String[0]), checked, (d, which) -> {
                    d.dismiss();
                    if (which == 0) {
                        StreamMode.setVpnNameFor(activity, uuid, "");
                    } else if (which == lines.size() - 1) {
                        add(activity, uuid);
                    } else {
                        StreamMode.setVpnNameFor(activity, uuid, lines.get(which));
                        if (!Vpn.TAILSCALE.equals(lines.get(which))) {
                            askConsent(activity);
                        }
                    }
                })
                .setNegativeButton(android.R.string.cancel, null);
        if (!set.isEmpty()) {
            dialog.setNeutralButton(R.string.vpn_delete, (d, w) -> delete(activity, uuid, set));
        }
        com.limelight.ui.Keys.on(dialog.show());
    }

    private static void add(Activity activity, String uuid) {
        String[] kinds = {activity.getString(R.string.vpn_add_wireguard),
                activity.getString(R.string.vpn_add_tailscale)};
        com.limelight.ui.Keys.on(new AlertDialog.Builder(activity)
                .setTitle(R.string.pcvpn_add)
                .setItems(kinds, (d, which) -> {
                    if (which == 0) {
                        pickFile(activity, uuid);
                    } else if (!Vpn.tailscaleInstalled(activity)) {
                        message(activity, activity.getString(R.string.tailscale_missing));
                    } else {
                        askAddress(activity, uuid);
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show());
    }

    private static void askAddress(Activity activity, String uuid) {
        EditText field = new EditText(activity);
        field.setSingleLine(true);
        field.setHint("100.64.0.1");
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        com.limelight.ui.Keys.on(new AlertDialog.Builder(activity)
                .setTitle(R.string.setup_tailscale_title)
                .setMessage(R.string.setup_tailscale_where)
                .setView(field)
                .setPositiveButton(android.R.string.ok,
                        (d, w) -> useTailscale(activity, uuid, field.getText().toString().trim()))
                .setNegativeButton(android.R.string.cancel, null)
                .show());
    }

    /** Keeps the address with the PC, without trying it: at home Tailscale is off. */
    private static void useTailscale(Activity activity, String uuid, String typed) {
        ComputerManagerService.ComputerManagerBinder binder =
                activity instanceof PcView ? ((PcView) activity).binder() : null;
        ComputerDetails computer = binder == null ? null : binder.getComputer(uuid);
        if (computer == null || !typed.matches("[A-Za-z0-9][A-Za-z0-9.-]*")) {
            message(activity, activity.getString(R.string.setup_bad_address));
            return;
        }
        try {
            Vpn.addTailscale(activity);
        } catch (java.io.IOException e) {
            message(activity, e.getMessage());
            return;
        }
        computer.manualAddress = new ComputerDetails.AddressTuple(typed, NvHTTP.DEFAULT_HTTP_PORT);
        ComputerDatabaseManager database = new ComputerDatabaseManager(activity);
        database.updateComputer(computer);
        database.close();
        StreamMode.setTailscaleAddress(activity, uuid, typed);
        StreamMode.setVpnNameFor(activity, uuid, Vpn.TAILSCALE);
        message(activity, activity.getString(R.string.tailscale_ready));
    }

    private static void message(Activity activity, String text) {
        com.limelight.ui.Keys.on(new AlertDialog.Builder(activity)
                .setTitle(Vpn.TAILSCALE)
                .setMessage(text)
                .setPositiveButton(android.R.string.ok, null)
                .show());
    }

    private static void delete(Activity activity, String uuid, List<String> set) {
        com.limelight.ui.Keys.on(new AlertDialog.Builder(activity)
                .setTitle(R.string.vpn_delete)
                .setItems(set.toArray(new String[0]), (d, which) ->
                        com.limelight.ui.Keys.on(new AlertDialog.Builder(activity)
                                .setMessage(activity.getString(R.string.vpn_remove, set.get(which)))
                                .setPositiveButton(R.string.vpn_delete, (d2, w) -> {
                                    if (Vpn.TAILSCALE.equals(set.get(which))) {
                                        // Taken from this PC only
                                        StreamMode.setTailscaleAddress(activity, uuid, null);
                                    } else {
                                        Vpn.delete(activity, set.get(which));
                                    }
                                })
                                .setNegativeButton(android.R.string.cancel, null)
                                .show()))
                .show());
    }

    public static void pickFile(Activity activity, String uuid) {
        waiting = uuid;
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        try {
            activity.startActivityForResult(intent, FILE_REQUEST);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(activity, R.string.vpn_bad_file, Toast.LENGTH_LONG).show();
        }
    }

    /** The picked file: kept under its own name, and given to the PC that asked. */
    public static void imported(Activity activity, Uri uri) {
        String name = "VPN";
        try (Cursor cursor = activity.getContentResolver().query(uri,
                new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst() && cursor.getString(0) != null) {
                name = cursor.getString(0).replaceAll("(?i)\\.conf$", "").replace('/', ' ').trim();
            }
        } catch (RuntimeException ignored) {
            // No name given: the default one does
        }
        if (name.isEmpty()) {
            name = "VPN";
        } else if (name.equalsIgnoreCase(Vpn.TAILSCALE)) {
            name += " (WireGuard)";
        }
        try (java.io.InputStream in = activity.getContentResolver().openInputStream(uri)) {
            Vpn.save(activity, name, in);
        } catch (Exception e) {
            Toast.makeText(activity, R.string.vpn_bad_file, Toast.LENGTH_LONG).show();
            return;
        }
        if (waiting != null) {
            StreamMode.setVpnNameFor(activity, waiting, name);
        }
        askConsent(activity);
    }

    private static void askConsent(Activity activity) {
        Intent consent = Vpn.consent(activity);
        if (consent != null) {
            activity.startActivityForResult(consent, CONSENT_REQUEST);
        }
    }

    private VpnMenu() {}
}
