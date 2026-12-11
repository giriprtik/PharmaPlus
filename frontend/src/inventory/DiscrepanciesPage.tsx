import { Button, Input, Select, Space, Table, Typography } from 'antd'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { useInventoryLocations } from './inventoryApi'
import { TransferProblem } from './TransferProblem'
import { useConfirmDiscrepancy, useDiscrepancies, useProposeDiscrepancy, type DiscrepancyView } from './transferApi'

const OPTIONS: Record<string, string[]> = { SHORT: ['FOUND', 'WRITTEN_OFF'], EXCESS: ['ACCEPTED', 'REJECTED'] }
type Resolution = 'FOUND' | 'WRITTEN_OFF' | 'ACCEPTED' | 'REJECTED'

function Actions({ loc, d, onError }: { loc: number; d: DiscrepancyView; onError: (e: unknown) => void }) {
  const { t } = useTranslation()
  const propose = useProposeDiscrepancy(loc)
  const confirm = useConfirmDiscrepancy(loc)
  const [resolution, setResolution] = useState<Resolution>()
  const [note, setNote] = useState('')
  const go = async (f: () => Promise<unknown>) => { onError(undefined); try { await f() } catch (e) { onError(e) } }

  if (d.status === 'OPEN') {
    return (
      <Space>
        <Select<Resolution> aria-label={t('transfers.resolution')} placeholder={t('transfers.resolution')} style={{ width: 170 }}
          value={resolution} onChange={setResolution}
          options={(OPTIONS[d.kind ?? 'SHORT'] ?? []).map((o) => ({ value: o as Resolution, label: t(`transfers.resolutions.${o as Resolution}`) }))} />
        <Input aria-label={t('transfers.note')} placeholder={t('transfers.note')} maxLength={200} value={note} onChange={(e) => setNote(e.target.value)} />
        <Button disabled={!resolution} loading={propose.isPending}
          onClick={() => go(() => propose.mutateAsync({ id: d.id ?? 0, body: { resolution, note, version: d.version ?? 0 } }))}>
          {t('transfers.propose')}
        </Button>
      </Space>)
  }
  if (d.status === 'PROPOSED') {
    return (
      <Space>
        <span>{t(`transfers.resolutions.${d.proposedResolution as Resolution}`)} · {t('transfers.proposedBy', { user: d.proposedBy })}</span>
        <Button type="primary" loading={confirm.isPending}
          onClick={() => go(() => confirm.mutateAsync({ id: d.id ?? 0, version: d.version ?? 0 }))}>{t('transfers.confirm')}</Button>
      </Space>)
  }
  return <span>{t(`transfers.resolutions.${d.proposedResolution as Resolution}`)} · {d.confirmedBy}</span>
}

/** ADR-025 T4: one person proposes, another confirms; stock moves on confirmation. */
export function DiscrepanciesPage() {
  const { t } = useTranslation()
  const locations = useInventoryLocations()
  const [chosen, setChosen] = useState<number>()
  const loc = chosen ?? locations.data?.[0]?.id
  const [show, setShow] = useState<'open' | 'all'>('open')
  const list = useDiscrepancies(loc, show === 'open')
  const [error, setError] = useState<unknown>()

  return (
    <div>
      <Typography.Title level={3}>{t('transfers.discrepanciesTitle')}</Typography.Title>
      <Typography.Paragraph type="secondary">{t('transfers.twoPeople')}</Typography.Paragraph>
      <Space style={{ marginBottom: 12 }}>
        <Select<number> aria-label={t('transfers.location')} style={{ width: 260 }} value={loc} onChange={setChosen}
          options={(locations.data ?? []).map((l) => ({ value: l.id ?? 0, label: `${l.name} · ${l.branchName}` }))} />
        <Select<'open' | 'all'> aria-label={t('transfers.show')} style={{ width: 160 }} value={show} onChange={setShow}
          options={[{ value: 'open', label: t('transfers.openOnly') }, { value: 'all', label: t('transfers.all') }]} />
      </Space>
      <TransferProblem error={error} />
      <Table<DiscrepancyView> rowKey="id" size="small" loading={list.isFetching} pagination={false} dataSource={list.data ?? []}
        columns={[
          { title: t('transfers.columns.docNo'), dataIndex: 'transferDocNo' },
          { title: t('transfers.columns.from'), dataIndex: 'fromLocationName' },
          { title: t('transfers.columns.product'), render: (_: unknown, d) => `${d.productName} · ${d.batchNo}` },
          { title: t('transfers.columns.discrepancy'), render: (_: unknown, d) => t(`transfers.discrepancy.${d.kind as 'SHORT' | 'EXCESS'}`, { qty: d.qty }) },
          { title: '', render: (_: unknown, d) => loc != null && <Actions loc={loc} d={d} onError={setError} /> },
        ]} />
    </div>
  )
}