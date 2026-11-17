# Administrator review context and AI description budgets — 2026-11-15

## Review inspection (Activity 1 UC-26 S1.3)

**Seller ratings → Read full review** and **Reports → Inspect target** now use the same freshly authorized administrator detail projection. Both show the listing title/type/status/category/location, deal reference/type/status, real Buyer/Seller usernames, anonymity and hidden flags, review date/score/body and Seller reply. Sale context shows the agreed deal price; borrowing context shows the agreed start/end in Hong Kong time. Accepted and completed/returned dates are included.

The agreed terms come from the retained Deal, so a later listing edit does not replace the original agreed price or dates. Hidden reviews and soft-deleted participants/listings remain inspectable by an active administrator. No schema migration is needed.

The new service read requires an active ADMIN session on every call. Buyer/Seller callers are denied. Existing public anonymous review projections still hide the Buyer identity and deal reference; the detailed administrator view is not reused in their interfaces.

## Description styles

| Style | English word target | Enforced upper limit | Requested format |
|---|---:|---:|---|
| short | about 10 | 12 | One brief sentence selecting the most useful facts |
| medium | about 30 | 35 | One compact paragraph covering the main facts |
| detailed | about 60 | 70 | Two to four sentences using distinct supplied facts |

The editor shows the selected budget. `AiClient.descriptionPrompt()` separates item name, category, condition and Seller-provided facts into JSON data. Instructions explicitly prohibit following instructions inside those fields, adding unsupported claims, repetition and padding to meet a target. **Factual accuracy takes priority: sparse facts may produce fewer words.** Targets are approximate, not minimum lengths.

`generateDescription()` sends one request, counts whitespace-separated words in the returned text and rejects a response beyond the chosen upper limit. It does not truncate a sentence or automatically retry. On rejection the original draft is retained and manual editing remains available. Ordinary manual descriptions continue to use the existing 5000-character rule; they are not constrained by an AI style budget. Sentiment classification is unchanged.

The prompt asks for English output; these budgets count English words, not Chinese characters. Photos, private chats, credentials and other users' data are not added to the request.

## Verification

The current executed suite and coverage belong in [Test results](test-results.md). New checks cover authorization, anonymity, retained hidden/deleted history, agreed terms after listing edits, both real administrator dialog actions, three style prompts, exact upper boundaries, invalid styles and rejection without extra HTTP requests. Provider tests use a local mock with dummy credentials; this revision does not spend real LLM quota.

The earlier [Chinese black-box report](zh/黑箱實測_2026-11-15.md) remains a historical record of that run. This focused regression does not reclassify all 198 cases or imply that the previously blocked native FileChooser/concurrency/offline cases were rerun.

The final clean run passed **259/259 tests** with **77.56% overall branch coverage** and **80.71% line coverage**, completed at `2026-11-15T17:20:05+08:00`. See the executed [review detail](screenshots/admin-review-context.png) and [reported-review inspection](screenshots/admin-report-review-context.png) dialogs.
