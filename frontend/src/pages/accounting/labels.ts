import type {
  AccountKind, InvoiceStatus, InvoiceType, PaymentDirection, PaymentMethod, PaymentStatus, SourceType,
} from './types'

export const ACCOUNT_KIND: Record<AccountKind, { label: string; color: string }> = {
  CUSTOMER: { label: 'Müşteri', color: 'cyan' },
  DEALER: { label: 'Bayi', color: 'green' },
  DISTRIBUTOR: { label: 'Distribütör', color: 'blue' },
  SUPPLIER: { label: 'Tedarikçi', color: 'purple' },
}

export const INVOICE_TYPE: Record<InvoiceType, { label: string; color: string }> = {
  SALES: { label: 'Satış', color: 'green' },
  PURCHASE: { label: 'Alış', color: 'blue' },
  SALES_RETURN: { label: 'Satış iadesi', color: 'orange' },
  PURCHASE_RETURN: { label: 'Alış iadesi', color: 'gold' },
}

export const INVOICE_STATUS: Record<InvoiceStatus, { label: string; color: string }> = {
  DRAFT: { label: 'Taslak', color: 'default' },
  ISSUED: { label: 'Kesildi', color: 'processing' },
}

export const PAYMENT_STATUS: Record<PaymentStatus, { label: string; color: string }> = {
  UNPAID: { label: 'Ödenmedi', color: 'red' },
  PARTIAL: { label: 'Kısmen ödendi', color: 'gold' },
  PAID: { label: 'Ödendi', color: 'green' },
}

export const SOURCE: Record<SourceType, string> = {
  MANUAL: 'Elle',
  WORK_ORDER: 'İş emri',
  WARRANTY_CLAIM: 'Garanti başvurusu',
  TRANSFER: 'Stok transferi',
  RETURN: 'İade',
}

export const DIRECTION: Record<PaymentDirection, { label: string; color: string }> = {
  RECEIPT: { label: 'Tahsilat', color: 'green' },
  DISBURSEMENT: { label: 'Ödeme', color: 'volcano' },
}

export const METHOD: Record<PaymentMethod, string> = { CASH: 'Nakit', BANK_TRANSFER: 'Havale/EFT', CARD: 'Kredi kartı' }
