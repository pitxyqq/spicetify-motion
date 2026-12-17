package app.spicetify.extension.spotify.motion;

import android.graphics.Path;
import app.spicetify.extension.spotify.theme.ThemeException;

/** Reads SVG path data: every command, absolute and relative, with SVG's shorthand for numbers. */
final class SvgPath {
    private static final String COMMANDS = "MLHVCSQTAZ";
    private static final float LIMIT = 1e6f;

    private final String data;
    private int at;

    private SvgPath(String data) {
        this.data = data;
    }

    /** Throws ThemeException, saying where, when the data isn't an SVG path. */
    static Path parse(String data) {
        return new SvgPath(data).read();
    }

    private Path read() {
        Path path = new Path();
        float x = 0;
        float y = 0;
        float startX = 0;
        float startY = 0;
        // The last curve's second handle, which S and T mirror.
        float handleX = 0;
        float handleY = 0;
        char command = 0;
        char last = 0;
        for (skip(); at < data.length(); skip()) {
            char next = data.charAt(at);
            if (COMMANDS.indexOf(Character.toUpperCase(next)) >= 0) {
                command = next;
                at++;
            } else if (command == 'M') {
                command = 'L'; // more points after a move are lines
            } else if (command == 'm') {
                command = 'l';
            } else if (command == 0 || command == 'Z' || command == 'z') {
                throw wrong();
            }
            char kind = Character.toUpperCase(command);
            if (last == 0 && kind != 'M') {
                at--; // the mistake is the command itself
                throw wrong();
            }
            boolean relative = kind != command;
            float fromX = relative ? x : 0;
            float fromY = relative ? y : 0;
            switch (kind) {
                case 'M':
                    startX = x = fromX + number();
                    startY = y = fromY + number();
                    path.moveTo(x, y);
                    break;
                case 'L':
                    x = fromX + number();
                    y = fromY + number();
                    path.lineTo(x, y);
                    break;
                case 'H':
                    x = fromX + number();
                    path.lineTo(x, y);
                    break;
                case 'V':
                    y = fromY + number();
                    path.lineTo(x, y);
                    break;
                case 'C':
                case 'S': {
                    boolean mirrored = last == 'C' || last == 'S';
                    float firstX = kind == 'C' ? fromX + number() : mirrored ? 2 * x - handleX : x;
                    float firstY = kind == 'C' ? fromY + number() : mirrored ? 2 * y - handleY : y;
                    handleX = fromX + number();
                    handleY = fromY + number();
                    x = fromX + number();
                    y = fromY + number();
                    path.cubicTo(firstX, firstY, handleX, handleY, x, y);
                    break;
                }
                case 'Q':
                case 'T': {
                    boolean mirrored = last == 'Q' || last == 'T';
                    handleX = kind == 'Q' ? fromX + number() : mirrored ? 2 * x - handleX : x;
                    handleY = kind == 'Q' ? fromY + number() : mirrored ? 2 * y - handleY : y;
                    x = fromX + number();
                    y = fromY + number();
                    path.quadTo(handleX, handleY, x, y);
                    break;
                }
                case 'A': {
                    float radiusX = Math.abs(number());
                    float radiusY = Math.abs(number());
                    float turn = number();
                    boolean large = bit();
                    boolean sweep = bit();
                    float toX = fromX + number();
                    float toY = fromY + number();
                    arc(path, x, y, radiusX, radiusY, Math.toRadians(turn), large, sweep, toX, toY);
                    x = toX;
                    y = toY;
                    break;
                }
                default:
                    path.close();
                    x = startX;
                    y = startY;
                    break;
            }
            last = kind;
        }
        if (last == 0) throw wrong();
        return path;
    }

    private void skip() {
        while (at < data.length() && (data.charAt(at) == ',' || Character.isWhitespace(data.charAt(at)))) at++;
    }

    private boolean digits() {
        int from = at;
        while (at < data.length() && data.charAt(at) >= '0' && data.charAt(at) <= '9') at++;
        return at > from;
    }

    private void sign() {
        if (at < data.length() && (data.charAt(at) == '-' || data.charAt(at) == '+')) at++;
    }

    private float number() {
        skip();
        int from = at;
        sign();
        boolean any = digits();
        if (at < data.length() && data.charAt(at) == '.') {
            at++;
            any |= digits();
        }
        if (!any) throw wrong();
        if (at < data.length() && (data.charAt(at) == 'e' || data.charAt(at) == 'E')) {
            at++;
            sign();
            if (!digits()) throw wrong();
        }
        float value = Float.parseFloat(data.substring(from, at));
        if (!(Math.abs(value) <= LIMIT)) throw wrong();
        return value;
    }

    /** An arc's flag: one digit, which the next number may follow without a space. */
    private boolean bit() {
        skip();
        char flag = at < data.length() ? data.charAt(at) : 0;
        if (flag != '0' && flag != '1') throw wrong();
        at++;
        return flag == '1';
    }

    private ThemeException wrong() {
        return new ThemeException("emblem.path can't be read at character " + (at + 1) + ".");
    }

    /** SVG's arc between two points, as curves of at most a quarter turn. */
    private static void arc(Path path, double x0, double y0, double rx, double ry, double turn, boolean large, boolean sweep,
            double x, double y) {
        if (x0 == x && y0 == y) return;
        if (rx == 0 || ry == 0) {
            path.lineTo((float) x, (float) y);
            return;
        }
        double cos = Math.cos(turn);
        double sin = Math.sin(turn);
        double dx = (x0 - x) / 2;
        double dy = (y0 - y) / 2;
        double x1 = cos * dx + sin * dy;
        double y1 = cos * dy - sin * dx;
        // Radii too small to reach are scaled up, as SVG says.
        double reach = x1 * x1 / (rx * rx) + y1 * y1 / (ry * ry);
        if (reach > 1) {
            rx *= Math.sqrt(reach);
            ry *= Math.sqrt(reach);
        }
        double under = rx * rx * y1 * y1 + ry * ry * x1 * x1;
        double k = Math.sqrt(Math.max(0, (rx * rx * ry * ry - under) / under)) * (large == sweep ? -1 : 1);
        double cx1 = k * rx * y1 / ry;
        double cy1 = -k * ry * x1 / rx;
        double cx = cos * cx1 - sin * cy1 + (x0 + x) / 2;
        double cy = sin * cx1 + cos * cy1 + (y0 + y) / 2;
        double start = Math.atan2((y1 - cy1) / ry, (x1 - cx1) / rx);
        double around = Math.atan2((-y1 - cy1) / ry, (-x1 - cx1) / rx) - start;
        if (sweep && around < 0) around += 2 * Math.PI;
        if (!sweep && around > 0) around -= 2 * Math.PI;
        int pieces = Math.max(1, (int) Math.ceil(Math.abs(around) / (Math.PI / 2) - 1e-6));
        double step = around / pieces;
        double handle = 4 / 3.0 * Math.tan(step / 4);
        for (int i = 0; i < pieces; i++) {
            double a = start + i * step;
            double b = a + step;
            double[] one = {rx * (Math.cos(a) - handle * Math.sin(a)), ry * (Math.sin(a) + handle * Math.cos(a))};
            double[] two = {rx * (Math.cos(b) + handle * Math.sin(b)), ry * (Math.sin(b) - handle * Math.cos(b))};
            double[] end = {rx * Math.cos(b), ry * Math.sin(b)};
            path.cubicTo((float) (cx + cos * one[0] - sin * one[1]), (float) (cy + sin * one[0] + cos * one[1]),
                    (float) (cx + cos * two[0] - sin * two[1]), (float) (cy + sin * two[0] + cos * two[1]),
                    (float) (cx + cos * end[0] - sin * end[1]), (float) (cy + sin * end[0] + cos * end[1]));
        }
    }
}
