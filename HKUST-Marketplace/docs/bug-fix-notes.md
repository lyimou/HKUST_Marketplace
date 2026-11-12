# Boundary fixes and regression evidence — 2026-11-12

The fixes address the local code review and the two Activity 2 readiness/action-plan documents. They retain the existing JavaFX architecture and do not add new marketplace features.

| Defect | Corrected behavior | Regression evidence |
|---|---|---|
| SMART calendar parsing changed invalid dates | Strict proleptic-year parsing rejects nonexistent dates and invalid times; confirmation is formatted from parsed timestamps | `MarketplaceAppRegressionTest`: invalid November/February dates, month 13, invalid time, valid leap day and Hong Kong round-trip |
| Self-return after expiry differed from worker catch-up | Both paths deliver at most one reminder and record return at the accepted due time; early returns keep their actual time | Seven `BorrowReturnRegressionTest` cases, including exact due time, both operation orders, cross-month statistics, removals and deactivation |
| Failed authentication could still start AI generation | Both AI actions return before creating a client on failed re-authentication; callbacks also verify the original session | UI smoke replaces the client factory with a counter and proves logout causes zero client creations; session regression checks cover expiry and replacement |
| Session could change while the save dialog was open | Export rechecks the captured session, reloads filtered records and rechecks immediately before writing | Revoked/expired/replaced session tests; a revoked session cannot authorize a cached export write |
| PDF wrapped by character count and clipped wide text | All report text, including headings, wraps by actual font metrics; Unicode code points and explicit line breaks are retained | Long W/CJK/emoji width and reconstruction checks; generated PDF image margins are checked |
| Multiline CSV formula prefixes escaped the check | Prefix detection examines leading whitespace and dangerous initial characters without relying on a single-line regular expression | Multiline/Unicode whitespace/tab/CR/LF formula regression cases and plain-text preservation |
| AI response formatting was brittle | One unambiguous sentiment label can be normalized from case, Markdown, punctuation or explanation; absent, multiple or negated labels are rejected | Parameterized offline `AiClientTest`; the service still whitelists canonical values |
| AI transport errors exposed inconsistent parser failures | Missing configuration, HTTP failures, timeouts, disconnects and invalid response shapes have clear sanitized errors | Local HTTP fixtures for successful parsing, 401/403/429/500, malformed/blank/overlong output, timeout and interruption |
| Description generation inferred unsupported facts | Stricter facts-only prompt; short style is the default; explicit editable suggestion, warning and Apply are retained | Offline request-body checks validate the prompt; no new provider calls were used to claim model accuracy |

The sample configuration is now empty; existing local credentials were preserved in ignored `config.properties`. A check found no occurrence of the currently configured key in tracked working-tree files, old ZIP contents, or the configuration-history revision examined. This is a scoped check, not a claim about every possible historical secret or screenshot.

## Verification

JDK 21.0.12, Maven Wrapper 3.9.6:

```powershell
.\mvnw.cmd clean verify '-Dmarketplace.uiTest=true'
.\mvnw.cmd javadoc:javadoc
```

The clean verification completed with **126 tests, zero failures, zero errors and zero skipped tests**. Overall branch coverage is **892/1259 = 70.85%**, with no UI/AI coverage exclusions. See [test-results.md](test-results.md).

The AI tests use an injected configuration and explicit loopback-only HTTP test allowance. The production constructor still requires HTTPS. Neither the unit tests nor the UI regression makes a paid provider request; **new real LLM requests during these fixes: 0**.

Some critical transaction/moderation/review tests now assert `IllegalArgumentException` rather than accepting every runtime exception. Null login parameters also produce the normal validation exception instead of an accidental NPE. Broad assertions remain for some legacy low-level edge cases; the suite is not a proof of all possible inputs.

## Remaining submission work

These fixes do not constitute a Canvas submission or a claim that every readiness-plan task is complete. Existing screenshots are still the earlier examples; the five paired input/output evidence cases, final ZIP from the chosen final revision, and team rehearsal/submission remain separate tasks. The old ZIP was not silently replaced. No commit, push, branch merge, secret rotation or Git-index cleanup was performed.

Model output can still contain unsupported claims despite the stronger prompt. Sellers must verify every sentence; sentiment normalization is conservative rather than a general language-understanding guarantee. The six earlier real requests remain historical integration evidence, not a new provider-quality benchmark.
