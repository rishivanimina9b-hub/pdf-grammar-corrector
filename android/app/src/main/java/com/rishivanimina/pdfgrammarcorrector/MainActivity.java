package com.rishivanimina.pdfgrammarcorrector;

import android.app.Activity;
import android.content.ContentResolver;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.tom_roush.pdfbox.android.PDFBoxResourceLoader;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.pdmodel.PDPage;
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream;
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle;
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font;
import com.tom_roush.pdfbox.text.PDFTextStripper;

import org.languagetool.JLanguageTool;
import org.languagetool.language.AmericanEnglish;
import org.languagetool.rules.RuleMatch;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MainActivity extends Activity {
    private static final int REQUEST_OPEN_PDF = 1;
    private static final int REQUEST_SAVE_PDF = 2;
    private static final int MAX_UPLOAD_BYTES = 12 * 1024 * 1024;
    private static final int MAX_PAGES = 100;
    private static final int MAX_EXTRACTED_CHARACTERS = 250_000;

    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private TextView fileLabel;
    private TextView statusLabel;
    private Button correctButton;
    private byte[] correctedPdf;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        PDFBoxResourceLoader.init(getApplicationContext());
        buildScreen();
    }

    private void buildScreen() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setPadding(dp(24), dp(28), dp(24), dp(24));
        root.setBackgroundColor(0xFFF7F8FB);

        TextView title = new TextView(this);
        title.setText("PDF Grammar Corrector");
        title.setTextColor(0xFF202938);
        title.setTextSize(26);
        title.setGravity(Gravity.CENTER);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        root.addView(title, matchWrap());

        TextView subtitle = new TextView(this);
        subtitle.setText("Check English grammar and spelling in a PDF. Your file stays on this device.");
        subtitle.setTextColor(0xFF657080);
        subtitle.setTextSize(15);
        subtitle.setGravity(Gravity.CENTER);
        subtitle.setPadding(0, dp(12), 0, dp(24));
        root.addView(subtitle, matchWrap());

        TextView limits = new TextView(this);
        limits.setText("Selectable text only · Up to 12 MB · English (US)");
        limits.setTextColor(0xFF657080);
        limits.setTextSize(13);
        limits.setGravity(Gravity.CENTER);
        limits.setPadding(0, 0, 0, dp(22));
        root.addView(limits, matchWrap());

        Button chooseButton = new Button(this);
        chooseButton.setText("Choose a PDF");
        chooseButton.setOnClickListener(view -> openPdfPicker());
        root.addView(chooseButton, matchWidthWrap());

        fileLabel = new TextView(this);
        fileLabel.setText("No PDF selected");
        fileLabel.setTextColor(0xFF657080);
        fileLabel.setTextSize(14);
        fileLabel.setGravity(Gravity.CENTER);
        fileLabel.setPadding(0, dp(12), 0, dp(8));
        root.addView(fileLabel, matchWrap());

        correctButton = new Button(this);
        correctButton.setText("Correct my PDF");
        correctButton.setEnabled(false);
        correctButton.setOnClickListener(view -> {
            if (selectedUri != null) {
                correctPdf(selectedUri);
            }
        });
        root.addView(correctButton, matchWidthWrap());

        statusLabel = new TextView(this);
        statusLabel.setText("Corrections run locally on this device.");
        statusLabel.setTextColor(0xFF245C40);
        statusLabel.setTextSize(14);
        statusLabel.setGravity(Gravity.CENTER);
        statusLabel.setPadding(0, dp(18), 0, 0);
        root.addView(statusLabel, matchWrap());

        setContentView(root);
    }

    private Uri selectedUri;

    private void openPdfPicker() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/pdf");
        startActivityForResult(intent, REQUEST_OPEN_PDF);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        if (requestCode == REQUEST_OPEN_PDF) {
            selectedUri = data.getData();
            fileLabel.setText(selectedUri.getLastPathSegment() == null
                    ? "PDF selected"
                    : selectedUri.getLastPathSegment());
            correctButton.setEnabled(true);
            statusLabel.setText("Ready to check. Your PDF stays on this device.");
        } else if (requestCode == REQUEST_SAVE_PDF) {
            saveCorrectedPdf(data.getData());
        }
    }

    private void correctPdf(Uri uri) {
        selectedUri = uri;
        correctButton.setEnabled(false);
        statusLabel.setText("Checking locally. The first check may take a little longer.");
        worker.execute(() -> {
            try {
                CorrectionResult result = processPdf(uri);
                runOnUiThread(() -> {
                    correctedPdf = result.pdf;
                    correctButton.setEnabled(true);
                    statusLabel.setText(
                            "Corrected " + result.applied + " issue(s). Review the PDF before sharing.");
                    Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                    intent.addCategory(Intent.CATEGORY_OPENABLE);
                    intent.setType("application/pdf");
                    intent.putExtra(Intent.EXTRA_TITLE, "corrected-document.pdf");
                    startActivityForResult(intent, REQUEST_SAVE_PDF);
                });
            } catch (Exception error) {
                runOnUiThread(() -> {
                    correctButton.setEnabled(true);
                    statusLabel.setText(messageFor(error));
                });
            }
        });
    }

    private CorrectionResult processPdf(Uri uri) throws Exception {
        byte[] source;
        try (InputStream input = getContentResolver().openInputStream(uri)) {
            if (input == null) {
                throw new IOException("The selected PDF could not be opened.");
            }
            source = readLimited(input, MAX_UPLOAD_BYTES);
        }

        String extracted;
        int pages;
        try (PDDocument document = PDDocument.load(new ByteArrayInputStream(source))) {
            if (document.isEncrypted()) {
                throw new IOException("Password-protected PDFs are not supported.");
            }
            pages = document.getNumberOfPages();
            if (pages > MAX_PAGES) {
                throw new IOException("PDFs must contain 100 pages or fewer.");
            }
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setPageEnd("\n\n");
            extracted = stripper.getText(document);
        }

        if (extracted.length() > MAX_EXTRACTED_CHARACTERS) {
            throw new IOException("This PDF contains too much text to process.");
        }
        if (extracted.trim().isEmpty()) {
            throw new IOException("No selectable text was found. Scanned PDFs need OCR first.");
        }

        AmericanEnglish language = new AmericanEnglish();
        JLanguageTool grammarTool = new JLanguageTool(language);
        List<RuleMatch> matches;
        try {
            matches = grammarTool.check(extracted);
        } finally {
            language.close();
        }

        CorrectionResult corrected = applySuggestions(extracted, matches);
        return new CorrectionResult(
                createSimplePdf(corrected.text),
                corrected.applied);
    }

    private static byte[] readLimited(InputStream input, int limit) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int total = 0;
        int count;
        while ((count = input.read(buffer)) != -1) {
            total += count;
            if (total > limit) {
                throw new IOException("The PDF must be 12 MB or smaller.");
            }
            output.write(buffer, 0, count);
        }
        return output.toByteArray();
    }

    private static CorrectionResult applySuggestions(String text, List<RuleMatch> matches) {
        List<Correction> candidates = new ArrayList<>();
        for (RuleMatch match : matches) {
            List<String> suggestions = match.getSuggestedReplacements();
            int start = match.getFromPos();
            int end = match.getToPos();
            if (!suggestions.isEmpty() && start >= 0 && end > start && end <= text.length()) {
                candidates.add(new Correction(start, end, suggestions.get(0)));
            }
        }

        candidates.sort(Comparator.comparingInt(correction -> correction.start));
        List<Correction> accepted = new ArrayList<>();
        int previousEnd = -1;
        for (Correction candidate : candidates) {
            if (candidate.start >= previousEnd) {
                accepted.add(candidate);
                previousEnd = candidate.end;
            }
        }

        StringBuilder corrected = new StringBuilder(text);
        for (int i = accepted.size() - 1; i >= 0; i--) {
            Correction correction = accepted.get(i);
            corrected.replace(correction.start, correction.end, correction.replacement);
        }
        return new CorrectionResult(corrected.toString(), accepted.size());
    }

    private static byte[] createSimplePdf(String text) throws IOException {
        List<String> lines = wrapText(text);
        List<List<String>> pages = new ArrayList<>();
        List<String> pageLines = new ArrayList<>();
        int maxLinesPerPage = 48;
        for (String line : lines) {
            if (pageLines.size() >= maxLinesPerPage) {
                pages.add(pageLines);
                pageLines = new ArrayList<>();
            }
            pageLines.add(line);
        }
        if (!pageLines.isEmpty() || pages.isEmpty()) {
            pages.add(pageLines);
        }

        try (PDDocument document = new PDDocument();
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            for (List<String> pageLinesForPage : pages) {
                PDPage page = new PDPage(PDRectangle.A4);
                document.addPage(page);
                try (PDPageContentStream stream = new PDPageContentStream(document, page)) {
                    stream.beginText();
                    stream.setFont(PDType1Font.HELVETICA, 10.5f);
                    stream.setLeading(15);
                    stream.newLineAtOffset(52, 790);
                    for (String line : pageLinesForPage) {
                        stream.showText(line);
                        stream.newLine();
                    }
                    stream.endText();
                }
            }
            document.save(output);
            return output.toByteArray();
        }
    }

    private static List<String> wrapText(String text) throws IOException {
        List<String> lines = new ArrayList<>();
        for (String paragraph : text.split("\\R\\s*\\R")) {
            StringBuilder line = new StringBuilder();
            for (String word : paragraph.trim().split("\\s+")) {
                if (word.isEmpty()) {
                    continue;
                }
                String candidate = line.length() == 0 ? word : line + " " + word;
                if (PDType1Font.HELVETICA.getStringWidth(candidate) / 1000f * 10.5f > 490
                        && line.length() > 0) {
                    lines.add(line.toString());
                    line.setLength(0);
                    line.append(word);
                } else {
                    if (line.length() > 0) {
                        line.append(' ');
                    }
                    line.append(word);
                }
            }
            lines.add(line.toString());
            lines.add("");
        }
        return lines;
    }

    private void saveCorrectedPdf(Uri destination) {
        if (destination == null || correctedPdf == null) {
            return;
        }
        try {
            ContentResolver resolver = getContentResolver();
            try (OutputStream output = resolver.openOutputStream(destination, "w")) {
                if (output == null) {
                    throw new IOException("Could not save the corrected PDF.");
                }
                output.write(correctedPdf);
            }
            correctedPdf = null;
            statusLabel.setText("Saved corrected-document.pdf. Review it before sharing.");
        } catch (IOException error) {
            statusLabel.setText(messageFor(error));
        }
    }

    private static String messageFor(Exception error) {
        String message = error.getMessage();
        return message == null || message.trim().isEmpty()
                ? "The PDF could not be corrected. Please try another file."
                : message;
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private LinearLayout.LayoutParams matchWidthWrap() {
        LinearLayout.LayoutParams params = matchWrap();
        params.topMargin = dp(8);
        return params;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onDestroy() {
        worker.shutdownNow();
        super.onDestroy();
    }

    private static final class Correction {
        final int start;
        final int end;
        final String replacement;

        Correction(int start, int end, String replacement) {
            this.start = start;
            this.end = end;
            this.replacement = replacement;
        }
    }

    private static final class CorrectionResult {
        final byte[] pdf;
        final String text;
        final int applied;

        CorrectionResult(byte[] pdf, int applied) {
            this.pdf = pdf;
            this.text = null;
            this.applied = applied;
        }

        CorrectionResult(String text, int applied) {
            this.pdf = null;
            this.text = text;
            this.applied = applied;
        }
    }
}
