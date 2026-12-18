import { useQuery } from '@tanstack/react-query'
import { Alert, Card, Descriptions, Spin } from 'antd'
import { http } from '../shared/api/http'

interface Health {
  status: 'UP' | 'DOWN'
}

/** 0. aşama: frontend → proxy → backend → PostgreSQL zincirinin çalıştığını gösterir. */
export function DashboardPage() {
  const health = useQuery({
    queryKey: ['health'],
    queryFn: () => http<Health>('/actuator/health'),
    refetchInterval: 10_000,
  })

  return (
    <Card title="Sistem Durumu">
      {health.isPending && <Spin />}
      {health.isError && <Alert type="error" showIcon title="Backend'e ulaşılamıyor" />}
      {health.data && (
        <Descriptions bordered column={1}>
          <Descriptions.Item label="Backend">{health.data.status}</Descriptions.Item>
        </Descriptions>
      )}
    </Card>
  )
}
