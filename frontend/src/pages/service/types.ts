export type WorkOrderStatus =
  | 'RECEIVED' | 'DIAGNOSIS' | 'AWAITING_DISTRIBUTOR_APPROVAL' | 'AWAITING_CUSTOMER_APPROVAL' | 'WAITING_PARTS' | 'IN_PROGRESS'
  | 'COMPLETED' | 'DELIVERED' | 'CANCELLED'
export type Payer = 'CUSTOMER' | 'WARRANTY' | 'DEALER'
export type LineType = 'LABOR' | 'PART'
export type PhotoPolicy = 'REQUIRED' | 'OPTIONAL' | 'NONE'
export type WorkOrderAction =
  | 'start-diagnosis' | 'request-approval' | 'customer-approval' | 'check-parts' | 'revise' | 'complete' | 'deliver' | 'cancel'

export interface VehicleModel {
  id: string
  distributorId: string
  brandName: string
  code: string
  name: string
}

export interface Vehicle {
  id: string
  vin: string
  plate: string | null
  model: VehicleModel
  warrantyStart: string
  lastKm: number
  version: number
}

export interface Customer {
  id: string
  fullName: string
  phone: string
  email: string | null
  version: number
}

export interface WorkOrderLine {
  id: string
  type: LineType
  itemId: string
  code: string
  name: string
  quantity: number
  unitPrice: number
  vatRate: number
  payer: Payer
  net: number
  vat: number
  /** Yalnızca parça satırında: stokta ayrıldı mı. */
  reserved: boolean | null
  /** FIFO maliyeti; yalnızca bayiye ve iş emri tamamlanınca. */
  cost: number | null
}

export interface Amounts {
  labor: number
  parts: number
  vat: number
  gross: number
}

export interface WorkOrder {
  id: string
  number: string
  status: WorkOrderStatus
  dealerId: string
  dealerName: string | null
  warehouseId: string
  vehicle: Vehicle
  /** Distribütör kullanıcısı için null (kişisel veri). */
  customer: Customer | null
  km: number
  complaint: string
  diagnosis: string | null
  customerApprovedBy: string | null
  customerApprovedAt: string | null
  cancelReason: string | null
  createdAt: string
  closedAt: string | null
  lines: WorkOrderLine[]
  totalsByPayer: Partial<Record<Payer, Amounts>>
  total: Amounts
  partsCost: number | null
  /** İş emri açılırken distribütör politikasından kopyalanan kurallar. */
  rules: { preApprovalRequired: boolean; photoPolicy: PhotoPolicy }
  /** Ön onay açık ve garanti satırı var: onaya gönderilince önce distribütöre gider. */
  needsDistributorApproval: boolean
  /** Distribütörün son kararı (red ise not, gerekçedir). */
  distributorReview: { approved: boolean; reviewerName: string | null; note: string | null; at: string } | null
  version: number
}

export interface Photo {
  id: string
  contentType: string
  sizeBytes: number
  caption: string | null
  uploadedByName: string | null
  uploadedAt: string
  /** Depodan doğrudan indirme adresi; imzalı ve kısa süreli (10 dk). */
  url: string
}

/** Servis geçmişi: fiyat ve müşteri yok. workOrderId yalnızca kendi bayisinin kaydında dolu. */
export interface HistoryEntry {
  workOrderId: string | null
  number: string
  dealerName: string
  ownDealer: boolean
  createdAt: string
  closedAt: string | null
  km: number
  complaint: string
  lines: { type: LineType; code: string; name: string; quantity: number; warranty: boolean }[]
}

export interface WorkOrderSummary {
  id: string
  number: string
  status: WorkOrderStatus
  dealerId: string
  dealerName: string | null
  vin: string
  plate: string | null
  modelId: string
  customerName: string | null
  km: number
  grossTotal: number
  createdAt: string
}
