import { useQuery } from '@tanstack/react-query'
import { Button, Card, Col, Descriptions, Row, Space, Statistic, Table, Tag, Typography } from 'antd'
import { ArrowLeftOutlined, EditOutlined } from '@ant-design/icons'
import { useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { can, useMe } from '../../app/me'
import { api } from '../../shared/api/http'
import { formatDate, formatMoney } from '../catalog/shared'
import { AccountModal } from './AccountsPage'
import { ACCOUNT_KIND } from './labels'
import { Balance } from './shared'
import type { Account, StatementLine } from './types'

/** Cari kartı ve ekstresi: defterdeki her hareket, yürüyen bakiyesiyle. */
export function AccountDetailPage() {
  const { id } = useParams()
  const me = useMe()
  const navigate = useNavigate()
  const [editing, setEditing] = useState(false)
  const account = useQuery({ queryKey: ['accounting', 'accounts', id], queryFn: () => api.get<Account>(`/api/v1/accounting/accounts/${id}`) })
  const a = account.data
  const own = a?.ownerId === me.data?.organization.id
  const canEdit = own && can(me.data, 'ACCOUNTING_ACCOUNTS', 'EDIT') && !a?.linked

  return (
    <Space direction="vertical" size={16} style={{ width: '100%' }}>
      <Card loading={account.isLoading}
            title={<Space><Button type="text" icon={<ArrowLeftOutlined />} onClick={() => navigate('/accounting/accounts')} />
              {a?.name}{a && <Tag color={ACCOUNT_KIND[a.kind].color}>{ACCOUNT_KIND[a.kind].label}</Tag>}</Space>}
            extra={canEdit && <Button icon={<EditOutlined />} onClick={() => setEditing(true)}>Düzenle</Button>}>
        {a && (
          <Row gutter={24}>
            <Col xs={24} lg={12}>
              <Descriptions column={1} size="small">
                <Descriptions.Item label="Kod"><Typography.Text code>{a.code}</Typography.Text></Descriptions.Item>
                <Descriptions.Item label="Vergi no">{a.taxNumber}</Descriptions.Item>
                <Descriptions.Item label="İletişim">{[a.phone, a.email].filter(Boolean).join(' · ')}</Descriptions.Item>
                <Descriptions.Item label="Defter">{a.ownerName}</Descriptions.Item>
                {a.linked && <Descriptions.Item label="Kaynak">
                  <Typography.Text type="secondary">Bilgiler kaynağından (organizasyon ya da müşteri kaydı) eşitlenir.</Typography.Text>
                </Descriptions.Item>}
              </Descriptions>
            </Col>
            <Col xs={8} lg={4}><Statistic title="Borç" value={formatMoney(a.debit)} /></Col>
            <Col xs={8} lg={4}><Statistic title="Alacak" value={formatMoney(a.credit)} /></Col>
            <Col xs={8} lg={4}>
              <Statistic title="Bakiye" valueRender={() => <Balance value={a.balance} />} />
              <Typography.Text type="secondary" style={{ fontSize: 12 }}>
                {a.balance > 0.005 ? 'Karşı taraf borçlu' : a.balance < -0.005 ? 'Biz borçluyuz' : 'Kapalı'}
              </Typography.Text>
            </Col>
          </Row>
        )}
      </Card>
      <Card title="Ekstre" extra={a && <Link to={`/accounting/invoices?accountId=${a.id}`}>Carinin faturaları</Link>}>
        <Table<StatementLine>
          rowKey="id"
          size="small"
          dataSource={a?.statement}
          pagination={false}
          locale={{ emptyText: 'Henüz hareket yok' }}
          columns={[
            { title: 'Tarih', dataIndex: 'date', width: 110, render: formatDate },
            {
              title: 'Belge', dataIndex: 'refNumber', width: 170,
              render: (n: string, l) => <Link to={l.kind === 'INVOICE' ? `/accounting/invoices/${l.refId}` : `/accounting/payments?open=${l.refId}`}>
                <Typography.Text code>{n}</Typography.Text></Link>,
            },
            { title: 'Açıklama', dataIndex: 'description' },
            { title: 'Borç', dataIndex: 'debit', width: 140, align: 'right', render: (v: number) => (v ? formatMoney(v) : '') },
            { title: 'Alacak', dataIndex: 'credit', width: 140, align: 'right', render: (v: number) => (v ? formatMoney(v) : '') },
            { title: 'Bakiye', dataIndex: 'balance', width: 180, align: 'right', render: (b: number) => <Balance value={b} /> },
          ]}
        />
      </Card>
      {editing && a && <AccountModal account={a} onClose={() => setEditing(false)} onSaved={() => void account.refetch()} />}
    </Space>
  )
}
