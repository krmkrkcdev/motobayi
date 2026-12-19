import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import {
  App, Badge, Button, Card, Col, Descriptions, Input, Progress, Row, Segmented, Slider, Space, Statistic, Table, Tag, Tooltip, Typography,
} from 'antd'
import { ApiOutlined, ReloadOutlined, ThunderboltOutlined } from '@ant-design/icons'
import { useState } from 'react'
import { Link } from 'react-router-dom'
import { can, useMe } from '../../app/me'
import { api, type PageResponse } from '../../shared/api/http'
import { useApiError } from '../../shared/ui/useApiError'
import { usePinnedRight } from '../../shared/ui/usePinnedRight'
import { formatMoney } from '../catalog/shared'
import { formatDateMinute } from '../inventory/shared'
import { CIRCUIT, EXPORT_STATUS, INVOICE_TYPE } from './labels'
import type { ExportOverview, ExportRow, ExportStatus } from './types'

const seconds = (ms: number) => `${(ms / 1000).toLocaleString('tr-TR')} sn`

/**
 * Dış muhasebe programına aktarım. Kesilen her fatura arka planda (Kafka) aktarılır; dış sistem yavaş ya da hatalıysa
 * Resilience4j zaman aşımı, yeniden deneme ve devre kesiciyle korur. Başarısız olanlar buradan yeniden denenir.
 */
export function ExportsPage() {
  const me = useMe()
  const pinned = usePinnedRight()
  const platform = me.data?.organization.type === 'PLATFORM'
  const canRetry = can(me.data, 'ACCOUNTING_EXPORTS', 'EDIT') && !platform
  const queryClient = useQueryClient()
  const showError = useApiError()
  const { message } = App.useApp()
  const [status, setStatus] = useState<ExportStatus | 'ALL'>('ALL')
  const [q, setQ] = useState('')
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(20)

  const overview = useQuery({
    queryKey: ['accounting', 'exports', 'status'],
    queryFn: () => api.get<ExportOverview>('/api/v1/accounting/exports/status'),
    refetchInterval: 2000,
  })
  const params = new URLSearchParams({ page: String(page), size: String(size) })
  if (status !== 'ALL') params.set('status', status)
  if (q) params.set('q', q)
  const list = useQuery({
    queryKey: ['accounting', 'exports', 'list', params.toString()],
    queryFn: () => api.get<PageResponse<ExportRow>>(`/api/v1/accounting/exports?${params}`),
    placeholderData: keepPreviousData,
    refetchInterval: 5000,
  })
  const retry = useMutation({
    mutationFn: (id: string) => api.post<ExportRow>(`/api/v1/accounting/exports/${id}/retry`, null),
    onSuccess: (e) => {
      void queryClient.invalidateQueries({ queryKey: ['accounting', 'exports'] })
      if (e.status === 'EXPORTED') message.success(`${e.invoiceNumber} aktarıldı (${e.externalRef})`)
      else message.error(`${e.invoiceNumber} yine aktarılamadı: ${e.lastError}`)
    },
    onError: (e) => showError(e),
  })

  const o = overview.data
  return (
    <Space direction="vertical" size={16} style={{ width: '100%' }}>
      <Row gutter={[16, 16]}>
        <Col xs={24} md={12} xl={8}>
          <Card title={<Space><ApiOutlined />Aktarım durumu</Space>} loading={!o} style={{ height: '100%' }}>
            {o && (
              <Row gutter={16}>
                <Col span={8}><Statistic title="Aktarıldı" value={o.counts.EXPORTED} styles={{ content: { color: '#389e0d' } }} /></Col>
                <Col span={8}><Statistic title="Başarısız" value={o.counts.FAILED} styles={{ content: { color: o.counts.FAILED ? '#cf1322' : undefined } }} /></Col>
                <Col span={8}><Statistic title="Sürüyor" value={o.counts.PENDING} /></Col>
              </Row>
            )}
          </Card>
        </Col>
        <Col xs={24} md={12} xl={8}>
          <Card title={<Space><ThunderboltOutlined />Devre kesici</Space>} loading={!o} style={{ height: '100%' }}>
            {o && <CircuitView o={o} />}
          </Card>
        </Col>
        <Col xs={24} xl={8}>
          {platform && o?.simulator ? <SimulatorPanel o={o} /> : (
            <Card title="Kurallar" loading={!o} style={{ height: '100%' }}>
              {o && <Limits o={o} />}
            </Card>
          )}
        </Col>
      </Row>

      <Card title="Aktarımlar">
        <Space wrap style={{ marginBottom: 16 }}>
          <Segmented<ExportStatus | 'ALL'> value={status} onChange={(v) => { setStatus(v); setPage(0) }}
                                           options={[{ value: 'ALL', label: 'Tümü' }, { value: 'FAILED', label: 'Başarısız' },
                                             { value: 'PENDING', label: 'Sürüyor' }, { value: 'EXPORTED', label: 'Aktarıldı' }]} />
          <Input.Search allowClear placeholder="Fatura no ya da cari" style={{ width: 280 }} onSearch={(v) => { setQ(v.trim()); setPage(0) }} />
        </Space>
        <Table<ExportRow>
          rowKey="invoiceId"
          size="middle"
          scroll={{ x: 930 }}
          loading={list.isLoading}
          dataSource={list.data?.content}
          pagination={{
            current: page + 1, pageSize: size, total: list.data?.totalElements, showTotal: (t) => `Toplam ${t} aktarım`,
            onChange: (p, s) => { setPage(p - 1); setSize(s) },
          }}
          columns={[
            {
              title: 'Fatura', dataIndex: 'invoiceNumber', width: 135,
              render: (n: string, e) => <Link to={`/accounting/invoices/${e.invoiceId}`}><Typography.Text code style={{ whiteSpace: 'nowrap' }}>{n}</Typography.Text></Link>,
            },
            { title: 'Tür', dataIndex: 'invoiceType', width: 95, render: (t?: ExportRow['invoiceType']) => t && <Tag color={INVOICE_TYPE[t].color}>{INVOICE_TYPE[t].label}</Tag> },
            ...(platform ? [{ title: 'Defter', dataIndex: 'ownerName', width: 140 }] : []),
            { title: 'Cari', dataIndex: 'counterpartyName', width: 130, ellipsis: true },
            { title: 'Deneme', dataIndex: 'attempts', width: 70, align: 'right' as const },
            {
              title: 'Sonuç', width: 145, ellipsis: true,
              render: (_: unknown, e: ExportRow) => (e.status === 'EXPORTED'
                ? <Typography.Text type="secondary">Dış kayıt no <Typography.Text code>{e.externalRef}</Typography.Text></Typography.Text>
                : <Tooltip title={e.lastError}><Typography.Text type="danger">{e.lastError}</Typography.Text></Tooltip>),
            },
            { title: 'Son işlem', dataIndex: 'updatedAt', width: 100, render: formatDateMinute },
            { title: 'Tutar', dataIndex: 'gross', fixed: pinned, width: 115, align: 'right' as const, render: formatMoney },
            {
              title: 'Durum', fixed: pinned, dataIndex: 'status', width: 140,
              // Yeniden deneme durumun altında: düğme, tablo kaysa da görünür.
              render: (s: ExportStatus, e: ExportRow) => (
                <Space direction="vertical" size={6}>
                  <Tag color={EXPORT_STATUS[s].color}>{EXPORT_STATUS[s].label}</Tag>
                  {canRetry && s === 'FAILED' && (
                    <Button size="small" icon={<ReloadOutlined />} loading={retry.isPending && retry.variables === e.invoiceId}
                            onClick={() => retry.mutate(e.invoiceId)}>Yeniden dene</Button>
                  )}
                </Space>
              ),
            },
          ]}
        />
      </Card>
    </Space>
  )
}

function CircuitView({ o }: { o: ExportOverview }) {
  const c = CIRCUIT[o.circuit.state] ?? { label: o.circuit.state, color: 'default', help: '' }
  const rate = o.circuit.failureRate < 0 ? 0 : o.circuit.failureRate
  return (
    <Space direction="vertical" style={{ width: '100%' }}>
      <Space>
        <Badge status={c.color as 'success' | 'error' | 'warning'} />
        <Typography.Text strong style={{ fontSize: 18 }}>{c.label}</Typography.Text>
      </Space>
      <Typography.Text type="secondary">{c.help}</Typography.Text>
      <div>
        <Typography.Text type="secondary">Son çağrılarda hata oranı (eşik %{o.failureRateThreshold})</Typography.Text>
        <Progress percent={Math.round(rate)} status={rate >= o.failureRateThreshold ? 'exception' : 'normal'}
                  format={() => (o.circuit.failureRate < 0 ? 'yetersiz çağrı' : `%${Math.round(rate)}`)} />
      </div>
      <Typography.Text type="secondary">
        {o.circuit.bufferedCalls} çağrı ölçüldü, {o.circuit.failedCalls} hatalı · devre açıkken reddedilen: {o.circuit.notPermittedCalls}
      </Typography.Text>
    </Space>
  )
}

function Limits({ o }: { o: ExportOverview }) {
  return (
    <Descriptions column={1} size="small">
      <Descriptions.Item label="Süre sınırı">{seconds(o.timeoutMs)}</Descriptions.Item>
      <Descriptions.Item label="Deneme">{o.maxAttempts} (artan beklemeyle)</Descriptions.Item>
      <Descriptions.Item label="Devrenin açılma eşiği">%{o.failureRateThreshold} hata</Descriptions.Item>
      <Descriptions.Item label="Açık kalma süresi">{seconds(o.waitInOpenStateMs)}</Descriptions.Item>
    </Descriptions>
  )
}

/** Yalnızca platform: dış sistemi kasıtlı bozup dayanıklılık katmanını canlı izlemek için. */
function SimulatorPanel({ o }: { o: ExportOverview }) {
  const sim = o.simulator!
  const queryClient = useQueryClient()
  const showError = useApiError()
  const [draft, setDraft] = useState<{ errorRate: number; slowRate: number; latency: [number, number] }>()
  const value = draft ?? { errorRate: sim.errorRate, slowRate: sim.slowRate, latency: [sim.minLatencyMs, sim.maxLatencyMs] as [number, number] }
  const refresh = () => void queryClient.invalidateQueries({ queryKey: ['accounting', 'exports'] })
  const save = useMutation({
    mutationFn: () => api.put('/api/v1/accounting/exports/simulator', {
      errorRate: value.errorRate, slowRate: value.slowRate, minLatencyMs: value.latency[0], maxLatencyMs: value.latency[1],
    }),
    onSuccess: () => { setDraft(undefined); refresh() },
    onError: (e) => showError(e),
  })
  const reset = useMutation({ mutationFn: () => api.post('/api/v1/accounting/exports/circuit/reset', null), onSuccess: refresh })
  const set = (patch: Partial<typeof value>) => setDraft({ ...value, ...patch })
  return (
    <Card title="Dış sistem simülatörü" size="default" style={{ height: '100%' }}
          extra={<Button size="small" onClick={() => reset.mutate()} loading={reset.isPending}>Devreyi kapat</Button>}>
      <Typography.Text type="secondary">Hata oranı: %{Math.round(value.errorRate * 100)}</Typography.Text>
      <Slider min={0} max={1} step={0.05} value={value.errorRate} onChange={(v) => set({ errorRate: v })}
              tooltip={{ formatter: (v) => `%${Math.round((v ?? 0) * 100)}` }} />
      <Typography.Text type="secondary">Yanıt vermeme oranı ({seconds(sim.slowLatencyMs)} gecikme): %{Math.round(value.slowRate * 100)}</Typography.Text>
      <Slider min={0} max={1} step={0.05} value={value.slowRate} onChange={(v) => set({ slowRate: v })}
              tooltip={{ formatter: (v) => `%${Math.round((v ?? 0) * 100)}` }} />
      <Typography.Text type="secondary">Normal gecikme: {value.latency[0]}–{value.latency[1]} ms</Typography.Text>
      <Slider range min={0} max={3000} step={50} value={value.latency} onChange={(v) => set({ latency: v as [number, number] })} />
      <Space style={{ width: '100%', justifyContent: 'space-between' }}>
        <Typography.Text type="secondary">Dış sisteme ulaşan istek: {sim.externalCalls}</Typography.Text>
        <Button type="primary" size="small" disabled={!draft} loading={save.isPending} onClick={() => save.mutate()}>Uygula</Button>
      </Space>
    </Card>
  )
}
