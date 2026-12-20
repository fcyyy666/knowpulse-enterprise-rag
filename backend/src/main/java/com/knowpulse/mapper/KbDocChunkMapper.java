package com.knowpulse.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.knowpulse.entity.KbDocChunk;
import com.knowpulse.rag.retrieve.ChunkKeywordHit;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

public interface KbDocChunkMapper extends BaseMapper<KbDocChunk> {

    @Select("""
            <script>
            SELECT c.id, c.kb_id, c.doc_id, c.chunk_index, c.content, c.vector_id,
                   d.file_name,
                   MATCH(c.content) AGAINST(#{query} IN NATURAL LANGUAGE MODE) AS score
            FROM kb_doc_chunk c
            INNER JOIN kb_document d ON d.id = c.doc_id
            WHERE d.parse_status = 'COMPLETED'
              <if test="kbId != null">
                AND c.kb_id = #{kbId}
              </if>
              AND MATCH(c.content) AGAINST(#{query} IN NATURAL LANGUAGE MODE) &gt; 0
            ORDER BY score DESC
            LIMIT #{limit}
            </script>
            """)
    List<ChunkKeywordHit> searchByFullText(@Param("kbId") Long kbId,
                                           @Param("query") String query,
                                           @Param("limit") int limit);

    @Select("""
            <script>
            SELECT c.id, c.kb_id, c.doc_id, c.chunk_index, c.content, c.vector_id,
                   d.file_name,
                   1.0 AS score
            FROM kb_doc_chunk c
            INNER JOIN kb_document d ON d.id = c.doc_id
            WHERE d.parse_status = 'COMPLETED'
              <if test="kbId != null">
                AND c.kb_id = #{kbId}
              </if>
              AND c.content LIKE CONCAT('%', #{token}, '%')
            ORDER BY c.doc_id ASC, c.chunk_index ASC
            LIMIT #{limit}
            </script>
            """)
    List<ChunkKeywordHit> searchByLike(@Param("kbId") Long kbId,
                                       @Param("token") String token,
                                       @Param("limit") int limit);

    @Select("""
            <script>
            SELECT c.id, c.kb_id, c.doc_id, c.chunk_index, c.content, c.vector_id,
                   d.file_name,
                   MATCH(c.content) AGAINST(#{query} IN NATURAL LANGUAGE MODE) AS score
            FROM kb_doc_chunk c
            INNER JOIN kb_document d ON d.id = c.doc_id
            WHERE d.parse_status = 'COMPLETED'
              AND c.kb_id IN
              <foreach collection="kbIds" item="id" open="(" separator="," close=")">
                #{id}
              </foreach>
              AND MATCH(c.content) AGAINST(#{query} IN NATURAL LANGUAGE MODE) &gt; 0
            ORDER BY score DESC
            LIMIT #{limit}
            </script>
            """)
    List<ChunkKeywordHit> searchByFullTextInKbs(@Param("kbIds") List<Long> kbIds,
                                                @Param("query") String query,
                                                @Param("limit") int limit);

    @Select("""
            <script>
            SELECT c.id, c.kb_id, c.doc_id, c.chunk_index, c.content, c.vector_id,
                   d.file_name,
                   1.0 AS score
            FROM kb_doc_chunk c
            INNER JOIN kb_document d ON d.id = c.doc_id
            WHERE d.parse_status = 'COMPLETED'
              AND c.kb_id IN
              <foreach collection="kbIds" item="id" open="(" separator="," close=")">
                #{id}
              </foreach>
              AND c.content LIKE CONCAT('%', #{token}, '%')
            ORDER BY c.doc_id ASC, c.chunk_index ASC
            LIMIT #{limit}
            </script>
            """)
    List<ChunkKeywordHit> searchByLikeInKbs(@Param("kbIds") List<Long> kbIds,
                                            @Param("token") String token,
                                            @Param("limit") int limit);
}
