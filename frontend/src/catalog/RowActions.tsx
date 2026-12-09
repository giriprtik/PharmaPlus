import { Button, Popconfirm, Space } from 'antd'
import { useTranslation } from 'react-i18next'

/** Edit + activate/deactivate. Deactivating asks first; activating doesn't (it's harmless). */
export function RowActions({ active, onEdit, onToggle }: { active?: boolean; onEdit: () => void; onToggle: () => void }) {
  const { t } = useTranslation()
  return (
    <Space>
      <Button size="small" onClick={onEdit}>{t('catalog.edit')}</Button>
      {active
        ? <Popconfirm title={t('catalog.deactivateConfirm')} onConfirm={onToggle}>
            <Button size="small">{t('catalog.deactivate')}</Button>
          </Popconfirm>
        : <Button size="small" onClick={onToggle}>{t('catalog.activate')}</Button>}
    </Space>
  )
}