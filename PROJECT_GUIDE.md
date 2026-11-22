# HKUST Marketplace — Project Guide

## 1. Basis and structure

The implementation follows the Activity 1 PDF (G1–G5 and UC-01–UC-27), plus the Java / JavaFX / Maven / JUnit / JaCoCo course requirements. The original skeleton was a JavaFX in-memory demo; this project keeps its coordinates and JavaFX entry point but replaces the business layer with a persistent, transaction-based service.

```text
HKUST_Marketplace/
├─ pom.xml                         Java 21, dependencies, tests, coverage, formatting
├─ mvnw / mvnw.cmd / .mvn/         Maven Wrapper
├─ start.cmd                      Windows GUI launcher
├─ test.cmd                       Windows test + coverage launcher
├─ start-worker.cmd               Standalone reminder / auto-return worker
├─ config.example.properties      LLM configuration template
├─ README.md
├─ PROJECT_GUIDE.md
├─ docs/
│  ├─ acceptance-and-testing.md
│  ├─ test-results.md
│  ├─ ui-revision-notes.md
│  ├─ interface-and-permission-revisions.md
│  ├─ presentation-cleanup.md
│  ├─ demo-script.md
│  ├─ llm-demo.md
│  └─ screenshots/
├─ src/main/java/com/hkust/marketplace/
│  ├─ MarketplaceApp.java         JavaFX UI for all three roles and shared components
│  ├─ ConversationPane.java       Conversation history, message bubbles and composer
│  ├─ MessagePresentation.java    Readable retained system notices and borrowing snapshots
│  ├─ MarketplaceService.java     Authenticated, ownership-checked application API
│  ├─ Database.java               SQLite connections, prepared SQL, atomic transactions
│  ├─ Row.java                    Query projection and conversion helpers
│  ├─ Passwords.java              Password validation and salted PBKDF2
│  ├─ Photos.java                 Image content / size / dimension validation
│  ├─ AiClient.java               Configurable LLM HTTP client
│  ├─ Exports.java                CSV / XLSX / PDF export
│  ├─ DemoImages.java             Generated cover images for seeded demo listings
│  └─ MaintenanceMain.java        Background worker without a user session
├─ src/main/resources/
│  ├─ schema.sql                  Tables, foreign keys, unique constraints and indexes
│  └─ app.css                     Shared JavaFX styling
└─ src/test/java/com/hkust/marketplace/
   ├─ MarketplaceServiceTest.java
   ├─ MarketplaceCoverageTest.java
   ├─ MarketplaceAppRegressionTest.java
   ├─ MarketplacePolicyRegressionTest.java
   ├─ AiClientTest.java
   ├─ BorrowReturnRegressionTest.java
   ├─ ConversationPaneTest.java
   ├─ DisplayAndExportTest.java
   ├─ ExportsAndPhotosTest.java
   ├─ ExportsRegressionTest.java
   ├─ NotificationContextTest.java
   ├─ MessagePresentationTest.java
   └─ UiSmokeTest.java
```

## 2. Environment and startup

### IntelliJ IDEA Community Edition

1. Open `pom.xml` in this directory as a Maven project.
2. In **File → Project Structure → Project SDK**, select **JDK 21 or newer**; set the language level to 21.
3. Set the Maven Runner JRE to the same JDK.
4. Reload all Maven projects and wait for dependencies.
5. Run `javafx:run` from the Maven panel, or use the terminal:

```powershell
.\mvnw.cmd javafx:run
```

On Windows you can also double-click `start.cmd`. The script uses `JAVA_HOME` when set; otherwise it looks for a JDK 21 installation under the usual user and system locations.

If `JAVA_HOME` points to an old JDK, set it for the current PowerShell session:

```powershell
$env:JAVA_HOME = 'C:\path\to\jdk-21'
.\mvnw.cmd javafx:run
```

The first run downloads Maven and the JavaFX, SQLite JDBC, JUnit and PDFBox dependencies. Later runs can use `.\mvnw.cmd -o javafx:run` when the local repository is complete. This is a desktop application: no browser, HTTP server or external database is required.

### Demo data and accounts

The first launch creates only an administrator with SUPER_ADMIN authority. Both administrator levels use the ADMIN login role. The password is stored as a hash, never as plaintext.

| Role | Username | Initial password |
|---|---|---|
| ADMIN | admin@ust.hk | AdminDemo!2026 |

The role selected on the login screen must match the stored account role. A buyer credential cannot enter the seller or admin workspace. There is no public administrator registration.

Register buyer and seller accounts from **Create buyer / seller account**, or add them through the administrator's **Manage users** page. Sellers create their own listings and submit them for review; approval makes a listing public. There is no **Load demo data** button in the administrator workspace.

Public registration shows optional fields for the selected account type: **BUYER** offers **Residence hall / off-campus (optional, used for meet-up suggestions)**; **SELLER** offers **Preferred meet-up locations (optional)** and **Seller bio (optional)**. Switching account type preserves typed form values, but only fields belonging to the final selected role are saved. All these fields may be left blank. Administrator-created accounts collect identity credentials only; their profile can be updated after signing in.

The super administrator can also choose ADMIN under **Manage users → Add buyer / seller / admin** and create ordinary administrator accounts with their own credentials. Ordinary administrators manage buyer/seller accounts; only SUPER_ADMIN can manage other ordinary administrators. An existing database automatically gains `admin_level`, with its first active administrator promoted once and no password reset. See [the hierarchy and migration notes](docs/interface-and-permission-revisions.md).

The `alice`, `bob` and `charlie` accounts used by automated screenshots are isolated test fixtures. A fresh user database does not create them automatically; existing databases keep their existing accounts.

## 3. Recommended demonstration flow

### 3.1 Seller publishes; administrator approves

1. Sign in as SELLER and open **Create listing**.
2. Choose SELL / LEND / GIVEAWAY first.
3. Fill in the name, primary category, optional secondary category, condition, description and meet-up location. For SELL enter a price in HKD; for LEND enter the maximum lending duration using separate **Days** and **Hours** fields (for example 7 days and 4 hours). Days are whole numbers; hours are from 0 to less than 24 and can be fractional. The maximum must cover the configured request minimum: **5 seconds in test mode**, or **7200 seconds (2 hours) in normal mode**, and cannot exceed 30 days. Partial drafts can still be saved. The TA clarification supersedes the former independent 2-hour seller floor in test mode; it does not require sellers to choose a five-second maximum. Existing stored limits and accepted deal dates are not rewritten automatically. See [the borrowing clarification](docs/ta-borrow-clarifications.md).
4. Add one to six JPG/PNG photos before submission, each at most 5 MiB and 25 megapixels; an incomplete draft may have no photos. Select a photo and click **Use selected as cover**. Newly uploaded photos show their original filenames during the current edit, and names follow cover changes/removal. Existing reopened photos use `Photo N` because original filenames are not stored in SQLite.
5. Drafts auto-save to SQLite about one second after a change. Closing the window also tries to save. An empty editor does not create a draft. Reopen a DRAFT from **My listings** with **Edit selected**.
6. Use **Preview as buyer** to see the shared buyer card. **Submit for review** changes the status to PENDING.
7. Sign in as ADMIN and open **Review submissions**. Select a listing and use **View details** to inspect the description, all photos, moderation information and stored lifecycle dates.
8. Use **Approve selected** or **Reject selected**. Rejection requires a written reason. Ctrl/Shift multi-select supports bulk actions with per-item results.
9. The seller receives an approval/rejection notification. The first time a listing becomes public, buyers who follow that seller receive a new-listing notification.

Sellers may edit or delete only their own DRAFT, PENDING, or unoccupied LIVE listings. Rejected listings keep the reason; create a new draft to republish. Editing LIVE content returns it to PENDING so the changed content cannot bypass review, and cancels existing open requests. Reserved, sold, lent and given listings cannot be edited or deleted by the seller.

My listings defaults to PENDING submissions first. The table still permits its usual column sorting and filters, while omitting the seller's own repeated name and username.

**View details** shows the stored record's actual status and lifecycle dates. Seller **View as buyer** previews the stored content, while the editor's **Preview as buyer** previews current unsaved inputs. Both use the same read-only buyer layout, identified as saved versus unsaved. Unpublished listings show `YYYY-MM-DD HH:mm:ss (after approval)` instead of an invented posting date; published records retain the actual date. See [the detail, preview and sorting guide](docs/history-preview-and-sorting-zh.md).

### 3.2 Buyer browses and buys

1. Sign in as BUYER and open **Marketplace**. Choose **Title**, **Seller**, or both; filter by category (including secondary category), type, price, condition and meet-up location. Setting a minimum or maximum price shows sale listings only. Fixed filters remain available even when the current results are empty.
2. **Quick preview** shows the listing photos and key information. **Open details** starts at the top and is where you can make an offer or request, chat, save the listing, and review other available actions. Only a buyer opening full details increases the view count.
3. The detail view shows all photos, description, status, seller average rating, the admin-verified HKUST badge, report and favourite controls. It displays the title/cover once and omits empty optional labels; maximum lending duration appears only for LEND items.
4. For a SELL listing, click **Make offer**, enter a price, and confirm the item, amount and meet-up location. The request appears in **My deals & requests**.
5. The seller uses **Incoming requests** to accept, decline or counter. The seller can accept only the buyer's original PENDING request; a seller cannot accept their own counter.
6. The buyer may accept the latest counter or **Withdraw / decline counter**. The system rechecks request revision, listing availability and quotas; stale counters cannot be accepted.
7. After acceptance the listing becomes SOLD and an ACTIVE/BOUGHT deal is created. Other open requests are cancelled. The buyer clicks **Complete / self-return**, confirms receipt, then submits a 1–5 star review.

On pages with tables, choose a displayed column beside the search box to search just that field. On the **Notification board**, choose **Read / view** to see the full message and its related context.

Buyer/seller confirmations identify the item and other party rather than a request ID. Sale confirmations show the price, borrowing confirmations show dates/duration, and giveaways show free collection. Transaction tables show the other party instead of repeating the current account; administrator records still retain both parties.

### 3.3 Lending, expired requests and automatic return

1. For a LEND listing, choose **Borrow request**. Enter the proposed **Start** using `yyyy-MM-dd HH:mm:ss`, then the borrow duration in **Days / Hours / Minutes / Seconds**. All units are nonnegative whole numbers; Hours are 0–23 and Minutes/Seconds are 0–59. The proposed end is calculated immediately as start plus duration and is read-only. All UI times are Hong Kong time. Seller LEND counters use the same form, initially filled from the current proposal's start and duration.
2. The default course demo mode uses a **5-second request minimum**, expressed in seconds. The seller's maximum remains in Days + Hours and must cover that minimum. For example, a seller's 7-day maximum permits a five-second test request. The start time defaults to about two minutes in the future so the other role can accept it; adjust the times for your pace.
3. The proposal shows the selected listing's actual maximum, bounded by 30 days. Changing the start or any duration unit updates the calculated end; changing the start also updates the latest permitted end hint. For a five-second test, set Days/Hours/Minutes to 0 and Seconds to 5. Fresh limits are checked again before confirmation, which shows the resulting dates and duration. Acceptance keeps those proposed absolute dates; it does not start a new duration from the time of acceptance. Normal mode uses a **7200-second (2-hour)** request minimum:

```powershell
.\mvnw.cmd '-Dmarketplace.testMode=false' javafx:run
```

4. Acceptance first sets RESERVED; it becomes LENT at the start time. The buyer may self-return early; it becomes RETURNED at the due time.
5. The return record keeps the original dates. The listing returns to LIVE only when it is not removed, the seller is active and no other occupancy exists. A listing removed by an administrator is never resurrected.
6. Reminders fire within 10 seconds of the due time in test mode, or within 24 hours in normal mode. Short loans accepted after the threshold are reminded on the next background pass.
7. Each buyer may hold at most five ACTIVE borrows; the limit is checked on submission and again at final acceptance. Pending requests do not count toward ACTIVE.

An unaccepted LEND proposal in **PENDING** or **COUNTERED** is automatically changed to **REJECTED** when its latest proposed end time is reached. The request, conversation and proposal snapshots remain available, and buyer and seller each receive the expiry reason once. No deal is created and a currently available listing stays available. This is the user's chosen policy among the options allowed by the TA; see [the clarification and manual checks](docs/ta-borrow-clarifications.md).

If only the proposed start has passed but the end is still future, the request is not automatically rejected yet. Acceptance still fails because the start must remain future; a valid new counter, withdrawal or decline can resolve it before end-time expiry. An **already accepted** loan follows the automatic-return flow above, rather than proposal rejection.

The background task runs every second and does not depend on the buyer being logged in. It also runs while the JavaFX window is on the login page. To keep expiry rejection, reminders and returns running after closing every window, start `start-worker.cmd`, which uses the same SQLite database. Running the UI and worker together does not duplicate expiry notifications, returns or reminders. If every process is stopped, no code can run during that period; the next start catches up from persisted dates. Authorized request reads and final decisions also recheck proposal expiry, so a stale open window cannot accept an expired proposal.

The system return and the seller's receipt of the physical item are separate. When the item is back, the seller selects the returned borrowing deal under **Incoming requests & deals** and clicks **Confirm item received**. The system still records `RETURNED` automatically at the agreed deadline. **All deals** marks a borrowing deal `OVERDUE` in red after that deadline if the seller has not confirmed receipt, even when the system status is already `RETURNED`. This also applies if a buyer used self-return but the seller has not confirmed receipt by the deadline. Refresh the administrator table after confirmation; the highlight disappears, while the original due and return times remain unchanged. Existing SQLite files gain the optional receipt timestamp when opened; past confirmations are not inferred.

### 3.4 Giveaway claim

1. On a GIVEAWAY listing click **Claim giveaway** and confirm.
2. The first valid claim creates a PENDING Claim and immediately sets the listing to RESERVED. Only one concurrent claim can succeed.
3. After the seller accepts, a RECEIVED deal is created and the listing becomes GIVEN. The buyer confirms receipt to complete the deal.
4. The reservation is released only if the seller declines or the buyer withdraws before acceptance. An accepted deal cannot be released by the withdraw button.

### 3.5 Chat, favourites and following

- A buyer can open **Chat** from a listing without first making an offer.
- Each buyer and listing has one permanent conversation. The seller can open the same thread from the request list or **Conversations**.
- Text messages, formal offers and every counter snapshot are retained. Changing the current price does not rewrite old chat content.
- Use the conversation search box to find retained messages; click **Refresh** to fetch new messages. New messages create notifications. This is local SQLite polling, not WebSocket chat.
- Favourites appear under **My favourites**; category bookmarks under **Category bookmarks**; followed sellers' listings appear in **Following feed**.
- Removed/favourited listings retain their history and can be un-favourited, but cannot start new transactions or receive new listing reports.
- **Recommendations** ranks by the PDF-permitted request/popularity count and does not require an LLM key.

## 4. Other pages and operations

### Deal history and exports

**My deals & requests** contains request history (including expiry-rejected requests), ACTIVE deals and past deals. **Deal history & insights** shows only COMPLETED / RETURNED deals; a rejected proposal is not a completed deal.

Tables support full-field search, category/status/seller filters, date ranges and Ctrl/Shift multi-select, with an on-screen selection hint. Click column headers to sort IDs, prices, quantities, ratings and timestamps by their underlying values; Refresh and filter changes preserve the selected sorting. Date filtering includes the whole end date. Buyers can reopen the historical listing and conversation.

- Buyer history: CSV / PDF.
- Administrator deal records: CSV / XLSX, including borrow due dates, an OVERDUE filter and red highlighting.
- Seller statistics: PDF / XLSX for the selected period and metrics.

Exports re-run the authenticated query for the current session and apply the current filters; they do not reuse stale rows. CSV is UTF-8 with a BOM and handles quotes/newlines. Its conservative formula protection adds an apostrophe for dangerous prefixes and leading TAB/CR/LF, even for ordinary text beginning with those control characters, so it does not guarantee an exact text round-trip. XLSX is a real Office Open XML ZIP package and writes inline text cells without this added CSV prefix, preserving that whitespace.

Report headings describe the selected filters without empty search fragments or `null` dates. Seller statistics use the period chosen on the statistics page. Only the visible role-appropriate fields are exported.

PDF uses paginated image rendering with the logical `Dialog` font and host-installed font mappings. Text wraps to measured width and is not selectable/searchable. Cross-platform CJK/emoji glyph support has not been verified; Unicode reconstruction and width/margin tests do not establish correct glyph rendering. Install a suitable font or use CSV/XLSX if a character is missing.

History includes deals-per-month and category charts plus badges for 1, 10 and 25 completed deals. Seller statistics use timed view logs, request creation times and deal completion times; they support weekly/monthly trends, bar and pie charts, and persist the chosen metrics in the database. Average rating shows N/A when there are no reviews.

### Reviews, anonymity and reports

Only the buyer of a COMPLETED or RETURNED deal may review, and each deal allows at most one review. A public anonymous review hides the buyer identity but remains traceable in the database and to administrators; other users see only the public projection. Hidden reviews do not count toward the public average. Each buyer may mark a review helpful once and cannot vote for their own review.

On a listing's **Seller reviews** window, choose **Most recent** or **Most helpful**. A buyer can select **Mark helpful** directly on another buyer's review. After voting, that review shows **Marked helpful** and the count updates. A seller or administrator cannot vote.

See [buyer review sorting and voting](docs/screenshots/buyer-review-vote-and-sort.png) and [the administrator's moderation confirmation](docs/screenshots/admin-review-hide-confirmation.png) for examples.

Buyer/seller review tables omit raw hidden/anonymous flags. Anonymous is already shown as the author label; ordinary users do not need the moderation flag. The seller column/filter is also omitted when the page concerns only one selected seller.

Sellers can choose and edit reply templates, reply to reviews or report a review. The reply notification goes to the real buyer even when the review is anonymous. Sellers cannot hide reviews themselves. In **Seller ratings**, the administrator selects one review, enters a reason, and checks its stars, listing, participants and text in the confirmation. After hiding, administrators retain the record for inspection, while the buyer's reviews window and the seller's feedback table update when refocused or refreshed. **Reports** lets an administrator inspect the target, record a resolution and uphold or dismiss the report.

A report does not automatically remove a listing. In **Reports**, **Target status** shows the listing or review's current state separately from the report's decision status. If a listing is taken down or deleted elsewhere, or a review is already hidden, **Uphold & remove / hide target** is disabled. The administrator can still **Inspect target**, **Record as reviewed** with a written note, or **Dismiss report**. Recording a decision does not change the original moderation reason or send another removal notification. Refresh an open Reports page to see changes made elsewhere; the service also checks the target again at confirmation. Resolving the same report twice is rejected.

The Report listing button and service reject removed/deleted or otherwise nonpublic targets, even if a buyer saved the item as a favourite before removal. Authorized historical details and chats remain readable. Public SOLD/GIVEN listings can still be reported from details, including details reopened from My deals. The specification does not define a reporting deadline, so the application does not add one.

### Notifications and profiles

All three roles share the notification and profile components. Date filters and their calendar popups use English; stored timestamps remain in the same time zone. Notifications have a time, category, readable related context, urgency flag and unread state; urgent items sort first. Urgent/read flags display Yes/No, while notification IDs and raw reference IDs are hidden. The internal reference is retained for historical context. Category/date/priority search, read, archive, restore and delete are supported. The unread badge refreshes every three seconds.

Buyer/seller notification text also avoids system deal, conversation and report numbers, including recognized notices saved before this revision. Original message text remains stored; the UI uses a separate readable projection. Formal borrow messages and reminders display Hong Kong dates, while ordinary user text and numbers are preserved. See [presentation cleanup](docs/presentation-cleanup.md) for scope and retained-history behavior.

The current navigation page has a shared visual highlight for buyer, seller and admin. Information, error and confirmation dialogs show their full message in a resizable, wrapped, scrollable text area; select text to copy it.

Changing the full name, seller bio/meet-up locations, avatar or password requires the current password. A successful password change revokes every session for that account and returns to the login page. Avatars are optional and accept JPG/PNG with size and pixel validation.

Password rules follow G2 exactly: **12–128 characters, at least one ASCII uppercase letter, lowercase letter, digit and non-alphanumeric non-whitespace symbol; whitespace is forbidden**. The UI lists all supported ASCII punctuation and clarifies that other non-letter/digit, non-whitespace characters also count as symbols. Rules remain visible alongside real-time strength feedback. Usernames are 3–80 ASCII letters, digits, `@ . _ -`, case-insensitive and globally unique across all roles.

### Administrator accounts and listings

- **Manage users** allows adding buyers/sellers, bulk deactivate/reactivate/delete, and viewing role, administrator level, last login and listing/deal counts. **View selected user** opens credential-free profile details and up to 20 recent account activities. **Edit selected user** permits a full name plus buyer residence or seller bio/meet-up locations; the HKUST Verified identity checkbox appears only for sellers. This badge records administrator-reviewed identity, not a rating or an item-quality guarantee.
- The seeded administrator is SUPER_ADMIN and can create/manage other ordinary ADMIN accounts through the same page. Ordinary administrators cannot manage other administrators. Self-management and changes to SUPER_ADMIN accounts are rejected here; use Manage profile for one's own name/password. The application does not expose promotion/demotion or creation of further SUPER_ADMIN accounts, preventing management cycles and preserving top-level access.
- Deactivation/deletion revokes sessions, blocks new transactions and cancels unaccepted requests. A seller's listings disappear from public browsing. Deletion is an irreversible soft delete: identity, accepted deals, chats and dates remain.
- Administrators may create a listing for a seller; it still goes to PENDING and can be reviewed by the same administrator.
- Administrators may edit any listing status, bulk-change meet-up locations, and bulk delete/take down with a reason. Accepted seller, type, price/dates and chat participants are never rewritten by an edit.
- A takedown notifies the seller and buyers with unresolved requests for that listing; other browsers or chat-only buyers are not notified.
- **Version history** shows Date, Changed by and Changes. **View selected changes** opens a readable, selectable before/after comparison with money, durations and Hong Kong dates formatted for users. Historical photos are counts only; old image contents cannot be reconstructed. **Activity log** records administrative operations.

## 5. LLM configuration

The project never includes or guesses a key. Copy the template:

```powershell
Copy-Item config.example.properties config.properties
```

Edit `config.properties` in the project root:

```properties
LLM_BASE_URL=https://open.bigmodel.cn/api/paas/v4
LLM_API_KEY=your-real-key
LLM_MODEL=glm-4.5-flash
```

You can also set the same names as environment variables; environment variables take precedence. `LLM_BASE_URL` must not include `/chat/completions`; the program appends it. The provider must support HTTPS and an OpenAI-compatible `model` / `messages` request with a `choices[0].message.content` response.

**Never commit the key.** `config.properties` is ignored; submit only the blank `config.example.properties`.

- The create-listing page supports short / medium / detailed descriptions, targeting about 10 / 30 / 60 English words with upper limits of 12 / 35 / 70. Sparse facts may produce fewer words. Overlong suggestions are rejected without retrying or changing the draft. See [AI budgets and review inspection](docs/admin-review-and-ai-lengths.md).
- The request contains the item name, category, condition and seller-provided description facts; private chat, account credentials and other users' personal data are not sent. Photos are not uploaded to the LLM.
- Generated text opens in a separate editable suggestion window. **Apply to description** is required; the listing is never submitted automatically.
- The seller review page can classify a selected review as positive / neutral / negative and stores the result; charts distinguish analysed results from Unavailable. Normalization is case-insensitive and permits only surrounding single/double quotes, Markdown asterisks/backticks, parentheses and trailing periods. The entire remaining response must equal one of those three labels. Other symbols, explanations, negation, uncertainty and multiple labels are rejected, keeping the existing label unchanged.
- Missing configuration, network errors, HTTP errors and invalid responses produce explicit feedback; the draft is preserved. The primary message avoids configuration constant names and internal JSON paths; setup problems refer to this guide instead. Description editing and review viewing remain available.
- The delivered environment does not make paid provider requests without a key. Real provider connectivity and the demo model are documented in [docs/llm-demo.md](docs/llm-demo.md).

## 6. Database, service boundary and concurrency

The default database path is `data/marketplace.db` relative to the working directory. Validated Base64 image content is stored in SQLite so moving the database does not lose photos. Main tables:

| Area | Tables |
|---|---|
| Identity and sessions | users, sessions |
| Listings, versions, views | listings, versions, views |
| Offer / BorrowRequest / Claim | requests (discriminated by `type`) |
| Frozen deal terms | deals (`request_id` unique) |
| Chat | threads, messages |
| Favourites / follows / bookmarks | favourites, follows, bookmarks |
| Reviews and votes | reviews, votes |
| Notifications / reports / audit | notifications, reports, audit |
| Preferences / idempotency | preferences, operations |

`MarketplaceService` is the local application API. Database objects are never exposed to the UI; every protected read, write, statistic and export query validates the random session token, 8-hour expiry, active account status, role and object ownership. Hiding a button is not the security boundary, and the UI never supplies the role used for authorization. Administrators cannot read private chats.

Passwords use PBKDF2-HMAC-SHA256, 210,000 iterations, a random 16-byte salt and a 256-bit derived key with constant-time comparison; plaintext is never stored. SQL uses prepared statements. SQLite enables foreign keys, WAL and a 15-second busy timeout. The SQLite file itself is not encrypted, so a person with file-level access can read listings and chats; the service permissions cover normal application access, not a hostile local administrator.

Every business operation runs in a `BEGIN IMMEDIATE` transaction: checks, state changes, chat snapshots and notifications commit or roll back together. SQLite write locks coordinate clients/processes. Unique indexes prevent a buyer from holding duplicate open requests, duplicate active deals and duplicate reviews. Request and listing revisions prevent stale screens from overwriting newer changes. Submission and message calls use caller idempotency keys. Completion/return, acceptance and moderation either succeed once or reject the stale operation without duplicate effects. Accepted price and dates are copied to the Deal and are not changed by later listing edits.

Back up the database by closing the UI and worker and copying the whole `data` directory. If they are running, include the SQLite `-wal` / `-shm` files. To reset a demo, back up and rename `data`, then restart; do not delete the database while the application is running.

## 7. Requirement coverage index

| Use case | Main entry point / implementation |
|---|---|
| UC-01 Login | Role login, account status, session expiry, last login |
| UC-02 Manage Profile | Shared profile, re-authentication, avatar, logout on password change |
| UC-03 Notifications | Shared board, filters, unread, urgency, archive/delete |
| UC-04 Buyer registration | Buyer form, global uniqueness, password and confirmation |
| UC-05 View Listings | Filters, detail, photos, preview, view log, popularity recommendations, public reviews |
| UC-06 Chat | One permanent private thread, full-text search, formal proposal snapshots |
| UC-07 Sale offers | Submit, counter, buyer accept/withdraw, complete and review |
| UC-08 Borrow | Date/quota checks, counter, expired-proposal rejection, self-return, offline catch-up, reminders, automatic return |
| UC-09 Giveaway | First claim reserves, seller confirms, withdraw/decline, receipt |
| UC-10 Favourites / bookmarks | Listing favourites and category bookmarks |
| UC-11 Following | Follow seller, dedicated feed, first-publication notification |
| UC-12 Rate Seller | One review after completion, anonymous option, helpful votes, average |
| UC-13 Deal History | Unified requests/deals, filters, CSV/PDF, trends and badges |
| UC-14 Report Listing | Detail report, no automatic takedown |
| UC-15 Seller registration | Seller form, bio and meet-up locations |
| UC-16 Create Listing | Type-specific form, six photos, cover, two categories, auto-draft, preview, PENDING |
| UC-17 My Listings | Own listing search, allowed-state edit/delete, per-item bulk results |
| UC-18 Incoming Requests | Accept original, decline, counter, freeze deal, resolve competition |
| UC-19 AI Description | Three lengths, async request, edit, explicit apply, preserve draft on failure |
| UC-20 Seller Stats | Timed logs, weekly/monthly charts, saved metrics, PDF/XLSX |
| UC-21 Handle Reviews | Reply templates, report, real AI sentiment and analytics |
| UC-22 Approval | Full content, search, approve/reject, reason, bulk, notification |
| UC-23 Manage Users | Add/edit/deactivate/reactivate/soft-delete, bulk, activity counts; SUPER_ADMIN management of ordinary admins |
| UC-24 All Listings | Create for seller in PENDING, edit, bulk location/delete, versions, affected-user notices |
| UC-25 Listing Reports | Investigate, uphold/remove, dismiss, resolution and duplicate handling |
| UC-26 Seller Ratings | User/score/date filters, internal anonymity trace, hide and report resolution |
| UC-27 All Deals | Global deals, date/type/status/overdue filters, CSV/XLSX |

## 8. Tests and submission

```powershell
.\mvnw.cmd clean verify
.\mvnw.cmd '-Dmarketplace.uiTest=true' verify
```

Tests use JUnit 5 and temporary SQLite files, so they never touch the demo database. The UI render test requires a desktop session and is opt-in. Results are in `target/surefire-reports/`; JaCoCo HTML is at `target/site/jacoco/index.html`. UI snapshots are in `target/ui-smoke/`. See [docs/test-results.md](docs/test-results.md) for the current test counts and branch coverage.

The smoke test fires the real Generate button after session revocation and verifies that no AI client is created. Successful generation/editing/Apply, the sentiment button flow and export through the native FileChooser are not fully tested end to end. Direct session-helper regression tests cover authorization at the final action boundary; use [the manual acceptance sequence](docs/acceptance-and-testing.md) to rehearse the remaining UI paths.

The submission ZIP should contain source, the Maven Wrapper, `pom.xml`, the blank configuration example, and Markdown documentation. Exclude `data`, real `config.properties`, IDE caches and Maven dependencies. The database is created on the grader's first run.

## 9. FAQ

| Symptom | Action |
|---|---|
| `invalid target release` / JDK too old | Set the IDEA Project SDK and Maven Runner to JDK 21+; check `JAVA_HOME` |
| JavaFX runtime components missing | Start with Maven `javafx:run`; do not launch a plain jar with `java -jar` |
| Maven download failure | Check network/proxy, reload Maven or rerun the Wrapper |
| PowerShell splits `-D...` | Quote the argument, e.g. `'-Dmarketplace.testMode=false'` |
| Borrow acceptance fails because start time passed | Choose a future start, ask the seller to counter, or withdraw and resubmit |
| Data does not refresh | Click the page's Refresh button or reopen the page; the notification badge refreshes automatically |
| Account/listing cannot be used | Check role, status, ownership and occupancy; reopen the page to avoid a stale revision |
| Database busy | Do not hold a write transaction from an external SQLite tool; retry after a moment |
| AI says not configured | Fill `config.properties`; all other features work without a key |
| A clean database appears after restart | Check the working directory; `data` is relative to it |

The UI is intentionally English to match the course use cases. The project is a local JavaFX course system and does not implement HKUST SSO, online payments, email/SMS push or a remote server. The HKUST Verified badge is set by an administrator after review; it is not granted automatically on registration.
