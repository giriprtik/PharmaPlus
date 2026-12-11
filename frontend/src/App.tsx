import { lazy } from 'react'
import { LoginPage } from './auth/LoginPage'
import { HomePage } from './pages/HomePage'
import { NotFoundPage } from './pages/NotFoundPage'
import { ChangePasswordPage } from './auth/ChangePasswordPage'
import { useTranslation } from 'react-i18next'
import { useMe } from './auth/useAuth'
import { Button, Flex, Result, Spin } from 'antd'
import { Outlet, Route, Routes } from 'react-router'
import { AppLayout } from './app/AppLayout'
import { RequirePermission } from './auth/RequirePermission'
import { Permission } from './auth/permissions'
import { StockPage } from './inventory/StockPage'
import { StockDocumentsPage } from './inventory/StockDocumentsPage'
import { StockDocumentPage } from './inventory/StockDocumentPage'
import { StockDocumentEditPage } from './inventory/StockDocumentEditPage'
import { SuppliersPage } from './procurement/SuppliersPage'
import { PurchaseOrdersPage } from './procurement/PurchaseOrdersPage'
import { PurchaseOrderEditPage } from './procurement/PurchaseOrderEditPage'
import { PurchaseOrderPage } from './procurement/PurchaseOrderPage'
import { GoodsReceiptsPage } from './procurement/GoodsReceiptsPage'
import { GoodsReceiptEditPage } from './procurement/GoodsReceiptEditPage'
import { GoodsReceiptPage } from './procurement/GoodsReceiptPage'
import { PosPage } from './sales/PosPage'
import { InvoicePage } from './sales/InvoicePage'
import { SalesInvoicesPage } from './sales/SalesInvoicesPage'
import { CreditNotePage } from './sales/CreditNotePage'
import { ReturnPage } from './sales/ReturnPage'
import { SupplierReturnEditPage } from './procurement/SupplierReturnEditPage'
import { SupplierReturnPage } from './procurement/SupplierReturnPage'
import { SupplierReturnsPage } from './procurement/SupplierReturnsPage'
import { DiscrepanciesPage } from './inventory/DiscrepanciesPage'
import { TransferEditPage } from './inventory/TransferEditPage'
import { TransferPage } from './inventory/TransferPage'
import { TransfersPage } from './inventory/TransfersPage'
import { RequisitionEditPage } from './inventory/RequisitionEditPage'
import { RequisitionPage } from './inventory/RequisitionPage'
import { RequisitionsPage } from './inventory/RequisitionsPage'

// Screens load on first visit (F-FE3). Named exports → map to `default` for React.lazy.
const CompaniesPage = lazy(() => import('./organization/CompaniesPage').then((m) => ({ default: m.CompaniesPage })))
const CompanyDetailPage = lazy(() => import('./organization/CompanyDetailPage').then((m) => ({ default: m.CompanyDetailPage })))
const BranchDetailPage = lazy(() => import('./organization/BranchDetailPage').then((m) => ({ default: m.BranchDetailPage })))
const UsersPage = lazy(() => import('./users/UsersPage').then((m) => ({ default: m.UsersPage })))
const UserDetailPage = lazy(() => import('./users/UserDetailPage').then((m) => ({ default: m.UserDetailPage })))
const SettingsPage = lazy(() => import('./platform/SettingsPage').then((m) => ({ default: m.SettingsPage })))
const AuditPage = lazy(() => import('./platform/AuditPage').then((m) => ({ default: m.AuditPage })))
const CalendarPage = lazy(() => import('./platform/CalendarPage').then((m) => ({ default: m.CalendarPage })))
const NumberingPage = lazy(() => import('./platform/NumberingPage').then((m) => ({ default: m.NumberingPage })))
const CatalogSetupPage = lazy(() => import('./catalog/CatalogSetupPage').then((m) => ({ default: m.CatalogSetupPage })))
const ProductsPage = lazy(() => import('./catalog/ProductsPage').then((m) => ({ default: m.ProductsPage })))
const ProductEditPage = lazy(() => import('./catalog/ProductEditPage').then((m) => ({ default: m.ProductEditPage })))


/**
 * Who sees what:
 *  loading → spinner · server unreachable → retry · logged out → login (any URL; you stay on it after login)
 *  must change password → that page only · otherwise → the app with its routes.
 */
export default function App() {
  const { t } = useTranslation()
  const me = useMe()

  if (me.isPending) {
    return (
      <Flex align="center" justify="center" style={{ minHeight: '100vh' }}>
        <Spin size="large" />
      </Flex>
    )
  }

  if (me.isError) {
    return (
      <Result
        status="error"
        title={t('errors.network')}
        extra={<Button onClick={() => void me.refetch()}>{t('errors.retry')}</Button>}
      />
    )
  }

  if (!me.data) {
    return <LoginPage />
  }

  if (me.data.mustChangePassword) {
    return <ChangePasswordPage forced />
  }

  return (
    <Routes>
    <Route element={<AppLayout user={me.data} />}>
      <Route index element={<HomePage />} />

      <Route
        path="companies"
        element={
          <RequirePermission permission={Permission.ORGANIZATION_READ}>
            <Outlet />
          </RequirePermission>
        }
      >
        <Route index element={<CompaniesPage />} />
        <Route path=":companyId" element={<CompanyDetailPage />} />
        <Route path=":companyId/branches/:branchId" element={<BranchDetailPage />} />
      </Route>

      <Route
        path="users"
        element={
          <RequirePermission permission={Permission.USER_READ}>
            <Outlet />
          </RequirePermission>
        }
      >
        <Route index element={<UsersPage />} />
        <Route path=":userId" element={<UserDetailPage />} />
      </Route>

      <Route
        path="settings"
        element={
          <RequirePermission permission={Permission.SETTINGS_MANAGE}>
            <SettingsPage />
          </RequirePermission>
        }
      />

      <Route
          path="audit"
          element={
            <RequirePermission permission={Permission.AUDIT_READ}>
              <AuditPage />
            </RequirePermission>
          }
      />

      <Route
          path="calendar"
          element={
            <RequirePermission permission={Permission.SETTINGS_MANAGE}>
              <CalendarPage />
            </RequirePermission>
          }
      />

      <Route
          path="catalog"
          element={
            <RequirePermission permission={Permission.CATALOG_READ}>
              <CatalogSetupPage />
            </RequirePermission>
          }
      />
      <Route path="requisitions" element={<RequirePermission permission={Permission.INVENTORY_READ}><RequisitionsPage /></RequirePermission>} />
      <Route path="requisitions/:locationId/new" element={<RequirePermission permission={Permission.INVENTORY_REQUISITION}><RequisitionEditPage /></RequirePermission>} />
      <Route path="requisitions/:locationId/:id" element={<RequirePermission permission={Permission.INVENTORY_READ}><RequisitionPage /></RequirePermission>} />
      <Route path="transfers" element={<RequirePermission permission={Permission.INVENTORY_READ}><TransfersPage /></RequirePermission>} />
      <Route path="transfers/:locationId/new" element={<RequirePermission permission={Permission.INVENTORY_TRANSFER}><TransferEditPage /></RequirePermission>} />
      <Route path="transfers/:locationId/:id/edit" element={<RequirePermission permission={Permission.INVENTORY_TRANSFER}><TransferEditPage /></RequirePermission>} />
      <Route path="transfers/:locationId/:id" element={<RequirePermission permission={Permission.INVENTORY_READ}><TransferPage /></RequirePermission>} />
      <Route path="discrepancies" element={<RequirePermission permission={Permission.INVENTORY_ADJUST}><DiscrepanciesPage /></RequirePermission>} />
      <Route path="supplier-returns" element={<RequirePermission permission={Permission.PROCUREMENT_READ}><SupplierReturnsPage /></RequirePermission>} />
      <Route path="supplier-returns/:locationId/new" element={<RequirePermission permission={Permission.PROCUREMENT_RETURN}><SupplierReturnEditPage /></RequirePermission>} />
      <Route path="supplier-returns/:locationId/:returnId/edit" element={<RequirePermission permission={Permission.PROCUREMENT_RETURN}><SupplierReturnEditPage /></RequirePermission>} />
      <Route path="supplier-returns/:locationId/:returnId" element={<RequirePermission permission={Permission.PROCUREMENT_READ}><SupplierReturnPage /></RequirePermission>} />
      <Route path="sales/invoices/:locationId/:invoiceId/return" element={<RequirePermission permission={Permission.SALES_RETURN}><ReturnPage /></RequirePermission>} />
      <Route path="sales/returns/:locationId/:returnId" element={<RequirePermission permission={Permission.SALES_READ}><CreditNotePage /></RequirePermission>} />
      <Route path="sales/invoices" element={<RequirePermission permission={Permission.SALES_READ}><SalesInvoicesPage /></RequirePermission>} />
      <Route path="sales/invoices/:locationId/:invoiceId" element={<RequirePermission permission={Permission.SALES_READ}><InvoicePage /></RequirePermission>} />
      <Route path="sales/pos" element={<RequirePermission permission={Permission.SALES_SELL}><PosPage /></RequirePermission>} />
      <Route path="goods-receipts" element={<RequirePermission permission={Permission.PROCUREMENT_READ}><GoodsReceiptsPage /></RequirePermission>} />
      <Route path="goods-receipts/:locationId/new" element={<RequirePermission permission={Permission.PROCUREMENT_RECEIVE}><GoodsReceiptEditPage /></RequirePermission>} />
      <Route path="goods-receipts/:locationId/:receiptId/edit" element={<RequirePermission permission={Permission.PROCUREMENT_RECEIVE}><GoodsReceiptEditPage /></RequirePermission>} />
      <Route path="goods-receipts/:locationId/:receiptId" element={<RequirePermission permission={Permission.PROCUREMENT_READ}><GoodsReceiptPage /></RequirePermission>} />
      <Route path="purchase-orders" element={<RequirePermission permission={Permission.PROCUREMENT_READ}><PurchaseOrdersPage /></RequirePermission>} />
      <Route path="purchase-orders/:locationId/new" element={<RequirePermission permission={Permission.PROCUREMENT_ORDER_MANAGE}><PurchaseOrderEditPage /></RequirePermission>} />
      <Route path="purchase-orders/:locationId/:orderId/edit" element={<RequirePermission permission={Permission.PROCUREMENT_ORDER_MANAGE}><PurchaseOrderEditPage /></RequirePermission>} />
      <Route path="purchase-orders/:locationId/:orderId" element={<RequirePermission permission={Permission.PROCUREMENT_READ}><PurchaseOrderPage /></RequirePermission>} />
      <Route path="suppliers" element={<RequirePermission permission={Permission.PROCUREMENT_READ}><SuppliersPage /></RequirePermission>} />
      <Route path="stock/documents" element={<RequirePermission permission={Permission.INVENTORY_READ}><StockDocumentsPage /></RequirePermission>} />
      <Route path="stock/:locationId/documents/new" element={<RequirePermission permission={Permission.INVENTORY_ADJUST}><StockDocumentEditPage /></RequirePermission>} />
      <Route path="stock/:locationId/documents/:documentId/edit" element={<RequirePermission permission={Permission.INVENTORY_ADJUST}><StockDocumentEditPage /></RequirePermission>} />
      <Route path="stock/:locationId/documents/:documentId" element={<RequirePermission permission={Permission.INVENTORY_READ}><StockDocumentPage /></RequirePermission>} />
      <Route path="stock" element={<RequirePermission permission={Permission.INVENTORY_READ}><StockPage /></RequirePermission>} />
      <Route path="products" element={<RequirePermission permission={Permission.CATALOG_READ}><ProductsPage /></RequirePermission>} />
      <Route path="products/new" element={<RequirePermission permission={Permission.CATALOG_MANAGE}><ProductEditPage /></RequirePermission>} />
      <Route path="products/:id" element={<RequirePermission permission={Permission.CATALOG_READ}><ProductEditPage /></RequirePermission>} />
      <Route
          path="numbering"
          element={
            <RequirePermission permission={Permission.NUMBERING_MANAGE}>
              <NumberingPage />
            </RequirePermission>
          }
      />

      <Route path="account/password" element={<ChangePasswordPage />} />
      <Route path="*" element={<NotFoundPage />} />
    </Route>
  </Routes>
  )
}