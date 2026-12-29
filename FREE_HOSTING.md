# ZHALIN free-host deployment preparation

This repository now includes a Dockerfile for a free CPU container host such as a Hugging Face Docker Space.

## Important capability and cost notes
- This is a CPU renderer, not a text-to-video generative model. It creates scene title cards plus Indonesian TTS audio and returns MP4.
- Free CPU hosting may sleep, restart, have memory/time limits, and be too slow for longer renders. No GPU is included.
- Do not enable paid hardware or paid add-ons. A true generative video model will require GPU resources and may incur costs.
- The current TTS uses Edge TTS, which needs internet and depends on a third-party service.

## Deploy using a free Docker Space
1. Create a Docker Space in your own hosting account and keep its hardware on the free CPU tier. Do not select GPU or paid hardware.
2. Import/copy this repository's files, preserving the root `Dockerfile` and `video-engine/` directory.
3. In Space Settings, add a secret named `ZHALIN_API_TOKEN`. Generate a random secret of at least 32 characters; never publish it in GitHub or share it in chat.
4. Wait for the Space to build. Its public address should be HTTPS. Check `/health` and confirm it reports `ok: true`.
5. Enter that HTTPS address and the secret token in ZHALIN. Keep the Space private if the hosting platform allows it; the API token remains mandatory even if the Space URL is public.

## Security
- Never commit the token to the repository or APK.
- Use a unique random token. Rotate it if exposed.
- This MVP has token authentication, not full owner account registration or per-user quotas.
- Free hosting is not guaranteed to remain available and can impose limits. No billing should be enabled for this deployment.
