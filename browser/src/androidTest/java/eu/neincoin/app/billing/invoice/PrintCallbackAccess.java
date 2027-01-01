package android.print;

public final class PrintCallbackAccess {
    private PrintCallbackAccess() {}

    public static PrintDocumentAdapter.LayoutResultCallback layout() {
        return new PrintDocumentAdapter.LayoutResultCallback() {
            @Override public void onLayoutFinished(PrintDocumentInfo info, boolean changed) {}
            @Override public void onLayoutFailed(CharSequence error) {}
            @Override public void onLayoutCancelled() {}
        };
    }

    public static PrintDocumentAdapter.WriteResultCallback write() {
        return new PrintDocumentAdapter.WriteResultCallback() {
            @Override public void onWriteFinished(PageRange[] pages) {}
            @Override public void onWriteFailed(CharSequence error) {}
            @Override public void onWriteCancelled() {}
        };
    }
}
