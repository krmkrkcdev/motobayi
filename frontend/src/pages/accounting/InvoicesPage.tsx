import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { Button, Card, Input, Segmented, Select, Space, Switch, Table, Tag, Tooltip, Typography } from 'antd'
import { PlusOutlined } from '@ant-design/icons'
import { MirrorOutlined } from './icons'
import { useState } from 'react'
import { useNavigate, useSearchParams } from 'react-router-dom'
import { can, useMe } from '../../app/me'
import { api, type PageResponse } from '../../shared/api/http'
import { usePinnedRight } from '../../shared/ui/usePinnedRight'
import { formatDate, formatMoney } from '../catalog/shared'
import { InvoiceFormModal } from './InvoiceFormModal'
import { INVOICE_STATUS, INVOICE_TYPE, PAYMENT_STATUS, SOURCE } from './labels'
import type { InvoiceStatus, InvoiceSummary, InvoiceType, PaymentStatus } from './types'

const GROUPS: Record<string, InvoiceType[]> = {
  ALL: [],
  SALES: ['SALES'],
  PURCHASE: ['PURCHASE'],
  RETURNS: ['SALES_RETURN', 'PURCHASE_RETURN'],
}

/** Faturalar: satış, alış ve iadeler. Taslaklar en üstte; kesilenler kesim tarihine göre. */
export function InvoicesPage() {
  const me = useMe()
  const navigate = useNavigate()
  const pinned = usePinnedRight()
  const [search] = useSearchParams()
  const accountId = search.get('accountId')
  const platform = me.data?.organization.type === 'PLATFORM'
  const canEdit = can(me.data, 'ACCOUNTING_INVOICES', 'EDIT') && !platform
  const [group, setGroup] = useState('ALL')
  const [status, setStatus] = useState<InvoiceStatus>()
  const [paymentStatus, setPaymentStatus] = useState<PaymentStatus>()
  const [overdue, setOverdue] = useState(false)
  const [q, setQ] = useState('')
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(20)
  const [creating, setCreating] = useState(false)

  const params = new URLSearchParams({ page: String(page), size: String(size) })
  GROUPS[group].forEach((t) => params.append('type', t))
  if (status) params.set('status', status)
  if (paymentStatus) params.set('paymentStatus', paymentStatus)
  if (overdue) params.set('overdue', 'true')
  if (accountId) params.set('accountId', accountId)
  if (q) params.set('q', q)
  const list = useQuery({
    queryKey: ['accounting', 'invoices', params.toString()],
    queryFn: () => api.get<PageResponse<InvoiceSummary>>(`/api/v1/accounting/invoices?${params}`),
    placeholderData: keepPreviousData,
  })
  const reset = () => setPage(0)

  return (
    <Card className="page-card" title="Faturalar" extra={canEdit && <Button type="primary" icon={<PlusOutlined />} onClick={() => setCreating(true)}>Yeni fatura</Button>}>
      <Space wrap style={{ marginBottom: 16 }}>
        <Segmented<string> value={group} onChange={(v) => { setGroup(v); reset() }}
                   options={[{ value: 'ALL', label: 'Tümü' }, { value: 'SALES', label: 'Satış' }, { value: 'PURCHASE', label: 'Alış' },
                     { value: 'RETURNS', label: 'İadeler' }]} />
        <Select<InvoiceStatus> allowClear placeholder="Durum" style={{ width: 140 }} value={status} onChange={(v) => { setStatus(v); reset() }}
                               options={Object.entries(INVOICE_STATUS).map(([value, s]) => ({ value: value as InvoiceStatus, label: s.label }))} />
        <Select<PaymentStatus> allowClear placeholder="Ödeme durumu" style={{ width: 170 }} value={paymentStatus}
                               onChange={(v) => { setPaymentStatus(v); reset() }}
                               options={Object.entries(PAYMENT_STATUS).map(([value, s]) => ({ value: value as PaymentStatus, label: s.label }))} />
        <Space><Switch checked={overdue} onChange={(v) => { setOverdue(v); reset() }} /> Vadesi geçmiş</Space>
        <Input.Search allowClear placeholder="Fatura no, cari ya da kaynak belge" style={{ width: 300 }} onSearch={(v) => { setQ(v.trim()); reset() }} />
        {accountId && <Tag closable onClose={() => navigate('/accounting/invoices')}>Tek cari</Tag>}
      </Space>
      <Table<InvoiceSummary>
        rowKey="id"
        size="middle"
        scroll={{ x: 930 }}
        loading={list.isFetching}
        dataSource={list.data?.content}
        onRow={(i) => ({ onClick: () => navigate(`/accounting/invoices/${i.id}`), style: { cursor: 'pointer' } })}
        pagination={{
          current: page + 1, pageSize: size, total: list.data?.totalElements, showTotal: (t) => `Toplam ${t} fatura`,
          onChange: (p, s) => { setPage(p - 1); setSize(s) },
        }}
        columns={[
          {
            title: 'No', dataIndex: 'number', width: 145,
            render: (n: string | undefined, i) => (
              <Space size={4}>
                {n ? <Typography.Text code style={{ whiteSpace: 'nowrap' }}>{n}</Typography.Text> : <Typography.Text type="secondary">taslak</Typography.Text>}
                {i.mirror && <Tooltip title="Ayna fatura: karşı tarafın kestiği faturanın bu defterdeki kaydı"><MirrorOutlined /></Tooltip>}
              </Space>
            ),
          },
          { title: 'Tür', dataIndex: 'type', width: 100, render: (t: InvoiceType) => <Tag color={INVOICE_TYPE[t].color}>{INVOICE_TYPE[t].label}</Tag> },
          { title: 'Tarih', dataIndex: 'issueDate', width: 95, render: formatDate },
          ...(platform ? [{ title: 'Defter', dataIndex: 'ownerName', width: 140 }] : []),
          {
            title: 'Cari', width: 165,
            render: (_: unknown, i: InvoiceSummary) => (
              <>
                {i.counterpartyName}
                <br />
                <Typography.Text type="secondary" style={{ fontSize: 12 }}>{SOURCE[i.sourceType]}{i.sourceNumber ? ` · ${i.sourceNumber}` : ''}</Typography.Text>
              </>
            ),
          },
          {
            title: 'Vade', dataIndex: 'dueDate', width: 100,
            render: (d: string | undefined, i: InvoiceSummary) => (i.overdue ? <Tag color="red">{formatDate(d)}</Tag> : formatDate(d)),
          },
          { title: 'Toplam', dataIndex: 'gross', fixed: pinned, width: 110, align: 'right' as const, render: formatMoney },
          { title: 'Açık', dataIndex: 'open', fixed: pinned, width: 100, align: 'right' as const, render: (o: number, i: InvoiceSummary) => (i.status === 'ISSUED' && o > 0 ? formatMoney(o) : '') },
          {
            title: 'Durum', fixed: pinned, width: 115,
            render: (_: unknown, i: InvoiceSummary) => (i.status === 'DRAFT'
              ? <Tag>{INVOICE_STATUS.DRAFT.label}</Tag>
              : i.paymentStatus ? <Tag color={PAYMENT_STATUS[i.paymentStatus].color}>{PAYMENT_STATUS[i.paymentStatus].label}</Tag>
                : <Tag color="processing">Kesildi</Tag>),
          },
        ]}
      />
      {creating && <InvoiceFormModal onClose={() => setCreating(false)} onSaved={(i) => navigate(`/accounting/invoices/${i.id}`)} />}
    </Card>
  )
}
