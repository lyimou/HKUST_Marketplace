# UI revisions and requirement alignment — 2026-11-12

The requested interface changes were checked against the course `requirement.txt` and `HKUST-Marketplace-Activity1-Group46.pdf`. These course reference materials are maintained separately from this application repository and are not required to run the application. Database identities, chat proposal snapshots and notification references remain internal application data.

| Request | Decision and implementation | Requirement basis |
|---|---|---|
| 1. No administrator Load demo data | Removed the navigation button. A new database still seeds the administrator; buyers/sellers register and listings follow the normal approval flow. Existing data is retained. Tests may still prepare isolated fixtures. | Admin login requires a seeded administrator, not a public demo-import function; PDF p9. |
| 2. Conventional conversation UI | Conversation list on the left, selected chat on the right. Incoming bubbles align left, the current account's bubbles align right. Sender, time, search, multiline sending and formal offer/counter remain available. | UC-06, PDF pp18–19 specifies private retained/searchable history and formal proposals, without prescribing a table layout. |
| 3. Hide message ID/kind | Replaced the technical message table with bubbles. Formal proposal content remains visible and styled; raw ID/kind text is not a field on the message projection. | UC-06 requires immutable formal snapshots and timestamps, not exposed database fields. |
| 4. Hide notification ID | Removed the notification ID column for every role. Read/archive/restore/delete still use the selected row internally. | UC-03, PDF pp12–13 does not require displaying a primary key. |
| 5. Remove ref id if unnecessary | Hid the raw reference column. Opening a notification shows context such as listing title/status, review subject or report status. The stored reference supports historical context. | PDF p3 defines `Notification.subjectRef`; UC-03 p12 explicitly requires related-object context when opening a notification, and p13 retains context after removal. |
| 6. Lending duration as days + hours | Implemented the final clarification: separate Days and Hours inputs, with normalized display in details/preview. Whole days and fractional hours from 0 to less than 24 convert to whole-second storage. Existing limits round-trip unchanged. | Task 2.3 and PDF p38 require lending duration; p6 G3/p22 require duration limits. An absolute deadline would change that meaning, so no deadline replaces it. |
| 7. Hide listing ID for buyers/sellers | Buyer/seller grids omit technical ID/listing-ID columns; selection data and actions retain identities. Seller editor headings and draft feedback use titles rather than listing numbers. Administrator moderation grids retain needed internal identities. | Buyer listing fields and UC-17 own-listing fields do not require visible IDs; PDF p40. |
| 8. Urgent/is read as Yes/No | Display and filter options use Yes/No; stored flags, urgent sorting and unread counts keep their original semantics. | PDF p3 boolean read state and UC-03 priority/read behavior are preserved. |
| 9. No seller filter in My listings | Removed the seller filter from the seller's own listing page. Administrator listing management retains its seller filter. | UC-17 p40 concerns owned listings; UC-24 p54 specifies seller filtering for all listings. |
| 10. English date filters | Date editors use `dd MMM yyyy` with an English converter; calendar month/week labels use the application process's English locale. Hong Kong timestamps and date-range inclusiveness are unchanged. | Consistent UI is required; English calendar labels do not change date validation or access rules. |

## Operation details

- The lending form accepts examples such as **7 days + 4 hours** or **0 days + 2 hours**. Fractional hours support shorter intervals and preserve existing sub-hour limits. The server still enforces a maximum of 30 days and the configured normal/test minimum.
- Borrow requests still propose explicit start/end timestamps. They must fit within the listing's maximum duration. Days/hours are a presentation change, not a new absolute availability deadline.
- Notifications keep internal `ref_id` and `id` so history and actions remain reliable. The board shows the message, category, timestamp, urgency, and read state. **Read / view** opens the complete message and related context.
- Chat records remain private and retained. Search operates on the same lifetime conversation; formal offer/counter actions use the existing transaction validations.
- No demo accounts or listings are automatically added to a fresh production database. Screenshot accounts are test fixtures; previous local databases keep their old accounts.

## Validation and screenshots

Regression checks cover days/hours conversion (including second-precision legacy limits), Yes/No presentation, readable notification subjects and recipient isolation, and incoming/outgoing message projection. The expanded JavaFX test exercises actual chat sending/search/proposals, hidden columns, seller filters, the days/hours editor and an English calendar opened after starting from a Chinese locale.

The final measurements are in [test-results.md](test-results.md). Example screenshots from isolated test data:

- [Conversations](screenshots/conversations.png)
- [Notification board](screenshots/notification-board.png)
- [English calendar](screenshots/english-calendar.png)
- [Days + hours lending form](screenshots/seller-editor.png)

These screenshots show the requested UI changes. They do not claim that every separate final-submission evidence scenario or a new ZIP has been prepared.
