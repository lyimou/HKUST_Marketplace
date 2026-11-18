package com.hkust.marketplace;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class PasswordRulesTest {
  @Test
  void everyAdvertisedAsciiSymbolAndOtherUnicodeSymbolsAreAccepted() {
    String symbols = "!\"#$%&'()*+,-./:;<=>?@[\\]^_`{|}~";
    for (char symbol : symbols.toCharArray()) {
      assertTrue(Passwords.RULES.contains(String.valueOf(symbol)));
      assertDoesNotThrow(() -> Passwords.validate("CorrectHorse2026" + symbol));
    }
    for (String symbol : new String[] {"€", "。", "★"})
      assertDoesNotThrow(() -> Passwords.validate("CorrectHorse2026" + symbol));
  }

  @Test
  void invalidPasswordsReportTheSameExplicitRulesShownByTheForm() {
    for (String password : new String[] {"CorrectHorse2026", "Correct Horse!2026", "short!"}) {
      IllegalArgumentException error =
          assertThrows(IllegalArgumentException.class, () -> Passwords.validate(password));
      assertEquals(Passwords.RULES, error.getMessage());
    }
    assertTrue(Passwords.RULES.contains("Other non-letter/digit, non-whitespace"));
  }
}
