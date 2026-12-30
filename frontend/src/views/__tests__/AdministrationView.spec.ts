import { afterEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import AdministrationView from '../AdministrationView.vue'
import { clearApiCredentials } from '../../services/api'

const fetchMock = vi.fn<typeof fetch>()

function response(body: unknown): Response {
  return { ok: true, status: 200, json: async () => body, text: async () => '' } as Response
}

describe('AdministrationView', () => {
  afterEach(() => {
    fetchMock.mockReset()
    clearApiCredentials()
    vi.unstubAllGlobals()
  })

  it('loads account provisioning options without prefilled demo credentials', async () => {
    fetchMock.mockImplementation(async (input) => {
      const url = String(input)
      if (url.endsWith('/admin/resources')) return response([{ name: 'etudiant', label: 'etudiant' }])
      if (url.endsWith('/admin/student-accounts/options')) return response([])
      if (url.endsWith('/admin/student-accounts/linked')) {
        return response([{ id: 'student-1', matricule: 'ENI-2026-001', nom: 'Traoré', prenoms: 'Aminata', login: 'etud' }])
      }
      if (url.endsWith('/admin/department-head-accounts/options')) {
        return response({
          teachers: [{ id: 'teacher-1', code: 'ENS-001', nom: 'Diallo', prenoms: 'Moussa', email: null }],
          departments: [{ id: 'department-1', code: 'INFO', label: 'Informatique' }],
        })
      }
      if (url.endsWith('/admin/teacher-accounts/options')) {
        return response({
          teachers: [{ id: 'teacher-2', code: 'ENS-002', nom: 'Coulibaly', prenoms: 'Awa', email: null }],
          linked: [],
        })
      }
      if (url.endsWith('/admin/etudiant/columns')) return response([])
      if (url.endsWith('/admin/etudiant?limit=100')) return response([])
      return response([])
    })
    vi.stubGlobal('fetch', fetchMock)
    const wrapper = mount(AdministrationView, {
      global: { stubs: { SkyLearnLayout: { template: '<div><slot /></div>' }, RouterLink: true } },
    })
    const login = wrapper.findAll('input')[0]
    const password = wrapper.findAll('input')[1]
    expect(login?.element.value).toBe('')
    expect(password?.element.value).toBe('')
    await login?.setValue('admin')
    await password?.setValue('change-me')
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(wrapper.text()).toContain('Créer un compte étudiant')
    expect(wrapper.text()).toContain('Aucun dossier étudiant actif sans compte')
    expect(wrapper.text()).toContain('Créer un compte de chef de département')
    expect(wrapper.text()).toContain('ENS-001 — Diallo Moussa')
    expect(wrapper.text()).toContain('Créer un compte enseignant')
    expect(wrapper.text()).toContain('ENS-002 — Coulibaly Awa')
    expect(wrapper.text()).toContain('Informatique')
    expect(wrapper.text()).toContain('Réinitialiser le mot de passe étudiant')
    expect(wrapper.text()).toContain('ENI-2026-001 — Traoré Aminata (etud)')

    await wrapper.get('#student-password-reset-account').setValue('student-1')
    await wrapper.get('#student-password-reset-password').setValue('Nouveau-secret-valide-2026!')
    await wrapper.get('#student-password-reset-form').trigger('submit')
    await flushPromises()

    const resetCall = fetchMock.mock.calls.find(([input]) =>
      String(input).endsWith('/admin/student-accounts/student-1/password'))
    expect(resetCall?.[1]?.method).toBe('PUT')
    expect(JSON.parse(String(resetCall?.[1]?.body))).toEqual({
      initialPassword: 'Nouveau-secret-valide-2026!',
    })
    expect(wrapper.text()).toContain('Mot de passe réinitialisé')

    await wrapper.findAll('[role="tab"], .eni-section-tab').find((b) => b.text().includes('Dossiers étudiants'))!.trigger('click')
    expect(wrapper.text()).toContain('Dossiers étudiants (Recherche & Création anti-doublon)')
  })
})
