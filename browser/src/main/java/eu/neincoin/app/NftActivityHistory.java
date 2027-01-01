package eu.neincoin.app;

import java.util.ArrayList;

final class NftActivityHistory {
    final ArrayList<MagicEdenApi.Activity> items = new ArrayList<>();
    int nextOffset;
    boolean hasMore = true;

    void reset() {
        items.clear();
        nextOffset = 0;
        hasMore = true;
    }

    void apply(MagicEdenApi.ActivityPage page, boolean reset) {
        ArrayList<MagicEdenApi.Activity> merged = MagicEdenApi.mergeActivities(
                reset ? new ArrayList<>() : items, page.items);
        items.clear();
        items.addAll(merged);
        nextOffset = page.nextOffset;
        hasMore = page.hasMore;
    }
}
