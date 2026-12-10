# card-cashback-app

Personal Android app that maximizes cashback across UAE credit cards.

- Recommends which card to use for each purchase, based on rates, caps and minimum spend.
- Tracks cashback earned and cap left per card, per statement cycle.
- Reads bank SMS and app notifications to add spend automatically.
- Tracks bills, payments and statement dates.
- Finds offers in promotional SMS.

Sideloaded APK for personal use. All data stays on the device.

## Contents

- `docs/BUILD_PROMPT.md`: full build specification
- `docs/research-summary.md`: research and feasibility notes
- `sms-parser/templates.json`: regex templates for FAB, ADCB, Emirates NBD, RAKBANK and Al Hilal alerts
- `sms-parser/parse_sms.py`: reference parser used to test the templates

Card catalog data is kept in the separate `kredit-card-data` repo, encrypted.
