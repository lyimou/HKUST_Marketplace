# Demo Script — HKUST Marketplace (Group 46)

> Goal: cover Buyer / Seller / Admin, all three listing types, AI description, chat, completion and review in 10–12 minutes.
> Runtime: JDK 21. To demonstrate optional AI features, follow the [LLM setup](../PROJECT_GUIDE.md#5-llm-configuration).

## 0. Two minutes before the demo

1. Close old JavaFX / worker processes to avoid SQLite locks.
2. Use a prepared demonstration database, or register the buyer/seller accounts below on a fresh database. Create the sample SELL, LEND and GIVEAWAY listings as seller, then approve them as administrator. There is no administrator demo-import button. Back up data before preparing a clean environment.
3. Start:

```powershell
$env:JAVA_HOME = 'C:\path\to\jdk-21'
.\mvnw.cmd javafx:run
```

4. Accounts:

| Role | Username | Password |
|---|---|---|
| Admin (SUPER_ADMIN) | `admin@ust.hk` | `AdminDemo!2026` |
| Buyer | `alice` | `BuyerDemo!2026` |
| Buyer | `bob` | `BuyerDemo!2026` |
| Seller | `charlie` | `SellerDemo!2026` |

> Select the correct role on the login screen. A wrong role must fail; this is a useful validation demonstration.

## 1. Administrator: demo data and review (about 2 minutes)

1. Sign in as **ADMIN**.
2. Inspect the accounts and listings prepared in step 0. A fresh database initially has only the administrator, so register the other accounts and submit/approve listings through the normal workflow.
3. Open **Review submissions** and show the empty queue (demo listings are already LIVE).
4. Switch to **Manage users**: role filter, administrator level, last login, listing/deal counts. If demonstrating multi-admin support, use **Add buyer / seller / admin → ADMIN** to create an ordinary administrator with chosen strong credentials; it uses the same ADMIN login but cannot manage other administrators.
5. Switch to **All deals**: deal records, OVERDUE filter/highlighting, CSV/XLSX export entry points.
6. Switch to **Reports**: explain the moderation flow; if data exists, demonstrate uphold/dismiss.

## 2. Seller: create listing + AI description + preview (about 3 minutes)

1. Sign in as **SELLER** (charlie).
2. **Create listing**: choose **SELL**; enter item name, category, condition, description, price and meet-up location.
3. Upload one or two JPG/PNG photos; select one → **Use selected as cover**.
4. Use the default **short** style, then click **Generate AI suggestion** (medium/detailed remain available):
   - On success, read the visible factual-review warning, remove any unsupported claims in the editable suggestion window, then **Apply to description**.
   - On HTTP 429/timeout, explain the free-model rate limit and use `glm-4.5-flash` or the manual description; do not block the demo.
5. **Preview as buyer**: show the read-only buyer layout with the current editor values. The posting time shows a placeholder until approval.
6. **Submit for review** → confirm; return to My listings and show PENDING at the top of the default order. Point out the selected navigation page highlight.
7. Sign in as **ADMIN** → Review submissions → **View details** to inspect all photos, the full description and stored metadata → **Approve selected**.
8. Return to SELLER → show the approval notification and LIVE status in My listings.

## 3. Buyer: browse, offer, chat (about 3 minutes)

1. Sign in as **BUYER** (alice).
2. Marketplace: search by title/seller; filter by category/type/condition/location/price; try **Quick preview**.
3. Open **Calculus textbook**: photos, description, seller rating/Verified badge, view count.
4. **Make offer**: enter a price → confirmation shows item/price/meet-up → submit.
5. Open **Chat**: send a message, then **Formal offer / counter** to show the formal-proposal snapshot in the thread.
6. **My deals & requests**: show the PENDING offer; reopen the listing/chat.

## 4. Seller accepts; buyer completes and reviews (about 2 minutes)

1. Switch to **SELLER** → **Incoming requests**: select the offer → **Counter** (change price) or **Accept original request**.
2. Switch to **BUYER** → My deals: **Accept seller counter** if countered → confirm.
3. Exchange one more chat message; notifications show accepted/new-message entries.
4. Buyer → My deals → **Complete / self-return** → confirm → **Rate seller**: 5 stars and a comment (optionally anonymous).
5. Seller → Reviews & feedback: show the review, reply templates and AI sentiment (if available). Administrator → Seller ratings can hide a review.

## 5. Lending and giveaway (about 1 minute, optional)

- **LEND**: seller specifies a maximum such as **7 Days + 0 Hours** (it must cover the configured minimum: 5 seconds in test mode, 7200 seconds in normal mode; at most 30 days). Buyer **Borrow request** shows that listing's maximum and the seconds-based minimum. Set Start two minutes in the future and duration 0 Days / 0 Hours / 0 Minutes / 5 Seconds; show the read-only end update live when Start or duration changes. Seller LEND counters use the same form. Accept the request, preserving the proposed dates; show RESERVED → LENT → automatic RETURNED and the due reminder. On a separate unaccepted request using the same available listing, let its calculated end pass: PENDING/COUNTERED becomes REJECTED, both parties receive one expiry notice, and the request/chat history remains. See [the TA clarification](ta-borrow-clarifications.md).
- **GIVEAWAY**: buyer **Claim giveaway**; the listing immediately becomes RESERVED; seller accepts → GIVEN. Explain that a second concurrent claim fails.

## 6. Notifications, profile and statistics (about 1 minute)

- Notification board: unread badge, urgent items first, archive/restore, delete.
- Manage profile: a profile change requires the current password; changing the password logs the user out (demonstrate once).
- Seller Statistics: views/requests/completed trends, bar/pie charts, PDF/XLSX export.
- Open a long message if available: the shared dialog can be resized, scrolled and copied. A removed favourite cannot receive a new report; a public SOLD/GIVEN item's details still offer reporting.

## 7. Fallbacks

| Symptom | Action |
|---|---|
| AI 429 / timeout | Switch to `glm-4.5-flash`, retry once; otherwise use a manual description and continue |
| Database busy | Close other JavaFX/worker processes; wait 15 seconds and retry |
| Login fails | Check the selected role and whether the account is deactivated |
| Too many table columns | Resize columns; prioritise title/status/price during the demo |
| Sample accounts do not exist | Register them or add buyer/seller accounts in Manage users; existing screenshot fixtures are not automatically imported |

## 8. Talking points (grading criteria)

- Role isolation is enforced in the **service layer**, not only by hiding buttons.
- Concurrent claim/accept uses `BEGIN IMMEDIATE` plus unique indexes; only one succeeds.
- Passwords use PBKDF2 with a random salt; a password change revokes every session.
- Notifications catch up after offline periods / restart (worker).
- Soft deletion keeps deals and chats; takedown notifications go only to affected buyers with unresolved requests.
- The full suite passed 327/327 tests with 81.25% overall branch coverage. The AI regression cases use localhost mocks. See [test results](test-results.md).
