<template>
  <div class="login-page">
    <div class="login-container">
      <!-- 左侧品牌展示区 -->
      <section class="login-hero">
        <div class="hero-brand">
          <div class="hero-logo">
            <svg viewBox="0 0 24 24" width="22" height="22" fill="none">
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
          <span>KnowPulse · 智汇企业知识库</span>
        </div>

        <h1 class="hero-title">让企业知识文档<br />成为随问随答的 AI 专家</h1>
        <p class="hero-desc">
          面向企业内部打造的智能知识库与问答助手，让规章制度、业务手册与技术规范一问即得、有据可查。
        </p>

        <div class="hero-features">
          <div class="feature-item">
            <el-icon class="feature-icon"><DocumentChecked /></el-icon>
            <div>
              <div class="feature-name">多格式文档统一管理与溯源</div>
              <div class="feature-sub">支持 PDF、Word、Markdown、TXT 集中沉淀，在线阅读并精准追溯原文出处</div>
            </div>
          </div>
          <div class="feature-item">
            <el-icon class="feature-icon"><Search /></el-icon>
            <div>
              <div class="feature-name">语义理解与全文精准检索</div>
              <div class="feature-sub">结合语义理解与关键词匹配，快速定位相关制度条款，告别翻找文档</div>
            </div>
          </div>
          <div class="feature-item">
            <el-icon class="feature-icon"><Lock /></el-icon>
            <div>
              <div class="feature-name">企业级账号安全与部门权限隔离</div>
              <div class="feature-sub">按部门精细控制知识库可见范围，全流程操作可追溯、安全合规</div>
            </div>
          </div>
        </div>
      </section>

      <!-- 右侧登录/注册表单区 -->
      <section class="login-card">
        <div class="card-tabs">
          <button
            class="tab-btn"
            :class="{ 'is-active': mode === 'login' }"
            @click="switchMode('login')"
          >
            账号登录
          </button>
          <button
            class="tab-btn"
            :class="{ 'is-active': mode === 'register' }"
            @click="switchMode('register')"
          >
            注册员工账号
          </button>
        </div>

        <el-form
          v-if="mode === 'login'"
          ref="loginFormRef"
          :model="loginForm"
          :rules="loginRules"
          label-position="top"
          size="large"
          @submit.prevent="handleLogin"
        >
          <el-form-item label="用户名" prop="username">
            <el-input
              v-model="loginForm.username"
              placeholder="请输入用户名"
              prefix-icon="User"
              @input="loginFormRef?.clearValidate('username')"
            />
          </el-form-item>
          <el-form-item label="密码" prop="password">
            <el-input
              v-model="loginForm.password"
              type="password"
              show-password
              placeholder="请输入密码"
              prefix-icon="Lock"
              @input="loginFormRef?.clearValidate('password')"
            />
          </el-form-item>
          <el-form-item label="图形验证码" prop="captchaCode">
            <div class="captcha-row">
              <el-input
                ref="loginCaptchaInputRef"
                v-model="loginForm.captchaCode"
                placeholder="请输入右侧 4 位验证码"
                maxlength="6"
                @input="loginFormRef?.clearValidate('captchaCode')"
                @keyup.enter="handleLogin"
              />
              <button
                type="button"
                class="captcha-img-btn"
                title="点击刷新验证码"
                @click="loadCaptcha"
              >
                <img v-if="captchaImage" :src="captchaImage" alt="图形验证码" />
                <span v-else-if="captchaLoading" class="captcha-loading">加载中</span>
                <span v-else class="captcha-retry">点击重试</span>
              </button>
            </div>
          </el-form-item>
          <el-button
            type="primary"
            class="submit-btn"
            :loading="loading"
            @click="handleLogin"
          >
            登录工作台
          </el-button>

          <div class="login-helper-tip">
            忘记密码？请联系企业 IT 或系统管理员重置
          </div>

          <div class="demo-dropdown-wrap">
            <el-dropdown
              trigger="click"
              placement="top"
              popper-class="kp-demo-popper"
              @command="handleDemoCommand"
            >
              <button type="button" class="demo-trigger-btn">
                <el-icon><Key /></el-icon>
                <span>测试账号快捷填充</span>
                <el-icon><ArrowDown /></el-icon>
              </button>
              <template #dropdown>
                <el-dropdown-menu class="demo-dropdown-menu">
                  <template v-for="(group, gIdx) in DEMO_ACCOUNT_GROUPS" :key="group.dept">
                    <el-dropdown-item disabled :divided="gIdx > 0" class="demo-group-label">
                      {{ group.dept }}
                    </el-dropdown-item>
                    <el-dropdown-item
                      v-for="item in group.accounts"
                      :key="item.username"
                      :command="item.username"
                    >
                      <div class="demo-menu-row">
                        <span class="demo-menu-name">{{ item.label }}</span>
                        <span class="demo-menu-id">{{ item.username }}</span>
                      </div>
                    </el-dropdown-item>
                  </template>
                </el-dropdown-menu>
              </template>
            </el-dropdown>
          </div>
        </el-form>

        <el-form
          v-else
          ref="registerFormRef"
          :model="registerForm"
          :rules="registerRules"
          label-position="top"
          size="large"
          @submit.prevent="handleRegister"
        >
          <el-form-item label="选择头像">
            <div class="register-avatar-row">
              <button
                v-for="av in PRESET_AVATARS"
                :key="av.id"
                type="button"
                class="register-avatar-btn"
                :class="{ 'is-active': registerForm.avatarId === av.id }"
                :title="av.label"
                @click="registerForm.avatarId = av.id"
              >
                <UserAvatar :avatar-id="av.id" :size="36" />
              </button>
            </div>
          </el-form-item>
          <el-form-item label="用户名" prop="username">
            <el-input
              v-model="registerForm.username"
              placeholder="3~32 位字母或数字"
              prefix-icon="User"
              @input="registerFormRef?.clearValidate('username')"
            />
          </el-form-item>
          <div class="form-row-2">
            <el-form-item label="姓名" prop="nickname">
              <el-input
                v-model="registerForm.nickname"
                placeholder="请输入真实姓名"
                prefix-icon="Postcard"
                @input="registerFormRef?.clearValidate('nickname')"
              />
            </el-form-item>
            <el-form-item label="所属部门" prop="department">
              <el-select
                v-model="registerForm.department"
                :placeholder="registerForm.useAdminInvite ? '系统管理（全局）' : '选择部门'"
                :disabled="registerForm.useAdminInvite"
                style="width: 100%"
              >
                <el-option v-if="registerForm.useAdminInvite" label="系统管理" value="系统管理" />
                <el-option v-for="dept in departments" :key="dept" :label="dept" :value="dept" />
              </el-select>
            </el-form-item>
          </div>
          <div class="form-row-2">
            <el-form-item label="职务（选填）" prop="jobTitle">
              <el-input
                v-model="registerForm.jobTitle"
                placeholder="如：Java工程师"
                prefix-icon="Briefcase"
                maxlength="64"
              />
            </el-form-item>
            <el-form-item label="邮箱（选填）" prop="email">
              <el-input
                v-model="registerForm.email"
                placeholder="name@company.com"
                prefix-icon="Message"
                @input="registerFormRef?.clearValidate('email')"
              />
            </el-form-item>
          </div>
          <div class="invite-toggle-row">
            <el-checkbox v-model="registerForm.useAdminInvite" @change="handleAdminInviteToggle">
              我有管理员邀请码（受限授权注册）
            </el-checkbox>
          </div>
          <el-form-item
            v-if="registerForm.useAdminInvite"
            label="管理员邀请码"
            prop="adminInviteCode"
            :required="registerForm.useAdminInvite"
          >
            <el-input
              v-model="registerForm.adminInviteCode"
              type="password"
              show-password
              placeholder="请输入运维/系统管理员发放的邀请码"
              prefix-icon="Key"
              @input="registerFormRef?.clearValidate('adminInviteCode')"
            />
          </el-form-item>
          <el-form-item label="密码" prop="password">
            <el-input
              v-model="registerForm.password"
              type="password"
              show-password
              placeholder="6~64 位，须同时包含字母和数字"
              prefix-icon="Lock"
              @input="registerFormRef?.clearValidate('password')"
            />
          </el-form-item>
          <el-form-item label="图形验证码" prop="captchaCode">
            <div class="captcha-row">
              <el-input
                v-model="registerForm.captchaCode"
                placeholder="请输入右侧 4 位验证码"
                maxlength="6"
                @input="registerFormRef?.clearValidate('captchaCode')"
                @keyup.enter="handleRegister"
              />
              <button
                type="button"
                class="captcha-img-btn"
                title="点击刷新验证码"
                @click="loadCaptcha"
              >
                <img v-if="captchaImage" :src="captchaImage" alt="图形验证码" />
                <span v-else-if="captchaLoading" class="captcha-loading">加载中</span>
                <span v-else class="captcha-retry">点击重试</span>
              </button>
            </div>
          </el-form-item>
          <el-button
            type="primary"
            class="submit-btn"
            :loading="loading"
            @click="handleRegister"
          >
            注册并进入工作台
          </el-button>
        </el-form>
      </section>
    </div>
  </div>
</template>

<script setup lang="ts">
import { nextTick, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import { getCaptchaApi, getDepartmentsApi, loginApi, registerApi } from '@/api/auth'
import { useUserStore } from '@/stores/user'
import UserAvatar from '@/components/UserAvatar.vue'
import { PRESET_AVATARS, saveUserAvatarId } from '@/constants/avatars'

const router = useRouter()
const userStore = useUserStore()

const mode = ref<'login' | 'register'>('login')
const loading = ref(false)
const loginFormRef = ref<FormInstance>()
const registerFormRef = ref<FormInstance>()
const loginCaptchaInputRef = ref<{ focus?: () => void }>()

const captchaKey = ref('')
const captchaImage = ref('')
const captchaLoading = ref(false)
const captchaError = ref(false)
const departments = ref<string[]>(['研发部', '行政部', '人事部', '财务部'])

const loginForm = reactive({
  username: '',
  password: '',
  captchaCode: ''
})

const registerForm = reactive({
  avatarId: PRESET_AVATARS[1].id,
  username: '',
  nickname: '',
  jobTitle: '',
  department: '行政部',
  email: '',
  password: '',
  useAdminInvite: false,
  adminInviteCode: '',
  captchaCode: ''
})

interface DemoAccountItem {
  username: string
  password: string
  label: string
}

const DEMO_ACCOUNT_GROUPS: Array<{ dept: string; accounts: DemoAccountItem[] }> = [
  {
    dept: '系统管理',
    accounts: [{ username: 'admin', password: 'admin123', label: '系统管理员 · 平台超级管理员' }]
  },
  {
    dept: '研发部',
    accounts: [
      { username: 'dev_li', password: 'dev123456', label: '李华 · 高级Java开发工程师' },
      { username: 'dev_chen', password: 'dev123456', label: '陈涛 · Java架构师' }
    ]
  },
  {
    dept: '人事部',
    accounts: [
      { username: 'hr_wang', password: 'hr123456', label: '王芳 · 资深HRBP' },
      { username: 'hr_lin', password: 'hr123456', label: '林悦 · 招聘经理' }
    ]
  },
  {
    dept: '财务部',
    accounts: [
      { username: 'fin_zhao', password: 'fin123456', label: '赵敏 · 财务经理' },
      { username: 'fin_qian', password: 'fin123456', label: '钱程 · 费用会计' }
    ]
  },
  {
    dept: '行政部',
    accounts: [
      { username: 'employee', password: '123456', label: '张明 · 行政专员' },
      { username: 'adm_zhou', password: 'adm123456', label: '周琳 · 行政主管' }
    ]
  },
  {
    dept: '异常管控测试',
    accounts: [{ username: 'hr_sun_left', password: 'hr123456', label: '孙强 · 已禁用离职账号' }]
  }
]

const loginRules: FormRules = {
  username: [{ required: true, message: '请输入用户名', trigger: ['blur', 'change'] }],
  password: [{ required: true, message: '请输入密码', trigger: ['blur', 'change'] }],
  captchaCode: [{ required: true, message: '请输入图形验证码', trigger: ['blur', 'change'] }]
}

const registerRules: FormRules = {
  username: [
    { required: true, message: '请输入用户名', trigger: 'blur' },
    { min: 3, max: 32, message: '长度需在 3~32 位之间', trigger: 'blur' }
  ],
  nickname: [{ required: true, message: '请输入真实姓名', trigger: 'blur' }],
  department: [{ required: true, message: '请选择所属部门', trigger: 'change' }],
  email: [{ type: 'email', message: '邮箱格式不正确', trigger: 'blur' }],
  password: [
    { required: true, message: '请输入密码', trigger: 'blur' },
    {
      pattern: /^(?=.*[A-Za-z])(?=.*\d).{6,64}$/,
      message: '密码需包含字母和数字，长度 6~64 位',
      trigger: 'blur'
    }
  ],
  adminInviteCode: [
    {
      validator: (_rule, value, callback) => {
        if (registerForm.useAdminInvite && !String(value || '').trim()) {
          callback(new Error('请输入管理员邀请码'))
        } else {
          callback()
        }
      },
      trigger: 'blur'
    }
  ],
  captchaCode: [{ required: true, message: '请输入图形验证码', trigger: 'blur' }]
}

async function loadCaptcha() {
  captchaLoading.value = true
  captchaError.value = false
  try {
    const res = await getCaptchaApi()
    captchaKey.value = res.data.captchaKey
    captchaImage.value = res.data.imageBase64
  } catch {
    captchaImage.value = ''
    captchaError.value = true
  } finally {
    captchaLoading.value = false
  }
}

async function loadDepartments() {
  try {
    const res = await getDepartmentsApi()
    if (Array.isArray(res.data) && res.data.length > 0) {
      departments.value = res.data
    }
  } catch {
    // 保留默认部门列表兜底
  }
}

function switchMode(nextMode: 'login' | 'register') {
  mode.value = nextMode
  loginForm.captchaCode = ''
  registerForm.captchaCode = ''
  nextTick(() => {
    loginFormRef.value?.clearValidate()
    registerFormRef.value?.clearValidate()
  })
  loadCaptcha()
}

function fillDemo(username: string, password: string, label?: string) {
  loginForm.username = username
  loginForm.password = password
  if (label) {
    ElMessage.info(`已填充「${label}」，请输入图形验证码登录`)
  }
  nextTick(() => {
    loginFormRef.value?.clearValidate(['username', 'password'])
    loginCaptchaInputRef.value?.focus?.()
  })
}

function handleDemoCommand(username: string) {
  for (const group of DEMO_ACCOUNT_GROUPS) {
    const found = group.accounts.find((a) => a.username === username)
    if (found) {
      fillDemo(found.username, found.password, found.label)
      return
    }
  }
}

function handleAdminInviteToggle(checked: string | number | boolean) {
  if (Boolean(checked)) {
    registerForm.department = '系统管理'
  } else {
    registerForm.adminInviteCode = ''
    registerForm.department = departments.value[0] || '行政部'
    registerFormRef.value?.clearValidate('adminInviteCode')
  }
}

async function handleLogin() {
  if (!loginFormRef.value) return
  const valid = await loginFormRef.value.validate().catch(() => false)
  if (!valid) return
  loading.value = true
  try {
    const res = await loginApi({
      username: loginForm.username,
      password: loginForm.password,
      captchaKey: captchaKey.value,
      captchaCode: loginForm.captchaCode
    })
    userStore.setAuth(res.data)
    ElMessage.success(`欢迎回来，${res.data.user.nickname}`)
    router.push('/chat')
  } catch {
    loginForm.captchaCode = ''
    loadCaptcha()
  } finally {
    loading.value = false
  }
}

async function handleRegister() {
  if (!registerFormRef.value) return
  const valid = await registerFormRef.value.validate().catch(() => false)
  if (!valid) return
  loading.value = true
  try {
    const res = await registerApi({
      username: registerForm.username,
      nickname: registerForm.nickname,
      jobTitle: registerForm.jobTitle.trim() || undefined,
      department: registerForm.useAdminInvite ? undefined : registerForm.department,
      password: registerForm.password,
      email: registerForm.email || undefined,
      adminInviteCode: registerForm.useAdminInvite
        ? registerForm.adminInviteCode.trim()
        : undefined,
      captchaKey: captchaKey.value,
      captchaCode: registerForm.captchaCode
    })
    saveUserAvatarId(res.data.user.username, registerForm.avatarId)
    userStore.setAuth(res.data)
    ElMessage.success('注册成功，已自动登录')
    router.push('/chat')
  } catch {
    registerForm.captchaCode = ''
    loadCaptcha()
  } finally {
    loading.value = false
  }
}

onMounted(() => {
  loadCaptcha()
  loadDepartments()
})
</script>

<style scoped>
.login-page {
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  background: radial-gradient(circle at 15% 20%, #eff6ff 0%, #f8fafc 45%, #f1f5f9 100%);
  padding: 24px;
}

.login-container {
  width: 100%;
  max-width: 1040px;
  display: grid;
  grid-template-columns: 1.08fr 0.92fr;
  background: #ffffff;
  border: 1px solid var(--kp-border);
  border-radius: 20px;
  overflow: hidden;
  box-shadow: 0 24px 60px -24px rgba(15, 23, 42, 0.14);
}

.login-hero {
  padding: 48px 44px;
  background: linear-gradient(155deg, #f8fbff 0%, #eef4ff 100%);
  border-right: 1px solid var(--kp-border-light);
  display: flex;
  flex-direction: column;
  justify-content: center;
}

.hero-brand {
  display: inline-flex;
  align-items: center;
  gap: 10px;
  font-size: 15px;
  font-weight: 700;
  color: var(--kp-text-primary);
  margin-bottom: 28px;
}

.hero-logo {
  width: 36px;
  height: 36px;
  border-radius: 10px;
  background: linear-gradient(135deg, #2563eb 0%, #3b82f6 100%);
  color: #fff;
  display: flex;
  align-items: center;
  justify-content: center;
  box-shadow: 0 6px 16px rgba(37, 99, 235, 0.25);
}

.hero-title {
  margin: 0;
  font-size: 30px;
  line-height: 1.3;
  font-weight: 700;
  letter-spacing: -0.02em;
  color: var(--kp-text-primary);
}

.hero-desc {
  margin: 14px 0 32px;
  font-size: 14px;
  line-height: 1.7;
  color: var(--kp-text-secondary);
}

.hero-features {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.feature-item {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  background: rgba(255, 255, 255, 0.8);
  border: 1px solid #e2e8f0;
  border-radius: 12px;
  padding: 12px 14px;
}

.feature-icon {
  font-size: 20px;
  color: var(--kp-primary);
  margin-top: 2px;
}

.feature-name {
  font-size: 13px;
  font-weight: 600;
  color: var(--kp-text-primary);
}

.feature-sub {
  font-size: 12px;
  color: var(--kp-text-secondary);
  margin-top: 2px;
}

.login-card {
  padding: 36px 36px;
  display: flex;
  flex-direction: column;
  justify-content: center;
}

.card-tabs {
  display: flex;
  gap: 6px;
  background: var(--kp-canvas);
  padding: 4px;
  border-radius: 10px;
  border: 1px solid var(--kp-border-light);
  margin-bottom: 20px;
}

.tab-btn {
  flex: 1;
  border: none;
  background: transparent;
  padding: 9px 12px;
  border-radius: 8px;
  font-size: 14px;
  font-weight: 500;
  color: var(--kp-text-secondary);
  cursor: pointer;
  transition: all 0.16s ease;
}

.tab-btn.is-active {
  background: #ffffff;
  color: var(--kp-primary);
  font-weight: 600;
  box-shadow: var(--kp-shadow-sm);
}

.login-helper-tip {
  margin-top: 12px;
  text-align: center;
  font-size: 12px;
  color: var(--kp-text-muted);
}

.form-row-2 {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 12px;
}

.register-avatar-row {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.register-avatar-btn {
  padding: 2px;
  border: none;
  border-radius: 50%;
  background: transparent;
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  transition: transform 0.15s ease, box-shadow 0.15s ease;
}

.register-avatar-btn:hover {
  transform: translateY(-1px);
}

.register-avatar-btn.is-active {
  box-shadow: 0 0 0 2px #ffffff, 0 0 0 4px var(--kp-primary);
}

.captcha-row {
  display: flex;
  align-items: center;
  gap: 10px;
  width: 100%;
}

.captcha-img-btn {
  width: 120px;
  height: 40px;
  flex-shrink: 0;
  padding: 0;
  border: 1px solid var(--kp-border);
  border-radius: 8px;
  background: #f8fafc;
  cursor: pointer;
  overflow: hidden;
  display: flex;
  align-items: center;
  justify-content: center;
}

.captcha-img-btn img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}

.invite-toggle-row {
  margin-bottom: 12px;
}

.demo-dropdown-wrap {
  margin-top: 14px;
  display: flex;
  justify-content: center;
}

.demo-trigger-btn {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 4px 10px;
  border: none;
  border-radius: 6px;
  background: transparent;
  color: var(--kp-text-muted);
  font-size: 12px;
  cursor: pointer;
  transition: color 0.15s ease, background-color 0.15s ease;
}

.demo-trigger-btn:hover {
  color: var(--kp-primary);
  background: var(--kp-primary-soft);
}

.demo-dropdown-menu {
  min-width: 248px;
  max-height: 360px;
  overflow-y: auto;
  background: #ffffff;
}

:global(.kp-demo-popper) {
  background: #ffffff !important;
  border: 1px solid #e2e8f0 !important;
  box-shadow: 0 12px 32px rgba(15, 23, 42, 0.16) !important;
  opacity: 1 !important;
}

:global(.kp-demo-popper .el-dropdown-menu) {
  background: #ffffff !important;
}

:deep(.demo-group-label) {
  font-size: 11px !important;
  font-weight: 600;
  color: var(--kp-text-muted) !important;
  padding-top: 6px !important;
  padding-bottom: 2px !important;
  cursor: default !important;
}

.demo-menu-row {
  width: 100%;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
}

.demo-menu-name {
  font-size: 12.5px;
  color: var(--kp-text-primary);
}

.demo-menu-id {
  font-size: 11.5px;
  color: var(--kp-text-muted);
  font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
}

.captcha-loading {
  font-size: 12px;
  color: var(--kp-text-muted);
}

.captcha-retry {
  font-size: 12px;
  font-weight: 500;
  color: var(--kp-primary);
}

.submit-btn {
  width: 100%;
  margin-top: 4px;
  height: 42px;
  font-weight: 600;
  border-radius: 10px;
}

@media (max-width: 860px) {
  .login-container {
    grid-template-columns: 1fr;
  }
  .login-hero {
    display: none;
  }
}
</style>
