package com.limelight.utils;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.widget.Toast;

import com.limelight.R;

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

        List<String> lines = new ArrayList<>();
        lines.add(activity.getString(R.string.vpn_none));
        lines.addAll(files);
        lines.add(Vpn.TAILSCALE);
        lines.add("+  " + activity.getString(R.string.vpn_import));

        String current = StreamMode.vpnNameFor(activity, uuid);
        int checked = current == null ? 0 : lines.indexOf(current);
        AlertDialog.Builder dialog = new AlertDialog.Builder(activity)
                .setTitle(activity.getString(R.string.title_pc_vpn) + " · " + pcName)
                .setSingleChoiceItems(lines.toArray(new String[0]), checked, (d, which) -> {
                    d.dismiss();
                    if (which == 0) {
                        StreamMode.setVpnNameFor(activity, uuid, "");
                    } else if (which == lines.size() - 1) {
                        pickFile(activity, uuid);
                    } else if (Vpn.TAILSCALE.equals(lines.get(which))) {
                        useTailscale(activity, uuid);
                    } else {
                        StreamMode.setVpnNameFor(activity, uuid, lines.get(which));
                        askConsent(activity);
                    }
                })
                .setNegativeButton(android.R.string.cancel, null);
        if (!files.isEmpty()) {
            dialog.setNeutralButton(R.string.vpn_delete, (d, w) -> delete(activity, files));
        }
        dialog.show();
    }

    private static void useTailscale(Activity activity, String uuid) {
        try {
            Vpn.addTailscale(activity);
        } catch (java.io.IOException e) {
            Toast.makeText(activity, e.getMessage(), Toast.LENGTH_LONG).show();
            return;
        }
        StreamMode.setVpnNameFor(activity, uuid, Vpn.TAILSCALE);
        new AlertDialog.Builder(activity)
                .setTitle(Vpn.TAILSCALE)
                .setMessage(Vpn.tailscaleInstalled(activity)
                        ? R.string.tailscale_added : R.string.tailscale_missing)
                .setPositiveButton(android.R.string.ok, null)
                .show();
    }

    private static void delete(Activity activity, List<String> files) {
        new AlertDialog.Builder(activity)
                .setTitle(R.string.vpn_delete)
                .setItems(files.toArray(new String[0]), (d, which) ->
                        new AlertDialog.Builder(activity)
                                .setMessage(activity.getString(R.string.vpn_remove, files.get(which)))
                                .setPositiveButton(R.string.vpn_delete,
                                        (d2, w) -> Vpn.delete(activity, files.get(which)))
                                .setNegativeButton(android.R.string.cancel, null)
                                .show())
                .show();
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
