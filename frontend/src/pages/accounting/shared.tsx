import { useQuery } from '@tanstack/react-query'
import { Alert, Select, Tag, Typography } from 'antd'
import { useState } from 'react'
import { Link } from 'react-router-dom'
import { can, useMe } from '../../app/me'
import { api, type PageResponse } from '../../shared/api/http'
import { formatMoney } from '../catalog/shared'
import { ACCOUNT_KIND, INVOICE_TYPE, PAYMENT_STATUS, SOURCE } from './labels'
import type { AccountSummary, InvoiceSummary, SourceType } from './types'

/** Cari bakiyesi: artı "karşı taraf bize borçlu" (borç bakiye), eksi "biz borçluyuz" (alacak bakiye). */
export function Balance({ value }: { value: number }) {
  if (Math.abs(value) < 0.005) return <Typography.Text type="secondary">{formatMoney(0)}</Typography.Text>
  return value > 0
    ? <Typography.Text strong>{formatMoney(value)} <Tag color="blue" style={{ marginInlineStart: 4 }}>B</Tag></Typography.Text>
    : <Typography.Text strong type="danger">{formatMoney(-value)} <Tag color="red" style={{ marginInlineStart: 4 }}>A</Tag></Typography.Text>
}

/** Faturanın doğduğu belgeye bağlantı (kullanıcı o sayfayı görebiliyorsa). */
export function SourceLink({ type, id, number }: { type: SourceType; id?: string; number?: string }) {
  const me = useMe()
  if (!number) return <>{SOURCE[type]}</>
  const target = type === 'WORK_ORDER' && can(me.data, 'SERVICE_WORK_ORDERS') ? `/service/work-orders/${id}`
    : type === 'WARRANTY_CLAIM' && can(me.data, 'WARRANTY_CLAIMS') ? `/warranty/claims/${id}`
      : type === 'RETURN' ? `/accounting/invoices/${id}`
        : undefined
  return <>{SOURCE[type]} · {target ? <Link to={target}>{number}</Link> : number}</>
}

/**
 * Kendi defterindeki carilerden arama ile seçim. `manualOnly`: platformdaki bayi ve distribütörler çıkmaz; onların faturası
 * garanti ve transfer belgelerinden gelir, elle kesilirse karşı tarafın defterine de işlenirdi.
 */
export function AccountSelect({ value, onChange, manualOnly, style }: {
  value?: string
  onChange?: (id: string, account?: AccountSummary) => void
  manualOnly?: boolean
  style?: React.CSSProperties
}) {
  const [q, setQ] = useState('')
  const accounts = useQuery({
    queryKey: ['accounting', 'accounts', 'select', q],
    queryFn: () => api.get<PageResponse<AccountSummary>>(`/api/v1/accounting/accounts?size=50${q ? `&q=${encodeURIComponent(q)}` : ''}`),
  })
  const options = (accounts.data?.content ?? []).filter((a) => !manualOnly || !a.linked || a.kind === 'CUSTOMER')
  return (
    <Select
      showSearch={{ filterOption: false, onSearch: setQ }}
      style={style}
      value={value}
      placeholder="Cari ara: ad, kod ya da vergi no"
      loading={accounts.isFetching}
      onChange={(id) => onChange?.(id, options.find((a) => a.id === id))}
      options={options.map((a) => ({
        value: a.id,
        label: <span>{a.name} <Typography.Text type="secondary">· {a.code} · {ACCOUNT_KIND[a.kind].label}</Typography.Text></span>,
      }))}
    />
  )
}

/**
 * İş emri ve garanti başvurusu ekranlarında: bu belgeden doğan faturanın bağlantısı. Taslak olaydan birkaç saniye
 * sonra oluşur; oluşana kadar kısa aralıkla yeniden sorulur.
 */
export function InvoiceNotice({ sourceId, expected, waitingText, style }: {
  sourceId: string
  expected: boolean
  waitingText: string
  style?: React.CSSProperties
}) {
  const me = useMe()
  const relevant = expected && can(me.data, 'ACCOUNTING_INVOICES')
  const invoices = useQuery({
    queryKey: ['accounting', 'invoices', `sourceId=${sourceId}`],
    queryFn: () => api.get<PageResponse<InvoiceSummary>>(`/api/v1/accounting/invoices?sourceId=${sourceId}`),
    enabled: relevant,
    refetchInterval: (query) => (query.state.data?.content.length ? false : 2000),
  })
  if (!relevant) return null
  const own = invoices.data?.content.find((i) => i.ownerId === me.data?.organization.id) ?? invoices.data?.content[0]
  if (!own) return <Alert type="info" showIcon title={waitingText} style={style} />
  return (
    <Alert
      type={own.status === 'DRAFT' ? 'warning' : 'success'}
      showIcon
      style={style}
      title={<>
        {INVOICE_TYPE[own.type].label} faturası{' '}
        <Link to={`/accounting/invoices/${own.id}`}>{own.number ?? 'taslak'}</Link>
        {' · '}{formatMoney(own.gross)}{' · '}
        {own.status === 'DRAFT' ? 'kesilmeyi bekliyor' : own.paymentStatus ? PAYMENT_STATUS[own.paymentStatus].label : 'kesildi'}
      </>}
    />
  )
}
