# HKUST Marketplace — Group 46

A complete campus marketplace course project built with **Java 21, JavaFX, Maven and SQLite**.

**Read [PROJECT_GUIDE.md](PROJECT_GUIDE.md) first.** It covers setup, accounts, the three role flows, the database, LLM configuration, business rules, tests and the requirement-to-feature map.

## Quick start

1. Open this directory's `pom.xml` in IntelliJ IDEA and select JDK 21 or newer.
2. Wait for Maven to download dependencies.
3. On Windows, double-click `start.cmd`, or run from the project directory:

```powershell
.\mvnw.cmd javafx:run
```

Seeded administrator: `admin@ust.hk` / `AdminDemo!2026`.

A fresh database contains only the seeded administrator. Use **Create buyer / seller account** to register, or let the administrator add buyer/seller accounts. Sellers submit listings and administrators approve them before they appear publicly. The administrator workspace has no demo-data import button. Accounts shown in automated screenshots are isolated test fixtures, not accounts automatically added to a new installation.

The database is created automatically at `data/marketplace.db` on first launch. The LLM is optional: all other marketplace features work without a key.

```powershell
# Automated business tests and JaCoCo
.\mvnw.cmd clean verify

# Includes the JavaFX render smoke test (requires a desktop session)
.\mvnw.cmd '-Dmarketplace.uiTest=true' verify

# Normal borrowing rules: minimum 2 hours; the default demo mode uses 5 seconds
.\mvnw.cmd '-Dmarketplace.testMode=false' javafx:run
```

The main class is `com.hkust.marketplace.MarketplaceApp`. Start it through Maven `javafx:run` so the JavaFX native libraries are configured automatically.

## Assessment evidence

| Material | Entry point |
|---|---|
| Setup, user flows and requirement mapping | [Project guide](PROJECT_GUIDE.md) |
| Unit tests and overall branch coverage | [Test results](docs/test-results.md), [Unit Test Report](docs/unittest_report/surefire.html), [Coverage Report](docs/Coverage_report/index.html) |
| Manual acceptance procedure | [Acceptance and testing](docs/acceptance-and-testing.md) |
| Reusable black-box test sequence with inputs and Task mapping (Chinese) | [Black-box test plan](docs/blackbox-test-plan-zh.md) |
| Implemented tasks (JavaDoc) | [Task-to-implementation index](docs/apidocs/com/hkust/marketplace/package-summary.html#implemented-tasks) for all 29 tasks; [JavaDoc home](docs/apidocs/index.html). Regenerate with `./mvnw.cmd javadoc:javadoc`. |
| Architecture, algorithms, assumptions and highlights | [Supplementary Notes (PDF)](docs/supplementary/HKUST-Marketplace-Supplementary-Notes.pdf), [Markdown](docs/supplementary/supplementary-notes.md) |
| Demonstration sequence | [Demo script](docs/demo-script.md) |
| AI configuration and factual-review warning | [LLM demo](docs/llm-demo.md) |
| Corrected defects and regression evidence | [Bug fix notes](docs/bug-fix-notes.md) |
| Requested interface changes and rationale | [UI revision notes](docs/ui-revision-notes.md) |
| Borrowing, reporting, navigation and multi-admin revisions | [Interface and permission revisions](docs/interface-and-permission-revisions.md) |
| TA clarification: seconds-based minimum and expired-borrow auto rejection | [Borrowing clarification](docs/ta-borrow-clarifications.md) |
| Buyer/seller information and historical message cleanup | [Presentation cleanup](docs/presentation-cleanup.md) |
| Administrator review context and AI word budgets | [Review context and AI lengths](docs/admin-review-and-ai-lengths.md) |
| User details, role-specific editing, photos and usability revisions (Chinese) | [Nine-item review and operation guide](docs/user-and-listing-usability-revisions-zh.md) |
| Readable versions, stored details, buyer previews and numeric sorting (Chinese) | [History, preview and sorting guide](docs/history-preview-and-sorting-zh.md) |
| Declared task allocation | [Team contribution map](docs/team-contribution.md) |
| Existing execution screenshots | [Buyer](docs/screenshots/buyer-marketplace.png), [Admin](docs/screenshots/admin-users.png), [Seller editor](docs/screenshots/seller-editor.png) |

The full suite passes **327/327 tests** with **81.25% overall branch coverage**. Public registration shows buyer residence or seller bio/meet-up locations according to the selected role and saves only the applicable fields. AI regression tests use only a localhost provider and dummy credentials. Sentiment classification accepts only a complete canonical label after limited formatting normalization; explanations are rejected. Keep real credentials in the ignored `config.properties`; the example file contains no key. AI text remains editable and must be fact-checked before applying.
