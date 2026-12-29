# MedLens

Offline-first Android generic medicine finder, Jan Aushadhi cost-savings calculator, and family first-aid companion.

## Download Android APK

**[Download MedLens v2.1 APK](https://github.com/Srijan-Pandey290512/medlens/raw/main/releases/MedLens-v2.1.apk)** (Android 7.0+, ~1.4 MB)

> On your Android phone, tap the link above to download `MedLens-v2.1.apk`, open it from your Downloads folder, and allow **Install unknown apps** if prompted.

## Features

- **Photo-to-Record Medicine Cabinet & Expiry Tracker (v2.1):** Click a picture of any medicine strip to auto-detect its name & **expiry date** (Indian `EXP`, `EXP.DT`, `USE BEFORE`, `MON YY` formats), save the strip photo, log purchase date, set daily eating times (Morning/Afternoon/Night/Custom + Before/After Food), and attach the **doctor's prescription photo** (stored offline with full-screen zoom). Automatically fires **30-day, 7-day, and expiry-day** Android notifications and flags expired medicines on the Home screen.
- **500-Medicine Offline Generic Catalog:** Search by brand name, active generic salt, category, or use with instant Jan Aushadhi vs branded price savings.
- **Medicine Strip Scanner (On-Device ML Kit OCR):** Capture a medicine strip via Camera or Gallery to detect brand/salt names, expiry dates, and jump straight to generic equivalents.
- **Ingredient-Level Double-Dose & Interaction Alerts:** Detects hidden shared active ingredients (e.g., Paracetamol overlap across combination brands) and major class risks (NSAID + blood thinner, dual NSAIDs, steroids, sedatives, ACEi/ARB, PPIs, statins).
- **Same-Salt Alternatives View:** Lists all other brands sharing the exact same active salt sorted cheapest-first.
- **WHO Plan B ORS + Pediatric Fever Dose Calculators:** Weight-based ORS hydration guide and pediatric Paracetamol/Ibuprofen syrup/drop dose estimator with max daily caps.
- **Full Bilingual Hindi (`EN / हिं`) UI & TTS:** Translates interface labels, calculators, alerts, and all 10 First-Aid guides with native `hi-IN` / `en-IN` voice playback.
- **Native Offline Pill & Refill Reminders:** Daily Android alarm notifications (`AlarmManager` + `BootReceiver`) and stock refill tracking per medicine.
- **Family Profiles & WhatsApp Pharmacy Slip:** Manage separate checklists (*Self, Mom, Dad, Child*, or custom members) and share formatted generic slips on WhatsApp or Print/Save as PDF.
- **10 First-Aid Guides + 110 BPM CPR Metronome + Emergency Medical ID:** Offline guides with audio/visual 30:2 CPR pacing, offline Medical ID (blood group, allergies, ICE call), and emergency helplines (`108`, `102`, `112`, `1800-180-8080`).
- **Jan Aushadhi Kendra Finder (Online + Offline Directory):** Live Google Maps + GPS search alongside a built-in offline directory of 30 major Kendra locations.

## Building from Source

```bash
gradle assembleRelease
```

Set `MEDLENS_KEYSTORE`, `MEDLENS_STORE_PASS`, `MEDLENS_KEY_ALIAS`, and `MEDLENS_KEY_PASS` to sign with your release keystore.

## Disclaimer

MedLens is for informational purposes only. Always confirm medicine substitutions and dosages with a licensed doctor or pharmacist.
