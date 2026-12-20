package com.knowpulse.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.knowpulse.common.BusinessException;
import com.knowpulse.common.ErrorCode;
import com.knowpulse.dto.KbBaseRequest;
import com.knowpulse.dto.KbBaseVO;
import com.knowpulse.entity.KbBase;
import com.knowpulse.entity.KbDocument;
import com.knowpulse.mapper.KbBaseMapper;
import com.knowpulse.mapper.KbDocumentMapper;
import com.knowpulse.rag.governance.HotQaCacheService;
import com.knowpulse.security.KbPermissionService;
import com.knowpulse.security.UserContext;
import com.knowpulse.service.AuditLogService;
import com.knowpulse.service.KbBaseService;
import com.knowpulse.service.KbDocumentService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.List;

@Service
@RequiredArgsConstructor
public class KbBaseServiceImpl implements KbBaseService {

    private final KbBaseMapper kbBaseMapper;
    private final KbDocumentMapper kbDocumentMapper;
    private final KbDocumentService kbDocumentService;
    private final HotQaCacheService hotQaCacheService;
    private final KbPermissionService kbPermissionService;
    private final AuditLogService auditLogService;

    @Override
    public List<KbBaseVO> listAll() {
        UserContext.LoginUser currentUser = UserContext.get();
        List<KbBase> list = kbBaseMapper.selectList(
                new LambdaQueryWrapper<KbBase>().orderByAsc(KbBase::getId));
        return list.stream()
                .filter(kb -> currentUser == null || kbPermissionService.canAccessKb(currentUser, kb))
                .map(this::toVO)
                .toList();
    }

    @Override
    public KbBaseVO create(KbBaseRequest request, Long creatorId) {
        String name = request.getName().trim();
        Long exists = kbBaseMapper.selectCount(
                new LambdaQueryWrapper<KbBase>().eq(KbBase::getName, name));
        if (exists != null && exists > 0) {
            throw new BusinessException(ErrorCode.KB_NAME_EXISTS);
        }

        String visibility = kbPermissionService.normalizeVisibility(request.getVisibility());
        String allowedDepts = kbPermissionService.normalizeAllowedDepartments(visibility, request.getAllowedDepartments());
        if (KbPermissionService.VISIBILITY_DEPARTMENT.equals(visibility) && !StringUtils.hasText(allowedDepts)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST.getCode(), "指定部门可见时请至少选择一个授权部门");
        }

        KbBase kb = new KbBase();
        kb.setName(name);
        kb.setDescription(request.getDescription() == null ? "" : request.getDescription().trim());
        kb.setIcon(StringUtils.hasText(request.getIcon()) ? request.getIcon().trim() : "Folder");
        kb.setVisibility(visibility);
        kb.setAllowedDepartments(allowedDepts);
        kb.setDocCount(0);
        kb.setChunkCount(0);
        kb.setCreatorId(creatorId);
        kbBaseMapper.insert(kb);

        UserContext.LoginUser currentUser = UserContext.get();
        auditLogService.log(
                creatorId,
                currentUser != null ? currentUser.getUsername() : "admin",
                "KB",
                "CREATE_KB",
                "KB_BASE",
                String.valueOf(kb.getId()),
                String.format("新建知识库：%s（%s）", name, visibility),
                null,
                true
        );

        return toVO(kbBaseMapper.selectById(kb.getId()));
    }

    @Override
    public KbBaseVO update(Long id, KbBaseRequest request) {
        KbBase kb = kbBaseMapper.selectById(id);
        if (kb == null) {
            throw new BusinessException(ErrorCode.KB_NOT_FOUND);
        }
        String name = request.getName().trim();
        Long duplicate = kbBaseMapper.selectCount(
                new LambdaQueryWrapper<KbBase>()
                        .eq(KbBase::getName, name)
                        .ne(KbBase::getId, id));
        if (duplicate != null && duplicate > 0) {
            throw new BusinessException(ErrorCode.KB_NAME_EXISTS);
        }

        String visibility = kbPermissionService.normalizeVisibility(
                request.getVisibility() != null ? request.getVisibility() : kb.getVisibility());
        String allowedDepts = kbPermissionService.normalizeAllowedDepartments(visibility, request.getAllowedDepartments());
        if (KbPermissionService.VISIBILITY_DEPARTMENT.equals(visibility) && !StringUtils.hasText(allowedDepts)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST.getCode(), "指定部门可见时请至少选择一个授权部门");
        }

        KbBase update = new KbBase();
        update.setId(id);
        update.setName(name);
        update.setDescription(request.getDescription() == null ? "" : request.getDescription().trim());
        if (StringUtils.hasText(request.getIcon())) {
            update.setIcon(request.getIcon().trim());
        }
        update.setVisibility(visibility);
        update.setAllowedDepartments(allowedDepts);
        kbBaseMapper.updateById(update);
        hotQaCacheService.evictByKbId(id);

        UserContext.LoginUser currentUser = UserContext.get();
        auditLogService.log(
                currentUser != null ? currentUser.getUserId() : null,
                currentUser != null ? currentUser.getUsername() : "admin",
                "KB",
                "UPDATE_KB",
                "KB_BASE",
                String.valueOf(id),
                String.format("更新知识库：%s（%s %s）", name, visibility, allowedDepts),
                null,
                true
        );

        return toVO(kbBaseMapper.selectById(id));
    }

    @Override
    public void delete(Long id) {
        KbBase kb = kbBaseMapper.selectById(id);
        if (kb == null) {
            throw new BusinessException(ErrorCode.KB_NOT_FOUND);
        }
        List<KbDocument> docs = kbDocumentMapper.selectList(
                new LambdaQueryWrapper<KbDocument>()
                        .select(KbDocument::getId)
                        .eq(KbDocument::getKbId, id));
        for (KbDocument doc : docs) {
            kbDocumentService.deleteDocument(doc.getId());
        }
        kbBaseMapper.deleteById(id);
        hotQaCacheService.evictByKbId(id);

        UserContext.LoginUser currentUser = UserContext.get();
        auditLogService.log(
                currentUser != null ? currentUser.getUserId() : null,
                currentUser != null ? currentUser.getUsername() : "admin",
                "KB",
                "DELETE_KB",
                "KB_BASE",
                String.valueOf(id),
                "删除知识库：" + kb.getName(),
                null,
                true
        );
    }

    private KbBaseVO toVO(KbBase kb) {
        String visibility = kbPermissionService.normalizeVisibility(kb.getVisibility());
        return new KbBaseVO(
                kb.getId(),
                kb.getName(),
                kb.getDescription(),
                kb.getIcon(),
                visibility,
                kbPermissionService.parseAllowedDepartments(kb.getAllowedDepartments()),
                kb.getDocCount() == null ? 0 : kb.getDocCount(),
                kb.getChunkCount() == null ? 0 : kb.getChunkCount(),
                kb.getCreatedAt(),
                kb.getUpdatedAt()
        );
    }
}
