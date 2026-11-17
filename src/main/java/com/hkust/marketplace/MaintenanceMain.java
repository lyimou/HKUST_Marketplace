package com.hkust.marketplace;

import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;

/** Optional independent worker for reminders while every JavaFX window is closed. */
public final class MaintenanceMain {
  /**
   * Run the persisted maintenance loop until the process is stopped.
   *
   * <pre>
   * Args:
   * - args: Unused; configure database path and test mode through system properties.
   *
   * Returns:
   * - No value; the worker remains active without an authenticated user session.
   * </pre>
   */
  public static void main(String[] args) throws InterruptedException {
    MarketplaceService service =
        new MarketplaceService(
            Path.of(System.getProperty("marketplace.db", "data/marketplace.db")),
            Boolean.parseBoolean(System.getProperty("marketplace.testMode", "true")));
    Runtime.getRuntime().addShutdownHook(new Thread(service::close));
    service.startMaintenance();
    System.out.println("Marketplace reminder/return worker is running. Stop with Ctrl+C.");
    new CountDownLatch(1).await();
  }
}
