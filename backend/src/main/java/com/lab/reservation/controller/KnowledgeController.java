package com.lab.reservation.controller;

import com.lab.reservation.dto.KnowledgeDtos.KbChunkDto;
import com.lab.reservation.dto.KnowledgeDtos.KbDocumentDetailDto;
import com.lab.reservation.dto.KnowledgeDtos.KbDocumentDto;
import com.lab.reservation.dto.KnowledgeDtos.KbDocumentUpdateRequest;
import com.lab.reservation.dto.KnowledgeDtos.KbTextRequest;
import com.lab.reservation.dto.KnowledgeDtos.SearchHitDto;
import com.lab.reservation.security.CurrentUser;
import com.lab.reservation.service.KnowledgeService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/knowledge")
@RequiredArgsConstructor
public class KnowledgeController {

    private final KnowledgeService knowledgeService;
    private final CurrentUser currentUser;

    @GetMapping("/documents")
    public List<KbDocumentDto> documents() {
        currentUser.require();
        return knowledgeService.list();
    }

    @GetMapping("/documents/{id}")
    public KbDocumentDetailDto document(@PathVariable Long id) {
        currentUser.require();
        return knowledgeService.get(id);
    }

    @GetMapping("/chunks/{id}")
    public KbChunkDto chunk(@PathVariable Long id) {
        currentUser.require();
        return knowledgeService.chunk(id);
    }

    @PostMapping(value = "/documents", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<KbDocumentDto> upload(
            @RequestPart("file") MultipartFile file,
            @RequestParam String title,
            @RequestParam(defaultValue = "设备手册") String category) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(knowledgeService.upload(file, title, category, currentUser.requireAdmin()));
    }

    @PostMapping("/documents/text")
    public ResponseEntity<KbDocumentDto> createText(@Valid @RequestBody KbTextRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(knowledgeService.createText(request, currentUser.requireAdmin()));
    }

    @PostMapping("/documents/{id}/reindex")
    public KbDocumentDto reindex(@PathVariable Long id) {
        return knowledgeService.reindex(id, currentUser.requireAdmin());
    }

    @PutMapping("/documents/{id}")
    public KbDocumentDto update(@PathVariable Long id,
                                @Valid @RequestBody KbDocumentUpdateRequest request) {
        return knowledgeService.update(id, request, currentUser.requireAdmin());
    }

    @DeleteMapping("/documents/{id}")
    public Map<String, Object> delete(@PathVariable Long id) {
        currentUser.requireAdmin();
        knowledgeService.delete(id);
        return Map.of("message", "删除成功");
    }

    @GetMapping("/search")
    public List<SearchHitDto> search(
            @RequestParam String q,
            @RequestParam(name = "top_k", defaultValue = "6") int topK,
            @RequestParam(defaultValue = "hybrid") String mode,
            @RequestParam(name = "vector_weight", defaultValue = "0.9") double vectorWeight,
            @RequestParam(name = "bm25_weight", defaultValue = "0.1") double bm25Weight) {
        currentUser.require();
        return knowledgeService.search(q, topK, mode, vectorWeight, bm25Weight);
    }

    @GetMapping("/stats")
    public Map<String, Object> stats() {
        currentUser.require();
        return knowledgeService.stats();
    }
}
