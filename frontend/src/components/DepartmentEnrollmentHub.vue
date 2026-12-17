<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { formatDateFr } from '../utils/formatters'
import {
  departmentApi,
  type DepartmentEnrollment,
  type DepartmentStudentRecord,
  type EnrollmentReferences,
} from '../services/api'

const props = defineProps<{ departmentId: string }>()

const references = ref<EnrollmentReferences>({ programs: [], promotions: [], groups: [] })
const enrollments = ref<DepartmentEnrollment[]>([])
const students = ref<DepartmentStudentRecord[]>([])
const loading = ref(false)
const saving = ref(false)
const error = ref('')
const notice = ref('')
const useExistingStudent = ref(false)
const detailTarget = ref<DepartmentEnrollment | null>(null)
const fieldErrors = reactive<Record<string, string>>({})

const maxBirthDate = computed(() => {
  const yesterday = new Date()
  yesterday.setDate(yesterday.getDate() - 1)
  return yesterday.toISOString().slice(0, 10)
})

function validateStudentFields(): boolean {
  Object.keys(fieldErrors).forEach((k) => delete fieldErrors[k])
  if (useExistingStudent.value) return true

  const nom = enrollmentForm.nom.trim()
  const prenoms = enrollmentForm.prenoms.trim()
  if (nom.length < 2) fieldErrors.nom = 'Le nom doit comporter au moins 2 caractères.'
  if (prenoms.length < 2) fieldErrors.prenoms = 'Le prénom doit comporter au moins 2 caractères.'

  if (enrollmentForm.dateNaissance) {
    const today = new Date().toISOString().slice(0, 10)
    if (enrollmentForm.dateNaissance >= today || enrollmentForm.dateNaissance < '1900-01-01') {
      fieldErrors.dateNaissance = 'La date de naissance doit être antérieure à aujourd’hui (et après 1900).'
    }
  }
  if (enrollmentForm.email.trim()) {
    const email = enrollmentForm.email.trim()
    if (!/^[^\s@]+@[^\s@]+\.[^\s@]{2,}$/.test(email)) {
      fieldErrors.email = 'Format d’adresse électronique invalide (ex. nom@domaine.ml).'
    }
  }
  if (enrollmentForm.telephone.trim()) {
    const tel = enrollmentForm.telephone.trim()
    const digits = tel.replace(/\D/g, '')
    if (!/^\+?[0-9][0-9\s().-]{6,22}[0-9]$/.test(tel) || digits.length < 8 || digits.length > 15) {
      fieldErrors.telephone = 'Format international attendu : 8 à 15 chiffres (ex. +223 70 00 00 00).'
    }
  }
  return Object.keys(fieldErrors).length === 0
}

const enrollmentForm = reactive({
  studentId: '',
  nom: '',
  prenoms: '',
  dateNaissance: '',
  email: '',
  telephone: '',
  promotionId: '',
  programId: '',
  groupId: '',
  enrolledAt: new Date().toISOString().slice(0, 10),
})
const groupForm = reactive({ classId: '', code: '', label: '' })
const enrollmentPrograms = computed(() =>
  references.value.programs.filter((program) => {
    const promotion = references.value.promotions.find((item) => item.id === enrollmentForm.promotionId)
    return !promotion || promotion.class_id === program.class_id
  }),
)
const enrollmentGroups = computed(() =>
  references.value.groups.filter((group) => {
    const program = enrollmentPrograms.value.find((item) => item.id === enrollmentForm.programId)
    return !program || group.class_id === program.class_id
  }),
)
const groupClasses = computed(() =>
  [...new Map(references.value.programs.map((program) => [program.class_id, {
    id: program.class_id,
    code: program.class_code,
    label: program.class_label,
  }])).values()],
)
const pendingEnrollments = computed(() => enrollments.value.filter((item) => item.status === 'BROUILLON'))

async function load() {
  if (!props.departmentId) return
  loading.value = true
  error.value = ''
  try {
    const [nextReferences, nextEnrollments, nextStudents] = await Promise.all([
      departmentApi.enrollmentReferences(props.departmentId),
      departmentApi.enrollments(props.departmentId),
      departmentApi.studentRecords(props.departmentId),
    ])
    references.value = nextReferences
    enrollments.value = nextEnrollments
    students.value = nextStudents
    if (!enrollmentForm.promotionId) enrollmentForm.promotionId = nextReferences.promotions[0]?.id ?? ''
    if (!enrollmentForm.programId) enrollmentForm.programId = enrollmentPrograms.value[0]?.id ?? ''
    if (!groupForm.classId) groupForm.classId = groupClasses.value[0]?.id ?? ''
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : 'Chargement de la scolarité impossible.'
  } finally {
    loading.value = false
  }
}

function resetNotice() {
  error.value = ''
  notice.value = ''
}

async function createEnrollment() {
  resetNotice()
  if (!validateStudentFields()) {
    error.value = 'Veuillez corriger les champs signalés dans le formulaire.'
    return
  }
  saving.value = true
  try {
    const result = await departmentApi.createEnrollment(props.departmentId, {
      ...(useExistingStudent.value
        ? { studentId: enrollmentForm.studentId }
        : {
            nom: enrollmentForm.nom,
            prenoms: enrollmentForm.prenoms,
            dateNaissance: enrollmentForm.dateNaissance || null,
            email: enrollmentForm.email || null,
            telephone: enrollmentForm.telephone || null,
          }),
      promotionId: enrollmentForm.promotionId,
      programId: enrollmentForm.programId,
      groupId: enrollmentForm.groupId || null,
      enrolledAt: enrollmentForm.enrolledAt,
    })
    notice.value = `Inscription ${result.reference} créée en brouillon. Matricule étudiant : ${result.matricule}.`
    Object.assign(enrollmentForm, {
      studentId: '',
      nom: '',
      prenoms: '',
      dateNaissance: '',
      email: '',
      telephone: '',
      groupId: '',
    })
    await load()
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : 'Création de l’inscription impossible.'
  } finally {
    saving.value = false
  }
}

async function validateEnrollment(enrollment: DepartmentEnrollment) {
  resetNotice()
  saving.value = true
  try {
    const result = await departmentApi.validateEnrollment(props.departmentId, enrollment.enrollment_id)
    notice.value = `Inscription validée; ${result.coursesEnrolled} unité(s) du programme ont été inscrites automatiquement.`
    await load()
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : 'Validation de l’inscription impossible.'
  } finally {
    saving.value = false
  }
}

async function createGroup() {
  resetNotice()
  saving.value = true
  try {
    const group = await departmentApi.createGroup(props.departmentId, groupForm.classId, {
      code: groupForm.code,
      label: groupForm.label,
    })
    notice.value = `Groupe ${group.code} créé pour ${group.label}.`
    groupForm.code = ''
    groupForm.label = ''
    await load()
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : 'Création du groupe impossible.'
  } finally {
    saving.value = false
  }
}

watch(() => props.departmentId, load)
watch(() => enrollmentForm.promotionId, () => {
  if (!enrollmentPrograms.value.some((program) => program.id === enrollmentForm.programId)) {
    enrollmentForm.programId = enrollmentPrograms.value[0]?.id ?? ''
  }
  enrollmentForm.groupId = ''
})
watch(() => enrollmentForm.programId, () => { enrollmentForm.groupId = '' })
watch(() => groupForm.classId, () => {
  if (!groupClasses.value.some((item) => item.id === groupForm.classId)) {
    groupForm.classId = groupClasses.value[0]?.id ?? ''
  }
})

onMounted(load)
</script>

<template>
  <section class="enrollment-workspace">
    <div class="d-flex justify-content-between align-items-start flex-wrap gap-2 mb-3">
      <div>
        <h2 class="h4 mb-1">Gestion de la scolarité</h2>
        <p class="small text-muted mb-0">Dossiers, inscriptions annuelles et transferts du département.</p>
      </div>
      <button class="btn btn-outline-secondary btn-sm" type="button" :disabled="loading || saving" @click="load">
        <i class="fas fa-sync-alt me-1" />Actualiser
      </button>
    </div>

    <p v-if="error" class="alert alert-danger py-2" role="alert">{{ error }}</p>
    <p v-if="notice" class="alert alert-success py-2" role="status">{{ notice }}</p>
    <p v-if="loading" class="small text-muted" role="status">Chargement des dossiers…</p>

    <div class="row g-3">
      <div class="col-xl-8">
        <form class="sky-panel h-100" @submit.prevent="createEnrollment">
          <h3 class="h5">Créer une inscription annuelle</h3>
          <p class="small text-muted">
            Le matricule est généré automatiquement. L’inscription reste en brouillon jusqu’à sa validation.
          </p>
          <div class="d-flex flex-wrap gap-3 mb-3">
            <label class="form-check">
              <input v-model="useExistingStudent" class="form-check-input" type="radio" :value="false" name="student-mode" />
              <span class="form-check-label">Nouveau dossier étudiant</span>
            </label>
            <label class="form-check">
              <input v-model="useExistingStudent" class="form-check-input" type="radio" :value="true" name="student-mode" />
              <span class="form-check-label">Étudiant déjà inscrit dans le département</span>
            </label>
          </div>

          <div v-if="useExistingStudent" class="mb-3">
            <label class="form-label" for="enrollment-student">Dossier étudiant</label>
            <select id="enrollment-student" v-model="enrollmentForm.studentId" class="form-select" required>
              <option value="" disabled>Choisir un étudiant</option>
              <option v-for="student in students" :key="student.id" :value="student.id">
                {{ student.matricule }} — {{ student.nom }} {{ student.prenoms }}
              </option>
            </select>
            <p v-if="!students.length" class="small text-muted mt-1 mb-0">Aucun dossier étudiant existant dans ce département.</p>
          </div>
          <div v-else class="row g-2 mb-3">
            <div class="col-md-6">
              <label class="form-label" for="enrollment-last-name">Nom</label>
              <input id="enrollment-last-name" v-model="enrollmentForm.nom" class="form-control" minlength="2" maxlength="100" required />
              <div v-if="fieldErrors.nom" class="text-danger small mt-1">{{ fieldErrors.nom }}</div>
            </div>
            <div class="col-md-6">
              <label class="form-label" for="enrollment-first-name">Prénoms</label>
              <input id="enrollment-first-name" v-model="enrollmentForm.prenoms" class="form-control" minlength="2" maxlength="150" required />
              <div v-if="fieldErrors.prenoms" class="text-danger small mt-1">{{ fieldErrors.prenoms }}</div>
            </div>
            <div class="col-md-4">
              <label class="form-label" for="enrollment-birth-date">Date de naissance</label>
              <input id="enrollment-birth-date" v-model="enrollmentForm.dateNaissance" class="form-control" type="date" min="1900-01-01" :max="maxBirthDate" />
              <div v-if="fieldErrors.dateNaissance" class="text-danger small mt-1">{{ fieldErrors.dateNaissance }}</div>
            </div>
            <div class="col-md-4">
              <label class="form-label" for="enrollment-email">Courriel</label>
              <input id="enrollment-email" v-model="enrollmentForm.email" class="form-control" type="email" maxlength="160" placeholder="ex. nom@domaine.ml" />
              <div v-if="fieldErrors.email" class="text-danger small mt-1">{{ fieldErrors.email }}</div>
            </div>
            <div class="col-md-4">
              <label class="form-label" for="enrollment-phone">Téléphone</label>
              <input id="enrollment-phone" v-model="enrollmentForm.telephone" class="form-control" type="tel" maxlength="25" placeholder="ex. +223 70 00 00 00" />
              <div v-if="fieldErrors.telephone" class="text-danger small mt-1">{{ fieldErrors.telephone }}</div>
            </div>
          </div>

          <div class="row g-2 align-items-end">
            <div class="col-md-6">
              <label class="form-label" for="enrollment-promotion">Promotion et année</label>
              <select id="enrollment-promotion" v-model="enrollmentForm.promotionId" class="form-select" required>
                <option value="" disabled>Choisir une promotion</option>
                <option v-for="promotion in references.promotions" :key="promotion.id" :value="promotion.id">
                  {{ promotion.academic_year }} · {{ promotion.label }}
                </option>
              </select>
            </div>
            <div class="col-md-6">
              <label class="form-label" for="enrollment-program">Programme actif</label>
              <select id="enrollment-program" v-model="enrollmentForm.programId" class="form-select" required>
                <option value="" disabled>Choisir un programme</option>
                <option v-for="program in enrollmentPrograms" :key="program.id" :value="program.id">
                  {{ program.code }} v{{ program.version }} · {{ program.class_label }}
                </option>
              </select>
            </div>
            <div class="col-md-4">
              <label class="form-label" for="enrollment-group">Groupe (facultatif)</label>
              <select id="enrollment-group" v-model="enrollmentForm.groupId" class="form-select">
                <option value="">Aucun groupe</option>
                <option v-for="group in enrollmentGroups" :key="group.id" :value="group.id">{{ group.code }} · {{ group.label }}</option>
              </select>
            </div>
            <div class="col-md-4">
              <label class="form-label" for="enrollment-date">Date d’inscription</label>
              <input id="enrollment-date" v-model="enrollmentForm.enrolledAt" class="form-control" type="date" required />
            </div>
            <div class="col-md-4">
              <button class="btn btn-primary w-100" type="submit" :disabled="saving || !references.promotions.length || !enrollmentPrograms.length || (useExistingStudent && !students.length)">
                Créer le brouillon
              </button>
            </div>
          </div>
        </form>
      </div>

      <div class="col-xl-4">
        <form class="sky-panel h-100" @submit.prevent="createGroup">
          <h3 class="h5">Créer un groupe pédagogique</h3>
          <p class="small text-muted">Le groupe ne peut être affecté qu’aux étudiants de sa classe.</p>
          <label class="form-label" for="group-class">Classe</label>
          <select id="group-class" v-model="groupForm.classId" class="form-select mb-2" required>
            <option value="" disabled>Choisir une classe</option>
            <option v-for="item in groupClasses" :key="item.id" :value="item.id">{{ item.code }} · {{ item.label }}</option>
          </select>
          <label class="form-label" for="group-code">Code</label>
          <input id="group-code" v-model="groupForm.code" class="form-control mb-2" maxlength="40" required />
          <label class="form-label" for="group-label">Libellé</label>
          <input id="group-label" v-model="groupForm.label" class="form-control mb-3" maxlength="120" required />
          <button class="btn btn-outline-primary" type="submit" :disabled="saving || !groupClasses.length">Créer le groupe</button>
        </form>
      </div>
    </div>

    <section class="sky-panel mt-3">
      <div class="d-flex justify-content-between align-items-center gap-2 mb-3">
        <div>
          <h3 class="h5 mb-1">Inscriptions et historique courant</h3>
          <p class="small text-muted mb-0">{{ pendingEnrollments.length }} brouillon(s) à valider · {{ enrollments.length }} inscription(s)</p>
        </div>
      </div>
      <div class="table-responsive">
        <table class="sky-table table table-sm align-middle mb-0">
          <thead>
            <tr>
              <th>Étudiant</th>
              <th>Année / promotion</th>
              <th>Classe / groupe</th>
              <th>Programme</th>
              <th>Statut</th>
              <th>Depuis</th>
              <th>Actions</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="enrollment in enrollments" :key="enrollment.enrollment_id">
              <td><strong>{{ enrollment.nom }} {{ enrollment.prenoms }}</strong><div class="small text-muted">{{ enrollment.matricule }}</div></td>
              <td>{{ enrollment.academic_year }}<div class="small text-muted">{{ enrollment.promotion_label }}</div></td>
              <td>{{ enrollment.class_code }}<div class="small text-muted">{{ enrollment.group_code ?? 'Sans groupe' }}</div></td>
              <td>{{ enrollment.program_code }} v{{ enrollment.program_version }}</td>
              <td><span class="status-badge" :class="{ 'status-active': enrollment.status === 'VALIDEE' }">{{ enrollment.status }}</span></td>
              <td>{{ formatDateFr(enrollment.placement_from) }}<div v-if="enrollment.placement_until" class="small text-muted">Jusqu’au {{ formatDateFr(enrollment.placement_until) }}</div></td>
              <td>
                <div class="d-flex gap-1">
                  <button v-if="enrollment.status === 'BROUILLON'" class="btn btn-sm btn-outline-primary" type="button" :disabled="saving" @click="validateEnrollment(enrollment)">Valider</button>
                  <button v-else class="btn btn-sm btn-outline-secondary" type="button" @click="detailTarget = enrollment">Détails</button>
                </div>
              </td>
            </tr>
            <tr v-if="!enrollments.length">
              <td colspan="7" class="text-center text-muted py-4">Aucune inscription dans ce département.</td>
            </tr>
          </tbody>
        </table>
      </div>
    </section>

    <div v-if="detailTarget" class="dialog-backdrop" @click.self="detailTarget = null">
      <section class="edit-dialog" role="dialog" aria-modal="true" aria-labelledby="enrollment-detail-title">
        <div class="d-flex justify-content-between align-items-start mb-3">
          <div>
            <p class="small text-muted mb-1">DOSSIER D’INSCRIPTION</p>
            <h2 id="enrollment-detail-title" class="h5 mb-0">{{ detailTarget.nom }} {{ detailTarget.prenoms }}</h2>
          </div>
          <button class="btn btn-sm btn-light" type="button" aria-label="Fermer" @click="detailTarget = null">
            <i class="fas fa-times" />
          </button>
        </div>
        <dl class="row small mb-3">
          <dt class="col-5 text-muted">Matricule</dt><dd class="col-7">{{ detailTarget.matricule }}</dd>
          <dt class="col-5 text-muted">Année académique</dt><dd class="col-7">{{ detailTarget.academic_year }}</dd>
          <dt class="col-5 text-muted">Promotion</dt><dd class="col-7">{{ detailTarget.promotion_label }}</dd>
          <dt class="col-5 text-muted">Classe / Groupe</dt><dd class="col-7">{{ detailTarget.class_code }} · {{ detailTarget.group_code ?? 'Sans groupe' }}</dd>
          <dt class="col-5 text-muted">Programme</dt><dd class="col-7">{{ detailTarget.program_code }} v{{ detailTarget.program_version }}</dd>
          <dt class="col-5 text-muted">Statut</dt><dd class="col-7">{{ detailTarget.status }}</dd>
          <dt class="col-5 text-muted">Placement depuis</dt><dd class="col-7">{{ formatDateFr(detailTarget.placement_from) }}</dd>
        </dl>
        <p class="small text-muted mb-3">
          Les opérations de transfert ou de réorientation administrative sont désactivées dans cette vue tant que le circuit institutionnel associé n’est pas arbitré.
        </p>
        <div class="d-flex justify-content-end">
          <button class="btn btn-primary btn-sm" type="button" @click="detailTarget = null">Fermer</button>
        </div>
      </section>
    </div>
  </section>
</template>
