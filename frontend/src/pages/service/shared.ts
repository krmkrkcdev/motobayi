import { useQuery } from '@tanstack/react-query'
import { api } from '../../shared/api/http'
import type { Payer, VehicleModel, WorkOrderStatus } from './types'

export const STATUS: Record<WorkOrderStatus, { label: string; color: string }> = {
  RECEIVED: { label: 'Kabul edildi', color: 'default' },
  DIAGNOSIS: { label: 'Teşhis', color: 'blue' },
  AWAITING_DISTRIBUTOR_APPROVAL: { label: 'Distribütör onayı bekliyor', color: 'purple' },
  AWAITING_CUSTOMER_APPROVAL: { label: 'Müşteri onayı bekliyor', color: 'gold' },
  WAITING_PARTS: { label: 'Parça bekliyor', color: 'orange' },
  IN_PROGRESS: { label: 'İşlemde', color: 'processing' },
  COMPLETED: { label: 'Tamamlandı', color: 'green' },
  DELIVERED: { label: 'Teslim edildi', color: 'success' },
  CANCELLED: { label: 'İptal', color: 'default' },
}

export const OPEN_STATUSES: WorkOrderStatus[] = [
  'RECEIVED', 'DIAGNOSIS', 'AWAITING_DISTRIBUTOR_APPROVAL', 'AWAITING_CUSTOMER_APPROVAL', 'WAITING_PARTS', 'IN_PROGRESS',
]

export const PAYER: Record<Payer, { label: string; color: string; hint: string }> = {
  CUSTOMER: { label: 'Müşteri', color: 'blue', hint: 'Müşteriye faturalanır' },
  WARRANTY: { label: 'Garanti', color: 'purple', hint: 'Distribütöre garanti başvurusu olarak gider' },
  DEALER: { label: 'Bayi', color: 'default', hint: 'Bayinin kendi gideri (ikram, iç iş)' },
}

/**
 * Durum çizelgesinin adımları. Distribütör onayı yalnızca o iş emri için gerekiyorsa gösterilir;
 * parça bekleme isteğe bağlı olduğu için işlemle aynı adımdadır.
 */
export function stepsOf(status: WorkOrderStatus, withDistributor: boolean): { titles: string[]; current: number } {
  const order: (WorkOrderStatus | WorkOrderStatus[])[] = [
    'RECEIVED', 'DIAGNOSIS', ...(withDistributor ? ['AWAITING_DISTRIBUTOR_APPROVAL' as const] : []),
    'AWAITING_CUSTOMER_APPROVAL', ['WAITING_PARTS', 'IN_PROGRESS'], 'COMPLETED', 'DELIVERED',
  ]
  const titles = [
    'Kabul', 'Teşhis', ...(withDistributor ? ['Distribütör onayı'] : []), 'Müşteri onayı',
    status === 'WAITING_PARTS' ? 'Parça bekliyor' : 'İşlem', 'Tamamlandı', 'Teslim',
  ]
  return { titles, current: order.findIndex((s) => (Array.isArray(s) ? s.includes(status) : s === status)) }
}

/** Marka + model adı. Model adı zaten markayla başlıyorsa (Volta + "Volta V-E3") marka yinelenmez. */
export const modelLabel = (brandName: string, name: string) =>
  (name.startsWith(brandName.split(' ')[0]) ? name : `${brandName} ${name}`)

export const formatKm = (km?: number | null) => (km == null ? '' : `${km.toLocaleString('tr-TR')} km`)

export function useVehicleModels() {
  return useQuery({
    queryKey: ['service', 'vehicle-models'],
    queryFn: () => api.get<VehicleModel[]>('/api/v1/service/vehicle-models'),
    staleTime: 5 * 60_000,
  })
}
