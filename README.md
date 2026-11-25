# HKUST Marketplace - Group 46

HKUST Marketplace is a desktop application for buying, selling, borrowing, and giving away campus items. It uses Java 21, JavaFX, Maven, and SQLite.

## Run in IntelliJ IDEA Community Edition

1. Install **JDK 21** or newer. The submission was tested with JDK 21.
2. Choose **File → Open**, select the repository's `pom.xml`, and choose **Open as Project**. Allow Maven to finish downloading dependencies.
3. Set **File → Project Structure → Project SDK** and **Settings → Build, Execution, Deployment → Build Tools → Maven → Runner → JRE** to the same JDK.
4. In **View → Tool Windows → Maven**, expand **marketplace → Plugins → javafx** and double-click **javafx:run**. Maven compiles the app and configures the JavaFX runtime.

From PowerShell in the repository root, set `JAVA_HOME` to your JDK installation and run:

```powershell
$env:JAVA_HOME = 'C:\path\to\jdk-21'
.\mvnw.cmd javafx:run
```

On Windows, `start.cmd` runs the same Maven goal. The Maven Wrapper supplies Maven, and the project downloads JavaFX and the SQLite driver automatically. The first build needs an internet connection to download these dependencies.

## First launch

The application creates `data/marketplace.db` on first launch. A fresh database comes with one demo administrator:

| Login role | Username | Initial password |
|---|---|---|
| ADMIN (Super admin) | `admin@ust.hk` | `AdminDemo!2026` |

Use **Create buyer / seller account** to register the other roles. Have a seller create a listing and submit it for review, then approve it under **Review submissions** as the administrator. The sample buyers, sellers, and listings shown in the screenshots are test fixtures.

When data changes, you may need to click **Refresh** to see the latest information.

Demo mode uses a five-second minimum borrow duration. To use the normal two-hour minimum, run `.\mvnw.cmd '-Dmarketplace.testMode=false' javafx:run` in PowerShell.

### Password strength rules

New and replacement passwords must meet all of these checks:

- **Length** is 12–128 UTF-16 code units inclusive, measured by Java's `String.length()`.
- **Uppercase, lowercase, and digit** require at least one ASCII `A`–`Z`, one ASCII `a`–`z`, and one ASCII `0`–`9`.
- **Symbol** requires at least one UTF-16 code unit for which both `Character.isLetterOrDigit` and `Character.isWhitespace` are false. Unicode symbols and punctuation such as `€`, `。`, or `★` can also satisfy this check.
- **Whitespace** as defined by Java's `Character.isWhitespace` is rejected, including ordinary spaces, tabs, and line breaks. `U+0085` is also rejected by the letter and digit checks because Java's regex treats it as a line break. Non-breaking spaces such as `U+00A0` may count as symbols under these rules.

The registration form advertises these ASCII symbols:

```text
! " # $ % & ' ( ) * + , - . / : ; < = > ? @ [ \ ] ^ _ ` { | } ~
```

### Optional AI features

On a fresh checkout, copy `config.example.properties` to `config.properties`. Set `LLM_BASE_URL`, `LLM_API_KEY`, and `LLM_MODEL` there, or set the corresponding environment variables. Use the provider's OpenAI-compatible base URL without `/chat/completions`. `config.properties` is ignored by Git. The core marketplace features work without an API key.

## Compile, test, and generate reports

In IDEA, open the Maven panel and double-click **Lifecycle → compile** to compile, or **Lifecycle → test** to run the default JUnit suite. For the complete submission run, create a Maven run configuration for the repo's `pom.xml` and enter `clean verify -Dmarketplace.uiTest=true` in its **Run** field. The JavaFX smoke test requires a desktop session.

From PowerShell, this command runs the complete suite and generates both HTML reports:

```powershell
.\mvnw.cmd clean verify '-Dmarketplace.uiTest=true' 'org.apache.maven.plugins:maven-surefire-report-plugin:3.6.1:report-only'
```

Open `target/reports/surefire.html` for the test results and `target/site/jacoco/index.html` for coverage. The submission run passed **327/327 tests** with **81.25% overall branch coverage**. The automated AI tests use a local mock provider.

## Assessment evidence

All five required assessment materials are included in [`docs/`](docs/).

| Material | Entry point |
|---|---|
| Application screenshots showing sample inputs and outputs | [Black-box execution evidence (PDF)](docs/screenshots/HKUST-Marketplace-Blackbox-Execution-Evidence.pdf) |
| Unit testing for the implemented tasks (**100% pass**, 327/327) | [JUnit test report](docs/unittest_report/surefire.html) and [test summary](docs/test-results.md) |
| Coverage test (**81.25% branch coverage**, above the 65% requirement) | [JaCoCo coverage report](docs/Coverage_report/index.html) |
| JavaDoc for the implemented tasks | [Task-to-implementation index](docs/JavaDoc/com/hkust/marketplace/package-summary.html#implemented-tasks) and [JavaDoc home](docs/JavaDoc/index.html) |
| Supplementary Notes | [Supplementary Notes (PDF)](docs/supplementary/HKUST-Marketplace-Supplementary-Notes.pdf) |

For setup and role workflows, see the [project guide](PROJECT_GUIDE.md). For manual testing and demonstration, see the [acceptance checks](docs/acceptance-and-testing.md), [black-box test plan](docs/blackbox-test-plan.md), and [demo script](docs/demo-script.md). The [team responsibility map](docs/team-contribution.md) lists the task allocation.
