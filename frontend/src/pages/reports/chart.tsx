import { Card, Empty, Space, Statistic, Typography } from 'antd'
import type { ReactNode } from 'react'
import { COLORS } from './format'

/** Üstte büyük sayı, altında kısa açıklama. */
export function Kpi({ title, value, hint, tone, accent }: {
  title: string; value: ReactNode; hint?: ReactNode; tone?: 'good' | 'bad'; accent?: string
}) {
  return (
    <Card size="small" className="kpi-card" style={accent ? ({ '--kpi-accent': accent } as React.CSSProperties) : undefined}>
      <Statistic title={title} value={typeof value === 'number' ? value : undefined} formatter={() => value}
        styles={{ content: { color: tone ? COLORS[tone] : undefined, fontWeight: 600 } }} />
      {hint && <Typography.Text type="secondary" style={{ fontSize: 12 }}>{hint}</Typography.Text>}
    </Card>
  )
}

export function ChartCard({ title, extra, children, empty }: { title: string; extra?: ReactNode; children: ReactNode; empty?: boolean }) {
  return (
    <Card size="small" title={title} extra={extra} styles={{ body: { height: 300 } }}>
      {empty ? <Space style={{ height: '100%', width: '100%', justifyContent: 'center' }}><Empty description="Bu dönemde veri yok" /></Space> : children}
    </Card>
  )
}

