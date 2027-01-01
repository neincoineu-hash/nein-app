package eu.neincoin.app;

import android.app.Activity;
import android.graphics.Color;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.MediaController;
import android.widget.ProgressBar;
import android.widget.SeekBar;
import android.widget.TextView;

import java.io.IOException;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MediaActivity extends BaseActivity implements MediaController.MediaPlayerControl {
    static final String EXTRA_URL = "media-url";
    static final String EXTRA_VIDEO = "media-video";

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService mediaExecutor = Executors.newSingleThreadExecutor();
    private String url;
    private boolean video;
    private boolean prepared;
    private boolean resumePlaying = true;
    private int savedPosition;
    private TextureView videoTexture;
    private MediaPlayer videoPlayer;
    private MediaPlayer audioPlayer;
    private MediaController videoController;
    private Surface videoSurface;
    private int videoWidth;
    private int videoHeight;
    private ProgressBar loading;
    private TextView status;
    private ImageButton audioButton;
    private SeekBar seekBar;
    private TextView timeView;
    private volatile boolean destroyed;
    private final Runnable progressUpdater = new Runnable() {
        @Override public void run() {
            updateAudioProgress();
            handler.postDelayed(this, 500);
        }
    };

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        url = getIntent().getStringExtra(EXTRA_URL);
        video = getIntent().getBooleanExtra(EXTRA_VIDEO, false);
        if (!BrowserPolicy.isSafeHttpUrl(url)
                || (video ? !BrowserPolicy.isVideo(url) : !BrowserPolicy.isAudio(url))) {
            finish();
            return;
        }
        if (savedInstanceState != null) {
            savedPosition = savedInstanceState.getInt("position", 0);
            resumePlaying = savedInstanceState.getBoolean("playing", true);
        }
        ThemeStore.applyWindow(this);
        LinearLayout root = AppUi.vertical(this);
        root.setFitsSystemWindows(true);
        root.setBackgroundColor(ThemeStore.background(this));
        LinearLayout top = AppUi.horizontal(this);
        ImageButton back = AppUi.iconButton(this, R.drawable.ic_back, getString(R.string.back));
        back.setOnClickListener(view -> finish());
        top.addView(back);
        TextView title = AppUi.heading(this, LanguageStore.text(this, video ? LanguageStore.VIDEO : LanguageStore.AUDIO));
        top.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        root.addView(top, new LinearLayout.LayoutParams(-1, AppUi.dp(this, 56)));
        FrameLayout content = new FrameLayout(this);
        content.setBackgroundColor(Color.BLACK);
        root.addView(content, new LinearLayout.LayoutParams(-1, 0, 1));
        if (video) createVideoPlayer(content);
        else createAudioPlayer(content);
        loading = new ProgressBar(this);
        FrameLayout.LayoutParams loadingParams = new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER);
        content.addView(loading, loadingParams);
        status = AppUi.text(this, "", 16, ThemeStore.muted(this));
        status.setGravity(Gravity.CENTER);
        status.setPadding(AppUi.dp(this, 24), AppUi.dp(this, 24), AppUi.dp(this, 24), AppUi.dp(this, 24));
        status.setVisibility(View.GONE);
        content.addView(status, new FrameLayout.LayoutParams(-1, -1));
        setContentView(root);
        if (video) {
            if (videoTexture.isAvailable()) prepareVideo();
        } else prepareAudio();
        handler.post(progressUpdater);
    }

    private void createVideoPlayer(FrameLayout content) {
        videoTexture = new TextureView(this);
        videoController = new MediaController(this);
        videoController.setMediaPlayer(this);
        videoController.setAnchorView(videoTexture);
        videoTexture.setOnClickListener(view -> {
            if (videoController.isShowing()) videoController.hide();
            else videoController.show();
        });
        videoTexture.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
            @Override public void onSurfaceTextureAvailable(android.graphics.SurfaceTexture surface,
                                                               int width, int height) {
                videoSurface = new Surface(surface);
                prepareVideo();
            }

            @Override public void onSurfaceTextureSizeChanged(android.graphics.SurfaceTexture surface,
                                                                 int width, int height) {
                resizeVideo();
            }

            @Override public boolean onSurfaceTextureDestroyed(android.graphics.SurfaceTexture surface) {
                prepared = false;
                if (videoPlayer != null) {
                    videoPlayer.release();
                    videoPlayer = null;
                }
                if (videoSurface != null) {
                    videoSurface.release();
                    videoSurface = null;
                }
                return true;
            }

            @Override public void onSurfaceTextureUpdated(android.graphics.SurfaceTexture surface) {}
        });
        content.addView(videoTexture, new FrameLayout.LayoutParams(-1, -1));
    }

    private void prepareVideo() {
        if (videoPlayer != null || videoSurface == null) return;
        MediaPlayer player = new MediaPlayer();
        videoPlayer = player;
        player.setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                .build());
        player.setSurface(videoSurface);
        player.setOnPreparedListener(preparedPlayer -> {
            prepared = true;
            videoWidth = preparedPlayer.getVideoWidth();
            videoHeight = preparedPlayer.getVideoHeight();
            resizeVideo();
            loading.setVisibility(View.GONE);
            if (savedPosition > 0) preparedPlayer.seekTo(savedPosition);
            if (resumePlaying) preparedPlayer.start();
            videoController.show(3000);
        });
        player.setOnCompletionListener(completedPlayer -> {
            resumePlaying = false;
            videoController.show();
        });
        player.setOnErrorListener((failedPlayer, what, extra) -> {
            if (!destroyed && videoPlayer == failedPlayer) showError();
            return true;
        });
        if (NewsMediaCache.handles(url)) {
            mediaExecutor.execute(() -> {
                String source;
                try {
                    source = resolveVideoSource();
                } catch (IOException | RuntimeException error) {
                    handler.post(() -> {
                        if (!destroyed && videoPlayer == player) showError();
                    });
                    return;
                }
                String resolved = source;
                handler.post(() -> prepareVideoSource(player, resolved));
            });
        } else {
            prepareVideoSource(player, url);
        }
    }

    private String resolveVideoSource() throws IOException {
        java.io.File cached = NewsMediaCache.videoFile(getApplicationContext(), url);
        if (cached != null) return cached.getAbsolutePath();
        if (!NetworkRules.canAutoRefresh(getApplicationContext())) {
            throw new IOException("Offline video download disabled");
        }
        byte[] data = Http.bytes(url, NewsMediaCache.MAX_VIDEO_BYTES);
        try {
            return NewsMediaCache.writeVideo(getApplicationContext(), url, data).getAbsolutePath();
        } catch (IOException | RuntimeException ignored) {
            return url;
        }
    }

    private void prepareVideoSource(MediaPlayer player, String source) {
        if (destroyed || videoPlayer != player || videoSurface == null) return;
        try {
            player.setDataSource(source);
            player.prepareAsync();
        } catch (IOException | RuntimeException error) {
            showError();
        }
    }

    private void resizeVideo() {
        if (videoWidth <= 0 || videoHeight <= 0 || videoTexture == null) return;
        View parent = (View) videoTexture.getParent();
        int availableWidth = parent.getWidth();
        int availableHeight = parent.getHeight();
        if (availableWidth <= 0 || availableHeight <= 0) {
            videoTexture.post(this::resizeVideo);
            return;
        }
        float scale = Math.min(availableWidth / (float) videoWidth, availableHeight / (float) videoHeight);
        int width = Math.max(1, Math.round(videoWidth * scale));
        int height = Math.max(1, Math.round(videoHeight * scale));
        videoTexture.setLayoutParams(new FrameLayout.LayoutParams(width, height, Gravity.CENTER));
    }

    @Override public void start() {
        if (prepared && videoPlayer != null) videoPlayer.start();
    }

    @Override public void pause() {
        if (prepared && videoPlayer != null && videoPlayer.isPlaying()) videoPlayer.pause();
    }

    @Override public int getDuration() {
        return prepared && videoPlayer != null ? videoPlayer.getDuration() : 0;
    }

    @Override public int getCurrentPosition() {
        return prepared && videoPlayer != null ? videoPlayer.getCurrentPosition() : 0;
    }

    @Override public void seekTo(int position) {
        if (prepared && videoPlayer != null) videoPlayer.seekTo(position);
    }

    @Override public boolean isPlaying() {
        return prepared && videoPlayer != null && videoPlayer.isPlaying();
    }

    @Override public int getBufferPercentage() {
        return prepared ? 100 : 0;
    }

    @Override public int getAudioSessionId() {
        return videoPlayer == null ? 0 : videoPlayer.getAudioSessionId();
    }

    @Override public boolean canPause() {
        return true;
    }

    @Override public boolean canSeekBackward() {
        return true;
    }

    @Override public boolean canSeekForward() {
        return true;
    }

    private void createAudioPlayer(FrameLayout content) {
        LinearLayout controls = AppUi.vertical(this);
        controls.setGravity(Gravity.CENTER);
        controls.setPadding(AppUi.dp(this, 28), AppUi.dp(this, 28), AppUi.dp(this, 28), AppUi.dp(this, 28));
        audioButton = AppUi.iconButton(this, R.drawable.ic_play, LanguageStore.text(this, LanguageStore.PLAY));
        audioButton.setEnabled(false);
        audioButton.setOnClickListener(view -> toggleAudio());
        controls.addView(audioButton);
        seekBar = new SeekBar(this);
        seekBar.setEnabled(false);
        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {}
            @Override public void onStartTrackingTouch(SeekBar bar) {}

            @Override public void onStopTrackingTouch(SeekBar bar) {
                if (prepared && audioPlayer != null) {
                    audioPlayer.seekTo(bar.getProgress());
                    timeView.setText(formatTime(bar.getProgress()) + " / " + formatTime(audioPlayer.getDuration()));
                }
            }
        });
        LinearLayout.LayoutParams seekParams = new LinearLayout.LayoutParams(-1, -2);
        seekParams.setMargins(0, AppUi.dp(this, 24), 0, 0);
        controls.addView(seekBar, seekParams);
        timeView = AppUi.text(this, "0:00 / 0:00", 14, ThemeStore.muted(this));
        timeView.setGravity(Gravity.CENTER);
        controls.addView(timeView);
        content.addView(controls, new FrameLayout.LayoutParams(-1, -1));
    }

    private void prepareAudio() {
        audioPlayer = new MediaPlayer();
        audioPlayer.setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build());
        audioPlayer.setOnPreparedListener(player -> {
            prepared = true;
            loading.setVisibility(View.GONE);
            audioButton.setEnabled(true);
            seekBar.setEnabled(true);
            seekBar.setMax(player.getDuration());
            if (savedPosition > 0) player.seekTo(savedPosition);
            if (resumePlaying) player.start();
            updateAudioProgress();
        });
        audioPlayer.setOnCompletionListener(player -> {
            resumePlaying = false;
            audioButton.setImageResource(R.drawable.ic_play);
            audioButton.setContentDescription(LanguageStore.text(this, LanguageStore.PLAY));
        });
        audioPlayer.setOnErrorListener((player, what, extra) -> {
            showError();
            return true;
        });
        try {
            audioPlayer.setDataSource(url);
            audioPlayer.prepareAsync();
        } catch (IOException | RuntimeException error) {
            showError();
        }
    }

    private void toggleAudio() {
        if (!prepared || audioPlayer == null) return;
        if (audioPlayer.isPlaying()) {
            audioPlayer.pause();
            resumePlaying = false;
        } else {
            audioPlayer.start();
            resumePlaying = true;
        }
        updateAudioProgress();
    }

    private boolean audioProgressInitialized;
    private boolean lastAudioPlaying;

    private void updateAudioProgress() {
        if (audioPlayer == null) return;
        try {
            boolean playing = audioPlayer.isPlaying();
            boolean changed = !audioProgressInitialized || lastAudioPlaying != playing;
            if (prepared && (playing || changed)) {
                int position = audioPlayer.getCurrentPosition();
                seekBar.setProgress(position);
                timeView.setText(formatTime(position) + " / " + formatTime(audioPlayer.getDuration()));
            }
            if (changed) {
                audioButton.setImageResource(playing ? R.drawable.ic_pause : R.drawable.ic_play);
                audioButton.setContentDescription(LanguageStore.text(this,
                        playing ? LanguageStore.PAUSE : LanguageStore.PLAY));
                lastAudioPlaying = playing;
                audioProgressInitialized = true;
            }
        } catch (RuntimeException ignored) {
        }
    }

    private static String formatTime(int milliseconds) {
        int seconds = Math.max(0, milliseconds / 1000);
        return String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
    }

    private void showError() {
        prepared = false;
        resumePlaying = false;
        loading.setVisibility(View.GONE);
        status.setText(LanguageStore.text(this, LanguageStore.ERROR));
        status.setVisibility(View.VISIBLE);
        if (audioButton != null) audioButton.setEnabled(false);
        if (seekBar != null) seekBar.setEnabled(false);
    }

    @Override protected void onPause() {
        if (videoPlayer != null && prepared) {
            resumePlaying = videoPlayer.isPlaying();
            savedPosition = videoPlayer.getCurrentPosition();
            if (resumePlaying) videoPlayer.pause();
        }
        if (audioPlayer != null && prepared) {
            resumePlaying = audioPlayer.isPlaying();
            savedPosition = audioPlayer.getCurrentPosition();
            if (resumePlaying) audioPlayer.pause();
        }
        super.onPause();
    }

    @Override protected void onResume() {
        super.onResume();
        if (prepared && resumePlaying) {
            if (videoPlayer != null) videoPlayer.start();
            if (audioPlayer != null) audioPlayer.start();
        }
    }

    @Override protected void onSaveInstanceState(Bundle outState) {
        if (videoPlayer != null && prepared) {
            savedPosition = videoPlayer.getCurrentPosition();
            resumePlaying = videoPlayer.isPlaying();
        } else if (audioPlayer != null && prepared) {
            savedPosition = audioPlayer.getCurrentPosition();
            resumePlaying = audioPlayer.isPlaying();
        }
        outState.putInt("position", savedPosition);
        outState.putBoolean("playing", resumePlaying);
        super.onSaveInstanceState(outState);
    }

    @Override protected void onDestroy() {
        destroyed = true;
        mediaExecutor.shutdownNow();
        handler.removeCallbacks(progressUpdater);
        if (videoPlayer != null) {
            videoPlayer.release();
            videoPlayer = null;
        }
        if (videoSurface != null) {
            videoSurface.release();
            videoSurface = null;
        }
        if (audioPlayer != null) {
            audioPlayer.release();
            audioPlayer = null;
        }
        super.onDestroy();
    }
}
