package com.hkust.marketplace;

import java.io.*;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.*;
import java.time.*;
import java.time.chrono.IsoChronology;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.function.*;
import javafx.animation.*;
import javafx.application.*;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.value.ChangeListener;
import javafx.collections.*;
import javafx.css.PseudoClass;
import javafx.geometry.*;
import javafx.scene.*;
import javafx.scene.chart.*;
import javafx.scene.control.*;
import javafx.scene.image.*;
import javafx.scene.layout.*;
import javafx.stage.*;
import javafx.util.Duration;
import javafx.util.StringConverter;

public final class MarketplaceApp extends Application {
  private MarketplaceService service;
  private MarketplaceService.Session session;
  private Row me;
  private Stage stage;
  private BorderPane shell;
  private VBox content;
  private Label badge;
  private Timeline badgeTimer;
  private final Map<String, Button> navigation = new LinkedHashMap<>();
  private static final PseudoClass CURRENT_PAGE = PseudoClass.getPseudoClass("current-page");
  private static final PseudoClass OVERDUE_ROW = PseudoClass.getPseudoClass("overdue");
  private static final PseudoClass URGENT_ROW = PseudoClass.getPseudoClass("urgent");
  private static final String MULTI_SELECT_HELP =
      "Select multiple rows: hold Ctrl and click. Use Shift to select a continuous range.";
  private static final String MOST_RECENT = "Most recent", MOST_HELPFUL = "Most helpful";
  private Supplier<AiClient> aiClients = AiClient::new;
  private static final ZoneId ZONE = ZoneId.of("Asia/Hong_Kong");
  private static final DateTimeFormatter DATE =
      DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss").withResolverStyle(ResolverStyle.STRICT);

  @Override
  public void start(Stage primary) {
    Locale.setDefault(Locale.ENGLISH);
    stage = primary;
    stage.setTitle("HKUST Marketplace · Group 46");
    service =
        new MarketplaceService(
            Path.of(System.getProperty("marketplace.db", "data/marketplace.db")),
            Boolean.parseBoolean(System.getProperty("marketplace.testMode", "true")));
    service.startMaintenance();
    login();
    stage.setMinWidth(1000);
    stage.setMinHeight(720);
    stage.show();
    badgeTimer =
        new Timeline(
            new KeyFrame(
                Duration.seconds(3),
                e -> {
                  if (session != null)
                    try {
                      me = service.profile(session);
                      badge.setText("Notifications  ·  " + service.unread(session) + " unread");
                    } catch (RuntimeException ex) {
                      session = null;
                      login();
                    }
                }));
    badgeTimer.setCycleCount(Timeline.INDEFINITE);
    badgeTimer.play();
  }

  @Override
  public void stop() {
    if (badgeTimer != null) badgeTimer.stop();
    if (service != null) {
      service.logout(session);
      service.close();
    }
  }

  public static void main(String[] args) {
    launch(args);
  }

  private void scene(Parent root) {
    Scene scene = new Scene(root, 1280, 850);
    scene
        .getStylesheets()
        .add(Objects.requireNonNull(getClass().getResource("/app.css")).toExternalForm());
    stage.setScene(scene);
  }

  private void run(Runnable action) {
    try {
      action.run();
    } catch (Exception e) {
      error(e);
    }
  }

  private void error(Throwable e) {
    while (e.getCause() != null && (e instanceof java.util.concurrent.CompletionException))
      e = e.getCause();
    messageDialog(
            Alert.AlertType.ERROR,
            "Operation failed",
            Objects.toString(e.getMessage(), "Operation failed"),
            ButtonType.OK)
        .showAndWait();
  }

  private void info(String message) {
    messageDialog(Alert.AlertType.INFORMATION, "Information", message, ButtonType.OK).showAndWait();
  }

  private boolean confirm(String message) {
    Alert a =
        messageDialog(
            Alert.AlertType.CONFIRMATION,
            "Review and confirm",
            message,
            ButtonType.OK,
            ButtonType.CANCEL);
    return a.showAndWait().orElse(ButtonType.CANCEL) == ButtonType.OK;
  }

  private Optional<String> prompt(String title, String initial) {
    TextInputDialog d = new TextInputDialog(initial);
    d.initOwner(stage);
    d.setResizable(true);
    Label header = label(title);
    header.setMaxWidth(600);
    header.setMinHeight(Region.USE_PREF_SIZE);
    d.getDialogPane().setHeader(header);
    d.getDialogPane().setPrefWidth(660);
    return d.showAndWait();
  }

  /**
   * Present the complete message in a resizable, scrollable and selectable dialog.
   *
   * <pre>
   * Args:
   * - type: Information, error or confirmation behavior.
   * - header: Short purpose of the dialog.
   * - message: Complete text, including any line breaks.
   * - buttons: Existing confirmation or acknowledgement choices.
   *
   * Returns:
   * - An alert ready to show without truncating its message.
   * </pre>
   */
  private Alert messageDialog(
      Alert.AlertType type, String header, String message, ButtonType... buttons) {
    Alert dialog = new Alert(type, "", buttons);
    dialog.initOwner(stage);
    dialog.setHeaderText(header);
    dialog.setResizable(true);
    TextArea text = new TextArea(Objects.toString(message, ""));
    text.setEditable(false);
    text.setWrapText(true);
    text.setPrefRowCount(8);
    text.setPrefColumnCount(72);
    text.setMinHeight(100);
    text.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
    text.getStyleClass().add("dialog-message");
    text.setAccessibleText("Complete message");
    text.setAccessibleHelp("Scroll to read the complete message or select text to copy it.");
    dialog.getDialogPane().setContent(text);
    dialog.getDialogPane().setMinWidth(480);
    dialog.getDialogPane().setPrefWidth(660);
    dialog
        .getDialogPane()
        .getStylesheets()
        .add(Objects.requireNonNull(getClass().getResource("/app.css")).toExternalForm());
    return dialog;
  }

  private Button button(String title, Runnable action) {
    Button b = new Button(title);
    b.setOnAction(e -> run(action));
    return b;
  }

  private Button navigationButton(String title, Runnable action) {
    Button button = button(title, action);
    button.getStyleClass().add("navigation-button");
    navigation.put(title, button);
    return button;
  }

  /**
   * Mark the current workspace consistently, including programmatic page changes.
   *
   * <pre>
   * Args:
   * - title: The heading of the page being displayed.
   *
   * Returns:
   * - No value; one matching navigation item is marked as the current page.
   * </pre>
   */
  private void selectNavigation(String title) {
    String destination =
        switch (title) {
          case "Campus marketplace" -> me.is("role", "ADMIN") ? "All listings" : "Marketplace";
          case "Recommended · most requested" -> "Recommendations";
          case "Preferred categories" -> "Category bookmarks";
          case "Incoming requests & deals" -> "Incoming requests";
          case "Seller statistics" -> "Statistics";
          case "Seller reviews & feedback" ->
              me.is("role", "ADMIN") ? "Seller ratings" : "Reviews & feedback";
          case "Manage accounts" -> "Manage users";
          case "Moderation reports" -> "Reports";
          case "Administrative activity log" -> "Activity log";
          default -> title;
        };
    if (!navigation.containsKey(destination)) return;
    navigation.forEach(
        (name, button) -> {
          boolean current = name.equals(destination);
          button.pseudoClassStateChanged(CURRENT_PAGE, current);
          button.setAccessibleHelp(current ? "Current page" : null);
        });
  }

  private Label label(String text) {
    Label l = new Label(text);
    l.setWrapText(true);
    return l;
  }

  private Label heading(String text) {
    Label l = label(text);
    l.getStyleClass().add("heading");
    return l;
  }

  private VBox box(Node... children) {
    VBox b = new VBox(12, children);
    b.setPadding(new Insets(18));
    return b;
  }

  private FlowPane flow(Node... children) {
    FlowPane p = new FlowPane(10, 10, children);
    p.setAlignment(Pos.CENTER_LEFT);
    return p;
  }

  private TextField field(String value) {
    TextField f = new TextField(value);
    f.setMaxWidth(Double.MAX_VALUE);
    return f;
  }

  private ComboBox<String> combo(Collection<String> values, String selected) {
    ComboBox<String> c = new ComboBox<>(FXCollections.observableArrayList(values));
    c.setValue(selected == null ? c.getItems().getFirst() : selected);
    c.setMaxWidth(Double.MAX_VALUE);
    return c;
  }

  private VBox named(String title, Node control) {
    return new VBox(5, label(title), control);
  }

  private String date(Object value) {
    if (value == null || value.toString().equals("0")) return "";
    return DATE.format(Instant.ofEpochSecond(Long.parseLong(value.toString())).atZone(ZONE));
  }

  private long parseDate(String value) {
    try {
      return LocalDateTime.parse(value.strip(), DATE).atZone(ZONE).toEpochSecond();
    } catch (Exception e) {
      throw new IllegalArgumentException(
          "Date format: yyyy-MM-dd HH:mm:ss (Hong Kong time); date must exist.");
    }
  }

  /**
   * Recheck the original session before an external request or final export.
   *
   * <pre>
   * Args:
   * - captured: The session that opened the action, not a replacement account's session.
   *
   * Returns:
   * - No value; a stale, expired or revoked session aborts the action.
   * </pre>
   */
  private void requireCurrentSession(MarketplaceService.Session captured) {
    if (!Objects.equals(session, captured))
      throw new IllegalArgumentException(
          "Your session changed. Reopen this action after signing in.");
    service.profile(captured);
  }

  private long cents(String value) {
    try {
      return new BigDecimal(value.strip()).movePointRight(2).longValueExact();
    } catch (Exception e) {
      throw new IllegalArgumentException("Enter a price with at most two decimal places.");
    }
  }

  /** Convert days and hours to the database's whole-second precision. */
  private long lendingSeconds(String days, String hours) {
    try {
      long dayCount = new BigDecimal(days.strip()).longValueExact();
      BigDecimal hourCount = new BigDecimal(hours.strip());
      if (dayCount < 0
          || hourCount.signum() < 0
          || hourCount.compareTo(BigDecimal.valueOf(24)) >= 0) throw new NumberFormatException();
      return BigDecimal.valueOf(dayCount)
          .multiply(BigDecimal.valueOf(86400))
          .add(hourCount.multiply(BigDecimal.valueOf(3600)))
          .setScale(0, RoundingMode.HALF_UP)
          .longValueExact();
    } catch (RuntimeException error) {
      throw new IllegalArgumentException(
          "Enter whole days and hours from 0 up to 24, for example 7 days and 4 hours.");
    }
  }

  /** Display the whole-day part of an existing duration. */
  private String lendingDays(long seconds) {
    return Long.toString(seconds / 86400);
  }

  /**
   * Fractional hours preserve existing sub-hour durations without exposing seconds to the editor.
   */
  private String lendingHours(long seconds) {
    return BigDecimal.valueOf(seconds % 86400)
        .divide(BigDecimal.valueOf(3600), 10, RoundingMode.HALF_UP)
        .stripTrailingZeros()
        .toPlainString();
  }

  private String lendingPeriod(long seconds) {
    return lendingDays(seconds) + " days " + lendingHours(seconds) + " hours";
  }

  /**
   * Convert explicit borrowing-duration units to an exact whole-second value.
   *
   * <pre>
   * Args:
   * - days: A nonnegative whole number of days.
   * - hours: A whole number from 0 through 23.
   * - minutes: A whole number from 0 through 59.
   * - seconds: A whole number from 0 through 59.
   *
   * Returns:
   * - The exact total seconds; invalid units and arithmetic overflow are rejected.
   * </pre>
   */
  private long borrowingSeconds(String days, String hours, String minutes, String seconds) {
    try {
      String[] units = {days, hours, minutes, seconds};
      long[] values = new long[units.length];
      for (int index = 0; index < units.length; index++) {
        if (units[index] == null || !units[index].strip().matches("[0-9]+"))
          throw new NumberFormatException();
        values[index] = Long.parseLong(units[index].strip());
      }
      if (values[1] > 23 || values[2] > 59 || values[3] > 59) throw new NumberFormatException();
      return Math.addExact(
          Math.addExact(Math.multiplyExact(values[0], 86400), Math.multiplyExact(values[1], 3600)),
          Math.addExact(Math.multiplyExact(values[2], 60), values[3]));
    } catch (RuntimeException error) {
      throw new IllegalArgumentException(
          "Enter whole nonnegative duration units: Days, Hours (0–23), Minutes (0–59), Seconds (0–59); the total must fit in seconds.");
    }
  }

  /**
   * Derive an absolute borrowing end from the strict Hong Kong start and duration.
   *
   * <pre>
   * Args:
   * - start: The start in yyyy-MM-dd HH:mm:ss format, interpreted in Hong Kong time.
   * - duration: The nonnegative borrowing duration in seconds.
   *
   * Returns:
   * - The exact end timestamp, rejecting arithmetic or supported-date overflow.
   * </pre>
   */
  private long borrowingEnd(String start, long duration) {
    long startSeconds = parseDate(start);
    try {
      if (duration < 0) throw new ArithmeticException();
      long end = Math.addExact(startSeconds, duration);
      date(end);
      return end;
    } catch (RuntimeException error) {
      throw new IllegalArgumentException("Borrowing end is outside the supported date/time range.");
    }
  }

  /**
   * Validate a duration against a supplied current listing and calculate its absolute terms.
   *
   * <pre>
   * Args:
   * - listing: Listing details refreshed before final confirmation.
   * - start: The proposed start in Hong Kong time.
   * - days, hours, minutes, seconds: The explicit whole-number duration fields.
   *
   * Returns:
   * - Absolute start/end terms within the configured minimum and the seller/platform maximum.
   * </pre>
   */
  private MarketplaceService.Terms borrowingTerms(
      Row listing, String start, String days, String hours, String minutes, String seconds) {
    long duration = borrowingSeconds(days, hours, minutes, seconds);
    long end = borrowingEnd(start, duration);
    if (duration < service.minimumBorrowSeconds() || duration > maximumBorrowSeconds(listing))
      throw new IllegalArgumentException(
          "Borrowing period is outside the allowed range. " + borrowGuidance(listing));
    return new MarketplaceService.Terms(0, parseDate(start), end);
  }

  /**
   * Describe the actual borrowing bounds for the selected listing.
   *
   * <pre>
   * Args:
   * - listing: Current listing details, including the seller's maximum duration.
   *
   * Returns:
   * - The configured buyer minimum and the effective seller/global maximum.
   * </pre>
   */
  private String borrowGuidance(Row listing) {
    long minimum = service.minimumBorrowSeconds();
    return "Minimum borrow time: "
        + minimum
        + " seconds"
        + (minimum == 5 ? " (testing mode)" : "")
        + ". Maximum for this listing: "
        + lendingPeriod(maximumBorrowSeconds(listing))
        + ". The seller's limit applies within the platform maximum of 30 days. "
        + "Five active borrows maximum. Start must still be in the future when accepted. "
        + "Pending requests are automatically rejected when their proposed end is reached.";
  }

  private long maximumBorrowSeconds(Row listing) {
    return Math.min(30L * 86400, listing.number("duration_seconds"));
  }

  private String display(Row r, String col) {
    if (col.equals("admin_level"))
      return !r.is("role", "ADMIN")
          ? ""
          : r.is("admin_level", "SUPER_ADMIN") ? "Super admin" : "Admin";
    if (Set.of("urgent", "is_read", "anonymous", "hidden", "verified").contains(col))
      return r.number(col) == 1 ? "Yes" : "No";
    if (col.equals("category") && r.containsKey("display_message")) return humanLabel(r.text(col));
    if (col.equals("message") && r.containsKey("display_message")) return r.text("display_message");
    if (col.equals("return_confirmed_at") && r.get(col) == null)
      return r.is("type", "BORROWED") && r.is("status", "RETURNED") ? "Awaiting seller" : "";
    if (col.endsWith("_at") || col.equals("last_login")) return date(r.get(col));
    if (col.equals("price_cents"))
      return !r.text("type").isBlank() && !Set.of("SELL", "BOUGHT").contains(r.text("type"))
          ? "—"
          : MarketplaceService.money(r.number(col));
    return r.text(col);
  }

  private String humanLabel(String value) {
    if (value == null || value.isBlank()) return "";
    String text = value.replace('_', ' ').toLowerCase(Locale.ENGLISH);
    return Character.toUpperCase(text.charAt(0)) + text.substring(1);
  }

  /**
   * Compare table rows using their underlying values while retaining readable cell text.
   *
   * <pre>
   * Args:
   * - left, right: The rows being compared by a selected column header.
   * - field: The column's database or presentation field name.
   *
   * Returns:
   * - Numeric or chronological order for typed fields, and text order for other fields.
   *   Missing or inapplicable values appear last in ascending order.
   * </pre>
   */
  private int compareGridRows(Row left, Row right, String field) {
    String first = left == null ? "" : display(left, field);
    String second = right == null ? "" : display(right, field);
    boolean numeric =
        field.equals("id")
            || field.endsWith("_id")
            || field.endsWith("_at")
            || field.endsWith("_cents")
            || field.endsWith("_seconds")
            || field.endsWith("_count")
            || Set.of(
                    "last_login", "revision", "score", "helpful", "listings", "deals", "value",
                    "rating", "views", "popularity", "urgent", "is_read", "anonymous", "hidden",
                    "verified")
                .contains(field)
            || (left != null && left.get(field) instanceof Number)
                && (right != null && right.get(field) instanceof Number);
    if (numeric) {
      BigDecimal a = gridNumber(left, field, first), b = gridNumber(right, field, second);
      if (a == null || b == null) return a == null ? b == null ? 0 : 1 : -1;
      return a.compareTo(b);
    }
    if (first.isBlank() || second.isBlank())
      return first.isBlank() ? second.isBlank() ? 0 : 1 : -1;
    return String.CASE_INSENSITIVE_ORDER.compare(first, second);
  }

  private BigDecimal gridNumber(Row row, String field, String displayed) {
    if (row == null || displayed.isBlank() || displayed.equals("—")) return null;
    try {
      return new BigDecimal(row.text(field));
    } catch (NumberFormatException invalid) {
      return null;
    }
  }

  private String columnTitle(String name) {
    return switch (name) {
      case "price_cents" -> "Price (HK$)";
      case "display_message", "message" -> "Message";
      case "is_read" -> "Read";
      case "start_at" -> "Start";
      case "end_at" -> "End / due";
      case "created_at" -> "Date";
      case "submitted_at" -> "Submitted";
      case "accepted_at" -> "Accepted";
      case "completed_at" -> "Completed";
      case "return_confirmed_at" -> "Seller receipt confirmed";
      default -> humanLabel(name);
    };
  }

  /** Create an English calendar and editor without changing stored Hong Kong timestamps. */
  private DatePicker datePicker(LocalDate value) {
    DatePicker picker = new DatePicker(value);
    picker.setChronology(IsoChronology.INSTANCE);
    picker.setPromptText("dd MMM yyyy");
    DateTimeFormatter format =
        DateTimeFormatter.ofPattern("dd MMM uuuu", Locale.ENGLISH)
            .withResolverStyle(ResolverStyle.STRICT);
    picker.setConverter(
        new StringConverter<>() {
          @Override
          public String toString(LocalDate date) {
            return date == null ? "" : format.format(date);
          }

          @Override
          public LocalDate fromString(String text) {
            return text == null || text.isBlank() ? null : LocalDate.parse(text.strip(), format);
          }
        });
    return picker;
  }

  private void page(String title) {
    selectNavigation(title);
    content = box(heading(title));
    ScrollPane scroll = new ScrollPane(content);
    scroll.setFitToWidth(true);
    shell.setCenter(scroll);
  }

  private void popup(String title, Node body) {
    popup(title, body, false);
  }

  private void popup(String title, Node body, boolean startAtTop) {
    Stage popup = new Stage();
    popup.initOwner(stage);
    popup.setTitle(title);
    ScrollPane scroll = new ScrollPane(body);
    scroll.setFitToWidth(true);
    Scene s = new Scene(scroll, 860, 720);
    s.getStylesheets().add(getClass().getResource("/app.css").toExternalForm());
    popup.setScene(s);
    if (startAtTop) {
      scroll.setFocusTraversable(true);
      scroll.requestFocus();
    }
    popup.show();
    if (startAtTop) scroll.setVvalue(scroll.getVmin());
  }

  private void refreshWhenFocused(Node view, Runnable refresh) {
    Scene scene = view.getScene();
    if (scene == null || scene.getWindow() == null) return;
    Window window = scene.getWindow();
    MarketplaceService.Session openedSession = session;
    ChangeListener<Boolean> listener =
        (property, wasFocused, focused) -> {
          if (focused && Objects.equals(openedSession, session)) run(refresh);
        };
    window.focusedProperty().addListener(listener);
    view.sceneProperty().addListener((property, previous, current) -> {
      if (current == null) window.focusedProperty().removeListener(listener);
    });
  }

  private void login() {
    for (Window window : new ArrayList<>(Window.getWindows())) if (window != stage) window.hide();
    ComboBox<String> role = combo(List.of("BUYER", "SELLER", "ADMIN"), "BUYER");
    TextField username = field("");
    username.setPromptText("Username");
    PasswordField password = new PasswordField();
    password.setPromptText("Password");
    VBox card =
        box(
            heading("HKUST Marketplace"),
            label("Buy, borrow and share within our campus."),
            named("Account type", role),
            named("Username", username),
            named("Password", password));
    card.getStyleClass().add("card");
    card.setMaxWidth(470);
    card.setMaxHeight(Region.USE_PREF_SIZE);
    Button signIn =
        button(
            "Sign in",
            () -> {
              session = service.login(username.getText(), password.getText(), role.getValue());
              me = service.profile(session);
              dashboard();
            });
    signIn.setDefaultButton(true);
    signIn.getStyleClass().add("primary");
    card.getChildren()
        .addAll(
            signIn,
            button("Create buyer / seller account", () -> registration(null)),
            label("All dates and times use Hong Kong time."));
    StackPane root = new StackPane(card);
    root.getStyleClass().add("login");
    scene(root);
  }

  private void strength(PasswordField password, VBox form) {
    Label meter = label("Enter a password to check its strength.");
    password
        .textProperty()
        .addListener(
            (o, a, b) -> {
              try {
                Passwords.validate(b);
                meter.setText("Password meets all strength rules");
                meter.setStyle("-fx-text-fill:#16806a");
              } catch (Exception e) {
                meter.setText("Password does not yet meet all rules shown above.");
                meter.setStyle("-fx-text-fill:#9a4b20");
              }
            });
    form.getChildren().addAll(label(Passwords.RULES), meter);
  }

  /**
   * Display the account form with the optional fields permitted for the selected role.
   *
   * <pre>
   * Args:
   * - done: The reload action for administrator-created accounts, or null for public registration.
   *
   * Returns:
   * - No value; the form saves the account and displays confirmation on success.
   * </pre>
   */
  private void registration(Runnable done) {
    boolean managesAdmins = done != null && me.is("admin_level", "SUPER_ADMIN");
    ComboBox<String> role =
        combo(
            managesAdmins ? List.of("BUYER", "SELLER", "ADMIN") : List.of("BUYER", "SELLER"),
            "BUYER");
    TextField username = field(""),
        name = field(""),
        residence = field(""),
        bio = field(""),
        location = field("");
    PasswordField pass = new PasswordField(), repeat = new PasswordField();
    VBox form =
        box(
            heading(done == null ? "Join the campus marketplace" : "Add account"),
            named("Account type", role),
            named("Username", username),
            named("Full name", name),
            named("Password", pass),
            named("Confirm password", repeat));
    if (done == null) {
      VBox buyerResidence =
          named("Residence hall / off-campus (optional, used for meet-up suggestions)", residence);
      VBox sellerLocation = named("Preferred meet-up locations (optional)", location);
      VBox sellerBio = named("Seller bio (optional)", bio);
      buyerResidence.visibleProperty().bind(role.valueProperty().isEqualTo("BUYER"));
      buyerResidence.managedProperty().bind(buyerResidence.visibleProperty());
      for (VBox row : List.of(sellerLocation, sellerBio)) {
        row.visibleProperty().bind(role.valueProperty().isEqualTo("SELLER"));
        row.managedProperty().bind(row.visibleProperty());
      }
      form.getChildren().addAll(buyerResidence, sellerLocation, sellerBio);
    }
    strength(pass, form);
    form.getChildren()
        .add(
            button(
                "Create account",
                () -> {
                  if (!pass.getText().equals(repeat.getText()))
                    throw new IllegalArgumentException("Passwords do not match.");
                  if (done != null
                      && !confirm(
                          "Create a "
                              + role.getValue()
                              + " account for "
                              + username.getText()
                              + "?")) return;
                  if (done == null)
                    service.register(
                        username.getText(),
                        name.getText(),
                        pass.getText(),
                        repeat.getText(),
                        role.getValue(),
                        residence.getText(),
                        bio.getText(),
                        location.getText());
                  else
                    service.addAccount(
                        session,
                        username.getText(),
                        name.getText(),
                        pass.getText(),
                        role.getValue());
                  info("Account created. You can sign in with the selected account type.");
                  ((Stage) form.getScene().getWindow()).close();
                  if (done != null) done.run();
                }));
    popup("Create account", form);
  }

  /**
   * Build shared navigation with role-specific workspaces backed by the same service.
   *
   * <pre>
   * Args:
   * - None. The authenticated session determines available navigation.
   *
   * Returns:
   * - No value; the application scene is replaced.
   * </pre>
   */
  private void dashboard() {
    navigation.clear();
    shell = new BorderPane();
    VBox nav =
        box(heading("HKUST\nMarketplace"), label(me.text("full_name") + "\n" + me.text("role")));
    nav.getStyleClass().add("sidebar");
    nav.setPrefWidth(235);
    if (me.is("role", "BUYER")) {
      nav.getChildren()
          .addAll(
              navigationButton("Marketplace", () -> browse("all")),
              navigationButton("Recommendations", () -> browse("recommendations")),
              navigationButton("My favourites", () -> browse("favourites")),
              navigationButton("Following feed", () -> browse("following")),
              navigationButton("Category bookmarks", this::bookmarks),
              navigationButton("My deals & requests", () -> deals(false)),
              navigationButton("Deal history & insights", () -> deals(true)));
    }
    if (me.is("role", "SELLER")) {
      nav.getChildren()
          .addAll(
              navigationButton("My listings", () -> browse("mine")),
              button("Create listing", () -> editor(null)),
              navigationButton("Incoming requests", () -> deals(false)),
              navigationButton("Statistics", this::stats),
              navigationButton("Reviews & feedback", () -> reviews(me.number("id"))));
    }
    if (me.is("role", "ADMIN")) {
      nav.getChildren()
          .addAll(
              navigationButton("Review submissions", () -> browse("pending")),
              navigationButton("All listings", () -> browse("all")),
              button("Add listing for seller", () -> editor(null)),
              navigationButton("Manage users", this::users),
              navigationButton("All deals", () -> deals(false)),
              navigationButton("Reports", this::reports),
              navigationButton("Seller ratings", () -> reviews(0)),
              navigationButton("Activity log", this::audit));
    }
    if (!me.is("role", "ADMIN"))
      nav.getChildren().add(navigationButton("Conversations", this::chats));
    badge = label("Notifications  ·  " + service.unread(session) + " unread");
    nav.getChildren()
        .addAll(
            badge,
            navigationButton("Notification board", this::notifications),
            navigationButton("Manage profile", this::profile),
            button(
                "Sign out",
                () -> {
                  service.logout(session);
                  session = null;
                  login();
                }));
    ScrollPane navScroll = new ScrollPane(nav);
    navScroll.setFitToWidth(true);
    navScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
    shell.setLeft(navScroll);
    scene(shell);
    browse(me.is("role", "SELLER") ? "mine" : me.is("role", "ADMIN") ? "pending" : "all");
  }

  private final class Grid {
    final VBox node = new VBox(10);
    final TableView<Row> table = new TableView<>();
    private static final String ALL_SEARCH_COLUMNS = "All displayed columns";
    final TextField search = field("");
    final ComboBox<String> searchColumn = combo(List.of(ALL_SEARCH_COLUMNS), ALL_SEARCH_COLUMNS);
    final Map<String, ComboBox<String>> filters = new LinkedHashMap<>();
    final Map<String, List<String>> filterDefaults = new LinkedHashMap<>();
    final DatePicker from = datePicker(null), to = datePicker(null);
    final Supplier<List<Row>> source;
    final String dateColumn;
    List<Row> all = List.of();

    Grid(Supplier<List<Row>> source, String dateColumn, String... columns) {
      this.source = source;
      this.dateColumn = dateColumn;
      search.setPromptText("Search all displayed fields");
      search.setPrefWidth(250);
      searchColumn.setAccessibleText("Search column");
      searchColumn.setConverter(new StringConverter<>() {
        @Override
        public String toString(String name) {
          return name == null || ALL_SEARCH_COLUMNS.equals(name) ? name : columnTitle(name);
        }

        @Override
        public String fromString(String text) {
          return text;
        }
      });
      FlowPane controls = flow(searchColumn, search, button("Refresh", this::reload));
      if (dateColumn != null) controls.getChildren().addAll(label("From"), from, label("To"), to);
      node.getChildren().addAll(controls, label(MULTI_SELECT_HELP), table);
      node.setMinWidth(0);
      table.setMinWidth(0);
      table.setPrefHeight(400);
      table.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
      table.setColumnResizePolicy(TableView.UNCONSTRAINED_RESIZE_POLICY);
      table.setPlaceholder(label("No matching records."));
      for (String name : columns) {
        if (!me.is("role", "ADMIN")
            && (name.equals("id")
                || name.endsWith("_id")
                || Set.of(
                        "kind",
                        "revision",
                        "token",
                        "operation_key",
                        "before_json",
                        "after_json",
                        "admin_level",
                        "hidden",
                        "anonymous")
                    .contains(name))) continue;
        TableColumn<Row, Row> col = new TableColumn(columnTitle(name));
        col.setUserData(name);
        col.setMinWidth(90);
        col.setCellValueFactory(v -> new SimpleObjectProperty<>(v.getValue()));
        col.setCellFactory(
            column ->
                new TableCell<>() {
                  @Override
                  protected void updateItem(Row row, boolean empty) {
                    super.updateItem(row, empty);
                    setText(empty || row == null ? null : display(row, name));
                  }
                });
        col.setComparator((left, right) -> compareGridRows(left, right, name));
        col.setPrefWidth(
            Set.of("content", "description", "display_message", "message", "context").contains(name)
                ? 300
                : name.endsWith("_at") || name.equals("last_login")
                    ? 175
                    : name.equals("id") ? 65 : 140);
        table.getColumns().add(col);
      }
      table.getColumns().forEach(column -> searchColumn.getItems().add((String) column.getUserData()));
      searchColumn.valueProperty().addListener((o, a, b) -> {
        search.setPromptText(b == null || ALL_SEARCH_COLUMNS.equals(b)
            ? "Search all displayed fields" : "Search " + columnTitle(b));
        apply();
      });
      search.textProperty().addListener((o, a, b) -> apply());
      from.valueProperty().addListener((o, a, b) -> apply());
      to.valueProperty().addListener((o, a, b) -> apply());
      boolean showOverdue = Arrays.asList(columns).contains("overdue");
      table.setRowFactory(
          t ->
              new TableRow<>() {
                @Override
                protected void updateItem(Row row, boolean empty) {
                  super.updateItem(row, empty);
                  boolean filled = !empty && row != null;
                  pseudoClassStateChanged(OVERDUE_ROW, filled && showOverdue && row.is("overdue", "OVERDUE"));
                  pseudoClassStateChanged(URGENT_ROW, filled && row.number("urgent") == 1);
                }
              });
      reload();
    }

    void filter(String name, String... choices) {
      filter(name, List.of(choices));
    }

    /** Add the known choices for a column before including any values from existing records. */
    void filter(String name, Collection<String> choices) {
      filterDefaults.put(name, List.copyOf(choices));
      ComboBox<String> f = combo(List.of("All"), "All");
      f.setPromptText(name);
      filters.put(name, f);
      ((FlowPane) node.getChildren().getFirst()).getChildren().add(named(columnTitle(name), f));
      f.valueProperty().addListener((o, a, b) -> apply());
      options();
    }

    void options() {
      for (var entry : filters.entrySet()) {
        String selected = entry.getValue().getValue();
        TreeSet<String> values = new TreeSet<>(filterDefaults.get(entry.getKey()));
        for (Row r : all)
          if (!display(r, entry.getKey()).isBlank()) values.add(display(r, entry.getKey()));
        List<String> items = new ArrayList<>();
        items.add("All");
        items.addAll(values);
        if (!entry.getValue().getItems().equals(items)) entry.getValue().getItems().setAll(items);
        entry
            .getValue()
            .setValue(entry.getValue().getItems().contains(selected) ? selected : "All");
      }
    }

    void reload() {
      all = source.get();
      options();
      apply();
    }

    void reloadIfChanged() {
      List<Row> refreshed = source.get();
      if (!all.equals(refreshed)) {
        all = refreshed;
        options();
        apply();
      }
    }

    void apply() {
      String term = search.getText().strip().toLowerCase(Locale.ROOT);
      String selectedColumn = searchColumn.getValue();
      boolean allColumns = selectedColumn == null || ALL_SEARCH_COLUMNS.equals(selectedColumn);
      List<Row> filtered =
          all.stream()
              .filter(
                  r ->
                      term.isEmpty()
                          || (allColumns
                              ? table.getColumns().stream().anyMatch(c ->
                                  display(r, (String) c.getUserData()).toLowerCase(Locale.ROOT).contains(term))
                              : display(r, selectedColumn).toLowerCase(Locale.ROOT).contains(term)))
              .filter(
                  r ->
                      filters.entrySet().stream()
                          .allMatch(
                              e ->
                                  e.getValue().getValue() == null
                                      || e.getValue().getValue().equals("All")
                                      || display(r, e.getKey()).equals(e.getValue().getValue())))
              .filter(
                  r ->
                      dateColumn == null
                          || ((from.getValue() == null
                                  || r.number(dateColumn)
                                      >= from.getValue().atStartOfDay(ZONE).toEpochSecond())
                              && (to.getValue() == null
                                  || r.number(dateColumn)
                                      < to.getValue()
                                          .plusDays(1)
                                          .atStartOfDay(ZONE)
                                          .toEpochSecond())))
              .toList();
      List<TableColumn<Row, ?>> sortOrder = new ArrayList<>(table.getSortOrder());
      Map<TableColumn<Row, ?>, TableColumn.SortType> directions = new LinkedHashMap<>();
      sortOrder.forEach(column -> directions.put(column, column.getSortType()));
      table.setItems(FXCollections.observableArrayList(filtered));
      directions.forEach(TableColumn::setSortType);
      table.getSortOrder().setAll(sortOrder);
      table.sort();
    }

    String exportSearch() {
      String text = search.getText().strip();
      String column = searchColumn.getValue();
      return text.isEmpty() || column == null || ALL_SEARCH_COLUMNS.equals(column)
          ? text
          : columnTitle(column) + " = " + text;
    }

    Row selected() {
      Row r = table.getSelectionModel().getSelectedItem();
      if (r == null) throw new IllegalArgumentException("Select a row first.");
      return r;
    }

    List<Row> selectedRows() {
      List<Row> r = new ArrayList<>(table.getSelectionModel().getSelectedItems());
      if (r.isEmpty())
        throw new IllegalArgumentException("Select one or more rows (Ctrl / Shift).");
      return r;
    }

    Row singleSelected() {
      List<Row> selected = table.getSelectionModel().getSelectedItems();
      if (selected.size() != 1) throw new IllegalArgumentException("Select exactly one row.");
      return selected.getFirst();
    }
  }

  private void export(Grid grid, String title, String... formats) {
    export(grid, title, () -> exportPeriod(grid.from.getValue(), grid.to.getValue()), formats);
  }

  /**
   * Describe only actual date bounds rather than nullable date-picker values.
   *
   * <pre>
   * Args:
   * - from: Inclusive lower bound, or null for any earlier date.
   * - to: Inclusive upper bound, or null for any later date.
   *
   * Returns:
   * - A readable English date range for the data being exported.
   * </pre>
   */
  private String exportPeriod(LocalDate from, LocalDate to) {
    DateTimeFormatter format = DateTimeFormatter.ofPattern("dd MMM uuuu", Locale.ENGLISH);
    if (from == null && to == null) return "All dates";
    if (from == null) return "Through " + format.format(to);
    if (to == null) return "From " + format.format(from);
    return format.format(from) + " to " + format.format(to);
  }

  private String exportTitle(
      String title, String search, String period, Map<String, String> filters) {
    List<String> parts = new ArrayList<>(List.of(title));
    if (search != null && !search.isBlank()) parts.add("Search: " + search.strip());
    if (period != null && !period.isBlank()) parts.add(period);
    filters.forEach(
        (name, value) -> {
          if (value != null && !value.isBlank() && !value.equals("All"))
            parts.add(columnTitle(name) + ": " + value);
        });
    return String.join(" | ", parts);
  }

  /**
   * Export the current authorized projection with its actual filter description.
   *
   * <pre>
   * Args:
   * - grid: Visible results and filters, reloaded after destination selection.
   * - title: Human-readable report name.
   * - period: Current date range, including external statistics controls when present.
   * - formats: Available file extensions.
   *
   * Returns:
   * - No value; only displayed fields are written after the final session check.
   * </pre>
   */
  private void export(Grid grid, String title, Supplier<String> period, String... formats) {
    ComboBox<String> format = combo(Arrays.asList(formats), formats[0]);
    Button export =
        button(
            "Export current results",
            () -> {
              MarketplaceService.Session captured = session;
              grid.reload();
              requireCurrentSession(captured);
              FileChooser chooser = new FileChooser();
              chooser.setTitle("Save " + title);
              chooser.setInitialFileName(title.replace(' ', '_') + "." + format.getValue());
              chooser
                  .getExtensionFilters()
                  .add(
                      new FileChooser.ExtensionFilter(
                          format.getValue().toUpperCase(), "*." + format.getValue()));
              File file = chooser.showSaveDialog(stage);
              if (file != null)
                try {
                  requireCurrentSession(captured);
                  grid.reload();
                  List<Row> rows = new ArrayList<>();
                  String[] sourceCols =
                      grid.table.getColumns().stream()
                          .map(c -> (String) c.getUserData())
                          .toArray(String[]::new);
                  String[] cols =
                      Arrays.stream(sourceCols).map(this::columnTitle).toArray(String[]::new);
                  for (Row r : grid.table.getItems()) {
                    Row formatted = new Row();
                    for (String col : sourceCols) formatted.put(columnTitle(col), display(r, col));
                    rows.add(formatted);
                  }
                  Map<String, String> filters = new LinkedHashMap<>();
                  grid.filters.forEach((name, selector) -> filters.put(name, selector.getValue()));
                  requireCurrentSession(captured);
                  Exports.write(
                      file.toPath(),
                      exportTitle(title, grid.exportSearch(), period.get(), filters),
                      rows,
                      cols);
                  info("Saved: " + file);
                } catch (Exception e) {
                  throw new IllegalArgumentException("Export failed: " + e.getMessage(), e);
                }
            });
    grid.node.getChildren().add(flow(format, export));
  }

  private void bulk(List<Row> rows, String description, Consumer<Row> action, Runnable refresh) {
    if (!confirm(
        description
            + "\nSelected: "
            + rows.size()
            + "\nEach item is checked independently; failures are reported.")) return;
    StringBuilder result = new StringBuilder();
    for (Row r : rows)
      try {
        action.accept(r);
        result.append(actionSubject(r)).append(": done\n");
      } catch (Exception e) {
        result.append(actionSubject(r)).append(": skipped — ").append(e.getMessage()).append('\n');
      }
    refresh.run();
    info(result.toString());
  }

  private String actionSubject(Row row) {
    if (me.is("role", "ADMIN")) return "#" + row.number("id");
    if (!row.text("title").isBlank()) return row.text("title");
    if (!row.text("context").isBlank()) return row.text("context");
    return "Selected notification";
  }

  private void browse(String scope) {
    page(
        scope.equals("pending")
            ? "Review submissions"
            : scope.equals("mine")
                ? "My listings"
                : scope.equals("favourites")
                    ? "My favourites"
                    : scope.equals("following")
                        ? "Following feed"
                        : scope.equals("recommendations")
                            ? "Recommended · most requested"
                            : "Campus marketplace");
    if (me.is("role", "BUYER")) {
      browseCards(scope);
      return;
    }
    List<String> listingColumns =
        new ArrayList<>(
            List.of(
                "id",
                "title",
                "seller",
                "seller_username",
                "category",
                "type",
                "status",
                "price_cents",
                "location",
                "submitted_at",
                "reason"));
    if (!me.is("role", "ADMIN")) listingColumns.removeAll(List.of("seller", "seller_username"));
    Grid g =
        new Grid(
            () -> service.listings(session, scope),
            scope.equals("pending") ? "submitted_at" : "created_at",
            listingColumns.toArray(String[]::new));
    if (scope.equals("pending")) g.filter("status", "PENDING");
    else
      g.filter("status", "DRAFT", "PENDING", "LIVE", "REJECTED", "RESERVED", "LENT", "SOLD",
          "GIVEN", "REMOVED");
    g.filter("type", MarketplaceService.LISTING_TYPES);
    g.filter("category", MarketplaceService.CATEGORIES);
    if (me.is("role", "ADMIN")) g.filter("seller", adminSellerChoices("full_name"));
    FlowPane actions =
        flow(
            button("View details", () -> detail(g.selected().number("id"), false)),
            button(
                "Edit selected",
                () -> editor(service.detail(session, g.selected().number("id"), false))),
            button(
                "Delete selected",
                () -> {
                  Optional<String> reason = prompt("Reason for deletion", "Seller deleted listing");
                  reason.ifPresent(
                      v ->
                          bulk(
                              g.selectedRows(),
                              "Soft-delete selected listings? Accepted deals and chats are retained.",
                              r -> service.removeListing(session, r.number("id"), v, true),
                              g::reload));
                }));
    if (me.is("role", "SELLER"))
      actions
          .getChildren()
          .add(
              1,
              button(
                  "View as buyer",
                  () ->
                      showBuyerPreview(
                          service.detail(session, g.selected().number("id"), false),
                          "Saved listing preview. Unpublished listings show their appearance after approval.")));
    if (me.is("role", "ADMIN"))
      actions
          .getChildren()
          .addAll(
              button(
                  "Approve selected",
                  () ->
                      bulk(
                          g.selectedRows(),
                          "Approve the selected reviewed submissions?",
                          r ->
                              service.moderate(
                                  session, r.number("id"), true, "", r.number("revision")),
                          g::reload)),
              button(
                  "Reject selected",
                  () ->
                      prompt("Written rejection reason (applied to each selection)", "")
                          .ifPresent(
                              reason ->
                                  bulk(
                                      g.selectedRows(),
                                      "Reject selected submissions?",
                                      r ->
                                          service.moderate(
                                              session,
                                              r.number("id"),
                                              false,
                                              reason,
                                              r.number("revision")),
                                      g::reload))),
              button(
                  "Take down",
                  () ->
                      prompt("Written takedown reason", "")
                          .ifPresent(
                              reason ->
                                  bulk(
                                      g.selectedRows(),
                                      "Remove selected listings?",
                                      r ->
                                          service.removeListing(
                                              session, r.number("id"), reason, false),
                                      g::reload))),
              button(
                  "Version history",
                  () -> versionHistory(g.selected().number("id"))),
              button(
                  "Bulk change location",
                  () ->
                      prompt(
                              "Location: " + String.join(", ", MarketplaceService.LOCATIONS),
                              "Library")
                          .ifPresent(
                              location ->
                                  bulk(
                                      g.selectedRows(),
                                      "Update meet-up location for selected listings?",
                                      r -> {
                                        Row l = service.detail(session, r.number("id"), false);
                                        var i = MarketplaceService.input(l);
                                        service.saveListing(
                                            session,
                                            l.number("id"),
                                            l.number("seller_id"),
                                            new MarketplaceService.ListingInput(
                                                i.title(),
                                                i.category(),
                                                i.secondary(),
                                                i.type(),
                                                i.condition(),
                                                i.description(),
                                                i.price(),
                                                i.duration(),
                                                location,
                                                i.photos()),
                                            false,
                                            l.number("revision"));
                                      },
                                      g::reload))));
    content.getChildren().addAll(g.node, actions);
  }

  /**
   * Present recorded listing edits with readable actors, summaries and complete field comparisons.
   *
   * <pre>
   * Args:
   * - listingId: The listing selected by an authenticated administrator.
   *
   * Returns:
   * - No value; a history window offers searchable records and a full change-detail window.
   * </pre>
   */
  private void versionHistory(long listingId) {
    Row listing = service.detail(session, listingId, false);
    Map<Long, String> actors = new LinkedHashMap<>();
    for (Row account : service.users(session))
      actors.put(
          account.number("id"),
          account.text("username") + " (" + account.text("full_name") + ")");
    Grid history =
        new Grid(
            () ->
                service.versions(session, listingId).stream()
                    .map(version -> versionPresentation(version, actors))
                    .toList(),
            "created_at",
            "created_at",
            "changed_by",
            "changes");
    history.table.getColumns().get(0).setPrefWidth(185);
    history.table.getColumns().get(1).setPrefWidth(225);
    history.table.getColumns().get(2).setPrefWidth(390);
    popup(
        "Listing versions",
        box(
            heading("Version history: " + listing.text("title")),
            label("Select a record and open its complete before/after changes."),
            history.node,
            button(
                "View selected changes",
                () -> {
                  TextArea details = new TextArea(history.selected().text("change_details"));
                  details.setEditable(false);
                  details.setWrapText(true);
                  details.setPrefRowCount(26);
                  popup("Version changes", box(heading("Recorded listing changes"), details));
                }),
            label(
                "Photo history records photo counts, not old image contents. Replacing photos without changing their count cannot be reconstructed.")));
  }

  /**
   * Convert a stored version into a safe presentation without exposing raw JSON or image contents.
   *
   * <pre>
   * Args:
   * - version: The immutable before/after snapshot and its actor/date metadata.
   * - actors: Account labels resolved from one authorized account-list snapshot.
   *
   * Returns:
   * - A display row containing the timestamp, actor, changed-field summary and complete comparison.
   * </pre>
   */
  private Row versionPresentation(Row version, Map<Long, String> actors) {
    Row result = new Row();
    String recorded;
    try {
      recorded = date(version.get("created_at"));
      result.put("created_at", version.get("created_at"));
    } catch (RuntimeException invalidDate) {
      recorded = "";
      result.put("created_at", null);
    }
    String actor = actors.getOrDefault(version.number("actor_id"), "Unavailable account");
    result.put("changed_by", actor);
    List<String> details =
        new ArrayList<>(
            List.of(
                "Recorded: " + (recorded.isBlank() ? "Not recorded" : recorded + " (Hong Kong time)"),
                "Changed by: " + actor));
    try {
      com.google.gson.JsonObject before = versionSnapshot(version.text("before_json"));
      com.google.gson.JsonObject after = versionSnapshot(version.text("after_json"));
      boolean created = !before.has("id") && !before.has("title") && !before.has("status");
      List<String> changed = new ArrayList<>();
      for (String field :
          List.of(
              "title",
              "category",
              "secondary_category",
              "type",
              "item_condition",
              "description",
              "price_cents",
              "duration_seconds",
              "location",
              "photos",
              "status",
              "reason",
              "submitted_at",
              "posted_at")) {
        String oldValue = versionFieldValue(before, field);
        String newValue = versionFieldValue(after, field);
        if (oldValue.equals(newValue)) continue;
        if (created && oldValue.equals("Not recorded") && newValue.equals("Not applicable"))
          continue;
        String title = versionFieldTitle(field);
        changed.add(title);
        details.add(title + "\nBefore:\n" + oldValue + "\nAfter:\n" + newValue);
      }
      String summary =
          created
              ? "Created listing"
              : changed.isEmpty() ? "No recorded field changes" : String.join(", ", changed);
      result.put("changes", summary);
      details.add(2, summary);
      if (changed.isEmpty()) details.add("No differences in the recorded listing fields.");
    } catch (RuntimeException invalidSnapshot) {
      result.put("changes", "Legacy snapshot unavailable");
      details.add(
          "The stored listing snapshot cannot be read. Raw snapshot contents are not displayed.");
    }
    details.add("Photo snapshots retain counts only; original image contents are not available here.");
    result.put("change_details", String.join("\n\n", details));
    return result;
  }

  private com.google.gson.JsonObject versionSnapshot(String snapshot) {
    com.google.gson.JsonElement value = com.google.gson.JsonParser.parseString(snapshot);
    if (!value.isJsonObject()) throw new IllegalArgumentException("Invalid listing snapshot.");
    return value.getAsJsonObject();
  }

  private String versionFieldTitle(String field) {
    return switch (field) {
      case "price_cents" -> "Price";
      case "duration_seconds" -> "Maximum lending duration";
      case "item_condition" -> "Condition";
      case "location" -> "Meet-up location";
      case "photos" -> "Photos";
      case "reason" -> "Moderation reason";
      case "posted_at" -> "Posted";
      default -> columnTitle(field);
    };
  }

  private String versionFieldValue(com.google.gson.JsonObject snapshot, String field) {
    com.google.gson.JsonElement value = snapshot.get(field);
    if (value == null || value.isJsonNull()) return "Not recorded";
    try {
      if (field.equals("photos")) return versionPhotoCount(value);
      if (field.equals("price_cents"))
        return snapshot.has("type") && !snapshot.get("type").getAsString().equals("SELL")
            ? "Not applicable"
            : "HK$" + MarketplaceService.money(new BigDecimal(value.getAsString()).longValueExact());
      if (field.equals("duration_seconds")) {
        if (snapshot.has("type") && !snapshot.get("type").getAsString().equals("LEND"))
          return "Not applicable";
        long seconds = new BigDecimal(value.getAsString()).longValueExact();
        if (seconds < 0) return "Unavailable value";
        String duration =
            versionQuantity(seconds / 86400, "day")
                + " "
                + versionQuantity(seconds % 86400 / 3600, "hour");
        if (seconds % 3600 != 0)
          duration +=
              " "
                  + versionQuantity(seconds % 3600 / 60, "minute")
                  + " "
                  + versionQuantity(seconds % 60, "second");
        return duration;
      }
      if (field.endsWith("_at")) {
        String timestamp = date(new BigDecimal(value.getAsString()).longValueExact());
        return timestamp.isBlank() ? "Not recorded" : timestamp + " (Hong Kong time)";
      }
      String text = value.getAsString();
      if (text.isBlank()) return "(blank)";
      return Set.of("type", "status", "item_condition").contains(field) ? humanLabel(text) : text;
    } catch (RuntimeException invalidValue) {
      return "Unavailable value";
    }
  }

  private String versionPhotoCount(com.google.gson.JsonElement photos) {
    if (photos.isJsonArray()) return versionQuantity(photos.getAsJsonArray().size(), "photo");
    if (!photos.isJsonPrimitive() || !photos.getAsJsonPrimitive().isString())
      return "Photo information unavailable";
    String stored = photos.getAsString();
    if (stored.matches("\\[[0-9]+ photos?\\]"))
      return versionQuantity(Long.parseLong(stored.substring(1, stored.indexOf(' '))), "photo");
    try {
      com.google.gson.JsonElement array = com.google.gson.JsonParser.parseString(stored);
      if (array.isJsonArray()) return versionQuantity(array.getAsJsonArray().size(), "photo");
    } catch (RuntimeException invalidPhotos) {
      // Legacy contents are deliberately omitted from the display.
    }
    return "Photo information unavailable";
  }

  private String versionQuantity(long count, String unit) {
    return count + " " + unit + (count == 1 ? "" : "s");
  }

  private ImageView image(String encoded, double width, double height) {
    ImageView v =
        new ImageView(new Image(new ByteArrayInputStream(Base64.getDecoder().decode(encoded))));
    v.setFitWidth(width);
    v.setFitHeight(height);
    v.setPreserveRatio(true);
    return v;
  }

  private VBox listingCard(Row l, boolean actions) {
    VBox card = box();
    card.getStyleClass().add("card");
    card.setPrefWidth(292);
    card.setMaxWidth(292);
    List<String> photos = MarketplaceService.photos(l);
    if (!photos.isEmpty()) card.getChildren().add(image(photos.getFirst(), 250, 150));
    else {
      Label placeholder = label("HKUST  /  " + l.text("category"));
      placeholder.getStyleClass().add("photo-placeholder");
      placeholder.setPrefSize(250, 100);
      card.getChildren().add(placeholder);
    }
    card.getChildren()
        .addAll(
            heading(l.text("title")),
            label(
                l.text("type")
                    + "  ·  "
                    + (l.is("type", "SELL")
                        ? "HK$" + MarketplaceService.money(l.number("price_cents"))
                        : l.is("type", "LEND") ? "Borrow" : "Free")),
            label(
                l.text("seller")
                    + "  "
                    + (l.text("rating").equals("0") || l.text("rating").equals("0.0")
                        ? "No ratings"
                        : "★ " + l.text("rating"))
                    + (l.number("verified") == 1 ? "  · HKUST Verified" : "")),
            label(l.text("category") + " · " + l.text("item_condition")),
            label(l.text("location") + "\nPosted " + postedTimeLabel(l)),
            label(l.text("status")));
    if (!l.is("status", "LIVE")) card.getStyleClass().add("unavailable");
    if (actions)
      card.getChildren()
          .add(
              flow(
                  button("Open details", () -> detail(l.number("id"), true)),
                  button("Quick preview", () -> quickPreview(l.number("id")))));
    return card;
  }

  private void browseCards(String scope) {
    TextField search = field(""), min = field(""), max = field("");
    ComboBox<String> searchBy = combo(List.of("Title or seller", "Title", "Seller"), null);
    searchBy.setAccessibleText("Listing search field");
    search.promptTextProperty().bind(searchBy.valueProperty());
    min.setPromptText("Min HK$");
    max.setPromptText("Max HK$");
    min.setPrefWidth(100);
    max.setPrefWidth(100);
    List<String> cats = new ArrayList<>(List.of("All categories"));
    cats.addAll(MarketplaceService.CATEGORIES);
    List<String> types = new ArrayList<>(List.of("All types"));
    types.addAll(MarketplaceService.LISTING_TYPES);
    ComboBox<String> category = combo(cats, null), type = combo(types, null);
    List<String> conds = new ArrayList<>(List.of("All conditions"));
    conds.addAll(MarketplaceService.CONDITIONS);
    ComboBox<String> condition = combo(conds, null);
    List<String> locs = new ArrayList<>(List.of("All locations"));
    locs.addAll(MarketplaceService.LOCATIONS);
    ComboBox<String> location = combo(locs, null);
    FlowPane cards = new FlowPane(18, 18);
    Runnable refresh =
        () -> {
          MarketplaceService.ListingSearchField field =
              switch (searchBy.getValue()) {
                case "Title" -> MarketplaceService.ListingSearchField.TITLE;
                case "Seller" -> MarketplaceService.ListingSearchField.SELLER;
                default -> MarketplaceService.ListingSearchField.TITLE_OR_SELLER;
              };
          MarketplaceService.BrowseFilters filters =
              new MarketplaceService.BrowseFilters(
                  field,
                  search.getText(),
                  selectedFilter(category),
                  selectedFilter(type),
                  selectedFilter(condition),
                  selectedFilter(location),
                  min.getText().isBlank() ? null : cents(min.getText()),
                  max.getText().isBlank() ? null : cents(max.getText()));
          List<Row> matching = service.browseListings(session, scope, filters);
          cards.getChildren().clear();
          for (Row r : matching) cards.getChildren().add(listingCard(r, true));
          if (matching.isEmpty())
            cards.getChildren().add(label("No matching listings. Try changing the search or filters."));
        };
    search.setOnAction(event -> run(refresh));
    content
        .getChildren()
        .addAll(
            flow(
                searchBy,
                search,
                category,
                type,
                condition,
                location,
                min,
                max,
                button("Search / refresh", refresh)),
            label("The price range applies to sale listings only."),
            cards);
    refresh.run();
  }

  private String selectedFilter(ComboBox<String> options) {
    return options.getSelectionModel().getSelectedIndex() > 0 ? options.getValue() : null;
  }

  /**
   * Open the saved listing with controls and lifecycle information appropriate to the viewer.
   *
   * <pre>
   * Args:
   * - id: An existing listing accessible to the current session.
   * - opened: Whether this is a buyer detail visit that contributes to its view count.
   *
   * Returns:
   * - No value; buyers see their actions, while sellers and admins inspect stored details.
   * </pre>
   */
  private void detail(long id, boolean opened) {
    Row l = service.detail(session, id, opened);
    VBox view = buyerListingBody(l, true);
    if (!me.is("role", "BUYER")) {
      String moderation = l.text("reason");
      if (!moderation.isBlank()) view.getChildren().add(label("Moderation reason: " + moderation));
      view.getChildren().add(label(listingRecordMetadata(l, me.is("role", "ADMIN"))));
    }
    if (me.is("role", "BUYER")) {
      Button action =
          button(
              l.is("type", "SELL")
                  ? "Make offer"
                  : l.is("type", "LEND") ? "Borrow request" : "Claim giveaway",
              () -> proposal(l, null));
      action.setDisable(
          !l.is("status", "LIVE")
              || l.get("deleted_at") != null
              || !l.is("seller_status", "ACTIVE"));
      CheckBox favourite = new CheckBox("Favourite");
      favourite.setSelected(service.saved(session, "favourite", "" + id));
      favourite.setOnAction(
          e ->
              run(
                  () ->
                      service.saveAssociation(
                          session, "favourite", "" + id, favourite.isSelected())));
      CheckBox follow = new CheckBox("Follow seller");
      follow.setSelected(service.saved(session, "follow", l.text("seller_id")));
      follow.setOnAction(
          e ->
              run(
                  () ->
                      service.saveAssociation(
                          session, "follow", l.text("seller_id"), follow.isSelected())));
      Button report =
          button(
              "Report listing",
              () ->
                  prompt("Report reason", "")
                      .ifPresent(
                          reason -> {
                            if (confirm("Report this listing: " + reason)) {
                              service.report(session, id, false, reason);
                              info("Report submitted.");
                            }
                          }));
      report.setDisable(
          l.get("deleted_at") != null
              || !l.is("seller_status", "ACTIVE")
              || !List.of("LIVE", "RESERVED", "SOLD", "LENT", "GIVEN").contains(l.text("status")));
      if (report.isDisabled())
        view.getChildren()
            .add(label("This listing is retained for history and cannot receive new reports."));
      view.getChildren()
          .add(
              flow(
                  action,
                  button(
                      "Chat",
                      () ->
                          chat(
                              service.openChat(session, id, me.number("id")), id, me.number("id"))),
                  favourite,
                  follow,
                  report));
    }
    popup("Listing details", view, true);
  }

  /**
   * Show listing photos and public information from a browse card without opening full details.
   *
   * <pre>
   * Args:
   * - id: The listing selected from the browse grid.
   *
   * Returns:
   * - No value; shows a read-only preview without recording a detail view.
   * </pre>
   */
  private void quickPreview(long id) {
    Row listing = service.detail(session, id, false);
    popup("Quick preview", buyerListingBody(listing, false), true);
  }

  /**
   * Render the shared buyer-facing content for real details and read-only previews.
   *
   * <pre>
   * Args:
   * - listing: Authorized stored details or the current unsaved editor projection.
   * - showSellerReviews: Whether this view can open the seller reputation page.
   *
   * Returns:
   * - A view containing all photos, public details and the optional seller review link.
   * </pre>
   */
  private VBox buyerListingBody(Row listing, boolean showSellerReviews) {
    VBox view = box(listingCard(listing, false));
    if (!listing.text("description").isBlank())
      view.getChildren().add(label(listing.text("description")));
    String details = publicListingExtraDetails(listing);
    if (!details.isBlank()) view.getChildren().add(label(details));
    FlowPane photos = new FlowPane(12, 12);
    for (String photo : MarketplaceService.photos(listing).stream().skip(1).toList())
      photos.getChildren().add(image(photo, 330, 220));
    if (!photos.getChildren().isEmpty()) view.getChildren().add(photos);
    if (showSellerReviews && listing.number("seller_id") > 0)
      view.getChildren()
          .add(button("Seller reviews", () -> sellerReviewsPopup(listing.number("seller_id"))));
    return view;
  }

  private String publicListingExtraDetails(Row listing) {
    Row publicDetails = new Row();
    publicDetails.putAll(listing);
    publicDetails.remove("reason");
    return listingExtraDetails(publicDetails);
  }

  /**
   * Show the same buyer-facing layout for saved listings and unsaved editor values.
   *
   * <pre>
   * Args:
   * - listing: The authorized saved record or the editor's in-memory values.
   * - context: A short explanation identifying whether saved data or unsaved edits are shown.
   *
   * Returns:
   * - No value; a separate read-only preview opens without publishing or editing a listing.
   * </pre>
   */
  private void showBuyerPreview(Row listing, String context) {
    VBox view = buyerListingBody(buyerPreviewData(listing), true);
    view.getChildren().addFirst(label(context));
    popup("Buyer preview", view, true);
  }

  private Row buyerPreviewData(Row listing) {
    Row preview = new Row();
    preview.putAll(listing);
    preview.remove("reason");
    if (List.of("DRAFT", "PENDING", "REJECTED").contains(preview.text("status")))
      preview.put("status", "LIVE");
    return preview;
  }

  private String postedTimeLabel(Row listing) {
    if (listing.get("posted_at") == null || listing.text("posted_at").isBlank()
        || listing.number("posted_at") == 0)
      return "YYYY-MM-DD HH:mm:ss (after approval)";
    return date(listing.get("posted_at"));
  }

  /**
   * Describe the persisted record's lifecycle separately from its hypothetical buyer appearance.
   *
   * <pre>
   * Args:
   * - listing: The current stored record returned by the authorized detail service.
   * - administrator: Whether administrator-only reference fields may be included.
   *
   * Returns:
   * - Readable timestamps, photo count and administrator references without account credentials.
   * </pre>
   */
  private String listingRecordMetadata(Row listing, boolean administrator) {
    List<String> lines = new ArrayList<>();
    if (administrator) {
      lines.add("Listing reference: #" + listing.number("id"));
      if (!listing.text("seller_username").isBlank())
        lines.add("Seller username: " + listing.text("seller_username"));
      if (!listing.text("seller_status").isBlank())
        lines.add("Seller account status: " + listing.text("seller_status"));
      lines.add("Revision: " + listing.number("revision"));
    }
    Map<String, String> dateNames =
        Map.of("created_at", "Created", "submitted_at", "Submitted", "updated_at", "Last updated");
    for (String field : List.of("created_at", "submitted_at", "updated_at")) {
      String value = date(listing.get(field));
      lines.add(
          dateNames.get(field)
              + ": "
              + (value.isBlank() ? "Not recorded" : value + " (Hong Kong time)"));
    }
    lines.add(
        "Published: "
            + (listing.get("posted_at") == null || listing.number("posted_at") == 0
                ? "Not yet published"
                : date(listing.get("posted_at")) + " (Hong Kong time)"));
    if (listing.get("deleted_at") != null)
      lines.add("Deleted: " + date(listing.get("deleted_at")) + " (Hong Kong time)");
    lines.add("Photos: " + MarketplaceService.photos(listing).size());
    return String.join("\n", lines);
  }

  /**
   * Display public seller reviews without navigating away from an open listing or editor.
   *
   * <pre>
   * Args:
   * - seller: The seller whose public reviews should be displayed.
   *
   * Returns:
   * - No value; a separate window shows full reviews and seller replies.
   * </pre>
   */
  private void sellerReviewsPopup(long seller) {
    MarketplaceService.Session viewer = session;
    boolean buyer = me.is("role", "BUYER");
    ComboBox<String> sort = reviewSortOptions();
    Label average = label("");
    VBox entries = box();
    Runnable refresh =
        new Runnable() {
          private List<Row> displayed;

          @Override
          public void run() {
            List<Row> latest = service.reviews(viewer, seller, MOST_HELPFUL.equals(sort.getValue()))
                .stream().filter(review -> review.number("hidden") == 0).toList();
            if (latest.equals(displayed)) return;
            displayed = latest;
            OptionalDouble score = latest.stream().mapToLong(review -> review.number("score")).average();
            average.setText(score.isPresent()
                ? String.format(Locale.ROOT, "Average rating: %.2f / 5", score.getAsDouble())
                : "No ratings yet");
            entries.getChildren().clear();
            for (Row review : latest) {
              VBox card = box(label(publicReviewText(review)));
              card.getStyleClass().add("card");
              if (buyer) {
                boolean voted = review.number("voted_helpful") == 1;
                Button vote = button(voted ? "Marked helpful" : "Mark helpful", () -> {
                  requireCurrentSession(viewer);
                  service.helpful(viewer, review.number("id"));
                  run();
                });
                boolean own = review.number("own_review") == 1;
                vote.setDisable(voted || own);
                if (own) vote.setAccessibleHelp("You cannot vote for your own review.");
                card.getChildren().add(vote);
              }
              entries.getChildren().add(card);
            }
            if (latest.isEmpty()) entries.getChildren().add(label("No public reviews yet."));
          }
        };
    sort.setOnAction(event -> run(refresh));
    refresh.run();
    popup("Seller reviews", box(heading("Seller reviews"), average,
        flow(named("Sort reviews by", sort), button("Refresh reviews", refresh)), entries), true);
    refreshWhenFocused(entries, refresh);
  }

  private ComboBox<String> reviewSortOptions() {
    ComboBox<String> sort = combo(List.of(MOST_RECENT, MOST_HELPFUL), MOST_RECENT);
    sort.setAccessibleText("Sort reviews by");
    return sort;
  }

  /**
   * Format a public review with anonymous buyer identity preserved for every viewing role.
   *
   * <pre>
   * Args:
   * - review: An authorized review projection; private identifiers are never displayed.
   *
   * Returns:
   * - The rating, public buyer name, date, complete text, reply and helpful count.
   * </pre>
   */
  private String publicReviewText(Row review) {
    List<String> lines = new ArrayList<>();
    lines.add(
        review.number("score")
            + " stars · "
            + (review.number("anonymous") == 1 ? "Anonymous" : review.text("buyer")));
    lines.add("Reviewed: " + date(review.get("created_at")) + " (Hong Kong time)");
    lines.add(review.text("comment"));
    if (!review.text("reply").isBlank()) lines.add("Seller reply:\n" + review.text("reply"));
    lines.add("Helpful: " + review.number("helpful"));
    return String.join("\n\n", lines);
  }

  /**
   * Describe optional listing fields without empty labels or inapplicable loan limits.
   *
   * <pre>
   * Args:
   * - listing: Current details or an unsaved buyer-preview projection.
   *
   * Returns:
   * - Relevant secondary category, lending limit, views and seller/moderation notes.
   * </pre>
   */
  private String listingExtraDetails(Row listing) {
    List<String> details = new ArrayList<>();
    if (!listing.text("secondary_category").isBlank())
      details.add("Secondary category: " + listing.text("secondary_category"));
    if (listing.is("type", "LEND"))
      details.add("Maximum loan: " + lendingPeriod(listing.number("duration_seconds")));
    if (listing.containsKey("view_count")) details.add("Views: " + listing.number("view_count"));
    if (!listing.text("bio").isBlank()) details.add("Seller bio: " + listing.text("bio"));
    if (!listing.text("reason").isBlank())
      details.add("Moderation reason: " + listing.text("reason"));
    return String.join("\n", details);
  }

  /**
   * Review a proposal or counter using a start time and an explicit borrowing duration.
   *
   * <pre>
   * Args:
   * - listingSnapshot: The selected listing, refreshed before opening and confirming.
   * - request: The latest request being countered, or null for a new buyer proposal.
   *
   * Returns:
   * - No value; a read-only end preview is recalculated and validated before submission.
   * </pre>
   */
  private void proposal(Row listingSnapshot, Row request) {
    Row listing = service.detail(session, listingSnapshot.number("id"), false);
    Row reviewedRequest =
        request == null
            ? null
            : service.requests(session).stream()
                .filter(row -> row.number("id") == request.number("id"))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Request is no longer available."));
    boolean counter = reviewedRequest != null;
    if (counter && !List.of("PENDING", "COUNTERED").contains(reviewedRequest.text("status")))
      throw new IllegalArgumentException("This request is no longer open; refresh your requests.");
    TextField price =
        field(
            MarketplaceService.money(
                counter ? reviewedRequest.number("price_cents") : listing.number("price_cents")));
    long start = Instant.now().getEpochSecond() + 120;
    long initialDuration =
        counter
            ? Math.subtractExact(
                reviewedRequest.number("end_at"), reviewedRequest.number("start_at"))
            : Math.min(maximumBorrowSeconds(listing), Math.max(30, service.minimumBorrowSeconds()));
    TextField from = field(date(counter ? reviewedRequest.get("start_at") : start)),
        days = field(Long.toString(initialDuration / 86400)),
        hours = field(Long.toString(initialDuration % 86400 / 3600)),
        minutes = field(Long.toString(initialDuration % 3600 / 60)),
        seconds = field(Long.toString(initialDuration % 60)),
        to = field("");
    from.setId("borrow-start");
    days.setId("borrow-days");
    hours.setId("borrow-hours");
    minutes.setId("borrow-minutes");
    seconds.setId("borrow-seconds");
    to.setId("borrow-end");
    to.setEditable(false);
    for (TextField unit : List.of(days, hours, minutes, seconds)) unit.setPrefColumnCount(5);
    VBox form =
        box(
            heading(counter ? "Counter proposal" : "Review your request"),
            label(
                listing.text("title")
                    + " · "
                    + listing.text("type")
                    + "\nMeet-up: "
                    + listing.text("location")));
    if (listing.is("type", "SELL")) form.getChildren().add(named("Offer (HK$)", price));
    if (listing.is("type", "LEND")) {
      Label latestEnd = label("");
      latestEnd.setId("borrow-latest-end");
      Label preview = label("");
      preview.setId("borrow-preview");
      Runnable updatePreview =
          () -> {
            try {
              latestEnd.setText(
                  "Latest end for this start: "
                      + date(
                          Math.addExact(parseDate(from.getText()), maximumBorrowSeconds(listing))));
            } catch (RuntimeException error) {
              latestEnd.setText("Enter a valid start to see its latest allowed end.");
            }
            try {
              var proposed =
                  borrowingTerms(
                      listing,
                      from.getText(),
                      days.getText(),
                      hours.getText(),
                      minutes.getText(),
                      seconds.getText());
              to.setText(date(proposed.end()));
              preview.setText(
                  "Borrowing duration: " + (proposed.end() - proposed.start()) + " seconds.");
            } catch (RuntimeException error) {
              to.clear();
              preview.setText(error.getMessage());
            }
          };
      for (TextField input : List.of(from, days, hours, minutes, seconds))
        input.textProperty().addListener((observable, previous, current) -> updatePreview.run());
      updatePreview.run();
      form.getChildren()
          .addAll(
              named("Start (Hong Kong time)", from),
              named(
                  "Borrowing duration",
                  flow(
                      named("Days", days),
                      named("Hours", hours),
                      named("Minutes", minutes),
                      named("Seconds", seconds))),
              named("End (Hong Kong time, calculated)", to),
              preview,
              label(borrowGuidance(listing)),
              latestEnd);
    }
    String key = UUID.randomUUID().toString();
    form.getChildren()
        .add(
            button(
                "Confirm proposal",
                () -> {
                  var terms =
                      listing.is("type", "LEND")
                          ? borrowingTerms(
                              service.detail(session, listing.number("id"), false),
                              from.getText(),
                              days.getText(),
                              hours.getText(),
                              minutes.getText(),
                              seconds.getText())
                          : new MarketplaceService.Terms(
                              listing.is("type", "SELL") ? cents(price.getText()) : 0, 0, 0);
                  String details =
                      listing.text("title")
                          + "\nMeet-up: "
                          + listing.text("location")
                          + "\n"
                          + (listing.is("type", "SELL")
                              ? "HK$" + price.getText()
                              : listing.is("type", "LEND")
                                  ? date(terms.start()) + " to " + date(terms.end())
                                  : "Free giveaway; reserves immediately, seller confirms next.");
                  if (confirm(details)) {
                    if (counter)
                      service.counter(
                          session,
                          reviewedRequest.number("id"),
                          terms,
                          reviewedRequest.number("revision"));
                    else service.propose(session, listing.number("id"), terms, key);
                    info("Proposal saved. See My deals / Incoming requests.");
                    ((Stage) form.getScene().getWindow()).close();
                  }
                }));
    popup("Proposal", form);
  }

  private void bookmarks() {
    page("Preferred categories");
    for (String category : MarketplaceService.CATEGORIES) {
      CheckBox box = new CheckBox(category);
      box.setSelected(service.saved(session, "bookmark", category));
      box.setOnAction(
          e -> run(() -> service.saveAssociation(session, "bookmark", category, box.isSelected())));
      content.getChildren().add(box);
    }
    content.getChildren().add(button("Browse bookmarked categories", () -> browse("bookmarks")));
  }

  /**
   * Edit a listing with persistent debounced drafts and explicit submission confirmation.
   *
   * <pre>
   * Args:
   * - existing: Existing owned/admin-visible listing, or null for a new draft.
   *
   * Returns:
   * - No value; successful saves update the editor's optimistic revision.
   * </pre>
   */
  private void editor(Row existing) {
    Row initial = existing == null ? new Row() : existing;
    long[] identity = {initial.number("id"), initial.number("revision")};
    boolean[] draft = {existing == null || initial.is("status", "DRAFT")};
    ComboBox<String> type =
        combo(
            List.of("SELL", "LEND", "GIVEAWAY"), existing == null ? "SELL" : initial.text("type"));
    type.setDisable(existing != null && !initial.is("status", "DRAFT"));
    TextField title = field(initial.text("title")),
        price =
            field(existing == null ? "0" : MarketplaceService.money(initial.number("price_cents"))),
        durationDays =
            field(existing == null ? "30" : lendingDays(initial.number("duration_seconds"))),
        durationHours =
            field(existing == null ? "0" : lendingHours(initial.number("duration_seconds")));
    ComboBox<String>
        category =
            combo(
                MarketplaceService.CATEGORIES, existing == null ? null : initial.text("category")),
        condition =
            combo(
                MarketplaceService.CONDITIONS,
                existing == null ? "USED" : initial.text("item_condition")),
        location =
            combo(
                MarketplaceService.LOCATIONS,
                existing == null ? "Library" : initial.text("location"));
    List<String> secondaryValues = new ArrayList<>(List.of(""));
    secondaryValues.addAll(MarketplaceService.CATEGORIES);
    ComboBox<String> secondary = combo(secondaryValues, initial.text("secondary_category"));
    TextArea description = new TextArea(initial.text("description"));
    description.setWrapText(true);
    description.setPrefRowCount(5);
    boolean adminEditor = me.is("role", "ADMIN");
    Map<String, Long> sellerIds = new LinkedHashMap<>();
    if (adminEditor) {
      for (Row candidate : service.users(session)) {
        boolean current = existing != null && candidate.number("id") == initial.number("seller_id");
        if (candidate.is("role", "SELLER") && (candidate.is("status", "ACTIVE") || current)) {
          String label =
              candidate.number("id")
                  + " · "
                  + candidate.text("username")
                  + " ("
                  + candidate.text("full_name")
                  + ")"
                  + (candidate.is("status", "ACTIVE") ? "" : " [inactive]");
          sellerIds.put(label, candidate.number("id"));
        }
      }
    }
    ComboBox<String> seller = new ComboBox<>(FXCollections.observableArrayList(sellerIds.keySet()));
    seller.setMaxWidth(Double.MAX_VALUE);
    seller.setDisable(existing != null);
    if (adminEditor && existing == null && !sellerIds.isEmpty())
      seller.getSelectionModel().selectFirst();
    if (adminEditor && existing != null)
      for (var entry : sellerIds.entrySet())
        if (entry.getValue() == initial.number("seller_id")) seller.setValue(entry.getKey());
    Supplier<Long> chosenSeller =
        () -> {
          if (!adminEditor) return me.number("id");
          String key = seller.getValue();
          if (key == null || !sellerIds.containsKey(key))
            throw new IllegalArgumentException("Select an active seller.");
          return sellerIds.get(key);
        };
    List<String> photos =
        new ArrayList<>(existing == null ? List.of() : MarketplaceService.photos(initial));
    List<String> photoNames = new ArrayList<>(Collections.nCopies(photos.size(), ""));
    ListView<String> photoList = new ListView<>();
    photoList.setPrefHeight(110);
    Runnable refreshPhotos =
        () -> {
          photoList.getItems().clear();
          for (int i = 0; i < photos.size(); i++) {
            String name = photoNames.get(i);
            photoList
                .getItems()
                .add((name.isBlank() ? "Photo " + (i + 1) : name) + (i == 0 ? " · Cover" : ""));
          }
        };
    refreshPhotos.run();
    Label saved =
        label("Drafts auto-save 1 second after a change. Pending/live edits require Save.");
    VBox form =
        box(
            heading(existing == null ? "Create listing" : "Edit listing: " + initial.text("title")),
            named("1 · Listing type", type));
    if (adminEditor)
      form.getChildren()
          .addAll(
              named("Seller (active)", seller),
              label("Administrator submissions use the ordinary pending review queue."));
    if (adminEditor && sellerIds.isEmpty())
      form.getChildren().add(label("No active seller. Create or reactivate a seller first."));
    VBox priceField = named("Price (HK$)", price),
        durationField =
            named(
                "Maximum lending duration",
                flow(
                    named("Days", durationDays),
                    named("Hours (0–23; decimals allowed)", durationHours)));
    durationField
        .getChildren()
        .add(
            label(
                "Maximum lending period: at least "
                    + service.minimumLendingSeconds()
                    + " seconds, up to 30 days. Enter days and hours above."));
    Runnable typeFields =
        () -> {
          priceField.setVisible(type.getValue().equals("SELL"));
          priceField.setManaged(priceField.isVisible());
          durationField.setVisible(type.getValue().equals("LEND"));
          durationField.setManaged(durationField.isVisible());
        };
    typeFields.run();
    form.getChildren()
        .addAll(
            named("Item name", title),
            flow(
                named("Category", category),
                named("Second category", secondary),
                named("Condition", condition)),
            named("Description", description),
            priceField,
            durationField,
            named("Meet-up location", location),
            label("Photos · 1–6 required for submission · JPG/PNG · up to 5 MiB each"),
            photoList);
    Supplier<MarketplaceService.ListingInput> input =
        () ->
            new MarketplaceService.ListingInput(
                title.getText(),
                category.getValue(),
                secondary.getValue(),
                type.getValue(),
                condition.getValue(),
                description.getText(),
                type.getValue().equals("SELL")
                    ? cents(price.getText().isBlank() ? "0" : price.getText())
                    : 0,
                type.getValue().equals("LEND")
                    ? lendingSeconds(
                        durationDays.getText().isBlank() ? "0" : durationDays.getText(),
                        durationHours.getText().isBlank() ? "0" : durationHours.getText())
                    : 0,
                location.getValue(),
                List.copyOf(photos));
    Runnable save =
        () -> {
          if (!draft[0]) return;
          if (identity[0] == 0
              && title.getText().isBlank()
              && description.getText().isBlank()
              && photos.isEmpty()) {
            saved.setText("Nothing to save yet.");
            return;
          }
          identity[0] =
              service.saveListing(
                  session, identity[0], chosenSeller.get(), input.get(), false, identity[1]);
          Row row = service.detail(session, identity[0], false);
          identity[1] = row.number("revision");
          saved.setText("Draft saved at " + LocalTime.now(ZONE).withNano(0));
        };
    PauseTransition debounce = new PauseTransition(Duration.seconds(1));
    debounce.setOnFinished(
        e -> {
          try {
            save.run();
          } catch (Exception ex) {
            saved.setText("Draft not saved: " + ex.getMessage());
          }
        });
    Runnable changed =
        () -> {
          if (draft[0]) debounce.playFromStart();
        };
    for (TextInputControl f : List.of(title, price, durationDays, durationHours, description))
      f.textProperty().addListener((o, a, b) -> changed.run());
    for (ComboBox<String> f : List.of(type, category, secondary, condition, location))
      f.valueProperty()
          .addListener(
              (o, a, b) -> {
                typeFields.run();
                changed.run();
              });
    form.getChildren()
        .add(
            flow(
                button(
                    "Add photos",
                    () -> {
                      FileChooser chooser = new FileChooser();
                      chooser
                          .getExtensionFilters()
                          .add(
                              new FileChooser.ExtensionFilter(
                                  "JPG / PNG", "*.jpg", "*.jpeg", "*.png"));
                      List<File> files = chooser.showOpenMultipleDialog(stage);
                      if (files == null) return;
                      appendListingPhotos(photos, photoNames, files);
                      refreshPhotos.run();
                      changed.run();
                    }),
                button(
                    "Use selected as cover",
                    () -> {
                      int i = photoList.getSelectionModel().getSelectedIndex();
                      if (i < 0) throw new IllegalArgumentException("Select a photo.");
                      photos.addFirst(photos.remove(i));
                      photoNames.addFirst(photoNames.remove(i));
                      refreshPhotos.run();
                      changed.run();
                    }),
                button(
                    "Remove photo",
                    () -> {
                      int i = photoList.getSelectionModel().getSelectedIndex();
                      if (i >= 0) {
                        photos.remove(i);
                        photoNames.remove(i);
                        refreshPhotos.run();
                        changed.run();
                      }
                    }),
                button(
                    "Preview photo",
                    () -> {
                      int i = photoList.getSelectionModel().getSelectedIndex();
                      if (i >= 0) popup("Photo", box(image(photos.get(i), 780, 600)));
                    })));
    ComboBox<String> style = combo(List.of("short", "medium", "detailed"), "short");
    Label aiLength = label(AiClient.descriptionLengthHint(style.getValue()));
    style
        .valueProperty()
        .addListener(
            (observable, previous, selected) ->
                aiLength.setText(AiClient.descriptionLengthHint(selected)));
    Button ai = button("Generate AI suggestion", () -> {});
    ai.setOnAction(
        e -> {
          MarketplaceService.Session captured = session;
          try {
            requireCurrentSession(captured);
          } catch (RuntimeException ex) {
            error(ex);
            return;
          }
          String selectedStyle = style.getValue(),
              itemName = title.getText(),
              selectedCategory = category.getValue(),
              selectedCondition = condition.getValue(),
              sellerFacts = description.getText();
          async(
              ai,
              () ->
                  aiClients
                      .get()
                      .generateDescription(
                          selectedStyle,
                          itemName,
                          selectedCategory,
                          selectedCondition,
                          sellerFacts),
              result -> {
                requireCurrentSession(captured);
                TextArea editable = new TextArea(result);
                editable.setWrapText(true);
                VBox suggestion =
                    box(
                        heading("Review AI wording"),
                        label(
                            "AI text may contain unsupported details. Verify every sentence before applying. The original draft remains saved until Apply."),
                        editable);
                suggestion
                    .getChildren()
                    .add(
                        button(
                            "Apply to description",
                            () -> {
                              requireCurrentSession(captured);
                              description.setText(editable.getText());
                              ((Stage) suggestion.getScene().getWindow()).close();
                              info("Description selected; review and submit when ready.");
                            }));
                popup("AI suggestion", suggestion);
              });
        });
    form.getChildren().addAll(flow(style, ai), aiLength);
    form.getChildren()
        .addAll(
            saved,
            flow(
                button(
                    "Save draft / changes",
                    () -> {
                      debounce.stop();
                      if (draft[0]) save.run();
                      else if (confirm(
                          "Save listing changes? Live seller edits return to Pending Review.")) {
                        identity[0] =
                            service.saveListing(
                                session,
                                identity[0],
                                chosenSeller.get(),
                                input.get(),
                                false,
                                identity[1]);
                        identity[1] =
                            service.detail(session, identity[0], false).number("revision");
                        saved.setText("Changes saved.");
                      }
                    }),
                button(
                    "Preview as buyer",
                    () -> {
                      var i = input.get();
                      Row preview = new Row();
                      preview.putAll(initial);
                      preview.put("title", i.title());
                      preview.put("category", i.category());
                      preview.put("type", i.type());
                      preview.put("item_condition", i.condition());
                      preview.put("description", i.description());
                      preview.put("location", i.location());
                      preview.put("price_cents", i.price());
                      preview.put("duration_seconds", i.duration());
                      preview.put("secondary_category", i.secondary());
                      preview.put("reason", "");
                      preview.put("photos", new com.google.gson.Gson().toJson(i.photos()));
                      Row owner = me;
                      if (me.is("role", "ADMIN")) {
                        long ownerId = chosenSeller.get();
                        owner = service.userDetail(session, ownerId);
                        if (!owner.is("role", "SELLER"))
                          throw new IllegalArgumentException("Select a valid seller first.");
                      }
                      preview.put("seller", owner.text("full_name"));
                      preview.put("seller_id", owner.number("id"));
                      if (owner.containsKey("bio")) preview.put("bio", owner.text("bio"));
                      preview.put("verified", owner.number("verified"));
                      List<Row> reputation =
                          service.reviews(session, owner.number("id"), false).stream()
                              .filter(r -> r.number("hidden") == 0)
                              .toList();
                      preview.put(
                          "rating",
                          reputation.isEmpty()
                              ? "0"
                              : String.format(
                                  Locale.ROOT,
                                  "%.2f",
                                  reputation.stream()
                                      .mapToLong(r -> r.number("score"))
                                      .average()
                                      .orElse(0)));
                      if (preview.text("status").isBlank()) preview.put("status", "DRAFT");
                      showBuyerPreview(
                          preview,
                          "Unsaved editor preview. Unpublished listings show their appearance after approval.");
                    }),
                button(
                    "Submit for review",
                    () -> {
                      if (!draft[0])
                        throw new IllegalArgumentException(
                            "Use Save changes for an existing submission.");
                      if (type.getValue().equals("SELL") && price.getText().isBlank())
                        throw new IllegalArgumentException(
                            "Sale price is required; enter 0 for a zero-price sale.");
                      debounce.stop();
                      save.run();
                      if (confirm("Submit " + title.getText() + " for administrator review?")) {
                        service.saveListing(
                            session,
                            identity[0],
                            chosenSeller.get(),
                            input.get(),
                            true,
                            identity[1]);
                        draft[0] = false;
                        info("Listing submitted for review.");
                        ((Stage) form.getScene().getWindow()).close();
                        browse(me.is("role", "ADMIN") ? "pending" : "mine");
                      }
                    })));
    popup("Listing editor", form);
    Stage window = (Stage) form.getScene().getWindow();
    window.setOnCloseRequest(
        e -> {
          debounce.stop();
          if (draft[0])
            try {
              save.run();
            } catch (Exception ex) {
              if (!confirm(
                  "The latest draft could not be saved: "
                      + ex.getMessage()
                      + "\nClose and keep the last saved version?")) e.consume();
            }
        });
  }

  /**
   * Append validated image contents and their original base names as one editor update.
   *
   * <pre>
   * Args:
   * - photos: The current ordered Base64 image contents, with the cover first.
   * - names: Matching editor-local base names, or blanks for previously stored photos.
   * - files: The selected JPG/PNG files; complete local paths are never used as labels.
   *
   * Returns:
   * - No value; both lists change only after every selected image has passed validation.
   * </pre>
   */
  private static void appendListingPhotos(
      List<String> photos, List<String> names, List<File> files) {
    if (photos.size() + files.size() > 6)
      throw new IllegalArgumentException("Maximum six photos.");
    List<String> loaded = new ArrayList<>(), loadedNames = new ArrayList<>();
    for (File file : files)
      try {
        loaded.add(Photos.load(file.toPath()));
        loadedNames.add(file.getName());
      } catch (IOException e) {
        throw new IllegalArgumentException(e);
      }
    photos.addAll(loaded);
    names.addAll(loadedNames);
  }

  private void async(
      Button button, java.util.concurrent.Callable<String> work, Consumer<String> success) {
    button.setDisable(true);
    CompletableFuture.supplyAsync(
            () -> {
              try {
                return work.call();
              } catch (Exception e) {
                throw new java.util.concurrent.CompletionException(e);
              }
            })
        .whenComplete(
            (result, error) ->
                Platform.runLater(
                    () -> {
                      button.setDisable(false);
                      if (error != null) error(error);
                      else run(() -> success.accept(result));
                    }));
  }

  /**
   * Summarize a request using its item, counterparty and applicable terms.
   *
   * <pre>
   * Args:
   * - request: The selected authorized request with listing and participant names.
   * - accepting: Whether this is acceptance rather than withdrawal or rejection.
   *
   * Returns:
   * - Confirmation text without internal identifiers or irrelevant price/date fields.
   * </pre>
   */
  private String requestConfirmation(Row request, boolean accepting) {
    String action =
        accepting
            ? me.is("role", "SELLER") ? "Accept request" : "Accept seller counter"
            : me.is("role", "SELLER") ? "Decline request" : "Withdraw request / decline counter";
    List<String> details = new ArrayList<>(List.of(action + " for " + request.text("title") + "?"));
    String participant = me.is("role", "BUYER") ? "seller" : "buyer";
    if (!request.text(participant).isBlank())
      details.add(
          (participant.equals("seller") ? "Seller: " : "Buyer: ") + request.text(participant));
    if (request.is("type", "SELL"))
      details.add("Offer: HK$" + MarketplaceService.money(request.number("price_cents")));
    else if (request.is("type", "LEND")) {
      long duration = request.number("end_at") - request.number("start_at");
      details.add(
          "Borrow: "
              + date(request.get("start_at"))
              + " to "
              + date(request.get("end_at"))
              + " (Hong Kong time)");
      details.add(
          "Duration: " + (duration < 3600 ? duration + " seconds" : lendingPeriod(duration)));
    } else if (request.is("type", "GIVEAWAY")) details.add("Free giveaway");
    if (!request.text("location").isBlank()) details.add("Meet-up: " + request.text("location"));
    if (accepting) details.add("Availability and quotas will be rechecked.");
    return String.join("\n", details);
  }

  private void deals(boolean history) {
    boolean seller = me.is("role", "SELLER"), administrator = me.is("role", "ADMIN");
    page(
        history
            ? "Deal history & insights"
            : me.is("role", "SELLER")
                ? "Incoming requests & deals"
                : me.is("role", "ADMIN") ? "All deals" : "My deals & requests");
    if (!history && !me.is("role", "ADMIN")) {
      List<String> requestColumns =
          new ArrayList<>(
              List.of(
                  "id",
                  "listing_id",
                  "title",
                  "category",
                  "buyer",
                  "seller",
                  "type",
                  "status",
                  "price_cents",
                  "start_at",
                  "end_at",
                  "location"));
      requestColumns.remove(me.is("role", "BUYER") ? "buyer" : "seller");
      Grid requests =
          new Grid(
              () -> service.requests(session), "created_at", requestColumns.toArray(String[]::new));
      requests.filter("status", "PENDING", "COUNTERED", "APPROVED", "ACCEPTED", "CANCELLED",
          "WITHDRAWN", "DECLINED", "REJECTED");
      requests.filter("category", MarketplaceService.CATEGORIES);
      requests.filter("type", MarketplaceService.LISTING_TYPES);
      content
          .getChildren()
          .addAll(
              heading("Offers, borrow requests & claims"),
              requests.node,
              flow(
                  button(
                      "Listing",
                      () ->
                          detail(requests.selected().number("listing_id"), me.is("role", "BUYER"))),
                  button(
                      "Chat",
                      () -> {
                        Row r = requests.selected();
                        chat(
                            service.openChat(session, r.number("listing_id"), r.number("buyer_id")),
                            r.number("listing_id"),
                            r.number("buyer_id"));
                      }),
                  button(
                      me.is("role", "SELLER") ? "Accept original request" : "Accept seller counter",
                      () -> {
                        Row r = requests.selected();
                        if (confirm(requestConfirmation(r, true))) {
                          service.accept(session, r.number("id"), r.number("revision"));
                          deals(false);
                        }
                      }),
                  button(
                      me.is("role", "SELLER") ? "Decline" : "Withdraw / decline counter",
                      () -> {
                        Row r = requests.selected();
                        if (confirm(requestConfirmation(r, false))) {
                          service.declineOrWithdraw(session, r.number("id"), r.number("revision"));
                          requests.reload();
                        }
                      })));
      if (me.is("role", "SELLER"))
        content
            .getChildren()
            .add(
                button(
                    "Counter selected request",
                    () -> {
                      Row r = requests.selected();
                      proposal(service.detail(session, r.number("listing_id"), false), r);
                    }));
    }
    List<String> dealColumns =
        new ArrayList<>(
            List.of(
                "id",
                "listing_id",
                "title",
                "category",
                "buyer",
                "seller",
                "type",
                "status",
                "price_cents",
                "start_at",
                "end_at",
                "completed_at"));
    if (seller || administrator) dealColumns.addAll(List.of("overdue", "return_confirmed_at"));
    if (!me.is("role", "ADMIN")) dealColumns.remove(me.is("role", "BUYER") ? "buyer" : "seller");
    Grid g =
        new Grid(
            () ->
                service.deals(session).stream()
                    .filter(
                        r ->
                            !history || List.of("COMPLETED", "RETURNED").contains(r.text("status")))
                    .toList(),
            history ? "completed_at" : "accepted_at",
            dealColumns.toArray(String[]::new));
    g.filter("status", history ? List.of("COMPLETED", "RETURNED") : List.of("ACTIVE", "COMPLETED", "RETURNED"));
    g.filter("category", MarketplaceService.CATEGORIES);
    g.filter("type", "BOUGHT", "BORROWED", "RECEIVED");
    if (seller || administrator) g.filter("overdue", "OVERDUE");
    if (me.is("role", "ADMIN")) g.filter("seller", adminSellerChoices("username"));
    else if (me.is("role", "BUYER")) g.filter("seller");
    content.getChildren().add(heading(history ? "Completed / returned history" : "Accepted deals"));
    if (seller || administrator)
      content.getChildren().add(label("Overdue: the due date has passed and the seller has not confirmed receipt."));
    content.getChildren().add(g.node);
    FlowPane actions =
        flow(
            button(
                "Listing",
                () -> detail(g.selected().number("listing_id"), me.is("role", "BUYER"))));
    if (!me.is("role", "ADMIN"))
      actions
          .getChildren()
          .add(
              button(
                  "Chat",
                  () -> {
                    Row r = g.selected();
                    chat(
                        service.openChat(session, r.number("listing_id"), r.number("buyer_id")),
                        r.number("listing_id"),
                        r.number("buyer_id"));
                  }));
    if (me.is("role", "BUYER"))
      actions
          .getChildren()
          .addAll(
              button(
                  "Complete / self-return",
                  () -> {
                    Row r = g.selected();
                    if (confirm(
                        (r.is("type", "BORROWED")
                                ? "Return this borrowed item?"
                                : "Confirm the purchase / giveaway has been received?")
                            + "\n"
                            + r.text("title"))) {
                      service.complete(session, r.number("id"));
                      g.reload();
                      rating(r);
                    }
                  }),
              button("Rate seller", () -> rating(g.selected())));
    if (seller) {
      Button acknowledge =
          button(
              "Confirm item received",
              () -> {
                Row deal = g.singleSelected();
                MarketplaceService.Session captured = session;
                if (confirm("Confirm that you received the borrowed item?\n"
                    + deal.text("title") + "\nBorrower: " + deal.text("buyer")
                    + "\nDue: " + date(deal.get("end_at")))) {
                  requireCurrentSession(captured);
                  service.confirmBorrowReturn(captured, deal.number("id"));
                  g.reload();
                }
              });
      var selection = g.table.getSelectionModel().getSelectedItems();
      acknowledge.setDisable(true);
      selection.addListener((ListChangeListener<Row>) change -> {
        Row row = selection.size() == 1 ? selection.getFirst() : null;
        acknowledge.setDisable(row == null || !row.is("type", "BORROWED")
            || !row.is("status", "RETURNED") || row.get("return_confirmed_at") != null);
      });
      actions.getChildren().add(acknowledge);
    }
    content.getChildren().add(actions);
    export(
        g,
        history ? "Buyer history" : "Deal records",
        me.is("role", "ADMIN") ? new String[] {"csv", "xlsx"} : new String[] {"csv", "pdf"});
    if (history) {
      List<Row> completed = g.all;
      long count = completed.size();
      content
          .getChildren()
          .add(
              label(
                  "Achievements: "
                      + (count >= 1
                          ? "First completed deal  "
                          : "Complete your first deal to unlock a badge. ")
                      + (count >= 10 ? "10 completed deals  " : "")
                      + (count >= 25 ? "25 completed deals" : "")));
      Button insights =
          button(
              "Insights for current filters",
              () -> {
                g.reload();
                Map<String, Long> months = new TreeMap<>(), cats = new TreeMap<>();
                for (Row r : g.table.getItems()) {
                  months.merge(date(r.get("completed_at")).substring(0, 7), 1L, Long::sum);
                  cats.merge(r.text("category"), 1L, Long::sum);
                }
                popup(
                    "History insights",
                    box(bar("Deals per month", months), pie("Completed categories", cats)));
              });
      content.getChildren().add(insights);
    }
  }

  private void rating(Row deal) {
    ComboBox<String> stars = combo(List.of("5", "4", "3", "2", "1"), "5");
    TextArea review = new TextArea();
    CheckBox anonymous = new CheckBox("Show my review anonymously");
    VBox form =
        box(
            heading("Rate seller · " + deal.text("title")),
            named("Stars", stars),
            named("Review", review),
            anonymous);
    form.getChildren()
        .add(
            button(
                "Submit review",
                () -> {
                  if (confirm(
                      "Submit a "
                          + stars.getValue()
                          + "-star review? One review is allowed per completed deal.")) {
                    service.review(
                        session,
                        deal.number("id"),
                        Integer.parseInt(stars.getValue()),
                        review.getText(),
                        anonymous.isSelected());
                    info("Review saved.");
                    ((Stage) form.getScene().getWindow()).close();
                  }
                }));
    popup("Review seller", form);
  }

  private void chats() {
    page("Conversations");
    MarketplaceService.Session captured = session;
    String username = me.text("username");
    String role = me.text("role");
    ListView<Row> conversations = new ListView<>();
    conversations.setPlaceholder(
        label("No conversations yet. Open Chat from a listing to get started."));
    conversations.getStyleClass().add("conversation-selector");
    conversations.setCellFactory(
        view ->
            new ListCell<>() {
              @Override
              protected void updateItem(Row row, boolean empty) {
                super.updateItem(row, empty);
                setText(
                    empty || row == null
                        ? null
                        : row.text("title")
                            + "\n"
                            + (role.equals("BUYER") ? row.text("seller") : row.text("buyer")));
              }
            });
    VBox selected = box(label("Select a conversation to read or send messages."));
    selected.setMinWidth(330);
    conversations
        .getSelectionModel()
        .selectedItemProperty()
        .addListener(
            (observable, previous, row) -> {
              if (row != null)
                run(
                    () -> {
                      requireCurrentSession(captured);
                      selected
                          .getChildren()
                          .setAll(
                              conversationContent(
                                  captured,
                                  username,
                                  row.number("id"),
                                  row.number("listing_id"),
                                  row.number("buyer_id")));
                    });
            });
    Runnable refresh =
        () -> {
          requireCurrentSession(captured);
          Row previous = conversations.getSelectionModel().getSelectedItem();
          conversations.setItems(FXCollections.observableArrayList(service.chats(captured)));
          if (previous != null) {
            conversations.getItems().stream()
                .filter(row -> row.number("id") == previous.number("id"))
                .findFirst()
                .ifPresent(row -> conversations.getSelectionModel().select(row));
          }
          if (conversations.getSelectionModel().getSelectedItem() == null
              && !conversations.getItems().isEmpty())
            conversations.getSelectionModel().selectFirst();
          if (conversations.getItems().isEmpty())
            selected
                .getChildren()
                .setAll(label("Open Chat from a listing to start a private conversation."));
        };
    VBox sidebar =
        box(heading("Your chats"), conversations, button("Refresh conversations", refresh));
    sidebar.setMinWidth(210);
    sidebar.setPrefWidth(270);
    VBox.setVgrow(conversations, Priority.ALWAYS);
    SplitPane split = new SplitPane(sidebar, selected);
    split.setDividerPositions(0.28);
    split.setPrefHeight(650);
    split.setMinHeight(480);
    content.getChildren().add(split);
    refresh.run();
  }

  private VBox conversationContent(
      MarketplaceService.Session captured,
      String username,
      long thread,
      long listingId,
      long buyer) {
    requireCurrentSession(captured);
    Row listing = service.detail(captured, listingId, false);
    String role = service.profile(captured).text("role");
    String counterpart =
        service.chats(captured).stream()
            .filter(row -> row.number("id") == thread)
            .map(row -> role.equals("BUYER") ? row.text("seller") : row.text("buyer"))
            .findFirst()
            .orElse("Participant");
    ConversationPane pane =
        new ConversationPane(
            service,
            captured,
            username,
            thread,
            () -> {
              requireCurrentSession(captured);
              Row current = service.detail(captured, listingId, false);
              if (role.equals("BUYER")) proposal(current, null);
              else {
                Row request =
                    service.requests(captured).stream()
                        .filter(
                            row ->
                                row.number("listing_id") == listingId
                                    && row.number("buyer_id") == buyer
                                    && List.of("PENDING", "COUNTERED").contains(row.text("status")))
                        .findFirst()
                        .orElseThrow(
                            () -> new IllegalArgumentException("No open request to counter."));
                proposal(current, request);
              }
            },
            this::error);
    VBox root =
        new VBox(10, heading(listing.text("title")), label("Chat with " + counterpart), pane);
    VBox.setVgrow(pane, Priority.ALWAYS);
    return root;
  }

  private void chat(long thread, long listingId, long buyer) {
    popup(
        "Private listing chat",
        box(conversationContent(session, me.text("username"), thread, listingId, buyer)));
  }

  private void notifications() {
    page("Notification board");
    CheckBox archive = new CheckBox("Show archived");
    Grid g =
        new Grid(
            () -> service.notifications(session, archive.isSelected()),
            "created_at",
            "display_message",
            "category",
            "created_at",
            "urgent",
            "is_read");
    List<String> categories =
        switch (me.text("role")) {
          case "BUYER" ->
              List.of(
                  "ACCOUNT_UPDATE",
                  "BORROW_REMINDER",
                  "BORROW_UPDATE",
                  "DEAL_COMPLETED",
                  "FOLLOWED_SELLER_LISTING",
                  "LISTING_REMOVED",
                  "NEW_MESSAGE",
                  "OFFER_UPDATE",
                  "REPORT_UPDATE",
                  "REVIEW_REPLY");
          case "SELLER" ->
              List.of(
                  "ACCOUNT_UPDATE",
                  "BORROW_UPDATE",
                  "DEAL_COMPLETED",
                  "LISTING_APPROVED",
                  "LISTING_REJECTED",
                  "LISTING_REMOVED",
                  "NEW_MESSAGE",
                  "NEW_REQUEST",
                  "OFFER_UPDATE",
                  "RATING_RECEIVED",
                  "REPORT_UPDATE");
          default -> List.of("ACCOUNT_UPDATE", "LISTING_SUBMITTED", "REPORT_UPDATE");
        };
    g.filter("category", categories.stream().map(this::humanLabel).toList());
    g.filter("urgent", "Yes", "No");
    archive.setOnAction(e -> run(g::reload));
    content
        .getChildren()
        .addAll(
            archive,
            g.node,
            flow(
                button(
                    "Read / view",
                    () -> {
                      Row r = g.selected();
                      service.notificationAction(session, r.number("id"), "read");
                      info(
                          humanLabel(r.text("category"))
                              + "\n"
                              + r.text("display_message")
                              + (r.text("context").isBlank() ? "" : "\n" + r.text("context"))
                              + "\n"
                              + date(r.get("created_at")));
                      g.reload();
                    }),
                button(
                    "Mark selected read",
                    () -> {
                      for (Row r : g.selectedRows())
                        service.notificationAction(session, r.number("id"), "read");
                      g.reload();
                    }),
                button(
                    "Archive / restore",
                    () -> {
                      for (Row r : g.selectedRows())
                        service.notificationAction(
                            session, r.number("id"), archive.isSelected() ? "restore" : "archive");
                      g.reload();
                    }),
                button(
                    "Delete selected",
                    () ->
                        bulk(
                            g.selectedRows(),
                            "Permanently delete selected notifications?",
                            r -> service.notificationAction(session, r.number("id"), "delete"),
                            g::reload))));
  }

  private void profile() {
    page("Manage profile");
    Row u = service.profile(session);
    boolean buyer = u.is("role", "BUYER"), seller = u.is("role", "SELLER");
    TextField name = field(u.text("full_name")),
        residence = buyer ? field(u.text("residence")) : null,
        bio = seller ? field(u.text("bio")) : null,
        location = seller ? field(u.text("location")) : null;
    PasswordField current = new PasswordField(),
        password = new PasswordField(),
        repeat = new PasswordField();
    String[] avatar = {u.text("avatar")};
    VBox picture = new VBox();
    Runnable showPicture =
        () -> {
          picture.getChildren().clear();
          if (!avatar[0].isEmpty()) picture.getChildren().add(image(avatar[0], 140, 140));
        };
    showPicture.run();
    content.getChildren().add(named("Full name", name));
    if (buyer)
      content.getChildren().add(named("Residence hall / off-campus (optional)", residence));
    if (seller)
      content
          .getChildren()
          .addAll(named("Bio", bio), named("Preferred meet-up locations", location));
    content
        .getChildren()
        .addAll(
            picture,
            flow(
                button(
                    "Choose profile picture",
                    () -> {
                      FileChooser chooser = new FileChooser();
                      chooser
                          .getExtensionFilters()
                          .add(
                              new FileChooser.ExtensionFilter(
                                  "JPG / PNG", "*.jpg", "*.jpeg", "*.png"));
                      File file = chooser.showOpenDialog(stage);
                      if (file != null)
                        try {
                          avatar[0] = Photos.load(file.toPath());
                          showPicture.run();
                        } catch (IOException e) {
                          throw new IllegalArgumentException(e);
                        }
                    }),
                button(
                    "Remove picture",
                    () -> {
                      avatar[0] = "";
                      showPicture.run();
                    })),
            named("Current password (required to save any change)", current),
            named("New password (leave blank to keep current)", password),
            named("Confirm new password", repeat));
    strength(password, content);
    content
        .getChildren()
        .add(
            button(
                "Save profile",
                () -> {
                  if (confirm("Save profile changes? A password change signs out all sessions.")) {
                    service.updateProfile(
                        session,
                        current.getText(),
                        name.getText(),
                        buyer ? residence.getText() : "",
                        seller ? bio.getText() : "",
                        seller ? location.getText() : "",
                        avatar[0],
                        password.getText(),
                        repeat.getText());
                    if (!password.getText().isEmpty()) {
                      session = null;
                      login();
                      info("Password changed. Sign in again.");
                    } else {
                      me = service.profile(session);
                      info("Profile saved.");
                      profile();
                    }
                  }
                }));
  }

  private void reviews(long seller) {
    page(seller == 0 ? "Seller ratings" : "Seller reviews & feedback");
    ComboBox<String> sort = reviewSortOptions();
    List<String> reviewColumns =
        new ArrayList<>(
            List.of(
                "id",
                "seller",
                "buyer",
                "score",
                "comment",
                "anonymous",
                "hidden",
                "helpful",
                "reply",
                "sentiment",
                "created_at"));
    if (!me.is("role", "ADMIN")) reviewColumns.removeAll(List.of("anonymous", "hidden"));
    if (seller != 0 && !me.is("role", "ADMIN")) reviewColumns.remove("seller");
    Grid g =
        new Grid(
            () -> service.reviews(session, seller, MOST_HELPFUL.equals(sort.getValue())),
            "created_at",
            reviewColumns.toArray(String[]::new));
    g.filter("score", "1", "2", "3", "4", "5");
    if (seller == 0 && me.is("role", "ADMIN")) g.filter("seller", adminSellerChoices("username"));
    else if (seller == 0 || me.is("role", "ADMIN")) g.filter("seller");
    g.filter("sentiment", "positive", "neutral", "negative", "Unavailable");
    sort.setOnAction(e -> run(() -> {
      g.table.getSortOrder().clear();
      g.reload();
    }));
    content
        .getChildren()
        .addAll(
            named("Sort reviews by", sort),
            g.node,
            button(
                "Read full review",
                () -> {
                  Row r = g.selected();
                  if (me.is("role", "ADMIN"))
                    info(adminReviewText(service.adminReviewDetail(session, r.number("id"))));
                  else {
                    Optional<Row> current = service.reviews(session, seller, false).stream()
                        .filter(row -> row.number("id") == r.number("id")).findFirst();
                    if (current.isEmpty()) {
                      g.reload();
                      throw new IllegalArgumentException("This review is no longer public.");
                    }
                    info(publicReviewText(current.get()));
                  }
                }));
    if (!me.is("role", "ADMIN")) refreshWhenFocused(g.node, g::reloadIfChanged);
    if (me.is("role", "BUYER"))
      content
          .getChildren()
          .add(
              button(
                  "Mark helpful",
                  () -> {
                    service.helpful(session, g.selected().number("id"));
                    g.reload();
                  }));
    if (me.is("role", "SELLER") && seller == me.number("id")) {
      ComboBox<String> templates =
          combo(
              List.of(
                  "Thank you for your feedback!",
                  "Sorry about your experience. Please contact me so we can resolve this.",
                  "Thank you! I appreciate your suggestion."),
              null);
      Button sentiment = button("Analyze selected review with AI", () -> {});
      sentiment.setOnAction(
          e -> {
            Row r = g.selected();
            MarketplaceService.Session captured = session;
            try {
              requireCurrentSession(captured);
            } catch (RuntimeException ex) {
              error(ex);
              return;
            }
            async(
                sentiment,
                () ->
                    aiClients
                        .get()
                        .generate(
                            "Classify this review sentiment. Return exactly one lowercase word: positive, neutral, or negative. Review: "
                                + r.text("comment")),
                result -> {
                  requireCurrentSession(captured);
                  service.storeSentiment(
                      captured, r.number("id"), AiClient.normalizeSentiment(result));
                  g.reload();
                });
          });
      content
          .getChildren()
          .addAll(
              templates,
              flow(
                  button(
                      "Reply (editable template)",
                      () ->
                          prompt("Reply to reviewer", templates.getValue())
                              .ifPresent(
                                  reply -> {
                                    if (confirm("Send this reply?")) {
                                      service.reply(session, g.selected().number("id"), reply);
                                      g.reload();
                                    }
                                  })),
                  button(
                      "Flag review",
                      () ->
                          prompt("Reason for reporting this review", "")
                              .ifPresent(
                                  reason -> {
                                    if (confirm("Submit review report?")) {
                                      service.report(
                                          session, g.selected().number("id"), true, reason);
                                      info("Report submitted.");
                                    }
                                  })),
                  sentiment),
              button(
                  "Feedback analytics",
                  () -> {
                    g.reload();
                    Map<String, Long> sentiments = new TreeMap<>(), scores = new TreeMap<>();
                    for (Row r : g.table.getItems()) {
                      sentiments.merge(r.text("sentiment"), 1L, Long::sum);
                      scores.merge(r.text("score") + " stars", 1L, Long::sum);
                    }
                    popup(
                        "Feedback analytics",
                        box(
                            bar("Ratings", scores),
                            pie("AI sentiment (Unavailable until analyzed)", sentiments)));
                  }));
    }
    if (me.is("role", "ADMIN")) {
      g.table.itemsProperty().addListener((property, previous, current) ->
          g.table.getSelectionModel().clearSelection());
      content.getChildren().add(button("Hide selected review", () -> hideSelectedReview(g)));
    }
  }

  /**
   * Confirm the exact selected review before changing visibility across the marketplace.
   *
   * <pre>
   * Args:
   * - grid: The filtered administrator ratings table.
   *
   * Returns:
   * - No value; only the review shown in the final confirmation can be hidden.
   * </pre>
   */
  private void hideSelectedReview(Grid grid) {
    long id = grid.singleSelected().number("id");
    MarketplaceService.Session captured = session;
    Row review = service.adminReviewDetail(captured, id);
    if (review.number("hidden") == 1) throw new IllegalArgumentException("This review is already hidden.");
    prompt("Moderation reason", "").ifPresent(reason -> {
      if (reason.isBlank()) throw new IllegalArgumentException("A moderation reason is required.");
      String question = "Hide this review from public ratings?\n"
          + review.text("score") + " stars · " + review.text("listing_title") + "\n"
          + "Seller: " + review.text("seller") + " · Buyer: " + review.text("buyer") + "\n\n"
          + review.text("comment");
      if (confirm(question)) {
        requireCurrentSession(captured);
        service.hideReview(captured, id, reason);
        grid.reload();
      }
    });
  }

  /**
   * Format the complete administrative review inspection without losing agreed deal terms.
   *
   * <pre>
   * Args:
   * - review: The freshly authorized administrator-only review detail projection.
   *
   * Returns:
   * - Readable listing/deal context, real participants, flags, feedback and seller reply.
   * </pre>
   */
  private String adminReviewText(Row review) {
    List<String> lines =
        new ArrayList<>(
            List.of(
                "Review #" + review.number("id"),
                "Listing: " + review.text("listing_title"),
                "Listing type: " + humanLabel(review.text("listing_type")),
                "Listing status: " + humanLabel(review.text("listing_status")),
                "Category: " + review.text("category"),
                "Listing location: " + review.text("location"),
                "Deal #" + review.number("deal_id"),
                "Deal type: " + humanLabel(review.text("deal_type")),
                "Deal status: " + humanLabel(review.text("deal_status")),
                "Buyer: " + review.text("buyer"),
                "Seller: " + review.text("seller"),
                "Anonymous: " + (review.number("anonymous") == 1 ? "Yes" : "No"),
                "Hidden: " + (review.number("hidden") == 1 ? "Yes" : "No")));
    if (review.is("deal_type", "BOUGHT"))
      lines.add("Agreed price: HK$" + MarketplaceService.money(review.number("deal_price_cents")));
    if (review.is("deal_type", "BORROWED")) {
      lines.add("Borrow start: " + date(review.get("deal_start_at")) + " (Hong Kong time)");
      lines.add("Borrow end: " + date(review.get("deal_end_at")) + " (Hong Kong time)");
    }
    lines.add("Accepted: " + date(review.get("deal_accepted_at")) + " (Hong Kong time)");
    lines.add(
        "Completed / returned: " + date(review.get("deal_completed_at")) + " (Hong Kong time)");
    lines.add("Reviewed: " + date(review.get("created_at")) + " (Hong Kong time)");
    lines.add("Score: " + review.number("score") + " stars");
    lines.add("Review:\n" + review.text("comment"));
    lines.add(
        "Seller reply:\n"
            + (review.text("reply").isBlank() ? "No reply yet." : review.text("reply")));
    return String.join("\n", lines);
  }

  private BarChart<String, Number> bar(String title, Map<String, Long> data) {
    BarChart<String, Number> chart = new BarChart<>(new CategoryAxis(), new NumberAxis());
    chart.setTitle(title);
    chart.setLegendVisible(false);
    chart.setAnimated(false);
    XYChart.Series<String, Number> series = new XYChart.Series<>();
    data.forEach((key, value) -> series.getData().add(new XYChart.Data<>(key, value)));
    chart.getData().add(series);
    chart.setPrefHeight(330);
    return chart;
  }

  private PieChart pie(String title, Map<String, Long> data) {
    PieChart chart = new PieChart();
    chart.setTitle(title);
    chart.setAnimated(false);
    data.forEach((key, value) -> chart.getData().add(new PieChart.Data(key, value)));
    chart.setPrefHeight(330);
    return chart;
  }

  private void stats() {
    page("Seller statistics");
    DatePicker from = datePicker(LocalDate.now(ZONE).minusMonths(6)),
        to = datePicker(LocalDate.now(ZONE));
    ComboBox<String> interval = combo(List.of("Monthly", "Weekly"), "Monthly");
    VBox chartBox = new VBox(15);
    FlowPane metrics = new FlowPane(12, 12);
    String pref = service.preference(session, "stats.metrics");
    List<CheckBox> choices = new ArrayList<>();
    for (String key : List.of("Views", "Requests", "Completed deals", "Average rating")) {
      CheckBox c = new CheckBox(key);
      c.setSelected(pref.isBlank() || Arrays.asList(pref.split(",")).contains(key));
      choices.add(c);
      metrics.getChildren().add(c);
    }
    Grid grid =
        new Grid(
            () -> {
              if (from.getValue() == null
                  || to.getValue() == null
                  || to.getValue().isBefore(from.getValue()))
                throw new IllegalArgumentException("Choose a valid date range.");
              List<Row> rows =
                  new ArrayList<>(
                      service.statistics(
                          session,
                          from.getValue().atStartOfDay(ZONE).toEpochSecond(),
                          to.getValue().plusDays(1).atStartOfDay(ZONE).toEpochSecond() - 1,
                          interval.getValue().equals("Weekly")));
              List<Row> ratings =
                  service.reviews(session, me.number("id"), false).stream()
                      .filter(
                          r ->
                              r.number("created_at")
                                      >= from.getValue().atStartOfDay(ZONE).toEpochSecond()
                                  && r.number("created_at")
                                      < to.getValue()
                                          .plusDays(1)
                                          .atStartOfDay(ZONE)
                                          .toEpochSecond())
                      .toList();
              Row avg = new Row();
              avg.put("period", "Selected range");
              avg.put("metric", "Average rating");
              avg.put(
                  "value",
                  ratings.isEmpty()
                      ? "N/A"
                      : String.format(
                          Locale.ROOT,
                          "%.2f",
                          ratings.stream().mapToLong(r -> r.number("score")).average().orElse(0)));
              rows.add(avg);
              for (String metric : List.of("Views", "Requests", "Completed deals")) {
                if (rows.stream().noneMatch(r -> r.is("metric", metric))) {
                  Row zero = new Row();
                  zero.put("period", "Selected range");
                  zero.put("metric", metric);
                  zero.put("value", 0);
                  rows.add(zero);
                }
              }
              return rows.stream()
                  .filter(
                      r ->
                          choices.stream()
                              .anyMatch(c -> c.isSelected() && r.is("metric", c.getText())))
                  .toList();
            },
            null,
            "period",
            "metric",
            "value");
    Runnable refresh =
        () -> {
          service.preference(
              session,
              "stats.metrics",
              String.join(
                  ",",
                  choices.stream().filter(CheckBox::isSelected).map(CheckBox::getText).toList()));
          grid.reload();
          chartBox.getChildren().clear();
          Map<String, Long> totals = new LinkedHashMap<>();
          for (String metric : List.of("Views", "Requests", "Completed deals")) {
            Map<String, Long> trend = new TreeMap<>();
            for (Row r : grid.all)
              if (r.is("metric", metric)) {
                trend.put(r.text("period"), r.number("value"));
                totals.merge(metric, r.number("value"), Long::sum);
              }
            if (choices.stream().anyMatch(c -> c.isSelected() && c.getText().equals(metric)))
              chartBox.getChildren().add(bar(metric + " trend", trend));
          }
          chartBox.getChildren().add(pie("Activity mix", totals));
        };
    content
        .getChildren()
        .addAll(
            flow(
                named("From", from),
                named("To", to),
                interval,
                button("Apply & save dashboard", refresh)),
            metrics,
            grid.node,
            chartBox);
    export(
        grid,
        "Seller statistics",
        () -> exportPeriod(from.getValue(), to.getValue()) + " | Interval: " + interval.getValue(),
        "pdf",
        "xlsx");
    refresh.run();
  }

  private List<String> adminSellerChoices(String field) {
    return service.users(session).stream()
        .filter(account -> account.is("role", "SELLER"))
        .map(account -> account.text(field))
        .toList();
  }

  private void users() {
    page("Manage accounts");
    Grid g =
        new Grid(
            () -> service.users(session),
            "created_at",
            "id",
            "username",
            "full_name",
            "role",
            "admin_level",
            "status",
            "verified",
            "last_login",
            "listings",
            "deals");
    g.filter("role", "BUYER", "SELLER", "ADMIN");
    g.filter("status", "ACTIVE", "DEACTIVATED", "DELETED");
    content
        .getChildren()
        .addAll(
            label(
                me.is("admin_level", "SUPER_ADMIN")
                    ? "Super admin: create and manage other Admin accounts. Use Manage profile for your own account."
                    : "Admins manage buyer/seller accounts. Only a Super admin can create or manage other Admins."),
            g.node,
            flow(
                button(
                    me.is("admin_level", "SUPER_ADMIN")
                        ? "Add buyer / seller / admin"
                        : "Add buyer / seller",
                    () -> registration(g::reload)),
                button(
                    "View selected user",
                    () -> showUserDetail(service.userDetail(session, g.selected().number("id")))),
                button(
                    "Edit selected user",
                    () -> {
                      Row r = service.userDetail(session, g.selected().number("id"));
                      TextField name = field(r.text("full_name")),
                          residence = field(r.text("residence")),
                          location = field(r.text("location"));
                      TextArea bio = new TextArea(r.text("bio"));
                      bio.setWrapText(true);
                      bio.setPrefRowCount(4);
                      CheckBox verified =
                          new CheckBox("HKUST Verified seller (admin-verified identity)");
                      verified.setSelected(r.number("verified") == 1);
                      VBox form = box(named("Full name", name));
                      if (r.is("role", "BUYER"))
                        form.getChildren()
                            .add(named("Residence hall / off-campus (optional)", residence));
                      if (r.is("role", "SELLER"))
                        form.getChildren()
                            .addAll(
                                named("Seller bio (optional)", bio),
                                named("Preferred meet-up locations (optional)", location),
                                verified,
                                label(
                                    "Identity verification is assigned after administrator review. It is not a rating or a guarantee of item quality."));
                      form.getChildren()
                          .add(
                              button(
                                  "Save",
                                  () -> {
                                    if (confirm("Update this user's details?")) {
                                      service.editAccount(
                                          session,
                                          r.number("id"),
                                          name.getText(),
                                          residence.getText(),
                                          bio.getText(),
                                          location.getText(),
                                          verified.isSelected());
                                      g.reload();
                                      ((Stage) form.getScene().getWindow()).close();
                                    }
                                  }));
                      popup("Edit account", form);
                    }),
                button(
                    "Deactivate selected",
                    () ->
                        bulk(
                            g.selectedRows(),
                            "Deactivate accounts? Sessions end, pending requests cancel; accepted deals and chats remain.",
                            r -> service.accountStatus(session, r.number("id"), "DEACTIVATED"),
                            g::reload)),
                button(
                    "Reactivate selected",
                    () ->
                        bulk(
                            g.selectedRows(),
                            "Reactivate accounts?",
                            r -> service.accountStatus(session, r.number("id"), "ACTIVE"),
                            g::reload)),
                button(
                    "Delete selected",
                    () ->
                        bulk(
                            g.selectedRows(),
                            "Soft-delete accounts permanently? They cannot be restored. History is retained.",
                            r -> service.accountStatus(session, r.number("id"), "DELETED"),
                            g::reload))));
  }

  /**
   * Display the selected account's role-specific profile and recent activity in its own window.
   *
   * <pre>
   * Args:
   * - account: The sanitized administrator-only account projection.
   *
   * Returns:
   * - No value; the details window contains no credentials or session information.
   * </pre>
   */
  private void showUserDetail(Row account) {
    List<String> details =
        new ArrayList<>(
            List.of(
                "Username: " + account.text("username"),
                "Full name: " + account.text("full_name"),
                "Role: " + account.text("role"),
                "Status: " + account.text("status"),
                "Created: " + date(account.get("created_at")),
                "Last login: "
                    + (account.get("last_login") == null
                        ? "Never"
                        : date(account.get("last_login"))),
                "Listings: " + account.number("listings"),
                "Deals: " + account.number("deals")));
    if (account.is("role", "BUYER"))
      details.add("Residence hall / off-campus: " + optionalAccountValue(account.text("residence")));
    if (account.is("role", "SELLER")) {
      details.add("Seller bio: " + optionalAccountValue(account.text("bio")));
      details.add("Preferred meet-up locations: " + optionalAccountValue(account.text("location")));
      details.add("HKUST Verified seller: " + (account.number("verified") == 1 ? "Yes" : "No"));
    }
    if (account.is("role", "ADMIN")) details.add("Admin level: " + account.text("admin_level"));
    if (account.get("deleted_at") != null)
      details.add("Deleted: " + date(account.get("deleted_at")));
    details.add("\nRecent account activity:");
    if (account.get("recent_activity") instanceof List<?> recent && !recent.isEmpty()) {
      for (Object entry : recent)
        if (entry instanceof Row activity)
          details.add(
              date(activity.get("created_at"))
                  + " · "
                  + activity.text("action")
                  + (activity.text("details").isBlank() ? "" : " · " + activity.text("details")));
    } else details.add("No recorded account activity.");
    TextArea text = new TextArea(String.join("\n", details));
    text.setEditable(false);
    text.setWrapText(true);
    text.setPrefRowCount(22);
    VBox body = box(heading("Account details"));
    if (!account.text("avatar").isBlank())
      body.getChildren().add(image(account.text("avatar"), 140, 140));
    body.getChildren().add(text);
    popup("Account details", body);
  }

  private String optionalAccountValue(String value) {
    return value.isBlank() ? "Not provided" : value;
  }

  private void reports() {
    page("Moderation reports");
    Grid g =
        new Grid(
            () -> service.reports(session),
            "created_at",
            "id",
            "reporter_id",
            "listing_id",
            "review_id",
            "reason",
            "status",
            "target_status",
            "resolution",
            "handler_id",
            "created_at");
    g.filter("status", "PENDING", "REVIEWED", "DISMISSED");
    Button inspect =
        button(
            "Inspect target",
            () -> {
              Row r = g.singleSelected();
              if (r.get("listing_id") != null) detail(r.number("listing_id"), false);
              else info(adminReviewText(service.adminReviewDetail(session, r.number("review_id"))));
            });
    Button uphold = button("Uphold & remove / hide target",
        () -> resolve(g, MarketplaceService.ReportDecision.UPHOLD));
    Button reviewed = button("Record as reviewed",
        () -> resolve(g, MarketplaceService.ReportDecision.REVIEW_ONLY));
    Button dismiss = button("Dismiss report",
        () -> resolve(g, MarketplaceService.ReportDecision.DISMISS));
    var selection = g.table.getSelectionModel().getSelectedItems();
    Runnable updateButtons = () -> {
      Row report = selection.size() == 1 ? selection.getFirst() : null;
      boolean pending = report != null && report.is("status", "PENDING");
      boolean moderated = pending && MarketplaceService.reportTargetAlreadyModerated(report);
      inspect.setDisable(report == null);
      uphold.setDisable(!pending || moderated);
      reviewed.setDisable(!moderated);
      dismiss.setDisable(!pending);
    };
    selection.addListener((ListChangeListener<Row>) change -> updateButtons.run());
    g.table.itemsProperty().addListener((property, previous, current) ->
        g.table.getSelectionModel().clearSelection());
    updateButtons.run();
    content.getChildren().addAll(g.node, flow(inspect, uphold, reviewed, dismiss),
        label("For an already removed or hidden target, record a decision without changing the target again."));
    refreshWhenFocused(g.node, g::reloadIfChanged);
  }

  private void resolve(Grid grid, MarketplaceService.ReportDecision decision) {
    long id = grid.singleSelected().number("id");
    MarketplaceService.Session captured = session;
    String question = switch (decision) {
      case UPHOLD -> "Uphold report #%d and take down its listing or hide its review?";
      case REVIEW_ONLY -> "Record report #%d as reviewed without changing its target?";
      case DISMISS -> "Dismiss report #%d?";
    };
    prompt("Written resolution note", "")
        .ifPresent(
            note -> {
              if (confirm(question.formatted(id))) {
                requireCurrentSession(captured);
                try {
                  service.decideReport(captured, id, decision, note);
                } finally {
                  grid.reload();
                }
              }
            });
  }

  private void audit() {
    page("Administrative activity log");
    Grid g =
        new Grid(
            () -> service.auditLog(session),
            "created_at",
            "id",
            "actor_id",
            "action",
            "subject_id",
            "details",
            "created_at");
    g.filter("action", "PROFILE_UPDATED", "APPROVE", "REJECT", "REMOVE_LISTING",
        "BORROW_REQUEST_AUTO_REJECTED", "HIDE_REVIEW", "ADD_USER", "EDIT_USER",
        "ACCOUNT_ACTIVE", "ACCOUNT_DEACTIVATED", "ACCOUNT_DELETED");
    content.getChildren().add(g.node);
  }
}
