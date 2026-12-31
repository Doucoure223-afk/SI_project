<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { askConfirmation, watchFeedbackToast } from '../utils/feedback'
import eniLogo from '../assets/eni-abt-logo.png'
import SkyLearnLayout from '../components/SkyLearnLayout.vue'
import PageHeader from '../components/ui/PageHeader.vue'
import StateNotice from '../components/ui/StateNotice.vue'
import PortalSwitcher from '../components/ui/PortalSwitcher.vue'
import PortalMismatchBanner from '../components/ui/PortalMismatchBanner.vue'
import StatusBadge from '../components/ui/StatusBadge.vue'
import NotificationCenterPanel from '../components/NotificationCenterPanel.vue'
import { formatDateFr, formatDutyLabel, formatTimeShort } from '../utils/formatters'
import { resolvePortalMismatch, type PortalMismatchInfo } from '../utils/portalAuth'
import {
  clearApiCredentials,
  restorePortalCredentials,
  setPortalCredentials,
  teacherPortalApi,
  type TeacherCourse,
  type TeacherEvaluation,
  type TeacherGradeRow,
  type TeacherProfile,
  type TeacherScheduleItem,
} from '../services/api'

type GradeDraft = {
  score: number | null
  absenceStatus: 'AUCUNE' | 'JUSTIFIEE' | 'NON_JUSTIFIEE'
  reason: string
  replacementForEvaluationId: string
}

const login = ref('')
const password = ref('')
const authenticated = ref(false)
const restoringSession = ref(Boolean(restorePortalCredentials()))
const loading = ref(false)
const saving = ref(false)
const error = ref('')
const portalMismatch = ref<PortalMismatchInfo | null>(null)
const notice = ref('')
watchFeedbackToast(error, 'error')
watchFeedbackToast(notice, 'success')
const profile = ref<TeacherProfile | null>(null)
const courses = ref<TeacherCourse[]>([])
const evaluations = ref<TeacherEvaluation[]>([])
const schedule = ref<TeacherScheduleItem[]>([])
const submissions = ref<Record<string, unknown>[]>([])
const authorizations = ref<Awaited<ReturnType<typeof teacherPortalApi.authorizations>>>([])
const selectedRosterCourse = ref<TeacherCourse | null>(null)
const rosterRows = ref<Awaited<ReturnType<typeof teacherPortalApi.courseRoster>>>([])
const importFile = ref<File | null>(null)
const importPreview = ref<Awaited<ReturnType<typeof teacherPortalApi.previewImport>> | null>(null)
const selectedEvaluationId = ref('')
const gradeEntryMode = ref<'single' | 'matrix'>('single')
const selectedCourseGroupKey = ref('')
const matrixLoading = ref(false)
const matrixEvaluations = ref<TeacherEvaluation[]>([])
const matrixStudents = ref<{ inscription_ec_id: string; matricule: string; nom: string; prenoms: string }[]>([])
const matrixDrafts = reactive<Record<string, Record<string, number | null>>>({})
const gradeRows = ref<TeacherGradeRow[]>([])
const gradeSearch = ref('')
const teacherSearch = ref('')
const gradesDirty = ref(false)
const gradeDrafts = reactive<Record<string, GradeDraft>>({})
const TEACHER_VIEWS = ['cours', 'planning', 'notes', 'submissions', 'notifications'] as const
type TeacherSection = (typeof TEACHER_VIEWS)[number]
function readTeacherTabFromUrl(): TeacherSection {
  if (typeof window === 'undefined') return 'cours'
  const tab = new URLSearchParams(window.location.search).get('tab')
  return TEACHER_VIEWS.includes(tab as TeacherSection) ? (tab as TeacherSection) : 'cours'
}
const view = ref<TeacherSection>(readTeacherTabFromUrl())
const teacherSearchPlaceholder = computed(() => ({
  cours: 'Rechercher un cours ou une classe…',
  planning: 'Rechercher une séance, un cours ou une salle…',
  notes: 'Rechercher un cours, une évaluation ou un étudiant…',
  submissions: 'Rechercher une soumission…',
  notifications: 'Rechercher une notification…',
})[view.value])
const teacherViewTitle = computed(() => ({
  cours: 'Mes cours',
  planning: 'Emploi du temps',
  notes: 'Saisie des notes',
  submissions: 'Historique des soumissions',
  notifications: 'Notifications',
})[view.value])
const notesMenuOpen = ref(view.value === 'notes' || view.value === 'submissions')
const notifications = ref<Awaited<ReturnType<typeof teacherPortalApi.notifications>>>([])
const teacherSummary = computed(() => [
  { label: 'Cours actifs', value: courses.value.length, icon: 'fas fa-book-open', tone: 'teal' },
  { label: 'Évaluations', value: evaluations.value.length, icon: 'fas fa-clipboard-list', tone: 'gold' },
  { label: 'Évaluations ouvertes', value: evaluations.value.filter((evaluation) => evaluation.open_campaigns).length, icon: 'fas fa-pen', tone: 'pink' },
  { label: 'Soumissions', value: submissions.value.length, icon: 'fas fa-paper-plane', tone: 'purple' },
])
const teacherSearchTerm = computed(() => teacherSearch.value.trim().toLocaleLowerCase('fr'))
const selectedEvaluationStudentMatchesSearch = computed(() => {
  if (!teacherSearchTerm.value || !selectedEvaluationId.value) return false
  return gradeRows.value.some((row) =>
    teacherSearchTerm.value.split(/\s+/).every((term) =>
      `${row.matricule} ${row.nom} ${row.prenoms}`.toLocaleLowerCase('fr').includes(term),
    ),
  )
})
const visibleCourses = computed(() => {
  if (!teacherSearchTerm.value) return courses.value
  return courses.value.filter((course) =>
    [course.course_code, course.course_label, course.class_code, course.class_label, course.department_label, course.program_code]
      .join(' ').toLocaleLowerCase('fr').includes(teacherSearchTerm.value),
  )
})
const visibleEvaluations = computed(() => {
  if (!teacherSearchTerm.value) return evaluations.value
  return evaluations.value.filter((evaluation) => {
    const matchesEvaluation = [evaluation.course_code, evaluation.course_label, evaluation.class_code, evaluation.class_label, evaluation.libelle, evaluation.type_label, evaluation.session]
      .join(' ').toLocaleLowerCase('fr').includes(teacherSearchTerm.value)
    return matchesEvaluation || (evaluation.id === selectedEvaluationId.value && selectedEvaluationStudentMatchesSearch.value)
  })
})
const visibleSchedule = computed(() => {
  if (!teacherSearchTerm.value) return schedule.value
  return schedule.value.filter((session) =>
    [session.course_code, session.course, session.promotion, session.promotion_label, session.room_code, session.room]
      .join(' ').toLocaleLowerCase('fr').includes(teacherSearchTerm.value),
  )
})
const visibleSubmissions = computed(() => {
  if (!teacherSearchTerm.value) return submissions.value
  return submissions.value.filter((submission) =>
    [submission.course_code, submission.evaluation, submission.statut, submission.commentaire_decision]
      .join(' ').toLocaleLowerCase('fr').includes(teacherSearchTerm.value),
  )
})
watch(view, (nextView) => {
  if (nextView === 'notes' || nextView === 'submissions') {
    notesMenuOpen.value = true
  }
  if (typeof window !== 'undefined') {
    const url = new URL(window.location.href)
    url.searchParams.set('tab', nextView)
    window.history.replaceState(null, '', url.toString())
  }
  error.value = ''
  notice.value = ''
})

const courseEvaluationGroups = computed(() => {
  const groups = new Map<string, { key: string; label: string; evaluations: TeacherEvaluation[] }>()
  for (const ev of evaluations.value) {
    if (ev.session === 'EXCEPTIONNELLE') continue
    const key = `${ev.course_code}|${ev.class_code}|${ev.session}`
    const existing = groups.get(key)
    if (existing) {
      existing.evaluations.push(ev)
    } else {
      groups.set(key, {
        key,
        label: `${ev.course_code} · ${ev.class_code} (${ev.session})`,
        evaluations: [ev],
      })
    }
  }
  return [...groups.values()]
})
const filteredMatrixStudents = computed(() => {
  if (!teacherSearchTerm.value) return matrixStudents.value
  return matrixStudents.value.filter((student) =>
    `${student.matricule} ${student.nom} ${student.prenoms}`.toLocaleLowerCase('fr').includes(teacherSearchTerm.value),
  )
})
const visibleCourseEvaluationGroups = computed(() => {
  if (!teacherSearchTerm.value) return courseEvaluationGroups.value
  return courseEvaluationGroups.value.filter((group) =>
    `${group.label} ${group.evaluations.map((evaluation) => `${evaluation.course_label} ${evaluation.class_label} ${evaluation.libelle} ${evaluation.type_label}`).join(' ')}`
      .toLocaleLowerCase('fr').includes(teacherSearchTerm.value)
      || (group.key === selectedCourseGroupKey.value && filteredMatrixStudents.value.length > 0),
  )
})
const selectedCourseGroupIsVisible = computed(() =>
  visibleCourseEvaluationGroups.value.some((group) => group.key === selectedCourseGroupKey.value),
)

async function selectCourseGroup(groupKey: string) {
  selectedCourseGroupKey.value = groupKey
  matrixEvaluations.value = []
  matrixStudents.value = []
  for (const k of Object.keys(matrixDrafts)) delete matrixDrafts[k]
  const group = courseEvaluationGroups.value.find((g) => g.key === groupKey)
  if (!group) return
  const order: Record<string, number> = { TRAVAUX_PRATIQUES: 1, DEVOIR: 2, EXAMEN: 3 }
  const sorted = [...group.evaluations].sort((a, b) => (order[a.categorie] ?? 9) - (order[b.categorie] ?? 9))
  matrixEvaluations.value = sorted
  matrixLoading.value = true
  error.value = ''
  try {
    const allRows = await Promise.all(sorted.map((ev) => teacherPortalApi.grades(ev.id)))
    const studentMap = new Map<string, { inscription_ec_id: string; matricule: string; nom: string; prenoms: string }>()
    sorted.forEach((ev, idx) => {
      const evMap: Record<string, number | null> = {}
      for (const r of allRows[idx] ?? []) {
        studentMap.set(r.inscription_ec_id, {
          inscription_ec_id: r.inscription_ec_id,
          matricule: r.matricule,
          nom: r.nom,
          prenoms: r.prenoms,
        })
        evMap[r.inscription_ec_id] = r.score ?? null
      }
      matrixDrafts[ev.id] = evMap
    })
    matrixStudents.value = [...studentMap.values()]
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : 'Chargement de la grille impossible.'
  } finally {
    matrixLoading.value = false
  }
}

async function saveAndSubmitMatrix(submitAll: boolean) {
  if (!matrixEvaluations.value.length || !matrixStudents.value.length) return
  for (const ev of matrixEvaluations.value) {
    for (const st of matrixStudents.value) {
      const val = matrixDrafts[ev.id]?.[st.inscription_ec_id]
      if (val !== null && val !== undefined && String(val) !== '') {
        if (!Number.isFinite(val) || val < 0 || val > 20) {
          error.value = `Note invalide pour ${st.matricule} (${ev.type_label}) : doit être entre 0 et 20.`
          return
        }
      }
    }
  }
  saving.value = true
  error.value = ''
  notice.value = ''
  try {
    let savedCount = 0
    for (const ev of matrixEvaluations.value) {
      const payload = matrixStudents.value
        .map((st) => ({
          inscriptionEcId: st.inscription_ec_id,
          score: matrixDrafts[ev.id]?.[st.inscription_ec_id] ?? null,
          absenceStatus: 'AUCUNE' as const,
          reason: '',
        }))
        .filter((g) => g.score !== null && String(g.score) !== '')
      if (!payload.length) continue
      await teacherPortalApi.saveGrades(ev.id, payload)
      if (submitAll) {
        await teacherPortalApi.submitGrades(ev.id)
      }
      savedCount++
    }
    if (savedCount === 0) {
      error.value = 'Saisissez au moins une note dans la grille.'
      return
    }
    notice.value = submitAll
      ? `${savedCount} composante(s) enregistrée(s) et soumise(s) au chef de département.`
      : `${savedCount} composante(s) enregistrée(s) en brouillon.`
    submissions.value = await teacherPortalApi.submissions()
    await selectCourseGroup(selectedCourseGroupKey.value)
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : 'Enregistrement de la grille impossible.'
  } finally {
    saving.value = false
  }
}

const filteredGradeRows = computed(() => {
  const needle = [gradeSearch.value, teacherSearchTerm.value].filter(Boolean).join(' ').toLocaleLowerCase('fr')
  if (!needle) return gradeRows.value
  return gradeRows.value.filter((row) =>
    needle.split(/\s+/).every((term) => `${row.matricule} ${row.nom} ${row.prenoms}`.toLocaleLowerCase('fr').includes(term)),
  )
})

const selectedEvaluation = computed(() =>
  evaluations.value.find((evaluation) => evaluation.id === selectedEvaluationId.value) ?? null,
)
const selectedEvaluationIsVisible = computed(() =>
  visibleEvaluations.value.some((evaluation) => evaluation.id === selectedEvaluationId.value),
)
const activeAuthorization = computed(() =>
  authorizations.value.find((a) => a.active && a.evaluation_id === selectedEvaluation.value?.id) ?? null,
)
const replacementOptions = computed(() => evaluations.value.filter((evaluation) =>
  evaluation.id !== selectedEvaluationId.value
  && evaluation.session !== 'EXCEPTIONNELLE'
  && evaluation.course_code === selectedEvaluation.value?.course_code
  && evaluation.categorie === selectedEvaluation.value?.categorie,
))

async function loadWorkspace() {
  loading.value = true
  error.value = ''
  try {
    const [nextProfile, nextCourses, nextEvaluations, nextSchedule, nextSubmissions, nextAuthorizations, nextNotifications] = await Promise.all([
      teacherPortalApi.profile(),
      teacherPortalApi.courses(),
      teacherPortalApi.evaluations(),
      teacherPortalApi.schedule(),
      teacherPortalApi.submissions(),
      typeof teacherPortalApi.authorizations === 'function' ? teacherPortalApi.authorizations().catch(() => []) : Promise.resolve([]),
      typeof teacherPortalApi.notifications === 'function' ? teacherPortalApi.notifications().catch(() => []) : Promise.resolve([]),
    ])
    profile.value = nextProfile
    courses.value = nextCourses
    evaluations.value = nextEvaluations
    schedule.value = nextSchedule
    submissions.value = nextSubmissions
    authorizations.value = nextAuthorizations
    notifications.value = Array.isArray(nextNotifications) ? nextNotifications : []
    authenticated.value = true
  } catch (reason) {
    authenticated.value = false
    profile.value = null
    const reasonMessage = reason instanceof Error ? reason.message : 'Accès enseignant indisponible.'
    const mismatch = await resolvePortalMismatch('teacher', reasonMessage)
    if (mismatch) {
      portalMismatch.value = mismatch
    } else {
      error.value = reasonMessage
      clearApiCredentials()
    }
  } finally {
    loading.value = false
  }
}

async function connect() {
  if (loading.value) return
  portalMismatch.value = null
  setPortalCredentials(login.value.trim(), password.value)
  await loadWorkspace()
}

onMounted(async () => {
  const restoredLogin = restorePortalCredentials()
  if (!restoredLogin) {
    restoringSession.value = false
    return
  }
  login.value = restoredLogin
  try {
    await loadWorkspace()
  } finally {
    restoringSession.value = false
  }
})

async function openCourseRoster(course: TeacherCourse) {
  selectedRosterCourse.value = course
  rosterRows.value = []
  error.value = ''
  try {
    rosterRows.value = await teacherPortalApi.courseRoster(course.course_unit_id)
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : 'Chargement de la liste des inscrits impossible.'
  }
}

async function handleImportFileSelect(event: Event) {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0] ?? null
  importFile.value = file
  importPreview.value = null
  if (!file || !selectedEvaluationId.value) return
  error.value = ''
  try {
    importPreview.value = await teacherPortalApi.previewImport(selectedEvaluationId.value, file)
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : 'Analyse du fichier impossible.'
  }
}

async function confirmCsvImport() {
  if (!selectedEvaluationId.value || !importFile.value) return
  saving.value = true
  error.value = ''
  notice.value = ''
  try {
    const res = await teacherPortalApi.confirmImport(selectedEvaluationId.value, importFile.value)
    notice.value = `Import brouillon effectué (${res.saved} note(s)). Vérifiez puis soumettez au chef de département.`
    gradesDirty.value = false
    importFile.value = null
    importPreview.value = null
    await selectEvaluation(selectedEvaluationId.value)
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : 'Import impossible.'
  } finally {
    saving.value = false
  }
}

async function selectEvaluation(evaluationId: string) {
  if (gradesDirty.value && evaluationId !== selectedEvaluationId.value) {
    const confirmed = await askConfirmation({
      title: 'Modifications non enregistrées',
      message: 'Des notes saisies n’ont pas encore été enregistrées en brouillon. Changer d’évaluation les effacera.',
      confirmLabel: 'Changer d’évaluation',
    })
    if (!confirmed) return
  }
  gradesDirty.value = false
  gradeSearch.value = ''
  importFile.value = null
  importPreview.value = null
  selectedEvaluationId.value = evaluationId
  gradeRows.value = []
  for (const key of Object.keys(gradeDrafts)) delete gradeDrafts[key]
  if (!evaluationId) return
  try {
    gradeRows.value = await teacherPortalApi.grades(evaluationId)
    for (const row of gradeRows.value) {
      gradeDrafts[row.inscription_ec_id] = {
        score: row.score,
        absenceStatus: row.absence_status as GradeDraft['absenceStatus'],
        reason: row.absence_reason ?? '',
        replacementForEvaluationId: '',
      }
    }
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : 'Chargement des notes impossible.'
  }
}

function handleAbsenceChange(row: TeacherGradeRow) {
  const draft = gradeDrafts[row.inscription_ec_id]
  if (!draft) return
  if (draft.absenceStatus === 'NON_JUSTIFIEE') {
    draft.score = 0
    draft.reason ||= 'Absence non justifiée'
  } else if (draft.absenceStatus === 'JUSTIFIEE') {
    draft.score = null
  } else {
    draft.reason = ''
  }
}

function preparedGrades() {
  return gradeRows.value
    .map((row) => ({ row, draft: gradeDrafts[row.inscription_ec_id] }))
    .filter((entry): entry is { row: TeacherGradeRow; draft: GradeDraft } =>
      entry.draft != null && (entry.draft.score != null || entry.draft.absenceStatus !== 'AUCUNE'),
    )
    .map(({ row, draft }) => ({
      inscriptionEcId: row.inscription_ec_id,
      score: draft.score,
      absenceStatus: draft.absenceStatus,
      reason: draft.reason,
      replacementForEvaluationId: draft.replacementForEvaluationId || null,
    }))
}

function gradeDraft(row: TeacherGradeRow): GradeDraft {
  return gradeDrafts[row.inscription_ec_id] ??= {
    score: null,
    absenceStatus: 'AUCUNE',
    reason: '',
    replacementForEvaluationId: '',
  }
}

function scoreErrorForRow(row: TeacherGradeRow): string | null {
  const draft = gradeDraft(row)
  if (draft.absenceStatus !== 'AUCUNE') return null
  if (draft.score === null || String(draft.score) === '') return null
  if (!Number.isFinite(draft.score) || draft.score < 0 || draft.score > 20) {
    return 'La note doit être comprise entre 0 et 20.'
  }
  const rounded = Math.round(draft.score * 100) / 100
  if (Math.abs(draft.score - rounded) > 1e-6) {
    return 'Au plus 2 décimales autorisées.'
  }
  return null
}

function downloadImportErrorsCsv() {
  if (!importPreview.value?.blockingErrors.length) return
  const lines = ['Ligne;Erreur', ...importPreview.value.blockingErrors.map((e) => `${e.line};"${String(e.message).replace(/"/g, '""')}"`)]
  const blob = new Blob([`\uFEFF${lines.join('\n')}`], { type: 'text/csv;charset=utf-8;' })
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = `rapport-erreurs-import-${selectedEvaluationId.value.slice(0, 8)}.csv`
  link.click()
  URL.revokeObjectURL(url)
}

function cancelCsvPreview() {
  importPreview.value = null
  importFile.value = null
}

async function saveGrades() {
  const invalidRows = gradeRows.value
    .map((row) => ({ row, err: scoreErrorForRow(row) }))
    .filter((entry) => entry.err !== null)
  if (invalidRows.length) {
    const first = invalidRows[0]!
    error.value = `Note invalide pour ${first.row.matricule} (${first.row.nom} ${first.row.prenoms}) : ${first.err}`
    return false
  }
  const grades = preparedGrades()
  if (!grades.length) {
    error.value = 'Saisissez au moins une note ou déclarez une absence.'
    return false
  }
  saving.value = true
  error.value = ''
  notice.value = ''
  try {
    const result = await teacherPortalApi.saveGrades(selectedEvaluationId.value, grades)
    notice.value = `${result.saved} note(s) enregistrée(s) en brouillon.`
    gradesDirty.value = false
    await selectEvaluation(selectedEvaluationId.value)
    return true
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : 'Enregistrement des notes impossible.'
    return false
  } finally {
    saving.value = false
  }
}

async function submitGrades() {
  if (!await saveGrades()) return
  const filledCount = gradeRows.value.filter((row) => {
    const draft = gradeDrafts[row.inscription_ec_id]
    return draft && (draft.score !== null || draft.absenceStatus !== 'AUCUNE')
  }).length
  const confirmed = await askConfirmation({
    title: 'Soumettre les notes',
    message: `Confirmer la soumission de ${filledCount} ligne(s) renseignée(s) sur ${gradeRows.value.length} au chef de département ?`,
    confirmLabel: 'Soumettre',
    tone: 'primary',
  })
  if (!confirmed) {
    return
  }
  saving.value = true
  try {
    const result = await teacherPortalApi.submitGrades(selectedEvaluationId.value)
    notice.value = `${result.lines} note(s) soumise(s) au chef de département. Vous pouvez soumettre de nouvelles valeurs tant que l’accès reste ouvert.`
    submissions.value = await teacherPortalApi.submissions()
    await selectEvaluation(selectedEvaluationId.value)
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : 'Soumission impossible.'
  } finally {
    saving.value = false
  }
}

function formatDateTime(value: string) {
  return new Intl.DateTimeFormat('fr-FR', { dateStyle: 'medium', timeStyle: 'short' }).format(new Date(value))
}

function disconnect() {
  clearApiCredentials()
  authenticated.value = false
  portalMismatch.value = null
  login.value = ''
  password.value = ''
  profile.value = null
  courses.value = []
  evaluations.value = []
  schedule.value = []
  submissions.value = []
  selectedEvaluationId.value = ''
  gradeRows.value = []
  for (const key of Object.keys(gradeDrafts)) delete gradeDrafts[key]
  error.value = ''
  notice.value = ''
}

</script>

<template>
  <SkyLearnLayout
    role-label="Enseignant"
    :roles="['ENSEIGNANT']"
    :user-label="profile ? `${profile.prenoms} ${profile.nom}` : 'EN'"
    :user-subtitle="profile ? profile.code : 'Connexion requise'"
    v-model:search-model="teacherSearch"
    :search-placeholder="teacherSearchPlaceholder"
    :show-search="view !== 'notifications'"
    :show-navigation="authenticated"
    logout-to="/enseignant"
    @logout="disconnect"
  >
    <template #navigation="{ closeSidebar }">
      <li :class="{ active: view === 'cours' }">
        <a href="#teacher-courses" @click.prevent="view = 'cours'; closeSidebar()"><i class="fas fa-book-open" aria-hidden="true" />Mes cours</a>
      </li>
      <li :class="{ active: view === 'planning' }">
        <a href="#teacher-schedule" @click.prevent="view = 'planning'; closeSidebar()"><i class="fas fa-calendar-alt" aria-hidden="true" />Emploi du temps</a>
      </li>
      <li>
        <button
          type="button"
          class="sky-nav-group-toggle"
          :class="{ 'is-active': view === 'notes' || view === 'submissions' }"
          :aria-expanded="notesMenuOpen"
          aria-controls="teacher-notes-submenu"
          @click="notesMenuOpen = !notesMenuOpen"
        >
          <span><i class="fas fa-pen-square" aria-hidden="true" />Notes &amp; soumissions</span>
          <i class="fas" :class="notesMenuOpen ? 'fa-chevron-up' : 'fa-chevron-down'" aria-hidden="true" />
        </button>
        <ul v-show="notesMenuOpen" id="teacher-notes-submenu" class="sky-nav-submenu">
          <li :class="{ active: view === 'notes' }">
            <a href="#teacher-grades" @click.prevent="view = 'notes'; closeSidebar()"><i class="fas fa-pen" aria-hidden="true" />Saisie des notes</a>
          </li>
          <li :class="{ active: view === 'submissions' }">
            <a href="#teacher-submissions" @click.prevent="view = 'submissions'; closeSidebar()"><i class="fas fa-history" aria-hidden="true" />Soumissions</a>
          </li>
        </ul>
      </li>
      <li :class="{ active: view === 'notifications' }">
        <a href="#teacher-notifications" @click.prevent="view = 'notifications'; closeSidebar()">
          <i class="fas fa-bell" aria-hidden="true" />
          Notifications
          <span v-if="notifications.some((n) => n.statut !== 'LUE')" class="ms-1">
            ({{ notifications.filter((n) => n.statut !== 'LUE').length }})
          </span>
        </a>
      </li>
      <li><RouterLink to="/"><i class="fas fa-building" aria-hidden="true" />Espace départemental</RouterLink></li>
    </template>
    <nav v-if="authenticated" aria-label="Fil d’Ariane">
      <ol class="breadcrumb">
        <li class="breadcrumb-item"><RouterLink to="/">Accueil</RouterLink></li>
        <li class="breadcrumb-item active" aria-current="page">Espace enseignant</li>
      </ol>
    </nav>

    <section v-if="!authenticated && restoringSession" class="sky-panel my-4 mx-auto" style="max-width: 560px">
      <StateNotice
        kind="loading"
        title="Restauration de votre session…"
        message="Vérification de vos droits d’accès et rechargement de votre espace enseignant."
      />
    </section>

    <section v-else-if="!authenticated" class="sky-login-page">
      <div class="eni-auth-card-wrap">
        <div class="login-brand">
          <img class="login-logo" :src="eniLogo" alt="Logo officiel de l’ENI-ABT" />
        </div>
        <div class="card eni-auth-card">
          <h1 class="form-title">
            <span class="eni-auth-portal-badge">ENI-ABT · Espace enseignant</span>
            <span class="d-block"><i class="fas fa-chalkboard-teacher me-2" aria-hidden="true" />Connexion — Espace enseignant</span>
          </h1>
          <div class="card-body">
            <p class="text-muted small">Connectez-vous avec le compte lié à votre fiche enseignant.</p>
            <PortalMismatchBanner v-if="portalMismatch" :mismatch="portalMismatch" @reset="disconnect" />
            <p v-else-if="error" class="alert alert-danger py-2 small" role="alert">{{ error }}</p>
            <form @submit.prevent="connect">
              <div class="mb-3">
                <label class="form-label" for="teacher-login">Identifiant</label>
                <input id="teacher-login" v-model="login" class="form-control" autocomplete="username" placeholder="Votre identifiant" required />
              </div>
              <div class="mb-3">
                <label class="form-label" for="teacher-password">Mot de passe</label>
                <input id="teacher-password" v-model="password" class="form-control" type="password" autocomplete="current-password" placeholder="Votre mot de passe" required />
              </div>
              <button class="btn btn-primary w-100" type="submit" :disabled="loading">
                {{ loading ? 'Vérification…' : 'Accéder à mon espace' }}
              </button>
            </form>
            <PortalSwitcher />
          </div>
        </div>
      </div>
    </section>

    <template v-else>
      <PageHeader
        :title="teacherViewTitle"
        :subtitle="`${profile?.prenoms ?? ''} ${profile?.nom ?? ''} · ${profile?.code ?? ''}`.trim()"
      >
        <template #actions>
          <button class="btn btn-outline-secondary btn-sm" type="button" :disabled="loading" @click="loadWorkspace">Actualiser</button>
        </template>
      </PageHeader>

      <p v-if="error" class="alert alert-danger py-2" role="alert">{{ error }}</p>
      <p v-if="notice" class="alert alert-success py-2" role="status">{{ notice }}</p>

      <section class="teacher-summary-grid" aria-label="Résumé de l’espace enseignant">
        <article v-for="metric in teacherSummary" :key="metric.label" class="teacher-summary-card">
          <span class="teacher-summary-icon" :class="`is-${metric.tone}`" aria-hidden="true">
            <i :class="metric.icon" />
          </span>
          <div class="teacher-summary-copy">
            <span>{{ metric.label }}</span>
            <strong>{{ metric.value }}</strong>
          </div>
        </article>
      </section>

      <section v-if="view === 'cours'" id="teacher-courses" class="sky-panel">
        <div class="teacher-section-heading">
          <div>
            <h2 class="h5">Affectations actives</h2>
            <p>Les cours et groupes qui vous sont attribués.</p>
          </div>
          <span class="teacher-count-badge">{{ visibleCourses.length }} cours</span>
        </div>
        <div class="table-responsive">
          <table class="sky-table table table-sm">
            <thead><tr><th>Cours</th><th>Classe / programme</th><th>Département</th><th>Rôle</th><th>Effectif</th><th>Liste</th></tr></thead>
            <tbody>
              <tr v-for="course in visibleCourses" :key="course.assignment_id">
                <td>{{ course.course_code }} · {{ course.course_label }}</td>
                <td>{{ course.class_code }} · {{ course.class_label }} / {{ course.program_code }}</td>
                <td>{{ course.department_label }}</td>
                <td>{{ formatDutyLabel(course.duty) }}</td>
                <td>{{ course.enrolled_students }}</td>
                <td>
                  <button class="btn btn-sm btn-outline-primary" type="button" @click="openCourseRoster(course)">Voir inscrits</button>
                </td>
              </tr>
              <tr v-if="!visibleCourses.length"><td colspan="6" class="text-center text-muted">{{ teacherSearch ? 'Aucun cours ne correspond à la recherche.' : 'Aucune affectation active.' }}</td></tr>
            </tbody>
          </table>
        </div>
        <div v-if="selectedRosterCourse" class="mt-3 p-3 border rounded bg-light">
          <div class="d-flex justify-content-between align-items-center mb-2">
            <strong>Liste officielle des inscrits — {{ selectedRosterCourse.course_code }} · {{ selectedRosterCourse.course_label }}</strong>
            <button class="btn btn-sm btn-outline-secondary" type="button" @click="selectedRosterCourse = null">Fermer</button>
          </div>
          <div v-if="rosterRows.length" class="table-responsive">
            <table class="sky-table table table-sm mb-0">
              <thead><tr><th>Matricule</th><th>Nom &amp; prénoms</th><th>Classe</th><th>Groupe</th></tr></thead>
              <tbody>
                <tr v-for="r in rosterRows" :key="r.inscription_ec_id">
                  <td class="eni-ref-code">{{ r.matricule }}</td>
                  <td>{{ r.nom }} {{ r.prenoms }}</td>
                  <td>{{ r.classe_code }}</td>
                  <td>{{ r.groupe_code ?? '—' }}</td>
                </tr>
              </tbody>
            </table>
          </div>
          <p v-else class="small text-muted mb-0">Aucun étudiant inscrit activement à cet EC.</p>
        </div>
        <div class="teacher-section-heading teacher-section-heading--second">
          <div>
            <h2 class="h5">Évaluations affectées</h2>
            <p>Les évaluations disponibles pour vos cours.</p>
          </div>
          <span class="teacher-count-badge">{{ visibleEvaluations.length }} évaluation(s)</span>
        </div>
        <div class="table-responsive">
          <table class="sky-table table table-sm">
            <thead><tr><th>Cours</th><th>Évaluation</th><th>Type</th><th>Date</th><th>Notes saisies / inscrits</th><th>Campagne</th></tr></thead>
            <tbody>
              <tr v-for="evaluation in visibleEvaluations" :key="evaluation.id">
                <td>{{ evaluation.course_code }} · {{ evaluation.class_code }}</td>
                <td>{{ evaluation.libelle }}</td>
                <td>{{ evaluation.type_label }} · {{ evaluation.session }}</td>
                <td>{{ formatDateTime(evaluation.date_evaluation) }}</td>
                <td>{{ evaluation.graded_students }} / {{ evaluation.enrolled_students }}</td>
                <td>{{ evaluation.open_campaigns ? 'Ouverte' : 'Fermée' }}</td>
              </tr>
              <tr v-if="!visibleEvaluations.length"><td colspan="6" class="text-center text-muted">{{ teacherSearch ? 'Aucune évaluation ne correspond à la recherche.' : 'Aucune évaluation affectée.' }}</td></tr>
            </tbody>
          </table>
        </div>
      </section>

      <section v-else-if="view === 'planning'" id="teacher-schedule" class="sky-panel">
        <div class="teacher-section-heading">
          <div>
            <h2 class="h5">Séances prévues</h2>
            <p>Les séances annulées ne sont pas affichées.</p>
          </div>
          <span class="teacher-count-badge">{{ visibleSchedule.length }} séance(s)</span>
        </div>
        <div class="table-responsive">
          <table class="sky-table table table-sm">
            <thead><tr><th>Date</th><th>Heures</th><th>Cours</th><th>Promotion</th><th>Salle</th><th>État</th></tr></thead>
            <tbody>
              <tr v-for="session in visibleSchedule" :key="session.id">
                <td class="text-nowrap">{{ formatDateFr(session.date_seance) }}</td>
                <td class="text-nowrap">{{ formatTimeShort(session.heure_debut) }} – {{ formatTimeShort(session.heure_fin) }}</td>
                <td>{{ session.course_code }} · {{ session.course }}</td><td>{{ session.promotion }} · {{ session.promotion_label }}</td>
                <td>{{ session.room_code }} · {{ session.room }}</td><td><StatusBadge :status="session.statut" /></td>
              </tr>
              <tr v-if="!visibleSchedule.length"><td colspan="6" class="text-center text-muted">{{ teacherSearch ? 'Aucune séance ne correspond à la recherche.' : 'Aucune séance planifiée sur la période.' }}</td></tr>
            </tbody>
          </table>
        </div>
      </section>

      <section v-else-if="view === 'notes'" id="teacher-grades" class="sky-panel">
        <div class="teacher-section-heading">
          <div>
            <h2 class="h5">Évaluations à saisir</h2>
            <p>Notes sur 20, avec deux décimales maximum.</p>
          </div>
          <span class="teacher-count-badge">{{ visibleEvaluations.length }} évaluation(s)</span>
        </div>

        <div v-if="!evaluations.length" class="teacher-empty-state" role="status">
          <i class="fas fa-clipboard-list" aria-hidden="true" />
          <div>
            <strong>Aucune évaluation n’est affectée à vos cours.</strong>
            <p>Les évaluations apparaîtront ici dès qu’elles seront créées et affectées par le département.</p>
          </div>
          <button class="btn btn-outline-primary btn-sm" type="button" @click="view = 'cours'">Voir mes cours</button>
        </div>

        <template v-else>
        <div class="teacher-step-summary" aria-label="Parcours de saisie des notes">
          <span><strong>1</strong> Choisir une évaluation</span>
          <i class="fas fa-chevron-right" aria-hidden="true" />
          <span><strong>2</strong> Saisir les notes</span>
          <i class="fas fa-chevron-right" aria-hidden="true" />
          <span><strong>3</strong> Soumettre au département</span>
        </div>
        <div class="teacher-mode-switch mb-3" role="group" aria-label="Mode de saisie des notes">
          <button
            type="button"
            class="teacher-mode-button"
            :class="{ 'is-active': gradeEntryMode === 'matrix' }"
            @click="gradeEntryMode = 'matrix'"
          >
            Grille groupée
          </button>
          <button
            type="button"
            class="teacher-mode-button"
            :class="{ 'is-active': gradeEntryMode === 'single' }"
            @click="gradeEntryMode = 'single'"
          >
            Par évaluation ou CSV
          </button>
        </div>

        <template v-if="gradeEntryMode === 'matrix'">
          <label v-if="visibleCourseEvaluationGroups.length" class="form-label" for="teacher-course-group">Cours et session</label>
          <select
            v-if="visibleCourseEvaluationGroups.length"
            id="teacher-course-group"
            class="form-select mb-3"
            :value="selectedCourseGroupKey"
            @change="selectCourseGroup(($event.target as HTMLSelectElement).value)"
          >
            <option value="">Choisir un cours</option>
            <option v-for="group in visibleCourseEvaluationGroups" :key="group.key" :value="group.key">
              {{ group.label }} — {{ group.evaluations.map((e) => e.type_label).join(' + ') }}
            </option>
          </select>
          <div v-if="!visibleCourseEvaluationGroups.length" class="teacher-empty-state" role="status">
            <i class="fas fa-table" aria-hidden="true" />
            <div>
              <strong>{{ teacherSearch ? 'Aucun cours ne correspond à la recherche.' : 'Aucune grille complète disponible.' }}</strong>
              <p>{{ teacherSearch ? 'Modifiez votre recherche.' : 'Utilisez la saisie par évaluation pour saisir les notes disponibles.' }}</p>
            </div>
          </div>
          <p v-if="matrixLoading" class="small text-muted">Chargement de la grille…</p>
          <div v-else-if="matrixEvaluations.length && selectedCourseGroupIsVisible" class="table-responsive">
            <table class="sky-table table table-sm align-middle">
              <thead>
                <tr>
                  <th>Étudiant</th>
                  <th v-for="ev in matrixEvaluations" :key="ev.id" class="text-center">
                    <div>{{ ev.type_label }} / 20</div>
                    <div class="fw-normal text-lowercase" style="font-size: 0.72rem">
                      {{ ev.open_campaigns ? 'ouverte' : 'fermée' }}
                    </div>
                  </th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="st in filteredMatrixStudents" :key="st.inscription_ec_id">
                  <td class="text-nowrap">
                    <div class="fw-semibold">{{ st.nom }} {{ st.prenoms }}</div>
                    <div class="small text-muted">{{ st.matricule }}</div>
                  </td>
                  <td v-for="ev in matrixEvaluations" :key="`${st.inscription_ec_id}-${ev.id}`" style="min-width: 110px">
                    <input
                      v-if="matrixDrafts[ev.id]"
                      v-model.number="matrixDrafts[ev.id]![st.inscription_ec_id]"
                      class="form-control form-control-sm text-center"
                      type="number"
                      min="0"
                      max="20"
                      step="0.01"
                    />
                  </td>
                </tr>
                <tr v-if="!filteredMatrixStudents.length">
                  <td :colspan="matrixEvaluations.length + 1" class="text-center text-muted">Aucun étudiant inscrit.</td>
                </tr>
              </tbody>
            </table>
            <div class="d-flex flex-wrap gap-2 mt-2">
              <button class="btn btn-outline-primary btn-sm" type="button" :disabled="saving || !matrixStudents.length" @click="saveAndSubmitMatrix(false)">
                Enregistrer les brouillons
              </button>
              <button class="btn btn-primary btn-sm" type="button" :disabled="saving || !matrixStudents.length" @click="saveAndSubmitMatrix(true)">
                Enregistrer et tout soumettre au chef
              </button>
            </div>
          </div>
        </template>

        <template v-else>
        <div v-if="!visibleEvaluations.length" class="teacher-empty-state" role="status">
          <i class="fas fa-clipboard-list" aria-hidden="true" />
          <div>
            <strong>{{ teacherSearch ? 'Aucun résultat pour cette recherche.' : 'Aucune évaluation disponible.' }}</strong>
            <p>{{ teacherSearch ? 'Essayez un autre cours, une autre classe ou un autre étudiant.' : 'Les évaluations affectées à vos cours apparaîtront ici.' }}</p>
          </div>
        </div>
        <template v-else>
        <label class="form-label" for="teacher-evaluation">Évaluation</label>
        <select id="teacher-evaluation" class="form-select mb-3" :value="selectedEvaluationIsVisible ? selectedEvaluationId : ''" @change="selectEvaluation(($event.target as HTMLSelectElement).value)">
          <option value="">Choisir un cours et une évaluation</option>
          <option v-for="evaluation in visibleEvaluations" :key="evaluation.id" :value="evaluation.id">
            {{ evaluation.course_code }} · {{ evaluation.class_code }} · {{ evaluation.libelle }} ({{ evaluation.session }}) — {{ evaluation.open_campaigns ? 'Ouverte' : 'Fermée' }} · {{ evaluation.graded_students }}/{{ evaluation.enrolled_students }}
          </option>
        </select>

        <template v-if="selectedEvaluation && selectedEvaluationIsVisible">
          <p class="small" :class="selectedEvaluation.open_campaigns ? 'text-success' : 'text-warning'">
            {{ selectedEvaluation.open_campaigns ? 'Campagne ouverte : saisie et soumission autorisées.' : 'Campagne fermée : une autorisation temporaire du chef est nécessaire.' }}
          </p>
          <div v-if="activeAuthorization" class="alert alert-info py-2 small">
            Autorisation temporaire active pour cette évaluation (jusqu’au {{ formatDateTime(activeAuthorization.date_expiration) }}).
          </div>
          <div class="d-flex flex-wrap align-items-center gap-2 mb-3 p-2 border rounded bg-light">
            <button class="btn btn-sm btn-outline-secondary" type="button" @click="teacherPortalApi.downloadTemplate(selectedEvaluation.id)">
              <i class="fas fa-download me-1" />Télécharger le modèle de notes
            </button>
            <label class="btn btn-sm btn-outline-primary mb-0">
              <i class="fas fa-file-csv me-1" />Importer une feuille (aperçu)
              <input type="file" accept=".csv,text/csv" class="d-none" @change="handleImportFileSelect" />
            </label>
          </div>
          <div v-if="importPreview" class="mb-3 p-3 border rounded">
            <div class="d-flex justify-content-between align-items-center flex-wrap gap-2 mb-2">
              <strong>Aperçu de l’import ({{ importPreview.validCount }} note(s) valide(s))</strong>
              <div class="d-flex gap-2">
                <button
                  v-if="importPreview.blockingErrors.length"
                  class="btn btn-sm btn-outline-danger"
                  type="button"
                  @click="downloadImportErrorsCsv"
                >
                  Télécharger le rapport d’erreurs
                </button>
                <button class="btn btn-sm btn-outline-secondary" type="button" @click="cancelCsvPreview">
                  Fermer l’aperçu
                </button>
                <button class="btn btn-sm btn-primary" type="button" :disabled="saving || importPreview.blockingErrors.length > 0 || importPreview.validCount === 0" @click="confirmCsvImport">
                  Confirmer l’import (brouillon)
                </button>
              </div>
            </div>
            <ul v-if="importPreview.blockingErrors.length" class="text-danger small mb-2">
              <li v-for="(err, idx) in importPreview.blockingErrors" :key="idx">Ligne {{ err.line }} : {{ err.message }}</li>
            </ul>
            <ul v-if="importPreview.warnings.length" class="text-warning small mb-0">
              <li v-for="(w, idx) in importPreview.warnings" :key="idx">{{ w.message }}</li>
            </ul>
          </div>
          <p v-if="selectedEvaluation.session === 'EXCEPTIONNELLE'" class="small text-info">
            Associez chaque note à l’évaluation manquée correspondante; seule une absence justifiée peut être remplacée.
          </p>
          <div class="d-flex justify-content-between align-items-center flex-wrap gap-2 mb-2">
            <span class="small text-muted">{{ filteredGradeRows.length }} étudiant(s) affiché(s) sur {{ gradeRows.length }}</span>
            <input
              v-model="gradeSearch"
              type="search"
              class="form-control form-control-sm"
              style="max-width: 260px"
              placeholder="Filtrer par matricule ou nom…"
              aria-label="Filtrer les étudiants"
            />
          </div>
          <div class="table-responsive">
            <table class="sky-table table table-sm align-middle">
              <thead><tr><th>Étudiant</th><th>Note / 20</th><th>Absence</th><th>Motif / justificatif</th><th v-if="selectedEvaluation.session === 'EXCEPTIONNELLE'">Évaluation remplacée</th></tr></thead>
              <tbody>
                <tr v-for="row in filteredGradeRows" :key="row.inscription_ec_id">
                  <td>{{ row.matricule }} · {{ row.nom }} {{ row.prenoms }}</td>
                  <td>
                    <input
                      v-model.number="gradeDraft(row).score"
                      class="form-control form-control-sm"
                      :class="{ 'is-invalid': Boolean(scoreErrorForRow(row)) }"
                      type="number"
                      min="0"
                      max="20"
                      step="0.01"
                      :disabled="gradeDraft(row).absenceStatus !== 'AUCUNE'"
                      @input="gradesDirty = true"
                    />
                    <div v-if="scoreErrorForRow(row)" class="invalid-feedback d-block">
                      {{ scoreErrorForRow(row) }}
                    </div>
                  </td>
                  <td>
                    <select v-model="gradeDraft(row).absenceStatus" class="form-select form-select-sm" @change="gradesDirty = true; handleAbsenceChange(row)">
                      <option value="AUCUNE">Aucune</option>
                      <option value="NON_JUSTIFIEE">Non justifiée (0)</option>
                      <option value="JUSTIFIEE">Justifiée (évaluation exceptionnelle)</option>
                    </select>
                  </td>
                  <td><input v-model="gradeDraft(row).reason" class="form-control form-control-sm" maxlength="500" :required="gradeDraft(row).absenceStatus !== 'AUCUNE'" @input="gradesDirty = true" /></td>
                  <td v-if="selectedEvaluation.session === 'EXCEPTIONNELLE'">
                    <select v-model="gradeDraft(row).replacementForEvaluationId" class="form-select form-select-sm" @change="gradesDirty = true">
                      <option value="">Choisir l’évaluation</option>
                      <option v-for="source in replacementOptions" :key="source.id" :value="source.id">{{ source.libelle }}</option>
                    </select>
                  </td>
                </tr>
                <tr v-if="!filteredGradeRows.length"><td :colspan="selectedEvaluation.session === 'EXCEPTIONNELLE' ? 5 : 4" class="text-center text-muted">Aucun étudiant inscrit activement à ce cours.</td></tr>
              </tbody>
            </table>
          </div>
          <div class="d-flex gap-2">
            <button class="btn btn-outline-primary btn-sm" type="button" :disabled="saving || !gradeRows.length" @click="saveGrades">Enregistrer le brouillon</button>
            <button class="btn btn-primary btn-sm" type="button" :disabled="saving || !gradeRows.length" @click="submitGrades">Enregistrer et soumettre au chef</button>
          </div>
        </template>
        </template>
        </template>
        </template>

      </section>

      <section v-if="view === 'submissions'" id="teacher-submissions" class="sky-panel">
        <div class="teacher-section-heading">
          <div>
            <h2 class="h5">Suivi des envois</h2>
            <p>Suivez l’état des notes envoyées au département.</p>
          </div>
          <span class="teacher-count-badge">{{ visibleSubmissions.length }} soumission(s)</span>
        </div>
        <div class="table-responsive">
          <table class="sky-table table table-sm">
            <thead><tr><th>Date</th><th>Cours / évaluation</th><th>Notes</th><th>État</th><th>Retour</th></tr></thead>
            <tbody>
              <tr v-for="submission in visibleSubmissions" :key="String(submission.id)">
                <td>{{ formatDateTime(String(submission.date_soumission)) }}</td>
                <td>{{ submission.course_code }} · {{ submission.evaluation }}</td>
                <td>{{ submission.lines }}</td><td><StatusBadge :status="String(submission.statut)" /></td><td>{{ submission.commentaire_decision || '—' }}</td>
              </tr>
              <tr v-if="!visibleSubmissions.length"><td colspan="5" class="text-center text-muted">{{ teacherSearch ? 'Aucune soumission ne correspond à la recherche.' : 'Aucune soumission pour le moment.' }}</td></tr>
            </tbody>
          </table>
        </div>
      </section>

      <section v-if="view === 'notifications'" id="teacher-notifications" class="sky-panel">
        <NotificationCenterPanel />
      </section>
    </template>
  </SkyLearnLayout>
</template>
