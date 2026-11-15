package com.hkust.marketplace;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Method;
import java.time.LocalDate;
import java.util.Map;
import org.junit.jupiter.api.Test;

class DisplayAndExportTest {
  private final MarketplaceApp app = new MarketplaceApp();

  private Object invoke(String name, Class<?>[] types, Object... args) throws Exception {
    Method method = MarketplaceApp.class.getDeclaredMethod(name, types);
    method.setAccessible(true);
    return method.invoke(app, args);
  }

  private String period(LocalDate from, LocalDate to) throws Exception {
    return (String)
        invoke("exportPeriod", new Class<?>[] {LocalDate.class, LocalDate.class}, from, to);
  }

  @Test
  void missingAndOneSidedExportDatesRemainReadable() throws Exception {
    LocalDate date = LocalDate.of(2026, 11, 13);
    assertEquals("All dates", period(null, null));
    assertEquals("From 13 Nov 2026", period(date, null));
    assertEquals("Through 13 Nov 2026", period(null, date));
    assertEquals("13 Nov 2026 to 15 Nov 2026", period(date, date.plusDays(2)));
  }

  @Test
  void reportTitleIncludesActualRangeAndActiveFiltersOnly() throws Exception {
    String actual =
        (String)
            invoke(
                "exportTitle",
                new Class<?>[] {String.class, String.class, String.class, Map.class},
                "Seller statistics",
                "  ",
                "01 Nov 2026 to 13 Nov 2026 | Interval: Weekly",
                Map.of("type", "All", "status", "COMPLETED"));
    assertEquals(
        "Seller statistics | 01 Nov 2026 to 13 Nov 2026 | Interval: Weekly | Status: COMPLETED",
        actual);
    assertFalse(actual.contains("null"));
    assertFalse(actual.contains("Search:"));
    assertFalse(actual.contains("Type:"));
    String searched =
        (String)
            invoke(
                "exportTitle",
                new Class<?>[] {String.class, String.class, String.class, Map.class},
                "Deal records",
                "  model #12  ",
                period(null, null),
                Map.of());
    assertEquals("Deal records | Search: model #12 | All dates", searched);
  }

  private String display(Row row, String field) throws Exception {
    return (String) invoke("display", new Class<?>[] {Row.class, String.class}, row, field);
  }

  @Test
  void zeroPriceSalesArePreservedWhileOtherTypesHaveNoPrice() throws Exception {
    Row row = new Row();
    row.put("price_cents", 0);
    for (String type : new String[] {"SELL", "BOUGHT"}) {
      row.put("type", type);
      assertEquals("0.00", display(row, "price_cents"));
    }
    for (String type : new String[] {"LEND", "BORROWED", "GIVEAWAY", "RECEIVED"}) {
      row.put("type", type);
      assertEquals("—", display(row, "price_cents"));
    }
  }

  @Test
  void notificationSearchAndColumnsUseTheReadableProjection() throws Exception {
    Row row = new Row();
    row.put("category", "NEW_MESSAGE");
    row.put("message", "New message in conversation #123");
    row.put("display_message", "New message about Calculus textbook.");
    assertEquals("New message", display(row, "category"));
    assertEquals("New message about Calculus textbook.", display(row, "message"));
    assertEquals("New message about Calculus textbook.", display(row, "display_message"));
    assertEquals(
        "Price (HK$)", invoke("columnTitle", new Class<?>[] {String.class}, "price_cents"));
    assertEquals(
        "Message", invoke("columnTitle", new Class<?>[] {String.class}, "display_message"));
    assertEquals("Read", invoke("columnTitle", new Class<?>[] {String.class}, "is_read"));
  }
}
