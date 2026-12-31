<script setup lang="ts">
import { computed, onMounted, onUnmounted, reactive, ref, watch } from 'vue'
import { askConfirmation, askInput, watchFeedbackToast } from '../utils/feedback'
import NotificationCenterPanel from './NotificationCenterPanel.vue'
import StatusBadge from './ui/StatusBadge.vue'
import {
  departmentWorkflowApi,
  departmentAnnouncementApi,
  type AppealAssessment,
  type ArchivedDepartmentReportDetail,
  type ArchivedDepartmentReportSummary,
  type ArchivePeriod,
  type ArchiveType,
  type DepartmentArchiveItem,
  type DepartmentArchivesResponse,
  type DepartmentEvaluation,
  type DepartmentGradeEntry,
  type DepartmentProclamation,
  type DepartmentReport,
  type DepartmentRequest,
  type DepartmentSemester,
  type CurriculumModule,
  type GradeAppeal,
  type GradeCampaign,
  type GradeDeliberation,
  type RetakeSchedule,
  type GradeSubmission,
  type TeacherCorrectionAuthorization,
  type TeacherGradeSubmission,
  type PlannedSession,
  type PlanningReferences,
  type WorkflowReferences,
  type ManagedAnnouncement,
  type RequestAttachment,
  type RequestMessage,
  type RequestStatusHistory,
} from '../services/api'

type ModuleKey =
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

const props = defineProps<{ departmentId: string; departmentLabel?: string; activeModule: ModuleKey | null }>()
const emit = defineEmits<{
  'update:activeModule': [value: ModuleKey | null]
}>()

const modules: { key: ModuleKey; title: string }[] = [
  { key: 'campaigns', title: 'Campagnes de notes' },
  { key: 'evaluations', title: 'Évaluations & autorisations' },
  { key: 'grades', title: 'Consultation des notes' },
  { key: 'validation', title: 'Validation académique' },
  { key: 'deliberations', title: 'Délibérations' },
  { key: 'appeals', title: 'Réclamations étudiantes' },
  { key: 'retakes', title: 'Programmation des rattrapages' },
  { key: 'planning', title: 'Planification' },
  { key: 'announcements', title: 'Annonces départementales' },
  { key: 'requests', title: 'Demandes départementales' },
  { key: 'reports', title: 'Rapports' },
  { key: 'archives', title: 'Archives' },
  { key: 'notifications', title: 'Notifications' },
]

const activeModule = computed({
  get: () => props.activeModule,
  set: (value: ModuleKey | null) => emit('update:activeModule', value),
})
const loading = ref(false)
const saving = ref(false)
const error = ref('')
const notice = ref('')
const workflowLoadErrors = reactive<Record<string, string>>({})
const reportError = ref('')
const archivedReportsError = ref('')
watchFeedbackToast(error, 'error')
watchFeedbackToast(notice, 'success')
const gradePolicyOpen = ref(false)
const prepareDeliberationOpen = ref(false)
const coefficientsOpen = ref(false)
const selectedAppeal = ref<GradeAppeal | null>(null)
const proclamation = ref<DepartmentProclamation | null>(null)
const selectedProclamationStudent = ref<DepartmentProclamation['students'][number] | null>(null)
const proclamationSearch = ref('')
const loadingProclamation = ref(false)
const filteredProclamationStudents = computed(() => {
  if (!proclamation.value) return []
  const needle = proclamationSearch.value.trim().toLocaleLowerCase('fr')
  if (!needle) return proclamation.value.students
  return proclamation.value.students.filter((s) =>
    `${s.matricule} ${s.nom} ${s.prenoms}`.toLocaleLowerCase('fr').includes(needle),
  )
})
function studentModuleResult(
  student: DepartmentProclamation['students'][number],
  ueElementId: string,
) {
  return student.results.find((r) => r.ue_element_id === ueElementId) ?? null
}
async function openProclamation(deliberation: GradeDeliberation) {
  loadingProclamation.value = true
  selectedProclamationStudent.value = null
  prepareDeliberationOpen.value = false
  coefficientsOpen.value = false
  error.value = ''
  try {
    proclamation.value = await departmentWorkflowApi.proclamation(props.departmentId, deliberation.id)
    proclamationSearch.value = ''
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : 'Chargement de la proclamation impossible.'
  } finally {
    loadingProclamation.value = false
  }
}
function printProclamation() {
  if (typeof window !== 'undefined' && typeof window.print === 'function') {
    window.print()
  }
}
function exportProclamationCsv() {
  if (!proclamation.value) return
  const mods = proclamation.value.modules
  const headers = [
    'N°',
    'Matricule',
    'Nom',
    'Prénoms',
    ...mods.flatMap((m) => [`${m.code_ec} MCC`, `${m.code_ec} NEF`, `${m.code_ec} MOY`, `${m.code_ec} CRE`, `${m.code_ec} Obs`]),
    'Total Crédits',
    'Crédits obtenus',
    'Reste à obtenir',
    'Moyenne semestre',
  ]
  const rows = filteredProclamationStudents.value.map((st, idx) => [
    String(idx + 1),
    st.matricule,
    st.nom,
    st.prenoms,
    ...mods.flatMap((m) => {
      const r = studentModuleResult(st, m.ue_element_id)
      return [
        r?.mcc != null ? r.mcc.toFixed(2) : '',
        r?.nef != null ? r.nef.toFixed(2) : '',
        r?.moyenne != null ? r.moyenne.toFixed(2) : '',
        r ? String(r.credits_obtenus) : '',
        r?.statut_validation ?? '',
      ]
    }),
    String(st.credits_prevus),
    String(st.credits_obtenus),
    String(st.reste_credits),
    st.moyenne_semestre != null ? st.moyenne_semestre.toFixed(2) : '',
  ])
  const csv = [headers, ...rows].map((r) => r.map((c) => `"${String(c).replace(/"/g, '""')}"`).join(';')).join('\n')
  const blob = new Blob([`\uFEFF${csv}`], { type: 'text/csv;charset=utf-8;' })
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = `proclamation-${proclamation.value.deliberation.semestre}-${proclamation.value.deliberation.annee}.csv`
  link.click()
  URL.revokeObjectURL(url)
}
const gradeEntries = ref<DepartmentGradeEntry[]>([])
const loadingGrades = ref(false)
const gradeFilters = reactive({
  classCode: '',
  teacherId: '',
  evaluationId: '',
  status: '',
  query: '',
})
const gradeClassOptions = computed(() =>
  [...new Set(gradeEntries.value.map((g) => g.class_code))].sort(),
)
const gradeTeacherOptions = computed(() =>
  [...new Map(gradeEntries.value.map((g) => [g.teacher_id, { id: g.teacher_id, label: g.teacher }])).values()],
)
const gradeEvaluationOptions = computed(() =>
  [...new Map(gradeEntries.value.map((g) => [g.evaluation_id, { id: g.evaluation_id, label: `${g.course_code} · ${g.evaluation_label}` }])).values()],
)
const filteredGradeEntries = computed(() => {
  const q = gradeFilters.query.trim().toLowerCase()
  return gradeEntries.value.filter((entry) => {
    if (gradeFilters.classCode && entry.class_code !== gradeFilters.classCode) return false
    if (gradeFilters.teacherId && entry.teacher_id !== gradeFilters.teacherId) return false
    if (gradeFilters.evaluationId && entry.evaluation_id !== gradeFilters.evaluationId) return false
    if (gradeFilters.status && entry.statut_note !== gradeFilters.status) return false
    if (q) {
      const hay = `${entry.matricule} ${entry.nom} ${entry.prenoms} ${entry.course_code} ${entry.evaluation_label}`.toLowerCase()
      if (!hay.includes(q)) return false
    }
    return true
  })
})
const references = ref<WorkflowReferences | null>(null)
const campaigns = ref<GradeCampaign[]>([])
const evaluations = ref<DepartmentEvaluation[]>([])
const submissions = ref<GradeSubmission[]>([])
const teacherSubmissions = ref<TeacherGradeSubmission[]>([])
const correctionAuthorizations = ref<TeacherCorrectionAuthorization[]>([])
const planningReferences = ref<PlanningReferences | null>(null)
const sessions = ref<PlannedSession[]>([])
const announcements = ref<ManagedAnnouncement[]>([])
const requests = ref<DepartmentRequest[]>([])
const selectedRequest = ref<DepartmentRequest | null>(null)
const requestMessages = ref<RequestMessage[]>([])
const requestHistory = ref<RequestStatusHistory[]>([])
const requestAttachments = ref<RequestAttachment[]>([])
const requestMessage = ref('')
const requestMessageType = ref<'MESSAGE' | 'DEMANDE_COMPLEMENT'>('MESSAGE')
const requestFile = ref<File | null>(null)
const requestFileComment = ref('')
const report = ref<DepartmentReport | null>(null)
const loadingReport = ref(false)
const reportFilters = reactive<{ academicYearId: string; semesterId: string; filiereId: string }>({
  academicYearId: '',
  semesterId: '',
  filiereId: '',
})
const reportSectionTab = ref<'notes' | 'deliberations' | 'demandes'>('notes')
const reportViewMode = ref<'current' | 'archives'>('current')
const archivedReportsList = ref<ArchivedDepartmentReportSummary[]>([])
const loadingArchivedReports = ref(false)
const selectedArchivedReport = ref<ArchivedDepartmentReportDetail | null>(null)
const failedArchivedReportSummary = ref<ArchivedDepartmentReportSummary | null>(null)
const reportArchiveFilters = reactive<{
  academicYearId: string
  semesterId: string
  filiereId: string
  periode: ArchivePeriod
  dateDebut: string
  dateFin: string
  q: string
}>({
  academicYearId: '',
  semesterId: '',
  filiereId: '',
  periode: 'TOUTES',
  dateDebut: '',
  dateFin: '',
  q: '',
})
const displayedReport = computed<DepartmentReport | null>(() =>
  selectedArchivedReport.value ? selectedArchivedReport.value.report : report.value,
)
const reportExpectedGradeCount = computed(() =>
  (displayedReport.value?.courseProgress ?? []).reduce((total, row) => total + (row.expected_grades ?? 0), 0),
)
const reportDeliberatedStudentCount = computed(() =>
  (displayedReport.value?.deliberationsSummary ?? []).reduce((total, row) => total + (row.total_students ?? 0), 0),
)
const archivesData = ref<DepartmentArchivesResponse>({
  items: [],
  countsByType: { TOUS: 0, ANNONCE: 0, AUTORISATION: 0, CAMPAGNE: 0, IMPORT: 0, DEMANDE: 0 },
})
const loadingArchives = ref(false)
const archiveFilters = reactive<{
  type: ArchiveType
  periode: ArchivePeriod
  dateCible: 'ARCHIVAGE' | 'ACTION'
  dateDebut: string
  dateFin: string
  q: string
}>({
  type: 'TOUS',
  periode: 'TOUTES',
  dateCible: 'ACTION',
  dateDebut: '',
  dateFin: '',
  q: '',
})
const semesters = ref<DepartmentSemester[]>([])
const selectedSemesterId = ref('')
const curriculum = ref<CurriculumModule[]>([])
const coefficientValues = reactive<Record<string, number>>({})
const deliberations = ref<GradeDeliberation[]>([])
const gradeAppeals = ref<GradeAppeal[]>([])
const appealDecisionComments = reactive<Record<string, string>>({})
const appealAssessments = reactive<Record<string, AppealAssessment[]>>({})
const appealCorrections = reactive<Record<string, { noteId: string; correctedValue: number | null }>>({})
const correctionOpen = reactive<Record<string, boolean>>({})
const retakeSchedules = ref<RetakeSchedule[]>([])
const retakeYearId = ref('')
const retakeDate = ref('')
const departmentRetakeYears = computed(() => {
  const mappedYearIds = new Set(semesters.value.map((semester) => semester.annee_id))
  return (references.value?.academicYears ?? []).filter((year) => mappedYearIds.has(year.id))
})
const requestStatuses = reactive<Record<string, string>>({})
const appealDeadline = ref(defaultLocalDateTime(10))

const campaignForm = ref({
  label: '',
  academicYearId: '',
  opensAt: defaultLocalDateTime(0),
  closesAt: defaultLocalDateTime(30),
})
const evaluationForm = ref({
  assignmentId: '',
  typeId: '',
  title: '',
  date: defaultLocalDateTime(7),
  scale: 20,
  session: 'NORMALE',
})
const evaluationCreationMode = ref<'single' | 'course'>('single')
const evaluationTypesForSession = computed(() => {
  const types = references.value?.evaluationTypes ?? []
  return evaluationForm.value.session === 'RATTRAPAGE'
    ? types.filter((type) => type.categorie?.toUpperCase() === 'EXAMEN')
    : types
})
watch(() => evaluationForm.value.session, () => {
  if (!evaluationTypesForSession.value.some((type) => type.id === evaluationForm.value.typeId)) {
    evaluationForm.value.typeId = ''
  }
})
const importForm = ref({ campaignId: '', evaluationId: '' })
const correctionForm = ref({
  evaluationId: '',
  startsAt: defaultLocalDateTime(0),
  expiresAt: defaultLocalDateTime(2),
  reason: '',
})
function applyCampaignPreset(days: number) {
  campaignForm.value.opensAt = defaultLocalDateTime(0)
  campaignForm.value.closesAt = defaultLocalDateTime(days)
}
function applyCorrectionPreset(hours: number) {
  const now = new Date()
  const start = new Date(now.getTime() - now.getTimezoneOffset() * 60000)
  const end = new Date(now.getTime() + hours * 3600000 - now.getTimezoneOffset() * 60000)
  correctionForm.value.startsAt = start.toISOString().slice(0, 16)
  correctionForm.value.expiresAt = end.toISOString().slice(0, 16)
}
const pendingValidationCount = computed(() =>
  teacherSubmissions.value.filter((s) => s.statut === 'SOUMISE').length
  + submissions.value.filter((s) => ['SOUMISE', 'A_CORRIGER'].includes(s.statut)).length,
)
const openCampaignCount = computed(() =>
  campaigns.value.filter((c) => c.statut === 'OUVERTE').length,
)
const campaignCountKnown = computed(() => !loading.value && !workflowLoadErrors.campaigns)
const evaluationCountKnown = computed(() => !loading.value && !workflowLoadErrors.evaluations)
const validationCountKnown = computed(() => !loading.value && !workflowLoadErrors.submissions && !workflowLoadErrors.teacherSubmissions)
const importFile = ref<File | null>(null)
const departmentImportPreview = ref<Awaited<ReturnType<typeof departmentWorkflowApi.previewImportGrades>> | null>(null)
const previewingImport = ref(false)
const planningForm = ref({
  academicYearId: '',
  promotionId: '',
  teacherId: '',
  courseUnitId: '',
  roomId: '',
  timeSlotId: '',
  date: new Date().toISOString().slice(0, 10),
  sessionType: 'COURS',
})
const announcementForm = ref({ title: '', content: '', startsAt: defaultLocalDateTime(0), endsAt: '' })
const promotionsForYear = computed(() =>
  (planningReferences.value?.promotions ?? []).filter(
    (promotion) => !planningForm.value.academicYearId || promotion.annee_id === planningForm.value.academicYearId,
  ),
)

const moduleDataKeys: Record<ModuleKey, string[]> = {
  campaigns: ['references', 'campaigns', 'evaluations', 'submissions', 'teacherSubmissions'],
  evaluations: ['references', 'evaluations', 'correctionAuthorizations'],
  grades: ['grades'],
  validation: ['submissions', 'teacherSubmissions'],
  deliberations: ['semesters', 'deliberations', 'curriculum'],
  appeals: ['appeals'],
  retakes: ['references', 'semesters', 'retakeSchedules'],
  planning: ['planningReferences', 'sessions'],
  announcements: ['announcements'],
  requests: ['requests'],
  reports: [],
  archives: ['archives'],
  notifications: [],
}
const moduleDataLabels: Record<string, string> = {
  references: 'référentiels',
  campaigns: 'campagnes',
  evaluations: 'évaluations',
  submissions: 'imports de notes',
  planningReferences: 'options de planification',
  sessions: 'séances',
  requests: 'demandes',
  semesters: 'semestres',
  deliberations: 'délibérations',
  curriculum: 'maquette du semestre',
  appeals: 'réclamations',
  retakeSchedules: 'sessions de rattrapage',
  teacherSubmissions: 'soumissions des enseignants',
  correctionAuthorizations: 'autorisations de correction',
  announcements: 'annonces',
  grades: 'notes',
}
const activeModuleLoadError = computed(() => {
  if (!props.activeModule) return ''
  const failedLabels = (moduleDataKeys[props.activeModule] ?? [])
    .filter((key) => workflowLoadErrors[key])
    .map((key) => moduleDataLabels[key] ?? key)
  return failedLabels.length
    ? `Chargement incomplet : ${failedLabels.join(', ')}. Réessayez avec Actualiser.`
    : ''
})

function defaultLocalDateTime(daysFromNow: number) {
  const date = new Date()
  date.setDate(date.getDate() + daysFromNow)
  date.setMinutes(date.getMinutes() - date.getTimezoneOffset())
  return date.toISOString().slice(0, 16)
}

function toInstant(value: string) {
  return value ? new Date(value).toISOString() : ''
}

async function loadWorkflows() {
  if (!props.departmentId) return
  loading.value = true
  error.value = ''
  try {
    const results = await Promise.allSettled([
        departmentWorkflowApi.references(props.departmentId),
        departmentWorkflowApi.campaigns(props.departmentId),
        departmentWorkflowApi.evaluations(props.departmentId),
        departmentWorkflowApi.submissions(props.departmentId),
        departmentWorkflowApi.planningReferences(props.departmentId),
        departmentWorkflowApi.sessions(props.departmentId),
        departmentWorkflowApi.requests(props.departmentId),
        departmentWorkflowApi.semesters(props.departmentId),
        departmentWorkflowApi.deliberations(props.departmentId),
        departmentWorkflowApi.gradeAppeals(props.departmentId),
        departmentWorkflowApi.retakeSchedules(props.departmentId),
        departmentWorkflowApi.teacherSubmissions(props.departmentId),
        departmentWorkflowApi.correctionAuthorizations(props.departmentId),
        departmentAnnouncementApi.list(props.departmentId),
      ] as const)
    const capture = <T,>(key: string, result: PromiseSettledResult<T>): T | undefined => {
      if (result.status === 'fulfilled') {
        delete workflowLoadErrors[key]
        return result.value
      }
      workflowLoadErrors[key] = result.reason instanceof Error ? result.reason.message : 'Données indisponibles.'
      return undefined
    }
    const nextReferences = capture('references', results[0]!)
    const nextCampaigns = capture('campaigns', results[1]!)
    const nextEvaluations = capture('evaluations', results[2]!)
    const nextSubmissions = capture('submissions', results[3]!)
    const nextPlanningReferences = capture('planningReferences', results[4]!)
    const nextSessions = capture('sessions', results[5]!)
    const nextRequests = capture('requests', results[6]!)
    const nextSemesters = capture('semesters', results[7]!)
    const nextDeliberations = capture('deliberations', results[8]!)
    const nextAppeals = capture('appeals', results[9]!)
    const nextRetakeSchedules = capture('retakeSchedules', results[10]!)
    const nextTeacherSubmissions = capture('teacherSubmissions', results[11]!)
    const nextCorrectionAuthorizations = capture('correctionAuthorizations', results[12]!)
    const nextAnnouncements = capture('announcements', results[13]!)
    references.value = nextReferences ?? null
    campaigns.value = nextCampaigns ?? []
    evaluations.value = nextEvaluations ?? []
    submissions.value = nextSubmissions ?? []
    planningReferences.value = nextPlanningReferences ?? null
    sessions.value = nextSessions ?? []
    requests.value = nextRequests ?? []
    if (nextRequests) {
      for (const request of nextRequests) requestStatuses[request.id] = request.statut_courant
    }
    semesters.value = nextSemesters ?? []
    deliberations.value = nextDeliberations ?? []
    gradeAppeals.value = nextAppeals ?? []
    retakeSchedules.value = nextRetakeSchedules ?? []
    teacherSubmissions.value = nextTeacherSubmissions ?? []
    correctionAuthorizations.value = nextCorrectionAuthorizations ?? []
    announcements.value = nextAnnouncements ?? []
    if (!semesters.value.some((semester) => semester.id === selectedSemesterId.value)) {
      selectedSemesterId.value = semesters.value[0]?.id ?? ''
    }
    if (references.value && !campaignForm.value.academicYearId) {
      campaignForm.value.academicYearId = references.value.academicYears[0]?.id ?? ''
    }
    if (!references.value || !references.value.academicYears.some((year) => year.id === retakeYearId.value)) {
      retakeYearId.value = departmentRetakeYears.value[0]?.id ?? ''
    }
    if (planningReferences.value && !planningForm.value.academicYearId) {
      planningForm.value.academicYearId = planningReferences.value.academicYears[0]?.id ?? ''
    }
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : 'Impossible de charger les workflows.'
  } finally {
    loading.value = false
  }
}

async function loadCurriculum() {
  if (!props.departmentId || !selectedSemesterId.value) {
    curriculum.value = []
    delete workflowLoadErrors.curriculum
    return
  }
  try {
    const rows = await departmentWorkflowApi.curriculum(props.departmentId, selectedSemesterId.value)
    curriculum.value = rows
    delete workflowLoadErrors.curriculum
    for (const row of rows) {
      coefficientValues[row.ue_element_id] = row.coefficient ?? coefficientValues[row.ue_element_id] ?? 0
    }
  } catch (reason) {
    workflowLoadErrors.curriculum = reason instanceof Error ? reason.message : 'Chargement de la maquette impossible.'
  }
}

async function perform(action: () => Promise<unknown>, successMessage: string | ((result: unknown) => string)) {
  saving.value = true
  error.value = ''
  notice.value = ''
  try {
    const result = await action()
    await loadWorkflows()
    notice.value = typeof successMessage === 'function' ? successMessage(result) : successMessage
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : 'L’opération a échoué.'
  } finally {
    saving.value = false
  }
}

function saveCoefficient(module: CurriculumModule) {
  const coefficient = coefficientValues[module.ue_element_id]
  if (coefficient == null || !Number.isFinite(coefficient) || coefficient <= 0) {
    error.value = 'Le coefficient doit être strictement positif.'
    return
  }
  void perform(
    () => departmentWorkflowApi.setCoefficient(props.departmentId, module.ue_element_id, coefficient),
    `Coefficient enregistré pour ${module.code_ec}.`,
  )
}

function calculateDeliberation() {
  if (!selectedSemesterId.value) {
    error.value = 'Choisissez un semestre.'
    return
  }
  void perform(
    () => departmentWorkflowApi.calculateDeliberation(
      props.departmentId,
      selectedSemesterId.value,
      toInstant(appealDeadline.value),
    ),
    'Calcul préparé. Vérifiez la délibération avant sa publication.',
  )
}

async function publishDeliberation(deliberation: GradeDeliberation) {
  const confirmed = await askConfirmation({
    title: 'Publier les résultats',
    message: `Confirmer la publication des résultats de ${deliberation.semestre_libelle} ? Ils deviendront visibles dans l’espace étudiant.`,
    confirmLabel: 'Publier',
    tone: 'warning',
  })
  if (!confirmed) return
  void perform(
    () => departmentWorkflowApi.publishDeliberation(props.departmentId, deliberation.id),
    `Résultats de ${deliberation.semestre_libelle} publiés. Ils sont désormais visibles dans l’espace étudiant.`,
  )
}

function decideGradeAppeal(appeal: GradeAppeal, decision: 'ACCEPTER' | 'REJETER') {
  const comment = appealDecisionComments[appeal.id]?.trim()
  if (!comment) {
    error.value = 'Un commentaire de décision est obligatoire.'
    return
  }
  let correction: { noteId: string; correctedValue: number } | undefined
  if (decision === 'ACCEPTER') {
    const form = appealCorrections[appeal.id]
    const assessment = appealAssessments[appeal.id]?.find((item) => item.note_id === form?.noteId)
    if (!form || !assessment || form.correctedValue == null || !Number.isFinite(form.correctedValue)) {
      error.value = 'Choisissez l’évaluation et saisissez la note corrigée.'
      return
    }
    if (form.correctedValue < 0 || form.correctedValue > assessment.bareme || form.correctedValue === assessment.note_actuelle) {
      error.value = `La nouvelle note doit être différente de la note actuelle et comprise entre 0 et ${assessment.bareme}.`
      return
    }
    correction = { noteId: form.noteId, correctedValue: form.correctedValue }
  }
  void perform(
    () => departmentWorkflowApi.decideGradeAppeal(props.departmentId, appeal.id, decision, comment, correction),
    decision === 'ACCEPTER' ? 'Réclamation acceptée et décision historisée.' : 'Réclamation rejetée et décision historisée.',
  )
}

async function prepareAppealCorrection(appeal: GradeAppeal) {
  if (correctionOpen[appeal.id]) {
    correctionOpen[appeal.id] = false
    return
  }
  error.value = ''
  try {
    if (!appealAssessments[appeal.id]) {
      appealAssessments[appeal.id] = await departmentWorkflowApi.appealAssessments(props.departmentId, appeal.id)
    }
    const firstAssessment = appealAssessments[appeal.id]?.[0]
    if (!firstAssessment) {
      error.value = 'Aucune note d’évaluation validée ne peut être corrigée pour ce résultat.'
      return
    }
    appealCorrections[appeal.id] ??= { noteId: firstAssessment.note_id, correctedValue: null }
    correctionOpen[appeal.id] = true
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : 'Chargement des évaluations impossible.'
  }
}

function appealCorrection(appealId: string) {
  return appealCorrections[appealId] ??= { noteId: '', correctedValue: null }
}

function selectedAppealScale(appealId: string) {
  const correction = appealCorrection(appealId)
  return appealAssessments[appealId]?.find((item) => item.note_id === correction.noteId)?.bareme
}

function setRetakeSchedule() {
  if (!retakeYearId.value || !retakeDate.value) {
    error.value = 'Choisissez une année académique et une date de rattrapage.'
    return
  }
  void perform(
    () => departmentWorkflowApi.setRetakeSchedule(
      props.departmentId, retakeYearId.value, toInstant(retakeDate.value),
    ),
    'Session de rattrapage programmée après les deux semestres.',
  )
}

async function downloadAppealAttachment(appeal: GradeAppeal) {
  if (!appeal.piece_id || !appeal.piece_name) return
  try {
    await departmentWorkflowApi.downloadAppealAttachment(
      props.departmentId, appeal.id, appeal.piece_id, appeal.piece_name,
    )
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : 'Téléchargement impossible.'
  }
}

function createCampaign() {
  if (!campaignForm.value.academicYearId) {
    error.value = 'Aucune année académique n’est configurée.'
    return
  }
  const label = campaignForm.value.label.trim()
  void perform(
    () => departmentWorkflowApi.createCampaign(props.departmentId, {
      ...campaignForm.value,
      label,
      opensAt: toInstant(campaignForm.value.opensAt),
      closesAt: toInstant(campaignForm.value.closesAt),
    }),
    `Campagne « ${label} » créée; ouvrez-la depuis la liste pour accepter les dépôts.`,
  )
}

const campaignDetailTarget = ref<GradeCampaign | null>(null)
const editingCampaign = ref<GradeCampaign | null>(null)
const campaignEditForm = ref({ label: '', academicYearId: '', opensAt: '', closesAt: '' })

function toLocalInputValue(iso: string) {
  if (!iso) return ''
  const d = new Date(iso)
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}`
}

function startEditCampaign(campaign: GradeCampaign) {
  editingCampaign.value = campaign
  campaignEditForm.value = {
    label: campaign.libelle,
    academicYearId: campaign.annee_id,
    opensAt: toLocalInputValue(campaign.date_ouverture),
    closesAt: toLocalInputValue(campaign.date_fermeture),
  }
}

async function saveCampaignEdit() {
  if (!editingCampaign.value) return
  const target = editingCampaign.value
  if (target.statut === 'OUVERTE') {
    const confirmed = await askConfirmation({
      title: 'Modifier une campagne ouverte',
      message: `La campagne « ${target.libelle} » est actuellement ouverte. Confirmer la mise à jour de son intitulé ou de sa date de clôture ?`,
      confirmLabel: 'Mettre à jour',
      tone: 'warning',
    })
    if (!confirmed) return
  }
  const nextLabel = campaignEditForm.value.label.trim()
  await perform(
    () => departmentWorkflowApi.updateCampaign(props.departmentId, target.id, {
      label: nextLabel,
      academicYearId: campaignEditForm.value.academicYearId,
      opensAt: toInstant(campaignEditForm.value.opensAt),
      closesAt: toInstant(campaignEditForm.value.closesAt),
    }),
    `Campagne « ${nextLabel} » mise à jour.`,
  )
  editingCampaign.value = null
}

async function toggleCampaignStatus(campaign: GradeCampaign, nextStatus: 'OUVERTE' | 'FERMEE') {
  if (nextStatus === 'FERMEE') {
    const confirmed = await askConfirmation({
      title: 'Clôturer la campagne',
      message: `Clôturer la campagne « ${campaign.libelle} » ? Les dépôts de notes seront fermés (des autorisations exceptionnelles ciblées resteront possibles).`,
      confirmLabel: 'Fermer la campagne',
      tone: 'danger',
    })
    if (!confirmed) return
  }
  await perform(
    () => departmentWorkflowApi.changeCampaignStatus(props.departmentId, campaign.id, nextStatus),
    nextStatus === 'OUVERTE'
      ? `Campagne « ${campaign.libelle} » ouverte.`
      : `Campagne « ${campaign.libelle} » fermée.`,
  )
}

function createEvaluation() {
  if (!references.value?.teachingAssignments.length) {
    error.value = 'Aucune affectation pédagogique active n’est disponible.'
    return
  }
  if (!evaluationTypesForSession.value.length) {
    error.value = evaluationForm.value.session === 'RATTRAPAGE'
      ? 'Aucun type d’évaluation de catégorie Examen n’est disponible.'
      : 'Aucun type d’évaluation n’est disponible.'
    return
  }
  void perform(
    () => departmentWorkflowApi.createEvaluation(props.departmentId, {
      ...evaluationForm.value,
      date: toInstant(evaluationForm.value.date),
    }),
    'Évaluation enregistrée en brouillon.',
  )
}

function launchCourseEvaluationBundle() {
  if (!evaluationForm.value.assignmentId) {
    error.value = 'Choisissez d’abord un cours et un enseignant.'
    return
  }
  void perform(
    () =>
      departmentWorkflowApi.createCourseEvaluationBundle(props.departmentId, {
        assignmentId: evaluationForm.value.assignmentId,
        date: toInstant(evaluationForm.value.date),
        session: evaluationForm.value.session === 'EXCEPTIONNELLE' ? 'NORMALE' : evaluationForm.value.session,
      }),
    (result) => {
      const counts = result as { created?: number; skipped?: number }
      const created = counts.created ?? 0
      const skipped = counts.skipped ?? 0
      if (!created) return 'Les évaluations demandées existent déjà.'
      const createdLabel = created === 1 ? '1 évaluation créée' : `${created} évaluations créées`
      const skippedLabel = skipped ? ` · ${skipped} déjà présente(s)` : ''
      return `${createdLabel}${skippedLabel}.`
    },
  )
}

function selectEvaluationCreationMode(mode: 'single' | 'course') {
  evaluationCreationMode.value = mode
  if (mode === 'course' && evaluationForm.value.session === 'EXCEPTIONNELLE') {
    evaluationForm.value.session = 'NORMALE'
  }
}

function createSelectedEvaluation() {
  if (evaluationCreationMode.value === 'course') launchCourseEvaluationBundle()
  else createEvaluation()
}

async function downloadEvaluationTemplate() {
  if (!importForm.value.evaluationId) return
  error.value = ''
  try {
    await departmentWorkflowApi.downloadEvaluationTemplate(props.departmentId, importForm.value.evaluationId)
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : 'Téléchargement du modèle impossible.'
  }
}

async function setSelectedFile(event: Event) {
  importFile.value = (event.target as HTMLInputElement).files?.[0] ?? null
  departmentImportPreview.value = null
  if (!importFile.value || !importForm.value.evaluationId) return
  previewingImport.value = true
  error.value = ''
  try {
    departmentImportPreview.value = await departmentWorkflowApi.previewImportGrades(
      props.departmentId,
      importForm.value.evaluationId,
      importFile.value,
    )
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : 'Analyse du fichier impossible.'
  } finally {
    previewingImport.value = false
  }
}

function uploadGrades() {
  if (!importFile.value || !importForm.value.campaignId || !importForm.value.evaluationId) {
    error.value = 'Choisissez une campagne ouverte, une évaluation et un fichier CSV.'
    return
  }
  const selectedFile = importFile.value
  void perform(
    async () => {
      await departmentWorkflowApi.importGrades(
        props.departmentId,
        importForm.value.evaluationId,
        importForm.value.campaignId,
        selectedFile,
      )
      importFile.value = null
      departmentImportPreview.value = null
    },
    'Fichier traité. La soumission attend la validation académique.',
  )
}

async function decideSubmission(submission: GradeSubmission, decision: 'VALIDER' | 'REJETER') {
  let comment = ''
  if (decision === 'REJETER') {
    const prompted = await askInput({
      title: 'Rejeter la soumission de notes',
      message: 'Indiquez le motif du rejet afin d’orienter la correction du dépôt.',
      label: 'Motif du rejet (obligatoire)',
      placeholder: 'Ex. Colonnes incomplètes ou notes hors barème',
      confirmLabel: 'Confirmer le rejet',
      tone: 'danger',
      required: true,
    })
    if (!prompted?.trim()) return
    comment = prompted.trim()
  }
  await perform(
    () => departmentWorkflowApi.decideSubmission(props.departmentId, submission.id, decision, comment),
    decision === 'VALIDER' ? 'Soumission validée et historisée.' : 'Soumission rejetée et historisée.',
  )
}

async function decideTeacherGradeSubmission(submission: TeacherGradeSubmission, decision: 'VALIDER' | 'RETOURNER') {
  let comment = ''
  if (decision === 'RETOURNER') {
    const prompted = await askInput({
      title: 'Retourner la soumission à l’enseignant',
      message: 'Précisez les corrections attendues avant une nouvelle soumission.',
      label: 'Motif du retour (obligatoire)',
      placeholder: 'Ex. Vérifier les absences justifiées sur le groupe 1',
      confirmLabel: 'Retourner les notes',
      tone: 'warning',
      required: true,
    })
    if (!prompted?.trim()) return
    comment = prompted.trim()
  }
  await perform(
    () => departmentWorkflowApi.decideTeacherSubmission(props.departmentId, submission.id, decision, comment),
    decision === 'VALIDER' ? 'Notes enseignant validées.' : 'Notes retournées à l’enseignant.',
  )
}

async function authorizeCorrection() {
  const evaluation = evaluations.value.find((item) => item.id === correctionForm.value.evaluationId)
  if (!evaluation) {
    error.value = 'Choisissez une évaluation.'
    return
  }
  const reason = correctionForm.value.reason.trim()
  const confirmed = await askConfirmation({
    title: 'Confirmer l’accès exceptionnel',
    message: `Accorder un accès exceptionnel à ${evaluation.teacher} pour ${evaluation.course_code} · ${evaluation.libelle} (motif : ${reason}) ?`,
    confirmLabel: 'Accorder l’accès',
    tone: 'warning',
  })
  if (!confirmed) return
  void perform(
    () => departmentWorkflowApi.authorizeTeacherCorrection(props.departmentId, {
      teacherId: evaluation.teacher_id,
      evaluationId: evaluation.id,
      startsAt: toInstant(correctionForm.value.startsAt),
      expiresAt: toInstant(correctionForm.value.expiresAt),
      reason,
    }),
    `Accès exceptionnel accordé à ${evaluation.teacher} pour ${evaluation.course_code} · ${evaluation.libelle}.`,
  )
}

async function closeCorrection(authorization: TeacherCorrectionAuthorization) {
  const teacherFullName = `${authorization.teacher_first_names} ${authorization.teacher_last_name}`.trim()
  const confirmed = await askConfirmation({
    title: 'Fermer l’accès temporaire',
    message: `Fermer immédiatement l’accès temporaire de ${teacherFullName} pour ${authorization.course_code} · ${authorization.evaluation} ?`,
    confirmLabel: 'Fermer maintenant',
    tone: 'danger',
  })
  if (!confirmed) return
  void perform(
    () => departmentWorkflowApi.closeTeacherCorrection(props.departmentId, authorization.id),
    `Accès temporaire fermé pour ${teacherFullName} (${authorization.course_code} · ${authorization.evaluation}).`,
  )
}

function createSession() {
  void perform(
    () => departmentWorkflowApi.createSession(props.departmentId, planningForm.value),
    'Séance planifiée.',
  )
}

function createAnnouncement() {
  if (announcementForm.value.endsAt && announcementForm.value.endsAt <= announcementForm.value.startsAt) {
    error.value = 'La fin de visibilité doit être postérieure au début.'
    return
  }
  void perform(
    () => departmentAnnouncementApi.create(props.departmentId, {
      ...announcementForm.value,
      title: announcementForm.value.title.trim(),
      content: announcementForm.value.content.trim(),
      startsAt: toInstant(announcementForm.value.startsAt),
      endsAt: announcementForm.value.endsAt ? toInstant(announcementForm.value.endsAt) : null,
    }),
    'Brouillon d’annonce créé.',
  )
}

async function publishAnnouncement(announcement: ManagedAnnouncement) {
  const confirmed = await askConfirmation({
    title: 'Publier l’annonce',
    message: `Publier l’annonce « ${announcement.titre} » auprès des étudiants du département ?`,
    confirmLabel: 'Publier',
    tone: 'primary',
  })
  if (!confirmed) return
  void perform(
    () => departmentAnnouncementApi.publish(props.departmentId, announcement.id),
    `Annonce « ${announcement.titre} » publiée et notifications générées pour les étudiants du département.`,
  )
}

async function closeAnnouncement(announcement: ManagedAnnouncement) {
  const confirmed = await askConfirmation({
    title: 'Clôturer l’annonce',
    message: `Clôturer l’annonce « ${announcement.titre} » ? Elle sera retirée de la liste étudiante.`,
    confirmLabel: 'Clôturer',
    tone: 'danger',
  })
  if (!confirmed) return
  void perform(
    () => departmentAnnouncementApi.close(props.departmentId, announcement.id),
    `Annonce « ${announcement.titre} » clôturée et retirée de la liste étudiante.`,
  )
}

function publishSession(session: PlannedSession, status: 'CONFIRMEE' | 'PUBLIEE') {
  void perform(
    () => departmentWorkflowApi.publishSession(props.departmentId, session.id, status),
    `Séance ${status.toLocaleLowerCase('fr')} et visible dans le portail étudiant.`,
  )
}

async function updateRequest(request: DepartmentRequest) {
  const nextStatus = requestStatuses[request.id]
  if (!nextStatus || nextStatus === request.statut_courant) return
  const reason = await askInput({
    title: 'Changer le statut de la demande',
    message: `Demande ${request.reference_unique} (« ${request.objet} ») → ${nextStatus}.`,
    label: 'Motif du changement de statut (obligatoire)',
    placeholder: 'Ex. Pièce justificative vérifiée',
    confirmLabel: 'Appliquer le statut',
    required: true,
  })
  if (!reason?.trim()) {
    requestStatuses[request.id] = request.statut_courant
    return
  }
  await perform(
    () => departmentWorkflowApi.changeRequestStatus(props.departmentId, request.id, nextStatus, reason.trim()),
    `Demande ${request.reference_unique} (« ${request.objet} ») passée à ${nextStatus}. Notification envoyée à l’étudiant.`,
  )
}

async function openRequestThread(request: DepartmentRequest) {
  selectedRequest.value = request
  error.value = ''
  try {
    ;[requestMessages.value, requestAttachments.value, requestHistory.value] = await Promise.all([
      departmentWorkflowApi.requestMessages(props.departmentId, request.id),
      departmentWorkflowApi.requestAttachments(props.departmentId, request.id),
      departmentWorkflowApi.requestHistory(props.departmentId, request.id),
    ])
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : 'Chargement de la conversation impossible.'
  }
}

function sendDepartmentMessage() {
  if (!selectedRequest.value) return
  void perform(async () => {
    await departmentWorkflowApi.sendRequestMessage(
      props.departmentId, selectedRequest.value!.id, requestMessage.value, requestMessageType.value,
    )
    requestMessage.value = ''
    ;[requestMessages.value, requestAttachments.value] = await Promise.all([
      departmentWorkflowApi.requestMessages(props.departmentId, selectedRequest.value!.id),
      departmentWorkflowApi.requestAttachments(props.departmentId, selectedRequest.value!.id),
    ])
  }, 'Message transmis au demandeur et notification créée.')
}

function setRequestFile(event: Event) {
  requestFile.value = (event.target as HTMLInputElement).files?.[0] ?? null
}

function uploadDepartmentRequestFile() {
  if (!selectedRequest.value || !requestFile.value) return
  const request = selectedRequest.value
  const file = requestFile.value
  void perform(async () => {
    await departmentWorkflowApi.uploadRequestAttachment(
      props.departmentId, request.id, file, requestFileComment.value,
    )
    requestFile.value = null
    requestFileComment.value = ''
    requestAttachments.value = await departmentWorkflowApi.requestAttachments(props.departmentId, request.id)
  }, 'Pièce jointe ajoutée et demandeur notifié.')
}

async function downloadDepartmentRequestFile(attachment: RequestAttachment) {
  if (!selectedRequest.value) return
  try {
    await departmentWorkflowApi.downloadRequestAttachment(
      props.departmentId, selectedRequest.value.id, attachment.id, attachment.nom_original,
    )
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : 'Téléchargement impossible.'
  }
}

const nextRequestStatuses: Record<string, string[]> = {
  SOUMISE: ['EN_COURS', 'EN_ATTENTE', 'ACCEPTEE', 'REFUSEE'],
  EN_COURS: ['EN_ATTENTE', 'ACCEPTEE', 'REFUSEE'],
  EN_ATTENTE: ['EN_COURS', 'ACCEPTEE', 'REFUSEE'],
  ACCEPTEE: ['CLOTUREE'],
  REFUSEE: ['CLOTUREE'],
}

function formatDate(value: string) {
  return new Intl.DateTimeFormat('fr-FR', { dateStyle: 'medium' }).format(new Date(value))
}

function formatDateTime(value: string) {
  return new Intl.DateTimeFormat('fr-FR', { dateStyle: 'short', timeStyle: 'short' }).format(new Date(value))
}

function isCampaignInWindow(campaign: GradeCampaign) {
  const now = Date.now()
  return now >= new Date(campaign.date_ouverture).getTime() && now <= new Date(campaign.date_fermeture).getTime()
}

function onKeydown(event: KeyboardEvent) {
  if (event.key !== 'Escape') return
  if (gradePolicyOpen.value) {
    gradePolicyOpen.value = false
    return
  }
  if (selectedAppeal.value) {
    selectedAppeal.value = null
  }
}

onMounted(() => {
  void loadWorkflows()
  document.addEventListener('keydown', onKeydown)
})
onUnmounted(() => {
  document.removeEventListener('keydown', onKeydown)
})
async function loadReport() {
  if (!props.departmentId || typeof departmentWorkflowApi.report !== 'function') return
  loadingReport.value = true
  reportError.value = ''
  report.value = null
  failedArchivedReportSummary.value = null
  try {
    report.value = await departmentWorkflowApi.report(props.departmentId, {
      academicYearId: reportFilters.academicYearId || undefined,
      semesterId: reportFilters.semesterId || undefined,
      filiereId: reportFilters.filiereId || undefined,
    })
  } catch (reason) {
    reportError.value = reason instanceof Error ? reason.message : 'Chargement du rapport impossible.'
  } finally {
    loadingReport.value = false
  }
}

async function loadArchivedReportsList() {
  if (!props.departmentId || typeof departmentWorkflowApi.archivedReports !== 'function') return
  loadingArchivedReports.value = true
  archivedReportsError.value = ''
  archivedReportsList.value = []
  try {
    archivedReportsList.value = await departmentWorkflowApi.archivedReports(props.departmentId, {
      academicYearId: reportArchiveFilters.academicYearId || undefined,
      semesterId: reportArchiveFilters.semesterId || undefined,
      filiereId: reportArchiveFilters.filiereId || undefined,
      periode: reportArchiveFilters.periode,
      dateDebut: reportArchiveFilters.periode === 'PERSONNALISEE' ? reportArchiveFilters.dateDebut : undefined,
      dateFin: reportArchiveFilters.periode === 'PERSONNALISEE' ? reportArchiveFilters.dateFin : undefined,
      q: reportArchiveFilters.q,
    })
  } catch (reason) {
    archivedReportsError.value = reason instanceof Error ? reason.message : 'Chargement des archives de rapports impossible.'
  } finally {
    loadingArchivedReports.value = false
  }
}

async function archiveCurrentReport() {
  const title = await askInput({
    title: 'Figer et archiver ce rapport',
    message: 'Un instantané daté et versionné de ce bilan sera conservé dans les archives des rapports.',
    label: 'Intitulé du rapport archivé',
    placeholder: 'Ex. Bilan Semestre 1 — 2026-2027',
    confirmLabel: 'Archiver ce rapport',
    cancelLabel: 'Annuler',
    required: true,
  })
  if (!title) return
  void perform(async () => {
    await departmentWorkflowApi.archiveReport(props.departmentId, {
      title,
      academicYearId: reportFilters.academicYearId || undefined,
      semesterId: reportFilters.semesterId || undefined,
      filiereId: reportFilters.filiereId || undefined,
    })
    await loadArchivedReportsList()
  }, 'Rapport figé et archivé avec succès.')
}

async function openArchivedReport(summary: ArchivedDepartmentReportSummary) {
  if (typeof departmentWorkflowApi.archivedReportDetail !== 'function') return
  loadingReport.value = true
  reportError.value = ''
  failedArchivedReportSummary.value = summary
  try {
    selectedArchivedReport.value = await departmentWorkflowApi.archivedReportDetail(props.departmentId, summary.id)
    failedArchivedReportSummary.value = null
    reportViewMode.value = 'current'
  } catch (reason) {
    reportError.value = reason instanceof Error ? reason.message : 'Chargement du rapport archivé impossible.'
  } finally {
    loadingReport.value = false
  }
}

async function retryReportLoad() {
  if (failedArchivedReportSummary.value) {
    await openArchivedReport(failedArchivedReportSummary.value)
    return
  }
  await loadReport()
}

function exportReportCsv() {
  const source = displayedReport.value
  if (!source) return
  const lines: string[] = [
    '\uFEFF#ENI_ABT_RAPPORT_DEPARTEMENT',
    `#departement=${source.department.code};genere_le=${source.generatedAt}`,
    'section;element;detail;indicateur_1;indicateur_2;taux_pourcent',
  ]
  for (const row of source.courseProgress ?? []) {
    lines.push(
      `AVANCEMENT_NOTES;"${row.code_ec} - ${row.course_title.replace(/"/g, '""')}";"${row.teacher_name}";${row.validated_grades};${row.expected_grades};${row.completion_rate}`,
    )
  }
  for (const row of source.deliberationsSummary ?? []) {
    lines.push(
      `DELIBERATION;"${row.academic_year} ${row.semester_label}";"${row.session_type} (${row.status})";${row.validated_students};${row.total_students};${row.success_rate}`,
    )
  }
  const req = source.requestsSummary
  if (req) {
    lines.push(`DEMANDES;Demandes étudiantes;Résolues / Total;${req.resolved};${req.total};${req.resolutionRate}`)
  }
  const blob = new Blob([lines.join('\n')], { type: 'text/csv;charset=utf-8;' })
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = `rapport-${source.department.code}.csv`
  a.click()
  URL.revokeObjectURL(url)
}

function printReport() {
  window.print()
}

async function loadDepartmentGrades() {
  if (!props.departmentId || typeof departmentWorkflowApi.grades !== 'function') return
  loadingGrades.value = true
  error.value = ''
  gradeEntries.value = []
  try {
    gradeEntries.value = await departmentWorkflowApi.grades(props.departmentId)
    delete workflowLoadErrors.grades
  } catch (reason) {
    workflowLoadErrors.grades = reason instanceof Error ? reason.message : 'Chargement des notes impossible.'
    error.value = workflowLoadErrors.grades
  } finally {
    loadingGrades.value = false
  }
}

async function loadArchives() {
  if (!props.departmentId || typeof departmentWorkflowApi.archives !== 'function') return
  loadingArchives.value = true
  error.value = ''
  archivesData.value = {
    items: [],
    countsByType: { TOUS: 0, ANNONCE: 0, AUTORISATION: 0, CAMPAGNE: 0, IMPORT: 0, DEMANDE: 0 },
  }
  try {
    archivesData.value = await departmentWorkflowApi.archives(props.departmentId, {
      type: archiveFilters.type,
      periode: archiveFilters.periode,
      dateCible: archiveFilters.dateCible,
      dateDebut: archiveFilters.periode === 'PERSONNALISEE' ? archiveFilters.dateDebut : undefined,
      dateFin: archiveFilters.periode === 'PERSONNALISEE' ? archiveFilters.dateFin : undefined,
      q: archiveFilters.q,
    })
    delete workflowLoadErrors.archives
  } catch (reason) {
    workflowLoadErrors.archives = reason instanceof Error ? reason.message : 'Chargement des archives impossible.'
    error.value = workflowLoadErrors.archives
  } finally {
    loadingArchives.value = false
  }
}

async function refreshActiveModule() {
  await loadWorkflows()
  if (props.activeModule === 'grades') await loadDepartmentGrades()
  if (props.activeModule === 'reports') {
    await Promise.all([loadReport(), loadArchivedReportsList()])
  }
  if (props.activeModule === 'archives') await loadArchives()
}

async function archiveElement(kind: Exclude<ArchiveType, 'TOUS'>, id: string, label: string) {
  const confirmed = await askConfirmation({
    title: 'Archiver cet élément',
    message: `« ${label} » sera retiré des listes actives et conservé dans les Archives du département.`,
    confirmLabel: 'Archiver',
    cancelLabel: 'Annuler',
    tone: 'warning',
  })
  if (!confirmed) return
  void perform(async () => {
    if (kind === 'CAMPAGNE') await departmentWorkflowApi.archiveCampaign(props.departmentId, id)
    else if (kind === 'AUTORISATION') await departmentWorkflowApi.archiveAuthorization(props.departmentId, id)
    else if (kind === 'IMPORT') await departmentWorkflowApi.archiveSubmission(props.departmentId, id)
    else if (kind === 'ANNONCE') await departmentWorkflowApi.archiveAnnouncement(props.departmentId, id)
    else if (kind === 'DEMANDE') await departmentWorkflowApi.archiveRequest(props.departmentId, id)
    if (activeModule.value === 'archives') await loadArchives()
  }, 'Élément déplacé vers les Archives.')
}

async function restoreArchivedItem(item: DepartmentArchiveItem) {
  const confirmed = await askConfirmation({
    title: 'Restaurer depuis les archives',
    message: `Réafficher « ${item.title} » dans les listes actives ?`,
    confirmLabel: 'Restaurer',
    cancelLabel: 'Annuler',
  })
  if (!confirmed) return
  void perform(async () => {
    if (item.type === 'CAMPAGNE') await departmentWorkflowApi.restoreCampaign(props.departmentId, item.id)
    else if (item.type === 'AUTORISATION') await departmentWorkflowApi.restoreAuthorization(props.departmentId, item.id)
    else if (item.type === 'IMPORT') await departmentWorkflowApi.restoreSubmission(props.departmentId, item.id)
    else if (item.type === 'ANNONCE') await departmentWorkflowApi.restoreAnnouncement(props.departmentId, item.id)
    else if (item.type === 'DEMANDE') await departmentWorkflowApi.restoreRequest(props.departmentId, item.id)
    await loadArchives()
  }, 'Élément restauré dans les listes actives.')
}

watch(() => props.departmentId, refreshActiveModule)
watch(() => props.activeModule, (nextModule) => {
  error.value = ''
  notice.value = ''
  selectedAppeal.value = null
  if (nextModule === 'grades') {
    void loadDepartmentGrades()
  } else if (nextModule === 'archives') {
    void loadArchives()
  } else if (nextModule === 'reports') {
    selectedArchivedReport.value = null
    reportViewMode.value = 'current'
    void loadReport()
    void loadArchivedReportsList()
  }
}, { immediate: true })
watch(selectedSemesterId, loadCurriculum)
</script>

<template>
  <section id="department-workflow-panel" class="department-workflows">
    <section v-if="activeModule" class="sky-panel workflow-content mt-3" aria-live="polite">
      <div class="d-flex justify-content-between align-items-start gap-2 mb-3 no-print">
        <div>
          <h1 class="title-1 mb-1">{{ modules.find((item) => item.key === activeModule)?.title }}</h1>
          <p class="small text-muted mb-0">{{ departmentLabel ?? report?.department.label ?? 'Département' }}</p>
        </div>
        <div class="d-flex flex-wrap gap-2">
          <button
            v-if="activeModule === 'campaigns'"
            class="btn btn-outline-primary btn-sm"
            type="button"
            @click="activeModule = 'evaluations'"
          >
            <i class="fas fa-file-signature me-1" aria-hidden="true" />Préparer les évaluations
          </button>
          <button
            v-if="activeModule === 'campaigns' || activeModule === 'evaluations'"
            class="btn btn-outline-secondary btn-sm"
            type="button"
            @click="activeModule = 'grades'"
          >
            <i class="fas fa-table me-1" aria-hidden="true" />Consulter les notes
          </button>
          <button
            v-if="activeModule === 'deliberations' || activeModule === 'appeals'"
            class="btn btn-outline-primary btn-sm"
            type="button"
            @click="activeModule = 'retakes'"
          >
            <i class="fas fa-calendar-plus me-1" aria-hidden="true" />Programmer les rattrapages
          </button>
          <button
            v-if="activeModule === 'deliberations' || activeModule === 'appeals' || activeModule === 'retakes'"
            class="btn btn-outline-secondary btn-sm"
            type="button"
            @click="gradePolicyOpen = true"
          >
            <i class="fas fa-info-circle me-1" aria-hidden="true" />Politique des notes
          </button>
          <button class="btn btn-light btn-sm" type="button" :disabled="loading || saving || loadingReport || loadingArchives" @click="refreshActiveModule">Actualiser</button>
        </div>
      </div>
      <p v-if="error" class="alert alert-danger py-2 small no-print" role="alert">{{ error }}</p>
      <p v-else-if="activeModuleLoadError" class="alert alert-warning py-2 small no-print" role="status">{{ activeModuleLoadError }}</p>
      <p v-if="notice" class="alert alert-success py-2 small no-print" role="status">{{ notice }}</p>
      <p v-if="loading" class="text-muted small no-print" role="status">Chargement des données…</p>

      <template v-if="activeModule === 'campaigns'">
        <div class="eni-step-strip mb-3" aria-label="État du circuit des notes">
          <span class="eni-step-pill" :class="campaignCountKnown && openCampaignCount ? 'is-done' : 'is-current'">
            1. Campagnes ouvertes : {{ campaignCountKnown ? openCampaignCount : '—' }}
          </span>
          <span class="eni-step-pill" :class="evaluationCountKnown && evaluations.length ? 'is-done' : ''">
            2. Évaluations : {{ evaluationCountKnown ? evaluations.length : '—' }}
          </span>
          <button
            type="button"
            class="eni-step-pill border-0"
            :class="validationCountKnown && pendingValidationCount ? 'is-current' : validationCountKnown ? 'is-done' : ''"
            @click="activeModule = 'validation'"
          >
            3. À valider : {{ validationCountKnown ? pendingValidationCount : '—' }} →
          </button>
        </div>
        <div class="row g-3">
          <div class="col-lg-5">
            <form class="workflow-form" @submit.prevent="createCampaign">
              <h3 class="h6">Créer une campagne de notes</h3>
              <label>Intitulé
                <input v-model="campaignForm.label" class="form-control form-control-sm" maxlength="160" required placeholder="Ex. Saisie du semestre 1" />
              </label>
              <label>Année académique
                <select v-model="campaignForm.academicYearId" class="form-select form-select-sm" required>
                  <option value="" disabled>Choisir une année</option>
                  <option v-for="year in references?.academicYears ?? []" :key="year.id" :value="year.id">{{ year.label }}</option>
                </select>
              </label>
              <div class="small text-muted">Début immédiat · durée</div>
              <div class="d-flex flex-wrap gap-1 mb-1">
                <button type="button" class="btn btn-outline-secondary btn-sm" @click="applyCampaignPreset(14)">
                  14 jours
                </button>
                <button type="button" class="btn btn-outline-secondary btn-sm" @click="applyCampaignPreset(30)">
                  30 jours
                </button>
              </div>
              <div class="row g-2">
                <label class="col-12">Ouverture
                  <input v-model="campaignForm.opensAt" class="form-control form-control-sm" type="datetime-local" required />
                </label>
                <label class="col-12">Clôture
                  <input v-model="campaignForm.closesAt" class="form-control form-control-sm" type="datetime-local" required />
                </label>
              </div>
              <button class="btn btn-primary btn-sm" type="submit" :disabled="saving || !references?.academicYears.length">
                {{ saving ? 'Enregistrement…' : 'Créer la campagne' }}
              </button>
              <p v-if="references && !references.academicYears.length" class="form-hint mb-0">Aucune année académique n’est configurée.</p>
            </form>

            <details class="workflow-form mt-3">
              <summary class="h6 mb-0">Importer les notes (CSV)</summary>
              <form class="d-grid gap-2 mt-3" @submit.prevent="uploadGrades">
              <div class="row g-2">
                <label class="col-md-6">Campagne ouverte
                  <select v-model="importForm.campaignId" class="form-select form-select-sm" required>
                    <option value="" disabled>Choisir une campagne</option>
                    <option v-for="campaign in campaigns.filter((item) => item.statut === 'OUVERTE')" :key="campaign.id" :value="campaign.id">{{ campaign.libelle }}</option>
                  </select>
                </label>
                <label class="col-md-6">Évaluation
                  <select v-model="importForm.evaluationId" class="form-select form-select-sm" required @change="departmentImportPreview = null">
                    <option value="" disabled>Choisir une évaluation</option>
                    <option v-for="evaluation in evaluations" :key="evaluation.id" :value="evaluation.id">{{ evaluation.course_code }} · {{ evaluation.libelle }}</option>
                  </select>
                </label>
              </div>
              <p v-if="!loading && !campaigns.some((item) => item.statut === 'OUVERTE') && !workflowLoadErrors.campaigns" class="form-hint mb-0">
                Ouvrez une campagne avant d’importer des notes.
              </p>
              <p v-if="!loading && !evaluations.length && !workflowLoadErrors.evaluations" class="form-hint mb-0">
                Créez une évaluation avant l’import.
              </p>
              <div class="d-flex flex-wrap gap-2">
                <button
                  class="btn btn-outline-secondary btn-sm"
                  type="button"
                  :disabled="!importForm.evaluationId"
                  @click="downloadEvaluationTemplate"
                >
                  <i class="fas fa-download me-1" aria-hidden="true" />Télécharger le modèle CSV
                </button>
              </div>
              <label>Fichier CSV (matricule ; note)
                <input class="form-control form-control-sm" type="file" accept=".csv,text/csv" required @change="setSelectedFile" />
              </label>
              <p class="form-hint mb-0">Barème : 20 points. Vérifiez l’aperçu avant l’envoi.</p>
              <p v-if="previewingImport" class="small text-muted mb-0">Analyse du fichier en cours…</p>
              <div v-if="departmentImportPreview" class="p-2 border rounded bg-light small">
                <div class="d-flex justify-content-between align-items-center mb-1">
                  <strong>Aperçu : {{ departmentImportPreview.validCount }} note(s) valide(s)</strong>
                  <button type="button" class="btn btn-sm btn-link p-0" @click="departmentImportPreview = null">Fermer</button>
                </div>
                <ul v-if="departmentImportPreview.blockingErrors.length" class="text-danger mb-1">
                  <li v-for="(err, idx) in departmentImportPreview.blockingErrors" :key="idx">Ligne {{ err.line }} : {{ err.message }}</li>
                </ul>
                <ul v-if="departmentImportPreview.warnings.length" class="text-warning mb-1">
                  <li v-for="(w, idx) in departmentImportPreview.warnings" :key="idx">Ligne {{ w.line }} : {{ w.message }}</li>
                </ul>
                <div v-if="departmentImportPreview.previewRows.length" class="table-responsive" style="max-height: 160px">
                  <table class="table table-sm mb-0">
                    <thead><tr><th>Matricule</th><th>Étudiant</th><th>Note</th></tr></thead>
                    <tbody>
                      <tr v-for="r in departmentImportPreview.previewRows" :key="r.matricule">
                        <td>{{ r.matricule }}</td>
                        <td>{{ r.nom }} {{ r.prenoms }}</td>
                        <td><strong>{{ r.score }}</strong></td>
                      </tr>
                    </tbody>
                  </table>
                </div>
              </div>
              <button
                class="btn btn-primary btn-sm"
                type="submit"
                :disabled="saving || !importForm.campaignId || !importForm.evaluationId || !importFile || (departmentImportPreview != null && (departmentImportPreview.blockingErrors.length > 0 || departmentImportPreview.validCount === 0))"
              >Importer les notes</button>
              </form>
            </details>
          </div>
          <div class="col-lg-7">
            <h3 class="h6">Campagnes</h3>
            <div class="table-responsive">
              <table class="sky-table table table-sm">
                <thead><tr><th>Campagne</th><th>Année</th><th>Période</th><th>État</th><th>Action</th></tr></thead>
                <tbody>
                  <tr v-for="campaign in campaigns" :key="campaign.id">
                    <td>{{ campaign.libelle }}</td><td>{{ campaign.annee }}</td>
                    <td>{{ formatDateTime(campaign.date_ouverture) }} – {{ formatDateTime(campaign.date_fermeture) }}</td>
                    <td><StatusBadge :status="campaign.statut" /></td>
                    <td class="text-nowrap">
                      <div class="d-flex flex-wrap gap-1">
                        <button
                          class="btn btn-sm btn-outline-secondary"
                          type="button"
                          @click="campaignDetailTarget = campaign"
                        >Détails</button>
                        <button
                          v-if="campaign.statut === 'PLANIFIEE' || campaign.statut === 'OUVERTE'"
                          class="btn btn-sm btn-outline-primary"
                          type="button"
                          :disabled="saving"
                          @click="startEditCampaign(campaign)"
                        >Modifier</button>
                        <button
                          v-if="campaign.statut === 'PLANIFIEE' && isCampaignInWindow(campaign)"
                          class="btn btn-sm btn-outline-primary"
                          type="button"
                          :disabled="saving"
                          @click="toggleCampaignStatus(campaign, 'OUVERTE')"
                        >Ouvrir</button>
                        <button
                          v-else-if="campaign.statut === 'OUVERTE'"
                          class="btn btn-sm btn-outline-danger"
                          type="button"
                          :disabled="saving"
                          @click="toggleCampaignStatus(campaign, 'FERMEE')"
                        >Fermer</button>
                        <button
                          v-else-if="campaign.statut === 'FERMEE'"
                          class="btn btn-sm btn-outline-secondary"
                          type="button"
                          :disabled="saving"
                          title="Déplacer vers les Archives"
                          @click="archiveElement('CAMPAGNE', campaign.id, campaign.libelle)"
                        ><i class="fas fa-archive me-1" aria-hidden="true" />Archiver</button>
                      </div>
                    </td>
                  </tr>
                  <tr v-if="!campaigns.length"><td colspan="5" class="text-center text-muted">{{ loading ? 'Chargement…' : workflowLoadErrors.campaigns ? 'Liste des campagnes indisponible. Actualisez pour réessayer.' : 'Aucune campagne.' }}</td></tr>
                </tbody>
              </table>
            </div>
          </div>
        </div>
      </template>

      <template v-else-if="activeModule === 'evaluations'">
        <div class="row g-3">
          <div class="col-lg-5">
            <form class="workflow-form" @submit.prevent="createSelectedEvaluation">
              <h3 class="h6">Préparer une évaluation</h3>
              <div class="d-flex flex-wrap gap-1 mb-2" role="group" aria-label="Mode de création">
                <button
                  type="button"
                  class="btn btn-sm"
                  :class="evaluationCreationMode === 'single' ? 'btn-primary' : 'btn-outline-secondary'"
                  :aria-pressed="evaluationCreationMode === 'single'"
                  @click="selectEvaluationCreationMode('single')"
                >Une évaluation</button>
                <button
                  type="button"
                  class="btn btn-sm"
                  :class="evaluationCreationMode === 'course' ? 'btn-primary' : 'btn-outline-secondary'"
                  :aria-pressed="evaluationCreationMode === 'course'"
                  @click="selectEvaluationCreationMode('course')"
                >Cours complet</button>
              </div>
              <label>Cours et enseignant
                <select v-model="evaluationForm.assignmentId" class="form-select form-select-sm" required>
                  <option value="" disabled>Choisir un cours et son enseignant</option>
                  <option v-for="assignment in references?.teachingAssignments ?? []" :key="assignment.id" :value="assignment.id">
                    {{ assignment.course_code }} · {{ assignment.teacher }}
                  </option>
                </select>
              </label>
              <label v-if="evaluationCreationMode === 'single'">Type
                <select v-model="evaluationForm.typeId" class="form-select form-select-sm" required>
                  <option value="" disabled>Choisir un type</option>
                  <option v-for="type in evaluationTypesForSession" :key="type.id" :value="type.id">{{ type.label }}</option>
                </select>
              </label>
              <label v-if="evaluationCreationMode === 'single'">Intitulé
                <input v-model="evaluationForm.title" class="form-control form-control-sm" maxlength="180" required />
              </label>
              <div class="row g-2">
                <label class="col-12 col-xxl-7">Date et heure
                  <input v-model="evaluationForm.date" class="form-control form-control-sm" type="datetime-local" required />
                </label>
                <label class="col-12 col-xxl-5">Barème fixe
                  <input class="form-control form-control-sm" type="text" value="20 points" readonly />
                </label>
              </div>
              <label>Session
                <select v-model="evaluationForm.session" class="form-select form-select-sm">
                  <option value="NORMALE">Normale</option>
                  <option value="RATTRAPAGE">Rattrapage</option>
                  <option v-if="evaluationCreationMode === 'single'" value="EXCEPTIONNELLE">Exceptionnelle</option>
                </select>
              </label>
              <p v-if="evaluationCreationMode === 'course' && evaluationForm.session === 'RATTRAPAGE'" class="form-hint mb-0">
                Crée une évaluation de rattrapage, selon le calendrier du département.
              </p>
              <p v-else-if="evaluationCreationMode === 'course'" class="form-hint mb-0">
                Crée un devoir, un examen et un TP si le cours en prévoit un.
              </p>
              <button
                class="btn btn-primary btn-sm"
                type="submit"
                :disabled="saving || !evaluationForm.assignmentId || !references?.teachingAssignments.length || (evaluationCreationMode === 'single' && (!evaluationTypesForSession.length || !evaluationForm.typeId || !evaluationForm.title.trim()))"
              >
                {{ evaluationCreationMode === 'course' ? evaluationForm.session === 'RATTRAPAGE' ? 'Créer le rattrapage' : 'Créer les évaluations du cours' : 'Créer l’évaluation' }}
              </button>
              <p v-if="references && !references.teachingAssignments.length" class="form-hint mb-0">Aucune affectation pédagogique active.</p>
              <p v-if="references && !evaluationTypesForSession.length && evaluationCreationMode === 'single'" class="form-hint mb-0">
                {{ evaluationForm.session === 'RATTRAPAGE' ? 'Aucun type de catégorie Examen n’est configuré.' : 'Aucun type d’évaluation n’est configuré.' }}
              </p>
              <p v-if="!references && workflowLoadErrors.references" class="form-hint mb-0">Les référentiels sont indisponibles.</p>
            </form>

            <details class="workflow-form mt-3">
              <summary class="h6 mb-0">Autoriser une correction</summary>
              <p class="form-hint mt-2">L’accès expire à la date choisie ou peut être fermé manuellement.</p>
              <form class="d-grid gap-2" @submit.prevent="authorizeCorrection">
                <label>Évaluation
                  <select v-model="correctionForm.evaluationId" class="form-select form-select-sm" required>
                    <option value="" disabled>Choisir l’évaluation et l’enseignant</option>
                    <option v-for="evaluation in evaluations" :key="evaluation.id" :value="evaluation.id">
                      {{ evaluation.course_code }} · {{ evaluation.libelle }} · {{ evaluation.teacher }}
                    </option>
                  </select>
                </label>
                <div class="d-flex flex-wrap gap-1 mb-1">
                  <button type="button" class="btn btn-outline-secondary btn-sm" @click="applyCorrectionPreset(24)">
                    Maintenant · 24h
                  </button>
                  <button type="button" class="btn btn-outline-secondary btn-sm" @click="applyCorrectionPreset(48)">
                    Maintenant · 48h
                  </button>
                  <button type="button" class="btn btn-outline-secondary btn-sm" @click="applyCorrectionPreset(168)">
                    Maintenant · 7 jours
                  </button>
                </div>
                <div class="row g-2">
                  <label class="col-12">Début
                    <input v-model="correctionForm.startsAt" class="form-control form-control-sm" type="datetime-local" required />
                  </label>
                  <label class="col-12">Fin
                    <input v-model="correctionForm.expiresAt" class="form-control form-control-sm" type="datetime-local" required />
                  </label>
                </div>
                <label>Motif
                  <textarea v-model="correctionForm.reason" class="form-control form-control-sm" maxlength="1000" required />
                </label>
                <button class="btn btn-primary btn-sm" type="submit" :disabled="saving || !evaluations.length">
                  Accorder l’accès
                </button>
                <p v-if="!loading && !evaluations.length && !workflowLoadErrors.evaluations" class="form-hint mb-0">
                  Créez une évaluation avant d’autoriser une correction.
                </p>
              </form>
            </details>
          </div>
          <div class="col-lg-7">
            <h3 class="h6">Évaluations du département</h3>
            <div class="table-responsive">
              <table class="sky-table table table-sm">
                <thead><tr><th>Cours / évaluation</th><th>Type</th><th>Enseignant</th><th>Barème</th><th>État</th></tr></thead>
                <tbody>
                  <tr v-for="evaluation in evaluations" :key="evaluation.id">
                    <td>{{ evaluation.course_code }} · {{ evaluation.libelle }}</td><td>{{ evaluation.type_evaluation }}</td>
                    <td>{{ evaluation.teacher }}</td><td>{{ evaluation.bareme }}</td><td><StatusBadge :status="evaluation.statut" /></td>
                  </tr>
                  <tr v-if="!evaluations.length"><td colspan="5" class="text-center text-muted">{{ loading ? 'Chargement…' : workflowLoadErrors.evaluations ? 'Liste des évaluations indisponible. Actualisez pour réessayer.' : 'Aucune évaluation.' }}</td></tr>
                </tbody>
              </table>
            </div>

            <h3 class="h6 mt-3">Autorisations de correction</h3>
            <div class="table-responsive">
              <table class="sky-table table table-sm">
                <thead><tr><th>Évaluation / enseignant</th><th>Motif</th><th>Période</th><th>État</th><th>Action</th></tr></thead>
                <tbody>
                  <tr v-for="access in correctionAuthorizations" :key="access.id">
                    <td>
                      {{ access.course_code }} · {{ access.evaluation }}
                      <br /><small>{{ access.teacher_first_names }} {{ access.teacher_last_name }} ({{ access.teacher_code }})</small>
                    </td>
                    <td>
                      <small>{{ access.motif }}</small>
                      <small v-if="access.author_login" class="d-block text-muted">Par : {{ access.author_login }}</small>
                    </td>
                    <td>{{ formatDateTime(access.date_debut) }} – {{ formatDateTime(access.date_expiration) }}</td>
                    <td><StatusBadge :status="access.status" /></td>
                    <td>
                      <button v-if="access.status === 'ACTIVE' || access.status === 'PLANIFIEE'" class="btn btn-sm btn-outline-danger" type="button" :disabled="saving" @click="closeCorrection(access)">
                        Fermer maintenant
                      </button>
                      <button
                        v-else
                        class="btn btn-sm btn-outline-secondary"
                        type="button"
                        :disabled="saving"
                        title="Déplacer vers les Archives"
                        @click="archiveElement('AUTORISATION', access.id, `${access.course_code} · ${access.evaluation}`)"
                      ><i class="fas fa-archive me-1" aria-hidden="true" />Archiver</button>
                    </td>
                  </tr>
                  <tr v-if="!correctionAuthorizations.length"><td colspan="5" class="text-center text-muted">{{ loading ? 'Chargement…' : workflowLoadErrors.correctionAuthorizations ? 'Autorisations indisponibles. Actualisez pour réessayer.' : 'Aucune autorisation temporaire.' }}</td></tr>
                </tbody>
              </table>
            </div>
          </div>
        </div>
      </template>

      <template v-else-if="activeModule === 'grades'">
        <div class="workflow-form mb-3">
          <div class="row g-2 align-items-end">
            <div class="col-md-3">
              <label>Recherche étudiant / cours
                <input v-model="gradeFilters.query" class="form-control form-control-sm" type="search" placeholder="Matricule, nom, EC…" />
              </label>
            </div>
            <div class="col-md-2">
              <label>Classe
                <select v-model="gradeFilters.classCode" class="form-select form-select-sm">
                  <option value="">Toutes</option>
                  <option v-for="c in gradeClassOptions" :key="c" :value="c">{{ c }}</option>
                </select>
              </label>
            </div>
            <div class="col-md-3">
              <label>Enseignant
                <select v-model="gradeFilters.teacherId" class="form-select form-select-sm">
                  <option value="">Tous</option>
                  <option v-for="t in gradeTeacherOptions" :key="t.id" :value="t.id">{{ t.label }}</option>
                </select>
              </label>
            </div>
            <div class="col-md-2">
              <label>Évaluation / devoir
                <select v-model="gradeFilters.evaluationId" class="form-select form-select-sm">
                  <option value="">Toutes</option>
                  <option v-for="ev in gradeEvaluationOptions" :key="ev.id" :value="ev.id">{{ ev.label }}</option>
                </select>
              </label>
            </div>
            <div class="col-md-2">
              <label>Statut
                <select v-model="gradeFilters.status" class="form-select form-select-sm">
                  <option value="">Tous</option>
                  <option value="BROUILLON">Brouillon</option>
                  <option value="SOUMISE">Soumise</option>
                  <option value="VALIDEE">Validée</option>
                </select>
              </label>
            </div>
          </div>
          <div class="d-flex justify-content-between align-items-center small text-muted mt-1">
            <span>{{ filteredGradeEntries.length }} note(s) affichée(s) sur {{ gradeEntries.length }}</span>
            <button
              v-if="gradeFilters.classCode || gradeFilters.teacherId || gradeFilters.evaluationId || gradeFilters.status || gradeFilters.query"
              type="button"
              class="btn btn-link btn-sm p-0"
              @click="gradeFilters.classCode = ''; gradeFilters.teacherId = ''; gradeFilters.evaluationId = ''; gradeFilters.status = ''; gradeFilters.query = ''"
            >
              Réinitialiser les filtres
            </button>
          </div>
        </div>
        <p v-if="loadingGrades" class="small text-muted" role="status">Chargement des notes…</p>
        <div class="table-responsive">
          <table class="sky-table table table-sm align-middle">
            <thead>
              <tr>
                <th>Étudiant</th>
                <th>Classe</th>
                <th>Évaluation / devoir</th>
                <th>Enseignant</th>
                <th>Note</th>
                <th>Statut</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="entry in filteredGradeEntries" :key="entry.id">
                <td>
                  <strong>{{ entry.nom }} {{ entry.prenoms }}</strong>
                  <div class="small text-muted">{{ entry.matricule }}</div>
                </td>
                <td>{{ entry.class_code }}</td>
                <td>
                  {{ entry.course_code }} · {{ entry.evaluation_label }}
                  <div class="small text-muted">{{ entry.evaluation_type }} ({{ entry.session }})</div>
                </td>
                <td>{{ entry.teacher }}</td>
                <td><strong>{{ entry.valeur }} / {{ entry.bareme }}</strong></td>
                <td><StatusBadge :status="entry.statut_note" /></td>
              </tr>
              <tr v-if="!filteredGradeEntries.length">
                <td colspan="6" class="text-center text-muted py-3">{{ workflowLoadErrors.grades ? 'Notes indisponibles. Actualisez pour réessayer.' : 'Aucune note enregistrée pour ces critères.' }}</td>
              </tr>
            </tbody>
          </table>
        </div>
      </template>

      <template v-else-if="activeModule === 'validation'">
        <p class="small text-muted">Validez ici les notes soumises par les enseignants ou importées par tableur avant de préparer une délibération.</p>
        <h3 class="h6">Soumissions directes des enseignants</h3>
        <div class="table-responsive mb-4">
          <table class="sky-table table table-sm">
            <thead><tr><th>Date</th><th>Cours / évaluation</th><th>Enseignant</th><th>Notes</th><th>État</th><th>Décision</th></tr></thead>
            <tbody>
              <tr v-for="submission in teacherSubmissions" :key="submission.id">
                <td>{{ formatDateTime(submission.date_soumission) }}</td>
                <td>{{ submission.course_code }} · {{ submission.evaluation }}</td>
                <td>{{ submission.teacher_first_names }} {{ submission.teacher_last_name }}</td>
                <td>{{ submission.lines }}</td>
                <td><StatusBadge :status="submission.statut" /><small v-if="submission.commentaire_decision" class="d-block">{{ submission.commentaire_decision }}</small></td>
                <td class="text-nowrap">
                  <button v-if="submission.statut === 'SOUMISE'" class="btn btn-sm btn-outline-success me-1" type="button" :disabled="saving" @click="decideTeacherGradeSubmission(submission, 'VALIDER')">Valider</button>
                  <button v-if="submission.statut === 'SOUMISE'" class="btn btn-sm btn-outline-danger" type="button" :disabled="saving" @click="decideTeacherGradeSubmission(submission, 'RETOURNER')">Retourner</button>
                  <span v-if="submission.statut !== 'SOUMISE'" class="small text-muted">Historisée</span>
                </td>
              </tr>
              <tr v-if="!teacherSubmissions.length"><td colspan="6" class="text-center text-muted">{{ workflowLoadErrors.teacherSubmissions ? 'Soumissions des enseignants indisponibles. Actualisez pour réessayer.' : 'Aucune soumission directe à examiner.' }}</td></tr>
            </tbody>
          </table>
        </div>
        <h3 class="h6">Imports par feuille de notes</h3>
        <div class="table-responsive">
          <table class="sky-table table table-sm">
            <thead><tr><th>Date</th><th>Campagne</th><th>Évaluation</th><th>Enseignant</th><th>Lignes valides</th><th>Erreurs</th><th>État</th><th>Décision</th></tr></thead>
            <tbody>
              <tr v-for="submission in submissions" :key="submission.id">
                <td>{{ formatDateTime(submission.date_depot) }}</td><td>{{ submission.campagne ?? '—' }}</td>
                <td>{{ submission.course_code }} · {{ submission.evaluation }}</td><td>{{ submission.teacher }}</td>
                <td>{{ submission.valid_lines }}/{{ submission.lines_read }}</td><td>{{ submission.error_lines }}</td><td><StatusBadge :status="submission.statut" /></td>
                <td class="text-nowrap">
                  <button
                    v-if="['SOUMISE', 'A_CORRIGER'].includes(submission.statut)"
                    class="btn btn-sm btn-outline-success me-1"
                    type="button"
                    :disabled="saving || submission.error_lines > 0"
                    :title="submission.error_lines > 0 ? 'Corrigez les lignes en erreur avant validation' : 'Valider cette soumission'"
                    @click="decideSubmission(submission, 'VALIDER')"
                  >Valider</button>
                  <button
                    v-if="['SOUMISE', 'A_CORRIGER'].includes(submission.statut)"
                    class="btn btn-sm btn-outline-danger"
                    type="button"
                    :disabled="saving"
                    @click="decideSubmission(submission, 'REJETER')"
                  >Rejeter</button>
                  <button
                    v-else
                    class="btn btn-sm btn-outline-secondary"
                    type="button"
                    :disabled="saving"
                    title="Déplacer vers les Archives"
                    @click="archiveElement('IMPORT', submission.id, `${submission.course_code} · ${submission.evaluation}`)"
                  ><i class="fas fa-archive me-1" aria-hidden="true" />Archiver</button>
                </td>
              </tr>
              <tr v-if="!submissions.length"><td colspan="8" class="text-center text-muted">{{ workflowLoadErrors.submissions ? 'Soumissions de notes indisponibles. Actualisez pour réessayer.' : 'Aucune soumission à examiner.' }}</td></tr>
            </tbody>
          </table>
        </div>
      </template>

      <template v-else-if="activeModule === 'deliberations'">
        <div class="d-flex flex-wrap justify-content-between align-items-center gap-2 mb-3 no-print">
          <p class="small text-muted mb-0">
            Consultez les délibérations effectuées ou préparez une nouvelle session pour un semestre.
          </p>
          <div class="d-flex flex-wrap gap-2">
            <button
              class="btn btn-primary btn-sm"
              type="button"
              @click="prepareDeliberationOpen = !prepareDeliberationOpen"
            >
              <i class="fas fa-calculator me-1" aria-hidden="true" />
              {{ prepareDeliberationOpen ? 'Masquer la préparation' : 'Préparer la délibération' }}
            </button>
            <button
              class="btn btn-outline-secondary btn-sm"
              type="button"
              @click="coefficientsOpen = !coefficientsOpen"
            >
              <i class="fas fa-sliders-h me-1" aria-hidden="true" />
              {{ coefficientsOpen ? 'Masquer les coefficients' : 'Coefficients de la maquette' }}
            </button>
            <button
              v-if="pendingValidationCount"
              class="btn btn-outline-warning btn-sm"
              type="button"
              @click="activeModule = 'validation'"
            >
              <i class="fas fa-check-double me-1" aria-hidden="true" />
              Valider les notes en attente ({{ pendingValidationCount }})
            </button>
          </div>
        </div>

        <form v-if="prepareDeliberationOpen" class="workflow-form mb-3 no-print" @submit.prevent="calculateDeliberation">
          <h3 class="h6">Préparer une nouvelle délibération</h3>
          <div class="row g-2 align-items-end">
            <div class="col-md-4">
              <label>Semestre
                <select v-model="selectedSemesterId" class="form-select form-select-sm">
                  <option value="" disabled>Choisir un semestre</option>
                  <option v-for="semester in semesters" :key="semester.id" :value="semester.id">
                    {{ semester.annee }} · {{ semester.libelle }}
                  </option>
                </select>
              </label>
            </div>
            <div class="col-md-4">
              <label>Date limite des réclamations
                <input v-model="appealDeadline" class="form-control form-control-sm" type="datetime-local" required />
              </label>
            </div>
            <div class="col-md-4">
              <button class="btn btn-primary btn-sm" type="submit" :disabled="saving || !selectedSemesterId">
                Calculer et préparer
              </button>
            </div>
          </div>
          <p class="form-hint mb-0">Le calcul est refusé si des coefficients ou notes d’évaluation validées manquent.</p>
        </form>

        <section v-if="coefficientsOpen" class="workflow-form mb-3 no-print">
          <h3 class="h6">Coefficients de la maquette</h3>
          <label class="mb-2" style="max-width: 320px">Semestre
            <select v-model="selectedSemesterId" class="form-select form-select-sm">
              <option value="" disabled>Choisir un semestre</option>
              <option v-for="semester in semesters" :key="semester.id" :value="semester.id">
                {{ semester.annee }} · {{ semester.libelle }}
              </option>
            </select>
          </label>
          <div v-if="curriculum.length" class="table-responsive">
            <table class="sky-table table table-sm align-middle mb-0">
              <thead><tr><th>Module</th><th>Crédits</th><th>Coefficient</th><th>Action</th></tr></thead>
              <tbody>
                <tr v-for="module in curriculum" :key="module.ue_element_id">
                  <td>{{ module.code_ec }} · {{ module.intitule }}</td>
                  <td>{{ module.credits }}</td>
                  <td>
                    <input
                      v-model.number="coefficientValues[module.ue_element_id]"
                      class="form-control form-control-sm"
                      type="number"
                      min="0.001"
                      step="0.001"
                      :aria-label="`Coefficient ${module.code_ec}`"
                    />
                  </td>
                  <td>
                    <button class="btn btn-sm btn-outline-primary" type="button" :disabled="saving" @click="saveCoefficient(module)">
                      Enregistrer
                    </button>
                  </td>
                </tr>
              </tbody>
            </table>
          </div>
          <p v-else class="small text-muted mb-0">{{ workflowLoadErrors.curriculum ? 'Maquette du semestre indisponible. Actualisez pour réessayer.' : 'Aucun module dans ce semestre.' }}</p>
        </section>

        <template v-if="proclamation && selectedProclamationStudent">
          <div class="d-flex flex-wrap justify-content-between align-items-center gap-2 mb-3 no-print">
            <button class="btn btn-outline-secondary btn-sm" type="button" @click="selectedProclamationStudent = null">
              ← Retour à la proclamation globale
            </button>
            <button class="btn btn-primary btn-sm" type="button" @click="printProclamation">
              <i class="fas fa-print me-1" aria-hidden="true" />Imprimer le relevé / PDF
            </button>
          </div>

          <div class="eni-printable-sheet">
          <div class="eni-official-sheet-header">
            <div class="d-flex justify-content-between align-items-start flex-wrap gap-2">
              <div>
                <div class="small fw-semibold text-uppercase text-muted">
                  École Nationale d’Ingénieurs Abderhamane Baba Touré — ENI-ABT · Direction Générale
                </div>
                <h3 class="h5 mb-1 mt-1">
                  Relevé de notes individuel — {{ proclamation.deliberation.annee }}
                </h3>
                <div class="small text-muted">
                  D.E.R. {{ proclamation.deliberation.departement }} · {{ proclamation.deliberation.semestre_libelle }} ({{ proclamation.deliberation.semestre }})
                </div>
              </div>
              <StatusBadge :status="proclamation.deliberation.statut" />
            </div>
            <div class="mt-3 pt-2 border-top d-flex flex-wrap gap-4 small">
              <div><span class="text-muted">Étudiant :</span> <strong>{{ selectedProclamationStudent.nom }} {{ selectedProclamationStudent.prenoms }}</strong></div>
              <div><span class="text-muted">Matricule :</span> <strong class="eni-ref-code">{{ selectedProclamationStudent.matricule }}</strong></div>
              <div><span class="text-muted">Décision semestre :</span> <StatusBadge :status="selectedProclamationStudent.statut" /></div>
            </div>
          </div>

          <div class="eni-kpi-grid mb-3">
            <article class="eni-kpi-card">
              <div class="eni-kpi-label">Moyenne du semestre</div>
              <div class="eni-kpi-value">
                {{ selectedProclamationStudent.moyenne_semestre != null ? selectedProclamationStudent.moyenne_semestre.toFixed(2) : '—' }}
                <span class="fs-6 fw-normal text-muted">/ 20</span>
              </div>
            </article>
            <article class="eni-kpi-card is-gold">
              <div class="eni-kpi-label">Crédits obtenus</div>
              <div class="eni-kpi-value">{{ selectedProclamationStudent.credits_obtenus }} / {{ selectedProclamationStudent.credits_prevus }}</div>
            </article>
            <article class="eni-kpi-card is-success">
              <div class="eni-kpi-label">Reste à obtenir</div>
              <div class="eni-kpi-value">{{ selectedProclamationStudent.reste_credits }}</div>
            </article>
          </div>

          <div class="table-responsive">
            <table class="sky-table table table-sm table-bordered align-middle mb-0">
              <thead>
                <tr>
                  <th>UE</th>
                  <th>Module (EC)</th>
                  <th class="text-center">MCC</th>
                  <th class="text-center">NEF</th>
                  <th class="text-center">Moyenne / 20</th>
                  <th class="text-center">Coeff.</th>
                  <th class="text-center">Crédits</th>
                  <th class="text-center">Observation</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="mod in proclamation.modules" :key="mod.ue_element_id">
                  <td>
                    <strong>{{ mod.code_ue }}</strong>
                    <div class="small text-muted">{{ mod.ue_intitule }}</div>
                  </td>
                  <td>{{ mod.code_ec }} · {{ mod.ec_intitule }}</td>
                  <td class="text-center">{{ studentModuleResult(selectedProclamationStudent, mod.ue_element_id)?.mcc?.toFixed(2) ?? '—' }}</td>
                  <td class="text-center">{{ studentModuleResult(selectedProclamationStudent, mod.ue_element_id)?.nef?.toFixed(2) ?? '—' }}</td>
                  <td class="text-center fw-bold">{{ studentModuleResult(selectedProclamationStudent, mod.ue_element_id)?.moyenne?.toFixed(2) ?? '—' }}</td>
                  <td class="text-center">{{ mod.coefficient }}</td>
                  <td class="text-center">
                    {{ studentModuleResult(selectedProclamationStudent, mod.ue_element_id)?.credits_obtenus ?? 0 }} / {{ mod.credits_prevus }}
                  </td>
                  <td class="text-center">
                    <StatusBadge
                      v-if="studentModuleResult(selectedProclamationStudent, mod.ue_element_id)"
                      :status="studentModuleResult(selectedProclamationStudent, mod.ue_element_id)!.statut_validation"
                    />
                    <span v-else>—</span>
                  </td>
                </tr>
              </tbody>
            </table>
          </div>

          <div class="eni-official-sheet-footer">
            <div class="text-end small">
              <div>Bamako, le {{ new Date().toLocaleDateString('fr-FR') }}</div>
              <div class="fw-semibold mt-1">Le Chef de D.E.R. {{ proclamation.deliberation.departement_code }}</div>
            </div>
          </div>
          </div>
        </template>

        <template v-else-if="proclamation">
          <div class="d-flex flex-wrap justify-content-between align-items-center gap-2 mb-3 no-print">
            <button class="btn btn-outline-secondary btn-sm" type="button" @click="proclamation = null">
              ← Retour aux délibérations
            </button>
            <div class="d-flex flex-wrap gap-2">
              <input
                v-model="proclamationSearch"
                type="search"
                class="form-control form-control-sm"
                style="width: 220px"
                placeholder="Filtrer par matricule ou nom…"
                aria-label="Filtrer les étudiants"
              />
              <button class="btn btn-outline-secondary btn-sm" type="button" @click="exportProclamationCsv">
                <i class="fas fa-file-csv me-1" aria-hidden="true" />Exporter CSV
              </button>
              <button class="btn btn-primary btn-sm" type="button" @click="printProclamation">
                <i class="fas fa-print me-1" aria-hidden="true" />Imprimer / PDF
              </button>
            </div>
          </div>

          <div class="eni-printable-sheet">
          <div class="eni-official-sheet-header">
            <div class="d-flex justify-content-between align-items-start flex-wrap gap-2">
              <div>
                <div class="small fw-semibold text-uppercase text-muted">
                  École Nationale d’Ingénieurs Abderhamane Baba Touré — ENI-ABT · Direction Générale
                </div>
                <h3 class="h5 mb-1 mt-1">
                  Proclamation globale des résultats — {{ proclamation.deliberation.annee }}
                </h3>
                <div class="small text-muted">
                  D.E.R. {{ proclamation.deliberation.departement }} · {{ proclamation.deliberation.semestre_libelle }} ({{ proclamation.deliberation.semestre }})
                </div>
              </div>
              <StatusBadge :status="proclamation.deliberation.statut" />
            </div>
          </div>

          <div v-if="filteredProclamationStudents.length" class="table-responsive">
            <table class="sky-table table table-sm table-bordered align-middle mb-0">
              <thead>
                <tr>
                  <th rowspan="2">N°</th>
                  <th rowspan="2">Matricule &amp; Étudiant</th>
                  <th v-for="mod in proclamation.modules" :key="mod.ue_element_id" colspan="5" class="text-center">
                    <div>{{ mod.code_ue }} · {{ mod.code_ec }}</div>
                    <div class="fw-normal text-lowercase" style="font-size: 0.7rem">{{ mod.ec_intitule }}</div>
                  </th>
                  <th rowspan="2" class="text-center">Total crédits</th>
                  <th rowspan="2" class="text-center">Crédits obtenus</th>
                  <th rowspan="2" class="text-center">Reste</th>
                  <th rowspan="2" class="text-center">Moyenne</th>
                  <th rowspan="2" class="text-center no-print">Relevé</th>
                </tr>
                <tr>
                  <template v-for="mod in proclamation.modules" :key="`${mod.ue_element_id}-sub`">
                    <th class="text-center">MCC</th>
                    <th class="text-center">NEF</th>
                    <th class="text-center">MOY</th>
                    <th class="text-center">CRE</th>
                    <th class="text-center">Obs.</th>
                  </template>
                </tr>
              </thead>
              <tbody>
                <tr v-for="(st, idx) in filteredProclamationStudents" :key="st.inscription_id">
                  <td>{{ idx + 1 }}</td>
                  <td class="text-nowrap">
                    <div class="fw-semibold">{{ st.nom }} {{ st.prenoms }}</div>
                    <div class="small text-muted">{{ st.matricule }}</div>
                  </td>
                  <template v-for="mod in proclamation.modules" :key="`${st.inscription_id}-${mod.ue_element_id}`">
                    <td class="text-center">{{ studentModuleResult(st, mod.ue_element_id)?.mcc?.toFixed(2) ?? '—' }}</td>
                    <td class="text-center">{{ studentModuleResult(st, mod.ue_element_id)?.nef?.toFixed(2) ?? '—' }}</td>
                    <td class="text-center fw-semibold">{{ studentModuleResult(st, mod.ue_element_id)?.moyenne?.toFixed(2) ?? '—' }}</td>
                    <td class="text-center">{{ studentModuleResult(st, mod.ue_element_id)?.credits_obtenus ?? '—' }}</td>
                    <td class="text-center">
                      <StatusBadge
                        v-if="studentModuleResult(st, mod.ue_element_id)"
                        :status="studentModuleResult(st, mod.ue_element_id)!.statut_validation"
                      />
                      <span v-else>—</span>
                    </td>
                  </template>
                  <td class="text-center">{{ st.credits_prevus }}</td>
                  <td class="text-center fw-semibold">{{ st.credits_obtenus }}</td>
                  <td class="text-center">{{ st.reste_credits }}</td>
                  <td class="text-center fw-bold">{{ st.moyenne_semestre != null ? st.moyenne_semestre.toFixed(2) : '—' }}</td>
                  <td class="text-center no-print">
                    <button class="btn btn-sm btn-outline-primary" type="button" @click="selectedProclamationStudent = st">
                      Relevé
                    </button>
                  </td>
                </tr>
              </tbody>
            </table>
          </div>
          <p v-else class="small text-muted">Aucun étudiant dans cette délibération.</p>

          <div class="eni-official-sheet-footer">
            <div class="text-end small">
              <div>Bamako, le {{ new Date().toLocaleDateString('fr-FR') }}</div>
              <div class="fw-semibold mt-1">Le Chef de D.E.R. {{ proclamation.deliberation.departement_code }}</div>
            </div>
          </div>
          </div>
        </template>

        <template v-else>
        <h3 class="h6">Délibérations effectuées</h3>
        <div class="table-responsive">
          <table class="sky-table table table-sm align-middle">
            <thead><tr><th>Semestre</th><th>Étudiants</th><th>Délai de recours</th><th>État</th><th>Action</th></tr></thead>
            <tbody>
              <tr v-for="deliberation in deliberations" :key="deliberation.id">
                <td>{{ deliberation.annee }} · {{ deliberation.semestre_libelle }}</td>
                <td>{{ deliberation.effectif }}</td>
                <td>{{ formatDateTime(deliberation.date_limite_reclamation) }}</td>
                <td><StatusBadge :status="deliberation.statut" /></td>
                <td class="d-flex flex-wrap gap-1">
                  <button
                    class="btn btn-sm btn-outline-primary"
                    type="button"
                    :disabled="loadingProclamation"
                    @click="openProclamation(deliberation)"
                  >Proclamation</button>
                  <button
                    v-if="deliberation.statut === 'PREPAREE'"
                    class="btn btn-sm btn-outline-success"
                    type="button"
                    :disabled="saving"
                    @click="publishDeliberation(deliberation)"
                  >Valider et publier</button>
                  <span v-else class="small text-muted align-self-center">Publiée</span>
                </td>
              </tr>
              <tr v-if="!deliberations.length"><td colspan="5" class="text-center text-muted py-3">{{ workflowLoadErrors.deliberations ? 'Délibérations indisponibles. Actualisez pour réessayer.' : 'Aucune délibération enregistrée.' }}</td></tr>
            </tbody>
          </table>
        </div>
        </template>
      </template>

      <template v-else-if="activeModule === 'appeals'">
        <p class="small text-muted mb-3">
          Liste des réclamations étudiantes sur les résultats publiés. Ouvrez le détail d’une ligne pour instruire la demande.
        </p>
        <div class="table-responsive">
          <table class="sky-table table table-sm align-middle">
            <thead><tr><th>Étudiant / module</th><th>Motif</th><th>Pièce</th><th>État</th><th>Détails</th></tr></thead>
            <tbody>
              <tr v-for="appeal in gradeAppeals" :key="appeal.id">
                <td>
                  <strong>{{ appeal.matricule }} · {{ appeal.prenoms }} {{ appeal.nom }}</strong>
                  <div class="small text-muted">{{ appeal.code_ec }} · {{ appeal.module }}</div>
                </td>
                <td>{{ appeal.motif }}</td>
                <td>
                  <button v-if="appeal.piece_id" class="btn btn-sm btn-link p-0" type="button" @click="downloadAppealAttachment(appeal)">
                    {{ appeal.piece_name ?? 'Télécharger' }}
                  </button>
                  <span v-else>—</span>
                </td>
                <td><StatusBadge :status="appeal.statut" /></td>
                <td>
                  <button
                    class="btn btn-sm btn-outline-primary"
                    type="button"
                    @click="selectedAppeal = appeal; prepareAppealCorrection(appeal)"
                  >
                    {{ appeal.statut === 'SOUMISE' ? 'Voir détails / Traiter' : 'Voir détails' }}
                  </button>
                </td>
              </tr>
              <tr v-if="!gradeAppeals.length"><td colspan="5" class="text-center text-muted py-3">{{ workflowLoadErrors.appeals ? 'Réclamations indisponibles. Actualisez pour réessayer.' : 'Aucune réclamation enregistrée.' }}</td></tr>
            </tbody>
          </table>
        </div>

        <div v-if="selectedAppeal" class="dialog-backdrop" @click.self="selectedAppeal = null">
          <section class="edit-dialog" role="dialog" aria-modal="true" aria-labelledby="appeal-detail-title" style="max-width: 640px; width: 100%">
            <div class="d-flex justify-content-between align-items-start mb-3">
              <div>
                <p class="small text-muted mb-1">RÉCLAMATION ÉTUDIANTE</p>
                <h3 id="appeal-detail-title" class="h5 mb-0">{{ selectedAppeal.matricule }} · {{ selectedAppeal.prenoms }} {{ selectedAppeal.nom }}</h3>
              </div>
              <button class="btn btn-sm btn-light" type="button" aria-label="Fermer" @click="selectedAppeal = null">
                <i class="fas fa-times" aria-hidden="true" />
              </button>
            </div>
            <dl class="row small mb-3">
              <dt class="col-4 text-muted">Module</dt><dd class="col-8">{{ selectedAppeal.code_ec }} · {{ selectedAppeal.module }}</dd>
              <dt class="col-4 text-muted">Motif</dt><dd class="col-8">{{ selectedAppeal.motif }}</dd>
              <dt class="col-4 text-muted">Statut</dt><dd class="col-8"><StatusBadge :status="selectedAppeal.statut" /></dd>
              <dt v-if="selectedAppeal.commentaire_decision" class="col-4 text-muted">Décision</dt>
              <dd v-if="selectedAppeal.commentaire_decision" class="col-8">{{ selectedAppeal.commentaire_decision }}</dd>
            </dl>
            <div v-if="selectedAppeal.statut === 'SOUMISE'" class="workflow-form">
              <label>Motif de décision
                <input v-model="appealDecisionComments[selectedAppeal.id]" class="form-control form-control-sm" maxlength="2000" placeholder="Motif de décision" />
              </label>
              <div v-if="appealAssessments[selectedAppeal.id]?.length" class="mt-2">
                <label>Évaluation à corriger
                  <select v-model="appealCorrection(selectedAppeal.id).noteId" class="form-select form-select-sm">
                    <option v-for="assessment in appealAssessments[selectedAppeal.id]" :key="assessment.note_id" :value="assessment.note_id">
                      {{ assessment.evaluation }} · {{ assessment.categorie }} · {{ assessment.session }} ({{ assessment.note_actuelle }}/{{ assessment.bareme }})
                    </option>
                  </select>
                </label>
                <label class="mt-2">Nouvelle note
                  <input
                    v-model.number="appealCorrection(selectedAppeal.id).correctedValue"
                    class="form-control form-control-sm"
                    type="number"
                    min="0"
                    :max="selectedAppealScale(selectedAppeal.id)"
                    step="0.01"
                  />
                </label>
              </div>
              <div class="d-flex flex-wrap justify-content-end gap-2 mt-3">
                <button class="btn btn-sm btn-outline-danger" type="button" :disabled="saving" @click="decideGradeAppeal(selectedAppeal, 'REJETER')">
                  Rejeter
                </button>
                <button class="btn btn-sm btn-success" type="button" :disabled="saving" @click="decideGradeAppeal(selectedAppeal, 'ACCEPTER')">
                  Approuver et recalculer
                </button>
              </div>
            </div>
          </section>
        </div>
      </template>

      <template v-else-if="activeModule === 'retakes'">
        <div class="row g-3 department-retake-layout">
          <div class="col-lg-5">
            <form class="workflow-form" @submit.prevent="setRetakeSchedule">
              <div class="department-module-heading">
                <span class="department-module-icon is-gold"><i class="fas fa-calendar-plus" aria-hidden="true" /></span>
                <div>
                  <h2>Programmer une session</h2>
              <p>La date doit être future et après la fin du second semestre.</p>
                </div>
              </div>
              <label>Année académique
                <select v-model="retakeYearId" class="form-select form-select-sm" :disabled="!departmentRetakeYears.length" required>
                  <option value="" disabled>Choisir une année</option>
                  <option v-for="year in departmentRetakeYears" :key="year.id" :value="year.id">{{ year.label }}</option>
                </select>
              </label>
              <label>Date et heure de la session
                <input v-model="retakeDate" class="form-control form-control-sm" type="datetime-local" required />
              </label>
              <p v-if="!departmentRetakeYears.length && !loading" class="department-empty-hint" role="status">
                Aucune année académique avec une maquette active n’est disponible pour ce département.
              </p>
              <button class="btn btn-primary btn-sm" type="submit" :disabled="saving || !retakeYearId || !departmentRetakeYears.length">
                Fixer la date
              </button>
            </form>
          </div>
          <div class="col-lg-7">
            <div class="department-module-heading department-module-heading--list">
              <span class="department-module-icon is-purple"><i class="fas fa-calendar-check" aria-hidden="true" /></span>
              <div>
                <h2>Sessions programmées</h2>
                <p>Calendrier des rattrapages du département.</p>
              </div>
              <span class="teacher-count-badge ms-auto">{{ retakeSchedules.length }} session(s)</span>
            </div>
            <div class="table-responsive">
              <table class="sky-table table table-sm align-middle">
                <thead><tr><th>Année académique</th><th>Date et heure</th><th>Programmée le</th></tr></thead>
                <tbody>
                  <tr v-for="schedule in retakeSchedules" :key="schedule.id">
                    <td>{{ schedule.annee }}</td>
                    <td>{{ formatDateTime(schedule.date_session) }}</td>
                    <td>{{ formatDateTime(schedule.date_definition) }}</td>
                  </tr>
                  <tr v-if="!retakeSchedules.length"><td colspan="3" class="text-center text-muted py-3">{{ workflowLoadErrors.retakeSchedules ? 'La liste des sessions est indisponible. Actualisez pour réessayer.' : 'Aucune session de rattrapage programmée.' }}</td></tr>
                </tbody>
              </table>
            </div>
          </div>
        </div>
      </template>

      <template v-else-if="activeModule === 'planning'">
        <div class="row g-3">
          <div class="col-lg-5">
            <form class="workflow-form" @submit.prevent="createSession">
              <h3 class="h6">Planifier une séance</h3>
              <label>Année académique
                <select v-model="planningForm.academicYearId" class="form-select form-select-sm" required>
                  <option value="" disabled>Choisir une année</option>
                  <option v-for="year in planningReferences?.academicYears ?? []" :key="year.id" :value="year.id">{{ year.label }}</option>
                </select>
              </label>
              <label>Promotion
                <select v-model="planningForm.promotionId" class="form-select form-select-sm" required>
                  <option value="" disabled>Choisir une promotion</option>
                  <option v-for="promotion in promotionsForYear" :key="promotion.id" :value="promotion.id">{{ promotion.code }} · {{ promotion.label }}</option>
                </select>
              </label>
              <label>Enseignant
                <select v-model="planningForm.teacherId" class="form-select form-select-sm" required>
                  <option value="" disabled>Choisir un enseignant</option>
                  <option v-for="teacher in planningReferences?.teachers ?? []" :key="teacher.id" :value="teacher.id">{{ teacher.code }} · {{ teacher.prenoms }} {{ teacher.nom }}</option>
                </select>
              </label>
              <label>Élément de cours
                <select v-model="planningForm.courseUnitId" class="form-select form-select-sm" required>
                  <option value="" disabled>Choisir un cours</option>
                  <option v-for="unit in planningReferences?.courseUnits ?? []" :key="unit.id" :value="unit.id">{{ unit.code }} · {{ unit.label }}</option>
                </select>
              </label>
              <div class="row g-2">
                <label class="col-sm-6">Salle
                  <select v-model="planningForm.roomId" class="form-select form-select-sm" required>
                    <option value="" disabled>Choisir une salle</option>
                    <option v-for="room in planningReferences?.rooms ?? []" :key="room.id" :value="room.id">{{ room.code }} · {{ room.capacity }} places</option>
                  </select>
                </label>
                <label class="col-sm-6">Créneau
                  <select v-model="planningForm.timeSlotId" class="form-select form-select-sm" required>
                    <option value="" disabled>Choisir un créneau</option>
                    <option v-for="slot in planningReferences?.timeSlots ?? []" :key="slot.id" :value="slot.id">{{ slot.label }} · {{ slot.starts_at }}–{{ slot.ends_at }}</option>
                  </select>
                </label>
              </div>
              <div class="row g-2">
                <label class="col-sm-6">Date
                  <input v-model="planningForm.date" class="form-control form-control-sm" type="date" required />
                </label>
                <label class="col-sm-6">Type
                  <select v-model="planningForm.sessionType" class="form-select form-select-sm">
                    <option value="COURS">Cours</option><option value="TD">Travaux dirigés</option><option value="TP">Travaux pratiques</option><option value="EXAMEN">Examen</option>
                  </select>
                </label>
              </div>
              <button class="btn btn-primary btn-sm" type="submit" :disabled="saving">Enregistrer la séance</button>
            </form>
          </div>
          <div class="col-lg-7">
            <h3 class="h6">Séances planifiées</h3>
            <div class="table-responsive">
              <table class="sky-table table table-sm">
                <thead><tr><th>Date</th><th>Horaire</th><th>Promotion / cours</th><th>Enseignant</th><th>Salle</th><th>Statut / publication</th></tr></thead>
                <tbody>
                  <tr v-for="session in sessions" :key="session.id">
                    <td>{{ formatDate(session.date_seance) }}</td><td>{{ session.heure_debut }}–{{ session.heure_fin }}</td>
                    <td>{{ session.promotion }}<div class="small text-muted">{{ session.course_code }} · {{ session.course }}</div></td>
                    <td>{{ session.teacher }}</td><td>{{ session.room }}</td>
                    <td><span>{{ session.statut }}</span>
                      <div v-if="session.statut === 'PLANIFIEE'" class="d-flex gap-1 mt-1">
                        <button class="btn btn-sm btn-outline-primary" type="button" :disabled="saving" @click="publishSession(session, 'CONFIRMEE')">Confirmer</button>
                        <button class="btn btn-sm btn-outline-primary" type="button" :disabled="saving" @click="publishSession(session, 'PUBLIEE')">Publier</button>
                      </div>
                    </td>
                  </tr>
                  <tr v-if="!sessions.length"><td colspan="6" class="text-center text-muted">{{ workflowLoadErrors.sessions ? 'Séances indisponibles. Actualisez pour réessayer.' : 'Aucune séance planifiée.' }}</td></tr>
                </tbody>
              </table>
            </div>
          </div>
        </div>
      </template>

      <template v-else-if="activeModule === 'announcements'">
        <div class="row g-3">
          <div class="col-lg-5">
            <form class="workflow-form" @submit.prevent="createAnnouncement">
              <h3 class="h6">Créer une annonce de département</h3>
              <label>Titre
                <input v-model="announcementForm.title" class="form-control form-control-sm" maxlength="180" required />
              </label>
              <label>Contenu
                <textarea v-model="announcementForm.content" class="form-control form-control-sm" rows="5" maxlength="10000" required />
              </label>
              <label>Début de visibilité
                <input v-model="announcementForm.startsAt" class="form-control form-control-sm" type="datetime-local" required />
              </label>
              <label>Fin de visibilité (facultative)
                <input v-model="announcementForm.endsAt" class="form-control form-control-sm" type="datetime-local" />
              </label>
              <button class="btn btn-primary btn-sm" type="submit" :disabled="saving">Créer le brouillon</button>
            </form>
          </div>
          <div class="col-lg-7">
            <h3 class="h6">Annonces du département</h3>
            <div class="table-responsive">
              <table class="sky-table table table-sm align-middle">
                <thead><tr><th>Titre</th><th>État</th><th>Créée le</th><th>Action</th></tr></thead>
                <tbody>
                  <tr v-for="announcement in announcements" :key="announcement.id">
                    <td>{{ announcement.titre }}<div class="small text-muted">{{ announcement.contenu }}</div></td>
                    <td>{{ announcement.statut }}</td><td>{{ formatDateTime(announcement.date_creation) }}</td>
                    <td class="d-flex flex-wrap gap-1">
                      <button v-if="announcement.statut === 'BROUILLON'" class="btn btn-sm btn-outline-primary" type="button" :disabled="saving" @click="publishAnnouncement(announcement)">Publier</button>
                      <button v-else-if="announcement.statut === 'PUBLIEE'" class="btn btn-sm btn-outline-secondary" type="button" :disabled="saving" @click="closeAnnouncement(announcement)">Clôturer</button>
                      <button
                        v-if="announcement.statut === 'CLOTUREE' || announcement.statut === 'BROUILLON'"
                        class="btn btn-sm btn-outline-secondary"
                        type="button"
                        :disabled="saving"
                        title="Déplacer vers les Archives"
                        @click="archiveElement('ANNONCE', announcement.id, announcement.titre)"
                      ><i class="fas fa-archive me-1" aria-hidden="true" />Archiver</button>
                    </td>
                  </tr>
                  <tr v-if="!announcements.length"><td colspan="4" class="text-center text-muted">{{ workflowLoadErrors.announcements ? 'Annonces indisponibles. Actualisez pour réessayer.' : 'Aucune annonce créée.' }}</td></tr>
                </tbody>
              </table>
            </div>
          </div>
        </div>
      </template>

      <template v-else-if="activeModule === 'requests'">
        <div class="table-responsive">
          <table class="sky-table table table-sm">
            <thead><tr><th>Référence</th><th>Étudiant</th><th>Type / objet</th><th>Créée le</th><th>Statut</th><th>Mettre à jour</th><th>Échanges</th></tr></thead>
            <tbody>
              <tr v-for="request in requests" :key="request.id">
                <td>{{ request.reference_unique }}<div class="small text-muted">{{ request.priorite }}</div></td>
                <td>{{ request.prenoms }} {{ request.nom }}<div class="small text-muted">{{ request.matricule }}</div></td>
                <td>{{ request.type_demande }}<div class="small text-muted">{{ request.objet }}</div></td>
                <td>{{ formatDateTime(request.date_creation) }}</td><td>{{ request.statut_courant }}</td>
                <td class="d-flex gap-1">
                  <select v-model="requestStatuses[request.id]" class="form-select form-select-sm" :aria-label="`Nouveau statut de ${request.reference_unique}`">
                    <option :value="request.statut_courant">{{ request.statut_courant }}</option>
                    <option v-for="status in nextRequestStatuses[request.statut_courant] ?? []" :key="status" :value="status">{{ status }}</option>
                  </select>
                  <button class="btn btn-sm btn-outline-primary" type="button" :disabled="saving || requestStatuses[request.id] === request.statut_courant" @click="updateRequest(request)">Appliquer</button>
                </td>
                <td class="d-flex flex-wrap gap-1">
                  <button class="btn btn-sm btn-outline-primary" type="button" @click="openRequestThread(request)">Ouvrir</button>
                  <button
                    v-if="['CLOTUREE', 'ACCEPTEE', 'REFUSEE'].includes(request.statut_courant)"
                    class="btn btn-sm btn-outline-secondary"
                    type="button"
                    :disabled="saving"
                    title="Déplacer vers les Archives"
                    @click="archiveElement('DEMANDE', request.id, `${request.reference_unique} · ${request.objet}`)"
                  ><i class="fas fa-archive" aria-hidden="true" /></button>
                </td>
              </tr>
              <tr v-if="!requests.length"><td colspan="7" class="text-center text-muted">{{ workflowLoadErrors.requests ? 'Demandes indisponibles. Actualisez pour réessayer.' : 'Aucune demande rattachée à ce département.' }}</td></tr>
            </tbody>
          </table>
        </div>
        <section v-if="selectedRequest" class="sky-panel mt-3">
          <div class="d-flex justify-content-between align-items-center gap-2">
            <h3 class="h6 mb-0">Échanges — {{ selectedRequest.reference_unique }}</h3>
            <button class="btn btn-sm btn-outline-secondary" type="button" @click="selectedRequest = null">Fermer</button>
          </div>
          <article v-for="item in requestMessages" :key="item.id" class="border-bottom py-2">
            <strong>{{ item.auteur }}</strong><small class="text-muted ms-2">{{ formatDateTime(item.date_envoi) }} · {{ item.type_echange }}</small>
            <p class="mb-0" style="white-space: pre-wrap">{{ item.contenu }}</p>
          </article>
          <p v-if="!requestMessages.length" class="text-muted mt-2">Aucun échange pour cette demande.</p>
          <h4 class="small fw-bold mt-3">Historique des statuts</h4>
          <ol v-if="requestHistory.length" class="small">
            <li v-for="entry in requestHistory" :key="entry.id">
              {{ entry.ancien_statut ? `${entry.ancien_statut} → ` : '' }}{{ entry.nouveau_statut }}
              · {{ formatDateTime(entry.date_changement) }}
              <span v-if="entry.auteur"> · {{ entry.auteur }}</span>
              <span v-if="entry.motif"> — {{ entry.motif }}</span>
            </li>
          </ol>
          <form v-if="selectedRequest.statut_courant !== 'CLOTUREE'" class="row g-2 align-items-end mt-2" @submit.prevent="sendDepartmentMessage">
            <label class="col-md-3">Type
              <select v-model="requestMessageType" class="form-select form-select-sm">
                <option value="MESSAGE">Réponse</option>
                <option value="DEMANDE_COMPLEMENT">Demander un complément</option>
              </select>
            </label>
            <label class="col-md-7">Message
              <textarea v-model="requestMessage" class="form-control form-control-sm" rows="2" maxlength="4000" required />
            </label>
            <div class="col-md-2"><button class="btn btn-primary btn-sm w-100" type="submit" :disabled="saving">Envoyer</button></div>
          </form>
          <div class="mt-3">
            <h4 class="small fw-bold">Pièces jointes</h4>
            <ul v-if="requestAttachments.length" class="list-unstyled">
              <li v-for="attachment in requestAttachments" :key="attachment.id" class="d-flex justify-content-between align-items-center gap-2 py-1">
                <span>{{ attachment.nom_original }} <small class="text-muted">{{ attachment.commentaire }}</small></span>
                <button class="btn btn-sm btn-outline-secondary" type="button" @click="downloadDepartmentRequestFile(attachment)">Télécharger</button>
              </li>
            </ul>
            <p v-else class="small text-muted">Aucune pièce jointe.</p>
            <form v-if="selectedRequest.statut_courant !== 'CLOTUREE'" class="row g-2 align-items-end" @submit.prevent="uploadDepartmentRequestFile">
              <label class="col-md-5">Ajouter une pièce
                <input class="form-control form-control-sm" type="file" accept=".pdf,.jpg,.jpeg,.png,application/pdf,image/jpeg,image/png" required @change="setRequestFile" />
              </label>
              <label class="col-md-5">Commentaire
                <input v-model="requestFileComment" class="form-control form-control-sm" maxlength="500" />
              </label>
              <div class="col-md-2"><button class="btn btn-outline-primary btn-sm w-100" type="submit" :disabled="saving || !requestFile">Ajouter</button></div>
              <small class="text-muted">PDF, JPEG ou PNG valides, 10 Mio maximum.</small>
            </form>
          </div>
        </section>
      </template>

      <template v-else-if="activeModule === 'reports'">
        <div class="d-flex flex-wrap justify-content-between align-items-center gap-2 mb-3 no-print">
          <div class="d-flex flex-wrap gap-2" role="tablist" aria-label="Mode d’affichage des rapports">
            <button
              type="button"
              class="btn btn-sm"
              :class="reportViewMode === 'current' && !selectedArchivedReport ? 'btn-primary' : 'btn-outline-secondary'"
              @click="reportViewMode = 'current'; selectedArchivedReport = null"
            >
              Rapport actuel (temps réel)
            </button>
            <button
              type="button"
              class="btn btn-sm"
              :class="reportViewMode === 'archives' || selectedArchivedReport ? 'btn-primary' : 'btn-outline-secondary'"
              @click="reportViewMode = 'archives'; selectedArchivedReport = null; loadArchivedReportsList()"
            >
              <i class="fas fa-archive me-1" aria-hidden="true" />
              Archives des rapports
              <span class="badge ms-1" :class="reportViewMode === 'archives' || selectedArchivedReport ? 'bg-light text-dark' : 'bg-secondary'">
                {{ archivedReportsError ? '!' : archivedReportsList.length }}
              </span>
            </button>
          </div>
          <div v-if="reportViewMode === 'current'" class="d-flex flex-wrap gap-2">
            <button
              v-if="!selectedArchivedReport"
              class="btn btn-outline-success btn-sm"
              type="button"
              :disabled="saving || loadingArchivedReports || !report || Boolean(archivedReportsError)"
              :title="archivedReportsError ? 'Les archives doivent être disponibles avant de figer un nouveau rapport.' : undefined"
              @click="archiveCurrentReport"
            >
              <i class="fas fa-bookmark me-1" aria-hidden="true" />Figer &amp; archiver
            </button>
            <button class="btn btn-outline-primary btn-sm" type="button" :disabled="!displayedReport" @click="exportReportCsv">
              <i class="fas fa-file-csv me-1" aria-hidden="true" />Exporter CSV
            </button>
            <button class="btn btn-primary btn-sm" type="button" :disabled="!displayedReport" @click="printReport">
              <i class="fas fa-print me-1" aria-hidden="true" />Imprimer / PDF
            </button>
          </div>
        </div>

        <div v-if="reportError" class="alert alert-danger py-2 small no-print" role="alert">
          {{ reportError }}
          <button class="btn btn-link btn-sm p-0 ms-2" type="button" :disabled="loadingReport" @click="retryReportLoad">Réessayer</button>
        </div>
        <div v-if="archivedReportsError" class="alert alert-warning py-2 small no-print" role="status">
          Les archives ne sont pas disponibles pour le moment. {{ archivedReportsError }}
          <button class="btn btn-link btn-sm p-0 ms-2" type="button" :disabled="loadingArchivedReports" @click="loadArchivedReportsList">Réessayer</button>
        </div>

        <template v-if="reportViewMode === 'archives'">
          <div class="workflow-form mb-3 no-print">
            <div class="row g-2 align-items-end">
              <div class="col-6 col-md-3">
                <label class="mb-0">Année académique
                  <select v-model="reportArchiveFilters.academicYearId" class="form-select form-select-sm" @change="loadArchivedReportsList">
                    <option value="">Toutes</option>
                    <option v-for="y in report?.filterOptions?.academicYears ?? []" :key="y.id" :value="y.id">{{ y.label }}</option>
                  </select>
                </label>
              </div>
              <div class="col-6 col-md-3">
                <label class="mb-0">Semestre
                  <select v-model="reportArchiveFilters.semesterId" class="form-select form-select-sm" @change="loadArchivedReportsList">
                    <option value="">Tous</option>
                    <option v-for="s in report?.filterOptions?.semesters ?? []" :key="s.id" :value="s.id">{{ s.label }}</option>
                  </select>
                </label>
              </div>
              <div class="col-6 col-md-3">
                <label class="mb-0">Période
                  <select
                    v-model="reportArchiveFilters.periode"
                    class="form-select form-select-sm"
                    @change="reportArchiveFilters.periode !== 'PERSONNALISEE' && loadArchivedReportsList()"
                  >
                    <option value="TOUTES">Toutes</option>
                    <option value="JOUR">Aujourd’hui</option>
                    <option value="SEMAINE">Cette semaine</option>
                    <option value="MOIS">Ce mois</option>
                    <option value="ANNEE">Cette année</option>
                    <option value="PERSONNALISEE">Plage de dates</option>
                  </select>
                </label>
              </div>
              <div class="col-6 col-md-3">
                <label class="mb-0">Recherche
                  <div class="input-group input-group-sm">
                    <input
                      v-model="reportArchiveFilters.q"
                      class="form-control"
                      type="search"
                      placeholder="Titre, période, auteur…"
                      @keyup.enter="loadArchivedReportsList"
                    />
                    <button class="btn btn-outline-primary" type="button" :disabled="loadingArchivedReports" @click="loadArchivedReportsList">
                      <i class="fas fa-search" aria-hidden="true" />
                    </button>
                  </div>
                </label>
              </div>
            </div>
            <div v-if="reportArchiveFilters.periode === 'PERSONNALISEE'" class="row g-2 align-items-end mt-2 pt-2 border-top">
              <div class="col-6 col-md-3">
                <label class="mb-0">Du
                  <input v-model="reportArchiveFilters.dateDebut" class="form-control form-control-sm" type="date" />
                </label>
              </div>
              <div class="col-6 col-md-3">
                <label class="mb-0">Au
                  <input v-model="reportArchiveFilters.dateFin" class="form-control form-control-sm" type="date" />
                </label>
              </div>
              <div class="col-12 col-md-3">
                <button class="btn btn-primary btn-sm" type="button" :disabled="loadingArchivedReports" @click="loadArchivedReportsList">
                  Appliquer
                </button>
              </div>
            </div>
          </div>

          <p v-if="loadingArchivedReports" class="small text-muted">Chargement des rapports archivés…</p>
          <div v-else class="table-responsive">
            <table class="sky-table table table-sm align-middle">
              <thead>
                <tr>
                  <th>Rapport archivé</th>
                  <th>Version</th>
                  <th>Complétion / Réussite</th>
                  <th>Généré le</th>
                  <th>Action</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="item in archivedReportsList" :key="item.id">
                  <td>
                    <strong>{{ item.titre }}</strong>
                    <div class="small text-muted">{{ item.periode_libelle }}</div>
                  </td>
                  <td><span class="badge bg-light text-dark border">v{{ item.version_num }}</span></td>
                  <td class="text-nowrap">
                    <span class="me-2">{{ item.grade_completion_rate }}% notes</span>
                    <span class="text-success">{{ item.deliberation_success_rate }}% réussite</span>
                  </td>
                  <td class="text-nowrap">
                    {{ formatDateTime(item.date_generation) }}
                    <div class="small text-muted">Par : {{ item.author_login }}</div>
                  </td>
                  <td>
                    <button class="btn btn-sm btn-outline-primary" type="button" @click="openArchivedReport(item)">
                      Consulter
                    </button>
                  </td>
                </tr>
                <tr v-if="!archivedReportsList.length">
                  <td colspan="5" class="text-center text-muted py-4">
                    {{ archivedReportsError ? 'Les rapports archivés ne peuvent pas être affichés pour le moment.' : 'Aucun rapport archivé pour ces critères. Utilisez « Figer &amp; archiver » depuis le rapport actuel.' }}
                  </td>
                </tr>
              </tbody>
            </table>
          </div>
        </template>

        <template v-else>
          <div v-if="selectedArchivedReport" class="alert alert-info py-2 d-flex flex-wrap justify-content-between align-items-center gap-2 mb-3">
            <div class="small">
              <strong>Instantané archivé : {{ selectedArchivedReport.titre }} (v{{ selectedArchivedReport.version_num }})</strong>
              · {{ selectedArchivedReport.periode_libelle }} · figé le {{ formatDateTime(selectedArchivedReport.date_generation) }} par {{ selectedArchivedReport.author_login }}.
            </div>
            <button class="btn btn-sm btn-outline-dark no-print" type="button" @click="selectedArchivedReport = null">
              Revenir au rapport actuel
            </button>
          </div>

          <p v-else class="small text-muted mb-2">
            Bilan analytique généré le {{ displayedReport ? formatDateTime(displayedReport.generatedAt) : '—' }} · {{ displayedReport?.department.label ?? '' }}
          </p>

          <div v-if="!selectedArchivedReport" class="workflow-form mb-3 no-print">
            <div class="row g-2 align-items-end">
              <div class="col-12 col-md-4">
                <label class="mb-0">Année académique
                  <select v-model="reportFilters.academicYearId" class="form-select form-select-sm" @change="loadReport">
                    <option value="">Toutes les années</option>
                    <option v-for="y in report?.filterOptions?.academicYears ?? []" :key="y.id" :value="y.id">{{ y.label }}</option>
                  </select>
                </label>
              </div>
              <div class="col-12 col-md-4">
                <label class="mb-0">Semestre
                  <select v-model="reportFilters.semesterId" class="form-select form-select-sm" @change="loadReport">
                    <option value="">Tous les semestres</option>
                    <option v-for="s in report?.filterOptions?.semesters ?? []" :key="s.id" :value="s.id">{{ s.label }}</option>
                  </select>
                </label>
              </div>
              <div class="col-12 col-md-4">
                <label class="mb-0">Filière
                  <select v-model="reportFilters.filiereId" class="form-select form-select-sm" @change="loadReport">
                    <option value="">Toutes les filières</option>
                    <option v-for="f in report?.filterOptions?.filieres ?? []" :key="f.id" :value="f.id">{{ f.code }} · {{ f.label }}</option>
                  </select>
                </label>
              </div>
            </div>
          </div>

          <div v-if="loadingReport && !displayedReport" class="department-report-state" role="status">
            <i class="fas fa-spinner fa-spin" aria-hidden="true" /> Chargement du rapport…
          </div>
          <div v-else-if="!displayedReport && !reportError" class="department-report-state" role="status">
            Aucun rapport disponible pour ces critères.
          </div>

          <div v-if="displayedReport" class="eni-printable-sheet">
            <div class="eni-kpi-grid mb-3">
              <article class="eni-kpi-card">
                <div class="eni-kpi-label">Complétion des notes validées</div>
                <div class="eni-kpi-value">{{ reportExpectedGradeCount ? displayedReport.gradeCompletionRate ?? 0 : '—' }}<span v-if="reportExpectedGradeCount" class="fs-6 fw-normal text-muted"> %</span></div>
                <div v-if="reportExpectedGradeCount" class="progress mt-2" style="height: 6px;">
                  <div class="progress-bar bg-primary" :style="{ width: `${displayedReport.gradeCompletionRate ?? 0}%` }" />
                </div>
                <div v-else class="small text-muted mt-1">Aucune note attendue</div>
              </article>
              <article class="eni-kpi-card">
                <div class="eni-kpi-label">Réussite aux délibérations</div>
                <div class="eni-kpi-value">{{ reportDeliberatedStudentCount ? displayedReport.deliberationSuccessRate ?? 0 : '—' }}<span v-if="reportDeliberatedStudentCount" class="fs-6 fw-normal text-muted"> %</span></div>
                <div v-if="reportDeliberatedStudentCount" class="progress mt-2" style="height: 6px;">
                  <div class="progress-bar bg-success" :style="{ width: `${displayedReport.deliberationSuccessRate ?? 0}%` }" />
                </div>
                <div v-else class="small text-muted mt-1">Aucune délibération publiée</div>
              </article>
              <article class="eni-kpi-card">
                <div class="eni-kpi-label">Demandes · département</div>
                <div class="eni-kpi-value">{{ displayedReport.requestsSummary?.total ? displayedReport.requestsSummary.resolutionRate : '—' }}<span v-if="displayedReport.requestsSummary?.total" class="fs-6 fw-normal text-muted"> %</span></div>
                <div class="small text-muted mt-1">{{ displayedReport.requestsSummary?.total ? `${displayedReport.requestsSummary.resolved} / ${displayedReport.requestsSummary.total} traitée(s)` : 'Aucune demande enregistrée' }}</div>
              </article>
              <article class="eni-kpi-card">
                <div class="eni-kpi-label">Réclamations · département</div>
                <div class="eni-kpi-value">{{ displayedReport.appealsSummary?.total ?? 0 }}</div>
                <div class="small text-muted mt-1">
                  {{ displayedReport.appealsSummary?.pending ?? 0 }} en attente · {{ displayedReport.appealsSummary?.accepted ?? 0 }} acceptée(s) · {{ displayedReport.appealsSummary?.rejected ?? 0 }} rejetée(s)
                </div>
              </article>
            </div>

            <div class="d-flex flex-wrap gap-2 mb-3 no-print" role="tablist" aria-label="Sections du rapport">
              <button
                type="button"
                class="btn btn-sm"
                :class="reportSectionTab === 'notes' ? 'btn-primary' : 'btn-outline-secondary'"
                @click="reportSectionTab = 'notes'"
              >
                Avancement des notes ({{ displayedReport.courseProgress?.length ?? 0 }})
              </button>
              <button
                type="button"
                class="btn btn-sm"
                :class="reportSectionTab === 'deliberations' ? 'btn-primary' : 'btn-outline-secondary'"
                @click="reportSectionTab = 'deliberations'"
              >
                Bilan des délibérations ({{ displayedReport.deliberationsSummary?.length ?? 0 }})
              </button>
              <button
                type="button"
                class="btn btn-sm"
                :class="reportSectionTab === 'demandes' ? 'btn-primary' : 'btn-outline-secondary'"
                @click="reportSectionTab = 'demandes'"
              >
                Demandes &amp; réclamations
              </button>
            </div>

            <div v-show="reportSectionTab === 'notes'" class="table-responsive mb-3">
              <h3 class="h6">Avancement des évaluations et notes par cours</h3>
              <table class="sky-table table table-sm align-middle">
                <thead>
                  <tr>
                    <th>EC / Cours</th>
                    <th>Enseignant</th>
                    <th>Évaluations</th>
                    <th>Notes saisies</th>
                    <th>Notes validées</th>
                    <th style="min-width: 140px;">Progression</th>
                  </tr>
                </thead>
                <tbody>
                  <tr v-for="row in displayedReport.courseProgress ?? []" :key="`${row.code_ec}-${row.teacher_name}`">
                    <td>
                      <strong>{{ row.code_ec }}</strong> · {{ row.course_title }}
                      <div class="small text-muted">{{ row.filiere_code }} <span v-if="row.semester_label">· {{ row.semester_label }}</span></div>
                    </td>
                    <td>{{ row.teacher_name }}</td>
                    <td>{{ row.evaluations_count }}</td>
                    <td>{{ row.entered_grades }} / {{ row.expected_grades }}</td>
                    <td>{{ row.validated_grades }} / {{ row.expected_grades }}</td>
                    <td>
                      <div class="d-flex align-items-center gap-2">
                        <div v-if="row.expected_grades" class="progress flex-grow-1" style="height: 8px;">
                          <div
                            class="progress-bar"
                            :class="row.completion_rate >= 100 ? 'bg-success' : row.completion_rate >= 50 ? 'bg-primary' : 'bg-warning'"
                            :style="{ width: `${row.completion_rate}%` }"
                          />
                        </div>
                        <span class="small fw-semibold">{{ row.expected_grades ? `${row.completion_rate}%` : 'Aucune note attendue' }}</span>
                      </div>
                    </td>
                  </tr>
                  <tr v-if="!(displayedReport.courseProgress ?? []).length">
                    <td colspan="6" class="text-center text-muted py-3">Aucun enseignement actif pour ces filtres.</td>
                  </tr>
                </tbody>
              </table>
            </div>

            <div v-show="reportSectionTab === 'deliberations'" class="table-responsive mb-3">
              <h3 class="h6">Synthèse des délibérations</h3>
              <table class="sky-table table table-sm align-middle">
                <thead>
                  <tr>
                    <th>Période</th>
                    <th>Session</th>
                    <th>État</th>
                    <th>Étudiants délibérés</th>
                    <th>Validés</th>
                    <th>Ajournés / Rattrapage</th>
                    <th>Taux de réussite</th>
                  </tr>
                </thead>
                <tbody>
                  <tr v-for="delib in displayedReport.deliberationsSummary ?? []" :key="delib.id">
                    <td><strong>{{ delib.academic_year }}</strong> · {{ delib.semester_label }}</td>
                    <td>{{ delib.session_type }}</td>
                    <td><StatusBadge :status="delib.status" /></td>
                    <td>{{ delib.total_students }}</td>
                    <td class="text-success fw-semibold">{{ delib.validated_students }}</td>
                    <td class="text-danger">{{ delib.retake_students }}</td>
                    <td><strong>{{ delib.total_students ? `${delib.success_rate}%` : '—' }}</strong></td>
                  </tr>
                  <tr v-if="!(displayedReport.deliberationsSummary ?? []).length">
                    <td colspan="7" class="text-center text-muted py-3">Aucune délibération enregistrée pour ces filtres.</td>
                  </tr>
                </tbody>
              </table>
            </div>

            <div v-show="reportSectionTab === 'demandes'" class="row g-3">
              <div class="col-md-6">
                <div class="report-metric">
                  <span>Demandes du département (toutes périodes) · total / ouvertes / traitées</span>
                  <strong>{{ displayedReport.requestsSummary?.total ?? 0 }} / {{ displayedReport.requestsSummary?.open ?? 0 }} / {{ displayedReport.requestsSummary?.resolved ?? 0 }}</strong>
                </div>
              </div>
              <div class="col-md-6">
                <div class="report-metric">
                  <span>Réclamations du département (toutes périodes) · en attente / acceptées / rejetées</span>
                  <strong>{{ displayedReport.appealsSummary?.pending ?? 0 }} / {{ displayedReport.appealsSummary?.accepted ?? 0 }} / {{ displayedReport.appealsSummary?.rejected ?? 0 }}</strong>
                </div>
              </div>
            </div>
          </div>
        </template>
      </template>

      <template v-else-if="activeModule === 'archives'">
        <p class="small text-muted mb-3">
          Retrouvez ici les éléments clôturés retirés des listes actives. Aucune trace n’est perdue : filtrez par type, par période ou par mot-clé et restaurez un élément si besoin.
        </p>

        <div class="workflow-form mb-3">
          <div class="d-flex flex-wrap gap-2 mb-3" role="group" aria-label="Filtrer les archives par type">
            <button
              v-for="tab in ([
                { key: 'TOUS', label: 'Tout', icon: 'fa-layer-group' },
                { key: 'ANNONCE', label: 'Annonces', icon: 'fa-bullhorn' },
                { key: 'AUTORISATION', label: 'Autorisations', icon: 'fa-key' },
                { key: 'CAMPAGNE', label: 'Campagnes', icon: 'fa-calendar-check' },
                { key: 'IMPORT', label: 'Imports', icon: 'fa-file-csv' },
                { key: 'DEMANDE', label: 'Demandes', icon: 'fa-file-alt' },
              ] as const)"
              :key="tab.key"
              type="button"
              class="btn btn-sm"
              :class="archiveFilters.type === tab.key ? 'btn-primary' : 'btn-outline-secondary'"
              @click="archiveFilters.type = tab.key; loadArchives()"
            >
              <i class="fas me-1" :class="tab.icon" aria-hidden="true" />
              {{ tab.label }}
              <span class="badge ms-1" :class="archiveFilters.type === tab.key ? 'bg-light text-dark' : 'bg-secondary'">
                {{ archivesData.countsByType[tab.key] ?? 0 }}
              </span>
            </button>
          </div>

          <div class="row g-2 align-items-end">
            <div class="col-12 col-lg-7">
              <div class="d-flex flex-wrap align-items-center justify-content-between gap-2 mb-1">
                <span class="small fw-semibold">Période</span>
                <label class="d-flex align-items-center gap-1 small mb-0">
                  <span class="text-muted">Filtrer sur :</span>
                  <select v-model="archiveFilters.dateCible" class="form-select form-select-sm w-auto" @change="loadArchives">
                    <option value="ACTION">Date de l’action</option>
                    <option value="ARCHIVAGE">Date d’archivage</option>
                  </select>
                </label>
              </div>
              <div class="d-flex flex-wrap gap-1" role="group" aria-label="Filtrer par période">
                <button
                  v-for="periodOption in ([
                    { key: 'TOUTES', label: 'Toutes' },
                    { key: 'JOUR', label: 'Aujourd’hui' },
                    { key: 'SEMAINE', label: 'Cette semaine' },
                    { key: 'MOIS', label: 'Ce mois' },
                    { key: 'ANNEE', label: 'Cette année' },
                    { key: 'PERSONNALISEE', label: 'Plage de dates' },
                  ] as const)"
                  :key="periodOption.key"
                  type="button"
                  class="btn btn-sm"
                  :class="archiveFilters.periode === periodOption.key ? 'btn-dark' : 'btn-outline-secondary'"
                  @click="archiveFilters.periode = periodOption.key; if (periodOption.key !== 'PERSONNALISEE') loadArchives()"
                >
                  {{ periodOption.label }}
                </button>
              </div>
            </div>
            <div class="col-12 col-lg-5">
              <label class="mb-0">Recherche rapide
                <div class="input-group input-group-sm">
                  <input
                    v-model="archiveFilters.q"
                    class="form-control"
                    type="search"
                    placeholder="Titre, motif, cours, auteur…"
                    @keyup.enter="loadArchives"
                  />
                  <button class="btn btn-outline-primary" type="button" :disabled="loadingArchives" @click="loadArchives">
                    <i class="fas fa-search" aria-hidden="true" />
                  </button>
                </div>
              </label>
            </div>
          </div>

          <div v-if="archiveFilters.periode === 'PERSONNALISEE'" class="row g-2 align-items-end mt-2 pt-2 border-top">
            <div class="col-6 col-md-3">
              <label class="mb-0">Du
                <input v-model="archiveFilters.dateDebut" class="form-control form-control-sm" type="date" />
              </label>
            </div>
            <div class="col-6 col-md-3">
              <label class="mb-0">Au
                <input v-model="archiveFilters.dateFin" class="form-control form-control-sm" type="date" />
              </label>
            </div>
            <div class="col-12 col-md-3">
              <button class="btn btn-primary btn-sm" type="button" :disabled="loadingArchives" @click="loadArchives">
                Appliquer la plage
              </button>
            </div>
          </div>
        </div>

        <p v-if="loadingArchives" class="small text-muted">Chargement des archives…</p>
        <div v-else class="table-responsive">
          <table class="sky-table table table-sm align-middle">
            <thead>
              <tr>
                <th>Type</th>
                <th>Élément archivé</th>
                <th>État</th>
                <th>Date de l’action</th>
                <th>Archivé le</th>
                <th>Action</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in archivesData.items" :key="`${item.type}-${item.id}`">
                <td><span class="badge bg-light text-dark border">{{ item.type_label }}</span></td>
                <td>
                  <strong>{{ item.title }}</strong>
                  <div v-if="item.subtitle" class="small text-muted">{{ item.subtitle }}</div>
                </td>
                <td><StatusBadge :status="item.status" /></td>
                <td class="text-nowrap">{{ formatDateTime(item.created_at) }}</td>
                <td class="text-nowrap">
                  {{ formatDateTime(item.archived_at) }}
                  <div class="small text-muted">Par : {{ item.archived_by }}</div>
                </td>
                <td>
                  <button
                    class="btn btn-sm btn-outline-primary"
                    type="button"
                    :disabled="saving"
                    @click="restoreArchivedItem(item)"
                  >
                    <i class="fas fa-undo me-1" aria-hidden="true" />Restaurer
                  </button>
                </td>
              </tr>
              <tr v-if="!archivesData.items.length">
                <td colspan="6" class="text-center text-muted py-4">
                  Aucun élément archivé ne correspond à ces critères.
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </template>

      <template v-else-if="activeModule === 'notifications'">
        <NotificationCenterPanel :hide-refresh="true" />
      </template>
    </section>

    <div v-if="campaignDetailTarget" class="dialog-backdrop" @click.self="campaignDetailTarget = null">
      <section class="edit-dialog" role="dialog" aria-modal="true" aria-labelledby="campaign-detail-title">
        <div class="d-flex justify-content-between align-items-start mb-3">
          <div>
            <p class="small text-muted mb-1">FICHE DE CAMPAGNE</p>
            <h2 id="campaign-detail-title" class="h5 mb-0">{{ campaignDetailTarget.libelle }}</h2>
          </div>
          <button class="btn btn-sm btn-light" type="button" aria-label="Fermer" @click="campaignDetailTarget = null">
            <i class="fas fa-times" aria-hidden="true" />
          </button>
        </div>
        <dl class="row small mb-3">
          <dt class="col-5 text-muted">Année académique</dt><dd class="col-7">{{ campaignDetailTarget.annee }}</dd>
          <dt class="col-5 text-muted">État</dt><dd class="col-7">{{ campaignDetailTarget.statut }}</dd>
          <dt class="col-5 text-muted">Ouverture</dt><dd class="col-7">{{ formatDateTime(campaignDetailTarget.date_ouverture) }}</dd>
          <dt class="col-5 text-muted">Clôture</dt><dd class="col-7">{{ formatDateTime(campaignDetailTarget.date_fermeture) }}</dd>
          <dt class="col-5 text-muted">Créée par</dt><dd class="col-7">{{ campaignDetailTarget.created_by ?? '—' }}</dd>
          <dt class="col-5 text-muted">Dépôts / évaluations</dt>
          <dd class="col-7">{{ campaignDetailTarget.submissions }} dépôt(s) · {{ campaignDetailTarget.evaluations }} évaluation(s)</dd>
        </dl>
        <p v-if="campaignDetailTarget.statut === 'FERMEE'" class="small text-muted mb-3">
          Cette campagne est clôturée et figée. Pour permettre une saisie ou correction tardive à un enseignant, utilisez une autorisation exceptionnelle ciblée.
        </p>
        <div class="d-flex justify-content-end">
          <button class="btn btn-primary btn-sm" type="button" @click="campaignDetailTarget = null">Fermer</button>
        </div>
      </section>
    </div>

    <div v-if="editingCampaign" class="dialog-backdrop" @click.self="editingCampaign = null">
      <section class="edit-dialog" role="dialog" aria-modal="true" aria-labelledby="campaign-edit-title">
        <div class="d-flex justify-content-between align-items-start mb-3">
          <div>
            <p class="small text-muted mb-1">MODIFIER LA CAMPAGNE ({{ editingCampaign.statut }})</p>
            <h2 id="campaign-edit-title" class="h5 mb-0">{{ editingCampaign.libelle }}</h2>
          </div>
          <button class="btn btn-sm btn-light" type="button" aria-label="Fermer" @click="editingCampaign = null">
            <i class="fas fa-times" aria-hidden="true" />
          </button>
        </div>
        <form @submit.prevent="saveCampaignEdit">
          <label class="form-label small" for="edit-campaign-label">Intitulé</label>
          <input id="edit-campaign-label" v-model="campaignEditForm.label" class="form-control form-control-sm mb-2" maxlength="160" required />
          <label v-if="editingCampaign.statut === 'PLANIFIEE'" class="form-label small" for="edit-campaign-open">Ouverture</label>
          <input v-if="editingCampaign.statut === 'PLANIFIEE'" id="edit-campaign-open" v-model="campaignEditForm.opensAt" class="form-control form-control-sm mb-2" type="datetime-local" required />
          <label class="form-label small" for="edit-campaign-close">Clôture</label>
          <input id="edit-campaign-close" v-model="campaignEditForm.closesAt" class="form-control form-control-sm mb-3" type="datetime-local" required />
          <div class="d-flex justify-content-end gap-2">
            <button class="btn btn-outline-secondary btn-sm" type="button" @click="editingCampaign = null">Annuler</button>
            <button class="btn btn-primary btn-sm" type="submit" :disabled="saving">Enregistrer</button>
          </div>
        </form>
      </section>
    </div>
      <div v-if="gradePolicyOpen" class="dialog-backdrop" @click.self="gradePolicyOpen = false">
        <section class="edit-dialog" role="dialog" aria-modal="true" aria-labelledby="grade-policy-title" style="max-width: 560px; width: 100%">
          <div class="d-flex justify-content-between align-items-start mb-3">
            <div>
              <p class="small text-muted mb-1">AIDE CONTEXTUELLE</p>
              <h3 id="grade-policy-title" class="h5 mb-0">Politique des notes</h3>
            </div>
            <button class="btn btn-sm btn-light" type="button" aria-label="Fermer" @click="gradePolicyOpen = false">
              <i class="fas fa-times" aria-hidden="true" />
            </button>
          </div>
          <ul class="small mb-3">
            <li>Les notes validées sont normalisées sur 20.</li>
            <li>Le MCC vaut 40 % du TP et 60 % du devoir (ou le devoir seul sans TP).</li>
            <li>La note finale vaut <code>(MCC + 2 × examen) ÷ 3</code>.</li>
            <li>La moyenne semestrielle est pondérée par les coefficients ; les crédits sont acquis à partir de 10/20.</li>
          </ul>
          <div class="d-flex justify-content-end">
            <button class="btn btn-primary btn-sm" type="button" @click="gradePolicyOpen = false">Fermer</button>
          </div>
        </section>
      </div>
    </section>
  </template>

<style scoped>
.workflow-form {
  display: grid;
  gap: 10px;
  padding: 14px;
  border: 1px solid #e9edf1;
  border-radius: 8px;
  background: #fbfcfd;
}

.workflow-form > summary {
  color: #173a61;
  cursor: pointer;
  font-weight: 600;
}

.department-retake-layout > [class*="col-"] {
  display: flex;
  flex-direction: column;
}

.department-retake-layout .workflow-form {
  height: 100%;
}

.department-module-heading {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 8px;
}

.department-module-heading h2 {
  margin: 0 0 2px;
  color: #173a61;
  font-size: 1rem;
  font-weight: 500;
}

.department-module-heading p {
  margin: 0;
  color: #6b7280;
  font-size: 0.78rem;
  font-weight: 400;
}

.department-module-heading--list {
  margin-bottom: 12px;
}

.department-module-icon {
  display: inline-grid;
  width: 38px;
  height: 38px;
  flex: 0 0 38px;
  place-items: center;
  border-radius: 50%;
}

.department-module-icon.is-gold { background: #fff0cf; color: #e8a82e; }
.department-module-icon.is-purple { background: #f2dcff; color: #bd3cda; }

.department-empty-hint {
  margin: 0;
  padding: 9px 10px;
  border: 1px solid #dce4ec;
  border-radius: 6px;
  background: #f6f8fa;
  color: #526371;
  font-size: 0.8rem;
}

.department-report-state {
  display: flex;
  min-height: 120px;
  align-items: center;
  justify-content: center;
  gap: 9px;
  border: 1px dashed #d6dde5;
  border-radius: 8px;
  background: #fafbfc;
  color: #637080;
  font-size: 0.88rem;
}

.workflow-form label {
  display: grid;
  gap: 5px;
  color: #526371;
  font-size: 11px;
  font-weight: 600;
}

.workflow-form .row label {
  align-content: start;
}

.form-hint {
  color: #8a6b30;
  font-size: 10px;
}

.report-metric {
  display: grid;
  min-height: 84px;
  align-content: space-between;
  padding: 13px;
  border: 1px solid #e9edf1;
  border-radius: 8px;
  background: #fbfcfd;
}

.report-metric span {
  color: #778691;
  font-size: 11px;
}

.report-metric strong {
  color: #263d4f;
  font-size: 23px;
  font-weight: 700;
}
</style>
