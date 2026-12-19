import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { Card, Input, Select, Space, Table, Tag, Typography } from 'antd'
import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { useMe } from '../../app/me'
import { api, type PageResponse } from '../../shared/api/http'
import { formatDate, formatMoney } from '../catalog/shared'
import { formatDay } from '../inventory/shared'
import { usePinnedRight } from '../../shared/ui/usePinnedRight'
import { CLAIM_STATUS, daysLeft } from './shared'
import type { ClaimStatus, ClaimSummary } from './types'

/**
 * Garanti başvuruları. Taslaklar iş emri tamamlanınca kendiliğinden oluşur. Varsayılan filtre, sırası kullanıcıda olanlar:
 * bayi için taslak ve ek bilgi istenenler, distribütör için karar bekleyenler.
 */
export function WarrantyClaimsPage() {
  const me = useMe()
  const type = me.data?.organization.type
  const isDealer = type === 'DEALER'
  const navigate = useNavigate()
  const pinned = usePinnedRight()
  const [statuses, setStatuses] = useState<ClaimStatus[]>(
    type === 'DISTRIBUTOR' ? ['SUBMITTED'] : isDealer ? ['DRAFT', 'INFO_REQUESTED'] : [])
  const [q, setQ] = useState('')
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(20)

  const params = new URLSearchParams({ page: String(page), size: String(size) })
  statuses.forEach((s) => params.append('status', s))
  if (q) params.set('q', q)
  const list = useQuery({
    queryKey: ['warranty', 'claims', params.toString()],
    queryFn: () => api.get<PageResponse<ClaimSummary>>(`/api/v1/warranty/claims?${params}`),
    placeholderData: keepPreviousData,
  })

  return (
    <Card className="page-card" title="Garanti Başvuruları">
      <Space wrap style={{ marginBottom: 16 }}>
        <Select<ClaimStatus[]>
          mode="multiple"
          allowClear
          style={{ minWidth: 360 }}
          placeholder="Tüm durumlar"
          value={statuses}
          onChange={(v) => { setStatuses(v); setPage(0) }}
          options={Object.entries(CLAIM_STATUS).map(([value, s]) => ({ value: value as ClaimStatus, label: s.label }))}
        />
        <Input.Search allowClear placeholder="Başvuru no, iş emri no ya da şasi no" style={{ width: 320 }}
                      onSearch={(v) => { setQ(v.trim()); setPage(0) }} />
      </Space>
      <Table<ClaimSummary>
        rowKey="id"
        size="middle"
        scroll={{ x: 930 }}
        loading={list.isFetching}
        dataSource={list.data?.content}
        onRow={(c) => ({ onClick: () => navigate(`/warranty/claims/${c.id}`), style: { cursor: 'pointer' } })}
        pagination={{
          current: page + 1,
          pageSize: size,
          total: list.data?.totalElements,
          showTotal: (t) => `Toplam ${t} başvuru`,
          onChange: (p, s) => { setPage(p - 1); setSize(s) },
        }}
        columns={[
          { title: 'No', dataIndex: 'number', width: 125, render: (n: string) => <Typography.Text code style={{ whiteSpace: 'nowrap' }}>{n}</Typography.Text> },
          { title: 'Oluşma', dataIndex: 'createdAt', width: 95, render: formatDay },
          ...(isDealer ? [] : [{ title: 'Bayi', dataIndex: 'dealerName', width: 130 }]),
          {
            title: 'İş emri', width: 145,
            render: (_, c) => (
              <>
                {c.workOrderNumber}
                <br />
                <Typography.Text type="secondary" style={{ fontSize: 12 }}>{c.vin}</Typography.Text>
              </>
            ),
          },
          { title: 'Satır', dataIndex: 'lineCount', width: 55, align: 'right' },
          {
            title: 'Son gönderim',
            width: 150,
            render: (_, c) => {
              if (c.status !== 'DRAFT') return <Typography.Text type="secondary">{formatDate(c.submitDeadline)}</Typography.Text>
              const left = daysLeft(c.submitDeadline)
              return left < 0 ? <Tag color="red">Süresi doldu</Tag>
                : <Tag color={left <= 5 ? 'orange' : 'default'}>{formatDate(c.submitDeadline)} · {left} gün</Tag>
            },
          },
          { title: 'Talep', dataIndex: 'claimedGross', fixed: pinned, width: 110, align: 'right', render: formatMoney },
          { title: 'Onaylanan', dataIndex: 'approvedGross', fixed: pinned, width: 110, align: 'right', render: formatMoney },
          {
            title: 'Durum', fixed: pinned,
            dataIndex: 'status',
            width: 140,
            render: (s: ClaimStatus) => <Tag color={CLAIM_STATUS[s].color}>{CLAIM_STATUS[s].label}</Tag>,
          },
        ]}
      />
    </Card>
  )
}
