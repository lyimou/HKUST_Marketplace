package com.hkust.marketplace;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.image.BufferedImage;
import java.lang.reflect.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ScrollPane;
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
              if (role.equals("BUYER")) {
                call(app, "browse", "recommendations");
                call(app, "browse", "favourites");
                call(app, "browse", "following");
                call(app, "bookmarks");
                call(app, "chats");
              } else if (role.equals("SELLER")) {
                call(app, "browse", "mine");
                call(app, "chats");
              } else {
                call(app, "browse", "pending");
                call(app, "browse", "all");
                call(app, "audit");
              }
              call(app, "deals", false);
              capture(stage.getScene(), dir.resolve(role + "-deals.png"));
              call(app, "notifications");
              capture(stage.getScene(), dir.resolve(role + "-notifications.png"));
              call(app, "profile");
              capture(stage.getScene(), dir.resolve(role + "-profile.png"));
              if (role.equals("SELLER")) {
                call(app, "stats");
                capture(stage.getScene(), dir.resolve("SELLER-stats.png"));
                int before = service.listings(seller, "mine").size();
                call(app, "editor", (Row) null);
                Stage popup =
                    Window.getWindows().stream()
                        .filter(w -> w instanceof Stage s && s.getTitle().equals("Listing editor"))
                        .map(w -> (Stage) w)
                        .findFirst()
                        .orElseThrow();
                capture(popup.getScene(), dir.resolve("SELLER-editor.png"));
                Object originalClients = get(app, "aiClients");
                AtomicInteger attemptedRequests = new AtomicInteger();
                set(
                    app,
                    "aiClients",
                    (Supplier<AiClient>)
                        () -> {
                          attemptedRequests.incrementAndGet();
                          throw new IllegalStateException(
                              "Test must never create an AI client after logout.");
                        });
                var revoked = service.login("charlie", "SellerDemo!2026", "SELLER");
                set(app, "session", revoked);
                service.logout(revoked);
                Platform.runLater(
                    () -> {
                      for (Window window : new ArrayList<>(Window.getWindows()))
                        if (window != stage && window != popup) window.hide();
                    });
                findButton(popup.getScene().getRoot(), "Generate AI suggestion").fire();
                assertEquals(
                    0,
                    attemptedRequests.get(),
                    "revoked login must stop before creating an HTTP client");
                set(app, "aiClients", originalClients);
                set(app, "session", seller);
                set(app, "me", service.profile(seller));
                popup.close();
                assertEquals(
                    before,
                    service.listings(seller, "mine").size(),
                    "closing an empty editor must not create a draft");
              }
              if (role.equals("ADMIN")) {
                call(app, "users");
                capture(stage.getScene(), dir.resolve("ADMIN-users.png"));
                call(app, "reports");
                capture(stage.getScene(), dir.resolve("ADMIN-reports.png"));
                call(app, "editor", (Row) null);
                Stage adminEditor =
                    Window.getWindows().stream()
                        .filter(w -> w instanceof Stage s && s.getTitle().equals("Listing editor"))
                        .map(w -> (Stage) w)
                        .findFirst()
                        .orElseThrow();
                capture(adminEditor.getScene(), dir.resolve("ADMIN-editor.png"));
                adminEditor.close();

                Row existingListing = service.listings(admin, "all").getFirst();
                call(app, "editor", existingListing);
                Stage editPopup =
                    Window.getWindows().stream()
                        .filter(w -> w instanceof Stage s && s.getTitle().equals("Listing editor"))
                        .map(w -> (Stage) w)
                        .findFirst()
                        .orElseThrow();
                capture(editPopup.getScene(), dir.resolve("ADMIN-edit-existing.png"));
                editPopup.close();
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

  private static Button findButton(Node root, String title) {
    if (root instanceof Button button && button.getText().equals(title)) return button;
    if (root instanceof ScrollPane pane && pane.getContent() != null) {
      Button found = findButton(pane.getContent(), title);
      if (found != null) return found;
    }
    if (root instanceof Parent parent)
      for (Node child : parent.getChildrenUnmodifiable()) {
        Button found = findButton(child, title);
        if (found != null) return found;
      }
    return null;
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
