<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import AppIcon from '../components/AppIcon.vue'
import { authApi, getDashboard, type AgendaItem, type Dashboard } from '../services/api'

const loading = ref(true)
const errorMessage = ref('')
const dashboard = ref<Dashboard | null>(null)
const userName = ref('')
const searchQuery = ref('')

const todayLabel = new Intl.DateTimeFormat('fr-FR', {
  weekday: 'long', day: 'numeric', month: 'long', year: 'numeric',
}).format(new Date())

const metrics = computed(() => {
  if (!dashboard.value) return []
  return [
    { label: 'Étudiants', value: dashboard.value.students, icon: 'users', tone: 'blue' },
    { label: 'Enseignants', value: dashboard.value.teachers, icon: 'clipboard', tone: 'teal' },
    { label: 'Programmes actifs', value: dashboard.value.programmes, icon: 'book', tone: 'gold' },
    { label: 'Séances planifiées', value: dashboard.value.plannedCourses, icon: 'calendar', tone: 'violet' },
  ] as const
})

const visibleAgenda = computed(() => {
  const query = searchQuery.value.trim().toLocaleLowerCase('fr')
  const agenda = dashboard.value?.agenda ?? []
  if (!query) return agenda
  return agenda.filter((item) =>
    [item.title, item.promotion, item.room, item.teacher, item.type]
      .join(' ').toLocaleLowerCase('fr').includes(query),
  )
})

function formatDate(value: string) {
  return new Intl.DateTimeFormat('fr-FR', { day: '2-digit', month: 'short' })
    .format(new Date(`${value}T12:00:00`)).replace('.', '')
}

function formatTime(value: string) {
  return value.slice(0, 5)
}

function formatAgendaType(item: AgendaItem) {
  const labels: Record<string, string> = {
    COURS: 'Cours', TP: 'Travaux pratiques', EVALUATION: 'Évaluation',
  }
  return labels[item.type] ?? item.type.replace(/_/g, ' ').toLocaleLowerCase('fr')
}

onMounted(async () => {
  try {
    const [data, user] = await Promise.all([getDashboard(), authApi.me()])
    dashboard.value = data
    userName.value = [user.prenoms, user.nom].filter(Boolean).join(' ').trim() || user.login
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : 'Le tableau de bord est indisponible.'
  } finally {
    loading.value = false
  }
})
</script>

<template>
  <div class="home-shell">
    <aside class="home-sidebar" aria-label="Navigation principale">
      <RouterLink class="home-brand" to="/" aria-label="Accueil SI ENI-ABT">
        <img src="../assets/eni-abt-logo.png" alt="" />
        <span><strong>ENI-ABT</strong><small>Portail académique</small></span>
      </RouterLink>

      <p class="nav-caption">ESPACE DE TRAVAIL</p>
      <nav class="home-nav">
        <a class="home-nav-link active" href="#accueil" aria-current="page">
          <AppIcon name="grid" :size="18" /> Tableau de bord
        </a>
        <a class="home-nav-link" href="#agenda"><AppIcon name="calendar" :size="18" /> Agenda</a>
        <RouterLink class="home-nav-link" to="/operations">
          <AppIcon name="file-text" :size="18" /> Opérations
        </RouterLink>
        <RouterLink class="home-nav-link" to="/administration">
          <AppIcon name="settings" :size="18" /> Administration
        </RouterLink>
      </nav>

      <div class="sidebar-note">
        <span class="sidebar-note-mark"><AppIcon name="sparkles" :size="17" /></span>
        <strong>Portail ENI-ABT</strong>
        <p>Les informations affichées proviennent des données de l’établissement.</p>
      </div>
      <div class="sidebar-footer"><span class="online-dot" /> Système académique</div>
    </aside>

    <div class="home-main">
      <header class="home-topbar">
        <div class="topbar-path"><span>Portail</span><span aria-hidden="true">/</span><strong>Tableau de bord</strong></div>
        <div class="topbar-user">
          <span class="user-avatar" aria-hidden="true">{{ userName.slice(0, 1).toLocaleUpperCase() || 'U' }}</span>
          <span class="user-name">{{ userName || 'Utilisateur' }}</span>
        </div>
      </header>

      <main id="accueil" class="home-content">
        <section class="page-heading">
          <div>
            <p class="date-label">{{ todayLabel }}</p>
            <h1>Tableau de bord</h1>
            <p class="page-subtitle">Vue d’ensemble de l’activité académique.</p>
          </div>
          <div v-if="dashboard?.academicYear" class="year-chip">
            <AppIcon name="calendar" :size="16" /> Année {{ dashboard.academicYear }}
          </div>
        </section>

        <div v-if="loading" class="state-card" role="status">
          <span class="loading-mark" /> Chargement des données du tableau de bord…
        </div>
        <div v-else-if="errorMessage" class="state-card state-error" role="alert">
          <div><strong>Les données ne sont pas disponibles</strong><p>{{ errorMessage }}</p></div>
          <button class="retry-button" type="button" @click="$router.go(0)">Réessayer</button>
        </div>

        <template v-else-if="dashboard">
          <section class="metrics-grid" aria-label="Indicateurs de l’établissement">
            <article v-for="metric in metrics" :key="metric.label" class="metric-card">
              <div class="metric-icon" :class="`tone-${metric.tone}`"><AppIcon :name="metric.icon" :size="19" /></div>
              <div class="metric-copy"><span>{{ metric.label }}</span><strong>{{ metric.value.toLocaleString('fr-FR') }}</strong></div>
              <span class="metric-context">Total</span>
            </article>
          </section>

          <section id="agenda" class="agenda-panel">
            <div class="panel-heading">
              <div><p class="section-eyebrow">À VENIR</p><h2>Prochaines séances</h2></div>
              <label class="agenda-search">
                <AppIcon name="search" :size="17" />
                <input v-model="searchQuery" type="search" placeholder="Rechercher une séance" aria-label="Rechercher une séance" />
              </label>
            </div>

            <div v-if="visibleAgenda.length" class="agenda-table-wrap">
              <table class="agenda-table">
                <thead><tr><th scope="col">Date</th><th scope="col">Séance</th><th scope="col">Promotion</th><th scope="col">Horaire</th><th scope="col">Salle</th><th scope="col">Type</th></tr></thead>
                <tbody>
                  <tr v-for="item in visibleAgenda" :key="item.id">
                    <td class="agenda-date">{{ formatDate(item.date) }}</td>
                    <td><strong>{{ item.title }}</strong><span class="teacher-name">{{ item.teacher }}</span></td>
                    <td>{{ item.promotion }}</td>
                    <td class="agenda-hours">{{ formatTime(item.start_time) }}–{{ formatTime(item.end_time) }}</td>
                    <td>{{ item.room }}</td>
                    <td><span class="type-chip">{{ formatAgendaType(item) }}</span></td>
                  </tr>
                </tbody>
              </table>
            </div>
            <div v-else class="empty-agenda">
              <span class="empty-icon"><AppIcon name="calendar" :size="20" /></span>
              <strong>{{ searchQuery ? 'Aucun résultat' : 'Aucune séance à venir' }}</strong>
              <p>{{ searchQuery ? 'Essayez un autre terme de recherche.' : 'Les prochaines séances apparaîtront ici dès leur planification.' }}</p>
            </div>
            <p class="panel-footnote">{{ dashboard.agenda.length }} séance{{ dashboard.agenda.length === 1 ? '' : 's' }} affichée{{ dashboard.agenda.length === 1 ? '' : 's' }} · données actualisées à l’ouverture de la page</p>
          </section>
        </template>
      </main>
    </div>
  </div>
</template>

<style scoped>
.home-shell{--ink:#172b45;--muted:#68778a;--line:#e3e9f0;--canvas:#f5f7fa;min-height:100vh;display:grid;grid-template-columns:248px minmax(0,1fr);background:var(--canvas);color:var(--ink)}
.home-sidebar{position:sticky;top:0;display:flex;height:100vh;min-height:600px;flex-direction:column;padding:24px 16px 16px;background:#fff;border-right:1px solid var(--line)}
.home-brand{display:flex;align-items:center;gap:11px;padding:2px 10px 28px;color:var(--ink);text-decoration:none}.home-brand img{width:38px;height:38px;object-fit:contain}.home-brand span,.user-name{display:grid;gap:3px}.home-brand strong{font-size:16px;letter-spacing:.02em}.home-brand small{font-size:11px;color:var(--muted)}
.nav-caption,.section-eyebrow{margin:0;color:#7a8797;font-size:10px;font-weight:700;letter-spacing:.11em}.nav-caption{padding:10px 12px}.home-nav{display:grid;gap:5px}.home-nav-link{display:flex;align-items:center;gap:12px;min-height:42px;padding:0 12px;border-radius:8px;color:#59697c;text-decoration:none;font-size:13px;transition:background .16s,color .16s}.home-nav-link:hover{background:#f2f5f9;color:var(--ink)}.home-nav-link.active{background:#edf3fb;color:#173f6c;font-weight:600}.home-nav-link.active :deep(svg){color:#245c91}.sidebar-note{margin-top:auto;padding:15px 13px;border:1px solid #e5ebf1;border-radius:10px;background:#f8fafc}.sidebar-note-mark{display:grid;width:28px;height:28px;place-items:center;margin-bottom:10px;border-radius:8px;background:#eaf1f8;color:#315c84}.sidebar-note strong{font-size:12px}.sidebar-note p{margin:5px 0 0;color:var(--muted);font-size:11px;line-height:1.5}.sidebar-footer{display:flex;align-items:center;gap:8px;padding:17px 8px 0;color:#7c8998;font-size:11px}.online-dot{width:7px;height:7px;border-radius:50%;background:#36a778}
.home-main{min-width:0}.home-topbar{height:64px;display:flex;align-items:center;justify-content:space-between;padding:0 34px;background:#fff;border-bottom:1px solid var(--line)}.topbar-path{display:flex;align-items:center;gap:10px;color:#8994a2;font-size:12px}.topbar-path strong{color:#34465b;font-weight:600}.topbar-user{display:flex;align-items:center;gap:10px;font-size:12px;font-weight:500}.user-avatar{display:grid;width:31px;height:31px;place-items:center;border-radius:50%;background:#e8eff6;color:#315c84;font-weight:700}.home-content{width:min(1280px,100%);margin:0 auto;padding:32px 36px 48px}.page-heading{display:flex;align-items:flex-end;justify-content:space-between;margin-bottom:24px}.date-label{margin:0 0 7px;color:#748195;font-size:12px;text-transform:capitalize}.page-heading h1{margin:0;color:#1a2e47;font-size:26px;font-weight:650;letter-spacing:-.025em}.page-subtitle{margin:7px 0 0;color:#738093;font-size:13px}.year-chip{display:flex;align-items:center;gap:8px;padding:9px 12px;border:1px solid var(--line);border-radius:8px;background:#fff;color:#52657a;font-size:12px}
.metrics-grid{display:grid;grid-template-columns:repeat(4,minmax(0,1fr));gap:14px;margin-bottom:22px}.metric-card{min-height:112px;display:grid;grid-template-columns:42px minmax(0,1fr);grid-template-rows:1fr auto;align-items:center;column-gap:13px;padding:18px;border:1px solid var(--line);border-radius:10px;background:#fff;box-shadow:0 2px 5px #203c5a05}.metric-icon{grid-row:1/3;display:grid;width:40px;height:40px;place-items:center;border-radius:10px}.tone-blue{background:#eaf1f9;color:#315e8d}.tone-teal{background:#e8f5f2;color:#247f70}.tone-gold{background:#fbf3df;color:#98721c}.tone-violet{background:#f1edfa;color:#7055a1}.metric-copy{display:grid;gap:6px;min-width:0}.metric-copy span{color:#68778a;font-size:12px}.metric-copy strong{font-size:25px;line-height:1;font-weight:650;letter-spacing:-.03em}.metric-context{align-self:end;color:#8793a1;font-size:10px}
.agenda-panel{overflow:hidden;border:1px solid var(--line);border-radius:11px;background:#fff;box-shadow:0 2px 5px #203c5a05}.panel-heading{display:flex;align-items:center;justify-content:space-between;gap:20px;padding:21px 22px 17px}.section-eyebrow{margin-bottom:6px;color:#78889b}.panel-heading h2{margin:0;font-size:17px;font-weight:620;letter-spacing:-.01em}.agenda-search{display:flex;width:min(280px,45%);height:36px;align-items:center;gap:8px;padding:0 10px;border:1px solid #dfe6ed;border-radius:7px;color:#8190a0}.agenda-search:focus-within{border-color:#7b9dbd;box-shadow:0 0 0 3px #315e8d18}.agenda-search input{width:100%;min-width:0;border:0;outline:0;background:transparent;color:var(--ink);font-size:12px}.agenda-search input::placeholder{color:#9aa5b1}
.agenda-table-wrap{overflow-x:auto}.agenda-table{width:100%;border-collapse:collapse;text-align:left}.agenda-table th{padding:11px 14px;background:#f7f9fb;border-top:1px solid #edf0f4;border-bottom:1px solid #edf0f4;color:#748195;font-size:10px;font-weight:650;letter-spacing:.035em}.agenda-table th:first-child,.agenda-table td:first-child{padding-left:22px}.agenda-table td{padding:13px 14px;border-bottom:1px solid #edf0f4;color:#526174;font-size:11px;white-space:nowrap}.agenda-table tr:last-child td{border-bottom:0}.agenda-table td:nth-child(2){min-width:190px;white-space:normal}.agenda-table td strong{display:block;color:#263b53;font-size:12px;font-weight:600}.teacher-name{display:block;margin-top:4px;color:#8994a2;font-size:10px}.agenda-table .agenda-date{color:#315e8d;font-weight:600}.agenda-hours{font-variant-numeric:tabular-nums}.type-chip{display:inline-flex;padding:5px 8px;border-radius:5px;background:#eef3f8;color:#4c6680;font-size:10px}.panel-footnote{margin:0;padding:12px 22px;border-top:1px solid #edf0f4;color:#8994a2;font-size:10px}.empty-agenda{display:grid;justify-items:center;padding:48px 20px 42px;text-align:center}.empty-icon{display:grid;width:42px;height:42px;place-items:center;margin-bottom:12px;border-radius:50%;background:#f0f4f8;color:#71849a}.empty-agenda strong{font-size:13px}.empty-agenda p{margin:6px 0 0;color:#7c8998;font-size:11px}.state-card{display:flex;align-items:center;gap:11px;padding:16px;border:1px solid var(--line);border-radius:9px;background:#fff;color:#637286;font-size:12px}.loading-mark{width:17px;height:17px;border:2px solid #d7e0e9;border-top-color:#315e8d;border-radius:50%;animation:spin .8s linear infinite}@keyframes spin{to{transform:rotate(360deg)}}.state-error{justify-content:space-between;border-color:#f0d8d8;background:#fffafa;color:#784747}.state-error strong{font-size:13px}.state-error p{margin:5px 0 0;font-size:11px}.retry-button{padding:8px 12px;border:1px solid #d9c2c2;border-radius:6px;background:#fff;color:#784747;cursor:pointer}
@media(max-width:1050px){.home-shell{grid-template-columns:210px minmax(0,1fr)}.home-content{padding:28px 24px 40px}.metrics-grid{grid-template-columns:repeat(2,minmax(0,1fr))}.home-topbar{padding:0 24px}}
@media(max-width:680px){.home-shell{display:block}.home-sidebar{position:static;height:auto;min-height:0;padding:12px 16px;border-right:0;border-bottom:1px solid var(--line)}.home-brand{padding:2px 4px 10px}.nav-caption,.sidebar-note,.sidebar-footer{display:none}.home-nav{display:flex;overflow-x:auto;gap:4px}.home-nav-link{flex:0 0 auto;min-height:36px;padding:0 10px;font-size:11px}.home-nav-link :deep(svg){width:15px}.home-topbar{height:50px;padding:0 17px}.topbar-path{font-size:11px}.user-name{display:none}.home-content{padding:24px 16px 36px}.page-heading{align-items:flex-start;gap:12px}.page-heading h1{font-size:22px}.page-subtitle{max-width:220px;line-height:1.45}.year-chip{max-width:145px;font-size:10px}.metrics-grid{gap:9px}.metric-card{min-height:94px;grid-template-columns:34px minmax(0,1fr);column-gap:9px;padding:12px}.metric-icon{width:33px;height:33px}.metric-icon :deep(svg){width:16px}.metric-copy span{font-size:10px}.metric-copy strong{font-size:21px}.metric-context{font-size:9px}.panel-heading{align-items:flex-start;padding:17px 14px 14px}.agenda-search{width:42%;height:34px}.agenda-table th:first-child,.agenda-table td:first-child{padding-left:14px}.agenda-table td{padding:11px 10px}.panel-footnote{padding:11px 14px}}
@media(max-width:390px){.home-nav-link{gap:7px;padding:0 8px}.home-nav-link:nth-child(4){display:none}.year-chip{max-width:125px}.agenda-search{width:46%}}
</style>
