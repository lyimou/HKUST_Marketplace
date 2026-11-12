package com.hkust.marketplace;

import java.io.*;
import java.math.BigDecimal;
import java.nio.file.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.function.*;
import javafx.animation.*;
import javafx.application.*;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.*;
import javafx.geometry.*;
import javafx.scene.*;
import javafx.scene.chart.*;
import javafx.scene.control.*;
import javafx.scene.image.*;
import javafx.scene.layout.*;
import javafx.stage.*;
import javafx.util.Duration;

public final class MarketplaceApp extends Application {
  private MarketplaceService service;
  private MarketplaceService.Session session;
  private Row me;
  private Stage stage;
  private BorderPane shell;
  private VBox content;
  private Label badge;
  private Timeline badgeTimer;
  private Supplier<AiClient> aiClients = AiClient::new;
  private static final ZoneId ZONE = ZoneId.of("Asia/Hong_Kong");
  private static final DateTimeFormatter DATE =
      DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss").withResolverStyle(ResolverStyle.STRICT);

  @Override
  public void start(Stage primary) {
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
    new Alert(
            Alert.AlertType.ERROR,
            Objects.toString(e.getMessage(), "Operation failed"),
            ButtonType.OK)
        .showAndWait();
  }

  private void info(String message) {
    new Alert(Alert.AlertType.INFORMATION, message, ButtonType.OK).showAndWait();
  }

  private boolean confirm(String message) {
    Alert a = new Alert(Alert.AlertType.CONFIRMATION, message, ButtonType.OK, ButtonType.CANCEL);
    a.setHeaderText("Review and confirm");
    return a.showAndWait().orElse(ButtonType.CANCEL) == ButtonType.OK;
  }

  private Optional<String> prompt(String title, String initial) {
    TextInputDialog d = new TextInputDialog(initial);
    d.setHeaderText(title);
    return d.showAndWait();
  }

  private Button button(String title, Runnable action) {
    Button b = new Button(title);
    b.setOnAction(e -> run(action));
    return b;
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

  private String display(Row r, String col) {
    if (col.endsWith("_at") || col.equals("last_login")) return date(r.get(col));
    if (col.equals("price_cents")) return MarketplaceService.money(r.number(col));
    return r.text(col);
  }

  private void page(String title) {
    content = box(heading(title));
    ScrollPane scroll = new ScrollPane(content);
    scroll.setFitToWidth(true);
    shell.setCenter(scroll);
  }

  private void popup(String title, Node body) {
    Stage popup = new Stage();
    popup.initOwner(stage);
    popup.setTitle(title);
    ScrollPane scroll = new ScrollPane(body);
    scroll.setFitToWidth(true);
    Scene s = new Scene(scroll, 860, 720);
    s.getStylesheets().add(getClass().getResource("/app.css").toExternalForm());
    popup.setScene(s);
    popup.show();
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
            label("Development admin: admin@ust.hk / AdminDemo!2026"),
            label(
                "Borrow mode: minimum "
                    + service.minimumBorrowSeconds()
                    + " seconds. All times: Hong Kong."));
    StackPane root = new StackPane(card);
    root.getStyleClass().add("login");
    scene(root);
  }

  private void strength(PasswordField password, VBox form) {
    Label meter = label("12-128 characters · upper + lower + digit + symbol · no spaces");
    password
        .textProperty()
        .addListener(
            (o, a, b) -> {
              try {
                Passwords.validate(b);
                meter.setText("Password meets all strength rules");
                meter.setStyle("-fx-text-fill:#16806a");
              } catch (Exception e) {
                meter.setText(e.getMessage());
                meter.setStyle("-fx-text-fill:#9a4b20");
              }
            });
    form.getChildren().add(meter);
  }

  private void registration(Runnable done) {
    ComboBox<String> role = combo(List.of("BUYER", "SELLER"), "BUYER");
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
            named("Confirm password", repeat),
            named("Residence (buyer, optional)", residence),
            named("Seller bio (optional)", bio),
            named("Preferred meet-up locations (optional)", location));
    strength(pass, form);
    form.getChildren()
        .add(
            button(
                "Create account",
                () -> {
                  if (!pass.getText().equals(repeat.getText()))
                    throw new IllegalArgumentException("Passwords do not match.");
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
    shell = new BorderPane();
    VBox nav =
        box(heading("HKUST\nMarketplace"), label(me.text("full_name") + "\n" + me.text("role")));
    nav.getStyleClass().add("sidebar");
    nav.setPrefWidth(235);
    if (me.is("role", "BUYER")) {
      nav.getChildren()
          .addAll(
              button("Marketplace", () -> browse("all")),
              button("Recommendations", () -> browse("recommendations")),
              button("My favourites", () -> browse("favourites")),
              button("Following feed", () -> browse("following")),
              button("Category bookmarks", this::bookmarks),
              button("My deals & requests", () -> deals(false)),
              button("Deal history & insights", () -> deals(true)));
    }
    if (me.is("role", "SELLER")) {
      nav.getChildren()
          .addAll(
              button("My listings", () -> browse("mine")),
              button("Create listing", () -> editor(null)),
              button("Incoming requests", () -> deals(false)),
              button("Statistics", this::stats),
              button("Reviews & feedback", () -> reviews(me.number("id"))));
    }
    if (me.is("role", "ADMIN")) {
      nav.getChildren()
          .addAll(
              button("Review submissions", () -> browse("pending")),
              button("All listings", () -> browse("all")),
              button("Add listing for seller", () -> editor(null)),
              button("Manage users", this::users),
              button("All deals", () -> deals(false)),
              button("Reports", this::reports),
              button("Seller ratings", () -> reviews(0)),
              button("Activity log", this::audit),
              button(
                  "Load demo data",
                  () -> {
                    if (confirm("Create Alice, Bob, Charlie and three demo listings?")) {
                      service.seedDemo(session);
                      info("Demo accounts and listings created.");
                    }
                  }));
    }
    if (!me.is("role", "ADMIN")) nav.getChildren().add(button("Conversations", this::chats));
    badge = label("Notifications  ·  " + service.unread(session) + " unread");
    nav.getChildren()
        .addAll(
            badge,
            button("Notification board", this::notifications),
            button("Manage profile", this::profile),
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
    final TextField search = field("");
    final Map<String, ComboBox<String>> filters = new LinkedHashMap<>();
    final DatePicker from = new DatePicker(), to = new DatePicker();
    final Supplier<List<Row>> source;
    final String dateColumn;
    List<Row> all = List.of();

    Grid(Supplier<List<Row>> source, String dateColumn, String... columns) {
      this.source = source;
      this.dateColumn = dateColumn;
      search.setPromptText("Search all displayed fields");
      search.setPrefWidth(250);
      FlowPane controls = flow(search, button("Refresh", this::reload));
      if (dateColumn != null) controls.getChildren().addAll(label("From"), from, label("To"), to);
      node.getChildren().addAll(controls, table);
      table.setPrefHeight(400);
      table.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
      table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
      table.setPlaceholder(label("No matching records."));
      for (String name : columns) {
        TableColumn<Row, String> col =
            new TableColumn(name.equals("price_cents") ? "Price (HK$)" : name.replace('_', ' '));
        col.setUserData(name);
        col.setCellValueFactory(v -> new SimpleStringProperty(display(v.getValue(), name)));
        col.setPrefWidth(
            name.equals("content") || name.equals("description")
                ? 300
                : name.endsWith("_at") || name.equals("last_login")
                    ? 175
                    : name.equals("id") ? 65 : 140);
        table.getColumns().add(col);
      }
      search.textProperty().addListener((o, a, b) -> apply());
      from.valueProperty().addListener((o, a, b) -> apply());
      to.valueProperty().addListener((o, a, b) -> apply());
      table.setRowFactory(
          t ->
              new TableRow<>() {
                @Override
                protected void updateItem(Row row, boolean empty) {
                  super.updateItem(row, empty);
                  setStyle(
                      !empty && row != null && row.is("overdue", "OVERDUE")
                          ? "-fx-background-color:#ffd5d5"
                          : !empty && row != null && row.number("urgent") == 1
                              ? "-fx-background-color:#fff1ce"
                              : "");
                }
              });
      reload();
    }

    void filter(String name) {
      ComboBox<String> f = combo(List.of("All"), "All");
      f.setPromptText(name);
      filters.put(name, f);
      ((FlowPane) node.getChildren().getFirst()).getChildren().add(named(name, f));
      f.valueProperty().addListener((o, a, b) -> apply());
      options();
    }

    void options() {
      for (var entry : filters.entrySet()) {
        String selected = entry.getValue().getValue();
        TreeSet<String> values = new TreeSet<>();
        for (Row r : all) if (!r.text(entry.getKey()).isBlank()) values.add(r.text(entry.getKey()));
        entry.getValue().setItems(FXCollections.observableArrayList("All"));
        entry.getValue().getItems().addAll(values);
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

    void apply() {
      String term = search.getText().toLowerCase(Locale.ROOT);
      List<Row> filtered =
          all.stream()
              .filter(
                  r ->
                      table.getColumns().stream()
                          .anyMatch(
                              c ->
                                  display(r, (String) c.getUserData())
                                      .toLowerCase(Locale.ROOT)
                                      .contains(term)))
              .filter(
                  r ->
                      filters.entrySet().stream()
                          .allMatch(
                              e ->
                                  e.getValue().getValue() == null
                                      || e.getValue().getValue().equals("All")
                                      || r.is(e.getKey(), e.getValue().getValue())))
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
      table.setItems(FXCollections.observableArrayList(filtered));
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
  }

  private void export(Grid grid, String title, String... formats) {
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
                  String[] cols =
                      grid.table.getColumns().stream()
                          .map(c -> (String) c.getUserData())
                          .toArray(String[]::new);
                  for (Row r : grid.table.getItems()) {
                    Row formatted = new Row();
                    for (String col : cols) formatted.put(col, display(r, col));
                    rows.add(formatted);
                  }
                  requireCurrentSession(captured);
                  Exports.write(
                      file.toPath(),
                      title
                          + " | Search: "
                          + grid.search.getText()
                          + " | "
                          + grid.from.getValue()
                          + " - "
                          + grid.to.getValue(),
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
        result.append('#').append(r.number("id")).append(": done\n");
      } catch (Exception e) {
        result
            .append('#')
            .append(r.number("id"))
            .append(": skipped — ")
            .append(e.getMessage())
            .append('\n');
      }
    refresh.run();
    info(result.toString());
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
    Grid g =
        new Grid(
            () -> service.listings(session, scope),
            scope.equals("pending") ? "submitted_at" : "created_at",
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
            "reason");
    for (String col : List.of("status", "type", "category", "seller")) g.filter(col);
    FlowPane actions =
        flow(
            button("View as buyer / details", () -> detail(g.selected().number("id"), false)),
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
                  () -> {
                    Grid v =
                        new Grid(
                            () -> service.versions(session, g.selected().number("id")),
                            "created_at",
                            "id",
                            "actor_id",
                            "before_json",
                            "after_json",
                            "created_at");
                    popup("Listing versions", box(v.node));
                  }),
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
            label(l.text("location") + "\nPosted " + date(l.get("posted_at"))),
            label(l.text("status")));
    if (!l.is("status", "LIVE")) card.getStyleClass().add("unavailable");
    if (actions)
      card.getChildren()
          .add(
              flow(
                  button("Open details", () -> detail(l.number("id"), true)),
                  button("Quick preview", () -> detail(l.number("id"), false))));
    return card;
  }

  private void browseCards(String scope) {
    TextField search = field(""), min = field(""), max = field("");
    search.setPromptText("Title or seller");
    min.setPromptText("Min HK$");
    max.setPromptText("Max HK$");
    min.setPrefWidth(100);
    max.setPrefWidth(100);
    List<String> cats = new ArrayList<>(List.of("All categories"));
    cats.addAll(MarketplaceService.CATEGORIES);
    ComboBox<String> category = combo(cats, null),
        type = combo(List.of("All types", "SELL", "LEND", "GIVEAWAY"), null);
    List<String> conds = new ArrayList<>(List.of("All conditions"));
    conds.addAll(MarketplaceService.CONDITIONS);
    ComboBox<String> condition = combo(conds, null);
    List<String> locs = new ArrayList<>(List.of("All locations"));
    locs.addAll(MarketplaceService.LOCATIONS);
    ComboBox<String> location = combo(locs, null);
    FlowPane cards = new FlowPane(18, 18);
    Runnable refresh =
        () -> {
          cards.getChildren().clear();
          long low = min.getText().isBlank() ? 0 : cents(min.getText()),
              high = max.getText().isBlank() ? Long.MAX_VALUE : cents(max.getText());
          if (low < 0 || high < low) throw new IllegalArgumentException("Invalid price range.");
          String term = search.getText().toLowerCase(Locale.ROOT);
          for (Row r : service.listings(session, scope)) {
            if (!(r.text("title") + " " + r.text("seller") + " " + r.text("seller_username"))
                .toLowerCase(Locale.ROOT)
                .contains(term)) continue;
            if (!category.getValue().equals("All categories")
                && !r.is("category", category.getValue())
                && !r.is("secondary_category", category.getValue())) continue;
            if (!type.getValue().equals("All types") && !r.is("type", type.getValue())) continue;
            if (!condition.getValue().equals("All conditions")
                && !r.is("item_condition", condition.getValue())) continue;
            if (!location.getValue().equals("All locations")
                && !r.is("location", location.getValue())) continue;
            if (r.number("price_cents") < low || r.number("price_cents") > high) continue;
            cards.getChildren().add(listingCard(r, true));
          }
          if (cards.getChildren().isEmpty())
            cards
                .getChildren()
                .add(label("No matching listings. Change filters or follow a seller."));
        };
    content
        .getChildren()
        .addAll(
            flow(
                search,
                category,
                type,
                condition,
                location,
                min,
                max,
                button("Search / refresh", refresh)),
            cards);
    refresh.run();
  }

  private void detail(long id, boolean opened) {
    Row l = service.detail(session, id, opened);
    VBox view =
        box(
            heading(l.text("title")),
            listingCard(l, false),
            label(l.text("description")),
            label(
                "Secondary category: "
                    + l.text("secondary_category")
                    + "\nMaximum loan: "
                    + l.number("duration_seconds")
                    + " seconds\nViews: "
                    + l.number("view_count")
                    + "\nSeller bio: "
                    + l.text("bio")
                    + "\nModeration reason: "
                    + l.text("reason")));
    FlowPane photos = new FlowPane(12, 12);
    for (String p : MarketplaceService.photos(l)) photos.getChildren().add(image(p, 330, 220));
    view.getChildren().add(photos);
    view.getChildren().add(button("Seller reviews", () -> reviews(l.number("seller_id"))));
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
                                  }))));
    }
    popup(opened ? "Listing details" : "Quick preview", view);
  }

  private void proposal(Row listing, Row request) {
    boolean counter = request != null;
    TextField price =
        field(
            MarketplaceService.money(
                counter ? request.number("price_cents") : listing.number("price_cents")));
    long start = Instant.now().getEpochSecond() + 120;
    TextField from = field(date(counter ? request.get("start_at") : start)),
        to =
            field(
                date(
                    counter
                        ? request.get("end_at")
                        : start + Math.max(30, service.minimumBorrowSeconds())));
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
    if (listing.is("type", "LEND"))
      form.getChildren()
          .addAll(
              named("Start (Hong Kong time)", from),
              named("End (Hong Kong time)", to),
              label(
                  "Minimum "
                      + service.minimumBorrowSeconds()
                      + " seconds; maximum 30 days and listing limit. Five active borrows maximum. Start must still be in the future when accepted."));
    String key = UUID.randomUUID().toString();
    form.getChildren()
        .add(
            button(
                "Confirm proposal",
                () -> {
                  var terms =
                      new MarketplaceService.Terms(
                          listing.is("type", "SELL") ? cents(price.getText()) : 0,
                          listing.is("type", "LEND") ? parseDate(from.getText()) : 0,
                          listing.is("type", "LEND") ? parseDate(to.getText()) : 0);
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
                          session, request.number("id"), terms, request.number("revision"));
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
        duration = field(existing == null ? "2592000" : initial.text("duration_seconds"));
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
    ListView<String> photoList = new ListView<>();
    photoList.setPrefHeight(110);
    Runnable refreshPhotos =
        () -> {
          photoList.getItems().clear();
          for (int i = 0; i < photos.size(); i++)
            photoList.getItems().add("Photo " + (i + 1) + (i == 0 ? " · Cover" : ""));
        };
    refreshPhotos.run();
    Label saved =
        label("Drafts auto-save 1 second after a change. Pending/live edits require Save.");
    VBox form =
        box(
            heading(existing == null ? "Create listing" : "Edit listing #" + identity[0]),
            named("1 · Listing type", type));
    if (adminEditor)
      form.getChildren()
          .addAll(
              named("Seller (active)", seller),
              label("Administrator submissions use the ordinary pending review queue."));
    if (adminEditor && sellerIds.isEmpty())
      form.getChildren().add(label("No active seller. Create or reactivate a seller first."));
    VBox priceField = named("Price (HK$)", price),
        durationField = named("Maximum lending duration (seconds; 86400 = 1 day)", duration);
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
            label("Photos · JPG/PNG · up to 6 · up to 5 MiB each"),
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
                    ? Long.parseLong(duration.getText().isBlank() ? "0" : duration.getText())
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
          saved.setText("Draft #" + identity[0] + " saved at " + LocalTime.now(ZONE).withNano(0));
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
    for (TextInputControl f : List.of(title, price, duration, description))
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
                      if (photos.size() + files.size() > 6)
                        throw new IllegalArgumentException("Maximum six photos.");
                      List<String> loaded = new ArrayList<>();
                      for (File file : files)
                        try {
                          loaded.add(Photos.load(file.toPath()));
                        } catch (IOException e) {
                          throw new IllegalArgumentException(e);
                        }
                      photos.addAll(loaded);
                      refreshPhotos.run();
                      changed.run();
                    }),
                button(
                    "Use selected as cover",
                    () -> {
                      int i = photoList.getSelectionModel().getSelectedIndex();
                      if (i < 0) throw new IllegalArgumentException("Select a photo.");
                      photos.addFirst(photos.remove(i));
                      refreshPhotos.run();
                      changed.run();
                    }),
                button(
                    "Remove photo",
                    () -> {
                      int i = photoList.getSelectionModel().getSelectedIndex();
                      if (i >= 0) {
                        photos.remove(i);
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
          String facts =
              "Write a "
                  + style.getValue()
                  + " listing description. Name: "
                  + title.getText()
                  + ". Category: "
                  + category.getValue()
                  + ". Condition: "
                  + condition.getValue()
                  + ". Seller-provided facts: "
                  + description.getText();
          async(
              ai,
              () -> aiClients.get().generate(facts),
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
    form.getChildren().add(flow(style, ai));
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
                      preview.put("photos", new com.google.gson.Gson().toJson(i.photos()));
                      Row owner = me;
                      if (me.is("role", "ADMIN")) {
                        long ownerId = chosenSeller.get();
                        owner =
                            service.users(session).stream()
                                .filter(u -> u.number("id") == ownerId && u.is("role", "SELLER"))
                                .findFirst()
                                .orElseThrow(
                                    () ->
                                        new IllegalArgumentException(
                                            "Select a valid seller ID first."));
                      }
                      preview.put("seller", owner.text("full_name"));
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
                      preview.put("status", "LIVE");
                      if (preview.get("posted_at") == null)
                        preview.put("posted_at", Instant.now().getEpochSecond());
                      FlowPane allPhotos = new FlowPane(12, 12);
                      for (String photo : i.photos())
                        allPhotos.getChildren().add(image(photo, 330, 220));
                      popup(
                          "Buyer preview",
                          box(
                              listingCard(preview, false),
                              label(i.description()),
                              label(
                                  "Second category: "
                                      + i.secondary()
                                      + "\nMaximum loan: "
                                      + i.duration()
                                      + " seconds"),
                              allPhotos));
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

  private void deals(boolean history) {
    page(
        history
            ? "Deal history & insights"
            : me.is("role", "SELLER")
                ? "Incoming requests & deals"
                : me.is("role", "ADMIN") ? "All deals" : "My deals & requests");
    if (!history && !me.is("role", "ADMIN")) {
      Grid requests =
          new Grid(
              () -> service.requests(session),
              "created_at",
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
              "location");
      requests.filter("status");
      requests.filter("category");
      requests.filter("type");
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
                        if (confirm(
                            "Accept #"
                                + r.number("id")
                                + " · "
                                + r.text("title")
                                + "\nHK$"
                                + MarketplaceService.money(r.number("price_cents"))
                                + "\n"
                                + date(r.get("start_at"))
                                + " to "
                                + date(r.get("end_at"))
                                + "\nMeet-up: "
                                + r.text("location")
                                + "\nAvailability and quotas will be rechecked.")) {
                          service.accept(session, r.number("id"), r.number("revision"));
                          deals(false);
                        }
                      }),
                  button(
                      me.is("role", "SELLER") ? "Decline" : "Withdraw / decline counter",
                      () -> {
                        Row r = requests.selected();
                        if (confirm("Withdraw or decline request #" + r.number("id") + "?")) {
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
    Grid g =
        new Grid(
            () ->
                service.deals(session).stream()
                    .filter(
                        r ->
                            !history || List.of("COMPLETED", "RETURNED").contains(r.text("status")))
                    .toList(),
            history ? "completed_at" : "accepted_at",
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
            "completed_at",
            "overdue");
    for (String col : List.of("status", "category", "seller", "type", "overdue")) g.filter(col);
    content
        .getChildren()
        .addAll(heading(history ? "Completed / returned history" : "Accepted deals"), g.node);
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
    Grid g =
        new Grid(
            () -> service.chats(session),
            "created_at",
            "id",
            "title",
            "buyer",
            "seller",
            "created_at");
    content
        .getChildren()
        .addAll(
            g.node,
            button(
                "Open conversation",
                () -> {
                  Row r = g.selected();
                  chat(r.number("id"), r.number("listing_id"), r.number("buyer_id"));
                }));
  }

  private void chat(long thread, long listingId, long buyer) {
    Grid g =
        new Grid(
            () -> service.messages(session, thread, ""),
            "created_at",
            "id",
            "sender",
            "kind",
            "content",
            "created_at");
    TextArea message = new TextArea();
    message.setPrefRowCount(3);
    message.setWrapText(true);
    VBox view =
        box(
            heading("Conversation #" + thread),
            label("Use search to find retained messages. Refresh to load replies."),
            g.node,
            message);
    view.getChildren()
        .add(
            flow(
                button(
                    "Send message",
                    () -> {
                      service.sendMessage(
                          session, thread, message.getText(), UUID.randomUUID().toString());
                      message.clear();
                      g.reload();
                    }),
                button(
                    "Formal offer / counter",
                    () -> {
                      Row l = service.detail(session, listingId, false);
                      if (me.is("role", "BUYER")) proposal(l, null);
                      else {
                        List<Row> rows =
                            service.requests(session).stream()
                                .filter(
                                    r ->
                                        r.number("listing_id") == listingId
                                            && r.number("buyer_id") == buyer
                                            && List.of("PENDING", "COUNTERED")
                                                .contains(r.text("status")))
                                .toList();
                        if (rows.isEmpty())
                          throw new IllegalArgumentException("No open request to counter.");
                        proposal(l, rows.getFirst());
                      }
                    })));
    popup("Private listing chat", view);
  }

  private void notifications() {
    page("Notification board");
    CheckBox archive = new CheckBox("Show archived");
    Grid g =
        new Grid(
            () -> service.notifications(session, archive.isSelected()),
            "created_at",
            "id",
            "category",
            "urgent",
            "is_read",
            "message",
            "ref_id",
            "created_at");
    g.filter("category");
    g.filter("urgent");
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
                          r.text("category")
                              + "\n"
                              + r.text("message")
                              + "\nRelated record: "
                              + r.text("ref_id")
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
    TextField name = field(u.text("full_name")),
        residence = field(u.text("residence")),
        bio = field(u.text("bio")),
        location = field(u.text("location"));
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
    content.getChildren().addAll(named("Full name", name), named("Residence / hall", residence));
    if (me.is("role", "SELLER"))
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
                        residence.getText(),
                        bio.getText(),
                        location.getText(),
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
    CheckBox helpful = new CheckBox("Sort most helpful first");
    Grid g =
        new Grid(
            () -> service.reviews(session, seller, helpful.isSelected()),
            "created_at",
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
            "created_at");
    g.filter("score");
    g.filter("seller");
    g.filter("sentiment");
    helpful.setOnAction(e -> run(g::reload));
    content
        .getChildren()
        .addAll(
            helpful,
            g.node,
            button(
                "Read full review",
                () -> {
                  Row r = g.selected();
                  info(
                      r.text("score")
                          + " stars\n"
                          + r.text("comment")
                          + "\nReply: "
                          + r.text("reply"));
                }));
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
    if (me.is("role", "ADMIN"))
      content
          .getChildren()
          .add(
              button(
                  "Hide selected review",
                  () ->
                      prompt("Moderation reason", "")
                          .ifPresent(
                              reason -> {
                                if (confirm("Hide this review from public ratings?")) {
                                  service.hideReview(session, g.selected().number("id"), reason);
                                  g.reload();
                                }
                              })));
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
    DatePicker from = new DatePicker(LocalDate.now(ZONE).minusMonths(6)),
        to = new DatePicker(LocalDate.now(ZONE));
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
    export(grid, "Seller statistics", "pdf", "xlsx");
    refresh.run();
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
            "status",
            "verified",
            "last_login",
            "listings",
            "deals");
    g.filter("role");
    g.filter("status");
    content
        .getChildren()
        .addAll(
            g.node,
            flow(
                button("Add buyer / seller", () -> registration(g::reload)),
                button(
                    "Edit selected user",
                    () -> {
                      Row r = g.selected();
                      TextField name = field(r.text("full_name"));
                      CheckBox verified =
                          new CheckBox("HKUST Verified seller (admin-verified identity)");
                      verified.setSelected(r.number("verified") == 1);
                      VBox form = box(named("Full name", name), verified);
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
            "resolution",
            "handler_id",
            "created_at");
    g.filter("status");
    content
        .getChildren()
        .addAll(
            g.node,
            flow(
                button(
                    "Inspect target",
                    () -> {
                      Row r = g.selected();
                      if (r.get("listing_id") != null) detail(r.number("listing_id"), false);
                      else {
                        Row review =
                            service.reviews(session, 0, false).stream()
                                .filter(v -> v.number("id") == r.number("review_id"))
                                .findFirst()
                                .orElseThrow();
                        info(
                            "Review #"
                                + review.number("id")
                                + "\nBuyer: "
                                + review.text("buyer")
                                + "\nSeller: "
                                + review.text("seller")
                                + "\n"
                                + review.text("comment")
                                + "\nReply: "
                                + review.text("reply"));
                      }
                    }),
                button("Uphold & remove / hide target", () -> resolve(g, true)),
                button("Dismiss report", () -> resolve(g, false))));
  }

  private void resolve(Grid grid, boolean uphold) {
    Row r = grid.selected();
    prompt("Written resolution note", "")
        .ifPresent(
            note -> {
              if (confirm(
                  (uphold ? "Uphold and take down listing / hide review" : "Dismiss report")
                      + " #"
                      + r.number("id")
                      + "?")) {
                service.resolveReport(session, r.number("id"), uphold, note);
                grid.reload();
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
    g.filter("action");
    content.getChildren().add(g.node);
  }
}
