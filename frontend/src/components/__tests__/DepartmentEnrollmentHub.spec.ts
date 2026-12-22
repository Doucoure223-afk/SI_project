import { afterEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import DepartmentEnrollmentHub from '../DepartmentEnrollmentHub.vue'

const fetchMock = vi.fn<typeof fetch>()

const references = {
  programs: [{
    id: 'program-1',
    code: 'LIC-INF-L2',
    version: '2026.1',
    class_id: 'class-1',
    class_code: 'L2',
    class_label: 'Licence 2',
  }],
  promotions: [{
    id: 'promotion-1',
    code: 'L2-INF-2026',
    label: 'L2 Informatique',
    academic_year_id: 'year-1',
    academic_year: '2026-2027',
    class_id: 'class-1',
    class_code: 'L2',
    class_label: 'Licence 2',
  }],
  groups: [{ id: 'g-1', class_id: 'class-1', code: 'G1', label: 'Groupe 1' }],
}

const enrollmentsFixture = [
  {
    enrollment_id: 'enrollment-1',
    student_id: 'student-1',
    matricule: 'ENI-2026-123456',
    nom: 'Traoré',
    prenoms: 'Aminata',
    email: null,
    reference: 'INS-2026-ABC123',
    enrolled_at: '2026-10-10',
    status: 'VALIDEE',
    academic_year: '2026-2027',
    program_id: 'program-1',
    program_code: 'LIC-INF-L2',
    program_version: '2026.1',
    promotion_id: 'promotion-1',
    promotion_code: 'L2-INF-2026',
    promotion_label: 'L2 Informatique',
    class_id: 'class-1',
    class_code: 'L2',
    class_label: 'Licence 2',
    group_id: null,
    group_code: null,
    group_label: null,
    placement_from: '2026-10-10',
    placement_until: null,
  },
  {
    enrollment_id: 'enrollment-2',
    student_id: 'student-2',
    matricule: 'ENI-2026-654321',
    nom: 'Diallo',
    prenoms: 'Moussa',
    email: null,
    reference: 'INS-2026-XYZ999',
    enrolled_at: '2026-10-11',
    status: 'BROUILLON',
    academic_year: '2026-2027',
    program_id: 'program-1',
    program_code: 'LIC-INF-L2',
    program_version: '2026.1',
    promotion_id: 'promotion-1',
    promotion_code: 'L2-INF-2026',
    promotion_label: 'L2 Informatique',
    class_id: 'class-1',
    class_code: 'L2',
    class_label: 'Licence 2',
    group_id: 'g-1',
    group_code: 'G1',
    group_label: 'Groupe 1',
    placement_from: '2026-10-11',
    placement_until: null,
  },
]

function response(body: unknown, status = 200): Response {
  return {
    ok: status >= 200 && status < 300,
    status,
    json: async () => body,
    text: async () => JSON.stringify(body),
  } as Response
}

describe('DepartmentEnrollmentHub', () => {
  afterEach(() => {
    fetchMock.mockReset()
    vi.unstubAllGlobals()
  })

  it('displays read-only enrollments without administrative create/validate/transfer actions and filters students without group', async () => {
    fetchMock.mockImplementation(async (input) => {
      const url = String(input)
      if (url.endsWith('/scolarite/references')) return response(references)
      if (url.endsWith('/scolarite/inscriptions')) return response(enrollmentsFixture)
      return response({ message: 'Not found' }, 404)
    })
    vi.stubGlobal('fetch', fetchMock)

    const wrapper = mount(DepartmentEnrollmentHub, { props: { departmentId: 'dept-1' } })
    await flushPromises()

    expect(wrapper.text()).not.toContain('Créer le brouillon')
    expect(wrapper.text()).not.toContain('Transférer')
    expect(wrapper.findAll('button').some((b) => b.text() === 'Valider')).toBe(false)

    expect(wrapper.text()).toContain('Traoré Aminata')
    expect(wrapper.text()).toContain('Diallo Moussa')
    expect(wrapper.text()).toContain('1 sans groupe')

    await wrapper.get('#scolarite-group').setValue('__NONE__')
    expect(wrapper.text()).toContain('Traoré Aminata')
    expect(wrapper.text()).not.toContain('Diallo Moussa')

    await wrapper.get('#scolarite-search').setValue('INCONNU')
    expect(wrapper.text()).toContain('Aucune inscription ne correspond aux critères sélectionnés.')
  })

  it('opens student consultation detail with enrollment history and pedagogical EC enrollments', async () => {
    fetchMock.mockImplementation(async (input) => {
      const url = String(input)
      if (url.endsWith('/scolarite/references')) return response(references)
      if (url.endsWith('/scolarite/inscriptions')) return response([enrollmentsFixture[0]])
      if (url.endsWith('/scolarite/dossiers/student-1')) {
        return response({
          student: {
            id: 'student-1',
            matricule: 'ENI-2026-123456',
            nom: 'Traoré',
            prenoms: 'Aminata',
            email: null,
            statut: 'ACTIF',
          },
          enrollments: [{
            enrollment_id: 'enrollment-1',
            reference: 'INS-2026-ABC123',
            enrolled_at: '2026-10-10',
            status: 'VALIDEE',
            academic_year: '2026-2027',
            program_code: 'LIC-INF-L2',
            program_version: '2026.1',
            promotion_code: 'L2-INF-2026',
            promotion_label: 'L2 Informatique',
            class_code: 'L2',
            class_label: 'Licence 2',
            group_code: null,
            group_label: null,
          }],
          courseEnrollments: [{
            id: 'ec-ins-1',
            origin: 'OBLIGATOIRE',
            status: 'INSCRIT',
            academic_year: '2026-2027',
            ue_code: 'UE-INF',
            ue_label: 'Informatique',
            ec_code: 'EC-BDD',
            ec_label: 'Bases de données',
          }],
        })
      }
      return response({ message: 'Not found' }, 404)
    })
    vi.stubGlobal('fetch', fetchMock)

    const wrapper = mount(DepartmentEnrollmentHub, { props: { departmentId: 'dept-1' } })
    await flushPromises()

    await wrapper.findAll('button').find((b) => b.text().trim() === 'Consulter')!.trigger('click')
    await flushPromises()

    expect(wrapper.get('[role="dialog"]').text()).toContain('FICHE DE CONSULTATION ÉTUDIANT')
    expect(wrapper.get('[role="dialog"]').text()).toContain('EC-BDD · Bases de données')
  })

  it('sorts enrollments with aria-sort and exports filtered CSV with metadata', async () => {
    fetchMock.mockImplementation(async (input) => {
      const url = String(input)
      if (url.endsWith('/scolarite/references')) return response(references)
      if (url.endsWith('/scolarite/inscriptions')) return response(enrollmentsFixture)
      return response({ message: 'Not found' }, 404)
    })
    vi.stubGlobal('fetch', fetchMock)

    let capturedCsv = ''
    const origBlob = globalThis.Blob
    class MockBlob {
      constructor(parts: BlobPart[], options?: BlobPropertyBag) {
        capturedCsv = parts.map((p) => String(p)).join('')
        return new origBlob(parts, options)
      }
    }
    vi.stubGlobal('Blob', MockBlob as unknown as typeof Blob)
    vi.stubGlobal('URL', {
      createObjectURL: vi.fn<() => string>(() => 'blob:mock'),
      revokeObjectURL: vi.fn<() => void>(),
    })

    const wrapper = mount(DepartmentEnrollmentHub, { props: { departmentId: 'dept-1' } })
    await flushPromises()

    const nomHeader = wrapper.findAll('th').find((th) => th.text().includes('Étudiant'))!
    expect(nomHeader.attributes('aria-sort')).toBe('ascending')
    await nomHeader.find('button').trigger('click')
    expect(nomHeader.attributes('aria-sort')).toBe('descending')

    await wrapper.get('#scolarite-status').setValue('VALIDEE')
    await wrapper.findAll('button').find((b) => b.text().includes('Exporter CSV'))!.trigger('click')

    expect(capturedCsv).toContain('# Export scolarité ENI-ABT')
    expect(capturedCsv).toContain('# Filtres actifs";"statut=VALIDEE')
    expect(capturedCsv).toContain('# Effectif exporté";"1')
    expect(capturedCsv).toContain('ENI-2026-123456')
    expect(capturedCsv).not.toContain('ENI-2026-654321')
    expect(wrapper.text()).toContain('Export CSV généré (1 inscription(s)).')
  })
})
