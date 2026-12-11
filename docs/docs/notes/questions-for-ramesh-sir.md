## Q-CAL-1: Check the Nepali calendar data (≈ 30 minutes, needed before go-live)

**Why it matters.** PharmaPlus converts dates between BS and AD using a table of month lengths. Month lengths are
decided each year by the Nepal Panchanga Nirnayak Samiti — there is no formula. A wrong month length shifts every
date after it, which means a wrong fiscal-year start and wrong IRD invoice numbering. The software refuses to
convert dates outside the table rather than guess.

**Where the data came from.** Our team's adbs library (`dhiraj-var/adbs`), cross-checked against three independent
open-source Nepali date libraries (checked 2026-12-03):
- 2070–2083: all four sources agree.
- **2082: one of the three external libraries differs** (Asar 31 / Shrawan 32). adbs and the other two have
  Asar 32 / Shrawan 31, which makes **1 Shrawan 2082 = 17 July 2025**. Please confirm this especially (FY 2082/83 start).
- 2084–2090: **projections only.** We use adbs's projection so all our systems agree, but the libraries disagree
  with each other, including New Year dates (e.g. 1 Baisakh 2085: adbs says 13 Apr 2028, others say 14 Apr).
  These must be replaced with official data as each year is published.

**What to check.** Using the official printed calendar (or the Panchanga Samiti / MoHA published calendar),
for each year: (1) the AD date of 1 Baisakh, (2) the number of days in each month. Tick the last column.
If anything differs, write the correct value in the row — we will fix it with a migration.

| BS year | 1 Baisakh (AD) | Bai | Jes | Asa | Shr | Bha | Asw | Kar | Man | Pou | Mag | Fal | Cha | Days | 1 Shrawan (AD, FY start) | Status | Checked ✓ |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| 2070 | 2013-04-14 (Sun) | 31 | 31 | 31 | 32 | 31 | 31 | 29 | 30 | 30 | 29 | 30 | 30 | 365 | 2013-07-16 | sources agree | ☐ |
| 2071 | 2014-04-14 (Mon) | 31 | 31 | 32 | 31 | 31 | 31 | 30 | 29 | 30 | 29 | 30 | 30 | 365 | 2014-07-17 | sources agree | ☐ |
| 2072 | 2015-04-14 (Tue) | 31 | 32 | 31 | 32 | 31 | 30 | 30 | 29 | 30 | 29 | 30 | 30 | 365 | 2015-07-17 | sources agree | ☐ |
| 2073 | 2016-04-13 (Wed) | 31 | 32 | 31 | 32 | 31 | 30 | 30 | 30 | 29 | 29 | 30 | 31 | 366 | 2016-07-16 | sources agree | ☐ |
| 2074 | 2017-04-14 (Fri) | 31 | 31 | 31 | 32 | 31 | 31 | 30 | 29 | 30 | 29 | 30 | 30 | 365 | 2017-07-16 | sources agree | ☐ |
| 2075 | 2018-04-14 (Sat) | 31 | 31 | 32 | 31 | 31 | 31 | 30 | 29 | 30 | 29 | 30 | 30 | 365 | 2018-07-17 | sources agree | ☐ |
| 2076 | 2019-04-14 (Sun) | 31 | 32 | 31 | 32 | 31 | 30 | 30 | 30 | 29 | 29 | 30 | 30 | 365 | 2019-07-17 | sources agree | ☐ |
| 2077 | 2020-04-13 (Mon) | 31 | 32 | 31 | 32 | 31 | 30 | 30 | 30 | 29 | 30 | 29 | 31 | 366 | 2020-07-16 | sources agree | ☐ |
| 2078 | 2021-04-14 (Wed) | 31 | 31 | 31 | 32 | 31 | 31 | 30 | 29 | 30 | 29 | 30 | 30 | 365 | 2021-07-16 | sources agree | ☐ |
| 2079 | 2022-04-14 (Thu) | 31 | 31 | 32 | 31 | 31 | 31 | 30 | 29 | 30 | 29 | 30 | 30 | 365 | 2022-07-17 | sources agree | ☐ |
| 2080 | 2023-04-14 (Fri) | 31 | 32 | 31 | 32 | 31 | 30 | 30 | 30 | 29 | 29 | 30 | 30 | 365 | 2023-07-17 | sources agree | ☐ |
| 2081 | 2024-04-13 (Sat) | 31 | 32 | 31 | 32 | 31 | 30 | 30 | 30 | 29 | 30 | 29 | 31 | 366 | 2024-07-16 | sources agree | ☐ |
| **2082** | 2025-04-14 (Mon) | 31 | 31 | **32** | **31** | 31 | 31 | 30 | 29 | 30 | 29 | 30 | 30 | 365 | **2025-07-17** | sources agree (1 of 3 differs) | ☐ |
| 2083 | 2026-04-14 (Tue) | 31 | 31 | 32 | 31 | 31 | 31 | 30 | 29 | 30 | 29 | 30 | 30 | 365 | 2026-07-17 | sources agree | ☐ |
| 2084 | 2027-04-14 (Wed) | 31 | 31 | 32 | 31 | 31 | 30 | 30 | 30 | 29 | 30 | 30 | 30 | 365 | 2027-07-17 | projected | ☐ |
| 2085 | 2028-04-13 (Thu) | 31 | 32 | 31 | 32 | 30 | 31 | 30 | 30 | 29 | 30 | 30 | 30 | 366 | 2028-07-16 | projected | ☐ |
| 2086 | 2029-04-14 (Sat) | 30 | 32 | 31 | 32 | 31 | 30 | 30 | 30 | 29 | 30 | 30 | 30 | 365 | 2029-07-16 | projected | ☐ |
| 2087 | 2030-04-14 (Sun) | 31 | 31 | 32 | 31 | 31 | 31 | 30 | 30 | 29 | 30 | 30 | 30 | 366 | 2030-07-17 | projected | ☐ |
| 2088 | 2031-04-15 (Tue) | 30 | 31 | 32 | 32 | 30 | 31 | 30 | 30 | 29 | 30 | 30 | 30 | 365 | 2031-07-17 | projected | ☐ |
| 2089 | 2032-04-14 (Wed) | 30 | 32 | 31 | 32 | 31 | 30 | 30 | 30 | 29 | 30 | 30 | 30 | 365 | 2032-07-16 | projected | ☐ |
| 2090 | 2033-04-14 (Thu) | 30 | 32 | 31 | 32 | 31 | 30 | 30 | 30 | 29 | 30 | 30 | 30 | 365 | 2033-07-16 | projected | ☐ |

**After checking:** we mark checked years `OFFICIAL` with a new migration. Projected years stay `PROJECTED`
until the Samiti publishes them; the screens will show a warning for dates in projected years.

## Q-CAL-2: Yearly calendar check — who does it?
PharmaPlus warns admins automatically, starting 30 days before each Nepali New Year (adjustable), if the coming
year's month lengths haven't been confirmed against the official calendar. It shows a red alert if the coming year's
data is missing entirely (billing would stop on New Year's day). An admin confirms the year in the system after
checking it against the printed calendar; the confirmation is recorded (who and when).
- Who should do this check each year at the client — owner, accountant, or our support team?
- If the printed calendar differs from what the system shows, the fix is done by our support team. Agreed?

## Q-CAL-3: How far back do we need dates?
The table starts at BS 2070 (April 2013). If old records (e.g. opening stock, past invoices) from before 2070 will
be imported, we need to extend the table back. How far?

## Q-CAL-4: One calendar source for all our systems
PharmaPlus now uses the same data as our adbs library. When you confirm or correct a year, both must be updated
together (adbs CSV + a PharmaPlus migration). Who owns keeping them in step?

## Q-NUM-1: Invoice number format and series
1. Should each branch print its own invoice series (e.g. `THM-82/83-000001`), or one series for the whole company?
2. Credit notes (sales returns): their own series (our default), or the same series as invoices?
3. Preferred format: `SI-82/83-000001`, `2082/83/SI/0001`, or something the current software uses?
4. Is a 6-digit sequence enough per fiscal year per series (999,999 documents)?

## Q-CAT: Products
1. **VAT:** which item groups are VAT-exempt (medicines?) and which 13% (cosmetics, supplements, devices, baby food, diapers)?
   Per-product category enough, or tied to DDA registration?
2. **Controlled medicines:** which classes (narcotic, psychotropic, …) and what each requires (register, prescription kept)?
3. **Loose sales:** may strips be cut and single tablets sold at every client, or is that per client?
4. **Kinds and tracking:** which item kinds do clients stock, and which items have no expiry date (we track batch for all)?
## Q-INV: Stock
1. **Near expiry:** how many months before expiry should stock be flagged (default 3)? Does it differ by product kind?
2. **Batch numbers:** do non-medicine items (bandages, diapers) carry supplier batch numbers on bills, or is an automatic
   number fine?
3. **Opening stock:** will each client's opening stock come as a printed list, an Excel file, or from their old software?
4. **Expiry meaning:** "EXP 06/2027" — usable until 30 June 2027 (our default), or until the start of June?
   Some pharmacies stop selling a month before; should that be a rule or just the near-expiry warning?

   The MRP rules: must the selling price stay at or below MRP, and are there cases where it can go above?
Is VAT on free goods really nil? Some suppliers invoice it.
The paisa rounding rule on bills.
Whether one supplier invoice may be split across several GRNs, which would affect the uniqueness rule.

MRP rules for selling prices;
VAT on free goods;
paisa rounding on bills;
one supplier invoice split across several GRNs;
suppliers without a PAN.

Is MRP always VAT-inclusive for taxable items?
When must an invoice show the buyer's name and PAN (an amount threshold?), and are abbreviated invoices allowed for walk-ins?
Is real-time CBMS/IRD reporting required for this business?
Rounding the bill total to the nearest rupee?
Who may approve discount overrides, and is there a per-day cap?

Nepal's billing rules decide the exact wording ("Tax Invoice" or "Invoice" / "Abbreviated Tax Invoice"), the amount above which the buyer's PAN is mandatory, and the required fields. I'll build the layout with every field we hold and a heading driven by settings, and log these as questions to confirm against current IRD rules. They won't be hard-coded from memory.
Does the shop use 80 mm thermal or A5 printers?

- **Q-SAL 6** — A supervisor approval is bound to the cart (`SALE:<clientRef>`), not to the amount. If the cashier
  raises the discount after approval, the same approval still covers it. Should the approval carry the approved
  percentage (refuse anything higher)?
- **Q-SAL 7** — Printed invoice: please confirm against the current IRD billing rules — the heading ("Tax Invoice" /
  "Invoice" / abbreviated), mandatory fields, the amount above which the buyer's PAN is required, and whether reprints
  must show the issuer details as they were on the invoice date. Today: "INVOICE", every field we hold, "COPY n" on reprints.
- **Q-SAL 8** — Counter printers: 80 mm thermal, A5, or both (per location)?

## Sales (Step 11, ADR-023)

- **Q-SAL 1** — MRP includes VAT: for STANDARD products we take VAT out of the price, vat = round2(net × r ÷ (100 + r)), and store the rate on the invoice. Is that how the shop's MRPs are printed and taxed?
- **Q-SAL 2** *(draft)* — The cashier discount limit defaults to 5 % (`sales.discount.max-without-override-percent`); above it a supervisor must approve. Is 5 % right, and should it differ per branch or per product category?
- **Q-SAL 3** — Does the business need real-time invoice sync with IRD (CBMS)? If so, from when, and does it apply to every branch?
- **Q-SAL 4** — Bill rounding: should totals round (e.g. to the nearest rupee) on the invoice, and if so how is the rounding shown?
- **Q-SAL 5** *(draft)* — Prescription items: we require prescriber name and NMC number for every Rx line. Should that apply to all prescription medicines, or only to controlled ones (psychotropic / narcotic), and must a prescription copy be kept?
- **Q-SAL 6** — A supervisor approval is bound to the cart, not the amount. If the cashier raises the discount after approval, it still passes. Should the approval carry the approved percentage?
- **Q-SAL 7** — Printed invoice vs current IRD billing rules: heading ("Tax Invoice" / "Invoice" / abbreviated), mandatory fields, the amount above which the buyer's PAN is required, and whether reprints must show issuer details as of the invoice date. Today: "INVOICE", every field we hold, "COPY n" on reprints.
- **Q-SAL 8** — Counter printers: 80 mm thermal, A5, or both (per location)?

## Returns (Step 12, ADR-024)
- **Q-RET 1** — Is 7 days the right return window, and should prescription items have a different one?
- **Q-RET 2** — Are any items never returnable even with approval (cold-chain, opened controlled drugs)?
- **Q-RET 3** — Supplier returns: do suppliers usually give credit, replace the goods, or refuse expired stock (then it is a write-off)?
- **Q-RET 4** — Items sold at a 100 % discount: should a zero-value return be allowed just to bring the stock back? Today it is refused (`NOTHING_TO_REFUND`).

## Transfers (Step 13, ADR-025)
- **Q-TRF 1** — Between branches, should the receiving branch's manager approve before stock is dispatched?
- **Q-TRF 2** — How many days may stock sit in transit before it is flagged?
- **Q-TRF 3** — May any branch ask any other for stock, or only the warehouse / head office?