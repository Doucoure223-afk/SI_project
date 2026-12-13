export type RoleCode = 'RESPONSABLE_DEPARTEMENT' | 'ENSEIGNANT' | 'ETUDIANT' | 'ADMIN'

export type NavItem = {
  id: string
  label: string
  to: string
  icon: string
  roles: readonly RoleCode[]
}

export const ROLE_NAVIGATION_ITEMS: readonly NavItem[] = [
  {
    id: 'department',
    label: 'Espace départemental',
    to: '/',
    icon: 'fas fa-tachometer-alt',
    roles: ['RESPONSABLE_DEPARTEMENT', 'ADMIN'],
  },
  {
    id: 'teacher',
    label: 'Espace enseignant',
    to: '/enseignant',
    icon: 'fas fa-chalkboard-teacher',
    roles: ['ENSEIGNANT', 'RESPONSABLE_DEPARTEMENT'],
  },
  {
    id: 'student',
    label: 'Espace étudiant',
    to: '/etudiant/demandes',
    icon: 'fas fa-envelope-open-text',
    roles: ['ETUDIANT'],
  },
  {
    id: 'admin',
    label: 'Administration',
    to: '/administration',
    icon: 'fas fa-user-tie',
    roles: ['ADMIN'],
  },
  {
    id: 'admin-imports',
    label: 'Imports historiques',
    to: '/administration/imports-historiques',
    icon: 'fas fa-file-import',
    roles: ['ADMIN'],
  },
] as const

export function navigationForRoles(roles: readonly RoleCode[]): NavItem[] {
  if (!roles.length) return []
  return ROLE_NAVIGATION_ITEMS.filter((item) => item.roles.some((r) => roles.includes(r)))
}
