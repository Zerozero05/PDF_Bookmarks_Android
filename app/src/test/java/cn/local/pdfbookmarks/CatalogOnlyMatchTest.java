package cn.local.pdfbookmarks;

import java.util.Arrays;
import org.junit.Test;
import static org.junit.Assert.*;

/** 仅同步入口必须拒绝损坏或不同的现有PDF书签，不能让界面崩溃或跳过生成。 */
public class CatalogOnlyMatchTest {
    private boolean matches(TocParser.Row existing, TocParser.Row requested) {
        return DirectoryDiff.sameRows(Arrays.asList(existing), Arrays.asList(requested));
    }

    @Test public void missingExistingTitleIsRejectedWithoutCrashing() {
        assertFalse(matches(new TocParser.Row(1, null, null, 12), new TocParser.Row(1, "第一章", null, 12)));
    }

    @Test public void differentPageOrLevelCannotBypassPdfGeneration() {
        TocParser.Row expected = new TocParser.Row(1, "第一章", null, 12);
        assertFalse(matches(new TocParser.Row(1, "第一章", null, 11), expected));
        assertFalse(matches(new TocParser.Row(2, "第一章", null, 12), expected));
        assertTrue(matches(new TocParser.Row(1, "第一章", 1, 12), expected));
    }
}
