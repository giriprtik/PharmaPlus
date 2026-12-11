import { useTranslation } from 'react-i18next'
import { money, nepalTime, type CreditNotePrintView } from './salesApi'
import './print.css'

/** 80 mm credit note (ADR-024 R5); same layout rules as the invoice (Q-SAL 7). */
export function CreditNotePrint({ view }: { view: CreditNotePrintView }) {
  const { t } = useTranslation()
  const cn = view.creditNote
  if (!cn) return null
  const s = view.seller
  return (
    <div className="pp-print-area" data-testid="credit-note-print">
      <div className="center">
        <strong>{s?.legalName || s?.companyName}</strong><br />
        {s?.branchName}{s?.branchAddress ? `, ${s.branchAddress}` : ''}<br />
        {t('sales.print.pan')}: {s?.panVatNo}
      </div>
      <h1>{t('sales.creditNote.printTitle')}</h1>
      {!view.original && <div className="copy">{t('sales.print.copy', { n: view.copyNo })}</div>}
      <div>{t('sales.creditNote.no')}: {cn.docNo}</div>
      <div>{t('sales.print.date')}: {view.returnDateBs} BS ({cn.returnDate}) {nepalTime(cn.issuedAt)}</div>
      <div>{t('sales.creditNote.against')}: {cn.invoiceDocNo}</div>
      <div>{t('sales.returns.reason')}: {cn.reason}</div>
      <div className="rule" />
      <table><tbody>
        {(cn.lines ?? []).map((l) => (
          <tr key={l.lineNo}>
            <td>{l.productName}<br /><span className="small">{l.qty} {l.packName} · {l.batchNo}</span></td>
            <td className="r">{money(l.netAmount)}</td>
          </tr>))}
      </tbody></table>
      <div className="rule" />
      <table><tbody>
        <tr><td>{t('sales.pos.totals.vat')}</td><td className="r">{money(cn.totals?.vat)}</td></tr>
        <tr><td><strong>{t('sales.returns.refundTotal')}</strong></td><td className="r"><strong>{money(cn.totals?.total)}</strong></td></tr>
        {(cn.refunds ?? []).map((x, i) => (
          <tr key={i}><td>{t(`sales.payment.methods.${(x.method ?? 'CASH') as 'CASH' | 'CARD' | 'QR'}`)}</td><td className="r">{money(x.amount)}</td></tr>))}
      </tbody></table>
      <div className="small">{view.amountInWords}</div>
      <div className="rule" />
      <div className="small">{t('sales.print.cashier')}: {cn.cashier} · {t('sales.print.printedBy', { user: view.printedBy })}</div>
    </div>
  )
}