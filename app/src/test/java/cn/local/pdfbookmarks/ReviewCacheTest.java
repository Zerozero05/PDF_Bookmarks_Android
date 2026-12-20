package cn.local.pdfbookmarks;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class ReviewCacheTest {
    private static List<TocParser.Row> rows(int page) {
        return Collections.unmodifiableList(Arrays.asList(
                new TocParser.Row(1, "第一章", 1, 1), new TocParser.Row(2, "相同标题", 2, page),
                new TocParser.Row(1, "第二章", 3, 3), new TocParser.Row(2, "相同标题", 4, 4)));
    }

    @Test public void scrollingSelectionDoesNotRebuildOrMutateEarlierSnapshots() {
        DirectoryViewModel model = new DirectoryViewModel(rows(2));
        model.select(1);
        List<DirectoryViewModel.VisibleRow> first = model.visibleRows();
        model.select(3);
        List<DirectoryViewModel.VisibleRow> second = model.visibleRows();
        assertSame(first.get(0), second.get(0));
        assertTrue(first.get(1).selected);
        assertFalse(first.get(3).selected);
        assertFalse(second.get(1).selected);
        assertTrue(second.get(3).selected);
        assertThrows(UnsupportedOperationException.class, () -> first.remove(0));
    }

    @Test public void searchFoldResetAndPageAdjustmentInvalidateOnlyTheirInputs() {
        DirectoryViewModel model = new DirectoryViewModel(rows(2));
        model.topLevelOnly();
        assertEquals(2, model.visibleRows().size());
        model.setQuery("相同");
        assertEquals(2, model.matchCount());
        assertEquals(4, model.visibleRows().size());
        model.select(3);
        List<DirectoryViewModel.VisibleRow> old = model.visibleRows();
        model.updateRows(rows(11));
        assertEquals(11, model.visibleRows().get(1).row.pdfPage);
        assertEquals(2, old.get(1).row.pdfPage);
        assertTrue(model.visibleRows().get(3).selected);
        model.setQuery("第一章");
        assertEquals(1, model.matchCount());
        assertEquals(1, model.visibleRows().size());
        model.setQuery("");
        assertEquals(3, model.visibleRows().size());
        model.expandAll();
        assertEquals(4, model.visibleRows().size());
        model.toggle(2);
        assertEquals(3, model.visibleRows().size());
        model.revealSelected();
        assertEquals(4, model.visibleRows().size());
    }

    @Test public void matchingTitlesAndPagesAreInsufficientIfRowOrderHasChanged() {
        DirectoryDiff.Preview preview = new DirectoryDiff.Preview();
        TocParser.Row first = new TocParser.Row(1, "前言", null, 1);
        TocParser.Row second = new TocParser.Row(1, "正文", null, 5);
        List<TocParser.Row> original = Arrays.asList(first, second);
        assertFalse(preview.identical(original, Arrays.asList(second, first)));
        assertTrue(preview.identical(original, Arrays.asList(first, second)));
        assertFalse(preview.identical(original, Collections.singletonList(first)));
        assertFalse(preview.identical(rows(2), rows(3)));
        assertTrue(preview.identical(rows(2), rows(2)));
    }

    @Test public void pageChangesAndEitherDocumentSwitchInvalidateTheComparison() {
        DirectoryDiff.Preview preview = new DirectoryDiff.Preview();
        List<TocParser.Row> pdf = rows(2), toc = rows(2), edited = rows(3);
        DirectoryDiff.Summary first = preview.summary(pdf, toc);
        assertSame(first, preview.summary(pdf, toc));
        assertEquals(4, first.unchanged);
        DirectoryDiff.Summary second = preview.summary(pdf, edited);
        assertEquals(1, second.pageChanged);
        assertSame(second, preview.summary(pdf, edited));
        assertEquals(4, preview.summary(edited, edited).unchanged);
        assertEquals(1, preview.summary(edited, toc).pageChanged);
        assertEquals(4, first.unchanged);
    }
}
