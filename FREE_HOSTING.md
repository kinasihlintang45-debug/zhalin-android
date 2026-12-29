# ZHALIN free hosting setup (Render)

## Status
The ZHALIN backend is prepared in this repository but is **not deployed yet**. The root `render.yaml` already declares a Docker web service with the `free` plan. No paid plan or GPU is needed for the current prototype.

## Important: do not enter card details
Render's official Docker and Python hosting pages describe free web services as available without a credit card:
- https://render.com/hosting/docker
- https://render.com/hosting/python
If the dashboard asks for a card, stop. Do not add payment details. You may be in a paid-service checkout, a paid workspace flow, or an account-specific verification screen. Take a screenshot with private details hidden so the exact page can be identified.

## Preferred setup
Try the existing Blueprint only if its preview clearly shows:
- Service: `zhalin-video-engine`
- Runtime: Docker
- Instance plan: **Free**
- No paid disk, database, worker, or add-on

If the Blueprint flow asks for a payment method, cancel/back out. As an alternative, create a web service manually:
1. In Render Dashboard, select **New** > **Web Service** (not a paid private service or worker).
2. Connect GitHub repository `kinasihlintang45-debug/zhalin-android`, branch `main`.
3. Choose Docker as the runtime/environment and use the root `Dockerfile`.
4. Confirm the instance type/plan is **Free** before creating the service.
5. Add `ZHALIN_API_TOKEN` as a secret environment variable. Generate a random value of at least 32 characters in a password manager; never put it in GitHub or chat.
6. Create/deploy only if the final summary remains $0 / Free and does not request a card.
7. When deployed, test `https://YOUR-SERVICE.onrender.com/health`. It should return JSON containing `"ok": true`.
8. Enter the HTTPS service URL and the same secret token in ZHALIN. Never share the token.

If Render still demands a card after selecting a Free web service, stop and do not proceed. We should diagnose the exact screen rather than enter payment information or switch to an unverified host.

## Free-plan limits
- 750 instance-hours per workspace per month.
- Sleeps after 15 minutes without inbound traffic and may take about a minute to wake.
- May restart at any time.
- Filesystem is temporary/ephemeral.
- Intended for testing and prototypes, not reliable production.
- No GPU. This cannot run a modern text-to-video generation model.

## Current engine capability
- Produces an MP4 from designed text scene cards and one Indonesian TTS narration.
- Does not generate realistic AI footage, animated characters, acting, lip-sync, or properly synchronized multi-character dialogue.
- Edge TTS requires internet and depends on a third-party service.
- CPU hosting may be slow or run out of memory for longer renders.

## Security
- Never commit the token to GitHub or the APK.
- Generate a unique random secret of at least 32 characters and set it only in Render's Environment settings.
- The current token is shared-secret authentication, not full owner account registration.
- Rotate the token if it is exposed.
