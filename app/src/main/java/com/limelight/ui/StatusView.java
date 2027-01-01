package com.limelight.ui;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.wifi.WifiManager;
import android.os.BatteryManager;
import android.provider.Settings;
import android.util.AttributeSet;
import android.view.View;

/**
 * The network, or the battery when tagged "battery", since Android's own bar is hidden.
 * A tap on the network opens its settings.
 */
public final class StatusView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float dp;
    private final boolean power;
    private int wifi = -1;      // 0 to 3, -1 without Wi-Fi
    private int battery = -1;   // percent, -1 without a battery
    private boolean charging;
    private boolean cable;
    private final Runnable refresh = this::read;

    public StatusView(Context context, AttributeSet attributes) {
        super(context, attributes);
        dp = getResources().getDisplayMetrics().density;
        power = "battery".equals(getTag());
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            // Android's own highlight is a square over the rounded one
            setDefaultFocusHighlightEnabled(false);
        }
        if (power) {
            return;
        }
        setFocusable(true);
        // The same white round as its neighbours once chosen
        setBackgroundResource(com.limelight.R.drawable.pill_flat);
        setOnClickListener(v -> {
            try {
                context.startActivity(new Intent(cable ? Settings.ACTION_WIRELESS_SETTINGS
                        : Settings.ACTION_WIFI_SETTINGS));
            } catch (android.content.ActivityNotFoundException ignored) {
                // No such screen on this device
            }
        });
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        read();
    }

    @Override
    protected void onDetachedFromWindow() {
        removeCallbacks(refresh);
        super.onDetachedFromWindow();
    }

    private void read() {
        removeCallbacks(refresh);
        int before = state();

        Intent state = getContext().registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        battery = -1;
        if (state != null && state.getBooleanExtra(BatteryManager.EXTRA_PRESENT, false)) {
            int level = state.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            int scale = state.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
            battery = level < 0 || scale <= 0 ? -1 : level * 100 / scale;
            charging = state.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
        }

        wifi = -1;
        cable = false;
        ConnectivityManager network = (ConnectivityManager) getContext().getSystemService(Context.CONNECTIVITY_SERVICE);
        for (Network each : network.getAllNetworks()) {
            NetworkCapabilities can = network.getNetworkCapabilities(each);
            if (can == null || can.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
                continue;
            }
            // The cable wins: that is the way the stream goes
            if (can.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) {
                cable = true;
            } else if (can.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                WifiManager manager = (WifiManager) getContext().getApplicationContext()
                        .getSystemService(Context.WIFI_SERVICE);
                wifi = WifiManager.calculateSignalLevel(manager.getConnectionInfo().getRssi(), 4);
            }
        }

        if (power) {
            setVisibility(battery < 0 ? GONE : VISIBLE);
        }
        if (before != state()) {
            requestLayout();
            invalidate();
        }
        postDelayed(refresh, 5000);
    }

    private int state() {
        return (cable ? 100000 : 0) + wifi * 1000 + battery * 2 + (charging ? 1 : 0);
    }

    /** White, and dark on the white of the chosen pill. */
    private int ink() {
        return isFocused() ? 0xFF0B0A10 : 0xFFFFFFFF;
    }

    /** An RJ45 plug: the body, its pins, the clip and the cable. */
    private void plug(Canvas canvas, float x, float middle) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(1.6f * dp);
        paint.setColor(ink());
        canvas.drawRoundRect(x - 8 * dp, middle - 8 * dp, x + 8 * dp, middle + 3 * dp, 2 * dp, 2 * dp, paint);
        for (int pin = -2; pin <= 2; pin++) {
            canvas.drawLine(x + pin * 2.7f * dp, middle - 8 * dp, x + pin * 2.7f * dp, middle - 4 * dp, paint);
        }
        canvas.drawRect(x - 4 * dp, middle + 3 * dp, x + 4 * dp, middle + 6 * dp, paint);
        canvas.drawLine(x, middle + 6 * dp, x, middle + 10 * dp, paint);
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        float width = 46;
        if (power) {
            paint.setTextSize(13 * dp);
            width = 12 + (charging ? 13 : 0) + 25 + 6 + paint.measureText(Math.max(0, battery) + " %") / dp + 12;
        }
        setMeasuredDimension((int) (width * dp), MeasureSpec.getSize(heightSpec) > 0
                ? MeasureSpec.getSize(heightSpec) : (int) (40 * dp));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float middle = getHeight() / 2f;
        if (power) {
            if (battery >= 0) {
                battery(canvas, middle);
            }
        } else if (cable) {
            plug(canvas, 23 * dp, middle);
        } else {
            signal(canvas, 23 * dp, middle);
        }
    }

    /** A dot and three arcs, the missing strength left dim. */
    private void signal(Canvas canvas, float x, float middle) {
        float bottom = middle + 7 * dp;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(wifi >= 0 ? ink() : ink() & 0x50FFFFFF);
        canvas.drawCircle(x, bottom - 2 * dp, 2 * dp, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(2.4f * dp);
        for (int arc = 1; arc <= 3; arc++) {
            float radius = (2 + arc * 4) * dp;
            paint.setColor(wifi >= arc ? ink() : ink() & 0x50FFFFFF);
            canvas.drawArc(x - radius, bottom - 2 * dp - radius, x + radius, bottom - 2 * dp + radius,
                    -135, 90, false, paint);
        }
    }

    private void battery(Canvas canvas, float middle) {
        float left = 12 * dp;
        if (charging) {
            android.graphics.Path bolt = new android.graphics.Path();
            bolt.moveTo(left + 6 * dp, middle - 8 * dp);
            bolt.lineTo(left, middle + 1 * dp);
            bolt.lineTo(left + 4 * dp, middle + 1 * dp);
            bolt.lineTo(left + 3 * dp, middle + 8 * dp);
            bolt.lineTo(left + 9 * dp, middle - 1 * dp);
            bolt.lineTo(left + 5 * dp, middle - 1 * dp);
            bolt.close();
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xFFFACC15);
            canvas.drawPath(bolt, paint);
            left += 13 * dp;
        }
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.5f * dp);
        paint.setColor(0xFFFFFFFF);
        canvas.drawRoundRect(left, middle - 6 * dp, left + 22 * dp, middle + 6 * dp, 3 * dp, 3 * dp, paint);
        paint.setStyle(Paint.Style.FILL);
        canvas.drawRect(left + 23 * dp, middle - 2.5f * dp, left + 25 * dp, middle + 2.5f * dp, paint);
        paint.setColor(charging ? 0xFF4ADE80 : battery <= 15 ? 0xFFF87171 : 0xFFFFFFFF);
        canvas.drawRect(left + 2.5f * dp, middle - 3.5f * dp,
                left + 2.5f * dp + 17 * dp * battery / 100f, middle + 3.5f * dp, paint);
        paint.setColor(0xFFFFFFFF);
        paint.setTextSize(13 * dp);
        canvas.drawText(battery + " %", left + 31 * dp, middle - (paint.ascent() + paint.descent()) / 2, paint);
    }
}
