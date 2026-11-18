package com.hkust.marketplace;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Regression checks for publication limits, report eligibility and administrator hierarchy. */
class MarketplacePolicyRegressionTest {
  private static final String PASSWORD = "PolicyPassword!2026";
  private static final long NOW = Instant.parse("2026-11-12T12:00:00Z").getEpochSecond();
  private static final Clock CLOCK = Clock.fixed(Instant.ofEpochSecond(NOW), ZoneOffset.UTC);
  @TempDir Path temp;
  MarketplaceService service;
  MarketplaceService.Session superAdmin, seller, buyer;
  long sellerId;

  @BeforeEach
  void setUp() {
    service = new MarketplaceService(temp.resolve("policies.db"), CLOCK, true);
    superAdmin = service.login("admin@ust.hk", "AdminDemo!2026", "ADMIN");
    sellerId =
        service.register("policy-seller", "Seller", PASSWORD, PASSWORD, "SELLER", "", "", "");
    service.register("policy-buyer", "Buyer", PASSWORD, PASSWORD, "BUYER", "", "", "");
    seller = service.login("policy-seller", PASSWORD, "SELLER");
    buyer = service.login("policy-buyer", PASSWORD, "BUYER");
  }

  @AfterEach
  void close() {
    service.close();
  }

  private MarketplaceService.ListingInput input(String title, String type, long maximum) {
    return new MarketplaceService.ListingInput(
        title,
        "Books",
        "",
        type,
        "USED",
        "A factual description.",
        1000,
        maximum,
        "Library",
        ListingPhotoFixtures.one());
  }

  private long publish(String title, String type, long maximum) {
    long id = service.saveListing(seller, 0, sellerId, input(title, type, maximum), true, 0);
    service.moderate(
        superAdmin, id, true, "", service.detail(superAdmin, id, false).number("revision"));
    return id;
  }

  private long request(long listing, long duration) {
    return service.propose(
        buyer,
        listing,
        new MarketplaceService.Terms(1000, NOW + 60, NOW + 60 + duration),
        UUID.randomUUID().toString());
  }

  private long accept(long request) {
    Row row =
        service.requests(seller).stream()
            .filter(r -> r.number("id") == request)
            .findFirst()
            .orElseThrow();
    return service.accept(seller, request, row.number("revision"));
  }

  @ParameterizedTest
  @ValueSource(longs = {0, 4, 2592001})
  void sellerMaximumMustCoverConfiguredSecondMinimum(long maximum) {
    assertEquals(5, service.minimumBorrowSeconds());
    assertEquals(5, service.minimumLendingSeconds());
    IllegalArgumentException error =
        assertThrows(
            IllegalArgumentException.class,
            () ->
                service.saveListing(
                    seller, 0, sellerId, input("Invalid limit", "LEND", maximum), true, 0));
    assertTrue(error.getMessage().contains("5 seconds"));
    assertTrue(service.listings(seller, "mine").isEmpty());
    assertTrue(service.listings(superAdmin, "pending").isEmpty());
  }

  @ParameterizedTest
  @ValueSource(longs = {5, 7199, 2592000})
  void testModeAllowsSellerMaximumAtOrAboveFiveSeconds(long maximum) {
    long item = publish("Configured maximum", "LEND", maximum);
    long deal = accept(request(item, 5));
    assertEquals(maximum, service.detail(buyer, item, false).number("duration_seconds"));
    assertTrue(service.deals(buyer).stream().anyMatch(row -> row.number("id") == deal));
  }

  @Test
  void fiveSecondBuyerRequestIsValidWithinSevenDaySellerMaximum() {
    long item = publish("Seven-day maximum", "LEND", 7 * 86400);
    assertThrows(IllegalArgumentException.class, () -> request(item, 4));
    assertThrows(IllegalArgumentException.class, () -> request(item, 7 * 86400 + 1));
    long proposal = request(item, 5);
    long deal = accept(proposal);
    Row accepted =
        service.deals(buyer).stream().filter(r -> r.number("id") == deal).findFirst().orElseThrow();
    assertEquals(5, accepted.number("end_at") - accepted.number("start_at"));
    assertEquals(7 * 86400, service.detail(buyer, item, false).number("duration_seconds"));
  }

  @Test
  void normalModeRetainsTwoHourBuyerAndSellerMinimums() {
    try (MarketplaceService normal =
        new MarketplaceService(temp.resolve("normal.db"), CLOCK, false)) {
      var admin = normal.login("admin@ust.hk", "AdminDemo!2026", "ADMIN");
      long ownerId =
          normal.register("normal-seller", "Seller", PASSWORD, PASSWORD, "SELLER", "", "", "");
      normal.register("normal-buyer", "Buyer", PASSWORD, PASSWORD, "BUYER", "", "", "");
      var owner = normal.login("normal-seller", PASSWORD, "SELLER");
      var customer = normal.login("normal-buyer", PASSWORD, "BUYER");
      long listing =
          normal.saveListing(owner, 0, ownerId, input("Two-hour limit", "LEND", 7200), true, 0);
      normal.moderate(
          admin, listing, true, "", normal.detail(admin, listing, false).number("revision"));
      assertEquals(7200, normal.minimumBorrowSeconds());
      assertEquals(7200, normal.minimumLendingSeconds());
      assertThrows(
          IllegalArgumentException.class,
          () ->
              normal.propose(
                  customer, listing, new MarketplaceService.Terms(0, NOW + 60, NOW + 65), "short"));
      assertTrue(
          normal.propose(
                  customer,
                  listing,
                  new MarketplaceService.Terms(0, NOW + 60, NOW + 7260),
                  "normal")
              > 0);
    }
  }

  @Test
  void sellerPendingSubmissionsComeBeforeMorePopularLiveItems() {
    long live = publish("Popular live listing", "SELL", 0);
    request(live, 0);
    long pending =
        service.saveListing(seller, 0, sellerId, input("Awaiting review", "SELL", 0), true, 0);
    long draft =
        service.saveListing(seller, 0, sellerId, input("Saved draft", "SELL", 0), false, 0);
    List<Row> own = service.listings(seller, "mine");
    assertEquals(pending, own.getFirst().number("id"));
    assertEquals(List.of(pending, live, draft), own.stream().map(r -> r.number("id")).toList());
    assertEquals(live, service.listings(buyer, "recommendations").getFirst().number("id"));
  }

  @ParameterizedTest
  @ValueSource(strings = {"REMOVED", "DELETED", "SELLER_DELETED"})
  void savedFavouriteCannotAuthorizeNewReportsAfterRemoval(String removal) {
    long item = publish("Saved favourite", "SELL", 0);
    service.saveAssociation(buyer, "favourite", Long.toString(item), true);
    if (removal.equals("SELLER_DELETED"))
      service.removeListing(seller, item, "Seller deleted", true);
    else service.removeListing(superAdmin, item, "Moderator removed", removal.equals("DELETED"));
    long notifications = service.notifications(superAdmin, false).size();
    assertEquals("REMOVED", service.detail(buyer, item, false).text("status"));
    assertTrue(
        service.listings(buyer, "favourites").stream().anyMatch(r -> r.number("id") == item));
    IllegalArgumentException error =
        assertThrows(
            IllegalArgumentException.class,
            () -> service.report(buyer, item, false, "Stale report"));
    assertTrue(error.getMessage().contains("cannot be reported"));
    assertTrue(service.reports(superAdmin).isEmpty());
    assertEquals(notifications, service.notifications(superAdmin, false).size());
  }

  @Test
  void historicalDealAndChatRemainReadableButDoNotAuthorizeReportAfterDeletion() {
    long item = publish("Historical sale", "SELL", 0);
    long deal = accept(request(item, 0));
    long thread = service.openChat(buyer, item, 0);
    service.sendMessage(buyer, thread, "Retained history", "history-before-delete");
    service.removeListing(superAdmin, item, "Remove historical listing", true);
    assertTrue(service.deals(buyer).stream().anyMatch(r -> r.number("id") == deal));
    assertEquals("REMOVED", service.detail(buyer, item, false).text("status"));
    assertFalse(service.messages(buyer, thread, "Retained history").isEmpty());
    assertThrows(
        IllegalArgumentException.class, () -> service.report(buyer, item, false, "Too late"));
  }

  @ParameterizedTest
  @ValueSource(strings = {"SELL", "GIVEAWAY"})
  void soldAndGivenItemsCanStillBeReportedFromDealHistory(String type) {
    long item = publish("Completed " + type, type, 0);
    long deal = accept(request(item, 0));
    service.complete(buyer, deal);
    assertEquals(
        type.equals("SELL") ? "SOLD" : "GIVEN", service.detail(buyer, item, false).text("status"));
    service.report(buyer, item, false, "Problem discovered after completion");
    assertEquals(1, service.reports(superAdmin).size());
    assertEquals(item, service.reports(superAdmin).getFirst().number("listing_id"));
  }

  @Test
  void superAdministratorCreatesOrdinaryAdminWithHashedCredentialsAndAudit() {
    assertEquals("SUPER_ADMIN", service.profile(superAdmin).text("admin_level"));
    long created = service.addAccount(superAdmin, "moderator", "Moderator", PASSWORD, "ADMIN");
    var moderator = service.login("moderator", PASSWORD, "ADMIN");
    Row account = service.profile(moderator);
    assertEquals(created, account.number("id"));
    assertEquals("ADMIN", account.text("admin_level"));
    assertNull(account.get("password_hash"));
    assertTrue(
        service.auditLog(superAdmin).stream()
            .anyMatch(r -> r.is("action", "ADD_USER") && r.number("subject_id") == created));
    assertTrue(
        service.notifications(moderator, false).stream()
            .anyMatch(r -> r.text("message").contains("moderator")));
    assertThrows(
        IllegalArgumentException.class, () -> service.login("moderator", PASSWORD, "BUYER"));
  }

  @Test
  void ordinaryAdminCanManageBuyersButCannotCreateOrManageAdministrators() {
    long moderatorId = service.addAccount(superAdmin, "moderator", "Moderator", PASSWORD, "ADMIN");
    long peerId = service.addAccount(superAdmin, "peer-admin", "Peer", PASSWORD, "ADMIN");
    var moderator = service.login("moderator", PASSWORD, "ADMIN");
    long buyerId = service.profile(buyer).number("id");
    service.editAccount(moderator, buyerId, "Updated Buyer", false);
    assertEquals("Updated Buyer", service.profile(buyer).text("full_name"));
    assertThrows(
        IllegalArgumentException.class,
        () -> service.addAccount(moderator, "another-admin", "Another", PASSWORD, "ADMIN"));
    assertThrows(
        IllegalArgumentException.class,
        () -> service.editAccount(moderator, peerId, "Unauthorized", false));
    assertThrows(
        IllegalArgumentException.class,
        () -> service.accountStatus(moderator, peerId, "DEACTIVATED"));
    assertThrows(
        IllegalArgumentException.class,
        () ->
            service.accountStatus(moderator, service.profile(superAdmin).number("id"), "DELETED"));
    assertThrows(
        IllegalArgumentException.class,
        () -> service.editAccount(moderator, moderatorId, "Self", false));
    assertTrue(
        service.users(superAdmin).stream().noneMatch(r -> r.is("username", "another-admin")));
  }

  @Test
  void superAdministratorCanEditDeactivateReactivateAndDeleteOrdinaryAdmins() {
    long id = service.addAccount(superAdmin, "managed-admin", "Managed", PASSWORD, "ADMIN");
    var active = service.login("managed-admin", PASSWORD, "ADMIN");
    service.editAccount(superAdmin, id, "Updated Administrator", true);
    assertEquals("Updated Administrator", service.profile(active).text("full_name"));
    assertEquals(0, service.profile(active).number("verified"));
    service.accountStatus(superAdmin, id, "DEACTIVATED");
    assertThrows(IllegalArgumentException.class, () -> service.profile(active));
    assertThrows(
        IllegalArgumentException.class, () -> service.login("managed-admin", PASSWORD, "ADMIN"));
    service.accountStatus(superAdmin, id, "ACTIVE");
    var restored = service.login("managed-admin", PASSWORD, "ADMIN");
    service.accountStatus(superAdmin, id, "DELETED");
    assertThrows(IllegalArgumentException.class, () -> service.profile(restored));
    assertThrows(
        IllegalArgumentException.class, () -> service.accountStatus(superAdmin, id, "ACTIVE"));
    assertThrows(
        IllegalArgumentException.class,
        () -> service.editAccount(superAdmin, id, "Deleted", false));
    assertTrue(
        service.auditLog(superAdmin).stream()
            .anyMatch(r -> r.is("action", "ACCOUNT_DELETED") && r.number("subject_id") == id));
  }

  @Test
  void hierarchyCannotRemoveLastSuperAdminOrGrantItThroughCreation() {
    long id = service.profile(superAdmin).number("id");
    assertThrows(
        IllegalArgumentException.class, () -> service.accountStatus(superAdmin, id, "DEACTIVATED"));
    assertThrows(
        IllegalArgumentException.class, () -> service.accountStatus(superAdmin, id, "DELETED"));
    assertThrows(
        IllegalArgumentException.class, () -> service.editAccount(superAdmin, id, "Self", false));
    assertThrows(
        IllegalArgumentException.class,
        () -> service.addAccount(superAdmin, "super2", "Super", PASSWORD, "SUPER_ADMIN"));
    assertThrows(
        IllegalArgumentException.class,
        () -> service.addAccount(buyer, "buyer-admin", "Buyer", PASSWORD, "ADMIN"));
    assertThrows(
        IllegalArgumentException.class,
        () -> service.addAccount(seller, "seller-admin", "Seller", PASSWORD, "ADMIN"));
    assertThrows(
        IllegalArgumentException.class,
        () -> service.register("public-admin", "Public", PASSWORD, PASSWORD, "ADMIN", "", "", ""));
    assertEquals("ACTIVE", service.profile(superAdmin).text("status"));
  }

  @Test
  void legacyDatabaseMigrationPreservesAccountsAndPromotesOnlyItsOriginalAdmin() throws Exception {
    Path legacy = temp.resolve("legacy.db");
    try (Connection connection = DriverManager.getConnection("jdbc:sqlite:" + legacy);
        Statement statement = connection.createStatement()) {
      statement.execute(
          "CREATE TABLE users(id INTEGER PRIMARY KEY,username TEXT NOT NULL COLLATE NOCASE UNIQUE,password_hash TEXT NOT NULL,full_name TEXT NOT NULL,role TEXT NOT NULL,status TEXT NOT NULL DEFAULT 'ACTIVE',residence TEXT NOT NULL DEFAULT '',bio TEXT NOT NULL DEFAULT '',location TEXT NOT NULL DEFAULT '',avatar TEXT NOT NULL DEFAULT '',verified INTEGER NOT NULL DEFAULT 0,created_at INTEGER NOT NULL,last_login INTEGER,deleted_at INTEGER)");
      Database.execute(
          connection,
          "INSERT INTO users(id,username,password_hash,full_name,role,created_at) VALUES(?,?,?,?,?,?)",
          7,
          "legacy-admin",
          Passwords.hash(PASSWORD),
          "Original Administrator",
          "ADMIN",
          NOW);
      Database.execute(
          connection,
          "INSERT INTO users(id,username,password_hash,full_name,role,created_at) VALUES(?,?,?,?,?,?)",
          8,
          "legacy-buyer",
          Passwords.hash(PASSWORD),
          "Original Buyer",
          "BUYER",
          NOW);
    }
    long ordinary;
    try (MarketplaceService migrated = new MarketplaceService(legacy, CLOCK, true)) {
      var original = migrated.login("legacy-admin", PASSWORD, "ADMIN");
      assertEquals(7, migrated.profile(original).number("id"));
      assertEquals("SUPER_ADMIN", migrated.profile(original).text("admin_level"));
      assertEquals(
          "Original Buyer",
          migrated.profile(migrated.login("legacy-buyer", PASSWORD, "BUYER")).text("full_name"));
      ordinary = migrated.addAccount(original, "migration-admin", "New Admin", PASSWORD, "ADMIN");
    }
    try (MarketplaceService reopened = new MarketplaceService(legacy, CLOCK, true)) {
      Row moderator = reopened.profile(reopened.login("migration-admin", PASSWORD, "ADMIN"));
      assertEquals(ordinary, moderator.number("id"));
      assertEquals("ADMIN", moderator.text("admin_level"));
      assertEquals(3, reopened.users(reopened.login("legacy-admin", PASSWORD, "ADMIN")).size());
    }
  }
}
