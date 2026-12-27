import { reactive, watch, type Ref } from 'vue'

export type FeedbackKind = 'success' | 'info' | 'warning' | 'error'

export type ToastItem = {
  id: number
  kind: FeedbackKind
  title?: string
  message: string
}

export type ConfirmOptions = {
  title: string
  message: string
  confirmLabel?: string
  cancelLabel?: string
  tone?: 'primary' | 'danger' | 'warning'
}

export type PromptOptions = {
  title: string
  message: string
  label: string
  placeholder?: string
  confirmLabel?: string
  cancelLabel?: string
  required?: boolean
  tone?: 'primary' | 'danger' | 'warning'
}

export type ErrorDetailInfo = {
  title: string
  message: string
  code?: string
  cause?: string
  consequences?: string
  action?: string
}

let nextToastId = 1
const toastTimers = new Map<number, ReturnType<typeof setTimeout>>()

export const feedbackState = reactive<{
  toasts: ToastItem[]
  confirm: (ConfirmOptions & { open: boolean }) | null
  prompt: (PromptOptions & { open: boolean }) | null
  errorDetail: ErrorDetailInfo | null
}>({
  toasts: [],
  confirm: null,
  prompt: null,
  errorDetail: null,
})

let confirmResolver: ((accepted: boolean) => void) | null = null
let promptResolver: ((value: string | null) => void) | null = null
let feedbackHostMounted = false

export function setFeedbackHostMounted(mounted: boolean): void {
  feedbackHostMounted = mounted
}

export function pushToast(input: {
  kind: FeedbackKind
  title?: string
  message: string
  durationMs?: number
}): number {
  const id = nextToastId++
  feedbackState.toasts.push({
    id,
    kind: input.kind,
    title: input.title,
    message: input.message,
  })
  const duration = input.durationMs ?? (input.kind === 'error' || input.kind === 'warning' ? 8000 : 5000)
  if (duration > 0 && typeof setTimeout !== 'undefined') {
    const timer = setTimeout(() => dismissToast(id), duration)
    toastTimers.set(id, timer)
  }
  return id
}

export function dismissToast(id: number): void {
  const timer = toastTimers.get(id)
  if (timer) {
    clearTimeout(timer)
    toastTimers.delete(id)
  }
  const index = feedbackState.toasts.findIndex((item) => item.id === id)
  if (index >= 0) {
    feedbackState.toasts.splice(index, 1)
  }
}

export function askConfirmation(options: ConfirmOptions): Promise<boolean> {
  if (!feedbackHostMounted) {
    return Promise.resolve(true)
  }
  if (confirmResolver) {
    confirmResolver(false)
    confirmResolver = null
  }
  feedbackState.confirm = {
    open: true,
    title: options.title,
    message: options.message,
    confirmLabel: options.confirmLabel ?? 'Confirmer',
    cancelLabel: options.cancelLabel ?? 'Annuler',
    tone: options.tone ?? 'primary',
  }
  return new Promise<boolean>((resolve) => {
    confirmResolver = resolve
  })
}

export function resolveConfirmation(accepted: boolean): void {
  feedbackState.confirm = null
  const resolver = confirmResolver
  confirmResolver = null
  if (resolver) resolver(accepted)
}

export function askInput(options: PromptOptions): Promise<string | null> {
  if (!feedbackHostMounted) {
    if (typeof window !== 'undefined' && typeof window.prompt === 'function') {
      const val = window.prompt(options.label)
      return Promise.resolve(val === null ? null : val.trim())
    }
    return Promise.resolve(null)
  }
  if (promptResolver) {
    promptResolver(null)
    promptResolver = null
  }
  feedbackState.prompt = {
    open: true,
    title: options.title,
    message: options.message,
    label: options.label,
    placeholder: options.placeholder ?? '',
    confirmLabel: options.confirmLabel ?? 'Valider',
    cancelLabel: options.cancelLabel ?? 'Annuler',
    required: options.required ?? true,
    tone: options.tone ?? 'primary',
  }
  return new Promise<string | null>((resolve) => {
    promptResolver = resolve
  })
}

export function resolveInput(value: string | null): void {
  feedbackState.prompt = null
  const resolver = promptResolver
  promptResolver = null
  if (resolver) resolver(value === null ? null : value.trim())
}

export function openErrorDetail(detail: ErrorDetailInfo): void {
  feedbackState.errorDetail = detail
}

export function closeErrorDetail(): void {
  feedbackState.errorDetail = null
}

export function clearAllFeedback(): void {
  for (const timer of toastTimers.values()) {
    clearTimeout(timer)
  }
  toastTimers.clear()
  feedbackState.toasts.splice(0, feedbackState.toasts.length)
  if (confirmResolver) {
    confirmResolver(false)
    confirmResolver = null
  }
  if (promptResolver) {
    promptResolver(null)
    promptResolver = null
  }
  feedbackState.confirm = null
  feedbackState.prompt = null
  feedbackState.errorDetail = null
}

export function watchFeedbackToast(
  source: Ref<string>,
  kind: FeedbackKind,
  title?: string,
): void {
  watch(source, (next) => {
    const clean = next.trim()
    if (!clean) return
    pushToast({
      kind,
      title: title ?? (kind === 'error' ? 'Action impossible' : kind === 'success' ? 'Confirmation' : undefined),
      message: clean,
    })
  })
}
