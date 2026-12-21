package com.lab.reservation.service;

import com.lab.reservation.common.ApiException;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.apache.poi.xwpf.usermodel.XWPFTableCell;
import org.apache.poi.xwpf.usermodel.XWPFTableRow;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

@Component
public class DocumentParser {

    public String parse(String filename, byte[] raw) {
        String suffix = suffix(filename);
        try {
            return switch (suffix) {
                case ".txt", ".md", ".markdown", ".csv" -> decode(raw);
                case ".pdf" -> parsePdf(raw);
                case ".docx" -> parseDocx(raw);
                case ".doc" -> throw ApiException.badRequest("暂不支持旧版 .doc，请另存为 .docx 或 PDF 后上传");
                default -> throw ApiException.badRequest("仅支持 txt、md、csv、pdf、docx 格式");
            };
        } catch (ApiException exception) {
            throw exception;
        } catch (Exception exception) {
            throw ApiException.badRequest("文档解析失败，请检查文件格式");
        }
    }

    private String parsePdf(byte[] raw) throws Exception {
        if (raw.length < 5 || raw[0] != '%' || raw[1] != 'P' || raw[2] != 'D' || raw[3] != 'F') {
            throw ApiException.badRequest("文件内容不是有效的 PDF");
        }
        try (PDDocument document = Loader.loadPDF(raw)) {
            return new PDFTextStripper().getText(document);
        }
    }

    private String parseDocx(byte[] raw) throws Exception {
        if (raw.length < 4 || raw[0] != 'P' || raw[1] != 'K' || raw[2] != 3 || raw[3] != 4) {
            throw ApiException.badRequest("文件内容不是有效的 DOCX");
        }
        StringBuilder text = new StringBuilder();
        try (XWPFDocument document = new XWPFDocument(new ByteArrayInputStream(raw))) {
            document.getParagraphs().forEach(paragraph -> text.append(paragraph.getText()).append('\n'));
            for (XWPFTable table : document.getTables()) {
                for (XWPFTableRow row : table.getRows()) {
                    StringBuilder line = new StringBuilder();
                    for (XWPFTableCell cell : row.getTableCells()) {
                        if (!line.isEmpty()) {
                            line.append(" | ");
                        }
                        line.append(cell.getText().strip());
                    }
                    text.append(line).append('\n');
                }
            }
        }
        return text.toString();
    }

    private String decode(byte[] raw) {
        String value = new String(raw, StandardCharsets.UTF_8);
        if (value.indexOf('\uFFFD') >= 0) {
            value = new String(raw, Charset.forName("GB18030"));
        }
        return value.startsWith("\uFEFF") ? value.substring(1) : value;
    }

    private String suffix(String filename) {
        int index = filename == null ? -1 : filename.lastIndexOf('.');
        return index < 0 ? "" : filename.substring(index).toLowerCase(Locale.ROOT);
    }
}
