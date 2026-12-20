<template>
  <div class="audit-page">
    <div class="page-header">
      <div>
        <h2>系统操作审计</h2>
        <p class="page-sub">追踪登录认证、账号管控、知识库变更与安全拦截日志</p>
      </div>
    </div>

    <div class="toolbar-card">
      <div class="toolbar-filters">
        <el-select v-model="filters.module" placeholder="全部模块" clearable style="width: 140px" @change="handleSearch">
          <el-option label="登录认证" value="AUTH" />
          <el-option label="人员管理" value="USER" />
          <el-option label="知识库" value="KB" />
          <el-option label="文档管理" value="DOC" />
          <el-option label="智能问答" value="CHAT" />
        </el-select>
        <el-select v-model="filters.success" placeholder="全部状态" clearable style="width: 130px" @change="handleSearch">
          <el-option label="成功" :value="1" />
          <el-option label="失败/拦截" :value="0" />
        </el-select>
        <el-input
          v-model="filters.keyword"
          placeholder="搜索操作人、行为详情或来源 IP..."
          clearable
          style="width: 260px"
          @keyup.enter="handleSearch"
          @clear="handleSearch"
        />
        <el-button type="primary" @click="handleSearch">查询</el-button>
        <el-button @click="resetFilters">重置</el-button>
      </div>
    </div>

    <div class="table-card">
      <div class="table-scroll">
        <el-table :data="records" v-loading="loading" stripe style="width: 100%">
          <el-table-column label="时间" width="140">
            <template #default="{ row }">{{ formatDateTime(row.createdAt) }}</template>
          </el-table-column>
          <el-table-column prop="username" label="操作人" width="108" show-overflow-tooltip>
            <template #default="{ row }">{{ row.username || '匿名' }}</template>
          </el-table-column>
          <el-table-column prop="module" label="模块" width="96">
            <template #default="{ row }">
              <el-tag size="small" effect="plain">{{ formatModule(row.module) }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column v-if="!isCompactTable" label="操作行为" width="148" show-overflow-tooltip>
            <template #default="{ row }">{{ formatAction(row.action) }}</template>
          </el-table-column>
          <el-table-column prop="detail" label="详情" min-width="180" show-overflow-tooltip />
          <el-table-column v-if="!isCompactTable" label="IP 地址" width="142" show-overflow-tooltip>
            <template #default="{ row }">{{ formatIp(row.ip) }}</template>
          </el-table-column>
          <el-table-column label="状态" width="76" align="center">
            <template #default="{ row }">
              <el-tag size="small" :type="row.success === 1 ? 'success' : 'danger'">
                {{ row.success === 1 ? '成功' : '失败' }}
              </el-tag>
            </template>
          </el-table-column>
        </el-table>
      </div>

      <div class="pagination-wrap">
        <el-pagination
          v-model:current-page="pageNum"
          v-model:page-size="pageSize"
          :total="total"
          :page-sizes="[15, 30, 50]"
          layout="total, sizes, prev, pager, next"
          @current-change="fetchLogs"
          @size-change="handleSearch"
        />
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { onMounted, onUnmounted, reactive, ref } from 'vue'
import { listAuditLogsApi, type AuditLogItem } from '@/api/audit'

const loading = ref(false)
const isCompactTable = ref(window.innerWidth <= 1024)
const records = ref<AuditLogItem[]>([])
const total = ref(0)
const pageNum = ref(1)
const pageSize = ref(15)

const filters = reactive({
  module: '',
  success: undefined as number | undefined,
  keyword: ''
})

function formatDateTime(val?: string) {
  if (!val) return '-'
  return val.replace('T', ' ').slice(0, 16)
}

function formatIp(ip?: string) {
  if (!ip) return '-'
  if (ip === '0:0:0:0:0:0:0:1' || ip === '::1' || ip === '127.0.0.1') {
    return '127.0.0.1 (本机)'
  }
  if (ip === 'internal') {
    return '系统内部'
  }
  return ip
}

const MODULE_LABELS: Record<string, string> = {
  AUTH: '登录认证',
  USER: '人员管理',
  KB: '知识库',
  DOC: '文档管理',
  CHAT: '智能问答'
}

const ACTION_LABELS: Record<string, string> = {
  LOGIN: '登录系统',
  LOGIN_FAIL: '登录拦截',
  LOGOUT: '退出登录',
  REGISTER: '注册账号',
  REGISTER_ADMIN_FAIL: '邀请码校验失败',
  CREATE_KB: '新建知识库',
  UPDATE_KB: '编辑知识库',
  DELETE_KB: '删除知识库',
  UPLOAD_DOC: '上传文档',
  REPARSE_DOC: '重新处理文档',
  DELETE_DOC: '删除文档',
  UPDATE_USER_STATUS: '调整账号状态',
  UPDATE_USER_DEPARTMENT: '调整所属部门',
  UPDATE_USER_ROLE: '变更系统角色',
  UPDATE_USER_JOB_TITLE: '调整员工职务',
  CREATE_USER: '新增员工账号',
  RESET_USER_PASSWORD: '重置员工密码',
  OVERWRITE_DOC: '覆盖更新文档',
  RESOLVE_FEEDBACK: '处理问答反馈',
  UPDATE_PROFILE: '更新个人资料',
  CHANGE_PASSWORD: '修改密码'
}

function formatModule(mod?: string) {
  if (!mod) return '-'
  return MODULE_LABELS[mod] || mod
}

function formatAction(action?: string) {
  if (!action) return '-'
  return ACTION_LABELS[action] || action
}

async function fetchLogs() {
  loading.value = true
  try {
    const res = await listAuditLogsApi({
      pageNum: pageNum.value,
      pageSize: pageSize.value,
      module: filters.module || undefined,
      success: filters.success,
      keyword: filters.keyword.trim() || undefined
    })
    records.value = res.data.records
    total.value = res.data.total
  } finally {
    loading.value = false
  }
}

function handleSearch() {
  pageNum.value = 1
  fetchLogs()
}

function resetFilters() {
  filters.module = ''
  filters.success = undefined
  filters.keyword = ''
  handleSearch()
}

function updateCompactState() {
  isCompactTable.value = window.innerWidth <= 1024
}

onMounted(() => {
  updateCompactState()
  window.addEventListener('resize', updateCompactState)
  fetchLogs()
})

onUnmounted(() => {
  window.removeEventListener('resize', updateCompactState)
})
</script>

<style scoped>
.audit-page {
  height: 100%;
  overflow-y: auto;
  overflow-x: hidden;
  min-width: 0;
  max-width: 100%;
  padding: 20px 24px 28px;
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.audit-page > * {
  flex-shrink: 0;
}

.page-header h2 {
  margin: 0;
  font-size: 20px;
  color: var(--kp-text-primary);
}

.page-sub {
  margin: 4px 0 0;
  font-size: 13px;
  color: var(--kp-text-secondary);
}

.toolbar-card,
.table-card {
  background: var(--kp-surface);
  border: 1px solid var(--kp-border);
  border-radius: 12px;
  padding: 14px 16px;
  min-width: 0;
  max-width: 100%;
}

.table-card {
  overflow: hidden;
}

.toolbar-filters {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
}

.table-scroll {
  width: 100%;
  max-width: 100%;
  overflow-x: auto;
}

.pagination-wrap {
  margin-top: 14px;
  display: flex;
  justify-content: flex-end;
}
</style>
