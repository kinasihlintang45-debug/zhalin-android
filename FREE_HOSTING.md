# ZHALIN free hosting setup (Render)

## Current status
The backend Dockerfile and Render Blueprint are prepared in this repository. The server is **not deployed yet**; deployment must be started from the user's own Render account and its private secret must be added there.

## Free plan and limits
Render currently supports free Docker web services with an HTTPS `onrender.com` URL and no credit card required. The free service:
- receives 750 instance-hours per workspace each month;
- sleeps after 15 minutes without inbound traffic and may take about one minute to wake;
- can restart at any time;
- has an ephemeral filesystem (temporary job files disappear after sleep/restart/redeploy);
- is intended for testing and prototypes, not production.

Official details: https://render.com/docs/free and https://render.com/hosting/docker

Do not select a paid compute plan, add paid storage, or enable billing. The free service is only for testing the current CPU renderer, not a modern generative video model. No GPU is included.

## Deploy
1. Sign in to Render with the GitHub account that owns this repository.
2. Open the New menu and choose Blueprint, then connect `kinasihlintang45-debug/zhalin-android`.
3. Render should detect the root `render.yaml`. Review the service and confirm its plan is **Free** before creating it.
4. In the service's Environment settings, add `ZHALIN_API_TOKEN` as a secret environment variable. Use a newly generated random value of at least 32 characters. Never put it in GitHub, a public file, or a chat message.
5. Wait for deployment. Open the HTTPS service URL followed by `/health`; it should return JSON with `"ok": true`.
6. Enter the HTTPS service URL and the same secret token in ZHALIN. Never share the token.

## Current engine capability
- Produces an MP4 from scene title cards and one Indonesian TTS narration.
- Does not generate realistic AI footage, animated characters, acting, lip-sync, or multi-character dialogue.
- Edge TTS needs internet and depends on a third-party service.
- A free CPU service may be too slow or run out of memory for longer renders.

## Security
- Never commit the token to GitHub or the APK.
- Generate a unique random secret of at least 32 characters and set it only in Render's Environment settings.
- The current token is shared-secret authentication, not full owner account registration.
- Rotate the token if it is exposed.
