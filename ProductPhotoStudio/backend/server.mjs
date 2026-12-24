import http from "node:http";

const PORT = Number(process.env.PORT || 8080);
const TOKEN = process.env.KNOCKOUT_TOKEN;
const MAX_BODY = 14 * 1024 * 1024;
const STYLES = {
  clean: {
    prompt: "premium minimal e-commerce product photography, seamless warm white cyclorama studio, soft diffused daylight, subtle realistic contact shadow, clean composition, no text, no extra objects",
    fallback: "#F5F6FA"
  },
  luxury: {
    prompt: "luxury high-end product campaign photography, deep charcoal black studio set, elegant dramatic softbox lighting, subtle premium reflections, realistic grounded shadow, refined minimal composition, no text",
    fallback: "#191A22"
  },
  lifestyle: {
    prompt: "natural lifestyle product photography, warm sage green setting, soft window daylight, tasteful organic styling, subtle natural surface and realistic shadows, premium editorial composition, no text",
    fallback: "#E4EBDD"
  }
};

function send(res, status, body, type = "application/json", headers = {}) {
  res.writeHead(status, { "content-type": type, "cache-control": "no-store", ...headers });
  res.end(body);
}

const server = http.createServer(async (req, res) => {
  if (req.method !== "POST" || req.url !== "/api/product-scene") {
    return send(res, 404, JSON.stringify({ error: "not_found" }));
  }
  if (!TOKEN) return send(res, 503, JSON.stringify({ error: "Image service is not configured yet." }));
  try {
    const chunks = [];
    let size = 0;
    for await (const chunk of req) {
      size += chunk.length;
      if (size > MAX_BODY) return send(res, 413, JSON.stringify({ error: "Image is too large. Choose a smaller photo." }));
      chunks.push(chunk);
    }
    const payload = JSON.parse(Buffer.concat(chunks).toString("utf8"));
    const style = STYLES[String(payload.style || "clean")];
    if (!style) return send(res, 400, JSON.stringify({ error: "Unknown studio style." }));
    const encoded = String(payload.imageBase64 || "");
    if (!encoded || encoded.length > MAX_BODY) return send(res, 400, JSON.stringify({ error: "Missing or oversized image." }));
    const image = Buffer.from(encoded, "base64");
    if (!image.length || image.length > 10 * 1024 * 1024) {
      return send(res, 413, JSON.stringify({ error: "Knockout accepts images up to 10 MB. Choose a smaller photo." }));
    }

    async function knockout(endpoint, fields) {
      const form = new FormData();
      form.append("file", new Blob([image], { type: "image/jpeg" }), "product.jpg");
      for (const [key, value] of Object.entries(fields)) form.append(key, String(value));
      return fetch("https://useknockout--api.modal.run/" + endpoint, {
        method: "POST",
        headers: { Authorization: `Bearer ${TOKEN}` },
        body: form,
        signal: AbortSignal.timeout(140000)
      });
    }

    let upstream = await knockout("replace-bg-ai", {
      prompt: style.prompt, format: "jpg", detect: "high_recall", decontaminate: "true", quality: 95
    });
    let mode = "ai-scene";
    if (upstream.status === 403) {
      upstream = await knockout("replace-bg", { bg_color: style.fallback, format: "jpg", quality: 95 });
      mode = "solid-color-fallback";
    }
    if (!upstream.ok) {
      const detail = await upstream.text();
      return send(res, upstream.status, JSON.stringify({
        error: "Knockout image processing failed.",
        detail: detail.slice(0, 500),
        requestId: (() => { try { return JSON.parse(detail).request_id || null; } catch { return null; } })()
      }));
    }
    const output = Buffer.from(await upstream.arrayBuffer());
    res.writeHead(200, {
      "content-type": upstream.headers.get("content-type") || "image/jpeg",
      "content-length": output.length,
      "cache-control": "no-store",
      "x-studio-mode": mode
    });
    return res.end(output);
  } catch (error) {
    return send(res, 500, JSON.stringify({ error: error?.name === "TimeoutError" ? "Image processing timed out. Please retry." : "Image processing failed." }));
  }
});

server.listen(PORT, "0.0.0.0", () => console.log(`Product Photo Studio backend listening on ${PORT}`));
