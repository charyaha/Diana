package com.limelight.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;

import com.limelight.nvstream.http.NvApp;
import com.limelight.nvstream.http.NvHTTP;
import com.limelight.utils.CacheHelper;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Behind the PCs, always very dim: a wall of the games' covers, or Diana's own landscape when
 * there is at most one game. The player may also choose the landscape, black or a picture.
 */
public final class DianaSky extends View {
    public static final String PREF = "diana_wallpaper";
    public static final String AUTO = "auto", LANDSCAPE = "diana", PLAIN = "plain", PICTURE = "picture";

    /** The chosen picture, copied into the app so that it stays readable. */
    public static File picture(Context context) {
        return new File(context.getFilesDir(), "wallpaper");
    }

    // Drawn on a 1920 x 1080 sheet, cropped to the screen
    private static final int WIDE = 1920, HIGH = 1080;
    // The wall of covers repeats from top to bottom: it slides down for ever, very slowly
    private static final int COLUMNS = 9, ROWS = 5, STEP_X = 268, STEP_Y = 393;
    private static final int PERIOD = ROWS * STEP_Y;
    private static final float PIXELS_PER_SECOND = 12;
    private static boolean moving;
    private final Matrix slide = new Matrix();
    // The wall is kept while the covers are the same
    private static Bitmap wall;
    private static String wallOf = "";

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Path moon = new Path();
    private final Path mountains = new Path();
    private final Shader sky = new LinearGradient(0, 0, 0, HIGH, 0xFFC2603F, 0xFF2A1850, Shader.TileMode.CLAMP);
    private final Shader shade = new LinearGradient(0, 0, WIDE, 0, 0xE60B0A10, 0x550B0A10, Shader.TileMode.CLAMP);

    public DianaSky(Context context, AttributeSet attributes) {
        super(context, attributes);

        moon.addCircle(1500, 350, 150, Path.Direction.CW);
        Path bite = new Path();
        bite.addCircle(1570, 290, 135, Path.Direction.CW);
        moon.op(bite, Path.Op.DIFFERENCE);

        mountains.moveTo(820, 1080);
        mountains.lineTo(1340, 520);
        mountains.lineTo(1520, 740);
        mountains.lineTo(1650, 600);
        mountains.lineTo(1920, 900);
        mountains.lineTo(1920, 1080);
        mountains.close();
    }

    @Override
    public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused) {
            build();
        }
    }

    private String choice() {
        return androidx.preference.PreferenceManager.getDefaultSharedPreferences(getContext())
                .getString(PREF, AUTO);
    }

    /** Draws again after another choice. */
    public void build() {
        Context context = getContext().getApplicationContext();
        String choice = choice();
        new Thread(() -> {
            List<File> covers = new ArrayList<>();
            File[] computers = CacheHelper.openPath(false, context.getCacheDir(), "boxart").listFiles();
            if (computers != null) {
                for (File computer : computers) {
                    File[] files = computer.listFiles();
                    if (files != null) {
                        Arrays.sort(files);
                        java.util.Set<String> games = games(context, computer.getName());
                        for (File file : files) {
                            if (games.contains(file.getName())) {
                                covers.add(file);
                            }
                        }
                    }
                }
            }
            // A wall needs at least two games
            if (covers.size() < 2 || !AUTO.equals(choice)) {
                covers.clear();
            }
            File picture = picture(context);
            boolean own = PICTURE.equals(choice) && picture.isFile();
            StringBuilder key = new StringBuilder();
            for (File cover : covers) {
                key.append(cover.getPath()).append(cover.length()).append(';');
            }
            key.append(choice);
            if (own) {
                key.append(picture.length()).append(picture.lastModified());
            }
            synchronized (DianaSky.class) {
                if (!key.toString().equals(wallOf)) {
                    Bitmap drawn = own ? paintPicture(picture)
                            : PLAIN.equals(choice) ? plain() : paintWall(covers);
                    moving = !own && !PLAIN.equals(choice) && drawn != null;
                    wall = drawn;
                    wallOf = key.toString();
                }
            }
            postInvalidate();
        }).start();
    }

    private static Bitmap plain() {
        Bitmap sheet = Bitmap.createBitmap(16, 9, Bitmap.Config.RGB_565);
        sheet.eraseColor(0xFF1A1622);
        return sheet;
    }

    /** The player's picture, filling the sheet. */
    private static Bitmap paintPicture(File file) {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(file.getAbsolutePath(), options);
        options.inJustDecodeBounds = false;
        options.inSampleSize = Math.max(1, Math.min(options.outWidth / WIDE, options.outHeight / HIGH));
        Bitmap picture = BitmapFactory.decodeFile(file.getAbsolutePath(), options);
        if (picture == null) {
            return null;
        }
        Bitmap sheet = Bitmap.createBitmap(WIDE, HIGH, Bitmap.Config.RGB_565);
        float scale = Math.max(WIDE / (float) picture.getWidth(), HIGH / (float) picture.getHeight());
        float left = (WIDE - picture.getWidth() * scale) / 2;
        float top = (HIGH - picture.getHeight() * scale) / 2;
        new Canvas(sheet).drawBitmap(picture, null,
                new RectF(left, top, WIDE - left, HIGH - top),
                new Paint(Paint.FILTER_BITMAP_FLAG));
        picture.recycle();
        return sheet;
    }

    /** The cover files of the games, the other entries of the list left out. */
    private static java.util.Set<String> games(Context context, String computer) {
        java.util.Set<String> names = new java.util.HashSet<>();
        try {
            String raw = CacheHelper.readInputStreamToString(
                    CacheHelper.openCacheFileForInput(context.getCacheDir(), "applist", computer));
            for (NvApp app : com.limelight.utils.AppKind.real(
                    NvHTTP.getAppListByReader(new java.io.StringReader(raw)))) {
                if (!com.limelight.utils.AppKind.isOther(context, computer,
                        app.getAppUUID(), app.getAppName())) {
                    names.add(app.getAppId() + ".png");
                }
            }
        } catch (java.io.IOException | org.xmlpull.v1.XmlPullParserException ignored) {
            // No list yet
        }
        return names;
    }

    /** Columns of whole covers, every other one shifted, that join up from bottom to top. */
    private static Bitmap paintWall(List<File> files) {
        int cells = COLUMNS * ROWS;
        int count = Math.min(files.size(), cells);
        if (count == 0) {
            return null;
        }
        Bitmap sheet = Bitmap.createBitmap(COLUMNS * STEP_X, PERIOD, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(sheet);
        canvas.drawColor(0xFF0B0A10);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        Matrix fit = new Matrix();
        boolean drawn = false;
        // One cover in memory at a time, read at its full size
        for (int i = 0; i < count; i++) {
            Bitmap cover = BitmapFactory.decodeFile(files.get(i).getAbsolutePath());
            if (cover == null) {
                continue;
            }
            cover.setHasMipMap(true);
            drawn = true;
            float scale = Math.max(250f / cover.getWidth(), 375f / cover.getHeight());
            for (int column = 0; column < COLUMNS; column++) {
                for (int row = 0; row < ROWS; row++) {
                    if ((column * ROWS + row * 3) % count != i) {
                        continue;
                    }
                    float left = column * STEP_X;
                    float top = row * STEP_Y - (column % 2) * 190;
                    // What leaves by one end comes back by the other
                    for (float y = top; y < PERIOD + STEP_Y; y += PERIOD) {
                        if (y + 375 <= 0 || y >= PERIOD) {
                            continue;
                        }
                        BitmapShader fill = new BitmapShader(cover, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                        fit.setScale(scale, scale);
                        fit.postTranslate(left, y);
                        fill.setLocalMatrix(fit);
                        paint.setShader(fill);
                        canvas.drawRoundRect(new RectF(left, y, left + 250, y + 375), 18, 18, paint);
                    }
                }
            }
            cover.recycle();
        }
        return drawn ? sheet : null;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float scale = Math.max(getWidth() / (float) WIDE, getHeight() / (float) HIGH);
        canvas.save();
        // The right and the bottom stay: that is where the moon and the mountains are
        canvas.translate(getWidth() - WIDE * scale, getHeight() - HIGH * scale);
        canvas.scale(scale, scale);

        Bitmap covers = wall;
        if (covers != null && moving) {
            float offset = (android.os.SystemClock.uptimeMillis() * PIXELS_PER_SECOND / 1000f) % PERIOD;
            BitmapShader tile = new BitmapShader(covers, Shader.TileMode.CLAMP, Shader.TileMode.REPEAT);
            slide.setTranslate((WIDE - covers.getWidth()) / 2f, offset);
            tile.setLocalMatrix(slide);
            paint.setColor(0xFF000000);
            paint.setShader(tile);
            canvas.save();
            canvas.rotate(-8, WIDE / 2f, HIGH / 2f);
            canvas.drawRect(-240, -400, WIDE + 240, HIGH + 400, paint);
            canvas.restore();
            paint.setShader(null);
            // Only asked again while it is on screen
            postInvalidateDelayed(33);
        } else if (covers != null) {
            paint.setShader(null);
            paint.setColor(0xFF000000);
            canvas.drawBitmap(covers, null, new RectF(0, 0, WIDE, HIGH), paint);
        } else {
            landscape(canvas);
        }
        canvas.drawColor(0x730B0A10);
        paint.setColor(0xFF000000);
        paint.setShader(shade);
        canvas.drawRect(0, 0, WIDE, HIGH, paint);
        paint.setShader(null);
        canvas.restore();
    }

    private void landscape(Canvas canvas) {
        paint.setShader(sky);
        canvas.drawRect(0, 0, WIDE, HIGH, paint);
        paint.setShader(null);
        paint.setColor(0xFFFFF0C0);
        canvas.drawPath(moon, paint);
        paint.setColor(0xFFFFFFFF);
        canvas.drawCircle(1180, 200, 12, paint);
        canvas.drawCircle(1300, 120, 8, paint);
        canvas.drawCircle(1760, 560, 10, paint);
        paint.setColor(0xFF1B1136);
        canvas.drawPath(mountains, paint);
    }
}
