import java.util.function.LongSupplier;

/**
 * HealthModel
 *
 * A small, self-contained, framework-agnostic model of the player's health,
 * lives, invulnerability (i-frames) and the Game-Over latch for the
 * Green Traveller game.
 *
 * <h2>Core rules encoded here</h2>
 * <ul>
 *   <li>The player has exactly {@link #MAX_HEARTS} hearts (3).</li>
 *   <li>Each full heart is worth {@link #HP_PER_HEART} hit-points (2), so the
 *       maximum health is {@link #MAX_HEALTH} (6).</li>
 *   <li>Every enemy hit subtracts exactly 1 HP — visually "half a heart".
 *       It therefore takes {@link #MAX_HEALTH} hits to die.</li>
 *   <li>Health is always clamped to the range {@code [0, MAX_HEALTH]} and can
 *       never go below 0 or above 6.</li>
 *   <li>When health reaches 0 the model latches {@link #isGameOver()} to
 *       {@code true} permanently until {@link #reset()} is called. The model
 *       never auto-revives — restarting is the caller's responsibility.</li>
 * </ul>
 *
 * <h2>Damage cooldown / i-frames</h2>
 * After a successful {@link #tryDamage(int)} the model becomes invulnerable for
 * {@link #getIFrameMillis()} milliseconds. During that window further calls to
 * {@link #tryDamage(int)} are rejected (return {@code false}) without changing
 * health. This is what stops a single overlapping projectile, or sustained
 * ghost contact, from draining several hearts in consecutive frames — one
 * contact equals at most one damage event.
 *
 * The "subtle flashing" effect while invulnerable is exposed through
 * {@link #shouldBlink()} (and the equivalent {@link #isSpriteHidden()});
 * the caller decides how to apply it (e.g. skip drawing the player sprite on
 * alternate blinks).
 *
 * <h2>Testability</h2>
 * All timing flows through an injectable {@link LongSupplier} clock that
 * returns nanoseconds (mirroring {@code System.nanoTime()} used elsewhere in
 * the project). Swap in a fake clock in tests to advance time deterministically
 * without sleeping.
 *
 * <h2>How to wire enemies in later (no changes required here)</h2>
 * <pre>{@code
 *   HealthModel health = new HealthModel();          // 6 HP, 800ms i-frames
 *
 *   // On Acid-Slime projectile hit OR Pollution-Ghost contact:
 *   if (health.tryDamage(HealthModel.HP_PER_HIT)) {
 *       // a *new* damage event actually landed — play sound / spawn effect
 *   }
 *
 *   // Gate movement + enemy attacks:
 *   boolean alive = !health.isGameOver();
 *
 *   // Flash the player while invulnerable:
 *   if (!health.shouldBlink()) player.draw(g, ...);   // else skip this frame
 *
 *   // Draw hearts (after camera transform is reset), screen space:
 *   HeartHud.draw(g2d, getWidth(), getHeight(), health);
 *
 *   // Show Game Over (do NOT auto-restart):
 *   if (health.isGameOver()) HeartHud.drawGameOver(g2d, getWidth(), getHeight(), health);
 * }</pre>
 *
 * This class has no dependencies on Swing, the game loop, or any sprite type,
 * so it can be unit-tested and reused freely.
 */
public class HealthModel {

    /** HP contained in one full heart. */
    public static final int HP_PER_HEART = 2;

    /** Total number of heart slots always shown on screen. */
    public static final int MAX_HEARTS = 3;

    /** Maximum hit-points (MAX_HEARTS * HP_PER_HEART). */
    public static final int MAX_HEALTH = MAX_HEARTS * HP_PER_HEART; // 6

    /** HP removed by a single enemy hit (half a heart). */
    public static final int HP_PER_HIT = 1;

    /** Default invulnerability window after taking a hit, in milliseconds. */
    public static final long DEFAULT_IFRAME_MILLIS = 800;

    /** Period of one on/off blink step while invulnerable, in milliseconds. */
    public static final long BLINK_STEP_MILLIS = 120;

    /** nanoseconds per millisecond, for clock conversions. */
    private static final long NANOS_PER_MILLI = 1_000_000L;

    // --- mutable state -----------------------------------------------------

    private int health;
    private boolean gameOver;

    /** Absolute clock reading (nanos) until which the player is invulnerable. */
    private long invulnUntilNanos;

    /** Length of one i-frame window, in nanoseconds. */
    private final long iFrameNanos;

    /** Injectable nanosecond clock (defaults to System::nanoTime). */
    private final LongSupplier clock;

    // --- constructors ------------------------------------------------------

    /** Creates a fully healthy model with default i-frame duration and clock. */
    public HealthModel() {
        this(DEFAULT_IFRAME_MILLIS, System::nanoTime);
    }

    /**
     * Creates a fully healthy model with a custom i-frame duration.
     *
     * @param iFrameMillis invulnerability window after a hit, in milliseconds
     */
    public HealthModel(long iFrameMillis) {
        this(iFrameMillis, System::nanoTime);
    }

    /**
     * Full constructor.
     *
     * @param iFrameMillis invulnerability window after a hit, in milliseconds
     * @param clock        a nanosecond clock; pass {@code System::nanoTime} in
     *                     production or a fake supplier in tests
     */
    public HealthModel(long iFrameMillis, LongSupplier clock) {
        this.iFrameNanos = Math.max(0L, iFrameMillis) * NANOS_PER_MILLI;
        this.clock = (clock != null) ? clock : System::nanoTime;
        this.health = MAX_HEALTH;
        this.gameOver = false;
        this.invulnUntilNanos = 0L;
    }

    // --- damage ------------------------------------------------------------

    /**
     * Attempts to apply {@code amount} HP of damage to the player.
     *
     * <p>The call is a no-op (returns {@code false}) when the player is
     * game-over/dead, or currently invulnerable from a recent hit. This return
     * contract lets callers run their collision checks every frame safely: at
     * most one genuine damage event can occur per i-frame window, satisfying
     * "one projectile = one damage event".</p>
     *
     * @param amount HP to subtract; values are clamped to {@code >= 0}. A
     *               standard enemy hit passes {@link #HP_PER_HIT} (1).
     * @return {@code true} iff damage was actually applied this call
     */
    public boolean tryDamage(int amount) {
        if (gameOver) {
            return false;
        }
        if (isInvulnerable()) {
            return false;
        }
        int dmg = Math.max(0, amount);
        if (dmg == 0) {
            return false;
        }
        int next = health - dmg;
        if (next < 0) {
            next = 0;
        }
        if (next > MAX_HEALTH) {
            next = MAX_HEALTH;
        }
        health = next;

        // Arm i-frames from "now" so the window starts at the moment of impact.
        invulnUntilNanos = clock.getAsLong() + iFrameNanos;

        if (health == 0) {
            gameOver = true;
            // Once dead, there is no further flashing/damage to gate; clear
            // the invulnerability window so isInvulnerable() is not "stuck".
            invulnUntilNanos = 0L;
        }
        return true;
    }

    /**
     * Convenience overload equivalent to {@code tryDamage(HP_PER_HIT)} — the
     * standard "enemy hit = half a heart" damage event.
     *
     * @return {@code true} iff damage was actually applied this call
     */
    public boolean takeEnemyHit() {
        return tryDamage(HP_PER_HIT);
    }

    /**
     * Adds HP back, clamped to {@code [0, MAX_HEALTH]}. Provided for a future
     * heal/health-pickup; it deliberately does NOT clear the {@link #gameOver()}
     * latch.
     *
     * @param amount HP to add
     * @return the new health value
     */
    public int heal(int amount) {
        if (gameOver) {
            return health;
        }
        int next = health + Math.max(0, amount);
        if (next > MAX_HEALTH) {
            next = MAX_HEALTH;
        }
        health = next;
        return health;
    }

    // --- queries -----------------------------------------------------------

    /** Current HP in {@code [0, MAX_HEALTH]}. */
    public int getHealth() {
        return health;
    }

    /** Maximum HP. */
    public int getMaxHealth() {
        return MAX_HEALTH;
    }

    /** True while health is above 0 and the death latch is not set. */
    public boolean isAlive() {
        return !gameOver && health > 0;
    }

    /** True once health has reached 0; stays true until {@link #reset()}. */
    public boolean isGameOver() {
        return gameOver;
    }

    /** Length of the invulnerability window in milliseconds. */
    public long getIFrameMillis() {
        return iFrameNanos / NANOS_PER_MILLI;
    }

    /** True while the post-hit invulnerability window is still open. */
    public boolean isInvulnerable() {
        if (gameOver) {
            return false;
        }
        return clock.getAsLong() < invulnUntilNanos;
    }

    /**
     * Whether the heart HUD / player should currently render in the "hidden"
     * phase of the invulnerability blink. Always {@code false} when not
     * invulnerable, and {@code false} when dead (so the final state is clear).
     *
     * @return {@code true} on the "off" half of the blink cycle
     */
    public boolean shouldBlink() {
        return isSpriteHidden();
    }

    /**
     * Convenience for sprite rendering: when {@code true}, callers may skip
     * drawing the player this frame to produce the flashing effect.
     *
     * @return {@code true} while invulnerable and currently in the "off" phase
     */
    public boolean isSpriteHidden() {
        if (!isInvulnerable()) {
            return false;
        }
        long now = clock.getAsLong();
        long sinceLastBlinkPhaseAnchor = (invulnUntilNanos - now);
        long phase = (sinceLastBlinkPhaseAnchor / NANOS_PER_MILLI) / BLINK_STEP_MILLIS;
        // Hide on alternating steps.
        return (phase & 1L) == 1L;
    }

    // --- heart-slot math (single source of truth for the HUD) --------------

    /**
     * Returns the HP represented by a given heart slot, so the HUD needs no
     * health logic of its own.
     *
     * @param slot zero-based heart index in {@code [0, MAX_HEARTS)}
     * @return {@code 2} for a full heart, {@code 1} for a half heart,
     *         {@code 0} for an empty heart; {@code 0} for out-of-range slots
     */
    public int hpForHeart(int slot) {
        if (slot < 0 || slot >= MAX_HEARTS) {
            return 0;
        }
        int remaining = health - (slot * HP_PER_HEART);
        if (remaining >= HP_PER_HEART) {
            return 2;
        }
        if (remaining == 1) {
            return 1;
        }
        return 0;
    }

    /** Number of fully-filled hearts (each worth {@link #HP_PER_HEART}). */
    public int fullHeartCount() {
        int n = 0;
        for (int i = 0; i < MAX_HEARTS; i++) {
            if (hpForHeart(i) == 2) {
                n++;
            }
        }
        return n;
    }

    // --- lifecycle ---------------------------------------------------------

    /**
     * Restores the model to a fresh state: full health, dead latch cleared,
     * no active i-frames. Callers use this to implement a manual (button-driven)
     * restart; the model itself never calls this automatically.
     */
    public void reset() {
        health = MAX_HEALTH;
        gameOver = false;
        invulnUntilNanos = 0L;
    }

    @Override
    public String toString() {
        return "HealthModel{health=" + health + "/" + MAX_HEALTH
                + ", gameOver=" + gameOver
                + ", invulnerable=" + isInvulnerable() + "}";
    }
}
