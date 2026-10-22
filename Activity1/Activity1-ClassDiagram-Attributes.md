# Activity 1 — Class Diagram (Attributes, Operations, Enumerations)

Companion to `Activity1-ClassDiagram-Classes.md` (Figure 1).

Amounts use `BigDecimal`; timestamps use `DateTime` (second precision, one time zone); durations use `Duration`. A trailing `?` marks an attribute that may be null.

## Table 1 — Attributes

| Class | Attributes |
|---|---|
| **User** (abstract) | `-username : String` · `-passwordHash : String` · `-fullName : String` · `-email : String?` · `-role : UserRole` · `-accountStatus : AccountStatus` · `-profilePicture : String?` · `-createdAt : DateTime` · `-lastLoginAt : DateTime?` · `-deletedAt : DateTime?` |
| **Buyer** | `-residenceHall : String?` |
| **Seller** | `-bio : String?` · `-preferredMeetupLocations : List<String>` · `-averageRating : Double?` · `-isVerified : boolean` |
| **Admin** | `-adminLevel : AdminLevel` |
| **Listing** | `-title : String?` · `-description : String?` · `-listingType : ListingType` · `-price : BigDecimal?` · `-condition : ItemCondition?` · `-meetupLocation : String?` · `-status : ListingStatus` · `-lendingDuration : Duration?` · `-createdAt : DateTime` · `-submittedAt : DateTime?` · `-postedDate : DateTime?` · `-updatedAt : DateTime` · `-viewCount : int` · `-rejectionReason : String?` · `-removalReason : String?` · `-deletedAt : DateTime?` |
| **Photo** | `-url : String` · `-isPrimary : boolean` |
| **Offer** | `-proposedPrice : BigDecimal` · `-counterPrice : BigDecimal?` · `-status : OfferStatus` · `-createdAt : DateTime` · `-updatedAt : DateTime` |
| **BorrowRequest** | `-startDate : DateTime` · `-endDate : DateTime` · `-counterStartDate : DateTime?` · `-counterEndDate : DateTime?` · `-status : BorrowStatus` · `-createdAt : DateTime` · `-updatedAt : DateTime` |
| **Claim** | `-status : ClaimStatus` · `-createdAt : DateTime` · `-updatedAt : DateTime` |
| **Deal** | `-dealType : DealType` · `-acceptedAt : DateTime` · `-startDate : DateTime` · `-endDate : DateTime?` · `-completeDate : DateTime?` · `-finalPrice : BigDecimal?` · `-status : DealStatus` |
| **Rating** | `-score : int` (1..5) · `-comment : String` · `-isAnonymous : boolean` · `-isHidden : boolean` · `-helpfulCount : int` · `-reply : String?` · `-repliedAt : DateTime?` · `-createdAt : DateTime` |
| **Notification** | `-type : NotificationType` · `-subjectRef : String?` · `-message : String` · `-priority : NotificationPriority` · `-isRead : boolean` · `-isArchived : boolean` · `-createdAt : DateTime` |
| **ChatThread** | `-createdAt : DateTime` · `-lastMessageAt : DateTime?` |
| **ChatMessage** | `-content : String` · `-messageType : MessageType` · `-proposalPrice : BigDecimal?` · `-proposalStartDate : DateTime?` · `-proposalEndDate : DateTime?` · `-createdAt : DateTime` |
| **Category** | `-name : String` |
| **Report** | `-reason : String` · `-status : ReportStatus` · `-resolutionNote : String?` · `-createdAt : DateTime` · `-resolvedAt : DateTime?` |

## Table 2 — Operations

| Class | Operations |
|---|---|
| **User** | `login(username, password)` · `register(profile)` · `updateProfile(profile)` · `logout()` |
| **Buyer** | `makeOffer(listing, price)` · `requestBorrow(listing, startDate, endDate)` · `claimItem(listing)` · `addFavourite(listing)` · `followSeller(seller)` · `rateSeller(deal, score, comment, isAnonymous)` |
| **Seller** | `createListing(data)` · `editListing(listing, data)` · `deleteListing(listing)` · `respondToOffer(offer, decision)` · `replyToReview(rating, reply)` · `flagReview(rating, reason)` |
| **Admin** | `approveListing(listing)` · `rejectListing(listing, reason)` · `removeListing(listing, reason)` · `deactivateUser(user)` · `deleteUser(user)` · `exportDeals(filter)` |
| **Listing** | `updateStatus(status)` · `markUnavailable()` · `incrementViewCount()` · `isAvailable()` |
| **Photo** | `setAsPrimary()` · `validateFormat()` |
| **Offer** | `accept()` · `reject()` · `counter(price)` · `withdraw()` · `cancel()` |
| **BorrowRequest** | `approve()` · `reject()` · `counter(startDate, endDate)` · `withdraw()` · `cancel()` · `isOverdue()` |
| **Claim** | `accept()` · `decline()` · `withdraw()` · `cancel()` |
| **Deal** | `markComplete()` · `selfReturn()` · `autoReturn()` · `isOverdue()` |
| **Rating** | `hide(reason)` · `reply(text)` · `markHelpful()` |
| **Notification** | `markAsRead()` · `archive()` · `delete()` · `isUnread()` |
| **ChatThread** | `postMessage(sender, content, messageType)` · `getMessages()` |
| **ChatMessage** | `isFormalOffer()` · `snapshotProposal()` |
| **Category** | — |
| **Report** | `resolve(note)` · `dismiss(note)` |

## Table 3 — Enumerations

| Enumeration | Values |
|---|---|
| `UserRole` | `BUYER`, `SELLER`, `ADMIN` |
| `AccountStatus` | `ACTIVE`, `DEACTIVATED`, `DELETED` |
| `AdminLevel` | `ADMIN`, `SUPER_ADMIN` |
| `ListingType` | `SELL`, `LEND`, `GIVEAWAY` |
| `ItemCondition` | `NEW`, `LIKE_NEW`, `USED`, `FOR_PARTS` |
| `ListingStatus` | `DRAFT`, `PENDING`, `LIVE`, `RESERVED`, `REJECTED`, `REMOVED`, `SOLD`, `LENT`, `GIVEN` |
| `OfferStatus` | `PENDING`, `ACCEPTED`, `REJECTED`, `COUNTERED`, `WITHDRAWN`, `CANCELLED` |
| `BorrowStatus` | `PENDING`, `COUNTERED`, `APPROVED`, `REJECTED`, `WITHDRAWN`, `CANCELLED` |
| `ClaimStatus` | `PENDING`, `ACCEPTED`, `DECLINED`, `WITHDRAWN`, `CANCELLED` |
| `DealType` | `BOUGHT`, `BORROWED`, `RECEIVED` |
| `DealStatus` | `ACTIVE`, `COMPLETED`, `RETURNED`, `OVERDUE`, `CANCELLED` |
| `MessageType` | `TEXT`, `FORMAL_OFFER` |
| `NotificationPriority` | `NORMAL`, `URGENT` |
| `NotificationType` | `OFFER_UPDATE`, `BORROW_UPDATE`, `CLAIM_UPDATE`, `NEW_REQUEST`, `NEW_MESSAGE`, `BORROW_REMINDER`, `LISTING_SUBMITTED`, `LISTING_APPROVED`, `LISTING_REJECTED`, `LISTING_REMOVED`, `DEAL_COMPLETED`, `RATING_RECEIVED`, `REVIEW_REPLY`, `FOLLOWED_SELLER_LISTING`, `REPORT_UPDATE`, `ACCOUNT_UPDATE`, `ANNOUNCEMENT` |
| `ReportStatus` | `PENDING`, `REVIEWED`, `DISMISSED` |
