import { EditOutlined, PlusOutlined } from '@ant-design/icons'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { App, Button, Card, Empty, Form, Input, InputNumber, Modal, Select, Space, Switch, Table, Tag, Typography } from 'antd'
import { useState } from 'react'
import { useMe } from '../../app/me'
import { api } from '../../shared/api/http'
import { useApiError } from '../../shared/ui/useApiError'
import { CATEGORY_LABELS, canEditCatalog, useBrands, useDistributorChoice } from './shared'
import type { Brand, Category, VehicleModel } from './types'

/** Markalar ve modelleri. Model; işçilik süresi, parça uyumluluğu ve garanti kuralının bağlandığı yerdir. */
export function ModelsPage() {
  const me = useMe()
  const editable = canEditCatalog(me.data, 'CATALOG_MODELS')
  const { distributorId, selector } = useDistributorChoice(false)
  const brands = useBrands(distributorId)
  const [brandModal, setBrandModal] = useState<Brand | 'new'>()
  const [modelModal, setModelModal] = useState<{ brand: Brand; model?: VehicleModel }>()

  return (
    <Card className="page-card"
      title="Marka ve Modeller"
      extra={
        <Space>
          {selector}
          {editable && <Button type="primary" icon={<PlusOutlined />} onClick={() => setBrandModal('new')}>Yeni marka</Button>}
        </Space>
      }
      loading={brands.isLoading}
    >
      {brands.data?.length === 0 && <Empty description="Henüz marka yok" />}
      <Space direction="vertical" size="large" style={{ width: '100%' }}>
        {brands.data?.map((brand) => (
          <Card
            key={brand.id}
            type="inner"
            title={
              <Space>
                {brand.name}
                <Typography.Text type="secondary" code>{brand.code}</Typography.Text>
                {!brand.active && <Tag>Pasif</Tag>}
              </Space>
            }
            extra={
              editable && (
                <Space>
                  <Button size="small" icon={<EditOutlined />} onClick={() => setBrandModal(brand)}>Marka</Button>
                  <Button size="small" icon={<PlusOutlined />} onClick={() => setModelModal({ brand })}>Model</Button>
                </Space>
              )
            }
          >
            <Table<VehicleModel>
              rowKey="id"
              size="small"
              pagination={false}
              dataSource={brand.models}
              columns={[
                { title: 'Kod', dataIndex: 'code', width: 120 },
                { title: 'Model', dataIndex: 'name' },
                { title: 'Kategori', dataIndex: 'category', width: 140, render: (c: Category) => CATEGORY_LABELS[c] },
                { title: 'Motor', dataIndex: 'engineCc', width: 100, render: (cc?: number) => (cc ? `${cc} cc` : '—') },
                { title: 'Durum', dataIndex: 'active', width: 90, render: (a: boolean) => (a ? <Tag color="green">Aktif</Tag> : <Tag>Pasif</Tag>) },
                {
                  title: '',
                  width: 60,
                  render: (_, m) => editable && <Button size="small" icon={<EditOutlined />} onClick={() => setModelModal({ brand, model: m })} />,
                },
              ]}
            />
          </Card>
        ))}
      </Space>
      {brandModal && <BrandModal brand={brandModal === 'new' ? undefined : brandModal} onClose={() => setBrandModal(undefined)} />}
      {modelModal && <ModelModal {...modelModal} onClose={() => setModelModal(undefined)} />}
    </Card>
  )
}

function useSaved(onClose: () => void, text: string) {
  const queryClient = useQueryClient()
  const { message } = App.useApp()
  return () => {
    message.success(text)
    void queryClient.invalidateQueries({ queryKey: ['catalog', 'brands'] })
    onClose()
  }
}

function BrandModal({ brand, onClose }: { brand?: Brand; onClose: () => void }) {
  const [form] = Form.useForm()
  const onError = useApiError()
  const saved = useSaved(onClose, 'Marka kaydedildi')
  const save = useMutation({
    mutationFn: (v: { code: string; name: string; active: boolean }) =>
      brand
        ? api.put(`/api/v1/catalog/brands/${brand.id}`, { name: v.name, active: v.active, version: brand.version })
        : api.post('/api/v1/catalog/brands', { code: v.code, name: v.name }),
    onSuccess: saved,
    onError: (e) => onError(e, form),
  })
  return (
    <Modal open title={brand ? 'Markayı düzenle' : 'Yeni marka'} okText="Kaydet" cancelText="Vazgeç"
      confirmLoading={save.isPending} onOk={() => form.submit()} onCancel={onClose}>
      <Form form={form} layout="vertical" onFinish={(v) => save.mutate(v)} initialValues={brand ?? { active: true }}>
        <Form.Item name="code" label="Kod" rules={[{ required: true }]}>
          <Input disabled={!!brand} />
        </Form.Item>
        <Form.Item name="name" label="Ad" rules={[{ required: true }]}>
          <Input />
        </Form.Item>
        {brand && (
          <Form.Item name="active" label="Aktif" valuePropName="checked">
            <Switch />
          </Form.Item>
        )}
      </Form>
    </Modal>
  )
}

function ModelModal({ brand, model, onClose }: { brand: Brand; model?: VehicleModel; onClose: () => void }) {
  const [form] = Form.useForm()
  const onError = useApiError()
  const saved = useSaved(onClose, 'Model kaydedildi')
  const category = Form.useWatch('category', form) as Category | undefined
  const save = useMutation({
    mutationFn: (v: { code: string; name: string; category: Category; engineCc?: number; active: boolean }) => {
      const engineCc = v.category === 'ELECTRIC' ? null : v.engineCc
      return model
        ? api.put(`/api/v1/catalog/models/${model.id}`, { ...v, engineCc, version: model.version })
        : api.post('/api/v1/catalog/models', { ...v, engineCc, brandId: brand.id })
    },
    onSuccess: saved,
    onError: (e) => onError(e, form),
  })
  return (
    <Modal open title={model ? `Model: ${model.name}` : `${brand.name} — yeni model`} okText="Kaydet" cancelText="Vazgeç"
      confirmLoading={save.isPending} onOk={() => form.submit()} onCancel={onClose}>
      <Form form={form} layout="vertical" onFinish={(v) => save.mutate(v)} initialValues={model ?? { active: true, category: 'NAKED' }}>
        <Form.Item name="code" label="Kod" rules={[{ required: true }]}>
          <Input disabled={!!model} />
        </Form.Item>
        <Form.Item name="name" label="Ad" rules={[{ required: true }]}>
          <Input />
        </Form.Item>
        <Space.Compact block>
          <Form.Item name="category" label="Kategori" style={{ width: '50%' }}>
            <Select options={Object.entries(CATEGORY_LABELS).map(([value, label]) => ({ value, label }))} />
          </Form.Item>
          <Form.Item name="engineCc" label="Motor hacmi" style={{ width: '50%' }}
            rules={[{ required: category !== 'ELECTRIC', message: 'Motor hacmi zorunlu' }]}>
            <InputNumber min={49} max={2000} addonAfter="cc" disabled={category === 'ELECTRIC'} style={{ width: '100%' }} />
          </Form.Item>
        </Space.Compact>
        {model && (
          <Form.Item name="active" label="Aktif" valuePropName="checked">
            <Switch />
          </Form.Item>
        )}
      </Form>
    </Modal>
  )
}
