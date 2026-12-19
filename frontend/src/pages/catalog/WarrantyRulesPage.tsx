import { DeleteOutlined, EditOutlined, PlusOutlined } from '@ant-design/icons'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import {
  Alert, App, Button, Card, DatePicker, Form, InputNumber, Modal, Popconfirm, Radio, Result, Select, Space, Switch, Table, Tabs, Tag,
} from 'antd'
import dayjs, { type Dayjs } from 'dayjs'
import { useState } from 'react'
import { can, useMe } from '../../app/me'
import { api } from '../../shared/api/http'
import { useApiError } from '../../shared/ui/useApiError'
import { canEditCatalog, formatDate, modelOptions, useBrands, useDistributorChoice, usePartGroups } from './shared'
import type { PartGroup, PhotoPolicy, Policy, WarrantyDecision, WarrantyRule } from './types'

/** Garanti kuralları (model geneli + parça grubu istisnaları), garanti kontrolü ve distribütörün servis politikası. */
export function WarrantyRulesPage() {
  const { distributorId, selector, ready } = useDistributorChoice(true)
  const brands = useBrands(distributorId)
  const groups = usePartGroups(distributorId)
  const [modelId, setModelId] = useState<string>()
  const modelSelect = (
    <Select
      showSearch
      optionFilterProp="label"
      placeholder="Model seçin"
      style={{ width: 260 }}
      value={modelId}
      onChange={setModelId}
      options={modelOptions(brands.data)}
    />
  )

  return (
    <Card className="page-card" title="Garanti Kuralları" extra={selector}>
      <Tabs
        items={[
          {
            key: 'rules',
            label: 'Kurallar',
            children: (
              <Space direction="vertical" style={{ width: '100%' }}>
                {modelSelect}
                {modelId && <RulesTable key={modelId} modelId={modelId} groups={groups.data} />}
              </Space>
            ),
          },
          {
            key: 'check',
            label: 'Garanti kontrolü',
            children: (
              <Space direction="vertical" style={{ width: '100%' }}>
                {modelSelect}
                {modelId && <CheckForm modelId={modelId} groups={groups.data} />}
              </Space>
            ),
          },
          { key: 'policy', label: 'Servis politikası', children: ready && <PolicyForm key={distributorId} distributorId={distributorId!} /> },
        ]}
      />
    </Card>
  )
}

function RulesTable({ modelId, groups }: { modelId: string; groups?: PartGroup[] }) {
  const me = useMe()
  const editable = canEditCatalog(me.data, 'CATALOG_WARRANTY_RULES')
  const queryClient = useQueryClient()
  const onError = useApiError()
  const { message } = App.useApp()
  const [editing, setEditing] = useState<WarrantyRule | 'new'>()
  const rules = useQuery({
    queryKey: ['catalog', 'warranty-rules', modelId],
    queryFn: () => api.get<WarrantyRule[]>(`/api/v1/catalog/warranty-rules?modelId=${modelId}`),
  })
  const remove = useMutation({
    mutationFn: (id: string) => api.delete(`/api/v1/catalog/warranty-rules/${id}`),
    onSuccess: () => {
      message.success('Kural silindi')
      void queryClient.invalidateQueries({ queryKey: ['catalog', 'warranty-rules', modelId] })
    },
    onError: (e) => onError(e),
  })
  const used = new Set(rules.data?.map((r) => r.partGroupId ?? 'BASE'))
  return (
    <>
      <Table<WarrantyRule>
        rowKey="id"
        size="middle"
        loading={rules.isFetching}
        dataSource={rules.data}
        pagination={false}
        columns={[
          {
            title: 'Kapsam',
            render: (_, r) => (r.partGroupId ? <>Parça grubu: <b>{r.partGroupName}</b></> : <Tag color="blue">Modelin genel kuralı</Tag>),
          },
          { title: 'Süre', dataIndex: 'months', width: 120, render: (m: number) => `${m} ay` },
          { title: 'Km sınırı', dataIndex: 'maxKm', width: 140, render: (km?: number) => (km ? `${km.toLocaleString('tr-TR')} km` : 'Sınırsız') },
          {
            title: '',
            width: 100,
            render: (_, r) =>
              editable && (
                <Space>
                  <Button size="small" icon={<EditOutlined />} onClick={() => setEditing(r)} />
                  {r.partGroupId && (
                    <Popconfirm title="Kural silinsin mi?" okText="Sil" cancelText="Vazgeç" onConfirm={() => remove.mutate(r.id)}>
                      <Button size="small" danger icon={<DeleteOutlined />} />
                    </Popconfirm>
                  )}
                </Space>
              ),
          },
        ]}
        footer={() => editable && <Button icon={<PlusOutlined />} onClick={() => setEditing('new')}>Kural ekle</Button>}
      />
      {editing && (
        <RuleModal
          modelId={modelId}
          rule={editing === 'new' ? undefined : editing}
          groups={(groups ?? []).filter((g) => !used.has(g.id))}
          baseExists={used.has('BASE')}
          onClose={() => setEditing(undefined)}
        />
      )}
    </>
  )
}

function RuleModal(props: { modelId: string; rule?: WarrantyRule; groups: PartGroup[]; baseExists: boolean; onClose: () => void }) {
  const { modelId, rule, groups, baseExists, onClose } = props
  const [form] = Form.useForm()
  const queryClient = useQueryClient()
  const onError = useApiError()
  const { message } = App.useApp()
  const save = useMutation({
    mutationFn: (v: { partGroupId?: string; months: number; unlimitedKm: boolean; maxKm?: number }) => {
      const maxKm = v.unlimitedKm ? null : v.maxKm
      return rule
        ? api.put(`/api/v1/catalog/warranty-rules/${rule.id}`, { months: v.months, maxKm, version: rule.version })
        : api.post('/api/v1/catalog/warranty-rules', { modelId, partGroupId: v.partGroupId, months: v.months, maxKm })
    },
    onSuccess: () => {
      message.success('Garanti kuralı kaydedildi')
      void queryClient.invalidateQueries({ queryKey: ['catalog', 'warranty-rules', modelId] })
      onClose()
    },
    onError: (e) => onError(e, form),
  })
  const unlimited = Form.useWatch('unlimitedKm', form)
  return (
    <Modal open title={rule ? 'Kuralı düzenle' : 'Yeni garanti kuralı'} okText="Kaydet" cancelText="Vazgeç"
      confirmLoading={save.isPending} onOk={() => form.submit()} onCancel={onClose}>
      <Form form={form} layout="vertical" onFinish={(v) => save.mutate(v)}
        initialValues={rule ? { ...rule, unlimitedKm: rule.maxKm == null } : { months: 24, maxKm: 20000, unlimitedKm: false }}>
        {!rule && (
          <Form.Item name="partGroupId" label="Kapsam" rules={[{ required: baseExists, message: 'Genel kural zaten var; parça grubu seçin' }]}>
            <Select
              allowClear={!baseExists}
              placeholder={baseExists ? 'Parça grubu' : 'Modelin genel kuralı'}
              options={groups.map((g) => ({ value: g.id, label: g.name }))}
            />
          </Form.Item>
        )}
        <Form.Item name="months" label="Garanti süresi" rules={[{ required: true }]}>
          <InputNumber min={1} max={120} addonAfter="ay" />
        </Form.Item>
        <Form.Item name="unlimitedKm" label="Km sınırı yok" valuePropName="checked">
          <Switch />
        </Form.Item>
        {!unlimited && (
          <Form.Item name="maxKm" label="Km sınırı" rules={[{ required: true }]}>
            <InputNumber min={1} step={1000} addonAfter="km" style={{ width: 200 }} />
          </Form.Item>
        )}
      </Form>
    </Modal>
  )
}

const REASONS: Record<WarrantyDecision['reason'], string> = {
  COVERED: 'Garanti kapsamında',
  TIME_EXPIRED: 'Garanti süresi dolmuş',
  KM_EXCEEDED: 'Km sınırı aşılmış',
  NO_RULE: 'Bu model için garanti kuralı tanımlı değil',
}

function CheckForm({ modelId, groups }: { modelId: string; groups?: PartGroup[] }) {
  const onError = useApiError()
  const [decision, setDecision] = useState<WarrantyDecision>()
  const check = useMutation({
    mutationFn: (v: { partGroupId?: string; saleDate: Dayjs; serviceDate: Dayjs; km: number }) => {
      const qs = new URLSearchParams({
        modelId,
        saleDate: v.saleDate.format('YYYY-MM-DD'),
        serviceDate: v.serviceDate.format('YYYY-MM-DD'),
        km: String(v.km),
      })
      if (v.partGroupId) qs.set('partGroupId', v.partGroupId)
      return api.get<WarrantyDecision>(`/api/v1/catalog/warranty-check?${qs}`)
    },
    onSuccess: setDecision,
    onError: (e) => onError(e),
  })
  return (
    <>
      <Form layout="inline" initialValues={{ serviceDate: dayjs(), km: 0 }} onFinish={(v) => check.mutate(v)} style={{ rowGap: 12 }}>
        <Form.Item name="partGroupId">
          <Select allowClear placeholder="Parça grubu (opsiyonel)" style={{ width: 200 }}
            options={groups?.map((g) => ({ value: g.id, label: g.name }))} />
        </Form.Item>
        <Form.Item name="saleDate" label="Satış tarihi" rules={[{ required: true }]}>
          <DatePicker format="DD.MM.YYYY" />
        </Form.Item>
        <Form.Item name="serviceDate" label="Servis tarihi" rules={[{ required: true }]}>
          <DatePicker format="DD.MM.YYYY" />
        </Form.Item>
        <Form.Item name="km" label="Km" rules={[{ required: true }]}>
          <InputNumber min={0} step={1000} />
        </Form.Item>
        <Button type="primary" htmlType="submit" loading={check.isPending}>Kontrol et</Button>
      </Form>
      {decision && (
        <Result
          status={decision.covered ? 'success' : decision.reason === 'NO_RULE' ? 'warning' : 'error'}
          title={REASONS[decision.reason]}
          subTitle={[
            decision.expiresOn && `Bitiş tarihi: ${formatDate(decision.expiresOn)}`,
            decision.maxKm && `Km sınırı: ${decision.maxKm.toLocaleString('tr-TR')}`,
            decision.partGroupSpecific && 'Parça grubuna özel kural uygulandı',
          ].filter(Boolean).join(' · ')}
        />
      )}
    </>
  )
}

function PolicyForm({ distributorId }: { distributorId: string }) {
  const me = useMe()
  const editable = canEditCatalog(me.data, 'CATALOG_WARRANTY_RULES')
  const [form] = Form.useForm()
  const queryClient = useQueryClient()
  const onError = useApiError()
  const { message } = App.useApp()
  const policy = useQuery({
    queryKey: ['catalog', 'policy', distributorId],
    queryFn: () => api.get<Policy>(`/api/v1/catalog/policy?distributorId=${distributorId}`),
    enabled: can(me.data, 'CATALOG_WARRANTY_RULES'),
  })
  const save = useMutation({
    mutationFn: (v: { preApprovalRequired: boolean; photoPolicy: PhotoPolicy; laborVatRate: number; claimSubmissionDays: number }) =>
      api.put<Policy>('/api/v1/catalog/policy', { ...v, version: policy.data!.version }),
    onSuccess: () => {
      message.success('Servis politikası kaydedildi')
      void queryClient.invalidateQueries({ queryKey: ['catalog', 'policy', distributorId] })
    },
    onError: (e) => onError(e, form),
  })
  if (!policy.data) return null
  return (
    <Form key={policy.data.version} form={form} layout="vertical" style={{ maxWidth: 520 }} disabled={!editable}
      initialValues={policy.data} onFinish={(v) => save.mutate(v)}>
      <Alert type="info" showIcon style={{ marginBottom: 16 }}
        message="Bu kurallar bayilerdeki iş emirlerine ve garanti başvurularına uygulanır. Değişiklik yeni kayıtlarda geçerli olur: açılmış başvurunun son günü oluştuğu andaki süreyle hesaplanmıştır." />
      <Form.Item name="preApprovalRequired" label="İşe başlamadan önce distribütör onayı" valuePropName="checked">
        <Switch checkedChildren="Zorunlu" unCheckedChildren="Gerekmez" />
      </Form.Item>
      <Form.Item name="photoPolicy" label="İş emrinde fotoğraf">
        <Radio.Group
          options={[
            { value: 'REQUIRED', label: 'Zorunlu' },
            { value: 'OPTIONAL', label: 'İsteğe bağlı' },
            { value: 'NONE', label: 'Kapalı' },
          ]}
        />
      </Form.Item>
      <Form.Item name="laborVatRate" label="İşçilik KDV oranı" extra="Parçalarda oran parça kartından gelir; işçilikte bu politikadan.">
        <Select style={{ width: 120 }} options={[0, 1, 10, 20].map((r) => ({ value: r, label: `%${r}` }))} />
      </Form.Item>
      <Form.Item name="claimSubmissionDays" label="Garanti başvurusu gönderme süresi"
                 extra="İş emri tamamlandıktan sonra bayinin başvuruyu gönderebileceği gün sayısı. Süre geçen taslak gönderilemez."
                 rules={[{ required: true, message: 'Süre gerekli' }]}>
        <InputNumber min={1} max={365} suffix="gün" style={{ width: 140 }} />
      </Form.Item>
      {editable && <Button type="primary" htmlType="submit" loading={save.isPending}>Kaydet</Button>}
    </Form>
  )
}
