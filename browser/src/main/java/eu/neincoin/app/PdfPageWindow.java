package eu.neincoin.app;

final class PdfPageWindow {
    static final int MAX_RENDERED_PAGES = 3;

    private PdfPageWindow() {}

    static int firstVisible(long[] offsets, long[] heights, long scrollY, int viewportHeight) {
        if (offsets == null || heights == null || offsets.length == 0 || offsets.length != heights.length) return -1;
        long bottom = scrollY + Math.max(1, viewportHeight);
        for (int i = 0; i < offsets.length; i++) {
            if (offsets[i] + heights[i] > scrollY && offsets[i] < bottom) return i;
        }
        return scrollY < 0 ? 0 : offsets.length - 1;
    }

    static int lastVisible(long[] offsets, long[] heights, long scrollY, int viewportHeight) {
        int first = firstVisible(offsets, heights, scrollY, viewportHeight);
        if (first < 0) return -1;
        long bottom = scrollY + Math.max(1, viewportHeight);
        int last = first;
        for (int i = first + 1; i < offsets.length; i++) {
            if (offsets[i] >= bottom) break;
            last = i;
        }
        return last;
    }

    static int[] renderWindow(int firstVisible, int lastVisible, int pageCount) {
        if (pageCount <= 0 || firstVisible < 0 || lastVisible < firstVisible) return new int[0];
        firstVisible = Math.max(0, Math.min(pageCount - 1, firstVisible));
        lastVisible = Math.max(firstVisible, Math.min(pageCount - 1, lastVisible));
        int size = Math.min(MAX_RENDERED_PAGES, lastVisible - firstVisible + 1);
        int start = firstVisible;
        int end = lastVisible;
        while (size < MAX_RENDERED_PAGES && (start > 0 || end + 1 < pageCount)) {
            if (end + 1 < pageCount) { end++; size++; }
            if (size < MAX_RENDERED_PAGES && start > 0) { start--; size++; }
        }
        int[] pages = new int[size];
        for (int i = 0; i < size; i++) pages[i] = start + i;
        return pages;
    }
}
