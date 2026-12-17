package app.spicetify.extension.spotify.motion;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import android.graphics.Path;
import android.graphics.Matrix;
import android.graphics.PathMeasure;
import android.graphics.RectF;
import app.spicetify.extension.spotify.theme.ThemeException;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, manifest = Config.NONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class SvgPathTest {
    private static void covers(String data, float left, float top, float right, float bottom) {
        RectF bounds = new RectF();
        SvgPath.parse(data).computeBounds(bounds, true);
        String message = data + " covers " + bounds;
        assertEquals(message, left, bounds.left, .05f);
        assertEquals(message, top, bounds.top, .05f);
        assertEquals(message, right, bounds.right, .05f);
        assertEquals(message, bottom, bounds.bottom, .05f);
    }

    private static float length(String data) {
        // PathMeasure is only right to about half a unit, so it measures the shape enlarged.
        Matrix larger = new Matrix();
        larger.setScale(100, 100);
        Path path = SvgPath.parse(data);
        path.transform(larger);
        PathMeasure measure = new PathMeasure(path, false);
        float length = 0;
        do length += measure.getLength(); while (measure.nextContour());
        return length / 100;
    }

    @Test public void readsLinesAbsoluteAndRelative() {
        covers("M10 20 L30 40 H50 V5 Z", 10, 5, 50, 40);
        covers("m10,20 l20,20 h20 v-35 z", 10, 5, 50, 40);
        assertEquals(40, length("M0 0 10 0 10 10 0 10Z"), .01f);
        // After a close, a relative move starts from where the shape did.
        covers("M10 10h10v10z m5 5h1", 10, 10, 20, 20);
    }

    @Test public void readsCompactNumbers() {
        covers("M.5.5L-1-2e1 3e0.25", -1, -20, 3, .5f);
        covers("M0 0a5 5 0 0110 0", 0, -5, 10, 0);
    }

    @Test public void readsCurvesAndTheirShorthands() {
        assertEquals(length("M0 0C0 10 10 10 10 0C10 -10 20 -10 20 0"), length("M0 0C0 10 10 10 10 0S20 -10 20 0"), .01f);
        assertEquals(length("M0 0Q5 10 10 0Q15 -10 20 0"), length("M0 0Q5 10 10 0T20 0"), .01f);
        assertEquals(length("M0 0Q5 10 10 0Q15 -10 20 0"), length("m0 0q5 10 10 0t10 0"), .01f);
    }

    @Test public void readsArcs() {
        // A circle as two halves, the way most icons draw one.
        assertEquals(2 * Math.PI * 50, length("M0 50A50 50 0 1 0 100 50A50 50 0 1 0 0 50Z"), .2);
        covers("M0 50A50 50 0 1 0 100 50A50 50 0 1 0 0 50Z", 0, 0, 100, 100);
        // The same ends: the short way and the long way round.
        assertEquals(Math.PI * 25, length("M50 0A50 50 0 0 1 100 50"), .2);
        assertEquals(Math.PI * 75, length("M50 0A50 50 0 1 0 100 50"), .2);
        // Radii too small to reach grow until they do; none at all is a line.
        assertEquals(Math.PI * 50, length("M0 0A1 1 0 0 1 100 0"), .2);
        assertEquals(100, length("M0 0A0 9 0 0 1 100 0"), .01);
    }

    @Test public void refusesWhatIsntAPath() {
        for (String data : new String[] {"", " ", "L1 1", "M", "M1", "M1 1 X", "M0 0 L1", "M0 0 L1 1e", "M0 0 A1 1 0 2 0 5 5",
                "M0 0 Z 5 5", "M0 0 L1e30 0", "M0 0 LNaN 0", "M0 0 L--1 0"}) {
            assertThrows(data, ThemeException.class, () -> SvgPath.parse(data));
        }
    }

    @Test public void aBoxOfAnyShapeLandsOnTheGrid() {
        MotionTheme theme = MotionTheme.parse("{\"version\":1,\"emblem\":{\"path\":\"M0 0H24V12H0Z\",\"box\":[0,0,24,12]}}");
        Path path = new Emblem(theme, null).path;
        RectF bounds = new RectF();
        path.computeBounds(bounds, true);
        assertEquals(new RectF(-100, -50, 100, 50), bounds);
    }
}
