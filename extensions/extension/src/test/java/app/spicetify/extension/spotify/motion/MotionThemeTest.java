package app.spicetify.extension.spotify.motion;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import android.graphics.RectF;
import app.spicetify.extension.spotify.theme.ThemeException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Collections;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, manifest = Config.NONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class MotionThemeTest {
    private static MotionTheme emblem(String fields) {
        return MotionTheme.parse("{\"version\":1,\"emblem\":{" + fields + "}}");
    }

    private static void refused(String json, String words) {
        ThemeException problem = assertThrows(json, ThemeException.class, () -> MotionTheme.parse(json));
        assertTrue(problem.getMessage(), problem.getMessage().contains(words));
    }

    @Test public void theIsraelExampleReadsAsItDid() throws IOException {
        MotionTheme israel = MotionTheme.parse(new String(
                Files.readAllBytes(Paths.get("../../examples/israel/android.json")), StandardCharsets.UTF_8));
        assertEquals("Israel", israel.name);
        assertNotNull(israel.path);
        RectF bounds = new RectF();
        new Emblem(israel, null).path.computeBounds(bounds, true);
        assertEquals(new RectF(-69.3f, -80, 69.3f, 80), bounds);
        assertEquals(6, israel.width, 0);
        assertEquals(54, israel.seconds, 0);
        assertTrue(israel.orbits && israel.artwork && israel.grain && israel.vignette && israel.lines);
        assertEquals(MotionTheme.EFFECTS, israel.used());
        assertEquals("ISRAEL", israel.intro);
    }

    @Test public void onlyTheVersionIsNeeded() {
        MotionTheme bare = MotionTheme.parse("{\"version\": 1}");
        assertFalse(bare.hasEmblem());
        assertTrue(bare.artwork);
        assertFalse(bare.grain || bare.vignette || bare.lines);
        assertEquals(Collections.singletonList("pulse"), bare.used());
        assertEquals("", bare.intro);
    }

    @Test public void anEmblemHasDefaultsAndItsNumbersAreHeldInRange() {
        MotionTheme logo = emblem("\"image\":\"logo.png\"");
        assertEquals("logo.png", logo.image);
        assertEquals(.5f, logo.opacity, 0);
        assertEquals(MotionTheme.Movement.SPIN, logo.movement);
        assertTrue(logo.glow);
        assertFalse(logo.fill || logo.orbits);

        MotionTheme wild = emblem("\"path\":\"M0 0L1 1\",\"size\":99,\"opacity\":-4,\"seconds\":0,\"width\":1e9,\"motion\":\"float\"");
        assertEquals(1.5f, wild.size, 0);
        assertEquals(.1f, wild.opacity, 0);
        assertEquals(2, wild.seconds, 0);
        assertEquals(50, wild.width, 0);
        assertEquals(8, emblem("\"path\":\"M0 0L1 1\",\"motion\":\"float\"").seconds, 0);
    }

    @Test public void whatANewerVersionAddsIsSkipped() {
        MotionTheme theme = MotionTheme.parse("{\"version\":1.4,\"lasers\":true,\"effects\":{\"hit\":[\"pulse\",\"lasers\",7],"
                + "\"drop\":[]},\"emblem\":{\"image\":\"a.png\",\"motion\":\"explode\",\"style\":\"neon\"}}");
        assertEquals(Collections.singletonList("pulse"), theme.used());
        assertEquals(MotionTheme.Movement.SPIN, theme.movement);
    }

    @Test public void aBrokenFileSaysWhatIsWrong() {
        refused("<html>", "isn't");
        refused("[1]", "isn't a JSON object");
        refused("{\"emblem\":{}}", "no version");
        refused("{\"version\":\"1\"}", "no version");
        refused("{\"version\":2}", "newer version");
        refused("{\"version\":1,\"emblem\":{}}", "needs a path or an image");
        refused("{\"version\":1,\"emblem\":{\"path\":\"M0 0\",\"image\":\"a.png\"}}", "both");
        refused("{\"version\":1,\"emblem\":{\"path\":\"hello\"}}", "character 1");
        refused("{\"version\":1,\"emblem\":{\"path\":\"M0 0L1 1\",\"size\":\"big\"}}", "emblem.size should be a number");
        refused("{\"version\":1,\"emblem\":{\"path\":\"M0 0L1 1\",\"box\":[0,0,0,10]}}", "emblem.box");
        refused("{\"version\":1,\"backdrop\":{\"grain\":\"yes\"}}", "backdrop.grain should be true or false");
        refused("{\"version\":1,\"effects\":{\"hit\":\"pulse\"}}", "effects.hit should be a list");
        refused("{\"version\":1,\"x\":\"" + new String(new char[70_000]).replace('\0', 'x') + "\"}", "64 KB");
        refused("{\"version\":1,\"x\":" + new String(new char[60_000]).replace('\0', '['), "isn't valid JSON");
    }

    @Test public void filesStayInTheThemesFolder() {
        for (String name : Arrays.asList("https://evil.example/a.png", "//evil.example/a.png", "/a.png", "../a.png", "x/../../a.png",
                "a.png?x=1", "a.svg", "a b.png", "a%2fb.png", "file:a.png", "x\\\\a.png", "x/./a.png")) {
            refused("{\"version\":1,\"emblem\":{\"image\":\"" + name + "\"}}", "emblem.image");
        }
        assertEquals("art/Logo-2.PNG", emblem("\"image\":\"./art/Logo-2.PNG\"").image);
        assertEquals("sky.jpeg", MotionTheme.parse("{\"version\":1,\"backdrop\":{\"image\":\"sky.jpeg\"}}").backdrop);
    }

    @Test public void longWordsAreCut_andTheMarketplacesTitleFillsIn() {
        assertEquals(16, MotionTheme.parse("{\"version\":1,\"intro\":{\"text\":\"ABCDEFGHIJKLMNOPQRSTUVWXYZ\"}}").intro.length());
        assertEquals("Aurora", MotionTheme.parse(MotionTheme.named("{\"version\":1}", "Aurora")).name);
        assertEquals("Own", MotionTheme.parse(MotionTheme.named("{\"version\":1,\"name\":\"Own\"}", "Aurora")).name);
        assertNull(MotionTheme.parse("{\"version\":1,\"emblem\":null}").path);
    }
}
