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
