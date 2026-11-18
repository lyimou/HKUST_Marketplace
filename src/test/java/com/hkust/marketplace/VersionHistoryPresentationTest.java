package com.hkust.marketplace;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.Gson;
import java.lang.reflect.Method;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class VersionHistoryPresentationTest {
  private final MarketplaceApp app = new MarketplaceApp();
  private final Gson json = new Gson();

  private Row present(Object before, Object after) throws Exception {
    Row version = new Row();
    version.put("id", 456);
    version.put("actor_id", 7);
    version.put("created_at", Instant.parse("2026-11-17T06:00:00Z").getEpochSecond());
    version.put("before_json", before instanceof String ? before : json.toJson(before));
    version.put("after_json", after instanceof String ? after : json.toJson(after));
    Method method = MarketplaceApp.class.getDeclaredMethod("versionPresentation", Row.class, Map.class);
    method.setAccessible(true);
    return (Row) method.invoke(app, version, Map.of(7L, "moderator (Campus Administrator)"));
  }

  private Map<String, Object> listing() {
    Map<String, Object> snapshot = new LinkedHashMap<>();
    snapshot.put("id", 8);
    snapshot.put("title", "Calculus book");
    snapshot.put("type", "SELL");
    snapshot.put("status", "LIVE");
    snapshot.put("price_cents", 8000);
    snapshot.put("duration_seconds", 0);
    snapshot.put("description", "First edition.\nEvery page is intact.");
    snapshot.put("photos", "[1 photos]");
    return snapshot;
  }

  @Test
  void creationSnapshotShowsActorDateAndReadableInitialValues() throws Exception {
    Row row = present(Map.of("photos", "[0 photos]"), listing());
    assertEquals("Created listing", row.text("changes"));
    assertEquals("moderator (Campus Administrator)", row.text("changed_by"));
    String details = row.text("change_details");
    assertTrue(details.contains("2026-11-17 14:00:00 (Hong Kong time)"));
    assertTrue(details.contains("Title\nBefore:\nNot recorded\nAfter:\nCalculus book"));
    assertTrue(details.contains("HK$80.00"));
    assertFalse(details.contains("Maximum lending duration"));
    assertTrue(details.contains("Status\nBefore:\nNot recorded\nAfter:\nLive"));
    assertTrue(details.contains("First edition.\nEvery page is intact."));
    assertFalse(row.containsKey("actor_id"));
    assertFalse(row.containsKey("before_json"));
    assertFalse(row.containsKey("after_json"));
  }

  @Test
  void editsShowOnlyChangedFieldsAndPreserveCompleteMultilineText() throws Exception {
    Map<String, Object> before = listing(), after = listing();
    String longDescription = "Useful details.\n".repeat(300);
    after.put("description", longDescription);
    after.put("price_cents", 12550);
    after.put("revision", 23);
    after.put("view_count", 100);
    after.put("rating", 4.8);
    Row row = present(before, after);
    assertEquals("Description, Price", row.text("changes"));
    String details = row.text("change_details");
    assertTrue(details.contains("Price\nBefore:\nHK$80.00\nAfter:\nHK$125.50"));
    assertTrue(details.contains(longDescription));
    assertFalse(details.contains("Revision"));
    assertFalse(details.contains("View count"));
    assertFalse(details.contains("Rating"));
  }

  @Test
  void loanLimitsUseDaysHoursMinutesAndSecondsInsteadOfRawSeconds() throws Exception {
    Map<String, Object> before = listing(), after = listing();
    before.put("type", "LEND");
    before.put("duration_seconds", 5);
    after.put("type", "LEND");
    after.put("duration_seconds", 7 * 86400 + 4 * 3600 + 65);
    Row row = present(before, after);
    assertEquals("Maximum lending duration", row.text("changes"));
    assertTrue(row.text("change_details").contains("0 days 0 hours 0 minutes 5 seconds"));
    assertTrue(row.text("change_details").contains("7 days 4 hours 1 minute 5 seconds"));
    assertFalse(row.text("change_details").contains("619265"));
  }

  @Test
  void timestampsAndStatusesUseEnglishLabelsAndHongKongTime() throws Exception {
    Map<String, Object> before = listing(), after = listing();
    before.put("status", "PENDING");
    before.put("posted_at", null);
    after.put("posted_at", Instant.parse("2026-11-17T07:30:00Z").getEpochSecond());
    Row row = present(before, after);
    assertEquals("Status, Posted", row.text("changes"));
    assertTrue(row.text("change_details").contains("Before:\nPending\nAfter:\nLive"));
    assertTrue(row.text("change_details").contains("2026-11-17 15:30:00 (Hong Kong time)"));
  }

  @Test
  void oldImageArraysAreCountedWithoutExposingContentsOrUnknownFields() throws Exception {
    Map<String, Object> before = listing(), after = listing();
    before.put("photos", List.of("PRIVATE_IMAGE_BASE64_A"));
    after.put("photos", json.toJson(List.of("PRIVATE_IMAGE_BASE64_A", "PRIVATE_IMAGE_BASE64_B")));
    after.put("password_hash", "PRIVATE_PASSWORD_HASH");
    after.put("token", "PRIVATE_SESSION_TOKEN");
    Row row = present(before, after);
    assertEquals("Photos", row.text("changes"));
    assertTrue(row.text("change_details").contains("Before:\n1 photo\nAfter:\n2 photos"));
    assertFalse(row.toString().contains("PRIVATE_"));
    assertTrue(row.text("change_details").contains("counts only"));
  }

  @Test
  void malformedLegacyJsonAndNonObjectSnapshotsHaveSafeReadableFallbacks() throws Exception {
    for (String bad : List.of("{broken PRIVATE_RAW_CONTENT", "[]", "null", "123")) {
      Row row = present(listing(), bad);
      assertEquals("Legacy snapshot unavailable", row.text("changes"));
      assertTrue(row.text("change_details").contains("cannot be read"));
      assertFalse(row.toString().contains("PRIVATE_RAW_CONTENT"));
    }
  }

  @Test
  void invalidPhotoMetadataNeverAppearsInTheOutput() throws Exception {
    Map<String, Object> before = listing(), after = listing();
    after.put("photos", "PRIVATE_IMAGE_BASE64_A");
    Row row = present(before, after);
    assertTrue(row.text("change_details").contains("Photo information unavailable"));
    assertFalse(row.toString().contains("PRIVATE_IMAGE_BASE64_A"));
  }

  @Test
  void metadataOnlyVersionsDoNotPretendThatListingContentChanged() throws Exception {
    Map<String, Object> before = listing(), after = listing();
    after.put("updated_at", 123);
    after.put("revision", 20);
    Row row = present(before, after);
    assertEquals("No recorded field changes", row.text("changes"));
    assertTrue(row.text("change_details").contains("No differences in the recorded listing fields."));
  }

  @Test
  void zeroPriceAndInapplicableFieldsAreNotLostOrMisrepresented() throws Exception {
    Map<String, Object> before = listing(), after = listing();
    after.put("price_cents", 0);
    Row freeSale = present(before, after);
    assertTrue(freeSale.text("change_details").contains("After:\nHK$0.00"));
    after.put("type", "GIVEAWAY");
    Row giveaway = present(before, after);
    assertTrue(giveaway.text("change_details").contains("Type\nBefore:\nSell\nAfter:\nGiveaway"));
    assertTrue(giveaway.text("change_details").contains("After:\nNot applicable"));
  }
}
