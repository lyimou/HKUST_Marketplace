package com.hkust.marketplace;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.*;
import java.util.zip.ZipFile;
import javax.imageio.ImageIO;
import org.apache.pdfbox.Loader;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

class ExportsAndPhotosTest {
  @TempDir Path temp;

  @Test
  void csvProtectsFormulaAndEscapesMultiline() throws Exception {
    Row row = new Row();
    row.put("title", "=SUM(A1:A2)");
    row.put("comment", "quoted \"value\"\nsecond line UTF8");
    Path csv = temp.resolve("report.csv");
    Exports.write(csv, "Report", List.of(row), "title", "comment");
    String result = Files.readString(csv);
    assertTrue(result.contains("'=SUM"));
    assertTrue(result.contains("\"\"value\"\""));
    assertTrue(result.contains("UTF8"));
  }

  @Test
  void xlsxUsesInlineStringsNotFormulas() throws Exception {
    Row row = new Row();
    row.put("title", "=HYPERLINK(\"bad\") UTF8 & <");
    Path path = temp.resolve("report.xlsx");
    Exports.write(path, "Report", List.of(row), "title");
    try (var zip = new ZipFile(path.toFile())) {
      assertNotNull(zip.getEntry("xl/workbook.xml"));
      String sheet =
          new String(
              zip.getInputStream(zip.getEntry("xl/worksheets/sheet1.xml")).readAllBytes(),
              java.nio.charset.StandardCharsets.UTF_8);
      assertTrue(sheet.contains("inlineStr"));
      assertTrue(sheet.contains("&amp;"));
      assertFalse(sheet.contains("<f>"));
    }
  }

  @Test
  void pdfPaginatesAndOpens() throws Exception {
    List<Row> rows = new ArrayList<>();
    for (int i = 0; i < 70; i++) {
      Row r = new Row();
      r.put("title", "Campus item " + i + " UTF8");
      r.put("status", "COMPLETED");
      rows.add(r);
    }
    Path path = temp.resolve("report.pdf");
    Exports.write(path, "Buyer history", rows, "title", "status");
    try (var doc = Loader.loadPDF(path.toFile())) {
      assertTrue(doc.getNumberOfPages() > 1);
      assertEquals(595, Math.round(doc.getPage(0).getMediaBox().getWidth()));
    }
  }

  @Test
  void validatesActualImageBytesAndLimit() throws Exception {
    Path png = temp.resolve("image.png");
    ImageIO.write(new BufferedImage(20, 20, BufferedImage.TYPE_INT_RGB), "png", png.toFile());
    String photo = Photos.load(png);
    assertDoesNotThrow(() -> Photos.validate(photo));
    assertThrows(
        IllegalArgumentException.class,
        () -> Photos.validate(Base64.getEncoder().encodeToString("not a photo".getBytes())));
    assertThrows(IllegalArgumentException.class, () -> Photos.validate("A".repeat(7_000_001)));
    Path bad = temp.resolve("fake.jpg");
    Files.writeString(bad, "text");
    assertThrows(IllegalArgumentException.class, () -> Photos.load(bad));
  }
}
