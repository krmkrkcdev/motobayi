import { useQuery } from '@tanstack/react-query'
import { Card, Col, Row, Space, Table, Typography } from 'antd'
import { useState } from 'react'
import { Bar, CartesianGrid, ComposedChart, Legend, Line, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts'
import { api } from '../../shared/api/http'
import { formatMoney } from '../catalog/shared'
import { ChartCard, Kpi } from './chart'
import { COLORS, axisProps, fillMonths, formatHoursShort, monthLabel } from './format'
import { FreshnessNote, PeriodPicker } from './controls'
import type { ServiceReport } from './types'

export function ServiceTab() {
  const [months, setMonths] = useState(12)
  const report = useQuery({
    queryKey: ['reports', 'service', months],
    queryFn: () => api.get<ServiceReport>(`/api/v1/reports/service?months=${months}`),
  })
  const r = report.data
  const series = fillMonths(r?.byMonth ?? [], months, (month) => ({
    month, workOrders: 0, avgLeadHours: 0, laborHours: 0, laborNet: 0, partNet: 0,
  })).map((m) => ({ ...m, label: monthLabel(m.month), leadDays: m.workOrders ? m.avgLeadHours / 24 : null }))

  return (
    <Row gutter={[16, 16]}>
      <Col span={24}>
        <Space style={{ width: '100%', justifyContent: 'space-between' }} wrap>
          <PeriodPicker months={months} onChange={setMonths} />
          <FreshnessNote freshness={r?.freshness} />
        </Space>
      </Col>
      <Col xs={12} md={6}><Kpi title="Kapanan iş emri" value={r?.workOrders ?? '–'} hint={`Son ${months} ay`} /></Col>
      <Col xs={12} md={6}>
        <Kpi title="Ortalama teslim süresi" value={r ? `${(r.avgLeadHours / 24).toLocaleString('tr-TR', { maximumFractionDigits: 1 })} gün` : '–'}
          hint="Kabulden tamamlanmaya" />
      </Col>
      <Col xs={12} md={6}><Kpi title="Satılan işçilik" value={r ? formatHoursShort(r.laborHours) : '–'} hint="Standart süreler toplamı" /></Col>
      <Col xs={12} md={6}><Kpi title="İş emri başına işçilik" value={r ? formatMoney(r.laborPerWorkOrder) : '–'} hint="Net işçilik / iş emri" /></Col>

      <Col span={24}>
        <ChartCard title="Aylık iş emri ve teslim süresi" empty={r?.workOrders === 0}>
          <ResponsiveContainer>
            <ComposedChart data={series} margin={{ top: 12, right: 8 }}>
              <CartesianGrid vertical={false} stroke={COLORS.grid} />
              <XAxis dataKey="label" {...axisProps} />
              <YAxis yAxisId="n" allowDecimals={false} {...axisProps} />
              <YAxis yAxisId="d" orientation="right" tickFormatter={(d: number) => `${d.toLocaleString('tr-TR', { maximumFractionDigits: 1 })} g`} {...axisProps} />
              <Tooltip formatter={(v, name) => [name === 'Teslim süresi' ? `${Number(v).toLocaleString('tr-TR', { maximumFractionDigits: 1 })} gün` : v, name]} />
              <Legend iconType="circle" wrapperStyle={{ fontSize: 12 }} />
              <Bar yAxisId="n" dataKey="workOrders" name="İş emri" fill={COLORS.primary} radius={[4, 4, 0, 0]} />
              <Line yAxisId="d" dataKey="leadDays" name="Teslim süresi" stroke={COLORS.accent} strokeWidth={2} dot={false} connectNulls />
            </ComposedChart>
          </ResponsiveContainer>
        </ChartCard>
      </Col>
      <Col span={24}>
        <Card size="small" title="Bayilere göre" styles={{ body: { padding: 0 } }}>
          <Table size="small" rowKey="dealerId" pagination={false} dataSource={r?.byDealer} loading={report.isLoading}
            scroll={{ x: 900 }}
            columns={[
              { title: 'Bayi', dataIndex: 'dealerName' },
              { title: 'İş emri', dataIndex: 'workOrders', align: 'right', width: 90 },
              { title: 'Teslim', dataIndex: 'avgLeadHours', align: 'right', width: 100, render: (h: number) => `${(h / 24).toLocaleString('tr-TR', { maximumFractionDigits: 1 })} gün` },
              { title: 'İşçilik', dataIndex: 'laborHours', align: 'right', width: 100, render: formatHoursShort },
              { title: 'İşçilik geliri', dataIndex: 'laborNet', align: 'right', render: formatMoney },
              { title: 'Parça', dataIndex: 'partNet', align: 'right', render: formatMoney },
              { title: 'Garanti payı', dataIndex: 'warrantyNet', align: 'right', render: formatMoney },
            ]} />
        </Card>
        <Typography.Paragraph type="secondary" style={{ fontSize: 12, marginTop: 8 }}>
          Teknisyen ataması henüz tutulmadığı için verimlilik bayi düzeyinde ölçülür (bkz. aşama 7 belgesi, bilinen sınırlar).
        </Typography.Paragraph>
      </Col>
    </Row>
  )
}
