import { Permission, type PermissionCode } from '../auth/permissions'

/** The sidebar. An item without a permission is visible to everyone logged in. Add new areas here. */
export interface NavItem {
  path: string
  labelKey: 'nav.home' | 'nav.organization' | 'nav.users' | 'nav.settings' | 'nav.audit' | 'nav.calendar' | 'nav.numbering' 
  | 'nav.catalog' | 'nav.products' | 'nav.stock' | 'nav.stockDocuments' | 'nav.suppliers' | 'nav.purchaseOrders' | 'nav.goodsReceipts'
  | 'nav.pos' | 'nav.salesInvoices' | 'nav.supplierReturns'| 'nav.transfers' | 'nav.discrepancies' | 'nav.requisitions'
  permission?: PermissionCode
  global?: boolean  // permission must be held at GLOBAL scope
}

export const NAV_ITEMS: NavItem[] = [
  { path: '/', labelKey: 'nav.home' },
  { path: '/companies', labelKey: 'nav.organization', permission: Permission.ORGANIZATION_READ },
  { path: '/users', labelKey: 'nav.users', permission: Permission.USER_READ },
  { path: '/settings', labelKey: 'nav.settings', permission: Permission.SETTINGS_MANAGE, global: true },
  { path: '/audit', labelKey: 'nav.audit', permission: Permission.AUDIT_READ, global: true },
  { path: '/calendar', labelKey: 'nav.calendar', permission: Permission.SETTINGS_MANAGE, global: true },
  { path: '/numbering', labelKey: 'nav.numbering', permission: Permission.NUMBERING_MANAGE },
  { path: '/catalog', labelKey: 'nav.catalog', permission: Permission.CATALOG_READ },
  { path: '/products', labelKey: 'nav.products', permission: Permission.CATALOG_READ },
  { path: '/stock', labelKey: 'nav.stock', permission: Permission.INVENTORY_READ },
  { path: '/stock/documents', labelKey: 'nav.stockDocuments', permission: Permission.INVENTORY_READ },
  { path: '/suppliers', labelKey: 'nav.suppliers', permission: Permission.PROCUREMENT_READ },
  { path: '/purchase-orders', labelKey: 'nav.purchaseOrders', permission: Permission.PROCUREMENT_READ },
  { path: '/goods-receipts', labelKey: 'nav.goodsReceipts', permission: Permission.PROCUREMENT_READ },
  { path: '/sales/pos', labelKey: 'nav.pos', permission: Permission.SALES_SELL },
  { path: '/sales/invoices', labelKey: 'nav.salesInvoices', permission: Permission.SALES_READ },
  { path: '/supplier-returns', labelKey: 'nav.supplierReturns', permission: Permission.PROCUREMENT_READ },
  { path: '/transfers', labelKey: 'nav.transfers', permission: Permission.INVENTORY_READ },
  { path: '/discrepancies', labelKey: 'nav.discrepancies', permission: Permission.INVENTORY_ADJUST },
  { path: '/requisitions', labelKey: 'nav.requisitions', permission: Permission.INVENTORY_READ },
]