import { PlusOutlined } from '@ant-design/icons'
import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { Button, Card, Input, Select, Space, Table, Tag, Typography } from 'antd'
import { useMemo, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { can, useMe } from '../../app/me'
import { api, type PageResponse } from '../../shared/api/http'
import { formatMoney } from '../catalog/shared'
import { usePinnedRight } from '../../shared/ui/usePinnedRight'
import { formatDateMinute } from '../inventory/shared'
import { NewWorkOrderModal } from './NewWorkOrderModal'
import { formatKm, modelLabel, OPEN_STATUSES, STATUS, useVehicleModels } from './shared'
import type { WorkOrderStatus, WorkOrderSummary } from './types'

/**
 * İş emirleri. Bayi kendi iş emirlerini açar ve yürütür; distribütör kendi markasındaki iş emirlerini
 * müşteri bilgisi olmadan izler.
 */
export function WorkOrdersPage() {
  const me = useMe()
  const isDealer = me.data?.organization.type === 'DEALER'
  const canEdit = isDealer && can(me.data, 'SERVICE_WORK_ORDERS', 'EDIT')
  const navigate = useNavigate()
  const pinned = usePinnedRight()
  // Distribütörün iş listesi, kararını bekleyen iş emirleridir.
  const [statuses, setStatuses] = useState<WorkOrderStatus[]>(
    me.data?.organization.type === 'DISTRIBUTOR' ? ['AWAITING_DISTRIBUTOR_APPROVAL'] : OPEN_STATUSES)
  const [q, setQ] = useState('')
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(20)
  const [creating, setCreating] = useState(false)
  const models = useVehicleModels()
  const modelName = useMemo(() => new Map((models.data ?? []).map((m) => [m.id, modelLabel(m.brandName, m.name)])), [models.data])

  const params = new URLSearchParams({ page: String(page), size: String(size) })
  statuses.forEach((s) => params.append('status', s))
  if (q) params.set('q', q)
  const list = useQuery({
    queryKey: ['service', 'work-orders', params.toString()],
    queryFn: () => api.get<PageResponse<WorkOrderSummary>>(`/api/v1/service/work-orders?${params}`),
    placeholderData: keepPreviousData,
  })

  return (
    <Card className="page-card"
      title="İş Emirleri"
      extra={canEdit && <Button type="primary" icon={<PlusOutlined />} onClick={() => setCreating(true)}>Yeni iş emri</Button>}
    >
      <Space wrap style={{ marginBottom: 16 }}>
        <Select<WorkOrderStatus[]>
          mode="multiple"
          allowClear
          style={{ minWidth: 360 }}
          placeholder="Tüm durumlar"
          value={statuses}
          onChange={(v) => { setStatuses(v); setPage(0) }}
          options={Object.entries(STATUS).map(([value, s]) => ({ value: value as WorkOrderStatus, label: s.label }))}
        />
        <Input.Search allowClear placeholder="İş emri no, şasi no ya da plaka" style={{ width: 300 }}
                      onSearch={(v) => { setQ(v.trim()); setPage(0) }} />
      </Space>
      <Table<WorkOrderSummary>
        rowKey="id"
        size="middle"
        scroll={{ x: 920 }}
        loading={list.isFetching}
        dataSource={list.data?.content}
        onRow={(w) => ({ onClick: () => navigate(`/service/work-orders/${w.id}`), style: { cursor: 'pointer' } })}
        pagination={{
          current: page + 1,
          pageSize: size,
          total: list.data?.totalElements,
          showTotal: (t) => `Toplam ${t} iş emri`,
          onChange: (p, s) => { setPage(p - 1); setSize(s) },
        }}
        columns={[
          { title: 'No', dataIndex: 'number', width: 130, render: (n: string) => <Typography.Text code style={{ whiteSpace: 'nowrap' }}>{n}</Typography.Text> },
          { title: 'Açılış', dataIndex: 'createdAt', width: 130, render: formatDateMinute },
          ...(isDealer ? [] : [{ title: 'Bayi', dataIndex: 'dealerName', width: 130 }]),
          {
            title: 'Araç',
            width: 220,
            render: (_, w) => (
              <>
                {modelName.get(w.modelId)} {w.plate && <Tag>{w.plate}</Tag>}
                <br />
                <Typography.Text type="secondary" style={{ fontSize: 12, whiteSpace: 'nowrap' }}>{w.vin} · {formatKm(w.km)}</Typography.Text>
              </>
            ),
          },
          ...(isDealer ? [{ title: 'Müşteri', dataIndex: 'customerName', width: 130 }] : []),
          { title: 'Tutar', dataIndex: 'grossTotal', fixed: pinned, width: 120, align: 'right', render: formatMoney },
          {
            title: 'Durum', fixed: pinned,
            dataIndex: 'status',
            width: 190,
            render: (s: WorkOrderStatus) => <Tag color={STATUS[s].color}>{STATUS[s].label}</Tag>,
          },
        ]}
      />
      {creating && (
        <NewWorkOrderModal onClose={() => setCreating(false)} onCreated={(id) => navigate(`/service/work-orders/${id}`)} />
      )}
    </Card>
  )
}
