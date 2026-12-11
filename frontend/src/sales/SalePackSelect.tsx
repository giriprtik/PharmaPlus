import { Select } from 'antd'
import { useTranslation } from 'react-i18next'
import { useProduct } from '../catalog/catalogApi'

/** Only sellable, active packs; the default sale pack (or the only one) is picked automatically. */
export function SalePackSelect({ productId, value, onChange }: {
  productId: number; value?: number; onChange: (id: number) => void
}) {
  const { t } = useTranslation()
  const product = useProduct(productId)
  const packs = (product.data?.packs ?? []).filter((p) => p.sellable && p.active)
  const preferred = packs.find((p) => p.defaultSale) ?? (packs.length === 1 ? packs[0] : undefined)
  if (value == null && preferred?.id != null) queueMicrotask(() => onChange(preferred.id as number))
  return (
    <Select<number> aria-label={t('sales.pos.columns.pack')} style={{ width: 140 }} value={value} onChange={onChange}
      loading={product.isFetching} options={packs.map((p) => ({ value: p.id ?? 0, label: `${p.name} × ${p.baseQty}` }))} />
  )
}