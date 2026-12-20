import request, { type ApiResult } from '@/utils/request'

export interface UserInfo {
  id: number
  username: string
  nickname: string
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
  department?: string
  email?: string
  captchaKey?: string
  captchaCode?: string
}) => request.post<any, ApiResult<AuthResponse>>('/auth/register', data)

export const logoutApi = () =>
  request.post<any, ApiResult<null>>('/auth/logout')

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
