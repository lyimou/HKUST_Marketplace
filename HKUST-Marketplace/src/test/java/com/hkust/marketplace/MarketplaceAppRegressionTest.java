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
}
