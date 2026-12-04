import { Tabs, Typography } from 'antd'
import { useTranslation } from 'react-i18next'
import { can, Permission } from '../auth/permissions'
import { useMe } from '../auth/useAuth'
import { PageTitle } from '../components/PageTitle'
import { CategoriesTab } from './CategoriesTab'
import { CustomFieldsTab } from './CustomFieldsTab'
import { GenericsTab } from './GenericsTab'
import { ManufacturersTab } from './ManufacturersTab'
import { UnitsTab } from './UnitsTab'

/** Shared masters (ADR-020). Reading needs catalog.read in any scope; changing needs catalog.manage. */
export function CatalogSetupPage() {
  const { t } = useTranslation()
  const { data: me } = useMe()
  const canManage = can(me, Permission.CATALOG_MANAGE)

  return (
    <>
      <PageTitle title={t('catalog.title')} />
      <Typography.Paragraph type="secondary">{t('catalog.intro')}</Typography.Paragraph>
      <Tabs destroyOnHidden items={[
        { key: 'units', label: t('catalog.tabs.units'), children: <UnitsTab canManage={canManage} /> },
        { key: 'categories', label: t('catalog.tabs.categories'), children: <CategoriesTab canManage={canManage} /> },
        { key: 'manufacturers', label: t('catalog.tabs.manufacturers'), children: <ManufacturersTab canManage={canManage} /> },
        { key: 'generics', label: t('catalog.tabs.generics'), children: <GenericsTab canManage={canManage} /> },
        { key: 'customFields', label: t('catalog.tabs.customFields'), children: <CustomFieldsTab canManage={canManage} /> },
      ]} />
    </>
  )
}