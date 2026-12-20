package cn.local.pdfbookmarks;

import static cn.local.pdfbookmarks.WorkspaceFlow.*;
import static org.junit.Assert.*;

import org.junit.Test;

public class WorkspaceFlowTest {
    @Test public void navigationIsNeverAWriteEvenWithPreviouslyConfirmedRows() {
        for (boolean checked : new boolean[]{false,true}) {
            assertEquals(Action.REVIEW, primary(FILES,false,false,false,true,false,checked,false,true,true,false));
            assertEquals(Action.SETTINGS, primary(REVIEW,false,false,false,true,false,checked,false,true,true,false));
        }
        assertEquals(Action.REVIEW, primary(SAVE,false,false,false,true,false,false,false,true,true,false));
        assertEquals(Action.READ, primary(SAVE,false,false,false,true,true,true,false,true,true,false));
        assertEquals(Action.FILES, primary(REVIEW,false,false,false,false,false,true,false,false,true,false));
    }

    @Test public void finishedOrStaleDocumentsCannotAccidentallyRepeatAWrite() {
        for (boolean prepared : new boolean[]{true,false}) {
            assertEquals(Action.READ, primary(FILES,false,false,true,true,true,false,false,prepared,true,false));
            assertEquals(Action.OPEN, primary(SAVE,false,false,true,false,true,false,false,prepared,true,false));
            assertEquals(Action.FILES, primary(REVIEW,false,false,true,false,true,false,false,prepared,true,false));
            assertEquals(Action.READ, primary(REVIEW,false,false,true,true,true,false,false,prepared,true,false));
            assertEquals(Action.READ, primary(FILES,false,false,false,false,false,false,false,prepared,true,false));
        }
    }

    @Test public void onlyASaveDecisionCanReplaceOrExport() {
        assertEquals(Action.REPLACE, primary(SAVE,false,false,false,true,false,true,false,false,true,false));
        assertEquals(Action.COPY, primary(SAVE,false,false,false,true,false,true,false,false,false,false));
        assertEquals(Action.SAVE_READY, primary(SAVE,false,false,false,true,false,true,false,true,false,false));
        assertEquals(Action.OPEN, primary(SAVE,false,false,true,true,true,false,false,true,true,false));
    }

    @Test public void onlyConfirmedMatchingCatalogMayAvoidPdfReplacement() {
        assertEquals(Action.BLOCKED, primary(SAVE,false,false,false,true,false,true,false,false,true,true));
        assertEquals(Action.BLOCKED, primary(SAVE,false,false,false,true,false,true,false,true,false,true));
        assertEquals(Action.SYNC, primary(SAVE,false,false,false,true,false,true,true,false,true,true));
        assertEquals(Action.REVIEW, primary(SAVE,false,false,false,true,false,false,true,false,true,true));
    }

    @Test public void pendingAndInFlightWorkTakePriorityOnEveryScreen() {
        for (int screen : new int[]{FILES,REVIEW,SAVE}) {
            assertEquals(Action.WAIT, primary(screen,true,true,true,true,false,true,false,true,true,false));
            assertEquals(Action.RECOVERY, primary(screen,false,true,true,true,false,true,false,true,true,false));
            assertEquals(Action.RECOVERY, primary(screen,false,true,false,false,false,false,false,false,false,false));
        }
    }
}
