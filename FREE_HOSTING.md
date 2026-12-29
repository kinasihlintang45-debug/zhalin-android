# ZHALIN hosting notes (cost-first)

## Current status
The backend Dockerfile is prepared, but **no server has been deployed**. Do not enter a made-up server address or token into the Android app.

## Important free-hosting limitation
A persistent public HTTPS server that can render videos for free is not guaranteed. Hugging Face Spaces currently lists CPU Basic compute as free, but creating/running a Docker or Gradio Space on CPU Basic requires a PRO subscription for personal accounts. Therefore, this repository's Dockerfile is portable deployment preparation, **not proof of a free Hugging Face deployment**. See the official documentation: https://huggingface.co/docs/hub/spaces-overview

Free CPU services also have sleeping, runtime, storage, and processing limits. A free CPU host is only suitable for testing the current scene-card plus TTS renderer, not modern generative video models. Do not select paid hardware, GPU upgrades, subscriptions, or billing.

## Current engine capability
- Produces an MP4 from scene title cards and one Indonesian TTS narration.
- Does not generate realistic AI footage, animated characters, acting, lip-sync, or multi-character dialogue.
- Edge TTS requires internet and depends on a third-party service.
- The Android app requires an HTTPS server URL and the private token to be configured manually.

## Safe next step
Choose and verify a genuinely free hosting route before deployment. If no suitable free always-on service is available, use an on-demand test session only and clearly explain that its URL may change or stop working. Never ask the user to enter payment details or enable billing for this project without explicit approval.

## Secrets and security
- Never commit the token to GitHub or the APK.
- Generate a random secret of at least 32 characters and set it only in the host's secret/environment settings.
- The current token is shared-secret authentication, not full owner account registration.
- Keep the API token private and rotate it if exposed.
