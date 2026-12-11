import { Button, Typography } from 'antd'
import { useEffect, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { errorMessageKey } from '../api/errorMessage'
import { InvoicePrint } from './InvoicePrint'
import { usePrintInvoice, type PrintView } from './salesApi'

/** Records the print on the server, renders the printout (hidden on screen), then opens the print dialog. */
export function PrintButton({ locationId, invoiceId, primary }: { locationId: number; invoiceId: number; primary?: boolean }) {
  const { t } = useTranslation()
  const printInvoice = usePrintInvoice(locationId)
  const [view, setView] = useState<PrintView>()

  useEffect(() => {
    if (view) window.print()
  }, [view])

  async function onPrint() {
    try {
      setView(await printInvoice.mutateAsync(invoiceId))
    } catch {
      // shown below from printInvoice.error
    }
  }

  return (
    <>
      <Button type={primary ? 'primary' : 'default'} loading={printInvoice.isPending} onClick={onPrint}>
        {t('sales.print.button')}
      </Button>
      {printInvoice.error != null && <Typography.Text type="danger">{t(errorMessageKey(printInvoice.error))}</Typography.Text>}
      {view && <InvoicePrint view={view} />}
    </>
  )
}