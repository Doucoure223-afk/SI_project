<script setup lang="ts">
import { openErrorDetail, type ErrorDetailInfo } from '../../utils/feedback'

defineProps<{
  kind: 'loading' | 'empty' | 'error' | 'forbidden'
  title?: string
  message: string
  detail?: ErrorDetailInfo
  retryLabel?: string
}>()

const emit = defineEmits<{
  retry: []
}>()
</script>

<template>
  <div
    class="eni-state-notice"
    :class="`eni-state-${kind}`"
    :role="kind === 'error' || kind === 'forbidden' ? 'alert' : 'status'"
    aria-live="polite"
  >
    <p v-if="title" class="fw-semibold mb-1">{{ title }}</p>
    <p class="mb-0">{{ message }}</p>
    <div v-if="$slots.actions || detail || retryLabel" class="mt-2 d-flex flex-wrap gap-2">
      <slot name="actions" />
      <button
        v-if="retryLabel"
        type="button"
        class="btn btn-outline-primary btn-sm"
        @click="emit('retry')"
      >
        {{ retryLabel }}
      </button>
      <button
        v-if="detail"
        type="button"
        class="btn btn-link btn-sm p-0"
        @click="openErrorDetail(detail)"
      >
        Plus d’informations
      </button>
    </div>
  </div>
</template>
