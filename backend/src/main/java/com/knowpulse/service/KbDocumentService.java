package com.knowpulse.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.knowpulse.dto.KbDocChunkVO;
import com.knowpulse.dto.KbDocumentContentVO;
import com.knowpulse.dto.KbDocumentVO;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

public interface KbDocumentService {

    IPage<KbDocumentVO> pageDocuments(Long kbId, long pageNum, long pageSize, String keyword, String parseStatus);

    IPage<KbDocumentVO> searchAccessibleDocuments(String keyword, long pageNum, long pageSize);

    KbDocumentVO uploadDocument(Long kbId, MultipartFile file, Long uploaderId);

    void reparseDocument(Long docId);

    void deleteDocument(Long docId);

    List<KbDocChunkVO> listChunks(Long docId, String keyword);

    KbDocumentContentVO getDocumentContent(Long docId);

    void downloadDocument(Long docId, HttpServletResponse response);
}
