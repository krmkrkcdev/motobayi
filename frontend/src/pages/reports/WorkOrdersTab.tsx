import { useQuery } from '@tanstack/react-query'
import { Card, Col, Row, Table, Tag, Typography } from 'antd'
import { Link } from 'react-router-dom'
import { Bar, BarChart, CartesianGrid, Cell, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts'
import { api } from '../../shared/api/http'
import { OPEN_STATUSES, STATUS } from '../service/shared'
import type { WorkOrderStatus } from '../service/types'
import { formatDateTime } from '../inventory/shared'
import { ChartCard, Kpi } from './chart'
import { COLORS, axisProps, formatDays } from './format'
import type { WorkOrdersReport } from './types'

/** Yaşa göre renk: 3 güne kadar normal, 7 güne kadar dikkat, sonrası gecikme. */
const ageColor = (days: number) => (days > 7 ? COLORS.bad : days > 3 ? COLORS.accent : COLORS.primary)

export function WorkOrdersTab() {
  const report = useQuery({
    queryKey: ['reports', 'work-orders'],
    queryFn: () => api.get<WorkOrdersReport>('/api/v1/reports/work-orders'),
    refetchInterval: 60_000,
  })
  const r = report.data
  // Akış sırasıyla, olmayan durumlar sıfırla: darboğaz hangi adımda görülsün.
  const byStatus = OPEN_STATUSES.map((s) => {
    const row = r?.byStatus.find((x) => x.status === s)
    return { status: s, label: STATUS[s].label, count: row?.count ?? 0, avgAgeDays: row?.avgAgeDays ?? 0 }
  })
  const oldestAge = r?.oldest[0]?.ageDays ?? 0

  return (
    <Row gutter={[16, 16]}>
      <Col xs={12} md={6}><Kpi title="Açık iş emri" value={r?.open ?? '–'} hint="Tamamlanmamış, iptal edilmemiş" /></Col>
      <Col xs={12} md={6}><Kpi title="Ortalama yaş" value={r ? formatDays(r.avgAgeDays) : '–'} hint="Açılıştan bugüne" /></Col>
      <Col xs={12} md={6}>
        <Kpi title="En eski" value={r ? formatDays(oldestAge) : '–'} tone={oldestAge > 7 ? 'bad' : undefined} hint={r?.oldest[0]?.number} />
      </Col>
      <Col xs={12} md={6}>
        <Kpi title="7 günden eski" value={r?.oldest.filter((o) => o.ageDays > 7).length ?? '–'} hint="En eski 10 içinde" />
      </Col>

      <Col xs={24} lg={14}>
        <ChartCard title="Duruma göre" empty={r?.open === 0}>
          <ResponsiveContainer>
            <BarChart data={byStatus} layout="vertical" margin={{ left: 24, right: 24 }}>
              <CartesianGrid horizontal={false} stroke={COLORS.grid} />
              <XAxis type="number" allowDecimals={false} {...axisProps} />
              <YAxis type="category" dataKey="label" width={170} {...axisProps} />
              <Tooltip formatter={(v, _n, p) => [`${v} iş emri · ort. ${formatDays(p.payload.avgAgeDays)}`, '']} />
              <Bar dataKey="count" radius={[0, 4, 4, 0]} barSize={18}>
                {byStatus.map((s) => <Cell key={s.status} fill={ageColor(s.avgAgeDays)} />)}
              </Bar>
            </BarChart>
          </ResponsiveContainer>
        </ChartCard>
        <Typography.Text type="secondary" style={{ fontSize: 12 }}>
          Çubuk rengi o durumdaki ortalama yaş: mavi 3 güne kadar, turuncu 7 güne kadar, kırmızı daha eski.
        </Typography.Text>
      </Col>
      <Col xs={24} lg={10}>
        <Card size="small" title="Bayilere göre" styles={{ body: { padding: 0 } }}>
          <Table size="small" rowKey="organizationId" pagination={false} dataSource={r?.byDealer} loading={report.isLoading}
            scroll={{ y: 252 }}
            columns={[
              { title: 'Bayi', dataIndex: 'organizationName' },
              { title: 'Açık', dataIndex: 'count', align: 'right', width: 80 },
            ]} />
        </Card>
      </Col>
      <Col span={24}>
        <Card size="small" title="En eski açık iş emirleri" styles={{ body: { padding: 0 } }}>
          <Table size="small" rowKey="id" pagination={false} dataSource={r?.oldest} loading={report.isLoading}
            columns={[
              { title: 'No', dataIndex: 'number', render: (n, w) => <Link to={`/service/work-orders/${w.id}`}>{n}</Link> },
              { title: 'Bayi', dataIndex: 'dealerName' },
              { title: 'Durum', dataIndex: 'status', render: (s: WorkOrderStatus) => <Tag color={STATUS[s]?.color}>{STATUS[s]?.label ?? s}</Tag> },
              { title: 'Açılış', dataIndex: 'createdAt', render: formatDateTime },
              {
                title: 'Yaş', dataIndex: 'ageDays', align: 'right',
                render: (d: number) => <span style={{ color: ageColor(d), fontWeight: 600 }}>{formatDays(d)}</span>,
              },
            ]} />
        </Card>
      </Col>
    </Row>
  )
}
