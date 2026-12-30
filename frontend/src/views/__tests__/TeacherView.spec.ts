import { afterEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import TeacherView from '../TeacherView.vue'
import { clearApiCredentials } from '../../services/api'

const fetchMock = vi.fn<typeof fetch>()

function response(body: unknown): Response {
  return { ok: true, status: 200, json: async () => body, text: async () => '' } as Response
}

describe('TeacherView', () => {
  afterEach(() => {
    fetchMock.mockReset()
    clearApiCredentials()
    vi.unstubAllGlobals()
  })

  it('authenticates and loads the linked teacher workspace', async () => {
    fetchMock.mockImplementation(async (input) => {
      const url = String(input)
      if (url.endsWith('/enseignants/me/profil')) {
        return response({
          id: 'teacher-1',
          code: 'ENS-001',
          nom: 'Diallo',
          prenoms: 'Moussa',
          email: 'moussa@example.test',
          login: 'moussa',
          departments: 1,
        })
      }
      if (url.endsWith('/enseignants/me/cours')) return response([])
      if (url.endsWith('/enseignants/me/evaluations')) return response([])
      if (url.endsWith('/enseignants/me/emploi-du-temps')) return response([])
      if (url.endsWith('/enseignants/me/soumissions')) return response([])
      return response({ message: 'Not found' })
    })
    vi.stubGlobal('fetch', fetchMock)
    const wrapper = mount(TeacherView, {
      global: { stubs: { SkyLearnLayout: { template: '<div><slot /></div>' }, RouterLink: true } },
    })

    await wrapper.get('#teacher-login').setValue('moussa')
    await wrapper.get('#teacher-password').setValue('secret')
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(wrapper.text()).toContain('Bonjour Moussa Diallo')
    expect(wrapper.text()).toContain('Aucune affectation active.')
    expect(fetchMock).toHaveBeenCalledWith(
      expect.stringMatching('/enseignants/me/profil'),
      expect.objectContaining({ headers: expect.objectContaining({ Authorization: 'Basic bW91c3NhOnNlY3JldA==' }) }),
    )
  })

  it('rejects out-of-range grades inline (e.g. 34 or 132) before calling the backend', async () => {
    fetchMock.mockImplementation(async (input) => {
      const url = String(input)
      if (url.endsWith('/enseignants/me/profil')) {
        return response({
          id: 'teacher-1',
          code: 'ENS-001',
          nom: 'Diallo',
          prenoms: 'Moussa',
          email: 'moussa@example.test',
          login: 'moussa',
          departments: 1,
        })
      }
      if (url.endsWith('/enseignants/me/cours')) return response([])
      if (url.endsWith('/enseignants/me/evaluations')) {
        return response([{
          id: 'eval-1',
          libelle: 'Devoir 1',
          date_evaluation: '2026-12-01T10:00:00Z',
          bareme: 20,
          session: 'NORMALE',
          statut: 'OUVERTE',
          type_code: 'DEVOIR',
          type_label: 'Devoir',
          categorie: 'MCC',
          course_code: 'EC-BDD',
          course_label: 'Bases de données',
          program_code: 'LIC-INFO',
          class_code: 'L2',
          class_label: 'Licence 2',
          department_id: 'dept-1',
          department_label: 'Informatique',
          graded_students: 0,
          enrolled_students: 1,
          open_campaigns: 1,
        }])
      }
      if (url.endsWith('/enseignants/me/evaluations/eval-1/notes')) {
        return response([{
          inscription_ec_id: 'iec-1',
          student_id: 'st-1',
          matricule: 'ENI-2026-001',
          nom: 'Traoré',
          prenoms: 'Aminata',
          note_id: null,
          score: null,
          grade_status: null,
          absence_status: 'AUCUNE',
          absence_reason: null,
        }])
      }
      return response([])
    })
    vi.stubGlobal('fetch', fetchMock)

    const wrapper = mount(TeacherView, {
      global: {
        stubs: {
          SkyLearnLayout: { template: '<div><nav><slot name="navigation" :close-sidebar="() => {}" /></nav><slot /></div>' },
          RouterLink: true,
        },
      },
    })

    await wrapper.get('#teacher-login').setValue('moussa')
    await wrapper.get('#teacher-password').setValue('secret')
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    await wrapper.findAll('a').find((a) => a.text().includes('Saisie & import de notes'))!.trigger('click')
    await flushPromises()
    await wrapper.get('#teacher-evaluation').setValue('eval-1')
    await wrapper.get('#teacher-evaluation').trigger('change')
    await flushPromises()

    const scoreInput = wrapper.get('input[type="number"]')
    await scoreInput.setValue('34')
    await flushPromises()

    expect(wrapper.text()).toContain('La note doit être comprise entre 0 et 20.')
    await wrapper.findAll('button').find((b) => b.text().includes('Enregistrer le brouillon'))!.trigger('click')
    await flushPromises()

    expect(wrapper.text()).toContain('Note invalide pour ENI-2026-001')
    expect(fetchMock.mock.calls.some(([, init]) => init?.method === 'PUT')).toBe(false)
  })
})
