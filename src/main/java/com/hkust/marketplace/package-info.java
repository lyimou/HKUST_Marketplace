/**
 * HKUST Marketplace implementation and course task reference.
 *
 * <p>{@link MarketplaceApp} provides the JavaFX workspaces. {@link MarketplaceService} checks
 * sessions, roles and ownership and applies changes through {@link Database SQLite transactions}.
 * The table links course requirements to the code that handles them.
 *
 * <h2 id="implemented-tasks">Implemented tasks</h2>
 *
 * <table>
 * <caption>Buyer tasks</caption>
 * <thead><tr><th scope="col">Task</th><th scope="col">Behavior and implementation</th></tr></thead>
 * <tbody>
 * <tr id="task-1-1"><th scope="row">1.1 Buyer Registration</th><td>
 * {@link MarketplaceApp#registration Registration} checks required values and matching passwords.
 * {@link MarketplaceService#register} enforces username uniqueness across roles and stores an
 * optional residence for buyers.</td></tr>
 * <tr id="task-1-2"><th scope="row">1.2 Buyer Login</th><td>
 * {@link MarketplaceService#login} checks the selected role, active account and password before
 * issuing a session. {@link MarketplaceService#logout} revokes that session.</td></tr>
 * <tr id="task-1-3"><th scope="row">1.3 Browse Marketplace</th><td>
 * {@link MarketplaceService#browseListings} applies title/seller search and filters for category,
 * type, condition, meet-up location and sale price. {@link MarketplaceApp#quickPreview Quick preview}
 * shows photos and item information without counting a detail visit.</td></tr>
 * <tr id="task-1-4"><th scope="row">1.4 Listing Details</th><td>
 * {@link MarketplaceApp#detail} shows item details and the seller's reputation, with actions
 * appropriate to the listing's type and availability. The service checks access on every
 * {@link MarketplaceService#detail detail read} and {@link MarketplaceService#report report}.</td></tr>
 * <tr id="task-1-5"><th scope="row">1.5 Offers, Borrow Requests, Claims and Chat</th><td>
 * {@link MarketplaceService#propose} checks terms, quotas and availability for each listing type.
 * {@link MarketplaceService#openChat} opens the private buyer/seller conversation, and
 * {@link MarketplaceService#messages} searches its retained history and formal proposals.</td></tr>
 * <tr id="task-1-6"><th scope="row">1.6 Favourites, Bookmarks and Following</th><td>
 * {@link MarketplaceService#saveAssociation} stores buyer preferences. The corresponding
 * {@link MarketplaceService#listings listing scopes} use those records. When a listing is first
 * approved, the seller's followers are notified.</td></tr>
 * <tr id="task-1-7"><th scope="row">1.7 My Deals</th><td>
 * {@link MarketplaceApp#deals} opens deal history, listings and chats. Buyers can
 * {@link MarketplaceService#complete complete or return a deal}. {@link MarketplaceService#runMaintenance}
 * issues borrow reminders and processes automatic returns at the agreed due date.</td></tr>
 * <tr id="task-1-8"><th scope="row">1.8 Manage Buyer Profile</th><td>
 * {@link MarketplaceApp#profile} shows the buyer's editable information. The shared
 * {@link MarketplaceService#updateProfile update} checks the current password, validates the avatar
 * and invalidates existing sessions after a password change.</td></tr>
 * <tr id="task-1-9"><th scope="row">1.9 Buyer Notification Board</th><td>
 * {@link MarketplaceService#notifications} reads the buyer's notices, with urgent items first and
 * context available in details. {@link MarketplaceService#notificationAction Read, archive, restore
 * and delete} operate only on the current recipient's notices.</td></tr>
 * <tr id="task-1-10"><th scope="row">1.10 Deal History</th><td>
 * The history mode of {@link MarketplaceApp#deals} filters completed and returned deals, shows
 * charts and milestones, and uses {@link Exports#write} for CSV and PDF.</td></tr>
 * <tr id="task-1-11"><th scope="row">1.11 Review and Rate Sellers</th><td>
 * {@link MarketplaceService#review} permits one review per completed or returned deal. The
 * {@link MarketplaceApp#sellerReviewsPopup seller review window} preserves public anonymity,
 * shows the visible ratings average and sorts by recent or helpful. A buyer may
 * {@link MarketplaceService#helpful vote once} on another buyer's visible review.</td></tr>
 * </tbody>
 * </table>
 *
 * <table>
 * <caption>Seller tasks</caption>
 * <thead><tr><th scope="col">Task</th><th scope="col">Behavior and implementation</th></tr></thead>
 * <tbody>
 * <tr id="task-2-1"><th scope="row">2.1 Seller Registration</th><td>
 * The shared {@link MarketplaceApp#registration form} shows optional seller bio and meet-up
 * preferences. {@link MarketplaceService#register} enforces the shared account rules.</td></tr>
 * <tr id="task-2-2"><th scope="row">2.2 Seller Login</th><td>
 * {@link MarketplaceService#login} requires matching seller credentials and an active account.</td></tr>
 * <tr id="task-2-3"><th scope="row">2.3 Create a Listing</th><td>
 * The {@link MarketplaceApp#editor editor} supports drafts, type-specific fields, ordered photos
 * and buyer preview. {@link Photos#load} validates images and {@link MarketplaceService#saveListing}
 * checks the final listing before a draft enters pending review.</td></tr>
 * <tr id="task-2-4"><th scope="row">2.4 AI-Assisted Description</th><td>
 * {@link AiClient#generateDescription} builds and checks suggestions at three lengths. In the
 * {@link MarketplaceApp#editor editor}, sellers can edit, apply or discard suggestions; a failed
 * request leaves the draft editable.</td></tr>
 * <tr id="task-2-5"><th scope="row">2.5 My Listings</th><td>
 * {@link MarketplaceApp#browse My listings} shows the seller's own inventory and previews.
 * {@link MarketplaceService#saveListing} and {@link MarketplaceService#removeListing} check
 * ownership and listing state before changes.</td></tr>
 * <tr id="task-2-6"><th scope="row">2.6 Offer and Request Management</th><td>
 * Sellers may {@link MarketplaceService#counter counter}, {@link MarketplaceService#accept accept}
 * or {@link MarketplaceService#declineOrWithdraw decline} eligible requests. Acceptance stores
 * the agreed terms; expired unaccepted borrowing requests are rejected automatically.</td></tr>
 * <tr id="task-2-7"><th scope="row">2.7 Manage Seller Profile</th><td>
 * {@link MarketplaceService#updateProfile} authorizes profile changes and allows sellers to edit
 * their bio and preferred meet-up locations in addition to shared profile fields.</td></tr>
 * <tr id="task-2-8"><th scope="row">2.8 Seller Notification Board</th><td>
 * The shared {@link MarketplaceApp#notifications board} includes seller-specific approvals,
 * requests, ratings and deal updates. {@link MarketplaceService#unread} supplies the unread badge.</td></tr>
 * <tr id="task-2-9"><th scope="row">2.9 Seller Statistics</th><td>
 * {@link MarketplaceService#statistics} aggregates views, requests and completed deals by week
 * or month. {@link MarketplaceApp#stats} shows charts and the review average, saves metric choices,
 * and exports PDF or Excel.</td></tr>
 * <tr id="task-2-10"><th scope="row">2.10 Review and Feedback Handling</th><td>
 * {@link MarketplaceApp#reviews} shows feedback with reply templates and analytics. The seller
 * can {@link MarketplaceService#reply reply to the reviewer}, {@link MarketplaceService#report flag
 * feedback} and {@link MarketplaceService#storeSentiment save a validated AI sentiment}.</td></tr>
 * </tbody>
 * </table>
 *
 * <table>
 * <caption>Administrator tasks</caption>
 * <thead><tr><th scope="col">Task</th><th scope="col">Behavior and implementation</th></tr></thead>
 * <tbody>
 * <tr id="task-3-1"><th scope="row">3.1 Administrator Login</th><td>
 * {@link MarketplaceService#seedAdmin} initializes the development account when needed. The shared
 * {@link MarketplaceService#login login} checks the administrator role and account status.</td></tr>
 * <tr id="task-3-2"><th scope="row">3.2 Listing Review and Approval</th><td>
 * {@link MarketplaceApp#browse Review submissions} offers pending listing inspection and batch
 * actions. {@link MarketplaceService#moderate} rechecks the revision, requires a rejection reason
 * and notifies the seller.</td></tr>
 * <tr id="task-3-3"><th scope="row">3.3 Manage Users</th><td>
 * {@link MarketplaceApp#users} shows searchable accounts and allowed actions. The service
 * {@link MarketplaceService#addAccount creates accounts}, {@link MarketplaceService#userDetail
 * scopes account inspection} and {@link MarketplaceService#accountStatus enforces lifecycle changes}
 * without destroying transaction history.</td></tr>
 * <tr id="task-3-4"><th scope="row">3.4 Manage Administrator Profile</th><td>
 * {@link MarketplaceApp#profile} exposes shared profile fields for administrators.
 * {@link MarketplaceService#updateProfile} checks the current password and revokes sessions on
 * password change.</td></tr>
 * <tr id="task-3-5"><th scope="row">3.5 All Deals</th><td>
 * {@link MarketplaceService#deals} projects deals across accounts for administrators. The
 * {@link MarketplaceApp#deals table} filters and exports administered records as CSV or Excel.
 * A borrowing deal stays highlighted after its due time until the seller
 * {@link MarketplaceService#confirmBorrowReturn confirms receipt}, even after its system return.</td></tr>
 * <tr id="task-3-6"><th scope="row">3.6 Administrator Notification Board</th><td>
 * The shared {@link MarketplaceApp#notifications board} filters submissions, reports and account
 * updates by category, date and urgency. {@link MarketplaceService#notificationAction} scopes
 * read, archive, restore and delete operations to the administrator's own notices.</td></tr>
 * <tr id="task-3-7"><th scope="row">3.7 Manage All Listings</th><td>
 * Administrators can create for a seller using {@link MarketplaceApp#editor}, review and edit
 * listings, {@link MarketplaceService#removeListing take down or soft-delete} listings, and
 * inspect their {@link MarketplaceService#versions version history}. The {@link MarketplaceService#reports
 * reports list} shows the current target state; {@link MarketplaceService#decideReport} prevents
 * another takedown of the same listing.</td></tr>
 * <tr id="task-3-8"><th scope="row">3.8 Seller Ratings</th><td>
 * {@link MarketplaceApp#reviews} filters reviews by user, rating and date. The administrator can
 * {@link MarketplaceService#adminReviewDetail inspect the original deal},
 * {@link MarketplaceService#hideReview hide a review with a reason} or
 * {@link MarketplaceService#decideReport record a report decision}; hidden reviews stay out of public
 * lists and averages. Already moderated targets can be reviewed without another takedown or hide.</td></tr>
 * </tbody>
 * </table>
 */
package com.hkust.marketplace;
