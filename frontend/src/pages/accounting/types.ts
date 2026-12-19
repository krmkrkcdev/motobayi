export type AccountKind = 'CUSTOMER' | 'DEALER' | 'DISTRIBUTOR' | 'SUPPLIER'
export type InvoiceType = 'SALES' | 'PURCHASE' | 'SALES_RETURN' | 'PURCHASE_RETURN'
export type InvoiceStatus = 'DRAFT' | 'ISSUED'
export type PaymentStatus = 'UNPAID' | 'PARTIAL' | 'PAID'
export type SourceType = 'MANUAL' | 'WORK_ORDER' | 'WARRANTY_CLAIM' | 'TRANSFER' | 'RETURN'
export type PaymentDirection = 'RECEIPT' | 'DISBURSEMENT'
export type PaymentMethod = 'CASH' | 'BANK_TRANSFER' | 'CARD'

export interface AccountSummary {
  id: string
  ownerId: string
  ownerName: string
  kind: AccountKind
  /** Platformdaki bir organizasyona ya da iş emri müşterisine bağlı. */
  linked: boolean
  code: string
  name: string
  taxNumber?: string
  debit: number
  credit: number
  balance: number
  overdue: number
}

/** Cari açılabilecek, platformda kayıtlı bayi ya da distribütör; accountCode doluysa carisi zaten açık. */
export interface Partner {
  organizationId: string
  kind: AccountKind
  name: string
  accountCode?: string
}

export interface StatementLine {
  id: string
  date: string
  kind: 'INVOICE' | 'PAYMENT'
  refId: string
  refNumber: string
  description: string
  debit: number
  credit: number
  balance: number
}

export interface Account {
  id: string
  ownerId: string
  ownerName: string
  kind: AccountKind
  refId?: string
  linked: boolean
  code: string
  name: string
  taxNumber?: string
  phone?: string
  email?: string
  createdAt: string
  version: number
  debit: number
  credit: number
  balance: number
  statement: StatementLine[]
}

export interface InvoiceSummary {
  id: string
  ownerId: string
  ownerName?: string
  type: InvoiceType
  status: InvoiceStatus
  number?: string
  accountId: string
  counterpartyName: string
  sourceType: SourceType
  sourceId?: string
  sourceNumber?: string
  mirror: boolean
  issueDate?: string
  dueDate?: string
  net: number
  vat: number
  gross: number
  open: number
  paymentStatus?: PaymentStatus
  overdue: boolean
  createdAt: string
}

export interface InvoiceLine {
  id: string
  code?: string
  description: string
  quantity: number
  unitPrice: number
  vatRate: number
  net: number
  vat: number
  gross: number
  returnedQuantity: number
  returnable: number
}

export interface InvoicePayment {
  paymentId: string
  number: string
  direction: PaymentDirection
  date: string
  method: PaymentMethod
  amount: number
}

export interface Invoice {
  id: string
  ownerId: string
  ownerName: string
  type: InvoiceType
  status: InvoiceStatus
  number?: string
  accountId: string
  counterpartyName: string
  counterpartyTaxNumber?: string
  counterpartyOrganizationId?: string
  sourceType: SourceType
  sourceId?: string
  sourceNumber?: string
  mirror: boolean
  counterpartInvoiceId?: string
  counterpartNumber?: string
  originalInvoiceId?: string
  originalNumber?: string
  issueDate?: string
  paymentTermDays: number
  dueDate?: string
  note?: string
  lines: InvoiceLine[]
  net: number
  vat: number
  gross: number
  paid: number
  returned: number
  open: number
  paymentStatus?: PaymentStatus
  overdue: boolean
  createdAt: string
  issuedAt?: string
  version: number
  returns: InvoiceSummary[]
  payments: InvoicePayment[]
}

export interface PaymentSummary {
  id: string
  ownerId: string
  ownerName: string
  direction: PaymentDirection
  number: string
  accountId: string
  accountName: string
  date: string
  amount: number
  allocated: number
  method: PaymentMethod
  note?: string
}

export interface Payment extends PaymentSummary {
  unallocated: number
  allocations: { invoiceId: string; invoiceNumber: string; amount: number }[]
  createdAt: string
}

export type ExportStatus = 'PENDING' | 'EXPORTED' | 'FAILED'

export interface ExportRow {
  invoiceId: string
  ownerId: string
  ownerName?: string
  invoiceNumber: string
  invoiceType?: InvoiceType
  counterpartyName?: string
  gross?: number
  status: ExportStatus
  attempts: number
  lastError?: string
  externalRef?: string
  createdAt: string
  updatedAt: string
  exportedAt?: string
}

export interface ExportOverview {
  counts: Record<ExportStatus, number>
  circuit: { state: 'CLOSED' | 'OPEN' | 'HALF_OPEN' | string; failureRate: number; bufferedCalls: number; failedCalls: number; notPermittedCalls: number }
  timeoutMs: number
  maxAttempts: number
  failureRateThreshold: number
  waitInOpenStateMs: number
  simulator?: { minLatencyMs: number; maxLatencyMs: number; errorRate: number; slowRate: number; slowLatencyMs: number; externalCalls: number }
}
