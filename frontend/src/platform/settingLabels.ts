/**
 * Backend setting keys (SettingKey) → short ids for i18n (`settings.items.<id>`). i18next uses "." for nesting,
 * so the dotted keys can't be translation keys themselves. A key missing here is shown as-is (new backend setting).
 */
export const SETTING_IDS = {
    'security.session.idle-timeout-minutes': 'idleTimeout',
    'security.lockout.max-attempts': 'lockoutAttempts',
    'security.lockout.duration-minutes': 'lockoutDuration',
    'security.password.min-length': 'passwordMinLength',
    'sales.discount.max-without-override-percent': 'discountLimit',
    'pos.offline.max-pending-sales': 'offlineSales',
    'pos.offline.max-hours': 'offlineHours',
    'platform.calendar.review-days-before': 'calendarReviewDays',
    'inventory.near-expiry-months': 'nearExpiryMonths',
    'tax.vat.rate-percent': 'vatRate',
  } as const
  
  export type SettingId = (typeof SETTING_IDS)[keyof typeof SETTING_IDS]
  
  export function settingId(key: string | undefined): SettingId | undefined {
    return key && key in SETTING_IDS ? SETTING_IDS[key as keyof typeof SETTING_IDS] : undefined
  }