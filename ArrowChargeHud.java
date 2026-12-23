import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.RoundRectangle2D;

/**
 * ArrowChargeHud
 *
 * <p>A small, screen-space pixel-art HUD widget that visualises the player's
 * <b>automatic arrow-attack cooldown</b>. The widget is shaped like a rightward
 * arrow (fletching at the back/left, tip at the front/right). A coloured fill
 * sweeps from the back of the arrow toward its tip as the cooldown recharges;
 * when the arrow is completely filled the player is ready to fire the next
 * auto-shot.</p>
 *
 * <h2>Design constraints</h2>
 * <ul>
 *   <li>Purely presentational. It owns <b>no timer and no game state</b>: the
 *       caller computes the charge fraction (0..1) directly from the actual
 *       attack-cooldown variables, so the visual and the firing logic can never
 *       drift out of sync.</li>
 *   <li>Drawn with crisp integer cell rectangles (nearest-neighbour, no
 *       anti-aliasing on the arrow body) so it reads as pixel art matching the
 *       rest of the game, with a hard dark outline.</li>
 *   <li>Fixed in SCREEN coordinates — anchored to the letterboxed game viewport
 *       passed by the caller so it does not move or scale with the camera, and
 *       positioned to the LEFT of the screen, clear of the heart HUD and the
 *       top-left objective plate.</li>
 * </ul>
 */
public final class ArrowChargeHud {

    // --- grid / pixel-art geometry -----------------------------------------
    // The arrow is defined on a logical CELL GRID. Each occupied cell is painted
    // as a PX x PX screen square, so the whole widget is CELL_W*PX wide and
    // CELL_H*PX tall — crisp, uniform pixel-art blocks.
    private static final int CELL_W = 16;   // columns  (back=0  -> tip=CELL_W-1)
    private static final int CELL_H = 9;    // rows     (centre row = 4)
    private static final int PX = 3;        // screen pixels per art cell (no AA)

    // --- layout -------------------------------------------------------------
    private static final int MARGIN_LEFT = 20;     // viewport left edge -> widget
    private static final int MARGIN_BOTTOM_CLEARANCE = 14; // gap above heart plate
    private static final int PLATE_PAD = 6;        // plate padding around the arrow

    // --- colors -------------------------------------------------------------
    // Empty (uncoded) part of the arrow: dark hollow socket.
    private static final Color COLOR_EMPTY    = new Color(34, 30, 26, 200);
    // Outline: a hard near-black rim for crisp pixel-art definition.
    private static final Color COLOR_OUTLINE  = new Color(12, 10, 9);
    // Charged fill: a saturated acid-green echoing the projectile/arrow theme.
    private static final Color COLOR_FILL     = new Color(96, 214, 84);
    private static final Color COLOR_FILL_TOP = new Color(168, 244, 150); // highlight
    // Ready (fully charged) accent: brighter cyan-green "glint".
    private static final Color COLOR_READY    = new Color(176, 255, 150);
    private static final Color COLOR_PLATE    = new Color(0, 0, 0, 90);
    private static final Color COLOR_LABEL    = new Color(226, 226, 226, 220);

    /** The occupied-cell map of the rightward arrow, generated once. */
    private static final boolean[][] SHAPE = buildArrow();
    /** The hard-outline map (a cell NOT in SHAPE but adjacent to one). */
    private static final boolean[][] OUTLINE = buildOutline(SHAPE);

    private ArrowChargeHud() {
        // static utility — no instances
    }

    /**
     * Draws the arrow cooldown indicator anchored to the left side of the
     * game viewport, sitting ABOVE the heart HUD row.
     *
     * @param g        graphics already in screen space (world transform reset)
     * @param viewX    screen x of the letterboxed viewport's left edge
     * @param viewY    screen y of the letterboxed viewport's top edge
     * @param viewW    width of the visible game viewport
     * @param viewH    height of the visible game viewport
     * @param fraction charge progress in [0,1]; 0 = just fired (empty),
     *                 1 = ready to fire (fully filled). Computed by the caller
     *                 from the real cooldown state.
     * @param pulseMs  monotonically increasing clock (ms) used only for the
     *                 subtle ready-pulse; may be {@code 0} if unused.
     */
    public static void draw(Graphics2D g, int viewX, int viewY, int viewW, int viewH,
                            double fraction, long pulseMs) {
        if (g == null || viewW <= 0 || viewH <= 0) {
            return;
        }
        double frac = fraction;
        if (frac < 0) {
            frac = 0;
        } else if (frac > 1) {
            frac = 1;
        }

        final int arrowW = CELL_W * PX;
        final int arrowH = CELL_H * PX;

        // Anchor to the viewport, on the LEFT, just above the heart plate.
        final int arrowX = viewX + MARGIN_LEFT + PLATE_PAD;
        // Heart row bottom anchor is viewY+viewH-MARGIN_BOTTOM(20)-HEART_SIZE(30);
        // its translucent plate extends ~8px above that. Place our plate's bottom
        // with a clear gap above it so the two never touch.
        final int heartsTop = viewY + viewH - 20 - 30 - 8;
        final int plateH = arrowH + 2 * PLATE_PAD;
        final int plateY = heartsTop - MARGIN_BOTTOM_CLEARANCE - plateH;
        final int plateX = arrowX - PLATE_PAD;
        final int plateW = arrowW + 2 * PLATE_PAD;

        final Graphics2D hud = (Graphics2D) g.create();
        final Composite before = hud.getComposite();
        try {
            // Hard edges: explicitly disable smoothing for the arrow body so the
            // blocks stay crisp. The plate (rounded rect) is drawn with AA first.
            hud.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            hud.setColor(COLOR_PLATE);
            hud.fill(new RoundRectangle2D.Double(
                    plateX, plateY, plateW, plateH + 12, 12, 12));

            hud.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_OFF);

            // How many columns are filled, measured from the BACK (col 0) to the
            // TIP (col CELL_W-1). fraction=1 fills the entire arrow.
            final int fillCol = (int) Math.floor(frac * (CELL_W + 1));
            final boolean ready = frac >= 1.0 - 1e-9;

            // Ready-pulse: a gentle brightness oscillation while fully charged.
            float glow = 1f;
            if (ready) {
                glow = 0.78f + 0.22f * (0.5f + 0.5f * (float) Math.sin(pulseMs / 140.0));
            }

            for (int r = 0; r < CELL_H; r++) {
                for (int c = 0; c < CELL_W; c++) {
                    int sx = arrowX + c * PX;
                    int sy = plateY + PLATE_PAD + r * PX;
                    if (OUTLINE[r][c] && !SHAPE[r][c]) {
                        hud.setColor(COLOR_OUTLINE);
                        hud.fillRect(sx, sy, PX, PX);
                    }
                    if (!SHAPE[r][c]) {
                        continue;
                    }
                    boolean charged = c < fillCol;
                    if (charged) {
                        if (ready) {
                            hud.setColor(COLOR_READY);
                        } else {
                            hud.setColor(COLOR_FILL);
                        }
                        hud.fillRect(sx, sy, PX, PX);
                        // subtle top highlight on the shaft/head top row of fill
                        if (r == 0 || (r > 0 && !SHAPE[r - 1][c])) {
                            hud.setColor(COLOR_FILL_TOP);
                            hud.fillRect(sx, sy, PX, 1);
                        }
                    } else {
                        hud.setColor(COLOR_EMPTY);
                        hud.fillRect(sx, sy, PX, PX);
                    }
                }
            }

            // Small "ARROW" label under the widget so its purpose is unambiguous.
            hud.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            hud.setFont(new Font("SansSerif", Font.BOLD, 9));
            hud.setColor(ready ? COLOR_READY : COLOR_LABEL);
            hud.drawString("ARROW", plateX + 1, plateY + plateH + 12);
        } finally {
            hud.setComposite(before);
            hud.dispose();
        }
    }

    /** The on-screen pixel width of the widget plate (for callers that want it). */
    public static int plateWidth() {
        return CELL_W * PX + 2 * PLATE_PAD;
    }

    // ======================================================================
    //  Pixel-art arrow geometry
    // ======================================================================

    /**
     * Builds the rightward arrow shape on the logical cell grid.
     * Tail/fletching at the left, shaft in the middle, a triangular head at the
     * right whose tip sits at the far-right centre cell.
     */
    private static boolean[][] buildArrow() {
        final int mid = CELL_H / 2;            // centre row
        final int tipCol = CELL_W - 1;         // rightmost column (arrow point)
        final boolean[][] s = new boolean[CELL_H][CELL_W];

        // 1) Fletching (back/left): a flared tail + a short nock block.
        s[mid][0] = true;                      // nock centre
        for (int dr = -2; dr <= 2; dr++) {     // vertical tail edge
            int r = mid + dr;
            if (r >= 0 && r < CELL_H) {
                s[r][0] = true;
            }
        }
        for (int dr = -1; dr <= 1; dr++) {     // second tail column (taper)
            s[mid + dr][1] = true;
        }
        // two angled feather notches for a recognisable fletch silhouette
        s[mid - 2][1] = true;
        s[mid + 2][1] = true;

        // 2) Shaft: from the fletch to the head base, single centre row.
        final int headBase = tipCol - 4;       // where the triangular head begins
        for (int c = 2; c <= headBase; c++) {
            s[mid][c] = true;
        }

        // 3) Head: a right-pointing filled triangle, half-height shrinking to 0
        //    at the tip. Widest at the base (headBase..headBase), one row at tip.
        final int headLen = tipCol - headBase;            // number of head columns
        for (int d = 0; d <= headLen; d++) {
            int c = headBase + d;
            int half = (headLen - d);            // 4..0 -> triangle
            for (int dr = -half; dr <= half; dr++) {
                int r = mid + dr;
                if (r >= 0 && r < CELL_H && c >= 0 && c < CELL_W) {
                    s[r][c] = true;
                }
            }
        }
        return s;
    }

    /**
     * Builds a one-cell-thick outline around the arrow: every empty cell that is
     * 4-neighbour or diagonally adjacent to a shape cell. Painted in the dark rim
     * colour to give crisp pixel-art definition against any background.
     */
    private static boolean[][] buildOutline(boolean[][] shape) {
        final boolean[][] o = new boolean[CELL_H][CELL_W];
        for (int r = 0; r < CELL_H; r++) {
            for (int c = 0; c < CELL_W; c++) {
                if (shape[r][c]) {
                    continue;
                }
                boolean touch = false;
                for (int dr = -1; dr <= 1 && !touch; dr++) {
                    for (int dc = -1; dc <= 1 && !touch; dc++) {
                        if (dr == 0 && dc == 0) {
                            continue;
                        }
                        int nr = r + dr;
                        int nc = c + dc;
                        if (nr >= 0 && nr < CELL_H && nc >= 0 && nc < CELL_W
                                && shape[nr][nc]) {
                            touch = true;
                        }
                    }
                }
                o[r][c] = touch;
            }
        }
        return o;
    }
}
