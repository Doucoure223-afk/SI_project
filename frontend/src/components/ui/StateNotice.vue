<script setup lang="ts">
defineProps<{
  kind: 'loading' | 'empty' | 'error' | 'forbidden'
  title?: string
  message: string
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
    <div v-if="$slots.actions" class="mt-2">
      <slot name="actions" />
    </div>
  </div>
</template>
