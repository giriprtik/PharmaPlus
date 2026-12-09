import { Select } from 'antd'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { useProduct, useProducts } from '../catalog/catalogApi'
import { useSuppliers } from './procurementApi'

export function SupplierSelect({ value, label, onChange, disabled }: {
  value?: number; label?: string; onChange: (id: number, label: string) => void; disabled?: boolean
}) {
  const { t } = useTranslation()
  const [q, setQ] = useState('')
  const suppliers = useSuppliers(q, true, 0)
  const options = (suppliers.data?.items ?? []).map((s) => ({ value: s.id ?? 0, label: `${s.name} (${s.panVatNo})` }))
  if (value != null && label && !options.some((o) => o.value === value)) options.unshift({ value, label })
  return (
    <Select<number> aria-label={t('purchaseOrders.fields.supplier')} placeholder={t('purchaseOrders.searchSupplier')}
      showSearch filterOption={false} onSearch={setQ} style={{ width: 320 }} value={value} options={options}
      disabled={disabled} onChange={(id) => onChange(id, options.find((o) => o.value === id)?.label ?? '')} />
  )
}

export function ProductSearch({ value, label, onChange, disabled }: {
  value?: number; label?: string; onChange: (id: number, label: string) => void; disabled?: boolean
}) {
  const { t } = useTranslation()
  const [q, setQ] = useState('')
  const products = useProducts({ q, active: true }, 0)
  const options = (products.data?.items ?? []).map((p) => ({ value: p.id ?? 0, label: `${p.code ?? ''} ${p.name ?? ''}` }))
  if (value != null && label && !options.some((o) => o.value === value)) options.unshift({ value, label })
  return (
    <Select<number> aria-label={t('purchaseOrders.fields.product')} placeholder={t('purchaseOrders.searchProduct')}
      showSearch filterOption={false} onSearch={setQ} style={{ width: 260 }} value={value} options={options}
      disabled={disabled} onChange={(id) => onChange(id, options.find((o) => o.value === id)?.label ?? '')} />
  )
}

/** Only purchasable, active packs; the default purchase pack (or the only one) is picked automatically. */
export function PackSelect({ productId, value, onChange, disabled }: {
  productId?: number; value?: number; onChange: (id: number) => void; disabled?: boolean
}) {
  const { t } = useTranslation()
  const product = useProduct(productId)
  const packs = (product.data?.packs ?? []).filter((p) => p.purchasable && p.active)
  const preferred = packs.find((p) => p.defaultPurchase) ?? (packs.length === 1 ? packs[0] : undefined)
  if (value == null && preferred?.id != null) queueMicrotask(() => onChange(preferred.id as number))
  return (
    <Select<number> aria-label={t('purchaseOrders.choosePack')} placeholder={t('purchaseOrders.choosePack')}
      style={{ width: 150 }} disabled={disabled || productId == null} value={value} onChange={onChange}
      loading={product.isFetching} options={packs.map((p) => ({ value: p.id ?? 0, label: `${p.name} × ${p.baseQty}` }))} />
  )
}