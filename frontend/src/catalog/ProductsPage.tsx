import { Alert, Button, Card, Input, Select, Space, Table, Tag, TreeSelect, Typography, type TableColumnsType } from 'antd'
import { useMemo, useRef, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, useNavigate } from 'react-router'
import { errorMessageKey } from '../api/errorMessage'
import { can, Permission } from '../auth/permissions'
import { useMe } from '../auth/useAuth'
import { PageTitle } from '../components/PageTitle'
import { ActiveTag } from './ActiveTag'
import { type BarcodeMatch, type ProductFilters, type ProductSummary, PAGE_SIZE, lookupBarcode, useCategories, useProducts } from './catalogApi'
import { buildTree, categoryOptions } from './categoryTree'
import { KINDS } from './productOptions'

export function ProductsPage() {
  const { t } = useTranslation()
  const navigate = useNavigate()
  const { data: me } = useMe()
  const [filters, setFilters] = useState<ProductFilters>({ q: '', active: true })
  const [page, setPage] = useState(0)
  const products = useProducts(filters, page)
  const categories = useCategories()
  const tree = useMemo(() => buildTree(categories.data ?? []), [categories.data])
  const change = (next: Partial<ProductFilters>) => { setFilters((f) => ({ ...f, ...next })); setPage(0) }

  const columns: TableColumnsType<ProductSummary> = [
    { title: t('products.fields.code'), dataIndex: 'code', width: 150 },
    { title: t('products.fields.name'), key: 'name', render: (_: unknown, p) => (
        <>{p.name}{p.localName ? <Typography.Text type="secondary"> · {p.localName}</Typography.Text> : null}</>) },
    { title: t('products.fields.kind'), key: 'kind', width: 140, render: (_: unknown, p) => (p.kind ? t(`products.kinds.${p.kind}`) : '') },
    { title: t('products.fields.strength'), dataIndex: 'strengthText', width: 120 },
    { title: t('products.fields.category'), dataIndex: 'categoryName', width: 160 },
    { title: t('products.fields.manufacturer'), dataIndex: 'manufacturerName', width: 180 },
    { title: '', key: 'flags', width: 150, render: (_: unknown, p) => (
        <Space size={4}>
          {p.prescriptionRequired && <Tag color="blue">{t('products.rx')}</Tag>}
          {p.controlledClass && p.controlledClass !== 'NONE' && <Tag color="red">{t(`products.controlled.${p.controlledClass}`)}</Tag>}
        </Space>) },
    { title: t('products.fields.status'), key: 'status', width: 100, render: (_: unknown, p) => <ActiveTag active={p.active} /> },
  ]

  return (
    <>
      <PageTitle title={t('products.title')} />
      <BarcodeLookup />
      <Space wrap style={{ marginBottom: 16 }}>
        <Input.Search placeholder={t('products.search')} allowClear style={{ width: 280 }}
                      onSearch={(value) => change({ q: value.trim() })} />
        <Select allowClear placeholder={t('products.allKinds')} style={{ width: 170 }}
                options={KINDS.map((k) => ({ value: k, label: t(`products.kinds.${k}`) }))}
                onChange={(kind) => change({ kind })} />
        <TreeSelect allowClear placeholder={t('products.allCategories')} style={{ width: 220 }} treeDefaultExpandAll
                    treeData={categoryOptions(tree).map(function enable(o): typeof o {
                      return { ...o, disabled: false, children: o.children?.map(enable) }   // filter by any category
                    })}
                    onChange={(categoryId?: number) => change({ categoryId })} />
        <Select style={{ width: 180 }} value={filters.active === undefined ? 'all' : String(filters.active)}
                onChange={(v) => change({ active: v === 'all' ? undefined : v === 'true' })}
                options={[{ value: 'true', label: t('products.statusActive') },
                          { value: 'false', label: t('products.statusInactive') },
                          { value: 'all', label: t('products.statusAll') }]} />
        {can(me, Permission.CATALOG_MANAGE) && (
          <Button type="primary" onClick={() => navigate('/products/new')}>{t('products.new')}</Button>
        )}
      </Space>
      {products.isError && <Alert type="error" showIcon title={t(errorMessageKey(products.error))} style={{ marginBottom: 16 }} />}
      <Table<ProductSummary> rowKey="id" size="small" columns={columns} dataSource={products.data?.items}
             loading={products.isFetching}
             onRow={(p) => ({ onClick: () => navigate(`/products/${p.id}`), style: { cursor: 'pointer' } })}
             pagination={{ current: page + 1, pageSize: PAGE_SIZE, total: products.data?.total, showSizeChanger: false,
                           onChange: (p) => setPage(p - 1) }} />
    </>
  )
}

/** Same call the POS will make: proves which product AND which pack a barcode is. */
function BarcodeLookup() {
  const { t } = useTranslation()
  const [match, setMatch] = useState<BarcodeMatch | null>(null)
  const [error, setError] = useState<unknown>(null)
  const latest = useRef(0)
  const [text, setText] = useState('')

  /** Never blocks: scanners can send the next code at once. Only the latest scan's answer is shown. */
  const search = (raw: string) => {
    const code = raw.trim()
    if (!code) return
    const scan = ++latest.current
    setText('')                                      // ready for the next scan straight away
    setError(null)
    lookupBarcode(code).then(
      (m) => { if (scan === latest.current) setMatch(m) },
      (e) => { if (scan === latest.current) { setMatch(null); setError(e) } },
    )
  }

  return (
    <Card size="small" style={{ marginBottom: 16 }}>
      <Input.Search placeholder={t('products.barcode')} enterButton allowClear style={{ maxWidth: 420 }}
                    value={text} onChange={(e) => setText(e.target.value)} onSearch={search} />
      {error ? <Alert type="warning" showIcon title={t(errorMessageKey(error))} style={{ marginTop: 12 }} /> : null}
      {match && (
        <Space wrap style={{ marginTop: 12 }}>
          <Typography.Text strong>{match.productName}</Typography.Text>
          <Typography.Text>{t('products.barcodePack', { pack: match.packName, qty: match.packBaseQty, unit: match.baseUnitCode })}</Typography.Text>
          {match.saleable ? <Tag color="success">{t('products.saleable')}</Tag> : <Tag color="error">{t('products.notSaleable')}</Tag>}
          <Link to={`/products/${match.productId}`}>{t('products.open')}</Link>
        </Space>
      )}
    </Card>
  )
}