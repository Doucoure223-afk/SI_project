import { flushPromises, mount, RouterLinkStub } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import HomeView from '../HomeView.vue'

vi.mock('../../services/api', () => ({
  getDashboard: vi.fn<() => Promise<unknown>>(),
  authApi: { me: vi.fn<() => Promise<unknown>>() },
}))

import { authApi, getDashboard } from '../../services/api'

const dashboard = {
  academicYear: '2026-2027',
  students: 1284,
  teachers: 86,
  programmes: 12,
  plannedCourses: 3,
  agenda: [
    {
      id: 'session-1', date: '2026-12-31', start_time: '08:30:00', end_time: '10:30:00',
      title: 'Systèmes de bases de données', promotion: 'Licence Informatique · L2',
      room: 'Salle B-204', teacher: 'A. Diallo', type: 'COURS', statut: 'PLANIFIEE',
    },
    {
      id: 'session-2', date: '2027-01-02', start_time: '11:00:00', end_time: '13:00:00',
      title: 'Réseaux et télécommunications', promotion: 'Licence Informatique · L3',
      room: 'Laboratoire réseau', teacher: 'M. Traoré', type: 'TP', statut: 'PLANIFIEE',
    },
  ],
}

describe('HomeView', () => {
  beforeEach(() => {
    vi.mocked(getDashboard).mockResolvedValue(dashboard)
    vi.mocked(authApi.me).mockResolvedValue({
      id: 'user-1', login: 'admin', email: 'admin@example.test', statut: 'ACTIF',
      nom: 'Diallo', prenoms: 'Aminata', roles: ['ADMIN'], permissions: [], departments: [],
    })
  })

  it('shows live dashboard metrics and filters the agenda', async () => {
    const wrapper = mount(HomeView, { global: { stubs: { RouterLink: RouterLinkStub } } })
    await flushPromises()

    expect(wrapper.text()).toContain('Étudiants')
    expect(wrapper.text()).toContain('1 284')
    expect(wrapper.text()).toContain('2026-2027')
    expect(wrapper.text()).toContain('Systèmes de bases de données')

    await wrapper.get('input[aria-label="Rechercher une séance"]').setValue('Réseaux')

    expect(wrapper.text()).toContain('Réseaux et télécommunications')
    expect(wrapper.text()).not.toContain('Systèmes de bases de données')
  })

  it('shows a clear message when the agenda search has no match', async () => {
    const wrapper = mount(HomeView, { global: { stubs: { RouterLink: RouterLinkStub } } })
    await flushPromises()

    await wrapper.get('input[aria-label="Rechercher une séance"]').setValue('introuvable')

    expect(wrapper.text()).toContain('Aucun résultat')
    expect(wrapper.text()).toContain('Essayez un autre terme de recherche.')
  })
})
