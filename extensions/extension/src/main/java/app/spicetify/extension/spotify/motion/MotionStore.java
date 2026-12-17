package app.spicetify.extension.spotify.motion;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** Keeps the chosen theme's android.json and emblem in Spotify's private storage, for each start to read. */
public final class MotionStore {
    private static final String FOLDER = "spicetify_motion";
    private static final String EMBLEM = "emblem.png";
    /** The largest emblem a theme may have. */
    public static final int MAX_EMBLEM_BYTES = 2 * 1024 * 1024;
    private static final int EMBLEM_PX = 1024;

    /** A downloaded theme's animations, checked and ready to save. */
    public static final class Pack {
        final String json;
        final byte[] emblem;

        private Pack(String json, byte[] emblem) {
            this.json = json;
            this.emblem = emblem;
        }
    }

    private MotionStore() {}

    /**
     * Checks a theme's android.json with its emblem's PNG, or null when it names none, and makes the PNG no
     * larger than it's ever drawn. It decodes the image, so call it off the main thread. Throws IOException
     * when the PNG can't be used.
     */
    public static Pack pack(String json, String title, byte[] emblem) throws IOException {
        MotionTheme.parse(json);
        return new Pack(MotionTheme.named(json, title), emblem == null ? null : fit(emblem));
    }

    private static byte[] fit(byte[] png) throws IOException {
        if (png.length > MAX_EMBLEM_BYTES) throw new IOException("The emblem is over 2 MB.");
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(png, 0, png.length, options);
        int longest = Math.max(options.outWidth, options.outHeight);
        if (options.outWidth <= 0 || options.outHeight <= 0) throw new IOException("The emblem isn't an image Android can read.");
        if (longest <= EMBLEM_PX) return png;
        options.inJustDecodeBounds = false;
        options.inSampleSize = 1;
        while (longest / (options.inSampleSize * 2) >= EMBLEM_PX) options.inSampleSize *= 2;
        Bitmap decoded = BitmapFactory.decodeByteArray(png, 0, png.length, options);
        if (decoded == null) throw new IOException("The emblem isn't an image Android can read.");
        float scale = EMBLEM_PX / (float) Math.max(decoded.getWidth(), decoded.getHeight());
        Bitmap small = Bitmap.createScaledBitmap(decoded, Math.max(1, Math.round(decoded.getWidth() * scale)),
                Math.max(1, Math.round(decoded.getHeight() * scale)), true);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        small.compress(Bitmap.CompressFormat.PNG, 100, out);
        return out.toByteArray();
    }

    /** Whether the theme in use is animated. */
    public static boolean exists(Context context) {
        return new File(folder(context), MotionTheme.FILE).exists();
    }

    /** Whether animations should show behind Spotify's pages, so the pages should turn see-through. */
    public static boolean behindPages(Context context) {
        return MotionSettings.behind(context);
    }

    static MotionTheme load(Context context) throws IOException {
        return MotionTheme.parse(new String(read(new File(folder(context), MotionTheme.FILE)), StandardCharsets.UTF_8));
    }

    /** The emblem's picture, or null when there's none. */
    static Bitmap emblem(Context context) {
        File file = new File(folder(context), EMBLEM);
        return file.exists() ? BitmapFactory.decodeFile(file.getPath()) : null;
    }

    /** Writes the animations beside the saved ones, for {@link #replace} to put in place once the colors have loaded. */
    public static File stage(Context context, Pack pack) throws IOException {
        File staged = new File(context.getFilesDir(), FOLDER + ".tmp");
        delete(staged);
        if (!staged.mkdirs()) throw new IOException("Could not make " + staged);
        write(new File(staged, MotionTheme.FILE), pack.json.getBytes(StandardCharsets.UTF_8));
        if (pack.emblem != null) write(new File(staged, EMBLEM), pack.emblem);
        return staged;
    }

    /** Puts staged animations in place of the saved ones, or deletes the saved ones when there are none. */
    public static void replace(Context context, File staged) throws IOException {
        File folder = folder(context);
        delete(folder);
        MotionSettings.forgetTheme(context);
        if (staged != null && !staged.renameTo(folder)) throw new IOException("Could not replace " + folder);
    }

    public static void delete(File folder) {
        File[] files = folder.listFiles();
        if (files != null) for (File file : files) file.delete();
        folder.delete();
    }

    private static File folder(Context context) {
        return new File(context.getFilesDir(), FOLDER);
    }

    private static byte[] read(File file) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (FileInputStream in = new FileInputStream(file)) {
            byte[] buffer = new byte[8192];
            for (int read; (read = in.read(buffer)) > 0; ) out.write(buffer, 0, read);
        }
        return out.toByteArray();
    }

    private static void write(File file, byte[] bytes) throws IOException {
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(bytes);
        }
    }
}
