package eu.neincoin.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.pdf.PdfRenderer;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.PopupMenu;
import android.widget.ProgressBar;
import android.widget.SeekBar;
import android.widget.TextView;

import com.tom_roush.pdfbox.android.PDFBoxResourceLoader;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.text.PDFTextStripper;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class PdfActivity extends BaseActivity {
    static final String EXTRA_URL = "pdf-url";

    @Override protected int lockScope() {
        return BiometricLockStore.PDF;
    }
    public static final String EXTRA_URI = "pdf-uri";
    private static final String STATE_FILE = "pdf-file";
    private static final String STATE_PAGE = "pdf-page";
    private static final String STATE_NIGHT = "pdf-night";
    private static final int REQUEST_SAVE_ANNOTATIONS = 42;
    private static final int MAX_PIXELS = 2_000_000;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Object rendererLock = new Object();
    private final List<SearchResult> searchResults = new ArrayList<>();
    private PdfContinuousView image;
    private TextView titleView;
    private TextView zoomView;
    private ProgressBar progress;
    private TextView messageView;
    private LinearLayout topPanel;
    private LinearLayout bottomPanel;
    private ImageButton showTools;
    private LinearLayout searchPanel;
    private EditText searchInput;
    private ListView searchList;
    private TextView searchStatus;
    private ImageButton searchPrevious;
    private ImageButton searchNext;
    private ImageButton penButton;
    private Button pageButton;
    private LinearLayout penSettingsPanel;
    private TextView penStyleSummary;
    private final ArrayList<View> penSwatches = new ArrayList<>();
    private final ArrayList<Button> penWidthButtons = new ArrayList<>();
    private PdfRenderer renderer;
    private ParcelFileDescriptor descriptor;
    private File pdfFile;
    private int pageIndex;
    private int pageCount;
    private int renderGeneration;
    private int searchGeneration;
    private int searchPosition = -1;
    private boolean nightMode;
    private volatile boolean destroyed;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) nightMode = savedInstanceState.getBoolean(STATE_NIGHT, false);
        setContentView(createContentView());
        ThemeStore.applyWindow(this);
        if (savedInstanceState != null && savedInstanceState.getString(STATE_FILE) != null) {
            pdfFile = new File(savedInstanceState.getString(STATE_FILE));
            pageIndex = savedInstanceState.getInt(STATE_PAGE, 0);
            openPdf();
        } else {
            android.net.Uri local = getIntent().getParcelableExtra(EXTRA_URI);
            String url = getIntent().getStringExtra(EXTRA_URL);
            if (local != null) copyLocal(local);
            else if (url != null) download(url);
        }
    }

    private View createContentView() {
        FrameLayout root = new FrameLayout(this);
        root.setFitsSystemWindows(true);
        root.setBackgroundColor(ThemeStore.background(this));

        image = new PdfContinuousView(this, null);
        image.setVisibility(View.GONE);
        image.setNightMode(nightMode);
        image.setListener(new PdfContinuousView.Listener() {
            @Override public void onPagesNeeded(int[] pageIndices) {
                renderPages(pageIndices);
            }

            @Override public void onPageChanged(int index) {
                pageIndex = index;
                updatePageIndicator();
                    }

            @Override public void onZoomChanged(int percent) {
                zoomView.setText(percent + " %");
            }

            @Override public void onDocumentTap() {
                hideTools();
            }
        });
        root.addView(image, new FrameLayout.LayoutParams(-1, -1));

        progress = new ProgressBar(this);
        FrameLayout.LayoutParams progressParams = new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER);
        root.addView(progress, progressParams);
        messageView = AppUi.text(this, getString(R.string.pdf_empty), 16, ThemeStore.muted(this));
        messageView.setGravity(Gravity.CENTER);
        messageView.setPadding(AppUi.dp(this, 24), AppUi.dp(this, 24), AppUi.dp(this, 24), AppUi.dp(this, 24));
        root.addView(messageView, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));

        topPanel = AppUi.vertical(this);
        topPanel.setBackgroundColor(overlayColor());
        LinearLayout headingRow = AppUi.horizontal(this);
        ImageButton back = AppUi.iconButton(this, R.drawable.ic_back, getString(R.string.back));
        back.setOnClickListener(view -> finish());
        headingRow.addView(back);
        titleView = AppUi.heading(this, getString(R.string.pdf_reader));
        titleView.setSingleLine(true);
        titleView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        headingRow.addView(titleView, new LinearLayout.LayoutParams(0, -2, 1));
        ImageButton menuButton = AppUi.iconButton(this, R.drawable.ic_menu, text(LanguageStore.PDF_TOOLS_MENU));
        menuButton.setOnClickListener(this::showOverlayMenu);
        headingRow.addView(menuButton);
        topPanel.addView(headingRow, new LinearLayout.LayoutParams(-1, AppUi.dp(this, 56)));

        HorizontalScrollView actionsScroll = new HorizontalScrollView(this);
        actionsScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout actions = AppUi.horizontal(this);
        actions.setPadding(AppUi.dp(this, 4), 0, AppUi.dp(this, 4), AppUi.dp(this, 4));
        ImageButton search = AppUi.iconButton(this, R.drawable.ic_search, text(LanguageStore.PDF_SEARCH));
        search.setOnClickListener(view -> toggleSearch());
        actions.addView(search);
        penButton = AppUi.iconButton(this, R.drawable.ic_pen, text(LanguageStore.PDF_PEN));
        penButton.setOnClickListener(view -> setPenMode(!image.isPenMode()));
        actions.addView(penButton);
        ImageButton penSettings = AppUi.iconButton(this, R.drawable.ic_pen_settings,
                text(LanguageStore.PDF_PEN_SETTINGS));
        penSettings.setOnClickListener(view -> togglePenSettings());
        actions.addView(penSettings);
        ImageButton undo = AppUi.iconButton(this, R.drawable.ic_undo, text(LanguageStore.PDF_UNDO));
        undo.setOnClickListener(view -> image.undoLastAnnotation());
        actions.addView(undo);
        ImageButton clear = AppUi.iconButton(this, R.drawable.ic_clear, text(LanguageStore.PDF_CLEAR_PAGE));
        clear.setOnClickListener(view -> image.clearCurrentPageAnnotations());
        actions.addView(clear);
        ImageButton save = AppUi.iconButton(this, R.drawable.ic_save, text(LanguageStore.SAVE_PDF));
        save.setOnClickListener(view -> requestAnnotationSave());
        actions.addView(save);
        ImageButton export = AppUi.iconButton(this, R.drawable.ic_export, text(LanguageStore.PDF_EXPORT_PAGE));
        export.setOnClickListener(view -> exportCurrentPage());
        actions.addView(export);
        ImageButton share = AppUi.iconButton(this, R.drawable.ic_share, text(LanguageStore.PDF_SHARE));
        share.setOnClickListener(view -> sharePdf());
        actions.addView(share);
        actionsScroll.addView(actions, new HorizontalScrollView.LayoutParams(-2, -2));
        topPanel.addView(actionsScroll, new LinearLayout.LayoutParams(-1, -2));
        searchPanel = createSearchPanel();
        searchPanel.setVisibility(View.GONE);
        topPanel.addView(searchPanel, new LinearLayout.LayoutParams(-1, -2));
        penSettingsPanel = createPenSettingsPanel();
        penSettingsPanel.setVisibility(View.GONE);
        topPanel.addView(penSettingsPanel, new LinearLayout.LayoutParams(-1, -2));
        root.addView(topPanel, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));

        bottomPanel = AppUi.horizontal(this);
        bottomPanel.setBackgroundColor(overlayColor());
        ImageButton previous = AppUi.iconButton(this, R.drawable.ic_back, text(LanguageStore.PDF_PREVIOUS));
        previous.setOnClickListener(view -> goToPage(pageIndex - 1));
        bottomPanel.addView(previous);
        pageButton = actionButton(text(LanguageStore.PDF_PAGE));
        pageButton.setOnClickListener(view -> showPageDialog());
        bottomPanel.addView(pageButton, new LinearLayout.LayoutParams(0, AppUi.dp(this, 48), 1));
        ImageButton next = AppUi.iconButton(this, R.drawable.ic_forward, text(LanguageStore.PDF_NEXT));
        next.setOnClickListener(view -> goToPage(pageIndex + 1));
        bottomPanel.addView(next);
        ImageButton zoomOut = AppUi.iconButton(this, R.drawable.ic_zoom_out, getString(R.string.zoom_out));
        zoomOut.setOnClickListener(view -> image.zoomBy(0.8f));
        bottomPanel.addView(zoomOut);
        zoomView = AppUi.text(this, "100 %", 14, ThemeStore.text(this));
        zoomView.setGravity(Gravity.CENTER);
        bottomPanel.addView(zoomView, new LinearLayout.LayoutParams(AppUi.dp(this, 56), -1));
        ImageButton zoomIn = AppUi.iconButton(this, R.drawable.ic_zoom_in, getString(R.string.zoom_in));
        zoomIn.setOnClickListener(view -> image.zoomBy(1.25f));
        bottomPanel.addView(zoomIn);
        root.addView(bottomPanel, new FrameLayout.LayoutParams(-1, AppUi.dp(this, 56), Gravity.BOTTOM));

        showTools = AppUi.iconButton(this, R.drawable.ic_menu, text(LanguageStore.PDF_SHOW_TOOLS));
        showTools.setBackground(AppUi.roundRect(overlayColor(), ThemeStore.accent(this), this));
        showTools.setOnClickListener(view -> showTools());
        showTools.setVisibility(View.GONE);
        FrameLayout.LayoutParams toolsParams = new FrameLayout.LayoutParams(
                AppUi.dp(this, 56), AppUi.dp(this, 56), Gravity.BOTTOM | Gravity.END);
        toolsParams.setMargins(AppUi.dp(this, 16), AppUi.dp(this, 16), AppUi.dp(this, 16), AppUi.dp(this, 16));
        root.addView(showTools, toolsParams);
        updatePageIndicator();
        return root;
    }

    private String text(int label) {
        return LanguageStore.text(this, label);
    }

    private int overlayColor() {
        int panel = ThemeStore.panel(this);
        return Color.argb(242, Color.red(panel), Color.green(panel), Color.blue(panel));
    }

    private Button actionButton(String label) {
        Button button = new Button(this);
        button.setText(label);
        button.setTextSize(13);
        button.setTextColor(ThemeStore.buttonText(this));
        button.setBackgroundTintList(android.content.res.ColorStateList.valueOf(ThemeStore.buttonBackground(this)));
        button.setAllCaps(false);
        button.setSingleLine(true);
        button.setMinHeight(0);
        button.setMinimumHeight(0);
        button.setPadding(AppUi.dp(this, 12), 0, AppUi.dp(this, 12), 0);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2, AppUi.dp(this, 42));
        params.setMargins(AppUi.dp(this, 3), 0, AppUi.dp(this, 3), 0);
        button.setLayoutParams(params);
        return button;
    }

    private void hideTools() {
        topPanel.setVisibility(View.GONE);
        bottomPanel.setVisibility(View.GONE);
        showTools.setVisibility(View.VISIBLE);
    }

    private void showTools() {
        topPanel.setVisibility(View.VISIBLE);
        bottomPanel.setVisibility(View.VISIBLE);
        showTools.setVisibility(View.GONE);
    }

    private void showOverlayMenu(View anchor) {
        PopupMenu menu = new PopupMenu(this, anchor);
        menu.getMenu().add(0, 1, 0, text(LanguageStore.PDF_FIT_WIDTH));
        menu.getMenu().add(0, 2, 1, text(LanguageStore.PDF_FIT_PAGE));
        android.view.MenuItem night = menu.getMenu().add(0, 3, 2, text(LanguageStore.PDF_NIGHT_MODE));
        night.setCheckable(true);
        night.setChecked(nightMode);
        menu.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == 1) image.fitWidth();
            else if (item.getItemId() == 2) image.fitPage();
            else if (item.getItemId() == 3) {
                nightMode = !nightMode;
                image.setNightMode(nightMode);
            }
            return true;
        });
        menu.show();
    }

    private LinearLayout createSearchPanel() {
        LinearLayout panel = AppUi.vertical(this);
        panel.setPadding(AppUi.dp(this, 8), AppUi.dp(this, 4), AppUi.dp(this, 8), AppUi.dp(this, 8));
        LinearLayout queryRow = AppUi.horizontal(this);
        searchInput = new EditText(this);
        searchInput.setSingleLine(true);
        searchInput.setHint(text(LanguageStore.PDF_SEARCH_HINT));
        searchInput.setHintTextColor(ThemeStore.muted(this));
        searchInput.setTextColor(ThemeStore.text(this));
        searchInput.setBackgroundTintList(android.content.res.ColorStateList.valueOf(ThemeStore.accent(this)));
        searchInput.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        searchInput.setOnEditorActionListener((view, action, event) -> {
            if (action != EditorInfo.IME_ACTION_SEARCH) return false;
            startSearch();
            return true;
        });
        queryRow.addView(searchInput, new LinearLayout.LayoutParams(0, -2, 1));
        ImageButton start = AppUi.iconButton(this, R.drawable.ic_search, text(LanguageStore.PDF_SEARCH));
        start.setOnClickListener(view -> startSearch());
        queryRow.addView(start);
        panel.addView(queryRow, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout navigation = AppUi.horizontal(this);
        searchPrevious = AppUi.iconButton(this, R.drawable.ic_back, text(LanguageStore.PDF_PREVIOUS));
        searchPrevious.setOnClickListener(view -> moveSearch(-1));
        navigation.addView(searchPrevious);
        searchNext = AppUi.iconButton(this, R.drawable.ic_forward, text(LanguageStore.PDF_NEXT));
        searchNext.setOnClickListener(view -> moveSearch(1));
        navigation.addView(searchNext);
        searchStatus = AppUi.text(this, "", 14, ThemeStore.muted(this));
        searchStatus.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
        navigation.addView(searchStatus, new LinearLayout.LayoutParams(0, AppUi.dp(this, 42), 1));
        panel.addView(navigation, new LinearLayout.LayoutParams(-1, -2));

        searchList = new ListView(this);
        searchList.setDividerHeight(AppUi.dp(this, 1));
        searchList.setOnItemClickListener((parent, view, position, id) -> {
            searchPosition = position;
            showSearchResult();
        });
        panel.addView(searchList, new LinearLayout.LayoutParams(-1, AppUi.dp(this, 200)));
        searchList.setVisibility(View.GONE);
        updateSearchResults(text(LanguageStore.PDF_NO_RESULTS));
        return panel;
    }

    private void toggleSearch() {
        if (searchPanel.getVisibility() == View.VISIBLE) {
            searchPanel.setVisibility(View.GONE);
        } else {
            searchPanel.setVisibility(View.VISIBLE);
            searchInput.requestFocus();
        }
    }

    private LinearLayout createPenSettingsPanel() {
        LinearLayout panel = AppUi.vertical(this);
        panel.setPadding(AppUi.dp(this, 12), AppUi.dp(this, 4), AppUi.dp(this, 12), AppUi.dp(this, 12));
        LinearLayout heading = AppUi.horizontal(this);
        TextView title = AppUi.text(this, text(LanguageStore.PDF_PEN_SETTINGS), 17, ThemeStore.text(this));
        heading.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        ImageButton close = AppUi.iconButton(this, R.drawable.ic_back, text(LanguageStore.PDF_CLOSE));
        close.setOnClickListener(view -> penSettingsPanel.setVisibility(View.GONE));
        heading.addView(close);
        panel.addView(heading, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout colors = AppUi.horizontal(this);
        colors.setGravity(Gravity.CENTER_VERTICAL);
        int[] values = {Color.rgb(255, 220, 0), Color.rgb(239, 83, 80),
                Color.rgb(38, 166, 91), Color.rgb(33, 150, 243)};
        int[] labels = {LanguageStore.PDF_COLOR_YELLOW, LanguageStore.PDF_COLOR_RED,
                LanguageStore.PDF_COLOR_GREEN, LanguageStore.PDF_COLOR_BLUE};
        for (int index = 0; index < values.length; index++) {
            final int color = values[index];
            View swatch = new View(this);
            swatch.setTag(color);
            swatch.setContentDescription(text(labels[index]));
            swatch.setClickable(true);
            swatch.setFocusable(true);
            swatch.setOnClickListener(view -> {
                image.setPenColor(color);
                updatePenStyleSummary();
            });
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    AppUi.dp(this, 42), AppUi.dp(this, 42));
            params.setMargins(AppUi.dp(this, 6), AppUi.dp(this, 4), AppUi.dp(this, 6), AppUi.dp(this, 4));
            colors.addView(swatch, params);
            penSwatches.add(swatch);
        }
        penStyleSummary = AppUi.text(this, "", 14, ThemeStore.text(this));
        penStyleSummary.setGravity(Gravity.CENTER_VERTICAL);
        colors.addView(penStyleSummary, new LinearLayout.LayoutParams(0, -2, 1));
        panel.addView(colors, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout widths = AppUi.horizontal(this);
        float[] ratios = {0.010f, 0.018f, 0.030f};
        int[] widthLabels = {LanguageStore.PDF_THIN, LanguageStore.PDF_MEDIUM, LanguageStore.PDF_THICK};
        for (int index = 0; index < ratios.length; index++) {
            final float ratio = ratios[index];
            Button width = actionButton(text(widthLabels[index]));
            width.setTag(ratio);
            width.setOnClickListener(view -> {
                image.setPenWidthRatio(ratio);
                updatePenStyleSummary();
            });
            widths.addView(width, new LinearLayout.LayoutParams(0, AppUi.dp(this, 42), 1));
            penWidthButtons.add(width);
        }
        panel.addView(widths, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout opacityRow = AppUi.horizontal(this);
        TextView opacityLabel = AppUi.text(this, text(LanguageStore.PDF_OPACITY), 14, ThemeStore.text(this));
        opacityRow.addView(opacityLabel);
        SeekBar opacity = new SeekBar(this);
        opacity.setMin(10);
        opacity.setMax(100);
        opacity.setProgress(Math.round(image.getPenOpacity() * 100));
        opacity.setContentDescription(text(LanguageStore.PDF_OPACITY));
        opacity.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser) return;
                image.setPenOpacity(Math.max(10, progress) / 100f);
                updatePenStyleSummary();
            }

            @Override public void onStartTrackingTouch(SeekBar seekBar) {}

            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });
        opacityRow.addView(opacity, new LinearLayout.LayoutParams(0, -2, 1));
        panel.addView(opacityRow, new LinearLayout.LayoutParams(-1, -2));
        updatePenStyleSummary();
        return panel;
    }

    private void togglePenSettings() {
        if (penSettingsPanel.getVisibility() == View.VISIBLE) {
            penSettingsPanel.setVisibility(View.GONE);
        } else {
            updatePenStyleSummary();
            penSettingsPanel.setVisibility(View.VISIBLE);
        }
    }

    private void updatePenStyleSummary() {
        if (penStyleSummary == null) return;
        penStyleSummary.setText(penColorName() + " • " + penWidthName()
                + " • " + Math.round(image.getPenOpacity() * 100) + " %");
        for (View swatch : penSwatches) {
            int color = (Integer) swatch.getTag();
            swatch.setBackground(swatchBackground(color, color == image.getPenColor()));
        }
        for (Button button : penWidthButtons) {
            float ratio = (Float) button.getTag();
            boolean selected = Math.abs(ratio - image.getPenWidthRatio()) < 0.0001f;
            button.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                    selected ? ThemeStore.accent(this) : ThemeStore.buttonBackground(this)));
        }
    }

    private android.graphics.drawable.GradientDrawable swatchBackground(int color, boolean selected) {
        android.graphics.drawable.GradientDrawable background = new android.graphics.drawable.GradientDrawable();
        background.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        background.setColor(color);
        background.setStroke(AppUi.dp(this, selected ? 3 : 1),
                selected ? ThemeStore.text(this) : ThemeStore.muted(this));
        return background;
    }

    private String penColorName() {
        int color = image.getPenColor();
        if (color == Color.rgb(239, 83, 80)) return text(LanguageStore.PDF_COLOR_RED);
        if (color == Color.rgb(38, 166, 91)) return text(LanguageStore.PDF_COLOR_GREEN);
        if (color == Color.rgb(33, 150, 243)) return text(LanguageStore.PDF_COLOR_BLUE);
        return text(LanguageStore.PDF_COLOR_YELLOW);
    }

    private String penWidthName() {
        float ratio = image.getPenWidthRatio();
        if (Math.abs(ratio - 0.010f) < 0.0001f) return text(LanguageStore.PDF_THIN);
        if (Math.abs(ratio - 0.030f) < 0.0001f) return text(LanguageStore.PDF_THICK);
        return text(LanguageStore.PDF_MEDIUM);
    }

    private void startSearch() {
        final String query = searchInput.getText().toString().trim();
        final File source = pdfFile;
        final int generation = ++searchGeneration;
        searchResults.clear();
        searchPosition = -1;
        updateSearchResults(text(LanguageStore.PDF_NO_RESULTS));
        if (query.isEmpty() || source == null) return;
        searchStatus.setText(R.string.loading);
        executor.execute(() -> {
            try {
                List<SearchResult> found = searchPdf(this, source, query);
                runOnUiThread(() -> {
                    if (destroyed || generation != searchGeneration || source != pdfFile) return;
                    searchResults.addAll(found);
                    searchPosition = found.isEmpty() ? -1 : 0;
                    updateSearchResults(text(LanguageStore.PDF_NO_RESULTS));
                    showSearchResult();
                });
            } catch (IOException | RuntimeException | OutOfMemoryError error) {
                runOnUiThread(() -> {
                    if (destroyed || generation != searchGeneration) return;
                    searchResults.clear();
                    searchPosition = -1;
                    updateSearchResults(text(LanguageStore.PDF_SEARCH_FAILED));
                });
            }
        });
    }

    private void updateSearchResults(String emptyMessage) {
        List<String> rows = new ArrayList<>();
        for (SearchResult result : searchResults) {
            rows.add(text(LanguageStore.PDF_PAGE) + " " + (result.pageIndex + 1) + "/" + pageCount
                    + "\n" + result.snippet);
        }
        ArrayAdapter<String> adapter = new ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, rows) {
            @Override public View getView(int position, View convertView, android.view.ViewGroup parent) {
                TextView view = (TextView) super.getView(position, convertView, parent);
                view.setTextColor(ThemeStore.text(PdfActivity.this));
                view.setTextSize(14);
                return view;
            }
        };
        searchList.setAdapter(adapter);
        searchList.setVisibility(searchResults.isEmpty() ? View.GONE : View.VISIBLE);
        searchPrevious.setEnabled(!searchResults.isEmpty());
        searchNext.setEnabled(!searchResults.isEmpty());
        if (searchResults.isEmpty()) searchStatus.setText(emptyMessage);
        else if (searchPosition >= 0) searchStatus.setText((searchPosition + 1) + "/" + searchResults.size());
        else searchStatus.setText("");
    }

    private void moveSearch(int direction) {
        if (searchResults.isEmpty()) return;
        searchPosition = (searchPosition + direction + searchResults.size()) % searchResults.size();
        showSearchResult();
    }

    private void showSearchResult() {
        if (searchPosition < 0 || searchPosition >= searchResults.size()) return;
        SearchResult result = searchResults.get(searchPosition);
        image.goToPage(result.pageIndex);
        image.setHighlightedPage(result.pageIndex);
        pageIndex = result.pageIndex;
        updatePageIndicator();
        searchStatus.setText((searchPosition + 1) + "/" + searchResults.size());
    }

    static List<SearchResult> searchPdf(android.content.Context context, File file, String query) throws IOException {
        List<SearchResult> results = new ArrayList<>();
        String needle = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        if (needle.isEmpty() || file == null || !file.isFile()) return results;
        initializePdfBox(context);
        try (PDDocument document = PDDocument.load(file)) {
            PDFTextStripper stripper = new PDFTextStripper();
            for (int index = 0; index < document.getNumberOfPages(); index++) {
                stripper.setStartPage(index + 1);
                stripper.setEndPage(index + 1);
                String pageText = stripper.getText(document).replaceAll("\\s+", " ").trim();
                int match = pageText.toLowerCase(Locale.ROOT).indexOf(needle);
                if (match < 0) continue;
                int start = Math.max(0, match - 45);
                int end = Math.min(pageText.length(), match + needle.length() + 65);
                String snippet = (start > 0 ? "…" : "") + pageText.substring(start, end)
                        + (end < pageText.length() ? "…" : "");
                results.add(new SearchResult(index, snippet));
            }
        }
        return results;
    }

    private static boolean pdfBoxInitialized;

    private static synchronized void initializePdfBox(android.content.Context context) {
        if (!pdfBoxInitialized) {
            PDFBoxResourceLoader.init(context.getApplicationContext());
            pdfBoxInitialized = true;
        }
    }

    static final class SearchResult {
        final int pageIndex;
        final String snippet;

        SearchResult(int pageIndex, String snippet) {
            this.pageIndex = pageIndex;
            this.snippet = snippet;
        }
    }

    private void goToPage(int page) {
        if (pageCount == 0) return;
        pageIndex = Math.max(0, Math.min(pageCount - 1, page));
        image.setHighlightedPage(-1);
        image.goToPage(pageIndex);
        updatePageIndicator();
    }

    private void updatePageIndicator() {
        if (pageButton == null) return;
        int displayedPage = pageCount == 0 ? 0 : pageIndex + 1;
        pageButton.setText(text(LanguageStore.PDF_PAGE) + " " + displayedPage + "/" + pageCount);
        pageButton.setEnabled(pageCount > 0);
    }

    private void showPageDialog() {
        if (pageCount == 0) return;
        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setSingleLine(true);
        input.setText(String.valueOf(pageIndex + 1));
        input.selectAll();
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(text(LanguageStore.PDF_GO_TO_PAGE))
                .setView(input)
                .setPositiveButton(text(LanguageStore.PDF_GO), null)
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            try {
                int page = Integer.parseInt(input.getText().toString());
                if (page < 1 || page > pageCount) throw new NumberFormatException();
                goToPage(page - 1);
                dialog.dismiss();
            } catch (NumberFormatException error) {
                input.setError(text(LanguageStore.PDF_GO_TO_PAGE));
            }
        }));
        dialog.show();
    }

    private void setPenMode(boolean enabled) {
        image.setPenMode(enabled);
        penButton.setSelected(enabled);
        penButton.setBackground(AppUi.roundRect(
                enabled ? ThemeStore.buttonBackground(this) : Color.TRANSPARENT,
                enabled ? ThemeStore.accent(this) : Color.TRANSPARENT, this));
    }

    private void requestAnnotationSave() {
        if (pdfFile == null) return;
        android.content.Intent intent = new android.content.Intent(android.content.Intent.ACTION_CREATE_DOCUMENT)
                .addCategory(android.content.Intent.CATEGORY_OPENABLE)
                .setType("application/pdf")
                .putExtra(android.content.Intent.EXTRA_TITLE, "nein-annotated.pdf");
        try {
            startActivityForResult(intent, REQUEST_SAVE_ANNOTATIONS);
        } catch (android.content.ActivityNotFoundException error) {
            showOperationError(LanguageStore.PDF_SAVE_FAILED);
        }
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, android.content.Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQUEST_SAVE_ANNOTATIONS || resultCode != RESULT_OK
                || data == null || data.getData() == null) return;
        writeAnnotations(data.getData());
    }

    private void writeAnnotations(android.net.Uri target) {
        final File source = pdfFile;
        if (source == null) return;
        final List<PdfAnnotations.Stroke> strokes = image.getAnnotationStrokes();
        executor.execute(() -> {
            try {
                initializePdfBox(this);
                try (java.io.OutputStream output = getContentResolver().openOutputStream(target, "w")) {
                    if (output == null) throw new IOException("Cannot open PDF output");
                    PdfAnnotations.write(source, output, strokes);
                }
                runOnUiThread(() -> {
                    if (!destroyed) android.widget.Toast.makeText(this,
                            text(LanguageStore.OUTPUT_DONE), android.widget.Toast.LENGTH_SHORT).show();
                });
            } catch (IOException | RuntimeException | OutOfMemoryError error) {
                runOnUiThread(() -> {
                    if (!destroyed) showOperationError(LanguageStore.PDF_SAVE_FAILED);
                });
            }
        });
    }

    private void exportCurrentPage() {
        if (renderer == null || pageCount == 0) return;
        final int generation = renderGeneration;
        final int requestedPage = pageIndex;
        executor.execute(() -> {
            Bitmap rendered = null;
            try {
                synchronized (rendererLock) {
                    if (destroyed || generation != renderGeneration || renderer == null) return;
                    PdfRenderer.Page page = renderer.openPage(requestedPage);
                    try {
                        int targetWidth = Math.min(1600, Math.max(1, page.getWidth() * 2));
                        int targetHeight = Math.max(1, Math.round(page.getHeight()
                                * targetWidth / (float) page.getWidth()));
                        long pixels = (long) targetWidth * targetHeight;
                        if (pixels > MAX_PIXELS) {
                            float reduction = (float) Math.sqrt((double) MAX_PIXELS / pixels);
                            targetWidth = Math.max(1, Math.round(targetWidth * reduction));
                            targetHeight = Math.max(1, Math.round(targetHeight * reduction));
                        }
                        rendered = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888);
                        rendered.eraseColor(Color.WHITE);
                        page.render(rendered, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                    } finally {
                        page.close();
                    }
                }
                File directory = new File(getCacheDir(), "billing-share");
                if (!directory.isDirectory() && !directory.mkdirs()) throw new IOException("Share storage unavailable");
                File destination = new File(directory, "page.png");
                try (java.io.FileOutputStream output = new java.io.FileOutputStream(destination)) {
                    if (!rendered.compress(Bitmap.CompressFormat.PNG, 100, output)) {
                        throw new IOException("PNG export failed");
                    }
                }
                runOnUiThread(() -> {
                    if (!destroyed) launchShare(destination, "image/png", LanguageStore.PDF_EXPORT_PAGE);
                });
            } catch (IOException | RuntimeException | OutOfMemoryError error) {
                runOnUiThread(() -> {
                    if (!destroyed) showOperationError(LanguageStore.PDF_EXPORT_FAILED);
                });
            } finally {
                if (rendered != null) rendered.recycle();
            }
        });
    }

    private void showOperationError(int label) {
        android.widget.Toast.makeText(this, text(label), android.widget.Toast.LENGTH_SHORT).show();
    }

    private void sharePdf() {
        final File source = pdfFile;
        if (source == null || !source.isFile()) return;
        executor.execute(() -> {
            File temporary = null;
            try {
                File directory = new File(getCacheDir(), "billing-share");
                if (!directory.isDirectory() && !directory.mkdirs()) throw new IOException("Share storage unavailable");
                temporary = File.createTempFile("document-", ".part", directory);
                try (java.io.FileInputStream input = new java.io.FileInputStream(source);
                     java.io.FileOutputStream output = new java.io.FileOutputStream(temporary)) {
                    byte[] buffer = new byte[16384];
                    int read;
                    while ((read = input.read(buffer)) != -1) output.write(buffer, 0, read);
                }
                File destination = new File(directory, "document.pdf");
                if (destination.exists() && !destination.delete()) throw new IOException("Could not replace PDF");
                if (!temporary.renameTo(destination)) throw new IOException("Could not store PDF");
                runOnUiThread(() -> {
                    if (!destroyed) launchShare(destination, "application/pdf", LanguageStore.PDF_SHARE);
                });
            } catch (IOException | RuntimeException error) {
                runOnUiThread(() -> {
                    if (!destroyed) android.widget.Toast.makeText(this,
                            text(LanguageStore.PDF_SHARE_FAILED), android.widget.Toast.LENGTH_SHORT).show();
                });
            } finally {
                if (temporary != null) temporary.delete();
            }
        });
    }

    private void launchShare(File shared, String mimeType, int title) {
        android.net.Uri uri = android.net.Uri.parse(
                "content://" + getPackageName() + ".billing-share/" + shared.getName());
        android.content.Intent send = new android.content.Intent(android.content.Intent.ACTION_SEND)
                .setType(mimeType)
                .putExtra(android.content.Intent.EXTRA_STREAM, uri)
                .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
        android.content.Intent chooser = android.content.Intent.createChooser(send, text(title))
                .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivity(chooser);
        } catch (android.content.ActivityNotFoundException error) {
            showOperationError("image/png".equals(mimeType)
                    ? LanguageStore.PDF_EXPORT_FAILED : LanguageStore.PDF_SHARE_FAILED);
        }
    }

    private void copyLocal(android.net.Uri uri) {
        progress.setVisibility(View.VISIBLE);
        messageView.setText(R.string.loading);
        executor.execute(() -> {
            File temporary = null;
            try {
                temporary = File.createTempFile("local-document-", ".part", getCacheDir());
                try (java.io.InputStream input = getContentResolver().openInputStream(uri);
                     java.io.FileOutputStream output = new java.io.FileOutputStream(temporary)) {
                    if (input == null) throw new IOException("Cannot open PDF");
                    byte[] header = new byte[5];
                    int offset = 0;
                    while (offset < header.length) {
                        int read = input.read(header, offset, header.length - offset);
                        if (read < 0) throw new IOException("Invalid PDF");
                        offset += read;
                    }
                    if (!"%PDF-".equals(new String(header, java.nio.charset.StandardCharsets.US_ASCII))) {
                        throw new IOException("Invalid PDF");
                    }
                    output.write(header);
                    byte[] buffer = new byte[16384];
                    int total = header.length;
                    int read;
                    while ((read = input.read(buffer)) != -1) {
                        total += read;
                        if (total > 25 * 1024 * 1024) throw new IOException("PDF too large");
                        output.write(buffer, 0, read);
                    }
                }
                File destination = new File(getCacheDir(), "document.pdf");
                if (destination.exists() && !destination.delete()) throw new IOException("Could not replace PDF");
                if (!temporary.renameTo(destination)) throw new IOException("Could not store PDF");
                runOnUiThread(() -> {
                    if (destroyed) return;
                    pdfFile = destination;
                    openPdf();
                });
            } catch (IOException | RuntimeException error) {
                runOnUiThread(() -> {
                    if (!destroyed) showError();
                });
            } finally {
                if (temporary != null) temporary.delete();
            }
        });
    }

    private void download(String url) {
        progress.setVisibility(View.VISIBLE);
        messageView.setText(R.string.loading);
        executor.execute(() -> {
            try {
                File downloaded = PdfDownloader.download(url, getCacheDir());
                runOnUiThread(() -> {
                    if (destroyed) return;
                    pdfFile = downloaded;
                    openPdf();
                });
            } catch (IOException | RuntimeException error) {
                runOnUiThread(() -> {
                    if (!destroyed) showError();
                });
            }
        });
    }

    private void openPdf() {
        try {
            closeRenderer();
            synchronized (rendererLock) {
                descriptor = ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY);
                renderer = new PdfRenderer(descriptor);
                pageCount = renderer.getPageCount();
            }
            if (pageCount < 1) throw new IOException("Empty PDF");
            messageView.setVisibility(View.GONE);
            progress.setVisibility(View.GONE);
            image.setVisibility(View.VISIBLE);
            image.setDocument(pageCount);
            image.goToPage(pageIndex);
            pageIndex = image.getCurrentPage();
            updatePageIndicator();
            } catch (IOException | RuntimeException error) {
            showError();
        }
    }

    private void renderPages(int[] indices) {
        if (renderer == null) return;
        final int generation = renderGeneration;
        final int width = Math.max(1, Math.min(image.getWidth() > 0 ? image.getWidth()
                : getResources().getDisplayMetrics().widthPixels, 1600));
        for (int index : indices) {
            if (index < 0 || index >= pageCount || image.hasPage(index)) continue;
            final int requestedPage = index;
            executor.execute(() -> {
                Bitmap rendered = null;
                try {
                    synchronized (rendererLock) {
                        if (destroyed || generation != renderGeneration || renderer == null) return;
                        PdfRenderer.Page page = renderer.openPage(requestedPage);
                        try {
                            int targetWidth = width;
                            int targetHeight = Math.max(1, Math.round(page.getHeight()
                                    * (targetWidth / (float) page.getWidth())));
                            long pixels = (long) targetWidth * targetHeight;
                            if (pixels > MAX_PIXELS) {
                                float reduction = (float) Math.sqrt((double) MAX_PIXELS / pixels);
                                targetWidth = Math.max(1, Math.round(targetWidth * reduction));
                                targetHeight = Math.max(1, Math.round(targetHeight * reduction));
                            }
                            rendered = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888);
                            rendered.eraseColor(Color.WHITE);
                            page.render(rendered, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                        } finally {
                            page.close();
                        }
                    }
                } catch (RuntimeException | OutOfMemoryError error) {
                    if (rendered != null) rendered.recycle();
                    runOnUiThread(() -> {
                        if (!destroyed) showError();
                    });
                    return;
                }
                Bitmap result = rendered;
                runOnUiThread(() -> {
                    if (destroyed || generation != renderGeneration) {
                        result.recycle();
                        return;
                    }
                    image.setPageBitmap(requestedPage, result);
                });
            });
        }
    }

    private void showError() {
        closeRenderer();
        progress.setVisibility(View.GONE);
        image.setVisibility(View.GONE);
        messageView.setVisibility(View.VISIBLE);
        messageView.setText(R.string.pdf_error);
    }

    private void closeRenderer() {
        renderGeneration++;
        searchGeneration++;
        synchronized (rendererLock) {
            try {
                if (renderer != null) renderer.close();
            } catch (RuntimeException ignored) {
            }
            renderer = null;
            if (descriptor != null) {
                try { descriptor.close(); } catch (IOException ignored) {}
                descriptor = null;
            }
        }
        if (image != null) image.clearPages();
    }

    @Override protected void onSaveInstanceState(Bundle outState) {
        if (pdfFile != null) outState.putString(STATE_FILE, pdfFile.getAbsolutePath());
        outState.putInt(STATE_PAGE, pageIndex);
        outState.putBoolean(STATE_NIGHT, nightMode);
        super.onSaveInstanceState(outState);
    }

    @Override protected void onDestroy() {
        destroyed = true;
        executor.shutdownNow();
        closeRenderer();
        super.onDestroy();
    }
}
