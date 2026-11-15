# Test Results

Validation date: **2026-11-15** (Hong Kong).
Environment: **JDK 21.0.12, Maven Wrapper 3.9.6**.

## Reproduce

```powershell
$env:JAVA_HOME = 'C:\path\to\jdk-21'
.\mvnw.cmd clean verify '-Dmarketplace.uiTest=true'
```

The corrected project completed a clean verification with **BUILD SUCCESS / exit code 0**. The measured run used the local Maven cache (`-o`) and made no external AI calls. The JavaFX test requires a desktop session; `test.cmd` enables it. A default run without `marketplace.uiTest=true` skips that test and must not be presented as the same coverage measurement.

The successful run used process-local `JAVA_TOOL_OPTIONS=-XX:+UseSerialGC -Xms16m -Xmx256m` after an earlier JVM startup failed because Windows had insufficient paging-file capacity. Maven 3.9.6 was invoked directly from the Wrapper-downloaded cache to avoid an additional PowerShell startup. These resource settings do not change the application start scripts or system configuration.

## Unit and integration tests

| Test class | Tests | Failures | Errors | Skipped |
|---|---:|---:|---:|---:|
| AdminReviewDetailTest | 6 | 0 | 0 | 0 |
| AiClientTest | 105 | 0 | 0 | 0 |
| BorrowRequestExpiryTest | 22 | 0 | 0 | 0 |
| BorrowReturnRegressionTest | 7 | 0 | 0 | 0 |
| ConversationPaneTest | 3 | 0 | 0 | 0 |
| DisplayAndExportTest | 4 | 0 | 0 | 0 |
| ExportsAndPhotosTest | 4 | 0 | 0 | 0 |
| ExportsRegressionTest | 5 | 0 | 0 | 0 |
| MarketplaceAppRegressionTest | 21 | 0 | 0 | 0 |
| MarketplaceCoverageTest | 10 | 0 | 0 | 0 |
| MarketplacePolicyRegressionTest | 20 | 0 | 0 | 0 |
| MarketplaceServiceTest | 28 | 0 | 0 | 0 |
| MessagePresentationTest | 16 | 0 | 0 | 0 |
| NotificationContextTest | 7 | 0 | 0 | 0 |
| UiSmokeTest | 1 | 0 | 0 | 0 |
| **Total** | **259** | **0** | **0** | **0** |

All 259 executed cases passed. This is the suite pass rate, not a claim that every input, UI interaction or real AI response is correct. The final clean verification completed at 2026-11-15T17:20:05+08:00 using JDK 21.0.12; earlier measurements describe earlier code or runs.

## Overall JaCoCo coverage

The following counters are taken directly from the top-level `target/site/jacoco/jacoco.xml`. No UI or AI classes were excluded.

| Scope | Line coverage | Branch coverage |
|---|---:|---:|
| **Overall** | **80.71%** (2907/3602) | **77.56%** (1265/1631) |
| `MarketplaceService` | **99.80%** (1021/1023) | **91.81%** (538/586) |
| `Database` | **89.86%** (62/69) | **100.00%** (16/16) |
| `Exports` | **98.39%** (122/124) | **96.88%** (62/64) |
| `Passwords` | **82.14%** (23/28) | **95.00%** (19/20) |
| `Photos` | **87.50%** (28/32) | **83.33%** (30/36) |
| `MarketplaceApp` | **66.03%** (1242/1881) | **60.56%** (430/710) |
| `AiClient` | **95.49%** (127/133) | **96.15%** (75/78) |
| `ConversationPane` | **92.31%** (108/117) | **72.22%** (13/18) |
| `MessagePresentation` | **100.00%** (39/39) | **100.00%** (23/23) |

**Overall branch coverage is 77.56%, above the 65% requirement.**

## What changed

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

JUnit XML/text: `target/surefire-reports/`. JaCoCo HTML/XML/CSV: `target/site/jacoco/`. UI snapshots: `target/ui-smoke/`. These are generated build outputs. API documentation is separately generated with `./mvnw.cmd javadoc:javadoc` and linked at [JavaDoc](apidocs/index.html).

Routine tests do not read real keys or call paid AI services. The earlier six real-provider calls and 23 manual/local checks are historical integration evidence; they are not included in this new formal coverage measurement. Model factual accuracy still requires seller review.

The revoked-session Generate button is exercised in the real JavaFX UI. Successful generation/edit/Apply, the sentiment button workflow and native FileChooser export are not covered end to end and still require manual acceptance. CSV deliberately prefixes leading TAB/CR/LF even in ordinary text; use XLSX for those text values. PDF wrapping tests do not establish that the host has correct CJK/emoji glyphs; font availability remains a platform limitation.

See [fix notes](bug-fix-notes.md), [acceptance steps](acceptance-and-testing.md) and [Supplementary Notes](supplementary-notes.md). Existing screenshots remain examples of screens; paired input/output submission evidence and the final ZIP are separate preparation tasks.
