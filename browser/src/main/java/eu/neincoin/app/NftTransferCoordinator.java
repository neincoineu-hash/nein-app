package eu.neincoin.app;

import java.io.IOException;
import java.util.Arrays;

final class NftTransferCoordinator {
    enum Status {
        REVIEW,
        SUBMITTING,
        SUBMITTED,
        UNKNOWN,
        CANCELLED,
        REJECTED,
        PENDING,
        CONFIRMED,
        FINALIZED,
        FAILED,
        EXPIRED,
        MISMATCH
    }

    interface Wallet {
        byte[][] authorize() throws Exception;
        Submission signAndSend(byte[] transaction, int minContextSlot) throws Exception;
    }

    static final class Submission {
        final byte[][] signatures;

        Submission(byte[][] signatures) {
            this.signatures = signatures;
        }
    }

    static final class SubmissionException extends Exception {
        final byte[][] signatures;

        SubmissionException(String message, byte[][] signatures) {
            super(message);
            this.signatures = signatures;
        }

        SubmissionException(String message, Throwable cause, byte[][] signatures) {
            super(message, cause);
            this.signatures = signatures;
        }
    }

    static final class Result {
        final Status status;
        final NftTransfer.Preflight preflight;
        final String signature;
        final NftTransfer.Rejection rejection;

        Result(Status status, NftTransfer.Preflight preflight, String signature,
                NftTransfer.Rejection rejection) {
            this.status = status;
            this.preflight = preflight;
            this.signature = signature;
            this.rejection = rejection;
        }
    }

    private NftTransferCoordinator() {}

    static Result confirm(NftTransfer.Preflight reviewed, boolean authorizedSource,
            NftTransfer.Rpc rpc, Wallet wallet) {
        if (reviewed == null || wallet == null) {
            return new Result(Status.REJECTED, reviewed, "", NftTransfer.Rejection.UNSUPPORTED);
        }
        NftTransfer.Preflight fresh;
        try {
            fresh = NftTransfer.preflight(rpc, reviewed.assetId, reviewed.source, reviewed.recipient,
                    authorizedSource);
            if (!reviewed.samePlan(fresh)) {
                return new Result(Status.REJECTED, fresh, "", NftTransfer.Rejection.OWNER_CHANGED);
            }
        } catch (NftTransfer.TransferRejection error) {
            return new Result(Status.REJECTED, reviewed, "", error.reason);
        } catch (IOException | RuntimeException error) {
            return new Result(Status.REJECTED, reviewed, "", NftTransfer.Rejection.RPC);
        }

        byte[] transaction;
        try {
            transaction = NftTransferTransaction.build(fresh);
        } catch (RuntimeException error) {
            return new Result(Status.REJECTED, fresh, "", NftTransfer.Rejection.UNSUPPORTED);
        }

        byte[][] accounts;
        try {
            accounts = wallet.authorize();
        } catch (Exception error) {
            return new Result(Status.CANCELLED, fresh, "", null);
        }
        if (!hasExactExpectedAccount(accounts, fresh.source)) {
            return new Result(Status.CANCELLED, fresh, "", NftTransfer.Rejection.OWNER_CHANGED);
        }

        try {
            Submission submission = wallet.signAndSend(transaction, fresh.minContextSlot);
            String signature = singleSignature(submission == null ? null : submission.signatures);
            if (signature.isEmpty()) return new Result(Status.UNKNOWN, fresh, "", null);
            return new Result(Status.SUBMITTED, fresh, signature, null);
        } catch (SubmissionException error) {
            return new Result(Status.UNKNOWN, fresh, singleSignature(error.signatures), null);
        } catch (Exception error) {
            return new Result(Status.UNKNOWN, fresh, "", null);
        }
    }

    static boolean hasExactExpectedAccount(byte[][] accounts, String expectedSource) {
        if (accounts == null || !Base58.isSolanaAddress(expectedSource)) return false;
        byte[] expected = Base58.decodeAddress(expectedSource);
        int matches = 0;
        for (byte[] account : accounts) {
            if (Arrays.equals(expected, account)) matches++;
        }
        return matches == 1;
    }

    private static String singleSignature(byte[][] signatures) {
        if (signatures == null || signatures.length != 1 || signatures[0] == null
                || signatures[0].length != 64) return "";
        return Base58.encode(signatures[0]);
    }
}
