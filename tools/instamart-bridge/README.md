# Local Instamart bridge

This development-only service connects Simmr to Swiggy's Instamart MCP server. It uses
`mcp-remote` for OAuth 2.1 + PKCE and exposes only the three small HTTP operations the Android
screen needs. OAuth tokens stay in the local MCP client cache and are never placed in the app.

## Run

```bash
cd tools/instamart-bridge
npm install
npm start
```

On the first request from the app, complete Swiggy phone/OTP authentication in the browser.
The Android emulator reaches the bridge through `http://10.0.2.2:8787`.

For a USB device, run `adb reverse tcp:8787 tcp:8787` and change
`LocalInstamartRepository.DEFAULT_BASE_URL` to `http://127.0.0.1:8787` for that build.

The bridge deliberately reads the current cart before calling `update_cart`, because that Swiggy
tool replaces the entire cart. It merges the selected SKU so existing Instamart cart items remain.

Do not deploy this bridge as-is. Production needs a hosted OAuth callback, secure per-user token
storage, rate limiting, observability, and approved Swiggy production access.
