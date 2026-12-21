package com.lab.reservation.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.lab.reservation.dto.ChunkRow;
import com.lab.reservation.entity.KbChunk;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface KbChunkMapper extends BaseMapper<KbChunk> {

    @Select("""
            SELECT c.id AS chunk_id, c.document_id, d.title AS document_title,
                   c.section, c.content, c.embedding
            FROM kb_chunks c
            JOIN kb_documents d ON d.id = c.document_id
            WHERE d.status = 'ready' AND c.embedding_model = #{model}
            ORDER BY c.id ASC
            """)
    List<ChunkRow> selectReadyChunks(String model);
}
