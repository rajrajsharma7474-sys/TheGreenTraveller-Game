import javax.swing.*;
import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Point2D;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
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
 * @author Rajvardhan Dutt Sharma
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
    private static final boolean OVERVIEW_MODE = false;

    // A list that contains the sprites to be animated (the player character)
    private final ArrayList<Sprite> sprites;
    // Pre-rendered world background, built once (always at WORLD_W x WORLD_H) and
    // reused every frame. A viewport into this image is blitted to the window.
    private BufferedImage background;

    // ---- Ranitaya "50+ City Essential Assets" building + decoration sprites ----
    // All buildings and most city dressing are drawn from complete PNG sprites that
    // ship in the asset pack (the sprites now live directly in the project root, so
    // the game runs with the plain `java Main` command and no machine-specific paths).
    // The whole building/decoration system is data-driven: add a PNG, register it in a
    // pool below, and it is automatically eligible for placement — no drawing code to
    // duplicate (requirement 10).
    private static final String ASSET_DIR = "";
    // A few city sprites were not moved into the project root and still keep their
    // original pack location; map their asset key to the real on-disk path here so the
    // data-driven loader can still find them without renaming or copying any image.
    private static final Map<String, String> ASSET_OVERRIDES = new HashMap<>();
    static {
        // sign2 is the one city sprite kept at its original pack filename (capitalised),
        // now relocated to the project root alongside the other city assets.
        ASSET_OVERRIDES.put("sign2", "Sign2.png");
        // The two bottle collectibles ship in the project root with space-separated
        // names, so they are registered here as logical asset keys that the existing
        // data-driven pack() loader resolves to the real on-disk files. NO unrelated
        // bottle sprite is substituted and no new drawing code is introduced.
        ASSET_OVERRIDES.put("bottle_crumpled", "water bottle crumpled.png");
        ASSET_OVERRIDES.put("bottle_clean", "water bottle clean.png");
        // Recycling-target HUD icon: the RESTING (frame 0) green dumpster PNG reused
        // verbatim as a static, non-animated asset so the bottom-right DUMPED counter
        // never animates. Same artwork as the in-world dumpster, just a fixed frame.
        ASSET_OVERRIDES.put("dumpster_hud", "Dumpster 3 - Animated_0.png");
    }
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
        // ---- "Urban City Buildings" sheet crops (first three rows only). ----
        // Each target height was chosen so the sprite's NATIVE aspect ratio yields a
        // scaled footprint width that still fits the existing block cells (92px res /
        // tower, 108px com), so spacing and layout are preserved and nothing is
        // stretched or distorted. Heights span mid-rise homes -> tall towers.
        BUILD_H.put("urban1", 84);   // tall warm-grey civic block
        BUILD_H.put("urban2", 92);   // slim blue tower
        BUILD_H.put("urban3", 84);   // tall saturated civic tower
        BUILD_H.put("urban4", 84);   // large low-sat concrete civic/hospital
        BUILD_H.put("urban5", 78);   // warm apartment
        BUILD_H.put("urban6", 84);   // mid tower (blue-grey)
        BUILD_H.put("urban7", 72);   // neutral concrete office block
        BUILD_H.put("urban8", 68);   // warm brick house / low apartment
        BUILD_H.put("urban9", 64);   // small residential house
        BUILD_H.put("urban10", 64);  // wide commercial / retail row
        BUILD_H.put("urban11", 66);  // residential house
        BUILD_H.put("urban12", 62);  // small concrete residential
        BUILD_H.put("urban13", 64);  // residential house
        BUILD_H.put("urban14", 64);  // residential house (purple-grey)
        BUILD_H.put("urban15", 66);  // warm-grey low block
        BUILD_H.put("urban16", 82);  // slim blue-grey tower
        BUILD_H.put("urban17", 76);  // mid concrete block
        BUILD_H.put("urban18", 62);  // wide low commercial storefront
        BUILD_H.put("urban19", 60);  // wide low commercial block
        BUILD_H.put("urban20", 70);  // blue-grey mid residential
        BUILD_H.put("urban21", 70);  // blue-grey mid residential
        BUILD_H.put("urban22", 92);  // tall saturated blue landmark tower
        BUILD_H.put("urban23", 78);  // blue residential/office
    }
    // Per-category decor scales — all uniform, so no sprite is ever distorted (req. 8).
    private static final double TREE_SCALE = 0.9;
    private static final double DECOR_SCALE = 1.0;
    private static final double TRASH_SCALE = 1.15;
    // Sizing for the new Pixemith nature sprites, chosen so the trimmed trees (~38px tall)
    // and bushes (~14px tall) land at roughly the same on-screen footprint as the old
    // Ranitaya trees/bushes they sit beside, keeping the mixed foliage coherent.
    private static final double NATURE_TREE_SCALE = 1.1;
    private static final double NATURE_BUSH_SCALE = 1.6;
    // Fraction of the existing baked trees that are replaced by an animated Pixemith tree
    // (at the identical anchor/footprint). <1 so a natural mix of old + new is retained.
    private static final double TREE_SWAP_FRACTION = 0.55;
    // Building pools grouped by role, but each pool deliberately MIXES scales so a
    // single block reads as a properly developed town: small/medium homes, wide low
    // storefronts and slim tall towers all sit side by side rather than one isolated
    // type per block. All seven pack buildings (build1..build7) appear across the
    // pools (build6 is the oversized civic landmark dropped separately in tower blocks).
    // Residential: Ranitaya homes interleaved with the new Urban-sheet houses,
    // apartments and townhouses (the smaller, warmer, lower sprites), plus the
    // occasional slim tower for a varied skyline. Several build1..build7 sprites are
    // deliberately KEPT so the two packs read together and variety is preserved.
    private static final String[] POOL_RESIDENT = {
        "build1", "build2", "build3", "build4", "build7",
        "urban9", "urban11", "urban13", "urban14", "urban12",
        "urban8", "urban5", "urban20", "urban21"
    };
    // Commercial: Ranitaya storefronts mixed with the new Urban-sheet retail rows,
    // offices and wide low blocks (shops, hotels, offices) so the block is not a wall
    // of identical shops. build2/build4/build7 are retained for continuity.
    private static final String[] POOL_COMMERCE = {
        "build5", "build2", "build4", "build7",
        "urban7", "urban10", "urban18", "urban19",
        "urban15", "urban17", "urban23", "build1", "build3"
    };
    // Civic/tall: Ranitaya towers plus the new Urban-sheet mid/high-rise civic towers,
    // apartments and hotels (the taller / bluer / more saturated sprites), mixed for a
    // dense skyline. build7/build1/build3 are retained.
    private static final String[] POOL_TALL = {
        "build7", "urban2", "urban22", "urban3", "urban16",
        "urban1", "urban6", "urban4", "build1", "build3"
    };
    // build6 is the largest sprite — placed once per civic block as a landmark.
    private static final String LANDMARK_BUILDING = "build6";
    // Foliage pools: all three trees, both bushes, all five plants (req. 2 & 3).
    private static final String[] DECO_TREES = {"tree1", "tree2", "tree3"};
    private static final String[] DECO_BUSH = {"bush1", "bush2"};
    private static final String[] DECO_PLANT = {
        "plant1", "plant2", "plant3", "plant4", "plant5"
    };
    // Street furniture: all four vending machines, both signs and the hydrant (req. 5).
    // NOTE: "lightpole" was REMOVED from this random-scatter pool. The pool is also used
    // to sprinkle a couple of fixtures INSIDE park / garden block interiors (see the
    // park & garden scatterDeco calls), which left a single streetlight stranded in the
    // middle of a lawn with no kerb or path beside it — a dangling, nonsensical pole.
    // Streetlights now come ONLY from the systematic pavement-edge grid in
    // drawStreetlights(), which is anchored to real road corners/edges and never drops a
    // pole in an open block interior, so every lamp reads as properly installed.
    private static final String[] DECO_STREET = {
        "vend_beige", "vend_green", "vend_red", "vend_yellow",
        "sign1", "sign2", "hydrant"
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

    // ---- Abandoned industrial-zone sprites (project-root PNGs) ----
    // The five user-supplied post-apocalyptic industrial buildings live in the project
    // root (NOT assets/city). They are loaded through a tiny dedicated reader that reuses
    // the same Pack trimming (opaqueBounds) and the same drawPackScaled nearest-neighbour
    // blit as every other sprite, so proportions, transparency and pixel-art are preserved
    // and no drawing code is duplicated (requirements 1, 8, 10). Each entry maps a short
    // role key to its full file name.
    private final Map<String, Pack> industrial = new HashMap<>();
    private static final Map<String, String> INDUSTRIAL_FILES = new LinkedHashMap<>();
    static {
        INDUSTRIAL_FILES.put("collapse",
                "postap-ruined-building-collapsed-structure-061-v7-2026-03-25T19-14-54.png");
        INDUSTRIAL_FILES.put("tower",
                "postap-water-tower-resource-storage-094-v10-2026-03-25T19-14-54.png");
        INDUSTRIAL_FILES.put("wh008",
                "postap-warehouse-ruins-storage-building-008-2026-03-25T19-14-54.png");
        INDUSTRIAL_FILES.put("wh028",
                "postap-warehouse-ruins-storage-building-028-v3-2026-03-25T19-14-54.png");
        INDUSTRIAL_FILES.put("wh098",
                "postap-warehouse-ruins-storage-building-098-v10-2026-03-25T19-14-54.png");
    }

    // ==================== PIXEMITH NATURE TILESET (animated trees + static bushes) ====
    // A second, project-relative asset folder holds the new "Pixemith free nature" tree
    // and bush sprites. Each animated tree ships as a horizontal sprite SHEET whose
    // per-frame wind-sway layout was read straight from the pack's aseprite-phaser JSON:
    //   oak_tree    -> 4 frames @ 32x40, durations 260/220/260/220 ms (sway tag)
    //   pine_tree   -> 4 frames @ 24x40, durations 280/240/280/240 ms
    //   autumn_tree -> 4 frames @ 32x40, durations 260/220/260/220 ms
    // The bushes have NO animation frames in the pack, so they are kept perfectly static
    // (no invented animation). Only trees/bushes are touched by this system.
    private static final String NATURE_DIR = "";
    private static final String[] NATURE_TREE_KEYS = {"oak", "pine", "autumn"};
    private static final String[] NATURE_BUSH_KEYS = {"nbush", "nberry"};
    // File each key is sliced from (animated trees are sheets, bushes single PNGs).
    private static final Map<String, String> NATURE_FILE = new HashMap<>();
    private static final Map<String, int[]> NATURE_CELL = new HashMap<>(); // {frameW, frameH}
    private static final Map<String, int[]> NATURE_DUR = new HashMap<>();   // per-frame ms
    static {
        NATURE_FILE.put("oak", "oak_tree_sheet.png");
        NATURE_FILE.put("pine", "pine_tree_sheet.png");
        NATURE_FILE.put("autumn", "autumn_tree_sheet.png");
        NATURE_FILE.put("nbush", "bush.png");
        NATURE_FILE.put("nberry", "berry_bush.png");
        NATURE_CELL.put("oak", new int[]{32, 40});
        NATURE_CELL.put("pine", new int[]{24, 40});
        NATURE_CELL.put("autumn", new int[]{32, 40});
        NATURE_CELL.put("nbush", new int[]{0, 0});   // 0 => single static sprite
        NATURE_CELL.put("nberry", new int[]{0, 0});
        NATURE_DUR.put("oak", new int[]{260, 220, 260, 220});
        NATURE_DUR.put("pine", new int[]{280, 240, 280, 240});
        NATURE_DUR.put("autumn", new int[]{260, 220, 260, 220});
    }
    // key -> the ordered, individually-trimmed frame images (length 1 == static bush).
    private final Map<String, BufferedImage[]> natureFrames = new HashMap<>();
    // key -> the trimmed content box {cw, ch} shared by every frame of that sprite.
    private final Map<String, int[]> natureSize = new HashMap<>();
    // key -> a Pack (trimmed img) for the STATIC nature bushes so they can be baked like
    // any other pack sprite. Animated trees are never baked: they live in `animatedTrees`.
    private final Map<String, Pack> naturePacks = new HashMap<>();
    // Live overlay trees drawn every frame (after the static background) at their existing
    // anchor + footprint, so they sway without moving or altering collision.
    private final ArrayList<AnimatedTree> animatedTrees = new ArrayList<>();
    // ---- Foreground (in-front-of-player) upper-portion layer ----------------------
    // Reuses the existing overlay approach to make the UPPER part of tall props render in
    // FRONT of the player while their base stays behind (the same split-occlusion idea the
    // animated trees already use). Every entry is a *baked* sprite that was also drawn into
    // the static `background` (so the lower portion keeps showing there); this list is only
    // repainted, top-clipped, AFTER the player each frame. It carries the exact same image,
    // scale, bottom-centre anchor and footprint as the baked copy, so nothing moves, resizes
    // or changes collision — the pass is pure draw-order. Populated at each tree/pole bake
    // site (see recordForeground).
    private final ArrayList<ForegroundSprite> foregroundStatics = new ArrayList<>();
    // Fraction of a tree's height (measured from its TOP) that overlaps the player: the
    // leaves/upper canopy stay in front, the trunk stays behind.
    private static final double TREE_FG_FRAC = 0.42;
    // Fraction of a light pole's height (from its TOP) that overlaps the player: the lamp
    // head + upper pole stay in front, the base and lower shaft stay behind.
    private static final double LAMP_FG_FRAC = 0.40;
    // Wall-clock accumulator (ms) advanced in paintComponent; drives every tree animation.
    private long worldClockMs = 0;
    // Player health state. Reused single instance; the bottom-left heart HUD reads this
    // every repaint (drawn in screen space, after the camera transform is reset).
    private final HealthModel healthModel = new HealthModel();
    private long lastPaintNanos = 0;

    // ============================================================================
    // LEVEL SYSTEM + LEVEL-TRANSITION (fade to black -> title card -> fade in)
    // ----------------------------------------------------------------------------
    // Level 1 objective: collect all BOTTLE_TOTAL (10) bottles and deposit them all
    // into the green dumpsters. The instant totalDepositedBottles reaches BOTTLE_TOTAL
    // (DEPOSITED, not merely collected) a one-shot, camera-immobile transition begins:
    //   1. freeze the player,  2. fade the whole screen to black (~FADE_MS),
    //   3. show a centred "LEVEL 2" pixel title card for HOLD_MS,
    //   4. fade back in (~FADE_MS).
    // While the transition is active gameplay is paused (movement/bottle collection/
    // dumpster deposit are all gated), and the swap to Level 2's fresh set of 10 bottles
    // happens exactly once at the black midpoint. The objective HUD line in the top-left
    // updates to the Level 2 text after the swap. Health and all other game state are
    // preserved. The trigger is guarded by a one-shot latch so it can never fire twice.
    // ============================================================================
    private static final int LEVEL_ONE = 1;
    private static final int LEVEL_TWO = 2;
    private static final int LEVEL_THREE = 3;
    private int level = LEVEL_ONE;
    // The current top-left objective, drawn in screen space in a pixel font across
    // EXACTLY TWO left-aligned lines. The wording is unchanged from the original single
    // line; it is simply broken at a natural word boundary so both rows are readable and
    // visually balanced (Level 1 splits 35 / 35 chars; Level 2 splits 32 / 26 chars).
    private static final String[] OBJECTIVE_L1 = {
            "LEVEL 1: COLLECT ALL 10 BOTTLES AND",
            "RECYCLE THEM IN THE GREEN DUMPSTERS"
    };
    private static final String[] OBJECTIVE_L2 = {
            "LEVEL 2: SURVIVE THE ACID SLIMES",
            "AND RECYCLE ALL 10 BOTTLES"
    };
    // Level 3 reuses the EXACT same two-line layout, font, size, alignment, spacing and
    // plate styling as Level 2 (see drawObjectiveHud); only the wording changes. The full
    // objective is "LEVEL 3: SURVIVE THE ACID SLIMES AND POLLUTION GHOSTS AND RECYCLE ALL
    // 10 BOTTLES", broken at a natural word boundary across the two rows.
    private static final String[] OBJECTIVE_L3 = {
            "LEVEL 3: SURVIVE THE ACID SLIMES AND POLLUTION",
            "GHOSTS AND RECYCLE ALL 10 BOTTLES"
    };
    // Returns the current level's two-line objective array. Levels 1/2 are unchanged;
    // Level 3 (and any later level) reads OBJECTIVE_L3. The display geometry/style is
    // identical across all three — only the text differs.
    private String[] currentObjectiveLines() {
        if (level >= LEVEL_THREE) {
            return OBJECTIVE_L3;
        }
        if (level >= LEVEL_TWO) {
            return OBJECTIVE_L2;
        }
        return OBJECTIVE_L1;
    }
    // Shared geometry for the two top-corner HUD plates (objective top-left, skip hint
    // top-right). The objective's FIRST line and the skip hint share the SAME top row and
    // top edge; both sit HUD_MARGIN px inset from the viewport's top corner.
    private static final int HUD_MARGIN = 13;   // ~12-15px inset from the viewport edges
    private static final int HUD_PAD_X = 6;     // horizontal glyph padding inside a plate
    private static final int HUD_PAD_Y = 4;     // vertical glyph padding inside a plate
    private static final int HUD_LINE_GAP = 3;  // vertical gap between the two objective lines
    private static final int HUD_MIN_GAP = 8;   // minimum clear gap kept between the two plates
    // Transition timing (ms). Fade out ~0.5s, title hold ~1.5s, fade in ~0.5s.
    private static final long TRANS_FADE_MS = 500L;
    private static final long TRANS_HOLD_MS = 1500L;
    // The three timed phases of a running transition.
    private static final int TRANS_NONE = 0, TRANS_FADE_OUT = 1,
            TRANS_HOLD = 2, TRANS_FADE_IN = 3;
    // Which phase (if any) is currently in progress. TRANS_NONE == not transitioning.
    private int transitionPhase = TRANS_NONE;
    // worldClockMs timestamp at which the current transition phase started.
    private long transitionStartMs = 0;
    // One-shot latch: true once the Level 1 -> Level 2 transition has been triggered, so
    // the completion test can never re-arm a second transition.
    private boolean levelTransitionDone = false;
    // ---- Level-skip key (N) state, mirroring the deposit-key edge-trigger scheme ----
    // The press action raises skipKeyJustPressed ONLY on a fresh released->held transition
    // (guarded by skipKeyHeld), so OS auto-repeat cannot make holding N skip repeatedly:
    // one physical press arms at most one skip. The latch is consumed once per frame in
    // the paint loop. These fields are purely additive and touch no other mechanic.
    private boolean skipKeyHeld = false;
    private boolean skipKeyJustPressed = false;
    // The fixed top-right on-screen instruction naming the skip key.
    private static final String SKIP_HINT = "PRESS N TO SKIP THIS LEVEL";

    // ============================================================================
    //  FULL-SCREEN END-STATE OVERLAYS (GAME OVER / YOU WON)
    // ----------------------------------------------------------------------------
    // A single overlay state machine sits ABOVE normal gameplay. When the player's
    // health reaches 0 (any level) the GAME OVER overlay appears; when every one of
    // the 10 bottles has been DEPOSITED in Level 3 (the final level) the YOU WON
    // overlay appears. Entering either overlay freezes the player and HALTS ALL
    // gameplay — movement, enemy movement, enemy attacks, projectile movement,
    // bottle collection and recycling deposits are each gated on the overlay being
    // inactive (see `gameplayHalted` in paintComponent). The overlays are drawn in
    // the same blocky PixelFont as the objective HUD and the level title card, are
    // anchored to the letterboxed 800x600 game viewport, and offer two selectable
    // options (RESTART / EXIT, PLAY AGAIN / EXIT) navigated with the same WASD /
    // arrow keys and confirmed with ENTER / SPACE.
    // ============================================================================
    private static final int OVERLAY_NONE = 0;
    private static final int OVERLAY_GAME_OVER = 1;
    private static final int OVERLAY_YOU_WON = 2;
    // Which end-state overlay (if any) is currently latched on screen.
    private int overlay = OVERLAY_NONE;
    // Index of the highlighted option inside the active overlay (0 = first, 1 = second).
    private int overlaySelection = 0;
    // One-shot edge-triggered menu key latches (press-only), consumed once per frame.
    // Each mirrors the deposit/skip scheme: a fresh released->held transition raises the
    // latch, OS auto-repeat is suppressed by the matching *Held flag.
    private boolean menuUpHeld = false;
    private boolean menuUpJustPressed = false;
    private boolean menuDownHeld = false;
    private boolean menuDownJustPressed = false;
    private boolean menuConfirmHeld = false;
    private boolean menuConfirmJustPressed = false;
    // The player sprite sheet reused verbatim when a RESTART rebuilds the character.
    private static final String PLAYER_SHEET = "sheet.png";
    // The fixed title-card copy shown on each end-state overlay.
    private static final String GAME_OVER_TITLE = "GAME OVER";
    private static final String YOU_WON_TITLE = "YOU WON";
    private static final String GAME_OVER_SUBTITLE = "THE CITY IS STILL POLLUTED";
    private static final String YOU_WON_SUBTITLE = "ALL 10 BOTTLES RECYCLED";
    private static final String[] OVERLAY_OPTIONS_GAME_OVER = {"RESTART", "EXIT"};
    private static final String[] OVERLAY_OPTIONS_YOU_WON = {"PLAY AGAIN", "EXIT"};
    private static final String OVERLAY_CONTROL_HINT =
            "W/S ARROWS SELECT   ENTER CONFIRM";
    // Deterministic RNG controlling WHICH existing trees are swapped for animated ones,
    // their type and their per-tree phase, so a rebuild never flickers the selection.
    private Random treeSwapRnd = new Random(5150L);
    // A protected spawn clearing kept free of buildings/props so the player never starts
    // inside a sprite (requirement 4).
    private static final int SPAWN_X = 700, SPAWN_Y = 420;

    // ============================================================================
    //  TITLE SCREEN (pre-game main menu)
    // ----------------------------------------------------------------------------
    // On launch the whole 800×600 viewport shows a self-contained, camera-independent
    // title screen (built ONLY from existing sprites + PixelFont). It is NOT a world
    // render: the game world is deliberately left unbuilt until the player chooses PLAY.
    // Choosing PLAY arms the EXACT Level 1→2 fade machine (FADE_OUT → HOLD → FADE_IN)
    // but flags the transition as "from title" so its black-midpoint swap builds a
    // completely fresh Level 1 run instead of advancing a level. See renderTitleScreen,
    // startGameFromTitle, performTitleHandoff and the transitionFromTitle branch in
    // performLevelSwap. This block is purely additive; none of the map/camera/collision/
    // enemy/combat/progression/collection/recycling/end-screen code is changed.
    // ============================================================================
    private boolean titleScreenActive = true;
    // True only for the in-progress transition that started FROM the title screen, so the
    // black-midpoint swap routes to performTitleHandoff() (build Level 1) instead of the
    // normal level advance.
    private boolean transitionFromTitle = false;
    // 0 = PLAY, 1 = EXIT.
    private int titleSelection = 0;
    // Title-only decorative overlays, laid out in LOGICAL 800×600 screen coordinates
    // (never touching the world's `animatedTrees`/`foregroundStatics`). They are built once
    // from the already-loaded nature / pack assets.
    private final ArrayList<AnimatedTree> titleTrees = new ArrayList<>();
    // Each entry is Object[]{ Pack img, Integer cx, Integer by, Double scale }.
    private final ArrayList<Object[]> titleStatic = new ArrayList<>();
    // The archer's idle, right-facing frames sliced from PLAYER_SHEET for the title
    // character (reused verbatim from the in-game sheet; null if the sheet is missing).
    private BufferedImage[] titlePlayerFrames;
    private boolean titleAssetsBuilt = false;
    // The letterbox transform used by the most recent title repaint, so the mouse listener
    // can map a raw window point back into logical 800×600 title coordinates.
    private double titleScale = 1.0;
    private int titleOffsetX = 0;
    private int titleOffsetY = 0;
    // The two clickable option rectangles (PLAY/EXIT) in LOGICAL title coordinates, recorded
    // by renderTitleScreen each frame for the mouse listener to hit-test.
    private final Rectangle[] titleBtnRects = new Rectangle[2];
    // Title copy strings.
    private static final String TITLE_LINE_1 = "THE GREEN";
    private static final String TITLE_LINE_2 = "TRAVELLER";
    private static final String[] TITLE_OPTIONS = {"PLAY", "EXIT"};
    private static final String TITLE_CONTROL_HINT =
            "W/S ARROWS SELECT   ENTER CONFIRM";
    // The exact, verbatim gameplay tip shown in the character's speech bubble.
    private static final String TITLE_TIP =
            "TIP: I can walk through small obstacles like bushes and plants, "
            + "but not larger obstacles!";

    // ---- Terrain sprite sheet (spr_terrain.png) ----
    // The ground (grass) and the park pond (water) are tiled from a real PNG sprite
    // sheet instead of being drawn with flat Java2D fills. The sheet is a grid of 32px
    // autotiles separated by black (= transparent) gutters; only the FULLY-OPAQUE
    // interior "fill" tiles are used here so a continuous surface can be tiled with no
    // gaps, seams or visible black. The exact top-left (x,y) of every seamless tile was
    // located by scanning the sheet's 32px grid for fully-covered, low-variance cells.
    // A full re-scan of the whole 25x25 grid confirmed the sheet contains only GRASS,
    // WATER and DIRT families — there are NO hill/cliff/rock tiles on it — so this pass
    // textures with grass + water only; no raised/cliff features are invented.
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
    // Cached 32x32 sub-images sliced from the sheet, built once per world build.
    private BufferedImage[] grassTiles;
    private BufferedImage[] waterTiles;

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

    // ---- Pixemith nature-tileset DIRT PATCHES ----
    // A handful of small, irregular bare-dirt patches laid over the existing grass in
    // parks / gardens. Only the pack's dirt-in-grass tiles are used (the 3x3 set + 4
    // inner corners); every other asset from that pack is untouched. Each 16x16 source
    // tile is split by COLOUR into dirt vs grass, then scaled 2x to the world's 32px grid.
    // The grass pixels are colour-keyed to TRANSPARENT, so a dirt tile composites its dirt
    // (plus the tile's own natural blended edge) straight over the map's existing grass:
    // the grass texture itself is never modified, and transitions read as seamless + jagged.
    private static final String DIRT_DIR = "";
    private static final String[] DIRT_FILES = {
        "dirt", "dirt_c", "dirt_t", "dirt_b", "dirt_l", "dirt_r",
        "dirt_tl", "dirt_tr", "dirt_bl", "dirt_br",
        "dirt_inner_tl", "dirt_inner_tr", "dirt_inner_bl", "dirt_inner_br"
    };
    // index -> a 32x32 tile whose grass pixels are transparent (only the dirt is drawn).
    private BufferedImage[] dirtTiles;
    // index -> {N,E,S,W} edge state of the RAW tile: 0=grass, 1=mixed, 2=dirt.
    private int[][] dirtEdge;
    // 4-bit mask (N=8,E=4,S=2,W=1; bit set = that neighbour is dirt) -> the indices of the
    // tiles whose four edges are seam-consistent with that mask (mixed matches either side).
    private int[][] dirtMatch;
    // A PRIVATE, deterministic RNG so the dirt pass consumes no randomness from the world
    // `rnd`, leaving every existing building / road / pond / path / tree / prop in its exact
    // byte-identical position (requirement: do not move any existing element).
    private Random dirtRnd;
    // Bookkeeping of every rendered dirt cell: world grid cell key -> chosen tile index.
    // Recording only; used to verify seam consistency. Cleared at each rebuild.
    final Map<Long, Integer> dirtRecord = new LinkedHashMap<>();
    // The set of already-placed dirt grid cells, used to keep distinct patches separated by
    // at least one grass cell (a 1-cell moat) so each patch's tile masks stay seam-correct
    // even where two patches sit near each other on the shared world grid.
    final java.util.HashSet<Long> dirtOccupied = new java.util.HashSet<>();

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
    // Solid obstacle footprints in WORLD coordinates used ONLY for player movement
    // collision (buildings, trees, poles, cars, vending machines, bins, boxes, litter).
    // Populated at each object's own placement site (reusing its real drawn footprint)
    // and handed to the player via pushSolidsToPlayer(). Deliberately separate from
    // `occupied`/`barriers`, which also contain walkable things (road/sidewalk/grass and
    // the spawn clearing) that must NOT block the player.
    private final ArrayList<Rectangle> solidRects = new ArrayList<>();

    // Building collision refinement. Each building is drawn as a tightly-trimmed opaque
    // sprite, but its BOUNDING BOX overshoots the visible building in two ways:
    //   * a faint translucent halo / anti-aliased fringe around the urban-sheet sprites,
    //     and
    //   * transparent concavities BETWEEN connected sections (the gap between two roof
    //     towers, a recessed/colonnaded entrance, the open legs of a water tower).
    // The full box therefore blocks walkable ground and the accessible spaces above. For
    // the PLAYER only, every building's solid is replaced by a tight silhouette that traces
    // the sprite's ACTUAL opaque pixels row by row (see addBuildingSolid), so the player can
    // walk right up to every real wall edge and through transparent gaps, yet can NEVER
    // enter a visibly solid part of any building. Each boundary is measured individually
    // from its own art; nothing is shrunk by a fixed uniform amount.
    //
    // The original full bounding boxes stay in `solidRects` so that all PLACEMENT and
    // overlap logic (dumpsters, bottles, power-ups, props, cars, footpaths) and the map
    // itself remain byte-identical. `solidSilBoxes` (identity set) are the boxes to withhold
    // from the player; `solidSilRects` are the per-sprite silhouettes to give them instead.
    // This now covers buildings AND pack-based solid props (bins, boxes, vending, hydrants,
    // signs). Trees/poles are intentionally excluded: they keep a trunk-only box so the
    // player can walk under the visible canopy. Cars already reserve a tight trimmed
    // bounding box and the pond is an ellipse, so neither needs silhouette refinement.
    private final java.util.Set<Rectangle> solidSilBoxes =
            java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<Rectangle, Boolean>());
    private final ArrayList<Rectangle> solidSilRects = new ArrayList<>();
    // Alpha above which a sprite pixel counts as "real solid body" (drops the faint
    // translucent halo but keeps every opaque wall, column and base pixel).
    private static final int BUILD_SOLID_ALPHA = 128;

    /*
     * Register a freshly drawn building: keep its full opaque bounding box in `solidRects`
     * (so placement/overlap stay identical to before) but ALSO compute a tight, per-building
     * silhouette of its visible walls and record that as the PLAYER's collision for this
     * building. The silhouette is generated directly from the sprite's opaque pixels at the
     * SAME world transform drawPackScaled uses (bottom-centre anchor (cx,by), uniform
     * `scale`, drawn box (cx-w/2, by-h, w, h)), so it stays aligned with the artwork at every
     * camera position (the camera is a render-time transform only; these are world rects).
     */
    private void addBuildingSolid(Pack p, Rectangle box, int cx, int by, double scale) {
        addSpriteSolid(p, box, cx, by, scale);
    }

    /*
     * Register a freshly drawn solid sprite (building OR pack prop): keep its full
     * footprint box in `solidRects` (so placement/overlap stay byte-identical to before),
     * and additionally give the PLAYER a tight silhouette of the sprite's opaque pixels
     * in place of that box. If the silhouette is empty (a fully translucent/odd sprite
     * that yields no alpha>BUILD_SOLID_ALPHA pixels), the box is NOT withheld, so the
     * object remains exactly as solid as it was before this pass - guaranteeing no
     * currently-solid object can become passable.
     */
    private void addSpriteSolid(Pack p, Rectangle box, int cx, int by, double scale) {
        addSpriteSolid(p, box, cx, by, scale, false);
    }

    /* Mirror-aware form: when `mirror` is true the silhouette's columns are flipped within
       the draw box to match drawTrashMirrored (used by half the industrial litter). */
    private void addSpriteSolid(Pack p, Rectangle box, int cx, int by, double scale,
            boolean mirror) {
        addSolid(box);                 // full box -> placement/barriers (and withheld below)
        ArrayList<Rectangle> sil = spriteSilhouette(p, cx, by, scale, mirror);
        if (sil.isEmpty()) {
            return;                    // nothing opaque to trace -> keep the box solid
        }
        solidSilBoxes.add(box);        // identity-tracked so only THIS box is replaced
        solidSilRects.addAll(sil);
    }

    /*
     * Build the tight world-space collision silhouette of one building sprite as a set of
     * run-length scanline rectangles. For every source row it extracts each horizontal RUN
     * of opaque pixels (alpha > BUILD_SOLID_ALPHA), maps it to the SAME integer destination
     * columns nearest-neighbour scaling paints it into, and vertically merges consecutive
     * rows that share an identical run layout into taller rectangles. Rows with no opaque
     * pixels emit nothing, so transparent gaps between connected sections and recessed
     * entrances stay walkable; the halo fringe is excluded because it is below the alpha
     * threshold. The result contains ONLY genuinely visible building pixels.
     */
    private ArrayList<Rectangle> spriteSilhouette(Pack p, int cx, int by, double scale) {
        return spriteSilhouette(p, cx, by, scale, false);
    }

    /* Same as above but, when `mirror` is true, the column mapping is horizontally flipped
       within the draw box to match drawTrashMirrored, so mirrored litter keeps a silhouette
       that lines up with the on-screen art. */
    private ArrayList<Rectangle> spriteSilhouette(Pack p, int cx, int by, double scale,
            boolean mirror) {
        ArrayList<Rectangle> rects = new ArrayList<>();
        if (p == null || p.img == null || p.cw <= 0 || p.ch <= 0) {
            return rects;
        }
        final BufferedImage im = p.img;
        final int W = p.cw;
        final int H = p.ch;
        final int drawW = Math.max(1, (int) Math.round(W * scale));
        final int drawH = Math.max(1, (int) Math.round(H * scale));
        final int originX = cx - drawW / 2;   // matches drawPackScaled exactly
        final int originY = by - drawH;
        // Each SOURCE row sy maps to the destination band
        // [originY + round(sy*drawH/H), originY + round((sy+1)*drawH/H)); a source COLUMN
        // run [cl,cr) maps to [originX + round(cl*drawW/W), originX + round(cr*drawW/W)).
        // Consecutive rows that share an identical run layout are vertically merged.
        int[] prevL = null;   // run left edges of the currently open merged band (world cols)
        int[] prevR = null;   // matching right-exclusive edges
        int mergeTopRow = 0;  // first source row of the open merged band
        for (int sy = 0; sy <= H; sy++) {
            int[] curL = null;
            int[] curR = null;
            if (sy < H) {
                ArrayList<int[]> runs = new ArrayList<>();
                int sx = 0;
                while (sx < W) {
                    if (((im.getRGB(sx, sy) >>> 24) & 0xff) > BUILD_SOLID_ALPHA) {
                        int cl = sx;
                        while (sx < W && ((im.getRGB(sx, sy) >>> 24) & 0xff) > BUILD_SOLID_ALPHA) {
                            sx++;
                        }
                        int cr = sx;   // exclusive
                        final int ncl = (int) Math.round((double) cl * drawW / W);
                        final int ncr = (int) Math.round((double) cr * drawW / W);
                        int dl = mirror ? originX + drawW - ncr : originX + ncl;
                        int dr = mirror ? originX + drawW - ncl : originX + ncr;
                        if (dr <= dl) {
                            dr = dl + 1;
                        }
                        // Merge with the previous run when the destination columns touch.
                        if (!runs.isEmpty() && runs.get(runs.size() - 1)[1] >= dl) {
                            runs.get(runs.size() - 1)[1] = dr;
                        } else {
                            runs.add(new int[]{dl, dr});
                        }
                    } else {
                        sx++;
                    }
                }
                int n = runs.size();
                curL = new int[n];
                curR = new int[n];
                for (int i = 0; i < n; i++) {
                    curL[i] = runs.get(i)[0];
                    curR[i] = runs.get(i)[1];
                }
            }
            boolean same = sy < H
                    && prevL != null
                    && curL.length == prevL.length
                    && (curL.length == 0 || (java.util.Arrays.equals(curL, prevL)
                            && java.util.Arrays.equals(curR, prevR)));
            if (same) {
                continue;   // keep extending the open merged band
            }
            // Close the previously open merged band [mergeTopRow, sy) and emit its runs.
            if (prevL != null) {
                int yTop = originY + (int) Math.round((double) mergeTopRow * drawH / H);
                int yBot = originY + (int) Math.round((double) sy * drawH / H);
                if (yBot <= yTop) {
                    yBot = yTop + 1;
                }
                for (int i = 0; i < prevL.length; i++) {
                    rects.add(new Rectangle(prevL[i], yTop, prevR[i] - prevL[i], yBot - yTop));
                }
            }
            prevL = curL;
            prevR = curR;
            mergeTopRow = sy;
        }
        return rects;
    }

    // Build the effective PLAYER obstacle list: every solid EXCEPT the building bounding
    // boxes, plus the tight per-building silhouettes. Placement code keeps reading
    // `solidRects` (unchanged) for overlap; only the player's collision list is swapped.
    private ArrayList<Rectangle> playerCollisionSolids() {
        if (solidSilBoxes.isEmpty()) {
            return solidRects;   // nothing silhouette-refined (e.g. unit-test stubs) -> exact list
        }
        ArrayList<Rectangle> out = new ArrayList<>(solidRects.size() + solidSilRects.size());
        for (Rectangle s : solidRects) {
            if (!solidSilBoxes.contains(s)) {
                out.add(s);
            }
        }
        out.addAll(solidSilRects);
        return out;
    }

    /* True only for the solid box-shaped crate props (horizontal, vertical and open
       cardboard boxes). Used to add collision at every box placement site — including
       the litter-pile path, which previously reserved footprint space but never
       registered a solid, so the player could walk through those boxes. Bags, bins,
       vending machines and everything else are unaffected by this gate. */
    private static boolean isBoxKey(String key) {
        return key.equals("box_h") || key.equals("box_v") || key.equals("box_open");
    }

    /* Register one solid footprint (ignoring degenerate rects). */
    private void addSolid(Rectangle r) {
        if (r != null && r.width > 0 && r.height > 0) {
            solidRects.add(r);
        }
    }

    /* Register the collision footprint of an OVAL region as a stack of thin horizontal
       scanline rectangles that exactly trace the ellipse's interior. Used for the pond so
       the player's collision follows the visible water oval instead of its bounding
       square: the empty corners outside the curve stay walkable, while any point inside
       the oval blocks movement. The rectangles live in WORLD coordinates (the same space
       every other solid uses), so collision is correct regardless of camera pan/zoom,
       which is a render-time transform only. The ellipse is given by `e` (its bounding
       box), matching the drawn water exactly. */
    private void addEllipseSolid(Rectangle e) {
        if (e == null || e.width <= 0 || e.height <= 0) {
            return;
        }
        final double cx = e.x + e.width / 2.0;
        final double cy = e.y + e.height / 2.0;
        final double rx = e.width / 2.0;
        final double ry = e.height / 2.0;
        // ~1px scanline bands give a tight, faithful oval at the pond's small scale.
        final int step = 1;
        for (int sy = e.y; sy < e.y + e.height; sy += step) {
            final double dy = (sy + 0.5 - cy) / ry;   // sample the band's vertical centre
            if (dy <= -1.0 || dy >= 1.0) {
                continue;
            }
            final double half = rx * Math.sqrt(1.0 - dy * dy);
            final int x0 = (int) Math.round(cx - half);
            final int x1 = (int) Math.round(cx + half);
            final int bandH = Math.min(step, e.y + e.height - sy);
            addSolid(new Rectangle(x0, sy, Math.max(1, x1 - x0), bandH));
        }
    }

    /* Pass the current solid list to the player sprite (sprites.get(0) when archer). The
       player is given the silhouette-refined list (buildings replaced by their tight
       visible-footprint rects); every other solid (trees, poles, cars, props, pond) is
       passed through unchanged. */
    private void pushSolidsToPlayer() {
        if (!sprites.isEmpty() && sprites.get(0) instanceof ArcherSprite) {
            ((ArcherSprite) sprites.get(0)).setSolidRects(playerCollisionSolids());
        }
    }

    /* Small trunk/ground hitbox for tall sprites (trees, poles): ~30% wide, ~16% tall,
       bottom-centred on the feet anchor so it sits at the visible base and stays well
       inside the drawn image, letting the player walk close to the canopy. */
    private static Rectangle trunkFootprint(int cx, int by, int w, int h) {
        int tw = Math.max(8, (int) Math.round(w * 0.30));
        int th = Math.max(10, (int) Math.round(h * 0.16));
        return new Rectangle(cx - tw / 2, by - th, tw, th);
    }

    /* Feet-aligned hitbox for small ground props (bins, boxes, bags, vending): the
       drawn footprint narrowed slightly left/right so contact feels natural. */
    private static Rectangle footRect(int cx, int by, int w, int h) {
        int pad = Math.min(4, w / 4);
        int fw = Math.max(6, w - 2 * pad);
        int fh = Math.max(6, h);
        return new Rectangle(cx - fw / 2, by - fh, fw, fh);
    }

    /* True for the explicitly-listed solid street props (NOT plants/signs/hydrants,
       which stay walkable, and NOT trees, which use a trunk box). */
    private boolean isSolidPropKey(String key) {
        switch (key) {
            case "vend_beige": case "vend_green": case "vend_red": case "vend_yellow":
            case "trash_closed": case "trash_open":
            case "box_h": case "box_v": case "box_open":
            case "trashbag":
            case "hydrant":
            case "sign1": case "sign2":
                return true;
            default:
                return false;
        }
    }

    /* Register the collision box for a freshly drawn scatter prop at its own footprint.
       Trees (pack tree1/2/3) get a trunk box (so the player walks UNDER the canopy);
       listed solid street props get a tight per-sprite SILHOUETTE that follows their
       opaque body pixels (replacing the old feet box in the PLAYER's list only, so
       placement/overlap stay identical). Plants and bushes are left walkable. */
    private void registerPropSolid(String key, Pack p, int cx, int by,
            int w, int h, double scale) {
        if (isTreeKey(key)) {
            addSolid(trunkFootprint(cx, by, w, h));
        } else if (isSolidPropKey(key)) {
            addSpriteSolid(p, footRect(cx, by, w, h), cx, by, scale);
        }
    }
    // Every built/green block with its theme, recorded as blocks are drawn so the
    // additive street-detail pass (decorateCity) can apply per-zone densities without
    // re-deriving the layout. Bookkeeping only — it changes nothing about how a block
    // is drawn and consumes no randomness, so existing placement is byte-identical.
    private final ArrayList<BlockRef> blocks = new ArrayList<>();

    // ---- Combined abandoned industrial zone (top-left two blocks) ----
    // The two top-left row-0 blocks — the pond park rect(6,6,352,218) and the garden to
    // its right rect(442,6,284,218) — are restructured (NOT overlaid) into ONE continuous
    // industrial complex. Because the seeded generator and the additive decoration passes
    // consume the shared RNG even for placements that are later rejected, simply skipping
    // those blocks would desync EVERYTHING after them. So both blocks' generation AND all
    // of their per-block decoration are rendered into a throwaway scratch canvas here: the
    // exact same RNG draws and occupancy reservations happen (rest of the city stays
    // byte-identical) but none of their pixels ever reach the real `background`. The pond,
    // old buildings, trees, paths and rubbish are therefore genuinely removed from the
    // background render, not painted over.
    private BufferedImage scratchImg;
    private Graphics2D scratchG;
    // Footprint of the merged industrial area (combined two blocks + the Cedar divider).
    private static final int IND_X0 = 6, IND_Y0 = 6, IND_X1 = 726, IND_Y1 = 224;

    // Opaque world-space footprint of the central abandoned factory (wh098). Captured while
    // drawing the industrial zone so the gloom/pollution haze can be anchored to the factory's
    // REAL coordinates and therefore stay perfectly fixed under camera movement.
    private Rectangle factoryFootprint;

    // ---- Saved pollution haze for foreground trees ---------------------------------
    // drawFactoryPollution bakes the translucent gloom into the static `background` with a
    // SRC_OVER composite over green grass pixels (which includes baked tree canopies). The
    // live foreground canopy slices are drawn AFTER that background blit, so — unless they
    // receive the SAME haze — they paint bright, untinted pixels on top of the polluted tree
    // (the regression). We therefore keep a reference to the exact haze layer the background
    // received, plus its top-left WORLD coordinate, and re-composite it (SRC_ATOP, masked to
    // each tree's own silhouette) onto every tree foreground slice so behind/front match and
    // the original gloom is faithfully restored. Trees outside the plume see haze alpha 0 and
    // stay bright, exactly as in the background.
    private BufferedImage pollutionLayer;
    private int pollutionLayerOX;   // world x of the haze layer's left edge
    private int pollutionLayerOY;   // world y of the haze layer's top edge

    // ---- Streetlights (systematic urban lighting pass) ----------------------------
    // The streetlight sprite ships in the city pack as "lightpole.png" — a clean,
    // single-head overhead lamp on a slim pole, already wired into the pack loader
    // (pack()/drawPackScaled()). It is the most suitable of the available assets and
    // the one already used elsewhere as street furniture, so the whole lighting grid
    // reads as one coherent fixture.
    private static final String LAMP_KEY = "lightpole";
    // Single fixed scale for EVERY lamp on the map (aspect preserved, no rotation) so
    // the whole grid is visually consistent top to bottom / left to right.
    private static final double LAMP_SCALE = 1.0;
    // Pre-rendered soft warm glow disc baked UNDER each lamp (drawn once at world build).
    private BufferedImage lampGlow;

    // ============================================================================
    // PLASTIC BOTTLE COLLECTIBLES + INVENTORY
    // ----------------------------------------------------------------------------
    // Exactly ten crumpled-bottle sprites are scattered through open, walkable
    // grass inside parks / gardens / residential blocks (never the top-left
    // industrial zone, roads, buildings, or solid props). Each gently bobs up and
    // down and carries a subtle sparkle so it reads as a pickup. The player
    // automatically collects a bottle by walking within PICKUP_RADIUS of its foot
    // position (no key press); collected bottles vanish for the session and the
    // inventory counter (bottom-right HUD) updates immediately. Bottle positions
    // are WORLD coordinates; the HUD is drawn in SCREEN coordinates so it never
    // moves with the camera. This whole system is purely additive: it changes no
    // map layout, collision, health, enemies or levels.
    // ============================================================================
    // Total bottles placed in the world — also the inventory maximum.
    private static final int BOTTLE_TOTAL = 10;
    // Pickup radius in world px. Chosen from the player hitbox (~14px wide, feet
    // pivot centred) and the small crumpled bottle (~26px drawn). A radius of 26
    // means the player must clearly walk up onto the bottle (well past their own
    // body half-width) before it is collected — close, but never a phantom pickup.
    private static final double PICKUP_RADIUS = 26.0;
    // Uniform on-screen scale for the crumpled bottle sprite (native 16x6 -> ~26x10),
    // kept small to match the pixel-art world scale like the other ground litter props.
    private static final double BOTTLE_SCALE = 1.6;
    // Number of bottles collected this session (matches bottlesCollected.size()).
    private int bottlesCollected = 0;
    // GLOBAL total number of bottles SUCCESSFULLY deposited into any dumpster across
    // the whole session — the numerator of the bottom-right "DUMPED: x/10" counter.
    // It is raised only by the exact number of bottles moved from the shared inventory
    // into a dumpster (never on collection, never on a no-op/full press), never decreases,
    // and is independent of each dumpster's own 0..DUMPSTER_MAX fill level. Like
    // bottlesCollected it is initialised once and intentionally NOT reset on world rebuild.
    private int totalDepositedBottles = 0;
    // Live, not-yet-collected bottles. Built once (lazily) from BOTTLE_SPOTS; a
    // bottle is removed the instant it is picked up, so it can never be collected twice.
    private final ArrayList<BottleCollectible> bottles = new ArrayList<>();
    // One-shot guard so the bottle pickup set is built EXACTLY once per world
    // (re)build. This is deliberately independent of bottlesCollected: the bottom
    // -right inventory counter is now also the live HELD-bottle count (it goes back
    // down when bottles are deposited into a dumpster), so a counter==0 test could
    // no longer mean "nothing collected yet". Without this flag, depositing every
    // carried bottle would reset the counter to 0 and re-trigger ensureBottlesBuilt,
    // duplicating pickups. The flag makes collection immutable and deposit-safe.
    private boolean bottlesBuilt = false;
    // Hand-authored, PROVEN-OPEN bottle foot positions {worldX, worldY} in the real
    // 1600x1200 world. Every point was verified (headless build of the actual map) to
    // be all-grass, free of every solid-collision footprint, off the road+sidewalk
    // bands, OUTSIDE the industrial footprint (x<726 && y<224), and connected to the
    // spawn via a BFS over the player's true hitbox-walkability grid. They are spread
    // across three parks, two gardens and three residential blocks (two bottles also
    // share park 3 / park 2). None sits in the abandoned top-left industrial area.
    private static final int[][] BOTTLE_SPOTS = {
        {564,  500},    // 1  Park (row 1, mid-left)   — open lawn corner
        {1348, 654},    // 2  Park (row 2, far right)  — grassy clearing
        {1468, 738},    // 3  Park (row 2, far right)  — opposite grassy corner
        {962,  994},    // 4  Park (row 3, mid)        — open grass between benches
        {1124, 952},    // 5  Park (row 3, mid)        — upper grassy nook
        {1492, 392},    // 6  Garden (row 1, right)    — open green between planters
        {608,  744},    // 7  Garden (row 2, mid-left) — grassy open centre
        {1052, 106},    // 8  Residential (row 0)       — lawn between buildings
        {142,  732},    // 9  Residential (row 2)       — open green near the row
        {542, 1042},    // 10 Residential (row 3)       — grassy gap between homes
    };

    /*
     * A single collectible plastic bottle. Stored in WORLD coordinates; the camera
     * transform applied by paintComponent positions it, and the bob offset is added
     * per-frame from the shared world clock so it is identical at any zoom and tracks
     * camera movement for free.
     */
    private static final class BottleCollectible {
        final double x, y;       // foot / ground-contact anchor in world space
        BottleCollectible(double x, double y) {
            this.x = x;
            this.y = y;
        }
    }

    /* Build the bottle list once from the authored open-space spots. Idempotent.
       Guarded by the bottlesBuilt one-shot flag (NOT by bottlesCollected), so that
       depositing every carried bottle — which drops the counter back to 0 — can never
       re-trigger this method and duplicate the pickups. The pickup set is therefore
       built exactly once per world (re)build and is immutable afterwards. */
    private void ensureBottlesBuilt() {
        if (bottlesBuilt) {
            return;    // already built once this world — never rebuild
        }
        bottlesBuilt = true;
        for (int[] spot : BOTTLE_SPOTS) {
            bottles.add(new BottleCollectible(spot[0], spot[1]));
        }
    }

    // ============================================================================
    // POWER-UPS (Speed Boost / Regeneration / Eco Shield) — additive
    // ----------------------------------------------------------------------------
    // From Level 2 onward every level contains EXACTLY ONE of each power-up type,
    // spawned at hand-authored, BFS-proven-open ground spots (the same verified
    // walkable coordinates the bottles use) that lie far from the player's spawn
    // (700,420) and far from one another. Walking within PICKUP_RADIUS of one collects
    // it (removed for the rest of that level, mirroring bottle pickup) and immediately
    // applies its ability:
    //   • Speed Boost   — player movement is raised by exactly 15% for 10 s, then the
    //                     original speed is restored automatically.
    //   • Regeneration  — health is restored to full instantly (clamped to MAX_HEALTH).
    //   • Eco Shield    — a protective bubble that absorbs the next single enemy hit;
    //                     after absorbing it the shield disappears and later hits
    //                     damage the player normally.
    // The set is rebuilt fresh at every level swap (see resetLevelBottles), so each
    // power-up is collectible exactly once per level, and any in-flight timed/shield
    // effect is cancelled on that reset so it never leaks across levels. Map layout,
    // movement, collision, health, enemies and level progression are otherwise unchanged.
    // ============================================================================
    // Speed-Boost tuning: +15% (multiplier 1.15) for 10 000 ms, then back to 1.0.
    private static final double SPEED_BOOST_MULTIPLIER = 1.15;
    private static final long SPEED_BOOST_DURATION_MS = 10_000L;
    // worldClockMs at which the active Speed Boost expires (0 == none active).
    private long speedBoostUntilMs = 0L;
    // True while a collected Eco Shield is still protecting the player (absorbs 1 hit).
    private boolean ecoShieldActive = false;
    // Seed ground positions {worldX, worldY} for the three per-level power-ups. These are
    // ANCHORS, not final positions: each is snapped outward to the nearest genuinely-open,
    // walkable cell (same proven clearance machinery the dumpsters use) so the final spot is
    // guaranteed off every road/building/tree/prop/pond footprint, clear of the industrial
    // plot, and comfortably separated from all bottles, dumpsters, the spawn AND each other.
    // The three seeds sit in three DIFFERENT map quadrants so collecting them reads as three
    // distinct exploration objectives rather than a cluster near the recycling areas:
    //   Speed Boost  — far north-east  (right-edge park/garden)
    //   Regeneration — far south-west  (bottom-left residential lawn)
    //   Eco Shield   — south-centre    (lower park)
    // All are well away from player spawn (700,420) and from the bottle/dumpster set.
    private static final int[][] POWERUP_SEEDS = {
        {1520, 560},    // Speed Boost
        {150,  1050},   // Regeneration
        {760,  1080}    // Eco Shield
    };
    // Minimum foot-to-foot separation between a power-up and every OTHER collectible or
    // landmark. Chosen well above PICKUP_RADIUS (26) so a power-up never visually or
    // functionally crowds a bottle/dumpster, and large enough to read as its own objective.
    private static final int PU_MIN_BOTTLE_DIST = 96;   // away from every bottle spot
    private static final int PU_MIN_DUMPSTER_DIST = 96; // away from every dumpster
    private static final int PU_MIN_PU_DIST = 320;      // power-ups spread apart from each other
    private static final int PU_MIN_SPAWN_DIST = 360;   // none sits near the starting area
    // A power-up's small ground footprint (approx the drawn pickup size, world px) used for
    // the road / solid / entrance clearance tests.
    private static final int PU_FOOT_W = 18;
    private static final int PU_FOOT_H = 14;
    // Live, not-yet-collected power-ups for the current level; rebuilt once per level.
    private final ArrayList<PowerUp> powerUps = new ArrayList<>();
    // One-shot guard so the set is built EXACTLY once per level (re)build, mirroring
    // bottlesBuilt. Cleared alongside the bottles so a fresh level respawns them.
    private boolean powerUpsBuilt = false;

    // ---- Lightweight power-up animation state (purely cosmetic, additive) ----
    // Short-lived, self-expiring particles spawned when a power-up is collected: a brief
    // white FLASH at the pickup point followed immediately by a small burst of coloured
    // dots that fan outward and upward before fading. They are stored as immutable
    // spawn-time descriptors and their on-screen position is DERIVED analytically from the
    // shared worldClockMs age (no per-frame integration), so the burst needs no external
    // clock or library and never touches movement, collision or the ability itself (which
    // is applied the instant the pickup is collected, independent of these visuals).
    private final ArrayList<PuParticle> puParticles = new ArrayList<>();
    // Previous-frame player feet position, used only to derive a movement direction for
    // the Speed-Boost streaks. NaN until the first sample; NaN => "no direction yet".
    private double puStreakPrevX = Double.NaN;
    private double puStreakPrevY = Double.NaN;
    // Seconds-per-pixel tuning constants for the burst arcs (kept tiny/subtle).
    private static final long PU_FLASH_MS = 130L;     // bright flash duration
    private static final long PU_BURST_MS = 620L;     // particle fade duration
    private static final int PU_BURST_COUNT = 12;     // dots per collection
    private static final double PU_GRAVITY = 130.0;   // downward px/s^2 on burst dots
    // Colour per kind for the collection burst.
    private static java.awt.Color puParticleColor(final String kind) {
        switch (kind) {
            case "SPEED":  return new Color(255, 232, 110);
            case "REGEN":  return new Color(126, 232, 150);
            case "SHIELD": return new Color(150, 226, 255);
            default:       return new Color(255, 255, 255);
        }
    }

    /*
     * A single cosmetic collection particle. Immutable spawn-time descriptor; its live
     * world position is computed from its age every frame (see drawPowerUpParticles), so
     * the burst is deterministic, frame-rate independent and requires no simulation.
     * `flash` particles are a brief expanding white pulse at the pickup point; the rest
     * are small coloured dots fanning outward/upward under a light gravity.
     */
    private static final class PuParticle {
        final double x;          // spawn anchor (world px)
        final double y;
        final double vx;         // velocity px/s (world)
        final double vy;         // velocity px/s (negative == upward)
        final long born;         // worldClockMs at spawn
        final long life;         // total lifetime ms
        final boolean flash;     // true == flash pulse, false == dot
        final Color color;       // dot colour (ignored for flash)

        PuParticle(double x, double y, double vx, double vy, long born, long life,
                boolean flash, Color color) {
            this.x = x;
            this.y = y;
            this.vx = vx;
            this.vy = vy;
            this.born = born;
            this.life = life;
            this.flash = flash;
            this.color = color;
        }

        boolean expired(long now) {
            return now - born >= life;
        }
    }

    /*
     * Build this level's power-ups once, but ONLY from Level 2 onward (Level 1 deliberately
     * spawns none, and a restart back to Level 1 also builds none). Each power-up starts from
     * its authored SEED and is snapped outward to the nearest genuinely-open, well-separated
     * cell via findPowerUpSpot, so the three land in distinct map areas far from the bottles,
     * dumpsters, spawn and one another. Idempotent within a level via powerUpsBuilt.
     */
    private void ensurePowerUpsBuilt() {
        if (powerUpsBuilt || level < LEVEL_TWO) {
            return;    // already built this level, or power-ups are not active yet
        }
        powerUpsBuilt = true;
        // Place in order, remembering final anchors so later ones keep their distance.
        final ArrayList<int[]> placed = new ArrayList<>();
        for (int i = 0; i < POWERUP_SEEDS.length; i++) {
            final int[] spot = findPowerUpSpot(POWERUP_SEEDS[i], placed);
            switch (i) {
                case 0:
                    powerUps.add(new SpeedBoostPowerUp(spot[0], spot[1]));
                    break;
                case 1:
                    powerUps.add(new RegenerationPowerUp(spot[0], spot[1]));
                    break;
                default:
                    powerUps.add(new EcoShieldPowerUp(spot[0], spot[1]));
                    break;
            }
            placed.add(spot);
        }
    }

    /*
     * Returns the ground foot position {x,y} for the power-up seeded at `seed`, snapped to
     * the nearest cell that satisfies powerUpSpotClear. The seed itself is preferred; if it
     * is not clear, an expanding outward ring search finds the closest legal open ground
     * (mirroring the dumpster placement approach). Falls back to the seed unchanged only if
     * absolutely nothing in range qualifies (defensive; should not happen in open areas).
     */
    private int[] findPowerUpSpot(final int[] seed, final ArrayList<int[]> alreadyPlaced) {
        if (powerUpSpotClear(seed[0], seed[1], alreadyPlaced)) {
            return new int[] {seed[0], seed[1]};
        }
        for (int rad = 10; rad <= 160; rad += 10) {
            final int steps = Math.max(12, rad);
            for (int k = 0; k < steps; k++) {
                final double ang = 2.0 * Math.PI * k / steps;
                final int tx = (int) Math.round(seed[0] + rad * Math.cos(ang));
                final int ty = (int) Math.round(seed[1] + rad * Math.sin(ang));
                if (powerUpSpotClear(tx, ty, alreadyPlaced)) {
                    return new int[] {tx, ty};
                }
            }
        }
        return new int[] {seed[0], seed[1]};    // defensive fallback
    }

    /*
     * True if a power-up's small ground footprint at (cx, by) is a legal, comfortable,
     * reachable spot. This checks the SAME physical constraints the dumpsters use (off every
     * road/sidewalk band, clear of every player-collision solid — buildings, trunks, poles,
     * cars, bins, boxes, signs, pond — out of doorways, outside the industrial plot) AND the
     * collectible-separation rules the task requires: a generous walkable gap from every
     * bottle, every dumpster, the spawn area, AND every power-up already placed this level.
     * A power-up is a walk-through pickup, so unlike a dumpster it does NOT register a solid
     * and does NOT need to sit inside a single block.
     */
    private boolean powerUpSpotClear(final int cx, final int by,
            final ArrayList<int[]> alreadyPlaced) {
        // Keep the pickup inside the world with a margin so it is never clipped at an edge.
        if (cx < 24 || by < 24 || cx > WORLD_W - 24 || by > WORLD_H - 24) {
            return false;
        }
        final Rectangle foot = new Rectangle(cx - PU_FOOT_W / 2, by - PU_FOOT_H,
                PU_FOOT_W, PU_FOOT_H);
        final Rectangle pad = new Rectangle(foot.x - 4, foot.y - 4,
                foot.width + 8, foot.height + 8);
        // Off roads/sidewalks and clear of building doorways.
        if (onRoad(pad, 2) || blocksEntrance(pad)) {
            return false;
        }
        // Out of the abandoned industrial plot.
        if (cx >= IND_X0 && cx <= IND_X1 && by >= IND_Y0 && by <= IND_Y1) {
            return false;
        }
        // Clear of every player-collision solid (with a small breathing pad).
        for (final Rectangle s : solidRects) {
            if (pad.intersects(s)) {
                return false;
            }
        }
        // Comfortable separation from every bottle so power-ups read as their own objective.
        for (final int[] spot : BOTTLE_SPOTS) {
            if (Math.hypot(cx - spot[0], by - spot[1]) < PU_MIN_BOTTLE_DIST) {
                return false;
            }
        }
        // Away from every dumpster (uses their live, snapped positions).
        for (final Dumpster d : dumpsters) {
            if (Math.hypot(cx - d.cx, by - d.by) < PU_MIN_DUMPSTER_DIST) {
                return false;
            }
        }
        // Not in the player's immediate spawn area.
        if (Math.hypot(cx - SPAWN_X, by - SPAWN_Y) < PU_MIN_SPAWN_DIST) {
            return false;
        }
        // Spread the three power-ups across the map rather than clustering them.
        for (final int[] p : alreadyPlaced) {
            if (Math.hypot(cx - p[0], by - p[1]) < PU_MIN_PU_DIST) {
                return false;
            }
        }
        return true;
    }

    /*
     * Draws every live power-up through the caller's current (world/camera) transform
     * and performs automatic proximity collection. Collection is suppressed while a
     * transition is running or after game-over (collectEnabled == false), exactly like
     * the bottles, and a picked-up power-up is removed the same frame so it can only be
     * collected once per level. Collection dispatches that power-up's ability via
     * applyPowerUpEffect. The timed Speed-Boost expiry and the active Eco-Shield bubble
     * are managed here too (BEFORE the empty-list early-return) so an ability keeps
     * working/resolving even after every pickup for the level has been collected.
     */
    private void updateAndDrawPowerUps(Graphics2D g2, Sprite player, boolean collectEnabled) {
        updateSpeedBoostTimer();
        if (ecoShieldActive && player != null) {
            drawEcoShieldBubble(g2, player.getX(), player.getY());
        }
        ensurePowerUpsBuilt();
        if (!powerUps.isEmpty()) {
            final double px = player.getX();
            final double py = player.getY();
            final java.util.Iterator<PowerUp> it = powerUps.iterator();
            while (it.hasNext()) {
                final PowerUp pu = it.next();
                final double dx = px - pu.getX();
                final double dy = py - pu.getY();
                if (collectEnabled && Math.hypot(dx, dy) <= PICKUP_RADIUS) {
                    it.remove();                    // collected exactly once this level
                    applyPowerUpEffect(pu.kind());  // trigger its ability IMMEDIATELY
                    // Spawn the (purely cosmetic) flash + burst centred on the pickup.
                    // The ability has ALREADY fired above; this visual never delays it.
                    spawnPowerUpBurst(pu);
                    continue;
                }
                // Idle: gentle bob + twinkling sparkles, drawn in this world/camera
                // transform. The bob is purely visual — the collection/collision anchor
                // (pu.getX/getY) is untouched, so gameplay is unaffected.
                drawIdlePowerUp(g2, pu);
            }
        }
        // Draw + age any live collection particles EVEN WHEN the pickup list is now
        // empty, so the very last power-up's burst finishes playing after it is gone.
        drawPowerUpParticles(g2);
    }

    /*
     * Draws one uncollected power-up with a gentle idle bob and a few twinkling sparkles,
     * mirroring the established bottle style. The per-pickup `phase` is derived from its
     * fixed world position so the three power-ups never bob in lockstep, while each one's
     * animation stays perfectly stable as the camera pans (it depends only on worldClockMs
     * and the static anchor, not on screen position). The bob shifts only the drawn image
     * up a couple of world pixels; the ground anchor used for collision/pickup is unchanged.
     */
    private void drawIdlePowerUp(Graphics2D g2, PowerUp pu) {
        final double phase = pu.getX() * 0.05 + pu.getY() * 0.07;
        final int bob = (int) Math.round(
                (Math.sin(worldClockMs / 1000.0 * 2.0 * Math.PI * 0.9 + phase) + 1.0) * 1.0);
        pu.draw(g2, bob);

        final int cx = (int) Math.round(pu.getX());
        final int by = (int) Math.round(pu.getY()) - pu.drawnHeight() / 2 - bob;
        // Three brief glints orbiting the sprite, each on its own clock.
        drawSparkle(g2, cx, by, -pu.drawnWidth() / 2 - 2, 0, phase + 0.0);
        drawSparkle(g2, cx, by, pu.drawnWidth() / 2 + 2, -3, phase + 2.1);
        drawSparkle(g2, cx, by, 0, -pu.drawnHeight() / 2 - 2, phase + 4.2);
    }

    /*
     * Spawns the cosmetic collection effect for a just-picked power-up: one short white
     * FLASH pulse at the sprite centre plus a small ring of coloured dots that fan outward
     * and upward (then fall under a light gravity) before fading. Deterministic velocities
     * from evenly-spaced angles give a tidy starburst; the per-angle jitter keeps it organic.
     * The power-up's ABILITY is applied by the caller before this runs, so this method has
     * zero gameplay effect — it only queues visuals.
     */
    private void spawnPowerUpBurst(final PowerUp pu) {
        final double cx = pu.getX();
        final double cy = pu.getY() - pu.drawnHeight() / 2.0;
        final long now = worldClockMs;
        final Color color = puParticleColor(pu.kind());
        // Central flash pulse.
        puParticles.add(new PuParticle(cx, cy, 0, 0, now, PU_FLASH_MS, true, color));
        // Outward/upward dot burst.
        for (int i = 0; i < PU_BURST_COUNT; i++) {
            final double ang = (Math.PI * 2.0 * i) / PU_BURST_COUNT
                    + ((i & 1) == 0 ? 0.18 : -0.18);
            final double speed = 42.0 + (i % 3) * 12.0;     // gentle spread px/s
            final double vx = Math.cos(ang) * speed;
            // Bias upward: subtract a constant so most dots arc up before gravity pulls down.
            final double vy = Math.sin(ang) * speed - 40.0;
            puParticles.add(new PuParticle(cx, cy, vx, vy, now, PU_BURST_MS, false, color));
        }
    }

    /*
     * Advances and draws every live collection particle, then drops the expired ones.
     * Positions are derived analytically from each particle's age (worldClockMs - born),
     * so there is no per-frame integration, no external clock and no drift — the burst is
     * frame-rate independent. Rendered through the CALLER'S CURRENT world/camera transform,
     * so the effect tracks the world exactly like the pickup it came from. Purely cosmetic.
     */
    private void drawPowerUpParticles(Graphics2D g2) {
        if (puParticles.isEmpty()) {
            return;
        }
        final Graphics2D p = (Graphics2D) g2.create();
        p.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                RenderingHints.VALUE_ANTIALIAS_ON);
        final java.util.Iterator<PuParticle> it = puParticles.iterator();
        while (it.hasNext()) {
            final PuParticle pt = it.next();
            final long age = worldClockMs - pt.born;
            if (age < 0 || age >= pt.life) {
                it.remove();
                continue;
            }
            final double t = age / 1000.0;              // seconds since spawn
            final double frac = (double) age / pt.life; // 0..1 lifetime progress
            if (pt.flash) {
                // Expanding white ring/pulse that fades out quickly.
                final double r = 4.0 + frac * 16.0;
                final float a = (float) (0.85 * (1.0 - frac));
                p.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, a));
                p.setColor(Color.WHITE);
                p.setStroke(new BasicStroke(2.0f));
                p.drawOval((int) Math.round(pt.x - r), (int) Math.round(pt.y - r),
                        (int) Math.round(2 * r), (int) Math.round(2 * r));
            } else {
                // Dying dot: ballistic position + fade + shrink.
                final double x = pt.x + pt.vx * t;
                final double y = pt.y + pt.vy * t + 0.5 * PU_GRAVITY * t * t;
                final float a = (float) (0.9 * (1.0 - frac));
                final int sz = Math.max(1, (int) Math.round(3.0 * (1.0 - frac) + 1.0));
                p.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, a));
                p.setColor(pt.color);
                p.fillRect((int) Math.round(x) - sz / 2, (int) Math.round(y) - sz / 2, sz, sz);
            }
        }
        p.dispose();
    }

    /*
     * Draws subtle yellow speed streaks trailing BEHIND the player for the full duration of
     * an active Speed Boost. Intended to be called through the world/camera transform BEFORE
     * the player sprite is drawn, so the streaks sit behind the character. The trail
     * direction is the OPPOSITE of the player's recent movement (streaks stream out the
     * back), derived by comparing the current feet position to the previous frame's. When
     * stationary or on the very first sample, streaks fan evenly behind a neutral heading so
     * the boost indicator never disappears abruptly. Purely cosmetic: reads no game state
     * beyond the boost timer, and writes nothing, so it cannot affect movement or collision.
     */
    private void drawSpeedStreaks(Graphics2D g2, double px, double py) {
        final boolean boosting = speedBoostUntilMs != 0L && worldClockMs < speedBoostUntilMs;
        // Sample movement direction every frame (even when not boosting, so the first
        // boosted frame already has a valid heading).
        double dx = 0, dy = 0;
        if (!Double.isNaN(puStreakPrevX)) {
            dx = px - puStreakPrevX;
            dy = py - puStreakPrevY;
        }
        puStreakPrevX = px;
        puStreakPrevY = py;
        if (!boosting) {
            return;
        }
        double len = Math.hypot(dx, dy);
        double ux, uy;   // unit vector pointing BACKWARD (opposite of travel)
        if (len < 0.5) {
            ux = -1.0; uy = 0.0;   // default: trail to the left when standing
        } else {
            ux = -dx / len; uy = -dy / len;
        }
        // Perpendicular for slight lateral fan so the streaks have some width.
        final double nx = -uy, ny = ux;
        final int cx = (int) Math.round(px);
        final int cy = (int) Math.round(py) - 16;
        final Graphics2D s = (Graphics2D) g2.create();
        s.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                RenderingHints.VALUE_ANTIALIAS_ON);
        s.setStroke(new BasicStroke(2.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        // Three faint streaks, each flickering gently and offset perpendicular to travel.
        for (int i = 0; i < 3; i++) {
            final double off = (i - 1) * 5.0;   // -5, 0, +5 px sideways
            final double flick = 0.5 + 0.5 * Math.sin(
                    worldClockMs / 1000.0 * 2.0 * Math.PI * 6.0 + i * 1.7);
            final float a = (float) (0.16 + 0.20 * flick);
            final double back = 16.0 + i * 6.0 + flick * 6.0;   // how far behind to reach
            final double sx = cx + nx * off;
            final double sy = cy + ny * off;
            final double ex = sx + ux * back;
            final double ey = sy + uy * back;
            s.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, a));
            s.setColor(new Color(255, 226, 90));
            s.draw(new java.awt.geom.Line2D.Double(sx, sy, ex, ey));
        }
        s.dispose();
    }

    /* Applies the ability for a just-collected power-up, keyed by its stable kind tag. */
    private void applyPowerUpEffect(String kind) {
        switch (kind) {
            case "SPEED":
                speedBoostUntilMs = worldClockMs + SPEED_BOOST_DURATION_MS;
                setPlayerSpeedMultiplier(SPEED_BOOST_MULTIPLIER);
                break;
            case "REGEN":
                // Restore to full; HealthModel.heal clamps to MAX_HEALTH and will not
                // resurrect a dead player, so the health limit is never exceeded.
                healthModel.heal(HealthModel.MAX_HEALTH);
                break;
            case "SHIELD":
                ecoShieldActive = true;
                break;
            default:
                break;
        }
    }

    /*
     * Restores the player's normal speed the instant a Speed Boost times out. Runs every
     * frame (before the empty-list return) so the boost expires even with no power-ups
     * left to draw. Idempotent once the multiplier is already back to 1.0.
     */
    private void updateSpeedBoostTimer() {
        if (speedBoostUntilMs != 0L && worldClockMs >= speedBoostUntilMs) {
            speedBoostUntilMs = 0L;
            setPlayerSpeedMultiplier(1.0);
        }
    }

    /* Cancels any active Speed Boost and restores normal speed (used on level reset). */
    private void cancelSpeedBoost() {
        speedBoostUntilMs = 0L;
        setPlayerSpeedMultiplier(1.0);
    }

    /* Sets the player's movement speed multiplier, if an ArcherSprite is present. */
    private void setPlayerSpeedMultiplier(double m) {
        if (!sprites.isEmpty() && sprites.get(0) instanceof ArcherSprite) {
            ((ArcherSprite) sprites.get(0)).setSpeedMultiplier(m);
        }
    }

    /*
     * Eco-Shield gate checked at every enemy-damage site. If a shield is active it is
     * consumed (exactly one hit) and the method returns true, telling the caller to skip
     * applying damage (and to skip the damage flash / i-frame arming). Once spent it
     * returns false forever (until the next Eco Shield is collected) so subsequent hits
     * damage the player normally through the untouched HealthModel sink.
     */
    private boolean tryAbsorbHit() {
        if (ecoShieldActive) {
            ecoShieldActive = false;
            return true;
        }
        return false;
    }

    /*
     * Draws a soft, CIRCULAR protective bubble fully surrounding the player while the Eco
     * Shield is active. The whole effect is CLIPPED to an ellipse centred on the player's
     * torso, so the area OUTSIDE the circle stays completely transparent — there is no
     * square, filled rectangle or box-shaped glow anywhere. Inside the circle the bubble is
     * essentially see-through (only a faint blue-green tint) so the character is always
     * visible, with a layered glowing rim and a slow rotating shimmer highlight for life.
     *
     * It is rendered in the caller's CURRENT world/camera transform (so it tracks the moving
     * and zooming player exactly like everything else in the world layer), stays circular
     * regardless of movement or facing (it is a pure oval), and is purely cosmetic — it
     * changes no collision, position or health state, and is removed the same frame the
     * shield absorbs a hit (ecoShieldActive flips false in tryAbsorbHit).
     */
    private void drawEcoShieldBubble(Graphics2D g2, double x, double y) {
        final int cx = (int) Math.round(x);
        final int cy = (int) Math.round(y) - 18;   // centred on the torso, not the feet
        // Gentle ~0.8 Hz breathing of the radius so the bubble feels alive (visual only).
        final double pulse = 0.5 + 0.5 * Math.sin(worldClockMs / 1000.0 * 2.0 * Math.PI * 0.8);
        final int r = (int) Math.round(26 + pulse * 2.0);   // 26..28 px — clears the sprite
        final Graphics2D s = (Graphics2D) g2.create();
        s.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                RenderingHints.VALUE_ANTIALIAS_ON);
        // Clip EVERYTHING to the bubble disc so nothing rectangular can ever bleed outside.
        s.setClip(new Ellipse2D.Double(cx - r, cy - r, 2 * r, 2 * r));
        // Very faint see-through interior tint (blue-green), stronger near the rim via a
        // radial gradient that runs transparent -> translucent, all inside the clip.
        final RadialGradientPaint inner = new RadialGradientPaint(
                new java.awt.geom.Point2D.Float(cx, cy), r,
                new float[] {0.0f, 0.72f, 1.0f},
                new Color[] {
                    new Color(140, 230, 200, 6),      // near-clear centre
                    new Color(120, 220, 235, 22),     // soft mid tint
                    new Color(110, 225, 220, 70)});   // gentle glow toward the rim
        s.setPaint(inner);
        s.fill(new Ellipse2D.Double(cx - r, cy - r, 2 * r, 2 * r));
        // Layered glowing rim: a wide soft ring + a crisp bright ring, both stroked ovals.
        s.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER,
                (float) (0.28 + 0.12 * pulse)));
        s.setColor(new Color(120, 225, 210));
        s.setStroke(new BasicStroke(4.5f));
        s.draw(new Ellipse2D.Double(cx - r + 2, cy - r + 2, 2 * r - 4, 2 * r - 4));
        s.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER,
                (float) (0.70 + 0.20 * pulse)));
        s.setColor(new Color(196, 245, 255));
        s.setStroke(new BasicStroke(1.5f));
        s.draw(new Ellipse2D.Double(cx - r + 1, cy - r + 1, 2 * r - 2, 2 * r - 2));
        // Shimmer: a short bright arc that slowly orbits the rim, suggesting a glossy sphere.
        final double spin = (worldClockMs % 3000L) / 3000.0 * Math.PI * 2.0;
        s.setColor(new Color(235, 255, 255, 200));
        s.setStroke(new BasicStroke(2.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        s.draw(new java.awt.geom.Arc2D.Double(cx - r + 1, cy - r + 1, 2 * r - 2, 2 * r - 2,
                Math.toDegrees(spin), 46.0, java.awt.geom.Arc2D.OPEN));
        s.dispose();
    }

    // ============================================================================
    // GREEN DUMPSTER BOTTLE-DEPOSIT SYSTEM  (purely additive)
    // ----------------------------------------------------------------------------
    // Exactly five green dumpsters line the outer edges of suitable parks and
    // residential/garden blocks across the 1600x1200 world. Each is rendered from
    // the supplied "Dumpster 3 - Animated" sprite sheet (6 frames of a 70x80 cell),
    // plays its animation continuously and camera-locked (it is drawn live every
    // frame at a fixed WORLD anchor, exactly like the animated trees), keeps an
    // independent 0/3 capacity, shows a small capacity label pinned above it in the
    // world, and lets the player deposit carried bottles by pressing E while stood
    // within its interaction radius. None sits in the abandoned industrial zone.
    // This system only READS the existing bottlesCollected inventory and WRITES it
    // back down on a deposit; it introduces no second inventory, changes no pickup
    // locations, and touches no movement/collision/health/map layout.
    // ============================================================================
    // Maximum bottles any single dumpster can hold before it reports "full".
    private static final int DUMPSTER_MAX = 3;
    // Feet-to-foot interaction radius (world px). The player must clearly stand beside
    // the dumpster (its drawn footprint is ~35 px wide) before E deposits anything.
    private static final double DUMPSTER_RANGE = 50.0;
    // Uniform sprite scale (aspect preserved, nearest-neighbour) so the 70x80 frame
    // lands at ~35x40 world px — a touch larger than the ~29x31 trash bins it joins,
    // reading correctly as a big recycling dumpster without dominating the scene.
    private static final double DUMPSTER_SCALE = 0.5;
    // Source sprite sheet + per-cell geometry + per-frame durations (ms) for the loop.
    private static final String DUMPSTER_FILE = "Dumpster 3 - Animated_spritesheet.png";
    private static final int DUMPSTER_CELL_W = 70;
    private static final int DUMPSTER_CELL_H = 80;
    private static final int[] DUMPSTER_DUR = {120, 120, 120, 120, 240, 360};
    // Drawn footprint used for collision + overlap checks (derived from the scale).
    private static final int DUMPSTER_DW = (int) Math.round(DUMPSTER_CELL_W * DUMPSTER_SCALE);
    private static final int DUMPSTER_DH = (int) Math.round(DUMPSTER_CELL_H * DUMPSTER_SCALE);
    // Hand-authored SEED foot positions {worldX, worldY}. Each is snapped by a small
    // local search to the nearest genuinely-clear open grass within its own block
    // (off roads/sidewalks, off every building/pond/path/prop footprint, clear of every
    // bottle spot and the industrial zone), so final placement is guaranteed safe.
    // Seeds sit on the outer edges of distinct green/residential areas: the pond park
    // (row1), the right park (row2), the lower park (row3) and two residential blocks —
    // never the abandoned top-left industrial plot, and never clustered together.
    private static final int[][] DUMPSTER_SEEDS = {
        {606,  344},    // A  Park (row 1, mid-left)        — outer (north) block edge, just beside the top park-path spine
        {1430, 700},    // B  Park (row 2, far right)       — right-edge lawn
        {880,  1010},   // C  Park (row 3, mid)             — left-edge lawn
        {470,  1150},   // D  Residential (row 3, mid-left) — lower block-edge frontage
        {150,  812},    // E  Residential (row 2, left)     — lower block-edge frontage
    };
    // Themes whose blocks are eligible to host a dumpster (green + residential areas).
    private static final java.util.Set<String> DUMPSTER_OK_THEMES =
            new java.util.HashSet<>(java.util.Arrays.asList("park", "garden", "res"));

    // Loaded animation frames (each cropped to the sheet's common content box so every
    // frame shares one bottom-centre anchor and never jitters), built once per world.
    private BufferedImage[] dumpsterFrames;
    // Sum of DUMPSTER_DUR — the loop length in ms (drives frame selection).
    private int dumpsterTotal = 0;
    // The five live dumpsters + a one-shot build guard mirroring bottlesBuilt.
    private final ArrayList<Dumpster> dumpsters = new ArrayList<>();
    private boolean dumpstersBuilt = false;
    // Nearest dumpster currently within interaction range (recomputed each paint); the
    // prompt and the deposit both target this one. Null when the player is nowhere near.
    private Dumpster activeDumpster = null;
    // Edge-triggered E state: the key-press binding raises justPressed once per physical
    // press (ignoring OS auto-repeat) and the paint loop consumes it. heldIn tracks the
    // raw pressed state so a press only counts after the key has been released again.
    private boolean dumpsterKeyHeld = false;
    private boolean dumpsterKeyJustPressed = false;
    // A brief transient result toast ("Dumpster full", "Deposited 2", "No bottles")
    // shown above the dumpster the player last acted on, keyed to the shared world clock.
    private String depositMsg = null;
    private long depositMsgUntil = 0;
    private Dumpster depositMsgTarget = null;

    /*
     * One interactive green dumpster. Stores its fixed bottom-centre WORLD anchor
     * (cx, by) and an independent current fill level (0..DUMPSTER_MAX). The animation
     * phase only desynchronises neighbours visually; position, footprint and capacity
     * are unaffected by it, so collision and the label never move.
     */
    private static final class Dumpster {
        final int cx, by;     // bottom-centre (foot) anchor in world coordinates
        final int phase;      // start offset into the shared frame loop (ms)
        int count;            // bottles currently deposited (0..DUMPSTER_MAX)
        Dumpster(int cx, int by, int phase) {
            this.cx = cx;
            this.by = by;
            this.phase = phase;
            this.count = 0;
        }
    }

    /*
     * Load the six dumpster frames once, cropped to the union of their opaque content
     * boxes (identical anti-jitter technique to loadNature). The sheet's frames already
     * fill their full 70x80 cells, so this keeps the bottom-centre ground anchor aligned
     * across every frame — the animation never shifts the sprite's feet.
     */
    private void loadDumpsterFrames() {
        dumpsterFrames = null;
        dumpsterTotal = 0;
        BufferedImage sheet = null;
        try {
            sheet = ImageIO.read(new File(DUMPSTER_FILE));
        } catch (IOException e) {
            System.err.println("Could not load dumpster sheet: " + DUMPSTER_FILE
                    + " (" + e.getMessage() + ")");
        }
        if (sheet == null) {
            return;    // missing asset: drawDumpsters simply draws nothing
        }
        int nf = Math.max(1, sheet.getWidth() / DUMPSTER_CELL_W);
        Rectangle[] boxes = new Rectangle[nf];
        int minx = Integer.MAX_VALUE, miny = Integer.MAX_VALUE;
        int maxx = -1, maxy = -1;
        for (int i = 0; i < nf; i++) {
            BufferedImage cell = crop(sheet, i * DUMPSTER_CELL_W, 0,
                    DUMPSTER_CELL_W, DUMPSTER_CELL_H);
            boxes[i] = opaqueBounds(cell);
            minx = Math.min(minx, boxes[i].x);
            miny = Math.min(miny, boxes[i].y);
            maxx = Math.max(maxx, boxes[i].x + boxes[i].width);
            maxy = Math.max(maxy, boxes[i].y + boxes[i].height);
        }
        Rectangle union = new Rectangle(minx, miny,
                Math.max(1, maxx - minx), Math.max(1, maxy - miny));
        BufferedImage[] frames = new BufferedImage[nf];
        for (int i = 0; i < nf; i++) {
            frames[i] = crop(sheet, i * DUMPSTER_CELL_W + union.x, union.y,
                    union.width, union.height);
        }
        dumpsterFrames = frames;
        int s = 0;
        for (int d : DUMPSTER_DUR) {
            s += d;
        }
        dumpsterTotal = Math.max(1, s);
    }

    /* Choose the nearest frame index for a clock+phase, mirroring AnimatedTree.draw. */
    private int dumpsterFrameIndex(long clockMs, int phase) {
        int t = (int) (((clockMs + phase) % dumpsterTotal + dumpsterTotal) % dumpsterTotal);
        int idx = 0;
        for (int i = 0; i < dumpsterFrames.length; i++) {
            if (t < DUMPSTER_DUR[i]) {
                idx = i;
                break;
            }
            t -= DUMPSTER_DUR[i];
            idx = i;
        }
        return idx;
    }

    /*
     * True if a dumpster footprint centred-bottom on (cx,by) is a legal, clear spot.
     * Tests ONLY against genuine physical obstacles, never against walkable decor:
     *   • stays inside its own eligible block,
     *   • clear of every road + sidewalk band (onRoad),
     *   • clear of every solid the player already collides with — buildings, tree
     *     trunks, poles, cars, vending machines, bins, boxes, signs and the pond
     *     (the authoritative solidRects list — NOT `occupied`, which also holds
     *     walkable park flagstones and little plants a dumpster may sit among),
     *   • keeps every building doorway open,
     *   • outside the abandoned industrial plot,
     *   • a walkable gap from every bottle pickup so no pickup is buried,
     *   • a minimum separation from already-placed dumpsters so the five DISTRIBUTE
     *     across the map instead of clustering in one block's corner.
     */
    private boolean dumpsterSpotClear(int cx, int by, Rectangle blk) {
        Rectangle rect = new Rectangle(cx - DUMPSTER_DW / 2, by - DUMPSTER_DH,
                DUMPSTER_DW, DUMPSTER_DH);
        if (!within(blk, rect, 2) || onRoad(rect, 2) || blocksEntrance(rect)) {
            return false;
        }
        // Stay out of the abandoned industrial plot entirely.
        if (cx >= IND_X0 && cx <= IND_X1 && by >= IND_Y0 && by <= IND_Y1) {
            return false;
        }
        // Expand the footprint a few px so a dumpster never visually kisses a wall,
        // trunk, pole, car or the pond water, and test that against every solid.
        Rectangle pad = new Rectangle(rect.x - 3, rect.y - 3,
                rect.width + 6, rect.height + 6);
        for (Rectangle s : solidRects) {
            if (pad.intersects(s)) {
                return false;
            }
        }
        // Never sit on top of (or bury) a bottle pickup — keep a walkable gap so every
        // existing pickup stays reachable.
        for (int[] spot : BOTTLE_SPOTS) {
            if (Math.hypot(cx - spot[0], by - spot[1]) < 34) {
                return false;
            }
        }
        // Keep the five apart (distinct areas, not a cluster).
        for (Dumpster d : dumpsters) {
            if (Math.hypot(cx - d.cx, by - d.by) < 80) {
                return false;
            }
        }
        return true;
    }

    /*
     * Build the five dumpsters once. For each authored seed we find the block that
     * contains it; only green/residential blocks qualify. The seed is then snapped to
     * the nearest genuinely-clear open cell within a search radius (so placement is
     * provably off every road, building, tree, pole, car, sign, pond, prop, bottle and
     * the industrial zone) and registered as a solid the player walks up to but not
     * through. If a seed cannot resolve (should not happen with the chosen seeds) it is
     * skipped, never substituted into an unsafe spot.
     */
    private void ensureDumpstersBuilt() {
        if (dumpstersBuilt) {
            return;
        }
        dumpstersBuilt = true;
        if (dumpsterFrames == null) {
            loadDumpsterFrames();
        }
        int placed = 0;
        for (int[] seed : DUMPSTER_SEEDS) {
            Rectangle blk = blockAtTheme(seed[0], seed[1], DUMPSTER_OK_THEMES);
            if (blk == null) {
                continue;    // seed not inside an eligible green/residential block
            }
            int cx = seed[0];
            int by = seed[1];
            boolean ok = dumpsterSpotClear(cx, by, blk);
            // Outward spiral to the nearest legal open cell if the exact seed is busy.
            for (int rad = 8; !ok && rad <= 132; rad += 4) {
                int steps = Math.max(12, rad / 2);
                for (int k = 0; k < steps && !ok; k++) {
                    double ang = 2.0 * Math.PI * k / steps;
                    int tx = (int) Math.round(seed[0] + rad * Math.cos(ang));
                    int ty = (int) Math.round(seed[1] + rad * Math.sin(ang));
                    if (dumpsterSpotClear(tx, ty, blk)) {
                        cx = tx;
                        by = ty;
                        ok = true;
                    }
                }
            }
            if (!ok) {
                continue;    // no safe spot near this seed — leave it out
            }
            // Reserve the footprint (so a later rebuild / neighbour sees it occupied)
            // and add a feet-aligned solid the player collides with.
            Rectangle rect = new Rectangle(cx - DUMPSTER_DW / 2, by - DUMPSTER_DH,
                    DUMPSTER_DW, DUMPSTER_DH);
            occupied.add(rect);
            barriers.add(rect);
            addSolid(footRect(cx, by, DUMPSTER_DW, DUMPSTER_DH));
            dumpsters.add(new Dumpster(cx, by, placed * 170));
            placed++;
        }
        // Hand the (now dumpster-augmented) solid list back to the player so movement
        // blocks against them too. This only ADDS footprints to the existing list;
        // every prior obstacle is unchanged.
        pushSolidsToPlayer();
    }

    /* First block whose theme is in `themes` and whose rect contains (x,y); or null. */
    private Rectangle blockAtTheme(int x, int y, java.util.Set<String> themes) {
        for (BlockRef b : blocks) {
            if (themes.contains(b.theme) && b.rect.contains(x, y)) {
                return b.rect;
            }
        }
        return null;
    }

    /* The dumpster nearest the player's feet, but only within DUMPSTER_RANGE; else null. */
    private Dumpster nearestDumpster(Sprite player) {
        if (player == null || dumpsters.isEmpty()) {
            return null;
        }
        final double px = player.getX();
        final double py = player.getY();
        Dumpster best = null;
        double bestD = Double.MAX_VALUE;
        for (Dumpster d : dumpsters) {
            double dist = Math.hypot(px - d.cx, py - d.by);
            if (dist <= DUMPSTER_RANGE && dist < bestD) {
                bestD = dist;
                best = d;
            }
        }
        return best;
    }

    /*
     * Handles one edge-triggered E press (consumed in the paint loop): if the player is
     * within range of a dumpster, move as many carried bottles as fit into it. The whole
     * operation conserves bottles — every deposited bottle is subtracted from the shared
     * inventory in the same step it is added to that dumpster's count — and is clamped so
     * a dumpster never exceeds DUMPSTER_MAX and the inventory never goes below zero. A
     * press with no dumpster in range does nothing. One press = at most one deposit.
     */
    private void consumeDumpsterKey(Sprite player) {
        if (!dumpsterKeyJustPressed) {
            return;
        }
        dumpsterKeyJustPressed = false;
        Dumpster d = activeDumpster;
        if (d == null) {
            return;    // pressing E with no dumpster in range deposits nothing
        }
        if (d.count >= DUMPSTER_MAX) {
            flashDeposit(d, "Dumpster full");
            return;
        }
        if (bottlesCollected <= 0) {
            flashDeposit(d, "No bottles to deposit");
            return;
        }
        int space = DUMPSTER_MAX - d.count;
        int move = Math.min(space, bottlesCollected);
        d.count += move;
        bottlesCollected -= move;
        // Count exactly the bottles moved out of the shared inventory into THIS
        // dumpster toward the global recycled total (clamped to the world's bottle
        // count so the HUD never exceeds 10/10, though 10 total pickups already cap it).
        totalDepositedBottles = Math.min(BOTTLE_TOTAL, totalDepositedBottles + move);
        flashDeposit(d, "Deposited " + move + " bottle" + (move == 1 ? "" : "s"));
    }

    /* Sets the short result toast shown above `d`. */
    private void flashDeposit(Dumpster d, String msg) {
        depositMsg = msg;
        depositMsgTarget = d;
        depositMsgUntil = worldClockMs + 1300;
    }

    /*
     * Draws every dumpster's animated frame in WORLD space (the caller holds the camera
     * transform), bottom-centre anchored like every other prop. Because the frames are
     * keyed to the shared wall-clock and the anchor is a fixed world coordinate, the
     * animation runs smoothly and stays perfectly locked to the ground as the camera
     * pans — nothing is stretched, cropped or shifted.
     */
    private void drawDumpsters(Graphics2D g2) {
        if (dumpsterFrames == null || dumpsters.isEmpty()) {
            return;
        }
        int w = Math.max(1, (int) Math.round(DUMPSTER_CELL_W * DUMPSTER_SCALE));
        int h = Math.max(1, (int) Math.round(DUMPSTER_CELL_H * DUMPSTER_SCALE));
        Graphics2D g = (Graphics2D) g2.create();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        for (Dumpster d : dumpsters) {
            int idx = dumpsterFrameIndex(worldClockMs, d.phase);
            g.drawImage(dumpsterFrames[idx], d.cx - w / 2, d.by - h, w, h, null);
        }
        g.dispose();
    }

    /*
     * Draws the per-dumpster capacity labels and the contextual E prompt in SCREEN
     * space, but at each dumpster's PROJECTED world position. This keeps every label
     * pinned to its dumpster (it slides with the camera exactly as the sprite does)
     * while staying a constant, readable pixel size at any zoom — and the labels sit
     * out over the map, clearly distinct from the bottom-right inventory counter.
     */
    private void drawDumpsterUi(Graphics2D g2, int camX, int camY, double scale,
            int offX, int offY, int viewW, int viewH) {
        if (dumpsters.isEmpty()) {
            return;
        }
        final boolean msgLive = depositMsg != null && worldClockMs < depositMsgUntil;
        Graphics2D ui = (Graphics2D) g2.create();
        try {
            // Clip every label to the EXACT letterboxed game viewport rectangle — the
            // same device-space region the world sprites (and thus the dumpsters
            // themselves) are clipped to in paintComponent. Because the clip is set in
            // screen coordinates it is immune to any later transform, so a capacity
            // label is only ever painted where its dumpster would also be visible: a
            // dumpster scrolled fully out of the 800x600 frame drops its label with it,
            // and a partially-visible dumpster has its label hard-clipped at the frame
            // edge instead of bleeding into the surrounding green margin.
            ui.setClip(offX, offY, viewW, viewH);
            ui.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            ui.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                    RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            for (Dumpster d : dumpsters) {
                int topScreenY = offY + (int) Math.round((d.by - DUMPSTER_DH - camY) * scale);
                int cxScreen = offX + (int) Math.round((d.cx - camX) * scale);
                // Cheap early-out: skip dumpsters whose anchor is FAR outside the
                // viewport (the generous margins guarantee we never skip a label that
                // the viewport clip would still show a slice of).
                if (cxScreen < offX - 200 || cxScreen > offX + viewW + 200
                        || topScreenY < offY - 80 || topScreenY > offY + viewH + 80) {
                    continue;
                }
                // (1) Small always-on capacity badge a few px above the dumpster lid.
                drawBadge(ui, d.count + "/" + DUMPSTER_MAX, cxScreen, topScreenY - 8,
                        false);
                // (2) Contextual line above the badge: the result toast if this dumpster
                //     just flashed one, otherwise the interaction prompt for the nearby one.
                String ctx = null;
                if (msgLive && depositMsgTarget == d) {
                    ctx = depositMsg;
                } else if (d == activeDumpster) {
                    ctx = (d.count >= DUMPSTER_MAX)
                            ? "Dumpster full" : "Press E to deposit bottles";
                }
                if (ctx != null) {
                    drawBadge(ui, ctx, cxScreen, topScreenY - 26, true);
                }
            }
        } finally {
            ui.dispose();
        }
    }

    /*
     * Draws the readable ability label (e.g. "SPEED BOOST +15%") above every not-yet-
     * collected power-up. Like the dumpster badges this runs in pure SCREEN space AFTER the
     * world camera transform has been reset (see the call in paintComponent), and projects
     * each power-up's world position with the SAME offX + (world - cam) * scale mapping the
     * dumpster UI uses. Consequences that satisfy the requirements:
     *   • The label FOLLOWS the power-up's world position and tracks the moving camera, but
     *     its on-screen text size stays CONSTANT (independent of zoom) so it is always
     *     readable and can never shrink into illegibility.
     *   • It is painted after the world (trees, buildings, sprites), so it can never be
     *     occluded by or disappear behind scenery.
     *   • It is clipped to the letterboxed game viewport, so a power-up scrolled off-screen
     *     drops its label with it instead of bleeding into the margin.
     * The text uses the game's own 5x7 PixelFont for a consistent pixel-art look, on a
     * small translucent dark plate for contrast against any background. A collected
     * power-up is gone from the list, so its label disappears immediately too.
     */
    private void drawPowerUpLabels(Graphics2D g2, int camX, int camY, double scale,
            int offX, int offY, int viewW, int viewH) {
        ensurePowerUpsBuilt();
        if (powerUps.isEmpty()) {
            return;
        }
        final int fScale = 2;          // device px per font pixel -> 10px-tall glyphs
        Graphics2D ui = (Graphics2D) g2.create();
        try {
            ui.setClip(offX, offY, viewW, viewH);
            for (PowerUp pu : powerUps) {
                // World point just above the sprite's top edge (a small gap above it).
                final double worldTopY = pu.getY() - pu.drawnHeight() - 4.0;
                final int cxScreen = offX + (int) Math.round((pu.getX() - camX) * scale);
                final int topScreenY = offY
                        + (int) Math.round((worldTopY - camY) * scale);
                final String text = pu.label();
                final int tw = PixelFont.width(text, fScale);
                final int th = PixelFont.height(fScale);
                // Cheap early-out for anchors far outside the viewport (generous margin).
                if (cxScreen < offX - 240 || cxScreen > offX + viewW + 240
                        || topScreenY < offY - 40 || topScreenY > offY + viewH + 40) {
                    continue;
                }
                final int padX = 5;
                final int padY = 3;
                final int bw = tw + 2 * padX;
                final int bh = th + 2 * padY;
                final int bx = cxScreen - bw / 2;
                final int by = topScreenY - bh;   // plate bottom sits at the anchor point
                // Translucent dark plate for guaranteed contrast over any background.
                ui.setColor(new Color(0, 0, 0, 165));
                ui.fillRoundRect(bx, by, bw, bh, 6, 6);
                // Crisp pixel-art label.
                PixelFont.draw(ui, text, bx + padX, by + padY, fScale,
                        new Color(225, 255, 225));
            }
        } finally {
            ui.dispose();
        }
    }

    /* Draws one rounded, translucent, centre-aligned text badge (capacity/prompt/toast). */
    private void drawBadge(Graphics2D ui, String text, int cxScreen, int baseY,
            boolean isPrompt) {
        Font f = new Font("SansSerif", Font.BOLD, isPrompt ? 12 : 11);
        ui.setFont(f);
        FontMetrics fm = ui.getFontMetrics();
        int tw = fm.stringWidth(text);
        int th = fm.getHeight();
        int padX = 6;
        int padY = 2;
        int bw = tw + 2 * padX;
        int bh = th + 2 * padY;
        int bx = cxScreen - bw / 2;
        int by = baseY - bh;
        ui.setColor(new Color(0, 0, 0, 150));
        ui.fillRoundRect(bx, by, bw, bh, 8, 8);
        ui.setColor(isPrompt ? new Color(220, 255, 220) : new Color(235, 245, 235));
        ui.drawString(text, bx + padX, by + padY + fm.getAscent());
    }

    /*
     * Advances the bottle pickups by one frame: builds the list lazily, auto-collects
     * any bottle the player has walked within PICKUP_RADIUS of (no key press), then draws
     * every remaining bottle with a gentle vertical bob and a subtle twinkling sparkle.
     *
     * MUST be called from inside paintComponent while the graphics transform is still in
     * WORLD space (between the camera translate and the g2.setTransform(old) restore).
     * Because the bottle positions are stored in world coordinates and the bob is a pure
     * function of the shared wall-clock, the animation tracks the camera automatically and
     * looks identical at any zoom — no per-camera bookkeeping is needed.
     *
     * Collection mutates only `bottles` (removes the picked bottle) and `bottlesCollected`
     * (increments the counter). Removing the sprite the instant it is collected guarantees
     * each bottle is picked up exactly once and that the inventory always matches.
     */
    private void updateAndDrawBottles(Graphics2D g2, Sprite player, boolean collectEnabled) {
        ensureBottlesBuilt();
        if (bottles.isEmpty()) {
            return;
        }
        final double px = player.getX();
        final double py = player.getY();

        final java.util.Iterator<BottleCollectible> it = bottles.iterator();
        while (it.hasNext()) {
            final BottleCollectible b = it.next();
            // Automatic proximity pickup — straight centre-to-centre distance from the
            // player's feet pivot to the bottle's ground anchor. Collection is SUPPRESSED
            // while a level transition is running (collectEnabled == false) so the frozen
            // player cannot pick up bottles during the fade, but every remaining bottle is
            // still drawn so the world looks intact under the fade.
            final double dx = px - b.x;
            final double dy = py - b.y;
            if (collectEnabled && Math.hypot(dx, dy) <= PICKUP_RADIUS) {
                it.remove();                 // disappears permanently for the session
                bottlesCollected++;          // inventory updates the same frame
                continue;
            }
            drawSingleBottle(g2, b);
        }
    }

    /*
     * Draws one uncollected bottle (crumpled-bottle pack) with a small bobbing motion and a
     * few twinkling sparkle points. The per-bottle `phase` is derived from its fixed world
     * position so neighbouring bottles are desynchronised (they do not all bob in lockstep)
     * yet each bottle's animation stays perfectly stable as the camera pans.
     */
    private void drawSingleBottle(Graphics2D g2, BottleCollectible b) {
        final double phase = b.x * 0.05 + b.y * 0.07;
        // Gentle bob: ~2px vertical sweep at a calm ~0.9 Hz, in WORLD px.
        final double bob = (Math.sin(worldClockMs / 1000.0 * 2.0 * Math.PI * 0.9 + phase)
                + 1.0) * 1.0;            // 0..2 px above the ground anchor
        final int cx = (int) Math.round(b.x);
        final int by = (int) Math.round(b.y - bob);

        // Soft contact shadow pinned to the ground (does NOT bob) so the floating sprite
        // still reads as sitting on the grass and stays visually anchored while it moves.
        final Graphics2D sh = (Graphics2D) g2.create();
        sh.setComposite(AlphaComposite.getInstance(
                AlphaComposite.SRC_OVER, 0.22f));
        sh.setColor(new Color(0, 0, 0));
        sh.fillOval(cx - 9, (int) Math.round(b.y) - 2, 18, 5);
        sh.dispose();

        drawPackScaled(g2, pack("bottle_crumpled"), cx, by, BOTTLE_SCALE);

        // Subtle shining / sparkling halo: three tiny four-point sparkles orbiting the
        // bottle top, each fading in and out on its own clock so the glint twinkles.
        drawSparkle(g2, cx, by, -10, -8, phase + 0.0);
        drawSparkle(g2, cx, by, 9, -4, phase + 2.1);
        drawSparkle(g2, cx, by, 1, -13, phase + 4.2);
    }

    /*
     * A single twinkling sparkle drawn as a small white cross/star. Its size and opacity
     * pulse together via a raised sine so it reads as a brief glint rather than a constant
     * dot. Drawn in world space; the parent camera transform positions it on screen.
     */
    private void drawSparkle(Graphics2D g2, int cx, int by,
            int ox, int oy, double phase) {
        // Pulse 0..1 with a short bright window (sin^3 keeps glints brief and sparkly).
        double t = Math.sin(worldClockMs / 1000.0 * 2.0 * Math.PI * 1.3 + phase);
        t = Math.max(0.0, t);
        final double a = t * t * t;
        if (a <= 0.02) {
            return;
        }
        final int sx = cx + ox;
        final int sy = by + oy;
        final int r = (int) Math.round(1.0 + a * 2.5);   // 1..3.5 px arms
        final Graphics2D s = (Graphics2D) g2.create();
        s.setComposite(AlphaComposite.getInstance(
                AlphaComposite.SRC_OVER, (float) (0.35 + 0.65 * a)));
        s.setColor(new Color(255, 255, 255));
        s.fillRect(sx - r, sy, 2 * r + 1, 1);             // horizontal arm
        s.fillRect(sx, sy - r, 1, 2 * r + 1);             // vertical arm
        // faint warmer core
        s.setColor(new Color(255, 250, 205));
        s.fillRect(sx, sy, 1, 1);
        s.dispose();
    }

    /*
     * Bottom-right recycling HUD, drawn in SCREEN space after the world (matching the
     * bottom-left hearts) and anchored to the SAME letterboxed game viewport the hearts
     * use (offsetX/offsetY/drawW/drawH), inset ~20px from the right and bottom so it
     * never moves or scales with the camera. It stacks two translucent counter plates,
     * right-aligned to the same edge:
     *   TOP    — static green-dumpster icon + "DUMPED: x/10" (total bottles successfully
     *            deposited across every dumpster this session; the /10 recycling target).
     *   BELOW  — clean-bottle icon + the number of bottles currently CARRIED only (no
     *            "/10"). Updated live on both collection and deposit.
     * Styling, font, padding and plate shape are identical between the two so they read
     * as one consistent HUD. Purely additive: no gameplay, layout or other HUD changes.
     */
    private void drawBottleInventoryHud(Graphics2D g2,
            int offsetX, int offsetY, int drawW, int drawH) {
        if (drawW <= 0 || drawH <= 0) {
            return;
        }
        final Graphics2D hud = (Graphics2D) g2.create();
        try {
            hud.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            hud.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                    RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

            final Font font = new Font("SansSerif", Font.BOLD, 16);
            hud.setFont(font);
            final FontMetrics fm = hud.getFontMetrics();
            final int textH = fm.getHeight();

            // Shared geometry — identical for both plates for a consistent HUD.
            final int iconSize = Math.max(16, textH);
            final int pad = 8;            // plate padding (matches HeartHud)
            final int gap = 6;            // icon <-> text gap
            final int arc = 10;
            final int margin = 20;        // ~20px from the viewport's right & bottom edges
            final int vGap = 6;           // vertical gap between the two stacked plates
            final int plateH = pad + iconSize + pad;

            // TOP plate: total recycled / global target.
            final String topLabel = "DUMPED: " + totalDepositedBottles + "/" + BOTTLE_TOTAL;
            // BOTTOM plate: bottles currently carried only (NO "/10").
            final String bottomLabel = "" + bottlesCollected;

            final Pack dumpsterIcon = pack("dumpster_hud");
            final Pack bottleIcon = pack("bottle_clean");

            // Fit the wide dumpster frame into the square icon slot with a fractional
            // scale (keeps its aspect; never grows past iconSize). The clean bottle keeps
            // the original integer scale so its look is unchanged from before.
            final double dmpScale = Math.max(0.1,
                    (double) iconSize / Math.max(1, dumpsterIcon.ch));
            final double bottleScale = Math.max(1,
                    (int) Math.round((double) iconSize / Math.max(1, bottleIcon.ch)));

            // Bottom plate anchored to the lower-right corner, as before; top plate sits
            // directly above it. Both share the same right edge, so they align cleanly.
            final int bottomW = pad + iconSize + gap + fm.stringWidth(bottomLabel) + pad;
            final int topW = pad + iconSize + gap + fm.stringWidth(topLabel) + pad;
            final int bottomX = offsetX + drawW - margin - bottomW;
            final int topX = offsetX + drawW - margin - topW;
            final int bottomY = offsetY + drawH - margin - plateH;
            final int topY = bottomY - vGap - plateH;

            drawCounterPlate(hud, dumpsterIcon, dmpScale, topX, topY, topW, plateH,
                    iconSize, pad, gap, arc, topLabel, fm, textH);
            drawCounterPlate(hud, bottleIcon, bottleScale, bottomX, bottomY, bottomW, plateH,
                    iconSize, pad, gap, arc, bottomLabel, fm, textH);
        } finally {
            hud.dispose();
        }
    }

    /*
     * Draws one bottom-right HUD counter plate: a subtle dark translucent rounded rect,
     * a bottom-centre-anchored icon on the left, and its label text baseline-aligned and
     * vertically centred to the right. Shared by the DUMPED and carry counters so both are
     * pixel-for-pixel consistent in size, spacing, typography and colour.
     */
    private void drawCounterPlate(Graphics2D hud, Pack icon, double iconScale,
            int plateX, int plateY, int plateW, int plateH, int iconSize, int pad,
            int gap, int arc, String label, FontMetrics fm, int textH) {
        // Subtle dark translucent plate for readability, identical styling to hearts.
        hud.setColor(new Color(0, 0, 0, 90));
        hud.fillRoundRect(plateX, plateY, plateW, plateH, arc, arc);

        // Icon, vertically centred inside the plate, left side (bottom-anchored slot).
        drawPackScaled(hud, icon,
                plateX + pad + iconSize / 2,
                plateY + plateH - pad, iconScale);

        // Label text, baseline-aligned and vertically centred next to the icon.
        hud.setColor(new Color(235, 245, 235));
        hud.drawString(label,
                plateX + pad + iconSize + gap,
                plateY + pad + fm.getAscent()
                        + (iconSize - textH) / 2);
    }

    /*
     * Sets/clears the player's movement freeze used while a level transition is in
     * progress. Safe to call when no ArcherSprite is present (no-op). Only touches the
     * player's own frozen flag — no other game state is altered.
     */
    private void setPlayerFrozen(boolean f) {
        if (!sprites.isEmpty() && sprites.get(0) instanceof ArcherSprite) {
            ((ArcherSprite) sprites.get(0)).setFrozen(f);
        }
    }

    // ============================================================================
    //  LEVEL OBJECTIVE HUD + LEVEL-TRANSITION STATE MACHINE
    // ============================================================================

    /*
     * Picks the shared pixel-font scale for the two TOP-corner HUD plates (the top-left
     * level objective and the top-right skip instruction). Both plates sit on the SAME top
     * row, so they must use an identical scale and be sized so they never collide. This
     * returns the largest integer scale (2, else 1) at which the WIDEST objective line and
     * the whole skip line, each wrapped in its own plate padding and separated by
     * HUD_MIN_GAP, together fit inside the viewport's drawable width. It is consulted by
     * both draw methods so their geometry always agrees and no overlap is possible.
     */
    private int topHudScale(int drawW) {
        final String[] lines = currentObjectiveLines();
        for (int scale = 2; scale >= 1; scale--) {
            int objW = 0;
            for (final String ln : lines) {
                objW = Math.max(objW, PixelFont.width(ln, scale));
            }
            final int skipW = PixelFont.width(SKIP_HINT, scale);
            final int needed = 2 * HUD_MARGIN
                    + (objW + 2 * HUD_PAD_X) + (skipW + 2 * HUD_PAD_X) + HUD_MIN_GAP;
            if (needed <= drawW) {
                return scale;
            }
        }
        return 1;
    }

    /*
     * Draws the level objective pinned to the TOP-LEFT corner of the letterboxed game
     * viewport (offsetX/offsetY/drawW/drawH), just inside the left edge with HUD_MARGIN of
     * padding from the top and left, so it never moves with the camera. The text is shown
     * across EXACTLY TWO left-aligned lines (see OBJECTIVE_L1 / OBJECTIVE_L2) using the
     * blocky PixelFont (retro 8-bit) at the shared topHudScale, on a subtle dark
     * translucent plate for readability over any part of the map. Its FIRST line shares the
     * same top edge as the top-right skip instruction so the two read as one aligned HUD row.
     */
    private void drawObjectiveHud(Graphics2D g2, int offsetX, int offsetY,
            int drawW, int drawH) {
        if (drawW <= 0 || drawH <= 0) {
            return;
        }
        final String[] lines = currentObjectiveLines();
        final int scale = topHudScale(drawW);
        final int padX = HUD_PAD_X;
        final int padY = HUD_PAD_Y;
        // Widest of the two objective lines drives the plate width; both lines stay
        // left-aligned to the same inner edge.
        int objW = 0;
        for (final String ln : lines) {
            objW = Math.max(objW, PixelFont.width(ln, scale));
        }
        final int lineH = PixelFont.height(scale);
        final int textH = lineH * lines.length + HUD_LINE_GAP * (lines.length - 1);
        final int plateX = offsetX + HUD_MARGIN;
        final int plateY = offsetY + HUD_MARGIN;
        final int plateW = objW + 2 * padX;
        final int plateH = textH + 2 * padY;

        final Graphics2D hud = (Graphics2D) g2.create();
        try {
            // Subtle dark translucent plate for readability (matches the other HUD plates).
            hud.setColor(new Color(0, 0, 0, 110));
            hud.fillRoundRect(plateX, plateY, plateW, plateH, 8, 8);
            // Crisp, blocky retro glyphs — no anti-aliasing / smoothing involved. Draw the
            // two objective lines stacked, each left-aligned to the plate's inner left edge.
            int ty = plateY + padY;
            for (final String ln : lines) {
                PixelFont.draw(hud, ln, plateX + padX, ty, scale,
                        new Color(235, 245, 235));
                ty += lineH + HUD_LINE_GAP;
            }
        } finally {
            hud.dispose();
        }
    }

    /*
     * Draws the single-line skip instruction ("PRESS N TO SKIP THIS LEVEL") pinned to the
     * TOP-RIGHT corner of the letterboxed game viewport (offsetX/offsetY/drawW/drawH),
     * right-aligned with HUD_MARGIN of padding from the right edge, so it never moves with
     * the camera. It uses the identical blocky PixelFont (retro 8-bit), the SAME shared
     * topHudScale, and the same dark translucent plate styling as the top-left objective so
     * the two read as one HUD. Its PLATE TOP EDGE is the same offsetY + HUD_MARGIN the
     * objective plate uses, which makes the instruction's first (only) line begin at exactly
     * the same vertical position as the objective's first line — never lower, centred, or
     * floating beneath it. The shared topHudScale reserves HUD_MIN_GAP between the two
     * plates, so on one line it can never overlap the objective or the bottom HUD.
     */
    private void drawSkipHintHud(Graphics2D g2, int offsetX, int offsetY,
            int drawW, int drawH) {
        if (drawW <= 0 || drawH <= 0) {
            return;
        }
        final int padX = HUD_PAD_X;
        final int padY = HUD_PAD_Y;
        // Same scale the objective uses, so the two top-corner plates agree and never collide.
        final int scale = topHudScale(drawW);

        // Single, non-wrapping line: keep it on ONE row, sized to fit the available width.
        final String text = SKIP_HINT;
        final int textW = PixelFont.width(text, scale);
        final int textH = PixelFont.height(scale);
        final int plateW = textW + 2 * padX;
        final int plateH = textH + 2 * padY;
        final int plateX = offsetX + drawW - HUD_MARGIN - plateW;   // right-aligned inset
        // Top edge identical to the objective plate, so both begin on the same row.
        final int plateY = offsetY + HUD_MARGIN;

        final Graphics2D hud = (Graphics2D) g2.create();
        try {
            hud.setColor(new Color(0, 0, 0, 110));
            hud.fillRoundRect(plateX, plateY, plateW, plateH, 8, 8);
            PixelFont.draw(hud, text, plateX + padX, plateY + padY, scale,
                    new Color(235, 245, 235));
        } finally {
            hud.dispose();
        }
    }

    /*
     * One-shot completion test. When every bottle has been DEPOSITED (not merely
     * collected) in Level 1, the world total has been reached, no transition is running,
     * and the latch is still clear, start the fade transition EXACTLY once. The latch and
     * the phase check together guarantee the trigger can never re-arm or double-fire.
     */
    private void checkLevelCompletion() {
        if (levelTransitionDone) {
            return;
        }
        if (transitionPhase != TRANS_NONE) {
            return;
        }
        // Only Levels 1 and 2 advance to a following level (1 -> 2 and 2 -> 3). Level 3 is
        // the final authored level, so once every bottle is deposited there is no further
        // transition to arm. The per-level swap re-arms levelTransitionDone at the black
        // midpoint, so each level's completion can fire exactly once.
        if (level != LEVEL_ONE && level != LEVEL_TWO) {
            return;
        }
        if (totalDepositedBottles >= BOTTLE_TOTAL) {
            startLevelTransition();
        }
    }

    // ============================================================================
    //  FULL-SCREEN END-STATE OVERLAY LOGIC (GAME OVER / YOU WON)
    // ============================================================================

    /*
     * The single end-state detector, called once per frame AFTER the level-completion
     * test (so a Level 3 win never races a same-frame transition). It latches an
     * overlay EXACTLY once:
     *   • GAME OVER — the instant the player's health reaches 0 in ANY level
     *     (HealthModel.isGameOver()).
     *   • YOU WON — only when the FINAL level (Level 3) has every one of its 10
     *     bottles DEPOSITED (not merely collected) AND the player is still alive.
     * Entering either overlay freezes the player and, together with `overlay !=
     * OVERLAY_NONE` gating the per-frame simulation, halts movement, enemy movement,
     * enemy attacks, projectile movement, bottle collection and recycling deposits.
     * The overlay stays latched (no auto-clear) until the player picks RESTART/EXIT
     * on the screen itself, so the trigger can never re-fire.
     */
    private void checkEndStates() {
        if (overlay != OVERLAY_NONE) {
            return;                       // already showing an end screen
        }
        if (healthModel.isGameOver()) {
            enterOverlay(OVERLAY_GAME_OVER);
            return;
        }
        // Victory: the FINAL level (Level 3) with all 10 bottles deposited. Guarded by
        // the transition-phase check so a win can never be raised mid-fade; Levels 1/2
        // completion is handled by checkLevelTransition (advance), never by this test.
        if (transitionPhase == TRANS_NONE
                && level == LEVEL_THREE
                && totalDepositedBottles >= BOTTLE_TOTAL) {
            enterOverlay(OVERLAY_YOU_WON);
        }
    }

    /*
     * Latches the chosen end-state overlay: freezes the player and resets the menu
     * highlight to the first option. Idempotent for the active overlay; the justPressed
     * latches are cleared so a key press made on the same frame the overlay appears
     * cannot immediately confirm an option.
     */
    private void enterOverlay(int which) {
        overlay = which;
        overlaySelection = 0;
        menuUpJustPressed = false;
        menuDownJustPressed = false;
        menuConfirmJustPressed = false;
        setPlayerFrozen(true);            // halt movement for the whole overlay
    }

    /*
     * Consumes one frame of overlay menu input and acts on it. Only runs while an
     * overlay is latched. Up/W and Down/S (and the arrows) move the highlight (clamped
     * to the two options); Enter/Space confirms the highlighted option:
     *   option 0 — RESTART / PLAY AGAIN -> restartGame()
     *   option 1 — EXIT                 -> exitGame()
     * Holding a key yields at most one action (the press latches are edge-triggered).
     */
    private void consumeOverlayInput() {
        if (overlay == OVERLAY_NONE) {
            return;
        }
        if (menuUpJustPressed) {
            menuUpJustPressed = false;
            if (overlaySelection > 0) {
                overlaySelection--;
            }
        }
        if (menuDownJustPressed) {
            menuDownJustPressed = false;
            if (overlaySelection < 1) {
                overlaySelection++;
            }
        }
        if (menuConfirmJustPressed) {
            menuConfirmJustPressed = false;
            if (overlaySelection == 0) {
                restartGame();
            } else {
                exitGame();
            }
        }
    }

    /*
     * Full reset back to a fresh run: clears the latched overlay, restores health,
     * returns to Level 1 with a brand-new set of 10 bottles, disarms the enemy systems,
     * wipes the player and re-arms the movement controls, and respawns the archer at the
     * fixed spawn clearing. It reuses the SAME primitives the level transition uses
     * (resetLevelBottles) so per-level state is consistent; nothing about the static map
     * is rebuilt (it is already authored once).
     */
    /*
     * Restarts a fresh Level 1 run and, like a brand-new launch from the title, REPLAYS the
     * "LEVEL 1" intro flash: it clears the latched Game Over / You Won overlay and arms the
     * SAME fade-to-black -> "LEVEL 1" card -> fade-in transition that PLAY uses (via
     * transitionFromTitle). The actual fresh-state reset (health, level, enemies, bottles,
     * player respawn) is performed at the black midpoint by performTitleHandoff(), so the
     * restart and the title launch share one identical reset+flash code path. The player is
     * frozen for the whole transition and control resumes at FADE_IN's end.
     */
    private void restartGame() {
        overlay = OVERLAY_NONE;
        overlaySelection = 0;
        // Re-arm the one-shot completion latch and mark this fade as a fresh Level 1 launch so
        // the black-midpoint swap routes to performTitleHandoff() instead of advancing levels.
        levelTransitionDone = false;
        transitionFromTitle = true;
        transitionPhase = TRANS_FADE_OUT;
        transitionStartMs = worldClockMs;
        setPlayerFrozen(true);            // halted until the LEVEL 1 fade-in completes
        // Swallow any pending menu presses so they cannot leak into the new run.
        menuUpJustPressed = false;
        menuDownJustPressed = false;
        menuConfirmJustPressed = false;
    }

    /*
     * Exits the application cleanly from the EXIT menu option by closing the top-level
     * frame that hosts this panel (which triggers the frame's EXIT_ON_CLOSE default).
     * Falls back to a direct JVM exit if no ancestor window can be found.
     */
    private void exitGame() {
        Window w = SwingUtilities.getWindowAncestor(this);
        if (w != null) {
            w.dispose();
        } else {
            System.exit(0);
        }
    }

    /*
     * Arms the shared fade-to-black -> title-card -> fade-in transition exactly once and
     * freezes the player for its whole duration. Used by BOTH normal objective completion
     * and the manual N-skip so the two can never diverge. The one-shot latch and phase
     * check together guarantee it cannot re-arm while a transition is already running.
     */
    private void startLevelTransition() {
        transitionPhase = TRANS_FADE_OUT;
        transitionStartMs = worldClockMs;
        levelTransitionDone = true;     // arm the one-shot latch immediately
        setPlayerFrozen(true);          // halt movement for the whole transition
    }

    /*
     * Consumes one edge-triggered N (skip) press and, when valid, arms the SAME
     * level-transition used by normal completion: it skips straight to the next level via
     * the existing fade-to-black -> title card -> fade-in machine (the black-midpoint
     * swapToLevelTwo() resets the per-level bottle/deposit counters and arms the new
     * level's objective + gameplay state, so the next level initialises correctly).
     *
     * Guarded by the same one-shot latch (levelTransitionDone) and phase check as the
     * completion trigger, so a skip can never double-fire, can never re-arm once the next
     * level is already loaded, and does not interfere with normal objective completion.
     * The press latch itself is cleared up front, so holding N yields at most one skip.
     */
    private void consumeSkipKey() {
        if (!skipKeyJustPressed) {
            return;
        }
        skipKeyJustPressed = false;             // consume regardless: one press, one attempt
        if (levelTransitionDone) {              // already advanced — nothing further to skip to
            return;
        }
        if (transitionPhase != TRANS_NONE) {    // a transition is already running
            return;
        }
        // Only Levels 1 and 2 have a following level to skip into (1 -> 2, 2 -> 3); Level 3
        // is the final level, so the skip key does nothing once it is loaded.
        if (level != LEVEL_ONE && level != LEVEL_TWO) {
            return;
        }
        startLevelTransition();
    }

    /*
     * Advances the transition state machine by comparing the shared world clock against
     * the phase start. Phase order: fade-out -> [swap to Level 2 at the black midpoint]
     * -> title hold -> fade-in -> back to normal. The player swap resets the bottle /
     * deposit counters and rebuilds a fresh set of 10 pickups for Level 2 while keeping
     * the player's position, health and the entire map untouched.
     */
    private void updateTransition() {
        if (transitionPhase == TRANS_NONE) {
            return;
        }
        final long elapsed = worldClockMs - transitionStartMs;
        switch (transitionPhase) {
            case TRANS_FADE_OUT:
                if (elapsed >= TRANS_FADE_MS) {
                    performLevelSwap();     // do the state swap under full black
                    transitionPhase = TRANS_HOLD;
                    transitionStartMs = worldClockMs;
                }
                break;
            case TRANS_HOLD:
                if (elapsed >= TRANS_HOLD_MS) {
                    transitionPhase = TRANS_FADE_IN;
                    transitionStartMs = worldClockMs;
                }
                break;
            case TRANS_FADE_IN:
                if (elapsed >= TRANS_FADE_MS) {
                    transitionPhase = TRANS_NONE;
                    setPlayerFrozen(false); // resume control once the screen is fully back
                }
                break;
            default:
                transitionPhase = TRANS_NONE;
                break;
        }
    }

    /*
     * Dispatches the black-midpoint level swap to the correct per-level routine based on
     * the level CURRENTLY loaded (i.e. BEFORE the swap). Level 1 -> Level 2, Level 2 ->
     * Level 3. Level 3 is the final level so it never advances further (completion/skip are
     * both gated to Levels 1 and 2, so this is never even reached from Level 3).
     */
    private void performLevelSwap() {
        // A title -> Level 1 fade is handled specially: the black-midpoint swap builds a
        // completely fresh Level 1 run instead of advancing an existing level.
        if (transitionFromTitle) {
            performTitleHandoff();
            return;
        }
        if (level == LEVEL_ONE) {
            swapToLevelTwo();
        } else if (level == LEVEL_TWO) {
            swapToLevelThree();
        }
    }

    /*
     * Shared per-level reset. Clears ONLY the per-level bottle/recycling progress so the
     * incoming level starts with a fresh set of 10 bottles: held count and the global
     * deposited total return to 0, every dumpster's fill is cleared, and the pickup set is
     * un-built so it is rebuilt (same authored spots) on the next paint. Player
     * position/health, the map, dumpster/bottle placement rules and all collision are
     * preserved. Re-arms the one-shot completion latch so the NEWLY loaded level can trigger
     * its own transition once its 10 bottles are deposited (the running transition's
     * phase check keeps it from firing until the fade fully completes).
     */
    private void resetLevelBottles() {
        bottlesCollected = 0;
        totalDepositedBottles = 0;
        for (Dumpster d : dumpsters) {
            d.count = 0;
        }
        bottles.clear();
        bottlesBuilt = false;             // forces a fresh 10-bottle set next paint
        // Re-arm the per-level power-up set so each new level respawns one fresh Speed
        // Boost / Regeneration / Eco Shield (and a restart back to Level 1 builds none,
        // because ensurePowerUpsBuilt is gated on level >= LEVEL_TWO). Any in-flight
        // power-up effects are cancelled here too so they never leak across levels.
        powerUps.clear();
        powerUpsBuilt = false;            // forces a fresh power-up set next paint
        cancelSpeedBoost();               // drop any lingering speed multiplier
        puParticles.clear();              // no lingering collection bursts across levels
        puStreakPrevX = Double.NaN;       // reset speed-streak direction sampler
        puStreakPrevY = Double.NaN;
        ecoShieldActive = false;          // shield does not persist across levels
        activeDumpster = null;
        depositMsg = null;
        depositMsgTarget = null;
        depositMsgUntil = 0;
        dumpsterKeyJustPressed = false;
        levelTransitionDone = false;      // re-arm so this new level can complete/skip too
    }

    /*
     * Performs the Level 1 -> Level 2 swap once, at the black midpoint. Arms the Acid Slime
     * enemy system (for the whole rest of the run) and resets the per-level bottle/recycling
     * progress via resetLevelBottles().
     */
    private void swapToLevelTwo() {
        level = LEVEL_TWO;
        initAcidSlimes();          // Arm the Acid Slime enemy for the rest of the run.
        resetLevelBottles();
    }

    /*
     * Performs the Level 2 -> Level 3 swap once, at the black midpoint. Everything from
     * Level 2 is preserved EXACTLY: the map, environment, player, movement, collisions,
     * bottle collection, recycling dumpsters, HUD, the already-armed Acid Slime system and
     * all combat are untouched. The ONLY addition is arming the Pollution Ghost system
     * (initPollutionGhosts), which then coexists with the slimes for Level 3. The per-level
     * bottle/recycling progress is reset so the player starts Level 3 with a fresh set of
     * 10 bottles.
     */
    private void swapToLevelThree() {
        level = LEVEL_THREE;
        // Slimes are already active from Level 2 and stay active; do NOT re-init them here
        // (that would reset their spawn schedule). Only add the new Level 3 enemy type.
        initPollutionGhosts();
        resetLevelBottles();
    }

    /*
     * Paints the transition overlay in pure SCREEN space, on top of the whole window
     * (including any letterbox). Computes the black wash opacity from the current phase:
     *   FADE_OUT : 0 -> 1 over TRANS_FADE_MS   (screen gradually dims to black)
     *   HOLD     : fully black, centred "LEVEL 2" pixel title card
     *   FADE_IN  : 1 -> 0 over TRANS_FADE_MS   (screen gradually reveals the game again)
     */
    private void drawTransitionOverlay(Graphics2D g2, int pw, int ph) {
        if (transitionPhase == TRANS_NONE || pw <= 0 || ph <= 0) {
            return;
        }
        final long elapsed = worldClockMs - transitionStartMs;
        float alpha;
        boolean showTitle = false;
        if (transitionPhase == TRANS_FADE_OUT) {
            alpha = (float) Math.min(1.0, elapsed / (double) TRANS_FADE_MS);
        } else if (transitionPhase == TRANS_HOLD) {
            alpha = 1.0f;
            showTitle = true;
        } else { // TRANS_FADE_IN
            alpha = (float) Math.max(0.0, 1.0 - elapsed / (double) TRANS_FADE_MS);
            showTitle = true;   // keep the title until the screen is fully revealed
        }

        final Graphics2D ov = (Graphics2D) g2.create();
        try {
            ov.setComposite(AlphaComposite.getInstance(
                    AlphaComposite.SRC_OVER, alpha));
            ov.setColor(Color.BLACK);
            ov.fillRect(0, 0, pw, ph);
            if (showTitle) {
                // The swap to the next level happens at the black midpoint (end of FADE_OUT),
                // so by the time the title is drawn `level` already holds the NEW level number.
                // This reads "LEVEL 2" for the 1->2 transition and "LEVEL 3" for the 2->3 one,
                // reusing the exact same title-card rendering, font, scale and centring.
                final String title = "LEVEL " + level;
                int scale = 12;
                final int maxW = (int) (pw * 0.8);
                while (scale > 1 && PixelFont.width(title, scale) > maxW) {
                    scale--;
                }
                final int tw = PixelFont.width(title, scale);
                final int th = PixelFont.height(scale);
                final int tx = (pw - tw) / 2;
                final int ty = (ph - th) / 2;
                PixelFont.draw(ov, title, tx, ty, scale, Color.WHITE);
            }
        } finally {
            ov.dispose();
        }
    }

    // ============================================================================
    //  FULL-SCREEN END-STATE OVERLAY RENDERING (GAME OVER / YOU WON)
    // ============================================================================

    /*
     * Paints the active end-state overlay in pure SCREEN space on top of everything
     * (HUD included), covering the whole window. The backdrop is a heavy, faintly
     * tinted dim wash; centred on the letterboxed game viewport sits a crisp double
     * pixel-art framed panel carrying: a large blocky title (with a hard offset
     * shadow), a muted one-line subtitle, two selectable option "buttons" (the active
     * one inverted on a solid plate with a blinking block arrow), and a small control
     * hint. Everything uses the same PixelFont as the objective HUD and title card so
     * the screens read as one coherent retro set. No-ops when no overlay is latched.
     */
    private void drawEndOverlay(Graphics2D g2, int pw, int ph,
            int offsetX, int offsetY, int drawW, int drawH) {
        if (overlay == OVERLAY_NONE || pw <= 0 || ph <= 0 || drawW <= 0 || drawH <= 0) {
            return;
        }
        final boolean won = (overlay == OVERLAY_YOU_WON);

        // Per-screen palette: a tinted dim wash + frame/title accent + panel plate.
        final Color wash = won ? new Color(2, 34, 16, 208) : new Color(38, 4, 9, 214);
        final Color accent = won ? new Color(116, 234, 124) : new Color(233, 76, 90);
        final Color accentDim = won ? new Color(40, 120, 58) : new Color(120, 30, 40);
        final Color shadow = won ? new Color(8, 54, 26) : new Color(74, 8, 16);
        final Color plate = won ? new Color(6, 20, 12, 236) : new Color(20, 7, 11, 236);
        final Color text = new Color(240, 240, 232);
        final Color textDim = new Color(196, 196, 188);
        final Color darkText = new Color(14, 12, 14);

        final Graphics2D ov = (Graphics2D) g2.create();
        try {
            // 1) full-window tinted dim wash
            ov.setColor(wash);
            ov.fillRect(0, 0, pw, ph);

            // 2) panel geometry, centred on the LETTERBOXED viewport so it sits over
            //    the game world exactly like the HUD plates. The panel is sized large
            //    enough (and tall enough) that the title, subtitle, both option buttons,
            //    the selection cursor and the bottom control-hint line all fit comfortably
            //    INSIDE the inner frame with clear margins, while the whole panel still
            //    stays within the 800x600 letterboxed viewport.
            final int panelW = (int) Math.round(drawW * 0.86);
            final int panelH = (int) Math.round(drawH * 0.72);
            final int panelX = offsetX + (drawW - panelW) / 2;
            final int panelY = offsetY + (drawH - panelH) / 2;
            final int tb = Math.max(3, drawH / 150);   // pixel border thickness

            // Outer frame (accent) -> inset gap -> inner frame (accent dim), classic
            // double-line retro window, all via axis-aligned fillRects (no smoothing).
            drawPixelRectBorder(ov, panelX, panelY, panelW, panelH, tb, accent);
            drawPixelRectBorder(ov, panelX + tb * 2, panelY + tb * 2,
                    panelW - tb * 4, panelH - tb * 4, Math.max(2, tb / 2), accentDim);
            // Solid plate fill inside the inner frame.
            final int innerX = panelX + tb * 3;
            final int innerY = panelY + tb * 3;
            final int innerW = panelW - tb * 6;
            final int innerH = panelH - tb * 6;
            ov.setColor(plate);
            ov.fillRect(innerX, innerY, innerW, innerH);

            // 3) title (largest integer scale that fits the inner width), with a hard
            //    1-cell offset shadow for retro depth.
            final String title = won ? YOU_WON_TITLE : GAME_OVER_TITLE;
            int titleScale = Math.max(4, drawH / 40);
            while (titleScale > 1 && PixelFont.width(title, titleScale) > innerW - tb * 4) {
                titleScale--;
            }
            final int titleW = PixelFont.width(title, titleScale);
            final int titleH = PixelFont.height(titleScale);
            final int titleX = panelX + (panelW - titleW) / 2;
            final int titleY = innerY + tb * 4;
            PixelFont.draw(ov, title, titleX + titleScale, titleY + titleScale,
                    titleScale, shadow);
            PixelFont.draw(ov, title, titleX, titleY, titleScale, accent);

            // 4) subtitle, one muted line centred under the title. Like the title, the
            //    subtitle scale is shrunk (down to the design floor of 2) until its width
            //    fits inside the inner frame with a small margin, so the one-line caption
            //    can never extend past the bordered panel.
            final String subtitle = won ? YOU_WON_SUBTITLE : GAME_OVER_SUBTITLE;
            final int subMaxW = innerW - tb * 4;
            int subFitScale = Math.max(2, titleScale / 3);
            while (subFitScale > 2
                    && PixelFont.width(subtitle, subFitScale) > subMaxW) {
                subFitScale--;
            }
            final int subScale = subFitScale;
            final int subW = PixelFont.width(subtitle, subScale);
            final int subX = panelX + (panelW - subW) / 2;
            final int subY = titleY + titleH + tb * 4;
            PixelFont.draw(ov, subtitle, subX, subY, subScale, textDim);

            // 5) option buttons.
            final String[] options = won ? OVERLAY_OPTIONS_YOU_WON : OVERLAY_OPTIONS_GAME_OVER;
            final int optScale = Math.max(3, titleScale / 2);
            final int optH = PixelFont.height(optScale);
            final int padX = optH;                 // generous horizontal padding
            final int padY = Math.max(4, optScale);
            final int gap = Math.max(6, optH / 2);
            final int btnTop = subY + PixelFont.height(subScale) + tb * 5;

            // All buttons share one width (the widest option) so they read as a column.
            int maxTextW = 0;
            for (final String o : options) {
                maxTextW = Math.max(maxTextW, PixelFont.width(o, optScale));
            }
            final int cursorW = optH + padX / 2;   // room for the block arrow on the left
            final int btnW = cursorW + maxTextW + padX * 2;
            final int btnX = panelX + (panelW - btnW) / 2;

            final boolean blink = ((worldClockMs / 380L) & 1L) == 0L;
            for (int i = 0; i < options.length; i++) {
                final int by = btnTop + i * (optH + padY * 2 + gap);
                final boolean selected = (i == overlaySelection);
                if (selected) {
                    // inverted solid plate with dark text
                    ov.setColor(accent);
                    ov.fillRect(btnX, by, btnW, optH + padY * 2);
                    drawPixelRectBorder(ov, btnX, by, btnW, optH + padY * 2,
                            Math.max(2, tb / 2), darkText);
                } else {
                    // hollow option with a faint frame and light text
                    drawPixelRectBorder(ov, btnX, by, btnW, optH + padY * 2,
                            Math.max(1, tb / 3), accentDim);
                }
                // blinking block arrow cursor to the left of the label (selected only)
                final int labelX = btnX + cursorW + padX;
                final int labelY = by + padY;
                if (selected && blink) {
                    drawBlockArrowRight(ov, btnX + padX, labelY, optH, darkText);
                }
                PixelFont.draw(ov, options[i], labelX, labelY, optScale,
                        selected ? darkText : text);
            }

            // 6) control hint pinned near the panel's inner bottom edge. Shrink the hint
            //    scale (down to a floor of 1) until its full width fits inside the inner
            //    frame with a small margin, so the "W/S ARROWS SELECT  ENTER CONFIRM" line
            //    can never extend past the bordered panel.
            int hintScale = Math.max(1, subScale - 1);
            final int hintMaxW = innerW - tb * 4;
            while (hintScale > 1
                    && PixelFont.width(OVERLAY_CONTROL_HINT, hintScale) > hintMaxW) {
                hintScale--;
            }
            final int hintW = PixelFont.width(OVERLAY_CONTROL_HINT, hintScale);
            final int hintX = panelX + (panelW - hintW) / 2;
            final int hintY = innerY + innerH - PixelFont.height(hintScale) - tb * 2;
            PixelFont.draw(ov, OVERLAY_CONTROL_HINT, hintX, hintY, hintScale, textDim);
        } finally {
            ov.dispose();
        }
    }

    /*
     * Draws a crisp rectangular OUTLINE (border) of the given pixel thickness using
     * four axis-aligned fillRects — no anti-aliasing — so every frame edge stays
     * blocky and perfectly aligned to whole pixels, matching the PixelFont aesthetic.
     */
    private static void drawPixelRectBorder(Graphics2D g, int x, int y, int w, int h,
            int thickness, Color color) {
        final int t = Math.max(1, thickness);
        final Color old = g.getColor();
        g.setColor(color);
        g.fillRect(x, y, w, t);                       // top
        g.fillRect(x, y + h - t, w, t);               // bottom
        g.fillRect(x, y, t, h);                       // left
        g.fillRect(x + w - t, y, t, h);               // right
        g.setColor(old);
    }

    /*
     * Draws a small solid RIGHT-pointing block arrow (selection cursor) as a stack of
     * equal-width columns whose heights shrink left->right, giving a chunky 8-bit
     * triangle built entirely from integer fillRects and vertically centred within
     * `size`.
     */
    private static void drawBlockArrowRight(Graphics2D g, int x, int y, int size,
            Color color) {
        final Color old = g.getColor();
        g.setColor(color);
        final int cols = Math.max(4, size);
        final int cw = Math.max(1, size / cols);
        final int midY = y + size / 2;
        for (int i = 0; i < cols; i++) {
            // column height shrinks from full at the left to 1 at the right tip
            int frac = cols - i;
            int half = Math.max(1, (frac * size) / (2 * cols));
            g.fillRect(x + i * cw, midY - half, cw, 2 * half);
        }
        g.setColor(old);
    }

    // ============================================================================
    //  TITLE SCREEN — building, rendering and input
    // ============================================================================

    /*
     * Builds the title screen's reusable assets EXACTLY ONCE. Reuses the already-loaded
     * nature sprites (loadNature) and the data-driven pack() loader for bushes/plants, and
     * slices the in-game archer's right-facing IDLE frames straight from PLAYER_SHEET. It
     * never builds the game world (no rebuildBackground call) so the map stays unbuilt until
     * PLAY. Decor positions are laid out in LOGICAL 800×600 title coordinates around the
     * edges/corners, leaving the centre clean for the title text and menu.
     */
    private void ensureTitleAssets() {
        if (titleAssetsBuilt) {
            return;
        }
        // Animated foliage assets are required by both the title and the world; load them
        // only if not already present so the later world build can reuse them untouched.
        if (natureFrames.isEmpty()) {
            loadNature();
        }

        titleTrees.clear();
        titleStatic.clear();

        // ---- Animated trees along the corners and side edges (centre kept clean) ----
        final Object[][] trees = {
            {"oak",    58,  150, 2.4},   // top-left
            {"pine",  742,  165, 2.4},   // top-right
            {"autumn", 36,  372, 2.0},   // mid-left
            {"oak",   766,  405, 2.2},   // mid-right
            {"pine",  716,  560, 2.0}    // bottom-right
        };
        int phase = 0;
        for (Object[] t : trees) {
            String key = (String) t[0];
            if (!natureTreeReady(key)) {
                continue;
            }
            BufferedImage[] frames = natureFrames.get(key);
            int[] size = natureSize.get(key);
            int[] dur = NATURE_DUR.get(key);
            if (frames == null || size == null || dur == null) {
                continue;
            }
            titleTrees.add(new AnimatedTree(frames, dur, size[0], size[1],
                    (int) t[1], (int) t[2], (double) t[3], phase));
            phase += 130;   // desynchronise neighbouring sways
        }

        // ---- Static bushes / plants hugging the very edges and bottom margin ----
        // Each entry: { Pack img, Integer cx, Integer by, Double scale }.
        addTitleStatic("bush1", 150, 150, 1.9);
        addTitleStatic("nbush", 640, 150, 1.9);
        addTitleStatic("nberry", 150, 300, 1.8);
        addTitleStatic("bush2", 690, 300, 1.8);
        // The bottom-centre band is reserved for the control hint and the lower-left for the
        // character, so plant decor is pushed to the far left/right edges (and up the side
        // margins) to keep that band clear.
        addTitleStatic("plant1", 24, 560, 2.0);
        addTitleStatic("plant2", 18, 300, 1.9);
        addTitleStatic("plant3", 18, 230, 1.9);
        addTitleStatic("plant4", 782, 300, 1.9);
        addTitleStatic("plant5", 776, 560, 2.0);
        addTitleStatic("nbush", 60, 470, 1.7);
        addTitleStatic("nberry", 760, 470, 1.7);

        // ---- The archer's right-facing IDLE frames, sliced from the same sheet the
        //      player uses in-game (geometry mirrors ArcherSprite: 64×56 cells, idle row
        //      for RIGHT == sheet row 2, 4 frames). ----
        titlePlayerFrames = null;
        try {
            BufferedImage sheet = ImageIO.read(new File(PLAYER_SHEET));
            if (sheet != null) {
                final int fw = 64, fh = 56, row = 2, n = 4;
                BufferedImage[] raw = new BufferedImage[n];
                Rectangle[] box = new Rectangle[n];
                int minx = Integer.MAX_VALUE, miny = Integer.MAX_VALUE;
                int maxx = -1, maxy = -1;
                for (int i = 0; i < n; i++) {
                    raw[i] = crop(sheet, i * fw, row * fh, fw, fh);
                    box[i] = opaqueBounds(raw[i]);
                    minx = Math.min(minx, box[i].x);
                    miny = Math.min(miny, box[i].y);
                    maxx = Math.max(maxx, box[i].x + box[i].width);
                    maxy = Math.max(maxy, box[i].y + box[i].height);
                }
                Rectangle union = new Rectangle(minx, miny,
                        Math.max(1, maxx - minx), Math.max(1, maxy - miny));
                BufferedImage[] uni = new BufferedImage[n];
                for (int i = 0; i < n; i++) {
                    uni[i] = crop(raw[i], union.x, union.y, union.width, union.height);
                }
                titlePlayerFrames = uni;
            }
        } catch (IOException e) {
            titlePlayerFrames = null;   // graceful: title simply omits the character
        }

        titleAssetsBuilt = true;
    }

    /* Registers one trimmed static decor sprite for the title from a pack() asset key. */
    private void addTitleStatic(String key, int cx, int by, double scale) {
        Pack p = naturePacks.containsKey(key) ? naturePacks.get(key) : pack(key);
        if (p == null || p.cw == 0 || p.ch == 0) {
            return;
        }
        titleStatic.add(new Object[]{p, cx, by, scale});
    }

    /*
     * Draws the whole title screen in pure screen space, anchored to the letterboxed
     * 800×600 viewport (the SAME offset/scale math the game camera uses) so every element
     * is independent of the world camera and guaranteed to fit the window. The title is
     * NOT a world render — only existing sprites, the shared PixelFont and pixel-rect
     * borders are used.
     */
    private void renderTitleScreen(Graphics2D g, int pw, int ph) {
        // Navigation only while idle on the title (no key actions during the fade-out).
        if (transitionPhase == TRANS_NONE) {
            consumeTitleInput();
        }
        ensureTitleAssets();

        // Letterbox transform (logical 800×600 → real window), stored for the mouse handler.
        double scale = Math.min((double) pw / GAME_W, (double) ph / GAME_H);
        int drawW = (int) Math.round(GAME_W * scale);
        int drawH = (int) Math.round(GAME_H * scale);
        int offsetX = (pw - drawW) / 2;
        int offsetY = (ph - drawH) / 2;
        titleScale = scale;
        titleOffsetX = offsetX;
        titleOffsetY = offsetY;

        // Fill the outer letterbox margins with the darkest green so there is no bright gap.
        Graphics2D bg = (Graphics2D) g.create();
        bg.setColor(new Color(6, 18, 10));
        bg.fillRect(0, 0, pw, ph);
        bg.dispose();

        final Graphics2D g2 = (Graphics2D) g.create();
        try {
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                    RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            g2.setClip(offsetX, offsetY, drawW, drawH);
            g2.translate(offsetX, offsetY);
            g2.scale(scale, scale);

            final int LW = GAME_W;   // 800
            final int LH = GAME_H;   // 600
            final Color accent = new Color(116, 234, 124);
            final Color accentDim = new Color(40, 120, 58);
            final Color deep = new Color(10, 31, 18);
            final Color shadow = new Color(5, 16, 9);
            final Color textLight = new Color(220, 245, 220);

            // 1) flat dark forest-green field with a slightly brighter mid band.
            g2.setColor(deep);
            g2.fillRect(0, 0, LW, LH);
            g2.setColor(new Color(13, 38, 22));
            g2.fillRect(0, LH / 3, LW, LH / 3);

            // 2) edge/corner decor (animated trees + static bushes/plants), drawn behind
            //    all text and the menu so the centre stays clean.
            for (Object[] e : titleStatic) {
                drawPackScaled(g2, (Pack) e[0], (Integer) e[1], (Integer) e[2],
                        (Double) e[3]);
            }
            for (AnimatedTree t : titleTrees) {
                t.draw(g2, worldClockMs);
            }

            // 3) double pixel-art frame around the whole viewport.
            final int tb = 6;
            drawPixelRectBorder(g2, 4, 4, LW - 8, LH - 8, tb, accent);
            drawPixelRectBorder(g2, 4 + tb * 2, 4 + tb * 2,
                    LW - 8 - tb * 4, LH - 8 - tb * 4, 2, accentDim);

            // 4) title text, two centred lines with glow + hard offset shadow.
            final int titleScalePx = 8;
            drawGlowTitle(g2, TITLE_LINE_1, (LW - PixelFont.width(TITLE_LINE_1, titleScalePx)) / 2,
                    46, titleScalePx, accent, accentDim, shadow);
            drawGlowTitle(g2, TITLE_LINE_2, (LW - PixelFont.width(TITLE_LINE_2, titleScalePx)) / 2,
                    46 + PixelFont.height(titleScalePx) + 12, titleScalePx,
                    accent, accentDim, shadow);

            // 5) PLAY / EXIT menu (centred), styled like the end-overlay options.
            drawTitleMenu(g2, accent, accentDim, shadow, textLight);

            // 6) the player character (bottom-left, right-facing idle) + speech bubble.
            drawTitleCharacter(g2, 95, 552, 3.0, accent, accentDim, textLight);

            // 7) control hint, bottom-centre. Kept small + low so it clears the speech bubble,
            //    the character (bottom-left), the side plant decor and the outer frame.
            int hintScale = 2;
            while (hintScale > 1
                    && PixelFont.width(TITLE_CONTROL_HINT, hintScale) > LW - tb * 8) {
                hintScale--;
            }
            int hw = PixelFont.width(TITLE_CONTROL_HINT, hintScale);
            PixelFont.draw(g2, TITLE_CONTROL_HINT, (LW - hw) / 2,
                    LH - tb * 4 - PixelFont.height(hintScale) - 8, hintScale, accentDim);
        } finally {
            g2.dispose();
        }

        // 8) if a PLAY fade is in progress, paint the SAME transition overlay on top so the
        //    title literally fades to black (then the world build + LEVEL 1 card take over).
        if (transitionPhase != TRANS_NONE) {
            drawTransitionOverlay(g, pw, ph);
        }
    }

    /* Title-line helper: dim glow ring + offset dark shadow + bright fill. */
    private void drawGlowTitle(Graphics2D g2, String s, int x, int y, int scale,
            Color bright, Color glow, Color shadow) {
        PixelFont.draw(g2, s, x + 6, y + 6, scale, shadow);
        PixelFont.draw(g2, s, x - 4, y, scale, glow);
        PixelFont.draw(g2, s, x + 4, y, scale, glow);
        PixelFont.draw(g2, s, x, y - 4, scale, glow);
        PixelFont.draw(g2, s, x, y + 4, scale, glow);
        PixelFont.draw(g2, s, x, y, scale, bright);
    }

    /* Draws the two centred option buttons and records their logical rects for the mouse. */
    private void drawTitleMenu(Graphics2D g2, Color accent, Color accentDim,
            Color shadow, Color textLight) {
        final int optScale = 5;
        final int optH = PixelFont.height(optScale);
        final int padX = optH;
        final int padY = Math.max(4, optScale);
        final int gap = Math.max(8, optH / 2);
        int maxTextW = 0;
        for (String o : TITLE_OPTIONS) {
            maxTextW = Math.max(maxTextW, PixelFont.width(o, optScale));
        }
        final int cursorW = optH + padX / 2;
        final int btnW = cursorW + maxTextW + padX * 2;
        final int btnX = (GAME_W - btnW) / 2;
        final int btnTop = 232;
        final boolean blink = ((worldClockMs / 380L) & 1L) == 0L;
        for (int i = 0; i < TITLE_OPTIONS.length; i++) {
            final int by = btnTop + i * (optH + padY * 2 + gap);
            titleBtnRects[i] = new Rectangle(btnX, by, btnW, optH + padY * 2);
            final boolean selected = (i == titleSelection);
            if (selected) {
                g2.setColor(accent);
                g2.fillRect(btnX, by, btnW, optH + padY * 2);
                drawPixelRectBorder(g2, btnX, by, btnW, optH + padY * 2,
                        Math.max(2, optScale / 2), shadow);
            } else {
                drawPixelRectBorder(g2, btnX, by, btnW, optH + padY * 2,
                        Math.max(1, optScale / 3), accentDim);
            }
            final int labelX = btnX + cursorW + padX;
            final int labelY = by + padY;
            if (selected && blink) {
                drawBlockArrowRight(g2, btnX + padX, labelY, optH, shadow);
            }
            PixelFont.draw(g2, TITLE_OPTIONS[i], labelX, labelY, optScale,
                    selected ? shadow : textLight);
        }
    }

    /*
     * Draws the player character (reusing the right-facing IDLE frames sliced from the game
     * sheet) plus a retro pixel speech bubble whose stepped pointer aims toward her face.
     * The bubble carries the EXACT, verbatim gameplay tip, word-wrapped to fit.
     */
    private void drawTitleCharacter(Graphics2D g2, int feetX, int feetY, double pScale,
            Color accent, Color accentDim, Color textLight) {
        int headCX = feetX;
        int headY = feetY;
        if (titlePlayerFrames != null && titlePlayerFrames.length > 0) {
            final int n = titlePlayerFrames.length;
            BufferedImage frame = titlePlayerFrames[
                    (int) ((worldClockMs / 220L) % n)];
            int w = (int) Math.round(frame.getWidth() * pScale);
            int h = (int) Math.round(frame.getHeight() * pScale);
            Graphics2D pg = (Graphics2D) g2.create();
            pg.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                    RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            pg.drawImage(frame, feetX - w / 2, feetY - h, w, h, null);
            pg.dispose();
            headCX = feetX + w / 4;     // she faces right, so the head sits a touch right
            headY = feetY - (int) (h * 0.78);   // approximate face height
        }

        // Bubble geometry: sits BELOW the PLAY/EXIT menu (the menu's lowest edge is ~y339) with a
        // clear gap to the bottom keyboard hint, and is centred closer to the character on the
        // left so it reads as HER line; the stepped pointer leaves its LEFT edge toward her face.
        final int tipScale = 2;
        final int bx0 = 160, by0 = 400, bw = 568, pad = 16;
        final int maxTextW = bw - pad * 2;
        final int adv = (5 + 1) * tipScale;     // glyph advance (matches PixelFont)
        // Greedy word wrap.
        ArrayList<String> lines = new ArrayList<>();
        final String[] words = TITLE_TIP.split(" ");
        StringBuilder cur = new StringBuilder();
        for (String word : words) {
            String cand = cur.length() == 0 ? word : cur + " " + word;
            if (PixelFont.width(cand, tipScale) <= maxTextW) {
                cur.setLength(0);
                cur.append(cand);
            } else {
                if (cur.length() != 0) {
                    lines.add(cur.toString());
                }
                cur.setLength(0);
                cur.append(word);
            }
        }
        if (cur.length() != 0) {
            lines.add(cur.toString());
        }
        final int lineH = PixelFont.height(tipScale) + 3;
        final int bh = pad * 2 + lines.size() * lineH;

        // Stepped pointer leaving the LEFT edge of the bubble, angling down toward her face.
        final int plate = new Color(8, 22, 13).getRGB();
        final int tailCy = by0 + Math.max(20, bh - 28);   // lower-left, near face height
        g2.setColor(new Color(plate));
        for (int s = 0; s < 4; s++) {
            g2.fillRect(bx0 - s * 9, tailCy + s * 5, 16, 12);
        }
        g2.setColor(accent);
        for (int s = 0; s < 4; s++) {
            drawPixelRectBorder(g2, bx0 - s * 9, tailCy + s * 5, 16, 12, 2, accent);
        }

        // Bubble plate + double frame.
        g2.setColor(new Color(8, 22, 13, 244));
        g2.fillRect(bx0, by0, bw, bh);
        drawPixelRectBorder(g2, bx0, by0, bw, bh, 4, accent);
        drawPixelRectBorder(g2, bx0 + 6, by0 + 6, bw - 12, bh - 12, 2, accentDim);

        int ty = by0 + pad;
        for (String line : lines) {
            PixelFont.draw(g2, line, bx0 + pad, ty, tipScale, textLight);
            ty += lineH;
        }
        // The pointer visually connects to the head; nothing else needed.
        if (headY < by0) {
            headY = by0;
        }
    }

    /*
     * Consumes one frame of title menu keyboard input while the title is showing. Up/W and
     * Down/S move the highlight (clamped to PLAY/EXIT); Enter/Space confirms:
     *   PLAY -> startGameFromTitle()   EXIT -> exitGame()
     * Reuses the SAME edge-triggered menu latches the overlays use.
     */
    private void consumeTitleInput() {
        if (menuUpJustPressed) {
            menuUpJustPressed = false;
            if (titleSelection > 0) {
                titleSelection--;
            }
        }
        if (menuDownJustPressed) {
            menuDownJustPressed = false;
            if (titleSelection < 1) {
                titleSelection++;
            }
        }
        if (menuConfirmJustPressed) {
            menuConfirmJustPressed = false;
            if (titleSelection == 0) {
                startGameFromTitle();
            } else {
                exitGame();
            }
        }
    }

    /*
     * Arms the EXACT Level 1 -> Level 2 fade machine (FADE_OUT -> HOLD -> FADE_IN) but marks
     * it "from title" so the black-midpoint swap builds a fresh Level 1 instead of advancing.
     * The title stays on screen during FADE_OUT (so it visibly fades to black); the world is
     * built under the black HOLD. Player is frozen until FADE_IN completes.
     */
    private void startGameFromTitle() {
        transitionFromTitle = true;
        transitionPhase = TRANS_FADE_OUT;
        transitionStartMs = worldClockMs;
        // Swallow any pending menu presses so they cannot leak into the first game frame.
        menuUpJustPressed = false;
        menuDownJustPressed = false;
        menuConfirmJustPressed = false;
    }

    /*
     * Black-midpoint handoff for a title -> Level 1 transition. Performs a COMPLETELY fresh
     * launch reset (identical to restartGame) but deliberately does NOT touch transitionPhase
     * or transitionStartMs, so the fade continues straight into HOLD ("LEVEL 1") and FADE_IN.
     * Leaves `background` null so the game path of paintComponent builds the world this same
     * frame, under full black.
     */
    private void performTitleHandoff() {
        transitionFromTitle = false;
        titleScreenActive = false;
        healthModel.reset();
        level = LEVEL_ONE;
        slimesActive = false;
        ghostsActive = false;
        acidSlimes.clear();
        slimeProjectiles.clear();
        pollutionGhosts.clear();
        playerArrows.clear();
        playerNextAttackMs = 0;
        playerStrikeActive = false;
        damageFlashActive = false;
        overlay = OVERLAY_NONE;
        overlaySelection = 0;
        // Fresh bottle/recycling totals and re-arm the completion latch for Level 1.
        resetLevelBottles();
        // Brand-new archer at the fixed spawn clearing.
        if (!sprites.isEmpty()) {
            sprites.set(0, new ArcherSprite(PLAYER_SHEET, SPAWN_X, SPAWN_Y));
        } else {
            sprites.add(new ArcherSprite(PLAYER_SHEET, SPAWN_X, SPAWN_Y));
        }
        if (!solidRects.isEmpty()) {
            pushSolidsToPlayer();
        }
        setPlayerFrozen(true);   // resumed by updateTransition at FADE_IN end
    }

    /*
     * Installs a MouseAdapter that lets the mouse hover-highlight and click the PLAY/EXIT
     * options on the title screen (in addition to the keyboard). Window points are mapped
     * back into logical 800×600 title coordinates using the transform stored by
     * renderTitleScreen. Purely additive — gameplay mouse handling is unaffected (there
     * is none) and the listener only acts while the title screen is showing.
     */
    private void installTitleMouseHandler() {
        addMouseListener(new java.awt.event.MouseAdapter() {
            @Override
            public void mousePressed(java.awt.event.MouseEvent e) {
                if (!titleScreenActive || transitionPhase != TRANS_NONE) {
                    return;
                }
                int idx = titleHitTest(e.getX(), e.getY());
                if (idx < 0) {
                    return;
                }
                titleSelection = idx;
                if (idx == 0) {
                    startGameFromTitle();
                } else {
                    exitGame();
                }
            }
        });
        addMouseMotionListener(new java.awt.event.MouseAdapter() {
            @Override
            public void mouseMoved(java.awt.event.MouseEvent e) {
                if (!titleScreenActive || transitionPhase != TRANS_NONE) {
                    return;
                }
                int idx = titleHitTest(e.getX(), e.getY());
                if (idx >= 0) {
                    titleSelection = idx;
                }
            }
        });
    }

    /* Maps a raw window point to a logical title option index (0/1) or -1 if neither. */
    private int titleHitTest(int mx, int my) {
        double lx = (mx - titleOffsetX) / titleScale;
        double ly = (my - titleOffsetY) / titleScale;
        for (int i = 0; i < titleBtnRects.length; i++) {
            Rectangle r = titleBtnRects[i];
            if (r != null && r.contains((int) lx, (int) ly)) {
                return i;
            }
        }
        return -1;
    }

    public GamePanel(Color color) {
        sprites = new ArrayList<>();
        setFocusable(true);
        setBackground(color);

        // Standard Swing key bindings for player movement (WASD + arrows). These
        // fire while the game WINDOW has focus, independent of which child component
        // holds keyboard focus, so no KeyListener focus quirks are involved.
        installPlayerKeyBindings();
        // Title-screen mouse navigation (PLAY / EXIT hover + click). Additive only.
        installTitleMouseHandler();

        // Sets a basic timer that calls repaint on a fixed interval
        new Timer(64, e -> {
            repaint();
            // Flush any buffered graphics so frames appear promptly on Linux/WSL,
            // where Swing/X11 can otherwise lag or tear without an explicit sync.
            SwingUtilities.invokeLater(() -> Toolkit.getDefaultToolkit().sync());
        }).start();
    }

    // Method to add sprites to the game panel
    public void addSprite(Sprite s) {
        this.sprites.add(s);
        // If the world has already been built, give a newly-added player the current
        // solid-obstacle list immediately (covers add-after-build ordering too).
        if (s instanceof ArcherSprite && !solidRects.isEmpty()) {
            pushSolidsToPlayer();
        }
    }

    /*
     * Wires WASD (+ arrow keys) to the player using Swing key bindings rather than a
     * KeyListener. Each direction gets a press action (marks the key held) and a
     * release action (clears it); the actual smooth, continuous, diagonal-normalised
     * motion and facing animation is integrated inside ArcherSprite.draw() every
     * repaint. Movement works as long as the game window is focused. No game
     * mechanics besides reading the player reference are touched here.
     */
    private void installPlayerKeyBindings() {
        InputMap im = getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW);
        ActionMap am = getActionMap();
        bindDirection(im, am, "up", KeyEvent.VK_W, KeyEvent.VK_UP);
        bindDirection(im, am, "down", KeyEvent.VK_S, KeyEvent.VK_DOWN);
        bindDirection(im, am, "left", KeyEvent.VK_A, KeyEvent.VK_LEFT);
        bindDirection(im, am, "right", KeyEvent.VK_D, KeyEvent.VK_RIGHT);
        // Deposit-key (E) binding. Edge-triggered: a press raises the justPressed latch
        // only after the key has been released, so holding E cannot repeatedly deposit —
        // each physical press deposits at most once. This is purely additive; the WASD /
        // arrow movement bindings above are untouched.
        bindDepositKey(im, am);
        // Level-skip key (N) binding. Uses the exact same edge-trigger scheme as the
        // deposit key: the press action raises the latch only on a fresh released->held
        // transition (guarded by skipKeyHeld), so OS auto-repeat can never make holding N
        // skip repeatedly. Purely additive; no other movement/control binding is changed.
        bindSkipKey(im, am);
        // End-overlay menu keys (W/S or Up/Down to move the highlight, Enter/Space to
        // confirm). These RAISE additional justPressed latches alongside the existing
        // movement bindings; they are only ever consumed while a Game Over / You Won
        // overlay is up (the player is frozen then, so movement is suppressed anyway).
        // Purely additive — no movement/deposit/skip binding is changed.
        bindMenuKeys(im, am);
    }

    // Registers ONLY the end-overlay CONFIRM keys (Enter / Space). Up/Down menu
    // navigation is intentionally NOT rebound here: W/S and the arrow keys are already
    // bound to movement by bindDirection(), and a Swing InputMap maps each KeyStroke to
    // exactly ONE action — re-binding them here would overwrite the movement bindings
    // and break the controls. Instead bindDirection() raises the menu up/down latches
    // alongside the existing held-key flags, so the SAME keys drive movement in play and
    // menu navigation on an overlay (where the player is frozen, so movement is moot).
    // Enter and Space are otherwise unused, so binding them here is collision-free.
    private void bindMenuKeys(InputMap im, ActionMap am) {
        bindMenuConfirm(im, am);
    }

    // Wires Enter and Space as the edge-triggered overlay confirm key (press+release
    // pair, auto-repeat suppressed by menuConfirmHeld), mirroring the skip/deposit scheme.
    private void bindMenuConfirm(InputMap im, ActionMap am) {
        final String press = "menu-confirm-press";
        final String release = "menu-confirm-release";
        im.put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0, false), press);
        im.put(KeyStroke.getKeyStroke(KeyEvent.VK_SPACE, 0, false), press);
        im.put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0, true), release);
        im.put(KeyStroke.getKeyStroke(KeyEvent.VK_SPACE, 0, true), release);
        am.put(press, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                if (!menuConfirmHeld) {
                    menuConfirmJustPressed = true;    // fresh press (ignores auto-repeat)
                }
                menuConfirmHeld = true;
            }
        });
        am.put(release, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                menuConfirmHeld = false;              // allow the next press to latch
            }
        });
    }

    // Registers the single level-skip key (N) with a press+release pair. The press action
    // latches skipKeyJustPressed only on a fresh transition from released to held (guarded
    // by skipKeyHeld), which suppresses OS auto-repeat so one hold yields at most one skip.
    private void bindSkipKey(InputMap im, ActionMap am) {
        final String press = "skip-press";
        final String release = "skip-release";
        im.put(KeyStroke.getKeyStroke(KeyEvent.VK_N, 0, false), press);
        im.put(KeyStroke.getKeyStroke(KeyEvent.VK_N, 0, true), release);
        am.put(press, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                if (!skipKeyHeld) {
                    skipKeyJustPressed = true;    // fresh press (ignores auto-repeat)
                }
                skipKeyHeld = true;
            }
        });
        am.put(release, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                skipKeyHeld = false;              // allow the next press to latch
            }
        });
    }

    // Registers the single deposit key (E) with a press+release pair. The press action
    // latches justPressed only on a fresh transition from released to held (guarded by
    // heldIn), which suppresses OS auto-repeat so one hold yields one deposit.
    private void bindDepositKey(InputMap im, ActionMap am) {
        final String press = "deposit-press";
        final String release = "deposit-release";
        im.put(KeyStroke.getKeyStroke(KeyEvent.VK_E, 0, false), press);
        im.put(KeyStroke.getKeyStroke(KeyEvent.VK_E, 0, true), release);
        am.put(press, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                if (!dumpsterKeyHeld) {
                    dumpsterKeyJustPressed = true;    // fresh press (ignores auto-repeat)
                }
                dumpsterKeyHeld = true;
            }
        });
        am.put(release, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                dumpsterKeyHeld = false;              // allow the next press to latch
            }
        });
    }

    // Registers one direction's press+release bindings for two key codes (letter and
    // its matching arrow), each delegating to setPlayerHeld().
    private void bindDirection(InputMap im, ActionMap am, String dir, int keyCode, int altCode) {
        String press = "move-" + dir + "-press";
        String release = "move-" + dir + "-release";
        // KeyStroke with onKeyRelease == false = press; == true = release.
        im.put(KeyStroke.getKeyStroke(keyCode, 0, false), press);
        im.put(KeyStroke.getKeyStroke(altCode, 0, false), press);
        im.put(KeyStroke.getKeyStroke(keyCode, 0, true), release);
        im.put(KeyStroke.getKeyStroke(altCode, 0, true), release);
        am.put(press, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                setPlayerHeld(dir, true);
                // Reuse this SAME W/Up and S/Down press to raise the overlay menu's
                // up/down latches (edge-triggered), so the menu keys never need their
                // own (colliding) KeyStroke binding. When no overlay is up the latch is
                // simply never consumed, so normal movement is completely unaffected.
                if ("up".equals(dir)) {
                    if (!menuUpHeld) {
                        menuUpJustPressed = true;
                    }
                    menuUpHeld = true;
                } else if ("down".equals(dir)) {
                    if (!menuDownHeld) {
                        menuDownJustPressed = true;
                    }
                    menuDownHeld = true;
                }
            }
        });
        am.put(release, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                setPlayerHeld(dir, false);
                if ("up".equals(dir)) {
                    menuUpHeld = false;
                } else if ("down".equals(dir)) {
                    menuDownHeld = false;
                }
            }
        });
    }

    // Forwards a held/not-held flag for one direction to the player sprite, which is
    // always sprites.get(0) when an ArcherSprite has been added. Looks the reference up
    // at event time so it works regardless of when the sprite was added.
    private void setPlayerHeld(String dir, boolean down) {
        if (!sprites.isEmpty() && sprites.get(0) instanceof ArcherSprite) {
            ((ArcherSprite) sprites.get(0)).setHeld(dir, down);
        }
    }

    // Draws a viewport-sized window into the pre-rendered world, centred on the
    // player's position and scaled uniformly to fit the real window (letterboxed).
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);

        int pw = getWidth();
        int ph = getHeight();
        if (pw <= 0 || ph <= 0) {
            return;
        }

        // Advance the shared animation clock from real elapsed wall time, so the tree sway
        // (and the title screen / transition timing) run at the same rate regardless of the
        // repaint interval or window size. This is done BEFORE any branch below so the title
        // screen, the level transition and the world all share one continuous clock.
        long now = System.nanoTime();
        if (lastPaintNanos != 0) {
            worldClockMs += (now - lastPaintNanos) / 1_000_000L;
        }
        lastPaintNanos = now;

        // Advance the (optional) transition state machine once per frame, keyed to the same
        // shared clock so its timing is independent of the repaint interval. It also raises/
        // lowers the player freeze. When a title -> Level 1 fade reaches its black midpoint,
        // performLevelSwap() routes to performTitleHandoff() (see transitionFromTitle), which
        // leaves the title screen and lets the game path build the world under the black HOLD.
        updateTransition();
        final boolean paused = (transitionPhase != TRANS_NONE);

        // ---- TITLE SCREEN (pre-game) -------------------------------------------------
        // While the title is showing we render ONLY the self-contained, camera-independent
        // menu (which also paints the transition overlay on top during a PLAY fade-out) and
        // return early: the game world is intentionally NOT built yet. After PLAY's
        // performTitleHandoff() flips titleScreenActive=false, this branch stops running and
        // control falls through to the normal game path below.
        if (titleScreenActive) {
            renderTitleScreen((Graphics2D) g, pw, ph);
            return;
        }

        // The world is built ONCE at the logical 1600×1200 size (only after PLAY).
        if (background == null) {
            rebuildBackground();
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

        // ---- VIEWPORT CLIP (screen/device space) ----
        // Save the panel's existing clip and restrict ALL world rendering (background
        // blit, trees, buildings, props, player, enemies, projectiles, foreground slices)
        // to the exact letterboxed game viewport rectangle. This is set BEFORE the camera
        // translate/scale transform is applied below, and Java2D stores the clip in device
        // coordinates, so it stays fixed to the on-screen 800×600 frame region regardless of
        // any subsequent world transform. That guarantees no world sprite — including tall
        // or wide sprites whose bounds extend past the camera view rectangle near the world
        // edges — ever bleeds into the green margins surrounding the game. The original clip
        // is restored right before the HUD so the screen-fixed HUD is unaffected.
        final Shape originalClip = g2.getClip();
        g2.setClip(offsetX, offsetY, drawW, drawH);

        // Blit the visible portion of the world, scaled + centred
        if (background != null) {
            g2.drawImage(background,
                    offsetX, offsetY, offsetX + drawW, offsetY + drawH,
                    camX, camY, camX + viewW, camY + viewH,
                    null);
        }

        // (The shared clock was advanced and updateTransition() already ran once at the very
        // top of this method, before the title-screen branch, so both the title and the game
        // share one continuous clock and one transition tick per frame.)
        // `paused` was computed up there. `gameplayHalted` widens `paused` so that ALL simulation and player
        // interaction — movement, enemy movement, enemy attacks, projectile movement,
        // bottle collection and recycling deposits — is suppressed not only during a
        // level transition but for the ENTIRE time a Game Over / You Won overlay is on
        // screen. (Player movement itself is additionally frozen via setPlayerFrozen in
        // enterOverlay; this flag gates the remaining per-frame simulation calls below.)
        final boolean gameplayHalted = paused || (overlay != OVERLAY_NONE);

        // Draw sprites through the same camera + scale transform so they stay
        // aligned with the background.
        AffineTransform old = g2.getTransform();
        g2.translate(offsetX, offsetY);
        g2.scale(scale, scale);
        g2.translate(-camX, -camY);
        // Animated nature overlay: live trees swaying on top of the static background,
        // drawn BELOW the player so the character can pass in front of them. Each tree is
        // rendered at its own fixed world anchor, so animation never changes position or
        // collision — only the displayed frame changes. Animated trees are live overlays that
        // were never baked into the background, so they were never touched by the factory
        // pollution haze and are drawn exactly as before (untinted) both here (behind the
        // player) and in their upper slice below — keeping behind/front consistent.
        for (AnimatedTree t : animatedTrees) {
            t.draw(g2, worldClockMs);
        }
        // ---- Green dumpsters: animated, camera-locked ground furniture ----
        // Built lazily once the blocks/solid lists exist; drawn on the ground just like
        // the animated trees (bottom-centre WORLD anchors) so each plays its sprite-sheet
        // animation smoothly and stays perfectly fixed to the map as the camera pans.
        ensureDumpstersBuilt();
        drawDumpsters(g2);
        // Speed-Boost trail streaks: drawn through the SAME world/camera transform but
        // BEFORE the player sprite so the yellow streaks sit BEHIND the character. The
        // method samples the player's position every frame (for direction) but returns
        // early unless a boost is active, so it is a no-op the rest of the time and never
        // affects movement or collision.
        if (!sprites.isEmpty()) {
            drawSpeedStreaks(g2, sprites.get(0).getX(), sprites.get(0).getY());
        }
        for (Sprite s : sprites) {
            s.draw(g2, s.getX(), s.getY(), WORLD_W, WORLD_H);
        }
        // ---- Plastic bottle collectibles (drawn AFTER the player so they read as
        // pickups on top of everything small, but BEFORE the tall foreground canopy
        // slices so trees still properly overlap them) ----
        // Runs through the SAME world-transform the sprites use, so the bottles and
        // their bob/sparkle animation are camera-locked and continue correctly as the
        // camera moves. Collection is checked here too, so a pickup is registered the
        // same frame the player walks within PICKUP_RADIUS.
        if (!sprites.isEmpty()) {
            updateAndDrawBottles(g2, sprites.get(0), !gameplayHalted);
        }
        // ---- Power-up collectibles (Speed Boost / Regeneration / Eco Shield) ----
        // Drawn through the SAME world + camera transform, right after the bottles, so
        // they sit on the ground and stay camera-locked. They only exist from Level 2 on
        // (ensurePowerUpsBuilt is a no-op on Level 1).
        if (!sprites.isEmpty()) {
            updateAndDrawPowerUps(g2, sprites.get(0), !gameplayHalted);
        }
        // ---- Acid Slimes + their slime-ball projectiles (Level 2+) ----
        // Drawn through the SAME world + camera transform as the player and bottles, so
        // the enemies, their ranged attacks and the on-hit burst stay perfectly locked to
        // the map. Simulation is gated during a transition / after game-over, but the
        // entities keep drawing (frozen) so they never blink out mid-fade.
        if (!sprites.isEmpty()) {
            final boolean slimesEnabled = !gameplayHalted && !healthModel.isGameOver();
            updateAndDrawAcidSlimes(g2, sprites.get(0), slimesEnabled);
        }
        // ---- Pollution Ghosts (Level 3) ----
        // Flying melee chasers drawn through the SAME world + camera transform as the
        // Acid Slimes (armed by swapToLevelThree). Simulation is gated during a
        // transition / after game-over but they keep drawing (frozen) so they never
        // blink out mid-fade. The player's automatic arrow already targets the nearest
        // in-range enemy (slime OR ghost) via stepPlayerAutoAttack, so no extra firing
        // call is needed here.
        if (!sprites.isEmpty()) {
            final boolean ghostsEnabled = !gameplayHalted && !healthModel.isGameOver();
            updateAndDrawPollutionGhosts(g2, sprites.get(0), ghostsEnabled);
        }
        // ---- Foreground upper-portion layer (drawn AFTER the player) ----
        // Redraws only the TOP slice of every tree canopy and light pole so those upper
        // parts overlap the player, while each prop's base/lower portion stays behind (it is
        // still baked in `background` and drawn in the under-player overlay above). This runs
        // through the SAME camera translate/scale as the player, so layering tracks the moving
        // camera and the expanded world automatically. Because this is painted AFTER the
        // pollution haze was baked into the background, every TREE slice is re-composited
        // with the identical saved haze (masked to the canopy silhouette) so the foreground
        // canopy is tinted exactly like the polluted background tree behind it. Light poles
        // were never green/tinted in the background, so their slices are flagged untinted to
        // stay consistent with their baked base. No collision, position, sprite or animation
        // is altered.
        for (ForegroundSprite fg : foregroundStatics) {
            fg.drawUpper(g2, pollutionLayer, pollutionLayerOX, pollutionLayerOY);
        }
        for (AnimatedTree t : animatedTrees) {
            t.drawUpper(g2, worldClockMs);
        }
        // Restore the saved transform so everything from here on is pure SCREEN
        // coordinates and is immune to the camera translate/scale applied above.
        g2.setTransform(old);
        // Restore the original (pre-viewport) clip so the screen-fixed HUD and overlays
        // drawn below are NOT restricted by the world viewport clip and paint in their
        // intended positions (hearts, arrow indicator, counters, objective, skip hint).
        g2.setClip(originalClip);

        // ---- HUD (screen space, drawn AFTER all world/sprite rendering) ----
        // Hearts stay pinned to the bottom-left of the 800x600 window; they do not move
        // with the camera because they are painted outside the world transform.
        // Anchor the HUD to the letterboxed game viewport (offsetX/offsetY/drawW/drawH),
        // so the hearts sit over the map's bottom-left corner, not the outer green margin.
        HeartHud.draw(g2, offsetX, offsetY, drawW, drawH, healthModel);
        // ---- ARROW CHARGE INDICATOR (screen space, left side, above the hearts) ----
        // A pixel-art arrow whose coloured fill sweeps back->tip in lock-step with the
        // player's automatic arrow cooldown. The fraction is DERIVED directly from the
        // real firing state (playerNextAttackMs armed only on an actual shot, vs the
        // worldClockMs clock), so the indicator and the auto-attack can never desync.
        // Shown on EVERY level now: in Level 2+ it tracks the live auto-arrow cooldown;
        // in Level 1 (no auto-attack firing yet) playerNextAttackMs is in the past, so
        // the marker simply rests fully charged, correctly indicating the bow is ready.
        {
            long remaining = playerNextAttackMs - worldClockMs;   // ms until next shot
            double chargeFrac = 1.0 - (double) remaining / (double) PLAYER_AUTO_COOLDOWN_MS;
            if (chargeFrac < 0) {
                chargeFrac = 0;
            } else if (chargeFrac > 1) {
                chargeFrac = 1;
            }
            ArrowChargeHud.draw(g2, offsetX, offsetY, drawW, drawH, chargeFrac, worldClockMs);
        }
        // Bottle inventory counter, pinned to the bottom-RIGHT of the SAME letterboxed
        // game viewport the hearts use, drawn AFTER the world and all game objects in
        // pure screen coordinates (so it never moves or scales with the camera).
        drawBottleInventoryHud(g2, offsetX, offsetY, drawW, drawH);
        // ---- Dumpster interaction UI: nearest-target, one E-deposit, labels & prompt ----
        // Runs in pure screen space AFTER the HUD. The nearest dumpster within range is
        // resolved from the player's WORLD feet position; a single edge-triggered E press
        // (raised by the key binding, consumed here) deposits into it. The capacity labels
        // and prompt are then drawn at each dumpster's PROJECTED screen position, so they
        // track the moving camera while staying a constant readable size.
        if (!sprites.isEmpty()) {
            final Sprite pl = sprites.get(0);
            activeDumpster = nearestDumpster(pl);
            // Deposits are suppressed for the whole duration of a level transition, so the
            // frozen player cannot dump bottles mid-fade. The key latch is left untouched so
            // a press during the fade is simply ignored (not buffered into the next level).
            if (!gameplayHalted) {
                consumeDumpsterKey(pl);
            }
            drawDumpsterUi(g2, camX, camY, scale, offsetX, offsetY, drawW, drawH);
            // ---- POWER-UP ABILITY LABELS (screen space, camera-tracking, pixel font) ----
            // Drawn AFTER the whole world so each readable ability label ("SPEED BOOST
            // +15%", "REFILL HEALTH", "ECO SHIELD") floats above its power-up, follows the
            // camera, keeps a constant readable size and is never hidden behind buildings
            // or scenery. Collected power-ups are no longer in the list, so their labels
            // vanish the same frame they are picked up.
            drawPowerUpLabels(g2, camX, camY, scale, offsetX, offsetY, drawW, drawH);
        }
        // ---- TOP-LEFT LEVEL OBJECTIVE (screen space, camera-immobile, pixel font) ----
        // Anchored to the letterboxed game viewport's top-left corner with a small margin
        // so it never moves with the camera. Drawn before the game-over / transition
        // overlays so those can cover it when active.
        drawObjectiveHud(g2, offsetX, offsetY, drawW, drawH);
        // ---- TOP-RIGHT SKIP INSTRUCTION (screen space, camera-immobile, pixel font) ----
        // Fixed in the top-right corner of the letterboxed game viewport, mirroring the
        // top-left objective's style so the two read as one HUD and never overlap. Hidden
        // on the final level, where there is no further level to skip to.
        if (level != LEVEL_THREE) {
            drawSkipHintHud(g2, offsetX, offsetY, drawW, drawH);
        }
        // ---- LEVEL 1 -> LEVEL 2 completion test (DEPOSITED, not collected) ----
        // The single trigger point: once every bottle has been deposited into a dumpster
        // (totalDepositedBottles reaches the world total) and no transition is running and
        // the one-shot latch is still clear, start the fade transition exactly once.
        checkLevelCompletion();
        // ---- GAME OVER / YOU WON end-state detection ----
        // Runs AFTER checkLevelCompletion so a same-frame Level 3 win never races a
        // transition; latches the pixel-font overlay exactly once and freezes the player.
        checkEndStates();
        // ---- Level-skip via the N key ----
        // Consumes one edge-triggered N press and arms the SAME fade transition as normal
        // completion, reusing the existing progression/transition system untouched.
        consumeSkipKey();
        // ---- End-overlay menu navigation (only acts while an overlay is latched) ----
        consumeOverlayInput();
        // ---- Transition overlay: fade-to-black wash + centred LEVEL 2 title card ----
        // Painted in pure screen space, on top of everything (including the HUD), so the
        // whole game screen dims and the title reads clearly against the black.
        if (paused) {
            drawTransitionOverlay(g2, pw, ph);
        }
        // ---- GAME OVER / YOU WON full-screen pixel overlay (topmost interactive layer) ----
        // Replaces the old plain-font HeartHud banner with the blocky retro end screen.
        if (overlay != OVERLAY_NONE) {
            drawEndOverlay(g2, pw, ph, offsetX, offsetY, drawW, drawH);
        }
        // ---- Red DAMAGE FLASH (screen space, topmost, fixed to the window) ----
        // Painted AFTER the world transform is restored and AFTER the HUD/game-over
        // layers, so it washes the ENTIRE viewport in a fading translucent red whenever
        // the player has actually taken damage. It is screen-locked (does not move or
        // scale with the camera) and sits above the game world.
        drawDamageFlash(g2, pw, ph);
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
        solidRects.clear();
        solidSilBoxes.clear();
        solidSilRects.clear();
        packs.clear();
        // Fresh start for the animated overlay layer + a fresh (deterministic) swap RNG so
        // the same trees are replaced on every rebuild.
        animatedTrees.clear();
        foregroundStatics.clear();
        // Reset the dumpster system so it is rebuilt against the fresh solid/occupied
        // lists on the next paint (its frames reload and its five footprints re-register
        // as solids). The bottle pickup set is intentionally NOT reset here — it is built
        // once and is immutable, so deposits can never duplicate it.
        dumpsters.clear();
        dumpstersBuilt = false;
        dumpsterFrames = null;
        dumpsterTotal = 0;
        activeDumpster = null;
        depositMsg = null;
        depositMsgTarget = null;
        depositMsgUntil = 0;
        dumpsterKeyHeld = false;
        dumpsterKeyJustPressed = false;
        dirtRecord.clear();
        dirtOccupied.clear();
        treeSwapRnd = new Random(5150L);

        // Load the terrain sprite sheet and slice out the seamless grass + water tiles.
        loadTerrain();
        // Load the new road/pavement tileset + the car sprites.
        loadRoadTiles();
        // Load the Pixemith nature-tileset dirt-in-grass tiles (colour-keyed) for the
        // sparse dirt patches, and reset the private dirt RNG (deterministic, no effect
        // on the world `rnd`).
        loadDirtTiles();
        dirtRnd = new Random(99137L);
        loadCars();
        // Load the Pixemith nature trees (animated sheets) + static bushes.
        loadNature();

        // Scratch canvas that receives the two top-left blocks' generation + decoration so
        // their RNG draws and occupancy reservations happen exactly as before, but their
        // pixels (pond, old buildings, trees, paths, rubbish) are discarded instead of
        // baked into `background`. Same size/format as the real background so coordinates
        // line up 1:1.
        scratchImg = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        scratchG = scratchImg.createGraphics();
        scratchG.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                RenderingHints.VALUE_ANTIALIAS_ON);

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
        // The two leftmost blocks are generated on the scratch canvas (their pond/buildings/
        // trees are produced with identical RNG + occupancy so the rest of the city is
        // unchanged, but the pixels never reach `background`). They will be replaced by the
        // combined industrial complex in step 8.
        drawPark(scratchG, block("park", 6, 6, 352, 218), rnd, true);
        drawFillBlock(scratchG, block("garden", 442, 6, 284, 218), rnd, "garden");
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

        // ---- 7. Streetlights ----
        // Pure additive overlay pass drawn LAST: lays a regular streetlight grid on the
        // outer edges of the grey pavement around every block and at every intersection
        // corner, with a soft warm glow baked beneath each lamp. It draws only lightpole
        // sprites + glow and reserves their small footprints; it changes no existing
        // roads, sidewalks, buildings, foliage or gameplay.
        drawStreetlights(bg, w, h);

        // ---- 8. Combined abandoned industrial zone (final, non-cascading overlay) ----
        // The two top-left blocks — the pond park (6,6,352,218) and the garden to its
        // right (442,6,284,218) — are merged into ONE continuous abandoned industrial
        // zone by removing the Cedar Boulevard road + pavement that separated them and
        // repainting the whole footprint. This pass runs LAST so it touches nothing that
        // the earlier passes already drew anywhere else: every other block, road,
        // crossing, tree, car and prop keeps its exact existing position (requirement:
        // do not modify anything outside these two blocks). It reuses the existing grass
        // tiles, grey-pavement tiles and Pack/drawPackScaled pipeline, so no new ground
        // texture or drawing code is introduced (requirements 1, 9, 10).
        drawIndustrialZone(bg);

        // ---- 9. Factory pollution / gloom overlay (separate translucent world-space layer) ----
        // A dark, polluted haze centred on the abandoned factory. Because it is baked into the
        // same full-resolution `background` image as everything else, it lives in WORLD
        // coordinates and stays locked to the factory as the camera pans/zooms. It uses a
        // radial falloff that reaches EXACTLY zero alpha at a finite radius, so the distant
        // city keeps its original bright colours with no hard edges or rectangular patches.
        drawFactoryPollution(bg);

        // Hand the freshly-built solid-obstacle list to the player so movement collision
        // covers every building/tree/pole/car/vending/bin/box/litter placed above.
        pushSolidsToPlayer();

        bg.dispose();
    }

    /* Records a block rectangle together with its theme for the additive pass below.
       Pure bookkeeping: returns the same Rectangle and consumes no randomness. */
    private Rectangle block(String theme, int x, int y, int w, int h) {
        Rectangle r = new Rectangle(x, y, w, h);
        blocks.add(new BlockRef(r, theme));
        return r;
    }

    /* Returns the canvas a per-block decoration pass should draw onto. The two top-left
       blocks (the pond park + the garden, both entirely inside the merged industrial
       footprint) draw onto the throwaway scratch canvas: their props/trees consume the
       exact same RNG stream and occupancy reservations as before — so every OTHER block's
       placement stays byte-identical — but their pixels are discarded and later replaced by
       the industrial complex. The block is identified by its centre falling inside the
       footprint, which is unambiguous (no other block's centre lies in [6,726]×[6,224]). */
    private Graphics2D decorTarget(Graphics2D bg, Rectangle blk) {
        int cx = blk.x + blk.width / 2;
        int cy = blk.y + blk.height / 2;
        if (cx >= IND_X0 && cx < IND_X1 && cy >= IND_Y0 && cy < IND_Y1) {
            return scratchG;
        }
        return bg;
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

    /* ===================== STREETLIGHTS (additive lighting pass) ===================== */

    /*
     * Lay a regular streetlight grid over the whole city using ONLY the existing road
     * geometry (no per-block special-casing, so the result is uniform and reads as a
     * properly planned street grid). For every street we place lamps along the OUTER
     * grey-pavement edge on both sides:
     *   - one lamp in each corner apron of every intersection (so all four corners of
     *     every block — residential, commercial, civic or park — end up lit), and
     *   - evenly-spaced extra lamps along the longer pavement runs between corners.
     * Each lamp's small BASE footprint is checked against every existing object so it
     * never blocks a building, prop, parked car or pond; lamps always sit on pavement
     * (never on asphalt or grass), and the only thing added is the lightpole sprite plus
     * a soft warm glow baked underneath its head.
     */
    private void drawStreetlights(Graphics2D bg, int w, int h) {
        if (lampGlow == null) {
            lampGlow = buildLampGlow();
        }
        Pack lp = pack(LAMP_KEY);
        if (lp.cw == 0 || lp.ch == 0) {
            return;
        }
        // Where along a pavement run to add intermediate lamps between corner anchors.
        final int pitch = 96;
        final int edge = 14;          // keep lamps this far inside the map bounds
        final int off = 8;            // base set-back from the asphalt edge, onto pavement

        // Three vertical roads: light the west & east pavement strips.
        int[] vx = {v1x, v2x, v3x};
        int[] vw = {v1w, v2w, v3w};
        int[] hx = {h1y, h2y, h3y};
        int[] hw = {h1w, h2w, h3w};

        // ---- Lamps riding along the VERTICAL avenues (constant x, varying y) ----
        // Cedar Blvd (v2x) has been removed from the industrial plot's top/bottom edges
        // (see drawPavement/drawAsphaltAndMarkings): its pavement no longer exists above
        // y = h2y - h2w/2 - side, so a lamp there would float on grass. Skip Cedar's lamps
        // north of that line; every other avenue (and the lamps south of it) is unchanged.
        final int cedarTop = h2y - h2w / 2 - side;
        for (int i = 0; i < vx.length; i++) {
            int xW = vx[i] - vw[i] / 2 - off;   // base on west pavement
            int xE = vx[i] + vw[i] / 2 + off;   // base on east pavement
            // Corner anchor y-positions = just outside each crossing horizontal road.
            ArrayList<Integer> anchors = new ArrayList<>();
            for (int j = 0; j < hx.length; j++) {
                anchors.add(hx[j] - hw[j] / 2 - side - 3);
                anchors.add(hx[j] + hw[j] / 2 + side + 3);
            }
            int yLo = (vx[i] == v2x) ? Math.max(edge, cedarTop) : edge;
            for (int y : densifyAlong(anchors, yLo, h - edge, pitch)) {
                placeLamp(bg, lp, xW, y);
                placeLamp(bg, lp, xE, y);
            }
        }

        // ---- Lamps riding along the HORIZONTAL streets (varying x, constant y) ----
        for (int j = 0; j < hx.length; j++) {
            int yN = hx[j] - hw[j] / 2 - off;   // base on north pavement
            int yS = hx[j] + hw[j] / 2 + off;   // base on south pavement
            ArrayList<Integer> anchors = new ArrayList<>();
            for (int i = 0; i < vx.length; i++) {
                anchors.add(vx[i] - vw[i] / 2 - side - 3);
                anchors.add(vx[i] + vw[i] / 2 + side + 3);
            }
            for (int x : densifyAlong(anchors, edge, w - edge, pitch)) {
                placeLamp(bg, lp, x, yN);
                placeLamp(bg, lp, x, yS);
            }
        }
    }

    /*
     * Take the fixed corner anchors and return a sorted, de-duplicated list of positions
     * that also includes evenly-spaced intermediate stops so no gap between two kept
     * stops exceeds ~pitch. Keeps spacing consistent and natural on long edges while
     * always preserving the corner anchors themselves.
     */
    private int[] densifyAlong(ArrayList<Integer> anchors, int lo, int hi, int pitch) {
        ArrayList<Integer> stops = new ArrayList<>();
        for (int a : anchors) {
            if (a >= lo && a <= hi) {
                stops.add(a);
            }
        }
        Collections.sort(stops);
        // Merge anchors that sit on top of each other.
        ArrayList<Integer> uniq = new ArrayList<>();
        for (int s : stops) {
            if (uniq.isEmpty() || s - uniq.get(uniq.size() - 1) > 16) {
                uniq.add(s);
            }
        }
        // Build boundary chain [lo, ...uniq..., hi] and evenly fill the long gaps.
        ArrayList<Integer> bounds = new ArrayList<>();
        bounds.add(lo);
        bounds.addAll(uniq);
        bounds.add(hi);
        ArrayList<Integer> result = new ArrayList<>(uniq);
        for (int k = 0; k + 1 < bounds.size(); k++) {
            int a = bounds.get(k);
            int b = bounds.get(k + 1);
            int gap = b - a;
            if (gap > pitch * 1.6) {
                int n = (int) Math.round((double) gap / pitch);
                for (int t = 1; t < n; t++) {
                    result.add(a + (int) Math.round((double) gap * t / n));
                }
            }
        }
        Collections.sort(result);
        int[] out = new int[result.size()];
        for (int k = 0; k < out.length; k++) {
            out[k] = result.get(k);
        }
        return out;
    }

    /*
     * Place a single streetlight whose pole BASE sits at (cx, by). The lamp is only drawn
     * if its small footprint is clear of every existing object (buildings, props, cars,
     * pond, spawn clearing) and inside the world, so it never blocks a doorway, path or
     * other asset. The soft warm glow is painted first (under the head), then the pole.
     */
    private void placeLamp(Graphics2D bg, Pack lp, int cx, int by) {
        // Ground footprint of the pole shaft only — deliberately small so the lamp can
        // live on the narrow pavement strip without overlapping the road or the lawn.
        Rectangle foot = new Rectangle(cx - 5, by - 7, 10, 10);
        if (foot.x < 0 || foot.y < 0 || foot.x + foot.width > WORLD_W
                || foot.y + foot.height > WORLD_H || overlaps(foot, 3)) {
            return;
        }
        // Industrial-zone guard: the pole sprite rises lp.ch px above its base and spans
        // lp.cw px wide (bottom-centre anchored at (cx,by)). Skip ONLY lamps whose pole box
        // intersects the abandoned industrial footprint, so no streetlight intrudes into the
        // plot's grass/sidewalk band or interferes with the buildings. Every other lamp in
        // the city, and the Market Path perimeter south of the plot, is left untouched.
        Rectangle pole = new Rectangle(cx - lp.cw / 2, by - lp.ch, lp.cw, lp.ch);
        if (pole.intersects(IND_X0, IND_Y0,
                IND_X1 - IND_X0, IND_Y1 - IND_Y0)) {
            return;
        }
        occupied.add(foot);
        // Streetlight poles are solid: a slim trunk box at the base of the pole.
        addSolid(trunkFootprint(cx, by, lp.cw, lp.ch));
        int headX = cx;
        int headY = by - lp.ch + 9;   // lamp head sits near the top of the pole
        if (lampGlow != null) {
            Graphics2D g2 = (Graphics2D) bg.create();
            g2.setComposite(AlphaComposite.getInstance(
                    AlphaComposite.SRC_OVER, 0.85f));
            int gr = lampGlow.getWidth() / 2;
            g2.drawImage(lampGlow, headX - gr, headY - gr, null);
            g2.dispose();
        }
        drawPackScaled(bg, lp, cx, by, LAMP_SCALE);
        // Register this pole's upper section (lamp head + top shaft) for the in-front-of-
        // player foreground pass. The base/lower shaft stays behind (still baked in bg).
        // tint=false: the pole is grey, so the ground-only pollution haze never covered it in
        // the background; its foreground slice must also stay untinted to match.
        recordForeground(lp.img, LAMP_SCALE, cx, by, LAMP_FG_FRAC, false);
    }

    /*
     * Bake one soft, warm radial glow disc used underneath every lamp head. The peak
     * alpha is intentionally low and the falloff quick so nearby pavement is gently
     * warmed without brightening the whole map.
     */
    private BufferedImage buildLampGlow() {
        int r = 46;
        int size = r * 2;
        BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                RenderingHints.VALUE_ANTIALIAS_ON);
        Color warm = new Color(255, 214, 140);
        RadialGradientPaint rgp = new RadialGradientPaint(
                new Point2D.Double(r, r), r,
                new float[]{0f, 0.35f, 1f},
                new Color[]{
                    new Color(warm.getRed(), warm.getGreen(), warm.getBlue(), 90),
                    new Color(warm.getRed(), warm.getGreen(), warm.getBlue(), 40),
                    new Color(warm.getRed(), warm.getGreen(), warm.getBlue(), 0)
                });
        g.setPaint(rgp);
        g.fill(new Ellipse2D.Double(0, 0, size, size));
        g.dispose();
        return img;
    }

    /* ===================== GROUND ===================== */

    /*
     * Load the Pixemith nature assets. Each animated tree sheet is sliced into its
     * per-frame cells (NATURE_CELL), every cell is independently trimmed to its opaque
     * content box, and all frames are then cropped to the COMMON content box so the
     * in-frame sway offsets are preserved and every frame draws back to the same anchor
     * with identical dimensions (smooth, position-stable animation). Single-PNG bushes
     * are trimmed once into a Pack and baked exactly like the existing city decor.
     */
    private void loadNature() {
        natureFrames.clear();
        natureSize.clear();
        naturePacks.clear();
        for (String key : NATURE_TREE_KEYS) {
            BufferedImage sheet = readNature(NATURE_FILE.get(key), key);
            if (sheet == null) continue;
            int fw = NATURE_CELL.get(key)[0];
            int fh = NATURE_CELL.get(key)[1];
            int nf = Math.max(1, sheet.getWidth() / fw);
            // First pass: opaque box per frame.
            Rectangle[] boxes = new Rectangle[nf];
            int minx = Integer.MAX_VALUE, miny = Integer.MAX_VALUE;
            int maxx = -1, maxy = -1;
            for (int i = 0; i < nf; i++) {
                BufferedImage cell = crop(sheet, i * fw, 0, fw, fh);
                boxes[i] = opaqueBounds(cell);
                minx = Math.min(minx, boxes[i].x);
                miny = Math.min(miny, boxes[i].y);
                maxx = Math.max(maxx, boxes[i].x + boxes[i].width);
                maxy = Math.max(maxy, boxes[i].y + boxes[i].height);
            }
            Rectangle union = new Rectangle(minx, miny, Math.max(1, maxx - minx),
                    Math.max(1, maxy - miny));
            BufferedImage[] frames = new BufferedImage[nf];
            for (int i = 0; i < nf; i++) {
                frames[i] = crop(sheet, i * fw + union.x, union.y, union.width, union.height);
            }
            natureFrames.put(key, frames);
            natureSize.put(key, new int[]{union.width, union.height});
        }
        for (String key : NATURE_BUSH_KEYS) {
            BufferedImage img = readNature(NATURE_FILE.get(key), key);
            if (img == null) continue;
            Rectangle box = opaqueBounds(img);
            Pack p = new Pack();
            p.img = img.getSubimage(box.x, box.y, box.width, box.height);
            p.cw = box.width;
            p.ch = box.height;
            naturePacks.put(key, p);
        }
    }

    /* Reads one PNG from the nature asset dir, warning once and returning null if missing. */
    private BufferedImage readNature(String file, String key) {
        try {
            BufferedImage im = ImageIO.read(new File(NATURE_DIR + file));
            if (im == null) {
                System.err.println("Nature asset not found: " + NATURE_DIR + file);
            }
            return im;
        } catch (IOException e) {
            System.err.println("Could not load nature asset: " + NATURE_DIR + file
                    + " (" + e.getMessage() + ")");
            return null;
        }
    }

    /* Copies a sub-rectangle of an image into a new independent ARGB image (so per-frame
       trims of a sheet do not share one backing raster). */
    private BufferedImage crop(BufferedImage src, int x, int y, int w, int h) {
        x = Math.max(0, Math.min(x, src.getWidth() - 1));
        y = Math.max(0, Math.min(y, src.getHeight() - 1));
        w = Math.max(1, Math.min(w, src.getWidth() - x));
        h = Math.max(1, Math.min(h, src.getHeight() - y));
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g.drawImage(src, 0, 0, w, h, x, y, x + w, y + h, null);
        g.dispose();
        return out;
    }

    /* The trimmed content of an animated tree (null if the asset failed to load). */
    private boolean natureTreeReady(String key) {
        return natureFrames.containsKey(key) && natureSize.containsKey(key);
    }

    /* ===================== GROUND (continued) ===================== */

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
     * Load spr_terrain.png once and slice out the 32x32 seamless interior tiles listed
     * in GRASS_TILES / WATER_TILES. Black sheet gutters are never used: only the fully
     * opaque interior tiles are extracted, so tiling a region can never show black or a
     * gap. If the sheet is missing we log and leave the caches null; callers then fall
     * back to a flat fill so the world still renders.
     */
    private void loadTerrain() {
        grassTiles = null;
        waterTiles = null;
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

    /* ===================== DIRT-PATCH TILING (Pixemith nature tileset) ===================== */

    /* True if a pixel of a nature-tileset tile reads as GRASS (green) rather than DIRT.
       Mirrors exactly the classifier used to derive the autotile table, so the runtime
       edge states match the offline analysis. */
    private static boolean dirtIsGrass(int rgb) {
        int r = (rgb >> 16) & 0xff;
        int g = (rgb >> 8) & 0xff;
        int b = rgb & 0xff;
        return (g > r) && (g > b) && (g - Math.max(r, b) >= 18) && (g >= 70);
    }

    /*
     * Load the pack's 14 dirt-in-grass tiles. For each: (a) classify its four cardinals'
     * edge states, and (b) build a 32x32 tile where the GRASS pixels are made TRANSPARENT
     * and the DIRT pixels are scaled 2x with nearest-neighbour. Compositing that over the
     * already-tiled grass therefore paints only dirt + the tile's own blended edge, leaving
     * the existing grass texture untouched and giving seamless, organic transitions.
     */
    private void loadDirtTiles() {
        dirtTiles = null;
        dirtEdge = null;
        dirtMatch = null;
        BufferedImage[] src = new BufferedImage[DIRT_FILES.length];
        int ok = 0;
        for (int i = 0; i < DIRT_FILES.length; i++) {
            try {
                src[i] = ImageIO.read(new File(DIRT_DIR + DIRT_FILES[i] + ".png"));
                if (src[i] != null) {
                    ok++;
                }
            } catch (IOException e) {
                src[i] = null;
            }
        }
        if (ok == 0) {
            System.err.println("Could not load any dirt tiles from " + DIRT_DIR);
            return;
        }
        dirtTiles = new BufferedImage[DIRT_FILES.length];
        dirtEdge = new int[DIRT_FILES.length][4];
        for (int i = 0; i < DIRT_FILES.length; i++) {
            BufferedImage im = src[i];
            if (im == null) {
                continue;
            }
            // edge states: 0 grass, 1 mixed, 2 dirt — order N,E,S,W.
            dirtEdge[i][0] = edgeState(im, 0);
            dirtEdge[i][1] = edgeState(im, 1);
            dirtEdge[i][2] = edgeState(im, 2);
            dirtEdge[i][3] = edgeState(im, 3);
            int w = im.getWidth();
            int h = im.getHeight();
            BufferedImage t = new BufferedImage(TILE, TILE, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = t.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                    RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            // Build an ARGB copy with grass -> transparent, then scale 2x.
            BufferedImage keyed = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    int argb = im.getRGB(x, y);
                    if (dirtIsGrass(argb)) {
                        keyed.setRGB(x, y, 0); // transparent: existing grass shows through
                    } else {
                        keyed.setRGB(x, y, (0xff << 24) | (argb & 0x00ffffff));
                    }
                }
            }
            g.drawImage(keyed, 0, 0, TILE, TILE, 0, 0, w, h, null);
            g.dispose();
            dirtTiles[i] = t;
        }
        buildDirtMatch();
    }

    /* Fraction-based dirt classification of one 1px tile border. kind: 0=N,1=E,2=S,3=W. */
    private static int edgeState(BufferedImage im, int kind) {
        int w = im.getWidth();
        int h = im.getHeight();
        int dirt = 0;
        int len = (kind == 0 || kind == 2) ? w : h;
        for (int i = 0; i < len; i++) {
            int x = kind == 0 ? i : (kind == 1 ? w - 1 : (kind == 2 ? i : 0));
            int y = kind == 0 ? 0 : (kind == 1 ? i : (kind == 2 ? h - 1 : 0));
            if (!dirtIsGrass(im.getRGB(x, y))) {
                dirt++;
            }
        }
        double f = dirt / (double) len;
        return f >= 0.7 ? 2 : (f <= 0.3 ? 0 : 1);
    }

    /*
     * Compute, for each of the 16 cardinal-dirt masks (N=8,E=4,S=2,W=1; bit set = that
     * neighbour cell is dirt), the set of tile indices whose four edges are each
     * seam-consistent with the mask. A tile edge is CONSISTENT when it agrees with the
     * required border state: a "dirt" neighbour border needs a tile that is dirt (or a
     * blended/mixed edge) there, and a "grass" neighbour border needs grass (or mixed).
     * Because every choice agrees with its neighbours on the shared border, adjacent tiles
     * never meet grass-to-dirt: transitions are seamless by construction.
     */
    private void buildDirtMatch() {
        dirtMatch = new int[16][];
        for (int m = 0; m < 16; m++) {
            // required border state per side: 2 if neighbour is dirt else 0 (grass)
            int reqN = ((m & 8) != 0) ? 2 : 0;
            int reqE = ((m & 4) != 0) ? 2 : 0;
            int reqS = ((m & 2) != 0) ? 2 : 0;
            int reqW = ((m & 1) != 0) ? 2 : 0;
            ArrayList<Integer> list = new ArrayList<>();
            for (int i = 0; i < DIRT_FILES.length; i++) {
                if (dirtTiles[i] == null) {
                    continue;
                }
                if (compatible(dirtEdge[i][0], reqN) && compatible(dirtEdge[i][1], reqE)
                        && compatible(dirtEdge[i][2], reqS) && compatible(dirtEdge[i][3], reqW)) {
                    list.add(i);
                }
            }
            dirtMatch[m] = list.stream().mapToInt(Integer::intValue).toArray();
        }
    }

    /* mixed (1) is anti-aliased and blends over grass, so it matches either requirement. */
    private static boolean compatible(int edgeState, int req) {
        return edgeState == req || edgeState == 1;
    }

    /*
     * Build ONE irregular dirt blob as a set of grid cells and return it as a boolean[][]
     * occupying [0..W)x[0..H) cells, anchored so it fits inside `area` (in grid coords).
     * Strategy: grow a seeded blob with random per-step reach, then PRUNE (to a fixpoint)
     * every cell whose dirt-neighbour mask would have no valid tile. The two unfillable
     * masks are exactly the 1-cell-wide strips (dirt on two opposite sides, grass on the
     * other two), so pruning them removes thin strips, necks and 1-wide arms, leaving only
     * chunky, rounded, irregular patches. Returns null if nothing survives the prune.
     */
    private boolean[][] makeDirtBlob(Rectangle area, Random rnd) {
        int gw = (int) Math.ceil(area.width / (double) TILE);
        int gh = (int) Math.ceil(area.height / (double) TILE);
        if (gw < 2 || gh < 2) {
            return null;
        }
        // Keep a 1-cell margin so a patch never touches the area/road edge.
        int innerW = gw - 2;
        int innerH = gh - 2;
        if (innerW < 2 || innerH < 2) {
            return null;
        }
        boolean[][] on = new boolean[innerW][innerH];
        // target 4..8 cells -> small & sparse.
        int target = 4 + rnd.nextInt(5);
        int sx = rnd.nextInt(innerW);
        int sy = rnd.nextInt(innerH);
        on[sx][sy] = true;
        int count = 1;
        int guard = 0;
        int[] dx = {1, -1, 0, 0};
        int[] dy = {0, 0, 1, -1};
        while (count < target && guard++ < 400) {
            int bx = rnd.nextInt(innerW);
            int by = rnd.nextInt(innerH);
            if (!on[bx][by]) {
                continue;
            }
            int d = rnd.nextInt(4);
            int nx = bx + dx[d];
            int ny = by + dy[d];
            if (nx < 0 || ny < 0 || nx >= innerW || ny >= innerH) {
                continue;
            }
            // keep blobs chunky: only add a cell that already touches >=1 (or, once the
            // blob is a few cells big, prefer >=2) dirt neighbour.
            int nb = neighbourCount(on, nx, ny);
            if (count >= 3 && nb < 2 && rnd.nextBoolean()) {
                continue;
            }
            if (!on[nx][ny]) {
                on[nx][ny] = true;
                count++;
            }
        }
        // Prune strip/neck cells (unfillable masks 5 and 10) to a fixpoint.
        boolean changed = true;
        while (changed) {
            changed = false;
            for (int x = 0; x < innerW; x++) {
                for (int y = 0; y < innerH; y++) {
                    if (!on[x][y]) {
                        continue;
                    }
                    if (dirtMatch[neighbourMask(on, x, y)].length == 0) {
                        on[x][y] = false;
                        changed = true;
                    }
                }
            }
        }
        // recheck every surviving cell has a tile (defensive); drop the blob if not.
        int alive = 0;
        for (int x = 0; x < innerW; x++) {
            for (int y = 0; y < innerH; y++) {
                if (on[x][y]) {
                    alive++;
                    if (dirtMatch[neighbourMask(on, x, y)].length == 0) {
                        return null;
                    }
                }
            }
        }
        // require at least 3 cells -> avoids lone dots and 2-cell "dumbbells".
        if (alive < 3) {
            return null;
        }
        // re-centre the surviving blob into a tight box and pad by 1 so edge tiles (whose
        // neighbours are grass) are well defined.
        int minx = innerW, miny = innerH, maxx = -1, maxy = -1;
        for (int x = 0; x < innerW; x++) {
            for (int y = 0; y < innerH; y++) {
                if (on[x][y]) {
                    if (x < minx) minx = x;
                    if (y < miny) miny = y;
                    if (x > maxx) maxx = x;
                    if (y > maxy) maxy = y;
                }
            }
        }
        int bw = maxx - minx + 1;
        int bh = maxy - miny + 1;
        boolean[][] blob = new boolean[bw + 2][bh + 2];
        for (int x = 0; x < bw; x++) {
            for (int y = 0; y < bh; y++) {
                blob[x + 1][y + 1] = on[minx + x][miny + y];
            }
        }
        return blob;
    }

    /* Pack a grid coordinate into a single long key for the verification map. */
    private static long gridKey(int gx, int gy) {
        return (((long) gx) << 32) ^ (((long) gy) & 0xffffffffL);
    }

    /* number of the 4 cardinal neighbours (within bounds) that are dirt. */
    private static int neighbourCount(boolean[][] g, int x, int y) {
        int n = 0;
        if (x > 0 && g[x - 1][y]) n++;
        if (x < g.length - 1 && g[x + 1][y]) n++;
        if (y > 0 && g[x][y - 1]) n++;
        if (y < g[0].length - 1 && g[x][y + 1]) n++;
        return n;
    }

    /* 4-bit mask of which of the 4 cardinal neighbours (within the padded grid) are dirt.
       Out-of-bounds counts as grass (correct: a patch is always padded on every side). */
    private static int neighbourMask(boolean[][] g, int x, int y) {
        int m = 0;
        boolean n = y > 0 && g[x][y - 1];
        boolean e = x < g.length - 1 && g[x + 1][y];
        boolean s = y < g[0].length - 1 && g[x][y + 1];
        boolean w = x > 0 && g[x - 1][y];
        if (n) m |= 8;
        if (e) m |= 4;
        if (s) m |= 2;
        if (w) m |= 1;
        return m;
    }

    /*
     * Scatter a few small dirt patches inside a green `blk`. Uses a private seeded RNG so
     * it consumes none of the world randomness. Each patch is a chunky blob placed on the
     * shared 32px world grid so its tiles align with the existing grass. Must be called
     * AFTER drawLawn but BEFORE ponds / park paths / buildings / props so all of those
     * later features paint cleanly over the dirt (the patches then survive only in open
     * grass, and no existing element is ever modified).
     */
    private void drawDirtPatches(Graphics2D bg, Rectangle blk, int maxPatches) {
        if (dirtTiles == null || dirtMatch == null) {
            return;
        }
        Random rnd = dirtRnd;
        int placed = 0;
        int guard = 0;
        while (placed < maxPatches && guard++ < 60) {
            boolean[][] blob = makeDirtBlob(blk, rnd);
            if (blob == null) {
                continue;
            }
            int bw = blob.length;
            int bh = blob[0].length;
            // grid cells available across the block
            int cx0 = Math.floorDiv(blk.x, TILE);
            int cy0 = Math.floorDiv(blk.y, TILE);
            int gw = (int) Math.ceil(blk.width / (double) TILE);
            int gh = (int) Math.ceil(blk.height / (double) TILE);
            if (bw + 1 > gw || bh + 1 > gh) {
                continue;
            }
            int ox = cx0 + 1 + rnd.nextInt(Math.max(1, gw - bw - 1));
            int oy = cy0 + 1 + rnd.nextInt(Math.max(1, gh - bh - 1));
            // top-left pixel of the blob, snapped to the world grid
            int px = ox * TILE;
            int py = oy * TILE;
            Rectangle pr = new Rectangle(px, py, bw * TILE, bh * TILE);
            if (!within(blk, pr, 2) || onRoad(pr, 1)) {
                continue;
            }
            // Moat check: reject the patch if any of its cells, OR any cardinal neighbour of
            // any of its cells, is already dirt from a previously-placed patch. This keeps a
            // >=1 grass moat between distinct patches, so every patch's per-cell mask (and
            // therefore its tile choice) stays seam-correct against the GLOBAL layout, never
            // accidentally abutting another patch (which would create a mismatched edge).
            boolean clash = false;
            for (int x = 0; x < bw && !clash; x++) {
                for (int y = 0; y < bh && !clash; y++) {
                    if (!blob[x][y]) {
                        continue;
                    }
                    int gx = ox + x;
                    int gy = oy + y;
                    if (dirtOccupied.contains(gridKey(gx, gy))
                            || dirtOccupied.contains(gridKey(gx - 1, gy))
                            || dirtOccupied.contains(gridKey(gx + 1, gy))
                            || dirtOccupied.contains(gridKey(gx, gy - 1))
                            || dirtOccupied.contains(gridKey(gx, gy + 1))) {
                        clash = true;
                    }
                }
            }
            if (clash) {
                continue;
            }
            boolean any = false;
            for (int x = 0; x < bw; x++) {
                for (int y = 0; y < bh; y++) {
                    if (!blob[x][y]) {
                        continue;
                    }
                    int mask = neighbourMask(blob, x, y);
                    int[] cands = dirtMatch[mask];
                    if (cands.length == 0) {
                        continue; // should never happen (blobs are pruned)
                    }
                    int idx = cands[rnd.nextInt(cands.length)];
                    BufferedImage tile = dirtTiles[idx];
                    bg.drawImage(tile, px + x * TILE, py + y * TILE, TILE, TILE, null);
                    long ck = gridKey((px + x * TILE) / TILE, (py + y * TILE) / TILE);
                    dirtRecord.put(ck, idx);
                    dirtOccupied.add(ck);
                    any = true;
                }
            }
            if (any) {
                placed++;
            }
        }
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
        // Cedar Blvd (v2x) is removed from the industrial area's TOP and BOTTOM edges: its
        // pavement is never rendered above the north edge of Market Path's pavement
        // (h2y - h2w/2 - side = 230). Below that line Cedar continues normally (it still
        // divides the Row-1 blocks), and Market Path's own horizontal pavement is left
        // byte-identical. The uncovered band above 230 simply keeps the step-1 grass base,
        // so no asphalt/pavement is painted-over — it is genuinely not drawn. Every other
        // road, and the LEFT/RIGHT outer sidewalks of the industrial plot, are unchanged.
        final int cedarTop = h2y - h2w / 2 - side;
        for (int i = 0; i < vx.length; i++) {
            int yStart = (vx[i] == v2x) ? cedarTop : 0;
            tileRegionCol(bg, vx[i] - vw[i] / 2 - side, yStart,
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
        // Cedar Blvd's asphalt is not laid above the industrial area's bottom edge (the north
        // edge of Market Path, y = h2y - h2w/2 - side = 230) either, matching drawPavement. The
        // uncovered column keeps the step-1 grass, so the road is removed at the top edge (the
        // thin protrusion into the map margin) and the bottom edge without painting-over. Cedar
        // continues normally below 230; Market Path's own asphalt is untouched.
        final int cedarTop = h2y - h2w / 2 - side;
        for (int i = 0; i < vx.length; i++) {
            int yStart = (vx[i] == v2x) ? cedarTop : 0;
            tileRegionCol(bg, vx[i] - vw[i] / 2, yStart, vx[i] + vw[i] / 2, h,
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
            int yStart = (vx[i] == v2x) ? cedarTop : 6;
            for (int y = yStart; y < h - 6; y += 22) {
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
                double lscale = (double) sz[1] / lp.ch;
                drawPackScaled(bg, lp, cx, by, lscale);
                entrances.add(new int[]{cx, by});
                barriers.add(lr);
                addBuildingSolid(lp, lr, cx, by, lscale);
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
            double bscale = (double) h / p.ch;
            drawPackScaled(bg, p, cx, by, bscale);
            entrances.add(new int[]{cx, by});
            barriers.add(rect);
            addBuildingSolid(p, rect, cx, by, bscale);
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
        // A couple of small dirt patches on the lawn first, so the foliage scattered below
        // rings them and they survive only in open grass / corners of the green block.
        drawDirtPatches(bg, blk, 2);

        // Denser planting throughout the green block (more trees / bushes / ground plants),
        // still using only the existing pack sprites at varied per-asset sizes.
        scatterDeco(bg, blk, DECO_TREES, 9, rnd, 20, TREE_SCALE);
        scatterDeco(bg, blk, DECO_BUSH, 9, rnd, 14, DECOR_SCALE);
        scatterDeco(bg, blk, DECO_PLANT, 13, rnd, 12, DECOR_SCALE);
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
            if (!(isTreeKey(key) && maybeSwapTree(cx, by))) {
                drawPackScaled(bg, p, cx, by, scale);
                if (isTreeKey(key)) {
                    recordForeground(p.img, scale, cx, by, TREE_FG_FRAC);
                }
                registerPropSolid(key, p, cx, by, w, h, scale);
            }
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
        if (!(isTreeKey(key) && maybeSwapTree(cx, by))) {
            drawPackScaled(bg, p, cx, by, scale);
            if (isTreeKey(key)) {
                recordForeground(p.img, scale, cx, by, TREE_FG_FRAC);
            }
            registerPropSolid(key, p, cx, by, w, h, scale);
        }
    }

    /* True if rect (shrunk by inset) is fully inside blk. */
    private boolean within(Rectangle blk, Rectangle rect, int inset) {
        return rect.x >= blk.x + inset && rect.y >= blk.y + inset
                && rect.x + rect.width <= blk.x + blk.width - inset
                && rect.y + rect.height <= blk.y + blk.height - inset;
    }

    /* True if `key` belongs to the existing tree pool (used to route swaps to animated). */
    private boolean isTreeKey(String key) {
        for (String t : DECO_TREES) {
            if (t.equals(key)) {
                return true;
            }
        }
        return false;
    }

    /*
     * With probability TREE_SWAP_FRACTION, replace an about-to-be-baked tree at (cx, by)
     * with a live animated Pixemith tree registered at the SAME anchor + footprint, and
     * return true (the caller then skips baking the old sprite). Otherwise register nothing
     * and return false so the original tree stays. The selection is driven by a dedicated
     * deterministic RNG so the same trees swap on every rebuild. Position/collision are
     * untouched: the occupied rectangle was already reserved for this anchor by the caller.
     */
    private boolean maybeSwapTree(int cx, int by) {
        if (treeSwapRnd.nextDouble() >= TREE_SWAP_FRACTION) {
            return false;
        }
        int start = treeSwapRnd.nextInt(NATURE_TREE_KEYS.length);
        for (int i = 0; i < NATURE_TREE_KEYS.length; i++) {
            String key = NATURE_TREE_KEYS[(start + i) % NATURE_TREE_KEYS.length];
            if (!natureTreeReady(key)) {
                continue;
            }
            BufferedImage[] frames = natureFrames.get(key);
            int[] size = natureSize.get(key);
            int[] dur = NATURE_DUR.get(key);
            int total = 0;
            for (int d : dur) total += d;
            int phase = total > 0 ? treeSwapRnd.nextInt(total) : 0;
            animatedTrees.add(new AnimatedTree(frames, dur, size[0], size[1],
                    cx, by, NATURE_TREE_SCALE, phase));
            // Swapped-in animated tree: solid trunk box at its real drawn size.
            addSolid(trunkFootprint(cx, by,
                    (int) Math.round(size[0] * NATURE_TREE_SCALE),
                    (int) Math.round(size[1] * NATURE_TREE_SCALE)));
            return true;
        }
        return false;
    }

    /*
     * Place one NEW nature sprite (animated tree or static bush) bottom-centred at
     * (cx, by) if it clears everything. Animated trees are registered in the live
     * overlay (never baked); static bushes are baked into the background like any pack
     * sprite. The chosen footprint is always reserved in `occupied` so subsequent
     * placement steps around it, keeping collision consistent with the rest of the map.
     */
    private void placeNatureSprite(Graphics2D bg, String key, int cx, int by,
            double scale) {
        if (isAnimatedNatureKey(key)) {
            BufferedImage[] frames = natureFrames.get(key);
            int[] size = natureSize.get(key);
            int[] dur = NATURE_DUR.get(key);
            if (frames == null || size == null || dur == null) {
                return;
            }
            int w = Math.max(1, (int) Math.round(size[0] * scale));
            int h = Math.max(1, (int) Math.round(size[1] * scale));
            Rectangle r = new Rectangle(cx - w / 2, by - h, w, h);
            if (onRoad(r, 1) || overlaps(r, 1)) {
                return;
            }
            occupied.add(r);
            // Animated tree: solid trunk box (smaller than the canopy) at (cx,by).
            addSolid(trunkFootprint(cx, by, w, h));
            int total = 0;
            for (int d : dur) total += d;
            int phase = total > 0 ? treeSwapRnd.nextInt(total) : 0;
            animatedTrees.add(new AnimatedTree(frames, dur, size[0], size[1],
                    cx, by, scale, phase));
        } else {
            Pack p = naturePacks.get(key);
            if (p == null || p.cw == 0 || p.ch == 0) {
                return;
            }
            int w = (int) Math.round(p.cw * scale);
            int h = (int) Math.round(p.ch * scale);
            Rectangle r = new Rectangle(cx - w / 2, by - h, w, h);
            if (!tryPlace(r, 1)) {
                return;
            }
            drawPackScaled(bg, p, cx, by, scale);
        }
    }

    /* True if this nature key ships animation frames (a tree); false for static bushes. */
    private boolean isAnimatedNatureKey(String key) {
        return natureFrames.containsKey(key);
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
            // The two industrial blocks decorate on the scratch canvas so their props/trees
            // consume identical RNG + occupancy but their pixels are discarded (the real
            // footprint is repainted industrial in step 8). Every other block uses `bg`.
            Graphics2D tgt = decorTarget(bg, blk);
            int hydrant, vend, sign, bin, pile, tree, bush, plant;
            switch (b.theme) {
                case "com":
                    // Commercial / civic is deliberately the messiest zone: most bins and
                    // the most (and largest) litter piles tucked in corners/behind buildings.
                    hydrant = 2; vend = 3; sign = 2; bin = 7;
                    pile = 4; tree = 2; bush = 4; plant = 3;
                    break;
                case "tower":
                    // Civic towers: busy but a touch tidier than pure commercial.
                    hydrant = 1; vend = 2; sign = 2; bin = 5;
                    pile = 3; tree = 3; bush = 4; plant = 2;
                    break;
                case "res":
                    // Residential: greener and cleaner than commercial, fewer bins/piles.
                    hydrant = 1; vend = 0; sign = 1; bin = 3;
                    pile = 1; tree = 5; bush = 6; plant = 5;
                    break;
                default: // "park" / "garden": keep it natural and uncluttered
                    hydrant = 0; vend = 0; sign = 1; bin = 1;
                    pile = 0; tree = 3; bush = 3; plant = 2;
                    break;
            }
            addProps(tgt, blk, DETAIL_VEND, vend, VEND_SCALE, rnd, true);
            addProps(tgt, blk, DETAIL_SIGN, sign, SIGN_SCALE, rnd, true);
            addProps(tgt, blk, DETAIL_HYDRANT, hydrant, HYDRANT_SCALE, rnd, true);
            addProps(tgt, blk, DETAIL_BIN, bin, BIN_SCALE, rnd, true);
            addProps(tgt, blk, DECO_TREES, tree, TREE_SCALE, rnd, false);
            addProps(tgt, blk, DECO_BUSH, bush, DECOR_SCALE, rnd, false);
            // potted plants / small bushes dressing the gaps near buildings and corners
            addProps(tgt, blk, DETAIL_PLANter, plant, DECOR_SCALE, rnd, false);
            for (int i = 0; i < pile; i++) {
                placePile(tgt, blk, rnd, rnd.nextBoolean());
            }
        }
        // ---- NEW nature clusters (animated Pixemith trees + static bushes) ----
        // A purely additive pass that drops small, naturally-grouped copses of the new
        // trees and bushes into unused grassy areas, around buildings and along park
        // boundaries. Every member is vetted by the shared occupancy model so roads,
        // sidewalks, ponds, paths, buildings, cars and existing props all stay clear.
        addNatureClusters(bg);
    }

    /*
     * Seeds a handful of nature clusters whose character follows each block's theme, then
     * fills each cluster as a tight, irregular group (not a perfect grid) so foliage reads
     * as naturally growing. Tree copses favour parks/gardens, bushes edge built blocks and
     * park boundaries, and a couple of small copses sit in otherwise-empty corners.
     */
    private void addNatureClusters(Graphics2D bg) {
        if (blocks.isEmpty()) {
            return;
        }
        // Cluster count + makeup per theme; new trees are animated, new bushes static.
        for (BlockRef b : blocks) {
            Rectangle blk = b.rect;
            // Same scratch routing as decorateCity: the two industrial blocks run their
            // cluster placement (identical RNG + occupancy) onto the discarded canvas.
            Graphics2D tgt = decorTarget(bg, blk);
            int treeClusters, bushClusters, cornerClusters;
            switch (b.theme) {
                case "park":
                    treeClusters = 3; bushClusters = 3; cornerClusters = 1;
                    break;
                case "garden":
                    treeClusters = 3; bushClusters = 2; cornerClusters = 1;
                    break;
                case "res":
                    treeClusters = 1; bushClusters = 2; cornerClusters = 1;
                    break;
                case "com":
                    treeClusters = 1; bushClusters = 1; cornerClusters = 0;
                    break;
                default: // tower
                    treeClusters = 1; bushClusters = 1; cornerClusters = 0;
                    break;
            }
            for (int i = 0; i < treeClusters; i++) {
                placeNatureCluster(tgt, blk, true, false, 2 + treeSwapRnd.nextInt(2));
            }
            for (int i = 0; i < bushClusters; i++) {
                placeNatureCluster(tgt, blk, false, true, 3 + treeSwapRnd.nextInt(3));
            }
            for (int i = 0; i < cornerClusters; i++) {
                placeNatureCorner(tgt, blk);
            }
        }
    }

    /*
     * One small irregular group of nature sprites clustered around a chosen anchor inside
     * blk. Members of the SAME species dominate a cluster (a little grove or a hedge of
     * bushes) with the occasional mix, and are offset from the centre by a few px each so
     * they bunch naturally rather than sitting on a grid.
     */
    private void placeNatureCluster(Graphics2D bg, Rectangle blk,
            boolean wantTree, boolean wantBush, int members) {
        int pad = 16;
        int ax = blk.x + pad + treeSwapRnd.nextInt(Math.max(1, blk.width - 2 * pad));
        int ay = blk.y + pad + treeSwapRnd.nextInt(Math.max(1, blk.height - 2 * pad));
        // pick the cluster's dominant species once so the group looks like one kind
        String dominant = chooseNatureKey(wantTree, wantBush);
        for (int i = 0; i < members; i++) {
            int ox = ax + treeSwapRnd.nextInt(26) - 13;
            int oy = ay + treeSwapRnd.nextInt(22) - 11;
            String key = (treeSwapRnd.nextInt(4) == 0)
                    ? chooseNatureKey(wantTree, wantBush) : dominant;
            double scale = isAnimatedNatureKey(key)
                    ? NATURE_TREE_SCALE : NATURE_BUSH_SCALE;
            placeNatureSprite(bg, key, ox, oy, scale);
        }
    }

    /* A compact copse tucked into a random corner of the block, mixing a tree + bushes. */
    private void placeNatureCorner(Graphics2D bg, Rectangle blk) {
        int corner = treeSwapRnd.nextInt(4);
        int pad = 22;
        int cx = (corner < 2) ? blk.x + pad : blk.x + blk.width - pad;
        int cy = (corner % 2 == 0) ? blk.y + pad : blk.y + blk.height - pad;
        // one anchor tree with two or three bushes hugging it (a tidy planted corner)
        String tree = chooseNatureKey(true, false);
        placeNatureSprite(bg, tree, cx, cy, NATURE_TREE_SCALE);
        int n = 2 + treeSwapRnd.nextInt(2);
        for (int i = 0; i < n; i++) {
            int ox = cx + treeSwapRnd.nextInt(34) - 17;
            int oy = cy + treeSwapRnd.nextInt(24) + 4;
            placeNatureSprite(bg, chooseNatureKey(false, true), ox, oy, NATURE_BUSH_SCALE);
        }
    }

    /* Pick a nature key (tree and/or bush allowed) from the loaded, ready assets. */
    private String chooseNatureKey(boolean wantTree, boolean wantBush) {
        ArrayList<String> opts = new ArrayList<>();
        if (wantTree) {
            for (String k : NATURE_TREE_KEYS) {
                if (natureTreeReady(k)) opts.add(k);
            }
        }
        if (wantBush) {
            for (String k : NATURE_BUSH_KEYS) {
                if (naturePacks.containsKey(k)) opts.add(k);
            }
        }
        if (opts.isEmpty()) {
            return null;
        }
        return opts.get(treeSwapRnd.nextInt(opts.size()));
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
            // Skip removing the specified hydrant's footprint reservation so the RNG and
            // occupancy streams stay byte-identical; only its DRAW + COLLISION are removed.
            boolean skipProp = key.equals("hydrant") && cx == 837 && by == 760;
            if (!skipProp && !(isTreeKey(key) && maybeSwapTree(cx, by))) {
                drawPackScaled(bg, p, cx, by, scale);
                if (isTreeKey(key)) {
                    recordForeground(p.img, scale, cx, by, TREE_FG_FRAC);
                }
                registerPropSolid(key, p, cx, by, w, h, scale);
            }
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

        // A believable heap: 3-6 bags/boxes clustered tightly in the chosen corner.
        int n = 3 + rnd.nextInt(4);
        String last = null;
        for (int i = 0; i < n; i++) {
            String key = pickVariant(DETAIL_PILE, rnd, last);
            Pack p = pack(key);
            int w = (int) Math.round(p.cw * PILE_SCALE);
            int h = (int) Math.round(p.ch * PILE_SCALE);
            int px = cx - 9 + rnd.nextInt(19);
            int py = cy - 9 + rnd.nextInt(19);
            Rectangle r = new Rectangle(px - w / 2, py - h, w, h);
            if (!within(blk, r, 2) || !tryPlace(r, 0)) {
                continue;
            }
            drawPackScaled(bg, p, px, py, PILE_SCALE);
            // FIX: litter-pile cardboard boxes were drawn but never given a collision
            // footprint, so the player walked straight through them. Reuse the exact
            // existing approach — registerPropSolid routes box_h/box_v/box_open to the
            // same footRect solid used by every other box on the map (fit to the drawn
            // opaque box, blocks from any side, and the per-axis movement in
            // ArcherSprite already lets the player slide along the edges). This adds
            // collision to boxes ONLY: bags/bins here are left as they were (bags in
            // this pile were always decorative) and no other prop's boundary changes.
            if (isBoxKey(key)) {
                registerPropSolid(key, p, px, py, w, h, PILE_SCALE);
            }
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

        // Sparse bare-dirt patches, drawn on the open lawn BEFORE the pond / winding paths
        // / foliage so every later park feature paints cleanly over them: the dirt only ever
        // survives in open grass and reads as "around trees" and in grassy corners.
        drawDirtPatches(bg, blk, 3);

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
            // Player collision now follows the ACTUAL oval water area (the same ellipse
            // the water is clipped to) instead of the bounding square, so the empty
            // corners outside the curve are walkable while the water blocks movement.
            addEllipseSolid(pond);
        }

        // connected winding footpaths: four park entrances (one per edge) meet at a
        // central hub, bending smoothly around the pond where needed
        drawParkPaths(bg, blk, pond);

        // All park foliage is now drawn from the Ranitaya pack sprites (req. 2): the three
        // trees ring the edge, the two bushes hug the centre/pond bank, and the five
        // plants scatter as ground cover. No Java-drawn trees remain anywhere.
        Rectangle edge = new Rectangle(blk.x + 4, blk.y + 4,
                blk.width - 8, blk.height - 8);
        // Lusher foliage. Because the flagstone paths are now reserved in `occupied`
        // (see stone()), the extra trees/bushes/plants naturally fill the lawn BETWEEN
        // and AROUND the winding walks instead of covering them.
        scatterDeco(bg, edge, DECO_TREES, 12, rnd, 16, TREE_SCALE);
        scatterDeco(bg, edge, DECO_BUSH, 11, rnd, 12, DECOR_SCALE);
        scatterDeco(bg, edge, DECO_PLANT, 18, rnd, 10, DECOR_SCALE);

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
        // Reserve the flagstone footprint as occupied space. Because park paths are drawn
        // BEFORE any foliage/prop placement (drawPark -> drawParkPaths, then scatterDeco;
        // and decorateCity runs last), every later placement call already rejects candidates
        // that overlap `occupied`, so trees/bushes/plants/props now step around the path
        // instead of sitting on it. The path geometry itself is unchanged (req. 1).
        occupied.add(new Rectangle(x - 7, y - 6, 15, 13));
        __PATH_STONES.add(new int[]{x, y});
    }
    static final java.util.List<int[]> __PATH_STONES = new java.util.ArrayList<>();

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
        Rectangle carFoot = new Rectangle(cx - footW / 2, cy - footH / 2, footW, footH);
        occupied.add(carFoot);
        // Cars are solid obstacles the player can't drive through.
        addSolid(carFoot);
    }

    /* Load the three car PNGs once, trimming each to its opaque content box so the
       transparent margins around the 128x128 canvases are removed. cw = long axis,
       ch = short axis (the artwork is drawn front->back horizontally in the PNG). */
    private void loadCars() {
        carImages = new BufferedImage[CAR_KEYS.length];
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

    /*
     * Register a freshly-BACKED tall sprite (a pack tree or a light pole) for the
     * foreground upper-portion pass. The caller has ALREADY drawn the full sprite into the
     * static background via drawPackScaled at (img, scale, cx, by); this merely records the
     * identical image/anchor/scale plus the height fraction that should later be re-painted,
     * top-clipped, in FRONT of the player. It changes no pixels now and no collision — the
     * footprint was already reserved by the caller exactly as before.
     *
     * `tint` says whether this sprite's baked copy received the factory pollution haze in the
     * background. Pack trees are green so the ground-only haze masked them in and tinted them;
     * their live foreground slice must be re-tinted the same way. Light poles are grey (fail
     * the grass mask) so they were never tinted behind the player and must stay untinted in
     * front for behind/front to match.
     */
    private void recordForeground(BufferedImage img, double scale,
            int cx, int by, double upperFrac, boolean tint) {
        foregroundStatics.add(new ForegroundSprite(img, scale, cx, by, upperFrac, tint));
    }

    /* Convenience overload for tree slices, which always re-apply the pollution haze
       (their green canopy was tinted when baked into the background). */
    private void recordForeground(BufferedImage img, double scale,
            int cx, int by, double upperFrac) {
        foregroundStatics.add(
                new ForegroundSprite(img, scale, cx, by, upperFrac, true));
    }

    /*
     * A baked sprite's upper portion, re-drawn in front of the player. It stores the exact
     * same trimmed image, uniform scale and bottom-centre world anchor as the copy already
     * baked into `background`, so the foreground slice aligns pixel-for-pixel with the
     * under-player base; only draw order differs. For tree slices (tint=true) it also
     * re-applies the saved factory pollution haze over the canopy silhouette so the
     * foreground matches the polluted tree behind it.
     */
    private static class ForegroundSprite {
        final BufferedImage img;
        final double scale;
        final int cx, by;        // bottom-centre anchor in WORLD coordinates
        final double upperFrac;  // fraction of height (from the top) kept in front
        final boolean tint;      // re-apply the factory pollution haze to this slice?
        ForegroundSprite(BufferedImage img, double scale, int cx, int by,
                double upperFrac, boolean tint) {
            this.img = img;
            this.scale = scale;
            this.cx = cx;
            this.by = by;
            this.upperFrac = upperFrac;
            this.tint = tint;
        }
        void drawUpper(Graphics2D g, BufferedImage haze, int hox, int hoy) {
            int iw = img.getWidth(null);
            int ih = img.getHeight(null);
            if (iw <= 0 || ih <= 0) {
                return;
            }
            int w = Math.max(1, (int) Math.round(iw * scale));
            int h = Math.max(1, (int) Math.round(ih * scale));
            int left = cx - w / 2;
            int top = by - h;
            int cut = top + (int) Math.round(h * upperFrac);
            if (cut <= top) {
                return;
            }
            // Pollution re-tint (tree slices only). The background received the haze via a
            // SRC_OVER ground composite; for opaque canopy pixels that equals the sprite colour
            // under the haze. We reproduce it by rendering the sprite into an isolated buffer
            // and compositing the SAME haze layer with SRC_ATOP, which lays the gloom only over
            // the tree silhouette and preserves its alpha, so nothing outside the canopy is
            // painted and the haze gradient itself is used verbatim (not re-derived). The haze
            // is a world-space image anchored at (hox,hoy); buffer pixel (0,0) sits at world
            // (left,top), so it is offset by (hox-left, hoy-top).
            BufferedImage toDraw = img;
            boolean prescaled = false;
            if (tint && haze != null) {
                // Reproduce EXACTLY what `background` received: the sprite colour C composited
                // under the haze H (alpha a) with the ground SRC_OVER => C*(1-a) + H*a, kept
                // fully opaque over the canopy, and NOTHING painted outside the silhouette.
                // Done in three Porter-Duff steps on an isolated buffer:
                //   1. SRC      : paint the sprite (opaque inside, transparent outside).
                //   2. SRC_OVER : lay the haze over it -> inside canopy = C*(1-a)+H*a (opaque);
                //                 outside canopy = bare haze (the stray rectangle to remove).
                //   3. DST_IN   : multiply by the sprite's own alpha -> outside goes transparent
                //                 again, inside keeps the correctly tinted, opaque pixels.
                // For a sprite pixel fully outside the plume (a=0) step 2 leaves it = C, so
                // bright trees stay bright; the haze gradient is used verbatim.
                BufferedImage buf = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
                Graphics2D bg2 = buf.createGraphics();
                bg2.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                        RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
                bg2.setComposite(AlphaComposite.Src);
                bg2.drawImage(img, 0, 0, w, h, null);
                bg2.setComposite(AlphaComposite.SrcOver);
                bg2.drawImage(haze, hox - left, hoy - top, null);
                bg2.setComposite(AlphaComposite.DstIn);
                bg2.drawImage(img, 0, 0, w, h, null);
                bg2.dispose();
                toDraw = buf;
                prescaled = true;
            }
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                    RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            g2.setRenderingHint(RenderingHints.KEY_RENDERING,
                    RenderingHints.VALUE_RENDER_QUALITY);
            // Clip to the upper band so the base/lower section is never re-painted in front.
            g2.clip(new Rectangle(left, top, w, cut - top));
            if (prescaled) {
                g2.drawImage(toDraw, left, top, null);
            } else {
                g2.drawImage(toDraw, left, top, w, h, null);
            }
            g2.dispose();
        }
    }

    /*
     * A live, animated tree drawn as an overlay on top of the static background every
     * frame. It stores the SAME bottom-centre anchor (cx, by) and the SAME ground
     * footprint width (fw) that the original tree would have occupied, so swapping an old
     * baked tree for one of these changes nothing about position or collision — only the
     * rendered pixels animate. The per-instance phase desynchronises neighbouring trees so
     * a grove sways organically rather than in lockstep.
     */
    private static class AnimatedTree {
        final BufferedImage[] frames;
        final int[] dur;     // ms per frame (loops)
        final int total;     // sum of dur
        final int cw, ch;    // trimmed content size (uniform-scaled by `scale`)
        final int cx, by;    // bottom-centre anchor in WORLD coordinates
        final double scale;  // uniform scale (aspect preserved)
        final int phase;     // starting offset into the loop (ms), 0..total-1
        AnimatedTree(BufferedImage[] frames, int[] dur, int cw, int ch,
                int cx, int by, double scale, int phase) {
            this.frames = frames;
            this.dur = dur;
            int s = 0;
            for (int d : dur) s += d;
            this.total = Math.max(1, s);
            this.cw = cw;
            this.ch = ch;
            this.cx = cx;
            this.by = by;
            this.scale = scale;
            this.phase = phase;
        }
        void draw(Graphics2D g, long clockMs) {
            if (frames.length == 0 || cw == 0 || ch == 0) {
                return;
            }
            int t = (int) (((clockMs + phase) % total + total) % total);
            int idx = 0;
            for (int i = 0; i < frames.length; i++) {
                if (t < dur[i]) { idx = i; break; }
                t -= dur[i];
                idx = i;
            }
            int w = Math.max(1, (int) Math.round(cw * scale));
            int h = Math.max(1, (int) Math.round(ch * scale));
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                    RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            // bottom-centre anchor exactly like drawPackScaled, so the trunk/roots never move
            g2.drawImage(frames[idx], cx - w / 2, by - h, w, h, null);
            g2.dispose();
        }
        /*
         * Redraw ONLY the upper `TREE_FG_FRAC` slice of the current frame, in FRONT of the
         * player, using the same anchor/scale/frame as draw(). The lower portion (trunk/roots)
         * was already drawn behind the player in the main overlay pass, so together they read
         * as one tree whose canopy overlaps the character. Clipping guarantees only the top
         * band is painted and the sprite is never shifted or resized.
         */
        void drawUpper(Graphics2D g, long clockMs) {
            if (frames.length == 0 || cw == 0 || ch == 0) {
                return;
            }
            int t = (int) (((clockMs + phase) % total + total) % total);
            int idx = 0;
            for (int i = 0; i < frames.length; i++) {
                if (t < dur[i]) { idx = i; break; }
                t -= dur[i];
                idx = i;
            }
            int w = Math.max(1, (int) Math.round(cw * scale));
            int h = Math.max(1, (int) Math.round(ch * scale));
            int top = by - h;
            int cut = top + (int) Math.round(h * TREE_FG_FRAC);
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                    RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            g2.clip(new Rectangle(cx - w / 2, top, w, cut - top));
            g2.drawImage(frames[idx], cx - w / 2, by - h, w, h, null);
            g2.dispose();
        }
    }

    /* Load (once) and return the trimmed content of the project-relative sprite for <key>. */
    private Pack pack(String key) {
        Pack cached = packs.get(key);
        if (cached != null) {
            return cached;
        }
        Pack p = new Pack();
        BufferedImage src = null;
        String path = ASSET_OVERRIDES.containsKey(key)
                ? ASSET_OVERRIDES.get(key)
                : ASSET_DIR + key + ".png";
        try {
            src = ImageIO.read(new File(path));
        } catch (IOException e) {
            System.err.println("Could not load asset: " + path
                    + " (" + e.getMessage() + ")");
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

    /* ===================== COMBINED ABANDONED INDUSTRIAL ZONE ===================== */

    /*
     * Load (once) and return the trimmed opaque content of a project-root industrial PNG
     * under `key`. It mirrors pack() exactly — same opaqueBounds trimming and Pack shape —
     * but reads from the project root (the user-supplied sprites live there, not in
     * assets/city) and caches into the dedicated `industrial` map. Reusing the shared
     * Pack representation means drawPackScaled renders them with identical nearest-neighbour
     * scaling, so proportions, transparency and pixel-art are preserved (req. 8, 10).
     */
    private Pack loadIndustrial(String key) {
        Pack cached = industrial.get(key);
        if (cached != null) {
            return cached;
        }
        Pack p = new Pack();
        BufferedImage src = null;
        String file = INDUSTRIAL_FILES.get(key);
        try {
            src = ImageIO.read(new File(file));
        } catch (IOException e) {
            System.err.println("Could not load industrial asset: " + file
                    + " (" + e.getMessage() + ")");
        }
        if (src == null) {
            p.img = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
            p.cw = 0;
            p.ch = 0;
            industrial.put(key, p);
            return p;
        }
        Rectangle box = opaqueBounds(src);
        p.img = src.getSubimage(box.x, box.y, box.width, box.height);
        p.cw = box.width;
        p.ch = box.height;
        industrial.put(key, p);
        return p;
    }

    /*
     * Merge the two top-left blocks — the pond park rect(6,6,352,218) and the garden
     * rect(442,6,284,218) — into a single continuous abandoned industrial zone. This is a
     * pure FINAL overlay clipped strictly to the merged footprint, so it cannot displace or
     * re-randomise anything drawn before it elsewhere on the map: the rest of the city stays
     * byte-identical (req: keep all other blocks untouched).
     *
     * Steps:
     *   1. Re-tile the whole footprint with the EXISTING sheet grass. This erases the Cedar
     *      Boulevard asphalt + its two pavement strips that divided the blocks, plus the pond,
     *      all old buildings, trees, bushes, plants, benches, paths and rubbish inside the two
     *      blocks — no new ground texture is introduced (req. 3, 4).
     *   2. Lay a continuous 14px grey-pavement ring on the footprint's outer edge using the
     *      SAME walkTiles + fallback colour as the city sidewalks, so the merged plot is
     *      wrapped in a boundary matching existing style, width and tile alignment (req. 5, 6).
     *   3. Draw the five industrial sprites bottom-centre-anchored on the open grass, back row
     *      first then the two front corner pieces, so the larger warehouses/factory form the
     *      core with the water tower and small collapsed structure flanking them. Footprints
     *      are verified disjoint and inside the inner grass so nothing overlaps or is cropped
     *      (req. 7, 8, 9).
     *   4. Drop every live animated tree whose anchor falls inside the footprint so no baked
     *      foliage reappears over the new zone on later frames (req. 4).
     */
    private void drawIndustrialZone(Graphics2D bg) {
        // Merged footprint = the two original block rectangles side by side, INCLUDING the
        // Cedar Boulevard band that divided them.
        final int ZX0 = IND_X0, ZY0 = IND_Y0;     // 6, 6
        final int ZX1 = IND_X1, ZY1 = IND_Y1;     // 726, 224

        // The two top-left blocks (pond park + garden) were ALREADY routed to the throwaway
        // scratch canvas during generation and decoration, so their pond / old buildings /
        // trees / paths / rubbish were never baked into `bg`. The footprint on `bg` is
        // therefore only the plain grass ground base + the road network + the cars/lanterns
        // that sit on the divider. We must remove ONLY the internal divider and then build
        // the new complex on grass. No old map content is "painted over".

        // 1. Erase the internal Cedar Boulevard divider (asphalt + BOTH of its pavement
        //    strips) inside the footprint back to the EXISTING grass. Cedar centre v2x=400,
        //    half-road v2w/2=20, sidewalk side=14 → the road+pavement band is exactly
        //    x[366,434]. Repainting just this band with the world's own grass tiles (same
        //    grid, so seamless with the surrounding ground) removes every trace of the
        //    dividing road, its pavement and its markings without touching ANY outer
        //    sidewalk, the horizontal Market Path below, or anything outside the footprint.
        final int divX0 = v2x - v2w / 2 - side;   // 366
        final int divX1 = v2x + v2w / 2 + side;   // 434
        tileRegion(bg, divX0, ZY0, divX1, ZY1, grassTiles);

        // 2. LOCALIZED FIX — remove ONLY the zebra-crossing section that touches the
        //    industrial area's bottom boundary. The Cedar Blvd x Market Path junction draws a
        //    NORTH-approach crosswalk (drawCrosswalks -> crossJunction -> crossH) whose white
        //    vertical stripes fall exactly on the lot's bottom edge, at
        //      x = v2x +/- (v2w/2 - pull)  = 400 +/- 17  -> x[383,417]
        //      y = (h2y - h2w/2 - gap - depth) .. (+ depth) = 228 .. 240
        //    (gap=4, depth=12, pull=3 as in crossJunction). This is the ONE crossing that sits
        //    on the industrial sidewalk band; the south/west/east bars are on the asphalt below
        //    and stay untouched. We repaint ONLY this small rectangle with the SAME walkTiles
        //    (the world grey-pavement set, laid on the global 0-anchored 32px grid so the new
        //    tiles join seamlessly with the existing sidewalk on both sides). Because
        //    drawIndustrialZone is the FINAL overlay pass it paints over the baked white
        //    stripes. Every other sidewalk tile, the entire horizontal strip, Market Path's
        //    asphalt + yellow centre line, traffic and all other crossings are left byte-
        //    identical — only the crossing gap is filled.
        final int xwPull = 3, xwGap = 4, xwDepth = 12;       // mirror crossJunction constants
        final int xwX0 = v2x - (v2w / 2 - xwPull);           // 383
        final int xwX1 = v2x + (v2w / 2 - xwPull);           // 417
        final int xwY0 = h2y - h2w / 2 - xwGap - xwDepth;    // 228
        final int xwY1 = xwY0 + xwDepth;                     // 240
        tileRegionCol(bg, xwX0, xwY0, xwX1, xwY1,
                walkTiles, new Color(174, 181, 191));

        // 3. Build the abandoned industrial complex on the grass. Each tuple is
        //    (sprite key, centre-x, baseline-y, uniform scale). Back row first (lower
        //    baseline = further away) then front row, so nearer structures correctly
        //    occlude further ones (isometric depth). Scales come from each sprite's
        //    measured opaque box; all footprints stay within x[6,726], y>=12 and are
        //    horizontally disjoint so nothing overlaps or is cropped.
        // Five buildings arranged in FIVE mutually x-disjoint columns across the inner
        // grass (verified against each sprite's measured opaque box): tower, warehouse
        // (wh008), main factory (wh098), collapsed structure and warehouse-with-containers
        // (wh028). Because every column is horizontally disjoint with a visible gap, NO two
        // buildings — bases, shadows or roofs included — can overlap, so each is fully
        // visible. Scales keep the original proportions/perspective (≈0.58–0.80), and every
        // footprint sits inside the plot's inner grass x[20,685], y[6,224]. Draw the deeper
        // (smaller-baseline) row first, then the nearer row, for correct isometric depth.
        Object[][] back = {
            {"tower",    72, 150, 0.74},  // water tower — open back-left corner
            {"wh098",   354, 158, 0.80},  // damaged main factory — central, largest
            {"wh028",   618, 156, 0.78},  // warehouse with containers — back-right
        };
        Object[][] front = {
            {"wh008",   201, 212, 0.76},  // warehouse — front, left-of-centre
            {"collapse", 490, 214, 0.58}, // small collapsed structure — front-right-of-centre
        };
        // Draw only the five exterior industrial building sprites (back row first, then
        // the front row) so nearer structures correctly occlude further ones. All
        // factory-interior equipment props have been removed from this area. The two
        // drawPackSet calls also RECORD each building's opaque footprint so the litter
        // pass below can keep every piece of trash clear of the buildings.
        ArrayList<Rectangle> indBuildings = new ArrayList<>();
        drawPackSet(bg, back, indBuildings);
        // index 1 of the back set is the central damaged main factory (wh098); remember its
        // actual footprint as the epicenter for the pollution-gloom overlay added later.
        factoryFootprint = indBuildings.get(1);
        drawPackSet(bg, front, indBuildings);

        // 3b. FILTH. Drench the open ground around and between every building in dense,
        //     irregular clusters of dustbins, cardboard boxes and overflowing black garbage
        //     bags so this plot reads as the most polluted, neglected corner of the whole
        //     city. Uses ONLY the existing trash/decoration pack sprites (req: no new art);
        //     the five buildings are untouched — this pass merely ADDS ground litter in the
        //     gaps between them. Every item is rejected if its bounding box would intersect
        //     a building footprint (so buildings stay recognizable and entrances are never
        //     buried) and kept strictly inside the industrial plot's inner bounds.
        drawIndustrialTrash(bg, indBuildings);

        // 4. Drop any live animated tree whose anchor fell inside the footprint. Those were
        //    drawn on the scratch canvas (so none are baked into `bg`), but we defensively
        //    clear the overlay list so the per-frame animated pass can never repaint foliage
        //    over the new industrial zone.
        animatedTrees.removeIf(at ->
                at.cx >= ZX0 && at.cx < ZX1 && at.by >= ZY0 && at.by < ZY1);
        // Drop the foreground upper-portion of any baked tree whose copy was drawn on the
        // scratch canvas (and therefore never reached `bg`), so no canopy slice ghosts over
        // the new industrial zone. Matches the animated-tree removal above, same footprint.
        foregroundStatics.removeIf(fg ->
                fg.cx >= ZX0 && fg.cx < ZX1 && fg.by >= ZY0 && fg.by < ZY1);

        // Release the scratch canvas — its contents (the original two blocks' art) are
        // intentionally discarded and must never appear in the finished background.
        if (scratchG != null) {
            scratchG.dispose();
            scratchG = null;
            scratchImg = null;
        }
    }

    // ============================================================================
    // FACTORY POLLUTION / GLOOM OVERLAY
    // ----------------------------------------------------------------------------
    // A separate translucent smog layer baked into the full-resolution `background`,
    // centred on the abandoned factory's ACTUAL world coordinates (factoryFootprint)
    // so it stays locked in place under camera movement. It is drawn above the
    // finished city but masked to grass pixels only, so every building, road, side-
    // walk, car, tree, litter, water and dirt sprite is left pixel-identical.
    //
    // Design goals -> implementation:
    //   * Natural spreading contamination (NOT concentric rings). The old sinusoidal
    //     ripple (which was the literal cause of the visible ring outlines) is gone.
    //     The haze now blends three irregular soft gradients:
    //       1. An ANISOTROPIC base reach — a smooth, ellipse-blended lobe per cardinal
    //          direction so the smog plume is much longer toward the east than the
    //          other sides (matching the user's "extend significantly to the right")
    //          while preserving the current south coverage.
    //       2. A low-frequency edge-noise term that wobbles the reach smoothly, so the
    //          outer boundary is irregular like a real plume (never a clean circle).
    //       3. A two-octave value-noise FBM "cloud" term that multiplies alpha to
    //          produce soft mottled smog variation with no periodic structure.
    //   * Radial fall-off uses DOUBLE smoothstep — (smoothstep)^2 — so the outermost
    //     alpha eases to exactly zero almost imperceptibly into the bright grass.
    //   * Factory core is a flat plateau of maximum darkness, gradually becoming
    //     lighter and more transparent outward.
    // ============================================================================
    private void drawFactoryPollution(Graphics2D bg) {
        // Epicenter: centre of the central factory footprint (world coords).
        int ex, ey;
        if (factoryFootprint != null) {
            ex = factoryFootprint.x + factoryFootprint.width / 2;
            ey = factoryFootprint.y + factoryFootprint.height / 2;
        } else { // defensive fallback: middle of the industrial plot
            ex = (IND_X0 + IND_X1) / 2;
            ey = (IND_Y0 + IND_Y1) / 2;
        }

        // ---------------------------------------------------------------------------
        // Anisotropic base reach: semi-axis per cardinal direction (px, from the
        // epicenter). Values chosen so:
        //   * east reaches ~760 (significantly extended right, into neighbouring blocks)
        //   * south stays ~520 (matches the previous bottom-side coverage)
        //   * west / north are shorter to keep the contamination concentrated around
        //     the industrial area and avoid spreading too far into the rest of the city.
        // The per-angle base radius is the smooth lerp of the two adjacent semi-axes
        // (see ax/ay below), which produces an organic teardrop plume with no
        // circular boundary and no visible seam between the four lobes.
        // ---------------------------------------------------------------------------
        final double AX_E = 910.0, AX_W = 700.0;   // east / west semi-axis (both sides wider still)
        final double AY_S = 770.0, AY_N = 360.0;   // south (bottom) UNCHANGED; north UNCHANGED
        final double CORE_RATIO = 0.34;            // flat darkest plateau ratio of reach
        final double PEAK_ALPHA = 208;             // very strong gloom in the core
        final int R = (int) Math.ceil(Math.max(AX_E, Math.max(AX_W, Math.max(AY_S, AY_N)))) + 2;

        // The haze is a GROUND layer: it only lands on green grass. Reading the already
        // finished `background` lets us mask out roads, sidewalks, buildings, cars, litter,
        // water and dirt so the overlay tints the earth WITHOUT obscuring any object.
        BufferedImage base = background;
        final int bw = base.getWidth();
        final int bh = base.getHeight();

        final int side = R * 2;
        BufferedImage layer = new BufferedImage(side, side, BufferedImage.TYPE_INT_ARGB);
        int[] px = layer.getRGB(0, 0, side, side, null, 0, side);

        for (int y = 0; y < side; y++) {
            int wy = ey + (y - R);
            if (wy < 0 || wy >= bh)
                continue;
            for (int x = 0; x < side; x++) {
                int wx = ex + (x - R);
                if (wx < 0 || wx >= bw)
                    continue;

                // Ground-only mask: keep the grass texture, skip every object/road.
                if (!isGrassPixel(base.getRGB(wx, wy)))
                    continue;

                double dx = wx - ex;
                double dy = wy - ey;
                double dist = Math.sqrt(dx * dx + dy * dy);
                if (dist < 1.0)
                    dist = 1.0;
                double ux = dx / dist;
                double uy = dy / dist;

                // Smoothly-blended directional base reach. The formula
                //   base = sqrt( (Ax*ux)^2 + (Ay*uy)^2 )
                // is exactly an ellipse whose semi-axes depend on the quadrant of (ux,uy),
                // so the four lobes meet continuously — no visible seam, no circle.
                double ax = (ux >= 0 ? AX_E : AX_W) * ux;
                double ay = (uy >= 0 ? AY_S : AY_N) * uy;
                double baseReach = Math.sqrt(ax * ax + ay * ay);

                // Low-frequency value noise gently wobbles the reach so the plume edge is
                // irregular (like real smog), never a perfect ellipse.
                double edgeN = pollutionNoise(wx * 0.011 + 13.7, wy * 0.011 + 7.1);
                double reach = baseReach * (0.86 + 0.28 * edgeN); // 0.86 .. 1.14 of base
                if (dist >= reach)
                    continue; // alpha stays 0 -> clean original city shows through

                double coreC = reach * CORE_RATIO; // flat darkest plateau

                double fall;
                double u;
                if (dist <= coreC) {
                    fall = 1.0;
                    u = 0.0;
                } else {
                    u = (dist - coreC) / (reach - coreC); // 0 at core edge -> 1 at rim
                    double s = 1.0 - u;
                    double sm = s * s * (3.0 - 2.0 * s);  // classic smoothstep in [0,1]
                    fall = sm * sm;                       // feather the rim extremely softly
                }

                // Soft cloud mottling (two-octave fbm) REPLACES the old ripple sine. It
                // multiplies alpha by ~0.68..1.10 so the smog has natural irregular
                // gradients. Because it uses 2D spatial noise (not distance-based), it
                // cannot produce concentric rings.
                double cloud = pollutionFbm(wx * 0.0085, wy * 0.0085);
                double a = PEAK_ALPHA * fall * (0.68 + 0.42 * cloud);
                if (a < 1.0)
                    continue;
                int alpha = (int) Math.min(255.0, a);

                // Colour: very dark green core -> muddy brown mid -> grey-green rim.
                double t = u;
                int r, g, b;
                if (t < 0.5) {
                    double k = t / 0.5; // core -> mid
                    r = lerp(16, 46, k);
                    g = lerp(34, 40, k);
                    b = lerp(16, 22, k);
                } else {
                    double k = (t - 0.5) / 0.5; // mid -> rim
                    r = lerp(46, 60, k);
                    g = lerp(40, 72, k);
                    b = lerp(22, 48, k);
                }
                px[y * side + x] = (alpha << 24) | (r << 16) | (g << 8) | b;
            }
        }
        layer.setRGB(0, 0, side, side, px, 0, side);

        // Composite the translucent ground layer at the factory's true world position.
        // SrcOver blending + the grass mask mean alpha=0 (and non-grass) regions leave the
        // buildings, roads and objects pixel-identical; everything beyond the world bounds
        // clips harmlessly.
        bg.drawImage(layer, ex - R, ey - R, null);
        // Keep an exact copy of the haze that was just baked into `background` (and its
        // top-left world coordinate) so foreground tree slices — drawn after the background
        // blit — can be re-tinted with the IDENTICAL gradient. No new/modified math here: this
        // is the same ARGB image, only referenced, so the existing pollution gradient is
        // neither removed, weakened nor redesigned.
        pollutionLayer = layer;
        pollutionLayerOX = ex - R;
        pollutionLayerOY = ey - R;
    }

    /* A pixel is open grass iff its green channel dominates BOTH red and blue. Calibrated
       against the rendered map: bright/dark/light grass blades all pass, while grey roads &
       sidewalks, building walls & shadows, litter, cars, water and dirt all fail, so the
       pollution haze lands only on the ground. */
    private static boolean isGrassPixel(int rgb) {
        int r = (rgb >> 16) & 255;
        int g = (rgb >> 8) & 255;
        int b = rgb & 255;
        return (g - r) >= 22 && (g - b) >= 22;
    }

    /* Deterministic 2D value noise in [0,1): bilinear-interpolated hashed lattice. Same
       output every render (no Random) so the pollution edge is stable across rebuilds. */
    private static double pollutionNoise(double x, double y) {
        int xi = (int) Math.floor(x), yi = (int) Math.floor(y);
        double xf = x - xi, yf = y - yi;
        double u = smooth01(xf), v = smooth01(yf);
        double a = hash2i(xi, yi);
        double b = hash2i(xi + 1, yi);
        double c = hash2i(xi, yi + 1);
        double d = hash2i(xi + 1, yi + 1);
        double ab = a + (b - a) * u;
        double cd = c + (d - c) * u;
        return ab + (cd - ab) * v;
    }

    /* Two-octave fractal value noise (fBm) in [0,1): a broad layer plus a half-amplitude,
       double-frequency layer. Used to give the smog soft, irregular cloud mottling with NO
       periodic/concentric structure, so the pollution reads as natural contamination rather
       than water ripples. */
    private static double pollutionFbm(double x, double y) {
        double a = pollutionNoise(x, y);
        double b = pollutionNoise(x * 2.03 + 41.0, y * 2.03 - 17.0);
        double v = 0.65 * a + 0.35 * b; // weighted octave mix, stays in [0,1)
        return v;
    }

    private static double smooth01(double t) {
        return t * t * (3.0 - 2.0 * t); // smoothstep easing for the lattice interp
    }

    private static double hash2i(int x, int y) {
        int h = x * 374761393 + y * 668265263; // large odd primes -> integer hash
        h = (h ^ (h >> 13)) * 1274126177;
        h = h ^ (h >> 16);
        return (h & 0xFFFFFF) / (double) 0x1000000; // [0,1)
    }

    private static int lerp(int a, int b, double t) {
        return (int) Math.round(a + (b - a) * t);
    }

    /* Draw every (key, cx, by, scale) tuple of an industrial building set, recording each
       building's opaque ground footprint into `footprints` so the litter pass can keep clear
       of it (buildings are never drawn over by trash). */
    private void drawPackSet(Graphics2D bg, Object[][] place,
            ArrayList<Rectangle> footprints) {
        for (Object[] t : place) {
            Pack p = loadIndustrial((String) t[0]);
            int cx = (int) t[1];
            int by = (int) t[2];
            double s = (double) t[3];
            int w = Math.max(1, (int) Math.round(p.cw * s));
            int h = Math.max(1, (int) Math.round(p.ch * s));
            Rectangle fp = new Rectangle(cx - w / 2, by - h, w, h);
            footprints.add(fp);
            // Industrial buildings are solid. The full box stays as the placement
            // footprint/barrier; the player collides with the tight silhouette instead.
            addBuildingSolid(p, fp, cx, by, s);
            drawPackScaled(bg, p, cx, by, s);
        }
    }

    // ============================================================================
    // INDUSTRIAL LITTER ENGINE
    // ----------------------------------------------------------------------------
    // Piles the open ground of the abandoned industrial plot with dustbins, cardboard
    // boxes and black garbage bags at the highest practical density, so it reads as the
    // filthiest, most neglected corner of the city. Every sprite is an EXISTING pack asset
    // (no new art). The five factory buildings are untouched — the pass only ADDS ground
    // litter, rejecting any item whose bounding box would cover a building so the
    // structures stay fully recognizable and their entrances are never buried. Items are
    // grouped into many irregular clusters (bins with overflowing bags and boxes spilling
    // around them, heaps in the open gaps and loading areas) and drawn far-to-near so
    // nearer rubbish occludes further, giving a naturally messy (not gridded) look.
    // ============================================================================
    // Pools used to build a single heap, weighted so bags dominate the sprawl and bins
    // anchor the clusters.
    private static final String[] IND_BINS = {"trash_closed", "trash_open"};
    private static final String[] IND_BAGS = {"trashbag"};
    private static final String[] IND_BOXES = {"box_h", "box_v", "box_open"};

    /**
     * Drench the industrial plot with dense, irregular garbage clusters. A deterministic
     * private RNG is used so NOTHING about the rest of the world's generation changes.
     * @param bg         the final background canvas
     * @param buildings  opaque footprints of the five industrial sprites to avoid covering
     */
    private void drawIndustrialTrash(Graphics2D bg, ArrayList<Rectangle> buildings) {
        Random tr = new Random(0xC0FFEE11L);
        // Inner bounds: every trash bounding box is kept strictly inside the plot's grass
        // (the merged footprint is x[6,726] y[6,224]; the grey pavement ring is 14px wide,
        // so usable open ground is ~x[20,712] y[20,210]). We let items sit right up to the
        // kerb edges for the "spilled onto the sidewalk" look but never off the plot.
        final int TX0 = 14, TY0 = 18, TX1 = 714, TY1 = 218;

        // ---- Even, block-wide distribution (NOT concentrated in a few clusters) ----
        // The plot is littered by three cooperating layers so the whole industrial
        // block reads as heavily abandoned rather than having garbage bunched into two
        // or three hotspots:
        //   Layer A — a jittered grid that throws thin, scattered pieces into (almost)
        //             every open cell across the ENTIRE plot: the gaps between the five
        //             buildings, along every side wall, behind each structure, in the
        //             top/left/right/bottom kerb strips, the four corners and the
        //             remaining empty grass patches. This guarantees even coverage.
        //   Layer B — a set of denser, irregular heaps anchored at warehouse entrances,
        //             loading aprons, building corners and the open foreground so there
        //             are believable clusters and it doesn't look uniformly spread.
        //   Layer C — tiny low-scale scraps of rubbish sprinkled randomly throughout for
        //             fine, natural mess between the bigger pieces.
        // Every piece is still rejected if it would overlap a building footprint, so the
        // five industrial structures stay fully recognizable and are never buried.

        ArrayList<double[]> items = new ArrayList<>(); // {cx, by, scale, keyIdx, mirror}

        // Layer A — dense jittered grid scatter over the whole plot. A 15px cell throws
        // 2-4 pieces into ~92% of cells, so the entire block (every gap, wall, corner and
        // open-grass patch, especially the middle and lower portions) is blanketed in
        // litter while the small per-cell count jitter keeps the density irregular rather
        // than mechanically gridded.
        final int STRIDE = 15;
        for (int gx = TX0 + 5; gx <= TX1 - 5; gx += STRIDE) {
            for (int gy = TY0 + 5; gy <= TY1 - 5; gy += STRIDE) {
                if (tr.nextDouble() < 0.08) {
                    continue; // only a few cells stay bare for organic irregularity
                }
                int n = 2 + tr.nextInt(3); // 2-4 pieces per occupied cell
                for (int k = 0; k < n; k++) {
                    int cx = gx + tr.nextInt(11) - 5;
                    int by = gy + tr.nextInt(11) - 5;
                    items.add(pickLitter(tr, cx, by, 0));
                }
            }
        }

        // Layer B — many denser irregular heaps spread evenly across ALL five building
        // zones (tower, wh008, factory wh098, collapse, wh028), every corner, side wall,
        // behind-structure gap AND — most importantly — the large empty open-grass areas
        // through the MIDDLE and LOWER portions of the plot, so no region stays clean and
        // there are many separate visible clusters from one end of the block to the other.
        // Counts are raised well above the previous pass so the plot reads heavily polluted.
        // {anchor-x, anchor-y, spread-radius, item-count}
        int[][] heaps = {
            // --- building-anchored piles: walls, entrances, behind structures ---
            {72, 150, 28, 22},   // water tower base
            {44, 132, 18, 16},   // water tower left wall
            {100, 138, 18, 16},  // water tower right wall
            {24, 120, 18, 16},   // far-left vertical open strip
            {120, 36, 20, 16},   // top-left corner grass
            {210, 96, 20, 16},   // behind wh008 (upper-left grass)
            {150, 200, 26, 24},  // wh008 front loading apron (big)
            {252, 178, 22, 18},  // wh008 right side / gap to factory
            {300, 110, 20, 16},  // factory left side / behind
            {354, 200, 30, 26},  // main factory front apron (largest heap)
            {354, 130, 20, 16},  // behind factory wh098
            {410, 120, 20, 16},  // factory right side / behind
            {500, 40, 20, 16},   // top-centre corner grass
            {470, 200, 24, 20},  // collapsed structure base
            {520, 150, 22, 18},  // open gap collapse <-> wh028
            {560, 96, 20, 16},   // behind collapse (upper grass)
            {618, 190, 30, 26},  // wh028 front apron / containers (largest heap)
            {618, 92, 20, 16},   // behind wh028
            {672, 150, 22, 18},  // wh028 right wall
            {660, 40, 18, 15},   // top-right corner grass
            {700, 110, 18, 16},  // far-right vertical strip
            // --- middle open-grass band (the large empty area between buildings) ---
            {180, 140, 24, 20},  // mid-left open grass
            {255, 130, 22, 18},  // mid centre-left open grass
            {300, 160, 24, 20},  // mid open grass between wh008 & factory
            {450, 140, 24, 20},  // mid centre-right open grass
            {540, 120, 22, 18},  // mid open grass between collapse & wh028
            // --- lower / foreground open-grass band (must not stay empty) ---
            {90, 205, 24, 22},   // bottom-left open foreground
            {300, 206, 24, 22},  // bottom-centre open foreground
            {410, 208, 24, 22},  // bottom centre-right open foreground
            {598, 212, 24, 22},  // bottom-right open foreground
            {660, 205, 22, 20},  // bottom far-right open foreground
            {150, 182, 20, 18},  // lower-left grass strip
            {490, 178, 22, 20},  // lower-centre grass behind collapse
        };
        for (int[] hh : heaps) {
            int hx = hh[0], hy = hh[1], rad = hh[2], cnt = hh[3];
            for (int k = 0; k < cnt; k++) {
                double ang = tr.nextDouble() * Math.PI * 2;
                double rr = Math.sqrt(tr.nextDouble()) * rad;
                int cx = hx + (int) (Math.cos(ang) * rr);
                int by = hy + (int) (Math.sin(ang) * rr * 0.6); // flatter vertically = isometric
                items.add(pickLitter(tr, cx, by, 0));
            }
        }

        // Layer C — fine scattered scraps blanketing the whole plot for heavy, natural
        // mess between the bigger pieces. Most are thrown uniformly anywhere across the
        // block, and a further set is biased into the MIDDLE and LOWER open-grass bands
        // (by >= ~120) so those large empty areas are peppered with individual litter too.
        for (int k = 0; k < 420; k++) {
            int cx = TX0 + 4 + tr.nextInt(TX1 - TX0 - 8);
            int by = TY0 + 4 + tr.nextInt(TY1 - TY0 - 8);
            items.add(pickLitter(tr, cx, by, 1));
        }
        for (int k = 0; k < 460; k++) {
            int cx = TX0 + 4 + tr.nextInt(TX1 - TX0 - 8);
            int by = 120 + tr.nextInt(TY1 - 120 - 4); // middle & lower open ground
            items.add(pickLitter(tr, cx, by, 1));
        }

        // Far-to-near so nearer rubbish correctly occludes the pieces behind it.
        items.sort((x, y) -> Integer.compare((int) x[1], (int) y[1]));

        for (double[] it : items) {
            int cx = (int) it[0];
            int by = (int) it[1];
            double scale = it[2];
            Pack p = pack(keyOfIndex((int) it[3]));
            if (p.cw == 0 || p.ch == 0) {
                continue;
            }
            int w = Math.max(1, (int) Math.round(p.cw * scale));
            int h = Math.max(1, (int) Math.round(p.ch * scale));
            Rectangle box = new Rectangle(cx - w / 2, by - h, w, h);
            // Keep inside the plot and clear of every building footprint.
            if (box.x < TX0 || box.y < TY0
                    || box.x + box.width > TX1 || box.y + box.height > TY1) {
                continue;
            }
            boolean hitsBuilding = false;
            for (Rectangle b : buildings) {
                if (box.intersects(b)) {
                    hitsBuilding = true;
                    break;
                }
            }
            if (hitsBuilding) {
                continue;
            }
            final boolean mir = it[4] == 1;
            if (mir) {
                drawTrashMirrored(bg, p, cx, by, scale);
            } else {
                drawPackScaled(bg, p, cx, by, scale);
            }
            // Industrial-zone litter (bins/boxes/bags) is solid: a tight silhouette that
            // follows each piece's drawn opaque pixels (mirrored to match when applicable),
            // replacing the player's collision for the old feet box while the box itself
            // stays in solidRects for all placement/overlap logic.
            addSpriteSolid(p, footRect(cx, by, w, h), cx, by, scale, mir);
        }
    }

    /* Stable integer id for a litter sprite key (so clusters can be sorted/drawn later). */
    private int keyIndex(String key) {
        String[] all = {"trash_closed", "trash_open", "trashbag", "box_h", "box_v", "box_open"};
        for (int i = 0; i < all.length; i++) {
            if (all[i].equals(key)) {
                return i;
            }
        }
        return 0;
    }

    /* Inverse of keyIndex — recover the sprite key from its stored integer id. */
    private String keyOfIndex(int idx) {
        String[] all = {"trash_closed", "trash_open", "trashbag", "box_h", "box_v", "box_open"};
        return all[Math.max(0, Math.min(all.length - 1, idx))];
    }

    /*
     * Choose one litter sprite (key + uniform scale + horizontal facing) for the
     * industrial plot, using ONLY existing pack assets. Dustbins are largest and anchor
     * the piles, overflowing black bags dominate the sprawl, cardboard boxes fill the
     * gaps. When tiny!=1 a small low-scale scrap is returned instead (fine scattered
     * rubbish). Returns a packed double[]: {cx, by, scale, keyIndex, mirror}.
     */
    private double[] pickLitter(Random r, int cx, int by, int tiny) {
        double cat = r.nextDouble();
        String key;
        double scale;
        if (tiny != 0) {
            if (cat < 0.5) {
                key = IND_BAGS[0];
            } else {
                key = IND_BOXES[r.nextInt(IND_BOXES.length)];
            }
            scale = 0.7 + r.nextDouble() * 0.3;   // small scraps
        } else if (cat < 0.22) {
            key = IND_BINS[r.nextInt(IND_BINS.length)];
            scale = 1.15 + r.nextDouble() * 0.25; // dustbins, anchor heaps
        } else if (cat < 0.70) {
            key = IND_BAGS[0];
            scale = 1.1 + r.nextDouble() * 0.5;   // overflowing black bags
        } else {
            key = IND_BOXES[r.nextInt(IND_BOXES.length)];
            scale = 1.0 + r.nextDouble() * 0.4;   // cardboard boxes
        }
        return new double[]{cx, by, scale, keyIndex(key), r.nextBoolean() ? 1 : 0};
    }

    /*
     * Draw a pack sprite bottom-centre-anchored at (cx, by) like drawPackScaled but
     * horizontally MIRRORED, so repeated bin/box sprites read with two facings and the litter
     * sprawl looks less repetitive. Uniform scale + mirror keeps the original proportions
     * (no vertical distortion); nearest-neighbour keeps the pixel art crisp.
     */
    private void drawTrashMirrored(Graphics2D g, Pack p, int cx, int by, double scale) {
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
        AffineTransform t = new AffineTransform();
        t.translate(cx + w / 2.0, by - h);
        t.scale(-scale, scale);
        g2.drawImage(p.img, t, null);
        g2.dispose();
    }

    // ============================================================================
    // ACID SLIME ENEMY  (Level 2+)  — first enemy type
    // ----------------------------------------------------------------------------
    // A self-contained, purely ADDITIVE enemy system. It reuses the already-present
    // art (acid-slime-sheet.png + projectile.png) sliced the same nearest-neighbour,
    // feet-anchored way every other animated sprite in this file is handled, renders
    // through the SAME world + camera transform the player uses, and damages the
    // player ONLY through the existing HealthModel.tryDamage(...) sink. No unrelated
    // system is rewritten.
    //
    // Behaviour implemented here, per the enemy spec:
    //   • Continuous, capped spawn: slimes emerge ONE AT A TIME from a single FIXED,
    //     predefined open ROAD node on the industrial zone's south frontage (Market Path,
    //     SLIME_SPAWN_X/Y), staggered by SLIME_SPAWN_INTERVAL_MS, ramping up to a HARD cap
    //     of SLIME_MAX_ALIVE (6). When 6 are alive spawning stops; the moment the player
    //     defeats one (it is culled after its death anim) a replacement is released — at
    //     that SAME fixed location — at the next interval tick. This runs for the whole
    //     level, so the player keeps meeting slimes. The node sits on open asphalt, clear
    //     of buildings/props, and no duplicate entity is ever produced.
    //   • Road following: each slime walks the 3x3 road-centreline grid (the vertical
    //     centrelines x=400/776/1200 and horizontal centrelines y=260/576/880 — every
    //     node sits on asphalt) using a simple Manhattan waypoint path, so it turns at
    //     real intersections and never cuts across grass/buildings/parks/ponds/obstacles.
    //   • Stop-and-stay: on reaching the grid node nearest its assigned recycling anchor
    //     (a plastic bottle or a green dumpster) it stops there permanently and idles
    //     (no chasing, no wandering).
    //   • Ranged attack: while waiting, if the player comes within ATTACK_RANGE it plays
    //     its attack animation and, on a fixed cooldown, throws an animated GREEN SLIME
    //     BALL (procedurally drawn blob) at the player's CURRENT position. It damages the
    //     player once on hit, splats, and is removed on hit or when it leaves the world.
    //   • Automatic player attack (stepPlayerAutoAttack): when the closest living slime is
    //     inside PLAYER_AUTO_RANGE the player FIRES A VISIBLE ARROW projectile at it, once
    //     per PLAYER_AUTO_COOLDOWN_MS, with no key press. The arrow travels through the
    //     world and only damages a slime on COLLISION; a slime has 2 HP so it takes two
    //     arrow hits to be defeated. Each arrow hits exactly one slime and can never leave
    //     the player's range (it expires at the range edge even on a miss).
    //   • Tuning: movement speed is 50% of the original and displayed size 60% of the
    //     original (uniform scale, pixel-art proportions preserved). damageSlimesInRadius
    //     remains as a reusable instant-defeat AoE seam (not used by the arrow attack).
    // ============================================================================

    // ---- Art paths & slicing geometry (read from the existing sheets) ----------
    private static final String SLIME_SHEET_FILE = "acid-slime-sheet.png";
    private static final int SLIME_CELL = 32;        // 32x32 native frames
    private static final int SLIME_COLS = 6;         // 6 frames per direction-row
    private static final int SLIME_PIVOT_X = 16;     // feet anchor (from JSON)
    private static final int SLIME_PIVOT_Y = 28;
    // On-world scale. Reduced to 60% of the previous 1.5 (= 0.9) as required, so the
    // slime displays at ~29px (down from ~48px). Uniform scale, so the original 32x32
    // proportions and pixel-art are preserved exactly — never stretched.
    private static final double SLIME_SCALE = 0.9;

    // State / direction indices (frame array dimension order).
    private static final int SL_IDLE = 0, SL_WALK = 1, SL_ATTACK = 2, SL_DEATH = 3;
    private static final int DIR_DOWN = 0, DIR_LEFT = 1, DIR_RIGHT = 2, DIR_UP = 3;
    // Row of the DOWN frame for each state; left/right/up are +1/+2/+3 (matches the
    // sheet's idle_down,idle_left,idle_right,idle_up ordering, walk..., death...).
    private static final int[] SLIME_STATE_BASE_ROW = {0, 4, 8, 16};
    private static final int[] SLIME_STATE_FRAME_MS = {160, 100, 90, 120};

    // The projectile is a procedurally-drawn green slime ball (see drawSlimeBall); no
    // external sheet is used. PROJ_CELL is kept only as the world-bound margin so the
    // ball is culled just after fully leaving the playable world.
    private static final int PROJ_CELL = 32;
    private static final int SLIME_BALL_FPS = 12;        // wobble animation rate (flight)
    private static final int SLIME_SPLAT_FPS = 16;       // splat animation rate (on hit)
    private static final long SLIME_SPLAT_MS = 260L;     // total splat duration
    private static final int SLIME_BALL_LUMPS = 7;       // irregularity lobes on the blob

    // ---- Tuning ----------------------------------------------------------------
    // SLIME_MAX_ALIVE is a HARD cap: at most 6 Acid Slimes are ever simultaneously
    // alive; spawning stops at 6 and resumes (after a short delay) once one is defeated.
    private static final int SLIME_MAX_ALIVE = 6;
    // Delay between individual spawns / respawn checks (gradual, never all at once).
    private static final long SLIME_SPAWN_INTERVAL_MS = 3000L;
    // The first slime appears shortly after Level 2 begins.
    private static final long SLIME_FIRST_SPAWN_DELAY_MS = 1200L;
    // Movement speed reduced to 50% of the previous 52 (= 26 px/s; player ~57).
    private static final double SLIME_SPEED = 26.0;
    // Enemy ranged-attack / detection radius (ATTACK_RANGE) is now DERIVED from the
    // player's automatic arrow range (PLAYER_AUTO_RANGE) below so it is EXACTLY 120% of
    // it, measured in the SAME world-coordinate system and distance metric as the
    // player's range (so the +20% difference is precise). Declared after its dependency.
    // Attack recovery raised by the required +0.5s: the previous 1600ms cadence becomes
    // 2100ms between consecutive slime-ball shots (applied uniformly to every Acid Slime;
    // the player's arrow cooldown PLAYER_AUTO_COOLDOWN_MS is left untouched). A further
    // +2000ms (2-second) cooldown is now layered on, making the cadence 4100ms.
    private static final long ATTACK_COOLDOWN_MS = 4100L;
    // Green slime-ball travel speed reduced to EXACTLY 70% of the previous 250 px/s.
    private static final double PROJ_SPEED = 175.0;
    private static final double PROJ_HIT_RADIUS = 15.0;       // world px to register a hit (unchanged)

    // ---- Automatic player arrow attack (rewritten) ---------------------------
    // The player automatically FIRES A VISIBLE ARROW at the NEAREST living slime that
    // comes within PLAYER_AUTO_RANGE, once every PLAYER_AUTO_COOLDOWN_MS — no key press
    // is required and at most one arrow is released per cooldown (never continuous fire).
    // PLAYER_AUTO_RANGE is now REDUCED (was 160) so a slime must come closer before the
    // player targets it. The arrow is a real travelling projectile: it damages a slime
    // ONLY on collision, hits exactly ONE slime, and is hard-capped so it can never fly
    // beyond PLAYER_AUTO_RANGE (it expires at the range edge even on a miss). A slime now
    // has SLIME_MAX_HP (2) HP and must be hit by two arrows to be defeated.
    private static final double PLAYER_AUTO_RANGE = 120.0;
    private static final long PLAYER_AUTO_COOLDOWN_MS = 2500L;
    // Acid Slime detection/attack radius: EXACTLY 120% of the player's automatic arrow
    // attack range (PLAYER_AUTO_RANGE), using the same world-distance metric, so the
    // +20% difference is accurate. 120% * 120 = 144 world px.
    private static final double ATTACK_RANGE = PLAYER_AUTO_RANGE * 1.2;
    // Per-arrow tuning.
    private static final double ARROW_SPEED = 340.0;       // px/s travel speed
    private static final double ARROW_HIT_RADIUS = 14.0;   // world px to register an arrow hit
    private static final int SLIME_MAX_HP = 2;             // arrows needed to defeat a slime
    // Duration of the brief white hit-flash drawn on a slime right after an arrow lands.
    private static final long SLIME_HURT_FLASH_MS = 220L;
    // Legacy strike-flash duration, now reused to mark each arrow IMPACT point briefly.
    private static final double PLAYER_STRIKE_DUR_MS = 170.0;
    // Size (world px) of the green slime-ball projectile body / splat.
    private static final double SLIME_BALL_R = 9.0;

    // ---- Player arrow sprite art (projectile.png) ----------------------------
    // The player's travelling ARROW projectile is rendered from the EXISTING
    // projectile.png sheet (sliced exactly like the slime tree/dumpster sheets:
    // read straight from the PNG at its grid positions matching projectile.json,
    // no new image library or JSON parser). The sheet is a grid of 32x32 frames;
    // flight rows 0..7 are the 8 travel directions (right, down_right, down,
    // down_left, left, up_left, up, up_right), each an ARROW_FRAMES-frame loop at
    // ARROW_FPS fps (per projectile.json). Uniform ARROW_SCALE preserves the
    // original pixel-art proportions; nothing about the artwork is redrawn.
    private static final String PROJECTILE_SHEET_FILE = "projectile.png";
    private static final int ARROW_CELL = 32;        // 32x32 native frames
    private static final int ARROW_DIR_ROWS = 8;     // 8 directional flight rows
    private static final int ARROW_FRAMES = 4;       // frames per flight row
    private static final int ARROW_FPS = 12;         // flight animation rate
    private static final int ARROW_PIVOT = 16;       // centre pivot (from JSON)
    private static final double ARROW_SCALE = 0.7;   // uniform on-world scale

    // ---- World-space data ------------------------------------------------------
    private BufferedImage[][][] slimeFrames;   // [state][dir][frame]
    private BufferedImage[][] arrowFrames;     // [dirRow(0..7)][frame(0..3)]
    private boolean slimeAssetsBuilt = false;
    private boolean slimeAssetsFailed = false;

    private final ArrayList<AcidSlime> acidSlimes = new ArrayList<>();
    private final ArrayList<SlimeProjectile> slimeProjectiles = new ArrayList<>();
    private boolean slimesActive = false;      // true from Level 2 onward
    private long lastSlimeStepMs = 0;          // worldClockMs at previous sim step
    private long nextSlimeSpawnMs = 0;         // worldClockMs the next slime may spawn
    private int slimePlanIndex = 0;            // round-robin index into recycling anchors
    private Random slimeRnd = new Random(0xA511CEL);

    // Automatic player-arrow-attack state. The nearest slime within PLAYER_AUTO_RANGE is
    // shot at once per cooldown; `playerNextAttackMs` gates the cadence (one arrow per
    // cooldown, never continuous). Live arrows are held in `playerArrows`; the
    // playerStrike* fields drive a brief impact-spark flash where an arrow lands.
    private long playerNextAttackMs = 0;
    private final ArrayList<PlayerArrow> playerArrows = new ArrayList<>();
    private boolean playerStrikeActive = false;
    private long playerStrikeStartMs = 0;
    private double playerStrikeX = 0;
    private double playerStrikeY = 0;
    private double playerStrikeSrcX = 0;
    private double playerStrikeSrcY = 0;

    // The 3x3 road-centreline waypoint grid (all values are real asphalt centre lines).
    private static final int[] GRID_X = {400, 776, 1200};   // v2x, v1x, v3x
    private static final int[] GRID_Y = {260, 576, 880};    // h2y, h1y, h3y

    // ---- Fixed Acid Slime spawn location --------------------------------------
    // EVERY Acid Slime — the initial spawns AND every replacement released after the
    // player defeats one — emerges from this ONE predefined, fixed world position. No
    // random or per-spawn varying location is ever chosen. The node is the LEFTMOST
    // road centre-line intersection on Market Path (GRID_X[0]=400, GRID_Y[0]=260), the
    // abandoned industrial zone's open south frontage: it sits on asphalt and is clear
    // of buildings, props, water and collision boundaries, so a slime can never spawn
    // overlapping an obstacle. The coordinates are defined ONCE here and reused for
    // every spawn, including respawns after a defeat. From here each slime still walks
    // the road-only grid toward its assigned recycling (bottle / dumpster) target.
    private static final int SLIME_SPAWN_COL = 0;   // GRID_X[0] = 400 (left asphalt node)
    private static final int SLIME_SPAWN_ROW = 0;   // GRID_Y[0] = 260 (Market Path frontage)
    private static final double SLIME_SPAWN_X = GRID_X[SLIME_SPAWN_COL];  // 400 world px
    private static final double SLIME_SPAWN_Y = GRID_Y[SLIME_SPAWN_ROW];  // 260 world px

    // ==========================================================================
    // POLLUTION GHOSTS (Level 3)
    // --------------------------------------------------------------------------
    // Flying MELEE chasers introduced in Level 3. They reuse the EXISTING
    // ghost-sheet.png / ghost-sheet.json artwork (sliced exactly like the Acid
    // Slime sheet: same 32x32 grid, same idle/walk/attack/death row layout), so
    // no new image library, JSON parser, replacement sprite or placeholder is
    // introduced. Unlike the road-following Acid Slimes, a ghost floats DIRECTLY
    // toward the player through ALL terrain (no road-following, no collision
    // avoidance), deals 1 HEART of contact damage on touch via the existing
    // HealthModel.tryDamage sink (sharing the same i-frames/invulnerability as
    // the slime balls), is defeated by a SINGLE player arrow (1 HP), and spawns
    // gradually — one every GHOST_SPAWN_INTERVAL_MS — from the SAME fixed world
    // coordinates the Acid Slimes use (SLIME_SPAWN_X/Y = 400,260), coexisting
    // alongside them. A hard cap of GHOST_MAX_ALIVE (4) living is enforced.
    // ---- Art paths & slicing geometry (read from ghost-sheet.json) -----------
    private static final String GHOST_SHEET_FILE = "ghost-sheet.png";
    private static final int GHOST_CELL = 32;        // 32x32 native frames
    private static final int GHOST_COLS = 6;         // 6 frames per direction-row
    // Ghosts float, so they are anchored at the sprite CENTRE (16,16) rather than
    // the slime's feet pivot; the entity's (x,y) is its body centre.
    private static final int GHOST_PIVOT_X = 16;
    private static final int GHOST_PIVOT_Y = 16;
    private static final double GHOST_SCALE = 1.1;   // slightly larger, uniform (no stretch)
    // State / direction indices (frame array dimension order).
    private static final int G_IDLE = 0, G_WALK = 1, G_ATTACK = 2, G_DEATH = 3;
    // Row of the DOWN frame for each state; left/right/up are +1/+2/+3 (matches the
    // sheet's idle_*, walk_*, attack_*, death_* ordering, identical to the slime).
    private static final int[] GHOST_STATE_BASE_ROW = {0, 4, 8, 16};
    private static final int[] GHOST_STATE_FRAME_MS = {160, 100, 90, 120};
    // ---- Tuning --------------------------------------------------------------
    // HARD cap: at most 4 Pollution Ghosts ever simultaneously alive.
    private static final int GHOST_MAX_ALIVE = 4;
    // Gradual one-per-interval spawns (and respawns once one is defeated).
    private static final long GHOST_SPAWN_INTERVAL_MS = 4000L;
    // The first ghost appears a couple seconds after Level 3 begins.
    private static final long GHOST_FIRST_SPAWN_DELAY_MS = 2000L;
    // Flying chase speed (~32 px/s; player ~57) so they slowly close the distance.
    private static final double GHOST_SPEED = 32.0;
    // A single player arrow defeats a ghost.
    private static final int GHOST_MAX_HP = 1;
    // Touch (melee) hit radius, measured ghost-centre to player-feet.
    private static final double GHOST_CONTACT_RADIUS = 18.0;
    // Duration of the brief white hit-flash drawn on a ghost right before it dies.
    private static final long GHOST_HURT_FLASH_MS = 220L;
    // ---- World-space data ----------------------------------------------------
    private BufferedImage[][][] ghostFrames;   // [state][dir][frame]
    private boolean ghostAssetsBuilt = false;
    private boolean ghostAssetsFailed = false;
    private final ArrayList<PollutionGhost> pollutionGhosts = new ArrayList<>();
    private boolean ghostsActive = false;      // true from Level 3 onward
    private long lastGhostStepMs = 0;          // worldClockMs at previous ghost sim step
    private long nextGhostSpawnMs = 0;         // worldClockMs the next ghost may spawn

    // Recycling anchors a slime targets: every green dumpster seed and every bottle.
    // Built lazily from the existing constants so this stays in sync with the world.

    /*
     * Slice the two enemy art sheets ONCE. Frames are read straight from the PNGs at
     * their known grid positions (matching acid-slime-sheet.json / projectile.json),
     * exactly the way the tree / dumpster / car sheets are sliced elsewhere in this
     * file — no new image library or JSON parser is introduced. On any load failure the
     * system disables itself (slimeAssetsFailed) so the game keeps running without the
     * enemy rather than crashing.
     */
    private void ensureSlimeAssetsBuilt() {
        if (slimeAssetsBuilt) {
            return;
        }
        slimeAssetsBuilt = true;
        BufferedImage slime;
        try {
            slime = ImageIO.read(new File(SLIME_SHEET_FILE));
        } catch (IOException e) {
            slime = null;
        }
        if (slime == null) {
            slimeAssetsFailed = true;
            return;
        }
        // [state][dir][frame]  (state 0..3, dir 0..3, frame 0..SLIME_COLS-1)
        slimeFrames = new BufferedImage[4][][];
        for (int state = 0; state < 4; state++) {
            slimeFrames[state] = new BufferedImage[4][];
            for (int dir = 0; dir < 4; dir++) {
                int row = SLIME_STATE_BASE_ROW[state] + dir;
                int y = row * SLIME_CELL;
                slimeFrames[state][dir] = new BufferedImage[SLIME_COLS];
                for (int c = 0; c < SLIME_COLS; c++) {
                    int x = c * SLIME_CELL;
                    if (x + SLIME_CELL <= slime.getWidth() && y + SLIME_CELL <= slime.getHeight()) {
                        slimeFrames[state][dir][c] =
                                toArgb(slime.getSubimage(x, y, SLIME_CELL, SLIME_CELL));
                    }
                }
            }
        }
        // Slice the 8-directional arrow FLIGHT sheet (projectile.png) into
        // arrowFrames[dirRow][frame] (8 rows x ARROW_FRAMES frames), read straight
        // from the PNG at its grid positions (matching projectile.json). This is the
        // PLAYER's arrow projectile art. On load failure arrowFrames is left null and
        // PlayerArrow.draw falls back to the procedural arrow so the game still runs.
        try {
            BufferedImage proj = ImageIO.read(new File(PROJECTILE_SHEET_FILE));
            if (proj != null) {
                arrowFrames = new BufferedImage[ARROW_DIR_ROWS][ARROW_FRAMES];
                for (int row = 0; row < ARROW_DIR_ROWS; row++) {
                    int ry = row * ARROW_CELL;
                    for (int c = 0; c < ARROW_FRAMES; c++) {
                        int cx = c * ARROW_CELL;
                        if (cx + ARROW_CELL <= proj.getWidth()
                                && ry + ARROW_CELL <= proj.getHeight()) {
                            arrowFrames[row][c] = toArgb(
                                    proj.getSubimage(cx, ry, ARROW_CELL, ARROW_CELL));
                        }
                    }
                }
            }
        } catch (IOException e) {
            arrowFrames = null;
        }
    }

    /* Normalise any sub-image to a straight INT_ARGB raster (same trick the other
       sheet loaders rely on for clean nearest-neighbour scaling). */
    private static BufferedImage toArgb(BufferedImage src) {
        if (src.getType() == BufferedImage.TYPE_INT_ARGB) {
            return src;
        }
        BufferedImage out = new BufferedImage(
                src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.drawImage(src, 0, 0, null);
        g.dispose();
        return out;
    }

    /*
     * Arm the enemy system and (re)start its gradual spawn schedule. Called exactly
     * once from swapToLevelTwo(), so Level 1 is untouched and slimes only ever exist
     * from Level 2 onward.
     */
    private void initAcidSlimes() {
        ensureSlimeAssetsBuilt();
        if (slimeAssetsFailed) {
            return;
        }
        slimesActive = true;
        acidSlimes.clear();
        slimeProjectiles.clear();
        slimePlanIndex = 0;
        lastSlimeStepMs = worldClockMs;
        // First slime shortly after Level 2 begins, then a gradual one-per-interval ramp
        // (up to SLIME_MAX_ALIVE), with respawns released as slimes are defeated.
        nextSlimeSpawnMs = worldClockMs + SLIME_FIRST_SPAWN_DELAY_MS;
        // Reset the automatic player-attack state for the new level.
        playerNextAttackMs = 0;
        playerStrikeActive = false;
        playerArrows.clear();
    }

    /*
     * Slice the EXISTING ghost-sheet.png ONCE into ghostFrames[state][dir][frame],
     * using the same 32x32 grid layout as the Acid Slime sheet (idle/walk/attack/
     * death rows, each with down/left/right/up direction rows of GHOST_COLS frames,
     * matching ghost-sheet.json). On any load failure the system disables itself
     * (ghostAssetsFailed) so the game keeps running without the enemy.
     */
    private void ensureGhostAssetsBuilt() {
        if (ghostAssetsBuilt) {
            return;
        }
        ghostAssetsBuilt = true;
        BufferedImage ghost;
        try {
            ghost = ImageIO.read(new File(GHOST_SHEET_FILE));
        } catch (IOException e) {
            ghost = null;
        }
        if (ghost == null) {
            ghostAssetsFailed = true;
            return;
        }
        ghostFrames = new BufferedImage[4][][];
        for (int state = 0; state < 4; state++) {
            ghostFrames[state] = new BufferedImage[4][];
            for (int dir = 0; dir < 4; dir++) {
                int row = GHOST_STATE_BASE_ROW[state] + dir;
                int y = row * GHOST_CELL;
                ghostFrames[state][dir] = new BufferedImage[GHOST_COLS];
                for (int c = 0; c < GHOST_COLS; c++) {
                    int x = c * GHOST_CELL;
                    if (x + GHOST_CELL <= ghost.getWidth()
                            && y + GHOST_CELL <= ghost.getHeight()) {
                        ghostFrames[state][dir][c] =
                                toArgb(ghost.getSubimage(x, y, GHOST_CELL, GHOST_CELL));
                    }
                }
            }
        }
    }

    /*
     * Arm the Pollution Ghost system and start its gradual spawn schedule. Called
     * exactly once from swapToLevelThree(), so ghosts only ever exist from Level 3
     * onward (the Acid Slimes armed in Level 2 remain active and untouched).
     */
    private void initPollutionGhosts() {
        ensureGhostAssetsBuilt();
        if (ghostAssetsFailed) {
            return;
        }
        ghostsActive = true;
        pollutionGhosts.clear();
        lastGhostStepMs = worldClockMs;
        // First ghost a couple seconds after Level 3 begins, then one per interval up
        // to GHOST_MAX_ALIVE, with respawns released as ghosts are defeated.
        nextGhostSpawnMs = worldClockMs + GHOST_FIRST_SPAWN_DELAY_MS;
    }

    /*
     * Continuous, gradual spawning with a HARD cap of GHOST_MAX_ALIVE (4) living at
     * once. At most one ghost is released per GHOST_SPAWN_INTERVAL_MS, and every
     * ghost — initial or replacement — emerges from the SAME fixed world location the
     * Acid Slimes use (SLIME_SPAWN_X/Y = 400,260).
     */
    private void stepGhostSpawns() {
        if (pollutionGhosts.size() >= GHOST_MAX_ALIVE) {
            return;                       // at the cap: hold; a defeat frees a slot
        }
        if (worldClockMs < nextGhostSpawnMs) {
            return;                       // not time yet
        }
        nextGhostSpawnMs = worldClockMs + GHOST_SPAWN_INTERVAL_MS;
        pollutionGhosts.add(new PollutionGhost(SLIME_SPAWN_X, SLIME_SPAWN_Y));
    }

    /*
     * Advances and renders the whole Pollution Ghost system through the CURRENT world
     * transform (so it is automatically camera-/world-correct). `enabled` gates the
     * simulation during level transitions / game-over but never the drawing, so the
     * ghosts stay visible (frozen) rather than blinking out.
     */
    private void updateAndDrawPollutionGhosts(Graphics2D g2, Sprite player, boolean enabled) {
        if (!ghostsActive || ghostAssetsFailed || ghostFrames == null) {
            return;
        }
        long dtMs = worldClockMs - lastGhostStepMs;
        if (dtMs < 0) {
            dtMs = 0;
        }
        if (dtMs > 60) {
            dtMs = 60;
        }
        lastGhostStepMs = worldClockMs;
        double dt = dtMs / 1000.0;

        if (enabled) {
            stepGhostSpawns();
            double px = player != null ? player.getX() : 0;
            double py = player != null ? player.getY() : 0;
            boolean playerAlive = player != null && !healthModel.isGameOver();
            for (PollutionGhost gh : pollutionGhosts) {
                gh.step(dt, px, py, playerAlive);
            }
            // Cull ghosts whose death animation has finished.
            pollutionGhosts.removeIf(gh -> gh.dead && gh.deathDone());
        }

        for (PollutionGhost gh : pollutionGhosts) {
            gh.draw(g2);
        }
    }

    /*
     * Advances and renders the whole acid-slime system through the CURRENT world
     * transform (so it is automatically camera-/world-correct). `enabled` gates the
     * simulation during level transitions / game-over but never the drawing, so the
     * slimes stay visible (frozen) rather than blinking out.
     */
    private void updateAndDrawAcidSlimes(Graphics2D g2, Sprite player, boolean enabled) {
        if (!slimesActive || slimeAssetsFailed || slimeFrames == null) {
            return;
        }
        // Frame-rate-independent step, keyed to the shared world clock, clamped so a
        // long stall can never make an entity teleport through the player.
        long dtMs = worldClockMs - lastSlimeStepMs;
        if (dtMs < 0) {
            dtMs = 0;
        }
        if (dtMs > 60) {
            dtMs = 60;
        }
        lastSlimeStepMs = worldClockMs;
        double dt = dtMs / 1000.0;

        if (enabled) {
            stepSlimeSpawns();
            double px = player != null ? player.getX() : 0;
            double py = player != null ? player.getY() : 0;
            boolean playerAlive = player != null && !healthModel.isGameOver();
            for (AcidSlime s : acidSlimes) {
                s.step(dt, px, py, playerAlive);
            }
            // Automatic player attack: fire a travelling ARROW at the nearest slime.
            stepPlayerAutoAttack(player, playerAlive);
            for (SlimeProjectile p : slimeProjectiles) {
                p.step(dt, px, py);
            }
            // Advance the player's arrows (movement, range cap, collision + damage).
            for (PlayerArrow a : playerArrows) {
                a.step(dt);
            }
            // Cull dead slimes (finished death anim) and spent projectiles / arrows.
            acidSlimes.removeIf(s -> s.dead && s.deathDone());
            slimeProjectiles.removeIf(p -> p.spent);
            playerArrows.removeIf(a -> a.spent);
        }

        // Draw ground-layer slimes, then airborne projectiles above them, then the
        // transient arrow-impact flash on top (still inside the world transform).
        for (AcidSlime s : acidSlimes) {
            s.draw(g2);
        }
        for (SlimeProjectile p : slimeProjectiles) {
            p.draw(g2);
        }
        for (PlayerArrow a : playerArrows) {
            a.draw(g2);
        }
        drawPlayerStrike(g2);
    }

    /*
     * The automatic player ARROW attack. No key press is required: every
     * PLAYER_AUTO_COOLDOWN_MS the closest living Acid Slime within the (reduced)
     * PLAYER_AUTO_RANGE of the player is FIRED AT with a visible travelling arrow
     * aimed at that slime's torso. The arrow is NOT an instant hit — it moves through
     * the world and only damages a slime on collision (see PlayerArrow.step). It only
     * runs while the slime system is enabled (gated by the caller) and the player is
     * alive; it targets strictly the nearest in-range slime and releases AT MOST ONE
     * arrow per cooldown, so it never fires continuously. If nothing is in range, no
     * arrow is produced.
     */
    private void stepPlayerAutoAttack(Sprite player, boolean playerAlive) {
        if (player == null || !playerAlive) {
            return;
        }
        // Respect the cooldown so this never fires every frame (one arrow / cooldown).
        if (worldClockMs < playerNextAttackMs) {
            return;
        }
        double px = player.getX();
        double py = player.getY();
        // Target the NEAREST in-range enemy — an Acid Slime OR a Pollution Ghost. The
        // chosen target's torso point (aimX/aimY) is tracked alongside the distance so
        // the arrow is aimed correctly for the differing anchor conventions (a slime's
        // feet anchor sits below its torso; a ghost's (x,y) IS its body centre).
        int bestSlime = -1;
        int bestGhost = -1;
        double bestD2 = PLAYER_AUTO_RANGE * PLAYER_AUTO_RANGE;
        double aimX = 0;
        double aimY = 0;
        for (int i = 0; i < acidSlimes.size(); i++) {
            AcidSlime s = acidSlimes.get(i);
            if (!s.isAlive()) {
                continue;                 // skip slime already dying / dead
            }
            double dx = s.x - px;
            double dy = s.y - py;
            double d2 = dx * dx + dy * dy;
            if (d2 <= bestD2) {
                bestD2 = d2;
                bestSlime = i;
                bestGhost = -1;
                aimX = s.x;
                aimY = s.y - 16.0;        // slime torso (feet anchor is y)
            }
        }
        for (int i = 0; i < pollutionGhosts.size(); i++) {
            PollutionGhost gh = pollutionGhosts.get(i);
            if (!gh.isAlive()) {
                continue;                 // skip ghost already dying / dead
            }
            double dx = gh.x - px;
            double dy = gh.y - py;
            double d2 = dx * dx + dy * dy;
            if (d2 <= bestD2) {
                bestD2 = d2;
                bestGhost = i;
                bestSlime = -1;
                aimX = gh.x;
                aimY = gh.y;              // ghost (x,y) is already its body centre
            }
        }
        if (bestSlime < 0 && bestGhost < 0) {
            return;                       // nothing in range -> do not shoot
        }
        // Cooldown armed only on an actual shot, so an out-of-range frame cannot waste it.
        playerNextAttackMs = worldClockMs + PLAYER_AUTO_COOLDOWN_MS;
        double dx = aimX - px;
        double dy = aimY - (py - 22.0);
        double len = Math.hypot(dx, dy);
        if (len < 0.0001) {
            len = 1;
        }
        // Spawn the arrow at the player's torso and give it a unit direction * speed.
        playerArrows.add(new PlayerArrow(
                px, py - 22.0, dx / len, dy / len));
    }

    /*
     * Draws the transient arrow-IMPACT flash: a short spark line plus an expanding
     * bright burst at the point where an arrow struck a slime, fading out over
     * PLAYER_STRIKE_DUR_MS. Purely visual feedback so the player can tell when an arrow
     * lands. Lives inside the world transform.
     */
    private void drawPlayerStrike(Graphics2D g2) {
        if (!playerStrikeActive) {
            return;
        }
        long elapsed = worldClockMs - playerStrikeStartMs;
        if (elapsed < 0 || elapsed > PLAYER_STRIKE_DUR_MS) {
            playerStrikeActive = false;
            return;
        }
        float a = 1.0f - (float) (elapsed / PLAYER_STRIKE_DUR_MS);   // fade 1 -> 0
        Graphics2D gg = (Graphics2D) g2.create();
        gg.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                RenderingHints.VALUE_ANTIALIAS_ON);
        // Slash line from player toward the strike point.
        gg.setColor(new Color(170, 255, 150, (int) (a * 200)));
        gg.setStroke(new java.awt.BasicStroke(2.0f,
                java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND));
        gg.draw(new java.awt.geom.Line2D.Double(
                playerStrikeSrcX, playerStrikeSrcY, playerStrikeX, playerStrikeY));
        // Expanding burst rings at the impact point.
        double grow = (1.0f - a) * 26.0;
        gg.setColor(new Color(120, 255, 70, (int) (a * 230)));
        gg.drawOval((int) Math.round(playerStrikeX - 8 - grow / 2),
                (int) Math.round(playerStrikeY - 8 - grow / 2),
                (int) Math.round(16 + grow), (int) Math.round(16 + grow));
        gg.setColor(new Color(220, 255, 200, (int) (a * 255)));
        gg.fillOval((int) Math.round(playerStrikeX - 4),
                (int) Math.round(playerStrikeY - 4), 8, 8);
        gg.dispose();
    }

    /*
     * Continuous, gradual spawning with a HARD cap of SLIME_MAX_ALIVE (6) living at once.
     * At most one slime is released per SLIME_SPAWN_INTERVAL_MS, so the population ramps
     * up gradually (never all at once) and stops the instant 6 are present. Because the
     * check runs every frame, as soon as the player defeats a slime (it is culled after
     * its death animation, dropping the count to 5) the next interval tick — at most
     * SLIME_SPAWN_INTERVAL_MS later, the required "short delay" — releases a replacement.
     * Each new slime is placed on an OPEN Market-Path (y=260) node along the industrial
     * zone's south frontage — road asphalt, never inside a building or prop — and given a
     * recycling target + a road-only path. Slimes whose death animation has just started
     * still count toward the cap (they are still on-screen), so 6 is never visually
     * exceeded and no duplicate entity is ever produced.
     */
    private void stepSlimeSpawns() {
        if (acidSlimes.size() >= SLIME_MAX_ALIVE) {
            return;                       // at the cap: hold; a defeat frees a slot
        }
        if (worldClockMs < nextSlimeSpawnMs) {
            return;                       // not this interval yet
        }
        nextSlimeSpawnMs = worldClockMs + SLIME_SPAWN_INTERVAL_MS;
        AcidSlime s = buildSlimeFromPlan(slimePlanIndex);
        if (s != null) {
            acidSlimes.add(s);
            slimePlanIndex++;
        }
    }

    /*
     * Builds one slime. EVERY slime — initial spawn or replacement after a defeat —
     * starts from the single FIXED predefined location (SLIME_SPAWN_X, SLIME_SPAWN_Y) on
     * the industrial zone's open Market Path frontage. There is no random or per-spawn
     * varying start; the same coordinates are reused unconditionally. From that fixed
     * node the slime follows the road grid only toward its assigned recycling anchor
     * (a bottle / dumpster), so all existing movement/road-following behaviour is kept.
     */
    private AcidSlime buildSlimeFromPlan(int index) {
        int[][] anchors = recyclingAnchors();
        if (anchors.length == 0) {
            return null;
        }
        int[] anchor = anchors[index % anchors.length];
        // Fixed spawn node for every slime (no alternation, no randomness).
        int startCol = SLIME_SPAWN_COL;
        int startRow = SLIME_SPAWN_ROW;
        int goalCol = nearestGridCol(anchor[0]);
        int goalRow = nearestGridRow(anchor[1]);
        ArrayList<double[]> path =
                buildGridPath(startCol, startRow, goalCol, goalRow);
        double sx = SLIME_SPAWN_X;
        double sy = SLIME_SPAWN_Y;
        return new AcidSlime(sx, sy, path);
    }

    /* Concatenates every dumpster seed and every bottle spot into one target list. */
    private int[][] recyclingAnchors() {
        int[][] out = new int[DUMPSTER_SEEDS.length + BOTTLE_SPOTS.length][];
        int k = 0;
        for (int[] d : DUMPSTER_SEEDS) {
            out[k++] = d;
        }
        for (int[] b : BOTTLE_SPOTS) {
            out[k++] = b;
        }
        return out;
    }

    private int nearestGridCol(int worldX) {
        int best = 0;
        int bestD = Integer.MAX_VALUE;
        for (int i = 0; i < GRID_X.length; i++) {
            int d = Math.abs(GRID_X[i] - worldX);
            if (d < bestD) {
                bestD = d;
                best = i;
            }
        }
        return best;
    }

    private int nearestGridRow(int worldY) {
        int best = 0;
        int bestD = Integer.MAX_VALUE;
        for (int i = 0; i < GRID_Y.length; i++) {
            int d = Math.abs(GRID_Y[i] - worldY);
            if (d < bestD) {
                bestD = d;
                best = i;
            }
        }
        return best;
    }

    /*
     * A Manhattan road-only route between two grid nodes: slide along the starting
     * row to the goal column, then down the goal column to the goal row. Every leg
     * lies on an axis-aligned centreline, so the slime is always on asphalt.
     */
    private ArrayList<double[]> buildGridPath(int c0, int r0, int c1, int r1) {
        ArrayList<double[]> nodes = new ArrayList<>();
        // Column walk along row r0.
        int dc = Integer.compare(c1, c0);
        int cc = c0;
        while (cc != c1) {
            nodes.add(new double[]{GRID_X[cc], GRID_Y[r0]});
            cc += dc;
        }
        // Row walk along column c1.
        int dr = Integer.compare(r1, r0);
        int rr = r0;
        while (rr != r1) {
            nodes.add(new double[]{GRID_X[c1], GRID_Y[rr]});
            rr += dr;
        }
        nodes.add(new double[]{GRID_X[c1], GRID_Y[r1]});   // final waiting node
        return nodes;
    }

    /*
     * Reusable integration seam: instantly defeat every acid slime whose feet are within
     * `radius` of (cx, cy) (bypasses the 2-HP arrow system). Returns true if any slime
     * died. Kept ONLY as a general area-damage helper (e.g. for a future AoE ability);
     * it is NOT used by the player's arrow attack. The live per-frame attack fires a
     * travelling arrow (stepPlayerAutoAttack + PlayerArrow) that damages a slime on
     * collision via takeArrowHit(), requiring SLIME_MAX_HP (2) hits to defeat it.
     */
    public boolean damageSlimesInRadius(double cx, double cy, double radius) {
        boolean hit = false;
        for (AcidSlime s : acidSlimes) {
            if (s.isAlive()) {
                double dx = s.x - cx;
                double dy = s.y - cy;
                if (dx * dx + dy * dy <= radius * radius) {
                    s.beginDeath();
                    hit = true;
                }
            }
        }
        return hit;
    }

    // ==========================================================================
    // A single acid slime (inner class: reads the outer frame arrays & world bounds).
    // ==========================================================================
    private final class AcidSlime {
        double x, y;                       // feet / ground anchor in WORLD coords
        ArrayList<double[]> path;          // remaining road waypoints
        int pathIdx;                       // index of the current target waypoint
        boolean waiting;                   // reached its recycling node -> stop forever
        boolean attacking;                 // attack animation playing
        long attackUntilMs;                // worldClockMs when the attack anim ends
        long lastAttackMs;                 // worldClockMs of the previous shot
        boolean facingPlayerRight;         // last horizontal facing while waiting
        int state;                         // SL_IDLE/SL_WALK/SL_ATTACK/SL_DEATH
        int dir = DIR_DOWN;                // current facing dir index
        long animMs;                       // per-entity animation accumulator
        boolean dead;                      // defeated (hp reached 0) -> death anim plays
        long deathStartMs;
        int hp;                            // arrow hits remaining (starts at SLIME_MAX_HP)
        long hurtUntilMs;                   // worldClockMs the brief hurt-flash lasts until

        AcidSlime(double sx, double sy, ArrayList<double[]> p) {
            this.x = sx;
            this.y = sy;
            this.path = p;
            this.pathIdx = 0;
            this.state = SL_WALK;
            this.facingPlayerRight = true;
            this.lastAttackMs = 0;
            this.hp = SLIME_MAX_HP;
        }

        boolean isAlive() {
            return !dead;
        }

        boolean deathDone() {
            return dead && (worldClockMs - deathStartMs) >= deathDurationMs();
        }

        private long deathDurationMs() {
            return (long) SLIME_COLS * SLIME_STATE_FRAME_MS[SL_DEATH];
        }

        void beginDeath() {
            dead = true;
            state = SL_DEATH;
            deathStartMs = worldClockMs;
            animMs = 0;
        }

        /*
         * Apply ONE arrow hit. The first hit leaves the slime alive but visibly damaged
         * (hp decremented + a short hurt-flash). The second hit (hp reaching 0) defeats it
         * via beginDeath(). A slime already dying/dead ignores the hit. A single arrow is
         * guaranteed to call this at most once per slime (it is consumed on first contact).
         */
        void takeArrowHit() {
            if (dead) {
                return;
            }
            hp--;
            hurtUntilMs = worldClockMs + SLIME_HURT_FLASH_MS;
            if (hp <= 0) {
                beginDeath();             // second successful hit defeats the slime
            }
        }

        boolean hurtFlashing() {
            return !dead && worldClockMs < hurtUntilMs;
        }

        /*
         * Advance one simulation step. `playerAlive` gates the ranged attack.
         *
         * Detection now runs DURING travel, not only from the resting spot: whenever the
         * living player is within ATTACK_RANGE, this slime immediately FREEZES its
         * road-following movement, turns toward the player and fires a slime-ball on the
         * ATTACK_COOLDOWN_MS cadence (no extra first-shot delay — lastAttackMs starts at
         * 0, so the first shot the instant the player comes in range is allowed). As soon
         * as the player leaves ATTACK_RANGE the slime resumes its original route toward
         * its designated position; once it arrives (`waiting`) it stays there and keeps
         * monitoring, so it stops and attacks again the moment the player re-enters range.
         */
        void step(double dt, double px, double py, boolean playerAlive) {
            animMs += (long) (dt * 1000.0);
            if (dead) {
                return;     // only the death animation runs (via frame index clamp)
            }

            // Same world-coordinate distance test used by the player's arrow range so the
            // 120% ATTACK_RANGE difference is exact.
            double dx = px - x;
            double dy = py - y;
            double d2 = dx * dx + dy * dy;
            boolean inRange = playerAlive && d2 <= ATTACK_RANGE * ATTACK_RANGE;

            // Let a finished wind-up animation clear its visual attacking flag.
            if (attacking && worldClockMs >= attackUntilMs) {
                attacking = false;
            }

            if (inRange) {
                // Stop moving (NO followPath call -> road-following is paused), keep
                // turning toward the player and attack from the current location.
                facePlayer(px, py);
                if (!attacking) {
                    state = SL_IDLE;
                    if (worldClockMs - lastAttackMs >= ATTACK_COOLDOWN_MS) {
                        fireAt(px, py);   // sets state = SL_ATTACK and starts the wind-up
                    }
                }
            } else {
                // Player is out of range: resume the original route (or rest idle once done).
                if (!waiting) {
                    followPath(dt);
                } else {
                    state = SL_IDLE;
                }
            }
        }

        /* Point the slime's body/face at the player's torso without firing. */
        private void facePlayer(double px, double py) {
            double bodyH = SLIME_PIVOT_Y * SLIME_SCALE;
            double dx = px - x;
            double dy = py - (y - bodyH * 0.5);   // aim at the player's torso
            facingPlayerRight = dx >= 0;
            dir = Math.abs(dx) >= Math.abs(dy)
                    ? (dx >= 0 ? DIR_RIGHT : DIR_LEFT)
                    : (dy >= 0 ? DIR_DOWN : DIR_UP);
        }

        private void followPath(double dt) {
            if (path == null || pathIdx >= path.size()) {
                waiting = true;
                state = SL_IDLE;
                return;
            }
            double[] wp = path.get(pathIdx);
            double dx = wp[0] - x;
            double dy = wp[1] - y;
            double dist = Math.hypot(dx, dy);
            final double ARRIVE = 6.0;
            if (dist <= ARRIVE) {
                pathIdx++;
                if (pathIdx >= path.size()) {
                    waiting = true;
                    state = SL_IDLE;
                }
                return;
            }
            double stepLen = SLIME_SPEED * dt;
            double nx = dx / dist;
            double ny = dy / dist;
            x += nx * stepLen;
            y += ny * stepLen;
            // Facing follows the dominant travel axis.
            if (Math.abs(dx) >= Math.abs(dy)) {
                dir = dx >= 0 ? DIR_RIGHT : DIR_LEFT;
            } else {
                dir = dy >= 0 ? DIR_DOWN : DIR_UP;
            }
            state = SL_WALK;
        }

        /* Trigger the wind-up animation and launch a slime-ball at the player. */
        private void fireAt(double px, double py) {
            attacking = true;
            lastAttackMs = worldClockMs;
            attackUntilMs = worldClockMs
                    + (long) (SLIME_STATE_FRAME_MS[SL_ATTACK] * 2.0);
            state = SL_ATTACK;
            // Muzzle / aim height now scale with the (smaller) displayed slime so the
            // ball still leaves the top of its body: pivot Y (28) * SLIME_SCALE ~= 25.
            double bodyH = SLIME_PIVOT_Y * SLIME_SCALE;
            double dx = px - x;
            double dy = py - (y - bodyH * 0.5);   // aim at the player's torso
            facingPlayerRight = dx >= 0;
            dir = Math.abs(dx) >= Math.abs(dy)
                    ? (dx >= 0 ? DIR_RIGHT : DIR_LEFT)
                    : (dy >= 0 ? DIR_DOWN : DIR_UP);
            double len = Math.hypot(dx, dy);
            if (len < 0.0001) {
                len = 1;
            }
            double vx = dx / len;
            double vy = dy / len;
            // Spawn at the slime's upper-centre so the ball leaves its body.
            slimeProjectiles.add(new SlimeProjectile(
                    x, y - bodyH * 0.8, vx, vy));
        }

        /* Current animation frame for the active (state, dir) row. */
        private int currentFrame() {
            int dur = SLIME_STATE_FRAME_MS[state];
            int n = SLIME_COLS;
            if (state == SL_DEATH) {
                int idx = (int) (animMs / dur);
                return Math.min(idx, n - 1);   // hold the last death frame
            }
            return (int) ((animMs / dur) % n);
        }

        void draw(Graphics2D g2) {
            BufferedImage[][] byDir = slimeFrames[state];
            if (byDir == null) {
                return;
            }
            BufferedImage[] seq = byDir[dir];
            if (seq == null) {
                return;
            }
            BufferedImage img = seq[currentFrame()];
            if (img == null) {
                return;
            }
            int w = Math.round(SLIME_CELL * (float) SLIME_SCALE);
            int h = Math.round(SLIME_CELL * (float) SLIME_SCALE);
            // Feet-anchored: the pivot (16,28) native maps to the slime's ground point.
            double drawX = x - SLIME_PIVOT_X * SLIME_SCALE;
            double drawY = y - SLIME_PIVOT_Y * SLIME_SCALE;
            Graphics2D gg = (Graphics2D) g2.create();
            gg.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                    RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            gg.drawImage(img, (int) Math.round(drawX), (int) Math.round(drawY),
                    w, h, null);
            // Visible damage indication: while a slime is alive but has already taken an
            // arrow (hp < SLIME_MAX_HP) show small red "hits-left" pips above its head, and
            // for a short moment after each hit tint the SLIME'S OWN PIXELS white.
            //
            // The tint is composited into a scratch copy of the sprite with SRC_ATOP, so it
            // only paints where the sprite already has opaque pixels. This means the flash is
            // masked to the slime's exact silhouette: no square, rectangle or background
            // overlay ever appears around it, and the sprite's transparency, pixel-art shape
            // and animation are preserved. Its strength ramps from full to zero across the
            // flash window so the body smoothly returns to its original colour.
            if (!dead) {
                if (hurtFlashing()) {
                    final double remain =
                            (double) (hurtUntilMs - worldClockMs) / SLIME_HURT_FLASH_MS;
                    final float a = (float) Math.max(0.0, Math.min(1.0, remain));
                    final BufferedImage tinted =
                            new BufferedImage(img.getWidth(), img.getHeight(),
                                    BufferedImage.TYPE_INT_ARGB);
                    final Graphics2D tg = tinted.createGraphics();
                    tg.drawImage(img, 0, 0, null);
                    tg.setComposite(AlphaComposite.getInstance(
                            AlphaComposite.SRC_ATOP, a));
                    tg.setColor(new Color(255, 255, 255));
                    tg.fillRect(0, 0, img.getWidth(), img.getHeight());
                    tg.dispose();
                    gg.drawImage(tinted, (int) Math.round(drawX),
                            (int) Math.round(drawY), w, h, null);
                }
                if (hp < SLIME_MAX_HP) {
                    drawHpPips(gg, drawX, drawY, w);
                }
            }
            gg.dispose();
        }

        // Draws (SLIME_MAX_HP - hp) small red pips above the slime so the player can see
        // it has been damaged. One pip = one arrow already absorbed.
        private void drawHpPips(Graphics2D gg, double drawX, double drawY, int w) {
            int taken = SLIME_MAX_HP - hp;
            final int pip = 3;
            final int gap = 2;
            int totalW = taken * pip + (taken - 1) * gap;
            int sx = (int) Math.round(drawX + (w - totalW) / 2.0);
            int sy = (int) Math.round(drawY - 6);
            for (int i = 0; i < taken; i++) {
                gg.setColor(new Color(220, 40, 40));
                gg.fillRect(sx + i * (pip + gap), sy, pip, pip);
                gg.setColor(new Color(120, 16, 16));
                gg.drawRect(sx + i * (pip + gap), sy, pip, pip);
            }
        }
    }

    // ==========================================================================
    // PollutionGhost (Level 3): a FLYING MELEE chaser built from the EXISTING
    // ghost-sheet.png artwork. Unlike the road-following Acid Slime, the ghost ignores
    // all terrain: every step it floats DIRECTLY toward the player along the straight
    // line to the player at GHOST_SPEED (~32 px/s). On contact (ghost-centre within
    // GHOST_CONTACT_RADIUS of the player) it deals ONE HEART of damage via the existing
    // HealthModel.tryDamage sink, sharing the same i-frames/invulnerability as the slime
    // balls (the screen only flashes when damage is actually registered). It has
    // GHOST_MAX_HP (1) HP, so a single player arrow defeats it (see PlayerArrow.step),
    // and it plays the sheet's death animation before being culled. (x,y) is the ghost's
    // body CENTRE in WORLD coords; rendering is centre-anchored and nearest-neighbour.
    // ==========================================================================
    private final class PollutionGhost {
        double x, y;                       // body centre in WORLD coords
        int state;                         // G_IDLE/G_WALK/G_ATTACK/G_DEATH
        int dir = DIR_DOWN;                // current facing dir index
        long animMs;                       // per-entity animation accumulator
        boolean dead;                      // defeated (hp reached 0) -> death anim plays
        long deathStartMs;
        int hp;                            // arrow hits remaining (starts at GHOST_MAX_HP)
        long hurtUntilMs;                  // worldClockMs the brief hurt-flash lasts until

        PollutionGhost(double sx, double sy) {
            this.x = sx;
            this.y = sy;
            this.state = G_WALK;
            this.hp = GHOST_MAX_HP;
        }

        boolean isAlive() {
            return !dead;
        }

        boolean deathDone() {
            return dead && (worldClockMs - deathStartMs) >= deathDurationMs();
        }

        private long deathDurationMs() {
            return (long) GHOST_COLS * GHOST_STATE_FRAME_MS[G_DEATH];
        }

        void beginDeath() {
            dead = true;
            state = G_DEATH;
            deathStartMs = worldClockMs;
            animMs = 0;
        }

        /* Apply ONE arrow hit. A ghost has only GHOST_MAX_HP (1) HP, so a single hit
           immediately defeats it via beginDeath(); an already dying/dead ghost ignores it. */
        void takeArrowHit() {
            if (dead) {
                return;
            }
            hp--;
            hurtUntilMs = worldClockMs + GHOST_HURT_FLASH_MS;
            if (hp <= 0) {
                beginDeath();
            }
        }

        boolean hurtFlashing() {
            return !dead && worldClockMs < hurtUntilMs;
        }

        /*
         * Advance one simulation step: float straight toward the player through ALL
         * terrain (no pathfinding, no collision). Face the player; once within
         * GHOST_CONTACT_RADIUS deal one heart of contact damage (i-frame aware) and
         * hold the attack pose briefly. The body centre tracks the player's torso so the
         * sprite overlaps the player like a flying melee hit.
         */
        void step(double dt, double px, double py, boolean playerAlive) {
            animMs += (long) (dt * 1000.0);
            if (dead) {
                return;     // only the death animation runs (via frame index clamp)
            }
            if (!playerAlive) {
                state = G_IDLE;
                return;
            }
            // Aim at the player's torso (a touch above the feet anchor) so the body meets.
            double tx = px;
            double ty = py - 14.0;
            double dx = tx - x;
            double dy = ty - y;
            double dist = Math.hypot(dx, dy);
            final double CONTACT = GHOST_CONTACT_RADIUS;
            if (dist <= CONTACT) {
                // In contact range: stop closing and deal contact damage (i-frame aware).
                state = G_ATTACK;
                faceDir(dx, dy);
                if (!healthModel.isGameOver()) {
                    // Eco-Shield: absorb this single hit instead of taking damage. The
                    // damage sink is untouched when no shield is active, so normal ghost
                    // contact behaviour is preserved exactly.
                    if (!tryAbsorbHit()) {
                        if (healthModel.tryDamage(HealthModel.HP_PER_HEART)) {
                            triggerDamageFlash();
                        }
                    }
                }
                return;
            }
            double stepLen = GHOST_SPEED * dt;
            double nx = dx / dist;
            double ny = dy / dist;
            x += nx * stepLen;
            y += ny * stepLen;
            faceDir(dx, dy);
            state = G_WALK;
        }

        /* Choose the facing dir index from the dominant travel axis (down/left/right/up). */
        private void faceDir(double dx, double dy) {
            if (Math.abs(dx) >= Math.abs(dy)) {
                dir = dx >= 0 ? DIR_RIGHT : DIR_LEFT;
            } else {
                dir = dy >= 0 ? DIR_DOWN : DIR_UP;
            }
        }

        /* Current animation frame for the active (state, dir) row. */
        private int currentFrame() {
            int dur = GHOST_STATE_FRAME_MS[state];
            int n = GHOST_COLS;
            if (state == G_DEATH) {
                int idx = (int) (animMs / dur);
                return Math.min(idx, n - 1);   // hold the last death frame
            }
            return (int) ((animMs / dur) % n);
        }

        void draw(Graphics2D g2) {
            BufferedImage[][] byDir = ghostFrames[state];
            if (byDir == null) {
                return;
            }
            BufferedImage[] seq = byDir[dir];
            if (seq == null) {
                return;
            }
            BufferedImage img = seq[currentFrame()];
            if (img == null) {
                return;
            }
            int w = Math.round(GHOST_CELL * (float) GHOST_SCALE);
            int h = Math.round(GHOST_CELL * (float) GHOST_SCALE);
            // Centre-anchored: the pivot (16,16) native maps to the ghost's body centre.
            double drawX = x - GHOST_PIVOT_X * GHOST_SCALE;
            double drawY = y - GHOST_PIVOT_Y * GHOST_SCALE;
            Graphics2D gg = (Graphics2D) g2.create();
            gg.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                    RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            gg.drawImage(img, (int) Math.round(drawX), (int) Math.round(drawY),
                    w, h, null);
            if (!dead && hurtFlashing()) {
                gg.setColor(new Color(255, 255, 255, 150));
                gg.fillRect((int) Math.round(drawX), (int) Math.round(drawY), w, h);
            }
            gg.dispose();
        }
    }

    // ==========================================================================
    // The player's ARROW projectile (added): a real travelling projectile fired by the
    // automatic player attack toward the nearest in-range Acid Slime. It MOVES through the
    // world each frame (using the same world-coordinate system / camera transform as every
    // other entity), so damage is NOT applied at fire time. It registers damage ONLY when
    // it actually collides with a slime (see collision check below), and a single arrow can
    // damage at most ONE slime exactly once (the arrow is spent the instant it connects, so
    // it can never pierce through and multi-hit, and the same arrow can never hit twice).
    // The arrow is also HARD-CAPPED to the player's firing range: the maximum distance it
    // may travel from its launch point is PLAYER_AUTO_RANGE. Once it has flown that far it
    // expires even on a miss, so an arrow can never leave the player's range. Rendered from
    // the EXISTING projectile.png sprite sheet: the flight animation frame is selected by the
    // arrow's travel direction (8 rows, per projectile.json) and looped at ARROW_FPS while the
    // arrow moves, preserving the original pixel-art. If the sheet failed to load it falls
    // back to the procedural arrow so the game still runs.
    // ==========================================================================
    private final class PlayerArrow {
        double x, y;            // current world position of the arrow tip
        final double vx, vy;    // velocity (unit dir * ARROW_SPEED), per second
        final double originX, originY;   // launch point -> used for the range cap
        boolean spent;          // remove when it hits a slime or reaches max range
        final long spawnMs;     // world clock at launch -> drives the flight animation

        PlayerArrow(double sx, double sy, double dirx, double diry) {
            this.x = sx;
            this.y = sy;
            this.originX = sx;
            this.originY = sy;
            this.vx = dirx * ARROW_SPEED;
            this.vy = diry * ARROW_SPEED;
            this.spawnMs = worldClockMs;
        }

        void step(double dt) {
            if (spent) {
                return;
            }
            // Advance along the straight-line aim path.
            double nx = x + vx * dt;
            double ny = y + vy * dt;
            // Hard range cap: never let the arrow travel beyond PLAYER_AUTO_RANGE from
            // where it was fired (so even a miss dies at the range edge, never outside).
            double ox = nx - originX;
            double oy = ny - originY;
            if (ox * ox + oy * oy >= PLAYER_AUTO_RANGE * PLAYER_AUTO_RANGE) {
                spent = true;
                return;
            }
            x = nx;
            y = ny;
            // Collision: damage the FIRST alive enemy (Acid Slime OR Pollution Ghost) whose
            // body is within ARROW_HIT_RADIUS. The arrow is spent on the first hit, so a
            // single arrow can only ever defeat one enemy, exactly once.
            for (AcidSlime s : acidSlimes) {
                if (!s.isAlive()) {
                    continue;
                }
                double bodyX = s.x;
                double bodyY = s.y - 16.0;        // torso centre of the (smaller) slime
                double dx = x - bodyX;
                double dy = y - bodyY;
                if (dx * dx + dy * dy <= ARROW_HIT_RADIUS * ARROW_HIT_RADIUS) {
                    s.takeArrowHit();             // one damage instance, then consumed
                    raiseArrowImpact();
                    spent = true;
                    return;
                }
            }
            for (PollutionGhost gh : pollutionGhosts) {
                if (!gh.isAlive()) {
                    continue;
                }
                double dx = x - gh.x;             // ghost (x,y) is its body centre
                double dy = y - gh.y;
                if (dx * dx + dy * dy <= ARROW_HIT_RADIUS * ARROW_HIT_RADIUS) {
                    gh.takeArrowHit();            // one arrow defeats a 1-HP ghost
                    raiseArrowImpact();
                    spent = true;
                    return;
                }
            }
        }

        /* Raise the brief arrow-impact flash at the contact point. */
        private void raiseArrowImpact() {
            playerStrikeActive = true;
            playerStrikeStartMs = worldClockMs;
            playerStrikeX = x;
            playerStrikeY = y;
            playerStrikeSrcX = x - vx * 0.03;
            playerStrikeSrcY = y - vy * 0.03;
        }

        void draw(Graphics2D g2) {
            // Prefer the existing projectile.png flight animation; fall back to the
            // procedural arrow only if the sheet could not be loaded.
            BufferedImage frame = currentFlightFrame();
            if (frame != null) {
                int w = Math.round(ARROW_CELL * (float) ARROW_SCALE);
                int h = Math.round(ARROW_CELL * (float) ARROW_SCALE);
                // The sprite's pivot is its centre (16,16): anchor the arrow tip there.
                double drawX = x - ARROW_PIVOT * ARROW_SCALE;
                double drawY = y - ARROW_PIVOT * ARROW_SCALE;
                Graphics2D gg = (Graphics2D) g2.create();
                gg.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                        RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
                gg.drawImage(frame, (int) Math.round(drawX), (int) Math.round(drawY),
                        w, h, null);
                gg.dispose();
                return;
            }
            drawProcedural(g2);
        }

        /*
         * Selects the projectile.png flight frame for this arrow: the row is the 8-way
         * travel direction derived from the velocity angle (matching projectile.json's
         * flight.rows order: right=0, down_right=1, down=2, down_left=3, left=4,
         * up_left=5, up=6, up_right=7), and the column advances over time at ARROW_FPS
         * so the loop plays while the arrow flies. Returns null if art is unavailable.
         */
        private BufferedImage currentFlightFrame() {
            if (arrowFrames == null) {
                return null;
            }
            double deg = Math.toDegrees(Math.atan2(vy, vx));
            if (deg < 0) {
                deg += 360.0;
            }
            int row = ((int) Math.round(deg / 45.0)) % ARROW_DIR_ROWS;
            BufferedImage[] seq = arrowFrames[row];
            if (seq == null) {
                return null;
            }
            long frameMs = Math.max(1L, 1000L / ARROW_FPS);
            int col = (int) (((worldClockMs - spawnMs) / frameMs) % ARROW_FRAMES);
            if (col < 0) {
                col = 0;
            }
            return seq[col];
        }

        // Procedural arrow (shaft + head + fletching) — the original renderer, kept as a
        // fallback so the projectile still shows if projectile.png cannot be loaded.
        private void drawProcedural(Graphics2D g2) {
            double ang = Math.atan2(vy, vx);
            double len = 12.0;          // shaft length (world px)
            double bx = x - Math.cos(ang) * len;   // nock (back) end
            double by = y - Math.sin(ang) * len;
            Graphics2D gg = (Graphics2D) g2.create();
            gg.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            // Shaft.
            gg.setColor(new Color(120, 80, 40));
            gg.setStroke(new java.awt.BasicStroke(2.0f,
                    java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND));
            gg.draw(new java.awt.geom.Line2D.Double(bx, by, x, y));
            // Metal head (tip).
            gg.setColor(new Color(225, 225, 235));
            gg.fill(arrowHead(x, y, ang, 5.5));
            // Fletching (two short feathers at the nock).
            gg.setColor(new Color(230, 60, 60));
            double fx = Math.cos(ang);
            double fy = Math.sin(ang);
            double px = -fy;            // perpendicular
            double py = fx;
            gg.draw(new java.awt.geom.Line2D.Double(
                    bx, by, bx + px * 3.0 - fx * 2.0, by + py * 3.0 - fy * 2.0));
            gg.draw(new java.awt.geom.Line2D.Double(
                    bx, by, bx - px * 3.0 - fx * 2.0, by - py * 3.0 - fy * 2.0));
            gg.dispose();
        }

        // A small triangle at the tip pointing along `ang`.
        private java.awt.geom.Path2D.Double arrowHead(
                double tx, double ty, double ang, double size) {
            double px = -Math.sin(ang);
            double py = Math.cos(ang);
            double bx = tx - Math.cos(ang) * size;
            double by = ty - Math.sin(ang) * size;
            java.awt.geom.Path2D.Double p = new java.awt.geom.Path2D.Double();
            p.moveTo(tx, ty);
            p.lineTo(bx + px * size * 0.6, by + py * size * 0.6);
            p.lineTo(bx - px * size * 0.6, by - py * size * 0.6);
            p.closePath();
            return p;
        }
    }

    // ==========================================================================
    // A slime-ball projectile: a small, bright toxic-GREEN blob of liquid slime drawn
    // procedurally every frame (NOT the old 8-directional arrow sheet). It wobbles and
    // jiggles as it flies so it reads as wet slime rather than a rigid bullet, splats
    // into a green burst on impact, damages the player once through the existing
    // HealthModel, and is removed when it leaves the world. Speed, collision, damage and
    // the enemy attack cooldown are unchanged; only the visual is replaced. Rendered
    // inside the SAME world transform, so it stays camera-correct.
    // ==========================================================================
    // ---- Screen-space red DAMAGE FLASH (player took a real hit) ----------------
    // When a slime-ball (or any enemy attack routed through HealthModel) ACTUALLY
    // registers damage, the whole visible game screen briefly washes with a transparent
    // red overlay that then smoothly fades back to normal. The state is held on the
    // panel and drawn in pure screen space, fixed to the window (never moves with the
    // camera) and on top of the game world. It is triggered ONLY on a confirmed damage
    // event (tryDamage == true), so a near-miss never flashes it, and it does not touch
    // the i-frame / health / heart-HUD systems.
    private static final long DAMAGE_FLASH_HOLD_MS = 120L;   // near-full-red hold
    private static final long DAMAGE_FLASH_FADE_MS = 280L;   // smooth fade-out tail
    private static final int DAMAGE_FLASH_PEAK_ALPHA = 150;  // 0-255 (map stays visible)
    private boolean damageFlashActive = false;
    private long damageFlashStartMs = 0L;

    /* Arm the red screen flash; safe to call on every repeated hit (it simply restarts). */
    private void triggerDamageFlash() {
        damageFlashActive = true;
        damageFlashStartMs = worldClockMs;
    }

    /*
     * Draw the fading red overlay across the ENTIRE window (pw x ph) in screen space.
     * Full opacity for DAMAGE_FLASH_HOLD_MS, then a linear fade to nothing over
     * DAMAGE_FLASH_FADE_MS, at which point the flash deactivates itself.
     */
    private void drawDamageFlash(Graphics2D g2, int w, int h) {
        if (!damageFlashActive) {
            return;
        }
        long elapsed = worldClockMs - damageFlashStartMs;
        long total = DAMAGE_FLASH_HOLD_MS + DAMAGE_FLASH_FADE_MS;
        if (elapsed >= total) {
            damageFlashActive = false;     // finished; leave the screen untouched
            return;
        }
        float alpha;
        if (elapsed <= DAMAGE_FLASH_HOLD_MS) {
            alpha = 1.0f;
        } else {
            float f = (elapsed - DAMAGE_FLASH_HOLD_MS) / (float) DAMAGE_FLASH_FADE_MS;
            alpha = 1.0f - f;
        }
        int a = Math.round(alpha * DAMAGE_FLASH_PEAK_ALPHA);
        if (a <= 0) {
            damageFlashActive = false;
            return;
        }
        Graphics2D gg = (Graphics2D) g2.create();
        gg.setColor(new Color(255, 0, 0, a));
        gg.fillRect(0, 0, w, h);
        gg.dispose();
    }

    private final class SlimeProjectile {
        double x, y;
        double vx, vy;          // unit direction * PROJ_SPEED baked into per-second
        boolean spent;          // remove from the live list
        boolean impact;         // playing the splat burst
        long impactStartMs;
        double impactX, impactY;
        final double originX, originY;   // launch point -> used for the max-travel cap
        // Stable per-projectile seed so its lumpy silhouette is consistent frame-to-frame
        // (only the wobble phase advances), keeping it from shimmering.
        double seed;

        SlimeProjectile(double sx, double sy, double dirx, double diry) {
            this.x = sx;
            this.y = sy;
            this.originX = sx;
            this.originY = sy;
            this.vx = dirx * PROJ_SPEED;
            this.vy = diry * PROJ_SPEED;
            this.seed = slimeRnd.nextDouble() * (Math.PI * 2.0);
        }

        void step(double dt, double px, double py) {
            if (impact) {
                if (worldClockMs - impactStartMs >= SLIME_SPLAT_MS) {
                    spent = true;
                }
                return;
            }
            x += vx * dt;
            y += vy * dt;
            // Hard travel cap: the ball may NEVER fly farther than the slime's ATTACK_RANGE
            // measured from the point it was fired. Removed (no splat) the moment it
            // reaches that limit on a miss.
            double ox = x - originX;
            double oy = y - originY;
            if (ox * ox + oy * oy >= ATTACK_RANGE * ATTACK_RANGE) {
                spent = true;
                return;
            }
            // Off-world removal (PROJ_CELL margin so it leaves only once fully off map).
            if (x < -PROJ_CELL || y < -PROJ_CELL
                    || x > WORLD_W + PROJ_CELL || y > WORLD_H + PROJ_CELL) {
                spent = true;
                return;
            }
            // Hit the player (feet-based) exactly once; damage via the existing sink.
            if (!healthModel.isGameOver()) {
                double dx = x - px;
                double dy = y - py;
                if (dx * dx + dy * dy <= PROJ_HIT_RADIUS * PROJ_HIT_RADIUS) {
                    // Flash the screen ONLY when damage is actually registered (respects
                    // i-frames; a projectile that lands during invulnerability won't flash).
                    // Eco-Shield: if a shield is active it absorbs exactly this one
                    // hit — no damage and no flash — but the projectile is still
                    // consumed (beginImpact). Without a shield the existing damage
                    // sink runs unchanged, so slime-ball behaviour is preserved.
                    if (!tryAbsorbHit()
                            && healthModel.tryDamage(HealthModel.HP_PER_HIT)) {
                        triggerDamageFlash();
                    }
                    beginImpact();
                }
            }
        }

        private void beginImpact() {
            impact = true;
            impactX = x;
            impactY = y;
            impactStartMs = worldClockMs;
        }

        void draw(Graphics2D g2) {
            Graphics2D gg = (Graphics2D) g2.create();
            gg.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            if (impact) {
                drawSplat(gg);
            } else {
                drawBall(gg);
            }
            gg.dispose();
        }

        // The flying blob: irregular rounded outline, glossy highlight, a bottom drip.
        private void drawBall(Graphics2D gg) {
            double r = SLIME_BALL_R;
            // Wobble phase advances at the flight fps; squash makes it jiggle.
            double phase = (worldClockMs / (double) (1000.0 / SLIME_BALL_FPS))
                    * (Math.PI * 2.0 / 3.0) + seed;
            double squash = 1.0 + 0.14 * Math.sin(phase * 2.0);
            java.awt.geom.Path2D.Double body = blobPath(x, y, r, squash, phase);
            // Dark toxic-green outline for readability against grass/asphalt.
            gg.setColor(new Color(28, 110, 30));
            gg.setStroke(new java.awt.BasicStroke(1.4f));
            gg.draw(body);
            // Bright toxic-green fill.
            gg.setColor(new Color(86, 220, 58));
            gg.fill(body);
            // Inner shade toward the lower edge for volume.
            gg.setColor(new Color(54, 168, 44));
            gg.fillOval((int) Math.round(x - r * 0.6),
                    (int) Math.round(y + r * 0.05),
                    (int) Math.round(r * 1.2), (int) Math.round(r * 0.9));
            // Re-draw the silhouette so the shade stays inside the blob.
            gg.setColor(new Color(86, 220, 58));
            gg.fill(blobPath(x, y - 1.0, r * 0.86, squash, phase));
            // Glossy highlight (top-left).
            gg.setColor(new Color(214, 255, 198));
            gg.fillOval((int) Math.round(x - r * 0.55),
                    (int) Math.round(y - r * 0.6),
                    (int) Math.round(r * 0.5), (int) Math.round(r * 0.42));
            // Drip hanging below, swaying with travel.
            gg.setColor(new Color(70, 198, 48));
            double dripX = x + 0.10 * vx;
            double dripY = y + r * 0.95 + 1.5 * Math.sin(phase * 3.0);
            gg.fillOval((int) Math.round(dripX - r * 0.28),
                    (int) Math.round(dripY - r * 0.28),
                    (int) Math.round(r * 0.56), (int) Math.round(r * 0.7));
        }

        // A short-lived green splat burst on hit (radiating droplets + fading core).
        private void drawSplat(Graphics2D gg) {
            long t = worldClockMs - impactStartMs;
            float f = Math.min(1.0f, t / (float) SLIME_SPLAT_MS);   // 0 -> 1
            float a = 1.0f - f;
            double cx = impactX;
            double cy = impactY;
            // Expanding translucent puddle.
            gg.setColor(new Color(86, 220, 58, (int) (a * 170)));
            double rr = SLIME_BALL_R * (1.0 + f * 2.2);
            gg.fillOval((int) Math.round(cx - rr), (int) Math.round(cy - rr * 0.6),
                    (int) Math.round(rr * 2), (int) Math.round(rr * 1.2));
            // Radiating droplets.
            gg.setColor(new Color(70, 198, 48, (int) (a * 230)));
            for (int i = 0; i < 7; i++) {
                double ang = (i / 7.0) * Math.PI * 2.0 + seed;
                double dist = SLIME_BALL_R * (0.6 + f * 2.6);
                double dxp = cx + Math.cos(ang) * dist;
                double dyp = cy + Math.sin(ang) * dist * 0.8;
                double dr = (1.0f - f) * 3.2 + 1.0;
                gg.fillOval((int) Math.round(dxp - dr), (int) Math.round(dyp - dr),
                        (int) Math.round(dr * 2), (int) Math.round(dr * 2));
            }
            // Bright centre flash at the very start.
            if (f < 0.45f) {
                gg.setColor(new Color(220, 255, 200, (int) ((0.45f - f) / 0.45f * 230)));
                double fr = SLIME_BALL_R * (0.9 + f);
                gg.fillOval((int) Math.round(cx - fr), (int) Math.round(cy - fr),
                        (int) Math.round(fr * 2), (int) Math.round(fr * 2));
            }
        }

        /*
         * Builds the lumpy slime silhouette: a closed path whose radius is modulated by
         * two sine harmonics (irregular blobs) plus a time `phase` so the edge wobbles.
         * `squash` jiggles it vertically so the ball looks like it sloshes as it flies.
         */
        private java.awt.geom.Path2D.Double blobPath(
                double cx, double cy, double r, double squash, double phase) {
            final int STEPS = 28;
            java.awt.geom.Path2D.Double p = new java.awt.geom.Path2D.Double();
            for (int i = 0; i <= STEPS; i++) {
                double th = (i / (double) STEPS) * Math.PI * 2.0;
                // Irregular outline: dominant lobes + a smaller second harmonic.
                double lobe = 1.0
                        + 0.16 * Math.sin(SLIME_BALL_LUMPS * th + phase)
                        + 0.07 * Math.sin((SLIME_BALL_LUMPS * 2 + 1) * th - phase * 1.3);
                double rad = r * lobe;
                double px = cx + Math.cos(th) * rad;
                double py = cy + Math.sin(th) * rad * squash;
                if (i == 0) {
                    p.moveTo(px, py);
                } else {
                    p.lineTo(px, py);
                }
            }
            p.closePath();
            return p;
        }
    }
}
