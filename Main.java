import javax.swing.*;
import java.awt.*;

/**
 * Main class
 * Creates the SwingUtilities invoke later
 * Initializes the GamePanel object and adds sprites
 *
 * @author Rajvardhan Dutt Sharma
 * @version April 10, 2026
 */

public class Main {

    // Main method for the program
    public static void main(String[] args) {
        // Run the GUI
        createGUI();
    }

    /*
     * Declares the invokeLater()
     * Sets up the JFrame and GamePanel
     * Adds sprites to the GamePanel
     */
    private static void createGUI() {
        SwingUtilities.invokeLater(() -> {
            // Initialize JFrame
            JFrame frame = new JFrame("The Green Traveller");

            // Initialize GamePanel to be a dark green
            GamePanel panel = new GamePanel(Color.decode("#2f7a30"));

            // Player starts in the central spawn clearing (see GamePanel.SPAWN_X/Y) so the
            // launch camera frames the surrounding town blocks. The visual is now the new
            // archer sprite (sheet.png) with directional idle/walk/run animations and
            // keyboard movement; spawn position is unchanged.
            panel.addSprite(new ArcherSprite("sheet.png", 700, 420));

            // Set up the frame parameters and make visible
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            frame.setSize(800, 600);
            frame.setLocationRelativeTo(null);
            // Launch the game maximized to fill the screen. The size/location above
            // remain as the restore-down dimensions when the user un-maximizes.
            frame.setExtendedState(JFrame.MAXIMIZED_BOTH);
            frame.add(panel);
            frame.setVisible(true);
        });
    }
}

