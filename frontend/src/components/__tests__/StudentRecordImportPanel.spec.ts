import { afterEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import StudentRecordImportPanel from '../StudentRecordImportPanel.vue'
import { administrationApi } from '../../services/api'

describe('StudentRecordImportPanel', () => {
  afterEach(() => {
    vi.restoreAllMocks()
    vi.unstubAllGlobals()
  })

  it('previews rows, blocks commit when errors exist, and downloads credentials after clean commit', async () => {
    const previewSpy = vi.spyOn(administrationApi, 'previewStudentImport')
    const commitSpy = vi.spyOn(administrationApi, 'commitStudentImport')

    previewSpy.mockResolvedValueOnce({
      totalRows: 2,
      validCount: 1,
      errorCount: 1,
      existingCount: 0,
      rows: [
        {
          lineNumber: 2,
          matricule: 'ENI-2026-9901',
          nom: 'Kone',
          prenoms: 'Oumar',
          dateNaissance: '2004-01-15',
          email: 'oumar.kone@eni-abt.test',
          telephone: '+223 70 00 00 01',
          suggestedLogin: 'oumar.kone',
          status: 'VALIDE',
          errors: [],
          existingAccountLogin: null,
        },
        {
          lineNumber: 3,
          matricule: 'ENI-2026-9902',
          nom: 'A',
          prenoms: 'B',
          dateNaissance: '',
          email: 'invalide',
          telephone: '',
          suggestedLogin: null,
          status: 'ERREUR',
          errors: ['Le nom doit comporter entre 2 et 100 caractères.', 'Adresse invalide.'],
          existingAccountLogin: null,
        },
      ],
    })

    const wrapper = mount(StudentRecordImportPanel)
    const file = new File(['matricule;nom;prenoms\nENI-2026-9901;Kone;Oumar'], 'etudiants.csv', {
      type: 'text/csv',
    })
    const fileInput = wrapper.get('#student-import-file').element as HTMLInputElement
    Object.defineProperty(fileInput, 'files', { value: [file], configurable: true })
    await wrapper.get('#student-import-file').trigger('change')
    await wrapper.get('#student-import-create-accounts').setValue(true)

    await wrapper.findAll('button').find((b) => b.text().includes('Analyser et prévisualiser'))!.trigger('click')
    await flushPromises()

    expect(wrapper.text()).toContain('1 valide(s)')
    expect(wrapper.text()).toContain('1 à corriger')
    const confirmBtn = wrapper.findAll('button').find((b) => b.text().includes('Confirmer l’importation'))!
    expect(confirmBtn.attributes('disabled')).toBeDefined()

    previewSpy.mockResolvedValueOnce({
      totalRows: 1,
      validCount: 1,
      errorCount: 0,
      existingCount: 0,
      rows: [
        {
          lineNumber: 2,
          matricule: 'ENI-2026-9901',
          nom: 'Kone',
          prenoms: 'Oumar',
          dateNaissance: '2004-01-15',
          email: 'oumar.kone@eni-abt.test',
          telephone: '+223 70 00 00 01',
          suggestedLogin: 'oumar.kone',
          status: 'VALIDE',
          errors: [],
          existingAccountLogin: null,
        },
      ],
    })
    commitSpy.mockResolvedValueOnce({
      createdStudents: 1,
      createdAccounts: 1,
      skippedExisting: 0,
      credentials: [
        {
          matricule: 'ENI-2026-9901',
          nom: 'Kone',
          prenoms: 'Oumar',
          login: 'oumar.kone',
          email: 'oumar.kone@eni-abt.test',
          initialPassword: 'Secret-Init-2026!',
        },
      ],
    })

    await wrapper.findAll('button').find((b) => b.text().includes('Analyser et prévisualiser'))!.trigger('click')
    await flushPromises()

    const enabledConfirmBtn = wrapper.findAll('button').find((b) => b.text().includes('Confirmer l’importation'))!
    expect(enabledConfirmBtn.attributes('disabled')).toBeUndefined()
    await enabledConfirmBtn.trigger('click')
    await flushPromises()

    expect(wrapper.text()).toContain('Identifiants et mots de passe initiaux générés')
    expect(wrapper.text()).toContain('oumar.kone')
    expect(wrapper.text()).toContain('Secret-Init-2026!')
    expect(wrapper.emitted('imported')).toHaveLength(1)
  })
})
