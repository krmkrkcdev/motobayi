import { LogoutOutlined } from '@ant-design/icons'
import { Avatar, Breadcrumb, Dropdown, Layout, Menu, type MenuProps, Space, Spin, Tag, Typography } from 'antd'
import { useState } from 'react'
import { useAuth } from 'react-oidc-context'
import { Link, Outlet, useLocation, useNavigate } from 'react-router-dom'
import { Logo } from './Logo'
import { MODULES } from './modules'
import { ORG_TYPE_COLORS, ORG_TYPE_LABELS, type PageDef, useMe } from './me'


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

/** Adres bir sayfanın kendisi ya da altındaki detay sayfası olabilir (/accounting/invoices/…): en uzun eşleşme. */
function currentPage(pages: PageDef[], pathname: string): PageDef | undefined {
  return pages
    .filter((p) => pathname === p.path || pathname.startsWith(`${p.path}/`))
    .sort((a, b) => b.path.length - a.path.length)[0]
}

const initials = (name: string) => name.split(/\s+/).filter(Boolean).slice(0, 2).map((s) => s[0]).join('').toLocaleUpperCase('tr-TR')

export function AppLayout() {
  const navigate = useNavigate()
  const { pathname } = useLocation()
  const auth = useAuth()
  const me = useMe()
  const [collapsed, setCollapsed] = useState(false)

  if (!me.data) return <Spin fullscreen />

  const page = currentPage(me.data.menu, pathname)
  const module = page ? MODULES[page.module] : undefined
  const isDetail = page && pathname !== page.path

  return (
    <Layout style={{ minHeight: '100vh' }}>
      <Layout.Sider breakpoint="lg" collapsible collapsed={collapsed} onCollapse={setCollapsed} width={240}
        style={{ position: 'sticky', top: 0, height: '100vh', overflow: 'auto' }}>
        <Link to="/" className="brand" aria-label="MotoBayi ana sayfa">
          <Logo />
          {!collapsed && (
            <div>
              <div className="brand-name">MotoBayi</div>
              <div className="brand-sub">Bayi yönetimi</div>
            </div>
          )}
        </Link>
        <Menu
          theme="dark"
          mode="inline"
          style={{ paddingTop: 12, borderInlineEnd: 0 }}
          selectedKeys={[page?.path ?? (pathname === '/' ? '/' : pathname)]}
          defaultOpenKeys={page ? [page.module] : []}
          items={buildMenu(me.data.menu)}
          onClick={({ key }) => navigate(key)}
        />
      </Layout.Sider>
      <Layout>
        <Layout.Header style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', borderBottom: '1px solid #e2e8f0',
          position: 'sticky', top: 0, zIndex: 10 }}>
          <Breadcrumb
            items={[
              { title: <Link to="/">MotoBayi</Link> },
              ...(module && page && module.label !== page.title ? [{ title: module.label }] : []),
              ...(page ? [{ title: isDetail ? <Link to={page.path}>{page.title}</Link> : page.title }] : []),
              ...(isDetail ? [{ title: 'Detay' }] : []),
            ]}
          />
          <Space size={16}>
            <Tag color={ORG_TYPE_COLORS[me.data.organization.type]} style={{ marginInlineEnd: 0 }}>
              {ORG_TYPE_LABELS[me.data.organization.type]}: {me.data.organization.name}
            </Tag>
            <Dropdown
              trigger={['click']}
              menu={{
                items: [
                  { key: 'who', label: <Typography.Text type="secondary">{me.data.user.username}</Typography.Text>, disabled: true },
                  { type: 'divider' },
                  { key: 'logout', icon: <LogoutOutlined />, label: 'Çıkış yap', danger: true },
                ],
                onClick: ({ key }) => key === 'logout' && void auth.signoutRedirect(),
              }}
            >
              <button type="button" aria-label="Kullanıcı menüsü"
                style={{ all: 'unset', cursor: 'pointer', display: 'flex', alignItems: 'center', gap: 10 }}>
                <Avatar style={{ background: '#0369a1', fontWeight: 600 }}>{initials(me.data.user.fullName)}</Avatar>
                <span style={{ fontWeight: 600, color: '#0f172a' }}>{me.data.user.fullName}</span>
              </button>
            </Dropdown>
          </Space>
        </Layout.Header>
        <Layout.Content style={{ padding: 28, maxWidth: 1600, width: '100%', margin: '0 auto' }}>
          <Outlet />
        </Layout.Content>
      </Layout>
    </Layout>
  )
}
