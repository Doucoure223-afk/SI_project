<script setup lang="ts">
import { onMounted, ref, watch } from 'vue'
import StatusBadge from './ui/StatusBadge.vue'
import { askConfirmation } from '../utils/feedback'
import {
  iamAdminApi,
  type AuditLogItem,
  type IamRoleCatalogItem,
  type IamUserDetail,
  type IamUserSummary,
} from '../services/api'

const props = defineProps<{
  departments: { id: string; code: string; label: string }[]
  mode: 'accounts' | 'audit'
  refreshKey?: number
}>()

const emit = defineEmits<{
  changed: []
}>()

const users = ref<IamUserSummary[]>([])
const usersTotal = ref(0)
const usersPage = ref(0)
const filters = ref({ q: '', role: '', departmentId: '', status: '' })
const rolesCatalog = ref<IamRoleCatalogItem[]>([])
const selectedDetail = ref<IamUserDetail | null>(null)
const loadingUsers = ref(false)
const loadingDetail = ref(false)
const feedback = ref('')
const error = ref('')

const createForm = ref({ login: '', email: '', initialPassword: '', roleCode: 'ENSEIGNANT' })
const editForm = ref({ email: '', statut: 'ACTIF' })
const roleForm = ref({ roleCode: 'ENSEIGNANT', validFrom: '', validUntil: '' })
const respForm = ref({ departmentId: '', validFrom: '', validUntil: '', appointmentReference: '' })

const resetConfirmationOpen = ref(false)
const resetResult = ref<{
  login: string
  resetToken: string
  expiresAt: string
  notice: string
} | null>(null)

const auditItems = ref<AuditLogItem[]>([])
const auditTotal = ref(0)
const auditPage = ref(0)
const auditFilters = ref({ q: '', action: '', objetType: '' })
const loadingAudit = ref(false)

const PERMISSION_LABELS: Record<string, string> = {
  IAM_USERS_READ: 'Consulter les comptes utilisateurs et leur détail',
  IAM_USERS_WRITE: 'Créer et modifier les comptes et statuts utilisateurs',
  IAM_ROLES_MANAGE: 'Attribuer ou retirer des rôles et mandats départementaux',
  IAM_PASSWORD_RESET: 'Déclencher une réinitialisation sécurisée de mot de passe',
  IAM_AUDIT_READ: 'Consulter le journal d’audit système',
  ADMIN_REFERENTIEL_WRITE: 'Administrer les référentiels techniques et annonces',
  DEPT_PILOTAGE_READ: 'Consulter les effectifs et la progression départementale',
  DEPT_PROGRAMMES_WRITE: 'Gérer les maquettes, affectations et inscriptions du département',
  DEPT_GRADES_VERIFY: 'Vérifier, valider les notes et préparer les délibérations',
  DEPT_RESULTS_PUBLISH: 'Publier officiellement les résultats délibérés du département',
  TEACHER_COURSES_READ: 'Consulter ses enseignements et listes d’inscrits',
  TEACHER_GRADES_SUBMIT: 'Saisir, importer en brouillon et soumettre ses notes',
  STUDENT_SCOLARITE_READ: 'Consulter son dossier, ses inscriptions et résultats publiés',
  STUDENT_REQUESTS_WRITE: 'Déposer des demandes et réclamations étudiantes',
}

function permissionLabel(perm: { code: string; libelle?: string | null }): string {
  return perm.libelle?.trim() || PERMISSION_LABELS[perm.code] || perm.code
}

async function loadUsers() {
  loadingUsers.value = true
  error.value = ''
  try {
    const res = await iamAdminApi.listUsers({ ...filters.value, page: usersPage.value, size: 10 })
    users.value = Array.isArray(res?.items) ? res.items : []
    usersTotal.value = res?.total ?? 0
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : 'Chargement des comptes impossible.'
  } finally {
    loadingUsers.value = false
  }
}

async function loadRolesCatalog() {
  try {
    const roles = await iamAdminApi.rolesCatalog()
    rolesCatalog.value = Array.isArray(roles) ? roles : []
  } catch {
    rolesCatalog.value = []
  }
}

async function openUserDetail(userId: string) {
  loadingDetail.value = true
  resetConfirmationOpen.value = false
  resetResult.value = null
  error.value = ''
  try {
    const detail = await iamAdminApi.userDetail(userId)
    selectedDetail.value = detail
    editForm.value = { email: detail.user.email, statut: detail.user.statut }
    respForm.value.departmentId = props.departments[0]?.id ?? ''
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : 'Chargement du détail impossible.'
  } finally {
    loadingDetail.value = false
  }
}

async function createAccount() {
  error.value = ''
  feedback.value = ''
  try {
    const created = await iamAdminApi.createUser(createForm.value)
    feedback.value = `Compte ${created.login} créé avec le rôle ${created.role}.`
    createForm.value = { login: '', email: '', initialPassword: '', roleCode: 'ENSEIGNANT' }
    await loadUsers()
    emit('changed')
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : 'Création impossible.'
  }
}

async function saveAccountStatus() {
  if (!selectedDetail.value) return
  if (
    editForm.value.statut !== 'ACTIF' &&
    editForm.value.statut !== selectedDetail.value.user.statut &&
    !(await askConfirmation({
      title: 'Modifier le statut du compte',
      message: `Confirmer le passage du compte ${selectedDetail.value.user.login} au statut ${editForm.value.statut} ?`,
      confirmLabel: 'Confirmer',
      tone: 'warning',
    }))
  ) {
    return
  }
  error.value = ''
  feedback.value = ''
  try {
    await iamAdminApi.updateUser(selectedDetail.value.user.id, editForm.value)
    feedback.value = `Compte ${selectedDetail.value.user.login} mis à jour (${editForm.value.statut}).`
    await Promise.all([openUserDetail(selectedDetail.value.user.id), loadUsers()])
    emit('changed')
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : 'Mise à jour impossible.'
  }
}

async function assignRole() {
  if (!selectedDetail.value) return
  error.value = ''
  feedback.value = ''
  try {
    await iamAdminApi.grantRole(selectedDetail.value.user.id, {
      roleCode: roleForm.value.roleCode,
      validFrom: roleForm.value.validFrom || undefined,
      validUntil: roleForm.value.validUntil || null,
    })
    feedback.value = `Rôle ${roleForm.value.roleCode} attribué.`
    await Promise.all([openUserDetail(selectedDetail.value.user.id), loadUsers()])
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : 'Attribution impossible.'
  }
}

async function removeRole(userRoleId: string, roleCode: string) {
  if (!selectedDetail.value) return
  if (!(await askConfirmation({
    title: 'Retirer un rôle',
    message: `Retirer le rôle ${roleCode} à ${selectedDetail.value.user.login} ?`,
    confirmLabel: 'Retirer',
    tone: 'danger',
  }))) return
  error.value = ''
  feedback.value = ''
  try {
    await iamAdminApi.revokeRole(selectedDetail.value.user.id, userRoleId)
    feedback.value = `Rôle ${roleCode} retiré.`
    await Promise.all([openUserDetail(selectedDetail.value.user.id), loadUsers()])
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : 'Retrait impossible.'
  }
}

async function assignResponsibility() {
  if (!selectedDetail.value) return
  error.value = ''
  feedback.value = ''
  try {
    await iamAdminApi.grantResponsibility(selectedDetail.value.user.id, {
      departmentId: respForm.value.departmentId,
      validFrom: respForm.value.validFrom || undefined,
      validUntil: respForm.value.validUntil || null,
      appointmentReference: respForm.value.appointmentReference,
    })
    feedback.value = 'Mandat départemental enregistré.'
    respForm.value.appointmentReference = ''
    await Promise.all([openUserDetail(selectedDetail.value.user.id), loadUsers()])
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : 'Nomination impossible.'
  }
}

async function closeResp(respId: string) {
  if (!selectedDetail.value) return
  if (!(await askConfirmation({
    title: 'Clôturer le mandat',
    message: 'Clôturer ce mandat départemental ?',
    confirmLabel: 'Clôturer',
    tone: 'danger',
  }))) return
  error.value = ''
  try {
    await iamAdminApi.closeResponsibility(selectedDetail.value.user.id, respId)
    feedback.value = 'Mandat départemental clôturé.'
    await Promise.all([openUserDetail(selectedDetail.value.user.id), loadUsers()])
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : 'Clôture impossible.'
  }
}

async function triggerPasswordReset() {
  if (!selectedDetail.value) return
  error.value = ''
  feedback.value = ''
  try {
    const res = await iamAdminApi.initiatePasswordReset(selectedDetail.value.user.id)
    resetResult.value = res
    resetConfirmationOpen.value = false
    feedback.value = `Procédure de réinitialisation initiée pour ${res.login}.`
    await openUserDetail(selectedDetail.value.user.id)
    resetResult.value = res
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : 'Réinitialisation impossible.'
  }
}

async function loadAuditLogs() {
  loadingAudit.value = true
  error.value = ''
  try {
    const res = await iamAdminApi.auditLogs({ ...auditFilters.value, page: auditPage.value, size: 20 })
    auditItems.value = Array.isArray(res?.items) ? res.items : []
    auditTotal.value = res?.total ?? 0
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : 'Chargement du journal d’audit impossible.'
  } finally {
    loadingAudit.value = false
  }
}

onMounted(async () => {
  await Promise.all([loadUsers(), loadRolesCatalog(), loadAuditLogs()])
})

watch(
  () => props.refreshKey,
  async () => {
    await Promise.all([loadUsers(), loadAuditLogs()])
  },
)
</script>

<template>
  <div>
    <p v-if="error" class="alert alert-danger py-2" role="alert">{{ error }}</p>
    <p v-if="feedback" class="alert alert-success py-2" role="status">{{ feedback }}</p>

    <template v-if="mode === 'accounts'">
      <div class="sky-panel mb-3">
        <div class="d-flex flex-wrap justify-content-between align-items-center gap-2 mb-3">
          <div>
            <h2 class="h5 mb-0">Comptes et rôles (base PostgreSQL)</h2>
            <p class="small text-muted mb-0">Liste réelle des comptes, rôles actifs, mandats départementaux et cycle de vie.</p>
          </div>
          <button class="btn btn-sm btn-outline-secondary" type="button" @click="loadUsers">Actualiser</button>
        </div>

        <div class="row g-2 mb-3">
          <div class="col-md-4">
            <input
              v-model="filters.q"
              type="search"
              class="form-control form-control-sm"
              placeholder="Rechercher par nom, login ou courriel…"
              @input="usersPage = 0; loadUsers()"
            />
          </div>
          <div class="col-md-3">
            <select v-model="filters.role" class="form-select form-select-sm" @change="usersPage = 0; loadUsers()">
              <option value="">Tous les rôles</option>
              <option v-for="r in rolesCatalog" :key="r.code" :value="r.code">{{ r.code }} — {{ r.libelle }}</option>
            </select>
          </div>
          <div class="col-md-3">
            <select v-model="filters.departmentId" class="form-select form-select-sm" @change="usersPage = 0; loadUsers()">
              <option value="">Tous les départements</option>
              <option v-for="d in departments" :key="d.id" :value="d.id">{{ d.code }} — {{ d.label }}</option>
            </select>
          </div>
          <div class="col-md-2">
            <select v-model="filters.status" class="form-select form-select-sm" @change="usersPage = 0; loadUsers()">
              <option value="">Tous statuts</option>
              <option value="ACTIF">ACTIF</option>
              <option value="SUSPENDU">SUSPENDU</option>
              <option value="VERROUILLE">VERROUILLE</option>
              <option value="DESACTIVE">DESACTIVE</option>
              <option value="EN_ATTENTE">EN_ATTENTE</option>
            </select>
          </div>
        </div>

        <div class="table-responsive-eni">
          <table class="sky-table table table-sm align-middle mb-2">
            <thead>
              <tr>
                <th>Identité</th>
                <th>Identifiant</th>
                <th>Courriel</th>
                <th>Rôle(s)</th>
                <th>Périmètre</th>
                <th>Statut</th>
                <th>Dernière connexion</th>
                <th>Action</th>
              </tr>
            </thead>
            <tbody>
              <tr v-if="loadingUsers"><td colspan="8" class="text-center text-muted">Chargement des comptes…</td></tr>
              <tr v-else-if="!users.length"><td colspan="8" class="text-center text-muted">Aucun compte trouvé.</td></tr>
              <tr v-for="u in users" :key="u.id">
                <td>{{ u.nom ? `${u.nom} ${u.prenoms ?? ''}` : 'Compte système' }}<div v-if="u.matricule" class="small text-muted">{{ u.matricule }}</div></td>
                <td class="eni-ref-code">{{ u.login }}</td>
                <td>{{ u.email }}</td>
                <td><span class="eni-badge eni-badge-info">{{ u.roles ?? 'Aucun rôle' }}</span></td>
                <td>{{ u.departments ?? '—' }}</td>
                <td><StatusBadge :status="u.statut" /></td>
                <td class="small text-nowrap">{{ u.derniere_connexion ? new Date(u.derniere_connexion).toLocaleString('fr-FR') : 'Jamais' }}</td>
                <td>
                  <button class="btn btn-sm btn-outline-primary" type="button" @click="openUserDetail(u.id)">Gérer</button>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
        <div class="d-flex justify-content-between align-items-center small text-muted">
          <span>{{ usersTotal }} compte(s) en base</span>
          <div class="d-flex gap-1">
            <button class="btn btn-sm btn-outline-secondary" type="button" :disabled="usersPage === 0" @click="usersPage--; loadUsers()">Précédent</button>
            <button class="btn btn-sm btn-outline-secondary" type="button" :disabled="(usersPage + 1) * 10 >= usersTotal" @click="usersPage++; loadUsers()">Suivant</button>
          </div>
        </div>
      </div>

      <div v-if="selectedDetail" class="sky-panel mb-3 border-primary">
        <div class="d-flex justify-content-between align-items-center mb-3">
          <div>
            <h3 class="h5 mb-0">Détail du compte : {{ selectedDetail.user.login }}</h3>
            <p class="small text-muted mb-0">{{ selectedDetail.user.profil_type }} · {{ selectedDetail.user.nom ?? '' }} {{ selectedDetail.user.prenoms ?? '' }}</p>
          </div>
          <button class="btn btn-sm btn-outline-secondary" type="button" @click="selectedDetail = null">Fermer</button>
        </div>

        <div class="row g-3">
          <div class="col-md-6">
            <form class="p-3 border rounded h-100" @submit.prevent="saveAccountStatus">
              <h4 class="h6">Informations &amp; Cycle de vie</h4>
              <div class="mb-2">
                <label class="form-label small">Courriel</label>
                <input v-model="editForm.email" class="form-control form-control-sm" type="email" required />
              </div>
              <div class="mb-2">
                <label class="form-label small">Statut du compte</label>
                <select v-model="editForm.statut" class="form-select form-select-sm">
                  <option value="ACTIF">ACTIF</option>
                  <option value="EN_ATTENTE">EN_ATTENTE</option>
                  <option value="SUSPENDU">SUSPENDU</option>
                  <option value="VERROUILLE">VERROUILLE</option>
                  <option value="DESACTIVE">DESACTIVE</option>
                </select>
              </div>
              <button class="btn btn-sm btn-primary" type="submit">Enregistrer les modifications</button>
            </form>
          </div>

          <div class="col-md-6">
            <div class="p-3 border rounded h-100">
              <h4 class="h6">Réinitialisation sécurisée du mot de passe</h4>
              <p class="small text-muted">
                Le mot de passe actuel n’est jamais consultable. Cette action génère un jeton temporaire à usage unique (15 min),
                invalide les jetons précédents et enregistre l’opération dans le journal d’audit.
              </p>
              <button
                v-if="!resetConfirmationOpen"
                class="btn btn-sm btn-outline-danger"
                type="button"
                @click="resetConfirmationOpen = true"
              >
                Réinitialiser le mot de passe
              </button>
              <div v-else class="alert alert-warning py-2 small">
                <p class="mb-2"><strong>Confirmer la réinitialisation pour {{ selectedDetail.user.login }} ?</strong></p>
                <button class="btn btn-sm btn-danger me-2" type="button" @click="triggerPasswordReset">Confirmer la génération du jeton</button>
                <button class="btn btn-sm btn-outline-secondary" type="button" @click="resetConfirmationOpen = false">Annuler</button>
              </div>
              <div v-if="resetResult" class="alert alert-info py-2 small mt-2 mb-0">
                <div><strong>Jeton temporaire (usage unique) :</strong> <code>{{ resetResult.resetToken }}</code></div>
                <div><strong>Expiration :</strong> {{ new Date(resetResult.expiresAt).toLocaleString('fr-FR') }}</div>
                <div class="mt-1">{{ resetResult.notice }}</div>
              </div>
            </div>
          </div>

          <div class="col-md-6">
            <div class="p-3 border rounded h-100">
              <h4 class="h6">Rôles attribués &amp; Permissions effectives</h4>
              <ul class="list-unstyled small mb-2">
                <li v-for="r in selectedDetail.roles" :key="r.id" class="d-flex justify-content-between align-items-center py-1 border-bottom">
                  <span><strong>{{ r.code }}</strong> ({{ r.date_debut }}{{ r.date_fin ? ` → ${r.date_fin}` : '' }})</span>
                  <button class="btn btn-sm btn-outline-danger py-0" type="button" @click="removeRole(r.id, r.code)">Retirer</button>
                </li>
              </ul>
              <form class="row g-1 align-items-end mb-2" @submit.prevent="assignRole">
                <div class="col-7">
                  <select v-model="roleForm.roleCode" class="form-select form-select-sm">
                    <option v-for="r in rolesCatalog" :key="r.code" :value="r.code">{{ r.code }}</option>
                  </select>
                </div>
                <div class="col-5">
                  <button class="btn btn-sm btn-outline-primary w-100" type="submit">Attribuer rôle</button>
                </div>
              </form>
              <div class="small text-muted">
                <strong>Permissions :</strong>
                <span v-if="!selectedDetail.permissions.length">Aucune</span>
                <div v-else class="d-flex flex-wrap gap-1 mt-1">
                  <span
                    v-for="p in selectedDetail.permissions"
                    :key="p.code"
                    class="badge text-bg-light border text-dark fw-normal text-wrap text-start"
                    :title="p.code"
                  >
                    {{ permissionLabel(p) }}
                  </span>
                </div>
              </div>
            </div>
          </div>

          <div class="col-md-6">
            <div class="p-3 border rounded h-100">
              <h4 class="h6">Mandats départementaux</h4>
              <ul class="list-unstyled small mb-2">
                <li v-for="resp in selectedDetail.responsibilities" :key="resp.id" class="d-flex justify-content-between align-items-center py-1 border-bottom">
                  <span>
                    <strong>{{ resp.department_code }}</strong> · {{ resp.statut }}
                    <span class="text-muted">({{ resp.reference_nomination ?? '—' }})</span>
                  </span>
                  <button v-if="resp.statut === 'ACTIVE'" class="btn btn-sm btn-outline-warning py-0" type="button" @click="closeResp(resp.id)">Clôturer</button>
                </li>
                <li v-if="!selectedDetail.responsibilities.length" class="text-muted">Aucun mandat départemental.</li>
              </ul>
              <form class="row g-1 align-items-end" @submit.prevent="assignResponsibility">
                <div class="col-5">
                  <select v-model="respForm.departmentId" class="form-select form-select-sm" required>
                    <option v-for="d in departments" :key="d.id" :value="d.id">{{ d.code }}</option>
                  </select>
                </div>
                <div class="col-4">
                  <input v-model="respForm.appointmentReference" class="form-control form-control-sm" placeholder="Réf. nomination" required />
                </div>
                <div class="col-3">
                  <button class="btn btn-sm btn-outline-primary w-100" type="submit">Nommer</button>
                </div>
              </form>
            </div>
          </div>
        </div>
      </div>

      <div class="row g-3 mb-3">
        <div class="col-lg-6">
          <form class="sky-panel" @submit.prevent="createAccount">
            <h3 class="h6">Créer un compte système / personnel</h3>
            <p class="small text-muted">Mot de passe robuste exigé (12+ caractères, majuscule, minuscule, chiffre/symbole).</p>
            <div class="row g-2">
              <div class="col-md-6">
                <label class="form-label small">Identifiant</label>
                <input v-model="createForm.login" class="form-control form-control-sm" minlength="3" required />
              </div>
              <div class="col-md-6">
                <label class="form-label small">Courriel</label>
                <input v-model="createForm.email" class="form-control form-control-sm" type="email" required />
              </div>
              <div class="col-md-6">
                <label class="form-label small">Rôle initial</label>
                <select v-model="createForm.roleCode" class="form-select form-select-sm">
                  <option v-for="r in rolesCatalog" :key="r.code" :value="r.code">{{ r.code }}</option>
                </select>
              </div>
              <div class="col-md-6">
                <label class="form-label small">Mot de passe initial</label>
                <input v-model="createForm.initialPassword" class="form-control form-control-sm" type="password" minlength="12" required />
              </div>
              <div class="col-12">
                <button class="btn btn-sm btn-primary" type="submit">Créer le compte</button>
              </div>
            </div>
          </form>
        </div>

        <div class="col-lg-6">
          <div class="sky-panel">
            <h3 class="h6">Catalogue des rôles et permissions (V4.1)</h3>
            <div class="table-responsive-eni">
              <table class="sky-table table table-sm mb-0">
                <thead><tr><th>Rôle</th><th>Permissions associées</th></tr></thead>
                <tbody>
                  <tr v-for="r in rolesCatalog" :key="r.code">
                    <td>
                      <strong>{{ r.libelle }}</strong>
                      <div class="small text-muted">{{ r.code }}</div>
                    </td>
                    <td class="small">
                      <div v-if="r.permissions.length" class="d-flex flex-wrap gap-1">
                        <span
                          v-for="p in r.permissions"
                          :key="p.code"
                          class="badge text-bg-light border text-dark fw-normal text-wrap text-start"
                          :title="p.code"
                        >
                          {{ permissionLabel(p) }}
                        </span>
                      </div>
                      <span v-else>—</span>
                    </td>
                  </tr>
                </tbody>
              </table>
            </div>
          </div>
        </div>
      </div>
    </template>

    <template v-else-if="mode === 'audit'">
      <div class="sky-panel">
        <div class="d-flex flex-wrap justify-content-between align-items-center gap-2 mb-3">
          <div>
            <h2 class="h5 mb-0">Journal d’audit système (protégé en écriture)</h2>
            <p class="small text-muted mb-0">Traçabilité immuable des opérations sensibles.</p>
          </div>
          <button class="btn btn-sm btn-outline-secondary" type="button" @click="loadAuditLogs">Actualiser</button>
        </div>
        <div class="row g-2 mb-3">
          <div class="col-md-5">
            <input v-model="auditFilters.q" type="search" class="form-control form-control-sm" placeholder="Rechercher acteur, action ou motif…" @input="auditPage = 0; loadAuditLogs()" />
          </div>
          <div class="col-md-4">
            <input v-model="auditFilters.action" class="form-control form-control-sm" placeholder="Filtrer par code action (ex: PASSWORD_RESET_INITIATED)" @change="auditPage = 0; loadAuditLogs()" />
          </div>
          <div class="col-md-3">
            <input v-model="auditFilters.objetType" class="form-control form-control-sm" placeholder="Objet (ex: utilisateur)" @change="auditPage = 0; loadAuditLogs()" />
          </div>
        </div>
        <div class="table-responsive-eni">
          <table class="sky-table table table-sm align-middle mb-2">
            <thead><tr><th>Date</th><th>Acteur</th><th>Action</th><th>Objet</th><th>Motif</th></tr></thead>
            <tbody>
              <tr v-if="loadingAudit"><td colspan="5" class="text-center text-muted">Chargement…</td></tr>
              <tr v-else-if="!auditItems.length"><td colspan="5" class="text-center text-muted">Aucune trace trouvée.</td></tr>
              <tr v-for="log in auditItems" :key="log.id">
                <td class="small text-nowrap">{{ new Date(log.date_action).toLocaleString('fr-FR') }}</td>
                <td class="eni-ref-code">{{ log.actor_login ?? 'système' }}</td>
                <td><span class="eni-badge eni-badge-info">{{ log.action }}</span></td>
                <td class="small">{{ log.objet_type }}</td>
                <td class="small">{{ log.motif ?? '—' }}</td>
              </tr>
            </tbody>
          </table>
        </div>
        <div class="d-flex justify-content-between align-items-center small text-muted">
          <span>{{ auditTotal }} événement(s)</span>
          <div class="d-flex gap-1">
            <button class="btn btn-sm btn-outline-secondary" type="button" :disabled="auditPage === 0" @click="auditPage--; loadAuditLogs()">Précédent</button>
            <button class="btn btn-sm btn-outline-secondary" type="button" :disabled="(auditPage + 1) * 20 >= auditTotal" @click="auditPage++; loadAuditLogs()">Suivant</button>
          </div>
        </div>
      </div>
    </template>
  </div>
</template>
