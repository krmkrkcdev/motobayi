import { Tabs, Typography } from 'antd'
import { useSearchParams } from 'react-router-dom'
import { ServiceTab } from './ServiceTab'
import { StockTab } from './StockTab'
import { TurnoverTab } from './TurnoverTab'
import { WarrantyTab } from './WarrantyTab'
import { WorkOrdersTab } from './WorkOrdersTab'

const TABS = ['work-orders', 'warranty', 'stock', 'turnover', 'service'] as const
type Tab = (typeof TABS)[number]

/**
 * Raporlar. Açık iş emirleri ve stok anlıktır; garanti, ciro ve servis verimliliği okuma modelinden (materialized view)
 * gelir ve birkaç dakika gecikmeli olabilir. Hangi bayinin verisinin görüneceğini oturum belirler.
 */
export function ReportsPage() {
  const [params, setParams] = useSearchParams()
  const tab: Tab = TABS.includes(params.get('tab') as Tab) ? (params.get('tab') as Tab) : 'work-orders'

  return (
    <div className="report-page">
      <Typography.Title level={3} style={{ marginTop: 0 }}>Raporlar</Typography.Title>
      <Tabs
        activeKey={tab}
        onChange={(key) => setParams({ tab: key }, { replace: true })}
        destroyOnHidden
        items={[
          { key: 'work-orders', label: 'Açık iş emirleri', children: <WorkOrdersTab /> },
          { key: 'warranty', label: 'Garanti', children: <WarrantyTab /> },
          { key: 'stock', label: 'Stok değeri', children: <StockTab /> },
          { key: 'turnover', label: 'Ciro', children: <TurnoverTab /> },
          { key: 'service', label: 'Servis verimliliği', children: <ServiceTab /> },
        ]}
      />
    </div>
  )
}
