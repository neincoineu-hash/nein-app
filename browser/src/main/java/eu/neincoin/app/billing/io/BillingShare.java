package eu.neincoin.app.billing.io;

import android.content.Context;
import android.net.Uri;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.UUID;

import eu.neincoin.app.billing.data.BillingFiles;

public final class BillingShare {
    private BillingShare() {}

    public static Uri uriForFile(Context context, File source) throws IOException {
        File directory = new File(context.getCacheDir(), "billing-share");
        if (!directory.isDirectory() && !directory.mkdirs()) throw new IOException("Share storage unavailable");
        String name = source.getName().replaceAll("[^A-Za-z0-9._-]", "_");
        File destination = new File(directory, UUID.randomUUID() + "-" + name);
        try (BillingFiles.Plaintext plaintext = BillingFiles.materializePlaintext(context, source);
             FileInputStream input = new FileInputStream(plaintext.file());
             FileOutputStream output = new FileOutputStream(destination)) {
            byte[] buffer = new byte[16384];
            int read;
            while ((read = input.read(buffer)) != -1) output.write(buffer, 0, read);
            output.getFD().sync();
        } catch (IOException | RuntimeException error) {
            destination.delete();
            throw error;
        }
        return Uri.parse("content://" + context.getPackageName() + ".billing-share/" + destination.getName());
    }

    public static void clear(Context context) {
        File[] files = new File(context.getCacheDir(), "billing-share").listFiles();
        if (files == null) return;
        for (File file : files) if (file.isFile()) file.delete();
    }
}
