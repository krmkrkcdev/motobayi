import { useQuery } from '@tanstack/react-query'
import { Card, Col, Descriptions, Row, Tag } from 'antd'
import { LEVEL_LABELS, ORG_TYPE_LABELS, useMe } from '../app/me'
import { http } from '../shared/api/http'

export function DashboardPage() {
  const me = useMe()
  const health = useQuery({
    queryKey: ['health'],
    queryFn: () => http<{ status: string }>('/actuator/health'),
    refetchInterval: 15_000,
  })

  return (
    <Row gutter={[16, 16]}>
      <Col xs={24} lg={12}>
        <Card title={`Hoş geldiniz, ${me.data?.user.fullName ?? ''}`}>
          <Descriptions column={1} size="small">
            <Descriptions.Item label="Organizasyon">{me.data?.organization.name}</Descriptions.Item>
            <Descriptions.Item label="Tür">
              {me.data && ORG_TYPE_LABELS[me.data.organization.type]}
            </Descriptions.Item>
            <Descriptions.Item label="Yetkiler">
              {me.data?.menu.map((p) => (
                <Tag key={p.code} style={{ marginBottom: 4 }}>
                  {p.title}: {LEVEL_LABELS[me.data!.permissions[p.code]]}
                </Tag>
              ))}
            </Descriptions.Item>
          </Descriptions>
        </Card>
      </Col>
      <Col xs={24} lg={12}>
        <Card title="Sistem Durumu">
          <Descriptions column={1} size="small">
            <Descriptions.Item label="Backend">
              <Tag color={health.data?.status === 'UP' ? 'green' : 'red'}>{health.data?.status ?? '...'}</Tag>
            </Descriptions.Item>
          </Descriptions>
        </Card>
      </Col>
    </Row>
  )
}
