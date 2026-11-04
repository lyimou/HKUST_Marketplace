package com.hkust.marketplace;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.image.BufferedImage;
import java.lang.reflect.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.image.WritableImage;
import javafx.stage.*;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

/** Opt-in desktop render smoke test using isolated demo data, never the user's database. */
@EnabledIfSystemProperty(named = "marketplace.uiTest", matches = "true")
class UiSmokeTest {
  @Test
  void renderAllRoleWorkspaces() throws Exception {
    Path dir = Path.of("target/ui-smoke").toAbsolutePath();
    Files.createDirectories(dir);
    System.setProperty(
        "marketplace.db",
        Files.createTempDirectory("marketplace-ui-").resolve("test.db").toString());
    CompletableFuture<Void> done = new CompletableFuture<>();
    Platform.startup(
        () -> {
          try {
            Platform.setImplicitExit(false);
            MarketplaceApp app = new MarketplaceApp();
            Stage stage = new Stage();
            app.start(stage);
            capture(stage.getScene(), dir.resolve("01-login.png"));
            MarketplaceService service = (MarketplaceService) get(app, "service");
            var admin = service.login("admin@ust.hk", "AdminDemo!2026", "ADMIN");
            service.seedDemo(admin);
            long sellerId =
                service.users(admin).stream()
                    .filter(r -> r.is("username", "charlie"))
                    .findFirst()
                    .orElseThrow()
                    .number("id");
            var seller = service.login("charlie", "SellerDemo!2026", "SELLER");
            var buyer = service.login("alice", "BuyerDemo!2026", "BUYER");
            for (String role : List.of("BUYER", "SELLER", "ADMIN")) {
              var session = role.equals("BUYER") ? buyer : role.equals("SELLER") ? seller : admin;
              set(app, "session", session);
              set(app, "me", service.profile(session));
              call(app, "dashboard");
              capture(stage.getScene(), dir.resolve(role + "-dashboard.png"));
              call(app, "deals", false);
              capture(stage.getScene(), dir.resolve(role + "-deals.png"));
              call(app, "notifications");
              capture(stage.getScene(), dir.resolve(role + "-notifications.png"));
              call(app, "profile");
              capture(stage.getScene(), dir.resolve(role + "-profile.png"));
              if (role.equals("SELLER")) {
                call(app, "stats");
                capture(stage.getScene(), dir.resolve("SELLER-stats.png"));
                call(app, "editor", (Row) null);
                Stage popup =
                    Window.getWindows().stream()
                        .filter(w -> w instanceof Stage s && s.getTitle().equals("Listing editor"))
                        .map(w -> (Stage) w)
                        .findFirst()
                        .orElseThrow();
                capture(popup.getScene(), dir.resolve("SELLER-editor.png"));
                popup.hide();
              }
              if (role.equals("ADMIN")) {
                call(app, "users");
                capture(stage.getScene(), dir.resolve("ADMIN-users.png"));
                call(app, "reports");
                capture(stage.getScene(), dir.resolve("ADMIN-reports.png"));
              }
              call(app, "reviews", role.equals("ADMIN") ? 0L : sellerId);
              capture(stage.getScene(), dir.resolve(role + "-reviews.png"));
            }
            app.stop();
            for (Window w : new ArrayList<>(Window.getWindows())) w.hide();
            done.complete(null);
          } catch (Throwable e) {
            done.completeExceptionally(e);
          }
        });
    try {
      done.get(90, TimeUnit.SECONDS);
    } finally {
      Platform.exit();
    }
    assertTrue(Files.size(dir.resolve("BUYER-dashboard.png")) > 10000);
  }

  private static Object get(Object target, String field) throws Exception {
    Field f = target.getClass().getDeclaredField(field);
    f.setAccessible(true);
    return f.get(target);
  }

  private static void set(Object target, String field, Object value) throws Exception {
    Field f = target.getClass().getDeclaredField(field);
    f.setAccessible(true);
    f.set(target, value);
  }

  private static void call(Object target, String name, Object... args) throws Exception {
    Class<?>[] types =
        Arrays.stream(args)
            .map(
                v ->
                    v == null
                        ? Row.class
                        : v instanceof Boolean
                            ? boolean.class
                            : v instanceof Long ? long.class : v.getClass())
            .toArray(Class<?>[]::new);
    Method method = target.getClass().getDeclaredMethod(name, types);
    method.setAccessible(true);
    try {
      method.invoke(target, args);
    } catch (InvocationTargetException e) {
      throw new IllegalStateException("UI page failed: " + name, e.getCause());
    }
  }

  private static void capture(Scene scene, Path path) throws Exception {
    scene.getRoot().applyCss();
    scene.getRoot().layout();
    WritableImage image = scene.snapshot(null);
    BufferedImage buffered =
        new BufferedImage(
            (int) image.getWidth(), (int) image.getHeight(), BufferedImage.TYPE_INT_ARGB);
    for (int y = 0; y < buffered.getHeight(); y++)
      for (int x = 0; x < buffered.getWidth(); x++)
        buffered.setRGB(x, y, image.getPixelReader().getArgb(x, y));
    ImageIO.write(buffered, "png", path.toFile());
  }
}
