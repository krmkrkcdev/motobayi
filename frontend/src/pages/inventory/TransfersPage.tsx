import { MinusCircleOutlined, PlusOutlined, SwapOutlined } from '@ant-design/icons'
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Alert, App, Button, Card, Form, Input, InputNumber, Modal, Popconfirm, Select, Space, Table, Tag, Typography } from 'antd'
import { useState } from 'react'
import { can, useMe } from '../../app/me'
import { api, type PageResponse } from '../../shared/api/http'
import { useApiError } from '../../shared/ui/useApiError'
import { usePinnedRight } from '../../shared/ui/usePinnedRight'
import { formatMoney } from '../catalog/shared'
import { formatDateMinute, TRANSFER_STATUS, useWarehouses, warehouseOptions } from './shared'
import { StockPartSelect } from './StockPartSelect'
import type { StockRow, Transfer, TransferLine } from './types'

/**
 * Transferler. Aynı organizasyonun depoları arasında transfer anında tamamlanır. Başka organizasyona sevkiyat
 * "yolda" durumunda bekler; alıcı teslim alınca stoğuna girer, teslimden önce gönderen iptal edebilir.
 */
export function TransfersPage() {
  const me = useMe()
  const pinned = usePinnedRight()
  const orgId = me.data?.organization.id
  const canEdit = can(me.data, 'INVENTORY_TRANSFERS', 'EDIT') && me.data?.organization.type !== 'PLATFORM'
  const canApprove = can(me.data, 'INVENTORY_TRANSFERS', 'APPROVE')
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(20)
  const [creating, setCreating] = useState(false)
  const queryClient = useQueryClient()
  const onError = useApiError()
  const { message } = App.useApp()

  const transfers = useQuery({
    queryKey: ['inventory', 'transfers', page, size],
    queryFn: () => api.get<PageResponse<Transfer>>(`/api/v1/inventory/transfers?page=${page}&size=${size}`),
    placeholderData: keepPreviousData,
  })

  const act = useMutation({
    mutationFn: ({ id, action }: { id: string; action: 'receive' | 'cancel' }) =>
      api.post<Transfer>(`/api/v1/inventory/transfers/${id}/${action}`, {}),
    onSuccess: (t) => {
      message.success(t.status === 'RECEIVED' ? `${t.number} teslim alındı` : `${t.number} iptal edildi`)
      void queryClient.invalidateQueries({ queryKey: ['inventory'] })
    },
    onError: (e) => onError(e),
  })

  return (
    <Card className="page-card"
      title="Transferler"
      extra={canEdit && <Button type="primary" icon={<SwapOutlined />} onClick={() => setCreating(true)}>Yeni transfer</Button>}
    >
      <Table<Transfer>
        rowKey="id"
        size="middle"
        scroll={{ x: 930 }}
        loading={transfers.isFetching}
        dataSource={transfers.data?.content}
        expandable={{ expandedRowRender: (t) => <Lines transfer={t} /> }}
        pagination={{
          current: page + 1,
          pageSize: size,
          total: transfers.data?.totalElements,
          showTotal: (t) => `Toplam ${t} transfer`,
          onChange: (p, s) => { setPage(p - 1); setSize(s) },
        }}
        columns={[
          { title: 'No', dataIndex: 'number', width: 125, render: (n: string) => <Typography.Text code style={{ whiteSpace: 'nowrap' }}>{n}</Typography.Text> },
          { title: 'Tarih', dataIndex: 'createdAt', width: 130, render: formatDateMinute },
          { title: 'Gönderen', width: 140, render: (_, t) => <Party org={t.fromOrganizationName} warehouse={t.fromWarehouseName} /> },
          { title: 'Alan', width: 140, render: (_, t) => <Party org={t.toOrganizationName} warehouse={t.toWarehouseName} /> },
          {
            title: 'Tür',
            width: 110,
            render: (_, t) => (t.interOrganization ? <Tag color="blue">Satış</Tag> : <Tag>Depolar arası</Tag>),
          },
          { title: 'Tutar', dataIndex: 'totalPrice', fixed: pinned, align: 'right', width: 110, render: formatMoney },
          {
            title: 'Durum', fixed: pinned,
            dataIndex: 'status',
            width: 125,
            // Teslim alma ve iptal durumun altında: düğme, tablo kaysa da görünür.
            render: (_, t) => (
              <Space direction="vertical" size={6}>
                <Tag color={TRANSFER_STATUS[t.status].color}>{TRANSFER_STATUS[t.status].label}</Tag>
                {t.status === 'IN_TRANSIT' && t.toOrganizationId === orgId && canEdit && (
                  <Popconfirm title="Mal eksiksiz geldi mi? Teslim alınınca stoğunuza girer." okText="Teslim al" cancelText="Vazgeç"
                              onConfirm={() => act.mutate({ id: t.id, action: 'receive' })}>
                    <Button size="small" type="primary">Teslim al</Button>
                  </Popconfirm>
                )}
                {t.status === 'IN_TRANSIT' && t.fromOrganizationId === orgId && canApprove && (
                  <Popconfirm title="Sevkiyat iptal edilsin mi? Mal deponuza geri girer." okText="İptal et" cancelText="Vazgeç"
                              onConfirm={() => act.mutate({ id: t.id, action: 'cancel' })}>
                    <Button size="small" danger>İptal et</Button>
                  </Popconfirm>
                )}
              </Space>
            ),
          },
        ]}
      />
      {creating && <TransferModal canApprove={canApprove} onClose={() => setCreating(false)} />}
    </Card>
  )
}

function Party({ org, warehouse }: { org: string; warehouse: string }) {
  return (
    <>
      {org}
      <br />
      <Typography.Text type="secondary">{warehouse}</Typography.Text>
    </>
  )
}

function Lines({ transfer }: { transfer: Transfer }) {
  const showCost = transfer.lines.some((l) => l.cost != null)
  return (
    <Table<TransferLine>
      rowKey="lineNo"
      size="small"
      pagination={false}
      dataSource={transfer.lines}
      columns={[
        { title: 'Kod', render: (_, l) => <Typography.Text code>{l.part?.code}</Typography.Text> },
        { title: 'Parça', render: (_, l) => l.part?.name },
        { title: 'Adet', dataIndex: 'quantity', align: 'right' },
        ...(transfer.interOrganization ? [{ title: 'Birim fiyat', dataIndex: 'unitPrice', align: 'right' as const, render: formatMoney }] : []),
        ...(showCost ? [{ title: 'FIFO maliyeti', dataIndex: 'cost', align: 'right' as const, render: formatMoney }] : []),
      ]}
    />
  )
}

interface TransferForm {
  fromWarehouseId: string
  toWarehouseId: string
  note?: string
  lines: { partId: string; quantity: number; unitPrice?: number }[]
}

function TransferModal({ canApprove, onClose }: { canApprove: boolean; onClose: () => void }) {
  const me = useMe()
  const orgId = me.data?.organization.id
  const targets = useWarehouses(true)
  const own = (targets.data ?? []).filter((w) => w.organizationId === orgId)
  const [form] = Form.useForm<TransferForm>()
  const fromId = Form.useWatch('fromWarehouseId', form)
  const toId = Form.useWatch('toWarehouseId', form)
  const to = targets.data?.find((w) => w.id === toId)
  const interOrg = !!to && to.organizationId !== orgId
  const destinations = (targets.data ?? []).filter((w) => canApprove || w.organizationId === orgId)
  const [picked, setPicked] = useState<Record<number, StockRow | undefined>>({})

  const queryClient = useQueryClient()
  const onError = useApiError()
  const { message } = App.useApp()
  const save = useMutation({
    mutationFn: (v: TransferForm) => api.post<Transfer>('/api/v1/inventory/transfers', v),
    onSuccess: (t) => {
      message.success(t.status === 'IN_TRANSIT' ? `${t.number} sevk edildi, alıcının teslim alması bekleniyor` : `${t.number} tamamlandı`)
      void queryClient.invalidateQueries({ queryKey: ['inventory'] })
      onClose()
    },
    onError: (e) => onError(e, form),
  })

  return (
    <Modal open width={820} title="Yeni transfer" okText={interOrg ? 'Sevk et' : 'Transfer et'} cancelText="Vazgeç"
           confirmLoading={save.isPending} onOk={() => form.submit()} onCancel={onClose}>
      <Form<TransferForm> form={form} layout="vertical" onFinish={(v) => save.mutate(v)} initialValues={{ lines: [{}] }}
                          onValuesChange={(c) => { if ('fromWarehouseId' in c) { form.setFieldValue('lines', [{}]); setPicked({}) } }}>
        <Space.Compact block>
          <Form.Item name="fromWarehouseId" label="Gönderen depo" rules={[{ required: true }]} style={{ width: '50%' }}>
            <Select options={warehouseOptions(own)} />
          </Form.Item>
          <Form.Item name="toWarehouseId" label="Alan depo" rules={[{ required: true }]} style={{ width: '50%' }}>
            <Select showSearch optionFilterProp="label" options={warehouseOptions(destinations, fromId)} />
          </Form.Item>
        </Space.Compact>
        {interOrg && (
          <Alert style={{ marginBottom: 16 }} type="info" showIcon
                 title="Başka bir organizasyona sevkiyat satıştır: alıcının maliyeti birim fiyattır (boş bırakılırsa liste fiyatı). Mal, alıcı teslim alana kadar yolda görünür." />
        )}
        <Form.List name="lines">
          {(fields, { add, remove }) => (
            <>
              {fields.map((f) => (
                <Space key={f.key} align="baseline" style={{ display: 'flex' }}>
                  <Form.Item name={[f.name, 'partId']} rules={[{ required: true, message: 'Parça seçin' }]} style={{ width: 420 }}>
                    <StockPartSelect warehouseId={fromId} onChange={(v, row) => {
                      form.setFieldValue(['lines', f.name, 'partId'], v)
                      setPicked((p) => ({ ...p, [f.name]: row }))
                    }} />
                  </Form.Item>
                  <Form.Item name={[f.name, 'quantity']} rules={[{ required: true, message: 'Adet' }]}>
                    <InputNumber min={1} max={picked[f.name]?.available} placeholder="Adet" />
                  </Form.Item>
                  {interOrg && (
                    <Form.Item name={[f.name, 'unitPrice']}>
                      <InputNumber min={0} step={0.01} style={{ width: 150 }} suffix="₺"
                                   placeholder={picked[f.name] ? String(picked[f.name]!.part.listPrice) : 'Birim fiyat'} />
                    </Form.Item>
                  )}
                  {fields.length > 1 && <MinusCircleOutlined onClick={() => remove(f.name)} />}
                </Space>
              ))}
              <Button type="dashed" icon={<PlusOutlined />} disabled={!fromId} onClick={() => add()}>Satır ekle</Button>
            </>
          )}
        </Form.List>
        <Form.Item name="note" label="Not" style={{ marginTop: 16 }}>
          <Input.TextArea rows={2} maxLength={500} />
        </Form.Item>
      </Form>
    </Modal>
  )
}
