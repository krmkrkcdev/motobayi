import { DeleteOutlined, PlusOutlined, SaveOutlined } from '@ant-design/icons'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import {
  App, Button, Card, Col, Empty, Form, Input, Modal, Popconfirm, Row, Segmented, Select, Space, Table, Tag, Typography,
} from 'antd'
import { useMemo, useState } from 'react'
import { can, LEVEL_LABELS, type Level, ORG_TYPE_COLORS, ORG_TYPE_LABELS, type OrganizationType, useMe } from '../../app/me'
import { ApiError, api } from '../../shared/api/http'
import { useApiError } from '../../shared/ui/useApiError'
import type { PageDef, Role } from './types'

const LEVELS: Level[] = ['VIEW', 'EDIT', 'APPROVE']
const NONE = 'NONE'

/**
 * Roller ve sayfa yetkileri: soldan rol seçilir, sağda her sayfa için yetki seviyesi atanır.
 * Kayıt sırasında rolün sürümü (version) gönderilir; arada başkası kaydettiyse backend 409 döner.
 */
export function RolesPage() {
  const me = useMe()
  const editable = can(me.data, 'ADMIN_ROLES', 'EDIT')

  const [type, setType] = useState<OrganizationType>('DEALER')
  const [selectedId, setSelectedId] = useState<string>()
  const [creating, setCreating] = useState(false)

  const pages = useQuery({ queryKey: ['admin', 'pages'], queryFn: () => api.get<PageDef[]>('/api/v1/admin/pages') })
  const roles = useQuery({ queryKey: ['admin', 'roles'], queryFn: () => api.get<Role[]>('/api/v1/admin/roles') })

  const visibleRoles = useMemo(() => roles.data?.filter((r) => r.organizationType === type) ?? [], [roles.data, type])
  const selected = roles.data?.find((r) => r.id === selectedId)

  return (
    <Row gutter={16}>
      <Col xs={24} lg={9}>
        <Card
          title="Roller"
          extra={editable && <Button icon={<PlusOutlined />} onClick={() => setCreating(true)}>Yeni rol</Button>}
        >
          <Segmented
            block
            value={type}
            onChange={(v) => { setType(v as OrganizationType); setSelectedId(undefined) }}
            options={(['DEALER', 'DISTRIBUTOR', 'PLATFORM'] as OrganizationType[]).map((t) => ({ value: t, label: ORG_TYPE_LABELS[t] }))}
            style={{ marginBottom: 12 }}
          />
          <Table<Role>
            rowKey="id"
            size="small"
            loading={roles.isPending}
            dataSource={visibleRoles}
            pagination={false}
            rowClassName={(r) => (r.id === selectedId ? 'ant-table-row-selected' : '')}
            onRow={(r) => ({ onClick: () => setSelectedId(r.id), style: { cursor: 'pointer' } })}
            columns={[
              {
                title: 'Rol',
                dataIndex: 'name',
                render: (name, r) => (
                  <>
                    <div>{name}</div>
                    <Typography.Text type="secondary" style={{ fontSize: 12 }}>{r.code}</Typography.Text>
                  </>
                ),
              },
              { title: '', dataIndex: 'system', render: (s) => s && <Tag>Sistem</Tag> },
            ]}
          />
        </Card>
      </Col>
      <Col xs={24} lg={15}>
        {selected ? (
          // key: rol ya da sürümü değişince düzenleyici sıfırdan kurulur, taslak temiz başlar.
          <RoleEditor
            key={`${selected.id}:${selected.version}`}
            role={selected}
            pages={pages.data ?? []}
            editable={editable}
            onDeleted={() => setSelectedId(undefined)}
          />
        ) : (
          <Card title="Yetkiler"><Empty description="Soldan bir rol seçin" /></Card>
        )}
      </Col>
      <CreateRoleModal
        open={creating}
        defaultType={type}
        onClose={(created) => {
          setCreating(false)
          if (created) {
            setType(created.organizationType)
            setSelectedId(created.id)
          }
        }}
      />
    </Row>
  )
}

function RoleEditor({ role, pages, editable, onDeleted }: {
  role: Role
  pages: PageDef[]
  editable: boolean
  onDeleted: () => void
}) {
  const queryClient = useQueryClient()
  const onError = useApiError()
  const { message } = App.useApp()
  const [name, setName] = useState(role.name)
  const [permissions, setPermissions] = useState<Record<string, Level>>({ ...role.permissions })

  const save = useMutation({
    mutationFn: () => api.put<Role>(`/api/v1/admin/roles/${role.id}`, { name, version: role.version, permissions }),
    onSuccess: () => {
      message.success('Yetkiler kaydedildi')
      void queryClient.invalidateQueries({ queryKey: ['admin', 'roles'] })
      void queryClient.invalidateQueries({ queryKey: ['me'] })
    },
    onError: (e) => {
      onError(e)
      // Çakışmada (409) güncel sürümü yeniden yükle ki kullanıcı başkasının değişikliğini görsün.
      if (e instanceof ApiError && e.problem.status === 409) {
        void queryClient.invalidateQueries({ queryKey: ['admin', 'roles'] })
      }
    },
  })

  const remove = useMutation({
    mutationFn: () => api.delete(`/api/v1/admin/roles/${role.id}`),
    onSuccess: () => {
      message.success('Rol silindi')
      onDeleted()
      void queryClient.invalidateQueries({ queryKey: ['admin', 'roles'] })
    },
    onError: (e) => onError(e),
  })

  const dirty = name !== role.name || JSON.stringify(sorted(permissions)) !== JSON.stringify(sorted(role.permissions))

  return (
    <Card
      title={<>Yetkiler: {role.name} <Tag color={ORG_TYPE_COLORS[role.organizationType]}>{ORG_TYPE_LABELS[role.organizationType]}</Tag></>}
      extra={editable && (
        <Space>
          {!role.system && (
            <Popconfirm title="Rol silinsin mi?" onConfirm={() => remove.mutate()}>
              <Button danger icon={<DeleteOutlined />}>Sil</Button>
            </Popconfirm>
          )}
          <Button type="primary" icon={<SaveOutlined />} disabled={!dirty} loading={save.isPending} onClick={() => save.mutate()}>
            Kaydet
          </Button>
        </Space>
      )}
    >
      <Form layout="inline" style={{ marginBottom: 16 }}>
        <Form.Item label="Rol adı">
          <Input value={name} disabled={!editable} onChange={(e) => setName(e.target.value)} />
        </Form.Item>
      </Form>
      <Table<PageDef>
        rowKey="code"
        size="small"
        pagination={false}
        dataSource={pages}
        columns={[
          { title: 'Sayfa', dataIndex: 'title' },
          { title: 'Modül', dataIndex: 'module', render: (m) => <Tag>{m}</Tag> },
          {
            title: 'Yetki',
            width: 180,
            render: (_, page) => {
              const blocked = page.platformOnly && role.organizationType !== 'PLATFORM'
              const allowed = LEVELS.slice(0, LEVELS.indexOf(page.maxLevel) + 1)
              return (
                <Select
                  style={{ width: 160 }}
                  disabled={!editable || blocked}
                  value={permissions[page.code] ?? NONE}
                  onChange={(v: string) => {
                    const next = { ...permissions }
                    if (v === NONE) delete next[page.code]
                    else next[page.code] = v as Level
                    setPermissions(next)
                  }}
                  options={[{ value: NONE, label: 'Yok' }, ...allowed.map((l) => ({ value: l, label: LEVEL_LABELS[l] }))]}
                />
              )
            },
          },
        ]}
      />
    </Card>
  )
}

function CreateRoleModal({ open, defaultType, onClose }: {
  open: boolean
  defaultType: OrganizationType
  onClose: (created?: Role) => void
}) {
  const [form] = Form.useForm()
  const queryClient = useQueryClient()
  const onError = useApiError()
  const create = useMutation({
    mutationFn: (values: { code: string; name: string; organizationType: OrganizationType }) =>
      api.post<Role>('/api/v1/admin/roles', values),
    onSuccess: async (role) => {
      await queryClient.invalidateQueries({ queryKey: ['admin', 'roles'] })
      form.resetFields()
      onClose(role)
    },
    onError: (e) => onError(e, form),
  })

  return (
    <Modal
      title="Yeni rol"
      open={open}
      onCancel={() => onClose()}
      onOk={() => form.submit()}
      confirmLoading={create.isPending}
      destroyOnHidden
    >
      <Form form={form} layout="vertical" initialValues={{ organizationType: defaultType }} onFinish={(v) => create.mutate(v)}>
        <Form.Item name="name" label="Rol adı" rules={[{ required: true }]}>
          <Input placeholder="Örn. Kıdemli Teknisyen" />
        </Form.Item>
        <Form.Item
          name="code"
          label="Kod"
          rules={[{ required: true }, { pattern: /^[A-Z][A-Z0-9_]{2,49}$/, message: 'Büyük harf, rakam ve _ (3-50)' }]}
          normalize={(v: string) => v?.toUpperCase()}
        >
          <Input placeholder="SENIOR_TECHNICIAN" />
        </Form.Item>
        <Form.Item name="organizationType" label="Organizasyon türü" rules={[{ required: true }]}>
          <Select options={(['DEALER', 'DISTRIBUTOR', 'PLATFORM'] as OrganizationType[]).map((t) => ({ value: t, label: ORG_TYPE_LABELS[t] }))} />
        </Form.Item>
      </Form>
    </Modal>
  )
}

function sorted(o: Record<string, string>) {
  return Object.keys(o).sort().map((k) => [k, o[k]])
}
