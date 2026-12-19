import { Spin } from 'antd'

/** Sayfa paketi inerken gösterilir (genelde birkaç yüz milisaniye). */
export function PageFallback() {
  return <div style={{ display: 'grid', placeItems: 'center', minHeight: 320 }}><Spin size="large" /></div>
}
