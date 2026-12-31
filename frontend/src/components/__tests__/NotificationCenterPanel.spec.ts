import { describe, expect, it, vi, afterEach } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import NotificationCenterPanel from '../NotificationCenterPanel.vue'
import { notificationsApi } from '../../services/api'

describe('NotificationCenterPanel', () => {
  afterEach(() => {
    vi.restoreAllMocks()
  })

  it('displays active notifications, opens detail, and supports archives tab', async () => {
    const listSpy = vi.spyOn(notificationsApi, 'list').mockResolvedValue({
      items: [
        {
          id: 'n-1',
          canal: 'PORTAIL',
          titre: 'Délibération S1 publiée',
          message: 'Les résultats du semestre 1 sont disponibles.',
          objet_type: 'DELIBERATION',
          objet_id: null,
          type_code: 'DELIBERATION',
          type_label: 'Délibération',
          statut: 'NON_LUE',
          date_creation: '2026-12-30T10:00:00Z',
          date_lecture: null,
          archive_le: null,
          masquee_le: null,
          archived: false,
          hidden: false,
        },
      ],
      unreadCount: 1,
      activeCount: 1,
      archivedCount: 2,
      types: [{ code: 'DELIBERATION', label: 'Délibération' }],
    })
    const markReadSpy = vi.spyOn(notificationsApi, 'markRead').mockResolvedValue({ id: 'n-1', status: 'LUE' })

    const wrapper = mount(NotificationCenterPanel)
    await flushPromises()

    expect(wrapper.text()).toContain('Délibération S1 publiée')
    expect(wrapper.text()).toContain('1 non lue(s)')
    expect(wrapper.text()).toContain('Archives & masquées')

    await wrapper.findAll('button').find((b) => b.text().trim() === 'Détail')!.trigger('click')
    await flushPromises()

    expect(markReadSpy).toHaveBeenCalledWith('n-1')
    expect(wrapper.find('[role="dialog"]').text()).toContain('Les résultats du semestre 1 sont disponibles.')

    await wrapper.findAll('button').find((b) => b.text().includes('Archives & masquées'))!.trigger('click')
    await flushPromises()

    expect(listSpy).toHaveBeenLastCalledWith(expect.objectContaining({ vue: 'ARCHIVES' }))
  })
})
