# Interface and permission revisions — 2026-11-12

The seven requested changes were checked against the course `requirement.txt` and [Activity 1](../../Activity1/HKUST-Marketplace-Activity1-Group46.pdf). The table distinguishes requirements from implementation defaults. Current measured test results are maintained in [test-results.md](test-results.md).

| Request | Decision and resulting behavior | Basis |
|---|---|---|
| 1. Separate seller maximum from buyer testing minimum | Keep Days + Hours for the seller's maximum. Submission and edits to submitted listings require a maximum from 2 hours to 30 days in both modes; incomplete drafts may still be retained. Buyer requests allow 5 seconds in test mode, provided the request fits the seller's maximum; normal requests require 2 hours. | Task 1.5 and PDF p6 G3 / pp22–23 UC-08 define the **request** minimum. Task 2.3 and pp38–39 UC-16 require a valid listing duration. The independent 2-hour floor for the seller's maximum is an application default that keeps new listings usable in normal mode, rather than an additional literal PDF rule. |
| 2. Show pending seller listings first | The default My listings order puts PENDING submissions ahead of other states. Existing table sorting remains available. | Task 2.5 / PDF p40 UC-17 requires listing states and selection; it does not prescribe an order. Pending-first is a compatible convenience. |
| 3. Show the current navigation page | Shared navigation marks the active workspace with a distinct background, accent and font. Initial pages and programmatic page changes update the same state for all three roles. Opening a temporary editor retains the selected page behind it. | The course non-functional requirements require a usable, consistent interface across buyer/seller/admin. |
| 4. Explain the actual borrowing limit | The proposal dialog shows the selected listing's effective maximum, the buyer's configured minimum and the latest possible end for the entered start. Editing the start updates that end hint. Confirmation checks fresh listing limits before saving. | Task 1.5 and PDF p22 UC-08 validate proposed dates against both configured and listing limits, with details before confirmation. |
| 5. Make long dialog messages readable | Information, error and confirmation messages use a shared resizable dialog with a wrapped, read-only text area. Messages can be scrolled, selected and copied without losing their end to an ellipsis. | The course shared-interface and usable-feedback requirements apply to all roles. |
| 6. Reject reports against removed/deleted listings | Both the UI and service reject new reports when a listing is REMOVED, deleted or no longer public. A favourite, old request or chat does not bypass that check. Public SOLD/GIVEN listings remain reportable, including from details reopened through My deals. Historical details/chat remain available to authorized participants. | PDF pp34–35 UC-14 A2 requires rechecking the target at confirmation; p6 G5 retains historical references. Sale/giveaway completion is distinct from removal. The specification supplies no report deadline, so no new time limit is imposed. |
| 7. Support more administrators | Keep one seeded **SUPER_ADMIN**, using the ordinary ADMIN login. Only that level may create and manage other Admin accounts; newly created administrators have ordinary ADMIN authority. Public administrator registration remains forbidden. | Task 3.3 allows the multi-admin enhancement; PDF pp52–53 UC-23 explicitly requires SUPER_ADMIN authority, confirmation, no self-management and cycle prevention. |

## Lending operation and existing data

For a new listing, a seller can enter **7 Days + 0 Hours** as the maximum. In default test mode, a buyer can then request exactly **5 seconds**; the seller is not being asked to publish a five-second maximum. The upper request bound is `min(listing duration, 30 days)`.

Existing databases and accepted deal dates are not rewritten to impose the new listing floor. A previously saved maximum below 2 hours must be corrected before the next submission or fully validated edit; a DRAFT may retain incomplete values until then. An old LIVE listing retains its stored cap until edited, and test requests remain valid only within that cap. Accepted deal dates and reminders keep their original terms.

## Administrator operation and migration

1. Sign in with role **ADMIN** as the seeded `admin@ust.hk` account, or the existing first administrator after migration. Its level is shown as **Super admin** in Manage users.
2. Open **Manage users → Add buyer / seller / admin**, choose **ADMIN**, enter globally unique credentials that meet the normal password rules, then confirm creation.
3. The new account signs in through the same **ADMIN** login option and can manage buyer/seller accounts. It cannot create, edit, deactivate or delete another administrator.
4. The super administrator can edit another ordinary administrator's name, deactivate/reactivate it, or soft-delete it after confirmation. Deactivation/deletion revokes its sessions; audits and identity references remain.
5. Use **Manage profile** for one's own name/password. Account management cannot change its actor or any SUPER_ADMIN account. The application offers no promotion, demotion or additional SUPER_ADMIN creation operation; this fixed top-level policy prevents management cycles and preserves top-level access.

Existing SQLite databases gain the `users.admin_level` column automatically on startup. During the one-time migration, the first active existing administrator becomes SUPER_ADMIN (falling back to the earliest existing administrator if none is active); credentials are unchanged. A fresh database seeds its first administrator at that level. Reopening the database does not promote subsequently created administrators.

The hierarchy is enforced by `MarketplaceService`, not just account-type options in the UI. No separate SQLite installation, manual SQL change or extra public registration page is needed.

## Verification references

See [the test report](test-results.md) for the final executed cases and coverage. [Acceptance and testing](acceptance-and-testing.md) includes the lending, removed-report, navigation, long-message and multi-admin checks. These notes explain behavior and do not claim that every manual acceptance step has already been performed or that a new submission ZIP has been prepared.
