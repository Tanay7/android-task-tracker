package io.github.tanay7.tasks.ui;

import android.graphics.Canvas;
import android.graphics.pdf.PdfDocument;

import java.io.IOException;
import java.io.OutputStream;

/** Writes a report as a PDF file with Android's own PDF maker. */
final class Pdf {

    /** Only counts the pages. */
    static final Paper.Pages COUNT = new Paper.Pages() {
        @Override
        public Canvas start(int number) {
            return null;
        }

        @Override
        public void end(int number) {}
    };

    private Pdf() {}

    static void write(Report report, int width, int height, OutputStream out) throws IOException {
        PdfDocument pdf = new PdfDocument();
        try {
            report.draw(new Paper.Pages() {
                private PdfDocument.Page page;

                @Override
                public Canvas start(int number) {
                    page = pdf.startPage(new PdfDocument.PageInfo.Builder(width, height, number).create());
                    return page.getCanvas();
                }

                @Override
                public void end(int number) {
                    pdf.finishPage(page);
                }
            }, width, height);
            pdf.writeTo(out);
        } finally {
            pdf.close();
        }
    }
}
