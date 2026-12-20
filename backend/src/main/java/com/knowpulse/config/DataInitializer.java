package com.knowpulse.config;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.knowpulse.entity.KbBase;
import com.knowpulse.entity.SysUser;
import com.knowpulse.mapper.KbBaseMapper;
import com.knowpulse.mapper.SysUserMapper;
import com.knowpulse.security.PasswordUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class DataInitializer implements ApplicationRunner {

    private final SysUserMapper sysUserMapper;
    private final KbBaseMapper kbBaseMapper;

    @Override
    public void run(ApplicationArguments args) {
        try {
            ensureUser("admin", "admin123", "系统管理员", "admin@knowpulse.local", "ADMIN", "系统管理");
            ensureUser("employee", "123456", "张明（示例员工）", "employee@knowpulse.local", "USER", "行政部");
            ensureUser("dev_li", "dev123456", "李华（研发部）", "dev_li@knowpulse.local", "USER", "研发部");
            ensureUser("hr_wang", "hr123456", "王芳（人事部）", "hr_wang@knowpulse.local", "USER", "人事部");
            ensureDeptKb();
        } catch (Exception ex) {
            log.warn("Skip demo data initialization (database may not be ready yet): {}", ex.getMessage());
        }
    }

    private void ensureUser(String username, String rawPassword, String nickname, String email,
                            String role, String department) {
        Long count = sysUserMapper.selectCount(
                new LambdaQueryWrapper<SysUser>().eq(SysUser::getUsername, username));
        if (count != null && count > 0) {
            return;
        }
        SysUser user = new SysUser();
        user.setUsername(username);
        user.setPasswordHash(PasswordUtil.encode(rawPassword));
        user.setNickname(nickname);
        user.setEmail(email);
        user.setRole(role);
        user.setDepartment(department);
        user.setStatus(1);
        sysUserMapper.insert(user);
        log.info("Initialized default user: {} ({}, {})", username, role, department);
    }

    private void ensureDeptKb() {
        String name = "研发部核心架构与安全规范";
        Long count = kbBaseMapper.selectCount(new LambdaQueryWrapper<KbBase>().eq(KbBase::getName, name));
        if (count != null && count > 0) {
            return;
        }
        KbBase kb = new KbBase();
        kb.setName(name);
        kb.setDescription("包含生产网关配置、微服务架构设计、密钥轮换与数据库安全规范，仅研发部与管理员可见。");
        kb.setIcon("cpu");
        kb.setVisibility("DEPARTMENT");
        kb.setAllowedDepartments("研发部");
        kb.setDocCount(0);
        kb.setChunkCount(0);
        kb.setCreatorId(1L);
        kbBaseMapper.insert(kb);
        log.info("Initialized department knowledge base: {}", name);
    }
}
