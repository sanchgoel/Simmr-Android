# Backend API configuration

Home recipe generation and the Explore library use the Firebase-hosted Simmr HTTP API.
The API expects the same static bearer secret configured as `SIMMR_API_KEY` on the backend;
this is not a Firebase Auth ID token or Android's `google_api_key`.

Provide the value at build time using either:

```properties
# ~/.gradle/gradle.properties
SIMMR_BACKEND_API_KEY=your-shared-backend-key
```

or the `SIMMR_BACKEND_API_KEY` environment variable. CI and release builds must provide the
same setting. The value is compiled into `BuildConfig.SIMMR_BACKEND_API_KEY` because the
backend contract uses a static mobile-client bearer token.
