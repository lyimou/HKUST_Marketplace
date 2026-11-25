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
import javafx.event.Event;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.control.Button;
import javafx.scene.control.ScrollPane;
import javafx.scene.image.WritableImage;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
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
                  verifyRegistrationOptions(service, stage, dir);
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
                    List<String> profileLabels =
                        nodes(stage.getScene().getRoot()).stream()
                            .filter(Label.class::isInstance)
                            .map(node -> ((Label) node).getText())
                            .toList();
                    assertEquals(
                        role.equals("BUYER"),
                        profileLabels.contains("Residence hall / off-campus (optional)"));
                    assertFalse(profileLabels.contains("Residence / hall"));
                    assertEquals(role.equals("SELLER"), profileLabels.contains("Bio"));
                    assertEquals(
                        role.equals("SELLER"), profileLabels.contains("Preferred meet-up locations"));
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
                                .noneMatch(
                                    c -> List.of("id", "ref_id", "context").contains(c.getUserData())));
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
                        }
                        if (role.equals("SELLER")) verifyNotificationSelection(table, stage);
                        if (!table.getItems().isEmpty()) {
                          table.getSelectionModel().selectFirst();
                          Row selectedNotice = (Row) table.getSelectionModel().getSelectedItem();
                          inspectActionDialog(
                              () -> findButton(stage.getScene().getRoot(), "Read / view").fire(),
                              text -> {
                                assertTrue(text.contains(selectedNotice.text("display_message")));
                                assertFalse(selectedNotice.text("context").isBlank());
                                assertTrue(text.contains(selectedNotice.text("context")));
                                if (!role.equals("ADMIN")) {
                                  assertFalse(
                                      text.matches("(?s).*(?:Borrow|Deal|conversation|Report) #\\d+.*"));
                                  assertFalse(text.contains("NEW_MESSAGE"));
                                }
                              },
                              dir.resolve(role + "-notification-details.png"));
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
                    assertTrue(urgentFilter.getItems().containsAll(List.of("Yes", "No")));
                    ComboBox<?> categoryFilter =
                        nodes(stage.getScene().getRoot()).stream()
                            .filter(n -> n instanceof ComboBox<?> c && "category".equals(c.getPromptText()))
                            .map(n -> (ComboBox<?>) n)
                            .findFirst()
                            .orElseThrow();
                    assertTrue(
                        categoryFilter.getItems().contains(
                            role.equals("BUYER")
                                ? "Borrow reminder"
                                : role.equals("SELLER") ? "Rating received" : "Report update"));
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
                      verifyPreviewReviewsStayInPopup(app, stage, listingId, dir);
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
                      @SuppressWarnings("unchecked")
                      ComboBox<String> styles =
                          (ComboBox<String>)
                              nodes(popup.getScene().getRoot()).stream()
                                  .filter(
                                      n ->
                                          n instanceof ComboBox<?> c
                                              && c.getItems()
                                                  .containsAll(
                                                      List.of("short", "medium", "detailed")))
                                  .findFirst()
                                  .orElseThrow();
                      for (String style : List.of("short", "medium", "detailed")) {
                        styles.setValue(style);
                        assertTrue(
                            nodes(popup.getScene().getRoot()).stream()
                                .anyMatch(
                                    n ->
                                        n instanceof Label label
                                            && label
                                                .getText()
                                                .equals(AiClient.descriptionLengthHint(style))));
                      }
                      styles.setValue("short");
                      findButton(popup.getScene().getRoot(), "Preview as buyer").fire();
                      Stage unsavedPreview = popupStage("Buyer preview");
                      assertTrue(nodes(unsavedPreview.getScene().getRoot()).stream()
                          .anyMatch(node -> node instanceof Label label
                              && label.getText().contains("YYYY-MM-DD HH:mm:ss (after approval)")));
                      assertTrue(nodes(unsavedPreview.getScene().getRoot()).stream()
                          .anyMatch(node -> node instanceof Label label
                              && label.getText().contains("Unsaved editor preview")));
                      assertTrue(popup.isShowing());
                      assertNavigation(stage.getScene().getRoot(), "Statistics");
                      capture(unsavedPreview.getScene(), dir.resolve("SELLER-unsaved-preview.png"));
                      unsavedPreview.close();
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
                      assertTrue(
                          comboContaining(editPopup.getScene().getRoot(), "charlie").isDisabled(),
                          "administrator must not reassign an existing listing through the editor");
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
                  verifyExpiredBorrowRequest(app, service, admin, seller, buyer, dir);
                  verifyAdminReviewContext(app, service, admin, seller, buyer, listingId, dir);
                  long ordinaryAdminId =
                      service.addAccount(
                          admin, "uiordinaryadmin", "Ordinary UI Admin", "AdminDemo!2026", "ADMIN");
                  verifyManagedUserForms(
                      app, service, admin, stage, sellerId, buyerId, ordinaryAdminId, dir);
                  verifyAdminListingDetailsAndVersions(app, service, admin, stage, listingId, dir);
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

  /**
   * Verify role-specific optional inputs through the public registration form.
   *
   * <pre>
   * Args:
   * - service: The isolated service used to inspect newly registered account profiles.
   * - main: The login window containing the public registration button.
   * - dir: The destination for buyer and seller registration screenshots.
   *
   * Returns:
   * - No value; assertions verify visibility, input retention and stored optional fields.
   * </pre>
   */
  private static void verifyRegistrationOptions(
      MarketplaceService service, Stage main, Path dir) throws Exception {
    String password = "Registration!2026";
    for (boolean blank : List.of(false, true)) {
      for (String role : List.of("BUYER", "SELLER")) {
        findButton(main.getScene().getRoot(), "Create buyer / seller account").fire();
        Stage dialog = popupStage("Create account");
        Node root = dialog.getScene().getRoot();
        ComboBox<String> roles = accountRoles(dialog);
        assertFalse(roles.getItems().contains("ADMIN"));
        assertEquals("BUYER", roles.getValue());
        assertTrue(
            nodes(root).stream()
                .anyMatch(node -> node instanceof Label label && label.getText().equals(Passwords.RULES)));
        assertRegistrationOptions(root, true, false);
        TextInputControl residence =
            namedInput(root, "Residence hall / off-campus (optional, used for meet-up suggestions)");
        TextInputControl bio = namedInput(root, "Seller bio (optional)");
        TextInputControl location = namedInput(root, "Preferred meet-up locations (optional)");
        if (!blank) residence.setText("Hall II");
        roles.setValue("SELLER");
        assertRegistrationOptions(root, false, true);
        if (!blank) {
          bio.setText("Student selling used textbooks.");
          location.setText("Library; Academic Concourse");
        }
        roles.setValue("BUYER");
        assertRegistrationOptions(root, true, false);
        assertEquals(blank ? "" : "Hall II", residence.getText());
        roles.setValue("SELLER");
        assertRegistrationOptions(root, false, true);
        assertEquals(blank ? "" : "Student selling used textbooks.", bio.getText());
        assertEquals(blank ? "" : "Library; Academic Concourse", location.getText());
        roles.setValue(role);
        assertRegistrationOptions(root, role.equals("BUYER"), role.equals("SELLER"));
        String username = "ui-register-" + role.toLowerCase(Locale.ROOT) + (blank ? "-blank" : "");
        namedInput(root, "Username").setText(username);
        namedInput(root, "Full name").setText("Registration " + role);
        namedInput(root, "Password").setText(password);
        namedInput(root, "Confirm password").setText(password);
        if (!blank)
          capture(
              dialog.getScene(),
              dir.resolve("registration-" + role.toLowerCase(Locale.ROOT) + ".png"));
        Timeline closer = dismissDialogs();
        try {
          findButton(root, "Create account").fire();
        } finally {
          closer.stop();
        }
        assertFalse(dialog.isShowing(), "Successful registration must close the form.");
        var registered = service.login(username, password, role);
        Row profile = service.profile(registered);
        assertEquals(role, profile.text("role"));
        assertEquals(!blank && role.equals("BUYER") ? "Hall II" : "", profile.text("residence"));
        assertEquals(
            !blank && role.equals("SELLER") ? "Student selling used textbooks." : "",
            profile.text("bio"));
        assertEquals(
            !blank && role.equals("SELLER") ? "Library; Academic Concourse" : "",
            profile.text("location"));
        service.logout(registered);
      }
    }
  }

  private static void assertRegistrationOptions(Node root, boolean buyer, boolean seller) {
    Node residence =
        namedInput(root, "Residence hall / off-campus (optional, used for meet-up suggestions)")
            .getParent();
    assertEquals(buyer, residence.isVisible());
    assertEquals(buyer, residence.isManaged());
    for (String title :
        List.of("Seller bio (optional)", "Preferred meet-up locations (optional)")) {
      Node field = namedInput(root, title).getParent();
      assertEquals(seller, field.isVisible());
      assertEquals(seller, field.isManaged());
    }
  }

  /**
   * Verify access to every account column and the role-specific administrator forms.
   *
   * <pre>
   * Args:
   * - app, service, admin: The application and its isolated administrator session.
   * - main: The main application window, resized to its supported minimum.
   * - seller, buyer, ordinaryAdmin: The existing test accounts reused by these checks.
   * - dir: The output directory for execution screenshots.
   *
   * Returns:
   * - No value; assertions verify scrolling, public account data and saved seller fields.
   * </pre>
   */
  private static void verifyManagedUserForms(
      MarketplaceApp app,
      MarketplaceService service,
      MarketplaceService.Session admin,
      Stage main,
      long seller,
      long buyer,
      long ordinaryAdmin,
      Path dir)
      throws Exception {
    set(app, "session", admin);
    set(app, "me", service.profile(admin));
    service.addAccount(admin, "ui-sort-buyer-one", "Sort Buyer One", "SortBuyer!2026", "BUYER");
    service.addAccount(admin, "ui-sort-buyer-two", "Sort Buyer Two", "SortBuyer!2026", "BUYER");
    call(app, "users");
    verifyGridSortAndSelectionHelp(main, dir);
    double width = main.getWidth(), height = main.getHeight();
    try {
      main.setWidth(main.getMinWidth());
      main.setHeight(main.getMinHeight());
      settleWindowResize();
      assertTrue(main.getScene().getWidth() <= main.getMinWidth());
      assertTrue(main.getScene().getWidth() < width - 50);
      main.getScene().getRoot().applyCss();
      main.getScene().getRoot().layout();
      TableView<?> table =
          nodes(main.getScene().getRoot()).stream()
              .filter(node -> node instanceof TableView<?>)
              .map(node -> (TableView<?>) node)
              .findFirst()
              .orElseThrow();
      assertEquals(TableView.UNCONSTRAINED_RESIZE_POLICY, table.getColumnResizePolicy());
      ScrollBar horizontal =
          table.lookupAll(".scroll-bar").stream()
              .filter(node -> node instanceof ScrollBar bar
                  && bar.getOrientation() == javafx.geometry.Orientation.HORIZONTAL)
              .map(node -> (ScrollBar) node)
              .findFirst()
              .orElseThrow();
      assertTrue(horizontal.isVisible(), "Wide account tables need a horizontal scrollbar.");
      assertTrue(horizontal.getMax() > horizontal.getMin());
      horizontal.setValue(horizontal.getMax());
      table.layout();
      assertEquals(horizontal.getMax(), horizontal.getValue());
      capture(main.getScene(), dir.resolve("ADMIN-minimum-window.png"));
    } finally {
      main.setWidth(width);
      main.setHeight(height);
      settleWindowResize();
    }

    for (long id : new long[] {seller, buyer, ordinaryAdmin}) {
      selectRowById(main.getScene().getRoot(), id);
      findButton(main.getScene().getRoot(), "Edit selected user").fire();
      Stage editor = popupStage("Edit account");
      Node root = editor.getScene().getRoot();
      boolean isSeller = id == seller;
      assertEquals(
          isSeller,
          nodes(root).stream().anyMatch(node -> node instanceof CheckBox checkbox
              && checkbox.getText().contains("Verified seller")));
      if (isSeller) {
        namedInput(root, "Seller bio (optional)").setText("Admin-reviewed seller profile.");
        namedInput(root, "Preferred meet-up locations (optional)").setText("Library");
        Timeline accept = dismissDialogs(true);
        try {
          findButton(root, "Save").fire();
        } finally {
          accept.stop();
        }
        assertFalse(editor.isShowing());
        assertEquals("Admin-reviewed seller profile.", service.userDetail(admin, seller).text("bio"));
      } else {
        if (id == buyer) namedInput(root, "Residence hall / off-campus (optional)");
        editor.close();
      }
    }
    selectRowById(main.getScene().getRoot(), seller);
    findButton(main.getScene().getRoot(), "View selected user").fire();
    Stage detail = popupStage("Account details");
    TextArea information =
        nodes(detail.getScene().getRoot()).stream()
            .filter(node -> node instanceof TextArea)
            .map(node -> (TextArea) node)
            .findFirst().orElseThrow();
    assertFalse(information.isEditable());
    assertTrue(information.getText().contains("Admin-reviewed seller profile."), information.getText());
    assertTrue(information.getText().contains("Preferred meet-up locations: Library"));
    assertFalse(information.getText().contains("pbkdf2$"));
    assertFalse(information.getText().contains("password_hash"));
    capture(detail.getScene(), dir.resolve("ADMIN-account-details.png"));
    detail.close();
  }

  private static void verifyPreviewReviewsStayInPopup(
      MarketplaceApp app, Stage main, long listing, Path dir) throws Exception {
    Parent workspace = main.getScene().getRoot();
    selectRowById(main.getScene().getRoot(), listing);
    findButton(main.getScene().getRoot(), "View as buyer").fire();
    Stage preview = popupStage("Buyer preview");
    findButton(preview.getScene().getRoot(), "Seller reviews").fire();
    Stage reviews = popupStage("Seller reviews");
    assertSame(workspace, main.getScene().getRoot());
    assertNavigation(main.getScene().getRoot(), "My listings");
    assertTrue(preview.isShowing());
    capture(reviews.getScene(), dir.resolve("SELLER-preview-reviews.png"));
    reviews.close();
    preview.close();
  }

  @SuppressWarnings("unchecked")
  private static void verifyGridSortAndSelectionHelp(Stage main, Path dir) throws Exception {
    Node root = main.getScene().getRoot();
    assertTrue(nodes(root).stream().anyMatch(node -> node instanceof Label label
        && label.getText().contains("Ctrl") && label.getText().contains("Shift")));
    TableView<Row> table = (TableView<Row>) nodes(root).stream()
        .filter(node -> node instanceof TableView<?>).findFirst().orElseThrow();
    TableColumn<Row, ?> id = table.getColumns().stream()
        .filter(column -> "id".equals(column.getUserData())).findFirst().orElseThrow();
    assertTrue(table.getItems().stream().anyMatch(row -> row.number("id") >= 10));
    id.setSortType(TableColumn.SortType.ASCENDING);
    table.getSortOrder().setAll(id);
    table.sort();
    assertIdOrder(table, false);
    capture(main.getScene(), dir.resolve("ADMIN-numeric-sort.png"));
    findButton(root, "Refresh").fire();
    assertEquals(List.of(id), new ArrayList<>(table.getSortOrder()));
    assertIdOrder(table, false);
    TextField search = (TextField) nodes(root).stream()
        .filter(node -> node instanceof TextField field
            && "Search all displayed fields".equals(field.getPromptText()))
        .findFirst().orElseThrow();
    ComboBox<String> column = (ComboBox<String>) nodes(root).stream()
        .filter(node -> node instanceof ComboBox<?> && "Search column".equals(node.getAccessibleText()))
        .findFirst().orElseThrow();
    assertTrue(column.getItems().containsAll(List.of("username", "full_name")));
    assertFalse(column.getItems().contains("password_hash"));
    assertTrue(nodes(root).stream().filter(node -> node instanceof ComboBox<?>)
        .map(node -> (ComboBox<?>) node)
        .anyMatch(filter -> filter.getItems().containsAll(List.of("ACTIVE", "DEACTIVATED", "DELETED"))));
    search.setText("ui-sort-buyer-one");
    assertEquals(1, table.getItems().size());
    column.setValue("full_name");
    assertTrue(table.getItems().isEmpty());
    column.setValue("username");
    assertEquals(1, table.getItems().size());
    column.setValue("All displayed columns");
    search.setText("ui");
    assertEquals(List.of(id), new ArrayList<>(table.getSortOrder()));
    assertTrue(table.getItems().size() > 1);
    assertIdOrder(table, false);
    id.setSortType(TableColumn.SortType.DESCENDING);
    table.sort();
    assertIdOrder(table, true);
    findButton(root, "Refresh").fire();
    assertIdOrder(table, true);
    assertEquals(TableColumn.SortType.DESCENDING, id.getSortType());
    search.clear();
    assertIdOrder(table, true);
    table.getSortOrder().clear();
    findButton(root, "Refresh").fire();
  }

  private static void assertIdOrder(TableView<Row> table, boolean descending) {
    List<Long> actual = table.getItems().stream().map(row -> row.number("id")).toList();
    List<Long> expected = actual.stream()
        .sorted(descending ? Comparator.reverseOrder() : Comparator.naturalOrder()).toList();
    assertEquals(expected, actual);
  }

  private static void settleWindowResize() {
    Object loop = new Object();
    javafx.animation.PauseTransition pulse =
        new javafx.animation.PauseTransition(Duration.millis(150));
    pulse.setOnFinished(event -> Platform.exitNestedEventLoop(loop, null));
    pulse.play();
    Platform.enterNestedEventLoop(loop);
  }

  /**
   * Exercise administrator detail and version-history controls with an isolated listing edit.
   *
   * <pre>
   * Args:
   * - app, service, admin: The application and its isolated administrator session.
   * - main: The main window containing the listing management table.
   * - listing: The existing listing whose prior transaction tests have completed.
   * - dir: The destination for detail and readable change-history screenshots.
   *
   * Returns:
   * - No value; assertions verify read-only details and complete human-readable changes.
   * </pre>
   */
  private static void verifyAdminListingDetailsAndVersions(
      MarketplaceApp app, MarketplaceService service, MarketplaceService.Session admin,
      Stage main, long listing, Path dir) throws Exception {
    Row stored = service.detail(admin, listing, false);
    MarketplaceService.ListingInput input = MarketplaceService.input(stored);
    service.saveListing(admin, listing, stored.number("seller_id"),
        new MarketplaceService.ListingInput(input.title(), input.category(), input.secondary(),
            input.type(), input.condition(), input.description() + "\nReadable version history check.",
            input.price(), input.duration(), input.location(), input.photos()),
        false, stored.number("revision"));
    call(app, "browse", "all");
    assertNull(findButton(main.getScene().getRoot(), "View as buyer / details"));
    assertNull(findButton(main.getScene().getRoot(), "View as buyer"));
    selectRowById(main.getScene().getRoot(), listing);
    findButton(main.getScene().getRoot(), "View details").fire();
    Stage details = popupStage("Listing details");
    String displayed = nodes(details.getScene().getRoot()).stream()
        .filter(node -> node instanceof Label).map(node -> ((Label) node).getText())
        .reduce("", (all, text) -> all + "\n" + text);
    assertTrue(displayed.contains("Listing reference: #" + listing));
    assertTrue(displayed.contains("Readable version history check."));
    assertTrue(displayed.contains("Created:"));
    assertTrue(displayed.contains("Submitted:"));
    assertTrue(displayed.contains("Published:"));
    assertNull(findButton(details.getScene().getRoot(), "Make offer"));
    capture(details.getScene(), dir.resolve("ADMIN-listing-details.png"));
    details.close();
    findButton(main.getScene().getRoot(), "Version history").fire();
    Stage history = popupStage("Listing versions");
    TableView<?> table = (TableView<?>) nodes(history.getScene().getRoot()).stream()
        .filter(node -> node instanceof TableView<?>).findFirst().orElseThrow();
    assertEquals(List.of("created_at", "changed_by", "changes"), table.getColumns().stream()
        .map(TableColumn::getUserData).toList());
    assertFalse(table.getItems().isEmpty());
    table.getSelectionModel().clearAndSelect(0);
    capture(history.getScene(), dir.resolve("ADMIN-version-history.png"));
    findButton(history.getScene().getRoot(), "View selected changes").fire();
    Stage changes = popupStage("Version changes");
    TextArea text = (TextArea) nodes(changes.getScene().getRoot()).stream()
        .filter(node -> node instanceof TextArea).findFirst().orElseThrow();
    assertFalse(text.isEditable());
    assertTrue(text.getText().contains("Before:"));
    assertTrue(text.getText().contains("After:"));
    assertTrue(text.getText().contains("Readable version history check."));
    assertTrue(text.getText().contains("admin@ust.hk"));
    assertFalse(text.getText().contains("before_json"));
    assertFalse(text.getText().contains("price_cents"));
    capture(changes.getScene(), dir.resolve("ADMIN-version-changes.png"));
    changes.close();
    history.close();
  }

  private static void verifyAdminReviewContext(
      MarketplaceApp app,
      MarketplaceService service,
      MarketplaceService.Session admin,
      MarketplaceService.Session seller,
      MarketplaceService.Session buyer,
      long listingId,
      Path dir)
      throws Exception {
    Row pending =
        service.requests(seller).stream()
            .filter(r -> r.number("listing_id") == listingId && r.is("status", "PENDING"))
            .findFirst()
            .orElseThrow();
    long deal = service.accept(seller, pending.number("id"), pending.number("revision"));
    service.complete(buyer, deal);
    long review = service.review(buyer, deal, 5, "The textbook matched its description.", true);
    service.reply(seller, review, "Thank you for the feedback.");
    service.report(seller, review, true, "Inspect this review and its transaction context.");
    set(app, "session", admin);
    set(app, "me", service.profile(admin));
    call(app, "dashboard");
    call(app, "reviews", 0L);
    Stage main = (Stage) get(app, "stage");
    selectRowById(main.getScene().getRoot(), review);
    java.util.function.Consumer<String> verify =
        text -> {
          for (String expected :
              List.of(
                  "Listing: Calculus textbook",
                  "Deal #" + deal,
                  "Deal type: Bought",
                  "Deal status: Completed",
                  "Agreed price: HK$70.00",
                  "Buyer: alice",
                  "Seller: charlie",
                  "Anonymous: Yes",
                  "The textbook matched its description.",
                  "Thank you for the feedback.")) assertTrue(text.contains(expected), text);
        };
    inspectActionDialog(
        () -> findButton(main.getScene().getRoot(), "Read full review").fire(),
        verify,
        dir.resolve("ADMIN-review-context.png"));
    verifyBuyerReviewsAndFilteredModeration(app, service, admin, seller, review, dir);
    service.hideReview(admin, review, "Hidden review remains inspectable by administrators.");
    call(app, "reports");
    long reportId =
        service.reports(admin).stream()
            .filter(r -> r.number("review_id") == review)
            .findFirst()
            .orElseThrow()
            .number("id");
    selectRowById(main.getScene().getRoot(), reportId);
    assertTrue(findButton(main.getScene().getRoot(), "Uphold & remove / hide target").isDisabled());
    assertFalse(findButton(main.getScene().getRoot(), "Record as reviewed").isDisabled());
    inspectActionDialog(
        () -> findButton(main.getScene().getRoot(), "Inspect target").fire(),
        text -> {
          verify.accept(text);
          assertTrue(text.contains("Hidden: Yes"));
        },
        dir.resolve("ADMIN-report-review-context.png"));
  }

  private static void verifyBuyerReviewsAndFilteredModeration(
      MarketplaceApp app, MarketplaceService service, MarketplaceService.Session admin,
      MarketplaceService.Session seller, long fiveStar, Path dir) throws Exception {
    var other = service.login("bob", "BuyerDemo!2026", "BUYER");
    long sellerId = service.profile(seller).number("id");
    long giveaway = service.listings(other, "all").stream()
        .filter(row -> row.is("type", "GIVEAWAY")).findFirst().orElseThrow().number("id");
    long claim = service.propose(other, giveaway, new MarketplaceService.Terms(0, 0, 0), "ui-review-claim");
    long collected = service.accept(seller, claim, 1);
    service.complete(other, collected);
    String comment = "The meetup was at the Library.";
    long threeStar = service.review(other, collected, 3, comment, false);
    Stage main = (Stage) get(app, "stage");
    set(app, "session", other);
    set(app, "me", service.profile(other));
    long loan = service.listings(other, "all").stream().filter(row -> row.is("type", "LEND"))
        .findFirst().orElseThrow().number("id");
    call(app, "detail", loan, true);
    Stage item = popupStage("Listing details");
    findButton(item.getScene().getRoot(), "Seller reviews").fire();
    Stage reviews = popupStage("Seller reviews");
    Node publicRoot = reviews.getScene().getRoot();
    ComboBox<String> order = selector(publicRoot, "Sort reviews by");
    assertEquals(List.of("Most recent", "Most helpful"), order.getItems());
    assertTrue(reviewCards(publicRoot).getFirst().getChildren().getFirst() instanceof Label first
        && first.getText().contains(comment));
    assertTrue(findButton(reviewCards(publicRoot).getFirst(), "Mark helpful").isDisabled());
    findButton(reviewCards(publicRoot).getLast(), "Mark helpful").fire();
    assertTrue(findButton(reviewCards(publicRoot).getLast(), "Marked helpful").isDisabled());
    assertEquals(1, service.reviews(other, sellerId, true).getFirst().number("helpful"));
    order.setValue("Most helpful");
    order.fireEvent(new javafx.event.ActionEvent());
    assertNotNull(findButton(reviewCards(publicRoot).getFirst(), "Marked helpful"));
    capture(reviews.getScene(), dir.resolve("BUYER-review-vote-and-sort.png"));
    order.setValue("Most recent");
    order.fireEvent(new javafx.event.ActionEvent());
    assertTrue(findButton(reviewCards(publicRoot).getFirst(), "Mark helpful").isDisabled());
    item.close();

    set(app, "session", admin);
    set(app, "me", service.profile(admin));
    call(app, "reviews", 0L);
    Node adminRoot = main.getScene().getRoot();
    TableView<Row> table = tableWithColumn(adminRoot, "score");
    ComboBox<String> scope = selector(adminRoot, "Search column");
    scope.setValue("buyer");
    TextField search = (TextField) nodes(adminRoot).stream().filter(n -> n instanceof TextField field
        && "Search Buyer".equals(field.getPromptText())).findFirst().orElseThrow();
    search.setText("bob");
    assertEquals(List.of(threeStar), table.getItems().stream().map(row -> row.number("id")).toList());
    search.clear();
    selectRowById(adminRoot, fiveStar);
    selector(adminRoot, "seller").setValue("charlie");
    selector(adminRoot, "score").setValue("3");
    DatePicker from = nodes(adminRoot).stream().filter(DatePicker.class::isInstance)
        .map(DatePicker.class::cast).findFirst().orElseThrow();
    from.setValue(java.time.Instant.ofEpochSecond(service.adminReviewDetail(admin, threeStar).number("created_at"))
        .atZone(java.time.ZoneId.of("Asia/Hong_Kong")).toLocalDate());
    assertTrue(table.getSelectionModel().isEmpty());
    assertEquals(List.of(threeStar), table.getItems().stream().map(row -> row.number("id")).toList());
    selectRowById(adminRoot, threeStar);
    Button hide = findButton(adminRoot, "Hide selected review");
    submitModeration(hide, "", text -> assertTrue(text.contains("moderation reason is required")), null);
    assertEquals(0, service.adminReviewDetail(admin, threeStar).number("hidden"));
    selectRowById(adminRoot, threeStar);
    submitModeration(hide, "UI direct moderation test", text -> {
      assertTrue(text.contains("3 stars"));
      assertTrue(text.contains(comment));
      selector(adminRoot, "score").setValue("All");
      from.setValue(null);
      selectRowById(adminRoot, fiveStar);
    }, dir.resolve("ADMIN-review-hide-confirmation.png"));
    assertEquals(1, service.adminReviewDetail(admin, threeStar).number("hidden"));
    assertEquals(0, service.adminReviewDetail(admin, fiveStar).number("hidden"));

    set(app, "session", seller);
    set(app, "me", service.profile(seller));
    call(app, "reviews", sellerId);
    assertEquals(List.of(fiveStar), tableWithColumn(main.getScene().getRoot(), "score").getItems()
        .stream().map(row -> row.number("id")).toList());
    set(app, "session", other);
    set(app, "me", service.profile(other));
    findButton(publicRoot, "Refresh reviews").fire();
    assertEquals(1, reviewCards(publicRoot).size());
    assertTrue(nodes(publicRoot).stream().anyMatch(node -> node instanceof Label label
        && label.getText().equals("Average rating: 5.00 / 5")));
    reviews.close();
    set(app, "session", admin);
    set(app, "me", service.profile(admin));
  }

  private static List<VBox> reviewCards(Node root) {
    return nodes(root).stream().distinct().filter(n -> n instanceof VBox
            && n.getStyleClass().contains("card"))
        .map(VBox.class::cast).toList();
  }

  private static void submitModeration(
      Button action, String reason, java.util.function.Consumer<String> verify, Path screenshot) {
    AtomicBoolean inspected = new AtomicBoolean();
    AtomicReference<Throwable> failure = new AtomicReference<>();
    Timeline dialogs = new Timeline(new KeyFrame(Duration.millis(50), event -> {
      if (!Platform.isNestedLoopRunning()) return;
      for (Window window : new ArrayList<>(Window.getWindows())) {
        if (!window.isShowing() || window.getScene() == null) continue;
        DialogPane pane = nodes(window.getScene().getRoot()).stream()
            .filter(DialogPane.class::isInstance).map(DialogPane.class::cast).findFirst().orElse(null);
        if (pane == null) continue;
        try {
          if (pane.getContent() instanceof TextArea message) {
            if (inspected.getAndSet(true)) {
              assertEquals("Information", pane.getHeaderText());
              assertFalse(message.getText().contains("skipped"));
            } else {
              assertEquals(!reason.isEmpty(), pane.getButtonTypes().contains(ButtonType.CANCEL));
              verify.accept(message.getText());
              if (screenshot != null) capture(window.getScene(), screenshot);
            }
          } else {
            TextField input = nodes(pane).stream().filter(TextField.class::isInstance)
                .map(TextField.class::cast).findFirst().orElseThrow();
            input.setText(reason);
          }
        } catch (Throwable problem) {
          failure.set(problem);
        } finally {
          ((Button) pane.lookupButton(failure.get() != null
              && pane.getButtonTypes().contains(ButtonType.CANCEL) ? ButtonType.CANCEL : ButtonType.OK)).fire();
        }
        return;
      }
    }));
    dialogs.setCycleCount(Timeline.INDEFINITE);
    dialogs.play();
    try { action.fire(); } finally { dialogs.stop(); }
    assertTrue(inspected.get(), "Expected a moderation confirmation or validation dialog");
    if (failure.get() != null) fail("Moderation dialog check failed", failure.get());
  }

  @SuppressWarnings("unchecked")
  private static ComboBox<String> selector(Node root, String label) {
    return (ComboBox<String>) nodes(root).stream().filter(node -> node instanceof ComboBox<?> c
        && (label.equals(c.getAccessibleText()) || label.equals(c.getPromptText())))
        .findFirst().orElseThrow();
  }

  @SuppressWarnings("unchecked")
  private static ComboBox<String> comboContaining(Node root, String item) {
    return (ComboBox<String>) nodes(root).stream()
        .filter(node -> node instanceof ComboBox<?> c
            && c.getItems().stream().anyMatch(value -> String.valueOf(value).contains(item)))
        .findFirst()
        .orElseThrow();
  }

  @SuppressWarnings("unchecked")
  private static TableView<Row> tableWithColumn(Node root, String column) {
    return (TableView<Row>) nodes(root).stream().filter(node -> node instanceof TableView<?> table
        && table.getColumns().stream().anyMatch(c -> column.equals(c.getUserData())))
        .findFirst().orElseThrow();
  }

  @SuppressWarnings("unchecked")
  private static void selectRowById(Node root, long id) {
    for (Node node : nodes(root))
      if (node instanceof TableView<?> raw) {
        TableView<Row> table = (TableView<Row>) raw;
        for (Row row : table.getItems())
          if (row.number("id") == id) {
            table.getSelectionModel().clearAndSelect(table.getItems().indexOf(row));
            return;
          }
      }
    fail("Required review/report row was not displayed.");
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
    long views = service.detail(buyer, loan, false).number("view_count");
    call(app, "quickPreview", loan);
    Stage quick = popupStage("Quick preview");
    assertTrue(nodes(quick.getScene().getRoot()).stream()
        .noneMatch(node -> node instanceof Button || node instanceof CheckBox));
    assertEquals(views, service.detail(buyer, loan, false).number("view_count"));
    quick.close();
    call(app, "detail", loan, true);
    Stage open = popupStage("Listing details");
    open.setHeight(350);
    settleWindowResize();
    ScrollPane listingScroll = (ScrollPane) open.getScene().getRoot();
    assertTrue(listingScroll.getContent().getBoundsInLocal().getHeight()
        > listingScroll.getViewportBounds().getHeight());
    assertEquals(listingScroll.getVmin(), listingScroll.getVvalue());
    assertEquals(views + 1, service.detail(buyer, loan, false).number("view_count"));
    open.close();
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
    Node root = dialog.getScene().getRoot();
    TextInputControl from = inputById(root, "borrow-start"),
        days = inputById(root, "borrow-days"),
        hours = inputById(root, "borrow-hours"),
        minutes = inputById(root, "borrow-minutes"),
        seconds = inputById(root, "borrow-seconds"),
        end = inputById(root, "borrow-end");
    assertFalse(end.isEditable());
    from.setText(dates.format(java.time.Instant.ofEpochSecond(start)));
    days.setText("1");
    hours.setText("2");
    minutes.setText("3");
    seconds.setText("4");
    assertEquals(dates.format(java.time.Instant.ofEpochSecond(start + 93784)), end.getText());
    from.setText(dates.format(java.time.Instant.ofEpochSecond(start + 60)));
    assertEquals(dates.format(java.time.Instant.ofEpochSecond(start + 60 + 93784)), end.getText());
    seconds.setText("60");
    assertTrue(end.getText().isEmpty());
    Timeline invalidInput = dismissDialogs();
    invalidInput.play();
    try {
      findButton(root, "Confirm proposal").fire();
    } finally {
      invalidInput.stop();
    }
    assertTrue(service.requests(buyer).stream().noneMatch(row -> row.number("listing_id") == loan));
    from.setText(dates.format(java.time.Instant.ofEpochSecond(start)));
    days.setText("0");
    hours.setText("0");
    minutes.setText("0");
    seconds.setText("5");
    assertEquals(dates.format(java.time.Instant.ofEpochSecond(start + 5)), end.getText());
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
    set(app, "session", seller);
    set(app, "me", service.profile(seller));
    call(app, "proposal", service.detail(seller, loan, false), request);
    Stage counter = popupStage("Proposal");
    assertEquals("0", inputById(counter.getScene().getRoot(), "borrow-days").getText());
    assertEquals("0", inputById(counter.getScene().getRoot(), "borrow-hours").getText());
    assertEquals("0", inputById(counter.getScene().getRoot(), "borrow-minutes").getText());
    assertEquals("5", inputById(counter.getScene().getRoot(), "borrow-seconds").getText());
    assertEquals(
        dates.format(java.time.Instant.ofEpochSecond(start + 5)),
        inputById(counter.getScene().getRoot(), "borrow-end").getText());
    capture(counter.getScene(), dir.resolve("SELLER-borrow-counter-duration.png"));
    counter.close();
    service.saveAssociation(buyer, "favourite", Long.toString(loan), true);
    verifyReportSyncAfterTakedown(app, service, admin, buyer, loan, dir);
    set(app, "session", buyer);
    set(app, "me", service.profile(buyer));
    call(app, "dashboard");
    call(app, "detail", loan, false);
    Stage historical = popupStage("Listing details");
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

  private static void verifyReportSyncAfterTakedown(
      MarketplaceApp app, MarketplaceService service, MarketplaceService.Session admin,
      MarketplaceService.Session buyer, long listingId, Path dir) throws Exception {
    service.report(buyer, listingId, false, "Check this listing for a moderation decision.");
    long reportId = service.reports(admin).stream().filter(r -> r.number("listing_id") == listingId)
        .findFirst().orElseThrow().number("id");
    set(app, "session", admin);
    set(app, "me", service.profile(admin));
    call(app, "dashboard");
    Stage main = (Stage) get(app, "stage");
    Node root = main.getScene().getRoot();
    findButton(root, "Reports").fire();
    selectRowById(root, reportId);
    assertFalse(findButton(root, "Uphold & remove / hide target").isDisabled());
    assertTrue(findButton(root, "Record as reviewed").isDisabled());

    findButton(root, "All listings").fire();
    selectRowById(root, listingId);
    String reason = "Removed during UI regression";
    submitModeration(findButton(root, "Take down"), reason,
        text -> assertTrue(text.contains("Remove selected listings?")), null);
    findButton(root, "Reports").fire();
    TableView<Row> table = tableWithColumn(root, "target_status");
    Row pending = table.getItems().stream().filter(r -> r.number("id") == reportId).findFirst().orElseThrow();
    assertTrue(pending.is("target_status", "REMOVED"));
    assertTrue(pending.is("status", "PENDING"));
    selectRowById(table, reportId);
    assertTrue(findButton(root, "Uphold & remove / hide target").isDisabled());
    assertFalse(findButton(root, "Dismiss report").isDisabled());
    assertFalse(findButton(root, "Record as reviewed").isDisabled());
    capture(main.getScene(), dir.resolve("ADMIN-report-after-takedown.png"));
    findButton(root, "Inspect target").fire();
    Stage target = popupStage("Listing details");
    assertTrue(nodes(target.getScene().getRoot()).stream().anyMatch(n -> n instanceof Label label
        && label.getText().contains(reason)));
    target.close();

    int versions = service.versions(admin, listingId).size();
    submitModeration(findButton(root, "Record as reviewed"), "Evidence reviewed; already removed.",
        text -> assertTrue(text.contains("without changing its target")), null);
    selectRowById(table, reportId);
    Row decided = table.getSelectionModel().getSelectedItem();
    assertTrue(decided.is("status", "REVIEWED"));
    assertTrue(decided.is("target_status", "REMOVED"));
    assertTrue(findButton(root, "Record as reviewed").isDisabled());
    assertEquals(reason, service.detail(admin, listingId, false).text("reason"));
    assertEquals(versions, service.versions(admin, listingId).size());
  }

  private static void verifyExpiredBorrowRequest(
      MarketplaceApp app,
      MarketplaceService service,
      MarketplaceService.Session admin,
      MarketplaceService.Session seller,
      MarketplaceService.Session buyer,
      Path dir)
      throws Exception {
    Row listing =
        service.listings(buyer, "all").stream()
            .filter(row -> row.is("type", "LEND") && row.is("status", "LIVE"))
            .findFirst()
            .orElseThrow();
    long returnListing = service.saveListing(seller, 0, service.profile(seller).number("id"),
        new MarketplaceService.ListingInput("Loan receipt confirmation", "Books", "", "LEND",
            "USED", "A separate loan for the overdue confirmation flow.", 0, 3600,
            "Library", ListingPhotoFixtures.one()), true, 0);
    service.moderate(admin, returnListing, true, "",
        service.detail(admin, returnListing, false).number("revision"));
    long start = java.time.Instant.now().getEpochSecond() + 6;
    long end = start + 5;
    long request =
        service.propose(
            buyer,
            listing.number("id"),
            new MarketplaceService.Terms(0, start, end),
            "ui-expired-borrow");
    long accepted = service.propose(buyer, returnListing,
        new MarketplaceService.Terms(0, start, end), "ui-expired-deal");
    long dealId = service.accept(seller, accepted, 1);
    Object loop = new Object();
    Timeline waitForEnd = new Timeline();
    waitForEnd
        .getKeyFrames()
        .add(
            new KeyFrame(
                Duration.millis(100),
                event -> {
                  if (Platform.isNestedLoopRunning()
                      && java.time.Instant.now().getEpochSecond() >= end + 2) {
                    waitForEnd.stop();
                    Platform.exitNestedEventLoop(loop, null);
                  }
                }));
    waitForEnd.setCycleCount(Timeline.INDEFINITE);
    waitForEnd.play();
    try {
      Platform.enterNestedEventLoop(loop);
    } finally {
      waitForEnd.stop();
    }
    Row rejected =
        service.requests(buyer).stream()
            .filter(row -> row.number("id") == request)
            .findFirst()
            .orElseThrow();
    assertEquals("REJECTED", rejected.text("status"));
    assertEquals(end, rejected.number("end_at"));
    assertTrue(service.deals(buyer).stream().noneMatch(row -> row.number("request_id") == request));
    assertEquals("LIVE", service.detail(buyer, listing.number("id"), false).text("status"));
    for (var recipient : List.of(buyer, seller)) {
      assertTrue(
          service.notifications(recipient, false).stream()
              .anyMatch(
                  row ->
                      row.is("category", "BORROW_UPDATE")
                          && row.number("ref_id") == listing.number("id")
                          && row.text("display_message")
                              .toLowerCase(Locale.ROOT)
                              .contains("automatically rejected")));
    }
    set(app, "session", seller);
    set(app, "me", service.profile(seller));
    call(app, "dashboard");
    call(app, "deals", false);
    capture(((Stage) get(app, "stage")).getScene(), dir.resolve("SELLER-auto-rejected-borrow.png"));
    verifySellerReceipt(app, service, admin, seller, dealId, dir);
  }

  private static void verifySellerReceipt(
      MarketplaceApp app, MarketplaceService service, MarketplaceService.Session admin,
      MarketplaceService.Session seller, long dealId, Path dir) throws Exception {
    Stage main = (Stage) get(app, "stage");
    set(app, "session", admin);
    set(app, "me", service.profile(admin));
    call(app, "dashboard");
    findButton(main.getScene().getRoot(), "All deals").fire();
    Node root = main.getScene().getRoot();
    selector(root, "overdue").setValue("OVERDUE");
    TableView<Row> table = tableWithColumn(root, "overdue");
    assertEquals(List.of(dealId), table.getItems().stream().map(row -> row.number("id")).toList());
    assertEquals("RETURNED", table.getItems().getFirst().text("status"));
    main.getScene().getRoot().applyCss();
    main.getScene().getRoot().layout();
    assertTrue(table.lookupAll(".table-row-cell").stream().anyMatch(node -> node instanceof TableRow<?> row
        && row.getItem() == table.getItems().getFirst()
        && row.getBackground().getFills().stream().anyMatch(fill -> Color.web("#ffd5d5").equals(fill.getFill()))));
    capture(main.getScene(), dir.resolve("ADMIN-overdue-after-auto-return.png"));

    set(app, "session", seller);
    set(app, "me", service.profile(seller));
    call(app, "dashboard");
    call(app, "deals", false);
    TableView<Row> sellerDeals = tableWithColumn(main.getScene().getRoot(), "return_confirmed_at");
    Button receipt = findButton(main.getScene().getRoot(), "Confirm item received");
    assertTrue(receipt.isDisabled());
    selectRowById(sellerDeals, dealId);
    assertFalse(receipt.isDisabled());
    ScrollPane workspace = (ScrollPane) ((javafx.scene.layout.BorderPane) get(app, "shell")).getCenter();
    workspace.setVvalue(workspace.getVmax());
    capture(main.getScene(), dir.resolve("SELLER-confirm-borrow-receipt.png"));
    Timeline accept = dismissDialogs(true);
    try { receipt.fire(); } finally { accept.stop(); }
    Row confirmed = sellerDeals.getItems().stream().filter(row -> row.number("id") == dealId)
        .findFirst().orElseThrow();
    assertTrue(confirmed.number("return_confirmed_at") > 0);
    assertEquals("RETURNED", confirmed.text("status"));
    set(app, "session", admin);
    set(app, "me", service.profile(admin));
    call(app, "deals", false);
    selector(main.getScene().getRoot(), "overdue").setValue("OVERDUE");
    assertTrue(tableWithColumn(main.getScene().getRoot(), "overdue").getItems().isEmpty());
  }

  private static void verifyNotificationSelection(TableView<?> table, Stage stage) {
    assertTrue(table.getItems().size() >= 2, "The notification fixture needs a selectable range");
    table.requestFocus();
    table.getSelectionModel().clearAndSelect(0);
    table.getFocusModel().focus(0);
    Event.fireEvent(table, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.DOWN, true, false, false, false));
    assertEquals(List.of(0, 1), new ArrayList<>(table.getSelectionModel().getSelectedIndices()));
    findButton(stage.getScene().getRoot(), "Refresh").requestFocus();
    assertReadableNotices(table, stage);
    table.getSelectionModel().clearSelection();
    assertReadableNotices(table, stage);
  }

  private static void assertReadableNotices(TableView<?> table, Stage stage) {
    stage.getScene().getRoot().applyCss();
    stage.getScene().getRoot().layout();
    Set<Integer> rendered = new HashSet<>();
    for (Node node : table.lookupAll(".table-cell")) {
      if (!(node instanceof TableCell<?, ?> cell) || cell.isEmpty() || cell.getIndex() > 1
          || !"display_message".equals(cell.getTableColumn().getUserData())) continue;
      assertEquals(((Row) table.getItems().get(cell.getIndex())).text("display_message"), cell.getText());
      assertInstanceOf(Color.class, cell.getTextFill());
      assertTrue(((Color) cell.getTextFill()).getBrightness() < 0.45, "Text must remain legible after range selection");
      rendered.add(cell.getIndex());
    }
    assertEquals(Set.of(0, 1), rendered);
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
    return dismissDialogs(false);
  }

  private static Timeline dismissDialogs(boolean accept) {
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
                              !accept && pane.getButtonTypes().contains(ButtonType.CANCEL)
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

  private static TextInputControl inputById(Node root, String id) {
    return nodes(root).stream()
        .filter(node -> node instanceof TextInputControl && id.equals(node.getId()))
        .map(node -> (TextInputControl) node)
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
