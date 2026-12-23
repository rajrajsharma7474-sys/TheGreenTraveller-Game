/**
 * SpeedBoostPowerUp — the "Speed Boost" collectible.
 *
 * Visual: the winged "speed" sprite sheet shipped in the project as {@code speed.png}
 * / {@code speed.json}. Reading that sheet's metadata gives the EXACT geometry of a
 * single frame — a {@code 34 x 20} cell, with the first idle frame ("wings-idle-00")
 * at the top-left origin (0,0). Nothing here is guessed.
 *
 * This subclass only wires up that artwork (loaded by the {@link PowerUp} base) so the
 * boost can be drawn and collected. The actual movement-speed effect is intentionally
 * NOT implemented in this change (see the class comment on {@link PowerUp}).
 *
 * @author Rajvardhan Dutt Sharma
 * @version December 2026
 */
class SpeedBoostPowerUp extends PowerUp {

    // Source cell size measured from speed.json ("cell": [34, 20]).
    private static final int CELL_W = 34;
    private static final int CELL_H = 20;
    // Uniform display scale (single factor on both axes — never distorts the art).
    private static final double DISPLAY_SCALE = 1.3;

    SpeedBoostPowerUp(double x, double y) {
        super("speed.png", CELL_W, CELL_H, DISPLAY_SCALE, x, y, "SPEED",
                "SPEED BOOST +15%");
    }
}
