import { SearchOutlined, UserAddOutlined } from '@ant-design/icons'
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Alert, App, Button, DatePicker, Descriptions, Form, Input, InputNumber, Modal, Select, Space } from 'antd'
import dayjs, { type Dayjs } from 'dayjs'
import { useState } from 'react'
import { useMe } from '../../app/me'
import { api, ApiError, type PageResponse } from '../../shared/api/http'
import { useApiError } from '../../shared/ui/useApiError'
import { formatDate } from '../catalog/shared'
import { useWarehouses, warehouseOptions } from '../inventory/shared'
import { formatKm, modelLabel, useVehicleModels } from './shared'
import type { Customer, Vehicle, WorkOrder } from './types'

/**
 * Yeni iş emri üç adımda: şasi numarasıyla aracı bul (yoksa kaydet), müşteriyi seç (yoksa ekle), şikâyeti yaz.
 * Araç platformda tek kayıttır; başka bayide kaydedilmiş bir araç da şasi numarasıyla bulunur.
 */
export function NewWorkOrderModal({ onClose, onCreated }: { onClose: () => void; onCreated: (id: string) => void }) {
  const me = useMe()
  const [vin, setVin] = useState('')
  const [vehicle, setVehicle] = useState<Vehicle>()
  const [notFound, setNotFound] = useState(false)
  const [form] = Form.useForm()
  const queryClient = useQueryClient()
  const onError = useApiError()
  const { message } = App.useApp()
  const warehouses = useWarehouses()
  const own = (warehouses.data ?? []).filter((w) => w.organizationId === me.data?.organization.id && w.active)

  const lookup = useMutation({
    mutationFn: (v: string) => api.get<Vehicle>(`/api/v1/service/vehicles/by-vin/${encodeURIComponent(v)}`),
    onSuccess: (v) => { setVehicle(v); setNotFound(false); form.setFieldValue('km', v.lastKm) },
    onError: (e) => {
      if (e instanceof ApiError && e.problem.status === 404) { setVehicle(undefined); setNotFound(true) } else onError(e)
    },
  })

  const open = useMutation({
    mutationFn: (v: { customerId: string; warehouseId: string; km: number; complaint: string }) =>
      api.post<WorkOrder>('/api/v1/service/work-orders', { ...v, vehicleId: vehicle!.id }),
    onSuccess: (w) => {
      message.success(`${w.number} açıldı`)
      void queryClient.invalidateQueries({ queryKey: ['service'] })
      onCreated(w.id)
    },
    onError: (e) => onError(e, form),
  })

  return (
    <Modal open width={760} title="Yeni iş emri" okText="İş emri aç" cancelText="Vazgeç" okButtonProps={{ disabled: !vehicle }}
           confirmLoading={open.isPending} onOk={() => form.submit()} onCancel={onClose}>
      <Space.Compact block style={{ marginBottom: 16 }}>
        <Input placeholder="Şasi numarası (17 karakter)" maxLength={17} value={vin} style={{ fontFamily: 'monospace' }}
               onChange={(e) => setVin(e.target.value.toUpperCase())} onPressEnter={() => vin && lookup.mutate(vin)} />
        <Button icon={<SearchOutlined />} loading={lookup.isPending} disabled={!vin} onClick={() => lookup.mutate(vin)}>Bul</Button>
      </Space.Compact>

      {notFound && !vehicle && <RegisterVehicle vin={vin} onRegistered={(v) => { setVehicle(v); setNotFound(false); form.setFieldValue('km', v.lastKm) }} />}

      {vehicle && (
        <>
          <Descriptions size="small" bordered column={2} style={{ marginBottom: 16 }}
            items={[
              { label: 'Araç', children: modelLabel(vehicle.model.brandName, vehicle.model.name) },
              { label: 'Plaka', children: vehicle.plate ?? '—' },
              { label: 'Garanti başlangıcı', children: formatDate(vehicle.warrantyStart) },
              { label: 'Son km', children: formatKm(vehicle.lastKm) },
            ]} />
          <Form form={form} layout="vertical" onFinish={(v) => open.mutate(v)}
                initialValues={{ warehouseId: own.length === 1 ? own[0].id : undefined }}>
            <Form.Item name="customerId" label="Müşteri" rules={[{ required: true, message: 'Müşteri seçin' }]}>
              <CustomerSelect onCreated={(c) => form.setFieldValue('customerId', c.id)} />
            </Form.Item>
            <Space.Compact block>
              <Form.Item name="km" label="Geliş km" rules={[{ required: true }]} style={{ width: '40%' }}
                         extra={`Son kayıt ${formatKm(vehicle.lastKm)}; daha az girilemez`}>
                <InputNumber min={vehicle.lastKm} max={2_000_000} style={{ width: '100%' }} />
              </Form.Item>
              <Form.Item name="warehouseId" label="Parçaların çıkacağı depo" rules={[{ required: true }]} style={{ width: '60%' }}>
                <Select options={warehouseOptions(own)} />
              </Form.Item>
            </Space.Compact>
            <Form.Item name="complaint" label="Müşteri şikâyeti" rules={[{ required: true, message: 'Şikâyeti yazın' }]}>
              <Input.TextArea rows={3} maxLength={1000} showCount placeholder="Ör. Frenler ses yapıyor, 10.000 km bakımı" />
            </Form.Item>
          </Form>
        </>
      )}
    </Modal>
  )
}

function RegisterVehicle({ vin, onRegistered }: { vin: string; onRegistered: (v: Vehicle) => void }) {
  const models = useVehicleModels()
  const [form] = Form.useForm()
  const onError = useApiError()
  const save = useMutation({
    mutationFn: (v: { modelId: string; plate?: string; warrantyStart: Dayjs; km: number }) =>
      api.post<Vehicle>('/api/v1/service/vehicles', { ...v, vin, warrantyStart: v.warrantyStart.format('YYYY-MM-DD') }),
    onSuccess: onRegistered,
    onError: (e) => onError(e, form),
  })
  const groups = new Map<string, { label: string; options: { value: string; label: string }[] }>()
  for (const m of models.data ?? []) {
    const g = groups.get(m.brandName) ?? { label: m.brandName, options: [] }
    g.options.push({ value: m.id, label: modelLabel(m.brandName, m.name) })
    groups.set(m.brandName, g)
  }
  return (
    <>
      <Alert type="warning" showIcon style={{ marginBottom: 16 }} title="Bu şasi numarasıyla kayıtlı araç yok. Aracı kaydedin." />
      <Form form={form} layout="vertical" onFinish={(v) => save.mutate(v)} initialValues={{ km: 0 }}>
        <Space.Compact block>
          <Form.Item name="modelId" label="Model" rules={[{ required: true }]} style={{ width: '50%' }}>
            <Select showSearch optionFilterProp="label" options={[...groups.values()]} />
          </Form.Item>
          <Form.Item name="plate" label="Plaka" style={{ width: '50%' }}>
            <Input placeholder="34 ABC 123" maxLength={12} />
          </Form.Item>
        </Space.Compact>
        <Space.Compact block>
          <Form.Item name="warrantyStart" label="Garanti başlangıcı (satış tarihi)" rules={[{ required: true }]} style={{ width: '50%' }}>
            <DatePicker format="DD.MM.YYYY" style={{ width: '100%' }} disabledDate={(d) => d.isAfter(dayjs(), 'day')} />
          </Form.Item>
          <Form.Item name="km" label="Km" rules={[{ required: true }]} style={{ width: '50%' }}>
            <InputNumber min={0} max={2_000_000} style={{ width: '100%' }} />
          </Form.Item>
        </Space.Compact>
        <Button type="primary" htmlType="submit" loading={save.isPending}>Aracı kaydet</Button>
      </Form>
    </>
  )
}

/** Müşteri arama (ad ya da telefon) + yerinde yeni müşteri ekleme. */
function CustomerSelect({ value, onChange, onCreated }: {
  value?: string
  onChange?: (v: string) => void
  onCreated: (c: Customer) => void
}) {
  const [q, setQ] = useState('')
  const [adding, setAdding] = useState(false)
  const [picked, setPicked] = useState<Customer>()
  const customers = useQuery({
    queryKey: ['service', 'customers', q],
    queryFn: () => api.get<PageResponse<Customer>>(`/api/v1/service/customers?size=20&q=${encodeURIComponent(q)}`),
    placeholderData: keepPreviousData,
  })
  const options = [...(customers.data?.content ?? []), ...(picked ? [picked] : [])]
    .filter((c, i, all) => all.findIndex((x) => x.id === c.id) === i)
    .map((c) => ({ value: c.id, label: `${c.fullName} · ${c.phone}` }))
  return (
    <Space.Compact block>
      <Select showSearch filterOption={false} value={value} onChange={onChange} onSearch={setQ} options={options}
              loading={customers.isFetching} placeholder="Ad ya da telefonla arayın" style={{ width: '100%' }} />
      <Button icon={<UserAddOutlined />} onClick={() => setAdding(true)}>Yeni müşteri</Button>
      {adding && <CustomerModal onClose={() => setAdding(false)} onSaved={(c) => { setPicked(c); onCreated(c); setAdding(false) }} />}
    </Space.Compact>
  )
}

function CustomerModal({ onClose, onSaved }: { onClose: () => void; onSaved: (c: Customer) => void }) {
  const [form] = Form.useForm()
  const onError = useApiError()
  const queryClient = useQueryClient()
  const save = useMutation({
    mutationFn: (v: { fullName: string; phone: string; email?: string }) => api.post<Customer>('/api/v1/service/customers', v),
    onSuccess: (c) => { void queryClient.invalidateQueries({ queryKey: ['service', 'customers'] }); onSaved(c) },
    onError: (e) => onError(e, form),
  })
  return (
    <Modal open title="Yeni müşteri" okText="Kaydet" cancelText="Vazgeç" confirmLoading={save.isPending}
           onOk={() => form.submit()} onCancel={onClose}>
      <Form form={form} layout="vertical" onFinish={(v) => save.mutate(v)}>
        <Form.Item name="fullName" label="Ad soyad" rules={[{ required: true }]}><Input maxLength={150} /></Form.Item>
        <Form.Item name="phone" label="Telefon" rules={[{ required: true }]}><Input placeholder="0532 000 00 00" /></Form.Item>
        <Form.Item name="email" label="E-posta"><Input maxLength={200} /></Form.Item>
      </Form>
    </Modal>
  )
}
