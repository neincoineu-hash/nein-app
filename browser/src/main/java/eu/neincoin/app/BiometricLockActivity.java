package eu.neincoin.app;

import android.app.KeyguardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.biometric.BiometricManager;
import androidx.biometric.BiometricPrompt;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.FragmentActivity;

public final class BiometricLockActivity extends FragmentActivity {
    static final int MODE_UNLOCK = 0;
    static final int MODE_ENABLE = 1;
    static final int MODE_DISABLE = 2;
    private static final int REQUEST_CREDENTIAL = 731;
    private static final String EXTRA_MODE = "lock-mode";
    private static final String EXTRA_SCOPE = "lock-scope";

    private BiometricPrompt biometricPrompt;
    private TextView status;
    private Button securitySettings;
    private int mode;
    private int scope;
    private boolean attempted;
    private boolean promptShowing;
    private boolean completed;

    static Intent intent(Context context, int mode, int scope) {
        return new Intent(context, BiometricLockActivity.class)
                .putExtra(EXTRA_MODE, mode)
                .putExtra(EXTRA_SCOPE, scope);
    }

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        mode = getIntent().getIntExtra(EXTRA_MODE, MODE_UNLOCK);
        scope = getIntent().getIntExtra(EXTRA_SCOPE, BiometricLockStore.APP);
        if (scope < BiometricLockStore.APP || scope > BiometricLockStore.WALLET) {
            finish();
            return;
        }
        ThemeStore.applyWindow(this);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        LinearLayout root = AppUi.vertical(this);
        root.setFitsSystemWindows(true);
        root.setGravity(Gravity.CENTER);
        root.setPadding(AppUi.dp(this, 28), AppUi.dp(this, 28), AppUi.dp(this, 28), AppUi.dp(this, 28));
        root.setBackgroundColor(ThemeStore.background(this));
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.mipmap.ic_launcher);
        logo.setContentDescription(getString(R.string.app_name));
        root.addView(logo, new LinearLayout.LayoutParams(AppUi.dp(this, 88), AppUi.dp(this, 88)));
        TextView title = AppUi.heading(this, LanguageStore.text(this, titleLabel()));
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, AppUi.dp(this, 24), 0, AppUi.dp(this, 8));
        root.addView(title);
        TextView subtitle = AppUi.text(this, LanguageStore.text(this, LanguageStore.BIOMETRIC_SUBTITLE),
                16, ThemeStore.muted(this));
        subtitle.setGravity(Gravity.CENTER);
        root.addView(subtitle);
        status = AppUi.text(this, "", 15, ThemeStore.accent(this));
        status.setGravity(Gravity.CENTER);
        status.setPadding(0, AppUi.dp(this, 16), 0, AppUi.dp(this, 8));
        root.addView(status);
        Button unlock = new Button(this);
        unlock.setText(LanguageStore.text(this, LanguageStore.UNLOCK));
        unlock.setTextColor(ThemeStore.buttonText(this));
        unlock.setBackgroundTintList(android.content.res.ColorStateList.valueOf(ThemeStore.buttonBackground(this)));
        unlock.setAllCaps(false);
        unlock.setOnClickListener(view -> authenticate());
        root.addView(unlock, new LinearLayout.LayoutParams(-1, AppUi.dp(this, 52)));
        securitySettings = new Button(this);
        securitySettings.setText(LanguageStore.text(this, LanguageStore.OPEN_SECURITY_SETTINGS));
        securitySettings.setTextColor(ThemeStore.accent(this));
        securitySettings.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        securitySettings.setAllCaps(false);
        securitySettings.setVisibility(View.GONE);
        securitySettings.setOnClickListener(view -> {
            try {
                startActivity(new Intent(Settings.ACTION_SECURITY_SETTINGS));
            } catch (RuntimeException error) {
                status.setText(LanguageStore.text(this, LanguageStore.NO_SCREEN_LOCK));
            }
        });
        root.addView(securitySettings, new LinearLayout.LayoutParams(-1, -2));
        setContentView(root);
    }

    private int titleLabel() {
        if (mode == MODE_ENABLE) return LanguageStore.BIOMETRIC_ENABLE_TITLE;
        if (mode == MODE_DISABLE) return LanguageStore.BIOMETRIC_DISABLE_TITLE;
        return LanguageStore.BIOMETRIC_UNLOCK_TITLE;
    }

    @Override protected void onStart() {
        super.onStart();
        if (!attempted && !completed) {
            attempted = true;
            authenticate();
        }
    }

    private void authenticate() {
        if (promptShowing || completed || isFinishing() || isDestroyed()) return;
        status.setText("");
        if (!BiometricLockStore.canAuthenticate(this)) {
            status.setText(LanguageStore.text(this, LanguageStore.NO_SCREEN_LOCK));
            securitySettings.setVisibility(View.VISIBLE);
            return;
        }
        securitySettings.setVisibility(View.GONE);
        int availability = BiometricManager.from(this).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG);
        if (availability != BiometricManager.BIOMETRIC_SUCCESS) {
            authenticateWithCredential();
            return;
        }
        promptShowing = true;
        biometricPrompt = new BiometricPrompt(this, ContextCompat.getMainExecutor(this),
                new BiometricPrompt.AuthenticationCallback() {
                    @Override public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult result) {
                        promptShowing = false;
                        completeSuccess();
                    }

                    @Override public void onAuthenticationError(int errorCode, CharSequence errString) {
                        promptShowing = false;
                        if (completed || isDestroyed()) return;
                        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q
                                && (errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON
                                || errorCode == BiometricPrompt.ERROR_LOCKOUT
                                || errorCode == BiometricPrompt.ERROR_LOCKOUT_PERMANENT)) {
                            authenticateWithCredential();
                        } else {
                            status.setText(errString);
                        }
                    }
                });
        BiometricPrompt.PromptInfo.Builder builder = new BiometricPrompt.PromptInfo.Builder()
                .setTitle(LanguageStore.text(this, titleLabel()))
                .setSubtitle(LanguageStore.text(this, LanguageStore.BIOMETRIC_SUBTITLE));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            builder.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG
                    | BiometricManager.Authenticators.DEVICE_CREDENTIAL);
        } else if (Build.VERSION.SDK_INT == Build.VERSION_CODES.Q) {
            builder.setDeviceCredentialAllowed(true);
        } else {
            builder.setNegativeButtonText(LanguageStore.text(this, LanguageStore.USE_SCREEN_LOCK));
        }
        try {
            biometricPrompt.authenticate(builder.build());
        } catch (RuntimeException error) {
            promptShowing = false;
            authenticateWithCredential();
        }
    }

    private void authenticateWithCredential() {
        KeyguardManager manager = (KeyguardManager) getSystemService(Context.KEYGUARD_SERVICE);
        Intent credential = manager == null ? null : manager.createConfirmDeviceCredentialIntent(
                LanguageStore.text(this, titleLabel()), LanguageStore.text(this, LanguageStore.BIOMETRIC_SUBTITLE));
        if (credential == null) {
            status.setText(LanguageStore.text(this, LanguageStore.NO_SCREEN_LOCK));
            securitySettings.setVisibility(View.VISIBLE);
            return;
        }
        try {
            startActivityForResult(credential, REQUEST_CREDENTIAL);
        } catch (RuntimeException error) {
            status.setText(LanguageStore.text(this, LanguageStore.AUTH_FAILED));
        }
    }

    private void completeSuccess() {
        if (completed) return;
        completed = true;
        if (mode == MODE_ENABLE) BiometricLockStore.setEnabled(this, scope, true);
        if (mode == MODE_DISABLE) BiometricLockStore.setEnabled(this, scope, false);
        BiometricLockStore.unlock(scope);
        setResult(RESULT_OK, new Intent().putExtra(EXTRA_SCOPE, scope));
        finish();
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQUEST_CREDENTIAL || completed) return;
        if (resultCode == RESULT_OK) completeSuccess();
        else status.setText(LanguageStore.text(this, LanguageStore.AUTH_CANCELLED));
    }

    @Override public void onBackPressed() {
        if (promptShowing && biometricPrompt != null) biometricPrompt.cancelAuthentication();
        setResult(RESULT_CANCELED);
        super.onBackPressed();
    }

    @Override protected void onDestroy() {
        if (promptShowing && biometricPrompt != null) biometricPrompt.cancelAuthentication();
        super.onDestroy();
    }
}
