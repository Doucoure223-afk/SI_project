import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import { createMemoryHistory, createRouter } from 'vue-router'
import SkyLearnLayout from '../SkyLearnLayout.vue'
import StatusBadge from '../ui/StatusBadge.vue'
import { navigationForRoles } from '../../config/navigation'

describe('navigationForRoles & SkyLearnLayout', () => {
  it('filters navigation items strictly by role', () => {
    const studentNav = navigationForRoles(['ETUDIANT'])
    expect(studentNav.map((i) => i.to)).toEqual(['/etudiant/demandes'])

    const headOnlyNav = navigationForRoles(['RESPONSABLE_DEPARTEMENT'])
    expect(headOnlyNav.map((i) => i.to)).toEqual(['/'])

    const dualHeadNav = navigationForRoles(['RESPONSABLE_DEPARTEMENT', 'ENSEIGNANT'])
    expect(dualHeadNav.map((i) => i.to)).toEqual(['/', '/enseignant'])
  })

  it('supports hiding search bar and exposes aria-expanded on menu toggle', async () => {
    const router = createRouter({
      history: createMemoryHistory(),
      routes: [{ path: '/', component: { template: '<div />' } }],
    })
    await router.push('/')
    await router.isReady()

    const wrapper = mount(SkyLearnLayout, {
      props: {
        roleLabel: 'Enseignant',
        roles: ['ENSEIGNANT'],
        showSearch: false,
      },
      global: { plugins: [router] },
    })

    expect(wrapper.find('#primary-search').exists()).toBe(false)
    const toggleBtn = wrapper.find('button[aria-controls="side-nav"]')
    expect(toggleBtn.attributes('aria-expanded')).toBe('true')
    await toggleBtn.trigger('click')
    expect(toggleBtn.attributes('aria-expanded')).toBe('false')
  })

  it('renders role-filtered links and semantic profile button in SkyLearnLayout', async () => {
    const router = createRouter({
      history: createMemoryHistory(),
      routes: [
        { path: '/', component: { template: '<div />' } },
        { path: '/etudiant/demandes', name: 'student-requests', component: { template: '<div />' } },
      ],
    })
    await router.push('/etudiant/demandes')
    await router.isReady()

    const wrapper = mount(SkyLearnLayout, {
      props: {
        roleLabel: 'Étudiant',
        roles: ['ETUDIANT'],
        userLabel: 'SY',
        showNavigation: true,
      },
      global: {
        plugins: [router],
      },
    })

    expect(wrapper.find('button.avatar').exists()).toBe(true)
    expect(wrapper.text()).toContain('Espace étudiant')
    expect(wrapper.text()).not.toContain('Administration')
  })

  it('maps status values to semantic ENI-ABT badge classes and readable French labels', () => {
    const badge = mount(StatusBadge, { props: { status: 'VALIDEE' } })
    expect(badge.classes()).toContain('eni-badge-success')
    expect(badge.text()).toBe('Validée')
    expect(badge.attributes('data-status')).toBe('VALIDEE')
  })
})
