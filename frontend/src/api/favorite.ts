import request, { type ApiResult } from '@/utils/request'

export interface ChatFavoriteItem {
  id: number
  sessionId: number
  messageId: number
  question: string
  answerPreview: string
  createdAt: string
}

export const addFavoriteApi = (messageId: number) =>
  request.post<any, ApiResult<ChatFavoriteItem>>(`/chat/messages/${messageId}/favorite`)

export const removeFavoriteApi = (messageId: number) =>
  request.delete<any, ApiResult<null>>(`/chat/messages/${messageId}/favorite`)

export const listFavoritesApi = (keyword?: string) =>
  request.get<any, ApiResult<ChatFavoriteItem[]>>('/chat/favorites', {
    params: keyword ? { keyword } : undefined
  })
