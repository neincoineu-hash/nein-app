package eu.neincoin.app;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.util.SparseArray;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class PdfToolsActivity extends BaseActivity {
    private static final int OPEN = 70;

    @Override protected int lockScope() {
        return BiometricLockStore.PDF;
    }
    private static final int SAVE = 71;
    private static final int SELECTION = 72;
    private static final int COMPRESS = 73;
    private static final int EXPORT_IMAGES = 74;
    private static final int CREATE_IMAGES_PDF = 75;
    private static final int OPEN_READER = 76;
    private static final int MERGE = 1;
    private static final int SPLIT = 2;
    private static final int COMPRESSION = 3;
    private static final int PDF_IMAGES = 4;
    private static final int IMAGES_PDF = 5;
    private static final int ORGANIZE = 6;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Set<Integer> selected = new HashSet<>();
    private final SparseArray<Bitmap> thumbnails = new SparseArray<>();
    private final PageAdapter adapter = new PageAdapter();
    private PdfDocumentEditor editor;
    private List<Uri> pickedImages = new ArrayList<>();
    private LinearLayout content;
    private GridView grid;
    private Button primaryAction;
    private TextView status;
    private FrameLayout progress;
    private int tool;
    private int compressionMode = 1;
    private boolean enhanceImages = true;
    private boolean busy;
    private boolean destroyed;
    private boolean completed;
    private int dragPosition = -1;
    private int dragTargetPosition = -1;
    private float dragStartX;
    private float dragStartY;
    private View draggedView;
    private View dragTargetView;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ThemeStore.applyWindow(this);
        LinearLayout root = AppUi.vertical(this);
        root.setFitsSystemWindows(true);
        root.setBackgroundColor(ThemeStore.background(this));
        LinearLayout top = AppUi.horizontal(this);
        ImageButton back = AppUi.iconButton(this, R.drawable.ic_back, getString(R.string.back));
        back.setImageTintList(android.content.res.ColorStateList.valueOf(ThemeStore.accent(this)));
        back.setOnClickListener(view -> onBackPressed());
        top.addView(back);
        TextView title = AppUi.text(this, LanguageStore.text(this, LanguageStore.PDF_TOOLS), 20, ThemeStore.text(this));
        title.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD);
        top.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        root.addView(top, new LinearLayout.LayoutParams(-1, AppUi.dp(this, 56)));
        content = AppUi.vertical(this);
        root.addView(content, new LinearLayout.LayoutParams(-1, 0, 1));
        FrameLayout overlayRoot = new FrameLayout(this);
        overlayRoot.addView(root, new FrameLayout.LayoutParams(-1, -1));
        progress = new FrameLayout(this);
        progress.setBackgroundColor(ThemeStore.get(this) == ThemeStore.LIGHT ? 0x99ffffff : 0x99000000);
        ProgressBar spinner = new ProgressBar(this);
        progress.addView(spinner, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        progress.setVisibility(View.GONE);
        overlayRoot.addView(progress, new FrameLayout.LayoutParams(-1, -1));
        setContentView(overlayRoot);
        render();
    }

    private void render() {
        content.removeAllViews();
        if (tool == 0) renderHome();
        else renderWorkspace();
        adapter.notifyDataSetChanged();
        setBusy(false);
    }

    private void renderHome() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout tools = AppUi.vertical(this);
        tools.setPadding(AppUi.dp(this, 20), AppUi.dp(this, 16), AppUi.dp(this, 20), AppUi.dp(this, 20));
        scroll.addView(tools, new ScrollView.LayoutParams(-1, -2));
        TextView heading = AppUi.text(this, LanguageStore.text(this, LanguageStore.SELECT_TOOL), 28, ThemeStore.text(this));
        heading.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD);
        heading.setGravity(Gravity.CENTER);
        tools.addView(heading);
        tools.addView(toolRow(toolCard(LanguageStore.OPEN_PDF, R.drawable.ic_pdf, OPEN_READER),
                toolCard(LanguageStore.MERGE_PDF, R.drawable.ic_pdf, MERGE)));
        tools.addView(toolRow(toolCard(LanguageStore.SPLIT_PDF, R.drawable.ic_pdf, SPLIT),
                toolCard(LanguageStore.COMPRESS, R.drawable.ic_pdf, COMPRESSION)));
        tools.addView(toolRow(toolCard(LanguageStore.PDF_TO_IMAGES, R.drawable.ic_pdf, PDF_IMAGES),
                toolCard(LanguageStore.IMAGES_TO_PDF, R.drawable.ic_pdf, IMAGES_PDF)));
        tools.addView(toolRow(toolCard(LanguageStore.ORGANIZE_PDF, R.drawable.ic_pdf, ORGANIZE),
                new View(this)));
        content.addView(scroll, new LinearLayout.LayoutParams(-1, -1));
    }

    private LinearLayout toolRow(View first, View second) {
        LinearLayout row = AppUi.horizontal(this);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -2, 1);
        params.setMargins(AppUi.dp(this, 6), AppUi.dp(this, 6), AppUi.dp(this, 6), AppUi.dp(this, 6));
        row.addView(first, params);
        LinearLayout.LayoutParams secondParams = new LinearLayout.LayoutParams(0, -2, 1);
        secondParams.setMargins(AppUi.dp(this, 6), AppUi.dp(this, 6), AppUi.dp(this, 6), AppUi.dp(this, 6));
        row.addView(second, secondParams);
        return row;
    }

    private View toolCard(int label, int icon, int selectedTool) {
        LinearLayout card = AppUi.vertical(this);
        card.setGravity(Gravity.CENTER);
        card.setPadding(AppUi.dp(this, 12), AppUi.dp(this, 22), AppUi.dp(this, 12), AppUi.dp(this, 22));
        int border = ThemeStore.get(this) == ThemeStore.LIGHT ? Color.rgb(226, 229, 235) : ThemeStore.panel(this);
        card.setBackground(AppUi.roundRect(ThemeStore.panel(this), border, this));
        ImageView image = new ImageView(this);
        image.setImageResource(icon);
        image.setImageTintList(android.content.res.ColorStateList.valueOf(ThemeStore.accent(this)));
        card.addView(image, new LinearLayout.LayoutParams(AppUi.dp(this, 34), AppUi.dp(this, 34)));
        TextView title = AppUi.text(this, LanguageStore.text(this, label), 15, ThemeStore.text(this));
        title.setGravity(Gravity.CENTER);
        title.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD);
        title.setPadding(0, AppUi.dp(this, 10), 0, 0);
        card.addView(title);
        card.setOnClickListener(view -> selectTool(selectedTool));
        card.setClickable(true);
        card.setFocusable(true);
        card.setForeground(getDrawable(android.R.drawable.list_selector_background));
        return card;
    }

    private void selectTool(int selectedTool) {
        if (selectedTool == OPEN_READER) {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("application/pdf");
            startActivityForResult(intent, OPEN_READER);
            return;
        }
        tool = selectedTool;
        completed = false;
        boolean multiple = tool == MERGE || tool == IMAGES_PDF;
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType(tool == IMAGES_PDF ? "image/*" : "application/pdf")
                .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, multiple);
        startActivityForResult(intent, OPEN);
    }

    private void renderWorkspace() {
        LinearLayout header = AppUi.vertical(this);
        header.setPadding(AppUi.dp(this, 16), 0, AppUi.dp(this, 16), AppUi.dp(this, 6));
        TextView title = AppUi.text(this, toolTitle(), 22, ThemeStore.text(this));
        title.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD);
        header.addView(title);
        status = AppUi.text(this, completed ? LanguageStore.text(this, LanguageStore.OUTPUT_DONE) : fileInfo(), 14, ThemeStore.muted(this));
        header.addView(status);
        if (tool == MERGE || tool == IMAGES_PDF) {
            Button add = secondaryButton(LanguageStore.ADD_PDF, view -> selectTool(tool));
            header.addView(add);
        }
        if (tool == IMAGES_PDF) {
            CheckBox enhance = new CheckBox(this);
            enhance.setText(LanguageStore.text(this, LanguageStore.SHARPEN_PDF));
            enhance.setTextColor(ThemeStore.text(this));
            enhance.setButtonTintList(android.content.res.ColorStateList.valueOf(ThemeStore.accent(this)));
            enhance.setChecked(enhanceImages);
            enhance.setOnCheckedChangeListener((view, checked) -> enhanceImages = checked);
            header.addView(enhance);
        }
        if (tool == COMPRESSION) header.addView(compressionChoices());
        content.addView(header);
        grid = new PageGridView();
        grid.setNumColumns(2);
        grid.setVerticalSpacing(AppUi.dp(this, 10));
        grid.setHorizontalSpacing(AppUi.dp(this, 10));
        grid.setPadding(AppUi.dp(this, 12), AppUi.dp(this, 8), AppUi.dp(this, 12), AppUi.dp(this, 12));
        grid.setAdapter(adapter);
        grid.setOnItemLongClickListener((parent, view, position, id) -> startPageDrag(view, position));
        content.addView(grid, new LinearLayout.LayoutParams(-1, 0, 1));
        primaryAction = primaryButton(completed ? LanguageStore.DONE : actionLabel(), view -> {
            if (completed) resetTool();
            else runPrimaryAction();
        });
        content.addView(primaryAction);
    }

    private String toolTitle() {
        if (tool == MERGE) return LanguageStore.text(this, LanguageStore.MERGE_PDF);
        if (tool == SPLIT) return LanguageStore.text(this, LanguageStore.SPLIT_PDF);
        if (tool == COMPRESSION) return LanguageStore.text(this, LanguageStore.COMPRESS);
        if (tool == PDF_IMAGES) return LanguageStore.text(this, LanguageStore.PDF_TO_IMAGES);
        if (tool == IMAGES_PDF) return LanguageStore.text(this, LanguageStore.IMAGES_TO_PDF);
        return LanguageStore.text(this, LanguageStore.ORGANIZE_PDF);
    }

    private int actionLabel() {
        if (tool == MERGE) return LanguageStore.MERGE_PDF;
        if (tool == SPLIT) return LanguageStore.SPLIT_PDF;
        if (tool == COMPRESSION) return LanguageStore.COMPRESS;
        if (tool == PDF_IMAGES) return LanguageStore.PDF_TO_IMAGES;
        if (tool == IMAGES_PDF) return LanguageStore.SAVE_PDF;
        return LanguageStore.SAVE_AS;
    }

    private String fileInfo() {
        if (tool == IMAGES_PDF) return pickedImages.size() + " " + toolTitle();
        return editor == null ? "" : editor.pageCount() + " " + toolTitle();
    }

    private View compressionChoices() {
        RadioGroup group = new RadioGroup(this);
        group.setOrientation(RadioGroup.HORIZONTAL);
        addCompressionChoice(group, LanguageStore.COMPRESSION_EXTREME, 0);
        addCompressionChoice(group, LanguageStore.COMPRESS, 1);
        addCompressionChoice(group, LanguageStore.COMPRESSION_LESS, 2);
        return group;
    }

    private void addCompressionChoice(RadioGroup group, int label, int mode) {
        RadioButton choice = new RadioButton(this);
        choice.setText(LanguageStore.text(this, label));
        choice.setTextColor(ThemeStore.text(this));
        choice.setTextSize(12);
        choice.setButtonTintList(android.content.res.ColorStateList.valueOf(ThemeStore.accent(this)));
        choice.setChecked(compressionMode == mode);
        choice.setOnClickListener(view -> compressionMode = mode);
        group.addView(choice, new RadioGroup.LayoutParams(0, -2, 1));
    }

    private Button primaryButton(int label, View.OnClickListener listener) {
        Button button = new Button(this);
        button.setText(LanguageStore.text(this, label));
        button.setTextColor(ThemeStore.buttonText(this));
        button.setTextSize(16);
        button.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD);
        button.setBackgroundTintList(android.content.res.ColorStateList.valueOf(ThemeStore.buttonBackground(this)));
        button.setAllCaps(false);
        button.setOnClickListener(listener);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, AppUi.dp(this, 54));
        params.setMargins(AppUi.dp(this, 16), AppUi.dp(this, 8), AppUi.dp(this, 16), AppUi.dp(this, 14));
        button.setLayoutParams(params);
        return button;
    }

    private Button secondaryButton(int label, View.OnClickListener listener) {
        Button button = new Button(this);
        button.setText(LanguageStore.text(this, label));
        button.setTextColor(ThemeStore.buttonText(this));
        button.setBackgroundTintList(android.content.res.ColorStateList.valueOf(ThemeStore.buttonBackground(this)));
        button.setAllCaps(false);
        button.setOnClickListener(listener);
        return button;
    }

    private void runPrimaryAction() {
        if (tool == SPLIT && selected.isEmpty()) {
            status.setText(LanguageStore.text(this, LanguageStore.NO_SELECTION));
            return;
        }
        if (tool == PDF_IMAGES) {
            startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), EXPORT_IMAGES);
            return;
        }
        String name = tool == MERGE ? "nein-merged.pdf" : tool == SPLIT ? "nein-split.pdf"
                : tool == COMPRESSION ? "nein-compressed.pdf"
                : tool == IMAGES_PDF ? "nein-images.pdf" : "nein-edited.pdf";
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("application/pdf")
                .putExtra(Intent.EXTRA_TITLE, name);
        int request = tool == SPLIT ? SELECTION : tool == COMPRESSION ? COMPRESS
                : tool == IMAGES_PDF ? CREATE_IMAGES_PDF : SAVE;
        startActivityForResult(intent, request);
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null) {
            if (requestCode == OPEN && editor == null && pickedImages.isEmpty()) {
                tool = 0;
                render();
            }
            return;
        }
        if (requestCode == OPEN_READER) {
            Uri uri = resultUri(data);
            if (uri != null) {
                startActivity(new Intent(this, PdfActivity.class).putExtra(PdfActivity.EXTRA_URI, uri));
            }
            return;
        }
        if (requestCode == OPEN) {
            List<Uri> uris = resultUris(data);
            if (uris.isEmpty()) return;
            if (tool == IMAGES_PDF) {
                pickedImages = uris;
                render();
            } else {
                runTask(() -> {
                    if (editor != null) editor.close();
                    selected.clear();
                    clearThumbnails();
                    editor = PdfDocumentEditor.open(this, uris.get(0), new File(getCacheDir(), "pdf-tools-working.pdf"));
                    for (int i = 1; i < uris.size(); i++) editor.append(this, uris.get(i));
                }, null);
            }
            return;
        }
        Uri uri = resultUri(data);
        if (uri == null) return;
        if (requestCode == SAVE) runTask(() -> editor.save(this, uri), this::markDone);
        else if (requestCode == SELECTION) runTask(() -> editor.saveSelection(this, uri, selected), this::markDone);
        else if (requestCode == COMPRESS) {
            int width = compressionMode == 0 ? 1600 : compressionMode == 2 ? 3200 : 2400;
            int quality = compressionMode == 0 ? 85 : compressionMode == 2 ? 95 : 92;
            runTask(() -> editor.compress(this, uri, width, quality), this::markDone);
        } else if (requestCode == EXPORT_IMAGES) runTask(() -> editor.exportImages(this, uri), this::markDone);
        else if (requestCode == CREATE_IMAGES_PDF) runTask(() -> PdfDocumentEditor.createFromImages(
                this, pickedImages, uri, enhanceImages), this::markDone);
    }

    private static Uri resultUri(Intent data) {
        if (data.getData() != null) return data.getData();
        if (data.getClipData() != null && data.getClipData().getItemCount() > 0) {
            return data.getClipData().getItemAt(0).getUri();
        }
        return null;
    }

    private static List<Uri> resultUris(Intent data) {
        List<Uri> uris = new ArrayList<>();
        if (data.getClipData() != null) {
            for (int i = 0; i < data.getClipData().getItemCount(); i++) {
                uris.add(data.getClipData().getItemAt(i).getUri());
            }
        } else if (data.getData() != null) {
            uris.add(data.getData());
        }
        return uris;
    }

    private void runTask(Task task, Runnable success) {
        if (busy) return;
        setBusy(true);
        executor.execute(() -> {
            try {
                task.run();
                runOnUiThread(() -> {
                    if (destroyed) return;
                    clearThumbnails();
                    render();
                    if (success != null) success.run();
                });
            } catch (Exception error) {
                runOnUiThread(() -> {
                    if (!destroyed) {
                        if (status == null) render();
                        setBusy(false);
                        status.setText(LanguageStore.text(this, LanguageStore.ERROR));
                    }
                });
            }
        });
    }

    private void markDone() {
        completed = true;
        render();
    }

    private void resetTool() {
        if (editor != null) {
            editor.close();
            editor = null;
        }
        selected.clear();
        pickedImages = new ArrayList<>();
        clearThumbnails();
        tool = 0;
        completed = false;
        render();
    }

    private void setBusy(boolean value) {
        busy = value;
        progress.setVisibility(value ? View.VISIBLE : View.GONE);
        if (grid != null) grid.setEnabled(!value);
        if (primaryAction != null) primaryAction.setEnabled(!value);
    }

    private void loadThumbnail(ImageView image, int index) {
        image.setTag(index);
        image.setImageDrawable(null);
        Bitmap cached = thumbnails.get(index);
        if (cached != null) {
            image.setImageBitmap(cached);
            return;
        }
        executor.execute(() -> {
            try {
                Bitmap bitmap = editor.thumbnail(index);
                if (bitmap == null) return;
                thumbnails.put(index, bitmap);
                runOnUiThread(() -> {
                    if (!destroyed && image.getTag().equals(index)) image.setImageBitmap(bitmap);
                });
            } catch (RuntimeException ignored) {
            }
        });
    }

    private void loadImage(ImageView image, Uri uri) {
        image.setTag(uri.toString());
        image.setImageDrawable(null);
        executor.execute(() -> {
            try (InputStream input = getContentResolver().openInputStream(uri)) {
                BitmapFactory.Options options = new BitmapFactory.Options();
                options.inSampleSize = 4;
                Bitmap bitmap = BitmapFactory.decodeStream(input, null, options);
                if (bitmap == null) return;
                runOnUiThread(() -> {
                    if (!destroyed && image.getTag().equals(uri.toString())) image.setImageBitmap(bitmap);
                });
            } catch (IOException | RuntimeException ignored) {
            }
        });
    }

    private void clearThumbnails() {
        for (int i = 0; i < thumbnails.size(); i++) thumbnails.valueAt(i).recycle();
        thumbnails.clear();
    }

    @Override public void onBackPressed() {
        if (tool != 0 && !busy) resetTool();
        else if (!busy) super.onBackPressed();
    }

    @Override protected void onDestroy() {
        destroyed = true;
        executor.shutdownNow();
        if (editor != null) editor.close();
        clearThumbnails();
        super.onDestroy();
    }

    private final class PageGridView extends GridView {
        PageGridView() {
            super(PdfToolsActivity.this);
        }

        @Override public boolean dispatchTouchEvent(android.view.MotionEvent event) {
            if (event.getActionMasked() == android.view.MotionEvent.ACTION_DOWN) {
                dragStartX = event.getX();
                dragStartY = event.getY();
            }
            if (dragPosition >= 0) {
                handlePageDrag(this, event);
                return true;
            }
            return super.dispatchTouchEvent(event);
        }
    }

    private final class PageAdapter extends BaseAdapter {
        @Override public int getCount() {
            return tool == IMAGES_PDF ? pickedImages.size() : editor == null ? 0 : editor.pageCount();
        }

        @Override public Object getItem(int position) {
            return position;
        }

        @Override public long getItemId(int position) {
            return position;
        }

        @Override public View getView(int position, View convertView, ViewGroup parent) {
            LinearLayout cell = AppUi.vertical(PdfToolsActivity.this);
            cell.setPadding(AppUi.dp(PdfToolsActivity.this, 4), 0, AppUi.dp(PdfToolsActivity.this, 4), 0);
            ImageView image = new ImageView(PdfToolsActivity.this);
            image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            image.setBackgroundColor(Color.WHITE);
            cell.addView(image, new LinearLayout.LayoutParams(-1, AppUi.dp(PdfToolsActivity.this, 170)));
            if (tool == IMAGES_PDF) loadImage(image, pickedImages.get(position));
            else loadThumbnail(image, position);
            LinearLayout controls = AppUi.horizontal(PdfToolsActivity.this);
            controls.setGravity(Gravity.CENTER_VERTICAL);
            if (tool == SPLIT) {
                CheckBox page = new CheckBox(PdfToolsActivity.this);
                page.setText(getString(R.string.page, position + 1, editor.pageCount()));
                page.setTextColor(ThemeStore.text(PdfToolsActivity.this));
                page.setButtonTintList(android.content.res.ColorStateList.valueOf(ThemeStore.accent(PdfToolsActivity.this)));
                page.setChecked(selected.contains(position));
                page.setOnCheckedChangeListener((view, checked) -> {
                    if (checked) selected.add(position);
                    else selected.remove(position);
                });
                controls.addView(page, new LinearLayout.LayoutParams(0, -2, 1));
            } else {
                TextView label = AppUi.text(PdfToolsActivity.this,
                        tool == IMAGES_PDF ? String.valueOf(position + 1) : getString(R.string.page, position + 1, editor.pageCount()), 13, ThemeStore.muted(PdfToolsActivity.this));
                controls.addView(label, new LinearLayout.LayoutParams(0, -2, 1));
            }
            if (tool == MERGE || tool == ORGANIZE || tool == IMAGES_PDF) {
                controls.addView(pageControl("↑", view -> move(position, position - 1)));
                controls.addView(pageControl("↓", view -> move(position, position + 1)));
            }
            if (tool == ORGANIZE || tool == IMAGES_PDF) {
                controls.addView(pageControl(tool == ORGANIZE ? "↻" : "×", view -> {
                    if (tool == ORGANIZE) runTask(() -> editor.rotatePage(position), null);
                    else deleteImage(position);
                }));
            }
            if (tool == ORGANIZE) controls.addView(pageControl("×", view -> runTask(() -> editor.deletePage(position), null)));
            cell.addView(controls);
            cell.setTag(position);
            cell.setLongClickable(true);
            return cell;
        }
    }

    private boolean startPageDrag(View view, int position) {
        if (busy || (tool != MERGE && tool != ORGANIZE && tool != IMAGES_PDF)) return false;
        dragPosition = position;
        dragTargetPosition = position;
        draggedView = view;
        view.setAlpha(0.85f);
        view.setElevation(AppUi.dp(this, 8));
        view.getParent().requestDisallowInterceptTouchEvent(true);
        return true;
    }

    private boolean handlePageDrag(GridView pages, android.view.MotionEvent event) {
        int action = event.getActionMasked();
        if (action == android.view.MotionEvent.ACTION_MOVE) {
            int target = findDropTarget(pages, (int) event.getX(), (int) event.getY());
            if (target != GridView.INVALID_POSITION) {
                dragTargetPosition = target;
                View targetView = pages.getChildAt(target - pages.getFirstVisiblePosition());
                if (dragTargetView != null && dragTargetView != draggedView) dragTargetView.setAlpha(1f);
                dragTargetView = targetView;
                if (targetView != draggedView) targetView.setAlpha(0.55f);
            }
            if (draggedView != null) {
                draggedView.setTranslationX(event.getX() - dragStartX);
                draggedView.setTranslationY(event.getY() - dragStartY);
            }
            return true;
        }
        if (action == android.view.MotionEvent.ACTION_UP || action == android.view.MotionEvent.ACTION_CANCEL) {
            int from = dragPosition;
            int to = dragTargetPosition;
            finishPageDrag();
            if (action == android.view.MotionEvent.ACTION_UP && from != to) move(from, to);
            return true;
        }
        return true;
    }

    private int findDropTarget(GridView pages, int x, int y) {
        for (int index = 0; index < pages.getChildCount(); index++) {
            View child = pages.getChildAt(index);
            if (child != draggedView && x >= child.getLeft() && x < child.getRight()
                    && y >= child.getTop() && y < child.getBottom()) {
                return pages.getFirstVisiblePosition() + index;
            }
        }
        return GridView.INVALID_POSITION;
    }

    private void finishPageDrag() {
        if (draggedView != null) {
            draggedView.setAlpha(1f);
            draggedView.setTranslationX(0);
            draggedView.setTranslationY(0);
            draggedView.setElevation(0);
            draggedView.getParent().requestDisallowInterceptTouchEvent(false);
        }
        if (dragTargetView != null && dragTargetView != draggedView) dragTargetView.setAlpha(1f);
        dragPosition = -1;
        dragTargetPosition = -1;
        draggedView = null;
        dragTargetView = null;
    }

    private Button pageControl(String text, View.OnClickListener listener) {
        Button button = new Button(this);
        button.setText(text);
        button.setTextColor(ThemeStore.accent(this));
        button.setTextSize(16);
        button.setBackgroundColor(Color.TRANSPARENT);
        button.setContentDescription(text);
        button.setOnClickListener(listener);
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setPadding(AppUi.dp(this, 6), 0, AppUi.dp(this, 6), 0);
        button.setLayoutParams(new LinearLayout.LayoutParams(AppUi.dp(this, 36), AppUi.dp(this, 44)));
        return button;
    }

    private void move(int from, int to) {
        if (to < 0 || to >= (tool == IMAGES_PDF ? pickedImages.size() : editor.pageCount())) return;
        if (tool == IMAGES_PDF) {
            Uri moved = pickedImages.remove(from);
            pickedImages.add(to, moved);
            adapter.notifyDataSetChanged();
        } else {
            runTask(() -> editor.movePage(from, to), null);
        }
    }

    private void deleteImage(int position) {
        pickedImages.remove(position);
        adapter.notifyDataSetChanged();
    }

    private interface Task {
        void run() throws Exception;
    }
}
