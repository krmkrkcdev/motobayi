/** Backend ReportService kayıtlarının karşılığı. Tutarlar KDV hariç (net). */

export interface Freshness {
  refreshedAt: string | null
}

export interface WorkOrdersReport {
  open: number
  avgAgeDays: number
  byStatus: { status: string; count: number; avgAgeDays: number; maxAgeDays: number }[]
  byDealer: { organizationId: string; organizationName: string; count: number }[]
  oldest: { id: string; number: string; dealerName: string; status: string; createdAt: string; ageDays: number }[]
}

export interface WarrantyMonth {
  month: string
  claims: number
  approved: number
  partiallyApproved: number
  rejected: number
  claimedNet: number
  approvedNet: number
  avgDecisionDays: number | null
}

export interface WarrantyReport {
  decided: number
  claimedNet: number
  approvedNet: number
  approvalRate: number
  rejectionRate: number
  pending: { submitted: number; infoRequested: number; avgWaitingDays: number }
  byMonth: WarrantyMonth[]
  byDealer: { dealerId: string; dealerName: string; claims: number; rejected: number; claimedNet: number; approvedNet: number }[]
  freshness: Freshness
}

export interface StockReport {
  value: number
  quantity: number
  criticalCount: number
  byWarehouse: { warehouseId: string; organizationName: string; code: string; name: string; parts: number; quantity: number; value: number }[]
  byGroup: { groupName: string; quantity: number; value: number }[]
  critical: { dealerId: string; dealerName: string; partCode: string; partName: string; available: number; minimum: number }[]
}

export interface TurnoverReport {
  net: number
  invoices: number
  lastMonthNet: number
  previousMonthNet: number
  byMonth: { month: string; net: number; invoices: number }[]
  top: { id: string; name: string; kind: string; net: number; invoices: number }[]
  byOrganization: boolean
  freshness: Freshness
}

export interface ServiceReport {
  workOrders: number
  avgLeadHours: number
  laborHours: number
  laborPerWorkOrder: number
  byMonth: { month: string; workOrders: number; avgLeadHours: number; laborHours: number; laborNet: number; partNet: number }[]
  byDealer: {
    dealerId: string; dealerName: string; workOrders: number; avgLeadHours: number; laborHours: number; laborNet: number; partNet: number
    warrantyNet: number
  }[]
  freshness: Freshness
}
