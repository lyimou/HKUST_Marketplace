package com.hkust.marketplace;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;

final class Exports {
  private static final Font PDF_FONT = new Font("Dialog", Font.PLAIN, 23);
  private static final int PDF_TEXT_WIDTH = 1120;

  /**
   * Write the freshly authorized, filtered projection to the selected report format.
   *
   * <pre>
   * Args:
   * - path: User-selected output destination.
   * - title: Report title and filter summary.
   * - rows: Only records returned by the authenticated service for current filters.
   * - columns: Exported field names in display order.
   *
   * Returns:
   * - No value; a complete CSV, XLSX or paginated PDF is written atomically.
   * </pre>
   */
  static void write(Path path, String title, List<Row> rows, String... columns) throws Exception {
    Path temp =
        Files.createTempFile(path.toAbsolutePath().getParent(), "marketplace-export-", ".tmp");
    try {
      String name = path.toString().toLowerCase();
      if (name.endsWith(".csv")) csv(temp, rows, columns);
      else if (name.endsWith(".xlsx")) xlsx(temp, rows, columns);
      else if (name.endsWith(".pdf")) pdf(temp, title, rows, columns);
      else throw new IllegalArgumentException("Choose .csv, .xlsx or .pdf.");
      Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING);
    } finally {
      Files.deleteIfExists(temp);
    }
  }

  private static String safe(String s) {
    int offset = 0;
    while (offset < s.length()) {
      int codePoint = s.codePointAt(offset);
      if (codePoint == '\t' || codePoint == '\r' || codePoint == '\n') return "'" + s;
      if (!Character.isWhitespace(codePoint) && !Character.isSpaceChar(codePoint)) break;
      offset += Character.charCount(codePoint);
    }
    return offset < s.length() && "=+@-".indexOf(s.codePointAt(offset)) >= 0 ? "'" + s : s;
  }

  private static void csv(Path path, List<Row> rows, String[] columns) throws IOException {
    try (var w = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
      w.write('\ufeff');
      w.write(String.join(",", columns) + "\r\n");
      for (Row row : rows) {
        List<String> values = new ArrayList<>();
        for (String col : columns)
          values.add("\"" + safe(row.text(col)).replace("\"", "\"\"") + "\"");
        w.write(String.join(",", values) + "\r\n");
      }
    }
  }

  private static String xml(String text) {
    return text.replaceAll("[\\x00-\\x08\\x0B\\x0C\\x0E-\\x1F]", "")
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;");
  }

  private static void entry(ZipOutputStream zip, String name, String content) throws IOException {
    zip.putNextEntry(new ZipEntry(name));
    zip.write(content.getBytes(StandardCharsets.UTF_8));
    zip.closeEntry();
  }

  private static void xlsx(Path path, List<Row> rows, String[] columns) throws IOException {
    try (var zip = new ZipOutputStream(Files.newOutputStream(path))) {
      entry(
          zip,
          "[Content_Types].xml",
          "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\"><Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/><Default Extension=\"xml\" ContentType=\"application/xml\"/><Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/><Override PartName=\"/xl/worksheets/sheet1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/></Types>");
      entry(
          zip,
          "_rels/.rels",
          "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/></Relationships>");
      entry(
          zip,
          "xl/workbook.xml",
          "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\"><sheets><sheet name=\"Report\" sheetId=\"1\" r:id=\"rId1\"/></sheets></workbook>");
      entry(
          zip,
          "xl/_rels/workbook.xml.rels",
          "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet1.xml\"/></Relationships>");
      StringBuilder sheet =
          new StringBuilder(
              "<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><sheetData>");
      List<List<String>> data = new ArrayList<>();
      data.add(Arrays.asList(columns));
      for (Row row : rows) data.add(Arrays.stream(columns).map(row::text).toList());
      for (List<String> values : data) {
        sheet.append("<row>");
        for (String v : values)
          sheet
              .append("<c t=\"inlineStr\"><is><t xml:space=\"preserve\">")
              .append(xml(v))
              .append("</t></is></c>");
        sheet.append("</row>");
      }
      sheet.append("</sheetData></worksheet>");
      entry(zip, "xl/worksheets/sheet1.xml", sheet.toString());
    }
  }

  /**
   * Wrap text to the actual report width, preserving whitespace and Unicode code points.
   *
   * <pre>
   * Args:
   * - text: Text whose explicit line breaks must be preserved.
   * - metrics: Metrics of the font used to draw the report.
   * - maxWidth: Maximum rendered width of each output line, in pixels.
   *
   * Returns:
   * - Lines that fit the available width, breaking at whitespace when possible.
   * </pre>
   *
   * @param text text to wrap
   * @param metrics metrics of the report font
   * @param maxWidth available line width in pixels
   * @return wrapped lines without discarded characters
   */
  static List<String> wrapText(String text, FontMetrics metrics, int maxWidth) {
    if (maxWidth <= 0) throw new IllegalArgumentException("Report width must be positive.");
    List<String> lines = new ArrayList<>();
    for (String paragraph : text.split("\\R", -1)) {
      if (paragraph.isEmpty()) {
        lines.add("");
        continue;
      }
      int start = 0;
      while (start < paragraph.length()) {
        int end = start;
        int whitespaceBreak = -1;
        while (end < paragraph.length()) {
          int codePoint = paragraph.codePointAt(end);
          int next = end + Character.charCount(codePoint);
          if (metrics.stringWidth(paragraph.substring(start, next)) > maxWidth) break;
          end = next;
          if (Character.isWhitespace(codePoint) || Character.isSpaceChar(codePoint))
            whitespaceBreak = end;
        }
        if (end == start)
          throw new IllegalArgumentException("Report width is smaller than one character.");
        if (end < paragraph.length() && whitespaceBreak > start) end = whitespaceBreak;
        lines.add(paragraph.substring(start, end));
        start = end;
      }
    }
    return lines;
  }

  private static void pdf(Path path, String title, List<Row> rows, String[] columns)
      throws IOException {
    List<String> paragraphs = new ArrayList<>();
    paragraphs.add(title);
    paragraphs.add(
        "Generated: " + java.time.ZonedDateTime.now(java.time.ZoneId.of("Asia/Hong_Kong")));
    paragraphs.add("Records: " + rows.size());
    paragraphs.add("");
    for (Row r : rows) {
      for (String col : columns) {
        paragraphs.add(col + ": " + r.text(col));
      }
      paragraphs.add("------------------------------------------------------------");
    }
    List<String> lines = new ArrayList<>();
    Graphics2D measurement = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB).createGraphics();
    try {
      measurement.setFont(PDF_FONT);
      for (String paragraph : paragraphs)
        lines.addAll(wrapText(paragraph, measurement.getFontMetrics(), PDF_TEXT_WIDTH));
    } finally {
      measurement.dispose();
    }
    try (PDDocument doc = new PDDocument()) {
      for (int start = 0; start < lines.size(); start += 42) {
        BufferedImage image = new BufferedImage(1240, 1754, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, 1240, 1754);
        g.setColor(new Color(20, 40, 65));
        g.setFont(PDF_FONT);
        g.setRenderingHint(
            RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        for (int i = start; i < Math.min(start + 42, lines.size()); i++)
          g.drawString(lines.get(i), 60, 90 + (i - start) * 37);
        g.drawString("Page " + (start / 42 + 1), 60, 1690);
        g.dispose();
        PDPage page = new PDPage(PDRectangle.A4);
        doc.addPage(page);
        try (PDPageContentStream stream = new PDPageContentStream(doc, page)) {
          stream.drawImage(
              LosslessFactory.createFromImage(doc, image),
              0,
              0,
              page.getMediaBox().getWidth(),
              page.getMediaBox().getHeight());
        }
      }
      doc.save(path.toFile());
    }
  }
}
