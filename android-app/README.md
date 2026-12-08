# Chatly Android

An Android WebView shell for the existing Chatly web messenger.

- Application ID: `com.dimonix.chatly`
- Minimum Android: 6.0 (API 23)
- Website: https://dimonix-developer.github.io/Chatly---call-your-friends-and-chat/

The app loads Chatly from the official hosted site, so the existing account and Firebase-backed data remain the source of truth. This first version requires an internet connection and is not an offline messenger.

## Build

The GitHub Actions workflow builds a debug APK automatically when files in `android-app/` change, or when started manually. Download the `Chatly-debug-apk` artifact from the successful workflow run under Actions.

Note: Firebase/Chatly ID sign-in flows that rely on browser popups may need a native OAuth/deep-link adjustment if they do not work inside Android WebView.
