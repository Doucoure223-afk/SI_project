import { afterEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import DepartmentWorkflowHub from '../DepartmentWorkflowHub.vue'

const fetchMock = vi.fn<typeof fetch>()

function response(body: unknown): Response {
  return { ok: true, status: 200, json: async () => body, text: async () => '' } as Response
}

function mockWorkflowApi() {
  fetchMock.mockImplementation(async (input) => {
    const url = String(input)
    if (url.endsWith('/workflows/references')) {
      return response({
        academicYears: [{ id: 'year-1', label: '2026-2027' }],
        evaluationTypes: [{ id: 'type-1', code: 'CC', label: 'Contrôle continu' }],
        teachingAssignments: [{ id: 'assignment-1', course_code: 'EC-1', course_label: 'Cours', teacher: 'Enseignant' }],
      })
    }
    if (url.endsWith('/campagnes')) return response([])
    if (url.endsWith('/evaluations')) return response([])
    if (url.endsWith('/enseignant/soumissions') || url.endsWith('/enseignant/autorisations')) return response([])
    if (url.endsWith('/soumissions')) return response([])
    if (url.endsWith('/semestres') || url.endsWith('/deliberations') || url.endsWith('/reclamations')) return response([])
    if (url.endsWith('/rattrapages')) return response([])
    if (url.endsWith('/planification/options')) {
      return response({ academicYears: [], promotions: [], teachers: [], courseUnits: [], rooms: [], timeSlots: [] })
    }
    if (url.endsWith('/seances')) return response([])
    if (url.endsWith('/demandes')) return response([])
    if (url.endsWith('/rapports')) {
      return response({
        generatedAt: '2026-12-09T12:00:00Z',
        department: { id: 'dept-1', code: 'INFO', label: 'Informatique' },
        students: 12,
        validatedEnrollments: 10,
        activeTeachers: 3,
        activePrograms: 2,
        plannedSessions: 4,
        openRequests: 1,
        gradeSubmissionsPending: 2,
      })
    }
    return response({})
  })
}

describe('DepartmentWorkflowHub', () => {
  afterEach(() => {
    fetchMock.mockReset()
    vi.unstubAllGlobals()
  })

  it('loads department workflows and renders the selected campaign module', async () => {
    vi.stubGlobal('fetch', fetchMock)
    mockWorkflowApi()
    const wrapper = mount(DepartmentWorkflowHub, { props: { departmentId: 'dept-1', activeModule: null } })
    await flushPromises()

    expect(fetchMock).toHaveBeenCalledTimes(15)
    expect(wrapper.find('.workflow-content').exists()).toBe(false)
    await wrapper.setProps({ activeModule: 'campaigns' })

    expect(wrapper.text()).toContain('Créer une campagne de notes')
    expect(wrapper.text()).toContain('Préparer une évaluation')
    expect(wrapper.text()).toContain('Aucune campagne.')
  })

  it('opens the deliberations and appeals workspace', async () => {
    vi.stubGlobal('fetch', fetchMock)
    mockWorkflowApi()
    const wrapper = mount(DepartmentWorkflowHub, { props: { departmentId: 'dept-1', activeModule: 'deliberations' } })
    await flushPromises()

    expect(wrapper.text()).toContain('Préparer la délibération')
    expect(wrapper.text()).toContain('Coefficients de la maquette')
    expect(wrapper.text()).toContain('Réclamations étudiantes')
    expect(wrapper.text()).toContain('Programmer le rattrapage')
  })

  it('shows live report metrics from the department API', async () => {
    vi.stubGlobal('fetch', fetchMock)
    mockWorkflowApi()
    const wrapper = mount(DepartmentWorkflowHub, { props: { departmentId: 'dept-1', activeModule: 'reports' } })
    await flushPromises()

    expect(wrapper.text()).toContain('12')
    expect(wrapper.text()).toContain('Inscriptions validées')
  })
})
