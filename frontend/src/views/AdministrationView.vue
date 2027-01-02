<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import SkyLearnLayout from '../components/SkyLearnLayout.vue'
import StateNotice from '../components/ui/StateNotice.vue'
import PortalSwitcher from '../components/ui/PortalSwitcher.vue'
import PortalMismatchBanner from '../components/ui/PortalMismatchBanner.vue'
import StatusBadge from '../components/ui/StatusBadge.vue'
import IamAdminPanel from '../components/IamAdminPanel.vue'
import NotificationCenterPanel from '../components/NotificationCenterPanel.vue'
import StudentRecordImportPanel from '../components/StudentRecordImportPanel.vue'
import { formatColumnLabel } from '../utils/formatters'
import eniLogo from '../assets/eni-abt-logo.png'
import { askConfirmation, watchFeedbackToast } from '../utils/feedback'
import { resolvePortalMismatch, type PortalMismatchInfo } from '../utils/portalAuth'
import {
  administrationApi,
  authApi,
  clearApiCredentials,
  isServiceUnavailableError,
  restorePortalCredentials,
  setPortalCredentials,
  type Column,
  type DepartmentHeadAccountOptions,
  type LinkedStudentAccount,
  type ManagedAnnouncement,
  type Resource,
  type StudentRecord,
  type StudentAccountOption,
  type TeacherAccountOptions,
} from '../services/api'

function localDateToday() {
  const date = new Date()
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`
}

const resources = ref<Resource[]>([])
const selected = ref('etudiant')
const columns = ref<Column[]>([])
const rows = ref<Record<string, unknown>[]>([])
const form = ref<Record<string, string>>({})
const editingId = ref<string | null>(null)
const loading = ref(false)
const connecting = ref(false)
const error = ref('')
const portalMismatch = ref<PortalMismatchInfo | null>(null)
const search = ref('')
const login = ref('')
const password = ref('')
const authenticated = ref(false)
const restoringSession = ref(Boolean(restorePortalCredentials()))
const studentCandidates = ref<StudentAccountOption[]>([])
const studentAccount = ref({ studentId: '', login: '', email: '', initialPassword: '' })
const accountMessage = ref('')
const linkedStudentAccounts = ref<LinkedStudentAccount[]>([])
const studentPasswordReset = ref({ studentId: '', initialPassword: '' })
const passwordResetMessage = ref('')
const departmentHeadOptions = ref<DepartmentHeadAccountOptions>({ teachers: [], departments: [] })
const departmentHeadAccount = ref({
  teacherId: '',
  departmentId: '',
  login: '',
  email: '',
  initialPassword: '',
  validFrom: localDateToday(),
  validUntil: '',
  appointmentReference: '',
})
const departmentHeadMessage = ref('')
const teacherAccountOptions = ref<TeacherAccountOptions>({ teachers: [], linked: [] })
const teacherAccount = ref({ teacherId: '', login: '', email: '', initialPassword: '' })
const teacherAccountMessage = ref('')
const announcements = ref<ManagedAnnouncement[]>([])
const announcementMessage = ref('')
const announcementForm = ref({ title: '', content: '', startsAt: '', endsAt: '' })
const studentRecordSearch = ref('')
const studentRecords = ref<Awaited<ReturnType<typeof administrationApi.listStudentRecords>>>([])
const studentRecordDuplicates = ref<Awaited<ReturnType<typeof administrationApi.findStudentDuplicates>>>([])
const studentRecordForm = ref({
  matricule: '',
  nom: '',
  prenoms: '',
  dateNaissance: '',
  email: '',
  telephone: '',
})
const studentRecordMessage = ref('')
const studentRecordError = ref('')
const mandatesState = ref<Awaited<ReturnType<typeof administrationApi.departmentHeadMandates>>>({
  mandates: [],
  eligibleTeachers: [],
})
const handoverForm = ref({
  departmentId: '',
  teacherId: '',
  login: '',
  email: '',
  initialPassword: '',
  validFrom: localDateToday(),
  validUntil: '',
  appointmentReference: '',
})
const handoverMessage = ref('')
const handoverError = ref('')
const selectedHandoverTeacher = computed(() =>
  mandatesState.value.eligibleTeachers.find((t) => t.id === handoverForm.value.teacherId) ?? null,
)
const adminSection = ref<'all' | 'accounts' | 'records' | 'iam' | 'audit' | 'announcements' | 'notifications' | 'referentiel'>('accounts')
const accountFocus = ref<'all' | 'students' | 'teachers' | 'mandates'>('students')
const adminSectionTitle = computed(() => ({
  all: 'Administration',
  accounts: 'Comptes & passation',
  records: 'Dossiers étudiants',
  iam: 'Rôles & habilitations',
  audit: 'Journal d’audit',
  announcements: 'Annonces',
  notifications: 'Notifications',
  referentiel: 'Données de référence',
})[adminSection.value])
const iamRefreshKey = ref(0)
watchFeedbackToast(error, 'error')
watchFeedbackToast(studentRecordError, 'error')
watchFeedbackToast(handoverError, 'error')
watchFeedbackToast(accountMessage, 'success')
watchFeedbackToast(passwordResetMessage, 'success')
watchFeedbackToast(departmentHeadMessage, 'success')
watchFeedbackToast(teacherAccountMessage, 'success')
watchFeedbackToast(announcementMessage, 'success')
watchFeedbackToast(studentRecordMessage, 'success')
watchFeedbackToast(handoverMessage, 'success')
const showTokenReset = ref(false)
const tokenResetForm = ref({ token: '', newPassword: '' })
const tokenResetFeedback = ref('')

async function confirmTokenReset() {
  error.value = ''
  tokenResetFeedback.value = ''
  try {
    const res = await authApi.confirmPasswordReset(tokenResetForm.value.token, tokenResetForm.value.newPassword)
    tokenResetFeedback.value = `Mot de passe mis à jour pour ${res.login}. Vous pouvez maintenant vous connecter.`
    tokenResetForm.value = { token: '', newPassword: '' }
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : 'Validation du jeton impossible.'
  }
}
const selectedResourceIsReadOnly = computed(() => ['utilisateur', 'utilisateur_role', 'journal_audit'].includes(selected.value))

const editableColumns = computed(() => columns.value.filter((column) => column.name !== 'id' && !column.default_value))
const visibleRows = computed(() => {
  const needle = search.value.toLocaleLowerCase('fr').trim()
  return !needle ? rows.value : rows.value.filter((row) => JSON.stringify(row).toLocaleLowerCase('fr').includes(needle))
})

async function load() {
  loading.value = true
  error.value = ''
  try {
    ;[columns.value, rows.value] = await Promise.all([
      administrationApi.columns(selected.value),
      administrationApi.rows(selected.value),
    ])
    form.value = {}
    editingId.value = null
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : 'Erreur inconnue.'
  } finally {
    loading.value = false
  }
}

async function save() {
  try {
    if (editingId.value) await administrationApi.update(selected.value, editingId.value, form.value)
    else await administrationApi.create(selected.value, form.value)
    await load()
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : 'Enregistrement impossible.'
  }
}

function edit(row: Record<string, unknown>) {
  editingId.value = String(row.id)
  form.value = Object.fromEntries(
    editableColumns.value
      .filter((column) => row[column.name] != null)
      .map((column) => [column.name, String(row[column.name])]),
  )
  document.querySelector('.create')?.scrollIntoView({ behavior: 'smooth' })
}

function cancelEdit() {
  editingId.value = null
  form.value = {}
}

async function remove(id: unknown) {
  if (!id) return
  const confirmed = await askConfirmation({
    title: 'Supprimer l’enregistrement',
    message: 'Voulez-vous vraiment supprimer cet enregistrement ?',
    confirmLabel: 'Supprimer',
    tone: 'danger',
  })
  if (!confirmed) return
  try {
    await administrationApi.remove(selected.value, String(id))
    await load()
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : 'Suppression impossible.'
  }
}

async function createStudentAccount() {
  accountMessage.value = ''
  try {
    const result = await administrationApi.createStudentAccount(studentAccount.value)
    accountMessage.value = `Compte ${result.login} créé pour ${result.student.prenoms} ${result.student.nom}. Transmettez le mot de passe initial par un canal distinct.`
    studentAccount.value = { studentId: '', login: '', email: '', initialPassword: '' }
    await refreshProvisioningLists()
  } catch (reason) {
    accountMessage.value = reason instanceof Error ? reason.message : 'Création du compte impossible.'
  }
}

async function resetStudentPassword() {
  passwordResetMessage.value = ''
  try {
    await administrationApi.resetStudentPassword(
      studentPasswordReset.value.studentId,
      studentPasswordReset.value.initialPassword,
    )
    passwordResetMessage.value = 'Mot de passe réinitialisé. Transmettez le nouveau secret par un canal distinct.'
    studentPasswordReset.value = { studentId: '', initialPassword: '' }
  } catch (reason) {
    passwordResetMessage.value = reason instanceof Error ? reason.message : 'Réinitialisation impossible.'
  }
}

async function createDepartmentHeadAccount() {
  departmentHeadMessage.value = ''
  try {
    const result = await administrationApi.createDepartmentHeadAccount({
      ...departmentHeadAccount.value,
      validUntil: departmentHeadAccount.value.validUntil || null,
    })
    departmentHeadMessage.value = `Compte ${result.login} créé pour ${result.teacher.prenoms} ${result.teacher.nom}, rattaché à ${result.department.label}. Remettez les identifiants par un canal distinct.`
    departmentHeadAccount.value = {
      teacherId: '',
      departmentId: '',
      login: '',
      email: '',
      initialPassword: '',
      validFrom: localDateToday(),
      validUntil: '',
      appointmentReference: '',
    }
    await refreshProvisioningLists()
  } catch (reason) {
    departmentHeadMessage.value = reason instanceof Error ? reason.message : 'Création du compte impossible.'
  }
}

async function createTeacherAccount() {
  teacherAccountMessage.value = ''
  try {
    const result = await administrationApi.createTeacherAccount(teacherAccount.value)
    teacherAccountMessage.value = `Compte ${result.login} créé pour ${result.teacher.prenoms} ${result.teacher.nom}. Transmettez les identifiants par un canal distinct.`
    teacherAccount.value = { teacherId: '', login: '', email: '', initialPassword: '' }
    await refreshProvisioningLists()
  } catch (reason) {
    teacherAccountMessage.value = reason instanceof Error ? reason.message : 'Création du compte impossible.'
  }
}

async function refreshProvisioningLists() {
  ;[studentCandidates.value, linkedStudentAccounts.value, departmentHeadOptions.value, teacherAccountOptions.value] =
    await Promise.all([
      administrationApi.studentAccountOptions(),
      administrationApi.linkedStudentAccounts(),
      administrationApi.departmentHeadAccountOptions(),
      administrationApi.teacherAccountOptions(),
    ])
  iamRefreshKey.value++
}

async function loadAnnouncements() {
  announcements.value = await administrationApi.announcements()
}

async function createAnnouncement() {
  announcementMessage.value = ''
  try {
    await administrationApi.createAnnouncement({
      ...announcementForm.value,
      title: announcementForm.value.title.trim(),
      content: announcementForm.value.content.trim(),
      startsAt: announcementForm.value.startsAt
        ? new Date(announcementForm.value.startsAt).toISOString()
        : new Date().toISOString(),
      endsAt: announcementForm.value.endsAt
        ? new Date(announcementForm.value.endsAt).toISOString()
        : null,
    })
    announcementMessage.value = 'Brouillon créé. Publiez-le après vérification.'
    announcementForm.value = { title: '', content: '', startsAt: '', endsAt: '' }
    await loadAnnouncements()
  } catch (reason) {
    announcementMessage.value = reason instanceof Error ? reason.message : 'Création de l’annonce impossible.'
  }
}

async function publishAnnouncement(announcement: ManagedAnnouncement) {
  try {
    await administrationApi.publishAnnouncement(announcement.id)
    announcementMessage.value = 'Annonce publiée et notifications portail générées pour les étudiants concernés.'
    await loadAnnouncements()
  } catch (reason) {
    announcementMessage.value = reason instanceof Error ? reason.message : 'Publication impossible.'
  }
}

async function closeAnnouncement(announcement: ManagedAnnouncement) {
  const confirmed = await askConfirmation({
    title: 'Clôturer l’annonce',
    message: `Clôturer l’annonce « ${announcement.titre} » ?`,
    confirmLabel: 'Clôturer',
    tone: 'danger',
  })
  if (!confirmed) return
  try {
    await administrationApi.closeAnnouncement(announcement.id)
    announcementMessage.value = 'Annonce clôturée.'
    await loadAnnouncements()
  } catch (reason) {
    announcementMessage.value = reason instanceof Error ? reason.message : 'Clôture impossible.'
  }
}

watch(selected, load)

async function loadStudentRecords() {
  const rows = await administrationApi.listStudentRecords(studentRecordSearch.value).catch(() => [])
  studentRecords.value = Array.isArray(rows) ? rows : []
}

function downloadStudentProfile(student: StudentRecord) {
  const printableWindow = window.open('', '_blank')
  if (!printableWindow) {
    studentRecordError.value = 'Autorisez les fenêtres contextuelles pour ouvrir la fiche à enregistrer en PDF.'
    return
  }

  const escapeHtml = (value: unknown) => String(value ?? 'Non renseigné')
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#39;')
  const dateLabel = (value: string | null) => {
    if (!value) return 'Non renseignée'
    const date = new Date(value.length === 10 ? `${value}T12:00:00` : value)
    return Number.isNaN(date.getTime()) ? 'Non renseignée' : date.toLocaleDateString('fr-FR')
  }
  const field = (label: string, value: unknown) =>
    `<div class="field"><dt>${escapeHtml(label)}</dt><dd>${escapeHtml(value)}</dd></div>`
  const initials = `${student.prenoms.trim().charAt(0)}${student.nom.trim().charAt(0)}`.toLocaleUpperCase('fr')
  const classLabel = student.class_label
    ? `${student.class_label}${student.class_level ? ` · Niveau ${student.class_level}` : ''}`
    : null
  const programmeLabel = student.programme_code
    ? `${student.programme_code}${student.programme_version ? ` · Version ${student.programme_version}` : ''}`
    : null
  const accountStatus = student.account_id
    ? `${student.account_login ?? 'Compte étudiant'} · ${student.account_statut ?? 'Statut inconnu'}`
    : 'Aucun compte associé'
  const title = `Fiche-etudiant-${student.matricule}`

  printableWindow.document.open()
  printableWindow.document.write(`<!doctype html>
    <html lang="fr"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
    <title>${escapeHtml(title)}</title>
    <style>
      @page{size:A4;margin:18mm}*{box-sizing:border-box}body{margin:0;color:#1d2e42;font:13px/1.5 Arial,Helvetica,sans-serif}
      .masthead{display:flex;align-items:center;justify-content:space-between;padding-bottom:17px;border-bottom:3px solid #c99a2e}
      .brand{font-size:20px;font-weight:700;letter-spacing:.04em;color:#123452}.brand small{display:block;margin-top:3px;color:#64758a;font-size:10px;font-weight:400;letter-spacing:0}
      .doc-label{text-align:right;color:#6a7888;font-size:10px;text-transform:uppercase;letter-spacing:.09em}
      .profile{display:flex;align-items:center;gap:20px;padding:26px 0 22px}.avatar{display:grid;flex:0 0 76px;width:76px;height:76px;place-items:center;border-radius:50%;background:#e8eef4;color:#294f73;font-size:25px;font-weight:700}
      h1{margin:0;color:#172d46;font-size:21px}.matricule{margin:5px 0 0;color:#66768a;font-size:12px}.account{margin:8px 0 0;color:#52657a;font-size:11px}
      .section{margin-top:14px;padding:0 0 14px;border-bottom:1px solid #ccd6e0}.section h2{margin:0 0 10px;color:#315a7c;font-size:11px;text-transform:uppercase;letter-spacing:.06em}
      dl{display:grid;grid-template-columns:1fr 1fr;gap:10px 24px;margin:0}.field dt{color:#718095;font-size:10px}.field dd{margin:2px 0 0;color:#20364d;font-weight:600;overflow-wrap:anywhere}
      .notice{margin-top:20px;color:#788596;font-size:9px}.footer{margin-top:20px;color:#788596;font-size:9px;text-align:right}
      @media print{body{print-color-adjust:exact;-webkit-print-color-adjust:exact}}
    </style></head><body>
      <header class="masthead"><div class="brand">ENI-ABT<small>Institut universitaire de formation</small></div><div class="doc-label">Fiche étudiant<br>Document administratif</div></header>
      <section class="profile"><div class="avatar">${escapeHtml(initials || 'ET')}</div><div><h1>${escapeHtml(`${student.prenoms} ${student.nom}`.trim())}</h1><p class="matricule">Matricule : ${escapeHtml(student.matricule)}</p><p class="account">${escapeHtml(accountStatus)}</p></div></section>
      <section class="section"><h2>Informations personnelles</h2><dl>${field('Prénoms', student.prenoms)}${field('Nom', student.nom)}${field('Date de naissance', dateLabel(student.date_naissance))}${field('Matricule', student.matricule)}</dl></section>
      <section class="section"><h2>Informations académiques</h2><dl>${field('Établissement', 'ENI-ABT')}${field('Département', student.department ? `${student.department}${student.department_code ? ` (${student.department_code})` : ''}` : null)}${field('Filière', student.filiere)}${field('Programme', programmeLabel)}${field('Classe / niveau', classLabel)}${field('Année académique', student.academic_year)}${field('N° d’inscription', student.numero_inscription)}${field('Statut de l’inscription', student.enrollment_status)}</dl></section>
      <section class="section"><h2>Coordonnées</h2><dl>${field('Adresse e-mail', student.email)}${field('Téléphone', student.telephone)}</dl></section>
      <section class="section"><h2>Compte et dates</h2><dl>${field('Statut du dossier', student.statut)}${field('Compte utilisateur', accountStatus)}${field('Dernière connexion', student.account_last_login ? new Date(student.account_last_login).toLocaleString('fr-FR') : null)}${field('Date d’inscription', dateLabel(student.date_inscription))}</dl></section>
      <p class="notice">Fiche générée depuis les informations disponibles dans le système d’information de l’ENI-ABT.</p>
      <p class="footer">Générée le ${escapeHtml(new Date().toLocaleDateString('fr-FR'))}</p>
    </body></html>`)
  printableWindow.document.close()
  printableWindow.focus()
  window.setTimeout(() => printableWindow.print(), 250)
}

async function checkStudentDuplicates() {
  const res = await administrationApi.findStudentDuplicates({
    matricule: studentRecordForm.value.matricule.trim() || undefined,
    nom: studentRecordForm.value.nom.trim() || undefined,
    prenoms: studentRecordForm.value.prenoms.trim() || undefined,
    email: studentRecordForm.value.email.trim() || undefined,
  }).catch(() => [])
  studentRecordDuplicates.value = Array.isArray(res) ? res : []
}

async function createStudentRecord() {
  studentRecordMessage.value = ''
  studentRecordError.value = ''
  try {
    const created = await administrationApi.createStudentRecord({
      matricule: studentRecordForm.value.matricule.trim() || undefined,
      nom: studentRecordForm.value.nom.trim(),
      prenoms: studentRecordForm.value.prenoms.trim(),
      dateNaissance: studentRecordForm.value.dateNaissance || null,
      email: studentRecordForm.value.email.trim() || null,
      telephone: studentRecordForm.value.telephone.trim() || null,
    })
    studentRecordMessage.value = `Dossier étudiant ${created.matricule} (${created.nom} ${created.prenoms}) créé.`
    studentRecordForm.value = { matricule: '', nom: '', prenoms: '', dateNaissance: '', email: '', telephone: '' }
    studentRecordDuplicates.value = []
    studentCandidates.value = await administrationApi.studentAccountOptions()
    await loadStudentRecords()
  } catch (reason) {
    studentRecordError.value = reason instanceof Error ? reason.message : 'Création du dossier impossible.'
  }
}

async function executeHandover() {
  handoverMessage.value = ''
  handoverError.value = ''
  const dept = departmentHeadOptions.value.departments.find((d) => d.id === handoverForm.value.departmentId)
  const teacher = selectedHandoverTeacher.value
  const confirmed = await askConfirmation({
    title: 'Confirmer la passation de mandat',
    message: `Nommer ${teacher ? `${teacher.prenoms} ${teacher.nom}` : 'cet enseignant'} chef du département ${dept?.label ?? ''} ? Le mandat actif précédent sera clôturé tout en conservant son historique.`,
    confirmLabel: 'Valider la passation',
    tone: 'warning',
  })
  if (!confirmed) return
  try {
    const res = await administrationApi.handoverDepartmentHead({
      departmentId: handoverForm.value.departmentId,
      teacherId: handoverForm.value.teacherId,
      login: selectedHandoverTeacher.value?.account_id ? undefined : handoverForm.value.login.trim(),
      email: selectedHandoverTeacher.value?.account_id ? undefined : handoverForm.value.email.trim(),
      initialPassword: selectedHandoverTeacher.value?.account_id ? undefined : handoverForm.value.initialPassword,
      validFrom: handoverForm.value.validFrom,
      validUntil: handoverForm.value.validUntil || null,
      appointmentReference: handoverForm.value.appointmentReference.trim(),
    })
    handoverMessage.value = `Passation effectuée pour ${res.login} (${res.closedPreviousMandates} mandat(s) précédent(s) clôturé(s)).`
    handoverForm.value = {
      departmentId: '',
      teacherId: '',
      login: '',
      email: '',
      initialPassword: '',
      validFrom: localDateToday(),
      validUntil: '',
      appointmentReference: '',
    }
    await loadAdminWorkspace()
  } catch (reason) {
    handoverError.value = reason instanceof Error ? reason.message : 'Passation impossible.'
  }
}

async function loadAdminWorkspace() {
  ;[resources.value, studentCandidates.value, linkedStudentAccounts.value, departmentHeadOptions.value, teacherAccountOptions.value, announcements.value] = await Promise.all([
    administrationApi.resources(),
    administrationApi.studentAccountOptions(),
    administrationApi.linkedStudentAccounts(),
    administrationApi.departmentHeadAccountOptions(),
    administrationApi.teacherAccountOptions(),
    administrationApi.announcements(),
  ])
  const [nextRecords, nextMandates] = await Promise.all([
    typeof administrationApi.listStudentRecords === 'function' ? administrationApi.listStudentRecords(studentRecordSearch.value).catch(() => []) : Promise.resolve([]),
    typeof administrationApi.departmentHeadMandates === 'function' ? administrationApi.departmentHeadMandates().catch(() => ({ mandates: [], eligibleTeachers: [] })) : Promise.resolve({ mandates: [], eligibleTeachers: [] }),
  ])
  studentRecords.value = Array.isArray(nextRecords) ? nextRecords : []
  mandatesState.value = nextMandates && Array.isArray(nextMandates.mandates) ? nextMandates : { mandates: [], eligibleTeachers: [] }
  authenticated.value = true
  iamRefreshKey.value++
  await load()
}

async function connect() {
  if (connecting.value) return
  connecting.value = true
  error.value = ''
  portalMismatch.value = null
  setPortalCredentials(login.value.trim(), password.value)
  try {
    await loadAdminWorkspace()
  } catch (reason) {
    const message = reason instanceof Error ? reason.message : 'Connexion refusée.'
    const mismatch = await resolvePortalMismatch('admin', message)
    if (mismatch) {
      portalMismatch.value = mismatch
    } else {
      clearApiCredentials()
      error.value = message
    }
  } finally {
    connecting.value = false
  }
}

function disconnect() {
  clearApiCredentials()
  authenticated.value = false
  portalMismatch.value = null
  login.value = ''
  password.value = ''
  error.value = ''
}

onMounted(async () => {
  const restoredLogin = restorePortalCredentials()
  if (!restoredLogin) {
    restoringSession.value = false
    return
  }
  login.value = restoredLogin
  connecting.value = true
  try {
    await loadAdminWorkspace()
  } catch (reason) {
    if (!isServiceUnavailableError(reason)) {
      clearApiCredentials()
    }
    error.value = reason instanceof Error ? reason.message : 'Restauration de la session impossible.'
  } finally {
    connecting.value = false
    restoringSession.value = false
  }
})
</script>

<template>
  <SkyLearnLayout
    role-label="Administrateur"
    :user-label="authenticated ? login : 'AD'"
    user-subtitle="Panneau d’administration"
    v-model:search-model="search"
    search-placeholder="Rechercher dans les données"
    :show-navigation="authenticated"
    :roles="['ADMIN']"
    logout-to="/administration"
    @logout="disconnect"
  >
    <template #navigation="{ closeSidebar }">
      <li :class="{ active: adminSection === 'accounts' }">
        <a href="#admin-section" @click.prevent="adminSection = 'accounts'; closeSidebar()"><i class="fas fa-user-plus" aria-hidden="true" />Comptes &amp; Passation</a>
      </li>
      <li :class="{ active: adminSection === 'records' }">
        <a href="#admin-section" @click.prevent="adminSection = 'records'; closeSidebar()"><i class="fas fa-id-card" aria-hidden="true" />Dossiers étudiants</a>
      </li>
      <li :class="{ active: adminSection === 'iam' }">
        <a href="#admin-section" @click.prevent="adminSection = 'iam'; closeSidebar()"><i class="fas fa-user-shield" aria-hidden="true" />Rôles &amp; habilitations</a>
      </li>
      <li :class="{ active: adminSection === 'audit' }">
        <a href="#admin-section" @click.prevent="adminSection = 'audit'; closeSidebar()"><i class="fas fa-history" aria-hidden="true" />Journal d’audit</a>
      </li>
      <li :class="{ active: adminSection === 'announcements' }">
        <a href="#admin-section" @click.prevent="adminSection = 'announcements'; closeSidebar()"><i class="fas fa-bullhorn" aria-hidden="true" />Annonces</a>
      </li>
      <li :class="{ active: adminSection === 'notifications' }">
        <a href="#admin-section" @click.prevent="adminSection = 'notifications'; closeSidebar()"><i class="fas fa-bell" aria-hidden="true" />Notifications</a>
      </li>
      <li :class="{ active: adminSection === 'referentiel' }">
        <a href="#admin-section" @click.prevent="adminSection = 'referentiel'; closeSidebar()"><i class="fas fa-database" aria-hidden="true" />Données de référence ({{ resources.length }})</a>
      </li>
      <p class="others-label">Navigation transverse</p>
      <li><RouterLink to="/administration/imports-historiques" @click="closeSidebar"><i class="fas fa-file-import" aria-hidden="true" />Imports historiques</RouterLink></li>
      <li><RouterLink to="/" @click="closeSidebar"><i class="fas fa-tachometer-alt" aria-hidden="true" />Espace départemental</RouterLink></li>
    </template>

    <nav v-if="authenticated" style="--bs-breadcrumb-divider: '>'" aria-label="breadcrumb">
      <ol class="breadcrumb">
        <li class="breadcrumb-item"><RouterLink to="/">Accueil</RouterLink></li>
        <li class="breadcrumb-item active" aria-current="page">Administration</li>
      </ol>
    </nav>

    <div v-if="authenticated" class="d-flex flex-wrap justify-content-between align-items-center gap-2 mb-3">
      <div>
        <h1 class="title-1 mb-0">{{ adminSectionTitle }}</h1>
      </div>
    </div>

    <section v-if="!authenticated && restoringSession" class="sky-panel my-4 mx-auto" style="max-width: 560px">
      <StateNotice
        kind="loading"
        title="Restauration de votre session…"
        message="Vérification de vos droits d’accès et rechargement de l’administration."
      />
    </section>

    <section v-else-if="!authenticated" class="sky-login-page">
      <div class="eni-auth-card-wrap">
        <div class="login-brand">
          <img class="login-logo" :src="eniLogo" alt="Logo officiel de l’ENI-ABT" />
        </div>
        <form class="card eni-auth-card" @submit.prevent="connect">
          <h1 class="form-title">
            <span class="eni-auth-portal-badge">ENI-ABT · Administration</span>
            <span class="d-block"><i class="fas fa-user-shield me-2" aria-hidden="true" />Connexion — Administration</span>
          </h1>
          <div class="card-body">
            <p class="text-muted small">Accès réservé aux administrateurs pour la gestion des comptes, des mandats et des données de référence.</p>
            <PortalMismatchBanner v-if="portalMismatch" :mismatch="portalMismatch" @reset="disconnect" />
            <p v-else-if="error" class="alert alert-danger py-2 small" role="alert">{{ error }}</p>
            <div class="mb-3">
              <label class="form-label" for="admin-login">Identifiant</label>
              <input id="admin-login" v-model="login" class="form-control" autocomplete="username" placeholder="Votre identifiant" required />
            </div>
            <div class="mb-3">
              <label class="form-label" for="admin-password">Mot de passe</label>
              <input id="admin-password" v-model="password" class="form-control" type="password" autocomplete="current-password" placeholder="Votre mot de passe" required />
            </div>
            <button class="btn btn-primary w-100" type="submit" :disabled="connecting">
              {{ connecting ? 'Vérification…' : 'Ouvrir l’administration' }}
            </button>
            <div class="text-center mt-2">
              <button class="btn btn-link btn-sm p-0" type="button" @click="showTokenReset = !showTokenReset">
                {{ showTokenReset ? 'Masquer la réinitialisation par jeton' : 'J’ai un jeton de réinitialisation' }}
              </button>
            </div>
            <div v-if="showTokenReset" class="mt-3 pt-3 border-top">
              <p v-if="tokenResetFeedback" class="alert alert-success py-2 small" role="status">{{ tokenResetFeedback }}</p>
              <div class="mb-2">
                <label class="form-label small" for="reset-token-input">Jeton temporaire</label>
                <input id="reset-token-input" v-model="tokenResetForm.token" class="form-control form-control-sm" placeholder="Coller le jeton reçu" />
              </div>
              <div class="mb-2">
                <label class="form-label small" for="reset-new-pw-input">Nouveau mot de passe (12+ car.)</label>
                <input id="reset-new-pw-input" v-model="tokenResetForm.newPassword" class="form-control form-control-sm" type="password" minlength="12" />
              </div>
              <button class="btn btn-outline-primary btn-sm w-100" type="button" @click="confirmTokenReset">Définir le nouveau mot de passe</button>
            </div>
            <p class="small text-center mt-3 mb-0">
              <RouterLink to="/">← Retour à l’espace départemental</RouterLink>
            </p>
            <PortalSwitcher />
          </div>
        </form>
      </div>
    </section>

    <section v-if="authenticated && adminSection === 'accounts'" class="eni-kpi-grid" aria-label="Synthèse des comptes">
      <article class="eni-kpi-card">
        <div class="eni-kpi-label">Comptes étudiants liés</div>
        <div class="eni-kpi-value">{{ linkedStudentAccounts.length }}</div>
        <div class="eni-kpi-meta">{{ studentCandidates.length }} dossier(s) sans compte</div>
      </article>
      <article class="eni-kpi-card is-gold">
        <div class="eni-kpi-label">Comptes enseignants</div>
        <div class="eni-kpi-value">{{ teacherAccountOptions.linked.length }}</div>
        <div class="eni-kpi-meta">{{ teacherAccountOptions.teachers.length }} enseignant(s) disponible(s)</div>
      </article>
      <article class="eni-kpi-card is-success">
        <div class="eni-kpi-label">Départements &amp; Annonces</div>
        <div class="eni-kpi-value">{{ departmentHeadOptions.departments.length }}</div>
        <div class="eni-kpi-meta">{{ announcements.length }} annonce(s) enregistrée(s)</div>
      </article>
      <article class="eni-kpi-card">
        <div class="eni-kpi-label">Données de référence</div>
        <div class="eni-kpi-value">{{ resources.length }}</div>
        <div class="eni-kpi-meta">Tables actives</div>
      </article>
    </section>

    <p v-if="authenticated && error" class="alert alert-danger py-2">{{ error }}</p>

    <div v-if="authenticated" class="row g-3">
      <div v-if="adminSection === 'all' || adminSection === 'iam'" class="col-12">
        <IamAdminPanel :departments="departmentHeadOptions.departments" :refresh-key="iamRefreshKey" mode="accounts" @changed="connect" />
      </div>
      <div v-if="adminSection === 'audit'" class="col-12">
        <IamAdminPanel :departments="departmentHeadOptions.departments" :refresh-key="iamRefreshKey" mode="audit" />
      </div>
      <div v-if="adminSection === 'notifications'" class="col-12">
        <section class="sky-panel">
          <h2 class="h5 mb-3">Notifications de l’administrateur</h2>
          <NotificationCenterPanel />
        </section>
      </div>
      <div v-show="adminSection === 'all' || adminSection === 'announcements'" class="col-12">
        <form class="sky-panel" @submit.prevent="createAnnouncement">
          <h2 class="h5">Annonces institutionnelles</h2>
          <p class="small text-muted">Les annonces sont créées en brouillon. La publication notifie les étudiants actifs.</p>
          <p v-if="announcementMessage" class="alert alert-info py-2" role="status">{{ announcementMessage }}</p>
          <div class="row g-2 align-items-end">
            <label class="col-md-4">Titre
              <input v-model="announcementForm.title" class="form-control" maxlength="180" required />
            </label>
            <label class="col-md-4">Début de visibilité (facultatif)
              <input v-model="announcementForm.startsAt" class="form-control" type="datetime-local" />
            </label>
            <label class="col-md-4">Fin de visibilité (facultatif)
              <input v-model="announcementForm.endsAt" class="form-control" type="datetime-local" />
            </label>
            <label class="col-12">Contenu
              <textarea v-model="announcementForm.content" class="form-control" rows="3" maxlength="10000" required />
            </label>
            <div class="col-12"><button class="btn btn-primary btn-sm" type="submit">Créer le brouillon</button></div>
          </div>
          <div v-if="announcements.length" class="table-responsive mt-3">
            <table class="sky-table table table-sm align-middle">
              <thead><tr><th>Titre</th><th>État</th><th>Publication</th><th>Action</th></tr></thead>
              <tbody><tr v-for="announcement in announcements" :key="announcement.id">
                <td>{{ announcement.titre }}</td><td><StatusBadge :status="announcement.statut" /></td>
                <td>{{ announcement.date_publication ? new Date(announcement.date_publication).toLocaleString('fr-FR') : '—' }}</td>
                <td class="d-flex gap-1">
                  <button v-if="announcement.statut === 'BROUILLON'" class="btn btn-sm btn-outline-primary" type="button" @click="publishAnnouncement(announcement)">Publier</button>
                  <button v-else-if="announcement.statut === 'PUBLIEE'" class="btn btn-sm btn-outline-secondary" type="button" @click="closeAnnouncement(announcement)">Clôturer</button>
                </td>
              </tr></tbody>
            </table>
          </div>
        </form>
      </div>
      <div v-show="adminSection === 'all' || adminSection === 'records'" class="col-12">
        <section class="sky-panel admin-records-panel">
          <div class="admin-records-heading">
            <div>
              <p class="admin-section-kicker">SCOLARITÉ</p>
              <h2 class="h5 mb-1">Dossiers étudiants</h2>
              <p class="small text-muted mb-0">Créer un dossier, vérifier les doublons et retrouver un étudiant.</p>
            </div>
            <span class="admin-record-count">{{ studentRecords.length }} résultat{{ studentRecords.length === 1 ? '' : 's' }}</span>
          </div>
          <p v-if="studentRecordMessage" class="alert alert-success py-2 small" role="status">{{ studentRecordMessage }}</p>
          <p v-if="studentRecordError" class="alert alert-danger py-2 small" role="alert">{{ studentRecordError }}</p>
          <StudentRecordImportPanel @imported="refreshProvisioningLists(); loadStudentRecords()" />
          <form class="admin-record-form row g-2 align-items-end mb-3" @submit.prevent="createStudentRecord">
            <div class="col-md-2">
              <label class="form-label small" for="std-rec-nom">Nom *</label>
              <input id="std-rec-nom" v-model="studentRecordForm.nom" class="form-control form-control-sm" minlength="2" maxlength="100" required @blur="checkStudentDuplicates" />
            </div>
            <div class="col-md-2">
              <label class="form-label small" for="std-rec-prenoms">Prénoms *</label>
              <input id="std-rec-prenoms" v-model="studentRecordForm.prenoms" class="form-control form-control-sm" minlength="2" maxlength="150" required @blur="checkStudentDuplicates" />
            </div>
            <div class="col-md-2">
              <label class="form-label small" for="std-rec-matricule">Matricule (automatique si vide)</label>
              <input id="std-rec-matricule" v-model="studentRecordForm.matricule" class="form-control form-control-sm" maxlength="50" @blur="checkStudentDuplicates" />
            </div>
            <div class="col-md-2">
              <label class="form-label small" for="std-rec-email">Courriel</label>
              <input id="std-rec-email" v-model="studentRecordForm.email" class="form-control form-control-sm" type="email" maxlength="160" @blur="checkStudentDuplicates" />
            </div>
            <div class="col-md-2">
              <label class="form-label small" for="std-rec-tel">Téléphone</label>
              <input id="std-rec-tel" v-model="studentRecordForm.telephone" class="form-control form-control-sm" maxlength="40" placeholder="+223 70 00 00 00" />
            </div>
            <div class="col-md-2">
              <button class="btn btn-primary btn-sm w-100" type="submit">Créer le dossier</button>
            </div>
          </form>
          <div v-if="studentRecordDuplicates.length" class="alert alert-warning py-2 small" role="alert">
            <strong>Correspondance(s) probable(s) détectée(s) :</strong>
            <ul class="mb-0 mt-1">
              <li v-for="dup in studentRecordDuplicates" :key="dup.id">
                {{ dup.matricule }} — {{ dup.nom }} {{ dup.prenoms }}
                <span v-if="dup.email">({{ dup.email }})</span>
                · Compte : {{ dup.account_login ?? 'Aucun compte' }}
              </li>
            </ul>
          </div>
          <div class="admin-record-toolbar">
            <input
              v-model="studentRecordSearch"
              class="form-control form-control-sm"
              style="max-width: 420px"
              placeholder="Rechercher un dossier (matricule, nom, courriel)…"
              aria-label="Rechercher un dossier étudiant"
              @keyup.enter="loadStudentRecords"
            />
            <button type="button" class="btn btn-outline-primary btn-sm" @click="loadStudentRecords">
              <i class="fas fa-search me-1" aria-hidden="true" />Rechercher
            </button>
          </div>
          <div v-if="studentRecords.length" class="table-responsive">
            <table class="sky-table table table-sm align-middle mb-0">
              <thead><tr><th>Matricule</th><th>Nom &amp; Prénoms</th><th>Courriel</th><th>Compte utilisateur</th><th>Fiche</th></tr></thead>
              <tbody>
                <tr v-for="rec in studentRecords" :key="rec.id">
                  <td>{{ rec.matricule }}</td>
                  <td>{{ rec.nom }} {{ rec.prenoms }}</td>
                  <td>{{ rec.email ?? '—' }}</td>
                  <td>{{ rec.account_login ? `${rec.account_login} (${rec.account_statut})` : 'Aucun compte' }}</td>
                  <td>
                    <button
                      class="btn btn-sm btn-outline-primary text-nowrap"
                      type="button"
                      :aria-label="`Télécharger la fiche PDF de ${rec.prenoms} ${rec.nom}`"
                      @click="downloadStudentProfile(rec)"
                    >
                      <i class="fas fa-download me-1" aria-hidden="true" />Télécharger PDF
                    </button>
                  </td>
                </tr>
              </tbody>
            </table>
          </div>
          <div v-else class="admin-record-empty">
            <i class="fas fa-user-graduate" aria-hidden="true" />
            <strong>Aucun dossier à afficher</strong>
            <span>Utilisez la recherche pour consulter les dossiers existants.</span>
          </div>
        </section>
      </div>
      <div v-if="adminSection === 'accounts'" class="col-12">
        <div class="eni-subfilter-pills" role="group" aria-label="Filtrer les formulaires de comptes">
          <button type="button" class="eni-subfilter-pill" :class="{ 'is-active': accountFocus === 'students' }" :aria-pressed="accountFocus === 'students'" @click="accountFocus = 'students'">
            Étudiants
          </button>
          <button type="button" class="eni-subfilter-pill" :class="{ 'is-active': accountFocus === 'teachers' }" :aria-pressed="accountFocus === 'teachers'" @click="accountFocus = 'teachers'">
            Enseignants
          </button>
          <button type="button" class="eni-subfilter-pill" :class="{ 'is-active': accountFocus === 'mandates' }" :aria-pressed="accountFocus === 'mandates'" @click="accountFocus = 'mandates'">
            Chefs de département
          </button>
          <button type="button" class="eni-subfilter-pill" :class="{ 'is-active': accountFocus === 'all' }" :aria-pressed="accountFocus === 'all'" @click="accountFocus = 'all'">
            Tout afficher
          </button>
        </div>
      </div>
      <div v-show="adminSection === 'all' || (adminSection === 'accounts' && (accountFocus === 'all' || accountFocus === 'students'))" class="col-12">
        <form class="sky-panel" @submit.prevent="createStudentAccount">
          <h2 class="h5">Créer un compte étudiant</h2>
          <p class="small text-muted">Compte lié au dossier choisi, avec le rôle Étudiant. Mot de passe initial : 12 caractères minimum.</p>
          <p v-if="!studentCandidates.length" class="alert alert-light py-2 mb-0" role="status">Aucun dossier étudiant actif sans compte n’est disponible.</p>
          <p v-if="accountMessage" class="alert alert-info py-2" role="status">{{ accountMessage }}</p>
          <div v-if="studentCandidates.length" class="row g-2 align-items-end">
            <div class="col-md-3">
              <label class="form-label">Dossier étudiant</label>
              <select v-model="studentAccount.studentId" class="form-select" required>
                <option value="" disabled>Choisir un étudiant</option>
                <option v-for="student in studentCandidates" :key="student.id" :value="student.id">
                  {{ student.matricule }} — {{ student.nom }} {{ student.prenoms }}
                </option>
              </select>
            </div>
            <div class="col-md-2">
              <label class="form-label">Identifiant</label>
              <input v-model="studentAccount.login" class="form-control" autocomplete="off" minlength="3" maxlength="80" required />
            </div>
            <div class="col-md-3">
              <label class="form-label">Courriel</label>
              <input v-model="studentAccount.email" class="form-control" type="email" maxlength="160" required />
            </div>
            <div class="col-md-3">
              <label class="form-label">Mot de passe initial</label>
              <input v-model="studentAccount.initialPassword" class="form-control" type="password" autocomplete="new-password" minlength="12" maxlength="72" required />
            </div>
            <div class="col-md-1">
              <button class="btn btn-primary w-100" type="submit" :disabled="!studentCandidates.length">Créer</button>
            </div>
          </div>
        </form>
      </div>
      <div v-show="adminSection === 'all' || (adminSection === 'accounts' && (accountFocus === 'all' || accountFocus === 'students'))" class="col-12">
        <form id="student-password-reset-form" class="sky-panel" @submit.prevent="resetStudentPassword">
          <h2 class="h5">Réinitialiser le mot de passe étudiant</h2>
          <p class="small text-muted">Réinitialise le mot de passe d’un compte étudiant actif. Minimum : 12 caractères.</p>
          <p v-if="!linkedStudentAccounts.length" class="alert alert-light py-2" role="status">Aucun compte étudiant actif n’est disponible.</p>
          <p v-if="passwordResetMessage" class="alert alert-info py-2" role="status">{{ passwordResetMessage }}</p>
          <div class="row g-2 align-items-end">
            <div class="col-md-5">
              <label class="form-label">Compte étudiant</label>
              <select id="student-password-reset-account" v-model="studentPasswordReset.studentId" class="form-select" required>
                <option value="" disabled>Choisir un compte</option>
                <option v-for="account in linkedStudentAccounts" :key="account.id" :value="account.id">
                  {{ account.matricule }} — {{ account.nom }} {{ account.prenoms }} ({{ account.login }})
                </option>
              </select>
            </div>
            <div class="col-md-5">
              <label class="form-label">Nouveau mot de passe (12 caractères minimum)</label>
              <input id="student-password-reset-password" v-model="studentPasswordReset.initialPassword" class="form-control" type="password" autocomplete="new-password" minlength="12" maxlength="72" required />
            </div>
            <div class="col-md-2">
              <button class="btn btn-outline-primary w-100" type="submit" :disabled="!linkedStudentAccounts.length">Réinitialiser</button>
            </div>
          </div>
        </form>
      </div>
      <div v-show="adminSection === 'all' || (adminSection === 'accounts' && (accountFocus === 'all' || accountFocus === 'mandates'))" class="col-12">
        <section class="sky-panel">
          <h2 class="h5">Passation de mandat — Chef de département</h2>
          <p class="small text-muted">
            La passation clôt le mandat précédent et conserve son historique.
          </p>
          <p v-if="handoverMessage" class="alert alert-success py-2 small" role="status">{{ handoverMessage }}</p>
          <p v-if="handoverError" class="alert alert-danger py-2 small" role="alert">{{ handoverError }}</p>
          <form class="row g-2 align-items-end mb-3" @submit.prevent="executeHandover">
            <div class="col-md-6 col-xl-3">
              <label class="form-label small" for="handover-dept">Département</label>
              <select id="handover-dept" v-model="handoverForm.departmentId" class="form-select form-select-sm" required>
                <option value="" disabled>Choisir un département</option>
                <option v-for="dept in departmentHeadOptions.departments" :key="dept.id" :value="dept.id">{{ dept.label }}</option>
              </select>
            </div>
            <div class="col-md-6 col-xl-3">
              <label class="form-label small" for="handover-teacher">Enseignant titulaire</label>
              <select id="handover-teacher" v-model="handoverForm.teacherId" class="form-select form-select-sm" required>
                <option value="" disabled>Choisir un enseignant</option>
                <option v-for="t in mandatesState.eligibleTeachers" :key="t.id" :value="t.id">
                  {{ t.code }} — {{ t.nom }} {{ t.prenoms }} {{ t.account_login ? `(${t.account_login})` : '(sans compte)' }}
                </option>
              </select>
            </div>
            <div class="col-md-4 col-xl-2">
              <label class="form-label small" for="handover-from">Prise d’effet</label>
              <input id="handover-from" v-model="handoverForm.validFrom" class="form-control form-control-sm" type="date" required />
            </div>
            <div class="col-md-4 col-xl-2">
              <label class="form-label small" for="handover-ref">Référence nomination</label>
              <input id="handover-ref" v-model="handoverForm.appointmentReference" class="form-control form-control-sm" maxlength="100" required />
            </div>
            <div class="col-md-4 col-xl-2">
              <button class="btn btn-warning btn-sm w-100" type="submit" :disabled="!mandatesState.eligibleTeachers.length || !departmentHeadOptions.departments.length">
                Nommer / Passer le mandat
              </button>
            </div>
            <template v-if="selectedHandoverTeacher && !selectedHandoverTeacher.account_id">
              <div class="col-md-4">
                <label class="form-label small" for="handover-login">Identifiant (nouveau compte)</label>
                <input id="handover-login" v-model="handoverForm.login" class="form-control form-control-sm" minlength="3" maxlength="80" required />
              </div>
              <div class="col-md-4">
                <label class="form-label small" for="handover-email">Courriel</label>
                <input id="handover-email" v-model="handoverForm.email" class="form-control form-control-sm" type="email" maxlength="160" required />
              </div>
              <div class="col-md-4">
                <label class="form-label small" for="handover-pw">Mot de passe initial (12+ car.)</label>
                <input id="handover-pw" v-model="handoverForm.initialPassword" class="form-control form-control-sm" type="password" minlength="12" maxlength="72" required />
              </div>
            </template>
          </form>
          <div v-if="mandatesState.mandates.length" class="table-responsive" style="max-height: 200px">
            <table class="table table-sm small mb-0">
              <thead><tr><th>Département</th><th>Titulaire</th><th>Période</th><th>Référence</th><th>Statut</th></tr></thead>
              <tbody>
                <tr v-for="m in mandatesState.mandates" :key="m.id">
                  <td>{{ m.department_code }} · {{ m.department_label }}</td>
                  <td>{{ m.prenoms }} {{ m.nom }} ({{ m.login }})</td>
                  <td>{{ m.date_debut }} → {{ m.date_fin ?? 'En cours' }}</td>
                  <td>{{ m.reference_nomination ?? '—' }}</td>
                  <td><StatusBadge :status="m.statut" /></td>
                </tr>
              </tbody>
            </table>
          </div>
        </section>
      </div>
      <div v-show="adminSection === 'all' || (adminSection === 'accounts' && (accountFocus === 'all' || accountFocus === 'teachers'))" class="col-12">
        <form class="sky-panel" @submit.prevent="createTeacherAccount">
          <h2 class="h5">Créer un compte enseignant</h2>
          <p class="small text-muted">Le compte est lié à une fiche enseignant. Un chef de département conserve un compte avec ses deux rôles.</p>
          <p v-if="!teacherAccountOptions.teachers.length" class="alert alert-light py-2" role="status">Aucun enseignant actif sans compte n’est disponible.</p>
          <p v-if="teacherAccountMessage" class="alert alert-info py-2" role="status">{{ teacherAccountMessage }}</p>
          <div class="row g-2 align-items-end">
            <div class="col-md-3">
              <label class="form-label">Enseignant</label>
              <select v-model="teacherAccount.teacherId" class="form-select" required>
                <option value="" disabled>Choisir une fiche enseignant</option>
                <option v-for="teacher in teacherAccountOptions.teachers" :key="teacher.id" :value="teacher.id">
                  {{ teacher.code }} — {{ teacher.nom }} {{ teacher.prenoms }}
                </option>
              </select>
            </div>
            <div class="col-md-2">
              <label class="form-label">Identifiant</label>
              <input v-model="teacherAccount.login" class="form-control" autocomplete="off" minlength="3" maxlength="80" required />
            </div>
            <div class="col-md-3">
              <label class="form-label">Courriel</label>
              <input v-model="teacherAccount.email" class="form-control" type="email" maxlength="160" required />
            </div>
            <div class="col-md-3">
              <label class="form-label">Mot de passe initial</label>
              <input v-model="teacherAccount.initialPassword" class="form-control" type="password" autocomplete="new-password" minlength="12" maxlength="72" required />
            </div>
            <div class="col-md-1">
              <button class="btn btn-primary w-100" type="submit" :disabled="!teacherAccountOptions.teachers.length">Créer</button>
            </div>
          </div>
          <div v-if="teacherAccountOptions.linked.length" class="small text-muted mt-2">
            {{ teacherAccountOptions.linked.length }} compte(s) enseignant(s) déjà liés, dont les éventuels chefs de département.
          </div>
        </form>
      </div>
      <div v-show="adminSection === 'all' || (adminSection === 'accounts' && (accountFocus === 'all' || accountFocus === 'mandates'))" class="col-12">
        <form class="sky-panel" @submit.prevent="createDepartmentHeadAccount">
          <h2 class="h5">Créer un compte de chef de département</h2>
          <p class="small text-muted">Le compte est lié à un enseignant et à une nomination datée. Son accès est limité au département choisi.</p>
          <p v-if="!departmentHeadOptions.teachers.length" class="alert alert-light py-2" role="status">Aucun enseignant actif sans compte n’est disponible.</p>
          <p v-if="!departmentHeadOptions.departments.length" class="alert alert-light py-2" role="status">Aucun département actif n’est disponible.</p>
          <p v-if="departmentHeadMessage" class="alert alert-info py-2" role="status">{{ departmentHeadMessage }}</p>
          <div class="row g-2 align-items-end">
            <div class="col-md-3">
              <label class="form-label">Enseignant</label>
              <select v-model="departmentHeadAccount.teacherId" class="form-select" required>
                <option value="" disabled>Choisir un enseignant</option>
                <option v-for="teacher in departmentHeadOptions.teachers" :key="teacher.id" :value="teacher.id">
                  {{ teacher.code }} — {{ teacher.nom }} {{ teacher.prenoms }}
                </option>
              </select>
            </div>
            <div class="col-md-3">
              <label class="form-label">Département</label>
              <select v-model="departmentHeadAccount.departmentId" class="form-select" required>
                <option value="" disabled>Choisir un département</option>
                <option v-for="department in departmentHeadOptions.departments" :key="department.id" :value="department.id">
                  {{ department.label }}
                </option>
              </select>
            </div>
            <div class="col-md-2">
              <label class="form-label">Identifiant</label>
              <input v-model="departmentHeadAccount.login" class="form-control" autocomplete="off" minlength="3" maxlength="80" required />
            </div>
            <div class="col-md-4">
              <label class="form-label">Courriel</label>
              <input v-model="departmentHeadAccount.email" class="form-control" type="email" maxlength="160" required />
            </div>
            <div class="col-md-3">
              <label class="form-label">Mot de passe initial</label>
              <input v-model="departmentHeadAccount.initialPassword" class="form-control" type="password" autocomplete="new-password" minlength="12" maxlength="72" required />
            </div>
            <div class="col-md-3">
              <label class="form-label">Début de fonction</label>
              <input v-model="departmentHeadAccount.validFrom" class="form-control" type="date" required />
            </div>
            <div class="col-md-3">
              <label class="form-label">Fin de fonction (facultative)</label>
              <input v-model="departmentHeadAccount.validUntil" class="form-control" type="date" />
            </div>
            <div class="col-md-3">
              <label class="form-label">Référence de nomination</label>
              <input v-model="departmentHeadAccount.appointmentReference" class="form-control" maxlength="100" required />
            </div>
            <div class="col-md-3">
              <button class="btn btn-primary w-100" type="submit" :disabled="!departmentHeadOptions.teachers.length || !departmentHeadOptions.departments.length">
                Créer le compte
              </button>
            </div>
          </div>
        </form>
      </div>
      <div v-show="adminSection === 'all' || adminSection === 'referentiel'" class="col-md-3">
        <div class="sky-panel">
          <label class="form-label">Module</label>
          <select v-model="selected" class="form-select">
            <option v-for="resource in resources" :key="resource.name" :value="resource.name">
              {{ resource.label }}
            </option>
          </select>
        </div>
      </div>
      <div v-show="adminSection === 'all' || adminSection === 'referentiel'" class="col-md-9">
        <div class="sky-panel">
          <div class="d-flex justify-content-between align-items-center flex-wrap gap-2 mb-3">
            <h2 class="h5 mb-0">{{ formatColumnLabel(selected) }}</h2>
            <div class="d-flex gap-2">
              <input v-model="search" class="form-control form-control-sm" style="width: 200px" placeholder="Rechercher" />
              <button class="btn btn-sm btn-outline-secondary" type="button" @click="load">Actualiser</button>
            </div>
          </div>
          <p v-if="loading" class="text-muted">Chargement…</p>
          <div v-else class="table-responsive">
            <table class="sky-table table table-sm">
              <thead>
                <tr>
                  <th v-for="column in columns" :key="column.name">{{ formatColumnLabel(column.name) }}</th>
                  <th v-if="!selectedResourceIsReadOnly">Action</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="row in visibleRows" :key="String(row.id)">
                  <td v-for="column in columns" :key="column.name">{{ row[column.name] }}</td>
                  <td v-if="!selectedResourceIsReadOnly">
                    <button class="btn btn-sm btn-outline-primary me-1" type="button" @click="edit(row)">Modifier</button>
                    <button class="btn btn-sm btn-outline-danger" type="button" @click="remove(row.id)">Supprimer</button>
                  </td>
                </tr>
                <tr v-if="!visibleRows.length">
                  <td :colspan="columns.length + (selectedResourceIsReadOnly ? 0 : 1)" class="text-center text-muted">Aucune donnée.</td>
                </tr>
              </tbody>
            </table>
          </div>

          <form v-if="!selectedResourceIsReadOnly" class="create mt-4 pt-3 border-top" @submit.prevent="save">
            <h2 class="h5">{{ editingId ? 'Modifier l’enregistrement' : 'Nouvel enregistrement' }}</h2>
            <div class="row g-2 mb-3">
              <div v-for="column in editableColumns" :key="column.name" class="col-md-4">
                <label class="form-label small">{{ formatColumnLabel(column.name) }}</label>
                <input
                  v-model="form[column.name]"
                  class="form-control form-control-sm"
                  :required="!column.nullable"
                  :placeholder="column.type"
                />
              </div>
            </div>
            <button class="btn btn-primary btn-sm" type="submit">
              {{ editingId ? 'Mettre à jour' : 'Enregistrer' }}
            </button>
            <button v-if="editingId" class="btn btn-outline-secondary btn-sm ms-2" type="button" @click="cancelEdit">
              Annuler
            </button>
          </form>
        </div>
      </div>
    </div>
  </SkyLearnLayout>
</template>
