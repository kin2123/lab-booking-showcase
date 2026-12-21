package com.lab.reservation.dto;

import lombok.Data;

@Data
public class ChunkRow {
    private Long chunkId;
    private Long documentId;
    private String documentTitle;
    private String section;
    private String content;
    private String embedding;
}
