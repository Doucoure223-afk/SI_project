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
  groups: [],
}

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

  it('creates a new student and an annual enrollment draft with a generated matricule', async () => {
    fetchMock.mockImplementation(async (input, init) => {
      const url = String(input)
      if (url.endsWith('/scolarite/references')) return response(references)
      if (url.endsWith('/scolarite/dossiers')) return response([])
      if (url.endsWith('/scolarite/inscriptions') && init?.method === 'POST') {
        return response({
          studentId: 'student-1',
          matricule: 'ENI-2026-123456',
          enrollmentId: 'enrollment-1',
          reference: 'INS-2026-ABC123',
          status: 'BROUILLON',
        }, 201)
      }
      if (url.endsWith('/scolarite/inscriptions')) return response([])
      return response({ message: 'Not found' }, 404)
    })
    vi.stubGlobal('fetch', fetchMock)
    const wrapper = mount(DepartmentEnrollmentHub, { props: { departmentId: 'dept-1' } })
    await flushPromises()

    await wrapper.get('#enrollment-last-name').setValue('Traoré')
    await wrapper.get('#enrollment-first-name').setValue('Aminata')
    await wrapper.get('#enrollment-promotion').setValue('promotion-1')
    await wrapper.get('#enrollment-program').setValue('program-1')
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(wrapper.text()).toContain('Matricule étudiant : ENI-2026-123456')
    const createCall = fetchMock.mock.calls.find(([url, init]) =>
      String(url).endsWith('/scolarite/inscriptions') && init?.method === 'POST',
    )
    expect(createCall).toBeDefined()
    expect(JSON.parse(String(createCall?.[1]?.body))).toMatchObject({
      nom: 'Traoré',
      prenoms: 'Aminata',
      promotionId: 'promotion-1',
      programId: 'program-1',
      enrolledAt: expect.any(String),
    })
  })

  it('validates a draft enrollment through the scoped API', async () => {
    const enrollment = {
      enrollment_id: 'enrollment-1',
      student_id: 'student-1',
      matricule: 'ENI-2026-123456',
      nom: 'Traoré',
      prenoms: 'Aminata',
      email: null,
      reference: 'INS-2026-ABC123',
      enrolled_at: '2026-10-10',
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
      group_id: null,
      group_code: null,
      group_label: null,
      placement_from: '2026-10-10',
      placement_until: null,
    }
    fetchMock.mockImplementation(async (input, init) => {
      const url = String(input)
      if (url.endsWith('/scolarite/references')) return response(references)
      if (url.endsWith('/scolarite/dossiers')) return response([])
      if (url.endsWith('/scolarite/inscriptions/enrollment-1/validation')) {
        return response({ enrollmentId: 'enrollment-1', status: 'VALIDEE', coursesEnrolled: 2 })
      }
      if (url.endsWith('/scolarite/inscriptions')) {
        return response(init?.method === 'PUT' ? [] : [enrollment])
      }
      return response({ message: 'Not found' }, 404)
    })
    vi.stubGlobal('fetch', fetchMock)
    const wrapper = mount(DepartmentEnrollmentHub, { props: { departmentId: 'dept-1' } })
    await flushPromises()
    await wrapper.findAll('button').find((button) => button.text().includes('Valider'))?.trigger('click')
    await flushPromises()

    expect(wrapper.text()).toContain('2 unité(s) du programme ont été inscrites automatiquement')
    expect(fetchMock.mock.calls.some(([url, init]) =>
      String(url).endsWith('/scolarite/inscriptions/enrollment-1/validation') && init?.method === 'PUT',
    )).toBe(true)
  })
})
