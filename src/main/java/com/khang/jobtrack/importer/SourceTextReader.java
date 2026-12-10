package com.khang.jobtrack.importer;

import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/** アップロードされたファイル（.docx / .txt）か、貼り付けた文章を読む */
@Component
public class SourceTextReader {

    private final DocxTextExtractor docxTextExtractor;

    public SourceTextReader(DocxTextExtractor docxTextExtractor) {
        this.docxTextExtractor = docxTextExtractor;
    }

    /** ファイルがあればファイルを、なければ貼り付けた文章を使う */
    public String read(MultipartFile file, String text) {
        if (file != null && !file.isEmpty()) {
            String name = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase(Locale.ROOT);
            try {
                if (name.endsWith(".docx")) {
                    return docxTextExtractor.extract(file.getInputStream());
                }
                if (name.endsWith(".txt")) {
                    return new String(file.getBytes(), StandardCharsets.UTF_8);
                }
            } catch (IOException e) {
                throw new DocumentReadException("import.error.read", e);
            }
            throw new DocumentReadException("import.error.type");
        }
        if (text == null || text.isBlank()) {
            throw new DocumentReadException("import.error.empty");
        }
        return text;
    }
}
