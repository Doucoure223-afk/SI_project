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
      if (url.endsWith('/admin/students')) {
        return response([{
          id: 'student-record-1', matricule: 'ENI-2026-001', nom: 'Traoré', prenoms: 'Aminata',
          date_naissance: '2004-05-12', email: 'aminata@example.test', telephone: '+223 70 00 00 00',
          statut: 'ACTIF', account_id: 'account-1', account_login: 'aminata', account_statut: 'ACTIF',
          account_last_login: '2026-12-30T10:30:00', numero_inscription: 'INS-2026-001',
          date_inscription: '2026-10-10', enrollment_status: 'VALIDEE', academic_year: '2026-2027',
          department_code: 'INFO', department: 'Informatique', filiere: 'Génie logiciel',
          programme_code: 'LIC-GL', programme_version: '2026.1', class_label: 'Licence 2', class_level: 'L2',
        }])
      }
      if (url.endsWith('/admin/etudiant/columns')) return response([])
      if (url.endsWith('/admin/etudiant?limit=100')) return response([])
      return response([])
    })
    vi.stubGlobal('fetch', fetchMock)
    const wrapper = mount(AdministrationView, {
      global: {
        stubs: {
          SkyLearnLayout: { template: '<div><nav><slot name="navigation" :close-sidebar="() => {}" /></nav><slot /></div>' },
          RouterLink: true,
        },
      },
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
    expect(wrapper.text()).toContain('Télécharger PDF')
    expect(wrapper.text()).toContain('Réinitialiser le mot de passe étudiant')
    expect(wrapper.text()).toContain('ENI-2026-001 — Traoré Aminata (etud)')

    const writtenDocument = vi.fn<(html: string) => void>()
    const print = vi.fn<() => void>()
    const printWindow = {
      document: { open: vi.fn<() => void>(), write: writtenDocument, close: vi.fn<() => void>() },
      focus: vi.fn<() => void>(),
      print,
    } as unknown as Window
    const openWindow = vi.spyOn(window, 'open').mockReturnValue(printWindow)
    vi.useFakeTimers()
    await wrapper.get('[aria-label="Télécharger la fiche PDF de Aminata Traoré"]').trigger('click')
    expect(openWindow).toHaveBeenCalledWith('', '_blank')
    expect(String(writtenDocument.mock.calls[0]?.[0])).toContain('Génie logiciel')
    expect(String(writtenDocument.mock.calls[0]?.[0])).toContain('2026-2027')
    await vi.advanceTimersByTimeAsync(250)
    expect(print).toHaveBeenCalledOnce()
    vi.useRealTimers()

    await wrapper.get('.eni-subfilter-pill[aria-pressed="false"]').trigger('click')
    expect(wrapper.text()).toContain('Créer un compte enseignant')
    expect(wrapper.text()).toContain('ENS-002 — Coulibaly Awa')

    await wrapper.findAll('.eni-subfilter-pill').find((button) => button.text().includes('Chefs de département'))!.trigger('click')
    expect(wrapper.text()).toContain('Créer un compte de chef de département')
    expect(wrapper.text()).toContain('ENS-001 — Diallo Moussa')
    expect(wrapper.text()).toContain('Informatique')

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

    await wrapper.findAll('a, [role="tab"], .eni-section-tab').find((b) => b.text().includes('Dossiers étudiants'))!.trigger('click')
    expect(wrapper.text()).toContain('Dossiers étudiants')
    expect(wrapper.text()).toContain('Créer un dossier, vérifier les doublons et retrouver un étudiant.')
  })
})
