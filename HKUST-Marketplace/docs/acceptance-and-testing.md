# Acceptance and Testing

## Automated scope

`MarketplaceServiceTest` runs end-to-end business calls against a real SQLite file. It covers global usernames, password hashing, role isolation, session revocation/expiry, moderation and follow notifications, stale listing revisions, view counts, chat without an offer, idempotent message/proposal retries, two independent service connections competing for one giveaway, giveaway withdrawal, stale counters, unique deals, sale competition cancellation, five open offers / five active borrows limits, borrow-date revalidation at acceptance, normal/test minimum borrowing, offline reminders and restart catch-up, history retention after account deletion, targeted takedown notifications, review eligibility/anonymity/helpful votes/hiding, duplicate report resolution, notification ownership and favourite persistence.

`MarketplaceCoverageTest` complements it with defensive branches: invalid registration/profile/listing input, denied role or ownership operations, stale state transitions, notification actions, review/report edges, administrator account actions, statistics/preferences and photo limits.

`ExportsAndPhotosTest` validates CSV escaping and formula protection, a real XLSX ZIP structure with text cells, an openable multi-page PDF, actual PNG decoding and rejection of fake images.

New regression suites cover strict calendar dates and final-session checks (`MarketplaceAppRegressionTest`), overdue self-return ordering and one-time reminders (`BorrowReturnRegressionTest`), measured PDF wrapping/Unicode/margins and multiline CSV prefixes (`ExportsRegressionTest`), and offline provider/configuration/error/sentiment paths (`AiClientTest`). Sentiment normalization is case-insensitive and permits surrounding single/double quotes, Markdown asterisks/backticks, parentheses and trailing periods only. The entire remaining response must be a canonical label; other symbols, explanations, uncertainty and negation are rejected. The AI tests use an injected localhost provider and dummy credentials; they never use the real configuration file or a paid endpoint. Critical transaction/moderation/review exception checks now require the intended validation exception.

`UiSmokeTest` is an explicitly enabled desktop render check. It creates three role workspaces in a temporary database, renders login, marketplace, requests/deals, notifications, profile, reviews, seller editor/statistics and administrator user/report pages, and saves snapshots. It checks that opening and closing an empty editor does not create a draft. It also fires the real Generate button after session revocation and asserts that the AI client factory is never reached. Successful AI generation/editing/Apply, the sentiment button and export through the native FileChooser are not fully exercised end to end. The session regression tests call the authorization helper directly rather than driving the native save dialog. This is targeted interaction coverage, not a click-through of every button.

```powershell
.\mvnw.cmd clean verify
.\mvnw.cmd '-Dmarketplace.uiTest=true' verify
```

## Manual acceptance sequence

1. Start from an empty database: only the seeded SUPER_ADMIN exists and signs in as ADMIN. Wrong-role login fails; BUYER/SELLER registration succeeds; ADMIN cannot register publicly.
2. Create two buyers and one seller. The seller publishes one SELL, one LEND and one GIVEAWAY listing. For LEND enter a maximum such as 7 Days + 0 Hours; submitting a five-second maximum must fail, including in test mode, while incomplete draft content can still be retained. Confirm that a draft survives a restart, up to six real JPG/PNG images are accepted, and the cover can be changed.
3. The administrator rejects one listing and checks the required reason and seller notification; approve the others and verify buyers see only approved/public states.
4. In two independent JavaFX instances, two buyers claim the same giveaway; only one succeeds. Withdrawal before seller confirmation releases the reservation; after confirmation it cannot be withdrawn.
5. Offer, counter and counter again on a sale. Accepting an old revision in a stale window must fail. After accepting the newest revision, other buyer requests are cancelled and the accepted amount is not changed by later listing edits.
6. On the 7-day LEND listing, verify the request dialog shows that maximum and a five-second testing minimum. Change the start and check its latest-end hint. Submit exactly a five-second buyer request with a start two minutes in the future; it must pass despite the seller's much longer maximum. A request over the listing maximum must fail. Accept as seller, log the buyer out, and confirm the due reminder and automatic return still run. Stop all processes, wait past the due time, restart, and confirm one catch-up.
7. Deactivate or delete the lender; confirm the active borrow remains, returns at the due time, but the listing does not automatically become public again.
8. Start a chat from a listing without an offer; another account must be denied access to that thread. History search must match old messages and every counter snapshot.
9. Complete a deal, submit an anonymous review, and confirm the seller sees Anonymous while the administrator can trace the buyer. The reply notification still reaches the real buyer. Helpful votes do not duplicate. Hiding a review updates the public average.
10. Favourites, following and category bookmarks work independently. A follower receives a new-listing notification when the listing first passes review.
11. Place an offer on a listing, then take it down; only buyers with an unresolved request receive the takedown notification, not browsers or chat-only buyers.
12. Search/filter deals and statistics; export CSV/PDF/XLSX and verify that only the current account's authorized, filtered records are present. Read, archive, restore and delete notifications.
13. Save a profile with a wrong current password: it must fail. After a correct password change, every open session is invalid.
14. With no LLM configuration, generation shows a clear error and the draft is unchanged. With a provider configured, verify generation, editing, applying, and sentiment analysis; never commit a real key.
15. Favourite a live item, then remove/delete it as an authorized seller/admin. Historical details remain available, but Report listing is disabled and the service rejects a stale report without adding a record. Verify that a still-public SOLD/GIVEN item can be reported through details reopened from My deals. No arbitrary report deadline is applied.
16. As SUPER_ADMIN, create an ordinary ADMIN account using Manage users and confirm it can sign in with role ADMIN. Verify it can manage buyers/sellers but cannot create/manage other admins. SUPER_ADMIN can edit/deactivate/reactivate/delete another ordinary admin; revoked sessions fail immediately. Self-management and top-level account removal must fail, while Manage profile still permits the normal password-confirmed own-profile workflow.
17. Switch pages in each role and check that exactly the current navigation destination is highlighted. A temporary listing editor should retain the page selected behind it. Check PENDING-first default ordering in seller My listings and then apply a column sort.
18. Open a long information/error/confirmation message and verify the full end of the message can be reached by scrolling, copied, and read after resizing. Cancelling a confirmation must preserve the original business data.
19. As buyer and seller, accept/withdraw/decline a request and inspect its confirmation: item and other party replace the request ID; only sale price, borrow dates or giveaway terms apply. Check that own-identity columns, constant seller filters and review hidden/anonymous flags are omitted from ordinary workspaces, while administrator oversight fields remain.
20. Open both older and new chat/deal/reminder/report-result notifications and use Read / view. System identifiers must not appear in the ordinary-user text. A product title or moderator explanation containing a literal number such as `#123` must keep that user-supplied content. Check formal borrowing dates in Hong Kong time and verify retained original message text remains searchable.
21. Inspect a SELL/GIVEAWAY detail and seller buyer-preview: no zero-duration loan label, blank optional labels or repeated title/cover. LEND retains its maximum, and all supplied photos remain viewable. Export with no filters and a selected statistics period; headings must omit `null - null` and empty search fragments and identify the actual chosen period.
22. Use an offline malformed AI response or missing settings: the message must preserve the draft and avoid an internal JSON path or configuration constant names, directing setup issues to the guide. This check does not require a paid-provider request.

## Test boundaries

- The AI client does not make paid provider requests without a key; real-provider connectivity must be verified with the user's own configuration.
- UI smoke tests real JavaFX scene rendering; a full manual click-through is still recommended using the sequence above.
- CSV deliberately adds an apostrophe for dangerous prefixes and leading TAB/CR/LF, even when the rest of the cell is ordinary text. Use XLSX inline text cells when that whitespace must be preserved without an added CSV prefix.
- PDF export uses paginated image rendering and host-installed fonts through the logical `Dialog` font. Cross-platform CJK/emoji glyphs have not been verified; Unicode reconstruction, width and image-margin tests do not prove correct glyph rendering. CSV/XLSX are the editable formats.
- Database tests verify application-service authorization and transactions; they do not protect against a local administrator reading the database file.
