<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import {
  notificationsApi,
  type ArchivePeriod,
  type PortalNotificationItem,
  type PortalNotificationsResponse,
} from '../services/api'
import { askConfirmation, watchFeedbackToast } from '../utils/feedback'
import StatusBadge from './ui/StatusBadge.vue'

const props = withDefaults(defineProps<{ hideRefresh?: boolean }>(), { hideRefresh: false })
const loading = ref(false)
const saving = ref(false)
const error = ref('')
const notice = ref('')
watchFeedbackToast(error, 'error')
watchFeedbackToast(notice, 'success')

const data = ref<PortalNotificationsResponse>({
  items: [],
  unreadCount: 0,
  activeCount: 0,
  archivedCount: 0,
  types: [],
})

const filters = reactive<{
  vue: 'ACTIVES' | 'ARCHIVES'
  statut: 'TOUS' | 'NON_LUE' | 'LUE'
  type: string
  periode: ArchivePeriod
  dateDebut: string
  dateFin: string
  q: string
}>({
  vue: 'ACTIVES',
  statut: 'TOUS',
  type: 'TOUS',
  periode: 'TOUTES',
  dateDebut: '',
  dateFin: '',
  q: '',
})

const detailTarget = ref<PortalNotificationItem | null>(null)

function formatDateTime(value?: string | null): string {
  if (!value) return '—'
  const d = new Date(value)
  return Number.isNaN(d.getTime()) ? value : d.toLocaleString('fr-FR')
}

async function loadNotifications() {
  if (typeof notificationsApi?.list !== 'function') return
  loading.value = true
  error.value = ''
  try {
    data.value = await notificationsApi.list({
      vue: filters.vue,
      statut: filters.statut,
      type: filters.type,
      periode: filters.periode,
      dateDebut: filters.periode === 'PERSONNALISEE' ? filters.dateDebut : undefined,
      dateFin: filters.periode === 'PERSONNALISEE' ? filters.dateFin : undefined,
      q: filters.q,
    })
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : 'Chargement des notifications impossible.'
  } finally {
    loading.value = false
  }
}

async function openDetail(item: PortalNotificationItem) {
  detailTarget.value = item
  if (item.statut === 'NON_LUE') {
    await markAsRead(item, true)
  }
}

async function markAsRead(item: PortalNotificationItem, silent = false) {
  saving.value = true
  try {
    await notificationsApi.markRead(item.id)
    if (!silent) notice.value = 'Notification marquée comme lue.'
    await loadNotifications()
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : 'Action impossible.'
  } finally {
    saving.value = false
  }
}

async function markAllRead() {
  saving.value = true
  try {
    await notificationsApi.markAllRead()
    notice.value = 'Toutes les notifications actives ont été marquées comme lues.'
    await loadNotifications()
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : 'Action impossible.'
  } finally {
    saving.value = false
  }
}

async function archiveNotification(item: PortalNotificationItem) {
  saving.value = true
  try {
    await notificationsApi.archive(item.id)
    notice.value = 'Notification déplacée dans vos archives.'
    if (detailTarget.value?.id === item.id) detailTarget.value = null
    await loadNotifications()
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : 'Archivage impossible.'
  } finally {
    saving.value = false
  }
}

async function hideNotification(item: PortalNotificationItem) {
  const confirmed = await askConfirmation({
    title: 'Effacer de votre boîte active',
    message: `« ${item.titre} » ne s’affichera plus dans vos notifications actives, mais restera conservée dans vos Archives pour traçabilité.`,
    confirmLabel: 'Effacer de ma vue',
    cancelLabel: 'Annuler',
    tone: 'warning',
  })
  if (!confirmed) return
  saving.value = true
  try {
    await notificationsApi.hide(item.id)
    notice.value = 'Notification effacée de votre vue active et conservée aux archives.'
    if (detailTarget.value?.id === item.id) detailTarget.value = null
    await loadNotifications()
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : 'Action impossible.'
  } finally {
    saving.value = false
  }
}

async function restoreNotification(item: PortalNotificationItem) {
  saving.value = true
  try {
    await notificationsApi.restore(item.id)
    notice.value = 'Notification restaurée dans votre boîte active.'
    if (detailTarget.value?.id === item.id) detailTarget.value = null
    await loadNotifications()
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : 'Restauration impossible.'
  } finally {
    saving.value = false
  }
}

onMounted(() => {
  void loadNotifications()
})
</script>

<template>
  <section class="notification-center">
    <div class="d-flex flex-wrap justify-content-between align-items-center gap-2 mb-3">
      <div class="d-flex flex-wrap gap-2" role="group" aria-label="Vue des notifications">
        <button
          type="button"
          class="btn btn-sm"
          :class="filters.vue === 'ACTIVES' ? 'btn-primary' : 'btn-outline-secondary'"
          :aria-pressed="filters.vue === 'ACTIVES'"
          @click="filters.vue = 'ACTIVES'; loadNotifications()"
        >
          Boîte active
          <span class="badge ms-1" :class="filters.vue === 'ACTIVES' ? 'bg-light text-dark' : 'bg-secondary'">
            {{ data.activeCount }}
          </span>
          <span v-if="data.unreadCount" class="badge bg-warning text-dark ms-1">
            {{ data.unreadCount }} non lue(s)
          </span>
        </button>
        <button
          type="button"
          class="btn btn-sm"
          :class="filters.vue === 'ARCHIVES' ? 'btn-primary' : 'btn-outline-secondary'"
          :aria-pressed="filters.vue === 'ARCHIVES'"
          @click="filters.vue = 'ARCHIVES'; loadNotifications()"
        >
          <i class="fas fa-archive me-1" aria-hidden="true" />
          Archives &amp; masquées
          <span class="badge ms-1" :class="filters.vue === 'ARCHIVES' ? 'bg-light text-dark' : 'bg-secondary'">
            {{ data.archivedCount }}
          </span>
        </button>
      </div>
      <div class="d-flex flex-wrap gap-2">
        <button
          v-if="filters.vue === 'ACTIVES' && data.unreadCount > 0"
          type="button"
          class="btn btn-outline-primary btn-sm"
          :disabled="saving"
          @click="markAllRead"
        >
          Tout marquer comme lu
        </button>
        <button
          v-if="!props.hideRefresh"
          type="button"
          class="btn btn-outline-secondary btn-sm"
          :disabled="loading"
          @click="loadNotifications"
        >
          <i class="fas fa-sync-alt me-1" aria-hidden="true" />Actualiser
        </button>
      </div>
    </div>

    <div class="workflow-form mb-3">
      <div class="row g-2 align-items-end">
        <div class="col-6 col-md-2">
          <label class="mb-0">Statut
            <select v-model="filters.statut" class="form-select form-select-sm" @change="loadNotifications">
              <option value="TOUS">Tous</option>
              <option value="NON_LUE">Non lues</option>
              <option value="LUE">Lues</option>
            </select>
          </label>
        </div>
        <div class="col-6 col-md-3">
          <label class="mb-0">Catégorie
            <select v-model="filters.type" class="form-select form-select-sm" @change="loadNotifications">
              <option value="TOUS">Toutes</option>
              <option v-for="t in data.types" :key="t.code" :value="t.code">{{ t.label }}</option>
            </select>
          </label>
        </div>
        <div class="col-12 col-md-3">
          <label class="mb-0">Période
            <select
              v-model="filters.periode"
              class="form-select form-select-sm"
              @change="filters.periode !== 'PERSONNALISEE' && loadNotifications()"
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
        <div class="col-12 col-md-4">
          <label class="mb-0">Recherche
            <div class="input-group input-group-sm">
              <input
                v-model="filters.q"
                class="form-control"
                type="search"
                placeholder="Titre, message…"
                @keyup.enter="loadNotifications"
              />
              <button class="btn btn-outline-primary" type="button" :disabled="loading" @click="loadNotifications">
                <i class="fas fa-search" aria-hidden="true" />
              </button>
            </div>
          </label>
        </div>
      </div>

      <div v-if="filters.periode === 'PERSONNALISEE'" class="row g-2 align-items-end mt-2 pt-2 border-top">
        <div class="col-6 col-md-3">
          <label class="mb-0">Du
            <input v-model="filters.dateDebut" class="form-control form-control-sm" type="date" />
          </label>
        </div>
        <div class="col-6 col-md-3">
          <label class="mb-0">Au
            <input v-model="filters.dateFin" class="form-control form-control-sm" type="date" />
          </label>
        </div>
        <div class="col-12 col-md-3">
          <button class="btn btn-primary btn-sm" type="button" :disabled="loading" @click="loadNotifications">
            Appliquer
          </button>
        </div>
      </div>
    </div>

    <p v-if="loading" class="small text-muted">Chargement des notifications…</p>
    <div v-else class="table-responsive">
      <table class="sky-table table table-sm align-middle">
        <thead>
          <tr>
            <th>Catégorie</th>
            <th>Notification</th>
            <th>État</th>
            <th>Date</th>
            <th>Actions</th>
          </tr>
        </thead>
        <tbody>
          <tr
            v-for="item in data.items"
            :key="item.id"
            :class="{ 'fw-semibold': item.statut === 'NON_LUE' && filters.vue === 'ACTIVES' }"
          >
            <td><span class="badge bg-light text-dark border">{{ item.type_label }}</span></td>
            <td>
              <div>{{ item.titre }}</div>
              <div class="small text-muted fw-normal text-truncate" style="max-width: 420px;">{{ item.message }}</div>
            </td>
            <td><StatusBadge :status="item.statut" /></td>
            <td class="text-nowrap">
              {{ formatDateTime(item.date_creation) }}
              <div v-if="item.hidden" class="small text-muted fw-normal">Effacée de la vue</div>
              <div v-else-if="item.archived" class="small text-muted fw-normal">Archivée</div>
            </td>
            <td class="text-nowrap">
              <div class="d-flex flex-wrap gap-1">
                <button class="btn btn-sm btn-outline-primary" type="button" @click="openDetail(item)">
                  Détail
                </button>
                <button
                  v-if="filters.vue === 'ACTIVES' && item.statut === 'NON_LUE'"
                  class="btn btn-sm btn-outline-secondary"
                  type="button"
                  :disabled="saving"
                  @click="markAsRead(item)"
                >
                  Marquer lue
                </button>
                <button
                  v-if="filters.vue === 'ACTIVES'"
                  class="btn btn-sm btn-outline-secondary"
                  type="button"
                  :disabled="saving"
                  title="Archiver"
                  @click="archiveNotification(item)"
                >
                  Archiver
                </button>
                <button
                  v-if="filters.vue === 'ACTIVES'"
                  class="btn btn-sm btn-outline-danger"
                  type="button"
                  :disabled="saving"
                  title="Effacer de ma vue (conservée aux archives)"
                  @click="hideNotification(item)"
                >
                  Effacer
                </button>
                <button
                  v-if="filters.vue === 'ARCHIVES'"
                  class="btn btn-sm btn-outline-primary"
                  type="button"
                  :disabled="saving"
                  @click="restoreNotification(item)"
                >
                  Restaurer
                </button>
              </div>
            </td>
          </tr>
          <tr v-if="!data.items.length">
            <td colspan="5" class="text-center text-muted py-4">
              {{ filters.vue === 'ACTIVES' ? 'Aucune notification active pour ces critères.' : 'Aucune notification archivée ou masquée.' }}
            </td>
          </tr>
        </tbody>
      </table>
    </div>

    <div v-if="detailTarget" class="dialog-backdrop" @click.self="detailTarget = null">
      <section class="edit-dialog" role="dialog" aria-modal="true" aria-labelledby="notif-detail-title">
        <div class="d-flex justify-content-between align-items-start mb-2">
          <div>
            <p class="small text-muted mb-1">{{ detailTarget.type_label }}</p>
            <h2 id="notif-detail-title" class="h5 mb-0">{{ detailTarget.titre }}</h2>
          </div>
          <button class="btn btn-sm btn-light" type="button" aria-label="Fermer" @click="detailTarget = null">
            <i class="fas fa-times" aria-hidden="true" />
          </button>
        </div>
        <p class="small text-muted mb-2">
          Reçue le {{ formatDateTime(detailTarget.date_creation) }}
          <span v-if="detailTarget.date_lecture"> · Lue le {{ formatDateTime(detailTarget.date_lecture) }}</span>
        </p>
        <div class="p-3 bg-light rounded border mb-3" style="white-space: pre-wrap;">{{ detailTarget.message }}</div>
        <div class="d-flex justify-content-end gap-2">
          <button
            v-if="!detailTarget.archived && !detailTarget.hidden"
            class="btn btn-outline-danger btn-sm"
            type="button"
            :disabled="saving"
            @click="hideNotification(detailTarget)"
          >
            Effacer de ma vue
          </button>
          <button
            v-else
            class="btn btn-outline-primary btn-sm"
            type="button"
            :disabled="saving"
            @click="restoreNotification(detailTarget)"
          >
            Restaurer
          </button>
          <button class="btn btn-primary btn-sm" type="button" @click="detailTarget = null">Fermer</button>
        </div>
      </section>
    </div>
  </section>
</template>
