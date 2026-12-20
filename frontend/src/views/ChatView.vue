<template>
  <div class="chat-workspace">
    <!-- 窄屏展开会话抽屉时的遮罩 -->
    <div
      v-if="isNarrowScreen && !sessionPanelCollapsed"
      class="session-backdrop"
      @click="sessionPanelCollapsed = true"
    />

    <!-- 左侧历史会话栏 -->
    <aside
      class="session-panel"
      :class="{
        'is-collapsed': sessionPanelCollapsed,
        'is-drawer': isNarrowScreen
      }"
    >
      <div class="session-panel-top">
        <el-button type="primary" class="new-chat-btn" icon="Plus" @click="startNewChat">
          新建对话
        </el-button>
        <button
          v-if="isNarrowScreen"
          type="button"
          class="drawer-close-btn"
          aria-label="关闭历史会话"
          @click="sessionPanelCollapsed = true"
        >
          <el-icon><Close /></el-icon>
        </button>
      </div>
      <div class="session-label">
        <span>历史会话</span>
        <span class="session-count">{{ filteredSessions.length }}</span>
      </div>
      <div class="session-search-wrap">
        <el-input
          v-model="sessionKeyword"
          placeholder="搜索历史对话..."
          prefix-icon="Search"
          size="small"
          clearable
        />
      </div>
      <div class="session-list" v-loading="sessionsLoading">
        <div v-if="!sessionsLoading && filteredSessions.length === 0" class="session-empty">
          {{ sessionKeyword.trim() ? '未找到匹配的历史会话' : '暂无历史会话，提问后自动保存' }}
        </div>
        <div
          v-for="item in filteredSessions"
          :key="item.id"
          class="session-item"
          :class="{ 'is-active': activeSessionId === item.id }"
          @click="selectSession(item)"
        >
          <el-icon class="session-icon"><ChatLineRound /></el-icon>
          <div class="session-meta">
            <div class="session-title" :title="item.title">{{ item.title }}</div>
            <div class="session-sub">
              <span class="session-kb-tag">{{ item.kbName }}</span>
              <span class="session-time">{{ formatTime(item.updatedAt) }}</span>
            </div>
          </div>
          <div class="session-actions" @click.stop>
            <el-tooltip content="重命名" placement="top">
              <button class="sess-act-btn" @click="renameSession(item)" aria-label="重命名会话">
                <el-icon><EditPen /></el-icon>
              </button>
            </el-tooltip>
            <el-tooltip content="删除" placement="top">
              <button class="sess-act-btn is-danger" @click="removeSession(item)" aria-label="删除会话">
                <el-icon><Delete /></el-icon>
              </button>
            </el-tooltip>
          </div>
        </div>
      </div>
    </aside>

    <!-- 右侧对话画布 -->
    <section class="chat-canvas">
      <div class="chat-toolbar">
        <div class="toolbar-left">
          <el-tooltip :content="sessionPanelCollapsed ? '展开历史会话' : '收起历史会话'" placement="bottom">
            <button
              type="button"
              class="session-toggle-btn"
              @click="toggleSessionPanel"
              :aria-label="sessionPanelCollapsed ? '展开历史会话' : '收起历史会话'"
            >
              <el-icon><Operation /></el-icon>
            </button>
          </el-tooltip>
          <div class="kb-selector">
            <span class="selector-label">检索范围</span>
            <el-select
              v-model="selectedKb"
              size="small"
              class="kb-select-input"
              :disabled="isStreaming"
              @change="handleKbChange"
            >
              <el-option label="全部知识库（全局检索）" value="all" />
              <el-option
                v-for="kb in kbList"
                :key="kb.id"
                :label="`${kb.name} (${kb.docCount}篇)`"
                :value="String(kb.id)"
              />
            </el-select>
          </div>
        </div>
        <div class="toolbar-tags">
          <el-tag type="success" effect="plain" size="small" class="tag-secondary">
            企业知识精准匹配
          </el-tag>
          <el-tag type="primary" effect="plain" size="small">
            AI 实时流式回答
          </el-tag>
        </div>
      </div>

      <!-- 消息列表区 -->
      <div ref="messagesWrapRef" class="chat-messages" :class="{ 'is-empty': messages.length === 0 }">
        <div v-if="messagesLoading" class="loading-center">
          <el-icon class="is-loading" :size="24"><Loading /></el-icon>
          <span>正在加载历史对话...</span>
        </div>

        <div v-else-if="messages.length === 0" class="welcome-card">
          <div class="welcome-badge">KnowPulse 企业知识助手</div>
          <h2>你好，{{ userStore.userInfo?.nickname || '同事' }}，有什么可以帮您？</h2>
          <p>
            已为您接入当前部门授权的企业知识库，支持制度查询、业务规范检索与多轮对话，每条回答均附带原文引用溯源与一键下载。
          </p>

          <div class="prompt-header">
            <span class="prompt-header-title">猜你想问（已按{{ promptContextLabel }}智能匹配）</span>
            <button type="button" class="prompt-refresh-btn" @click="rotatePrompts">
              <el-icon><Refresh /></el-icon>
              <span>换一批</span>
            </button>
          </div>
          <div class="prompt-grid">
            <button
              v-for="q in quickPrompts"
              :key="q"
              class="prompt-chip"
              @click="sendQuickPrompt(q)"
            >
              <span>{{ q }}</span>
              <el-icon><ArrowRight /></el-icon>
            </button>
          </div>
        </div>

        <div v-else class="message-list">
          <div
            v-for="msg in messages"
            :key="msg.localKey || msg.id"
            class="msg-row"
            :class="msg.role === 'USER' ? 'is-user' : 'is-assistant'"
          >
            <div v-if="msg.role === 'ASSISTANT'" class="msg-avatar is-ai">
              <svg viewBox="0 0 24 24" width="16" height="16" fill="none">
                <path d="M12 2L20 6.5V17.5L12 22L4 17.5V6.5L12 2Z" stroke="currentColor" stroke-width="2" />
                <path d="M12 7V17M8 9.5L12 12L16 9.5" stroke="currentColor" stroke-width="2" stroke-linecap="round" />
              </svg>
            </div>

            <div class="msg-bubble-wrap">
              <!-- 用户消息 -->
              <div v-if="msg.role === 'USER'" class="user-bubble">
                {{ msg.content }}
              </div>

              <!-- 助手消息卡片 -->
              <div v-else class="assistant-card kp-card">
                <div v-if="msg.streaming && !msg.content && !msg.error" class="thinking-bar">
                  <el-icon class="is-loading"><Loading /></el-icon>
                  <span>正在混合检索知识库并生成回答...</span>
                </div>

                <div
                  v-if="msg.content"
                  class="markdown-body"
                  v-html="renderMarkdown(msg.content)"
                />
                <span v-if="msg.streaming && msg.content" class="typing-cursor" />

                <div v-if="msg.error" class="msg-error-box">
                  <el-icon><WarningFilled /></el-icon>
                  <span>{{ msg.error }}</span>
                </div>

                <!-- 引用来源溯源（默认折叠，醒目下拉展开条） -->
                <div v-if="msg.citations && msg.citations.length > 0" class="citations-section">
                  <button
                    type="button"
                    class="citations-toggle-bar"
                    :class="{ 'is-open': isCitationPanelExpanded(msg) }"
                    @click="toggleCitationPanel(msg)"
                  >
                    <div class="citations-toggle-left">
                      <el-icon class="cit-bar-icon"><Document /></el-icon>
                      <span class="cit-bar-title">
                        参考来源 · 共 {{ msg.citations.length }} 处原文依据
                      </span>
                      <div class="cit-doc-chips">
                        <span
                          v-for="docName in getUniqueCitationFiles(msg.citations).slice(0, 2)"
                          :key="docName"
                          class="cit-doc-chip"
                          :title="docName"
                        >
                          {{ docName }}
                        </span>
                        <span
                          v-if="getUniqueCitationFiles(msg.citations).length > 2"
                          class="cit-doc-more"
                        >
                          +{{ getUniqueCitationFiles(msg.citations).length - 2 }}
                        </span>
                      </div>
                    </div>
                    <div class="citations-toggle-right">
                      <span>{{ isCitationPanelExpanded(msg) ? '收起' : '展开查看' }}</span>
                      <el-icon class="cit-arrow-icon" :class="{ 'is-open': isCitationPanelExpanded(msg) }">
                        <ArrowDown />
                      </el-icon>
                    </div>
                  </button>

                  <div v-show="isCitationPanelExpanded(msg)" class="citations-grid">
                    <div
                      v-for="cit in msg.citations"
                      :key="`${msg.localKey || msg.id}-${cit.chunkId}`"
                      class="citation-card"
                    >
                      <div class="citation-top">
                        <div class="citation-title-row">
                          <span class="cit-index">[{{ cit.index }}]</span>
                          <span class="cit-file" :title="cit.fileName">{{ cit.fileName }}</span>
                          <span class="cit-chunk">第 {{ cit.chunkIndex + 1 }} 段</span>
                        </div>
                        <div class="citation-badges">
                          <el-tag
                            size="small"
                            effect="plain"
                            :type="hitSourceTagType(cit.hitSource)"
                          >
                            {{ hitSourceLabel(cit.hitSource) }}
                          </el-tag>
                          <el-button
                            link
                            type="primary"
                            size="small"
                            icon="Reading"
                            @click="openDocReader(cit)"
                          >
                            在线阅读
                          </el-button>
                          <el-button
                            link
                            type="primary"
                            size="small"
                            icon="Download"
                            @click="handleDownload(cit)"
                          >
                            下载原文
                          </el-button>
                        </div>
                      </div>
                      <div class="citation-excerpt">
                        {{ isCitationExpanded(msg, cit.chunkId) ? cit.content : cit.excerpt }}
                      </div>
                      <div class="citation-footer">
                        <button
                          class="expand-btn"
                          @click="toggleCitationExpand(msg, cit.chunkId)"
                        >
                          {{ isCitationExpanded(msg, cit.chunkId) ? '收起段落' : '展开原文段落' }}
                        </button>
                      </div>
                    </div>
                  </div>
                </div>

                <!-- 消息底部操作栏 -->
                <div v-if="!msg.streaming && msg.id" class="msg-footer">
                  <div class="msg-actions">
                    <el-button link size="small" icon="CopyDocument" @click="copyText(msg.content)">
                      复制
                    </el-button>
                    <el-button
                      link
                      size="small"
                      :type="msg.favorited ? 'warning' : 'info'"
                      :icon="msg.favorited ? 'StarFilled' : 'Star'"
                      @click="handleToggleFavorite(msg)"
                    >
                      {{ msg.favorited ? '已收藏' : '收藏' }}
                    </el-button>
                    <el-button
                      link
                      size="small"
                      :type="msg.feedbackRating === 1 ? 'success' : 'info'"
                      icon="CircleCheck"
                      @click="handleUpvote(msg)"
                    >
                      {{ msg.feedbackRating === 1 ? '已点赞' : '有帮助' }}
                    </el-button>
                    <el-button
                      link
                      size="small"
                      :type="msg.feedbackRating === -1 ? 'danger' : 'info'"
                      icon="CircleClose"
                      @click="openDownvoteDialog(msg)"
                    >
                      {{ msg.feedbackRating === -1 ? '已点踩' : '需改进' }}
                    </el-button>
                  </div>
                  <div class="msg-metrics">
                    <span v-if="msg.cacheHit === 1" class="cache-hit-badge">
                      高频问题极速响应
                    </span>
                    <span v-if="msg.latencyMs">耗时 {{ (msg.latencyMs / 1000).toFixed(2) }}s</span>
                    <span v-if="userStore.isAdmin && msg.cacheHit !== 1 && (msg.promptTokens || msg.completionTokens)">
                      Token 消耗 {{ (msg.promptTokens || 0) + (msg.completionTokens || 0) }}
                    </span>
                  </div>
                </div>
              </div>
            </div>

            <UserAvatar
              v-if="msg.role === 'USER'"
              :avatar-id="userStore.avatarId"
              :size="32"
              class="msg-user-avatar"
            />
          </div>
        </div>
      </div>

      <!-- 底部输入区 -->
      <div class="chat-composer-wrap">
        <div class="chat-composer kp-card">
          <el-input
            v-model="draftQuestion"
            type="textarea"
            :rows="2"
            resize="none"
            :placeholder="composerPlaceholder"
            @keydown.enter.exact.prevent="handleSend"
          />
          <div class="composer-footer">
            <span class="composer-hint">
              回答严格基于企业知识库片段生成，未检索到相关内容时会如实提示
            </span>
            <el-button
              v-if="isStreaming"
              type="danger"
              icon="VideoPause"
              @click="stopStreaming"
            >
              停止生成
            </el-button>
            <el-button
              v-else
              type="primary"
              icon="Promotion"
              :disabled="!draftQuestion.trim()"
              @click="handleSend"
            >
              发送提问
            </el-button>
          </div>
        </div>
      </div>
    </section>

    <!-- 点踩反馈弹窗 -->
    <el-dialog v-model="feedbackDialogVisible" title="提交改进反馈" width="440px">
      <div class="fb-quick-reasons">
        <el-check-tag
          v-for="reason in quickReasons"
          :key="reason"
          :checked="selectedReason === reason"
          @change="(checked: boolean) => (selectedReason = checked ? reason : '')"
        >
          {{ reason }}
        </el-check-tag>
      </div>
      <el-input
        v-model="feedbackComment"
        type="textarea"
        :rows="3"
        maxlength="500"
        show-word-limit
        placeholder="可补充说明具体问题，帮助管理员优化知识库文档..."
      />
      <template #footer>
        <el-button @click="feedbackDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="feedbackSubmitting" @click="confirmDownvote">
          提交反馈
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onMounted, onUnmounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import MarkdownIt from 'markdown-it'
import { downloadDocApi, listKbApi, type KbBase } from '@/api/kb'
import { addFavoriteApi, removeFavoriteApi } from '@/api/favorite'
import {
  deleteSessionApi,
  listMessagesApi,
  listSessionsApi,
  streamChatApi,
  submitFeedbackApi,
  updateSessionApi,
  type ChatMessageItem,
  type ChatSession,
  type CitationItem
} from '@/api/chat'
import { useUserStore } from '@/stores/user'
import UserAvatar from '@/components/UserAvatar.vue'

const md = new MarkdownIt({
  html: false,
  linkify: true,
  breaks: true
})

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
const selectedKb = ref('all')
const kbList = ref<KbBase[]>([])
const sessions = ref<ChatSession[]>([])
const sessionKeyword = ref('')
const filteredSessions = computed(() => {
  const kw = sessionKeyword.value.trim().toLowerCase()
  if (!kw) return sessions.value
  return sessions.value.filter(
    (s) =>
      (s.title || '').toLowerCase().includes(kw) ||
      (s.kbName || '').toLowerCase().includes(kw)
  )
})
const sessionsLoading = ref(false)
const activeSessionId = ref<number | null>(null)
const messages = ref<ChatMessageItem[]>([])
const messagesLoading = ref(false)
const draftQuestion = ref('')
const isStreaming = ref(false)
const messagesWrapRef = ref<HTMLElement | null>(null)

const expandedCitations = reactive<Record<string, boolean>>({})
const expandedCitationPanels = reactive<Record<string, boolean>>({})
const isNarrowScreen = ref(false)
const sessionPanelCollapsed = ref(false)
let abortController: AbortController | null = null
let localSeq = 0

function updateViewportState() {
  const w = window.innerWidth
  isNarrowScreen.value = w <= 960
  if (w <= 960) {
    sessionPanelCollapsed.value = true
  } else if (w > 1180) {
    sessionPanelCollapsed.value = false
  }
}

function toggleSessionPanel() {
  sessionPanelCollapsed.value = !sessionPanelCollapsed.value
}

// 反馈弹窗状态
const feedbackDialogVisible = ref(false)
const feedbackTargetMsg = ref<ChatMessageItem | null>(null)
const selectedReason = ref('')
const feedbackComment = ref('')
const feedbackSubmitting = ref(false)

const quickReasons = ['答非所问', '引用出处不准确', '内容不够完整', '存在信息过时']

const promptOffset = ref(0)

const DEPT_PROMPT_POOLS: Record<string, string[]> = {
  人事部: [
    '内部推荐伯乐奖 P5/P6/P7 分别奖励多少元？什么时候发放？',
    '简历初筛与面试官反馈的时效红线分别是多少小时？',
    '试用期 30/90/150 天评估重点和转正条件是什么？',
    '年度绩效 S/A/B+/B/C 分布比例和年终奖系数是多少？',
    '员工晋升评审每年有哪两个窗口？需要满足什么司龄和绩效条件？',
    '入职第一年有多少天年假？员工病假需要提供什么证明？'
  ],
  行政部: [
    '新员工研发和职能岗办公电脑怎么选配？满几年可以个人回购？',
    '会议室预订后超时多久未签到会自动释放？',
    '公司公章、合同章与财务章的审批流程和外带规定是什么？',
    '差旅一线城市与非一线城市住宿报销上限分别是多少？',
    '每月允许补卡几次？忘打卡后如何申请补卡？',
    '入职第一年有多少天年假？请假不同天数分别由谁审批？'
  ],
  财务部: [
    '电子发票查重规则和超期跨期票据退回时限分别是多少？',
    '业务招待费人均上限是多少元？需要走什么事前审批？',
    '财务报销每月固定哪两天打款？遇节假日怎么处理？',
    '供应商采购金额在 1万、1-5万、5万以上分别怎么比价或招标？',
    '采购合同预付款比例上限是多少？能否打款给个人账户？',
    '公司开票抬头、税号和差旅住宿报销上限是多少？'
  ],
  研发部: [
    'Git 分支怎么命名？每周五几点封网禁止非紧急上线？',
    '线上发布出现异常时快速回滚 SLA 是多少分钟？',
    '生产 MySQL 慢查询告警阈值是多少？SQL 编写有哪些红线？',
    '微服务内部调用怎么做 AK/SK 鉴权防重放？超时怎么设？',
    '生产堡垒机 SSH 端口和核心密钥强制轮换周期分别是多少？',
    '线上服务出现 FullGC 频繁或 502 Bad Gateway 怎么排查？'
  ],
  系统管理: [
    '企业知识库四级数据安全分类和严禁入库的敏感数据有哪些？',
    '系统操作审计日志在数据库至少保留多少天？',
    'MySQL 每日定时备份时间和 Redis 向量索引重建 SOP 是什么？',
    'P0 级故障响应 SLA 是多少分钟？DeepSeek 超时如何降级？',
    '内部推荐伯乐奖与供应商采购招标分级标准是什么？',
    'Git 周五封网红线和生产灰度发布观察期分别是多久？'
  ]
}

const activePromptPool = computed(() => {
  if (selectedKb.value !== 'all') {
    const kb = kbList.value.find((k) => String(k.id) === selectedKb.value)
    const kbName = kb?.name || ''
    if (kbName.includes('安全') || kbName.includes('架构')) {
      return [
        '生产堡垒机 SSH 端口是多少？核心密钥强制轮换周期是多久？',
        '微服务内部调用怎么做 AK/SK 鉴权防重放？',
        '生产数据库慢 SQL 告警阈值是多少？有哪些开发红线？',
        '生产灰度发布放量节奏和每批观察期分别是多少？'
      ]
    }
    if (kbName.includes('研发') || kbName.includes('运维')) {
      return [
        'Git 分支怎么命名？周五几点封网？回滚 SLA 是多少分钟？',
        '线上服务出现 FullGC 频繁告警怎么排查？',
        '网关出现 502 Bad Gateway 怎么排查？',
        '生产代码日志打印规范和 REST 返回体结构是什么？'
      ]
    }
    if (kbName.includes('人事') || kbName.includes('薪酬')) {
      return DEPT_PROMPT_POOLS['人事部']
    }
    if (kbName.includes('财务') || kbName.includes('税务')) {
      return DEPT_PROMPT_POOLS['财务部']
    }
    if (kbName.includes('合规') || kbName.includes('审计')) {
      return [
        '企业知识库四级数据安全分类与严禁入库的敏感数据有哪些？',
        '系统操作审计日志至少保留多少天？如何防范 Prompt 注入？',
        'MySQL 每日几点自动全量备份？Redis 向量索引如何重建？',
        'P0 级故障响应 SLA 是多少分钟？大模型超时如何优雅降级？'
      ]
    }
    if (kbName.includes('员工手册') || kbName.includes('行政')) {
      return DEPT_PROMPT_POOLS['行政部']
    }
  }
  const dept = userStore.userInfo?.department || '行政部'
  return DEPT_PROMPT_POOLS[dept] || DEPT_PROMPT_POOLS['行政部']
})

const promptContextLabel = computed(() => {
  if (selectedKb.value !== 'all') {
    const kb = kbList.value.find((k) => String(k.id) === selectedKb.value)
    if (kb) return `「${kb.name}」`
  }
  const dept = userStore.userInfo?.department
  return dept ? `「${dept}」` : '当前权限'
})

const quickPrompts = computed(() => {
  const pool = activePromptPool.value
  if (pool.length <= 4) return pool
  const start = promptOffset.value % pool.length
  const picked: string[] = []
  for (let i = 0; i < 4; i++) {
    picked.push(pool[(start + i) % pool.length])
  }
  return picked
})

function rotatePrompts() {
  promptOffset.value += 2
}

const composerPlaceholder = computed(() => {
  const dept = userStore.userInfo?.department || ''
  if (dept === '研发部') {
    return '输入您的问题，例如：生产环境 SSH 端口是多少？或线上 FullGC 如何排查？按 Enter 发送，Shift+Enter 换行'
  }
  if (dept === '人事部') {
    return '输入您的问题，例如：入职第一年有多少天年假？如何发起请假？按 Enter 发送，Shift+Enter 换行'
  }
  if (dept === '财务部') {
    return '输入您的问题，例如：差旅一线城市住宿报销上限是多少？采购多少金额需要招标？按 Enter 发送，Shift+Enter 换行'
  }
  return '输入您的问题，例如：差旅一线城市住宿报销上限是多少？或员工请假流程是什么？按 Enter 发送，Shift+Enter 换行'
})

async function applyRouteQuery() {
  const kbIdParam = route.query.kbId
  const sessionIdParam = route.query.sessionId
  if (sessionIdParam) {
    const sid = Number(sessionIdParam)
    const target = sessions.value.find((s) => s.id === sid)
    if (target) {
      await selectSession(target)
    }
    router.replace({ path: '/chat' })
    return
  }
  if (kbIdParam) {
    const targetKbId = String(kbIdParam)
    if (kbList.value.some((k) => String(k.id) === targetKbId)) {
      startNewChat()
      selectedKb.value = targetKbId
    }
    router.replace({ path: '/chat' })
  }
}

onMounted(async () => {
  updateViewportState()
  window.addEventListener('resize', updateViewportState)
  await Promise.all([loadKbList(), loadSessions()])
  await applyRouteQuery()
})

watch(
  () => route.query,
  () => {
    if (route.query.kbId || route.query.sessionId) {
      applyRouteQuery()
    }
  }
)

onUnmounted(() => {
  window.removeEventListener('resize', updateViewportState)
  if (abortController) {
    abortController.abort()
    abortController = null
  }
})

async function loadKbList() {
  try {
    const res = await listKbApi()
    kbList.value = res.data || []
  } catch {
    // ignore
  }
}

async function loadSessions() {
  sessionsLoading.value = true
  try {
    const res = await listSessionsApi()
    sessions.value = res.data || []
  } catch {
    // ignore
  } finally {
    sessionsLoading.value = false
  }
}

function startNewChat() {
  if (isStreaming.value) {
    stopStreaming()
  }
  if (isNarrowScreen.value) {
    sessionPanelCollapsed.value = true
  }
  activeSessionId.value = null
  messages.value = []
}

async function selectSession(item: ChatSession) {
  if (isNarrowScreen.value) {
    sessionPanelCollapsed.value = true
  }
  if (activeSessionId.value === item.id) return
  if (isStreaming.value) {
    stopStreaming()
  }
  activeSessionId.value = item.id
  selectedKb.value = item.kbId ? String(item.kbId) : 'all'
  messagesLoading.value = true
  try {
    const res = await listMessagesApi(item.id)
    messages.value = (res.data || []).map((m) => ({
      ...m,
      localKey: `msg-${m.id}`
    }))
    await scrollToBottom()
  } catch {
    messages.value = []
  } finally {
    messagesLoading.value = false
  }
}

async function renameSession(item: ChatSession) {
  try {
    const { value } = await ElMessageBox.prompt('请输入新的会话标题', '重命名会话', {
      confirmButtonText: '保存',
      cancelButtonText: '取消',
      inputValue: item.title,
      inputPattern: /\S+/,
      inputErrorMessage: '标题不能为空'
    })
    const res = await updateSessionApi(item.id, { title: value.trim() })
    item.title = res.data.title
    ElMessage.success('会话标题已更新')
  } catch {
    // cancelled
  }
}

async function removeSession(item: ChatSession) {
  try {
    await ElMessageBox.confirm(`确定删除会话「${item.title}」吗？删除后历史消息将一并清理。`, '删除会话', {
      confirmButtonText: '确认删除',
      cancelButtonText: '取消',
      type: 'warning'
    })
    await deleteSessionApi(item.id)
    sessions.value = sessions.value.filter((s) => s.id !== item.id)
    if (activeSessionId.value === item.id) {
      activeSessionId.value = null
      messages.value = []
    }
    ElMessage.success('会话已删除')
  } catch {
    // cancelled
  }
}

async function handleKbChange(val: string) {
  if (!activeSessionId.value) return
  const kbId = val === 'all' ? null : Number(val)
  try {
    const res = await updateSessionApi(activeSessionId.value, { kbId, updateKb: true })
    const target = sessions.value.find((s) => s.id === activeSessionId.value)
    if (target) {
      target.kbId = res.data.kbId
      target.kbName = res.data.kbName
    }
  } catch {
    // ignore
  }
}

function sendQuickPrompt(q: string) {
  draftQuestion.value = q
  handleSend()
}

async function handleSend() {
  const question = draftQuestion.value.trim()
  if (!question || isStreaming.value) return

  draftQuestion.value = ''
  const kbId = selectedKb.value === 'all' ? null : Number(selectedKb.value)

  const userMsg: ChatMessageItem = {
    localKey: `u-${++localSeq}`,
    role: 'USER',
    content: question
  }
  const assistantMsg = reactive<ChatMessageItem>({
    localKey: `a-${++localSeq}`,
    role: 'ASSISTANT',
    content: '',
    citations: [],
    streaming: true
  })

  messages.value.push(userMsg, assistantMsg)
  await scrollToBottom()

  isStreaming.value = true
  abortController = new AbortController()

  try {
    await streamChatApi(
      {
        sessionId: activeSessionId.value,
        kbId,
        question
      },
      {
        onSession: (payload) => {
          activeSessionId.value = payload.sessionId
          assistantMsg.sessionId = payload.sessionId
          const existing = sessions.value.find((s) => s.id === payload.sessionId)
          if (existing) {
            existing.title = payload.title
            existing.kbId = payload.kbId
            existing.kbName = payload.kbId
              ? kbList.value.find((k) => k.id === payload.kbId)?.name || '指定知识库'
              : '全部知识库'
            existing.updatedAt = new Date().toISOString()
            sessions.value = [existing, ...sessions.value.filter((s) => s.id !== existing.id)]
          } else {
            sessions.value.unshift({
              id: payload.sessionId,
              kbId: payload.kbId,
              kbName: payload.kbId
                ? kbList.value.find((k) => k.id === payload.kbId)?.name || '指定知识库'
                : '全部知识库',
              title: payload.title,
              updatedAt: new Date().toISOString()
            })
          }
        },
        onCitations: (citations) => {
          assistantMsg.citations = citations
          scrollToBottom()
        },
        onDelta: (delta) => {
          assistantMsg.content += delta
          scrollToBottom()
        },
        onDone: (payload) => {
          assistantMsg.id = payload.messageId
          assistantMsg.promptTokens = payload.promptTokens
          assistantMsg.completionTokens = payload.completionTokens
          assistantMsg.latencyMs = payload.latencyMs
          assistantMsg.cacheHit = payload.cacheHit ? 1 : 0
          assistantMsg.streaming = false
          scrollToBottom()
        },
        onError: (errMessage) => {
          assistantMsg.error = errMessage
          assistantMsg.streaming = false
          scrollToBottom()
        }
      },
      abortController.signal
    )
  } catch (err: any) {
    if (err?.name === 'AbortError') {
      assistantMsg.streaming = false
      if (!assistantMsg.content) {
        assistantMsg.error = '已手动停止生成'
      }
    } else {
      assistantMsg.streaming = false
      const errMsg = err?.message || '请求发送失败，请稍后重试'
      assistantMsg.error = errMsg
      if (errMsg.includes('频繁')) {
        ElMessage.warning(errMsg)
      }
    }
  } finally {
    assistantMsg.streaming = false
    isStreaming.value = false
    abortController = null
    await scrollToBottom()
  }
}

function stopStreaming() {
  if (abortController) {
    abortController.abort()
  }
}

function renderMarkdown(content: string): string {
  return md.render(content || '')
}

function msgPanelKey(msg: ChatMessageItem): string {
  return String(msg.localKey || msg.id || '')
}

function isCitationPanelExpanded(msg: ChatMessageItem): boolean {
  return !!expandedCitationPanels[msgPanelKey(msg)]
}

function toggleCitationPanel(msg: ChatMessageItem) {
  const k = msgPanelKey(msg)
  expandedCitationPanels[k] = !expandedCitationPanels[k]
}

function getUniqueCitationFiles(citations: CitationItem[]): string[] {
  return Array.from(new Set(citations.map((c) => c.fileName).filter(Boolean)))
}

function citationKey(msg: ChatMessageItem, chunkId: number): string {
  return `${msg.localKey || msg.id}-${chunkId}`
}

function isCitationExpanded(msg: ChatMessageItem, chunkId: number): boolean {
  return !!expandedCitations[citationKey(msg, chunkId)]
}

function toggleCitationExpand(msg: ChatMessageItem, chunkId: number) {
  const k = citationKey(msg, chunkId)
  expandedCitations[k] = !expandedCitations[k]
}

async function handleToggleFavorite(msg: ChatMessageItem) {
  if (!msg.id) return
  if (msg.favorited) {
    await removeFavoriteApi(msg.id)
    msg.favorited = false
    ElMessage.success('已取消收藏')
  } else {
    await addFavoriteApi(msg.id)
    msg.favorited = true
    ElMessage.success('已加入我的收藏')
  }
}

function hitSourceLabel(source: CitationItem['hitSource']): string {
  if (source === 'HYBRID') return '综合匹配'
  if (source === 'VECTOR') return '语义匹配'
  return '关键词匹配'
}

function hitSourceTagType(source: CitationItem['hitSource']): 'success' | 'primary' | 'warning' {
  if (source === 'HYBRID') return 'success'
  if (source === 'VECTOR') return 'primary'
  return 'warning'
}

function openDocReader(cit: CitationItem) {
  if (!cit.docId) return
  router.push({ path: '/docs', query: { docId: String(cit.docId) } })
}

async function handleDownload(cit: CitationItem) {
  try {
    await downloadDocApi(cit.docId, cit.fileName)
  } catch {
    ElMessage.error('原文件下载失败，可能已被删除')
  }
}

async function copyText(text: string) {
  try {
    await navigator.clipboard.writeText(text)
    ElMessage.success('已复制到剪贴板')
  } catch {
    ElMessage.warning('复制失败，请手动选中文本复制')
  }
}

async function handleUpvote(msg: ChatMessageItem) {
  if (!msg.id) return
  try {
    await submitFeedbackApi(msg.id, { rating: 1 })
    msg.feedbackRating = 1
    msg.feedbackComment = ''
    ElMessage.success('感谢反馈！')
  } catch {
    // interceptor shows error
  }
}

function openDownvoteDialog(msg: ChatMessageItem) {
  if (!msg.id) return
  feedbackTargetMsg.value = msg
  selectedReason.value = ''
  feedbackComment.value = msg.feedbackComment || ''
  feedbackDialogVisible.value = true
}

async function confirmDownvote() {
  const msg = feedbackTargetMsg.value
  if (!msg?.id) return
  const parts = [selectedReason.value, feedbackComment.value.trim()].filter(Boolean)
  const finalComment = parts.join('：')
  feedbackSubmitting.value = true
  try {
    await submitFeedbackApi(msg.id, { rating: -1, comment: finalComment || undefined })
    msg.feedbackRating = -1
    msg.feedbackComment = finalComment
    feedbackDialogVisible.value = false
    ElMessage.success('已提交改进反馈，感谢帮助优化知识库')
  } finally {
    feedbackSubmitting.value = false
  }
}

function formatTime(iso?: string): string {
  if (!iso) return ''
  const d = new Date(iso)
  if (Number.isNaN(d.getTime())) return ''
  const now = new Date()
  if (d.toDateString() === now.toDateString()) {
    return d.toTimeString().slice(0, 5)
  }
  return `${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
}

async function scrollToBottom() {
  await nextTick()
  const el = messagesWrapRef.value
  if (el) {
    el.scrollTop = el.scrollHeight
    requestAnimationFrame(() => {
      if (messagesWrapRef.value) {
        messagesWrapRef.value.scrollTop = messagesWrapRef.value.scrollHeight
      }
    })
  }
}
</script>

<style scoped>
.chat-workspace {
  position: relative;
  display: flex;
  height: 100%;
  background: var(--kp-canvas);
}

.session-backdrop {
  position: absolute;
  inset: 0;
  background: rgba(15, 23, 42, 0.25);
  z-index: 19;
}

.session-panel {
  width: 240px;
  flex-shrink: 0;
  background: #ffffff;
  border-right: 1px solid var(--kp-border);
  padding: 14px 12px;
  display: flex;
  flex-direction: column;
  transition: width 0.2s ease, padding 0.2s ease, opacity 0.15s ease;
  overflow: hidden;
}

.session-panel.is-collapsed {
  width: 0;
  max-width: 0;
  padding: 0;
  border-right: none;
  opacity: 0;
  visibility: hidden;
  pointer-events: none;
}

.session-panel.is-drawer {
  position: absolute;
  top: 0;
  bottom: 0;
  left: 0;
  z-index: 20;
  width: 260px;
  box-shadow: 0 12px 32px rgba(15, 23, 42, 0.14);
}

.session-panel.is-drawer.is-collapsed {
  width: 0;
  max-width: 0;
  padding: 0;
  transform: translateX(-100%);
  box-shadow: none;
}

.session-panel-top {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 16px;
}

.new-chat-btn {
  flex: 1;
  border-radius: 9px;
}

.drawer-close-btn {
  width: 32px;
  height: 32px;
  flex-shrink: 0;
  border-radius: 8px;
  border: 1px solid var(--kp-border);
  background: #ffffff;
  color: var(--kp-text-secondary);
  cursor: pointer;
  display: flex;
  align-items: center;
  justify-content: center;
  transition: all 0.15s ease;
}

.drawer-close-btn:hover {
  border-color: var(--kp-primary);
  color: var(--kp-primary);
  background: var(--kp-primary-soft);
}

.session-label {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 11px;
  font-weight: 600;
  color: var(--kp-text-muted);
  padding: 0 8px 6px;
}

.session-search-wrap {
  padding: 0 4px 8px;
}

.session-count {
  background: var(--kp-border-light);
  color: var(--kp-text-secondary);
  padding: 1px 6px;
  border-radius: 999px;
}

.session-list {
  flex: 1;
  overflow-y: auto;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.session-empty {
  font-size: 12px;
  color: var(--kp-text-muted);
  text-align: center;
  padding: 28px 12px;
}

.session-item {
  position: relative;
  display: flex;
  align-items: center;
  gap: 9px;
  padding: 10px;
  border-radius: 9px;
  cursor: pointer;
  transition: background 0.15s ease;
}

.session-item:hover {
  background: var(--kp-border-light);
}

.session-item.is-active {
  background: var(--kp-primary-soft);
  color: var(--kp-primary);
}

.session-icon {
  font-size: 15px;
  flex-shrink: 0;
}

.session-meta {
  flex: 1;
  min-width: 0;
}

.session-title {
  font-size: 13px;
  font-weight: 500;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.session-sub {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-top: 3px;
  font-size: 11px;
  color: var(--kp-text-muted);
}

.session-kb-tag {
  max-width: 115px;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.session-actions {
  display: none;
  align-items: center;
  gap: 2px;
  flex-shrink: 0;
}

.session-item:hover .session-actions,
.session-item.is-active .session-actions {
  display: flex;
}

.sess-act-btn {
  border: none;
  background: transparent;
  color: var(--kp-text-muted);
  cursor: pointer;
  padding: 3px;
  border-radius: 5px;
  display: flex;
  align-items: center;
}

.sess-act-btn:hover {
  background: #ffffff;
  color: var(--kp-primary);
}

.sess-act-btn.is-danger:hover {
  color: #dc2626;
}

.chat-canvas {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
}

.chat-toolbar {
  height: 52px;
  flex-shrink: 0;
  padding: 0 20px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  border-bottom: 1px solid var(--kp-border-light);
  background: rgba(255, 255, 255, 0.85);
}

.toolbar-left {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
}

.session-toggle-btn {
  width: 28px;
  height: 28px;
  flex-shrink: 0;
  border: 1px solid var(--kp-border);
  background: #ffffff;
  color: var(--kp-text-secondary);
  border-radius: 7px;
  display: flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
  transition: all 0.15s ease;
}

.session-toggle-btn:hover {
  border-color: var(--kp-primary);
  color: var(--kp-primary);
  background: var(--kp-primary-soft);
}

.kb-selector {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.kb-select-input {
  width: clamp(160px, 24vw, 230px);
}

.selector-label {
  font-size: 12px;
  color: var(--kp-text-secondary);
  font-weight: 500;
  white-space: nowrap;
  flex-shrink: 0;
}

.toolbar-tags {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-shrink: 0;
}

.chat-messages {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  padding: 24px 24px 48px;
}

.chat-messages.is-empty {
  display: flex;
  align-items: center;
  justify-content: center;
}

.loading-center {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  color: var(--kp-text-secondary);
  padding: 48px 0;
  font-size: 13px;
}

.welcome-card {
  max-width: 700px;
  width: 100%;
  background: #ffffff;
  border: 1px solid var(--kp-border);
  border-radius: 18px;
  padding: 36px;
  box-shadow: var(--kp-shadow-md);
}

.welcome-badge {
  display: inline-block;
  font-size: 12px;
  font-weight: 600;
  color: var(--kp-primary);
  background: var(--kp-primary-soft);
  padding: 4px 10px;
  border-radius: 999px;
  margin-bottom: 14px;
}

.welcome-card h2 {
  margin: 0 0 10px;
  font-size: 22px;
  color: var(--kp-text-primary);
}

.welcome-card p {
  margin: 0 0 20px;
  font-size: 14px;
  line-height: 1.7;
  color: var(--kp-text-secondary);
}

.prompt-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 10px;
}

.prompt-header-title {
  font-size: 12px;
  font-weight: 600;
  color: var(--kp-text-muted);
}

.prompt-refresh-btn {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  border: none;
  background: transparent;
  color: var(--kp-primary);
  font-size: 12px;
  cursor: pointer;
  padding: 2px 6px;
  border-radius: 6px;
}

.prompt-refresh-btn:hover {
  background: var(--kp-primary-soft);
}

.prompt-grid {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 10px;
}

.prompt-chip {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  text-align: left;
  padding: 12px 14px;
  border-radius: 10px;
  border: 1px solid var(--kp-border);
  background: var(--kp-canvas);
  color: var(--kp-text-primary);
  font-size: 13px;
  cursor: pointer;
  transition: all 0.15s ease;
}

.prompt-chip:hover {
  border-color: var(--kp-primary);
  background: var(--kp-primary-soft);
  color: var(--kp-primary);
}

.message-list {
  max-width: 860px;
  margin: 0 auto;
  display: flex;
  flex-direction: column;
  gap: 20px;
}

.msg-row {
  display: flex;
  align-items: flex-start;
  gap: 12px;
}

.msg-row.is-user {
  justify-content: flex-end;
}

.msg-avatar {
  width: 32px;
  height: 32px;
  border-radius: 9px;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  font-size: 13px;
  font-weight: 700;
}

.msg-avatar.is-ai {
  background: linear-gradient(135deg, #2563eb 0%, #3b82f6 100%);
  color: #ffffff;
}

.msg-avatar.is-user {
  background: #dbeafe;
  color: var(--kp-primary);
  border-radius: 50%;
}

.msg-bubble-wrap {
  max-width: calc(100% - 48px);
  min-width: 0;
}

.msg-row.is-assistant .msg-bubble-wrap {
  flex: 1;
}

.user-bubble {
  background: var(--kp-primary);
  color: #ffffff;
  padding: 11px 16px;
  border-radius: 14px 14px 4px 14px;
  font-size: 14px;
  line-height: 1.6;
  white-space: pre-wrap;
  word-break: break-word;
}

.assistant-card {
  padding: 16px 20px;
}

.thinking-bar {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 13px;
  color: var(--kp-text-secondary);
}

.markdown-body {
  font-size: 14px;
  line-height: 1.75;
  color: var(--kp-text-primary);
  word-break: break-word;
}

.markdown-body :deep(p) {
  margin: 0 0 10px;
}

.markdown-body :deep(p:last-child) {
  margin-bottom: 0;
}

.markdown-body :deep(ul),
.markdown-body :deep(ol) {
  margin: 6px 0 10px;
  padding-left: 22px;
}

.markdown-body :deep(li) {
  margin: 4px 0;
}

.markdown-body :deep(code) {
  background: #f1f5f9;
  color: #0f172a;
  padding: 1px 5px;
  border-radius: 4px;
  font-size: 12.5px;
  font-family: 'Cascadia Code', Consolas, Monaco, monospace;
}

.markdown-body :deep(pre) {
  background: #0f172a;
  color: #e2e8f0;
  padding: 12px 14px;
  border-radius: 9px;
  overflow-x: auto;
  margin: 10px 0;
}

.markdown-body :deep(pre code) {
  background: transparent;
  color: inherit;
  padding: 0;
}

.markdown-body :deep(table) {
  width: 100%;
  border-collapse: collapse;
  margin: 10px 0;
  font-size: 13px;
}

.markdown-body :deep(th),
.markdown-body :deep(td) {
  border: 1px solid var(--kp-border);
  padding: 6px 10px;
  text-align: left;
}

.markdown-body :deep(th) {
  background: var(--kp-canvas);
}

.typing-cursor {
  display: inline-block;
  width: 7px;
  height: 15px;
  margin-left: 2px;
  background: var(--kp-primary);
  vertical-align: text-bottom;
  animation: blink 0.9s infinite;
}

@keyframes blink {
  0%, 49% { opacity: 1; }
  50%, 100% { opacity: 0; }
}

.msg-error-box {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-top: 10px;
  padding: 10px 12px;
  background: #fef2f2;
  border: 1px solid #fecaca;
  color: #b91c1c;
  border-radius: 8px;
  font-size: 13px;
}

.citations-section {
  margin-top: 14px;
  padding-top: 12px;
  border-top: 1px solid var(--kp-border-light);
}

.citations-toggle-bar {
  width: 100%;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  padding: 9px 14px;
  background: #eff6ff;
  border: 1px solid #bfdbfe;
  border-radius: 10px;
  cursor: pointer;
  transition: all 0.16s ease;
  text-align: left;
}

.citations-toggle-bar:hover {
  background: #dbeafe;
  border-color: #93c5fd;
  box-shadow: 0 2px 8px rgba(37, 99, 235, 0.08);
}

.citations-toggle-bar.is-open {
  background: #dbeafe;
  border-color: #93c5fd;
}

.citations-toggle-left {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
  flex-wrap: wrap;
}

.cit-bar-icon {
  color: var(--kp-primary);
  font-size: 15px;
  flex-shrink: 0;
}

.cit-bar-title {
  font-size: 12.5px;
  font-weight: 600;
  color: #1d4ed8;
  white-space: nowrap;
}

.cit-doc-chips {
  display: flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
  flex-wrap: wrap;
}

.cit-doc-chip {
  max-width: 180px;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  font-size: 11.5px;
  color: #1e40af;
  background: rgba(255, 255, 255, 0.85);
  border: 1px solid #bfdbfe;
  padding: 1px 7px;
  border-radius: 999px;
}

.cit-doc-more {
  font-size: 11px;
  font-weight: 600;
  color: #1d4ed8;
}

.citations-toggle-right {
  display: flex;
  align-items: center;
  gap: 4px;
  font-size: 12px;
  font-weight: 600;
  color: var(--kp-primary);
  white-space: nowrap;
  flex-shrink: 0;
}

.cit-arrow-icon {
  font-size: 13px;
  transition: transform 0.2s ease;
}

.cit-arrow-icon.is-open {
  transform: rotate(180deg);
}

.citations-grid {
  display: flex;
  flex-direction: column;
  gap: 8px;
  margin-top: 10px;
}

.citation-card {
  background: var(--kp-canvas);
  border: 1px solid var(--kp-border);
  border-radius: 9px;
  padding: 10px 12px;
}

.citation-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  flex-wrap: wrap;
}

.citation-title-row {
  display: flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
}

.cit-index {
  font-size: 12px;
  font-weight: 700;
  color: var(--kp-primary);
}

.cit-file {
  font-size: 12.5px;
  font-weight: 600;
  color: var(--kp-text-primary);
}

.cit-chunk {
  font-size: 11px;
  color: var(--kp-text-muted);
  background: #ffffff;
  border: 1px solid var(--kp-border);
  padding: 0 5px;
  border-radius: 4px;
}

.citation-badges {
  display: flex;
  align-items: center;
  gap: 8px;
}

.citation-excerpt {
  margin-top: 6px;
  font-size: 12px;
  line-height: 1.6;
  color: var(--kp-text-secondary);
  white-space: pre-wrap;
  word-break: break-word;
}

.citation-footer {
  margin-top: 4px;
}

.expand-btn {
  border: none;
  background: transparent;
  padding: 0;
  color: var(--kp-primary);
  font-size: 11.5px;
  cursor: pointer;
}

.expand-btn:hover {
  text-decoration: underline;
}

.msg-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-top: 12px;
  padding-top: 10px;
  border-top: 1px solid var(--kp-border-light);
}

.msg-actions {
  display: flex;
  align-items: center;
  gap: 6px;
}

.msg-metrics {
  display: flex;
  align-items: center;
  gap: 10px;
  font-size: 11.5px;
  color: var(--kp-text-muted);
  flex-wrap: wrap;
}

.cache-hit-badge {
  display: inline-flex;
  align-items: center;
  padding: 1px 8px;
  border-radius: 999px;
  font-size: 11px;
  font-weight: 500;
  color: #047857;
  background: #ecfdf5;
  border: 1px solid #a7f3d0;
}

.chat-composer-wrap {
  flex-shrink: 0;
  padding: 8px 24px 18px;
  max-width: 908px;
  width: 100%;
  margin: 0 auto;
}

.chat-composer {
  padding: 12px 14px 10px;
}

.chat-composer :deep(.el-textarea__inner) {
  border: none;
  box-shadow: none;
  padding: 4px 0;
  font-size: 14px;
}

.composer-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-top: 8px;
  padding-top: 8px;
  border-top: 1px solid var(--kp-border-light);
}

.composer-footer .el-button {
  flex-shrink: 0;
}

.composer-hint {
  font-size: 12px;
  color: var(--kp-text-muted);
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.fb-quick-reasons {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 12px;
}

@media (max-width: 1280px) {
  .session-panel:not(.is-collapsed):not(.is-drawer) {
    width: 204px;
  }
}

@media (max-width: 1100px) {
  .tag-secondary {
    display: none;
  }
}

@media (max-width: 960px) {
  .chat-toolbar {
    padding: 0 14px;
  }

  .chat-messages {
    padding: 16px 14px;
  }

  .chat-composer-wrap {
    padding: 8px 14px 14px;
  }
}

@media (max-width: 860px) {
  .toolbar-tags {
    display: none;
  }

  .cit-doc-chips {
    display: none;
  }
}

@media (max-width: 780px) {
  .prompt-grid {
    grid-template-columns: 1fr;
  }

  .welcome-card {
    padding: 24px 20px;
  }

  .composer-hint {
    font-size: 11px;
  }
}
</style>
