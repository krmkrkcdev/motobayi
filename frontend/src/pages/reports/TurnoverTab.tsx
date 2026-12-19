import { ArrowDownOutlined, ArrowUpOutlined } from '@ant-design/icons'
import { useQuery } from '@tanstack/react-query'
import { Card, Col, Row, Space, Table, Tag } from 'antd'
import { useState } from 'react'
import { Area, AreaChart, CartesianGrid, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts'
import { api } from '../../shared/api/http'
import { formatMoney } from '../catalog/shared'
import { ChartCard, Kpi } from './chart'
import { COLORS, axisProps, fillMonths, formatCompact, formatPercent, monthLabel } from './format'
import { FreshnessNote, PeriodPicker } from './controls'
import type { TurnoverReport } from './types'

const KIND: Record<string, string> = {
  CUSTOMER: 'Müşteri', DEALER: 'Bayi', DISTRIBUTOR: 'Distribütör', SUPPLIER: 'Tedarikçi', PLATFORM: 'Platform',
}

export function TurnoverTab() {
  const [months, setMonths] = useState(12)
  const report = useQuery({
    queryKey: ['reports', 'turnover', months],
    queryFn: () => api.get<TurnoverReport>(`/api/v1/reports/turnover?months=${months}`),
  })
  const r = report.data
  const series = fillMonths(r?.byMonth ?? [], months, (month) => ({ month, net: 0, invoices: 0 }))
    .map((m) => ({ ...m, label: monthLabel(m.month) }))
  const change = r && r.previousMonthNet ? (r.lastMonthNet - r.previousMonthNet) / r.previousMonthNet : null

  return (
    <Row gutter={[16, 16]}>
      <Col span={24}>
        <Space style={{ width: '100%', justifyContent: 'space-between' }} wrap>
          <PeriodPicker months={months} onChange={setMonths} />
          <FreshnessNote freshness={r?.freshness} />
        </Space>
      </Col>
      <Col xs={12} md={6}><Kpi title={`Ciro (son ${months} ay)`} value={r ? formatMoney(r.net) : '–'} hint="KDV hariç, iadeler düşülmüş" /></Col>
      <Col xs={12} md={6}><Kpi title="Fatura" value={r?.invoices ?? '–'} hint="Kesilmiş satış faturası" /></Col>
      <Col xs={12} md={6}><Kpi title="Geçen ay" value={r ? formatMoney(r.lastMonthNet) : '–'} hint="Tamamlanmış son ay" /></Col>
      <Col xs={12} md={6}>
        <Kpi title="Önceki aya göre" tone={change == null ? undefined : change >= 0 ? 'good' : 'bad'}
          value={change == null ? '–' : <>{change >= 0 ? <ArrowUpOutlined /> : <ArrowDownOutlined />} {formatPercent(Math.abs(change))}</>}
          hint={r && `Önceki ay ${formatMoney(r.previousMonthNet)}`} />
      </Col>

      <Col span={24}>
        <ChartCard title="Aylık ciro" empty={r?.invoices === 0}>
          <ResponsiveContainer>
            <AreaChart data={series} margin={{ top: 12, right: 8 }}>
              <defs>
                <linearGradient id="turnover" x1="0" y1="0" x2="0" y2="1">
                  <stop offset="0%" stopColor={COLORS.primary} stopOpacity={0.35} />
                  <stop offset="100%" stopColor={COLORS.primary} stopOpacity={0.02} />
                </linearGradient>
              </defs>
              <CartesianGrid vertical={false} stroke={COLORS.grid} />
              <XAxis dataKey="label" {...axisProps} />
              <YAxis tickFormatter={formatCompact} {...axisProps} />
              <Tooltip formatter={(v, _n, p) => [`${formatMoney(Number(v))} · ${p.payload.invoices} fatura`, 'Ciro']} />
              <Area dataKey="net" stroke={COLORS.primary} strokeWidth={2} fill="url(#turnover)" />
            </AreaChart>
          </ResponsiveContainer>
        </ChartCard>
      </Col>
      <Col span={24}>
        <Card size="small" title={r?.byOrganization ? 'Organizasyonlara göre (defter sahibi)' : 'En çok satış yapılan cariler'}
          styles={{ body: { padding: 0 } }}>
          <Table size="small" rowKey="id" pagination={false} dataSource={r?.top} loading={report.isLoading}
            columns={[
              { title: '#', key: 'rank', width: 48, render: (_, __, i) => i + 1 },
              { title: r?.byOrganization ? 'Organizasyon' : 'Cari', dataIndex: 'name' },
              { title: 'Tür', dataIndex: 'kind', width: 120, render: (k: string) => <Tag>{KIND[k] ?? k}</Tag> },
              { title: 'Fatura', dataIndex: 'invoices', align: 'right', width: 90 },
              { title: 'Net', dataIndex: 'net', align: 'right', width: 160, render: formatMoney },
              {
                title: 'Pay', key: 'share', width: 90, align: 'right',
                render: (_, p) => (r && r.net ? formatPercent(p.net / r.net) : ''),
              },
            ]} />
        </Card>
      </Col>
    </Row>
  )
}
