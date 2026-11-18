package com.hkust.marketplace;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Real SQLite checks for readable notification subjects and recipient isolation. */
class NotificationContextTest {
  @TempDir Path temp;
  private static final String PASSWORD = "Notification!2026";
  private static final String TITLE = "Campus telescope";
  private MarketplaceService service;
  private MarketplaceService.Session admin, seller, buyer, otherBuyer;
  private long sellerId, buyerId;
  private Path database;

  @BeforeEach
  void setUp() {
    database = temp.resolve("notification-context.db");
    service = new MarketplaceService(database, true);
    admin = service.login("admin@ust.hk", "AdminDemo!2026", "ADMIN");
    sellerId =
        service.register(
            "context-seller", "Context Seller", PASSWORD, PASSWORD, "SELLER", "", "", "");
    buyerId =
        service.register("context-buyer", "Context Buyer", PASSWORD, PASSWORD, "BUYER", "", "", "");
    service.register("other-context-buyer", "Other Buyer", PASSWORD, PASSWORD, "BUYER", "", "", "");
    seller = service.login("context-seller", PASSWORD, "SELLER");
    buyer = service.login("context-buyer", PASSWORD, "BUYER");
    otherBuyer = service.login("other-context-buyer", PASSWORD, "BUYER");
  }

  @AfterEach
  void tearDown() {
    service.close();
  }

  private long listing(boolean approve) {
    var input =
        new MarketplaceService.ListingInput(
            TITLE,
            "Electronics",
            "",
            "SELL",
            "USED",
            "Inspect the telescope at the library.",
            1000,
            0,
            "Library",
            ListingPhotoFixtures.one());
    long id = service.saveListing(seller, 0, sellerId, input, true, 0);
    if (approve)
      service.moderate(admin, id, true, "", service.detail(admin, id, false).number("revision"));
    return id;
  }

  private long request(long listingId) {
    return service.propose(
        buyer, listingId, new MarketplaceService.Terms(900, 0, 0), UUID.randomUUID().toString());
  }

  private Row notice(MarketplaceService.Session recipient, String category, long ref) {
    return service.notifications(recipient, false).stream()
        .filter(r -> r.is("category", category) && r.number("ref_id") == ref)
        .findFirst()
        .orElseThrow();
  }

  private long completedReview(long listingId) {
    long request = request(listingId);
    Row pending =
        service.requests(seller).stream()
            .filter(r -> r.number("id") == request)
            .findFirst()
            .orElseThrow();
    long deal = service.accept(seller, request, pending.number("revision"));
    service.complete(buyer, deal);
    return service.review(buyer, deal, 5, "Private original review text", true);
  }

  @Test
  void pendingAndRequestContextsBelongOnlyToTheirRecipients() {
    long listing = listing(false);
    Row submission = notice(admin, "LISTING_SUBMITTED", listing);
    assertEquals("Listing: " + TITLE + " (PENDING)", submission.text("context"));
    assertTrue(service.notifications(buyer, false).isEmpty());
    assertTrue(service.notifications(otherBuyer, false).isEmpty());
    service.moderate(
        admin, listing, true, "", service.detail(admin, listing, false).number("revision"));
    request(listing);
    Row incoming = notice(seller, "NEW_REQUEST", listing);
    assertEquals("Listing: " + TITLE + " (LIVE)", incoming.text("context"));
    assertFalse(incoming.containsKey("password_hash"));
    assertThrows(
        IllegalArgumentException.class,
        () -> service.notificationAction(otherBuyer, incoming.number("id"), "read"));
    assertTrue(service.notifications(otherBuyer, false).isEmpty());
  }

  @Test
  void removedListingContextRemainsAvailableInArchivedHistory() {
    long listing = listing(true);
    request(listing);
    service.removeListing(admin, listing, "Retain moderation history", true);
    Row removed = notice(buyer, "LISTING_REMOVED", listing);
    assertEquals("Listing: " + TITLE + " (REMOVED)", removed.text("context"));
    service.notificationAction(buyer, removed.number("id"), "archive");
    assertTrue(
        service.notifications(buyer, false).stream()
            .noneMatch(r -> r.number("id") == removed.number("id")));
    Row archived =
        service.notifications(buyer, true).stream()
            .filter(r -> r.number("id") == removed.number("id"))
            .findFirst()
            .orElseThrow();
    assertEquals(removed.text("context"), archived.text("context"));
  }

  @Test
  void reviewAndReplyContextDoesNotExposeAnonymousIdentityOrPrivateComment() {
    long listing = listing(true), review = completedReview(listing);
    Row received = notice(seller, "RATING_RECEIVED", review);
    assertEquals("Review for: " + TITLE + " (5 stars)", received.text("context"));
    assertFalse(received.text("context").contains("context-buyer"));
    assertFalse(received.text("context").contains("Private original review text"));
    service.reply(seller, review, "Thank you for your review.");
    assertEquals(received.text("context"), notice(buyer, "REVIEW_REPLY", review).text("context"));
    service.hideReview(admin, review, "Retain original record for moderation");
    assertEquals(
        received.text("context"), notice(seller, "RATING_RECEIVED", review).text("context"));
  }

  @Test
  void listingAndReviewReportContextsUseTheirTargetsAndCurrentResolutionState() {
    long listing = listing(true), review = completedReview(listing);
    service.report(buyer, listing, false, "Inspect this listing");
    long listingReport =
        service.reports(admin).stream()
            .filter(r -> r.get("listing_id") != null)
            .findFirst()
            .orElseThrow()
            .number("id");
    assertEquals(
        "Report: Listing for " + TITLE + " (PENDING)",
        notice(admin, "REPORT_UPDATE", listingReport).text("context"));
    service.resolveReport(admin, listingReport, false, "Listing verified");
    assertEquals(
        "Report: Listing for " + TITLE + " (DISMISSED)",
        notice(buyer, "REPORT_UPDATE", listingReport).text("context"));
    service.report(seller, review, true, "Inspect this review");
    long reviewReport =
        service.reports(admin).stream()
            .filter(r -> r.get("review_id") != null)
            .findFirst()
            .orElseThrow()
            .number("id");
    assertEquals(
        "Report: Review for " + TITLE + " (PENDING)",
        notice(admin, "REPORT_UPDATE", reviewReport).text("context"));
    service.resolveReport(admin, reviewReport, true, "Review moderated");
    assertEquals(
        "Report: Review for " + TITLE + " (REVIEWED)",
        notice(seller, "REPORT_UPDATE", reviewReport).text("context"));
  }

  @Test
  void accountNoticesResolveUsersForAdminsAndListingsForRequestParticipants() {
    long listing = listing(true);
    request(listing);
    service.accountStatus(admin, sellerId, "DEACTIVATED");
    assertEquals(
        "Account: Context Seller (@context-seller) (DEACTIVATED)",
        notice(admin, "ACCOUNT_UPDATE", sellerId).text("context"));
    assertEquals(
        "Listing: " + TITLE + " (LIVE)", notice(buyer, "ACCOUNT_UPDATE", listing).text("context"));
    service.accountStatus(admin, sellerId, "ACTIVE");
    seller = service.login("context-seller", PASSWORD, "SELLER");
    assertEquals(
        "Listing: " + TITLE + " (LIVE)", notice(seller, "ACCOUNT_UPDATE", listing).text("context"));
  }

  @Test
  void nullMissingOrUnrecognizedReferencesRemainReadableWithoutLookupFailure() {
    Database fixtures = new Database(database);
    fixtures.transaction(
        c -> {
          for (String category :
              List.of(
                  "NEW_REQUEST",
                  "RATING_RECEIVED",
                  "REPORT_UPDATE",
                  "ACCOUNT_UPDATE",
                  "ANNOUNCEMENT"))
            Database.execute(
                c,
                "INSERT INTO notifications(user_id,category,message,ref_id,urgent,created_at) VALUES(?,?,?,?,?,?)",
                buyerId,
                category,
                "Retained notification",
                category.equals("NEW_REQUEST") ? null : 999999L,
                category.equals("ANNOUNCEMENT") ? 1 : 0,
                Instant.now().getEpochSecond());
          return null;
        });
    List<Row> notices = service.notifications(buyer, false);
    assertEquals(5, notices.size());
    assertEquals(1, notices.getFirst().number("urgent"));
    assertTrue(notices.stream().allMatch(r -> r.is("context", "No related item")));
    assertTrue(service.notifications(otherBuyer, false).isEmpty());
  }

  @Test
  void revokedOrForgedSessionCannotReadAnyContext() {
    long listing = listing(true);
    request(listing);
    service.logout(seller);
    assertThrows(IllegalArgumentException.class, () -> service.notifications(seller, false));
    assertThrows(
        IllegalArgumentException.class,
        () ->
            service.notifications(new MarketplaceService.Session("forged-context-reader"), false));
  }
}
