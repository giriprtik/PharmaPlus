import { ApiError } from './errors'

/** Translation keys for error codes. Screens may add their own on top. */
export type ErrorMessageKey =
  | 'errors.invalidCredentials'
  | 'errors.network'
  | 'errors.accessDenied'
  | 'errors.sessionExpired'
  | 'errors.unexpected'
  | 'errors.notFound'
  | 'errors.validation'
  | 'errors.duplicateCode'
  | 'errors.duplicatePan'
  | 'errors.transferRulesViolated' | 'errors.transferNotFound' | 'errors.discrepancyNotFound' | 'errors.requisitionNotFound'
  | 'errors.parentInactive'
  | 'errors.hasActiveChildren'
  | 'errors.saleNotAllowed'
  | 'errors.concurrentModification'
  | 'errors.duplicateUsername'
  | 'errors.grantRequired'
  | 'errors.roleNotFound'
  | 'errors.scopeNotFound'
  | 'errors.roleExceedsYourPermissions'
  | 'errors.duplicateGrant'
  | 'errors.selfChange'
  | 'errors.lastAdmin'
  | 'errors.passwordPolicy'
  | 'errors.unknownSetting'
  | 'errors.invalidSettingValue'
  | 'errors.bsDateOutOfRange'
  | 'errors.invalidBsDate'
  | 'errors.seriesNotConfigured'
  | 'errors.seriesExhausted'
  | 'errors.invalidPattern'
  | 'errors.seriesInUse'
  | 'errors.duplicateSeries'
  | 'errors.duplicateName'
  | 'errors.invalidCode'
  | 'errors.catalogEntryNotFound'
  | 'errors.referenceNotFound'
  | 'errors.categoryTreeInvalid'
  | 'errors.customFieldDefinitionInvalid'
  | 'errors.productRulesViolated'
  | 'errors.duplicateProductCode'
  | 'errors.duplicateBarcode'
  | 'errors.barcodeNotFound'
  | 'errors.insufficientStock' 
  | 'errors.inventoryRulesViolated' 
  | 'errors.secondPersonRequired' 
  | 'errors.stockDocumentState' 
  | 'errors.stockDocumentNotFound'
  | 'errors.duplicateSupplierCode' | 'errors.duplicatePan' | 'errors.supplierInvalid' | 'errors.supplierNotFound'
  | 'errors.procurementRulesViolated' | 'errors.purchaseOrderNotFound' | 'errors.purchaseOrderState'
  | 'errors.goodsReceiptNotFound' | 'errors.goodsReceiptState' | 'errors.duplicateSupplierInvoice' | 'errors.salesReturnNotFound'
  | 'errors.supplierReturnRulesViolated' | 'errors.supplierReturnNotFound'
  
const BY_CODE: Record<string, ErrorMessageKey> = {
  INVALID_CREDENTIALS: 'errors.invalidCredentials',
  NETWORK_ERROR: 'errors.network',
  ACCESS_DENIED: 'errors.accessDenied',
  UNAUTHENTICATED: 'errors.sessionExpired',
  NOT_FOUND: 'errors.notFound',
  VALIDATION_FAILED: 'errors.validation',
  DUPLICATE_CODE: 'errors.duplicateCode',
  DUPLICATE_PAN: 'errors.duplicatePan',
  TRANSFER_RULES_VIOLATED: 'errors.transferRulesViolated',
  TRANSFER_NOT_FOUND: 'errors.transferNotFound',
  DISCREPANCY_NOT_FOUND: 'errors.discrepancyNotFound',
  REQUISITION_NOT_FOUND: 'errors.requisitionNotFound',
  PARENT_INACTIVE: 'errors.parentInactive',
  HAS_ACTIVE_CHILDREN: 'errors.hasActiveChildren',
  SALE_NOT_ALLOWED: 'errors.saleNotAllowed',
  CONCURRENT_MODIFICATION: 'errors.concurrentModification',
  DUPLICATE_USERNAME: 'errors.duplicateUsername',
  GRANT_REQUIRED: 'errors.grantRequired',
  ROLE_NOT_FOUND: 'errors.roleNotFound',
  SCOPE_NOT_FOUND: 'errors.scopeNotFound',
  ROLE_EXCEEDS_YOUR_PERMISSIONS: 'errors.roleExceedsYourPermissions',
  DUPLICATE_GRANT: 'errors.duplicateGrant',
  SELF_CHANGE_NOT_ALLOWED: 'errors.selfChange',
  LAST_ADMIN: 'errors.lastAdmin',
  PASSWORD_POLICY_VIOLATION: 'errors.passwordPolicy',
  UNKNOWN_SETTING: 'errors.unknownSetting',
  INVALID_SETTING_VALUE: 'errors.invalidSettingValue',
  BS_DATE_OUT_OF_RANGE: 'errors.bsDateOutOfRange',
  INVALID_BS_DATE: 'errors.invalidBsDate',
  SERIES_NOT_CONFIGURED: 'errors.seriesNotConfigured',
  SERIES_EXHAUSTED: 'errors.seriesExhausted',
  INVALID_PATTERN: 'errors.invalidPattern',
  SERIES_IN_USE: 'errors.seriesInUse',
  DUPLICATE_SERIES: 'errors.duplicateSeries',
  DUPLICATE_NAME: 'errors.duplicateName',
  INVALID_CODE: 'errors.invalidCode',
  CATALOG_ENTRY_NOT_FOUND: 'errors.catalogEntryNotFound',
  REFERENCE_NOT_FOUND: 'errors.referenceNotFound',
  CATEGORY_TREE_INVALID: 'errors.categoryTreeInvalid',
  CUSTOM_FIELD_DEFINITION_INVALID: 'errors.customFieldDefinitionInvalid',
  PRODUCT_RULES_VIOLATED: 'errors.productRulesViolated',
  DUPLICATE_PRODUCT_CODE: 'errors.duplicateProductCode',
  DUPLICATE_BARCODE: 'errors.duplicateBarcode',
  BARCODE_NOT_FOUND: 'errors.barcodeNotFound',
  INSUFFICIENT_STOCK: 'errors.insufficientStock',
  INVENTORY_RULES_VIOLATED: 'errors.inventoryRulesViolated',
  SECOND_PERSON_REQUIRED: 'errors.secondPersonRequired',
  STOCK_DOCUMENT_STATE: 'errors.stockDocumentState',
  STOCK_DOCUMENT_NOT_FOUND: 'errors.stockDocumentNotFound',
  DUPLICATE_SUPPLIER_CODE: 'errors.duplicateSupplierCode',
  SUPPLIER_INVALID: 'errors.supplierInvalid',
  SUPPLIER_NOT_FOUND: 'errors.supplierNotFound',
  PROCUREMENT_RULES_VIOLATED: 'errors.procurementRulesViolated',
  PURCHASE_ORDER_NOT_FOUND: 'errors.purchaseOrderNotFound',
  PURCHASE_ORDER_STATE: 'errors.purchaseOrderState',
  GOODS_RECEIPT_NOT_FOUND: 'errors.goodsReceiptNotFound',
  GOODS_RECEIPT_STATE: 'errors.goodsReceiptState',
  DUPLICATE_SUPPLIER_INVOICE: 'errors.duplicateSupplierInvoice',
  SALES_RETURN_NOT_FOUND: 'errors.salesReturnNotFound',
  SUPPLIER_RETURN_RULES_VIOLATED: 'errors.supplierReturnRulesViolated',
  SUPPLIER_RETURN_NOT_FOUND: 'errors.supplierReturnNotFound',
}

/** Which message to show for an error: by our stable code, never by the server's English text. */
export function errorMessageKey(error: unknown): ErrorMessageKey {
  return (error instanceof ApiError && BY_CODE[error.code]) || 'errors.unexpected'
}