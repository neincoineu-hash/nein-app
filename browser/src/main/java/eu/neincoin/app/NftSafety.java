package eu.neincoin.app;

import java.util.Locale;

final class NftSafety {
    private NftSafety() {}

    static boolean isSuspicious(SolanaNfts.NftAsset asset) {
        if (asset == null || SolanaNfts.GENESIS_ID.equals(asset.id)) return false;
        String text = (asset.name + " " + asset.description + " " + asset.jsonUri)
                .toLowerCase(Locale.ROOT);
        if (text.contains("claim") || text.contains("airdrop") || text.contains("gift")
                || text.contains("reward") || text.contains("free")) return true;
        return asset.name.trim().startsWith("$");
    }
}
