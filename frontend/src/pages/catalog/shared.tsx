import { useQuery } from '@tanstack/react-query'
import { Select } from 'antd'
import { useState } from 'react'
import { can, type Me, useMe } from '../../app/me'
import { api } from '../../shared/api/http'
import type { Brand, Category, Distributor, PartGroup, Unit } from './types'

export const CATEGORY_LABELS: Record<Category, string> = {
  SCOOTER: 'Scooter',
  CUB: 'Cub',
  NAKED: 'Naked',
  ENDURO: 'Enduro',
  ADVENTURE: 'Adventure',
  TOURING: 'Touring',
  CARGO: 'Kargo',
  ELECTRIC: 'Elektrikli',
}

export const UNIT_LABELS: Record<Unit, string> = { ADET: 'Adet', SET: 'Set', LITRE: 'Litre', METRE: 'Metre' }

const tl = new Intl.NumberFormat('tr-TR', { style: 'currency', currency: 'TRY' })
export const formatMoney = (amount?: number | null) => (amount == null ? '' : tl.format(amount))
export const formatHours = (hours?: number | null) => (hours == null ? '' : `${hours.toLocaleString('tr-TR')} saat`)
export const formatDate = (iso?: string | null) => (iso ? new Date(`${iso}T00:00:00`).toLocaleDateString('tr-TR') : '')

/**
 * Katalogu yalnızca sahibi olan distribütör değiştirir. Sayfa yetkisi (EDIT) tek başına yetmez:
 * platform yöneticisi ve bayi düzenleme düğmelerini görmez. Backend aynı kuralı ayrıca uygular.
 */
export function canEditCatalog(me: Me | undefined, page: string) {
  return can(me, page, 'EDIT') && me?.organization.type === 'DISTRIBUTOR'
}

export function useDistributors() {
  return useQuery({ queryKey: ['catalog', 'distributors'], queryFn: () => api.get<Distributor[]>('/api/v1/catalog/distributors') })
}

/**
 * Hangi distribütörün kataloğu? Distribütör kullanıcısı için kendisi; tek distribütörlü bayi için o;
 * birden fazla seçenek varsa ekranda seçici gösterilir. {@code required=false} ise "tümü" de seçilebilir.
 */
export function useDistributorChoice(required: boolean) {
  const me = useMe()
  const distributors = useDistributors()
  const [chosen, setChosen] = useState<string>()
  const own = me.data?.organization.type === 'DISTRIBUTOR' ? me.data.organization.id : undefined
  const list = distributors.data ?? []
  const fallback = required ? list[0]?.id : undefined
  const distributorId = own ?? chosen ?? fallback
  const selector =
    !own && list.length > 1 ? (
      <Select
        style={{ width: 260 }}
        placeholder="Tüm distribütörler"
        allowClear={!required}
        value={distributorId}
        onChange={setChosen}
        options={list.map((d) => ({ value: d.id, label: d.name }))}
      />
    ) : null
  return { distributorId, selector, ready: !!distributors.data && (!required || !!distributorId) }
}

export function useBrands(distributorId?: string) {
  const qs = distributorId ? `?distributorId=${distributorId}` : ''
  return useQuery({ queryKey: ['catalog', 'brands', distributorId], queryFn: () => api.get<Brand[]>(`/api/v1/catalog/brands${qs}`) })
}

export function usePartGroups(distributorId?: string) {
  const qs = distributorId ? `?distributorId=${distributorId}` : ''
  return useQuery({
    queryKey: ['catalog', 'part-groups', distributorId],
    queryFn: () => api.get<PartGroup[]>(`/api/v1/catalog/part-groups${qs}`),
  })
}

/** Modeller markaya göre gruplanmış seçenekler (Select'in options biçimi). */
export function modelOptions(brands?: Brand[]) {
  return (brands ?? []).map((b) => ({
    label: b.name,
    options: b.models.map((m) => ({ value: m.id, label: m.name })),
  }))
}
