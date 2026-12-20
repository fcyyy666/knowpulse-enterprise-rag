<template>
  <div class="kp-page">
    <div class="kp-page-header">
      <div>
        <h1 class="kp-page-title">用户管理</h1>
        <p class="kp-page-subtitle">管理员工工号、部门职务、账号启用状态与系统角色权限</p>
      </div>
      <div class="toolbar">
        <el-select
          v-model="selectedDept"
          placeholder="全部部门"
          clearable
          style="width: 136px"
          @change="handleSearch"
        >
          <el-option label="系统管理" value="系统管理" />
          <el-option v-for="dept in departments" :key="dept" :label="dept" :value="dept" />
        </el-select>
        <el-input
          v-model="keyword"
          placeholder="搜索工号 / 姓名 / 职务 / 邮箱"
          prefix-icon="Search"
          clearable
          class="search-input"
          @clear="handleSearch"
          @keyup.enter="handleSearch"
        />
        <el-button type="primary" icon="Search" @click="handleSearch">查询</el-button>
        <el-button type="success" icon="Plus" @click="openCreateDialog">新增员工</el-button>
      </div>
    </div>

    <!-- 团队成员概览条 -->
    <div class="kp-card member-strip">
      <div class="member-stat-item">
        <span class="member-stat-label">全部成员</span>
        <span class="member-stat-value">{{ memberStats.total }} 人</span>
      </div>
      <div class="member-stat-divider" />
      <div class="member-stat-item">
        <span class="member-stat-label">系统管理员</span>
        <span class="member-stat-value is-primary">{{ memberStats.admins }} 人</span>
      </div>
      <div class="member-stat-divider" />
      <div class="member-stat-item">
        <span class="member-stat-label">正常启用</span>
        <span class="member-stat-value is-success">{{ memberStats.enabled }} 人</span>
      </div>
      <div class="member-stat-divider" />
      <div class="member-stat-item">
        <span class="member-stat-label">已停用</span>
        <span class="member-stat-value" :class="{ 'is-muted': memberStats.disabled === 0, 'is-danger': memberStats.disabled > 0 }">
          {{ memberStats.disabled }} 人
        </span>
      </div>
    </div>

    <div class="kp-card table-card">
      <div class="table-scroll">
        <el-table :data="tableData" v-loading="loading" stripe class="users-table" style="width: 100%">
          <!-- 宽屏：工号独立成列，形成对齐纵线 -->
          <el-table-column v-if="!isCompactTable" label="工号" width="104" align="center">
            <template #default="{ row }">
              <span class="emp-no-pill">{{ row.employeeNo || `KP-${1000 + row.id}` }}</span>
            </template>
          </el-table-column>

          <el-table-column label="员工" :min-width="isCompactTable ? 205 : 160">
            <template #default="{ row }">
              <div class="user-cell">
                <UserAvatar :avatar-id="loadUserAvatarId(row.username, row.role)" :size="36" />
                <div class="user-cell-meta">
                  <div class="user-cell-top">
                    <span class="user-realname">{{ row.nickname }}</span>
                  </div>
                  <div class="user-cell-sub">
                    <template v-if="isCompactTable">
                      <span class="emp-no-inline">{{ row.employeeNo || `KP-${1000 + row.id}` }}</span>
                      <span>· {{ row.username }}</span>
                    </template>
                    <template v-else>@{{ row.username }}</template>
                  </div>
                  <div v-if="isCompactTable && row.email" class="user-cell-email" :title="row.email">
                    {{ row.email }}
                  </div>
                </div>
              </div>
            </template>
          </el-table-column>

          <!-- 宽屏：所属部门（管理员徽章与下拉框严格同宽同高） -->
          <el-table-column v-if="!isCompactTable" label="所属部门" width="136" align="center">
            <template #default="{ row }">
              <span v-if="row.role === 'ADMIN'" class="admin-dept-badge">
                {{ row.department || '系统管理' }}
              </span>
              <el-select
                v-else
                :model-value="row.department || '行政部'"
                size="small"
                style="width: 112px"
                @change="(val: string) => handleChangeDept(row, val)"
              >
                <el-option v-for="dept in departments" :key="dept" :label="dept" :value="dept" />
              </el-select>
            </template>
          </el-table-column>

          <!-- 宽屏：职务（悬停行时编辑笔清晰显现） -->
          <el-table-column v-if="!isCompactTable" label="职务" min-width="144">
            <template #default="{ row }">
              <div class="job-title-row">
                <span class="job-title-text is-wide" :title="row.jobTitle">{{ row.jobTitle || '未设职务' }}</span>
                <button
                  type="button"
                  class="inline-icon-btn"
                  title="修改职务"
                  @click="handleEditJobTitle(row)"
                >
                  <el-icon><EditPen /></el-icon>
                </button>
              </div>
            </template>
          </el-table-column>

          <!-- 宽屏：企业邮箱（居中承接身份与治理，支持悬停一键复制） -->
          <el-table-column v-if="!isCompactTable" label="企业邮箱" min-width="202">
            <template #default="{ row }">
              <div v-if="row.email" class="email-cell">
                <span class="email-text" :title="row.email">{{ row.email }}</span>
                <button
                  type="button"
                  class="inline-icon-btn"
                  title="复制邮箱"
                  @click="copyEmail(row.email)"
                >
                  <el-icon><CopyDocument /></el-icon>
                </button>
              </div>
              <span v-else class="email-empty">未绑定</span>
            </template>
          </el-table-column>

          <!-- 半屏：合并部门与职务 -->
          <el-table-column v-if="isCompactTable" label="部门与职务" width="176">
            <template #default="{ row }">
              <div class="dept-job-cell">
                <span v-if="row.role === 'ADMIN'" class="admin-dept-badge">
                  {{ row.department || '系统管理' }}
                </span>
                <el-select
                  v-else
                  :model-value="row.department || '行政部'"
                  size="small"
                  style="width: 112px"
                  @change="(val: string) => handleChangeDept(row, val)"
                >
                  <el-option v-for="dept in departments" :key="dept" :label="dept" :value="dept" />
                </el-select>
                <div class="job-title-row">
                  <span class="job-title-text" :title="row.jobTitle">{{ row.jobTitle || '未设职务' }}</span>
                  <button
                    type="button"
                    class="inline-icon-btn"
                    title="修改职务"
                    @click="handleEditJobTitle(row)"
                  >
                    <el-icon><EditPen /></el-icon>
                  </button>
                </div>
              </div>
            </template>
          </el-table-column>

          <el-table-column label="角色" :width="isCompactTable ? 90 : 94" align="center">
            <template #default="{ row }">
              <el-tag :type="row.role === 'ADMIN' ? 'primary' : 'info'" size="small" effect="light">
                {{ row.role === 'ADMIN' ? '管理员' : '普通员工' }}
              </el-tag>
            </template>
          </el-table-column>

          <el-table-column label="状态" :width="isCompactTable ? 84 : 86" align="center">
            <template #default="{ row }">
              <el-switch
                :model-value="row.status === 1"
                :disabled="row.id === userStore.userInfo?.id"
                inline-prompt
                active-text="启用"
                inactive-text="禁用"
                @change="(val: string | number | boolean) => handleToggleStatus(row, Boolean(val))"
              />
            </template>
          </el-table-column>

          <el-table-column v-if="!isMediumTable" label="加入时间" width="138" align="center">
            <template #default="{ row }">
              <span class="join-time">{{ formatDate(row.createdAt) }}</span>
            </template>
          </el-table-column>

          <el-table-column label="操作" :width="isCompactTable ? 152 : 168" align="center">
            <template #default="{ row }">
              <span v-if="row.id === userStore.userInfo?.id" class="self-tip">当前账号</span>
              <div v-else class="op-btn-group">
                <el-button
                  v-if="row.role !== 'ADMIN'"
                  link
                  type="primary"
                  size="small"
                  @click="handleToggleRole(row, 'ADMIN')"
                >
                  设为管理员
                </el-button>
                <el-button
                  v-else
                  link
                  type="warning"
                  size="small"
                  @click="handleToggleRole(row, 'USER')"
                >
                  降为员工
                </el-button>
                <el-button
                  link
                  type="info"
                  size="small"
                  @click="handleResetPassword(row)"
                >
                  重置密码
                </el-button>
              </div>
            </template>
          </el-table-column>
        </el-table>
      </div>

      <div class="pagination-wrap">
        <el-pagination
          v-model:current-page="pageNum"
          v-model:page-size="pageSize"
          :total="total"
          :page-sizes="[10, 20, 50]"
          layout="total, sizes, prev, pager, next"
          @current-change="fetchUsers"
          @size-change="handleSizeChange"
        />
      </div>
    </div>

    <!-- 降为普通员工：选择目标归属部门 -->
    <el-dialog v-model="demoteDialogVisible" title="降为普通员工" width="400px" align-center>
      <p class="demote-tip">
        确定将管理员「<strong>{{ demoteTarget?.nickname }} ({{ demoteTarget?.employeeNo || demoteTarget?.username }})</strong>」降为普通员工吗？变更后该用户需重新登录以刷新权限。
      </p>
      <el-form label-position="top">
        <el-form-item label="分配归属部门" required>
          <el-select v-model="demoteDepartment" style="width: 100%" placeholder="请选择归属部门">
            <el-option v-for="dept in departments" :key="dept" :label="dept" :value="dept" />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="demoteDialogVisible = false">取消</el-button>
        <el-button type="warning" :loading="demoteSaving" @click="confirmDemote">确认降级</el-button>
      </template>
    </el-dialog>

    <!-- 管理员新增员工弹窗 -->
    <el-dialog v-model="createDialogVisible" title="新增企业员工账号" width="480px" align-center>
      <el-form ref="createFormRef" :model="createForm" :rules="createRules" label-position="top">
        <div class="create-row-2">
          <el-form-item label="登录账号" prop="username">
            <el-input v-model="createForm.username" placeholder="3~32 位字母/数字/下划线" maxlength="32" />
          </el-form-item>
          <el-form-item label="真实姓名" prop="nickname">
            <el-input v-model="createForm.nickname" placeholder="请输入员工姓名" maxlength="64" />
          </el-form-item>
        </div>
        <div class="create-row-2">
          <el-form-item label="系统角色" prop="role">
            <el-select v-model="createForm.role" style="width: 100%">
              <el-option label="普通员工" value="USER" />
              <el-option label="系统管理员" value="ADMIN" />
            </el-select>
          </el-form-item>
          <el-form-item label="所属部门" prop="department">
            <el-select
              v-model="createForm.department"
              :disabled="createForm.role === 'ADMIN'"
              :placeholder="createForm.role === 'ADMIN' ? '系统管理' : '选择部门'"
              style="width: 100%"
            >
              <el-option v-if="createForm.role === 'ADMIN'" label="系统管理" value="系统管理" />
              <el-option v-for="dept in departments" :key="dept" :label="dept" :value="dept" />
            </el-select>
          </el-form-item>
        </div>
        <div class="create-row-2">
          <el-form-item label="职务（选填）" prop="jobTitle">
            <el-input v-model="createForm.jobTitle" placeholder="如：Java开发工程师" maxlength="64" />
          </el-form-item>
          <el-form-item label="企业邮箱（选填）" prop="email">
            <el-input v-model="createForm.email" placeholder="name@knowpulse.local" maxlength="128" />
          </el-form-item>
        </div>
        <el-form-item label="初始登录密码" prop="password">
          <el-input
            v-model="createForm.password"
            type="password"
            show-password
            placeholder="6~64 位，须同时包含字母和数字"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="createDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="createSaving" @click="submitCreateUser">确认创建</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onMounted, onUnmounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import {
  createUserApi,
  getDepartmentsApi,
  listUsersApi,
  resetUserPasswordApi,
  updateUserDepartmentApi,
  updateUserJobTitleApi,
  updateUserRoleApi,
  updateUserStatusApi,
  type UserInfo
} from '@/api/auth'
import { useUserStore } from '@/stores/user'
import UserAvatar from '@/components/UserAvatar.vue'
import { loadUserAvatarId } from '@/constants/avatars'

const userStore = useUserStore()
const loading = ref(false)
const isCompactTable = ref(window.innerWidth <= 1080)
const isMediumTable = ref(window.innerWidth <= 1400)
const keyword = ref('')
const selectedDept = ref('')
const departments = ref<string[]>(['研发部', '行政部', '人事部', '财务部'])
const pageNum = ref(1)
const pageSize = ref(10)
const total = ref(0)
const tableData = ref<UserInfo[]>([])

const memberStats = reactive({
  total: 0,
  admins: 0,
  enabled: 0,
  disabled: 0
})

const demoteDialogVisible = ref(false)
const demoteSaving = ref(false)
const demoteTarget = ref<UserInfo | null>(null)
const demoteDepartment = ref('行政部')

const createDialogVisible = ref(false)
const createSaving = ref(false)
const createFormRef = ref<FormInstance>()
const createForm = reactive({
  username: '',
  nickname: '',
  role: 'USER' as 'USER' | 'ADMIN',
  department: '研发部',
  jobTitle: '',
  email: '',
  password: ''
})

const createRules: FormRules = {
  username: [
    { required: true, message: '请输入登录账号', trigger: 'blur' },
    { min: 3, max: 32, message: '长度需在 3~32 位之间', trigger: 'blur' },
    { pattern: /^[A-Za-z0-9_]+$/, message: '仅支持字母、数字和下划线', trigger: 'blur' }
  ],
  nickname: [{ required: true, message: '请输入真实姓名', trigger: 'blur' }],
  email: [{ type: 'email', message: '邮箱格式不正确', trigger: 'blur' }],
  password: [
    { required: true, message: '请输入初始密码', trigger: 'blur' },
    {
      pattern: /^(?=.*[A-Za-z])(?=.*\d).{6,64}$/,
      message: '密码需包含字母和数字，长度 6~64 位',
      trigger: 'blur'
    }
  ]
}

function openCreateDialog() {
  createForm.username = ''
  createForm.nickname = ''
  createForm.role = 'USER'
  createForm.department = departments.value.includes('研发部') ? '研发部' : (departments.value[0] || '行政部')
  createForm.jobTitle = ''
  createForm.email = ''
  createForm.password = ''
  createDialogVisible.value = true
  createFormRef.value?.clearValidate()
}

async function submitCreateUser() {
  const valid = await createFormRef.value?.validate().catch(() => false)
  if (!valid) return
  createSaving.value = true
  try {
    const res = await createUserApi({
      username: createForm.username.trim(),
      nickname: createForm.nickname.trim(),
      role: createForm.role,
      department: createForm.role === 'ADMIN' ? '系统管理' : createForm.department,
      jobTitle: createForm.jobTitle.trim() || undefined,
      email: createForm.email.trim() || undefined,
      password: createForm.password
    })
    ElMessage.success(`已创建员工 ${res.data.nickname}（工号 ${res.data.employeeNo}）`)
    createDialogVisible.value = false
    await Promise.all([fetchUsers(), fetchMemberStats()])
  } finally {
    createSaving.value = false
  }
}

async function handleResetPassword(row: UserInfo) {
  try {
    const { value } = await ElMessageBox.prompt(
      `为「${row.nickname} (${row.employeeNo || row.username})」设置新的登录密码（生效后原登录会话将自动下线）：`,
      '重置员工密码',
      {
        inputPlaceholder: '6~64 位，须同时包含字母和数字',
        inputType: 'password',
        confirmButtonText: '确认重置',
        cancelButtonText: '取消',
        inputValidator: (val) =>
          val && /^(?=.*[A-Za-z])(?=.*\d).{6,64}$/.test(val)
            ? true
            : '密码长度需在 6~64 位之间，且同时包含字母和数字'
      }
    )
    await resetUserPasswordApi(row.id, value)
    ElMessage.success(`已重置 ${row.nickname} 的登录密码`)
  } catch {
    // 取消或校验失败
  }
}

async function fetchMemberStats() {
  try {
    const res = await listUsersApi({ pageNum: 1, pageSize: 200 })
    const list = res.data?.records || []
    memberStats.total = res.data?.total ?? list.length
    memberStats.admins = list.filter((u) => u.role === 'ADMIN').length
    memberStats.enabled = list.filter((u) => u.status === 1).length
    memberStats.disabled = list.filter((u) => u.status !== 1).length
  } catch {
    // 统计失败不影响主表
  }
}

async function fetchUsers() {
  loading.value = true
  try {
    const res = await listUsersApi({
      pageNum: pageNum.value,
      pageSize: pageSize.value,
      keyword: keyword.value || undefined,
      department: selectedDept.value || undefined
    })
    tableData.value = res.data.records
    total.value = res.data.total
  } finally {
    loading.value = false
  }
}

function handleSearch() {
  pageNum.value = 1
  fetchUsers()
}

function handleSizeChange() {
  pageNum.value = 1
  fetchUsers()
}

async function handleToggleStatus(row: UserInfo, enabled: boolean) {
  const newStatus = enabled ? 1 : 0
  await updateUserStatusApi(row.id, newStatus)
  row.status = newStatus
  ElMessage.success(`已${enabled ? '启用' : '禁用'}用户 ${row.nickname} (${row.username})`)
  fetchMemberStats()
}

async function handleChangeDept(row: UserInfo, newDept: string) {
  const oldDept = row.department
  if (oldDept === newDept) return
  try {
    await updateUserDepartmentApi(row.id, newDept)
    row.department = newDept
    ElMessage.success(`已将 ${row.nickname} 调整至「${newDept}」`)
  } catch {
    row.department = oldDept
  }
}

async function handleEditJobTitle(row: UserInfo) {
  try {
    const { value } = await ElMessageBox.prompt(`请设置「${row.nickname} (${row.username})」的职务：`, '调整职务', {
      inputValue: row.jobTitle || '',
      inputPlaceholder: '例如：高级Java开发工程师、财务经理',
      confirmButtonText: '保存',
      cancelButtonText: '取消',
      inputValidator: (val) => (val && val.trim().length > 0 && val.trim().length <= 64 ? true : '请输入 1~64 位职务名称')
    })
    const trimmed = value.trim()
    await updateUserJobTitleApi(row.id, trimmed)
    row.jobTitle = trimmed
    ElMessage.success(`已更新 ${row.nickname} 职务为「${trimmed}」`)
  } catch {
    // 取消或校验失败
  }
}

async function handleToggleRole(row: UserInfo, nextRole: 'ADMIN' | 'USER') {
  if (nextRole === 'USER') {
    demoteTarget.value = row
    demoteDepartment.value = departments.value.includes('行政部') ? '行政部' : (departments.value[0] || '行政部')
    demoteDialogVisible.value = true
    return
  }
  try {
    await ElMessageBox.confirm(
      `确定将「${row.nickname} (${row.employeeNo || row.username})」设为系统管理员吗？变更后该用户需重新登录以刷新权限。`,
      '角色权限变更确认',
      { type: 'warning', confirmButtonText: '确认变更', cancelButtonText: '取消' }
    )
    await updateUserRoleApi(row.id, 'ADMIN')
    ElMessage.success(`已将 ${row.nickname} 设为系统管理员`)
    await Promise.all([fetchUsers(), fetchMemberStats()])
  } catch {
    // 取消或请求失败
  }
}

async function confirmDemote() {
  if (!demoteTarget.value) return
  demoteSaving.value = true
  try {
    const targetDept = demoteDepartment.value || '行政部'
    await updateUserRoleApi(demoteTarget.value.id, 'USER', targetDept)
    ElMessage.success(`已将 ${demoteTarget.value.nickname} 降为普通员工（${targetDept}）`)
    demoteDialogVisible.value = false
    await Promise.all([fetchUsers(), fetchMemberStats()])
  } finally {
    demoteSaving.value = false
  }
}

function formatDate(val?: string) {
  if (!val) return '-'
  return val.replace('T', ' ').slice(0, 16)
}

async function copyEmail(email: string) {
  if (!email) return
  try {
    if (navigator.clipboard && window.isSecureContext) {
      await navigator.clipboard.writeText(email)
    } else {
      const textarea = document.createElement('textarea')
      textarea.value = email
      textarea.style.position = 'fixed'
      textarea.style.opacity = '0'
      document.body.appendChild(textarea)
      textarea.focus()
      textarea.select()
      document.execCommand('copy')
      document.body.removeChild(textarea)
    }
    ElMessage.success(`已复制邮箱：${email}`)
  } catch {
    ElMessage.warning('复制失败，请手动选中复制')
  }
}

function updateCompactState() {
  isCompactTable.value = window.innerWidth <= 1080
  isMediumTable.value = window.innerWidth <= 1400
}

onMounted(() => {
  updateCompactState()
  window.addEventListener('resize', updateCompactState)
  getDepartmentsApi()
    .then((res) => {
      if (Array.isArray(res.data) && res.data.length > 0) {
        departments.value = res.data
      }
    })
    .catch(() => {})
  fetchUsers()
  fetchMemberStats()
})

onUnmounted(() => {
  window.removeEventListener('resize', updateCompactState)
})
</script>

<style scoped>
.toolbar {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  flex-shrink: 0;
  gap: 10px;
}

.search-input {
  width: 245px;
}

@media (max-width: 1080px) {
  .toolbar {
    width: 100%;
  }

  .search-input {
    flex: 1;
    min-width: 180px;
    max-width: 300px;
  }
}

.member-strip {
  padding: 12px 22px;
  margin-bottom: 16px;
  display: flex;
  align-items: center;
  justify-content: space-around;
  gap: 16px;
}

.member-stat-item {
  display: flex;
  align-items: baseline;
  gap: 10px;
}

.member-stat-label {
  font-size: 13px;
  color: var(--kp-text-secondary);
}

.member-stat-value {
  font-size: 17px;
  font-weight: 700;
  color: var(--kp-text-primary);
}

.member-stat-value.is-primary {
  color: var(--kp-primary);
}

.member-stat-value.is-success {
  color: #16a34a;
}

.member-stat-value.is-danger {
  color: #dc2626;
}

.member-stat-value.is-muted {
  color: var(--kp-text-muted);
}

.member-stat-divider {
  width: 1px;
  height: 20px;
  background: var(--kp-border);
}

.table-card {
  padding: 16px 20px;
  min-width: 0;
  max-width: 100%;
  overflow: hidden;
}

.table-scroll {
  width: 100%;
  max-width: 100%;
  overflow-x: auto;
}

:deep(.users-table th.el-table__cell) {
  background: #f8fafc;
  color: var(--kp-text-secondary);
  font-weight: 600;
  font-size: 12.5px;
  height: 44px;
}

:deep(.users-table td.el-table__cell) {
  padding: 11px 0;
}

.user-cell {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
}

.user-cell-meta {
  min-width: 0;
  flex: 1;
}

.user-cell-top {
  display: flex;
  align-items: center;
  gap: 6px;
}

.user-realname {
  font-weight: 600;
  color: var(--kp-text-primary);
  font-size: 13.5px;
}

.emp-no-pill {
  display: inline-block;
  font-size: 11.5px;
  font-weight: 500;
  padding: 2px 8px;
  border-radius: 6px;
  background: #f8fafc;
  border: 1px solid var(--kp-border);
  color: var(--kp-text-secondary);
  font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
}

.emp-no-inline {
  font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
  color: var(--kp-text-secondary);
  margin-right: 4px;
}

.user-cell-sub {
  margin-top: 2px;
  font-size: 12px;
  color: var(--kp-text-muted);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.user-cell-email {
  margin-top: 2px;
  font-size: 11.5px;
  color: var(--kp-text-secondary);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.admin-dept-badge {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 112px;
  height: 24px;
  border-radius: 4px;
  font-size: 12px;
  font-weight: 500;
  color: var(--kp-primary);
  background: var(--kp-primary-soft);
  border: 1px solid rgba(37, 99, 235, 0.2);
}

.dept-job-cell {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 5px;
}

.job-title-row {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  max-width: 100%;
}

.job-title-text {
  font-size: 12px;
  color: var(--kp-text-secondary);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  max-width: 134px;
}

.job-title-text.is-wide {
  font-size: 13px;
  color: var(--kp-text-primary);
  max-width: 150px;
}

.email-cell {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  max-width: 100%;
}

.email-text {
  font-size: 12.5px;
  color: var(--kp-text-secondary);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  max-width: 185px;
}

.email-empty {
  font-size: 12px;
  color: var(--kp-text-muted);
}

.inline-icon-btn {
  border: none;
  background: transparent;
  padding: 3px;
  color: var(--kp-text-muted);
  opacity: 0.25;
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  flex-shrink: 0;
  border-radius: 4px;
  transition: opacity 0.15s ease, color 0.15s ease, background-color 0.15s ease;
}

:deep(.users-table .el-table__row:hover) .inline-icon-btn,
.inline-icon-btn:focus-visible {
  opacity: 1;
}

.inline-icon-btn:hover {
  color: var(--kp-primary);
  background: var(--kp-primary-soft);
}

.join-time {
  font-size: 12.5px;
  color: var(--kp-text-secondary);
  font-variant-numeric: tabular-nums;
}

.pagination-wrap {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
}

.self-tip {
  font-size: 12px;
  color: var(--kp-text-muted);
}

.op-btn-group {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
}

.create-row-2 {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 0 14px;
}

.demote-tip {
  margin: 0 0 14px;
  font-size: 13px;
  line-height: 1.6;
  color: var(--kp-text-secondary);
}

@media (max-width: 768px) {
  .member-strip {
    display: grid;
    grid-template-columns: repeat(2, 1fr);
    gap: 10px 14px;
  }

  .member-stat-divider {
    display: none;
  }
}
</style>
