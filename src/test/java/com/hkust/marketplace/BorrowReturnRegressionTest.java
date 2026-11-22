package com.hkust.marketplace;

import static com.hkust.marketplace.Database.execute;
import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Regression checks for borrowing returns at the due-date boundary and during catch-up. */
class BorrowReturnRegressionTest {
  @TempDir Path temp;

  private static final String PASSWORD = "BorrowReturn!2026";
  private MarketplaceService service;
  private MutableClock clock;
  private MarketplaceService.Session admin;
  private MarketplaceService.Session seller;
  private MarketplaceService.Session buyer;
  private long sellerId;

  private record Loan(long listingId, long dealId, long due) {}

  private static final class MutableClock extends Clock {
    private long seconds = Instant.parse("2026-11-30T15:59:00Z").getEpochSecond();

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
    clock = new MutableClock();
    service = new MarketplaceService(temp.resolve("borrow-return.db"), clock, true);
    admin = service.login("admin@ust.hk", "AdminDemo!2026", "ADMIN");
    sellerId =
        service.register(
            "return-seller", "Return Seller", PASSWORD, PASSWORD, "SELLER", "", "", "");
    service.register("return-buyer", "Return Buyer", PASSWORD, PASSWORD, "BUYER", "", "", "");
    seller = service.login("return-seller", PASSWORD, "SELLER");
    buyer = service.login("return-buyer", PASSWORD, "BUYER");
  }

  @AfterEach
  void tearDown() {
    service.close();
  }

  private Loan createLoan() {
    var input =
        new MarketplaceService.ListingInput(
            "Return regression item",
            "Books",
            "",
            "LEND",
            "USED",
            "An item for deterministic borrowing-return checks.",
            0,
            2592000,
            "Library",
            ListingPhotoFixtures.one());
    long listing = service.saveListing(seller, 0, sellerId, input, true, 0);
    service.moderate(
        admin, listing, true, "", service.detail(admin, listing, false).number("revision"));
    long due = clock.seconds + 30;
    long request =
        service.propose(
            buyer,
            listing,
            new MarketplaceService.Terms(0, clock.seconds + 10, due),
            UUID.randomUUID().toString());
    Row pending =
        service.requests(seller).stream()
            .filter(row -> row.number("id") == request)
            .findFirst()
            .orElseThrow();
    long deal = service.accept(seller, request, pending.number("revision"));
    return new Loan(listing, deal, due);
  }

  private Row deal(Loan loan) {
    return service.deals(buyer).stream()
        .filter(row -> row.number("id") == loan.dealId())
        .findFirst()
        .orElseThrow();
  }

  private List<Row> notifications(
      MarketplaceService.Session recipient, Loan loan, String category) {
    return service.notifications(recipient, false).stream()
        .filter(row -> row.number("ref_id") == loan.listingId() && row.is("category", category))
        .toList();
  }

  private void assertSingleReturnEffects(Loan loan) {
    Row returned = deal(loan);
    assertEquals("RETURNED", returned.text("status"));
    assertEquals(loan.due(), returned.number("completed_at"));
    assertEquals(1, returned.number("reminded"));
    assertEquals(1, notifications(buyer, loan, "BORROW_REMINDER").size());
    assertEquals(1, notifications(buyer, loan, "DEAL_COMPLETED").size());
    assertEquals(1, notifications(seller, loan, "DEAL_COMPLETED").size());
  }

  @Test
  void beforeDueSelfReturnKeepsTheActualReturnTime() {
    Loan loan = createLoan();
    clock.seconds += 15;

    service.complete(buyer, loan.dealId());

    assertEquals("RETURNED", deal(loan).text("status"));
    assertEquals(clock.seconds, deal(loan).number("completed_at"));
    assertEquals("", deal(loan).text("overdue"));
    assertEquals(0, deal(loan).number("reminded"));
    assertTrue(notifications(buyer, loan, "BORROW_REMINDER").isEmpty());
    assertEquals("LIVE", service.detail(admin, loan.listingId(), false).text("status"));
    clock.seconds = loan.due() + 120;
    service.runMaintenance();
    assertEquals(loan.due() - 15, deal(loan).number("completed_at"));
    assertEquals("OVERDUE", deal(loan).text("overdue"));
    assertTrue(notifications(buyer, loan, "BORROW_REMINDER").isEmpty());
  }

  @Test
  void automaticReturnStaysOverdueUntilTheOwningSellerConfirmsReceipt() {
    Loan loan = createLoan();
    service.register("other-return-seller", "Other Seller", PASSWORD, PASSWORD, "SELLER", "", "", "");
    var other = service.login("other-return-seller", PASSWORD, "SELLER");
    assertThrows(IllegalArgumentException.class, () -> service.confirmBorrowReturn(seller, loan.dealId()));
    assertEquals("", deal(loan).text("overdue"));

    clock.seconds = loan.due();
    service.runMaintenance();
    Row returned = service.deals(admin).getFirst();
    assertEquals("RETURNED", returned.text("status"));
    assertEquals("OVERDUE", returned.text("overdue"));
    assertNull(returned.get("return_confirmed_at"));
    assertEquals("LIVE", service.detail(admin, loan.listingId(), false).text("status"));
    for (var denied : List.of(admin, buyer, other))
      assertThrows(IllegalArgumentException.class, () -> service.confirmBorrowReturn(denied, loan.dealId()));

    clock.seconds += 20;
    service.confirmBorrowReturn(seller, loan.dealId());
    long receipt = clock.seconds;
    clock.seconds += 1;
    service.confirmBorrowReturn(seller, loan.dealId());
    service.runMaintenance();
    try (MarketplaceService restarted = new MarketplaceService(temp.resolve("borrow-return.db"), clock, true)) {
      Row confirmed = restarted.deals(admin).getFirst();
      assertEquals(receipt, confirmed.number("return_confirmed_at"));
      assertEquals(loan.due(), confirmed.number("completed_at"));
      assertEquals("RETURNED", confirmed.text("status"));
      assertEquals("", confirmed.text("overdue"));
    }
    assertSingleReturnEffects(loan);
  }

  @Test
  void legacyDatabaseKeepsPriorReturnsWithoutInventingSellerReceipts() {
    Loan loan = createLoan();
    clock.seconds = loan.due();
    service.runMaintenance();
    var database = new Database(temp.resolve("borrow-return.db"));
    database.transaction(c -> {
      execute(c, "ALTER TABLE deals DROP COLUMN return_confirmed_at");
      return null;
    });
    try (MarketplaceService migrated = new MarketplaceService(temp.resolve("borrow-return.db"), clock, true)) {
      Row returned = migrated.deals(admin).getFirst();
      assertEquals(loan.dealId(), returned.number("id"));
      assertEquals(loan.due(), returned.number("completed_at"));
      assertEquals("RETURNED", returned.text("status"));
      assertEquals("OVERDUE", returned.text("overdue"));
      assertNull(returned.get("return_confirmed_at"));
    }
  }

  @Test
  void overdueSelfReturnUsesDueTimeAndSendsOneCatchUpReminder() {
    Loan loan = createLoan();
    clock.seconds = loan.due() + 90;

    service.complete(buyer, loan.dealId());

    assertSingleReturnEffects(loan);
    assertTrue(
        notifications(buyer, loan, "BORROW_REMINDER")
            .getFirst()
            .text("message")
            .contains("The return date has passed."));
    assertEquals("LIVE", service.detail(admin, loan.listingId(), false).text("status"));
    Row completedStatistic =
        service.statistics(seller, 0, clock.seconds, false).stream()
            .filter(row -> row.is("metric", "Completed deals"))
            .findFirst()
            .orElseThrow();
    assertEquals("2026-11", completedStatistic.text("period"));

    service.runMaintenance();
    service.runMaintenance();
    IllegalArgumentException duplicate =
        assertThrows(IllegalArgumentException.class, () -> service.complete(buyer, loan.dealId()));
    assertEquals("Deal has already completed or returned.", duplicate.getMessage());
    assertSingleReturnEffects(loan);
  }

  @Test
  void buyerFirstAndWorkerFirstHaveTheSameExpiredOutcome() {
    Loan buyerFirst = createLoan();
    Loan workerFirst = createLoan();
    clock.seconds = buyerFirst.due() + 60;

    service.complete(buyer, buyerFirst.dealId());
    service.runMaintenance();

    assertSingleReturnEffects(buyerFirst);
    assertSingleReturnEffects(workerFirst);
    assertEquals(deal(buyerFirst).number("completed_at"), deal(workerFirst).number("completed_at"));
    assertThrows(
        IllegalArgumentException.class, () -> service.complete(buyer, workerFirst.dealId()));
    service.runMaintenance();
    assertSingleReturnEffects(buyerFirst);
    assertSingleReturnEffects(workerFirst);
  }

  @Test
  void reminderAlreadyDeliveredBeforeDueIsNotSentAgainAtLateSelfReturn() {
    Loan loan = createLoan();
    clock.seconds = loan.due() - 5;
    service.runMaintenance();
    assertEquals(1, notifications(buyer, loan, "BORROW_REMINDER").size());
    assertFalse(
        notifications(buyer, loan, "BORROW_REMINDER")
            .getFirst()
            .text("message")
            .contains("The return date has passed."));
    clock.seconds = loan.due() + 2;

    service.complete(buyer, loan.dealId());

    assertSingleReturnEffects(loan);
  }

  @Test
  void exactDueTimeIsAnExpiredReturn() {
    Loan loan = createLoan();
    clock.seconds = loan.due();

    service.complete(buyer, loan.dealId());

    assertSingleReturnEffects(loan);
    assertTrue(
        notifications(buyer, loan, "BORROW_REMINDER")
            .getFirst()
            .text("message")
            .contains("The return date has passed."));
  }

  @Test
  void removedAndInactiveSellerListingsAreNotRestoredByOverdueSelfReturn() {
    Loan removed = createLoan();
    Loan inactiveSeller = createLoan();
    service.removeListing(admin, removed.listingId(), "Retain removal after return", false);
    service.accountStatus(admin, sellerId, "DEACTIVATED");
    clock.seconds = removed.due() + 1;

    service.complete(buyer, removed.dealId());
    service.complete(buyer, inactiveSeller.dealId());
    service.runMaintenance();

    assertEquals("RETURNED", deal(removed).text("status"));
    assertEquals("RETURNED", deal(inactiveSeller).text("status"));
    assertEquals(removed.due(), deal(removed).number("completed_at"));
    assertEquals(inactiveSeller.due(), deal(inactiveSeller).number("completed_at"));
    assertEquals("REMOVED", service.detail(admin, removed.listingId(), false).text("status"));
    assertNotEquals(
        "LIVE", service.detail(admin, inactiveSeller.listingId(), false).text("status"));
    assertEquals(1, notifications(buyer, removed, "BORROW_REMINDER").size());
    assertEquals(1, notifications(buyer, inactiveSeller, "BORROW_REMINDER").size());
  }

  @Test
  void unauthorizedExpiredReturnDoesNotEmitReminderOrChangeDeal() {
    Loan loan = createLoan();
    clock.seconds = loan.due() + 1;

    IllegalArgumentException denied =
        assertThrows(IllegalArgumentException.class, () -> service.complete(seller, loan.dealId()));

    assertEquals("This role cannot perform that action.", denied.getMessage());
    assertEquals("ACTIVE", deal(loan).text("status"));
    assertEquals(0, deal(loan).number("completed_at"));
    assertEquals(0, deal(loan).number("reminded"));
    assertTrue(notifications(buyer, loan, "BORROW_REMINDER").isEmpty());
  }
}
