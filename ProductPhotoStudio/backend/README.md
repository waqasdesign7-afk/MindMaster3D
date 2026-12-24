# Secure image backend

Deploy this folder to a Node 20+ HTTPS host. Configure the environment variable `KNOCKOUT_TOKEN` in the host's private environment/secrets settings. Never place the value in Android source, APK, chat, or a public repository.

The server exposes `POST /api/product-scene`. It forwards the uploaded product image to Knockout's `/replace-bg` endpoint and returns the resulting JPEG.

Current styles are intentionally different solid-color backdrops:
- clean: soft studio white
- luxury: charcoal
- lifestyle: muted natural green

This is background replacement, not generative AI scene creation. Knockout's `/replace-bg-ai` is documented as limited preview / coming soon and may return 403 without allowlisting. Do not expose that feature in the app until the provider confirms access.

## Deployment steps
1. Deploy this directory to a Node 20+ host with HTTPS.
2. Add `KNOCKOUT_TOKEN` as a private environment secret in the host dashboard.
3. Set `API_BASE_URL` in the Android app module to the deployed HTTPS origin.
4. Rebuild and test with real images.
