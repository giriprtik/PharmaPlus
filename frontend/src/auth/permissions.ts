import type { CurrentUser } from './useAuth'

/** Permission codes, exactly as the backend seeds them (V004). */
export const Permission = {
  ORGANIZATION_READ: 'organization.read',
  COMPANY_MANAGE: 'organization.company.manage',
  BRANCH_MANAGE: 'organization.branch.manage',
  LOCATION_MANAGE: 'organization.location.manage',
  USER_READ: 'identity.user.read',
  USER_MANAGE: 'identity.user.manage',
  HEALTH_DETAILS: 'system.health.details',
  SALES_OVERRIDE: 'sales.override',
  SETTINGS_MANAGE: 'platform.settings.manage',
  AUDIT_READ: 'platform.audit.read',
  NUMBERING_MANAGE: 'platform.numbering.manage',
  CATALOG_READ: 'catalog.read',
  CATALOG_MANAGE: 'catalog.manage',
  INVENTORY_READ: 'inventory.read',
  INVENTORY_ADJUST: 'inventory.adjust',
  PROCUREMENT_READ: 'procurement.read',
  PROCUREMENT_SUPPLIER_MANAGE: 'procurement.supplier.manage',
  PROCUREMENT_ORDER_MANAGE: 'procurement.order.manage',
  PROCUREMENT_RECEIVE: 'procurement.receive',
  SALES_SELL: 'sales.sell',
  SALES_READ: 'sales.read',
  SALES_RETURN: 'sales.return',
  PROCUREMENT_RETURN: 'procurement.return',
  INVENTORY_TRANSFER: 'inventory.transfer',
  INVENTORY_REQUISITION: 'inventory.requisition',
} as const

export type PermissionCode = (typeof Permission)[keyof typeof Permission]

/**
 * Does the user hold this permission at any scope? For SHOWING menus and buttons only:
 * the backend decides what is actually allowed (and checks the scope). Never rely on this for security.
 */
export function can(user: CurrentUser | null | undefined, permission: PermissionCode): boolean {
  return (user?.permissions?.[permission]?.length ?? 0) > 0
}

/** Held at GLOBAL scope? (e.g. creating companies is GLOBAL-only on the backend.) UI only. */
export function hasGlobal(user: CurrentUser | null | undefined, permission: PermissionCode): boolean {
    return user?.permissions?.[permission]?.some((scope) => scope.level === 'GLOBAL') ?? false
}