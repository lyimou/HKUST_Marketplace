package com.hkust.marketplace;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Method;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class ListingDetailPresentationTest {
  private final MarketplaceApp app = new MarketplaceApp();

  @Test
  void unpublishedPreviewsUseAPublicStatusWithoutChangingTheSavedRecord() throws Exception {
    for (String status : List.of("DRAFT", "PENDING", "REJECTED")) {
      Row listing = listing();
      listing.put("status", status);
      listing.put("reason", "Private administrator review note.");
      listing.put("posted_at", null);
      Row preview = (Row) invoke("buyerPreviewData", new Class<?>[] {Row.class}, listing);
      assertEquals("LIVE", preview.text("status"));
      assertFalse(preview.containsKey("reason"));
      assertNull(preview.get("posted_at"));
      assertEquals(status, listing.text("status"));
      assertEquals("Private administrator review note.", listing.text("reason"));
    }
  }

  @Test
  void publishedAvailabilityAndActualPostingDateAreRetainedInBothPreviewSources() throws Exception {
    for (String status : List.of("LIVE", "RESERVED", "SOLD", "LENT", "GIVEN", "REMOVED")) {
      Row listing = listing();
      listing.put("status", status);
      Row preview = (Row) invoke("buyerPreviewData", new Class<?>[] {Row.class}, listing);
      assertEquals(status, preview.text("status"));
      assertEquals(listing.get("posted_at"), preview.get("posted_at"));
      assertEquals("2026-11-17 14:15:00", posted(preview));
    }
  }

  @Test
  void unpublishedPostingTimeHasALiteralPlaceholderInsteadOfAnInventedCurrentDate() throws Exception {
    for (Object missing : new Object[] {null, "", 0L}) {
      Row listing = listing();
      listing.put("posted_at", missing);
      assertEquals("YYYY-MM-DD HH:mm:ss (after approval)", posted(listing));
      assertEquals(missing, listing.get("posted_at"));
    }
  }

  @Test
  void publicDetailsRetainUsefulContentWithoutModerationNotes() throws Exception {
    Row listing = listing();
    listing.put("type", "LEND");
    listing.put("duration_seconds", 7L * 86400 + 4L * 3600);
    listing.put("secondary_category", "Stationery");
    listing.put("bio", "Student textbook seller.");
    listing.put("reason", "Private moderation reason.");
    String text =
        (String) invoke("publicListingExtraDetails", new Class<?>[] {Row.class}, listing);
    assertTrue(text.contains("Secondary category: Stationery"));
    assertTrue(text.contains("Maximum loan: 7 days 4 hours"));
    assertTrue(text.contains("Seller bio: Student textbook seller."));
    assertFalse(text.contains("Moderation"));
    assertFalse(text.contains("Private moderation reason."));
    assertEquals("Private moderation reason.", listing.text("reason"));
  }

  @Test
  void administratorDetailsContainStoredDatesAndReferencesInAConsistentOrder() throws Exception {
    Row listing = listing();
    listing.put("created_at", timestamp() - 7200);
    listing.put("submitted_at", timestamp() - 3600);
    listing.put("updated_at", timestamp());
    listing.put("revision", 3);
    listing.put("seller_status", "ACTIVE");
    String text = record(listing, true);
    assertTrue(text.contains("Listing reference: #123"));
    assertTrue(text.contains("Seller username: textbook-seller"));
    assertTrue(text.contains("Seller account status: ACTIVE"));
    assertTrue(text.contains("Revision: 3"));
    assertTrue(text.contains("Created: 2026-11-17 12:15:00 (Hong Kong time)"));
    assertTrue(text.contains("Submitted: 2026-11-17 13:15:00 (Hong Kong time)"));
    assertTrue(text.contains("Last updated: 2026-11-17 14:15:00 (Hong Kong time)"));
    assertTrue(text.contains("Published: 2026-11-17 14:15:00 (Hong Kong time)"));
    assertTrue(text.contains("Photos: 0"));
    assertTrue(text.indexOf("Created:") < text.indexOf("Submitted:"));
    assertTrue(text.indexOf("Submitted:") < text.indexOf("Last updated:"));
    assertFalse(text.contains("password_hash"));
  }

  @Test
  void sellerStoredDetailsOmitInternalIdsAndMarkMissingDatesClearly() throws Exception {
    Row listing = listing();
    listing.put("posted_at", null);
    listing.put("deleted_at", timestamp());
    String text = record(listing, false);
    assertFalse(text.contains("#123"));
    assertFalse(text.contains("Revision:"));
    assertFalse(text.contains("Seller username:"));
    assertTrue(text.contains("Created: Not recorded"));
    assertTrue(text.contains("Submitted: Not recorded"));
    assertTrue(text.contains("Last updated: Not recorded"));
    assertTrue(text.contains("Published: Not yet published"));
    assertTrue(text.contains("Deleted: 2026-11-17 14:15:00 (Hong Kong time)"));
  }

  private String record(Row listing, boolean administrator) throws Exception {
    return (String)
        invoke("listingRecordMetadata", new Class<?>[] {Row.class, boolean.class}, listing, administrator);
  }

  private String posted(Row listing) throws Exception {
    return (String) invoke("postedTimeLabel", new Class<?>[] {Row.class}, listing);
  }

  private Object invoke(String name, Class<?>[] arguments, Object... values) throws Exception {
    Method method = MarketplaceApp.class.getDeclaredMethod(name, arguments);
    method.setAccessible(true);
    return method.invoke(app, values);
  }

  private static long timestamp() {
    return Instant.parse("2026-11-17T06:15:00Z").getEpochSecond();
  }

  private static Row listing() {
    Row listing = new Row();
    listing.put("id", 123L);
    listing.put("seller_username", "textbook-seller");
    listing.put("type", "SELL");
    listing.put("status", "LIVE");
    listing.put("posted_at", timestamp());
    listing.put("photos", "[]");
    return listing;
  }
}
