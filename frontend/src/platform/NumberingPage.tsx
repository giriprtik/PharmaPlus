import { PlusOutlined } from '@ant-design/icons'
import {
  Alert, App as AntApp, Button, Form, Input, InputNumber, Modal, Radio, Select, Space, Table, Tag, Tooltip, Typography,
  type FormInstance, type TableColumnsType,
} from 'antd'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { useSearchParams } from 'react-router'
import { errorMessageKey } from '../api/errorMessage'
import { Permission } from '../auth/permissions'
import { PageTitle } from '../components/PageTitle'
import { useBranches } from '../organization/orgApi'
import { useCompaniesFor } from '../organization/useCompaniesFor'
import {
  DEFAULT_PREFIX, DOC_TYPES, type DocType, MAX_PATTERN_LENGTH, MAX_WIDTH, MIN_WIDTH, fiscalYearStart, patternProblem, renderNumber,
} from './numbering'
import { type SeriesView, useCreateSeries, useSeries, useUpdateSeries } from './numberingApi'
import { useCalendarToday } from './platformApi'

export function NumberingPage() {
  const { t } = useTranslation()
  const [params, setParams] = useSearchParams()
  const { companies, isPending } = useCompaniesFor(Permission.NUMBERING_MANAGE)
  const fromUrl = Number(params.get('company')) || undefined
  const companyId = fromUrl ?? (companies.length === 1 ? (companies[0].id as number) : undefined)
  const series = useSeries(companyId)
  const today = useCalendarToday()
  const [creating, setCreating] = useState(false)
  const [editing, setEditing] = useState<SeriesView | null>(null)

  const columns: TableColumnsType<SeriesView> = [
    { title: t('numbering.fields.docType'), dataIndex: 'docType',
      render: (d?: DocType) => (d ? t(`numbering.docTypes.${d}`) : '') },
    { title: t('numbering.fields.scope'), key: 'scope',
      render: (_: unknown, s) => (s.branchId ? s.branchName ?? `#${s.branchId}` : t('numbering.companyWide')) },
    { title: t('numbering.fields.pattern'), dataIndex: 'pattern', render: (p: string) => <Typography.Text code>{p}</Typography.Text> },
    { title: t('numbering.fields.width'), dataIndex: 'seqWidth', align: 'center' },
    { title: t('numbering.fields.next', { fy: today.data?.fiscalYear ?? '' }), key: 'next',
      render: (_: unknown, s) => (s.nextNumber ? <Typography.Text strong>{s.nextNumber}</Typography.Text>
        : <Tag color="error">{t('numbering.full')}</Tag>) },
    { title: t('numbering.fields.issued'), dataIndex: 'issuedThisYear', align: 'right' },
    {
      title: t('numbering.fields.actions'), key: 'actions',
      render: (_: unknown, s) => (
        <Space>
          {s.inUse && <Tag>{t('numbering.inUse')}</Tag>}
          <Tooltip title={s.inUse ? t('numbering.lockedHint') : undefined}>
            <Button size="small" disabled={s.inUse} onClick={() => setEditing(s)}>{t('numbering.edit')}</Button>
          </Tooltip>
        </Space>
      ),
    },
  ]

  return (
    <>
      <PageTitle
        title={t('numbering.title')}
        extra={companyId != null && (
          <Button type="primary" icon={<PlusOutlined />} onClick={() => setCreating(true)}>{t('numbering.newSeries')}</Button>
        )}
      />
      <Typography.Paragraph type="secondary">{t('numbering.intro')}</Typography.Paragraph>
      <Space style={{ marginBottom: 16 }}>
        <Typography.Text>{t('numbering.company')}</Typography.Text>
        <Select style={{ width: 320 }} loading={isPending} placeholder={t('numbering.chooseCompany')}
                showSearch optionFilterProp="label" value={companyId}
                options={companies.map((c) => ({ value: c.id as number, label: `${c.code} · ${c.name}` }))}
                onChange={(id: number) => setParams({ company: String(id) })} />
      </Space>

      {series.isError && <Alert type="error" showIcon title={t(errorMessageKey(series.error))} style={{ marginBottom: 16 }} />}
      {companyId != null && (
        <Table<SeriesView> rowKey="id" size="small" columns={columns} dataSource={series.data}
                           loading={series.isPending} pagination={false} />
      )}

      {companyId != null && (
        <>
          <CreateSeriesModal open={creating} companyId={companyId} fyLabel={today.data?.fiscalYear}
                             onClose={() => setCreating(false)} />
          <EditSeriesModal series={editing} companyId={companyId} fyLabel={today.data?.fiscalYear}
                           onClose={() => setEditing(null)} />
        </>
      )}
    </>
  )
}

/** Pattern + digits with the same validation as the server and a live preview of this year's first number. */
function FormatFields({ form, fyLabel }: { form: FormInstance; fyLabel?: string }) {
  const { t } = useTranslation()
  const pattern = Form.useWatch('pattern', form) as string | undefined
  const width = Form.useWatch('seqWidth', form) as number | undefined
  const start = fiscalYearStart(fyLabel)
  const ok = !patternProblem(pattern, width)

  return (
    <>
      <Form.Item name="pattern" label={t('numbering.fields.pattern')} extra={t('numbering.patternHelp')}
                 normalize={(v?: string) => v?.toUpperCase()} dependencies={['seqWidth']}
                 rules={[{
                   validator: (_, value?: string) => {
                     const problem = patternProblem(value, form.getFieldValue('seqWidth'))
                     return problem && problem !== 'WIDTH_OUT_OF_RANGE'
                       ? Promise.reject(new Error(t(`numbering.problems.${problem}`))) : Promise.resolve()
                   },
                 }]}>
        <Input maxLength={MAX_PATTERN_LENGTH} style={{ fontFamily: 'monospace' }} />
      </Form.Item>
      <Form.Item name="seqWidth" label={t('numbering.fields.width')}
                 rules={[{ required: true, message: t('numbering.problems.WIDTH_OUT_OF_RANGE') }]}>
        <InputNumber min={MIN_WIDTH} max={MAX_WIDTH} precision={0} />
      </Form.Item>
      {ok && start && pattern && width && (
        <Alert type="info" showIcon title={t('numbering.preview', { example: renderNumber(pattern, width, start, 1) })} />
      )}
    </>
  )
}

function CreateSeriesModal({ open, companyId, fyLabel, onClose }:
  { open: boolean; companyId: number; fyLabel?: string; onClose: () => void }) {
  const { t } = useTranslation()
  const { message } = AntApp.useApp()
  const [form] = Form.useForm()
  const create = useCreateSeries(companyId)
  const branches = useBranches(companyId)
  const scope = Form.useWatch('scope', form) as 'company' | 'branch' | undefined
  const close = () => { create.reset(); onClose() }

  const submit = (v: { docType: DocType; scope: 'company' | 'branch'; branchId?: number; pattern: string; seqWidth: number }) => {
    if (create.isPending) return
    create.mutate(
      { docType: v.docType, branchId: v.scope === 'branch' ? v.branchId : undefined, pattern: v.pattern, seqWidth: v.seqWidth },
      { onSuccess: () => { void message.success(t('numbering.created')); close() } },
    )
  }

  return (
    <Modal open={open} title={t('numbering.newSeries')} okText={t('numbering.save')} cancelText={t('numbering.cancel')}
           confirmLoading={create.isPending} onOk={() => form.submit()} onCancel={close} destroyOnHidden>
      {create.error ? <Alert type="error" showIcon title={t(errorMessageKey(create.error))} style={{ marginBottom: 16 }} /> : null}
      <Form form={form} layout="vertical" onFinish={submit} initialValues={{ scope: 'company', seqWidth: 6 }}>
        <Form.Item name="docType" label={t('numbering.fields.docType')} rules={[{ required: true, message: t('org.validation.required') }]}>
          <Select options={DOC_TYPES.map((d) => ({ value: d, label: t(`numbering.docTypes.${d}`) }))}
                  onChange={(d: DocType) => form.setFieldValue('pattern', `${DEFAULT_PREFIX[d]}-{FY_SHORT}-{SEQ}`)} />
        </Form.Item>
        <Form.Item name="scope" label={t('numbering.fields.scope')}>
          <Radio.Group options={[
            { value: 'company', label: t('numbering.companyWide') },
            { value: 'branch', label: t('numbering.oneBranch') },
          ]} />
        </Form.Item>
        {scope === 'branch' && (
          <Form.Item name="branchId" label={t('numbering.fields.branch')} rules={[{ required: true, message: t('org.validation.required') }]}>
            <Select loading={branches.isFetching}
                    options={(branches.data ?? []).map((b) => ({ value: b.id as number, label: `${b.code} · ${b.name}` }))} />
          </Form.Item>
        )}
        <FormatFields form={form} fyLabel={fyLabel} />
      </Form>
    </Modal>
  )
}

function EditSeriesModal({ series, companyId, fyLabel, onClose }:
  { series: SeriesView | null; companyId: number; fyLabel?: string; onClose: () => void }) {
  const { t } = useTranslation()
  const { message } = AntApp.useApp()
  const [form] = Form.useForm()
  const update = useUpdateSeries(companyId)
  const close = () => { update.reset(); onClose() }
  if (!series) return null

  const submit = (v: { pattern: string; seqWidth: number }) => {
    if (update.isPending) return
    update.mutate(
      { seriesId: series.id as number, body: { pattern: v.pattern, seqWidth: v.seqWidth, version: series.version as number } },
      { onSuccess: () => { void message.success(t('numbering.saved')); close() } },
    )
  }

  return (
    <Modal open title={`${t('numbering.edit')}: ${t(`numbering.docTypes.${series.docType as DocType}`)}`}
           okText={t('numbering.save')} cancelText={t('numbering.cancel')}
           confirmLoading={update.isPending} onOk={() => form.submit()} onCancel={close} destroyOnHidden>
      {update.error ? <Alert type="error" showIcon title={t(errorMessageKey(update.error))} style={{ marginBottom: 16 }} /> : null}
      <Form form={form} layout="vertical" onFinish={submit}
            initialValues={{ pattern: series.pattern, seqWidth: series.seqWidth }}>
        <FormatFields form={form} fyLabel={fyLabel} />
      </Form>
    </Modal>
  )
}