import { Select, Typography } from 'antd'
import { useTranslation } from 'react-i18next'
import type { LocationOption } from './inventoryApi'

export const locationLabel = (l: LocationOption) => `${l.companyName} › ${l.branchName} › ${l.name}`

export function LocationPicker({ locations, value, onChange }: {
  locations: LocationOption[]
  value?: number
  onChange: (id: number) => void
}) {
  const { t } = useTranslation()
  if (locations.length === 1) return <Typography.Text strong>{locationLabel(locations[0])}</Typography.Text>
  return (
    <Select aria-label={t('inventory.location')} showSearch optionFilterProp="label" style={{ minWidth: 340 }}
      value={value} onChange={onChange}
      options={locations.map((l) => ({ value: l.id, label: locationLabel(l) }))} />
  )
}