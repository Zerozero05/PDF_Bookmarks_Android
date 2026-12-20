package cn.local.pdfbookmarks;

import static org.junit.Assert.*;

import org.junit.Test;

public class PickerRequestTest {
    @Test public void ignoresLateResultsAfterCancelEvenIfSameKindReopened() {
        for (int kind=1; kind<=7; kind++) {
            int old = PickerRequest.code(1,kind);
            int current = PickerRequest.code(PickerRequest.next(1),kind);
            assertFalse(PickerRequest.matches(old,0));
            assertFalse(PickerRequest.matches(old,current));
            assertFalse(PickerRequest.matches(current,old));
            assertTrue(PickerRequest.matches(current,current));
            assertEquals(kind,PickerRequest.kind(current));
            assertEquals(kind,PickerRequest.kind(kind));
        }
        assertFalse(PickerRequest.matches(0,0));
    }

    @Test public void codesFitFrameworkAndCannotMatchUpdateRequest() {
        int counter = 0;
        for (int pass=0; pass<4097; pass++) {
            counter = PickerRequest.next(counter);
            for (int kind=1; kind<=7; kind++) {
                int code = PickerRequest.code(counter,kind);
                assertTrue(code>0 && code<65536);
                assertNotEquals(1001,code);
                assertEquals(kind,PickerRequest.kind(code));
            }
        }
        assertEquals(2,counter);
    }

    @Test public void onlyUsesTheSamePathSubmittedByTheUserAfterGrant() {
        String path="/享做笔记/note/文件.pdf";
        assertTrue(PickerRequest.resumePath(1,1,path,path));
        assertTrue(PickerRequest.resumePath(2,2,"test.json","test.json"));
        assertFalse(PickerRequest.resumePath(0,0,path,path));
        assertFalse(PickerRequest.resumePath(0,1,path,path));
        assertFalse(PickerRequest.resumePath(1,2,path,path));
        assertFalse(PickerRequest.resumePath(1,1,path,"/其他/文件.pdf"));
        assertFalse(PickerRequest.resumePath(1,1,"  ","  "));
    }
}
