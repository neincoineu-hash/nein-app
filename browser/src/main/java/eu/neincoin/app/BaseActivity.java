package eu.neincoin.app;

import android.content.Intent;
import android.os.Bundle;
import android.view.WindowManager;

import androidx.fragment.app.FragmentActivity;

public abstract class BaseActivity extends FragmentActivity {
    private static final int REQUEST_UNLOCK = 730;
    private static int foregroundActivities;

    private boolean counted;
    private boolean lockRequested;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LegacyStateCleanup.run(this);
        try {
            AppBackup.recoverRestore(this);
        } catch (java.io.IOException error) {
            throw new IllegalStateException("Cannot recover interrupted full-app restore", error);
        }
        applySecurityFlag();
    }

    protected int lockScope() {
        return BiometricLockStore.NONE;
    }

    protected int[] lockScopes() {
        return new int[]{lockScope()};
    }

    @Override protected void onStart() {
        super.onStart();
        if (!counted) {
            counted = true;
            foregroundActivities++;
        }
        applySecurityFlag();
        ensureUnlocked();
    }

    private void ensureUnlocked() {
        if (lockRequested || isFinishing()) return;
        int scope = BiometricLockStore.NONE;
        for (int candidate : configuredLockScopes()) {
            if (BiometricLockStore.isEnabled(this, candidate) && !BiometricLockStore.isUnlocked(candidate)) {
                scope = candidate;
                break;
            }
        }
        if (scope == BiometricLockStore.NONE) return;
        lockRequested = true;
        startActivityForResult(BiometricLockActivity.intent(this, BiometricLockActivity.MODE_UNLOCK, scope),
                REQUEST_UNLOCK);
    }

    private int[] configuredLockScopes() {
        java.util.LinkedHashSet<Integer> scopes = new java.util.LinkedHashSet<>();
        scopes.add(BiometricLockStore.APP);
        for (int scope : lockScopes()) if (scope != BiometricLockStore.NONE) scopes.add(scope);
        int[] result = new int[scopes.size()];
        int index = 0;
        for (int scope : scopes) result[index++] = scope;
        return result;
    }

    private void applySecurityFlag() {
        boolean protectedScreen = false;
        for (int scope : configuredLockScopes()) {
            if (BiometricLockStore.isEnabled(this, scope)) {
                protectedScreen = true;
                break;
            }
        }
        if (protectedScreen) getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == REQUEST_UNLOCK) {
            lockRequested = false;
            if (resultCode != RESULT_OK) finish();
            else ensureUnlocked();
            return;
        }
        super.onActivityResult(requestCode, resultCode, data);
    }

    @Override protected void onStop() {
        if (counted) {
            counted = false;
            foregroundActivities = Math.max(0, foregroundActivities - 1);
            if (foregroundActivities == 0 && !isChangingConfigurations()) BiometricLockStore.lockAll();
        }
        super.onStop();
    }
}
