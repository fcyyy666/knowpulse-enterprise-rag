import request, { type ApiResult } from '@/utils/request'

export interface ChatSession {
  id: number
  kbId: number | null
  kbName: string
  title: string
  createdAt?: string
  updatedAt?: string
}

export interface CitationItem {
  index: number
  docId: number
  kbId: number
  fileName: string
  chunkId: number
  chunkIndex: number
  excerpt: string
  content: string
  score: number
  hitSource: 'HYBRID' | 'VECTOR' | 'KEYWORD'
}

export interface ChatMessageItem {
  id?: number
  localKey?: string
  sessionId?: number
  role: 'USER' | 'ASSISTANT'
  content: string
  citations?: CitationItem[]
  promptTokens?: number
  completionTokens?: number
  latencyMs?: number
  cacheHit?: number
  feedbackRating?: number | null
  feedbackComment?: string | null
  favorited?: boolean
  createdAt?: string
  streaming?: boolean
  error?: string
}

export interface StreamCallbacks {
  onSession?: (payload: { sessionId: number; title: string; kbId: number | null }) => void
  onCitations?: (citations: CitationItem[]) => void
  onDelta?: (content: string) => void
  onDone?: (payload: {
    messageId: number
    sessionId: number
    promptTokens: number
    completionTokens: number
    latencyMs: number
    cacheHit: boolean
  }) => void
  onError?: (message: string) => void
}

export const listSessionsApi = () =>
  request.get<any, ApiResult<ChatSession[]>>('/chat/sessions')

export const createSessionApi = (data: { kbId?: number | null; title?: string }) =>
  request.post<any, ApiResult<ChatSession>>('/chat/sessions', data)

export const updateSessionApi = (
  sessionId: number,
  data: { title?: string; kbId?: number | null; updateKb?: boolean }
) => request.put<any, ApiResult<ChatSession>>(`/chat/sessions/${sessionId}`, data)

export const deleteSessionApi = (sessionId: number) =>
  request.delete<any, ApiResult<null>>(`/chat/sessions/${sessionId}`)

export const listMessagesApi = (sessionId: number) =>
  request.get<any, ApiResult<ChatMessageItem[]>>(`/chat/sessions/${sessionId}/messages`)

export const submitFeedbackApi = (
  messageId: number,
  data: { rating: 1 | -1; comment?: string }
) => request.post<any, ApiResult<null>>(`/chat/messages/${messageId}/feedback`, data)

export async function streamChatApi(
  payload: { sessionId?: number | null; kbId?: number | null; question: string },
  callbacks: StreamCallbacks,
  signal?: AbortSignal
): Promise<void> {
  const token = localStorage.getItem('kp_token')
  const response = await fetch('/api/chat/stream', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      Accept: 'text/event-stream',
      ...(token ? { Authorization: `Bearer ${token}` } : {})
    },
    body: JSON.stringify(payload),
    signal
  })

  if (!response.ok) {
    let errText = `请求失败（HTTP ${response.status}）`
    try {
      const json = await response.json()
      if (json?.message) errText = json.message
    } catch {
      // ignore non-json error body
    }
    throw new Error(errText)
  }

  if (!response.body) {
    throw new Error('浏览器不支持流式响应读取')
  }

  const reader = response.body.getReader()
  const decoder = new TextDecoder('utf-8')
  let buffer = ''

  const processEventBlock = (rawBlock: string) => {
    const lines = rawBlock.split(/\r?\n/)
    let eventName = 'message'
    const dataLines: string[] = []
    for (const line of lines) {
      if (!line || line.startsWith(':')) continue
      if (line.startsWith('event:')) {
        eventName = line.slice(6).trim()
      } else if (line.startsWith('data:')) {
        dataLines.push(line.slice(5).trimStart())
      }
    }
    if (dataLines.length === 0) return
    const rawData = dataLines.join('\n')
    let parsed: any
    try {
      parsed = JSON.parse(rawData)
    } catch {
      parsed = rawData
    }

    switch (eventName) {
      case 'session':
        callbacks.onSession?.(parsed)
        break
      case 'citations':
        callbacks.onCitations?.(Array.isArray(parsed) ? parsed : [])
        break
      case 'delta':
        callbacks.onDelta?.(typeof parsed === 'object' ? parsed?.content || '' : String(parsed))
        break
      case 'done':
        callbacks.onDone?.(parsed)
        break
      case 'error':
        callbacks.onError?.(typeof parsed === 'object' ? parsed?.message || '生成失败' : String(parsed))
        break
    }
  }

  while (true) {
    const { done, value } = await reader.read()
    if (done) break
    buffer += decoder.decode(value, { stream: true })

    let sepMatch = buffer.match(/\r?\n\r?\n/)
    while (sepMatch && sepMatch.index !== undefined) {
      const block = buffer.slice(0, sepMatch.index)
      buffer = buffer.slice(sepMatch.index + sepMatch[0].length)
      if (block.trim()) {
        processEventBlock(block)
      }
      sepMatch = buffer.match(/\r?\n\r?\n/)
    }
  }

  if (buffer.trim()) {
    processEventBlock(buffer)
  }
}
