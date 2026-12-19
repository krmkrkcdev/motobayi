import { useQuery } from '@tanstack/react-query'
import { Card, Space, Table, Tag, Typography } from 'antd'
import { Link } from 'react-router-dom'
import { api } from '../../shared/api/http'
import { formatHours } from '../catalog/shared'
import { formatDateTime } from '../inventory/shared'
import { formatKm } from './shared'
import type { HistoryEntry } from './types'

/**
 * Aracın servis geçmişi: markanın ağındaki tüm bayilerde yapılan işler. Fiyat ve müşteri bilgisi yok;
 * başka bayinin kaydına bağlantı verilmez (o iş emrini göremezsiniz).
 */
export function ServiceHistoryCard({ vehicleId, currentWorkOrderId }: { vehicleId: string; currentWorkOrderId: string }) {
  const history = useQuery({
    queryKey: ['service', 'vehicle-history', vehicleId],
    queryFn: () => api.get<HistoryEntry[]>(`/api/v1/service/vehicles/${vehicleId}/history`),
  })
  const rows = (history.data ?? []).filter((h) => h.workOrderId !== currentWorkOrderId)
  return (
    <Card title="Servis geçmişi" extra={<Typography.Text type="secondary">Markanın tüm bayileri · fiyatsız özet</Typography.Text>}>
      <Table<HistoryEntry>
        rowKey="number"
        size="small"
        loading={history.isLoading}
        dataSource={rows}
        pagination={rows.length > 10 ? { pageSize: 10 } : false}
        locale={{ emptyText: 'Bu aracın kapanmış servis kaydı yok' }}
        expandable={{
          expandedRowRender: (h) => (
            <Space direction="vertical" size={2}>
              {h.lines.map((l, i) => (
                <span key={i}>
                  {l.type === 'LABOR' ? <Tag color="cyan">İşçilik</Tag> : <Tag color="geekblue">Parça</Tag>}
                  <Typography.Text code>{l.code}</Typography.Text> {l.name}{' '}
                  <Typography.Text type="secondary">× {l.type === 'LABOR' ? formatHours(l.quantity) : l.quantity}</Typography.Text>
                  {l.warranty && <Tag color="purple" style={{ marginLeft: 8 }}>Garanti</Tag>}
                </span>
              ))}
            </Space>
          ),
        }}
        columns={[
          { title: 'Tarih', dataIndex: 'closedAt', width: 170, render: (d: string | null, h) => formatDateTime(d ?? h.createdAt) },
          { title: 'Km', dataIndex: 'km', width: 110, align: 'right', render: formatKm },
          {
            title: 'İş emri',
            dataIndex: 'number',
            width: 170,
            render: (n: string, h) => (h.workOrderId
              ? <Link to={`/service/work-orders/${h.workOrderId}`}><Typography.Text code>{n}</Typography.Text></Link>
              : <Typography.Text code>{n}</Typography.Text>),
          },
          { title: 'Bayi', dataIndex: 'dealerName', width: 200, render: (d: string, h) => <>{d} {h.ownDealer && <Tag>Siz</Tag>}</> },
          { title: 'Şikâyet', dataIndex: 'complaint' },
          {
            title: 'Garanti',
            width: 90,
            render: (_, h) => h.lines.some((l) => l.warranty) && <Tag color="purple">Var</Tag>,
          },
        ]}
      />
    </Card>
  )
}
