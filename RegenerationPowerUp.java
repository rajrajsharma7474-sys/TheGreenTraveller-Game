/**
 * RegenerationPowerUp — the "Regeneration" collectible.
 *
 * Visual: the heart/extra-life sprite sheet shipped in the project as {@code regen.png}
 * / {@code regen.json}. Reading that sheet's metadata gives the EXACT geometry of a
 * single frame — a {@code 24 x 22} cell, with the first idle frame
 * ("extra-life-idle-00") at the top-left origin (0,0). Nothing here is guessed.
 *
 * This subclass only wires up that artwork (loaded by the {@link PowerUp} base) so the
 * regen pickup can be drawn and collected. The actual health-regeneration effect is
 * intentionally NOT implemented in this change (see the class comment on {@link PowerUp}).
 *
 * @author Rajvardhan Dutt Sharma
 * @version December 2026
 */
class RegenerationPowerUp extends PowerUp {

    // Source cell size measured from regen.json ("cell": [24, 22]).
    private static final int CELL_W = 24;
    private static final int CELL_H = 22;
    // Uniform display scale (single factor on both axes — never distorts the art).
    private static final double DISPLAY_SCALE = 1.3;

    RegenerationPowerUp(double x, double y) {
        super("regen.png", CELL_W, CELL_H, DISPLAY_SCALE, x, y, "REGEN",
                "REFILL HEALTH");
    }
}
