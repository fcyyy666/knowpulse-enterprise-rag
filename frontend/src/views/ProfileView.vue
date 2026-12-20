<template>
  <div class="profile-page">
    <!-- 顶部个人信息卡 -->
    <div class="kp-card profile-hero">
      <div class="hero-left">
        <button
          type="button"
          class="hero-avatar-btn"
          title="点击更换头像"
          @click="openAvatarDialog"
        >
          <UserAvatar :avatar-id="userStore.avatarId" :size="60" />
          <span class="hero-avatar-badge">
            <el-icon><Edit /></el-icon>
          </span>
        </button>
        <div>
          <div class="hero-name-row">
            <h2>{{ userStore.userInfo?.nickname || userStore.userInfo?.username }}</h2>
            <el-tag size="small" :type="userStore.isAdmin ? 'primary' : 'info'">
              {{ userStore.isAdmin ? '系统管理员' : '普通员工' }}
            </el-tag>
            <el-tag v-if="userStore.userInfo?.department" size="small" type="success" effect="plain">
              {{ userStore.userInfo.department }}
            </el-tag>
            <el-tag v-if="userStore.userInfo?.jobTitle" size="small" type="warning" effect="plain">
              {{ userStore.userInfo.jobTitle }}
            </el-tag>
          </div>
          <div class="hero-meta">
            <span v-if="userStore.userInfo?.employeeNo">工号：{{ userStore.userInfo.employeeNo }}</span>
            <span v-if="userStore.userInfo?.employeeNo">·</span>
            <span>账号：{{ userStore.userInfo?.username }}</span>
            <span>·</span>
            <span>邮箱：{{ userStore.userInfo?.email || '未设置' }}</span>
            <span v-if="userStore.userInfo?.createdAt">· 入职/注册于 {{ formatDate(userStore.userInfo.createdAt) }}</span>
          </div>
        </div>
      </div>
      <div class="hero-right">
        <el-button size="small" plain icon="Edit" @click="openAvatarDialog">更换头像</el-button>
      </div>
    </div>

    <!-- 个人使用统计 -->
    <div class="stats-grid" :class="{ 'is-three-cols': userStore.isAdmin }">
      <div class="kp-card stat-card">
        <div class="stat-label">累计对话会话</div>
        <div class="stat-value">{{ stats.sessionCount }}</div>
      </div>
      <div class="kp-card stat-card">
        <div class="stat-label">累计知识提问</div>
        <div class="stat-value">{{ stats.questionCount }}</div>
      </div>
      <div class="kp-card stat-card">
        <div class="stat-label">我的问答收藏</div>
        <div class="stat-value">{{ stats.favoriteCount }}</div>
      </div>
      <div v-if="!userStore.isAdmin" class="kp-card stat-card">
        <div class="stat-label">我的反馈（已处理 / 总计）</div>
        <div class="stat-value">{{ stats.resolvedFeedbackCount }} / {{ stats.feedbackCount }}</div>
      </div>
    </div>

    <!-- 标签页 -->
    <div class="kp-card tabs-card">
      <el-tabs v-model="activeTab" @tab-change="handleTabChange">
        <el-tab-pane label="基本资料" name="profile">
          <div class="profile-info-grid">
            <el-form
              ref="profileFormRef"
              :model="profileForm"
              :rules="profileRules"
              label-position="top"
            >
              <el-form-item label="员工工号">
                <el-input :model-value="userStore.userInfo?.employeeNo || '-'" disabled />
              </el-form-item>
              <el-form-item label="登录账号">
                <el-input :model-value="userStore.userInfo?.username" disabled />
              </el-form-item>
              <el-form-item label="所属部门">
                <el-input :model-value="userStore.userInfo?.department || '行政部'" disabled />
              </el-form-item>
              <el-form-item label="姓名" prop="nickname">
                <el-input v-model="profileForm.nickname" maxlength="32" />
              </el-form-item>
              <el-form-item label="职务">
                <el-input
                  v-model="profileForm.jobTitle"
                  :disabled="!userStore.isAdmin"
                  placeholder="例如：高级Java开发工程师"
                  maxlength="64"
                />
                <div v-if="!userStore.isAdmin" class="field-hint">
                  职务、工号与所属部门由人事或系统管理员统一维护
                </div>
              </el-form-item>
              <el-form-item label="电子邮箱" prop="email">
                <el-input v-model="profileForm.email" placeholder="example@company.com" />
              </el-form-item>
              <el-button type="primary" :loading="profileSaving" @click="handleSaveProfile">
                保存资料
              </el-button>
            </el-form>

            <div class="profile-side-card">
              <div class="side-card-title">账号权限与安全提示</div>
              <div class="side-info-list">
                <div class="side-info-item">
                  <span class="side-info-label">当前角色</span>
                  <span class="side-info-val">{{ userStore.isAdmin ? '系统管理员' : '普通员工' }}</span>
                </div>
                <div class="side-info-item">
                  <span class="side-info-label">知识库权限</span>
                  <span class="side-info-val">
                    {{
                      userStore.isAdmin
                        ? '全部知识库（含机密库与管理后台）'
                        : `全员公开库 + ${userStore.userInfo?.department || '行政部'}专属库`
                    }}
                  </span>
                </div>
                <div class="side-info-item">
                  <span class="side-info-label">安全建议</span>
                  <span class="side-info-val">建议定期更新密码，修改密码后其他设备的登录状态将自动退出</span>
                </div>
              </div>
              <div class="side-quick-actions">
                <el-button size="small" plain icon="ChatDotRound" @click="router.push('/chat')">
                  进入智能问答
                </el-button>
                <el-button size="small" plain icon="Reading" @click="router.push('/docs')">
                  浏览文档中心
                </el-button>
              </div>
            </div>
          </div>
        </el-tab-pane>

        <el-tab-pane label="修改密码" name="password">
          <el-form
            ref="pwdFormRef"
            :model="pwdForm"
            :rules="pwdRules"
            label-position="top"
            style="max-width: 460px"
          >
            <el-form-item label="原密码" prop="oldPassword">
              <el-input v-model="pwdForm.oldPassword" type="password" show-password />
            </el-form-item>
            <el-form-item label="新密码" prop="newPassword">
              <el-input
                v-model="pwdForm.newPassword"
                type="password"
                show-password
                placeholder="6~64 位，须同时包含字母和数字"
              />
            </el-form-item>
            <el-form-item label="确认新密码" prop="confirmPassword">
              <el-input v-model="pwdForm.confirmPassword" type="password" show-password />
            </el-form-item>
            <el-button type="primary" :loading="pwdSaving" @click="handleChangePassword">
              确认修改密码
            </el-button>
          </el-form>
        </el-tab-pane>

        <el-tab-pane label="我的收藏" name="favorites">
          <div class="tab-toolbar">
            <el-input
              v-model="favKeyword"
              placeholder="搜索收藏的问题或回答内容"
              prefix-icon="Search"
              clearable
              style="width: 260px"
              @clear="fetchFavorites"
              @keyup.enter="fetchFavorites"
            />
            <el-button @click="fetchFavorites">查询</el-button>
          </div>
          <div v-loading="favLoading" class="fav-list">
            <div v-for="fav in favorites" :key="fav.id" class="fav-item">
              <div class="fav-top">
                <span class="fav-question">{{ fav.question }}</span>
                <span class="fav-time">{{ formatDate(fav.createdAt) }}</span>
              </div>
              <p class="fav-preview">{{ stripMarkdown(fav.answerPreview) }}</p>
              <div class="fav-actions">
                <el-button link type="primary" size="small" @click="goToSession(fav.sessionId)">
                  查看原会话
                </el-button>
                <el-button link type="danger" size="small" @click="handleRemoveFav(fav)">
                  取消收藏
                </el-button>
              </div>
            </div>
            <el-empty v-if="!favLoading && favorites.length === 0" description="暂无收藏的问答记录" :image-size="76" />
          </div>
        </el-tab-pane>

        <el-tab-pane v-if="!userStore.isAdmin" label="我的反馈进度" name="feedback">
          <div class="table-scroll">
            <el-table v-loading="fbLoading" :data="feedbacks" stripe style="width: 100%; min-width: 700px">
              <el-table-column prop="question" label="提问内容" min-width="180" show-overflow-tooltip />
              <el-table-column label="回答摘要" min-width="200" show-overflow-tooltip>
                <template #default="{ row }">{{ stripMarkdown(row.answerExcerpt) }}</template>
              </el-table-column>
              <el-table-column label="评价" width="90">
                <template #default="{ row }">
                  <el-tag size="small" :type="row.rating === 1 ? 'success' : 'danger'">
                    {{ row.rating === 1 ? '有帮助' : '需改进' }}
                  </el-tag>
                </template>
              </el-table-column>
              <el-table-column prop="comment" label="补充说明" min-width="140" show-overflow-tooltip>
                <template #default="{ row }">{{ row.comment || '-' }}</template>
              </el-table-column>
              <el-table-column label="处理进度" width="96">
                <template #default="{ row }">
                  <el-tag
                    size="small"
                    :type="row.rating === 1 || row.status === 1 ? 'success' : 'warning'"
                    effect="plain"
                  >
                    {{ row.rating === 1 ? '已归档' : row.status === 1 ? '已处理' : '待处理' }}
                  </el-tag>
                </template>
              </el-table-column>
              <el-table-column label="处理回复" min-width="160" show-overflow-tooltip>
                <template #default="{ row }">
                  <span>{{ row.handleRemark || (row.rating === 1 ? '已自动归档' : row.status === 1 ? '管理员已确认处理' : '等待处理') }}</span>
                </template>
              </el-table-column>
              <el-table-column label="提交时间" width="142">
                <template #default="{ row }">{{ formatDate(row.createdAt) }}</template>
              </el-table-column>
            </el-table>
          </div>
          <div v-if="fbTotal > 0" class="pagination-wrap">
            <el-pagination
              v-model:current-page="fbPageNum"
              v-model:page-size="fbPageSize"
              :total="fbTotal"
              layout="total, prev, pager, next"
              @current-change="fetchFeedbacks"
            />
          </div>
        </el-tab-pane>
      </el-tabs>
    </div>

    <!-- 按需更换头像弹窗 -->
    <el-dialog v-model="avatarDialogVisible" title="选择头像" width="420px" align-center>
      <div class="avatar-dialog-grid">
        <button
          v-for="av in PRESET_AVATARS"
          :key="av.id"
          type="button"
          class="avatar-option"
          :class="{ 'is-active': tempAvatarId === av.id }"
          @click="tempAvatarId = av.id"
        >
          <UserAvatar :avatar-id="av.id" :size="68" />
          <span class="avatar-option-label">{{ av.label }}</span>
        </button>
      </div>
      <template #footer>
        <el-button @click="avatarDialogVisible = false">取消</el-button>
        <el-button type="primary" @click="confirmAvatarChange">确认更换</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import { useUserStore } from '@/stores/user'
import UserAvatar from '@/components/UserAvatar.vue'
import { PRESET_AVATARS } from '@/constants/avatars'
import {
  changePasswordApi,
  getUserStatsApi,
  listMyFeedbackApi,
  updateProfileApi,
  type MyFeedbackItem,
  type UserStats
} from '@/api/profile'
import { listFavoritesApi, removeFavoriteApi, type ChatFavoriteItem } from '@/api/favorite'

const router = useRouter()
const userStore = useUserStore()
const activeTab = ref('profile')

const stats = reactive<UserStats>({
  sessionCount: 0,
  questionCount: 0,
  favoriteCount: 0,
  feedbackCount: 0,
  resolvedFeedbackCount: 0
})

const profileFormRef = ref<FormInstance>()
const profileSaving = ref(false)
const profileForm = reactive({
  nickname: userStore.userInfo?.nickname || '',
  jobTitle: userStore.userInfo?.jobTitle || '',
  email: userStore.userInfo?.email || ''
})

const avatarDialogVisible = ref(false)
const tempAvatarId = ref(userStore.avatarId)

function openAvatarDialog() {
  tempAvatarId.value = userStore.avatarId
  avatarDialogVisible.value = true
}

function confirmAvatarChange() {
  userStore.setAvatar(tempAvatarId.value)
  avatarDialogVisible.value = false
  ElMessage.success('头像已更新')
}
const profileRules: FormRules = {
  nickname: [{ required: true, message: '请输入姓名', trigger: 'blur' }],
  email: [{ type: 'email', message: '邮箱格式不正确', trigger: 'blur' }]
}

const pwdFormRef = ref<FormInstance>()
const pwdSaving = ref(false)
const pwdForm = reactive({
  oldPassword: '',
  newPassword: '',
  confirmPassword: ''
})
const pwdRules: FormRules = {
  oldPassword: [{ required: true, message: '请输入原密码', trigger: 'blur' }],
  newPassword: [
    { required: true, message: '请输入新密码', trigger: 'blur' },
    {
      pattern: /^(?=.*[A-Za-z])(?=.*\d).{6,64}$/,
      message: '新密码需包含字母和数字，长度 6~64 位',
      trigger: 'blur'
    }
  ],
  confirmPassword: [
    { required: true, message: '请再次输入新密码', trigger: 'blur' },
    {
      validator: (_rule, value, callback) => {
        if (value !== pwdForm.newPassword) {
          callback(new Error('两次输入的新密码不一致'))
        } else {
          callback()
        }
      },
      trigger: 'blur'
    }
  ]
}

const favLoading = ref(false)
const favKeyword = ref('')
const favorites = ref<ChatFavoriteItem[]>([])

const fbLoading = ref(false)
const feedbacks = ref<MyFeedbackItem[]>([])
const fbPageNum = ref(1)
const fbPageSize = ref(10)
const fbTotal = ref(0)

function formatDate(val?: string) {
  if (!val) return '-'
  return val.replace('T', ' ').slice(0, 16)
}

function stripMarkdown(raw?: string): string {
  if (!raw) return '-'
  return (
    raw
      .replace(/```[\s\S]*?```/g, ' ')
      .replace(/`([^`]+)`/g, '$1')
      .replace(/!\[[^\]]*\]\([^)]*\)/g, '')
      .replace(/\[([^\]]+)\]\([^)]*\)/g, '$1')
      .replace(/^#{1,6}\s+/gm, '')
      .replace(/(\*\*|__|\*|_|~~|>)/g, '')
      .replace(/\s+/g, ' ')
      .trim() || '-'
  )
}

async function fetchStats() {
  const res = await getUserStatsApi()
  Object.assign(stats, res.data)
}

async function handleSaveProfile() {
  if (!profileFormRef.value) return
  const valid = await profileFormRef.value.validate().catch(() => false)
  if (!valid) return
  profileSaving.value = true
  try {
    await updateProfileApi({
      nickname: profileForm.nickname,
      jobTitle: profileForm.jobTitle.trim() || undefined,
      email: profileForm.email || undefined
    })
    await userStore.refreshProfile()
    ElMessage.success('个人资料已更新')
  } finally {
    profileSaving.value = false
  }
}

async function handleChangePassword() {
  if (!pwdFormRef.value) return
  const valid = await pwdFormRef.value.validate().catch(() => false)
  if (!valid) return
  pwdSaving.value = true
  try {
    await changePasswordApi({
      oldPassword: pwdForm.oldPassword,
      newPassword: pwdForm.newPassword
    })
    ElMessage.success('密码修改成功，请使用新密码重新登录')
    await userStore.logout(false)
    router.push('/login')
  } finally {
    pwdSaving.value = false
  }
}

async function fetchFavorites() {
  favLoading.value = true
  try {
    const res = await listFavoritesApi(favKeyword.value || undefined)
    favorites.value = res.data || []
  } finally {
    favLoading.value = false
  }
}

async function handleRemoveFav(fav: ChatFavoriteItem) {
  await removeFavoriteApi(fav.messageId)
  favorites.value = favorites.value.filter((f) => f.id !== fav.id)
  stats.favoriteCount = Math.max(0, stats.favoriteCount - 1)
  ElMessage.success('已取消收藏')
}

function goToSession(sessionId: number) {
  router.push({ path: '/chat', query: { sessionId: String(sessionId) } })
}

async function fetchFeedbacks() {
  fbLoading.value = true
  try {
    const res = await listMyFeedbackApi({
      pageNum: fbPageNum.value,
      pageSize: fbPageSize.value
    })
    feedbacks.value = res.data.records
    fbTotal.value = res.data.total
  } finally {
    fbLoading.value = false
  }
}

function handleTabChange(name: string | number) {
  if (name === 'favorites') fetchFavorites()
  if (name === 'feedback' && !userStore.isAdmin) fetchFeedbacks()
}

onMounted(() => {
  fetchStats()
})
</script>

<style scoped>
.profile-page {
  height: 100%;
  overflow-y: auto;
  padding: 20px 24px 28px;
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.profile-page > * {
  flex-shrink: 0;
}

.profile-hero {
  padding: 20px 24px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 14px;
}

.hero-left {
  display: flex;
  align-items: center;
  gap: 16px;
}

.hero-avatar-btn {
  position: relative;
  padding: 0;
  border: none;
  background: transparent;
  border-radius: 50%;
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}

.hero-avatar-badge {
  position: absolute;
  right: -2px;
  bottom: -2px;
  width: 22px;
  height: 22px;
  border-radius: 50%;
  background: #ffffff;
  border: 1px solid var(--kp-border);
  color: var(--kp-text-secondary);
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 12px;
  box-shadow: 0 2px 6px rgba(15, 23, 42, 0.12);
  transition: all 0.15s ease;
}

.hero-avatar-btn:hover .hero-avatar-badge {
  color: var(--kp-primary);
  border-color: var(--kp-primary);
}

.hero-right {
  flex-shrink: 0;
}

.avatar-dialog-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 12px;
}

.avatar-option {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 6px;
  padding: 12px 8px;
  border-radius: 12px;
  border: 1px solid var(--kp-border);
  background: var(--kp-canvas);
  cursor: pointer;
  transition: all 0.15s ease;
}

.avatar-option:hover {
  border-color: var(--kp-primary);
  background: #f8fbff;
}

.avatar-option.is-active {
  border-color: var(--kp-primary);
  background: var(--kp-primary-soft);
  box-shadow: 0 0 0 2px rgba(37, 99, 235, 0.15);
}

.avatar-option-label {
  font-size: 12px;
  font-weight: 500;
  color: var(--kp-text-secondary);
}

.hero-name-row {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}

.hero-name-row h2 {
  margin: 0;
  font-size: 19px;
  color: var(--kp-text-primary);
}

.hero-meta {
  margin-top: 6px;
  font-size: 13px;
  color: var(--kp-text-secondary);
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.stats-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 14px;
}

.stats-grid.is-three-cols {
  grid-template-columns: repeat(3, 1fr);
}

.stat-card {
  padding: 16px 18px;
}

.stat-label {
  font-size: 12px;
  color: var(--kp-text-muted);
}

.stat-value {
  margin-top: 8px;
  font-size: 24px;
  font-weight: 700;
  color: var(--kp-text-primary);
}

.tabs-card {
  padding: 16px 20px;
}

.profile-info-grid {
  display: grid;
  grid-template-columns: minmax(0, 460px) minmax(240px, 1fr);
  gap: 28px;
  align-items: start;
}

.profile-side-card {
  background: var(--kp-canvas);
  border: 1px solid var(--kp-border-light);
  border-radius: 12px;
  padding: 18px 20px;
}

.side-card-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--kp-text-primary);
  margin-bottom: 14px;
}

.side-info-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.side-info-item {
  display: flex;
  flex-direction: column;
  gap: 3px;
}

.side-info-label {
  font-size: 12px;
  color: var(--kp-text-muted);
}

.side-info-val {
  font-size: 13px;
  color: var(--kp-text-secondary);
  line-height: 1.5;
}

.side-quick-actions {
  margin-top: 18px;
  padding-top: 14px;
  border-top: 1px solid var(--kp-border-light);
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.tab-toolbar {
  display: flex;
  gap: 8px;
  margin-bottom: 14px;
}

.fav-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.fav-item {
  border: 1px solid var(--kp-border);
  border-radius: 10px;
  padding: 14px 16px;
  background: var(--kp-canvas);
}

.fav-top {
  display: flex;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 6px;
}

.fav-question {
  font-weight: 600;
  font-size: 14px;
  color: var(--kp-text-primary);
}

.fav-time {
  font-size: 12px;
  color: var(--kp-text-muted);
  flex-shrink: 0;
}

.fav-preview {
  margin: 0 0 10px;
  font-size: 13px;
  color: var(--kp-text-secondary);
  line-height: 1.6;
}

.fav-actions {
  display: flex;
  gap: 12px;
}

.table-scroll {
  width: 100%;
  overflow-x: auto;
}

.pagination-wrap {
  margin-top: 14px;
  display: flex;
  justify-content: flex-end;
}

.field-hint {
  margin-top: 4px;
  font-size: 12px;
  color: var(--kp-text-muted);
}

@media (max-width: 960px) {
  .profile-info-grid {
    grid-template-columns: 1fr;
    gap: 18px;
  }
}

@media (max-width: 900px) {
  .stats-grid,
  .stats-grid.is-three-cols {
    grid-template-columns: repeat(2, 1fr);
  }
}
</style>
