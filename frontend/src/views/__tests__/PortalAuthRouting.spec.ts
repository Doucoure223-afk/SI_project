import { afterEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import { clearApiCredentials } from '../../services/api'
import StudentRequestsView from '../StudentRequestsView.vue'
import AdministrationView from '../AdministrationView.vue'

const fetchMock = vi.fn<typeof fetch>()

function jsonResponse(body: unknown, status = 200): Response {
  const serialized = JSON.stringify(body)
  return {
    ok: status >= 200 && status < 300,
    status,
    json: async () => body,
    text: async () => serialized,
  } as Response
}

describe('Cross-portal authentication and role routing', () => {
  afterEach(() => {
    fetchMock.mockReset()
    clearApiCredentials()
    vi.unstubAllGlobals()
  })

  it('recognizes a department head on the student portal and offers redirection', async () => {
    fetchMock.mockImplementation(async (input) => {
      const url = String(input)
      if (url.endsWith('/auth/me')) {
        return jsonResponse({
          id: 'u-1',
          login: 'chef.git',
          email: 'chef@example.test',
          statut: 'ACTIF',
          nom: 'Diallo',
          prenoms: 'Moussa',
          roles: ['RESPONSABLE_DEPARTEMENT'],
          permissions: [],
          departments: [],
        })
      }
      return { ok: false, status: 403, json: async () => ({}), text: async () => '' } as Response
    })
    vi.stubGlobal('fetch', fetchMock)

    const wrapper = mount(StudentRequestsView, {
      global: { stubs: { SkyLearnLayout: { template: '<div><slot /></div>' }, RouterLink: true } },
    })

    await wrapper.get('#student-login').setValue('chef.git')
    await wrapper.get('#student-password').setValue('secret')
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(wrapper.text()).toContain('Ces identifiants correspondent à un autre espace.')
    expect(wrapper.text()).toContain('Chef de département')
    expect(wrapper.text()).toContain('Ouvrir mon espace')
    expect(wrapper.text()).toContain('Revenir au choix de connexion')
  })

  it('recognizes a teacher on the student portal and offers redirection to teacher space', async () => {
    fetchMock.mockImplementation(async (input) => {
      const url = String(input)
      if (url.endsWith('/auth/me')) {
        return jsonResponse({
          id: 'u-2',
          login: 'prof.git',
          email: 'prof@example.test',
          statut: 'ACTIF',
          nom: 'Coulibaly',
          prenoms: 'Awa',
          roles: ['ENSEIGNANT'],
          permissions: [],
          departments: [],
        })
      }
      return { ok: false, status: 403, json: async () => ({}), text: async () => '' } as Response
    })
    vi.stubGlobal('fetch', fetchMock)

    const wrapper = mount(StudentRequestsView, {
      global: { stubs: { SkyLearnLayout: { template: '<div><slot /></div>' }, RouterLink: true } },
    })

    await wrapper.get('#student-login').setValue('prof.git')
    await wrapper.get('#student-password').setValue('secret')
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(wrapper.text()).toContain('Ces identifiants correspondent à un autre espace.')
    expect(wrapper.text()).toContain('Enseignant')
    expect(wrapper.text()).toContain('Ouvrir mon espace')
  })

  it('lets a multi-role user pick among authorized spaces on the admin portal', async () => {
    fetchMock.mockImplementation(async (input) => {
      const url = String(input)
      if (url.endsWith('/auth/me')) {
        return jsonResponse({
          id: 'u-3',
          login: 'multi.git',
          email: 'multi@example.test',
          statut: 'ACTIF',
          nom: 'Traoré',
          prenoms: 'Ibrahim',
          roles: ['RESPONSABLE_DEPARTEMENT', 'ENSEIGNANT'],
          permissions: [],
          departments: [],
        })
      }
      return { ok: false, status: 403, json: async () => ({}), text: async () => '' } as Response
    })
    vi.stubGlobal('fetch', fetchMock)

    const wrapper = mount(AdministrationView, {
      global: { stubs: { SkyLearnLayout: { template: '<div><slot /></div>' }, RouterLink: true } },
    })

    await wrapper.get('#admin-login').setValue('multi.git')
    await wrapper.get('#admin-password').setValue('secret')
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(wrapper.text()).toContain('Ouvrir Chef de département')
    expect(wrapper.text()).toContain('Ouvrir Enseignant')
  })

  it('displays explicit disabled-account message returned by the backend', async () => {
    fetchMock.mockResolvedValue(
      jsonResponse(
        { status: 403, code: 'ACCOUNT_DISABLED', message: 'Ce compte est désactivé. Contactez l\'administration.' },
        403,
      ),
    )
    vi.stubGlobal('fetch', fetchMock)

    const wrapper = mount(AdministrationView, {
      global: { stubs: { SkyLearnLayout: { template: '<div><slot /></div>' }, RouterLink: true } },
    })

    await wrapper.get('#admin-login').setValue('disabled.user')
    await wrapper.get('#admin-password').setValue('secret')
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(wrapper.get('[role="alert"]').text()).toContain('Ce compte est désactivé.')
  })
})
