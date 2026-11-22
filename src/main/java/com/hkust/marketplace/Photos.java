package com.hkust.marketplace;

import java.io.*;
import java.nio.file.*;
import java.util.Base64;
import javax.imageio.ImageIO;

final class Photos {
  /**
   * Load and validate a photo selected for a listing or profile.
   *
   * <pre>
   * Args:
   * - path: The local JPG or PNG file, limited to 5 MiB and 25 megapixels.
   *
   * Returns:
   * - The validated original image bytes encoded as Base64 for storage.
   * </pre>
   */
  static String load(Path path) throws IOException {
    String name = path.getFileName().toString().toLowerCase();
    if (!name.endsWith(".jpg") && !name.endsWith(".jpeg") && !name.endsWith(".png"))
      throw new IllegalArgumentException("Only JPG/PNG photos are allowed.");
    if (Files.size(path) > 5 * 1024 * 1024)
      throw new IllegalArgumentException("Maximum 5 MiB per image.");
    String result = Base64.getEncoder().encodeToString(Files.readAllBytes(path));
    validate(result);
    return result;
  }

  static void validate(String encoded) {
    try {
      if (encoded.length() > 7_000_000)
        throw new IllegalArgumentException("Maximum 5 MiB per image.");
      byte[] bytes = Base64.getDecoder().decode(encoded);
      if (bytes.length > 5 * 1024 * 1024 || bytes.length < 8)
        throw new IllegalArgumentException("Invalid image size.");
      boolean png =
          bytes[0] == (byte) 0x89 && bytes[1] == 0x50 && bytes[2] == 0x4e && bytes[3] == 0x47;
      boolean jpg = bytes[0] == (byte) 0xff && bytes[1] == (byte) 0xd8;
      if (!png && !jpg)
        throw new IllegalArgumentException("Image must contain actual JPG/PNG data.");
      try (var stream = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
        var readers = ImageIO.getImageReaders(stream);
        if (!readers.hasNext()) throw new IllegalArgumentException("Invalid image.");
        var reader = readers.next();
        try {
          reader.setInput(stream);
          long pixels = (long) reader.getWidth(0) * reader.getHeight(0);
          if (pixels > 25_000_000)
            throw new IllegalArgumentException("Image exceeds 25 megapixels.");
          if (reader.read(0) == null) throw new IllegalArgumentException("Unreadable image.");
        } finally {
          reader.dispose();
        }
      }
    } catch (IOException e) {
      throw new IllegalArgumentException("Cannot decode image.", e);
    }
  }
}
