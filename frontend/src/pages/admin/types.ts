import type { Level, OrganizationType, PageDef } from '../../app/me'

export interface Role {
  id: string
  code: string
  name: string
  organizationType: OrganizationType
  system: boolean
  version: number
  permissions: Record<string, Level>
}

export interface RoleRef {
  id: string
  code: string
  name: string
}

export interface Organization {
  id: string
  type: OrganizationType
  code: string
  name: string
  taxNumber?: string
  city?: string
  active: boolean
  distributorIds: string[]
}

export interface User {
  id: string
  username: string
  fullName: string
  email: string
  organizationId: string
  organizationName: string
  active: boolean
  roles: RoleRef[]
}

export type { PageDef }
