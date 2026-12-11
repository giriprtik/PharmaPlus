import { useTranslation } from 'react-i18next'
import { money, nepalTime, type PrintView } from './salesApi'
import './print.css'

/** The 80 mm printout. Heading and mandatory fields to confirm against current IRD rules (Q-SAL 7). */
export function InvoicePrint({ view }: { view: PrintView }) {
  const { t } = useTranslation()
  const inv = view.invoice
  if (!inv) return null
  const s = inv.seller
  const tt = inv.totals
  return (
    <div className="pp-print-area" data-testid="invoice-print">
      <div className="center">
        <strong>{s?.legalName || s?.companyName}</strong><br />
        {s?.branchName}{s?.branchAddress ? `, ${s.branchAddress}` : s?.companyAddress ? `, ${s.companyAddress}` : ''}<br />
        {(s?.branchPhone || s?.companyPhone) && <>{t('sales.print.phone')}: {s?.branchPhone || s?.companyPhone}<br /></>}
        {t('sales.print.pan')}: {s?.panVatNo}
      </div>
      <h1>{t('sales.print.title')}</h1>
      {!view.original && <div className="copy">{t('sales.print.copy', { n: view.copyNo })}</div>}
      <div>{t('sales.print.invoiceNo')}: {inv.docNo}</div>
      <div>{t('sales.print.date')}: {inv.invoiceDateBs} BS ({inv.invoiceDate}) {nepalTime(inv.issuedAt)}</div>
      {inv.customerName && <div>{t('sales.print.customer')}: {inv.customerName}</div>}
      {inv.customerPan && <div>{t('sales.print.customerPan')}: {inv.customerPan}</div>}
      {inv.prescriberName && <div>{t('sales.print.prescriber')}: {inv.prescriberName} ({inv.prescriberNmcNo})</div>}
      {inv.patientName && <div>{t('sales.print.patient')}: {inv.patientName}</div>}
      <div className="rule" />
      <table>
        <tbody>
          {(inv.lines ?? []).map((l) => (
            <tr key={l.lineNo}>
              <td>
                {l.productName}{l.prescriptionRequired ? ' (Rx)' : ''}<br />
                <span className="small">{l.qty} {l.packName} × {money(l.unitPrice)} · {l.batchNo} {l.expiryDate ?? ''}
                  {(l.discountAmount ?? 0) > 0 ? ` · −${money(l.discountAmount)}` : ''}</span>
              </td>
              <td className="r">{money(l.netAmount)}</td>
            </tr>
          ))}
        </tbody>
      </table>
      <div className="rule" />
      <table>
        <tbody>
          <tr><td>{t('sales.pos.totals.gross')}</td><td className="r">{money(tt?.gross)}</td></tr>
          {(tt?.discount ?? 0) > 0 && <tr><td>{t('sales.pos.totals.discount')}</td><td className="r">−{money(tt?.discount)}</td></tr>}
          <tr><td>{t('sales.pos.totals.taxable')}</td><td className="r">{money(tt?.taxable)}</td></tr>
          <tr><td>{t('sales.pos.totals.exempt')}</td><td className="r">{money(tt?.exempt)}</td></tr>
          <tr><td>{t('sales.print.vat', { rate: inv.vatRatePercent })}</td><td className="r">{money(tt?.vat)}</td></tr>
          <tr><td><strong>{t('sales.pos.totals.total')}</strong></td><td className="r"><strong>{money(tt?.total)}</strong></td></tr>
        </tbody>
      </table>
      <div className="small">{inv.amountInWords}</div>
      <div className="rule" />
      <table>
        <tbody>
          {(inv.payments ?? []).map((p, i) => (
            <tr key={i}><td>{t(`sales.payment.methods.${(p.method ?? 'CASH') as 'CASH' | 'CARD' | 'QR'}`)}{p.reference ? ` (${p.reference})` : ''}</td>
              <td className="r">{money(p.amount)}</td></tr>
          ))}
          <tr><td>{t('sales.payment.change')}</td><td className="r">{money(inv.change)}</td></tr>
        </tbody>
      </table>
      <div className="rule" />
      <div className="small">{t('sales.print.cashier')}: {inv.cashier} · {t('sales.print.printedBy', { user: view.printedBy })}</div>
      <div className="center">{t('sales.print.thanks')}</div>
    </div>
  )
}