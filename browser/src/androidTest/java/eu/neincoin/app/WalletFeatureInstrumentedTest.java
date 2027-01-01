package eu.neincoin.app;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;

public final class WalletFeatureInstrumentedTest {
    private WalletFeatureInstrumentedTest() {}

    public static void runAll(Instrumentation instrumentation) throws Exception {
        verifySendHandoff(instrumentation.getTargetContext());
        verifyPaymentTracking(instrumentation);
        verifyHistoryCache(instrumentation.getTargetContext());
    }

    private static void verifySendHandoff(Context context) {
        String recipient = SolanaPay.NEIN_MINT;
        SolanaPay.Transfer transfer = SendPaymentActivity.createTransfer(
                recipient, SolanaPay.Asset.NEIN, "1.250000");
        check(recipient.equals(transfer.address), "Send review changed the recipient");
        check(transfer.asset == SolanaPay.Asset.NEIN, "Send review changed the asset");
        check("1.25".equals(transfer.amount), "Send review changed the amount");
        check(Base58.isSolanaAddress(transfer.reference), "Send review has no valid reference");
        Intent phantom = SendPaymentActivity.phantomIntent(transfer);
        check(Intent.ACTION_VIEW.equals(phantom.getAction()), "Send handoff is not ACTION_VIEW");
        check("app.phantom".equals(phantom.getPackage()), "Send handoff is not pinned to Phantom");
        check(transfer.originalUri.equals(phantom.getDataString()), "Send handoff changed the URI");
        check(SolanaPayScanActivity.phantomIntent(transfer).getDataString().equals(
                        phantom.getDataString()), "Scanner and manual sender use different Phantom URIs");
        check(SendPaymentActivity.intent(context, recipient).getComponent().getClassName()
                        .equals(SendPaymentActivity.class.getName()), "Send action has the wrong destination");

        expectInvalid(() -> SendPaymentActivity.createTransfer("invalid", SolanaPay.Asset.SOL, "1"));
        expectInvalid(() -> SendPaymentActivity.createTransfer(recipient, SolanaPay.Asset.SOL, ""));
        expectInvalid(() -> SendPaymentActivity.createTransfer(recipient, SolanaPay.Asset.SOL, "0"));
        expectInvalid(() -> SendPaymentActivity.createTransfer(recipient, SolanaPay.Asset.SOL, "-1"));
        expectInvalid(() -> SendPaymentActivity.createTransfer(recipient, SolanaPay.Asset.NEIN, "0.0000001"));
        check(SendPaymentActivity.handoffStatus(transfer) == LanguageStore.PAYMENT_HANDED_OFF,
                "A referenced handoff was reported as sent instead of handed off");
        SolanaPay.Transfer withoutReference = SolanaPay.parseTransferUri(
                SolanaPay.createUri(recipient, SolanaPay.Asset.NEIN, "1.25", "", ""));
        check(SendPaymentActivity.handoffStatus(withoutReference)
                        == LanguageStore.PAYMENT_TRACKING_UNAVAILABLE,
                "A reference-less scan did not report unavailable tracking");
    }

    private static void verifyPaymentTracking(Instrumentation instrumentation) throws Exception {
        Context context = instrumentation.getTargetContext();
        byte[] testKey = new byte[32];
        testKey[31] = 94;
        String address = Base58.encode(testKey);
        android.content.SharedPreferences preferences = WalletBalances.preferences(context);
        String previousAddress = preferences.getString(WalletBalances.PHANTOM_ADDRESS, "");
        boolean previousLock = BiometricLockStore.isEnabled(context, BiometricLockStore.WALLET);
        boolean previousAppLock = BiometricLockStore.isEnabled(context, BiometricLockStore.APP);
        SendPaymentActivity activity = null;
        Instrumentation.ActivityMonitor rotationMonitor = null;
        try {
            check(preferences.edit().putString(WalletBalances.PHANTOM_ADDRESS, address).commit(),
                    "Could not prepare the send test wallet");
            BiometricLockStore.setEnabled(context, BiometricLockStore.WALLET, false);
            BiometricLockStore.setEnabled(context, BiometricLockStore.APP, false);
            activity = (SendPaymentActivity) instrumentation.startActivitySync(
                    SendPaymentActivity.intent(context, address)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            SolanaPay.Transfer payment = SendPaymentActivity.createTransfer(
                    SolanaPay.NEIN_MINT, SolanaPay.Asset.NEIN, "1.25");
            SendPaymentActivity original = activity;
            instrumentation.runOnMainSync(() -> {
                try {
                    setField(original, "transfer", payment);
                    setField(original, "handedOff", true);
                    setField(original, "inspectionStatus", SolanaPaymentVerifier.InspectStatus.FINALIZED);
                    setField(original, "finalizedSignature", "finalized-rotation-signature");
                    setField(original, "paidAt", 1_700_000_000_000L);
                    invoke(original, "showReview");
                    invoke(original, "renderPaymentStatus");
                } catch (Exception error) {
                    throw new AssertionError(error);
                }
            });
            android.widget.TextView originalStatus = field(original, "status");
            check(LanguageStore.text(original, LanguageStore.PAYMENT_FINALIZED)
                            .contentEquals(originalStatus.getText()),
                    "Finalized payment status was not rendered");

            rotationMonitor = instrumentation.addMonitor(SendPaymentActivity.class.getName(), null, false);
            instrumentation.runOnMainSync(original::recreate);
            activity = (SendPaymentActivity) instrumentation.waitForMonitorWithTimeout(rotationMonitor, 10000);
            check(activity != null, "Send payment activity was not recreated");
            SendPaymentActivity rotated = activity;
            check(rotated != original, "Rotation retained the old activity instance");
            check(payment.reference.equals(((SolanaPay.Transfer) field(rotated, "transfer")).reference),
                    "Rotation lost the random payment reference");
            check(SolanaPaymentVerifier.InspectStatus.FINALIZED == field(rotated, "inspectionStatus")
                            && "finalized-rotation-signature".equals(field(rotated, "finalizedSignature"))
                            && ((long) field(rotated, "paidAt")) == 1_700_000_000_000L,
                    "Rotation lost the finalized inspection");
            android.widget.TextView rotatedStatus = field(rotated, "status");
            android.widget.Button solscan = field(rotated, "solscanButton");
            check(LanguageStore.text(rotated, LanguageStore.PAYMENT_FINALIZED)
                            .contentEquals(rotatedStatus.getText())
                            && solscan.getVisibility() == android.view.View.VISIBLE,
                    "Rotation did not restore the finalized status and signature action");

            verifyLateResponseIsIgnored(instrumentation, rotated, payment);
        } finally {
            if (rotationMonitor != null) instrumentation.removeMonitor(rotationMonitor);
            if (activity != null) {
                SendPaymentActivity current = activity;
                instrumentation.runOnMainSync(current::finish);
            }
            preferences.edit().putString(WalletBalances.PHANTOM_ADDRESS, previousAddress).commit();
            BiometricLockStore.setEnabled(context, BiometricLockStore.WALLET, previousLock);
            BiometricLockStore.setEnabled(context, BiometricLockStore.APP, previousAppLock);
        }
    }

    private static void verifyLateResponseIsIgnored(Instrumentation instrumentation,
                                                    SendPaymentActivity activity,
                                                    SolanaPay.Transfer payment) throws Exception {
        java.util.concurrent.CountDownLatch firstStarted = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.CountDownLatch releaseFirst = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.CountDownLatch secondStarted = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.CountDownLatch releaseSecond = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.atomic.AtomicInteger calls = new java.util.concurrent.atomic.AtomicInteger();
        SendPaymentActivity.PaymentInspector inspector = ignored -> {
            try {
                if (calls.incrementAndGet() == 1) {
                    firstStarted.countDown();
                    releaseFirst.await();
                    return SolanaPaymentVerifier.Inspection.rpcError();
                }
                secondStarted.countDown();
                releaseSecond.await();
                return SolanaPaymentVerifier.Inspection.finalized("newest-signature", 1_700_000_001_000L);
            } catch (InterruptedException error) {
                Thread.currentThread().interrupt();
                return SolanaPaymentVerifier.Inspection.rpcError();
            }
        };
        instrumentation.runOnMainSync(() -> {
            try {
                invoke(activity, "resetPaymentTracking");
                setField(activity, "paymentInspector", inspector);
                setField(activity, "transfer", payment);
                setField(activity, "handedOff", true);
                invoke(activity, "showReview");
                invoke(activity, "inspectPayment");
            } catch (Exception error) {
                throw new AssertionError(error);
            }
        });
        check(firstStarted.await(5, java.util.concurrent.TimeUnit.SECONDS),
                "First payment inspection did not start");
        instrumentation.runOnMainSync(() -> {
            try {
                setField(activity, "paymentGeneration", ((int) field(activity, "paymentGeneration")) + 1);
                setField(activity, "checking", false);
                setField(activity, "inspectionStatus", null);
                setField(activity, "paymentCheckCount", 0);
                invoke(activity, "inspectPayment");
            } catch (Exception error) {
                throw new AssertionError(error);
            }
        });
        releaseFirst.countDown();
        check(secondStarted.await(5, java.util.concurrent.TimeUnit.SECONDS),
                "Second payment inspection did not start");
        instrumentation.waitForIdleSync();
        check(SolanaPaymentVerifier.InspectStatus.CHECKING == field(activity, "inspectionStatus"),
                "A late response replaced the newer checking state");
        android.widget.TextView status = field(activity, "status");
        check(LanguageStore.text(activity, LanguageStore.PAYMENT_CHECKING).contentEquals(status.getText()),
                "A late response changed the visible payment status");
        releaseSecond.countDown();
        boolean finalized = false;
        for (int attempt = 0; attempt < 100 && !finalized; attempt++) {
            instrumentation.waitForIdleSync();
            finalized = SolanaPaymentVerifier.InspectStatus.FINALIZED == field(activity, "inspectionStatus");
            if (!finalized) android.os.SystemClock.sleep(50);
        }
        check(finalized && "newest-signature".equals(field(activity, "finalizedSignature")),
                "The newest finalized inspection was not applied");
        check(calls.get() == 2, "Payment checks were not single-flight");
        android.widget.Button solscan = field(activity, "solscanButton");
        for (int attempt = 0; attempt < 100 && solscan.getVisibility() != android.view.View.VISIBLE; attempt++) {
            instrumentation.waitForIdleSync();
            android.os.SystemClock.sleep(50);
        }
        check(solscan.getVisibility() == android.view.View.VISIBLE,
                "Finalized payment has no signature-based Solscan action");
    }

    private static void verifyHistoryCache(Context context) throws Exception {
        byte[] testKey = new byte[32];
        testKey[31] = 93;
        String address = Base58.encode(testKey);
        SolanaHistory.clearCache(context, address);
        try {
            ArrayList<SolanaHistory.Movement> movements = new ArrayList<>();
            movements.add(new SolanaHistory.Movement(SolanaHistory.Asset.SOL, "",
                    new BigDecimal("-0.000000005"), 9));
            movements.add(new SolanaHistory.Movement(SolanaHistory.Asset.NEIN, SolanaPay.NEIN_MINT,
                    new BigDecimal("2.000001"), 6));
            SolanaHistory.Entry entry = new SolanaHistory.Entry("offline-entry", 1700000000L,
                    "finalized", false, true, movements);
            SolanaHistory.Page first = new SolanaHistory.Page(
                    new ArrayList<>(Collections.singletonList(entry)), "older-cursor", true, true);
            SolanaHistory.saveCache(context, address, "", first);
            SolanaHistory.Page restored = SolanaHistory.loadCache(context, address, "");
            check(restored != null && restored.items.size() == 1 && restored.hasMore
                            && "older-cursor".equals(restored.nextBefore),
                    "Wallet history did not restore its pagination state");
            check(restored.items.get(0).movements.get(0).amount.equals(new BigDecimal("-0.000000005"))
                            && restored.items.get(0).movements.get(1).amount.equals(new BigDecimal("2.000001")),
                    "Wallet history cache lost exact movement amounts");
            check(restored.savedAt > 0 && restored.partial, "Wallet history cache lost its warning metadata");
            check(SolanaHistory.loadCache(context, address, "older-cursor") == null,
                    "Wallet history returned another page's cache");

            Intent history = WalletHistoryActivity.intent(context, address);
            check(history.getComponent().getClassName().equals(WalletHistoryActivity.class.getName())
                            && address.equals(history.getStringExtra(WalletHistoryActivity.EXTRA_ADDRESS)),
                    "History action lost the source wallet");
            Intent solscan = WalletHistoryActivity.solscanIntent(context, "signature/with spaces");
            check("https://solscan.io/tx/signature%2Fwith%20spaces".equals(
                            solscan.getStringExtra(WebActivity.EXTRA_URL)),
                    "Solscan link did not encode the transaction signature");
            expectInvalid(() -> WalletHistoryActivity.solscanIntent(context, ""));
            expectInvalid(() -> WalletHistoryActivity.solscanIntent(context, null));
        } finally {
            SolanaHistory.clearCache(context, address);
        }
    }

    @SuppressWarnings("unchecked")
    private static <T> T field(Object target, String name) throws Exception {
        java.lang.reflect.Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return (T) field.get(target);
    }

    private static void setField(Object target, String name, Object value) throws Exception {
        java.lang.reflect.Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }

    private static void invoke(Object target, String name) throws Exception {
        java.lang.reflect.Method method = target.getClass().getDeclaredMethod(name);
        method.setAccessible(true);
        method.invoke(target);
    }

    private static void expectInvalid(Runnable action) {
        try {
            action.run();
            throw new AssertionError("Invalid input was accepted");
        } catch (IllegalArgumentException expected) {
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
