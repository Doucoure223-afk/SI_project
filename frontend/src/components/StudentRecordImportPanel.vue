<script setup lang="ts">
import { nextTick, ref } from 'vue'
import {
  administrationApi,
  type StudentImportCommitResult,
  type StudentImportPreviewResult,
} from '../services/api'
import { watchFeedbackToast } from '../utils/feedback'

const emit = defineEmits<{
  imported: []
}>()

const selectedFile = ref<File | null>(null)
const fileInput = ref<HTMLInputElement | null>(null)
const createAccounts = ref(false)
const loading = ref(false)
const downloadingTemplate = ref(false)
const error = ref('')
const notice = ref('')
const previewResult = ref<StudentImportPreviewResult | null>(null)
const commitResult = ref<StudentImportCommitResult | null>(null)
const credentialsPanel = ref<HTMLElement | null>(null)
const credentialsDownloaded = ref(false)

watchFeedbackToast(error, 'error')
watchFeedbackToast(notice, 'success')

function onFileSelected(event: Event) {
  const input = event.target as HTMLInputElement
  selectedFile.value = input.files?.[0] ?? null
  previewResult.value = null
  commitResult.value = null
  error.value = ''
  notice.value = ''
}

function triggerDownload(blob: Blob, filename: string) {
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = filename
  document.body.appendChild(link)
  link.click()
  link.remove()
  URL.revokeObjectURL(url)
}

async function downloadTemplate(format: 'xlsx' | 'csv') {
  downloadingTemplate.value = true
  error.value = ''
  try {
    const blob = await administrationApi.downloadStudentImportTemplate(format)
    triggerDownload(blob, format === 'xlsx' ? 'modele_dossiers_etudiants.xlsx' : 'modele_dossiers_etudiants.csv')
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : 'Téléchargement du modèle impossible.'
  } finally {
    downloadingTemplate.value = false
  }
}

async function runPreview() {
  if (!selectedFile.value) {
    error.value = 'Sélectionnez d’abord un fichier Excel (.xlsx) ou CSV (.csv).'
    return
  }
  loading.value = true
  error.value = ''
  notice.value = ''
  commitResult.value = null
  try {
    previewResult.value = await administrationApi.previewStudentImport(selectedFile.value, createAccounts.value)
  } catch (reason) {
    previewResult.value = null
    error.value = reason instanceof Error ? reason.message : 'Analyse du fichier impossible.'
  } finally {
    loading.value = false
  }
}

async function confirmImport() {
  if (!selectedFile.value || !previewResult.value || previewResult.value.errorCount > 0 || previewResult.value.validCount === 0) {
    return
  }
  loading.value = true
  error.value = ''
  notice.value = ''
  try {
    const result = await administrationApi.commitStudentImport(selectedFile.value, createAccounts.value)
    commitResult.value = result
    credentialsDownloaded.value = false
    previewResult.value = null
    selectedFile.value = null
    if (fileInput.value) {
      fileInput.value.value = ''
    }
    notice.value = `${result.createdStudents} dossier(s) créé(s)${result.createdAccounts ? ` et ${result.createdAccounts} compte(s) activé(s)` : ''}.`
    emit('imported')
    if (result.credentials.length) {
      await nextTick()
      credentialsPanel.value?.scrollIntoView?.({ behavior: 'smooth', block: 'nearest' })
    }
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : 'Importation impossible.'
  } finally {
    loading.value = false
  }
}

function downloadCredentialsCsv() {
  if (!commitResult.value?.credentials.length) return
  const escapeCsv = (value: string) => `"${value.replace(/"/g, '""')}"`
  const lines = [
    ['matricule', 'nom', 'prenoms', 'login', 'email', 'mot_de_passe_initial'].join(';'),
    ...commitResult.value.credentials.map((cred) =>
      [cred.matricule, cred.nom, cred.prenoms, cred.login, cred.email, cred.initialPassword]
        .map(escapeCsv)
        .join(';'),
    ),
  ]
  const blob = new Blob([`\uFEFF${lines.join('\n')}`], { type: 'text/csv;charset=utf-8' })
  triggerDownload(blob, 'identifiants_etudiants_crees.csv')
  credentialsDownloaded.value = true
}

function statusBadgeClass(status: 'VALIDE' | 'EXISTANT' | 'ERREUR') {
  if (status === 'VALIDE') return 'bg-success-subtle text-success'
  if (status === 'EXISTANT') return 'bg-warning-subtle text-warning-emphasis'
  return 'bg-danger-subtle text-danger'
}

function statusLabel(status: 'VALIDE' | 'EXISTANT' | 'ERREUR') {
  if (status === 'VALIDE') return 'Valide'
  if (status === 'EXISTANT') return 'Déjà existant'
  return 'À corriger'
}
</script>

<template>
  <div class="border rounded p-3 bg-light-subtle mb-3">
    <div class="d-flex flex-wrap justify-content-between align-items-start gap-2 mb-3">
      <div>
        <h3 class="h6 mb-1">Import groupé de dossiers étudiants</h3>
        <p class="small text-muted mb-0">
          Téléchargez un modèle Excel (.xlsx) ou CSV, complétez-le puis analysez le fichier avant confirmation.
        </p>
      </div>
      <div class="d-flex flex-wrap gap-2">
        <button
          type="button"
          class="btn btn-outline-primary btn-sm"
          :disabled="downloadingTemplate"
          @click="downloadTemplate('xlsx')"
        >
          <i class="fas fa-file-excel me-1" aria-hidden="true" />Modèle Excel (.xlsx)
        </button>
        <button
          type="button"
          class="btn btn-outline-secondary btn-sm"
          :disabled="downloadingTemplate"
          @click="downloadTemplate('csv')"
        >
          <i class="fas fa-file-csv me-1" aria-hidden="true" />Modèle CSV
        </button>
      </div>
    </div>

    <div class="row g-2 align-items-end">
      <div class="col-md-5">
        <label class="form-label small" for="student-import-file">Fichier à importer (.xlsx ou .csv)</label>
        <input
          id="student-import-file"
          ref="fileInput"
          type="file"
          class="form-control form-control-sm"
          accept=".xlsx,.xls,.csv"
          @change="onFileSelected"
        />
      </div>
      <div class="col-md-4">
        <div class="form-check mb-1">
          <input
            id="student-import-create-accounts"
            v-model="createAccounts"
            type="checkbox"
            class="form-check-input"
            @change="previewResult = null"
          />
          <label class="form-check-label small" for="student-import-create-accounts">
            Créer aussi les comptes étudiants (mot de passe initial généré)
          </label>
        </div>
      </div>
      <div class="col-md-3 d-grid">
        <button
          type="button"
          class="btn btn-primary btn-sm"
          :disabled="!selectedFile || loading"
          @click="runPreview"
        >
          <i class="fas fa-search me-1" aria-hidden="true" />
          {{ loading ? 'Analyse…' : 'Analyser et prévisualiser' }}
        </button>
      </div>
    </div>

    <p v-if="error" class="alert alert-danger py-2 small mt-3 mb-0" role="alert">{{ error }}</p>
    <p v-if="notice" class="alert alert-success py-2 small mt-3 mb-0" role="status">{{ notice }}</p>

    <div v-if="previewResult" class="mt-3">
      <div class="d-flex flex-wrap justify-content-between align-items-center gap-2 mb-2">
        <div class="small">
          <strong>{{ previewResult.totalRows }}</strong> ligne(s) analysée(s) :
          <span class="text-success fw-semibold ms-1">{{ previewResult.validCount }} valide(s)</span> ·
          <span class="text-warning-emphasis fw-semibold ms-1">{{ previewResult.existingCount }} existant(s)</span> ·
          <span class="text-danger fw-semibold ms-1">{{ previewResult.errorCount }} à corriger</span>
        </div>
        <button
          type="button"
          class="btn btn-success btn-sm"
          :disabled="loading || previewResult.errorCount > 0 || previewResult.validCount === 0"
          @click="confirmImport"
        >
          <i class="fas fa-check me-1" aria-hidden="true" />Confirmer l’importation ({{ previewResult.validCount }})
        </button>
      </div>

      <p v-if="previewResult.errorCount > 0" class="alert alert-warning py-2 small mb-2" role="alert">
        Corrigez toutes les lignes en erreur dans votre fichier avant de confirmer l’importation.
      </p>

      <div class="table-responsive">
        <table class="sky-table table table-sm align-middle mb-0">
          <thead>
            <tr>
              <th>Ligne</th>
              <th>Matricule</th>
              <th>Nom &amp; Prénoms</th>
              <th>Courriel</th>
              <th v-if="createAccounts">Identifiant prévu</th>
              <th>État</th>
              <th>Détails / erreurs</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="row in previewResult.rows" :key="row.lineNumber">
              <td>{{ row.lineNumber }}</td>
              <td>{{ row.matricule }}</td>
              <td>{{ row.nom }} {{ row.prenoms }}</td>
              <td>{{ row.email || '—' }}</td>
              <td v-if="createAccounts">{{ row.suggestedLogin || row.existingAccountLogin || '—' }}</td>
              <td>
                <span class="badge" :class="statusBadgeClass(row.status)">{{ statusLabel(row.status) }}</span>
              </td>
              <td class="small">
                <ul v-if="row.errors.length" class="mb-0 ps-3 text-danger">
                  <li v-for="(err, idx) in row.errors" :key="idx">{{ err }}</li>
                </ul>
                <span v-else-if="row.status === 'EXISTANT'" class="text-muted">
                  Matricule déjà présent{{ row.existingAccountLogin ? ` (compte : ${row.existingAccountLogin})` : '' }} — ignoré.
                </span>
                <span v-else class="text-success">Prêt pour création.</span>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
    </div>

    <div
      v-if="commitResult?.credentials.length"
      ref="credentialsPanel"
      class="mt-3 border border-2 rounded p-3 bg-white"
      :class="credentialsDownloaded ? 'border-success' : 'border-warning'"
    >
      <div
        class="alert py-2 small mb-3"
        :class="credentialsDownloaded ? 'alert-success' : 'alert-warning'"
        role="alert"
      >
        <strong v-if="!credentialsDownloaded">Action importante :</strong>
        {{ credentialsDownloaded
          ? 'Fiche téléchargée. Vous pouvez encore consulter le tableau ci-dessous avant de quitter la page.'
          : 'Téléchargez maintenant la fiche des identifiants et mots de passe initiaux : ils ne seront plus réaffichés après fermeture de cette page.' }}
      </div>
      <div class="d-flex flex-wrap justify-content-between align-items-center gap-2 mb-2">
        <div>
          <h4 class="h6 mb-0">Identifiants et mots de passe initiaux générés ({{ commitResult.credentials.length }})</h4>
          <p class="small text-muted mb-0">
            Remettez ces accès aux étudiants concernés (changement de mot de passe recommandé à la première connexion).
          </p>
        </div>
        <button
          type="button"
          class="btn btn-sm"
          :class="credentialsDownloaded ? 'btn-outline-success' : 'btn-primary'"
          @click="downloadCredentialsCsv"
        >
          <i class="fas fa-download me-1" aria-hidden="true" />Télécharger la fiche (CSV)
        </button>
      </div>
      <div class="table-responsive">
        <table class="sky-table table table-sm align-middle mb-0">
          <thead>
            <tr>
              <th>Matricule</th>
              <th>Étudiant</th>
              <th>Identifiant</th>
              <th>Courriel</th>
              <th>Mot de passe initial</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="cred in commitResult.credentials" :key="cred.matricule">
              <td>{{ cred.matricule }}</td>
              <td>{{ cred.nom }} {{ cred.prenoms }}</td>
              <td><code>{{ cred.login }}</code></td>
              <td>{{ cred.email }}</td>
              <td><code>{{ cred.initialPassword }}</code></td>
            </tr>
          </tbody>
        </table>
      </div>
    </div>
  </div>
</template>
