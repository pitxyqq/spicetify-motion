package app.spicetify.extension.spotify.motion;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.SharedPreferences;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * The effects page's choices, saved on this device. What is switched off stays off with every theme;
 * the emblem's size, opacity and pace start from each theme's own.
 */
final class MotionSettings {
    // What can be switched off, besides each of MotionTheme.EFFECTS.
    static final String CINEMA = "cinema";
    static final String BASS = "bass";
    static final String EMBLEM = "emblem";
    static final String MOVEMENT = "movement";
    static final String ARTWORK = "artwork";
    static final String GRAIN = "grain";
    static final String VIGNETTE = "vignette";
    static final String INTRO = "intro";
    static final String BUTTON = "button";
    private static final String FILE = "spicetify_motion";
    private static final String BEHIND = "behind";
    private static final String WELCOMED = "welcomed";

    private final MotionTheme theme;
    private final SharedPreferences preferences;
    private Set<String> off;
    boolean everyKick;
    float intensity;
    float strength;
    float cinemaTop;
    float strict;
    float opacity;
    float size;
    float seconds;
    float buttonPosition;

    MotionSettings(Context context, MotionTheme theme) {
        this.theme = theme;
        preferences = preferences(context);
        read();
    }

    private static SharedPreferences preferences(Context context) {
        return context.getApplicationContext().getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    private void read() {
        off = new HashSet<>(preferences.getStringSet("off", Collections.emptySet()));
        everyKick = preferences.getBoolean("everyKick", false);
        intensity = preferences.getFloat("intensity", 1);
        strength = preferences.getFloat("strength", 1);
        cinemaTop = preferences.getFloat("cinemaTop", .08f);
        strict = preferences.getFloat("strict", .5f);
        buttonPosition = preferences.getFloat("buttonPosition", .42f);
        opacity = preferences.getFloat("opacity", theme.opacity);
        size = preferences.getFloat("size", theme.size);
        seconds = preferences.getFloat("seconds", theme.seconds);
    }

    void save() {
        SharedPreferences.Editor editor = preferences.edit().putStringSet("off", new HashSet<>(off))
                .putBoolean("everyKick", everyKick).putFloat("intensity", intensity).putFloat("strength", strength)
                .putFloat("cinemaTop", cinemaTop).putFloat("strict", strict).putFloat("buttonPosition", buttonPosition);
        own(editor, "opacity", opacity, theme.opacity);
        own(editor, "size", size, theme.size);
        own(editor, "seconds", seconds, theme.seconds);
        editor.apply();
    }

    /** Saves only what differs from the theme's own value. */
    private static void own(SharedPreferences.Editor editor, String key, float value, float themes) {
        if (value == themes) editor.remove(key);
        else editor.putFloat(key, value);
    }

    /** Everything as it came, except what only a restart changes. */
    void reset() {
        preferences.edit().clear().putBoolean(BEHIND, behind()).putBoolean(WELCOMED, true).apply();
        read();
    }

    /** The next theme's emblem starts at its own size, opacity and pace. */
    static void forgetTheme(Context context) {
        preferences(context).edit().remove("opacity").remove("size").remove("seconds").apply();
    }

    boolean on(String what) {
        return !off.contains(what);
    }

    void set(String what, boolean on) {
        if (on) off.remove(what);
        else off.add(what);
    }

    // ---- What the theme brings and the user left on ----

    boolean emblem() {
        return theme.hasEmblem() && on(EMBLEM);
    }

    boolean moving() {
        return emblem() && on(MOVEMENT) && theme.movement != MotionTheme.Movement.STILL;
    }

    boolean artwork() {
        return theme.artwork && on(ARTWORK);
    }

    boolean grain() {
        return theme.grain && on(GRAIN) && on(CINEMA);
    }

    boolean vignette() {
        return theme.vignette && on(VIGNETTE) && on(CINEMA);
    }

    boolean lines() {
        return theme.lines && on("lines");
    }

    /** Whether an effect may play. Without Cinematic Mode, only the two quiet ones do. */
    boolean effect(String name) {
        return on(name) && (on(CINEMA) || name.equals("pulse") || name.equals("lines"));
    }

    /** Whether the theme shows behind Spotify's pages rather than in front of them. */
    boolean behind() {
        return preferences.getBoolean(BEHIND, true);
    }

    static boolean behind(Context context) {
        return preferences(context).getBoolean(BEHIND, true);
    }

    @SuppressLint("ApplySharedPref") // Spotify restarts right after, before a later write would happen.
    void setBehind(boolean behind) {
        save();
        preferences.edit().putBoolean(BEHIND, behind).commit();
    }

    /** True once, the first time Spotify starts with an animated theme. */
    boolean firstRun() {
        if (preferences.getBoolean(WELCOMED, false)) return false;
        preferences.edit().putBoolean(WELCOMED, true).apply();
        return true;
    }
}
