package com.cadenkruckeberg.mce.extraction;

import java.util.ArrayList;
import java.util.List;

import org.apache.pdfbox.text.TextPosition;

import technology.tabula.Page;
import technology.tabula.PageDims;
import technology.tabula.Rectangle;
import technology.tabula.RectangleSpatialIndex;
import technology.tabula.TextElement;
import technology.tabula.Utils;

/**
 * Restores U+FFFC and U+FFFD characters that Tabula omits while building page
 * text.
 *
 * Tabula 1.0.5 filters out Unicode SPECIALS characters, including U+FFFC and
 * U+FFFD, before creating text elements. PDFBox preserves those characters, so
 * {@link PositionBasedTextStripper} records their text positions and this class
 * converts them into Tabula text elements before table extraction.
 *
 * This uses only Tabula's public page and text-element types; no Tabula source
 * code is copied. The geometry follows the public TextElement coordinate model.
 */
final class ReplacementCharacterPagePatcher {

  private static final float ROUNDING_FACTOR = 100f;

  private ReplacementCharacterPagePatcher() {
  }

  /**
   * Returns a page containing all original text elements plus the supplied
   * replacement characters.
   *
   * The returned page has a rebuilt spatial index so both table extraction and
   * area queries see the restored characters.
   */
  @SuppressWarnings("deprecation")
  static Page add(Page page, List<TextPosition> positions) {
    if (positions == null || positions.isEmpty()) {
      return page;
    }

    List<TextElement> textElements = new ArrayList<>(page.getText());
    for (TextPosition position : positions) {
      textElements.add(toTextElement(position));
    }
    Utils.sort(textElements, Rectangle.ILL_DEFINED_ORDER);

    RectangleSpatialIndex<TextElement> index = new RectangleSpatialIndex<TextElement>();
    for (TextElement textElement : textElements) {
      index.add(textElement);
    }

    return Page.Builder.newInstance()
        .withPageDims(PageDims.of(page.getTop(), page.getLeft(), (float) page.getWidth(), (float) page.getHeight()))
        .withRotation(page.getRotation() == null ? 0 : page.getRotation())
        .withNumber(page.getPageNumber())
        .withPdPage(page.getPDPage())
        .withPdDocument(page.getPDDoc())
        .withTextElements(textElements)
        .withRulings(page.getUnprocessedRulings())
        .withMinCharWidth(minWidth(textElements))
        .withMinCharHeight(minHeight(textElements))
        .withIndex(index)
        .build();
  }

  private static TextElement toTextElement(TextPosition position) {
    float height = position.getHeightDir();

    return new TextElement(
        round(position.getYDirAdj() - height),
        round(position.getXDirAdj()),
        round(position.getWidthDirAdj()),
        round(height),
        position.getFont(),
        position.getFontSizeInPt(),
        position.getUnicode(),
        position.getWidthOfSpace(),
        position.getDir());
  }

  private static float minWidth(List<TextElement> textElements) {
    float min = Float.MAX_VALUE;
    for (TextElement textElement : textElements) {
      min = Math.min(min, (float) textElement.getWidth());
    }
    return min;
  }

  private static float minHeight(List<TextElement> textElements) {
    float min = Float.MAX_VALUE;
    for (TextElement textElement : textElements) {
      min = Math.min(min, (float) textElement.getHeight());
    }
    return min;
  }

  private static float round(float value) {
    return Math.round(value * ROUNDING_FACTOR) / ROUNDING_FACTOR;
  }
}
