package com.hkust.marketplace;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.image.BufferedImage;
import java.lang.reflect.*;
import java.nio.file.*;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.control.Button;
import javafx.scene.control.ScrollPane;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.*;
import javafx.util.Duration;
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
          Platform.runLater(
              () -> {
                try {
                  Platform.setImplicitExit(false);
                  Locale.setDefault(Locale.SIMPLIFIED_CHINESE);
                  MarketplaceApp app = new MarketplaceApp();
                  Stage stage = new Stage();
                  app.start(stage);
                  assertEquals("en", Locale.getDefault().getLanguage());
                  assertTrue(
                      nodes(stage.getScene().getRoot()).stream()
                          .noneMatch(
                              node ->
                                  node instanceof Label label
                                      && (label.getText().contains("Development admin")
                                          || label.getText().contains("Borrow mode:"))));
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
                  long buyerId = service.profile(buyer).number("id");
                  long listingId =
                      service.listings(buyer, "all").stream()
                          .filter(r -> r.is("type", "SELL"))
                          .findFirst()
                          .orElseThrow()
                          .number("id");
                  long threadId = service.openChat(buyer, listingId, buyerId);
                  service.sendMessage(
                      buyer,
                      threadId,
                      "Hi, is the calculus book still available?",
                      "ui-chat-buyer");
                  service.sendMessage(
                      seller,
                      threadId,
                      "Yes, it is available. We can meet at the Library.",
                      "ui-chat-seller");
                  service.propose(
                      buyer,
                      listingId,
                      new MarketplaceService.Terms(7000, 0, 0),
                      "ui-formal-offer");
                  String longMessage =
                      ("A long message must remain readable and selectable, including every line.\n")
                              .repeat(100)
                          + "END OF COMPLETE MESSAGE";
                  verifyMessageDialog(app, "info", longMessage, dir.resolve("long-message.png"));
                  verifyMessageDialog(app, "error", longMessage, null);
                  verifyMessageDialog(app, "confirm", longMessage, null);
                  for (String role : List.of("BUYER", "SELLER", "ADMIN")) {
                    var session =
                        role.equals("BUYER") ? buyer : role.equals("SELLER") ? seller : admin;
                    set(app, "session", session);
                    set(app, "me", service.profile(session));
                    call(app, "dashboard");
                    assertNull(findButton(stage.getScene().getRoot(), "Load demo data"));
                    String initialPage =
                        role.equals("BUYER")
                            ? "Marketplace"
                            : role.equals("SELLER") ? "My listings" : "Review submissions";
                    assertNavigation(stage.getScene().getRoot(), initialPage);
                    findButton(stage.getScene().getRoot(), "Manage profile").fire();
                    assertNavigation(stage.getScene().getRoot(), "Manage profile");
                    findButton(stage.getScene().getRoot(), initialPage).fire();
                    assertNavigation(stage.getScene().getRoot(), initialPage);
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
                    if (!role.equals("ADMIN")) {
                      ConversationPane conversation =
                          nodes(stage.getScene().getRoot()).stream()
                              .filter(n -> n instanceof ConversationPane)
                              .map(n -> (ConversationPane) n)
                              .findFirst()
                              .orElseThrow();
                      VBox bubbles = (VBox) get(conversation, "messageList");
                      assertTrue(
                          bubbles.getChildren().stream()
                              .anyMatch(
                                  n ->
                                      n instanceof HBox row
                                          && row.getAlignment() == Pos.CENTER_LEFT));
                      assertTrue(
                          bubbles.getChildren().stream()
                              .anyMatch(
                                  n ->
                                      n instanceof HBox row
                                          && row.getAlignment() == Pos.CENTER_RIGHT));
                      capture(stage.getScene(), dir.resolve(role + "-chat.png"));
                      TextArea composer = (TextArea) get(conversation, "composer");
                      composer.setText("Thank you! I can meet at the library.");
                      int beforeMessages = service.messages(session, threadId, "").size();
                      findButton(conversation, "Send message").fire();
                      assertEquals(
                          beforeMessages + 1, service.messages(session, threadId, "").size());
                      assertTrue(composer.getText().isEmpty());
                      TextField search = (TextField) get(conversation, "search");
                      search.setText("Yes, it is available");
                      findButton(conversation, "Search").fire();
                      assertEquals(1, bubbles.getChildren().size());
                      search.setText("no matching phrase anywhere");
                      findButton(conversation, "Search").fire();
                      assertTrue(bubbles.getChildren().getFirst() instanceof Label);
                      findButton(conversation, "Clear search").fire();
                      composer.setText("   ");
                      Timeline blankMessageCloser = dismissDialogs();
                      findButton(conversation, "Send message").fire();
                      blankMessageCloser.stop();
                      assertEquals(
                          "   ", composer.getText(), "failed sends must retain the unsent input");
                      composer.clear();
                      findButton(conversation, "Formal offer / counter").fire();
                      Stage proposal =
                          Window.getWindows().stream()
                              .filter(w -> w instanceof Stage s && s.getTitle().equals("Proposal"))
                              .map(w -> (Stage) w)
                              .findFirst()
                              .orElseThrow();
                      proposal.hide();
                    }
                    call(app, "deals", false);
                    assertNavigation(
                        stage.getScene().getRoot(),
                        role.equals("BUYER")
                            ? "My deals & requests"
                            : role.equals("SELLER") ? "Incoming requests" : "All deals");
                    if (!role.equals("ADMIN")) assertNoTechnicalIds(stage.getScene().getRoot());
                    if (!role.equals("ADMIN")) {
                      for (Node node : nodes(stage.getScene().getRoot()))
                        if (node instanceof TableView<?> table) {
                          assertTrue(
                              table.getColumns().stream()
                                  .noneMatch(
                                      column ->
                                          (role.equals("BUYER") ? "buyer" : "seller")
                                              .equals(column.getUserData())));
                        }
                      @SuppressWarnings("unchecked")
                      TableView<Row> requests =
                          (TableView<Row>)
                              nodes(stage.getScene().getRoot()).stream()
                                  .filter(node -> node instanceof TableView<?>)
                                  .findFirst()
                                  .orElseThrow();
                      requests.getSelectionModel().selectFirst();
                      for (String action :
                          role.equals("SELLER")
                              ? List.of("Accept original request", "Decline")
                              : List.of("Accept seller counter", "Withdraw / decline counter")) {
                        inspectActionDialog(
                            () -> findButton(stage.getScene().getRoot(), action).fire(),
                            text -> {
                              assertTrue(text.contains("Calculus textbook"));
                              assertFalse(text.contains("Accept #"));
                              assertFalse(text.matches("(?s).*request #\\d+.*"));
                              assertFalse(text.contains(" to "));
                            },
                            dir.resolve(role + "-request-confirmation.png"));
                      }
                    }
                    capture(stage.getScene(), dir.resolve(role + "-deals.png"));
                    call(app, "notifications");
                    assertNavigation(stage.getScene().getRoot(), "Notification board");
                    stage.getScene().getRoot().applyCss();
                    stage.getScene().getRoot().layout();
                    for (Node node : nodes(stage.getScene().getRoot()))
                      if (node instanceof TableView<?> table) {
                        assertTrue(
                            table.getColumns().stream()
                                .noneMatch(c -> List.of("id", "ref_id").contains(c.getUserData())));
                        assertTrue(
                            table.getColumns().stream()
                                .anyMatch(c -> "context".equals(c.getUserData())));
                        assertTrue(
                            table.getColumns().stream()
                                .anyMatch(c -> "display_message".equals(c.getUserData())));
                        if (!role.equals("ADMIN")) {
                          for (Object item : table.getItems()) {
                            Row row = (Row) item;
                            assertFalse(
                                row.text("display_message")
                                    .matches("(?s).*(?:Borrow|Deal|conversation|Report) #\\d+.*"));
                          }
                          if (!table.getItems().isEmpty()) {
                            table.getSelectionModel().selectFirst();
                            inspectActionDialog(
                                () -> findButton(stage.getScene().getRoot(), "Read / view").fire(),
                                text -> {
                                  assertFalse(
                                      text.matches(
                                          "(?s).*(?:Borrow|Deal|conversation|Report) #\\d+.*"));
                                  assertFalse(text.contains("NEW_MESSAGE"));
                                },
                                dir.resolve(role + "-notification-details.png"));
                          }
                        }
                      }
                    @SuppressWarnings("unchecked")
                    ComboBox<String> urgentFilter =
                        (ComboBox<String>)
                            nodes(stage.getScene().getRoot()).stream()
                                .filter(
                                    n ->
                                        n instanceof ComboBox<?> c
                                            && "urgent".equals(c.getPromptText()))
                                .findFirst()
                                .orElseThrow();
                    assertTrue(
                        urgentFilter.getItems().stream()
                            .noneMatch(v -> v.equals("0") || v.equals("1")));
                    if (role.equals("BUYER")) {
                      DatePicker picker =
                          nodes(stage.getScene().getRoot()).stream()
                              .filter(n -> n instanceof DatePicker)
                              .map(n -> (DatePicker) n)
                              .findFirst()
                              .orElseThrow();
                      picker.setValue(LocalDate.of(2026, 11, 12));
                      assertEquals(
                          "12 Nov 2026", picker.getConverter().toString(picker.getValue()));
                      assertEquals(
                          LocalDate.of(2026, 11, 12),
                          picker.getConverter().fromString("12 Nov 2026"));
                      picker.show();
                      PopupWindow calendar =
                          Window.getWindows().stream()
                              .filter(w -> w instanceof PopupWindow && w.isShowing())
                              .map(w -> (PopupWindow) w)
                              .findFirst()
                              .orElseThrow();
                      List<String> labels =
                          nodes(calendar.getScene().getRoot()).stream()
                              .filter(n -> n instanceof Label)
                              .map(n -> Objects.toString(((Label) n).getText(), ""))
                              .toList();
                      assertTrue(
                          labels.stream().anyMatch(t -> t.contains("November")), labels.toString());
                      assertTrue(
                          labels.stream()
                              .noneMatch(
                                  t ->
                                      t.codePoints()
                                          .anyMatch(
                                              cp ->
                                                  Character.UnicodeScript.of(cp)
                                                      == Character.UnicodeScript.HAN)),
                          labels.toString());
                      capture(calendar.getScene(), dir.resolve("BUYER-english-calendar.png"));
                      picker.hide();
                    }
                    capture(stage.getScene(), dir.resolve(role + "-notifications.png"));
                    call(app, "profile");
                    assertNavigation(stage.getScene().getRoot(), "Manage profile");
                    capture(stage.getScene(), dir.resolve(role + "-profile.png"));
                    if (role.equals("SELLER")) {
                      call(app, "browse", "mine");
                      assertNoTechnicalIds(stage.getScene().getRoot());
                      for (Node node : nodes(stage.getScene().getRoot()))
                        if (node instanceof TableView<?> table)
                          assertTrue(
                              table.getColumns().stream()
                                  .noneMatch(
                                      column ->
                                          Set.of("seller", "seller_username")
                                              .contains(column.getUserData())));
                      assertTrue(
                          nodes(stage.getScene().getRoot()).stream()
                              .noneMatch(
                                  n ->
                                      n instanceof ComboBox<?> c
                                          && "seller".equals(c.getPromptText())));
                      call(app, "stats");
                      assertNavigation(stage.getScene().getRoot(), "Statistics");
                      capture(stage.getScene(), dir.resolve("SELLER-stats.png"));
                      int before = service.listings(seller, "mine").size();
                      call(app, "editor", (Row) null);
                      assertNavigation(stage.getScene().getRoot(), "Statistics");
                      Stage popup =
                          Window.getWindows().stream()
                              .filter(
                                  w ->
                                      w instanceof Stage s && s.getTitle().equals("Listing editor"))
                              .map(w -> (Stage) w)
                              .findFirst()
                              .orElseThrow();
                      @SuppressWarnings("unchecked")
                      ComboBox<String> listingType =
                          (ComboBox<String>)
                              nodes(popup.getScene().getRoot()).stream()
                                  .filter(
                                      n ->
                                          n instanceof ComboBox<?> c
                                              && c.getItems()
                                                  .containsAll(List.of("SELL", "LEND", "GIVEAWAY")))
                                  .findFirst()
                                  .orElseThrow();
                      listingType.setValue("LEND");
                      TextInputControl days = namedInput(popup.getScene().getRoot(), "Days");
                      TextInputControl hours =
                          namedInput(popup.getScene().getRoot(), "Hours (0–23; decimals allowed)");
                      assertEquals("30", days.getText());
                      assertEquals("0", hours.getText());
                      days.setText("7");
                      hours.setText("4");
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
                      Timeline badgeTimer = (Timeline) get(app, "badgeTimer");
                      badgeTimer.pause();
                      set(app, "session", revoked);
                      service.logout(revoked);
                      Timeline authenticationCloser = dismissDialogs();
                      findButton(popup.getScene().getRoot(), "Generate AI suggestion").fire();
                      authenticationCloser.stop();
                      assertEquals(
                          0,
                          attemptedRequests.get(),
                          "revoked login must stop before creating an HTTP client");
                      set(app, "aiClients", originalClients);
                      set(app, "session", seller);
                      set(app, "me", service.profile(seller));
                      badgeTimer.play();
                      popup.close();
                      assertEquals(
                          before,
                          service.listings(seller, "mine").size(),
                          "closing an empty editor must not create a draft");
                    }
                    if (role.equals("ADMIN")) {
                      call(app, "users");
                      assertNavigation(stage.getScene().getRoot(), "Manage users");
                      findButton(stage.getScene().getRoot(), "Add buyer / seller / admin").fire();
                      Stage accountDialog = popupStage("Create account");
                      assertTrue(accountRoles(accountDialog).getItems().contains("ADMIN"));
                      capture(accountDialog.getScene(), dir.resolve("ADMIN-create-account.png"));
                      accountDialog.close();
                      capture(stage.getScene(), dir.resolve("ADMIN-users.png"));
                      call(app, "reports");
                      assertNavigation(stage.getScene().getRoot(), "Reports");
                      capture(stage.getScene(), dir.resolve("ADMIN-reports.png"));
                      call(app, "editor", (Row) null);
                      Stage adminEditor =
                          Window.getWindows().stream()
                              .filter(
                                  w ->
                                      w instanceof Stage s && s.getTitle().equals("Listing editor"))
                              .map(w -> (Stage) w)
                              .findFirst()
                              .orElseThrow();
                      capture(adminEditor.getScene(), dir.resolve("ADMIN-editor.png"));
                      adminEditor.close();

                      Row existingListing = service.listings(admin, "all").getFirst();
                      call(app, "editor", existingListing);
                      Stage editPopup =
                          Window.getWindows().stream()
                              .filter(
                                  w ->
                                      w instanceof Stage s && s.getTitle().equals("Listing editor"))
                              .map(w -> (Stage) w)
                              .findFirst()
                              .orElseThrow();
                      capture(editPopup.getScene(), dir.resolve("ADMIN-edit-existing.png"));
                      editPopup.close();
                    }
                    call(app, "reviews", role.equals("ADMIN") ? 0L : sellerId);
                    if (!role.equals("ADMIN")) {
                      assertNoTechnicalIds(stage.getScene().getRoot());
                      assertTrue(
                          nodes(stage.getScene().getRoot()).stream()
                              .noneMatch(
                                  node ->
                                      node instanceof ComboBox<?> combo
                                          && "seller".equals(combo.getPromptText())));
                    }
                    capture(stage.getScene(), dir.resolve(role + "-reviews.png"));
                  }
                  set(app, "session", buyer);
                  set(app, "me", service.profile(buyer));
                  call(app, "dashboard");
                  verifyBorrowAndRemovedReport(app, service, admin, seller, buyer, sellerId, dir);
                  service.addAccount(
                      admin, "uiordinaryadmin", "Ordinary UI Admin", "AdminDemo!2026", "ADMIN");
                  var ordinaryAdmin = service.login("uiordinaryadmin", "AdminDemo!2026", "ADMIN");
                  set(app, "session", ordinaryAdmin);
                  set(app, "me", service.profile(ordinaryAdmin));
                  call(app, "dashboard");
                  call(app, "users");
                  findButton(stage.getScene().getRoot(), "Add buyer / seller").fire();
                  Stage accountDialog = popupStage("Create account");
                  assertFalse(accountRoles(accountDialog).getItems().contains("ADMIN"));
                  accountDialog.close();
                  app.stop();
                  for (Window w : new ArrayList<>(Window.getWindows())) w.hide();
                  done.complete(null);
                } catch (Throwable e) {
                  done.completeExceptionally(e);
                }
              });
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

  private static Stage popupStage(String title) {
    return Window.getWindows().stream()
        .filter(
            window ->
                window instanceof Stage popup
                    && popup.getTitle().equals(title)
                    && popup.isShowing())
        .map(window -> (Stage) window)
        .findFirst()
        .orElseThrow();
  }

  @SuppressWarnings("unchecked")
  private static ComboBox<String> accountRoles(Stage dialog) {
    return (ComboBox<String>)
        nodes(dialog.getScene().getRoot()).stream()
            .filter(
                node ->
                    node instanceof ComboBox<?> combo
                        && combo.getItems().containsAll(List.of("BUYER", "SELLER")))
            .findFirst()
            .orElseThrow();
  }

  private static void verifyBorrowAndRemovedReport(
      MarketplaceApp app,
      MarketplaceService service,
      MarketplaceService.Session admin,
      MarketplaceService.Session seller,
      MarketplaceService.Session buyer,
      long sellerId,
      Path dir)
      throws Exception {
    Row template =
        service.listings(buyer, "all").stream()
            .filter(row -> row.is("type", "LEND"))
            .findFirst()
            .orElseThrow();
    long loan =
        service.saveListing(
            seller,
            0,
            sellerId,
            new MarketplaceService.ListingInput(
                "Seven-day UI loan",
                template.text("category"),
                "",
                "LEND",
                template.text("item_condition"),
                "UI regression borrowing fixture",
                0,
                7L * 86400,
                template.text("location"),
                MarketplaceService.photos(template)),
            true,
            0);
    Row submitted = service.detail(admin, loan, false);
    service.moderate(admin, loan, true, "", submitted.number("revision"));
    call(app, "proposal", service.detail(buyer, loan, false), (Row) null);
    Stage dialog = popupStage("Proposal");
    assertTrue(
        nodes(dialog.getScene().getRoot()).stream()
            .anyMatch(
                node ->
                    node instanceof Label label
                        && label.getText().contains("Maximum for this listing: 7 days 0 hours")
                        && label.getText().contains("5 seconds (testing mode)")));
    long start = java.time.Instant.now().getEpochSecond() + 300;
    var dates =
        java.time.format.DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss")
            .withZone(java.time.ZoneId.of("Asia/Hong_Kong"));
    namedInput(dialog.getScene().getRoot(), "Start (Hong Kong time)")
        .setText(dates.format(java.time.Instant.ofEpochSecond(start)));
    namedInput(dialog.getScene().getRoot(), "End (Hong Kong time)")
        .setText(dates.format(java.time.Instant.ofEpochSecond(start + 5)));
    String latest =
        "Latest end for this start: "
            + dates.format(java.time.Instant.ofEpochSecond(start + 7L * 86400));
    assertTrue(
        nodes(dialog.getScene().getRoot()).stream()
            .anyMatch(node -> node instanceof Label label && label.getText().equals(latest)));
    capture(dialog.getScene(), dir.resolve("BUYER-borrow-limits.png"));
    Timeline accept =
        new Timeline(
            new KeyFrame(
                Duration.millis(50),
                event -> {
                  if (!Platform.isNestedLoopRunning()) return;
                  for (Window window : new ArrayList<>(Window.getWindows())) {
                    if (!window.isShowing() || window.getScene() == null) continue;
                    for (Node node : nodes(window.getScene().getRoot()))
                      if (node instanceof DialogPane pane
                          && pane.getButtonTypes().contains(ButtonType.OK))
                        ((Button) pane.lookupButton(ButtonType.OK)).fire();
                  }
                }));
    accept.setCycleCount(Timeline.INDEFINITE);
    accept.play();
    try {
      findButton(dialog.getScene().getRoot(), "Confirm proposal").fire();
    } finally {
      accept.stop();
    }
    Row request =
        service.requests(buyer).stream()
            .filter(row -> row.number("listing_id") == loan)
            .findFirst()
            .orElseThrow();
    assertEquals(5, request.number("end_at") - request.number("start_at"));
    service.saveAssociation(buyer, "favourite", Long.toString(loan), true);
    service.removeListing(admin, loan, "Removed during UI regression", false);
    call(app, "detail", loan, false);
    Stage historical = popupStage("Quick preview");
    assertTrue(findButton(historical.getScene().getRoot(), "Report listing").isDisabled());
    assertEquals(
        1,
        nodes(historical.getScene().getRoot()).stream()
            .filter(
                node -> node instanceof Label label && label.getText().equals("Seven-day UI loan"))
            .count());
    assertEquals(
        MarketplaceService.photos(service.detail(buyer, loan, false)).size(),
        nodes(historical.getScene().getRoot()).stream()
            .filter(node -> node instanceof javafx.scene.image.ImageView)
            .count());
    capture(historical.getScene(), dir.resolve("BUYER-removed-detail.png"));
    historical.close();
  }

  private static void assertNavigation(Node root, String expected) {
    List<Button> selected =
        nodes(root).stream()
            .filter(node -> node instanceof Button)
            .map(node -> (Button) node)
            .filter(
                button ->
                    button.getStyleClass().contains("navigation-button")
                        && button.getPseudoClassStates().stream()
                            .anyMatch(state -> state.getPseudoClassName().equals("current-page")))
            .toList();
    assertEquals(1, selected.size(), "exactly one workspace navigation item must be selected");
    assertEquals(expected, selected.getFirst().getText());
    assertEquals("Current page", selected.getFirst().getAccessibleHelp());
  }

  private static void inspectActionDialog(
      Runnable trigger, java.util.function.Consumer<String> check, Path screenshot)
      throws Exception {
    AtomicReference<Throwable> failure = new AtomicReference<>();
    AtomicBoolean inspected = new AtomicBoolean();
    Timeline inspector = new Timeline();
    inspector
        .getKeyFrames()
        .add(
            new KeyFrame(
                Duration.millis(50),
                event -> {
                  if (!Platform.isNestedLoopRunning()) return;
                  for (Window window : new ArrayList<>(Window.getWindows())) {
                    if (!window.isShowing() || window.getScene() == null) continue;
                    for (Node node : nodes(window.getScene().getRoot())) {
                      if (!(node instanceof DialogPane pane)) continue;
                      inspector.stop();
                      inspected.set(true);
                      try {
                        check.accept(((TextArea) pane.getContent()).getText());
                        capture(window.getScene(), screenshot);
                      } catch (Throwable problem) {
                        failure.set(problem);
                      } finally {
                        ButtonType close =
                            pane.getButtonTypes().contains(ButtonType.CANCEL)
                                ? ButtonType.CANCEL
                                : ButtonType.OK;
                        ((Button) pane.lookupButton(close)).fire();
                      }
                      return;
                    }
                  }
                }));
    inspector.setCycleCount(Timeline.INDEFINITE);
    inspector.play();
    try {
      trigger.run();
    } finally {
      inspector.stop();
    }
    assertTrue(inspected.get(), "the action must open its real message dialog");
    if (failure.get() != null) fail("Action dialog presentation check failed", failure.get());
  }

  private static void verifyMessageDialog(
      MarketplaceApp app, String methodName, String message, Path screenshot) throws Exception {
    AtomicReference<Throwable> failure = new AtomicReference<>();
    Timeline inspector = new Timeline();
    inspector
        .getKeyFrames()
        .add(
            new KeyFrame(
                Duration.millis(50),
                event -> {
                  if (!Platform.isNestedLoopRunning()) return;
                  for (Window window : new ArrayList<>(Window.getWindows())) {
                    if (!window.isShowing() || window.getScene() == null) continue;
                    DialogPane pane =
                        nodes(window.getScene().getRoot()).stream()
                            .filter(node -> node instanceof DialogPane)
                            .map(node -> (DialogPane) node)
                            .findFirst()
                            .orElse(null);
                    if (pane == null) continue;
                    inspector.stop();
                    try {
                      assertInstanceOf(TextArea.class, pane.getContent());
                      TextArea text = (TextArea) pane.getContent();
                      assertEquals(message, text.getText());
                      assertFalse(text.isEditable());
                      assertTrue(text.isWrapText());
                      assertTrue(window instanceof Stage dialog && dialog.isResizable());
                      assertTrue(pane.getButtonTypes().contains(ButtonType.OK));
                      assertEquals(
                          methodName.equals("confirm"),
                          pane.getButtonTypes().contains(ButtonType.CANCEL));
                      text.selectRange(message.length() - 23, message.length());
                      assertTrue(text.getSelectedText().contains("COMPLETE MESSAGE"));
                      if (screenshot != null) capture(window.getScene(), screenshot);
                    } catch (Throwable problem) {
                      failure.set(problem);
                    } finally {
                      ButtonType close =
                          methodName.equals("confirm") ? ButtonType.CANCEL : ButtonType.OK;
                      ((Button) pane.lookupButton(close)).fire();
                    }
                    return;
                  }
                }));
    inspector.setCycleCount(Timeline.INDEFINITE);
    inspector.play();
    try {
      Method method =
          MarketplaceApp.class.getDeclaredMethod(
              methodName, methodName.equals("error") ? Throwable.class : String.class);
      method.setAccessible(true);
      Object result =
          method.invoke(
              app, methodName.equals("error") ? new IllegalArgumentException(message) : message);
      if (methodName.equals("confirm")) assertEquals(false, result);
    } finally {
      inspector.stop();
    }
    if (failure.get() != null) fail("Long-message dialog verification failed", failure.get());
  }

  private static List<Node> nodes(Node root) {
    List<Node> all = new ArrayList<>();
    all.add(root);
    if (root instanceof ScrollPane pane && pane.getContent() != null)
      all.addAll(nodes(pane.getContent()));
    if (root instanceof SplitPane split) for (Node item : split.getItems()) all.addAll(nodes(item));
    if (root instanceof Parent parent)
      for (Node child : parent.getChildrenUnmodifiable()) all.addAll(nodes(child));
    return all.stream().distinct().toList();
  }

  private static Timeline dismissDialogs() {
    Timeline closer =
        new Timeline(
            new KeyFrame(
                Duration.millis(50),
                event -> {
                  if (!Platform.isNestedLoopRunning()) return;
                  for (Window window : new ArrayList<>(Window.getWindows()))
                    if (window.isShowing() && window.getScene() != null)
                      for (Node node : nodes(window.getScene().getRoot()))
                        if (node instanceof DialogPane pane) {
                          ButtonType close =
                              pane.getButtonTypes().contains(ButtonType.CANCEL)
                                  ? ButtonType.CANCEL
                                  : ButtonType.OK;
                          ((Button) pane.lookupButton(close)).fire();
                        }
                }));
    closer.setCycleCount(Timeline.INDEFINITE);
    closer.play();
    return closer;
  }

  private static void assertNoTechnicalIds(Node root) {
    for (Node node : nodes(root))
      if (node instanceof TableView<?> table)
        assertTrue(
            table.getColumns().stream()
                .noneMatch(
                    c ->
                        c.getUserData().equals("id")
                            || c.getUserData().toString().endsWith("_id")
                            || Set.of("kind", "revision", "hidden", "anonymous", "token")
                                .contains(c.getUserData())));
  }

  private static TextInputControl namedInput(Node root, String title) {
    return nodes(root).stream()
        .filter(
            n ->
                n instanceof VBox v
                    && v.getChildren().size() > 1
                    && v.getChildren().getFirst() instanceof Label label
                    && label.getText().equals(title))
        .map(n -> (TextInputControl) ((VBox) n).getChildren().get(1))
        .findFirst()
        .orElseThrow();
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
