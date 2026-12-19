import { EditOutlined, PlusOutlined } from '@ant-design/icons'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import {
  Alert, App, Button, Card, Col, DatePicker, Descriptions, Form, Input, InputNumber, Modal, Row, Select, Space, Switch, Table, Tag,
} from 'antd'
import dayjs, { type Dayjs } from 'dayjs'
import { useState } from 'react'
import { useMe } from '../../app/me'
import { api } from '../../shared/api/http'
import { useApiError } from '../../shared/ui/useApiError'
import type { Organization } from '../admin/types'
import { canEditCatalog, formatDate, formatHours, formatMoney, modelOptions, useBrands, useDistributorChoice } from './shared'
import type { Brand, LaborOperation, LaborQuote, LaborRate } from './types'

/**
 * İşçilik: operasyonlar ve model bazlı standart süreler, saat ücretleri ve fiyat hesaplayıcı.
 * Fiyat = standart süre × bayi için o tarihte geçerli saat ücreti ("flat rate").
 */
export function LaborPage() {
  const me = useMe()
  const editable = canEditCatalog(me.data, 'CATALOG_LABOR')
  const { distributorId, selector, ready } = useDistributorChoice(true)
  const brands = useBrands(distributorId)
  const [modelId, setModelId] = useState<string>()
  const [editing, setEditing] = useState<LaborOperation | 'new'>()
  const [addingRate, setAddingRate] = useState(false)

  const qs = new URLSearchParams()
  if (distributorId) qs.set('distributorId', distributorId)
  if (modelId) qs.set('modelId', modelId)
  const operations = useQuery({
    queryKey: ['catalog', 'labor-operations', qs.toString()],
    queryFn: () => api.get<LaborOperation[]>(`/api/v1/catalog/labor-operations?${qs}`),
    enabled: ready,
  })
  const rates = useQuery({
    queryKey: ['catalog', 'labor-rates', distributorId],
    queryFn: () => api.get<LaborRate[]>(`/api/v1/catalog/labor-rates?distributorId=${distributorId}`),
    enabled: ready,
  })

  return (
    <Space direction="vertical" size="large" style={{ width: '100%' }}>
      <Card className="page-card"
        title="İşçilik operasyonları"
        extra={
          <Space wrap>
            {selector}
            <Select
              allowClear
              showSearch
              optionFilterProp="label"
              placeholder="Model (modele özel süre)"
              style={{ width: 260 }}
              value={modelId}
              onChange={setModelId}
              options={modelOptions(brands.data)}
            />
            {editable && <Button type="primary" icon={<PlusOutlined />} onClick={() => setEditing('new')}>Yeni operasyon</Button>}
          </Space>
        }
      >
        <Table<LaborOperation>
          rowKey="id"
          size="middle"
          loading={operations.isFetching}
          dataSource={operations.data}
          pagination={false}
          columns={[
            { title: 'Kod', dataIndex: 'code', width: 180 },
            {
              title: 'Operasyon',
              dataIndex: 'name',
              render: (name: string, op) => (
                <>
                  {name} {!op.active && <Tag>Pasif</Tag>}
                </>
              ),
            },
            { title: 'Varsayılan süre', dataIndex: 'defaultHours', align: 'right', width: 140, render: formatHours },
            ...(modelId
              ? [{
                  title: 'Bu modelde',
                  dataIndex: 'hoursForModel',
                  align: 'right' as const,
                  width: 140,
                  render: (h: number, op: LaborOperation) => (
                    <Tag color={op.hoursByModel[modelId] ? 'orange' : undefined}>{formatHours(h)}</Tag>
                  ),
                }]
              : [{
                  title: 'Modele özel süre',
                  width: 150,
                  render: (_: unknown, op: LaborOperation) => `${Object.keys(op.hoursByModel).length} model`,
                }]),
            {
              title: '',
              width: 60,
              render: (_, op) => editable && <Button size="small" icon={<EditOutlined />} onClick={() => setEditing(op)} />,
            },
          ]}
        />
      </Card>

      <Row gutter={16}>
        <Col xs={24} xl={12}>
          <Card
            title="Saat ücretleri"
            extra={editable && <Button icon={<PlusOutlined />} onClick={() => setAddingRate(true)}>Yeni ücret</Button>}
          >
            <Alert
              type="info"
              showIcon
              style={{ marginBottom: 12 }}
              message="Ücretler silinmez; yeni yürürlük tarihiyle eklenir. Geçmiş iş emirleri o günkü ücretle hesaplanır."
            />
            <Table<LaborRate>
              rowKey="id"
              size="small"
              loading={rates.isFetching}
              dataSource={rates.data}
              pagination={false}
              columns={[
                { title: 'Geçerli olduğu bayi', dataIndex: 'dealerName', render: (n?: string) => n ?? <Tag color="blue">Tüm bayiler (varsayılan)</Tag> },
                { title: 'Yürürlük', dataIndex: 'validFrom', width: 120, render: formatDate },
                { title: 'Saat ücreti', dataIndex: 'hourlyRate', align: 'right', width: 130, render: formatMoney },
              ]}
            />
          </Card>
        </Col>
        <Col xs={24} xl={12}>
          {ready && <QuoteCard operations={operations.data} brands={brands.data} />}
        </Col>
      </Row>

      {editing && (
        <OperationModal operation={editing === 'new' ? undefined : editing} brands={brands.data} onClose={() => setEditing(undefined)} />
      )}
      {addingRate && <RateModal onClose={() => setAddingRate(false)} />}
    </Space>
  )
}

function QuoteCard({ operations, brands }: { operations?: LaborOperation[]; brands?: Brand[] }) {
  const me = useMe()
  const onError = useApiError()
  const [quote, setQuote] = useState<LaborQuote>()
  const isDealer = me.data?.organization.type === 'DEALER'
  const dealers = useQuery({
    queryKey: ['admin', 'organizations', 'DEALER'],
    queryFn: () => api.get<Organization[]>('/api/v1/admin/organizations?type=DEALER'),
    enabled: !isDealer && me.data?.permissions.ADMIN_ORGANIZATIONS !== undefined,
  })
  const calculate = useMutation({
    mutationFn: (v: { operationId: string; modelId: string; dealerId?: string; date: Dayjs }) => {
      const qs = new URLSearchParams({ operationId: v.operationId, modelId: v.modelId, date: v.date.format('YYYY-MM-DD') })
      if (v.dealerId) qs.set('dealerId', v.dealerId)
      return api.get<LaborQuote>(`/api/v1/catalog/labor-quote?${qs}`)
    },
    onSuccess: setQuote,
    onError: (e) => {
      setQuote(undefined)
      onError(e)
    },
  })
  return (
    <Card title="İşçilik fiyatı hesapla">
      <Form layout="vertical" initialValues={{ date: dayjs() }} onFinish={(v) => calculate.mutate(v)}>
        <Form.Item name="operationId" label="Operasyon" rules={[{ required: true }]}>
          <Select showSearch optionFilterProp="label" options={operations?.map((o) => ({ value: o.id, label: o.name }))} />
        </Form.Item>
        <Form.Item name="modelId" label="Model" rules={[{ required: true }]}>
          <Select showSearch optionFilterProp="label" options={modelOptions(brands)} />
        </Form.Item>
        <Space.Compact block>
          {!isDealer && (
            <Form.Item name="dealerId" label="Bayi" style={{ width: '60%' }}>
              <Select allowClear showSearch optionFilterProp="label" placeholder="Varsayılan ücret" options={dealers.data?.map((d) => ({ value: d.id, label: d.name }))} />
            </Form.Item>
          )}
          <Form.Item name="date" label="Tarih" style={{ width: isDealer ? '100%' : '40%' }}>
            <DatePicker format="DD.MM.YYYY" style={{ width: '100%' }} />
          </Form.Item>
        </Space.Compact>
        <Button htmlType="submit" type="primary" loading={calculate.isPending}>Hesapla</Button>
      </Form>
      {quote && (
        <Descriptions bordered size="small" column={1} style={{ marginTop: 16 }}>
          <Descriptions.Item label="Standart süre">{formatHours(quote.hours)}</Descriptions.Item>
          <Descriptions.Item label="Saat ücreti">
            {formatMoney(quote.hourlyRate)} {quote.dealerSpecificRate && <Tag color="orange">Bayiye özel</Tag>}
            <span style={{ color: '#888' }}> ({formatDate(quote.rateValidFrom)} itibarıyla)</span>
          </Descriptions.Item>
          <Descriptions.Item label="İşçilik (KDV hariç)"><b>{formatMoney(quote.netAmount)}</b></Descriptions.Item>
        </Descriptions>
      )}
    </Card>
  )
}

interface OperationForm {
  code: string
  name: string
  defaultHours: number
  active: boolean
  hours: Record<string, number | null>
}

function OperationModal({ operation, brands, onClose }: { operation?: LaborOperation; brands?: Brand[]; onClose: () => void }) {
  const [form] = Form.useForm<OperationForm>()
  const queryClient = useQueryClient()
  const onError = useApiError()
  const { message } = App.useApp()
  const save = useMutation({
    mutationFn: (v: OperationForm) => {
      if (!operation) return api.post('/api/v1/catalog/labor-operations', { code: v.code, name: v.name, defaultHours: v.defaultHours })
      // Boş bırakılan model süreleri gönderilmez: o model varsayılan süreyi kullanır.
      const hoursByModel = Object.fromEntries(Object.entries(v.hours ?? {}).filter(([, h]) => h != null))
      return api.put(`/api/v1/catalog/labor-operations/${operation.id}`, {
        name: v.name, defaultHours: v.defaultHours, active: v.active, hoursByModel, version: operation.version,
      })
    },
    onSuccess: () => {
      message.success('Operasyon kaydedildi')
      void queryClient.invalidateQueries({ queryKey: ['catalog', 'labor-operations'] })
      onClose()
    },
    onError: (e) => onError(e, form),
  })
  const models = (brands ?? []).flatMap((b) => b.models.map((m) => ({ ...m, brandName: b.name })))
  return (
    <Modal open width={680} title={operation ? `Operasyon: ${operation.code}` : 'Yeni operasyon'} okText="Kaydet" cancelText="Vazgeç"
      confirmLoading={save.isPending} onOk={() => form.submit()} onCancel={onClose}>
      <Form<OperationForm> form={form} layout="vertical" onFinish={(v) => save.mutate(v)}
        initialValues={operation ? { ...operation, hours: operation.hoursByModel } : { defaultHours: 1, active: true }}>
        <Space.Compact block>
          <Form.Item name="code" label="Kod" rules={[{ required: true }]} style={{ width: '30%' }}>
            <Input disabled={!!operation} />
          </Form.Item>
          <Form.Item name="name" label="Ad" rules={[{ required: true }]} style={{ width: '45%' }}>
            <Input />
          </Form.Item>
          <Form.Item name="defaultHours" label="Varsayılan süre" rules={[{ required: true }]} style={{ width: '25%' }}>
            <InputNumber min={0.05} max={100} step={0.1} precision={2} decimalSeparator="," addonAfter="sa" style={{ width: '100%' }} />
          </Form.Item>
        </Space.Compact>
        {operation && (
          <>
            <Form.Item name="active" label="Aktif" valuePropName="checked">
              <Switch />
            </Form.Item>
            <Table
              rowKey="id"
              size="small"
              pagination={false}
              scroll={{ y: 280 }}
              dataSource={models}
              columns={[
                { title: 'Marka', dataIndex: 'brandName', width: 120 },
                { title: 'Model', dataIndex: 'name' },
                {
                  title: 'Modele özel süre',
                  width: 170,
                  render: (_, m) => (
                    <Form.Item name={['hours', m.id]} noStyle>
                      <InputNumber min={0.05} max={100} step={0.1} precision={2} decimalSeparator="," placeholder="varsayılan" style={{ width: 140 }} />
                    </Form.Item>
                  ),
                },
              ]}
            />
          </>
        )}
      </Form>
    </Modal>
  )
}

function RateModal({ onClose }: { onClose: () => void }) {
  const [form] = Form.useForm()
  const queryClient = useQueryClient()
  const onError = useApiError()
  const { message } = App.useApp()
  const dealers = useQuery({
    queryKey: ['admin', 'organizations', 'DEALER'],
    queryFn: () => api.get<Organization[]>('/api/v1/admin/organizations?type=DEALER'),
  })
  const save = useMutation({
    mutationFn: (v: { dealerId?: string; hourlyRate: number; validFrom: Dayjs }) =>
      api.post('/api/v1/catalog/labor-rates', { ...v, validFrom: v.validFrom.format('YYYY-MM-DD') }),
    onSuccess: () => {
      message.success('Saat ücreti eklendi')
      void queryClient.invalidateQueries({ queryKey: ['catalog', 'labor-rates'] })
      onClose()
    },
    onError: (e) => onError(e, form),
  })
  return (
    <Modal open title="Yeni saat ücreti" okText="Kaydet" cancelText="Vazgeç" confirmLoading={save.isPending}
      onOk={() => form.submit()} onCancel={onClose}>
      <Form form={form} layout="vertical" onFinish={(v) => save.mutate(v)} initialValues={{ validFrom: dayjs() }}>
        <Form.Item name="dealerId" label="Bayi" extra="Boş bırakılırsa tüm bayiler için varsayılan ücret olur.">
          <Select allowClear showSearch optionFilterProp="label" placeholder="Tüm bayiler" options={dealers.data?.map((d) => ({ value: d.id, label: d.name }))} />
        </Form.Item>
        <Space.Compact block>
          <Form.Item name="hourlyRate" label="Saat ücreti (KDV hariç)" rules={[{ required: true }]} style={{ width: '55%' }}>
            <InputNumber min={0.01} precision={2} decimalSeparator="," addonAfter="₺" style={{ width: '100%' }} />
          </Form.Item>
          <Form.Item name="validFrom" label="Yürürlük tarihi" rules={[{ required: true }]} style={{ width: '45%' }}>
            <DatePicker format="DD.MM.YYYY" disabledDate={(d) => d.isBefore(dayjs(), 'day')} style={{ width: '100%' }} />
          </Form.Item>
        </Space.Compact>
      </Form>
    </Modal>
  )
}
