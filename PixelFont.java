import java.awt.Color;
import java.awt.Graphics2D;

/**
 * PixelFont
 *
 * A tiny, self-contained 5x7 bitmap "retro 8-bit" font used by the in-game HUD
 * (the top-left level-objective line and the level-transition title card). It
 * draws every set bitmap pixel as a solid {@link Graphics2D#fillRect} block of
 * {@code scale}x{@code scale} device pixels, so the glyphs are perfectly blocky
 * and crisp at any size — the same nearest-neighbour, pixel-art aesthetic the
 * game's sprites use — and NEVER the smooth, anti-aliased look of a modern
 * sans-serif font.
 *
 * <p>Stateless utility: only uppercase A-Z, digits 0-9, space and colon are
 * needed by the game text, but a few common punctuation marks are included for
 * safety. Any unmapped character is rendered as a blank cell so drawing never
 * crashes on unexpected text. Coordinates are in the caller's current graphics
 * space; the HUD calls this in pure SCREEN space (after the camera transform is
 * reset) so the text stays pinned to the window.</p>
 *
 * @author Rajvardhan Dutt Sharma
 * @version December 2026
 */
public final class PixelFont {

    /** Width of one glyph cell, in bitmap pixels (5 columns of dots). */
    private static final int GLYPH_W = 5;
    /** Height of one glyph cell, in bitmap pixels (7 rows of dots). */
    private static final int GLYPH_H = 7;
    /** Blank columns inserted between adjacent glyphs, in bitmap pixels. */
    private static final int GAP = 1;

    /** Per-glyph bitmaps: each value is 7 row-strings of 5 chars ('#' = on). */
    private static final java.util.Map<Character, String[]> FONT = buildFont();

    private PixelFont() {
        // static utility — no instances
    }

    /** Pixel width (in device px) the string would occupy at the given scale. */
    public static int width(String s, int scale) {
        if (s == null || s.isEmpty()) {
            return 0;
        }
        final int n = s.length();
        // n cells of (GLYPH_W) plus (n-1) gaps; scale to device px.
        return (n * GLYPH_W + (n - 1) * GAP) * scale;
    }

    /** Pixel height (in device px) of one text line at the given scale. */
    public static int height(int scale) {
        return GLYPH_H * scale;
    }

    /*
     * Draws `text` with its TOP-LEFT corner at (x, y) in the current graphics
     * space. Every lit bitmap pixel becomes a solid `scale`x`scale` rectangle,
     * giving a crisp blocky retro look. Lowercase input is auto-uppercased since
     * the font only ships capitals. No anti-aliasing / smoothing is involved.
     */
    public static void draw(Graphics2D g, String text, int x, int y, int scale,
            Color color) {
        if (text == null || text.isEmpty() || scale < 1) {
            return;
        }
        final Color old = g.getColor();
        g.setColor(color);
        final int advance = (GLYPH_W + GAP) * scale;
        int cx = x;
        for (int i = 0; i < text.length(); i++) {
            final char ch = Character.toUpperCase(text.charAt(i));
            final String[] rows = FONT.get(ch);
            if (rows != null) {
                for (int r = 0; r < GLYPH_H; r++) {
                    final String row = rows[r];
                    for (int c = 0; c < GLYPH_W; c++) {
                        if (row.charAt(c) == '#') {
                            g.fillRect(cx + c * scale, y + r * scale, scale, scale);
                        }
                    }
                }
            }
            cx += advance;
        }
        g.setColor(old);
    }

    /* Builds the 5x7 glyph table. '#' = lit pixel, '.' = blank. */
    private static java.util.Map<Character, String[]> buildFont() {
        final java.util.Map<Character, String[]> m =
                new java.util.HashMap<Character, String[]>();

        put(m, 'A',
            ".###.",
            "#...#",
            "#...#",
            "#####",
            "#...#",
            "#...#",
            "#...#");
        put(m, 'B',
            "####.",
            "#...#",
            "#...#",
            "####.",
            "#...#",
            "#...#",
            "####.");
        put(m, 'C',
            ".###.",
            "#...#",
            "#....",
            "#....",
            "#....",
            "#...#",
            ".###.");
        put(m, 'D',
            "####.",
            "#...#",
            "#...#",
            "#...#",
            "#...#",
            "#...#",
            "####.");
        put(m, 'E',
            "#####",
            "#....",
            "#....",
            "####.",
            "#....",
            "#....",
            "#####");
        put(m, 'F',
            "#####",
            "#....",
            "#....",
            "####.",
            "#....",
            "#....",
            "#....");
        put(m, 'G',
            ".###.",
            "#...#",
            "#....",
            "#.###",
            "#...#",
            "#...#",
            ".###.");
        put(m, 'H',
            "#...#",
            "#...#",
            "#...#",
            "#####",
            "#...#",
            "#...#",
            "#...#");
        put(m, 'I',
            "#####",
            "..#..",
            "..#..",
            "..#..",
            "..#..",
            "..#..",
            "#####");
        put(m, 'J',
            "....#",
            "....#",
            "....#",
            "....#",
            "#...#",
            "#...#",
            ".###.");
        put(m, 'K',
            "#...#",
            "#..#.",
            "#.#..",
            "##...",
            "#.#..",
            "#..#.",
            "#...#");
        put(m, 'L',
            "#....",
            "#....",
            "#....",
            "#....",
            "#....",
            "#....",
            "#####");
        put(m, 'M',
            "#...#",
            "##.##",
            "#.#.#",
            "#.#.#",
            "#...#",
            "#...#",
            "#...#");
        put(m, 'N',
            "#...#",
            "##..#",
            "#.#.#",
            "#..##",
            "#...#",
            "#...#",
            "#...#");
        put(m, 'O',
            ".###.",
            "#...#",
            "#...#",
            "#...#",
            "#...#",
            "#...#",
            ".###.");
        put(m, 'P',
            "####.",
            "#...#",
            "#...#",
            "####.",
            "#....",
            "#....",
            "#....");
        put(m, 'Q',
            ".###.",
            "#...#",
            "#...#",
            "#...#",
            "#.#.#",
            "#..#.",
            ".##.#");
        put(m, 'R',
            "####.",
            "#...#",
            "#...#",
            "####.",
            "#.#..",
            "#..#.",
            "#...#");
        put(m, 'S',
            ".####",
            "#....",
            "#....",
            ".###.",
            "....#",
            "....#",
            "####.");
        put(m, 'T',
            "#####",
            "..#..",
            "..#..",
            "..#..",
            "..#..",
            "..#..",
            "..#..");
        put(m, 'U',
            "#...#",
            "#...#",
            "#...#",
            "#...#",
            "#...#",
            "#...#",
            ".###.");
        put(m, 'V',
            "#...#",
            "#...#",
            "#...#",
            "#...#",
            "#...#",
            ".#.#.",
            "..#..");
        put(m, 'W',
            "#...#",
            "#...#",
            "#...#",
            "#.#.#",
            "#.#.#",
            "##.##",
            "#...#");
        put(m, 'X',
            "#...#",
            "#...#",
            ".#.#.",
            "..#..",
            ".#.#.",
            "#...#",
            "#...#");
        put(m, 'Y',
            "#...#",
            "#...#",
            ".#.#.",
            "..#..",
            "..#..",
            "..#..",
            "..#..");
        put(m, 'Z',
            "#####",
            "....#",
            "...#.",
            "..#..",
            ".#...",
            "#....",
            "#####");

        put(m, '0',
            ".###.",
            "#...#",
            "#..##",
            "#.#.#",
            "##..#",
            "#...#",
            ".###.");
        put(m, '1',
            "..#..",
            ".##..",
            "..#..",
            "..#..",
            "..#..",
            "..#..",
            ".###.");
        put(m, '2',
            ".###.",
            "#...#",
            "....#",
            "...#.",
            "..#..",
            ".#...",
            "#####");
        put(m, '3',
            "####.",
            "....#",
            "....#",
            ".###.",
            "....#",
            "....#",
            "####.");
        put(m, '4',
            "...#.",
            "..##.",
            ".#.#.",
            "#..#.",
            "#####",
            "...#.",
            "...#.");
        put(m, '5',
            "#####",
            "#....",
            "####.",
            "....#",
            "....#",
            "#...#",
            ".###.");
        put(m, '6',
            "..##.",
            ".#...",
            "#....",
            "####.",
            "#...#",
            "#...#",
            ".###.");
        put(m, '7',
            "#####",
            "....#",
            "...#.",
            "..#..",
            ".#...",
            ".#...",
            ".#...");
        put(m, '8',
            ".###.",
            "#...#",
            "#...#",
            ".###.",
            "#...#",
            "#...#",
            ".###.");
        put(m, '9',
            ".###.",
            "#...#",
            "#...#",
            ".####",
            "....#",
            "...#.",
            ".##..");

        put(m, ':',
            ".....",
            "..#..",
            "..#..",
            ".....",
            "..#..",
            "..#..",
            ".....");
        put(m, '.',
            ".....",
            ".....",
            ".....",
            ".....",
            ".....",
            ".##..",
            ".##..");
        put(m, '-',
            ".....",
            ".....",
            ".....",
            "#####",
            ".....",
            ".....",
            ".....");
        put(m, '!',
            "..#..",
            "..#..",
            "..#..",
            "..#..",
            "..#..",
            ".....",
            "..#..");
        put(m, ',',
            ".....",
            ".....",
            ".....",
            ".....",
            "..#..",
            "..#..",
            ".#...");
        put(m, '+',
            ".....",
            "..#..",
            "..#..",
            "#####",
            "..#..",
            "..#..",
            ".....");
        put(m, '%',
            "##..#",
            "##..#",
            "...#.",
            "..#..",
            ".#...",
            "#..##",
            "#..##");
        return m;
    }

    /* Helper: register one glyph from its 7 row-strings. */
    private static void put(java.util.Map<Character, String[]> m, char ch,
            String... rows) {
        m.put(ch, rows);
    }
}
