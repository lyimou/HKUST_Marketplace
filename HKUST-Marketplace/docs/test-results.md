# Test Results

Validation date: **2026-11-12** (Hong Kong).
Environment: **JDK 21.0.12, Maven Wrapper 3.9.6**.

## Reproduce

```powershell
$env:JAVA_HOME = 'C:\path\to\jdk-21'
.\mvnw.cmd clean verify '-Dmarketplace.uiTest=true'
```

The corrected project completed a clean verification with **BUILD SUCCESS / exit code 0**. The measured run used the local Maven cache (`-o`) and made no external AI calls. The JavaFX test requires a desktop session; `test.cmd` enables it. A default run without `marketplace.uiTest=true` skips that test and must not be presented as the same coverage measurement.

## Unit and integration tests

| Test class | Tests | Failures | Errors | Skipped |
|---|---:|---:|---:|---:|
| AiClientTest | 65 | 0 | 0 | 0 |
| BorrowReturnRegressionTest | 7 | 0 | 0 | 0 |
| ExportsAndPhotosTest | 4 | 0 | 0 | 0 |
| ExportsRegressionTest | 5 | 0 | 0 | 0 |
| MarketplaceAppRegressionTest | 6 | 0 | 0 | 0 |
| MarketplaceCoverageTest | 10 | 0 | 0 | 0 |
| MarketplaceServiceTest | 28 | 0 | 0 | 0 |
| UiSmokeTest | 1 | 0 | 0 | 0 |
| **Total** | **126** | **0** | **0** | **0** |

All 126 executed cases passed. This is the suite pass rate, not a claim that every input, UI interaction or real AI response is correct.

## Overall JaCoCo coverage

The following counters are taken directly from the top-level `target/site/jacoco/jacoco.xml`. No UI or AI classes were excluded.

| Scope | Line coverage | Branch coverage |
|---|---:|---:|
| **Overall** | **70.24%** (2051/2920) | **70.85%** (892/1259) |
| `MarketplaceService` | **99.78%** (906/908) | **89.36%** (462/517) |
| `Database` | **92.59%** (50/54) | **100.00%** (14/14) |
| `Exports` | **98.39%** (122/124) | **96.88%** (62/64) |
| `Passwords` | **82.14%** (23/28) | **95.00%** (19/20) |
| `Photos` | **87.50%** (28/32) | **83.33%** (30/36) |
| `MarketplaceApp` | **46.32%** (705/1522) | **41.49%** (195/470) |
| `AiClient` | **94.74%** (108/114) | **96.05%** (73/76) |

**Overall branch coverage is 70.85%, above the 65% requirement.**

## What changed

- `AiClientTest` adds 65 repeatable offline cases using localhost and dummy credentials: successful parsing and prompt construction, HTTP failures, malformed/empty/overlong responses, timeout/interruption, configuration and sentiment normalization.
- `BorrowReturnRegressionTest` checks early/expired/exact-due returns, worker/buyer ordering, one-time reminders, month attribution and inactive/removed listings.
- `ExportsRegressionTest` checks multiline formula prefixes, FontMetrics wrapping, Unicode content preservation and PDF image margins.
- `MarketplaceAppRegressionTest` checks strict dates, leap-day round-trips, and expired/revoked/replaced final-action sessions.
- `UiSmokeTest` constructs all role pages and verifies the actual Generate handler does not create an AI client after session revocation.
- Critical legacy transaction/moderation/review assertions now require `IllegalArgumentException`; some broad low-level edge assertions remain.

## Artifacts and boundaries

JUnit XML/text: `target/surefire-reports/`. JaCoCo HTML/XML/CSV: `target/site/jacoco/`. UI snapshots: `target/ui-smoke/`. These are generated build outputs. API documentation is separately generated with `./mvnw.cmd javadoc:javadoc` and linked at [JavaDoc](apidocs/index.html).

Routine tests do not read real keys or call paid AI services. The earlier six real-provider calls and 23 manual/local checks are historical integration evidence; they are not included in this new formal coverage measurement. Model factual accuracy still requires seller review.

See [fix notes](bug-fix-notes.md), [acceptance steps](acceptance-and-testing.md) and [Supplementary Notes](supplementary-notes.md). Existing screenshots remain examples of screens; paired input/output submission evidence and the final ZIP are separate preparation tasks.
