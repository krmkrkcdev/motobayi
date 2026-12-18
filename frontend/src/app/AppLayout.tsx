import {
  AppstoreOutlined, BarChartOutlined, DashboardOutlined, DatabaseOutlined, FileProtectOutlined,
  LogoutOutlined, SettingOutlined, ToolOutlined, UserOutlined, WalletOutlined,
} from '@ant-design/icons'
import { Avatar, Dropdown, Layout, Menu, type MenuProps, Space, Spin, Tag, Typography } from 'antd'
import type { ReactNode } from 'react'
import { useAuth } from 'react-oidc-context'
import { Outlet, useLocation, useNavigate } from 'react-router-dom'
import { ORG_TYPE_COLORS, ORG_TYPE_LABELS, type PageDef, useMe } from './me'

const MODULES: Record<string, { label: string; icon: ReactNode }> = {
  dashboard: { label: 'Gösterge Paneli', icon: <DashboardOutlined /> },
  service: { label: 'Servis', icon: <ToolOutlined /> },
  warranty: { label: 'Garanti', icon: <FileProtectOutlined /> },
  inventory: { label: 'Stok', icon: <DatabaseOutlined /> },
  catalog: { label: 'Katalog', icon: <AppstoreOutlined /> },
  accounting: { label: 'Muhasebe', icon: <WalletOutlined /> },
  reports: { label: 'Raporlar', icon: <BarChartOutlined /> },
  admin: { label: 'Yönetim', icon: <SettingOutlined /> },
}

/**
 * Menü backend'den gelir: kullanıcının rollerinde VIEW yetkisi olan sayfalar.
 * Tek sayfalı modüller düz öğe, çok sayfalılar alt menü olarak gösterilir.
 */
function buildMenu(pages: PageDef[]): MenuProps['items'] {
  const byModule = new Map<string, PageDef[]>()
  pages.forEach((p) => byModule.set(p.module, [...(byModule.get(p.module) ?? []), p]))
  return [...byModule.entries()].map(([module, items]) => {
    const meta = MODULES[module] ?? { label: module, icon: null }
    if (items.length === 1) return { key: items[0].path, icon: meta.icon, label: items[0].title }
    return {
      key: module,
      icon: meta.icon,
      label: meta.label,
      children: items.map((p) => ({ key: p.path, label: p.title })),
    }
  })
}

export function AppLayout() {
  const navigate = useNavigate()
  const { pathname } = useLocation()
  const auth = useAuth()
  const me = useMe()

  if (!me.data) return <Spin fullscreen />

  const openModule = me.data.menu.find((p) => p.path === pathname)?.module

  return (
    <Layout style={{ minHeight: '100vh' }}>
      <Layout.Sider breakpoint="lg" collapsible width={230}>
        <Typography.Title level={4} style={{ color: '#fff', margin: 16 }}>MotoBayi</Typography.Title>
        <Menu
          theme="dark"
          mode="inline"
          selectedKeys={[pathname]}
          defaultOpenKeys={openModule ? [openModule] : []}
          items={buildMenu(me.data.menu)}
          onClick={({ key }) => navigate(key)}
        />
      </Layout.Sider>
      <Layout>
        <Layout.Header style={{ background: '#fff', display: 'flex', justifyContent: 'flex-end', paddingInline: 24 }}>
          <Dropdown
            menu={{
              items: [{ key: 'logout', icon: <LogoutOutlined />, label: 'Çıkış yap' }],
              onClick: () => void auth.signoutRedirect(),
            }}
          >
            <Space style={{ cursor: 'pointer' }}>
              <Avatar icon={<UserOutlined />} />
              <span>{me.data.user.fullName}</span>
              <Tag color={ORG_TYPE_COLORS[me.data.organization.type]}>
                {ORG_TYPE_LABELS[me.data.organization.type]}: {me.data.organization.name}
              </Tag>
            </Space>
          </Dropdown>
        </Layout.Header>
        <Layout.Content style={{ margin: 24 }}>
          <Outlet />
        </Layout.Content>
      </Layout>
    </Layout>
  )
}
