package com.hkust.marketplace;

import java.security.*;
import java.util.*;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

final class Passwords {
  static final String RULES =
      "Password: 12-128 characters, uppercase, lowercase, digit and symbol; no whitespace.\n"
          + "Supported ASCII symbols: ! \" # $ % & ' ( ) * + , - . / : ; < = > ? @ [ \\ ] ^ _ ` { | } ~\n"
          + "Other non-letter/digit, non-whitespace characters also count as symbols.";

  static void validate(String value) {
    if (value == null
        || value.length() < 12
        || value.length() > 128
        || value.chars().anyMatch(Character::isWhitespace)
        || !value.matches(".*[A-Z].*")
        || !value.matches(".*[a-z].*")
        || !value.matches(".*[0-9].*")
        || value
            .chars()
            .noneMatch(c -> !Character.isLetterOrDigit(c) && !Character.isWhitespace(c)))
      throw new IllegalArgumentException(RULES);
  }

  /**
   * Derive a salted password hash with PBKDF2-HMAC-SHA256.
   *
   * <pre>
   * Args:
   * - password: The validated password to protect.
   *
   * Returns:
   * - Versioned iteration, salt and derived-key fields; never plaintext.
   * </pre>
   */
  static String hash(String password) {
    byte[] salt = new byte[16];
    new SecureRandom().nextBytes(salt);
    return "pbkdf2$210000$"
        + Base64.getEncoder().encodeToString(salt)
        + "$"
        + Base64.getEncoder().encodeToString(derive(password, salt, 210000));
  }

  static boolean matches(String password, String hash) {
    try {
      String[] parts = hash.split("\\$");
      return MessageDigest.isEqual(
          Base64.getDecoder().decode(parts[3]),
          derive(password, Base64.getDecoder().decode(parts[2]), Integer.parseInt(parts[1])));
    } catch (RuntimeException e) {
      return false;
    }
  }

  private static byte[] derive(String p, byte[] salt, int iterations) {
    PBEKeySpec key = new PBEKeySpec(p.toCharArray(), salt, iterations, 256);
    try {
      return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(key).getEncoded();
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException(e);
    } finally {
      key.clearPassword();
    }
  }
}
