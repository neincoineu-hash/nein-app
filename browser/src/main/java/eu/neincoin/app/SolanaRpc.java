package eu.neincoin.app;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

final class SolanaRpc {
    private static final String ENDPOINT = "https://api.mainnet-beta.solana.com";
    private static final String NEIN_MINT = "9CyK7exfYwcbWiH1efxmrgqZ3mzxMaMq8CNnYCiDe188";
    private static final BigDecimal LAMPORTS = BigDecimal.valueOf(1_000_000_000L);
    private static final int MAX_REQUEST_BYTES = 256 * 1024;
    private static final int MAX_RESPONSE_BYTES = 4 * 1024 * 1024;

    private SolanaRpc() {}

    static Balances load(String address) throws IOException {
        try {
            JSONObject solResponse = request("getBalance", new JSONArray().put(address));
            JSONObject tokenResponse = request("getTokenAccountsByOwner", new JSONArray()
                    .put(address)
                    .put(new JSONObject().put("mint", NEIN_MINT))
                    .put(new JSONObject().put("encoding", "jsonParsed")));
            return new Balances(solBalance(solResponse), neinBalance(tokenResponse));
        } catch (JSONException error) {
            throw new IOException("Invalid RPC response", error);
        }
    }

    static JSONObject request(String method, JSONObject params) throws IOException, JSONException {
        return request(method, (Object) params);
    }

    static JSONObject request(String method, JSONArray params) throws IOException, JSONException {
        return request(method, (Object) params);
    }

    private static JSONObject request(String method, Object params) throws IOException, JSONException {
        if (method == null || method.isEmpty() || method.length() > 64 || params == null) {
            throw new IllegalArgumentException("Invalid RPC request");
        }
        if (!BrowserPolicy.isSafeHttpUrl(ENDPOINT)) throw new IOException("Unsafe RPC endpoint");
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
            byte[] request = payload.toString().getBytes(StandardCharsets.UTF_8);
            if (request.length > MAX_REQUEST_BYTES) throw new IOException("RPC request too large");
            try (OutputStream output = connection.getOutputStream()) {
                output.write(request);
            }
            int status = connection.getResponseCode();
            InputStream stream = status == 200 ? connection.getInputStream() : connection.getErrorStream();
            if (stream == null) throw new IOException("Empty RPC response");
            String response;
            try (InputStream input = stream; ByteArrayOutputStream output = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[8192];
                int total = 0;
                int read;
                while ((read = input.read(buffer)) != -1) {
                    total += read;
                    if (total > MAX_RESPONSE_BYTES) throw new IOException("RPC response too large");
                    output.write(buffer, 0, read);
                }
                response = output.toString(StandardCharsets.UTF_8.name());
            }
            if (status != 200) throw new IOException("RPC HTTP " + status);
            JSONObject json = new JSONObject(response);
            if (json.has("error")) throw new IOException("RPC request failed");
            return json;
        } finally {
            connection.disconnect();
        }
    }

    static BigDecimal solBalance(JSONObject response) throws JSONException {
        return BigDecimal.valueOf(response.getJSONObject("result").getLong("value")).divide(LAMPORTS);
    }

    static BigDecimal neinBalance(JSONObject response) throws JSONException {
        BigDecimal total = BigDecimal.ZERO;
        JSONArray accounts = response.getJSONObject("result").getJSONArray("value");
        for (int i = 0; i < accounts.length(); i++) {
            JSONObject amount = accounts.getJSONObject(i).getJSONObject("account")
                    .getJSONObject("data").getJSONObject("parsed").getJSONObject("info")
                    .getJSONObject("tokenAmount");
            String value = amount.optString("uiAmountString", "0");
            if (value.isEmpty()) value = "0";
            total = total.add(new BigDecimal(value));
        }
        return total;
    }

    static final class Balances {
        final BigDecimal sol;
        final BigDecimal nein;

        Balances(BigDecimal sol, BigDecimal nein) {
            this.sol = sol;
            this.nein = nein;
        }
    }
}
