package com.hkust.marketplace;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class GridSortPresentationTest {
  private final MarketplaceApp app = new MarketplaceApp();

  private int compare(Row left, Row right, String field) {
    try {
      Method method =
          MarketplaceApp.class.getDeclaredMethod("compareGridRows", Row.class, Row.class, String.class);
      method.setAccessible(true);
      return (int) method.invoke(app, left, right, field);
    } catch (ReflectiveOperationException error) {
      throw new AssertionError("Grid comparator failed for " + field, error);
    }
  }

  private static Row row(String field, Object value) {
    Row row = new Row();
    row.put(field, value);
    return row;
  }

  @Test
  void identifiersUseNumericOrderInBothDirections() {
    List<Row> rows =
        new ArrayList<>(List.of(row("id", 10), row("id", 2), row("id", 11), row("id", 1)));
    rows.sort((left, right) -> compare(left, right, "id"));
    assertEquals(List.of(1L, 2L, 10L, 11L), rows.stream().map(r -> r.number("id")).toList());
    rows.sort((left, right) -> compare(right, left, "id"));
    assertEquals(List.of(11L, 10L, 2L, 1L), rows.stream().map(r -> r.number("id")).toList());
  }

  @Test
  void pricesAndDecimalRatingsRetainTheirNumericValues() {
    Row one = row("price_cents", 100), almostTen = row("price_cents", 999), ten = row("price_cents", 1000);
    assertTrue(compare(one, almostTen, "price_cents") < 0);
    assertTrue(compare(almostTen, ten, "price_cents") < 0);
    assertTrue(compare(row("rating", new BigDecimal("4.100000000000001")),
        row("rating", new BigDecimal("4.100000000000002")), "rating") < 0);
    assertTrue(compare(row("value", "9.75"), row("value", "10.00"), "value") < 0);
  }

  @Test
  void longIdentifiersAreComparedWithoutFloatingPointPrecisionLoss() {
    assertTrue(compare(row("id", Long.MAX_VALUE - 1), row("id", Long.MAX_VALUE), "id") < 0);
    assertTrue(compare(row("listing_id", Long.MIN_VALUE), row("listing_id", Long.MAX_VALUE), "listing_id") < 0);
    assertTrue(compare(row("id", "9007199254740992"), row("id", "9007199254740993"), "id") < 0);
  }

  @Test
  void countsScoresDurationsAndNumericProjectionsUseNumericOrder() {
    for (String field :
        List.of("actor_id", "revision", "score", "helpful", "listings", "deals", "value",
            "views", "popularity", "duration_seconds", "photo_count")) {
      assertTrue(compare(row(field, "2"), row(field, "10"), field) < 0, field);
    }
    assertTrue(compare(row("custom_numeric_projection", 2), row("custom_numeric_projection", 10),
        "custom_numeric_projection") < 0);
  }

  @Test
  void numbersInsideTitlesAndUsernamesRemainText() {
    assertTrue(compare(row("title", "1"), row("title", "10"), "title") < 0);
    assertTrue(compare(row("title", "10"), row("title", "2"), "title") < 0);
    assertTrue(compare(row("username", "student10"), row("username", "student2"), "username") < 0);
    assertEquals(0, compare(row("title", "Alpha"), row("title", "alpha"), "title"));
  }

  @Test
  void missingAndInapplicableNumericValuesAreLastInAscendingOrder() {
    Row freeSale = row("price_cents", 0);
    freeSale.put("type", "SELL");
    Row loan = row("price_cents", 0);
    loan.put("type", "LEND");
    assertTrue(compare(freeSale, loan, "price_cents") < 0);
    assertTrue(compare(row("value", 0), row("value", "N/A"), "value") < 0);
    assertTrue(compare(row("value", "N/A"), row("value", 10), "value") > 0);
    assertEquals(0, compare(row("value", "N/A"), new Row(), "value"));
    assertTrue(compare(row("title", "Book"), row("title", ""), "title") < 0);
    assertTrue(compare(null, row("id", 1), "id") > 0);
  }

  @Test
  void timestampsAreChronologicalAndUnrecordedDatesAreLast() {
    long earlier = Instant.parse("2026-01-01T23:59:59Z").getEpochSecond();
    long later = Instant.parse("2026-11-17T06:00:00Z").getEpochSecond();
    for (String field : List.of("created_at", "submitted_at", "start_at", "end_at", "last_login")) {
      assertTrue(compare(row(field, earlier), row(field, later), field) < 0, field);
      assertTrue(compare(row(field, later), row(field, 0), field) < 0, field);
      assertTrue(compare(row(field, later), new Row(), field) < 0, field);
    }
  }

  @Test
  void yesNoColumnsSortByTheirStoredBooleanValues() {
    for (String field : List.of("urgent", "is_read", "anonymous", "hidden", "verified")) {
      assertTrue(compare(row(field, 0), row(field, 1), field) < 0, field);
      assertTrue(compare(row(field, 1), row(field, 0), field) > 0, field);
    }
  }
}
