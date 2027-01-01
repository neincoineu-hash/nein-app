package eu.neincoin.app;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public final class NftTransferTest {
    private static final String OWNER = "1thX6LZfHDZZKUs92febYZhYRcXddmzfzF2NvTkPNE";
    private static final String MINT = "4wBqpZM9xaSheZzJSMawUKKwhdpChKbZ5eu5ky4Vigw";
    private static final String RECIPIENT = "8rUz82MkFsfqjpVjjgWEM66Brr1sm1R7VKZ991fF41e";
    private static final String SOURCE_TOKEN = "Cmn8RVNLZAtyq51B31RXDrrS24DYphEftzDCX4FzPLM";
    private static final String BLOCKHASH = "Gh5GixNvrU87vKWcLLLp6dcgBGRDtP4EJesFu6rjif4";
    private static final String ATA = "9y4wCerzoCzLzoL9W42zYjXhCGoFoYzh9i1ZvyNGLAJV";
    private static final String OTHER = Base58.encode(sequence(90, 32));
    private static final String SIGNATURE = Base58.encode(sequence(5, 64));
    private static final String NO_ATA_HEX =
            "01" + "00".repeat(64)
            + "01000205000102030405060708090a0b0c0d0e0f101112131415161718191a1b1c1d1e1f"
            + "030405060708090a0b0c0d0e0f101112131415161718191a1b1c1d1e1f202122"
            + "853a782f39baed21322524dc46f766f44c79499d92e8675d64d560e82582c3c2"
            + "0102030405060708090a0b0c0d0e0f101112131415161718191a1b1c1d1e1f20"
            + "06ddf6e1d765a193d9cbe146ceeb79ac1cb485ed5f5b37913a8cf5857eff00a9"
            + "0405060708090a0b0c0d0e0f101112131415161718191a1b1c1d1e1f20212223"
            + "010404010302000a0c010000000000000000";
    private static final String WITH_ATA_HEX =
            "01" + "00".repeat(64)
            + "01000508000102030405060708090a0b0c0d0e0f101112131415161718191a1b1c1d1e1f"
            + "853a782f39baed21322524dc46f766f44c79499d92e8675d64d560e82582c3c2"
            + "030405060708090a0b0c0d0e0f101112131415161718191a1b1c1d1e1f202122"
            + "02030405060708090a0b0c0d0e0f101112131415161718191a1b1c1d1e1f2021"
            + "0102030405060708090a0b0c0d0e0f101112131415161718191a1b1c1d1e1f20"
            + "0000000000000000000000000000000000000000000000000000000000000000"
            + "06ddf6e1d765a193d9cbe146ceeb79ac1cb485ed5f5b37913a8cf5857eff00a9"
            + "8c97258f4e2489f1bb3d1029148e0d830b5a1399daff1084048e7bd8dbe9f859"
            + "0405060708090a0b0c0d0e0f101112131415161718191a1b1c1d1e1f20212223"
            + "02070600010304050601010604020401000a0c010000000000000000";

    @Test public void base58ShortvecAndLittleEndianGoldens() {
        assertArrayEquals("Hello World".getBytes(StandardCharsets.UTF_8),
                Base58.decode("JxF12TrwUP45BMd"));
        assertArrayEquals(new byte[]{0, 0, 1}, Base58.decode("112"));
        assertEquals("112", Base58.encode(new byte[]{0, 0, 1}));
        assertArrayEquals(new byte[0], Base58.decode(""));
        assertArrayEquals(sequence(0, 32), Base58.decodeAddress(OWNER));
        assertInvalidBase58("0");
        assertInvalidBase58("O");
        assertInvalidBase58(" 112");
        assertInvalidBase58("112\n");
        assertFalse(Base58.isSolanaAddress("112"));
        assertArrayEquals(hex("00"), NftTransferTransaction.shortVec(0));
        assertArrayEquals(hex("7f"), NftTransferTransaction.shortVec(127));
        assertArrayEquals(hex("8001"), NftTransferTransaction.shortVec(128));
        assertArrayEquals(hex("ff7f"), NftTransferTransaction.shortVec(16383));
        assertArrayEquals(hex("808001"), NftTransferTransaction.shortVec(16384));
        assertArrayEquals(hex("ffffffff07"), NftTransferTransaction.shortVec(Integer.MAX_VALUE));
        assertArrayEquals(hex("0100000000000000"), NftTransferTransaction.u64LittleEndian(1));
        assertArrayEquals(hex("0807060504030201"),
                NftTransferTransaction.u64LittleEndian(0x0102030405060708L));
    }

    @Test public void derivesOfficialAtaPdaAndChecksEd25519Curve() {
        NftTransferTransaction.Pda pda = NftTransferTransaction.associatedTokenAddress(RECIPIENT, MINT);
        assertEquals(ATA, pda.address);
        assertEquals(254, pda.bump);
        assertFalse(NftTransferTransaction.isOnCurve(Base58.decodeAddress(ATA)));
        assertTrue(NftTransferTransaction.isOnCurve(Base58.decodeAddress(
                NftTransferTransaction.TOKEN_PROGRAM)));
        assertTrue(NftTransferTransaction.isOnCurve(new byte[32]));
        byte[] identity = new byte[32];
        identity[0] = 1;
        assertTrue(NftTransferTransaction.isOnCurve(identity));
        identity[31] = (byte) 0x80;
        assertFalse(NftTransferTransaction.isOnCurve(identity));
        byte[] nonCanonical = new byte[32];
        nonCanonical[0] = (byte) 0xed;
        Arrays.fill(nonCanonical, 1, 31, (byte) 0xff);
        nonCanonical[31] = 0x7f;
        assertFalse(NftTransferTransaction.isOnCurve(nonCanonical));
        assertFalse(NftTransferTransaction.isOnCurve(new byte[31]));
    }

    @Test public void compilesExactLegacyTransactionsWithAndWithoutAta() {
        NftTransfer.Preflight withoutAta = preflight(false);
        NftTransfer.Preflight withAta = preflight(true);
        assertEquals(NO_ATA_HEX, hex(NftTransferTransaction.build(withoutAta)));
        assertEquals(WITH_ATA_HEX, hex(NftTransferTransaction.build(withAta)));
        assertEquals(279, NftTransferTransaction.build(withoutAta).length);
        assertEquals(385, NftTransferTransaction.build(withAta).length);
        assertArrayEquals(new byte[64], Arrays.copyOfRange(NftTransferTransaction.build(withAta), 1, 65));
        assertNotEquals(NO_ATA_HEX, WITH_ATA_HEX);
    }

    @Test public void preflightAcceptsOnlyUniqueClassicSplState() throws Exception {
        NftTransfer.Preflight missingAta = NftTransfer.preflight(validRpc(true), MINT, OWNER,
                RECIPIENT, true);
        assertTrue(missingAta.createAta);
        assertEquals(SOURCE_TOKEN, missingAta.sourceToken);
        assertEquals(ATA, missingAta.destinationToken);
        assertEquals(BLOCKHASH, missingAta.blockhash);
        assertEquals(123456, missingAta.lastValidBlockHeight);
        assertEquals(42, missingAta.minContextSlot);
        assertTrue(missingAta.suspicious);

        NftTransfer.Preflight existingAta = NftTransfer.preflight(validRpc(false), MINT, OWNER,
                RECIPIENT, true);
        assertFalse(existingAta.createAta);
        assertTrue(missingAta.samePlan(existingAta) == false);
    }

    @Test public void preflightRejectsEveryUnsupportedOrAmbiguousClass() throws Exception {
        FakeRpc watchOnly = validRpc(true);
        expectRejection(NftTransfer.Rejection.WATCH_ONLY, watchOnly, false);
        assertEquals(0, watchOnly.count("getAsset"));

        FakeRpc genesis = validRpc(true);
        expectRejection(NftTransfer.Rejection.GENESIS, genesis, true, SolanaNfts.GENESIS_ID);

        FakeRpc core = validRpc(true);
        core.asset.put("interface", "MplCoreAsset");
        expectRejection(NftTransfer.Rejection.CORE, core, true);

        FakeRpc compressed = validRpc(true);
        compressed.asset.getJSONObject("compression").put("compressed", true);
        expectRejection(NftTransfer.Rejection.COMPRESSED, compressed, true);

        FakeRpc programmable = validRpc(true);
        programmable.asset.getJSONObject("content").getJSONObject("metadata")
                .put("token_standard", "ProgrammableNonFungible");
        expectRejection(NftTransfer.Rejection.PROGRAMMABLE, programmable, true);

        FakeRpc token2022 = validRpc(true);
        token2022.asset.getJSONObject("token_info").put("token_program",
                NftTransferTransaction.TOKEN_2022_PROGRAM);
        expectRejection(NftTransfer.Rejection.TOKEN_2022, token2022, true);

        FakeRpc burnt = validRpc(true);
        burnt.asset.put("burnt", true);
        expectRejection(NftTransfer.Rejection.BURNT, burnt, true);

        FakeRpc frozen = validRpc(true);
        frozen.asset.getJSONObject("ownership").put("frozen", true);
        expectRejection(NftTransfer.Rejection.FROZEN, frozen, true);

        FakeRpc wrongOwner = validRpc(true);
        wrongOwner.asset.getJSONObject("ownership").put("owner", RECIPIENT);
        expectRejection(NftTransfer.Rejection.OWNER_CHANGED, wrongOwner, true);

        FakeRpc supply = validRpc(true);
        supply.mint.getJSONObject("result").getJSONObject("value").getJSONObject("data")
                .getJSONObject("parsed").getJSONObject("info").put("supply", "2");
        expectRejection(NftTransfer.Rejection.SUPPLY, supply, true);

        FakeRpc decimals = validRpc(true);
        decimals.mint.getJSONObject("result").getJSONObject("value").getJSONObject("data")
                .getJSONObject("parsed").getJSONObject("info").put("decimals", 1);
        expectRejection(NftTransfer.Rejection.DECIMALS, decimals, true);

        FakeRpc ambiguous = validRpc(true);
        ambiguous.accounts.getJSONObject("result").getJSONArray("value").put(new JSONObject()
                .put("pubkey", OTHER).put("account", tokenAccount(MINT, OWNER, "1", "initialized")));
        expectRejection(NftTransfer.Rejection.AMBIGUOUS, ambiguous, true);

        FakeRpc noSource = validRpc(true);
        noSource.accounts.getJSONObject("result").getJSONArray("value").getJSONObject(0)
                .getJSONObject("account").getJSONObject("data").getJSONObject("parsed")
                .getJSONObject("info").getJSONObject("tokenAmount").put("amount", "0");
        expectRejection(NftTransfer.Rejection.NO_SOURCE, noSource, true);

        FakeRpc incompatibleAta = validRpc(false);
        incompatibleAta.destination.getJSONObject("result").getJSONObject("value")
                .getJSONObject("data").getJSONObject("parsed").getJSONObject("info")
                .put("owner", OWNER);
        expectRejection(NftTransfer.Rejection.INCOMPATIBLE_ATA, incompatibleAta, true);

        FakeRpc frozenAta = validRpc(false);
        frozenAta.destination.getJSONObject("result").getJSONObject("value")
                .getJSONObject("data").getJSONObject("parsed").getJSONObject("info")
                .put("state", "frozen");
        expectRejection(NftTransfer.Rejection.INCOMPATIBLE_ATA, frozenAta, true);

        FakeRpc self = validRpc(true);
        try {
            NftTransfer.preflight(self, MINT, OWNER, OWNER, true);
            fail("Accepted self transfer");
        } catch (NftTransfer.TransferRejection error) {
            assertEquals(NftTransfer.Rejection.SELF_TRANSFER, error.reason);
        }
        assertEquals(0, self.count("getAsset"));
    }

    @Test public void galleryNeverRoutesWatchOnlyOrUnsupportedAssets() {
        SolanaNfts.NftAsset classic = asset("V1_NFT", false, OWNER,
                NftTransferTransaction.TOKEN_PROGRAM, "");
        assertNull(NftTransfer.galleryRejection(classic, Arrays.asList(OWNER)));
        assertEquals(NftTransfer.Rejection.WATCH_ONLY,
                NftTransfer.galleryRejection(classic, Arrays.asList(RECIPIENT)));
        assertEquals(NftTransfer.Rejection.CORE, NftTransfer.galleryRejection(
                asset("MplCoreAsset", false, OWNER, "", ""), Arrays.asList(OWNER)));
        assertEquals(NftTransfer.Rejection.COMPRESSED, NftTransfer.galleryRejection(
                asset("V1_NFT", true, OWNER, "", ""), Arrays.asList(OWNER)));
        assertEquals(NftTransfer.Rejection.PROGRAMMABLE, NftTransfer.galleryRejection(
                asset("ProgrammableNFT", false, OWNER, "", ""), Arrays.asList(OWNER)));
        assertEquals(NftTransfer.Rejection.TOKEN_2022, NftTransfer.galleryRejection(
                asset("V1_NFT", false, OWNER, NftTransferTransaction.TOKEN_2022_PROGRAM, ""),
                Arrays.asList(OWNER)));
        assertEquals(NftTransfer.Rejection.GENESIS, NftTransfer.galleryRejection(
                new SolanaNfts.NftAsset(SolanaNfts.GENESIS_ID, "Genesis", "", "", "", "",
                        "MplCoreAsset", false, new ArrayList<>(), OWNER), Arrays.asList(OWNER)));
    }

    @Test public void coordinatorCancelsWrongAccountsAndSubmitsOnlyOnce() throws Exception {
        FakeWallet success = new FakeWallet();
        success.accounts = new byte[][]{Base58.decodeAddress(OTHER), Base58.decodeAddress(OWNER)};
        NftTransferCoordinator.Result submitted = NftTransferCoordinator.confirm(preflight(true), true,
                validRpc(true), success);
        assertEquals(NftTransferCoordinator.Status.SUBMITTED, submitted.status);
        assertEquals(SIGNATURE, submitted.signature);
        assertEquals(1, success.authorizeCount);
        assertEquals(1, success.submitCount);
        assertEquals(WITH_ATA_HEX, hex(success.transaction));
        assertEquals(42, success.minContextSlot);

        FakeWallet cancelled = new FakeWallet();
        cancelled.cancelAuthorization = true;
        assertEquals(NftTransferCoordinator.Status.CANCELLED, NftTransferCoordinator.confirm(
                preflight(true), true, validRpc(true), cancelled).status);
        assertEquals(0, cancelled.submitCount);

        FakeWallet wrong = new FakeWallet();
        wrong.accounts = new byte[][]{Base58.decodeAddress(OTHER)};
        NftTransferCoordinator.Result wrongResult = NftTransferCoordinator.confirm(preflight(true),
                true, validRpc(true), wrong);
        assertEquals(NftTransferCoordinator.Status.CANCELLED, wrongResult.status);
        assertEquals(NftTransfer.Rejection.OWNER_CHANGED, wrongResult.rejection);
        assertEquals(0, wrong.submitCount);

        FakeWallet duplicate = new FakeWallet();
        duplicate.accounts = new byte[][]{Base58.decodeAddress(OWNER), Base58.decodeAddress(OWNER)};
        assertEquals(NftTransferCoordinator.Status.CANCELLED, NftTransferCoordinator.confirm(
                preflight(true), true, validRpc(true), duplicate).status);
        assertEquals(0, duplicate.submitCount);

        FakeWallet notSubmitted = new FakeWallet();
        notSubmitted.notSubmitted = true;
        NftTransferCoordinator.Result unknownSigned = NftTransferCoordinator.confirm(preflight(true),
                true, validRpc(true), notSubmitted);
        assertEquals(NftTransferCoordinator.Status.UNKNOWN, unknownSigned.status);
        assertEquals(SIGNATURE, unknownSigned.signature);
        assertEquals(1, notSubmitted.submitCount);

        FakeWallet timeout = new FakeWallet();
        timeout.timeout = true;
        NftTransferCoordinator.Result unknown = NftTransferCoordinator.confirm(preflight(true), true,
                validRpc(true), timeout);
        assertEquals(NftTransferCoordinator.Status.UNKNOWN, unknown.status);
        assertEquals("", unknown.signature);
        assertEquals(1, timeout.submitCount);
    }

    @Test public void coordinatorRunsFreshPreflightBeforeWalletAuthorization() throws Exception {
        FakeRpc changed = validRpc(true);
        changed.asset.getJSONObject("ownership").put("owner", RECIPIENT);
        FakeWallet wallet = new FakeWallet();
        NftTransferCoordinator.Result result = NftTransferCoordinator.confirm(preflight(true), true,
                changed, wallet);
        assertEquals(NftTransferCoordinator.Status.REJECTED, result.status);
        assertEquals(NftTransfer.Rejection.OWNER_CHANGED, result.rejection);
        assertEquals(0, wallet.authorizeCount);
        assertEquals(0, wallet.submitCount);
    }

    @Test public void verifierHandlesAllSignatureAndExpiryStates() throws Exception {
        NftTransfer.Preflight expected = preflight(false);
        assertEquals(SolanaNftTransferVerifier.Status.PENDING, SolanaNftTransferVerifier.verify(
                SIGNATURE, expected, statusRpc("processed", JSONObject.NULL)).status);
        assertEquals(SolanaNftTransferVerifier.Status.CONFIRMED, SolanaNftTransferVerifier.verify(
                SIGNATURE, expected, statusRpc("confirmed", JSONObject.NULL)).status);
        assertEquals(SolanaNftTransferVerifier.Status.FAILED, SolanaNftTransferVerifier.verify(
                SIGNATURE, expected, statusRpc("finalized", new JSONObject().put("code", 1))).status);

        FakeRpc expired = statusRpc(null, JSONObject.NULL);
        expired.put("getBlockHeight", "", new JSONObject().put("result", 123457));
        assertEquals(SolanaNftTransferVerifier.Status.EXPIRED,
                SolanaNftTransferVerifier.verify(SIGNATURE, expected, expired).status);
        FakeRpc pending = statusRpc(null, JSONObject.NULL);
        pending.put("getBlockHeight", "", new JSONObject().put("result", 123456));
        assertEquals(SolanaNftTransferVerifier.Status.PENDING,
                SolanaNftTransferVerifier.verify(SIGNATURE, expected, pending).status);
        FakeRpc unknown = new FakeRpc();
        unknown.failure = new IOException("offline");
        assertEquals(SolanaNftTransferVerifier.Status.UNKNOWN,
                SolanaNftTransferVerifier.verify(SIGNATURE, expected, unknown).status);
        assertEquals(SolanaNftTransferVerifier.Status.UNKNOWN,
                SolanaNftTransferVerifier.verify("not-a-signature", expected, unknown).status);
    }

    @Test public void verifierRequiresExactFinalizedRawNftMovement() throws Exception {
        NftTransfer.Preflight expected = preflight(false);
        FakeRpc exact = finalizedRpc(exactTransaction(MINT, OWNER, RECIPIENT, "1", "1"));
        assertEquals(SolanaNftTransferVerifier.Status.FINALIZED,
                SolanaNftTransferVerifier.verify(SIGNATURE, expected, exact).status);
        assertEquals(1, exact.count("getSignatureStatuses"));
        assertEquals(1, exact.count("getTransaction"));

        assertEquals(SolanaNftTransferVerifier.Status.MISMATCH, SolanaNftTransferVerifier.verify(
                SIGNATURE, expected, finalizedRpc(exactTransaction(OTHER, OWNER, RECIPIENT, "1", "1"))).status);
        assertEquals(SolanaNftTransferVerifier.Status.MISMATCH, SolanaNftTransferVerifier.verify(
                SIGNATURE, expected, finalizedRpc(exactTransaction(MINT, OWNER, RECIPIENT, "2", "1"))).status);
        assertEquals(SolanaNftTransferVerifier.Status.MISMATCH, SolanaNftTransferVerifier.verify(
                SIGNATURE, expected, finalizedRpc(exactTransaction(MINT, OWNER, RECIPIENT, "1", "2"))).status);
        assertEquals(SolanaNftTransferVerifier.Status.MISMATCH, SolanaNftTransferVerifier.verify(
                SIGNATURE, expected, finalizedRpc(exactTransaction(MINT, OTHER, RECIPIENT, "1", "1"))).status);
        assertEquals(SolanaNftTransferVerifier.Status.MISMATCH, SolanaNftTransferVerifier.verify(
                SIGNATURE, expected, finalizedRpc(exactTransaction(MINT, OWNER, OTHER, "1", "1"))).status);

        JSONObject extraMovement = exactTransaction(MINT, OWNER, RECIPIENT, "1", "1");
        JSONObject result = extraMovement.getJSONObject("result");
        result.getJSONObject("transaction").getJSONObject("message").getJSONArray("accountKeys").put(OTHER);
        JSONObject meta = result.getJSONObject("meta");
        meta.getJSONArray("preTokenBalances").put(balance(2, MINT, OTHER, "1"));
        meta.getJSONArray("postTokenBalances").put(balance(2, MINT, OTHER, "0"));
        assertEquals(SolanaNftTransferVerifier.Status.MISMATCH,
                SolanaNftTransferVerifier.verify(SIGNATURE, expected, finalizedRpc(extraMovement)).status);
    }

    @Test public void preflightRejectsFrozenSourceTokenAccount() throws Exception {
        FakeRpc frozenAccount = validRpc(true);
        frozenAccount.accounts.getJSONObject("result").getJSONArray("value").getJSONObject(0)
                .getJSONObject("account").getJSONObject("data").getJSONObject("parsed")
                .getJSONObject("info").put("state", "frozen");
        expectRejection(NftTransfer.Rejection.FROZEN, frozenAccount, true);
    }

    @Test public void builderRejectsTamperedDestination() {
        NftTransfer.Preflight invalid = new NftTransfer.Preflight("NFT", MINT, OWNER, RECIPIENT,
                SOURCE_TOKEN, OTHER, BLOCKHASH, 123456, 42, true, false);
        try {
            NftTransferTransaction.build(invalid);
            fail("Built an NFT transfer to a non-ATA destination");
        } catch (IllegalArgumentException expected) {
        }
    }

    private static void expectRejection(NftTransfer.Rejection reason, FakeRpc rpc, boolean authorized)
            throws Exception {
        expectRejection(reason, rpc, authorized, MINT);
    }

    private static void expectRejection(NftTransfer.Rejection reason, FakeRpc rpc, boolean authorized,
            String assetId) throws Exception {
        try {
            NftTransfer.preflight(rpc, assetId, OWNER, RECIPIENT, authorized);
            fail("Expected preflight rejection " + reason);
        } catch (NftTransfer.TransferRejection error) {
            assertEquals(reason, error.reason);
        }
    }

    private static NftTransfer.Preflight preflight(boolean createAta) {
        return new NftTransfer.Preflight("Claim reward NFT", MINT, OWNER, RECIPIENT, SOURCE_TOKEN,
                ATA, BLOCKHASH, 123456, 42, createAta, true);
    }

    private static SolanaNfts.NftAsset asset(String interfaceName, boolean compressed, String owner,
            String tokenProgram, String tokenStandard) {
        return new SolanaNfts.NftAsset(MINT, "NFT", "", "", "", "", interfaceName, compressed,
                new ArrayList<>(), owner, "", tokenProgram, tokenStandard, false, false);
    }

    private static FakeRpc validRpc(boolean createAta) throws Exception {
        FakeRpc rpc = new FakeRpc();
        rpc.asset = new JSONObject().put("id", MINT).put("interface", "V1_NFT")
                .put("burnt", false)
                .put("content", new JSONObject().put("metadata", new JSONObject()
                        .put("name", "Claim reward NFT").put("description", "free gift")))
                .put("ownership", new JSONObject().put("owner", OWNER).put("frozen", false))
                .put("compression", new JSONObject().put("compressed", false))
                .put("token_info", new JSONObject().put("token_program",
                        NftTransferTransaction.TOKEN_PROGRAM).put("supply", "1").put("decimals", 0));
        rpc.put("getAsset", "", new JSONObject().put("result", rpc.asset));
        rpc.mint = accountResponse("mint", new JSONObject().put("supply", "1").put("decimals", 0)
                .put("isInitialized", true));
        rpc.put("getAccountInfo", MINT, rpc.mint);
        rpc.accounts = new JSONObject().put("result", new JSONObject().put("value", new JSONArray()
                .put(new JSONObject().put("pubkey", SOURCE_TOKEN)
                        .put("account", tokenAccount(MINT, OWNER, "1", "initialized")))));
        rpc.put("getTokenAccountsByOwner", "", rpc.accounts);
        rpc.put("getLatestBlockhash", "", new JSONObject().put("result", new JSONObject()
                .put("context", new JSONObject().put("slot", 42))
                .put("value", new JSONObject().put("blockhash", BLOCKHASH)
                        .put("lastValidBlockHeight", 123456))));
        rpc.destination = createAta ? new JSONObject().put("result", new JSONObject()
                .put("context", new JSONObject().put("slot", 42)).put("value", JSONObject.NULL))
                : accountResponse("account", new JSONObject().put("mint", MINT).put("owner", RECIPIENT)
                        .put("state", "initialized").put("tokenAmount", new JSONObject()
                                .put("amount", "0").put("decimals", 0)));
        rpc.put("getAccountInfo", ATA, rpc.destination);
        return rpc;
    }

    private static JSONObject accountResponse(String type, JSONObject info) throws Exception {
        return new JSONObject().put("result", new JSONObject()
                .put("context", new JSONObject().put("slot", 42)).put("value", new JSONObject()
                        .put("owner", NftTransferTransaction.TOKEN_PROGRAM)
                        .put("data", new JSONObject().put("program", "spl-token")
                                .put("parsed", new JSONObject().put("type", type).put("info", info)))));
    }

    private static JSONObject tokenAccount(String mint, String owner, String amount, String state)
            throws Exception {
        return new JSONObject().put("owner", NftTransferTransaction.TOKEN_PROGRAM)
                .put("data", new JSONObject().put("program", "spl-token")
                        .put("parsed", new JSONObject().put("type", "account").put("info",
                                new JSONObject().put("mint", mint).put("owner", owner)
                                        .put("state", state).put("tokenAmount", new JSONObject()
                                                .put("amount", amount).put("decimals", 0)))));
    }

    private static FakeRpc statusRpc(String confirmation, Object error) throws Exception {
        Object status = confirmation == null ? JSONObject.NULL : new JSONObject()
                .put("signature", SIGNATURE).put("confirmationStatus", confirmation).put("err", error);
        return new FakeRpc().put("getSignatureStatuses", "", new JSONObject().put("result",
                new JSONObject().put("context", new JSONObject().put("slot", 42))
                        .put("value", new JSONArray().put(status))));
    }

    private static FakeRpc finalizedRpc(JSONObject transaction) throws Exception {
        return statusRpc("finalized", JSONObject.NULL).put("getTransaction", "", transaction);
    }

    private static JSONObject exactTransaction(String mint, String sourceOwner, String recipientOwner,
            String sourcePreAmount, String destinationPostAmount) throws Exception {
        JSONObject meta = new JSONObject().put("err", JSONObject.NULL)
                .put("preTokenBalances", new JSONArray()
                        .put(balance(0, mint, sourceOwner, sourcePreAmount))
                        .put(balance(1, mint, recipientOwner, "0")))
                .put("postTokenBalances", new JSONArray()
                        .put(balance(0, mint, sourceOwner, "0"))
                        .put(balance(1, mint, recipientOwner, destinationPostAmount)));
        return new JSONObject().put("result", new JSONObject().put("meta", meta)
                .put("transaction", new JSONObject().put("message", new JSONObject()
                        .put("accountKeys", new JSONArray().put(SOURCE_TOKEN).put(ATA)))));
    }

    private static JSONObject balance(int index, String mint, String owner, String amount)
            throws Exception {
        return new JSONObject().put("accountIndex", index).put("mint", mint).put("owner", owner)
                .put("uiTokenAmount", new JSONObject().put("amount", amount).put("decimals", 0));
    }

    private static byte[] sequence(int start, int length) {
        byte[] result = new byte[length];
        for (int index = 0; index < length; index++) result[index] = (byte) (start + index);
        return result;
    }

    private static void assertInvalidBase58(String value) {
        try {
            Base58.decode(value);
            fail("Accepted invalid Base58: " + value);
        } catch (IllegalArgumentException expected) {
        }
    }

    private static String hex(byte[] bytes) {
        StringBuilder result = new StringBuilder();
        for (byte value : bytes) result.append(String.format("%02x", value & 0xff));
        return result.toString();
    }

    private static byte[] hex(String value) {
        byte[] result = new byte[value.length() / 2];
        for (int index = 0; index < result.length; index++) {
            result[index] = (byte) Integer.parseInt(value.substring(index * 2, index * 2 + 2), 16);
        }
        return result;
    }

    private static final class FakeWallet implements NftTransferCoordinator.Wallet {
        byte[][] accounts = new byte[][]{Base58.decodeAddress(OWNER)};
        int authorizeCount;
        int submitCount;
        int minContextSlot;
        byte[] transaction;
        boolean cancelAuthorization;
        boolean notSubmitted;
        boolean timeout;

        @Override public byte[][] authorize() throws Exception {
            authorizeCount++;
            if (cancelAuthorization) throw new IOException("cancelled");
            return accounts;
        }

        @Override public NftTransferCoordinator.Submission signAndSend(byte[] payload, int contextSlot)
                throws Exception {
            submitCount++;
            transaction = payload.clone();
            minContextSlot = contextSlot;
            if (notSubmitted) throw new NftTransferCoordinator.SubmissionException("not submitted",
                    new byte[][]{sequence(5, 64)});
            if (timeout) throw new NftTransferCoordinator.SubmissionException("timeout", null);
            return new NftTransferCoordinator.Submission(new byte[][]{sequence(5, 64)});
        }
    }

    private static final class FakeRpc implements NftTransfer.Rpc {
        final Map<String, JSONObject> responses = new HashMap<>();
        final Map<String, Integer> counts = new HashMap<>();
        JSONObject asset;
        JSONObject mint;
        JSONObject accounts;
        JSONObject destination;
        IOException failure;

        FakeRpc put(String method, String firstParam, JSONObject response) {
            responses.put(key(method, firstParam), response);
            return this;
        }

        int count(String method) {
            return counts.getOrDefault(method, 0);
        }

        @Override public JSONObject request(String method, JSONArray params) throws IOException {
            counts.put(method, count(method) + 1);
            if (failure != null) throw failure;
            String first = params.length() > 0 && params.opt(0) instanceof String
                    ? params.optString(0) : "";
            JSONObject response = responses.get(key(method, first));
            if (response == null) {
                if (responses.containsKey(key(method, ""))) response = responses.get(key(method, ""));
                else throw new IOException("Unexpected fake RPC request " + method + " " + first);
            }
            return response;
        }

        private static String key(String method, String firstParam) {
            return method + "|" + firstParam;
        }
    }
}
