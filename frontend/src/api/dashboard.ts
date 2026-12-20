import request, { type ApiResult } from '@/utils/request'

export interface DashboardOverview {
  totalKbs: number
  totalDocs: number
  completedDocs: number
  totalChunks: number
  totalUsers: number

  totalCalls: number
  todayCalls: number
  successCalls: number
  cacheHitCalls: number
  cacheHitRate: number
  successRate: number

  totalTokens: number
  promptTokens: number
  completionTokens: number
  avgLatencyMs: number

  totalFeedback: number
  positiveFeedback: number
  negativeFeedback: number
  pendingFeedback: number
  satisfactionRate: number
}

export interface DashboardTrendItem {
  date: string
  label: string
  totalCalls: number
  cacheHitCalls: number
  totalTokens: number
  avgLatencyMs: number
}

export interface KbDistributionItem {
  kbId: number
  kbName: string
  docCount: number
  chunkCount: number
}

export interface QuestionRankItem {
  question: string
  askCount: number
  lastAskedAt?: string
}

export interface DocRankItem {
  docId: number
  fileName: string
  kbId?: number
  kbName?: string
  citeCount: number
}

export interface DashboardRankings {
  topQuestions: QuestionRankItem[]
  topCitedDocs: DocRankItem[]
}

export interface ChatFeedbackItem {
  id: number
  messageId: number
  sessionId: number
  userId: number
  username: string
  question: string
  answerExcerpt: string
  rating: number
  comment: string | null
  status: number
  handleRemark?: string | null
  createdAt: string
}

export interface PageResult<T> {
  records: T[]
  total: number
  size: number
  current: number
}

export const getDashboardOverviewApi = () =>
  request.get<any, ApiResult<DashboardOverview>>('/admin/dashboard/overview')

export const getDashboardTrendsApi = (days = 7) =>
  request.get<any, ApiResult<DashboardTrendItem[]>>('/admin/dashboard/trends', {
    params: { days }
  })

export const getKbDistributionApi = () =>
  request.get<any, ApiResult<KbDistributionItem[]>>('/admin/dashboard/kb-distribution')

export const getDashboardRankingsApi = (limit = 10) =>
  request.get<any, ApiResult<DashboardRankings>>('/admin/dashboard/rankings', {
    params: { limit }
  })

export const pageAdminFeedbackApi = (params: {
  pageNum: number
  pageSize: number
  rating?: number | ''
  status?: number | ''
}) =>
  request.get<any, ApiResult<PageResult<ChatFeedbackItem>>>('/admin/feedback', {
    params: {
      pageNum: params.pageNum,
      pageSize: params.pageSize,
      ...(params.rating !== '' && params.rating !== undefined ? { rating: params.rating } : {}),
      ...(params.status !== '' && params.status !== undefined ? { status: params.status } : {})
    }
  })

export const resolveAdminFeedbackApi = (id: number, handleRemark?: string) =>
  request.put<any, ApiResult<null>>(`/admin/feedback/${id}/resolve`, {
    handleRemark: handleRemark || undefined
  })
