package com.knowpulse;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.knowpulse.common.DepartmentConstants;
import com.knowpulse.entity.KbBase;
import com.knowpulse.mapper.KbBaseMapper;
import com.knowpulse.rag.governance.HotQaCacheService;
import com.knowpulse.security.KbPermissionService;
import com.knowpulse.security.UserContext;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class Batch2PermissionTest {

    private final KbPermissionService permissionService =
            new KbPermissionService(Mockito.mock(KbBaseMapper.class));

    @Test
    void visibilityAndDepartmentAccessWorkCorrectly() {
        UserContext.LoginUser admin = new UserContext.LoginUser(1L, "admin", "ADMIN", "系统管理", "j1");
        UserContext.LoginUser devLi = new UserContext.LoginUser(3L, "dev_li", "USER", "研发部", "j2");
        UserContext.LoginUser hrWang = new UserContext.LoginUser(4L, "hr_wang", "USER", "人事部", "j3");

        KbBase publicKb = new KbBase();
        publicKb.setId(1L);
        publicKb.setVisibility("PUBLIC");
        publicKb.setAllowedDepartments("");

        KbBase devKb = new KbBase();
        devKb.setId(3L);
        devKb.setVisibility("DEPARTMENT");
        devKb.setAllowedDepartments("研发部");

        KbBase adminKb = new KbBase();
        adminKb.setId(4L);
        adminKb.setVisibility("ADMIN_ONLY");
        adminKb.setAllowedDepartments("");

        assertTrue(permissionService.canAccessKb(admin, publicKb));
        assertTrue(permissionService.canAccessKb(admin, devKb));
        assertTrue(permissionService.canAccessKb(admin, adminKb));

        assertTrue(permissionService.canAccessKb(devLi, publicKb));
        assertTrue(permissionService.canAccessKb(devLi, devKb));
        assertFalse(permissionService.canAccessKb(devLi, adminKb));

        assertTrue(permissionService.canAccessKb(hrWang, publicKb));
        assertFalse(permissionService.canAccessKb(hrWang, devKb));
        assertFalse(permissionService.canAccessKb(hrWang, adminKb));
    }

    @Test
    void departmentNormalizationRejectsAdminDeptForEmployee() {
        assertEquals("研发部", DepartmentConstants.normalizeForEmployee("研发部"));
        assertEquals("行政部", DepartmentConstants.normalizeForEmployee("系统管理"));
        assertEquals("行政部", DepartmentConstants.normalizeForEmployee("不存在部门"));
        assertEquals("系统管理", DepartmentConstants.normalize("系统管理"));
    }

    @Test
    void hotCacheKeysIsolateAcrossPermissionScopes() {
        UserContext.LoginUser admin = new UserContext.LoginUser(1L, "admin", "ADMIN", "系统管理", "j1");
        UserContext.LoginUser devLi = new UserContext.LoginUser(3L, "dev_li", "USER", "研发部", "j2");
        UserContext.LoginUser hrWang = new UserContext.LoginUser(4L, "hr_wang", "USER", "人事部", "j3");

        String adminScope = permissionService.buildCachePermissionScope(admin);
        String devScope = permissionService.buildCachePermissionScope(devLi);
        String hrScope = permissionService.buildCachePermissionScope(hrWang);

        assertEquals("admin", adminScope);
        assertEquals("dept:研发部", devScope);
        assertEquals("dept:人事部", hrScope);

        String kAdmin = HotQaCacheService.buildCacheKey(null, adminScope, "堡垒机端口是多少？");
        String kDev = HotQaCacheService.buildCacheKey(null, devScope, "堡垒机端口是多少？");
        String kHr = HotQaCacheService.buildCacheKey(null, hrScope, "堡垒机端口是多少？");

        assertNotEquals(kAdmin, kDev);
        assertNotEquals(kDev, kHr);
        assertNotEquals(kAdmin, kHr);

        // 仅保留合法业务部门并去重
        String normalized = permissionService.normalizeAllowedDepartments(
                "DEPARTMENT", List.of("研发部", "系统管理", "研发部", "财务部"));
        assertEquals("研发部,财务部", normalized);

        // 兼容 2 参调用
        HotQaCacheService cache = new HotQaCacheService(Mockito.mock(StringRedisTemplate.class), new ObjectMapper());
        assertNotNullKey(cache);
    }

    private void assertNotNullKey(HotQaCacheService cache) {
        assertTrue(HotQaCacheService.buildCacheKey(1L, "年假").startsWith("kp:cache:qa:1:"));
    }
}
