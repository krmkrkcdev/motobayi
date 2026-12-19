export type Category = 'SCOOTER' | 'CUB' | 'NAKED' | 'ENDURO' | 'ADVENTURE' | 'TOURING' | 'CARGO' | 'ELECTRIC'
export type Unit = 'ADET' | 'SET' | 'LITRE' | 'METRE'
export type PhotoPolicy = 'REQUIRED' | 'OPTIONAL' | 'NONE'

export interface Distributor {
  id: string
  name: string
}

export interface VehicleModel {
  id: string
  brandId: string
  code: string
  name: string
  category: Category
  engineCc?: number | null
  active: boolean
  version: number
}

export interface Brand {
  id: string
  distributorId: string
  code: string
  name: string
  active: boolean
  version: number
  models: VehicleModel[]
}

export interface PartGroup {
  id: string
  distributorId: string
  code: string
  name: string
}

export interface ModelRef {
  id: string
  code: string
  name: string
}

export interface Part {
  id: string
  distributorId: string
  code: string
  name: string
  partGroupId: string
  partGroupName: string
  unit: Unit
  listPrice: number
  currency: string
  vatRate: number
  priceWithVat: number
  universal: boolean
  fitModels: ModelRef[]
  active: boolean
  version: number
}

export interface LaborOperation {
  id: string
  distributorId: string
  code: string
  name: string
  defaultHours: number
  hoursByModel: Record<string, number>
  hoursForModel?: number | null
  active: boolean
  version: number
}

export interface LaborRate {
  id: string
  distributorId: string
  dealerId?: string | null
  dealerName?: string | null
  hourlyRate: number
  currency: string
  validFrom: string
}

export interface LaborQuote {
  operationId: string
  operationName: string
  model: ModelRef
  hours: number
  hourlyRate: number
  dealerSpecificRate: boolean
  rateValidFrom: string
  netAmount: number
  currency: string
}

export interface WarrantyRule {
  id: string
  modelId: string
  partGroupId?: string | null
  partGroupName?: string | null
  months: number
  maxKm?: number | null
  version: number
}

export interface WarrantyDecision {
  covered: boolean
  reason: 'COVERED' | 'TIME_EXPIRED' | 'KM_EXCEEDED' | 'NO_RULE'
  expiresOn?: string | null
  maxKm?: number | null
  appliedRuleId?: string | null
  partGroupSpecific: boolean
}

export interface Policy {
  distributorId: string
  preApprovalRequired: boolean
  photoPolicy: PhotoPolicy
  laborVatRate: number
  claimSubmissionDays: number
  version: number
}
