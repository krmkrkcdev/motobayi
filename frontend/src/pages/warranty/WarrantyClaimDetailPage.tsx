import { ArrowLeftOutlined } from '@ant-design/icons'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import {
  Alert, App, Button, Card, Col, Descriptions, Form, Input, InputNumber, Modal, Result, Row, Select, Space, Spin, Statistic, Table,
  Tag, Timeline, Typography,
} from 'antd'
import { useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { can, useMe } from '../../app/me'
import { api, ApiError } from '../../shared/api/http'
import { useApiError } from '../../shared/ui/useApiError'
import { usePinnedRight } from '../../shared/ui/usePinnedRight'
import { formatDate, formatHours, formatMoney } from '../catalog/shared'
import { formatDateTime } from '../inventory/shared'
import { formatKm } from '../service/shared'
import { ACTION, CLAIM_STATUS, COVERAGE, daysLeft, DECISION } from './shared'
import type { Claim, ClaimLine, LineDecision } from './types'
import { InvoiceNotice } from '../accounting/shared'

/**
 * Garanti başvurusu: iş emrinin garanti satırları, kural kontrolünün sonucu, distribütörün satır kararları
 * ve bayi ile distribütör arasındaki yazışma.
 */
export function WarrantyClaimDetailPage() {
  const { id } = useParams<{ id: string }>()
  const navigate = useNavigate()
  const me = useMe()
  const claim = useQuery({
    queryKey: ['warranty', 'claim', id],
    queryFn: () => api.get<Claim>(`/api/v1/warranty/claims/${id}`),
    retry: false,
  })

  if (claim.error instanceof ApiError && [403, 404].includes(claim.error.problem.status)) {
    return <Result status="404" title="Başvuru bulunamadı" extra={<Button onClick={() => navigate('/warranty/claims')}>Listeye dön</Button>} />
  }
  if (!claim.data) return <Spin style={{ display: 'block', marginTop: 80 }} />

  const c = claim.data
  const dealer = me.data?.organization.id === c.dealerId && can(me.data, 'WARRANTY_CLAIMS', 'EDIT')
  const distributor = me.data?.organization.id === c.distributorId && can(me.data, 'WARRANTY_CLAIMS', 'APPROVE')
  const decided = c.status === 'APPROVED' || c.status === 'PARTIALLY_APPROVED' || c.status === 'REJECTED'

  return (
    <Space direction="vertical" size="middle" style={{ width: '100%' }}>
      <Card
        title={
          <Space>
            <Button type="text" icon={<ArrowLeftOutlined />} onClick={() => navigate('/warranty/claims')} />
            <Typography.Text code style={{ fontSize: 16 }}>{c.number}</Typography.Text>
            <Tag color={CLAIM_STATUS[c.status].color}>{CLAIM_STATUS[c.status].label}</Tag>
          </Space>
        }
        extra={<Actions claim={c} dealer={dealer} distributor={distributor} />}
      >
        <Notice claim={c} />
        <InvoiceNotice sourceId={c.id} style={{ marginBottom: 16 }} waitingText="Garanti faturası taslağı hazırlanıyor…"
                       expected={(c.status === 'APPROVED' || c.status === 'PARTIALLY_APPROVED') && (c.approvedGross ?? 0) > 0} />
        <Descriptions size="small" bordered column={{ xs: 1, md: 2, xl: 3 }}
          items={[
            { label: 'İş emri', children: <Link to={`/service/work-orders/${c.workOrderId}`}>{c.workOrderNumber}</Link> },
            { label: 'Bayi', children: c.dealerName },
            { label: 'Distribütör', children: c.distributorName },
            { label: 'Araç', children: c.modelName },
            { label: 'Şasi no', children: <Typography.Text copyable style={{ fontFamily: 'monospace' }}>{c.vin}</Typography.Text> },
            { label: 'Km', children: formatKm(c.km) },
            { label: 'Garanti başlangıcı', children: formatDate(c.warrantyStart) },
            { label: 'Onarım', children: formatDateTime(c.repairedAt) },
            { label: 'Son gönderim günü', children: formatDate(c.submitDeadline) },
            ...(c.submittedAt ? [{ label: 'Gönderim', children: formatDateTime(c.submittedAt) }] : []),
            ...(c.decidedAt ? [{ label: 'Karar', children: formatDateTime(c.decidedAt) }] : []),
            { label: 'Şikâyet', children: c.complaint, span: 'filled' as const },
            ...(c.diagnosis ? [{ label: 'Teşhis', children: c.diagnosis, span: 'filled' as const }] : []),
          ]} />
      </Card>

      <Card title="Talep edilen satırlar">
        <Lines claim={c} />
        <Row gutter={24} style={{ marginTop: 16 }}>
          <Col><Statistic title="Talep (KDV hariç)" value={formatMoney(c.claimedNet)} /></Col>
          <Col><Statistic title="Talep (KDV dahil)" value={formatMoney(c.claimedGross)} /></Col>
          {decided && <Col><Statistic title="Onaylanan (KDV hariç)" value={formatMoney(c.approvedNet)} /></Col>}
          {decided && <Col><Statistic title="Onaylanan (KDV dahil)" value={formatMoney(c.approvedGross)} /></Col>}
        </Row>
      </Card>

      <Card title="Yazışma geçmişi">
        <Timeline items={c.history.map((e) => ({
          color: ACTION[e.action].color,
          title: `${ACTION[e.action].label} · ${formatDateTime(e.at)}${e.actorName ? ` · ${e.actorName}` : ''}`,
          content: e.note,
        }))} />
      </Card>
    </Space>
  )
}

/** Sıradaki adımı ve kimde olduğunu söyleyen uyarı. */
function Notice({ claim: c }: { claim: Claim }) {
  const lastQuestion = c.history.findLast((e) => e.action === 'INFO_REQUESTED')
  if (c.status === 'DRAFT') {
    const left = daysLeft(c.submitDeadline)
    return c.expired
      ? <Alert type="error" showIcon style={{ marginBottom: 16 }} title={`Gönderme süresi ${formatDate(c.submitDeadline)} tarihinde doldu`}
               description="Distribütör politikası gereği bu başvuru artık gönderilemez." />
      : <Alert type={left <= 5 ? 'warning' : 'info'} showIcon style={{ marginBottom: 16 }}
               title={`Taslak: son gönderim günü ${formatDate(c.submitDeadline)} (${left} gün kaldı)`}
               description="Satırları kontrol edin, gerekirse distribütöre bir not ekleyip gönderin." />
  }
  if (c.status === 'INFO_REQUESTED' && lastQuestion) {
    return <Alert type="warning" showIcon style={{ marginBottom: 16 }}
                  title={`Distribütör ek bilgi istedi (${lastQuestion.actorName ?? ''} · ${formatDateTime(lastQuestion.at)})`}
                  description={lastQuestion.note} />
  }
  return null
}

function useClaimMutation<V>(claim: Claim, fn: (v: V) => Promise<Claim>, success: (c: Claim) => string) {
  const queryClient = useQueryClient()
  const onError = useApiError()
  const { message } = App.useApp()
  return useMutation({
    mutationFn: fn,
    onSuccess: (c) => {
      queryClient.setQueryData(['warranty', 'claim', claim.id], c)
      void queryClient.invalidateQueries({ queryKey: ['warranty', 'claims'] })
      message.success(success(c))
    },
    onError: (e) => {
      onError(e)
      if (e instanceof ApiError && e.problem.status === 409) void queryClient.invalidateQueries({ queryKey: ['warranty', 'claim', claim.id] })
    },
  })
}

type Asking = 'submit' | 'respond' | 'request-info' | 'decision'

function Actions({ claim: c, dealer, distributor }: { claim: Claim; dealer: boolean; distributor: boolean }) {
  const [asking, setAsking] = useState<Asking>()
  const close = () => setAsking(undefined)
  const text = useClaimMutation(c,
    ({ action, text }: { action: 'submit' | 'respond' | 'request-info'; text?: string }) =>
      api.post<Claim>(`/api/v1/warranty/claims/${c.id}/${action}`,
        action === 'submit' ? { version: c.version, note: text } : { version: c.version, text }),
    (x) => `Durum: ${CLAIM_STATUS[x.status].label}`)
  const buttons = [
    dealer && c.status === 'DRAFT' && !c.expired && <Button key="submit" type="primary" onClick={() => setAsking('submit')}>Distribütöre gönder</Button>,
    dealer && c.status === 'INFO_REQUESTED' && <Button key="respond" type="primary" onClick={() => setAsking('respond')}>Yanıtla</Button>,
    distributor && c.status === 'SUBMITTED' && <Button key="decide" type="primary" onClick={() => setAsking('decision')}>Karar ver</Button>,
    distributor && c.status === 'SUBMITTED' && <Button key="info" onClick={() => setAsking('request-info')}>Ek bilgi iste</Button>,
  ].filter(Boolean)
  const texts = {
    submit: { title: 'Başvuruyu gönder', label: 'Not', placeholder: 'İsteğe bağlı (ör. arızanın oluşma şekli)', ok: 'Gönder', required: false },
    respond: { title: 'Distribütöre yanıt', label: 'Yanıt', placeholder: 'Ör. Arıza kodu P0335; fotoğraf iş emrine eklendi', ok: 'Yanıtla', required: true },
    'request-info': { title: 'Bayiden ek bilgi iste', label: 'Soru', placeholder: 'Ör. Arıza kodunu ve km fotoğrafını ekleyin', ok: 'Gönder', required: true },
  }
  return (
    <>
      <Space wrap>{buttons}</Space>
      {asking && asking !== 'decision' && (
        <TextModal {...texts[asking]} loading={text.isPending} onCancel={close}
                   onOk={(t) => text.mutate({ action: asking, text: t || undefined }, { onSuccess: close })} />
      )}
      {asking === 'decision' && <DecisionModal claim={c} onClose={close} />}
    </>
  )
}

function TextModal(p: {
  title: string; label: string; placeholder: string; ok: string; required: boolean; loading: boolean
  onOk: (text: string) => void; onCancel: () => void
}) {
  const [form] = Form.useForm<{ text: string }>()
  return (
    <Modal open title={p.title} okText={p.ok} cancelText="Vazgeç" confirmLoading={p.loading} onOk={() => form.submit()} onCancel={p.onCancel}>
      <Form form={form} layout="vertical" onFinish={(v) => p.onOk(v.text ?? '')}>
        <Form.Item name="text" label={p.label} rules={[{ required: p.required, whitespace: true, message: `${p.label} gerekli` }]}>
          <Input.TextArea rows={3} maxLength={2000} placeholder={p.placeholder} autoFocus />
        </Form.Item>
      </Form>
    </Modal>
  )
}

interface DecisionForm {
  note?: string
  lines: { lineId?: string; decision: LineDecision; approvedAmount?: number; note?: string }[]
}

/**
 * Satır satır karar. Varsayılan "tam onay"; kural dışı satırlar (süre ya da km aşılmış) "red" ile başlar ama
 * distribütör iyi niyet onayı verebilir. Kısmi onayda tutar ve gerekçe, redde gerekçe zorunlu.
 */
function DecisionModal({ claim: c, onClose }: { claim: Claim; onClose: () => void }) {
  const [form] = Form.useForm<DecisionForm>()
  const decide = useClaimMutation(c,
    (v: DecisionForm) => api.post<Claim>(`/api/v1/warranty/claims/${c.id}/decision`, { ...v, version: c.version }),
    (x) => `Karar kaydedildi: ${CLAIM_STATUS[x.status].label}`)
  const initial: DecisionForm = {
    lines: c.lines.map((l) => ({ lineId: l.id, decision: l.covered ? 'APPROVED' : 'REJECTED' })),
  }
  return (
    <Modal open width={1100} title="Garanti kararı" okText="Kararı kaydet" cancelText="Vazgeç" confirmLoading={decide.isPending}
           onOk={() => form.submit()} onCancel={onClose}>
      <Form form={form} initialValues={initial}
            onFinish={(v) => decide.mutate(
              // Form yalnızca Form.Item'ı olan alanları döndürür: satır kimliği sıradan eklenir.
              { ...v, lines: v.lines.map((l, i) => ({ ...l, lineId: c.lines[i].id })) }, { onSuccess: onClose })}>
        <Form.List name="lines">
          {(fields) => (
            <Table
              rowKey="key"
              size="small"
              pagination={false}
              dataSource={fields}
              columns={[
                { title: 'Satır', width: 260, render: (_, f) => <LineLabel line={c.lines[f.name]} /> },
                { title: 'Talep', width: 120, align: 'right', render: (_, f) => formatMoney(c.lines[f.name].claimedNet) },
                {
                  title: 'Karar', width: 150, render: (_, f) => (
                    <Form.Item name={[f.name, 'decision']} noStyle>
                      <Select style={{ width: 140 }}
                              options={Object.entries(DECISION).map(([value, d]) => ({ value, label: d.label }))} />
                    </Form.Item>
                  ),
                },
                {
                  title: 'Onaylanan tutar', width: 160, render: (_, f) => (
                    <Form.Item noStyle shouldUpdate>
                      {() => form.getFieldValue(['lines', f.name, 'decision']) === 'PARTIAL' && (
                        <Form.Item name={[f.name, 'approvedAmount']} style={{ margin: 0 }}
                                   rules={[{ required: true, message: 'Tutar gerekli' }]}>
                          <InputNumber min={0.01} max={c.lines[f.name].claimedNet - 0.01} precision={2} suffix="₺" style={{ width: 140 }} />
                        </Form.Item>
                      )}
                    </Form.Item>
                  ),
                },
                {
                  title: 'Gerekçe', render: (_, f) => (
                    <Form.Item noStyle shouldUpdate>
                      {() => {
                        const needed = form.getFieldValue(['lines', f.name, 'decision']) !== 'APPROVED'
                        return (
                          <Form.Item name={[f.name, 'note']} style={{ margin: 0 }}
                                     rules={[{ required: needed, whitespace: true, message: 'Kısmi onay ve redde gerekçe zorunlu' }]}>
                            <Input maxLength={1000} placeholder={needed ? 'Zorunlu' : 'İsteğe bağlı'} />
                          </Form.Item>
                        )
                      }}
                    </Form.Item>
                  ),
                },
              ]}
            />
          )}
        </Form.List>
        <Form.Item name="note" label="Bayiye not" style={{ marginTop: 16 }}>
          <Input.TextArea rows={2} maxLength={2000} placeholder="İsteğe bağlı" />
        </Form.Item>
      </Form>
    </Modal>
  )
}

function LineLabel({ line: l }: { line: ClaimLine }) {
  return (
    <>
      <Typography.Text code>{l.code}</Typography.Text> {l.name}
      <br />
      <CoverageTag line={l} />
    </>
  )
}

function CoverageTag({ line: l }: { line: ClaimLine }) {
  const cov = COVERAGE[l.coverageReason]
  const detail = [l.coverageExpiresOn && `bitiş ${formatDate(l.coverageExpiresOn)}`, l.coverageMaxKm && `en çok ${formatKm(l.coverageMaxKm)}`]
    .filter(Boolean).join(', ')
  return <Tag color={cov.color} title={detail}>{cov.label}{detail && ` · ${detail}`}</Tag>
}

function Lines({ claim: c }: { claim: Claim }) {
  const pinned = usePinnedRight()
  return (
    <Table<ClaimLine>
      rowKey="id"
      size="small"
      pagination={false}
      scroll={{ x: 930 }}
      dataSource={c.lines}
      columns={[
        { title: 'Tür', dataIndex: 'type', width: 80, render: (t: ClaimLine['type']) => (t === 'LABOR' ? <Tag color="cyan">İşçilik</Tag> : <Tag color="geekblue">Parça</Tag>) },
        { title: 'İşlem / parça ve garanti kuralı', width: 300, render: (_, l) => <LineLabel line={l} /> },
        { title: 'Miktar', width: 80, align: 'right', render: (_, l) => (l.type === 'LABOR' ? formatHours(l.quantity) : l.quantity) },
        { title: 'Birim fiyat', dataIndex: 'unitPrice', width: 95, align: 'right', render: formatMoney },
        { title: 'Talep (KDV hariç)', dataIndex: 'claimedNet', width: 125, align: 'right', render: formatMoney },
        {
          title: 'Karar', dataIndex: 'decision', fixed: pinned, width: 145,
          render: (d: LineDecision | null, l) => d && (
            <>
              <Tag color={DECISION[d].color}>{DECISION[d].label}</Tag>
              {l.decisionNote && <div><Typography.Text type="secondary" style={{ fontSize: 12 }}>{l.decisionNote}</Typography.Text></div>}
            </>
          ),
        },
        { title: 'Onaylanan', dataIndex: 'approvedNet', fixed: pinned, width: 105, align: 'right', render: formatMoney },
      ]}
    />
  )
}
