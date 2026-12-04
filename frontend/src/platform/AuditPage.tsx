import { Alert, Button, DatePicker, Form, Input, Select, Space, Table, Typography, type TableColumnsType } from 'antd'
import dayjs, { type Dayjs } from 'dayjs'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, useSearchParams } from 'react-router'
import { errorMessageKey } from '../api/errorMessage'
import { PageTitle } from '../components/PageTitle'
import { AuditChanges } from './AuditChanges'
import {
  AUDIT_ACTIONS, AUDIT_ENTITIES, type AuditActionName, type AuditEntityType, type AuditEntry, type AuditFilters, useAuditLog,
} from './auditApi'

interface FilterForm {
  dates?: [Dayjs, Dayjs]
  action?: AuditActionName
  entityType?: string
  entityId?: string
}

const isKnownEntity = (type?: string): type is AuditEntityType => !!type && (AUDIT_ENTITIES as readonly string[]).includes(type)

export function AuditPage() {
  const { t } = useTranslation()
  const [form] = Form.useForm<FilterForm>()
  const [params] = useSearchParams()
  const [filters, setFilters] = useState<AuditFilters>(() => ({
    actorId: Number(params.get('actorId')) || undefined,
    entityType: params.get('entityType') ?? undefined,
    entityId: params.get('entityId') ?? undefined,
  }))
  const log = useAuditLog(filters)
  const entries = log.data?.pages.flatMap((p) => p.items ?? []) ?? []

  const apply = (v: FilterForm) => setFilters({
    from: v.dates?.[0].startOf('day').toISOString(),
    to: v.dates?.[1].add(1, 'day').startOf('day').toISOString(),   // the whole last day
    action: v.action,
    entityType: v.entityType,
    entityId: v.entityId?.trim() || undefined,
  })

  const recordLabel = (e: AuditEntry) => {
    const type = isKnownEntity(e.entityType) ? t(`audit.entities.${e.entityType}`) : e.entityType
    if (!e.entityType) return ''
    const text = `${type}${e.entityId ? ` #${e.entityId}` : ''}`
    return e.entityType === 'AppUser' && e.entityId ? <Link to={`/users/${e.entityId}`}>{text}</Link> : text
  }

  const columns: TableColumnsType<AuditEntry> = [
    { title: t('audit.fields.time'), dataIndex: 'occurredAt', width: 190,
      render: (at?: string) => (at ? new Date(at).toLocaleString() : '') },
    { title: t('audit.fields.user'), dataIndex: 'actorName' },
    { title: t('audit.fields.action'), dataIndex: 'action',
      render: (a?: string) => ((AUDIT_ACTIONS as readonly string[]).includes(a ?? '') ? t(`audit.actions.${a as AuditActionName}`) : a) },
    { title: t('audit.fields.record'), key: 'record', render: (_: unknown, e) => recordLabel(e) },
    { title: t('audit.fields.ip'), dataIndex: 'clientIp', render: (ip?: string) => <Typography.Text type="secondary">{ip}</Typography.Text> },
  ]

  return (
    <>
      <PageTitle title={t('audit.title')} />
      <Typography.Paragraph type="secondary">{t('audit.intro')}</Typography.Paragraph>

      <Form form={form} layout="inline" onFinish={apply} style={{ marginBottom: 16, rowGap: 8 }}
            initialValues={{ entityType: filters.entityType, entityId: filters.entityId }}>
        <Form.Item name="dates" label={t('audit.filters.dates')}>
          <DatePicker.RangePicker disabledDate={(d) => d.isAfter(dayjs(), 'day')} />
        </Form.Item>
        <Form.Item name="action" label={t('audit.filters.action')}>
          <Select allowClear showSearch optionFilterProp="label" placeholder={t('audit.filters.any')} style={{ width: 230 }}
                  options={AUDIT_ACTIONS.map((a) => ({ value: a, label: t(`audit.actions.${a}`) }))} />
        </Form.Item>
        <Form.Item name="entityType" label={t('audit.filters.recordType')}>
          <Select allowClear placeholder={t('audit.filters.any')} style={{ width: 180 }}
                  options={AUDIT_ENTITIES.map((e) => ({ value: e, label: t(`audit.entities.${e}`) }))} />
        </Form.Item>
        <Form.Item name="entityId" label={t('audit.filters.recordId')}>
          <Input allowClear maxLength={64} style={{ width: 120 }} />
        </Form.Item>
        <Space>
          <Button type="primary" htmlType="submit">{t('audit.filters.search')}</Button>
          <Button onClick={() => { form.resetFields(); setFilters({}) }}>{t('audit.filters.clear')}</Button>
        </Space>
      </Form>

      {log.isError && <Alert type="error" showIcon title={t(errorMessageKey(log.error))} style={{ marginBottom: 16 }} />}
      <Table<AuditEntry>
        rowKey="id" size="small" columns={columns} dataSource={entries} loading={log.isPending} pagination={false}
        expandable={{ expandedRowRender: (e) => <AuditChanges entry={e} /> }}
      />
      {log.hasNextPage && (
        <div style={{ textAlign: 'center', marginTop: 16 }}>
          <Button loading={log.isFetchingNextPage} onClick={() => void log.fetchNextPage()}>{t('audit.loadMore')}</Button>
        </div>
      )}
    </>
  )
}