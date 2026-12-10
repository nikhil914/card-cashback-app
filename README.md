# card-cashback-app

Personal Android app that maximizes cashback across UAE credit cards.

- Recommends which card to use for each purchase, based on rates, caps and minimum spend.
- Tracks cashback earned and cap left per card, per calendar month.
- Reads bank SMS and app notifications to add spend automatically.
- Tracks bills, payments and statement dates.
- Finds offers in promotional SMS.

Sideloaded APK for personal use. All data stays on the device.

## Install

Each build on GitHub Actions publishes `cashback-debug.apk` to the [Debug build](../../releases/tag/debug) pre-release.
Open that page on the phone, download the APK and install it (allow installs from the browser when asked).
Builds share one signing key, so a new build installs over the old one and keeps your data.

## Build

```
./gradlew :core:engine:test :core:parser:test :app:assembleDebug
```

The card catalog (`catalog.json`) is not in this repository in plain text. It is stored encrypted as
`catalog/catalog.json.age`. The workflow decrypts it into `app/src/main/assets/` when the `AGE_KEY`
repository secret holds the age private key. Without the key the app still builds; import the catalog
file from Settings instead.

## Modules

- `core/engine`: cashback engine, which-card advice, monthly plan, bill math (pure Kotlin)
- `core/parser`: SMS and notification templates, merchant categories, offers (pure Kotlin)
- `core/data`: encrypted Room database (SQLCipher), repositories, catalog loader, backup
- `core/capture`: SMS receiver, inbox scanner, bank-app notification listener, daily job, reminders
- `app`: Compose UI, widget, app lock

## Contents

- `docs/BUILD_PROMPT.md`: full build specification
- `docs/research-summary.md`: research and feasibility notes
- `sms-parser/templates.json`: regex templates for FAB, ADCB, Emirates NBD, RAKBANK and Al Hilal alerts
- `sms-parser/parse_sms.py`: reference parser used to test the templates

Card catalog data is kept in the separate `kredit-card-data` repo, encrypted.
