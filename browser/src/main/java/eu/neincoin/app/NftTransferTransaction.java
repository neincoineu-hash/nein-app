package eu.neincoin.app;

import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;

final class NftTransferTransaction {
    static final String TOKEN_PROGRAM = "TokenkegQfeZyiNwAJbNbGKPFXCWuBvf9Ss623VQ5DA";
    static final String TOKEN_2022_PROGRAM = "TokenzQdBNbLqP5VEhdkAS6EPFLC1PHnBqCXEpPxuEb";
    static final String ATA_PROGRAM = "ATokenGPvbdGVxr1b2hvZbsiqW5xWH25efTNsLJA8knL";
    static final String SYSTEM_PROGRAM = "11111111111111111111111111111111";
    private static final byte[] PDA_MARKER = "ProgramDerivedAddress".getBytes(StandardCharsets.UTF_8);
    private static final int MAX_TRANSACTION_BYTES = 1232;
    private static final BigInteger FIELD = BigInteger.ONE.shiftLeft(255).subtract(BigInteger.valueOf(19));
    private static final BigInteger CURVE_D = BigInteger.valueOf(-121665)
            .multiply(BigInteger.valueOf(121666).modInverse(FIELD)).mod(FIELD);
    private static final BigInteger SQRT_M1 = BigInteger.valueOf(2).modPow(
            FIELD.subtract(BigInteger.ONE).shiftRight(2), FIELD);

    private NftTransferTransaction() {}

    static byte[] build(NftTransfer.Preflight preflight) {
        if (preflight == null || !Base58.isSolanaAddress(preflight.assetId)
                || !Base58.isSolanaAddress(preflight.source) || !Base58.isSolanaAddress(preflight.recipient)
                || !Base58.isSolanaAddress(preflight.sourceToken)
                || !Base58.isSolanaAddress(preflight.destinationToken)
                || !Base58.isSolanaAddress(preflight.blockhash) || preflight.lastValidBlockHeight <= 0
                || preflight.minContextSlot < 0 || preflight.source.equals(preflight.recipient)) {
            throw new IllegalArgumentException("Invalid NFT preflight");
        }
        String expectedDestination = associatedTokenAddress(preflight.recipient, preflight.assetId).address;
        if (!expectedDestination.equals(preflight.destinationToken)
                || preflight.sourceToken.equals(preflight.destinationToken)) {
            throw new IllegalArgumentException("NFT destination is not the recipient ATA");
        }
        ArrayList<Instruction> instructions = new ArrayList<>();
        if (preflight.createAta) instructions.add(createAta(preflight));
        instructions.add(transferChecked(preflight));
        byte[] transaction = compile(preflight.source, preflight.blockhash, instructions);
        if (transaction.length > MAX_TRANSACTION_BYTES) {
            throw new IllegalArgumentException("NFT transaction exceeds legacy size limit");
        }
        return transaction;
    }

    static byte[] compileMessage(String feePayer, String blockhash, ArrayList<Instruction> instructions) {
        if (!Base58.isSolanaAddress(feePayer)) throw new IllegalArgumentException("Invalid fee payer");
        byte[] blockhashBytes = Base58.decodeAddress(blockhash);
        if (instructions == null || instructions.isEmpty()) {
            throw new IllegalArgumentException("Missing NFT instructions");
        }
        LinkedHashMap<Key, Account> accounts = new LinkedHashMap<>();
        addAccount(accounts, feePayer, true, true);
        for (Instruction instruction : instructions) {
            if (!Base58.isSolanaAddress(instruction.programId)) {
                throw new IllegalArgumentException("Invalid instruction program");
            }
            for (AccountMeta meta : instruction.accounts) {
                addAccount(accounts, meta.address, meta.writable, meta.signer);
            }
            addAccount(accounts, instruction.programId, false, false);
        }

        ArrayList<Account> ordered = new ArrayList<>(accounts.values());
        ArrayList<Account> compiled = new ArrayList<>();
        appendAccounts(compiled, ordered, true, true);
        appendAccounts(compiled, ordered, true, false);
        appendAccounts(compiled, ordered, false, true);
        appendAccounts(compiled, ordered, false, false);
        int readonlyUnsigned = 0;
        for (Account account : compiled) {
            if (!account.signer && !account.writable) readonlyUnsigned++;
        }
        LinkedHashMap<Key, Integer> indexes = new LinkedHashMap<>();
        for (int index = 0; index < compiled.size(); index++) {
            indexes.put(new Key(Base58.decodeAddress(compiled.get(index).address)), index);
        }

        ByteArrayOutputStream message = new ByteArrayOutputStream();
        message.write(1);
        message.write(0);
        message.write(readonlyUnsigned);
        write(message, shortVec(compiled.size()));
        for (Account account : compiled) write(message, Base58.decodeAddress(account.address));
        write(message, blockhashBytes);
        write(message, shortVec(instructions.size()));
        for (Instruction instruction : instructions) {
            Integer programIndex = indexes.get(new Key(Base58.decodeAddress(instruction.programId)));
            if (programIndex == null || programIndex > 255) {
                throw new IllegalArgumentException("Cannot compile NFT program index");
            }
            message.write(programIndex);
            write(message, shortVec(instruction.accounts.size()));
            for (AccountMeta meta : instruction.accounts) {
                Integer index = indexes.get(new Key(Base58.decodeAddress(meta.address)));
                if (index == null || index > 255) {
                    throw new IllegalArgumentException("Cannot compile NFT account index");
                }
                message.write(index);
            }
            write(message, shortVec(instruction.data.length));
            write(message, instruction.data);
        }
        return message.toByteArray();
    }

    private static byte[] compile(String feePayer, String blockhash, ArrayList<Instruction> instructions) {
        byte[] message = compileMessage(feePayer, blockhash, instructions);
        ByteArrayOutputStream transaction = new ByteArrayOutputStream();
        write(transaction, shortVec(1));
        transaction.write(new byte[64], 0, 64);
        write(transaction, message);
        return transaction.toByteArray();
    }

    private static Instruction createAta(NftTransfer.Preflight preflight) {
        ArrayList<AccountMeta> accounts = new ArrayList<>();
        accounts.add(new AccountMeta(preflight.source, true, true));
        accounts.add(new AccountMeta(preflight.destinationToken, true, false));
        accounts.add(new AccountMeta(preflight.recipient, false, false));
        accounts.add(new AccountMeta(preflight.assetId, false, false));
        accounts.add(new AccountMeta(SYSTEM_PROGRAM, false, false));
        accounts.add(new AccountMeta(TOKEN_PROGRAM, false, false));
        return new Instruction(ATA_PROGRAM, accounts, new byte[]{1});
    }

    private static Instruction transferChecked(NftTransfer.Preflight preflight) {
        ArrayList<AccountMeta> accounts = new ArrayList<>();
        accounts.add(new AccountMeta(preflight.sourceToken, true, false));
        accounts.add(new AccountMeta(preflight.assetId, false, false));
        accounts.add(new AccountMeta(preflight.destinationToken, true, false));
        accounts.add(new AccountMeta(preflight.source, false, true));
        byte[] data = new byte[10];
        data[0] = 12;
        byte[] amount = u64LittleEndian(1);
        System.arraycopy(amount, 0, data, 1, amount.length);
        data[9] = 0;
        return new Instruction(TOKEN_PROGRAM, accounts, data);
    }

    static Pda associatedTokenAddress(String owner, String mint) {
        if (!Base58.isSolanaAddress(owner) || !Base58.isSolanaAddress(mint)) {
            throw new IllegalArgumentException("Invalid ATA owner or mint");
        }
        return findProgramAddress(new byte[][]{
                Base58.decodeAddress(owner), Base58.decodeAddress(TOKEN_PROGRAM), Base58.decodeAddress(mint)
        }, Base58.decodeAddress(ATA_PROGRAM));
    }

    static Pda findProgramAddress(byte[][] seeds, byte[] programId) {
        if (seeds == null || programId == null || programId.length != 32 || seeds.length > 15) {
            throw new IllegalArgumentException("Invalid PDA input");
        }
        for (byte[] seed : seeds) {
            if (seed == null || seed.length > 32) throw new IllegalArgumentException("Invalid PDA seed");
        }
        for (int bump = 255; bump >= 0; bump--) {
            byte[][] candidate = Arrays.copyOf(seeds, seeds.length + 1);
            candidate[seeds.length] = new byte[]{(byte) bump};
            byte[] address = createProgramAddress(candidate, programId);
            if (!isOnCurve(address)) return new Pda(Base58.encode(address), bump);
        }
        throw new IllegalArgumentException("No viable PDA bump");
    }

    static byte[] createProgramAddress(byte[][] seeds, byte[] programId) {
        if (seeds == null || programId == null || programId.length != 32 || seeds.length > 16) {
            throw new IllegalArgumentException("Invalid PDA input");
        }
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            for (byte[] seed : seeds) {
                if (seed == null || seed.length > 32) throw new IllegalArgumentException("Invalid PDA seed");
                digest.update(seed);
            }
            digest.update(programId);
            digest.update(PDA_MARKER);
            return digest.digest();
        } catch (GeneralSecurityException error) {
            throw new IllegalStateException("SHA-256 unavailable", error);
        }
    }

    static boolean isOnCurve(byte[] compressed) {
        if (compressed == null || compressed.length != 32) return false;
        boolean negative = (compressed[31] & 0x80) != 0;
        byte[] littleEndianY = compressed.clone();
        littleEndianY[31] &= 0x7f;
        reverse(littleEndianY);
        BigInteger y = new BigInteger(1, littleEndianY);
        if (y.compareTo(FIELD) >= 0) return false;
        BigInteger ySquared = y.multiply(y).mod(FIELD);
        BigInteger denominator = CURVE_D.multiply(ySquared).add(BigInteger.ONE).mod(FIELD);
        if (denominator.signum() == 0) return false;
        BigInteger xSquared = ySquared.subtract(BigInteger.ONE).multiply(denominator.modInverse(FIELD)).mod(FIELD);
        if (xSquared.signum() == 0) return !negative;
        BigInteger x = xSquared.modPow(FIELD.add(BigInteger.valueOf(3)).shiftRight(3), FIELD);
        if (!x.multiply(x).mod(FIELD).equals(xSquared)) x = x.multiply(SQRT_M1).mod(FIELD);
        return x.multiply(x).mod(FIELD).equals(xSquared);
    }

    static byte[] shortVec(int value) {
        if (value < 0) throw new IllegalArgumentException("Negative shortvec value");
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        int remaining = value;
        do {
            int element = remaining & 0x7f;
            remaining >>>= 7;
            if (remaining != 0) element |= 0x80;
            output.write(element);
        } while (remaining != 0);
        return output.toByteArray();
    }

    static byte[] u64LittleEndian(long value) {
        byte[] result = new byte[8];
        long remaining = value;
        for (int index = 0; index < result.length; index++) {
            result[index] = (byte) (remaining & 0xff);
            remaining >>>= 8;
        }
        return result;
    }

    private static void addAccount(LinkedHashMap<Key, Account> accounts, String address,
            boolean writable, boolean signer) {
        if (!Base58.isSolanaAddress(address)) throw new IllegalArgumentException("Invalid account address");
        Key key = new Key(Base58.decodeAddress(address));
        Account existing = accounts.get(key);
        if (existing == null) accounts.put(key, new Account(address, writable, signer));
        else {
            existing.writable |= writable;
            existing.signer |= signer;
        }
    }

    private static void appendAccounts(ArrayList<Account> output, ArrayList<Account> input,
            boolean writable, boolean signer) {
        for (Account account : input) {
            if (account.writable == writable && account.signer == signer) output.add(account);
        }
    }

    private static void reverse(byte[] bytes) {
        for (int left = 0, right = bytes.length - 1; left < right; left++, right--) {
            byte value = bytes[left];
            bytes[left] = bytes[right];
            bytes[right] = value;
        }
    }

    private static void write(ByteArrayOutputStream output, byte[] bytes) {
        output.write(bytes, 0, bytes.length);
    }

    static final class Pda {
        final String address;
        final int bump;

        Pda(String address, int bump) {
            this.address = address;
            this.bump = bump;
        }
    }

    static final class AccountMeta {
        final String address;
        final boolean writable;
        final boolean signer;

        AccountMeta(String address, boolean writable, boolean signer) {
            this.address = address;
            this.writable = writable;
            this.signer = signer;
        }
    }

    static final class Instruction {
        final String programId;
        final ArrayList<AccountMeta> accounts;
        final byte[] data;

        Instruction(String programId, ArrayList<AccountMeta> accounts, byte[] data) {
            this.programId = programId;
            this.accounts = accounts;
            this.data = data.clone();
        }
    }

    private static final class Account {
        final String address;
        boolean writable;
        boolean signer;

        Account(String address, boolean writable, boolean signer) {
            this.address = address;
            this.writable = writable;
            this.signer = signer;
        }
    }

    private static final class Key {
        final byte[] bytes;
        final int hash;

        Key(byte[] bytes) {
            this.bytes = bytes.clone();
            hash = Arrays.hashCode(this.bytes);
        }

        @Override public int hashCode() {
            return hash;
        }

        @Override public boolean equals(Object other) {
            return other instanceof Key && Arrays.equals(bytes, ((Key) other).bytes);
        }
    }
}
