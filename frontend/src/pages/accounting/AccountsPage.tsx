import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { App, Button, Card, Form, Input, Modal, Radio, Select, Space, Switch, Table, Tag, Typography } from 'antd'
import { PlusOutlined } from '@ant-design/icons'
import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { can, useMe } from '../../app/me'
import { api, type PageResponse } from '../../shared/api/http'
import { useApiError } from '../../shared/ui/useApiError'
import { usePinnedRight } from '../../shared/ui/usePinnedRight'
import { formatMoney } from '../catalog/shared'
import { ACCOUNT_KIND } from './labels'
import { Balance } from './shared'
import type { Account, AccountKind, AccountSummary, Partner } from './types'

/**
 * Cari hesaplar: her organizasyonun kendi defteri. Müşteri carisi iş emrinden, platformdaki bayi/distribütör carisi ilk
 * faturadan kendiliğinden gelir; her tür elle de açılabilir.
 */
export function AccountsPage() {
  const me = useMe()
  const navigate = useNavigate()
  const pinned = usePinnedRight()
  const platform = me.data?.organization.type === 'PLATFORM'
  const canEdit = can(me.data, 'ACCOUNTING_ACCOUNTS', 'EDIT') && !platform
  const [kind, setKind] = useState<AccountKind>()
  const [q, setQ] = useState('')
  const [withBalance, setWithBalance] = useState(false)
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(20)
  const [creating, setCreating] = useState(false)

  const params = new URLSearchParams({ page: String(page), size: String(size), withBalance: String(withBalance) })
  if (kind) params.set('kind', kind)
  if (q) params.set('q', q)
  const list = useQuery({
    queryKey: ['accounting', 'accounts', params.toString()],
    queryFn: () => api.get<PageResponse<AccountSummary>>(`/api/v1/accounting/accounts?${params}`),
    placeholderData: keepPreviousData,
  })

  return (
    <Card className="page-card" title="Cari Hesaplar" extra={canEdit && <Button type="primary" icon={<PlusOutlined />} onClick={() => setCreating(true)}>Yeni cari</Button>}>
      <Space wrap style={{ marginBottom: 16 }}>
        <Select<AccountKind> allowClear placeholder="Tüm cari türleri" style={{ width: 200 }} value={kind}
                             onChange={(v) => { setKind(v); setPage(0) }}
                             options={Object.entries(ACCOUNT_KIND).map(([value, k]) => ({ value: value as AccountKind, label: k.label }))} />
        <Input.Search allowClear placeholder="Ad, kod ya da vergi no" style={{ width: 300 }} onSearch={(v) => { setQ(v.trim()); setPage(0) }} />
        <Space><Switch checked={withBalance} onChange={(v) => { setWithBalance(v); setPage(0) }} /> Yalnızca bakiyesi olanlar</Space>
      </Space>
      <Table<AccountSummary>
        rowKey="id"
        size="middle"
        scroll={{ x: 930 }}
        loading={list.isFetching}
        dataSource={list.data?.content}
        onRow={(a) => ({ onClick: () => navigate(`/accounting/accounts/${a.id}`), style: { cursor: 'pointer' } })}
        pagination={{
          current: page + 1, pageSize: size, total: list.data?.totalElements, showTotal: (t) => `Toplam ${t} cari`,
          onChange: (p, s) => { setPage(p - 1); setSize(s) },
        }}
        columns={[
          { title: 'Kod', dataIndex: 'code', width: 115, render: (c: string) => <Typography.Text code style={{ whiteSpace: 'nowrap' }}>{c}</Typography.Text> },
          {
            title: 'Ad', width: 210,
            render: (_: unknown, a: AccountSummary) => (
              <>
                {a.name}
                {a.taxNumber && <><br /><Typography.Text type="secondary" style={{ fontSize: 12 }}>Vergi no {a.taxNumber}</Typography.Text></>}
              </>
            ),
          },
          { title: 'Tür', dataIndex: 'kind', width: 110, render: (k: AccountKind) => <Tag color={ACCOUNT_KIND[k].color}>{ACCOUNT_KIND[k].label}</Tag> },
          ...(platform ? [{ title: 'Defter', dataIndex: 'ownerName', width: 140 }] : []),
          { title: 'Borç', dataIndex: 'debit', width: 115, align: 'right' as const, render: formatMoney },
          { title: 'Alacak', dataIndex: 'credit', width: 115, align: 'right' as const, render: formatMoney },
          {
            title: 'Vadesi geçmiş', dataIndex: 'overdue', width: 120, align: 'right' as const,
            render: (o: number) => (Math.abs(o) >= 0.005 ? <Typography.Text type="danger">{formatMoney(Math.abs(o))}</Typography.Text> : ''),
          },
          { title: 'Bakiye', dataIndex: 'balance', fixed: pinned, width: 145, align: 'right' as const, render: (b: number) => <Balance value={b} /> },
        ]}
      />
      {creating && <AccountModal onClose={() => setCreating(false)} onSaved={(a) => navigate(`/accounting/accounts/${a.id}`)} />}
    </Card>
  )
}

/**
 * Yeni cari ya da elle açılmış carinin düzenlenmesi. Bayi ve distribütörde önce platformdaki kayıt sorulur: seçilirse ad ve
 * vergi no oradan gelir ve faturalar karşı tarafın defterine de işlenir. Listede yoksa adı yazılarak açılır.
 */
export function AccountModal({ account, onClose, onSaved }: { account?: Account; onClose: () => void; onSaved: (a: Account) => void }) {
  const [form] = Form.useForm()
  const queryClient = useQueryClient()
  const showError = useApiError()
  const { message } = App.useApp()
  const kind = Form.useWatch<AccountKind | undefined>('kind', form)
  const organizationId = Form.useWatch<string | undefined>('organizationId', form)
  const partners = useQuery({
    queryKey: ['accounting', 'accounts', 'organizations'],
    queryFn: () => api.get<Partner[]>('/api/v1/accounting/accounts/organizations'),
    enabled: !account,
  })
  const registered = (partners.data ?? []).filter((p) => p.kind === kind).sort((a, b) => a.name.localeCompare(b.name, 'tr'))
  const organizationKind = !account && (kind === 'DEALER' || kind === 'DISTRIBUTOR')
  const kindName = kind === 'DISTRIBUTOR' ? 'distribütör' : 'bayi'
  const save = useMutation({
    mutationFn: ({ organizationId: org, ...v }: Record<string, unknown>) => {
      if (account) return api.put<Account>(`/api/v1/accounting/accounts/${account.id}`, { ...v, version: account.version })
      return org ? api.post<Account>(`/api/v1/accounting/accounts/organizations/${org as string}`, {})
        : api.post<Account>('/api/v1/accounting/accounts', v)
    },
    onSuccess: (a) => {
      void queryClient.invalidateQueries({ queryKey: ['accounting', 'accounts'] })
      message.success(account ? 'Cari güncellendi' : 'Cari açıldı')
      onSaved(a)
      onClose()
    },
    onError: (e) => showError(e, form),
  })
  return (
    <Modal open title={account ? 'Cariyi düzenle' : 'Yeni cari'} okText="Kaydet" cancelText="Vazgeç" onCancel={onClose}
           confirmLoading={save.isPending} onOk={() => form.submit()}>
      <Form form={form} layout="vertical" onFinish={(v) => save.mutate(v)}
            initialValues={account ?? { kind: 'CUSTOMER' }}>
        {!account && (
          <Form.Item name="kind" label="Tür">
            <Radio.Group optionType="button" onChange={() => form.setFieldValue('organizationId', undefined)}
                         options={Object.entries(ACCOUNT_KIND).map(([value, k]) => ({ value, label: k.label }))} />
          </Form.Item>
        )}
        {organizationKind && registered.length > 0 && (
          <Form.Item name="organizationId" label={`Platformda kayıtlı ${kindName}`}
                     extra={`Kayıtlı ${kindName} seçilirse faturalar onun defterine de işlenir. Listede yoksa boş bırakıp adını yaz.`}>
            <Select allowClear placeholder="Listeden seç" options={registered.map((p) => ({
              value: p.organizationId, disabled: !!p.accountCode,
              label: p.accountCode ? `${p.name} · cari açık (${p.accountCode})` : p.name,
            }))} />
          </Form.Item>
        )}
        {organizationKind && organizationId ? null : (<>
        <Form.Item name="name" label="Ad / unvan" rules={[{ required: true, message: 'Ad gerekli' }]}><Input maxLength={200} /></Form.Item>
        <Form.Item name="taxNumber" label="Vergi / TC kimlik no"
                   rules={[{ pattern: /^\d{10,11}$/, message: '10 haneli vergi no ya da 11 haneli TC kimlik no' }]}>
          <Input maxLength={11} />
        </Form.Item>
        <Space.Compact block>
          <Form.Item name="phone" label="Telefon" style={{ flex: 1, marginInlineEnd: 8 }}><Input maxLength={20} /></Form.Item>
          <Form.Item name="email" label="E-posta" style={{ flex: 2 }} rules={[{ type: 'email', message: 'Geçerli bir e-posta girin' }]}>
            <Input maxLength={200} />
          </Form.Item>
        </Space.Compact>
        </>)}
      </Form>
    </Modal>
  )
}
