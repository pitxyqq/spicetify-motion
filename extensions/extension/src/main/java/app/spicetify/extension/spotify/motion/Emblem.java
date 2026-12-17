package app.spicetify.extension.spotify.motion;

import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.Log;
import android.view.View;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * The theme's emblem, from its path or its picture, on a grid of -100 to 100 whatever box it was drawn
 * in. A theme without one gets a circle where an effect or a button needs a shape.
 */
final class Emblem {
    /** How much of the grid a painted bitmap covers: the emblem, and room for its glow. */
    static final float SPAN = 260;
    /** Larger screens scale the bitmap up, which a glowing shape hardly shows. */
    private static final int MAX_PX = 1400;

    /** The glows are blurred in software, which is too slow for the thread that draws the screen. */
    private static final Executor PAINTER = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "spicetify-motion-emblem");
        thread.setDaemon(true);
        return thread;
    });

    /** The outline on the grid, or null when the emblem is a picture. */
    final Path path;
    private final Bitmap picture;
    private final boolean fill;
    private final boolean glow;
    private final boolean orbits;
    private final float width;
    /** Whether the theme brought an emblem, rather than getting the circle. */
    final boolean own;

    Emblem(MotionTheme theme, Bitmap picture) {
        this.picture = picture;
        glow = theme.glow;
        orbits = theme.orbits;
        own = theme.path != null || picture != null;
        if (theme.path != null) {
            float scale = 200 / Math.max(theme.box[2], theme.box[3]);
            Matrix grid = new Matrix();
            grid.setTranslate(-theme.box[0] - theme.box[2] / 2, -theme.box[1] - theme.box[3] / 2);
            grid.postScale(scale, scale);
            path = new Path();
            theme.path.transform(grid, path);
            fill = theme.fill;
            width = theme.width * scale;
        } else {
            fill = false;
            width = 6;
            path = picture == null ? new Path() : null;
            if (path != null) path.addCircle(0, 0, 80, Path.Direction.CW);
        }
    }

    /** Paints in the background, then hands the result over on the screen's thread. */
    static <T> void paint(View host, Supplier<T> painting, Consumer<T> done) {
        PAINTER.execute(() -> {
            try {
                T painted = painting.get();
                host.post(() -> done.accept(painted));
            } catch (RuntimeException | OutOfMemoryError e) {
                Log.w(Motion.TAG, "The emblem could not be painted", e);
            }
        });
    }

    static Paint stroke(int color, float width) {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setColor(color);
        paint.setStrokeWidth(width);
        return paint;
    }

    /** How big the emblem's bitmap stands on a screen of this size. */
    private static float standing(float width, float height) {
        return Math.min(width, height) * 1.04f * SPAN / 220;
    }

    /** The big emblem with its glow and orbit rings, painted once so that moving it is cheap. */
    Bitmap backdrop(int screenWidth, int screenHeight, Palette palette) {
        int size = Math.max(64, Math.min(Math.round(standing(screenWidth, screenHeight)), MAX_PX));
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        canvas.translate(size / 2f, size / 2f);
        float s = size / SPAN;
        float reach = 100;
        if (path == null) {
            drawPicture(canvas, s, palette);
        } else {
            RectF bounds = new RectF();
            path.computeBounds(bounds, true);
            reach = Math.max(Math.max(-bounds.left, bounds.right), Math.max(-bounds.top, bounds.bottom));
            Path shape = scaled(s);
            if (glow) {
                Paint halo = stroke(Palette.alpha(palette.accent, .75f), (width + 10) * s);
                halo.setMaskFilter(new BlurMaskFilter(11 * s, BlurMaskFilter.Blur.NORMAL));
                canvas.drawPath(shape, halo);
                canvas.drawPath(shape, stroke(Palette.alpha(palette.accent, .35f), (width + 10) * s));
            }
            Paint line = stroke(0xFFFFFFFF, width * s);
            if (fill) line.setStyle(Paint.Style.FILL);
            line.setShader(new LinearGradient(-70 * s, -80 * s, 70 * s, 80 * s,
                    new int[] {palette.hi, palette.bright, palette.accent}, new float[] {0, .45f, 1}, Shader.TileMode.CLAMP));
            canvas.drawPath(shape, line);
        }
        if (orbits) {
            float ring = Math.max(93, Math.min(120, reach * 1.1f));
            canvas.drawCircle(0, 0, ring * s, stroke(Palette.alpha(palette.bright, .35f), 1.2f * s));
            Paint dashes = stroke(Palette.alpha(palette.bright, .3f), .9f * s);
            dashes.setPathEffect(new DashPathEffect(new float[] {2 * s, 6 * s}, 0));
            canvas.drawCircle(0, 0, (ring + 6) * s, dashes);
        }
        return bitmap;
    }

    private Path scaled(float scale) {
        Matrix matrix = new Matrix();
        matrix.setScale(scale, scale);
        Path shape = new Path();
        path.transform(matrix, shape);
        return shape;
    }

    /** The picture's place, centered, when its longer side takes {@code side}. */
    private RectF fitted(float side) {
        float scale = side / Math.max(picture.getWidth(), picture.getHeight());
        float x = picture.getWidth() * scale / 2;
        float y = picture.getHeight() * scale / 2;
        return new RectF(-x, -y, x, y);
    }

    private void drawPicture(Canvas canvas, float s, Palette palette) {
        if (glow) drawHalo(canvas, s, 9, BlurMaskFilter.Blur.NORMAL, Palette.alpha(palette.accent, .75f));
        canvas.drawBitmap(picture, null, fitted(200 * s), new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG));
    }

    /** The picture's silhouette, blurred by {@code blur} grid units, in one color. */
    private void drawHalo(Canvas canvas, float s, float blur, BlurMaskFilter.Blur kind, int color) {
        RectF place = fitted(200 * s);
        Bitmap flat = Bitmap.createScaledBitmap(picture, Math.max(1, Math.round(place.width())),
                Math.max(1, Math.round(place.height())), true);
        Paint soft = new Paint(Paint.ANTI_ALIAS_FLAG);
        soft.setMaskFilter(new BlurMaskFilter(blur * s, kind));
        int[] offset = new int[2];
        Bitmap halo = flat.extractAlpha(soft, offset);
        Paint tint = new Paint(Paint.FILTER_BITMAP_FLAG);
        tint.setColor(color);
        canvas.drawBitmap(halo, place.left + offset[0], place.top + offset[1], tint);
    }

    /** The shockwave: a thin outline with a glow around it. */
    Bitmap ring(int screenWidth, int screenHeight, int color, int glowColor) {
        int size = Math.max(64, Math.round(Math.min(screenWidth, screenHeight) * .66f * SPAN / 220));
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        canvas.translate(size / 2f, size / 2f);
        float s = size / SPAN;
        if (path == null) {
            drawHalo(canvas, s, 9, BlurMaskFilter.Blur.OUTER, Palette.alpha(glowColor, .9f));
            drawHalo(canvas, s, 2.5f, BlurMaskFilter.Blur.OUTER, color);
            return bitmap;
        }
        Path shape = scaled(s);
        Paint halo = stroke(Palette.alpha(glowColor, .9f), 7 * s);
        halo.setMaskFilter(new BlurMaskFilter(6 * s, BlurMaskFilter.Blur.NORMAL));
        canvas.drawPath(shape, halo);
        canvas.drawPath(shape, stroke(color, 3 * s));
        return bitmap;
    }

    /** Draws the big emblem where it stands on a screen of this size. {@code lift} is a share of the shorter side. */
    static void draw(Canvas canvas, Bitmap emblem, Matrix matrix, Paint paint, float width, float height, float size,
            float angle, float lift) {
        float scale = standing(width, height) * size / emblem.getWidth();
        matrix.setTranslate(-emblem.getWidth() / 2f, -emblem.getHeight() / 2f);
        matrix.postRotate(angle);
        matrix.postScale(scale, scale);
        matrix.postTranslate(width / 2f, height * .47f + lift * Math.min(width, height));
        canvas.drawBitmap(emblem, matrix, paint);
    }

    /** The small emblem on a button, {@code radius} pixels around the canvas's origin. */
    void mark(Canvas canvas, float radius, int color, float line) {
        if (path == null) {
            canvas.drawBitmap(picture, null, fitted(radius * 2), new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG));
            return;
        }
        RectF bounds = new RectF();
        path.computeBounds(bounds, true);
        float scale = radius * 2 / Math.max(1, Math.max(bounds.width(), bounds.height()));
        canvas.save();
        canvas.scale(scale, scale);
        canvas.translate(-bounds.centerX(), -bounds.centerY());
        Paint paint = stroke(color, line / scale);
        if (fill) paint.setStyle(Paint.Style.FILL);
        canvas.drawPath(path, paint);
        canvas.restore();
    }

    /** The picture drawn on the grid, for the opening titles. */
    void drawPicture(Canvas canvas, float alpha) {
        Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
        paint.setAlpha(Math.round(Math.max(0, Math.min(1, alpha)) * 255));
        canvas.drawBitmap(picture, null, fitted(200), paint);
    }
}
