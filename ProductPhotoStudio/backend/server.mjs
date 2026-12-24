import http from "node:http";

const PORT = Number(process.env.PORT || 8080);
const TOKEN = process.env.KNOCKOUT_TOKEN;
const MAX_BODY = 14 * 1024 * 1024;
const STYLES = {
  clean: "#F5F6FA",
  luxury: "#191A22",
  lifestyle: "#E4EBDD"
};

function send(res, status, body, type = "application/json") {
  res.writeHead(status, { "content-type": type, "cache-control": "no-store" });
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
    const style = String(payload.style || "clean");
    const bgColor = STYLES[style];
    if (!bgColor) return send(res, 400, JSON.stringify({ error: "Unknown studio style." }));
    const encoded = String(payload.imageBase64 || "");
    if (!encoded || encoded.length > MAX_BODY) return send(res, 400, JSON.stringify({ error: "Missing or oversized image." }));
    const image = Buffer.from(encoded, "base64");
    if (!image.length) return send(res, 400, JSON.stringify({ error: "Invalid image data." }));

    const form = new FormData();
    form.append("file", new Blob([image], { type: "image/jpeg" }), "product.jpg");
    form.append("bg_color", bgColor);
    form.append("format", "jpg");
    form.append("quality", "96");

    const upstream = await fetch("https://useknockout--api.modal.run/replace-bg", {
      method: "POST",
      headers: { Authorization: `Bearer ${TOKEN}` },
      body: form,
      signal: AbortSignal.timeout(140000)
    });
    if (!upstream.ok) {
      const detail = await upstream.text();
      return send(res, upstream.status, JSON.stringify({ error: "Knockout image processing failed.", detail: detail.slice(0, 500) }));
    }
    const output = Buffer.from(await upstream.arrayBuffer());
    res.writeHead(200, {
      "content-type": upstream.headers.get("content-type") || "image/jpeg",
      "content-length": output.length,
      "cache-control": "no-store"
    });
    return res.end(output);
  } catch (error) {
    return send(res, 500, JSON.stringify({ error: error?.name === "TimeoutError" ? "Image processing timed out. Please retry." : "Image processing failed." }));
  }
});

server.listen(PORT, "0.0.0.0", () => console.log(`Product Photo Studio backend listening on ${PORT}`));
