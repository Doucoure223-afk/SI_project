import { authApi } from '../services/api'

export type PortalKey = 'department' | 'teacher' | 'student' | 'admin'

export type PortalDefinition = {
  key: PortalKey
  roleCode: string
  label: string
  route: string
  icon: string
}

export const PORTALS: readonly PortalDefinition[] = [
  {
    key: 'department',
    roleCode: 'RESPONSABLE_DEPARTEMENT',
    label: 'Chef de département',
    route: '/',
    icon: 'fas fa-building',
  },
  {
    key: 'teacher',
    roleCode: 'ENSEIGNANT',
    label: 'Enseignant',
    route: '/enseignant',
    icon: 'fas fa-chalkboard-teacher',
  },
  {
    key: 'student',
    roleCode: 'ETUDIANT',
    label: 'Étudiant',
    route: '/etudiant/demandes',
    icon: 'fas fa-user-graduate',
  },
  {
    key: 'admin',
    roleCode: 'ADMIN',
    label: 'Administration',
    route: '/administration',
    icon: 'fas fa-user-shield',
  },
] as const

export type PortalMismatchInfo = {
  userLabel: string
  message: string
  authorizedPortals: PortalDefinition[]
}

export function isAccessDeniedMessage(message: string): boolean {
  const normalized = message.toLowerCase()
  return normalized.includes('droits nécessaires') || normalized.includes('accès refusé')
}

export async function resolvePortalMismatch(
  currentPortal: PortalKey,
  errorMessage: string,
): Promise<PortalMismatchInfo | null> {
  if (!isAccessDeniedMessage(errorMessage)) return null
  if (typeof authApi?.me !== 'function') return null

  const me = await authApi.me().catch(() => null)
  if (!me) return null

  const authorizedPortals = PORTALS.filter((portal) => me.roles.includes(portal.roleCode))
  if (authorizedPortals.some((portal) => portal.key === currentPortal)) {
    return null
  }

  const fullName = `${me.prenoms ?? ''} ${me.nom ?? ''}`.trim()
  const userLabel = fullName || me.login

  if (authorizedPortals.length === 1) {
    const target = authorizedPortals[0]!
    return {
      userLabel,
      authorizedPortals,
      message: `Ces identifiants correspondent à un autre espace. Vous pouvez accéder à votre espace ${target.label}.`,
    }
  }

  if (authorizedPortals.length > 1) {
    return {
      userLabel,
      authorizedPortals,
      message:
        'Ces identifiants ne donnent pas accès à cet espace. Choisissez l’un de vos espaces autorisés ci-dessous :',
    }
  }

  return {
    userLabel,
    authorizedPortals: [],
    message: 'Ce compte est authentifié mais ne dispose d’aucun espace actif pour le moment.',
  }
}
