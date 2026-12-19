import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import {
  Alert, App, Button, Card, Col, Descriptions, Empty, InputNumber, Input, Modal, Popconfirm, Row, Space, Statistic, Table, Tag, Typography,
} from 'antd'
import { ArrowLeftOutlined, DeleteOutlined, EditOutlined, RollbackOutlined, SendOutlined, WalletOutlined } from '@ant-design/icons'
import { useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { can, useMe } from '../../app/me'
import { api } from '../../shared/api/http'
import { useApiError } from '../../shared/ui/useApiError'
import { formatDate, formatMoney } from '../catalog/shared'
import { formatDateTime, formatQty } from '../inventory/shared'
import { MirrorOutlined } from './icons'
import { InvoiceFormModal } from './InvoiceFormModal'
import { PaymentModal } from './PaymentModal'
import { DIRECTION, EXPORT_STATUS, INVOICE_STATUS, INVOICE_TYPE, METHOD, PAYMENT_STATUS } from './labels'
import { SourceLink } from './shared'
import type { ExportRow, Invoice, InvoiceLine, InvoicePayment, InvoiceSummary } from './types'

/**
 * Fatura: taslakken düzenlenir ve kesilir; kesildikten sonra değişmez, yalnızca tahsil/ödeme ve iade ile kapanır.
 * Organizasyonlar arası faturada karşı tarafın defterindeki eşi (ayna) bağlantı olarak görünür.
 */
export function InvoiceDetailPage() {
  const { id } = useParams()
  const me = useMe()
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const showError = useApiError()
  const { message } = App.useApp()
  const [editing, setEditing] = useState(false)
  const [paying, setPaying] = useState(false)
  const [returning, setReturning] = useState(false)
  const invoice = useQuery({ queryKey: ['accounting', 'invoices', id], queryFn: () => api.get<Invoice>(`/api/v1/accounting/invoices/${id}`) })
  const i = invoice.data
  const own = i?.ownerId === me.data?.organization.id
  const canEdit = own && can(me.data, 'ACCOUNTING_INVOICES', 'EDIT')
  const canPay = own && can(me.data, 'ACCOUNTING_PAYMENTS', 'EDIT')
  const refresh = () => void queryClient.invalidateQueries({ queryKey: ['accounting'] })

  const issue = useMutation({
    mutationFn: () => api.post<Invoice>(`/api/v1/accounting/invoices/${id}/issue`, { version: i!.version }),
    onSuccess: (x) => {
      refresh()
      message.success(x.counterpartInvoiceId ? `${x.number} kesildi; karşı tarafın defterine ${x.counterpartNumber} olarak işlendi` : `${x.number} kesildi`)
    },
    onError: (e) => showError(e),
  })
  const remove = useMutation({
    mutationFn: () => api.delete(`/api/v1/accounting/invoices/${id}?version=${i!.version}`),
    onSuccess: () => { refresh(); message.success('Taslak silindi'); navigate('/accounting/invoices') },
    onError: (e) => showError(e),
  })

  if (!i) return <Card loading />
  const isReturn = i.type === 'SALES_RETURN' || i.type === 'PURCHASE_RETURN'
  const receivable = i.type === 'SALES' || i.type === 'PURCHASE_RETURN'

  return (
    <Space direction="vertical" size={16} style={{ width: '100%' }}>
      <Card
        title={
          <Space wrap>
            <Button type="text" icon={<ArrowLeftOutlined />} onClick={() => navigate('/accounting/invoices')} aria-label="Faturalara dön" />
            <span>{i.number ?? 'Fatura taslağı'}</span>
            <Tag color={INVOICE_TYPE[i.type].color}>{INVOICE_TYPE[i.type].label}</Tag>
            {i.status === 'DRAFT' ? <Tag>{INVOICE_STATUS.DRAFT.label}</Tag>
              : i.paymentStatus && <Tag color={PAYMENT_STATUS[i.paymentStatus].color}>{PAYMENT_STATUS[i.paymentStatus].label}</Tag>}
            {i.overdue && <Tag color="red">Vadesi geçti</Tag>}
            {i.status === 'ISSUED' && <ExportTag invoiceId={i.id} />}
          </Space>
        }
        extra={canEdit && (
          <Space wrap>
            {i.status === 'DRAFT' && <>
              <Button icon={<EditOutlined />} onClick={() => setEditing(true)}>Düzenle</Button>
              {i.sourceType === 'MANUAL' && (
                <Popconfirm title="Taslak silinsin mi?" okText="Sil" cancelText="Vazgeç" onConfirm={() => remove.mutate()}>
                  <Button danger icon={<DeleteOutlined />} loading={remove.isPending}>Sil</Button>
                </Popconfirm>
              )}
              <Popconfirm
                title="Fatura kesilsin mi?"
                description={<>Numara ve bugünün tarihi verilir; kesilen fatura değiştirilemez.{i.counterpartyOrganizationId && <><br />Karşı tarafın defterine de işlenecek.</>}</>}
                okText="Kes" cancelText="Vazgeç" onConfirm={() => issue.mutate()}>
                <Button type="primary" icon={<SendOutlined />} loading={issue.isPending}>Faturayı kes</Button>
              </Popconfirm>
            </>}
            {i.status === 'ISSUED' && !isReturn && <>
              {i.lines.some((l) => l.returnable > 0) && <Button icon={<RollbackOutlined />} onClick={() => setReturning(true)}>İade</Button>}
              {canPay && i.open > 0 && (
                <Button type="primary" icon={<WalletOutlined />} onClick={() => setPaying(true)}>{receivable ? 'Tahsil et' : 'Öde'}</Button>
              )}
            </>}
          </Space>
        )}
      >
        {i.status === 'DRAFT' && i.sourceType !== 'MANUAL' && (
          <Alert type="info" showIcon style={{ marginBottom: 16 }}
                 title="Bu taslak olaydan oluştu: satırları kaynak belgeden gelir ve değiştirilemez. Vade ve notu düzenleyip kesebilirsiniz." />
        )}
        {i.mirror && (
          <Alert type="info" showIcon icon={<MirrorOutlined />} style={{ marginBottom: 16 }}
                 title={<>Ayna fatura: <b>{i.counterpartyName}</b> tarafından {i.counterpartNumber} numarasıyla kesildi, bu deftere kendiliğinden işlendi.</>} />
        )}
        <Row gutter={24}>
          <Col xs={24} lg={14}>
            <Descriptions column={{ xs: 1, md: 2 }} size="small">
              <Descriptions.Item label="Cari"><Link to={`/accounting/accounts/${i.accountId}`}>{i.counterpartyName}</Link></Descriptions.Item>
              <Descriptions.Item label="Vergi no">{i.counterpartyTaxNumber}</Descriptions.Item>
              <Descriptions.Item label="Kaynak"><SourceLink type={i.sourceType} id={i.sourceId} number={i.sourceNumber} /></Descriptions.Item>
              <Descriptions.Item label="Defter">{i.ownerName}</Descriptions.Item>
              <Descriptions.Item label="Fatura tarihi">{formatDate(i.issueDate) || '—'}</Descriptions.Item>
              <Descriptions.Item label="Vade">{i.dueDate ? `${formatDate(i.dueDate)} (${i.paymentTermDays} gün)` : `${i.paymentTermDays} gün`}</Descriptions.Item>
              {i.counterpartInvoiceId && !i.mirror && (
                <Descriptions.Item label="Karşı taraftaki kaydı"><Typography.Text code>{i.counterpartNumber}</Typography.Text></Descriptions.Item>
              )}
              {i.originalInvoiceId && (
                <Descriptions.Item label="İade edilen fatura"><Link to={`/accounting/invoices/${i.originalInvoiceId}`}>{i.originalNumber}</Link></Descriptions.Item>
              )}
              {i.note && <Descriptions.Item label="Not" span={2}>{i.note}</Descriptions.Item>}
              {i.issuedAt && <Descriptions.Item label="Kesildi">{formatDateTime(i.issuedAt)}</Descriptions.Item>}
            </Descriptions>
          </Col>
          <Col xs={12} lg={5}><Statistic title="Genel toplam" value={formatMoney(i.gross)} /></Col>
          {i.status === 'ISSUED' && !isReturn && (
            <Col xs={12} lg={5}>
              <Statistic title="Açık" value={formatMoney(i.open)} styles={{ content: { color: i.open > 0 ? (i.overdue ? '#cf1322' : undefined) : '#389e0d' } }} />
            </Col>
          )}
        </Row>
      </Card>

      <Card title="Satırlar">
        <Table<InvoiceLine>
          rowKey="id"
          size="small"
          dataSource={i.lines}
          pagination={false}
          columns={[
            { title: 'Kod', dataIndex: 'code', width: 130 },
            { title: 'Açıklama', dataIndex: 'description' },
            { title: 'Miktar', dataIndex: 'quantity', width: 90, align: 'right', render: formatQty },
            { title: 'Birim fiyat', dataIndex: 'unitPrice', width: 130, align: 'right', render: formatMoney },
            { title: 'KDV', dataIndex: 'vatRate', width: 70, align: 'right', render: (r: number) => `%${r}` },
            { title: 'Tutar', dataIndex: 'net', width: 130, align: 'right', render: formatMoney },
            ...(i.status === 'ISSUED' && !isReturn ? [{
              title: 'İade', dataIndex: 'returnedQuantity', width: 80, align: 'right' as const,
              render: (q: number) => (q > 0 ? <Tag color="orange">{formatQty(q)}</Tag> : ''),
            }] : []),
          ]}
          summary={() => (
            <>
              <Table.Summary.Row>
                <Table.Summary.Cell index={0} colSpan={5} align="right">Ara toplam</Table.Summary.Cell>
                <Table.Summary.Cell index={1} align="right">{formatMoney(i.net)}</Table.Summary.Cell>
              </Table.Summary.Row>
              <Table.Summary.Row>
                <Table.Summary.Cell index={0} colSpan={5} align="right">KDV</Table.Summary.Cell>
                <Table.Summary.Cell index={1} align="right">{formatMoney(i.vat)}</Table.Summary.Cell>
              </Table.Summary.Row>
              <Table.Summary.Row>
                <Table.Summary.Cell index={0} colSpan={5} align="right"><b>Genel toplam</b></Table.Summary.Cell>
                <Table.Summary.Cell index={1} align="right"><b>{formatMoney(i.gross)}</b></Table.Summary.Cell>
              </Table.Summary.Row>
            </>
          )}
        />
      </Card>

      {i.status === 'ISSUED' && !isReturn && (
        <Row gutter={16}>
          <Col xs={24} lg={12}>
            <Card title={receivable ? 'Tahsilatlar' : 'Ödemeler'} size="small">
              {i.payments.length ? (
                <Table<InvoicePayment>
                  rowKey="paymentId" size="small" pagination={false} dataSource={i.payments}
                  columns={[
                    { title: 'No', dataIndex: 'number', render: (n: string) => <Typography.Text code>{n}</Typography.Text> },
                    { title: 'Tarih', dataIndex: 'date', render: formatDate },
                    { title: 'Yöntem', dataIndex: 'method', render: (m: keyof typeof METHOD) => METHOD[m] },
                    { title: 'Tür', dataIndex: 'direction', render: (d: keyof typeof DIRECTION) => <Tag color={DIRECTION[d].color}>{DIRECTION[d].label}</Tag> },
                    { title: 'Bu faturaya', dataIndex: 'amount', align: 'right', render: formatMoney },
                  ]}
                />
              ) : <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description="Henüz yok" />}
            </Card>
          </Col>
          <Col xs={24} lg={12}>
            <Card title="İadeler" size="small">
              {i.returns.length ? (
                <Table<InvoiceSummary>
                  rowKey="id" size="small" pagination={false} dataSource={i.returns}
                  onRow={(r) => ({ onClick: () => navigate(`/accounting/invoices/${r.id}`), style: { cursor: 'pointer' } })}
                  columns={[
                    { title: 'No', dataIndex: 'number', render: (n: string) => <Typography.Text code>{n}</Typography.Text> },
                    { title: 'Tarih', dataIndex: 'issueDate', render: formatDate },
                    { title: 'Tutar', dataIndex: 'gross', align: 'right', render: formatMoney },
                  ]}
                />
              ) : <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description="Henüz yok" />}
            </Card>
          </Col>
        </Row>
      )}

      {editing && <InvoiceFormModal invoice={i} onClose={() => setEditing(false)} onSaved={refresh} />}
      {paying && (
        <PaymentModal onClose={() => setPaying(false)}
                      preset={{ direction: receivable ? 'RECEIPT' : 'DISBURSEMENT', accountId: i.accountId, accountName: i.counterpartyName, invoiceId: i.id, amount: i.open }} />
      )}
      {returning && <ReturnModal invoice={i} onClose={() => setReturning(false)} onDone={(r) => navigate(`/accounting/invoices/${r.id}`)} />}
    </Space>
  )
}

/** Dış muhasebe programına aktarım durumu (kesimden birkaç saniye sonra oluşur). */
function ExportTag({ invoiceId }: { invoiceId: string }) {
  const me = useMe()
  const enabled = can(me.data, 'ACCOUNTING_EXPORTS')
  const exp = useQuery({
    queryKey: ['accounting', 'exports', invoiceId],
    queryFn: () => api.get<ExportRow>(`/api/v1/accounting/exports/${invoiceId}`),
    enabled,
    retry: false,
    refetchInterval: (q) => (q.state.data?.status === 'EXPORTED' || q.state.data?.status === 'FAILED' ? false : 2000),
  })
  if (!enabled) return null
  const e = exp.data
  if (!e) return <Tag>Aktarım bekleniyor</Tag>
  return (
    <Link to={`/accounting/exports`}>
      <Tag color={EXPORT_STATUS[e.status].color}>Muhasebe: {EXPORT_STATUS[e.status].label}{e.externalRef ? ` · ${e.externalRef}` : ''}</Tag>
    </Link>
  )
}

/** İade: her satır için iade edilecek miktar (en çok kalan miktar kadar). İade faturası hemen kesilir. */
function ReturnModal({ invoice, onClose, onDone }: { invoice: Invoice; onClose: () => void; onDone: (r: Invoice) => void }) {
  const [quantities, setQuantities] = useState<Record<string, number>>({})
  const [note, setNote] = useState('')
  const queryClient = useQueryClient()
  const showError = useApiError()
  const { message } = App.useApp()
  const lines = Object.entries(quantities).filter(([, q]) => q > 0)
  const gross = invoice.lines.reduce((s, l) => {
    const q = quantities[l.id] ?? 0
    const net = Math.round(q * l.unitPrice * 100) / 100
    return s + net + Math.round(net * l.vatRate) / 100
  }, 0)
  const save = useMutation({
    mutationFn: () => api.post<Invoice>(`/api/v1/accounting/invoices/${invoice.id}/returns`,
      { version: invoice.version, note: note || undefined, lines: lines.map(([lineId, quantity]) => ({ lineId, quantity })) }),
    onSuccess: (r) => {
      void queryClient.invalidateQueries({ queryKey: ['accounting'] })
      message.success(`${r.number} iade faturası kesildi`)
      onDone(r)
      onClose()
    },
    onError: (e) => showError(e),
  })
  return (
    <Modal open width={760} title={`${invoice.number} iadesi`} okText="İade faturasını kes" cancelText="Vazgeç" onCancel={onClose}
           okButtonProps={{ disabled: lines.length === 0 }} confirmLoading={save.isPending} onOk={() => save.mutate()}>
      <Table<InvoiceLine>
        rowKey="id" size="small" pagination={false} dataSource={invoice.lines.filter((l) => l.returnable > 0)}
        columns={[
          { title: 'Açıklama', dataIndex: 'description' },
          { title: 'Kalan', dataIndex: 'returnable', width: 80, align: 'right', render: formatQty },
          { title: 'Birim fiyat', dataIndex: 'unitPrice', width: 120, align: 'right', render: formatMoney },
          {
            title: 'İade miktarı', width: 140,
            render: (_, l) => <InputNumber min={0} max={l.returnable} value={quantities[l.id]} style={{ width: '100%' }}
                                           onChange={(v) => setQuantities((q) => ({ ...q, [l.id]: v ?? 0 }))} />,
          },
        ]}
      />
      <Input.TextArea style={{ marginTop: 16 }} rows={2} maxLength={1000} placeholder="İade nedeni (isteğe bağlı)" value={note} onChange={(e) => setNote(e.target.value)} />
      <div style={{ textAlign: 'right', marginTop: 12 }}>İade tutarı (KDV dahil): <b>{formatMoney(gross)}</b></div>
      {invoice.counterpartInvoiceId && <Alert type="info" showIcon style={{ marginTop: 12 }} title="İade, karşı tarafın defterine de işlenir." />}
    </Modal>
  )
}
