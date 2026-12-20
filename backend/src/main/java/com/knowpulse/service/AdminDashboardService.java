package com.knowpulse.service;

import com.knowpulse.dto.DashboardOverviewVO;
import com.knowpulse.dto.DashboardRankingsVO;
import com.knowpulse.dto.DashboardTrendItemVO;
import com.knowpulse.dto.KbDistributionItemVO;

import java.util.List;

public interface AdminDashboardService {
    DashboardOverviewVO getOverview();

    List<DashboardTrendItemVO> getTrends(int days);

    List<KbDistributionItemVO> getKbDistribution();

    DashboardRankingsVO getRankings(int limit);
}
