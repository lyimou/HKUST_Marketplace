package com.hkust.marketplace;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ExportsRegressionTest {
  @TempDir Path temp;

  @Test
  void protectsFormulaPrefixesEvenWithNewlinesAndLeadingWhitespace() throws Exception {
    List<String> inputs =
        List.of(
            "=1+1\nnext",
            "  +1+1\nnext",
            "\u00a0@SUM(A1:A2)",
            " \t=1+1",
            "\rtext",
            "\ntext",
            "  -10\r\nnext");
    List<Row> rows = new ArrayList<>();
    for (String input : inputs) {
      Row row = new Row();
      row.put("value", input);
      rows.add(row);
    }
    Path csv = temp.resolve("formula-prefixes.csv");
    Exports.write(csv, "Formula prefixes", rows, "value");
    String actual = Files.readString(csv);
    for (String input : inputs)
      assertTrue(actual.contains("\"'" + input + "\""), "Unprotected input: " + input);
  }

  @Test
  void ordinaryMultilineAndWhitespaceCellsRetainTheirContents() throws Exception {
    Row row = new Row();
    row.put("plain", "A normal note\n=not a formula in a new cell");
    row.put("empty", "");
    row.put("spaces", "  \u00a0 ");
    Path csv = temp.resolve("plain.csv");
    Exports.write(csv, "Plain", List.of(row), "plain", "empty", "spaces");
    assertEquals(
        "\ufeffplain,empty,spaces\r\n\"A normal note\n=not a formula in a new cell\",\"\",\"  \u00a0 \"\r\n",
        Files.readString(csv));
  }

  @Test
  void wideTextFitsTheMeasuredWidthWithoutLosingContentOrSplittingSurrogates() {
    Graphics2D graphics = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB).createGraphics();
    try {
      graphics.setFont(new Font("Dialog", Font.PLAIN, 23));
      FontMetrics metrics = graphics.getFontMetrics();
      for (String text :
          List.of(
              "W".repeat(100),
              "\u5546\u54c1\u8be6\u60c5".repeat(100),
              "\ud83d\ude00W".repeat(80))) {
        List<String> lines = Exports.wrapText(text, metrics, 1120);
        assertTrue(lines.size() > 1);
        assertEquals(text, String.join("", lines));
        for (String line : lines) {
          assertTrue(metrics.stringWidth(line) <= 1120, "Line exceeds report width");
          assertFalse(Character.isLowSurrogate(line.charAt(0)));
          assertFalse(Character.isHighSurrogate(line.charAt(line.length() - 1)));
        }
      }
    } finally {
      graphics.dispose();
    }
  }

  @Test
  void wrappingPrefersWordBoundariesAndKeepsExplicitEmptyLines() {
    Graphics2D graphics = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB).createGraphics();
    try {
      graphics.setFont(new Font("Dialog", Font.PLAIN, 23));
      FontMetrics metrics = graphics.getFontMetrics();
      String text = "one two three four";
      List<String> lines = Exports.wrapText(text, metrics, metrics.stringWidth("one two "));
      assertEquals("one two ", lines.getFirst());
      assertEquals(text, String.join("", lines));
      assertEquals(
          List.of("first", "", "last", ""), Exports.wrapText("first\n\nlast\n", metrics, 1120));
      assertEquals(List.of(""), Exports.wrapText("", metrics, 1120));
      assertThrows(IllegalArgumentException.class, () -> Exports.wrapText("text", metrics, 0));
      assertThrows(IllegalArgumentException.class, () -> Exports.wrapText("W", metrics, 1));
    } finally {
      graphics.dispose();
    }
  }

  @Test
  void longReportTitlesAndFieldsStayInsideThePdfImageMargins() throws Exception {
    Row row = new Row();
    row.put("title", "W".repeat(100));
    row.put("description", "\u5546\u54c1\u8be6\u60c5".repeat(100));
    Path pdf = temp.resolve("wide-text.pdf");
    Exports.write(pdf, "W".repeat(100), List.of(row), "title", "description");
    try (var document = Loader.loadPDF(pdf.toFile())) {
      assertTrue(document.getNumberOfPages() >= 1);
      for (var page : document.getPages()) {
        boolean foundImage = false;
        for (var name : page.getResources().getXObjectNames()) {
          if (page.getResources().getXObject(name) instanceof PDImageXObject image) {
            foundImage = true;
            BufferedImage pixels = image.getImage();
            assertEquals(1240, pixels.getWidth());
            for (int x = 1184; x < pixels.getWidth(); x++)
              for (int y = 0; y < pixels.getHeight(); y++)
                assertEquals(0xffffff, pixels.getRGB(x, y) & 0xffffff, "Text escaped right margin");
          }
        }
        assertTrue(foundImage);
      }
    }
  }
}
