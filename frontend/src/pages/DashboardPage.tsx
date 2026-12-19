import { useQuery } from '@tanstack/react-query'
import { Badge, Card, Col, Descriptions, Row, Tag, Typography } from 'antd'
import { useState } from 'react'
import { Link } from 'react-router-dom'
import { can, LEVEL_LABELS, ORG_TYPE_LABELS, useMe } from '../app/me'
import { MODULES } from '../app/modules'
import { api, http } from '../shared/api/http'
import { formatMoney } from './catalog/shared'
import { Kpi } from './reports/chart'
import { formatDays } from './reports/format'
import type { StockReport, TurnoverReport, WarrantyReport, WorkOrdersReport } from './reports/types'

function greeting(hour: number) {
  if (hour < 6) return 'İyi geceler'
  if (hour < 12) return 'Günaydın'
  if (hour < 18) return 'İyi günler'
  return 'İyi akşamlar'
}

/** Rapor yetkisi olana günün özeti: dört sayı, her biri ilgili rapora bağlanır. */
function Highlights() {
  const workOrders = useQuery({ queryKey: ['reports', 'work-orders'], queryFn: () => api.get<WorkOrdersReport>('/api/v1/reports/work-orders') })
  const warranty = useQuery({ queryKey: ['reports', 'warranty', 1], queryFn: () => api.get<WarrantyReport>('/api/v1/reports/warranty?months=1') })
  const stock = useQuery({ queryKey: ['reports', 'stock'], queryFn: () => api.get<StockReport>('/api/v1/reports/stock') })
  const turnover = useQuery({ queryKey: ['reports', 'turnover', 1], queryFn: () => api.get<TurnoverReport>('/api/v1/reports/turnover?months=1') })
  const pending = warranty.data && warranty.data.pending.submitted + warranty.data.pending.infoRequested
  const oldest = workOrders.data?.oldest[0]?.ageDays ?? 0

  return (
    <Row gutter={[16, 16]}>
      <Col xs={24} sm={12} xl={6}>
        <Link to="/reports?tab=work-orders">
          <Kpi title="Açık iş emri" value={workOrders.data?.open ?? '–'}
            hint={workOrders.data && (workOrders.data.open ? `En eskisi ${formatDays(oldest)}` : 'Hepsi kapandı')} />
        </Link>
      </Col>
      <Col xs={24} sm={12} xl={6}>
        <Link to="/reports?tab=warranty">
          <Kpi title="Karar bekleyen garanti" value={pending ?? '–'} tone={pending ? undefined : 'good'}
            hint={warranty.data && `${warranty.data.pending.infoRequested} başvuruda ek bilgi istendi`} accent="#7c3aed" />
        </Link>
      </Col>
      <Col xs={24} sm={12} xl={6}>
        <Link to="/reports?tab=stock">
          <Kpi title="Kritik stok" value={stock.data?.criticalCount ?? '–'} tone={stock.data?.criticalCount ? 'bad' : 'good'}
            hint="Minimum seviyenin altındaki parça" accent="#dc2626" />
        </Link>
      </Col>
      <Col xs={24} sm={12} xl={6}>
        <Link to="/reports?tab=turnover">
          <Kpi title="Bu ayın cirosu" value={turnover.data ? formatMoney(turnover.data.net) : '–'}
            hint={turnover.data && `${turnover.data.invoices} fatura · KDV hariç`} accent="#15803d" />
        </Link>
      </Col>
    </Row>
  )
}

export function DashboardPage() {
  const me = useMe()
  const health = useQuery({
    queryKey: ['health'],
    queryFn: () => http<{ status: string }>('/actuator/health'),
    refetchInterval: 30_000,
  })
  // Saat sayfa açıldığında bir kez okunur: selamlama ve tarih her yeniden çizimde değişmesin.
  const [now] = useState(() => new Date())
  if (!me.data) return null
  const d = me.data
  const pages = d.menu.filter((p) => p.module !== 'dashboard')
  const modules = new Map<string, typeof pages>()
  pages.forEach((p) => modules.set(p.module, [...(modules.get(p.module) ?? []), p]))

  return (
    <>
      <div className="page-header">
        <div>
          <h1>{greeting(now.getHours())}, {d.user.fullName.split(' ')[0]}</h1>
          <p>{now.toLocaleDateString('tr-TR', { weekday: 'long', day: 'numeric', month: 'long', year: 'numeric' })} · {d.organization.name}</p>
        </div>
        <Badge status={health.data?.status === 'UP' ? 'success' : health.isLoading ? 'processing' : 'error'}
          text={<Typography.Text type="secondary">{health.data?.status === 'UP' ? 'Sistem çalışıyor' : health.isLoading ? 'Kontrol ediliyor' : 'Sisteme ulaşılamıyor'}</Typography.Text>} />
      </div>

      <Row gutter={[16, 16]}>
        {can(d, 'REPORTS') && <Col span={24}><Highlights /></Col>}

        <Col xs={24} xl={16}>
          <Card size="small" title="Modüller">
            <Row gutter={[12, 12]}>
              {[...modules.entries()].map(([module, items]) => {
                const m = MODULES[module]
                return (
                  <Col key={module} xs={24} md={12} xxl={8}>
                    <div className="tile">
                      <span className="tile-icon" aria-hidden="true">{m?.icon}</span>
                      <span style={{ minWidth: 0 }}>
                        <div className="tile-title">{m?.label ?? module}</div>
                        <div className="tile-desc">{m?.description}</div>
                        <div className="tile-links">
                          {items.map((p) => <Link key={p.code} to={p.path}>{p.title}</Link>)}
                        </div>
                      </span>
                    </div>
                  </Col>
                )
              })}
            </Row>
          </Card>
        </Col>

        <Col xs={24} xl={8}>
          <Card size="small" title="Oturum">
            <Descriptions column={1} size="small" colon={false} labelStyle={{ width: 120 }}>
              <Descriptions.Item label="Kullanıcı">{d.user.fullName}</Descriptions.Item>
              <Descriptions.Item label="Organizasyon">{d.organization.name}</Descriptions.Item>
              <Descriptions.Item label="Tür">{ORG_TYPE_LABELS[d.organization.type]}</Descriptions.Item>
              <Descriptions.Item label="Erişim">{pages.length} sayfa</Descriptions.Item>
            </Descriptions>
            <Typography.Text type="secondary" style={{ fontSize: 12 }}>Yetkiler</Typography.Text>
            <div style={{ marginTop: 6, display: 'flex', flexWrap: 'wrap', gap: 6 }}>
              {pages.map((p) => (
                <Tag key={p.code} style={{ marginInlineEnd: 0 }} color={d.permissions[p.code] === 'VIEW' ? 'default' : 'blue'}>
                  {p.title} · {LEVEL_LABELS[d.permissions[p.code]]}
                </Tag>
              ))}
            </div>
          </Card>
        </Col>
      </Row>
    </>
  )
}
