/**
 * Utilitaires de formatage cohérents pour l'ensemble des portails SI ENI-ABT.
 */

export function formatDateFr(value?: string | null): string {
  if (!value) return '—'
  const parsed = new Date(value)
  if (Number.isNaN(parsed.getTime())) return value
  return new Intl.DateTimeFormat('fr-FR', {
    day: 'numeric',
    month: 'short',
    year: 'numeric',
  }).format(parsed)
}

export function formatDateTimeFr(value?: string | null): string {
  if (!value) return '—'
  const parsed = new Date(value)
  if (Number.isNaN(parsed.getTime())) return value
  return new Intl.DateTimeFormat('fr-FR', {
    day: '2-digit',
    month: '2-digit',
    year: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
  }).format(parsed)
}

export function formatTimeShort(value?: string | null): string {
  if (!value) return '—'
  const match = value.match(/^(\d{2}:\d{2})/)
  return match?.[1] ?? value
}

export function initialsFromLabel(label?: string | null, fallback = 'AD'): string {
  const clean = (label ?? '').trim()
  if (!clean) return fallback
  const parts = clean.split(/[\s._-]+/).filter(Boolean)
  if (parts.length >= 2 && parts[0]?.[0] && parts[1]?.[0]) {
    return `${parts[0][0]}${parts[1][0]}`.toUpperCase()
  }
  return clean.slice(0, 2).toUpperCase()
}

export function shortReference(value?: string | null, max = 16): string {
  if (!value) return '—'
  if (value.length <= max) return value
  return `${value.slice(0, max - 1)}…`
}
