package com.hkust.marketplace;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import javafx.geometry.Pos;
import org.junit.jupiter.api.Test;

/** Bubble projection tests do not start another JavaFX toolkit or expose database identifiers. */
class ConversationPaneTest {
  private Row message(long id, String sender, String kind, String body) {
    Row row = new Row();
    row.put("id", id);
    row.put("sender", sender);
    row.put("kind", kind);
    row.put("content", body);
    row.put("created_at", Instant.parse("2026-11-12T06:15:00Z").getEpochSecond());
    return row;
  }

  @Test
  void placesIncomingOnTheLeftAndOwnMessagesOnTheRight() {
    var messages =
        ConversationPane.messageViews(
            List.of(
                message(91, "seller", "TEXT", "Is the library suitable?"),
                message(92, "Buyer", "TEXT", "Yes, thank you.")),
            "buyer");
    assertEquals("seller", messages.getFirst().sender());
    assertEquals(Pos.CENTER_LEFT, messages.getFirst().alignment());
    assertFalse(messages.getFirst().outgoing());
    assertEquals("You", messages.getLast().sender());
    assertEquals(Pos.CENTER_RIGHT, messages.getLast().alignment());
    assertTrue(messages.getLast().outgoing());
    assertEquals("12 Nov 2026, 14:15", messages.getFirst().time());
  }

  @Test
  void preservesTextAndFormalProposalSnapshotsWithoutRawIdOrKindFields() {
    String text = "HK$75\nMeet at the Library. 中文";
    var proposal =
        ConversationPane.messageViews(
                List.of(message(12345, "buyer", "FORMAL_OFFER", text)), "buyer")
            .getFirst();
    assertEquals(text, proposal.content());
    assertTrue(proposal.proposal());
    List<String> fields =
        Arrays.stream(ConversationPane.MessageView.class.getRecordComponents())
            .map(component -> component.getName())
            .toList();
    assertFalse(fields.contains("id"));
    assertFalse(fields.contains("kind"));
    assertEquals("You", proposal.sender());
  }

  @Test
  void emptyConversationHasNoPresentationRecords() {
    assertTrue(ConversationPane.messageViews(List.of(), "buyer").isEmpty());
  }
}
