export interface Warehouse {
  id: string
  organizationId: string
  organizationName: string
  code: string
  name: string
  central: boolean
  active: boolean
}

export interface PartRef {
  id: string
  code: string
  name: string
  unit: string
  listPrice: number
}

export interface StockRow {
  part: PartRef
  onHand: number
  reserved: number
  available: number
  /** Açık FIFO lotlarının değeri; maliyeti görme yetkisi yoksa null. */
  value: number | null
  minimum: number | null
  organizationTotal: number | null
  belowMinimum: boolean
}

export interface CriticalRow {
  part: PartRef
  minimum: number
  onHand: number
  shortage: number
}

export type MovementType = 'OPENING' | 'RECEIPT' | 'TRANSFER_OUT' | 'TRANSFER_IN' | 'TRANSFER_RETURN' | 'WORK_ORDER_ISSUE'

export interface Movement {
  id: string
  partId: string
  type: MovementType
  quantity: number
  totalCost: number | null
  occurredAt: string
  referenceType: string | null
  referenceNo: string | null
}

export type TransferStatus = 'COMPLETED' | 'IN_TRANSIT' | 'RECEIVED' | 'CANCELLED'

export interface TransferLine {
  lineNo: number
  part: PartRef | null
  quantity: number
  unitPrice: number | null
  cost: number | null
}

export interface Transfer {
  id: string
  number: string
  status: TransferStatus
  interOrganization: boolean
  fromWarehouseId: string
  fromWarehouseName: string
  fromOrganizationId: string
  fromOrganizationName: string
  toWarehouseId: string
  toWarehouseName: string
  toOrganizationId: string
  toOrganizationName: string
  note: string | null
  createdAt: string
  closedAt: string | null
  totalPrice: number | null
  version: number
  lines: TransferLine[]
}
