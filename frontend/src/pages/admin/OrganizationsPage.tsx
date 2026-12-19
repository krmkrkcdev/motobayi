import { EditOutlined, PlusOutlined } from '@ant-design/icons'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { App, Button, Card, Form, Input, Modal, Segmented, Select, Table, Tag } from 'antd'
import { useMemo, useState } from 'react'
import { can, ORG_TYPE_COLORS, ORG_TYPE_LABELS, type OrganizationType, useMe } from '../../app/me'
import { api } from '../../shared/api/http'
import { useApiError } from '../../shared/ui/useApiError'
import type { Organization } from './types'

type Filter = 'ALL' | OrganizationType

export function OrganizationsPage() {
  const me = useMe()
  const isPlatform = me.data?.organization.type === 'PLATFORM'
  const editable = isPlatform && can(me.data, 'ADMIN_ORGANIZATIONS', 'EDIT')
  const [filter, setFilter] = useState<Filter>('ALL')
  const [creating, setCreating] = useState(false)
  const [editing, setEditing] = useState<Organization>()

  const organizations = useQuery({
    queryKey: ['admin', 'organizations'],
    queryFn: () => api.get<Organization[]>('/api/v1/admin/organizations'),
  })
  const byId = useMemo(() => new Map(organizations.data?.map((o) => [o.id, o])), [organizations.data])
  const distributors = organizations.data?.filter((o) => o.type === 'DISTRIBUTOR') ?? []
  const rows = organizations.data?.filter((o) => filter === 'ALL' || o.type === filter)

  return (
    <Card className="page-card"
      title="Organizasyonlar"
      extra={editable && <Button type="primary" icon={<PlusOutlined />} onClick={() => setCreating(true)}>Yeni organizasyon</Button>}
    >
      <Segmented
        value={filter}
        onChange={(v) => setFilter(v as Filter)}
        options={[{ value: 'ALL', label: 'Tümü' }, { value: 'DISTRIBUTOR', label: 'Distribütörler' }, { value: 'DEALER', label: 'Bayiler' }]}
        style={{ marginBottom: 16 }}
      />
      <Table<Organization>
        rowKey="id"
        scroll={{ x: 'max-content' }}
        loading={organizations.isPending}
        dataSource={rows}
        pagination={{ pageSize: 20, hideOnSinglePage: true }}
        columns={[
          { title: 'Kod', dataIndex: 'code' },
          { title: 'Ad', dataIndex: 'name' },
          { title: 'Tür', dataIndex: 'type', render: (t: OrganizationType) => <Tag color={ORG_TYPE_COLORS[t]}>{ORG_TYPE_LABELS[t]}</Tag> },
          { title: 'Şehir', dataIndex: 'city' },
          { title: 'Vergi No', dataIndex: 'taxNumber' },
          {
            title: 'Distribütörler',
            dataIndex: 'distributorIds',
            render: (ids: string[], o) =>
              o.type === 'DEALER' && ids.map((id) => <Tag key={id} color="blue">{byId.get(id)?.name ?? '—'}</Tag>),
          },
          {
            title: '', fixed: 'right',
            render: (_, o) =>
              editable && o.type === 'DEALER' && (
                <Button size="small" icon={<EditOutlined />} onClick={() => setEditing(o)}>Distribütörler</Button>
              ),
          },
        ]}
      />
      {creating && <CreateOrganizationModal distributors={distributors} onClose={() => setCreating(false)} />}
      {editing && <EditDistributorsModal dealer={editing} distributors={distributors} onClose={() => setEditing(undefined)} />}
    </Card>
  )
}

function CreateOrganizationModal({ distributors, onClose }: { distributors: Organization[]; onClose: () => void }) {
  const [form] = Form.useForm()
  const queryClient = useQueryClient()
  const onError = useApiError()
  const { message } = App.useApp()
  const type: OrganizationType | undefined = Form.useWatch('type', form)

  const create = useMutation({
    mutationFn: (values: unknown) => api.post<Organization>('/api/v1/admin/organizations', values),
    onSuccess: (o) => {
      message.success(`${o.name} oluşturuldu`)
      void queryClient.invalidateQueries({ queryKey: ['admin', 'organizations'] })
      onClose()
    },
    onError: (e) => onError(e, form),
  })

  return (
    <Modal title="Yeni organizasyon" open onCancel={onClose} onOk={() => form.submit()} confirmLoading={create.isPending}>
      <Form form={form} layout="vertical" initialValues={{ type: 'DEALER', distributorIds: [] }} onFinish={(v) => create.mutate(v)}>
        <Form.Item name="type" label="Tür" rules={[{ required: true }]}>
          <Segmented options={[{ value: 'DEALER', label: 'Bayi' }, { value: 'DISTRIBUTOR', label: 'Distribütör' }]} />
        </Form.Item>
        <Form.Item name="name" label="Ad" rules={[{ required: true }]}>
          <Input />
        </Form.Item>
        <Form.Item
          name="code"
          label="Kod"
          normalize={(v: string) => v?.toUpperCase()}
          rules={[{ required: true }, { pattern: /^[A-Z0-9-]{2,30}$/, message: 'Büyük harf, rakam ve tire (2-30)' }]}
        >
          <Input placeholder="USKUDAR-MOTO" />
        </Form.Item>
        <Form.Item name="taxNumber" label="Vergi No" rules={[{ pattern: /^\d{10,11}$/, message: '10-11 hane' }]}>
          <Input />
        </Form.Item>
        <Form.Item name="city" label="Şehir">
          <Input />
        </Form.Item>
        {type === 'DEALER' && (
          <Form.Item name="distributorIds" label="Çalıştığı distribütörler">
            <Select mode="multiple" options={distributors.map((d) => ({ value: d.id, label: d.name }))} />
          </Form.Item>
        )}
      </Form>
    </Modal>
  )
}

function EditDistributorsModal({ dealer, distributors, onClose }: {
  dealer: Organization
  distributors: Organization[]
  onClose: () => void
}) {
  const [form] = Form.useForm()
  const queryClient = useQueryClient()
  const onError = useApiError()
  const save = useMutation({
    mutationFn: (values: { distributorIds: string[] }) =>
      api.put<Organization>(`/api/v1/admin/organizations/${dealer.id}/distributors`, values),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['admin', 'organizations'] })
      onClose()
    },
    onError: (e) => onError(e, form),
  })

  return (
    <Modal title={`Distribütörler: ${dealer.name}`} open onCancel={onClose} onOk={() => form.submit()} confirmLoading={save.isPending}>
      <Form form={form} layout="vertical" initialValues={{ distributorIds: dealer.distributorIds }} onFinish={(v) => save.mutate(v)}>
        <Form.Item name="distributorIds" label="Distribütörler">
          <Select mode="multiple" options={distributors.map((d) => ({ value: d.id, label: d.name }))} />
        </Form.Item>
      </Form>
    </Modal>
  )
}
