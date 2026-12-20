<template>
  <div class="kp-shell">
    <!-- 左侧极简 SaaS 导航栏 -->
    <aside class="kp-sidebar" :class="{ 'is-collapsed': sidebarCollapsed }">
      <div class="kp-brand">
        <div class="kp-logo">
          <svg viewBox="0 0 24 24" width="20" height="20" fill="none">
            <path
              d="M12 2L20 6.5V17.5L12 22L4 17.5V6.5L12 2Z"
              stroke="currentColor"
              stroke-width="2"
              stroke-linejoin="round"
            />
            <path
              d="M12 7V17M8 9.5L12 12L16 9.5"
              stroke="currentColor"
              stroke-width="2"
              stroke-linecap="round"
              stroke-linejoin="round"
            />
          </svg>
        </div>
        <div v-show="!sidebarCollapsed" class="kp-brand-text">
          <span class="kp-brand-name">KnowPulse</span>
          <span class="kp-brand-sub">智汇企业知识库</span>
        </div>
      </div>

      <nav class="kp-nav">
        <div class="kp-nav-group">工作台</div>
        <el-tooltip content="智能问答" placement="right" :disabled="!sidebarCollapsed">
          <router-link to="/chat" class="kp-nav-item" active-class="is-active">
            <el-icon><ChatDotRound /></el-icon>
            <span class="kp-nav-label">{{ sidebarCollapsed ? '问答' : '智能问答' }}</span>
          </router-link>
        </el-tooltip>
        <el-tooltip content="文档中心" placement="right" :disabled="!sidebarCollapsed">
          <router-link to="/docs" class="kp-nav-item" active-class="is-active">
            <el-icon><Reading /></el-icon>
            <span class="kp-nav-label">{{ sidebarCollapsed ? '文档' : '文档中心' }}</span>
          </router-link>
        </el-tooltip>

        <template v-if="userStore.isAdmin">
          <div class="kp-nav-group is-admin-group">
            {{ sidebarCollapsed ? '管理' : '知识与管理' }}
          </div>
          <el-tooltip content="知识库管理" placement="right" :disabled="!sidebarCollapsed">
            <router-link to="/knowledge" class="kp-nav-item" active-class="is-active">
              <el-icon><Collection /></el-icon>
              <span class="kp-nav-label">{{ sidebarCollapsed ? '知识库' : '知识库管理' }}</span>
            </router-link>
          </el-tooltip>
          <el-tooltip content="用户管理" placement="right" :disabled="!sidebarCollapsed">
            <router-link to="/admin/users" class="kp-nav-item" active-class="is-active">
              <el-icon><User /></el-icon>
              <span class="kp-nav-label">{{ sidebarCollapsed ? '用户' : '用户管理' }}</span>
            </router-link>
          </el-tooltip>
          <el-tooltip content="数据看板" placement="right" :disabled="!sidebarCollapsed">
            <router-link to="/dashboard" class="kp-nav-item" active-class="is-active">
              <el-icon><DataAnalysis /></el-icon>
              <span class="kp-nav-label">{{ sidebarCollapsed ? '看板' : '数据看板' }}</span>
            </router-link>
          </el-tooltip>
          <el-tooltip content="操作审计" placement="right" :disabled="!sidebarCollapsed">
            <router-link to="/admin/audit" class="kp-nav-item" active-class="is-active">
              <el-icon><DocumentChecked /></el-icon>
              <span class="kp-nav-label">{{ sidebarCollapsed ? '审计' : '操作审计' }}</span>
            </router-link>
          </el-tooltip>
        </template>
      </nav>

      <div class="kp-sidebar-footer">
        <div
          class="kp-user-card"
          :class="{ 'is-collapsed': sidebarCollapsed, 'is-active': route.path === '/profile' }"
          :title="sidebarCollapsed ? undefined : '点击进入个人中心'"
          @click="goToProfile"
        >
          <el-tooltip
            :content="`${userStore.userInfo?.nickname || userStore.userInfo?.username}（${userSubText}）· 点击进入个人中心`"
            placement="right"
            :disabled="!sidebarCollapsed"
          >
            <UserAvatar :avatar-id="userStore.avatarId" :size="34" />
          </el-tooltip>
          <div v-show="!sidebarCollapsed" class="kp-user-meta">
            <div class="kp-user-name" :title="userStore.userInfo?.nickname || userStore.userInfo?.username">
              {{ userStore.userInfo?.nickname || userStore.userInfo?.username }}
            </div>
            <div class="kp-user-sub" :title="userSubText">{{ userSubText }}</div>
          </div>
          <el-tooltip content="退出登录" :placement="sidebarCollapsed ? 'right' : 'top'">
            <button class="kp-logout-btn" @click.stop="handleLogout" aria-label="退出登录">
              <el-icon><SwitchButton /></el-icon>
            </button>
          </el-tooltip>
        </div>
      </div>
    </aside>

    <!-- 右侧主内容区 -->
    <div class="kp-main">
      <header class="kp-topbar">
        <div class="kp-topbar-left">
          <el-tooltip :content="sidebarCollapsed ? '展开导航栏' : '收起导航栏'" placement="bottom">
            <button
              type="button"
              class="kp-collapse-btn"
              @click="toggleSidebar"
              :aria-label="sidebarCollapsed ? '展开导航栏' : '收起导航栏'"
            >
              <el-icon><Expand v-if="sidebarCollapsed" /><Fold v-else /></el-icon>
            </button>
          </el-tooltip>
          <div class="kp-breadcrumb">
            <span class="kp-crumb-root">KnowPulse</span>
            <span class="kp-crumb-sep">/</span>
            <span class="kp-crumb-current">{{ currentTitle }}</span>
          </div>
        </div>
        <div class="kp-topbar-right">
          <span class="kp-status-pill">
            <span class="kp-status-dot"></span>
            <span class="kp-status-prefix">RAG 引擎 · </span>全功能就绪
          </span>
        </div>
      </header>
      <main class="kp-content">
        <router-view />
      </main>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useUserStore } from '@/stores/user'
import UserAvatar from '@/components/UserAvatar.vue'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

const sidebarCollapsed = ref(false)
let lastIsNarrow = window.innerWidth <= 1024

function syncSidebarByWidth() {
  lastIsNarrow = window.innerWidth <= 1024
  sidebarCollapsed.value = lastIsNarrow
}

function handleResize() {
  const isNarrow = window.innerWidth <= 1024
  if (isNarrow !== lastIsNarrow) {
    lastIsNarrow = isNarrow
    sidebarCollapsed.value = isNarrow
  }
}

function toggleSidebar() {
  sidebarCollapsed.value = !sidebarCollapsed.value
}

onMounted(() => {
  syncSidebarByWidth()
  window.addEventListener('resize', handleResize)
})

onUnmounted(() => {
  window.removeEventListener('resize', handleResize)
})

const currentTitle = computed(() => (route.meta.title as string) || '智能问答')
const userSubText = computed(() => {
  const job = userStore.userInfo?.jobTitle
  if (userStore.isAdmin) {
    return job || '平台超级管理员'
  }
  const dept = userStore.userInfo?.department || '行政部'
  return job ? `${dept} · ${job}` : `${dept} · 员工`
})

function goToProfile() {
  router.push('/profile')
}

async function handleLogout() {
  await userStore.logout(true)
  ElMessage.success('已退出登录')
  router.push('/login')
}
</script>

<style scoped>
.kp-shell {
  display: flex;
  height: 100vh;
  width: 100vw;
  overflow: hidden;
  background: var(--kp-canvas);
}

.kp-sidebar {
  width: 232px;
  flex-shrink: 0;
  background: var(--kp-surface);
  border-right: 1px solid var(--kp-border);
  display: flex;
  flex-direction: column;
  padding: 16px 12px;
  transition: width 0.2s ease, padding 0.2s ease;
  overflow: hidden;
}

.kp-sidebar.is-collapsed {
  width: 72px;
  padding: 16px 6px;
}

.kp-brand {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 4px 6px 16px;
  border-bottom: 1px solid var(--kp-border-light);
}

.kp-sidebar.is-collapsed .kp-brand {
  justify-content: center;
  padding: 4px 0 16px;
}

.kp-logo {
  width: 34px;
  height: 34px;
  flex-shrink: 0;
  border-radius: 10px;
  background: linear-gradient(135deg, #2563eb 0%, #3b82f6 100%);
  color: #ffffff;
  display: flex;
  align-items: center;
  justify-content: center;
  box-shadow: 0 4px 12px rgba(37, 99, 235, 0.24);
}

.kp-brand-text {
  display: flex;
  flex-direction: column;
  line-height: 1.2;
}

.kp-brand-name {
  font-size: 16px;
  font-weight: 700;
  letter-spacing: -0.02em;
  color: var(--kp-text-primary);
}

.kp-brand-sub {
  font-size: 11px;
  color: var(--kp-text-muted);
  margin-top: 2px;
}

.kp-nav {
  flex: 1;
  padding-top: 16px;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.kp-nav-group {
  font-size: 11px;
  font-weight: 600;
  color: var(--kp-text-muted);
  padding: 10px 10px 4px;
  letter-spacing: 0.04em;
}

.kp-sidebar.is-collapsed .kp-nav-group {
  text-align: center;
  font-size: 10px;
  padding: 6px 2px 2px;
  letter-spacing: 0;
}

.kp-sidebar.is-collapsed .kp-nav-group.is-admin-group {
  margin-top: 6px;
  padding-top: 8px;
  border-top: 1px solid var(--kp-border-light);
}

.kp-nav-item {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 9px 12px;
  border-radius: 9px;
  font-size: 14px;
  font-weight: 500;
  color: var(--kp-text-secondary);
  text-decoration: none;
  transition: all 0.16s ease;
  white-space: nowrap;
}

.kp-sidebar.is-collapsed .kp-nav-item {
  flex-direction: column;
  justify-content: center;
  gap: 3px;
  padding: 8px 4px;
}

.kp-sidebar.is-collapsed .kp-nav-label {
  font-size: 11px;
  line-height: 1.2;
}

.kp-nav-item:hover {
  background: var(--kp-border-light);
  color: var(--kp-text-primary);
}

.kp-nav-item.is-active {
  background: var(--kp-primary-soft);
  color: var(--kp-primary);
  font-weight: 600;
}

.kp-sidebar-footer {
  padding-top: 12px;
  border-top: 1px solid var(--kp-border-light);
}

.kp-user-card {
  display: flex;
  align-items: center;
  gap: 9px;
  padding: 8px 10px;
  border-radius: 10px;
  background: var(--kp-canvas);
  border: 1px solid var(--kp-border-light);
  cursor: pointer;
  transition: all 0.16s ease;
}

.kp-user-card:hover {
  border-color: var(--kp-primary);
  background: #f8fbff;
}

.kp-user-card.is-active {
  border-color: var(--kp-primary);
  background: var(--kp-primary-soft);
}

.kp-user-card.is-collapsed {
  flex-direction: column;
  gap: 6px;
  padding: 6px 4px;
}

.kp-user-meta {
  flex: 1;
  min-width: 0;
}

.kp-user-name {
  font-size: 13px;
  font-weight: 600;
  color: var(--kp-text-primary);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.kp-user-sub {
  font-size: 11.5px;
  color: var(--kp-text-muted);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  margin-top: 2px;
}

.kp-logout-btn {
  border: none;
  background: transparent;
  color: var(--kp-text-muted);
  cursor: pointer;
  padding: 6px;
  border-radius: 7px;
  display: flex;
  align-items: center;
  justify-content: center;
  transition: all 0.15s ease;
}

.kp-logout-btn:hover {
  background: #fee2e2;
  color: #dc2626;
}

.kp-main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
}

.kp-topbar {
  height: 54px;
  flex-shrink: 0;
  background: var(--kp-surface);
  border-bottom: 1px solid var(--kp-border);
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 0 20px;
}

.kp-topbar-left {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
}

.kp-collapse-btn {
  width: 30px;
  height: 30px;
  flex-shrink: 0;
  border: 1px solid var(--kp-border);
  background: #ffffff;
  color: var(--kp-text-secondary);
  border-radius: 8px;
  display: flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
  transition: all 0.15s ease;
}

.kp-collapse-btn:hover {
  border-color: var(--kp-primary);
  color: var(--kp-primary);
  background: var(--kp-primary-soft);
}

.kp-breadcrumb {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 13px;
  white-space: nowrap;
}

.kp-crumb-root {
  color: var(--kp-text-muted);
}

.kp-crumb-sep {
  color: var(--kp-border);
}

.kp-crumb-current {
  font-weight: 600;
  color: var(--kp-text-primary);
}

.kp-status-pill {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 12px;
  color: var(--kp-text-secondary);
  background: var(--kp-canvas);
  border: 1px solid var(--kp-border);
  padding: 4px 10px;
  border-radius: 999px;
}

.kp-status-dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: var(--kp-success);
}

.kp-content {
  flex: 1;
  min-width: 0;
  min-height: 0;
  overflow: hidden;
}

@media (max-width: 1280px) {
  .kp-sidebar:not(.is-collapsed) {
    width: 196px;
  }
}

@media (max-width: 900px) {
  .kp-topbar {
    padding: 0 14px;
  }

  .kp-status-prefix {
    display: none;
  }
}

@media (max-width: 640px) {
  .kp-status-pill {
    display: none;
  }
}
</style>
