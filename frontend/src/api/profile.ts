import request, { type ApiResult } from '@/utils/request'
import type { PageResult, UserInfo } from '@/api/auth'

export interface UserStats {
  sessionCount: number
  questionCount: number
  favoriteCount: number
  feedbackCount: number
  resolvedFeedbackCount: number
}

export interface MyFeedbackItem {
  id: number
  messageId: number
  sessionId: number
  question: string
  answerExcerpt: string
  rating: number
  comment?: string
  status: number
  handleRemark?: string | null
  createdAt: string
}

export const getUserStatsApi = () =>
  request.get<any, ApiResult<UserStats>>('/user/stats')

export const updateProfileApi = (data: { nickname: string; jobTitle?: string; email?: string }) =>
  request.put<any, ApiResult<UserInfo>>('/user/profile', data)

export const changePasswordApi = (data: { oldPassword: string; newPassword: string }) =>
  request.put<any, ApiResult<null>>('/user/password', data)

export const listMyFeedbackApi = (params: { pageNum: number; pageSize: number }) =>
  request.get<any, ApiResult<PageResult<MyFeedbackItem>>>('/user/feedback', { params })
