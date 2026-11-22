package com.hkust.marketplace;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.*;
import java.sql.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class MarketplaceServiceTest {
  @TempDir Path temp;
  MarketplaceService service;
  MarketplaceService.Session admin, seller, buyer, buyer2;
  MutableClock clock;
  long sellerId, buyerId, buyer2Id;
  static final String PASS = "CorrectHorse!2026";

  static final class MutableClock extends Clock {
    long seconds = Instant.parse("2026-11-04T06:00:00Z").getEpochSecond();

    @Override
    public ZoneId getZone() {
      return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zone) {
      return this;
    }

    @Override
    public Instant instant() {
      return Instant.ofEpochSecond(seconds);
    }
  }

  @BeforeEach
  void setup() {
    clock = new MutableClock();
    service = new MarketplaceService(temp.resolve("market.db"), clock, true);
    admin = service.login("admin@ust.hk", "AdminDemo!2026", "ADMIN");
    sellerId = service.register("seller", "Seller", PASS, PASS, "SELLER", "", "", "");
    buyerId = service.register("buyer", "Buyer", PASS, PASS, "BUYER", "", "", "");
    buyer2Id = service.register("buyer2", "Buyer 2", PASS, PASS, "BUYER", "", "", "");
    seller = service.login("seller", PASS, "SELLER");
    buyer = service.login("buyer", PASS, "BUYER");
    buyer2 = service.login("buyer2", PASS, "BUYER");
  }

  @AfterEach
  void close() {
    service.close();
  }

  MarketplaceService.ListingInput input(String type) {
    return new MarketplaceService.ListingInput(
        "Campus item",
        "Books",
        "",
        type,
        "USED",
        "Honest item description",
        1000,
        2592000,
        "Library",
        ListingPhotoFixtures.one());
  }

  long listing(String type) {
    long id = service.saveListing(seller, 0, sellerId, input(type), true, 0);
    Row l = service.detail(admin, id, false);
    service.moderate(admin, id, true, "", l.number("revision"));
    return id;
  }

  private long browseListing(String title, String type, long price) {
    MarketplaceService.ListingInput fixture =
        new MarketplaceService.ListingInput(
            title,
            "Books",
            "Stationery",
            type,
            "USED",
            "For campus use",
            price,
            86400,
            "Library",
            ListingPhotoFixtures.one());
    long id = service.saveListing(seller, 0, sellerId, fixture, true, 0);
    service.moderate(admin, id, true, "", service.detail(admin, id, false).number("revision"));
    return id;
  }

  private List<Long> browseMatches(
      MarketplaceService.ListingSearchField field, String term, Long minimum, Long maximum) {
    return service.browseListings(
            buyer,
            "all",
            new MarketplaceService.BrowseFilters(field, term, null, null, null, null, minimum, maximum))
        .stream()
        .map(row -> row.number("id"))
        .toList();
  }

  @Test
  void buyerPriceBoundsOnlyApplyToSales() {
    long affordable = browseListing("Exam guide", "SELL", 1000);
    long expensive = browseListing("Lecture notes", "SELL", 2000);
    browseListing("Library textbook", "LEND", 0);
    browseListing("Spare notebook", "GIVEAWAY", 0);
    MarketplaceService.ListingSearchField all = MarketplaceService.ListingSearchField.TITLE_OR_SELLER;
    assertEquals(4, browseMatches(all, "", null, null).size());
    assertEquals(List.of(affordable), browseMatches(all, "", null, 1000L));
    assertEquals(List.of(expensive), browseMatches(all, "", 2000L, null));
  }

  @Test
  void buyerListingSearchCanRestrictTheField() {
    long books = browseListing("Books for class", "SELL", 1000);
    browseListing("Lecture notes", "SELL", 2000);
    MarketplaceService.ListingSearchField title = MarketplaceService.ListingSearchField.TITLE;
    MarketplaceService.ListingSearchField seller = MarketplaceService.ListingSearchField.SELLER;
    MarketplaceService.ListingSearchField all = MarketplaceService.ListingSearchField.TITLE_OR_SELLER;
    assertEquals(List.of(books), browseMatches(title, "BOoks", null, null));
    assertTrue(browseMatches(title, "seller", null, null).isEmpty());
    assertTrue(browseMatches(seller, "books", null, null).isEmpty());
    assertEquals(2, browseMatches(seller, "seller", null, null).size());
    assertEquals(2, browseMatches(all, "seller", null, null).size());
  }

  long request(long listing, MarketplaceService.Session session) {
    return service.propose(
        session,
        listing,
        new MarketplaceService.Terms(900, clock.seconds + 60, clock.seconds + 120),
        UUID.randomUUID().toString());
  }

  Row req(long id) {
    return service.requests(seller).stream()
        .filter(r -> r.number("id") == id)
        .findFirst()
        .orElseThrow();
  }

  long accept(long id) {
    return service.accept(seller, id, req(id).number("revision"));
  }

  long count(String table) throws Exception {
    try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + temp.resolve("market.db"));
        Statement s = c.createStatement();
        ResultSet r = s.executeQuery("SELECT count(*) FROM " + table)) {
      r.next();
      return r.getLong(1);
    }
  }

  @Test
  void passwordsRolesAndGlobalUniqueness() {
    assertThrows(
        IllegalArgumentException.class,
        () -> service.register("SELLER", "X", PASS, PASS, "BUYER", "", "", ""));
    assertThrows(
        IllegalArgumentException.class,
        () -> service.register("admin2", "X", PASS, PASS, "ADMIN", "", "", ""));
    assertThrows(
        IllegalArgumentException.class,
        () -> service.register("weak", "X", "short", "short", "BUYER", "", "", ""));
    assertThrows(IllegalArgumentException.class, () -> service.login("buyer", PASS, "SELLER"));
    assertThrows(IllegalArgumentException.class, () -> service.users(buyer));
    assertThrows(
        IllegalArgumentException.class,
        () -> service.saveListing(buyer, 0, sellerId, input("SELL"), true, 0));
    assertThrows(
        IllegalArgumentException.class,
        () -> service.profile(new MarketplaceService.Session("forged")));
    assertEquals("BUYER", service.profile(buyer).text("role"));
  }

  @Test
  void hashesAreSaltedAndNoPlaintext() throws Exception {
    String a = Passwords.hash(PASS), b = Passwords.hash(PASS);
    assertNotEquals(a, b);
    assertTrue(Passwords.matches(PASS, a));
    assertFalse(Passwords.matches("wrong", a));
    assertFalse(a.contains(PASS));
    try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + temp.resolve("market.db"));
        Statement s = c.createStatement();
        ResultSet r = s.executeQuery("SELECT password_hash FROM users")) {
      while (r.next()) assertTrue(r.getString(1).startsWith("pbkdf2$"));
    }
  }

  @Test
  void registrationAndProfileValidation() {
    assertThrows(
        IllegalArgumentException.class,
        () -> service.register("bad user", "Name", PASS, PASS, "BUYER", "", "", ""));
    assertThrows(
        IllegalArgumentException.class,
        () -> service.register("blank", "", PASS, PASS, "BUYER", "", "", ""));
    assertThrows(
        IllegalArgumentException.class,
        () -> service.register("mismatch", "Name", PASS, "wrong", "BUYER", "", "", ""));
    assertThrows(
        IllegalArgumentException.class,
        () -> service.updateProfile(buyer, "wrong", "Changed", "", "", "", "", "", ""));
    assertEquals("Buyer", service.profile(buyer).text("full_name"));
    service.updateProfile(buyer, PASS, "New Name", "Hall I", "", "", "", "", "");
    assertEquals("New Name", service.profile(buyer).text("full_name"));
  }

  @Test
  void selfServiceProfileUpdatesOnlyRoleSpecificFields() {
    service.updateProfile(buyer, PASS, "Updated Buyer", "Hall I", "Bio", "Atrium", "", "", "");
    Row buyerProfile = service.profile(buyer);
    assertEquals("Hall I", buyerProfile.text("residence"));
    assertEquals("", buyerProfile.text("bio"));
    assertEquals("", buyerProfile.text("location"));

    service.updateProfile(seller, PASS, "Updated Seller", "Hall I", "Bio", "Atrium", "", "", "");
    Row sellerProfile = service.profile(seller);
    assertEquals("", sellerProfile.text("residence"));
    assertEquals("Bio", sellerProfile.text("bio"));
    assertEquals("Atrium", sellerProfile.text("location"));

    service.updateProfile(
        admin, "AdminDemo!2026", "Updated Admin", "Hall I", "Bio", "Atrium", "", "", "");
    Row adminProfile = service.profile(admin);
    assertEquals("Updated Admin", adminProfile.text("full_name"));
    assertEquals("", adminProfile.text("residence"));
    assertEquals("", adminProfile.text("bio"));
    assertEquals("", adminProfile.text("location"));
  }

  @Test
  void registrationStoresOnlyTheOptionalFieldsForTheSelectedRole() {
    service.register(
        "optionalbuyer", "Optional Buyer", PASS, PASS, "BUYER", "Hall V", "Seller bio", "Library");
    Row registeredBuyer = service.profile(service.login("optionalbuyer", PASS, "BUYER"));
    assertEquals("Hall V", registeredBuyer.text("residence"));
    assertEquals("", registeredBuyer.text("bio"));
    assertEquals("", registeredBuyer.text("location"));

    service.register(
        "optionalseller", "Optional Seller", PASS, PASS, "SELLER", "Hall V", "Book seller", "Library");
    Row registeredSeller = service.profile(service.login("optionalseller", PASS, "SELLER"));
    assertEquals("", registeredSeller.text("residence"));
    assertEquals("Book seller", registeredSeller.text("bio"));
    assertEquals("Library", registeredSeller.text("location"));
  }

  @Test
  void passwordChangeRevokesEverySession() {
    var second = service.login("buyer", PASS, "BUYER");
    service.updateProfile(
        buyer, PASS, "Buyer", "", "", "", "", "AnotherSecure!2026", "AnotherSecure!2026");
    assertThrows(IllegalArgumentException.class, () -> service.profile(buyer));
    assertThrows(IllegalArgumentException.class, () -> service.profile(second));
    assertNotNull(service.login("buyer", "AnotherSecure!2026", "BUYER"));
  }

  @Test
  void expiredSessionsCannotReadOrExport() {
    clock.seconds += 28801;
    assertThrows(IllegalArgumentException.class, () -> service.deals(buyer));
    assertThrows(
        IllegalArgumentException.class, () -> service.statistics(seller, 0, Long.MAX_VALUE, false));
  }

  @Test
  void draftsApprovalAndFollowers() {
    service.saveAssociation(buyer, "follow", "" + sellerId, true);
    long id = service.saveListing(seller, 0, sellerId, input("SELL"), false, 0);
    assertTrue(service.listings(buyer, "all").isEmpty());
    Row draft = service.detail(seller, id, false);
    service.saveListing(seller, id, sellerId, input("SELL"), true, draft.number("revision"));
    assertTrue(service.listings(buyer, "following").isEmpty());
    Row pending = service.detail(admin, id, false);
    service.moderate(admin, id, true, "", pending.number("revision"));
    assertEquals(1, service.listings(buyer, "following").size());
    assertEquals(
        1,
        service.notifications(buyer, false).stream()
            .filter(r -> r.is("category", "FOLLOWED_SELLER_LISTING"))
            .count());
    assertThrows(
        IllegalArgumentException.class,
        () -> service.moderate(admin, id, true, "", pending.number("revision")));
    assertFalse(service.versions(admin, id).isEmpty());
  }

  @Test
  void listingValidationAndStaleEditor() {
    long id = listing("SELL");
    Row before = service.detail(seller, id, false);
    var bad =
        new MarketplaceService.ListingInput(
            "Title", "Books", "Books", "SELL", "USED", "Description", 100, 0, "Library", List.of());
    assertThrows(
        IllegalArgumentException.class,
        () -> service.saveListing(seller, id, sellerId, bad, false, before.number("revision")));
    service.saveListing(seller, id, sellerId, input("SELL"), false, before.number("revision"));
    assertEquals("PENDING", service.detail(seller, id, false).text("status"));
    assertThrows(
        IllegalArgumentException.class,
        () ->
            service.saveListing(
                seller, id, sellerId, input("SELL"), false, before.number("revision")));
  }

  @Test
  void viewCountsPerOpeningButNotPreview() {
    long id = listing("SELL");
    service.detail(buyer, id, true);
    service.detail(buyer, id, true);
    service.detail(buyer, id, false);
    service.detail(seller, id, true);
    assertEquals(2, service.detail(admin, id, false).number("view_count"));
    assertEquals(
        2,
        service.statistics(seller, 0, Long.MAX_VALUE, false).stream()
            .filter(r -> r.is("metric", "Views"))
            .mapToLong(r -> r.number("value"))
            .sum());
  }

  @Test
  void privateChatsWithoutOfferAndIdempotentMessages() throws Exception {
    long id = listing("SELL"), thread = service.openChat(buyer, id, buyerId);
    assertEquals(thread, service.openChat(buyer, id, buyerId));
    service.sendMessage(buyer, thread, "Hello textbook", "key");
    service.sendMessage(buyer, thread, "Hello textbook", "key");
    assertEquals(1, service.messages(seller, thread, "textbook").size());
    assertEquals(1, count("threads"));
    assertThrows(IllegalArgumentException.class, () -> service.messages(buyer2, thread, ""));
    assertThrows(IllegalArgumentException.class, () -> service.messages(admin, thread, ""));
    assertThrows(
        IllegalArgumentException.class, () -> service.sendMessage(buyer2, thread, "bad", "other"));
  }

  @Test
  void proposalRetryDoesNotDuplicateEffects() throws Exception {
    long id = listing("SELL");
    var terms = new MarketplaceService.Terms(0, 0, 0);
    long first = service.propose(buyer, id, terms, "once");
    long notifications = count("notifications");
    assertEquals(first, service.propose(buyer, id, terms, "once"));
    assertEquals(1, count("requests"));
    assertEquals(1, count("messages"));
    assertEquals(notifications, count("notifications"));
  }

  @Test
  void concurrentGiveawayHasExactlyOneWinner() throws Exception {
    long id = listing("GIVEAWAY");
    try (var secondService = new MarketplaceService(temp.resolve("market.db"), clock, true);
        var pool = Executors.newFixedThreadPool(2)) {
      CountDownLatch start = new CountDownLatch(1);
      List<Future<Boolean>> outcomes =
          List.of(
              pool.submit(
                  () -> {
                    start.await();
                    try {
                      request(id, buyer);
                      return true;
                    } catch (IllegalArgumentException e) {
                      return false;
                    }
                  }),
              pool.submit(
                  () -> {
                    start.await();
                    try {
                      secondService.propose(
                          buyer2, id, new MarketplaceService.Terms(0, 0, 0), "race");
                      return true;
                    } catch (IllegalArgumentException e) {
                      return false;
                    }
                  }));
      start.countDown();
      int won = 0;
      for (var f : outcomes) if (f.get()) won++;
      assertEquals(1, won);
      assertEquals(1, count("requests"));
      assertEquals("RESERVED", service.detail(admin, id, false).text("status"));
    }
  }

  @Test
  void giveawayWithdrawalReleasesReservation() {
    long id = listing("GIVEAWAY"), r = request(id, buyer);
    service.declineOrWithdraw(buyer, r, req(r).number("revision"));
    assertEquals("LIVE", service.detail(admin, id, false).text("status"));
    long second = request(id, buyer2);
    long deal = accept(second);
    assertEquals("GIVEN", service.detail(admin, id, false).text("status"));
    assertThrows(
        IllegalArgumentException.class,
        () -> service.declineOrWithdraw(buyer2, second, req(second).number("revision")));
    service.complete(buyer2, deal);
    assertEquals("COMPLETED", service.deals(buyer2).getFirst().text("status"));
  }

  @Test
  void sellerCannotAcceptOwnCounterAndSnapshotsStayImmutable() {
    long id = listing("SELL"), r = request(id, buyer);
    service.counter(seller, r, new MarketplaceService.Terms(1500, 0, 0), req(r).number("revision"));
    long old = req(r).number("revision");
    assertThrows(IllegalArgumentException.class, () -> service.accept(seller, r, old));
    service.counter(seller, r, new MarketplaceService.Terms(1600, 0, 0), old);
    assertThrows(IllegalArgumentException.class, () -> service.accept(buyer, r, old));
    long deal = service.accept(buyer, r, req(r).number("revision"));
    assertEquals(1600, service.deals(buyer).getFirst().number("price_cents"));
    long thread = service.openChat(buyer, id, buyerId);
    assertEquals(3, service.messages(buyer, thread, "").size());
    assertEquals(1, service.messages(buyer, thread, "15.00").size());
    assertThrows(
        IllegalArgumentException.class, () -> service.accept(buyer, r, req(r).number("revision")));
    service.complete(buyer, deal);
    assertThrows(IllegalArgumentException.class, () -> service.complete(buyer, deal));
  }

  @Test
  void acceptingSaleCancelsCompetingRequests() {
    long id = listing("SELL"), r = request(id, buyer), other = request(id, buyer2);
    accept(r);
    assertEquals("CANCELLED", req(other).text("status"));
    assertEquals("SOLD", service.detail(admin, id, false).text("status"));
    assertThrows(IllegalArgumentException.class, () -> request(id, buyer2));
    assertThrows(
        IllegalArgumentException.class, () -> service.removeListing(seller, id, "delete", true));
  }

  @Test
  void openSaleOfferLimitIsFive() {
    for (int i = 0; i < 5; i++) request(listing("SELL"), buyer);
    long extra = listing("SELL");
    assertThrows(IllegalArgumentException.class, () -> request(extra, buyer));
    Row first = service.requests(buyer).getFirst();
    service.declineOrWithdraw(buyer, first.number("id"), first.number("revision"));
    assertDoesNotThrow(() -> request(extra, buyer));
  }

  @Test
  void borrowDatesAndAcceptanceRechecked() {
    long id = listing("LEND");
    assertThrows(
        IllegalArgumentException.class,
        () ->
            service.propose(
                buyer,
                id,
                new MarketplaceService.Terms(0, clock.seconds + 5, clock.seconds + 9),
                "short"));
    assertThrows(
        IllegalArgumentException.class,
        () ->
            service.propose(
                buyer,
                id,
                new MarketplaceService.Terms(0, clock.seconds - 1, clock.seconds + 60),
                "past"));
    long r = request(id, buyer);
    clock.seconds += 61;
    assertThrows(IllegalArgumentException.class, () -> accept(r));
    assertEquals("LIVE", service.detail(admin, id, false).text("status"));
  }

  @Test
  void borrowingFiveSecondsAndNormalModeMinimum() {
    long id = listing("LEND");
    long r =
        service.propose(
            buyer,
            id,
            new MarketplaceService.Terms(0, clock.seconds + 10, clock.seconds + 15),
            "five");
    accept(r);
    try (var normal = new MarketplaceService(temp.resolve("market.db"), clock, false)) {
      long second = listing("LEND");
      assertThrows(
          IllegalArgumentException.class,
          () ->
              normal.propose(
                  buyer,
                  second,
                  new MarketplaceService.Terms(0, clock.seconds + 10, clock.seconds + 15),
                  "normal"));
      assertEquals(7200, normal.minimumBorrowSeconds());
    }
  }

  @Test
  void activeBorrowQuotaCheckedAgainAtAcceptance() {
    List<Long> requests = new ArrayList<>();
    for (int i = 0; i < 6; i++) requests.add(request(listing("LEND"), buyer));
    for (int i = 0; i < 5; i++) accept(requests.get(i));
    assertThrows(IllegalArgumentException.class, () -> accept(requests.get(5)));
  }

  @Test
  void offlineReminderAutoReturnAndRestartCatchup() throws Exception {
    long id = listing("LEND"), r = request(id, buyer);
    accept(r);
    service.logout(buyer);
    clock.seconds += 111;
    service.runMaintenance();
    long afterReminder = count("notifications");
    service.runMaintenance();
    assertEquals(afterReminder, count("notifications"));
    assertEquals("LENT", service.detail(admin, id, false).text("status"));
    clock.seconds += 20;
    try (var restarted = new MarketplaceService(temp.resolve("market.db"), clock, true)) {
      restarted.runMaintenance();
      assertEquals("LIVE", restarted.detail(admin, id, false).text("status"));
      assertEquals("RETURNED", restarted.deals(seller).getFirst().text("status"));
      long afterReturn = count("notifications");
      restarted.runMaintenance();
      assertEquals(afterReturn, count("notifications"));
    }
  }

  @Test
  void deletionPreservesAcceptedDealAndChatAndNeverResurrects() {
    long id = listing("LEND"),
        r = request(id, buyer),
        deal = accept(r),
        thread = service.openChat(buyer, id, buyerId);
    service.sendMessage(seller, thread, "Historical chat", "persist");
    service.accountStatus(admin, sellerId, "DELETED");
    assertEquals("ACTIVE", service.deals(buyer).getFirst().text("status"));
    assertTrue(service.listings(buyer, "all").isEmpty());
    assertThrows(IllegalArgumentException.class, () -> service.profile(seller));
    assertEquals(1, service.messages(buyer, thread, "Historical").size());
    clock.seconds += 200;
    service.runMaintenance();
    assertEquals("RETURNED", service.deals(buyer).getFirst().text("status"));
    assertNotEquals("LIVE", service.detail(buyer, id, false).text("status"));
    assertThrows(
        IllegalArgumentException.class, () -> service.accountStatus(admin, sellerId, "ACTIVE"));
  }

  @Test
  void listingRemovalNotifiesOnlyActiveRequestBuyers() {
    long id = listing("SELL"), r = request(id, buyer);
    service.openChat(buyer2, id, buyer2Id);
    long before = service.notifications(buyer2, false).size();
    service.removeListing(admin, id, "Unsafe content", false);
    assertEquals("CANCELLED", req(r).text("status"));
    assertEquals(before, service.notifications(buyer2, false).size());
    assertTrue(
        service.notifications(buyer, false).stream()
            .anyMatch(n -> n.is("category", "LISTING_REMOVED")));
    assertEquals("REMOVED", service.detail(buyer, id, true).text("status"));
  }

  @Test
  void reviewEligibilityAnonymityHelpfulAndModeration() {
    long id = listing("SELL"), deal = accept(request(id, buyer));
    assertThrows(
        IllegalArgumentException.class, () -> service.review(buyer, deal, 5, "Great", false));
    service.complete(buyer, deal);
    long review = service.review(buyer, deal, 5, "Great seller", true);
    assertThrows(
        IllegalArgumentException.class, () -> service.review(buyer, deal, 4, "Again", false));
    Row publicReview = service.reviews(buyer2, sellerId, false).getFirst();
    assertEquals("Anonymous", publicReview.text("buyer"));
    assertFalse(publicReview.containsKey("buyer_id"));
    assertEquals("buyer", service.reviews(admin, sellerId, false).getFirst().text("buyer"));
    service.helpful(buyer2, review);
    service.helpful(buyer2, review);
    assertEquals(1, service.reviews(buyer2, sellerId, true).getFirst().number("helpful"));
    service.reply(seller, review, "Thank you");
    assertTrue(
        service.notifications(buyer, false).stream()
            .anyMatch(n -> n.is("category", "REVIEW_REPLY")));
    service.hideReview(admin, review, "Inappropriate");
    assertTrue(service.reviews(buyer2, sellerId, false).isEmpty());
    assertEquals("0", service.detail(buyer, id, false).text("rating"));
    assertEquals(1, service.reviews(admin, sellerId, false).size());
  }

  @Test
  void reportsRequireReasonsAndResolutionIsOneTime() {
    long id = listing("SELL");
    assertThrows(IllegalArgumentException.class, () -> service.report(buyer, id, false, ""));
    service.report(buyer, id, false, "Misleading description");
    long report = service.reports(admin).getFirst().number("id");
    service.report(buyer2, id, false, "Related concern");
    long second = service.reports(admin).getFirst().number("id");
    assertEquals("LIVE", service.detail(buyer, id, false).text("status"));
    service.resolveReport(admin, report, true, "Confirmed misleading");
    assertEquals("REMOVED", service.detail(admin, id, false).text("status"));
    assertThrows(
        IllegalArgumentException.class,
        () -> service.resolveReport(admin, report, false, "Changed mind"));
    assertEquals("REMOVED", reportRecord(second).text("target_status"));
    assertThrows(IllegalArgumentException.class,
        () -> service.resolveReport(admin, second, true, "Duplicate takedown"));
    service.resolveReport(admin, second, false, "The second allegation is unsupported");
    assertEquals("DISMISSED", reportRecord(second).text("status"));
    assertEquals("Confirmed misleading", service.detail(admin, id, false).text("reason"));
  }

  @ParameterizedTest
  @ValueSource(booleans = {false, true})
  void listingRemovalDisablesFurtherModerationWithoutResolvingItsReport(boolean deleted) {
    long listing = listing("SELL");
    service.report(buyer, listing, false, "The listing is misleading");
    long reportId = service.reports(admin).getFirst().number("id");
    assertEquals("LIVE", reportRecord(reportId).text("target_status"));
    assertThrows(IllegalArgumentException.class, () -> service.decideReport(admin, reportId,
        MarketplaceService.ReportDecision.REVIEW_ONLY, "Cannot take a shortcut"));

    service.removeListing(admin, listing, "Removed from All listings", deleted);
    Row pending = reportRecord(reportId);
    assertEquals("PENDING", pending.text("status"));
    assertEquals(deleted ? "DELETED" : "REMOVED", pending.text("target_status"));
    Row originalRemoval = service.detail(admin, listing, false);
    int versions = service.versions(admin, listing).size();
    int sellerNotices = service.notifications(seller, false).size();
    int reporterNotices = service.notifications(buyer, false).size();

    assertThrows(IllegalArgumentException.class,
        () -> service.resolveReport(admin, reportId, true, "Do not replace the removal reason"));
    assertEquals("PENDING", reportRecord(reportId).text("status"));
    assertEquals(reporterNotices, service.notifications(buyer, false).size());
    service.decideReport(admin, reportId, MarketplaceService.ReportDecision.REVIEW_ONLY,
        "Checked the evidence; the target was already removed");

    Row reviewed = reportRecord(reportId);
    assertEquals("REVIEWED", reviewed.text("status"));
    assertEquals("Checked the evidence; the target was already removed", reviewed.text("resolution"));
    assertEquals(service.profile(admin).number("id"), reviewed.number("handler_id"));
    assertEquals(clock.seconds, reviewed.number("resolved_at"));
    assertEquals(originalRemoval, service.detail(admin, listing, false));
    assertEquals(versions, service.versions(admin, listing).size());
    assertEquals(1, service.auditLog(admin).stream()
        .filter(r -> r.is("action", "REMOVE_LISTING") && r.number("subject_id") == listing).count());
    assertEquals(sellerNotices, service.notifications(seller, false).size());
    assertEquals(reporterNotices + 1, service.notifications(buyer, false).size());
    assertTrue(service.notifications(buyer, false).stream().anyMatch(n -> n.is("category", "REPORT_UPDATE")
        && n.number("ref_id") == reportId && n.text("message").contains("already moderated")));
  }

  private Row reportRecord(long id) {
    return service.reports(admin).stream().filter(row -> row.number("id") == id).findFirst().orElseThrow();
  }

  @Test
  void notificationsArePrivateAndArchiveAffectsUnread() {
    long id = listing("SELL");
    request(id, buyer);
    Row n = service.notifications(seller, false).getFirst();
    assertThrows(
        IllegalArgumentException.class,
        () -> service.notificationAction(buyer, n.number("id"), "read"));
    long before = service.unread(seller);
    service.notificationAction(seller, n.number("id"), "archive");
    assertEquals(before - 1, service.unread(seller));
    service.notificationAction(seller, n.number("id"), "restore");
    service.notificationAction(seller, n.number("id"), "read");
    assertEquals(before - 1, service.unread(seller));
    service.notificationAction(seller, n.number("id"), "delete");
  }

  @Test
  void favouritesBookmarksAndFollowPersistAcrossRestart() {
    long id = listing("SELL");
    service.saveAssociation(buyer, "favourite", "" + id, true);
    service.saveAssociation(buyer, "favourite", "" + id, true);
    service.saveAssociation(buyer, "bookmark", "Books", true);
    service.saveAssociation(buyer, "follow", "" + sellerId, true);
    try (var restarted = new MarketplaceService(temp.resolve("market.db"), clock, true)) {
      assertEquals(1, restarted.listings(buyer, "favourites").size());
      assertEquals(1, restarted.listings(buyer, "bookmarks").size());
      assertEquals(1, restarted.listings(buyer, "following").size());
    }
    service.removeListing(admin, id, "Removed", true);
    assertEquals(1, service.listings(buyer, "favourites").size());
    service.saveAssociation(buyer, "favourite", "" + id, false);
    assertTrue(service.listings(buyer, "favourites").isEmpty());
  }

  @Test
  void adminCreatedListingStillRequiresReview() {
    long id = service.saveListing(admin, 0, sellerId, input("SELL"), true, 0);
    assertEquals("PENDING", service.detail(admin, id, false).text("status"));
    assertTrue(service.listings(buyer, "all").isEmpty());
    service.moderate(admin, id, true, "", service.detail(admin, id, false).number("revision"));
    assertEquals(1, service.listings(buyer, "all").size());
  }

  @Test
  void deactivatingClaimantReleasesOnlyPendingClaim() {
    long id = listing("GIVEAWAY");
    request(id, buyer);
    service.accountStatus(admin, buyerId, "DEACTIVATED");
    assertEquals("LIVE", service.detail(admin, id, false).text("status"));
    assertEquals("CANCELLED", service.requests(seller).getFirst().text("status"));
    service.accountStatus(admin, buyerId, "ACTIVE");
    assertNotNull(service.login("buyer", PASS, "BUYER"));
  }

  @Test
  void protectedReadsCannotLeakOtherUsers() {
    long id = listing("SELL");
    request(id, buyer);
    assertTrue(service.requests(buyer2).isEmpty());
    assertTrue(service.deals(buyer2).isEmpty());
    assertThrows(IllegalArgumentException.class, () -> service.versions(buyer, id));
    assertThrows(IllegalArgumentException.class, () -> service.auditLog(seller));
    assertThrows(
        IllegalArgumentException.class, () -> service.statistics(buyer, 0, Long.MAX_VALUE, false));
    assertThrows(IllegalArgumentException.class, () -> service.reports(buyer));
  }
}
