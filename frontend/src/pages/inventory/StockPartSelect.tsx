import { useQuery } from '@tanstack/react-query'
import { Select } from 'antd'
import { useState } from 'react'
import { api, type PageResponse } from '../../shared/api/http'
import type { StockRow } from './types'

/** Bir depodaki stoktan parça seçici: arama sunucuda yapılır, yalnızca kullanılabilir adedi olanlar listelenir. */
export function StockPartSelect({ warehouseId, value, onChange }: { warehouseId?: string; value?: string; onChange?: (v: string, row?: StockRow) => void }) {
  const [q, setQ] = useState('')
  const rows = useQuery({
    enabled: !!warehouseId,
    queryKey: ['inventory', 'stock-pick', warehouseId, q],
    queryFn: () =>
      api.get<PageResponse<StockRow>>(`/api/v1/inventory/warehouses/${warehouseId}/stock?onlyInStock=true&size=30&q=${encodeURIComponent(q)}`),
  })
  const list = (rows.data?.content ?? []).filter((r) => r.available > 0)
  return (
    <Select
      showSearch
      filterOption={false}
      onSearch={setQ}
      value={value}
      placeholder="Parça kodu veya adı"
      loading={rows.isFetching}
      onChange={(v: string) => onChange?.(v, list.find((r) => r.part.id === v))}
      options={list.map((r) => ({ value: r.part.id, label: `${r.part.code} · ${r.part.name} (${r.available})` }))}
    />
  )
}
