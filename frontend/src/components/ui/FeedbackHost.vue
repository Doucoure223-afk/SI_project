<script setup lang="ts">
import { nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import {
  closeErrorDetail,
  dismissToast,
  feedbackState,
  resolveConfirmation,
  resolveInput,
  setFeedbackHostMounted,
  type FeedbackKind,
} from '../../utils/feedback'

const confirmButtonRef = ref<HTMLButtonElement | null>(null)
const promptInputRef = ref<HTMLTextAreaElement | null>(null)
const promptValue = ref('')
const promptError = ref('')
const errorCloseButtonRef = ref<HTMLButtonElement | null>(null)
let lastFocusedElement: HTMLElement | null = null

const kindLabels: Record<FeedbackKind, { label: string; icon: string; alertClass: string }> = {
  success: { label: 'Succès', icon: 'fas fa-check-circle', alertClass: 'alert-success' },
  info: { label: 'Information', icon: 'fas fa-info-circle', alertClass: 'alert-info' },
  warning: { label: 'Avertissement', icon: 'fas fa-exclamation-triangle', alertClass: 'alert-warning' },
  error: { label: 'Erreur', icon: 'fas fa-times-circle', alertClass: 'alert-danger' },
}

watch(
  () => feedbackState.confirm?.open,
  async (open) => {
    if (open) {
      lastFocusedElement = document.activeElement as HTMLElement | null
      await nextTick()
      confirmButtonRef.value?.focus()
    } else if (lastFocusedElement && typeof lastFocusedElement.focus === 'function') {
      lastFocusedElement.focus()
      lastFocusedElement = null
    }
  },
)

watch(
  () => feedbackState.errorDetail,
  async (detail) => {
    if (detail) {
      lastFocusedElement = document.activeElement as HTMLElement | null
      await nextTick()
      errorCloseButtonRef.value?.focus()
    } else if (lastFocusedElement && typeof lastFocusedElement.focus === 'function') {
      lastFocusedElement.focus()
      lastFocusedElement = null
    }
  },
)

watch(
  () => feedbackState.prompt?.open,
  async (open) => {
    if (open) {
      promptValue.value = ''
      promptError.value = ''
      lastFocusedElement = document.activeElement as HTMLElement | null
      await nextTick()
      promptInputRef.value?.focus()
    } else if (lastFocusedElement && typeof lastFocusedElement.focus === 'function') {
      lastFocusedElement.focus()
      lastFocusedElement = null
    }
  },
)

function submitPrompt() {
  if (feedbackState.prompt?.required && !promptValue.value.trim()) {
    promptError.value = 'Ce champ est obligatoire.'
    promptInputRef.value?.focus()
    return
  }
  resolveInput(promptValue.value)
}

function handleKeydown(event: KeyboardEvent) {
  if (event.key !== 'Escape') return
  if (feedbackState.errorDetail) {
    closeErrorDetail()
    return
  }
  if (feedbackState.prompt?.open) {
    resolveInput(null)
    return
  }
  if (feedbackState.confirm?.open) {
    resolveConfirmation(false)
  }
}

onMounted(() => {
  setFeedbackHostMounted(true)
  if (typeof window !== 'undefined') {
    window.addEventListener('keydown', handleKeydown)
  }
})

onBeforeUnmount(() => {
  setFeedbackHostMounted(false)
  if (typeof window !== 'undefined') {
    window.removeEventListener('keydown', handleKeydown)
  }
})
</script>

<template>
  <div class="eni-feedback-host">
    <div
      v-if="feedbackState.toasts.length"
      class="eni-toast-stack"
      aria-live="polite"
      aria-atomic="false"
    >
      <div
        v-for="toast in feedbackState.toasts"
        :key="toast.id"
        class="alert eni-toast-item shadow-sm d-flex align-items-start gap-2 mb-2"
        :class="kindLabels[toast.kind].alertClass"
        :role="toast.kind === 'error' || toast.kind === 'warning' ? 'alert' : 'status'"
      >
        <i :class="kindLabels[toast.kind].icon" class="mt-1" aria-hidden="true" />
        <div class="flex-grow-1 small">
          <div class="fw-semibold">
            {{ toast.title ?? kindLabels[toast.kind].label }}
          </div>
          <div>{{ toast.message }}</div>
        </div>
        <button
          type="button"
          class="btn-close btn-sm"
          aria-label="Fermer la notification"
          @click="dismissToast(toast.id)"
        />
      </div>
    </div>

    <div
      v-if="feedbackState.confirm?.open"
      class="eni-modal-backdrop"
      role="presentation"
      @click.self="resolveConfirmation(false)"
    >
      <div
        class="eni-modal-dialog card shadow"
        role="dialog"
        aria-modal="true"
        aria-labelledby="eni-confirm-title"
        aria-describedby="eni-confirm-message"
      >
        <div class="card-header d-flex justify-content-between align-items-center">
          <h2 id="eni-confirm-title" class="h6 mb-0">{{ feedbackState.confirm.title }}</h2>
          <button
            type="button"
            class="btn-close"
            aria-label="Fermer"
            @click="resolveConfirmation(false)"
          />
        </div>
        <div class="card-body">
          <p id="eni-confirm-message" class="mb-0">{{ feedbackState.confirm.message }}</p>
        </div>
        <div class="card-footer d-flex justify-content-end gap-2">
          <button
            type="button"
            class="btn btn-outline-secondary btn-sm"
            @click="resolveConfirmation(false)"
          >
            {{ feedbackState.confirm.cancelLabel }}
          </button>
          <button
            ref="confirmButtonRef"
            type="button"
            class="btn btn-sm"
            :class="feedbackState.confirm.tone === 'danger' ? 'btn-danger' : feedbackState.confirm.tone === 'warning' ? 'btn-warning' : 'btn-primary'"
            @click="resolveConfirmation(true)"
          >
            {{ feedbackState.confirm.confirmLabel }}
          </button>
        </div>
      </div>
    </div>

    <div
      v-if="feedbackState.prompt?.open"
      class="eni-modal-backdrop"
      role="presentation"
      @click.self="resolveInput(null)"
    >
      <form
        class="eni-modal-dialog card shadow"
        role="dialog"
        aria-modal="true"
        aria-labelledby="eni-prompt-title"
        aria-describedby="eni-prompt-message"
        @submit.prevent="submitPrompt"
      >
        <div class="card-header d-flex justify-content-between align-items-center">
          <h2 id="eni-prompt-title" class="h6 mb-0">{{ feedbackState.prompt.title }}</h2>
          <button
            type="button"
            class="btn-close"
            aria-label="Fermer"
            @click="resolveInput(null)"
          />
        </div>
        <div class="card-body">
          <p id="eni-prompt-message" class="small text-muted mb-2">{{ feedbackState.prompt.message }}</p>
          <label class="form-label small fw-semibold" for="eni-prompt-input">
            {{ feedbackState.prompt.label }}
            <span v-if="feedbackState.prompt.required" class="text-danger">*</span>
          </label>
          <textarea
            id="eni-prompt-input"
            ref="promptInputRef"
            v-model="promptValue"
            class="form-control form-control-sm"
            rows="3"
            :placeholder="feedbackState.prompt.placeholder"
            @input="promptError = ''"
          />
          <p v-if="promptError" class="text-danger small mt-1 mb-0" role="alert">{{ promptError }}</p>
        </div>
        <div class="card-footer d-flex justify-content-end gap-2">
          <button
            type="button"
            class="btn btn-outline-secondary btn-sm"
            @click="resolveInput(null)"
          >
            {{ feedbackState.prompt.cancelLabel }}
          </button>
          <button
            type="submit"
            class="btn btn-sm"
            :class="feedbackState.prompt.tone === 'danger' ? 'btn-danger' : feedbackState.prompt.tone === 'warning' ? 'btn-warning' : 'btn-primary'"
          >
            {{ feedbackState.prompt.confirmLabel }}
          </button>
        </div>
      </form>
    </div>

    <div
      v-if="feedbackState.errorDetail"
      class="eni-modal-backdrop"
      role="presentation"
      @click.self="closeErrorDetail"
    >
      <div
        class="eni-modal-dialog card shadow"
        role="dialog"
        aria-modal="true"
        aria-labelledby="eni-error-detail-title"
      >
        <div class="card-header d-flex justify-content-between align-items-center">
          <h2 id="eni-error-detail-title" class="h6 mb-0">
            <i class="fas fa-info-circle me-2" aria-hidden="true" />
            {{ feedbackState.errorDetail.title }}
          </h2>
          <button
            type="button"
            class="btn-close"
            aria-label="Fermer"
            @click="closeErrorDetail"
          />
        </div>
        <div class="card-body small">
          <p class="mb-2">{{ feedbackState.errorDetail.message }}</p>
          <dl class="mb-0">
            <template v-if="feedbackState.errorDetail.code">
              <dt>Code de référence</dt>
              <dd>{{ feedbackState.errorDetail.code }}</dd>
            </template>
            <template v-if="feedbackState.errorDetail.cause">
              <dt>Cause identifiée</dt>
              <dd>{{ feedbackState.errorDetail.cause }}</dd>
            </template>
            <template v-if="feedbackState.errorDetail.consequences">
              <dt>Conséquences</dt>
              <dd>{{ feedbackState.errorDetail.consequences }}</dd>
            </template>
            <template v-if="feedbackState.errorDetail.action">
              <dt>Action recommandée</dt>
              <dd class="mb-0">{{ feedbackState.errorDetail.action }}</dd>
            </template>
          </dl>
        </div>
        <div class="card-footer d-flex justify-content-end">
          <button
            ref="errorCloseButtonRef"
            type="button"
            class="btn btn-primary btn-sm"
            @click="closeErrorDetail"
          >
            Fermer
          </button>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.eni-toast-stack {
  position: fixed;
  right: 1rem;
  bottom: 1rem;
  z-index: 1080;
  max-width: min(420px, calc(100vw - 2rem));
}
.eni-modal-backdrop {
  position: fixed;
  inset: 0;
  z-index: 1090;
  background: rgba(15, 23, 42, 0.55);
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 1rem;
}
.eni-modal-dialog {
  width: 100%;
  max-width: 480px;
}
</style>
