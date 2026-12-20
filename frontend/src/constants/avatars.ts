import avatar1 from '@/assets/avatars/avatar-1.jpg'
import avatar2 from '@/assets/avatars/avatar-2.jpg'
import avatar3 from '@/assets/avatars/avatar-3.jpg'
import avatar4 from '@/assets/avatars/avatar-4.jpg'
import avatar5 from '@/assets/avatars/avatar-5.jpg'
import avatar6 from '@/assets/avatars/avatar-6.jpg'

export interface PresetAvatar {
  id: string
  label: string
  src: string
}

export const PRESET_AVATARS: PresetAvatar[] = [
  { id: 'indigo-lead', label: '沉稳主管', src: avatar1 },
  { id: 'blue-tech', label: '极客研发', src: avatar2 },
  { id: 'pink-care', label: '知性人事', src: avatar3 },
  { id: 'emerald-hr', label: '清新行政', src: avatar4 },
  { id: 'orange-ops', label: '活力产品', src: avatar5 },
  { id: 'violet-pm', label: '优雅财务', src: avatar6 }
]

const AVATAR_MAP = new Map(PRESET_AVATARS.map((item) => [item.id, item]))

export function getPresetAvatar(id?: string): PresetAvatar {
  if (id && AVATAR_MAP.has(id)) {
    return AVATAR_MAP.get(id)!
  }
  return PRESET_AVATARS[0]
}

export function getDefaultAvatarId(username?: string, role?: string): string {
  if (username === 'admin' || role === 'ADMIN') return 'indigo-lead'
  if (username === 'employee') return 'blue-tech'
  if (username === 'dev_li') return 'orange-ops'
  if (username === 'hr_wang') return 'pink-care'
  if (!username) return 'blue-tech'

  let hash = 0
  for (let i = 0; i < username.length; i++) {
    hash = (hash * 31 + username.charCodeAt(i)) >>> 0
  }
  return PRESET_AVATARS[hash % PRESET_AVATARS.length].id
}

export function loadUserAvatarId(username?: string, role?: string): string {
  if (username) {
    const saved = localStorage.getItem(`kp_avatar_${username}`)
    if (saved && AVATAR_MAP.has(saved)) {
      return saved
    }
  }
  return getDefaultAvatarId(username, role)
}

export function saveUserAvatarId(username: string, avatarId: string): void {
  if (!username || !AVATAR_MAP.has(avatarId)) return
  localStorage.setItem(`kp_avatar_${username}`, avatarId)
}
