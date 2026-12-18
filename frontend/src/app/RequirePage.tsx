import { Result } from 'antd'
import type { ReactNode } from 'react'
import { can, useMe } from './me'

/** Adres çubuğuna yazılarak açılmaya çalışılan, yetkisiz sayfalar için. */
export function RequirePage({ code, children }: { code: string; children: ReactNode }) {
  const me = useMe()
  if (!can(me.data, code)) {
    return <Result status="403" title="Yetkiniz yok" subTitle="Bu sayfayı görüntüleme yetkiniz bulunmuyor." />
  }
  return <>{children}</>
}
