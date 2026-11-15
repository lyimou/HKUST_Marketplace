package com.hkust.marketplace;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/** A private conversation with incoming bubbles on the left and outgoing bubbles on the right. */
final class ConversationPane extends VBox {
  private static final DateTimeFormatter TIME =
      DateTimeFormatter.ofPattern("dd MMM uuuu, HH:mm", Locale.ENGLISH)
          .withZone(ZoneId.of("Asia/Hong_Kong"));

  private final MarketplaceService service;
  private final MarketplaceService.Session session;
  private final String currentUsername;
  private final long threadId;
  private final Consumer<Throwable> onError;
  private final TextField search = new TextField();
  private final TextArea composer = new TextArea();
  private final VBox messageList = new VBox(12);
  private final ScrollPane history = new ScrollPane(messageList);
  private final Button send = new Button("Send message");

  /**
   * Build a listing-linked conversation while retaining searchable history and formal proposals.
   *
   * <pre>
   * Args:
   * - service: The authenticated marketplace API.
   * - session: The buyer or seller session that opened the conversation.
   * - currentUsername: The active account's username, used only for bubble alignment.
   * - threadId: The private conversation to load and send into.
   * - formalProposal: Opens the role-appropriate listing proposal or counter form.
   * - onError: Displays validation, authorization or storage errors to the user.
   *
   * Returns:
   * - A conversation component with loaded history and a multiline message composer.
   * </pre>
   */
  ConversationPane(
      MarketplaceService service,
      MarketplaceService.Session session,
      String currentUsername,
      long threadId,
      Runnable formalProposal,
      Consumer<Throwable> onError) {
    super(12);
    this.service = Objects.requireNonNull(service);
    this.session = Objects.requireNonNull(session);
    this.currentUsername = Objects.requireNonNull(currentUsername);
    this.threadId = threadId;
    this.onError = Objects.requireNonNull(onError);
    Objects.requireNonNull(formalProposal);
    getStyleClass().add("conversation-pane");

    search.setPromptText("Search messages in this conversation");
    HBox.setHgrow(search, Priority.ALWAYS);
    Button find = new Button("Search");
    Button refresh = new Button("Refresh");
    Button clear = new Button("Clear search");
    find.setOnAction(event -> refresh());
    refresh.setOnAction(event -> refresh());
    search.setOnAction(event -> refresh());
    clear.setOnAction(
        event -> {
          search.clear();
          refresh();
        });
    HBox tools = new HBox(8, search, find, refresh, clear);
    tools.setAlignment(Pos.CENTER_LEFT);

    messageList.setPadding(new Insets(14));
    messageList.getStyleClass().add("conversation-history");
    history.setFitToWidth(true);
    history.setPrefViewportHeight(390);
    history.setMinHeight(220);
    history.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
    VBox.setVgrow(history, Priority.ALWAYS);

    composer.setPromptText("Write a message");
    composer.setWrapText(true);
    composer.setPrefRowCount(3);
    composer.setMaxHeight(140);
    composer.setOnKeyPressed(
        event -> {
          if (event.isControlDown() && event.getCode() == KeyCode.ENTER) {
            event.consume();
            sendMessage();
          }
        });
    send.getStyleClass().add("primary");
    send.setOnAction(event -> sendMessage());
    Button proposal = new Button("Formal offer / counter");
    proposal.setOnAction(
        event -> {
          try {
            formalProposal.run();
          } catch (RuntimeException error) {
            onError.accept(error);
          }
        });
    Label hint =
        new Label(
            "Ctrl+Enter to send · Messages are visible only to this conversation's participants.");
    hint.setWrapText(true);
    hint.getStyleClass().add("conversation-hint");
    getChildren().addAll(tools, history, composer, new HBox(10, send, proposal), hint);
    refresh();
  }

  /** Reload only the authorized thread, keeping the current search and chronological ordering. */
  void refresh() {
    try {
      List<MessageView> messages =
          messageViews(
              service.messages(session, threadId, search.getText().strip()), currentUsername);
      messageList.getChildren().clear();
      if (messages.isEmpty()) {
        Label empty =
            new Label(
                search.getText().isBlank()
                    ? "No messages yet. Start the conversation below."
                    : "No matching messages. Clear the search to see the full conversation.");
        empty.setWrapText(true);
        empty.getStyleClass().add("conversation-empty");
        messageList.getChildren().add(empty);
      } else {
        for (MessageView message : messages) messageList.getChildren().add(bubble(message));
      }
      if (search.getText().isBlank()) history.setVvalue(1);
    } catch (RuntimeException error) {
      onError.accept(error);
    }
  }

  private HBox bubble(MessageView message) {
    Label metadata = new Label(message.sender() + " · " + message.time());
    metadata.setWrapText(true);
    metadata.getStyleClass().add("message-metadata");
    Label body = new Label(message.content());
    body.setWrapText(true);
    body.setMaxWidth(Double.MAX_VALUE);
    body.getStyleClass().add("message-content");
    VBox bubble = new VBox(5, metadata, body);
    bubble.setPadding(new Insets(10, 14, 10, 14));
    bubble
        .getStyleClass()
        .addAll("message-bubble", message.outgoing() ? "message-outgoing" : "message-incoming");
    if (message.proposal()) bubble.getStyleClass().add("message-proposal");
    bubble.maxWidthProperty().bind(messageList.widthProperty().multiply(0.78));
    HBox row = new HBox(bubble);
    row.setAlignment(message.alignment());
    row.getStyleClass().add("message-row");
    return row;
  }

  private void sendMessage() {
    send.setDisable(true);
    try {
      service.sendMessage(
          session, threadId, composer.getText().strip(), UUID.randomUUID().toString());
      composer.clear();
      search.clear();
      refresh();
    } catch (RuntimeException error) {
      onError.accept(error);
    } finally {
      send.setDisable(false);
    }
  }

  /** Presentation data deliberately contains no database message ID or raw message-kind text. */
  record MessageView(
      String sender, String time, String content, boolean outgoing, boolean proposal) {
    Pos alignment() {
      return outgoing ? Pos.CENTER_RIGHT : Pos.CENTER_LEFT;
    }
  }

  /**
   * Project retained message rows into user-facing bubble content.
   *
   * <pre>
   * Args:
   * - rows: Authorized messages in chronological order.
   * - currentUsername: Account whose messages belong on the right.
   *
   * Returns:
   * - Immutable presentation records with sender, English time, body and layout information.
   * </pre>
   */
  static List<MessageView> messageViews(List<Row> rows, String currentUsername) {
    return rows.stream()
        .map(
            row -> {
              boolean outgoing = row.text("sender").equalsIgnoreCase(currentUsername);
              return new MessageView(
                  outgoing ? "You" : row.text("sender"),
                  TIME.format(Instant.ofEpochSecond(row.number("created_at"))),
                  MessagePresentation.conversation(row),
                  outgoing,
                  row.is("kind", "FORMAL_OFFER"));
            })
        .toList();
  }
}
