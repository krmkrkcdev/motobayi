import type { ClaimAction, ClaimStatus, CoverageReason, LineDecision } from './types'

export const CLAIM_STATUS: Record<ClaimStatus, { label: string; color: string }> = {
  DRAFT: { label: 'Taslak', color: 'default' },
  SUBMITTED: { label: 'Karar bekliyor', color: 'processing' },
  INFO_REQUESTED: { label: 'Ek bilgi istendi', color: 'gold' },
  APPROVED: { label: 'Onaylandı', color: 'success' },
  PARTIALLY_APPROVED: { label: 'Kısmen onaylandı', color: 'lime' },
  REJECTED: { label: 'Reddedildi', color: 'error' },
}

export const DECISION: Record<LineDecision, { label: string; color: string }> = {
  APPROVED: { label: 'Tam onay', color: 'success' },
  PARTIAL: { label: 'Kısmi onay', color: 'lime' },
  REJECTED: { label: 'Red', color: 'error' },
}

export const COVERAGE: Record<CoverageReason, { label: string; color: string }> = {
  COVERED: { label: 'Kapsamda', color: 'green' },
  TIME_EXPIRED: { label: 'Süre dolmuş', color: 'orange' },
  KM_EXCEEDED: { label: 'Km aşılmış', color: 'orange' },
  NO_RULE: { label: 'Kural yok', color: 'red' },
}

export const ACTION: Record<ClaimAction, { label: string; color: string }> = {
  CREATED: { label: 'Taslak oluştu', color: 'gray' },
  SUBMITTED: { label: 'Gönderildi', color: 'blue' },
  INFO_REQUESTED: { label: 'Ek bilgi istendi', color: 'orange' },
  RESPONDED: { label: 'Yanıtlandı', color: 'blue' },
  DECIDED: { label: 'Karar verildi', color: 'green' },
}

/** Bugünden son güne kalan gün (bugün son günse 0, geçtiyse negatif). */
export function daysLeft(deadline: string): number {
  const today = new Date()
  today.setHours(0, 0, 0, 0)
  return Math.round((new Date(`${deadline}T00:00:00`).getTime() - today.getTime()) / 86_400_000)
}
