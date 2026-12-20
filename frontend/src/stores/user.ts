import { defineStore } from 'pinia'
import { computed, ref } from 'vue'
import { getMeApi, logoutApi, type AuthResponse, type UserInfo } from '@/api/auth'
import { loadUserAvatarId, saveUserAvatarId } from '@/constants/avatars'

const TOKEN_KEY = 'kp_token'
const USER_KEY = 'kp_user'

function loadStoredUser(): UserInfo | null {
  try {
    const raw = localStorage.getItem(USER_KEY)
    return raw ? (JSON.parse(raw) as UserInfo) : null
  } catch {
    return null
  }
}

export const useUserStore = defineStore('user', () => {
  const token = ref<string>(localStorage.getItem(TOKEN_KEY) || '')
  const userInfo = ref<UserInfo | null>(loadStoredUser())
  const avatarId = ref<string>(loadUserAvatarId(userInfo.value?.username, userInfo.value?.role))

  const isLoggedIn = computed(() => Boolean(token.value))
  const isAdmin = computed(() => userInfo.value?.role === 'ADMIN')

  function syncAvatarFromUser() {
    avatarId.value = loadUserAvatarId(userInfo.value?.username, userInfo.value?.role)
  }

  function setAuth(payload: AuthResponse) {
    token.value = payload.token
    userInfo.value = payload.user
    localStorage.setItem(TOKEN_KEY, payload.token)
    localStorage.setItem(USER_KEY, JSON.stringify(payload.user))
    syncAvatarFromUser()
  }

  async function refreshProfile() {
    if (!token.value) return
    const res = await getMeApi()
    userInfo.value = res.data
    localStorage.setItem(USER_KEY, JSON.stringify(res.data))
    syncAvatarFromUser()
  }

  function setAvatar(id: string) {
    const username = userInfo.value?.username
    if (username) {
      saveUserAvatarId(username, id)
    }
    avatarId.value = id
  }

  async function logout(notifyServer = true) {
    const currentToken = token.value
    if (notifyServer && currentToken) {
      await logoutApi(currentToken).catch(() => {})
    }
    token.value = ''
    userInfo.value = null
    avatarId.value = 'blue-tech'
    localStorage.removeItem(TOKEN_KEY)
    localStorage.removeItem(USER_KEY)
  }

  return { token, userInfo, avatarId, isLoggedIn, isAdmin, setAuth, refreshProfile, setAvatar, logout }
})
