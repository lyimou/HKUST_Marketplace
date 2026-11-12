# Demo Script — HKUST Marketplace (Group 46)

> Goal: cover Buyer / Seller / Admin, all three listing types, AI description, chat, completion and review in 10–12 minutes.
> Runtime: JDK 21; `config.properties` uses Zhipu GLM (see `docs/llm-demo.md`).

## 0. Two minutes before the demo

1. Close old JavaFX / worker processes to avoid SQLite locks.
2. For a clean environment, back up and rename `data/`; the database is created on the next start. Otherwise use **Load demo data** on the administrator page.
3. Start:

```powershell
$env:JAVA_HOME = 'C:\path\to\jdk-21'
.\mvnw.cmd javafx:run
```

4. Accounts:

| Role | Username | Password |
|---|---|---|
| Admin | `admin@ust.hk` | `AdminDemo!2026` |
| Buyer | `alice` | `BuyerDemo!2026` |
| Buyer | `bob` | `BuyerDemo!2026` |
| Seller | `charlie` | `SellerDemo!2026` |

> Select the correct role on the login screen. A wrong role must fail; this is a useful validation demonstration.

## 1. Administrator: demo data and review (about 2 minutes)

1. Sign in as **ADMIN**.
2. Click **Load demo data** → creates alice / bob / charlie and three listings with generated cover images.
3. Open **Review submissions** and show the empty queue (demo listings are already LIVE).
4. Switch to **Manage users**: role filter, last login, listing/deal counts.
5. Switch to **All deals**: deal records, OVERDUE filter/highlighting, CSV/XLSX export entry points.
6. Switch to **Reports**: explain the moderation flow; if data exists, demonstrate uphold/dismiss.

## 2. Seller: create listing + AI description + preview (about 3 minutes)

1. Sign in as **SELLER** (charlie).
2. **Create listing**: choose **SELL**; enter item name, category, condition, description, price and meet-up location.
3. Upload one or two JPG/PNG photos; select one → **Use selected as cover**.
4. Use the default **short** style, then click **Generate AI suggestion** (medium/detailed remain available):
   - On success, read the visible factual-review warning, remove any unsupported claims in the editable suggestion window, then **Apply to description**.
   - On HTTP 429/timeout, explain the free-model rate limit and use `glm-4.5-flash` or the manual description; do not block the demo.
5. **Preview as buyer**: show the buyer-style card (must be LIVE/available, not grey PREVIEW).
6. **Submit for review** → confirm; return to My listings and show PENDING.
7. Sign in as **ADMIN** → Review submissions → **View as buyer / details** to inspect all photos and the description → **Approve selected**.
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

- **LEND**: buyer **Borrow request** with a start two minutes in the future and a 5–30 second demo duration; seller accepts; show RESERVED → LENT → automatic RETURNED and the due reminder.
- **GIVEAWAY**: buyer **Claim giveaway**; the listing immediately becomes RESERVED; seller accepts → GIVEN. Explain that a second concurrent claim fails.

## 6. Notifications, profile and statistics (about 1 minute)

- Notification board: unread badge, urgent items first, archive/restore, delete.
- Manage profile: a profile change requires the current password; changing the password logs the user out (demonstrate once).
- Seller Statistics: views/requests/completed trends, bar/pie charts, PDF/XLSX export.

## 7. Fallbacks

| Symptom | Action |
|---|---|
| AI 429 / timeout | Switch to `glm-4.5-flash`, retry once; otherwise use a manual description and continue |
| Database busy | Close other JavaFX/worker processes; wait 15 seconds and retry |
| Login fails | Check the selected role and whether the account is deactivated |
| Too many table columns | Resize columns; prioritise title/status/price during the demo |
| Demo data already exists | **Load demo data** runs only once; reset `data/` following the README if needed |

## 8. Talking points (grading criteria)

- Role isolation is enforced in the **service layer**, not only by hiding buttons.
- Concurrent claim/accept uses `BEGIN IMMEDIATE` plus unique indexes; only one succeeds.
- Passwords use PBKDF2 with a random salt; a password change revokes every session.
- Notifications catch up after offline periods / restart (worker).
- Soft deletion keeps deals and chats; takedown notifications go only to affected buyers with unresolved requests.
- Tests: 126/126 passing; overall branch coverage 70.85% (see `docs/test-results.md`). The new AI regression cases use localhost mocks, so routine testing does not spend provider quota.
