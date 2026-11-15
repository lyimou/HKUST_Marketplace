# Buyer and seller presentation cleanup — 2026-11-13

The earlier interface audit found that hiding database columns did not hide identifiers embedded in system-generated text. This revision cleans the buyer/seller presentation while retaining the records used for authorization, transaction selection and history. Current test counts and coverage are maintained in [the test report](test-results.md).

## Identifiers and historical messages

- Accept, decline and withdrawal confirmations identify the listing and other party instead of a request number. Their terms follow the listing type: sale price, borrowing dates/duration, or free giveaway.
- Notifications provide a separate readable `display_message`. The original message and reference remain stored. Buyer/seller views use the readable text for both the table and the full-message dialog, including recognized system notices saved by earlier versions. Administrator views retain their administrative context.
- Borrow reminders, completed/returned deals, new conversations and report resolutions use related item information instead of technical deal/thread/report numbers. The conversion is restricted to known system formats and notification categories; arbitrary numbers in listing titles, review text, chat messages or a moderator's explanation are preserved.
- New formal borrowing messages and reminder dates use Hong Kong time. A retained formal borrow message matching the earlier ISO/UTC system format is formatted for display without rewriting its immutable stored text. Ordinary free-text messages are not transformed. Background catch-up still runs, but its implementation term is not part of the ordinary reminder.

The database identities and foreign keys are still required. No database reset, bulk deletion of historical text or manual SQL migration is needed for this cleanup.

## Relevant information for each page

Seller My listings omits the seller's own name and username. Request/deal tables show the other party to buyers and sellers, while administrator records retain both parties. Seller-only and single-seller pages omit filters whose only possible seller value would be the current or selected seller.

Public review pages omit `hidden` and the redundant `anonymous` flag. Anonymous reviews still show **Anonymous** as the author, and the service continues to enforce anonymity and moderation. Scores, comments, replies, helpful counts, timestamps and sentiment results remain available.

Listing detail and buyer preview show maximum lending duration only for LEND items. Empty secondary category, seller bio or moderation explanation does not leave an empty label. A title and primary image appear once, followed by the remaining photos without repeating the cover; all supplied photos remain viewable. The seller's duration hint describes the permitted seller range rather than the buyer's testing exception.

Notification categories and other presentation labels use readable names. Business states, due dates, prices and photo order remain meaningful information; a number is not removed merely because it is numeric.

## Reports, setup and AI feedback

Export headings describe actual filters and date ranges rather than Java `null` values or empty search fragments. Seller statistics use the period selected by the statistics page. Export still rechecks the captured session and reloads authorized, filtered rows after the file dialog.

The login page omits development credentials and testing-mode banners. Setup information, the seeded administrator credential and the testing minimum remain documented in [the project guide](../PROJECT_GUIDE.md) and [README](../README.md).

AI error messages describe the failure and preserve the draft. Missing settings or an invalid service address point to the AI setup instructions in the project guide; the primary message does not expose configuration constant names or an internal JSON field path. HTTP status codes remain useful for diagnosing access/quota failures, but provider response bodies, secrets and parser exceptions are not exposed. HTTPS validation, bounded response length, strict sentiment normalization and the absence of automatic retries are unchanged.

## Validation and assessment

Regression coverage checks old and new system notices, preserved user-supplied numbers, retained formal message text, type-specific confirmations, relevant role columns and filter/report headings. Offline AI tests continue to use only a loopback provider and dummy credentials. This change does not require or claim a fresh paid-provider integration call.

Use [the acceptance procedure](acceptance-and-testing.md) for UI checks and [the test report](test-results.md) for the final measured run. Existing limitations still apply: successful paid AI workflows and native file-dialog export are not established by a presentation-only assertion, and PDF CJK/emoji glyphs depend on the target machine's fonts. This document does not claim a new submission ZIP has been prepared.
