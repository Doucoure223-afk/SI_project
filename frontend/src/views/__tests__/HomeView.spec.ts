import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import HomeView from '../HomeView.vue'

describe('HomeView', () => {
  it('identifies the demo data and filters the agenda', async () => {
    const wrapper = mount(HomeView)

    expect(wrapper.text()).toContain('Apprenants inscrits')
    expect(wrapper.text()).toContain('Données de démonstration')
    expect(wrapper.text()).toContain('Systèmes de bases de données')

    await wrapper.get('input[aria-label="Recherche rapide"]').setValue('Réseaux')

    expect(wrapper.text()).toContain('Réseaux et télécommunications')
    expect(wrapper.text()).not.toContain('Systèmes de bases de données')
  })

  it('shows a clear message when the agenda search has no match', async () => {
    const wrapper = mount(HomeView)

    await wrapper.get('input[aria-label="Recherche rapide"]').setValue('introuvable')

    expect(wrapper.text()).toContain('Aucune activité ne correspond à « introuvable ».')
  })
})
