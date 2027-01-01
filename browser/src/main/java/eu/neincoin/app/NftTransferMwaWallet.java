package eu.neincoin.app;

import android.net.Uri;

import com.solana.mobilewalletadapter.clientlib.protocol.MobileWalletAdapterClient;
import com.solana.mobilewalletadapter.clientlib.scenario.LocalAssociationScenario;
import com.solana.mobilewalletadapter.common.ProtocolContract;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

final class NftTransferMwaWallet implements NftTransferCoordinator.Wallet {
    private final LocalAssociationScenario scenario;
    private final String applicationName;
    private MobileWalletAdapterClient client;

    NftTransferMwaWallet(LocalAssociationScenario scenario, String applicationName) {
        this.scenario = scenario;
        this.applicationName = applicationName;
    }

    @Override public byte[][] authorize() throws Exception {
        MobileWalletAdapterClient.AuthorizationResult result = client().authorize(
                Uri.parse("https://neincoin.eu"), Uri.parse("assets/nein_icon_64.png"), applicationName,
                ProtocolContract.CHAIN_SOLANA_MAINNET, null, null, null, null)
                .get(60, TimeUnit.SECONDS);
        if (result.accounts == null) return null;
        byte[][] accounts = new byte[result.accounts.length][];
        for (int index = 0; index < result.accounts.length; index++) {
            accounts[index] = result.accounts[index].publicKey;
        }
        return accounts;
    }

    @Override public NftTransferCoordinator.Submission signAndSend(byte[] transaction, int minContextSlot)
            throws Exception {
        try {
            MobileWalletAdapterClient.SignAndSendTransactionsResult result = client()
                    .signAndSendTransactions(new byte[][]{transaction}, minContextSlot,
                            "confirmed", false, null, null)
                    .get(60, TimeUnit.SECONDS);
            return new NftTransferCoordinator.Submission(result.signatures);
        } catch (ExecutionException error) {
            if (error.getCause() instanceof MobileWalletAdapterClient.NotSubmittedException) {
                MobileWalletAdapterClient.NotSubmittedException notSubmitted =
                        (MobileWalletAdapterClient.NotSubmittedException) error.getCause();
                throw new NftTransferCoordinator.SubmissionException("Wallet returned NotSubmitted",
                        error, notSubmitted.signatures);
            }
            throw new NftTransferCoordinator.SubmissionException("Ambiguous wallet submission", error, null);
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            throw new NftTransferCoordinator.SubmissionException("Interrupted wallet submission", error, null);
        } catch (NftTransferCoordinator.SubmissionException error) {
            throw error;
        } catch (Exception error) {
            throw new NftTransferCoordinator.SubmissionException("Ambiguous wallet submission", error, null);
        }
    }

    private MobileWalletAdapterClient client() throws Exception {
        if (client == null) client = scenario.start().get(60, TimeUnit.SECONDS);
        return client;
    }
}
