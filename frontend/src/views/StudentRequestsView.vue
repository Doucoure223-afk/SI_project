<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import SkyLearnLayout from '../components/SkyLearnLayout.vue'
import PageHeader from '../components/ui/PageHeader.vue'
import StateNotice from '../components/ui/StateNotice.vue'
import PortalSwitcher from '../components/ui/PortalSwitcher.vue'
import PortalMismatchBanner from '../components/ui/PortalMismatchBanner.vue'
import StatusBadge from '../components/ui/StatusBadge.vue'
import NotificationCenterPanel from '../components/NotificationCenterPanel.vue'
import eniLogo from '../assets/eni-abt-logo.png'
import { formatDateFr, formatExchangeType, shortReference } from '../utils/formatters'
import { askConfirmation, pushToast, watchFeedbackToast } from '../utils/feedback'
import { resolvePortalMismatch, type PortalMismatchInfo } from '../utils/portalAuth'
import {
  clearApiCredentials,
  isServiceUnavailableError,
  restoreStudentPortalCredentials,
  setStudentPortalCredentials,
  studentPortalApi,
  type PublishedStudentResult,
  type PortalNotification,
  type RequestAttachment,
  type RequestMessage,
  type RequestStatusHistory,
  type StudentAnnouncement,
  type StudentTimetableSession,
  type StudentGradeAppeal,
  type StudentRequest,
  type StudentRequestReference,
} from '../services/api'

const login = ref('')
const password = ref('')
const connected = ref(false)
const restoringSession = ref(Boolean(restoreStudentPortalCredentials()))
const loading = ref(false)
const refreshingResults = ref(false)
const error = ref('')
const portalMismatch = ref<PortalMismatchInfo | null>(null)
const message = ref('')
watchFeedbackToast(error, 'error')
watchFeedbackToast(message, 'success')
const requests = ref<StudentRequest[]>([])
const selectedRequest = ref<StudentRequest | null>(null)
const requestMessages = ref<RequestMessage[]>([])
const requestHistory = ref<RequestStatusHistory[]>([])
const requestAttachments = ref<RequestAttachment[]>([])
const requestMessage = ref('')
const requestFile = ref<File | null>(null)
const requestFileComment = ref('')
const requestCommunicationLoading = ref(false)
const results = ref<PublishedStudentResult[]>([])
const gradeAppeals = ref<StudentGradeAppeal[]>([])
const announcements = ref<StudentAnnouncement[]>([])
const timetable = ref<StudentTimetableSession[]>([])
const notifications = ref<PortalNotification[]>([])
const studentProfile = ref<Awaited<ReturnType<typeof studentPortalApi.profile>> | null>(null)
const studentEnrollments = ref<Awaited<ReturnType<typeof studentPortalApi.enrollments>>>([])
const studentAbsences = ref<Awaited<ReturnType<typeof studentPortalApi.absences>>>([])
const STUDENT_MODULES = ['requests', 'scolarite', 'announcements', 'timetable', 'notifications'] as const
type StudentModule = (typeof STUDENT_MODULES)[number]
function readStudentTabFromUrl(): StudentModule {
  if (typeof window === 'undefined') return 'requests'
  const tab = new URLSearchParams(window.location.search).get('tab')
  return STUDENT_MODULES.includes(tab as StudentModule) ? (tab as StudentModule) : 'requests'
}
const activeModule = ref<StudentModule>(readStudentTabFromUrl())
const studentRequestsMenuOpen = ref(activeModule.value === 'requests' || activeModule.value === 'notifications')
const studentAcademicMenuOpen = ref(activeModule.value === 'scolarite' || activeModule.value === 'announcements' || activeModule.value === 'timetable')
const studentModules = [
  { key: 'requests', label: 'Mes demandes', icon: 'fas fa-file-alt' },
  { key: 'scolarite', label: 'Ma scolarité', icon: 'fas fa-graduation-cap' },
  { key: 'announcements', label: 'Annonces', icon: 'fas fa-bullhorn' },
  { key: 'timetable', label: 'Emploi du temps', icon: 'fas fa-calendar-alt' },
  { key: 'notifications', label: 'Notifications', icon: 'fas fa-bell' },
] as const
const requestTypes = ref<StudentRequestReference[]>([])
const departments = ref<StudentRequestReference[]>([])
const academicYears = ref<StudentRequestReference[]>([])
const form = ref({ typeId: '', subject: '', description: '', departmentId: '', academicYearId: '' })
const appealForms = ref<Record<string, { reason: string; file: File | null }>>({})
const searchQuery = ref('')

const visibleRequests = computed(() => {
  const q = searchQuery.value.trim().toLowerCase()
  if (!q) return requests.value
  return requests.value.filter(
    (r) =>
      r.reference.toLowerCase().includes(q) ||
      r.subject.toLowerCase().includes(q) ||
      r.type.toLowerCase().includes(q) ||
      (r.department ?? '').toLowerCase().includes(q),
  )
})

const publishedSemesterSummaries = computed(() => {
  const map = new Map<string, {
    key: string
    academic_year: string
    semester: string
    moyenne_semestre: number
    credits_expected: number
    credits_earned: number
    credits_remaining: number
  }>()
  for (const r of results.value) {
    const key = r.deliberation_id || `${r.academic_year}-${r.semester_code}`
    if (!map.has(key)) {
      const expected = Number(r.semester_credits_expected ?? 0)
      const earned = Number(r.semester_credits_earned ?? 0)
      map.set(key, {
        key,
        academic_year: r.academic_year,
        semester: r.semester,
        moyenne_semestre: Number(r.moyenne_semestre ?? 0),
        credits_expected: expected,
        credits_earned: earned,
        credits_remaining: Math.max(expected - earned, 0),
      })
    }
  }
  return [...map.values()]
})

function printStatement() {
  if (typeof window !== 'undefined' && typeof window.print === 'function') {
    window.print()
  }
}

async function loadPortalData() {
  const [references, studentRequests, publishedResults, studentAppeals, studentAnnouncements, studentTimetable, studentNotifications] = await Promise.all([
      studentPortalApi.references(),
      studentPortalApi.listRequests(),
      studentPortalApi.publishedResults(),
      studentPortalApi.gradeAppeals(),
      studentPortalApi.announcements(),
      studentPortalApi.timetable(),
      studentPortalApi.notifications(),
    ])
    requestTypes.value = references.requestTypes
    departments.value = references.departments
    academicYears.value = references.academicYears
    requests.value = studentRequests
    results.value = publishedResults
    gradeAppeals.value = studentAppeals
    announcements.value = studentAnnouncements
    timetable.value = studentTimetable
    notifications.value = studentNotifications
    studentProfile.value = null
    studentEnrollments.value = []
    studentAbsences.value = []
    form.value.typeId = references.requestTypes[0]?.id ?? ''
    form.value.departmentId = references.departments[0]?.id ?? ''
    form.value.academicYearId = references.academicYears[0]?.id ?? ''
    connected.value = true
    password.value = ''
    if (activeModule.value === 'scolarite') {
      await openStudentModule('scolarite')
    }
}

async function connect() {
  if (loading.value) return
  error.value = ''
  portalMismatch.value = null
  message.value = ''
  loading.value = true
  setStudentPortalCredentials(login.value.trim(), password.value)
  try {
    await loadPortalData()
  } catch (reason) {
    const reasonMessage = reason instanceof Error ? reason.message : 'Connexion impossible.'
    const mismatch = await resolvePortalMismatch('student', reasonMessage)
    if (mismatch) {
      portalMismatch.value = mismatch
    } else {
      clearApiCredentials()
      error.value = reasonMessage
    }
  } finally {
    loading.value = false
  }
}

async function openStudentModule(key: typeof activeModule.value) {
  activeModule.value = key
  if (typeof window !== 'undefined') {
    const url = new URL(window.location.href)
    url.searchParams.set('tab', key)
    window.history.replaceState(null, '', url.toString())
  }
  if (key === 'requests' || key === 'notifications') {
    studentRequestsMenuOpen.value = true
  } else {
    studentAcademicMenuOpen.value = true
  }
  error.value = ''
  message.value = ''
  if (key === 'scolarite' && !studentProfile.value) {
    try {
      const [profileData, enrollmentsData, absencesData] = await Promise.all([
        studentPortalApi.profile(),
        studentPortalApi.enrollments(),
        studentPortalApi.absences(),
      ])
      studentProfile.value = profileData
      studentEnrollments.value = enrollmentsData
      studentAbsences.value = absencesData
    } catch (reason) {
      error.value = reason instanceof Error ? reason.message : 'Chargement de la scolarité impossible.'
    }
  }
}

onMounted(async () => {
  const restoredLogin = restoreStudentPortalCredentials()
  if (!restoredLogin) {
    restoringSession.value = false
    return
  }

  login.value = restoredLogin
  loading.value = true
  try {
    await loadPortalData()
  } catch (reason) {
    if (!isServiceUnavailableError(reason)) {
      clearApiCredentials()
    }
    error.value = reason instanceof Error ? reason.message : 'Restauration de la session impossible.'
  } finally {
    loading.value = false
    restoringSession.value = false
  }
})

const notificationFilter = ref<'ALL' | 'UNREAD'>('ALL')
const filteredNotifications = computed(() =>
  notificationFilter.value === 'UNREAD'
    ? notifications.value.filter((n) => n.statut !== 'LUE')
    : notifications.value,
)

async function markAllNotificationsRead() {
  try {
    await studentPortalApi.markAllNotificationsRead()
    notifications.value = await studentPortalApi.notifications()
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : 'Mise à jour impossible.'
  }
}

async function openNotificationRequest(notification: PortalNotification) {
  if (!notification.demande_id) return
  const target = requests.value.find((r) => r.id === notification.demande_id)
  if (!target) {
    error.value = 'Cette demande n’est plus accessible dans votre liste.'
    return
  }
  activeModule.value = 'requests'
  await openRequestThread(target)
}

async function markNotificationRead(notification: PortalNotification) {
  error.value = ''
  try {
    await studentPortalApi.markNotificationRead(notification.id)
    notification.statut = 'LUE'
    notification.date_lecture = new Date().toISOString()
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : 'Marquage de la notification impossible.'
  }
}

function escapeHtml(value: string) {
  return value.replace(/[&<>"']/g, (character) => ({
    '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;',
  })[character]!)
}

function downloadStatement() {
  const rows = results.value.map((result) =>
    `<tr><td>${escapeHtml(result.academic_year)} · ${escapeHtml(result.semester)}</td><td>${escapeHtml(result.code_ec)} · ${escapeHtml(result.module)}</td><td>${result.mcc.toFixed(2)}</td><td>${result.nef.toFixed(2)}</td><td>${result.moyenne.toFixed(2)}</td><td>${result.credits_obtenus}</td></tr>`,
  ).join('')
  const documentContent = `<!doctype html><html lang="fr"><meta charset="utf-8"><title>Relevé non officiel</title><style>body{font:14px Arial,sans-serif;margin:32px;color:#17212b}h1{font-size:22px}p{padding:10px;background:#fff3cd}table{border-collapse:collapse;width:100%}th,td{border:1px solid #999;padding:8px;text-align:left}th{background:#eee}</style><h1>Relevé de résultats — document non officiel</h1><p>Document informatif généré depuis les résultats publiés dans le portail. Ce document n’est ni signé ni certifié par l’ENI-ABT.</p><table><thead><tr><th>Année / semestre</th><th>Module</th><th>MCC /20</th><th>Examen /20</th><th>Moyenne /20</th><th>Crédits</th></tr></thead><tbody>${rows}</tbody></table></html>`
  const url = URL.createObjectURL(new Blob([documentContent], { type: 'text/html;charset=utf-8' }))
  const anchor = document.createElement('a')
  anchor.href = url
  anchor.download = 'releve-resultats-non-officiel.html'
  anchor.click()
  URL.revokeObjectURL(url)
}

function appealForm(resultId: string) {
  appealForms.value[resultId] ??= { reason: '', file: null }
  return appealForms.value[resultId]
}

function setAppealFile(resultId: string, event: Event) {
  appealForm(resultId).file = (event.target as HTMLInputElement).files?.[0] ?? null
}

async function refreshResults() {
  refreshingResults.value = true
  error.value = ''
  try {
    ;[results.value, gradeAppeals.value] = await Promise.all([
      studentPortalApi.publishedResults(),
      studentPortalApi.gradeAppeals(),
    ])
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : 'Actualisation des résultats impossible.'
  } finally {
    refreshingResults.value = false
  }
}

async function submitGradeAppeal(result: PublishedStudentResult) {
  const appeal = appealForm(result.result_id)
  error.value = ''
  message.value = ''
  try {
    const response = await studentPortalApi.submitGradeAppeal(result.result_id, appeal.reason, appeal.file)
    message.value = `Réclamation ${response.reference} transmise au chef de département.`
    appeal.reason = ''
    appeal.file = null
    const fileInput = document.getElementById(`appeal-file-${result.result_id}`) as HTMLInputElement | null
    if (fileInput) fileInput.value = ''
    ;[gradeAppeals.value, results.value] = await Promise.all([
      studentPortalApi.gradeAppeals(),
      studentPortalApi.publishedResults(),
    ])
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : 'Envoi de la réclamation impossible.'
  }
}

const submittingRequest = ref(false)

async function submitRequest() {
  if (submittingRequest.value) return
  const subject = form.value.subject.trim()
  const confirmed = await askConfirmation({
    title: 'Confirmer la transmission de la demande',
    message: `Transmettre votre demande « ${subject} » ? Après envoi, son contenu initial ne sera plus modifiable directement (vous pourrez répondre aux demandes de complément).`,
    confirmLabel: 'Transmettre la demande',
    tone: 'primary',
  })
  if (!confirmed) return
  submittingRequest.value = true
  error.value = ''
  message.value = ''
  try {
    const result = await studentPortalApi.createRequest(form.value)
    const refLabel = shortReference(result.reference)
    const confirmationText = `Demande ${refLabel} (« ${subject} ») transmise au département. Suivez son avancement depuis votre historique.`
    message.value = confirmationText
    pushToast({ kind: 'success', title: 'Demande transmise', message: confirmationText })
    form.value.subject = ''
    form.value.description = ''
    requests.value = await studentPortalApi.listRequests()
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : 'Envoi de la demande impossible.'
  } finally {
    submittingRequest.value = false
  }
}

async function openRequestThread(request: StudentRequest) {
  selectedRequest.value = request
  requestCommunicationLoading.value = true
  error.value = ''
  try {
    ;[requestMessages.value, requestAttachments.value, requestHistory.value] = await Promise.all([
      studentPortalApi.requestMessages(request.id),
      studentPortalApi.requestAttachments(request.id),
      studentPortalApi.requestHistory(request.id),
    ])
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : 'Chargement de la conversation impossible.'
  } finally {
    requestCommunicationLoading.value = false
  }
}

async function sendRequestMessage() {
  if (!selectedRequest.value) return
  try {
    await studentPortalApi.sendRequestMessage(selectedRequest.value.id, requestMessage.value)
    requestMessage.value = ''
    requestMessages.value = await studentPortalApi.requestMessages(selectedRequest.value.id)
    notifications.value = await studentPortalApi.notifications()
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : 'Envoi du message impossible.'
  }
}

async function uploadRequestFile() {
  if (!selectedRequest.value || !requestFile.value) return
  try {
    await studentPortalApi.uploadRequestAttachment(
      selectedRequest.value.id, requestFile.value, requestFileComment.value,
    )
    requestFile.value = null
    requestFileComment.value = ''
    requestAttachments.value = await studentPortalApi.requestAttachments(selectedRequest.value.id)
    notifications.value = await studentPortalApi.notifications()
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : 'Ajout de la pièce jointe impossible.'
  }
}

function setRequestFile(event: Event) {
  requestFile.value = (event.target as HTMLInputElement).files?.[0] ?? null
}

async function downloadRequestFile(attachment: RequestAttachment) {
  if (!selectedRequest.value) return
  try {
    await studentPortalApi.downloadRequestAttachment(
      selectedRequest.value.id, attachment.id, attachment.nom_original,
    )
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : 'Téléchargement impossible.'
  }
}

function disconnect() {
  clearApiCredentials()
  connected.value = false
  portalMismatch.value = null
  login.value = ''
  password.value = ''
  error.value = ''
  message.value = ''
  requests.value = []
  selectedRequest.value = null
  requestMessages.value = []
  requestHistory.value = []
  requestAttachments.value = []
  results.value = []
  gradeAppeals.value = []
  announcements.value = []
  timetable.value = []
  notifications.value = []
  activeModule.value = 'requests'
  appealForms.value = {}
  error.value = ''
  message.value = ''
}

function statusLabel(status: string) {
  const labels: Record<string, string> = {
    SOUMISE: 'Soumise',
    EN_COURS: 'En cours',
    EN_ATTENTE: 'En attente',
    ACCEPTEE: 'Acceptée',
    REFUSEE: 'Refusée',
    CLOTUREE: 'Clôturée',
  }
  return labels[status] ?? status
}
</script>

<template>
  <SkyLearnLayout
    :show-navigation="connected"
    :roles="['ETUDIANT']"
    logout-to="/etudiant/demandes"
    @logout="disconnect"
    role-label="Espace étudiant"
    :user-label="connected ? login : 'ET'"
    :user-subtitle="connected ? 'Compte étudiant' : 'Connexion requise'"
    v-model:search-model="searchQuery"
    search-placeholder="Rechercher une demande…"
  >
    <template #navigation="{ closeSidebar }">
      <li>
        <button
          type="button"
          class="sky-nav-group-toggle"
          :class="{ 'is-active': activeModule === 'requests' || activeModule === 'notifications' }"
          :aria-expanded="studentRequestsMenuOpen"
          aria-controls="student-requests-submenu"
          @click="studentRequestsMenuOpen = !studentRequestsMenuOpen"
        >
          <span><i class="fas fa-inbox" aria-hidden="true" />Demandes &amp; suivi</span>
          <i class="fas" :class="studentRequestsMenuOpen ? 'fa-chevron-up' : 'fa-chevron-down'" aria-hidden="true" />
        </button>
        <ul v-show="studentRequestsMenuOpen" id="student-requests-submenu" class="sky-nav-submenu">
          <li
            v-for="item in studentModules.filter((m) => m.key === 'requests' || m.key === 'notifications')"
            :key="item.key"
            :class="{ active: activeModule === item.key }"
          >
            <a
              href="#main-content"
              :aria-current="activeModule === item.key ? 'page' : undefined"
              @click.prevent="openStudentModule(item.key); closeSidebar()"
            >
              <i :class="item.icon" aria-hidden="true" />
              {{ item.label }}
              <span
                v-if="item.key === 'notifications' && notifications.some((notice) => notice.statut !== 'LUE')"
                class="ms-auto"
              >({{ notifications.filter((notice) => notice.statut !== 'LUE').length }})</span>
            </a>
          </li>
        </ul>
      </li>
      <li>
        <button
          type="button"
          class="sky-nav-group-toggle"
          :class="{ 'is-active': activeModule === 'scolarite' || activeModule === 'timetable' || activeModule === 'announcements' }"
          :aria-expanded="studentAcademicMenuOpen"
          aria-controls="student-academic-submenu"
          @click="studentAcademicMenuOpen = !studentAcademicMenuOpen"
        >
          <span><i class="fas fa-graduation-cap" aria-hidden="true" />Scolarité &amp; résultats</span>
          <i class="fas" :class="studentAcademicMenuOpen ? 'fa-chevron-up' : 'fa-chevron-down'" aria-hidden="true" />
        </button>
        <ul v-show="studentAcademicMenuOpen" id="student-academic-submenu" class="sky-nav-submenu">
          <li
            v-for="item in studentModules.filter((m) => m.key === 'scolarite' || m.key === 'timetable' || m.key === 'announcements')"
            :key="item.key"
            :class="{ active: activeModule === item.key }"
          >
            <a
              href="#main-content"
              :aria-current="activeModule === item.key ? 'page' : undefined"
              @click.prevent="openStudentModule(item.key); closeSidebar()"
            >
              <i :class="item.icon" aria-hidden="true" />
              {{ item.label }}
            </a>
          </li>
        </ul>
      </li>
    </template>

    <nav v-if="connected" style="--bs-breadcrumb-divider: '>'" aria-label="breadcrumb">
      <ol class="breadcrumb">
        <li class="breadcrumb-item"><RouterLink to="/">Accueil</RouterLink></li>
        <li class="breadcrumb-item active" aria-current="page">Espace étudiant</li>
      </ol>
    </nav>

    <PageHeader
      v-if="connected"
      class="no-print"
      title="Espace étudiant"
      subtitle="Demandes, emploi du temps confirmé et résultats publiés (non officiels en ligne)"
    />

    <div v-if="connected" class="eni-section-tabs" role="tablist" aria-label="Modules de l’espace étudiant">
      <button
        v-for="item in studentModules"
        :key="item.key"
        type="button"
        class="eni-section-tab"
        :class="{ 'is-active': activeModule === item.key }"
        @click="openStudentModule(item.key)"
      >
        {{ item.label }}
        <span
          v-if="item.key === 'notifications' && notifications.some((notice) => notice.statut !== 'LUE')"
          class="ms-1"
        >({{ notifications.filter((notice) => notice.statut !== 'LUE').length }})</span>
      </button>
    </div>

    <p v-if="error" class="alert alert-danger py-2" role="alert">{{ error }}</p>
    <p v-if="message" class="alert alert-success py-2" role="status">{{ message }}</p>

    <section v-if="!connected && restoringSession" class="sky-panel my-4 mx-auto" style="max-width: 560px">
      <StateNotice
        kind="loading"
        title="Restauration de votre session…"
        message="Vérification de vos droits d’accès et rechargement de votre espace étudiant."
      />
    </section>

    <section v-else-if="!connected" class="sky-login-page">
      <div class="eni-auth-card-wrap">
        <div class="login-brand">
          <img class="login-logo" :src="eniLogo" alt="Logo officiel de l’ENI-ABT" />
        </div>
        <form class="card eni-auth-card" @submit.prevent="connect">
          <h1 class="form-title">
            <span class="eni-auth-portal-badge">ENI-ABT · Espace étudiant</span>
            <span class="d-block"><i class="fas fa-lock me-2" aria-hidden="true" />Connexion étudiant</span>
          </h1>
          <div class="card-body">
            <p class="small text-muted">Utilisez les identifiants remis par l’administration.</p>
            <PortalMismatchBanner v-if="portalMismatch" :mismatch="portalMismatch" @reset="disconnect" />
            <label class="form-label" for="student-login">Identifiant</label>
            <input id="student-login" v-model="login" class="form-control mb-3" autocomplete="username" placeholder="Votre identifiant" required />
            <label class="form-label" for="student-password">Mot de passe</label>
            <input id="student-password" v-model="password" class="form-control mb-3" type="password" autocomplete="current-password" placeholder="Votre mot de passe" required />
            <button class="btn btn-primary w-100" type="submit" :disabled="loading">
              {{ loading ? 'Connexion…' : 'Se connecter' }}
            </button>
            <p class="small text-center mt-3 mb-0">
              Vous êtes chef de département ?
              <RouterLink to="/">Accéder à la connexion départementale</RouterLink>
            </p>
            <PortalSwitcher />
          </div>
        </form>
      </div>
    </section>

    <section v-else-if="activeModule === 'requests'" class="row g-3">
      <div class="col-lg-5 no-print">
        <form class="sky-panel h-100" @submit.prevent="submitRequest">
          <h2 class="h5">Déposer une demande</h2>
          <label class="form-label" for="request-type">Type de demande</label>
          <select id="request-type" v-model="form.typeId" class="form-select mb-3" required>
            <option v-for="type in requestTypes" :key="type.id" :value="type.id">{{ type.label }}</option>
          </select>
          <label class="form-label" for="request-subject">Objet</label>
          <input id="request-subject" v-model="form.subject" class="form-control mb-3" maxlength="200" required />
          <label class="form-label" for="request-description">Description</label>
          <textarea id="request-description" v-model="form.description" class="form-control mb-3" rows="4" maxlength="5000" />
          <label class="form-label" for="request-department">Département destinataire</label>
          <select id="request-department" v-model="form.departmentId" class="form-select mb-3" required>
            <option v-for="department in departments" :key="department.id" :value="department.id">{{ department.label }}</option>
          </select>
          <label class="form-label" for="request-year">Année académique</label>
          <select id="request-year" v-model="form.academicYearId" class="form-select mb-3" required>
            <option v-for="year in academicYears" :key="year.id" :value="year.id">{{ year.label }}</option>
          </select>
          <button class="btn btn-primary" type="submit" :disabled="submittingRequest || !requestTypes.length || !departments.length || !academicYears.length">
            {{ submittingRequest ? 'Transmission…' : 'Envoyer la demande' }}
          </button>
        </form>
      </div>

      <div class="col-lg-7 no-print">
        <section class="sky-panel h-100">
          <h2 class="h5">Historique de mes demandes</h2>
          <div v-if="requests.length" class="table-responsive">
            <table class="sky-table table table-sm align-middle">
              <thead>
                <tr>
                  <th>Référence</th>
                  <th>Type et objet</th>
                  <th>Département</th>
                  <th>Date</th>
                  <th>Statut</th>
                  <th>Conversation</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="request in visibleRequests" :key="request.id">
                  <td>
                    <span class="eni-ref-code" :title="request.reference">{{ shortReference(request.reference, 18) }}</span>
                  </td>
                  <td>{{ request.type }}<div class="small text-muted">{{ request.subject }}</div></td>
                  <td>{{ request.department ?? '—' }}</td>
                  <td class="text-nowrap">{{ formatDateFr(request.createdAt) }}</td>
                  <td><StatusBadge :status="request.status" /></td>
                  <td><button class="btn btn-sm btn-outline-primary" type="button" @click="openRequestThread(request)">Ouvrir</button></td>
                </tr>
              </tbody>
            </table>
          </div>
          <p v-else class="text-muted mb-0">Aucune demande déposée pour le moment.</p>
        </section>
      </div>
      <div v-if="selectedRequest" class="col-12 no-print">
        <section class="sky-panel">
          <div class="d-flex justify-content-between align-items-center gap-2">
            <h2 class="h5 mb-0">Échanges — {{ selectedRequest.reference }}</h2>
            <button class="btn btn-sm btn-outline-secondary" type="button" @click="selectedRequest = null">Fermer</button>
          </div>
          <p v-if="requestCommunicationLoading" class="small text-muted mt-2">Chargement de la conversation…</p>
          <div v-else>
            <h3 class="h6 mt-3">Historique des statuts</h3>
            <ol v-if="requestHistory.length" class="small">
              <li v-for="entry in requestHistory" :key="entry.id">
                {{ entry.ancien_statut ? `${statusLabel(entry.ancien_statut)} → ` : '' }}{{ statusLabel(entry.nouveau_statut) }}
                · {{ new Date(entry.date_changement).toLocaleString('fr-FR') }}
                <span v-if="entry.auteur"> · {{ entry.auteur }}</span>
                <span v-if="entry.motif"> — {{ entry.motif }}</span>
              </li>
            </ol>
            <article v-for="item in requestMessages" :key="item.id" class="border-bottom py-2">
              <strong>{{ item.auteur }}</strong><small class="text-muted ms-2">{{ new Date(item.date_envoi).toLocaleString('fr-FR') }} · {{ formatExchangeType(item.type_echange) }}</small>
              <p class="mb-0" style="white-space: pre-wrap">{{ item.contenu }}</p>
            </article>
            <p v-if="!requestMessages.length" class="text-muted mt-2">Aucun échange pour cette demande.</p>
            <form v-if="selectedRequest.status !== 'CLOTUREE'" class="mt-3" @submit.prevent="sendRequestMessage">
              <label class="form-label" for="student-request-message">Votre message</label>
              <textarea id="student-request-message" v-model="requestMessage" class="form-control mb-2" rows="3" maxlength="4000" required />
              <button class="btn btn-primary btn-sm" type="submit">Envoyer</button>
            </form>
            <div class="mt-3">
              <h3 class="h6">Pièces jointes</h3>
              <ul v-if="requestAttachments.length" class="list-unstyled">
                <li v-for="attachment in requestAttachments" :key="attachment.id" class="d-flex justify-content-between align-items-center gap-2 py-1">
                  <span>{{ attachment.nom_original }} <small class="text-muted">{{ attachment.commentaire }}</small></span>
                  <button class="btn btn-sm btn-outline-secondary" type="button" @click="downloadRequestFile(attachment)">Télécharger</button>
                </li>
              </ul>
              <p v-else class="small text-muted">Aucune pièce jointe.</p>
              <form v-if="selectedRequest.status !== 'CLOTUREE'" class="row g-2 align-items-end" @submit.prevent="uploadRequestFile">
                <label class="col-md-5">Ajouter un justificatif
                  <input class="form-control form-control-sm" type="file" accept=".pdf,.jpg,.jpeg,.png,application/pdf,image/jpeg,image/png" required @change="setRequestFile" />
                </label>
                <label class="col-md-5">Commentaire (facultatif)
                  <input v-model="requestFileComment" class="form-control form-control-sm" maxlength="500" />
                </label>
                <div class="col-md-2"><button class="btn btn-outline-primary btn-sm w-100" type="submit" :disabled="!requestFile">Ajouter</button></div>
                <small class="text-muted">Format PDF, image JPG ou PNG (10 Mo maximum).</small>
              </form>
            </div>
          </div>
        </section>
      </div>
      <div class="col-12">
        <section class="sky-panel eni-printable-sheet">
          <div class="eni-official-sheet-header d-none d-print-block">
            <div class="small fw-semibold text-uppercase text-muted">
              École Nationale d’Ingénieurs Abderhamane Baba Touré — ENI-ABT · Relevé de résultats en ligne (non officiel)
            </div>
            <h2 class="h5 mb-0 mt-1">Relevé de notes — {{ login }}</h2>
          </div>
          <div class="d-flex justify-content-between align-items-center gap-2">
            <h2 class="h5 mb-0">Mes résultats publiés</h2>
            <div class="d-flex gap-2 no-print">
              <button class="btn btn-sm btn-outline-secondary" type="button" :disabled="refreshingResults" @click="refreshResults">
                {{ refreshingResults ? 'Actualisation…' : 'Actualiser' }}
              </button>
              <button class="btn btn-sm btn-outline-secondary" type="button" :disabled="!results.length" @click="downloadStatement">
                Télécharger (CSV)
              </button>
              <button class="btn btn-sm btn-outline-primary" type="button" :disabled="!results.length" @click="printStatement">
                Imprimer / PDF
              </button>
            </div>
          </div>
          <p class="small text-muted">Les notes apparaissent ici seulement après validation et publication par le chef de département. Le relevé consulté en ligne est informatif et non officiel.</p>
          <div v-if="publishedSemesterSummaries.length" class="eni-kpi-grid mb-3">
            <article v-for="sem in publishedSemesterSummaries" :key="sem.key" class="eni-kpi-card">
              <div class="eni-kpi-label">{{ sem.academic_year }} · {{ sem.semester }}</div>
              <div class="eni-kpi-value">{{ sem.moyenne_semestre.toFixed(2) }} <span class="fs-6 fw-normal text-muted">/ 20</span></div>
              <div class="eni-kpi-meta">
                Crédits obtenus : <strong>{{ sem.credits_earned }} / {{ sem.credits_expected }}</strong>
                · Reste à obtenir : <strong>{{ sem.credits_remaining }}</strong>
              </div>
            </article>
          </div>
          <div v-if="results.length" class="table-responsive">
            <table class="sky-table table table-sm align-middle">
              <thead>
                <tr><th>Semestre</th><th>UE / Module</th><th>MCC</th><th>Examen</th><th>Finale /20</th><th>Coeff.</th><th>Crédits</th><th class="no-print">Réclamation</th></tr>
              </thead>
              <tbody>
                <tr v-for="result in results" :key="result.result_id">
                  <td>{{ result.academic_year }} · {{ result.semester }}</td>
                  <td>
                    <div v-if="result.code_ue" class="small text-muted">{{ result.code_ue }} · {{ result.ue_intitule }}</div>
                    <div>{{ result.code_ec }} · {{ result.module }}</div>
                  </td>
                  <td>{{ result.mcc.toFixed(2) }}</td>
                  <td>{{ result.nef.toFixed(2) }}</td>
                  <td><strong>{{ result.moyenne.toFixed(2) }}</strong></td>
                  <td>{{ result.coefficient }}</td>
                  <td>{{ result.credits_obtenus }}<span v-if="result.credits_prevus != null"> / {{ result.credits_prevus }}</span></td>
                  <td class="no-print">
                    <form
                      v-if="result.appeal_count === 0 && new Date(result.appeal_deadline).getTime() >= Date.now()"
                      class="d-flex flex-column gap-1"
                      @submit.prevent="submitGradeAppeal(result)"
                    >
                      <textarea
                        v-model="appealForm(result.result_id).reason"
                        class="form-control form-control-sm"
                        rows="2"
                        maxlength="2000"
                        placeholder="Motif de la réclamation"
                        required
                      />
                      <input
                        :id="`appeal-file-${result.result_id}`"
                        class="form-control form-control-sm"
                        type="file"
                        accept=".pdf,.jpg,.jpeg,.png,application/pdf,image/jpeg,image/png"
                        @change="setAppealFile(result.result_id, $event)"
                      />
                      <small class="text-muted">PDF, JPG ou PNG (10 Mo max) · Recours jusqu’au {{ new Date(result.appeal_deadline).toLocaleDateString('fr-FR') }}.</small>
                      <button class="btn btn-sm btn-outline-primary" type="submit">Signaler une erreur / Réclamer</button>
                    </form>
                    <span v-else-if="result.appeal_count > 0">Réclamation déposée</span>
                    <span v-else class="text-muted">Délai expiré</span>
                  </td>
                </tr>
              </tbody>
            </table>
          </div>
          <p v-else class="text-muted mb-0">Aucun résultat publié pour le moment.</p>
        </section>
      </div>
      <div v-if="gradeAppeals.length" class="col-12 no-print">
        <section class="sky-panel">
          <h2 class="h5">Suivi de mes réclamations</h2>
          <div class="table-responsive">
            <table class="sky-table table table-sm">
              <thead><tr><th>Référence</th><th>Module</th><th>Date</th><th>État</th><th>Réponse</th></tr></thead>
              <tbody>
                <tr v-for="appeal in gradeAppeals" :key="appeal.id">
                  <td>{{ appeal.reference_unique }}</td>
                  <td>{{ appeal.code_ec }} · {{ appeal.module }}</td>
                  <td>{{ new Date(appeal.date_creation).toLocaleDateString('fr-FR') }}</td>
                  <td><StatusBadge :status="appeal.statut" /></td>
                  <td>{{ appeal.commentaire_decision ?? 'En attente de décision' }}</td>
                </tr>
              </tbody>
            </table>
          </div>
        </section>
      </div>
    </section>

        <section v-else-if="activeModule === 'scolarite'" class="row g-3">
          <div v-if="studentProfile" class="col-12">
            <div class="eni-kpi-grid mb-0" aria-label="Synthèse de mon dossier académique">
              <article class="eni-kpi-card">
                <div class="eni-kpi-label">Année active</div>
                <div class="eni-kpi-value" style="font-size: 1.25rem">{{ studentProfile.currentEnrollment?.annee ?? '—' }}</div>
                <div class="eni-kpi-meta">{{ studentProfile.currentEnrollment?.statut ?? 'Aucune inscription active' }}</div>
              </article>
              <article class="eni-kpi-card is-gold">
                <div class="eni-kpi-label">Parcours &amp; Classe</div>
                <div class="eni-kpi-value" style="font-size: 1.25rem">{{ studentProfile.currentEnrollment?.classe_code ?? '—' }}</div>
                <div class="eni-kpi-meta">{{ studentProfile.currentEnrollment?.departement ?? 'Département non rattaché' }}</div>
              </article>
              <article class="eni-kpi-card is-success">
                <div class="eni-kpi-label">UE / EC inscrits</div>
                <div class="eni-kpi-value">{{ studentProfile.enrolledCourses.length }}</div>
                <div class="eni-kpi-meta">{{ results.length }} résultat(s) publié(s)</div>
              </article>
              <article class="eni-kpi-card">
                <div class="eni-kpi-label">Absences enregistrées</div>
                <div class="eni-kpi-value">{{ studentAbsences.length }}</div>
                <div class="eni-kpi-meta">{{ studentEnrollments.length }} inscription(s) historique(s)</div>
              </article>
            </div>
          </div>
          <div class="col-12">
            <div class="sky-panel">
              <h2 class="h5">Ma situation de scolarité</h2>
              <div v-if="studentProfile" class="row g-3 mt-1">
                <div class="col-md-4">
                  <div class="small text-muted">Identité</div>
                  <div><strong>{{ studentProfile.student.prenoms }} {{ studentProfile.student.nom }}</strong></div>
                  <div class="small text-muted">Matricule : {{ studentProfile.student.matricule }}</div>
                </div>
                <div v-if="studentProfile.currentEnrollment" class="col-md-8">
                  <div class="small text-muted">Inscription active ({{ studentProfile.currentEnrollment.annee }})</div>
                  <div>
                    <strong>{{ studentProfile.currentEnrollment.filiere }}</strong>
                    <span v-if="studentProfile.currentEnrollment.parcours"> · {{ studentProfile.currentEnrollment.parcours }}</span>
                    — {{ studentProfile.currentEnrollment.classe_code }} ({{ studentProfile.currentEnrollment.classe }})
                  </div>
                  <div class="small text-muted">
                    Programme : {{ studentProfile.currentEnrollment.programme_code }} ({{ studentProfile.currentEnrollment.programme_version }})
                    · Statut : <strong>{{ studentProfile.currentEnrollment.statut }}</strong>
                    <span v-if="studentProfile.currentEnrollment.groupe"> · Groupe : {{ studentProfile.currentEnrollment.groupe }}</span>
                  </div>
                </div>
                <div v-else class="col-md-8">
                  <p class="text-muted mb-0">Aucune inscription pédagogique active trouvée.</p>
                </div>
              </div>
              <p v-else class="text-muted mb-0">Informations de profil indisponibles.</p>
            </div>
          </div>

          <div class="col-lg-7">
            <div class="sky-panel h-100">
              <h2 class="h5">UE / EC inscrits</h2>
              <div v-if="studentProfile?.enrolledCourses.length" class="table-responsive">
                <table class="sky-table table table-sm align-middle">
                  <thead><tr><th>UE</th><th>EC</th><th>Crédits</th><th>Coeff.</th><th>Statut</th></tr></thead>
                  <tbody>
                    <tr v-for="ec in studentProfile.enrolledCourses" :key="ec.inscription_ec_id">
                      <td>{{ ec.code_ue }}</td>
                      <td>{{ ec.code_ec }} · {{ ec.ec_intitule }}</td>
                      <td>{{ ec.credits }}</td>
                      <td>{{ ec.coefficient }}</td>
                      <td><StatusBadge :status="ec.statut_inscription_ec" /></td>
                    </tr>
                  </tbody>
                </table>
              </div>
              <p v-else class="text-muted mb-0">Aucun EC inscrit pour la période active.</p>
            </div>
          </div>

          <div class="col-lg-5">
            <div class="sky-panel h-100">
              <h2 class="h5">Absences enregistrées</h2>
              <div v-if="studentAbsences.length" class="table-responsive">
                <table class="sky-table table table-sm align-middle">
                  <thead><tr><th>EC / Évaluation</th><th>Statut</th><th>Motif</th></tr></thead>
                  <tbody>
                    <tr v-for="abs in studentAbsences" :key="abs.id">
                      <td>{{ abs.code_ec }} · {{ abs.evaluation_libelle }}</td>
                      <td><StatusBadge :status="abs.statut_absence" /></td>
                      <td>{{ abs.motif ?? '—' }}</td>
                    </tr>
                  </tbody>
                </table>
              </div>
              <p v-else class="text-muted mb-0">Aucune absence enregistrée.</p>
            </div>
          </div>

          <div class="col-12">
            <div class="sky-panel">
              <h2 class="h5">Historique des inscriptions</h2>
              <div v-if="studentEnrollments.length" class="table-responsive">
                <table class="sky-table table table-sm align-middle">
                  <thead><tr><th>Année</th><th>N° inscription</th><th>Formation</th><th>Classe</th><th>Programme</th><th>Statut</th></tr></thead>
                  <tbody>
                    <tr v-for="enr in studentEnrollments" :key="enr.id">
                      <td>{{ enr.annee }}</td>
                      <td class="eni-ref-code" :title="enr.numero_inscription">{{ enr.numero_inscription }}</td>
                      <td>{{ enr.filiere }}<span v-if="enr.parcours"> · {{ enr.parcours }}</span></td>
                      <td>{{ enr.classe_code }}</td>
                      <td>{{ enr.programme_code }}</td>
                      <td><StatusBadge :status="enr.statut" /></td>
                    </tr>
                  </tbody>
                </table>
              </div>
              <p v-else class="text-muted mb-0">Aucun historique d’inscription.</p>
            </div>
          </div>
        </section>

        <section v-else-if="activeModule === 'announcements'" class="sky-panel">
          <h2 class="h5">Annonces publiées</h2>
          <article v-for="announcement in announcements" :key="announcement.id" class="student-announcement py-3 border-bottom">
            <h3 class="h6 mb-1">{{ announcement.titre }}</h3>
            <p class="mb-1" style="white-space: pre-wrap">{{ announcement.contenu }}</p>
            <small class="text-muted">{{ announcement.departement ?? 'Annonce institutionnelle' }} · {{ new Date(announcement.date_publication).toLocaleString('fr-FR') }}</small>
          </article>
          <p v-if="!announcements.length" class="text-muted mb-0">Aucune annonce publiée actuellement.</p>
        </section>

        <section v-else-if="activeModule === 'timetable'" class="sky-panel">
          <h2 class="h5">Emploi du temps confirmé</h2>
          <p class="small text-muted">Seules les séances confirmées ou publiées sont affichées.</p>
          <div v-if="timetable.length" class="table-responsive">
            <table class="sky-table table table-sm align-middle">
              <thead><tr><th>Date</th><th>Horaire</th><th>Cours</th><th>Promotion</th><th>Salle</th><th>État</th></tr></thead>
              <tbody><tr v-for="session in timetable" :key="session.id">
                <td>{{ new Date(`${session.date_seance}T00:00:00`).toLocaleDateString('fr-FR') }}</td>
                <td>{{ session.heure_debut }}–{{ session.heure_fin }}</td>
                <td>{{ session.code_ec }} · {{ session.cours }}</td>
                <td>{{ session.promotion }}</td><td>{{ session.code_salle }} · {{ session.salle }}</td><td><StatusBadge :status="session.statut" /></td>
              </tr></tbody>
            </table>
          </div>
          <p v-else class="text-muted mb-0">Aucune séance confirmée ou publiée pour votre inscription active.</p>
        </section>

        <section v-else-if="activeModule === 'notifications'" class="sky-panel">
          <div class="mb-4">
            <h2 class="h5 mb-2">Notifications portail (actions, filtres et archives)</h2>
            <NotificationCenterPanel />
          </div>
          <hr class="my-3" />
          <div class="d-flex justify-content-between align-items-center flex-wrap gap-2 mb-3">
            <h2 class="h6 mb-0">Annonces et suivi des demandes</h2>
            <div class="d-flex flex-wrap gap-2">
              <div class="btn-group btn-group-sm" role="group" aria-label="Filtrer les notifications">
                <button
                  type="button"
                  class="btn"
                  :class="notificationFilter === 'ALL' ? 'btn-primary' : 'btn-outline-secondary'"
                  @click="notificationFilter = 'ALL'"
                >
                  Toutes ({{ notifications.length }})
                </button>
                <button
                  type="button"
                  class="btn"
                  :class="notificationFilter === 'UNREAD' ? 'btn-primary' : 'btn-outline-secondary'"
                  @click="notificationFilter = 'UNREAD'"
                >
                  Non lues ({{ notifications.filter((n) => n.statut !== 'LUE').length }})
                </button>
              </div>
              <button
                v-if="notifications.some((n) => n.statut !== 'LUE')"
                class="btn btn-sm btn-outline-primary"
                type="button"
                @click="markAllNotificationsRead"
              >
                Tout marquer comme lu
              </button>
            </div>
          </div>
          <article v-for="notification in filteredNotifications" :key="notification.id" class="d-flex justify-content-between align-items-start gap-3 py-3 border-bottom">
            <div>
              <strong>{{ notification.titre_annonce ?? notification.contenu }}</strong>
              <p v-if="notification.titre_annonce" class="small mb-1">{{ notification.contenu }}</p>
              <div class="small text-muted">{{ new Date(notification.date_creation).toLocaleString('fr-FR') }} · {{ notification.statut === 'LUE' ? 'Lue' : 'Non lue' }}</div>
            </div>
            <div class="d-flex gap-2 flex-shrink-0">
              <button
                v-if="notification.demande_id"
                class="btn btn-sm btn-outline-secondary"
                type="button"
                @click="openNotificationRequest(notification)"
              >
                Ouvrir la demande
              </button>
              <button v-if="notification.statut !== 'LUE'" class="btn btn-sm btn-outline-primary" type="button" @click="markNotificationRead(notification)">Marquer comme lue</button>
            </div>
          </article>
          <p v-if="!filteredNotifications.length" class="text-muted mb-0">Aucune notification à afficher.</p>
        </section>
  </SkyLearnLayout>
</template>
