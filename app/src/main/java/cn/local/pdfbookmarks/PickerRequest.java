package cn.local.pdfbookmarks;

/** A per-launch id in the Android request code prevents stale results after Back or relaunch. */
final class PickerRequest {
    private PickerRequest() { }

    // Keep the request within 16 bits. The original plain kinds are still valid on state restoration.
    static int next(int sequence) { return sequence >= 4095 ? 1 : sequence + 1; }
    static int code(int sequence, int kind) { return (sequence << 4) | kind; }
    static int kind(int code) { return code & 15; }
    static boolean matches(int returned, int pending) { return pending != 0 && returned == pending; }

    static boolean resumePath(int submitted, int editing, String submittedText, String currentText) {
        return submitted!=0 && submitted==editing && !submittedText.trim().isEmpty() && submittedText.equals(currentText);
    }
}
