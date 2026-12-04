import { Descriptions, Table, Typography } from 'antd'
import { useTranslation } from 'react-i18next'
import type { AuditEntry } from './auditApi'

type Row = { field: string; before: unknown; after: unknown; changed: boolean }

const show = (value: unknown) =>
  value === undefined ? '' : value === null ? '—' : typeof value === 'string' ? value : JSON.stringify(value)

/** Field-by-field before/after; changed fields are highlighted. */
export function AuditChanges({ entry }: { entry: AuditEntry }) {
  const { t } = useTranslation()
  const before = (entry.before ?? {}) as Record<string, unknown>
  const after = (entry.after ?? {}) as Record<string, unknown>
  const rows: Row[] = [...new Set([...Object.keys(before), ...Object.keys(after)])].map((field) => ({
    field,
    before: before[field],
    after: after[field],
    changed: JSON.stringify(before[field]) !== JSON.stringify(after[field]),
  }))

  return (
    <>
      {rows.length === 0
        ? <Typography.Text type="secondary">{t('audit.noChanges')}</Typography.Text>
        : (
          <Table<Row> size="small" rowKey="field" pagination={false} dataSource={rows} columns={[
            { title: t('audit.fields.field'), dataIndex: 'field' },
            { title: t('audit.fields.before'), key: 'before', render: (_, r) => show(r.before) },
            {
              title: t('audit.fields.after'), key: 'after',
              render: (_, r) => (r.changed && Object.keys(before).length > 0
                ? <Typography.Text mark>{show(r.after)}</Typography.Text>
                : show(r.after)),
            },
          ]} />
        )}
      <Descriptions size="small" column={1} style={{ marginTop: 12 }} items={[
        ...(entry.reason ? [{ key: 'reason', label: t('audit.fields.reason'), children: entry.reason }] : []),
        ...(entry.correlationId ? [{ key: 'request', label: t('audit.fields.request'), children: <Typography.Text code>{entry.correlationId}</Typography.Text> }] : []),
      ]} />
    </>
  )
}