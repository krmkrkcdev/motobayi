import { useQuery } from '@tanstack/react-query'
import { api } from '../../shared/api/http'
import type { MovementType, TransferStatus, Warehouse } from './types'

export const MOVEMENT_LABELS: Record<MovementType, { label: string; color: string }> = {
  OPENING: { label: 'Açılış', color: 'default' },
  RECEIPT: { label: 'Mal kabul', color: 'green' },
  TRANSFER_OUT: { label: 'Transfer çıkış', color: 'orange' },
  TRANSFER_IN: { label: 'Transfer giriş', color: 'blue' },
  TRANSFER_RETURN: { label: 'İptal iadesi', color: 'purple' },
  WORK_ORDER_ISSUE: { label: 'İş emri çıkışı', color: 'red' },
}

export const TRANSFER_STATUS: Record<TransferStatus, { label: string; color: string }> = {
  COMPLETED: { label: 'Tamamlandı', color: 'green' },
  IN_TRANSIT: { label: 'Yolda', color: 'gold' },
  RECEIVED: { label: 'Teslim alındı', color: 'green' },
  CANCELLED: { label: 'İptal', color: 'default' },
}

export const formatDateTime = (iso?: string | null) => (iso ? new Date(iso).toLocaleString('tr-TR') : '')
/** Listelerde saniyesiz: sütun dar kalsın. */
export const formatDateMinute = (iso?: string | null) =>
  (iso ? new Date(iso).toLocaleString('tr-TR', { dateStyle: 'short', timeStyle: 'short' }) : '')
/** Zaman damgasının yalnızca günü (formatDate ise saatsiz yyyy-aa-gg tarihler içindir). */
export const formatDay = (iso?: string | null) => (iso ? new Date(iso).toLocaleDateString('tr-TR', { dateStyle: 'short' }) : '')
export const formatQty = (n?: number | null) => (n == null ? '' : n.toLocaleString('tr-TR'))

export function useWarehouses(transferTargets = false) {
  return useQuery({
    queryKey: ['inventory', 'warehouses', transferTargets],
    queryFn: () => api.get<Warehouse[]>(`/api/v1/inventory/warehouses?transferTargets=${transferTargets}`),
  })
}

/** Depolar organizasyona göre gruplanmış (Select'in options biçimi). */
export function warehouseOptions(list: Warehouse[] | undefined, exclude?: string) {
  const groups = new Map<string, { label: string; options: { value: string; label: string }[] }>()
  for (const w of list ?? []) {
    if (w.id === exclude) continue
    const g = groups.get(w.organizationId) ?? { label: w.organizationName, options: [] }
    // Listede grup başlığı organizasyonu gösterir; seçildikten sonra kutuda da görünsün diye etikette tam ad var.
    g.options.push({ value: w.id, label: `${w.organizationName} · ${w.name}${w.central ? ' (merkez)' : ''}` })
    groups.set(w.organizationId, g)
  }
  return [...groups.values()]
}
