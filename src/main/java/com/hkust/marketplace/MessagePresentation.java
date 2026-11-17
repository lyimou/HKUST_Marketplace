package com.hkust.marketplace;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Display retained system messages without changing their persisted historical content. */
final class MessagePresentation {
  private static final DateTimeFormatter HONG_KONG_TIME =
      DateTimeFormatter.ofPattern("dd MMM uuuu, HH:mm:ss", Locale.ENGLISH)
          .withZone(ZoneId.of("Asia/Hong_Kong"));
  private static final Pattern OLD_BORROW =
      Pattern.compile("^Borrow #\\d+ due (\\S+)(?: \\(catch-up\\))?$");
  private static final Pattern OLD_DEAL =
      Pattern.compile("^Deal #\\d+: (RETURNED|COMPLETED)(\\. You can now rate the seller\\.)?$");
  private static final Pattern OLD_CHAT = Pattern.compile("^New message in conversation #\\d+$");
  private static final Pattern OLD_REPORT = Pattern.compile("^Report #\\d+: ?([\\s\\S]*)$");
  private static final Pattern OLD_PROPOSAL =
      Pattern.compile("^(Counter: )?Formal borrow: (\\S+) to (\\S+)$");

  private MessagePresentation() {}

  static String hongKongTime(long seconds) {
    return HONG_KONG_TIME.format(Instant.ofEpochSecond(seconds)) + " (Hong Kong time)";
  }

  static String borrowingPeriod(long start, long end) {
    return HONG_KONG_TIME.format(Instant.ofEpochSecond(start)) + " to " + hongKongTime(end);
  }

  /**
   * Format only known legacy notification templates, retaining arbitrary user-written text.
   *
   * <pre>
   * Args:
   * - notice: A notification already restricted to its authenticated recipient.
   * - subject: A readable listing title resolved from the stored reference, or a safe fallback.
   *
   * Returns:
   * - Display text without technical record numbers in known system prefixes. Original
   *   message storage, administrator diagnostics and user-written numbers are not rewritten.
   * </pre>
   */
  static String notification(Row notice, String subject) {
    String original = notice.text("message");
    Matcher match;
    switch (notice.text("category")) {
      case "BORROW_REMINDER":
        match = OLD_BORROW.matcher(original);
        if (match.matches()) {
          try {
            return "Return reminder for "
                + subject
                + ": due "
                + hongKongTime(Instant.parse(match.group(1)).getEpochSecond())
                + ".";
          } catch (RuntimeException invalidDate) {
            return "Please check the return date for " + subject + ".";
          }
        }
        break;
      case "DEAL_COMPLETED":
        match = OLD_DEAL.matcher(original);
        if (match.matches())
          return (match.group(1).equals("RETURNED") ? "Returned: " : "Completed: ")
              + subject
              + "."
              + (match.group(2) == null ? "" : " You can now rate the seller.");
        break;
      case "NEW_MESSAGE":
        if (OLD_CHAT.matcher(original).matches()) return "New message about " + subject + ".";
        break;
      case "REPORT_UPDATE":
        match = OLD_REPORT.matcher(original);
        if (match.matches()) return "Report update: " + match.group(1);
        break;
      default:
        break;
    }
    return original;
  }

  /**
   * Render exact old borrowing snapshots in the application's shared time zone.
   *
   * <pre>
   * Args:
   * - message: A retained message row, including its formal/text kind.
   *
   * Returns:
   * - The original text, or an equivalent Hong Kong time presentation of a known old
   *   formal borrowing snapshot. Free-text messages and persisted snapshots stay intact.
   * </pre>
   */
  static String conversation(Row message) {
    String original = message.text("content");
    if (!message.is("kind", "FORMAL_OFFER")) return original;
    Matcher match = OLD_PROPOSAL.matcher(original);
    if (!match.matches()) return original;
    try {
      return (match.group(1) == null ? "" : match.group(1))
          + "Formal borrow: "
          + borrowingPeriod(
              Instant.parse(match.group(2)).getEpochSecond(),
              Instant.parse(match.group(3)).getEpochSecond());
    } catch (RuntimeException invalidDate) {
      return original;
    }
  }
}
