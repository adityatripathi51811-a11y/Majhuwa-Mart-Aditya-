# Majhuwa Mart — Web Storefront & Multi-Vendor Portal

This folder contains the responsive **Majhuwa Mart** web storefront (`index.html`, `styles.css`, `app.js`, and `assets/`) that shares the exact same Cloud Firestore database (`ai-studio-android-majhuwam-07b10710-12bd-4801-976e-88566bcef3cc`) as the Android app.

## 1. Built-In Android Web Portal
The website is bundled inside the Android app (`app/src/main/assets/website/`) and streams live Firestore shops, categories, products, and multi-shop cart data directly through the **Web Storefront** button in Profile or any Storefront screen.

## 2. Deploying Standalone to Firebase Hosting
1. In the [Firebase Console](https://console.firebase.google.com/project/gen-lang-client-0380472022/settings/general), register a **Web app** under project `gen-lang-client-0380472022`.
2. Copy `website/firebase-config.example.js` to `website/firebase-config.js` and fill in `apiKey` and `appId`.
3. Add your Hosting domain to Firebase Auth → Settings → Authorized domains.
4. Deploy with Firebase CLI:
   ```bash
   firebase deploy --only hosting
   ```
