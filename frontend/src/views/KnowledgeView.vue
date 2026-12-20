<template>
  <div class="kp-page">
    <div class="kp-page-header">
      <div>
        <h1 class="kp-page-title">知识库管理</h1>
        <p class="kp-page-subtitle">
          管理企业知识库分类、MinIO 文档上传、线程池异步解析与 Redis Stack 向量切片预览
        </p>
      </div>
      <div class="header-actions">
        <el-button icon="FolderAdd" @click="openCreateKb">新建知识库</el-button>
        <el-button
          type="primary"
          icon="Upload"
          :disabled="!activeKb"
          @click="openUploadDialog"
        >
          上传文档
        </el-button>
      </div>
    </div>

    <!-- 知识库分类卡片 -->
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
          <div class="kb-card-actions" @click.stop>
            <el-button text size="small" icon="Edit" @click="openEditKb(kb)" />
            <el-button text size="small" type="danger" icon="Delete" @click="handleDeleteKb(kb)" />
          </div>
        </div>
        <div class="kb-title-row">
          <h3 class="kb-name">{{ kb.name }}</h3>
          <el-tag size="small" :type="visibilityTagType(kb.visibility)" effect="light">
            {{ visibilityLabel(kb) }}
          </el-tag>
        </div>
        <p class="kb-desc">{{ kb.description || '暂无描述信息' }}</p>
        <div class="kb-stats">
          <span><strong>{{ kb.docCount }}</strong> 篇文档</span>
          <span class="dot">·</span>
          <span><strong>{{ kb.chunkCount }}</strong> 个切片</span>
          <el-tag
            v-if="activeKb?.id === kb.id"
            size="small"
            type="primary"
            effect="light"
            class="active-pill"
          >
            当前选中
          </el-tag>
        </div>
      </div>
    </div>

    <!-- 文档列表与解析队列 -->
    <div class="kp-card doc-panel">
      <div class="doc-panel-header">
        <div class="panel-title-wrap">
          <span class="panel-title">
            {{ activeKb ? `${activeKb.name} · 文档列表` : '请先选择或创建知识库' }}
          </span>
          <el-tag v-if="polling" size="small" type="warning" effect="light">
            自动刷新解析状态中…
          </el-tag>
        </div>
        <div class="doc-toolbar">
          <el-input
            v-model="docKeyword"
            placeholder="搜索文件名"
            prefix-icon="Search"
            clearable
            size="small"
            style="width: 190px"
            @clear="handleDocSearch"
            @keyup.enter="handleDocSearch"
          />
          <el-select
            v-model="docStatus"
            placeholder="全部状态"
            clearable
            size="small"
            style="width: 130px"
            @change="handleDocSearch"
          >
            <el-option label="待解析" value="PENDING" />
            <el-option label="解析中" value="PROCESSING" />
            <el-option label="已完成" value="COMPLETED" />
            <el-option label="解析失败" value="FAILED" />
          </el-select>
          <el-button size="small" icon="Refresh" @click="refreshAll">刷新</el-button>
        </div>
      </div>

      <div v-if="activeKb" class="table-scroll">
        <el-table
          v-loading="docLoading"
          :data="docList"
          stripe
          style="width: 100%"
        >
          <el-table-column label="文档名称" min-width="150" align="left">
            <template #default="{ row }">
              <div class="file-cell">
                <span class="file-badge" :class="`type-${row.fileType}`">
                  {{ row.fileType.toUpperCase() }}
                </span>
                <span class="file-name" :title="row.fileName">{{ row.fileName }}</span>
              </div>
            </template>
          </el-table-column>
          <el-table-column v-if="!isCompactTable" label="大小" width="74" align="center">
            <template #default="{ row }">{{ formatSize(row.fileSize) }}</template>
          </el-table-column>
          <el-table-column label="解析状态" width="84" align="center">
            <template #default="{ row }">
              <el-tooltip
                v-if="row.parseStatus === 'FAILED' && row.errorMsg"
                :content="row.errorMsg"
                placement="top"
              >
                <el-tag type="danger" size="small" effect="light">解析失败</el-tag>
              </el-tooltip>
              <el-tag
                v-else-if="row.parseStatus === 'COMPLETED'"
                type="success"
                size="small"
                effect="light"
              >
                已完成
              </el-tag>
              <el-tag
                v-else-if="row.parseStatus === 'PROCESSING'"
                type="primary"
                size="small"
                effect="light"
              >
                解析中…
              </el-tag>
              <el-tag v-else type="info" size="small" effect="light">待解析</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="chunkCount" label="切片数" width="78" align="center" />
          <el-table-column v-if="!isCompactTable" label="上传时间" width="136" align="center">
            <template #default="{ row }">{{ formatDate(row.createdAt) }}</template>
          </el-table-column>
          <el-table-column label="操作" width="232" align="center">
            <template #default="{ row }">
              <div class="action-btns">
                <el-button
                  link
                  type="primary"
                  size="small"
                  :disabled="row.parseStatus !== 'COMPLETED'"
                  @click="openChunkDrawer(row)"
                >
                  切片预览
                </el-button>
                <el-button link size="small" @click="handleDownload(row)">下载</el-button>
                <el-button link type="warning" size="small" @click="handleReparse(row)">重解析</el-button>
                <el-button link type="danger" size="small" @click="handleDeleteDoc(row)">删除</el-button>
              </div>
            </template>
          </el-table-column>
        </el-table>
      </div>
      <el-empty v-else description="暂无知识库，请点击右上角「新建知识库」" :image-size="88" />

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

    <!-- 新建/编辑知识库弹窗 -->
    <el-dialog
      v-model="kbDialogVisible"
      :title="kbForm.id ? '编辑知识库' : '新建知识库'"
      width="460px"
    >
      <el-form ref="kbFormRef" :model="kbForm" :rules="kbRules" label-position="top">
        <el-form-item label="知识库名称" prop="name">
          <el-input v-model="kbForm.name" placeholder="例如：产品售后 FAQ 库" maxlength="100" />
        </el-form-item>
        <el-form-item label="图标">
          <el-radio-group v-model="kbForm.icon" class="icon-radio-group">
            <el-radio-button value="Notebook">手册</el-radio-button>
            <el-radio-button value="Cpu">研发</el-radio-button>
            <el-radio-button value="User">人事</el-radio-button>
            <el-radio-button value="Wallet">财务</el-radio-button>
            <el-radio-button value="Lock">合规</el-radio-button>
            <el-radio-button value="Folder">通用</el-radio-button>
            <el-radio-button value="Document">文档</el-radio-button>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="可见范围">
          <el-radio-group v-model="kbForm.visibility">
            <el-radio-button value="PUBLIC">全员可见</el-radio-button>
            <el-radio-button value="DEPARTMENT">指定部门</el-radio-button>
            <el-radio-button value="ADMIN_ONLY">仅管理员</el-radio-button>
          </el-radio-group>
        </el-form-item>
        <el-form-item
          v-if="kbForm.visibility === 'DEPARTMENT'"
          label="授权部门"
          prop="allowedDepartments"
        >
          <el-select
            v-model="kbForm.allowedDepartments"
            multiple
            placeholder="请选择允许访问的部门"
            style="width: 100%"
          >
            <el-option v-for="dept in departments" :key="dept" :label="dept" :value="dept" />
          </el-select>
        </el-form-item>
        <el-form-item label="简介描述" prop="description">
          <el-input
            v-model="kbForm.description"
            type="textarea"
            :rows="3"
            placeholder="简要说明该知识库包含哪些企业资料"
            maxlength="500"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="kbDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="kbSaving" @click="handleSaveKb">保存</el-button>
      </template>
    </el-dialog>

    <!-- 上传文档弹窗 -->
    <el-dialog
      v-model="uploadDialogVisible"
      :title="`上传文档至「${activeKb?.name || ''}」`"
      width="520px"
      :close-on-click-modal="!uploading"
    >
      <el-upload
        drag
        multiple
        :auto-upload="false"
        :file-list="pendingFiles"
        accept=".pdf,.docx,.md,.txt"
        :on-change="handleFileChange"
        :on-remove="handleFileRemove"
      >
        <el-icon class="el-icon--upload"><UploadFilled /></el-icon>
        <div class="el-upload__text">
          拖拽文件到此处，或 <em>点击选择文件</em>
        </div>
        <template #tip>
          <div class="el-upload__tip">
            支持 PDF、Word(.docx)、Markdown(.md)、TXT，单文件上限 50MB；上传后将自动异步切片并写入 Redis Stack 向量库
          </div>
        </template>
      </el-upload>
      <template #footer>
        <el-button :disabled="uploading" @click="uploadDialogVisible = false">取消</el-button>
        <el-button
          type="primary"
          :loading="uploading"
          :disabled="pendingFiles.length === 0"
          @click="handleConfirmUpload"
        >
          开始上传 ({{ pendingFiles.length }})
        </el-button>
      </template>
    </el-dialog>

    <!-- 切片可视化预览抽屉 -->
    <el-drawer
      v-model="chunkDrawerVisible"
      :title="`切片预览 · ${chunkTargetDoc?.fileName || ''}`"
      size="620px"
    >
      <div class="chunk-drawer-body">
        <div class="chunk-toolbar">
          <el-input
            v-model="chunkKeyword"
            placeholder="在切片中检索关键词"
            prefix-icon="Search"
            clearable
            size="small"
            @clear="fetchChunks"
            @keyup.enter="fetchChunks"
          />
          <el-tag type="primary" effect="light" size="small">共 {{ chunkList.length }} 个切片</el-tag>
        </div>

        <div v-loading="chunkLoading" class="chunk-list">
          <div v-for="chunk in chunkList" :key="chunk.id" class="chunk-card">
            <div class="chunk-meta">
              <span class="chunk-index">Chunk #{{ chunk.chunkIndex }}</span>
              <div class="chunk-meta-right">
                <span class="chunk-chars">{{ chunk.charCount }} 字符</span>
                <el-tooltip :content="`Vector ID: ${chunk.vectorId}`" placement="top">
                  <span class="chunk-vec">{{ chunk.vectorId ? chunk.vectorId.slice(0, 8) : '-' }}</span>
                </el-tooltip>
              </div>
            </div>
            <pre class="chunk-content">{{ chunk.content }}</pre>
          </div>
          <el-empty v-if="!chunkLoading && chunkList.length === 0" description="暂无匹配切片" :image-size="72" />
        </div>
      </div>
    </el-drawer>
  </div>
</template>

<script setup lang="ts">
import { onMounted, onUnmounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules, type UploadFile } from 'element-plus'
import { getDepartmentsApi } from '@/api/auth'
import {
  createKbApi,
  deleteDocApi,
  deleteKbApi,
  downloadDocApi,
  listChunksApi,
  listKbApi,
  pageDocsApi,
  reparseDocApi,
  updateKbApi,
  uploadDocApi,
  type KbBase,
  type KbDocChunk,
  type KbDocument,
  type KbVisibility
} from '@/api/kb'

const kbLoading = ref(false)
const kbList = ref<KbBase[]>([])
const activeKb = ref<KbBase | null>(null)

const docLoading = ref(false)
const docList = ref<KbDocument[]>([])
const docKeyword = ref('')
const docStatus = ref('')
const docPageNum = ref(1)
const docPageSize = ref(10)
const docTotal = ref(0)

const polling = ref(false)
let pollTimer: number | null = null

const departments = ref<string[]>(['研发部', '行政部', '人事部', '财务部'])
const kbDialogVisible = ref(false)
const kbSaving = ref(false)
const kbFormRef = ref<FormInstance>()
const kbForm = reactive({
  id: 0,
  name: '',
  description: '',
  icon: 'Folder',
  visibility: 'PUBLIC' as KbVisibility,
  allowedDepartments: [] as string[]
})
const kbRules: FormRules = {
  name: [{ required: true, message: '请输入知识库名称', trigger: 'blur' }]
}

const uploadDialogVisible = ref(false)
const uploading = ref(false)
const pendingFiles = ref<UploadFile[]>([])

const chunkDrawerVisible = ref(false)
const chunkLoading = ref(false)
const chunkTargetDoc = ref<KbDocument | null>(null)
const chunkKeyword = ref('')
const chunkList = ref<KbDocChunk[]>([])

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

function stopPolling() {
  if (pollTimer !== null) {
    window.clearInterval(pollTimer)
    pollTimer = null
  }
  polling.value = false
}

function syncPolling() {
  const hasRunning = docList.value.some(
    (d) => d.parseStatus === 'PENDING' || d.parseStatus === 'PROCESSING'
  )
  if (hasRunning && pollTimer === null) {
    polling.value = true
    pollTimer = window.setInterval(async () => {
      await fetchDocs(true)
      await fetchKbs(false)
    }, 2500)
  } else if (!hasRunning && pollTimer !== null) {
    stopPolling()
  }
}

async function fetchKbs(selectFirstIfEmpty = true) {
  kbLoading.value = selectFirstIfEmpty
  try {
    const res = await listKbApi()
    kbList.value = res.data
    if (activeKb.value) {
      const updated = kbList.value.find((k) => k.id === activeKb.value?.id)
      activeKb.value = updated || kbList.value[0] || null
    } else if (selectFirstIfEmpty && kbList.value.length > 0) {
      activeKb.value = kbList.value[0]
    }
  } finally {
    kbLoading.value = false
  }
}

async function fetchDocs(silent = false) {
  if (!activeKb.value) {
    docList.value = []
    docTotal.value = 0
    return
  }
  if (!silent) docLoading.value = true
  try {
    const res = await pageDocsApi(activeKb.value.id, {
      pageNum: docPageNum.value,
      pageSize: docPageSize.value,
      keyword: docKeyword.value || undefined,
      parseStatus: docStatus.value || undefined
    })
    docList.value = res.data.records
    docTotal.value = res.data.total
    syncPolling()
  } finally {
    if (!silent) docLoading.value = false
  }
}

async function refreshAll() {
  await fetchKbs(false)
  await fetchDocs()
}

function selectKb(kb: KbBase) {
  if (activeKb.value?.id === kb.id) return
  stopPolling()
  activeKb.value = kb
  docPageNum.value = 1
  fetchDocs()
}

function handleDocSearch() {
  docPageNum.value = 1
  fetchDocs()
}

function openCreateKb() {
  kbForm.id = 0
  kbForm.name = ''
  kbForm.description = ''
  kbForm.icon = 'Folder'
  kbForm.visibility = 'PUBLIC'
  kbForm.allowedDepartments = []
  kbDialogVisible.value = true
}

function openEditKb(kb: KbBase) {
  kbForm.id = kb.id
  kbForm.name = kb.name
  kbForm.description = kb.description || ''
  kbForm.icon = resolveIcon(kb.icon)
  kbForm.visibility = kb.visibility || 'PUBLIC'
  kbForm.allowedDepartments = [...(kb.allowedDepartments || [])]
  kbDialogVisible.value = true
}

async function handleSaveKb() {
  if (!kbFormRef.value) return
  const valid = await kbFormRef.value.validate().catch(() => false)
  if (!valid) return
  if (kbForm.visibility === 'DEPARTMENT' && kbForm.allowedDepartments.length === 0) {
    ElMessage.warning('指定部门可见时，请至少选择一个授权部门')
    return
  }
  kbSaving.value = true
  try {
    const payload = {
      name: kbForm.name,
      description: kbForm.description,
      icon: kbForm.icon,
      visibility: kbForm.visibility,
      allowedDepartments: kbForm.visibility === 'DEPARTMENT' ? kbForm.allowedDepartments : []
    }
    if (kbForm.id) {
      await updateKbApi(kbForm.id, payload)
      ElMessage.success('知识库已更新')
    } else {
      const res = await createKbApi(payload)
      activeKb.value = res.data
      ElMessage.success('知识库创建成功')
    }
    kbDialogVisible.value = false
    await fetchKbs(false)
    await fetchDocs()
  } finally {
    kbSaving.value = false
  }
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

async function handleDeleteKb(kb: KbBase) {
  await ElMessageBox.confirm(
    `确定删除知识库「${kb.name}」吗？其中的全部文档、切片和向量索引都会被清理。`,
    '删除确认',
    { type: 'warning', confirmButtonText: '确认删除', cancelButtonText: '取消' }
  )
  await deleteKbApi(kb.id)
  ElMessage.success('知识库已删除')
  if (activeKb.value?.id === kb.id) {
    activeKb.value = null
  }
  await fetchKbs(true)
  await fetchDocs()
}

function openUploadDialog() {
  pendingFiles.value = []
  uploadDialogVisible.value = true
}

function handleFileChange(_file: UploadFile, files: UploadFile[]) {
  pendingFiles.value = files
}

function handleFileRemove(_file: UploadFile, files: UploadFile[]) {
  pendingFiles.value = files
}

async function handleConfirmUpload() {
  if (!activeKb.value || pendingFiles.value.length === 0) return
  uploading.value = true
  let successCount = 0
  try {
    for (const item of pendingFiles.value) {
      if (!item.raw) continue
      await uploadDocApi(activeKb.value.id, item.raw)
      successCount++
    }
    ElMessage.success(`已上传 ${successCount} 篇文档，正在后台异步解析切片`)
    uploadDialogVisible.value = false
    pendingFiles.value = []
    docPageNum.value = 1
    await fetchKbs(false)
    await fetchDocs()
  } finally {
    uploading.value = false
  }
}

async function handleReparse(doc: KbDocument) {
  await reparseDocApi(doc.id)
  ElMessage.success(`已提交重新解析：${doc.fileName}`)
  await fetchDocs()
}

async function handleDeleteDoc(doc: KbDocument) {
  await ElMessageBox.confirm(
    `确定删除文档「${doc.fileName}」吗？将同步移除 MinIO 原文件与向量索引。`,
    '删除确认',
    { type: 'warning', confirmButtonText: '确认删除', cancelButtonText: '取消' }
  )
  await deleteDocApi(doc.id)
  ElMessage.success('文档已删除')
  await fetchKbs(false)
  await fetchDocs()
}

async function handleDownload(doc: KbDocument) {
  try {
    await downloadDocApi(doc.id, doc.fileName)
  } catch {
    ElMessage.error('下载失败，请检查 MinIO 服务状态')
  }
}

async function openChunkDrawer(doc: KbDocument) {
  chunkTargetDoc.value = doc
  chunkKeyword.value = ''
  chunkDrawerVisible.value = true
  await fetchChunks()
}

async function fetchChunks() {
  if (!chunkTargetDoc.value) return
  chunkLoading.value = true
  try {
    const res = await listChunksApi(chunkTargetDoc.value.id, chunkKeyword.value || undefined)
    chunkList.value = res.data
  } finally {
    chunkLoading.value = false
  }
}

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
  getDepartmentsApi()
    .then((res) => {
      if (Array.isArray(res.data) && res.data.length > 0) {
        departments.value = res.data
      }
    })
    .catch(() => {})
  await fetchKbs(true)
  await fetchDocs()
})

onUnmounted(() => {
  window.removeEventListener('resize', syncCompactTable)
  stopPolling()
})
</script>

<style scoped>
.header-actions {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-shrink: 0;
  flex-wrap: wrap;
}

.kb-title-row {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 8px;
}

.table-scroll {
  width: 100%;
  overflow-x: auto;
}

.kb-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(290px, 1fr));
  gap: 16px;
  margin-bottom: 20px;
}

.kb-card {
  padding: 18px 20px;
  cursor: pointer;
  transition: all 0.16s ease;
}

.kb-card:hover {
  transform: translateY(-2px);
  box-shadow: var(--kp-shadow-md);
}

.kb-card.is-selected {
  border-color: var(--kp-primary);
  box-shadow: 0 0 0 2px rgba(37, 99, 235, 0.12);
}

.kb-card-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
}

.kb-icon {
  width: 38px;
  height: 38px;
  border-radius: 10px;
  background: var(--kp-primary-soft);
  color: var(--kp-primary);
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 19px;
}

.kb-card-actions {
  display: flex;
  gap: 2px;
}

.kb-name {
  margin: 0 0 6px;
  font-size: 15px;
  font-weight: 600;
  color: var(--kp-text-primary);
}

.kb-desc {
  margin: 0 0 14px;
  font-size: 12.5px;
  line-height: 1.55;
  color: var(--kp-text-secondary);
  min-height: 38px;
}

.kb-stats {
  font-size: 12px;
  color: var(--kp-text-muted);
  display: flex;
  align-items: center;
  gap: 6px;
}

.kb-stats strong {
  color: var(--kp-text-primary);
}

.active-pill {
  margin-left: auto;
}

.doc-panel {
  padding: 20px;
  min-width: 0;
  max-width: 100%;
  overflow: hidden;
}

.doc-panel-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 14px;
  flex-wrap: wrap;
}

.panel-title-wrap {
  display: flex;
  align-items: center;
  gap: 10px;
}

.panel-title {
  font-size: 15px;
  font-weight: 600;
  color: var(--kp-text-primary);
}

.doc-toolbar {
  display: flex;
  align-items: center;
  gap: 8px;
}

.file-cell {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.file-badge {
  flex-shrink: 0;
  font-size: 10px;
  font-weight: 700;
  padding: 2px 6px;
  border-radius: 5px;
  background: #f1f5f9;
  color: #475569;
}

.file-badge.type-pdf {
  background: #fee2e2;
  color: #dc2626;
}

.file-badge.type-docx {
  background: #dbeafe;
  color: #1d4ed8;
}

.file-badge.type-md {
  background: #dcfce7;
  color: #15803d;
}

.file-name {
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.pagination-wrap {
  display: flex;
  justify-content: flex-end;
  margin-top: 14px;
}

.action-btns {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  flex-wrap: nowrap;
  white-space: nowrap;
}

.action-btns :deep(.el-button) {
  margin-left: 0;
  padding: 2px 3px;
}

.chunk-drawer-body {
  display: flex;
  flex-direction: column;
  height: 100%;
  gap: 12px;
}

.chunk-toolbar {
  display: flex;
  align-items: center;
  gap: 10px;
}

.chunk-list {
  flex: 1;
  overflow-y: auto;
  display: flex;
  flex-direction: column;
  gap: 12px;
  padding-right: 4px;
}

.chunk-card {
  border: 1px solid var(--kp-border);
  border-radius: 10px;
  background: var(--kp-canvas);
  padding: 12px 14px;
}

.chunk-meta {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 8px;
}

.chunk-index {
  font-size: 12px;
  font-weight: 700;
  color: var(--kp-primary);
}

.chunk-meta-right {
  display: flex;
  align-items: center;
  gap: 8px;
}

.chunk-chars {
  font-size: 11px;
  color: var(--kp-text-muted);
}

.chunk-vec {
  font-size: 11px;
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  background: #ffffff;
  border: 1px solid var(--kp-border);
  padding: 1px 6px;
  border-radius: 4px;
  color: var(--kp-text-secondary);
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
</style>
