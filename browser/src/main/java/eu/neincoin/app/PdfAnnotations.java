package eu.neincoin.app;

import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.pdmodel.PDPage;
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream;
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle;
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

public final class PdfAnnotations {
    private PdfAnnotations() {}

    public static void write(File source, OutputStream output, List<Stroke> strokes) throws IOException {
        if (source == null || output == null) throw new IOException("Missing annotation input or output");
        try (PDDocument document = PDDocument.load(source)) {
            if (strokes != null) {
                for (Stroke stroke : strokes) {
                    if (stroke == null || stroke.pageIndex < 0
                            || stroke.pageIndex >= document.getNumberOfPages()) continue;
                    writeStroke(document, stroke);
                }
            }
            document.save(output);
        }
    }

    private static void writeStroke(PDDocument document, Stroke stroke) throws IOException {
        List<Point> points = new ArrayList<>();
        for (Point point : stroke.points) {
            if (point != null && valid(point.xRatio) && valid(point.yRatio)
                    && point.xRatio >= 0 && point.xRatio <= 1
                    && point.yRatio >= 0 && point.yRatio <= 1) points.add(point);
        }
        if (points.isEmpty()) return;
        PDPage page = document.getPage(stroke.pageIndex);
        PDRectangle mediaBox = page.getMediaBox();
        float mediaWidth = mediaBox.getWidth();
        float mediaHeight = mediaBox.getHeight();
        try (PDPageContentStream stream = new PDPageContentStream(document, page,
                PDPageContentStream.AppendMode.APPEND, true, true)) {
            stream.setStrokingColor((stroke.color >> 16) & 0xFF,
                    (stroke.color >> 8) & 0xFF, stroke.color & 0xFF);
            stream.setLineWidth(Math.max(2f, mediaWidth * stroke.widthRatio));
            stream.setLineCapStyle(1);
            stream.setLineJoinStyle(1);
            PDExtendedGraphicsState highlight = new PDExtendedGraphicsState();
            highlight.setStrokingAlphaConstant(stroke.alpha);
            stream.setGraphicsStateParameters(highlight);
            boolean first = true;
            float firstX = 0;
            float firstY = 0;
            for (Point point : points) {
                float x = point.xRatio * mediaWidth;
                float y = mediaHeight * (1 - point.yRatio);
                if (first) {
                    stream.moveTo(x, y);
                    firstX = x;
                    firstY = y;
                    first = false;
                } else {
                    stream.lineTo(x, y);
                }
            }
            if (points.size() == 1) stream.lineTo(firstX + 0.01f, firstY);
            stream.stroke();
        }
    }

    private static boolean valid(float value) {
        return !Float.isNaN(value) && !Float.isInfinite(value);
    }

    public static final class Point {
        public final float xRatio;
        public final float yRatio;

        public Point(float xRatio, float yRatio) {
            this.xRatio = xRatio;
            this.yRatio = yRatio;
        }
    }

    public static final class Stroke {
        public final int pageIndex;
        public final List<Point> points;
        public final int color;
        public final float widthRatio;
        public final float alpha;

        public Stroke(int pageIndex, List<Point> points) {
            this(pageIndex, points, 0xFFFFDC00, 0.018f, 0.55f);
        }

        public Stroke(int pageIndex, List<Point> points, int color, float widthRatio, float alpha) {
            this.pageIndex = pageIndex;
            this.points = new ArrayList<>(points);
            this.color = color;
            this.widthRatio = widthRatio;
            this.alpha = alpha;
        }
    }
}
