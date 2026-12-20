package com.knowpulse.controller;

import com.knowpulse.common.Result;
import com.knowpulse.dto.DashboardOverviewVO;
import com.knowpulse.dto.DashboardRankingsVO;
import com.knowpulse.dto.DashboardTrendItemVO;
import com.knowpulse.dto.KbDistributionItemVO;
import com.knowpulse.security.RequireAdmin;
import com.knowpulse.service.AdminDashboardService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "管理员数据监控看板")
@RestController
@RequestMapping("/api/admin/dashboard")
@RequireAdmin
@RequiredArgsConstructor
public class AdminDashboardController {

    private final AdminDashboardService adminDashboardService;

    @Operation(summary = "查询看板核心 KPI 概览")
    @GetMapping("/overview")
    public Result<DashboardOverviewVO> getOverview() {
        return Result.ok(adminDashboardService.getOverview());
    }

    @Operation(summary = "查询近 N 日问答调用、缓存命中与 Token 趋势")
    @GetMapping("/trends")
    public Result<List<DashboardTrendItemVO>> getTrends(
            @RequestParam(defaultValue = "7") int days) {
        return Result.ok(adminDashboardService.getTrends(days));
    }

    @Operation(summary = "查询各知识库文档与切片分布")
    @GetMapping("/kb-distribution")
    public Result<List<KbDistributionItemVO>> getKbDistribution() {
        return Result.ok(adminDashboardService.getKbDistribution());
    }

    @Operation(summary = "查询高频提问与热门引用文档 Top N 榜单")
    @GetMapping("/rankings")
    public Result<DashboardRankingsVO> getRankings(
            @RequestParam(defaultValue = "10") int limit) {
        return Result.ok(adminDashboardService.getRankings(limit));
    }
}
