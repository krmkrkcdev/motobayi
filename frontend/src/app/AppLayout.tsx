import {
  AppstoreOutlined, BarChartOutlined, DashboardOutlined, DatabaseOutlined,
  FileProtectOutlined, SettingOutlined, ToolOutlined, WalletOutlined,
} from '@ant-design/icons'
import { Layout, Menu, Typography } from 'antd'
import { Outlet, useLocation, useNavigate } from 'react-router-dom'

/**
 * Uygulama iskeleti. Menü şimdilik sabit; 1. aşamada (identity) kullanıcının rolüne atanmış
 * sayfalardan (backend'den) dinamik olarak üretilecek.
 */
const menuItems = [
  { key: '/', icon: <DashboardOutlined />, label: 'Gösterge Paneli' },
  { key: '/service', icon: <ToolOutlined />, label: 'İş Emirleri' },
  { key: '/warranty', icon: <FileProtectOutlined />, label: 'Garanti' },
  { key: '/inventory', icon: <DatabaseOutlined />, label: 'Stok' },
  { key: '/catalog', icon: <AppstoreOutlined />, label: 'Katalog' },
  { key: '/accounting', icon: <WalletOutlined />, label: 'Muhasebe' },
  { key: '/reports', icon: <BarChartOutlined />, label: 'Raporlar' },
  { key: '/admin', icon: <SettingOutlined />, label: 'Yönetim' },
]

export function AppLayout() {
  const navigate = useNavigate()
  const { pathname } = useLocation()

  return (
    <Layout style={{ minHeight: '100vh' }}>
      <Layout.Sider breakpoint="lg" collapsible>
        <Typography.Title level={4} style={{ color: '#fff', margin: 16 }}>MotoBayi</Typography.Title>
        <Menu theme="dark" mode="inline" selectedKeys={[pathname]} items={menuItems}
              onClick={({ key }) => navigate(key)} />
      </Layout.Sider>
      <Layout>
        <Layout.Content style={{ margin: 24 }}>
          <Outlet />
        </Layout.Content>
      </Layout>
    </Layout>
  )
}
