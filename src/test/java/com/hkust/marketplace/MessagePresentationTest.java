package com.hkust.marketplace;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Real retained-history and presentation checks using isolated SQLite data. */
class MessagePresentationTest {
  @TempDir Path temp;
  private static final String PASSWORD = "Presentation!2026";
  private static final String TITLE = "Campus camera #123";
  private MarketplaceService service;
  private MarketplaceService.Session admin, seller, buyer, outsider;
  private long sellerId, item;
  private Path database;
  private MutableClock clock;

  private static final class MutableClock extends Clock {
    long seconds = Instant.parse("2026-11-13T08:00:00Z").getEpochSecond();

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
  void setUp() {
    database = temp.resolve("presentation.db");
    clock = new MutableClock();
    service = new MarketplaceService(database, clock, true);
    admin = service.login("admin@ust.hk", "AdminDemo!2026", "ADMIN");
    sellerId =
        service.register("display-seller", "Seller", PASSWORD, PASSWORD, "SELLER", "", "", "");
    service.register("display-buyer", "Buyer", PASSWORD, PASSWORD, "BUYER", "", "", "");
    service.register("display-outsider", "Outsider", PASSWORD, PASSWORD, "BUYER", "", "", "");
    seller = service.login("display-seller", PASSWORD, "SELLER");
    buyer = service.login("display-buyer", PASSWORD, "BUYER");
    outsider = service.login("display-outsider", PASSWORD, "BUYER");
    item = publish("LEND");
  }

  @AfterEach
  void tearDown() {
    service.close();
  }

  private long publish(String type) {
    long id =
        service.saveListing(
            seller,
            0,
            sellerId,
            new MarketplaceService.ListingInput(
                TITLE,
                "Electronics",
                "",
                type,
                "USED",
                "A retained item.",
                type.equals("SELL") ? 1000 : 0,
                type.equals("LEND") ? 7 * 86400 : 0,
                "Library",
                ListingPhotoFixtures.one()),
            true,
            0);
    service.moderate(admin, id, true, "", service.detail(admin, id, false).number("revision"));
    return id;
  }

  private Row inject(
      MarketplaceService.Session recipient,
      String category,
      String body,
      Long ref,
      boolean archived) {
    long recipientId = service.profile(recipient).number("id");
    long id =
        new Database(database)
            .transaction(
                c ->
                    Database.insert(
                        c,
                        "INSERT INTO notifications(user_id,category,message,ref_id,created_at,archived) VALUES(?,?,?,?,?,?)",
                        recipientId,
                        category,
                        body,
                        ref,
                        clock.seconds,
                        archived ? 1 : 0));
    return service.notifications(recipient, archived).stream()
        .filter(n -> n.number("id") == id)
        .findFirst()
        .orElseThrow();
  }

  private Row notice(MarketplaceService.Session recipient, String category, long reference) {
    return service.notifications(recipient, false).stream()
        .filter(n -> n.is("category", category) && n.number("ref_id") == reference)
        .findFirst()
        .orElseThrow();
  }

  @Test
  void oldChatNotificationUsesItsListingWithoutRemovingTitleNumbers() {
    String original = "New message in conversation #456";
    Row note = inject(buyer, "NEW_MESSAGE", original, item, false);
    assertEquals("New message about " + TITLE + ".", note.text("display_message"));
    assertEquals(original, note.text("message"));
    assertTrue(note.text("context").contains(TITLE));
    assertEquals(
        original,
        new Database(database)
            .transaction(
                c ->
                    Database.one(
                        c, "SELECT message FROM notifications WHERE id=?", note.number("id")))
            .text("message"));
    assertTrue(service.notifications(outsider, false).isEmpty());
    assertThrows(
        IllegalArgumentException.class,
        () -> service.notificationAction(outsider, note.number("id"), "read"));
  }

  @Test
  void archivedLegacyReminderShowsHongKongDateAcrossTheUtcDayBoundary() {
    String original = "Borrow #991 due 2026-11-12T18:00:00Z (catch-up)";
    Row note = inject(buyer, "BORROW_REMINDER", original, item, true);
    assertEquals(
        "Return reminder for " + TITLE + ": due 13 Nov 2026, 02:00:00 (Hong Kong time).",
        note.text("display_message"));
    assertEquals(original, note.text("message"));
    assertTrue(service.notifications(buyer, false).isEmpty());
    assertFalse(note.text("display_message").contains("catch-up"));
    assertFalse(note.text("display_message").contains("#991"));
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "Deal #12: RETURNED",
        "Deal #12: COMPLETED",
        "Deal #12: RETURNED. You can now rate the seller.",
        "Deal #12: COMPLETED. You can now rate the seller."
      })
  void legacyCompletionRetainsOutcomeAndRatingPromptWithoutDealNumbers(String original) {
    Row note = inject(buyer, "DEAL_COMPLETED", original, item, false);
    assertTrue(
        note.text("display_message")
            .startsWith(original.contains("RETURNED") ? "Returned: " : "Completed: "));
    assertTrue(note.text("display_message").contains(TITLE));
    assertFalse(note.text("display_message").contains("Deal #12"));
    assertEquals(
        original.contains("You can now rate"),
        note.text("display_message").contains("You can now rate"));
    assertEquals(original, note.text("message"));
  }

  @Test
  void reportResolutionRetainsEveryUserWrittenNumberAndLine() {
    service.report(buyer, item, false, "Please inspect model #123.");
    long report = service.reports(admin).getFirst().number("id");
    String resolution = "Model #123 is valid.\nCheck evidence #456 and order 789.";
    Row old =
        inject(buyer, "REPORT_UPDATE", "Report #" + report + ": " + resolution, report, false);
    assertEquals("Report update: " + resolution, old.text("display_message"));
    service.resolveReport(admin, report, false, resolution);
    Row current = notice(buyer, "REPORT_UPDATE", report);
    assertEquals("Your report was dismissed: " + resolution, current.text("display_message"));
    Row administrative = notice(admin, "REPORT_UPDATE", report);
    assertEquals(administrative.text("message"), administrative.text("display_message"));
    assertTrue(administrative.text("display_message").contains("report #"));
  }

  @ParameterizedTest
  @ValueSource(strings = {"NEW_MESSAGE", "BORROW_REMINDER", "DEAL_COMPLETED", "REPORT_UPDATE"})
  void missingReferenceFallsBackWithoutLeakingLegacyRecordNumbers(String category) {
    String body =
        switch (category) {
          case "NEW_MESSAGE" -> "New message in conversation #998877";
          case "BORROW_REMINDER" -> "Borrow #998877 due invalid-date (catch-up)";
          case "DEAL_COMPLETED" -> "Deal #998877: COMPLETED";
          default -> "Report #998877: Evidence #123 checked.";
        };
    Row note =
        inject(buyer, category, body, category.equals("NEW_MESSAGE") ? null : 999999L, false);
    assertFalse(note.text("display_message").contains("998877"));
    assertEquals("No related item", note.text("context"));
    assertFalse(note.text("display_message").isBlank());
    if (category.equals("REPORT_UPDATE")) assertTrue(note.text("display_message").contains("#123"));
  }

  @Test
  void freeTextAndReplyContentAreNotSanitizedAsSystemPrefixes() {
    String body = "Report #123: my camera is #456. New message in conversation #789";
    assertEquals(body, inject(buyer, "REVIEW_REPLY", body, null, false).text("display_message"));
    long thread = service.openChat(buyer, item, 0);
    String text = "Formal borrow: 2026-11-12T18:00:00Z to 2026-11-12T19:00:00Z";
    service.sendMessage(buyer, thread, text, "literal-text");
    Row raw = service.messages(seller, thread, text).getFirst();
    assertEquals(
        text, ConversationPane.messageViews(List.of(raw), "display-seller").getFirst().content());
  }

  @Test
  void oldFormalSnapshotsStayStoredAndSearchableInBothTimeRepresentations() {
    long thread = service.openChat(buyer, item, 0);
    String original = "Counter: Formal borrow: 2026-11-12T18:00:00Z to 2026-11-12T19:00:05Z";
    long message =
        new Database(database)
            .transaction(
                c ->
                    Database.insert(
                        c,
                        "INSERT INTO messages(thread_id,sender_id,kind,content,created_at,operation_key) VALUES(?,?,?,?,?,?)",
                        thread,
                        sellerId,
                        "FORMAL_OFFER",
                        original,
                        clock.seconds,
                        "old-formal-snapshot"));
    Row raw = service.messages(buyer, thread, "2026-11-12T18:00:00Z").getFirst();
    String visible =
        ConversationPane.messageViews(List.of(raw), "display-buyer").getFirst().content();
    assertEquals(
        "Counter: Formal borrow: 13 Nov 2026, 02:00:00 to 13 Nov 2026, 03:00:05 (Hong Kong time)",
        visible);
    assertEquals(1, service.messages(buyer, thread, "13 Nov 2026, 02:00:00").size());
    assertEquals(1, service.messages(seller, thread, "HONG KONG TIME").size());
    assertEquals(original, raw.text("content"));
    assertEquals(
        original,
        new Database(database)
            .transaction(c -> Database.one(c, "SELECT content FROM messages WHERE id=?", message))
            .text("content"));
    assertThrows(
        IllegalArgumentException.class, () -> service.messages(outsider, thread, "13 Nov"));
    assertThrows(IllegalArgumentException.class, () -> service.messages(admin, thread, "13 Nov"));
  }

  @Test
  void newBorrowingNotificationsAndFormalMessagesUseReadableNamesAndTime() {
    long start = clock.seconds + 60, end = start + 5;
    long request =
        service.propose(buyer, item, new MarketplaceService.Terms(0, start, end), "new-borrow");
    long thread = service.openChat(buyer, item, 0);
    String formal = service.messages(buyer, thread, "").getFirst().text("content");
    assertEquals(
        "Formal borrow: 13 Nov 2026, 16:01:00 to 13 Nov 2026, 16:01:05 (Hong Kong time)", formal);
    Row chat = notice(seller, "NEW_MESSAGE", item);
    assertEquals(
        "New message from display-buyer about " + TITLE + ".", chat.text("display_message"));
    long deal =
        service.accept(seller, request, service.requests(seller).getFirst().number("revision"));
    clock.seconds = end + 10;
    service.complete(buyer, deal);
    Row reminder = notice(buyer, "BORROW_REMINDER", item);
    assertTrue(reminder.text("display_message").contains("13 Nov 2026, 16:01:05 (Hong Kong time)"));
    assertTrue(reminder.text("display_message").contains("The return date has passed."));
    assertFalse(reminder.text("message").contains("Borrow #"));
    assertEquals(
        "Returned: " + TITLE + ". You can now rate the seller.",
        notice(buyer, "DEAL_COMPLETED", item).text("display_message"));
    assertEquals(
        "Returned: " + TITLE + ".", notice(seller, "DEAL_COMPLETED", item).text("display_message"));
  }

  @Test
  void reviewReportPresentationDoesNotRevealAnAnonymousBuyersIdentity() {
    long sale = publish("SELL");
    long request =
        service.propose(buyer, sale, new MarketplaceService.Terms(900, 0, 0), "sale-for-review");
    long deal =
        service.accept(seller, request, service.requests(seller).getFirst().number("revision"));
    service.complete(buyer, deal);
    long review = service.review(buyer, deal, 5, "Anonymous feedback with model #123", true);
    service.report(seller, review, true, "Inspect feedback");
    long report = service.reports(admin).getFirst().number("id");
    service.resolveReport(admin, report, true, "Evidence #123 verified.");
    Row result = notice(seller, "REPORT_UPDATE", report);
    assertEquals(
        "Your report has been reviewed: Evidence #123 verified.", result.text("display_message"));
    assertFalse(result.text("context").contains("display-buyer"));
    assertFalse(result.text("display_message").contains("display-buyer"));
    service.logout(seller);
    assertThrows(IllegalArgumentException.class, () -> service.notifications(seller, false));
  }

  @Test
  void unrecognizedFormalContentIsPreservedRatherThanGuessed() {
    Row row = new Row();
    row.put("kind", "FORMAL_OFFER");
    row.put("content", "Formal borrow: bad-date to unknown-date");
    assertEquals(row.text("content"), MessagePresentation.conversation(row));
    row.put("content", "Formal price: HK$123.45");
    assertEquals(row.text("content"), MessagePresentation.conversation(row));
  }
}
