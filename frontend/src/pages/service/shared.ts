import { useQuery } from '@tanstack/react-query'
import { api } from '../../shared/api/http'
import type { Payer, VehicleModel, WorkOrderStatus } from './types'

export const STATUS: Record<WorkOrderStatus, { label: string; color: string }> = {
  RECEIVED: { label: 'Kabul edildi', color: 'default' },
  DIAGNOSIS: { label: 'Teşhis', color: 'blue' },
  AWAITING_CUSTOMER_APPROVAL: { label: 'Müşteri onayı bekliyor', color: 'gold' },
  WAITING_PARTS: { label: 'Parça bekliyor', color: 'orange' },
  IN_PROGRESS: { label: 'İşlemde', color: 'processing' },
  COMPLETED: { label: 'Tamamlandı', color: 'green' },
  DELIVERED: { label: 'Teslim edildi', color: 'success' },
  CANCELLED: { label: 'İptal', color: 'default' },
}

export const OPEN_STATUSES: WorkOrderStatus[] = ['RECEIVED', 'DIAGNOSIS', 'AWAITING_CUSTOMER_APPROVAL', 'WAITING_PARTS', 'IN_PROGRESS']

export const PAYER: Record<Payer, { label: string; color: string; hint: string }> = {
  CUSTOMER: { label: 'Müşteri', color: 'blue', hint: 'Müşteriye faturalanır' },
  WARRANTY: { label: 'Garanti', color: 'purple', hint: 'Distribütöre garanti başvurusu olarak gider' },
  DEALER: { label: 'Bayi', color: 'default', hint: 'Bayinin kendi gideri (ikram, iç iş)' },
}

/** Durum çizelgesindeki adım: parça bekleme isteğe bağlı olduğu için işlemle aynı adımda gösterilir. */
export function stepOf(status: WorkOrderStatus): number {
  switch (status) {
    case 'RECEIVED': return 0
    case 'DIAGNOSIS': return 1
    case 'AWAITING_CUSTOMER_APPROVAL': return 2
    case 'WAITING_PARTS':
    case 'IN_PROGRESS': return 3
    case 'COMPLETED': return 4
    default: return 5
  }
}

export const formatKm = (km?: number | null) => (km == null ? '' : `${km.toLocaleString('tr-TR')} km`)

export function useVehicleModels() {
  return useQuery({
    queryKey: ['service', 'vehicle-models'],
    queryFn: () => api.get<VehicleModel[]>('/api/v1/service/vehicle-models'),
    staleTime: 5 * 60_000,
  })
}
