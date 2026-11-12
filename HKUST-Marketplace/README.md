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

After signing in as administrator, click **Load demo data** to create these accounts and three listings:

| Role | Username | Password |
|---|---|---|
| BUYER | alice | BuyerDemo!2026 |
| BUYER | bob | BuyerDemo!2026 |
| SELLER | charlie | SellerDemo!2026 |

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
| Unit tests and overall branch coverage | [Test results](docs/test-results.md) |
| Manual acceptance procedure | [Acceptance and testing](docs/acceptance-and-testing.md) |
| API documentation | [JavaDoc](docs/apidocs/index.html), regenerated with `./mvnw.cmd javadoc:javadoc` |
| Architecture, algorithms, assumptions and highlights | [Supplementary Notes](docs/supplementary-notes.md) |
| Demonstration sequence | [Demo script](docs/demo-script.md) |
| AI configuration and factual-review warning | [LLM demo](docs/llm-demo.md) |
| Corrected defects and regression evidence | [Bug fix notes](docs/bug-fix-notes.md) |
| Declared task allocation | [Team contribution map](docs/team-contribution.md) |
| Existing execution screenshots | [Buyer](docs/screenshots/buyer-marketplace.png), [Admin](docs/screenshots/admin-users.png), [Seller editor](docs/screenshots/seller-editor.png) |

The current fixes pass **126/126 tests** with **70.85% overall branch coverage**. AI regression tests use only a localhost provider and dummy credentials. Keep real credentials in the ignored `config.properties`; the example file contains no key. AI text remains editable and must be fact-checked before applying.
