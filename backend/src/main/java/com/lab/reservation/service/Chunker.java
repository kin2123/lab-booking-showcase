package com.lab.reservation.service;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class Chunker {

    private static final Pattern HEADING = Pattern.compile("^(#{1,4})\\s+(.+)$");
    private static final Pattern SENTENCE = Pattern.compile("(?<=[。！？；!?;])\\s*");

    private Chunker() {
    }

    public record Chunk(int index, String section, String content) {
    }

    public static List<Chunk> chunk(String input, int maxChars, int overlap) {
        String text = input.replace('\u3000', ' ').trim();
        text = text.replaceAll("[ \\t]+", " ");
        text = text.replaceAll("\\n{3,}", "\n\n");
        List<Chunk> chunks = new ArrayList<>();
        int index = 0;
        for (Section section : splitSections(text)) {
            List<String> paragraphs = new ArrayList<>();
            for (String paragraph : section.body().split("\\n\\s*\\n")) {
                if (!paragraph.strip().isEmpty()) {
                    paragraphs.add(paragraph.strip());
                }
            }
            String buffer = "";
            for (String paragraph : paragraphs) {
                for (String piece : splitLongParagraph(paragraph, maxChars)) {
                    if (buffer.isEmpty()) {
                        buffer = piece;
                    } else if (buffer.length() + piece.length() + 1 <= maxChars) {
                        buffer = buffer + "\n" + piece;
                    } else {
                        chunks.add(new Chunk(index++, section.title(), buffer.strip()));
                        String tail = overlap > 0 && buffer.length() > overlap
                                ? buffer.substring(buffer.length() - overlap) : "";
                        buffer = (tail + "\n" + piece).strip();
                    }
                }
            }
            if (!buffer.strip().isEmpty()) {
                chunks.add(new Chunk(index++, section.title(), buffer.strip()));
            }
        }
        return chunks;
    }

    private static List<Section> splitSections(String text) {
        List<Section> sections = new ArrayList<>();
        String currentTitle = "概述";
        StringBuilder currentBody = new StringBuilder();
        for (String line : text.replace("\r\n", "\n").replace("\r", "\n").split("\n", -1)) {
            Matcher matcher = HEADING.matcher(line.strip());
            if (matcher.matches()) {
                if (!currentBody.toString().strip().isEmpty()) {
                    sections.add(new Section(currentTitle, currentBody.toString()));
                }
                currentTitle = matcher.group(2).strip();
                currentBody = new StringBuilder();
            } else {
                currentBody.append(line).append('\n');
            }
        }
        if (!currentBody.toString().strip().isEmpty()) {
            sections.add(new Section(currentTitle, currentBody.toString()));
        }
        if (sections.isEmpty()) {
            sections.add(new Section("概述", text));
        }
        return sections;
    }

    private static List<String> splitLongParagraph(String paragraph, int maxChars) {
        if (paragraph.length() <= maxChars) {
            return List.of(paragraph);
        }
        String[] sentences = SENTENCE.split(paragraph);
        List<String> chunks = new ArrayList<>();
        StringBuilder buffer = new StringBuilder();
        for (String sentence : sentences) {
            String value = sentence.strip();
            if (value.isEmpty()) {
                continue;
            }
            if (buffer.length() + value.length() <= maxChars) {
                buffer.append(value);
            } else {
                if (!buffer.isEmpty()) {
                    chunks.add(buffer.toString());
                }
                if (value.length() > maxChars) {
                    for (int start = 0; start < value.length(); start += maxChars) {
                        chunks.add(value.substring(start, Math.min(start + maxChars, value.length())));
                    }
                    buffer = new StringBuilder();
                } else {
                    buffer = new StringBuilder(value);
                }
            }
        }
        if (!buffer.isEmpty()) {
            chunks.add(buffer.toString());
        }
        return chunks;
    }

    private record Section(String title, String body) {
    }
}
