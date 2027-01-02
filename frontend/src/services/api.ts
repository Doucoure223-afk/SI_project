export type AgendaItem = {
  id: string
  date: string
  start_time: string
  end_time: string
  title: string
  promotion: string
  room: string
  teacher: string
  type: string
  statut: string
}

export type TeacherProfile = {
  id: string
  code: string
  nom: string
  prenoms: string
  email: string
  login: string
  departments: number
}
export type TeacherCourse = {
  assignment_id: string
  course_unit_id: string
  duty: string
  course_code: string
  course_label: string
  program_code: string
  class_code: string
  class_label: string
  department_id: string
  department_label: string
  enrolled_students: number
}
export type TeacherEvaluation = {
  id: string
  libelle: string
  date_evaluation: string
  bareme: number
  session: string
  statut: string
  type_code: string
  type_label: string
  categorie: string
  course_code: string
  course_label: string
  program_code: string
  class_code: string
  class_label: string
  department_id: string
  department_label: string
  graded_students: number
  enrolled_students: number
  open_campaigns: number
}
export type TeacherGradeRow = {
  inscription_ec_id: string
  student_id: string
  matricule: string
  nom: string
  prenoms: string
  note_id: string | null
  score: number | null
  grade_status: string | null
  absence_status: string
  absence_reason: string | null
}
export type TeacherScheduleItem = {
  id: string
  date_seance: string
  type_seance: string
  statut: string
  heure_debut: string
  heure_fin: string
  course_code: string
  course: string
  promotion: string
  promotion_label: string
  room_code: string
  room: string
  timetable_reference: string
  timetable_version: string
}

export const teacherPortalApi = {
  profile: () => request<TeacherProfile>('/enseignants/me/profil'),
  courses: () => request<TeacherCourse[]>('/enseignants/me/cours'),
  schedule: () => request<TeacherScheduleItem[]>('/enseignants/me/emploi-du-temps'),
  evaluations: () => request<TeacherEvaluation[]>('/enseignants/me/evaluations'),
  grades: (evaluationId: string) =>
    request<TeacherGradeRow[]>(`/enseignants/me/evaluations/${evaluationId}/notes`),
  saveGrades: (evaluationId: string, grades: {
    inscriptionEcId: string
    score: number | null
    absenceStatus: 'AUCUNE' | 'JUSTIFIEE' | 'NON_JUSTIFIEE'
    reason: string
    replacementForEvaluationId?: string | null
  }[]) =>
    request<{ saved: number; status: string }>(`/enseignants/me/evaluations/${evaluationId}/notes`, {
      method: 'PUT',
      body: JSON.stringify({ grades }),
    }),
  submitGrades: (evaluationId: string) =>
    request<{ id: string; status: string; lines: number }>(
      `/enseignants/me/evaluations/${evaluationId}/soumissions`,
      { method: 'POST' },
    ),
  submissions: () => request<Record<string, unknown>[]>('/enseignants/me/soumissions'),
  notifications: () =>
    request<{
      id: string
      titre: string
      message: string
      objet_type: string | null
      objet_id: string | null
      statut: string
      date_creation: string
      date_lecture: string | null
    }[]>('/enseignants/me/notifications'),
  markNotificationRead: (notificationId: string) =>
    request<{ id: string; status: string }>(`/enseignants/me/notifications/${notificationId}/lecture`, { method: 'PUT' }),
  markAllNotificationsRead: () =>
    request<{ updated: number; status: string }>('/enseignants/me/notifications/lecture-totale', { method: 'PUT' }),
  courseRoster: (ueElementId: string) =>
    request<{
      inscription_ec_id: string
      student_id: string
      matricule: string
      nom: string
      prenoms: string
      classe_code: string
      groupe_code: string | null
    }[]>(`/enseignants/me/cours/${ueElementId}/inscrits`),
  authorizations: () =>
    request<{
      id: string
      evaluation_id: string
      evaluation: string
      course_code: string
      motif: string
      date_debut: string
      date_expiration: string
      date_fermeture: string | null
      active: boolean
    }[]>('/enseignants/me/autorisations'),
  downloadTemplate: async (evaluationId: string) => {
    const response = await fetch(`${apiUrl}/enseignants/me/evaluations/${evaluationId}/modele`, {
      headers: authorization ? { Authorization: authorization } : {},
    })
    if (!response.ok) throw new Error(`Téléchargement impossible (HTTP ${response.status}).`)
    const blob = await response.blob()
    const url = URL.createObjectURL(blob)
    const link = document.createElement('a')
    link.href = url
    link.download = `modele-notes-${evaluationId.slice(0, 8)}.csv`
    link.click()
    URL.revokeObjectURL(url)
  },
  previewImport: async (evaluationId: string, file: File) => {
    const data = new FormData()
    data.append('file', file)
    const response = await fetch(`${apiUrl}/enseignants/me/evaluations/${evaluationId}/import/preview`, {
      method: 'POST',
      headers: authorization ? { Authorization: authorization } : {},
      body: data,
    })
    if (!response.ok) throw new Error(extractErrorMessage(await response.text(), response.status))
    return response.json() as Promise<{
      validCount: number
      blockingErrors: { line: number; message: string }[]
      warnings: { line: number; matricule?: string; message: string }[]
      previewRows: { line: number; matricule: string; nom: string; prenoms: string; score: number | string; absenceStatus: string }[]
    }>
  },
  confirmImport: async (evaluationId: string, file: File) => {
    const data = new FormData()
    data.append('file', file)
    const response = await fetch(`${apiUrl}/enseignants/me/evaluations/${evaluationId}/import`, {
      method: 'POST',
      headers: authorization ? { Authorization: authorization } : {},
      body: data,
    })
    if (!response.ok) throw new Error(extractErrorMessage(await response.text(), response.status))
    return response.json() as Promise<{ saved: number; status: string }>
  },
}

export type Dashboard = {
  academicYear: string
  students: number
  teachers: number
  programmes: number
  plannedCourses: number
  agenda: AgendaItem[]
}

const apiUrl = import.meta.env.VITE_API_URL ?? 'http://localhost:8080/api'
const authorizationStorageKey = 'eniabt.api.authorization'
const studentLoginStorageKey = 'eniabt.student.login'
let authorization = ''

export function setApiCredentials(login: string, password: string) {
  authorization = `Basic ${btoa(`${login}:${password}`)}`
  window.sessionStorage.removeItem(authorizationStorageKey)
  window.sessionStorage.removeItem(studentLoginStorageKey)
}

export function setPortalCredentials(login: string, password: string) {
  setApiCredentials(login, password)
  window.sessionStorage.setItem(authorizationStorageKey, authorization)
  window.sessionStorage.setItem(studentLoginStorageKey, login)
}

export function setStudentPortalCredentials(login: string, password: string) {
  setPortalCredentials(login, password)
}

export function restorePortalCredentials(): string | null {
  authorization = window.sessionStorage.getItem(authorizationStorageKey) ?? ''
  const login = window.sessionStorage.getItem(studentLoginStorageKey) ?? ''
  return authorization ? login : null
}

export function restoreStudentPortalCredentials(): string | null {
  return restorePortalCredentials()
}

export function clearApiCredentials() {
  authorization = ''
  window.sessionStorage.removeItem(authorizationStorageKey)
  window.sessionStorage.removeItem(studentLoginStorageKey)
}

export function isServiceUnavailableError(reason: unknown): boolean {
  if (!(reason instanceof Error)) return false
  return reason.message.includes('Service momentanément indisponible')
}

export async function getDashboard(): Promise<Dashboard> {
  return request<Dashboard>('/dashboard')
}

export type Department = { id: string; code: string; libelle: string; actif: boolean }
export type DepartmentOverview = {
  department: { id: string; code: string; label: string }
  roleLabel: string
  activePrograms: number
  validatedEnrollments: number
  activeTeachers: number
  courseUnits: number
}
export type DepartmentProgram = {
  id: string
  code: string
  version: string
  status: string
  filiere_id: string
  classe_id: string
  effective_from: string
  effective_until: string | null
  filiere: string
  classe: string
  course_units: number
}
export type DepartmentReferences = {
  filieres: { id: string; code: string; label: string }[]
  classes: { id: string; code: string; label: string; cycle: string; niveau: string }[]
  availableTeachers: { id: string; code: string; nom: string; prenoms: string }[]
  canManageDepartmentTeachers: boolean
  canActivatePrograms: boolean
  teachers: { id: string; code: string; nom: string; prenoms: string }[]
  courseUnits: { id: string; code: string; label: string }[]
}
export type DepartmentAssignment = {
  id: string
  teacher_id: string
  teacher_code: string
  nom: string
  prenoms: string
  course_unit_id: string
  course_code: string
  course_label: string
  duty: string
  valid_from: string
  valid_until: string | null
  status: string
}
export type EnrollmentReferences = {
  programs: {
    id: string
    code: string
    version: string
    class_id: string
    class_code: string
    class_label: string
  }[]
  promotions: {
    id: string
    code: string
    label: string
    academic_year_id: string
    academic_year: string
    class_id: string
    class_code: string
    class_label: string
  }[]
  groups: { id: string; class_id: string; code: string; label: string }[]
}
export type DepartmentEnrollment = {
  enrollment_id: string
  student_id: string
  matricule: string
  nom: string
  prenoms: string
  email: string | null
  reference: string
  enrolled_at: string
  status: string
  academic_year: string
  program_id: string
  program_code: string
  program_version: string
  promotion_id: string
  promotion_code: string
  promotion_label: string
  class_id: string
  class_code: string
  class_label: string
  group_id: string | null
  group_code: string | null
  group_label: string | null
  placement_from: string
  placement_until: string | null
}
export type DepartmentStudentRecord = {
  id: string
  matricule: string
  nom: string
  prenoms: string
  email: string | null
}
export type ProgrammeInput = {
  code: string
  version: string
  filiereId: string
  classeId: string
  effectiveFrom: string
  effectiveUntil: string | null
  status: 'BROUILLON' | 'INACTIF'
}
export type AssignmentInput = {
  teacherId: string
  courseUnitId: string
  duty: 'COORDINATOR' | 'LECTURER' | 'ASSISTANT' | 'OTHER'
  validFrom: string
  validUntil: string | null
}

export const departmentApi = {
  list: () => request<Department[]>('/referentiel/departements'),
  overview: (id: string) => request<DepartmentOverview>(`/departements/${id}/overview`),
  references: (id: string) => request<DepartmentReferences>(`/departements/${id}/references`),
  programmes: (id: string) => request<DepartmentProgram[]>(`/departements/${id}/programmes`),
  assignments: (id: string) => request<DepartmentAssignment[]>(`/departements/${id}/affectations`),
  pilotageHeadcounts: (id: string, params?: { anneeId?: string; filiereId?: string; classeId?: string; statut?: string }) => {
    const q = new URLSearchParams()
    if (params?.anneeId) q.set('anneeId', params.anneeId)
    if (params?.filiereId) q.set('filiereId', params.filiereId)
    if (params?.classeId) q.set('classeId', params.classeId)
    if (params?.statut) q.set('statut', params.statut)
    const qs = q.toString()
    return request<{
      totalActifs: number
      dossiersIncomplets: number
      statutFiltre: string
      parFiliere: { id: string; code: string; label: string; total: number }[]
      parClasse: { id: string; code: string; label: string; niveau: number; total: number }[]
      parGroupe: { code: string; label: string; total: number }[]
      evolutionAnnuelle: { id: string; annee: string; total: number }[]
    }>(`/departements/${id}/pilotage/effectifs${qs ? `?${qs}` : ''}`)
  },
  pilotageStudents: (id: string, params?: { filiereId?: string; classeId?: string; statut?: string; q?: string; page?: number; size?: number }) => {
    const query = new URLSearchParams()
    if (params?.filiereId) query.set('filiereId', params.filiereId)
    if (params?.classeId) query.set('classeId', params.classeId)
    if (params?.statut) query.set('statut', params.statut)
    if (params?.q) query.set('q', params.q)
    if (params?.page !== undefined) query.set('page', String(params.page))
    if (params?.size !== undefined) query.set('size', String(params.size))
    const qs = query.toString()
    return request<{
      items: {
        inscription_id: string
        numero_inscription: string
        statut_inscription: string
        etudiant_id: string
        matricule: string
        nom: string
        prenoms: string
        annee: string
        filiere: string
        parcours: string | null
        classe_code: string
        classe: string
        niveau: number
        groupe_code: string | null
        programme_code: string
      }[]
      total: number
      page: number
      size: number
    }>(`/departements/${id}/pilotage/etudiants${qs ? `?${qs}` : ''}`)
  },
  pilotageGradeProgression: (id: string, page = 0, size = 25) =>
    request<{
      items: {
        evaluation_id: string
        evaluation_libelle: string
        date_evaluation: string
        code_ec: string
        ec_intitule: string
        programme_code: string
        enseignant: string
        statut_soumission: string
        attendus: number
        recus: number
        absences_justifiees: number
      }[]
      total: number
      page: number
      size: number
    }>(`/departements/${id}/pilotage/progression-notes?page=${page}&size=${size}`),
  enrollmentReferences: (id: string) => request<EnrollmentReferences>(`/departements/${id}/scolarite/references`),
  studentRecords: (id: string) => request<DepartmentStudentRecord[]>(`/departements/${id}/scolarite/dossiers`),
  enrollmentStudentDetail: (id: string, studentId: string) =>
    request<{
      student: { id: string; matricule: string; nom: string; prenoms: string; email: string | null; statut: string }
      enrollments: {
        enrollment_id: string
        reference: string
        enrolled_at: string
        status: string
        academic_year: string
        program_code: string
        program_version: string
        promotion_code: string
        promotion_label: string
        class_code: string
        class_label: string
        group_code: string | null
        group_label: string | null
      }[]
      courseEnrollments: {
        id: string
        origin: string
        status: string
        academic_year: string
        ue_code: string
        ue_label: string
        ec_code: string
        ec_label: string
      }[]
    }>(`/departements/${id}/scolarite/dossiers/${studentId}`),
  enrollments: (id: string) => request<DepartmentEnrollment[]>(`/departements/${id}/scolarite/inscriptions`),
  createEnrollment: (id: string, input: {
    studentId?: string
    nom?: string
    prenoms?: string
    dateNaissance?: string | null
    email?: string | null
    telephone?: string | null
    promotionId: string
    programId: string
    groupId?: string | null
    enrolledAt: string
  }) => request<{
    studentId: string
    matricule: string
    enrollmentId: string
    reference: string
    status: string
  }>(`/departements/${id}/scolarite/inscriptions`, { method: 'POST', body: JSON.stringify(input) }),
  validateEnrollment: (id: string, enrollmentId: string) =>
    request<{ enrollmentId: string; status: string; coursesEnrolled: number }>(
      `/departements/${id}/scolarite/inscriptions/${enrollmentId}/validation`,
      { method: 'PUT' },
    ),
  transferEnrollment: (id: string, enrollmentId: string, input: {
    programId: string
    promotionId: string
    groupId?: string | null
    effectiveOn: string
    reason: string
  }) => request<{
    enrollmentId: string
    placementId: string
    programId: string
    promotionId: string
    effectiveOn: string
    status: string
  }>(`/departements/${id}/scolarite/inscriptions/${enrollmentId}/transferts`, {
    method: 'POST',
    body: JSON.stringify(input),
  }),
  createGroup: (id: string, classId: string, input: { code: string; label: string }) =>
    request<{ id: string; classId: string; code: string; label: string }>(
      `/departements/${id}/scolarite/classes/${classId}/groupes`,
      { method: 'POST', body: JSON.stringify(input) },
    ),
  createProgramme: (id: string, input: ProgrammeInput) => request<{ id: string; status: string }>(`/departements/${id}/programmes`, { method: 'POST', body: JSON.stringify(input) }),
  updateProgramme: (id: string, programmeId: string, input: ProgrammeInput) => request<{ id: string; status: string }>(`/departements/${id}/programmes/${programmeId}`, { method: 'PUT', body: JSON.stringify(input) }),
  createAssignment: (id: string, input: AssignmentInput) => request<{ id: string; status: string }>(`/departements/${id}/affectations`, { method: 'POST', body: JSON.stringify(input) }),
}

export type WorkflowReferences = {
  academicYears: { id: string; label: string }[]
  evaluationTypes: { id: string; code: string; categorie: string | null; label: string }[]
  teachingAssignments: { id: string; course_code: string; course_label: string; teacher: string }[]
}
export type GradeCampaign = {
  id: string
  libelle: string
  annee_id: string
  annee: string
  date_ouverture: string
  date_fermeture: string
  statut: string
  created_by?: string | null
  submissions: number
  evaluations: number
}
export type DepartmentEvaluation = {
  id: string
  teacher_id: string
  libelle: string
  date_evaluation: string
  bareme: number
  session: string | null
  statut: string
  type_evaluation: string
  course_code: string
  course_label: string
  teacher: string
  grades: number
}
export type GradeSubmission = {
  id: string
  statut: string
  date_depot: string
  numero_version: number
  campagne_id: string | null
  campagne: string | null
  evaluation: string
  course_code: string
  teacher: string
  lines_read: number
  valid_lines: number
  error_lines: number
}
export type TeacherGradeSubmission = {
  id: string
  statut: string
  date_soumission: string
  date_decision: string | null
  commentaire_decision: string | null
  evaluation_id: string
  evaluation: string
  course_code: string
  course_label: string
  teacher_code: string
  teacher_last_name: string
  teacher_first_names: string
  lines: number
}
export type TeacherCorrectionAuthorization = {
  id: string
  evaluation_id: string
  enseignant_id: string
  motif: string
  date_debut: string
  date_expiration: string
  date_fermeture: string | null
  evaluation: string
  course_code: string
  teacher_code: string
  teacher_last_name: string
  teacher_first_names: string
  author_login?: string | null
  status: string
}
export type PlanningReferences = {
  academicYears: { id: string; label: string }[]
  promotions: { id: string; code: string; label: string; annee_id: string }[]
  teachers: { id: string; code: string; nom: string; prenoms: string }[]
  courseUnits: { id: string; code: string; label: string }[]
  rooms: { id: string; code: string; label: string; capacity: number }[]
  timeSlots: { id: string; weekday: number; starts_at: string; ends_at: string; label: string }[]
}
export type PlannedSession = {
  id: string
  date_seance: string
  type_seance: string
  statut: string
  heure_debut: string
  heure_fin: string
  course_code: string
  course: string
  promotion: string
  teacher: string
  room: string
}
export type DepartmentRequest = {
  id: string
  reference_unique: string
  objet: string
  description: string | null
  date_creation: string
  priorite: string
  statut_courant: string
  type_demande: string
  matricule: string
  nom: string
  prenoms: string
}
export type DepartmentReportCourseProgress = {
  code_ec: string
  course_title: string
  teacher_name: string
  filiere_code: string
  semester_label: string | null
  evaluations_count: number
  expected_grades: number
  entered_grades: number
  validated_grades: number
  completion_rate: number
}
export type DepartmentReportDeliberation = {
  id: string
  academic_year: string
  semester_label: string
  session_type: string
  status: string
  date_deliberation: string
  total_students: number
  validated_students: number
  retake_students: number
  success_rate: number
}
export type ArchivedDepartmentReportSummary = {
  id: string
  titre: string
  annee_id: string | null
  annee_libelle: string | null
  semestre_id: string | null
  semestre_libelle: string | null
  filiere_id: string | null
  filiere_code: string | null
  periode_libelle: string
  version_num: number
  date_generation: string
  archive_le: string
  author_login: string
  grade_completion_rate: number
  deliberation_success_rate: number
}
export type ArchivedDepartmentReportDetail = {
  id: string
  titre: string
  periode_libelle: string
  version_num: number
  date_generation: string
  author_login: string
  report: DepartmentReport
}
export type DepartmentReport = {
  generatedAt: string
  department: { id: string; code: string; label: string }
  students: number
  validatedEnrollments: number
  activeTeachers: number
  activePrograms: number
  plannedSessions: number
  openRequests: number
  gradeSubmissionsPending: number
  filterOptions?: {
    academicYears: { id: string; label: string }[]
    semesters: { id: string; code: string; label: string }[]
    filieres: { id: string; code: string; label: string }[]
  }
  courseProgress?: DepartmentReportCourseProgress[]
  gradeCompletionRate?: number
  deliberationsSummary?: DepartmentReportDeliberation[]
  deliberationSuccessRate?: number
  requestsSummary?: { total: number; open: number; resolved: number; resolutionRate: number }
  appealsSummary?: { total: number; pending: number; accepted: number; rejected: number }
}
export type DepartmentSemester = {
  id: string
  code: string
  libelle: string
  annee_id: string
  annee: string
  date_debut: string
  date_fin: string
}
export type CurriculumModule = {
  ue_element_id: string
  code_ec: string
  intitule: string
  credits: number
  coefficient: number | null
  code_ue: string
  ue_intitule: string
  programme: string
  version: string
}
export type GradeDeliberation = {
  id: string
  semestre_id: string
  semestre: string
  semestre_libelle: string
  annee: string
  date_deliberation: string
  date_limite_reclamation: string
  statut: string
  effectif: number
}
export type GradeAppeal = {
  id: string
  reference_unique: string
  motif: string
  statut: string
  date_creation: string
  commentaire_decision: string | null
  matricule: string
  nom: string
  prenoms: string
  code_ec: string
  module: string
  semestre_id: string
  pieces: number
  piece_id: string | null
  piece_name: string | null
}
export type AppealAssessment = {
  note_id: string
  evaluation_id: string
  evaluation: string
  categorie: string
  session: string
  note_actuelle: number
  bareme: number
}
export type RetakeSchedule = {
  id: string
  annee_id: string
  annee: string
  date_session: string
  date_definition: string
}
export type PublishedStudentResult = {
  result_id: string
  semester_id: string
  semester_code: string
  semester: string
  academic_year: string
  code_ue?: string
  ue_intitule?: string
  code_ec: string
  module: string
  mcc: number
  nef: number
  moyenne: number
  coefficient: number
  credits_prevus?: number
  credits_obtenus: number
  module_status: string
  moyenne_semestre: number
  semester_credits_expected: number
  semester_credits_earned: number
  deliberation_id: string
  appeal_deadline: string
  appeal_count: number
}
export type DepartmentProclamation = {
  deliberation: {
    id: string
    statut: string
    date_deliberation: string
    date_limite_reclamation: string
    semestre: string
    semestre_libelle: string
    annee: string
    departement_code: string
    departement: string
  }
  modules: {
    ue_element_id: string
    code_ue: string
    ue_intitule: string
    code_ec: string
    ec_intitule: string
    coefficient: number
    credits_prevus: number
  }[]
  students: {
    inscription_id: string
    matricule: string
    nom: string
    prenoms: string
    moyenne_semestre: number | null
    credits_prevus: number
    credits_obtenus: number
    reste_credits: number
    statut: string
    results: {
      ue_element_id: string
      code_ec: string
      mcc: number | null
      nef: number | null
      moyenne: number | null
      coefficient: number
      credits_obtenus: number
      statut_validation: string
    }[]
  }[]
}
export type StudentGradeAppeal = {
  id: string
  reference_unique: string
  resultat_ec_id: string
  motif: string
  statut: string
  date_creation: string
  commentaire_decision: string | null
  code_ec: string
  module: string
}
export type StudentAnnouncement = {
  id: string
  titre: string
  contenu: string
  date_publication: string
  date_fin: string | null
  departement: string | null
}
export type StudentTimetableSession = {
  id: string
  date_seance: string
  type_seance: string
  statut: string
  heure_debut: string
  heure_fin: string
  code_ec: string
  cours: string
  promotion_code: string
  promotion: string
  code_salle: string
  salle: string
  departement: string
}
export type PortalNotification = {
  id: string
  annonce_id: string | null
  demande_id: string | null
  contenu: string
  date_creation: string
  date_lecture: string | null
  statut: string
  titre_annonce: string | null
}
export type ManagedAnnouncement = {
  id: string
  departement_id: string | null
  departement: string | null
  titre: string
  contenu: string
  statut: string
  date_creation: string
  date_publication: string | null
  date_debut: string
  date_fin: string | null
}

export type DepartmentGradeEntry = {
  id: string
  valeur: number
  statut_note: string
  source_saisie: string
  date_saisie: string
  matricule: string
  nom: string
  prenoms: string
  class_code: string
  class_label: string
  teacher_id: string
  teacher: string
  evaluation_id: string
  evaluation_label: string
  bareme: number
  session: string
  evaluation_type: string
  course_code: string
  course_label: string
}

export const departmentWorkflowApi = {
  references: (id: string) => request<WorkflowReferences>(`/departements/${id}/workflows/references`),
  campaigns: (id: string) => request<GradeCampaign[]>(`/departements/${id}/campagnes`),
  createCampaign: (id: string, input: { label: string; academicYearId: string; opensAt: string; closesAt: string }) =>
    request<{ id: string; label?: string; status: string }>(`/departements/${id}/campagnes`, { method: 'POST', body: JSON.stringify(input) }),
  updateCampaign: (id: string, campaignId: string, input: { label: string; academicYearId: string; opensAt: string; closesAt: string }) =>
    request<{ id: string; label: string; status: string }>(`/departements/${id}/campagnes/${campaignId}`, { method: 'PUT', body: JSON.stringify(input) }),
  changeCampaignStatus: (id: string, campaignId: string, status: string) =>
    request<{ id: string; label?: string; status: string }>(`/departements/${id}/campagnes/${campaignId}/statut`, { method: 'PUT', body: JSON.stringify({ status }) }),
  evaluations: (id: string) => request<DepartmentEvaluation[]>(`/departements/${id}/evaluations`),
  grades: (id: string, params?: { classCode?: string; teacherId?: string; evaluationId?: string; status?: string }) => {
    const query = new URLSearchParams()
    if (params?.classCode) query.set('classCode', params.classCode)
    if (params?.teacherId) query.set('teacherId', params.teacherId)
    if (params?.evaluationId) query.set('evaluationId', params.evaluationId)
    if (params?.status) query.set('status', params.status)
    const suffix = query.toString() ? `?${query.toString()}` : ''
    return request<DepartmentGradeEntry[]>(`/departements/${id}/notes${suffix}`)
  },
  createEvaluation: (id: string, input: { assignmentId: string; typeId: string; title: string; date: string; scale: number; session: string }) =>
    request<{ id: string; status: string }>(`/departements/${id}/evaluations`, { method: 'POST', body: JSON.stringify(input) }),
  createCourseEvaluationBundle: (id: string, input: { assignmentId: string; date: string; session: string }) =>
    request<{ created: number; skipped: number; hasTp: boolean }>(`/departements/${id}/evaluations/lot-cours`, {
      method: 'POST',
      body: JSON.stringify(input),
    }),
  downloadEvaluationTemplate: async (id: string, evaluationId: string) => {
    const response = await fetch(`${apiUrl}/departements/${id}/evaluations/${evaluationId}/modele`, {
      headers: authorization ? { Authorization: authorization } : {},
    })
    if (!response.ok) throw new Error(extractErrorMessage(await response.text(), response.status))
    const blob = await response.blob()
    const url = URL.createObjectURL(blob)
    const link = document.createElement('a')
    link.href = url
    link.download = `modele-notes-${evaluationId.slice(0, 8)}.csv`
    link.click()
    URL.revokeObjectURL(url)
  },
  previewImportGrades: async (id: string, evaluationId: string, file: File) => {
    const data = new FormData()
    data.append('file', file)
    const response = await fetch(`${apiUrl}/departements/${id}/evaluations/${evaluationId}/import/preview`, {
      method: 'POST',
      headers: authorization ? { Authorization: authorization } : {},
      body: data,
    })
    if (!response.ok) throw new Error(extractErrorMessage(await response.text(), response.status))
    return response.json() as Promise<{
      validCount: number
      blockingErrors: { line: number; message: string }[]
      warnings: { line: number; message: string }[]
      previewRows: { line: number; matricule: string; nom: string; prenoms: string; score: number }[]
    }>
  },
  importGrades: async (id: string, evaluationId: string, campaignId: string, file: File) => {
    const data = new FormData()
    data.append('file', file)
    const response = await fetch(`${apiUrl}/departements/${id}/evaluations/${evaluationId}/import?campaignId=${encodeURIComponent(campaignId)}`, {
      method: 'POST',
      headers: authorization ? { Authorization: authorization } : {},
      body: data,
    })
    if (!response.ok) throw new Error(extractErrorMessage(await response.text(), response.status))
    return response.json() as Promise<{ importId: string; status: string; validLines: number; rejectedLines: number }>
  },
  submissions: (id: string) => request<GradeSubmission[]>(`/departements/${id}/soumissions`),
  teacherSubmissions: (id: string) =>
    request<TeacherGradeSubmission[]>(`/departements/${id}/enseignant/soumissions`),
  decideTeacherSubmission: (id: string, submissionId: string, decision: 'VALIDER' | 'RETOURNER', comment: string) =>
    request<{ id: string; status: string }>(
      `/departements/${id}/enseignant/soumissions/${submissionId}/decision`,
      { method: 'PUT', body: JSON.stringify({ decision, comment }) },
    ),
  correctionAuthorizations: (id: string) =>
    request<TeacherCorrectionAuthorization[]>(`/departements/${id}/enseignant/autorisations`),
  authorizeTeacherCorrection: (id: string, input: {
    teacherId: string; evaluationId: string; startsAt: string; expiresAt: string; reason: string
  }) =>
    request<{ id: string; status: string }>(`/departements/${id}/enseignant/autorisations`, {
      method: 'POST', body: JSON.stringify(input),
    }),
  closeTeacherCorrection: (id: string, authorizationId: string) =>
    request<{ id: string; status: string }>(
      `/departements/${id}/enseignant/autorisations/${authorizationId}/fermeture`,
      { method: 'PUT' },
    ),
  decideSubmission: (id: string, importId: string, decision: 'VALIDER' | 'REJETER', comment: string) =>
    request<{ id: string; status: string }>(`/departements/${id}/soumissions/${importId}/decision`, { method: 'PUT', body: JSON.stringify({ decision, comment }) }),
  semesters: (id: string) => request<DepartmentSemester[]>(`/departements/${id}/semestres`),
  curriculum: (id: string, semesterId: string) =>
    request<CurriculumModule[]>(`/departements/${id}/semestres/${semesterId}/maquette`),
  setCoefficient: (id: string, ueElementId: string, coefficient: number) =>
    request(`/departements/${id}/ue-elements/${ueElementId}/coefficient`, { method: 'PUT', body: JSON.stringify({ coefficient }) }),
  deliberations: (id: string) => request<GradeDeliberation[]>(`/departements/${id}/deliberations`),
  proclamation: (id: string, deliberationId: string) =>
    request<DepartmentProclamation>(`/departements/${id}/deliberations/${deliberationId}/proclamation`),
  calculateDeliberation: (id: string, semesterId: string, appealDeadline: string) =>
    request<{ id: string; status: string; students: number; modules: number }>(
      `/departements/${id}/semestres/${semesterId}/deliberations`,
      { method: 'POST', body: JSON.stringify({ appealDeadline }) },
    ),
  publishDeliberation: (id: string, deliberationId: string) =>
    request<{ id: string; status: string }>(`/departements/${id}/deliberations/${deliberationId}/publication`, { method: 'PUT' }),
  gradeAppeals: (id: string) => request<GradeAppeal[]>(`/departements/${id}/reclamations`),
  appealAssessments: (id: string, appealId: string) =>
    request<AppealAssessment[]>(`/departements/${id}/reclamations/${appealId}/evaluations`),
  decideGradeAppeal: (
    id: string, appealId: string, decision: 'ACCEPTER' | 'REJETER', comment: string,
    correction?: { noteId: string; correctedValue: number },
  ) =>
    request<{ id: string; status: string }>(`/departements/${id}/reclamations/${appealId}/decision`, {
      method: 'PUT', body: JSON.stringify({
        decision, comment, noteId: correction?.noteId, correctedValue: correction?.correctedValue,
      }),
    }),
  retakeSchedules: (id: string) => request<RetakeSchedule[]>(`/departements/${id}/rattrapages`),
  setRetakeSchedule: (id: string, yearId: string, dateSession: string) =>
    request<{ id: string; status: string; dateSession: string }>(`/departements/${id}/annees/${yearId}/rattrapage`, {
      method: 'PUT', body: JSON.stringify({ dateSession }),
    }),
  downloadAppealAttachment: async (id: string, appealId: string, pieceId: string, fileName: string) => {
    const response = await fetch(`${apiUrl}/departements/${id}/reclamations/${appealId}/pieces/${pieceId}`, {
      headers: authorization ? { Authorization: authorization } : {},
    })
    if (!response.ok) throw new Error((await response.text()) || 'Téléchargement de la pièce jointe impossible.')
    const blob = await response.blob()
    const url = URL.createObjectURL(blob)
    const anchor = document.createElement('a')
    anchor.href = url
    anchor.download = fileName
    anchor.click()
    URL.revokeObjectURL(url)
  },
  planningReferences: (id: string) => request<PlanningReferences>(`/departements/${id}/planification/options`),
  sessions: (id: string) => request<PlannedSession[]>(`/departements/${id}/seances`),
  publishSession: (id: string, sessionId: string, status: 'CONFIRMEE' | 'PUBLIEE') =>
    request<{ id: string; status: string }>(`/departements/${id}/seances/${sessionId}/publication`, {
      method: 'PUT', body: JSON.stringify({ status }),
    }),
  createSession: (id: string, input: {
    academicYearId: string; promotionId: string; teacherId: string; courseUnitId: string
    roomId: string; timeSlotId: string; date: string; sessionType: string
  }) => request<{ id: string; scheduleId: string; status: string }>(`/departements/${id}/seances`, { method: 'POST', body: JSON.stringify(input) }),
  requests: (id: string) => request<DepartmentRequest[]>(`/departements/${id}/demandes`),
  changeRequestStatus: (id: string, requestId: string, status: string, reason: string) =>
    request<{ id: string; status: string }>(`/departements/${id}/demandes/${requestId}/statut`, { method: 'PUT', body: JSON.stringify({ status, reason }) }),
  requestMessages: (id: string, requestId: string) =>
    request<RequestMessage[]>(`/departements/${id}/demandes/${requestId}/messages`),
  requestHistory: (id: string, requestId: string) =>
    request<RequestStatusHistory[]>(`/departements/${id}/demandes/${requestId}/historique`),
  sendRequestMessage: (id: string, requestId: string, content: string, type: 'MESSAGE' | 'DEMANDE_COMPLEMENT') =>
    request<{ id: string; status: string }>(`/departements/${id}/demandes/${requestId}/messages`, {
      method: 'POST', body: JSON.stringify({ content, type }),
    }),
  requestAttachments: (id: string, requestId: string) =>
    request<RequestAttachment[]>(`/departements/${id}/demandes/${requestId}/pieces`),
  uploadRequestAttachment: async (id: string, requestId: string, file: File, comment: string) => {
    const data = new FormData()
    data.append('file', file)
    if (comment.trim()) data.append('comment', comment.trim())
    const response = await fetch(`${apiUrl}/departements/${id}/demandes/${requestId}/pieces`, {
      method: 'POST', headers: authorization ? { Authorization: authorization } : {}, body: data,
    })
    if (!response.ok) throw new Error((await response.text()) || 'Ajout de la pièce jointe impossible.')
    return response.json() as Promise<{ id: string; status: string }>
  },
  downloadRequestAttachment: (id: string, requestId: string, attachmentId: string, fileName: string) =>
    downloadRequestAttachment(`/departements/${id}/demandes/${requestId}/pieces/${attachmentId}`, fileName),
  archiveRequest: (id: string, requestId: string) =>
    request<{ id: string; archived: boolean }>(`/departements/${id}/demandes/${requestId}/archivage`, { method: 'PUT' }),
  restoreRequest: (id: string, requestId: string) =>
    request<{ id: string; archived: boolean }>(`/departements/${id}/demandes/${requestId}/restauration`, { method: 'PUT' }),
  archiveCampaign: (id: string, campaignId: string) =>
    request<{ id: string; archived: boolean }>(`/departements/${id}/campagnes/${campaignId}/archivage`, { method: 'PUT' }),
  restoreCampaign: (id: string, campaignId: string) =>
    request<{ id: string; archived: boolean }>(`/departements/${id}/campagnes/${campaignId}/restauration`, { method: 'PUT' }),
  archiveAuthorization: (id: string, authorizationId: string) =>
    request<{ id: string; archived: boolean }>(`/departements/${id}/enseignant/autorisations/${authorizationId}/archivage`, { method: 'PUT' }),
  restoreAuthorization: (id: string, authorizationId: string) =>
    request<{ id: string; archived: boolean }>(`/departements/${id}/enseignant/autorisations/${authorizationId}/restauration`, { method: 'PUT' }),
  archiveSubmission: (id: string, importId: string) =>
    request<{ id: string; archived: boolean }>(`/departements/${id}/soumissions/${importId}/archivage`, { method: 'PUT' }),
  restoreSubmission: (id: string, importId: string) =>
    request<{ id: string; archived: boolean }>(`/departements/${id}/soumissions/${importId}/restauration`, { method: 'PUT' }),
  archiveAnnouncement: (id: string, announcementId: string) =>
    request<{ id: string; archived: boolean }>(`/departements/${id}/annonces/${announcementId}/archivage`, { method: 'PUT' }),
  restoreAnnouncement: (id: string, announcementId: string) =>
    request<{ id: string; archived: boolean }>(`/departements/${id}/annonces/${announcementId}/restauration`, { method: 'PUT' }),
  archives: (id: string, params?: { type?: ArchiveType; periode?: ArchivePeriod; dateCible?: 'ARCHIVAGE' | 'ACTION'; dateDebut?: string; dateFin?: string; q?: string }) => {
    const query = new URLSearchParams()
    if (params?.type) query.set('type', params.type)
    if (params?.periode) query.set('periode', params.periode)
    if (params?.dateCible) query.set('dateCible', params.dateCible)
    if (params?.dateDebut) query.set('dateDebut', params.dateDebut)
    if (params?.dateFin) query.set('dateFin', params.dateFin)
    if (params?.q?.trim()) query.set('q', params.q.trim())
    const suffix = query.toString() ? `?${query.toString()}` : ''
    return request<DepartmentArchivesResponse>(`/departements/${id}/archives${suffix}`)
  },
  report: (id: string, params?: { academicYearId?: string; semesterId?: string; filiereId?: string }) => {
    const query = new URLSearchParams()
    if (params?.academicYearId) query.set('academicYearId', params.academicYearId)
    if (params?.semesterId) query.set('semesterId', params.semesterId)
    if (params?.filiereId) query.set('filiereId', params.filiereId)
    const suffix = query.toString() ? `?${query.toString()}` : ''
    return request<DepartmentReport>(`/departements/${id}/rapports${suffix}`)
  },
  archiveReport: (id: string, input: { title?: string; academicYearId?: string; semesterId?: string; filiereId?: string }) =>
    request<{ id: string; titre: string; version_num: number; periode_libelle: string }>(
      `/departements/${id}/rapports/archives`,
      { method: 'POST', body: JSON.stringify(input) },
    ),
  archivedReports: (id: string, params?: {
    academicYearId?: string
    semesterId?: string
    filiereId?: string
    periode?: ArchivePeriod
    dateDebut?: string
    dateFin?: string
    q?: string
  }) => {
    const query = new URLSearchParams()
    if (params?.academicYearId) query.set('academicYearId', params.academicYearId)
    if (params?.semesterId) query.set('semesterId', params.semesterId)
    if (params?.filiereId) query.set('filiereId', params.filiereId)
    if (params?.periode) query.set('periode', params.periode)
    if (params?.dateDebut) query.set('dateDebut', params.dateDebut)
    if (params?.dateFin) query.set('dateFin', params.dateFin)
    if (params?.q?.trim()) query.set('q', params.q.trim())
    const suffix = query.toString() ? `?${query.toString()}` : ''
    return request<ArchivedDepartmentReportSummary[]>(`/departements/${id}/rapports/archives${suffix}`)
  },
  archivedReportDetail: (id: string, reportId: string) =>
    request<ArchivedDepartmentReportDetail>(`/departements/${id}/rapports/archives/${reportId}`),
}

export type ArchiveType = 'TOUS' | 'ANNONCE' | 'AUTORISATION' | 'CAMPAGNE' | 'IMPORT' | 'DEMANDE'
export type ArchivePeriod = 'TOUTES' | 'JOUR' | 'SEMAINE' | 'MOIS' | 'ANNEE' | 'PERSONNALISEE'
export type DepartmentArchiveItem = {
  id: string
  type: Exclude<ArchiveType, 'TOUS'>
  type_label: string
  title: string
  subtitle: string
  status: string
  created_at: string
  archived_at: string
  archived_by: string
}
export type DepartmentArchivesResponse = {
  items: DepartmentArchiveItem[]
  countsByType: Record<ArchiveType, number>
}

export type PortalNotificationItem = {
  id: string
  canal: string
  titre: string
  message: string
  objet_type: string | null
  objet_id: string | null
  type_code: string
  type_label: string
  statut: 'NON_LUE' | 'LUE'
  date_creation: string
  date_lecture: string | null
  archive_le: string | null
  masquee_le: string | null
  archived: boolean
  hidden: boolean
}

export type PortalNotificationsResponse = {
  items: PortalNotificationItem[]
  unreadCount: number
  activeCount: number
  archivedCount: number
  types: { code: string; label: string }[]
}

export const notificationsApi = {
  list: (params?: {
    vue?: 'ACTIVES' | 'ARCHIVES' | 'TOUTES'
    statut?: 'TOUS' | 'NON_LUE' | 'LUE'
    type?: string
    periode?: ArchivePeriod
    dateDebut?: string
    dateFin?: string
    q?: string
  }) => {
    const query = new URLSearchParams()
    if (params?.vue) query.set('vue', params.vue)
    if (params?.statut) query.set('statut', params.statut)
    if (params?.type) query.set('type', params.type)
    if (params?.periode) query.set('periode', params.periode)
    if (params?.dateDebut) query.set('dateDebut', params.dateDebut)
    if (params?.dateFin) query.set('dateFin', params.dateFin)
    if (params?.q?.trim()) query.set('q', params.q.trim())
    const suffix = query.toString() ? `?${query.toString()}` : ''
    return request<PortalNotificationsResponse>(`/notifications${suffix}`)
  },
  markRead: (id: string) =>
    request<{ id: string; status: string }>(`/notifications/${id}/lecture`, { method: 'PUT' }),
  markAllRead: () =>
    request<{ updated: number }>('/notifications/lecture-totale', { method: 'PUT' }),
  archive: (id: string) =>
    request<{ id: string; archived: boolean }>(`/notifications/${id}/archivage`, { method: 'PUT' }),
  hide: (id: string) =>
    request<{ id: string; hidden: boolean; archived: boolean }>(`/notifications/${id}/masquage`, { method: 'PUT' }),
  restore: (id: string) =>
    request<{ id: string; hidden: boolean; archived: boolean }>(`/notifications/${id}/restauration`, { method: 'PUT' }),
}

export type Resource = { name: string; label: string }
export type Column = { name: string; type: string; nullable: boolean; default_value: string | null }
export type StudentAccountOption = {
  id: string
  matricule: string
  nom: string
  prenoms: string
  email: string | null
}
export type LinkedStudentAccount = {
  id: string
  matricule: string
  nom: string
  prenoms: string
  login: string
}
export type TeacherAccountOption = {
  id: string
  code: string
  nom: string
  prenoms: string
  email: string | null
}
export type DepartmentHeadAccountOptions = {
  teachers: TeacherAccountOption[]
  departments: StudentRequestReference[]
}
export type TeacherAccountOptions = {
  teachers: TeacherAccountOption[]
  linked: (TeacherAccountOption & { login: string; account_status: string })[]
}
export type StudentRequestReference = {
  id: string
  code: string
  label: string
}
export type StudentRequest = {
  id: string
  reference: string
  subject: string
  description: string | null
  createdAt: string
  priority: string
  status: string
  type: string
  department: string | null
}
export type RequestMessage = {
  id: string
  contenu: string
  date_envoi: string
  type_echange: string
  auteur: string
}
export type RequestStatusHistory = {
  id: string
  ancien_statut: string | null
  nouveau_statut: string
  date_changement: string
  motif: string | null
  auteur: string | null
}
export type RequestAttachment = {
  id: string
  categorie_piece: string | null
  commentaire: string | null
  date_ajout: string
  statut_verification: string | null
  nom_original: string
  mime_type: string
  taille_octets: number
  ajoute_par: string | null
}

async function downloadRequestAttachment(path: string, fileName: string) {
  const response = await fetch(`${apiUrl}${path}`, {
    headers: authorization ? { Authorization: authorization } : {},
  })
  if (!response.ok) throw new Error((await response.text()) || 'Téléchargement de la pièce jointe impossible.')
  const url = URL.createObjectURL(await response.blob())
  const anchor = document.createElement('a')
  anchor.href = url
  anchor.download = fileName
  anchor.click()
  URL.revokeObjectURL(url)
}

function extractErrorMessage(raw: string, status: number): string {
  const frenchStatusFallback = () => {
    if (status === 401) return 'Identifiant ou mot de passe incorrect.'
    if (status === 403) return 'Ce compte ne dispose pas des droits nécessaires.'
    if (status === 404) return 'Élément demandé introuvable.'
    if (status === 409) return 'Cette opération est en conflit avec l’état actuel des données.'
    if (status >= 500) return 'Une erreur interne s’est produite. Veuillez réessayer ou contacter l’administrateur.'
    return `La demande n’a pas pu aboutir (code ${status}).`
  }
  const trimmed = raw.trim()
  if (trimmed.startsWith('{')) {
    try {
      const parsed = JSON.parse(trimmed) as { message?: unknown; error?: unknown }
      if (typeof parsed.message === 'string' && parsed.message.trim()) return parsed.message
      if (typeof parsed.error === 'string' && parsed.error.trim()) {
        const genericEnglish = ['Internal Server Error', 'Bad Request', 'Forbidden', 'Not Found', 'Conflict', 'Unauthorized']
        if (!genericEnglish.includes(parsed.error.trim())) {
          return parsed.error
        }
      }
      return frenchStatusFallback()
    } catch {
      // Fallback to status-based French message
    }
  }
  if (status === 401) return frenchStatusFallback()
  if (status === 403 && !trimmed) return frenchStatusFallback()
  if (status >= 500) return frenchStatusFallback()
  return trimmed && !['Internal Server Error', 'Bad Request', 'Not Found', 'Forbidden'].includes(trimmed)
    ? trimmed
    : frenchStatusFallback()
}

async function request<T>(path: string, init?: RequestInit): Promise<T> {
  let response: Response
  try {
    response = await fetch(`${apiUrl}${path}`, {
      headers: { 'Content-Type': 'application/json', ...(authorization ? { Authorization: authorization } : {}) },
      ...init,
    })
  } catch {
    throw new Error('Service momentanément indisponible. Vérifiez la connexion au serveur.')
  }
  if (!response.ok) {
    const detail = await response.text()
    throw new Error(extractErrorMessage(detail, response.status))
  }
  return response.status === 204 ? (undefined as T) : (response.json() as Promise<T>)
}

async function requestFormData<T>(path: string, body: FormData): Promise<T> {
  let response: Response
  try {
    response = await fetch(`${apiUrl}${path}`, {
      method: 'POST',
      headers: authorization ? { Authorization: authorization } : undefined,
      body,
    })
  } catch {
    throw new Error('Service momentanément indisponible. Vérifiez la connexion au serveur.')
  }
  if (!response.ok) {
    const detail = await response.text()
    throw new Error(extractErrorMessage(detail, response.status))
  }
  return response.json() as Promise<T>
}

async function requestBlob(path: string): Promise<Blob> {
  let response: Response
  try {
    response = await fetch(`${apiUrl}${path}`, {
      headers: authorization ? { Authorization: authorization } : undefined,
    })
  } catch {
    throw new Error('Service momentanément indisponible. Vérifiez la connexion au serveur.')
  }
  if (!response.ok) {
    const detail = await response.text()
    throw new Error(extractErrorMessage(detail, response.status))
  }
  return response.blob()
}

export type StudentImportPreviewRow = {
  lineNumber: number
  matricule: string
  nom: string
  prenoms: string
  dateNaissance: string
  email: string
  telephone: string
  suggestedLogin: string | null
  status: 'VALIDE' | 'EXISTANT' | 'ERREUR'
  errors: string[]
  existingAccountLogin: string | null
}

export type StudentImportPreviewResult = {
  totalRows: number
  validCount: number
  errorCount: number
  existingCount: number
  rows: StudentImportPreviewRow[]
}

export type StudentImportCredential = {
  matricule: string
  nom: string
  prenoms: string
  login: string
  email: string
  initialPassword: string
}

export type StudentImportCommitResult = {
  createdStudents: number
  createdAccounts: number
  skippedExisting: number
  credentials: StudentImportCredential[]
}

export type StudentRecord = {
  id: string
  matricule: string
  nom: string
  prenoms: string
  date_naissance: string | null
  email: string | null
  telephone: string | null
  statut: string
  account_id: string | null
  account_login: string | null
  account_statut: string | null
  account_last_login: string | null
  numero_inscription: string | null
  date_inscription: string | null
  enrollment_status: string | null
  academic_year: string | null
  department_code: string | null
  department: string | null
  filiere: string | null
  programme_code: string | null
  programme_version: string | null
  class_label: string | null
  class_level: string | null
}

export const administrationApi = {
  resources: () => request<Resource[]>('/admin/resources'),
  announcements: () => request<ManagedAnnouncement[]>('/admin/annonces'),
  createAnnouncement: (input: { title: string; content: string; startsAt: string; endsAt: string | null }) =>
    request<{ id: string; status: string }>('/admin/annonces', { method: 'POST', body: JSON.stringify(input) }),
  publishAnnouncement: (id: string) =>
    request<{ id: string; status: string }>(`/admin/annonces/${id}/publication`, { method: 'PUT' }),
  closeAnnouncement: (id: string) =>
    request<{ id: string; status: string }>(`/admin/annonces/${id}/cloture`, { method: 'PUT' }),
  columns: (resource: string) => request<Column[]>(`/admin/${resource}/columns`),
  rows: (resource: string) => request<Record<string, unknown>[]>(`/admin/${resource}`),
  create: (resource: string, values: Record<string, string>) => request(`/admin/${resource}`, { method: 'POST', body: JSON.stringify(values) }),
  update: (resource: string, id: string, values: Record<string, string>) => request(`/admin/${resource}/${id}`, { method: 'PUT', body: JSON.stringify(values) }),
  remove: (resource: string, id: string) => request<void>(`/admin/${resource}/${id}`, { method: 'DELETE' }),
  studentAccountOptions: () => request<StudentAccountOption[]>('/admin/student-accounts/options'),
  linkedStudentAccounts: () => request<LinkedStudentAccount[]>('/admin/student-accounts/linked'),
  createStudentAccount: (payload: { studentId: string; login: string; email: string; initialPassword: string }) =>
    request<{ id: string; login: string; student: Pick<StudentAccountOption, 'id' | 'matricule' | 'nom' | 'prenoms'>; role: string }>('/admin/student-accounts', {
      method: 'POST',
      body: JSON.stringify(payload),
    }),
  resetStudentPassword: (studentId: string, initialPassword: string) =>
    request<{ status: string }>(`/admin/student-accounts/${studentId}/password`, {
      method: 'PUT',
      body: JSON.stringify({ initialPassword }),
    }),
  teacherAccountOptions: () => request<TeacherAccountOptions>('/admin/teacher-accounts/options'),
  createTeacherAccount: (payload: { teacherId: string; login: string; email: string; initialPassword: string }) =>
    request<{ id: string; login: string; teacher: TeacherAccountOption; role: string }>('/admin/teacher-accounts', {
      method: 'POST',
      body: JSON.stringify(payload),
    }),
  departmentHeadAccountOptions: () => request<DepartmentHeadAccountOptions>('/admin/department-head-accounts/options'),
  createDepartmentHeadAccount: (payload: {
    teacherId: string
    departmentId: string
    login: string
    email: string
    initialPassword: string
    validFrom: string
    validUntil: string | null
    appointmentReference: string
  }) => request<{
    id: string
    login: string
    teacher: Pick<TeacherAccountOption, 'id' | 'code' | 'nom' | 'prenoms'>
    department: Pick<StudentRequestReference, 'id' | 'code' | 'label'>
    responsibilityId: string
    status: string
  }>('/admin/department-head-accounts', {
    method: 'POST',
    body: JSON.stringify(payload),
  }),
  listStudentRecords: (q = '') =>
    request<StudentRecord[]>(`/admin/students${q.trim() ? `?q=${encodeURIComponent(q.trim())}` : ''}`),
  findStudentDuplicates: (params: { matricule?: string; nom?: string; prenoms?: string; email?: string }) => {
    const search = new URLSearchParams()
    if (params.matricule) search.set('matricule', params.matricule)
    if (params.nom) search.set('nom', params.nom)
    if (params.prenoms) search.set('prenoms', params.prenoms)
    if (params.email) search.set('email', params.email)
    return request<{
      id: string
      matricule: string
      nom: string
      prenoms: string
      date_naissance: string | null
      email: string | null
      statut: string
      account_login: string | null
    }[]>(`/admin/students/duplicates?${search}`)
  },
  createStudentRecord: (payload: {
    matricule?: string
    nom: string
    prenoms: string
    dateNaissance?: string | null
    email?: string | null
    telephone?: string | null
  }) =>
    request<{ id: string; matricule: string; nom: string; prenoms: string; statut: string }>('/admin/students', {
      method: 'POST',
      body: JSON.stringify(payload),
    }),
  downloadStudentImportTemplate: (format: 'xlsx' | 'csv') =>
    requestBlob(`/admin/students/import/template?format=${format}`),
  previewStudentImport: (file: File, createAccounts: boolean) => {
    const formData = new FormData()
    formData.append('file', file)
    return requestFormData<StudentImportPreviewResult>(
      `/admin/students/import/preview?createAccounts=${createAccounts}`,
      formData,
    )
  },
  commitStudentImport: (file: File, createAccounts: boolean) => {
    const formData = new FormData()
    formData.append('file', file)
    return requestFormData<StudentImportCommitResult>(
      `/admin/students/import/commit?createAccounts=${createAccounts}`,
      formData,
    )
  },
  departmentHeadMandates: () =>
    request<{
      mandates: {
        id: string
        departement_id: string
        department_code: string
        department_label: string
        utilisateur_id: string
        login: string
        teacher_id: string | null
        teacher_code: string | null
        nom: string | null
        prenoms: string | null
        date_debut: string
        date_fin: string | null
        reference_nomination: string | null
        statut: string
      }[]
      eligibleTeachers: {
        id: string
        code: string
        nom: string
        prenoms: string
        email: string | null
        account_id: string | null
        account_login: string | null
        account_statut: string | null
      }[]
    }>('/admin/department-head-accounts/mandates'),
  handoverDepartmentHead: (payload: {
    teacherId: string
    departmentId: string
    login?: string
    email?: string
    initialPassword?: string
    validFrom: string
    validUntil: string | null
    appointmentReference: string
  }) =>
    request<{
      responsibilityId: string
      userId: string
      login: string
      closedPreviousMandates: number
      status: string
    }>('/admin/department-head-accounts/passation', {
      method: 'POST',
      body: JSON.stringify(payload),
    }),
}

export const departmentAnnouncementApi = {
  list: (departmentId: string) => request<ManagedAnnouncement[]>(`/departements/${departmentId}/annonces`),
  create: (departmentId: string, input: { title: string; content: string; startsAt: string; endsAt: string | null }) =>
    request<{ id: string; status: string }>(`/departements/${departmentId}/annonces`, {
      method: 'POST', body: JSON.stringify(input),
    }),
  publish: (departmentId: string, announcementId: string) =>
    request<{ id: string; status: string }>(
      `/departements/${departmentId}/annonces/${announcementId}/publication`, { method: 'PUT' },
    ),
  close: (departmentId: string, announcementId: string) =>
    request<{ id: string; status: string }>(
      `/departements/${departmentId}/annonces/${announcementId}/cloture`, { method: 'PUT' },
    ),
}

export const studentPortalApi = {
  references: () => request<{
    requestTypes: StudentRequestReference[]
    departments: StudentRequestReference[]
    academicYears: StudentRequestReference[]
  }>('/etudiants/me/demandes/references'),
  listRequests: () => request<StudentRequest[]>('/etudiants/me/demandes'),
  requestMessages: (requestId: string) =>
    request<RequestMessage[]>(`/etudiants/me/demandes/${requestId}/messages`),
  requestHistory: (requestId: string) =>
    request<RequestStatusHistory[]>(`/etudiants/me/demandes/${requestId}/historique`),
  sendRequestMessage: (requestId: string, content: string) =>
    request<{ id: string; status: string }>(`/etudiants/me/demandes/${requestId}/messages`, {
      method: 'POST', body: JSON.stringify({ content }),
    }),
  requestAttachments: (requestId: string) =>
    request<RequestAttachment[]>(`/etudiants/me/demandes/${requestId}/pieces`),
  uploadRequestAttachment: async (requestId: string, file: File, comment: string) => {
    const data = new FormData()
    data.append('file', file)
    if (comment.trim()) data.append('comment', comment.trim())
    const response = await fetch(`${apiUrl}/etudiants/me/demandes/${requestId}/pieces`, {
      method: 'POST', headers: authorization ? { Authorization: authorization } : {}, body: data,
    })
    if (!response.ok) throw new Error((await response.text()) || 'Ajout de la pièce jointe impossible.')
    return response.json() as Promise<{ id: string; status: string }>
  },
  downloadRequestAttachment: (requestId: string, attachmentId: string, fileName: string) =>
    downloadRequestAttachment(`/etudiants/me/demandes/${requestId}/pieces/${attachmentId}`, fileName),
  announcements: () => request<StudentAnnouncement[]>('/etudiants/me/annonces'),
  timetable: () => request<StudentTimetableSession[]>('/etudiants/me/emploi-du-temps'),
  notifications: () => request<PortalNotification[]>('/etudiants/me/notifications'),
  profile: () => request<{
    student: { id: string; matricule: string; nom: string; prenoms: string; email: string | null; telephone: string | null; statut: string }
    currentEnrollment: {
      inscription_id: string; numero_inscription: string; date_inscription: string; statut: string;
      annee: string; departement_code: string; departement: string; filiere: string; parcours: string | null;
      classe_code: string; classe: string; cycle: string; niveau: number; groupe_code: string | null; groupe: string | null;
      programme_code: string; programme_version: string
    } | null
    enrolledCourses: {
      inscription_ec_id: string; statut_inscription_ec: string; origine: string;
      code_ue: string; ue_intitule: string; code_ec: string; ec_intitule: string;
      credits: number; coefficient: number
    }[]
  }>('/etudiants/me/profil'),
  enrollments: () => request<{
    id: string; numero_inscription: string; date_inscription: string; statut: string;
    annee: string; departement: string; filiere: string; parcours: string | null;
    classe_code: string; classe: string; niveau: number; groupe_code: string | null;
    programme_code: string; programme_version: string
  }[]>('/etudiants/me/inscriptions'),
  absences: () => request<{
    id: string; statut_absence: string; motif: string | null; date_enregistrement: string;
    evaluation_libelle: string; date_evaluation: string; code_ec: string; ec_intitule: string
  }[]>('/etudiants/me/absences'),
  markNotificationRead: (notificationId: string) =>
    request<{ id: string; status: string }>(`/etudiants/me/notifications/${notificationId}/lecture`, { method: 'PUT' }),
  markAllNotificationsRead: () =>
    request<{ updated: number; status: string }>('/etudiants/me/notifications/lecture-totale', { method: 'PUT' }),
  createRequest: (payload: {
    typeId: string
    subject: string
    description: string
    departmentId: string
    academicYearId: string
  }) => request<{ id: string; reference: string; status: string }>('/etudiants/me/demandes', {
    method: 'POST',
    body: JSON.stringify(payload),
  }),
  publishedResults: () => request<PublishedStudentResult[]>('/etudiants/me/resultats'),
  gradeAppeals: () => request<StudentGradeAppeal[]>('/etudiants/me/resultats/reclamations'),
  submitGradeAppeal: async (resultId: string, reason: string, file: File | null) => {
    const data = new FormData()
    data.append('reason', reason)
    if (file) data.append('file', file)
    const response = await fetch(`${apiUrl}/etudiants/me/resultats/${resultId}/reclamations`, {
      method: 'POST',
      headers: authorization ? { Authorization: authorization } : {},
      body: data,
    })
    if (!response.ok) {
      const detail = await response.text()
      if (response.status === 401) throw new Error('Identifiant ou mot de passe incorrect.')
      throw new Error(detail || `Réclamation impossible (HTTP ${response.status}).`)
    }
    return response.json() as Promise<{ id: string; reference: string; status: string }>
  },
}

export type IamUserSummary = {
  id: string
  login: string
  email: string
  statut: string
  derniere_connexion: string | null
  etudiant_id: string | null
  enseignant_id: string | null
  nom: string | null
  prenoms: string | null
  matricule: string | null
  roles: string | null
  departments: string | null
}

export type IamRoleCatalogItem = {
  id: string
  code: string
  libelle: string
  description: string
  permissions: { code: string; libelle: string; categorie: string }[]
}

export type IamUserDetail = {
  user: IamUserSummary & { profil_type: string }
  roles: {
    id: string
    role_id: string
    code: string
    libelle: string
    date_debut: string
    date_fin: string | null
    active: boolean
  }[]
  permissions: { code: string; libelle: string; categorie: string }[]
  responsibilities: {
    id: string
    departement_id: string
    department_code: string
    department_label: string
    date_debut: string
    date_fin: string | null
    reference_nomination: string | null
    statut: string
  }[]
  auditHistory: {
    id: string
    action: string
    objet_type: string
    objet_id: string | null
    date_action: string
    motif: string | null
    actor_login: string | null
  }[]
}

export type AuditLogItem = {
  id: string
  utilisateur_id: string | null
  actor_login: string | null
  action: string
  objet_type: string
  objet_id: string | null
  date_action: string
  motif: string | null
}

export const authApi = {
  me: () =>
    request<{
      id: string
      login: string
      email: string
      statut: string
      nom: string
      prenoms: string
      roles: string[]
      permissions: string[]
      departments: { id: string; departement_id: string; code: string; libelle: string }[]
    }>('/auth/me'),
  confirmPasswordReset: (token: string, newPassword: string) =>
    request<{ status: string; login: string }>('/auth/password-reset/confirm', {
      method: 'POST',
      body: JSON.stringify({ token, newPassword }),
    }),
}

export const iamAdminApi = {
  listUsers: (params: { q?: string; role?: string; departmentId?: string; status?: string; page?: number; size?: number }) => {
    const search = new URLSearchParams()
    if (params.q) search.set('q', params.q)
    if (params.role) search.set('role', params.role)
    if (params.departmentId) search.set('departmentId', params.departmentId)
    if (params.status) search.set('status', params.status)
    search.set('page', String(params.page ?? 0))
    search.set('size', String(params.size ?? 15))
    return request<{ items: IamUserSummary[]; total: number; page: number; size: number }>(`/admin/iam/users?${search}`)
  },
  userDetail: (userId: string) => request<IamUserDetail>(`/admin/iam/users/${userId}`),
  rolesCatalog: () => request<IamRoleCatalogItem[]>('/admin/iam/roles'),
  createUser: (payload: { login: string; email: string; initialPassword: string; roleCode: string }) =>
    request<{ id: string; login: string; role: string; statut: string }>('/admin/iam/users', {
      method: 'POST',
      body: JSON.stringify(payload),
    }),
  updateUser: (userId: string, payload: { email?: string; statut?: string }) =>
    request<{ id: string; login: string; email: string; statut: string }>(`/admin/iam/users/${userId}`, {
      method: 'PUT',
      body: JSON.stringify(payload),
    }),
  grantRole: (userId: string, payload: { roleCode: string; validFrom?: string; validUntil?: string | null }) =>
    request<{ id: string; roleCode: string }>(`/admin/iam/users/${userId}/roles`, {
      method: 'POST',
      body: JSON.stringify(payload),
    }),
  revokeRole: (userId: string, userRoleId: string) =>
    request<void>(`/admin/iam/users/${userId}/roles/${userRoleId}`, { method: 'DELETE' }),
  grantResponsibility: (
    userId: string,
    payload: { departmentId: string; validFrom?: string; validUntil?: string | null; appointmentReference: string },
  ) =>
    request<{ id: string; statut: string }>(`/admin/iam/users/${userId}/responsibilities`, {
      method: 'POST',
      body: JSON.stringify(payload),
    }),
  closeResponsibility: (userId: string, respId: string) =>
    request<{ id: string; statut: string }>(`/admin/iam/users/${userId}/responsibilities/${respId}/close`, {
      method: 'PUT',
    }),
  initiatePasswordReset: (userId: string) =>
    request<{
      userId: string
      login: string
      resetToken: string
      expiresAt: string
      deliveryChannel: string
      externalNotificationSent: boolean
      notice: string
    }>(`/admin/iam/users/${userId}/password-reset`, { method: 'POST' }),
  auditLogs: (params: { q?: string; action?: string; objetType?: string; page?: number; size?: number }) => {
    const search = new URLSearchParams()
    if (params.q) search.set('q', params.q)
    if (params.action) search.set('action', params.action)
    if (params.objetType) search.set('objetType', params.objetType)
    search.set('page', String(params.page ?? 0))
    search.set('size', String(params.size ?? 20))
    return request<{ items: AuditLogItem[]; total: number; page: number; size: number }>(`/admin/iam/audit-logs?${search}`)
  },
}

