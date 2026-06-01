# HomeCareApp

Full-stack starter for a care-home marketplace:
- **Android app**: `android_app/` (Kotlin, Compose, Retrofit, Room)
- **Backend**: `backend/` (FastAPI, SQLite, SQLAlchemy)

## Project Structure
- `backend/app/main.py`: FastAPI routes
- `backend/app/models.py`: SQLAlchemy models
- `backend/app/schemas.py`: API schemas
- `android_app/app/src/main/java/com/homecare/`: Android source
- `android_app/app/src/main/res/layout/`: XML layout files for 11+ screens

## Android screens (layout XML files)
Created under `android_app/app/src/main/res/layout`:
1. `screen_search_care_homes.xml`
2. `screen_shortlist.xml`
3. `screen_enquiries.xml`
4. `screen_profile.xml`
5. `screen_provider_dashboard.xml`
6. `screen_provider_availability.xml`
7. `screen_provider_enquiries.xml`
8. `screen_provider_profile.xml`
9. `screen_admin_approval.xml`
10. `screen_admin_providers_list.xml`
11. `screen_admin_reports.xml`
12. `screen_admin_settings.xml`

Also included:
- `activity_main.xml`

> Note: current app runtime UI is implemented in Jetpack Compose (`MainActivity.kt`). XML files are now present for visibility, design handoff, and optional migration to XML/View system.

## Run Backend
```bash
cd backend
python -m venv .venv
source .venv/bin/activate  # Windows: .venv\Scripts\activate
pip install -r requirements.txt
uvicorn app.main:app --reload --host 0.0.0.0 --port 8000
```

## Run Android App
1. Open `android_app` in Android Studio.
2. Sync Gradle.
3. Or run `.\gradlew.bat :app:assembleDebug` from `android_app/` when a JDK is installed and `JAVA_HOME` is set.
4. Run app on emulator/device (API 24+).
5. For emulator backend access, base URL is `http://10.0.2.2:8000/`.

## Seeded Admin
The backend seeds only the admin account on startup:
- Admin: `admin@homecare.test` / `password`

Old-person users and providers register from the Android app. Provider home listings remain pending until the admin approves them; approved listings then appear on the public search page.

## Roles and Flows
- **Old person/Public user**: signup/login, search approved homes, send enquiry, booking request.
- **Provider**: signup/login as provider, list home with contact details.
- **Admin**: approve provider home listings.

## Configuration
- Backend DB: SQLite file `backend/homecare.db` (auto-created at runtime).
- JWT settings in `backend/app/auth.py`.
- Android API base URL in `android_app/app/src/main/java/com/homecare/data/remote/Api.kt`.

## Troubleshooting
- If Android cannot reach backend, verify backend running and emulator URL `10.0.2.2`.
- If schema changes were made after DB was created, delete `backend/homecare.db` and restart backend.
