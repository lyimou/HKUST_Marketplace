package com.hkust.marketplace;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Submission photo requirements must preserve partial drafts and atomic saved changes. */
class ListingPhotoRequirementTest {
  private static final String PASSWORD = "ListingPhoto!2026";
  @TempDir Path temp;
  private Path database;
  private MarketplaceService service;
  private MarketplaceService.Session admin, seller;
  private long sellerId;

  @BeforeEach
  void setUp() {
    database = temp.resolve("listing-photos.db");
    service = new MarketplaceService(database, true);
    admin = service.login("admin@ust.hk", "AdminDemo!2026", "ADMIN");
    sellerId =
        service.register("photo-seller", "Photo Seller", PASSWORD, PASSWORD, "SELLER", "", "", "");
    seller = service.login("photo-seller", PASSWORD, "SELLER");
  }

  @AfterEach
  void close() {
    service.close();
  }

  private MarketplaceService.ListingInput input(String type, List<String> photos) {
    return new MarketplaceService.ListingInput(
        "Photographed textbook",
        "Books",
        "",
        type,
        "USED",
        "A textbook in good condition.",
        0,
        7 * 86400,
        "Library",
        photos);
  }

  @Test
  void incompleteDraftCanBeSavedWithoutPhotos() {
    var partial =
        new MarketplaceService.ListingInput("", "", "", "SELL", "", "", 0, 0, "", List.of());
    long id = service.saveListing(seller, 0, sellerId, partial, false, 0);
    Row draft = service.detail(seller, id, false);
    assertEquals("DRAFT", draft.text("status"));
    assertTrue(MarketplaceService.photos(draft).isEmpty());
    assertTrue(service.notifications(admin, false).isEmpty());
  }

  @ParameterizedTest
  @ValueSource(strings = {"SELL", "LEND", "GIVEAWAY"})
  void everyListingTypeNeedsAPhotoAtSubmission(String type) {
    IllegalArgumentException error =
        assertThrows(
            IllegalArgumentException.class,
            () -> service.saveListing(seller, 0, sellerId, input(type, List.of()), true, 0));
    assertTrue(error.getMessage().toLowerCase().contains("photo"));
    assertTrue(service.listings(admin, "all").isEmpty());
    assertTrue(service.notifications(admin, false).isEmpty());
  }

  @ParameterizedTest
  @ValueSource(ints = {1, 2, 3, 4, 5, 6})
  void oneToSixValidPhotosCanBeSubmittedAndApproved(int count) {
    List<String> photos = Collections.nCopies(count, ListingPhotoFixtures.COVER);
    long id = service.saveListing(seller, 0, sellerId, input("SELL", photos), true, 0);
    Row pending = service.detail(admin, id, false);
    assertEquals("PENDING", pending.text("status"));
    assertEquals(photos, MarketplaceService.photos(pending));
    service.moderate(admin, id, true, "", pending.number("revision"));
    Row approved = service.detail(admin, id, false);
    assertEquals("LIVE", approved.text("status"));
    assertEquals(photos, MarketplaceService.photos(approved));
  }

  @Test
  void removingTheLastPhotoCannotChangeASubmittedListing() {
    long id =
        service.saveListing(seller, 0, sellerId, input("SELL", ListingPhotoFixtures.one()), true, 0);
    service.moderate(admin, id, true, "", service.detail(admin, id, false).number("revision"));
    Row before = service.detail(seller, id, false);
    int versions = service.versions(admin, id).size();
    assertThrows(
        IllegalArgumentException.class,
        () ->
            service.saveListing(
                seller, id, sellerId, input("SELL", List.of()), false, before.number("revision")));
    Row after = service.detail(seller, id, false);
    assertEquals("LIVE", after.text("status"));
    assertEquals(before.number("revision"), after.number("revision"));
    assertEquals(before.text("photos"), after.text("photos"));
    assertEquals(versions, service.versions(admin, id).size());
  }

  @Test
  void emptyPhotoDraftRemainsUnchangedWhenSubmissionFails() {
    long id = service.saveListing(seller, 0, sellerId, input("SELL", List.of()), false, 0);
    Row before = service.detail(seller, id, false);
    assertThrows(
        IllegalArgumentException.class,
        () ->
            service.saveListing(
                seller, id, sellerId, input("SELL", List.of()), true, before.number("revision")));
    Row after = service.detail(seller, id, false);
    assertEquals("DRAFT", after.text("status"));
    assertEquals(before.number("revision"), after.number("revision"));
    assertTrue(service.notifications(admin, false).isEmpty());
  }

  @Test
  void administratorSubmissionUsesTheSamePhotoRequirement() {
    assertThrows(
        IllegalArgumentException.class,
        () -> service.saveListing(admin, 0, sellerId, input("GIVEAWAY", List.of()), true, 0));
    assertTrue(service.listings(admin, "all").isEmpty());
  }

  @Test
  void legacyPendingSubmissionWithoutPhotosCannotBeApproved() {
    long id =
        service.saveListing(seller, 0, sellerId, input("SELL", ListingPhotoFixtures.one()), true, 0);
    new Database(database)
        .transaction(
            c -> {
              Database.execute(c, "UPDATE listings SET photos='[]' WHERE id=?", id);
              return null;
            });
    Row before = service.detail(admin, id, false);
    assertThrows(
        IllegalArgumentException.class,
        () -> service.moderate(admin, id, true, "", before.number("revision")));
    Row after = service.detail(admin, id, false);
    assertEquals("PENDING", after.text("status"));
    assertEquals(before.number("revision"), after.number("revision"));
  }

  @Test
  void sevenPhotosAreRejectedEvenForADraft() {
    assertThrows(
        IllegalArgumentException.class,
        () ->
            service.saveListing(
                seller,
                0,
                sellerId,
                input("SELL", Collections.nCopies(7, ListingPhotoFixtures.COVER)),
                false,
                0));
    assertTrue(service.listings(admin, "all").isEmpty());
  }

  @Test
  void invalidImageDataCannotSatisfyThePhotoRequirement() {
    assertThrows(
        RuntimeException.class,
        () ->
            service.saveListing(
                seller, 0, sellerId, input("SELL", List.of("not an image")), true, 0));
    assertTrue(service.listings(admin, "all").isEmpty());
  }

  @Test
  void zeroPriceSaleRemainsASaleRatherThanBecomingAGiveaway() {
    long id =
        service.saveListing(seller, 0, sellerId, input("SELL", ListingPhotoFixtures.one()), true, 0);
    Row listing = service.detail(admin, id, false);
    assertEquals(0, listing.number("price_cents"));
    assertEquals("SELL", listing.text("type"));
    service.moderate(admin, id, true, "", listing.number("revision"));
    service.register("photo-buyer", "Photo Buyer", PASSWORD, PASSWORD, "BUYER", "", "", "");
    var buyer = service.login("photo-buyer", PASSWORD, "BUYER");
    long offer =
        service.propose(buyer, id, new MarketplaceService.Terms(0, 0, 0), "zero-price-offer");
    long deal = service.accept(seller, offer, 1);
    Row accepted =
        service.deals(buyer).stream()
            .filter(row -> row.number("id") == deal)
            .findFirst()
            .orElseThrow();
    assertEquals("BOUGHT", accepted.text("type"));
    assertEquals(0, accepted.number("price_cents"));
    assertEquals("SOLD", service.detail(seller, id, false).text("status"));
  }
}
