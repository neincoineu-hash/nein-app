package eu.neincoin.app;

import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.ImageProxy;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;

import com.google.android.gms.tasks.Tasks;
import com.google.common.util.concurrent.ListenableFuture;
import com.google.mlkit.vision.barcode.BarcodeScanner;
import com.google.mlkit.vision.barcode.BarcodeScanning;
import com.google.mlkit.vision.barcode.common.Barcode;
import com.google.mlkit.vision.common.InputImage;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

@androidx.annotation.OptIn(markerClass = androidx.camera.core.ExperimentalGetImage.class)
public final class SolanaPayScanActivity extends BaseActivity {
    private static final int REQUEST_CAMERA = 742;
    static final int REQUEST_QR_IMAGE = 743;

    private final ExecutorService cameraExecutor = Executors.newSingleThreadExecutor();
    private BarcodeScanner barcodeScanner;
    private ProcessCameraProvider cameraProvider;
    private PreviewView previewView;
    private LinearLayout scanContent;
    private ScrollView confirmationScroll;
    private LinearLayout confirmationContent;
    private TextView scanStatus;
    private TextView confirmationStatus;
    private TextView heading;
    private Button permissionButton;
    private ImageButton galleryButton;
    private boolean handlingCode;
    private SolanaPay.Transfer transfer;

    @Override protected int lockScope() {
        return BiometricLockStore.WALLET;
    }

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ThemeStore.applyWindow(this);
        barcodeScanner = BarcodeScanning.getClient();

        LinearLayout root = AppUi.vertical(this);
        root.setFitsSystemWindows(true);
        root.setBackgroundColor(ThemeStore.background(this));
        LinearLayout top = AppUi.horizontal(this);
        ImageButton back = AppUi.iconButton(this, R.drawable.ic_back, getString(R.string.back));
        back.setOnClickListener(view -> finish());
        top.addView(back);
        heading = AppUi.heading(this, LanguageStore.text(this, LanguageStore.SCAN_SOLANA_PAY));
        top.addView(heading, new LinearLayout.LayoutParams(0, -2, 1));
        galleryButton = AppUi.iconButton(this, R.drawable.ic_gallery,
                LanguageStore.text(this, LanguageStore.SELECT_QR_FROM_GALLERY));
        galleryButton.setOnClickListener(view -> selectQrImage());
        top.addView(galleryButton);
        root.addView(top, new LinearLayout.LayoutParams(-1, AppUi.dp(this, 56)));

        scanContent = AppUi.vertical(this);
        scanContent.setPadding(AppUi.dp(this, 16), AppUi.dp(this, 8), AppUi.dp(this, 16), AppUi.dp(this, 16));
        previewView = new PreviewView(this);
        scanContent.addView(previewView, new LinearLayout.LayoutParams(-1, 0, 1));
        scanStatus = AppUi.text(this, "", 15, ThemeStore.muted(this));
        scanStatus.setPadding(0, AppUi.dp(this, 12), 0, 0);
        scanContent.addView(scanStatus);
        permissionButton = actionButton(LanguageStore.GRANT_CAMERA_PERMISSION);
        permissionButton.setVisibility(View.GONE);
        permissionButton.setOnClickListener(view -> requestCameraPermission());
        scanContent.addView(permissionButton);
        root.addView(scanContent, new LinearLayout.LayoutParams(-1, 0, 1));

        confirmationScroll = new ScrollView(this);
        confirmationContent = AppUi.vertical(this);
        confirmationContent.setPadding(AppUi.dp(this, 16), AppUi.dp(this, 8),
                AppUi.dp(this, 16), AppUi.dp(this, 16));
        confirmationScroll.addView(confirmationContent, new ScrollView.LayoutParams(-1, -2));
        confirmationScroll.setVisibility(View.GONE);
        root.addView(confirmationScroll, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED) {
            startCamera();
        } else {
            requestCameraPermission();
        }
    }

    private Button actionButton(int label) {
        Button button = new Button(this);
        button.setText(LanguageStore.text(this, label));
        button.setTextColor(ThemeStore.buttonText(this));
        button.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                ThemeStore.buttonBackground(this)));
        button.setAllCaps(false);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, AppUi.dp(this, 46));
        params.setMargins(0, AppUi.dp(this, 12), 0, 0);
        button.setLayoutParams(params);
        return button;
    }

    private void requestCameraPermission() {
        requestPermissions(new String[]{Manifest.permission.CAMERA}, REQUEST_CAMERA);
    }

    @Override public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
                                                     @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != REQUEST_CAMERA) return;
        if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            scanStatus.setText("");
            permissionButton.setVisibility(View.GONE);
            startCamera();
        } else {
            scanStatus.setText(LanguageStore.text(this, LanguageStore.CAMERA_PERMISSION_REQUIRED));
            permissionButton.setVisibility(View.VISIBLE);
        }
    }

    private void selectQrImage() {
        handlingCode = true;
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("image/*");
        try {
            startActivityForResult(intent, REQUEST_QR_IMAGE);
        } catch (ActivityNotFoundException error) {
            handlingCode = false;
            scanStatus.setText(LanguageStore.text(this, LanguageStore.QR_IMAGE_FAILED));
        }
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQUEST_QR_IMAGE) return;
        if (resultCode != Activity.RESULT_OK || data == null || data.getData() == null) {
            handlingCode = false;
            galleryButton.setEnabled(true);
            return;
        }
        readQrImage(data.getData());
    }

    private void readQrImage(Uri uri) {
        handlingCode = true;
        galleryButton.setEnabled(false);
        scanStatus.setText(LanguageStore.text(this, LanguageStore.LOADING));
        cameraExecutor.execute(() -> {
            String scanned = null;
            int errorLabel = LanguageStore.QR_NOT_FOUND;
            try {
                Bitmap bitmap = decodeGalleryBitmap(uri);
                try {
                    List<Barcode> barcodes = Tasks.await(barcodeScanner.process(
                            InputImage.fromBitmap(bitmap, 0)), 20, TimeUnit.SECONDS);
                    for (Barcode barcode : barcodes) {
                        if (barcode.getRawValue() != null && !barcode.getRawValue().isEmpty()) {
                            scanned = barcode.getRawValue();
                            break;
                        }
                    }
                } finally {
                    bitmap.recycle();
                }
            } catch (IOException error) {
                errorLabel = LanguageStore.QR_IMAGE_FAILED;
            } catch (Exception ignored) {
            }
            String result = scanned;
            int finalErrorLabel = errorLabel;
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                galleryButton.setEnabled(true);
                if (result == null) {
                    scanStatus.setText(LanguageStore.text(this, finalErrorLabel));
                    handlingCode = false;
                } else {
                    handleScannedValue(result);
                }
            });
        });
    }

    private Bitmap decodeGalleryBitmap(Uri uri) throws IOException {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        try (InputStream input = getContentResolver().openInputStream(uri)) {
            if (input == null) throw new IOException("Cannot open image");
            BitmapFactory.decodeStream(input, null, bounds);
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw new IOException("Invalid image");
        int sampleSize = 1;
        while (bounds.outWidth / sampleSize > 2048 || bounds.outHeight / sampleSize > 2048) {
            sampleSize *= 2;
        }
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sampleSize;
        options.inPreferredConfig = Bitmap.Config.ARGB_8888;
        Bitmap decoded;
        try (InputStream input = getContentResolver().openInputStream(uri)) {
            if (input == null) throw new IOException("Cannot open image");
            decoded = BitmapFactory.decodeStream(input, null, options);
        }
        if (decoded == null) throw new IOException("Cannot decode image");
        float scale = Math.min(1f, 2048f / Math.max(decoded.getWidth(), decoded.getHeight()));
        if (scale < 1f) {
            Bitmap scaled = Bitmap.createScaledBitmap(decoded,
                    Math.max(1, Math.round(decoded.getWidth() * scale)),
                    Math.max(1, Math.round(decoded.getHeight() * scale)), true);
            decoded.recycle();
            return scaled;
        }
        return decoded;
    }

    @androidx.camera.core.ExperimentalGetImage
    private void startCamera() {
        ListenableFuture<ProcessCameraProvider> providerFuture = ProcessCameraProvider.getInstance(this);
        providerFuture.addListener(() -> {
            if (isDestroyed()) return;
            try {
                cameraProvider = providerFuture.get();
                Preview preview = new Preview.Builder().build();
                preview.setSurfaceProvider(previewView.getSurfaceProvider());
                ImageAnalysis analysis = new ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build();
                analysis.setAnalyzer(cameraExecutor, this::analyzeImage);
                cameraProvider.unbindAll();
                cameraProvider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis);
            } catch (Exception error) {
                scanStatus.setText(LanguageStore.text(this, LanguageStore.CAMERA_FAILED));
            }
        }, ContextCompat.getMainExecutor(this));
    }

    @androidx.camera.core.ExperimentalGetImage
    private void analyzeImage(ImageProxy imageProxy) {
        if (handlingCode || imageProxy.getImage() == null) {
            imageProxy.close();
            return;
        }
        handlingCode = true;
        InputImage image = InputImage.fromMediaImage(imageProxy.getImage(),
                imageProxy.getImageInfo().getRotationDegrees());
        barcodeScanner.process(image)
                .addOnSuccessListener(this::handleBarcodes)
                .addOnFailureListener(error -> handlingCode = false)
                .addOnCompleteListener(ignored -> imageProxy.close());
    }

    private void handleBarcodes(List<Barcode> barcodes) {
        for (Barcode barcode : barcodes) {
            String value = barcode.getRawValue();
            if (value != null && !value.isEmpty()) {
                String scanned = value;
                runOnUiThread(() -> handleScannedValue(scanned));
                return;
            }
        }
        handlingCode = false;
    }

    void handleScannedValue(String value) {
        try {
            transfer = SolanaPay.parseTransferUri(value);
            showConfirmation(transfer);
        } catch (IllegalArgumentException error) {
            scanStatus.setText(LanguageStore.text(this, LanguageStore.INVALID_SOLANA_PAY_URI));
            handlingCode = false;
        }
    }

    private void showConfirmation(SolanaPay.Transfer payment) {
        handlingCode = true;
        if (cameraProvider != null) cameraProvider.unbindAll();
        heading.setText(LanguageStore.text(this, LanguageStore.CONFIRM_SOLANA_PAY));
        scanContent.setVisibility(View.GONE);
        confirmationScroll.setVisibility(View.VISIBLE);
        confirmationContent.removeAllViews();
        LinearLayout card = AppUi.card(this);
        addDetail(card, LanguageStore.ADDRESS, payment.address);
        addDetail(card, LanguageStore.ASSET, payment.asset == SolanaPay.Asset.NEIN ? "N€IN" : "SOL");
        addDetail(card, LanguageStore.AMOUNT, payment.amount.isEmpty() ? "—" : payment.amount);
        if (!payment.label.isEmpty()) addDetail(card, LanguageStore.LABEL, payment.label);
        if (!payment.message.isEmpty()) addDetail(card, LanguageStore.MESSAGE, payment.message);
        if (!payment.memo.isEmpty()) addDetail(card, LanguageStore.MEMO, payment.memo);
        addDetail(card, LanguageStore.PAYMENT_URI, payment.originalUri);
        confirmationStatus = AppUi.text(this, "", 14, ThemeStore.muted(this));
        card.addView(confirmationStatus);
        Button open = actionButton(LanguageStore.OPEN_IN_PHANTOM);
        open.setOnClickListener(view -> openInPhantom());
        card.addView(open);
        confirmationContent.addView(card);
    }

    private void addDetail(LinearLayout card, int label, String value) {
        card.addView(AppUi.sectionHeading(this, LanguageStore.text(this, label)));
        TextView view = AppUi.text(this, value, 15, ThemeStore.text(this));
        view.setTextIsSelectable(true);
        card.addView(view);
    }

    static Intent phantomIntent(SolanaPay.Transfer payment) {
        return SendPaymentActivity.phantomIntent(payment);
    }

    private void openInPhantom() {
        if (transfer == null) return;
        try {
            startActivity(phantomIntent(transfer));
            confirmationStatus.setText(LanguageStore.text(this,
                    SendPaymentActivity.handoffStatus(transfer)));
        } catch (ActivityNotFoundException error) {
            confirmationStatus.setText(LanguageStore.text(this, LanguageStore.PHANTOM_NOT_FOUND));
        }
    }

    @Override protected void onDestroy() {
        if (cameraProvider != null) cameraProvider.unbindAll();
        if (barcodeScanner != null) barcodeScanner.close();
        cameraExecutor.shutdownNow();
        super.onDestroy();
    }
}
