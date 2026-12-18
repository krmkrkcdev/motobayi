export type WorkOrderStatus =
  | 'RECEIVED' | 'DIAGNOSIS' | 'AWAITING_CUSTOMER_APPROVAL' | 'WAITING_PARTS' | 'IN_PROGRESS'
  | 'COMPLETED' | 'DELIVERED' | 'CANCELLED'
export type Payer = 'CUSTOMER' | 'WARRANTY' | 'DEALER'
export type LineType = 'LABOR' | 'PART'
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
  version: number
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
