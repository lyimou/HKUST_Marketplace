# Borrowing clarification — 2026-11-14

## Basis and decision

The user supplied the TA's written clarification for Task 1.5 / Activity 1 UC-08: express the minimum time in seconds, and allow the maximum in hours and days. For a proposed end that has already passed before a seller acts, the TA allowed several reasonable policies, including automatic rejection. The user explicitly selected **auto reject**. These screenshots provide course clarification; the selected policy comes from the user's request.

This update supersedes the independent 2-hour seller maximum floor previously chosen in [the 2026-11-12 revision notes](interface-and-permission-revisions.md). The user's additional form improvement asks buyers to enter Start plus a duration instead of typing the end. The calculated end is shown live and is read-only. Storage and expiry retain the PDF's proposed absolute start/end model; this is not the TA's alternative of starting a duration upon acceptance. It does not change accepted deal dates or create a separate seller-specific minimum field.

## Current rules

| Situation | Result |
|---|---|
| Minimum request duration | Expressed in seconds: **5 seconds** in default test mode; **7200 seconds (2 hours)** with `marketplace.testMode=false`. The normal-mode value remains the existing course setting. |
| Seller maximum | Entered with **Days + Hours**. Days are whole numbers; hours may be fractional and must be below 24. The maximum must cover the configured request minimum and cannot exceed 30 days. A 7-day maximum still permits a five-second test request. |
| Buyer borrow form and seller LEND counter | Enter proposed **Start + Days / Hours / Minutes / Seconds**. Duration units are nonnegative whole numbers; Hours are 0–23 and Minutes/Seconds are 0–59. The read-only end updates when the start or duration changes. The total is `Days × 86400 + Hours × 3600 + Minutes × 60 + Seconds`. Existing counter terms initialize the same form. |
| Incomplete draft | May be saved before its fields pass submission validation. Saving a draft is not approval or successful submission. |
| PENDING/COUNTERED LEND proposal whose latest proposed end is at or before the current time | Automatically becomes **REJECTED**. Request, conversation and every proposal snapshot are retained. Buyer and seller each receive a readable expiry reason once. No accepted deal is created, and an otherwise available listing stays available. |
| Only the proposed start has passed; end is still future | No early auto rejection. Acceptance still fails the existing future-start validation. A valid new counter, withdrawal or decline may resolve the request before end-time expiry. |
| A newer valid counter changes the proposed dates | Its current end controls expiry; an older snapshot's end must not reject the newer proposal. |
| Acceptance of a valid proposal | Keeps its calculated absolute start/end. It does not recalculate end as acceptance time plus duration. |
| Already accepted borrowing | Uses reminders, self-return and automatic return. It is not changed into an expired proposal rejection. |
| SELL, GIVEAWAY or already final requests | Unaffected by the LEND proposal-expiry policy. |

Expiry is checked by the session-independent maintenance task, at startup and when authorized request reads/final decisions reconcile state. The task normally runs every second while a UI or standalone worker is open. If all processes are stopped, the next startup catches up from persisted dates. Repeated refreshes, restarts or a simultaneous UI/worker do not create duplicate expiry notices. An open stale screen cannot successfully accept an expired proposal.

Existing SQLite records do not need manual migration or a separate SQLite installation. Stored listing caps and accepted borrowing dates are retained. A later fully validated listing edit/submission must satisfy the mode in which it is performed; opening normal mode does not rewrite an earlier short test listing or accepted deal.

## Follow-up: system return and overdue oversight (2026-11-21)

The TA said, “I still prefer auto-return of item in system, and on seller side, you might have a option to confirm.” For Tasks 1.7 and 3.5, the project keeps the system return and tracks the seller's receipt separately. The due date is the final accepted end time. After that time, a borrowing deal is `OVERDUE` until the seller confirms receipt; it may already be `RETURNED` in the system. This refines Activity 1 UC-27's exclusion of returned deals: for overdue oversight, only a confirmed receipt clears the flag. The seller can also confirm an early buyer self-return. Neither confirmation nor an overdue flag changes the original deal dates or the automatic release of an eligible listing.

To test both sides, follow the overdue check after step **10.16** of the [black-box plan](blackbox-test-plan-zh.md). See [the administrator's overdue filter](screenshots/admin-overdue-after-auto-return.png) and [the seller's confirmation button](screenshots/seller-confirm-borrow-receipt.png).

## How to check it manually

Use the isolated test database and accounts in the [Chinese black-box plan](blackbox-test-plan-zh.md). Steps **04.02–04.03** check the seller maximum, **10.25** checks live duration conversion and invalid units, **10.07** checks the unchanged normal minimum, **10.08** distinguishes start-time validation, and **10.21–10.24** reuse L06 for pending/counter expiry, latest-counter timing and restart catch-up before the quota cases. These are test instructions, not a claim that the manual cases have already passed. The executed automated results belong in [the test report](test-results.md).

For a quick default-mode check, create a LEND item with 7 Days + 0 Hours. As buyer, set a future Start, duration 0 Days / 0 Hours / 0 Minutes / 5 Seconds, and check that the read-only end is exactly five seconds later. Submit without accepting it. After its end, refresh the buyer and seller request pages: the request should be REJECTED with an expiry reason, the item still available, and no deal created. Open its conversation to confirm the proposal history remains; refresh again and check that each side has only one expiry notice. Repeat after stopping every process before the end and restarting after it.

No LLM call or API key is needed for these borrowing checks.

## Execution examples

| Screen | Example |
|---|---|
| Seller listing maximum in Days + Hours | [Seller editor](screenshots/seller-editor.png) |
| Buyer Start + duration and calculated end | [Borrow form](screenshots/borrow-limits.png) |
| Seller counter using the same duration units | [LEND counter](screenshots/borrow-counter-duration.png) |
| Retained request after automatic expiry rejection | [Rejected borrow proposal](screenshots/auto-rejected-borrow.png) |

These screenshots illustrate the application output; they do not replace the per-case results or coverage report.
