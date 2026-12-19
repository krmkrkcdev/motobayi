import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { App as AntApp, ConfigProvider } from 'antd'
import trTR from 'antd/locale/tr_TR'
import { StrictMode, Suspense } from 'react'
import { createRoot } from 'react-dom/client'
import { createBrowserRouter, RouterProvider } from 'react-router-dom'
import '@fontsource-variable/plus-jakarta-sans'
import './app/global.css'
import { AppLayout } from './app/AppLayout'
import { theme } from './app/theme'
import { AuthGate, OidcProvider } from './app/auth'
import { RequirePage } from './app/RequirePage'
import { lazyPage } from './app/lazyPage'
import { PageFallback } from './app/PageFallback'
import { DashboardPage } from './pages/DashboardPage'

// Sayfalar ayrı paketlerde: ilk açılışta yalnızca giriş ve gösterge paneli indirilir, diğer sayfa ilk ziyarette yüklenir.
const ReportsPage = lazyPage(() => import('./pages/reports/ReportsPage'), 'ReportsPage')
const LaborPage = lazyPage(() => import('./pages/catalog/LaborPage'), 'LaborPage')
const ModelsPage = lazyPage(() => import('./pages/catalog/ModelsPage'), 'ModelsPage')
const PartsPage = lazyPage(() => import('./pages/catalog/PartsPage'), 'PartsPage')
const WarrantyRulesPage = lazyPage(() => import('./pages/catalog/WarrantyRulesPage'), 'WarrantyRulesPage')
const StockPage = lazyPage(() => import('./pages/inventory/StockPage'), 'StockPage')
const TransfersPage = lazyPage(() => import('./pages/inventory/TransfersPage'), 'TransfersPage')
const WorkOrderDetailPage = lazyPage(() => import('./pages/service/WorkOrderDetailPage'), 'WorkOrderDetailPage')
const WorkOrdersPage = lazyPage(() => import('./pages/service/WorkOrdersPage'), 'WorkOrdersPage')
const WarrantyClaimDetailPage = lazyPage(() => import('./pages/warranty/WarrantyClaimDetailPage'), 'WarrantyClaimDetailPage')
const WarrantyClaimsPage = lazyPage(() => import('./pages/warranty/WarrantyClaimsPage'), 'WarrantyClaimsPage')
const OrganizationsPage = lazyPage(() => import('./pages/admin/OrganizationsPage'), 'OrganizationsPage')
const RolesPage = lazyPage(() => import('./pages/admin/RolesPage'), 'RolesPage')
const UsersPage = lazyPage(() => import('./pages/admin/UsersPage'), 'UsersPage')
const AccountDetailPage = lazyPage(() => import('./pages/accounting/AccountDetailPage'), 'AccountDetailPage')
const AccountsPage = lazyPage(() => import('./pages/accounting/AccountsPage'), 'AccountsPage')
const ExportsPage = lazyPage(() => import('./pages/accounting/ExportsPage'), 'ExportsPage')
const InvoiceDetailPage = lazyPage(() => import('./pages/accounting/InvoiceDetailPage'), 'InvoiceDetailPage')
const InvoicesPage = lazyPage(() => import('./pages/accounting/InvoicesPage'), 'InvoicesPage')
const PaymentsPage = lazyPage(() => import('./pages/accounting/PaymentsPage'), 'PaymentsPage')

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
  { code: 'ACCOUNTING_ACCOUNTS', path: 'accounting/accounts', element: <AccountsPage /> },
  { code: 'ACCOUNTING_ACCOUNTS', path: 'accounting/accounts/:id', element: <AccountDetailPage /> },
  { code: 'ACCOUNTING_INVOICES', path: 'accounting/invoices', element: <InvoicesPage /> },
  { code: 'ACCOUNTING_INVOICES', path: 'accounting/invoices/:id', element: <InvoiceDetailPage /> },
  { code: 'ACCOUNTING_PAYMENTS', path: 'accounting/payments', element: <PaymentsPage /> },
  { code: 'ACCOUNTING_EXPORTS', path: 'accounting/exports', element: <ExportsPage /> },
  { code: 'REPORTS', path: 'reports', element: <ReportsPage /> },
]

const router = createBrowserRouter([
  {
    path: '/',
    element: <AppLayout />,
    children: [
      { index: true, element: <DashboardPage /> },
      ...routes.map((r) => ({ path: r.path, element: <RequirePage code={r.code}><Suspense fallback={<PageFallback />}>{r.element}</Suspense></RequirePage> })),
    ],
  },
])

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <ConfigProvider locale={trTR} theme={theme}>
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
