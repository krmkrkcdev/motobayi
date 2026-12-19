import { ArrowLeftOutlined, DeleteOutlined, PlusOutlined } from '@ant-design/icons'
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import {
  Alert, App, Button, Card, Col, Descriptions, Form, Input, InputNumber, Modal, Popconfirm, Result, Row, Select, Space, Spin,
  Statistic, Steps, Table, Tabs, Tag, Typography,
} from 'antd'
import { useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { can, useMe } from '../../app/me'
import { api, ApiError, http, type PageResponse } from '../../shared/api/http'
import { useApiError } from '../../shared/ui/useApiError'
import { usePinnedRight } from '../../shared/ui/usePinnedRight'
import { formatDate, formatHours, formatMoney } from '../catalog/shared'
import type { LaborOperation, Part } from '../catalog/types'
import { formatDateTime } from '../inventory/shared'
import { PhotosCard } from './PhotosCard'
import { ServiceHistoryCard } from './ServiceHistoryCard'
import { formatKm, modelLabel, PAYER, STATUS, stepsOf } from './shared'
import type { Payer, WorkOrder, WorkOrderAction, WorkOrderLine } from './types'
import { CLAIM_STATUS } from '../warranty/shared'
import { InvoiceNotice } from '../accounting/shared'
import type { ClaimStatus } from '../warranty/types'

/** İş emri detayı: durum akışı, satırlar (işçilik + parça), ödeyene göre toplamlar. */
export function WorkOrderDetailPage() {
  const { id } = useParams<{ id: string }>()
  const navigate = useNavigate()
  const me = useMe()
  const wo = useQuery({
    queryKey: ['service', 'work-order', id],
    queryFn: () => api.get<WorkOrder>(`/api/v1/service/work-orders/${id}`),
    retry: false,
  })

  if (wo.error instanceof ApiError && [403, 404].includes(wo.error.problem.status)) {
    return <Result status="404" title="İş emri bulunamadı" extra={<Button onClick={() => navigate('/service/work-orders')}>Listeye dön</Button>} />
  }
  if (!wo.data) return <Spin style={{ display: 'block', marginTop: 80 }} />

  const w = wo.data
  const editable = me.data?.organization.id === w.dealerId && can(me.data, 'SERVICE_WORK_ORDERS', 'EDIT')
  const linesEditable = editable && (w.status === 'RECEIVED' || w.status === 'DIAGNOSIS')
  // Ön onay kararını yalnızca markanın distribütörü verir.
  const reviewer = me.data?.organization.id === w.vehicle.model.distributorId && can(me.data, 'SERVICE_WORK_ORDERS', 'APPROVE')
  const steps = stepsOf(w.status, w.needsDistributorApproval || w.status === 'AWAITING_DISTRIBUTOR_APPROVAL')

  return (
    <Space direction="vertical" size="middle" style={{ width: '100%' }}>
      <Card
        title={
          <Space>
            <Button type="text" icon={<ArrowLeftOutlined />} onClick={() => navigate('/service/work-orders')} />
            <Typography.Text code style={{ fontSize: 16 }}>{w.number}</Typography.Text>
            <Tag color={STATUS[w.status].color}>{STATUS[w.status].label}</Tag>
          </Space>
        }
        extra={editable ? <Actions wo={w} /> : reviewer && w.status === 'AWAITING_DISTRIBUTOR_APPROVAL' && <ReviewActions wo={w} />}
      >
        {w.status === 'CANCELLED' ? (
          <Alert type="warning" showIcon title="İş emri iptal edildi" description={w.cancelReason} style={{ marginBottom: 16 }} />
        ) : (
          <Steps size="small" style={{ marginBottom: 24 }} current={steps.current} items={steps.titles.map((title) => ({ title }))} />
        )}
        <ReviewNotice wo={w} />
        <Descriptions size="small" bordered column={{ xs: 1, md: 2, xl: 3 }}
          items={[
            { label: 'Araç', children: modelLabel(w.vehicle.model.brandName, w.vehicle.model.name) },
            { label: 'Plaka', children: w.vehicle.plate ?? '—' },
            { label: 'Şasi no', children: <Typography.Text copyable style={{ fontFamily: 'monospace' }}>{w.vehicle.vin}</Typography.Text> },
            { label: 'Geliş km', children: formatKm(w.km) },
            { label: 'Garanti başlangıcı', children: formatDate(w.vehicle.warrantyStart) },
            w.customer
              ? { label: 'Müşteri', children: `${w.customer.fullName} · ${w.customer.phone}` }
              : { label: 'Bayi', children: w.dealerName },
            { label: 'Açılış', children: formatDateTime(w.createdAt) },
            ...(w.customerApprovedBy ? [{ label: 'Müşteri onayı', children: `${w.customerApprovedBy} · ${formatDateTime(w.customerApprovedAt)}` }] : []),
            ...(w.closedAt ? [{ label: 'Kapanış', children: formatDateTime(w.closedAt) }] : []),
            { label: 'Şikâyet', children: w.complaint, span: 'filled' as const },
            ...(w.diagnosis ? [{ label: 'Teşhis', children: w.diagnosis, span: 'filled' as const }] : []),
          ]} />
      </Card>

      <Card title="Satırlar">
        {editable && !linesEditable && w.status !== 'COMPLETED' && w.status !== 'DELIVERED' && w.status !== 'CANCELLED' && (
          <Alert type="info" showIcon style={{ marginBottom: 16 }}
                 title="Onaya gönderildiği için satırlar kilitli. Değişiklik için “Revize et” ile teşhise dönün; müşteri onayı yeniden alınır." />
        )}
        <Lines wo={w} editable={linesEditable} />
        {linesEditable && <AddLine wo={w} />}
      </Card>

      <ClaimNotice wo={w} />
      <InvoiceNotice sourceId={w.id} waitingText="Müşteri faturası taslağı hazırlanıyor…"
                     expected={(w.status === 'COMPLETED' || w.status === 'DELIVERED') && w.lines.some((l) => l.payer === 'CUSTOMER')} />

      <PhotosCard wo={w} editable={editable} />

      <Totals wo={w} />

      <ServiceHistoryCard vehicleId={w.vehicle.id} currentWorkOrderId={w.id} />
    </Space>
  )
}

function useWorkOrderMutation<V>(wo: WorkOrder, fn: (v: V) => Promise<WorkOrder>, success?: (w: WorkOrder) => string) {
  const queryClient = useQueryClient()
  const onError = useApiError()
  const { message } = App.useApp()
  return useMutation({
    mutationFn: fn,
    onSuccess: (w) => {
      queryClient.setQueryData(['service', 'work-order', wo.id], w)
      void queryClient.invalidateQueries({ queryKey: ['service', 'work-orders'] })
      void queryClient.invalidateQueries({ queryKey: ['inventory'] })
      if (success) message.success(success(w))
    },
    onError: (e) => {
      onError(e)
      // Başkası değiştirdiyse (409) güncel hali yükle.
      if (e instanceof ApiError && e.problem.status === 409) void queryClient.invalidateQueries({ queryKey: ['service', 'work-order', wo.id] })
    },
  })
}

const TEXT_ACTIONS: Partial<Record<WorkOrderAction, { title: string; label: string; placeholder: string; ok: string }>> = {
  'request-approval': { title: 'Onaya gönder', label: 'Teşhis', placeholder: 'Ör. Ön balatalar sınırda, disk çizik', ok: 'Onaya gönder' },
  'customer-approval': { title: 'Müşteri onayını kaydet', label: 'Onaylayan ve kanal', placeholder: 'Ör. Ahmet Bey, telefonla', ok: 'Onaylandı' },
  cancel: { title: 'İş emrini iptal et', label: 'İptal nedeni', placeholder: 'Ör. Müşteri fiyatı onaylamadı', ok: 'İptal et' },
}

function Actions({ wo }: { wo: WorkOrder }) {
  const [asking, setAsking] = useState<WorkOrderAction>()
  const act = useWorkOrderMutation(wo,
    ({ action, text }: { action: WorkOrderAction; text?: string }) =>
      api.post<WorkOrder>(`/api/v1/service/work-orders/${wo.id}/actions/${action}`, { version: wo.version, text }),
    (w) => `Durum: ${STATUS[w.status].label}`)
  const run = (action: WorkOrderAction) => (TEXT_ACTIONS[action] ? setAsking(action) : act.mutate({ action }))
  const s = wo.status
  const button = (action: WorkOrderAction, label: string, primary = false) => (
    <Button key={action} type={primary ? 'primary' : 'default'} loading={act.isPending && act.variables?.action === action}
            onClick={() => run(action)}>{label}</Button>
  )
  const buttons = [
    s === 'RECEIVED' && button('start-diagnosis', 'Teşhise başla', true),
    s === 'DIAGNOSIS' && button('request-approval', wo.needsDistributorApproval ? 'Distribütör onayına gönder' : 'Müşteri onayına gönder', true),
    s === 'AWAITING_CUSTOMER_APPROVAL' && button('customer-approval', 'Müşteri onayladı', true),
    s === 'WAITING_PARTS' && button('check-parts', 'Parça stoğunu kontrol et', true),
    s === 'IN_PROGRESS' && (
      <Popconfirm key="complete" title="İş tamamlansın mı? Parçalar stoktan düşülür." okText="Tamamla" cancelText="Vazgeç"
                  onConfirm={() => act.mutate({ action: 'complete' })}>
        <Button type="primary" loading={act.isPending && act.variables?.action === 'complete'}>Tamamla</Button>
      </Popconfirm>
    ),
    s === 'COMPLETED' && button('deliver', 'Müşteriye teslim et', true),
    ['AWAITING_DISTRIBUTOR_APPROVAL', 'AWAITING_CUSTOMER_APPROVAL', 'WAITING_PARTS', 'IN_PROGRESS'].includes(s) && button('revise', 'Revize et'),
    ['RECEIVED', 'DIAGNOSIS', 'AWAITING_DISTRIBUTOR_APPROVAL', 'AWAITING_CUSTOMER_APPROVAL', 'WAITING_PARTS', 'IN_PROGRESS'].includes(s) && (
      <Button key="cancel" danger onClick={() => run('cancel')}>İptal et</Button>
    ),
  ].filter(Boolean)
  const ask = asking && TEXT_ACTIONS[asking]
  return (
    <>
      <Space wrap>{buttons}</Space>
      {ask && (
        <TextModal title={ask.title} label={ask.label} placeholder={ask.placeholder} ok={ask.ok} danger={asking === 'cancel'}
                   initial={asking === 'request-approval' ? wo.diagnosis ?? '' : ''} loading={act.isPending}
                   onCancel={() => setAsking(undefined)}
                   onOk={(text) => act.mutate({ action: asking!, text }, { onSuccess: () => setAsking(undefined) })} />
      )}
    </>
  )
}

/**
 * Tamamlanan iş emrinin garanti satırları, olay üzerinden garanti modülüne gider ve taslak başvuru oluşur.
 * Olay asenkron olduğundan başvuru birkaç saniye sonra görünebilir; bu yüzden kısa aralıkla yeniden sorulur.
 */
function ClaimNotice({ wo }: { wo: WorkOrder }) {
  const me = useMe()
  const relevant = (wo.status === 'COMPLETED' || wo.status === 'DELIVERED') && wo.lines.some((l) => l.payer === 'WARRANTY')
    && can(me.data, 'WARRANTY_CLAIMS')
  const claims = useQuery({
    queryKey: ['warranty', 'claims', `workOrderId=${wo.id}`],
    queryFn: () => api.get<PageResponse<{ id: string; number: string; status: ClaimStatus }>>(`/api/v1/warranty/claims?workOrderId=${wo.id}`),
    enabled: relevant,
    refetchInterval: (q) => (q.state.data?.content.length ? false : 2000),
  })
  if (!relevant) return null
  const claim = claims.data?.content[0]
  return claim ? (
    <Alert type="info" showIcon title={<>Garanti başvurusu <Link to={`/warranty/claims/${claim.id}`}>{claim.number}</Link> · {CLAIM_STATUS[claim.status].label}</>} />
  ) : (
    <Alert type="info" showIcon title="Garanti başvurusu taslağı hazırlanıyor…" />
  )
}

/** Distribütörün son kararı: onay ya da red gerekçesi. Yeni gönderimde temizlenir. */
function ReviewNotice({ wo }: { wo: WorkOrder }) {
  const r = wo.distributorReview
  if (!r || wo.status === 'CANCELLED') return null
  const who = `${r.reviewerName ?? 'Distribütör'} · ${formatDateTime(r.at)}`
  return r.approved ? (
    <Alert type="success" showIcon style={{ marginBottom: 16 }} title={`Distribütör onayladı (${who})`} description={r.note} />
  ) : (
    <Alert type="error" showIcon style={{ marginBottom: 16 }} title={`Distribütör reddetti (${who})`}
           description={<>Gerekçe: {r.note}<br />Teşhisi ya da satırları düzeltip yeniden onaya gönderin.</>} />
  )
}

/** Distribütör ön onayı: onayda not isteğe bağlı, redde gerekçe zorunlu (bayi neyi düzelteceğini bilmeli). */
function ReviewActions({ wo }: { wo: WorkOrder }) {
  const [deciding, setDeciding] = useState<'approve' | 'reject'>()
  const review = useWorkOrderMutation(wo,
    ({ approved, note }: { approved: boolean; note?: string }) =>
      api.post<WorkOrder>(`/api/v1/service/work-orders/${wo.id}/distributor-review`, { version: wo.version, approved, note }),
    (w) => (w.status === 'DIAGNOSIS' ? 'Reddedildi; iş emri teşhise döndü' : 'Onaylandı; müşteri onayına geçti'))
  return (
    <>
      <Space>
        <Button type="primary" onClick={() => setDeciding('approve')}>Onayla</Button>
        <Button danger onClick={() => setDeciding('reject')}>Reddet</Button>
      </Space>
      {deciding && (
        <TextModal
          title={deciding === 'approve' ? 'Garanti ön onayı' : 'Ön onayı reddet'}
          label={deciding === 'approve' ? 'Not' : 'Red gerekçesi'}
          placeholder={deciding === 'approve' ? 'İsteğe bağlı' : 'Ör. Fotoğrafta hasar görünmüyor; yakın çekim ekleyin'}
          ok={deciding === 'approve' ? 'Onayla' : 'Reddet'} danger={deciding === 'reject'} required={deciding === 'reject'}
          initial="" loading={review.isPending} onCancel={() => setDeciding(undefined)}
          onOk={(note) => review.mutate({ approved: deciding === 'approve', note: note || undefined },
            { onSuccess: () => setDeciding(undefined) })} />
      )}
    </>
  )
}

function TextModal(p: {
  title: string; label: string; placeholder: string; ok: string; danger: boolean; initial: string; loading: boolean
  required?: boolean; onOk: (text: string) => void; onCancel: () => void
}) {
  const [form] = Form.useForm<{ text: string }>()
  return (
    <Modal open title={p.title} okText={p.ok} cancelText="Vazgeç" okButtonProps={{ danger: p.danger }} confirmLoading={p.loading}
           onOk={() => form.submit()} onCancel={p.onCancel}>
      <Form form={form} layout="vertical" initialValues={{ text: p.initial }} onFinish={(v) => p.onOk(v.text)}>
        <Form.Item name="text" label={p.label} rules={[{ required: p.required ?? true, whitespace: true, message: `${p.label} gerekli` }]}>
          <Input.TextArea rows={3} maxLength={2000} placeholder={p.placeholder} autoFocus />
        </Form.Item>
      </Form>
    </Modal>
  )
}

function Lines({ wo, editable }: { wo: WorkOrder; editable: boolean }) {
  const remove = useWorkOrderMutation(wo,
    (lineId: string) => http<WorkOrder>(`/api/v1/service/work-orders/${wo.id}/lines/${lineId}?version=${wo.version}`, { method: 'DELETE' }))
  const pinned = usePinnedRight()
  const showCost = wo.lines.some((l) => l.cost != null)
  return (
    <Table<WorkOrderLine>
      rowKey="id"
      size="small"
      pagination={false}
      scroll={{ x: 900 }}
      dataSource={wo.lines}
      locale={{ emptyText: 'Henüz satır yok: işçilik ve parça ekleyin' }}
      columns={[
        { title: 'Tür', dataIndex: 'type', width: 80, render: (t: WorkOrderLine['type']) => (t === 'LABOR' ? <Tag color="cyan">İşçilik</Tag> : <Tag color="geekblue">Parça</Tag>) },
        {
          title: 'İşlem / parça', width: 225,
          render: (_, l) => <>{l.name}<br /><Typography.Text code>{l.code}</Typography.Text></>,
        },
        { title: 'Ödeyen', dataIndex: 'payer', width: 85, render: (p: Payer) => <Tag color={PAYER[p].color}>{PAYER[p].label}</Tag> },
        {
          title: 'Stok',
          width: 100,
          render: (_, l) => l.type === 'PART' && (l.cost != null ? <Tag color="green">Düşüldü</Tag>
            : l.reserved ? <Tag color="blue">Ayrıldı</Tag> : <Tag color="orange">Stokta yok</Tag>),
        },
        { title: 'Miktar', width: 85, align: 'right', render: (_, l) => (l.type === 'LABOR' ? formatHours(l.quantity) : l.quantity) },
        { title: 'Birim fiyat', dataIndex: 'unitPrice', width: 100, align: 'right', render: formatMoney },
        { title: 'KDV', dataIndex: 'vatRate', width: 55, align: 'right', render: (r: number) => `%${r}` },
        ...(showCost ? [{ title: 'FIFO maliyeti', dataIndex: 'cost', width: 110, align: 'right' as const, render: formatMoney }] : []),
        { title: 'Tutar', dataIndex: 'net', fixed: pinned, width: 105, align: 'right', render: formatMoney },
        ...(editable ? [{
          // Her genişlikte sabit: Sil düğmesi için tabloyu kaydırmak gerekmesin.
          title: '', fixed: 'right' as const,
          width: 75,
          render: (_: unknown, l: WorkOrderLine) => (
            <Popconfirm title="Satır silinsin mi? Parça rezervasyonu bırakılır." okText="Sil" cancelText="Vazgeç" onConfirm={() => remove.mutate(l.id)}>
              <Button type="text" size="small" danger icon={<DeleteOutlined />}>Sil</Button>
            </Popconfirm>
          ),
        }] : []),
      ]}
    />
  )
}

const payerOptions = Object.entries(PAYER).map(([value, p]) => ({ value, label: p.label, title: p.hint }))

function AddLine({ wo }: { wo: WorkOrder }) {
  return (
    <Tabs style={{ marginTop: 16 }} items={[
      { key: 'labor', label: 'İşçilik ekle', children: <AddLabor wo={wo} /> },
      { key: 'part', label: 'Parça ekle', children: <AddPart wo={wo} /> },
    ]} />
  )
}

function AddLabor({ wo }: { wo: WorkOrder }) {
  const [form] = Form.useForm<{ operationId: string; payer: Payer }>()
  const model = wo.vehicle.model
  const operations = useQuery({
    queryKey: ['catalog', 'labor-operations', model.distributorId, model.id],
    queryFn: () => api.get<LaborOperation[]>(`/api/v1/catalog/labor-operations?distributorId=${model.distributorId}&modelId=${model.id}`),
  })
  const add = useWorkOrderMutation(wo, (v: { operationId: string; payer: Payer }) =>
    api.post<WorkOrder>(`/api/v1/service/work-orders/${wo.id}/labor-lines`, { ...v, version: wo.version }))
  return (
    <Form form={form} layout="inline" initialValues={{ payer: 'CUSTOMER' }}
          onFinish={(v) => add.mutate(v, { onSuccess: () => form.resetFields(['operationId']) })}>
      <Form.Item name="operationId" rules={[{ required: true, message: 'İşlem seçin' }]} style={{ width: 460 }}>
        <Select showSearch optionFilterProp="label" placeholder="İşlem (süre bu modele göre)" loading={operations.isLoading}
                options={(operations.data ?? []).filter((o) => o.active).map((o) => ({
                  value: o.id, label: `${o.code} · ${o.name} · ${formatHours(o.hoursForModel ?? o.defaultHours)}`,
                }))} />
      </Form.Item>
      <Form.Item name="payer"><Select style={{ width: 130 }} options={payerOptions} /></Form.Item>
      <Button type="primary" htmlType="submit" icon={<PlusOutlined />} loading={add.isPending}>Ekle</Button>
    </Form>
  )
}

function AddPart({ wo }: { wo: WorkOrder }) {
  const [form] = Form.useForm<{ partId: string; quantity: number; payer: Payer }>()
  const [q, setQ] = useState('')
  const model = wo.vehicle.model
  const parts = useQuery({
    queryKey: ['catalog', 'parts', 'fitting', model.id, q],
    queryFn: () => api.get<PageResponse<Part>>(
      `/api/v1/catalog/parts?distributorId=${model.distributorId}&modelId=${model.id}&active=true&size=30&q=${encodeURIComponent(q)}`),
    // Seçimden sonra arama metni temizlenir; yeni liste gelene kadar eskisi kalsın ki seçim kaymasın.
    placeholderData: keepPreviousData,
  })
  const add = useWorkOrderMutation(wo,
    (v: { partId: string; quantity: number; payer: Payer }) =>
      api.post<WorkOrder>(`/api/v1/service/work-orders/${wo.id}/part-lines`, { ...v, version: wo.version }),
    (w) => (w.lines.at(-1)?.reserved ? 'Parça eklendi ve stokta ayrıldı' : 'Parça eklendi; depoda yeterli stok yok, “parça bekliyor” olarak işaretlendi'))
  return (
    <Form form={form} layout="inline" initialValues={{ payer: 'CUSTOMER', quantity: 1 }}
          onFinish={(v) => add.mutate(v, { onSuccess: () => form.resetFields(['partId', 'quantity']) })}>
      <Form.Item name="partId" rules={[{ required: true, message: 'Parça seçin' }]} style={{ width: 460 }}>
        <Select showSearch filterOption={false} onSearch={setQ} loading={parts.isFetching}
                placeholder="Bu modele uyan parçalar (kod ya da ad)"
                options={(parts.data?.content ?? []).map((p) => ({ value: p.id, label: `${p.code} · ${p.name} · ${formatMoney(p.listPrice)}` }))} />
      </Form.Item>
      <Form.Item name="quantity" rules={[{ required: true }]}><InputNumber min={1} max={999} style={{ width: 90 }} /></Form.Item>
      <Form.Item name="payer"><Select style={{ width: 130 }} options={payerOptions} /></Form.Item>
      <Button type="primary" htmlType="submit" icon={<PlusOutlined />} loading={add.isPending}>Ekle</Button>
    </Form>
  )
}

function Totals({ wo }: { wo: WorkOrder }) {
  const rows = (Object.keys(PAYER) as Payer[]).filter((p) => wo.totalsByPayer[p]).map((p) => ({ payer: p, ...wo.totalsByPayer[p]! }))
  const margin = wo.partsCost != null ? wo.total.parts - wo.partsCost : null
  return (
    <Card title="Toplamlar">
      <Row gutter={24}>
        <Col xs={24} lg={16}>
          <Table
            rowKey="payer"
            size="small"
            pagination={false}
            dataSource={rows}
            columns={[
              { title: 'Ödeyen', dataIndex: 'payer', render: (p: Payer) => <Tag color={PAYER[p].color}>{PAYER[p].label}</Tag> },
              { title: 'İşçilik', dataIndex: 'labor', align: 'right', render: formatMoney },
              { title: 'Parça', dataIndex: 'parts', align: 'right', render: formatMoney },
              { title: 'KDV', dataIndex: 'vat', align: 'right', render: formatMoney },
              { title: 'Toplam', dataIndex: 'gross', align: 'right', render: (v: number) => <b>{formatMoney(v)}</b> },
            ]}
          />
        </Col>
        <Col xs={24} lg={8}>
          <Space size="large" wrap>
            <Statistic title="Genel toplam (KDV dahil)" value={formatMoney(wo.total.gross)} />
            {margin != null && <Statistic title="Parça kârı (liste − FIFO maliyeti)" value={formatMoney(margin)} />}
          </Space>
        </Col>
      </Row>
    </Card>
  )
}
