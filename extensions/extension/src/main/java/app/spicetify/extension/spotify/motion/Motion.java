package app.spicetify.extension.spotify.motion;

import android.Manifest;
import android.annotation.SuppressLint;
import android.annotation.TargetApi;
import android.app.Activity;
import android.app.Application;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.Toast;
import app.spicetify.extension.spotify.settings.SpicetifySettingsScreen;
import app.spicetify.extension.spotify.settings.SpotifyRestart;
import app.spicetify.extension.spotify.theme.ThemeBackground;
import java.io.IOException;
import java.util.Collections;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Plays an animated theme: its backdrop behind Spotify's main screen, its effects in front of it, and
 * the button on the screen's edge that opens the effects page. Nothing here throws into Spotify: if a
 * part can't be set up, Spotify runs without it.
 */
@TargetApi(Build.VERSION_CODES.R)
public final class Motion implements Application.ActivityLifecycleCallbacks {
    static final String TAG = "SpicetifyMotion";
    private static final int PERMISSION_REQUEST = 0x5370;
    private static boolean introShown;
    /** The one on Spotify's main screen, or null; main thread only. */
    private static Motion current;

    private final Activity activity;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private boolean failed;
    private MotionSettings settings;
    private Palette palette;
    private Emblem emblem;
    private Stage stage;
    private Stage edges;
    private Director director;
    private BassListener bass;
    private NowPlaying song;
    private EffectsPage page;
    private EdgeButton button;
    private boolean resumed;
    private String lastTitle = "";
    private Bitmap lastArt;

    private Motion(Activity activity) {
        this.activity = activity;
    }

    /** Called once an activity is created: plays the saved theme's animations on Spotify's main one, if it has any. */
    public static void applyTo(Activity activity) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R || !MotionStore.exists(activity)) return;
        if (find(activity, "main_content") == null) return;
        activity.getApplication().registerActivityLifecycleCallbacks(new Motion(activity));
    }

    /** Whether an animated theme is playing, so there's an effects page to open. */
    public static boolean playing() {
        return current != null;
    }

    /** Opens the effects page, if an animated theme is playing. */
    public static void openEffects() {
        if (current != null) current.page.show();
    }

    @Override
    public void onActivityResumed(Activity which) {
        if (which != activity || failed) return;
        resumed = true;
        try {
            if (director == null) build();
            current = this;
            director.start();
            song.start();
            update();
            if (introShown) return;
            introShown = true;
            if (!page.theme.intro.isEmpty() && settings.on(MotionSettings.INTRO)) director.intro();
            if (settings.firstRun()) {
                Toast.makeText(activity, "Tap the button on the right edge for this theme's effects", Toast.LENGTH_LONG).show();
            }
        } catch (Throwable e) {
            failed = true;
            if (current == this) current = null;
            Log.w(TAG, "The theme's animations could not be shown", e);
        }
    }

    @SuppressLint("DiscouragedApi") // Spotify's view IDs aren't known when this is compiled.
    private static View find(Activity activity, String name) {
        int id = activity.getResources().getIdentifier(name, "id", activity.getPackageName());
        return id == 0 ? null : activity.findViewById(id);
    }

    private void build() throws IOException {
        ViewGroup content = activity.findViewById(android.R.id.content);
        MotionTheme theme = MotionStore.load(activity);
        settings = new MotionSettings(activity, theme);
        palette = Palette.load();
        emblem = new Emblem(theme, MotionStore.emblem(activity));
        View main = find(activity, "main_content");
        View player = find(activity, "now_playing_bar_layout");
        boolean behind = settings.behind() && main != null;
        Log.i(TAG, "\"" + theme.name + "\", " + (behind ? "behind" : "in front of") + " the pages, mini player " + (player != null));

        if (behind) {
            Bitmap picture = theme.backdrop == null ? null : ThemeBackground.image(activity);
            stage = new Stage(main, palette, settings, emblem, picture);
            main.setBackground(stage);
            edges = new Stage(content, palette, settings, null, picture);
            activity.getWindow().setBackgroundDrawable(edges);
            content.setBackground(null);
        }

        FxView view = new FxView(activity, palette, settings, emblem, theme.intro, player, stage == null);
        Director effects = new Director(theme, settings, view, stage, edges, main, player);
        view.attach(effects);
        // Above Spotify's own raised views, without a shadow of its own.
        view.setOutlineProvider(null);
        view.setTranslationZ(1000);
        content.addView(view, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        bass = new BassListener(hit -> {
            // adb shell setprop log.tag.SpicetifyMotion DEBUG
            if (Log.isLoggable(TAG, Log.DEBUG)) {
                Log.d(TAG, "hit level " + hit.level + (hit.cinema ? " cinema" : "") + (hit.drop ? " drop" : ""));
            }
            if (resumed && settings.on(MotionSettings.BASS)) effects.hit(hit);
        });
        song = new NowPlaying(activity, this::update);
        page = new EffectsPage(activity, theme, palette, settings, emblem, song, bass, new EffectsPage.Actions() {
            @Override public void settingsChanged() {
                update();
                effects.wake();
            }

            // The only place that asks, after a tap on the effects page. A theme can't.
            @Override public void askForBass() {
                activity.requestPermissions(new String[] {Manifest.permission.RECORD_AUDIO}, PERMISSION_REQUEST);
            }

            @Override public void setBehind(boolean behind) {
                settings.setBehind(behind);
                bass.stop();
                SpotifyRestart.restart(activity);
            }

            @Override public void previewHits() {
                SpicetifySettingsScreen.closeAll();
                effects.previewHits();
            }

            @Override public void previewDrop() {
                SpicetifySettingsScreen.closeAll();
                effects.previewDrop();
            }
        });
        button = new EdgeButton();
        FrameLayout.LayoutParams place =
                new FrameLayout.LayoutParams(Math.round(26 * density()), Math.round(58 * density()), Gravity.END);
        place.topMargin = Math.round(settings.buttonPosition * activity.getResources().getDisplayMetrics().heightPixels);
        content.addView(button, place);
        director = effects;
    }

    private float density() {
        return activity.getResources().getDisplayMetrics().density;
    }

    /** Follows the song, the player and the effects page's settings. */
    private void update() {
        if (director == null) return;
        boolean playing = song.playing();
        bass.detector.strict = settings.strict;
        bass.detector.cinemaTop = settings.cinemaTop;
        if (resumed && playing && settings.on(MotionSettings.BASS) && BassListener.allowed(activity)) bass.start();
        else bass.stop();
        button.setVisibility(settings.on(MotionSettings.BUTTON) ? View.VISIBLE : View.GONE);

        String title = song.title();
        if (!title.isEmpty() && !title.equals(lastTitle)) {
            if (!lastTitle.isEmpty() && resumed) director.songChange();
            lastTitle = title;
            bass.songChanged();
        }
        Bitmap art = song.artwork();
        if (stage != null && art != null && art != lastArt) {
            lastArt = art;
            worker.execute(() -> {
                try {
                    Bitmap soft = Stage.soften(art);
                    activity.runOnUiThread(() -> {
                        stage.setArtwork(soft);
                        edges.setArtwork(soft);
                        director.wake();
                    });
                } catch (RuntimeException | OutOfMemoryError e) {
                    Log.w(TAG, "The artwork backdrop could not be drawn", e);
                }
            });
        }
        director.setPlaying(playing);
        page.refresh();
    }

    @Override
    public void onActivityPaused(Activity which) {
        if (which != activity) return;
        resumed = false;
        if (director == null) return;
        bass.stop();
        director.stop();
    }

    @Override
    public void onActivityDestroyed(Activity which) {
        if (which != activity) return;
        activity.getApplication().unregisterActivityLifecycleCallbacks(this);
        worker.shutdown();
        if (current == this) current = null;
        if (director == null) return;
        page.close();
        bass.stop();
        song.stop();
        director.stop();
        director = null;
        failed = true; // nothing is left to resume
    }

    @Override public void onActivityCreated(Activity which, Bundle state) {}
    @Override public void onActivityStarted(Activity which) {}
    @Override public void onActivityStopped(Activity which) {}
    @Override public void onActivitySaveInstanceState(Activity which, Bundle state) {}

    /** The glowing emblem on the screen's edge: tap it for the effects page, or drag it up and down. */
    @SuppressLint("ViewConstructor")
    private final class EdgeButton extends View {
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint edge = Emblem.stroke(Palette.alpha(palette.bright, .45f), density());
        private final int slop = ViewConfiguration.get(activity).getScaledTouchSlop();
        private float downY;
        private int downMargin;
        private boolean dragging;

        EdgeButton() {
            super(activity);
            fill.setColor(Palette.alpha(palette.surface, .82f));
            setContentDescription("Theme effects");
            setOutlineProvider(null);
            setTranslationZ(1001);
            setOnClickListener(view -> page.show());
        }

        @Override
        protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
            // Dragging the button shouldn't start Android's back gesture.
            setSystemGestureExclusionRects(Collections.singletonList(new Rect(0, 0, right - left, bottom - top)));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float r = 13 * density();
            Path shape = new Path();
            shape.addRoundRect(density(), density(), getWidth() + r, getHeight() - density(), r, r, Path.Direction.CW);
            canvas.drawPath(shape, fill);
            canvas.drawPath(shape, edge);
            canvas.translate(getWidth() / 2f + density(), getHeight() / 2f);
            emblem.mark(canvas, 9 * density(), palette.bright, 1.6f * density());
        }

        @Override
        @SuppressLint("ClickableViewAccessibility") // a tap goes through performClick
        public boolean onTouchEvent(MotionEvent event) {
            FrameLayout.LayoutParams place = (FrameLayout.LayoutParams) getLayoutParams();
            int height = ((View) getParent()).getHeight();
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downY = event.getRawY();
                    downMargin = place.topMargin;
                    dragging = false;
                    getParent().requestDisallowInterceptTouchEvent(true);
                    return true;
                case MotionEvent.ACTION_MOVE:
                    float moved = event.getRawY() - downY;
                    if (!dragging && Math.abs(moved) < slop) return true;
                    dragging = true;
                    place.topMargin = Math.round(Math.max(height * .08f, Math.min(height * .82f, downMargin + moved)));
                    setLayoutParams(place);
                    return true;
                case MotionEvent.ACTION_UP:
                    if (dragging) {
                        settings.buttonPosition = place.topMargin / (float) Math.max(1, height);
                        settings.save();
                    } else {
                        performClick();
                    }
                    return true;
                default:
                    return true;
            }
        }
    }
}
