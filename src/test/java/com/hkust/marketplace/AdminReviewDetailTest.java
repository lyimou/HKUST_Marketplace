package com.hkust.marketplace;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.time.*;
import java.util.List;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Administrator inspection must preserve transaction history without exposing anonymous context.
 */
class AdminReviewDetailTest {
  @TempDir Path temp;
  private MarketplaceService service;
  private MarketplaceService.Session admin, seller, buyer, other;
  private long sellerId;
  private final MutableClock clock = new MutableClock();
  private static final String PASSWORD = "ReviewContext!2026";

  static class MutableClock extends Clock {
    long seconds = Instant.parse("2026-11-15T08:00:00Z").getEpochSecond();

    public ZoneId getZone() {
      return ZoneOffset.UTC;
    }

    public Clock withZone(ZoneId zone) {
      return this;
    }

    public Instant instant() {
      return Instant.ofEpochSecond(seconds);
    }
  }

  @BeforeEach
  void setup() {
    service = new MarketplaceService(temp.resolve("review-context.db"), clock, true);
    admin = service.login("admin@ust.hk", "AdminDemo!2026", "ADMIN");
    sellerId =
        service.register("contextseller", "Seller", PASSWORD, PASSWORD, "SELLER", "", "", "");
    service.register("contextbuyer", "Buyer", PASSWORD, PASSWORD, "BUYER", "", "", "");
    service.register("contextother", "Other", PASSWORD, PASSWORD, "BUYER", "", "", "");
    seller = service.login("contextseller", PASSWORD, "SELLER");
    buyer = service.login("contextbuyer", PASSWORD, "BUYER");
    other = service.login("contextother", PASSWORD, "BUYER");
  }

  @AfterEach
  void close() {
    service.close();
  }

  private MarketplaceService.ListingInput input(String type, String title, long price) {
    return new MarketplaceService.ListingInput(
        title,
        "Books",
        "",
        type,
        "USED",
        "Seller-supplied facts.",
        price,
        7 * 86400,
        "Library",
        ListingPhotoFixtures.one());
  }

  private long review(String type) {
    return review(type, 4, "Accurate description.", true);
  }

  private long review(String type, int score, String comment, boolean anonymous) {
    long item =
        service.saveListing(seller, 0, sellerId, input(type, "Context textbook", 9900), true, 0);
    service.moderate(admin, item, true, "", service.detail(admin, item, false).number("revision"));
    long request =
        service.propose(
            buyer,
            item,
            new MarketplaceService.Terms(7500, clock.seconds + 10, clock.seconds + 30),
            "context-" + type);
    long deal = service.accept(seller, request, 1);
    if (type.equals("LEND")) clock.seconds += 11;
    service.complete(buyer, deal);
    return service.review(buyer, deal, score, comment, anonymous);
  }

  @ParameterizedTest
  @ValueSource(strings = {"SELL", "LEND", "GIVEAWAY"})
  void joinsTheCorrectAgreedDealAndKeepsPublicAnonymity(String type) {
    long id = review(type);
    Row detail = service.adminReviewDetail(admin, id);
    assertEquals("Context textbook", detail.text("listing_title"));
    assertEquals(type, detail.text("listing_type"));
    assertEquals("contextbuyer", detail.text("buyer"));
    assertEquals("contextseller", detail.text("seller"));
    assertEquals(1, detail.number("anonymous"));
    assertTrue(detail.number("deal_id") > 0);
    assertTrue(detail.number("listing_id") > 0);
    assertEquals(type.equals("LEND") ? "RETURNED" : "COMPLETED", detail.text("deal_status"));
    assertTrue(detail.number("deal_completed_at") > 0);
    if (type.equals("SELL")) assertEquals(7500, detail.number("deal_price_cents"));
    if (type.equals("LEND"))
      assertEquals(20, detail.number("deal_end_at") - detail.number("deal_start_at"));
    Row publicReview = service.reviews(other, sellerId, false).getFirst();
    assertEquals("Anonymous", publicReview.text("buyer"));
    assertFalse(publicReview.containsKey("deal_id"));
    assertFalse(publicReview.containsKey("buyer_id"));
    assertFalse(publicReview.containsKey("listing_title"));
  }

  @Test
  void contextSurvivesHiddenReviewAndSoftDeletedParticipants() {
    long id = review("SELL");
    service.reply(seller, id, "Thank you for your feedback.");
    service.report(seller, id, true, "Please inspect this review");
    long report = service.reports(admin).getFirst().number("id");
    assertEquals("VISIBLE", service.reports(admin).getFirst().text("target_status"));
    service.hideReview(admin, id, "Moderated feedback.");
    assertEquals("HIDDEN", service.reports(admin).getFirst().text("target_status"));
    assertThrows(IllegalArgumentException.class,
        () -> service.resolveReport(admin, report, true, "Do not hide a second time"));
    service.decideReport(admin, report, MarketplaceService.ReportDecision.REVIEW_ONLY, "Already hidden");
    assertEquals("REVIEWED", service.reports(admin).getFirst().text("status"));
    long buyerId = service.profile(buyer).number("id");
    service.accountStatus(admin, buyerId, "DELETED");
    service.accountStatus(admin, sellerId, "DELETED");
    Row detail = service.adminReviewDetail(admin, id);
    assertEquals(1, detail.number("hidden"));
    assertEquals("contextbuyer", detail.text("buyer"));
    assertEquals("contextseller", detail.text("seller"));
    assertEquals("Thank you for your feedback.", detail.text("reply"));
    assertEquals("COMPLETED", detail.text("deal_status"));
    assertEquals(7500, detail.number("deal_price_cents"));
    assertEquals("Context textbook", detail.text("listing_title"));
  }

  @Test
  void laterListingEditsDoNotReplaceTheAgreedPrice() {
    long id = review("SELL");
    Row before = service.adminReviewDetail(admin, id);
    long item = before.number("listing_id");
    service.saveListing(
        admin,
        item,
        sellerId,
        input("SELL", "Updated textbook title", 12345),
        false,
        service.detail(admin, item, false).number("revision"));
    Row detail = service.adminReviewDetail(admin, id);
    assertEquals("Updated textbook title", detail.text("listing_title"));
    assertEquals(7500, detail.number("deal_price_cents"));
    assertEquals(before.number("deal_id"), detail.number("deal_id"));
  }

  @Test
  void onlyAnActiveAdministratorMayInspectPrivateContext() {
    long id = review("SELL");
    for (var denied : List.of(buyer, seller, other, new MarketplaceService.Session("invalid")))
      assertThrows(IllegalArgumentException.class, () -> service.adminReviewDetail(denied, id));
    assertThrows(IllegalArgumentException.class, () -> service.adminReviewDetail(null, id));
    assertThrows(IllegalArgumentException.class, () -> service.adminReviewDetail(admin, 999999));
    service.logout(admin);
    assertThrows(IllegalArgumentException.class, () -> service.adminReviewDetail(admin, id));
  }

  @Test
  void recentAndHelpfulSortDifferAndVotesAreSpecificToTheSignedInBuyer() {
    long older = review("SELL", 5, "Older review", true);
    long newer = review("GIVEAWAY", 3, "Newer review", false);
    assertEquals(List.of(newer, older), service.reviews(other, sellerId, false).stream()
        .map(row -> row.number("id")).toList());
    service.helpful(other, older);
    service.helpful(other, older);
    List<Row> helpful = service.reviews(other, sellerId, true);
    assertEquals(List.of(older, newer), helpful.stream().map(row -> row.number("id")).toList());
    assertEquals(1, helpful.getFirst().number("helpful"));
    assertEquals(1, helpful.getFirst().number("voted_helpful"));
    assertEquals(0, helpful.getFirst().number("own_review"));
    Row writtenByBuyer = service.reviews(buyer, sellerId, true).getFirst();
    assertEquals(0, writtenByBuyer.number("voted_helpful"));
    assertEquals(1, writtenByBuyer.number("own_review"));
    assertEquals("Anonymous", writtenByBuyer.text("buyer"));
    assertFalse(writtenByBuyer.containsKey("buyer_id"));
    assertThrows(IllegalArgumentException.class, () -> service.helpful(buyer, older));
  }

  @Test
  void directModerationRemovesOnlyTheSelectedReviewAndUpdatesThePublicAverage() {
    long retained = review("SELL", 5, "Keep this review", true);
    long hidden = review("GIVEAWAY", 3, "Hide this review", false);
    long item = service.adminReviewDetail(admin, retained).number("listing_id");

    assertEquals("4.0", service.detail(buyer, item, false).text("rating"));
    assertThrows(IllegalArgumentException.class, () -> service.hideReview(admin, hidden, " "));
    service.hideReview(admin, hidden, "Inappropriate content");
    assertThrows(IllegalArgumentException.class, () -> service.hideReview(admin, hidden, "Already done"));
    assertEquals(1, service.adminReviewDetail(admin, hidden).number("hidden"));
    assertEquals(0, service.adminReviewDetail(admin, retained).number("hidden"));
    for (var viewer : List.of(seller, other))
      assertEquals(List.of(retained), service.reviews(viewer, sellerId, false).stream()
          .map(row -> row.number("id")).toList());
    assertEquals("5.0", service.detail(buyer, item, false).text("rating"));
    assertThrows(IllegalArgumentException.class, () -> service.reply(seller, hidden, "Stale reply"));
    assertThrows(IllegalArgumentException.class, () -> service.helpful(other, hidden));
  }
}
