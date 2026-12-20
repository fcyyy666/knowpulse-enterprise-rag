<template>
  <div class="kp-page dashboard-page">
    <div class="kp-page-header dashboard-header">
      <div>
        <h1 class="kp-page-title">知识库运营数据看板</h1>
        <p class="kp-page-subtitle">
          总览企业知识库资产、员工问答活跃度、高频极速响应占比、AI 资源消耗与问答质量反馈
        </p>
      </div>
      <div class="header-controls">
        <el-radio-group v-model="selectedDays" size="small" @change="loadTrends">
          <el-radio-button :value="7">近 7 天</el-radio-button>
          <el-radio-button :value="14">近 14 天</el-radio-button>
          <el-radio-button :value="30">近 30 天</el-radio-button>
        </el-radio-group>
        <el-button size="small" icon="Refresh" :loading="loadingAll" @click="refreshAll">
          刷新数据
        </el-button>
      </div>
    </div>

    <!-- 4 大核心 KPI 卡片 -->
    <div v-loading="overviewLoading" class="kpi-grid">
      <div class="kp-card kpi-card">
        <div class="kpi-top">
          <span class="kpi-label">累计智能问答</span>
          <span class="kpi-icon is-blue"><el-icon><ChatDotRound /></el-icon></span>
        </div>
        <div class="kpi-value">{{ formatNumber(overview.totalCalls) }}</div>
        <div class="kpi-desc">
          今日新增 <strong>{{ overview.todayCalls }}</strong> 次 · 成功率
          <strong>{{ overview.successRate.toFixed(1) }}%</strong>
        </div>
      </div>

      <div class="kp-card kpi-card">
        <div class="kpi-top">
          <span class="kpi-label">高频极速响应率</span>
          <span class="kpi-icon is-green"><el-icon><Lightning /></el-icon></span>
        </div>
        <div class="kpi-value">{{ overview.cacheHitRate.toFixed(1) }}<span class="kpi-unit">%</span></div>
        <div class="kpi-desc">
          极速响应 <strong>{{ overview.cacheHitCalls }}</strong> 次 · 有效降低 AI 调用成本
        </div>
      </div>

      <div class="kp-card kpi-card">
        <div class="kpi-top">
          <span class="kpi-label">AI 用量消耗 (Token)</span>
          <span class="kpi-icon is-purple"><el-icon><Coin /></el-icon></span>
        </div>
        <div class="kpi-value">{{ formatNumber(overview.totalTokens) }}</div>
        <div class="kpi-desc">
          输入 <strong>{{ formatNumber(overview.promptTokens) }}</strong> · 输出
          <strong>{{ formatNumber(overview.completionTokens) }}</strong>
        </div>
      </div>

      <div class="kp-card kpi-card">
        <div class="kpi-top">
          <span class="kpi-label">平均响应耗时</span>
          <span class="kpi-icon is-amber"><el-icon><Timer /></el-icon></span>
        </div>
        <div class="kpi-value">
          {{ overview.avgLatencyMs > 0 ? overview.avgLatencyMs : '--' }}
          <span v-if="overview.avgLatencyMs > 0" class="kpi-unit">ms</span>
        </div>
        <div class="kpi-desc">
          满意度 <strong>{{ overview.satisfactionRate.toFixed(1) }}%</strong> · 待处理反馈
          <strong>{{ overview.pendingFeedback }}</strong> 条
        </div>
      </div>
    </div>

      <div class="kp-card asset-strip">
        <div class="asset-item">
          <span class="asset-label">知识库分类</span>
          <span class="asset-value">{{ overview.totalKbs }} 个</span>
        </div>
        <div class="asset-divider" />
        <div class="asset-item">
          <span class="asset-label">已入库文档</span>
          <span class="asset-value">
            {{ overview.completedDocs }}
            <span class="asset-sub">/ {{ overview.totalDocs }}</span>
          </span>
        </div>
        <div class="asset-divider" />
        <div class="asset-item">
          <span class="asset-label">知识索引段落</span>
          <span class="asset-value">{{ formatNumber(overview.totalChunks) }} 个</span>
        </div>
        <div class="asset-divider" />
        <div class="asset-item">
          <span class="asset-label">注册用户</span>
          <span class="asset-value">{{ overview.totalUsers }} 人</span>
        </div>
      </div>

    <!-- 图表区第 1 行：调用趋势 + 知识库分布 -->
    <div class="chart-grid-top">
      <div class="kp-card chart-card">
        <div class="chart-header">
          <span class="chart-title">近 {{ selectedDays }} 日问答量与极速响应趋势</span>
          <span class="chart-hint">总问答次数 vs 高频极速响应</span>
        </div>
        <div ref="callsChartRef" class="chart-box" />
      </div>

      <div class="kp-card chart-card">
        <div class="chart-header">
          <span class="chart-title">知识库内容分布</span>
          <span class="chart-hint">按各库索引段落数占比</span>
        </div>
        <div v-if="hasKbChunks" ref="kbChartRef" class="chart-box" />
        <el-empty v-else description="暂无已入库知识内容" :image-size="76" class="chart-empty" />
      </div>
    </div>

    <!-- 图表区第 2 行：每日 AI 用量与平均耗时 -->
    <div class="kp-card chart-card chart-card-full">
      <div class="chart-header">
        <span class="chart-title">每日 AI 用量与响应速度</span>
        <span class="chart-hint">柱状图：Token 消耗量 · 折线图：平均耗时 (ms)</span>
      </div>
      <div ref="tokenChartRef" class="chart-box chart-box-wide" />
    </div>

    <!-- Top 10 热门榜单 -->
    <div v-loading="rankingsLoading" class="ranking-grid">
      <div class="kp-card ranking-card">
        <div class="chart-header">
          <span class="chart-title">高频提问 Top 10</span>
          <span class="chart-hint">统计员工最常咨询的高频问题</span>
        </div>
        <div v-if="rankings.topQuestions.length > 0" class="ranking-list">
          <div
            v-for="(item, idx) in rankings.topQuestions"
            :key="`q-${idx}`"
            class="ranking-row"
          >
            <span class="rank-badge" :class="idx < 3 ? `is-top-${idx + 1}` : ''">
              {{ idx + 1 }}
            </span>
            <span class="rank-main" :title="item.question">{{ item.question }}</span>
            <span class="rank-count">{{ item.askCount }} 次</span>
          </div>
        </div>
        <el-empty v-else description="暂无提问记录" :image-size="64" class="ranking-empty" />
      </div>

      <div class="kp-card ranking-card">
        <div class="chart-header">
          <span class="chart-title">热门引用文档 Top 10</span>
          <span class="chart-hint">智能问答最常引用的企业文档排行</span>
        </div>
        <div v-if="rankings.topCitedDocs.length > 0" class="ranking-list">
          <div
            v-for="(item, idx) in rankings.topCitedDocs"
            :key="`d-${item.docId ?? idx}`"
            class="ranking-row"
          >
            <span class="rank-badge" :class="idx < 3 ? `is-top-${idx + 1}` : ''">
              {{ idx + 1 }}
            </span>
            <div class="rank-doc-info">
              <div class="rank-main" :title="item.fileName">{{ item.fileName }}</div>
              <div v-if="item.kbName" class="rank-sub">{{ item.kbName }}</div>
            </div>
            <span class="rank-count is-cite">引用 {{ item.citeCount }} 次</span>
          </div>
        </div>
        <el-empty v-else description="暂无文档引用记录" :image-size="64" class="ranking-empty" />
      </div>
    </div>

    <!-- 问答反馈审核管理表 -->
    <div class="kp-card feedback-panel">
      <div class="feedback-header">
        <div>
          <span class="chart-title">问答反馈审核管理</span>
          <span class="feedback-sub">
            共 {{ overview.totalFeedback }} 条评价（👍 {{ overview.positiveFeedback }} / 👎 {{ overview.negativeFeedback }}）
          </span>
        </div>
        <div class="feedback-toolbar">
          <el-select
            v-model="feedbackRating"
            placeholder="全部评价"
            clearable
            size="small"
            style="width: 120px"
            @change="handleFeedbackFilter"
          >
            <el-option label="点赞（有帮助）" :value="1" />
            <el-option label="点踩（需改进）" :value="-1" />
          </el-select>
          <el-select
            v-model="feedbackStatus"
            placeholder="全部状态"
            clearable
            size="small"
            style="width: 120px"
            @change="handleFeedbackFilter"
          >
            <el-option label="待处理" :value="0" />
            <el-option label="已处理" :value="1" />
          </el-select>
          <el-button size="small" icon="Refresh" @click="loadFeedback">刷新</el-button>
        </div>
      </div>

      <div class="table-scroll">
        <el-table v-loading="feedbackLoading" :data="feedbackList" stripe style="width: 100%">
          <el-table-column prop="username" label="用户" width="104" show-overflow-tooltip />
          <el-table-column prop="question" label="用户提问" min-width="150" show-overflow-tooltip />
          <el-table-column v-if="!isCompactTable" label="助手回答摘要" min-width="200" show-overflow-tooltip>
            <template #default="{ row }">
              <span>{{ stripMarkdown(row.answerExcerpt) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="评价" width="84" align="center">
            <template #default="{ row }">
              <el-tag :type="row.rating === 1 ? 'success' : 'danger'" size="small" effect="light">
                {{ row.rating === 1 ? '有帮助' : '需改进' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column v-if="!isCompactTable" label="反馈说明" min-width="130" show-overflow-tooltip>
            <template #default="{ row }">
              <span class="comment-text">{{ row.comment || '—' }}</span>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="82" align="center">
            <template #default="{ row }">
              <el-tag
                :type="row.rating === 1 ? 'success' : row.status === 1 ? 'info' : 'warning'"
                size="small"
                effect="plain"
              >
                {{ row.rating === 1 ? '已归档' : row.status === 1 ? '已处理' : '待处理' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column v-if="!isCompactTable" label="时间" width="142">
            <template #default="{ row }">{{ formatDate(row.createdAt) }}</template>
          </el-table-column>
          <el-table-column
            label="操作"
            :width="isCompactTable ? 166 : 182"
            align="center"
            class-name="fb-action-col"
          >
            <template #default="{ row }">
              <div class="fb-actions">
                <el-button link type="primary" size="small" @click="openFeedbackDetail(row)">
                  查看
                </el-button>
                <span v-if="row.rating === 1" class="resolved-text">无需处理</span>
                <el-button
                  v-else-if="row.status === 0"
                  type="primary"
                  plain
                  size="small"
                  @click="handleResolve(row)"
                >
                  标记已处理
                </el-button>
                <span v-else class="resolved-text">已闭环</span>
              </div>
            </template>
          </el-table-column>
        </el-table>
      </div>

      <div v-if="feedbackTotal > 0" class="pagination-wrap">
        <el-pagination
          v-model:current-page="feedbackPageNum"
          v-model:page-size="feedbackPageSize"
          :total="feedbackTotal"
          :page-sizes="[10, 20, 50]"
          layout="total, sizes, prev, pager, next"
          @current-change="loadFeedback"
          @size-change="handleFeedbackFilter"
        />
      </div>
    </div>

    <!-- 反馈详情查看弹窗 -->
    <el-dialog v-model="feedbackDetailVisible" title="问答反馈详情" width="560px" align-center>
      <div v-if="activeFeedback" class="fb-detail">
        <div class="fb-detail-meta">
          <span>提交人：<strong>{{ activeFeedback.username }}</strong></span>
          <span>时间：{{ formatDate(activeFeedback.createdAt) }}</span>
          <el-tag :type="activeFeedback.rating === 1 ? 'success' : 'danger'" size="small" effect="light">
            {{ activeFeedback.rating === 1 ? '有帮助' : '需改进' }}
          </el-tag>
          <el-tag
            :type="activeFeedback.rating === 1 ? 'success' : activeFeedback.status === 1 ? 'info' : 'warning'"
            size="small"
            effect="plain"
          >
            {{ activeFeedback.rating === 1 ? '已归档' : activeFeedback.status === 1 ? '已处理' : '待处理' }}
          </el-tag>
        </div>
        <div class="fb-detail-block">
          <div class="fb-detail-label">用户提问</div>
          <div class="fb-detail-box">{{ activeFeedback.question || '—' }}</div>
        </div>
        <div class="fb-detail-block">
          <div class="fb-detail-label">助手回答摘要</div>
          <div class="fb-detail-box">{{ stripMarkdown(activeFeedback.answerExcerpt) }}</div>
        </div>
        <div v-if="activeFeedback.comment" class="fb-detail-block">
          <div class="fb-detail-label">用户反馈说明</div>
          <div class="fb-detail-box is-comment">{{ activeFeedback.comment }}</div>
        </div>
        <div v-if="activeFeedback.handleRemark" class="fb-detail-block">
          <div class="fb-detail-label">管理员处理回复</div>
          <div class="fb-detail-box is-remark">{{ activeFeedback.handleRemark }}</div>
        </div>
      </div>
      <template #footer>
        <el-button @click="feedbackDetailVisible = false">关闭</el-button>
        <el-button plain icon="FolderOpened" @click="goToKnowledgeFromFeedback">
          前往知识库修订
        </el-button>
        <el-button
          v-if="activeFeedback && activeFeedback.rating === -1 && activeFeedback.status === 0"
          type="primary"
          @click="handleResolveFromDetail"
        >
          标记已处理
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onMounted, onUnmounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import * as echarts from 'echarts'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  getDashboardOverviewApi,
  getDashboardRankingsApi,
  getDashboardTrendsApi,
  getKbDistributionApi,
  pageAdminFeedbackApi,
  resolveAdminFeedbackApi,
  type ChatFeedbackItem,
  type DashboardOverview,
  type DashboardRankings,
  type DashboardTrendItem,
  type KbDistributionItem
} from '@/api/dashboard'

const router = useRouter()
const selectedDays = ref(7)
const overviewLoading = ref(false)
const loadingAll = ref(false)
const isCompactTable = ref(window.innerWidth <= 1024)

const overview = reactive<DashboardOverview>({
  totalKbs: 0,
  totalDocs: 0,
  completedDocs: 0,
  totalChunks: 0,
  totalUsers: 0,
  totalCalls: 0,
  todayCalls: 0,
  successCalls: 0,
  cacheHitCalls: 0,
  cacheHitRate: 0,
  successRate: 0,
  totalTokens: 0,
  promptTokens: 0,
  completionTokens: 0,
  avgLatencyMs: 0,
  totalFeedback: 0,
  positiveFeedback: 0,
  negativeFeedback: 0,
  pendingFeedback: 0,
  satisfactionRate: 0
})

const trends = ref<DashboardTrendItem[]>([])
const kbDistribution = ref<KbDistributionItem[]>([])
const hasKbChunks = computed(() => kbDistribution.value.some((i) => i.chunkCount > 0))

const rankingsLoading = ref(false)
const rankings = ref<DashboardRankings>({
  topQuestions: [],
  topCitedDocs: []
})

const feedbackLoading = ref(false)
const feedbackList = ref<ChatFeedbackItem[]>([])
const feedbackRating = ref<number | ''>('')
const feedbackStatus = ref<number | ''>('')
const feedbackPageNum = ref(1)
const feedbackPageSize = ref(10)
const feedbackTotal = ref(0)
const feedbackDetailVisible = ref(false)
const activeFeedback = ref<ChatFeedbackItem | null>(null)

const callsChartRef = ref<HTMLElement>()
const kbChartRef = ref<HTMLElement>()
const tokenChartRef = ref<HTMLElement>()

let callsChart: echarts.ECharts | null = null
let kbChart: echarts.ECharts | null = null
let tokenChart: echarts.ECharts | null = null
let resizeObserver: ResizeObserver | null = null
let resizeRafId: number | null = null

function formatNumber(n: number): string {
  return (n || 0).toLocaleString('zh-CN')
}

function formatDate(iso?: string): string {
  if (!iso) return '—'
  return iso.replace('T', ' ').slice(0, 16)
}

function stripMarkdown(raw?: string): string {
  if (!raw) return '—'
  return raw
    .replace(/```[\s\S]*?```/g, ' ')
    .replace(/`([^`]+)`/g, '$1')
    .replace(/!\[[^\]]*\]\([^)]*\)/g, '')
    .replace(/\[([^\]]+)\]\([^)]*\)/g, '$1')
    .replace(/^#{1,6}\s+/gm, '')
    .replace(/(\*\*|__|\*|_|~~|>)/g, '')
    .replace(/\s+/g, ' ')
    .trim() || '—'
}

function openFeedbackDetail(row: ChatFeedbackItem) {
  activeFeedback.value = row
  feedbackDetailVisible.value = true
}

async function handleResolveFromDetail() {
  if (!activeFeedback.value) return
  const target = activeFeedback.value
  await handleResolve(target)
  feedbackDetailVisible.value = false
}

function renderCallsChart() {
  if (!callsChartRef.value) return
  if (!callsChart) {
    callsChart = echarts.init(callsChartRef.value)
  }
  const labels = trends.value.map((i) => i.label)
  const totalSeries = trends.value.map((i) => i.totalCalls)
  const cacheSeries = trends.value.map((i) => i.cacheHitCalls)

  callsChart.setOption({
    tooltip: {
      trigger: 'axis',
      backgroundColor: '#ffffff',
      borderColor: '#e2e8f0',
      textStyle: { color: '#0f172a', fontSize: 12 }
    },
    legend: {
      top: 0,
      left: 'center',
      itemGap: 20,
      itemWidth: 12,
      itemHeight: 8,
      textStyle: { color: '#475569', fontSize: 12 }
    },
    grid: { left: 42, right: 16, top: 40, bottom: 26 },
    xAxis: {
      type: 'category',
      boundaryGap: false,
      data: labels,
      axisLine: { lineStyle: { color: '#e2e8f0' } },
      axisLabel: { color: '#64748b', fontSize: 12 }
    },
    yAxis: {
      type: 'value',
      minInterval: 1,
      splitLine: { lineStyle: { color: '#f1f5f9' } },
      axisLabel: { color: '#64748b', fontSize: 12 }
    },
    series: [
      {
        name: '总问答次数',
        type: 'line',
        smooth: true,
        symbolSize: 6,
        itemStyle: { color: '#2563eb' },
        lineStyle: { width: 2.5, color: '#2563eb' },
        areaStyle: {
          color: new echarts.graphic.LinearGradient(0, 0, 0, 1, [
            { offset: 0, color: 'rgba(37, 99, 235, 0.22)' },
            { offset: 1, color: 'rgba(37, 99, 235, 0.01)' }
          ])
        },
        data: totalSeries
      },
      {
        name: '极速响应次数',
        type: 'line',
        smooth: true,
        symbolSize: 6,
        itemStyle: { color: '#10b981' },
        lineStyle: { width: 2, type: 'dashed', color: '#10b981' },
        data: cacheSeries
      }
    ]
  })
}

function renderKbChart() {
  if (!hasKbChunks.value || !kbChartRef.value) {
    if (kbChart) {
      kbChart.dispose()
      kbChart = null
    }
    return
  }
  if (!kbChart) {
    kbChart = echarts.init(kbChartRef.value)
  }
  const palette = ['#2563eb', '#10b981', '#8b5cf6', '#f59e0b', '#06b6d4', '#ec4899']
  const data = kbDistribution.value
    .filter((i) => i.chunkCount > 0)
    .map((i) => ({
      name: i.kbName,
      value: i.chunkCount,
      docCount: i.docCount
    }))

  kbChart.setOption({
    color: palette,
    tooltip: {
      trigger: 'item',
      backgroundColor: '#ffffff',
      borderColor: '#e2e8f0',
      textStyle: { color: '#0f172a', fontSize: 12 },
      formatter: (params: any) =>
        `${params.name}<br/>索引段落数：<b>${params.value}</b> (${params.percent}%)<br/>文档数：${params.data.docCount} 篇`
    },
    legend: {
      bottom: 0,
      type: 'plain',
      itemGap: 10,
      itemWidth: 10,
      itemHeight: 8,
      textStyle: { color: '#475569', fontSize: 11.5 }
    },
    series: [
      {
        name: '知识内容占比',
        type: 'pie',
        radius: ['38%', '58%'],
        center: ['50%', '35%'],
        avoidLabelOverlap: true,
        itemStyle: { borderRadius: 6, borderColor: '#fff', borderWidth: 2 },
        label: { show: false },
        emphasis: {
          label: { show: true, fontSize: 13, fontWeight: 'bold', color: '#0f172a' }
        },
        data
      }
    ]
  })
}

function renderTokenChart() {
  if (!tokenChartRef.value) return
  if (!tokenChart) {
    tokenChart = echarts.init(tokenChartRef.value)
  }
  const labels = trends.value.map((i) => i.label)
  const tokenSeries = trends.value.map((i) => i.totalTokens)
  const latencySeries = trends.value.map((i) => i.avgLatencyMs)

  tokenChart.setOption({
    tooltip: {
      trigger: 'axis',
      backgroundColor: '#ffffff',
      borderColor: '#e2e8f0',
      textStyle: { color: '#0f172a', fontSize: 12 }
    },
    legend: {
      top: 0,
      left: 'center',
      itemGap: 20,
      textStyle: { color: '#475569', fontSize: 12 }
    },
    grid: { left: 56, right: 56, top: 54, bottom: 26 },
    xAxis: {
      type: 'category',
      data: labels,
      axisLine: { lineStyle: { color: '#e2e8f0' } },
      axisLabel: { color: '#64748b', fontSize: 12 }
    },
    yAxis: [
      {
        type: 'value',
        name: 'Token',
        nameGap: 14,
        nameTextStyle: { color: '#64748b', fontSize: 11 },
        splitLine: { lineStyle: { color: '#f1f5f9' } },
        axisLabel: { color: '#64748b', fontSize: 12 }
      },
      {
        type: 'value',
        name: '耗时(ms)',
        nameGap: 14,
        nameTextStyle: { color: '#64748b', fontSize: 11 },
        splitLine: { show: false },
        axisLabel: { color: '#64748b', fontSize: 12 }
      }
    ],
    series: [
      {
        name: 'Token 消耗',
        type: 'bar',
        barMaxWidth: 28,
        itemStyle: { color: '#3b82f6', borderRadius: [4, 4, 0, 0] },
        data: tokenSeries
      },
      {
        name: '平均耗时 (ms)',
        type: 'line',
        yAxisIndex: 1,
        smooth: true,
        symbolSize: 6,
        itemStyle: { color: '#f59e0b' },
        lineStyle: { width: 2.2, color: '#f59e0b' },
        data: latencySeries
      }
    ]
  })
}

function resizeAllCharts() {
  callsChart?.resize()
  kbChart?.resize()
  tokenChart?.resize()
}

function scheduleResizeCharts() {
  isCompactTable.value = window.innerWidth <= 1024
  if (resizeRafId !== null) {
    cancelAnimationFrame(resizeRafId)
  }
  resizeRafId = requestAnimationFrame(() => {
    resizeRafId = null
    resizeAllCharts()
  })
}

async function loadOverview() {
  overviewLoading.value = true
  try {
    const res = await getDashboardOverviewApi()
    if (res.data) {
      Object.assign(overview, res.data)
    }
  } finally {
    overviewLoading.value = false
  }
}

async function loadTrends() {
  const res = await getDashboardTrendsApi(selectedDays.value)
  trends.value = res.data || []
  await nextTick()
  renderCallsChart()
  renderTokenChart()
}

async function loadKbDistribution() {
  const res = await getKbDistributionApi()
  kbDistribution.value = res.data || []
  await nextTick()
  renderKbChart()
}

async function loadRankings() {
  rankingsLoading.value = true
  try {
    const res = await getDashboardRankingsApi(10)
    if (res.data) {
      rankings.value = {
        topQuestions: res.data.topQuestions || [],
        topCitedDocs: res.data.topCitedDocs || []
      }
    }
  } finally {
    rankingsLoading.value = false
  }
}

async function loadFeedback() {
  feedbackLoading.value = true
  try {
    const res = await pageAdminFeedbackApi({
      pageNum: feedbackPageNum.value,
      pageSize: feedbackPageSize.value,
      rating: feedbackRating.value,
      status: feedbackStatus.value
    })
    feedbackList.value = res.data?.records || []
    feedbackTotal.value = res.data?.total || 0
  } finally {
    feedbackLoading.value = false
  }
}

function handleFeedbackFilter() {
  feedbackPageNum.value = 1
  loadFeedback()
}

async function handleResolve(row: ChatFeedbackItem) {
  try {
    const { value } = await ElMessageBox.prompt(
      '可填写处理说明（选填，将同步展示在员工「我的反馈进度」中）：',
      '标记反馈已处理',
      {
        inputPlaceholder: '例如：已修订《员工手册》差旅住宿条款并重新生效',
        confirmButtonText: '确认已处理',
        cancelButtonText: '取消',
        inputValidator: (val) => (!val || val.trim().length <= 500 ? true : '处理说明不能超过 500 字')
      }
    )
    const remark = value?.trim() || ''
    await resolveAdminFeedbackApi(row.id, remark)
    row.status = 1
    if (remark) {
      row.handleRemark = remark
    }
    ElMessage.success('已标记为已处理')
    await Promise.all([loadFeedback(), loadOverview()])
  } catch {
    // 取消操作
  }
}

function goToKnowledgeFromFeedback() {
  feedbackDetailVisible.value = false
  router.push('/admin/knowledge')
}

async function refreshAll() {
  loadingAll.value = true
  try {
    await Promise.all([
      loadOverview(),
      loadTrends(),
      loadKbDistribution(),
      loadRankings(),
      loadFeedback()
    ])
  } finally {
    loadingAll.value = false
  }
}

onMounted(async () => {
  await refreshAll()
  window.addEventListener('resize', scheduleResizeCharts)
  if (typeof ResizeObserver !== 'undefined') {
    resizeObserver = new ResizeObserver(() => scheduleResizeCharts())
    const pageEl = document.querySelector('.dashboard-page')
    if (pageEl) resizeObserver.observe(pageEl)
  }
})

onUnmounted(() => {
  window.removeEventListener('resize', scheduleResizeCharts)
  if (resizeRafId !== null) {
    cancelAnimationFrame(resizeRafId)
    resizeRafId = null
  }
  resizeObserver?.disconnect()
  callsChart?.dispose()
  kbChart?.dispose()
  tokenChart?.dispose()
})
</script>

<style scoped>
.dashboard-header {
  flex-wrap: wrap;
  gap: 12px;
}

.header-controls {
  display: flex;
  align-items: center;
  gap: 10px;
}

.kpi-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 14px;
  margin-bottom: 14px;
}

.kpi-card {
  padding: 18px 20px;
}

.kpi-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.kpi-label {
  font-size: 13px;
  color: var(--kp-text-secondary);
}

.kpi-icon {
  width: 30px;
  height: 30px;
  border-radius: 8px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 16px;
}

.kpi-icon.is-blue {
  background: #eff6ff;
  color: #2563eb;
}
.kpi-icon.is-green {
  background: #ecfdf5;
  color: #10b981;
}
.kpi-icon.is-purple {
  background: #f5f3ff;
  color: #7c3aed;
}
.kpi-icon.is-amber {
  background: #fffbeb;
  color: #d97706;
}

.kpi-value {
  margin: 10px 0 6px;
  font-size: 28px;
  font-weight: 700;
  color: var(--kp-text-primary);
  letter-spacing: -0.02em;
  line-height: 1.15;
}

.kpi-unit {
  font-size: 14px;
  font-weight: 500;
  color: var(--kp-text-secondary);
  margin-left: 3px;
}

.kpi-desc {
  font-size: 12px;
  color: var(--kp-text-muted);
}

.kpi-desc strong {
  color: var(--kp-text-secondary);
  font-weight: 600;
}

.asset-strip {
  display: flex;
  align-items: center;
  justify-content: space-around;
  padding: 12px 20px;
  margin-bottom: 14px;
  flex-wrap: wrap;
  gap: 10px;
}

.asset-item {
  display: flex;
  align-items: baseline;
  gap: 8px;
}

.asset-label {
  font-size: 12px;
  color: var(--kp-text-muted);
}

.asset-value {
  font-size: 15px;
  font-weight: 600;
  color: var(--kp-text-primary);
}

.asset-sub {
  font-size: 12px;
  font-weight: 400;
  color: var(--kp-text-muted);
}

.asset-divider {
  width: 1px;
  height: 18px;
  background: var(--kp-border);
}

.chart-grid-top {
  display: grid;
  grid-template-columns: minmax(0, 1.55fr) minmax(0, 1fr);
  gap: 14px;
  margin-bottom: 14px;
}

.chart-card {
  padding: 18px 20px;
}

.chart-card-full {
  margin-bottom: 14px;
}

.chart-header {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 10px;
  flex-wrap: wrap;
}

.chart-title {
  font-size: 15px;
  font-weight: 600;
  color: var(--kp-text-primary);
}

.chart-hint {
  font-size: 12px;
  color: var(--kp-text-muted);
}

.chart-box {
  width: 100%;
  height: 250px;
}

.chart-box-wide {
  height: 230px;
}

.chart-empty {
  height: 250px;
  padding: 0;
  display: flex;
  justify-content: center;
}

.ranking-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 14px;
  margin-bottom: 14px;
}

.ranking-card {
  padding: 18px 20px;
}

.ranking-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.ranking-row {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 8px 10px;
  border-radius: 8px;
  background: #f8fafc;
  border: 1px solid #f1f5f9;
  transition: background-color 0.15s ease;
}

.ranking-row:hover {
  background: #f1f5f9;
}

.rank-badge {
  width: 22px;
  height: 22px;
  border-radius: 6px;
  background: #e2e8f0;
  color: #475569;
  font-size: 12px;
  font-weight: 700;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.rank-badge.is-top-1 {
  background: #fef3c7;
  color: #b45309;
}

.rank-badge.is-top-2 {
  background: #e0e7ff;
  color: #3730a3;
}

.rank-badge.is-top-3 {
  background: #ffedd5;
  color: #c2410c;
}

.rank-doc-info {
  flex: 1;
  min-width: 0;
}

.rank-main {
  flex: 1;
  min-width: 0;
  font-size: 13px;
  color: var(--kp-text-primary);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.rank-sub {
  font-size: 11px;
  color: var(--kp-text-muted);
  margin-top: 2px;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.rank-count {
  flex-shrink: 0;
  font-size: 12px;
  font-weight: 600;
  color: #2563eb;
  background: #eff6ff;
  padding: 2px 8px;
  border-radius: 999px;
}

.rank-count.is-cite {
  color: #059669;
  background: #ecfdf5;
}

.ranking-empty {
  padding: 24px 0;
}

.table-scroll {
  width: 100%;
  overflow-x: auto;
}

.feedback-panel {
  padding: 18px 20px;
}

.feedback-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
  margin-bottom: 14px;
}

.feedback-sub {
  margin-left: 10px;
  font-size: 12px;
  color: var(--kp-text-muted);
}

.feedback-toolbar {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.comment-text {
  color: var(--kp-text-secondary);
}

.resolved-text {
  font-size: 12px;
  color: var(--kp-text-muted);
}

.fb-actions {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  white-space: nowrap;
}

:deep(.fb-action-col .cell) {
  overflow: visible;
  text-overflow: clip;
  white-space: nowrap;
}

.fb-detail {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.fb-detail-meta {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px;
  font-size: 13px;
  color: var(--kp-text-secondary);
}

.fb-detail-block {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.fb-detail-label {
  font-size: 12px;
  font-weight: 600;
  color: var(--kp-text-muted);
}

.fb-detail-box {
  padding: 10px 12px;
  border-radius: 8px;
  background: var(--kp-canvas);
  border: 1px solid var(--kp-border-light);
  font-size: 13px;
  line-height: 1.65;
  color: var(--kp-text-primary);
  white-space: pre-wrap;
  word-break: break-word;
}

.fb-detail-box.is-comment {
  background: #fffbeb;
  border-color: #fde68a;
}

.pagination-wrap {
  display: flex;
  justify-content: flex-end;
  margin-top: 14px;
}

@media (max-width: 1180px) {
  .kpi-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
  .chart-grid-top,
  .ranking-grid {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 680px) {
  .kpi-grid {
    grid-template-columns: 1fr;
  }
  .asset-divider {
    display: none;
  }
}
</style>
