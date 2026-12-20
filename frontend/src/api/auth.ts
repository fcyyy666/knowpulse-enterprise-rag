import request, { type ApiResult } from '@/utils/request'

export interface UserInfo {
  id: number
  employeeNo?: string
  username: string
  nickname: string
  jobTitle?: string
  email?: string
  role: 'ADMIN' | 'USER'
  department?: string
  status: number
  createdAt?: string
}

export interface AuthResponse {
  token: string
  user: UserInfo
}

export interface CaptchaResponse {
  captchaKey: string
  imageBase64: string
  expireSeconds: number
}

export interface PageResult<T> {
  records: T[]
  total: number
  size: number
  current: number
}

export const getCaptchaApi = () =>
  request.get<any, ApiResult<CaptchaResponse>>('/auth/captcha')

export const getDepartmentsApi = () =>
  request.get<any, ApiResult<string[]>>('/auth/departments')

export const loginApi = (data: {
  username: string
  password: string
  captchaKey?: string
  captchaCode?: string
}) => request.post<any, ApiResult<AuthResponse>>('/auth/login', data)

export const registerApi = (data: {
  username: string
  password: string
  nickname: string
  jobTitle?: string
  department?: string
  email?: string
  adminInviteCode?: string
  captchaKey?: string
  captchaCode?: string
}) => request.post<any, ApiResult<AuthResponse>>('/auth/register', data)

export const logoutApi = (token?: string) =>
  request.post<any, ApiResult<null>>(
    '/auth/logout',
    null,
    token ? { headers: { Authorization: `Bearer ${token}` } } : undefined
  )

export const getMeApi = () =>
  request.get<any, ApiResult<UserInfo>>('/auth/me')

export const listUsersApi = (params: {
  pageNum: number
  pageSize: number
  keyword?: string
  department?: string
}) => request.get<any, ApiResult<PageResult<UserInfo>>>('/admin/users', { params })

export const updateUserStatusApi = (id: number, status: number) =>
  request.put<any, ApiResult<null>>(`/admin/users/${id}/status`, { status })

export const updateUserDepartmentApi = (id: number, department: string) =>
  request.put<any, ApiResult<null>>(`/admin/users/${id}/department`, { department })

export const updateUserRoleApi = (id: number, role: 'ADMIN' | 'USER', department?: string) =>
  request.put<any, ApiResult<null>>(`/admin/users/${id}/role`, { role, department })

export const updateUserJobTitleApi = (id: number, jobTitle: string) =>
  request.put<any, ApiResult<null>>(`/admin/users/${id}/job-title`, { jobTitle })

export const createUserApi = (data: {
  username: string
  password: string
  nickname: string
  department?: string
  jobTitle?: string
  email?: string
  role?: 'ADMIN' | 'USER'
}) => request.post<any, ApiResult<UserInfo>>('/admin/users', data)

export const resetUserPasswordApi = (id: number, newPassword: string) =>
  request.put<any, ApiResult<null>>(`/admin/users/${id}/reset-password`, { newPassword })
