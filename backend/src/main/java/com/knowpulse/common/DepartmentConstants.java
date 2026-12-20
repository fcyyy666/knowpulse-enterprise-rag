package com.knowpulse.common;

import org.springframework.util.StringUtils;

import java.util.List;

public final class DepartmentConstants {

    public static final String DEFAULT_DEPARTMENT = "行政部";
    public static final String ADMIN_DEPARTMENT = "系统管理";

    public static final List<String> ALL = List.of(
            "研发部",
            "行政部",
            "人事部",
            "财务部"
    );

    private DepartmentConstants() {
    }

    public static String normalize(String department) {
        if (!StringUtils.hasText(department)) {
            return DEFAULT_DEPARTMENT;
        }
        String trimmed = department.trim();
        if (ADMIN_DEPARTMENT.equals(trimmed)) {
            return ADMIN_DEPARTMENT;
        }
        return ALL.contains(trimmed) ? trimmed : DEFAULT_DEPARTMENT;
    }

    public static String normalizeForEmployee(String department) {
        if (!StringUtils.hasText(department)) {
            return DEFAULT_DEPARTMENT;
        }
        String trimmed = department.trim();
        return ALL.contains(trimmed) ? trimmed : DEFAULT_DEPARTMENT;
    }
}
