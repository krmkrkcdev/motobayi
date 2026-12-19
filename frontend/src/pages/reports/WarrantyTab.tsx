import { useQuery } from '@tanstack/react-query'
import { Card, Col, Progress, Row, Space, Table } from 'antd'
import { useState } from 'react'
import { Bar, CartesianGrid, ComposedChart, Legend, Line, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts'
import { api } from '../../shared/api/http'
import { formatMoney } from '../catalog/shared'
import { ChartCard, Kpi } from './chart'
import { COLORS, axisProps, fillMonths, formatCompact, formatDays, formatPercent, monthLabel } from './format'
import { FreshnessNote, PeriodPicker } from './controls'
import type { WarrantyReport } from './types'

export function WarrantyTab() {
  const [months, setMonths] = useState(12)
  const report = useQuery({
    queryKey: ['reports', 'warranty', months],
    queryFn: () => api.get<WarrantyReport>(`/api/v1/reports/warranty?months=${months}`),
  })
  const r = report.data
  const series = fillMonths(r?.byMonth ?? [], months, (month) => ({
    month, claims: 0, approved: 0, partiallyApproved: 0, rejected: 0, claimedNet: 0, approvedNet: 0, avgDecisionDays: null,
  })).map((m) => ({ ...m, label: monthLabel(m.month), rate: m.claimedNet ? m.approvedNet / m.claimedNet : null }))

  return (
    <Row gutter={[16, 16]}>
      <Col span={24}>
        <Space style={{ width: '100%', justifyContent: 'space-between' }} wrap>
          <PeriodPicker months={months} onChange={setMonths} />
          <FreshnessNote freshness={r?.freshness} />
        </Space>
      </Col>
      <Col xs={12} md={6}><Kpi title="Sonuçlanan başvuru" value={r?.decided ?? '–'} hint={`Son ${months} ay`} /></Col>
      <Col xs={12} md={6}>
        <Kpi title="Onay oranı (tutar)" value={r ? formatPercent(r.approvalRate) : '–'} tone={r && r.approvalRate >= 0.8 ? 'good' : undefined}
          hint={r && `${formatMoney(r.approvedNet)} / ${formatMoney(r.claimedNet)}`} />
      </Col>
      <Col xs={12} md={6}>
        <Kpi title="Red oranı (adet)" value={r ? formatPercent(r.rejectionRate) : '–'} tone={r && r.rejectionRate > 0.2 ? 'bad' : undefined}
          hint="Tamamen reddedilen başvuru" />
      </Col>
      <Col xs={12} md={6}>
        <Kpi title="Karar bekleyen" value={r ? r.pending.submitted + r.pending.infoRequested : '–'}
          hint={r && `${r.pending.infoRequested} ek bilgi · ort. ${formatDays(r.pending.avgWaitingDays)}`} />
      </Col>

      <Col span={24}>
        <ChartCard title="Aylık talep ve onay (net tutar)" empty={r?.decided === 0}>
          <ResponsiveContainer>
            <ComposedChart data={series} margin={{ top: 12, right: 8 }}>
              <CartesianGrid vertical={false} stroke={COLORS.grid} />
              <XAxis dataKey="label" {...axisProps} />
              <YAxis yAxisId="tl" tickFormatter={formatCompact} {...axisProps} />
              <YAxis yAxisId="rate" orientation="right" domain={[0, 1]} tickFormatter={formatPercent} {...axisProps} />
              <Tooltip formatter={(v, name) => [name === 'Onay oranı' ? formatPercent(Number(v)) : formatMoney(Number(v)), name]} />
              <Legend iconType="circle" wrapperStyle={{ fontSize: 12 }} />
              <Bar yAxisId="tl" dataKey="claimedNet" name="Talep" fill={COLORS.primarySoft} radius={[4, 4, 0, 0]} />
              <Bar yAxisId="tl" dataKey="approvedNet" name="Onay" fill={COLORS.primary} radius={[4, 4, 0, 0]} />
              <Line yAxisId="rate" dataKey="rate" name="Onay oranı" stroke={COLORS.accent} strokeWidth={2} dot={{ r: 3 }} connectNulls={false} />
            </ComposedChart>
          </ResponsiveContainer>
        </ChartCard>
      </Col>
      <Col span={24}>
        <Card size="small" title="Bayilere göre" styles={{ body: { padding: 0 } }}>
          <Table size="small" rowKey="dealerId" pagination={false} dataSource={r?.byDealer} loading={report.isLoading}
            columns={[
              { title: 'Bayi', dataIndex: 'dealerName' },
              { title: 'Başvuru', dataIndex: 'claims', align: 'right', width: 90 },
              { title: 'Red', dataIndex: 'rejected', align: 'right', width: 70 },
              { title: 'Talep', dataIndex: 'claimedNet', align: 'right', render: formatMoney },
              { title: 'Onay', dataIndex: 'approvedNet', align: 'right', render: formatMoney },
              {
                title: 'Onay oranı', key: 'rate', width: 200,
                render: (_, d) => {
                  const rate = d.claimedNet ? d.approvedNet / d.claimedNet : 0
                  return <Progress percent={Math.round(rate * 1000) / 10} size="small"
                    strokeColor={rate >= 0.8 ? COLORS.good : rate >= 0.5 ? COLORS.accent : COLORS.bad} />
                },
              },
            ]} />
        </Card>
      </Col>
    </Row>
  )
}
