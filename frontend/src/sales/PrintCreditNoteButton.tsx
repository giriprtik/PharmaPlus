import { Button, Typography } from 'antd'
import { useEffect, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { errorMessageKey } from '../api/errorMessage'
import { CreditNotePrint } from './CreditNotePrint'
import { usePrintCreditNote, type CreditNotePrintView } from './salesApi'

export function PrintCreditNoteButton({ locationId, returnId }: { locationId: number; returnId: number }) {
  const { t } = useTranslation()
  const print = usePrintCreditNote(locationId)
  const [view, setView] = useState<CreditNotePrintView>()

  useEffect(() => {
    if (view) window.print()
  }, [view])

  async function onPrint() {
    try {
      setView(await print.mutateAsync(returnId))
    } catch {
      // shown below
    }
  }

  return (
    <>
      <Button type="primary" loading={print.isPending} onClick={onPrint}>{t('sales.print.button')}</Button>
      {print.error != null && <Typography.Text type="danger">{t(errorMessageKey(print.error))}</Typography.Text>}
      {view && <CreditNotePrint view={view} />}
    </>
  )
}