<template>
  <div class="kp-page">
    <div class="kp-page-header">
      <div>
        <h1 class="kp-page-title">企业文档中心</h1>
        <p class="kp-page-subtitle">
          浏览当前部门已授权的企业知识库与规范文档，支持在线全文阅读、关键词高亮与一键跳转问答
        </p>
      </div>
      <div class="header-actions">
        <el-input
          v-model="globalKeyword"
          placeholder="跨全库搜索文档名称"
          prefix-icon="Search"
          clearable
          style="width: 220px"
          @clear="clearGlobalSearch"
          @keyup.enter="handleGlobalSearch"
        />
        <el-button plain icon="Search" @click="handleGlobalSearch">全库检索</el-button>
        <el-button v-if="activeKb" type="primary" icon="ChatDotRound" @click="askInKb(activeKb.id)">
          针对「{{ activeKb.name }}」提问
        </el-button>
      </div>
    </div>

    <!-- 跨知识库检索结果面板 -->
    <div v-if="globalSearchMode" class="kp-card doc-panel" style="margin-bottom: 18px">
      <div class="doc-panel-header">
        <div class="panel-title-wrap">
          <span class="panel-title">全库搜索结果（共 {{ globalTotal }} 篇）</span>
          <span class="panel-hint">已自动按您所在部门权限过滤</span>
        </div>
        <div class="doc-toolbar">
          <el-button size="small" icon="Back" @click="clearGlobalSearch">返回知识库分类</el-button>
        </div>
      </div>
      <div class="table-scroll">
        <el-table
          v-loading="globalLoading"
          :data="globalDocList"
          stripe
          style="width: 100%"
          row-class-name="doc-clickable-row"
          @row-click="openReader"
        >
          <el-table-column label="文档名称" min-width="200" align="left">
            <template #default="{ row }">
              <div class="file-cell">
                <span class="file-badge" :class="`type-${row.fileType}`">
                  {{ row.fileType.toUpperCase() }}
                </span>
                <span class="file-name" :title="row.fileName">{{ row.fileName }}</span>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="所属知识库" width="190" show-overflow-tooltip>
            <template #default="{ row }">
              <el-tag size="small" effect="plain">{{ row.kbName || '-' }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column v-if="!isCompactTable" label="大小" width="92" align="center">
            <template #default="{ row }">{{ formatSize(row.fileSize) }}</template>
          </el-table-column>
          <el-table-column v-if="!isCompactTable" prop="chunkCount" label="段落数" width="76" align="center" />
          <el-table-column label="操作" width="196" align="center">
            <template #default="{ row }">
              <div class="action-btns">
                <el-button type="primary" plain size="small" icon="Reading" @click.stop="openReader(row)">
                  在线阅读
                </el-button>
                <el-button size="small" plain icon="Download" @click.stop="handleDownload(row)">
                  下载
                </el-button>
              </div>
            </template>
          </el-table-column>
        </el-table>
      </div>
      <div v-if="globalTotal > 0" class="pagination-wrap">
        <el-pagination
          v-model:current-page="globalPageNum"
          v-model:page-size="globalPageSize"
          :total="globalTotal"
          :page-sizes="[10, 20, 50]"
          layout="total, sizes, prev, pager, next"
          @current-change="fetchGlobalDocs"
          @size-change="handleGlobalSearch"
        />
      </div>
    </div>

    <!-- 有权访问的知识库卡片 -->
    <div v-loading="kbLoading" class="kb-grid">
      <div
        v-for="kb in kbList"
        :key="kb.id"
        class="kp-card kb-card"
        :class="{ 'is-selected': activeKb?.id === kb.id }"
        @click="selectKb(kb)"
      >
        <div class="kb-card-top">
          <div class="kb-icon">
            <el-icon><component :is="resolveIcon(kb.icon)" /></el-icon>
          </div>
          <el-tag size="small" :type="visibilityTagType(kb.visibility)" effect="light">
            {{ visibilityLabel(kb) }}
          </el-tag>
        </div>
        <h3 class="kb-name">{{ kb.name }}</h3>
        <p class="kb-desc">{{ kb.description || '暂无描述信息' }}</p>
        <div class="kb-stats">
          <span><strong>{{ kb.docCount }}</strong> 篇文档</span>
          <span class="dot">·</span>
          <span><strong>{{ kb.chunkCount }}</strong> 个知识段落</span>
          <el-tag
            v-if="activeKb?.id === kb.id"
            size="small"
            type="primary"
            effect="light"
            class="active-pill"
          >
            当前查看
          </el-tag>
        </div>
      </div>
    </div>

    <!-- 已完成文档列表 -->
    <div class="kp-card doc-panel">
      <div class="doc-panel-header">
        <div class="panel-title-wrap">
          <span class="panel-title">
            {{ activeKb ? `${activeKb.name} · 可用文档` : '暂无可用知识库' }}
          </span>
          <span v-if="activeKb" class="panel-hint">点击任意文档即可在线全文阅读</span>
        </div>
        <div class="doc-toolbar">
          <el-input
            v-model="docKeyword"
            placeholder="搜索文档名称"
            prefix-icon="Search"
            clearable
            size="small"
            style="width: 210px"
            @clear="handleDocSearch"
            @keyup.enter="handleDocSearch"
          />
          <el-button size="small" icon="Refresh" @click="fetchDocs">刷新</el-button>
        </div>
      </div>

      <div v-if="activeKb" class="table-scroll">
        <el-table
          v-loading="docLoading"
          :data="docList"
          stripe
          style="width: 100%"
          row-class-name="doc-clickable-row"
          @row-click="openReader"
        >
          <el-table-column label="文档名称" min-width="200" align="left">
            <template #default="{ row }">
              <div class="file-cell">
                <span class="file-badge" :class="`type-${row.fileType}`">
                  {{ row.fileType.toUpperCase() }}
                </span>
                <span class="file-name" :title="row.fileName">{{ row.fileName }}</span>
              </div>
            </template>
          </el-table-column>
          <el-table-column v-if="!isCompactTable" label="大小" width="92" align="center">
            <template #default="{ row }">{{ formatSize(row.fileSize) }}</template>
          </el-table-column>
          <el-table-column v-if="!isCompactTable" prop="chunkCount" label="段落数" width="76" align="center" />
          <el-table-column label="更新时间" width="156" align="center">
            <template #default="{ row }">{{ formatDate(row.updatedAt || row.createdAt) }}</template>
          </el-table-column>
          <el-table-column label="操作" width="196" align="center">
            <template #default="{ row }">
              <div class="action-btns">
                <el-button type="primary" plain size="small" icon="Reading" @click.stop="openReader(row)">
                  在线阅读
                </el-button>
                <el-button size="small" plain icon="Download" @click.stop="handleDownload(row)">
                  下载
                </el-button>
              </div>
            </template>
          </el-table-column>
        </el-table>
      </div>
      <el-empty v-else description="当前暂无可用知识库" :image-size="88" />

      <div v-if="activeKb && docTotal > 0" class="pagination-wrap">
        <el-pagination
          v-model:current-page="docPageNum"
          v-model:page-size="docPageSize"
          :total="docTotal"
          :page-sizes="[10, 20, 50]"
          layout="total, sizes, prev, pager, next"
          @current-change="fetchDocs"
          @size-change="handleDocSearch"
        />
      </div>
    </div>

    <!-- 在线阅读抽屉 -->
    <el-drawer
      v-model="readerVisible"
      :title="readerContent ? `${readerContent.kbName} · ${readerContent.fileName}` : '文档阅读'"
      size="min(840px, 92vw)"
    >
      <div v-loading="readerLoading" class="reader-body">
        <template v-if="readerContent">
          <div class="reader-toolbar">
            <el-input
              v-model="readerSearch"
              placeholder="在文档内搜索关键词高亮"
              prefix-icon="Search"
              clearable
              size="small"
              style="flex: 1"
            />
            <el-radio-group v-model="readerMode" size="small">
              <el-radio-button value="full">全文阅读</el-radio-button>
              <el-radio-button value="chunks">分段阅读 ({{ readerContent.chunks.length }})</el-radio-button>
            </el-radio-group>
            <el-button size="small" icon="Download" @click="downloadDocApi(readerContent.id, readerContent.fileName)">
              下载
            </el-button>
            <el-button type="primary" size="small" icon="ChatDotRound" @click="askInKb(readerContent.kbId)">
              去提问
            </el-button>
          </div>

          <div class="reader-meta-strip">
            <span class="file-badge" :class="`type-${readerContent.fileType}`">
              {{ readerContent.fileType.toUpperCase() }}
            </span>
            <span>大小 {{ formatSize(readerContent.fileSize) }}</span>
            <span class="dot">·</span>
            <span>约 {{ (readerContent.fullContent || '').length }} 字</span>
            <span class="dot">·</span>
            <span>共 {{ readerContent.chunks.length }} 个知识段落</span>
          </div>

          <div v-if="readerMode === 'full'" class="reader-article kp-card">
            <div class="markdown-body" v-html="renderedFullHtml" />
          </div>

          <div v-else class="chunk-list">
            <div v-for="chunk in filteredChunks" :key="chunk.id" class="chunk-card">
              <div class="chunk-meta">
                <span class="chunk-index">第 {{ chunk.chunkIndex + 1 }} 段</span>
                <span class="chunk-chars">{{ chunk.charCount }} 字符</span>
              </div>
              <pre class="chunk-content" v-html="highlightText(chunk.content)" />
            </div>
            <el-empty v-if="filteredChunks.length === 0" description="未找到匹配内容" :image-size="72" />
          </div>
        </template>
      </div>
    </el-drawer>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import MarkdownIt from 'markdown-it'
import {
  downloadDocApi,
  getDocContentApi,
  listKbApi,
  pageDocsApi,
  searchDocsAcrossKbsApi,
  type KbBase,
  type KbDocument,
  type KbDocumentContent,
  type KbVisibility
} from '@/api/kb'

const route = useRoute()
const router = useRouter()
const md = new MarkdownIt({ html: false, linkify: true, breaks: true })

const kbLoading = ref(false)
const kbList = ref<KbBase[]>([])
const activeKb = ref<KbBase | null>(null)

const docLoading = ref(false)
const docList = ref<KbDocument[]>([])
const docKeyword = ref('')
const docPageNum = ref(1)
const docPageSize = ref(10)
const docTotal = ref(0)

const globalSearchMode = ref(false)
const globalKeyword = ref('')
const globalLoading = ref(false)
const globalDocList = ref<KbDocument[]>([])
const globalPageNum = ref(1)
const globalPageSize = ref(10)
const globalTotal = ref(0)

const readerVisible = ref(false)
const readerLoading = ref(false)
const readerContent = ref<KbDocumentContent | null>(null)
const readerSearch = ref('')
const readerMode = ref<'full' | 'chunks'>('full')

function resolveIcon(icon?: string) {
  const map: Record<string, string> = {
    notebook: 'Notebook',
    Notebook: 'Notebook',
    cpu: 'Cpu',
    Cpu: 'Cpu',
    user: 'User',
    User: 'User',
    wallet: 'Wallet',
    Wallet: 'Wallet',
    lock: 'Lock',
    Lock: 'Lock',
    document: 'Document',
    Document: 'Document'
  }
  return map[icon || ''] || 'Folder'
}

function visibilityTagType(visibility?: KbVisibility) {
  if (visibility === 'DEPARTMENT') return 'warning'
  if (visibility === 'ADMIN_ONLY') return 'danger'
  return 'success'
}

function visibilityLabel(kb: KbBase) {
  if (kb.visibility === 'ADMIN_ONLY') return '仅管理员'
  if (kb.visibility === 'DEPARTMENT') {
    const depts = kb.allowedDepartments || []
    return depts.length > 0 ? `${depts.join(' / ')}可见` : '指定部门'
  }
  return '全员可见'
}

async function fetchKbs() {
  kbLoading.value = true
  try {
    const res = await listKbApi()
    kbList.value = res.data || []
    if (!activeKb.value && kbList.value.length > 0) {
      activeKb.value = kbList.value[0]
    }
  } finally {
    kbLoading.value = false
  }
}

async function fetchDocs() {
  if (!activeKb.value) {
    docList.value = []
    docTotal.value = 0
    return
  }
  docLoading.value = true
  try {
    const res = await pageDocsApi(activeKb.value.id, {
      pageNum: docPageNum.value,
      pageSize: docPageSize.value,
      keyword: docKeyword.value || undefined
    })
    docList.value = res.data.records
    docTotal.value = res.data.total
  } finally {
    docLoading.value = false
  }
}

function selectKb(kb: KbBase) {
  if (activeKb.value?.id === kb.id) return
  activeKb.value = kb
  docPageNum.value = 1
  fetchDocs()
}

function handleDocSearch() {
  docPageNum.value = 1
  fetchDocs()
}

async function fetchGlobalDocs() {
  globalLoading.value = true
  try {
    const res = await searchDocsAcrossKbsApi({
      keyword: globalKeyword.value.trim() || undefined,
      pageNum: globalPageNum.value,
      pageSize: globalPageSize.value
    })
    globalDocList.value = res.data.records
    globalTotal.value = res.data.total
  } finally {
    globalLoading.value = false
  }
}

function handleGlobalSearch() {
  if (!globalKeyword.value.trim()) {
    clearGlobalSearch()
    return
  }
  globalSearchMode.value = true
  globalPageNum.value = 1
  fetchGlobalDocs()
}

function clearGlobalSearch() {
  globalKeyword.value = ''
  globalSearchMode.value = false
  globalDocList.value = []
  globalTotal.value = 0
}

async function openReaderByDocId(docId: number) {
  readerVisible.value = true
  readerLoading.value = true
  readerSearch.value = ''
  readerMode.value = 'full'
  readerContent.value = null
  try {
    const res = await getDocContentApi(docId)
    readerContent.value = res.data
    const matchedKb = kbList.value.find((k) => k.id === res.data.kbId)
    if (matchedKb && activeKb.value?.id !== matchedKb.id) {
      activeKb.value = matchedKb
      docPageNum.value = 1
      fetchDocs()
    }
  } finally {
    readerLoading.value = false
  }
}

async function applyDocRouteQuery() {
  const docIdParam = route.query.docId
  if (!docIdParam) return
  const docId = Number(docIdParam)
  router.replace({ path: '/docs' })
  if (Number.isFinite(docId) && docId > 0) {
    await openReaderByDocId(docId)
  }
}

async function openReader(doc: KbDocument) {
  readerVisible.value = true
  readerLoading.value = true
  readerSearch.value = ''
  readerMode.value = 'full'
  readerContent.value = null
  try {
    const res = await getDocContentApi(doc.id)
    readerContent.value = res.data
  } finally {
    readerLoading.value = false
  }
}

function handleDownload(doc: KbDocument) {
  downloadDocApi(doc.id, doc.fileName)
}

function askInKb(kbId: number) {
  readerVisible.value = false
  router.push({ path: '/chat', query: { kbId: String(kbId) } })
}

function escapeHtml(str: string) {
  return str
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#39;')
}

function escapeRegExp(str: string) {
  return str.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')
}

function highlightText(raw: string) {
  const escaped = escapeHtml(raw || '')
  const kw = readerSearch.value.trim()
  if (!kw) return escaped
  const reg = new RegExp(`(${escapeRegExp(escapeHtml(kw))})`, 'gi')
  return escaped.replace(reg, '<mark class="kp-mark">$1</mark>')
}

const renderedFullHtml = computed(() => {
  const html = md.render(readerContent.value?.fullContent || '')
  const kw = readerSearch.value.trim()
  if (!kw) return html
  const reg = new RegExp(`(${escapeRegExp(escapeHtml(kw))})(?![^<]*>)`, 'gi')
  return html.replace(reg, '<mark class="kp-mark">$1</mark>')
})

const filteredChunks = computed(() => {
  const chunks = readerContent.value?.chunks || []
  const kw = readerSearch.value.trim().toLowerCase()
  if (!kw) return chunks
  return chunks.filter((c) => c.content.toLowerCase().includes(kw))
})

function formatSize(bytes?: number) {
  if (!bytes) return '0 B'
  if (bytes < 1024) return `${bytes} B`
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`
  return `${(bytes / (1024 * 1024)).toFixed(2)} MB`
}

function formatDate(val?: string) {
  if (!val) return '-'
  return val.replace('T', ' ').slice(0, 16)
}

const isCompactTable = ref(window.innerWidth <= 960)
function syncCompactTable() {
  isCompactTable.value = window.innerWidth <= 960
}

onMounted(async () => {
  window.addEventListener('resize', syncCompactTable)
  await fetchKbs()
  await fetchDocs()
  await applyDocRouteQuery()
})

watch(
  () => route.query.docId,
  (val) => {
    if (val) {
      applyDocRouteQuery()
    }
  }
)

onUnmounted(() => {
  window.removeEventListener('resize', syncCompactTable)
})
</script>

<style scoped>
.kp-page {
  height: 100%;
  overflow-y: auto;
  padding: 20px 24px;
}

.kp-page-header {
  flex-wrap: wrap;
  gap: 14px;
  align-items: flex-start;
}

.header-actions {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  flex-shrink: 0;
}

.kb-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(280px, 1fr));
  gap: 16px;
  margin-bottom: 20px;
}

.kb-card {
  padding: 18px 20px;
  cursor: pointer;
  transition: all 0.16s ease;
}

.kb-card:hover {
  border-color: var(--kp-primary);
  transform: translateY(-1px);
}

.kb-card.is-selected {
  border-color: var(--kp-primary);
  background: #f8fbff;
  box-shadow: 0 0 0 3px rgba(37, 99, 235, 0.08);
}

.kb-card-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
}

.kb-icon {
  width: 36px;
  height: 36px;
  border-radius: 9px;
  background: var(--kp-primary-soft);
  color: var(--kp-primary);
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 18px;
}

.kb-name {
  margin: 0 0 6px;
  font-size: 15px;
  font-weight: 600;
  color: var(--kp-text-primary);
}

.kb-desc {
  margin: 0 0 12px;
  font-size: 13px;
  color: var(--kp-text-secondary);
  line-height: 1.5;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.kb-stats {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 12px;
  color: var(--kp-text-muted);
}

.active-pill {
  margin-left: auto;
}

.doc-panel {
  padding: 16px 20px;
  min-width: 0;
  max-width: 100%;
  overflow: hidden;
}

.doc-panel-header {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 14px;
}

.panel-title-wrap {
  display: flex;
  align-items: baseline;
  flex-wrap: wrap;
  gap: 10px;
}

.panel-title {
  font-size: 15px;
  font-weight: 600;
  color: var(--kp-text-primary);
}

.panel-hint {
  font-size: 12px;
  color: var(--kp-text-muted);
}

.doc-toolbar {
  display: flex;
  align-items: center;
  gap: 8px;
}

.table-scroll {
  width: 100%;
  overflow-x: auto;
}

.file-cell {
  display: flex;
  align-items: center;
  gap: 8px;
}

.file-badge {
  font-size: 10px;
  font-weight: 700;
  padding: 2px 6px;
  border-radius: 4px;
  background: #e2e8f0;
  color: #334155;
  flex-shrink: 0;
}

.file-badge.type-md {
  background: #dbeafe;
  color: #1d4ed8;
}

.file-badge.type-pdf {
  background: #fee2e2;
  color: #b91c1c;
}

.file-badge.type-docx {
  background: #e0e7ff;
  color: #3730a3;
}

.file-name {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-weight: 500;
  color: var(--kp-text-primary);
  transition: color 0.15s ease;
}

:deep(.doc-clickable-row) {
  cursor: pointer;
}

:deep(.doc-clickable-row:hover) .file-name {
  color: var(--kp-primary);
  text-decoration: underline;
}

.action-btns {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
}

.action-btns :deep(.el-button + .el-button) {
  margin-left: 0;
}

.pagination-wrap {
  margin-top: 14px;
  display: flex;
  justify-content: flex-end;
}

.reader-body {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.reader-toolbar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}

.reader-meta-strip {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  padding: 8px 14px;
  border-radius: 8px;
  background: #f8fafc;
  border: 1px solid var(--kp-border-light);
  font-size: 12px;
  color: var(--kp-text-secondary);
}

.reader-article {
  padding: 24px 28px;
  line-height: 1.8;
}

:deep(.markdown-body) {
  font-size: 14px;
  color: var(--kp-text-primary);
  word-break: break-word;
}

:deep(.markdown-body h1) {
  margin: 0 0 16px;
  padding-bottom: 10px;
  font-size: 20px;
  font-weight: 700;
  color: var(--kp-text-primary);
  border-bottom: 1px solid var(--kp-border);
}

:deep(.markdown-body h2) {
  margin: 24px 0 12px;
  padding-bottom: 6px;
  font-size: 16.5px;
  font-weight: 600;
  color: var(--kp-text-primary);
  border-bottom: 1px solid var(--kp-border-light);
}

:deep(.markdown-body h3) {
  margin: 18px 0 8px;
  font-size: 14.5px;
  font-weight: 600;
  color: var(--kp-text-primary);
}

:deep(.markdown-body p) {
  margin: 0 0 10px;
  color: var(--kp-text-secondary);
}

:deep(.markdown-body ul),
:deep(.markdown-body ol) {
  margin: 0 0 12px;
  padding-left: 22px;
  color: var(--kp-text-secondary);
}

:deep(.markdown-body li) {
  margin-bottom: 5px;
}

:deep(.markdown-body strong) {
  color: var(--kp-text-primary);
  font-weight: 600;
}

:deep(.markdown-body blockquote) {
  margin: 0 0 16px;
  padding: 10px 14px;
  border-left: 3.5px solid var(--kp-primary);
  background: var(--kp-primary-soft);
  border-radius: 0 8px 8px 0;
  color: var(--kp-text-secondary);
  font-size: 13px;
}

:deep(.markdown-body blockquote p:last-child),
:deep(.markdown-body blockquote ul:last-child) {
  margin-bottom: 0;
}

:deep(.markdown-body table) {
  display: block;
  width: 100%;
  overflow-x: auto;
  border-collapse: collapse;
  margin: 14px 0;
  font-size: 13px;
}

:deep(.markdown-body th),
:deep(.markdown-body td) {
  border: 1px solid var(--kp-border);
  padding: 8px 12px;
  text-align: left;
  line-height: 1.55;
}

:deep(.markdown-body th) {
  background: #f8fafc;
  font-weight: 600;
  color: var(--kp-text-primary);
  white-space: nowrap;
}

:deep(.markdown-body tr:nth-child(even) td) {
  background: #fcfdff;
}

:deep(.markdown-body code) {
  font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
  font-size: 12.5px;
  padding: 2px 6px;
  border-radius: 4px;
  background: #f1f5f9;
  color: #0f172a;
}

:deep(.markdown-body pre) {
  margin: 12px 0;
  padding: 12px 14px;
  border-radius: 8px;
  background: #0f172a;
  color: #e2e8f0;
  overflow-x: auto;
  line-height: 1.55;
}

:deep(.markdown-body pre code) {
  background: transparent;
  color: inherit;
  padding: 0;
}

.chunk-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.chunk-card {
  border: 1px solid var(--kp-border);
  border-radius: 10px;
  padding: 12px 14px;
  background: var(--kp-canvas);
}

.chunk-meta {
  display: flex;
  justify-content: space-between;
  font-size: 12px;
  color: var(--kp-text-muted);
  margin-bottom: 8px;
}

.chunk-index {
  font-weight: 600;
  color: var(--kp-primary);
}

.chunk-content {
  margin: 0;
  white-space: pre-wrap;
  word-break: break-word;
  font-family: inherit;
  font-size: 13px;
  line-height: 1.65;
  color: var(--kp-text-primary);
}

:deep(.kp-mark) {
  background: #fef08a;
  color: #854d0e;
  padding: 0 2px;
  border-radius: 3px;
}
</style>
