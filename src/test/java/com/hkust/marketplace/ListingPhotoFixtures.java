package com.hkust.marketplace;

import java.awt.Color;
import java.util.List;

/** Reusable valid image data for submitted listing fixtures. */
final class ListingPhotoFixtures {
  static final String COVER = DemoImages.photo("Test item", Color.BLUE, Color.CYAN);

  private ListingPhotoFixtures() {}

  static List<String> one() {
    return List.of(COVER);
  }
}
