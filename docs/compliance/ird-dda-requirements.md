# IRD and DDA requirements (living document)

✅ confirmed from a primary document in `docs/compliance/sources/` · ⚠️ needs confirmation · ❌ unverified.
**Never build on ❌ items.**

## Sources (in `docs/compliance/sources/`)
- EBP: Electronic Billing Procedure 2074, 4th amendment (2076/09/09). Check IRD for later amendments.
- CBMS-API: CBMS API Documentation, updated 2079 Ashoj 28.
- SCHED-NOTICE: IRD notice on VAT Rules Schedules 5/5B/6 amendment (26th amendment): HS code.
- CBMS-20CR: IRO Galchhi notice 2083/01/03 (IRD decision 2082/12/27): CBMS threshold.
- DDA-NARC: DDA list of narcotic & psychotropic drugs and format of their record.

## IRD: product (software) obligations
| Requirement | Status | Source |
| --- | --- | --- |
| Producer certifies the software (Annex 1) and lists it with IRD; customers get a permit from their tax office (Annex 3); all branches use the same software | ✅ | EBP §3–4 |
| "Software" means the software **version**: confirm whether each release must be re-listed | ⚠️ | EBP §2क |
| SQL database | ✅ | EBP §6क |
| Entered data can never be deleted; corrections end the old record and create a new one; **corrected-records report** | ✅ | EBP §6ख, §6ट |
| Log archive enabled; backup and recovery | ✅ (how IRD tests it on Express: ⚠️ ask) | EBP §6ग |
| Every record: entry date, time, validity, user | ✅ | EBP §6घ |
| Bill master table/view with Annex 5 fields, sequential numbers per fiscal year, viewable/printable | ✅ | EBP §6ङ, Annex 5 |
| Print once; reprints say "प्रतिलिपि"/"Copy of Original" with the print count; reprint data stored | ✅ | EBP §6च |
| Cancellation allowed with a reason; master updated (inactive); cancelled-bills report | ✅ | EBP §6ज |
| Invoice and sales-book formats per Annex 6 (Tax Invoice / Abbreviated Tax Invoice / Invoice) | ✅ | EBP §6झ, Annex 6 |
| HS code (first 4 digits) for goods with serial/model/brand | ✅ | SCHED-NOTICE |
| Per-user audit trail / activity log, viewable and printable in the app | ✅ | EBP §6ञ |
| Export any table to Excel, XML and PDF from the app | ✅ | EBP §6ठ |
| Authorised user can back up database and log archive from the app | ✅ | EBP §6ड |
| User manual (Nepali or English) + in-app help | ✅ | EBP §6ढ |
| CBMS via web API | ✅ | EBP §6ण |
| E-payment 10%-of-VAT consumer refund data to payment provider (Annex 8) | ✅ | EBP §6त–थ, Annex 8 |
| Abbreviated tax invoice value limit | ❌ | Need VAT Rules, Rule 17 |
| VAT status of medicines (exempt?) | ❌ | Ask accountant / VAT Act Schedule 1 |

## IRD: hosting and operations
| Requirement | Status | Source |
| --- | --- | --- |
| Cloud data sent to CBMS at the time of issue | ✅ | EBP §4ङ, §8ग |
| Rented server: operator registered in Nepal; server in Nepal (IRD informed); IRD access; **data per taxpayer stored separately (multi-tenancy, no mixing)**; Annex 7 three-way agreement filed with IRD | ✅ | EBP §7ख |
| Billing by other means (manual) only with the tax office's **prior approval** | ✅ | EBP §8ख |
| Backup of each fiscal year's database and log, kept for the record-retention period | ✅ | EBP §8घ |
| CBMS mandatory above **NPR 20 crore** turnover (except banks/FIs) | ✅ | CBMS-20CR |
| NPR 10 crore threshold from FY 2083/84 budget | ❌ | No document yet |

## IRD: CBMS API
| Item | Detail | Source |
| --- | --- | --- |
| Bill | `POST https://cbapi.ird.gov.np/api/bill`, fields per CBMS-API §1 | ✅ CBMS-API |
| Credit note | `POST .../api/billreturn` + `ref_invoice_number`, `credit_note_number`, `credit_note_date`, `reason_for_return` | ✅ CBMS-API |
| Auth | taxpayer portal `username`/`password` in the body → store encrypted per company | ✅ CBMS-API |
| Formats | `fiscal_year` "2073.074"; dates BS "2074.07.06"; amounts double; `isrealtime`, `datetimeClient` | ✅ CBMS-API |
| Codes | 200 ok · 100 credentials · 101 bill exists / return: bill missing · 102 save error · 103 unknown · 104 invalid · 105 original bill missing | ✅ CBMS-API |
| Design | Retry-safe (101 on bill retry = success); credit notes after their bill; BigDecimal → double only at the edge | — |

## DDA: narcotic and psychotropic records
| Requirement | Status | Source |
| --- | --- | --- |
| Retailer record: header Generic Name, Manufacturer, Trade Name; columns Date · Batch No. + Mfg & Exp Date · Qty Received · Supplier's Name · Patient's Name · Quantity Dispensed · Prescribed By · Name & Sig. of Recipient · Dispenser's Name & Sig. · Qty in Stock · Remarks | ✅ | DDA-NARC |
| Importer & wholesale record: Date · Invoice No. · Batch No. + Mfg & Exp Date · Qty Received · Supplier's Name and Address · Sold to · Quantity · Date · Invoice No. · Received By · Qty in Stock · Remarks | ✅ | DDA-NARC |
| Signatures → printed register in the official layout | ✅ | DDA-NARC |
| The drug list changes by gazette (this PDF predates Tramadol/Tapentadol, 2081) → narcotic flag is admin data | ✅ | DDA-NARC + DDA Drug Bulletin |