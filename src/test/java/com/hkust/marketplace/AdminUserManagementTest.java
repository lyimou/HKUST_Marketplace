package com.hkust.marketplace;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.Color;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

class AdminUserManagementTest {
  private static final String PASSWORD = "AccountProfile!2026";
  private static final long NOW = Instant.parse("2026-11-17T08:00:00Z").getEpochSecond();
  @TempDir Path temp;
  private MarketplaceService service;
  private MarketplaceService.Session admin, seller, buyer;
  private long sellerId, buyerId;

  @BeforeEach
  void setup() {
    service =
        new MarketplaceService(
            temp.resolve("accounts.db"), Clock.fixed(Instant.ofEpochSecond(NOW), ZoneOffset.UTC), true);
    admin = service.login("admin@ust.hk", "AdminDemo!2026", "ADMIN");
    sellerId =
        service.register(
            "detail-seller", "Seller", PASSWORD, PASSWORD, "SELLER", "", "Campus books", "Library");
    buyerId =
        service.register(
            "detail-buyer", "Buyer", PASSWORD, PASSWORD, "BUYER", "Hall V", "", "");
    seller = service.login("detail-seller", PASSWORD, "SELLER");
    buyer = service.login("detail-buyer", PASSWORD, "BUYER");
  }

  @AfterEach
  void close() {
    service.close();
  }

  @Test
  void accountInspectionUsesAnExplicitCredentialFreeProjection() {
    Row detail = service.userDetail(admin, sellerId);
    assertEquals(
        Set.of(
            "id",
            "username",
            "full_name",
            "role",
            "admin_level",
            "status",
            "avatar",
            "created_at",
            "last_login",
            "deleted_at",
            "residence",
            "bio",
            "location",
            "verified",
            "listings",
            "deals",
            "recent_activity"),
        detail.keySet());
    assertEquals("Campus books", detail.text("bio"));
    assertEquals("Library", detail.text("location"));
    assertEquals("", detail.text("residence"));
    assertEquals(NOW, detail.number("created_at"));
    assertEquals(NOW, detail.number("last_login"));
    assertFalse(detail.toString().contains("pbkdf2$"));
    assertFalse(detail.toString().contains(PASSWORD));
    assertFalse(detail.toString().contains(seller.token()));
    assertEquals("Hall V", service.userDetail(admin, buyerId).text("residence"));
    Row ownDetails = service.userDetail(admin, service.profile(admin).number("id"));
    assertEquals("SUPER_ADMIN", ownDetails.text("admin_level"));
    assertEquals(0, ownDetails.number("verified"));
  }

  @Test
  void inspectionIsAdministratorOnlyAndRejectsMissingOrRevokedAccounts() {
    for (var session : new MarketplaceService.Session[] {null, buyer, seller})
      assertThrows(IllegalArgumentException.class, () -> service.userDetail(session, sellerId));
    assertThrows(IllegalArgumentException.class, () -> service.userDetail(admin, Long.MAX_VALUE));
    var revoked = service.login("admin@ust.hk", "AdminDemo!2026", "ADMIN");
    service.logout(revoked);
    assertThrows(IllegalArgumentException.class, () -> service.userDetail(revoked, sellerId));
  }

  @Test
  void sellerEditingSavesBioLocationsAndIdentityBadgeWithoutChangingCredentials() {
    service.editAccount(
        admin, sellerId, "  Updated Seller  ", "Ignored residence", "  Honest books  ", "  Atrium  ", true);
    Row updated = service.userDetail(admin, sellerId);
    assertEquals("Updated Seller", updated.text("full_name"));
    assertEquals("Honest books", updated.text("bio"));
    assertEquals("Atrium", updated.text("location"));
    assertEquals("", updated.text("residence"));
    assertEquals(1, updated.number("verified"));
    assertEquals("detail-seller", updated.text("username"));
    assertEquals("SELLER", updated.text("role"));
    assertNotNull(service.login("detail-seller", PASSWORD, "SELLER"));
    assertTrue(
        service.auditLog(admin).stream()
            .anyMatch(row -> row.is("action", "EDIT_USER") && row.number("subject_id") == sellerId));
    assertTrue(
        service.notifications(admin, false).stream()
            .anyMatch(row -> row.text("message").equals("Account updated: detail-seller")));
  }

  @Test
  void buyerEditingSavesResidenceAndCannotSetSellerFieldsOrBadge() {
    service.editAccount(admin, buyerId, "Updated Buyer", "Off-campus", "Seller only", "Library", true);
    Row updated = service.profile(buyer);
    assertEquals("Updated Buyer", updated.text("full_name"));
    assertEquals("Off-campus", updated.text("residence"));
    assertEquals("", updated.text("bio"));
    assertEquals("", updated.text("location"));
    assertEquals(0, updated.number("verified"));
  }

  @Test
  void originalEditSignaturePreservesExistingOptionalProfileData() {
    service.editAccount(admin, sellerId, "Renamed Seller", true);
    service.editAccount(admin, buyerId, "Renamed Buyer", true);
    Row updatedSeller = service.profile(seller);
    assertEquals("Campus books", updatedSeller.text("bio"));
    assertEquals("Library", updatedSeller.text("location"));
    assertEquals(1, updatedSeller.number("verified"));
    assertEquals("Hall V", service.profile(buyer).text("residence"));
    assertEquals(0, service.profile(buyer).number("verified"));
  }

  @Test
  void optionalProfileFieldsCanBeClearedAndBadgeCanBeRevoked() {
    service.editAccount(admin, sellerId, "Seller", "", "A verified seller", "Library", true);
    service.editAccount(admin, sellerId, "Seller", "", "  ", "  ", false);
    service.editAccount(admin, buyerId, "Buyer", "  ", "", "", false);
    Row updatedSeller = service.profile(seller);
    assertEquals("", updatedSeller.text("bio"));
    assertEquals("", updatedSeller.text("location"));
    assertEquals(0, updatedSeller.number("verified"));
    assertEquals("", service.profile(buyer).text("residence"));
  }

  @Test
  void invalidProfileFieldsFailAtomicallyBeforeWritesAuditOrNotifications() {
    int auditCount = service.auditLog(admin).size();
    int notificationCount = service.notifications(admin, false).size();
    assertThrows(
        IllegalArgumentException.class,
        () -> service.editAccount(admin, sellerId, " ", "", "Changed", "Atrium", true));
    assertThrows(
        IllegalArgumentException.class,
        () -> service.editAccount(admin, sellerId, "x".repeat(121), "", "Changed", "Atrium", true));
    for (String biography : new String[] {null, "x".repeat(2001)})
      assertThrows(
          IllegalArgumentException.class,
          () -> service.editAccount(admin, sellerId, "Changed", "", biography, "Atrium", true));
    for (String location : new String[] {null, "x".repeat(501)})
      assertThrows(
          IllegalArgumentException.class,
          () -> service.editAccount(admin, sellerId, "Changed", "", "Changed", location, true));
    for (String residence : new String[] {null, "x".repeat(201)})
      assertThrows(
          IllegalArgumentException.class,
          () -> service.editAccount(admin, buyerId, "Changed", residence, "", "", true));
    assertEquals("Seller", service.profile(seller).text("full_name"));
    assertEquals("Campus books", service.profile(seller).text("bio"));
    assertEquals("Library", service.profile(seller).text("location"));
    assertEquals(0, service.profile(seller).number("verified"));
    assertEquals("Buyer", service.profile(buyer).text("full_name"));
    assertEquals("Hall V", service.profile(buyer).text("residence"));
    assertEquals(auditCount, service.auditLog(admin).size());
    assertEquals(notificationCount, service.notifications(admin, false).size());
  }

  @Test
  void expandedEditingRetainsAdministratorHierarchyAndRoleChecks() {
    long moderatorId = service.addAccount(admin, "profile-admin", "Moderator", PASSWORD, "ADMIN");
    long peerId = service.addAccount(admin, "peer-admin", "Peer", PASSWORD, "ADMIN");
    var moderator = service.login("profile-admin", PASSWORD, "ADMIN");
    service.editAccount(moderator, buyerId, "Managed Buyer", "Hall II", "", "", false);
    assertEquals("Hall II", service.profile(buyer).text("residence"));
    for (long denied : new long[] {moderatorId, peerId, service.profile(admin).number("id")})
      assertThrows(
          IllegalArgumentException.class,
          () -> service.editAccount(moderator, denied, "Unauthorized", "", "", "", true));
    assertThrows(
        IllegalArgumentException.class,
        () ->
            service.editAccount(
                admin, service.profile(admin).number("id"), "Self", "", "", "", true));
    for (var denied : new MarketplaceService.Session[] {null, buyer, seller})
      assertThrows(
          IllegalArgumentException.class,
          () -> service.editAccount(denied, buyerId, "Unauthorized", "", "", "", false));
    service.editAccount(admin, moderatorId, "Updated Moderator", "Hall I", "Bio", "Atrium", true);
    Row updated = service.profile(moderator);
    assertEquals("Updated Moderator", updated.text("full_name"));
    assertEquals("ADMIN", updated.text("admin_level"));
    assertEquals("", updated.text("residence"));
    assertEquals("", updated.text("bio"));
    assertEquals("", updated.text("location"));
    assertEquals(0, updated.number("verified"));
    assertEquals("ADMIN", service.userDetail(moderator, peerId).text("role"));
  }

  @Test
  void deletedAccountsRemainInspectableButCannotBeEdited() {
    service.accountStatus(admin, sellerId, "DELETED");
    Row detail = service.userDetail(admin, sellerId);
    assertEquals("DELETED", detail.text("status"));
    assertEquals("Campus books", detail.text("bio"));
    assertEquals(NOW, detail.number("deleted_at"));
    assertThrows(
        IllegalArgumentException.class,
        () -> service.editAccount(admin, sellerId, "Deleted", "", "Changed", "Atrium", true));
    assertEquals("Seller", service.userDetail(admin, sellerId).text("full_name"));
  }

  @Test
  void activityIsLimitedOrderedAndIgnoresUnrelatedSubjectIds() throws Exception {
    try (Connection connection = DriverManager.getConnection("jdbc:sqlite:" + temp.resolve("accounts.db"))) {
      for (int i = 0; i < 23; i++)
        Database.execute(
            connection,
            "INSERT INTO audit(actor_id,action,subject_id,details,created_at) VALUES(?,?,?,?,?)",
            service.profile(admin).number("id"),
            "EDIT_USER",
            sellerId,
            "Edit " + i,
            NOW + i);
      Database.execute(
          connection,
          "INSERT INTO audit(actor_id,action,subject_id,details,created_at) VALUES(?,?,?,?,?)",
          buyerId,
          "REMOVE_LISTING",
          sellerId,
          "Unrelated listing ID",
          NOW + 99);
    }
    Object records = service.userDetail(admin, sellerId).get("recent_activity");
    assertInstanceOf(List.class, records);
    List<?> recent = (List<?>) records;
    assertEquals(20, recent.size());
    assertEquals("Edit 22", ((Row) recent.getFirst()).text("details"));
    assertEquals("Edit 3", ((Row) recent.getLast()).text("details"));
    assertTrue(recent.stream().allMatch(entry -> ((Row) entry).is("action", "EDIT_USER")));
  }

  @Test
  void inspectionCountsListingsAndDealsForBothTransactionParticipants() {
    var input =
        new MarketplaceService.ListingInput(
            "Inspection book",
            "Books",
            "",
            "SELL",
            "USED",
            "A real photographed book.",
            2000,
            0,
            "Library",
            List.of(DemoImages.photo("Inspection book", Color.BLUE, Color.CYAN)));
    long item = service.saveListing(seller, 0, sellerId, input, true, 0);
    service.moderate(admin, item, true, "", service.detail(admin, item, false).number("revision"));
    long request =
        service.propose(buyer, item, new MarketplaceService.Terms(1500, 0, 0), "inspect-deal");
    service.accept(seller, request, 1);
    Row sellerDetails = service.userDetail(admin, sellerId);
    Row buyerDetails = service.userDetail(admin, buyerId);
    assertEquals(1, sellerDetails.number("listings"));
    assertEquals(0, buyerDetails.number("listings"));
    assertEquals(1, sellerDetails.number("deals"));
    assertEquals(1, buyerDetails.number("deals"));
  }
}
