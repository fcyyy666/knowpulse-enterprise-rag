import axios from 'axios'
import request, { type ApiResult } from '@/utils/request'
import type { PageResult } from '@/api/auth'

export type KbVisibility = 'PUBLIC' | 'DEPARTMENT' | 'ADMIN_ONLY'

export interface KbBase {
  id: number
  name: string
  description: string
  icon: string
  visibility?: KbVisibility
  allowedDepartments?: string[]
  docCount: number
  chunkCount: number
  createdAt?: string
  updatedAt?: string
}

export interface KbDocument {
  id: number
  kbId: number
  kbName?: string
  fileName: string
  fileType: string
  fileSize: number
  parseStatus: 'PENDING' | 'PROCESSING' | 'COMPLETED' | 'FAILED'
  chunkCount: number
  errorMsg?: string
  createdAt?: string
  updatedAt?: string
}

export interface KbDocChunk {
  id: number
  docId: number
  chunkIndex: number
  content: string
  charCount: number
  vectorId: string
  createdAt?: string
}

export interface KbDocumentContent {
  id: number
  kbId: number
  kbName: string
  fileName: string
  fileType: string
  fileSize: number
  chunkCount: number
  createdAt?: string
  fullContent: string
  chunks: KbDocChunk[]
}

export const listKbApi = () =>
  request.get<any, ApiResult<KbBase[]>>('/kb')

export const createKbApi = (data: {
  name: string
  description?: string
  icon?: string
  visibility?: KbVisibility
  allowedDepartments?: string[]
}) => request.post<any, ApiResult<KbBase>>('/kb', data)

export const updateKbApi = (
  id: number,
  data: {
    name: string
    description?: string
    icon?: string
    visibility?: KbVisibility
    allowedDepartments?: string[]
  }
) => request.put<any, ApiResult<KbBase>>(`/kb/${id}`, data)

export const deleteKbApi = (id: number) =>
  request.delete<any, ApiResult<null>>(`/kb/${id}`)

export const pageDocsApi = (
  kbId: number,
  params: { pageNum: number; pageSize: number; keyword?: string; parseStatus?: string }
) => request.get<any, ApiResult<PageResult<KbDocument>>>(`/kb/${kbId}/documents`, { params })

export const searchDocsAcrossKbsApi = (params: {
  keyword?: string
  pageNum?: number
  pageSize?: number
}) => request.get<any, ApiResult<PageResult<KbDocument>>>('/kb/documents/search', { params })

export const uploadDocApi = (kbId: number, file: File) => {
  const formData = new FormData()
  formData.append('file', file)
  return request.post<any, ApiResult<KbDocument>>(`/kb/${kbId}/documents/upload`, formData, {
    timeout: 60000
  })
}

export const reparseDocApi = (docId: number) =>
  request.post<any, ApiResult<null>>(`/kb/documents/${docId}/reparse`)

export const deleteDocApi = (docId: number) =>
  request.delete<any, ApiResult<null>>(`/kb/documents/${docId}`)

export const listChunksApi = (docId: number, keyword?: string) =>
  request.get<any, ApiResult<KbDocChunk[]>>(`/kb/documents/${docId}/chunks`, {
    params: keyword ? { keyword } : undefined
  })

export const getDocContentApi = (docId: number) =>
  request.get<any, ApiResult<KbDocumentContent>>(`/kb/documents/${docId}/content`)

export async function downloadDocApi(docId: number, fileName: string) {
  const token = localStorage.getItem('kp_token')
  const res = await axios.get(`/api/kb/documents/${docId}/download`, {
    responseType: 'blob',
    headers: token ? { Authorization: `Bearer ${token}` } : undefined
  })
  const url = window.URL.createObjectURL(new Blob([res.data]))
  const link = document.createElement('a')
  link.href = url
  link.setAttribute('download', fileName)
  document.body.appendChild(link)
  link.click()
  link.remove()
  window.URL.revokeObjectURL(url)
}
