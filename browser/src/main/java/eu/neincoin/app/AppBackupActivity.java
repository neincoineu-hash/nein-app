package eu.neincoin.app;

import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.InputType;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.text.DateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import eu.neincoin.app.billing.io.BillingShare;

public final class AppBackupActivity extends BaseActivity {
    private static final int REQUEST_RESTORE = 751;
    private static final int REQUEST_VALIDATE = 752;
    private static final String STATE_BACKUP = "app-backup-file";

    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private Button exportButton;
    private Button restoreButton;
    private Button validateButton;
    private Button shareButton;
    private TextView lastBackupAt;
    private TextView status;
    private File lastBackup;
    private boolean busy;
    private boolean destroyed;

    public static Intent intent(Context context) {
        return new Intent(context, AppBackupActivity.class);
    }

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ThemeStore.applyWindow(this);
        if (savedInstanceState != null) {
            String path = savedInstanceState.getString(STATE_BACKUP);
            if (path != null) {
                File saved = new File(path);
                if (saved.isFile()) lastBackup = saved;
            }
        }

        LinearLayout root = AppUi.vertical(this);
        root.setFitsSystemWindows(true);
        root.setBackgroundColor(ThemeStore.background(this));
        LinearLayout top = AppUi.horizontal(this);
        ImageButton back = AppUi.iconButton(this, R.drawable.ic_back, getString(R.string.back));
        back.setOnClickListener(view -> finish());
        top.addView(back);
        top.addView(AppUi.heading(this, text(AppBackupText.TITLE)),
                new LinearLayout.LayoutParams(0, -2, 1));
        root.addView(top, new LinearLayout.LayoutParams(-1, AppUi.dp(this, 56)));

        ScrollView scroll = new ScrollView(this);
        LinearLayout content = AppUi.vertical(this);
        content.setPadding(AppUi.dp(this, 16), AppUi.dp(this, 16),
                AppUi.dp(this, 16), AppUi.dp(this, 16));
        scroll.addView(content, new ScrollView.LayoutParams(-1, -2));
        LinearLayout card = AppUi.card(this);
        TextView warning = AppUi.text(this, text(AppBackupText.WARNING), 14, ThemeStore.muted(this));
        warning.setPadding(0, 0, 0, AppUi.dp(this, 12));
        card.addView(warning);
        exportButton = actionButton(AppBackupText.EXPORT, view -> promptExportPassword());
        restoreButton = actionButton(AppBackupText.RESTORE, view -> chooseBackup(REQUEST_RESTORE));
        validateButton = actionButton(AppBackupText.VALIDATE, view -> chooseBackup(REQUEST_VALIDATE));
        validateButton.setTag("app-backup-validate");
        shareButton = actionButton(AppBackupText.SHARE, view -> shareBackup());
        shareButton.setEnabled(lastBackup != null);
        card.addView(exportButton, new LinearLayout.LayoutParams(-1, AppUi.dp(this, 52)));
        lastBackupAt = AppUi.text(this, lastBackupText(), 14, ThemeStore.muted(this));
        lastBackupAt.setTag("app-backup-last-successful");
        card.addView(lastBackupAt);
        card.addView(restoreButton, new LinearLayout.LayoutParams(-1, AppUi.dp(this, 52)));
        card.addView(validateButton, new LinearLayout.LayoutParams(-1, AppUi.dp(this, 52)));
        card.addView(shareButton, new LinearLayout.LayoutParams(-1, AppUi.dp(this, 52)));
        status = AppUi.text(this, "", 14, ThemeStore.muted(this));
        status.setPadding(0, AppUi.dp(this, 12), 0, 0);
        card.addView(status);
        content.addView(card);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
    }

    @Override protected int lockScope() {
        return BiometricLockStore.WALLET;
    }

    @Override protected int[] lockScopes() {
        return new int[]{BiometricLockStore.WALLET, BiometricLockStore.BILLING};
    }

    private void promptExportPassword() {
        LinearLayout fields = AppUi.vertical(this);
        int padding = AppUi.dp(this, 20);
        fields.setPadding(padding, 0, padding, 0);
        EditText password = passwordField(AppBackupText.PASSWORD);
        EditText confirmation = passwordField(AppBackupText.CONFIRM_PASSWORD);
        fields.addView(password);
        fields.addView(confirmation);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(text(AppBackupText.EXPORT))
                .setView(fields)
                .setNegativeButton(text(AppBackupText.CANCEL), null)
                .setPositiveButton(text(AppBackupText.EXPORT), null)
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(view -> {
                    String first = password.getText().toString();
                    if (first.length() < 12) {
                        password.setError(text(AppBackupText.PASSWORD_SHORT));
                        return;
                    }
                    if (!first.equals(confirmation.getText().toString())) {
                        confirmation.setError(text(AppBackupText.PASSWORD_MISMATCH));
                        return;
                    }
                    char[] value = first.toCharArray();
                    password.setText("");
                    confirmation.setText("");
                    dialog.dismiss();
                    runExport(value);
                }));
        dialog.show();
    }

    private void runExport(char[] password) {
        setBusy(true);
        worker.execute(() -> {
            try {
                File backup = AppBackup.exportBackup(this, password);
                runOnUiThread(() -> {
                    if (!isActive()) return;
                    lastBackup = backup;
                    lastBackupAt.setText(lastBackupText());
                    setBusy(false);
                    status.setText(text(AppBackupText.CREATED));
                    shareBackup();
                });
            } catch (Exception error) {
                showFailure(false);
            } finally {
                Arrays.fill(password, '\0');
            }
        });
    }

    private void chooseBackup(int requestCode) {
        try {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("*/*");
            startActivityForResult(intent, requestCode);
        } catch (ActivityNotFoundException error) {
            showFailure(false);
        }
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if ((requestCode != REQUEST_RESTORE && requestCode != REQUEST_VALIDATE)
                || resultCode != RESULT_OK || data == null || data.getData() == null) return;
        Uri source = data.getData();
        boolean restore = requestCode == REQUEST_RESTORE;
        try {
            if (AppBackup.isEncryptedBackup(this, source)) promptImportPassword(source, restore);
            else continueWithPassword(source, null, restore);
        } catch (Exception error) {
            showFailure(!restore);
        }
    }

    private void promptImportPassword(Uri source, boolean restore) {
        EditText password = passwordField(AppBackupText.PASSWORD);
        int padding = AppUi.dp(this, 20);
        password.setPadding(padding, 0, padding, 0);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(text(restore ? AppBackupText.RESTORE : AppBackupText.VALIDATE))
                .setView(password)
                .setNegativeButton(text(AppBackupText.CANCEL), null)
                .setPositiveButton(text(restore ? AppBackupText.RESTORE : AppBackupText.VALIDATE), null)
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(view -> {
                    String typed = password.getText().toString();
                    if (typed.isEmpty()) {
                        password.setError(text(AppBackupText.PASSWORD_REQUIRED));
                        return;
                    }
                    char[] value = typed.toCharArray();
                    password.setText("");
                    dialog.dismiss();
                    continueWithPassword(source, value, restore);
                }));
        dialog.show();
    }

    private void continueWithPassword(Uri source, char[] password, boolean restore) {
        if (!restore) {
            runValidation(source, password);
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(text(AppBackupText.CONFIRM_TITLE))
                .setMessage(text(AppBackupText.CONFIRM_MESSAGE))
                .setNegativeButton(text(AppBackupText.CANCEL), (dialog, which) -> clear(password))
                .setPositiveButton(text(AppBackupText.RESTORE),
                        (dialog, which) -> runRestore(source, password))
                .show();
    }

    private void runRestore(Uri source, char[] password) {
        setBusy(true);
        worker.execute(() -> {
            try {
                AppBackup.restoreBackup(this, source, password);
                runOnUiThread(() -> {
                    if (!isActive()) return;
                    setBusy(false);
                    status.setText(text(AppBackupText.RESTORED));
                    ThemeStore.applyWindow(this);
                });
            } catch (Exception error) {
                showFailure(false);
            } finally {
                clear(password);
            }
        });
    }

    private void runValidation(Uri source, char[] password) {
        setBusy(true);
        worker.execute(() -> {
            try {
                AppBackup.validateBackup(this, source, password);
                runOnUiThread(() -> {
                    if (!isActive()) return;
                    setBusy(false);
                    status.setText(text(AppBackupText.VALID));
                });
            } catch (Exception error) {
                showFailure(true);
            } finally {
                clear(password);
            }
        });
    }

    private void shareBackup() {
        File backup = lastBackup;
        if (backup == null || !backup.isFile()) return;
        try {
            Uri uri = BillingShare.uriForFile(this, backup);
            Intent send = new Intent(Intent.ACTION_SEND)
                    .setType("application/octet-stream")
                    .putExtra(Intent.EXTRA_STREAM, uri)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            send.setClipData(ClipData.newRawUri("app-backup", uri));
            Intent chooser = Intent.createChooser(send, text(AppBackupText.SHARE));
            chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(chooser);
        } catch (Exception error) {
            showFailure(false);
        }
    }

    private EditText passwordField(String label) {
        EditText field = new EditText(this);
        field.setHint(text(label));
        field.setSingleLine(true);
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(256)});
        return field;
    }

    private Button actionButton(String label, View.OnClickListener listener) {
        Button button = new Button(this);
        button.setText(text(label));
        button.setTextColor(ThemeStore.buttonText(this));
        button.setBackgroundTintList(android.content.res.ColorStateList.valueOf(ThemeStore.buttonBackground(this)));
        button.setAllCaps(false);
        button.setOnClickListener(listener);
        return button;
    }

    private String lastBackupText() {
        long timestamp = AppBackup.lastSuccessfulBackupAt(this);
        if (timestamp == 0) return text(AppBackupText.LAST_NEVER);
        String value = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT,
                getResources().getConfiguration().getLocales().get(0)).format(new Date(timestamp));
        return String.format(Locale.ROOT, text(AppBackupText.LAST_FORMAT), value);
    }

    private void setBusy(boolean value) {
        busy = value;
        exportButton.setEnabled(!busy);
        restoreButton.setEnabled(!busy);
        validateButton.setEnabled(!busy);
        shareButton.setEnabled(!busy && lastBackup != null);
        status.setText(busy ? text(AppBackupText.WORKING) : "");
    }

    private void showFailure(boolean validation) {
        runOnUiThread(() -> {
            if (!isActive()) return;
            setBusy(false);
            status.setText(text(validation ? AppBackupText.INVALID : AppBackupText.FAILED));
        });
    }

    private boolean isActive() {
        return !destroyed && !isFinishing() && !isDestroyed();
    }

    private String text(String key) {
        return AppBackupText.text(this, key);
    }

    private static void clear(char[] password) {
        if (password != null) Arrays.fill(password, '\0');
    }

    @Override protected void onSaveInstanceState(Bundle outState) {
        if (lastBackup != null) outState.putString(STATE_BACKUP, lastBackup.getAbsolutePath());
        super.onSaveInstanceState(outState);
    }

    @Override protected void onDestroy() {
        destroyed = true;
        worker.shutdownNow();
        super.onDestroy();
    }
}
