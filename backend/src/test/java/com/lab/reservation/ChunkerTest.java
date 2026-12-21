package com.lab.reservation;

import com.lab.reservation.service.Chunker;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ChunkerTest {

    @Test
    void splitsMarkdownByHeading() {
        String text = "# 一、安全规范\n进入实验室必须穿实验服。\n\n# 二、操作步骤\n开机前检查电源。";
        List<Chunker.Chunk> chunks = Chunker.chunk(text, 600, 80);
        assertThat(chunks).hasSize(2);
        assertThat(chunks.get(0).section()).isEqualTo("一、安全规范");
        assertThat(chunks.get(1).section()).isEqualTo("二、操作步骤");
    }

    @Test
    void keepsChunksWithinSizeLimit() {
        String text = "# 设备手册\n" + "这是一段用于测试分块长度的文字。".repeat(200);
        List<Chunker.Chunk> chunks = Chunker.chunk(text, 600, 80);
        assertThat(chunks).isNotEmpty();
        assertThat(chunks).allSatisfy(chunk -> assertThat(chunk.content().length()).isLessThanOrEqualTo(700));
    }

    @Test
    void handlesPlainTextWithoutHeadings() {
        List<Chunker.Chunk> chunks = Chunker.chunk("没有标题的普通文本，用于验证默认章节。", 600, 80);
        assertThat(chunks).hasSize(1);
        assertThat(chunks.get(0).section()).isEqualTo("概述");
    }

    @Test
    void preservesChunkIndexes() {
        String text = "# A\n第一段。\n\n# B\n第二段。\n\n# C\n第三段。";
        List<Chunker.Chunk> chunks = Chunker.chunk(text, 600, 80);
        for (int index = 0; index < chunks.size(); index++) {
            assertThat(chunks.get(index).index()).isEqualTo(index);
        }
    }
}
