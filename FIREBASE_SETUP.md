# Firebase setup (once, about 10 minutes, works from a phone browser)

The parent app (NOVA GUARD Control Panel) and this child app talk through one Firebase project.

## 1. Create the project
1. Open https://console.firebase.google.com and tap **Add project** (any name, e.g. `nova-guard`). Analytics can stay off.

## 2. Add the two Android apps
In **Project settings > Your apps > Add app > Android**:

| App | Package name |
|---|---|
| Control Panel (parent) | `com.novaguard.controlpanel` |
| Child | `com.novaguard.childapp` |

Download **google-services.json** for each. Put each file here in its own GitHub repo:

- Parent repo: `app/google-services.json`
- Child repo: `app/google-services.json`

(On GitHub: open the `app` folder > **Add file > Upload files**.)
The builds work without the file, but the apps then say "Server not set up".

## 3. Turn on sign-in
**Build > Authentication > Get started > Sign-in method > Anonymous > Enable.**

## 4. Create the database
**Build > Firestore Database > Create database** (production mode, any region near you).

## 5. Publish the rules
**Firestore Database > Rules**: replace everything with the contents of `firestore.rules` from this repo, then **Publish**.

## 6. Rebuild both apps and pair
1. Run the GitHub Actions build for both repos and install both APKs.
2. Child phone: open NOVA GUARD Child, finish the Setup list on the home screen after pairing.
3. Parent phone: **Connect Child**, tap start, then scan the QR code (or type the code) on the child phone.

## Notes
- The pairing code is valid for 10 minutes and can be used once.
- Both phones sign in anonymously. Clearing an app's data creates a new identity, so pair again afterwards.
- Firestore data used: `pairings/{session}`, `links/{session}/config/limits`, `links/{session}/state/device`,
  `links/{session}/state/limitsAck`, `links/{session}/events/{id}`.
