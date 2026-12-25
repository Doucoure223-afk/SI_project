import { afterEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import { clearApiCredentials } from '../../services/api'
import StudentRequestsView from '../StudentRequestsView.vue'

const fetchMock = vi.fn<typeof fetch>()
const layoutStub = {
  props: {
    showNavigation: { type: Boolean, default: true },
    userLabel: { type: String, default: '' },
  },
  methods: { closeSidebar() {} },
  template: '<div :data-navigation-visible="showNavigation" :data-user-label="userLabel"><aside v-if="showNavigation" id="student-sidebar"><ul><slot name="navigation" :close-sidebar="closeSidebar" /></ul></aside><slot /></div>',
}
const routerLinkStub = {
  props: ['to'],
  template: '<a :href="to"><slot /></a>',
}

function response(body: unknown): Response {
  return { ok: true, status: 200, json: async () => body, text: async () => '' } as Response
}

function failure(status: number): Response {
  return { ok: false, status, json: async () => ({}), text: async () => '' } as Response
}

describe('StudentRequestsView', () => {
  afterEach(() => {
    fetchMock.mockReset()
    clearApiCredentials()
    vi.unstubAllGlobals()
  })

  it('authenticates, submits a request for the linked student, and refreshes the private request list', async () => {
    fetchMock
      .mockResolvedValueOnce(response({
        requestTypes: [{ id: 'type-1', code: 'ATTESTATION', label: 'Attestation de scolarité' }],
        departments: [{ id: 'department-1', code: 'INFO', label: 'Informatique' }],
        academicYears: [{ id: 'year-1', code: '2026-2027', label: '2026-2027' }],
      }))
      .mockResolvedValueOnce(response([]))
      .mockResolvedValueOnce(response([{
        result_id: 'result-1',
        semester_id: 'semester-1',
        semester_code: 'S1',
        semester: 'Semestre 1',
        academic_year: '2026-2027',
        code_ec: 'EC-BDD',
        module: 'Bases de données',
        mcc: 15.2,
        nef: 10,
        moyenne: 11.73,
        coefficient: 2,
        credits_obtenus: 6,
        module_status: 'VALIDE',
        moyenne_semestre: 11.73,
        semester_credits_expected: 6,
        semester_credits_earned: 6,
        deliberation_id: 'deliberation-1',
        appeal_deadline: '2027-01-30T00:00:00Z',
        appeal_count: 0,
      }]))
      .mockResolvedValueOnce(response([]))
      .mockResolvedValueOnce(response([]))
      .mockResolvedValueOnce(response([]))
      .mockResolvedValueOnce(response([]))
      .mockResolvedValueOnce(response({ id: 'appeal-1', reference: 'REC-123456', status: 'SOUMISE' }))
      .mockResolvedValueOnce(response([{
        id: 'appeal-1',
        reference_unique: 'REC-123456',
        resultat_ec_id: 'result-1',
        motif: 'La note affichée ne correspond pas à ma copie.',
        statut: 'SOUMISE',
        date_creation: '2026-12-09T12:00:00Z',
        commentaire_decision: null,
        code_ec: 'EC-BDD',
        module: 'Bases de données',
      }]))
      .mockResolvedValueOnce(response([{
        result_id: 'result-1',
        semester_id: 'semester-1',
        semester_code: 'S1',
        semester: 'Semestre 1',
        academic_year: '2026-2027',
        code_ec: 'EC-BDD',
        module: 'Bases de données',
        mcc: 15.2,
        nef: 10,
        moyenne: 11.73,
        coefficient: 2,
        credits_obtenus: 6,
        module_status: 'VALIDE',
        moyenne_semestre: 11.73,
        semester_credits_expected: 6,
        semester_credits_earned: 6,
        deliberation_id: 'deliberation-1',
        appeal_deadline: '2027-01-30T00:00:00Z',
        appeal_count: 1,
      }]))
      .mockResolvedValueOnce(response({ id: 'request-1', reference: 'DEM-123456', status: 'SOUMISE' }))
      .mockResolvedValueOnce(response([{
        id: 'request-1',
        reference: 'DEM-123456',
        subject: 'Attestation',
        description: 'Pour mon dossier',
        createdAt: '2026-12-09T12:00:00Z',
        priority: 'NORMALE',
        status: 'SOUMISE',
        type: 'Attestation de scolarité',
        department: 'Informatique',
      }]))
    vi.stubGlobal('fetch', fetchMock)
    const wrapper = mount(StudentRequestsView, {
      global: { stubs: { SkyLearnLayout: layoutStub, RouterLink: routerLinkStub } },
    })

    expect(wrapper.get('[data-navigation-visible]').attributes('data-navigation-visible')).toBe('false')
    expect(wrapper.get('a[href="/"]').text()).toContain('connexion départementale')
    await wrapper.get('#student-login').setValue('student.one')
    await wrapper.get('#student-password').setValue('secure-password')
    await wrapper.get('form').trigger('submit')
    await flushPromises()
    expect(wrapper.get('[data-navigation-visible]').attributes('data-navigation-visible')).toBe('true')
    expect(wrapper.text()).toContain('Mes demandes')
    expect(wrapper.text()).toContain('Mes résultats publiés')
    expect(wrapper.text()).toContain('EC-BDD · Bases de données')

    const appealForm = wrapper.findAll('form').find((candidate) => candidate.find('input[type="file"]').exists())
    expect(appealForm).toBeDefined()
    await appealForm!.get('textarea').setValue('La note affichée ne correspond pas à ma copie.')
    const proof = new File(['%PDF-1.4'], 'preuve.pdf', { type: 'application/pdf' })
    const fileInput = appealForm!.get('input[type="file"]')
    Object.defineProperty(fileInput.element, 'files', { value: [proof], configurable: true })
    await fileInput.trigger('change')
    await appealForm!.trigger('submit')
    await flushPromises()
    expect(wrapper.text()).toContain('REC-123456')
    const appealPayload = fetchMock.mock.calls[7]?.[1]?.body
    expect(appealPayload).toBeInstanceOf(FormData)
    expect((appealPayload as FormData).get('reason')).toBe('La note affichée ne correspond pas à ma copie.')
    expect(((appealPayload as FormData).get('file') as File).name).toBe('preuve.pdf')

    await wrapper.get('#request-subject').setValue('Attestation')
    await wrapper.get('#request-description').setValue('Pour mon dossier')
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(wrapper.text()).toContain('DEM-123456')
    const submittedPayload = JSON.parse(String(fetchMock.mock.calls[10]?.[1]?.body)) as Record<string, string>
    expect(submittedPayload).toEqual({
      typeId: 'type-1',
      subject: 'Attestation',
      description: 'Pour mon dossier',
      departmentId: 'department-1',
      academicYearId: 'year-1',
    })
    expect(submittedPayload).not.toHaveProperty('studentId')
  })

  it('explains when student credentials are rejected', async () => {
    fetchMock.mockResolvedValue(failure(401))
    vi.stubGlobal('fetch', fetchMock)
    const wrapper = mount(StudentRequestsView, {
      global: { stubs: { SkyLearnLayout: layoutStub, RouterLink: routerLinkStub } },
    })

    await wrapper.get('#student-login').setValue('etud')
    await wrapper.get('#student-password').setValue('wrong-password')
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(wrapper.get('[role="alert"]').text()).toBe('Identifiant ou mot de passe incorrect.')
  })

  it('places student modules in the sidebar and switches the active section', async () => {
    fetchMock
      .mockResolvedValueOnce(response({
        requestTypes: [],
        departments: [],
        academicYears: [],
      }))
      .mockResolvedValue(response([]))
    vi.stubGlobal('fetch', fetchMock)
    const wrapper = mount(StudentRequestsView, {
      global: { stubs: { SkyLearnLayout: layoutStub, RouterLink: routerLinkStub } },
    })

    await wrapper.get('#student-login').setValue('student.one')
    await wrapper.get('#student-password').setValue('secure-password')
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(wrapper.find('#student-sidebar').exists()).toBe(true)
    expect(wrapper.find('.student-portal-nav').exists()).toBe(false)
    expect(wrapper.findAll('#student-sidebar .sky-nav-submenu li')).toHaveLength(5)
    expect(wrapper.find('#student-sidebar li.active').text()).toContain('Mes demandes')

    const announcementsLink = wrapper.findAll('#student-sidebar a').find((link) => link.text().includes('Annonces'))
    expect(announcementsLink).toBeDefined()
    await announcementsLink!.trigger('click')

    expect(wrapper.find('#student-sidebar li.active').text()).toContain('Annonces')
    expect(wrapper.find('#student-sidebar li.active a').attributes('aria-current')).toBe('page')
    expect(wrapper.text()).toContain('Annonces publiées')
  })

  it('restores the authenticated student session after a page reload', async () => {
    const references = {
      requestTypes: [{ id: 'type-1', code: 'ATTESTATION', label: 'Attestation de scolarité' }],
      departments: [{ id: 'department-1', code: 'INFO', label: 'Informatique' }],
      academicYears: [{ id: 'year-1', code: '2026-2027', label: '2026-2027' }],
    }
    fetchMock.mockResolvedValueOnce(response(references)).mockResolvedValue(response([]))
    vi.stubGlobal('fetch', fetchMock)
    const firstPage = mount(StudentRequestsView, {
      global: { stubs: { SkyLearnLayout: layoutStub, RouterLink: routerLinkStub } },
    })

    await firstPage.get('#student-login').setValue('student.one')
    await firstPage.get('#student-password').setValue('secure-password')
    await firstPage.get('form').trigger('submit')
    await flushPromises()
    expect(firstPage.find('#student-sidebar').exists()).toBe(true)
    expect(window.sessionStorage.getItem('eniabt.api.authorization')).toMatch(/^Basic /)
    expect(window.sessionStorage.getItem('eniabt.student.login')).toBe('student.one')
    firstPage.unmount()

    fetchMock.mockReset()
    fetchMock.mockResolvedValueOnce(response(references)).mockResolvedValue(response([]))
    const reloadedPage = mount(StudentRequestsView, {
      global: { stubs: { SkyLearnLayout: layoutStub, RouterLink: routerLinkStub } },
    })
    await flushPromises()

    expect(reloadedPage.find('#student-sidebar').exists()).toBe(true)
    expect(reloadedPage.get('[data-user-label]').attributes('data-user-label')).toBe('student.one')
    expect(fetchMock).toHaveBeenCalledTimes(7)
  })
})
