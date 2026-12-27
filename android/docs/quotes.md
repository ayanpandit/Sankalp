# Gemini reminder quotes

Tap **About app** six times in Profile. Open **Profile → Developer → Gemini quotes**. Paste a Gemini API key, check the model and tap **Test and save key**. A real request returns a sample and saves the settings only after success. It can consume Google API quota. Keep the key field empty to test the current key or change only the model. **Remove key from this phone** clears the local key, model override and cached responses. Revoke or rotate a compromised key separately in Google AI Studio.

The Android client defaults to `gemini-4-hydrogen` on Google’s [Interactions API](https://ai.google.dev/api/interactions-api). The HTTPS request uses the `x-goog-api-key` header and sets `store=false`. Its fixed prompt requests short, playful jokes about procrastination with a prompt to get started. No titles, descriptions, notes, account IDs or usage reports are included. The device encrypts the key with an Android Keystore key dedicated to Gemini. The optional `GEMINI_API_KEY` entry in a private root `.env` is for local API checks. Android reads the key from the Developer screen only. Neither the APK nor synced planner contains it.

## Delivery

`nextQuote(context)` takes a cached line immediately. A scheduled notification never waits for Gemini. When the cache is empty, reminders cycle through lines packaged with the app. Without a saved key, the app makes no Gemini requests.

A successful test requests 16 lines. When three or fewer remain, notification delivery or app resume can trigger a background refill. Automatic attempts are spaced at least 30 minutes apart. A failed refill preserves unused lines. Android can stop a background process, so the next app resume also checks the cache. Removing or replacing a key prevents an older refill from overwriting that change.

## Checks

`GeminiTest` checks the stateless payload, response filtering and empty or incomplete responses. `QuotesTest` checks cached and offline delivery and local clearing. On a phone, test a valid key, cold launch and retest the saved key. Try a wrong replacement and confirm the original still works. Disconnect the network and verify that reminders still display a line and play their normal notification sound.
