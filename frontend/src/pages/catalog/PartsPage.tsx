import { EditOutlined, PlusOutlined } from '@ant-design/icons'
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { App, Button, Card, Form, Input, InputNumber, Modal, Select, Space, Switch, Table, Tag, Typography } from 'antd'
import { useState } from 'react'
import { useMe } from '../../app/me'
import { api, type PageResponse } from '../../shared/api/http'
import { useApiError } from '../../shared/ui/useApiError'
import { canEditCatalog, formatMoney, modelOptions, UNIT_LABELS, useBrands, useDistributorChoice, usePartGroups } from './shared'
import type { Part, PartGroup, Unit } from './types'

/**
 * Yedek parçalar. Arama sunucu tarafında yapılır (ad veya kod içinde geçen, Türkçe büyük/küçük harf duyarsız).
 * Model filtresi, o modele uyan parçaları ve her modelde kullanılan evrensel sarf malzemelerini getirir.
 */
export function PartsPage() {
  const me = useMe()
  const editable = canEditCatalog(me.data, 'CATALOG_PARTS')
  const { distributorId, selector } = useDistributorChoice(false)
  const brands = useBrands(distributorId)
  const groups = usePartGroups(distributorId)

  const [page, setPage] = useState(0)
  const [size, setSize] = useState(20)
  const [q, setQ] = useState('')
  const [groupId, setGroupId] = useState<string>()
  const [modelId, setModelId] = useState<string>()
  const [onlyActive, setOnlyActive] = useState(true)
  const [editing, setEditing] = useState<Part | 'new'>()
  const [addingGroup, setAddingGroup] = useState(false)

  const params = new URLSearchParams({ page: String(page), size: String(size) })
  if (q) params.set('q', q)
  if (distributorId) params.set('distributorId', distributorId)
  if (groupId) params.set('groupId', groupId)
  if (modelId) params.set('modelId', modelId)
  if (onlyActive) params.set('active', 'true')
  const parts = useQuery({
    queryKey: ['catalog', 'parts', params.toString()],
    queryFn: () => api.get<PageResponse<Part>>(`/api/v1/catalog/parts?${params}`),
    placeholderData: keepPreviousData,
  })

  const resetPage = <T,>(set: (v: T) => void) => (v: T) => {
    set(v)
    setPage(0)
  }

  return (
    <Card className="page-card"
      title="Yedek Parçalar"
      extra={editable && (
        <Space>
          <Button icon={<PlusOutlined />} onClick={() => setAddingGroup(true)}>Yeni grup</Button>
          <Button type="primary" icon={<PlusOutlined />} onClick={() => setEditing('new')}>Yeni parça</Button>
        </Space>
      )}
    >
      <Space style={{ marginBottom: 16 }} wrap>
        {selector}
        <Input.Search placeholder="Parça adı veya kodu" allowClear onSearch={resetPage(setQ)} style={{ width: 260 }} />
        <Select
          allowClear
          placeholder="Parça grubu"
          style={{ width: 180 }}
          value={groupId}
          onChange={resetPage(setGroupId)}
          options={groups.data?.map((g) => ({ value: g.id, label: g.name }))}
        />
        <Select
          allowClear
          showSearch
          optionFilterProp="label"
          placeholder="Uyumlu model"
          style={{ width: 240 }}
          value={modelId}
          onChange={resetPage(setModelId)}
          options={modelOptions(brands.data)}
        />
        <Space>
          <Switch checked={onlyActive} onChange={resetPage(setOnlyActive)} /> Yalnızca aktif
        </Space>
      </Space>
      <Table<Part>
        rowKey="id"
        size="middle"
        scroll={{ x: 1100 }}
        loading={parts.isFetching}
        dataSource={parts.data?.content}
        pagination={{
          current: page + 1,
          pageSize: size,
          total: parts.data?.totalElements,
          showSizeChanger: true,
          showTotal: (t) => `Toplam ${t} parça`,
          onChange: (p, s) => {
            setPage(p - 1)
            setSize(s)
          },
        }}
        columns={[
          { title: 'Kod', dataIndex: 'code', width: 200, render: (c: string) => <Typography.Text code style={{ whiteSpace: 'nowrap' }}>{c}</Typography.Text> },
          {
            title: 'Parça',
            dataIndex: 'name',
            render: (name: string, p) => (
              <>
                {name}
                {!p.active && <Tag style={{ marginLeft: 8 }}>Pasif</Tag>}
              </>
            ),
          },
          { title: 'Grup', dataIndex: 'partGroupName', width: 140 },
          { title: 'Birim', dataIndex: 'unit', width: 80, render: (u: Unit) => UNIT_LABELS[u] },
          { title: 'Liste fiyatı', dataIndex: 'listPrice', align: 'right', width: 130, render: formatMoney },
          { title: 'KDV dahil', dataIndex: 'priceWithVat', align: 'right', width: 130, render: formatMoney },
          {
            title: 'Uyumlu modeller',
            render: (_, p) =>
              p.universal ? <Tag color="blue">Tüm modeller</Tag> : p.fitModels.map((m) => <Tag key={m.id}>{m.code}</Tag>),
          },
          {
            title: '', fixed: 'right',
            width: 60,
            render: (_, p) => editable && <Button size="small" icon={<EditOutlined />} onClick={() => setEditing(p)} />,
          },
        ]}
      />
      {addingGroup && <PartGroupModal onClose={() => setAddingGroup(false)} />}
      {editing && <PartModal part={editing === 'new' ? undefined : editing} onClose={() => setEditing(undefined)} />}
    </Card>
  )
}

interface PartForm {
  code: string
  name: string
  partGroupId: string
  unit: Unit
  listPrice: number
  vatRate: number
  universal: boolean
  fitModelIds: string[]
  active: boolean
}

/** Parça grubu, parçaların sınıflandırıldığı başlıktır (ör. Fren, Filtre); distribütörün kataloğuna aittir. */
function PartGroupModal({ onClose }: { onClose: () => void }) {
  const [form] = Form.useForm<{ code: string; name: string }>()
  const queryClient = useQueryClient()
  const onError = useApiError()
  const { message } = App.useApp()
  const save = useMutation({
    mutationFn: (v: { code: string; name: string }) => api.post<PartGroup>('/api/v1/catalog/part-groups', v),
    onSuccess: () => {
      message.success('Parça grubu eklendi')
      void queryClient.invalidateQueries({ queryKey: ['catalog', 'part-groups'] })
      onClose()
    },
    onError: (e) => onError(e, form),
  })
  return (
    <Modal open title="Yeni parça grubu" okText="Kaydet" cancelText="Vazgeç" confirmLoading={save.isPending}
           onOk={() => form.submit()} onCancel={onClose}>
      <Form form={form} layout="vertical" onFinish={(v) => save.mutate(v)}>
        <Form.Item name="code" label="Kod" extra="Örnek: AKSESUAR. Türkçe harf ve boşluk kullanılmaz, sonradan değişmez."
                   rules={[{ required: true }, { pattern: /^[A-Za-z0-9][A-Za-z0-9._-]{0,39}$/, message: '1-40 karakter: harf (Türkçe olmayan), rakam, nokta, - ve _' }]}>
          <Input maxLength={40} />
        </Form.Item>
        <Form.Item name="name" label="Ad" rules={[{ required: true, whitespace: true }]}>
          <Input maxLength={100} />
        </Form.Item>
      </Form>
    </Modal>
  )
}

function PartModal({ part, onClose }: { part?: Part; onClose: () => void }) {
  const me = useMe()
  const distributorId = me.data?.organization.id
  const brands = useBrands(distributorId)
  const groups = usePartGroups(distributorId)
  const queryClient = useQueryClient()
  const onError = useApiError()
  const { message } = App.useApp()
  const [form] = Form.useForm<PartForm>()
  const universal = Form.useWatch('universal', form)

  const save = useMutation({
    mutationFn: (v: PartForm) => {
      const body = { ...v, fitModelIds: v.universal ? [] : v.fitModelIds }
      return part
        ? api.put<Part>(`/api/v1/catalog/parts/${part.id}`, { ...body, code: part.code, version: part.version })
        : api.post<Part>('/api/v1/catalog/parts', body)
    },
    onSuccess: () => {
      message.success(part ? 'Parça güncellendi' : 'Parça eklendi')
      void queryClient.invalidateQueries({ queryKey: ['catalog', 'parts'] })
      onClose()
    },
    onError: (e) => onError(e, form),
  })

  return (
    <Modal
      open
      width={640}
      title={part ? `Parça: ${part.code}` : 'Yeni parça'}
      okText="Kaydet"
      cancelText="Vazgeç"
      confirmLoading={save.isPending}
      onOk={() => form.submit()}
      onCancel={onClose}
    >
      <Form<PartForm>
        form={form}
        layout="vertical"
        onFinish={(v) => save.mutate(v)}
        initialValues={
          part
            ? { ...part, fitModelIds: part.fitModels.map((m) => m.id) }
            : { unit: 'ADET', vatRate: 20, universal: false, active: true, fitModelIds: [] }
        }
      >
        <Space.Compact block>
          <Form.Item name="code" label="Kod" rules={[{ required: true }]} style={{ width: '35%' }}>
            <Input disabled={!!part} placeholder="KA-K125N-FRE-001" />
          </Form.Item>
          <Form.Item name="name" label="Ad" rules={[{ required: true }]} style={{ width: '65%' }}>
            <Input />
          </Form.Item>
        </Space.Compact>
        <Space.Compact block>
          <Form.Item name="partGroupId" label="Grup" rules={[{ required: true }]} style={{ width: '35%' }}>
            <Select options={groups.data?.map((g) => ({ value: g.id, label: g.name }))}
                    notFoundContent="Önce “Yeni grup” ile bir parça grubu ekleyin" />
          </Form.Item>
          <Form.Item name="unit" label="Birim" style={{ width: '20%' }}>
            <Select options={Object.entries(UNIT_LABELS).map(([value, label]) => ({ value, label }))} />
          </Form.Item>
          <Form.Item name="listPrice" label="Liste fiyatı (KDV hariç)" rules={[{ required: true }]} style={{ width: '30%' }}>
            <InputNumber min={0} precision={2} decimalSeparator="," addonAfter="₺" style={{ width: '100%' }} />
          </Form.Item>
          <Form.Item name="vatRate" label="KDV %" style={{ width: '15%' }}>
            <Select options={[0, 1, 10, 20].map((r) => ({ value: r, label: `%${r}` }))} />
          </Form.Item>
        </Space.Compact>
        <Form.Item name="universal" label="Her modelde kullanılır (sarf malzemesi)" valuePropName="checked">
          <Switch />
        </Form.Item>
        {!universal && (
          <Form.Item name="fitModelIds" label="Uyumlu modeller" rules={[{ required: true, message: 'En az bir model seçin' }]}>
            <Select mode="multiple" optionFilterProp="label" options={modelOptions(brands.data)} />
          </Form.Item>
        )}
        <Form.Item name="active" label="Aktif" valuePropName="checked">
          <Switch />
        </Form.Item>
      </Form>
    </Modal>
  )
}
