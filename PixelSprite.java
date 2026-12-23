import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;

/**
 * PixelSprite class
 * An example sprite class that reads from a PNG file and has a default animation
 *
 * @author Rajvardhan Dutt Sharma
 * @version April 10, 2026
 */

class PixelSprite implements Sprite {

    // Basic tracker for animation loop. This is advanced by a FIXED amount every
    // draw() call, so the animation speed and vertical bob are identical regardless
    // of the actual window size (they no longer depend on frameW / scale).
    private double animationStep = 0;
    // Amplitude and speed of the bobbing, in the fixed 800x600 logical space.
    private static final double BOB_AMPLITUDE = 6;
    private static final double BOB_SPEED = 0.18;
    // Uniform size multiplier applied to the source image so the character sits
    // naturally next to the roads (~32-56px wide) and cars (~16-34px). Keeping it
    // a single value preserves the sprite's original proportions (no distortion)
    // and leaves its top-left anchor (x,y) untouched, so position/animation are
    // unaffected. Adjust this one number to make the player bigger/smaller.
    private static final double SCALE = 0.13;
    // x y coordinate (always in the logical 800x600 game world)
    private double x;
    private double y;
    // Image to be rendered
    private BufferedImage image;

    /*
     * PixelSprite constructor - takes an image filename, reads the image file and stores it.
     * Sets starting x and y values
     */
    public PixelSprite(String filename, int x, int y) {
        this.x = x;
        this.y = y;
        try {
            image = ImageIO.read(new File(filename));
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    /*
     * Overrides interface draw method
     * Updates x and y, calculates scale, and performs animation
     * You can set up scale such that all images are the same size if desired
     * You can also use multiple images to create animation loops!
     * You should try out multiple approaches
     */
    @Override
    public void draw(Graphics2D g, double xx, double yy, int frameW, int frameH) {
        // update x and y (these are logical 800x600 coordinates; the caller applies
        // the window scale transform, so the sprite grows/shrinks WITH the city)
        this.x = xx;
        this.y = yy;

        // Smooth, window-independent bob: a sine wave driven by a fixed step amount,
        // so neither the speed nor the height changes when the window is resized.
        double bob = Math.sin(animationStep) * BOB_AMPLITUDE;

        // Draw the image at the logical x/y location, uniformly scaled by SCALE.
        // Both axes use the same factor so the proportions are preserved exactly
        // (the look is unchanged); only the on-screen footprint is reduced.
        int px = (int) Math.round(x);
        int py = (int) Math.round(y - bob);
        int drawW = Math.max(1, (int) Math.round(image.getWidth() * SCALE));
        int drawH = Math.max(1, (int) Math.round(image.getHeight() * SCALE));

        g.drawImage(image, px, py, drawW, drawH, null);

        // Advance the animation loop by a constant amount every frame.
        this.animationStep += BOB_SPEED;
        if (this.animationStep >= 2 * Math.PI) {
            this.animationStep -= 2 * Math.PI;
        }
    }

    // Method to get x value for draw
    @Override
    public double getX() {
        return this.x;
    }

    // Method to get y value for draw
    @Override
    public double getY() {
        return this.y;
    }
}

