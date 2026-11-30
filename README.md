# PowerLink

![Platform](https://img.shields.io/badge/Platform-Android-3DDC84?logo=android&logoColor=white)
![Java](https://img.shields.io/badge/Java-11-orange)
![Min SDK](https://img.shields.io/badge/Min%20SDK-24-blue)
![Firebase](https://img.shields.io/badge/Firebase-Auth%20%7C%20Firestore%20%7C%20Storage%20%7C%20FCM-FFCA28?logo=firebase&logoColor=black)
![Cloud Functions](https://img.shields.io/badge/Cloud%20Functions-Node.js%2022-339933?logo=nodedotjs&logoColor=white)
![Admin panel](https://img.shields.io/badge/Admin%20panel-React%20%2B%20Vite-61DAFB?logo=react&logoColor=black)
![License](https://img.shields.io/badge/License-MIT-green)

**PowerLink** is an equipment rental platform that connects people who need tools and machinery with verified local providers. Customers browse equipment, book it and pay online. Providers list and manage their equipment. Admins review each provider's verification documents before the provider goes live.

It is a complete three part system: an Android app, a serverless Firebase backend, and a React admin console.

| Part | What it is | Where |
| --- | --- | --- |
| Android app | Customer and provider app in Java | this repository |
| Backend | Firebase Auth, Firestore, Storage, Messaging and Cloud Functions | `functions/` and `firebase/` |
| Admin panel | Web console for approvals and monitoring | [powerlink-admin](https://github.com/RamlaHussain458/powerlink-admin) |

## Screenshots

### Customer app

| Home | Nearby providers | Provider details |
| --- | --- | --- |
| ![Home](docs/screenshots/01-home.jpg) | ![Nearby providers](docs/screenshots/02-map.jpg) | ![Provider details](docs/screenshots/03-provider-detail.jpg) |

| Cart | Payment (PayHere sandbox) | My bookings |
| --- | --- | --- |
| ![Cart](docs/screenshots/04-cart.jpg) | ![Payment](docs/screenshots/05-payment.jpg) | ![My bookings](docs/screenshots/06-my-bookings.jpg) |

### Provider app

| Dashboard | My equipment | Booking requests | Registration with documents |
| --- | --- | --- | --- |
| ![Dashboard](docs/screenshots/07-provider-dashboard.jpg) | ![My equipment](docs/screenshots/08-provider-equipment.jpg) | ![Booking requests](docs/screenshots/09-booking-requests.jpg) | ![Registration](docs/screenshots/10-provider-registration.jpg) |

### Alerts, notifications and safety

| Power cut alert | Emergency SOS | Customer notifications | Provider notifications |
| --- | --- | --- | --- |
| ![Power alert](docs/screenshots/11-power-alert.jpg) | ![Emergency SOS](docs/screenshots/12-sos.jpg) | ![Customer notifications](docs/screenshots/14-notifications-customer.jpg) | ![Provider notifications](docs/screenshots/13-notifications-provider.jpg) |

### Admin panel

![Admin dashboard](docs/screenshots/15-admin-dashboard.jpg)

![Admin equipment](docs/screenshots/16-admin-equipment.jpg)

## Table of contents

- [Screenshots](#screenshots)
- [Features](#features)
- [System architecture](#system-architecture)
- [App architecture](#app-architecture)
- [Key flows](#key-flows)
- [Data model](#data-model)
- [Tech stack](#tech-stack)
- [Getting started](#getting-started)
- [Cloud Functions](#cloud-functions)
- [Security](#security)
- [Project structure](#project-structure)
- [Known limitations](#known-limitations)
- [Roadmap](#roadmap)

## Features

### For customers
- Register and sign in with email and password or with Google
- Browse providers as a list or on a map, with directions to the provider
- **All Equipment**: every available item in one list, with search, type filter chips and sorting by newest, price or name
- Cart and direct booking with a date range picker
- Online payment through PayHere
- Booking history, in-app notifications and push notifications
- Rate a provider once an order is delivered
- **Power cut alert**: when the charger is disconnected, the app notifies you with your battery level and offers to find nearby providers
- **Fall and impact detection**: an SOS screen lets you call your emergency contact straight away
- Provider phone numbers are masked in the app until you have an active booking
- Settings for notifications, password change and account deletion, plus a Help and Support section
- Light and dark themes
- Offline caching of provider data

### For providers
- Register with **verification documents** (for example a business registration or an ID), reviewed by an admin before approval
- Pending approval screen, where more documents can be uploaded
- Add, edit, price and remove equipment with photos, and switch availability on or off
- Set the business location on a map
- Receive booking notifications and mark orders as delivered
- Get directions to the customer's address for each delivery

### For admins (web panel)
- Review verification documents and approve or suspend providers
- Manage users, providers, equipment and bookings
- Dashboard and analytics for revenue, bookings and top providers
- Delete accounts together with their data, and clean up profiles whose login no longer exists

## System architecture

```mermaid
flowchart LR
    subgraph Clients
        APP["Android app"]
        WEB["React admin panel"]
    end

    subgraph Firebase
        AUTH["Authentication"]
        FS[("Firestore")]
        ST[("Storage")]
        FN["Cloud Functions"]
        FCM["Cloud Messaging"]
    end

    PH["PayHere"]
    GM["Google Maps"]

    APP --> AUTH
    APP --> FS
    APP --> ST
    APP --> PH
    APP --> GM
    WEB --> AUTH
    WEB --> FS
    WEB --> ST
    WEB -->|callable| FN
    FS -->|triggers| FN
    FN --> FCM
    FCM -->|push| APP
```

| Component | Role |
| --- | --- |
| Android app | Customer and provider app (Java) |
| React admin panel | Provider approval and monitoring, hosted on Vercel |
| Authentication | Email and password and Google sign-in |
| Firestore | Users, providers, equipment, bookings and notifications |
| Storage | Equipment photos, profile photos and verification documents |
| Cloud Functions | Push notifications and account deletion (Node.js 22) |
| Cloud Messaging | Delivers push notifications to the app |
| PayHere | Online payment gateway (sandbox) |
| Google Maps | Provider map, location picker, Directions API for routes |

The backend is serverless. Clients talk to Firebase directly, and security rules decide what each role can read or write. Cloud Functions handle work that must not run on a device: sending push notifications and deleting accounts with all of their data.

## App architecture

The Android app follows MVVM with a repository layer.

```mermaid
flowchart TB
    UI["UI layer"] --> VM["ViewModels"]
    VM --> REPO["Repositories"]
    REPO --> FB[("Firebase")]
    REPO --> CACHE["Offline cache"]
    UI --> HELP["Helpers"]
    SVC["Services"] --> UI
```

| Layer | What it contains |
| --- | --- |
| UI layer | Activities and Fragments, using View Binding |
| ViewModels | Hold screen state as LiveData |
| Repositories | Auth, Provider, Equipment, Booking and Notification data access |
| Firebase | Authentication, Firestore and Storage |
| Offline cache | Local copy of provider data (`OfflineCacheManager`) |
| Helpers | `CartManager`, `DocumentUploader`, `DirectionsHelper` |
| Services | Push message handling and the SOS feature |

- Screens never talk to Firebase directly. They observe `LiveData` from a ViewModel, which calls a repository.
- Results are wrapped in a `Resource` type with loading, success and error states, so every screen handles all three the same way.
- Provider data is cached locally so the list still shows without a connection.

## Key flows

### Provider verification

```mermaid
sequenceDiagram
    actor P as Provider
    participant App as Android app
    participant ST as Cloud Storage
    participant FS as Firestore
    actor A as Admin
    participant Web as Admin panel

    P->>App: Register with business details and documents
    App->>App: Create account and validate files (type and size)
    App->>ST: Upload documents
    App->>FS: Save provider (status pending) and document records
    Note over App,FS: One batch write. If anything fails,<br/>the account and files are rolled back.
    A->>Web: Open the provider
    Web->>FS: Read document records
    Web->>ST: Fetch the files
    A->>Web: Approve or suspend
    Web->>FS: Update provider status
    P->>App: Sign in
    App->>FS: Read status
    App-->>P: Dashboard (approved) or pending screen
```

### Booking and payment

```mermaid
sequenceDiagram
    actor U as Customer
    participant App as Android app
    participant PH as PayHere
    participant FS as Firestore
    participant FN as Cloud Functions
    participant FCM as Cloud Messaging
    actor P as Provider

    U->>App: Pick equipment and rental dates
    App->>PH: Start payment
    PH-->>App: Payment result
    App->>FS: Create booking (confirmed)
    FS->>FN: onBookingCreated
    FN->>FCM: Notify provider
    FCM-->>P: New booking
    P->>FS: Mark booking delivered
    FS->>FN: onBookingStatusChanged
    FN->>FCM: Notify customer
    FCM-->>U: Order delivered
    U->>FS: Rate the provider
```

### Provider status

```mermaid
stateDiagram-v2
    [*] --> pending: Registers with documents
    pending --> approved: Admin approves
    approved --> suspended: Admin suspends
    suspended --> approved: Admin approves again
    pending --> suspended: Admin suspends
```

Only approved providers appear in the app. Pending and suspended providers see a dedicated status screen instead of the dashboard.

### Booking status

```mermaid
stateDiagram-v2
    [*] --> confirmed: Payment succeeds
    confirmed --> delivered: Provider marks delivered
    confirmed --> cancelled: Cancelled
    delivered --> [*]: Customer rates the provider
```

## Data model

```mermaid
erDiagram
    USERS ||--o{ CART_ITEMS : has
    USERS ||--o{ USER_NOTIFICATIONS : receives
    USERS ||--o{ BOOKINGS : places
    PROVIDERS ||--o{ EQUIPMENT : lists
    PROVIDERS ||--o{ VERIFICATION_DOCUMENTS : submits
    PROVIDERS ||--o{ PROVIDER_NOTIFICATIONS : receives
    PROVIDERS ||--o{ BOOKINGS : fulfils
    EQUIPMENT ||--o{ BOOKINGS : booked_in

    USERS {
        string uid PK
        string name
        string email
        string role
    }
    PROVIDERS {
        string uid PK
        string businessName
        string email
        string status
        double rating
        int documentCount
    }
    EQUIPMENT {
        string equipmentId PK
        string providerId FK
        string name
        string type
        double pricePerDay
        boolean available
    }
    VERIFICATION_DOCUMENTS {
        string id PK
        string name
        string contentType
        string storagePath
    }
    BOOKINGS {
        string bookingId PK
        string userId FK
        string providerId FK
        string equipmentId FK
        string status
        double totalAmount
    }
```

Firestore paths:

| Path | Contents |
| --- | --- |
| `users/{uid}` | Customer and admin profiles. The `role` field controls admin access |
| `users/{uid}/cart/{id}` | Cart items (private to the user) |
| `users/{uid}/notifications/{id}` | In-app notifications |
| `providers/{uid}` | Provider profile with a `status` of pending, approved or suspended |
| `providers/{uid}/equipment/{id}` | Equipment listed by the provider |
| `providers/{uid}/documents/{id}` | Verification documents (private) |
| `bookings/{id}` | Bookings and payment details |

Verification files are stored in Cloud Storage under `provider_documents/{uid}/`.

## Tech stack

| Area | Technology |
| --- | --- |
| Android | Java 11, Material Design 3, View Binding, MVVM, Navigation, Glide |
| Backend | Firebase Authentication, Cloud Firestore, Cloud Storage, Cloud Messaging |
| Serverless | Cloud Functions (Node.js 22, Firebase Admin SDK) |
| Maps and location | Google Maps SDK, Maps Utils, Directions API, Play Services Location |
| Payments | PayHere Android SDK (sandbox) |
| Admin panel | React, Vite, Tailwind CSS, Recharts, Vercel |

Minimum Android version is 7.0 (API 24).

## Getting started

### Prerequisites
- Android Studio (latest stable) and JDK 11 or newer
- A Firebase project (the free Spark plan is enough for the app, the Blaze plan is needed to deploy Cloud Functions)
- A Google Maps API key and a Directions API key
- A PayHere sandbox merchant account
- Node.js 22 and the Firebase CLI

### 1. Clone the repository
```bash
git clone https://github.com/RamlaHussain458/powerlink.git
cd powerlink
```

### 2. Connect your own Firebase project
1. Create a Firebase project and add an Android app with the package name `lk.ramla.powerlink`.
2. Add your SHA-1 fingerprint (needed for Google sign-in).
3. Download **your own** `google-services.json` and place it in `app/`. It is not included in this repository.
4. Enable **Authentication** (Email/Password and Google), **Firestore** and **Storage**.
5. Publish the security rules from the `firebase/` folder: `firestore.rules` in Firestore and `storage.rules` in Storage.

### 3. Add your keys
Create a file named `local.properties` in the project root (next to `build.gradle`) and add your own values. Android Studio may already have created it with the `sdk.dir` line, so add the keys below that line. This file is git-ignored, so your keys are never committed.

```properties
MAPS_API_KEY=your_google_maps_api_key
DIRECTIONS_API_KEY=your_google_directions_api_key
PAYHERE_MERCHANT_ID=your_payhere_sandbox_merchant_id
PAYHERE_MERCHANT_SECRET=your_payhere_sandbox_merchant_secret
```

All four keys are required for the app to build and run. Without the PayHere keys, the checkout screen cannot start a payment.

The app runs PayHere in sandbox mode. Never commit real merchant secrets.

### 4. Deploy the Cloud Functions
```bash
cd functions
npm install
cd ..
firebase deploy --only functions
```

### 5. Create the first admin
Create a user in Firebase Authentication, then add a document to the `users` collection with the same uid and the field `role: "admin"`. This account signs in to the admin panel.

### 6. Run the admin panel
New providers stay **pending** until an admin approves them, so you need the admin panel to see the full flow. It is a separate repository and runs against your own Firebase project.

```bash
git clone https://github.com/RamlaHussain458/powerlink-admin.git
cd powerlink-admin
npm install
```

Create a `.env` file in that folder with the web app settings from your Firebase project (Project settings, then Your apps, then a Web app):

```properties
VITE_API_KEY=
VITE_AUTH_DOMAIN=
VITE_PROJECT_ID=
VITE_STORAGE_BUCKET=
VITE_MESSAGING_SENDER_ID=
VITE_APP_ID=
VITE_MEASUREMENT_ID=
```

Start it with `npm run dev`, open `http://localhost:5173` and sign in with the admin account from step 5. From the Providers page you can review a provider's documents and approve them. See the admin panel's own README for more details.

If you only want to try the app quickly, you can also approve a provider by hand: open the provider's document in the Firestore console and set `status` to `approved`.

### 7. Run the app
Open the project in Android Studio, sync Gradle and run it on a device or emulator.

## Cloud Functions

| Function | Trigger | Purpose |
| --- | --- | --- |
| `onBookingCreated` | Firestore (new booking) | Sends a push notification to the provider |
| `onBookingStatusChanged` | Firestore (booking update) | Sends a push notification to the customer |
| `onAuthUserDeleted` | Authentication (account deleted) | Removes the profile, equipment, documents and files of that account |
| `adminDeleteAccount` | Callable (admin only) | Deletes an account together with its data |
| `cleanupOrphanedAccounts` | Callable (admin only) | Finds, and on confirmation removes, profiles whose login no longer exists |

The callable functions check that the caller has the `admin` role, refuse to delete admin accounts, and keep past bookings as history.

## Security

| Area | How it is protected |
| --- | --- |
| Admin access | The `role` field cannot be changed by the user, and nobody can create themselves as an admin |
| Provider approval | A provider cannot change their own `status`. Only an admin can approve or suspend |
| Verification documents | Readable only by the provider who uploaded them and by admins. Uploads are limited to images and PDFs under 5 MB |
| Equipment and provider profiles | Public to view (see the contact details limitation below), writable only by the owner |
| Carts and notifications | Private to the owner |
| Secrets | API keys and PayHere credentials are read from the git-ignored `local.properties` at build time |
| Admin panel session | Ends when the tab closes, and after 30 minutes of inactivity |

Security rules live in `firebase/firestore.rules` and `firebase/storage.rules`. The admin check in the browser is only a convenience. The rules are what actually enforce access.

## Project structure

```
powerlink/
  app/src/main/java/lk/ramla/powerlink/
    adapter/        RecyclerView adapters
    database/       Local SQLite helper
    model/          User, Provider, Equipment, Booking, CartItem
    repository/     Firebase data access
    service/        Push messaging, SOS
    ui/
      auth/         Login and registration
      user/         Customer screens
      provider/     Provider screens
      map/          Map screens
      common/       Pending approval and suspended screens
    utils/          Cart, uploads, caching, constants
    viewmodel/      ViewModels
  functions/        Firebase Cloud Functions
  firebase/         Firestore and Storage security rules
  docs/screenshots/ Screenshots used in this README
```

## Known limitations

- Payments run in the PayHere sandbox. A production setup should create the payment hash on a server so the merchant secret never ships inside the app
- Provider contact details (email and phone) sit on the public provider document so guests can browse providers. The app masks phone numbers on screen, but that is a display feature, not a privacy control. A production version would keep contact details in a private document readable only by the owner, admins and customers with an active booking
- Search and sorting in All Equipment run on the device after loading the list, which is fine for a small catalogue but would need pagination at scale
- The admin panel and the app share one Firebase project, so there is no separate staging environment

## Roadmap

- [x] Role based accounts (customer, provider, admin)
- [x] Provider verification with document review
- [x] Cart, booking and online payment
- [x] Push notifications through Cloud Functions
- [x] All Equipment list with search, filter and sorting
- [x] Admin panel with analytics and account clean-up
- [ ] Server side payment hash and live payments
- [ ] Firebase App Check
- [ ] Pagination for the equipment list
- [ ] Automated tests and a CI pipeline
- [ ] Equipment reviews and photo galleries

## Author

**Ramla Hussain**
Software Engineering undergraduate
GitHub: [@RamlaHussain458](https://github.com/RamlaHussain458)

## License

Released under the MIT License. See the `LICENSE` file.
