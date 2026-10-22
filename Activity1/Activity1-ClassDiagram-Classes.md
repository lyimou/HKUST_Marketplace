# Activity 1 — Class Diagram (Classes and Associations)

Figure 1 shows the domain model: 16 classes, their associations and multiplicities.

Attributes, operations and enumerations are listed separately in
`Activity1-ClassDiagram-Attributes.md` (Tables 1–3).

## Figure 1 — Domain model

```mermaid
classDiagram
    direction TB

    class User {
        <<abstract>>
    }
    class Buyer
    class Seller
    class Admin
    class Listing
    class Photo
    class Offer
    class BorrowRequest
    class Claim
    class Deal
    class Rating
    class Notification
    class ChatThread
    class ChatMessage
    class Category
    class Report

    User <|-- Buyer
    User <|-- Seller
    User <|-- Admin
    Seller "1" *-- "0..*" Listing : posts
    Listing "1" *-- "0..6" Photo : has photo
    Buyer "1" -- "0..*" Offer : makes offer
    Buyer "1" -- "0..*" BorrowRequest : submits borrow request
    Buyer "1" -- "0..*" Claim : submits claim
    Listing "1" -- "0..*" Offer : receives offer
    Listing "1" -- "0..*" BorrowRequest : receives borrow request
    Listing "1" -- "0..*" Claim : receives claim
    Buyer "1" -- "0..*" Rating : writes rating
    Seller "1" -- "0..*" Rating : receives rating
    Rating "0..1" -- "1" Deal : evaluates deal
    User "1" *-- "0..*" Notification : receives notification
    Listing "1" -- "0..*" ChatThread : hosts thread
    Buyer "1" -- "0..*" ChatThread : joins as buyer
    Seller "1" -- "0..*" ChatThread : joins as seller
    ChatThread "1" *-- "0..*" ChatMessage : contains message
    User "1" -- "0..*" ChatMessage : sends message
    ChatMessage "0..*" -- "0..1" Offer : proposes offer
    ChatMessage "0..*" -- "0..1" BorrowRequest : proposes borrow
    Deal "0..*" -- "1" Listing : concerns listing
    Deal "0..*" -- "1" Buyer : involves buyer
    Deal "0..*" -- "1" Seller : involves seller
    Listing "0..*" -- "0..1" Category : primary category
    Listing "0..*" -- "0..1" Category : secondary category
    User "1" -- "0..*" Report : submits report
    Report "0..*" -- "0..1" Listing : reports listing
    Report "0..*" -- "0..1" Rating : reports rating
    Admin "0..*" -- "0..*" Report : handles report
    Admin "0..*" -- "0..*" User : manages user
    Admin "0..*" -- "0..*" Listing : moderates listing
    Admin "0..*" -- "0..*" Rating : moderates rating
    Admin "0..1" -- "0..*" Admin : supervises admin
    Buyer "0..*" -- "0..*" Listing : favorites listing
    Buyer "0..*" -- "0..*" Category : bookmarks category
    Buyer "0..*" -- "0..*" Seller : follows seller
    Offer "0..1" -- "0..1" Deal : offer results in deal
    BorrowRequest "0..1" -- "0..1" Deal : borrow results in deal
    Claim "0..1" -- "0..1" Deal : claim results in deal
```

## Notation

| Symbol | Meaning |
|---|---|
| `<\|--` | Generalization |
| `*--` | Composition (the part cannot exist without the whole) |
| `--` | Association |
| `"1"` / `"0..1"` / `"0..*"` | Multiplicity, read as "instances of the class at that end per one instance of the other end" |
