import javax.swing.*;
import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;

/**
 * GamePanel class.
 * A hand-curated top-down "pixel-art RPG town" spread across a 1600×1200 world:
 * a connected road network (three avenues and three cross-streets) with sidewalks,
 * centre lines and zebra crossings, surrounded by varied blocks of houses, cottages,
 * towers, shops and restaurants, several green parks (two with ponds), benches, lamps,
 * gardens, fences, driveways and footpaths, plus cars parked correctly on the lanes
 * (never blocking intersections or crossings).
 *
 * The world is larger than the 800×600 viewport; a camera follows the player so the
 * visible window scrolls through the full map. All rendering is done with Java2D —
 * no external images or assets for the environment.
 *
 * @author Purdue CS
 * @version December 2026
 */
class GamePanel extends JPanel {
    // The logical WORLD size — the full map extent in world coordinates.
    public static final int WORLD_W = 1600;
    public static final int WORLD_H = 1200;

    // The VIEWPORT size — what the player sees at any moment (matches the window).
    public static final int GAME_W = 800;
    public static final int GAME_H = 600;

    // ============================================================================
    // TEMPORARY INSPECTION TOGGLE — DO NOT SHIP. Flip back to false to restore the
    // normal game camera in one keystroke.
    //
    // ORIGINAL (normal) camera settings, kept here so they are trivial to restore:
    //   • Viewport shown = GAME_W × GAME_H (800 × 600 logical world units)
    //   • Camera CENTRES ON THE PLAYER (sprites.get(0)) and is clamped to the
    //     world: camX in [0, WORLD_W - GAME_W], camY in [0, WORLD_H - GAME_H].
    //   • Zoom = largest uniform scale that fits that 800 × 600 viewport into the
    //     real window: min(pw / GAME_W, ph / GAME_H), letterboxed & centred.
    //
    // When OVERVIEW_MODE is true, ONLY the camera framing is changed so the entire
    // WORLD_W × WORLD_H map is visible at once: the view rectangle becomes the whole
    // world, player-following is disabled (camera pinned to the world's top-left),
    // and the zoom is the uniform scale that fits the whole world into the window.
    // No map objects, world dimensions, positions or gameplay are touched — this is a
    // pure render-time framing override.
    // ============================================================================
    private static final boolean OVERVIEW_MODE = true;

    // A list that contains the sprites to be animated (the player character)
    private final ArrayList<Sprite> sprites;
    // Pre-rendered world background, built once (always at WORLD_W x WORLD_H) and
    // reused every frame. A viewport into this image is blitted to the window.
    private BufferedImage background;

    // ---- Ranitaya "50+ City Essential Assets" building + decoration sprites ----
    // All buildings and most city dressing are drawn from complete PNG sprites that
    // ship in the asset pack (copied into the project-relative assets/city/ folder, so
    // the game runs with the plain `java Main` command and no machine-specific paths).
    // The whole building/decoration system is data-driven: add a PNG, register it in a
    // pool below, and it is automatically eligible for placement — no drawing code to
    // duplicate (requirement 10).
    private static final String ASSET_DIR = "assets/city/";
    // Every building is drawn at a fixed target height while preserving its original
    // width/height ratio, so the whole set reads as one coherent skyline and each
    // footprint is known up front for dense, non-overlapping placement (req. 1, 8).
    private static final Map<String, Integer> BUILD_H = new HashMap<>();
    static {
        BUILD_H.put("build1", 82);
        BUILD_H.put("build2", 80);
        BUILD_H.put("build3", 82);
        BUILD_H.put("build4", 78);
        BUILD_H.put("build5", 64);   // wide, low storefront
        BUILD_H.put("build6", 92);   // large civic tower (block landmark)
        BUILD_H.put("build7", 92);   // slim tall tower
    }
    // Per-category decor scales — all uniform, so no sprite is ever distorted (req. 8).
    private static final double TREE_SCALE = 0.9;
    private static final double DECOR_SCALE = 1.0;
    private static final double TRASH_SCALE = 1.15;
    // Building pools grouped by role, but each pool deliberately MIXES scales so a
    // single block reads as a properly developed town: small/medium homes, wide low
    // storefronts and slim tall towers all sit side by side rather than one isolated
    // type per block. All seven pack buildings (build1..build7) appear across the
    // pools (build6 is the oversized civic landmark dropped separately in tower blocks).
    // Residential: homes + an occasional slim tower for a varied skyline.
    private static final String[] POOL_RESIDENT = {
        "build1", "build2", "build3", "build4", "build7"
    };
    // Commercial: the wide storefront anchors the row but is interleaved with medium
    // and tall buildings so the block is not a wall of identical shops.
    private static final String[] POOL_COMMERCE = {
        "build5", "build2", "build4", "build7", "build1", "build3"
    };
    // Civic/tall: slim and medium towers plus mid blocks, mixed for a dense skyline.
    private static final String[] POOL_TALL = {
        "build7", "build1", "build3", "build2", "build4"
    };
    // build6 is the largest sprite — placed once per civic block as a landmark.
    private static final String LANDMARK_BUILDING = "build6";
    // Foliage pools: all three trees, both bushes, all five plants (req. 2 & 3).
    private static final String[] DECO_TREES = {"tree1", "tree2", "tree3"};
    private static final String[] DECO_BUSH = {"bush1", "bush2"};
    private static final String[] DECO_PLANT = {
        "plant1", "plant2", "plant3", "plant4", "plant5"
    };
    private static final String[] DECO_GREEN = {
        "plant1", "plant2", "plant3", "plant4", "plant5", "bush1", "bush2"
    };
    // Street furniture: all four vending machines, both signs, hydrant, light pole (req. 5).
    private static final String[] DECO_STREET = {
        "vend_beige", "vend_green", "vend_red", "vend_yellow",
        "sign1", "sign2", "hydrant", "lightpole"
    };
    // Litter — decorative for now, kept free of roads/walkways, tagged so a future
    // gameplay pass can make some of it collectible (req. 4).
    private static final String[] DECO_TRASH = {
        "trashbag", "trash_closed", "trash_open", "box_h", "box_v", "box_open"
    };
    // Sub-pools for the additive street-detail pass so each prop type can be placed with
    // its own rules / density rather than drawn from one mixed street pool.
    private static final String[] DETAIL_VEND = {
        "vend_beige", "vend_green", "vend_red", "vend_yellow"
    };
    private static final String[] DETAIL_SIGN = {"sign1", "sign2"};
    private static final String[] DETAIL_HYDRANT = {"hydrant"};
    private static final String[] DETAIL_BIN = {"trash_closed", "trash_open"};
    // Loose litter used to build small believable piles (bags + cardboard boxes).
    private static final String[] DETAIL_PILE = {
        "trashbag", "box_h", "box_v", "box_open"
    };
    // A couple of planters used as tidy entrance dressing alongside trees near buildings.
    private static final String[] DETAIL_PLANter = {"plant1", "plant2", "plant3"};
    // Per-type ground scales (uniform, aspect preserved) — slightly larger than the shared
    // street furniture so hydrants / bins / vending machines read at the right size.
    private static final double VEND_SCALE = 1.05;
    private static final double HYDRANT_SCALE = 1.0;
    private static final double SIGN_SCALE = 1.0;
    private static final double PILE_SCALE = 1.0;
    private static final double BIN_SCALE = TRASH_SCALE;
    // Cache of loaded pack assets (image + tightly-trimmed opaque content box).
    private final Map<String, Pack> packs = new HashMap<>();
    // A protected spawn clearing kept free of buildings/props so the player never starts
    // inside a sprite (requirement 4).
    private static final int SPAWN_X = 700, SPAWN_Y = 420;

    // ---- Terrain sprite sheet (spr_terrain.png) ----
    // The ground (grass) and the park pond (water) are tiled from a real PNG sprite
    // sheet instead of being drawn with flat Java2D fills. The sheet is a grid of 32px
    // autotiles separated by black (= transparent) gutters; only the FULLY-OPAQUE
    // interior "fill" tiles are used here so a continuous surface can be tiled with no
    // gaps, seams or visible black. The exact top-left (x,y) of every seamless tile was
    // located by scanning the sheet's 32px grid for fully-covered, low-variance cells.
    // A full re-scan of the whole 25x25 grid confirmed the sheet contains only GRASS,
    // WATER and DIRT families — there are NO hill/cliff/rock tiles on it — so this pass
    // textures with grass + dirt only; no raised/cliff features are invented.
    private static final String TERRAIN_SHEET = "spr_terrain.png";
    private static final int TILE = 32;
    // Seamless interior GRASS fill tiles (green, ~RGB 76,165,44).
    private static final int[][] GRASS_TILES = {
        {64, 32}, {32, 64}, {64, 64}, {96, 64}, {64, 96}, {416, 96},
        {384, 128}, {416, 128}, {448, 128}, {416, 160}, {64, 352}
    };
    // Seamless interior WATER fill tiles (blue, ~RGB 16,74,141) — several distinct
    // ripple/calm variants so the pond reads naturally rather than as one stamp.
    private static final int[][] WATER_TILES = {
        {192, 160}, {224, 160}, {192, 192}, {224, 192},
        {96, 224}, {128, 224}, {96, 256}, {128, 256},
        {160, 224}, {192, 224}, {160, 256}, {192, 256},
        {224, 224}, {256, 224}, {224, 256}, {256, 256}
    };
    // Seamless interior DIRT fill tiles (warm brown soil, ~RGB 94,39,10). The whole sheet
    // was re-scanned: the overwhelming majority of dirt cells are autotile EDGE pieces
    // that are only partially covered and carry transparent gutters, so tiling them would
    // show seams/black. Exactly two dirt cells are fully opaque (coverage 1024/1024) and
    // therefore safe to tile edge-to-edge; both are the same subtle soil texture.
    private static final int[][] DIRT_TILES = {
        {160, 352}, {32, 224}
    };
    // Cached 32x32 sub-images sliced from the sheet, built once per world build.
    private BufferedImage[] grassTiles;
    private BufferedImage[] waterTiles;
    private BufferedImage[] dirtTiles;

    // ---- Road / pavement sprite sheet (Tileset.png) ----
    // The asphalt surface of every road and the grey pavement (sidewalk) bands are now
    // tiled from the new 32px "Tileset.png" instead of flat Java2D fills. The sheet is a
    // 10x7 grid of 32px tiles. Only the tiles that actually depict asphalt (a dark,
    // subtly-noisy surface) and grey pavement are used; the green grass and orange dirt
    // tiles on the sheet are deliberately ignored (no unrelated assets are substituted).
    //  Asphalt surface tile (dark, flat ~RGB 44,50,59). We use only the clean cell r0c6:
    //  the neighbouring asphalt cells r0c7/r0c8 are otherwise identical to it but each has
    //  a baked-in WHITE line (RGB 233,233,233) along one edge that tiles across the road as
    //  an unwanted marking, so they are intentionally not used.
    private static final String TILESET_SHEET = "Tileset.png";
    private static final int[][] ROAD_TILES = {
        {192, 0}
    };
    //  Grey pavement tile (~RGB 174,181,191) used for the sidewalks. We use only the
    //  flat, clean pavement cell r1c8: the neighbouring textured cell (r1c9) contains a
    //  few stray GREEN speckles left over from the atlas, which would litter the
    //  sidewalks with dots, so it is intentionally not used.
    private static final int[][] WALK_TILES = {
        {256, 32}
    };
    private BufferedImage[] roadTiles;
    private BufferedImage[] walkTiles;

    // ---- Car sprites (Red/Blue/Green Car.png) ----
    // Each car PNG is a 128x128 canvas with large transparent margins; the opaque artwork
    // is ~65x34 and drawn with the LONG axis horizontal. We trim to the opaque box and,
    // for vertical roads, rotate 90 degrees so the long axis runs along the road. Uniform
    // scaling keeps the original proportions, and the trim removes the transparent margins
    // so the visible car lands at the intended size and centre.
    private static final String[] CAR_KEYS = {"red", "blue", "green"};
    private static final String[] CAR_FILES = {
        "Red Car.png", "Blue Car.png", "Green Car.png"
    };
    /* World-facing heading of a car (screen +x right, +y down). Each car sprite's NATIVE
       front points LEFT (west) - verified independently per PNG by comparing bright
       headlight pixels (front) against red taillight pixels (rear): Red/Blue/Green all show
       the headlight cluster on the left edge. The renderer rotates the native (west) sprite
       into place, so no per-sprite special-casing is required. */
    private static final int HEADING_EAST = 0;   // horizontal, facing right
    private static final int HEADING_SOUTH = 1;  // vertical, facing down
    private static final int HEADING_WEST = 2;   // horizontal, facing left (native)
    private static final int HEADING_NORTH = 3;  // vertical, facing up
    private final Map<String, CarSprite> carSprites = new HashMap<>();
    private BufferedImage[] carImages;
    private int[] carLong;
    private int[] carShort;

    // ---- Road geometry for the 1600×1200 world ----
    // Greenway: the main vertical avenue (centre)
    private final int v1x = 776, v1w = 56;
    // Cedar Boulevard: second vertical road (left)
    private final int v2x = 400, v2w = 40;
    // Birch Street: third vertical road (right)
    private final int v3x = 1200, v3w = 40;
    // River Road: the main horizontal avenue (centre)
    private final int h1y = 576, h1w = 56;
    // Market Path: upper horizontal street
    private final int h2y = 260, h2w = 32;
    // Garden Lane: lower horizontal street
    private final int h3y = 880, h3w = 32;
    // Sidewalk (pavement) half-thickness on every street
    private final int side = 14;

    // Half-extent by which the dashed centre lines are suppressed around every junction so
    // the yellow never runs underneath a zebra crossing. It must reach past the outer edge
    // of the crosswalk band on each approach: gap (4) + depth (12) = 16, plus a 2px asphalt
    // margin so the dashes stay clearly separated from the stripes.
    private static final int XW_CLEAR = 18;

    // Everything that physically occupies the ground (buildings, pond, props). Used to
    // guarantee trees / benches / decorations / cars never overlap a building or each other.
    private final ArrayList<Rectangle> occupied = new ArrayList<>();
    // Road + sidewalk bands: areas that ground props must keep clear of.
    private final ArrayList<Rectangle> roadKeep = new ArrayList<>();
    // Building door positions, used to draw short entrance footpaths to the kerb.
    private final ArrayList<int[]> entrances = new ArrayList<>();
    // Hard blockers (building footprints + ponds) that footpaths must route around.
    private final ArrayList<Rectangle> barriers = new ArrayList<>();
    // Every built/green block with its theme, recorded as blocks are drawn so the
    // additive street-detail pass (decorateCity) can apply per-zone densities without
    // re-deriving the layout. Bookkeeping only — it changes nothing about how a block
    // is drawn and consumes no randomness, so existing placement is byte-identical.
    private final ArrayList<BlockRef> blocks = new ArrayList<>();

    public GamePanel(Color color) {
        sprites = new ArrayList<>();
        setFocusable(true);
        setBackground(color);

        // Sets a basic timer that calls repaint on a fixed interval
        new Timer(64, e -> {
            repaint();
        }).start();
    }

    // Method to add sprites to the game panel
    public void addSprite(Sprite s) {
        this.sprites.add(s);
    }

    // Draws a viewport-sized window into the pre-rendered world, centred on the
    // player's position and scaled uniformly to fit the real window (letterboxed).
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);

        // The world is built ONCE at the logical 1600×1200 size
        if (background == null) {
            rebuildBackground();
        }
        int pw = getWidth();
        int ph = getHeight();
        if (pw <= 0 || ph <= 0) {
            return;
        }

        // The world-space rectangle currently shown through the window. Normally this
        // is the GAME_W × GAME_H viewport; in temporary overview mode it is the whole map.
        int viewW = GAME_W;
        int viewH = GAME_H;
        int camX = 0, camY = 0;

        if (OVERVIEW_MODE) {
            // ---- TEMPORARY: frame the ENTIRE world, no player-follow, zoom to fit ----
            // Pin the camera to the world's top-left and expand the view rectangle to
            // cover all of WORLD_W × WORLD_H so nothing is cropped. This only affects
            // what is shown — it does not move the player or change any game state.
            viewW = WORLD_W;
            viewH = WORLD_H;
            camX = 0;
            camY = 0;
        } else {
            // ---- ORIGINAL camera: centre the viewport on the first sprite (player) ----
            if (!sprites.isEmpty()) {
                Sprite player = sprites.get(0);
                camX = (int) (player.getX() - GAME_W / 2.0);
                camY = (int) (player.getY() - GAME_H / 2.0);
            }
            // Clamp so the viewport never goes outside the world bounds
            camX = Math.max(0, Math.min(WORLD_W - GAME_W, camX));
            camY = Math.max(0, Math.min(WORLD_H - GAME_H, camY));
        }

        // Largest uniform scale that keeps the current view rectangle visible (no crop).
        double scale = Math.min((double) pw / viewW, (double) ph / viewH);
        int drawW = (int) Math.round(viewW * scale);
        int drawH = (int) Math.round(viewH * scale);
        // Centre the view; any leftover space stays as the letterbox
        int offsetX = (pw - drawW) / 2;
        int offsetY = (ph - drawH) / 2;

        Graphics2D g2 = (Graphics2D) g;
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_BILINEAR);

        // Blit the visible portion of the world, scaled + centred
        if (background != null) {
            g2.drawImage(background,
                    offsetX, offsetY, offsetX + drawW, offsetY + drawH,
                    camX, camY, camX + viewW, camY + viewH,
                    null);
        }

        // Draw sprites through the same camera + scale transform so they stay
        // aligned with the background.
        AffineTransform old = g2.getTransform();
        g2.translate(offsetX, offsetY);
        g2.scale(scale, scale);
        g2.translate(-camX, -camY);
        for (Sprite s : sprites) {
            s.draw(g2, s.getX(), s.getY(), WORLD_W, WORLD_H);
        }
        g2.setTransform(old);
    }

    /*
     * Renders the whole world into an offscreen image once so the (expensive) detail
     * work never runs per frame. Layer order:
     *   1. natural grass ground base
     *   2. road network: pavement, asphalt, kerbs, centre lines, zebra crossings
     *   3. blocks: residential / commercial / tower / park / pond, each filled with
     *      buildings, greenery, benches, lamps, gardens, fences, driveways (overlap-checked)
     *   4. footpaths linking building entrances out to the sidewalks
     *   5. cars parked correctly within the lanes (never on intersections / crossings)
     */
    private void rebuildBackground() {
        // Always build at the FULL world resolution, independent of the window size
        int w = WORLD_W;
        int h = WORLD_H;

        background = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D bg = background.createGraphics();
        bg.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        // Fixed seed keeps the world identical between rebuilds (no flicker, easy to tune)
        Random rnd = new Random(20261205L);

        occupied.clear();
        roadKeep.clear();
        entrances.clear();
        barriers.clear();
        packs.clear();

        // Load the terrain sprite sheet and slice out the seamless grass + water tiles.
        loadTerrain();
        // Load the new road/pavement tileset + the car sprites.
        loadRoadTiles();
        loadCars();

        // Reserve a protected spawn clearing (kept clear of buildings/props) around the
        // player's start so they never begin inside a building sprite.
        int spawnPad = 60;
        occupied.add(new Rectangle(SPAWN_X - spawnPad, SPAWN_Y - spawnPad,
                spawnPad * 2, spawnPad * 2));
        barriers.add(new Rectangle(SPAWN_X - spawnPad / 2, SPAWN_Y - spawnPad / 2,
                spawnPad, spawnPad));

        // Keep every road+sidewalk band clear for props
        roadKeep.add(new Rectangle(v1x - v1w / 2 - side, 0, v1w + 2 * side, h));  // Greenway
        roadKeep.add(new Rectangle(v2x - v2w / 2 - side, 0, v2w + 2 * side, h));  // Cedar Blvd
        roadKeep.add(new Rectangle(v3x - v3w / 2 - side, 0, v3w + 2 * side, h));  // Birch St
        roadKeep.add(new Rectangle(0, h1y - h1w / 2 - side, w, h1w + 2 * side));  // River Road
        roadKeep.add(new Rectangle(0, h2y - h2w / 2 - side, w, h2w + 2 * side));  // Market Path
        roadKeep.add(new Rectangle(0, h3y - h3w / 2 - side, w, h3w + 2 * side));  // Garden Lane

        // ---- 1. Grass ground base ----
        drawGrassBase(bg, w, h, rnd);

        // ---- 2. Road network ----
        drawPavement(bg, w, h);
        drawAsphaltAndMarkings(bg, w, h);
        drawCrosswalks(bg);

        // ---- 3. Blocks (16 blocks in a 4×4 grid) ----
        // Each rectangle is routed through block(), a pure bookkeeping wrapper that also
        // records the block + its theme for the additive street-detail pass. It consumes
        // no randomness and returns the identical Rectangle, so every existing building,
        // road, pond, prop and car keeps its exact position.
        // Row 0 — above Market Path
        drawPark(bg, block("park", 6, 6, 352, 218), rnd, true);
        drawFillBlock(bg, block("garden", 442, 6, 284, 218), rnd, "garden");
        drawFillBlock(bg, block("res", 826, 6, 332, 218), rnd, "res");
        drawFillBlock(bg, block("com", 1242, 6, 352, 218), rnd, "com");

        // Row 1 — between Market Path and River Road
        drawFillBlock(bg, block("com", 6, 298, 352, 230), rnd, "com");
        drawPark(bg, block("park", 442, 298, 284, 230), rnd, true);
        drawFillBlock(bg, block("tower", 826, 298, 332, 230), rnd, "tower");
        drawFillBlock(bg, block("garden", 1242, 298, 352, 230), rnd, "garden");

        // Row 2 — between River Road and Garden Lane
        drawFillBlock(bg, block("res", 6, 626, 352, 218), rnd, "res");
        drawFillBlock(bg, block("garden", 442, 626, 284, 218), rnd, "garden");
        drawFillBlock(bg, block("com", 826, 626, 332, 218), rnd, "com");
        drawPark(bg, block("park", 1242, 626, 352, 218), rnd, false);

        // Row 3 — below Garden Lane
        drawFillBlock(bg, block("tower", 6, 918, 352, 276), rnd, "tower");
        drawFillBlock(bg, block("res", 442, 918, 284, 276), rnd, "res");
        drawPark(bg, block("park", 826, 918, 332, 276), rnd, false);
        drawFillBlock(bg, block("com", 1242, 918, 352, 276), rnd, "com");

        // ---- 4. Entrance footpaths ----
        // The pale vertical door->kerb footpaths used to cut straight through the
        // building blocks (most visibly down the right-hand side), cluttering the
        // layout. They are intentionally no longer drawn. The road network, sidewalks,
        // intersections, pedestrian crossings and the park circular walking paths are
        // all drawn by separate routines and remain unchanged.
        // drawEntrancePaths(bg);

        // ---- 5. Cars ----
        drawCars(bg);

        // ---- 6. Additive street details + extra trees (pure overlay pass) ----
        // Runs LAST so it can never displace any building, road, pond, prop or car above.
        // It uses its own seeded Random and only DRAWS extra PNG sprites on top of the
        // finished world, each vetted against every existing footprint and road band.
        decorateCity(bg);

        bg.dispose();
    }

    /* Records a block rectangle together with its theme for the additive pass below.
       Pure bookkeeping: returns the same Rectangle and consumes no randomness. */
    private Rectangle block(String theme, int x, int y, int w, int h) {
        Rectangle r = new Rectangle(x, y, w, h);
        blocks.add(new BlockRef(r, theme));
        return r;
    }

    /* A block and its theme, kept for the decorateCity overlay pass. */
    private static class BlockRef {
        final Rectangle rect;
        final String theme;
        BlockRef(Rectangle rect, String theme) {
            this.rect = rect;
            this.theme = theme;
        }
    }

    /* ===================== OCCUPANCY / PLACEMENT HELPERS ===================== */

    /* Does r (expanded by pad) overlap any occupied object? */
    private boolean overlaps(Rectangle r, int pad) {
        for (Rectangle o : occupied) {
            if (r.intersects(new Rectangle(o.x - pad, o.y - pad,
                    o.width + 2 * pad, o.height + 2 * pad))) {
                return true;
            }
        }
        return false;
    }

    /* Does r (expanded by pad) sit on a road / sidewalk band? */
    private boolean onRoad(Rectangle r, int pad) {
        for (Rectangle b : roadKeep) {
            if (r.intersects(new Rectangle(b.x - pad, b.y - pad,
                    b.width + 2 * pad, b.height + 2 * pad))) {
                return true;
            }
        }
        return false;
    }

    /* Register a placeable object only if it clears everything else. */
    private boolean tryPlace(Rectangle r, int pad) {
        if (overlaps(r, pad) || onRoad(r, pad)) {
            return false;
        }
        occupied.add(r);
        return true;
    }

    /* Pick a ground point inside [x,y,w,h] that is clear of props and roads. */
    private int[] pickOpen(int x, int y, int w, int h, int pad, Random rnd, String type) {
        int pw = Math.max(6, pad * 2);
        for (int t = 0; t < 40; t++) {
            int px = x + rnd.nextInt(Math.max(1, w));
            int py = y + rnd.nextInt(Math.max(1, h));
            Rectangle cand = new Rectangle(px - pw / 2, py - pw, pw, pw + pad);
            if (!overlaps(cand, 1) && !onRoad(cand, 1)) {
                occupied.add(cand); // reserve so later props don't collide
                return new int[]{px, py};
            }
        }
        return null;
    }

    /* ===================== GROUND ===================== */

    /* ---- The natural grass ground base, now tiled from the terrain sheet ---- */
    private void drawGrassBase(Graphics2D bg, int w, int h, Random rnd) {
        // Fill the whole world with the sheet's seamless interior grass tiles. Only
        // fully-opaque tiles are used, so there are no gaps, seams or black gutters,
        // and the deterministic per-cell pick avoids an obvious repeating pattern.
        tileRegion(bg, 0, 0, w, h, grassTiles);
    }

    /* ---- A tidy, lush lawn for parks / gardens / front yards (also sheet grass) ---- */
    private void drawLawn(Graphics2D bg, Rectangle r, Random rnd) {
        if (r.width <= 0 || r.height <= 0) {
            return;
        }
        tileRegion(bg, r.x, r.y, r.x + r.width, r.y + r.height, grassTiles);
    }

    /*
     * Texture cultivated garden ground with natural clumps of bare soil. Works on a 64px
     * macro grid (2x2 dirt tiles per patch): a deterministic hash of the macro cell marks
     * roughly a third of patches as soil beds, the rest stay grass, so the dirt reads as
     * deliberate planting beds rather than a random per-tile scatter. Each soil patch is
     * tiled from the fully-opaque sheet dirt tiles (no gaps/seams) and is CLIPPED to the
     * block rectangle so it can never bleed onto an adjacent sidewalk or road. The routine
     * is purely hash-driven — it consumes none of the shared Random — so every tree, bush,
     * sign and seat keeps its exact prior position.
     */
    private void drawSoilBeds(Graphics2D bg, Rectangle blk) {
        if (dirtTiles == null || dirtTiles.length == 0 || blk.width <= 0 || blk.height <= 0) {
            return;
        }
        final int MACRO = TILE * 2; // 64px soil patches
        int mx0 = Math.floorDiv(blk.x, MACRO);
        int my0 = Math.floorDiv(blk.y, MACRO);
        int mx1 = Math.floorDiv(blk.x + blk.width - 1, MACRO);
        int my1 = Math.floorDiv(blk.y + blk.height - 1, MACRO);
        Graphics2D g2 = (Graphics2D) bg.create();
        g2.setClip(new Rectangle(blk.x, blk.y, blk.width, blk.height));
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        for (int my = my0; my <= my1; my++) {
            for (int mx = mx0; mx <= mx1; mx++) {
                // ~1 in 3 macro cells becomes a soil bed; deterministic across rebuilds.
                if (Math.floorMod(tileHash(mx * 31 + 7, my * 17 + 11), 3) != 0) {
                    continue;
                }
                int px0 = mx * MACRO;
                int py0 = my * MACRO;
                for (int dy = 0; dy < 2; dy++) {
                    for (int dx = 0; dx < 2; dx++) {
                        int cx = (px0 + dx * TILE) / TILE;
                        int cy = (py0 + dy * TILE) / TILE;
                        BufferedImage t = dirtTiles[
                                Math.floorMod(tileHash(cx, cy), dirtTiles.length)];
                        g2.drawImage(t, cx * TILE, cy * TILE, cx * TILE + TILE,
                                cy * TILE + TILE, 0, 0, TILE, TILE, null);
                    }
                }
            }
        }
        g2.dispose();
    }

    /*
     * Load spr_terrain.png once and slice out the 32x32 seamless interior tiles listed
     * in GRASS_TILES / WATER_TILES. Black sheet gutters are never used: only the fully
     * opaque interior tiles are extracted, so tiling a region can never show black or a
     * gap. If the sheet is missing we log and leave the caches null; callers then fall
     * back to a flat fill so the world still renders.
     */
    private void loadTerrain() {
        grassTiles = null;
        waterTiles = null;
        dirtTiles = null;
        BufferedImage sheet = null;
        try {
            sheet = ImageIO.read(new File(TERRAIN_SHEET));
        } catch (IOException e) {
            System.err.println("Could not load terrain sheet: " + TERRAIN_SHEET
                    + " (" + e.getMessage() + ")");
        }
        if (sheet == null) {
            return;
        }
        grassTiles = sliceTiles(sheet, GRASS_TILES);
        waterTiles = sliceTiles(sheet, WATER_TILES);
        dirtTiles = sliceTiles(sheet, DIRT_TILES);
    }

    /* Copy each (x,y) location from the sheet into a 32x32 TYPE_INT_ARGB tile image. */
    private BufferedImage[] sliceTiles(BufferedImage sheet, int[][] locs) {
        BufferedImage[] out = new BufferedImage[locs.length];
        for (int i = 0; i < locs.length; i++) {
            int x = locs[i][0];
            int y = locs[i][1];
            BufferedImage t = new BufferedImage(TILE, TILE, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = t.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                    RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            g.drawImage(sheet, 0, 0, TILE, TILE, x, y, x + TILE, y + TILE, null);
            g.dispose();
            out[i] = t;
        }
        return out;
    }

    /*
     * Tile a world-space rectangle [x0,y0)..[x1,y1) edge-to-edge with the given set of
     * seamless interior tiles. A cheap integer hash of the global cell coordinate picks
     * a tile per cell, so neighbouring cells differ (no obvious repeated block pattern)
     * while staying perfectly deterministic across rebuilds (no flicker). Tiles are
     * aligned to a world grid anchored at (0,0) so adjacent regions (lawn vs base) share
     * the same cell boundaries and merge without seams.
     */
    private void tileRegion(Graphics2D g, int x0, int y0, int x1, int y1,
            BufferedImage[] tiles) {
        if (tiles == null || tiles.length == 0) {
            g.setColor(new Color(76, 165, 44));
            g.fillRect(x0, y0, x1 - x0, y1 - y0);
            return;
        }
        int cx0 = Math.floorDiv(x0, TILE);
        int cy0 = Math.floorDiv(y0, TILE);
        int cx1 = Math.floorDiv(x1 - 1, TILE);
        int cy1 = Math.floorDiv(y1 - 1, TILE);
        Graphics2D g2 = (Graphics2D) g.create();
        // Clip to the exact region so a full 32px grass cell can never bleed past the
        // block edge onto an adjacent road/sidewalk band (which would overwrite pavement).
        g2.setClip(new Rectangle(x0, y0, x1 - x0, y1 - y0));
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        for (int cy = cy0; cy <= cy1; cy++) {
            for (int cx = cx0; cx <= cx1; cx++) {
                BufferedImage t = tiles[Math.floorMod(tileHash(cx, cy), tiles.length)];
                g2.drawImage(t, cx * TILE, cy * TILE, cx * TILE + TILE, cy * TILE + TILE,
                        0, 0, TILE, TILE, null);
            }
        }
        g2.dispose();
    }

    /* Deterministic 2D hash so tile choice varies by cell but is stable per build. */
    private int tileHash(int cx, int cy) {
        int h = cx * 73856093 ^ cy * 19349663;
        h ^= (h >>> 13);
        h *= 1274126177;
        return h ^ (h >>> 16);
    }

    /*
     * Tile a world-space rectangle [x0,y0)..[x1,y1) edge-to-edge with the given seamless
     * tiles, CLIPPED to the rectangle so a full 32px tile never bleeds past the band edge
     * onto grass. This keeps road/sidewalk edges crisp while the interior merges
     * seamlessly. Because the cell grid is anchored at world (0,0), overlapping vertical
     * and horizontal bands select the SAME tile for the shared corner cell, so sidewalks
     * wrap continuously around every intersection with no gaps or hard edges. If the
     * tile set is missing we fall back to a flat `fallback` colour fill.
     */
    private void tileRegionCol(Graphics2D g, int x0, int y0, int x1, int y1,
            BufferedImage[] tiles, Color fallback) {
        if (tiles == null || tiles.length == 0) {
            g.setColor(fallback);
            g.fillRect(x0, y0, x1 - x0, y1 - y0);
            return;
        }
        int cx0 = Math.floorDiv(x0, TILE);
        int cy0 = Math.floorDiv(y0, TILE);
        int cx1 = Math.floorDiv(x1 - 1, TILE);
        int cy1 = Math.floorDiv(y1 - 1, TILE);
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setClip(new Rectangle(x0, y0, x1 - x0, y1 - y0));
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        for (int cy = cy0; cy <= cy1; cy++) {
            for (int cx = cx0; cx <= cx1; cx++) {
                BufferedImage t = tiles[Math.floorMod(tileHash(cx, cy), tiles.length)];
                g2.drawImage(t, cx * TILE, cy * TILE, cx * TILE + TILE, cy * TILE + TILE,
                        0, 0, TILE, TILE, null);
            }
        }
        g2.dispose();
    }

    /*
     * Load the new Tileset.png and slice out the asphalt ROAD tiles and grey PAVEMENT
     * tiles. If the sheet is missing we log and leave the caches null; the road and
     * sidewalk routines then fall back to flat fills so the world still renders.
     */
    private void loadRoadTiles() {
        roadTiles = null;
        walkTiles = null;
        BufferedImage sheet = null;
        try {
            sheet = ImageIO.read(new File(TILESET_SHEET));
        } catch (IOException e) {
            System.err.println("Could not load tileset sheet: " + TILESET_SHEET
                    + " (" + e.getMessage() + ")");
        }
        if (sheet == null) {
            return;
        }
        roadTiles = sliceTiles(sheet, ROAD_TILES);
        walkTiles = sliceTiles(sheet, WALK_TILES);
    }

    /* ---- Pavement (sidewalks): a continuous grey-pavement band on BOTH sides of every
           road, tiled from the new Tileset.png. Each road's band spans the asphalt width
           plus the sidewalk depth (side) on each edge, running the full extent of the map.
           Because vertical and horizontal bands are laid over the same global 32px tile
           grid, they merge seamlessly at every crossing: the corners of each intersection
           stay pavement (sidewalk wraps around it) and there are no gaps or hard edges. ---- */
    private void drawPavement(Graphics2D bg, int w, int h) {
        int[] vx = {v1x, v2x, v3x};
        int[] vw = {v1w, v2w, v3w};
        int[] hy = {h1y, h2y, h3y};
        int[] hw = {h1w, h2w, h3w};
        for (int i = 0; i < vx.length; i++) {
            tileRegionCol(bg, vx[i] - vw[i] / 2 - side, 0,
                    vx[i] + vw[i] / 2 + side, h, walkTiles, new Color(174, 181, 191));
        }
        for (int i = 0; i < hy.length; i++) {
            tileRegionCol(bg, 0, hy[i] - hw[i] / 2 - side,
                    w, hy[i] + hw[i] / 2 + side, walkTiles, new Color(174, 181, 191));
        }
    }

    /* ---- Asphalt bands (tiled from the new tileset), kerbs and dashed centre lines
           (broken at junctions). The road LAYOUT (centres, widths) is unchanged; only the
           surface is now drawn with asphalt tiles. Vertical bands are tiled first and the
           horizontal bands are tiled over them, so each intersection becomes a continuous
           asphalt region and the kerb/centre-line breaks below keep every crossing clean. ---- */
    private void drawAsphaltAndMarkings(Graphics2D bg, int w, int h) {
        Color asphalt = new Color(49, 55, 64);
        Color kerb = new Color(132, 132, 126);
        int[] vx = {v1x, v2x, v3x};
        int[] vw = {v1w, v2w, v3w};
        int[] hy = {h1y, h2y, h3y};
        int[] hw = {h1w, h2w, h3w};
        for (int i = 0; i < vx.length; i++) {
            tileRegionCol(bg, vx[i] - vw[i] / 2, 0, vx[i] + vw[i] / 2, h,
                    roadTiles, asphalt);
        }
        for (int i = 0; i < hy.length; i++) {
            tileRegionCol(bg, 0, hy[i] - hw[i] / 2, w, hy[i] + hw[i] / 2,
                    roadTiles, asphalt);
        }

        // kerb edge highlight on the main avenues, broken at every junction so the
        // kerb stops at the intersecting road's asphalt rather than crossing it.
        // Bands are scanned by nearest-edge so the unsorted hy/vx arrays stay correct.
        bg.setColor(kerb);
        int cur = 0;
        while (cur < h) {
            int[] gap = nearestBand(hy, hw, cur, true);
            if (gap == null) {
                bg.fillRect(v1x - v1w / 2, cur, 1, h - cur);
                bg.fillRect(v1x + v1w / 2 - 1, cur, 1, h - cur);
                break;
            }
            if (gap[0] - cur > 0) {
                bg.fillRect(v1x - v1w / 2, cur, 1, gap[0] - cur);
                bg.fillRect(v1x + v1w / 2 - 1, cur, 1, gap[0] - cur);
            }
            cur = gap[1];
        }
        cur = 0;
        while (cur < w) {
            int[] gap = nearestBand(vx, vw, cur, false);
            if (gap == null) {
                bg.fillRect(cur, h1y - h1w / 2, w - cur, 1);
                bg.fillRect(cur, h1y + h1w / 2 - 1, w - cur, 1);
                break;
            }
            if (gap[0] - cur > 0) {
                bg.fillRect(cur, h1y - h1w / 2, gap[0] - cur, 1);
                bg.fillRect(cur, h1y + h1w / 2 - 1, gap[0] - cur, 1);
            }
            cur = gap[1];
        }

        // dashed centre lines on vertical roads (skip the whole junction clearing so the
        // yellow never runs under a zebra crossing). The clearing half-extent XW_CLEAR is
        // chosen (see the constant) to reach exactly the outer edge of the crosswalk band
        // on every approach, so the stripes always sit on clean asphalt.
        bg.setColor(new Color(226, 222, 150));
        for (int i = 0; i < vx.length; i++) {
            for (int y = 6; y < h - 6; y += 22) {
                boolean cross = false;
                for (int j = 0; j < hy.length; j++) {
                    if (y + 12 > hy[j] - hw[j] / 2 - XW_CLEAR
                            && y < hy[j] + hw[j] / 2 + XW_CLEAR) {
                        cross = true;
                        break;
                    }
                }
                if (!cross) {
                    bg.fillRect(vx[i] - 2, y, 4, 12);
                }
            }
        }
        // dashed centre lines on horizontal roads (skip the junction clearing)
        for (int j = 0; j < hy.length; j++) {
            for (int x = 6; x < w - 6; x += 22) {
                boolean cross = false;
                for (int i = 0; i < vx.length; i++) {
                    if (x + 12 > vx[i] - vw[i] / 2 - XW_CLEAR
                            && x < vx[i] + vw[i] / 2 + XW_CLEAR) {
                        cross = true;
                        break;
                    }
                }
                if (!cross) {
                    bg.fillRect(x, hy[j] - 2, 12, 4);
                }
            }
        }
    }

    /* Returns the start/end of the road band whose edge is the FIRST one reached just
       ahead of `cur` (along the given centre array), or null if none remain. Used to
       break kerb lines cleanly at junctions regardless of array ordering. */
    private int[] nearestBand(int[] center, int[] width, int cur, boolean horiz) {
        int bestStart = -1, bestEnd = -1;
        for (int i = 0; i < center.length; i++) {
            int gs = center[i] - width[i] / 2 - 1;
            int ge = center[i] + width[i] / 2;
            if (ge <= cur) {
                continue; // band already behind the cursor
            }
            int s = Math.max(cur, gs);
            if (bestStart == -1 || s < bestStart) {
                bestStart = s;
                bestEnd = ge;
            }
        }
        if (bestStart == -1) {
            return null;
        }
        return new int[]{bestStart, bestEnd};
    }

    /* ---- Zebra crossings: a consistent 4-way set on every junction approach ---- */
    private void drawCrosswalks(Graphics2D bg) {
        int[] vx = {v1x, v2x, v3x};
        int[] vw = {v1w, v2w, v3w};
        int[] hy = {h1y, h2y, h3y};
        int[] hw = {h1w, h2w, h3w};
        for (int i = 0; i < vx.length; i++) {
            for (int j = 0; j < hy.length; j++) {
                crossJunction(bg, vx[i], vw[i], hy[j], hw[j]);
            }
        }
    }

    /* Draw the four approach crossings around one vertical×horizontal junction.

       A zebra crossing is laid perpendicular to the traffic it serves and is centred on
       that road's axis:
         - north & south bars sit on the VERTICAL avenue just outside the horizontal
           road's kerbs and let pedestrians cross the avenue; they span the avenue width
           in x (half-span derived from cw) with vertical stripes.
         - west & east bars sit on the HORIZONTAL street just outside the avenue's kerbs
           and let pedestrians cross the street; they span the street width in y (half-span
           derived from ch, NOT cw) with horizontal stripes.
       The old code wrongly used the avenue width (cw) for the street-crossing span too,
       which pushed narrow-street stripes out onto the grey pavement. Each crossing's
       stripes are now placed symmetrically about the road centre line (so every band is
       perfectly centred on its intersection) with a uniform pitch, and the span is pulled
       a few px inside the kerbs so no stripe ever reaches the sidewalk. */
    private void crossJunction(Graphics2D bg, int cx, int cw, int cy, int ch) {
        final int gap = 4;     // clear gap between the crossing and the junction kerb
        final int depth = 12;  // stripe depth of a crossing (along the crossing axis)
        final int pull = 3;    // pull stripes this far inside the kerb (off the pavement)
        int vHalf = cw / 2, hHalf = ch / 2;
        int crossHalfV = Math.max(4, vHalf - pull); // x half-span crossing the avenue
        int crossHalfH = Math.max(4, hHalf - pull); // y half-span crossing the street
        // north + south: cross the vertical avenue (vertical stripes centred on cx)
        crossH(bg, cx - crossHalfV, cx + crossHalfV, cy - hHalf - gap - depth, depth);
        crossH(bg, cx - crossHalfV, cx + crossHalfV, cy + hHalf + gap, depth);
        // west + east: cross the horizontal street (horizontal stripes centred on cy)
        crossV(bg, cx - vHalf - gap - depth, cy - crossHalfH, cy + crossHalfH, depth);
        crossV(bg, cx + vHalf + gap, cy - crossHalfH, cy + crossHalfH, depth);
    }

    /* A centred, evenly-spaced run of VERTICAL zebra bars. The band spans x0..x1 and sits
       at top y0 with the given depth (along y). Bars are laid symmetrically about the band
       centre so the crossing is always perfectly centred on the road it crosses. */
    private void crossH(Graphics2D bg, int x0, int x1, int y0, int depth) {
        bg.setColor(new Color(228, 228, 224));
        final int pitch = 10, barW = 6;
        double mid = (x0 + x1) / 2.0;
        for (int k = 0; ; k++) {
            double left = mid + k * pitch - barW / 2.0;
            if (left < x0 || left + barW > x1) {
                break;
            }
            bg.fillRect((int) Math.round(left), y0, barW, depth);
            if (k > 0) {
                double mLeft = mid - k * pitch - barW / 2.0;
                bg.fillRect((int) Math.round(mLeft), y0, barW, depth);
            }
        }
    }

    /* A centred, evenly-spaced run of HORIZONTAL zebra bars. The band spans y0..y1 at left
       x0 with the given depth (along x). Bars are laid symmetrically about the band centre
       so the crossing is always perfectly centred on the street it crosses. */
    private void crossV(Graphics2D bg, int x0, int y0, int y1, int depth) {
        bg.setColor(new Color(228, 228, 224));
        final int pitch = 10, barW = 6;
        double mid = (y0 + y1) / 2.0;
        for (int k = 0; ; k++) {
            double top = mid + k * pitch - barW / 2.0;
            if (top < y0 || top + barW > y1) {
                break;
            }
            bg.fillRect(x0, (int) Math.round(top), depth, barW);
            if (k > 0) {
                double mTop = mid - k * pitch - barW / 2.0;
                bg.fillRect(x0, (int) Math.round(mTop), depth, barW);
            }
        }
    }
    /* ===================== BLOCK FILLER (Ranitaya city sprites + gardens) ===================== */

    /*
     * Fill a block with building SPRITES from the Ranitaya pack. Each theme draws from a
     * themed pool (residential / commercial / tall-civic) so the city mixes small homes,
     * wide storefronts and large institutional buildings. Buildings are laid on a jittered
     * grid so the placement reads as intentional and evenly spread rather than scattered;
     * every candidate is checked against the block bounds, the road/sidewalk keep-outs and
     * all previously placed objects, so nothing ever overlaps a road, crossing, park, pond,
     * the spawn clearing or another building. The same sprite is never placed directly
     * beside (left or above) itself, keeping the distribution varied.
     */
    private void drawFillBlock(Graphics2D bg, Rectangle blk, Random rnd, String theme) {
        drawLawn(bg, blk, rnd);

        if (theme.equals("garden")) {
            // a green block: no buildings, only pack foliage, seating and a sign
            fillGardenBlock(bg, blk, rnd);
            return;
        }

        // Civic/tower blocks get the largest building as a single landmark first, then
        // are filled densely with the themed pool around it.
        String[] pool = theme.equals("tower") ? POOL_TALL
                : theme.equals("com") ? POOL_COMMERCE
                : POOL_RESIDENT;

        // Drop the oversized build6 civic tower once, centred near the back of the block,
        // so it anchors the skyline. The grid fill below naturally routes around it
        // because its footprint is registered as occupied/barrier before placement.
        if (theme.equals("tower")) {
            Pack lp = pack(LANDMARK_BUILDING);
            int[] sz = buildingSize(LANDMARK_BUILDING);
            int cx = blk.x + blk.width / 2;
            int by = blk.y + sz[1] + 18;
            Rectangle lr = new Rectangle(cx - sz[0] / 2, by - sz[1], sz[0], sz[1]);
            if (within(blk, lr, 3) && tryPlace(lr, 2)) {
                drawPackScaled(bg, lp, cx, by, (double) sz[1] / lp.ch);
                entrances.add(new int[]{cx, by});
                barriers.add(lr);
            }
        }

        // A jittered, fairly fine grid: almost every cell attempts a building so blocks
        // read as built-up rather than grass with a couple of houses dropped in (req. 1, 7).
        // The density win is in the COLUMNS: sprites are only 48-107px wide but the old
        // cells were ~116-120px, leaving two big grass gaps across every block. The cell
        // widths below are just larger than the widest sprite in each pool (res/tower top
        // out at build4 ~82px, the com storefront build5 ~107px), so three buildings now
        // sit side by side instead of two. The vertical pitch stays comfortably above the
        // tallest sprite (build7 = 92px) so stacked rows never collide and get rejected.
        // Every candidate is still vetted by within()/tryPlace(), so nothing ever lands
        // on a road, sidewalk, crossing, pond/park or another building.
        int cellW = theme.equals("com") ? 108 : 92;
        int cellH = theme.equals("tower") ? 100 : 96;
        int cols = Math.max(2, blk.width / cellW);
        int rows = Math.max(2, blk.height / cellH);
        int actualCw = blk.width / cols;
        int actualCh = blk.height / rows;

        String[] colPrev = new String[cols];
        String prev = null;
        ArrayList<Rectangle> placedFoots = new ArrayList<>();

        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                int cx = blk.x + c * actualCw + actualCw / 2 + rnd.nextInt(7) - 3;
                int by = blk.y + r * actualCh + actualCh - 10 + rnd.nextInt(7) - 3;
                Rectangle foot = placeBuildingInCell(bg, blk, pool, cx, by, prev, colPrev[c], rnd);
                if (foot != null) {
                    colPrev[c] = colLastKey;
                    prev = colLastKey;
                    placedFoots.add(foot);
                } else {
                    prev = null;
                    colPrev[c] = null;
                }
            }
        }

        // Dress the block: frontage planters by doors, street furniture + seating along
        // the kerb for commercial/civic, and a little litter tucked against buildings.
        decorateFrontage(bg, blk, placedFoots, theme, rnd);
    }

    // set by placeBuildingInCell to report which sprite key it used
    private String colLastKey;

    /* Ground size (w,h) a building sprite is drawn at: a fixed target height with the
       width derived from the original ratio so aspect is always preserved. */
    private int[] buildingSize(String key) {
        Pack p = pack(key);
        int targetH = BUILD_H.getOrDefault(key, 80);
        double s = (double) targetH / p.ch;
        return new int[]{Math.max(8, (int) Math.round(p.cw * s)), targetH};
    }

    /*
     * Try to drop a single building sprite centred at (cx) with its base at (by). Picks a
     * pool sprite that is neither the left neighbour nor the one placed above it, scaled
     * uniformly to a consistent target height (aspect preserved) and only commits if the
     * whole footprint stays inside the block and clears everything else.
     */
    private Rectangle placeBuildingInCell(Graphics2D bg, Rectangle blk, String[] pool,
            int cx, int by, String avoidLeft, String avoidAbove, Random rnd) {
        ArrayList<String> ok = new ArrayList<>();
        for (String k : pool) {
            if (!k.equals(avoidLeft) && !k.equals(avoidAbove)) {
                ok.add(k);
            }
        }
        if (ok.isEmpty()) {
            ok.addAll(Arrays.asList(pool));
        }
        Collections.shuffle(ok, rnd);
        for (String key : ok) {
            Pack p = pack(key);
            int[] sz = buildingSize(key);
            int w = sz[0], h = sz[1];
            Rectangle rect = new Rectangle(cx - w / 2, by - h, w, h);
            if (!within(blk, rect, 3) || !tryPlace(rect, 2)) {
                continue;
            }
            drawPackScaled(bg, p, cx, by, (double) h / p.ch);
            entrances.add(new int[]{cx, by});
            barriers.add(rect);
            colLastKey = key;
            return rect;
        }
        return null;
    }

    /* ---- Frontage dressing: two potted plants flanking each door, a row of street
           furniture (vending/signs/hydrant/lamp) along the kerb, café seating in
           commercial/civic blocks, and small clusters of litter by building corners ---- */
    private void decorateFrontage(Graphics2D bg, Rectangle blk,
            ArrayList<Rectangle> foots, String theme, Random rnd) {
        // planters by doors + occasional litter tucked at the building's front corners
        for (Rectangle f : foots) {
            for (int i = 0; i < 2; i++) {
                int px = f.x + (i == 0 ? 8 : f.width - 8);
                int by = f.y + f.height;
                tryPlaceDeco(bg, DECO_PLANT, px, by, DECOR_SCALE, rnd);
            }
        }

        Rectangle kerb = new Rectangle(blk.x + 4, blk.y + blk.height - 30,
                blk.width - 8, 28);
        // street furniture is denser in commercial and civic zones
        int streetN = theme.equals("com") ? 4 : (theme.equals("tower") ? 3 : 2);
        scatterDeco(bg, kerb, DECO_STREET, streetN, rnd, 8, DECOR_SCALE);

        // a touch of litter, more in commercial / civic (back alleys) than residential
        Rectangle back = new Rectangle(blk.x + 4, blk.y + 4, blk.width - 8, 34);
        int trashN = theme.equals("com") ? 4 : (theme.equals("tower") ? 3 : 1);
        scatterDeco(bg, back, DECO_TRASH, trashN, rnd, 8, TRASH_SCALE);
        // and a few bushes to soften block edges on residential/garden-ish fronts
        if (theme.equals("res")) {
            scatterDeco(bg, kerb, DECO_BUSH, 3, rnd, 12, DECOR_SCALE);
        }
    }

    /* ---- A green block: trees + bushes + plants + benches-as-seating, no buildings ---- */
    private void fillGardenBlock(Graphics2D bg, Rectangle blk, Random rnd) {
        // bare-soil planting beds textured over the lawn (ground texture only; no new
        // features and no shared-RNG use, so every plant keeps its exact position)
        drawSoilBeds(bg, blk);
        scatterDeco(bg, blk, DECO_TREES, 6, rnd, 20, TREE_SCALE);
        scatterDeco(bg, blk, DECO_BUSH, 6, rnd, 14, DECOR_SCALE);
        scatterDeco(bg, blk, DECO_PLANT, 8, rnd, 12, DECOR_SCALE);
        // a couple of street fixtures so the garden still reads as a maintained public space
        scatterDeco(bg, blk, DECO_STREET, 2, rnd, 18, DECOR_SCALE);
    }

    /* Drop `count` random sprites from `pool` inside `region`, bottom-anchored at the
       given uniform `scale`, avoiding neighbours and roads; never places the same key
       twice in a row. */
    private void scatterDeco(Graphics2D bg, Rectangle region, String[] pool,
            int count, Random rnd, int gap, double scale) {
        int placed = 0, tries = 0, guard = count * 16;
        String last = null;
        while (placed < count && tries < guard) {
            tries++;
            String key = pickVariant(pool, rnd, last);
            Pack p = pack(key);
            int w = (int) Math.round(p.cw * scale);
            int h = (int) Math.round(p.ch * scale);
            int cx = region.x + gap + rnd.nextInt(Math.max(1, region.width - 2 * gap));
            int by = region.y + h + gap + rnd.nextInt(Math.max(1, region.height - h - 2 * gap));
            Rectangle rect = new Rectangle(cx - w / 2, by - h, w, h);
            if (!within(region, rect, 1) || !tryPlace(rect, 1)) {
                continue;
            }
            drawPackScaled(bg, p, cx, by, scale);
            last = key;
            placed++;
        }
    }

    /* Place one small decor sprite from `pool` centred at (cx) base (by), if it is clear. */
    private void tryPlaceDeco(Graphics2D bg, String[] pool, int cx, int by,
            double scale, Random rnd) {
        String key = pickVariant(pool, rnd);
        Pack p = pack(key);
        int w = (int) Math.round(p.cw * scale);
        int h = (int) Math.round(p.ch * scale);
        Rectangle rect = new Rectangle(cx - w / 2, by - h, w, h);
        if (!tryPlace(rect, 1) || onRoad(rect, 1)) {
            return;
        }
        drawPackScaled(bg, p, cx, by, scale);
    }

    /* True if rect (shrunk by inset) is fully inside blk. */
    private boolean within(Rectangle blk, Rectangle rect, int inset) {
        return rect.x >= blk.x + inset && rect.y >= blk.y + inset
                && rect.x + rect.width <= blk.x + blk.width - inset
                && rect.y + rect.height <= blk.y + blk.height - inset;
    }

    /* Random pool key that is not one of the provided avoid keys (falls back to any). */
    private String pickVariant(String[] pool, Random rnd, String... avoid) {
        ArrayList<String> ok = new ArrayList<>();
        for (String k : pool) {
            boolean bad = false;
            for (String a : avoid) {
                if (k.equals(a)) {
                    bad = true;
                    break;
                }
            }
            if (!bad) {
                ok.add(k);
            }
        }
        String[] src = ok.isEmpty() ? pool : ok.toArray(new String[0]);
        return src[rnd.nextInt(src.length)];
    }

    /* ===================== ADDITIVE STREET DETAIL PASS ===================== */
    /*
     * decorateCity runs LAST (after every building, road, pond, prop and car has already
     * been drawn and registered in `occupied`/`roadKeep`/`entrances`) using its OWN
     * seeded Random, so it can never move or re-layout anything that already exists. It
     * only DRAWS additional Ranitaya pack PNG sprites, each vetted against the whole
     * occupancy model:
     *   - within(blk, ...)        -> stays inside its own block / lot (never spills onto a road)
     *   - tryPlace(rect, pad)     -> no overlap with buildings, cars, pond, other props or the
     *                                spawn clearing, and clear of every road+sidewalk band
     *   - !blocksEntrance(rect)   -> never sits in front of a building doorway
     *
     * Densities are per-zone: commercial richer, residential sparser, parks natural. Street
     * furniture (hydrants, vending machines, signs, bins) lines a thin frontage band just
     * inside a lot's edge; seating, trees and bushes fill interior gaps; litter is grouped
     * into small believable piles tucked into rear corners of commercial/civic blocks only.
     */
    private void decorateCity(Graphics2D bg) {
        if (blocks.isEmpty()) {
            return;
        }
        Random rnd = new Random(7720251129L);
        for (BlockRef b : blocks) {
            Rectangle blk = b.rect;
            int hydrant, vend, sign, bin, pile, tree, bush;
            switch (b.theme) {
                case "com":
                    hydrant = 2; vend = 3; sign = 2; bin = 4;
                    pile = 2; tree = 1; bush = 3;
                    break;
                case "tower":
                    hydrant = 1; vend = 2; sign = 2; bin = 3;
                    pile = 2; tree = 2; bush = 3;
                    break;
                case "res":
                    hydrant = 1; vend = 0; sign = 1; bin = 2;
                    pile = 0; tree = 3; bush = 4;
                    break;
                default: // "park" / "garden": keep it natural and uncluttered
                    hydrant = 0; vend = 0; sign = 1; bin = 1;
                    pile = 0; tree = 2; bush = 2;
                    break;
            }
            addProps(bg, blk, DETAIL_VEND, vend, VEND_SCALE, rnd, true);
            addProps(bg, blk, DETAIL_SIGN, sign, SIGN_SCALE, rnd, true);
            addProps(bg, blk, DETAIL_HYDRANT, hydrant, HYDRANT_SCALE, rnd, true);
            addProps(bg, blk, DETAIL_BIN, bin, BIN_SCALE, rnd, true);
            addProps(bg, blk, DECO_TREES, tree, TREE_SCALE, rnd, false);
            addProps(bg, blk, DECO_BUSH, bush, DECOR_SCALE, rnd, false);
            for (int i = 0; i < pile; i++) {
                placePile(bg, blk, rnd, rnd.nextBoolean());
            }
        }
    }

    /*
     * Place up to `count` sprites chosen from `pool` inside `blk`. When `kerb` is true they
     * hug a random lot edge in a thin frontage band (street furniture along a sidewalk);
     * otherwise they are scattered through the interior gaps between buildings. Every
     * candidate is rejected unless it is fully inside the lot, clears all existing
     * footprints/roads, and keeps every doorway open.
     */
    private void addProps(Graphics2D bg, Rectangle blk, String[] pool, int count,
            double scale, Random rnd, boolean kerb) {
        if (count <= 0) {
            return;
        }
        int placed = 0, tries = 0, guard = count * 24, inset = 2, depth = 22;
        int x0 = blk.x + inset, y0 = blk.y + inset;
        int x1 = blk.x + blk.width - inset, y1 = blk.y + blk.height - inset;
        String last = null;
        while (placed < count && tries < guard) {
            tries++;
            String key = pickVariant(pool, rnd, last);
            Pack p = pack(key);
            int w = (int) Math.round(p.cw * scale);
            int h = (int) Math.round(p.ch * scale);
            if (w <= 0 || h <= 0) {
                continue;
            }
            int cx, by;
            if (kerb) {
                int edge = rnd.nextInt(4);
                int spanX = Math.max(1, (x1 - x0) - w);
                int spanY = Math.max(1, (y1 - y0) - h);
                if (edge == 0) {            // bottom frontage
                    cx = x0 + w / 2 + rnd.nextInt(spanX);
                    by = y1 - rnd.nextInt(Math.max(1, depth));
                } else if (edge == 1) {     // top frontage
                    cx = x0 + w / 2 + rnd.nextInt(spanX);
                    by = y0 + h + rnd.nextInt(Math.max(1, depth));
                } else if (edge == 2) {     // left frontage
                    cx = x0 + w / 2 + rnd.nextInt(Math.max(1, depth));
                    by = y0 + h + rnd.nextInt(spanY);
                } else {                    // right frontage
                    cx = x1 - w / 2 - rnd.nextInt(Math.max(1, depth));
                    by = y0 + h + rnd.nextInt(spanY);
                }
            } else {
                cx = x0 + w / 2 + rnd.nextInt(Math.max(1, (x1 - x0) - w));
                by = y0 + h + rnd.nextInt(Math.max(1, (y1 - y0) - h));
            }
            Rectangle r = new Rectangle(cx - w / 2, by - h, w, h);
            if (!within(blk, r, inset) || !tryPlace(r, 1) || blocksEntrance(r)) {
                continue;
            }
            drawPackScaled(bg, p, cx, by, scale);
            last = key;
            placed++;
        }
    }

    /*
     * Drop a small, believable litter pile (2-4 trashbags / cardboard boxes, optionally a
     * bin alongside) clustered in one rear corner of the block, so it reads as a heap
     * tucked behind a building rather than tidy scatter. Pile pieces use pad 0 so they
     * nearly touch. decorateCity calls this only in commercial / civic blocks.
     */
    private void placePile(Graphics2D bg, Rectangle blk, Random rnd, boolean withBin) {
        int inset = 5;
        int x0 = blk.x + inset, y0 = blk.y + inset;
        int x1 = blk.x + blk.width - inset, y1 = blk.y + blk.height - inset;
        int corner = rnd.nextInt(4), reach = 46;
        int cx, cy;
        if (corner == 0) {          cx = x0 + rnd.nextInt(reach);       cy = y0 + rnd.nextInt(reach); }
        else if (corner == 1) {     cx = x1 - rnd.nextInt(reach);       cy = y0 + rnd.nextInt(reach); }
        else if (corner == 2) {     cx = x0 + rnd.nextInt(reach);       cy = y1 - rnd.nextInt(reach); }
        else {                      cx = x1 - rnd.nextInt(reach);       cy = y1 - rnd.nextInt(reach); }

        int n = 2 + rnd.nextInt(3);
        String last = null;
        for (int i = 0; i < n; i++) {
            String key = pickVariant(DETAIL_PILE, rnd, last);
            Pack p = pack(key);
            int w = (int) Math.round(p.cw * PILE_SCALE);
            int h = (int) Math.round(p.ch * PILE_SCALE);
            int px = cx - 7 + rnd.nextInt(15);
            int py = cy - 7 + rnd.nextInt(15);
            Rectangle r = new Rectangle(px - w / 2, py - h, w, h);
            if (!within(blk, r, 2) || !tryPlace(r, 0)) {
                continue;
            }
            drawPackScaled(bg, p, px, py, PILE_SCALE);
            last = key;
        }
        if (withBin) {
            Pack p = pack(pickVariant(DETAIL_BIN, rnd));
            int w = (int) Math.round(p.cw * BIN_SCALE);
            int h = (int) Math.round(p.ch * BIN_SCALE);
            int px = cx + 8 + rnd.nextInt(8);
            int py = cy + rnd.nextInt(8);
            Rectangle r = new Rectangle(px - w / 2, py - h, w, h);
            if (within(blk, r, 2) && tryPlace(r, 0) && !blocksEntrance(r)) {
                drawPackScaled(bg, p, px, py, BIN_SCALE);
            }
        }
    }

    /* True if `rect` would sit in front of any building doorway (keep doors open). */
    private boolean blocksEntrance(Rectangle rect) {
        for (int[] e : entrances) {
            Rectangle door = new Rectangle(e[0] - 16, e[1] - 6, 32, 30);
            if (rect.intersects(door)) {
                return true;
            }
        }
        return false;
    }

    /* ===================== PARK + POND ===================== */

    /* ---- A park: lush lawn, winding footpath, ring of trees, bushes, flowers,
           benches, lamps, and (if withPond) a pond with greenery ---- */
    private void drawPark(Graphics2D bg, Rectangle blk, Random rnd, boolean withPond) {
        drawLawn(bg, blk, rnd);

        Rectangle pond = null;
        if (withPond) {
            int pw = Math.min(blk.width - 60, 150);
            int ph = Math.min(blk.height - 70, 96);
            pond = new Rectangle(blk.x + (blk.width - pw) / 2,
                    blk.y + (blk.height - ph) / 2 + 6, pw, ph);
            drawPond(bg, pond, rnd);
            Rectangle bank = new Rectangle(pond.x - 10, pond.y - 8,
                    pond.width + 20, pond.height + 16);
            occupied.add(bank);
            barriers.add(bank); // footpaths must route around the pond, never across it
        }

        // connected winding footpaths: four park entrances (one per edge) meet at a
        // central hub, bending smoothly around the pond where needed
        drawParkPaths(bg, blk, pond);

        // All park foliage is now drawn from the Ranitaya pack sprites (req. 2): the three
        // trees ring the edge, the two bushes hug the centre/pond bank, and the five
        // plants scatter as ground cover. No Java-drawn trees remain anywhere.
        Rectangle edge = new Rectangle(blk.x + 4, blk.y + 4,
                blk.width - 8, blk.height - 8);
        scatterDeco(bg, edge, DECO_TREES, 9, rnd, 16, TREE_SCALE);
        scatterDeco(bg, edge, DECO_BUSH, 8, rnd, 12, DECOR_SCALE);
        scatterDeco(bg, edge, DECO_PLANT, 12, rnd, 10, DECOR_SCALE);

        // a couple of light poles / signs as maintained park furniture.
        scatterDeco(bg, blk, DECO_STREET, 3, rnd, 16, DECOR_SCALE);
    }

    /* ---- A pond: existing grassy/sandy bank border, interior filled with sheet water ----
       The surrounding bank (the pond's existing border) and the exact ellipse shape,
       dimensions and position are preserved. The former flat Java-drawn blue water and
       its hand-drawn ripples / lilies / reeds are completely replaced by the terrain
       sheet's seamless water tiles, clipped to the same ellipse and varied per tile so
       the surface looks natural and continuous. */
    private void drawPond(Graphics2D bg, Rectangle r, Random rnd) {
        // bank / border (unchanged from before)
        bg.setColor(new Color(120, 110, 78));
        bg.fillOval(r.x - 8, r.y - 6, r.width + 16, r.height + 12);
        bg.setColor(new Color(70, 132, 66));
        bg.fillOval(r.x - 3, r.y - 2, r.width + 6, r.height + 4);
        // water interior: clip to the exact pond ellipse so the sheet-water tiles can
        // only ever appear INSIDE the oval. The generic tileRegion() helper must NOT be
        // used here because it overwrites the clip with the tile bounding rectangle,
        // which is what made the pond read as a blue rectangle spilling past its banks.
        // Anti-aliasing is intentionally OFF for the clip edge so it uses the same
        // pixel-centre rasterisation rule as the crisp fillOval bank/border drawn above.
        // That makes the water a strict subset of the oval (a hard pixel-art edge) and
        // prevents a soft half-pixel blue halo from bleeding past the boundary.
        Graphics2D wg = (Graphics2D) bg.create();
        wg.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                RenderingHints.VALUE_ANTIALIAS_OFF);
        wg.clip(new java.awt.geom.Ellipse2D.Double(r.x, r.y, r.width, r.height));
        tileRegionInsideClip(wg, r.x, r.y, r.x + r.width, r.y + r.height, waterTiles);
        wg.dispose();
    }

    /*
     * Pond-only variant of tileRegion(): tiles the same world-grid cells with the given
     * sheet tiles but DOES NOT install a rectangular clip, so whatever (elliptical) clip
     * the caller already set on g is what bounds the paint. Falls back to a flat fill
     * matching the sheet's water colour if the tile set is missing. Kept separate from
     * tileRegion() so the shared grass/road tiling path is left exactly as it was.
     */
    private void tileRegionInsideClip(Graphics2D g, int x0, int y0, int x1, int y1,
            BufferedImage[] tiles) {
        if (tiles == null || tiles.length == 0) {
            g.setColor(new Color(16, 74, 141));
            g.fillRect(x0, y0, x1 - x0, y1 - y0);
            return;
        }
        int cx0 = Math.floorDiv(x0, TILE);
        int cy0 = Math.floorDiv(y0, TILE);
        int cx1 = Math.floorDiv(x1 - 1, TILE);
        int cy1 = Math.floorDiv(y1 - 1, TILE);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        for (int cy = cy0; cy <= cy1; cy++) {
            for (int cx = cx0; cx <= cx1; cx++) {
                BufferedImage t = tiles[Math.floorMod(tileHash(cx, cy), tiles.length)];
                g.drawImage(t, cx * TILE, cy * TILE, cx * TILE + TILE, cy * TILE + TILE,
                        0, 0, TILE, TILE, null);
            }
        }
    }

    /* ---- Connected park pathway network. Four entrances (one per park edge) feed a
           central ring that winds around the pond, so every route is continuous, no
           path dangles mid-lawn, and nothing crosses the water. Without a pond the
           edges meet at a gentle S-curve crossroads hub. ---- */
    private void drawParkPaths(Graphics2D bg, Rectangle blk, Rectangle pond) {
        int cx = blk.x + blk.width / 2;
        int cy = blk.y + blk.height / 2;
        if (pond != null) {
            int px = pond.x + pond.width / 2;
            int py = pond.y + pond.height / 2;
            int rx = pond.width / 2 + 24;   // ring clears the bank (pond + 10/8 pad)
            int ry = pond.height / 2 + 22;
            // winding ring: ~44 stones, slight radial wobble for a natural feel
            int n = 44;
            int[] ringX = new int[n], ringY = new int[n];
            for (int i = 0; i < n; i++) {
                double a = 2 * Math.PI * i / n;
                double wob = 3 * Math.sin(a * 3);
                ringX[i] = (int) (px + Math.cos(a) * (rx + wob));
                ringY[i] = (int) (py + Math.sin(a) * (ry + wob));
            }
            for (int i = 0; i < n; i++) {
                stone(bg, ringX[i], ringY[i]);
            }
            // four entrance spines, each a straight run from a park edge to the nearest
            // ring stone on that side. Because the pond is centred in the block, these
            // spines run purely along the cardinal axes and never cross the water.
            spineToRing(bg, cx, blk.y + 4, px, py - ry);        // top
            spineToRing(bg, cx, blk.y + blk.height - 4, px, py + ry); // bottom
            spineToRing(bg, blk.x + 4, cy, px - rx, py);        // left
            spineToRing(bg, blk.x + blk.width - 4, cy, px + rx, py); // right
            // The former diagonal "links" ran from the west/east ring stones to the
            // opposite park edge as straight chords; since px==cx those chords cut
            // directly across the oval through the water. They are removed: the closed
            // ring already connects all four spines into one continuous perimeter walk.
        } else {
            // hub crossroads with a winding sweep across the park
            stoneLine(bg, blk.x + 4, cy, blk.x + blk.width - 4, cy, 14);
            stoneLine(bg, cx, blk.y + 4, cx, blk.y + blk.height - 4, 10);
        }
    }

    /* Straight row of stepping stones joining an entrance to a ring node. */
    private void spineToRing(Graphics2D bg, int x, int y, int nx, int ny) {
        stoneLine(bg, x, y, nx, ny, 0);
    }

    /* Row of stones from (x0,y0) to (x1,y1); amp adds a perpendicular sine sway. */
    private void stoneLine(Graphics2D bg, int x0, int y0, int x1, int y1, int amp) {
        double dx = x1 - x0, dy = y1 - y0;
        double len = Math.hypot(dx, dy);
        int steps = Math.max(2, (int) (len / 8));
        double ux = -dy / (len == 0 ? 1 : len), uy = dx / (len == 0 ? 1 : len); // perpendicular
        for (int i = 0; i <= steps; i++) {
            double t = (double) i / steps;
            double sway = amp == 0 ? 0 : amp * Math.sin(t * Math.PI * 2);
            stone(bg, (int) (x0 + dx * t + ux * sway), (int) (y0 + dy * t + uy * sway));
        }
    }

    /* One flagstone with a small inset seam shadow. */
    private void stone(Graphics2D bg, int x, int y) {
        bg.setColor(new Color(196, 190, 174));
        bg.fillOval(x - 5, y - 4, 11, 9);
        bg.setColor(new Color(150, 144, 130));
        bg.fillOval(x - 3, y - 2, 4, 3);
    }

    /* ===================== CARS ===================== */

    /* Place cars inside the lanes, kept clear of intersections and zebra crossings.
       Colours cycle through the three pack car sprites (red, blue, green) so they are
       distributed naturally across the whole road network. Horizontal roads keep the
       sprite in its native (long-axis-horizontal) orientation; vertical roads rotate it
       90 degrees so it runs along the road. Cars on each road are spaced well beyond a
       car length, and the two lanes of a road are staggered, so nothing overlaps. */
    private void drawCars(Graphics2D bg) {
        int n = 0; // running colour index across the whole set
        // Right-hand traffic: on a vertical road the left lane goes south (down), the right
        // lane north (up); on a horizontal road the top lane goes west (left), the bottom
        // lane east (right). Each car is given the heading of its lane so it faces along the
        // traffic flow. Positions are unchanged from the original layout.
        // Greenway (vertical, x=776): left lane ~762 (southbound), right lane ~790 (northbound)
        n = car(bg, 762, 90, HEADING_SOUTH, n, 30);
        n = car(bg, 790, 410, HEADING_NORTH, n, 34);
        n = car(bg, 762, 700, HEADING_SOUTH, n, 30);
        n = car(bg, 790, 1020, HEADING_NORTH, n, 34);
        // Cedar Blvd (vertical, x=400): left lane ~390 southbound, right lane ~410 northbound
        n = car(bg, 390, 120, HEADING_SOUTH, n, 30);
        n = car(bg, 410, 720, HEADING_NORTH, n, 28);
        n = car(bg, 390, 1020, HEADING_SOUTH, n, 30);
        // Birch St (vertical, x=1200): left lane ~1190 southbound, right lane ~1210 northbound
        n = car(bg, 1190, 140, HEADING_SOUTH, n, 30);
        n = car(bg, 1210, 440, HEADING_NORTH, n, 34);
        n = car(bg, 1190, 720, HEADING_SOUTH, n, 30);
        // River Road (horizontal, y=576): top lane ~562 (westbound), bottom lane ~590 (eastbound)
        n = car(bg, 150, 562, HEADING_WEST, n, 34);
        n = car(bg, 250, 590, HEADING_EAST, n, 30);
        n = car(bg, 560, 562, HEADING_WEST, n, 30);
        n = car(bg, 960, 590, HEADING_EAST, n, 34);
        n = car(bg, 1060, 562, HEADING_WEST, n, 28);
        n = car(bg, 1420, 590, HEADING_EAST, n, 30);
        // Market Path (horizontal, y=260): top lane ~252 westbound, bottom lane ~268 eastbound
        n = car(bg, 160, 252, HEADING_WEST, n, 30);
        n = car(bg, 600, 268, HEADING_EAST, n, 28);
        n = car(bg, 1420, 252, HEADING_WEST, n, 34);
        // Garden Lane (horizontal, y=880): top lane ~872 westbound, bottom lane ~888 eastbound
        n = car(bg, 200, 872, HEADING_WEST, n, 30);
        n = car(bg, 620, 888, HEADING_EAST, n, 28);
        n = car(bg, 1440, 872, HEADING_WEST, n, 30);
    }

    /* Draw one car from the rotating colour set centred at (cx,cy); returns the next
       colour index. len is the requested long-axis size in pixels (the short axis is
       derived from the sprite's real aspect ratio, so the artwork is never distorted). */
    private int car(Graphics2D bg, int cx, int cy, int heading, int idx, int len) {
        drawCarSprite(bg, cx, cy, heading, idx % CAR_KEYS.length, len);
        return idx + 1;
    }

    /*
     * Draw a real car SPRITE centred at (cx,cy). The sprite's transparent margins are
     * trimmed away at load time, so `len` is the size of the visible car (not the canvas)
     * and the artwork is never distorted (the cross-axis is derived from the original
     * aspect ratio). Horizontal roads use the sprite in its native orientation; vertical
     * roads rotate it 90 degrees so the car runs along the road. The full car body,
     * shading and transparency of the PNG are preserved.
     */
    private void drawCarSprite(Graphics2D bg, int cx, int cy, int heading,
            int colorIdx, int len) {
        if (carImages == null || colorIdx < 0 || colorIdx >= carImages.length
                || carImages[colorIdx] == null) {
            return; // no assets: skip cleanly rather than fall back to a drawn shape
        }
        CarSprite cs = carSprites.get(CAR_KEYS[colorIdx]);
        if (cs == null || cs.cw == 0 || cs.ch == 0) {
            return;
        }
        // cs.cw is the long (front->back) axis, cs.ch the short (width) axis. The artwork's
        // long axis is horizontal and its FRONT points LEFT (west) in the PNG.
        double scale = (double) len / cs.cw;
        int longPx = (int) Math.round(cs.cw * scale);
        int shortPx = Math.max(1, (int) Math.round(cs.ch * scale));
        boolean horiz = (heading == HEADING_WEST || heading == HEADING_EAST);
        int footW = horiz ? longPx : shortPx;
        int footH = horiz ? shortPx : longPx;
        // Rotation that swings the native (west-facing) front to the requested heading:
        // WEST = 0, SOUTH = -90deg, EAST = 180deg, NORTH = +90deg.
        double angle;
        switch (heading) {
            case HEADING_EAST:  angle = Math.PI;         break; // 180 deg
            case HEADING_SOUTH: angle = -Math.PI / 2.0;  break; // front points down
            case HEADING_NORTH: angle =  Math.PI / 2.0;  break; // front points up
            default:            angle = 0.0;             break; // WEST (native)
        }

        Graphics2D g2 = (Graphics2D) bg.create();
        // soft ground shadow under the car
        g2.setColor(new Color(0, 0, 0, 45));
        g2.fillOval(cx - footW / 2 + 1, cy - footH / 2 + 2, footW - 2, footH);
        // crisp pixel art
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g2.setRenderingHint(RenderingHints.KEY_RENDERING,
                RenderingHints.VALUE_RENDER_QUALITY);
        // Move to the car centre, rotate about that centre, then draw the sprite centred
        // on the origin. Because the image is drawn symmetrically about (0,0), rotation
        // never shifts the car away from (cx,cy) - the centre is a rotation fixed point.
        g2.translate(cx, cy);
        g2.rotate(angle);
        g2.drawImage(cs.img, -longPx / 2, -shortPx / 2, longPx, shortPx, null);
        g2.dispose();

        // reserve the visible footprint so nothing else lands on the car
        occupied.add(new Rectangle(cx - footW / 2, cy - footH / 2, footW, footH));
    }

    /* Load the three car PNGs once, trimming each to its opaque content box so the
       transparent margins around the 128x128 canvases are removed. cw = long axis,
       ch = short axis (the artwork is drawn front->back horizontally in the PNG). */
    private void loadCars() {
        carImages = new BufferedImage[CAR_KEYS.length];
        carLong = new int[CAR_KEYS.length];
        carShort = new int[CAR_KEYS.length];
        for (int i = 0; i < CAR_KEYS.length; i++) {
            CarSprite cs = new CarSprite();
            BufferedImage src = null;
            try {
                src = ImageIO.read(new File(CAR_FILES[i]));
            } catch (IOException e) {
                System.err.println("Could not load car sprite: " + CAR_FILES[i]
                        + " (" + e.getMessage() + ")");
            }
            if (src == null) {
                cs.img = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
                cs.cw = 0;
                cs.ch = 0;
            } else {
                Rectangle box = opaqueBounds(src);
                cs.img = src.getSubimage(box.x, box.y, box.width, box.height);
                cs.cw = box.width;
                cs.ch = box.height;
            }
            carSprites.put(CAR_KEYS[i], cs);
            carImages[i] = cs.img;
            carLong[i] = cs.cw;
            carShort[i] = cs.ch;
        }
    }

    /* A trimmed car sprite: img is the opaque content (long axis = cw = front->back),
       with cw/ch the content size, mirroring how Pack stores pack decorations. */
    private static class CarSprite {
        BufferedImage img;
        int cw, ch;
    }

    /* ===================== SPRITE BUILDING / DECOR ENGINE (Ranitaya pack) ===================== */

    /*
     * A loaded pack sprite trimmed to its opaque content box, so placement and the
     * ground footprint match exactly what is visible (no wasted transparent padding on
     * the 32x57 decor canvases). cw/ch are the trimmed content size; img is the cropped
     * image, already in the right aspect ratio.
     */
    private static class Pack {
        BufferedImage img;
        int cw, ch;
    }

    /* Load (once) and return the trimmed content of assets/city/<key>.png. */
    private Pack pack(String key) {
        Pack cached = packs.get(key);
        if (cached != null) {
            return cached;
        }
        Pack p = new Pack();
        BufferedImage src = null;
        try {
            src = ImageIO.read(new File(ASSET_DIR + key + ".png"));
        } catch (IOException e) {
            System.err.println("Could not load asset: " + ASSET_DIR + key
                    + ".png (" + e.getMessage() + ")");
        }
        if (src == null) {
            // Fallback: a 1px fully-transparent stub so nothing crashes if an asset is
            // missing; the placement logic will simply draw nothing for this key.
            p.img = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
            p.cw = 0;
            p.ch = 0;
            packs.put(key, p);
            return p;
        }
        Rectangle box = opaqueBounds(src);
        p.img = src.getSubimage(box.x, box.y, box.width, box.height);
        p.cw = box.width;
        p.ch = box.height;
        packs.put(key, p);
        return p;
    }

    /* Bounding box of pixels with alpha above a small threshold (trims empty padding). */
    private Rectangle opaqueBounds(BufferedImage im) {
        int W = im.getWidth();
        int H = im.getHeight();
        int minx = W, miny = H, maxx = 0, maxy = 0;
        boolean any = false;
        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                if (((im.getRGB(x, y) >>> 24) & 0xff) > 16) {
                    any = true;
                    if (x < minx) minx = x;
                    if (x > maxx) maxx = x;
                    if (y < miny) miny = y;
                    if (y > maxy) maxy = y;
                }
            }
        }
        if (!any) {
            return new Rectangle(0, 0, 1, 1);
        }
        return new Rectangle(minx, miny, maxx - minx + 1, maxy - miny + 1);
    }

    /*
     * Draw a pack sprite bottom-centre-anchored at (cx, by): its ground contact sits at
     * by and it is horizontally centred on cx. Scaled uniformly by `scale` so the sprite's
     * original proportions are always preserved. Nearest-neighbour keeps pixel art crisp.
     */
    private void drawPackScaled(Graphics2D g, Pack p, int cx, int by, double scale) {
        if (p.cw == 0 || p.ch == 0) {
            return;
        }
        int w = Math.max(1, (int) Math.round(p.cw * scale));
        int h = Math.max(1, (int) Math.round(p.ch * scale));
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g2.setRenderingHint(RenderingHints.KEY_RENDERING,
                RenderingHints.VALUE_RENDER_QUALITY);
        g2.drawImage(p.img, cx - w / 2, by - h, w, h, null);
        g2.dispose();
    }

    /*
     * The hand-drawn tree / bush / sapling / flower / bench / street-lamp routines that
     * used to fill parks and gardens have been removed: every one of those props is now
     * rendered from the Ranitaya pack PNGs via drawPackScaled above (requirements 2, 3, 5).
     * Only the world geometry (grass, roads, pond, cars) is still drawn procedurally.
     */
}
