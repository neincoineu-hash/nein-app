package eu.neincoin.app.billing.expense;

import android.graphics.Bitmap;

import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

import java.util.concurrent.ExecutionException;

final class ExpenseOcr implements AutoCloseable {
    interface Recognizer {
        String recognize(Bitmap bitmap) throws Exception;
    }

    private final TextRecognizer recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);

    String recognize(Bitmap bitmap) throws Exception {
        try {
            return Tasks.await(recognizer.process(InputImage.fromBitmap(bitmap, 0))).getText();
        } catch (ExecutionException error) {
            Throwable cause = error.getCause();
            if (cause instanceof Exception) throw (Exception) cause;
            throw error;
        }
    }

    @Override public void close() {
        recognizer.close();
    }
}
