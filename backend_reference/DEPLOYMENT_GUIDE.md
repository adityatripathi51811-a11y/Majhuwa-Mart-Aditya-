# Majhuwa Mart — Production Deployment & External Integrations Guide

## Provisioned & Verified in This Android Project
- **Firebase Project ID:** `gen-lang-client-0380472022`
- **Firestore Enterprise Database ID:** `ai-studio-android-majhuwam-07b10710-12bd-4801-976e-88566bcef3cc`
- **Authentication:** Google Sign-In via Jetpack Credential Manager (`GetSignInWithGoogleOption`)
- **Zero-Trust Security Rules:** Deployed (`firestore.rules`) and validated with emulator unit tests (`firestore.test.js`)
- **Bootstrap Super Admin:** `adityatripathi51811@gmail.com` (verified Google email or document in `/admins/{uid}`)

## Enabling Optional External Services (Production Checklist)

### 1. WhatsApp Business Cloud API (Automated Server-Side Dispatch)
The Android app currently opens pre-formatted invoices directly via `wa.me` links for zero-setup convenience. To dispatch automated background WhatsApp messages:
1. Create a Meta Business App at [developers.facebook.com](https://developers.facebook.com) and add the **WhatsApp** product.
2. Obtain your `WHATSAPP_ACCESS_TOKEN` and `WHATSAPP_PHONE_NUMBER_ID`.
3. Copy `backend_reference/functions_index.js` into a Firebase Functions directory (`functions/index.js`), set secrets:
   ```bash
   firebase functions:secrets:set WHATSAPP_ACCESS_TOKEN
   firebase functions:secrets:set WHATSAPP_PHONE_NUMBER_ID
   firebase deploy --only functions
   ```

### 2. Razorpay / Payment Gateway Webhook Verification
The Android app supports Cash on Delivery (`COD`), instant installed UPI app deep-links (`upi://pay`), and online payment references. For full Razorpay checkout:
1. Add the Razorpay Android Checkout SDK (`com.razorpay:checkout`) and your Key ID in the AI Studio Secrets panel.
2. Store `RAZORPAY_KEY_SECRET` only in Firebase Cloud Functions secrets (`firebase functions:secrets:set RAZORPAY_KEY_SECRET`) and call `verifyRazorpayPayment` from `functions_index.js`.

### 3. Firebase Cloud Storage & FCM Push Notifications
- **In-App Notifications:** Already live via Firestore real-time `/notifications` listeners.
- **Push Notifications (FCM):** Enable Firebase Cloud Messaging in Firebase Console, add `firebase-messaging` to `app/build.gradle.kts`, save user `fcmToken` under `/users/{uid}`, and deploy `onOrderStatusUpdated` from `functions_index.js`.
- **Cloud Media Sync:** Currently product & shop photos use local persistent storage (`PickVisualMedia`) plus built-in store/hero presets. Enable Firebase Storage if cross-device CDN image hosting is required.

### 4. Building Release APK / App Bundle (AAB)
```bash
gradle :app:assembleRelease
gradle :app:bundleRelease
```
