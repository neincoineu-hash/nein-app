package eu.neincoin.app;

import android.app.Instrumentation;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.widget.Button;
import android.widget.TextView;

import java.lang.reflect.Field;

public final class NftTransferInstrumentedTest {
    private static final String OWNER = "1thX6LZfHDZZKUs92febYZhYRcXddmzfzF2NvTkPNE";
    private static final String MINT = "4wBqpZM9xaSheZzJSMawUKKwhdpChKbZ5eu5ky4Vigw";
    private static final String RECIPIENT = "8rUz82MkFsfqjpVjjgWEM66Brr1sm1R7VKZ991fF41e";
    private static final String SOURCE_TOKEN = "Cmn8RVNLZAtyq51B31RXDrrS24DYphEftzDCX4FzPLM";
    private static final String ATA = "9y4wCerzoCzLzoL9W42zYjXhCGoFoYzh9i1ZvyNGLAJV";
    private static final String BLOCKHASH = "Gh5GixNvrU87vKWcLLLp6dcgBGRDtP4EJesFu6rjif4";
    private static final String SIGNATURE = Base58.encode(sequence(5, 64));

    private NftTransferInstrumentedTest() {}

    public static void runAll(Instrumentation instrumentation) throws Exception {
        Context context = instrumentation.getTargetContext();
        verifyAttemptPersistence(context);
        verifyActivityRotation(instrumentation);
    }

    private static void verifyAttemptPersistence(Context context) {
        NftTransferAttemptStore.Attempt previous = NftTransferAttemptStore.load(context);
        try {
            NftTransferAttemptStore.Attempt attempt = attempt(NftTransferCoordinator.Status.SUBMITTED);
            NftTransferAttemptStore.save(context, attempt);
            NftTransferAttemptStore.Attempt loaded = NftTransferAttemptStore.load(context);
            check(loaded != null && loaded.id.equals("rotation-id")
                    && loaded.name.equals("Untrusted claim NFT") && loaded.assetId.equals(MINT)
                    && loaded.source.equals(OWNER) && loaded.recipient.equals(RECIPIENT)
                    && loaded.sourceToken.equals(SOURCE_TOKEN) && loaded.destinationToken.equals(ATA)
                    && loaded.blockhash.equals(BLOCKHASH) && loaded.lastValidBlockHeight == 123456
                    && loaded.minContextSlot == 42 && loaded.createAta && loaded.suspicious
                    && loaded.status == NftTransferCoordinator.Status.SUBMITTED
                    && loaded.signature.equals(SIGNATURE), "NFT attempt did not survive persistence");
            loaded.status = NftTransferCoordinator.Status.SUBMITTING;
            NftTransferAttemptStore.save(context, loaded);
            NftTransferAttemptStore.Attempt processRestore = NftTransferAttemptStore.load(context);
            check(processRestore != null && processRestore.status == NftTransferCoordinator.Status.UNKNOWN
                    && processRestore.signature.equals(SIGNATURE),
                    "An interrupted NFT handoff was not restored as Unknown");
        } finally {
            NftTransferAttemptStore.clear(context);
            if (previous != null) NftTransferAttemptStore.save(context, previous);
        }
    }

    private static void verifyActivityRotation(Instrumentation instrumentation) throws Exception {
        Context context = instrumentation.getTargetContext();
        android.content.SharedPreferences preferences = WalletBalances.preferences(context);
        String previousAddress = preferences.getString(WalletBalances.PHANTOM_ADDRESS, "");
        boolean previousLock = BiometricLockStore.isEnabled(context, BiometricLockStore.WALLET);
        NftTransferAttemptStore.Attempt previousAttempt = NftTransferAttemptStore.load(context);
        SendNftActivity activity = null;
        Instrumentation.ActivityMonitor monitor = null;
        try {
            check(preferences.edit().putString(WalletBalances.PHANTOM_ADDRESS, OWNER).commit(),
                    "Could not prepare NFT rotation wallet");
            BiometricLockStore.setEnabled(context, BiometricLockStore.WALLET, false);
            NftTransferAttemptStore.save(context, attempt(NftTransferCoordinator.Status.SUBMITTED));
            activity = (SendNftActivity) instrumentation.startActivitySync(
                    SendNftActivity.intent(context, MINT, OWNER).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            check(activity.lockScope() == BiometricLockStore.WALLET,
                    "NFT sender is not protected by the wallet lock");
            ComponentName component = new ComponentName(context, SendNftActivity.class);
            check(!context.getPackageManager().getActivityInfo(component, PackageManager.GET_ACTIVITIES).exported,
                    "NFT sender is exported");
            checkAttempt(activity);

            monitor = instrumentation.addMonitor(SendNftActivity.class.getName(), null, false);
            SendNftActivity original = activity;
            instrumentation.runOnMainSync(original::recreate);
            activity = (SendNftActivity) instrumentation.waitForMonitorWithTimeout(monitor, 10000);
            check(activity != null && activity != original, "NFT sender was not recreated");
            checkAttempt(activity);
            TextView signature = field(activity, "signatureView");
            Button solscan = field(activity, "solscanButton");
            check(signature.getText().toString().contains(SIGNATURE)
                    && solscan.getVisibility() == android.view.View.VISIBLE,
                    "Rotation lost the signature-only Solscan action");
        } finally {
            if (monitor != null) instrumentation.removeMonitor(monitor);
            if (activity != null) {
                SendNftActivity current = activity;
                instrumentation.runOnMainSync(current::finish);
            }
            preferences.edit().putString(WalletBalances.PHANTOM_ADDRESS, previousAddress).commit();
            BiometricLockStore.setEnabled(context, BiometricLockStore.WALLET, previousLock);
            NftTransferAttemptStore.clear(context);
            if (previousAttempt != null) NftTransferAttemptStore.save(context, previousAttempt);
        }
    }

    private static void checkAttempt(SendNftActivity activity) throws Exception {
        NftTransferAttemptStore.Attempt restored = field(activity, "attempt");
        check(restored != null && restored.assetId.equals(MINT) && restored.source.equals(OWNER)
                && restored.recipient.equals(RECIPIENT) && restored.sourceToken.equals(SOURCE_TOKEN)
                && restored.destinationToken.equals(ATA) && restored.lastValidBlockHeight == 123456
                && restored.signature.equals(SIGNATURE)
                && restored.status == NftTransferCoordinator.Status.SUBMITTED,
                "Activity rotation lost persisted NFT attempt fields");
    }

    private static NftTransferAttemptStore.Attempt attempt(NftTransferCoordinator.Status status) {
        return new NftTransferAttemptStore.Attempt("rotation-id", "Untrusted claim NFT", MINT,
                OWNER, RECIPIENT, SOURCE_TOKEN, ATA, BLOCKHASH, 123456, 42, true,
                true, status, SIGNATURE, null);
    }

    private static byte[] sequence(int start, int length) {
        byte[] result = new byte[length];
        for (int index = 0; index < length; index++) result[index] = (byte) (start + index);
        return result;
    }

    @SuppressWarnings("unchecked")
    private static <T> T field(Object target, String name) throws Exception {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return (T) field.get(target);
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
