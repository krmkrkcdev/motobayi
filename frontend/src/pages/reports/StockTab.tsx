import { useQuery } from '@tanstack/react-query'
import { Card, Col, Progress, Row, Table, Typography } from 'antd'
import { Bar, BarChart, CartesianGrid, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts'
import { api } from '../../shared/api/http'
import { formatMoney } from '../catalog/shared'
import { formatQty } from '../inventory/shared'
import { ChartCard, Kpi } from './chart'
import { COLORS, axisProps, formatCompact } from './format'
import type { StockReport } from './types'

export function StockTab() {
  const report = useQuery({ queryKey: ['reports', 'stock'], queryFn: () => api.get<StockReport>('/api/v1/reports/stock') })
  const r = report.data

  return (
    <Row gutter={[16, 16]}>
      <Col xs={12} md={6}><Kpi title="Stok değeri (FIFO)" value={r ? formatMoney(r.value) : '–'} hint="Kalan lot × lot maliyeti" /></Col>
      <Col xs={12} md={6}><Kpi title="Adet" value={r ? formatQty(r.quantity) : '–'} hint={`${r?.byWarehouse.length ?? 0} depo`} /></Col>
      <Col xs={12} md={6}>
        <Kpi title="Kritik stok" value={r?.criticalCount ?? '–'} tone={r && r.criticalCount > 0 ? 'bad' : 'good'} hint="Minimum seviyenin altında" />
      </Col>
      <Col xs={12} md={6}>
        <Kpi title="En değerli depo" value={r?.byWarehouse[0] ? formatMoney(r.byWarehouse[0].value) : '–'}
          hint={r?.byWarehouse[0] && `${r.byWarehouse[0].organizationName} · ${r.byWarehouse[0].name}`} />
      </Col>

      <Col xs={24} lg={12}>
        <ChartCard title="Parça grubuna göre değer" empty={r?.byGroup.length === 0}>
          <ResponsiveContainer>
            <BarChart data={r?.byGroup} layout="vertical" margin={{ left: 16, right: 24 }}>
              <CartesianGrid horizontal={false} stroke={COLORS.grid} />
              <XAxis type="number" tickFormatter={formatCompact} {...axisProps} />
              <YAxis type="category" dataKey="groupName" width={130} {...axisProps} />
              <Tooltip formatter={(v) => [formatMoney(Number(v)), 'Değer']} />
              <Bar dataKey="value" fill={COLORS.primary} radius={[0, 4, 4, 0]} barSize={14} />
            </BarChart>
          </ResponsiveContainer>
        </ChartCard>
      </Col>
      <Col xs={24} lg={12}>
        <Card size="small" title="Depolar" styles={{ body: { padding: 0, height: 300, overflow: 'auto' } }}>
          <Table size="small" rowKey="warehouseId" pagination={false} dataSource={r?.byWarehouse} loading={report.isLoading}
            columns={[
              { title: 'Depo', key: 'name', render: (_, w) => <><div>{w.name}</div><Typography.Text type="secondary" style={{ fontSize: 12 }}>{w.organizationName}</Typography.Text></> },
              { title: 'Parça', dataIndex: 'parts', align: 'right', width: 70 },
              { title: 'Adet', dataIndex: 'quantity', align: 'right', width: 80, render: formatQty },
              { title: 'Değer', dataIndex: 'value', align: 'right', render: formatMoney },
            ]} />
        </Card>
      </Col>
      <Col span={24}>
        <Card size="small" title="Kritik stok" styles={{ body: { padding: 0 } }}>
          <Table size="small" rowKey={(c) => `${c.dealerId}-${c.partCode}`} dataSource={r?.critical} loading={report.isLoading}
            pagination={{ pageSize: 10, hideOnSinglePage: true }}
            locale={{ emptyText: 'Minimum seviyenin altında parça yok' }}
            columns={[
              { title: 'Bayi', dataIndex: 'dealerName' },
              { title: 'Kod', dataIndex: 'partCode', width: 190, render: (c: string) => <span style={{ whiteSpace: 'nowrap' }}>{c}</span> },
              { title: 'Parça', dataIndex: 'partName' },
              { title: 'Kullanılabilir', dataIndex: 'available', align: 'right', width: 110, render: formatQty },
              { title: 'Minimum', dataIndex: 'minimum', align: 'right', width: 90, render: formatQty },
              {
                title: 'Doluluk', key: 'fill', width: 180,
                render: (_, c) => <Progress size="small" percent={Math.round((c.available / c.minimum) * 100)}
                  strokeColor={c.available === 0 ? COLORS.bad : COLORS.accent} />,
              },
            ]} />
        </Card>
      </Col>
    </Row>
  )
}
