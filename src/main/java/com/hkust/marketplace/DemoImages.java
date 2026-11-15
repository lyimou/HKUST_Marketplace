package com.hkust.marketplace;

import java.awt.Color;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Base64;
import javax.imageio.ImageIO;

/** Generates small, self-contained demo cover images for the seeded marketplace listings. */
final class DemoImages {
  private DemoImages() {}

  /**
   * Draw a labelled gradient cover and return it as Base64 PNG.
   *
   * <pre>
   * Args:
   * - title: Short item title shown on the cover.
   * - from: Top-left gradient colour.
   * - to: Bottom-right gradient colour.
   *
   * Returns:
   * - Base64 PNG content accepted by Photos.validate.
   * </pre>
   */
  static String photo(String title, Color from, Color to) {
    BufferedImage image = new BufferedImage(640, 400, BufferedImage.TYPE_INT_RGB);
    Graphics2D graphics = image.createGraphics();
    try {
      graphics.setRenderingHint(
          RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      graphics.setPaint(new GradientPaint(0, 0, from, 640, 400, to));
      graphics.fillRect(0, 0, 640, 400);

      graphics.setColor(new Color(255, 255, 255, 225));
      graphics.setFont(new Font("SansSerif", Font.BOLD, 42));
      graphics.drawString(title, 42, 190);

      graphics.setFont(new Font("SansSerif", Font.PLAIN, 20));
      graphics.setColor(new Color(255, 255, 255, 190));
      graphics.drawString("HKUST Marketplace · demo", 44, 238);
    } finally {
      graphics.dispose();
    }

    try (ByteArrayOutputStream output = new ByteArrayOutputStream()) {
      ImageIO.write(image, "png", output);
      return Base64.getEncoder().encodeToString(output.toByteArray());
    } catch (IOException e) {
      throw new IllegalStateException("Cannot build demo image", e);
    }
  }
}
