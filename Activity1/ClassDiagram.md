
# Activity 1 — UML Class Diagram (HKUST Marketplace, COMP3111)

```mermaid
classDiagram
    direction TB

    %% ============================ ABSTRACT USER ============================
    class User {
        <<abstract>>
    }

    class Buyer {

    }

    class Seller {

    }

    class Admin {

    }

    %% ============================ CORE ENTITIES ============================
    class Listing {

    }

    class Photo {

    }

    class Offer {

    }

    class BorrowRequest {

    }

    class Deal {

    }

    class Rating {

    }

    class Notification {

    }

    class ChatMessage {

    }

    class Category {

    }

    %% ============================ GENERALIZATION ============================
    User <|-- Buyer
    User <|-- Seller
    User <|-- Admin

    %% ======================= SELLER / LISTING / PHOTO =======================
    Seller "1" *-- "0..*" Listing : posts
    Listing "1" *-- "0..*" Photo : composed of

    %% ==================== BUYER OWNED TRANSACTION OBJECTS ===================
    Buyer "1" -- "0..*" Offer : makes
    Buyer "1" -- "0..*" BorrowRequest : submits
    Buyer "1" -- "0..*" Deal : owns

    %% ========================= LISTING AGGREGATIONS =========================
    Listing "1" -- "0..*" Offer : receivesOffer
    Listing "1" -- "0..*" BorrowRequest : receivesBorrow

    %% ============================ RATING LINK ==============================
    Buyer "1" -- "0..*" Rating : gives
    Seller "1" -- "0..*" Rating : receivesRating
    Rating "0..1" -- "1" Deal : follows

    %% ========================== NOTIFICATIONS ===============================
    User "1" *-- "0..*" Notification : receivesNotification

    %% ============================ CHAT CONTEXT ==============================
    Listing "1" *-- "0..*" ChatMessage : has thread
    Buyer "1" -- "0..*" ChatMessage : BuyerSends
    Seller "1" -- "0..*" ChatMessage : SellerSends

    %% ============================== DEAL LINKS ==============================
    Deal "0..*" -- "1" Listing : concerns
    Deal "0..*" -- "1" Buyer : purchased by
    Deal "0..*" -- "1" Seller : sold by

    %% ============================== CATEGORIES ==============================
    Listing "0..*" -- "1" Category : primaryCategory
    Listing "0..*" -- "0..1" Category : secondaryCategory

    %% 交易结果。待考虑：可以在user specification提及，也许不需要在class diagram中明确关联
    %% Offer "0..1" -- "0..1" Deal : Offer results in
    %% BorrowRequest "0..1" -- "0..1" Deal : Borrow results in
    %% ChatMessage "0..1" -- "0..1" Offer : formal offer

    %% ==================== Admin 管理 ===================
    Admin "0..*" -- "0..*" User : manages
    Admin "0..*" -- "0..*" Listing : moderates
    Admin "0..*" -- "0..*" Rating : hides
    Admin "0..1" -- "0..*" Admin : managesOtherAdmin 
    %% only used when the admin == superAdmin

    %% ==================== 收藏、书签、关注（多对多关联） ===================
    Buyer "0..*" -- "0..*" Listing : favorites
    Buyer "0..*" -- "0..*" Category : bookmarks
    Buyer "0..*" -- "0..*" Seller : follows

```
