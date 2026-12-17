package app.spicetify.extension.spotify.motion;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Application;
import android.app.Dialog;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Bundle;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;
import app.spicetify.extension.spotify.theme.ThemeBackground;
import app.spicetify.extension.spotify.theme.ThemeBackgroundTest;
import app.spicetify.extension.spotify.theme.ThemeRuntime;
import app.spicetify.extension.spotify.theme.ThemeRuntimeTest;
import app.spicetify.extension.spotify.theme.ThemeState;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, manifest = Config.NONE, shadows = {ThemeBackgroundTest.SpotifyIds.class, ThemeRuntimeTest.Patched.class})
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class MotionTest {
    private static final int MAIN_CONTENT = 0x7f0b0042;
    private static final String STAR = "{\"version\":1,\"name\":\"Star\",\"emblem\":{\"path\":\"M0 0L100 0L50 100Z\",\"opacity\":0.7},"
            + "\"effects\":{\"hit\":[\"pulse\"],\"big\":[\"flash\"]}}";

    /** Spotify's main activity, whose onCreate puts main_content in place. */
    public static class SpotifyMain extends Activity {
        @Override protected void onCreate(Bundle state) {
            super.onCreate(state);
            FrameLayout main = new FrameLayout(this);
            main.setId(MAIN_CONTENT);
            setContentView(main);
        }

        @Override protected void onPostCreate(Bundle state) {
            super.onPostCreate(state);
            Motion.applyTo(this);
        }
    }

    private final Application context = RuntimeEnvironment.getApplication();

    @Before public void start() throws IOException {
        MotionStore.replace(context, null);
        context.deleteSharedPreferences("spicetify_motion");
    }

    private void save(String json, byte[] emblem) throws IOException {
        MotionStore.replace(context, MotionStore.stage(context, MotionStore.pack(json, "Title", emblem)));
    }

    private static ThemeState.Selection scheme() {
        return new ThemeState.Selection(ThemeState.SCHEME, "Star (base)", Collections.singletonMap("main", 0xFF102040));
    }

    @Test public void aThemeIsSavedWithItsEmblem_andThePlainThemeAfterItRemovesBoth() throws IOException {
        byte[] png = ThemeBackgroundTest.png(40, 20);
        MotionStore.Pack pack = MotionStore.pack("{\"version\":1,\"emblem\":{\"image\":\"a.png\"}}", "Logo", png);
        assertTrue(ThemeRuntime.select(context, scheme(), null, pack));
        assertTrue(MotionStore.exists(context));
        assertEquals("Logo", MotionStore.load(context).name);
        assertEquals(40, MotionStore.emblem(context).getWidth());
        assertFalse(ThemeBackground.hasImage(context));

        assertTrue(ThemeRuntime.select(context, scheme()));
        assertFalse(MotionStore.exists(context));
        assertNull(MotionStore.emblem(context));
        assertEquals(0, new File(context.getFilesDir(), "spicetify_motion.tmp").length());
    }

    @Test public void aHugeEmblemIsSavedSmaller_andBytesThatArentAnImageAreRefused() throws IOException {
        assertEquals(1024, saved(ThemeBackgroundTest.png(3000, 1500)).getWidth());
        byte[] small = ThemeBackgroundTest.png(10, 10);
        assertArrayEquals(small, MotionStore.pack(STAR, "", small).emblem);
        assertThrows(IOException.class, () -> MotionStore.pack(STAR, "", "<html>".getBytes()));
    }

    private Bitmap saved(byte[] png) throws IOException {
        save(STAR, png);
        return MotionStore.emblem(context);
    }

    @Test public void whatIsSwitchedOffStaysOff_butTheEmblemStartsAsEachThemeSays() throws IOException {
        save(STAR, null);
        MotionSettings settings = new MotionSettings(context, MotionStore.load(context));
        assertEquals(.7f, settings.opacity, 0);
        settings.set("flash", false);
        settings.opacity = .2f;
        settings.save();
        assertEquals(.2f, new MotionSettings(context, MotionStore.load(context)).opacity, 0);

        save(STAR.replace("0.7", "0.9"), null);
        settings = new MotionSettings(context, MotionStore.load(context));
        assertEquals(.9f, settings.opacity, 0);
        assertFalse(settings.effect("flash"));
        settings.set(MotionSettings.CINEMA, false);
        assertTrue(settings.effect("pulse"));
        assertFalse(settings.effect("shockwave"));
        settings.reset();
        assertTrue(settings.effect("flash"));
    }

    @Test public void everyEmblemCanBePainted() throws IOException {
        Palette palette = Palette.load();
        MotionTheme bare = MotionTheme.parse("{\"version\":1}");
        MotionTheme full = MotionTheme.parse(STAR.replace("\"opacity\"", "\"orbits\":true,\"style\":\"fill\",\"opacity\""));
        Bitmap logo = Bitmap.createBitmap(30, 50, Bitmap.Config.ARGB_8888);
        logo.eraseColor(0xFFFF0000);
        for (Emblem emblem : new Emblem[] {new Emblem(bare, null), new Emblem(full, null), new Emblem(bare, logo)}) {
            Bitmap painted = emblem.backdrop(300, 600, palette);
            // Nothing is cut off: the corners, where a glow would reach last, are clear.
            assertEquals(0, painted.getPixel(0, 0) >>> 24);
            assertTrue(drawn(painted) > 1000);
            assertTrue(drawn(emblem.ring(300, 600, -1, palette.accent)) > 500);
            Bitmap mark = Bitmap.createBitmap(40, 40, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(mark);
            canvas.translate(20, 20);
            emblem.mark(canvas, 15, -1, 2);
            assertTrue(drawn(mark) > 50);
        }
    }

    private static int drawn(Bitmap bitmap) {
        int count = 0;
        for (int y = 0; y < bitmap.getHeight(); y++) {
            for (int x = 0; x < bitmap.getWidth(); x++) if (bitmap.getPixel(x, y) >>> 24 > 20) count++;
        }
        return count;
    }

    @Test public void withoutAnAnimatedThemeNothingIsAdded() {
        try (var controller = Robolectric.buildActivity(SpotifyMain.class).setup()) {
            assertFalse(Motion.playing());
            assertEquals(1, content(controller.get()).getChildCount());
            assertNull(controller.get().findViewById(MAIN_CONTENT).getBackground());
        }
    }

    @Test public void theThemePlays_andItsPageHasItsOwnSwitchesOnly() throws IOException {
        save(STAR, null);
        try (var controller = Robolectric.buildActivity(SpotifyMain.class).setup()) {
            Activity activity = controller.get();
            assertTrue(Motion.playing());
            assertTrue(activity.findViewById(MAIN_CONTENT).getBackground() instanceof Stage);
            assertEquals(3, content(activity).getChildCount()); // Spotify, the effects, the button
            Bitmap screen = Bitmap.createBitmap(320, 470, Bitmap.Config.ARGB_8888);
            activity.getWindow().getDecorView().draw(new Canvas(screen));

            Motion.openEffects();
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            Dialog page = ShadowDialog.getLatestDialog();
            assertNotNull(page);
            List<String> texts = texts(page.getWindow().getDecorView());
            assertTrue(texts.contains("Star"));
            assertTrue(texts.contains("Screen flash"));
            assertTrue(texts.contains("Emblem pulse"));
            assertFalse(texts.contains("Camera punch"));
            assertFalse(texts.contains("Preview drop"));
            assertFalse(texts.contains("Film grain"));
            assertTrue(texts.toString().contains("Nothing is recorded or sent"));

            controller.pause().stop().destroy();
            assertFalse(Motion.playing());
            assertFalse(page.isShowing());
        }
    }

    @Test public void inFrontOfThePagesSpotifysOwnBackgroundStays() throws IOException {
        save(STAR, null);
        new MotionSettings(context, MotionStore.load(context)).setBehind(false);
        assertFalse(MotionStore.behindPages(context));
        try (var controller = Robolectric.buildActivity(SpotifyMain.class).setup()) {
            assertTrue(Motion.playing());
            assertNull(controller.get().findViewById(MAIN_CONTENT).getBackground());
            assertEquals(3, content(controller.get()).getChildCount());
        }
    }

    private static ViewGroup content(Activity activity) {
        return activity.findViewById(android.R.id.content);
    }

    private static List<String> texts(View view) {
        List<String> texts = new ArrayList<>();
        if (view instanceof TextView) texts.add(((TextView) view).getText().toString());
        if (view instanceof ViewGroup) {
            for (int i = 0; i < ((ViewGroup) view).getChildCount(); i++) texts.addAll(texts(((ViewGroup) view).getChildAt(i)));
        }
        return texts;
    }
}
