export type ClaimStatus = 'DRAFT' | 'SUBMITTED' | 'INFO_REQUESTED' | 'APPROVED' | 'PARTIALLY_APPROVED' | 'REJECTED'
export type LineDecision = 'APPROVED' | 'PARTIAL' | 'REJECTED'
export type CoverageReason = 'COVERED' | 'TIME_EXPIRED' | 'KM_EXCEEDED' | 'NO_RULE'
export type ClaimAction = 'CREATED' | 'SUBMITTED' | 'INFO_REQUESTED' | 'RESPONDED' | 'DECIDED'

export interface ClaimSummary {
  id: string
  number: string
  status: ClaimStatus
  dealerId: string
  dealerName: string | null
  workOrderId: string
  workOrderNumber: string
  vin: string
  lineCount: number
  claimedGross: number
  approvedGross: number | null
  submitDeadline: string
  submittedAt: string | null
  createdAt: string
}

export interface ClaimLine {
  id: string
  workOrderLineId: string
  type: 'LABOR' | 'PART'
  code: string
  name: string
  quantity: number
  unitPrice: number
  vatRate: number
  claimedNet: number
  covered: boolean
  coverageReason: CoverageReason
  coverageExpiresOn: string | null
  coverageMaxKm: number | null
  decision: LineDecision | null
  approvedNet: number | null
  decisionNote: string | null
}

export interface ClaimEvent {
  at: string
  actorName: string | null
  action: ClaimAction
  note: string | null
}

export interface Claim {
  id: string
  number: string
  status: ClaimStatus
  workOrderId: string
  workOrderNumber: string
  dealerId: string
  dealerName: string | null
  distributorId: string
  distributorName: string | null
  vehicleId: string
  vin: string
  modelName: string | null
  warrantyStart: string
  km: number
  complaint: string | null
  diagnosis: string | null
  repairedAt: string
  submitDeadline: string
  expired: boolean
  submittedAt: string | null
  decidedAt: string | null
  claimedNet: number
  claimedVat: number
  claimedGross: number
  approvedNet: number | null
  approvedVat: number | null
  approvedGross: number | null
  lines: ClaimLine[]
  history: ClaimEvent[]
  version: number
}
