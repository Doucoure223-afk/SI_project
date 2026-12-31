import { afterEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import { createRouter, createMemoryHistory } from 'vue-router'
import DepartmentView from '../DepartmentView.vue'
import { clearApiCredentials, setPortalCredentials } from '../../services/api'

const fetchMock = vi.fn<typeof fetch>()
const departmentId = 'dept-1'
const baseProgramme = {
  id: 'program-1', code: 'LIC-INFO', version: '2026.1', status: 'ACTIF',
  filiere_id: 'field-1', classe_id: 'class-1', effective_from: '2026-10-01', effective_until: null,
  filiere: 'Informatique', classe: 'Licence 2', course_units: 1,
}
const references = {
  filieres: [{ id: 'field-1', code: 'INF', label: 'Informatique' }],
  classes: [{ id: 'class-1', code: 'L2', label: 'Licence 2', cycle: 'Licence', niveau: 'L2' }],
  availableTeachers: [{ id: 'teacher-1', code: 'ENS-001', nom: 'Diallo', prenoms: 'Moussa' }],
  canManageDepartmentTeachers: true,
  canActivatePrograms: false,
  teachers: [{ id: 'teacher-1', code: 'ENS-001', nom: 'Diallo', prenoms: 'Moussa' }],
  courseUnits: [{ id: 'unit-1', code: 'EC-INFO', label: 'Programmation' }],
}

function response(body: unknown, status = 200): Response {
  return { ok: status >= 200 && status < 300, status, json: async () => body, text: async () => JSON.stringify(body) } as Response
}

function mountView() {
  vi.stubGlobal('fetch', fetchMock)
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/', name: 'home', component: DepartmentView },
      { path: '/operations', name: 'operations', component: { template: '<div />' } },
      { path: '/administration', name: 'administration', component: { template: '<div />' } },
      { path: '/etudiant/demandes', name: 'student-requests', component: { template: '<div />' } },
    ],
  })
  return mount(DepartmentView, { global: { plugins: [router] } })
}

function mockDepartmentApi() {
  fetchMock.mockImplementation(async (input, init) => {
    const url = String(input)
    const method = init?.method ?? 'GET'
    if (url.endsWith('/referentiel/departements')) return response([{ id: departmentId, code: 'INFO', libelle: 'Informatique', actif: true }])
    if (url.endsWith(`/departements/${departmentId}/overview`)) return response({ department: { id: departmentId, code: 'INFO', label: 'Informatique' }, activePrograms: 1, validatedEnrollments: 24, activeTeachers: 1, courseUnits: 1 })
    if (url.endsWith(`/departements/${departmentId}/programmes`) && method === 'POST') return response({ id: 'new-program', status: 'created' }, 201)
    if (url.endsWith(`/departements/${departmentId}/programmes`)) return response([baseProgramme])
    if (url.endsWith(`/departements/${departmentId}/references`)) return response(references)
    if (url.endsWith(`/departements/${departmentId}/reclamations`)) return response([])
    if (url.endsWith(`/departements/${departmentId}/rattrapages`)) return response([])
    if (url.endsWith(`/departements/${departmentId}/affectations`)) return response([])
    if (url.includes(`/departements/${departmentId}/pilotage/effectifs`)) {
      return response({
        totalActifs: 24,
        dossiersIncomplets: 2,
        statutFiltre: 'TOUS',
        parFiliere: [{ id: 'field-1', code: 'INF', label: 'Informatique', total: 24 }],
        parClasse: [{ id: 'class-1', code: 'L2', label: 'Licence 2', niveau: 2, total: 24 }],
        parGroupe: [],
        evolutionAnnuelle: [
          { id: 'year-2024', annee: '2024', total: 18 },
          { id: 'year-2025', annee: '2025', total: 21 },
          { id: 'year-2026', annee: '2026', total: 24 },
        ],
      })
    }
    if (url.includes(`/departements/${departmentId}/pilotage/etudiants`)) {
      return response({ items: [], total: 0, page: 0, size: 10 })
    }
    if (url.includes(`/departements/${departmentId}/pilotage/progression-notes`)) {
      return response({
        items: [{
          evaluation_id: 'evaluation-1', evaluation_libelle: 'Contrôle continu', date_evaluation: '2026-12-10',
          code_ec: 'EC-INFO', ec_intitule: 'Programmation', programme_code: 'LIC-INFO', enseignant: 'M. Diallo',
          statut_soumission: 'EN_COURS', attendus: 24, recus: 18, absences_justifiees: 1,
        }],
        total: 1,
        page: 0,
        size: 10,
      })
    }
    return response({ message: 'Not found' }, 404)
  })
}

async function signIn(wrapper: ReturnType<typeof mount>) {
  await wrapper.get('input[autocomplete="username"]').setValue('chef')
  await wrapper.get('input[autocomplete="current-password"]').setValue('test-password')
  await wrapper.get('.sky-login-page form').trigger('submit')
  await flushPromises()
}

describe('DepartmentView', () => {
  afterEach(() => {
    fetchMock.mockReset()
    clearApiCredentials()
    vi.unstubAllGlobals()
  })

  it('shows the institutional login and does not fetch private workspace data before sign-in', async () => {
    mockDepartmentApi()
    const wrapper = mountView()
    await flushPromises()

    expect(wrapper.text()).toContain('Connexion')
    expect(wrapper.find('input[autocomplete="username"]').exists()).toBe(true)
    expect(wrapper.text()).toContain('Mot de passe')
    expect(wrapper.find('img[alt="Logo officiel de l’ENI-ABT"]').exists()).toBe(true)
    expect(wrapper.find('#side-nav').exists()).toBe(false)
    expect(wrapper.find('#top-navbar').exists()).toBe(false)
    expect(wrapper.get('a[href="/etudiant/demandes"]').text()).toContain('connexion étudiant')
    expect(fetchMock).toHaveBeenCalledTimes(1)
    expect(String(fetchMock.mock.calls[0]?.[0])).toContain('/referentiel/departements')
  })

  it('shows department modules in the sidebar and opens them after sign-in', async () => {
    mockDepartmentApi()
    const wrapper = mountView()
    await flushPromises()
    await signIn(wrapper)

    expect(wrapper.find('#side-nav').exists()).toBe(true)
    const campaignsLink = wrapper.findAll('#side-nav a').find((link) => link.text().includes('Campagnes de notes'))
    expect(campaignsLink).toBeDefined()
    await campaignsLink?.trigger('click')
    await flushPromises()

    expect(wrapper.text()).toContain('Créer une campagne de notes')
    expect(wrapper.find('#affectations').exists()).toBe(false)
  })

  it('disconnects the department account and returns to the department login form', async () => {
    mockDepartmentApi()
    const wrapper = mountView()
    await flushPromises()
    await signIn(wrapper)

    await wrapper.get('.sky-profile-dropdown > .avatar').trigger('click')
    const logoutLink = wrapper.get('.sky-profile-dropdown a.btn')
    expect(logoutLink.text()).toContain('Déconnexion')
    expect(logoutLink.attributes('href')).toBe('/')
    await logoutLink.trigger('click')
    await flushPromises()

    expect(wrapper.find('#side-nav').exists()).toBe(false)
    expect(wrapper.find('.sky-login-page').exists()).toBe(true)
    expect(wrapper.text()).toContain('Connectez-vous pour accéder à l’espace départemental.')
  })

  it('loads aggregate dashboard and filters the programme catalogue', async () => {
    mockDepartmentApi()
    const wrapper = mountView()
    await flushPromises()
    await signIn(wrapper)

    expect(wrapper.text()).toContain('24')
    expect(wrapper.text()).toContain('LIC-INFO')
    await wrapper.get('input.programme-search').setValue('Mécanique')
    expect(wrapper.text()).toContain('Aucun programme trouvé')
  })

  it('shows the reference dashboard layout with KPIs, programme scope, and student pilotage', async () => {
    mockDepartmentApi()
    const wrapper = mountView()
    await flushPromises()
    await signIn(wrapper)

    expect(wrapper.find('.department-kpi-grid').exists()).toBe(true)
    expect(wrapper.findAll('.department-kpi-card')).toHaveLength(8)
    expect(wrapper.find('.department-dashboard-content').exists()).toBe(true)
    expect(wrapper.find('.department-chart-grid').exists()).toBe(true)
    expect(wrapper.text()).toContain('Évolution des inscriptions')
    expect(wrapper.text()).toContain('Inscriptions par classe')
    expect(wrapper.text()).toContain('Démographie du département')
    expect(wrapper.find('.line-chart').exists()).toBe(true)
    expect(wrapper.text()).toContain('Étudiants')
    expect(wrapper.text()).toContain('Programmes du département')
    expect(wrapper.text()).toContain('Votre périmètre')
    expect(wrapper.text()).toContain('Pilotage des effectifs et étudiants')
    expect(wrapper.text()).toContain('Toutes filières')
  })

  it('shows teacher assignments separately from the dashboard', async () => {
    mockDepartmentApi()
    const wrapper = mountView()
    await flushPromises()
    await signIn(wrapper)

    const assignmentsLink = wrapper.findAll('#side-nav a').find((link) => link.text().includes('Affectations pédagogiques'))
    await assignmentsLink?.trigger('click')

    expect(wrapper.get('h1').text()).toBe('Affectations pédagogiques')
    expect(wrapper.text()).toContain('Affectations des enseignants')
    expect(wrapper.text()).not.toContain('Inscriptions validées')
    expect(wrapper.text()).not.toContain('Programmes du département')
  })

  it('submits new programmes as drafts and refreshes the departmental workspace', async () => {
    mockDepartmentApi()
    const wrapper = mountView()
    await flushPromises()
    await signIn(wrapper)
    await wrapper.get('button.action-button').trigger('click')
    const dialog = wrapper.get('[aria-labelledby="programme-dialog-title"]')
    await dialog.get('input[placeholder="Ex. LIC-INF-L2"]').setValue('LIC-INFO-L3')
    await dialog.get('input[placeholder="Ex. 2026.1"]').setValue('2026.2')
    await dialog.get('label').trigger('click')
    const programmeSelects = dialog.findAll('select')
    const filiereSelect = programmeSelects.find((select) => select.text().includes('Choisir une filière'))
    const classeSelect = programmeSelects.find((select) => select.text().includes('Choisir une classe'))
    expect(filiereSelect).toBeDefined()
    expect(classeSelect).toBeDefined()
    await filiereSelect?.setValue('field-1')
    await classeSelect?.setValue('class-1')
    await dialog.get('form').trigger('submit')
    await flushPromises()

    const createCall = fetchMock.mock.calls.find(([url, init]) => String(url).endsWith(`/departements/${departmentId}/programmes`) && init?.method === 'POST')
    expect(createCall).toBeDefined()
    expect(JSON.parse(String(createCall?.[1]?.body))).toMatchObject({ code: 'LIC-INFO-L3', version: '2026.2', status: 'BROUILLON', filiereId: 'field-1', classeId: 'class-1' })
    expect(wrapper.text()).toContain('Programmes du département')
  })

  it('restores authenticated workspace and active section after a browser refresh (F5)', async () => {
    mockDepartmentApi()
    setPortalCredentials('chef', 'test-password')
    vi.stubGlobal('fetch', fetchMock)
    const router = createRouter({
      history: createMemoryHistory(),
      routes: [
        { path: '/', name: 'home', component: DepartmentView },
        { path: '/operations', name: 'operations', component: { template: '<div />' } },
        { path: '/administration', name: 'administration', component: { template: '<div />' } },
        { path: '/etudiant/demandes', name: 'student-requests', component: { template: '<div />' } },
      ],
    })
    await router.push('/?dept=dept-1&section=campaigns')
    await router.isReady()

    const wrapper = mount(DepartmentView, { global: { plugins: [router] } })
    await flushPromises()

    expect(wrapper.find('#side-nav').exists()).toBe(true)
    expect(wrapper.text()).toContain('Créer une campagne de notes')
    expect(wrapper.find('.sky-login-page').exists()).toBe(false)
  })

  it('clears credentials on 401 expiration but preserves sessionStorage on temporary network failure', async () => {
    setPortalCredentials('chef', 'test-password')
    fetchMock.mockImplementation(async (input) => {
      const url = String(input)
      if (url.endsWith('/referentiel/departements')) return response([{ id: departmentId, code: 'INFO', libelle: 'Informatique', actif: true }])
      throw new TypeError('Failed to fetch')
    })

    const networkWrapper = mountView()
    await flushPromises()
    expect(networkWrapper.text()).toContain('Service momentanément indisponible')
    expect(window.sessionStorage.getItem('eniabt.api.authorization')).toBeTruthy()

    fetchMock.mockImplementation(async (input) => {
      const url = String(input)
      if (url.endsWith('/referentiel/departements')) return response([{ id: departmentId, code: 'INFO', libelle: 'Informatique', actif: true }])
      return response({ message: 'Unauthorized' }, 401)
    })

    const expiredWrapper = mountView()
    await flushPromises()
    expect(expiredWrapper.text()).toContain('Votre session a expiré')
    expect(window.sessionStorage.getItem('eniabt.api.authorization')).toBeNull()
  })

  it('expands the deliberations submenu in the sidebar and switches between deliberations, appeals, and retakes', async () => {
    mockDepartmentApi()
    const wrapper = mountView()
    await flushPromises()
    await signIn(wrapper)

    const toggle = wrapper.get('button[aria-controls="deliberations-submenu"]')
    expect(toggle.attributes('aria-expanded')).toBe('false')
    await toggle.trigger('click')
    expect(toggle.attributes('aria-expanded')).toBe('true')

    const appealsLink = wrapper.findAll('#deliberations-submenu a').find((a) => a.text().includes('Réclamations étudiantes'))
    expect(appealsLink).toBeDefined()
    await appealsLink!.trigger('click')
    await flushPromises()
    expect(wrapper.text()).toContain('Aucune réclamation enregistrée.')

    const retakesLink = wrapper.findAll('#deliberations-submenu a').find((a) => a.text().includes('Programmation des rattrapages'))
    await retakesLink!.trigger('click')
    await flushPromises()
    expect(wrapper.text()).toContain('Programmer une session')
  })
})
