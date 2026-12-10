# Research summary

December 2026.

## Approach

- Personal sideloaded build, so the app reads the SMS inbox directly (`READ_SMS`, `RECEIVE_SMS`). Bank-app notifications are a second channel (needed for Al Hilal).
- Card data comes only from kredit.ae (167 cards, scraped from its sitemap) and is checked against each bank's own page or T&C. Where they differ, the bank wins. Scraped data is stored encrypted only.
- Every reward rule is data with an effective date, because banks change rates often. ADCB 365 changed 5 of 7 category rates on 1 July 2026.
- No server. Encrypted local database.

## How UAE cashback rules work

- **Minimum-spend cliffs:** ADCB 365 pays 0% below AED 5,000 a month. HSBC Live+ drops to 0.5% below AED 3,000.
- **Caps:** overall caps (ADCB 365: AED 1,000) and per-category caps (often AED 200, which a 5% rate uses up at AED 4,000 of spend).
- **Credit limit:** FAB and Emirates Islamic only pay on spend within the credit limit. Wio caps cashback at 1% of the limit.
- **Categories:** set by the merchant's MCC, not its name.
- **Exclusions and low rates:** bill payments, school fees, government, utilities, rent and charity often earn 0% to 0.5%.
- **Fees:** foreign transaction fees (2.5% to 3%) exceed international cashback. Monthly interest of about 3.7% wipes out cashback if the balance is carried.

## Bank alert formats

| Bank | Channel | Notes |
| --- | --- | --- |
| FAB | SMS | Multi-line; no payment SMS; Google temporary holds must be ignored |
| ADCB | SMS | Foreign spends in the original currency only |
| Emirates NBD | SMS | No date in purchase SMS; "Payment ... to MERCHANT" is a purchase |
| RAKBANK | SMS | Day and month only; balance shared across cards |
| Al Hilal | Notification | No card number; dot as thousands separator |

Foreign-currency amounts are converted to AED from the change in available limit, then corrected from the statement.

- Cashback resets every calendar month for the user's cards.

## Features

My cards, card catalog browser, which-card advice, month tracker (spend to unlock, earned, cap left), monthly plan optimizer, auto-capture, offers from SMS, bills (amount to pay and amount left after payments), statement-date alert to keep reported credit utilization low, manual entry for every field, widget and encrypted backup.

## Battery

Event-driven only: SMS broadcast receiver and a filtered notification listener. One daily background job. No foreground service, polling, wake locks or continuous location.
