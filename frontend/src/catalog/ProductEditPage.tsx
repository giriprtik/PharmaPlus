import { Alert, App as AntApp, Button, Card, Checkbox, Col, Form, Input, InputNumber, Popconfirm, Row, Select, Space, Spin, TreeSelect, Typography } from 'antd'
import { useMemo, useEffect} from 'react'
import { useTranslation } from 'react-i18next'
import { useNavigate, useParams } from 'react-router'
import { ApiError } from '../api/errors'
import { errorMessageKey } from '../api/errorMessage'
import { can, Permission } from '../auth/permissions'
import { useMe } from '../auth/useAuth'
import { PageTitle } from '../components/PageTitle'
import { ActiveTag } from './ActiveTag'
import { type CustomFieldView, type ProductRequest, type ProductView, useCategories, useCreateProduct, useCustomFields,
  useProduct, useSetActive, useUnits, useUpdateProduct } from './catalogApi'
import { buildTree, categoryOptions } from './categoryTree'
import { type ControlledClass, type DosageForm, type ProductKind, type StrengthUnit, type VatCategory, CONTROLLED,
  DOSAGE_FORMS, KINDS, STRENGTH_UNITS, VAT, hasComposition, humanize, isFieldError, isViolation } from './productOptions'
import { GenericSelect, ManufacturerSelect } from './SearchSelects'

type IngredientForm = { genericId?: number; strengthValue?: number; strengthUnit?: StrengthUnit }
type PackForm = { id?: number; name?: string; baseQty?: number; base?: boolean; sellable?: boolean; purchasable?: boolean;
  defaultSale?: boolean; defaultPurchase?: boolean; active?: boolean; barcodes?: string[] }
type FormValues = { code?: string; name?: string; localName?: string; kind?: ProductKind; categoryId?: number;
  manufacturerId?: number; dosageForm?: DosageForm; strengthText?: string; baseUnitId?: number; vatCategory?: VatCategory;
  prescriptionRequired?: boolean; controlledClass?: ControlledClass; expiryTracked?: boolean; ddaRegistrationNo?: string;
  hsCode?: string; ingredients?: IngredientForm[]; packs?: PackForm[]; customFields?: Record<string, string | undefined> }

const NEW_PRODUCT: FormValues = {
  kind: 'MEDICINE', vatCategory: 'EXEMPT', controlledClass: 'NONE', expiryTracked: true, prescriptionRequired: false,
  ingredients: [], customFields: {},
  packs: [{ name: 'Tablet', baseQty: 1, base: true, sellable: true, purchasable: true, defaultSale: true,
            defaultPurchase: true, active: true, barcodes: [] }],
}

/** Loads the product (or starts a new one), then renders the form keyed by version so it resets after each save. */
export function ProductEditPage() {
  const { t } = useTranslation()
  const { id } = useParams()
  const productId = id ? Number(id) : undefined
  const product = useProduct(productId)

  if (productId != null && product.isPending) return <Spin style={{ display: 'block', marginTop: 48 }} />
  if (productId != null && product.isError) return <Alert type="error" showIcon title={t(errorMessageKey(product.error))} />
  return <ProductForm key={product.data?.version ?? 'new'} product={product.data} />
}

function ProductForm({ product }: { product?: ProductView }) {
  const { t } = useTranslation()
  const { message } = AntApp.useApp()
  const navigate = useNavigate()
  const { data: me } = useMe()
  const canManage = can(me, Permission.CATALOG_MANAGE)
  const isNew = !product
  const [form] = Form.useForm<FormValues>()
  const kind = Form.useWatch('kind', form)

  const units = useUnits()
// A new product starts as a medicine counted in tablets (matches the default "Tablet" pack); the user can change it.
useEffect(() => {
    if (!isNew || form.getFieldValue('baseUnitId') != null) return
    const tablet = units.data?.find((u) => u.code === 'TABLET' && u.active)
    if (tablet) form.setFieldValue('baseUnitId', tablet.id)
    }, [isNew, units.data, form])
  const categories = useCategories()
  const customFields = useCustomFields()
  const tree = useMemo(() => buildTree(categories.data ?? []), [categories.data])
  const create = useCreateProduct()
  const update = useUpdateProduct()
  const setActive = useSetActive()
  const error = create.error ?? update.error
  const details = error instanceof ApiError ? (error.problem as unknown as Record<string, unknown>) : {}
  const violations = Array.isArray(details.violations) ? details.violations.filter(isViolation) : []

  const activeFields = (customFields.data ?? []).filter((f) => f.active)
  const genericNames = new Map((product?.ingredients ?? []).map((i) => [i.genericId!, i.genericName ?? '']))

  const onFinish = (values: FormValues) => {
    const body = toRequest(values, product)
    const showFieldErrors = (e: unknown) => {
      const problem = e instanceof ApiError ? (e.problem as unknown as Record<string, unknown>) : {}
      const fields = (problem.customFields ?? {}) as Record<string, unknown>
      form.setFields(Object.entries(fields).filter(([, reason]) => isFieldError(reason)).map(([code, reason]) => ({
        name: ['customFields', code], errors: [t(`products.fieldErrors.${reason as Parameters<typeof isFieldError>[0] & string}` as never)],
      })))
    }
    if (isNew) {
      create.mutate(body, {
        onSuccess: (saved) => { void message.success(t('products.created')); navigate(`/products/${saved.id}`, { replace: true }) },
        onError: showFieldErrors,
      })
    } else {
      update.mutate({ id: product.id!, body }, {
        onSuccess: () => { void message.success(t('products.saved')) },
        onError: showFieldErrors,
      })
    }
  }

  const toggle = () => product && setActive.mutate({ resource: 'products', id: product.id!, active: !product.active },
    { onError: (e) => void message.error(t(errorMessageKey(e))) })

  return (
    <>
      <PageTitle title={isNew ? t('products.new') : t('products.editTitle', { code: product.code })} />
      {!isNew && (
        <Space style={{ marginBottom: 16 }}>
          <ActiveTag active={product.active} />
          {canManage && (product.active
            ? <Popconfirm title={t('products.deactivateConfirm')} onConfirm={toggle}><Button>{t('products.deactivate')}</Button></Popconfirm>
            : <Button onClick={toggle}>{t('products.activate')}</Button>)}
        </Space>
      )}

      {error ? (
        <Alert type="error" showIcon style={{ marginBottom: 16 }} title={t(errorMessageKey(error))}
               description={violations.length > 0 && (
                 <>{t('products.problems')}<ul style={{ margin: 0 }}>
                   {violations.map((v) => <li key={v}>{t(`products.violations.${v}`)}</li>)}
                 </ul></>
               )} />
      ) : null}

      <Form<FormValues> form={form} layout="vertical" disabled={!canManage} onFinish={onFinish}
                        initialValues={product ? fromProduct(product) : NEW_PRODUCT}>
        <Card size="small" title={t('products.sections.details')} style={{ marginBottom: 16 }}>
          <Row gutter={16}>
            <Col xs={24} md={6}>
              <Form.Item name="code" label={t('products.fields.code')} extra={isNew ? t('catalog.codeHelp') : undefined}
                         rules={[{ required: true, whitespace: true, message: t('catalog.required') }]}>
                <Input maxLength={30} disabled={!isNew || !canManage} />
              </Form.Item>
            </Col>
            <Col xs={24} md={10}>
              <Form.Item name="name" label={t('products.fields.name')}
                         rules={[{ required: true, whitespace: true, message: t('catalog.required') }]}>
                <Input maxLength={200} />
              </Form.Item>
            </Col>
            <Col xs={24} md={8}>
              <Form.Item name="localName" label={t('products.fields.localName')}><Input maxLength={200} /></Form.Item>
            </Col>
            <Col xs={24} md={6}>
              <Form.Item name="kind" label={t('products.fields.kind')} rules={[{ required: true }]}>
                <Select options={KINDS.map((k) => ({ value: k, label: t(`products.kinds.${k}`) }))} />
              </Form.Item>
            </Col>
            <Col xs={24} md={6}>
              <Form.Item name="categoryId" label={t('products.fields.category')}>
                <TreeSelect allowClear treeDefaultExpandAll treeData={categoryOptions(tree, product?.categoryId)} />
              </Form.Item>
            </Col>
            <Col xs={24} md={6}>
              <Form.Item name="manufacturerId" label={t('products.fields.manufacturer')}>
                <ManufacturerSelect current={product?.manufacturerId
                  ? { value: product.manufacturerId, label: product.manufacturerName ?? '' } : undefined} />
              </Form.Item>
            </Col>
            <Col xs={24} md={6}>
              <Form.Item name="baseUnitId" label={t('products.fields.baseUnit')} extra={isNew ? undefined : t('products.fixedHelp')}
                         rules={[{ required: true, message: t('catalog.required') }]}>
                <Select disabled={!isNew || !canManage} showSearch optionFilterProp="label"
                        options={(units.data ?? []).filter((u) => u.active || u.id === product?.baseUnitId)
                          .map((u) => ({ value: u.id!, label: `${u.name} (${u.code})` }))} />
              </Form.Item>
            </Col>
            {hasComposition(kind) && (
              <Col xs={24} md={6}>
                <Form.Item name="dosageForm" label={t('products.fields.dosageForm')}>
                  <Select allowClear showSearch optionFilterProp="label"
                          options={DOSAGE_FORMS.map((d) => ({ value: d, label: humanize(d) }))} />
                </Form.Item>
              </Col>
            )}
            <Col xs={24} md={6}>
              <Form.Item name="strengthText" label={t('products.fields.strength')}><Input maxLength={60} /></Form.Item>
            </Col>
            <Col xs={24} md={6}>
              <Form.Item name="vatCategory" label={t('products.fields.vat')} rules={[{ required: true }]}>
                <Select options={VAT.map((v) => ({ value: v, label: t(`products.vat.${v}`) }))} />
              </Form.Item>
            </Col>
            {kind === 'MEDICINE' && (
              <>
                <Col xs={24} md={6}>
                  <Form.Item name="controlledClass" label={t('products.fields.controlled')}>
                    <Select options={CONTROLLED.map((c) => ({ value: c, label: t(`products.controlled.${c}`) }))} />
                  </Form.Item>
                </Col>
                <Col xs={24} md={6}>
                  <Form.Item name="prescriptionRequired" valuePropName="checked" label=" ">
                    <Checkbox>{t('products.fields.prescription')}</Checkbox>
                  </Form.Item>
                </Col>
              </>
            )}
            <Col xs={24} md={6}>
              <Form.Item name="expiryTracked" valuePropName="checked" label=" ">
                <Checkbox>{t('products.fields.expiry')}</Checkbox>
              </Form.Item>
            </Col>
            <Col xs={24} md={6}>
              <Form.Item name="ddaRegistrationNo" label={t('products.fields.dda')}><Input maxLength={40} /></Form.Item>
            </Col>
            <Col xs={24} md={6}>
              <Form.Item name="hsCode" label={t('products.fields.hs')}><Input maxLength={12} /></Form.Item>
            </Col>
          </Row>
        </Card>

        {hasComposition(kind) && (
          <Card size="small" title={t('products.sections.composition')} style={{ marginBottom: 16 }}>
            <Form.List name="ingredients">
              {(fields, { add, remove }) => (
                <>
                  {fields.map((field) => {
                    const genericId = form.getFieldValue(['ingredients', field.name, 'genericId']) as number | undefined
                    return (
                      <Row gutter={8} key={field.key} align="bottom">
                        <Col xs={24} md={10}>
                          <Form.Item name={[field.name, 'genericId']} label={t('products.fields.generic')}
                                     rules={[{ required: true, message: t('catalog.required') }]}>
                            <GenericSelect current={genericId && genericNames.has(genericId)
                              ? { value: genericId, label: genericNames.get(genericId)! } : undefined} />
                          </Form.Item>
                        </Col>
                        <Col xs={12} md={5}>
                          <Form.Item name={[field.name, 'strengthValue']} label={t('products.fields.strengthValue')}>
                            <InputNumber min={0} style={{ width: '100%' }} />
                          </Form.Item>
                        </Col>
                        <Col xs={12} md={5}>
                          <Form.Item name={[field.name, 'strengthUnit']} label={t('products.fields.strengthUnit')}>
                            <Select allowClear options={Object.entries(STRENGTH_UNITS).map(([value, label]) => ({ value, label }))} />
                          </Form.Item>
                        </Col>
                        <Col xs={24} md={4}>
                          <Form.Item><Button onClick={() => remove(field.name)}>{t('products.remove')}</Button></Form.Item>
                        </Col>
                      </Row>
                    )
                  })}
                  <Button onClick={() => add({})}>{t('products.addIngredient')}</Button>
                </>
              )}
            </Form.List>
          </Card>
        )}

        <Card size="small" title={t('products.sections.packs')} style={{ marginBottom: 16 }}>
          {!isNew && <Typography.Paragraph type="secondary">{t('products.fixedHelp')}</Typography.Paragraph>}
          <Form.List name="packs">
            {(fields, { add, remove }) => (
              <>
                {fields.map((field) => {
                  const existing = form.getFieldValue(['packs', field.name, 'id']) != null
                  const fixed = existing || !canManage
                  return (
                    <Row gutter={8} key={field.key} align="bottom" style={{ borderBottom: '1px solid #f0f0f0', marginBottom: 8 }}>
                      <Form.Item name={[field.name, 'id']} hidden><Input /></Form.Item>
                      <Col xs={12} md={4}>
                        <Form.Item name={[field.name, 'name']} label={t('products.fields.packName')}
                                   rules={[{ required: true, whitespace: true, message: t('catalog.required') }]}>
                          <Input maxLength={40} />
                        </Form.Item>
                      </Col>
                      <Col xs={12} md={3}>
                        <Form.Item name={[field.name, 'baseQty']} label={t('products.fields.baseQty')}
                                   rules={[{ required: true, message: t('catalog.required') }]}>
                          <InputNumber min={1} precision={0} disabled={fixed} style={{ width: '100%' }} />
                        </Form.Item>
                      </Col>
                      <Col xs={24} md={9}>
                        <Space wrap size={[12, 0]}>
                          <Form.Item name={[field.name, 'base']} valuePropName="checked"><Checkbox disabled={fixed}>{t('products.fields.base')}</Checkbox></Form.Item>
                          <Form.Item name={[field.name, 'sellable']} valuePropName="checked"><Checkbox>{t('products.fields.sellable')}</Checkbox></Form.Item>
                          <Form.Item name={[field.name, 'purchasable']} valuePropName="checked"><Checkbox>{t('products.fields.purchasable')}</Checkbox></Form.Item>
                          <Form.Item name={[field.name, 'defaultSale']} valuePropName="checked"><Checkbox>{t('products.fields.defaultSale')}</Checkbox></Form.Item>
                          <Form.Item name={[field.name, 'defaultPurchase']} valuePropName="checked"><Checkbox>{t('products.fields.defaultPurchase')}</Checkbox></Form.Item>
                          <Form.Item name={[field.name, 'active']} valuePropName="checked"><Checkbox>{t('products.fields.active')}</Checkbox></Form.Item>
                        </Space>
                      </Col>
                      <Col xs={24} md={6}>
                        <Form.Item name={[field.name, 'barcodes']} label={t('products.fields.barcodes')} extra={t('products.barcodesHelp')}>
                          <Select mode="tags" open={false} tokenSeparators={[',', ' ']} />
                        </Form.Item>
                      </Col>
                      <Col xs={24} md={2}>
                        {!existing && <Form.Item><Button onClick={() => remove(field.name)}>{t('products.remove')}</Button></Form.Item>}
                      </Col>
                    </Row>
                  )
                })}
                <Button onClick={() => add({ sellable: true, purchasable: true, active: true, barcodes: [] })}>
                  {t('products.addPack')}
                </Button>
              </>
            )}
          </Form.List>
        </Card>

        {activeFields.length > 0 && (
          <Card size="small" title={t('products.sections.custom')} style={{ marginBottom: 16 }}>
            <Row gutter={16}>
              {activeFields.map((f) => (
                <Col xs={24} md={8} key={f.code}>
                  <Form.Item name={['customFields', f.code!]} label={f.name}
                             rules={f.required ? [{ required: true, message: t('catalog.required') }] : []}>
                    <CustomInput field={f} />
                  </Form.Item>
                </Col>
              ))}
            </Row>
          </Card>
        )}

        {canManage && (
          <Button type="primary" htmlType="submit" loading={create.isPending || update.isPending}>{t('products.save')}</Button>
        )}
      </Form>
    </>
  )
}

/** One input per custom-field type; values travel as text and the server stores them canonically. */
function CustomInput({ field, value, onChange, disabled }: {
  field: CustomFieldView; value?: string; onChange?: (v?: string) => void; disabled?: boolean
}) {
  const { t } = useTranslation()
  switch (field.type) {
    case 'BOOLEAN':
      return <Select allowClear value={value} onChange={onChange} disabled={disabled}
                     options={[{ value: 'true', label: t('products.yes') }, { value: 'false', label: t('products.no') }]} />
    case 'SELECT':
      return <Select allowClear value={value} onChange={onChange} disabled={disabled}
                     options={(field.options ?? []).map((o) => ({ value: o, label: o }))} />
    case 'DATE':
      return <Input type="date" value={value} onChange={(e) => onChange?.(e.target.value)} disabled={disabled} />
    case 'NUMBER':
      return <Input inputMode="decimal" value={value} onChange={(e) => onChange?.(e.target.value)} disabled={disabled} />
    default:
      return <Input maxLength={500} value={value} onChange={(e) => onChange?.(e.target.value)} disabled={disabled} />
  }
}

function fromProduct(p: ProductView): FormValues {
  return {
    code: p.code, name: p.name, localName: p.localName ?? undefined, kind: p.kind, categoryId: p.categoryId ?? undefined,
    manufacturerId: p.manufacturerId ?? undefined, dosageForm: p.dosageForm ?? undefined, strengthText: p.strengthText ?? undefined,
    baseUnitId: p.baseUnitId, vatCategory: p.vatCategory, prescriptionRequired: p.prescriptionRequired,
    controlledClass: p.controlledClass, expiryTracked: p.expiryTracked, ddaRegistrationNo: p.ddaRegistrationNo ?? undefined,
    hsCode: p.hsCode ?? undefined,
    ingredients: (p.ingredients ?? []).map((i) => ({
      genericId: i.genericId, strengthValue: i.strengthValue ?? undefined, strengthUnit: i.strengthUnit ?? undefined })),
    packs: (p.packs ?? []).map((k) => ({ ...k, baseQty: Number(k.baseQty), barcodes: k.barcodes ?? [] })),
    customFields: { ...(p.customFields ?? {}) },
  }
}

/** The whole aggregate (C19). Fields that don't apply to the kind are cleared, so a kind change can't leave stale data. */
function toRequest(v: FormValues, product?: ProductView): ProductRequest {
  const composition = hasComposition(v.kind)
  const medicine = v.kind === 'MEDICINE'
  const customFields = Object.fromEntries(Object.entries(v.customFields ?? {})
    .filter(([, value]) => value != null && String(value).trim() !== '').map(([k, value]) => [k, String(value).trim()]))
  return {
    code: v.code, name: v.name, localName: v.localName || undefined, kind: v.kind,
    categoryId: v.categoryId, manufacturerId: v.manufacturerId,
    dosageForm: composition ? v.dosageForm : undefined, strengthText: v.strengthText || undefined,
    baseUnitId: v.baseUnitId, vatCategory: v.vatCategory,
    prescriptionRequired: medicine && !!v.prescriptionRequired,
    controlledClass: medicine ? v.controlledClass ?? 'NONE' : 'NONE',
    expiryTracked: v.expiryTracked ?? true,
    ddaRegistrationNo: v.ddaRegistrationNo || undefined, hsCode: v.hsCode || undefined,
    ingredients: composition ? (v.ingredients ?? []).map((i) => ({
      genericId: i.genericId!, strengthValue: i.strengthValue, strengthUnit: i.strengthUnit })) : [],
    packs: (v.packs ?? []).map((p) => ({
      id: p.id, name: p.name, baseQty: p.baseQty, base: !!p.base, sellable: !!p.sellable, purchasable: !!p.purchasable,
      defaultSale: !!p.defaultSale, defaultPurchase: !!p.defaultPurchase, active: p.active ?? true, barcodes: p.barcodes ?? [] })),
    customFields,
    version: product?.version,
  }
}