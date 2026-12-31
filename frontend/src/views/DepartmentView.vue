<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import eniLogo from '../assets/eni-abt-logo.png'
import SkyLearnLayout from '../components/SkyLearnLayout.vue'
import StateNotice from '../components/ui/StateNotice.vue'
import StatusBadge from '../components/ui/StatusBadge.vue'
import PortalSwitcher from '../components/ui/PortalSwitcher.vue'
import PortalMismatchBanner from '../components/ui/PortalMismatchBanner.vue'
import DepartmentWorkflowHub from '../components/DepartmentWorkflowHub.vue'
import DepartmentEnrollmentHub from '../components/DepartmentEnrollmentHub.vue'
import { formatDateFr, formatDutyLabel } from '../utils/formatters'
import { watchFeedbackToast } from '../utils/feedback'
import { resolvePortalMismatch, type PortalMismatchInfo } from '../utils/portalAuth'
import {
  authApi,
  clearApiCredentials,
  departmentApi,
  isServiceUnavailableError,
  restorePortalCredentials,
  setPortalCredentials,
  type Department,
  type DepartmentOverview,
  type DepartmentProgram,
  type DepartmentReferences,
  type DepartmentAssignment,
  type ProgrammeInput,
  type AssignmentInput,
} from '../services/api'

type DepartmentWorkflowModule =
  | 'campaigns'
  | 'evaluations'
  | 'grades'
  | 'validation'
  | 'deliberations'
  | 'appeals'
  | 'retakes'
  | 'planning'
  | 'announcements'
  | 'requests'
  | 'reports'
  | 'archives'
  | 'notifications'

const route = useRoute()
const router = useRouter()
const WORKFLOW_MODULES: readonly DepartmentWorkflowModule[] = [
  'campaigns',
  'evaluations',
  'grades',
  'validation',
  'deliberations',
  'appeals',
  'retakes',
  'planning',
  'announcements',
  'requests',
  'reports',
  'archives',
  'notifications',
]
type DepartmentSection = 'dashboard' | 'assignments' | 'enrollment' | DepartmentWorkflowModule
const campaignsMenuOpen = ref(false)
const deliberationsMenuOpen = ref(false)

const departments = ref<Department[]>([])
const accessibleDepartments = ref<Department[]>([])
const isAdminSession = ref(false)
const selectedDepartment = ref('')
const overview = ref<DepartmentOverview | null>(null)
const programmes = ref<DepartmentProgram[]>([])
const references = ref<DepartmentReferences | null>(null)
const assignments = ref<DepartmentAssignment[]>([])
const login = ref('')
const password = ref('')
const search = ref('')
const loadingDepartments = ref(true)
const loadingWorkspace = ref(false)
const restoringSession = ref(false)
const authenticated = ref(false)
const activeWorkflowModule = ref<DepartmentWorkflowModule | null>(null)
const activeSidebarItem = ref<DepartmentSection>('dashboard')
watch([activeSidebarItem, activeWorkflowModule], () => {
  error.value = ''
  assignmentError.value = ''
  if (authenticated.value) {
    void syncRouteQuery()
  }
})
watch(selectedDepartment, () => {
  if (authenticated.value) {
    void syncRouteQuery()
  }
})
const error = ref('')
const portalMismatch = ref<PortalMismatchInfo | null>(null)
const assignmentError = ref('')
watchFeedbackToast(error, 'error')
watchFeedbackToast(assignmentError, 'error')
const lastUpdated = ref<Date | null>(null)
const pilotageHeadcounts = ref<Awaited<ReturnType<typeof departmentApi.pilotageHeadcounts>> | null>(null)
const pilotageStudents = ref<Awaited<ReturnType<typeof departmentApi.pilotageStudents>> | null>(null)
const pilotageProgression = ref<Awaited<ReturnType<typeof departmentApi.pilotageGradeProgression>> | null>(null)
const studentFilters = ref({ filiereId: '', classeId: '', statut: '', q: '', page: 0 })
const saving = ref(false)
const programmeDialogOpen = ref(false)
const assignmentDialogOpen = ref(false)
const editingProgrammeId = ref<string | null>(null)
const programmeForm = ref<ProgrammeInput>({
  code: '',
  version: '',
  filiereId: '',
  classeId: '',
  effectiveFrom: '',
  effectiveUntil: null,
  status: 'BROUILLON',
})
const assignmentForm = ref<AssignmentInput>({
  teacherId: '',
  courseUnitId: '',
  duty: 'LECTURER',
  validFrom: '',
  validUntil: null,
})

const departmentLabel = computed(() => overview.value?.department.label ?? 'Espace départemental')
const visibleProgrammes = computed(() => {
  const term = search.value.trim().toLocaleLowerCase('fr')
  if (!term) return programmes.value
  return programmes.value.filter((programme) =>
    [programme.code, programme.filiere, programme.classe, programme.status]
      .join(' ')
      .toLocaleLowerCase('fr')
      .includes(term),
  )
})
const dashboardClasses = computed(() => pilotageHeadcounts.value?.parClasse ?? [])
const dashboardFields = computed(() => pilotageHeadcounts.value?.parFiliere ?? [])
const dashboardGroups = computed(() => pilotageHeadcounts.value?.parGroupe ?? [])
const maxClassSize = computed(() => Math.max(1, ...dashboardClasses.value.map((item) => item.total)))
const annualEnrollmentItems = computed(() => pilotageHeadcounts.value?.evolutionAnnuelle ?? [])
const maxAnnualEnrollment = computed(() => Math.max(1, ...annualEnrollmentItems.value.map((item) => item.total)))
const annualEnrollmentPoints = computed(() => {
  const items = annualEnrollmentItems.value
  const width = 620
  const left = 48
  const bottom = 246
  const top = 18
  return items.map((item, index) => ({
    ...item,
    x: items.length < 2 ? left + width / 2 : left + (index * width) / (items.length - 1),
    y: bottom - (item.total / maxAnnualEnrollment.value) * (bottom - top),
  }))
})
const annualEnrollmentPath = computed(() => {
  const points = annualEnrollmentPoints.value
  if (!points.length) return ''
  if (points.length === 1) return `M ${points[0]!.x} ${points[0]!.y}`
  return points.slice(1).reduce((path, point, index) => {
    const previous = points[index]!
    const middleX = (previous.x + point.x) / 2
    return `${path} Q ${middleX} ${previous.y} ${middleX} ${(previous.y + point.y) / 2} T ${point.x} ${point.y}`
  }, `M ${points[0]!.x} ${points[0]!.y}`)
})
const gradeChartItems = computed(() => pilotageProgression.value?.items ?? [])
const maxGradeChartValue = computed(() => Math.max(1, ...gradeChartItems.value.map((item) => item.attendus)))
const gradeProgressSummary = computed(() => {
  const expected = gradeChartItems.value.reduce((total, item) => total + item.attendus, 0)
  const received = gradeChartItems.value.reduce((total, item) => total + item.recus, 0)
  return { expected, received, percent: expected ? Math.round((received / expected) * 100) : 0 }
})
const donutPalette = ['#ff5991', '#ffb900', '#32a5eb', '#a94aff', '#49c1c3']
function distributionDonut(items: { label: string; total: number }[]) {
  const total = items.reduce((sum, item) => sum + item.total, 0)
  if (!total) return 'conic-gradient(#e5e7eb 0deg 360deg)'
  let cursor = 0
  const stops = items.map((item, index) => {
    const start = cursor
    cursor += (item.total / total) * 360
    return `${donutPalette[index % donutPalette.length]} ${start}deg ${cursor}deg`
  })
  return `conic-gradient(${stops.join(', ')})`
}

function applySectionFromQuery(sectionParam: unknown) {
  if (typeof sectionParam !== 'string') return
  if (sectionParam === 'dashboard' || sectionParam === 'assignments' || sectionParam === 'enrollment') {
    activeSidebarItem.value = sectionParam
    activeWorkflowModule.value = null
    return
  }
  if ((WORKFLOW_MODULES as readonly string[]).includes(sectionParam)) {
    const mod = sectionParam as DepartmentWorkflowModule
    selectWorkflowModule(mod)
  }
}

function selectWorkflowModule(mod: DepartmentWorkflowModule) {
  activeSidebarItem.value = mod
  activeWorkflowModule.value = mod
  if (mod === 'campaigns' || mod === 'evaluations' || mod === 'grades') {
    campaignsMenuOpen.value = true
  }
  if (mod === 'deliberations' || mod === 'appeals' || mod === 'retakes') {
    deliberationsMenuOpen.value = true
  }
}

async function syncRouteQuery() {
  const nextQuery: Record<string, string> = {}
  if (selectedDepartment.value) nextQuery.dept = selectedDepartment.value
  if (activeSidebarItem.value !== 'dashboard') nextQuery.section = activeSidebarItem.value
  if (route.query.dept === nextQuery.dept && route.query.section === nextQuery.section) return
  await router.replace({ query: nextQuery }).catch(() => {})
}

async function loadDepartments() {
  loadingDepartments.value = true
  error.value = ''
  try {
    departments.value = await departmentApi.list()
    const queryDept = typeof route.query.dept === 'string' ? route.query.dept : ''
    const matchedDept = departments.value.find((d) => d.id === queryDept || d.code === queryDept)
    selectedDepartment.value = matchedDept?.id ?? departments.value[0]?.id ?? ''
    if (!departments.value.length) error.value = 'Aucun département actif n’est configuré.'
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : 'Chargement des départements impossible.'
  } finally {
    loadingDepartments.value = false
  }
}

async function loadPilotage() {
  if (typeof departmentApi.pilotageHeadcounts !== 'function') return
  const [hc, st, gp] = await Promise.all([
    departmentApi.pilotageHeadcounts(selectedDepartment.value, {
      filiereId: studentFilters.value.filiereId || undefined,
      classeId: studentFilters.value.classeId || undefined,
      statut: studentFilters.value.statut || undefined,
    }).catch(() => null),
    departmentApi.pilotageStudents(selectedDepartment.value, {
      filiereId: studentFilters.value.filiereId || undefined,
      classeId: studentFilters.value.classeId || undefined,
      statut: studentFilters.value.statut || undefined,
      q: studentFilters.value.q || undefined,
      page: studentFilters.value.page,
      size: 10,
    }).catch(() => null),
    departmentApi.pilotageGradeProgression(selectedDepartment.value, 0, 10).catch(() => null),
  ])
  pilotageHeadcounts.value = hc
  pilotageStudents.value = st
  pilotageProgression.value = gp
}

async function fetchWorkspaceData() {
  const [nextOverview, nextProgrammes, nextReferences, nextAssignments] = await Promise.all([
    departmentApi.overview(selectedDepartment.value),
    departmentApi.programmes(selectedDepartment.value),
    departmentApi.references(selectedDepartment.value),
    departmentApi.assignments(selectedDepartment.value),
  ])
  overview.value = nextOverview
  programmes.value = nextProgrammes
  references.value = nextReferences
  assignments.value = nextAssignments
  await loadPilotage()
  const me = typeof authApi?.me === 'function' ? await authApi.me().catch(() => null) : null
  isAdminSession.value = Boolean(me?.roles?.includes('ADMIN'))
  accessibleDepartments.value = me?.departments?.length
    ? me.departments.map((d) => ({
        id: d.departement_id || d.id,
        code: d.code,
        libelle: d.libelle,
        actif: true,
      }))
    : departments.value
  lastUpdated.value = new Date()
  authenticated.value = true
  await syncRouteQuery()
}

const selectableDepartments = computed(() =>
  isAdminSession.value ? departments.value : accessibleDepartments.value,
)

async function connect() {
  if (loadingWorkspace.value) return
  if (!selectedDepartment.value || !login.value.trim() || !password.value) {
    error.value = 'Choisissez un département et renseignez vos identifiants.'
    return
  }
  setPortalCredentials(login.value.trim(), password.value)
  loadingWorkspace.value = true
  error.value = ''
  portalMismatch.value = null
  try {
    await fetchWorkspaceData()
  } catch (reason) {
    let message = reason instanceof Error ? reason.message : 'Accès refusé ou service indisponible.'
    const mismatch = await resolvePortalMismatch('department', message)
    if (mismatch) {
      portalMismatch.value = mismatch
      overview.value = null
      programmes.value = []
      authenticated.value = false
    } else {
      if (message.includes('droits nécessaires') && typeof authApi?.me === 'function') {
        const me = await authApi.me().catch(() => null)
        if (me?.departments?.length) {
          const allowed = me.departments.map((d) => `${d.libelle} (${d.code})`).join(', ')
          message = `Ce compte ne dispose pas des droits nécessaires pour ce département. Départements autorisés : ${allowed}.`
        } else if (me) {
          message = 'Ce compte est authentifié mais ne possède aucun mandat départemental actif.'
        } else {
          clearApiCredentials()
        }
      } else if (!isServiceUnavailableError(reason)) {
        clearApiCredentials()
      }
      error.value = message
      overview.value = null
      programmes.value = []
      authenticated.value = false
    }
  } finally {
    loadingWorkspace.value = false
  }
}

async function restoreSessionIfPresent() {
  const restoredLogin = restorePortalCredentials()
  if (!restoredLogin || !selectedDepartment.value) return
  restoringSession.value = true
  loadingWorkspace.value = true
  login.value = restoredLogin
  error.value = ''
  portalMismatch.value = null
  try {
    await fetchWorkspaceData()
  } catch (reason) {
    if (isServiceUnavailableError(reason)) {
      error.value = 'Service momentanément indisponible. Votre session locale est conservée ; réessayez lorsque le serveur est joignable.'
    } else {
      clearApiCredentials()
      error.value = 'Votre session a expiré ou n’est plus valide. Veuillez vous reconnecter.'
    }
    overview.value = null
    programmes.value = []
    authenticated.value = false
  } finally {
    restoringSession.value = false
    loadingWorkspace.value = false
  }
}

async function changeDepartment() {
  overview.value = null
  programmes.value = []
  references.value = null
  assignments.value = []
  const wasAuthenticated = authenticated.value
  authenticated.value = false
  error.value = ''
  if (wasAuthenticated) await connect()
}

function disconnect() {
  clearApiCredentials()
  authenticated.value = false
  portalMismatch.value = null
  login.value = ''
  password.value = ''
  error.value = ''
  overview.value = null
  programmes.value = []
  references.value = null
  assignments.value = []
  activeWorkflowModule.value = null
  activeSidebarItem.value = 'dashboard'
  error.value = ''
}

async function refreshWorkspace() {
  if (!authenticated.value) return
  loadingWorkspace.value = true
  error.value = ''
  try {
    const [nextOverview, nextProgrammes, nextReferences, nextAssignments] = await Promise.all([
      departmentApi.overview(selectedDepartment.value),
      departmentApi.programmes(selectedDepartment.value),
      departmentApi.references(selectedDepartment.value),
      departmentApi.assignments(selectedDepartment.value),
    ])
    overview.value = nextOverview
    programmes.value = nextProgrammes
    references.value = nextReferences
    assignments.value = nextAssignments
    await loadPilotage()
    lastUpdated.value = new Date()
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : 'Actualisation impossible.'
  } finally {
    loadingWorkspace.value = false
  }
}

function openProgrammeForm(programme?: DepartmentProgram) {
  editingProgrammeId.value = programme?.id ?? null
  programmeForm.value = programme
    ? {
        code: programme.code,
        version: programme.version,
        filiereId: programme.filiere_id,
        classeId: programme.classe_id,
        effectiveFrom: programme.effective_from,
        effectiveUntil: programme.effective_until,
        status: programme.status as ProgrammeInput['status'],
      }
    : {
        code: '',
        version: '',
        filiereId: references.value?.filieres[0]?.id ?? '',
        classeId: references.value?.classes[0]?.id ?? '',
        effectiveFrom: new Date().toISOString().slice(0, 10),
        effectiveUntil: null,
        status: 'BROUILLON',
      }
  error.value = ''
  programmeDialogOpen.value = true
}

async function saveProgramme() {
  if (!selectedDepartment.value) return
  saving.value = true
  error.value = ''
  try {
    if (editingProgrammeId.value) {
      await departmentApi.updateProgramme(selectedDepartment.value, editingProgrammeId.value, programmeForm.value)
    } else {
      await departmentApi.createProgramme(selectedDepartment.value, programmeForm.value)
    }
    programmeDialogOpen.value = false
    await refreshWorkspace()
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : 'Enregistrement du programme impossible.'
  } finally {
    saving.value = false
  }
}

function openAssignmentDialog() {
  assignmentError.value = ''
  assignmentForm.value = {
    teacherId: references.value?.teachers[0]?.id ?? '',
    courseUnitId: references.value?.courseUnits[0]?.id ?? '',
    duty: 'LECTURER',
    validFrom: new Date().toISOString().slice(0, 10),
    validUntil: null,
  }
  assignmentDialogOpen.value = true
}

async function saveAssignment() {
  if (!selectedDepartment.value) return
  saving.value = true
  assignmentError.value = ''
  try {
    await departmentApi.createAssignment(selectedDepartment.value, assignmentForm.value)
    assignmentDialogOpen.value = false
    await refreshWorkspace()
  } catch (reason) {
    assignmentError.value = reason instanceof Error ? reason.message : 'Création de l’affectation impossible.'
  } finally {
    saving.value = false
  }
}

onMounted(async () => {
  await loadDepartments()
  applySectionFromQuery(route.query.section)
  await restoreSessionIfPresent()
})
</script>

<template>
  <SkyLearnLayout
    :show-navigation="authenticated"
    :roles="['RESPONSABLE_DEPARTEMENT']"
    v-model:search-model="search"
    :role-label="authenticated ? overview?.roleLabel ?? 'Utilisateur autorisé' : 'Invité'"
    :user-label="authenticated ? login : 'EN'"
    :user-subtitle="authenticated ? departmentLabel : 'Connexion requise'"
    search-placeholder="Rechercher tout… #cours, #programmes, #quiz, #actualités, #événements"
    logout-to="/"
    @logout="disconnect"
  >
    <template #navigation="{ closeSidebar }">
      <li :class="{ active: activeSidebarItem === 'dashboard' }">
        <a href="#department-dashboard" @click.prevent="activeSidebarItem = 'dashboard'; activeWorkflowModule = null; closeSidebar()">
          <i class="fas fa-tachometer-alt" />Tableau de bord
        </a>
      </li>
      <li :class="{ active: activeSidebarItem === 'assignments' }">
        <a href="#affectations" @click.prevent="activeSidebarItem = 'assignments'; activeWorkflowModule = null; closeSidebar()">
          <i class="fas fa-chalkboard-teacher" />Affectations pédagogiques
        </a>
      </li>
      <p class="others-label">Gestion départementale</p>
      <li :class="{ active: activeSidebarItem === 'enrollment' }">
        <a href="#department-enrollment" @click.prevent="activeSidebarItem = 'enrollment'; activeWorkflowModule = null; closeSidebar()">
          <i class="fas fa-user-graduate" />Scolarité
        </a>
      </li>
      <li>
        <button
          type="button"
          class="sky-nav-group-toggle"
          :class="{ 'is-active': activeSidebarItem === 'campaigns' || activeSidebarItem === 'evaluations' || activeSidebarItem === 'grades' }"
          :aria-expanded="campaignsMenuOpen"
          aria-controls="campaigns-submenu"
          @click="campaignsMenuOpen = !campaignsMenuOpen"
        >
          <span><i class="fas fa-clipboard-list" aria-hidden="true" />Campagnes &amp; notes</span>
          <i class="fas" :class="campaignsMenuOpen ? 'fa-chevron-up' : 'fa-chevron-down'" aria-hidden="true" />
        </button>
        <ul v-show="campaignsMenuOpen" id="campaigns-submenu" class="sky-nav-submenu">
          <li :class="{ active: activeSidebarItem === 'campaigns' }">
            <a href="#department-workflow-panel" @click.prevent="selectWorkflowModule('campaigns'); closeSidebar()">
              <i class="fas fa-calendar-check" aria-hidden="true" />Campagnes de notes
            </a>
          </li>
          <li :class="{ active: activeSidebarItem === 'evaluations' }">
            <a href="#department-workflow-panel" @click.prevent="selectWorkflowModule('evaluations'); closeSidebar()">
              <i class="fas fa-file-signature" aria-hidden="true" />Évaluations &amp; autorisations
            </a>
          </li>
          <li :class="{ active: activeSidebarItem === 'grades' }">
            <a href="#department-workflow-panel" @click.prevent="selectWorkflowModule('grades'); closeSidebar()">
              <i class="fas fa-table" aria-hidden="true" />Consultation des notes
            </a>
          </li>
        </ul>
      </li>
      <li :class="{ active: activeSidebarItem === 'validation' }">
        <a href="#department-workflow-panel" @click.prevent="selectWorkflowModule('validation'); closeSidebar()">
          <i class="fas fa-check-double" />Validation académique
        </a>
      </li>
      <li>
        <button
          type="button"
          class="sky-nav-group-toggle"
          :class="{ 'is-active': activeSidebarItem === 'deliberations' || activeSidebarItem === 'appeals' || activeSidebarItem === 'retakes' }"
          :aria-expanded="deliberationsMenuOpen"
          aria-controls="deliberations-submenu"
          @click="deliberationsMenuOpen = !deliberationsMenuOpen"
        >
          <span><i class="fas fa-graduation-cap" aria-hidden="true" />Délibérations &amp; réclamations</span>
          <i class="fas" :class="deliberationsMenuOpen ? 'fa-chevron-up' : 'fa-chevron-down'" aria-hidden="true" />
        </button>
        <ul v-show="deliberationsMenuOpen" id="deliberations-submenu" class="sky-nav-submenu">
          <li :class="{ active: activeSidebarItem === 'deliberations' }">
            <a href="#department-workflow-panel" @click.prevent="selectWorkflowModule('deliberations'); closeSidebar()">
              <i class="fas fa-list-check" aria-hidden="true" />Délibérations
            </a>
          </li>
          <li :class="{ active: activeSidebarItem === 'appeals' }">
            <a href="#department-workflow-panel" @click.prevent="selectWorkflowModule('appeals'); closeSidebar()">
              <i class="fas fa-exclamation-circle" aria-hidden="true" />Réclamations étudiantes
            </a>
          </li>
          <li :class="{ active: activeSidebarItem === 'retakes' }">
            <a href="#department-workflow-panel" @click.prevent="selectWorkflowModule('retakes'); closeSidebar()">
              <i class="fas fa-calendar-plus" aria-hidden="true" />Programmation des rattrapages
            </a>
          </li>
        </ul>
      </li>
      <li :class="{ active: activeSidebarItem === 'planning' }">
        <a href="#department-workflow-panel" @click.prevent="activeSidebarItem = 'planning'; activeWorkflowModule = 'planning'; closeSidebar()">
          <i class="fas fa-calendar-alt" />Planification
        </a>
      </li>
      <li :class="{ active: activeSidebarItem === 'announcements' }">
        <a href="#department-workflow-panel" @click.prevent="activeSidebarItem = 'announcements'; activeWorkflowModule = 'announcements'; closeSidebar()">
          <i class="fas fa-bullhorn" />Annonces départementales
        </a>
      </li>
      <li :class="{ active: activeSidebarItem === 'requests' }">
        <a href="#department-workflow-panel" @click.prevent="activeSidebarItem = 'requests'; activeWorkflowModule = 'requests'; closeSidebar()">
          <i class="fas fa-file-alt" />Demandes départementales
        </a>
      </li>
      <li :class="{ active: activeSidebarItem === 'reports' }">
        <a href="#department-workflow-panel" @click.prevent="activeSidebarItem = 'reports'; activeWorkflowModule = 'reports'; closeSidebar()">
          <i class="fas fa-chart-bar" />Rapports
        </a>
      </li>
      <li :class="{ active: activeSidebarItem === 'archives' }">
        <a href="#department-workflow-panel" @click.prevent="activeSidebarItem = 'archives'; activeWorkflowModule = 'archives'; closeSidebar()">
          <i class="fas fa-archive" />Archives
        </a>
      </li>
      <li :class="{ active: activeSidebarItem === 'notifications' }">
        <a href="#department-workflow-panel" @click.prevent="activeSidebarItem = 'notifications'; activeWorkflowModule = 'notifications'; closeSidebar()">
          <i class="fas fa-bell" />Notifications
        </a>
      </li>
      <p class="others-label">Autres espaces</p>
      <li>
        <RouterLink to="/enseignant" @click="closeSidebar">
          <i class="fas fa-user-check" aria-hidden="true" />Espace enseignant
        </RouterLink>
      </li>
    </template>

    <nav v-if="authenticated && activeSidebarItem !== 'dashboard'" style="--bs-breadcrumb-divider: '>'" aria-label="breadcrumb">
      <ol class="breadcrumb">
        <li class="breadcrumb-item"><RouterLink to="/">Accueil</RouterLink></li>
        <li class="breadcrumb-item active" aria-current="page">
          {{ authenticated ? departmentLabel : 'Département' }}
        </li>
      </ol>
    </nav>

    <!-- Restauration de session (évite le flash de la page de connexion au F5) -->
    <section v-if="!authenticated && restoringSession" class="sky-panel my-4 mx-auto" style="max-width: 560px">
      <StateNotice
        kind="loading"
        title="Restauration de votre session…"
        message="Vérification de vos droits d’accès et rechargement du département."
      />
    </section>

    <!-- Connexion -->
    <section v-else-if="!authenticated" class="sky-login-page">
      <div class="eni-auth-card-wrap">
        <div class="login-brand">
          <img class="login-logo" :src="eniLogo" alt="Logo officiel de l’ENI-ABT" />
        </div>
        <div class="card eni-auth-card">
          <h1 class="form-title">
            <span class="eni-auth-portal-badge">ENI-ABT · Espace départemental</span>
            <span class="d-block"><i class="fas fa-lock me-2" aria-hidden="true" />Connexion</span>
          </h1>
          <div class="card-body">
            <p class="text-muted small">Connectez-vous pour accéder à l’espace départemental.</p>
            <PortalMismatchBanner v-if="portalMismatch" :mismatch="portalMismatch" @reset="disconnect" />
            <p v-else-if="error" class="alert alert-danger py-2 small" role="alert">{{ error }}</p>
            <p v-else-if="assignmentError" class="alert alert-danger py-2 small" role="alert">{{ assignmentError }}</p>
            <p v-else-if="loadingDepartments" class="alert alert-light py-2 small" role="status">
              Chargement des départements…
            </p>
            <form @submit.prevent="connect">
              <div class="mb-3">
                <label class="form-label" for="department"><i class="fas fa-building me-2" aria-hidden="true" />Département</label>
                <select
                  id="department"
                  v-model="selectedDepartment"
                  class="form-select"
                  :disabled="loadingDepartments || !departments.length || loadingWorkspace"
                  required
                >
                  <option value="" disabled>Sélectionner un département</option>
                  <option v-for="department in departments" :key="department.id" :value="department.id">
                    {{ department.libelle }} · {{ department.code }}
                  </option>
                </select>
              </div>
              <div class="mb-3">
                <label class="form-label" for="login"><i class="fas fa-address-card me-2" aria-hidden="true" />Identifiant</label>
                <input
                  id="login"
                  v-model="login"
                  class="form-control"
                  autocomplete="username"
                  placeholder="Votre identifiant"
                  required
                />
              </div>
              <div class="mb-3">
                <label class="form-label" for="password"><i class="fas fa-key me-2" aria-hidden="true" />Mot de passe</label>
                <input
                  id="password"
                  v-model="password"
                  type="password"
                  class="form-control"
                  autocomplete="current-password"
                  placeholder="Votre mot de passe"
                  required
                />
              </div>
              <button
                class="btn btn-primary w-100"
                type="submit"
                :disabled="loadingWorkspace || loadingDepartments || !selectedDepartment"
              >
                <i class="fas fa-sign-in-alt me-1" aria-hidden="true" />
                {{ loadingWorkspace ? 'Vérification…' : 'Accéder à mon espace' }}
              </button>
            </form>
            <p class="small text-center mt-3 mb-0">
              Vous êtes étudiant ?
              <RouterLink to="/etudiant/demandes">Accéder à la connexion étudiant</RouterLink>
            </p>
            <PortalSwitcher />
          </div>
        </div>
      </div>
    </section>

    <!-- Tableau de bord -->
    <template v-else-if="overview">
      <div id="department-dashboard" class="department-dashboard-heading d-flex justify-content-between align-items-center flex-wrap gap-2 mb-3 no-print" :class="{ 'dashboard-heading-active': activeSidebarItem === 'dashboard' }">
        <h1 v-if="activeSidebarItem === 'dashboard'" class="title-1 mb-0">Tableau de bord</h1>
        <h1 v-else-if="activeSidebarItem === 'assignments'" class="title-1 mb-0">Affectations pédagogiques</h1>
        <div class="d-flex align-items-center gap-2">
          <select
            v-if="selectableDepartments.length > 1"
            class="form-select form-select-sm"
            style="width: auto"
            v-model="selectedDepartment"
            @change="changeDepartment"
          >
            <option v-for="department in selectableDepartments" :key="department.id" :value="department.id">
              {{ department.libelle }} · {{ department.code }}
            </option>
          </select>
          <span v-else class="badge bg-light text-dark border px-3 py-2">
            {{ overview.department.label }} · {{ overview.department.code }}
          </span>
          <button
            v-if="activeSidebarItem === 'dashboard' || activeSidebarItem === 'assignments'"
            class="btn btn-light btn-sm"
            type="button"
            :disabled="loadingWorkspace"
            @click="refreshWorkspace"
          >
            <i class="fas fa-sync-alt" /> Actualiser
          </button>
        </div>
      </div>

      <p v-if="error" class="alert alert-danger py-2" role="alert">{{ error }}</p>

      <DepartmentWorkflowHub
        v-model:active-module="activeWorkflowModule"
        :department-id="selectedDepartment"
        :department-label="departmentLabel"
        @update:active-module="(mod) => { if (mod) selectWorkflowModule(mod) }"
      />

      <DepartmentEnrollmentHub
        v-if="activeSidebarItem === 'enrollment'"
        id="department-enrollment"
        :department-id="selectedDepartment"
      />

      <template v-if="activeSidebarItem === 'dashboard'">
      <div class="department-dashboard-content">
      <section class="department-kpi-grid" aria-label="Indicateurs du département">
        <article v-for="metric in [
          { label: 'Étudiants', value: overview.validatedEnrollments, icon: 'fa-user-graduate', tone: 'teal' },
          { label: 'Programmes', value: overview.activePrograms, icon: 'fa-book-open', tone: 'gold' },
          { label: 'Éléments de cours', value: overview.courseUnits, icon: 'fa-chalkboard', tone: 'rose' },
          { label: 'Enseignants', value: overview.activeTeachers, icon: 'fa-chalkboard-teacher', tone: 'violet' },
          { label: 'Dossiers en attente', value: pilotageHeadcounts?.dossiersIncomplets ?? 0, icon: 'fa-hourglass-half', tone: 'rose' },
          { label: 'Classes', value: dashboardClasses.length, icon: 'fa-layer-group', tone: 'violet' },
          { label: 'Affectations', value: assignments.length, icon: 'fa-chalkboard-teacher', tone: 'gold' },
          { label: 'Évaluations', value: pilotageProgression?.total ?? 0, icon: 'fa-clipboard-check', tone: 'teal' },
        ]" :key="metric.label" class="department-kpi-card">
          <span class="department-kpi-icon" :class="`tone-${metric.tone}`"><i class="fas" :class="metric.icon" aria-hidden="true" /></span>
          <span class="department-kpi-divider" aria-hidden="true" />
          <div class="department-kpi-copy"><span>{{ metric.label }}</span><strong>{{ metric.value.toLocaleString('fr-FR') }}</strong></div>
        </article>
      </section>

      <section class="department-chart-grid" aria-label="Graphiques du département">
        <article class="sky-panel dashboard-chart-panel">
          <h2>Évolution des inscriptions</h2>
          <div class="dashboard-chart-legend"><span class="chart-legend-key cyan-key" /> Étudiants</div>
          <div v-if="annualEnrollmentPoints.length" class="line-chart-wrap">
            <svg class="line-chart" viewBox="0 0 720 300" role="img" aria-label="Évolution annuelle des inscriptions">
              <g class="chart-grid-lines"><line v-for="tick in 5" :key="tick" x1="48" :y1="18 + (tick - 1) * 57" x2="684" :y2="18 + (tick - 1) * 57" /></g>
              <g class="chart-axis-labels"><text v-for="tick in 5" :key="tick" x="36" :y="22 + (tick - 1) * 57" text-anchor="end">{{ Math.round(maxAnnualEnrollment * (5 - tick) / 4) }}</text></g>
              <path class="line-chart-area" :d="`${annualEnrollmentPath} L ${annualEnrollmentPoints[annualEnrollmentPoints.length - 1]?.x ?? 48} 246 L ${annualEnrollmentPoints[0]?.x ?? 48} 246 Z`" />
              <path class="line-chart-line" :d="annualEnrollmentPath" />
              <g v-for="point in annualEnrollmentPoints" :key="point.id"><circle class="line-chart-point" :cx="point.x" :cy="point.y" r="4" /><text class="chart-x-label" :x="point.x" y="276" text-anchor="middle">{{ point.annee }}</text></g>
            </svg>
          </div>
          <p v-else class="dashboard-empty">Aucune évolution annuelle disponible.</p>
        </article>

        <article class="sky-panel dashboard-chart-panel">
          <h2>Inscriptions par classe</h2>
          <div class="dashboard-chart-legend"><span class="chart-legend-key gold-key" /> Étudiants</div>
          <div v-if="dashboardClasses.length" class="column-chart" role="list" aria-label="Étudiants par classe">
            <div class="column-chart-y-axis"><span>{{ maxClassSize }}</span><span>{{ Math.round(maxClassSize * .66) }}</span><span>{{ Math.round(maxClassSize * .33) }}</span><span>0</span></div>
            <div class="column-chart-plot"><div v-for="(item, index) in dashboardClasses" :key="item.id" class="column-chart-group" role="listitem">
              <div class="column-chart-bars"><span class="column-chart-bar" :class="`bar-tone-${index % 5}`" :style="{ height: `${Math.max(2, (item.total / maxClassSize) * 100)}%` }" :title="`${item.code}: ${item.total}`" /></div>
              <span class="chart-x-label">{{ item.code }}</span>
            </div></div>
          </div>
          <p v-else class="dashboard-empty">Aucune classe active.</p>
        </article>
      </section>

      <section class="department-chart-grid dashboard-lower-grid" aria-label="Performance et activités récentes">
        <article class="sky-panel dashboard-chart-panel">
          <h2>Progression des notes (performance)</h2>
          <div class="dashboard-chart-legend"><span class="chart-legend-key pink-key" /> Notes reçues</div>
          <div v-if="gradeChartItems.length" class="grade-column-chart" role="list" aria-label="Notes reçues et attendues par évaluation">
            <div v-for="item in gradeChartItems.slice(0, 6)" :key="item.evaluation_id" class="grade-column-group" role="listitem">
              <div class="grade-column-bars"><span class="grade-column-bar grade-expected" :style="{ height: `${Math.max(2, (item.attendus / maxGradeChartValue) * 100)}%` }" :title="`${item.attendus} attendues`" /><span class="grade-column-bar grade-received" :style="{ height: `${Math.max(2, (item.recus / maxGradeChartValue) * 100)}%` }" :title="`${item.recus} reçues`" /></div>
              <span class="chart-x-label">{{ item.code_ec }}</span>
            </div>
          </div>
          <p v-else class="dashboard-empty">Aucune évaluation enregistrée.</p>
        </article>
        <article class="sky-panel dashboard-chart-panel latest-activities-panel">
          <h2>Dernières activités</h2><p class="latest-activities-empty">Aucune activité récente</p>
        </article>
      </section>

      <section class="department-demographics sky-panel" aria-labelledby="department-demographics-title">
        <h2 id="department-demographics-title">Démographie du département</h2>
        <div class="department-demographics-grid">
          <article class="demographic-card">
            <h3>Étudiants par filière</h3>
            <div class="donut-legend"><span v-for="(item, index) in dashboardFields" :key="item.id"><i :style="{ backgroundColor: donutPalette[index % donutPalette.length] }" />{{ item.label }} · {{ item.total }}</span></div>
            <div v-if="dashboardFields.length > 1" class="donut-chart" :style="{ background: distributionDonut(dashboardFields) }" role="img" aria-label="Répartition des étudiants par filière"><span>{{ pilotageHeadcounts?.totalActifs ?? 0 }}</span></div>
            <p v-else class="demographic-single-value">{{ pilotageHeadcounts?.totalActifs ?? 0 }} <span>étudiant(s)</span></p>
          </article>
          <article class="demographic-card">
            <h3>Étudiants par classe</h3>
            <div class="donut-legend"><span v-for="(item, index) in dashboardClasses" :key="item.id"><i :style="{ backgroundColor: donutPalette[index % donutPalette.length] }" />{{ item.code }} · {{ item.total }}</span></div>
            <div v-if="dashboardClasses.length > 1" class="donut-chart" :style="{ background: distributionDonut(dashboardClasses) }" role="img" aria-label="Répartition par classe"><span>{{ pilotageHeadcounts?.totalActifs ?? 0 }}</span></div>
            <p v-else class="demographic-single-value">{{ pilotageHeadcounts?.totalActifs ?? 0 }} <span>étudiant(s)</span></p>
          </article>
          <article class="demographic-card">
            <h3>Étudiants par groupe</h3>
            <div class="donut-legend"><span v-for="(item, index) in dashboardGroups" :key="item.code"><i :style="{ backgroundColor: donutPalette[index % donutPalette.length] }" />{{ item.label }} · {{ item.total }}</span><span v-if="!dashboardGroups.length">Aucun groupe renseigné</span></div>
            <div v-if="dashboardGroups.length > 1" class="donut-chart" :style="{ background: distributionDonut(dashboardGroups) }" role="img" aria-label="Répartition par groupe"><span>{{ dashboardGroups.reduce((total, item) => total + item.total, 0) }}</span></div>
            <p v-else class="demographic-single-value">{{ dashboardGroups.reduce((total, item) => total + item.total, 0) }} <span>étudiant(s)</span></p>
          </article>
        </div>
      </section>

      <div class="row g-3 mb-3">
        <div class="col-lg-8">
          <div id="programmes" class="sky-panel">
            <div class="d-flex justify-content-between align-items-start flex-wrap gap-2 mb-3">
              <div>
                <div class="table-title mb-1">Programmes du département</div>
                <p class="small text-muted mb-0">Versions et niveaux rattachés à vos filières.</p>
              </div>
              <div class="d-flex gap-2">
                <span class="badge text-bg-secondary align-self-center">{{ programmes.length }} programme(s)</span>
                <button class="btn btn-primary btn-sm action-button" type="button" @click="openProgrammeForm()">
                  <i class="fas fa-plus" /> Nouveau programme
                </button>
              </div>
            </div>

            <div class="input-group mb-3" style="max-width: 320px">
              <span class="input-group-text"><i class="fas fa-search" /></span>
              <input
                v-model="search"
                type="search"
                class="form-control programme-search"
                placeholder="Filtrer par code, filière ou classe"
                aria-label="Rechercher un programme"
              />
            </div>

            <div class="table-responsive">
              <table class="sky-table table table-sm mb-0">
                <thead>
                  <tr>
                    <th>Programme</th>
                    <th>Filière</th>
                    <th>Classe</th>
                    <th>Version</th>
                    <th>Unités</th>
                    <th>État</th>
                    <th>Action</th>
                  </tr>
                </thead>
                <tbody>
                  <tr v-for="programme in visibleProgrammes" :key="programme.id">
                    <td><strong>{{ programme.code }}</strong></td>
                    <td>{{ programme.filiere }}</td>
                    <td>{{ programme.classe }}</td>
                    <td>{{ programme.version }}</td>
                    <td>{{ programme.course_units }}</td>
                    <td>
                      <StatusBadge :status="programme.status" />
                    </td>
                    <td>
                      <button
                        v-if="programme.status !== 'ACTIF'"
                        class="btn btn-sm btn-outline-secondary"
                        type="button"
                        :aria-label="`Modifier ${programme.code}`"
                        @click="openProgrammeForm(programme)"
                      >
                        <i class="fas fa-pen" aria-hidden="true" />
                      </button>
                      <span v-else class="small text-muted">Version protégée</span>
                    </td>
                  </tr>
                  <tr v-if="!visibleProgrammes.length">
                    <td colspan="7" class="text-center text-muted py-4">Aucun programme trouvé</td>
                  </tr>
                </tbody>
              </table>
            </div>
            <div class="d-flex justify-content-between small text-muted mt-2">
              <span>{{ visibleProgrammes.length }} résultat(s)</span>
              <span v-if="lastUpdated">
                Mis à jour à {{ lastUpdated.toLocaleTimeString('fr-FR', { hour: '2-digit', minute: '2-digit' }) }}
              </span>
            </div>
          </div>
        </div>

        <div class="col-lg-4">
          <div class="sky-panel">
            <h5><i class="fas fa-building me-2 text-primary" />Votre périmètre</h5>
            <p class="mb-1"><strong>{{ overview.department.label }}</strong></p>
            <p class="small text-muted">Code département <strong>{{ overview.department.code }}</strong></p>
            <hr />
            <p class="small mb-0">
              <i class="fas fa-shield-alt me-1 text-success" />
              Accès limité aux responsabilités départementales actives.
            </p>
          </div>
        </div>
      </div>

      <div v-if="pilotageHeadcounts || pilotageStudents || pilotageProgression" class="row g-3 mb-3">
        <div class="col-12">
          <div class="sky-panel">
            <div class="d-flex justify-content-between align-items-center flex-wrap gap-2 mb-3">
              <div>
                <div class="table-title mb-1">Pilotage des effectifs et étudiants</div>
                <p class="small text-muted mb-0">
                  Effectifs actifs : <strong>{{ pilotageHeadcounts?.totalActifs ?? 0 }}</strong> ·
                  Dossiers en attente (brouillon) : <strong>{{ pilotageHeadcounts?.dossiersIncomplets ?? 0 }}</strong>
                </p>
              </div>
              <div class="d-flex flex-wrap gap-2">
                <select v-model="studentFilters.filiereId" class="form-select form-select-sm" style="width: auto" aria-label="Filtrer par filière" @change="studentFilters.page = 0; loadPilotage()">
                  <option value="">Toutes filières</option>
                  <option v-for="f in references?.filieres ?? []" :key="f.id" :value="f.id">{{ f.label }}</option>
                </select>
                <select v-model="studentFilters.classeId" class="form-select form-select-sm" style="width: auto" aria-label="Filtrer par classe" @change="studentFilters.page = 0; loadPilotage()">
                  <option value="">Toutes classes</option>
                  <option v-for="c in references?.classes ?? []" :key="c.id" :value="c.id">{{ c.code }} · {{ c.label }}</option>
                </select>
                <select v-model="studentFilters.statut" class="form-select form-select-sm" style="width: auto" aria-label="Filtrer par statut" @change="studentFilters.page = 0; loadPilotage()">
                  <option value="">Tous statuts</option>
                  <option value="VALIDEE">Validée</option>
                  <option value="BROUILLON">Brouillon</option>
                  <option value="TRANSFEREE">Transférée</option>
                </select>
                <input
                  v-model="studentFilters.q"
                  type="search"
                  class="form-control form-control-sm"
                  style="width: 190px"
                  placeholder="Matricule ou nom…"
                  aria-label="Rechercher un étudiant"
                  @input="studentFilters.page = 0; loadPilotage()"
                />
              </div>
            </div>

            <div v-if="pilotageHeadcounts?.parClasse.length" class="d-flex flex-wrap gap-2 mb-3">
              <button
                v-for="cl in pilotageHeadcounts.parClasse"
                :key="cl.id"
                type="button"
                class="btn btn-sm btn-outline-secondary"
                @click="studentFilters.classeId = cl.id; studentFilters.page = 0; loadPilotage()"
              >
                {{ cl.code }} : <strong>{{ cl.total }}</strong>
              </button>
            </div>

            <div v-if="pilotageStudents?.items.length" class="table-responsive">
              <table class="sky-table table table-sm align-middle mb-2">
                <thead><tr><th>Matricule</th><th>Étudiant</th><th>Année</th><th>Filière</th><th>Classe</th><th>Groupe</th><th>Statut</th></tr></thead>
                <tbody>
                  <tr v-for="st in pilotageStudents.items" :key="st.inscription_id">
                    <td class="eni-ref-code">{{ st.matricule }}</td>
                    <td>{{ st.nom }} {{ st.prenoms }}</td>
                    <td>{{ st.annee }}</td>
                    <td>{{ st.filiere }}<span v-if="st.parcours"> · {{ st.parcours }}</span></td>
                    <td>{{ st.classe_code }}</td>
                    <td>{{ st.groupe_code ?? '—' }}</td>
                    <td><StatusBadge :status="st.statut_inscription" /></td>
                  </tr>
                </tbody>
              </table>
              <div class="d-flex justify-content-between align-items-center small text-muted">
                <span>{{ pilotageStudents.total }} inscription(s)</span>
                <div class="d-flex gap-1">
                  <button class="btn btn-sm btn-outline-secondary" type="button" :disabled="studentFilters.page === 0" @click="studentFilters.page--; loadPilotage()">Précédent</button>
                  <button class="btn btn-sm btn-outline-secondary" type="button" :disabled="(studentFilters.page + 1) * 10 >= pilotageStudents.total" @click="studentFilters.page++; loadPilotage()">Suivant</button>
                </div>
              </div>
            </div>
            <p v-else class="text-muted small mb-0">Aucune inscription ne correspond aux filtres sélectionnés.</p>
          </div>
        </div>

        <div v-if="pilotageProgression" class="col-12">
          <div class="sky-panel">
            <div class="table-title mb-2">Progression de saisie des notes</div>
            <div v-if="pilotageProgression.items.length" class="table-responsive">
              <table class="sky-table table table-sm align-middle mb-0">
                <thead><tr><th>EC</th><th>Évaluation</th><th>Enseignant</th><th>Reçues / Attendues</th><th>Abs. justifiées</th><th>Soumission</th></tr></thead>
                <tbody>
                  <tr v-for="ev in pilotageProgression.items" :key="ev.evaluation_id">
                    <td>{{ ev.code_ec }} · {{ ev.programme_code }}</td>
                    <td>{{ ev.evaluation_libelle }}</td>
                    <td>{{ ev.enseignant }}</td>
                    <td>
                      <div class="d-flex align-items-center gap-2">
                        <span>{{ ev.recus }} / {{ ev.attendus }}</span>
                        <div class="eni-progress-track" style="min-width: 72px; max-width: 110px">
                          <div
                            class="eni-progress-fill"
                            :style="{ width: `${ev.attendus ? Math.min(100, Math.round((ev.recus / ev.attendus) * 100)) : 0}%` }"
                          />
                        </div>
                      </div>
                    </td>
                    <td>{{ ev.absences_justifiees }}</td>
                    <td><StatusBadge :status="ev.statut_soumission" /></td>
                  </tr>
                </tbody>
              </table>
            </div>
            <p v-else class="text-muted small mb-0">Aucune évaluation enregistrée pour ce département.</p>
          </div>
        </div>
      </div>
      </div>

      </template>

      <section v-else-if="activeSidebarItem === 'assignments'" id="affectations" class="sky-panel mb-3">
        <div class="d-flex justify-content-between align-items-start flex-wrap gap-2 mb-3">
          <div>
            <div class="table-title mb-1">Affectations des enseignants</div>
            <p class="small text-muted mb-0">Attribuer un élément de cours aux enseignants du département.</p>
          </div>
          <button
            class="btn btn-primary btn-sm"
            type="button"
            :disabled="!references?.teachers.length || !references?.courseUnits.length"
            @click="openAssignmentDialog"
          >
            <i class="fas fa-plus" /> Affecter à un cours
          </button>
        </div>
        <div class="table-responsive">
          <table class="sky-table table table-sm mb-0">
            <thead>
              <tr>
                <th>Enseignant</th>
                <th>Élément de cours</th>
                <th>Rôle</th>
                <th>Début</th>
                <th>Fin</th>
                <th>État</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="assignment in assignments" :key="assignment.id">
                <td>
                  <strong>{{ assignment.prenoms }} {{ assignment.nom }}</strong>
                  <div class="small text-muted">{{ assignment.teacher_code }}</div>
                </td>
                <td>
                  <strong>{{ assignment.course_code }}</strong>
                  <div class="small text-muted">{{ assignment.course_label }}</div>
                </td>
                <td>{{ formatDutyLabel(assignment.duty) }}</td>
                <td>{{ formatDateFr(assignment.valid_from) }}</td>
                <td>{{ assignment.valid_until ? formatDateFr(assignment.valid_until) : 'Sans échéance' }}</td>
                <td>
                  <StatusBadge :status="assignment.status" />
                </td>
              </tr>
              <tr v-if="!assignments.length">
                <td colspan="6" class="text-center text-muted py-4">Aucune affectation enregistrée</td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>

      <footer v-if="activeSidebarItem === 'dashboard' || activeSidebarItem === 'assignments'" class="text-center text-muted small mt-4">
        © {{ new Date().getFullYear() }} ENI-ABT · Système d’Information Académique
      </footer>
    </template>

    <!-- Dialogues -->
    <div v-if="programmeDialogOpen" class="dialog-backdrop" @click.self="programmeDialogOpen = false">
      <section class="edit-dialog" role="dialog" aria-modal="true" aria-labelledby="programme-dialog-title">
        <div class="d-flex justify-content-between align-items-start mb-3">
          <div>
            <p class="small text-muted mb-1">STRUCTURE PÉDAGOGIQUE</p>
            <h2 id="programme-dialog-title" class="h5 mb-0">
              {{ editingProgrammeId ? 'Modifier le brouillon' : 'Créer un programme' }}
            </h2>
          </div>
          <button class="btn btn-sm btn-light" type="button" aria-label="Fermer" @click="programmeDialogOpen = false">
            <i class="fas fa-times" aria-hidden="true" />
          </button>
        </div>
        <p v-if="assignmentError" class="alert alert-danger py-2 small" role="alert">{{ assignmentError }}</p>
        <form class="dialog-form" @submit.prevent="saveProgramme">
          <label>Code du programme
            <input v-model="programmeForm.code" class="form-control" maxlength="40" required placeholder="Ex. LIC-INF-L2" />
          </label>
          <label>Version
            <input v-model="programmeForm.version" class="form-control" maxlength="20" required placeholder="Ex. 2026.1" />
          </label>
          <label>Filière
            <select v-model="programmeForm.filiereId" class="form-select" required>
              <option value="" disabled>Choisir une filière</option>
              <option v-for="filiere in references?.filieres ?? []" :key="filiere.id" :value="filiere.id">
                {{ filiere.code }} · {{ filiere.label }}
              </option>
            </select>
          </label>
          <label>Classe
            <select v-model="programmeForm.classeId" class="form-select" required>
              <option value="" disabled>Choisir une classe</option>
              <option v-for="classe in references?.classes ?? []" :key="classe.id" :value="classe.id">
                {{ classe.code }} · {{ classe.label }}
              </option>
            </select>
          </label>
          <label>Date d’effet
            <input v-model="programmeForm.effectiveFrom" class="form-control" type="date" required />
          </label>
          <label>Fin d’effet (facultatif)
            <input v-model="programmeForm.effectiveUntil" class="form-control" type="date" />
          </label>
          <label class="full-field">Statut
            <select v-model="programmeForm.status" class="form-select">
              <option value="BROUILLON">Brouillon</option>
              <option value="INACTIF">Inactif</option>
              <option v-if="references?.canActivatePrograms" value="ACTIF">Actif (validation administrateur requise)</option>
            </select>
          </label>
          <p class="form-hint">Un programme actif est immuable ; toute évolution doit créer une nouvelle version.</p>
          <footer class="dialog-actions">
            <button class="btn btn-outline-secondary" type="button" @click="programmeDialogOpen = false">Annuler</button>
            <button class="btn btn-primary action-button" type="submit" :disabled="saving">
              {{ saving ? 'Enregistrement…' : editingProgrammeId ? 'Enregistrer les changements' : 'Créer le brouillon' }}
            </button>
          </footer>
        </form>
      </section>
    </div>

    <div v-if="assignmentDialogOpen" class="dialog-backdrop" @click.self="assignmentDialogOpen = false">
      <section class="edit-dialog" role="dialog" aria-modal="true" aria-labelledby="assignment-dialog-title">
        <div class="d-flex justify-content-between align-items-start mb-3">
          <div>
            <p class="small text-muted mb-1">ÉQUIPE PÉDAGOGIQUE</p>
            <h2 id="assignment-dialog-title" class="h5 mb-0">Nouvelle affectation</h2>
          </div>
          <button class="btn btn-sm btn-light" type="button" aria-label="Fermer" @click="assignmentDialogOpen = false">
            <i class="fas fa-times" aria-hidden="true" />
          </button>
        </div>
        <p v-if="assignmentError" class="alert alert-danger py-2 small" role="alert">{{ assignmentError }}</p>
        <form class="dialog-form" @submit.prevent="saveAssignment">
          <label>Enseignant
            <select v-model="assignmentForm.teacherId" class="form-select" required>
              <option value="" disabled>Choisir un enseignant</option>
              <option v-for="teacher in references?.teachers ?? []" :key="teacher.id" :value="teacher.id">
                {{ teacher.code }} · {{ teacher.prenoms }} {{ teacher.nom }}
              </option>
            </select>
          </label>
          <label>Élément de cours
            <select v-model="assignmentForm.courseUnitId" class="form-select" required>
              <option value="" disabled>Choisir un élément</option>
              <option v-for="unit in references?.courseUnits ?? []" :key="unit.id" :value="unit.id">
                {{ unit.code }} · {{ unit.label }}
              </option>
            </select>
          </label>
          <label>Rôle pédagogique
            <select v-model="assignmentForm.duty" class="form-select">
              <option value="COORDINATOR">Coordinateur</option>
              <option value="LECTURER">Enseignant</option>
              <option value="ASSISTANT">Assistant</option>
              <option value="OTHER">Autre</option>
            </select>
          </label>
          <label>Date de début
            <input v-model="assignmentForm.validFrom" class="form-control" type="date" required />
          </label>
          <label class="full-field">Date de fin (facultatif)
            <input v-model="assignmentForm.validUntil" class="form-control" type="date" />
          </label>
          <footer class="dialog-actions">
            <button class="btn btn-outline-secondary" type="button" @click="assignmentDialogOpen = false">Annuler</button>
            <button
              class="btn btn-primary"
              type="submit"
              :disabled="saving || !references?.teachers.length || !references?.courseUnits.length"
            >
              {{ saving ? 'Enregistrement…' : 'Créer l’affectation' }}
            </button>
          </footer>
        </form>
      </section>
    </div>
  </SkyLearnLayout>
</template>
