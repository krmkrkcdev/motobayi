import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { App as AntApp, ConfigProvider } from 'antd'
import trTR from 'antd/locale/tr_TR'
import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { createBrowserRouter, RouterProvider } from 'react-router-dom'
import { AppLayout } from './app/AppLayout'
import { AuthGate, OidcProvider } from './app/auth'
import { RequirePage } from './app/RequirePage'
import { ComingSoonPage } from './pages/ComingSoonPage'
import { DashboardPage } from './pages/DashboardPage'
import { LaborPage } from './pages/catalog/LaborPage'
import { ModelsPage } from './pages/catalog/ModelsPage'
import { PartsPage } from './pages/catalog/PartsPage'
import { WarrantyRulesPage } from './pages/catalog/WarrantyRulesPage'
import { StockPage } from './pages/inventory/StockPage'
import { TransfersPage } from './pages/inventory/TransfersPage'
import { WorkOrderDetailPage } from './pages/service/WorkOrderDetailPage'
import { WorkOrdersPage } from './pages/service/WorkOrdersPage'
import { WarrantyClaimDetailPage } from './pages/warranty/WarrantyClaimDetailPage'
import { WarrantyClaimsPage } from './pages/warranty/WarrantyClaimsPage'
import { OrganizationsPage } from './pages/admin/OrganizationsPage'
import { RolesPage } from './pages/admin/RolesPage'
import { UsersPage } from './pages/admin/UsersPage'

// Sunucu durumu (API verisi) React Query'de, ekran durumu bileşenlerde tutulur.
const queryClient = new QueryClient({
  defaultOptions: { queries: { staleTime: 30_000, retry: 1 } },
})

// Sayfa kodu → route. Kodlar backend'deki 'page' tablosuyla eşleşir.
const routes: { code: string; path: string; element: React.ReactNode }[] = [
  { code: 'ADMIN_ROLES', path: 'admin/roles', element: <RolesPage /> },
  { code: 'ADMIN_USERS', path: 'admin/users', element: <UsersPage /> },
  { code: 'ADMIN_ORGANIZATIONS', path: 'admin/organizations', element: <OrganizationsPage /> },
  { code: 'CATALOG_PARTS', path: 'catalog/parts', element: <PartsPage /> },
  { code: 'CATALOG_MODELS', path: 'catalog/models', element: <ModelsPage /> },
  { code: 'CATALOG_LABOR', path: 'catalog/labor', element: <LaborPage /> },
  { code: 'CATALOG_WARRANTY_RULES', path: 'catalog/warranty-rules', element: <WarrantyRulesPage /> },
  { code: 'INVENTORY_STOCK', path: 'inventory/stock', element: <StockPage /> },
  { code: 'INVENTORY_TRANSFERS', path: 'inventory/transfers', element: <TransfersPage /> },
  { code: 'SERVICE_WORK_ORDERS', path: 'service/work-orders', element: <WorkOrdersPage /> },
  { code: 'SERVICE_WORK_ORDERS', path: 'service/work-orders/:id', element: <WorkOrderDetailPage /> },
  { code: 'WARRANTY_CLAIMS', path: 'warranty/claims', element: <WarrantyClaimsPage /> },
  { code: 'WARRANTY_CLAIMS', path: 'warranty/claims/:id', element: <WarrantyClaimDetailPage /> },
  ...[
    ['ACCOUNTING_ACCOUNTS', 'accounting/accounts', 'Cari Hesaplar'],
    ['ACCOUNTING_INVOICES', 'accounting/invoices', 'Faturalar'],
    ['ACCOUNTING_PAYMENTS', 'accounting/payments', 'Tahsilat ve Ödemeler'],
    ['REPORTS', 'reports', 'Raporlar'],
  ].map(([code, path, title]) => ({ code, path, element: <ComingSoonPage title={title} /> })),
]

const router = createBrowserRouter([
  {
    path: '/',
    element: <AppLayout />,
    children: [
      { index: true, element: <DashboardPage /> },
      ...routes.map((r) => ({ path: r.path, element: <RequirePage code={r.code}>{r.element}</RequirePage> })),
    ],
  },
])

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <ConfigProvider locale={trTR}>
      <AntApp>
        <OidcProvider>
          <AuthGate>
            <QueryClientProvider client={queryClient}>
              <RouterProvider router={router} />
            </QueryClientProvider>
          </AuthGate>
        </OidcProvider>
      </AntApp>
    </ConfigProvider>
  </StrictMode>,
)
