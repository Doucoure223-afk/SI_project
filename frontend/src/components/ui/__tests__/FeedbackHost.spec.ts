import { afterEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import FeedbackHost from '../FeedbackHost.vue'
import StateNotice from '../StateNotice.vue'
import {
  askConfirmation,
  askInput,
  clearAllFeedback,
  feedbackState,
  pushToast,
} from '../../../utils/feedback'

describe('FeedbackHost and StateNotice', () => {
  afterEach(() => {
    clearAllFeedback()
  })

  it('displays and dismisses toasts and clears them on navigation cleanup', async () => {
    const wrapper = mount(FeedbackHost)
    pushToast({ kind: 'success', message: 'Demande transmise.' })
    await flushPromises()
    expect(wrapper.text()).toContain('Demande transmise.')

    clearAllFeedback()
    await flushPromises()
    expect(wrapper.text()).not.toContain('Demande transmise.')
  })

  it('resolves confirmation dialog via Confirm, Cancel, backdrop click, and Escape key', async () => {
    const wrapper = mount(FeedbackHost)

    const p1 = askConfirmation({
      title: 'Publier',
      message: 'Confirmer la publication ?',
      confirmLabel: 'Publier',
    })
    await flushPromises()
    expect(wrapper.get('[role="dialog"]').text()).toContain('Confirmer la publication ?')
    await wrapper.findAll('button').find((b) => b.text() === 'Publier')!.trigger('click')
    expect(await p1).toBe(true)

    const p2 = askConfirmation({
      title: 'Fermer',
      message: 'Fermer l’accès ?',
    })
    await flushPromises()
    window.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape' }))
    expect(await p2).toBe(false)
    expect(feedbackState.confirm).toBeNull()

    const p3 = askConfirmation({
      title: 'Backdrop',
      message: 'Test clic extérieur',
    })
    await flushPromises()
    await wrapper.get('.eni-modal-backdrop').trigger('click')
    expect(await p3).toBe(false)
  })

  it('opens structured error details from StateNotice and emits retry', async () => {
    const onRetry = vi.fn<() => void>()
    const host = mount(FeedbackHost)
    const notice = mount(StateNotice, {
      props: {
        kind: 'error',
        title: 'Chargement impossible',
        message: 'Le service ne répond pas.',
        retryLabel: 'Réessayer',
        detail: {
          title: 'Détails de l’incident',
          message: 'Le serveur API est momentanément inaccessible.',
          code: 'NET_UNAVAILABLE',
          cause: 'Connexion réseau interrompue.',
          action: 'Vérifiez votre connexion puis cliquez sur Réessayer.',
        },
      },
      attrs: { onRetry },
    })

    await notice.findAll('button').find((b) => b.text() === 'Réessayer')!.trigger('click')
    expect(onRetry).toHaveBeenCalledTimes(1)

    await notice.findAll('button').find((b) => b.text().includes('Plus d’informations'))!.trigger('click')
    await flushPromises()
    expect(host.get('[role="dialog"]').text()).toContain('NET_UNAVAILABLE')
    expect(host.get('[role="dialog"]').text()).toContain('Connexion réseau interrompue.')
  })

  it('validates and resolves accessible input dialog via submit and Escape key', async () => {
    const wrapper = mount(FeedbackHost)

    const p1 = askInput({
      title: 'Motif du rejet',
      message: 'Précisez le motif.',
      label: 'Motif',
      required: true,
    })
    await flushPromises()

    await wrapper.get('form[role="dialog"]').trigger('submit')
    expect(wrapper.text()).toContain('Ce champ est obligatoire.')

    await wrapper.get('#eni-prompt-input').setValue('  Notes incomplètes  ')
    await wrapper.get('form[role="dialog"]').trigger('submit')
    expect(await p1).toBe('Notes incomplètes')

    const p2 = askInput({
      title: 'Annulation',
      message: 'Test Escape',
      label: 'Motif',
    })
    await flushPromises()
    window.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape' }))
    expect(await p2).toBeNull()
  })
})
