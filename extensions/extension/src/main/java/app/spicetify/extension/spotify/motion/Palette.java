package app.spicetify.extension.spotify.motion;

import app.spicetify.extension.spotify.theme.ThemeRuntime;

/** The light's colors, from the color scheme in use. */
final class Palette {
    final int accent;
    final int bright;
    final int hi;
    final int deep;
    final int ink;
    /** What lies behind the pages: dark, unless the scheme is light, whose dark text needs light behind it. */
    final int paper;
    final int surface;
    final int text;
    final int muted;

    Palette(int accent, int active, int highlight, int main, int surface, int text, int muted) {
        this.accent = opaque(accent);
        // Many schemes darken the pressed button, and light needs a color brighter than the accent.
        this.bright = light(active) > light(accent) ? opaque(active) : mix(accent, 0xFFFFFFFF, .45f);
        this.hi = mix(bright, 0xFFFFFFFF, .7f);
        this.deep = opaque(highlight);
        this.ink = mix(main, 0xFF000000, .6f);
        this.paper = light(main) > 1300 ? opaque(main) : ink;
        // The effects page is always dark, and a light scheme's own surfaces and text wouldn't show on it.
        this.surface = light(surface) > 1000 ? mix(ink, 0xFFFFFFFF, .1f) : opaque(surface);
        this.text = light(text) < 1600 ? 0xFFFFFFFF : opaque(text);
        this.muted = light(muted) < 1300 ? 0xFFC8C8C8 : opaque(muted);
    }

    static Palette load() {
        int accent = ThemeRuntime.color("button", 0xFF1ED760);
        int main = ThemeRuntime.color("main", 0xFF121212);
        return new Palette(accent, ThemeRuntime.color("button-active", accent),
                ThemeRuntime.color("highlight", mix(main, accent, .25f)), main,
                ThemeRuntime.color("main-elevated", 0xFF1F1F1F), ThemeRuntime.color("text", 0xFFFFFFFF),
                ThemeRuntime.color("subtext", 0xFFB3B3B3));
    }

    private static int opaque(int color) {
        return 0xFF000000 | color;
    }

    /** From 0 for black to 2550 for white. */
    private static int light(int color) {
        return (color >> 16 & 255) * 3 + (color >> 8 & 255) * 6 + (color & 255);
    }

    static int mix(int from, int to, float amount) {
        int red = Math.round(((from >> 16) & 255) + (((to >> 16) & 255) - ((from >> 16) & 255)) * amount);
        int green = Math.round(((from >> 8) & 255) + (((to >> 8) & 255) - ((from >> 8) & 255)) * amount);
        int blue = Math.round((from & 255) + ((to & 255) - (from & 255)) * amount);
        return 0xFF000000 | red << 16 | green << 8 | blue;
    }

    static int alpha(int color, float alpha) {
        return Math.round(Math.max(0, Math.min(1, alpha)) * 255) << 24 | color & 0xFFFFFF;
    }
}
