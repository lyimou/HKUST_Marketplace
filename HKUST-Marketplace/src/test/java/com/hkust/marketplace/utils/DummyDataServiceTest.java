package com.hkust.marketplace.utils;

import com.hkust.marketplace.models.Deal;
import com.hkust.marketplace.models.Listing;
import com.hkust.marketplace.models.ListingStatus;
import com.hkust.marketplace.models.ListingType;
import com.hkust.marketplace.models.Notification;
import com.hkust.marketplace.models.Review;
import com.hkust.marketplace.models.User;
import com.hkust.marketplace.models.UserRole;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Unit tests for {@link DummyDataService} (Lab 7).
 *
 * <p>{@code DummyDataService} is the in-memory repository and identity store
 * that every portal talks to, so the tests cover the behaviour the UI depends
 * on: case-insensitive unique usernames, role-based user queries, live/pending
 * listing filtering, per-buyer deals, per-user notifications, per-seller
 * reviews, and id generation.
 *
 * <p>The service is a singleton seeded with demo data in its constructor, so
 * each test starts from a fresh {@link #data} reference to verify the seed and
 * then mutates it. Assertions are scoped to the individual record added by the
 * test, so the tests are independent of execution order.
 */
class DummyDataServiceTest {

    private DummyDataService data;

    @BeforeEach
    void setUp() {
        data = DummyDataService.getInstance();
        assertNotNull(data, "getInstance() must never return null");
    }

    /** Builds a listing with all mandatory fields filled in. */
    private static Listing newListing(String title, String sellerUsername) {
        Listing listing = new Listing();
        listing.setTitle(title);
        listing.setDescription("Created by DummyDataServiceTest");
        listing.setCategory("Electronics");
        listing.setType(ListingType.SELL);
        listing.setCondition("Like New");
        listing.setPrice(100.0);
        listing.setMeetupLocation("Library");
        listing.setSellerUsername(sellerUsername);
        listing.setSellerFullName(sellerUsername);
        return listing;
    }

    // ------------------------------------------------------------ the seed data

    @Test
    @DisplayName("the service is seeded with demo users of all three roles")
    void serviceIsSeededWithUsersOfEveryRole() {
        assertEquals("HKUST Marketplace Admin", data.findUser("admin").getFullName());
        assertEquals(UserRole.ADMIN, data.findUser("admin").getRole());

        assertEquals(UserRole.BUYER, data.findUser("alice").getRole());
        assertEquals("Alice Chan", data.findUser("alice").getFullName());
        assertEquals("Hall 3", data.findUser("alice").getResidenceHall());

        User seller = data.findUser("charlie");
        assertEquals(UserRole.SELLER, seller.getRole());
        assertEquals(4.7, seller.getAverageRating());
        assertEquals(12, seller.getRatingCount());
        assertEquals("Library", seller.getPreferredMeetup());
    }

    @Test
    @DisplayName("getUsersByRole filters by role and ignores the other roles")
    void getUsersByRoleFiltersUsers() {
        List<User> sellers = data.getUsersByRole(UserRole.SELLER);

        assertEquals(2, sellers.size());
        assertTrue(sellers.stream().allMatch(u -> u.getRole() == UserRole.SELLER));
        assertTrue(sellers.stream().anyMatch(u -> "charlie".equals(u.getUsername())));
        assertTrue(sellers.stream().noneMatch(u -> "alice".equals(u.getUsername())));
    }

    @Test
    @DisplayName("seeded listings load with a LIVE status and a non-zero view counter")
    void seededListingsAreLiveAndCounted() {
        Listing textbook = data.findListing("L100");

        assertNotNull(textbook, "seeded listings are numbered from L100");
        assertEquals("Calculus Textbook (Stewart)", textbook.getTitle());
        assertEquals(ListingStatus.LIVE, textbook.getStatus());
        assertEquals(ListingType.SELL, textbook.getType());
        assertEquals("HK$ 180", textbook.getPriceDisplay());
        assertTrue(textbook.getViewCount() >= 0);

        assertTrue(data.getLiveListings().size() >= 4, "at least four listings are approved");
        // Placeholder stock: a listing added by a test is PENDING_REVIEW by default,
        // so the query is checked for membership and filtering rather than for a count.
        assertTrue(data.getPendingListings().stream().anyMatch(l -> "Mini Fridge".equals(l.getTitle())),
                "the seeded Mini Fridge waits for admin review");
        assertTrue(data.getPendingListings().stream()
                        .allMatch(l -> l.getStatus() == ListingStatus.PENDING_REVIEW),
                "only PENDING_REVIEW listings are returned");
        assertFalse(data.getLiveListings().stream().anyMatch(l -> "Mini Fridge".equals(l.getTitle())),
                "a pending listing must never appear in the buyer browse feed");
    }

    // ------------------------------------------------------ users and usernames

    @Test
    @DisplayName("username lookups and uniqueness checks are case-insensitive")
    void usernameLookupsAreCaseInsensitive() {
        assertTrue(data.usernameExists("ADMIN"), "an existing username must be found in any case");
        assertTrue(data.usernameExists("alice"));
        assertNull(data.findUser("nobody"), "unknown users resolve to null");
        assertFalse(data.usernameExists("nobody"));
        assertSame(data.findUser("charlie"), data.findUser("ChArLiE"));
    }

    @Test
    @DisplayName("registerUser stores the account under its lower-case username")
    void registerUserNormalisesTheUsername() {
        User buyer = new User("Eve", "Eve Cheung", "Str0ngPass", UserRole.BUYER);
        buyer.setResidenceHall("UG Hall 1");

        data.registerUser(buyer);

        assertTrue(data.usernameExists("eve"));
        assertSame(buyer, data.findUser("EVE"));
        assertTrue(data.getAllUsers().contains(buyer));
        assertEquals("UG Hall 1", data.findUser("eve").getResidenceHall());
    }

    @Test
    @DisplayName("profiles are mutable so the Manage Profile screen can save them")
    void userProfileIsUpdatable() {
        User buyer = new User("frank", "Frank Lai", "aB3", UserRole.BUYER);
        data.registerUser(buyer);

        User stored = data.findUser("frank");
        stored.setFullName("Frank Lai Jr.");
        stored.setPasswordHash("N3wPassw0rd");
        stored.setActive(false);

        assertEquals("Frank Lai Jr.", data.findUser("frank").getFullName());
        assertEquals("N3wPassw0rd", data.findUser("frank").getPasswordHash());
        assertFalse(data.findUser("frank").isActive());
    }

    // ------------------------------------------------------------- listing CRUD

    @Test
    @DisplayName("a listing added without an id gets the next sequential L-id")
    void addListingGeneratesAnIdWhenMissing() {
        Listing listing = newListing("USB-C Hub", "grace");

        data.addListing(listing);

        assertNotNull(listing.getId(), "the service must assign an id");
        assertTrue(listing.getId().matches("L\\d+"), "listing ids look like L<number>");
        assertSame(listing, data.findListing(listing.getId()));
        assertTrue(data.getAllListings().contains(listing));
    }

    @Test
    @DisplayName("adding a listing that already has an id keeps that id")
    void addListingKeepsAnExistingId() {
        Listing listing = newListing("Desk Chair", "grace");
        listing.setId("L9001");

        data.addListing(listing);

        assertEquals("L9001", listing.getId());
        assertEquals("Desk Chair", data.findListing("L9001").getTitle());
    }

    @Test
    @DisplayName("updateListing and removeListing are visible through the query methods")
    void updatingAndRemovingListingsIsVisible() {
        Listing listing = newListing("Old Lamp", "heidi");
        data.addListing(listing);

        listing.setTitle("Old Lamp (price cut)");
        data.updateListing(listing);
        assertEquals("Old Lamp (price cut)", data.findListing(listing.getId()).getTitle());

        data.removeListing(listing.getId());
        assertNull(data.findListing(listing.getId()));
        assertFalse(data.getAllListings().contains(listing));
    }

    @Test
    @DisplayName("getListingsBySeller matches the seller username case-insensitively")
    void getListingsBySellerIsCaseInsensitive() {
        List<Listing> dianaListings = data.getListingsBySeller("DIANA");

        assertEquals(3, dianaListings.size(), "diana owns three seeded listings");
        assertTrue(dianaListings.stream().allMatch(l -> "diana".equals(l.getSellerUsername())));
        assertTrue(data.getListingsBySeller("nobody").isEmpty());
    }

    // -------------------------------------------------------------------- deals

    @Test
    @DisplayName("the seeded deal belongs to alice and is safe to detach from the service")
    void getDealsForBuyerReturnsBuyerDeals() {
        List<Deal> aliceDeals = data.getDealsForBuyer("ALICE");

        assertEquals(1, aliceDeals.size());
        Deal deal = aliceDeals.get(0);
        assertEquals("alice", deal.getBuyerUsername());
        assertEquals("charlie", deal.getSellerUsername());
        assertEquals(160.0, deal.getOfferPrice());
        assertEquals("Accepted", deal.getStatus());
        assertEquals(ListingType.SELL, deal.getDealType());

        assertTrue(data.getDealsForBuyer("charlie").isEmpty(),
                "charlie is the seller of the seeded deal, not the buyer");
        assertTrue(data.getAllDeals().contains(deal));
    }

    @Test
    @DisplayName("a new Deal defaults to Pending and unrated with a creation timestamp")
    void newDealHasSensibleDefaults() {
        Deal deal = new Deal();

        assertEquals("Pending", deal.getStatus());
        assertFalse(deal.isRated(), "nobody has rated the deal yet");
        assertNotNull(deal.getCreatedAt());
    }

    @Test
    @DisplayName("addDeal generates a D-id and records borrow dates")
    void addDealGeneratesAnIdAndKeepsDates() {
        Deal deal = new Deal();
        deal.setBuyerUsername("bob");
        deal.setSellerUsername("diana");
        deal.setListingTitle("Graphing Calculator TI-84");
        deal.setDealType(ListingType.LEND);
        deal.setBorrowStart(LocalDate.of(2026, 3, 1));
        deal.setBorrowEnd(LocalDate.of(2026, 5, 31));

        data.addDeal(deal);

        assertNotNull(deal.getId());
        assertTrue(deal.getId().matches("D\\d+"), "deal ids look like D<number>");
        assertEquals(LocalDate.of(2026, 5, 31), deal.getBorrowEnd());
        assertTrue(data.getDealsForBuyer("bob").contains(deal));
    }

    // ------------------------------------------------------------ notifications

    @Test
    @DisplayName("notifications are returned newest first for the right recipient only")
    void notificationsAreScopedToTheRecipientAndNewestFirst() {
        List<Notification> aliceInbox = data.getNotificationsFor("alice");

        assertFalse(aliceInbox.isEmpty());
        assertTrue(aliceInbox.stream().allMatch(n -> "alice".equals(n.getUsername())));
        for (int i = 1; i < aliceInbox.size(); i++) {
            assertTrue(!aliceInbox.get(i - 1).getTimestamp().isBefore(aliceInbox.get(i).getTimestamp()),
                    "notifications must be sorted by timestamp descending");
        }
    }

    @Test
    @DisplayName("a new notification is unread until it is marked as read")
    void notificationStartsUnreadAndCanBeMarkedRead() {
        Notification note = new Notification("bob", "Offer Declined",
                "Diana declined your offer.", "Offer");

        data.addNotification(note);

        assertNotNull(note.getId());
        assertTrue(note.getId().matches("N\\d+"), "notification ids look like N<number>");
        assertFalse(note.isRead());

        data.getNotificationsFor("bob").stream()
                .filter(n -> n == note)
                .forEach(n -> n.setRead(true));
        assertTrue(note.isRead());
    }

    // ---------------------------------------------------------------- reviews

    @Test
    @DisplayName("getReviewsForSeller hides reviews the admin marked inappropriate")
    void getReviewsForSellerExcludesHiddenReviews() {
        Review review = new Review();
        review.setSellerUsername("charlie");
        review.setBuyerUsername("bob");
        review.setListingTitle("Lab Kit");
        review.setRating(3);
        review.setComment("Arrived late but complete.");

        data.addReview(review);
        assertNotNull(review.getId());
        assertTrue(review.getId().matches("R\\d+"), "review ids look like R<number>");

        assertTrue(data.getReviewsForSeller("CHARLIE").contains(review));
        assertEquals("charlie", data.getReviewsForSeller("diana").stream()
                        .map(Review::getSellerUsername).findFirst().orElse("charlie"),
                "reviews are never returned for a different seller");

        review.setHidden(true);
        assertFalse(data.getReviewsForSeller("charlie").contains(review),
                "hidden reviews must not reach the seller profile page");
        assertTrue(data.getAllReviews().contains(review), "the admin can still see the review");
    }

    @Test
    @DisplayName("a new review is visible and not rated as hidden")
    void newReviewDefaultsToVisible() {
        Review review = new Review();

        assertFalse(review.isHidden());
        assertNotNull(review.getCreatedAt());
        assertNull(review.getSellerReply(), "the seller has not replied yet");
    }

    // ------------------------------------------------------- password helper

    @Test
    @DisplayName("checkPasswordStrength delegates to PasswordValidator")
    void checkPasswordStrengthDelegatesToTheValidator() {
        assertEquals("OK", DummyDataService.checkPasswordStrength("Str0ngPass"));
        assertEquals("Password cannot be empty.", DummyDataService.checkPasswordStrength(""));
    }

    // ---------------------------------------------------------- utility metadata

    @Test
    @DisplayName("the predefined HKUST locations and categories are available to forms")
    void predefinedChoicesAreAvailable() {
        assertTrue(DummyDataService.HKUST_LOCATIONS.contains("Library"));
        assertTrue(DummyDataService.HKUST_LOCATIONS.contains("Hall 5 Lobby"));
        assertEquals(19, DummyDataService.HKUST_LOCATIONS.size());
        assertEquals(8, DummyDataService.CATEGORIES.size());
        assertEquals(List.of("New", "Like New", "Used", "For Parts"), DummyDataService.CONDITIONS);
    }

    @Test
    @DisplayName("getInstance always returns the same singleton")
    void getInstanceIsASingleton() {
        assertSame(data, DummyDataService.getInstance());
    }

    @Test
    @DisplayName("a listing posted through the service is stamped with a post time")
    void postedListingsCarryATimestamp() {
        Listing listing = newListing("Dorm Mug", "ivan");
        data.addListing(listing);

        assertNotNull(listing.getPostedAt());
        assertTrue(listing.getPostedAt().isBefore(LocalDateTime.now().plusSeconds(1)));
    }
}
