import { useMutation, useQueryClient } from '@tanstack/react-query'
import { App, Button, Segmented, Space, Typography } from 'antd'
import { ReloadOutlined } from '@ant-design/icons'
import { useMe } from '../../app/me'
import { api } from '../../shared/api/http'
import { useApiError } from '../../shared/ui/useApiError'
import { formatDateTime } from '../inventory/shared'
import type { Freshness } from './types'

/** Sekmeler arası ortak: dönem seçimi (ay) ve verinin ne zamana ait olduğu. */
export function PeriodPicker({ months, onChange }: { months: number; onChange: (m: number) => void }) {
  return (
    <Segmented<number> size="small" value={months} onChange={onChange}
      options={[{ label: '6 ay', value: 6 }, { label: '12 ay', value: 12 }, { label: '24 ay', value: 24 }]} />
  )
}

export function FreshnessNote({ freshness }: { freshness?: Freshness }) {
  const me = useMe()
  const platform = me.data?.organization.type === 'PLATFORM'
  const queryClient = useQueryClient()
  const showError = useApiError()
  const { message } = App.useApp()
  const refresh = useMutation({
    mutationFn: () => api.post<{ refreshed: boolean }>('/api/v1/reports/refresh', {}),
    onSuccess: (r) => {
      message.success(r.refreshed ? 'Raporlar yenilendi' : 'Başka bir yenileme sürüyor')
      queryClient.invalidateQueries({ queryKey: ['reports'] })
    },
    onError: showError,
  })
  return (
    <Space size="small">
      <Typography.Text type="secondary" style={{ fontSize: 12 }}>
        {freshness?.refreshedAt ? `Veriler ${formatDateTime(freshness.refreshedAt)} itibarıyla · 5 dakikada bir yenilenir` : 'Henüz yenilenmedi'}
      </Typography.Text>
      {platform && (
        <Button size="small" icon={<ReloadOutlined />} loading={refresh.isPending} onClick={() => refresh.mutate()}>Şimdi yenile</Button>
      )}
    </Space>
  )
}
