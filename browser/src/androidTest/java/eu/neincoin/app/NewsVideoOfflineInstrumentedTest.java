package eu.neincoin.app;

import android.app.Activity;
import android.app.Instrumentation;
import android.os.Bundle;

public final class NewsVideoOfflineInstrumentedTest extends Instrumentation {
    @Override public void onCreate(Bundle arguments) {
        super.onCreate(arguments);
        start();
    }

    @Override public void onStart() {
        super.onStart();
        Bundle result = new Bundle();
        try {
            NewsVideoInstrumentedTest.runOffline(this);
            result.putString("result", "Offline feed and native video playback tests passed");
            finish(Activity.RESULT_OK, result);
        } catch (Throwable error) {
            result.putString("result", android.util.Log.getStackTraceString(error));
            finish(Activity.RESULT_CANCELED, result);
        }
    }
}
