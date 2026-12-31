import { afterEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import DepartmentWorkflowHub from '../DepartmentWorkflowHub.vue'

const fetchMock = vi.fn<typeof fetch>()

function response(body: unknown, status = 200): Response {
  return { ok: status >= 200 && status < 300, status, json: async () => body, text: async () => JSON.stringify(body) } as Response
}

function mockWorkflowApi(failRequests = false) {
  fetchMock.mockImplementation(async (input) => {
    const url = String(input)
    if (failRequests && url.endsWith('/demandes')) return response({ message: 'Service indisponible' }, 500)
    if (url.endsWith('/workflows/references')) {
      return response({
        academicYears: [{ id: 'year-1', label: '2026-2027' }],
        evaluationTypes: [
          { id: 'type-1', code: 'CC', categorie: 'CONTROLE_CONTINU', label: 'Contrôle continu' },
          { id: 'type-2', code: 'EX', categorie: 'EXAMEN', label: 'Examen' },
        ],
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
    if (url.includes('/rapports/archives')) return response([])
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
    if (url.includes('/notes')) {
      return response([
        {
          id: 'note-1',
          valeur: 15.5,
          statut_note: 'VALIDEE',
          source_saisie: 'PORTAIL_ENSEIGNANT',
          date_saisie: '2026-12-01T10:00:00Z',
          matricule: 'ENI-2026-001',
          nom: 'Traoré',
          prenoms: 'Aminata',
          class_code: 'L2',
          class_label: 'Licence 2',
          teacher_id: 't-1',
          teacher: 'Diallo Moussa',
          evaluation_id: 'ev-1',
          evaluation_label: 'Devoir 1',
          bareme: 20,
          session: 'NORMALE',
          evaluation_type: 'Devoir',
          course_code: 'EC-BDD',
          course_label: 'Bases de données',
        },
        {
          id: 'note-2',
          valeur: 11,
          statut_note: 'BROUILLON',
          source_saisie: 'IMPORT_CSV',
          date_saisie: '2026-12-01T11:00:00Z',
          matricule: 'ENI-2026-002',
          nom: 'Koné',
          prenoms: 'Issa',
          class_code: 'L3',
          class_label: 'Licence 3',
          teacher_id: 't-2',
          teacher: 'Coulibaly Awa',
          evaluation_id: 'ev-2',
          evaluation_label: 'TP 1',
          bareme: 20,
          session: 'NORMALE',
          evaluation_type: 'TP',
          course_code: 'EC-WEB',
          course_label: 'Web',
        },
      ])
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

    expect(fetchMock).toHaveBeenCalledTimes(14)
    expect(wrapper.find('.workflow-content').exists()).toBe(false)
    await wrapper.setProps({ activeModule: 'campaigns' })

    expect(wrapper.text()).toContain('Créer une campagne de notes')
    expect(wrapper.text()).toContain('Aucune campagne.')
    expect(wrapper.text()).not.toContain('Préparer une évaluation')

    await wrapper.setProps({ activeModule: 'evaluations' })
    expect(wrapper.text()).toContain('Préparer une évaluation')
    expect(wrapper.text()).toContain('Autoriser une correction')
    expect(wrapper.find('details[open]').exists()).toBe(false)
    const sessionSelect = wrapper.findAll('select').find((select) => select.text().includes('Exceptionnelle'))!
    await sessionSelect.setValue('RATTRAPAGE')
    const typeSelect = wrapper.findAll('select').find((select) => select.text().includes('Examen'))!
    expect(typeSelect.findAll('option').map((option) => option.text())).toEqual(['Choisir un type', 'Examen'])

    await wrapper.setProps({ activeModule: 'grades' })
    await flushPromises()
    expect(wrapper.text()).toContain('2 note(s) affichée(s) sur 2')
    expect(wrapper.text()).toContain('Traoré Aminata')
    expect(wrapper.text()).toContain('Koné Issa')

    const classSelect = wrapper.findAll('select').find((s) => s.text().includes('L2'))!
    await classSelect.setValue('L2')
    expect(wrapper.text()).toContain('1 note(s) affichée(s) sur 2')
    expect(wrapper.text()).not.toContain('Koné Issa')
  })

  it('separates deliberations, appeals, and retakes and shows grade policy in an on-demand dialog', async () => {
    vi.stubGlobal('fetch', fetchMock)
    mockWorkflowApi()
    const wrapper = mount(DepartmentWorkflowHub, { props: { departmentId: 'dept-1', activeModule: 'deliberations' } })
    await flushPromises()

    expect(wrapper.text()).toContain('Délibérations effectuées')
    expect(wrapper.text()).toContain('Préparer la délibération')
    expect(wrapper.text()).toContain('Coefficients de la maquette')
    expect(wrapper.text()).not.toContain('Le MCC vaut 40 % du TP')
    expect(wrapper.text()).not.toContain('Aucune réclamation enregistrée.')

    await wrapper.findAll('button').find((b) => b.text().includes('Politique des notes'))!.trigger('click')
    expect(wrapper.get('[role="dialog"]').text()).toContain('Le MCC vaut 40 % du TP')
    await wrapper.findAll('[role="dialog"] button').find((b) => b.text() === 'Fermer')!.trigger('click')

    await wrapper.findAll('button').find((b) => b.text().includes('Programmer les rattrapages'))!.trigger('click')
    expect(wrapper.emitted('update:activeModule')?.[0]).toEqual(['retakes'])

    await wrapper.setProps({ activeModule: 'appeals' })
    expect(wrapper.text()).toContain('Aucune réclamation enregistrée.')

    await wrapper.setProps({ activeModule: 'retakes' })
    expect(wrapper.text()).toContain('Programmer une session')
    expect(wrapper.text()).toContain('Sessions programmées')
  })

  it('shows live report metrics from the department API', async () => {
    vi.stubGlobal('fetch', fetchMock)
    mockWorkflowApi()
    const wrapper = mount(DepartmentWorkflowHub, { props: { departmentId: 'dept-1', activeModule: 'reports' } })
    await flushPromises()

    expect(wrapper.text()).toContain('Complétion des notes validées')
    expect(wrapper.text()).toContain('Réussite aux délibérations')
    expect(wrapper.text()).toContain('Avancement des évaluations et notes par cours')
    expect(wrapper.text()).toContain('Exporter CSV')
  })

  it('keeps the report page available when an unrelated workflow endpoint fails', async () => {
    vi.stubGlobal('fetch', fetchMock)
    mockWorkflowApi(true)
    const wrapper = mount(DepartmentWorkflowHub, { props: { departmentId: 'dept-1', activeModule: 'reports' } })
    await flushPromises()

    expect(wrapper.text()).toContain('Complétion des notes validées')
    expect(wrapper.find('[role="alert"]').exists()).toBe(false)
    expect(wrapper.text()).not.toContain('Chargement incomplet')
  })
})
