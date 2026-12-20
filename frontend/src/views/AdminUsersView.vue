<template>
  <div class="kp-page">
    <div class="kp-page-header">
      <div>
        <h1 class="kp-page-title">用户管理</h1>
        <p class="kp-page-subtitle">管理员工所属部门、账号启用状态与平台访问权限</p>
      </div>
      <div class="toolbar">
        <el-select
          v-model="selectedDept"
          placeholder="全部部门"
          clearable
          style="width: 140px"
          @change="handleSearch"
        >
          <el-option label="系统管理" value="系统管理" />
          <el-option v-for="dept in departments" :key="dept" :label="dept" :value="dept" />
        </el-select>
        <el-input
          v-model="keyword"
          placeholder="搜索用户名 / 昵称 / 邮箱"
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
        <el-table :data="tableData" v-loading="loading" stripe style="width: 100%; min-width: 860px">
          <el-table-column prop="id" label="ID" width="68" />
          <el-table-column prop="username" label="用户名" min-width="130" show-overflow-tooltip />
          <el-table-column prop="nickname" label="姓名 / 昵称" min-width="150" show-overflow-tooltip />
          <el-table-column prop="email" label="邮箱" min-width="180" show-overflow-tooltip>
            <template #default="{ row }">
              <span>{{ row.email || '-' }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="role" label="角色" width="106">
            <template #default="{ row }">
              <el-tag :type="row.role === 'ADMIN' ? 'primary' : 'info'" size="small" effect="light">
                {{ row.role === 'ADMIN' ? '管理员' : '普通员工' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="所属部门" width="142">
            <template #default="{ row }">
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
            </template>
          </el-table-column>
          <el-table-column label="账号状态" width="116">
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
          <el-table-column prop="createdAt" label="创建时间" width="146">
            <template #default="{ row }">
              <span>{{ formatDate(row.createdAt) }}</span>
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
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import {
  getDepartmentsApi,
  listUsersApi,
  updateUserDepartmentApi,
  updateUserStatusApi,
  type UserInfo
} from '@/api/auth'
import { useUserStore } from '@/stores/user'

const userStore = useUserStore()
const loading = ref(false)
const keyword = ref('')
const selectedDept = ref('')
const departments = ref<string[]>(['研发部', '行政部', '人事部', '财务部'])
const pageNum = ref(1)
const pageSize = ref(10)
const total = ref(0)
const tableData = ref<UserInfo[]>([])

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
  ElMessage.success(`已${enabled ? '启用' : '禁用'}用户 ${row.username}`)
}

async function handleChangeDept(row: UserInfo, newDept: string) {
  const oldDept = row.department
  if (oldDept === newDept) return
  try {
    await updateUserDepartmentApi(row.id, newDept)
    row.department = newDept
    ElMessage.success(`已将 ${row.username} 调整至「${newDept}」`)
  } catch {
    row.department = oldDept
  }
}

function formatDate(val?: string) {
  if (!val) return '-'
  return val.replace('T', ' ').slice(0, 16)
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
  width: 230px;
}

@media (max-width: 1080px) {
  .toolbar {
    width: 100%;
  }

  .search-input {
    flex: 1;
    min-width: 180px;
    max-width: 280px;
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

.pagination-wrap {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
}
</style>
