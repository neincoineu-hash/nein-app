package eu.neincoin.app;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

final class NftAssetSorter {
    static final int NAME = 0;
    static final int COLLECTION = 1;
    static final int FIRST_SEEN = 2;

    interface FirstSeen {
        long timestamp(String assetId);
    }

    private NftAssetSorter() {}

    static ArrayList<SolanaNfts.NftAsset> sorted(Iterable<SolanaNfts.NftAsset> source, int mode,
            FirstSeen firstSeen, Collator collator) {
        ArrayList<SolanaNfts.NftAsset> result = new ArrayList<>();
        if (source != null) {
            for (SolanaNfts.NftAsset asset : source) {
                if (asset != null) result.add(asset);
            }
        }
        Collator text = collator == null ? Collator.getInstance() : collator;
        Comparator<SolanaNfts.NftAsset> comparator = (left, right) -> {
            int compared;
            if (mode == FIRST_SEEN) {
                compared = Long.compare(firstSeen.timestamp(left.id), firstSeen.timestamp(right.id));
            } else {
                String leftValue = mode == COLLECTION ? left.collection : left.name;
                String rightValue = mode == COLLECTION ? right.collection : right.name;
                compared = text.compare(safe(leftValue), safe(rightValue));
            }
            return compared != 0 ? compared : left.id.compareTo(right.id);
        };
        result.sort(comparator);
        return result;
    }

    static List<SolanaNfts.NftAsset> sortInPlace(List<SolanaNfts.NftAsset> assets, int mode,
            FirstSeen firstSeen, Collator collator) {
        ArrayList<SolanaNfts.NftAsset> ordered = sorted(assets, mode, firstSeen, collator);
        assets.clear();
        assets.addAll(ordered);
        return assets;
    }

    private static String safe(String value) {
        return value == null ? "" : value;
    }
}
