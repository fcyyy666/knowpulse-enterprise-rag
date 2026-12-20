<template>
  <span
    class="kp-user-avatar"
    :style="{ width: `${size}px`, height: `${size}px` }"
    :title="preset.label"
  >
    <img
      :src="preset.src"
      :alt="preset.label"
      class="kp-user-avatar-img"
      draggable="false"
    />
  </span>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { getPresetAvatar } from '@/constants/avatars'

const props = withDefaults(
  defineProps<{
    avatarId?: string
    size?: number
  }>(),
  {
    avatarId: 'blue-tech',
    size: 36
  }
)

const preset = computed(() => getPresetAvatar(props.avatarId))
</script>

<style scoped>
.kp-user-avatar {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border-radius: 50%;
  overflow: hidden;
  flex-shrink: 0;
  background: #f1f5f9;
  box-shadow: inset 0 0 0 1px rgba(15, 23, 42, 0.08);
}

.kp-user-avatar-img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
  user-select: none;
}
</style>
