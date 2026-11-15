package com.hkust.marketplace;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.*;
import java.nio.file.*;
import java.time.*;
import java.util.List;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

class MarketplaceAppRegressionTest {
  @TempDir Path temp;
  private MarketplaceApp app;
  private MarketplaceService service;
  private MarketplaceService.Session session;
  private MutableClock clock;

  private static final class MutableClock extends Clock {
    long seconds = Instant.parse("2026-11-12T06:00:00Z").getEpochSecond();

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
  void setup() throws Exception {
    clock = new MutableClock();
    service = new MarketplaceService(temp.resolve("ui-regression.db"), clock, true);
    session = service.login("admin@ust.hk", "AdminDemo!2026", "ADMIN");
    app = new MarketplaceApp();
    set("service", service);
    set("session", session);
  }

  @AfterEach
  void close() {
    service.close();
  }

  private void set(String name, Object value) throws Exception {
    Field f = MarketplaceApp.class.getDeclaredField(name);
    f.setAccessible(true);
    f.set(app, value);
  }

  private Object invoke(String name, Class<?> type, Object value) throws Exception {
    Method method = MarketplaceApp.class.getDeclaredMethod(name, type);
    method.setAccessible(true);
    try {
      return method.invoke(app, value);
    } catch (InvocationTargetException e) {
      if (e.getCause() instanceof RuntimeException runtime) throw runtime;
      throw e;
    }
  }

  @Test
  void adminReviewContextShowsAgreedTermsParticipantsAndVisibility() throws Exception {
    Row review = new Row();
    review.putAll(
        java.util.Map.of(
            "id",
            7,
            "deal_id",
            8,
            "listing_title",
            "Reviewed textbook",
            "listing_type",
            "SELL",
            "listing_status",
            "SOLD",
            "deal_type",
            "BOUGHT",
            "deal_status",
            "COMPLETED",
            "buyer",
            "realbuyer",
            "seller",
            "sellername"));
    review.put("anonymous", 1);
    review.put("hidden", 1);
    review.put("deal_price_cents", 7500);
    review.put("score", 5);
    review.put("comment", "Review text.");
    review.put("reply", "Seller reply.");
    String details = (String) invoke("adminReviewText", Row.class, review);
    for (String expected :
        List.of(
            "Listing: Reviewed textbook",
            "Deal #8",
            "Deal status: Completed",
            "Buyer: realbuyer",
            "Anonymous: Yes",
            "Hidden: Yes",
            "Agreed price: HK$75.00",
            "Review text.",
            "Seller reply.")) assertTrue(details.contains(expected), details);
    assertFalse(details.contains("Borrow start:"));
    review.put("deal_type", "BORROWED");
    review.put("listing_type", "LEND");
    review.put("deal_start_at", Instant.parse("2026-11-15T08:00:00Z").getEpochSecond());
    review.put("deal_end_at", Instant.parse("2026-11-15T09:00:00Z").getEpochSecond());
    details = (String) invoke("adminReviewText", Row.class, review);
    assertTrue(details.contains("Borrow start: 2026-11-15 16:00:00 (Hong Kong time)"));
    assertTrue(details.contains("Borrow end: 2026-11-15 17:00:00 (Hong Kong time)"));
    assertFalse(details.contains("Agreed price:"));
    review.put("deal_type", "RECEIVED");
    review.put("anonymous", 0);
    review.put("hidden", 0);
    review.put("reply", "");
    details = (String) invoke("adminReviewText", Row.class, review);
    assertTrue(details.contains("Anonymous: No"));
    assertTrue(details.contains("Hidden: No"));
    assertTrue(details.contains("No reply yet."));
    assertFalse(details.contains("Borrow start:"));
    assertFalse(details.contains("Agreed price:"));
  }

  @Test
  void nonexistentDatesAndInvalidTimesAreRejected() {
    for (String date :
        List.of(
            "2026-11-31 12:00:00",
            "2026-02-30 12:00:00",
            "2026-13-01 12:00:00",
            "2027-02-29 12:00:00",
            "2026-11-12 24:00:00",
            "invalid")) {
      IllegalArgumentException error =
          assertThrows(
              IllegalArgumentException.class, () -> invoke("parseDate", String.class, date), date);
      assertTrue(error.getMessage().contains("date must exist"));
    }
  }

  @Test
  void leapDayAndCanonicalConfirmationPreserveExactHongKongTime() throws Exception {
    long value = (long) invoke("parseDate", String.class, " 2028-02-29 12:34:56 ");
    assertEquals(
        LocalDateTime.of(2028, 2, 29, 12, 34, 56)
            .atZone(ZoneId.of("Asia/Hong_Kong"))
            .toEpochSecond(),
        value);
    assertEquals("2028-02-29 12:34:56", invoke("date", Object.class, value));
  }

  @Test
  void currentValidSessionAllowsFinalAction() throws Exception {
    assertDoesNotThrow(
        () -> invoke("requireCurrentSession", MarketplaceService.Session.class, session));
  }

  @Test
  void revokedSessionAbortsBeforeWritingCachedExport() throws Exception {
    service.logout(session);
    Path destination = temp.resolve("private-export.csv");
    assertThrows(
        IllegalArgumentException.class,
        () -> {
          invoke("requireCurrentSession", MarketplaceService.Session.class, session);
          Files.writeString(destination, "cached private data");
        });
    assertFalse(Files.exists(destination));
  }

  @Test
  void expiredSessionCannotAuthorizeFinalAction() {
    clock.seconds += 28801;
    assertThrows(
        IllegalArgumentException.class,
        () -> invoke("requireCurrentSession", MarketplaceService.Session.class, session));
  }

  @Test
  void replacementSessionCannotApproveAnOldDialog() throws Exception {
    var replacement = service.login("admin@ust.hk", "AdminDemo!2026", "ADMIN");
    set("session", replacement);
    IllegalArgumentException error =
        assertThrows(
            IllegalArgumentException.class,
            () -> invoke("requireCurrentSession", MarketplaceService.Session.class, session));
    assertTrue(error.getMessage().contains("session changed"));
    assertDoesNotThrow(
        () -> invoke("requireCurrentSession", MarketplaceService.Session.class, replacement));
  }

  private long parseLending(String days, String hours) throws Exception {
    Method method =
        MarketplaceApp.class.getDeclaredMethod("lendingSeconds", String.class, String.class);
    method.setAccessible(true);
    try {
      return (long) method.invoke(app, days, hours);
    } catch (InvocationTargetException e) {
      if (e.getCause() instanceof RuntimeException error) throw error;
      throw e;
    }
  }

  @Test
  void lendingDaysAndHoursRoundTripExistingWholeSeconds() throws Exception {
    assertEquals(619200, parseLending("7", "4"));
    assertEquals(88200, parseLending("1", "0.5"));
    for (long seconds : List.of(5L, 7200L, 86400L, 90061L, 2592000L)) {
      String days = (String) invoke("lendingDays", long.class, seconds);
      String hours = (String) invoke("lendingHours", long.class, seconds);
      assertEquals(
          seconds, parseLending(days, hours), "Editing must not change existing borrowing limits");
    }
    assertEquals("7 days 4 hours", invoke("lendingPeriod", long.class, 619200L));
  }

  @Test
  void invalidLendingDaysAndHoursAreRejectedClearly() {
    for (String[] input :
        List.of(
            new String[] {"-1", "0"},
            new String[] {"1.5", "0"},
            new String[] {"1", "24"},
            new String[] {"0", "-1"},
            new String[] {"abc", "0"},
            new String[] {"9223372036854775807", "0"})) {
      var error =
          assertThrows(IllegalArgumentException.class, () -> parseLending(input[0], input[1]));
      assertTrue(error.getMessage().contains("days and hours"));
    }
  }

  private Object invokeMany(String name, Class<?>[] types, Object... values) throws Exception {
    Method method = MarketplaceApp.class.getDeclaredMethod(name, types);
    method.setAccessible(true);
    try {
      return method.invoke(app, values);
    } catch (InvocationTargetException error) {
      if (error.getCause() instanceof RuntimeException cause) throw cause;
      throw error;
    }
  }

  private long borrowingSeconds(String days, String hours, String minutes, String seconds)
      throws Exception {
    return (long)
        invokeMany(
            "borrowingSeconds",
            new Class<?>[] {String.class, String.class, String.class, String.class},
            days,
            hours,
            minutes,
            seconds);
  }

  private MarketplaceService.Terms borrowingTerms(
      Row listing, String start, String days, String hours, String minutes, String seconds)
      throws Exception {
    return (MarketplaceService.Terms)
        invokeMany(
            "borrowingTerms",
            new Class<?>[] {
              Row.class, String.class, String.class, String.class, String.class, String.class
            },
            listing,
            start,
            days,
            hours,
            minutes,
            seconds);
  }

  @Test
  void explicitBorrowingUnitsConvertExactlyWithoutLosingSeconds() throws Exception {
    assertEquals(0, borrowingSeconds("0", "0", "0", "0"));
    assertEquals(5, borrowingSeconds("0", "0", "0", "5"));
    assertEquals(93784, borrowingSeconds("1", "2", "3", "4"));
    assertEquals(2591999, borrowingSeconds("29", "23", "59", "59"));
    assertEquals(2592000, borrowingSeconds("30", "0", "0", "0"));
    assertEquals(93784, borrowingSeconds(" 01 ", " 02 ", "03", "04"));
    long remainder = Long.MAX_VALUE % 86400;
    assertEquals(
        Long.MAX_VALUE,
        borrowingSeconds(
            Long.toString(Long.MAX_VALUE / 86400),
            Long.toString(remainder / 3600),
            Long.toString(remainder % 3600 / 60),
            Long.toString(remainder % 60)));
  }

  @Test
  void invalidBorrowingUnitsRejectNegativesDecimalsRangesAndOverflow() {
    for (String[] units :
        List.of(
            new String[] {"-1", "0", "0", "0"},
            new String[] {"0", "-1", "0", "0"},
            new String[] {"0", "0", "-1", "0"},
            new String[] {"0", "0", "0", "-1"},
            new String[] {"1.5", "0", "0", "0"},
            new String[] {"0", "1.0", "0", "0"},
            new String[] {"0", "0", "0.5", "0"},
            new String[] {"0", "0", "0", "5.0"},
            new String[] {"0", "24", "0", "0"},
            new String[] {"0", "0", "60", "0"},
            new String[] {"0", "0", "0", "60"},
            new String[] {"", "0", "0", "5"},
            new String[] {"0", " ", "0", "5"},
            new String[] {"0", "0", null, "5"},
            new String[] {"0", "0", "0", "5s"},
            new String[] {"0", "0", "0", "1e1"},
            new String[] {"9223372036854775808", "0", "0", "0"},
            new String[] {Long.toString(Long.MAX_VALUE), "0", "0", "0"},
            new String[] {Long.toString(Long.MAX_VALUE / 86400), "23", "59", "59"})) {
      var error =
          assertThrows(
              IllegalArgumentException.class,
              () -> borrowingSeconds(units[0], units[1], units[2], units[3]));
      assertTrue(error.getMessage().contains("whole nonnegative duration units"));
    }
  }

  @Test
  void derivedBorrowingEndUsesStrictHongKongStartAndHandlesLeapDay() throws Exception {
    String start = "2028-02-29 12:34:56";
    long startSeconds =
        LocalDateTime.of(2028, 2, 29, 12, 34, 56)
            .atZone(ZoneId.of("Asia/Hong_Kong"))
            .toEpochSecond();
    long end =
        (long) invokeMany("borrowingEnd", new Class<?>[] {String.class, long.class}, start, 93784L);
    assertEquals(startSeconds + 93784, end);
    assertEquals("2028-03-01 14:38:00", invoke("date", Object.class, end));
    assertEquals(
        startSeconds,
        invokeMany("borrowingEnd", new Class<?>[] {String.class, long.class}, start, 0L));
    IllegalArgumentException invalidDate =
        assertThrows(
            IllegalArgumentException.class,
            () ->
                invokeMany(
                    "borrowingEnd",
                    new Class<?>[] {String.class, long.class},
                    "2028-02-30 12:34:56",
                    5L));
    assertTrue(invalidDate.getMessage().contains("date must exist"));
    for (long invalidDuration : List.of(-1L, Long.MAX_VALUE))
      assertThrows(
          IllegalArgumentException.class,
          () ->
              invokeMany(
                  "borrowingEnd",
                  new Class<?>[] {String.class, long.class},
                  start,
                  invalidDuration));
    assertThrows(
        IllegalArgumentException.class,
        () ->
            invokeMany(
                "borrowingEnd",
                new Class<?>[] {String.class, long.class},
                "1970-01-01 08:00:00",
                Long.MAX_VALUE));
  }

  @Test
  void borrowingTermsUseConfiguredMinimumAndLatestListingLimit() throws Exception {
    Row listing = new Row();
    listing.put("duration_seconds", 7L * 86400);
    String start = "2028-02-29 12:34:56";
    var fiveSeconds = borrowingTerms(listing, start, "0", "0", "0", "5");
    assertEquals(5, fiveSeconds.end() - fiveSeconds.start());
    assertEquals(0, fiveSeconds.price());
    assertEquals(
        7L * 86400, borrowingTerms(listing, start, "7", "0", "0", "0").end() - fiveSeconds.start());
    assertThrows(
        IllegalArgumentException.class, () -> borrowingTerms(listing, start, "0", "0", "0", "4"));
    assertThrows(
        IllegalArgumentException.class, () -> borrowingTerms(listing, start, "7", "0", "0", "1"));
    listing.put("duration_seconds", 3600L);
    assertThrows(
        IllegalArgumentException.class, () -> borrowingTerms(listing, start, "0", "2", "0", "0"));
    listing.put("duration_seconds", 40L * 86400);
    assertThrows(
        IllegalArgumentException.class, () -> borrowingTerms(listing, start, "30", "0", "0", "1"));
    try (var normal = new MarketplaceService(temp.resolve("normal-duration.db"), false)) {
      set("service", normal);
      assertThrows(
          IllegalArgumentException.class, () -> borrowingTerms(listing, start, "0", "0", "0", "5"));
      var normalTerms = borrowingTerms(listing, start, "0", "2", "0", "0");
      assertEquals(7200, normalTerms.end() - normalTerms.start());
    }
  }

  @Test
  void notificationFlagsDisplayAsYesNo() throws Exception {
    Method method = MarketplaceApp.class.getDeclaredMethod("display", Row.class, String.class);
    method.setAccessible(true);
    Row row = new Row();
    row.put("urgent", 1);
    row.put("is_read", 0);
    assertEquals("Yes", method.invoke(app, row, "urgent"));
    assertEquals("No", method.invoke(app, row, "is_read"));
    row.put("urgent", 0);
    row.put("is_read", 1);
    assertEquals("No", method.invoke(app, row, "urgent"));
    assertEquals("Yes", method.invoke(app, row, "is_read"));
  }

  @Test
  void borrowGuidanceUsesTheSelectedSellerLimitAndTestingMinimum() throws Exception {
    Row listing = new Row();
    listing.put("duration_seconds", 7L * 86400);
    String guidance = (String) invoke("borrowGuidance", Row.class, listing);
    assertTrue(guidance.contains("5 seconds (testing mode)"));
    assertTrue(guidance.contains("Maximum for this listing: 7 days 0 hours"));
    listing.put("duration_seconds", 3L * 3600);
    guidance = (String) invoke("borrowGuidance", Row.class, listing);
    assertTrue(guidance.contains("Maximum for this listing: 0 days 3 hours"));
    assertFalse(guidance.contains("7 days"));
    listing.put("duration_seconds", 40L * 86400);
    assertTrue(
        ((String) invoke("borrowGuidance", Row.class, listing))
            .contains("Maximum for this listing: 30 days 0 hours"));
  }

  @Test
  void normalBorrowGuidanceDoesNotAdvertiseTheTestingPrivilege() throws Exception {
    try (MarketplaceService normal =
        new MarketplaceService(temp.resolve("normal-hints.db"), false)) {
      set("service", normal);
      Row listing = new Row();
      listing.put("duration_seconds", 86400L);
      String guidance = (String) invoke("borrowGuidance", Row.class, listing);
      assertTrue(guidance.contains("Minimum borrow time: 7200 seconds"));
      assertFalse(guidance.contains("testing mode"));
    }
  }

  private Row request(String type) {
    Row request = new Row();
    request.put("id", 987654);
    request.put("listing_id", 876543);
    request.put("title", "Calculator #123");
    request.put("buyer", "alice");
    request.put("seller", "charlie");
    request.put("type", type);
    request.put("price_cents", 0);
    request.put("start_at", 0);
    request.put("end_at", 0);
    request.put("location", "Library");
    return request;
  }

  private String confirmation(Row request, String role, boolean accepting) throws Exception {
    Row viewer = new Row();
    viewer.put("role", role);
    set("me", viewer);
    Method method =
        MarketplaceApp.class.getDeclaredMethod("requestConfirmation", Row.class, boolean.class);
    method.setAccessible(true);
    return (String) method.invoke(app, request, accepting);
  }

  @Test
  void saleConfirmationKeepsRealZeroPriceAndItemNumbersWithoutTechnicalIdsOrDates()
      throws Exception {
    String message = confirmation(request("SELL"), "SELLER", true);
    assertTrue(message.contains("Accept request for Calculator #123?"));
    assertTrue(message.contains("Buyer: alice"));
    assertTrue(message.contains("Offer: HK$0.00"));
    assertTrue(message.contains("Meet-up: Library"));
    assertFalse(message.contains("Seller:"));
    assertFalse(message.contains("987654"));
    assertFalse(message.contains("876543"));
    assertFalse(message.contains("Borrow:"));
    assertFalse(message.contains(" to "));
  }

  @Test
  void borrowConfirmationUsesHongKongDatesAndFiveSecondDurationWithoutAPrice() throws Exception {
    Row request = request("LEND");
    long start = Instant.parse("2026-11-12T06:00:00Z").getEpochSecond();
    request.put("start_at", start);
    request.put("end_at", start + 5);
    String message = confirmation(request, "BUYER", true);
    assertTrue(message.contains("Accept seller counter for Calculator #123?"));
    assertTrue(message.contains("Seller: charlie"));
    assertTrue(message.contains("2026-11-12 14:00:00 to 2026-11-12 14:00:05 (Hong Kong time)"));
    assertTrue(message.contains("Duration: 5 seconds"));
    assertFalse(message.contains("Buyer:"));
    assertFalse(message.contains("HK$"));
    assertFalse(message.contains("987654"));
  }

  @Test
  void giveawayDeclineUsesItsFreeTermsWithoutUnrelatedMoneyDatesOrAcceptanceWarnings()
      throws Exception {
    Row request = request("GIVEAWAY");
    request.put("location", "");
    String message = confirmation(request, "SELLER", false);
    assertTrue(message.contains("Decline request for Calculator #123?"));
    assertTrue(message.contains("Free giveaway"));
    assertFalse(message.contains("HK$"));
    assertFalse(message.contains("Borrow:"));
    assertFalse(message.contains("Meet-up:"));
    assertFalse(message.contains("987654"));
    assertFalse(message.contains("Availability"));
    assertTrue(
        confirmation(request, "BUYER", false).contains("Withdraw request / decline counter"));
  }

  @Test
  void nonLendingDetailsOmitZeroLoanLimitsAndEmptyOptionalLabels() throws Exception {
    for (String type : List.of("SELL", "GIVEAWAY")) {
      Row listing = new Row();
      listing.put("type", type);
      listing.put("duration_seconds", 0);
      listing.put("secondary_category", "");
      listing.put("bio", " ");
      listing.put("reason", "");
      listing.put("view_count", 0);
      assertEquals("Views: 0", invoke("listingExtraDetails", Row.class, listing));
      listing.remove("view_count");
      assertEquals("", invoke("listingExtraDetails", Row.class, listing));
    }
  }

  @Test
  void lendingDetailsRetainTheActualLimitAndNonblankHistoryNotes() throws Exception {
    Row listing = new Row();
    listing.put("type", "LEND");
    listing.put("duration_seconds", 7L * 86400 + 4L * 3600);
    listing.put("secondary_category", "Electronics");
    listing.put("bio", "Meet at Library #2");
    listing.put("reason", "Removed after complaint #17");
    String details = (String) invoke("listingExtraDetails", Row.class, listing);
    assertTrue(details.contains("Maximum loan: 7 days 4 hours"));
    assertTrue(details.contains("Secondary category: Electronics"));
    assertTrue(details.contains("Seller bio: Meet at Library #2"));
    assertTrue(details.contains("Moderation reason: Removed after complaint #17"));
    assertFalse(details.contains("Views:"));
  }
}
