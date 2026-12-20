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
          placeholder="搜索工号 / 账号 / 姓名 / 职务 / 邮箱"
          prefix-icon="Search"
          clearable
          class="search-input"
          @clear="handleSearch"
          @keyup.enter="handleSearch"
        />
        <el-button type="primary" icon="Search" @click="handleSearch">查询</el-button>
      </div>
    </div>

    <div class="kp-card table-card">
      <div class="table-scroll">
        <el-table :data="tableData" v-loading="loading" stripe style="width: 100%">
          <el-table-column label="员工信息" min-width="220">
            <template #default="{ row }">
              <div class="user-cell">
                <UserAvatar :avatar-id="loadUserAvatarId(row.username, row.role)" :size="36" />
                <div class="user-cell-meta">
                  <div class="user-cell-top">
                    <span class="user-realname">{{ row.nickname }}</span>
                    <span class="emp-no-pill">{{ row.employeeNo || `KP-${1000 + row.id}` }}</span>
                  </div>
                  <div class="user-cell-sub" :title="`${row.username} · ${row.email || '未设邮箱'}`">
                    {{ row.username }} · {{ row.email || '未设邮箱' }}
                  </div>
                </div>
              </div>
            </template>
          </el-table-column>

          <el-table-column label="部门与职务" width="182">
            <template #default="{ row }">
              <div class="dept-job-cell">
                <el-tag v-if="row.role === 'ADMIN'" size="small" type="primary" effect="plain">
                  {{ row.department || '系统管理' }}
                </el-tag>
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
                    class="job-edit-btn"
                    title="修改职务"
                    @click="handleEditJobTitle(row)"
                  >
                    <el-icon><EditPen /></el-icon>
                  </button>
                </div>
              </div>
            </template>
          </el-table-column>

          <el-table-column label="角色" width="96" align="center">
            <template #default="{ row }">
              <el-tag :type="row.role === 'ADMIN' ? 'primary' : 'info'" size="small" effect="light">
                {{ row.role === 'ADMIN' ? '管理员' : '普通员工' }}
              </el-tag>
            </template>
          </el-table-column>

          <el-table-column label="账号状态" width="88" align="center">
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

          <el-table-column label="权限操作" width="108" align="center">
            <template #default="{ row }">
              <span v-if="row.id === userStore.userInfo?.id" class="self-tip">当前账号</span>
              <el-button
                v-else-if="row.role !== 'ADMIN'"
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
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  getDepartmentsApi,
  listUsersApi,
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
const keyword = ref('')
const selectedDept = ref('')
const departments = ref<string[]>(['研发部', '行政部', '人事部', '财务部'])
const pageNum = ref(1)
const pageSize = ref(10)
const total = ref(0)
const tableData = ref<UserInfo[]>([])

const demoteDialogVisible = ref(false)
const demoteSaving = ref(false)
const demoteTarget = ref<UserInfo | null>(null)
const demoteDepartment = ref('行政部')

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
    fetchUsers()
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
    fetchUsers()
  } finally {
    demoteSaving.value = false
  }
}

onMounted(() => {
  getDepartmentsApi()
    .then((res) => {
      if (Array.isArray(res.data) && res.data.length > 0) {
        departments.value = res.data
      }
    })
    .catch(() => {})
  fetchUsers()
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
  font-size: 11px;
  padding: 1px 6px;
  border-radius: 4px;
  background: var(--kp-canvas);
  border: 1px solid var(--kp-border);
  color: var(--kp-text-secondary);
  font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
}

.user-cell-sub {
  margin-top: 2px;
  font-size: 12px;
  color: var(--kp-text-muted);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.dept-job-cell {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 4px;
}

.job-title-row {
  display: flex;
  align-items: center;
  gap: 4px;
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

.job-edit-btn {
  border: none;
  background: transparent;
  padding: 2px;
  color: var(--kp-text-muted);
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  border-radius: 4px;
  transition: color 0.15s ease, background-color 0.15s ease;
}

.job-edit-btn:hover {
  color: var(--kp-primary);
  background: var(--kp-primary-soft);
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

.demote-tip {
  margin: 0 0 14px;
  font-size: 13px;
  line-height: 1.6;
  color: var(--kp-text-secondary);
}
</style>
