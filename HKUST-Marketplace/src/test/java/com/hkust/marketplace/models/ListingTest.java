package com.hkust.marketplace.models;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Unit tests for {@link Listing} (Lab 7).
 *
 * <p>Focus: the two derived display methods ({@code getPriceDisplay},
 * {@code getTypeDisplay}) that the JavaFX listing cards rely on, plus the
 * constructor defaults that drive the admin approval workflow.
 */
class ListingTest {

    // ---------------------------------------------------------------- defaults

    @Test
    @DisplayName("new listing defaults to PENDING_REVIEW, zero views and a post timestamp")
    void newListingHasSensibleWorkflowDefaults() {
        Listing listing = new Listing();

        assertEquals(ListingStatus.PENDING_REVIEW, listing.getStatus(),
                "a freshly created listing must wait for admin review");
        assertEquals(0, listing.getViewCount(), "the view counter must start at zero");
        assertNotNull(listing.getPostedAt(), "postedAt must be stamped on creation");
        assertNotNull(listing.getPhotoPaths(), "photo list must not be null (avoid NPE in UI)");
        assertTrue(listing.getPhotoPaths().isEmpty(), "no photos are attached initially");
    }

    // ----------------------------------------------------------- getPriceDisplay

    @Test
    @DisplayName("SELL listing shows its price as HK$ with no decimals")
    void sellListingDisplaysPrice() {
        Listing listing = new Listing();
        listing.setType(ListingType.SELL);
        listing.setPrice(180.0);

        assertEquals("HK$ 180", listing.getPriceDisplay());
    }

    @Test
    @DisplayName("SELL listing whose price was rounded up shows the rounded value")
    void sellListingRoundsPriceToNearestDollar() {
        Listing listing = new Listing();
        listing.setType(ListingType.SELL);
        listing.setPrice(249.6);

        assertEquals("HK$ 250", listing.getPriceDisplay());
    }

    @Test
    @DisplayName("SELL listing without a price falls back to 'Free'")
    void sellListingWithoutPriceIsFree() {
        Listing listing = new Listing();
        listing.setType(ListingType.SELL);
        listing.setPrice(null);

        assertEquals("Free", listing.getPriceDisplay());
    }

    @Test
    @DisplayName("LEND listing shows 'Borrow' instead of a price")
    void lendListingDisplaysBorrow() {
        Listing listing = new Listing();
        listing.setType(ListingType.LEND);
        listing.setPrice(50.0); // price is irrelevant for lending and must be ignored

        assertEquals("Borrow", listing.getPriceDisplay());
    }

    @Test
    @DisplayName("GIVEAWAY listing shows 'Free'")
    void giveawayListingDisplaysFree() {
        Listing listing = new Listing();
        listing.setType(ListingType.GIVEAWAY);
        listing.setPrice(99.0); // also irrelevant for giveaways

        assertEquals("Free", listing.getPriceDisplay());
    }

    // ------------------------------------------------------------ getTypeDisplay

    @Test
    @DisplayName("every ListingType maps to its human readable label")
    void everyListingTypeHasDisplayLabel() {
        Listing listing = new Listing();

        listing.setType(ListingType.SELL);
        assertEquals("For Sale", listing.getTypeDisplay());

        listing.setType(ListingType.LEND);
        assertEquals("For Lending", listing.getTypeDisplay());

        listing.setType(ListingType.GIVEAWAY);
        assertEquals("Giveaway", listing.getTypeDisplay());
    }

    // ------------------------------------------------------- setters & getters

    @Test
    @DisplayName("field accessors round-trip every listing attribute")
    void accessorsRoundTripAllFields() {
        LocalDateTime posted = LocalDateTime.of(2026, 10, 1, 9, 30);
        LocalDateTime reviewed = LocalDateTime.of(2026, 10, 2, 14, 0);
        List<String> photos = List.of("images/desk1.jpg", "images/desk2.jpg");

        Listing listing = new Listing();
        listing.setId("L100");
        listing.setTitle("IKEA Desk Lamp");
        listing.setDescription("Good condition, LED bulb included.");
        listing.setCategory("Furniture");
        listing.setType(ListingType.SELL);
        listing.setStatus(ListingStatus.LIVE);
        listing.setCondition("Used");
        listing.setPrice(60.0);
        listing.setLendingDays(14);
        listing.setMeetupLocation("Hall 5 Lobby");
        listing.setSellerUsername("diana");
        listing.setSellerFullName("Diana Ng");
        listing.setPostedAt(posted);
        listing.setReviewedAt(reviewed);
        listing.setRejectionReason("Photo too blurry");
        listing.setViewCount(7);
        listing.setPhotoPaths(photos);

        assertEquals("L100", listing.getId());
        assertEquals("IKEA Desk Lamp", listing.getTitle());
        assertEquals("Good condition, LED bulb included.", listing.getDescription());
        assertEquals("Furniture", listing.getCategory());
        assertEquals(ListingType.SELL, listing.getType());
        assertEquals(ListingStatus.LIVE, listing.getStatus());
        assertEquals("Used", listing.getCondition());
        assertEquals(60.0, listing.getPrice());
        assertEquals(14, listing.getLendingDays());
        assertEquals("Hall 5 Lobby", listing.getMeetupLocation());
        assertEquals("diana", listing.getSellerUsername());
        assertEquals("Diana Ng", listing.getSellerFullName());
        assertEquals(posted, listing.getPostedAt());
        assertEquals(reviewed, listing.getReviewedAt());
        assertEquals("Photo too blurry", listing.getRejectionReason());
        assertEquals(7, listing.getViewCount());
        assertSame(photos, listing.getPhotoPaths());
    }

    @Test
    @DisplayName("a pending listing has no review outcome yet")
    void newListingHasNoReviewOutcome() {
        Listing listing = new Listing();

        assertNull(listing.getReviewedAt(), "review timestamp must stay empty until approved/rejected");
        assertNull(listing.getRejectionReason(), "a new listing has not been rejected");
        assertFalse(listing.getViewCount() > 0, "nobody has opened the listing yet");
    }
}
