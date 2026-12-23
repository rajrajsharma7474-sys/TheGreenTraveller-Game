import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;

/**
 * PowerUp — abstract base for the three collectible power-ups in The Green Traveller:
 * Speed Boost, Regeneration and Eco Shield.
 *
 * Scope of THIS class (and its three subclasses) is intentionally minimal, exactly as
 * required by the current task:
 *   - it loads the power-up's sprite sheet and extracts its FIRST idle frame
 *     (the {@code *-idle-00} cell, which every supplied sheet places at the top-left
 *     origin (0,0) of the PNG), and
 *   - it can be drawn (as a static, camera-locked sprite) and positioned in the world
 *     so the player can WALK INTO it to collect it.
 *
 * It deliberately does NOT implement any special ability (speed change, health regen,
 * damage shield) and does NOT play any animation. Those behaviours will be layered on
 * in a later change. The power-up classes are completely standalone and additive: no
 * existing movement, collision, health, enemy or level code references them, so the
 * game behaves exactly as before until a power-up is actually picked up (which, for
 * now, simply makes it disappear, mirroring how bottles behave).
 *
 * Each subclass only supplies its own sheet path, the exact source-cell size (read from
 * that sheet's {@code .json} "cell"/"frame" metadata — nothing is guessed), a uniform
 * display scale, and a stable kind tag for future ability wiring. Drawing uses
 * nearest-neighbour scaling with a single factor on both axes, so the pixel art is
 * never stretched or distorted.
 *
 * @author Rajvardhan Dutt Sharma
 * @version December 2026
 */
abstract class PowerUp {

    // Ground-contact (foot) anchor in WORLD coordinates. The caller (GamePanel) applies
    // the camera/zoom transform before draw(), so this is in the same space as the
    // player and bottles. The sprite is drawn ABOVE this point (bottom-centre anchored)
    // exactly like the bottles, so its base sits on the ground.
    private final double x;
    private final double y;

    // Uniform on-screen size multiplier for this power-up's source cell. Chosen so the
    // pickups read clearly at the world's pixel scale without overwhelming the player.
    private final double scale;

    // Stable identifier for the kind of power-up (SPEED / REGEN / SHIELD). Used to switch
    // on the type for its ability and its world label.
    private final String kind;

    // Short, human-readable ability label drawn above this power-up in the world so the
    // player understands what it does before collecting it (e.g. "SPEED BOOST +15%").
    private final String label;

    // The single static frame sliced from the sheet (the first idle cell). Null if the
    // PNG could not be read, in which case draw() is a harmless no-op.
    private final BufferedImage frame;

    /*
     * Loads the sheet and slices its first idle frame (cell at 0,0 sized cellW x cellH).
     * The geometry arguments come from each sheet's own .json metadata, so the cropped
     * frame is the exact, undistorted artwork.
     */
    PowerUp(String sheetFile, int cellW, int cellH, double displayScale,
            double x, double y, String kind, String label) {
        this.x = x;
        this.y = y;
        this.scale = displayScale;
        this.kind = kind;
        this.label = label;

        BufferedImage sliced = null;
        try {
            BufferedImage sheet = ImageIO.read(new File(sheetFile));
            if (sheet != null) {
                int cw = Math.min(cellW, sheet.getWidth());
                int ch = Math.min(cellH, sheet.getHeight());
                sliced = sheet.getSubimage(0, 0, cw, ch);
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
        this.frame = sliced;
    }

    // World position (feet / ground anchor) — used for proximity collection and drawing.
    double getX() {
        return this.x;
    }

    double getY() {
        return this.y;
    }

    // Kind tag used to switch on the type for its ability.
    String kind() {
        return this.kind;
    }

    // The short human-readable ability label drawn above this pickup in the world.
    String label() {
        return this.label;
    }

    /*
     * On-screen (world-unit) height of the drawn sprite — the vertical distance from the
     * ground foot anchor (y) up to the top of the image. Exposed so GamePanel can anchor a
     * world label just above the sprite. Returns the scaled frame height, or a small
     * fallback if the image failed to load.
     */
    int drawnHeight() {
        if (frame == null) {
            return 12;
        }
        return Math.max(1, (int) Math.round(frame.getHeight() * scale));
    }

    /*
     * Draws the static first-idle frame bottom-centre-anchored on (x, y) in the caller's
     // current graphics transform (which GamePanel sets to the world/camera space). No
     * animation, no motion, no glow — purely the collectible pickup resting on the ground.
     */
    /*
     * Draws the static (no-bob) idle frame — retained as a thin wrapper so any existing
     * call site keeps compiling. The animated world layer calls the bob overload below.
     */
    void draw(Graphics2D g) {
        draw(g, 0);
    }

    /*
     * Draws the idle frame bottom-centre-anchored on (x, y) but lifted `bobUp` WORLD px
     * above the ground so the caller can animate a gentle vertical float. The sprite is
     * still drawn purely from its single static frame (no external libs): the bobbing is
     * produced by the caller varying `bobUp` over time via the shared world clock. The
     * ground/contact anchor used for collision and collection (x, y) is NEVER changed, so
     * the visual float has zero effect on gameplay — only on where the image is painted.
     */
    void draw(Graphics2D g, int bobUp) {
        if (frame == null) {
            return;
        }
        final int w = Math.max(1, (int) Math.round(frame.getWidth() * scale));
        final int h = Math.max(1, (int) Math.round(frame.getHeight() * scale));
        final int px = (int) Math.round(x) - w / 2;
        final int py = (int) Math.round(y) - h - Math.max(0, bobUp);

        final Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g2.setRenderingHint(RenderingHints.KEY_RENDERING,
                RenderingHints.VALUE_RENDER_QUALITY);
        g2.drawImage(frame, px, py, w, h, null);
        g2.dispose();
    }

    /*
     * On-screen (world-unit) WIDTH of the drawn sprite. Exposed so the caller can centre
     * idle sparkles and the collection burst horizontally on the pickup.
     */
    int drawnWidth() {
        if (frame == null) {
            return 12;
        }
        return Math.max(1, (int) Math.round(frame.getWidth() * scale));
    }
}
