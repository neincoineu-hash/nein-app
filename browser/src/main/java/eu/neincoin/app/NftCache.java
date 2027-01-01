package eu.neincoin.app;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;

final class NftCache {
    private static final int MAX_PAGE_BYTES = 4 * 1024 * 1024;
    private static final Object LOCK = new Object();

    private NftCache() {}

    static final class Entry {
        final ArrayList<SolanaNfts.NftAsset> items;
        final int total;
        final int nextPage;
        final boolean hasMore;

        Entry(ArrayList<SolanaNfts.NftAsset> items, int total, int nextPage, boolean hasMore) {
            this.items = items;
            this.total = total;
            this.nextPage = nextPage;
            this.hasMore = hasMore;
        }
    }

    static Entry load(Context context, String owner) {
        synchronized (LOCK) {
            try {
                File file = pageFile(context, owner, 1);
                if (!file.isFile() || file.length() > MAX_PAGE_BYTES) return null;
                String value = new String(read(file), StandardCharsets.UTF_8);
                JSONObject root = new JSONObject(value);
                int page = root.getInt("page");
                int total = root.getInt("total");
                boolean hasMore = root.getBoolean("hasMore");
                ArrayList<SolanaNfts.NftAsset> items = new ArrayList<>();
                JSONArray entries = root.getJSONArray("items");
                for (int index = 0; index < entries.length(); index++) {
                    JSONObject item = entries.getJSONObject(index);
                    ArrayList<String> attributes = new ArrayList<>();
                    JSONArray attributeValues = item.optJSONArray("attributes");
                    if (attributeValues != null) {
                        for (int attribute = 0; attribute < attributeValues.length(); attribute++) {
                            attributes.add(attributeValues.getString(attribute));
                        }
                    }
                    items.add(new SolanaNfts.NftAsset(item.getString("id"),
                            item.optString("name"), item.optString("description"),
                            item.optString("imageUrl"), item.optString("videoUrl"),
                            item.optString("collection"), item.getString("interfaceName"),
                            item.optBoolean("compressed"), attributes, item.optString("owner"),
                            item.optString("jsonUri")));
                }
                return new Entry(items, total, page + 1, hasMore);
            } catch (IOException | JSONException | RuntimeException error) {
                return null;
            }
        }
    }

    static Entry loadPage(Context context, String owner, int page) {
        synchronized (LOCK) {
            try {
                File file = pageFile(context, owner, page);
                if (!file.isFile() || file.length() > MAX_PAGE_BYTES) return null;
                JSONObject root = new JSONObject(new String(read(file), StandardCharsets.UTF_8));
                JSONArray entries = root.getJSONArray("items");
                ArrayList<SolanaNfts.NftAsset> items = new ArrayList<>();
                for (int index = 0; index < entries.length(); index++) {
                    JSONObject item = entries.getJSONObject(index);
                    ArrayList<String> attributes = new ArrayList<>();
                    JSONArray attributeValues = item.optJSONArray("attributes");
                    if (attributeValues != null) {
                        for (int attribute = 0; attribute < attributeValues.length(); attribute++) {
                            attributes.add(attributeValues.getString(attribute));
                        }
                    }
                    items.add(new SolanaNfts.NftAsset(item.getString("id"),
                            item.optString("name"), item.optString("description"),
                            item.optString("imageUrl"), item.optString("videoUrl"),
                            item.optString("collection"), item.getString("interfaceName"),
                            item.optBoolean("compressed"), attributes, item.optString("owner"),
                            item.optString("jsonUri")));
                }
                return new Entry(items, root.getInt("total"), page + 1,
                        root.getBoolean("hasMore"));
            } catch (IOException | JSONException | RuntimeException error) {
                return null;
            }
        }
    }

    static int cachedTotal(Context context, String owner) {
        Entry entry = load(context, owner);
        return entry == null ? -1 : entry.total;
    }

    static void save(Context context, String owner, SolanaNfts.Page page) throws IOException {
        synchronized (LOCK) {
            try {
                JSONObject root = new JSONObject();
                root.put("page", page.page);
                root.put("total", page.total);
                root.put("hasMore", page.hasMore);
                root.put("savedAt", System.currentTimeMillis());
                JSONArray entries = new JSONArray();
                for (SolanaNfts.NftAsset asset : page.items) {
                    JSONObject item = new JSONObject();
                    item.put("id", asset.id);
                    item.put("name", asset.name);
                    item.put("description", asset.description);
                    item.put("imageUrl", asset.imageUrl);
                    item.put("videoUrl", asset.videoUrl);
                    item.put("collection", asset.collection);
                    item.put("interfaceName", asset.interfaceName);
                    item.put("compressed", asset.compressed);
                    item.put("owner", asset.owner);
                    item.put("jsonUri", asset.jsonUri);
                    item.put("attributes", new JSONArray(asset.attributes));
                    entries.put(item);
                }
                root.put("items", entries);
                byte[] data = root.toString().getBytes(StandardCharsets.UTF_8);
                if (data.length > MAX_PAGE_BYTES) throw new IOException("NFT cache page too large");
                File target = pageFile(context, owner, page.page);
                File parent = target.getParentFile();
                if (!parent.isDirectory() && !parent.mkdirs()) throw new IOException("NFT cache unavailable");
                File temporary = new File(parent, target.getName() + ".tmp");
                try (FileOutputStream output = new FileOutputStream(temporary)) {
                    output.write(data);
                    output.getFD().sync();
                }
                if (target.exists() && !target.delete()) throw new IOException("Cannot replace NFT cache");
                if (!temporary.renameTo(target)) throw new IOException("Cannot store NFT cache");
                if (page.page == 1) {
                    File[] oldPages = parent.listFiles((directory, name) ->
                            name.startsWith(ownerKey(owner) + "-page") && !name.equals(target.getName()));
                    if (oldPages != null) {
                        for (File old : oldPages) old.delete();
                    }
                }
            } catch (JSONException error) {
                throw new IOException("Cannot serialize NFT cache", error);
            }
        }
    }

    static void clear(Context context, String owner) {
        synchronized (LOCK) {
            File directory = new File(context.getCacheDir(), "nft-gallery-v1");
            File[] files = directory.listFiles((dir, name) -> name.startsWith(ownerKey(owner) + "-page"));
            if (files != null) {
                for (File file : files) file.delete();
            }
        }
    }

    static long size(Context context) {
        synchronized (LOCK) {
            long total = 0;
            File directory = new File(context.getCacheDir(), "nft-gallery-v1");
            File[] files = directory.listFiles();
            if (files != null) {
                for (File file : files) {
                    if (file.isFile()) total += file.length();
                }
            }
            return total;
        }
    }

    static long lastSavedAt(Context context) {
        synchronized (LOCK) {
            long newest = 0;
            File directory = new File(context.getCacheDir(), "nft-gallery-v1");
            File[] files = directory.listFiles((dir, name) -> name.endsWith(".json"));
            if (files != null) {
                for (File file : files) {
                    if (!file.isFile() || file.length() > MAX_PAGE_BYTES) continue;
                    try {
                        JSONObject root = new JSONObject(new String(read(file), StandardCharsets.UTF_8));
                        newest = Math.max(newest, root.getLong("savedAt"));
                    } catch (IOException | JSONException | RuntimeException ignored) {
                    }
                }
            }
            return newest;
        }
    }

    static void clearAll(Context context) {
        synchronized (LOCK) {
            File directory = new File(context.getCacheDir(), "nft-gallery-v1");
            File[] files = directory.listFiles((dir, name) ->
                    name.endsWith(".json") || name.endsWith(".tmp"));
            if (files != null) {
                for (File file : files) {
                    if (file.isFile()) file.delete();
                }
            }
        }
    }

    private static File pageFile(Context context, String owner, int page) {
        return new File(new File(context.getCacheDir(), "nft-gallery-v1"),
                ownerKey(owner) + "-page" + page + ".json");
    }

    private static String ownerKey(String owner) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(owner.getBytes(StandardCharsets.UTF_8));
            StringBuilder value = new StringBuilder();
            for (byte item : digest) value.append(String.format("%02x", item & 255));
            return value.toString();
        } catch (Exception error) {
            throw new IllegalStateException(error);
        }
    }

    private static byte[] read(File file) throws IOException {
        try (FileInputStream input = new FileInputStream(file);
             java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = input.read(buffer)) != -1) output.write(buffer, 0, read);
            return output.toByteArray();
        }
    }
}
