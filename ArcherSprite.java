import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;

/**
 * ArcherSprite class
 *
 * Replaces the old static train-character player visual with the new "archer"
 * character sprite that ships in the project as sheet.png / sheet.json.
 *
 * The archer sheet is a grid of equally-sized frames. Reading the real asset
 * metadata (sheet.json) and the actual PNG (576 x 1344 px) gives EXACT geometry,
 * nothing is guessed:
 *   - frame_width = 64, frame_height = 56  -> 9 columns, 24 rows
 *   - each animation occupies four consecutive rows, ordered down, left, right, up
 *   - idle : rows 0-3  (4 frames,  4 fps)
 *   - walk : rows 4-7  (8 frames, 10 fps)
 *   - run  : rows 8-11 (6 frames, 12 fps)
 *   - feet pivot inside every frame = (32, 52) from the top-left of the cell
 *
 * This class only changes the PLAYER's appearance, facing and animation, and adds
 * keyboard control so the directional animations can be seen. The map, camera,
 * enemies, props, levels and every other mechanic live in GamePanel and are NOT
 * touched here. The old train_character.png and PixelSprite.java are left in place.
 *
 * @author Rajvardhan Dutt Sharma
 * @version December 2026
 */
class ArcherSprite implements Sprite {

    // ---- Sheet geometry (from sheet.json / measured from the real PNG) ----
    private static final int FRAME_W = 64;
    private static final int FRAME_H = 56;
    // Feet anchor inside a frame (pivot note: "feet point inside each frame").
    private static final int PIVOT_X = 32;
    private static final int PIVOT_Y = 52;

    // Direction / animation indices. Direction order matches sheet.json's
    // rows map: down, left, right, up.
    private static final int DOWN = 0, LEFT = 1, RIGHT = 2, UP = 3;
    private static final int IDLE = 0, WALK = 1, RUN = 2;

    // Row (within the sheet) for a given animation + direction, and the frame count
    // and fps for each animation. Indexed [anim][dir].
    private static final int[][] ROW = {
            {0, 1, 2, 3},    // idle
            {4, 5, 6, 7},    // walk
            {8, 9, 10, 11}   // run
    };
    private static final int[] FRAMES = {4, 8, 6};   // frames per animation
    private static final int[] FPS = {4, 10, 12};    // playback speed per animation

    // Uniform on-screen size. The whole 64x56 cell is multiplied by ONE factor for
    // both axes, so proportions are preserved exactly (req: never stretched /
    // distorted). Chosen so the archer's on-screen height (~39px) matches the old
    // train-character footprint (300px * 0.13 = 39px), keeping the player's visual
    // scale in the world the same. Tweak this single value to resize.
    private static final double SCALE = 39.0 / FRAME_H; // = 0.696...

    // Movement speeds, in logical world units per second (frame-rate independent).
    // Reduced to exactly 60% of the previous values (95 -> 57, 165 -> 99). The same
    // factor is applied to walk and run, and diagonal movement is normalised in
    // draw(), so the speed is identical in every direction.
    private static final double WALK_SPEED = 57.0;
    private static final double RUN_SPEED = 99.0;

    // ---- Player collision hitbox (logical px, centred on the feet pivot) ----------
    // Deliberately SMALL — only the feet/body contact patch, never the full
    // transparent 45x39 sprite — so the player can walk right up to objects and only
    // stops when its feet actually touch a solid. Half-width and the above/below-feet
    // extents are tuned to the archer's stance.
    private static final double HB_HALF_W = 7.0;  // half hitbox width
    private static final double HB_ABOVE = 8.0;   // hitbox reaches this far above (x,y)
    private static final double HB_BELOW = 3.0;   // ...and this far below (into the feet)

    // Solid obstacle rectangles in WORLD coordinates (buildings, trees, poles, cars,
    // boxes, bins, vending machines, litter). Set once by GamePanel after the world is
    // built; empty until then (collision is then a harmless no-op).
    private java.util.List<Rectangle> solids = java.util.Collections.emptyList();
    public void setSolidRects(java.util.List<Rectangle> rects) {
        this.solids = (rects != null) ? rects : java.util.Collections.<Rectangle>emptyList();
    }

    /* True if a player hitbox centred at world (cx, cy) overlaps any solid rect. */
    private boolean collides(double cx, double cy) {
        if (solids.isEmpty()) {
            return false;
        }
        int left = (int) Math.round(cx - HB_HALF_W);
        int top = (int) Math.round(cy - HB_ABOVE);
        int w = (int) Math.round(HB_HALF_W * 2);
        int h = (int) Math.round(HB_ABOVE + HB_BELOW);
        for (Rectangle s : solids) {
            // Rectangle.intersects treats touching edges as non-overlapping, which is
            // what we want: standing flush against a wall is allowed.
            if (s.intersects(left, top, w, h)) {
                return true;
            }
        }
        return false;
    }

    // Current logical position (world coordinates; caller applies the camera/zoom
    // transform, so the sprite scrolls with the city exactly like before).
    private double x;
    private double y;

    // Facing + movement state.
    private int facing = DOWN;
    // True while at least one movement key is held.
    private boolean shiftDown = false;

    // ---- Movement speed multiplier (Speed-Boost power-up) --------------------
    // 1.0 == the character's normal, un-boosted speed. A power-up temporarily raises
    // this to exactly 1.15 (+15%) and restores it when the boost expires. It scales the
    // integrated speed in draw() only; position, facing, collision and the frozen/level
    // transition behaviour are completely unaffected. Default is the unchanged 1.0.
    private double speedMultiplier = 1.0;

    /* Sets the movement speed multiplier (1.0 == normal). Used by the Speed Boost. */
    public void setSpeedMultiplier(double m) {
        // Guard against a nonsensical / negative factor falling back to no-op territory.
        this.speedMultiplier = (m > 0.0) ? m : 1.0;
    }

    /* Current movement speed multiplier (1.0 when no boost is active). */
    public double getSpeedMultiplier() {
        return speedMultiplier;
    }

    // ---- Gameplay freeze (used by the level-transition fade) ------------------
    // When true the player is frozen: held keys are remembered but movement is NOT
    // integrated this frame, so the character stays put (still drawn, idle-animated).
    // GamePanel toggles this during the Level 1 -> Level 2 fade so the player cannot
    // move, collect or interact while the screen transitions. No other behaviour is
    // affected; releasing the freeze restores normal control immediately.
    private boolean frozen = false;
    public void setFrozen(boolean f) {
        this.frozen = f;
    }
    public boolean isFrozen() {
        return frozen;
    }

    // Frames sliced from the sheet: frames[anim][dir][frameIndex].
    private final BufferedImage[][][] frames = new BufferedImage[3][4][];

    // Wall-clock timing for smooth, fps-accurate animation and movement.
    private long lastNanos = 0L;
    // Fractional position accumulator so sub-pixel movement is never lost.
    private double fx;
    private double fy;

    /*
     * Constructor. Reads the archer sheet once, slices every idle/walk/run frame for
     * all four directions, and records the starting position (the spawn point is the
     * same 700,420 the old player used, so position is preserved).
     */
    public ArcherSprite(String sheetFile, int startX, int startY) {
        this.x = startX;
        this.y = startY;
        this.fx = startX;
        this.fy = startY;

        BufferedImage sheet;
        try {
            sheet = ImageIO.read(new File(sheetFile));
        } catch (IOException e) {
            e.printStackTrace();
            return;
        }

        for (int anim = 0; anim < 3; anim++) {
            for (int dir = 0; dir < 4; dir++) {
                int row = ROW[anim][dir];
                int n = FRAMES[anim];
                frames[anim][dir] = new BufferedImage[n];
                for (int i = 0; i < n; i++) {
                    // Frames run left -> right within a row; the sheet has 9 columns.
                    int sx = i * FRAME_W;
                    int sy = row * FRAME_H;
                    frames[anim][dir][i] = sheet.getSubimage(sx, sy, FRAME_W, FRAME_H);
                }
            }
        }

        // Input is NOT wired here: this sprite only stores held-key state via
        // setHeld(...). GamePanel installs Swing key bindings on itself (the
        // focusable component) and forwards each press/release to this method, so
        // movement works purely through standard Swing input while the window has
        // focus — no KeyListener focus quirks.
    }

    // ---- Keyboard state (set by GamePanel's key bindings) -----------------------
    // direction is one of "up", "down", "left", "right"; down == true while the key
    // is held. The actual motion (smooth continuous movement + diagonal normalisation
    // + facing) is integrated inside draw() from these flags every repaint.
    public void setHeld(String direction, boolean down) {
        switch (direction) {
            case "up": up = down; break;
            case "down": down_ = down; break;
            case "left": left = down; break;
            case "right": right = down; break;
            default: break;
        }
    }

    // Key state (only the directions we care about).
    private boolean up, down_, left, right;

    /*
     * draw(): advances simulation (movement + facing) by real elapsed time, picks the
     * correct animation/direction frame, and blits it anchored on the feet so the
     * character stands on the ground. All in the caller's logical world space.
     */
    @Override
    public void draw(Graphics2D g, double xx, double yy, int frameW, int frameH) {
        long now = System.nanoTime();
        double dt = (lastNanos == 0L) ? 0.0 : (now - lastNanos) / 1_000_000_000.0;
        lastNanos = now;
        // Guard against a pathological huge step (e.g. first frame after pause).
        if (dt > 0.1) {
            dt = 0.1;
        }

        // ---- Movement: compute a (possibly diagonal) velocity, normalise so
        // diagonals are not faster, and integrate with sub-pixel accumulators. ----
        int mx = (right ? 1 : 0) - (left ? 1 : 0);
        int my = (down_ ? 1 : 0) - (up ? 1 : 0);
        // When frozen (level-transition fade) the player integrates no movement and
        // animates as idle, even if movement keys are still physically held. The held
        // key flags are untouched, so control resumes unchanged once unfrozen.
        boolean moving = (mx != 0 || my != 0) && !frozen;

        // The Speed-Boost power-up raises this multiplier to exactly 1.15 (+15%) for a
        // limited time and then restores it to 1.0, so the normal walk/run speeds above
        // are otherwise untouched. Multiplying here scales BOTH walk and run identically
        // while the per-axis diagonal normalisation below keeps direction independent of
        // the multiplier, so every direction still moves at the boosted-but-equal speed.
        double speed = ((shiftDown && moving) ? RUN_SPEED : WALK_SPEED) * speedMultiplier;
        if (moving) {
            double len = Math.hypot(mx, my);
            double stepX = (mx / len) * speed * dt;
            double stepY = (my / len) * speed * dt;

            // Facing follows movement; horizontal wins ties so strafing reads clearly.
            if (mx > 0) facing = RIGHT;
            else if (mx < 0) facing = LEFT;
            else if (my > 0) facing = DOWN;
            else if (my < 0) facing = UP;

            // Per-axis resolution gives SLIDING: try the X move on its own, then the Y
            // move on its own. Moving diagonally into a wall blocks only the blocked
            // axis, so the player slides along it instead of stopping dead. The axes are
            // evaluated against the already-updated fx, so an X step never lets a Y step
            // start from an illegal position.
            double tryX = fx + stepX;
            if (!collides(tryX, fy)) {
                fx = tryX;
            }
            double tryY = fy + stepY;
            if (!collides(fx, tryY)) {
                fy = tryY;
            }
        }

        // ---- Keep the player inside the world bounds (feet must stay in the map). ----
        double minX = PIVOT_X * SCALE;
        double maxX = frameW - PIVOT_X * SCALE;
        double minY = PIVOT_Y * SCALE;
        double maxY = frameH - (FRAME_H - PIVOT_Y) * SCALE;
        if (fx < minX) fx = minX;
        if (fx > maxX) fx = maxX;
        if (fy < minY) fy = minY;
        if (fy > maxY) fy = maxY;
        this.x = fx;
        this.y = fy;

        // ---- Animation selection. ----
        int anim = !moving ? IDLE : ((shiftDown) ? RUN : WALK);
        int n = FRAMES[anim];
        double fps = FPS[anim];
        int idx = (int) ((now / 1_000_000_000.0) * fps) % n;
        BufferedImage frame = frames[anim][facing][idx];

        // ---- Draw scaled with NEAREST neighbour so pixel-art stays crisp and the
        // uniform SCALE guarantees no stretch/distortion in either direction. ----
        Object oldHint = g.getRenderingHint(RenderingHints.KEY_INTERPOLATION);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);

        int drawW = Math.max(1, (int) Math.round(FRAME_W * SCALE));
        int drawH = Math.max(1, (int) Math.round(FRAME_H * SCALE));
        // Anchor: put the feet pivot on the logical (x, y) position.
        int px = (int) Math.round(x - PIVOT_X * SCALE);
        int py = (int) Math.round(y - PIVOT_Y * SCALE);
        g.drawImage(frame, px, py, drawW, drawH, null);

        if (oldHint != null) {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, oldHint);
        }
    }

    @Override
    public double getX() {
        return this.x;
    }

    @Override
    public double getY() {
        return this.y;
    }
}
