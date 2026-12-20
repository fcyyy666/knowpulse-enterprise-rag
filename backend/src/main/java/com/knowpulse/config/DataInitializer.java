package com.knowpulse.config;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.knowpulse.entity.KbBase;
import com.knowpulse.entity.KbDocument;
import com.knowpulse.entity.SysUser;
import com.knowpulse.mapper.KbBaseMapper;
import com.knowpulse.mapper.KbDocumentMapper;
import com.knowpulse.mapper.SysUserMapper;
import com.knowpulse.rag.ingest.DocumentIngestionService;
import com.knowpulse.security.PasswordUtil;
import com.knowpulse.storage.FileStorageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class DataInitializer implements ApplicationRunner {

    private final SysUserMapper sysUserMapper;
    private final KbBaseMapper kbBaseMapper;
    private final KbDocumentMapper kbDocumentMapper;
    private final FileStorageService fileStorageService;
    private final DocumentIngestionService documentIngestionService;
    private final ObjectMapper objectMapper;
    private final ConfigurableApplicationContext applicationContext;

    @Value("${knowpulse.seed.sample-docs-enabled:true}")
    private boolean sampleDocsEnabled;

    @Value("${knowpulse.seed.sample-docs-dir:}")
    private String sampleDocsDir;

    @Value("${knowpulse.seed.run-once:false}")
    private boolean runOnce;

    @Value("${knowpulse.seed.force-reparse:false}")
    private boolean forceReparse;

    @Override
    public void run(ApplicationArguments args) {
        int exitCode = 0;
        try {
            int createdUsers = initUsers();
            int createdKbs = initKnowledgeBases();

            if (sampleDocsEnabled) {
                importSampleDocs(createdUsers, createdKbs);
            } else {
                log.info("Demo init finished: createdUsers={}, createdKbs={}, sampleDocsEnabled=false",
                        createdUsers, createdKbs);
            }
            if (runOnce && forceReparse) {
                reparseAllDocuments();
            }
        } catch (Exception ex) {
            exitCode = 1;
            if (runOnce) {
                log.error("Seed run-once failed: {}", ex.getMessage(), ex);
            } else {
                log.warn("Skip demo data initialization (database or storage may not be ready yet): {}", ex.getMessage());
            }
        } finally {
            if (runOnce) {
                int code = exitCode;
                Thread shutdownThread = new Thread(() -> {
                    int appExit = SpringApplication.exit(applicationContext, () -> code);
                    System.exit(appExit);
                }, "knowpulse-seed-shutdown");
                shutdownThread.setDaemon(false);
                shutdownThread.start();
            }
        }
    }

    private int initUsers() {
        int count = 0;
        count += ensureUser("admin", "admin123", "KP-1001", "系统管理员", "平台超级管理员", "admin@knowpulse.local", "ADMIN", "系统管理", 1);
        count += ensureUser("employee", "123456", "KP-1002", "张明", "行政专员", "employee@knowpulse.local", "USER", "行政部", 1);
        count += ensureUser("adm_zhou", "adm123456", "KP-1003", "周琳", "行政主管", "adm_zhou@knowpulse.local", "USER", "行政部", 1);
        count += ensureUser("adm_wu", "adm123456", "KP-1004", "吴磊", "IT资产管理员", "adm_wu@knowpulse.local", "USER", "行政部", 1);
        count += ensureUser("dev_li", "dev123456", "KP-1005", "李华", "高级Java开发工程师", "dev_li@knowpulse.local", "USER", "研发部", 1);
        count += ensureUser("dev_chen", "dev123456", "KP-1006", "陈涛", "Java架构师", "dev_chen@knowpulse.local", "USER", "研发部", 1);
        count += ensureUser("dev_xu", "dev123456", "KP-1007", "徐佳", "SRE运维工程师", "dev_xu@knowpulse.local", "USER", "研发部", 1);
        count += ensureUser("hr_wang", "hr123456", "KP-1008", "王芳", "资深HRBP", "hr_wang@knowpulse.local", "USER", "人事部", 1);
        count += ensureUser("hr_lin", "hr123456", "KP-1009", "林悦", "招聘经理", "hr_lin@knowpulse.local", "USER", "人事部", 1);
        count += ensureUser("hr_sun_left", "hr123456", "KP-1010", "孙强", "薪酬专员", "hr_sun_left@knowpulse.local", "USER", "人事部", 0);
        count += ensureUser("fin_zhao", "fin123456", "KP-1011", "赵敏", "财务经理", "fin_zhao@knowpulse.local", "USER", "财务部", 1);
        count += ensureUser("fin_qian", "fin123456", "KP-1012", "钱程", "费用会计", "fin_qian@knowpulse.local", "USER", "财务部", 1);
        return count;
    }

    private int initKnowledgeBases() {
        int count = 0;
        count += ensureKb(
                "员工手册与行政制度",
                "涵盖考勤休假、差旅报销、新员工入职与IT设备领用、办公安全及会议室用印管理规定。",
                "Notebook",
                "PUBLIC",
                ""
        );
        count += ensureKb(
                "后端研发与运维规范",
                "涵盖 Java 编码规范、API 设计约定、Git 分支管理与 CI/CD 发版流程及线上故障排查手册。",
                "Cpu",
                "PUBLIC",
                ""
        );
        count += ensureKb(
                "研发部核心架构与安全规范",
                "包含生产网关配置、微服务接口鉴权、MySQL 慢查询治理与密钥轮换规范，仅研发部与管理员可见。",
                "Cpu",
                "DEPARTMENT",
                "研发部"
        );
        count += ensureKb(
                "人事制度与薪酬绩效库",
                "涵盖招聘面试流程、内推奖励、试用期转正评估及年度绩效考核与调薪晋升制度，仅人事部与管理员可见。",
                "User",
                "DEPARTMENT",
                "人事部"
        );
        count += ensureKb(
                "财务内控与税务报销库",
                "包含差旅与日常费用报销审核细则、发票查重规范及供应商采购分级比价付款制度，财务部与行政部共享可见。",
                "Wallet",
                "DEPARTMENT",
                "财务部,行政部"
        );
        count += ensureKb(
                "平台合规与审计运维手册",
                "包含企业知识库数据分级标准、AI问答安全红线、系统巡检备份与P0故障应急预案，仅系统管理员可见。",
                "Lock",
                "ADMIN_ONLY",
                ""
        );
        return count;
    }

    private void importSampleDocs(int createdUsers, int createdKbs) throws Exception {
        Path docsDir = resolveSampleDocsDir();
        if (docsDir == null) {
            log.info("Demo init finished: createdUsers={}, createdKbs={}, sample-docs manifest.json not found",
                    createdUsers, createdKbs);
            return;
        }
        Path manifestPath = docsDir.resolve("manifest.json");
        List<SampleDocEntry> entries = objectMapper.readValue(
                Files.readString(manifestPath),
                new TypeReference<>() {
                }
        );

        Long uploaderId = resolveAdminId();
        int imported = 0;
        int skipped = 0;
        int failed = 0;

        for (SampleDocEntry entry : entries) {
            if (entry == null || !StringUtils.hasText(entry.kbName()) || !StringUtils.hasText(entry.fileName())) {
                continue;
            }
            KbBase kb = kbBaseMapper.selectOne(
                    new LambdaQueryWrapper<KbBase>().eq(KbBase::getName, entry.kbName().trim()));
            if (kb == null) {
                log.warn("Skip sample doc {}: target kb '{}' not found", entry.fileName(), entry.kbName());
                failed++;
                continue;
            }
            Path filePath = docsDir.resolve(entry.fileName().trim());
            if (!Files.isRegularFile(filePath)) {
                log.warn("Skip sample doc {}: local file not found at {}", entry.fileName(), filePath);
                failed++;
                continue;
            }

            Long existing = kbDocumentMapper.selectCount(new LambdaQueryWrapper<KbDocument>()
                    .eq(KbDocument::getKbId, kb.getId())
                    .eq(KbDocument::getFileName, entry.fileName().trim())
                    .ne(KbDocument::getParseStatus, "FAILED"));
            if (existing != null && existing > 0) {
                skipped++;
                continue;
            }

            String fileName = entry.fileName().trim();
            String ext = extractExtension(fileName);
            String safeName = fileName.replaceAll("[\\r\\n\"\\\\/]+", "_");
            String objectKey = String.format("kb/%d/%s_%s",
                    kb.getId(), UUID.randomUUID().toString().replace("-", ""), safeName);
            long fileSize = Files.size(filePath);
            try (InputStream is = Files.newInputStream(filePath)) {
                fileStorageService.upload(objectKey, is, fileSize, resolveContentType(ext));
            }

            KbDocument doc = new KbDocument();
            doc.setKbId(kb.getId());
            doc.setFileName(fileName);
            doc.setFileType(ext);
            doc.setFileSize(fileSize);
            doc.setMinioBucket(fileStorageService.getBucket());
            doc.setMinioObjectKey(objectKey);
            doc.setParseStatus("PENDING");
            doc.setChunkCount(0);
            doc.setErrorMsg("");
            doc.setUploaderId(uploaderId);
            kbDocumentMapper.insert(doc);
            documentIngestionService.refreshKbStats(kb.getId());

            if (runOnce) {
                documentIngestionService.processDocumentSync(doc.getId());
                KbDocument refreshed = kbDocumentMapper.selectById(doc.getId());
                if (refreshed != null && "COMPLETED".equalsIgnoreCase(refreshed.getParseStatus())) {
                    imported++;
                } else {
                    failed++;
                }
            } else {
                documentIngestionService.processDocumentAsync(doc.getId());
                imported++;
            }
        }

        log.info("Demo init summary: createdUsers={}, createdKbs={}, importedDocs={}, skippedDocs={}, failedDocs={}",
                createdUsers, createdKbs, imported, skipped, failed);
    }

    private void reparseAllDocuments() {
        List<KbDocument> docs = kbDocumentMapper.selectList(
                new LambdaQueryWrapper<KbDocument>().orderByAsc(KbDocument::getId));
        int reparsed = 0;
        int failed = 0;
        for (KbDocument doc : docs) {
            documentIngestionService.processDocumentSync(doc.getId());
            KbDocument refreshed = kbDocumentMapper.selectById(doc.getId());
            if (refreshed != null && "COMPLETED".equalsIgnoreCase(refreshed.getParseStatus())) {
                reparsed++;
            } else {
                failed++;
            }
        }
        log.info("Force reparse summary: totalDocs={}, completed={}, failed={}", docs.size(), reparsed, failed);
    }

    private Path resolveSampleDocsDir() {
        if (StringUtils.hasText(sampleDocsDir)) {
            Path custom = Paths.get(sampleDocsDir.trim());
            if (Files.isRegularFile(custom.resolve("manifest.json"))) {
                return custom;
            }
        }
        List<Path> candidates = List.of(
                Paths.get("docs/sample-docs"),
                Paths.get("../docs/sample-docs"),
                Paths.get("../../docs/sample-docs")
        );
        for (Path candidate : candidates) {
            if (Files.isRegularFile(candidate.resolve("manifest.json"))) {
                return candidate.normalize();
            }
        }
        return null;
    }

    private Long resolveAdminId() {
        SysUser admin = sysUserMapper.selectOne(
                new LambdaQueryWrapper<SysUser>().eq(SysUser::getUsername, "admin"));
        return admin != null ? admin.getId() : 1L;
    }

    private int ensureUser(String username, String rawPassword, String employeeNo, String nickname,
                           String jobTitle, String email, String role, String department, int status) {
        SysUser existing = sysUserMapper.selectOne(
                new LambdaQueryWrapper<SysUser>().eq(SysUser::getUsername, username));
        if (existing != null) {
            boolean needPatch = !StringUtils.hasText(existing.getEmployeeNo())
                    || !StringUtils.hasText(existing.getJobTitle());
            if (needPatch) {
                SysUser patch = new SysUser();
                patch.setId(existing.getId());
                if (!StringUtils.hasText(existing.getEmployeeNo())) {
                    patch.setEmployeeNo(employeeNo);
                }
                if (!StringUtils.hasText(existing.getJobTitle())) {
                    patch.setJobTitle(jobTitle);
                }
                sysUserMapper.updateById(patch);
            }
            return 0;
        }
        SysUser user = new SysUser();
        user.setEmployeeNo(employeeNo);
        user.setUsername(username);
        user.setPasswordHash(PasswordUtil.encode(rawPassword));
        user.setNickname(nickname);
        user.setJobTitle(jobTitle);
        user.setEmail(email);
        user.setRole(role);
        user.setDepartment(department);
        user.setStatus(status);
        sysUserMapper.insert(user);
        log.info("Initialized default user: {} / {} ({}, {}, status={})", employeeNo, username, role, department, status);
        return 1;
    }

    private int ensureKb(String name, String description, String icon, String visibility, String allowedDepartments) {
        Long count = kbBaseMapper.selectCount(new LambdaQueryWrapper<KbBase>().eq(KbBase::getName, name));
        if (count != null && count > 0) {
            return 0;
        }
        KbBase kb = new KbBase();
        kb.setName(name);
        kb.setDescription(description);
        kb.setIcon(icon);
        kb.setVisibility(visibility);
        kb.setAllowedDepartments(allowedDepartments);
        kb.setDocCount(0);
        kb.setChunkCount(0);
        kb.setCreatorId(resolveAdminId());
        kbBaseMapper.insert(kb);
        log.info("Initialized knowledge base: {} ({})", name, visibility);
        return 1;
    }

    private String extractExtension(String fileName) {
        int idx = fileName.lastIndexOf('.');
        if (idx < 0 || idx == fileName.length() - 1) {
            return "";
        }
        return fileName.substring(idx + 1).toLowerCase(Locale.ROOT);
    }

    private String resolveContentType(String ext) {
        return switch (ext) {
            case "md" -> "text/markdown";
            case "txt" -> "text/plain";
            case "pdf" -> "application/pdf";
            case "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
            default -> "application/octet-stream";
        };
    }

    private record SampleDocEntry(String kbName, String fileName) {
    }
}
