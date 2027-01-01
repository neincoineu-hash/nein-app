package eu.neincoin.app;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;

final class SolanaNfts {
    static final String GENESIS_ID = "HTrFWYuYAQdiuHwJgbCdVhqNfZMkmiTUNpUH4qZs4MS8";
    private static final String ENDPOINT = "https://api.mainnet-beta.solana.com";
    private static final int PAGE_SIZE = 100;
    private static final int MAX_RESPONSE_BYTES = 4 * 1024 * 1024;
    private static final int MAX_METADATA_BYTES = 1024 * 1024;
    private static final int MAX_METADATA_FETCHES = 4;

    private SolanaNfts() {}

    static Page load(String owner, int page) throws IOException {
        if (!Base58.isSolanaAddress(owner)) throw new IllegalArgumentException("Invalid owner");
        if (page < 1) throw new IllegalArgumentException("Invalid page");
        try {
            JSONObject options = new JSONObject()
                    .put("showFungible", false)
                    .put("showCollectionMetadata", true);
            JSONObject params = new JSONObject()
                    .put("ownerAddress", owner)
                    .put("page", page)
                    .put("limit", PAGE_SIZE)
                    .put("options", options);
            Page parsed = parsePage(request("getAssetsByOwner", params), page);
            int fetches = 0;
            for (int index = 0; index < parsed.items.size() && fetches < MAX_METADATA_FETCHES; index++) {
                NftAsset asset = parsed.items.get(index);
                if (asset.jsonUri.isEmpty() || !asset.imageUrl.isEmpty()
                        && !asset.name.isEmpty() && !asset.description.isEmpty()) continue;
                fetches++;
                try {
                    parsed.items.set(index, loadExternalMetadata(asset));
                } catch (Exception ignored) {
                }
            }
            return parsed;
        } catch (JSONException error) {
            throw new IOException("Invalid DAS response", error);
        }
    }

    static NftAsset getAsset(String id) throws IOException {
        if (!Base58.isSolanaAddress(id)) throw new IllegalArgumentException("Invalid asset ID");
        try {
            JSONObject response = request("getAsset", new JSONObject().put("id", id));
            NftAsset asset = parseAsset(response.getJSONObject("result"));
            if (asset != null && !asset.jsonUri.isEmpty()
                    && (asset.imageUrl.isEmpty() || asset.name.isEmpty() || asset.description.isEmpty())) {
                try {
                    return loadExternalMetadata(asset);
                } catch (Exception ignored) {
                }
            }
            return asset;
        } catch (JSONException error) {
            throw new IOException("Invalid DAS asset response", error);
        }
    }

    private static NftAsset loadExternalMetadata(NftAsset asset) throws IOException, JSONException {
        String json = new String(Http.bytes(asset.jsonUri, MAX_METADATA_BYTES), StandardCharsets.UTF_8);
        return mergeExternalMetadata(asset, new JSONObject(json));
    }

    static NftAsset mergeExternalMetadata(NftAsset asset, JSONObject metadata) {
        String name = asset.name.isEmpty() ? string(metadata, "name") : asset.name;
        String description = asset.description.isEmpty()
                ? string(metadata, "description") : asset.description;
        String image = asset.imageUrl.isEmpty()
                ? NftMedia.normalizeUri(string(metadata, "image")) : asset.imageUrl;
        String video = asset.videoUrl.isEmpty()
                ? NftMedia.normalizeUri(string(metadata, "animation_url")) : asset.videoUrl;
        JSONObject properties = metadata.optJSONObject("properties");
        JSONArray files = properties == null ? null : properties.optJSONArray("files");
        if (files != null && (image.isEmpty() || video.isEmpty())) {
            for (int index = 0; index < files.length(); index++) {
                JSONObject file = files.optJSONObject(index);
                if (file == null) continue;
                String uri = NftMedia.normalizeUri(string(file, "uri"));
                String mime = string(file, "type");
                if (image.isEmpty() && mime.startsWith("image/")) image = uri;
                if (video.isEmpty() && mime.startsWith("video/")) video = uri;
            }
        }
        String collection = asset.collection;
        JSONObject collectionMetadata = metadata.optJSONObject("collection");
        if (collection.isEmpty() && collectionMetadata != null) {
            collection = string(collectionMetadata, "name");
        }
        ArrayList<String> attributes = asset.attributes.isEmpty()
                ? attributes(metadata) : asset.attributes;
        return new NftAsset(asset.id, name, description, image, video, collection,
                asset.interfaceName, asset.compressed, attributes, asset.owner, asset.jsonUri);
    }

    static Page parsePage(JSONObject response, int requestedPage) throws IOException, JSONException {
        if (requestedPage < 1) throw new IllegalArgumentException("Invalid page");
        if (response == null) throw new IOException("Empty DAS response");
        if (response.has("error")) throw new IOException("DAS request failed");
        JSONObject result = response.getJSONObject("result");
        JSONArray entries = result.getJSONArray("items");
        int total = result.getInt("total");
        int page = result.optInt("page", requestedPage);
        if (total < 0 || page < 1) throw new IOException("Invalid DAS pagination");
        ArrayList<NftAsset> items = new ArrayList<>();
        for (int index = 0; index < entries.length(); index++) {
            JSONObject entry = entries.optJSONObject(index);
            if (entry == null || entry.optBoolean("burnt", false)) continue;
            try {
                NftAsset asset = parseAsset(entry);
                if (asset != null) items.add(asset);
            } catch (JSONException | RuntimeException ignored) {
            }
        }
        boolean hasMore = (long) page * PAGE_SIZE < total;
        return new Page(items, total, page, hasMore);
    }

    private static NftAsset parseAsset(JSONObject entry) throws JSONException {
        String id = entry.optString("id", "");
        if (!Base58.isSolanaAddress(id)) return null;
        String interfaceName = entry.optString("interface", "");
        if (interfaceName.isEmpty()) return null;
        JSONObject content = entry.optJSONObject("content");
        JSONObject metadata = content == null ? null : content.optJSONObject("metadata");
        JSONObject links = content == null ? null : content.optJSONObject("links");
        String name = string(metadata, "name");
        String description = string(metadata, "description");
        String imageUrl = NftMedia.normalizeUri(string(links, "image"));
        String videoUrl = NftMedia.normalizeUri(string(links, "animation_url"));
        JSONArray files = content == null ? null : content.optJSONArray("files");
        if (files != null && (imageUrl.isEmpty() || videoUrl.isEmpty())) {
            for (int index = 0; index < files.length(); index++) {
                JSONObject file = files.optJSONObject(index);
                if (file == null) continue;
                String uri = NftMedia.normalizeUri(string(file, "uri"));
                String mime = string(file, "mime");
                if (imageUrl.isEmpty() && mime.startsWith("image/")) imageUrl = uri;
                if (videoUrl.isEmpty() && mime.startsWith("video/")) videoUrl = uri;
            }
        }
        String collection = collection(entry, metadata);
        boolean compressed = false;
        JSONObject compression = entry.optJSONObject("compression");
        if (compression != null) compressed = compression.optBoolean("compressed", false);
        ArrayList<String> attributes = attributes(metadata);
        JSONObject ownership = entry.optJSONObject("ownership");
        String owner = string(ownership, "owner");
        String jsonUri = NftMedia.normalizeUri(string(content, "json_uri"));
        String tokenProgram = string(entry.optJSONObject("token_info"), "token_program");
        String tokenStandard = string(metadata, "token_standard");
        boolean burnt = entry.optBoolean("burnt", false);
        boolean frozen = ownership != null && ownership.optBoolean("frozen", false);
        return new NftAsset(id, name, description, imageUrl, videoUrl, collection,
                interfaceName, compressed, attributes, owner, jsonUri, tokenProgram, tokenStandard,
                burnt, frozen);
    }

    private static String collection(JSONObject entry, JSONObject metadata) {
        JSONArray grouping = entry.optJSONArray("grouping");
        if (grouping != null) {
            for (int index = 0; index < grouping.length(); index++) {
                JSONObject group = grouping.optJSONObject(index);
                if (group != null && "collection".equals(group.optString("group_key"))) {
                    String value = string(group, "group_value");
                    if (!value.isEmpty()) return value;
                }
            }
        }
        if (metadata != null) {
            JSONObject collection = metadata.optJSONObject("collection");
            if (collection != null) return string(collection, "name");
        }
        return "";
    }

    private static ArrayList<String> attributes(JSONObject metadata) {
        ArrayList<String> result = new ArrayList<>();
        if (metadata == null) return result;
        JSONArray attributes = metadata.optJSONArray("attributes");
        if (attributes == null) return result;
        for (int index = 0; index < attributes.length(); index++) {
            JSONObject attribute = attributes.optJSONObject(index);
            if (attribute == null) continue;
            String trait = string(attribute, "trait_type");
            String value = string(attribute, "value");
            if (trait.isEmpty() || value.isEmpty()) continue;
            result.add(trait + ": " + value);
        }
        return result;
    }

    private static String string(JSONObject object, String key) {
        if (object == null || !object.has(key) || object.isNull(key)) return "";
        Object value = object.opt(key);
        if (value instanceof String || value instanceof Number || value instanceof Boolean) {
            return String.valueOf(value);
        }
        return "";
    }

    private static JSONObject request(String method, Object params) throws IOException, JSONException {
        if (!NftMedia.isPublicHttpUrl(ENDPOINT)) throw new IOException("Unsafe DAS endpoint");
        HttpURLConnection connection = (HttpURLConnection) new URL(ENDPOINT).openConnection();
        connection.setConnectTimeout(12000);
        connection.setReadTimeout(20000);
        connection.setRequestMethod("POST");
        connection.setRequestProperty("Content-Type", "application/json");
        connection.setRequestProperty("Accept", "application/json");
        connection.setRequestProperty("Accept-Encoding", "identity");
        connection.setDoOutput(true);
        try {
            JSONObject payload = new JSONObject()
                    .put("jsonrpc", "2.0")
                    .put("id", 1)
                    .put("method", method)
                    .put("params", params);
            try (OutputStream output = connection.getOutputStream()) {
                output.write(payload.toString().getBytes(StandardCharsets.UTF_8));
            }
            int status = connection.getResponseCode();
            InputStream stream = status == 200 ? connection.getInputStream() : connection.getErrorStream();
            if (stream == null) throw new IOException("Empty DAS response");
            String response;
            try (InputStream input = stream; ByteArrayOutputStream output = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[8192];
                int total = 0;
                int read;
                while ((read = input.read(buffer)) != -1) {
                    total += read;
                    if (total > MAX_RESPONSE_BYTES) throw new IOException("DAS response too large");
                    output.write(buffer, 0, read);
                }
                response = output.toString(StandardCharsets.UTF_8.name());
            }
            if (status != 200) throw new IOException("DAS HTTP " + status);
            JSONObject json = new JSONObject(response);
            if (json.has("error")) throw new IOException("DAS request failed");
            return json;
        } finally {
            connection.disconnect();
        }
    }

    static final class NftAsset {
        final String id;
        final String name;
        final String description;
        final String imageUrl;
        final String videoUrl;
        final String collection;
        final String interfaceName;
        final boolean compressed;
        final ArrayList<String> attributes;
        final String owner;
        final String jsonUri;
        final String tokenProgram;
        final String tokenStandard;
        final boolean burnt;
        final boolean frozen;

        NftAsset(String id, String name, String description, String imageUrl, String videoUrl,
                String collection, String interfaceName, boolean compressed, ArrayList<String> attributes) {
            this(id, name, description, imageUrl, videoUrl, collection, interfaceName, compressed,
                    attributes, "");
        }

        NftAsset(String id, String name, String description, String imageUrl, String videoUrl,
                String collection, String interfaceName, boolean compressed, ArrayList<String> attributes,
                String owner) {
            this(id, name, description, imageUrl, videoUrl, collection, interfaceName, compressed,
                    attributes, owner, "");
        }

        NftAsset(String id, String name, String description, String imageUrl, String videoUrl,
                String collection, String interfaceName, boolean compressed, ArrayList<String> attributes,
                String owner, String jsonUri) {
            this(id, name, description, imageUrl, videoUrl, collection, interfaceName, compressed,
                    attributes, owner, jsonUri, "", "", false, false);
        }

        NftAsset(String id, String name, String description, String imageUrl, String videoUrl,
                String collection, String interfaceName, boolean compressed, ArrayList<String> attributes,
                String owner, String jsonUri, String tokenProgram, String tokenStandard,
                boolean burnt, boolean frozen) {
            this.id = id;
            this.name = name;
            this.description = description;
            this.imageUrl = imageUrl;
            this.videoUrl = videoUrl;
            this.collection = collection;
            this.interfaceName = interfaceName;
            this.compressed = compressed;
            this.attributes = attributes;
            this.owner = owner;
            this.jsonUri = jsonUri;
            this.tokenProgram = tokenProgram;
            this.tokenStandard = tokenStandard;
            this.burnt = burnt;
            this.frozen = frozen;
        }
    }

    static final class Page {
        final ArrayList<NftAsset> items;
        final int total;
        final int page;
        final boolean hasMore;

        Page(ArrayList<NftAsset> items, int total, int page, boolean hasMore) {
            this.items = items;
            this.total = total;
            this.page = page;
            this.hasMore = hasMore;
        }
    }
}
