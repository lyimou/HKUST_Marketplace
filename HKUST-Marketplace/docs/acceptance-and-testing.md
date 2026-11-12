# Acceptance and Testing

## Automated scope

`MarketplaceServiceTest` runs end-to-end business calls against a real SQLite file. It covers global usernames, password hashing, role isolation, session revocation/expiry, moderation and follow notifications, stale listing revisions, view counts, chat without an offer, idempotent message/proposal retries, two independent service connections competing for one giveaway, giveaway withdrawal, stale counters, unique deals, sale competition cancellation, five open offers / five active borrows limits, borrow-date revalidation at acceptance, normal/test minimum borrowing, offline reminders and restart catch-up, history retention after account deletion, targeted takedown notifications, review eligibility/anonymity/helpful votes/hiding, duplicate report resolution, notification ownership and favourite persistence.

`MarketplaceCoverageTest` complements it with defensive branches: invalid registration/profile/listing input, denied role or ownership operations, stale state transitions, notification actions, review/report edges, administrator account actions, statistics/preferences and photo limits.

`ExportsAndPhotosTest` validates CSV escaping and formula protection, a real XLSX ZIP structure with text cells, an openable multi-page PDF, actual PNG decoding and rejection of fake images.

New regression suites cover strict calendar dates and final-session checks (`MarketplaceAppRegressionTest`), overdue self-return ordering and one-time reminders (`BorrowReturnRegressionTest`), measured PDF wrapping/Unicode/margins and multiline CSV prefixes (`ExportsRegressionTest`), and offline provider/configuration/error/sentiment paths (`AiClientTest`). The AI tests use an injected localhost provider and dummy credentials; they never use the real configuration file or a paid endpoint. Critical transaction/moderation/review exception checks now require the intended validation exception.

`UiSmokeTest` is an explicitly enabled desktop render check. It creates three role workspaces in a temporary database, renders login, marketplace, requests/deals, notifications, profile, reviews, seller editor/statistics and administrator user/report pages, and saves snapshots. It checks that opening and closing an empty editor does not create a draft. It also fires the real Generate button after session revocation and asserts that the AI client factory is never reached. This is targeted interaction coverage, not a click-through of every button.

```powershell
.\mvnw.cmd clean verify
.\mvnw.cmd '-Dmarketplace.uiTest=true' verify
```

## Manual acceptance sequence

1. Start from an empty database: only the seeded administrator exists. Wrong-role login fails; BUYER/SELLER registration succeeds; ADMIN cannot register publicly.
2. Create two buyers and one seller. The seller publishes one SELL, one LEND and one GIVEAWAY listing. Confirm that a draft survives a restart, up to six real JPG/PNG images are accepted, and the cover can be changed.
3. The administrator rejects one listing and checks the required reason and seller notification; approve the others and verify buyers see only approved/public states.
4. In two independent JavaFX instances, two buyers claim the same giveaway; only one succeeds. Withdrawal before seller confirmation releases the reservation; after confirmation it cannot be withdrawn.
5. Offer, counter and counter again on a sale. Accepting an old revision in a stale window must fail. After accepting the newest revision, other buyer requests are cancelled and the accepted amount is not changed by later listing edits.
6. Use a start time two minutes in the future and a 5–30 second demo loan. Accept as seller, log the buyer out, and confirm the due reminder and automatic return still run. Stop all processes, wait past the due time, restart, and confirm one catch-up.
7. Deactivate or delete the lender; confirm the active borrow remains, returns at the due time, but the listing does not automatically become public again.
8. Start a chat from a listing without an offer; another account must be denied access to that thread. History search must match old messages and every counter snapshot.
9. Complete a deal, submit an anonymous review, and confirm the seller sees Anonymous while the administrator can trace the buyer. The reply notification still reaches the real buyer. Helpful votes do not duplicate. Hiding a review updates the public average.
10. Favourites, following and category bookmarks work independently. A follower receives a new-listing notification when the listing first passes review.
11. Place an offer on a listing, then take it down; only buyers with an unresolved request receive the takedown notification, not browsers or chat-only buyers.
12. Search/filter deals and statistics; export CSV/PDF/XLSX and verify that only the current account's authorized, filtered records are present. Read, archive, restore and delete notifications.
13. Save a profile with a wrong current password: it must fail. After a correct password change, every open session is invalid.
14. With no LLM configuration, generation shows a clear error and the draft is unchanged. With a provider configured, verify generation, editing, applying, and sentiment analysis; never commit a real key.

## Test boundaries

- The AI client does not make paid provider requests without a key; real-provider connectivity must be verified with the user's own configuration.
- UI smoke tests real JavaFX scene rendering; a full manual click-through is still recommended using the sequence above.
- PDF export uses paginated image rendering; CSV/XLSX are the editable formats.
- Database tests verify application-service authorization and transactions; they do not protect against a local administrator reading the database file.
