import { Permission, type PermissionCode } from '../auth/permissions'

/** The sidebar. An item without a permission is visible to everyone logged in. Add new areas here. */
export interface NavItem {
  path: string
  labelKey: 'nav.home' | 'nav.organization' | 'nav.users'
  permission?: PermissionCode
}

export const NAV_ITEMS: NavItem[] = [
  { path: '/', labelKey: 'nav.home' },
  { path: '/companies', labelKey: 'nav.organization', permission: Permission.ORGANIZATION_READ },
  { path: '/users', labelKey: 'nav.users', permission: Permission.USER_READ },
]