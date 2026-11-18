package com.hkust.marketplace;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.image.BufferedImage;
import java.io.File;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ListingPreviewPresentationTest {
  @TempDir Path temp;

  @Test
  void publicReviewTextMasksAnonymousIdentityAndRetainsCompleteContent() throws Exception {
    Row review = review();
    review.put("anonymous", 1);
    review.put("comment", "Complete multiline review.\n" + "Useful details. ".repeat(200));
    String text = reviewText(review);
    assertTrue(text.contains("5 stars · Anonymous"));
    assertFalse(text.contains("private-buyer-name"));
    assertFalse(text.contains("secret-session-token"));
    assertTrue(text.contains(review.text("comment")));
    assertTrue(text.contains("Seller reply:\nThank you!"));
    assertTrue(text.contains("2026-11-17 14:15:00 (Hong Kong time)"));
    assertTrue(text.contains("Helpful: 3"));
  }

  @Test
  void publicReviewTextShowsNamedBuyerAndOmitsBlankReply() throws Exception {
    Row review = review();
    review.put("anonymous", 0);
    review.put("reply", "");
    String text = reviewText(review);
    assertTrue(text.contains("5 stars · private-buyer-name"));
    assertFalse(text.contains("Seller reply:"));
  }

  @Test
  void selectedPhotosKeepTheirOriginalBaseNamesAndMatchTheirImageContents() throws Exception {
    File first = photo("textbook front.png"), second = photo("textbook-back.png");
    List<String> photos = new ArrayList<>(), names = new ArrayList<>();
    append(photos, names, List.of(first, second));
    assertEquals(List.of("textbook front.png", "textbook-back.png"), names);
    assertEquals(List.of(Photos.load(first.toPath()), Photos.load(second.toPath())), photos);
    assertFalse(names.stream().anyMatch(name -> name.contains(temp.toString())));
  }

  @Test
  void multiPhotoUploadFailureLeavesBothImageAndNameListsUnchanged() throws Exception {
    File valid = photo("valid.png");
    Path invalid = temp.resolve("invalid.png");
    Files.writeString(invalid, "This is not an image.");
    List<String> photos = new ArrayList<>(List.of("existing image"));
    List<String> names = new ArrayList<>(List.of("existing.png"));
    assertThrows(
        IllegalArgumentException.class,
        () -> append(photos, names, List.of(valid, invalid.toFile())));
    assertEquals(List.of("existing image"), photos);
    assertEquals(List.of("existing.png"), names);
  }

  @Test
  void photoCountLimitIsCheckedBeforeReadingAnyNewFiles() {
    List<String> photos = new ArrayList<>(List.of("1", "2", "3", "4", "5", "6"));
    List<String> names = new ArrayList<>(List.of("a", "b", "c", "d", "e", "f"));
    IllegalArgumentException error =
        assertThrows(
            IllegalArgumentException.class,
            () -> append(photos, names, List.of(temp.resolve("missing.png").toFile())));
    assertEquals("Maximum six photos.", error.getMessage());
    assertEquals(6, photos.size());
    assertEquals(6, names.size());
  }

  private File photo(String name) throws Exception {
    Path path = temp.resolve(name);
    BufferedImage image = new BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB);
    assertTrue(ImageIO.write(image, "png", path.toFile()));
    return path.toFile();
  }

  private static Row review() {
    Row review = new Row();
    review.put("score", 5);
    review.put("buyer", "private-buyer-name");
    review.put("comment", "A useful textbook.");
    review.put("reply", "Thank you!");
    review.put("helpful", 3);
    review.put("created_at", Instant.parse("2026-11-17T06:15:00Z").getEpochSecond());
    review.put("token", "secret-session-token");
    return review;
  }

  private static String reviewText(Row review) throws Exception {
    Method method = MarketplaceApp.class.getDeclaredMethod("publicReviewText", Row.class);
    method.setAccessible(true);
    return (String) method.invoke(new MarketplaceApp(), review);
  }

  private static void append(List<String> photos, List<String> names, List<File> files)
      throws Exception {
    Method method =
        MarketplaceApp.class.getDeclaredMethod(
            "appendListingPhotos", List.class, List.class, List.class);
    method.setAccessible(true);
    try {
      method.invoke(null, photos, names, files);
    } catch (InvocationTargetException error) {
      if (error.getCause() instanceof RuntimeException cause) throw cause;
      throw error;
    }
  }
}
