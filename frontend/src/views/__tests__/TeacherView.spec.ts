import { afterEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import TeacherView from '../TeacherView.vue'

const fetchMock = vi.fn<typeof fetch>()

function response(body: unknown): Response {
  return { ok: true, status: 200, json: async () => body, text: async () => '' } as Response
}

describe('TeacherView', () => {
  afterEach(() => {
    fetchMock.mockReset()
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
})
