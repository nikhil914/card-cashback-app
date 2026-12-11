# card-cashback-app

Personal Android app that maximizes cashback across UAE credit cards.

- Recommends which card to use for each purchase, based on rates, caps and minimum spend.
- Tracks cashback earned and cap left per card, per calendar month.
- Reads bank SMS and app notifications to add spend automatically.
- Tracks bills, payments and statement dates.
- Finds offers in promotional SMS.
- Adds a card from a photo: reads the bank, card and last 4 digits on the phone (ML Kit text recognition).
- Marks cards inactive when the bank sends a closure message, and sets aside cards with no message for a year.
- Checks GitHub Releases for a newer version and installs it from inside the app.

Sideloaded APK for personal use. All data stays on the device.

## Install

Releases are on the [Releases](../../releases/latest) page as `cashback-vX.Y.Z.apk`.
Open the page on the phone, download the APK and install it (allow installs from the browser when asked).

Each push to main also publishes `cashback-debug.apk` to the [Debug build](../../releases/tag/debug) pre-release.
Releases and debug builds share one signing key, so any newer build installs over the old one and keeps your data.

The app checks for a newer release when it opens (at most every 6 hours) and in its daily job, then offers to
download and install it. Allow "Install unknown apps" for Cashback the first time.

## Release

Push a tag like `v1.0.0`, or publish a release with a new tag from the Releases page. The Build workflow builds `assembleRelease` and creates the GitHub release.
Notes come from `docs/releases/<tag>.md` when that file exists.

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
