import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { Button, Card, Descriptions, Drawer, Input, Segmented, Space, Table, Tag, Typography } from 'antd'
import { PlusOutlined } from '@ant-design/icons'
import { useState } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import { can, useMe } from '../../app/me'
import { api, type PageResponse } from '../../shared/api/http'
import { usePinnedRight } from '../../shared/ui/usePinnedRight'
import { formatDate, formatMoney } from '../catalog/shared'
import { formatDateTime } from '../inventory/shared'
import { PaymentModal } from './PaymentModal'
import { DIRECTION, METHOD } from './labels'
import type { Payment, PaymentDirection, PaymentMethod, PaymentSummary } from './types'

/** Tahsilat ve ödemeler. Kayıt değiştirilmez; yanlış kayıt ters yönlü yeni kayıtla düzeltilir. */
export function PaymentsPage() {
  const me = useMe()
  const pinned = usePinnedRight()
  const [search, setSearch] = useSearchParams()
  const opened = search.get('open')
  const platform = me.data?.organization.type === 'PLATFORM'
  const canEdit = can(me.data, 'ACCOUNTING_PAYMENTS', 'EDIT') && !platform
  const [direction, setDirection] = useState<PaymentDirection | 'ALL'>('ALL')
  const [q, setQ] = useState('')
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(20)
  const [creating, setCreating] = useState(false)

  const params = new URLSearchParams({ page: String(page), size: String(size) })
  if (direction !== 'ALL') params.set('direction', direction)
  if (q) params.set('q', q)
  const list = useQuery({
    queryKey: ['accounting', 'payments', params.toString()],
    queryFn: () => api.get<PageResponse<PaymentSummary>>(`/api/v1/accounting/payments?${params}`),
    placeholderData: keepPreviousData,
  })

  return (
    <Card className="page-card" title="Tahsilat ve Ödemeler"
          extra={canEdit && <Button type="primary" icon={<PlusOutlined />} onClick={() => setCreating(true)}>Yeni kayıt</Button>}>
      <Space wrap style={{ marginBottom: 16 }}>
        <Segmented<PaymentDirection | 'ALL'> value={direction} onChange={(v) => { setDirection(v); setPage(0) }}
                   options={[{ value: 'ALL', label: 'Tümü' }, { value: 'RECEIPT', label: 'Tahsilat' }, { value: 'DISBURSEMENT', label: 'Ödeme' }]} />
        <Input.Search allowClear placeholder="Belge no ya da cari" style={{ width: 300 }} onSearch={(v) => { setQ(v.trim()); setPage(0) }} />
      </Space>
      <Table<PaymentSummary>
        rowKey="id"
        size="middle"
        scroll={{ x: 930 }}
        loading={list.isFetching}
        dataSource={list.data?.content}
        onRow={(p) => ({ onClick: () => setSearch({ open: p.id }), style: { cursor: 'pointer' } })}
        pagination={{
          current: page + 1, pageSize: size, total: list.data?.totalElements, showTotal: (t) => `Toplam ${t} kayıt`,
          onChange: (p, s) => { setPage(p - 1); setSize(s) },
        }}
        columns={[
          { title: 'No', dataIndex: 'number', width: 145, render: (n: string) => <Typography.Text code style={{ whiteSpace: 'nowrap' }}>{n}</Typography.Text> },
          { title: 'Tarih', dataIndex: 'date', width: 110, render: formatDate },
          { title: 'Tür', dataIndex: 'direction', width: 110, render: (d: PaymentDirection) => <Tag color={DIRECTION[d].color}>{DIRECTION[d].label}</Tag> },
          ...(platform ? [{ title: 'Defter', dataIndex: 'ownerName', width: 140 }] : []),
          { title: 'Cari', dataIndex: 'accountName', width: 200 },
          { title: 'Yöntem', dataIndex: 'method', width: 130, render: (m: PaymentMethod) => METHOD[m] },
          { title: 'Tutar', dataIndex: 'amount', fixed: pinned, width: 120, align: 'right' as const, render: formatMoney },
          {
            title: 'Avans', fixed: pinned, width: 120, align: 'right' as const,
            render: (_: unknown, p: PaymentSummary) => (p.amount - p.allocated > 0.004 ? <Tag color="gold">{formatMoney(p.amount - p.allocated)}</Tag> : ''),
          },
        ]}
      />
      {creating && <PaymentModal onClose={() => setCreating(false)} onSaved={(p) => setSearch({ open: p.id })} />}
      <PaymentDrawer id={opened} onClose={() => setSearch({})} />
    </Card>
  )
}

function PaymentDrawer({ id, onClose }: { id: string | null; onClose: () => void }) {
  const payment = useQuery({
    queryKey: ['accounting', 'payments', id],
    queryFn: () => api.get<Payment>(`/api/v1/accounting/payments/${id}`),
    enabled: !!id,
  })
  const p = payment.data
  return (
    <Drawer open={!!id} onClose={onClose} size={520} title={p ? `${DIRECTION[p.direction].label} ${p.number}` : ''} loading={payment.isLoading}>
      {p && (
        <>
          <Descriptions column={1} size="small" bordered>
            <Descriptions.Item label="Cari"><Link to={`/accounting/accounts/${p.accountId}`}>{p.accountName}</Link></Descriptions.Item>
            <Descriptions.Item label="Tarih">{formatDate(p.date)}</Descriptions.Item>
            <Descriptions.Item label="Yöntem">{METHOD[p.method]}</Descriptions.Item>
            <Descriptions.Item label="Tutar"><b>{formatMoney(p.amount)}</b></Descriptions.Item>
            <Descriptions.Item label="Avans (dağıtılmayan)">{formatMoney(p.unallocated)}</Descriptions.Item>
            {p.note && <Descriptions.Item label="Not">{p.note}</Descriptions.Item>}
            <Descriptions.Item label="Kaydedildi">{formatDateTime(p.createdAt)}</Descriptions.Item>
          </Descriptions>
          <Typography.Title level={5} style={{ marginTop: 24 }}>Kapatılan faturalar</Typography.Title>
          <Table rowKey="invoiceId" size="small" pagination={false} dataSource={p.allocations}
                 locale={{ emptyText: 'Faturaya dağıtılmadı' }}
                 columns={[
                   { title: 'Fatura', dataIndex: 'invoiceNumber', render: (n: string, a) => <Link to={`/accounting/invoices/${a.invoiceId}`}>{n}</Link> },
                   { title: 'Tutar', dataIndex: 'amount', align: 'right', render: formatMoney },
                 ]} />
        </>
      )}
    </Drawer>
  )
}
