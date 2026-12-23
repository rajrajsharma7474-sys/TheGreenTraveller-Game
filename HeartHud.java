import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;

/**
 * HeartHud
 *
 * Renders the player's hearts as a heads-up display pinned to the
 * <b>bottom-left corner</b> of the window, plus the Game-Over banner.
 *
 * <p>It is a static, stateless helper: all state comes from the
 * {@link HealthModel} that is passed in. It owns no game logic — the number of
 * full / half / empty hearts is computed entirely by
 * {@link HealthModel#hpForHeart(int)}, so the "2 HP per heart, half-heart on
 * each hit" rule lives in exactly one place.</p>
 *
 * <h2>Screen-space usage</h2>
 * Because the hearts must stay fixed to the screen (not follow the world or
 * camera), call {@link #draw(Graphics2D, int, int, HealthModel)} <em>after</em>
 * the world/camera transform has been reset (i.e. after
 * {@code g2.setTransform(oldTransform)} in the panel's
 * {@code paintComponent}). The {@code width}/{@code height} arguments should be
 * the on-screen component size (e.g. {@code getWidth()} / {@code getHeight()},
 * typically 800 &times; 600).</p>
 *
 * <h2>Visuals</h2>
 * Hearts are drawn with pure Java2D ({@link Path2D} bezier heart shape) — no
 * sprite assets are required, but the geometry is isolated in
 * {@link #heartShape(double, double, double)} so a sprite sheet can be dropped
 * in later by swapping {@link #drawHeart}.
 * <ul>
 *   <li><b>Full</b> (2 HP): solid red heart with a glossy highlight.</li>
 *   <li><b>Half</b> (1 HP): left half red, right half empty.</li>
 *   <li><b>Empty</b> (0 HP): dark, hollow socket.</li>
 * </ul>
 * All three slots are always present, evenly spaced, over a translucent plate
 * so they remain clearly visible against any background.
 */
public final class HeartHud {

    // --- layout constants (in screen pixels) -------------------------------

    /** Distance from the left window edge to the start of the heart row. */
    private static final int MARGIN_LEFT = 20;

    /** Distance from the bottom window edge up to the heart row baseline. */
    private static final int MARGIN_BOTTOM = 20;

    /** Width and height of a single heart. */
    private static final int HEART_SIZE = 30;

    /** Horizontal gap between adjacent hearts. */
    private static final int HEART_SPACING = 10;

    // --- colors ------------------------------------------------------------

    private static final Color COLOR_FILL   = new Color(224, 49, 72);   // heart red
    private static final Color COLOR_FILL_DK = new Color(150, 22, 44);  // bottom shading
    private static final Color COLOR_OUTLINE = new Color(40, 8, 14);    // dark rim
    private static final Color COLOR_EMPTY   = new Color(40, 40, 46, 150); // hollow socket
    private static final Color COLOR_HILITE  = new Color(255, 255, 255, 170);
    private static final Color COLOR_PLATE   = new Color(0, 0, 0, 90);

    private HeartHud() {
        // static utility — no instances
    }

    // ======================================================================
    //  Public drawing API
    // ======================================================================

    /**
     * Draws the three heart slots in the bottom-left corner of a
     * {@code width} &times; {@code height} screen, reflecting {@code model}.
     *
     * <p>Safe to call every repaint; it reads the model and nothing else. The
     * heart row fades/blinks subtly while the player is invulnerable so the
     * HUD itself communicates the active i-frame window.</p>
     *
     * @param g      graphics whose transform is already in screen space
     * @param width  on-screen component width
     * @param height on-screen component height
     * @param model  the health state to display
     */
    public static void draw(Graphics2D g, int width, int height, HealthModel model) {
        // Backwards-compatible: the whole component is the viewport.
        draw(g, 0, 0, width, height, model);
    }

    /**
     * Draws the three heart slots in the bottom-left corner of the ACTUAL game
     * viewport rectangle, reflecting {@code model}.
     *
     * <p>The game world is letterboxed inside the window: the world image is
     * blitted at screen position ({@code viewX}, {@code viewY}) with size
     * ({@code viewW}, {@code viewH}), leaving green margins around it. Pinning
     * the HUD to the full component would drop the hearts into that outer margin.
     * This overload anchors them 20px from the viewport's own left and bottom
     * edges so they always sit over the grass/map. The position is still pure
     * screen coordinates (independent of the camera/world transform).</p>
     *
     * @param g     graphics whose transform is already in screen space
     * @param viewX screen x of the viewport rectangle's left edge
     * @param viewY screen y of the viewport rectangle's top edge
     * @param viewW width of the visible game viewport
     * @param viewH height of the visible game viewport
     * @param model the health state to display
     */
    public static void draw(Graphics2D g, int viewX, int viewY,
                            int viewW, int viewH, HealthModel model) {
        if (g == null || model == null) {
            return;
        }

        Object aa = g.getRenderingHint(RenderingHints.KEY_ANTIALIASING);
        Object aat = g.getRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL,
                RenderingHints.VALUE_STROKE_PURE);

        try {
            final int hearts = HealthModel.MAX_HEARTS;
            final int rowWidth = hearts * HEART_SIZE + (hearts - 1) * HEART_SPACING;

            // Anchor to the viewport rectangle, not the whole component, so the
            // hearts sit over the map and never in the letterbox margin.
            final int x0 = viewX + MARGIN_LEFT;
            final int yTop = viewY + viewH - MARGIN_BOTTOM - HEART_SIZE;

            // Translucent rounded plate behind the row for guaranteed contrast.
            int pad = 8;
            Shape plate = new RoundRectangle2D.Double(
                    x0 - pad, yTop - pad,
                    rowWidth + 2 * pad, HEART_SIZE + 2 * pad,
                    14, 14);
            g.setColor(COLOR_PLATE);
            g.fill(plate);

            // Subtle alpha dip during i-frames to echo the player flashing.
            float alpha = model.isInvulnerable() ? 0.65f : 1.0f;
            AlphaComposite before = (AlphaComposite) g.getComposite();
            g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha));
            try {
                for (int slot = 0; slot < hearts; slot++) {
                    int hx = x0 + slot * (HEART_SIZE + HEART_SPACING);
                    drawHeart(g, hx, yTop, HEART_SIZE, model.hpForHeart(slot));
                }
            } finally {
                g.setComposite(before);
            }
        } finally {
            // restore hints we touched
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    aa != null ? aa : RenderingHints.VALUE_ANTIALIAS_DEFAULT);
            if (aat != null) {
                g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, aat);
            }
        }
    }

    /**
     * Draws a single heart at ({@code x}, {@code y}) with the given
     * {@code size} and {@code hp} (0/1/2).
     *
     * @param hp 2 = full, 1 = left-half filled, 0 = empty socket
     */
    static void drawHeart(Graphics2D g, int x, int y, int size, int hp) {
        Shape heart = heartShape(x, y, size);

        // 1) dark outline pass for definition against any background
        g.setColor(COLOR_OUTLINE);
        g.setStroke(new BasicStroke(2.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(heart);

        // 2) empty socket base (always drawn; the fill layers on top)
        g.setColor(COLOR_EMPTY);
        g.fill(heart);

        if (hp <= 0) {
            return; // leave as hollow socket
        }

        // 3) red fill, clipped to left half for a "half heart"
        if (hp == 1) {
            Shape oldClip = g.getClip();
            g.clip(new Rectangle2D.Double(x, y - 1, size / 2.0, size + 2));
            paintFill(g, heart, size);
            g.setClip(oldClip);
        } else {
            paintFill(g, heart, size);
        }

        // 4) re-stroke outline on top so filled hearts keep a crisp rim
        g.setColor(COLOR_OUTLINE);
        g.setStroke(new BasicStroke(2.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(heart);

        // 5) small glossy highlight on the upper-left lobe
        double hr = size * 0.14;
        double hx = x + size * 0.30;
        double hy = y + size * 0.32;
        g.setColor(COLOR_HILITE);
        g.fill(new Ellipse2D.Double(hx, hy, hr, hr * 0.8));
    }

    private static void paintFill(Graphics2D g, Shape heart, int size) {
        // simple two-tone vertical gradient for a little depth
        java.awt.GradientPaint gp = new java.awt.GradientPaint(
                0, 0, COLOR_FILL,
                0, size, COLOR_FILL_DK, true);
        g.setPaint(gp);
        g.fill(heart);
    }

    /**
     * Builds a classic heart silhouette inside the box whose top-left is
     * ({@code x}, {@code y}) and whose side is {@code size}, using cubic
     * bezier lobes and a pointed bottom.
     */
    static Path2D.Double heartShape(double x, double y, double size) {
        double w = size;
        double h = size;
        double top = y + h * 0.28;   // where the two lobes peak

        Path2D.Double p = new Path2D.Double();
        // start at bottom tip
        p.moveTo(x + w * 0.5, y + h);
        // left side up to left lobe
        p.curveTo(
                x + w * 0.05, y + h * 0.62,   // control 1
                x,            top,            // control 2
                x + w * 0.25, top);           // end (left lobe outer base)
        // left lobe over the top to center dip
        p.curveTo(
                x + w * 0.40, top,            // control 1
                x + w * 0.5,  y + h * 0.10,   // control 2
                x + w * 0.5,  y + h * 0.30);  // end (center valley)
        // right lobe from center dip over the top
        p.curveTo(
                x + w * 0.5,  y + h * 0.10,   // control 1
                x + w * 0.60, top,            // control 2
                x + w * 0.75, top);           // end (right lobe inner base)
        // right side down to bottom tip
        p.curveTo(
                x + w,        top,            // control 1
                x + w * 0.95, y + h * 0.62,   // control 2
                x + w * 0.5,  y + h);         // end (bottom tip)
        p.closePath();
        return p;
    }

    // ======================================================================
    //  Game Over banner
    // ======================================================================

    /**
     * Draws a translucent full-screen dim with a centered "GAME OVER" banner.
     *
     * <p>This is purely presentational; it does NOT stop the game loop, restart
     * the game, or clear the {@link HealthModel}. Callers should gate movement
     * and enemy attacks on {@link HealthModel#isGameOver()} and offer a
     * manual, input-driven restart (e.g. a key binding that calls
     * {@link HealthModel#reset()}).</p>
     *
     * @param g      graphics in screen space
     * @param width  component width
     * @param height component height
     * @param model  health model (used to confirm game-over before drawing)
     */
    public static void drawGameOver(Graphics2D g, int width, int height, HealthModel model) {
        if (g == null || model == null || !model.isGameOver()) {
            return;
        }

        Object aa = g.getRenderingHint(RenderingHints.KEY_ANTIALIASING);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        try {
            // dim the whole viewport
            AlphaComposite before = (AlphaComposite) g.getComposite();
            g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.55f));
            g.setColor(new Color(10, 0, 0));
            g.fillRect(0, 0, width, height);
            g.setComposite(before);

            // banner text
            String title = "GAME OVER";
            String subtitle = "Press R to restart";

            Font titleFont = g.getFont().deriveFont(Font.BOLD, 64f);
            Font subFont = g.getFont().deriveFont(Font.PLAIN, 20f);

            g.setFont(titleFont);
            FontMetrics tfm = g.getFontMetrics();
            int tw = tfm.stringWidth(title);
            int tx = (width - tw) / 2;
            int ty = height / 2 - 10;

            // soft shadow, then red title
            g.setColor(new Color(0, 0, 0, 160));
            g.drawString(title, tx + 3, ty + 3);
            g.setColor(new Color(230, 60, 70));
            g.drawString(title, tx, ty);

            g.setFont(subFont);
            FontMetrics sfm = g.getFontMetrics();
            int sw = sfm.stringWidth(subtitle);
            g.setColor(new Color(235, 235, 235));
            g.drawString(subtitle, (width - sw) / 2, ty + 44);
        } finally {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    aa != null ? aa : RenderingHints.VALUE_ANTIALIAS_DEFAULT);
        }
    }

}
