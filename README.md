# cliniQ

[![Kotlin](https://img.shields.io/badge/Kotlin-2.2.20-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![Android](https://img.shields.io/badge/Android-API%2026%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white)](https://developer.android.com/)
[![Supabase](https://img.shields.io/badge/Supabase-Backend-3FCF8E?style=for-the-badge&logo=supabase&logoColor=white)](https://supabase.com/)
[![Material Design](https://img.shields.io/badge/Material-Components-6750A4?style=for-the-badge&logo=materialdesign&logoColor=white)](https://github.com/material-components/material-components-android)
[![Gradle](https://img.shields.io/badge/Gradle-9.3.0-02303A?style=for-the-badge&logo=gradle&logoColor=white)](https://gradle.org/)
[![Ktor](https://img.shields.io/badge/Ktor-3.3.0-087CFA?style=for-the-badge&logo=ktor&logoColor=white)](https://ktor.io/)
[![ZXing](https://img.shields.io/badge/ZXing-QR%20Codes-22577A?style=for-the-badge)](https://github.com/zxing/zxing)
[![Coil](https://img.shields.io/badge/Coil-Image%20Loading-56A5E8?style=for-the-badge)](https://coil-kt.github.io/coil/)
[![Coroutines](https://img.shields.io/badge/Kotlin-Coroutines-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)](https://github.com/Kotlin/kotlinx.coroutines)

**Skip the waiting room.** cliniQ is an Android app that moves a clinic's queue, check-in, consultation and pharmacy steps onto phones, so patients can book ahead, follow their place in line, and arrive with their details already on record.

> Course project supporting **SDG 3: Good Health and Well-being** (target 3.8, access to quality essential health-care services and safe, effective medicines).

## How it works

```
Book  ->  Check-in  ->  Consultation  ->  Pharmacy  ->  Done
patient   reception     doctor            pharmacy      saved to history
          scans QR,     calls patient,    scans QR,
          records       writes diagnosis  redeems
          vitals        + prescription    medicine, payment
```

One visit record is shared by every role, so the patient sees live progress on their phone.

## Features

**Patient**
- Sign up, log in, password reset by email
- Browse 11 specialties and doctors, with schedules per branch
- Book a date and session, describe symptoms, choose BPJS or private insurance
- Queue number, "now serving" and a QR ticket
- Medical profile (blood type, allergies, medications, conditions)
- Visit history with diagnosis, notes and prescription items

**Admin staff (reception and pharmacy)**
- Scan the patient's QR code (or enter the code manually)
- Check-in with validated vitals: blood pressure, temperature, heart rate, weight
- Pharmacy: record whether medicine was redeemed and the amount paid
- Today's queue lists for reception and pharmacy

**Doctor**
- Today's queue with checked-in, not-arrived and finished counts (auto refresh every 10 s)
- Call the next patient with one tap
- See vitals, symptoms and allergies, then finish the visit with diagnosis, notes and prescription
- Warning when a prescription mentions one of the patient's recorded allergies

The role comes from the database (`get_my_role`) and each non-patient screen checks it again before opening.

## Tech stack

| Layer | Choice |
|---|---|
| Language / platform | Kotlin, native Android (min SDK 26, target SDK 35), View Binding |
| UI | Material Components, RecyclerView, ViewPager2, Plus Jakarta Sans |
| Backend | [Supabase](https://supabase.com) (supabase-kt 3.5.0): Auth, Postgrest, SQL functions via RPC, Row Level Security |
| QR | ZXing (generation) and ZXing Android Embedded (scanning) |
| Other | Coroutines and StateFlow, ViewModel, kotlinx.serialization, Coil, Ktor |

## Project structure

```
app/src/main/
  java/com/example/cliniq/
    LoginActivity, SignupActivity        authentication and role routing
    HomeActivity + *Fragment             patient app (home, appointment, queue, history, profile)
    DoctorHomeActivity, Doctor*          doctor app
    AdminHomeActivity, CheckIn*, Pharmacy*, ScanFragment   admin staff app
    Data.kt, DoctorRepository.kt, AdminRepository.kt       Supabase access
    VisitStatus.kt, Session.kt           visit flow and roles
  res/                                   layouts, drawables, fonts, menus
```

## Getting started

### Requirements
- Android Studio (recent stable) with JDK 17
- An Android device or emulator, API 26 or higher
- A Supabase project

### 1. Clone
```bash
git clone https://github.com/marchellochen/cliniQ.git
cd cliniQ
```

### 2. Add your Supabase credentials
Create `local.properties` in the project root (next to `settings.gradle.kts`):

```properties
sdk.dir=/path/to/your/Android/sdk
SUPABASE_URL=https://YOUR-PROJECT.supabase.co
SUPABASE_ANON_KEY=your-anon-key
```

These values are read in `app/build.gradle.kts` and exposed as `BuildConfig` fields. **Do not commit this file.** Make sure `local.properties` is listed in `.gitignore`.

### 3. Prepare the database
The app expects these tables and views:

`profiles`, `doctors`, `appointments`, `appointment_results`, `prescriptions`, `prescription_items`, `v_doctor_schedules`

and these SQL functions (called with `supabase.postgrest.rpc`):

| Function | Used for |
|---|---|
| `get_my_role` | Returns the user's role (`patient`, `doctor`, `admin`) plus doctor and branch id |
| `book_appointment` | Issues the queue number and creates the appointment |
| `get_schedule_availability` | Booked count per schedule and date |
| `get_now_serving` | Current queue number and waiting count for a doctor |
| `doctor_get_today_queue`, `doctor_call_patient`, `doctor_finish_appointment` | Doctor flow |
| `admin_get_today_queue` and the scan, check-in and pharmacy-completion functions | Admin staff flow |

A database trigger copies the sign-up metadata (`full_name` and profile details) into `profiles`. Enable Row Level Security so patients can only read their own rows.

### 4. Run
Open the folder in Android Studio, let Gradle sync, then press **Run**. Or from the terminal:

```bash
./gradlew installDebug
```

### Demo accounts
Create one account per role (patient, doctor, admin) in Supabase Auth and assign the role the way `get_my_role` expects. Sign up as a patient in the app, then log in with the doctor and admin accounts on a second device or after logging out.

## Permissions
- `INTERNET` for Supabase
- `CAMERA` for scanning QR codes

## Limitations
- Student project, not tested in a real clinic.
- Push notifications, automated tests and an Indonesian language option are not implemented yet.
