# Build prompt: Personal UAE credit card cashback maximizer (Android)

You are building a native Android app for one user in the UAE. The app's goal is to earn the maximum possible cashback across all of the user's credit cards every month. It does this by telling the user which card to use for each purchase, tracking cashback earned and cap remaining on each card, capturing spend automatically from bank SMS and notifications, and managing bills.

Read this whole document before writing code. Build in the phase order at the end. Each phase must compile, pass its tests and be usable before the next begins.

---

## 1. Hard constraints

1. **Personal, sideloaded app.** Distributed as an APK, never on Google Play. Any Android permission is allowed, including `READ_SMS`, `RECEIVE_SMS` and notification listener access. Ignore Play Store policy.
2. **Offline and private.** All user data stays on the device. There is no backend, no analytics, no crash reporting and no ads. The only network call is an optional download of the card catalog file (section 5.1). SMS text and transactions never leave the phone.
3. **Low battery use is a requirement, not a nice-to-have.** Follow section 3 exactly.
4. **Native Kotlin only.** No Flutter, React Native or KMP UI.
5. **Min SDK 26, target SDK 35 (or the latest stable).** Test on Android 13, 14 and 15.
6. **Currency is AED.** Format amounts as `AED 1,234.50`. Dates use `dd MMM yyyy`. Time zone is Asia/Dubai.
7. **Single user, single device.** No accounts or login. Biometric or device-credential app lock is required.

---

## 2. Tech stack

| Layer | Choice |
| --- | --- |
| Language | Kotlin 2.x, coroutines and Flow |
| UI | Jetpack Compose, Material 3, dynamic colour, dark mode |
| Navigation | Navigation Compose |
| DI | Hilt |
| Database | Room with SQLCipher (`net.zetetic:sqlcipher-android`), key stored in Android Keystore |
| Settings | DataStore (Preferences) |
| Background | WorkManager only, used sparingly (section 3) |
| Widget | Jetpack Glance |
| Serialization | kotlinx.serialization |
| Networking | OkHttp only, used for the catalog download |
| Testing | JUnit 5, Turbine, Robolectric for receivers, Compose UI tests |
| Build | Gradle Kotlin DSL, version catalog, R8 enabled for release |

Module layout:

- `:app`: UI, DI wiring, Android entry points
- `:core:engine`: **pure Kotlin, no Android imports.** Cashback engine, optimizer, bill math. Fully unit tested.
- `:core:parser`: **pure Kotlin.** SMS and notification parsing from the template file. Fully unit tested.
- `:core:data`: Room entities, DAOs, repositories, catalog loader
- `:core:capture`: SMS receiver, inbox scanner, notification listener

---

## 3. Battery rules (mandatory)

1. **Event-driven capture, no polling.**
    - New SMS: a manifest-registered `BroadcastReceiver` for `android.provider.Telephony.SMS_RECEIVED`. It parses inside `goAsync()` and finishes in under a second. No service is started.
    - Bank-app notifications: `NotificationListenerService`. In `onNotificationPosted`, return immediately unless the package is in the user's bank-package allowlist. Never process other apps' notifications.
2. **No foreground service, no wake locks, no exact alarms for capture.** Do not keep any service running.
3. **Inbox scan only when needed.** Run the full SMS inbox scan once at onboarding and when the user taps "Rescan". The only other scan is a catch-up scan of SMS newer than the last processed timestamp. It runs inside the daily WorkManager job and when the app opens.
4. **One periodic job, at most once a day.** A single `PeriodicWorkRequest` (24 h, flex 4 h, constraints `requiresBatteryNotLow`) does all of the following: the SMS catch-up scan, expiry of offers, scheduling of the day's reminders, and a weekly catalog refresh (only on unmetered network).
5. **Reminders** use `AlarmManager.setAndAllowWhileIdle` (inexact) or WorkManager one-time work at the reminder time. Never use `setExactAndAllowWhileIdle`.
6. **No location by default.** The location-hint feature (section 8, v2) is off unless the user enables it. When enabled, use geofences only, with no continuous location updates.
7. **The widget does not refresh on a timer.** Update it with `GlanceAppWidget.update` only when the data changes (new transaction, new period, rules changed). Set `updatePeriodMillis = 0`.
8. **Database work** runs on `Dispatchers.IO` in batches. The inbox scan uses a cursor with a projection (`_id, address, body, date`) filtered by the sender allowlist in the SQL `selection`. Never load the whole inbox into memory.
9. **Battery optimisation:** onboarding asks the user to exempt the app (`ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`). This is only so the SMS receiver is never blocked. The app must still behave as if not exempt.
10. **Acceptance check:** after 24 hours of normal phone use, Android's battery usage screen shows the app under 1%. Add a debug screen that lists the last 50 wake-ups (receiver, listener, worker) with timestamps, so this can be verified.

---

## 4. Permissions

Request each permission in context, with a one-line reason, during onboarding:

| Permission | Why |
| --- | --- |
| `READ_SMS`, `RECEIVE_SMS` | Read past and new bank alerts |
| Notification listener access | Banks that alert only through app push (Al Hilal) |
| `POST_NOTIFICATIONS` | Reminders and alerts |
| `USE_BIOMETRIC` | App lock |
| `INTERNET`, `ACCESS_NETWORK_STATE` | Catalog download only |
| `RECEIVE_BOOT_COMPLETED` | Re-schedule reminders after reboot |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | See section 3.9 |
| `ACCESS_FINE_LOCATION`, `ACCESS_BACKGROUND_LOCATION` | Only if the v2 location hints are turned on |

Android 13+ shows "restricted setting" for notification access on sideloaded apps. Onboarding must explain this and deep-link to App info so the user can choose "Allow restricted settings".

Every feature must still work with manual entry if a permission is denied.

---

## 5. Data model

### 5.1 Card catalog (read-only reference data)

Source: **only** the scraped kredit.ae catalog, checked against each bank's own page or T&C (bank values win on conflict). Do not use any other dataset. The catalog has 167 UAE cards, kept outside the app as `cards.json`. Each record has `slug`, `name`, `summary`, `reward_type` (`cashback|points|miles|other`), `min_salary_aed`, `joining_fee`, `annual_fee`, `cashback_rules` (`rate_pct`, `applies_to`, `detail`), `min_monthly_spend_aed`, `monthly_cap_aed`, and lists of `{label, value, detail}` for `rewards`, `welcome_offer`, `benefits`, `fees` and `eligibility`, plus `faq` and `status` (`unverified|verified|conflict`).

Caps, tiers and minimum spends are often only in the `detail` text. So the app does not use `cards.json` directly for calculations. It uses a **normalised rules file, `catalog.json`**, in the schema below. Bundle a `catalog.json` in `assets/`. The file is provided separately (project files `catalog/catalog.json`); copy it into `app/src/main/assets/` at build time and add that path to `.gitignore`, because the repository is public. The engine and the "which card" advice use only cards with `status = verified`. Unverified cards appear in the browser with an "Unverified" badge and are never used in calculations until verified. Optionally download a newer one from a user-configured URL (settings field; default empty). Keep the raw `cards.json` text fields for the card browser screen.

Build a small `tools/normalise.py` script (outside the app) that converts `cards.json` into `catalog.json` for cashback cards. It fills what it can by regex from the `detail` text, and writes everything it cannot parse into a `needs_review` list. Hand-check the user's own cards first.

```kotlin
@Serializable data class Catalog(val version: Int, val generatedAt: String, val cards: List<CatalogCard>)

@Serializable data class CatalogCard(
  val id: String,                 // slug, e.g. "adcb-365-cashback-credit-card"
  val bank: String,               // "ADCB"
  val name: String,
  val network: String? = null,
  val islamic: Boolean = false,
  val rewardType: RewardType,     // CASHBACK, POINTS, MILES, OTHER
  val pointValueAed: Double? = null, // AED per point/mile for non-cashback cards
  val minSalaryAed: Double? = null,
  val annualFeeAed: Double? = null,
  val annualFeeWaiver: String? = null,
  val fxFeePct: Double? = null,
  val monthlyInterestPct: Double? = null,
  val lateFeeAed: Double? = null,
  val sourceUrl: String,
  val bankUrl: String? = null,
  val verifiedOn: String? = null,
  val status: String,             // unverified | verified | conflict
  val gotchas: List<String> = emptyList(),
  val ruleVersions: List<RuleVersion>
)

@Serializable data class RuleVersion(
  val effectiveFrom: String,      // ISO date
  val effectiveTo: String? = null,
  val period: Period = Period.CALENDAR_MONTH, // the user's cards reset on the 1st; STATEMENT_CYCLE if a bank says so
  val minSpend: MinSpend? = null,
  val tiers: List<Tier> = emptyList(), // empty = single tier using `rates`
  val rates: List<CategoryRate> = emptyList(),
  val overallCapAed: Double? = null,
  val capPctOfCreditLimit: Double? = null, // Wio: 1.0
  val onlyWithinCreditLimit: Boolean = false, // FAB, Emirates Islamic
  val chosenCategories: ChooseRule? = null, // Al Hilal: pick 2
  val chosenCategoryCapAed: Double? = null,    // cap per chosen category
  val chosenMatchers: Map<Category, Matcher> = emptyMap(),
  val rateUnit: RateUnit = RateUnit.PERCENT_VALUE, // POINTS_PER_100_AED for miles/points cards
  val exclusions: List<Matcher> = emptyList()
)

@Serializable data class MinSpend(val amountAed: Double, val basis: SpendBasis /* TOTAL | ELIGIBLE */, val belowRatePct: Double = 0.0,
  val measuredIn: MeasuredIn = MeasuredIn.SAME_PERIOD /* or PREVIOUS_PERIOD (FAB) */)
@Serializable data class Tier(val minTotalSpendAed: Double, val rates: List<CategoryRate> = emptyList(),
  val chosenRatePct: Double? = null /* rate for the user's chosen categories in this tier */, val overallCapAed: Double? = null)
@Serializable data class CategoryRate(val category: Category, val ratePct: Double, val capAed: Double? = null, val region: Region = Region.LOCAL, val matchers: List<Matcher> = emptyList())
@Serializable data class Matcher(val mcc: List<Int> = emptyList(), val merchantRegex: String? = null)
@Serializable data class ChooseRule(val count: Int, val options: List<Category>)
```

`Category` enum: `INTERNATIONAL` (non-AED, or AED outside the UAE; used for chosen-category cards), `DINING, GROCERY, FUEL, SALIK_TRANSPORT, STREAMING_AI, ONLINE, EWALLET, FASHION, ELECTRONICS, ENTERTAINMENT, TRAVEL_AIR, TRAVEL_HOTEL, EDUCATION, UTILITIES, TELECOM, GOVERNMENT, INSURANCE, RENT, CHARITY, AUTO, OTHER`. `Region` enum: `LOCAL, INTERNATIONAL, EU, ANY`.

Worked example (must be in the bundled catalog and in tests). ADCB 365 Cashback from 2026-07-01: dining 6%, fuel and Salik 5%, streaming and AI apps 5%, groceries 3%, other 1%, international non-EU 1%, and utilities, telecom, government, education, insurance, transport, auto dealers, charity, rent and all EU spend 0.5%. Minimum AED 5,000 total spend, else 0% on everything. Overall cap AED 1,000. Bill payments, school fees and ADCB-channel payments are excluded.

### 5.2 User data (Room, encrypted)

- `UserCard`: id, catalogCardId (nullable for unknown cards), bank, nickname, last4, creditLimitAed, statementDay (1 to 31), dueDay, chosenCategories (for Al Hilal-type cards), isActive, colour.
- `Transaction`: id, userCardId, amount, currency, amountAed, amountAedSource (`SMS|LIMIT_DELTA|STATEMENT|MANUAL`), merchantRaw, merchantId, category, region, timestamp, source (`SMS|NOTIFICATION|MANUAL|STATEMENT`), rawTextHash, type (`PURCHASE|REFUND|AUTH_HOLD|PAYMENT|FEE`), confirmed, excluded.
- `Merchant`: id, normalisedName, category, mcc (nullable), userOverride.
- `Statement`: id, userCardId, statementDate, dueDate, totalDueAed, minDueAed, source.
- `Payment`: id, userCardId, amountAed, date, channel, source.
- `CashbackPosted`: userCardId, periodStart, amountAed (from statements or manual entry, used to reconcile).
- `Offer`: id, sender, merchant, offerType (`PERCENT_OFF|CASHBACK|BOGO|FIXED|OTHER`), value, cardOrBank, promoCode, minSpendAed, startDate, endDate, rawText, linkedUserCardId, dismissed.
- `ParserTemplate`: loaded from `assets/templates.json`, with user-added templates stored in the DB.
- `RawMessage`: sender, body, receivedAt, parsedStatus. Keep for 90 days, then delete the body.

Deduplicate SMS by `hash(sender + body + receivedAt rounded to minute)`.

---

### 5.3 The user's cards

The user holds these 7 cards. Onboarding should pre-select them. Status is the verification state in the provided `catalog.json`:

| Card | Reward | Status |
| --- | --- | --- |
| FAB Cashback | Cashback | Verified |
| ADCB 365 Cashback | Cashback | Verified |
| ADCB Traveller | Cashback (10% flights and hotels, no FX fee) | Verified |
| Al Hilal Cashback | Cashback, 2 chosen categories | Verified |
| Emirates NBD Duo | Plus Points | Partial (rates verified; minimum spend and cap not yet) |
| Emirates NBD noon One | noon Credits | Unverified |
| RAKBANK Air Arabia Platinum | AirRewards (miles) | Unverified |

Cards with `partial` or `unverified` status are tracked for spend and bills but excluded from cashback calculations and advice until the user confirms their rules. Add a "Confirm rules" action on the card page: the user checks each rate and cap against the bank's key facts statement, edits anything wrong, and taps Confirm, which sets `status = user_verified` (treated as verified).

## 6. Capture and parsing

### 6.1 Template format

Ship `assets/templates.json` (provided by the user; 12 templates). Each entry has `bank`, `type` (`purchase|payment|statement`), optional `channel` (`notification`), a `pattern` (a regex with named groups) and a `date_format`. Named groups: `last4, currency, amount, merchant, merchant2, date, time, available, channel, statement_date, total_due, min_due, due_date`.

**Kotlin regex note:** Java regex uses `(?<name>...)`, not Python's `(?P<name>...)`. Convert on load by replacing `(?P<` with `(?<`. Also, group names must be letters and digits only, so map `last4` and `merchant2` names in code, for example by stripping underscores and digits from the names and keeping a mapping.

Parsing rules:
1. Try templates in order. The first match wins.
2. Amount parsing must handle `1,234.50` and `4.920.00` (dot as thousands separator: if there is more than one `.`, the last one is the decimal point).
3. `merchant2` (Emirates NBD "Payment of AED X to MERCHANT with Credit Card") becomes `merchant`, and the type stays `purchase`.
4. A merchant matching `TEMPORARY HOLD|PRE-?AUTH` becomes `AUTH_HOLD` and is not counted as spend.
5. Missing date or year: use the SMS or notification receive time. RAKBANK gives `dd/MM` only, and Emirates NBD gives no date.
6. Foreign currency: if `currency != AED`, compute `amountAed` from the drop in available limit since the previous alert for the same card (`LIMIT_DELTA`). If that is not possible, use a stored FX table and mark it as an estimate. Replace it with the statement value when available.
7. Match the card by bank and `last4`. For notifications without a card number (Al Hilal), match by bank package. If the user has more than one card at that bank, ask once with a confirm card.
8. No template matches but the text looks like a transaction (currency + amount + card digits): run generic extraction, then show a "needs review" card. Offer "Save as template for this sender", which builds a regex from the user-highlighted fields.

### 6.2 Known bank formats (tests must cover all of these)

| Bank | Channel | Notes |
| --- | --- | --- |
| FAB | SMS, multi-line | `Credit Card Purchase / Card No XXXX1234 / AED 12.00 / MERCHANT CITY ARE / dd/MM/yy HH:mm / Avl Bal AED ...`, followed by a marketing footer. FAB sends no payment SMS. Statement: `statement of the card ending with 1234 dated 01Dec26 ... total amount due is AED x. Minimum due is AED y. Due date is 26Dec26` |
| ADCB | SMS | `Credit Card XX1234 was used for GEL18.90 on dd/MM/yyyy HH:mm:ss at MERCHANT, CITY-CC. Available limit  AEDx`. Payment: `Your payment of AED5000 on ... against Credit Card  no. XXX1234`. Billing: `Total due to avoid fin. charges: AEDx. Due date Dec 30 2026; Pay min. AEDy` |
| Emirates NBD | SMS | `Purchase of AED x with Credit Card ending 1234 at MERCHANT. Avl Cr. Limit is AED y` (no date). `Payment of AED x towards your Credit Card ending 1234 on dd/MM/yyyy ...` is a **repayment**. Mini statement: `Statement date dd/MM/yy. Total Amt Due AED x, Due Date dd/MM/yy. Min Amt Due AED y` |
| RAKBANK | SMS | `You spent AED x at MERCHANT on your Credit Card 5xxxxx******1234 on dd/MM. Combined Available Balance: AED y` (balance shared across cards). Statement: `Total amount due is AED x. Minimum amount due is AED y (by dd/MM/yyyy). Amount to avoid interest is AED z` |
| Al Hilal | App notification | `Purchase of 4.920.00 AED at MERCHANT on dd-MM-yyyy, HH:mm:ss`. The preview is truncated: read `Notification.EXTRA_BIG_TEXT`, then `EXTRA_TEXT`, then `EXTRA_TITLE`. No card number |

Use the user's real samples (provided separately as `parse_sms.py` fixtures) as unit tests in `:core:parser`. Keep the test fixtures out of any public repository.

### 6.3 Merchant to category

1. Normalise the merchant: uppercase, strip city and country suffixes (`ABU DHABI`, `DUBAI`, `ARE`, `AE`, `-AE`, `USA`), and strip the `*` prefixes of aggregators (`GOOGLE*`, `LTD KEEPZ.ME*`).
2. Look up the user-override table, then a bundled keyword table (`CARREFOUR|LULU|SPINNEYS|UNION COOP|GROCERY|FOODSTUFF|SUPERMARKET` = GROCERY; `RESTAU|CAFE|BIRIYANI|TALABAT|DELIVEROO|NOON FOOD|NOON MINUTES` = DINING or GROCERY per the table; `ENOC|ADNOC|EPPCO` = FUEL; `SALIK|RTA|NOL|DARB` = SALIK_TRANSPORT; `ETISALAT|E&|DU ` = TELECOM; `DEWA|ADDC|SEWA|FEWA` = UTILITIES; `NETFLIX|SPOTIFY|OSN|SHAHID|OPENAI|CHATGPT|ANTHROPIC|CLAUDE|GEMINI|PERPLEXITY|GOOGLE\*PLAY` = STREAMING_AI; `NOON|AMAZON|NAMSHI` = ONLINE).
3. Otherwise OTHER, plus a one-tap "Fix category" chip. A fix applies to all past and future transactions at that merchant.
4. Region: a country suffix other than AE/ARE, or a non-AED currency, means INTERNATIONAL. EU currencies or country codes mean EU.

---

## 7. Cashback engine (`:core:engine`)

### 7.1 Period

The cashback period is the **calendar month** (1st to last day, Asia/Dubai), because the user's cards reset cashback that way. Keep `STATEMENT_CYCLE` support in the engine for a card whose rule version says so, where transactions dated on the statement date belong to the next cycle. Bills and the statement-date alert still use each card's statement and due dates; only cashback uses the calendar month.

### 7.2 Earned cashback for one card and one period

```
eligible spend per category s_k (purchases minus refunds, excluding AUTH_HOLD and exclusions)
S_min = spend counted toward the minimum (TOTAL = all purchases, ELIGIBLE = non-excluded only)
if minSpend and S_min < minSpend.amount: rate = minSpend.belowRatePct for everything
tier = highest tier whose minTotalSpendAed <= total spend (if tiers present)
per category: c_k = min(rate_k * s_k, capAed_k)
C = min(sum c_k, overallCap, capPctOfCreditLimit * creditLimit)
if onlyWithinCreditLimit: count spend only up to creditLimit for the period
```

For non-cashback cards, value = points × `pointValueAed`.

### 7.3 Which card for this purchase

For a purchase of amount `a`, category `k`, region `r`, and an optional merchant, compute for each active user card `Δc = C(state + purchase) − C(state)`. Rank by `Δc` and show the top 3 with the AED earned and a one-line reason ("unlocks AED 5,000 minimum: +AED 260", "dining cap reached", "excluded merchant", "not enough available limit"). Skip cards whose available limit is below `a`. Tie-break toward the card that still needs spend to reach its minimum before the period ends. Active offers (section 8.6) add to `Δc`.

The Android wallet default card cannot be changed by the app. The answer is advice only.

### 7.4 Month tracker per card

Show: spend toward minimum (and "AED X more to unlock"), cashback earned (estimated), cashback cap left, per-category cap left, spend left before the cap is hit at the best rate, available credit limit, days left in the period, and the posted vs estimated difference after a statement.

### 7.5 Monthly plan (optimizer)

Input: the expected spend per category for the period (default: the average of the last 3 periods, editable). For every subset of the user's cards (2^n, n ≤ 10), allocate each category to cards in descending rate order, spill to the next card when a cap is hit, drop subsets where any card in the subset misses its minimum spend, and pick the subset with the highest total cashback. For the calendar month, output plain sentences, such as "Dining and fuel on ADCB 365 until AED 1,000; groceries on Emirates Islamic; everything else on Wio to reach its minimum". Re-run mid-period with actual spend. The optimizer must never suggest spending more than the expected amount, only moving it between cards.

### 7.6 Engine tests (required)

- ADCB 365: AED 4,999 eligible spend gives AED 0. A mix of 60% dining, 20% fuel and 20% grocery at AED 5,000 gives AED 260; at AED 15,000 gives AED 780; at AED 25,000 gives AED 1,000 (capped).
- Per-category cap: 5% with an AED 200 cap stops at AED 4,000 spend.
- Tiered: Emirates Islamic Cashback Plus at AED 17,500 total spend gives 10% on eligible categories, with an AED 200 cap each.
- Limit-capped: Wio with a credit limit of AED 50,000 caps cashback at AED 500, not AED 2,500.
- Refund after period close reduces the next period's spend.
- `Δc` for a purchase that crosses the minimum includes the newly unlocked cashback on earlier spend.

---

## 8. Features and screens

### 8.1 Onboarding
Permissions (section 4), then the inbox scan with a progress bar, then a "cards found" list (bank + last4 detected from SMS). The user maps each to a catalog card and fills in the limit, statement day and due day (pre-filled from statement SMS where found). Then the battery optimisation exemption.

### 8.2 Home
Total cashback this period across cards (estimated), with the AED left to earn. Per-card rows: progress to minimum, cap bar, days left. Below it, "Use now" chips for dining, grocery, fuel, online and other, each showing the best card. Also bills due soon.

### 8.3 Which card
Category picker, optional merchant search, amount field. The top 3 cards, with AED earned and a reason.

### 8.4 Cards
My cards: list, detail and edit. Catalog browser: search and filter (bank, salary, fee, reward type, Islamic), card page with rates, caps, minimums, fees, perks, gotchas, source links, status and verified date. "Compare with my spend" runs the last 3 months of the user's real transactions through any catalog card and shows the yearly gain net of the annual fee.

### 8.5 Transactions
Feed grouped by day, with filters. Confirm cards for unparsed or uncertain items. Edit category, card and amount. Manual quick add (amount, card, merchant, category; defaults to the best card).

### 8.6 Offers from SMS
Scan promotional SMS (sender IDs starting with `AD-`, plus bank senders) for offer wording: `% off`, `cashback`, `buy 1 get 1`, `BOGO`, `promo code`, `code:`, `valid till`, `valid until`, `till dd`. Extract the merchant, offer type and value, the card or bank required, the promo code, the minimum spend and the end date. Merge duplicates (same merchant, value and end date). Offers that need a card the user holds become temporary engine bonuses until their end date. Offers tab sorted by expiry, filtered to the user's cards, with a copy-code button. Reminder the day before an offer ends. Expired offers are hidden automatically.

### 8.7 Bills
Per card: from the latest statement, "amount to pay to avoid interest" (ADCB "Total due to avoid fin. charges", RAKBANK "Amount to avoid interest", FAB and Emirates NBD "Total amount due"), the minimum due and the due date. Remaining = amount to avoid interest − payments since the statement date. Show "Pay AED X by date", then "AED Y left", then "Paid in full" or "AED Z credit". Payments come from payment SMS, or from a rise in available limit with no purchase or refund to explain it (FAB, Al Hilal), shown as "Payment detected? Confirm", or from manual entry. Purchases after the statement date show as "next bill so far". The Bills screen lists all cards by due date with the month's total to pay. Reminders 5 days and 1 day before each due date while anything is left, showing the late fee. Paying only the minimum triggers a warning with the interest cost at the card's monthly rate.

### 8.8 Statement date and credit score alert
UAE banks generally report the statement-date balance to the Al Etihad Credit Bureau (AECB). Three days before each card's statement date, notify: "Statement on 1 Dec: balance AED X (Y% of limit). Pay AED Z now to report under 30%." The target percentage is a setting (default 30). This alert is separate from the due-date reminder. Paying early never reduces cashback in the engine.

### 8.9 Manual entry everywhere
Every value the app learns from SMS can be entered or overridden by hand: credit limit, statement day, due day, amount to avoid interest, minimum due, current balance, payments, transactions, cashback posted and the chosen categories. A manual value wins until the next statement SMS for that card.

### 8.10 Alerts (each one can be turned off)
Below the minimum 3 days before month end, with the gap. Cap reached on a card. "Rules changed" when a newer catalog changes a held card. A welcome-bonus deadline. An annual fee due soon, with waiver progress.

### 8.11 Widget (Glance)
"Best card now" for 5 categories plus cashback left this period. Tap to open "Which card".

### 8.12 Settings
App lock, catalog URL and "Check now", bank sender and package allowlists (editable), the credit score target %, notification toggles, encrypted backup export and import (a file encrypted with a user passphrase using AES-GCM, with PBKDF2 or Argon2 key derivation), the debug wake-up log, and "Rescan inbox".

---

## 9. Non-functional requirements

- Cold start under 1 s on a mid-range phone. The inbox scan of 20,000 SMS finishes in under 30 s.
- All money math uses `BigDecimal` or integer fils. Never use `Double` for stored amounts.
- No PII in logs. Release builds strip all logs.
- Accessibility: TalkBack labels, minimum touch target 48 dp, font scaling to 200%.
- Strings in `strings.xml`, ready for Arabic (RTL-safe layouts). The Arabic translation comes later.
- Unit-test coverage of at least 90% for `:core:engine` and `:core:parser`.

---

## 10. Build phases

1. **Engine and parser (pure Kotlin).** The catalog schema and the provided `catalog.json`, `templates.json`, and all tests in 6.2 and 7.6.
2. **Data layer and capture.** Encrypted Room, SMS receiver, inbox scan, notification listener, dedup, merchant categories, the debug wake-up log.
3. **Core UI.** Onboarding, Home, Which card, Cards, Transactions, manual entry.
4. **Bills and the statement-date alert.** Sections 8.7 to 8.9, and reminders.
5. **Offers, widget, monthly plan, alerts, backup.**
6. **Battery verification.** 24 h test (section 3.10), then fix anything above 1%.

At the end of each phase, list what was built, the test results, and any rule in this document that could not be met and why.
