package app.spicetify.extension.spotify.motion;

import android.animation.ValueAnimator;
import android.annotation.TargetApi;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Choreographer;
import android.view.View;
import android.view.animation.Interpolator;
import android.view.animation.LinearInterpolator;
import android.view.animation.PathInterpolator;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Turns a bass hit into the effects the theme asks for, and runs the clock they share. Main thread
 * only. It draws at full rate only while an effect runs.
 */
@TargetApi(Build.VERSION_CODES.R)
final class Director implements Choreographer.FrameCallback {
    static final Interpolator EASE_OUT = new PathInterpolator(.16f, .84f, .24f, 1f);
    private static final Interpolator EASE_HIT = new PathInterpolator(.12f, .9f, .2f, 1f);
    private static final Interpolator EASE_BARS = new PathInterpolator(.7f, 0f, .2f, 1f);
    private static final Interpolator EASE_SWEEP = new PathInterpolator(.4f, 0f, .2f, 1f);
    /** Full-screen flashes stay under three a second, whatever a theme asks for. */
    private static final long FLASH_SPACING_MS = 350;
    private static final long RING_SPACING_MS = 320;
    private static final long SWEEP_SPACING_MS = 900;
    private static final long BARS_SPACING_MS = 2500;
    private static final long DROP_SPACING_MS = 6000;
    /** What a big hit's effects come down to on an ordinary kick, with "Every kick" on. */
    private static final List<String> KICK = Arrays.asList("pulse", "lines", "flare", "nudge");
    private static final float LINE_REST = .85f;

    private final MotionTheme theme;
    private final MotionSettings settings;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable idle = this::idleTick;
    private final Map<String, Track> tracks = new HashMap<>();
    private final Map<String, Long> last = new HashMap<>();
    private final float density;
    private final Stage stage;
    private final Stage edges;
    private final FxView view;
    private final View camera;
    private final View player;

    private float cameraSet = 1;
    private float playerSet;
    private boolean running;
    private boolean framePosted;
    private boolean playing;
    /** How far the emblem is through one turn, or one swing back and forth: 0 to 1. */
    private float phase;
    private long lastFrame;
    private int ringFlip;

    /** {@code stage} with its {@code edges}, {@code camera} and {@code player} may be null, on screens without them. */
    Director(MotionTheme theme, MotionSettings settings, FxView view, Stage stage, Stage edges, View camera, View player) {
        this.theme = theme;
        this.settings = settings;
        this.view = view;
        this.stage = stage;
        this.edges = edges;
        this.camera = camera;
        this.player = player;
        density = view.getResources().getDisplayMetrics().density;
    }

    void start() {
        if (running) return;
        running = true;
        lastFrame = SystemClock.uptimeMillis();
        idleTick();
    }

    void stop() {
        running = false;
        handler.removeCallbacksAndMessages(null);
        Choreographer.getInstance().removeFrameCallback(this);
        framePosted = false;
        tracks.clear();
        applyViews(SystemClock.uptimeMillis());
    }

    void setPlaying(boolean playing) {
        this.playing = playing;
        view.setPlaying(playing);
        wake();
    }

    /** Draws soon: a setting, the artwork or the player changed. */
    void wake() {
        if (!running) return;
        handler.removeCallbacks(idle);
        idleTick();
    }

    Track track(String name) {
        return tracks.get(name);
    }

    private void play(String name, Interpolator easing, float duration, long delay, float[]... frames) {
        tracks.put(name, new Track(SystemClock.uptimeMillis() + delay, duration, easing, frames));
        if (running && !framePosted) {
            framePosted = true;
            Choreographer.getInstance().postFrameCallback(this);
        }
    }

    private void play(String name, Interpolator easing, float duration, float[]... frames) {
        play(name, easing, duration, 0L, frames);
    }

    /** A keyframe: its offset, then its values. */
    private static float[] at(float... values) {
        return values;
    }

    @Override
    public void doFrame(long nanos) {
        framePosted = false;
        if (!running) return;
        advance();
        if (!tracks.isEmpty()) {
            framePosted = true;
            Choreographer.getInstance().postFrameCallback(this);
        }
    }

    /** The slow clock for the emblem's movement and the grain, when no effect is running. */
    private void idleTick() {
        if (!running) return;
        if (!framePosted) advance();
        boolean moving = (stage != null || view.withEmblem()) && settings.moving() && ValueAnimator.areAnimatorsEnabled();
        boolean fading = stage != null && stage.fading();
        if (fading || moving && playing) {
            handler.postDelayed(idle, 33);
        } else if (moving || playing && settings.grain()) {
            handler.postDelayed(idle, 120);
        }
    }

    private void advance() {
        long now = SystemClock.uptimeMillis();
        float elapsed = Math.min(200, now - lastFrame);
        lastFrame = now;
        tracks.values().removeIf(track -> track.done(now));
        if (settings.moving() && ValueAnimator.areAnimatorsEnabled()) {
            phase = (phase + elapsed / (settings.seconds * 1000) * (playing ? 1 : .2f)) % 1;
        }
        Track emblem = tracks.get("emblem");
        float opacity = emblem == null ? settings.opacity : emblem.value(0, now, settings.opacity);
        float scale = emblem == null ? 1 : emblem.value(1, now, 1);
        float wave = settings.moving() ? (float) Math.sin(phase * 2 * Math.PI) : 0;
        float angle = 0;
        float lift = 0;
        switch (theme.movement) {
            case SPIN: angle = phase * 360; break;
            case SWING: angle = 14 * wave; break;
            case FLOAT: lift = .05f * wave; break;
            case BREATHE: scale *= 1 + .07f * wave; break;
            default: break;
        }
        view.setEmblem(angle, lift, opacity, scale);
        if (stage != null) {
            stage.setEmblem(angle, lift, opacity, scale);
            stage.invalidateSelf();
            if (edges.fading()) edges.invalidateSelf();
        }
        applyViews(now);
        view.invalidate();
    }

    /** Moves Spotify's own views, and lets go of one that Spotify has started moving itself. */
    private void applyViews(long now) {
        if (camera != null) {
            Track track = tracks.get("camera");
            float scale = track == null ? 1 : track.value(0, now, 1);
            if (scale != cameraSet && camera.getScaleX() == cameraSet) {
                camera.setScaleX(scale);
                camera.setScaleY(scale);
                cameraSet = scale;
            }
        }
        if (player != null) {
            Track track = tracks.get("nudge");
            float shift = track == null ? 0 : track.value(0, now, 0);
            if (shift != playerSet && player.getTranslationY() == playerSet) {
                player.setTranslationY(shift);
                playerSet = shift;
            }
        }
    }

    private static float clamp(float value, float low, float high) {
        return Math.max(low, Math.min(high, value));
    }

    /** Whether {@code what} last happened over {@code spacing} ms ago; if so, it happens now. */
    private boolean spaced(String what, long spacing) {
        long now = SystemClock.uptimeMillis();
        if (now - last(what) < spacing) return false;
        last.put(what, now);
        return true;
    }

    private long last(String what) {
        Long time = last.get(what);
        return time == null ? Long.MIN_VALUE / 2 : time;
    }

    void hit(BassDetector.Hit hit) {
        hit(hit.energy, hit.level, hit.drop, hit.cinema, hit.cinemaRank, false);
    }

    /** light, kick, heavy, massive. */
    void previewHits() {
        float[] energies = {.15f, .5f, .8f, .97f};
        for (int i = 0; i < energies.length; i++) {
            int level = i;
            handler.postDelayed(() -> hit(energies[level], level, false, level >= 2, level == 3 ? 1 : .2f, true), i * 600L);
        }
    }

    void previewDrop() {
        hit(1, 3, true, true, 1, true);
    }

    void songChange() {
        if (!running) return;
        for (String effect : theme.song) {
            if (!settings.effect(effect)) continue;
            if (effect.equals("sweep")) sweep(.7f * settings.intensity);
            else if (effect.equals("shockwave")) ring(.5f * settings.intensity, 2.1f, 24, 900, 0);
            else new Hit(.6f, 2, false, .6f).play(effect);
        }
    }

    private void hit(float energy, int level, boolean drop, boolean cinema, float cinemaRank, boolean preview) {
        if (!running) return;
        long now = SystemClock.uptimeMillis();
        float gain = clamp(settings.strength, .25f, 4);
        if (drop && !preview && now - last("drop") < DROP_SPACING_MS) drop = false;
        float amount = clamp((.12f + .88f * (float) Math.pow(energy, 1.5)) * gain * 1.1f, .05f, 5);

        Hit small = new Hit(energy, level, drop, amount);
        for (String effect : theme.hit) small.play(effect);

        if (!settings.on(MotionSettings.CINEMA)) return;
        if (settings.everyKick && !preview) {
            // Every kick and up, sized by strength.
            if (level < 1) return;
            if (cinema) level = 3;
            else if (level == 3) level = 2;
            if (level == 1 && now - last("big") < 180) return;
            if (level == 3) amount = Math.max(amount, clamp(.85f * gain * 1.1f, .05f, 5));
            else if (level == 1) amount *= .85f;
        } else {
            // Only the song's biggest hits and its drops.
            if (!cinema || !preview && !drop && now - last("big") < 300) return;
            level = drop || cinemaRank >= .5f ? 3 : 2;
            amount = Math.max(amount, clamp((.7f + .3f * cinemaRank) * gain * 1.1f, .05f, 5));
        }
        last.put("big", now);
        if (drop) last.put("drop", now);

        Hit big = new Hit(energy, level, drop, amount);
        big.darken();
        Set<String> effects = new HashSet<>(theme.big);
        effects.addAll(drop ? theme.drop : Collections.emptySet());
        effects.removeAll(theme.hit);
        for (String effect : effects) if (level >= 2 || KICK.contains(effect)) big.play(effect);
    }

    /** One hit's effects, each with the strength and length the hit deserves. */
    private final class Hit {
        private final float energy;
        private final int level;
        private final boolean drop;
        private final float amount;
        private final float gain = clamp(settings.strength, .25f, 4);
        private final float fx = clamp(settings.intensity, .2f, 2);
        private final float duration;
        private final boolean calm = !ValueAnimator.areAnimatorsEnabled();

        Hit(float energy, int level, boolean drop, float amount) {
            this.energy = energy;
            this.level = level;
            this.drop = drop;
            this.amount = amount;
            duration = clamp(260 * (.8f + .5f * energy) * (.9f + .12f * gain), 160, 700);
        }

        void darken() {
            if (!settings.vignette()) return;
            float rest = .35f * fx;
            Director.this.play("vignette", EASE_OUT, duration * 1.3f, at(0, rest), at(.12f, clamp(rest + .5f * amount * fx, 0, 1)), at(1, rest));
        }

        void play(String effect) {
            if (!settings.effect(effect)) return;
            switch (effect) {
                case "pulse": pulse(); break;
                case "lines": lines(); break;
                case "flare": flare(); break;
                case "nudge": if (!calm) nudge(); break;
                case "flash": if (!calm) flash(); break;
                case "shockwave": shockwave(); break;
                case "glow": glow(); break;
                case "camera": if (!calm) push(); break;
                case "bars": bars(); break;
                case "sweep": sweep(.95f * fx); break;
                default: break;
            }
        }

        private void pulse() {
            if (!settings.emblem()) return;
            boolean cinematic = settings.on(MotionSettings.CINEMA);
            float rest = settings.opacity;
            float peak = clamp(rest + (cinematic ? .4f : .24f) * amount, 0, 1);
            float scale = Math.min(1.55f, 1 + (cinematic ? .1f : .055f) * amount * (drop ? 1.8f : 1));
            Director.this.play("emblem", EASE_OUT, duration * (drop ? 2.2f : 1.2f + .4f * energy), at(0, rest, 1),
                    at(.14f, peak, scale), at(.55f, rest + (peak - rest) * .2f, 1 + (scale - 1) * .15f), at(1, rest, 1));
        }

        private void lines() {
            float rest = settings.lines() ? LINE_REST : 0;
            Director.this.play("lines", EASE_OUT, duration, at(0, clamp(.85f + .15f * amount, 0, 1), Math.min(10, 1 + 2 * amount)),
                    at(1, rest, 1));
        }

        private void flare() {
            float reach = .35f + .65f * Math.min(1.5f, amount);
            Director.this.play("flare", EASE_OUT, duration * (1.2f + .6f * energy), at(0, 0, reach * .35f, .6f),
                    at(.1f, clamp((.25f + .7f * amount) * fx, 0, 1), reach, Math.min(6, .7f + 1.1f * amount)),
                    at(1, 0, reach * 1.15f, .4f));
        }

        private void nudge() {
            float kick = Math.min(10, (.6f + 3.2f * amount) * (drop ? 1.3f : 1)) * density;
            Director.this.play("nudge", EASE_HIT, 200 + 80 * energy, at(0, 0), at(.16f, -kick), at(.45f, kick * .25f), at(1, 0));
        }

        private void flash() {
            if (!spaced("flash", FLASH_SPACING_MS)) return;
            float flash = (drop ? .75f : level == 3 ? .45f : .18f + .15f * Math.min(1, amount)) * fx * (.6f + .4f * gain);
            Director.this.play("flash", EASE_OUT, duration * (drop ? 2 : level == 3 ? 1.4f : 1.1f), at(0, 0),
                    at(.08f, clamp(flash, 0, .95f)), at(1, 0));
        }

        private void shockwave() {
            if (!spaced("ring", RING_SPACING_MS)) return;
            float reachScale = .75f + .25f * gain;
            float size = Math.min(4.2f, (drop ? 2.6f : level == 3 ? 2.1f : 1.4f + .3f * Math.min(1, amount)) * reachScale);
            ring((.55f + .35f * amount) * fx, size, drop ? 40 : level == 3 ? 28 : 16, drop ? 1100 : level == 3 ? 900 : 650, 0);
            // Massive hits and drops ring twice.
            if (level == 3) {
                ring((drop ? .7f : .5f) * fx, Math.min(drop ? 4.2f : 3.4f, (drop ? 2.1f : 1.7f) * reachScale),
                        drop ? 30 : 20, drop ? 1000 : 800, drop ? 140 : 110);
            }
        }

        private void glow() {
            Director.this.play("glow", EASE_OUT, 420 + 200 * energy, at(0, 0, .4f),
                    at(.1f, clamp((.5f + .4f * amount) * fx, 0, 1), Math.min(2.2f, .8f + .3f * amount)), at(1, 0, 1.6f));
        }

        private void push() {
            float push = Math.min(.08f, (drop ? .03f : level == 3 ? .018f : .009f) * (.5f + .5f * gain) * fx);
            Director.this.play("camera", EASE_HIT, drop ? 620 : level == 3 ? 420 : 280, at(0, 1), at(.12f, 1 + push),
                    at(.45f, 1 - push * .12f), at(1, 1));
        }

        private void bars() {
            if (!spaced("bars", BARS_SPACING_MS)) return;
            Director.this.play("bars", EASE_BARS, 900 * Math.min(1.2f, fx) + 600, at(0, 0), at(.12f, 1), at(.7f, 1), at(1, 0));
        }
    }

    private void sweep(float strength) {
        if (!spaced("sweep", SWEEP_SPACING_MS)) return;
        play("sweep", EASE_SWEEP, 900, at(0, 0, -.9f), at(.35f, clamp(strength, 0, 1), -.2f), at(1, 0, .9f));
    }

    private void ring(float strength, float reach, float spin, float duration, long delay) {
        ringFlip ^= 1;
        play("ring" + ringFlip, EASE_OUT, duration, delay, at(0, clamp(strength, 0, 1), .35f, 0),
                at(1, 0, reach, ringFlip == 1 ? spin : -spin));
    }

    /** The opening titles: the emblem draws itself, then the word. */
    void intro() {
        play("intro", new LinearInterpolator(), 2600, at(0, 0), at(1, 1));
    }
}
