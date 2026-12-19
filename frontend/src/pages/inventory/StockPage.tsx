import { InboxOutlined, MinusCircleOutlined, PlusOutlined, SettingOutlined } from '@ant-design/icons'
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Alert, App, Button, Card, Drawer, Empty, Form, Input, InputNumber, Modal, Select, Space, Switch, Table, Tabs, Tag, Typography } from 'antd'
import { useState } from 'react'
import { can, useMe } from '../../app/me'
import { api, type PageResponse } from '../../shared/api/http'
import { useApiError } from '../../shared/ui/useApiError'
import { formatMoney } from '../catalog/shared'
import type { Part } from '../catalog/types'
import { formatDateTime, formatQty, MOVEMENT_LABELS, useWarehouses, warehouseOptions } from './shared'
import type { CriticalRow, Movement, StockRow, Warehouse } from './types'

/**
 * Stok durumu. Bayi kendi depolarını maliyetiyle görür; distribütör bağlı bayilerin depolarında yalnızca
 * kendi parçalarının adedini görür (maliyet sütunu gelmez). Kritik stok sekmesi, distribütörün belirlediği
 * minimumun altına düşen parçaları listeler.
 */
export function StockPage() {
  const me = useMe()
  const warehouses = useWarehouses()
  const [chosen, setChosen] = useState<string>()
  const ownId = me.data?.organization.id
  const list = warehouses.data ?? []
  const warehouseId = chosen ?? (list.find((w) => w.organizationId === ownId) ?? list[0])?.id
  const warehouse = list.find((w) => w.id === warehouseId)

  const isDistributor = me.data?.organization.type === 'DISTRIBUTOR'
  const canEdit = can(me.data, 'INVENTORY_STOCK', 'EDIT')
  const ownWarehouse = !!warehouse && warehouse.organizationId === ownId
  // Platform depoları görür ama depo açmaz; backend aynı kuralı InventoryScope.requireOwner ile uygular.
  const canCreate = canEdit && !!me.data && me.data.organization.type !== 'PLATFORM'
  const hasOwn = list.some((w) => w.organizationId === ownId)
  const [receiving, setReceiving] = useState(false)
  const [creating, setCreating] = useState(false)

  return (
    <Card className="page-card"
      title="Stok Durumu"
      extra={
        <Space>
          {canCreate && <Button icon={<PlusOutlined />} onClick={() => setCreating(true)}>Yeni depo</Button>}
          {isDistributor && canEdit && ownWarehouse && (
            <Button type="primary" icon={<InboxOutlined />} onClick={() => setReceiving(true)}>Mal kabul</Button>
          )}
        </Space>
      }
    >
      <Tabs
        items={[
          {
            key: 'stock',
            label: 'Depo stoğu',
            children: warehouses.isSuccess && list.length === 0 ? (
              <Empty description={canCreate ? 'Henüz deponuz yok. Stok girebilmek için “Yeni depo” ile bir depo açın.' : 'Henüz depo yok'} />
            ) : (
              <>
                {canCreate && warehouses.isSuccess && !hasOwn && (
                  <Alert style={{ marginBottom: 16 }} type="warning" showIcon
                         title="Kendi deponuz yok. Stok girebilmek için “Yeni depo” ile bir depo açın." />
                )}
                <Space style={{ marginBottom: 16 }} wrap>
                  <Select
                    showSearch
                    optionFilterProp="label"
                    style={{ width: 320 }}
                    value={warehouseId}
                    onChange={setChosen}
                    loading={warehouses.isLoading}
                    options={warehouseOptions(list)}
                  />
                </Space>
                {warehouse && <StockTable warehouse={warehouse} ownWarehouse={ownWarehouse} />}
              </>
            ),
          },
          { key: 'critical', label: 'Kritik stok', children: <CriticalStock warehouses={list} /> },
        ]}
      />
      {receiving && warehouse && <ReceiptModal warehouse={warehouse} onClose={() => setReceiving(false)} />}
      {creating && <WarehouseModal onClose={() => setCreating(false)} onSaved={(w) => setChosen(w.id)} />}
    </Card>
  )
}

/** Yeni depo, kullanıcının kendi organizasyonuna açılır ve kaydedilince listede seçili gelir. */
function WarehouseModal({ onClose, onSaved }: { onClose: () => void; onSaved: (w: Warehouse) => void }) {
  const [form] = Form.useForm<{ code: string; name: string }>()
  const queryClient = useQueryClient()
  const onError = useApiError()
  const { message } = App.useApp()
  const save = useMutation({
    mutationFn: (v: { code: string; name: string }) => api.post<Warehouse>('/api/v1/inventory/warehouses', v),
    onSuccess: async (w) => {
      message.success('Depo açıldı')
      // Seçim, yeni depo listeye geldikten sonra yapılır; yoksa kutuda bir an depo adı yerine kimliği görünür.
      await queryClient.invalidateQueries({ queryKey: ['inventory', 'warehouses'] })
      onSaved(w)
      onClose()
    },
    onError: (e) => onError(e, form),
  })
  return (
    <Modal open title="Yeni depo" okText="Kaydet" cancelText="Vazgeç" confirmLoading={save.isPending}
           onOk={() => form.submit()} onCancel={onClose}>
      <Form form={form} layout="vertical" onFinish={(v) => save.mutate(v)}>
        <Form.Item name="code" label="Kod" extra="Örnek: SUBE-2. Türkçe harf ve boşluk kullanılmaz, sonradan değişmez."
                   rules={[{ required: true }, { pattern: /^[A-Za-z0-9][A-Za-z0-9_-]{1,29}$/, message: '2-30 karakter: harf (Türkçe olmayan), rakam, - ve _' }]}>
          <Input maxLength={30} />
        </Form.Item>
        <Form.Item name="name" label="Ad" rules={[{ required: true, whitespace: true }]}>
          <Input maxLength={100} />
        </Form.Item>
      </Form>
    </Modal>
  )
}

function StockTable({ warehouse, ownWarehouse }: { warehouse: Warehouse; ownWarehouse: boolean }) {
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(20)
  const [q, setQ] = useState('')
  const [onlyInStock, setOnlyInStock] = useState(true)
  const [history, setHistory] = useState<StockRow>()

  const params = new URLSearchParams({ page: String(page), size: String(size), onlyInStock: String(onlyInStock) })
  if (q) params.set('q', q)
  const stock = useQuery({
    queryKey: ['inventory', 'stock', warehouse.id, params.toString()],
    queryFn: () => api.get<PageResponse<StockRow>>(`/api/v1/inventory/warehouses/${warehouse.id}/stock?${params}`),
    placeholderData: keepPreviousData,
  })
  const showValue = (stock.data?.content ?? []).some((r) => r.value != null)

  return (
    <>
      {!ownWarehouse && (
        <Alert
          style={{ marginBottom: 16 }}
          type="info"
          showIcon
          title={`${warehouse.organizationName} deposuna bakıyorsunuz: yalnızca sizin parçalarınızın adetleri görünür, maliyet bilgisi gizlidir.`}
        />
      )}
      <Space style={{ marginBottom: 16 }} wrap>
        <Input.Search placeholder="Parça adı veya kodu" allowClear onSearch={(v) => { setQ(v); setPage(0) }} style={{ width: 260 }} />
        <Space>
          <Switch checked={onlyInStock} onChange={(v) => { setOnlyInStock(v); setPage(0) }} /> Yalnızca stokta olanlar
        </Space>
      </Space>
      <Table<StockRow>
        rowKey={(r) => r.part.id}
        size="middle"
        scroll={{ x: 1000 }}
        loading={stock.isFetching}
        dataSource={stock.data?.content}
        onRow={(r) => ({ onClick: () => setHistory(r), style: { cursor: 'pointer' } })}
        pagination={{
          current: page + 1,
          pageSize: size,
          total: stock.data?.totalElements,
          showSizeChanger: true,
          showTotal: (t) => `Toplam ${t} kalem`,
          onChange: (p, s) => { setPage(p - 1); setSize(s) },
        }}
        columns={[
          { title: 'Kod', width: 200, render: (_, r) => <Typography.Text code style={{ whiteSpace: 'nowrap' }}>{r.part.code}</Typography.Text> },
          { title: 'Parça', render: (_, r) => r.part.name },
          { title: 'Eldeki', dataIndex: 'onHand', align: 'right', width: 90, render: formatQty },
          { title: 'Rezerve', dataIndex: 'reserved', align: 'right', width: 90, render: (n: number) => (n ? formatQty(n) : '') },
          { title: 'Kullanılabilir', dataIndex: 'available', align: 'right', width: 110, render: (n: number) => <b>{formatQty(n)}</b> },
          {
            title: 'Minimum',
            width: 130,
            align: 'right',
            render: (_, r) =>
              r.minimum == null ? '' : r.belowMinimum ? <Tag color="red">{r.minimum} (toplam {r.organizationTotal})</Tag> : formatQty(r.minimum),
          },
          ...(showValue
            ? [{ title: 'FIFO değeri', dataIndex: 'value', align: 'right' as const, width: 140, render: formatMoney }]
            : []),
        ]}
      />
      {history && <MovementsDrawer warehouse={warehouse} row={history} onClose={() => setHistory(undefined)} />}
    </>
  )
}

function MovementsDrawer({ warehouse, row, onClose }: { warehouse: Warehouse; row: StockRow; onClose: () => void }) {
  const movements = useQuery({
    queryKey: ['inventory', 'movements', warehouse.id, row.part.id],
    queryFn: () => api.get<PageResponse<Movement>>(`/api/v1/inventory/warehouses/${warehouse.id}/movements?partId=${row.part.id}&size=50`),
  })
  const showCost = (movements.data?.content ?? []).some((m) => m.totalCost != null)
  return (
    <Drawer open width={720} onClose={onClose} title={`${row.part.code} · ${warehouse.name}`}>
      <Typography.Paragraph type="secondary">
        Stok defteri yalnızca eklenir: her giriş ve çıkış ayrı bir satırdır, eldeki adet bu satırların toplamıdır.
      </Typography.Paragraph>
      <Table<Movement>
        rowKey="id"
        size="small"
        pagination={false}
        loading={movements.isLoading}
        dataSource={movements.data?.content}
        columns={[
          { title: 'Zaman', dataIndex: 'occurredAt', width: 170, render: formatDateTime },
          { title: 'Hareket', dataIndex: 'type', render: (t: Movement['type']) => <Tag color={MOVEMENT_LABELS[t].color}>{MOVEMENT_LABELS[t].label}</Tag> },
          { title: 'Belge', dataIndex: 'referenceNo' },
          {
            title: 'Adet',
            align: 'right',
            render: (_, m) => {
              const out = m.type === 'TRANSFER_OUT' || m.type === 'WORK_ORDER_ISSUE'
              return <Typography.Text type={out ? 'danger' : 'success'}>{out ? '−' : '+'}{m.quantity}</Typography.Text>
            },
          },
          ...(showCost ? [{ title: 'Maliyet', dataIndex: 'totalCost', align: 'right' as const, render: formatMoney }] : []),
        ]}
      />
    </Drawer>
  )
}

/** Bayi kendi listesini görür; distribütör bağlı bayilerinden birini seçer ve minimum belirleyebilir. */
function CriticalStock({ warehouses }: { warehouses: Warehouse[] }) {
  const me = useMe()
  const isDistributor = me.data?.organization.type === 'DISTRIBUTOR'
  const dealers = [...new Map(warehouses.filter((w) => w.organizationId !== me.data?.organization.id)
    .map((w) => [w.organizationId, w.organizationName])).entries()]
  const [dealerId, setDealerId] = useState<string>()
  const target = isDistributor ? (dealerId ?? dealers[0]?.[0]) : undefined
  const [editing, setEditing] = useState(false)

  const critical = useQuery({
    enabled: !isDistributor || !!target,
    queryKey: ['inventory', 'critical', target],
    queryFn: () => api.get<CriticalRow[]>(`/api/v1/inventory/critical-stock${target ? `?dealerId=${target}` : ''}`),
  })

  return (
    <>
      <Space style={{ marginBottom: 16 }} wrap>
        {isDistributor && (
          <Select
            showSearch
            optionFilterProp="label"
            style={{ width: 260 }}
            value={target}
            onChange={setDealerId}
            options={dealers.map(([id, name]) => ({ value: id, label: name }))}
          />
        )}
        {isDistributor && can(me.data, 'INVENTORY_STOCK', 'EDIT') && target && (
          <Button icon={<SettingOutlined />} onClick={() => setEditing(true)}>Minimum belirle</Button>
        )}
      </Space>
      <Table<CriticalRow>
        rowKey={(r) => r.part.id}
        size="middle"
        loading={critical.isFetching}
        dataSource={critical.data}
        pagination={{ pageSize: 20 }}
        locale={{ emptyText: 'Minimumun altında parça yok' }}
        columns={[
          { title: 'Kod', width: 200, render: (_, r) => <Typography.Text code>{r.part.code}</Typography.Text> },
          { title: 'Parça', render: (_, r) => r.part.name },
          { title: 'Minimum', dataIndex: 'minimum', align: 'right', width: 100 },
          { title: 'Tüm depolarda', dataIndex: 'onHand', align: 'right', width: 130 },
          { title: 'Eksik', dataIndex: 'shortage', align: 'right', width: 90, render: (n: number) => <Tag color="red">{n}</Tag> },
        ]}
      />
      {editing && target && <MinimumModal dealerId={target} onClose={() => setEditing(false)} />}
    </>
  )
}

function CatalogPartSelect({ value, onChange }: { value?: string; onChange?: (v: string) => void }) {
  const me = useMe()
  const [q, setQ] = useState('')
  const parts = useQuery({
    queryKey: ['catalog', 'part-pick', q],
    queryFn: () =>
      api.get<PageResponse<Part>>(`/api/v1/catalog/parts?active=true&size=30&distributorId=${me.data?.organization.id}&q=${encodeURIComponent(q)}`),
  })
  return (
    <Select
      showSearch
      filterOption={false}
      onSearch={setQ}
      value={value}
      onChange={onChange}
      placeholder="Parça kodu veya adı"
      loading={parts.isFetching}
      options={parts.data?.content.map((p) => ({ value: p.id, label: `${p.code} · ${p.name}` }))}
    />
  )
}

interface ReceiptForm {
  documentNo?: string
  lines: { partId: string; quantity: number; unitCost: number }[]
}

function ReceiptModal({ warehouse, onClose }: { warehouse: Warehouse; onClose: () => void }) {
  const [form] = Form.useForm<ReceiptForm>()
  const queryClient = useQueryClient()
  const onError = useApiError()
  const { message } = App.useApp()
  const save = useMutation({
    mutationFn: (v: ReceiptForm) => api.post<void>('/api/v1/inventory/receipts', { ...v, warehouseId: warehouse.id }),
    onSuccess: () => {
      message.success('Mal kabul kaydedildi')
      void queryClient.invalidateQueries({ queryKey: ['inventory'] })
      onClose()
    },
    onError: (e) => onError(e, form),
  })
  return (
    <Modal open width={760} title={`Mal kabul · ${warehouse.name}`} okText="Kaydet" cancelText="Vazgeç"
           confirmLoading={save.isPending} onOk={() => form.submit()} onCancel={onClose}>
      <Typography.Paragraph type="secondary">
        Her satır, girilen birim maliyetle yeni bir FIFO lotu açar. Çıkışlarda önce en eski lot tüketilir.
      </Typography.Paragraph>
      <Form<ReceiptForm> form={form} layout="vertical" onFinish={(v) => save.mutate(v)} initialValues={{ lines: [{}] }}>
        <Form.Item name="documentNo" label="İrsaliye no">
          <Input style={{ width: 240 }} />
        </Form.Item>
        <Form.List name="lines">
          {(fields, { add, remove }) => (
            <>
              {fields.map((f) => (
                <Space key={f.key} align="baseline" style={{ display: 'flex' }}>
                  <Form.Item name={[f.name, 'partId']} rules={[{ required: true, message: 'Parça seçin' }]} style={{ width: 380 }}>
                    <CatalogPartSelect />
                  </Form.Item>
                  <Form.Item name={[f.name, 'quantity']} rules={[{ required: true, message: 'Adet' }]}>
                    <InputNumber min={1} placeholder="Adet" />
                  </Form.Item>
                  <Form.Item name={[f.name, 'unitCost']} rules={[{ required: true, message: 'Maliyet' }]}>
                    <InputNumber min={0} step={0.01} placeholder="Birim maliyet" style={{ width: 150 }} suffix="₺" />
                  </Form.Item>
                  {fields.length > 1 && <MinusCircleOutlined onClick={() => remove(f.name)} />}
                </Space>
              ))}
              <Button type="dashed" icon={<PlusOutlined />} onClick={() => add()}>Satır ekle</Button>
            </>
          )}
        </Form.List>
      </Form>
    </Modal>
  )
}

function MinimumModal({ dealerId, onClose }: { dealerId: string; onClose: () => void }) {
  const [form] = Form.useForm<{ partId: string; quantity: number }>()
  const queryClient = useQueryClient()
  const onError = useApiError()
  const { message } = App.useApp()
  const save = useMutation({
    mutationFn: (v: { partId: string; quantity: number }) => api.put<void>('/api/v1/inventory/minimum-stock', { ...v, dealerId }),
    onSuccess: () => {
      message.success('Minimum stok kaydedildi')
      void queryClient.invalidateQueries({ queryKey: ['inventory'] })
      onClose()
    },
    onError: (e) => onError(e, form),
  })
  return (
    <Modal open title="Minimum stok" okText="Kaydet" cancelText="Vazgeç" confirmLoading={save.isPending}
           onOk={() => form.submit()} onCancel={onClose}>
      <Form form={form} layout="vertical" onFinish={(v) => save.mutate(v)}>
        <Form.Item name="partId" label="Parça" rules={[{ required: true }]}>
          <CatalogPartSelect />
        </Form.Item>
        <Form.Item name="quantity" label="Minimum adet" extra="0 girilirse minimum kaldırılır." rules={[{ required: true }]}>
          <InputNumber min={0} />
        </Form.Item>
      </Form>
    </Modal>
  )
}
