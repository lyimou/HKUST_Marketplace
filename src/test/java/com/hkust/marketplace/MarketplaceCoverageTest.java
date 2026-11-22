package com.hkust.marketplace;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

/**
 * Additional branch-oriented tests for validation, authorization, state transitions and error
 * paths.
 *
 * <p>These tests complement {@link MarketplaceServiceTest}; they intentionally drive invalid inputs
 * and stale/denied operations so JaCoCo can measure the defensive branches as well.
 */
class MarketplaceCoverageTest {
  @TempDir Path temp;
  MarketplaceService service;
  MarketplaceService.Session admin, seller, buyer, seller2, buyer2;
  long sellerId, buyerId, seller2Id, buyer2Id;
  MutableClock clock;
  static final String PASS = "CorrectHorse!2026";

  static final class MutableClock extends Clock {
    long seconds = Instant.parse("2026-11-07T06:00:00Z").getEpochSecond();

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
    service = new MarketplaceService(temp.resolve("coverage.db"), clock, true);
    admin = service.login("admin@ust.hk", "AdminDemo!2026", "ADMIN");
    sellerId =
        service.register("cseller", "Cover Seller", PASS, PASS, "SELLER", "", "bio", "Library");
    buyerId = service.register("cbuyer", "Cover Buyer", PASS, PASS, "BUYER", "Hall I", "", "");
    seller = service.login("cseller", PASS, "SELLER");
    buyer = service.login("cbuyer", PASS, "BUYER");
  }

  @AfterEach
  void close() {
    service.close();
  }

  private MarketplaceService.ListingInput input(String type) {
    return input(
        type,
        "Cover item",
        "Books",
        "",
        "USED",
        "Cover description",
        1000,
        2592000,
        "Library",
        ListingPhotoFixtures.one());
  }

  private MarketplaceService.ListingInput input(
      String type,
      String title,
      String category,
      String secondary,
      String condition,
      String description,
      long price,
      long duration,
      String location,
      List<String> photos) {
    return new MarketplaceService.ListingInput(
        title,
        category,
        secondary,
        type,
        condition,
        description,
        price,
        duration,
        location,
        photos);
  }

  private long approved(String type) {
    long id = service.saveListing(seller, 0, sellerId, input(type), true, 0);
    Row row = service.detail(admin, id, false);
    service.moderate(admin, id, true, "", row.number("revision"));
    return id;
  }

  private long draft(String type) {
    return service.saveListing(seller, 0, sellerId, input(type), false, 0);
  }

  private Row row(long id) {
    return service.detail(admin, id, false);
  }

  private Row requestRow(long id) {
    return service.requests(seller).stream()
        .filter(r -> r.number("id") == id)
        .findFirst()
        .orElseThrow();
  }

  private long request(long listing, MarketplaceService.Session who) {
    return service.propose(
        who,
        listing,
        new MarketplaceService.Terms(900, clock.seconds + 60, clock.seconds + 120),
        UUID.randomUUID().toString());
  }

  private void registerSecondPair() {
    seller2Id = service.register("cseller2", "Second Seller", PASS, PASS, "SELLER", "", "", "");
    buyer2Id = service.register("cbuyer2", "Second Buyer", PASS, PASS, "BUYER", "", "", "");
    seller2 = service.login("cseller2", PASS, "SELLER");
    buyer2 = service.login("cbuyer2", PASS, "BUYER");
  }

  @Test
  void passwordTextRegistrationAndLoginBranches() {
    assertThrows(RuntimeException.class, () -> Passwords.validate(null));
    assertThrows(RuntimeException.class, () -> Passwords.validate(""));
    assertThrows(RuntimeException.class, () -> Passwords.validate("Short1!"));
    assertThrows(RuntimeException.class, () -> Passwords.validate("Aa1!" + "x".repeat(125)));
    assertThrows(RuntimeException.class, () -> Passwords.validate("Correct Horse!2026"));
    assertThrows(RuntimeException.class, () -> Passwords.validate("correcthorse!2026"));
    assertThrows(RuntimeException.class, () -> Passwords.validate("CORRECTHORSE!2026"));
    assertThrows(RuntimeException.class, () -> Passwords.validate("CorrectHorse!abc"));
    assertThrows(RuntimeException.class, () -> Passwords.validate("CorrectHorse2026"));
    assertDoesNotThrow(() -> Passwords.validate(PASS));

    assertThrows(
        RuntimeException.class,
        () -> service.register(null, "Name", PASS, PASS, "BUYER", "", "", ""));
    assertThrows(
        RuntimeException.class,
        () -> service.register(" ", "Name", PASS, PASS, "BUYER", "", "", ""));
    assertThrows(
        RuntimeException.class,
        () -> service.register("a".repeat(81), "Name", PASS, PASS, "BUYER", "", "", ""));
    assertThrows(
        RuntimeException.class,
        () -> service.register("newname", null, PASS, PASS, "BUYER", "", "", ""));
    assertThrows(
        RuntimeException.class,
        () -> service.register("newname", " ", PASS, PASS, "BUYER", "", "", ""));
    assertThrows(
        RuntimeException.class,
        () -> service.register("newname", "New Name", "short", "short", "BUYER", "", "", ""));
    assertThrows(
        RuntimeException.class,
        () ->
            service.register("newname", "New Name", PASS, "OtherHorse!2026", "BUYER", "", "", ""));
    assertThrows(
        RuntimeException.class,
        () -> service.register("newname", "New Name", PASS, PASS, "ADMIN", "", "", ""));
    assertThrows(
        RuntimeException.class,
        () -> service.register("CSELLER", "Dup", PASS, PASS, "BUYER", "", "", ""));

    assertThrows(RuntimeException.class, () -> service.login(null, PASS, "BUYER"));
    assertThrows(RuntimeException.class, () -> service.login(" ", PASS, "BUYER"));
    assertThrows(RuntimeException.class, () -> service.login("cseller", PASS, "BUYER"));
    assertThrows(
        RuntimeException.class, () -> service.login("cseller", "WrongHorse!2026", "SELLER"));
    assertThrows(RuntimeException.class, () -> service.login("missing", PASS, "SELLER"));
    assertDoesNotThrow(() -> service.logout(null));
    assertThrows(
        RuntimeException.class, () -> service.profile(new MarketplaceService.Session("bad")));
    assertThrows(RuntimeException.class, () -> service.profile(null));
  }

  @Test
  void profileAndPhotoBranches() throws Exception {
    assertThrows(
        RuntimeException.class,
        () -> service.updateProfile(buyer, "wrong", "Name", "", "", "", "", "", ""));
    assertThrows(
        RuntimeException.class,
        () -> service.updateProfile(buyer, PASS, " ", "", "", "", "", "", ""));
    assertThrows(
        RuntimeException.class,
        () -> service.updateProfile(buyer, PASS, "Name", "", "x".repeat(2001), "", "", "", ""));
    assertThrows(
        RuntimeException.class,
        () -> service.updateProfile(buyer, PASS, "Name", "", "", "", "not-base64", "", ""));
    assertThrows(
        RuntimeException.class,
        () ->
            service.updateProfile(
                buyer, PASS, "Name", "", "", "", "", "NewHorse!2026", "OtherHorse!2026"));
    assertThrows(
        RuntimeException.class,
        () -> service.updateProfile(buyer, PASS, "Name", "", "", "", "", "short", "short"));
    service.updateProfile(buyer, PASS, "New Cover Buyer", "Hall II", "", "", "", "", "");
    assertEquals("New Cover Buyer", service.profile(buyer).text("full_name"));

    assertThrows(RuntimeException.class, () -> Photos.validate(null));
    assertThrows(RuntimeException.class, () -> Photos.validate(""));
    assertThrows(RuntimeException.class, () -> Photos.validate("not-base64"));
    byte[] tiny = new byte[8];
    assertThrows(
        RuntimeException.class, () -> Photos.validate(Base64.getEncoder().encodeToString(tiny)));
    byte[] pngHeader = {(byte) 0x89, 'P', 'N', 'G', 0, 0, 0, 0, 0, 0};
    assertThrows(
        RuntimeException.class,
        () -> Photos.validate(Base64.getEncoder().encodeToString(pngHeader)));

    Path gif = temp.resolve("image.gif");
    Files.write(gif, tiny);
    assertThrows(RuntimeException.class, () -> Photos.load(gif));
    Path badPng = temp.resolve("bad.png");
    Files.write(badPng, tiny);
    assertThrows(RuntimeException.class, () -> Photos.load(badPng));

    service.updateProfile(
        seller,
        PASS,
        "Cover Seller",
        "",
        "new bio",
        "Library",
        "",
        "NewSeller!2026",
        "NewSeller!2026");
    assertThrows(RuntimeException.class, () -> service.profile(seller));
    seller = service.login("cseller", "NewSeller!2026", "SELLER");
    assertEquals("Cover Seller", service.profile(seller).text("full_name"));
  }

  @Test
  void listingValidationAndSaveBranches() {
    assertThrows(
        RuntimeException.class,
        () ->
            service.saveListing(
                seller,
                0,
                sellerId,
                input("RENT", "T", "Books", "", "USED", "D", 1, 1, "Library", List.of()),
                true,
                0));
    assertThrows(
        RuntimeException.class,
        () ->
            service.saveListing(
                seller,
                0,
                sellerId,
                input("SELL", null, "Books", "", "USED", "D", 1, 1, "Library", List.of()),
                true,
                0));
    assertThrows(
        RuntimeException.class,
        () ->
            service.saveListing(
                seller,
                0,
                sellerId,
                input("SELL", " ", "Books", "", "USED", "D", 1, 1, "Library", List.of()),
                true,
                0));
    assertThrows(
        RuntimeException.class,
        () ->
            service.saveListing(
                seller,
                0,
                sellerId,
                input(
                    "SELL", "x".repeat(161), "Books", "", "USED", "D", 1, 1, "Library", List.of()),
                true,
                0));
    assertThrows(
        RuntimeException.class,
        () ->
            service.saveListing(
                seller,
                0,
                sellerId,
                input(
                    "SELL", "T", "Books", "", "USED", "x".repeat(5001), 1, 1, "Library", List.of()),
                true,
                0));
    assertThrows(
        RuntimeException.class,
        () ->
            service.saveListing(
                seller,
                0,
                sellerId,
                input(
                    "SELL",
                    "T",
                    "Books",
                    "",
                    "USED",
                    "D",
                    1,
                    1,
                    "Library",
                    List.of("a", "b", "c", "d", "e", "f", "g")),
                true,
                0));
    assertThrows(
        RuntimeException.class,
        () ->
            service.saveListing(
                seller,
                0,
                sellerId,
                input("SELL", "T", "Bad", "", "USED", "D", 1, 1, "Library", List.of()),
                true,
                0));
    assertThrows(
        RuntimeException.class,
        () ->
            service.saveListing(
                seller,
                0,
                sellerId,
                input("SELL", "T", "Books", "Books", "USED", "D", 1, 1, "Library", List.of()),
                true,
                0));
    assertThrows(
        RuntimeException.class,
        () ->
            service.saveListing(
                seller,
                0,
                sellerId,
                input("SELL", "T", "Books", "", "Bad", "D", 1, 1, "Library", List.of()),
                true,
                0));
    assertThrows(
        RuntimeException.class,
        () ->
            service.saveListing(
                seller,
                0,
                sellerId,
                input("SELL", "T", "Books", "", "USED", "D", 1, 1, "Bad", List.of()),
                true,
                0));
    assertThrows(
        RuntimeException.class,
        () ->
            service.saveListing(
                seller,
                0,
                sellerId,
                input("SELL", "T", "Books", "", "USED", "D", -1, 1, "Library", List.of()),
                true,
                0));
    assertThrows(
        RuntimeException.class,
        () ->
            service.saveListing(
                seller,
                0,
                sellerId,
                input("SELL", "T", "Books", "", "USED", "D", 100_000_001, 1, "Library", List.of()),
                true,
                0));
    assertThrows(
        RuntimeException.class,
        () ->
            service.saveListing(
                seller,
                0,
                sellerId,
                input("LEND", "T", "Books", "", "USED", "D", 0, 4, "Library", List.of()),
                true,
                0));
    assertThrows(
        RuntimeException.class,
        () ->
            service.saveListing(
                seller,
                0,
                sellerId,
                input("LEND", "T", "Books", "", "USED", "D", 0, 2_592_001, "Library", List.of()),
                true,
                0));

    long blankDraft =
        service.saveListing(
            seller,
            0,
            sellerId,
            input("SELL", "", "Books", "", "USED", "", 0, 0, "Library", List.of()),
            false,
            0);
    assertThrows(
        RuntimeException.class,
        () ->
            service.saveListing(
                seller,
                blankDraft,
                sellerId,
                input("SELL", "", "Books", "", "USED", "", 0, 0, "Library", List.of()),
                true,
                row(blankDraft).number("revision")));

    long sale = approved("SELL");
    assertThrows(
        RuntimeException.class,
        () ->
            service.saveListing(
                seller, sale, sellerId, input("LEND"), false, row(sale).number("revision")));

    long typeDraft = draft("SELL");
    service.saveListing(
        seller, typeDraft, sellerId, input("LEND"), false, row(typeDraft).number("revision"));
    assertEquals("LEND", row(typeDraft).text("type"));

    long inactiveDraft = draft("SELL");
    service.accountStatus(admin, sellerId, "DEACTIVATED");
    assertThrows(
        RuntimeException.class,
        () -> service.saveListing(admin, 0, sellerId, input("SELL"), true, 0));
    service.accountStatus(admin, sellerId, "ACTIVE");

    assertThrows(
        RuntimeException.class,
        () -> service.saveListing(admin, 0, 99_999, input("SELL"), true, 0));
    long adminPending = service.saveListing(admin, 0, sellerId, input("SELL"), true, 0);
    assertEquals("PENDING", row(adminPending).text("status"));

    Row blank = new Row();
    blank.put("photos", "");
    assertEquals(List.of(), MarketplaceService.photos(blank));
  }

  @Test
  void moderationRemovalAndVersionBranches() {
    long pending = service.saveListing(seller, 0, sellerId, input("SELL"), true, 0);
    long rev = row(pending).number("revision");
    assertThrows(
        IllegalArgumentException.class, () -> service.moderate(admin, pending, false, " ", rev));
    assertThrows(
        IllegalArgumentException.class, () -> service.moderate(admin, pending, true, "", rev - 1));
    service.moderate(admin, pending, false, "not allowed", rev);
    assertEquals("REJECTED", row(pending).text("status"));
    assertThrows(
        IllegalArgumentException.class, () -> service.moderate(admin, pending, true, "", rev + 1));

    long followed = service.saveListing(seller, 0, sellerId, input("LEND"), true, 0);
    service.saveAssociation(buyer, "follow", "" + sellerId, true);
    service.moderate(admin, followed, true, "", row(followed).number("revision"));
    assertTrue(
        service.notifications(buyer, false).stream()
            .anyMatch(n -> n.is("category", "FOLLOWED_SELLER_LISTING")));

    long blocked = service.saveListing(seller, 0, sellerId, input("SELL"), true, 0);
    service.accountStatus(admin, sellerId, "DEACTIVATED");
    assertThrows(
        IllegalArgumentException.class,
        () -> service.moderate(admin, blocked, true, "", row(blocked).number("revision")));
    service.accountStatus(admin, sellerId, "ACTIVE");
    seller = service.login("cseller", PASS, "SELLER");

    long sale = approved("SELL");
    long req = request(sale, buyer);
    service.accept(seller, req, requestRow(req).number("revision"));
    assertThrows(
        IllegalArgumentException.class, () -> service.removeListing(seller, sale, "sold", true));

    long removeDraft = draft("SELL");
    service.removeListing(seller, removeDraft, "draft removed", true);
    assertEquals("REMOVED", row(removeDraft).text("status"));

    long takeDown = approved("LEND");
    service.removeListing(admin, takeDown, "admin take down", false);
    assertEquals("REMOVED", row(takeDown).text("status"));
    assertNull(row(takeDown).get("deleted_at"));

    long deleted = approved("GIVEAWAY");
    service.removeListing(admin, deleted, "admin delete", true);
    assertNotNull(row(deleted).get("deleted_at"));
    assertFalse(service.versions(admin, deleted).isEmpty());
  }

  @Test
  void offerCounterAcceptDeclineBranches() {
    registerSecondPair();
    long sale = approved("SELL");
    assertThrows(
        IllegalArgumentException.class,
        () ->
            service.propose(
                buyer, sale, new MarketplaceService.Terms(-1, 0, 0), UUID.randomUUID().toString()));
    String key = UUID.randomUUID().toString();
    long req = service.propose(buyer, sale, new MarketplaceService.Terms(900, 0, 0), key);
    assertEquals(req, service.propose(buyer, sale, new MarketplaceService.Terms(900, 0, 0), key));
    assertThrows(
        IllegalArgumentException.class,
        () ->
            service.propose(
                buyer,
                sale,
                new MarketplaceService.Terms(900, 0, 0),
                UUID.randomUUID().toString()));

    assertThrows(
        IllegalArgumentException.class,
        () ->
            service.counter(
                seller2,
                req,
                new MarketplaceService.Terms(800, 0, 0),
                requestRow(req).number("revision")));
    service.counter(
        seller, req, new MarketplaceService.Terms(800, 0, 0), requestRow(req).number("revision"));
    assertThrows(
        IllegalArgumentException.class,
        () -> service.accept(seller, req, requestRow(req).number("revision") - 1));
    long deal = service.accept(buyer, req, requestRow(req).number("revision"));
    assertEquals(
        "BOUGHT",
        service.deals(buyer).stream()
            .filter(d -> d.number("id") == deal)
            .findFirst()
            .orElseThrow()
            .text("type"));

    long giveaway = approved("GIVEAWAY");
    long claim =
        service.propose(
            buyer, giveaway, new MarketplaceService.Terms(0, 0, 0), UUID.randomUUID().toString());
    assertThrows(
        IllegalArgumentException.class,
        () ->
            service.counter(
                seller,
                claim,
                new MarketplaceService.Terms(0, 0, 0),
                requestRow(claim).number("revision")));
    assertThrows(
        IllegalArgumentException.class,
        () -> service.declineOrWithdraw(buyer2, claim, requestRow(claim).number("revision")));
    service.declineOrWithdraw(buyer, claim, requestRow(claim).number("revision"));
    assertEquals("LIVE", row(giveaway).text("status"));

    long sale2 = approved("SELL");
    long req2 = request(sale2, buyer2);
    service.accept(seller, req2, requestRow(req2).number("revision"));
    assertThrows(
        IllegalArgumentException.class,
        () -> service.accept(seller, req2, requestRow(req2).number("revision")));

    long lend = approved("LEND");
    long lendReq =
        service.propose(
            buyer,
            lend,
            new MarketplaceService.Terms(0, clock.seconds + 60, clock.seconds + 120),
            UUID.randomUUID().toString());
    service.counter(
        seller,
        lendReq,
        new MarketplaceService.Terms(0, clock.seconds + 120, clock.seconds + 180),
        requestRow(lendReq).number("revision"));
    long lendDeal = service.accept(buyer, lendReq, requestRow(lendReq).number("revision"));
    assertEquals(
        "BORROWED",
        service.deals(buyer).stream()
            .filter(d -> d.number("id") == lendDeal)
            .findFirst()
            .orElseThrow()
            .text("type"));
  }

  @Test
  void notificationReviewAndReportBranches() {
    registerSecondPair();
    long deal = completedSale();
    assertThrows(
        IllegalArgumentException.class, () -> service.review(buyer, deal, 0, "bad", false));
    assertThrows(
        IllegalArgumentException.class, () -> service.review(buyer, deal, 6, "bad", false));
    assertThrows(IllegalArgumentException.class, () -> service.review(buyer, deal, 5, " ", false));
    long review = service.review(buyer, deal, 5, "Great item", true);
    assertThrows(
        IllegalArgumentException.class, () -> service.review(buyer, deal, 5, "again", false));
    assertThrows(
        IllegalArgumentException.class, () -> service.review(seller, deal, 5, "seller", false));
    assertThrows(
        IllegalArgumentException.class,
        () -> service.review(buyer, deal + 999, 5, "missing", false));
    assertThrows(IllegalArgumentException.class, () -> service.helpful(buyer, review));

    service.helpful(buyer2, review);
    service.helpful(buyer2, review);
    assertEquals(
        "Anonymous",
        service.reviews(seller, sellerId, false).stream()
            .filter(r -> r.number("id") == review)
            .findFirst()
            .orElseThrow()
            .text("buyer"));
    assertEquals(
        "cbuyer",
        service.reviews(admin, 0, false).stream()
            .filter(r -> r.number("id") == review)
            .findFirst()
            .orElseThrow()
            .text("buyer"));

    assertThrows(IllegalArgumentException.class, () -> service.reply(seller2, review, "not mine"));
    assertThrows(IllegalArgumentException.class, () -> service.reply(seller, review, " "));
    service.reply(seller, review, "Thanks for the feedback");
    assertThrows(
        IllegalArgumentException.class, () -> service.storeSentiment(seller, review, "angry"));
    service.storeSentiment(seller, review, "positive");

    assertThrows(
        IllegalArgumentException.class,
        () -> service.report(seller, deal, false, "seller cannot report listing"));
    assertThrows(
        IllegalArgumentException.class,
        () -> service.report(buyer, review, true, "buyer cannot report rating"));
    assertThrows(IllegalArgumentException.class, () -> service.report(buyer, deal, false, " "));
    service.report(buyer, deal, false, "listing issue");
    service.report(seller, review, true, "review issue");
    Long listingReport =
        service.reports(admin).stream()
            .filter(r -> r.get("listing_id") != null)
            .findFirst()
            .orElseThrow()
            .number("id");
    Long reviewReport =
        service.reports(admin).stream()
            .filter(r -> r.get("review_id") != null)
            .findFirst()
            .orElseThrow()
            .number("id");
    assertThrows(
        IllegalArgumentException.class,
        () -> service.resolveReport(admin, listingReport, false, " "));
    service.resolveReport(admin, reviewReport, true, "hide it");
    assertThrows(
        IllegalArgumentException.class,
        () -> service.resolveReport(admin, reviewReport, true, "again"));
    service.resolveReport(admin, listingReport, false, "not actionable");

    assertEquals(1, service.adminReviewDetail(admin, review).number("hidden"));
    assertThrows(
        IllegalArgumentException.class, () -> service.hideReview(admin, review, "already moderated"));
    assertEquals(1, service.auditLog(admin).stream()
        .filter(row -> row.is("action", "HIDE_REVIEW") && row.number("subject_id") == review).count());
    assertThrows(IllegalArgumentException.class, () -> service.helpful(buyer2, review));

    long note = service.notifications(buyer, false).getFirst().number("id");
    assertThrows(
        IllegalArgumentException.class, () -> service.notificationAction(buyer, note, "bad"));
    assertThrows(
        IllegalArgumentException.class, () -> service.notificationAction(seller, note, "read"));
    service.notificationAction(buyer, note, "read");
    service.notificationAction(buyer, note, "archive");
    assertTrue(service.notifications(buyer, true).stream().anyMatch(n -> n.number("id") == note));
    service.notificationAction(buyer, note, "restore");
    service.notificationAction(buyer, note, "delete");
    assertTrue(service.notifications(buyer, false).stream().noneMatch(n -> n.number("id") == note));
  }

  @Test
  void adminListingsPreferencesAndStatisticsBranches() {
    long sale = approved("SELL");
    service.saveAssociation(buyer, "favourite", "" + sale, true);
    service.saveAssociation(buyer, "follow", "" + sellerId, true);
    service.saveAssociation(buyer, "bookmark", "Books", true);
    assertFalse(service.listings(buyer, "favourites").isEmpty());
    assertFalse(service.listings(buyer, "following").isEmpty());
    assertFalse(service.listings(buyer, "bookmarks").isEmpty());
    assertFalse(service.listings(seller, "mine").isEmpty());
    assertNotNull(service.listings(admin, "pending"));
    assertNotNull(service.requests(admin));
    assertNotNull(service.requests(seller));
    assertNotNull(service.requests(buyer));
    service.deals(admin);
    service.deals(seller);
    service.deals(buyer);

    assertThrows(
        RuntimeException.class,
        () -> service.addAccount(admin, "badrole", "X", PASS, "SUPER_ADMIN"));
    assertThrows(
        RuntimeException.class, () -> service.addAccount(admin, "cbuyer", "Dup", PASS, "BUYER"));
    long added = service.addAccount(admin, "newbuyer", "New Buyer", PASS, "BUYER");
    assertTrue(added > 0);

    long adminId = service.profile(admin).number("id");
    assertThrows(RuntimeException.class, () -> service.editAccount(admin, adminId, "Admin", true));
    assertThrows(RuntimeException.class, () -> service.editAccount(admin, buyerId, " ", true));
    service.editAccount(admin, sellerId, "Cover Seller", true);
    assertThrows(RuntimeException.class, () -> service.accountStatus(admin, sellerId, "BAD"));
    assertThrows(
        RuntimeException.class, () -> service.accountStatus(admin, adminId, "DEACTIVATED"));

    long deletedId = service.register("deletedbuyer", "Deleted", PASS, PASS, "BUYER", "", "", "");
    service.accountStatus(admin, deletedId, "DELETED");
    assertThrows(
        RuntimeException.class, () -> service.editAccount(admin, deletedId, "Deleted", false));
    assertThrows(RuntimeException.class, () -> service.accountStatus(admin, deletedId, "ACTIVE"));
    service.accountStatus(admin, sellerId, "DEACTIVATED");
    service.accountStatus(admin, sellerId, "ACTIVE");
    seller = service.login("cseller", PASS, "SELLER");

    assertThrows(RuntimeException.class, () -> service.preference(seller, "", "x"));
    service.preference(seller, "stats.metrics", "Views");
    assertEquals("Views", service.preference(seller, "stats.metrics"));
    assertThrows(RuntimeException.class, () -> service.statistics(admin, 0, clock.seconds, false));
    service.statistics(seller, 0, clock.seconds, false);
    service.statistics(seller, 0, clock.seconds, true);

    service.seedDemo(admin);
    assertThrows(RuntimeException.class, () -> service.seedDemo(admin));
    assertFalse(service.users(admin).isEmpty());
    assertFalse(service.auditLog(admin).isEmpty());

    long sold = approved("SELL");
    long soldReq = request(sold, buyer);
    service.accept(seller, soldReq, requestRow(soldReq).number("revision"));
    assertThrows(
        RuntimeException.class,
        () ->
            service.propose(
                buyer, sold, new MarketplaceService.Terms(1, 0, 0), UUID.randomUUID().toString()));
  }

  @Test
  void maintenanceAndDealBranches() {
    long lend = approved("LEND");
    long req =
        service.propose(
            buyer,
            lend,
            new MarketplaceService.Terms(0, clock.seconds + 60, clock.seconds + 120),
            UUID.randomUUID().toString());
    long deal = service.accept(seller, req, requestRow(req).number("revision"));
    assertEquals("RESERVED", row(lend).text("status"));
    clock.seconds += 61;
    service.runMaintenance();
    assertEquals("LENT", row(lend).text("status"));
    clock.seconds += 60;
    service.runMaintenance();
    assertTrue(
        service.notifications(buyer, false).stream()
            .anyMatch(n -> n.is("category", "BORROW_REMINDER")));
    assertEquals(
        "RETURNED",
        service.deals(buyer).stream()
            .filter(d -> d.number("id") == deal)
            .findFirst()
            .orElseThrow()
            .text("status"));
    assertEquals("LIVE", row(lend).text("status"));
    assertThrows(RuntimeException.class, () -> service.complete(buyer, deal));

    long sale = approved("SELL");
    long saleReq = request(sale, buyer);
    long saleDeal = service.accept(seller, saleReq, requestRow(saleReq).number("revision"));
    assertThrows(RuntimeException.class, () -> service.complete(seller, saleDeal));
    service.complete(buyer, saleDeal);
    assertThrows(RuntimeException.class, () -> service.complete(buyer, saleDeal));
    assertEquals("SOLD", row(sale).text("status"));

    long giveaway = approved("GIVEAWAY");
    long claim =
        service.propose(
            buyer, giveaway, new MarketplaceService.Terms(0, 0, 0), UUID.randomUUID().toString());
    long giftDeal = service.accept(seller, claim, requestRow(claim).number("revision"));
    assertEquals("GIVEN", row(giveaway).text("status"));
    service.complete(buyer, giftDeal);
    assertEquals(
        "RECEIVED",
        service.deals(buyer).stream()
            .filter(d -> d.number("id") == giftDeal)
            .findFirst()
            .orElseThrow()
            .text("type"));

    long draft = draft("SELL");
    service.runMaintenance();
    assertNotNull(draft);
  }

  private long completedSale() {
    long sale = approved("SELL");
    long req = request(sale, buyer);
    long deal = service.accept(seller, req, requestRow(req).number("revision"));
    service.complete(buyer, deal);
    return deal;
  }

  @Test
  void chatAndAssociationBranches() {
    long sale = approved("SELL");
    long thread = service.openChat(buyer, sale, buyerId);
    assertEquals(thread, service.openChat(seller, sale, buyerId));
    assertThrows(RuntimeException.class, () -> service.openChat(seller, sale, 99_999));

    service.sendMessage(buyer, thread, "hello", "k1");
    service.sendMessage(buyer, thread, "hello", "k1");
    assertEquals(1, service.messages(buyer, thread, "hello").size());
    assertThrows(RuntimeException.class, () -> service.sendMessage(buyer, thread, " ", "k2"));
    assertThrows(
        RuntimeException.class, () -> service.sendMessage(buyer, thread, "x".repeat(4001), "k3"));

    registerSecondPair();
    assertThrows(RuntimeException.class, () -> service.messages(buyer2, thread, ""));

    assertFalse(service.saved(buyer, "favourite", "" + sale));
    service.saveAssociation(buyer, "favourite", "" + sale, true);
    assertTrue(service.saved(buyer, "favourite", "" + sale));
    service.saveAssociation(buyer, "favourite", "" + sale, false);
    assertFalse(service.saved(buyer, "favourite", "" + sale));

    assertThrows(RuntimeException.class, () -> service.saved(buyer, "bad", "x"));
    assertThrows(RuntimeException.class, () -> service.saveAssociation(buyer, "bad", "x", true));
    assertThrows(
        RuntimeException.class, () -> service.saveAssociation(buyer, "follow", "" + buyerId, true));
    assertThrows(
        RuntimeException.class, () -> service.saveAssociation(buyer, "bookmark", "Bad", true));
    service.saveAssociation(buyer, "bookmark", "Books", true);
    assertTrue(service.saved(buyer, "bookmark", "Books"));

    long privateDraft = draft("SELL");
    assertThrows(RuntimeException.class, () -> service.detail(buyer2, privateDraft, false));
    assertThrows(
        RuntimeException.class,
        () -> service.saveAssociation(buyer2, "favourite", "" + privateDraft, true));

    assertFalse(service.chats(buyer).isEmpty());
    assertFalse(service.chats(seller).isEmpty());
  }

  @Test
  void remainingPhotoAndStateBranches() throws Exception {
    BufferedImage image = new BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB);
    Path png = temp.resolve("valid.png");
    ImageIO.write(image, "png", png.toFile());
    String pngData = Photos.load(png);
    Photos.validate(pngData);
    Path jpg = temp.resolve("valid.jpg");
    ImageIO.write(image, "jpg", jpg.toFile());
    Photos.load(jpg);
    Path jpeg = temp.resolve("valid.jpeg");
    Files.copy(jpg, jpeg, StandardCopyOption.REPLACE_EXISTING);
    Photos.load(jpeg);

    assertThrows(RuntimeException.class, () -> Photos.validate("A".repeat(7_000_001)));
    byte[] oversized = new byte[5 * 1024 * 1024 + 1];
    assertThrows(
        RuntimeException.class,
        () -> Photos.validate(Base64.getEncoder().encodeToString(oversized)));
    Path hugeFile = temp.resolve("huge.png");
    Files.write(hugeFile, oversized);
    assertThrows(RuntimeException.class, () -> Photos.load(hugeFile));

    long sale = approved("SELL");
    long req = request(sale, buyer);
    long rev = requestRow(req).number("revision");
    assertThrows(RuntimeException.class, () -> service.accept(buyer, req, rev));
    service.declineOrWithdraw(seller, req, rev);
    assertEquals("REJECTED", requestRow(req).text("status"));
    assertThrows(RuntimeException.class, () -> service.declineOrWithdraw(seller, req, rev));

    long sale2 = approved("SELL");
    long req2 = request(sale2, buyer);
    service.declineOrWithdraw(buyer, req2, requestRow(req2).number("revision"));
    assertEquals("WITHDRAWN", requestRow(req2).text("status"));

    long giveaway = approved("GIVEAWAY");
    long claim =
        service.propose(
            buyer, giveaway, new MarketplaceService.Terms(0, 0, 0), UUID.randomUUID().toString());
    service.declineOrWithdraw(seller, claim, requestRow(claim).number("revision"));
    assertEquals("DECLINED", requestRow(claim).text("status"));
    assertEquals("LIVE", row(giveaway).text("status"));

    long sale3 = approved("SELL");
    long req3 = request(sale3, buyer);
    long rev3 = requestRow(req3).number("revision");
    service.counter(seller, req3, new MarketplaceService.Terms(800, 0, 0), rev3);
    assertThrows(
        RuntimeException.class,
        () -> service.accept(seller, req3, requestRow(req3).number("revision")));
    service.accept(buyer, req3, requestRow(req3).number("revision"));

    long giveaway2 = approved("GIVEAWAY");
    long claim2 =
        service.propose(
            buyer, giveaway2, new MarketplaceService.Terms(0, 0, 0), UUID.randomUUID().toString());
    service.accept(seller, claim2, requestRow(claim2).number("revision"));
    assertEquals("GIVEN", row(giveaway2).text("status"));

    long reserved = approved("GIVEAWAY");
    service.propose(
        buyer, reserved, new MarketplaceService.Terms(0, 0, 0), UUID.randomUUID().toString());
    service.accountStatus(admin, sellerId, "DEACTIVATED");
    service.accountStatus(admin, sellerId, "ACTIVE");
    seller = service.login("cseller", PASS, "SELLER");
    assertEquals("LIVE", row(reserved).text("status"));
  }
}
