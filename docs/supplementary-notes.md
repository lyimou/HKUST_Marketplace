# Supplementary Notes — HKUST Marketplace, Group 46

## Architecture and highlights

JavaFX provides the three role workspaces and shared listing, profile, notification and table components. `MarketplaceService` validates active sessions, roles and ownership at the application boundary. SQLite retains listings, requests, accepted terms, private conversations, notifications, reviews and audit history. A session-independent worker rejects expired unaccepted borrow proposals, delivers reminders and returns due loans; an optional separate worker process keeps this running when the GUI is closed.

Useful demonstration characteristics include atomic giveaway reservation, stale-counter rejection, expiry rejection that retains proposal history, automatic return and offline catch-up, anonymous public reviews that remain auditable internally, editable AI assistance and CSV/XLSX/PDF exports. These are implemented behaviors, not claims that every possible race or AI output has been formally verified.

## Recommendation algorithm

Eligible listings are ranked by the total count of historical requests, descending. Equal popularity is resolved by listing creation time, newest first. Public availability and seller status constrain which records are visible; favourites, bookmarks and following apply their corresponding associations.

This popularity strategy is one of the assignment's allowed alternatives to LLM similarity. It works at cold start without learning a buyer profile or spending an API call: initially equal-count items are ordered by recency. The visible order can be explained directly by request counts.

Limitations: rejected/cancelled requests still count as historical interest; rankings are not personalized; a repeatedly requested item can outrank a better match; no recommendation-accuracy user study was conducted. The database query calculates request counts and sorts the eligible results; it is suitable for a course-scale local dataset, not a claim of optimal large-marketplace indexing or ranking complexity.

## Concurrency and security rationale

Each business operation uses `BEGIN IMMEDIATE`, validations and writes within one transaction, and SQLite cross-process locking. Unique indexes prevent duplicate open buyer/listing requests and duplicate active deals; request/listing revisions reject stale decisions. A winning giveaway claim reserves immediately. Accepted prices and borrowing periods are copied into the deal so later listing edits do not change them.

Credentials are salted PBKDF2-HMAC-SHA256 hashes, not plaintext. The service checks current account status and session expiry on protected operations. Chat membership and record ownership are checked separately from role. Soft deletion retains historical deals and messages; automatic return releases a listing only when the seller/listing remain eligible. Export rechecks the original session after the native file dialog before writing data.

Listing reporting has a separate current-target check: historical access through a favourite, request or chat does not make a removed/deleted listing reportable. Public SOLD/GIVEN items remain valid report targets. No reporting deadline is added because the specification supplies none. Multi-admin support follows UC-23: SUPER_ADMIN manages ordinary administrators, while ordinary ADMIN accounts manage buyers/sellers. The fixed top-level account cannot be changed through account management, and no promotion operation is exposed. [Revision notes](interface-and-permission-revisions.md) document the decisions and one-time migration.

Presentation is separate from stored history. Buyer/seller notification bodies use readable related context instead of system identifiers, including recognized older notice formats. Original messages/references remain stored, and ordinary user-supplied numbers are preserved. Role-specific tables avoid repeated self-identity and moderation flags; confirmation details depend on item type. [Presentation cleanup](presentation-cleanup.md) records these changes and report-heading/date behavior.

## AI assistance and evidence

Description generation uses item name, category, condition and seller-supplied text. Three requested lengths are offered; short is now the default. The seller receives a visible warning, can edit or discard the suggestion, and must explicitly Apply it before ordinary submission. Photos are not sent to the provider.

Earlier integration checks made six real provider requests: three description lengths and three sentiment labels. All returned successfully, but description responses added unsupported condition/price claims. Twenty-three local UI/client/persistence checks supplemented that evidence. Those historical results motivate the stricter prompt and seller-verification warning; they do not establish guaranteed factual accuracy.

The project includes repeatable offline `AiClientTest` cases covering request/response handling, errors, configuration, timeout and sentiment normalization. These tests use only a local provider and dummy keys; current counts and coverage are in [the test report](test-results.md). Normalization is case-insensitive and permits only limited surrounding formatting: single/double quotes, Markdown asterisks/backticks, parentheses and trailing periods. The entire remaining response must be exactly `positive`, `neutral` or `negative`. Other symbols and any additional explanation, negation, uncertainty or multiple labels are rejected, leaving the existing review label unchanged. Feedback charts aggregate stored labels rather than replacing original reviews.

## Assumptions and limitations

- This is a local desktop system. Multiple local clients can share a database, but independently downloaded copies on different computers do not share data through GitHub.
- The request minimum is expressed in seconds: 5 in default demo mode and 7200 (2 hours) in normal mode. A seller's maximum uses Days + Hours, must cover the configured minimum and cannot exceed 30 days; incomplete drafts remain saveable. The [TA clarification](ta-borrow-clarifications.md) supersedes the former independent 2-hour seller floor in test mode. Existing data and accepted deal terms are not rewritten automatically. Request duration stays bounded by the listing's stored limit and 30 days. Default sale-offer and active-borrow quotas are five each.
- Borrow requests and seller LEND counters take a proposed Start plus whole Days / Hours / Minutes / Seconds and calculate a read-only end live. Hours are 0–23; Minutes/Seconds are 0–59. Unit conversion is exact in seconds. The persisted terms remain absolute proposed dates: acceptance does not restart the duration, and expiry rejection still uses that calculated end.
- The chosen expiry policy changes only unaccepted LEND requests in PENDING/COUNTERED to REJECTED once the latest proposed end is reached. History remains and both parties are notified once; no accepted deal is created or removed by that policy. Passing only the proposed start does not trigger rejection, although the existing future-start acceptance check still applies. Startup catch-up and final-action checks enforce the same end-time rule. Already accepted borrowing continues to use automatic return.
- The GUI worker runs while the process is open. If every process/computer is stopped, work catches up on the next startup; it cannot execute while powered off.
- The project starts with one seeded SUPER_ADMIN and supports additional ordinary ADMIN accounts through authenticated account management. Both use the ADMIN login role. Legacy databases gain the hierarchy column and a top-level administrator once, without changing credentials. Verification badges are set by an administrator; there is no real HKUST SSO integration or payment service.
- SQLite files are not encrypted against a machine administrator. Application authorization does not replace operating-system file permissions.
- CSV uses conservative formula protection: a dangerous prefix or leading TAB/CR/LF causes an apostrophe to be added, including ordinary text beginning with those control characters. CSV therefore does not guarantee an exact text round-trip. XLSX writes inline text cells without this added prefix and is an alternative for preserving that whitespace.
- PDF reports are paginated images; text is not selectable/searchable. Text wraps to measured width, but the logical `Dialog` font depends on fonts installed on the host. Cross-platform CJK/emoji glyph support has not been verified. Width, Unicode reconstruction and margin tests do not establish that the correct glyphs are rendered. CSV/XLSX are available for editable data.
- The JavaFX smoke test fires Generate after session revocation and verifies that no AI client is created. Successful generation/editing/Apply, the sentiment button flow and export through the native FileChooser are not fully tested end to end; those paths still need the manual acceptance sequence.
- External AI availability and quotas are provider-dependent. A stronger prompt cannot eliminate hallucinations. Manual description editing remains available when AI is absent or fails.

## Running and assessment

See [the project guide](../PROJECT_GUIDE.md) for setup and demo accounts, [the demo script](demo-script.md) for the role sequence, [the test report](test-results.md) for current measurements, [JavaDoc](apidocs/index.html) for APIs and [the fix notes](bug-fix-notes.md) for regression details.

Existing example screenshots are [buyer marketplace](screenshots/buyer-marketplace.png), [administrator users](screenshots/admin-users.png) and [seller editor](screenshots/seller-editor.png). They are examples of screens, not substitutes for the paired input/output execution evidence still to be captured for final submission.
