import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.LongSupplier;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/*
 * GameMechanicsTest
 * -----------------
 * Eleven independent JUnit 5 tests, each exercising a DIFFERENT core game
 * mechanic of The Green Traveller at the LOGIC level. None of these tests
 * assert on Swing rendering / animation output (no pixel checks, no window
 * realisation); they drive the underlying game state and the small amount of
 * framework-agnostic logic that lives in private inner classes / private
 * GamePanel members via reflection, plus the public HealthModel and the
 * package-private ArcherSprite directly.
 *
 * Cooldown / i-frame behaviour is made fully DETERMINISTIC by writing the
 * relevant clock fields (GamePanel.worldClockMs / playerNextAttackMs and the
 * injectable HealthModel nanosecond clock) instead of sleeping in real time.
 *
 * The tests are intentionally independent: each builds its own GamePanel (or
 * collaborator) and mutates only the state that test needs.
 */
class GameMechanicsTest {

    // ---- reflection helpers -------------------------------------------------

    private static GamePanel newPanel() {
        // Constructing a GamePanel is cheap headless: the constructor only wires
        // key bindings and starts the repaint Timer; the world is built lazily in
        // paintComponent, which these tests never invoke as a render pass.
        return new GamePanel(Color.BLACK);
    }

    private static Class<?> inner(String simpleName) {
        for (Class<?> c : GamePanel.class.getDeclaredClasses()) {
            if (c.getSimpleName().equals(simpleName)) {
                return c;
            }
        }
        throw new AssertionError("Expected private inner class not found: " + simpleName);
    }

    private static Field field(Class<?> owner, String name) {
        try {
            Field f = owner.getDeclaredField(name);
            f.setAccessible(true);
            return f;
        } catch (NoSuchFieldException e) {
            throw new AssertionError("Missing field " + name + " on " + owner.getName(), e);
        }
    }

    private static Object get(Object target, String name) {
        return get(target, target.getClass(), name);
    }

    @SuppressWarnings("unchecked")
    private static Object get(Object target, Class<?> owner, String name) {
        try {
            return field(owner, name).get(target);
        } catch (IllegalAccessException e) {
            throw new AssertionError("Cannot read " + name, e);
        }
    }

    private static void set(Object target, Class<?> owner, String name, Object value) {
        try {
            field(owner, name).set(target, value);
        } catch (IllegalAccessException e) {
            throw new AssertionError("Cannot write " + name, e);
        }
    }

    private static int getInt(Object target, Class<?> owner, String name) {
        return ((Number) get(target, owner, name)).intValue();
    }

    private static long getLong(Object target, Class<?> owner, String name) {
        return ((Number) get(target, owner, name)).longValue();
    }

    private static double getDouble(Object target, Class<?> owner, String name) {
        return ((Number) get(target, owner, name)).doubleValue();
    }

    private static void setInt(Object target, Class<?> owner, String name, int v) {
        set(target, owner, name, v);
    }

    private static void setLong(Object target, Class<?> owner, String name, long v) {
        set(target, owner, name, v);
    }

    private static void setBool(Object target, Class<?> owner, String name, boolean v) {
        set(target, owner, name, v);
    }

    private static int staticInt(String name) {
        return ((Number) get(null, GamePanel.class, name)).intValue();
    }

    private static long staticLong(String name) {
        return ((Number) get(null, GamePanel.class, name)).longValue();
    }

    private static Method method(Class<?> owner, String name, Class<?>... params) {
        try {
            Method m = owner.getDeclaredMethod(name, params);
            m.setAccessible(true);
            return m;
        } catch (NoSuchMethodException e) {
            throw new AssertionError("Missing method " + name + " on " + owner.getName(), e);
        }
    }

    private static Object invoke(Object target, Method m, Object... args) {
        try {
            return m.invoke(target, args);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("Failed invoking " + m.getName(), e);
        }
    }

    /*
     * Instantiate a private NON-static inner class. The implicit enclosing
     * GamePanel reference is passed as the first constructor argument. The
     * target constructor is located by PARAMETER COUNT (enclosing + inner args)
     * because the inner-class constructors take primitive parameters (double/int/
     * boolean) that a boxed-signature lookup would not match. Each class here
     * has exactly one constructor, so count is unambiguous.
     */
    private static Object newInner(Class<?> cls, GamePanel outer, Object... innerArgs) {
        return constructByArity(cls, innerArgs.length + 1, outer, innerArgs);
    }

    /* Instantiate a private STATIC nested class (no enclosing reference). */
    private static Object newStatic(Class<?> cls, Object... args) {
        return constructByArity(cls, args.length, null, args);
    }

    private static Object constructByArity(Class<?> cls, int paramCount,
                                           GamePanel outer, Object[] innerArgs) {
        for (Constructor<?> ctor : cls.getDeclaredConstructors()) {
            if (ctor.getParameterCount() != paramCount) {
                continue;
            }
            ctor.setAccessible(true);
            Object[] all;
            if (outer != null) {
                all = new Object[innerArgs.length + 1];
                all[0] = outer;
                System.arraycopy(innerArgs, 0, all, 1, innerArgs.length);
            } else {
                all = innerArgs;
            }
            try {
                return ctor.newInstance(all);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError("Cannot build " + cls.getSimpleName(), e);
            }
        }
        throw new AssertionError("No constructor of arity " + paramCount
                + " on " + cls.getSimpleName());
    }

    /* A trivial fixed-position Sprite so tests need not load the player sheet. */
    private static final class StubPlayer implements Sprite {
        final double px, py;
        StubPlayer(double px, double py) { this.px = px; this.py = py; }
        @Override public void draw(Graphics2D g, double x, double y, int fw, int fh) { }
        @Override public double getX() { return px; }
        @Override public double getY() { return py; }
    }

    private static Graphics2D scratchGraphics() {
        BufferedImage img = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        return img.createGraphics();
    }

    /*
     * Invoke ArcherSprite.draw() `frames` times with a controlled, fixed delta by
     * rewinding its private lastNanos clock field before every call. draw() only
     * INTEGRATES movement; the per-axis collision resolution inside draw() is the
     * production path we want to exercise. dtSeconds stays under draw()'s 0.1s
     * clamp so nothing is throttled, and no real-time sleeps are introduced.
     */
    private static void driveFrames(ArcherSprite sprite, Method draw, Graphics2D g,
                                    int frames, double dtSeconds) {
        final Class<?> A = ArcherSprite.class;
        final long deltaNanos = (long) (dtSeconds * 1_000_000_000.0);
        for (int i = 0; i < frames; i++) {
            // Pretend the previous frame happened `deltaNanos` ago so draw()
            // integrates exactly one fixed step, independent of host CPU speed.
            setLong(sprite, A, "lastNanos", System.nanoTime() - deltaNanos);
            invoke(sprite, draw, g, 0.0, 0.0, GamePanel.WORLD_W, GamePanel.WORLD_H);
        }
    }

    // ========================================================================
    // TEST 1 - Bottle collection increases the carried count; same bottle
    //          cannot be collected twice.
    // ========================================================================
    @Test
    @DisplayName("T1: collecting a bottle increments the carried count and cannot be repeated")
    void collectingBottleIncrementsCountOnlyOnce() {
        GamePanel panel = newPanel();
        final Class<?> G = GamePanel.class;

        // Force the world to a known state: built flag raised (so the real 10
        // spawn bottles are NOT injected), inventory zeroed, and exactly one
        // bottle placed at (200,200).
        setBool(panel, G, "bottlesBuilt", true);
        setInt(panel, G, "bottlesCollected", 0);
        @SuppressWarnings("unchecked")
        List<Object> bottles = (List<Object>) get(panel, G, "bottles");
        bottles.clear();
        Object bottle = newStatic(inner("BottleCollectible"), 200.0, 200.0);
        bottles.add(bottle);

        Method update = method(G, "updateAndDrawBottles", Graphics2D.class, Sprite.class, boolean.class);
        StubPlayer onBottle = new StubPlayer(200.0, 200.0); // distance 0 <= PICKUP_RADIUS

        Graphics2D g = scratchGraphics();
        try {
            invoke(panel, update, g, onBottle, Boolean.TRUE);
        } finally {
            g.dispose();
        }

        assertEquals(1, getInt(panel, G, "bottlesCollected"),
                "Stepping onto a bottle must add exactly 1 to the carried count");
        assertTrue(bottles.isEmpty(),
                "The collected bottle must be removed from the live bottle list");

        // A second collection pass with the same player standing on the same spot
        // must NOT increment again (the bottle is gone from the list).
        Graphics2D g2 = scratchGraphics();
        try {
            invoke(panel, update, g2, onBottle, Boolean.TRUE);
        } finally {
            g2.dispose();
        }
        assertEquals(1, getInt(panel, G, "bottlesCollected"),
                "The same bottle cannot be collected twice");
    }

    // ========================================================================
    // TEST 2 - Each dumpster accepts at most DUMPSTER_MAX (3) bottles and
    //          rejects additional bottles once full.
    // ========================================================================
    @Test
    @DisplayName("T2: a dumpster holds at most 3 bottles and rejects extra deposits when full")
    void dumpsterRejectsMoreThanMaxCapacity() {
        GamePanel panel = newPanel();
        final Class<?> G = GamePanel.class;
        final int DUMPSTER_MAX = staticInt("DUMPSTER_MAX");
        assertEquals(3, DUMPSTER_MAX, "Dumpster capacity is defined as 3");

        Object dumper = newStatic(inner("Dumpster"), 300, 300, 0); // cx, by, phase
        final Class<?> D = inner("Dumpster");

        // Arm enough carried bottles to over-fill the dumpster and point the
        // active-dumpster reference at it.
        setInt(panel, G, "totalDepositedBottles", 0);
        setInt(panel, G, "bottlesCollected", DUMPSTER_MAX + 2);
        set(panel, G, "activeDumpster", dumper);

        Method consume = method(G, "consumeDumpsterKey", Sprite.class);

        // One edge-triggered E press moves as many bottles as fit -> exactly 3.
        setBool(panel, G, "dumpsterKeyJustPressed", true);
        invoke(panel, consume, (Sprite) null);
        assertEquals(DUMPSTER_MAX, getInt(dumper, D, "count"),
                "The dumpster accepts up to its maximum capacity in one deposit");

        // Refill the carried inventory and press again while the dumpster is
        // already full -> it must reject everything.
        setInt(panel, G, "bottlesCollected", DUMPSTER_MAX);
        setBool(panel, G, "dumpsterKeyJustPressed", true);
        invoke(panel, consume, (Sprite) null);
        assertEquals(DUMPSTER_MAX, getInt(dumper, D, "count"),
                "A full dumpster must reject additional bottles");
        assertEquals(DUMPSTER_MAX, getInt(panel, G, "bottlesCollected"),
                "Rejected bottles stay in the player's inventory (nothing removed)");
    }

    // ========================================================================
    // TEST 3 - The global DUMPED counter increases only on successful
    //          deposits, including across multiple dumpsters.
    // ========================================================================
    @Test
    @DisplayName("T3: the global deposited counter advances only on success and spans multiple dumpsters")
    void globalDepositedCounterTracksAcrossDumpsters() {
        GamePanel panel = newPanel();
        final Class<?> G = GamePanel.class;
        final int DUMPSTER_MAX = staticInt("DUMPSTER_MAX");

        setInt(panel, G, "totalDepositedBottles", 0);
        Method consume = method(G, "consumeDumpsterKey", Sprite.class);

        Object first = newStatic(inner("Dumpster"), 300, 300, 0);
        Object second = newStatic(inner("Dumpster"), 800, 800, 1);
        final Class<?> D = inner("Dumpster");

        // Pressing E with NO dumpster in range must not change the counter.
        set(panel, G, "activeDumpster", null);
        setInt(panel, G, "bottlesCollected", 5);
        setBool(panel, G, "dumpsterKeyJustPressed", true);
        invoke(panel, consume, (Sprite) null);
        assertEquals(0, getInt(panel, G, "totalDepositedBottles"),
                "A deposit with no dumpster in range does nothing");

        // Deposit into the FIRST dumpster (fills to capacity).
        set(panel, G, "activeDumpster", first);
        setInt(panel, G, "bottlesCollected", DUMPSTER_MAX);
        setBool(panel, G, "dumpsterKeyJustPressed", true);
        invoke(panel, consume, (Sprite) null);
        assertEquals(DUMPSTER_MAX, getInt(panel, G, "totalDepositedBottles"),
                "Counter equals the bottles moved into the first dumpster");

        // Deposit into a SECOND, different dumpster -> counter keeps accumulating.
        set(panel, G, "activeDumpster", second);
        setInt(panel, G, "bottlesCollected", 2);
        setBool(panel, G, "dumpsterKeyJustPressed", true);
        invoke(panel, consume, (Sprite) null);
        assertEquals(DUMPSTER_MAX + 2, getInt(panel, G, "totalDepositedBottles"),
                "Counter accumulates across multiple dumpsters");
        assertEquals(DUMPSTER_MAX, getInt(first, D, "count"), "first dumpster unchanged");
        assertEquals(2, getInt(second, D, "count"), "second dumpster holds its 2 bottles");
    }

    // ========================================================================
    // TEST 4 - An enemy hit reduces player health by the correct amount and
    //          health can never fall below zero (HealthModel logic + a real
    //          SlimeProjectile hit wired through the panel).
    // ========================================================================
    @Test
    @DisplayName("T4: enemy hits subtract the right HP and health is floored at zero")
    void enemyDamageDecreasesHealthButNeverBelowZero() {
        // Deterministic nanosecond clock so i-frame windows can be tested without
        // real-time waits. iFrameMillis=0 disables the invulnerability gate so we
        // can hammer damage in a single test.
        AtomicLong now = new AtomicLong(0L);
        LongSupplier clock = now::get;
        HealthModel hm = new HealthModel(0L, clock);

        assertEquals(HealthModel.MAX_HEALTH, hm.getHealth(), "starts full");

        // A standard enemy hit removes exactly HP_PER_HIT.
        assertTrue(hm.takeEnemyHit(), "first enemy hit should register");
        assertEquals(HealthModel.MAX_HEALTH - HealthModel.HP_PER_HIT, hm.getHealth(),
                "one enemy hit removes exactly HP_PER_HIT");

        // Drive all the way to death and keep hitting: health must clamp at 0.
        int guard = 0;
        while (hm.getHealth() > 0 && guard++ < 100) {
            hm.tryDamage(HealthModel.HP_PER_HIT);
        }
        assertEquals(0, hm.getHealth(), "health must reach exactly 0");
        assertTrue(hm.isGameOver(), "death latches at zero");

        // Further damage attempts must not push health negative.
        hm.tryDamage(HealthModel.HP_PER_HEART * 10);
        hm.takeEnemyHit();
        assertEquals(0, hm.getHealth(), "health can never go below zero");
        assertFalse(hm.isAlive(), "player stays dead at zero");

        // Now confirm the wiring: a real SlimeProjectile landing on the player
        // applies exactly HP_PER_HIT through the panel's own HealthModel.
        GamePanel panel = newPanel();
        final Class<?> G = GamePanel.class;
        HealthModel panelHealth = (HealthModel) get(panel, G, "healthModel");
        int before = panelHealth.getHealth();

        setLong(panel, G, "worldClockMs", 0L);
        Object proj = newInner(inner("SlimeProjectile"), panel,
                400.0, 300.0, 0.0, 0.0); // sits on the player, zero velocity
        Method step = method(proj.getClass(), "step", double.class, double.class, double.class);
        invoke(proj, step, 0.016, 400.0, 300.0); // player feet == projectile centre

        assertEquals(before - HealthModel.HP_PER_HIT, panelHealth.getHealth(),
                "a slime projectile hit damages the player by exactly HP_PER_HIT");
    }

    // ========================================================================
    // TEST 5 - Player auto-attack: an in-range enemy is targeted (an arrow
    //          spawns and damages it) and the cooldown blocks a second shot
    //          until it elapses. Cooldown handled DETERMINISTICALLY via
    //          worldClockMs / playerNextAttackMs (no real-time delays).
    // ========================================================================
    @Test
    @DisplayName("T5: auto-attack fires one arrow, respects its cooldown, and damages the target")
    void playerAutoAttackTargetsEnemyAndHonoursCooldown() {
        GamePanel panel = newPanel();
        final Class<?> G = GamePanel.class;
        final long COOLDOWN = staticLong("PLAYER_AUTO_COOLDOWN_MS");
        final int SLIME_MAX_HP = staticInt("SLIME_MAX_HP");
        assertTrue(COOLDOWN > 0, "auto-attack cooldown must be positive");

        StubPlayer player = new StubPlayer(200.0, 200.0);

        // A single slime well within PLAYER_AUTO_RANGE.
        Object slime = newInner(inner("AcidSlime"), panel, 240.0, 200.0, new ArrayList<double[]>());
        final Class<?> S = inner("AcidSlime");
        @SuppressWarnings("unchecked")
        List<Object> slimes = (List<Object>) get(panel, G, "acidSlimes");
        slimes.clear();
        slimes.add(slime);

        @SuppressWarnings("unchecked")
        List<Object> arrows = (List<Object>) get(panel, G, "playerArrows");
        arrows.clear();

        // Deterministic clock at t=0, no pending cooldown.
        setLong(panel, G, "worldClockMs", 0L);
        setLong(panel, G, "playerNextAttackMs", 0L);

        Method autoAttack = method(G, "stepPlayerAutoAttack", Sprite.class, boolean.class);

        // First call: enemy in range -> one arrow spawns and the cooldown arms.
        invoke(panel, autoAttack, player, Boolean.TRUE);
        assertEquals(1, arrows.size(), "an in-range enemy must be targeted by one arrow");
        assertEquals(COOLDOWN, getLong(panel, G, "playerNextAttackMs"),
                "firing arms the auto-attack cooldown");

        // Immediately call again at the SAME clock time -> blocked by cooldown.
        invoke(panel, autoAttack, player, Boolean.TRUE);
        assertEquals(1, arrows.size(), "no second arrow before the cooldown finishes");

        // Advance the (deterministic) clock exactly to the cooldown boundary.
        setLong(panel, G, "worldClockMs", COOLDOWN);
        invoke(panel, autoAttack, player, Boolean.TRUE);
        assertEquals(2, arrows.size(), "cooldown elapsed -> the player can fire again");

        // The arrow the player fired must actually damage the target enemy.
        Object arrow = arrows.get(0);
        Method arrowStep = method(arrow.getClass(), "step", double.class);
        for (int i = 0; i < 40 && !getBoolean(arrow, "spent"); i++) {
            invoke(arrow, arrowStep, 0.02);
        }
        assertTrue(getBoolean(arrow, "spent"), "the arrow should resolve against the enemy");
        assertTrue(getInt(slime, S, "hp") < SLIME_MAX_HP,
                "an enemy hit by the arrow takes damage");
    }

    private static boolean getBoolean(Object target, String name) {
        return (Boolean) get(target, target.getClass(), name);
    }

    // ========================================================================
    // TEST 6 - Collision detection. Two complementary layers:
    //   (a) the per-axis collision predicate (collides()) for clear/overlap cases, and
    //   (b) the REAL movement integration (ArcherSprite.draw), proving the player's
    //       actual position is stopped AT a solid obstacle and only proceeds when
    //       that obstacle is removed. No sleeps / no real-time dependence: the
    //       draw() loop is advanced with a fixed deterministic delta.
    // ========================================================================
    @Test
    @DisplayName("T6: the player cannot move through a solid but moves freely when it is removed")
    void playerCannotMoveThroughSolidObjects() {
        final Class<?> A = ArcherSprite.class;

        // ---- (a) collision predicate checks ---------------------------------
        ArcherSprite sprite = new ArcherSprite("sheet.png", 400, 400);
        Method collides = method(A, "collides", double.class, double.class);
        Rectangle wall = new Rectangle(100, 100, 50, 50); // a building/tree/dumpster footprint

        sprite.setSolidRects(Collections.emptyList());
        assertFalse((Boolean) invoke(sprite, collides, 120.0, 120.0),
                "with no obstacles the target position is walkable");
        assertFalse((Boolean) invoke(sprite, collides, 400.0, 400.0),
                "clear ground is never blocked");

        List<Rectangle> solids = new ArrayList<>();
        solids.add(wall);
        sprite.setSolidRects(solids);
        assertTrue((Boolean) invoke(sprite, collides, 120.0, 120.0),
                "the player cannot occupy a position inside a solid object");
        assertFalse((Boolean) invoke(sprite, collides, 600.0, 600.0),
                "movement is still permitted away from the solid");

        // ---- (b) real movement integration through draw() -------------------
        // A wall occupies x in [500,600], y in [250,450]. The player walks right.
        Rectangle block = new Rectangle(500, 250, 100, 200);
        ArcherSprite mover = new ArcherSprite("sheet.png", 400, 350);
        Method draw = method(A, "draw", Graphics2D.class,
                double.class, double.class, int.class, int.class);
        List<Rectangle> moverSolids = new ArrayList<>();
        moverSolids.add(block);
        mover.setSolidRects(moverSolids);

        Graphics2D g = scratchGraphics();
        try {
            mover.setHeld("right", true);
            double startX = mover.getX();
            double startY = mover.getY();
            driveFrames(mover, draw, g, 200, 0.05);
            double blockedX = mover.getX();
            double blockedY = mover.getY();

            // The player advanced toward the wall but is stopped AT its left face.
            assertTrue(blockedX > startX,
                    "the player should have advanced toward the obstacle at all");
            assertTrue(blockedX < block.x,
                    "the player must NOT pass through the solid obstacle (x=" + blockedX + ")");
            assertEquals(startY, blockedY, 0.0001,
                    "pure horizontal movement into the wall must not drift vertically");

            // Remove the obstacle and drive the SAME input -> free movement now.
            mover.setSolidRects(Collections.emptyList());
            driveFrames(mover, draw, g, 200, 0.05);
            double freeX = mover.getX();
            assertTrue(freeX > block.x + block.width,
                    "with no obstacle the player must move normally past the old wall");
        } finally {
            mover.setHeld("right", false);
            g.dispose();
        }
    }

    // ========================================================================
    // TEST 7 - Level progression advances only when all BOTTLE_TOTAL bottles
    //          are DEPOSITED, not merely collected.
    // ========================================================================
    @Test
    @DisplayName("T7: the level only advances after all bottles are deposited, not just collected")
    void levelAdvancesOnlyAfterAllBottlesDeposited() {
        final Class<?> G = GamePanel.class;
        final int BOTTLE_TOTAL = staticInt("BOTTLE_TOTAL");
        final int LEVEL_ONE = staticInt("LEVEL_ONE");
        final int TRANS_NONE = staticInt("TRANS_NONE");
        Method check = method(G, "checkLevelCompletion");

        // Case A: every bottle COLLECTED but NONE deposited -> must NOT advance.
        GamePanel collectedOnly = newPanel();
        setInt(collectedOnly, G, "level", LEVEL_ONE);
        setInt(collectedOnly, G, "transitionPhase", TRANS_NONE);
        setBool(collectedOnly, G, "levelTransitionDone", false);
        setInt(collectedOnly, G, "bottlesCollected", BOTTLE_TOTAL);
        setInt(collectedOnly, G, "totalDepositedBottles", 0);
        invoke(collectedOnly, check);
        assertEquals(TRANS_NONE, getInt(collectedOnly, G, "transitionPhase"),
                "collecting all bottles without depositing must not start the transition");
        assertFalse((Boolean) get(collectedOnly, G, "levelTransitionDone"),
                "the completion latch stays closed when nothing was deposited");

        // Case B: all bottles DEPOSITED -> the transition (level advance) starts.
        GamePanel allDeposited = newPanel();
        setInt(allDeposited, G, "level", LEVEL_ONE);
        setInt(allDeposited, G, "transitionPhase", TRANS_NONE);
        setBool(allDeposited, G, "levelTransitionDone", false);
        setInt(allDeposited, G, "bottlesCollected", 0); // carried emptied by depositing
        setInt(allDeposited, G, "totalDepositedBottles", BOTTLE_TOTAL);
        invoke(allDeposited, check);
        assertNotEquals(TRANS_NONE, getInt(allDeposited, G, "transitionPhase"),
                "depositing all bottles must begin the level transition");
        assertTrue((Boolean) get(allDeposited, G, "levelTransitionDone"),
                "the completion latch arms once every bottle is deposited");
    }

    // ========================================================================
    // TEST 8 - Pollution Ghost movement passes straight through a REAL obstacle
    //          (wired into the game's own solidRects + the player's collision
    //          set), WITHOUT removing collision restrictions for the player, and
    //          the ghost keeps pursuing the player without ever stalling inside
    //          the obstacle. (Pollution Ghosts ARE implemented; this asserts
    //          their existence rather than assuming it.)
    // ========================================================================
    @Test
    @DisplayName("T8: a wired obstacle blocks the player, but the Pollution Ghost passes through while pursuing")
    void pollutionGhostsPassThroughObstaclesButPlayerDoesNot() {
        final Class<?> G = GamePanel.class;

        // Confirm the mechanic is actually implemented before testing it.
        Class<?> ghostCls;
        try {
            ghostCls = inner("PollutionGhost");
        } catch (AssertionError missing) {
            throw new AssertionError(
                    "Pollution Ghost movement is NOT implemented in GamePanel; "
                    + "this test cannot verify it.", missing);
        }
        Method ghostStep = method(ghostCls, "step",
                double.class, double.class, double.class, boolean.class);

        GamePanel panel = newPanel();

        // A single WALL is added to the GAME'S OWN solid-obstacle list and pushed
        // to the real player sprite, so it is a genuinely wired obstacle (not an
        // isolated rectangle the ghost's movement never references).
        Rectangle wall = new Rectangle(250, 400, 100, 300); // x in [250,350]
        @SuppressWarnings("unchecked")
        List<Rectangle> solidRects = (List<Rectangle>) get(panel, G, "solidRects");
        solidRects.clear();
        solidRects.add(wall);

        ArcherSprite player = new ArcherSprite("sheet.png", 800, 600);
        panel.addSprite(player);
        invoke(panel, method(G, "pushSolidsToPlayer"));

        // 1) The SAME wall is connected to the collision system and blocks the
        //    player's own collision predicate.
        Method collides = method(ArcherSprite.class, "collides", double.class, double.class);
        assertTrue((Boolean) invoke(player, collides, 300.0, 600.0),
                "the wired-in wall must actually block the player");
        @SuppressWarnings("unchecked")
        List<Rectangle> playerSolids =
                (List<Rectangle>) get(player, ArcherSprite.class, "solids");
        assertTrue(playerSolids.contains(wall),
                "the obstacle must be registered in the player's collision set");

        // 2) The Pollution Ghost starts on the far side of that obstacle and chases
        //    the player. Its step() intentionally ignores solidRects entirely.
        Object ghost = newInner(ghostCls, panel, 60.0, 600.0);
        final Class<?> GC = ghostCls;
        setLong(panel, G, "worldClockMs", 0L);

        double px = player.getX();
        double py = player.getY();
        double startX = getDouble(ghost, GC, "x");
        double startDist = Math.hypot(px - startX, py - getDouble(ghost, GC, "y"));

        // Drive the ghost deterministically (step uses the dt argument, not a
        // real-time clock), watching for stalling as it crosses the wall.
        final double dt = 0.5;          // 32 px/s * 0.5 = 16 px per step
        boolean everInsideWallBand = false;
        double prevX = startX;
        double lastXInsideBand = startX;
        for (int i = 0; i < 120; i++) {
            invoke(ghost, ghostStep, dt, px, py, Boolean.TRUE);
            setLong(panel, G, "worldClockMs", getLong(panel, G, "worldClockMs") + 500L);
            double gx = getDouble(ghost, GC, "x");
            // The ghost must never move away from / stall against the player.
            assertTrue(gx >= prevX - 1e-9,
                    "the ghost must never stall or back away while pursuing");
            if (gx >= wall.x && gx <= wall.x + wall.width) {
                everInsideWallBand = true;
                lastXInsideBand = gx;
            }
            prevX = gx;
        }

        double endX = getDouble(ghost, GC, "x");
        double endDist = Math.hypot(px - endX, py - getDouble(ghost, GC, "y"));

        // The ghost travelled, entered, crossed and exited the obstacle while
        // continuously closing on the player: pass-through is real and the pursuit
        // is uninterrupted. The very same obstacle still blocks the player above.
        assertTrue(endX > startX, "the ghost must move toward the player");
        assertTrue(everInsideWallBand,
                "the ghost should have travelled into the obstacle's x-range");
        assertTrue(lastXInsideBand > wall.x,
                "the ghost advanced while INSIDE the obstacle (not stuck at its face)");
        assertTrue(endX > wall.x + wall.width,
                "the ghost must pass completely through the obstacle the player cannot");
        assertTrue(endDist < startDist,
                "the ghost kept pursuing the player (distance strictly shrank)");
        assertFalse((Boolean) get(ghost, GC, "dead"),
                "ghost survives the traversal (only the player takes contact damage)");
    }

    // ========================================================================
    // TEST 9 - Speed Boost power-up: raises the player's movement speed by
    //          EXACTLY 15% and returns it to normal precisely after the 10s
    //          duration elapses. The whole test is driven by the controllable
    //          GamePanel.worldClockMs (no real-time sleeps): the expiry is
    //          advanced by writing the clock past the boost window.
    // ========================================================================
    @Test
    @DisplayName("T9: Speed Boost adds exactly +15% movement speed and expires after 10s")
    void speedBoostAddsFifteenPercentThenRestores() {
        final Class<?> G = GamePanel.class;
        final Class<?> A = ArcherSprite.class;
        final double MULT = getDouble(null, G, "SPEED_BOOST_MULTIPLIER");
        final long DURATION = staticLong("SPEED_BOOST_DURATION_MS");
        assertEquals(1.15, MULT, 1e-12, "the boost is defined as exactly +15%");
        assertEquals(10000L, DURATION, "the boost lasts exactly 10 seconds");

        GamePanel panel = newPanel();
        ArcherSprite player = new ArcherSprite("sheet.png", 200, 400);
        player.setSolidRects(Collections.emptyList());
        panel.addSprite(player);

        Method apply = method(G, "applyPowerUpEffect", String.class);
        Method tick = method(G, "updateSpeedBoostTimer");
        Method draw = method(A, "draw", Graphics2D.class,
                double.class, double.class, int.class, int.class);

        // Baseline: an un-boosted walk over a fixed number of deterministic frames.
        double normalDist;
        Graphics2D g = scratchGraphics();
        try {
            player.setHeld("right", true);
            double sx = player.getX();
            driveFrames(player, draw, g, 120, 0.05);
            normalDist = player.getX() - sx;
        } finally {
            player.setHeld("right", false);
            g.dispose();
        }
        assertEquals(1.0, player.getSpeedMultiplier(), 1e-12,
                "before collecting the boost the multiplier is normal (1.0)");

        // Collect the Speed Boost at t=0 -> multiplier is EXACTLY 1.15.
        setLong(panel, G, "worldClockMs", 0L);
        invoke(panel, apply, "SPEED");
        assertEquals(1.15, player.getSpeedMultiplier(), 1e-12,
                "collecting Speed Boost must raise movement speed by exactly 15%");
        assertEquals(DURATION, getLong(panel, G, "speedBoostUntilMs"),
                "the boost arms a 10s expiry measured from the current clock");

        // The +15% is real movement, not just a field: the same drive over the
        // same frames now carries the player ~15% farther.
        double boostDist;
        Graphics2D g2 = scratchGraphics();
        try {
            player.setHeld("right", true);
            double sx2 = player.getX();
            driveFrames(player, draw, g2, 120, 0.05);
            boostDist = player.getX() - sx2;
        } finally {
            player.setHeld("right", false);
            g2.dispose();
        }
        assertTrue(boostDist > normalDist,
                "boosted movement must carry the player farther than normal");
        assertEquals(1.15, boostDist / normalDist, 0.05,
                "the distance gain is ~15% (empirically, tolerant of frame jitter)");

        // Still active one millisecond before the window closes.
        setLong(panel, G, "worldClockMs", DURATION - 1L);
        invoke(panel, tick);
        assertEquals(1.15, player.getSpeedMultiplier(), 1e-12,
                "the boost stays active until the 10s window fully elapses");

        // At exactly +10s the deterministic clock trips the timer -> normal speed.
        setLong(panel, G, "worldClockMs", DURATION);
        invoke(panel, tick);
        assertEquals(1.0, player.getSpeedMultiplier(), 1e-12,
                "after 10 seconds the speed returns to exactly normal");
        assertEquals(0L, getLong(panel, G, "speedBoostUntilMs"),
                "the expiry is cleared once the boost ends");

        // And the restored player really walks at the original rate again.
        double restoredDist;
        Graphics2D g3 = scratchGraphics();
        try {
            player.setHeld("right", true);
            double sx3 = player.getX();
            driveFrames(player, draw, g3, 120, 0.05);
            restoredDist = player.getX() - sx3;
        } finally {
            player.setHeld("right", false);
            g3.dispose();
        }
        assertEquals(normalDist, restoredDist, 0.75,
                "after expiry the walk distance matches the pre-boost baseline");
    }

    // ========================================================================
    // TEST 10 - Regeneration power-up: restores health to maximum and can NEVER
    //           push it above the health limit. The health value is seeded
    //           directly (deterministic) instead of relying on damage i-frames.
    // ========================================================================
    @Test
    @DisplayName("T10: Regeneration refills health to max without exceeding the limit")
    void regenerationRestoresToMaxWithoutOvershoot() {
        final Class<?> G = GamePanel.class;
        GamePanel panel = newPanel();
        HealthModel hm = (HealthModel) get(panel, G, "healthModel");
        final int MAX = HealthModel.MAX_HEALTH;

        Method apply = method(G, "applyPowerUpEffect", String.class);

        // Seed a damaged-but-alive state at a known value below the cap.
        set(hm, HealthModel.class, "health", 2);
        setBool(hm, HealthModel.class, "gameOver", false);
        assertEquals(2, hm.getHealth(), "precondition: player is damaged (2 HP)");

        // Collect Regeneration -> health jumps to exactly MAX and no higher.
        invoke(panel, apply, "REGEN");
        assertEquals(MAX, hm.getHealth(),
                "Regeneration must restore health to the maximum");
        assertTrue(hm.getHealth() <= MAX,
                "Regeneration must never exceed the health limit");

        // Re-applying while already full must be a safe no-op that stays clamped.
        invoke(panel, apply, "REGEN");
        assertEquals(MAX, hm.getHealth(),
                "re-healing at full health stays clamped at the maximum");
    }

    // ========================================================================
    // TEST 11 - Eco Shield power-up: absorbs EXACTLY ONE enemy hit (no damage,
    //           shield disappears) and the very NEXT enemy hit then damages the
    //           player normally. Driven through the real SlimeProjectile ->
    //           tryAbsorbHit -> HealthModel damage sink with a deterministic
    //           worldClockMs.
    // ========================================================================
    @Test
    @DisplayName("T11: Eco Shield absorbs exactly one hit, then the next hit damages normally")
    void ecoShieldAbsorbsExactlyOneHitThenBreaks() {
        final Class<?> G = GamePanel.class;
        GamePanel panel = newPanel();
        HealthModel hm = (HealthModel) get(panel, G, "healthModel");
        final int MAX = HealthModel.MAX_HEALTH;

        // Full health, shield OFF initially.
        set(hm, HealthModel.class, "health", MAX);
        setBool(hm, HealthModel.class, "gameOver", false);
        setBool(panel, G, "ecoShieldActive", false);
        setLong(panel, G, "worldClockMs", 0L);

        Method apply = method(G, "applyPowerUpEffect", String.class);
        Method step = method(inner("SlimeProjectile"), "step",
                double.class, double.class, double.class);

        // Collect the Eco Shield -> it becomes active.
        invoke(panel, apply, "SHIELD");
        assertTrue((Boolean) get(panel, G, "ecoShieldActive"),
                "collecting the Eco Shield arms it");

        // A projectile that lands on the player while the shield is active is
        // absorbed: NO damage is applied and the shield is consumed immediately.
        Object firstHit = newInner(inner("SlimeProjectile"), panel, 400.0, 300.0, 0.0, 0.0);
        invoke(firstHit, step, 0.016, 400.0, 300.0);
        assertEquals(MAX, hm.getHealth(),
                "the absorbed hit must NOT reduce health");
        assertFalse((Boolean) get(panel, G, "ecoShieldActive"),
                "the shield disappears immediately after absorbing one hit");

        // The absorbed hit short-circuits BEFORE tryDamage, so it never armed an
        // invulnerability window. To make this assertion fully deterministic and
        // isolate it from the HealthModel i-frame clock (which is independent of
        // worldClockMs), clear any pending i-frame now. This guarantees the SECOND
        // hit is judged purely on the spent-shield path, not on an invulnerability
        // gate, so we are really testing that the player takes damage once the
        // shield is gone. No mechanic or assertion is weakened.
        setLong(hm, HealthModel.class, "invulnUntilNanos", 0L);

        // The next enemy hit, with no shield left, damages the player normally.
        Object secondHit = newInner(inner("SlimeProjectile"), panel, 400.0, 300.0, 0.0, 0.0);
        invoke(secondHit, step, 0.016, 400.0, 300.0);
        assertEquals(MAX - HealthModel.HP_PER_HIT, hm.getHealth(),
                "after the shield is spent the next hit damages the player normally");
        assertFalse((Boolean) get(panel, G, "ecoShieldActive"),
                "a spent shield cannot re-absorb without collecting another");
    }
}
