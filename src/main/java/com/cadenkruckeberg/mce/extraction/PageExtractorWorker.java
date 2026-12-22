package com.cadenkruckeberg.mce.extraction;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;

import org.apache.pdfbox.pdmodel.PDDocument;

import technology.tabula.ObjectExtractor;
import technology.tabula.Page;
import technology.tabula.RectangularTextContainer;
import technology.tabula.Table;
import technology.tabula.extractors.BasicExtractionAlgorithm;

/**
 * Extracts the contents of a single PDF page.
 * <p>
 * Each worker loads the PDF, extracts the page's raw text using PDFBox,
 * extracts tabular data using Tabula, and returns the results as an
 * {@link ExtractedPdfPage}. Instances are intended to be executed by an
 * {@link java.util.concurrent.ExecutorService}.
 */
public class PageExtractorWorker implements Callable<ExtractedPdfPage> {
  private final byte[] pdfBytes;
  private final int pageNumber;
  private final List<Float> columns;

  /**
   * Creates a worker for extracting a single page of a PDF.
   *
   * @param pdfBytes   the PDF document bytes
   * @param pageNumber the one-based page number to extract
   * @param columns    the column boundaries used for table extraction
   */
  public PageExtractorWorker(byte[] pdfBytes, int pageNumber, List<Float> columns) {
    this.pdfBytes = pdfBytes;
    this.pageNumber = pageNumber;
    this.columns = columns;
  }

  /**
   * Extracts the page's text and table data.
   *
   * @return the extracted contents of the page
   * @throws IOException if extraction fails
   */
  @Override
  public ExtractedPdfPage call() throws IOException {
    List<List<String>> tabularData = new ArrayList<>();
    String rawText = "";

    try (PDDocument threadDoc = PDDocument.load(pdfBytes);
        ObjectExtractor extractor = new ObjectExtractor(threadDoc)) {

      // We use a custom stripper here because in the DIR reports from terms 1066 to
      // 1104, there is overlapping text that PDFBox fails to separate. It also
      // records U+FFFC and U+FFFD positions while producing raw text, and those
      // positions are used to patch Tabula's page text. The returned raw text string
      // is still only used for page-wide information; the recorded positions are what
      // affect table extraction.
      PositionBasedTextStripper stripper = new PositionBasedTextStripper();

      stripper.setStartPage(pageNumber);
      stripper.setEndPage(pageNumber);
      stripper.setSortByPosition(true);
      rawText = stripper.getText(threadDoc);

      Page tabulaPage = ReplacementCharacterPagePatcher.add(
          extractor.extract(pageNumber),
          stripper.getReplacementCharacters());
      BasicExtractionAlgorithm algorithm = new BasicExtractionAlgorithm();
      List<Table> tables = (List<Table>) algorithm.extract(tabulaPage, columns);

      if (tables != null && !tables.isEmpty()) {
        for (List<RectangularTextContainer> row : tables.get(0).getRows()) {
          List<String> cells = new ArrayList<>();
          for (RectangularTextContainer cell : row) {
            cells.add(cell.getText() != null ? cell.getText() : "");
          }
          tabularData.add(cells);
        }
      }
    }
    return new ExtractedPdfPage(tabularData, rawText);
  }
}
