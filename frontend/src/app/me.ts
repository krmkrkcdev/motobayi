import { useQuery } from '@tanstack/react-query'
import { api } from '../shared/api/http'

export type Level = 'VIEW' | 'EDIT' | 'APPROVE'
export type OrganizationType = 'PLATFORM' | 'DISTRIBUTOR' | 'DEALER'

export interface PageDef {
  code: string
  title: string
  path: string
  module: string
  maxLevel: Level
  platformOnly: boolean
}

export interface Me {
  user: { id: string; username: string; fullName: string }
  organization: { id: string; type: OrganizationType; name: string }
  permissions: Record<string, Level>
  menu: PageDef[]
}

const ORDER: Level[] = ['VIEW', 'EDIT', 'APPROVE']

export function useMe() {
  return useQuery({ queryKey: ['me'], queryFn: () => api.get<Me>('/api/v1/me'), staleTime: 60_000 })
}

/** Bu kullanıcı bu sayfada en az bu seviyeye sahip mi? (Görünürlük için; asıl kontrol backend'de.) */
export function can(me: Me | undefined, page: string, level: Level = 'VIEW'): boolean {
  const granted = me?.permissions[page]
  return granted !== undefined && ORDER.indexOf(granted) >= ORDER.indexOf(level)
}

export const LEVEL_LABELS: Record<Level, string> = { VIEW: 'Görüntüle', EDIT: 'Düzenle', APPROVE: 'Onayla' }
export const ORG_TYPE_LABELS: Record<OrganizationType, string> = {
  PLATFORM: 'Platform',
  DISTRIBUTOR: 'Distribütör',
  DEALER: 'Bayi',
}
export const ORG_TYPE_COLORS: Record<OrganizationType, string> = {
  PLATFORM: 'purple',
  DISTRIBUTOR: 'blue',
  DEALER: 'green',
}
