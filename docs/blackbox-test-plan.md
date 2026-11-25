# HKUST Marketplace: Black-box Test Plan

Plan date: 14 November 2026 (Hong Kong). Scope: all 29 subtasks in the course requirements, Tasks 1.1–1.11, 2.1–2.10, and 3.1–3.8, including H-Group extensions. The plan also refers to G1–G5 and UC-01–UC-27 in `HKUST-Marketplace-Activity1-Group46.pdf`. The assignment requirements and Activity 1 materials are stored separately from the repository.

This is a procedure for running checks. Record the actual outcome for each case. Use the UI, application launch and shutdown, configuration inputs, and exported files. Keep source code, database contents, and the system clock untouched. If an entry point is missing or the result differs from the assignment or Activity 1 specification, record the discrepancy.

The [TA clarification](ta-borrow-clarifications.md) permits a minimum expressed in seconds and a maximum entered in days and hours. Test mode uses a five-second minimum, and normal mode uses 7,200 seconds. The seller's maximum must cover the current minimum. The team chose to auto-reject an unaccepted borrow proposal when its proposed end passes.

Buyer borrow requests and seller LEND counters use **Start + Days / Hours / Minutes / Seconds**. The form updates the read-only end time live. Use whole, nonnegative units, with Hours from 0 to 23 and Minutes/Seconds from 0 to 59. Set unspecified units to zero. Enter one minute as Minutes=1. The proposal stores absolute start/end dates, and acceptance retains those dates.

## How to run the plan

- Follow sections **00–19** in order. Reuse accounts, listings, conversations, and deals. Leave deactivation, deletion, and irreversible operations until the end.
- `T1.5` means Task 1.5 of the assignment. Each case lists the relevant task or use case.
- After changing windows or pages, use **Refresh** before judging the result. Use the conversation's own **Refresh** for chat. Keep a view stale only where a case requests it.
- Return filters to **All** and clear search and date fields after a check. Use **Search / refresh** after changing Marketplace filters. Most tables apply filters immediately. Seller Statistics uses **Apply & save dashboard**.
- All dates and times are in **Hong Kong time**. `N` is the current time at that step. Recalculate relative examples. Acceptance requires the proposed start to remain in the future. Auto-rejection checks the latest proposed end of a PENDING or COUNTERED LEND request.
- Record `PASS / FAIL / BLOCKED / NOT RUN` with the case ID. Use the recovery instructions and continue any cases whose prerequisites still hold.
- The plan samples equivalence classes, significant boundaries, and invalid flows. Optional time-consuming and repeated milestone checks are listed separately.

### Accounts and windows

Use **`CampusTest!2026`** as the initial password for newly created test accounts. Use these credentials only with the isolated test database.

| ID | Login type / level | Username | Full name | Creation and later use |
|---|---|---|---|---|
| A0 | ADMIN / SUPER_ADMIN | `admin@ust.hk` | Administrator | Seeded with `AdminDemo!2026` on a fresh database. Reviews listings, verifies sellers, manages accounts, and performs final cleanup. |
| B1 | BUYER | `bb14_buyer1` | `BB14 Buyer One` | Public registration. Main buyer for transactions, quotas, borrowing, history, and the anonymous review. |
| S1 | SELLER | `bb14_seller1` | `BB14 Seller One` | Public registration. Main seller for listings, requests, statistics, AI, and the post-deletion history check. |
| B2 | BUYER | `bb14_buyer2` | `BB14 Buyer Two` | Created by A0 for competing sale offers and giveaway claims, helpful votes, isolation, and account lifecycle checks. |
| S2 | SELLER | `bb14_seller2` | `BB14 Seller Two` | Created by A0 for seller filters, administrator-created listings, and isolation. |
| A1 | ADMIN / ADMIN | `bb14_admin1` | `BB14 Ordinary Admin` | Created by A0 to check ordinary administrator permissions, hierarchy, and profile management. |

Keep `W-A=A0`, `W-S=S1`, `W-B1=B1`, and `W-B2=B2` open. Temporarily switch the corresponding window to S2 or A1 as needed. The session revocation and normal-mode boundary checks briefly require another window.

### Test fixtures

Prepare synthetic image and text files as described below. The filenames are labels used throughout the plan. Equivalent fixtures are fine if they meet the stated properties.

| File | Purpose |
|---|---|
| `photo-1.png`, `photo-2.jpg`, `photo-3.png` … `photo-7.png` | Seven distinct numbered images for both formats, the six-photo limit, cover changes, removal, and previews. |
| `size-exact-5MiB.png` | Decodable PNG sized exactly 5,242,880 bytes. |
| `size-over-5MiB.png` | Decodable PNG sized 5,242,881 bytes. |
| `over-25MP.png` | 5001×5000 pixels and smaller than 5 MiB to isolate the pixel limit. |
| `fake-image.png` | Plain text saved with a PNG extension to test content validation. |
| `wrong-extension.gif` | Valid GIF for the extension filter. The system picker may block selection. |
| `password-128.txt` / `password-129.txt` | 128- and 129-character passwords that meet all composition rules. Copy without a line break. |
| `title-161.txt` / `description-5001.txt` | Over-limit title and description. Remove one character for the corresponding boundary value. |
| `message-4000.txt` / `message-4001.txt` | Long messages ending in `BB14-END` to check the length limit and readability. |

## 00. Isolated environment and records

Open PowerShell in the project root containing `pom.xml`. This plan uses `data/blackbox-20261114.db`. If the file already exists, choose a new filename and use it in every test window to avoid mixing runs.

```powershell
# Close existing project processes before cleaning build output.
$env:JAVA_HOME = 'C:\path\to\jdk-21'   # Replace with this machine's JDK 21+ path.
.\mvnw.cmd clean compile

# Run the same launch command in all four PowerShell windows.
.\mvnw.cmd '-Dmarketplace.db=data/blackbox-20261114.db' '-Dmarketplace.testMode=true' javafx:run
```

The initial dependency download requires internet access. Use Maven for the whole run so the IDE and Maven do not write build outputs simultaneously. In this plan, restarting via `start.cmd` means using the command above with the test database. The default `start.cmd` uses the regular database.

| ID | Action / input | Expected result | Requirement |
|---|---|---|---|
| 00.01 | Open the first window. Record the Git commit, JDK, test DB path, Hong Kong date, and tester. | The test environment is reproducible and isolated from normal data. | Technical and submission requirements |
| 00.02 | Create a results log using the final template and a local folder for screenshots and exports. | Each artifact belongs to the same run. Test credentials stay separate from real ones. | Submission requirements |
| 00.03 | Inspect the account types on the login and public registration screens. | Login offers BUYER, SELLER, and ADMIN. Public registration offers BUYER and SELLER. | T1.1, T2.1, T3.1 |

## 01. Registration and sign-in

Start with **Create buyer / seller account**. After each failed attempt, stay on the form and fix the field under test. Keep the other values valid so they do not mask the result.

First check the role-specific fields. BUYER shows **Residence hall / off-campus (optional, used for meet-up suggestions)**. SELLER shows **Preferred meet-up locations (optional)** and **Seller bio (optional)**. Switch back and forth in the same form. Hidden fields leave no blank layout space. Typed values can reappear when switching back, and only fields applicable to the final role are stored. This check covers T1.1, T2.1, UC-04, and UC-15 without creating an extra account.

| ID | Window / action and input | Expected result | Requirement |
|---|---|---|---|
| 01.01 | Create B1 as BUYER, username `bb14_buyer1`, both passwords `CampusTest!2026`, and a blank full name. Click **Create account**. | The blank name is rejected and no account is created. Restore `BB14 Buyer One`. | T1.1 |
| 01.02 | Try a blank username, `ab`, `bb14 buyer`, and the non-ASCII username produced in PowerShell by `-join [char[]](0x6E2C,0x8A66,0x8CB7,0x5BB6)`. Click **Create account** each time. | Each value is rejected. The user can correct the input and stays on the form. | T1.1 |
| 01.03 | Restore B1's username. Set both passwords to `Aa1!xxxxxxx` (11 characters). | The short password is rejected and the hint explains the rule. | T1.1 |
| 01.04 | Set both passwords to each of `campustest!2026`, `CAMPUSTEST!2026`, `CampusTest!xxxx`, and `CampusTest2026`. | The missing uppercase, lowercase, digit, and symbol conditions each cause rejection. | T1.1 |
| 01.05 | Set both passwords to `Campus Test!2026`, then try the content of `password-129.txt`. | Whitespace and a password longer than 128 characters are rejected. | T1.1 |
| 01.06 | Enter password `CampusTest!2026` and confirmation `CampusTest!2027`. | The mismatch is rejected without creating an account. | T1.1 |
| 01.07 | Restore both passwords to `CampusTest!2026`, leave Residence blank, and create the account. | Registration succeeds for B1 with Residence left blank. | T1.1 |
| 01.08 | Open registration again and use `BB14_BUYER1` with otherwise valid input. | The case-insensitive duplicate is rejected. B1 is unchanged. | T1.1 |
| 01.09 | Switch the form to SELLER. Keep username `bb14_buyer1`, set name to `BB14 Seller One`, and use a valid password. | The duplicate username is rejected across roles. | T1.1, T2.1 |
| 01.10 | Change the username to S1. Leave Seller bio and Preferred meet-up locations blank. Try a blank name, a weak password, and mismatched confirmation, then correct the inputs. | SELLER registration enforces the same checks. | T2.1 |
| 01.11 | Create S1 with both optional fields blank. Then attempt Buyer registration with `admin@ust.hk`. | S1 is created. The seeded Admin username is rejected as a duplicate. Add Seller bio and locations in 16.03. | T2.1, T1.1, T3.1 |
| 01.12 | In W-B1, try a nonexistent username, B1's wrong password, and B1 with SELLER. Then sign in correctly as BUYER. | The first three attempts fail. The correct login opens the Buyer workspace. | T1.2 |
| 01.13 | In W-S, try S1's wrong password and S1 with BUYER, then sign in correctly as SELLER. | Only the correct attempt opens the Seller workspace. | T2.2 |
| 01.14 | In W-A, try the Admin's wrong password and the correct credentials with BUYER. Then select ADMIN and use `AdminDemo!2026`. | Only the final attempt succeeds for the seeded administrator. | T3.1 |

## 02. Create the remaining accounts as Admin

| ID | Action / input | Expected result | Requirement |
|---|---|---|---|
| 02.01 | As A0, use **Manage users → Add buyer / seller / admin** to attempt creation with B1's username. | The duplicate is rejected and the original account stays intact. | T3.3 |
| 02.02 | In the same form, try a blank name, a weak password, and a confirmation mismatch. Correct the fields using the B2 row and confirm creation. | Invalid attempts leave no partial account. The final action creates B2 as BUYER. | T3.3 |
| 02.03 | Create S2 as SELLER and A1 as ADMIN using the names and initial passwords above. | The authorized administrator can create all three roles. A1 has the ordinary Admin level. | T3.3 (H) |
| 02.04 | In Manage users, filter by BUYER, SELLER, and ADMIN with ACTIVE status and search for `bb14_`. | Each filter shows matching accounts. Reset to **All**. | T3.3 (H) |
| 02.05 | Select S1 and open **Edit selected user**. Leave the name unchanged, enable **HKUST Verified seller**, and save. Cancel once, then repeat and confirm. | Cancel leaves the account unchanged. The confirmed edit sets Verified to Yes and enables the Buyer-facing badge. | T3.3, T1.3 |
| 02.06 | Sign into W-B2 as B2 with role BUYER. | B2 can sign in and has an account distinct from B1. | T1.2, T3.3 |
| 02.07 | Temporarily sign into W-A as A1. Inspect the creation role choices and try editing or deactivating A0. | A1 can manage buyers and sellers. ADMIN is absent from creation options, and A0 cannot be managed. | T3.3 (H), UC-23 |
| 02.08 | As A1, try self-editing through **Manage users**. Switch W-A back to A0. | A1 is directed to **Manage profile**. A0 still signs in. | T3.3, T3.4 |
| 02.09 | As A0, select S1 and open **View selected user**. | Details include the seller bio, meet-up locations, status, creation and login times, listing/deal counts, and recent activity. Credentials, hashes, and session tokens are absent. | T3.3, UC-23 |
| 02.10 | Edit S1's bio to `BB14 admin-edited bio.` and locations to `Library`. Save and confirm, then reopen details. Edit B2's residence to `Hall II` in the same way. | Each applicable field is saved and can be reopened. Other role data stays intact. | T3.3, UC-23 |
| 02.11 | Open **Edit selected user** for B2 and A1, then close each form. | Neither form has the seller verification checkbox, bio, or meet-up fields. Buyer has Residence. | T3.3 |
| 02.12 | Shrink the main window to minimum size, scroll right in the Manage users table, then restore the window. | The horizontal scrollbar reaches the rightmost column. | NFR, T3.3 |

## 03. Listing editor, photos, and three AI styles using S01

Use this draft alone at first so extra listings left by failures or cancellations are easy to detect.

On the Seller page, **View details** shows actual stored states, dates, and reasons. **View as buyer** previews saved content, and the editor's **Preview as buyer** previews the current form. The buyer-layout previews distinguish Saved and Unsaved. An unpublished listing should show `YYYY-MM-DD HH:mm:ss (after approval)` for posting time.

| ID | S1 action / input | Expected result | Requirement |
|---|---|---|---|
| 03.01 | Open **Create listing**, leave everything blank, close the editor, and return to **My listings**. | No empty draft is created. | T2.3, UC-16 |
| 03.02 | Reopen the form and select SELL, LEND, and GIVEAWAY. | Type is the first choice. SELL uses price, LEND uses Days + Hours, and GIVEAWAY needs neither. | T2.3 |
| 03.03 | Choose SELL, title `BB14-S01 Calculus book #123`, category Books, condition USED, location Library, and price `80`. Leave Description blank and submit for review. | The missing description is rejected. The draft keeps the input and stays out of PENDING and the public marketplace. | T2.3 |
| 03.04 | Set Description to `Used calculus textbook. Intact pages. No notes. Meet at Library.` Try submitting with the title from `title-161.txt`, then the description from `description-5001.txt`. | Both over-limit values are rejected. Restore the original content and continue with other fields retained. | T2.3 |
| 03.05 | Try submitting with blank Price, `-0.01`, `abc`, `80.001`, and `1000000.01`. | Each is rejected. The two-decimal limit and range are validated. Restore `80`. | T2.3 |
| 03.06 | Set Second category to Books, matching the primary category, and submit. Then set it to Stationery. | A duplicate category is rejected. The distinct secondary category can be saved and found in later searches. | T2.3 (H) |
| 03.07 | Use **Preview as buyer** with no photos. | The incomplete draft previews with a placeholder. IDs, a zero lending duration, and empty optional labels are absent. | T2.3 (H), T1.4 |
| 03.07a | Keep other fields valid, leave photos empty, and submit for review with confirmation. | Submission requires at least one valid photo. A photo-free DRAFT can still be saved. | T2.3, UC-16 |
| 03.08 | Use **Add photos** to pick `photo-1.png` and `photo-2.jpg`. Open each with **Preview photo**. | Both formats work. The original filenames and cover marker are shown. Existing photos stay intact. | T2.3 (H) |
| 03.09 | Try `fake-image.png`, `size-over-5MiB.png`, `over-25MP.png`, and `wrong-extension.gif` separately. | Spoofed content, over 5 MiB, over 25 MP, and unsupported formats are rejected. Record if the picker blocks GIF. No invalid file is added. | T2.3 (H) |
| 03.10 | Add `size-exact-5MiB.png`, then remove it with **Remove selected photo**. | The boundary file can be added and removed. The first two photos are retained. | T2.3 (H) |
| 03.11 | Add `photo-3.png` through `photo-6.png` to reach six, then try `photo-7.png`. | Six photos are accepted. The seventh is rejected without removing any of the six. | T2.3 (H) |
| 03.12 | Select `photo-2.jpg`, click **Make cover**, and inspect all images through **Preview as buyer**. | Photo 2 becomes the cover. Each of the six images appears once, with one listing title. | T2.3 (H), T1.4 |
| 03.13 | Wait longer than one second for autosave. Close the editor and W-S, reopen with section 00's command, sign in as S1, and edit S01 from **My listings**. | The DRAFT retains text, both categories, price, photos, and cover after process restart. | T2.3 (H) |
| 03.14 | Keep the original item facts. Select short style, generate a suggestion, inspect it, and close it without applying. | Provider call 1. The output is concise and grounded in the facts. Closing it preserves the description and leaves submission to the seller. | T2.4 |
| 03.15 | Select medium style and generate. Add `Meet at Library.` in the suggestion and click **Apply to description**. | Provider call 2. The suggestion is editable. Apply confirms the change and returns to the unsubmitted form. | T2.4 |
| 03.16 | Select detailed style and generate. Inspect the longer suggestion and close without applying. | Provider call 3. The applied medium edit remains. Record invented facts as FAIL. | T2.4 |
| 03.17 | Restore the fixed Description from 03.04, price 80, and secondary category Stationery. Submit and cancel. | The latest DRAFT is retained. The administrator receives no submission notice and buyers cannot see it. | T2.3, T2.4 |
| 03.18 | Submit again and confirm. | One S01 becomes PENDING. S1 sees success feedback and A0 receives a review notification. | T2.3, T2.8, T3.6 |

If the AI service or quota blocks a call, mark it BLOCKED and restore the fixed description manually. Make at most one call per style, then continue other tasks.

## 04. Create listings for reuse across tasks

Keep the submitted S01 and create the rest from the table. Use condition USED, location Library, description `BB14 functional test item. Meet at Library.`, no secondary category, and one valid image (`photo-1.png`). After confirming each submission, return to **My listings** and create the next item.

| ID / full title | Seller | Type | Primary category | Price / maximum loan | Later checks |
|---|---|---|---|---|---|
| S01 `BB14-S01 Calculus book #123` | S1 | SELL | Books | HK$80 | Six photos, AI, main sale, counter, anonymous review, and frozen terms |
| S02 `BB14-S02 Zero-price notes` | S1 | SELL | Books | HK$0 | Zero-price sale, offer limit, decline, and live editing |
| S03 `BB14-S03 Desk lamp` | S1 | SELL | Electronics | HK$120 | Open offer, reapproval, targeted takedown notice, and stale report |
| S04 `BB14-S04 Storage box` | S1 | SELL | Household | HK$30 | Open offer, Admin bulk edit, and Seller bulk delete |
| S05 `BB14-S05 Sports bag` | S1 | SELL | Sports | HK$50 | Open offer, Admin bulk edit, and Seller bulk delete |
| R01 `BB14-R01 Reject one` | S1 | SELL | Other | HK$10 | Rejection reason and bulk rejection. Exclude from transactions. |
| R02 `BB14-R02 Reject two` | S1 | SELL | Other | HK$20 | Second bulk rejection target |
| X01 `BB14-X01 Other seller` | S2 | SELL | Furniture | HK$200 | Sixth offer, seller filters, Admin creation, and deletion |
| L01 `BB14-L01 Manual return` | S1 | LEND | Electronics | 7 Days + 0 Hours | Loan boundaries, counter, self-return, and negative review |
| L02 `BB14-L02 Offline return` | S1 | LEND | Electronics | 7 Days + 0 Hours | Five-borrow limit and catch-up after full shutdown |
| L03 `BB14-L03 Deleted lender` | S1 | LEND | Electronics | 7 Days + 0 Hours | Quota and preserving a loan after deleting the lender |
| L04 `BB14-L04 Quota four` | S1 | LEND | Electronics | 7 Days + 0 Hours | Quota and release |
| L05 `BB14-L05 Quota five` | S1 | LEND | Electronics | 7 Days + 0 Hours | Quota and release |
| L06 `BB14-L06 Automatic return` | S1 | LEND | Electronics | 30 Days + 0 Hours | Global limit, pending expiry, sixth borrow, five-second return, and milestones |
| G01 `BB14-G01 Free mug` | S1 | GIVEAWAY | Household | Leave price and duration blank | Competing claims, withdrawal, decline, completion, and neutral review |

| ID | Action / input | Expected result | Requirement |
|---|---|---|---|
| 04.01 | As S1, create S02–S05, R01, R02, and G01 using the common inputs above. | Each has one PENDING record. A sale can have a zero price. Giveaways have no price. | T2.3, T2.5 |
| 04.02 | While creating L01, try Days=0 and Hours=0, Hours=-1 and 24, Days=-1 and 1.5, then Days=0 and Hours=`0.0011111111` (about four seconds). Submit. | Zero, negative, malformed values and the four-second limit are rejected given the five-second minimum. The existing draft can be corrected. | T2.3, G3, TA clarification |
| 04.03 | Try 31 Days on L01. Then submit Days=0 and Hours=`0.0013888889` (about five seconds), confirm PENDING, and edit it to 7 Days + 0 Hours. Create L02–L06 as listed, using 30 Days for L06. | Days + Hours are supported. The test-mode maximum may be five seconds. The global limit accepts 30 days and rejects 31. All six become PENDING with the table's final limits. Use the seven-day L01 later for a five-second Buyer request. | T2.3, TA clarification |
| 04.04 | As A0, use **Add listing for seller**. Try submitting without a valid seller, then choose S2 and create X01. | An invalid seller blocks submission. X01 belongs to S2 and goes through normal PENDING review. | T3.7 |

## 05. Review S01 individually and keep the rest for bulk approval

| ID | Action / input | Expected result | Requirement |
|---|---|---|---|
| 05.01 | Search for `BB14-` in B1's Marketplace. | Unreviewed items are absent for B1. S1 can see all of their own PENDING items. | T1.3, T2.5 |
| 05.02 | In A0's **Review submissions**, search for S01 and open **View details**. Check all six photos and the entire description. | The title, seller username and full name, categories, type, meet-up location, submission date/status, images, and full description are visible. Buyer transaction buttons are absent. | T3.2 (including H) |
| 05.03 | Use **Approve selected** on S01, cancel, and refresh the Buyer view. Then repeat and confirm. | Cancel leaves S01 PENDING. Confirmation makes just S01 LIVE. B1 sees it and S1 receives an approval notice. | T3.2, T1.3, T2.8 |
| 05.04 | Select R01, use **Reject selected**, and attempt confirmation with a blank reason. | Empty and whitespace-only reasons are rejected. R01 remains PENDING. | T3.2 |
| 05.05 | Ctrl-select R01 and R02, reject with `BB14 rejection: revise content.`, cancel the final confirmation, then repeat and confirm. | Cancel leaves both unchanged. Confirmation rejects both, saves the reason, and sends S1 two notices with the reason. | T3.2 (H), T2.8 |
| 05.06 | In S1's **My listings**, check rejection reasons and the pending-first order. Click a column heading to sort, then reset. | All states and reasons are shown, sorting works, and the list does not repeat the seller's own identity in each row. | T2.5, Shared UI |

## 06. Browse, save, and chat using the newly approved S01

| ID | Action / input | Expected result | Requirement |
|---|---|---|---|
| 06.01 | As B1, inspect S01's card, **Quick preview**, and **Open details**. | The title, S1, Books, SELL, HK$80, USED, Library, posting time, LIVE state, cover photo 2, HKUST badge, and unrated status are correct. Details are complete. | T1.3, T1.4 |
| 06.02 | Record Views=`v` using S1's **View as buyer**. Open and close B1's **Quick preview** and check again as S1. Then have B1 open full details once and recheck Views. | Quick preview has no transaction, chat, or favourite actions. Full details open at the top. Only the successful Buyer full-detail open adds one view. | T1.3, View count requirement |
| 06.03 | Favourite S01 as B1. Open it from **My favourites**, remove it, refresh, and favourite it again. | Add and remove work immediately and refer to the same listing. | T1.6, T1.4 |
| 06.04 | Follow S1 from S01 details. Open it from the following feed, unfollow, refresh, then follow again. | Existing listings enter and leave the feed as appropriate. Keep S1 followed for the next notification check. | T1.6, T1.4 |
| 06.05 | Bookmark Stationery and Books as B1, browse the bookmarked categories, then remove the Books bookmark. | Stationery still finds S01 through its secondary category. The saved bookmark survives another login. | T1.6 (H), T2.3 (H) |
| 06.06 | Before making an offer, chat from S01 as B1 and send `BB14-PRIVATE-B1: meet at Library?`. | Private chat is available before an offer. Sending creates no transaction or formal request. | T1.5 (Chat), UC-06 |
| 06.07 | As S1, find B1/S01 in **Conversations**, refresh, and reply `BB14-REPLY: yes, Library.` | Both sides see the same thread. Own messages appear right and incoming messages left, with sender and Hong Kong time. ID and kind columns are absent. | T1.5, T2.6, Shared UI |
| 06.08 | As B2, open a separate S01 chat and search for `BB14-PRIVATE-B1`. As A0, check accessible entry points. | B2 cannot see B1's thread. Admin has no UI entry to read private chat. This case checks visibility through the UI. | G1, T1.5 |
| 06.09 | Reopen B1's S01 chat from details and Conversations. Search for `PRIVATE`, `REPLY`, a nonexistent string, and clear search. | Both entry points show the same retained thread. Search and empty results work, and clearing restores all messages. | T1.5 |
| 06.10 | Send a blank message, then `message-4001.txt`, then `message-4000.txt`. Scroll to `BB14-END`. | The first two fail and retain the draft. The 4,000-character message is readable and copyable through its end. | T1.5, NFR |
| 06.11 | Sign B1 out and back in. Search for the long message's end and the original PRIVATE text. | Both messages remain searchable after a new session. | T1.5, G5 |
| 06.12 | Set only Max HK$=`100` in Marketplace and use **Search / refresh**, then clear the price and search again. | HK$80 S01 appears and HK$120 S03 does not. LEND and GIVEAWAY are excluded from price matching and can reappear when the filter is cleared. | T1.3, UC-05 |
| 06.13 | As B1, search for S1's username in **Title** mode, then in **Seller** mode. As A0, compare **All displayed columns** and **Title** when searching `Books` in All listings. | Title matches titles only. Seller finds S1's listings. All displayed columns can match Books as a category. | T1.3, T3.7 (H) |
| 06.14 | In A0's pending submissions, select a category or type without listings, clear search, and refresh. | The option remains available and selected while the table shows no results. Switch to **All** to restore the list. | T3.2 (H) |

## 07. Bulk approve and filter after the Buyer follows the Seller

| ID | Action / input | Expected result | Requirement |
|---|---|---|---|
| 07.01 | In the pending queue, search by title `BB14-L`, seller `bb14_seller1`, and category Electronics. Filter by LEND and today's submission date. | The selected criteria restrict the pending results, including date, type, and seller. | T3.2 (H) |
| 07.02 | Clear all filters. Select all remaining BB14 PENDING rows and click **Approve selected**. Cancel, then repeat and confirm. | Cancel leaves the queue unchanged. Confirmation makes all selected rows LIVE, including X01. R01 and R02 remain REJECTED. | T3.2 (H) |
| 07.03 | Filter notifications for new followed-seller listings as B1 and B2. | B1 receives S1's first-publication notices. B2 does not follow S1, and S2's X01 is absent from B1's followed-seller notices. | T1.6, T1.9 |
| 07.04 | Search Marketplace as B1 for `BB14-S03`, `bb14_seller1`, and a nonexistent string. | Title and seller searches match correctly. An empty result is clear, and clearing search restores the list. | T1.3 (H) |
| 07.05 | Apply Stationery, LEND, USED, and Library filters individually, then try a combination. | Primary and secondary categories can be found. Individual and combined filters change the actual results. | T1.3 (H) |
| 07.06 | Set price min 30 and max 80, then try min 80 and max 30, min -1, and nonnumeric input. Clear the filters. | A valid range gives the correct results. Invalid values show errors without changing stored data. Genuine zero-price S02 appears after clearing. | T1.3 (H) |
| 07.07 | Compare SELL, LEND, and GIVEAWAY details and actions. Open examples from Marketplace, Favourites, and Following. | Actions correspond to **Make offer**, **Borrow request**, and **Claim giveaway**. Non-LEND detail has no zero maximum loan, and photos/title are not duplicated. | T1.4, T2.5 (H) |
| 07.08 | Temporarily sign into W-S as S2. Check **My listings**, **Incoming requests**, **Statistics**, and **Conversations**, then return to S1. | S2 sees X01 and their own data and previews. S1's private requests and conversations stay private. | T2.2, T2.5, T2.6, G1 |

## 08. Five open sale offers, counters, competition, and one completed sale

| ID | Action / input | Expected result | Requirement |
|---|---|---|---|
| 08.01 | As B1 on S01, try offer prices `-1`, `70.001`, and `abc`. Enter `70`, then cancel the final confirmation and close the proposal. In the S01 chat, submit 70 through **Formal offer / counter**. | Invalid and cancelled attempts create no request. Chat can send the valid formal offer. Confirmation identifies the item, seller, HK$70, Library, and the warning without internal IDs or blank dates. | T1.5, T2.6 |
| 08.02 | As B1, offer HK$10, HK$100, HK$25, and HK$40 on S02, S03, S04, and S05 respectively. | All five open sale offers appear in **My deals & requests**. | T1.5 (H), T1.7 |
| 08.03 | As B1, offer HK$150 on X01. | The sixth open offer is rejected. The five existing offers are unchanged and no B1 request is added to X01. | T1.5 (H) |
| 08.04 | As B2, offer HK$72 on S01. As B1, open **Recommendations**. | S01 ranks ahead of the other fixtures with fewer historical requests. The ranking uses overall popularity. | T1.3 (H) |
| 08.05 | As S1, search and filter by title, category, type, and status in **Incoming requests**. Inspect B1/S02 details and chat. Decline, cancel, then repeat and confirm. | The original price and participant details are visible. Only confirmation declines the request, notifies B1, and frees a slot. | T2.6, T1.9 |
| 08.06 | As B1, offer 150 on X01 again, then withdraw it and withdraw S04 and S05. | A freed slot allows the new offer. Withdrawal requires confirmation and cancel leaves it open. S01 and S03 remain open at the end. | T1.5, T1.7 |
| 08.07 | As S1, use **Counter selected request** on B1/S01. Try a negative price, then confirm 78. | Invalid input changes nothing. A valid counter sets COUNTERED, notifies B1, and adds a retained formal quote for 78 to chat. No deal is created. | T2.6, T1.5 |
| 08.08 | As S1, use **Accept original request** on the COUNTERED request and confirm. | The seller cannot accept their own counter. There is no deal and the listing stays LIVE. | T2.6, UC-18 |
| 08.09 | As B1, open the final confirmation to accept the 78 counter and leave it open. As S1, use **Formal offer / counter** in the S01/B1 conversation to counter at 75. Return to B1 and confirm the stale 78 dialog. | The Seller can send a formal counter from chat. Stale acceptance is rejected with no sale at 78. Refresh shows 75. | T1.5, T2.6, G4 |
| 08.10 | As B1, refresh, accept 75, and confirm. | One BOUGHT/ACTIVE deal exists, S01 is SOLD, B2's competing request is CANCELLED, and the relevant parties receive notices. | T1.5, T1.7, T2.6 |
| 08.11 | As B2 from stale details, try another offer or acceptance. As S1, try accepting or declining the already accepted request. | The stale operations are rejected. No duplicate deal is created and the listing stays SOLD. | T1.5, T2.6, G4 |
| 08.12 | Try editing or deleting SOLD S01 as S1. As B1, check its unavailable indicator and reopen the listing and chat from **My deals**. | The seller cannot change or delete the occupied listing. B1 can read history and the 70, 78, and 75 quotes but cannot start a new transaction. | T2.5, T1.3, T1.7 |
| 08.13 | As B1, try **Rate seller** on the uncompleted S01 deal. | A review cannot be saved before completion. Return to Accepted deals. | T1.11 |
| 08.14 | As B1, choose **Complete / self-return** for S01, cancel, then confirm receipt. Close the rating window for section 11. | Cancel changes nothing. Confirmation sets COMPLETED, notifies the seller, adds a history record, and leaves the review available later. | T1.7, T1.10, T2.8 |
| 08.15 | As S1, edit LIVE S03's description by adding `BB14 edited.` and save. | It becomes PENDING and unavailable for new transactions. The original B1 request is cancelled and cannot be completed from a stale view. | T2.5, G4 |
| 08.16 | As A0, approve S03 again. As B1, offer 100 again and check following notices. | The listing is public again without another first-publication notice. The valid offer remains open for the takedown in section 13. | T2.5, T3.2, T1.6, T1.9 |

## 09. Competing claims, releases, and completion using G01

| ID | Action / input | Expected result | Requirement |
|---|---|---|---|
| 09.01 | Open **Claim giveaway** confirmations for LIVE G01 as B1 and B2. Have both testers confirm together if possible. With one tester, confirm B1 and immediately confirm B2. | Only one claim succeeds. G01 becomes RESERVED immediately and the second confirmation leaves no valid competing claim. | T1.5, G4  concurrency |
| 09.02 | Have the winner (planned as B1) withdraw before the seller accepts. | The reservation is released, G01 returns to LIVE, and no deal exists. | T1.5, T2.6 |
| 09.03 | As B2, claim again. As S1, try to counter the claim. | Giveaway claims cannot be countered. The rejected attempt leaves the request unchanged. | T2.6 |
| 09.04 | As S1, decline B2's claim and confirm. | The claim is declined, G01 returns to LIVE, and B2 is notified. | T2.6, T1.9 |
| 09.05 | Repeat the race with B2 planned to win. As S1, choose **Accept original request**. | A single RECEIVED/ACTIVE deal exists. G01 is GIVEN and another claim cannot succeed. | T1.5, T2.6 |
| 09.06 | As B2, try withdrawing the accepted claim. As S1, try declining it. | Neither attempt changes the deal or returns G01 to LIVE. | T1.7, T2.6, G4 |
| 09.07 | As B2, confirm receipt with **Complete / self-return**. Close the rating window for section 11. | The deal is RECEIVED/COMPLETED and appears in B2's history. The seller receives a completion notice. | T1.7, T1.10, T2.8 |

If the other tester wins, release the reservation with 09.02 and let the intended buyer succeed. Reuse G01. Sequential confirmation checks stale availability. Record whether the test used actual simultaneous confirmation.

## 10. Borrowing boundaries, quota, returns, and offline catch-up

### 10A. Date and duration boundaries before starting timed deals

| ID | Action / input | Expected result | Requirement |
|---|---|---|---|
| 10.01 | As B1, open **Borrow request** for L01 and inspect the hint. Set Start to another future time. | The form shows a five-second minimum and this item's seven-day maximum, all four duration fields, and a read-only end. Latest end moves with Start to Start + 7 days. | T1.5 (H), T2.3 |
| 10.25 | Before submitting, enter Days=1, Hours=2, Minutes=3, and Seconds=4. Check End, then move Start forward ten minutes. Try Hours=24, Minutes=60, Seconds=60, Days=-1, Days=1.5, and Seconds=abc, then cancel. | Duration is exactly 93,784 seconds (1 day 2 hours 3 minutes 4 seconds). Moving Start moves End by ten minutes. End is read-only. Invalid units are blocked or rejected on confirmation, and no request is created. Run this case here even though its ID was added later. | T1.5, T2.6, NFR |
| 10.02 | Reopen the form. Set Seconds=5 and try `2026-02-30 12:00:00`, a malformed Start, and `24:00:00` separately using **Confirm proposal**. | Invalid dates and times are rejected without rollover or a new request. Invalid Start does not show a misleading valid End. | T1.5 |
| 10.03 | Try a correctly formatted but past Start with Seconds=5. Then try a future Start with all duration units zero, and a negative duration. | All fail. Existing data stays intact, and End cannot be manually set at or before Start. | T1.5 |
| 10.04 | Set Start to N + 5 minutes. Try Seconds=4, then Days=7 plus Seconds=1, leaving other units zero. | Both values are rejected, one below the minimum and one above L01's seven-day limit. | T1.5 (H) |
| 10.05 | For L01, set Days/Hours/Minutes to zero and Seconds=5. Verify End = Start + 5 seconds. Cancel final confirmation, then repeat and confirm. Try opening a second request for the same item. | Cancel saves nothing, and a five-second request retains its displayed terms. A duplicate open request is rejected. Withdraw the valid request for reuse. | T1.5, G3/G4 |
| 10.06 | On L06, try Days=30 and Seconds=1 (other units zero), then change Seconds to 0. | More than 30 days is rejected. Exactly 30 days can be submitted and then withdrawn. | T1.5 (H) |
| 10.07 | Launch a window with `-Dmarketplace.testMode=false` on the same DB using the command below. Sign in as B1 and try L01 durations of five seconds, 1 hour 59 minutes 59 seconds, and 2 hours. | Five seconds and 7,199 seconds fail. Exactly 7,200 seconds can become PENDING. Withdraw it and close the normal-mode window. Seller limits in normal mode must cover 7,200 seconds. Existing test data is retained. Use test mode for all other cases. | T1.5 (H), G3 |
| 10.08 | As B1, submit a PENDING L06 proposal with Start=N+30 seconds and Minutes=1. While waiting, have A0 inspect existing sale and giveaway deals. As S1, try accepting at Start+5 seconds, before End. | The past Start prevents acceptance and no deal is created. The request stays PENDING until End. Withdraw immediately as B1 for reuse. If End has already passed, note the timing error and repeat. | T1.5, T2.6, G3 |

Normal-mode launch:

```powershell
.\mvnw.cmd '-Dmarketplace.db=data/blackbox-20261114.db' '-Dmarketplace.testMode=false' javafx:run
```

### 10A continued. Auto-reject unaccepted proposals using L06

Run 10.21–10.24 here, before section 10B. The later-numbered IDs preserve the existing references to 10.09–10.20. Use the same LIVE L06 and a fresh `N` each time. Leave every proposal unaccepted, so the checks add no active or completed deals. Use waiting time to organize the screenshots already captured.

| ID | Action / input | Expected result | Requirement |
|---|---|---|---|
| 10.21 | As B1, propose L06 with Start=N+30 seconds and Seconds=5, other units zero. Keep it PENDING and leave A0 or another UI running. At End+5 seconds refresh B1 and S1, reopen the original chat, find the proposal, and refresh repeatedly. | The request is REJECTED and each party sees one readable expiry reason and notice. Request and proposal history remain. L06 stays LIVE, no deal exists, stale Accept/Counter/Withdraw cannot revive it, and refresh does not duplicate notices. | T1.5, T1.7, T1.9, T2.6, T2.8, G4/G5 |
| 10.22 | As B1, propose L06 with Start=N+5 minutes and Minutes=5. As S1, immediately counter with the current N+30 seconds and Seconds=5. Leave it unaccepted. At the latest counter End+5 seconds, refresh both sides and inspect both date versions and notices. | COUNTERED becomes REJECTED at the latest end, before the original later end. Both proposal versions remain searchable, each party receives one expiry notice, and no deal is created. | T1.5, T1.9, T2.6, T2.8, G4/G5 |
| 10.23 | As B1, propose L06 with Start=N+30 seconds and Seconds=5. Before that start, as S1 counter with the current N+2 minutes and Minutes=1. Refresh after the original End+5 seconds and before the new Start. Finally withdraw or decline the counter as B1. | The old end does not reject the current COUNTERED proposal. The latest dates are shown and the old snapshot remains. The listing can be reused after withdrawal. If you miss the new start, check only the latest-end rule and do not count late acceptance as success. | T1.5, T2.6, G4 |
| 10.24 | As B1, submit L06 with Start=N+30 seconds and Seconds=5. Leave it unaccepted. Ensure no standalone worker is running and immediately close all UIs connected to the test DB. At End+10 seconds, use section 00 to reopen all four windows. Refresh or restart again. | Startup moves the old PENDING request to REJECTED. Each party receives one expiry notice, dates and history persist, the listing stays LIVE, and no deal exists. Restarting and refreshing do not repeat the operation. L06 can be reused before section 18. | T1.5, T1.9, T2.6, T2.8, Persistence, G4/G5 |

These cases exercise expiry for unaccepted LEND proposals. In 10C, accepted loans become RETURNED instead. This LEND rule leaves SELL, GIVEAWAY, and completed, withdrawn, or rejected requests alone. If End passes before all windows close in 10.24, repeat it to distinguish offline catch-up from online expiry.

### 10B. Create a sixth pending request before filling the five active slots

Use a fresh `N` each time and switch to S1 promptly to accept. L01 uses a 45-minute duration to leave time for quota checks. L02–L05 can be returned before two hours pass.

| ID | Action / input | Expected result | Requirement |
|---|---|---|---|
| 10.09 | As B1, propose L01 with Start=N+3 minutes and Minutes=45. As S1, check that the counter form prefills the original start and 0/0/45/0 duration. Try Days=8 and a negative duration, then counter with current N+2 minutes and Minutes=45. As B1, accept the latest counter. | Invalid durations are rejected. The counter's end is Start+45 minutes and read-only. The BORROWED/ACTIVE deal reserves the listing before Start and changes it to LENT after Start. Acceptance retains the confirmed start/end. | T1.5, T2.6 |
| 10.10 | As B1, propose L06 with Start=N+20 minutes and Hours=2, leaving it PENDING. | Only one borrow is ACTIVE. PENDING does not use an active slot. | T1.5 (H) |
| 10.11 | Make L02, L03, L04, and L05 proposals in order with a fresh Start=N+2 minutes and Hours=2. As S1 accept each promptly. In A0's **All deals**, filter Type=BORROWED and Status=ACTIVE. | Exactly five ACTIVE deals appear for the correct listings. A listing can remain RESERVED before its start. | T1.5 (H), T2.6, T3.5 |
| 10.12 | As S1, try to accept the L06 request from 10.10. | Final quota validation rejects the sixth ACTIVE deal. | T1.5 (H), T2.6 |
| 10.13 | As B1, withdraw the L06 pending request and submit a new otherwise valid request for L06. | With five active borrows, submission itself is rejected. | T1.5 (H) |
| 10.14 | After L01 starts, use **My deals → Listing/Chat** to check its due date. Cancel **Complete / self-return**, repeat and confirm, and close the rating window. | The listing is LENT once started. Cancel preserves it, then confirmation records RETURNED, makes L01 LIVE, adds history, frees a slot, and preserves eligibility for the later negative review. | T1.7, T1.10, T2.5, T2.8 |

If L01 has not started by 10.14, do the sale/giveaway history part of 12.01 or the notification checks of section 14 before returning to it.

### 10C. Return while the Buyer is offline and catch up after all processes close

| ID | Action / input | Expected result | Requirement |
|---|---|---|---|
| 10.15 | After freeing a slot, have B1 request L06 with Start=N+60 seconds and Seconds=5. Verify End and accept immediately as S1. Sign B1 out and leave A0 and S1 open. | The five-second request is valid with a longer seller maximum. Acceptance stores the proposed dates. | T1.5, T2.6 |
| 10.16 | Sign B1 back in about 5–10 seconds after End. While waiting, check A0's sale/giveaway history, filters, and export. | One due reminder and automatic RETURNED appear despite the Buyer being offline. L06 is LIVE and the original agreed dates and return record are preserved. | T1.7 (H), T1.9, T2.8 |
| 10.17 | Once L02 starts, self-return its long loan. Request L02 again with Start=N+60 seconds and Seconds=5. Have S1 accept immediately. | It can be reborrowed after return. The new deal and old history remain separate. | T1.7, T1.10 |
| 10.18 | Ensure no standalone worker is running. Close every UI using the test DB. Wait until ten seconds after End, reviewing previously exported files while waiting. | This sets up restart catch-up with all processes stopped. | G5 |
| 10.19 | Reopen all four windows on the same DB using section 00. Check L02, its reminder, and original dates. Restart or refresh again. | L02 is RETURNED after catch-up. Dates and data survive restart without duplicate reminders or deals. | T1.7, T1.9, T2.8, G4/G5 |
| 10.20 | Once L03, L04, and L05 start, self-return them in order as B1. Close the rating forms. | All three return to LIVE and release slots for later tests, before their original two-hour ends. | T1.7, T2.5 |

**Overdue highlighting (T3.5 H).** After 10.16, clear A0's old ACTIVE filter in **All deals** and set `Type=BORROWED`, `Status=RETURNED`, and `Overdue=OVERDUE`. L06 should appear in red with **Seller receipt confirmed** showing **Awaiting seller**, while the listing is already LIVE. As S1, use **Incoming requests & deals → Accepted deals**, select the L06 deal, and click **Confirm item received**. Cancel once, then confirm. Refresh as A0 and check that the deal leaves the overdue filter. Clear the filter and verify that the deal is still RETURNED with its original due/completion times and now has a seller confirmation time. Repeat with L02 after 10.19 to check receipt status after offline catch-up.

Appendix A covers keeping an independent worker running with all UIs closed. Reuse L06 for that optional check.

## 11. Three completed deals, reviews, and the remaining AI calls

Leave all reviews visible until after testing sentiment and the average rating.

| ID | Action / input | Expected result | Requirement |
|---|---|---|---|
| 11.01 | As B1, open **Rate seller** for S01. Check that Stars only permits 1–5. Choose 5, try a blank review, then submit `Seller arrived on time. The book matched the description. Very helpful.` anonymously. | Out-of-range stars cannot be chosen and blank text is rejected. One anonymous 5-star review is saved and S1 is notified. | T1.11, T2.8 |
| 11.02 | As B1, try reviewing S01 again. Check whether B2 can review S01 using a deal for a different item. | One review is allowed per deal. B2 has no completed S01 deal to review. Check through the UI. | T1.11, G1 |
| 11.03 | As B2, leave a non-anonymous 3-star review for G01 with `Collected the mug at Library. It is a white mug.` | The neutral review is saved and S1 sees B2's username. | T1.11 |
| 11.04 | As B1, leave a non-anonymous 1-star review for L01 with `The seller was late and the item did not work. I had a bad experience.` | The third review is saved and sorts first by recency. S1's average is (5+3+1)/3 = 3.00. | T1.11, T2.10 |
| 11.05 | As B2, open **Seller reviews** from S1's listing. Click **Mark helpful** on S01's anonymous 5-star review and check B2's own G01 review. | The helpful count increases once and the action becomes disabled as **Marked helpful**. A user cannot vote on their own review. | T1.11 (H) |
| 11.06 | Switch **Sort reviews by** between **Most recent** and **Most helpful**. As S1 and B2, inspect S01's author. As A0, use **Read full review** to check Buyer, Seller, and deal context. | Recent puts newer reviews first. Helpful puts the voted 5-star review first. Ordinary roles see Anonymous, and A0 can trace B1 and the transaction. | T1.11 (H), T3.8, UC-26 |
| 11.07 | As B1, inspect S1's other LIVE cards, details, and **Seller reviews**. | The 3.00 average, three public reviews, and Verified badge are consistent across views. | T1.3, T1.4, T1.11 |
| 11.08 | As S1, choose a reply template on the anonymous 5-star review. Edit it to `Thank you! See you at Library again.` and send. Check notices as B1. | The template is editable and the reply is public. The notification goes to the actual reviewer B1. | T2.10, T1.9 |
| 11.09 | As S1, run **Analyze selected review with AI** once each for the 5-star positive, 3-star neutral, and 1-star negative examples. | Provider calls 4, 5, and 6 return semantically appropriate positive, neutral, and negative labels. Saved labels survive reopening. A failed call retains the previous label and does not automatically retry. | T2.10 (H) |
| 11.10 | Open S1's feedback analytics, check rating and sentiment charts, leave, and reopen. | Each of the three ratings appears once. If classification succeeded, each sentiment appears once. A missing service is BLOCKED and Unavailable is not counted as a classified result. | T2.10 (H) |
| 11.11 | As S1, use **Flag review** on the 1-star review. Try a blank reason, then `BB14 moderation test: inspect review.`. As A0, use **Inspect target** in Reports. | A blank reason is rejected. A valid report becomes PENDING, A0 can inspect the complete review, reply, and author, and the review remains visible until moderated. | T2.10, T3.6, UC-25 |
| 11.12 | As A0, use **Uphold & remove / hide target**. Try a blank resolution, then confirm `BB14 upheld review report.`. Attempt to process the same report again. | The blank resolution is rejected. The 1-star review is hidden once. S1 cannot hide it directly. The public average becomes 4.00 and Admin history remains available. | T3.8, T2.10, UC-25 |
| 11.13 | Leave B1's **Seller reviews** open. In A0's **Seller ratings**, search the Buyer column for `bb14_buyer1`, clear search, filter by Seller, Score=3, and date, then reselect B2's G01 3-star review. Try **Hide selected review** with a blank reason, then `BB14 direct moderation test.`. Verify the item, participants, stars, and text before confirming. | A blank reason hides nothing. Only the selected 3-star review becomes Hidden=Yes. After refresh or switching windows, B1 and S1 see only the 5-star public review and a 5.00 average. Admin can inspect hidden history. | T3.8, T1.11, UC-26 |

Limit the total to six provider calls. Keep the response or a screenshot and record FAIL if the output invents facts or assigns the wrong sentiment.

## 12. History, statistics, exports, and badges

| ID | Action / input | Expected result | Requirement |
|---|---|---|---|
| 12.01 | As B1 and B2, open **My deals & requests** and **Deal history & insights**. | Each sees their own deals. History is limited to COMPLETED or RETURNED. Bought, Borrowed, and Received appear across the two buyers. | T1.7, T1.10, G1 |
| 12.02 | As B1, search or filter by title, category, seller, status, and type. Try From=Today and To=Today, tomorrow, and From-only and To-only ranges. | Combined filters, empty results, inclusive whole-day matching, and one-sided date ranges work. Clearing restores the list. | T1.7 (H), T1.10 |
| 12.03 | Reopen S01's listing and chat from history and inspect returned L01. | Details and conversations remain readable for completed and returned deals. A new transaction on SOLD S01 is unavailable. | T1.7, T1.10 |
| 12.04 | With B1's filters clear, **Export current results** to CSV and PDF using `BB14-history-all` in the filenames. Cancel one native save dialog. | Cancelling creates no file. Both successful exports open and match row counts, user, type, dates, and results. Internal IDs, `null - null`, and empty search fragments are absent. | T1.10 (H) |
| 12.05 | Filter B1's view to L01 and export CSV/PDF as `BB14-history-filtered`. | The files contain only matching records for this Buyer and item, and headings reflect the actual filters. | T1.10 (H) |
| 12.06 | If the OS picker permits it, try an unwritable location or a folder that no longer exists. Then save to a valid path. | Export gives a readable error, the app continues, and the earlier successful file remains intact. Record if the picker blocks the invalid destination. | T1.10, Error handling |
| 12.07 | Open **Insights for current filters**, first with all data and then with one category. | Month and category charts reflect the filtered counts. The first completed deal earns a milestone badge. | T1.10 (H) |
| 12.08 | In S1 Statistics, choose a From/To range covering the run, then Weekly and Monthly using **Apply & save dashboard**. Record total Views=`V`, have B1 open L04 full details, and recheck. | Views becomes V+1. Requests and completed counts match the run. The rating average uses public reviews only. Compare graphs to their named metrics. | T2.9 (H) |
| 12.09 | Deselect one metric on the same page and apply/save. Reopen the page and sign out and back in as S1. Try reversed dates or a missing required date. | The metric choice persists in the charts and table. Invalid dates show a hint and preserve the previous data. | T2.9 (H) |
| 12.10 | Export PDF and XLSX for a specific From/To range and Weekly interval, then export again for a range excluding today. | Columns, interval, and actual date range agree. Empty periods show no data, zero, or N/A as appropriate. | T2.9 (H) |
| 12.11 | In A0's **All deals**, check title, buyer, seller, type, COMPLETED/RETURNED, dates, and Overdue. Export CSV/XLSX. ACTIVE was exercised with data in 10.11. | Admin can see all three types across both buyers. Dates match the relevant deals. The files reflect the current filters and the spreadsheet opens. | T3.5 (H) |
| 12.12 | Open CSV, XLSX, and PDF. Compare at least one title, price, date, and Chinese or long-text value across outputs where available. | Text renders correctly and the PDF wraps within the margins. Application-exported PDFs use image pages. Record a glyph error as a failure or environment issue. | T1.10, T2.9, T3.5, NFR |

### Optional. Check the ten- and 25-deal badges with existing fixtures

Read B1's completed count `C`. Reuse LIVE L06. For each round, use a fresh Start=N+30 seconds, Seconds=5, and zero for the other units. Have S1 accept promptly and wait for automatic return before making another request. Run `max(0,10−C)` times to reach ten, then check that badge. Repeat the calculation for 25. Use the waiting time for sections 14 and 16. The thresholds are 1, 10, and 25. Case 12.07 shows that the milestone feature exists. Mark any unexecuted threshold accordingly.

## 13. Administrator listing management, retained terms, targeted notices, and reports

Run checks that leave listings intact before taking them down. Save S04 and S05 for seller bulk deletion in section 15.

| ID | Action / input | Expected result | Requirement |
|---|---|---|---|
| 13.01 | In A0's **All listings**, filter by S1/S2, category, and SOLD/LIVE/REJECTED. Clear filters and find S01. | Filters locate manageable listings in multiple states beyond PENDING. | T3.7 (H) |
| 13.02 | As Admin, edit SOLD S01 to price 99 and add `BB14 admin edit.` to the description. Save, then inspect B1's deal and chat. | The listing changes. The agreed price stays 75 and the historical 70/78/75 messages remain. Frozen seller, type, and deal terms cannot change. | T3.7, G4 |
| 13.03 | Select S04 and S05 and use **Bulk change location** to set `Atrium`. Cancel, then confirm. Inspect **Version history → View selected changes**. | Cancel leaves both unchanged. Confirmation updates both locations. History shows Date, Changed by, and Changes. The copyable Before/After view gives actor and time without raw JSON or Base64. Keep the versions for inspection. | T3.7 (H) |
| 13.04 | From My deals, B1 opens SOLD S01 and B2 opens GIVEN G01. Try a blank **Report listing** reason, then `BB14 completed-item issue.` for each. | Blank reasons fail. Public SOLD/GIVEN items remain reportable, and each valid report is PENDING. Reporting does not remove a listing or impose an extra deadline. | T1.4, UC-14 |
| 13.05 | As A0, use **Inspect target** on both reports. Cancel **Dismiss report**, then confirm `BB14 dismissed after inspection.`. | The report survives cancel. Confirmation records the resolution, leaves the item SOLD or GIVEN, and notifies the correct reporter. | T3.6, UC-25 |
| 13.06 | As B1, favourite S03 and keep the open offer. As B2, chat on S03 without making an offer. Record each buyer's S03 takedown-notice count. | The setup distinguishes an active offer from chat-only access. Compare listing-specific notices instead of the total unread count. | T1.9 |
| 13.07 | As B1, submit and confirm `BB14 report before takedown` for LIVE S03. Prepare a second `BB14 stale target` report and leave its final dialog open. In A0's **All listings**, try a blank **Take down** reason, then confirm `BB14-S03 takedown test.`. | S03 is REMOVED. S1 receives the reason, B1 receives the relevant open-offer notice, and B2 receives no takedown notice. The open request is cancelled. Retain the first report for 13.13. | T3.7, T1.9, T2.8 |
| 13.08 | As B1, confirm the stale report, then refresh favourites and details and try reporting or offering again. | The stale submission is refused. The refreshed view disables reporting and transactions. Favourite history is readable and can be unfavourited. | T1.4, T1.6, G1, UC-14 A2 |
| 13.09 | As S1 inspect REMOVED S03, then check Buyer history/chat and revisit the record as A0. | Historical and administrative records remain accessible. | T2.5, T3.7, G5 |
| 13.10 | As B1, report public X01 with `BB14 listing report test.`. As A0 inspect the target, choose Uphold, enter `BB14 upheld listing report.`, and cancel the final confirmation. | Reporting does not remove X01. A0 sees listing, seller, and content. Cancelling leaves report PENDING and X01 LIVE. | T1.4, T3.6, UC-25 |
| 13.11 | Uphold the same X01 report, confirm, try resolving again, and inspect the target. | The report is REVIEWED, X01 is removed, B1 gets the result, and S2 receives the removal reason. Duplicate resolution is blocked and history remains. | T3.7, T3.6, UC-25 |
| 13.12 | As A0, use **Delete selected** on REMOVED X01, cancel, then confirm. Sign S2 back in and check listings and notices. | Cancel leaves the listing as is. Confirmation soft-deletes it and blocks new transactions. Older versions, requests, and conversations remain traceable. | T3.7 (H), T3.3 history retention |
| 13.13 | In A0's **Reports**, find `BB14 report before takedown` from 13.07. Inspect the target and check the removal reason, then use **Record as reviewed** with `Already taken down; no further action.`. | Before handling, the report is PENDING and target REMOVED. The uphold/remove action is disabled. Confirmation records REVIEWED and preserves the original reason and version without another takedown notice. | T3.7, UC-25 A3 |

## 14. Notifications and shared UI across the three roles

Repeat this section as B1, S1, and A0. Use B2 for recipient isolation. Reuse the existing offer, counter, decline, completion, chat, borrow reminder, following, approval, rejection, report, and account-update notifications.

| ID | Action / input | Expected result | Requirement |
|---|---|---|---|
| 14.01 | Open **Notification board** for each role. Check category, timestamp, message, and badge. Open details with **Read / view**. | The list has readable messages and omits the Context and internal reference fields. Details show the context. Urgent and Read display Yes/No. The real `#123` in the item title remains. | T1.9, T2.8, T3.6 |
| 14.02 | Compare an urgent reminder or S03 removal notice against ordinary notices. Filter by category, urgency, date, and search. Turn on **Show archived** and select a category without records. | Urgent notices are prioritised and highlighted. Filters work. Applicable categories and Yes/No remain selectable even when the result is empty. | T1.9 (H), T2.8 (H), T3.6 (H) |
| 14.03 | Record unread badge `U`, use **Read / view** on one unread notice, then mark that same notice read. | Unread count decreases by one once, without changing another role's count. Allow a few seconds for polling. | T1.9, T2.8, T3.6 |
| 14.04 | Archive a notice, find it by enabling **Show archived**, and restore it. | Category, content, and time are preserved. It returns to the main list without a duplicate. | T1.9, T2.8, T3.6 |
| 14.05 | Delete a nonessential notice, first cancelling and then confirming, and sign in again. | Cancel retains it. Confirmation removes it from both active and archived views. Keep any evidence still needed for screenshots. | T1.9, T2.8, T3.6 |
| 14.06 | As B2, search notices for B1's private chat token and loan reminder. As A0, inspect system notifications of the three main types. | B2 does not see B1's notices. A0 can see listing submissions, reports, and account updates. | G1, T3.6 |
| 14.07 | In each role, switch through several pages and open and close a separate window such as **Create listing**. | Exactly one current page is highlighted. A temporary window preserves the backing page selection. Shared chat, notice, and profile controls are consistent. | NFR |
| 14.08 | Scroll a long chat or prompt to `BB14-END`, select and copy it, resize the window, and cancel a confirmation. | The full text is reachable. Cancel retains data. The date picker shows English months and weekdays. | NFR, T1.5 |
| 14.09 | On the notification board, select a row and Shift-select another several rows away. Move focus away or clear the selection. | The range is selected, and every message stays readable after deselection without clicking each row. | NFR, T1.9, T2.8, T3.6 |

## 15. Bulk delete with both eligible and occupied listings

| ID | Action / input | Expected result | Requirement |
|---|---|---|---|
| 15.01 | As S1, select S04, S05, and SOLD S01 in **My listings**. Click **Delete selected**, enter `BB14 seller bulk delete.`, and cancel final confirmation. | All three listings are unchanged. Cancelling commits nothing. | T2.5 (H), G4 |
| 15.02 | Confirm deletion with the same selection. | Eligible S04 and S05 are deleted. Occupied S01 is retained and is clearly reported as skipped with a reason. | T2.5 (H) |
| 15.03 | As S1, inspect REJECTED R01/R02 and REMOVED S03 using **View details**, then **View as buyer**. | Details show actual states, reasons, and history. The buyer preview is labelled separately and does not approve or publish a rejected listing. | T2.5 (H) |
| 15.04 | As S2, search **My listings** for S01 and S04 and check the management controls for S1 listings. | No editable S1 listing appears. The UI exposes no cross-owner management action. The limits of UI verification are described in section 19. | T2.5, G1 |
| 15.05 | After 15.03, as A0 select R01 and R02 in **All listings**. Cancel **Delete selected**, then repeat and confirm `BB14 admin bulk cleanup.`. | Cancel leaves both unchanged. Confirming soft-deletes both, and Admin history remains traceable. No extra test listings are needed. | T3.7 (H) |

## 16. Profiles, password boundaries, reauthentication, and session revocation

After this section B1, S1, and A1 use **`CampusNext!2026`**. B2 uses the 128-character fixture. Keep A0's original credential for subsequent administration.

| ID | Action / input | Expected result | Requirement |
|---|---|---|---|
| 16.01 | In B1's **Manage profile**, enter name `BB14 Buyer One Updated` and Residence `Hall I`. Try saving with a blank and an incorrect current password. Separately try a blank name. | All invalid attempts are rejected without a partial write. Reopen the profile to check persisted values. | T1.8 (H) |
| 16.02 | As B1, select `photo-1.png` as avatar and try the fake image and over-5-MiB file. Save with the correct current password, sign in again, then remove the picture and save. | A valid avatar can be saved and removed. Invalid images do not clear existing data. Saving verifies the current password. | T1.8 (optional H) |
| 16.03 | As S1, enter name `BB14 Seller One Updated`, bio `BB14 updated seller bio.`, and locations `Library, Atrium`. Try an incorrect current password before saving correctly. Try a valid and an invalid avatar. | The Seller form has no Residence field. Seller details and the valid image persist, and buyers see the new name/bio. Other accounts stay intact. | T2.7 (H), UC-02 |
| 16.04 | Temporarily sign into W-B2 as B1 for a second session. In W-B1, try a weak new password and mismatched confirmation, then save `CampusNext!2026` with a valid current password. | The meter updates as the password is typed. Invalid attempts leave it unchanged. A valid change returns the originating window to login. | T1.8 (H) |
| 16.05 | In the second B1 window, refresh or open a protected page. Try signing in with the old and new passwords. Then sign W-B2 back into B2. | The other session is revoked. The old password fails and the new one works. | T1.8 (H), G1 |
| 16.06 | Open two S1 sessions. Use the valid current password to change it to `CampusNext!2026`. Check both sessions and credentials, then close the extra window. | Both sessions are revoked, the old password fails, and listings and history remain. | T2.7 (H) |
| 16.07 | Sign into A1 in W-A and temporarily in W-B2. In **Manage profile**, set name `BB14 Admin Updated` and try `photo-2.jpg` and the fake image. Try a wrong current password, weak new password, and mismatched confirmation. Then change successfully to `CampusNext!2026`. Restore W-A to A0 and W-B2 to B2. | Admin has no Residence, Bio, or meet-up fields. A valid avatar persists and an invalid one cannot replace it. A valid password change revokes both sessions. Old credentials fail and new ones work. | T3.4 (H), UC-02 |
| 16.08 | As B2, change to `Aa1!xxxxxxxx` (12 characters) with the correct current password and sign in again. Then change to the contents of `password-128.txt`. | Both the 12- and 128-character boundaries can be saved, replacing the old passwords. | T1.8, Password rules |
| 16.09 | As B2, try `password-129.txt` with the valid 128-character current password. After rejection, sign in again. | The 129-character value is rejected without a partial change. The 128-character value stays valid for later cases. | T1.8 |

## 17. AI failure paths without real provider calls

Leave the working `config.properties` and credentials private and intact. Use two new PowerShell processes for the environment overrides, each with the existing test DB. S1's password at this point is `CampusNext!2026`.

```powershell
# Scenario A: A blank model is rejected during configuration validation.
$env:LLM_MODEL = ' '
.\mvnw.cmd '-Dmarketplace.db=data/blackbox-20261114.db' '-Dmarketplace.testMode=true' javafx:run
```

```powershell
# Scenario B: An unsupported plain HTTP endpoint is rejected before a request.
$env:LLM_BASE_URL = 'http://127.0.0.1:9/v1'
.\mvnw.cmd '-Dmarketplace.db=data/blackbox-20261114.db' '-Dmarketplace.testMode=true' javafx:run
```

| ID | Action / input | Expected result | Requirement |
|---|---|---|---|
| 17.01 | In scenario A, sign in as S1, create `BB14-D01 AI failure draft` with `BB14 keep this draft.`, and try generating. Save and close the editor, then try analyzing a review. Close the scenario A window. | Both entry points report missing configuration clearly. The draft and existing label survive, and no paid request is sent. Keep D01 for scenario B. | T2.4, T2.10 |
| 17.02 | In scenario B, reopen D01 with **My listings → Edit selected** and try generating. Add `Edited manually.`, wait for autosave, then close and reopen. | The unsupported address is rejected before connecting. No credential or JSON path is exposed. The manual edit can be retained and there is no need to create another draft. | T2.4, Error handling |
| 17.03 | Close both test app windows and their PowerShell processes. Check that the original W-S process remains in its original environment. | The overrides are process-local. No additional real call is needed to verify recovery. | T2.4, T2.10 |

Scenario B isolates endpoint validation only when the other settings are valid. If the model or key is also missing, record the earlier configuration rejection. The manual routine leaves real HTTP 429, timeout, and malformed provider responses to the supplementary evidence in section 19.

## 18. Deactivation, restoration, and deletion with an active loan

Save screenshots, exports, and the three sentiment results first. Keep the only A0 account active.

| ID | Action / input | Expected result | Requirement |
|---|---|---|---|
| 18.01 | As A0, select B2 and S2 and bulk-deactivate. Cancel once, then confirm. Try refresh and sign-in in their original windows. | Cancel leaves them active. Confirmation revokes both selected accounts' sessions and blocks login. Other accounts are unaffected. | T3.3 (H), T1.2, T2.2 |
| 18.02 | As A0, reactivate both accounts and try signing in with each current password. | Login is restored and G01's completed deal and original account data are retained. | T3.3, G5 |
| 18.03 | Deactivate A1 as A0 and check A1's old session. Reactivate, then sign in with the new password. | Ordinary Admin accounts follow the same deactivation and restoration rules. | T3.3 (H), T3.1 |
| 18.04 | As A1, try creating an Admin, editing A0, or deactivating A0. As A0, try self-deletion in **Manage users** or creation of a SUPER_ADMIN. | Escalation, self-management, top-level deletion, and promotion are restricted. A0 remains available. | T3.3 (H), UC-23 |
| 18.05 | As A1, edit existing Buyer B2's name to another valid name. As A0, inspect the activity log and each account's last login and listing/deal counts. | Ordinary Admin can manage buyers and sellers. The audit includes actor, action, target, and time. Counts reflect the recorded activity. | T3.3 (H) |
| 18.06 | As A0, delete B2 and S2. Cancel the first confirmation, check access, then repeat and confirm. Try reactivation and login. | Cancel preserves access. Confirmation soft-deletes both permanently, prevents reactivation and login, and preserves the original G01 deal for Admin. | T3.3 (H), G5 |
| 18.07 | As A0, delete A1. Try to sign in as A1 and check account change notices and audit history. | A1 cannot sign in or be restored. A0 can still manage the system. | T3.3 (H), T3.6 |
| 18.08 | While S1 is ACTIVE, have B1 request LIVE L03 with Start=N+60 seconds and Seconds=5, and S1 accept immediately. As B1, submit another request for LIVE L04 with Start=N+5 minutes and Minutes=5, leaving it unaccepted. | L03 has an accepted deal and L04 has an unaccepted request for the comparison. Both ends are calculated by the form. | T3.3, T1.5 |
| 18.09 | As A0, deactivate S1. Immediately check B1, the seller window, the listings, and L03's deal. Then reactivate S1. | Seller sessions are revoked and new transactions are blocked. Pending L04 is cancelled. Accepted L03 retains its terms and state. Reactivation does not revive the cancelled request. | T3.3, G5 |
| 18.10 | After reactivation and before L03 expires, delete S1 as A0 and confirm. If L03 has already returned, sign S1 in with the new password, repeat the same L03 request and acceptance, and then delete S1. | The existing L03 deal retains its dates and remains subject to normal return. Other affected listings cease to be public and cannot be newly borrowed. | T3.3, T3.7, G5 |
| 18.11 | After End, refresh as B1. Verify L03 is RETURNED, open the listing and chat from **My deals**, and check Marketplace. | Seller identity, existing loan, and chat remain in history. Automatic return does not relist L03 or enable a new transaction with the deleted seller. | T1.7, T1.10, T3.3 |
| 18.12 | As A0, try reactivating S1. As B1, try reporting or borrowing from an old favourite. Check **All deals**, **Reports**, and **Activity log** as A0. | Both stale access and reactivation are refused. There is no extra request or report. Administrative history is retained. | T3.3, T3.5, G1/G5 |

Prepare the Admin and Buyer deal pages before 18.08–18.10. Use the 60-second offset if you can complete the operations in time. Otherwise set Start=N+3 minutes and organize evidence while waiting. Keep already accepted terms intact.

## 19. Persistence, long-running checks, and evidence beyond the GUI

| ID | Action / input | Expected result / limit | Requirement |
|---|---|---|---|
| 19.01 | Close all processes, reopen the same test DB, and sign in as B1 with the new password and as A0. | B1's history, bookmarks, favourites, messages, notification handling, deleted-account states, and Admin audit survive restart without another demo import. | Persistence, G5 |
| 19.02 | Sign in as B1 again, record the time, leave the computer and window running, and keep the account password and status unchanged. Check after eight hours, for example overnight. | The session expires after the configured eight hours and protected actions are refused or return to login. This long-running G1 check can run independently. | T1.2, G1 |
| 19.03 | Reconcile the task index with actual results and evidence filenames. List BLOCKED and NOT RUN items separately. | A mapped case documents scope. Only an executed check with supporting results may be marked PASS. | All tasks |
| 19.04 | For a submission run, check the ZIP, source, README, GitHub link, input/output screenshots, JavaDoc, JUnit results, and JaCoCo report. | Submission and build artifacts are checked separately. JUnit pass rate and branch coverage come from their reports. | Technical and submission requirements |

### Limits of manual evidence

| Requirement | What this plan checks | What requires separate evidence |
|---|---|---|
| Password hashing | Invalid passwords, password changes, and sign-in after changes. | Inspect implementation or storage/security test evidence for PBKDF2 and the absence of plaintext. |
| Service-level authorization and ownership | Wrong roles, visible data isolation, revoked sessions, and stale UI attempts. | Service-layer tests should independently verify role, session, and record ownership checks. |
| Concurrency and retry behavior | Competing giveaway claims, stale counters, duplicate accept/complete attempts, and UI with the worker. | Service tests supplement other schedules and repeat operations. Sequential clicks cover only the tested order. |
| Overdue highlighting | Observe the Admin view around a due time as in section 10. | If the visible state was missed, mark NOT RUN and use a service or presentation test with controlled time. Keep the system clock and DB intact. |
| AI errors and classification | Six successful-path attempts, configuration rejection without requests, and retention of the previous draft or label. | Use offline tests or an isolated mock for predictable timeout, malformed JSON, HTTP 429, and invalid labels. |
| Algorithm correctness, schema, documentation, and automated metrics | Review plausibility of exported/history and recommendation results, and open the artifacts. | Consult the recommendation rationale, implementation, JavaDoc, JUnit report, and JaCoCo report for independent evidence. |

## Task coverage index (29 subtasks)

| Task | Main scenarios and H-Group coverage |
|---|---|
| T1.1 Buyer Registration | 01.01–01.11: required fields, cross-role uniqueness, case-insensitive usernames, password rules, confirmation, and optional Residence. |
| T1.2 Buyer Login | 01.12, 02.06, 16.05, 18.01–18.02, and 19.02: success, failures, roles, account state, and expiry. |
| T1.3 Browse Marketplace | 05.01, 06.01–06.02, 07.04–07.07, 08.04, 08.12, and 11.07: cards, filters, preview, view count, recommendations, and availability. |
| T1.4 Listing Detail | 06.01–06.05, 07.07, and 13.04–13.09: entry points, all six images, complete details, seller reputation, contextual actions, and reports. |
| T1.5 Offer/Borrow/Claim + Chat | 06.06–06.11 and sections 08, 09, and 10 (including 10.25): three request types, quota, confirmation, Start and duration, private chat, formal snapshots, and search. |
| T1.6 Favourites/Bookmarks/Following | 06.03–06.05, 07.03, 08.16, 13.08, and 19.01: existing/new listings, persistence, removal, and history. |
| T1.7 My Deals | 08.10–08.14, 09.05–09.07, 10.14–10.20, and 12.01–12.03: reopening, self-return, automatic return, reminders, and filters. |
| T1.8 Buyer Profile | 16.01–16.02, 16.04–16.05, and 16.08–16.09: name, password, avatar, reauthentication, and revoking all sessions. |
| T1.9 Buyer Notifications | 07.03, 08.05–08.10, 10.16–10.19, 10.21–10.24, 11.08, 13.06–13.08, and section 14: notification content, expiry once, priority, badge, read, archive, and delete. |
| T1.10 Deal History | 08.14, 09.07, section 10, 12.01–12.07, optional ten/25-deal badges, and 19.01: all types, filters, CSV/PDF, charts, and milestones. |
| T1.11 Review/Rate Sellers | 08.13, 11.01–11.07, and 11.13: completion eligibility, stars, text, average, anonymity, helpful/recent sorting, and duplicate prevention. |
| T2.1 Seller Registration | 01.09–01.11: global duplicate usernames, validation, and optional Bio and meet-up fields. |
| T2.2 Seller Login | 01.13, 07.08, 16.06, and section 18: role, password, deactivation, and deletion. |
| T2.3 Create Listing | 03.01–03.13, 03.17–03.18, and section 04: type-specific inputs, required fields, bounds, categories, draft, preview, photos, cover, and pending review. |
| T2.4 AI Description | 03.14–03.17 and section 17: styles, factual grounding, edit, Apply/Discard, confirmation, failure retention, and manual fallback. |
| T2.5 My Listings | 05.06, 07.08, 08.12, 08.15, section 10, 13.09, and section 15: states, edit/delete, occupied protection, bulk actions, and preview. |
| T2.6 Incoming Requests | Sections 08–10: sale, borrow, claim, inspect, accept, decline, counter, chat, competition, stale decisions, and Buyer sync. |
| T2.7 Seller Profile | 16.03 and 16.06: name, password, bio, meet-up, strength, reauthentication, avatar, and session revocation. |
| T2.8 Seller Notifications | 03.18, section 05, 08.14, 09.07, sections 10–11, 13.07, and section 14: review, request, completion and removal notices, filters, priority, and badge. |
| T2.9 Seller Stats | 06.02, 12.08–12.10, and 12.12: views, offers, completed counts, ratings, bar/pie charts, metric persistence, exports, and weekly/monthly intervals. |
| T2.10 Review Feedback | 11.08–11.13 and section 17: replies, templates, report, anonymous notification recipient, sentiment, and analytics. |
| T3.1 Admin Login | 01.14, 02.07, 16.07, and 18.03/18.07: seeded and ordinary admins, wrong role/credentials, and account status. |
| T3.2 Review/Approve | Section 05, 07.01–07.02, and 08.16: full content, rejection reason, confirm/cancel, date/type/seller/category, and bulk approval/rejection. |
| T3.3 Manage Users | Section 02, 16.07, and section 18: account creation, editing, verification, filters, bulk deactivation/deletion, restoration, activity, retained history, and hierarchy. |
| T3.4 Admin Profile | 16.07: name, password, current password, strength meter, avatar, and sign-out after change. |
| T3.5 All Deals | 10.08, section 10C overdue check, 12.11–12.12, and 18.11: cross-user deals, all types, dates and states, overdue, CSV/XLSX. |
| T3.6 Admin Notifications | 03.18, 11.11, and sections 13, 14, and 18: submissions, reports, account updates, filters, priority, badge, and archive. |
| T3.7 All Listings | 04.04 and sections 13 and 18: creation for a seller, normal review, editing managed states, bulk changes, deletion, targeted takedown notices, and versions. |
| T3.8 Seller Ratings | 11.06 and 11.12–11.13: user/score/date filters, traceable anonymous reviews, reasons for hiding, and updated public averages. |

### Activity 1 use case index

| Use case | Plan sections |
|---|---|
| UC01 Login / UC02 Profile / UC03 Notification | 01–02, 14, 16, 18–19 |
| UC04 Buyer registration / UC05 View listings / UC06 Chat | 01, 06–08 |
| UC07 Sale / UC08 Borrow / UC09 Giveaway | 08 / 10 / 09 |
| UC10 Favourites and bookmarks / UC11 Following | 06–07, 13 |
| UC12 Rate / UC13 History / UC14 Report listing | 11 / 12 / 13 |
| UC15 Seller registration / UC16 Create / UC17 Own listings / UC18 Incoming | 01 / 03–04 / 05, 08, 15 / 08–10 |
| UC19 AI descriptions / UC20 Stats / UC21 Feedback | 03, 17 / 12 / 11, 17 |
| UC22 Approval / UC23 Users / UC24 All listings | 05, 07 / 02, 16, 18 / 04, 13 |
| UC25 Listing/review report resolution / UC26 Ratings / UC27 All deals | 11, 13 / 11 / 10, 12, 18 |

## Appendix A. Standalone worker using L06 and the isolated DB

Run this optional check before section 18. The classpath command specifies the test database. The default `start-worker.cmd` uses the regular database.

```powershell
.\mvnw.cmd dependency:build-classpath '-Dmdep.outputFile=target/blackbox-classpath.txt'
$bbClassPath = 'target/classes;' + (Get-Content -Raw target/blackbox-classpath.txt).Trim()
& "$env:JAVA_HOME\bin\java.exe" '-Dmarketplace.db=data/blackbox-20261114.db' '-Dmarketplace.testMode=true' -cp $bbClassPath com.hkust.marketplace.MaintenanceMain
```

1. Start the worker and keep the UI open. As B1, request L06 again with Start=N+60 seconds, Seconds=5, and other units zero. Have S1 accept immediately.
2. Close all UI windows and leave the worker running. Reopen the Buyer view after End and verify that one reminder and one RETURNED transition were processed.
3. Refresh with the UI and worker both running, or wait several seconds. Confirm the notification and return do not repeat. Stop this worker with Ctrl+C.
4. Record this against T1.7, T1.9, and G4/G5. Start and stop the processes through normal deployment controls.

## Appendix B. Reusable evidence and results template

One pair of relevant input/output screenshots can support several tasks.

| ID | Evidence | Reuse for |
|---|---|---|
| E01 | Duplicate username across roles, weak password or confirmation mismatch, and valid login | T1.1–1.2, T2.1–2.2, T3.1 |
| E02 | Six photos with cover 2, three listing forms, restored draft, PENDING or rejection reason, and bulk approval | T2.3, T2.5, T3.2 |
| E03 | Sample input/output for all three AI styles, Apply with an edit, and Discard | T2.4 |
| E04 | Five open offers, a rejected sixth, stale counter rejected, latest offer of 75 accepted, and competing offer cancelled | T1.5, T1.7, T2.6 |
| E05 | Two buyers claim G01, release a reservation, and reach one GIVEN deal | T1.5, T2.6, concurrency |
| E06 | Seven-day maximum with a five-second request, PENDING/COUNTERED expiry rejection, five active loans and a rejected sixth, offline reminder, and RETURNED after restart | T1.5, T1.7, T1.9, T2.6, T2.8 |
| E07 | Three reviews, anonymity, replies, three sentiments, and the average before and after hiding | T1.11, T2.10, T3.8 |
| E08 | Same UI filter and CSV/PDF/XLSX outputs, statistics, dates, and badges | T1.10, T2.9, T3.5 |
| E09 | Refusal of a stale S03 report, targeted notices, and retained history after lender deletion without relisting | T1.9, T3.3, T3.7, G5 |
| E10 | Rejected Admin escalation, two sessions before and after a password change, and notice archiving for all roles | T1.8, T2.7, T3.3–3.4, shared notifications |

```text
Case ID:
Task / UC:
Revision (commit):
Test DB / account:
Prerequisites met:
Actual input, current N, and start/end times:
Expected result:
Actual result:
PASS / FAIL / BLOCKED / NOT RUN:
Screenshot / recording / export filename:
Unexpected message and reproduction steps:
Recovered state / next runnable case:
```

When a main transaction fails, dependent history, review, and statistics cases may need to be marked **BLOCKED**. If a shared fixture is accidentally deleted, repeat that branch with a new test database, keep the original failure evidence, and leave the original data intact.
