package com.hkust.marketplace;

import static com.hkust.marketplace.Database.*;
import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Boundary, authorization, history and concurrency checks for automatic proposal rejection. */
class BorrowRequestExpiryTest {
  private static final String PASSWORD = "BorrowExpiry!2026";
  private static final long NOW = Instant.parse("2026-11-14T04:00:00Z").getEpochSecond();
  @TempDir Path temp;
  private Path path;
  private Database database;
  private MarketplaceService service;
  private MarketplaceService.Session admin, seller, buyer, otherBuyer, otherSeller;
  private MutableClock clock;
  private long sellerId, buyerId;

  private static final class MutableClock extends Clock {
    volatile long seconds = NOW;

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
  void setUp() {
    path = temp.resolve("borrow-expiry.db");
    clock = new MutableClock();
    service = new MarketplaceService(path, clock, true);
    database = new Database(path);
    admin = service.login("admin@ust.hk", "AdminDemo!2026", "ADMIN");
    sellerId =
        service.register("expiry-seller", "Seller", PASSWORD, PASSWORD, "SELLER", "", "", "");
    buyerId = service.register("expiry-buyer", "Buyer", PASSWORD, PASSWORD, "BUYER", "", "", "");
    service.register("other-buyer", "Other buyer", PASSWORD, PASSWORD, "BUYER", "", "", "");
    service.register("other-seller", "Other seller", PASSWORD, PASSWORD, "SELLER", "", "", "");
    seller = service.login("expiry-seller", PASSWORD, "SELLER");
    buyer = service.login("expiry-buyer", PASSWORD, "BUYER");
    otherBuyer = service.login("other-buyer", PASSWORD, "BUYER");
    otherSeller = service.login("other-seller", PASSWORD, "SELLER");
  }

  @AfterEach
  void close() {
    service.close();
  }

  private long listing(String type) {
    long id =
        service.saveListing(
            seller,
            0,
            sellerId,
            new MarketplaceService.ListingInput(
                "Library calculator",
                "Electronics",
                "",
                type,
                "USED",
                "A working calculator with its cover.",
                1000,
                7 * 86400,
                "Library",
                ListingPhotoFixtures.one()),
            true,
            0);
    service.moderate(admin, id, true, "", service.detail(admin, id, false).number("revision"));
    return id;
  }

  private MarketplaceService.Terms terms(long start, long end) {
    return new MarketplaceService.Terms(1000, start, end);
  }

  private long proposal(long item) {
    return service.propose(buyer, item, terms(NOW + 10, NOW + 15), "initial-" + item);
  }

  private Row request(long id) {
    return database.transaction(c -> one(c, "SELECT * FROM requests WHERE id=?", id));
  }

  private long count(String sql, Object... args) {
    return database.transaction(c -> scalar(c, sql, args));
  }

  private List<Row> notices(long item) {
    return database.transaction(
        c ->
            query(
                c,
                "SELECT * FROM notifications WHERE category='BORROW_UPDATE' AND ref_id=? ORDER BY user_id",
                item));
  }

  private void assertRejectedOnce(long id, long item, long originalRevision) {
    Row rejected = request(id);
    assertEquals("REJECTED", rejected.text("status"));
    assertEquals(originalRevision + 1, rejected.number("revision"));
    assertEquals(0, count("SELECT count(*) FROM deals WHERE request_id=?", id));
    List<Row> notifications = notices(item);
    assertEquals(2, notifications.size());
    assertEquals(
        List.of(sellerId, buyerId).stream().sorted().toList(),
        notifications.stream().map(row -> row.number("user_id")).sorted().toList());
    for (Row notification : notifications) {
      assertEquals(
          "Borrow request for Library calculator was automatically rejected because its proposed end time has passed.",
          notification.text("message"));
      assertEquals(0, notification.number("urgent"));
    }
    assertEquals(
        1,
        count(
            "SELECT count(*) FROM audit WHERE action='BORROW_REQUEST_AUTO_REJECTED' AND subject_id=? AND actor_id IS NULL",
            id));
  }

  @ParameterizedTest
  @ValueSource(longs = {0, 1, 3600})
  void rejectsAtAndAfterEndWithoutDeletingRequestOrFormalSnapshot(long afterEnd) {
    long item = listing("LEND"), id = proposal(item);
    List<Row> messages = database.transaction(c -> query(c, "SELECT * FROM messages ORDER BY id"));
    clock.seconds = NOW + 15 + afterEnd;
    service.runMaintenance();
    assertRejectedOnce(id, item, 1);
    assertEquals(NOW + 10, request(id).number("start_at"));
    assertEquals(NOW + 15, request(id).number("end_at"));
    assertEquals(clock.seconds, request(id).number("updated_at"));
    assertEquals(
        messages, database.transaction(c -> query(c, "SELECT * FROM messages ORDER BY id")));
    assertEquals("LIVE", service.detail(buyer, item, false).text("status"));
    assertTrue(
        service.requests(buyer).stream()
            .anyMatch(row -> row.number("id") == id && row.is("status", "REJECTED")));
    assertTrue(
        service.requests(seller).stream()
            .anyMatch(row -> row.number("id") == id && row.is("status", "REJECTED")));
    service.runMaintenance();
    assertRejectedOnce(id, item, 1);
  }

  @Test
  void passedStartAloneDoesNotRejectOrAllowAcceptingOutdatedStart() {
    long item = listing("LEND"), id = proposal(item);
    clock.seconds = NOW + 14;
    service.runMaintenance();
    assertEquals("PENDING", request(id).text("status"));
    assertTrue(notices(item).isEmpty());
    assertThrows(IllegalArgumentException.class, () -> service.accept(seller, id, 1));
    assertEquals("PENDING", request(id).text("status"));
    service.counter(seller, id, terms(NOW + 20, NOW + 25), 1);
    assertEquals("COUNTERED", request(id).text("status"));
  }

  @Test
  void currentCounterEndReplacesOriginalEndForExpiry() {
    long item = listing("LEND"), id = proposal(item);
    service.counter(seller, id, terms(NOW + 20, NOW + 30), 1);
    clock.seconds = NOW + 15;
    service.runMaintenance();
    assertEquals("COUNTERED", request(id).text("status"));
    assertTrue(notices(item).isEmpty());
    clock.seconds = NOW + 30;
    service.runMaintenance();
    assertRejectedOnce(id, item, 2);
    assertEquals(NOW + 20, request(id).number("start_at"));
    assertEquals(NOW + 30, request(id).number("end_at"));
    assertEquals(2, count("SELECT count(*) FROM messages WHERE kind='FORMAL_OFFER'"));
  }

  @Test
  void shorterCounterExpiresBeforeOriginalEnd() {
    long item = listing("LEND");
    long id = service.propose(buyer, item, terms(NOW + 10, NOW + 60), "original-long");
    service.counter(seller, id, terms(NOW + 10, NOW + 15), 1);
    clock.seconds = NOW + 15;
    service.runMaintenance();
    assertRejectedOnce(id, item, 2);
  }

  @ParameterizedTest
  @ValueSource(strings = {"SELLER_ACCEPT", "BUYER_ACCEPT", "COUNTER", "WITHDRAW", "REJECT"})
  void expiredFinalActionsCommitAutomaticRejectionBeforeReportingRefusal(String action) {
    long item = listing("LEND"), id = proposal(item);
    boolean countered = action.equals("BUYER_ACCEPT");
    if (countered) service.counter(seller, id, terms(NOW + 10, NOW + 15), 1);
    long revision = countered ? 2 : 1;
    clock.seconds = NOW + 15;
    IllegalArgumentException error =
        assertThrows(
            IllegalArgumentException.class,
            () -> {
              switch (action) {
                case "SELLER_ACCEPT" -> service.accept(seller, id, revision);
                case "BUYER_ACCEPT" -> service.accept(buyer, id, revision);
                case "COUNTER" -> service.counter(seller, id, terms(NOW + 30, NOW + 35), revision);
                case "WITHDRAW" -> service.declineOrWithdraw(buyer, id, revision);
                case "REJECT" -> service.declineOrWithdraw(seller, id, revision);
                default -> fail("Unknown test action");
              }
            });
    assertTrue(error.getMessage().contains("automatically rejected"));
    assertRejectedOnce(id, item, revision);
    service.runMaintenance();
    assertRejectedOnce(id, item, revision);
  }

  @Test
  void unauthorizedReadsAndActionsCannotTriggerTargetedExpiry() {
    long item = listing("LEND"), id = proposal(item);
    clock.seconds = NOW + 15;
    var unknown = new MarketplaceService.Session("unknown-session");
    assertThrows(IllegalArgumentException.class, () -> service.requests(unknown));
    assertThrows(IllegalArgumentException.class, () -> service.requests(null));
    assertThrows(IllegalArgumentException.class, () -> service.accept(otherSeller, id, 1));
    assertThrows(IllegalArgumentException.class, () -> service.accept(otherBuyer, id, 1));
    assertThrows(
        IllegalArgumentException.class,
        () -> service.counter(otherSeller, id, terms(NOW + 20, NOW + 25), 1));
    assertThrows(
        IllegalArgumentException.class,
        () -> service.counter(buyer, id, terms(NOW + 20, NOW + 25), 1));
    assertThrows(
        IllegalArgumentException.class, () -> service.declineOrWithdraw(otherBuyer, id, 1));
    assertThrows(
        IllegalArgumentException.class, () -> service.declineOrWithdraw(otherSeller, id, 1));
    assertEquals("PENDING", request(id).text("status"));
    assertTrue(notices(item).isEmpty());
    assertThrows(IllegalArgumentException.class, () -> service.accept(seller, id, 1));
    assertRejectedOnce(id, item, 1);
  }

  @Test
  void authorizedReadCatchesUpThenAllowsNewRequestWithoutRevivingOldRetryKey() {
    long item = listing("LEND"), id = proposal(item);
    clock.seconds = NOW + 15;
    assertTrue(
        service.requests(buyer).stream()
            .anyMatch(row -> row.number("id") == id && row.is("status", "REJECTED")));
    assertRejectedOnce(id, item, 1);
    long replay = service.propose(buyer, item, terms(NOW + 30, NOW + 35), "initial-" + item);
    assertEquals(id, replay);
    assertEquals("REJECTED", request(id).text("status"));
    long replacement = service.propose(buyer, item, terms(NOW + 30, NOW + 35), "replacement");
    assertNotEquals(id, replacement);
    assertEquals("PENDING", request(replacement).text("status"));
    assertEquals(
        1,
        count(
            "SELECT count(*) FROM requests WHERE listing_id=? AND status IN ('PENDING','COUNTERED')",
            item));
    assertEquals(2, count("SELECT count(*) FROM messages WHERE kind='FORMAL_OFFER'"));
  }

  @Test
  void startupCatchesUpOfflineExpiryImmediatelyAndOnlyOnceAcrossServices() {
    long item = listing("LEND"), id = proposal(item);
    service.close();
    clock.seconds = NOW + 100;
    try (var reopened = new MarketplaceService(path, clock, true)) {
      reopened.startMaintenance();
      assertRejectedOnce(id, item, 1);
      reopened.runMaintenance();
      service.runMaintenance();
      assertRejectedOnce(id, item, 1);
    }
  }

  @Test
  void scheduledWorkerRejectsExpiredProposalWithoutRequestPageAccess() throws Exception {
    long item = listing("LEND"), id = proposal(item);
    service.startMaintenance();
    clock.seconds = NOW + 15;
    long limit = System.nanoTime() + TimeUnit.SECONDS.toNanos(4);
    while (request(id).is("status", "PENDING") && System.nanoTime() < limit) Thread.sleep(20);
    assertRejectedOnce(id, item, 1);
  }

  @Test
  void concurrentMaintenanceAndStaleActionsSerializeAcrossIndependentServices() throws Exception {
    long item = listing("LEND"), id = proposal(item);
    clock.seconds = NOW + 15;
    try (var second = new MarketplaceService(path, clock, true);
        var executor = Executors.newFixedThreadPool(4)) {
      var start = new CountDownLatch(1);
      var first =
          executor.submit(
              () -> {
                start.await();
                service.runMaintenance();
                return null;
              });
      var other =
          executor.submit(
              () -> {
                start.await();
                second.runMaintenance();
                return null;
              });
      var accept =
          executor.submit(
              () -> {
                start.await();
                assertThrows(IllegalArgumentException.class, () -> second.accept(seller, id, 1));
                return null;
              });
      var counter =
          executor.submit(
              () -> {
                start.await();
                assertThrows(
                    IllegalArgumentException.class,
                    () -> service.counter(seller, id, terms(NOW + 30, NOW + 35), 1));
                return null;
              });
      start.countDown();
      first.get(20, TimeUnit.SECONDS);
      other.get(20, TimeUnit.SECONDS);
      accept.get(20, TimeUnit.SECONDS);
      counter.get(20, TimeUnit.SECONDS);
      assertRejectedOnce(id, item, 1);
    }
  }

  @Test
  void acceptedLoanStillUsesReturnFlowAndItsRequestRemainsApproved() {
    long item = listing("LEND"), id = proposal(item);
    long deal = service.accept(seller, id, 1);
    clock.seconds = NOW + 15;
    service.runMaintenance();
    assertEquals("APPROVED", request(id).text("status"));
    Row returned = database.transaction(c -> one(c, "SELECT * FROM deals WHERE id=?", deal));
    assertEquals("RETURNED", returned.text("status"));
    assertEquals(NOW + 15, returned.number("completed_at"));
    assertTrue(notices(item).isEmpty());
    assertEquals(
        0,
        count(
            "SELECT count(*) FROM audit WHERE action='BORROW_REQUEST_AUTO_REJECTED' AND subject_id=?",
            id));
    assertEquals("LIVE", service.detail(buyer, item, false).text("status"));
  }

  @ParameterizedTest
  @ValueSource(strings = {"SELL", "GIVEAWAY"})
  void saleAndGiveawayRequestsDoNotExpireUsingZeroBorrowingDates(String type) {
    long item = listing(type), id = proposal(item);
    clock.seconds = NOW + 100;
    service.runMaintenance();
    assertEquals("PENDING", request(id).text("status"));
    assertEquals(1, request(id).number("revision"));
    assertTrue(notices(item).isEmpty());
    long deal = service.accept(seller, id, 1);
    assertTrue(deal > 0);
  }

  @ParameterizedTest
  @ValueSource(strings = {"WITHDRAWN", "REJECTED", "CANCELLED"})
  void closedRequestsRetainTheirPreviousOutcome(String status) {
    long item = listing("LEND"), id = proposal(item);
    if (status.equals("WITHDRAWN")) service.declineOrWithdraw(buyer, id, 1);
    else if (status.equals("REJECTED")) service.declineOrWithdraw(seller, id, 1);
    else {
      long competing = service.propose(otherBuyer, item, terms(NOW + 20, NOW + 25), "competing");
      service.accept(seller, competing, 1);
    }
    long revision = request(id).number("revision");
    clock.seconds = NOW + 15;
    service.runMaintenance();
    assertEquals(status, request(id).text("status"));
    assertEquals(revision, request(id).number("revision"));
    assertTrue(notices(item).isEmpty());
  }
}
