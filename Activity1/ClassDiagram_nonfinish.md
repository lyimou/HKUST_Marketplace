# Activity 1 — UML Class Diagram (HKUST Marketplace, COMP3111)

```mermaid
classDiagram
    direction TB

    %% ============================ ABSTRACT USER ============================
    class User {
        <<abstract>>
        -userId : String
        -username : String
        -password : String
        -fullName : String
        -email : String
        -role : UserRole
        -profilePicture : String
        +login(username : String, password : String) boolean
        +register(username : String, fullName : String, password : String, email : String) boolean
        +updateProfile(fullName : String, password : String, profilePicture : String) boolean
        +logout() void
        +getRole() UserRole
    }

    class Buyer {
        -residenceHall : String
        -savedCategories : List~Category~
        -followedSellers : List~Seller~
        +makeOffer(listing : Listing, proposedPrice : Double) Offer
        +requestBorrow(listing : Listing, startDate : Date, endDate : Date) BorrowRequest
        +claimItem(listing : Listing) Deal
        +addFavourite(listing : Listing) void
        +followSeller(seller : Seller) void
        +rateSeller(seller : Seller, score : int, comment : String, isAnonymous : boolean) Rating
    }

    class Seller {
        -bio : String
        -preferredMeetupLocations : List~String~
        -averageRating : Double
        +createListing(listing : Listing) Listing
        +editListing(listing : Listing) boolean
        +deleteListing(listingId : String) boolean
        +respondToOffer(offer : Offer, decision : OfferStatus) void
        +replyToReview(rating : Rating, reply : String) void
        +replyToBorrowRequest(request : BorrowRequest, approved : boolean) void
    }

    class Admin {
        -adminLevel : int
        +approveListing(listing : Listing) void
        +rejectListing(listing : Listing, reason : String) void
        +deactivateUser(user : User) void
        +exportDeals(format : String) File
        +manageUser(user : User) void
    }

    %% ============================ CORE ENTITIES ============================
    class Listing {
        -listingId : String
        -title : String
        -description : String
        -listingType : ListingType
        -price : Double
        -condition : ItemCondition
        -meetupLocation : String
        -status : ListingStatus
        -postedDate : Date
        -viewCount : int
        +updateStatus(status : ListingStatus) void
        +markAsUnavailable() void
        +incrementViewCount() void
        +isAvailable() boolean
    }

    class Photo {
        -photoId : String
        -url : String
        -isPrimary : boolean
        +upload() boolean
        +setAsPrimary() void
        +delete() boolean
    }

    class Offer {
        -offerId : String
        -proposedPrice : Double
        -status : OfferStatus
        -createdAt : DateTime
        +accept() void
        +reject() void
        +counter(newPrice : Double) Offer
    }

    class BorrowRequest {
        -requestId : String
        -startDate : Date
        -endDate : Date
        -status : BorrowStatus
        +approve() void
        +reject() void
        +cancel() void
        +isOverdue() boolean
    }

    class Deal {
        -dealId : String
        -dealType : DealType
        -startDate : Date
        -endDate : Date
        -completeDate : Date
        -status : DealStatus
        +markComplete() void
        +selfReturn() void
        +autoReturn() void
        +getOutcome() String
    }

    class Rating {
        -ratingId : String
        -score : int
        -comment : String
        -isAnonymous : boolean
        -createdAt : DateTime
        +flagAsInappropriate() void
        +addReply(reply : String) void
    }

    class Notification {
        -notificationId : String
        -type : NotificationType
        -message : String
        -isRead : boolean
        -isArchived : boolean
        -createdAt : DateTime
        +markAsRead() void
        +archive() void
        +delete() void
        +isPriority() boolean
    }

    class ChatMessage {
        -messageId : String
        -content : String
        -messageType : MessageType
        -createdAt : DateTime
        +send() boolean
        +search(keyword : String) List~ChatMessage~
        +isFormalOffer() boolean
    }

    class Category {
        -categoryId : String
        -name : String
        +getListings() List~Listing~
        +isPrimaryFor(listing : Listing) boolean
    }

    %% ============================ ENUMERATIONS ============================
    class UserRole {
        <<enumeration>>
        BUYER
        SELLER
        ADMIN
    }

    class ListingType {
        <<enumeration>>
        SELL
        LEND
        GIVEAWAY
    }

    class ItemCondition {
        <<enumeration>>
        NEW
        LIKE_NEW
        USED
        FOR_PARTS
    }

    class ListingStatus {
        <<enumeration>>
        PENDING
        LIVE
        RESERVED
        REJECTED
        SOLD
        LENT
        GIVEN
    }

    class OfferStatus {
        <<enumeration>>
        PENDING
        ACCEPTED
        REJECTED
        COUNTERED
    }

    class BorrowStatus {
        <<enumeration>>
        PENDING
        APPROVED
        ACTIVE
        RETURNED
        OVERDUE
        REJECTED
        CANCELLED
    }

    class DealType {
        <<enumeration>>
        BOUGHT
        BORROWED
        RECEIVED
    }

    class DealStatus {
        <<enumeration>>
        ACTIVE
        COMPLETED
        RETURNED
        OVERDUE
        CANCELLED
    }

    class MessageType {
        <<enumeration>>
        TEXT
        FORMAL_OFFER
    }

    class NotificationType {
        <<enumeration>>
        OFFER_UPDATE
        NEW_MESSAGE
        BORROW_REMINDER
        LISTING_APPROVED
        LISTING_REJECTED
        LISTING_REMOVED
        RATING_RECEIVED
        ACCOUNT_UPDATE
        ANNOUNCEMENT
    }

    %% ============================ GENERALIZATION ============================
    User <|-- Buyer
    User <|-- Seller
    User <|-- Admin

    %% ======================= SELLER / LISTING / PHOTO =======================
    Seller "1" *-- "0..*" Listing : posts
    Listing "1" *-- "0..*" Photo : composed of

    %% ==================== BUYER OWNED TRANSACTION OBJECTS ===================
    Buyer "1" *-- "0..*" Offer : makes
    Buyer "1" *-- "0..*" BorrowRequest : submits
    Buyer "1" *-- "0..*" Deal : owns

    %% ========================= LISTING AGGREGATIONS =========================
    Listing "1" o-- "0..*" Offer : receives
    Listing "1" o-- "0..*" BorrowRequest : receives

    %% ============================ RATING LINK ==============================
    Buyer "1" -- "0..*" Rating : gives
    Seller "1" -- "0..*" Rating : receives
    Rating "0..*" -- "1" Deal : follows

    %% ========================== NOTIFICATIONS ===============================
    User "1" *-- "0..*" Notification : receives

    %% ============================ CHAT CONTEXT ==============================
    Listing "1" *-- "0..*" ChatMessage : has thread
    Buyer "1" -- "0..*" ChatMessage : sends
    Seller "1" -- "0..*" ChatMessage : sends

    %% ============================== DEAL LINKS ==============================
    Deal "0..*" --> "1" Listing : concerns
    Deal "0..*" --> "1" Buyer : purchased by
    Deal "0..*" --> "1" Seller : sold by

    %% ============================== CATEGORIES ==============================
    Listing "0..*" --> "1" Category : primaryCategory
    Listing "0..*" --> "0..1" Category : secondaryCategory

    %% 交易结果。待考虑：可以在user specification提及，也许不需要在class diagram中明确关联
    %% Offer "0..1" -- "0..1" Deal : results in
    %% BorrowRequest "0..1" -- "0..1" Deal : results in
    %% ChatMessage "0..1" -- "0..1" Offer : formal offer

    %% ==================== Admin 管理 ===================
    Admin "1" -- "0..*" User : manages
    Admin "1" -- "0..*" Listing : moderates
    Admin "1" -- "0..*" Rating : hides

    %% ==================== 收藏、书签、关注（多对多关联） ===================
    Buyer "0..*" -- "0..*" Listing : favorites
    Buyer "0..*" -- "0..*" Category : bookmarks
    Buyer "0..*" -- "0..*" Seller : follows

```
