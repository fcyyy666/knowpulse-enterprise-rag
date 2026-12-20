package com.knowpulse.security;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.knowpulse.common.BusinessException;
import com.knowpulse.common.DepartmentConstants;
import com.knowpulse.common.ErrorCode;
import com.knowpulse.entity.KbBase;
import com.knowpulse.mapper.KbBaseMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class KbPermissionService {

    public static final String VISIBILITY_PUBLIC = "PUBLIC";
    public static final String VISIBILITY_DEPARTMENT = "DEPARTMENT";
    public static final String VISIBILITY_ADMIN_ONLY = "ADMIN_ONLY";

    private final KbBaseMapper kbBaseMapper;

    public String normalizeVisibility(String visibility) {
        if (!StringUtils.hasText(visibility)) {
            return VISIBILITY_PUBLIC;
        }
        String upper = visibility.trim().toUpperCase(Locale.ROOT);
        if (VISIBILITY_DEPARTMENT.equals(upper) || VISIBILITY_ADMIN_ONLY.equals(upper)) {
            return upper;
        }
        return VISIBILITY_PUBLIC;
    }

    public String normalizeAllowedDepartments(String visibility, List<String> departments) {
        if (!VISIBILITY_DEPARTMENT.equals(normalizeVisibility(visibility)) || departments == null || departments.isEmpty()) {
            return "";
        }
        Set<String> valid = new LinkedHashSet<>();
        for (String d : departments) {
            if (StringUtils.hasText(d)) {
                String trimmed = d.trim();
                if (DepartmentConstants.ALL.contains(trimmed)) {
                    valid.add(trimmed);
                }
            }
        }
        return String.join(",", valid);
    }

    public List<String> parseAllowedDepartments(String raw) {
        if (!StringUtils.hasText(raw)) {
            return List.of();
        }
        Set<String> result = new LinkedHashSet<>();
        for (String part : raw.split(",")) {
            if (StringUtils.hasText(part)) {
                result.add(part.trim());
            }
        }
        return new ArrayList<>(result);
    }

    public boolean canAccessKb(UserContext.LoginUser user, KbBase kb) {
        if (user == null || kb == null) {
            return false;
        }
        if ("ADMIN".equalsIgnoreCase(user.getRole())) {
            return true;
        }
        String visibility = normalizeVisibility(kb.getVisibility());
        if (VISIBILITY_PUBLIC.equals(visibility)) {
            return true;
        }
        if (VISIBILITY_ADMIN_ONLY.equals(visibility)) {
            return false;
        }
        String userDept = DepartmentConstants.normalize(user.getDepartment());
        return parseAllowedDepartments(kb.getAllowedDepartments()).contains(userDept);
    }

    public List<Long> getAccessibleKbIds(UserContext.LoginUser user) {
        if (user == null) {
            return List.of();
        }
        List<KbBase> all = kbBaseMapper.selectList(
                new LambdaQueryWrapper<KbBase>().orderByAsc(KbBase::getId));
        return all.stream()
                .filter(kb -> canAccessKb(user, kb))
                .map(KbBase::getId)
                .toList();
    }

    public KbBase assertCanAccessKb(UserContext.LoginUser user, Long kbId) {
        KbBase kb = kbBaseMapper.selectById(kbId);
        if (kb == null) {
            throw new BusinessException(ErrorCode.KB_NOT_FOUND);
        }
        if (!canAccessKb(user, kb)) {
            throw new BusinessException(ErrorCode.KB_ACCESS_DENIED);
        }
        return kb;
    }

    public String buildCachePermissionScope(UserContext.LoginUser user) {
        if (user == null) {
            return "anon";
        }
        if ("ADMIN".equalsIgnoreCase(user.getRole())) {
            return "admin";
        }
        return "dept:" + DepartmentConstants.normalize(user.getDepartment());
    }
}
