# Test Results

Validation date: **2026-11-25** (Hong Kong).
Environment: **JDK 21.0.12, Maven 3.9.6, JUnit 5.11.4, JaCoCo 0.8.13**.
Source revision: **`b4ddeee`**.

- [Unit Test Report (Surefire HTML)](unittest_report/surefire.html)
- [Coverage Report (JaCoCo HTML)](Coverage_report/index.html)

## Reproduce

```powershell
$env:JAVA_HOME = 'C:\path\to\jdk-21'
.\mvnw.cmd clean verify '-Dmarketplace.uiTest=true' 'org.apache.maven.plugins:maven-surefire-report-plugin:3.6.1:report-only'
```

The clean verification completed with **BUILD SUCCESS / exit code 0**. It used Maven offline and ran the JavaFX smoke test on an isolated Windows desktop. The JavaFX test requires a desktop session and runs when `marketplace.uiTest=true` is set. `test.cmd` also enables it.

The validation used the Maven Wrapper cache and process-local JVM options `-XX:+UseSerialGC -Xms16m -Xmx256m -Dprism.order=sw` for the isolated desktop run.

The AI mock server requires localhost connections. The clean verification ran with loopback access, used dummy credentials and made no real-provider requests.

## Unit and integration tests

| Test class | Tests | Failures | Errors | Skipped |
|---|---:|---:|---:|---:|
| AdminReviewDetailTest | 8 | 0 | 0 | 0 |
| AdminUserManagementTest | 11 | 0 | 0 | 0 |
| AiClientTest | 105 | 0 | 0 | 0 |
| BorrowRequestExpiryTest | 22 | 0 | 0 | 0 |
| BorrowReturnRegressionTest | 9 | 0 | 0 | 0 |
| ConversationPaneTest | 3 | 0 | 0 | 0 |
| DisplayAndExportTest | 4 | 0 | 0 | 0 |
| ExportsAndPhotosTest | 4 | 0 | 0 | 0 |
| ExportsRegressionTest | 5 | 0 | 0 | 0 |
| GridSortPresentationTest | 8 | 0 | 0 | 0 |
| ListingDetailPresentationTest | 6 | 0 | 0 | 0 |
| ListingPhotoRequirementTest | 17 | 0 | 0 | 0 |
| ListingPreviewPresentationTest | 5 | 0 | 0 | 0 |
| MarketplaceAppRegressionTest | 21 | 0 | 0 | 0 |
| MarketplaceCoverageTest | 10 | 0 | 0 | 0 |
| MarketplacePolicyRegressionTest | 20 | 0 | 0 | 0 |
| MarketplaceServiceTest | 34 | 0 | 0 | 0 |
| MessagePresentationTest | 16 | 0 | 0 | 0 |
| NotificationContextTest | 7 | 0 | 0 | 0 |
| PasswordRulesTest | 2 | 0 | 0 | 0 |
| UiSmokeTest | 1 | 0 | 0 | 0 |
| VersionHistoryPresentationTest | 9 | 0 | 0 | 0 |
| **Total** | **327** | **0** | **0** | **0** |

All 327 tests passed (**100%**) with zero failures, errors, or skips. The clean verification completed at 2026-11-25 15:32:57 Hong Kong time and includes the 13.02 Seller-lock regression.

The JavaFX test waits for the native Windows resize event and asserts the actual scene width before testing the horizontal scrollbar. It also verifies ascending and descending ID sorting after Refresh, search and clearing search; the implementation explicitly restores JavaFX's sort order when replacing the displayed items.

## Overall JaCoCo coverage

The following counters come from the top-level [JaCoCo XML](Coverage_report/jacoco.xml) and include the UI and AI classes.

| Scope | Line coverage | Branch coverage |
|---|---:|---:|
| **Overall** | **86.35%** (3598/4167) | **81.25%** (1677/2064) |
| `MarketplaceService` | **99.82%** (1091/1093) | **92.72%** (586/632) |
| `Database` | **90.28%** (65/72) | **100.00%** (18/18) |
| `Exports` | **98.39%** (122/124) | **96.88%** (62/64) |
| `Passwords` | **82.14%** (23/28) | **95.00%** (19/20) |
| `Photos` | **87.50%** (28/32) | **83.33%** (30/36) |
| `MarketplaceApp` | **77.74%** (1764/2269) | **72.04%** (706/980) |
| `AiClient` | **95.49%** (127/133) | **96.15%** (75/78) |
| `ConversationPane` | **92.31%** (108/117) | **72.22%** (13/18) |
| `MessagePresentation` | **100.00%** (39/39) | **100.00%** (23/23) |

**Overall branch coverage is 81.25%, above the 65% requirement.**

## What changed

- Report regressions check target status after independent takedown, soft deletion and review hiding. A stale uphold cannot create another removal, change the original reason or send duplicate notifications. JavaFX uses the actual All listings and Reports controls and records a review-only decision while retaining the removal history. See case 13.07 in the [black-box evidence PDF](screenshots/HKUST-Marketplace-Blackbox-Execution-Evidence.pdf).

- The borrowing regression checks that deadline processing still returns the loan, that its overdue flag survives until the owning seller confirms receipt, and that opening an older database retains existing returns. JavaFX exercises the administrator overdue filter and red highlight, the seller receipt button, and the notification table after Shift range selection and deselection.
- The review regressions cover per-buyer helpful votes, explicit recent/helpful ordering and the public average after hiding. JavaFX verifies the actual vote and sort controls and the filtered moderation workflow, including that changing the selection during confirmation cannot redirect the operation to another review.

- Browse and profile regressions check that price bounds apply only to sale listings, scoped search matches only the selected field, and profile changes respect role. JavaFX exercises read-only quick preview, top-of-window details with a scrollbar, column search, fixed filter options and notification context in the detail window only.

- `GridSortPresentationTest` adds eight cases for numeric IDs, precise large numbers, prices, ratings, quantities, durations, timestamps, boolean values and missing/inapplicable data. Titles and usernames retain textual sorting. The real UI tests sort IDs beyond 9 and retain the header selection and direction through Refresh and search changes.
- `ListingDetailPresentationTest` adds six cases for shared saved/unsaved buyer previews, unpublished date placeholders, actual publication dates, public versus moderation details and role-specific metadata. The JavaFX test opens administrator details and unsaved buyer previews through the actual buttons.
- `VersionHistoryPresentationTest` adds nine cases for readable creation/edit comparisons, currency, duration, timestamps, photo counts, metadata-only versions, malformed legacy data and sensitive-field omission. The real history and before/after windows are opened and captured by `UiSmokeTest`.
- `AdminUserManagementTest` adds 11 cases covering credential-free account details, per-role profile editing, legacy-call compatibility, admin hierarchy, atomic validation, deleted-account inspection, activity history and listing/deal counts.
- `ListingPhotoRequirementTest` adds 17 cases for empty drafts, required submission photos for all listing types, 1–6 valid photos, invalid/oversized sets, atomic edits, administrator approval and retained zero-price sale/offer semantics. Successful fixtures now contain a real valid PNG.
- `ListingPreviewPresentationTest` adds five cases for anonymous public review text, complete review/reply content, original base filenames, atomic photo uploads and the six-photo limit. `PasswordRulesTest` adds two cases for every advertised ASCII symbol, accepted Unicode symbols and consistent error/hint rules.
- The real JavaFX run also verifies horizontal scrolling at minimum window size, administrator detail/edit controls and persistence, seller-only verification, and opening seller reviews without changing the main workspace. These checks use the existing isolated accounts rather than a real user database.
- Registration regression coverage checks buyer-only residence and seller-only bio/meet-up locations. The real JavaFX form is used to register both roles with populated and blank optionals, switch roles repeatedly, verify hidden fields do not occupy layout space, and confirm that only applicable values are saved. Screenshots are generated at `target/ui-smoke/registration-buyer.png` and `target/ui-smoke/registration-seller.png`. The service-level test also supplies all optional arguments directly to check role-specific persistence independently of the UI.
- `AdminReviewDetailTest` checks all three transaction types, agreed prices after listing edits, hidden/deleted history, unchanged public anonymity and administrator-only access. The real JavaFX `Read full review` and report `Inspect target` buttons are exercised against the full shared context.
- `AiClientTest` now has 105 local/mock cases, including explicit 10/30/60-word prompt targets, 12/35/70-word ceilings, invalid styles, Unicode whitespace counting and rejection of overlong replies without extra requests. No real-provider quota was used for this revision.
- `BorrowRequestExpiryTest` adds 22 executed boundary, ownership, committed-refusal, history, latest-counter, restart, scheduled-worker and cross-service concurrency cases for automatic rejection of expired unaccepted borrowing requests. Accepted loans retain their existing return flow.
- `AiClientTest` checks offline request/response handling, configuration and transport failures, strict complete-label sentiment normalization and readable errors without API field paths or secret values. Localhost mocks and dummy keys are used throughout.
- `BorrowReturnRegressionTest` checks overdue/early/exact-due returns, reminder idempotency and the natural-language reminder after offline catch-up.
- `ExportsAndPhotosTest` and `ExportsRegressionTest` check valid report/photo files, formula protection, measured PDF wrapping, Unicode reconstruction and image margins.
- `MarketplaceAppRegressionTest` checks strict dates, final-session guards, days/hours conversion, exact whole-unit borrowing duration, overflow, derived Hong Kong end dates, selected-listing borrow bounds, type-specific confirmation text and relevant optional listing details. Legitimate zero prices and numbers in item names are preserved.
- `DisplayAndExportTest` checks blank/one-sided report dates, active filter descriptions, readable field labels, price applicability and use of notification display projections.
- `MessagePresentationTest` checks legacy and new notification bodies, archived and missing references, retained user-written numbers, immutable original messages, Hong Kong date display and searches of both UTC and displayed formal borrowing text.
- `MarketplacePolicyRegressionTest` checks seller publication bounds versus buyer testing minimums, pending-first order, removed versus SOLD/GIVEN report targets, admin hierarchy, session revocation and one-time migration.
- `MarketplaceServiceTest`, `MarketplaceCoverageTest` and `NotificationContextTest` retain the business-flow, defensive authorization and recipient/anonymous-context regression checks.
- `UiSmokeTest` actually opens buyer/seller acceptance/withdrawal confirmations and notification details; checks hidden identifiers, own-party/review columns, readable notification bodies, single title/photo rendering, navigation, English calendars, days/hours inputs, the live read-only duration/end preview, invalid duration refusal, counter duration initialization, five-second borrowing, background auto rejection and the revoked-session AI Generate guard.

## Artifacts and boundaries

Maven writes raw JUnit XML and text to `target/surefire-reports/`, the Surefire HTML to `target/reports/`, JaCoCo HTML/XML/CSV to `target/site/jacoco/`, and JavaFX snapshots to `target/ui-smoke/`. The two published reports retain their accompanying HTML assets. See [JavaDoc](JavaDoc/index.html) for the API documentation.

Routine tests do not read real keys or call paid AI services. The earlier six real-provider calls and 23 manual/local checks are historical integration evidence; they are not included in this new formal coverage measurement. Model factual accuracy still requires seller review.

The revoked-session Generate button is exercised in the real JavaFX UI. Successful generation/edit/Apply, the sentiment button workflow and native FileChooser export are not covered end to end and still require manual acceptance. CSV deliberately prefixes leading TAB/CR/LF even in ordinary text; use XLSX for those text values. PDF wrapping tests do not establish that the host has correct CJK/emoji glyphs; font availability remains a platform limitation.

See the [acceptance steps](acceptance-and-testing.md), [Supplementary Notes (PDF)](supplementary/HKUST-Marketplace-Supplementary-Notes.pdf) and [black-box execution evidence](screenshots/HKUST-Marketplace-Blackbox-Execution-Evidence.pdf).
