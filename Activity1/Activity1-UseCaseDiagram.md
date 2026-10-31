/''/

@startuml
left to right direction
skinparam packageStyle rectangle

actor User
actor Buyer
actor Seller
actor Admin

User <|-- Buyer
User <|-- Seller
User <|-- Admin

rectangle "HKUST Marketplace System" {
  usecase "Login" as UC_Login
  usecase "Manage Profile" as UC_Profile
  usecase "Manage Notifications" as UC_Notif

  usecase "Register as Buyer" as UC_RegBuyer
  usecase "View Listings" as UC_Browse
  usecase "Chat" as UC_Chat
  usecase "Make Offer" as UC_MakeOffer
  usecase "Manage Borrow" as UC_ManageBorrow
  usecase "Claim Giveaway" as UC_Claim
  usecase "Manage Favorites & BookMark" as UC_Fav
  usecase "Manage Following" as UC_Fol
  usecase "Rate Seller" as UC_Rate
  usecase "View My Deals History" as UC_Deals
  usecase "Report Listing" as UC_ReportList

  usecase "Register as Seller" as UC_RegSeller
  usecase "Create Listing" as UC_CreateListing
  usecase "Manage My Listings" as UC_MyListings
  usecase "Manage Income Deals" as UC_ManageIncomeDeals
  usecase "Generate AI-Assisted Description" as UC_AIDesc
  usecase "View Seller Stats" as UC_Stats
  usecase "Handle Reviews" as UC_Reviews

  usecase "Review & Approve Listings" as UC_Approve
  usecase "Manage All Users" as UC_ManageUsers
  usecase "Manage All Listings" as UC_ManageListings
  usecase "Handle Reported Listing" as UC_HandleReport
  usecase "Manage Seller Ratings" as UC_RatingsOverview
  usecase "View All Deals Record" as UC_AllDeals
}

User --> UC_Login
User --> UC_Profile
User --> UC_Notif

Buyer --> UC_RegBuyer
Buyer --> UC_Browse
Buyer --> UC_Chat
Buyer --> UC_MakeOffer
Buyer --> UC_ManageBorrow
Buyer --> UC_Claim
Buyer --> UC_Fav
Buyer --> UC_Fol
Buyer --> UC_Rate
Buyer --> UC_Deals
Buyer --> UC_ReportList

Seller --> UC_RegSeller
Seller --> UC_CreateListing
Seller --> UC_MyListings
Seller --> UC_ManageIncomeDeals
Seller --> UC_Chat
Seller --> UC_AIDesc
Seller --> UC_Stats
Seller --> UC_Reviews

Admin --> UC_Approve
Admin --> UC_ManageUsers
Admin --> UC_ManageListings
Admin --> UC_HandleReport
Admin --> UC_RatingsOverview
Admin --> UC_AllDeals

@enduml
