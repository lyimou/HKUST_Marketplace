# HKUST Marketplace - Use-case Detailed Specification

**Format:** Style 2 | **Date:** 22 October 2026 | **Coverage:** 27 use cases

## Shared nonfunctional requirements

- **G1 - Access and confidentiality:** All protected reads, writes and exports check the active authenticated role and object ownership at the service/API boundary. A role-changing or expired session cannot continue a protected action; the unconfirmed action ends without a partial change.
- **G2 - Validation defaults:** Documented design defaults: passwords are 12-128 characters with at least one uppercase ASCII letter, lowercase ASCII letter, digit and non-alphanumeric non-whitespace character; whitespace is not accepted. Photo uploads accept JPG/PNG up to 5 MiB each and six per listing. These choices operationalize configurable requirements rather than claim existing implementation.
- **G3 - Borrowing and limits:** Normal borrow minimum: 2 hours; testing minimum: 5 seconds; maximum: 30 days and no longer than the listing lendingDuration. Default limits are five open sale offers and five active borrows per Buyer. Recheck dates, quotas, request state and availability at final acceptance.
- **G4 - Reliable changes and concurrency:** A confirmation succeeds or fails as one business change. Concurrent claim/accept operations have one winner. Retries do not duplicate Deals, completion/return effects, messages or notifications. Cancelling an unconfirmed action preserves earlier committed changes and saved drafts; an error is reported without a partial new transaction.
- **G5 - History and background work:** Account/listing deletion is soft deletion for historical references. Chats remain searchable. Reminder delivery and automatic return operate while users are offline and catch up after interruptions. Timed view statistics, listing versions, audit entries, helpful votes and dashboard preferences are retained by implementation services.

## Use-case index

| ID | Use case | Actors |
|---|---|---|
| UC-01 | [Login](#uc-01-login) | User (Buyer, Seller or Admin) |
| UC-02 | [Manage Profile](#uc-02-manage-profile) | User (Buyer, Seller or Admin) |
| UC-03 | [Manage Notifications](#uc-03-manage-notifications) | User (Buyer, Seller or Admin) |
| UC-04 | [Register as Buyer](#uc-04-register-as-buyer) | Buyer (prospective account holder) |
| UC-05 | [View Listings](#uc-05-view-listings) | Buyer |
| UC-06 | [Chat](#uc-06-chat) | Buyer, Seller |
| UC-07 | [Make Offer](#uc-07-make-offer) | Buyer |
| UC-08 | [Manage Borrow](#uc-08-manage-borrow) | Buyer |
| UC-09 | [Claim Giveaway](#uc-09-claim-giveaway) | Buyer |
| UC-10 | [Manage Favorites & BookMark](#uc-10-manage-favorites--bookmark) | Buyer |
| UC-11 | [Manage Following](#uc-11-manage-following) | Buyer |
| UC-12 | [Rate Seller](#uc-12-rate-seller) | Buyer |
| UC-13 | [View My Deals History](#uc-13-view-my-deals-history) | Buyer |
| UC-14 | [Report Listing](#uc-14-report-listing) | Buyer |
| UC-15 | [Register as Seller](#uc-15-register-as-seller) | Seller (prospective account holder) |
| UC-16 | [Create Listing](#uc-16-create-listing) | Seller |
| UC-17 | [Manage My Listings](#uc-17-manage-my-listings) | Seller |
| UC-18 | [Manage Incoming Requests](#uc-18-manage-incoming-requests) | Seller |
| UC-19 | [Generate AI-Assisted Description](#uc-19-generate-ai-assisted-description) | Seller |
| UC-20 | [View Seller Stats](#uc-20-view-seller-stats) | Seller |
| UC-21 | [Handle Reviews](#uc-21-handle-reviews) | Seller |
| UC-22 | [Review & Approve Listings](#uc-22-review--approve-listings) | Admin |
| UC-23 | [Manage All Users](#uc-23-manage-all-users) | Admin |
| UC-24 | [Manage All Listings](#uc-24-manage-all-listings) | Admin |
| UC-25 | [Handle Reported Listing](#uc-25-handle-reported-listing) | Admin |
| UC-26 | [Manage Seller Ratings](#uc-26-manage-seller-ratings) | Admin |
| UC-27 | [View All Deals Record](#uc-27-view-all-deals-record) | Admin |

---

## UC-01: Login

### Brief Description

Authenticate an existing account in the selected role and enter the corresponding workspace.

### Use-case Diagram

```text
User -- (Login)
```

**Participating actors:** User (Buyer, Seller or Admin).

### Preconditions

- The login interface is available; an authenticated session is not required.

### Basic Flow

1. The User selects the Buyer, Seller or Admin login entry.
2. The system displays the selected role's username and password form.
{Enter Details}
3. Perform subflow S1: Authenticate Account.
4. The system displays the successful result.
5. The use case ends.

### Subflows

#### S1: Authenticate Account

{Authenticate Account}
1. The User selects Buyer, Seller or Admin and enters a username and password.
{Validate Credentials}
2. The system checks the password hash, accountStatus and selected role against the stored account.
3. The system starts the appropriate session, records lastLoginAt and displays that role's workspace.
4. The subflow returns to Basic Flow step 4.

### Alternative Flows

#### A1: Reject Invalid Credentials

At {Validate Credentials} if the credentials are incorrect, the account is disabled/deleted, or the account belongs to another role:
1. The system rejects the login and displays appropriate failure feedback without exposing stored credentials.
2. The User may correct the selected role or credentials.
3. The flow of events resumes at {Enter Details}.

#### A2: Cancel Login

At {Authenticate Account} if the User cancels before authentication:
1. The system leaves the User unauthenticated.
2. The use case ends.

### Postconditions

- Success: a session exists for the validated role and lastLoginAt is updated.
- Failure or cancellation: no new authenticated session exists.

### Special Requirements

- Shared requirements G1-G5 apply where relevant.
- Use the seeded Admin account for the demonstration; Admin has no public registration.
- Validate roles and account status at the protected service/API boundary.

**Related domain classes:** User, Buyer, Seller, Admin.

---

## UC-02: Manage Profile

### Brief Description

Review and update permitted profile details, re-authenticate before saving, and end the session after a password change.

### Use-case Diagram

```text
User -- (Manage Profile)
```

**Participating actors:** User (Buyer, Seller or Admin).

### Preconditions

- The User has an authenticated, active account.

### Basic Flow

1. The User selects profile management from the account menu.
2. The system displays the stored full name, permitted role-specific fields, password-change option and optional profile picture.
{Select Activity}
3. While the User has an activity to perform:
3.1. If Edit Profile Details is selected, perform subflow S1: Edit Profile Details.
3.2. If Change Password is selected, perform subflow S2: Change Password.
3.3. If Update Profile Picture is selected, perform subflow S3: Update Profile Picture.
4. The User leaves the view when no further activity is required.
5. The use case ends.

### Subflows

#### S1: Edit Profile Details

{Edit Profile Details}
1. The system displays the current full name and the fields available to the User's role.
2. The User edits the full name; a Seller may also edit bio and preferred meet-up locations.
{Confirm Profile Changes}
3. The User re-enters the current password and confirms.
4. The system verifies re-authentication and field validity, saves the changes and confirms the result.
5. The flow of events resumes at {Select Activity}.

#### S2: Change Password

{Change Password}
1. The User enters the current password, a new password and confirmation.
{Validate New Password}
2. The system checks re-authentication, password strength and confirmation equality and shows strength feedback.
3. The User confirms; the system stores the new passwordHash and ends the current session.
4. The use case ends.

#### S3: Update Profile Picture

{Update Profile Picture}
1. The User selects a JPG/PNG picture or removes the existing picture.
{Validate Profile Picture}
2. The system checks configured format/size limits and previews the image.
3. The User re-authenticates and confirms; the system updates profilePicture and confirms.
4. The flow of events resumes at {Select Activity}.

### Alternative Flows

#### A1: Reject Invalid Profile

At {Confirm Profile Changes} if re-authentication fails or a mandatory field is blank:
1. The system explains the failure and preserves the stored profile.
2. The flow of events resumes at {Select Activity}.

#### A2: Reject Invalid Password

At {Validate New Password} if the password is weak or confirmation does not match:
1. The system identifies the unmet rules and does not change the password or session.
2. The flow of events resumes at {Select Activity}.

#### A3: Reject Invalid Picture

At {Validate Profile Picture} if the image format or size is invalid:
1. The system rejects the upload and keeps the previous picture.
2. The flow of events resumes at {Select Activity}.

#### A4: Cancel Unconfirmed Activity

At any time before confirmation, if the actor cancels a pending activity before its change is confirmed:
1. The system discards only the unconfirmed change and retains previously saved data, including any auto-saved draft.
2. The flow of events resumes at {Select Activity}.

### Postconditions

- Confirmed valid changes are stored; unrelated fields remain unchanged.
- A successful password change invalidates the current session; a rejected/cancelled change is not saved.

### Special Requirements

- Shared requirements G1-G5 apply where relevant.
- Profile picture upload is optional.
- Username and role are not editable through this use case.

**Related domain classes:** User, Buyer, Seller, Admin.

---

## UC-03: Manage Notifications

### Brief Description

Read, search and organize notifications delivered to the account.

### Use-case Diagram

```text
User -- (Manage Notifications)
```

**Participating actors:** User (Buyer, Seller or Admin).

### Preconditions

- The User has an authenticated, active account.

### Basic Flow

1. The User opens the account's notification board.
2. The system displays categorized, timestamped notifications, urgent items and the unread count, with search and organization controls.
{Select Activity}
3. While the User has an activity to perform:
3.1. If Read and Filter Notifications is selected, perform subflow S1: Read and Filter Notifications.
3.2. If Archive or Delete Notifications is selected, perform subflow S2: Archive or Delete Notifications.
4. The User leaves the view when no further activity is required.
5. The use case ends.

### Subflows

#### S1: Read and Filter Notifications

{Read and Filter Notifications}
1. The system displays timestamps, categories, urgent items first and the unread count.
2. The User selects category/date/priority filters or a search phrase and opens a notification.
3. The system displays its full message and related object context and records the selected notification as read.
4. The flow of events resumes at {Select Activity}.

#### S2: Archive or Delete Notifications

{Archive or Delete Notifications}
1. The User selects notifications belonging to the account and chooses archive or delete.
{Confirm Notification Removal}
2. The system requests confirmation for deletion.
3. The User confirms; the system applies the action and refreshes the list and unread count.
4. The flow of events resumes at {Select Activity}.

### Alternative Flows

#### A1: Show No Matching Notifications

At {Read and Filter Notifications} if no notification matches the selected filters:
1. The system displays an empty result and offers to clear the filters.
2. The flow of events resumes at {Select Activity}.

#### A2: Retain Notifications

At {Confirm Notification Removal} if the User cancels deletion:
1. The system preserves the selected notifications.
2. The flow of events resumes at {Select Activity}.

#### A3: Cancel Unconfirmed Activity

At any time before confirmation, if the actor cancels a pending activity before its change is confirmed:
1. The system discards only the unconfirmed change and retains previously saved data, including any auto-saved draft.
2. The flow of events resumes at {Select Activity}.

### Postconditions

- Confirmed read/archive/delete changes affect only the User's notifications; the unread badge reflects the remaining unread records.

### Special Requirements

- Shared requirements G1-G5 apply where relevant.
- Notification delivery and due-date reminders continue when the recipient is logged out.
- A deleted/removed source object may be shown as retained history; never expose another recipient's notification.

**Related domain classes:** User, Notification.

---

## UC-04: Register as Buyer

### Brief Description

Create a Buyer account using the globally unique username and the required registration details.

### Use-case Diagram

```text
Buyer -- (Register as Buyer)
```

**Participating actors:** Buyer (prospective account holder).

### Preconditions

- The public Buyer registration interface is available.

### Basic Flow

1. A prospective Buyer opens the Buyer registration form.
2. The system requests username, full name, password and confirmation, and offers the optional residence hall/off-campus field.
{Enter Details}
3. Perform subflow S1: Register Buyer Account.
4. The system displays the successful result.
5. The use case ends.

### Subflows

#### S1: Register Buyer Account

{Register Buyer Account}
1. The Buyer enters a username, full name, password and password confirmation; residence hall/off-campus is optional.
{Validate Buyer Registration}
2. The system checks global username uniqueness, nonblank full name, password strength and confirmation equality.
3. The Buyer confirms; the system creates the Buyer with role BUYER, records createdAt and displays success.
4. The subflow returns to Basic Flow step 4.

### Alternative Flows

#### A1: Reject Duplicate Username

At {Validate Buyer Registration} if the username already exists for a Buyer, Seller or Admin:
1. The system requests a different username and preserves non-secret entered details.
2. The flow of events resumes at {Enter Details}.

#### A2: Correct Registration Details

At {Validate Buyer Registration} if the full name is blank, the password fails the G2 strength rules or confirmation differs:
1. The system identifies the invalid fields; no account is created.
2. The flow of events resumes at {Enter Details}.

### Postconditions

- Success: an ACTIVE Buyer account with a passwordHash exists and confirmation is shown.
- Failure/cancellation: no partial Buyer account is created.

### Special Requirements

- Shared requirements G1-G5 apply where relevant.
- Apply global username uniqueness atomically, including simultaneous registration attempts.
- Email and profile picture are optional; do not introduce additional mandatory registration fields.

**Related domain classes:** User, Buyer.

---

## UC-05: View Listings

### Brief Description

Browse approved marketplace listings, inspect details and find suitable items using search, filters, previews and recommendations.

### Use-case Diagram

```text
Buyer -- (View Listings)
```

**Participating actors:** Buyer.

### Preconditions

- The Buyer has an authenticated, active account.

### Basic Flow

1. The Buyer opens the marketplace browse view.
2. The system displays approved listing cards, their availability, search/filter controls, previews and recommended items.
{Select Activity}
3. While the Buyer has an activity to perform:
3.1. If Search and Filter Listings is selected, perform subflow S1: Search and Filter Listings.
3.2. If Preview and Open Listing Details is selected, perform subflow S2: Preview and Open Listing Details.
3.3. If View Recommendations is selected, perform subflow S3: View Recommendations.
3.4. If Inspect Seller Reviews is selected, perform subflow S4: Inspect Seller Reviews.
4. The Buyer leaves the view when no further activity is required.
5. The use case ends.

### Subflows

#### S1: Search and Filter Listings

{Search and Filter Listings}
1. The system displays approved, non-deleted marketplace cards with title, seller, category, type, applicable price, condition, meet-up location, date, availability, primary photo, rating and verification badge.
2. The Buyer searches by title/seller and filters category, type, price, condition or location.
3. The system displays matching listings and visibly marks reserved/sold/lent/given items as unavailable.
4. The flow of events resumes at {Select Activity}.

#### S2: Preview and Open Listing Details

{Preview and Open Listing Details}
1. The Buyer previews a card; the system shows photos and key information without leaving the grid.
2. The Buyer opens the listing detail.
3. The system increments viewCount and displays all photos (up to six), description, fields, seller reputation, status, chat/favourite/report controls and type-appropriate actions.
4. The flow of events resumes at {Select Activity}.

#### S3: View Recommendations

{View Recommendations}
1. The Buyer requests or views suggested items.
2. The system ranks eligible items using listing popularity such as offer counts and displays the recommendations.
3. The Buyer may open a recommendation as a listing detail.
4. The flow of events resumes at {Select Activity}.

#### S4: Inspect Seller Reviews

{Inspect Seller Reviews}
1. The Buyer opens the Seller's public reputation view from a listing.
2. The system displays visible reviews and replies, with most-recent or most-helpful ordering.
3. The Buyer may mark a review helpful; the system records a valid nonduplicate vote and refreshes helpfulCount.
4. The flow of events resumes at {Select Activity}.

### Alternative Flows

#### A1: Show Empty Search

At {Search and Filter Listings} if no listing matches the current criteria:
1. The system displays an empty result and allows the Buyer to change or clear filters.
2. The flow of events resumes at {Select Activity}.

#### A2: Handle Unavailable Listing

At {Preview and Open Listing Details} if the listing becomes unavailable, removed or deleted before an action:
1. The system refreshes the status and disables transaction actions; retained history remains accessible only where authorized.
2. The flow of events resumes at {Select Activity}.

#### A3: Cancel Unconfirmed Activity

At any time before confirmation, if the actor cancels a pending activity before its change is confirmed:
1. The system discards only the unconfirmed change and retains previously saved data, including any auto-saved draft.
2. The flow of events resumes at {Select Activity}.

### Postconditions

- Viewed data is displayed without changing transaction ownership; each opened detail increments that Listing's viewCount once.

### Special Requirements

- Shared requirements G1-G5 apply where relevant.
- Every successful opening of a listing detail increments viewCount once, including repeated openings by the same Buyer in the same session or on the same day and openings from browse, favourites, following or My Deals. The count is per opening, not per unique Buyer/day/session. Preview cards and Seller/Admin previews do not increment it; one opening does not create duplicate timed view-log entries.
- Only currently available items accept new requests; popularity is one permitted recommendation strategy.

**Related domain classes:** Buyer, Seller, Listing, Photo, Category, Rating.

---

## UC-06: Chat

### Brief Description

Exchange private, searchable messages and formal sale or lending proposals in the listing's shared Buyer-Seller conversation.

### Use-case Diagram

```text
Buyer -- (Chat)
Seller -- (Chat)
```

**Participating actors:** Buyer, Seller.

### Preconditions

- The actor has an authenticated, active Buyer or Seller account.
- A Buyer can access the selected Listing, or a Seller owns the Listing associated with an existing Buyer conversation. A Buyer does not need an existing ChatThread to initiate chat.

### Basic Flow

1. The Buyer opens Chat from an accessible Listing, or the Seller opens a selected Buyer's conversation for an owned Listing.
2. The system retrieves the unique ChatThread for that Buyer and Listing, or atomically creates it with the Listing's Seller on the Buyer's first entry. It displays the shared history and the text, formal-proposal and search activities permitted for the participating actor.
{Select Activity}
3. While the participating actor has an activity to perform:
3.1. If Send Text Message is selected, perform subflow S1: Send Text Message.
3.2. If Send Formal Proposal is selected, perform subflow S2: Send Formal Proposal.
3.3. If Search Conversation is selected, perform subflow S3: Search Conversation.
4. The participating Buyer or Seller leaves the conversation when no further activity is required.
5. The use case ends.

### Subflows

#### S1: Send Text Message

{Send Text Message}
1. The actor views the conversation opened at entry; the system uses that same ChatThread and its retained history.
2. The actor writes a nonblank message.
{Send Chat Message}
3. The system verifies membership, stores the text message, updates lastMessageAt and notifies the other participant.
4. The flow of events resumes at {Select Activity}.

#### S2: Send Formal Proposal

{Send Formal Proposal}
1. The actor selects the formal proposal action available for the listing type and role.
2. A Buyer enters a sale amount or lending dates; a Seller enters a counter to an existing eligible request.
{Validate Chat Proposal}
3. The system validates availability, amount/dates and applicable limits, and displays a confirmation with location and warnings.
4. The actor confirms; the system records the Offer/BorrowRequest or counter plus an immutable formal message snapshot and notifies the other participant.
5. The flow of events resumes at {Select Activity}.

#### S3: Search Conversation

{Search Conversation}
1. The actor supplies a search phrase.
2. The system searches retained messages within the authorized conversation and displays matching entries with timestamps.
3. The flow of events resumes at {Select Activity}.

### Alternative Flows

#### A1: Reject Unauthorized Message

At {Send Chat Message} if the session is no longer authorized for this conversation:
1. The system rejects the operation without storing a message or exposing conversation data.
2. The use case ends.

#### A2: Reject Invalid Proposal

At {Validate Chat Proposal} if the terms, listing availability, request state or limits are invalid:
1. The system explains the problem and stores no proposal or formal message.
2. The flow of events resumes at {Select Activity}.

#### A3: Cancel Unconfirmed Activity

At any time before confirmation, if the actor cancels a pending activity before its change is confirmed:
1. The system discards only the unconfirmed change and retains previously saved data, including any auto-saved draft.
2. The flow of events resumes at {Select Activity}.

### Postconditions

- Successful messages and proposal snapshots are retained with their sender and time; unrelated conversations remain private.

### Special Requirements

- Shared requirements G1-G5 apply where relevant.
- One Buyer and one Listing identify a single lifetime ChatThread. Only that conversation's Buyer and Seller can send/read messages.
- Creating a conversation requires no prior Offer, BorrowRequest or Claim; concurrent first entries create only one thread, and later entries reuse it.
- Snapshots are immutable; updating current counter fields must not rewrite old message content.

**Related domain classes:** ChatThread, ChatMessage, Buyer, Seller, Listing, Offer, BorrowRequest, Notification.

---

## UC-07: Make Offer

### Brief Description

Submit and manage current sale offers, respond to seller counter-offers, and confirm completion of accepted purchases; completed purchase history is viewed in UC-13.

### Use-case Diagram

```text
Buyer -- (Make Offer)
```

**Participating actors:** Buyer.

### Preconditions

- The Buyer has an authenticated, active account.
- The sale listing or the Buyer's related sale request/deal is accessible.

### Basic Flow

1. The Buyer selects a sale listing, an existing offer or a purchased Deal from listing details or the shared My Deals screen.
2. The system displays the selected sale context, offer status and latest counter, together with the submission, withdrawal and completion activities currently permitted.
{Select Activity}
3. While the Buyer has an activity to perform:
3.1. If Submit Sale Offer is selected, perform subflow S1: Submit Sale Offer.
3.2. If Review and Answer Counter Offer is selected, perform subflow S2: Review and Answer Counter Offer.
3.3. If Withdraw Pending Offer is selected, perform subflow S3: Withdraw Pending Offer.
3.4. If Complete Purchase is selected, perform subflow S4: Complete Purchase.
4. The Buyer leaves the view when no further activity is required.
5. The use case ends.

### Subflows

#### S1: Submit Sale Offer

{Submit Sale Offer}
1. The Buyer selects a SELL listing and enters a proposed nonnegative price.
{Validate Sale Offer}
2. The system checks LIVE availability and the Buyer's open-offer limit and shows item, amount, meet-up location and warnings.
3. The Buyer confirms; the system creates a PENDING Offer, appends its formal message in the unique conversation and notifies the Seller.
4. The flow of events resumes at {Select Activity}.

#### S2: Review and Answer Counter Offer

{Review and Answer Counter Offer}
1. The system displays the Buyer's offers, statuses, latest counterPrice and conversation.
2. The Buyer may search or filter current requests and deals by item title, category or status; the system refreshes the matching records.
{Answer Sale Counter}
3. The Buyer accepts the latest seller counter after reviewing the final details.
4. The system rechecks availability, freezes the accepted amount, marks the Offer ACCEPTED, creates a BOUGHT Deal, marks the Listing SOLD and notifies the Seller.
5. The flow of events resumes at {Select Activity}.

#### S3: Withdraw Pending Offer

{Withdraw Pending Offer}
1. The Buyer selects an owned PENDING or COUNTERED Offer and confirms withdrawal.
{Withdraw Sale Offer}
2. The system marks only that Offer WITHDRAWN and notifies the Seller; an unrelated transaction's occupancy is unchanged.
3. The flow of events resumes at {Select Activity}.

#### S4: Complete Purchase

{Complete Purchase}
1. The Buyer selects an owned ACTIVE BOUGHT Deal and confirms that the purchase is complete.
{Complete Purchase}
2. The system sets the Deal to COMPLETED, records completeDate, notifies the Seller and prompts the Buyer to rate the Seller.
3. The flow of events resumes at {Select Activity}.

### Alternative Flows

#### A1: Reject Unavailable or Excess Offer

At {Validate Sale Offer} if the item is unavailable or the configured open-offer limit is reached:
1. The system displays the current status or limit and creates no Offer.
2. The flow of events resumes at {Select Activity}.

#### A2: Decline Seller Counter

At {Answer Sale Counter} if the Buyer rejects the counter instead of accepting it:
1. The system marks the unaccepted Offer WITHDRAWN and notifies the Seller; no Deal is created.
2. The flow of events resumes at {Select Activity}.

#### A3: Handle Changed Transaction

At {Answer Sale Counter} if another request wins or the counter has changed before confirmation:
1. The system rejects the stale acceptance, displays current terms/status and creates no duplicate Deal.
2. The flow of events resumes at {Select Activity}.

#### A4: Reject Ineligible Completion

At {Complete Purchase} if the Deal does not belong to the Buyer or is already completed/cancelled:
1. The system rejects a new completion and shows the current status without duplicating timestamps or notifications.
2. The flow of events resumes at {Select Activity}.

#### A5: Cancel Unconfirmed Activity

At any time before confirmation, if the actor cancels a pending activity before its change is confirmed:
1. The system discards only the unconfirmed change and retains previously saved data, including any auto-saved draft.
2. The flow of events resumes at {Select Activity}.

### Postconditions

- A confirmed offer/counter response is recorded, or a purchased Deal becomes COMPLETED.
- Rejected/cancelled actions do not create a Deal; historical requests remain available.

### Special Requirements

- Shared requirements G1-G5 apply where relevant.
- Submission, acceptance and count checks must withstand concurrent actions.
- Default open-offer limit: 5 (configurable); each accepted request creates at most one Deal.

**Related domain classes:** Buyer, Listing, Offer, Deal, ChatThread, ChatMessage, Notification.

---

## UC-08: Manage Borrow

### Brief Description

Submit and manage current borrow requests and active loans, answer lending counters, withdraw pending requests and return borrowed items; returned-loan history is viewed in UC-13.

### Use-case Diagram

```text
Buyer -- (Manage Borrow)
```

**Participating actors:** Buyer.

### Preconditions

- The Buyer has an authenticated, active account.
- The lending listing or the Buyer's related BorrowRequest/Deal is accessible.

### Basic Flow

1. The Buyer selects a lending listing, a BorrowRequest or a borrowed Deal from listing details or the shared My Deals screen.
2. The system displays the proposed or accepted dates, current state and due date, with the request, counter-response, withdrawal or self-return activities currently permitted.
{Select Activity}
3. While the Buyer has an activity to perform:
3.1. If Submit Borrow Request is selected, perform subflow S1: Submit Borrow Request.
3.2. If Review and Answer Borrow Counter is selected, perform subflow S2: Review and Answer Borrow Counter.
3.3. If Withdraw Borrow Request is selected, perform subflow S3: Withdraw Borrow Request.
3.4. If Return Borrowed Item is selected, perform subflow S4: Return Borrowed Item.
4. The Buyer leaves the view when no further activity is required.
5. The use case ends.

### Subflows

#### S1: Submit Borrow Request

{Submit Borrow Request}
1. The Buyer selects a LEND listing and proposes startDate and endDate.
{Validate Borrow Dates}
2. The system validates future timing, start before end, configured minimum/maximum duration, listing lendingDuration and active-borrow limits, then shows confirmation details.
3. The Buyer confirms; the system records a PENDING BorrowRequest, appends a formal date snapshot and notifies the Seller.
4. The flow of events resumes at {Select Activity}.

#### S2: Review and Answer Borrow Counter

{Review and Answer Borrow Counter}
1. The system displays the Buyer's request/deal statuses, due dates and seller-proposed counter dates.
2. The Buyer may search or filter current requests and deals by item title, category or status; the system refreshes the matching records.
{Answer Borrow Counter}
3. The Buyer confirms acceptance of the latest proposed lending period.
4. The system revalidates availability and limits, marks the request APPROVED, creates an ACTIVE BORROWED Deal and reserves the listing (LENT when the period starts).
5. The flow of events resumes at {Select Activity}.

#### S3: Withdraw Borrow Request

{Withdraw Borrow Request}
1. The Buyer selects an owned PENDING or COUNTERED request and confirms withdrawal.
2. The system sets that request to WITHDRAWN and notifies the Seller; the Buyer's active-borrow count is unchanged.
3. The flow of events resumes at {Select Activity}.

#### S4: Return Borrowed Item

{Return Borrowed Item}
1. The Buyer selects an owned ACTIVE BORROWED Deal before its due date and chooses self-return.
{Confirm Borrow Return}
2. The Buyer confirms; the system sets RETURNED and completeDate, releases this Deal's occupancy, restores LIVE only if the listing/seller remain eligible and notifies the Seller.
3. The flow of events resumes at {Select Activity}.

### Alternative Flows

#### A1: Correct Invalid Borrow Dates

At {Validate Borrow Dates} if the dates or duration violate the configured limits or the active-borrow limit is reached:
1. The system explains the violated rule and saves no request.
2. The flow of events resumes at {Select Activity}.

#### A2: Reject Stale Borrow Counter

At {Answer Borrow Counter} if the terms have changed or the item/borrowing quota is no longer available:
1. The system rejects the acceptance and displays current terms; no Deal is created.
2. The flow of events resumes at {Select Activity}.

#### A3: Observe Automatic Return

At {Confirm Borrow Return} if the borrowing period has already expired or background return has already completed:
1. The system presents the effective returned status, processes any overdue return once and does not duplicate the return.
2. The flow of events resumes at {Select Activity}.

#### A4: Cancel Unconfirmed Activity

At any time before confirmation, if the actor cancels a pending activity before its change is confirmed:
1. The system discards only the unconfirmed change and retains previously saved data, including any auto-saved draft.
2. The flow of events resumes at {Select Activity}.

### Postconditions

- A valid request/counter response is recorded; a returned borrowed Deal is RETURNED with completeDate.
- Due reminders and automatic return continue independently of the Buyer's session.

### Special Requirements

- Shared requirements G1-G5 apply where relevant.
- Normal minimum 2 hours; testing minimum 5 seconds; maximum 30 days, bounded by Listing.lendingDuration (documented configurable defaults).
- Default active-borrow limit is 5, checked at acceptance; background reminders and return catch-up run while the Buyer is offline.

**Related domain classes:** Buyer, Listing, BorrowRequest, Deal, ChatThread, ChatMessage, Notification.

---

## UC-09: Claim Giveaway

### Brief Description

Submit and manage current giveaway claims, withdraw unaccepted claims and confirm receipt after acceptance; completed giveaway history is viewed in UC-13.

### Use-case Diagram

```text
Buyer -- (Claim Giveaway)
```

**Participating actors:** Buyer.

### Preconditions

- The Buyer has an authenticated, active account.
- The giveaway listing or the Buyer's related Claim/Deal is accessible.

### Basic Flow

1. The Buyer selects a giveaway listing, an existing Claim or a received Deal from listing details or the shared My Deals screen.
2. The system displays availability, claim/receipt status and meet-up details, with the claim, withdrawal or receipt-confirmation activities currently permitted.
{Select Activity}
3. While the Buyer has an activity to perform:
3.1. If Submit Giveaway Claim is selected, perform subflow S1: Submit Giveaway Claim.
3.2. If Review or Withdraw Claim is selected, perform subflow S2: Review or Withdraw Claim.
3.3. If Confirm Item Receipt is selected, perform subflow S3: Confirm Item Receipt.
4. The Buyer leaves the view when no further activity is required.
5. The use case ends.

### Subflows

#### S1: Submit Giveaway Claim

{Submit Giveaway Claim}
1. The Buyer selects a GIVEAWAY listing and reviews item and meet-up details.
{Confirm Giveaway Claim}
2. The Buyer confirms; the system checks LIVE availability and records the first successful PENDING Claim while reserving the Listing.
3. The system confirms the reservation, ensures the shared conversation exists and notifies the Seller.
4. The flow of events resumes at {Select Activity}.

#### S2: Review or Withdraw Claim

{Review or Withdraw Claim}
1. The system displays the Buyer's claim status and any accepted received Deal.
2. The Buyer may search or filter current requests and deals by item title, category or status; the system refreshes the matching records.
{Withdraw Giveaway Claim}
3. The Buyer confirms withdrawal of an owned PENDING Claim.
4. The system sets WITHDRAWN, releases only this Claim's reservation and restores LIVE only if no other valid occupancy or removal prevents it.
5. The flow of events resumes at {Select Activity}.

#### S3: Confirm Item Receipt

{Confirm Item Receipt}
1. The Buyer selects an owned ACTIVE RECEIVED Deal and confirms receipt.
{Complete Giveaway Receipt}
2. The system records COMPLETED and completeDate, keeps the Listing GIVEN, notifies the Seller and prompts for a rating.
3. The flow of events resumes at {Select Activity}.

### Alternative Flows

#### A1: Reject Competing Claim

At {Confirm Giveaway Claim} if another claim or removal has made the item unavailable:
1. The system reports that the item is no longer available and creates no Claim or Deal.
2. The flow of events resumes at {Select Activity}.

#### A2: Reject Changed Claim

At {Withdraw Giveaway Claim} if the Seller has already accepted or declined the claim:
1. The system shows the current state and does not withdraw an accepted Deal.
2. The flow of events resumes at {Select Activity}.

#### A3: Reject Invalid Receipt

At {Complete Giveaway Receipt} if the Deal is not owned by the Buyer or is no longer ACTIVE:
1. The system rejects the action and shows the existing state without duplicating completion.
2. The flow of events resumes at {Select Activity}.

#### A4: Cancel Unconfirmed Activity

At any time before confirmation, if the actor cancels a pending activity before its change is confirmed:
1. The system discards only the unconfirmed change and retains previously saved data, including any auto-saved draft.
2. The flow of events resumes at {Select Activity}.

### Postconditions

- A winning pending claim uniquely reserves the Listing; an accepted claim yields a RECEIVED Deal.
- A confirmed receipt sets COMPLETED and completeDate; failed competing claims create no reservation.

### Special Requirements

- Shared requirements G1-G5 apply where relevant.
- Only the first concurrent valid claim succeeds; reservation and request creation succeed or fail together.
- GIVEAWAY never accepts sale Offers or BorrowRequests.

**Related domain classes:** Buyer, Listing, Claim, Deal, ChatThread, Notification.

---

## UC-10: Manage Favorites & BookMark

### Brief Description

Save or remove favourite listings and preferred categories and revisit saved items.

### Use-case Diagram

```text
Buyer -- (Manage Favorites & BookMark)
```

**Participating actors:** Buyer.

### Preconditions

- The Buyer has an authenticated, active account.

### Basic Flow

1. The Buyer opens My Favourites or the preferred-category bookmarks view.
2. The system displays saved listings with their current availability and the categories already bookmarked by the Buyer.
{Select Activity}
3. While the Buyer has an activity to perform:
3.1. If Manage Favourite Listings is selected, perform subflow S1: Manage Favourite Listings.
3.2. If Manage Category Bookmarks is selected, perform subflow S2: Manage Category Bookmarks.
4. The Buyer leaves the view when no further activity is required.
5. The use case ends.

### Subflows

#### S1: Manage Favourite Listings

{Manage Favourite Listings}
1. The system displays the Buyer's favourites and the current availability of each item.
2. The Buyer adds/removes a listing from favourites or opens a saved listing.
3. The system updates only the Buyer's favourite association or displays the selected detail with its current status.
4. The flow of events resumes at {Select Activity}.

#### S2: Manage Category Bookmarks

{Manage Category Bookmarks}
1. The system displays predefined categories and the Buyer's existing bookmarks.
2. The Buyer selects or clears category bookmarks.
3. The system updates the Buyer-Category associations and shows related accessible listings.
4. The flow of events resumes at {Select Activity}.

### Alternative Flows

#### A1: Handle Removed Favourite

At {Manage Favourite Listings} if a saved listing has been taken down or soft-deleted:
1. The system shows the unavailable state, blocks transaction actions and permits removal from favourites.
2. The flow of events resumes at {Select Activity}.

#### A2: Ignore Repeated Save

At {Manage Favourite Listings} if the listing is already a favourite:
1. The system keeps one association and confirms that the item is already saved.
2. The flow of events resumes at {Select Activity}.

#### A3: Cancel Unconfirmed Activity

At any time before confirmation, if the actor cancels a pending activity before its change is confirmed:
1. The system discards only the unconfirmed change and retains previously saved data, including any auto-saved draft.
2. The flow of events resumes at {Select Activity}.

### Postconditions

- The selected Buyer-Listing favourites and Buyer-Category bookmarks reflect confirmed choices without duplicate links.

### Special Requirements

- Shared requirements G1-G5 apply where relevant.
- Favourites save listings; bookmarks save categories. They are distinct associations.

**Related domain classes:** Buyer, Listing, Category.

---

## UC-11: Manage Following

### Brief Description

Follow or unfollow sellers and view their existing and future accessible listings.

### Use-case Diagram

```text
Buyer -- (Manage Following)
```

**Participating actors:** Buyer.

### Preconditions

- The Buyer has an authenticated, active account.

### Basic Flow

1. The Buyer opens a Seller profile, the followed-sellers list or the dedicated following feed.
2. The system displays the current follow relationship and the accessible listings associated with followed sellers.
{Select Activity}
3. While the Buyer has an activity to perform:
3.1. If Follow or Unfollow Seller is selected, perform subflow S1: Follow or Unfollow Seller.
3.2. If View Following Feed is selected, perform subflow S2: View Following Feed.
4. The Buyer leaves the view when no further activity is required.
5. The use case ends.

### Subflows

#### S1: Follow or Unfollow Seller

{Follow or Unfollow Seller}
1. The system displays a Seller profile or the Buyer's followed sellers.
2. The Buyer follows or unfollows a Seller.
3. The system adds/removes only that Buyer-Seller link and confirms the result.
4. The flow of events resumes at {Select Activity}.

#### S2: View Following Feed

{View Following Feed}
1. The Buyer opens the dedicated following feed.
2. The system displays existing accessible listings from followed sellers with current availability.
3. The Buyer opens an item; the system displays its detail.
4. The flow of events resumes at {Select Activity}.

### Alternative Flows

#### A1: Handle Inactive Seller

At {Follow or Unfollow Seller} if the Seller account is unavailable or deleted:
1. The system prevents a new follow and permits removing an existing follow.
2. The flow of events resumes at {Select Activity}.

#### A2: Show Empty Following Feed

At {View Following Feed} if no sellers are followed or they have no accessible listings:
1. The system displays an empty feed and explains how to follow sellers.
2. The flow of events resumes at {Select Activity}.

#### A3: Cancel Unconfirmed Activity

At any time before confirmation, if the actor cancels a pending activity before its change is confirmed:
1. The system discards only the unconfirmed change and retains previously saved data, including any auto-saved draft.
2. The flow of events resumes at {Select Activity}.

### Postconditions

- The Buyer-Seller following links are updated; new listing notifications use the current following choices.

### Special Requirements

- Shared requirements G1-G5 apply where relevant.
- Notify followers when a Seller's new listing first becomes publicly available; do not expose pending submissions.

**Related domain classes:** Buyer, Seller, Listing, Notification.

---

## UC-12: Rate Seller

### Brief Description

Submit one rating and review for the seller of a completed purchase, returned loan or received giveaway.

### Use-case Diagram

```text
Buyer -- (Rate Seller)
```

**Participating actors:** Buyer.

### Preconditions

- The Buyer has an authenticated, active account.
- The selected Deal belongs to the Buyer and has status COMPLETED or RETURNED.

### Basic Flow

1. The Buyer selects the rating action for an owned completed or returned Deal.
2. The system identifies the Deal and its Seller and displays the rating form or any existing review.
{Enter Details}
3. Perform subflow S1: Submit Seller Rating.
4. The system displays the successful result.
5. The use case ends.

### Subflows

#### S1: Submit Seller Rating

{Submit Seller Rating}
1. The system displays the completed Deal and the correct Seller.
2. The Buyer enters a score from 1 to 5, a review and the anonymous-display choice.
{Validate Seller Rating}
3. The system checks eligibility, score range and the absence of an existing Rating, then displays the review for confirmation.
4. The Buyer confirms; the system records the Rating, preserves the internal Buyer identity, notifies the Seller and refreshes visible reputation.
5. The subflow returns to Basic Flow step 4.

### Alternative Flows

#### A1: Reject Duplicate or Ineligible Rating

At {Validate Seller Rating} if a rating already exists or the Deal is not an eligible owned completed Deal:
1. The system explains the restriction and shows the existing review/status; no additional Rating is stored.
2. The use case ends.

#### A2: Correct Invalid Score

At {Validate Seller Rating} if the score is outside 1 to 5 or required review content is invalid:
1. The system requests valid review details without saving a Rating.
2. The flow of events resumes at {Enter Details}.

### Postconditions

- Success: one Rating links the Deal, its Buyer and its Seller; the Seller receives a notification and the average rating is refreshed.
- Rejected/cancelled submission does not create a Rating.

### Special Requirements

- Shared requirements G1-G5 apply where relevant.
- An anonymous review remains traceable to its Buyer internally.
- Public review views support most-recent/most-helpful sorting; helpful voting updates the stored/cache count without duplicate votes.

**Related domain classes:** Buyer, Seller, Deal, Rating, Notification.

---

## UC-13: View My Deals History

### Brief Description

Inspect completed deal history through the unified My Deals screen, export history and inspect deal trends and earned milestones.

### Use-case Diagram

```text
Buyer -- (View My Deals History)
```

**Participating actors:** Buyer.

### Preconditions

- The Buyer has an authenticated, active account.

### Basic Flow

1. The Buyer opens the history view within the shared My Deals screen.
2. The system displays a unified overview of all the Buyer's current offers, borrow requests, claims, active Deals and past completed Deals, with title/category/status filters, due dates for borrowed items, and access to each record's listing and chat; the history view also offers history filters, export and insights.
{Select Activity}
3. While the Buyer has an activity to perform:
3.1. If Search Completed Deals is selected, perform subflow S1: Search Completed Deals.
3.2. If Export Deal History is selected, perform subflow S2: Export Deal History.
3.3. If View Trends and Achievements is selected, perform subflow S3: View Trends and Achievements.
4. The Buyer leaves the view when no further activity is required.
5. The use case ends.

### Subflows

#### S1: Search Completed Deals

{Search Completed Deals}
1. The system displays completed/returned deals with item title, Seller, deal date, bought/borrowed/received type and outcome.
2. The Buyer searches or filters by date range, category or Seller.
3. The system displays matching records; an opened record exposes its retained listing and the same historical conversation.
4. The flow of events resumes at {Select Activity}.

#### S2: Export Deal History

{Export Deal History}
1. The Buyer chooses PDF or CSV and the desired date/filter range.
{Export Buyer History}
2. The system produces a downloadable export containing only the authorized filtered records.
3. The flow of events resumes at {Select Activity}.

#### S3: View Trends and Achievements

{View Trends and Achievements}
1. The Buyer selects history insights or milestones.
2. The system displays deals per month, active categories and badges derived from completed-deal milestones.
3. The flow of events resumes at {Select Activity}.

### Alternative Flows

#### A1: Show No Historical Deals

At {Search Completed Deals} if no completed Deal matches the selected criteria:
1. The system displays an empty result and permits filter changes.
2. The flow of events resumes at {Select Activity}.

#### A2: Handle Export Failure

At {Export Buyer History} if the export cannot be generated:
1. The system reports the failure without changing records and permits another attempt.
2. The flow of events resumes at {Select Activity}.

#### A3: Cancel Unconfirmed Activity

At any time before confirmation, if the actor cancels a pending activity before its change is confirmed:
1. The system discards only the unconfirmed change and retains previously saved data, including any auto-saved draft.
2. The flow of events resumes at {Select Activity}.

### Postconditions

- Only the Buyer's own current overview and history are displayed; exports contain the selected completed-history records. Browsing and charting do not change deal outcomes.

### Special Requirements

- Shared requirements G1-G5 apply where relevant.
- The shared My Deals overview combines current offers, borrow requests, claims, active Deals and past completed Deals. Every record provides listing-detail and chat access; active borrowed records show the due date and offer self-return. Transaction changes are specified within Make Offer, Manage Borrow and Claim Giveaway.
- Historical access survives listing/account soft deletion without exposing other users' records.

**Related domain classes:** Buyer, Offer, BorrowRequest, Claim, Deal, Listing, Seller, Category, ChatThread.

---

## UC-14: Report Listing

### Brief Description

Report an accessible listing for administrator moderation.

### Use-case Diagram

```text
Buyer -- (Report Listing)
```

**Participating actors:** Buyer.

### Preconditions

- The Buyer has an authenticated, active account.
- The target Listing is accessible to the Buyer.

### Basic Flow

1. The Buyer selects Report Listing on an accessible listing detail.
2. The system identifies the target listing and displays the report-reason and confirmation fields.
{Enter Details}
3. Perform subflow S1: Submit Listing Report.
4. The system displays the successful result.
5. The use case ends.

### Subflows

#### S1: Submit Listing Report

{Submit Listing Report}
1. The system displays the selected Listing and asks for a report reason.
2. The Buyer enters a nonblank reason.
{Confirm Listing Report}
3. The Buyer confirms; the system validates the target, records the PENDING Report and notifies administrators.
4. The subflow returns to Basic Flow step 4.

### Alternative Flows

#### A1: Correct Empty Report Reason

At {Confirm Listing Report} if the report reason is blank:
1. The system asks for a reason and stores no Report.
2. The flow of events resumes at {Enter Details}.

#### A2: Handle Unavailable Report Target

At {Confirm Listing Report} if the target is no longer accessible:
1. The system explains that the report cannot be submitted and makes no change.
2. The use case ends.

### Postconditions

- Success: a PENDING Report has exactly one Listing target and the submitting Buyer; administrators receive a notification.
- No Listing status changes merely because a report is submitted.

### Special Requirements

- Shared requirements G1-G5 apply where relevant.
- Every Report targets exactly one Listing or Rating. This use case creates Listing reports. Reporting is separate from administrator removal; no automatic takedown is implied.

**Related domain classes:** Buyer, Listing, Report, Admin, Notification.

---

## UC-15: Register as Seller

### Brief Description

Create a Seller account with required identity credentials and optional seller profile details.

### Use-case Diagram

```text
Seller -- (Register as Seller)
```

**Participating actors:** Seller (prospective account holder).

### Preconditions

- The public Seller registration interface is available.

### Basic Flow

1. A prospective Seller opens the Seller registration form.
2. The system requests username, full name, password and confirmation, and offers optional bio and preferred meet-up locations.
{Enter Details}
3. Perform subflow S1: Register Seller Account.
4. The system displays the successful result.
5. The use case ends.

### Subflows

#### S1: Register Seller Account

{Register Seller Account}
1. The Seller enters username, full name, password and confirmation, with optional bio and preferred meet-up locations.
{Validate Seller Registration}
2. The system checks globally unique username, nonblank name, password strength, confirmation and valid optional locations.
3. The Seller confirms; the system creates the Seller, records createdAt and displays success.
4. The subflow returns to Basic Flow step 4.

### Alternative Flows

#### A1: Reject Duplicate Seller Username

At {Validate Seller Registration} if the username is already used by any account type:
1. The system requests another username and does not create the account.
2. The flow of events resumes at {Enter Details}.

#### A2: Correct Seller Registration

At {Validate Seller Registration} if the name is blank, the password fails the G2 strength rules, confirmation differs or optional locations are invalid:
1. The system identifies the invalid fields without storing a partial account.
2. The flow of events resumes at {Enter Details}.

### Postconditions

- Success: an ACTIVE Seller with role SELLER and passwordHash exists; no partial account remains on failure.

### Special Requirements

- Shared requirements G1-G5 apply where relevant.
- Apply the same credential rules as Buyer registration; bio and preferred meet-up locations remain optional.
- An account is not marked HKUST Verified merely because an email string was supplied.

**Related domain classes:** User, Seller.

---

## UC-16: Create Listing

### Brief Description

Prepare a type-specific listing, save a draft, choose photos and categories, preview it and submit it for review.

### Use-case Diagram

```text
Seller -- (Create Listing)
```

**Participating actors:** Seller.

### Preconditions

- The Seller has an authenticated, active Seller account.

### Basic Flow

1. The Seller starts a new listing or resumes an owned saved draft.
2. The system presents the listing-type choice or restores the draft, then offers the corresponding item fields, photos, preview and submission activities.
{Select Activity}
3. While the Seller has an activity to perform:
3.1. If Prepare and Save Draft is selected, perform subflow S1: Prepare and Save Draft.
3.2. If Preview and Submit Listing is selected, perform subflow S2: Preview and Submit Listing.
4. The Seller leaves the view when no further activity is required.
5. The use case ends.

### Subflows

#### S1: Prepare and Save Draft

{Prepare and Save Draft}
1. The Seller first chooses SELL, LEND or GIVEAWAY.
2. The system opens the matching form; the Seller enters title, category, condition, description, location, applicable price/lending duration and optional second category.
3. The Seller uploads up to six valid photos and selects one primary photo when photos exist.
4. The system auto-saves partial content as an owned DRAFT and records createdAt/updatedAt.
5. The flow of events resumes at {Select Activity}.

#### S2: Preview and Submit Listing

{Preview and Submit Listing}
1. The Seller selects a draft and requests the Buyer-style preview; the system displays the prepared listing.
{Validate Listing Submission}
2. The system checks required type-specific fields, categories, valid meet-up location, photo limits/cover and nonnegative price or valid duration.
{Confirm Listing Submission}
3. The Seller confirms; the system records PENDING and submittedAt, notifies administrators and confirms submission.
4. The flow of events resumes at {Select Activity}.

### Alternative Flows

#### A1: Correct Invalid Listing

At {Validate Listing Submission} if required content, photo constraints, categories, price or duration are invalid:
1. The system lists the problems and preserves the draft for correction.
2. The flow of events resumes at {Select Activity}.

#### A2: Keep Listing as Draft

At {Confirm Listing Submission} if the Seller cancels final submission:
1. The system retains the latest DRAFT and sends no review notification.
2. The flow of events resumes at {Select Activity}.

#### A3: Resume Saved Draft

At {Prepare and Save Draft} if the Seller resumes an earlier incomplete post:
1. The system restores the latest saved content and lets the Seller continue editing.
2. The flow of events resumes at {Select Activity}.

#### A4: Cancel Unconfirmed Activity

At any time before confirmation, if the actor cancels a pending activity before its change is confirmed:
1. The system discards only the unconfirmed change and retains previously saved data, including any auto-saved draft.
2. The flow of events resumes at {Select Activity}.

### Postconditions

- A saved draft is DRAFT; a submitted valid listing is PENDING with submittedAt and an administrator notification.
- No unapproved submission becomes publicly available.

### Special Requirements

- Shared requirements G1-G5 apply where relevant.
- A secondary category must differ from the primary category.
- AI-assisted text is an optional editing activity within the existing preparation context and remains editable before submission.

**Related domain classes:** Seller, Listing, Photo, Category, Admin, Notification.

---

## UC-17: Manage My Listings

### Brief Description

Inspect, edit, delete or preview owned listings while respecting their review and transaction states.

### Use-case Diagram

```text
Seller -- (Manage My Listings)
```

**Participating actors:** Seller.

### Preconditions

- The Seller has an authenticated, active Seller account.

### Basic Flow

1. The Seller opens My Listings.
2. The system displays the Seller's listings and their review/availability states, with the preview, edit and delete activities permitted for each item.
{Select Activity}
3. While the Seller has an activity to perform:
3.1. If View and Preview Owned Listings is selected, perform subflow S1: View and Preview Owned Listings.
3.2. If Edit Eligible Listing is selected, perform subflow S2: Edit Eligible Listing.
3.3. If Delete Eligible Listings is selected, perform subflow S3: Delete Eligible Listings.
4. The Seller leaves the view when no further activity is required.
5. The use case ends.

### Subflows

#### S1: View and Preview Owned Listings

{View and Preview Owned Listings}
1. The system lists the Seller's items with title, category, type and PENDING/LIVE/REJECTED/RESERVED/SOLD/LENT/GIVEN status.
2. The Seller searches/selects an item or requests View as Buyer.
3. The system displays the item's detail or Buyer-style preview without changing its ownership.
4. The flow of events resumes at {Select Activity}.

#### S2: Edit Eligible Listing

{Edit Eligible Listing}
1. The Seller selects an owned DRAFT, PENDING, or LIVE unoccupied listing.
{Validate Seller Edit}
2. The system verifies ownership and state; the Seller edits permitted content and confirms.
3. The system validates and saves the changes, retaining the appropriate review state and a change-log entry.
4. The flow of events resumes at {Select Activity}.

#### S3: Delete Eligible Listings

{Delete Eligible Listings}
1. The Seller selects one or more eligible owned listings for deletion.
{Confirm Seller Deletion}
2. The system identifies any ineligible selection and requests confirmation for the eligible set.
3. The Seller confirms; the system soft-deletes that set, cancels related undecided requests where applicable and records the outcome.
4. The flow of events resumes at {Select Activity}.

### Alternative Flows

#### A1: Reject Occupied Listing Change

At {Validate Seller Edit} if the item is reserved, sold, lent, given, or is no longer owned/editable:
1. The system rejects the edit and shows the current state.
2. The flow of events resumes at {Select Activity}.

#### A2: Cancel Seller Deletion

At {Confirm Seller Deletion} if the Seller cancels confirmation:
1. The system preserves all selected listings.
2. The flow of events resumes at {Select Activity}.

#### A3: Cancel Unconfirmed Activity

At any time before confirmation, if the actor cancels a pending activity before its change is confirmed:
1. The system discards only the unconfirmed change and retains previously saved data, including any auto-saved draft.
2. The flow of events resumes at {Select Activity}.

### Postconditions

- Confirmed permitted edits/deletions are recorded; ineligible or cancelled actions leave the Listing unchanged.
- Soft deletion preserves associated deals, chats and audit references.

### Special Requirements

- Shared requirements G1-G5 apply where relevant.
- Bulk operations validate each selected item's eligibility; skipped items are reported explicitly.
- Only administrator actions may edit arbitrary occupied listings.

**Related domain classes:** Seller, Listing, Photo, Category, Offer, BorrowRequest, Claim.

---

## UC-18: Manage Incoming Requests

### Brief Description

Manage incoming buyer offers, borrow requests and giveaway claims, including acceptance, rejection, counters and linked chats.

### Use-case Diagram

```text
Seller -- (Manage Incoming Requests)
```

**Participating actors:** Seller.

### Preconditions

- The Seller has an authenticated, active Seller account.
- Only requests on the Seller's own listings are in scope.

### Basic Flow

1. The Seller opens incoming-request management from the Seller workspace or an owned listing.
2. The system displays incoming sale offers, borrow requests and giveaway claims, including their terms, status, linked chats and permitted decisions.
{Select Activity}
3. While the Seller has an activity to perform:
3.1. If Inspect Incoming Requests is selected, perform subflow S1: Inspect Incoming Requests.
3.2. If Accept Incoming Request is selected, perform subflow S2: Accept Incoming Request.
3.3. If Decline Incoming Request is selected, perform subflow S3: Decline Incoming Request.
3.4. If Counter Sale or Borrow Request is selected, perform subflow S4: Counter Sale or Borrow Request.
4. The Seller leaves the view when no further activity is required.
5. The use case ends.

### Subflows

#### S1: Inspect Incoming Requests

{Inspect Incoming Requests}
1. The system displays the Seller's incoming offers, borrowing dates and claims with request/listing status.
2. The Seller filters/selects a request and inspects its details.
3. The system exposes the existing unique conversation for that Buyer and Listing.
4. The flow of events resumes at {Select Activity}.

#### S2: Accept Incoming Request

{Accept Incoming Request}
1. The Seller reviews an owned PENDING request's original Buyer-proposed terms and selects accept.
{Confirm Request Acceptance}
2. The system rechecks ownership, PENDING request state and eligibility: LIVE for sale/lend, or RESERVED by this pending Claim for a giveaway. A COUNTERED request cannot be accepted by the Seller; its counter terms require the Buyer's acceptance.
3. The Seller confirms; the system records ACCEPTED/APPROVED, creates one BOUGHT/BORROWED/RECEIVED Deal, freezes accepted terms and updates SOLD/RESERVED/LENT/GIVEN as appropriate.
4. The system resolves competing pending requests consistently, notifies affected buyers and displays the result.
5. The flow of events resumes at {Select Activity}.

#### S3: Decline Incoming Request

{Decline Incoming Request}
1. The Seller chooses to decline an owned PENDING or COUNTERED request.
{Confirm Request Decline}
2. The system rechecks that the request is still PENDING or COUNTERED and has no accepted Deal; the Seller confirms.
3. The system records REJECTED for an Offer/BorrowRequest or DECLINED for a Claim. If that Claim held the giveaway reservation, the system releases only that reservation and restores LIVE only if the Listing and Seller remain eligible, the Listing is not removed/deleted, and no other valid occupancy exists. It notifies the Buyer.
4. The flow of events resumes at {Select Activity}.

#### S4: Counter Sale or Borrow Request

{Counter Sale or Borrow Request}
1. The Seller selects an eligible Offer or BorrowRequest and enters a counter amount or paired dates.
{Validate Seller Counter}
2. The system checks the terms, displays confirmation, and records COUNTERED after the Seller confirms.
3. The system appends an immutable formal counter message and notifies the Buyer; no Deal exists until the Buyer accepts.
4. The flow of events resumes at {Select Activity}.

### Alternative Flows

#### A1: Reject Stale Acceptance

At {Confirm Request Acceptance} if the request is no longer PENDING, including COUNTERED, or another operation has made the listing unavailable:
1. The system refuses the acceptance, refreshes current states and creates no duplicate Deal.
2. The flow of events resumes at {Select Activity}.

#### A2: Reject Invalid Counter

At {Validate Seller Counter} if the request is a Claim or the price/dates are invalid:
1. The system explains the invalid action and preserves the request.
2. The flow of events resumes at {Select Activity}.

#### A3: Reject Stale Decline

At {Confirm Request Decline} if the request has already been accepted, withdrawn, declined/rejected or cancelled:
1. The system rejects the stale decline, displays the current state and preserves any existing Deal and its occupancy.
2. The flow of events resumes at {Select Activity}.

#### A4: Cancel Unconfirmed Activity

At any time before confirmation, if the actor cancels a pending activity before its change is confirmed:
1. The system discards only the unconfirmed change and retains previously saved data, including any auto-saved draft.
2. The flow of events resumes at {Select Activity}.

### Postconditions

- An accepted request creates exactly one matching Deal and appropriate listing state; a rejected/countered request is updated and the Buyer notified.
- Chat and request history remain retained.

### Special Requirements

- Shared requirements G1-G5 apply where relevant.
- One request-management use case covers offers, borrow requests and claims; counters apply only to sale offers and borrow requests. Each accepted request creates at most one Deal. Every Deal has exactly one type-matching source request and the same Buyer, Listing and Seller as that source; confirmed sale terms and loan dates are copied to the Deal.
- A GIVEAWAY listing has Claims only; it cannot simultaneously have valid sale Offers or BorrowRequests.

**Related domain classes:** Seller, Buyer, Listing, Offer, BorrowRequest, Claim, Deal, ChatThread, Notification.

---

## UC-19: Generate AI-Assisted Description

### Brief Description

Draft an editable listing description from item details and selected text length/style.

### Use-case Diagram

```text
Seller -- (Generate AI-Assisted Description)
```

**Participating actors:** Seller.

### Preconditions

- The Seller has an authenticated, active Seller account.
- An owned listing draft and its available item details are accessible.

### Basic Flow

1. The Seller selects AI-assisted description while preparing an owned listing draft.
2. The system displays the available item details, current description and short, medium or detailed generation choices.
{Select Activity}
3. While the Seller has an activity to perform:
3.1. If Generate Description Options is selected, perform subflow S1: Generate Description Options.
3.2. If Refine and Confirm Description is selected, perform subflow S2: Refine and Confirm Description.
4. The Seller leaves the view when no further activity is required.
5. The use case ends.

### Subflows

#### S1: Generate Description Options

{Generate Description Options}
1. The Seller provides or reviews item name, category, condition and optional photos and selects short, medium or detailed output.
{Request AI Description}
2. The system requests a relevant description and displays the result for review, clearly retaining the original draft text.
3. The flow of events resumes at {Select Activity}.

#### S2: Refine and Confirm Description

{Refine and Confirm Description}
1. The Seller edits the generated text or requests another version.
{Confirm Generated Description}
2. The Seller confirms the final wording.
3. The system saves the chosen description in the owned draft and reports success; the draft still requires ordinary submission validation.
4. The flow of events resumes at {Select Activity}.

### Alternative Flows

#### A1: Continue After AI Failure

At {Request AI Description} if the service fails, times out or returns unusable content:
1. The system reports the generation failure, preserves the draft and permits retry or manual editing.
2. The flow of events resumes at {Select Activity}.

#### A2: Discard Generated Text

At {Confirm Generated Description} if the Seller declines the suggestion:
1. The system preserves the previously saved description.
2. The flow of events resumes at {Select Activity}.

#### A3: Cancel Unconfirmed Activity

At any time before confirmation, if the actor cancels a pending activity before its change is confirmed:
1. The system discards only the unconfirmed change and retains previously saved data, including any auto-saved draft.
2. The flow of events resumes at {Select Activity}.

### Postconditions

- A chosen AI result is copied into the draft only after Seller confirmation; unselected generated text does not replace saved content.

### Special Requirements

- Shared requirements G1-G5 apply where relevant.
- Generated wording must be concise and based on supplied information; Seller review precedes saving.
- Do not invent item specifications or post the item automatically.

**Related domain classes:** Seller, Listing.

---

## UC-20: View Seller Stats

### Brief Description

Inspect listing views, incoming requests, completed deals and reputation, including trends, charts and exports.

### Use-case Diagram

```text
Seller -- (View Seller Stats)
```

**Participating actors:** Seller.

### Preconditions

- The Seller has an authenticated, active Seller account.

### Basic Flow

1. The Seller opens the statistics dashboard.
2. The system displays views, incoming requests, completed deals and average rating, together with date, chart, metric-selection and report controls.
{Select Activity}
3. While the Seller has an activity to perform:
3.1. If Inspect and Customize Dashboard is selected, perform subflow S1: Inspect and Customize Dashboard.
3.2. If Inspect Time Trends is selected, perform subflow S2: Inspect Time Trends.
3.3. If Download Statistics Report is selected, perform subflow S3: Download Statistics Report.
4. The Seller leaves the view when no further activity is required.
5. The use case ends.

### Subflows

#### S1: Inspect and Customize Dashboard

{Inspect and Customize Dashboard}
1. The system displays the Seller's views, offers received, completed deals and average rating with useful bar/pie charts.
2. The Seller selects date ranges and metrics to display.
3. The system recalculates the authorized aggregates and saves the selected dashboard preferences.
4. The flow of events resumes at {Select Activity}.

#### S2: Inspect Time Trends

{Inspect Time Trends}
1. The Seller selects weekly or monthly views/offers/deals trends.
2. The system uses timed view logs/snapshots, request dates and Deal dates to display the selected time series.
3. The flow of events resumes at {Select Activity}.

#### S3: Download Statistics Report

{Download Statistics Report}
1. The Seller selects PDF or Excel and confirms the report filters.
{Export Seller Statistics}
2. The system generates a report containing only the Seller's authorized statistics.
3. The flow of events resumes at {Select Activity}.

### Alternative Flows

#### A1: Show Empty Statistics

At {Inspect and Customize Dashboard} if the Seller has no matching data:
1. The system displays zero counts and an unavailable average rating, without fabricating trend values.
2. The flow of events resumes at {Select Activity}.

#### A2: Handle Statistics Export Failure

At {Export Seller Statistics} if the report cannot be generated:
1. The system reports the failure and leaves all business records and saved data unchanged.
2. The flow of events resumes at {Select Activity}.

#### A3: Cancel Unconfirmed Activity

At any time before confirmation, if the actor cancels a pending activity before its change is confirmed:
1. The system discards only the unconfirmed change and retains previously saved data, including any auto-saved draft.
2. The flow of events resumes at {Select Activity}.

### Postconditions

- Authorized statistics or an export are displayed; saved dashboard preferences reflect confirmed metric choices.

### Special Requirements

- Shared requirements G1-G5 apply where relevant.
- Cumulative viewCount alone cannot reconstruct historical trends; timed statistics are retained by the implementation.
- Exports must reflect the same filters and access scope as the displayed dashboard.

**Related domain classes:** Seller, Listing, Offer, BorrowRequest, Claim, Deal, Rating.

---

## UC-21: Handle Reviews

### Brief Description

Read received reviews, reply to feedback, report inappropriate reviews and inspect sentiment feedback.

### Use-case Diagram

```text
Seller -- (Handle Reviews)
```

**Participating actors:** Seller.

### Preconditions

- The Seller has an authenticated, active Seller account.

### Basic Flow

1. The Seller opens received reviews and feedback.
2. The system displays the Seller's review scores, comments, dates, replies and available sentiment information, with reply and reporting activities.
{Select Activity}
3. While the Seller has an activity to perform:
3.1. If Review Feedback and Sentiment is selected, perform subflow S1: Review Feedback and Sentiment.
3.2. If Reply to Buyer Review is selected, perform subflow S2: Reply to Buyer Review.
3.3. If Report Inappropriate Review is selected, perform subflow S3: Report Inappropriate Review.
4. The Seller leaves the view when no further activity is required.
5. The use case ends.

### Subflows

#### S1: Review Feedback and Sentiment

{Review Feedback and Sentiment}
1. The system lists reviews received by the Seller, scores, dates and existing replies.
2. The Seller selects sort/filter criteria and inspects feedback.
3. The system displays positive/neutral/negative sentiment classifications and aggregate rating/sentiment feedback.
4. The flow of events resumes at {Select Activity}.

#### S2: Reply to Buyer Review

{Reply to Buyer Review}
1. The Seller selects a received review and writes a reply or edits a reply template.
{Confirm Review Reply}
2. The Seller confirms; the system verifies review ownership, stores reply and repliedAt and notifies the actual reviewing Buyer, including for an anonymous public review.
3. The flow of events resumes at {Select Activity}.

#### S3: Report Inappropriate Review

{Report Inappropriate Review}
1. The Seller selects a received review and enters a nonblank reason.
{Confirm Review Report}
2. The Seller confirms; the system creates a PENDING Report whose sole target is that Rating and notifies administrators.
3. The flow of events resumes at {Select Activity}.

### Alternative Flows

#### A1: Reject Unauthorized Review Action

At {Confirm Review Reply} if the review belongs to another Seller:
1. The system rejects the reply without modifying or revealing private review information.
2. The flow of events resumes at {Select Activity}.

#### A2: Correct Empty Review Report

At {Confirm Review Report} if the reason is blank:
1. The system asks for a reason and creates no Report.
2. The flow of events resumes at {Select Activity}.

#### A3: Continue Without Sentiment Service

At {Review Feedback and Sentiment} if AI classification is unavailable:
1. The system still displays the original reviews, scores and replies and reports that sentiment is temporarily unavailable.
2. The flow of events resumes at {Select Activity}.

#### A4: Cancel Unconfirmed Activity

At any time before confirmation, if the actor cancels a pending activity before its change is confirmed:
1. The system discards only the unconfirmed change and retains previously saved data, including any auto-saved draft.
2. The flow of events resumes at {Select Activity}.

### Postconditions

- A confirmed reply or Rating-target Report is stored; the original Buyer is notified of a reply and administrators of a report.

### Special Requirements

- Shared requirements G1-G5 apply where relevant.
- Sentiment is an interpretation, not a replacement for the original review.
- A Seller may report a review but cannot hide it directly; moderation is an administrator action.

**Related domain classes:** Seller, Buyer, Rating, Report, Notification.

---

## UC-22: Review & Approve Listings

### Brief Description

Review pending submissions and approve or reject them individually or in confirmed bulk actions.

### Use-case Diagram

```text
Admin -- (Review & Approve Listings)
```

**Participating actors:** Admin.

### Preconditions

- The Admin has an authenticated, active Admin account.

### Basic Flow

1. The Admin opens the pending-listing review queue.
2. The system displays PENDING submissions, Seller details and submission dates, with search, content inspection and approval/rejection activities.
{Select Activity}
3. While the Admin has an activity to perform:
3.1. If Inspect Pending Submissions is selected, perform subflow S1: Inspect Pending Submissions.
3.2. If Approve Submissions is selected, perform subflow S2: Approve Submissions.
3.3. If Reject Submissions is selected, perform subflow S3: Reject Submissions.
4. The Admin leaves the view when no further activity is required.
5. The use case ends.

### Subflows

#### S1: Inspect Pending Submissions

{Inspect Pending Submissions}
1. The system lists PENDING items with title, Seller username/full name, category, photos, listing type, meet-up location and submittedAt.
2. The Admin searches by title/Seller/category or filters type/submission date.
3. The Admin opens a submission; the system shows all uploaded photos and full description.
4. The flow of events resumes at {Select Activity}.

#### S2: Approve Submissions

{Approve Submissions}
1. The Admin selects one or more straightforward pending submissions and chooses approve.
{Confirm Listing Approval}
2. The system rechecks PENDING state and content validity; the Admin confirms.
3. The system records approval, sets LIVE, fills first postedDate, records the change and notifies the Seller and applicable followers.
4. The flow of events resumes at {Select Activity}.

#### S3: Reject Submissions

{Reject Submissions}
1. The Admin selects one or more pending submissions and provides a written reason for each rejected item.
{Confirm Listing Rejection}
2. The Admin confirms; the system records REJECTED and each reason and notifies the affected Sellers.
3. The flow of events resumes at {Select Activity}.

### Alternative Flows

#### A1: Reject Stale Moderation

At {Confirm Listing Approval} if a selected item is no longer PENDING:
1. The system skips the stale item, displays its current status and reports which other eligible items were processed.
2. The flow of events resumes at {Select Activity}.

#### A2: Require Rejection Reason

At {Confirm Listing Rejection} if a selected rejection has no nonblank written reason:
1. The system requests the missing reason and leaves that item unchanged.
2. The flow of events resumes at {Select Activity}.

#### A3: Cancel Unconfirmed Activity

At any time before confirmation, if the actor cancels a pending activity before its change is confirmed:
1. The system discards only the unconfirmed change and retains previously saved data, including any auto-saved draft.
2. The flow of events resumes at {Select Activity}.

### Postconditions

- Approved listings become LIVE; rejected listings become REJECTED with a nonblank reason; Sellers are notified of each decision.

### Special Requirements

- Shared requirements G1-G5 apply where relevant.
- Bulk results identify successes and skipped/failed items explicitly.
- Only the first successful transition to public availability fills postedDate; submittedAt retains the review-submission meaning.
- Administrator-created PENDING listings follow this same review flow. An authorized Admin may review a listing that they added on behalf of a Seller, including in the seeded single-Admin setup; approval/rejection still requires the ordinary validation, confirmation, reason and audit rules.

**Related domain classes:** Admin, Seller, Listing, Photo, Category, Notification.

---

## UC-23: Manage All Users

### Brief Description

Inspect, create, edit, deactivate or soft-delete Buyer/Seller accounts and perform authorized administrator management.

### Use-case Diagram

```text
Admin -- (Manage All Users)
```

**Participating actors:** Admin.

### Preconditions

- The Admin has an authenticated, active Admin account.
- S4 additionally requires Admin.adminLevel = SUPER_ADMIN. An ADMIN-level account may manage Buyer/Seller accounts but cannot manage other Admin accounts; both levels use the ordinary Admin login.

### Basic Flow

1. The Admin opens account management.
2. The system lists accounts by role and status and exposes permitted profile/activity inspection, creation, editing, deactivation and deletion activities.
{Select Activity}
3. While the Admin has an activity to perform:
3.1. If Inspect Users and Activity is selected, perform subflow S1: Inspect Users and Activity.
3.2. If Add or Edit Buyer or Seller is selected, perform subflow S2: Add or Edit Buyer or Seller.
3.3. If Deactivate or Delete Accounts is selected, perform subflow S3: Deactivate or Delete Accounts.
3.4. If Manage Other Admins is selected, perform subflow S4: Manage Other Admins.
4. The Admin leaves the view when no further activity is required.
5. The use case ends.

### Subflows

#### S1: Inspect Users and Activity

{Inspect Users and Activity}
1. The system lists accounts with role/status and supports role-based filters.
2. The Admin opens an account.
3. The system displays permitted profile details, last login, listing/deal counts and recent activity.
4. The flow of events resumes at {Select Activity}.

#### S2: Add or Edit Buyer or Seller

{Add or Edit Buyer or Seller}
1. The Admin chooses a Buyer/Seller account type or selects an existing account and enters permitted profile data.
{Validate Admin Account Change}
2. The system checks global username uniqueness for a new account, nonblank required details, password rules and administrative permissions.
3. The Admin confirms; the system stores the account/change and audit and creates an account-update notification.
4. The flow of events resumes at {Select Activity}.

#### S3: Deactivate or Delete Accounts

{Deactivate or Delete Accounts}
1. The Admin selects one or more permitted accounts and chooses deactivate or delete.
{Confirm Account Removal}
2. The system explains that the accounts lose access, Sellers' listings become unavailable to new requests, unaccepted requests are cancelled, and accepted Deals and chat history are retained; the Admin confirms.
3. The system sets DEACTIVATED or DELETED/deletedAt, invalidates affected sessions, excludes affected Sellers' listings from public browsing and rejects new offers, borrow requests and claims on them. It cancels affected unaccepted requests and records an audit.
4. Existing accepted Deals retain their status and agreed terms. Borrow reminders and automatic return continue using the original due dates; authorized active counterparts retain access to historical Deals and conversations.
5. The flow of events resumes at {Select Activity}.

#### S4: Manage Other Admins

{Manage Other Admins}
1. A SUPER_ADMIN selects another Admin and requests an allowed change.
{Validate Admin Hierarchy}
2. The system checks authority, prevents self-management and cycles, and requires confirmation.
3. The system applies the authorized change and records an audit.
4. The flow of events resumes at {Select Activity}.

### Alternative Flows

#### A1: Reject Invalid Account Data

At {Validate Admin Account Change} if new credentials are invalid or the username is already taken:
1. The system identifies the problem and makes no partial account change.
2. The flow of events resumes at {Select Activity}.

#### A2: Cancel Account Removal

At {Confirm Account Removal} if the Admin declines the destructive action:
1. The system preserves all selected accounts and their sessions.
2. The flow of events resumes at {Select Activity}.

#### A3: Reject Unauthorized Admin Management

At {Validate Admin Hierarchy} if the actor lacks SUPER_ADMIN authority or the change violates hierarchy rules:
1. The system rejects the operation and preserves the existing accounts.
2. The flow of events resumes at {Select Activity}.

#### A4: Cancel Unconfirmed Activity

At any time before confirmation, if the actor cancels a pending activity before its change is confirmed:
1. The system discards only the unconfirmed change and retains previously saved data, including any auto-saved draft.
2. The flow of events resumes at {Select Activity}.

### Postconditions

- Authorized confirmed account changes and audits are recorded; historical deals and chats remain retained after soft deletion.

### Special Requirements

- Shared requirements G1-G5 apply where relevant.
- Other-admin management is the optional multi-admin enhancement; no public Admin registration is added.
- Deactivation/deletion retains account identity references, accepted Deals, ChatThreads and ChatMessages; it does not itself cancel or complete an accepted Deal.
- Cancelling an unaccepted Claim releases only its own reservation. A released or returned Listing becomes LIVE only if its Seller is active, the Listing is not removed/deleted, and no other valid occupancy exists. An inactive/deleted Seller's listings remain unavailable to new requests while authorized administrative/history access is retained.

**Related domain classes:** Admin, User, Buyer, Seller, Listing, Deal, ChatThread, Notification.

---

## UC-24: Manage All Listings

### Brief Description

Inspect, add on behalf of sellers, edit, remove or soft-delete listings regardless of their current state.

### Use-case Diagram

```text
Admin -- (Manage All Listings)
```

**Participating actors:** Admin.

### Preconditions

- The Admin has an authenticated, active Admin account.

### Basic Flow

1. The Admin opens marketplace-wide listing management.
2. The system displays listings across all states, with Seller/category/status filters, version history and authorized create, edit and removal activities.
{Select Activity}
3. While the Admin has an activity to perform:
3.1. If Inspect Listings and Versions is selected, perform subflow S1: Inspect Listings and Versions.
3.2. If Add Listing for Seller is selected, perform subflow S2: Add Listing for Seller.
3.3. If Edit Listing Details is selected, perform subflow S3: Edit Listing Details.
3.4. If Remove or Delete Listings is selected, perform subflow S4: Remove or Delete Listings.
4. The Admin leaves the view when no further activity is required.
5. The use case ends.

### Subflows

#### S1: Inspect Listings and Versions

{Inspect Listings and Versions}
1. The system lists all statuses and supports category/Seller/status filters.
2. The Admin selects a Listing.
3. The system displays its complete details, transaction context and retained version/change history.
4. The flow of events resumes at {Select Activity}.

#### S2: Add Listing for Seller

{Add Listing for Seller}
1. The Admin selects the actual Seller and enters the same type-specific fields/photos required for a seller submission.
{Validate Admin Listing}
2. The system validates the Seller, categories, location, photos, price/duration and other required fields.
3. The Admin confirms; the system creates the Listing under that Seller in PENDING and records the administrative action.
4. The flow of events resumes at {Select Activity}.

#### S3: Edit Listing Details

{Edit Listing Details}
1. The Admin selects one or more listings and enters permitted corrections.
{Confirm Admin Listing Edit}
2. The system validates the changes and protects existing deal identities, accepted terms and conversation participants; the Admin confirms.
3. The system updates permitted details, records before/after versions and reports each affected item.
4. The flow of events resumes at {Select Activity}.

#### S4: Remove or Delete Listings

{Remove or Delete Listings}
1. The Admin selects listings for takedown or soft deletion and supplies a written reason.
{Confirm Listing Removal}
2. The Admin confirms; the system sets REMOVED/removalReason for takedown or records deletedAt for deletion, cancels unresolved requests and preserves historical references.
3. The system notifies the Seller and buyers with active affected requests and records each outcome.
4. The flow of events resumes at {Select Activity}.

### Alternative Flows

#### A1: Correct Invalid Admin Listing

At {Validate Admin Listing} if the Seller or required type-specific information is invalid:
1. The system identifies the errors and creates no incomplete public listing.
2. The flow of events resumes at {Select Activity}.

#### A2: Protect Existing Deal Terms

At {Confirm Admin Listing Edit} if a change would replace the Seller/type or alter accepted transaction terms on an occupied listing:
1. The system rejects that change and permits only compatible corrections.
2. The flow of events resumes at {Select Activity}.

#### A3: Require Removal Reason

At {Confirm Listing Removal} if a reason is missing:
1. The system requests a reason and leaves the selected listing unchanged.
2. The flow of events resumes at {Select Activity}.

#### A4: Cancel Unconfirmed Activity

At any time before confirmation, if the actor cancels a pending activity before its change is confirmed:
1. The system discards only the unconfirmed change and retains previously saved data, including any auto-saved draft.
2. The flow of events resumes at {Select Activity}.

### Postconditions

- Confirmed changes, reasons and version history are recorded; removal cancels undecided requests and notifies affected users without deleting historical deals/chats.

### Special Requirements

- Shared requirements G1-G5 apply where relevant.
- This specification chooses the ordinary PENDING review path for administrator-created listings; immediate approval is not assumed.
- Administrator-created listings are reviewed through UC-22; an authorized creating Admin may perform that review under the same checks and recorded audit as any other submission.
- Bulk operations report per-item results; unrelated buyers do not receive removal notifications.

**Related domain classes:** Admin, Seller, Listing, Photo, Category, Offer, BorrowRequest, Claim, Deal, Notification.

---

## UC-25: Handle Reported Listing

### Brief Description

Investigate reports targeting listings and record a moderation outcome.

### Use-case Diagram

```text
Admin -- (Handle Reported Listing)
```

**Participating actors:** Admin.

### Preconditions

- The Admin has an authenticated, active Admin account.

### Basic Flow

1. The Admin opens reports targeting listings.
2. The system displays report reasons, timestamps, resolution states and target listings, with investigation, moderation and dismissal activities.
{Select Activity}
3. While the Admin has an activity to perform:
3.1. If Inspect Listing Report is selected, perform subflow S1: Inspect Listing Report.
3.2. If Uphold Report and Moderate Listing is selected, perform subflow S2: Uphold Report and Moderate Listing.
3.3. If Dismiss Listing Report is selected, perform subflow S3: Dismiss Listing Report.
4. The Admin leaves the view when no further activity is required.
5. The use case ends.

### Subflows

#### S1: Inspect Listing Report

{Inspect Listing Report}
1. The system lists pending Listing-target reports with time, reason and target context.
2. The Admin selects a Report.
3. The system displays the target Listing, its Seller, photos/description and relevant history while preserving the reporter's private context.
4. The flow of events resumes at {Select Activity}.

#### S2: Uphold Report and Moderate Listing

{Uphold Report and Moderate Listing}
1. The Admin selects an appropriate correction or takedown and enters a resolution.
{Confirm Report Resolution}
2. The system checks that the Report is still pending and the action is authorized; the Admin confirms.
3. The system applies the moderation, records the Report as REVIEWED with resolutionNote/resolvedAt and handler, and sends applicable notifications.
4. The flow of events resumes at {Select Activity}.

#### S3: Dismiss Listing Report

{Dismiss Listing Report}
1. The Admin enters a reason for dismissing the Report.
{Confirm Report Dismissal}
2. The Admin confirms; the system records DISMISSED and the resolution details without changing Listing availability.
3. The flow of events resumes at {Select Activity}.

### Alternative Flows

#### A1: Handle Already Resolved Report

At {Confirm Report Resolution} if another Admin has already handled the Report:
1. The system shows the recorded outcome and prevents a conflicting duplicate resolution.
2. The flow of events resumes at {Select Activity}.

#### A2: Require Moderation Explanation

At {Confirm Report Dismissal} if the resolution note is blank:
1. The system asks for an explanation and leaves the Report pending.
2. The flow of events resumes at {Select Activity}.

#### A3: Inspect Removed Target

At {Inspect Listing Report} if the Listing has already been removed or soft-deleted:
1. The system displays retained target/history and permits a documented report decision without restoring the Listing.
2. The flow of events resumes at {Select Activity}.

#### A4: Cancel Unconfirmed Activity

At any time before confirmation, if the actor cancels a pending activity before its change is confirmed:
1. The system discards only the unconfirmed change and retains previously saved data, including any auto-saved draft.
2. The flow of events resumes at {Select Activity}.

### Postconditions

- A handled Listing-target Report is REVIEWED or DISMISSED with resolutionNote/resolvedAt and a recorded handler; any takedown has a written reason and notifications.

### Special Requirements

- Shared requirements G1-G5 apply where relevant.
- A Report has exactly one target. Rating-target reports are handled within Manage Seller Ratings.
- Report submission alone does not remove the Listing.

**Related domain classes:** Admin, Report, Listing, Seller, Notification.

---

## UC-26: Manage Seller Ratings

### Brief Description

Inspect seller reviews across the marketplace, filter ratings, hide inappropriate feedback and resolve review reports.

### Use-case Diagram

```text
Admin -- (Manage Seller Ratings)
```

**Participating actors:** Admin.

### Preconditions

- The Admin has an authenticated, active Admin account.

### Basic Flow

1. The Admin opens the marketplace-wide seller-ratings view.
2. The system displays reviews, visibility states and associated review reports, with user/score/date filters and moderation activities.
{Select Activity}
3. While the Admin has an activity to perform:
3.1. If Search Seller Ratings is selected, perform subflow S1: Search Seller Ratings.
3.2. If Hide Inappropriate Rating is selected, perform subflow S2: Hide Inappropriate Rating.
3.3. If Resolve Review Report is selected, perform subflow S3: Resolve Review Report.
4. The Admin leaves the view when no further activity is required.
5. The use case ends.

### Subflows

#### S1: Search Seller Ratings

{Search Seller Ratings}
1. The system displays ratings with Buyer/Seller context, score, date and visibility.
2. The Admin filters by user, score or date and opens a review.
3. The system shows its Deal context, review, anonymity flag and Seller reply to the authorized Admin.
4. The flow of events resumes at {Select Activity}.

#### S2: Hide Inappropriate Rating

{Hide Inappropriate Rating}
1. The Admin selects an inappropriate Rating and records a moderation reason.
{Confirm Rating Hide}
2. The Admin confirms; the system sets isHidden, records the handling/audit and refreshes public review lists and Seller averageRating.
3. The flow of events resumes at {Select Activity}.

#### S3: Resolve Review Report

{Resolve Review Report}
1. The Admin opens a PENDING Report targeting a Rating and inspects its reason and review context.
{Confirm Review Report Resolution}
2. The Admin supplies a resolution and chooses uphold or dismiss.
3. The system records REVIEWED or DISMISSED with resolution details/handler and applies a justified hide if selected.
4. The flow of events resumes at {Select Activity}.

### Alternative Flows

#### A1: Handle Already Hidden Rating

At {Confirm Rating Hide} if the Rating is already hidden:
1. The system displays the current state and does not duplicate the visibility change.
2. The flow of events resumes at {Select Activity}.

#### A2: Require Review Resolution Note

At {Confirm Review Report Resolution} if the resolution is blank or the Report has already been handled:
1. The system rejects the stale/incomplete resolution and shows the current status.
2. The flow of events resumes at {Select Activity}.

#### A3: Cancel Unconfirmed Activity

At any time before confirmation, if the actor cancels a pending activity before its change is confirmed:
1. The system discards only the unconfirmed change and retains previously saved data, including any auto-saved draft.
2. The flow of events resumes at {Select Activity}.

### Postconditions

- A confirmed hide changes Rating.isHidden and public reputation aggregates; handled Rating-target Reports have documented outcomes and an audit.

### Special Requirements

- Shared requirements G1-G5 apply where relevant.
- Hiding retains original review/identity information for authorized moderation.
- Anonymous public display does not erase the internal Buyer-Deal link.

**Related domain classes:** Admin, Rating, Report, Deal, Buyer, Seller.

---

## UC-27: View All Deals Record

### Brief Description

Inspect and export marketplace-wide sale, lending and giveaway transaction records.

### Use-case Diagram

```text
Admin -- (View All Deals Record)
```

**Participating actors:** Admin.

### Preconditions

- The Admin has an authenticated, active Admin account.

### Basic Flow

1. The Admin opens the all-deals record view.
2. The system displays sale, lending and giveaway records with Buyer/Seller identities, accepted dates, outcomes and statuses, together with search, overdue filters and export choices.
{Select Activity}
3. While the Admin has an activity to perform:
3.1. If Search All Deals is selected, perform subflow S1: Search All Deals.
3.2. If Export All Deals is selected, perform subflow S2: Export All Deals.
4. The Admin leaves the view when no further activity is required.
5. The use case ends.

### Subflows

#### S1: Search All Deals

{Search All Deals}
1. The system displays item title, Buyer/Seller usernames, type, start date, due date when relevant, return/complete date and status.
2. The Admin searches and filters by user/date/type/status, including active deals and overdue borrows.
3. The system displays matching records and highlights overdue borrowed items.
4. The flow of events resumes at {Select Activity}.

#### S2: Export All Deals

{Export All Deals}
1. The Admin selects CSV or Excel and confirms the current filter range.
{Export Admin Deals}
2. The system generates the authorized filtered export with the displayed record fields.
3. The flow of events resumes at {Select Activity}.

### Alternative Flows

#### A1: Show Empty Deal Search

At {Search All Deals} if no Deal matches the filters:
1. The system displays an empty result and permits changes to the filters.
2. The flow of events resumes at {Select Activity}.

#### A2: Handle Admin Export Failure

At {Export Admin Deals} if the export cannot be generated:
1. The system reports the failure and permits retry without modifying Deals.
2. The flow of events resumes at {Select Activity}.

#### A3: Cancel Unconfirmed Activity

At any time before confirmation, if the actor cancels a pending activity before its change is confirmed:
1. The system discards only the unconfirmed change and retains previously saved data, including any auto-saved draft.
2. The flow of events resumes at {Select Activity}.

### Postconditions

- Authorized records/charts or an export are displayed; inspection does not change any Deal.

### Special Requirements

- Shared requirements G1-G5 apply where relevant.
- Overdue highlighting uses final accepted borrowing due dates and excludes already returned Deals.
- Access and export are restricted to authorized administrators.

**Related domain classes:** Admin, Deal, Buyer, Seller, Listing.
