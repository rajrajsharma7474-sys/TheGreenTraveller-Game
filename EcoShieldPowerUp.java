/**
 * EcoShieldPowerUp — the "Eco Shield" collectible.
 *
 * Visual: the bubble-shield sprite sheet shipped in the project as
 * {@code protection.png} / {@code protection.json}. Reading that sheet's metadata gives
 * the EXACT geometry of a single frame — a {@code 32 x 32} cell, with the first idle
 * frame ("bubble-shield-idle-00") at the top-left origin (0,0). Nothing here is guessed.
 *
 * This subclass only wires up that artwork (loaded by the {@link PowerUp} base) so the
 * shield can be drawn and collected. The actual damage-protection effect is
 * intentionally NOT implemented in this change (see the class comment on {@link PowerUp}).
 *
 * @author Rajvardhan Dutt Sharma
 * @version December 2026
 */
class EcoShieldPowerUp extends PowerUp {

    // Source cell size measured from protection.json ("cell": [32, 32]).
    private static final int CELL_W = 32;
    private static final int CELL_H = 32;
    // Uniform display scale (single factor on both axes — never distorts the art).
    private static final double DISPLAY_SCALE = 1.2;

    EcoShieldPowerUp(double x, double y) {
        super("protection.png", CELL_W, CELL_H, DISPLAY_SCALE, x, y, "SHIELD",
                "ECO SHIELD");
    }
}
