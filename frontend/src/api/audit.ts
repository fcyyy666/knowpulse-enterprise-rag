import request, { type ApiResult } from '@/utils/request'
import type { PageResult } from '@/api/auth'

export interface AuditLogItem {
  id: number
  userId?: number
  username?: string
  module: string
  action: string
  targetType?: string
  targetId?: string
  detail?: string
  ip?: string
  success: number
  createdAt: string
}

export const listAuditLogsApi = (params: {
  pageNum: number
  pageSize: number
  module?: string
  success?: number
  keyword?: string
}) => request.get<any, ApiResult<PageResult<AuditLogItem>>>('/admin/audit', { params })
