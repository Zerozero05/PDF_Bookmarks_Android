package cn.local.pdfbookmarks;

/** Navigation never starts a write. The save screen still uses the existing confirmation dialogs. */
final class WorkspaceFlow {
    static final int FILES = 0, REVIEW = 1, SAVE = 2;
    enum Action {
        WAIT, RECOVERY, OPEN, READ, FILES, REVIEW, SETTINGS, SYNC, SAVE_READY, REPLACE, COPY, BLOCKED
    }

    private WorkspaceFlow() { }

    static Action primary(int screen, boolean locked, boolean pending, boolean exported,
                          boolean parsed, boolean stale, boolean confirmed, boolean syncOnly,
                          boolean prepared, boolean overwrite, boolean disallowReplacement) {
        if (locked) return Action.WAIT;
        if (pending) return Action.RECOVERY;
        if (exported && !confirmed && screen == SAVE) return Action.OPEN;
        if (screen == REVIEW && !parsed) return Action.FILES;
        if (!parsed || stale) return Action.READ;
        if (screen == FILES) return Action.REVIEW;
        if (screen == REVIEW) return Action.SETTINGS;
        if (disallowReplacement && !syncOnly) return Action.BLOCKED;
        if (!confirmed) return Action.REVIEW;
        if (syncOnly) return Action.SYNC;
        if (prepared) return Action.SAVE_READY;
        return overwrite ? Action.REPLACE : Action.COPY;
    }
}
