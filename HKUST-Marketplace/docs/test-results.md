# Test Results

Validation date: **2026-11-08** (Hong Kong).
Environment: **JDK 21.0.13 + Maven Wrapper 3.9.6**.

Run from the project directory:

```powershell
$env:JAVA_HOME = 'C:\path\to\jdk-21'
.\mvnw.cmd -B clean verify '-Dmarketplace.uiTest=true'
```

The command returns **exit code 0**.

| Test class | Tests | Failures | Errors | Skipped |
|---|---:|---:|---:|---:|
| `MarketplaceServiceTest` | 28 | 0 | 0 | 0 |
| `MarketplaceCoverageTest` | 10 | 0 | 0 | 0 |
| `ExportsAndPhotosTest` | 4 | 0 | 0 | 0 |
| `UiSmokeTest` | 1 | 0 | 0 | 0 |
| **Total** | **43** | **0** | **0** | **0** |

`UiSmokeTest` is an explicitly enabled desktop render test; it runs only with `-Dmarketplace.uiTest=true`. A default `clean verify` skips it (42 passed / 1 skipped) and reports much lower coverage, so this page uses the UI-enabled result.

## JaCoCo coverage

| Scope | Line coverage | Branch coverage |
|---|---:|---:|
| **Overall** | **67.24%** (1884/2802) | **66.81%** (769/1151) |
| Non-UI classes | 93.09% | 86.92% |
| `MarketplaceService` | 99.67% | 89.07% |
| `Database` | 92.59% | 100.00% |
| `Exports` | 97.70% | 96.67% |
| `Passwords` | 82.14% | 95.00% |
| `Photos` | 87.50% | 83.33% |
| `MarketplaceApp` | 45.68% | 41.03% |

Overall branch coverage is **66.81% > 65%**, meeting the Activity 2 requirement. The UI class remains the main drag, while the business layer reaches 86.92% branch coverage. The added `MarketplaceCoverageTest` covers invalid input, denied authorization, stale/competing state, notification and moderation branches.

Full XML/text results are in `target/surefire-reports/`; the coverage report is at `target/site/jacoco/index.html`. These are local build products and do not need to be included in the submission ZIP; the commands above regenerate them.

> JDK 26 with JaCoCo 0.8.13 reports `Unsupported class file major version 70` for JDK classes and produces a large amount of instrumentation noise. Reproduce with **JDK 21**.

A real `javafx:run` launch was also performed with a temporary database; the desktop window title was `HKUST Marketplace · Group 46`. The formal `data/marketplace.db` was not used to initialise demo data.

JavaFX render snapshots of the login page, buyer marketplace, seller editor/statistics and administrator user management were checked. The repository includes these example screenshots:

![Buyer marketplace](screenshots/buyer-marketplace.png)

![Administrator users](screenshots/admin-users.png)

![Seller editor](screenshots/seller-editor.png)

Tables use a constrained resize policy; at 1280×850 the page no longer shows a horizontal scrollbar, and individual columns can be resized when needed. See [acceptance-and-testing.md](acceptance-and-testing.md) for the manual acceptance steps.
