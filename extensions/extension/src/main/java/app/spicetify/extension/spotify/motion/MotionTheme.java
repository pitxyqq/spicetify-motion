package app.spicetify.extension.spotify.motion;

import android.graphics.Path;
import app.spicetify.extension.spotify.theme.ThemeException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.json.JSONTokener;

/**
 * A theme's {@code android.json}: its emblem, backdrop and effects. It is data from a stranger's
 * repository, so every value is checked here, and nothing in it is ever run. The README describes
 * the format.
 */
public final class MotionTheme {
    /** The file's name, beside the theme's color.ini. */
    public static final String FILE = "android.json";
    static final int VERSION = 1;
    private static final int MAX_CHARS = 64 * 1024;
    private static final int MAX_PATH = 20_000;
    private static final Pattern PNG = Pattern.compile("(?i)(?:[\\w.-]+/)*[\\w.-]+\\.png");
    private static final Pattern PICTURE = Pattern.compile("(?i)(?:[\\w.-]+/)*[\\w.-]+\\.(?:png|jpe?g)");
    /** Every effect a theme can name. Others, from a newer version, are skipped. */
    static final List<String> EFFECTS = Collections.unmodifiableList(Arrays.asList(
            "pulse", "lines", "flare", "nudge", "flash", "shockwave", "glow", "camera", "bars", "sweep"));

    /** How the emblem moves. */
    enum Movement { SPIN, SWING, FLOAT, BREATHE, STILL }

    /** Empty when the theme leaves it to the Marketplace's title. */
    final String name;

    /** The emblem's outline in {@link #box}'s units, or null. */
    final Path path;
    final float[] box;
    /** The emblem's PNG, beside android.json, or null. */
    public final String image;
    final boolean fill;
    final float width;
    final boolean glow;
    final boolean orbits;
    final float size;
    final float opacity;
    final Movement movement;
    final float seconds;

    final boolean artwork;
    /** A still picture under everything, beside android.json, or null. */
    public final String backdrop;
    final boolean grain;
    final boolean vignette;
    final boolean lines;

    final Set<String> hit;
    final Set<String> big;
    final Set<String> drop;
    final Set<String> song;
    /** The opening titles' word; empty for no titles. */
    final String intro;

    private MotionTheme(JSONObject root) {
        name = text(root, "name", "name", 40);

        JSONObject emblem = object(root, "emblem");
        String data = text(emblem, "path", "emblem.path", MAX_PATH + 1);
        if (data.length() > MAX_PATH) throw new ThemeException("emblem.path is over 20,000 characters.");
        image = file(emblem, "image", "emblem.image", PNG, "a PNG");
        if (!data.isEmpty() && image != null) throw new ThemeException("The emblem has both a path and an image. Use one.");
        if (value(root, "emblem") != null && data.isEmpty() && image == null) {
            throw new ThemeException("The emblem needs a path or an image.");
        }
        path = data.isEmpty() ? null : SvgPath.parse(data);
        box = box(emblem);
        float span = Math.max(box[2], box[3]);
        fill = "fill".equals(text(emblem, "style", "emblem.style", 20));
        width = number(emblem, "width", "emblem.width", span * .002f, span * .5f, span * .03f);
        glow = flag(emblem, "glow", "emblem.glow", true);
        orbits = flag(emblem, "orbits", "emblem.orbits", false);
        size = number(emblem, "size", "emblem.size", .2f, 1.5f, 1);
        opacity = number(emblem, "opacity", "emblem.opacity", .1f, 1, .5f);
        movement = movement(text(emblem, "motion", "emblem.motion", 20));
        // A full turn is slow. The other movements go back and forth, and would hardly show at that pace.
        seconds = number(emblem, "seconds", "emblem.seconds", 2, 300, movement == Movement.SPIN ? 54 : 8);

        JSONObject behind = object(root, "backdrop");
        artwork = flag(behind, "artwork", "backdrop.artwork", true);
        backdrop = file(behind, "image", "backdrop.image", PICTURE, "a PNG or JPEG");
        grain = flag(behind, "grain", "backdrop.grain", false);
        vignette = flag(behind, "vignette", "backdrop.vignette", false);
        lines = flag(behind, "lines", "backdrop.lines", false);

        JSONObject effects = object(root, "effects");
        hit = effects(effects, "hit", Collections.singleton("pulse"));
        big = effects(effects, "big", Collections.emptySet());
        drop = effects(effects, "drop", Collections.emptySet());
        song = effects(effects, "song", Collections.emptySet());
        intro = text(object(root, "intro"), "text", "intro.text", 16);
    }

    /** Reads an android.json. Throws ThemeException, with words for the user, when it can't be used. */
    public static MotionTheme parse(String json) {
        return new MotionTheme(root(json));
    }

    /** The same file with {@code title} as its name, when it has none of its own. */
    static String named(String json, String title) {
        JSONObject root = root(json);
        try {
            if (text(root, "name", "name", 40).isEmpty()) root.put("name", title);
        } catch (JSONException impossible) {
            throw new IllegalStateException(impossible);
        }
        return root.toString();
    }

    private static JSONObject root(String json) {
        if (json.length() > MAX_CHARS) throw new ThemeException("android.json is over 64 KB.");
        Object value;
        try {
            value = new JSONTokener(json.startsWith("\uFEFF") ? json.substring(1) : json).nextValue();
        } catch (JSONException | StackOverflowError e) {
            throw new ThemeException("android.json isn't valid JSON.");
        }
        if (!(value instanceof JSONObject)) throw new ThemeException("android.json isn't a JSON object.");
        JSONObject root = (JSONObject) value;
        Object version = root.opt("version");
        if (!(version instanceof Number) || !(((Number) version).doubleValue() >= 1)) {
            throw new ThemeException("android.json has no version. It should start with \"version\": 1.");
        }
        if (((Number) version).doubleValue() >= VERSION + 1) {
            throw new ThemeException("Its animations need a newer version of Spicetify Motion.");
        }
        return root;
    }

    /** Whether the theme has an emblem of its own. */
    boolean hasEmblem() {
        return path != null || image != null;
    }

    /** Whether the theme uses an effect anywhere. */
    boolean uses(String effect) {
        return hit.contains(effect) || big.contains(effect) || drop.contains(effect) || song.contains(effect);
    }

    /** Every effect the theme uses, in {@link #EFFECTS} order. */
    List<String> used() {
        List<String> used = new ArrayList<>();
        for (String effect : EFFECTS) if (uses(effect)) used.add(effect);
        return used;
    }

    // ---- Values ----

    private static Object value(JSONObject from, String key) {
        Object value = from.opt(key);
        return value == JSONObject.NULL ? null : value;
    }

    private static JSONObject object(JSONObject from, String key) {
        Object value = value(from, key);
        if (value == null) return new JSONObject();
        if (!(value instanceof JSONObject)) throw new ThemeException(key + " should be an object, in { }.");
        return (JSONObject) value;
    }

    private static String text(JSONObject from, String key, String label, int max) {
        Object value = value(from, key);
        if (value == null) return "";
        if (!(value instanceof String)) throw new ThemeException(label + " should be text.");
        String text = ((String) value).trim();
        if (text.length() <= max) return text;
        return text.substring(0, Character.isHighSurrogate(text.charAt(max - 1)) ? max - 1 : max);
    }

    private static boolean flag(JSONObject from, String key, String label, boolean fallback) {
        Object value = value(from, key);
        if (value == null) return fallback;
        if (!(value instanceof Boolean)) throw new ThemeException(label + " should be true or false.");
        return (Boolean) value;
    }

    /** A number, held within its range. */
    private static float number(JSONObject from, String key, String label, float low, float high, float fallback) {
        Object value = value(from, key);
        if (value == null) return fallback;
        float number = value instanceof Number ? ((Number) value).floatValue() : Float.NaN;
        if (Float.isNaN(number)) throw new ThemeException(label + " should be a number.");
        return Math.max(low, Math.min(high, number));
    }

    private static float[] box(JSONObject emblem) {
        Object value = value(emblem, "box");
        if (value == null) return new float[] {0, 0, 100, 100};
        float[] box = new float[4];
        boolean valid = value instanceof JSONArray && ((JSONArray) value).length() == 4;
        for (int i = 0; valid && i < 4; i++) {
            Object side = ((JSONArray) value).opt(i);
            valid = side instanceof Number && Math.abs(((Number) side).floatValue()) <= 1e6f;
            if (valid) box[i] = ((Number) side).floatValue();
        }
        if (!valid || box[2] < .001f || box[3] < .001f) {
            throw new ThemeException("emblem.box should be [x, y, width, height].");
        }
        return box;
    }

    /** A file beside or below android.json. An address, or a way out of the folder, is refused. */
    private static String file(JSONObject from, String key, String label, Pattern kind, String words) {
        String name = text(from, key, label, 200);
        if (name.startsWith("./")) name = name.substring(2);
        if (name.isEmpty()) return null;
        boolean inside = kind.matcher(name).matches();
        for (String part : name.split("/")) inside &= !part.equals("..") && !part.equals(".");
        if (!inside) {
            throw new ThemeException(label + " should name " + words + " beside android.json, without spaces, not an address.");
        }
        return name;
    }

    private static Movement movement(String name) {
        for (Movement movement : Movement.values()) {
            if (movement.name().toLowerCase(Locale.ROOT).equals(name)) return movement;
        }
        return Movement.SPIN;
    }

    private static Set<String> effects(JSONObject from, String key, Set<String> fallback) {
        Object value = value(from, key);
        if (value == null) return fallback;
        if (!(value instanceof JSONArray)) throw new ThemeException("effects." + key + " should be a list, in [ ].");
        Set<String> effects = new LinkedHashSet<>();
        for (int i = 0; i < ((JSONArray) value).length(); i++) {
            Object effect = ((JSONArray) value).opt(i);
            if (effect instanceof String && EFFECTS.contains(effect)) effects.add((String) effect);
        }
        return Collections.unmodifiableSet(effects);
    }
}
