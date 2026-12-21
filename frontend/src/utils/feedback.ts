import { reactive } from 'vue'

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
  errorDetail: ErrorDetailInfo | null
}>({
  toasts: [],
  confirm: null,
  errorDetail: null,
})

let confirmResolver: ((accepted: boolean) => void) | null = null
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
  feedbackState.confirm = null
  feedbackState.errorDetail = null
}
