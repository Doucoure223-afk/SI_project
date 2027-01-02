<script setup lang="ts">
import { computed, onMounted, onUnmounted, reactive, ref, watch } from 'vue'
import { formatDateFr } from '../utils/formatters'
import {
  departmentApi,
  type DepartmentEnrollment,
  type EnrollmentReferences,
} from '../services/api'

const props = defineProps<{ departmentId: string }>()

const references = ref<EnrollmentReferences>({ programs: [], promotions: [], groups: [] })
const enrollments = ref<DepartmentEnrollment[]>([])
const loading = ref(false)
const saving = ref(false)
const error = ref('')
const notice = ref('')

const filters = reactive({
  query: '',
  academicYear: '',
  programCode: '',
  promotionId: '',
  classCode: '',
  groupFilter: '',
  status: '',
})
const sortBy = ref<'nom' | 'matricule' | 'date' | 'classe' | 'statut'>('nom')
const sortDirection = ref<'asc' | 'desc'>('asc')
const currentPage = ref(1)
const pageSize = 15

const groupForm = reactive({ classId: '', code: '', label: '' })
const showGroupForm = ref(false)
const showAdvancedFilters = ref(false)

type StudentDetailData = Awaited<ReturnType<typeof departmentApi.enrollmentStudentDetail>>
const detailTarget = ref<DepartmentEnrollment | null>(null)
const studentDetail = ref<StudentDetailData | null>(null)
const loadingDetail = ref(false)
const detailError = ref('')

const groupClasses = computed(() =>
  [...new Map(references.value.programs.map((program) => [program.class_id, {
    id: program.class_id,
    code: program.class_code,
    label: program.class_label,
  }])).values()],
)

const academicYearOptions = computed(() =>
  [...new Set(enrollments.value.map((e) => e.academic_year))].sort().reverse(),
)
const programOptions = computed(() =>
  [...new Set(enrollments.value.map((e) => e.program_code))].sort(),
)
const promotionOptions = computed(() =>
  [...new Map(enrollments.value.map((e) => [e.promotion_id, { id: e.promotion_id, label: e.promotion_label }])).values()],
)
const classOptions = computed(() =>
  [...new Set(enrollments.value.map((e) => e.class_code))].sort(),
)
const groupOptions = computed(() =>
  [...new Set(enrollments.value.map((e) => e.group_code).filter((g): g is string => Boolean(g)))].sort(),
)
const statusOptions = computed(() =>
  [...new Set(enrollments.value.map((e) => e.status))].sort(),
)

const hasActiveFilters = computed(() =>
  Boolean(
    filters.query.trim()
      || filters.academicYear
      || filters.programCode
      || filters.promotionId
      || filters.classCode
      || filters.groupFilter
      || filters.status,
  ),
)

const filteredEnrollments = computed(() => {
  const q = filters.query.trim().toLowerCase()
  const list = enrollments.value.filter((item) => {
    if (q) {
      const haystack = `${item.matricule} ${item.nom} ${item.prenoms} ${item.reference} ${item.email ?? ''}`.toLowerCase()
      if (!haystack.includes(q)) return false
    }
    if (filters.academicYear && item.academic_year !== filters.academicYear) return false
    if (filters.programCode && item.program_code !== filters.programCode) return false
    if (filters.promotionId && item.promotion_id !== filters.promotionId) return false
    if (filters.classCode && item.class_code !== filters.classCode) return false
    if (filters.groupFilter === '__NONE__' && item.group_code !== null) return false
    if (filters.groupFilter && filters.groupFilter !== '__NONE__' && item.group_code !== filters.groupFilter) return false
    if (filters.status && item.status !== filters.status) return false
    return true
  })

  const dir = sortDirection.value === 'asc' ? 1 : -1
  return [...list].sort((a, b) => {
    switch (sortBy.value) {
      case 'matricule':
        return a.matricule.localeCompare(b.matricule) * dir
      case 'date':
        return a.enrolled_at.localeCompare(b.enrolled_at) * dir
      case 'classe':
        return a.class_code.localeCompare(b.class_code) * dir
      case 'statut':
        return a.status.localeCompare(b.status) * dir
      case 'nom':
      default:
        return `${a.nom} ${a.prenoms}`.localeCompare(`${b.nom} ${b.prenoms}`) * dir
    }
  })
})

const totalPages = computed(() => Math.max(1, Math.ceil(filteredEnrollments.value.length / pageSize)))
const paginatedEnrollments = computed(() => {
  const start = (currentPage.value - 1) * pageSize
  return filteredEnrollments.value.slice(start, start + pageSize)
})

const withoutGroupCount = computed(() => enrollments.value.filter((e) => !e.group_code).length)

watch(
  () => ({ ...filters, sortBy: sortBy.value, sortDirection: sortDirection.value }),
  () => { currentPage.value = 1 },
)

function resetFilters() {
  filters.query = ''
  filters.academicYear = ''
  filters.programCode = ''
  filters.promotionId = ''
  filters.classCode = ''
  filters.groupFilter = ''
  filters.status = ''
}

function toggleSort(column: typeof sortBy.value) {
  if (sortBy.value === column) {
    sortDirection.value = sortDirection.value === 'asc' ? 'desc' : 'asc'
  } else {
    sortBy.value = column
    sortDirection.value = 'asc'
  }
}

function ariaSortFor(column: typeof sortBy.value): 'ascending' | 'descending' | 'none' {
  if (sortBy.value !== column) return 'none'
  return sortDirection.value === 'asc' ? 'ascending' : 'descending'
}

function sortMarker(column: typeof sortBy.value): string {
  if (sortBy.value !== column) return '↕'
  return sortDirection.value === 'asc' ? '▲' : '▼'
}

async function load() {
  if (!props.departmentId) return
  loading.value = true
  error.value = ''
  try {
    const [nextReferences, nextEnrollments] = await Promise.all([
      departmentApi.enrollmentReferences(props.departmentId),
      departmentApi.enrollments(props.departmentId),
    ])
    references.value = nextReferences
    enrollments.value = nextEnrollments
    if (!groupForm.classId) groupForm.classId = groupClasses.value[0]?.id ?? ''
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : 'Chargement de la scolarité impossible.'
  } finally {
    loading.value = false
  }
}

async function openStudentDetail(enrollment: DepartmentEnrollment) {
  detailTarget.value = enrollment
  studentDetail.value = null
  detailError.value = ''
  loadingDetail.value = true
  try {
    studentDetail.value = await departmentApi.enrollmentStudentDetail(props.departmentId, enrollment.student_id)
  } catch (reason) {
    detailError.value = reason instanceof Error ? reason.message : 'Chargement de la fiche étudiant impossible.'
  } finally {
    loadingDetail.value = false
  }
}

function closeStudentDetail() {
  detailTarget.value = null
  studentDetail.value = null
  detailError.value = ''
}

function escapeCsvCell(value: string | null | undefined): string {
  const safe = String(value ?? '').replace(/"/g, '""')
  return `"${safe}"`
}

function activeFilterSummary(): string {
  const parts: string[] = []
  if (filters.query.trim()) parts.push(`recherche=${filters.query.trim()}`)
  if (filters.academicYear) parts.push(`année=${filters.academicYear}`)
  if (filters.programCode) parts.push(`programme=${filters.programCode}`)
  if (filters.promotionId) {
    const promo = promotionOptions.value.find((p) => p.id === filters.promotionId)
    parts.push(`promotion=${promo?.label ?? filters.promotionId}`)
  }
  if (filters.classCode) parts.push(`classe=${filters.classCode}`)
  if (filters.groupFilter) parts.push(`groupe=${filters.groupFilter === '__NONE__' ? 'Sans groupe' : filters.groupFilter}`)
  if (filters.status) parts.push(`statut=${filters.status}`)
  return parts.length ? parts.join(', ') : 'Aucun filtre (périmètre complet)'
}

function exportFilteredCsv() {
  error.value = ''
  notice.value = ''
  if (!filteredEnrollments.value.length) {
    error.value = 'Aucun résultat à exporter avec les filtres actifs.'
    return
  }

  const generatedAt = new Date().toISOString().slice(0, 16).replace('T', ' ')
  const metadataLines = [
    ['# Export scolarité ENI-ABT', 'Consultation départementale'].map(escapeCsvCell).join(';'),
    ['# Généré le', generatedAt].map(escapeCsvCell).join(';'),
    ['# Filtres actifs', activeFilterSummary()].map(escapeCsvCell).join(';'),
    ['# Effectif exporté', String(filteredEnrollments.value.length)].map(escapeCsvCell).join(';'),
  ]

  const headers = ['Matricule', 'Nom', 'Prénoms', 'Année académique', 'Promotion', 'Classe', 'Groupe', 'Programme', 'Statut', 'Date inscription', 'Référence']
  const rows = filteredEnrollments.value.map((item) => [
    item.matricule,
    item.nom,
    item.prenoms,
    item.academic_year,
    item.promotion_label,
    item.class_code,
    item.group_code ?? 'Sans groupe',
    `${item.program_code} v${item.program_version}`,
    item.status,
    item.enrolled_at,
    item.reference,
  ].map(escapeCsvCell).join(';'))

  const csvContent = `\uFEFF${metadataLines.join('\n')}\n${headers.map(escapeCsvCell).join(';')}\n${rows.join('\n')}`
  const blob = new Blob([csvContent], { type: 'text/csv;charset=utf-8;' })
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = `scolarite-inscriptions-${new Date().toISOString().slice(0, 10)}.csv`
  link.click()
  URL.revokeObjectURL(url)
  notice.value = `Export CSV généré (${rows.length} inscription(s)).`
}

async function createGroup() {
  error.value = ''
  notice.value = ''
  saving.value = true
  try {
    const group = await departmentApi.createGroup(props.departmentId, groupForm.classId, {
      code: groupForm.code,
      label: groupForm.label,
    })
    notice.value = `Groupe pédagogique ${group.code} créé.`
    groupForm.code = ''
    groupForm.label = ''
    showGroupForm.value = false
    await load()
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : 'Création du groupe impossible.'
  } finally {
    saving.value = false
  }
}

watch(() => props.departmentId, load)
watch(() => groupClasses.value, () => {
  if (!groupClasses.value.some((item) => item.id === groupForm.classId)) {
    groupForm.classId = groupClasses.value[0]?.id ?? ''
  }
})

function onKeydown(event: KeyboardEvent) {
  if (event.key === 'Escape' && detailTarget.value) {
    closeStudentDetail()
  }
}

onMounted(() => {
  load()
  document.addEventListener('keydown', onKeydown)
})
onUnmounted(() => {
  document.removeEventListener('keydown', onKeydown)
})
</script>

<template>
  <section class="enrollment-workspace">
    <div class="d-flex justify-content-between align-items-start flex-wrap gap-2 mb-3">
      <div>
        <h1 class="title-1 mb-0">Inscriptions</h1>
      </div>
      <div class="d-flex flex-wrap align-items-center gap-2">
        <button
          class="btn btn-outline-primary btn-sm"
          type="button"
          :disabled="!filteredEnrollments.length"
          title="Exporter les inscriptions au format CSV"
          @click="exportFilteredCsv"
        >
          <i class="fas fa-file-csv me-1" aria-hidden="true" />Exporter CSV
        </button>
        <button
          class="btn btn-primary btn-sm"
          type="button"
          @click="showGroupForm = !showGroupForm"
        >
          <i class="fas fa-users me-1" aria-hidden="true" />
          {{ showGroupForm ? 'Fermer' : 'Nouveau groupe' }}
        </button>
        <button class="btn btn-light btn-sm" type="button" :disabled="loading || saving" aria-label="Actualiser les inscriptions" title="Actualiser" @click="load">
          <i class="fas fa-sync-alt" aria-hidden="true" />
        </button>
      </div>
    </div>

    <p v-if="error" class="alert alert-danger py-2" role="alert">{{ error }}</p>
    <p v-if="notice" class="alert alert-success py-2" role="status">{{ notice }}</p>
    <p v-if="loading" class="small text-muted" role="status">Chargement des inscriptions…</p>

    <form v-if="showGroupForm" class="sky-panel mb-3" @submit.prevent="createGroup">
      <h3 class="h6 mb-2">Créer un groupe pédagogique</h3>
      <div class="row g-2 align-items-end">
        <div class="col-md-4">
          <label class="form-label small" for="group-class">Classe</label>
          <select id="group-class" v-model="groupForm.classId" class="form-select form-select-sm" required>
            <option value="" disabled>Choisir une classe</option>
            <option v-for="item in groupClasses" :key="item.id" :value="item.id">{{ item.code }} · {{ item.label }}</option>
          </select>
        </div>
        <div class="col-md-3">
          <label class="form-label small" for="group-code">Code</label>
          <input id="group-code" v-model="groupForm.code" class="form-control form-control-sm" maxlength="40" required />
        </div>
        <div class="col-md-3">
          <label class="form-label small" for="group-label">Libellé</label>
          <input id="group-label" v-model="groupForm.label" class="form-control form-control-sm" maxlength="120" required />
        </div>
        <div class="col-md-2">
          <button class="btn btn-primary btn-sm w-100" type="submit" :disabled="saving || !groupClasses.length">Créer</button>
        </div>
      </div>
    </form>

    <section class="sky-panel mb-3" aria-label="Filtres de scolarité">
      <div class="row g-2 align-items-end">
        <div class="col-lg-5 col-md-6">
          <label class="form-label small" for="scolarite-search">Recherche</label>
          <input
            id="scolarite-search"
            v-model="filters.query"
            class="form-control form-control-sm"
            placeholder="Matricule, nom, référence…"
          />
        </div>
        <div class="col-lg-2 col-md-3">
          <label class="form-label small" for="scolarite-year">Année</label>
          <select id="scolarite-year" v-model="filters.academicYear" class="form-select form-select-sm">
            <option value="">Toutes</option>
            <option v-for="year in academicYearOptions" :key="year" :value="year">{{ year }}</option>
          </select>
        </div>
        <div class="col-lg-3 col-md-3">
          <label class="form-label small" for="scolarite-program">Programme</label>
          <select id="scolarite-program" v-model="filters.programCode" class="form-select form-select-sm">
            <option value="">Tous</option>
            <option v-for="code in programOptions" :key="code" :value="code">{{ code }}</option>
          </select>
        </div>
        <div v-show="showAdvancedFilters" class="col-lg-2 col-md-3">
          <label class="form-label small" for="scolarite-promotion">Promotion</label>
          <select id="scolarite-promotion" v-model="filters.promotionId" class="form-select form-select-sm">
            <option value="">Toutes</option>
            <option v-for="promo in promotionOptions" :key="promo.id" :value="promo.id">{{ promo.label }}</option>
          </select>
        </div>
        <div v-show="showAdvancedFilters" class="col-lg-2 col-md-3">
          <label class="form-label small" for="scolarite-class">Classe</label>
          <select id="scolarite-class" v-model="filters.classCode" class="form-select form-select-sm">
            <option value="">Toutes</option>
            <option v-for="code in classOptions" :key="code" :value="code">{{ code }}</option>
          </select>
        </div>
        <div v-show="showAdvancedFilters" class="col-lg-2 col-md-3">
          <label class="form-label small" for="scolarite-group">Groupe</label>
          <select id="scolarite-group" v-model="filters.groupFilter" class="form-select form-select-sm">
            <option value="">Tous</option>
            <option value="__NONE__">Sans groupe</option>
            <option v-for="code in groupOptions" :key="code" :value="code">{{ code }}</option>
          </select>
        </div>
        <div class="col-lg-2 col-md-3">
          <label class="form-label small" for="scolarite-status">Statut</label>
          <select id="scolarite-status" v-model="filters.status" class="form-select form-select-sm">
            <option value="">Tous</option>
            <option v-for="st in statusOptions" :key="st" :value="st">{{ st }}</option>
          </select>
        </div>
      </div>
      <div class="d-flex justify-content-between align-items-center flex-wrap gap-2 mt-2">
        <button class="btn btn-link btn-sm p-0" type="button" :aria-expanded="showAdvancedFilters" @click="showAdvancedFilters = !showAdvancedFilters">
          <i class="fas" :class="showAdvancedFilters ? 'fa-chevron-up' : 'fa-sliders-h'" aria-hidden="true" />
          {{ showAdvancedFilters ? 'Masquer les filtres avancés' : 'Plus de filtres' }}
        </button>
      </div>
      <div class="d-flex justify-content-between align-items-center flex-wrap gap-2 mt-2 small text-muted">
        <span>
          {{ filteredEnrollments.length }} inscription(s) affichée(s) sur {{ enrollments.length }}
          <template v-if="withoutGroupCount > 0"> · {{ withoutGroupCount }} sans groupe</template>
        </span>
        <button
          v-if="hasActiveFilters"
          type="button"
          class="btn btn-link btn-sm p-0"
          @click="resetFilters"
        >
          Réinitialiser les filtres
        </button>
      </div>
    </section>

    <section class="sky-panel">
      <div class="table-responsive">
        <table class="sky-table table table-sm align-middle mb-0">
          <thead>
            <tr>
              <th :aria-sort="ariaSortFor('nom')">
                <button type="button" class="btn btn-link btn-sm p-0 fw-semibold text-decoration-none" @click="toggleSort('nom')">
                  Étudiant <span class="small text-muted" aria-hidden="true">{{ sortMarker('nom') }}</span>
                </button>
              </th>
              <th>Année / promotion</th>
              <th :aria-sort="ariaSortFor('classe')">
                <button type="button" class="btn btn-link btn-sm p-0 fw-semibold text-decoration-none" @click="toggleSort('classe')">
                  Classe / groupe <span class="small text-muted" aria-hidden="true">{{ sortMarker('classe') }}</span>
                </button>
              </th>
              <th>Programme</th>
              <th :aria-sort="ariaSortFor('statut')">
                <button type="button" class="btn btn-link btn-sm p-0 fw-semibold text-decoration-none" @click="toggleSort('statut')">
                  Statut <span class="small text-muted" aria-hidden="true">{{ sortMarker('statut') }}</span>
                </button>
              </th>
              <th :aria-sort="ariaSortFor('date')">
                <button type="button" class="btn btn-link btn-sm p-0 fw-semibold text-decoration-none" @click="toggleSort('date')">
                  Période <span class="small text-muted" aria-hidden="true">{{ sortMarker('date') }}</span>
                </button>
              </th>
              <th>Fiche</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="enrollment in paginatedEnrollments" :key="enrollment.enrollment_id">
              <td>
                <strong>{{ enrollment.nom }} {{ enrollment.prenoms }}</strong>
                <div class="small text-muted">{{ enrollment.matricule }}</div>
              </td>
              <td>
                {{ enrollment.academic_year }}
                <div class="small text-muted">{{ enrollment.promotion_label }}</div>
              </td>
              <td>
                {{ enrollment.class_code }}
                <div class="small text-muted">{{ enrollment.group_code ?? 'Sans groupe' }}</div>
              </td>
              <td>{{ enrollment.program_code }} v{{ enrollment.program_version }}</td>
              <td>
                <span class="status-badge" :class="{ 'status-active': enrollment.status === 'VALIDEE' }">
                  {{ enrollment.status }}
                </span>
              </td>
              <td>
                {{ formatDateFr(enrollment.placement_from) }}
                <div v-if="enrollment.placement_until" class="small text-muted">
                  Jusqu’au {{ formatDateFr(enrollment.placement_until) }}
                </div>
              </td>
              <td>
                <button class="btn btn-sm btn-outline-primary" type="button" @click="openStudentDetail(enrollment)">
                  Consulter
                </button>
              </td>
            </tr>
            <tr v-if="!filteredEnrollments.length">
              <td colspan="7" class="text-center text-muted py-4">
                {{ hasActiveFilters ? 'Aucune inscription ne correspond aux critères sélectionnés.' : 'Aucune inscription enregistrée dans ce département.' }}
              </td>
            </tr>
          </tbody>
        </table>
      </div>

      <div v-if="totalPages > 1" class="d-flex justify-content-between align-items-center mt-3 small">
        <span class="text-muted">Page {{ currentPage }} / {{ totalPages }}</span>
        <div class="d-flex gap-2">
          <button
            type="button"
            class="btn btn-outline-secondary btn-sm"
            :disabled="currentPage <= 1"
            @click="currentPage--"
          >
            Précédent
          </button>
          <button
            type="button"
            class="btn btn-outline-secondary btn-sm"
            :disabled="currentPage >= totalPages"
            @click="currentPage++"
          >
            Suivant
          </button>
        </div>
      </div>
    </section>

    <div v-if="detailTarget" class="dialog-backdrop" @click.self="closeStudentDetail">
      <section class="edit-dialog" role="dialog" aria-modal="true" aria-labelledby="enrollment-detail-title" style="max-width: 720px; width: 100%">
        <div class="d-flex justify-content-between align-items-start mb-3">
          <div>
            <p class="small text-muted mb-1">FICHE DE CONSULTATION ÉTUDIANT</p>
            <h2 id="enrollment-detail-title" class="h5 mb-0">{{ detailTarget.nom }} {{ detailTarget.prenoms }}</h2>
          </div>
          <button class="btn btn-sm btn-light" type="button" aria-label="Fermer" @click="closeStudentDetail">
            <i class="fas fa-times" aria-hidden="true" />
          </button>
        </div>

        <p v-if="loadingDetail" class="small text-muted" role="status">Chargement de la fiche…</p>
        <p v-else-if="detailError" class="alert alert-danger py-2 small" role="alert">{{ detailError }}</p>

        <dl class="row small mb-3">
          <dt class="col-4 text-muted">Matricule</dt><dd class="col-8">{{ detailTarget.matricule }}</dd>
          <dt class="col-4 text-muted">Année / Promotion</dt><dd class="col-8">{{ detailTarget.academic_year }} · {{ detailTarget.promotion_label }}</dd>
          <dt class="col-4 text-muted">Classe / Groupe</dt><dd class="col-8">{{ detailTarget.class_code }} · {{ detailTarget.group_code ?? 'Sans groupe' }}</dd>
          <dt class="col-4 text-muted">Programme</dt><dd class="col-8">{{ detailTarget.program_code }} v{{ detailTarget.program_version }}</dd>
          <dt class="col-4 text-muted">Statut inscription</dt><dd class="col-8">{{ detailTarget.status }}</dd>
        </dl>

        <template v-if="studentDetail">
          <h3 class="h6 mb-2">Historique des inscriptions dans le département ({{ studentDetail.enrollments.length }})</h3>
          <ul class="list-group list-group-flush small mb-3">
            <li v-for="hist in studentDetail.enrollments" :key="hist.enrollment_id" class="list-group-item px-0">
              <strong>{{ hist.academic_year }}</strong> — {{ hist.class_code }} ({{ hist.program_code }} v{{ hist.program_version }})
              · {{ hist.status }} · réf. {{ hist.reference }}
            </li>
          </ul>

          <h3 class="h6 mb-2">Inscriptions pédagogiques aux UE/EC ({{ studentDetail.courseEnrollments.length }})</h3>
          <div v-if="studentDetail.courseEnrollments.length" class="table-responsive" style="max-height: 220px">
            <table class="table table-sm small mb-0">
              <thead>
                <tr>
                  <th>Année</th>
                  <th>UE</th>
                  <th>EC</th>
                  <th>Origine</th>
                  <th>Statut</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="ec in studentDetail.courseEnrollments" :key="ec.id">
                  <td>{{ ec.academic_year }}</td>
                  <td>{{ ec.ue_code }}</td>
                  <td>{{ ec.ec_code }} · {{ ec.ec_label }}</td>
                  <td>{{ ec.origin }}</td>
                  <td>{{ ec.status }}</td>
                </tr>
              </tbody>
            </table>
          </div>
          <p v-else class="small text-muted mb-0">Aucune inscription pédagogique aux EC enregistrée.</p>
        </template>

        <div class="d-flex justify-content-end mt-3">
          <button class="btn btn-primary btn-sm" type="button" @click="closeStudentDetail">Fermer</button>
        </div>
      </section>
    </div>
  </section>
</template>
