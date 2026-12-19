import { EditOutlined, PlusOutlined } from '@ant-design/icons'
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { App, Button, Card, Form, Input, Modal, Select, Space, Switch, Table, Tag } from 'antd'
import { useState } from 'react'
import { can, useMe } from '../../app/me'
import { api, type PageResponse } from '../../shared/api/http'
import { useApiError } from '../../shared/ui/useApiError'
import type { Organization, RoleRef, User } from './types'

/**
 * Kullanıcılar. Liste sunucu tarafında sayfalanır ve aranır (kullanıcı sayısı büyür).
 * Platform tüm organizasyonları filtreleyebilir; diğerleri yalnızca kendi organizasyonunu görür.
 */
export function UsersPage() {
  const me = useMe()
  const queryClient = useQueryClient()
  const onError = useApiError()
  const { message } = App.useApp()
  const isPlatform = me.data?.organization.type === 'PLATFORM'
  const editable = can(me.data, 'ADMIN_USERS', 'EDIT')

  const [page, setPage] = useState(0)
  const [size, setSize] = useState(20)
  const [q, setQ] = useState('')
  const [orgFilter, setOrgFilter] = useState<string>()
  const [creating, setCreating] = useState(false)
  const [editing, setEditing] = useState<User>()

  const organizations = useQuery({
    queryKey: ['admin', 'organizations'],
    queryFn: () => api.get<Organization[]>('/api/v1/admin/organizations'),
    enabled: isPlatform,
  })

  const params = new URLSearchParams({ page: String(page), size: String(size) })
  if (q) params.set('q', q)
  if (orgFilter) params.set('organizationId', orgFilter)
  const users = useQuery({
    queryKey: ['admin', 'users', params.toString()],
    queryFn: () => api.get<PageResponse<User>>(`/api/v1/admin/users?${params}`),
    placeholderData: keepPreviousData, // sayfa değişirken tablo boşalıp titremesin
  })

  const setActive = useMutation({
    mutationFn: ({ id, active }: { id: string; active: boolean }) => api.put(`/api/v1/admin/users/${id}/active`, { active }),
    onSuccess: () => {
      message.success('Kullanıcı durumu güncellendi')
      void queryClient.invalidateQueries({ queryKey: ['admin', 'users'] })
    },
    onError: (e) => onError(e),
  })

  return (
    <Card className="page-card"
      title="Kullanıcılar"
      extra={editable && <Button type="primary" icon={<PlusOutlined />} onClick={() => setCreating(true)}>Yeni kullanıcı</Button>}
    >
      <Space style={{ marginBottom: 16 }} wrap>
        <Input.Search placeholder="Ad veya kullanıcı adı" allowClear onSearch={(v) => { setQ(v); setPage(0) }} style={{ width: 260 }} />
        {isPlatform && (
          <Select
            allowClear
            showSearch
            optionFilterProp="label"
            placeholder="Organizasyon"
            style={{ width: 280 }}
            value={orgFilter}
            onChange={(v) => { setOrgFilter(v); setPage(0) }}
            options={organizations.data?.map((o) => ({ value: o.id, label: o.name }))}
          />
        )}
      </Space>
      <Table<User>
        rowKey="id"
        scroll={{ x: 'max-content' }}
        loading={users.isFetching}
        dataSource={users.data?.content}
        pagination={{
          current: page + 1,
          pageSize: size,
          total: users.data?.totalElements,
          showSizeChanger: true,
          showTotal: (t) => `Toplam ${t} kullanıcı`,
          onChange: (p, s) => { setPage(p - 1); setSize(s) },
        }}
        columns={[
          { title: 'Ad Soyad', dataIndex: 'fullName' },
          { title: 'Kullanıcı adı', dataIndex: 'username' },
          { title: 'Organizasyon', dataIndex: 'organizationName' },
          { title: 'Roller', dataIndex: 'roles', render: (roles: RoleRef[]) => roles.map((r) => <Tag key={r.id}>{r.name}</Tag>) },
          {
            title: 'Aktif',
            dataIndex: 'active',
            render: (active: boolean, u) => (
              <Switch
                checked={active}
                disabled={!editable || u.id === me.data?.user.id}
                loading={setActive.isPending && setActive.variables?.id === u.id}
                onChange={(v) => setActive.mutate({ id: u.id, active: v })}
              />
            ),
          },
          {
            title: '', fixed: 'right',
            render: (_, u) => editable && <Button size="small" icon={<EditOutlined />} onClick={() => setEditing(u)}>Roller</Button>,
          },
        ]}
      />
      {creating && <CreateUserModal organizations={organizations.data} onClose={() => setCreating(false)} />}
      {editing && <EditRolesModal user={editing} onClose={() => setEditing(undefined)} />}
    </Card>
  )
}

function useAssignableRoles(organizationId?: string) {
  return useQuery({
    queryKey: ['admin', 'assignable-roles', organizationId],
    queryFn: () => api.get<RoleRef[]>(`/api/v1/admin/users/assignable-roles?organizationId=${organizationId}`),
    enabled: !!organizationId,
  })
}

function CreateUserModal({ organizations, onClose }: { organizations?: Organization[]; onClose: () => void }) {
  const me = useMe()
  const [form] = Form.useForm()
  const queryClient = useQueryClient()
  const onError = useApiError()
  const { message } = App.useApp()
  const isPlatform = me.data?.organization.type === 'PLATFORM'
  const organizationId: string | undefined = Form.useWatch('organizationId', form)
  const roles = useAssignableRoles(organizationId)

  const create = useMutation({
    mutationFn: (values: unknown) => api.post<User>('/api/v1/admin/users', values),
    onSuccess: (u) => {
      message.success(`${u.fullName} oluşturuldu. İlk girişte şifresini değiştirmesi istenecek.`)
      void queryClient.invalidateQueries({ queryKey: ['admin', 'users'] })
      onClose()
    },
    onError: (e) => onError(e, form),
  })

  return (
    <Modal title="Yeni kullanıcı" open onCancel={onClose} onOk={() => form.submit()} confirmLoading={create.isPending}>
      <Form
        form={form}
        layout="vertical"
        initialValues={{ organizationId: isPlatform ? undefined : me.data?.organization.id }}
        onFinish={(v) => create.mutate(v)}
      >
        <Form.Item name="organizationId" label="Organizasyon" rules={[{ required: true }]}>
          {isPlatform ? (
            <Select
              showSearch
              optionFilterProp="label"
              onChange={() => form.setFieldValue('roleIds', [])}
              options={organizations?.map((o) => ({ value: o.id, label: o.name }))}
            />
          ) : (
            <Select disabled options={[{ value: me.data?.organization.id, label: me.data?.organization.name }]} />
          )}
        </Form.Item>
        <Form.Item name="fullName" label="Ad Soyad" rules={[{ required: true }]}>
          <Input />
        </Form.Item>
        <Form.Item
          name="username"
          label="Kullanıcı adı"
          rules={[{ required: true }, { pattern: /^[a-z0-9._-]{3,50}$/, message: 'Küçük harf, rakam, nokta, tire (3-50)' }]}
        >
          <Input placeholder="kadikoy.ahmet" />
        </Form.Item>
        <Form.Item name="email" label="E-posta" rules={[{ required: true, type: 'email' }]}>
          <Input />
        </Form.Item>
        <Form.Item name="roleIds" label="Roller" rules={[{ required: true, message: 'En az bir rol seçin' }]}>
          <Select mode="multiple" loading={roles.isFetching} disabled={!organizationId}
                  options={roles.data?.map((r) => ({ value: r.id, label: r.name }))} />
        </Form.Item>
        <Form.Item name="temporaryPassword" label="Geçici şifre" rules={[{ required: true, min: 8 }]}
                   extra="Kullanıcı ilk girişte yeni şifre belirleyecek.">
          <Input.Password />
        </Form.Item>
      </Form>
    </Modal>
  )
}

function EditRolesModal({ user, onClose }: { user: User; onClose: () => void }) {
  const [form] = Form.useForm()
  const queryClient = useQueryClient()
  const onError = useApiError()
  const { message } = App.useApp()
  const roles = useAssignableRoles(user.organizationId)

  const save = useMutation({
    mutationFn: (values: { roleIds: string[] }) => api.put<User>(`/api/v1/admin/users/${user.id}/roles`, values),
    onSuccess: () => {
      message.success('Roller güncellendi; kullanıcının yetkileri hemen değişti')
      void queryClient.invalidateQueries({ queryKey: ['admin', 'users'] })
      void queryClient.invalidateQueries({ queryKey: ['me'] })
      onClose()
    },
    onError: (e) => onError(e, form),
  })

  return (
    <Modal title={`Roller: ${user.fullName}`} open onCancel={onClose} onOk={() => form.submit()} confirmLoading={save.isPending}>
      <Form form={form} layout="vertical" initialValues={{ roleIds: user.roles.map((r) => r.id) }} onFinish={(v) => save.mutate(v)}>
        <Form.Item name="roleIds" label="Roller">
          <Select mode="multiple" loading={roles.isFetching} options={roles.data?.map((r) => ({ value: r.id, label: r.name }))} />
        </Form.Item>
      </Form>
    </Modal>
  )
}
